"""The arena as one dense array of block states, read from and written to region files."""
import io, os, zipfile, zlib
import numpy as np
import nbt

X0, Z0, NX, NY, NZ = 928, -784, 256, 256, 272

def state_name(tag):
    """'stone_slab[type=top]' without the minecraft prefix, properties sorted."""
    if '' in tag and len(tag) == 1: return state_name(tag[''][1]) if tag[''][0] == 10 else tag[''][1].decode()[10:]
    name = (tag.get('id') or tag['Name'])[1].decode()[10:]
    props = tag.get('properties') or tag.get('Properties')
    if not props or not props[1]: return name
    return name + '[' + ','.join(f'{k}={v[1].decode()}' for k, v in sorted(props[1].items())) + ']'

def state_tag(name):
    base, _, props = name.partition('[')
    tag = {'id': (8, b'minecraft:' + base.encode())}
    if props: tag['properties'] = (10, {k: (8, v.encode()) for k, v in (p.split('=') for p in props[:-1].split(','))})
    return tag

class Arena:
    def __init__(s, source):
        s.names, s.ids = ['air'], {'air': 0}
        s.b = np.zeros((NX, NY, NZ), np.uint16)
        s.biome = {}
        s.chunks = {}
        with zipfile.ZipFile(source) as z:
            for n in z.namelist():
                _, rx, rz, _ = n.split('.'); d = z.read(n)
                for i in range(1024):
                    o = int.from_bytes(d[i*4:i*4+3], 'big') * 4096
                    if not o: continue
                    size = int.from_bytes(d[o:o+4], 'big')
                    s.chunks[int(rx) * 32 + i % 32, int(rz) * 32 + i // 32] = nbt.load(zlib.decompress(d[o+5:o+4+size]))
        for (cx, cz), c in s.chunks.items():
            x, z = cx * 16 - X0, cz * 16 - Z0
            if not (0 <= x < NX and 0 <= z < NZ): continue
            for sec in c['sections'][1][1]:
                y = sec['Y'][1]
                if 'block_states' not in sec or not 0 <= y < 16: continue
                bs = sec['block_states'][1]; kind, pal = bs['palette'][1]
                ids = np.array([s.id(p.decode()[10:] if kind == 8 else state_name(p)) for p in pal], np.uint16)
                if 'data' not in bs or len(pal) == 1: s.b[x:x+16, y*16:y*16+16, z:z+16] = ids[0]; continue
                bits = max(4, (len(pal) - 1).bit_length()); per = 64 // bits
                longs = np.array(bs['data'][1], np.int64).view(np.uint64)
                idx = ((longs[:, None] >> (np.arange(per, dtype=np.uint64) * np.uint64(bits))) & np.uint64((1 << bits) - 1)).reshape(-1)[:4096].astype(int)
                s.b[x:x+16, y*16:y*16+16, z:z+16] = ids[idx].reshape(16, 16, 16).transpose(2, 0, 1)

    def id(s, name):
        if name not in s.ids: s.ids[name] = len(s.names); s.names.append(name)
        return s.ids[name]
    def get(s, x, y, z): return s.names[s.b[x - X0, y, z - Z0]]
    def set(s, x, y, z, name):
        if 0 <= x - X0 < NX and 0 <= y < NY and 0 <= z - Z0 < NZ: s.b[x - X0, y, z - Z0] = s.id(name)

    def save(s, target, original, biomes=None):
        """original: the array before editing, to find changed blocks. biomes: function (x, z) -> name or None."""
        regions = {}
        for (cx, cz), c in s.chunks.items(): regions.setdefault((cx >> 5, cz >> 5), {})[cx, cz] = c
        with zipfile.ZipFile(target, 'w', zipfile.ZIP_DEFLATED) as out:
            for (rx, rz), chunks in sorted(regions.items()):
                head, body = bytearray(8192), bytearray()
                for (cx, cz), c in sorted(chunks.items()):
                    x, z = cx * 16 - X0, cz * 16 - Z0
                    if 0 <= x < NX and 0 <= z < NZ: s._chunk(c, x, z, original, biomes)
                    data = zlib.compress(nbt.dump(c), 9); part = (len(data) + 1).to_bytes(4, 'big') + b'\x02' + data
                    part += bytes(-len(part) % 4096); i = (cx & 31) + (cz & 31) * 32
                    head[i*4:i*4+4] = (2 + len(body) // 4096).to_bytes(3, 'big') + bytes([len(part) // 4096]); body += part
                out.writestr(f'r.{rx}.{rz}.mca', bytes(head + body))

    def _chunk(s, c, x, z, original, biomes):
        kind, sections = c['sections'][1]
        have = {sec['Y'][1]: sec for sec in sections}
        for y in range(16):
            part = s.b[x:x+16, y*16:y*16+16, z:z+16]
            if y not in have:
                if not part.any(): continue
                have[y] = {'Y': (1, y), 'biomes': (10, {'palette': (9, (8, [b'minecraft:plains']))})}; sections.append(have[y])
            sec = have[y]
            for k in ('BlockLight', 'SkyLight'): sec.pop(k, None)
            used, inv = np.unique(part.transpose(1, 2, 0).reshape(-1), return_inverse=True)
            bs = {'palette': (9, (10, [state_tag(s.names[u]) for u in used]))}
            if len(used) > 1:
                bits = max(4, (len(used) - 1).bit_length()); per = 64 // bits
                n = -(-4096 // per); v = np.zeros(n * per, np.uint64); v[:4096] = inv
                longs = (v.reshape(n, per) << (np.arange(per, dtype=np.uint64) * np.uint64(bits)))
                bs['data'] = (12, tuple(np.bitwise_or.reduce(longs, axis=1).view(np.int64).tolist()))
            sec['block_states'] = (10, bs)
            if biomes: 
                cell = [biomes(x + X0 + i * 4 + 2, y * 16 + j * 4 + 2, z + Z0 + k * 4 + 2) for j in range(4) for k in range(4) for i in range(4)]
                if any(cell):
                    pal = sorted({b or 'plains' for b in cell}); tag = {'palette': (9, (8, [b'minecraft:' + p.encode() for p in pal]))}
                    if len(pal) > 1:
                        bits = (len(pal) - 1).bit_length(); per = 64 // bits; longs = []
                        for a in range(0, 64, per):
                            v = 0
                            for q, b in enumerate(cell[a:a+per]): v |= pal.index(b or 'plains') << (q * bits)
                            longs.append(v - (1 << 64) if v >> 63 else v)
                        tag['data'] = (12, tuple(longs))
                    sec['biomes'] = (10, tag)
        c.pop('Heightmaps', None); c['isLightOn'] = (1, 0)
        for key in ('starlight.light_version',): c.pop(key, None)
        if 'block_entities' in c:
            e, items = c['block_entities'][1]
            keep = [t for t in items if not (0 <= t['y'][1] < NY) or s.b[t['x'][1] - X0, t['y'][1], t['z'][1] - Z0] == original[t['x'][1] - X0, t['y'][1], t['z'][1] - Z0]]
            c['block_entities'] = (9, (e if keep else 0, keep))
