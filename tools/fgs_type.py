"""Đặt foregroundServiceType="systemExempted|specialUse" vào manifest nhị phân.
Bộ tài nguyên khung của Ubuntu chưa có hai giá trị này (Android 14), nên manifest tạm ghi dataSync."""
import struct, sys, zipfile
ATTR, VALUE = 0x01010599, 0x400 | 0x40000000
src, dst = sys.argv[1:]
def patch(b):
    b = bytearray(b); p = 8; idx = None; hits = 0
    while p < len(b):
        kind, head, size = struct.unpack_from('<HHI', b, p)
        if kind == 0x0180:
            ids = struct.unpack_from('<%dI' % ((size - head) // 4), b, p + head); idx = ids.index(ATTR)
        if kind == 0x0102:
            start, asize, count = struct.unpack_from('<HHH', b, p + 16 + 8)
            for i in range(count):
                q = p + 16 + start + i * asize
                if struct.unpack_from('<I', b, q + 4)[0] == idx:
                    assert b[q + 15] == 0x11 and struct.unpack_from('<I', b, q + 16)[0] == 1
                    struct.pack_into('<I', b, q + 16, VALUE); hits += 1
        p += size
    assert hits == 1, hits
    return bytes(b)
with zipfile.ZipFile(src) as i, zipfile.ZipFile(dst, 'w') as o:
    for e in i.infolist():
        d = i.read(e)
        o.writestr(e, patch(d) if e.filename == 'AndroidManifest.xml' else d, e.compress_type)
