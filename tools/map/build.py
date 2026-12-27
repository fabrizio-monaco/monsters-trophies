"""Builds the modern arena from the classic one. Usage: build.py <classic.zip> <modern.zip> [preview.bin]
Everything players stand on or walk through keeps its place; walk.py checks that at the end."""
import math, sys, time
import numpy as np
from scipy import ndimage as ndi
import models, walk, world
from kit import Kit, fbm, noise, rnd, full
from world import X0, Z0

T0 = time.time()
A = world.Arena(sys.argv[1]); K = Kit(A)
rng = np.random.default_rng(2015)
def log(t): print(f'{time.time() - T0:5.1f}s {t}', flush=True)

# ---- themes ------------------------------------------------------------------------------------
class Theme:
    def __init__(s, **k): s.__dict__.update(k)
SLIME = Theme(id='slime', c=(1081, -605), out=(1, 1), ground=[('moss_block', 5), ('grass_block', 4), ('mossy_cobblestone', 1), ('podzol', 1), ('lime_terracotta', 1)],
    rock=[('mossy_cobblestone', 2), ('tuff', 3), ('packed_mud', 2), ('moss_block', 2), ('stone', 2), ('muddy_mangrove_roots', 1)], deep=[('tuff', 3), ('deepslate', 3), ('mossy_cobblestone', 1), ('prismarine', 1)],
    brick=[('mossy_stone_bricks', 3), ('tuff_bricks', 3), ('stone_bricks', 1), ('chiseled_tuff_bricks', .4)], slab='mossy_stone_brick_slab', stairs='mossy_stone_brick_stairs', wall='mossy_stone_brick_wall', fence='mangrove_fence', log='mangrove_log', planks='mangrove_planks',
    lamp='verdant_froglight', glass='lime_stained_glass', accent=[('lime_wool', 1), ('slime_block', 1)], crystal=[('emerald_block', 1), ('verdant_froglight', 2), ('lime_stained_glass', 2)], plants=['short_grass', 'fern', 'short_grass', 'moss_carpet', 'azalea', 'bush'], biome='swamp')
SPIDER = Theme(id='cave_spider', c=(1012, -674), out=(-1, -1), ground=[('mycelium', 5), ('podzol', 3), ('rooted_dirt', 2), ('sculk', 1), ('coarse_dirt', 2)],
    rock=[('deepslate', 3), ('tuff', 2), ('rooted_dirt', 2), ('cobbled_deepslate', 2), ('mud', 1)], deep=[('deepslate', 4), ('cobbled_deepslate', 2), ('blackstone', 2), ('sculk', 1)],
    brick=[('deepslate_bricks', 3), ('deepslate_tiles', 3), ('cracked_deepslate_bricks', 1), ('chiseled_deepslate', .4)], slab='deepslate_tile_slab', stairs='deepslate_tile_stairs', wall='deepslate_brick_wall', fence='warped_fence', log='dark_oak_log', planks='dark_oak_planks',
    lamp='sea_lantern', glass='blue_stained_glass', accent=[('red_mushroom_block', 1), ('blue_wool', 1)], crystal=[('sea_lantern', 2), ('blue_stained_glass', 2), ('blue_ice', 1)], plants=['red_mushroom', 'brown_mushroom', 'fern', 'cobweb', 'brown_mushroom', 'dead_bush'], biome='dark_forest')
BLAZE = Theme(id='blaze', c=(1081, -674), out=(1, -1), ground=[('netherrack', 4), ('blackstone', 3), ('crimson_nylium', 2), ('nether_bricks', 2), ('smooth_basalt', 2)],
    rock=[('netherrack', 4), ('blackstone', 3), ('basalt', 2), ('smooth_basalt', 2), ('magma_block', 1)], deep=[('blackstone', 4), ('basalt', 3), ('smooth_basalt', 2), ('magma_block', 1), ('gilded_blackstone', .4)],
    brick=[('nether_bricks', 3), ('polished_blackstone_bricks', 3), ('red_nether_bricks', 2), ('cracked_nether_bricks', 1), ('chiseled_nether_bricks', .4)], slab='nether_brick_slab', stairs='nether_brick_stairs', wall='nether_brick_wall', fence='nether_brick_fence', log='polished_basalt', planks='red_nether_bricks',
    lamp='shroomlight', glass='orange_stained_glass', accent=[('gold_block', 1), ('ochre_froglight', 1)], crystal=[('shroomlight', 2), ('orange_stained_glass', 2), ('gold_block', 1)], plants=['crimson_roots', 'crimson_fungus', 'crimson_roots', 'dead_bush'], biome='crimson_forest')
ENDER = Theme(id='enderman', c=(1012, -605), out=(-1, 1), ground=[('end_stone', 7), ('end_stone_bricks', 2), ('smooth_sandstone', 1), ('purpur_block', .7), ('obsidian', .5)],
    rock=[('end_stone', 7), ('sandstone', 2), ('end_stone_bricks', 1)], deep=[('end_stone', 4), ('end_stone_bricks', 1), ('purpur_block', 1.5), ('amethyst_block', 1), ('obsidian', 2), ('crying_obsidian', .4)],
    brick=[('end_stone_bricks', 4), ('purpur_block', 3), ('purpur_pillar', 1), ('obsidian', .7)], slab='purpur_slab', stairs='purpur_stairs', wall='end_stone_brick_wall', fence='crimson_fence', log='purpur_pillar', planks='purpur_block',
    lamp='pearlescent_froglight', glass='purple_stained_glass', accent=[('purpur_block', 1), ('amethyst_block', 1)], crystal=[('amethyst_block', 3), ('pearlescent_froglight', 1), ('purple_stained_glass', 2)], plants=['chorus_flower[age=5]', 'end_rod', 'amethyst_cluster'], biome='warped_forest')
TEAMS = (SLIME, SPIDER, BLAZE, ENDER)
CENTER = (1046, -639)

