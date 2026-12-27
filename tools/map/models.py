"""Resolves block states to textured boxes with the game's own model files, for the preview renderer."""
import functools, json, struct, zipfile

class Models:
    def __init__(s, jar):
        s.z = zipfile.ZipFile(jar); s.files = set(s.z.namelist()); s.tex = {}; s.cache = {}
    @functools.lru_cache(None)
    def json(s, path):
        p = 'assets/minecraft/' + path + '.json'; return json.loads(s.z.read(p)) if p in s.files else None
    @functools.lru_cache(None)
    def model(s, name):
        name = name.split(':')[-1]; m = s.json('models/' + name)
        if m is None: return {}, []
        tex, el = s.model(m['parent']) if 'parent' in m else ({}, [])
        t = {k: (v['sprite'] if isinstance(v, dict) else v) for k, v in m.get('textures', {}).items()}
        return {**tex, **t}, m.get('elements', el)
    def texture(s, tex, ref):
        for _ in range(9):
            if not ref.startswith('#'): break
            ref = tex.get(ref[1:], 'missing')
        ref = ref.split(':')[-1]
        return s.tex.setdefault(ref, len(s.tex)) if f'assets/minecraft/textures/{ref}.png' in s.files else -1
    def elements(s, state):
        """[(rx, ry, from, to, axis, angle, origin, rescale, [(face, texture, uv, uvrot, tint)])]"""
        base, _, p = state.partition('['); props = dict(q.split('=') for q in p[:-1].split(',')) if p else {}
        bs = s.json('blockstates/' + base); picks = []
        if not bs: return []
        def ok(w):
            if 'OR' in w: return any(ok(x) for x in w['OR'])
            if 'AND' in w: return all(ok(x) for x in w['AND'])
            return all(props.get(k, 'false') in str(v).lower().split('|') for k, v in w.items())
        if 'variants' in bs:
            best = max(bs['variants'].items(), key=lambda kv: sum(1 if props.get(q.split('=')[0]) == q.split('=')[1] else -1 for q in kv[0].split(',') if '=' in q), default=None)
            if best: picks = [best[1]]
        else: picks = [q['apply'] for q in bs['multipart'] if 'when' not in q or ok(q['when'])]
        out = []
        for v in picks:
            v = v[0] if isinstance(v, list) else v; tex, el = s.model(v['model'])
            for e in el:
                r = e.get('rotation') or {}; axis, angle = r.get('axis', 'y'), r.get('angle', 0)
                for a in 'xyz':
                    if r.get(a): axis, angle = a, r[a]
                faces = []
                for d, f in e['faces'].items():
                    a, b = e['from'], e['to']
                    uv = f.get('uv') or {'up': [a[0], a[2], b[0], b[2]], 'down': [a[0], 16 - b[2], b[0], 16 - a[2]], 'north': [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]], 'south': [a[0], 16 - b[1], b[0], 16 - a[1]],
                          'west': [a[2], 16 - b[1], b[2], 16 - a[1]], 'east': [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]]}[d]
                    faces.append((['west', 'east', 'down', 'up', 'north', 'south'].index(d), s.texture(tex, f['texture']), uv, f.get('rotation', 0), 'tintindex' in f))
                out.append((v.get('x', 0), v.get('y', 0), e['from'], e['to'], axis, angle, r.get('origin', [8, 8, 8]), r.get('rescale', False), faces))
        return out

LIGHT = {'sea_lantern': 15, 'glowstone': 15, 'shroomlight': 15, 'lava': 15, 'jack_o_lantern': 15, 'beacon': 15, 'lantern': 15, 'campfire': 15, 'fire': 15, 'end_rod': 14, 'torch': 14, 'wall_torch': 14, 'crying_obsidian': 10,
    'soul_lantern': 10, 'soul_torch': 10, 'soul_wall_torch': 10, 'soul_fire': 10, 'soul_campfire': 10, 'glow_lichen': 7, 'magma_block': 3, 'amethyst_cluster': 5, 'large_amethyst_bud': 4, 'enchanting_table': 7, 'ender_chest': 7, 'brown_mushroom': 1, 'end_portal_frame': 1, 'dragon_egg': 1, 'sculk_sensor': 1, 'sculk_catalyst': 6, 'firefly_bush': 2, 'end_gateway': 15}
