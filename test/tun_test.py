import fcntl, os, socket, struct, subprocess, threading, time, sys
os.unshare(os.CLONE_NEWNET)
sh = lambda c: subprocess.run(c, shell=True, capture_output=True, text=True)
tun = os.open('/dev/net/tun', os.O_RDWR); fcntl.ioctl(tun, 0x400454ca, struct.pack('16sH', b'tun0', 0x1001))
for c in ['ip link set lo up', 'ip addr add 10.111.222.1/30 dev tun0', 'ip link set tun0 mtu 1500 up', 'ip route add 8.8.8.8/32 dev tun0']:
    r = sh(c); assert r.returncode == 0, (c, r.stderr)
V6 = sh('ip -6 addr add fd1a:6e67::1/126 dev tun0 nodad').returncode == 0 and sh('ip -6 route add 2001:4860:4860::8888/128 dev tun0').returncode == 0
print('IPv6 trong nhân:', 'có' if V6 else 'không, phần IPv6 chỉ thử bằng gói dựng sẵn')
j = subprocess.Popen(['java', '-cp', '/tmp/out:/tmp/tout', 'TunHost'], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
def up():
    while True:
        d = os.read(tun, 65536); j.stdin.write(struct.pack('>H', len(d)) + d); j.stdin.flush()
def down():
    while True:
        h = j.stdout.read(2)
        if len(h) < 2: return
        n = struct.unpack('>H', h)[0]; os.write(tun, j.stdout.read(n))
threading.Thread(target=up, daemon=True).start(); threading.Thread(target=down, daemon=True).start()
ok = bad = 0
def t(n, c, extra=''):
    global ok, bad
    if c: ok += 1
    else: bad += 1; print('  HỎNG:', n, extra)
def dig(s, *a, name): return sh(f'dig +time=3 +tries=1 +short @{s} {" ".join(a)} {name}').stdout.split()
for i in range(40):
    if dig('10.111.222.2', name='vnexpress.net'): break
    time.sleep(.25)
for s in ['10.111.222.2', '8.8.8.8'] + (['fd1a:6e67::2', '2001:4860:4860::8888'] if V6 else []):
    t(s + ' cho qua', dig(s, name='vnexpress.net') == ['93.184.216.34'], dig(s, name='vnexpress.net'))
    t(s + ' chặn', dig(s, name='media1.admicro.vn') == ['0.0.0.0'])
    t(s + ' chặn AAAA', dig(s, '-t AAAA', name='eclick.vn') == ['::'])
    t(s + ' qua TCP', dig(s, '+tcp', name='vnexpress.net') == ['93.184.216.34'], sh(f'dig +tcp +time=3 +tries=1 @{s} vnexpress.net').stdout[-300:])
    t(s + ' chặn qua TCP', dig(s, '+tcp', name='eclick.vn') == ['0.0.0.0'])
    t(s + ' phản hồi dài qua TCP', len(dig(s, '+tcp', name='big.vn')) == 200, len(dig(s, '+tcp', name='big.vn')))
    fam = socket.AF_INET6 if ':' in s else socket.AF_INET
    c = socket.socket(fam); c.settimeout(3); c.connect((s, 53)); t(s + ' phép thử "có mạng không"', True); c.close()
    for port in (443, 853):
        c = socket.socket(fam); c.settimeout(3); t0 = time.time()
        try: c.connect((s, port)); r = 'mở'
        except ConnectionRefusedError: r = 'từ chối'
        except Exception as e: r = repr(e)
        t(f'{s} cổng {port} bị từ chối ngay', r == 'từ chối' and time.time() - t0 < .5, r)
    u = socket.socket(fam, socket.SOCK_DGRAM); u.settimeout(3); u.connect((s, 443)); u.send(b'x' * 1200); t0 = time.time()
    try: u.recv(10); r = 'có dữ liệu'
    except ConnectionRefusedError: r = 'từ chối'
    except Exception as e: r = repr(e)
    t(s + ' QUIC bị từ chối ngay', r == 'từ chối' and time.time() - t0 < .5, r)
    p = sh(f'ping -c 2 -i 0.2 -W 2 {s}'); t(s + ' ping', ' 0% packet loss' in p.stdout, p.stdout + p.stderr)
# hai câu hỏi trên một kết nối, câu đầu bị cắt làm ba mảnh
def query(i, n): return struct.pack('>HHHHHH', i, 0x100, 1, 0, 0, 0) + b''.join(bytes([len(x)]) + x.encode() for x in n.split('.')) + b'\0\0\1\0\1'
c = socket.create_connection(('8.8.8.8', 53), 3); c.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1); m = query(7, 'eclick.vn'); f = struct.pack('>H', len(m)) + m
for x in (f[:1], f[1:9], f[9:]): c.send(x); time.sleep(.05)
r1 = c.recv(500); m = query(8, 'tuoitre.vn'); c.send(struct.pack('>H', len(m)) + m); r2 = c.recv(500)
t('kết nối TCP dùng lại, gói bị cắt nhỏ', r1[2:4] == b'\0\7' and r1[-4:] == b'\0\0\0\0' and r2[2:4] == b'\0\10' and r2[-4:] == bytes([93, 184, 216, 34])); c.close()
t0 = time.time(); n = 0
u = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); u.settimeout(2)
for i in range(3000): u.sendto(query(i & 65535, 'media1.admicro.vn'), ('10.111.222.2', 53)); n += len(u.recv(500)) > 20
dt = (time.time() - t0) / 3000 * 1000; t('3000 truy vấn liên tiếp', n == 3000); print(f'Trung bình {dt:.2f} ms mỗi truy vấn bị chặn')
print(f'Đạt {ok}, hỏng {bad}'); j.kill(); os._exit(bad)