# ---- protected blocks --------------------------------------------------------------------------
def protect():
    for i, n in enumerate(A.names):
        b = n.partition('[')[0]
        if b.endswith(('chest', 'sign', 'pressure_plate')) or b in ('enchanting_table', 'diamond_block', 'ladder', 'wet_sponge', 'emerald_block', 'player_head', 'player_wall_head', 'emerald_ore', 'lapis_ore', 'diamond_ore', 'gold_block'): K.keep |= A.b == i
    for x, y, z, up in ((1047, 88, -639, 40), (976, 64, -543, 22), (1004, 91, -737, 16), (1144, 89, -613, 16), (1014, 82, -660, 10), (1016, 82, -619, 10), (1083, 82, -619, 10), (1085, 82, -660, 10)):
        r = 4 if up == 40 else 3; K.nofill[x - X0 - r:x - X0 + r + 1, y:y + up, z - Z0 - r:z - Z0 + r + 1] = True
    K.nofill[1008 - X0:1027 - X0, 84:128, -643 - Z0:-626 - Z0] = True; K.nofill[1067 - X0:1086 - X0, 84:128, -645 - Z0:-628 - Z0] = True  # gliding down from the island
    K.nofill[1039 - X0:1055 - X0, 83:96, -672 - Z0:-605 - Z0] = True  # here players build their bridges
    lapis = A.b == A.ids['lapis_block']
    for t in TEAMS: lapis[t.c[0] - 17 - X0:t.c[0] + 18 - X0, :, t.c[1] - 17 - Z0:t.c[1] + 18 - Z0] = False
    K.keep |= lapis; print('bridge heads', [tuple(int(v) for v in p + [X0, 0, Z0]) for p in np.argwhere(lapis)][:12])
    for x, y, z, yaw, pitch in ((1102, 148, -672, 55, 30), (1078, 86, -610, -32, 46), (1016, 85, -670, 134, 9), (982, 89, -674, 60, 35), (1000, 90, -719, -140, 22), (1090, 73, -605, 90, 0), (1049, 90, -613, 36, 40), (1018, 134, -606, -139, 0), (1045, 156, -646, -17, 1), (1081, 83, -609, -45, 13)):  # camera tour
        a, b = math.radians(yaw), math.radians(pitch)
        for d in np.arange(-3, 13, 1.0): i, j, k = int(x - math.sin(a) * math.cos(b) * d) - X0, int(y - math.sin(b) * d), int(z + math.cos(a) * math.cos(b) * d) - Z0; K.nofill[i-2:i+3, j-2:j+3, k-2:k+3] = True
    for x, z in ((1012, -674), (1081, -674), (1012, -605), (1081, -605)): K.keep[x - X0, 81, z - Z0] = True

# ---- terrain -----------------------------------------------------------------------------------
def underside(box_, palette, deep, seed, depth=1.3, limit=30, top=999, crystals=None):
    """Lets hanging rock grow below everything solid in the area."""
    sl, x, y, z = K.box(*box_); v = K.b[sl] > 0; v &= y <= top; foot = v.any(1); low = np.where(foot, v.argmax(1), 0) + box_[2]
    edge = ndi.distance_transform_edt(np.pad(foot, 1))[1:-1, 1:-1]; X, Z_ = x[:, 0, :], z[:, 0, :]
    d = np.minimum(limit, edge ** 1.15 * depth * (.35 + 1.5 * fbm(X, 0, Z_, 7, seed) ** 1.3)) + 2.5 * (noise(X, 0, Z_, 2.2, seed + 5) > .74) * np.minimum(edge, 4)
    bottom = np.maximum(41, low - d); m = foot[:, None, :] & (y < low[:, None, :]) & (y >= bottom[:, None, :])
    f = (low[:, None, :] - y) / np.maximum(d[:, None, :], 1)
    K.put((sl, x, y, z), m & (f < .55 + .3 * (noise(x, y, z, 5, seed) - .5)), palette, 'air', seed); K.put((sl, x, y, z), m, deep, 'air', seed + 1)
    if crystals is not None:
        tips = np.argwhere(foot & (d > 8) & (rnd(X, 3, Z_, seed) > .955))
        for i, k in tips[:14]: K.line((X[i, k] + .5, bottom[i, k] + 1, Z_[i, k] + .5), (X[i, k] + rng.uniform(-2, 3), max(42, bottom[i, k] - rng.integers(3, 7)), Z_[i, k] + rng.uniform(-2, 3)), 1.2, crystals, 'air', seed, .4)

EARTH = {'red_mushroom_block', 'brown_mushroom_block', 'nether_bricks', 'netherrack', 'obsidian', 'end_stone', 'lime_wool', 'slime_block', 'polished_andesite', 'soul_sand', 'gravel', 'green_wool', 'terracotta', 'dirt', 'bedrock', 'nether_quartz_ore', 'red_terracotta', 'end_stone_bricks', 'lime_terracotta', 'lapis_block', 'stone', 'grass_block', 'cobblestone', 'glowstone'} 
def solid_ids(names): return np.array([n.partition('[')[0] in names for n in A.names])

def soil(box_, theme, seed, extra=()):
    """New ground on every earth block: a living surface, then rock, then darker rock."""
    bx = K.box(*box_); sl, x, y, z = bx; v = K.b[sl]; e = solid_ids(EARTH | set(extra))[v] & (K.orig[sl] == v); above = np.zeros_like(e); above[:, :-1] = v[:, 1:] > 0; above[:, -1] = True
    roof = ndi.uniform_filter1d((v > 0).astype(np.float32), 5, axis=1, origin=-2) * 5; top = e & ~(solid_ids(EARTH | set(extra))[np.roll(v, -1, 1)])
    K.put(bx, top, theme.ground, 'force', seed, 8); K.put(bx, e & ~top & (roof < 4.8), theme.rock, 'force', seed + 1, 7); K.put(bx, e & ~top & (roof >= 4.8), theme.rock + theme.deep, 'force', seed + 2, 8)

