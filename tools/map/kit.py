"""Building tools: smooth noise, block palettes, protected areas and basic shapes."""
import numpy as np
from scipy import ndimage as ndi
import walk
from world import X0, Z0, NX, NY, NZ

_T = np.random.default_rng(7).random((64, 64, 64), np.float32)

def noise(x, y, z, scale, seed=0):
    out = None; p = []
    for i, c in enumerate((x, y, z)):
        c = np.asarray(c, np.float32) / scale + seed * (7.31 + i * 3.17); f = np.floor(c); t = c - f; p.append((f.astype(int), t * t * (3 - 2 * t)))
    (a, u), (b, v), (c, w) = p; r = 0
    for i in (0, 1):
        for j in (0, 1):
            for k in (0, 1): r = r + _T[(a + i) & 63, (b + j) & 63, (c + k) & 63] * (u if i else 1 - u) * (v if j else 1 - v) * (w if k else 1 - w)
    return r

def fbm(x, y, z, scale, seed=0): return (noise(x, y, z, scale, seed) + .5 * noise(x, y, z, scale / 2, seed + 11) + .25 * noise(x, y, z, scale / 4, seed + 23)) / 1.75

def rnd(x, y, z, seed=0):
    x, y, z = np.broadcast_arrays(np.asarray(x), np.asarray(y), np.asarray(z)); return _T[(x * 7 + y * 13 + z * 29 + seed) & 63, (x * 3 + z * 11 + seed * 5) & 63, (y * 17 + z * 5 + x * 23) & 63]

DEFAULT = {'grass_block': 'snowy=false', 'mycelium': 'snowy=false', 'podzol': 'snowy=false', 'deepslate': 'axis=y', 'basalt': 'axis=y', 'polished_basalt': 'axis=y', 'bone_block': 'axis=y', 'purpur_pillar': 'axis=y', 'quartz_pillar': 'axis=y',
    'verdant_froglight': 'axis=y', 'pearlescent_froglight': 'axis=y', 'ochre_froglight': 'axis=y', 'lantern': 'hanging=false,waterlogged=false', 'soul_lantern': 'hanging=false,waterlogged=false', 'iron_chain': 'axis=y,waterlogged=false', 'end_rod': 'facing=up',
    'amethyst_cluster': 'facing=up,waterlogged=false', 'lava': 'level=0', 'water': 'level=0', 'muddy_mangrove_roots': 'axis=y', 'hanging_roots': 'waterlogged=false', 'resin_block': None, 'waxed_copper_bulb': 'lit=true,powered=false', 'waxed_oxidized_copper_bulb': 'lit=true,powered=false'}
def full(name):
    if '[' in name: return name
    if name.endswith(('_log', '_wood', '_stem', '_hyphae')) and 'mushroom' not in name: return name + '[axis=y]'
    if name.endswith('_leaves'): return name + '[distance=1,persistent=true,waterlogged=false]'
    if name.endswith('_slab'): return name + '[type=bottom,waterlogged=false]'
    if name in ('red_mushroom_block', 'brown_mushroom_block', 'mushroom_stem'): return name + '[down=true,east=true,north=true,south=true,up=true,west=true]'
    if DEFAULT.get(name): return f'{name}[{DEFAULT[name]}]'
    return name

SHAPES = ('_slab', '_stairs', '_wall', '_fence', '_fence_gate', '_log', '_leaves', '_pillar', '_trapdoor')
def kind(base): return next((s for s in ('_fence_gate',) + SHAPES if base.endswith(s)), '')

