"""Small typed NBT reader and writer. Tags are (type, value); lists are (9, (element type, [values])); compounds are (10, dict of tags)."""
import struct

FMT = {1: 'b', 2: 'h', 3: 'i', 4: 'q', 5: 'f', 6: 'd'}
ARR = {7: 'b', 11: 'i', 12: 'q'}

def read(b, p, t):
    if t in FMT:
        s = struct.Struct('>' + FMT[t]); return s.unpack_from(b, p)[0], p + s.size
    if t == 8:
        n = struct.unpack_from('>H', b, p)[0]; return bytes(b[p+2:p+2+n]), p + 2 + n
    if t in ARR:
        n = struct.unpack_from('>i', b, p)[0]; s = struct.Struct(f'>{n}{ARR[t]}'); return s.unpack_from(b, p + 4), p + 4 + s.size
    if t == 9:
        e, n = b[p], struct.unpack_from('>i', b, p + 1)[0]; p += 5; o = []
        for _ in range(n): v, p = read(b, p, e); o.append(v)
        return (e, o), p
    o = {}
    while b[p]:
        e = b[p]; k, p = read(b, p + 1, 8); v, p = read(b, p, e); o[k.decode()] = (e, v)
    return o, p + 1

def load(b):
    n = struct.unpack_from('>H', b, 1)[0]; return read(b, 3 + n, b[0])[0]

def write(v, t, o):
    if t in FMT: o.append(struct.pack('>' + FMT[t], v))
    elif t == 8: o.append(struct.pack('>H', len(v)) + v)
    elif t in ARR: o.append(struct.pack(f'>i{len(v)}{ARR[t]}', len(v), *v))
    elif t == 9:
        o.append(struct.pack('>bi', v[0], len(v[1])))
        for x in v[1]: write(x, v[0], o)
    else:
        for k, (e, x) in v.items(): o.append(bytes([e])); write(k.encode(), 8, o); write(x, e, o)
        o.append(b'\0')

def dump(root):
    o = [b'\x0a\0\0']; write(root, 10, o); return b''.join(o)