def base_island(t, seed):
    cx, cz = t.c; bx = K.box(cx - 44, cx + 44, 41, 118, cz - 44, cz + 44); sl, x, y, z = bx; dx, dz = x - cx, z - cz; r = np.hypot(dx, dz)
    X, Z_ = x[:, 0, :], z[:, 0, :]; R = r[:, 0, :]; n2 = fbm(X, 0, Z_, 9, seed)
    body = 81 - np.maximum(0, 1 - (R / (17.3 + 2.4 * (fbm(X, 9, Z_, 6, seed) - .5))) ** 2.2) * 40 * (.45 + 1.0 * n2) - 3 * (noise(X, 0, Z_, 2.3, seed) > .72)
    ripple = 1.3 * np.sin(y * .8 + 5 * noise(x, y, z, 12, seed)); rock = (R < 17.8)[:, None, :] & (y <= 80) & (r < 17.4 + ripple - np.maximum(0, 74 - y) * .12) & (y >= body[:, None, :])
    K.put(bx, rock & (y > 66 + 6 * noise(x, y, z, 9, seed)), t.rock, 'air', seed); K.put(bx, rock, t.deep, 'air', seed + 1)
    # the crag behind the base that carries the landmark
    ox, oz = t.out[0] * .7071, t.out[1] * .7071; f = dx * ox + dz * oz; s = -dx * oz + dz * ox; q = np.sqrt(((f - 27) / 13.5) ** 2 + (s / 14.5) ** 2); q2 = q[:, 0, :] + .28 * (fbm(X, 3, Z_, 8, seed + 3) - .5)
    top = np.minimum(97, 86 + 26 * (1 - q2) + 2 * np.round(1.5 * noise(X, 5, Z_, 7, seed))); low = 80 - 36 * np.maximum(0, 1 - np.maximum(q2, 0) ** 1.8) * (.5 + fbm(X, 0, Z_, 8, seed + 4))
    crag = (q2 < 1)[:, None, :] & (r > 16.6) & (y <= top[:, None, :]) & (y >= low[:, None, :])
    surf = crag & (y > top[:, None, :] - 1); K.put(bx, surf, t.ground, 'air', seed + 2); K.put(bx, crag & (y > 68 + 5 * noise(x, y, z, 8, seed)), t.rock, 'air', seed + 6); K.put(bx, crag, t.deep, 'air', seed + 7)
    for _ in range(9):
        a, d = rng.uniform(0, 6.28), rng.uniform(3, 15); px, pz = cx + math.cos(a) * d, cz + math.sin(a) * d; col = np.nonzero(K.b[int(px) - X0, 41:81, int(pz) - Z0])[0]
        if len(col): y0 = 41 + col[0]; K.line((px, y0 + 2, pz), (px + rng.uniform(-3, 3), max(42, y0 - rng.integers(4, 9)), pz + rng.uniform(-3, 3)), 1.5, t.crystal, 'air', seed, .4)
    return ox, oz

def base_floor(t, seed):
    """Clears the old decoration and paves a plaza with roads to gates and bridges."""
    cx, cz = t.c; bx = K.box(cx - 16, cx + 16, 81, 108, cz - 16, cz + 16); sl, x, y, z = bx; r = np.hypot(x - cx, z - cz)
    names = [n.partition('[')[0] for n in A.names]; lamp = np.array([n in ('sea_lantern', 'dark_oak_fence') for n in names])[K.b[sl]] & (r > 12.6) & (y < 88)
    K.clear(bx, (y >= 82) & (r < 15.4) & ~lamp)
    f = y == 81; road = f & (r < 15.6) & ((abs(x - cx) <= 1) | (abs(z - cz) <= 1)); plaza = f & (r < 5.3)
    K.put(bx, f & (r < 15.6) & (K.b[sl] > 0), t.ground, 'force', seed + 9, 6)
    ragged = noise(x, y, z, 2.5, seed) > .3; K.put(bx, road & ragged, t.brick, 'force', seed + 3, 5); K.put(bx, plaza, t.brick, 'force', seed + 4, 4); K.put(bx, f & (abs(r - 5.4) < .55), [t.planks], 'force')
    for a in range(8):
        ang = math.pi / 8 + a * math.pi / 4; px, pz = round(cx + math.cos(ang) * 4.3), round(cz + math.sin(ang) * 4.3); K.set(px, 81, pz, t.lamp)
    # glowing puddles under coloured glass
    for a in range(4):
        ang = math.pi / 4 + a * math.pi / 2 + rng.uniform(-.25, .25); px, pz = cx + math.cos(ang) * 12.6, cz + math.sin(ang) * 12.6; e = np.hypot(x - px, z - pz) + 1.4 * noise(x, y, z, 3, seed + a)
        K.put(bx, f & (e < 2.1) & (r < 14.6), [t.glass], 'force'); lo = K.box(cx - 16, cx + 16, 80, 80, cz - 16, cz + 16); K.put(lo, (e < 2.1)[:, :1, :] & (r[:, :1, :] < 14.6), [t.lamp], 'force')
    K.reskin(K.box(cx - 21, cx + 21, 81, 96, cz - 21, cz + 21), {'sea_lantern': [t.lamp], 'dark_oak_fence': [t.fence]})

def plants(t, seed, count=60):
    cx, cz = t.c
    for _ in range(count):
        a, d = rng.uniform(0, 6.28), rng.uniform(6.3, 14.6); x, z = int(cx + math.cos(a) * d), int(cz + math.sin(a) * d)
        if abs(x - cx) <= 2 or abs(z - cz) <= 2 or K.get(x, 82, z) != 'air': continue
        g = K.get(x, 81, z); p = t.plants[rng.integers(len(t.plants))]
        if 'glass' in g or 'brick' in g: continue
        soft = g.partition('[')[0] in ('moss_block', 'grass_block', 'podzol', 'mycelium', 'rooted_dirt', 'coarse_dirt', 'crimson_nylium')
        if t is ENDER and p.startswith('chorus') and not g.startswith('end_stone'): continue
        if soft or p in ('end_rod', 'amethyst_cluster', 'moss_carpet', 'cobweb') or t is ENDER: K.set(x, 82, z, p)

