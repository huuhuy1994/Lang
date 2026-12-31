import com.huuhuy.lang.core.*; import java.io.*; import java.util.*;
/** Chạy đường ống lọc trên một card mạng ảo: gói tin vào ra qua stdin/stdout, 2 byte độ dài đứng trước. */
public class TunHost {
    public static void main(String[] a) throws Exception {
        final DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(FileDescriptor.out)));
        Pipeline p = new Pipeline(x -> { synchronized (out) { try { out.writeShort(x.length); out.write(x); out.flush(); } catch (IOException e) { System.exit(0); } } }, (n, t, v, ap, ms, f) -> {}, null);
        List<Rules.Named> l = new ArrayList<>();
        for (String f : new String[]{"hostsvn", "steven"}) l.add(new Rules.Named(f, FilterList.read(new FileInputStream("app/src/main/assets/lists/" + f + ".bin"))));
        p.setRules(new Rules(DomainSet.EMPTY, DomainSet.EMPTY, l, new ArrayList<>(), false, false, true, Bypass.HOSTS));
        p.setUpstream(new Transport() {
            public byte[] query(byte[] q) throws IOException { if (Dns.parseQuery(q).name.startsWith("big.")) { List<byte[]> r = new ArrayList<>(); for (int i = 0; i < 200; i++) r.add(new byte[]{10, 0, 0, (byte) i}); return Dns.addresses(q, Dns.parseQuery(q), r, 60); } return CoreTest.serve(q); }
            public void reset() {} public String label() { return "giả"; } });
        DataInputStream in = new DataInputStream(new BufferedInputStream(System.in)); byte[] b = new byte[65536];
        while (true) { int n = in.readUnsignedShort(); in.readFully(b, 0, n); p.handle(b, n); }
    }
}