class Kit:
    def __init__(s, arena):
        s.a, s.b = arena, arena.b; s.orig = arena.b.copy()
        s.seen = walk.flood(arena, walk.SEEDS.values())
        body = s.seen.copy(); body[:, 1:] |= s.seen[:, :-1]; body[:, 2:] |= s.seen[:, :-2]; s.body = body
        ring = np.zeros((3, 1, 3), bool); ring[:, 0, :] = True; s.near = ndi.binary_dilation(body, ring)
        s.nofill = np.zeros_like(body)      # must stay as it is: flight paths of the jump pads
        s.keep = np.zeros_like(body)        # blocks with a function
        s.added = np.zeros_like(body)
    def ids(s, names): return np.array([s.a.id(full(n)) for n in names], np.uint16)
    def box(s, x0, x1, y0, y1, z0, z1):
        """Slices and coordinate grids of an inclusive box."""
        x0, x1 = max(x0, X0), min(x1, X0 + NX - 1); z0, z1 = max(z0, Z0), min(z1, Z0 + NZ - 1); y0, y1 = max(y0, 0), min(y1, NY - 1)
        return (slice(x0 - X0, x1 - X0 + 1), slice(y0, y1 + 1), slice(z0 - Z0, z1 - Z0 + 1)), *np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1), np.arange(z0, z1 + 1), indexing='ij')
    def around(s, x, y, z, r, h=None): h = h or r; return s.box(int(x - r), int(x + r) + 1, int(y - h), int(y + h) + 1, int(z - r), int(z + r) + 1)
    def pick(s, palette, x, y, z, seed=0, scale=9, dither=.05):
        """Smooth patches of the palette's blocks in their given proportions. x, y, z: flat arrays."""
        names, weights = zip(*[(p, 1) if isinstance(p, str) else p for p in palette]); ids = s.ids(names)
        if len(ids) == 1 or not len(x): return np.full(len(x), ids[0], np.uint16)
        v = fbm(x, y * 1.4, z, scale, seed) + dither * (rnd(x, y, z, seed) - .5); order = np.argsort(np.argsort(v)) / len(v) if len(v) > 60 else rnd(x, y, z, seed)
        return ids[np.searchsorted(np.cumsum(weights) / sum(weights), order, side='right').clip(0, len(ids) - 1)]
    def put(s, box, mask, palette, mode='air', seed=0, scale=9, dither=.05):
        """air: only into free space away from players. over: also replaces blocks, but not where players move. force: everywhere except functional blocks."""
        sl, x, y, z = box; m = mask & ~s.keep[sl]
        if mode == 'air': m &= (s.b[sl] == 0) & ~s.near[sl] & ~s.nofill[sl]
        elif mode == 'over': m &= ~s.near[sl] & ~s.nofill[sl]
        elif mode == 'open': m &= (s.b[sl] == 0) & ~s.nofill[sl]
        v = s.b[sl]; v[m] = s.pick(palette, x[m], y[m], z[m], seed, scale, dither); s.added[sl] |= m; return m
    def clear(s, box, mask): sl = box[0]; m = mask & ~s.keep[sl]; s.b[sl][m] = 0
    def reskin(s, box, mapping, mask=None, seed=0, scale=7):
        """Exchanges materials and keeps every shape. mapping: old name -> palette."""
        sl, x, y, z = box; v = s.b[sl]; m0 = ~s.keep[sl] if mask is None else mask & ~s.keep[sl]; names = s.a.names
        for i in np.unique(v):
            base, _, props = names[i].partition('['); to = mapping.get(base)
            if not to: continue
            m = m0 & (v == i); k = kind(base); out = []
            for p in to:
                n, w = (p, 1) if isinstance(p, str) else p
                out.append((n + ('[' + props if props and kind(n) == k and k else ''), w))
            v[m] = s.pick(out, x[m], y[m], z[m], seed, scale)
    def set(s, x, y, z, name, mode='force'):
        i = (int(x) - X0, int(y), int(z) - Z0)
        if not (0 <= i[0] < NX and 0 <= i[1] < NY and 0 <= i[2] < NZ) or s.keep[i] or mode != 'force' and (s.b[i] or s.nofill[i] or mode == 'air' and s.near[i]): return
        s.b[i] = s.a.id(full(name)); s.added[i] = True
    def get(s, x, y, z): return s.a.names[s.b[int(x) - X0, int(y), int(z) - Z0]]
    def line(s, p, q, r, palette, mode='air', seed=0, r2=None):
        """A round beam that may taper from r to r2."""
        p, q = np.array(p, float), np.array(q, float); r2 = r if r2 is None else r2; lo, hi = np.minimum(p, q) - max(r, r2) - 1, np.maximum(p, q) + max(r, r2) + 1
        bx = s.box(int(lo[0]), int(hi[0]), int(lo[1]), int(hi[1]), int(lo[2]), int(hi[2])); _, x, y, z = bx; d = q - p; L = max(d @ d, 1e-6)
        t = (((x + .5 - p[0]) * d[0] + (y + .5 - p[1]) * d[1] + (z + .5 - p[2]) * d[2]) / L).clip(0, 1)
        e = (x + .5 - p[0] - t * d[0]) ** 2 + (y + .5 - p[1] - t * d[1]) ** 2 + (z + .5 - p[2] - t * d[2]) ** 2
        s.put(bx, e <= np.maximum(r + (r2 - r) * t, .5) ** 2, palette, mode, seed)
    def ball(s, c, r, palette, mode='air', seed=0, rough=0):
        r = np.broadcast_to(np.array(r, float), 3); bx = s.box(*[int(v) for i in range(3) for v in (c[i] - r[i] - 2, c[i] + r[i] + 2)]); _, x, y, z = bx
        d = np.sqrt(((x + .5 - c[0]) / r[0]) ** 2 + ((y + .5 - c[1]) / r[1]) ** 2 + ((z + .5 - c[2]) / r[2]) ** 2)
        if rough: d = d + rough * (fbm(x, y, z, 6, seed) - .5) * 2
        s.put(bx, d <= 1, palette, mode, seed)
    def connect(s):
        """Joins the walls, fences and bars that were added."""
        names = s.a.names; base = [n.partition('[')[0] for n in names]; nope = ('_slab', '_stairs', '_leaves', '_pane', 'cobweb', 'lantern', 'chain', 'torch', 'vine', 'cluster', '_rod', 'carpet', 'water', 'lava', '_head', 'plate', 'sign', 'barrier', 'roots', 'web', 'grass', 'fern', 'flower')
        solid = np.array([i > 0 and not b.endswith(('_wall', '_fence', '_bars', '_fence_gate')) and not (any(k in b for k in nope) and b != 'grass_block') for i, b in enumerate(base)])
        for x, y, z in np.argwhere(s.added & (s.b > 0)):
            b = base[s.b[x, y, z]]
            if not b.endswith(('_wall', '_fence', '_bars', '_pane')): continue
            wall = b.endswith('_wall'); link = {}
            for d, dx, dz in (('east', 1, 0), ('north', 0, -1), ('south', 0, 1), ('west', -1, 0)):
                n = s.b[x + dx, y, z + dz]; link[d] = bool(solid[n] or base[n].endswith(b[b.rindex('_'):]))
            if wall:
                up = not (link['east'] and link['west'] and not link['north'] and not link['south'] or link['north'] and link['south'] and not link['east'] and not link['west']) or s.b[x, y + 1, z] > 0
                p = ','.join(f"{d}={'low' if v else 'none'}" for d, v in link.items() if d in ('east', 'north', 'south')) + f",up={str(up).lower()},waterlogged=false,west={'low' if link['west'] else 'none'}"
            else: p = f"east={str(link['east']).lower()},north={str(link['north']).lower()},south={str(link['south']).lower()},waterlogged=false,west={str(link['west']).lower()}"
            n = f'{b}[{p}]'; new = n not in s.a.ids; s.b[x, y, z] = s.a.id(n)
            if new: names = s.a.names; base.append(b); solid = np.append(solid, False)