# ---- quadrants of each base: cover to fight around ----------------------------------------------
def quads(t): return [(t.c[0] + sx * 7.5, t.c[1] + sz * 7.5, sx, sz) for sx, sz in ((1, 1), (-1, 1), (-1, -1), (1, -1))]

def tree(x, y, z, h, log_, leaves, seed, spread=4, vines=None):
    lean = rng.uniform(-1.5, 1.5, 2); K.line((x, y, z), (x + lean[0], y + h, z + lean[1]), 1.15, [log_], 'open', seed, .7)
    for i in range(4): a = i * 1.57 + rng.uniform(0, 1); K.line((x, y + .5, z), (x + math.cos(a) * 2.3, y - .6, z + math.sin(a) * 2.3), .7, [log_], 'open', seed)
    for i in range(5):
        a = i * 1.257 + rng.uniform(-.4, .4); q = (x + lean[0] + math.cos(a) * spread * .7, y + h + rng.uniform(-.5, 1.5), z + lean[1] + math.sin(a) * spread * .7)
        K.line((x + lean[0] * .7, y + h * .7, z + lean[1] * .7), q, .6, [log_], 'open', seed); K.ball(q, (spread * .62, 1.9, spread * .62), leaves, 'open', seed + i, .35)
    K.ball((x + lean[0], y + h + 1.7, z + lean[1]), (spread * .75, 2.1, spread * .75), leaves, 'open', seed + 9, .3)
    if vines:
        for _ in range(26):
            a, d = rng.uniform(0, 6.28), rng.uniform(1.5, spread * 1.25); vx, vz = int(x + math.cos(a) * d), int(z + math.sin(a) * d); y1 = int(y + h + 4)
            while y1 > y + 3 and K.get(vx, y1, vz) == 'air': y1 -= 1
            if y1 > y + 4:
                k = min(rng.integers(1, 5), y1 - y - 3)
                for i in range(1, k + 1): K.set(vx, y1 - i, vz, vines[0] if i < k else vines[1], 'open')

BERRY = ('cave_vines_plant[berries=true]', 'cave_vines[age=25,berries=true]'); MOSS = ('pale_hanging_moss[tip=false]', 'pale_hanging_moss[tip=true]')

def mushroom(x, y, z, h, r, cap, seed, dome=True):
    K.line((x, y - .5, z), (x, y + h, z), .9 if r < 5 else 1.3, ['mushroom_stem'], 'open', seed); bx = K.around(x, y + h, z, r + 2, 6); _, X, Y, Z_ = bx; d = np.hypot(X + .5 - x, Z_ + .5 - z)
    e = (Y - y - h) - (2.6 * np.sqrt(np.maximum(0, 1 - (d / r) ** 2)) if dome else .4 + .0 * d); K.put(bx, (d < r) & (abs(e) < .85), cap, 'open', seed, 3)
    K.put(bx, (d < r - 1) & (abs(Y - y - h + (0 if dome else 1)) < .5) & (rnd(X, Y, Z_, seed) > .82), ['shroomlight'], 'open')
    if dome: K.put(bx, (d >= r - 1.1) & (d < r) & (Y == int(y + h) - 1), cap, 'open')

def blob(x, y, z, r, seed):
    """A small slime made of coloured glass with a glowing heart."""
    bx = K.around(x, y + r, z, r + 1); _, X, Y, Z_ = bx; m = np.maximum(np.maximum(abs(X + .5 - x), abs(Z_ + .5 - z)), abs(Y + .5 - y - r)); K.put(bx, m <= r, ['lime_stained_glass'], 'open'); K.put(bx, m <= r - 1, [('slime_block', 3), ('verdant_froglight', 1)], 'over' if False else 'force', seed)

def decorate_slime(t, seed):
    q = quads(t); tree(q[0][0], 82, q[0][1], 7, 'mangrove_log', [('mangrove_leaves', 3), ('azalea_leaves', 1), ('flowering_azalea_leaves', 1)], seed, 4.4, BERRY); tree(q[2][0], 82, q[2][1], 8, 'mangrove_log', [('mangrove_leaves', 3), ('azalea_leaves', 1)], seed + 1, 4.4, BERRY)
    blob(q[1][0], 82, q[1][1], 2.5, seed); blob(q[1][0] + 3.5, 82, q[1][1] - 1, 1.1, seed); blob(q[3][0], 82, q[3][1], 2, seed); K.ball((q[3][0] + 3.5, 82, q[3][1] + 2), (1.8, 1.6, 1.6), t.rock, 'open', seed, .3); K.ball((q[1][0] - 2, 82, q[1][1] + 4), (2, 1.5, 1.6), t.rock, 'open', seed, .3)

def decorate_spider(t, seed):
    q = quads(t); mushroom(q[0][0], 82, q[0][1], 6, 4.6, ['red_mushroom_block'], seed); mushroom(q[2][0], 82, q[2][1], 8, 5, ['red_mushroom_block'], seed + 1); mushroom(q[1][0], 82, q[1][1], 5, 4, ['brown_mushroom_block'], seed + 2, False); mushroom(q[1][0] - 3.6, 82, q[1][1] + 3, 3, 2.6, ['brown_mushroom_block'], seed + 5, False)
    for x, z, r in ((q[3][0], q[3][1], 1.9), (q[3][0] + 3, q[3][1] - 1.5, 1.4), (q[3][0] - .5, q[3][1] - 3.3, 1.3)): K.ball((x, 82 + r * .9, z), (r, r * 1.35, r), [('white_wool', 2), ('pale_moss_block', 1), ('cobweb', 1)], 'open', seed)
    for a, b in ((q[0], q[3]), (q[2], q[1]), (q[2], q[3])):
        for i in range(1, 22): f = i / 22; K.set(a[0] + (b[0] - a[0]) * f, 88.6 - 2.6 * math.sin(math.pi * f), a[1] + (b[1] - a[1]) * f, 'cobweb', 'open')

