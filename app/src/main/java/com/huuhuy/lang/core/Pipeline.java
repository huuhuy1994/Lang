package com.huuhuy.lang.core;

import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Nhận gói IP từ VPN, quyết định chặn hay cho qua, rồi trả gói trả lời. */
public final class Pipeline {
    public interface Output {
        void write(byte[] packet);
    }

    public interface Listener {
        void onQuery(String name, int type, Rules.Verdict v, String app, int millis, boolean failed);
    }

    public interface Owner {
        /** Tên gói của ứng dụng gửi truy vấn, hoặc null nếu máy không cho biết. */
        String find(IpPacket p);
    }

    private static final Rules.Verdict PAUSED = new Rules.Verdict(Rules.PAUSED, null, null);

    private final Output out;
    private final Listener listener;
    private final Owner owner;
    private final DnsCache cache = new DnsCache();
    private final ThreadPoolExecutor pool =
            new ThreadPoolExecutor(2, 48, 30, TimeUnit.SECONDS, new SynchronousQueue<Runnable>());
    private final Set<String> refreshing = Collections.synchronizedSet(new HashSet<String>());
    private final TcpDns tcp;
    private volatile Rules rules = Rules.NONE;
    private volatile Transport upstream;
    private volatile long pausedUntil;

    public Pipeline(Output out, Listener listener, Owner owner) {
        this.out = out;
        this.listener = listener;
        this.owner = owner;
        this.tcp = new TcpDns(out, new TcpDns.Handler() {
            @Override
            public void query(IpPacket p, byte[] query, TcpDns.Reply reply) {
                answer(p, query, reply);
            }
        });
    }

    public void setRules(Rules r) {
        rules = r;
        cache.clear();
    }

    public void setUpstream(Transport t) {
        Transport old = upstream;
        upstream = t;
        cache.clear();
        if (old != null) old.reset();
    }

    public void setPausedUntil(long t) {
        pausedUntil = t;
        cache.clear();
    }

    public void networkChanged() {
        cache.clear();
        Transport t = upstream;
        if (t != null) t.reset();
    }

    public void shutdown() {
        pool.shutdownNow();
        Transport t = upstream;
        if (t != null) t.reset();
    }

    public void handle(byte[] buf, int len) {
        IpPacket in = IpPacket.parse(buf, len);
        if (in == null) return;
        if (in.protocol == IpPacket.TCP) {
            if (in.dstPort == 53) {
                tcp.handle(in);
            } else {
                byte[] rst = in.tcpReset();
                if (rst != null) out.write(rst);
            }
            return;
        }
        if (in.protocol != IpPacket.UDP) {
            byte[] pong = in.echo();
            if (pong != null) out.write(pong);
            return;
        }
        if (in.dstPort != 53) {
            out.write(in.unreachable());
            return;
        }
        final IpPacket p = in.copy();
        answer(p, p.data(), new TcpDns.Reply() {
            @Override
            public void send(byte[] a) {
                out.write(p.udpReply(a));
            }
        });
    }

    private void answer(IpPacket p, final byte[] query, final TcpDns.Reply reply) {
        final Dns.Question q = Dns.parseQuery(query);
        if (q == null) return;

        // Tên đặc biệt báo cho Firefox không tự bật DNS riêng, nếu không quảng cáo sẽ lọt qua.
        if (q.name.equals("use-application-dns.net")) {
            reply.send(Dns.error(query, q, 3));
            return;
        }

        final Rules r = rules;
        final boolean paused = pausedUntil > System.currentTimeMillis();
        final Rules.Verdict v = paused ? PAUSED : r.check(q.name);
        final String app = owner == null ? null : owner.find(p);
        if (v.blocked()) {
            reply.send(Dns.blocked(query, q));
            listener.onQuery(q.name, q.type, v, app, 0, false);
            return;
        }
        boolean answered = false;
        if (v.target == null) {
            long now = System.currentTimeMillis();
            byte[] hit = cache.get(q, query, now);
            if (hit != null) {
                reply.send(hit);
                listener.onQuery(q.name, q.type, v, app, 0, false);
                if (!cache.isStale(q, now) || !refreshing.add(q.type + q.name)) return;
                answered = true;
            }
        }
        final boolean refreshOnly = answered;
        try {
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        resolve(refreshOnly ? null : reply, query, q, v, paused ? Rules.NONE : r, app);
                    } finally {
                        if (refreshOnly) refreshing.remove(q.type + q.name);
                    }
                }
            });
        } catch (RejectedExecutionException e) {
            if (refreshOnly) refreshing.remove(q.type + q.name);
            else reply.send(Dns.error(query, q, 2));
        }
    }

    /** reply là null khi chỉ làm mới bộ nhớ đệm. */
    private void resolve(TcpDns.Reply reply, byte[] query, Dns.Question q, Rules.Verdict v, Rules r, String app) {
        long t = System.nanoTime();
        byte[] answer;
        boolean failed = false;
        try {
            if (v.target != null) {
                answer = rewritten(query, q, v.target);
            } else {
                answer = upstream.query(query);
                Dns.Response info = Dns.parseResponse(answer, q.type);
                if (info == null) throw new IOException("bad response");
                Rules.Verdict hidden = null;
                if (v.code != Rules.ALLOWED) {
                    if (!info.cnames.isEmpty()) hidden = r.checkAliases(info.cnames);
                    if (hidden == null) hidden = r.checkAddresses(info.addresses);
                }
                if (hidden != null) {
                    v = hidden;
                    answer = Dns.blocked(query, q);
                    cache.remove(q);
                } else if (r == rules || v.code == Rules.PAUSED) {
                    cache.put(q, answer, info, System.currentTimeMillis());
                }
            }
        } catch (IOException e) {
            failed = true;
            answer = Dns.error(query, q, 2);
        } catch (RuntimeException e) {
            failed = true;
            answer = Dns.error(query, q, 2);
        }
        if (reply == null) return;
        reply.send(answer);
        listener.onQuery(q.name, q.type, v, app, (int) ((System.nanoTime() - t) / 1000000), failed);
    }

    private byte[] rewritten(byte[] query, Dns.Question q, String target) throws IOException {
        if (q.type != Dns.A && q.type != Dns.AAAA) return Dns.error(query, q, 0);
        byte[] a = upstream.query(Dns.query(Dns.u16(query, 0), target, q.type));
        Dns.Response info = Dns.parseResponse(a, q.type);
        if (info == null) throw new IOException("bad response");
        return Dns.addresses(query, q, info.addresses, 300);
    }
}
