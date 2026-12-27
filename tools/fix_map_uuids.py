"""Gives every entity of a converted map its own UUID (the original map reused one for all copies) and zips the regions."""
import os, sys, uuid, zipfile, zlib
src, dst = sys.argv[1:3]
TAG = b'\x0b\x00\x04UUID\x00\x00\x00\x04'
seen, fixed = set(), 0
with zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as out:
    for name in sorted(os.listdir(src)):
        if not name.endswith('.mca'): continue
        data = open(os.path.join(src, name), 'rb').read()
        head, times, body = bytearray(4096), data[4096:8192], bytearray()
        for i in range(1024):
            off = int.from_bytes(data[i*4:i*4+3], 'big') * 4096
            if not off: continue
            size = int.from_bytes(data[off:off+4], 'big')
            assert data[off+4] == 2, 'expected zlib'
            nbt, p = bytearray(zlib.decompress(data[off+5:off+4+size])), 0
            while (p := nbt.find(TAG, p)) >= 0:
                a = p + len(TAG)
                if bytes(nbt[a:a+16]) in seen:
                    nbt[a:a+16] = uuid.uuid4().bytes; fixed += 1
                seen.add(bytes(nbt[a:a+16])); p = a + 16
            z = zlib.compress(bytes(nbt), 9)
            chunk = (len(z) + 1).to_bytes(4, 'big') + b'\x02' + z
            chunk += bytes(-len(chunk) % 4096)
            head[i*4:i*4+4] = (2 + len(body)//4096).to_bytes(3, 'big') + bytes([len(chunk)//4096])
            body += chunk
        out.writestr(name, bytes(head) + times + bytes(body))
print('fixed', fixed, 'of', len(seen))