def column(x, z, y0, y1, palette, cap=None):
    for y in range(y0, y1):
        for dx, dz in ((0, 0), (1, 0), (0, 1), (1, 1)): K.put(K.box(x + dx, x + dx, y, y, z + dz, z + dz), np.ones((1, 1, 1), bool), palette, 'open', y)
    if cap: [K.set(x + dx, y1, z + dz, cap, 'open') for dx, dz in ((0, 0), (1, 0), (0, 1), (1, 1))]

def decorate_blaze(t, seed):
    q = quads(t)
    for x, z, sx, sz in (q[0], q[2]):  # lava fountains
        bx = K.around(x, 83, z, 4, 3); _, X, Y, Z_ = bx; d = np.hypot(X + .5 - x, Z_ + .5 - z); K.put(bx, (d < 3.4) & (Y >= 82) & (Y <= 83), t.brick, 'open', seed, 3); K.put(bx, (d < 2.4) & (Y == 82), ['lava'], 'force'); K.put(bx, (d < 2.4) & (Y == 83), ['orange_stained_glass'], 'force'); K.put(bx, (d < .8) & (Y >= 82) & (Y <= 86), ['chiseled_polished_blackstone'], 'force')
        K.set(x - .5, 87, z - .5, 'shroomlight'); K.put(bx, (d >= 2.4) & (d < 3.4) & (Y == 84) & (rnd(X, 1, Z_, seed) > .55), ['nether_brick_slab'], 'open')
    for x, z, sx, sz in (q[1], q[3]):  # broken arcade
        for i, h in enumerate((7, 5, 3)): column(int(x + sx * (i * 3 - 3)), int(z - sz * (i * 3 - 3)), 82, 82 + h, t.brick)
        for f in np.linspace(0, 1, 9): K.ball((x + sx * (f * 3 - 2.5), 88 + 1.2 * math.sin(math.pi * f), z - sz * (f * 3 - 2.5)), .8, t.brick, 'open', seed)
        K.ball((x + sx * 4, 82, z + sz * 3), (1.7, 1.4, 1.9), t.rock, 'open', seed, .3)

def decorate_ender(t, seed):
    q = quads(t)
    for (x, z, sx, sz), h in ((q[0], 8), (q[2], 10)):
        K.line((x, 81, z), (x + sx * .8, 82 + h, z + sz * .8), 2.0, [('obsidian', 5), ('crying_obsidian', 1)], 'open', seed, 1.2); K.set(x, 83 + h, z, 'pearlescent_froglight', 'open')
        for a in range(5): K.line((x + math.cos(a * 1.26) * 3, 81, z + math.sin(a * 1.26) * 3), (x + math.cos(a * 1.26) * 3.4, 82 + 1.5 + (a * 7 % 3), z + math.sin(a * 1.26) * 3.4), .75, [('amethyst_block', 2), ('obsidian', 1)], 'open', seed, .4)
    for x, z, sx, sz in (q[1], q[3]):
        for i in range(4):
            a = i * 1.57 + .5; X, Z_ = int(x + math.cos(a) * 2.6), int(z + math.sin(a) * 2.6); h = (5, 3, 6, 2)[i]
            for y in range(82, 82 + h): K.set(X, y, Z_, 'purpur_pillar', 'open')
            K.set(X, 82 + h, Z_, 'end_rod' if h > 3 else 'purpur_slab', 'open')
        K.ball((x, 82, z), (1.6, 1.3, 1.6), [('end_stone', 2), ('end_stone_bricks', 1)], 'open', seed, .3)

# ---- landmarks ---------------------------------------------------------------------------------
class Frame:
    """Local axes on a crag: f towards the base, s sideways, h up."""
    def __init__(s, t, dist=27, y=97):
        s.fx, s.fz = -t.out[0] * .7071, -t.out[1] * .7071; s.x, s.y, s.z = t.c[0] - s.fx * dist + .5, y, t.c[1] - s.fz * dist + .5
    def at(s, f, h, r): return s.x + s.fx * f - s.fz * r, s.y + h, s.z + s.fz * f + s.fx * r
    def grid(s, r, h):
        bx = K.box(int(s.x - r), int(s.x + r) + 1, s.y - 2, s.y + h, int(s.z - r), int(s.z + r) + 1); _, x, y, z = bx; dx, dz = x + .5 - s.x, z + .5 - s.z
        return bx, dx * s.fx + dz * s.fz, y + .5 - s.y, -dx * s.fz + dz * s.fx

def king_slime(t):
    F = Frame(t); bx, f, h, r = F.grid(16, 28); m = np.maximum(np.maximum(abs(f), abs(r)), abs(h - 7)); O = 'over'
    K.put(bx, m <= 7.3, ['lime_stained_glass'], O); K.put(bx, m <= 5, [('lime_wool', 3), ('slime_block', 2), ('verdant_froglight', 1.4)], O, 4, 5)
    face = (f > 3.6) & (m <= 5.6); eye = (abs(abs(r) - 2.6) < 1.15) & (abs(h - 8.6) < 1.3); K.put(bx, face & eye, ['black_concrete'], O); K.put(bx, face & (abs(abs(r) - 2.2) < .5) & (abs(h - 9.4) < .6), ['white_concrete'], O); K.put(bx, face & (abs(r - .6) < 1.4) & (abs(h - 4.7) < .8), ['black_concrete'], O)
    e = np.maximum(abs(f), abs(r)); K.put(bx, (e <= 5) & (e > 3.6) & (h > 14.2) & (h < 16.4), [('gold_block', 1)], O)
    K.put(bx, (e <= 5) & (e > 3.6) & (h >= 16) & (h < 19.4) & ((abs(f) + abs(r)) > 8.3 + (h - 16) * .35), ['gold_block'], O); K.put(bx, (e <= 5) & (e > 3.6) & (h >= 16) & (h < 18.4) & (np.minimum(abs(f), abs(r)) < 1.1 - (h - 16) * .25), ['gold_block'], O)
    K.put(bx, (e <= 5.2) & (e > 4.3) & (abs(h - 15.4) < .7) & (np.minimum(abs(f), abs(r)) < .8), ['redstone_block'], O)
    for a in range(9):
        x, y, z = F.at(7 * math.cos(a * .7), 0, 7.5 * math.sin(a * .7)); K.ball((x, y, z), (2.2, 1.4, 2.2), ['lime_stained_glass'], 'air', a, .3)
    for d, r_, s_ in ((9, 7.5, 2.3), (9.5, -7, 1.7)): x, y, z = F.at(d, 0, r_); y = 96; blob(x, y, z, s_, 3)