def light(state):
    n = state.partition('[')[0]
    if 'lit=false' in state: return 0
    if n.endswith('froglight') or n.endswith('copper_lantern'): return 15
    if n.endswith('copper_bulb'): return {'e': 12, 'w': 8, 'o': 4}.get(n.replace('waxed_', '')[0], 15) if 'copper_bulb' != n.replace('waxed_', '') else 15
    if n.endswith('copper_torch'): return 14
    if n.startswith('cave_vines'): return 14 if 'berries=true' in state else 0
    if n == 'sea_pickle': return 6 + 3 * (int(state.split('pickles=')[1][0]) - 1) if 'waterlogged=true' in state else 0
    if n == 'redstone_lamp': return 15 if 'lit=true' in state else 0
    if n == 'light': return int(state.split('level=')[1].split(',')[0].rstrip(']'))
    if n == 'respawn_anchor': return 15 if 'charges=4' in state else 0
    if n == 'candle' or n.endswith('_candle'): return 3 * int(state.split('candles=')[1][0]) if 'lit=true' in state else 0
    return LIGHT.get(n, 0)

FALLBACK = {'chest': ((1, 0, 1), (15, 14, 15), 0x8A5A20), 'trapped_chest': ((1, 0, 1), (15, 14, 15), 0x8A5A20), 'ender_chest': ((1, 0, 1), (15, 14, 15), 0x20333A)}
def fallback(state):
    n = state.partition('[')[0]
    if n == 'water': return ((0, 0, 0), (16, 14.2, 16), 0x3F76E4)
    if n == 'lava': return ((0, 0, 0), (16, 14.2, 16), 0xE8761C)
    if n in FALLBACK: return FALLBACK[n]
    if n.endswith('_head') or n.endswith('_skull'): return ((4, 0, 4), (12, 8, 12), 0x9A7A5A)
    if 'banner' in n: return ((3, 0, 7), (13, 16, 9), 0xC05050)
    if n.endswith('wall_sign'):
        f = state.split('facing=')[1][:4]; return {'nort': ((0, 4, 14), (16, 12, 16)), 'sout': ((0, 4, 0), (16, 12, 2)), 'west': ((14, 4, 0), (16, 12, 16)), 'east': ((0, 4, 0), (2, 12, 16))}[f] + (0xA08050,)
    if n.endswith('sign'): return ((1, 6, 7), (15, 14, 9), 0xA08050)
    return None

def tint(state):
    n = state.partition('[')[0]
    if n in ('birch_leaves',): return 0x80A755
    if n == 'spruce_leaves': return 0x619961
    if n == 'mangrove_leaves': return 0x92C648
    if n == 'lily_pad': return 0x208030
    if 'leaves' in n or n == 'vine': return 0x59AE30
    if n in ('short_grass', 'tall_grass', 'fern', 'large_fern', 'grass_block', 'sugar_cane', 'bush'): return 0x79C05A
    return 0xFFFFFF

def export(arena, jar, path):
    """Writes blocks, models and textures in one binary file for Render.java."""
    m = Models(jar); o = [struct.pack('>6i', arena.b.shape[0], arena.b.shape[1], arena.b.shape[2], 928, -784, 0)]
    body = []
    for state in arena.names:
        el = m.elements(state); fb = fallback(state) if not any(e[8] for e in el) else None
        clear = state.partition('[')[0] in ('air', 'cave_air', 'barrier', 'light', 'structure_void')
        if clear: el, fb = [], None
        body.append(struct.pack('>2i', light(state), tint(state)))
        if fb: el = [(0, 0, fb[0], fb[1], 'y', 0, (8, 8, 8), False, [(i, -2 - fb[2], (0, 0, 16, 16), 0, False) for i in range(6)])]
        body.append(struct.pack('>i', len(el)))
        for rx, ry, a, b, ax, an, og, rs, faces in el:
            body.append(struct.pack('>2i6fif3f?', rx, ry, *a, *b, 'xyz'.index(ax), an, *og, bool(rs)))
            t = {f[0]: f for f in faces}
            for i in range(6):
                f = t.get(i)
                body.append(struct.pack('>i4fi?', *( (f[1], *f[2], f[3], f[4]) if f else (-1, 0, 0, 0, 0, 0, False))))
    with open(path, 'wb') as f:
        f.write(o[0]); f.write(struct.pack('>i', len(arena.names))); f.write(b''.join(body)); f.write(struct.pack('>i', len(m.tex)))
        for t in m.tex: d = m.z.read(f'assets/minecraft/textures/{t}.png'); f.write(struct.pack('>i', len(d)) + d)
        f.write(arena.b.astype('>u2').tobytes())