def spider(t):
    F = Frame(t); fur = [('black_concrete', 3), ('blue_wool', 2), ('cyan_terracotta', 3), ('black_wool', 2), ('deepslate_tiles', 2)]; O = 'over'; at = F.at
    bx, f, h, r = F.grid(24, 26); ab = ((f + 6.5) / 7) ** 2 + ((h - 9) / 5.2) ** 2 + (r / 6) ** 2; he = ((f - 3.6) / 4.6) ** 2 + ((h - 7) / 3.5) ** 2 + (r / 4.3) ** 2
    K.put(bx, ab <= 1, fur, O, 6, 5); K.put(bx, he <= 1, fur, O, 7, 4); K.put(bx, (ab <= 1) & (h > 10) & (abs(r) < 2.7 - abs(((f + 6.5) % 4) - 2)), [('red_concrete', 1)], O)
    for rr, hh, s in ((2.1, 7.8, 1.15), (3.7, 8.6, .6), (1.4, 9.9, .55)):
        for sg in (1, -1): K.put(bx, (he <= 1.15) & (he > .55) & (f > 4) & (abs(r) > .75) & (np.hypot(r - sg * rr, h - hh) < s), [('redstone_block', 1), ('red_concrete', 1)] if s < .7 else ['redstone_block'], O)
    for sg in (1, -1):
        K.line(at(7.4, 5.6, sg * 1.6), at(8.8, 3, sg * 1.1), .8, ['white_concrete'], O, 0, .4)
        for i, (a, out) in enumerate(((7.5, 12), (3, 14), (-2, 14), (-8, 13))):
            hip, knee, foot = at(3 - i * 1.6, 7, sg * 3.4), at(a * .8 + 1, 13.5 - i * .6, sg * (6.5 + i * .3)), at(a * 1.35 + 1, -3, sg * out); K.line(hip, knee, 1.15, fur, O, i, .95); K.line(knee, foot, .95, fur, O, i, .55)
    # orb web between two dead trees
    for sg in (1, -1):
        K.line(at(-15, -4, sg * 11), at(-14, 20, sg * 12.5), 1.4, [('pale_oak_wood', 2), ('stripped_pale_oak_wood', 1)], 'air', 1, .7)
        for i in range(4): K.line(at(-14.4, 9 + i * 3, sg * (12 - i * .1)), at(-13 - i % 2 * 4, 13 + i * 3, sg * (15 + i % 3 * 1.5)), .7, ['pale_oak_wood'], 'air', i, .4)
    bx, f, h, r = F.grid(22, 26); d = np.hypot(r, h - 10); a = np.arctan2(h - 10, r); poly = d * np.cos((a % (math.pi / 6)) - math.pi / 12); web = (abs(f + 14.5) < .72) & (d < 12) & ((abs(((a + .001) % (math.pi / 6)) - math.pi / 12) * d > d * math.pi / 12 - .55) | (abs((poly % 3) - 1.5) < .42)); K.put(bx, web, ['cobweb'], 'air')

def blaze(t):
    F = Frame(t); O = 'over'; at = F.at; gold = [('gold_block', 2), ('honeycomb_block', 2), ('yellow_terracotta', 1), ('ochre_froglight', 1)]
    bx, f, h, r = F.grid(16, 32); m = np.maximum(np.maximum(abs(f), abs(r)), abs(h - 21)); K.put(bx, m <= 4.6, gold, O, 3, 3); face = (f > 3.3) & (m <= 4.7)
    K.put(bx, face & (abs(abs(r) - 2.4) < 1.4) & (abs(h - 21.8) < 1.1), ['black_concrete'], O); K.put(bx, face & (abs(abs(r) - 1.6) < .6) & (abs(h - 21.8) < .7), ['redstone_block'], O); K.put(bx, face & (abs(r) < 2.4) & (abs(h - 18.4) < .7), ['brown_terracotta'], O)
    for tier, (rad, lo, hi, turn) in enumerate(((7.6, 10, 18, .785), (6, 5.5, 13, 0), (3.8, 1.5, 9.5, .785))):
        for i in range(4): a = i * math.pi / 2 + turn; K.line(at(math.cos(a) * rad, lo, math.sin(a) * rad), at(math.cos(a) * rad, hi, math.sin(a) * rad), 1.25, [('ochre_froglight', 2), ('gold_block', 3), ('honeycomb_block', 1)], O, tier)
    K.line(at(0, -1, 0), at(0, 2, 0), 4.6, t.brick, O, 5); K.line(at(0, 1.6, 0), at(0, 2.8, 0), 3, ['lava'], O)
    for sg in (1, -1):  # watch towers
        x, y, z = at(3, 0, sg * 10); fortress(int(x), int(z), 84, 25, 3, t)
        px, py, pz = at(11.5, 0, sg * 9.5); lavafall(int(px), int(pz)); px, py, pz = at(-10, 0, sg * 8); lavafall(int(px), int(pz))
    ring = [at(8.5 * math.cos(a), 6 + 2.4 * math.sin(a * 2), 9.5 * math.sin(a)) for a in np.linspace(0, 6.28, 9)]
    for i in range(0, 8, 2): K.line(ring[i], ring[i + 1], .7, [('magma_block', 1), ('blackstone', 1), ('shroomlight', 1)], 'air', i)

def fortress(x, z, y0, h, r, t):
    bx = K.box(x - r - 1, x + r + 1, y0 - 12, y0 + h + 5, z - r - 1, z + r + 1); _, X, Y, Z_ = bx; m = np.maximum(abs(X - x), abs(Z_ - z)); c = np.minimum(abs(X - x), abs(Z_ - z)); top = y0 + h
    K.put(bx, (m == r) & (Y < top), t.brick, 'over', 3, 5); K.put(bx, (m < r) & (Y < top) & (Y > top - 7), [('air', 1)], 'over'); K.put(bx, (m < r) & (Y == top - 7), ['shroomlight'], 'over')
    K.put(bx, (m == r) & (c == r) & (Y < top + 3), ['polished_basalt'], 'over'); K.put(bx, (m == r) & (c <= 1) & (Y >= top - 5) & (Y <= top - 2), ['nether_brick_fence'], 'over'); K.put(bx, (m == r + 1) & (Y == top), t.brick, 'over'); K.put(bx, (m == r + 1) & (Y == top + 1) & ((X + Z_) % 2 == 0), t.brick, 'over'); K.put(bx, (m <= r) & (Y == top), ['red_nether_bricks'], 'over')

def lavafall(x, z):
    col = K.b[x - X0, :, z - Z0]; ys = np.nonzero(col[41:100])[0]
    if not len(ys): return
    top = 41 + ys[-1]
    for dx, dz in ((0, 0), (1, 0), (0, 1)): K.set(x + dx, top, z + dz, 'lava', 'air' if False else 'force')
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            for y in range(top, 46, -1):
                if K.get(x + dx, y, z + dz) == 'air' and any(K.get(x + dx + a, y, z + dz + b) not in ('air', 'lava[level=8]') for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))): K.set(x + dx, y, z + dz, 'lava[level=8]', 'air')

def dragon(t):
    F = Frame(t); O = 'over'; at = F.at; x, y, z = at(0, 0, 0); x, z = int(x), int(z); end = [('end_stone_bricks', 4), ('end_stone', 1)]
    for lo, hi, r in ((-6, 11, 3), (11, 18, 4), (18, 27, 2)):  # end city tower
        bx = K.box(x - r - 1, x + r + 1, 97 + lo, 97 + hi + 1, z - r - 1, z + r + 1); _, X, Y, Z_ = bx; h = Y - 97; m = np.maximum(abs(X - x), abs(Z_ - z)); c = np.minimum(abs(X - x), abs(Z_ - z))
        K.put(bx, (m <= r) & (h < hi), end, O, 2); K.put(bx, (m <= r) & ((h == hi - 1) | (h == lo)), ['purpur_block'], O); K.put(bx, (m == r) & (c == r) & (h < hi), ['purpur_pillar'], O); K.put(bx, (m == r) & (c <= 1) & (h % 6 >= 2) & (h % 6 <= 4) & (h < hi - 1), ['magenta_stained_glass'], O); K.put(bx, (m == r - 1) & (c <= 1) & (h % 6 >= 2) & (h % 6 <= 4) & (h < hi - 1), ['pearlescent_froglight'], O)
        K.put(bx, (m == r) & (c == r) & (h == hi), ['end_rod'], O); K.put(bx, (m == r + 1) & (h == hi - 1), ['purpur_slab[type=top,waterlogged=false]'], O)
    skin = [('black_concrete', 4), ('obsidian', 2), ('black_wool', 2), ('gray_concrete', 1)]; path = []
    for a in np.linspace(0, 1, 60):
        ang = -2.4 + a * 7.2; rad = 7.6 - .6 * a; path.append(at(math.cos(ang) * rad, -2 + 22 * a ** .9, math.sin(ang) * rad))
    neck = path[-1]; head = at(12.5, 21.5, 1.5); mid = at(9.5, 24, 5)
    for i in range(12): u = i / 11; path.append(tuple((1 - u) ** 2 * neck[k] + 2 * u * (1 - u) * mid[k] + u * u * head[k] for k in range(3)))
    n = len(path)
    for i in range(n - 1): u = i / n; K.line(path[i], path[i + 1], .55 + 2.0 * math.sin(math.pi * min(1, u * 1.02)) ** .8, skin, O, 3)
    for i in range(4, n - 4, 3): p = path[i]; K.set(p[0], p[1] + .55 + 2.2 * math.sin(math.pi * i / n) ** .8 + .6, p[2], 'light_gray_concrete', O)
    bx, f, h, r = F.grid(22, 34); f, h, r = f - 14, h - 21.5, r - 1.5; K.put(bx, (abs(r) < 2.3) & (f > -3) & (f < 1.6) & (abs(h) < 2.2), skin, O); K.put(bx, (abs(r) < 1.6) & (f >= 1.6) & (f < 5.4) & (h > -.7) & (h < 1), skin, O); K.put(bx, (abs(r) < 1.4) & (f >= 1) & (f < 5) & (h < -1.6) & (h > -2.7), skin, O); K.put(bx, (abs(r) < 1.4) & (f >= 1) & (f < 4) & (h <= -.7) & (h >= -1.6), ['purple_stained_glass'], O)
    K.put(bx, (abs(abs(r) - 1.8) < .75) & (f > .2) & (f < 1.9) & (abs(h - .7) < .7), ['pearlescent_froglight'], O); K.put(bx, (abs(abs(r) - 1.6) < .6) & (f < -1) & (f > -4) & (abs(h - 2.6 - (-f - 1) * .3) < .6), ['light_gray_concrete'], O)
    for sg in (1, -1):  # wings
        root, tip = np.array(at(-5, 14, sg * 4)), np.array(at(-12, 31, sg * 17)); ends = [np.array(at(-14, 21, sg * 21)), np.array(at(-13, 12, sg * 17)), np.array(at(-10, 7, sg * 10))]; K.line(root, tip, 1.0, skin, O, 0, .6)
        fan = [tip] + ends
        for e in ends: K.line(tip * .55 + root * .45, e, .7, skin, O, 0, .5)
        for a, b in zip(fan, fan[1:]):
            c = tip * .55 + root * .45
            for u in np.linspace(0, 1, 34):
                for v in np.linspace(0, 1, 34):
                    k = u * (1 - .22 * math.sin(math.pi * v)); p = c + (a + (b - a) * v - c) * k; K.set(*p, 'purple_stained_glass' if (int(u * 34) + int(v * 9)) % 7 else 'black_stained_glass', 'air')

# ---- run ---------------------------------------------------------------------------------------
protect()
for i, t in enumerate(TEAMS):
    cx, cz = t.c; soil((cx - 24, cx + 24, 44, 81, cz - 24, cz + 24), t, i * 10); base_floor(t, i * 10); base_island(t, 100 + i * 10)
    (decorate_slime, decorate_spider, decorate_blaze, decorate_ender)[i](t, i * 10); (king_slime, spider, blaze, dragon)[i](t); plants(t, i, 90); log('base ' + t.id)
import build2
build2.run(K, TEAMS, CENTER, underside, soil, Theme, log, rng)
K.connect(); log('connected')

def verify():
    old, new = {}, {}
    for n, seed in walk.SEEDS.items(): new[n] = walk.flood(A, [seed], True)
    goals = {'gates': [(995, 82, -674), (1012, 82, -691), (1081, 82, -588), (1098, 82, -605), (1012, 82, -588), (995, 82, -605), (1099, 82, -674), (1081, 82, -691)], 'pads': [(t.c[0], 82, t.c[1]) for t in TEAMS], 'light pads': [(1014, 82, -660), (1016, 82, -619), (1083, 82, -619), (1085, 82, -660)]}
    ok = True
    def near(s, p, r=1): x, y, z = p[0] - X0, p[1], p[2] - Z0; return s[x-r:x+r+1, y-1:y+2, z-r:z+r+1].any()
    for g, ps in goals.items():
        for p in ps:
            if not near(new['base0'], p): ok = False; print('NOT REACHABLE', g, p)
    for p in ((1043, 155, -643), (1050, 155, -636), (1043, 155, -636), (1050, 155, -643), (1047, 126, -640), (1025, 124, -635), (1069, 124, -637)):
        if not near(new['island'], p, 2): ok = False; print('NOT REACHABLE from island', p)
    prev = np.zeros_like(K.seen); saved, A.b = A.b, K.orig
    for n in ('mine0', 'mine1', 'mine2', 'mine3', 'arena0', 'arena1', 'arena2', 'arena3', 'shop0', 'shop1', 'shop2', 'shop3', 'lobby'):
        o = walk.flood(A, [walk.SEEDS[n]], True); lost = (o & ~new[n]).sum()
        if lost > o.sum() * .03: ok = False; print('LOST', n, lost, 'of', o.sum(), [(int(x) + X0, int(y), int(z) + Z0, A.names[A.b[x, y, z]][:24], A.names[A.b[x, y - 1, z]][:24], A.names[A.b[x, y + 1, z]][:24]) for x, y, z in np.argwhere(o & ~new[n])[:6]] if A.b is not K.orig else [(int(x) + X0, int(y), int(z) + Z0, *[A.names[saved[x, y + q, z]][:26] for q in (-1, 0, 1)], A.names[K.orig[x, y - 1, z]][:20], A.names[K.orig[x, y, z]][:20]) for x, y, z in np.argwhere(o & ~new[n])[:6]])
    A.b = saved; print('routes', 'OK' if ok else 'BROKEN'); return ok
def tidy():
    """Old statues and crystals stood on blocks that are gone."""
    for c in A.chunks.values():
        if 'entities' not in c: continue
        e, items = c['entities'][1]; keep = [t for t in items if not (t['id'][1] == b'minecraft:end_crystal' or t['id'][1] == b'minecraft:armor_stand' and not t.get('Invisible', (1, 0))[1])]
        c['entities'] = (9, (e if keep else 0, keep))
tidy()
sticky = [n for n in A.names if n in ('lapis_block', 'lime_concrete', 'blue_concrete', 'orange_concrete', 'purple_concrete')]
print('blocks bridges stick to:', {n: (int((K.orig == A.ids[n]).sum()), int((A.b == A.ids[n]).sum())) for n in sticky})
for p in ((1016, 85, -722), (1016, 87, -733), (1000, 85, -736), (1013, 89, -720), (1023, 93, -730), (1139, 86, -608), (1128, 82, -600), (1140, 84, -597), (1132, 84, -609), (1155, 94, -618), (971, 83, -584), (972, 77, -600), (965, 88, -593), (958, 82, -598), (962, 75, -591), (1092, 90, -749), (1068, 79, -754), (1087, 90, -746), (1104, 86, -740), (1104, 80, -749)):
    for q in (0, 1):
        if K.get(p[0], p[1] + q, p[2]) != 'air' and K.orig[p[0] - X0, p[1] + q, p[2] - Z0] == 0: print('MOB SPAWN BLOCKED', p, K.get(p[0], p[1] + q, p[2]))
fine = verify(); log('verified')
A.save(sys.argv[2], K.orig, build2.biome); log('saved')
if len(sys.argv) > 3: models.export(A, '.tools/client.jar', sys.argv[3])
print('blocks', int((K.orig > 0).sum()), '->', int((A.b > 0).sum()), 'changed', int((K.orig != A.b).sum())); sys.exit(not fine)
