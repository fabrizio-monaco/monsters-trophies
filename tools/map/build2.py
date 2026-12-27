"""Second half of the modern arena: tower, central island, bridges, mines, arenas, shops, lobby and the core below."""
import math
import numpy as np
from scipy import ndimage as ndi
from kit import fbm, noise, rnd
from world import X0, Z0

AREAS = {  # owner: (mine box, arena box, arena centre)
    'slime': ((952, 985, 62, 100, -690, -645), (988, 1030, 62, 112, -748, -708), (1008, 86, -730)),
    'cave_spider': ((1052, 1095, 62, 108, -566, -518), (1116, 1160, 62, 112, -632, -580), (1138, 85, -606)),
    'blaze': ((968, 1040, 55, 96, -572, -516), (938, 984, 60, 112, -614, -570), (962, 80, -593)),
    'enderman': ((1112, 1156, 50, 96, -700, -658), (1052, 1122, 55, 112, -768, -720), (1088, 80, -746))}
ZONES = []

def biome(x, y, z):
    if y > 192: return 'cherry_grove'
    best = min(ZONES, key=lambda q: math.hypot(x - q[0], z - q[1]) / q[2]); return best[3]

def run(K, TEAMS, CENTER, underside, soil, Theme, log, rng):
    A = K.a; by = {t.id: t for t in TEAMS}; SL, SP, BL, EN = TEAMS; CX, CZ = 1046.5, -639.5
    for t in TEAMS: ZONES.append((*t.c, 34, t.biome)); [ZONES.append(((b[0] + b[1]) / 2, (b[4] + b[5]) / 2, 30, t.biome)) for b in AREAS[t.id][:2]]
    ZONES.append((CX, CZ, 30, 'jungle'))

    # ---- shops -----------------------------------------------------------------------------
    for i, t in enumerate(TEAMS):
        cx, cz = t.c; light = {'slime': 'stripped_mangrove_log', 'cave_spider': 'polished_deepslate', 'blaze': 'polished_blackstone', 'enderman': 'smooth_sandstone'}[t.id]
        K.reskin(K.box(cx - 13, cx + 13, 69, 80, cz - 13, cz + 13), {'prismarine_bricks': t.brick, 'stone_bricks': [(light, 3)] + t.brick[:2], 'smooth_stone_slab': [t.slab], 'dark_oak_fence': [t.fence], 'sea_lantern': [t.lamp], 'polished_andesite': [light], 'white_carpet': [t.glass.replace('stained_glass', 'carpet')]}, seed=i, scale=4)

    # ---- mines and arenas ------------------------------------------------------------------
    dist = ndi.distance_transform_edt(~K.seen[::2, ::2, ::2]) * 2
    def far(x, y, z): i = (int(x) - X0) // 2, int(y) // 2, (int(z) - Z0) // 2; return dist[i] if all(0 <= a < b for a, b in zip(i, dist.shape)) else -1
    def spire(x, y, z, h, r, t, seed):
        K.line((x, y, z), (x + rng.uniform(-1.5, 1.5), y + h * .55, z + rng.uniform(-1.5, 1.5)), r, t.rock, 'air', seed, .7); K.line((x, y, z), (x, max(42, y - h * .7), z), r, t.deep, 'air', seed, .5)
        for a in range(3): b = a * 2.1 + seed; K.line((x + math.cos(b) * r, y - h * .1, z + math.sin(b) * r), (x + math.cos(b) * (r + 1.5), y + h * (.16 + .1 * a), z + math.sin(b) * (r + 1.5)), 1, t.crystal, 'air', seed, .4)
    for i, t in enumerate(TEAMS):
        mine, arena, (ax, ay, az) = AREAS[t.id]
        for j, b in enumerate((mine, arena)):
            bx = K.box(*b)
            if t is BL and j == 0: K.reskin(bx, {'nether_bricks': t.brick, 'netherrack': t.rock[:3], 'glowstone': ['shroomlight']}, seed=60)
            elif t is SP and j == 0: K.reskin(bx, {'glowstone': ['shroomlight'], 'mushroom_stem': ['mushroom_stem']}, seed=61)
            else: soil(b, t, 40 + i * 4 + j * 2)
            K.reskin(bx, {'oak_planks': [t.planks], 'oak_fence': [t.fence], 'oak_slab': [t.slab], 'dark_oak_fence': [t.fence], 'dark_oak_planks': [t.planks], 'glowstone': [t.lamp], 'cake': ['air']} | ({'pink_wool': ['pink_petals' if False else 'cherry_leaves'], 'light_blue_wool': ['flowering_azalea_leaves'], 'yellow_wool': ['azalea_leaves'], 'magenta_wool': ['cherry_leaves'], 'orange_wool': ['flowering_azalea_leaves']} if t is SL else {}))
            underside(b, t.rock, t.deep, 70 + i * 4 + j, 1.5 if j else 1.1, 24, crystals=t.crystal)
        for k in range(9):
            a = k * 6.283 / 9 + rng.uniform(-.2, .2)
            for d in np.arange(12, 46, 1.0):
                x, z = ax + math.cos(a) * d, az + math.sin(a) * d
                if min(far(x, ay + q, z) for q in (-8, 0, 8)) >= 9: spire(x, ay + rng.uniform(-6, 2), z, rng.uniform(15, 25), rng.uniform(2, 3.1), t, 80 + i * 9 + k); break
        for x0, z0 in ((b, c) for b in range(arena[0], arena[1]) for c in range(arena[4], arena[5])):  # some life on the ground
            if rnd(x0, i, z0, 5) > .93:
                ys = np.nonzero(K.seen[x0 - X0, :, z0 - Z0])[0]
                if len(ys) and K.get(x0, ys[-1], z0) == 'air' and t is not EN:
                    g = K.get(x0, ys[-1] - 1, z0).partition('[')[0]
                    if g in ('moss_block', 'grass_block', 'podzol', 'mycelium', 'rooted_dirt', 'coarse_dirt', 'crimson_nylium'): K.set(x0, ys[-1], z0, t.plants[int(rnd(x0, 9, z0, 1) * 3) % 3], 'open')
    log('mines and arenas')

    # ---- winding side bridges ----------------------------------------------------------------
    for x0, x1, north, south in ((992, 1028, SP, EN), (1066, 1102, BL, SL)):
        bx = K.box(x0, x1, 74, 106, -661, -618); _, x, y, z = bx; half = z + 6 * (noise(x, y, z, 6, 3) - .5) < -639.5
        for t, m in ((north, half), (south, ~half)):
            K.reskin(bx, {'cobblestone_slab': [('cobbled_deepslate_slab', 2), ('mossy_cobblestone_slab' if t is SL else t.slab, 2), ('tuff_slab', 1)], 'cobblestone_stairs': [('cobbled_deepslate_stairs', 2), (t.stairs, 2), ('tuff_stairs', 1)], 'quartz_stairs': [t.stairs], 'quartz_block': t.brick, 'quartz_slab': [t.slab], 'smooth_stone_slab': [('polished_tuff_slab', 2), (t.slab, 1)], 'birch_slab': [('polished_tuff_slab', 2), (t.slab, 1)], 'birch_stairs': [t.stairs],
                'stone_brick_slab': [(t.slab, 2), ('tuff_brick_slab', 1)], 'spruce_slab': [(t.slab, 2), ('tuff_brick_slab', 1)], 'infested_chiseled_stone_bricks': t.brick, 'cobblestone_wall': [t.wall], 'dark_oak_fence': [t.fence], 'sea_lantern': [t.lamp], 'dark_oak_planks': [t.planks]}, m, seed=12, scale=5)
        underside((x0, x1, 60, 106, -657, -622), [('tuff', 3), ('cobbled_deepslate', 2), ('mossy_cobblestone', 1)], [('deepslate', 3), ('tuff', 1)], 33 + x0, .9, 9)

    # ---- straight bridges ----------------------------------------------------------------------
    for zc, west, east in ((-674, SP, BL), (-605, EN, SL)):
        bx = K.box(1024, 1069, 70, 100, zc - 5, zc + 5); _, x, y, z = bx; left = x + 3 * (noise(x, y, z, 4, 5) - .5) < 1046.5
        for t, m in ((west, left), (east, ~left)): K.reskin(bx, {'polished_diorite': [('polished_tuff', 2)] + t.brick[:2], 'cobblestone_wall': [t.wall], 'dark_oak_fence': [t.fence], 'sea_lantern': [t.lamp], 'dark_oak_fence_gate': ['dark_oak_fence_gate']}, m, seed=20, scale=4)
        deck = {}
        for X in range(1027, 1067):
            ys = [Y for Y in range(76, 95) if K.get(X, Y, zc) != 'air']; deck[X] = min(ys) if ys else 86
        for X in range(1027, 1067):
            u = (X - 1046.5) / 19.5; arch = 84.5 - 13 * u * u; t = west if X < 1046.5 else east
            for s in (-2, 2):
                K.line((X + .5, arch, zc + s + .5), (X + 1.5, 84.5 - 13 * ((X - 1045.5) / 19.5) ** 2, zc + s + .5), .85, t.brick, 'air', X)
                if X % 4 == 1:
                    for Y in range(int(arch) + 1, deck[X]): K.set(X, Y, zc + s, t.wall, 'air')
            if X % 8 == 5: K.line((X + .5, arch, zc - 1.5), (X + .5, arch, zc + 2.5), .6, t.brick, 'air', X)
            if X in (1036, 1057, 1046):
                n = 4 if X != 1046 else 6
                for q in range(1, n): K.set(X, int(arch) - q, zc, 'iron_chain', 'air')
                K.set(X, int(arch) - n, zc, t.lamp, 'air')
        for X, t in ((1035, west), (1058, east)):  # pylons
            for s in (-5, 5):
                K.line((X + .5, 72, zc + s + .5), (X + .5, 96, zc + s + .5), 1.35, t.brick, 'air', 7, 1.0); K.line((X + .5, 73, zc + s + .5), (X + .5, 62, zc + s + .5), 1.4, t.deep, 'air', 8, .4); K.ball((X + .5, 97.5, zc + s + .5), 1.5, [t.lamp], 'air'); K.line((X + .5, 98.5, zc + s + .5), (X + .5, 103, zc + s + .5), .9, t.crystal, 'air', 3, .3)
                for r_ in range(1, 9): K.set(X, 95 - r_, zc + s + (2 if s > 0 else -2), t.glass.replace('stained_glass', 'wool'), 'air')
    log('bridges')

    # ---- central island ------------------------------------------------------------------------
    C = Theme(id='center', ground=[('grass_block', 6), ('moss_block', 4), ('podzol', 1), ('rooted_dirt', 1)], rock=[('dirt', 2), ('rooted_dirt', 2), ('mossy_cobblestone', 2), ('tuff', 2)], deep=[('tuff', 3), ('deepslate', 3)])
    area = (1016, 1076, 84, 122, -668, -606); bx = K.box(*area); sl, x, y, z = bx
    earth = np.isin(K.orig[sl], [i for i, n in enumerate(A.names) if n.partition('[')[0] in ('stone', 'dirt', 'grass_block', 'cobblestone', 'bookshelf')]) & (K.b[sl] == K.orig[sl])
    band = (y + 5 * fbm(x, y, z, 16, 3) + 1.5 * noise(x, y, z, 4, 8)); strata = [(0, ['deepslate']), (96, [('deepslate', 2), ('cobbled_deepslate', 1)]), (101, ['tuff']), (104, ['calcite']), (106, [('tuff', 2), ('andesite', 1)]), (111, [('stone', 2), ('andesite', 1)]), (115, [('dripstone_block', 1), ('stone', 1)]), (118, ['calcite']), (119.5, [('packed_mud', 1), ('rooted_dirt', 1), ('dirt', 2)])]
    def rockface(m, mode):
        for k, (lo, pal) in enumerate(strata): K.put(bx, m & (band >= lo) & (band < (strata + [(999,)])[k + 1][0]), pal, mode, 30 + k, 5)
    grass = earth & np.isin(K.orig[sl], [i for i, n in enumerate(A.names) if n.startswith('grass_block')]); rockface(earth & ~grass, 'force')
    hull = K.orig[sl] > 0; d = ndi.distance_transform_edt(~hull); rockface((d < .6 + 3.4 * fbm(x, y, z, 7, 21)) & (y < 119), 'air')
    underside(area, [('deepslate', 3), ('tuff', 1)], [('deepslate', 3), ('cobbled_deepslate', 1), ('amethyst_block', .5)], 44, 1.0, 12, crystals=[('amethyst_block', 3), ('pearlescent_froglight', 1), ('purple_stained_glass', 1)])
    K.reskin(K.box(1016, 1076, 120, 128, -668, -606), {'grass_block': C.ground}, seed=9, scale=6)
    # hanging gardens and waterfalls over the edge
    for k in range(260):
        a = rng.uniform(0, 6.283); X, Z = CX + math.cos(a) * rng.uniform(17, 31), CZ + 2 + math.sin(a) * rng.uniform(17, 31); col = K.b[int(X) - X0, 60:122, int(Z) - Z0]; ys = np.nonzero(col)[0]
        if not len(ys): continue
        Y = 60 + ys[0]; n = rng.integers(2, 8)
        if Y < 90 and rng.random() < .5: continue
        for q in range(1, n + 1): K.set(X, Y - q, Z, 'cave_vines_plant[berries=true]' if q < n else 'cave_vines[age=25,berries=true]', 'air')
    for a in (.95, 1.75, 2.35, 3.95, 4.75, 5.5):
        for d0 in np.arange(34, 14, -.5):
            X, Z = int(CX + math.cos(a) * d0), int(CZ + 2 + math.sin(a) * d0)
            if K.get(X, 118, Z) != 'air':
                for w in range(-1, 2):
                    wx, wz = int(X - math.sin(a) * w + math.cos(a) * 1.2), int(Z + math.cos(a) * w + math.sin(a) * 1.2); end = 64 + int(8 * rnd(wx, 0, wz))
                    for Y in range(119, end, -1):
                        if K.get(wx, Y, wz) == 'air': K.set(wx, Y, wz, 'water[level=8]', 'open')
                break
    log('island')

    # ---- tower ---------------------------------------------------------------------------------
    crit = K.near.copy(); xs, zs = np.arange(X0, X0 + 256)[:, None], np.arange(Z0, Z0 + 272)[None, :]; crit[:, :125] = False; outside = np.hypot(xs + .5 - CX, zs + .5 - CZ) > 12.3; crit[np.broadcast_to((outside)[:, None, :], crit.shape) & (np.arange(256)[None, :, None] < 128)] = False
    crit |= K.nofill; near, K.near = K.near, crit
    tb = K.box(1026, 1067, 122, 175, -660, -619); _, x, y, z = tb; tm = np.hypot(x + .5 - CX, z + .5 - CZ) < 15
    trim = (y % 9 == 4); wall = [('stone_bricks', 3), ('tuff_bricks', 3), ('mossy_stone_bricks', 2), ('cracked_stone_bricks', 1), ('mossy_cobblestone', 1)]; high = [('tuff_bricks', 3), ('stone_bricks', 2), ('polished_tuff', 1), ('cracked_stone_bricks', 1)]
    for m, pal in ((tm & trim, [('chiseled_tuff_bricks', 2), ('polished_tuff', 1)]), (tm & ~trim & (y < 140), wall), (tm & ~trim & (y >= 140), high)): K.reskin(tb, {k: pal for k in ('stone_bricks', 'cracked_stone_bricks', 'mossy_stone_bricks', 'infested_cobblestone', 'cobblestone', 'chiseled_stone_bricks')}, m, seed=50, scale=5)
    K.reskin(tb, {'polished_andesite': [('polished_tuff', 2), ('polished_andesite', 1)], 'cobblestone_wall': [('tuff_brick_wall', 2), ('mossy_cobblestone_wall', 1)], 'cobblestone_slab': [('tuff_brick_slab', 1), ('mossy_cobblestone_slab', 1)], 'cobblestone_stairs': [('tuff_brick_stairs', 1), ('mossy_stone_brick_stairs', 1)], 'stone_brick_slab': [('tuff_brick_slab', 1), ('mossy_stone_brick_slab', 1)],
        'dark_prismarine': [('waxed_oxidized_cut_copper', 4), ('waxed_weathered_cut_copper', 1), ('waxed_oxidized_copper', 1)], 'red_sandstone_slab': [('waxed_cut_copper_slab', 3), ('waxed_exposed_cut_copper_slab', 1)], 'red_sandstone': ['waxed_cut_copper'], 'oak_leaves': [('oak_leaves', 1), ('flowering_azalea_leaves', 1)], 'birch_leaves': [('cherry_leaves', 1)], 'sea_lantern': [('pearlescent_froglight', 1), ('sea_lantern', 1)]}, seed=51, scale=5)
    stone = wall; copper = [('waxed_oxidized_cut_copper', 3), ('waxed_weathered_cut_copper', 1)]; owner = {0: SL, 1: EN, 2: SP, 3: BL}
    for k in range(8):
        a = math.pi / 8 + k * math.pi / 4; ca, sa = math.cos(a), math.sin(a); X, Z = CX + ca * 15.5, CZ + sa * 15.5
        K.line((X, 119, Z), (X, 143, Z), 2.1, stone, 'air', 52, 1.5); K.line((X, 143, Z), (X, 146, Z), 2.0, [('polished_tuff', 1), ('chiseled_tuff_bricks', 1)], 'air', 53, 1.8); K.line((X, 146, Z), (X, 154, Z), 1.7, copper, 'air', 54, .3); K.set(X, 155, Z, 'end_rod', 'air')
        for lo, hi, th in ((134, 141, 1.0), (141, 149, 1.1)):
            prev = None
            for f in np.linspace(0, 1, 8):
                r_ = 15.5 - 6.5 * f; p = (CX + ca * r_, lo + (hi - lo) * math.sin(f * math.pi / 2), CZ + sa * r_)
                if prev: K.line(prev, p, th, stone, 'air', 55)
                prev = p
        b = a + math.pi / 4; X2, Z2 = CX + math.cos(b) * 15.5, CZ + math.sin(b) * 15.5; prev = None  # pointed arches between the piers
        for f in np.linspace(0, 1, 11):
            p = (X + (X2 - X) * f, 135 + 7 * (1 - abs(2 * f - 1) ** 1.7), Z + (Z2 - Z) * f)
            if prev: K.line(prev, p, .95, stone, 'air', 56)
            prev = p
        K.line((X, 143.4, Z), (X2, 143.4, Z2), .8, [('polished_tuff', 2), ('chiseled_tuff_bricks', 1)], 'air', 57)
        if k % 2: continue
        mx, mz = CX + math.cos(a - math.pi / 8) * 14.4, CZ + math.sin(a - math.pi / 8) * 14.4
        for q in range(1, 4): K.set(mx, 141 - q, mz, 'iron_chain', 'air')
        K.set(mx, 137, mz, ('verdant_froglight', 'pearlescent_froglight', 'sea_lantern', 'shroomlight')[k // 2], 'air')
    for k in range(4):  # huge banners between the piers, towards the four bases
        t = owner[k]; a = math.pi / 4 + k * math.pi / 2; wool = t.glass.replace('stained_glass', 'wool'); done = set()
        for w in np.arange(-3.4, 3.45, .25):
            X, Z = int(math.floor(CX + math.cos(a) * 14.3 - math.sin(a) * w)), int(math.floor(CZ + math.sin(a) * 14.3 + math.cos(a) * w))
            if (X, Z) in done: continue
            done.add((X, Z)); q = abs(-(X + .5 - CX) * math.sin(a) + (Z + .5 - CZ) * math.cos(a))
            for Y in range(int(127.5 + (3.4 - q) * -1.0 + 1.5), 143):
                eye = 136 <= Y <= 137 and .8 < q < 2.4; mouth = 132 <= Y <= 133 and q < 1.7
                K.set(X, Y, Z, 'black_wool' if eye or mouth else 'yellow_wool' if q > 2.9 or Y == 142 else wool, 'air')
    for k in range(14):  # shattered halo and crystal above the dome
        a = k * 6.283 / 14; X, Z = CX + math.cos(a) * 11, CZ + math.sin(a) * 11; Y = 174 + 2 * math.sin(a * 2); K.line((X, Y - 2.2, Z), (X, Y + 2.6, Z), 1.0, [('amethyst_block', 2), ('purple_stained_glass', 1), ('pearlescent_froglight', 1)], 'air', k, .4)
    bx = K.around(CX, 180, CZ, 7, 10); _, x, y, z = bx; e = (abs(x + .5 - CX) + abs(z + .5 - CZ)) / 5.2 + abs(y + .5 - 180) / 8.5; K.put(bx, e < 1, [('purple_stained_glass', 2), ('magenta_stained_glass', 1), ('amethyst_block', 1)], 'air', 5, 3); K.put(bx, e < .62, ['pearlescent_froglight'], 'force')
    K.near = near; log('tower')

    # ---- core in the depths --------------------------------------------------------------------
    cy = 60; bx = K.around(CX, cy, CZ, 13, 14); _, x, y, z = bx; d = np.sqrt((x + .5 - CX) ** 2 + (y + .5 - cy) ** 2 + (z + .5 - CZ) ** 2); n = fbm(x, y, z, 6, 77)
    K.put(bx, d < 4.6, [('sea_lantern', 2), ('pearlescent_froglight', 2), ('amethyst_block', 1)], 'air', 2, 3); K.put(bx, (d < 6.3) & (d >= 4.6) & (n > .42), [('purple_stained_glass', 1), ('light_blue_stained_glass', 1)], 'air', 3); K.put(bx, (d < 9.5) & (d > 7.6) & (n > .53), [('crying_obsidian', 1), ('obsidian', 3), ('deepslate', 2), ('sculk', 1)], 'air', 4)
    for k in range(72):
        a = k * 6.283 / 72; t = owner[int(a // (math.pi / 2)) % 4]
        if k % 18 in (0, 17): continue
        for rad, tilt, th in ((14.5, .35, 1.0), (18, -.25, .7)): X, Z = CX + math.cos(a) * rad, CZ + math.sin(a) * rad; K.ball((X, cy + math.sin(a + 1) * rad * tilt, Z), th, t.crystal, 'air', k)
    for sx, sz in ((2, 2), (-2, 2), (2, -2), (-2, -2)):
        for Y in range(69, 86): K.set(CX + sx, Y, CZ + sz, 'iron_chain', 'air')
    pb = K.box(1038, 1055, 78, 98, -649, -631); K.reskin(pb, {'polished_andesite': [('polished_deepslate', 2), ('deepslate_tiles', 1)], 'stone': [('deepslate_bricks', 1)]}); underside((1040, 1053, 70, 98, -646, -633), [('deepslate_bricks', 1), ('polished_deepslate', 1)], ['deepslate_tiles'], 90, 1.6, 8)

    # ---- drifting rocks ------------------------------------------------------------------------
    placed = 0
    for k in range(900):
        x, y, z = rng.uniform(934, 1178), rng.uniform(46, 128), rng.uniform(-778, -518)
        if math.hypot(x - CX, z - CZ) < 62 and y > 58 or far(x, y, z) < 12: continue
        r = rng.uniform(1.4, 4.2)
        if (K.b[max(0, int(x - X0 - r - 3)):int(x - X0 + r + 3), int(y - r - 3):int(y + r + 3), max(0, int(z - Z0 - r - 3)):int(z - Z0 + r + 3)] > 0).any(): continue
        t = by[min(((math.hypot(x - (b[0] + b[1]) / 2, z - (b[4] + b[5]) / 2), i) for i, v in AREAS.items() for b in v[:2]))[1]]; K.ball((x, y, z), (r, r * .8, r), t.rock, 'air', k, .45); K.line((x, y, z), (x + rng.uniform(-1, 1), y - r * 2.1, z), r * .6, t.deep, 'air', k, .4)
        if k % 3 == 0: K.line((x, y + r * .5, z), (x + rng.uniform(-1, 1), y + r * 1.8, z), .9, t.crystal, 'air', k, .4)
        placed += 1
        if placed >= 95: break
    log(f'core and {placed} rocks')

    # ---- lobby -----------------------------------------------------------------------------------
    K.reskin(K.box(1028, 1064, 194, 216, -654, -624), {'polished_diorite': [('calcite', 1), ('smooth_quartz' if False else 'quartz_bricks', 2)], 'prismarine_bricks': [('waxed_oxidized_cut_copper', 2), ('waxed_weathered_cut_copper', 1)], 'smooth_stone_slab': ['polished_tuff_slab'], 'cobblestone_wall': ['tuff_brick_wall'], 'red_sandstone': ['waxed_cut_copper'], 'red_sandstone_slab': ['waxed_cut_copper_slab'], 'polished_andesite': ['polished_tuff'], 'black_wool': ['waxed_oxidized_cut_copper'], 'light_gray_wool': ['waxed_cut_copper']})
    for k in range(96):
        a = k * 6.283 / 96; t = owner[int(a // (math.pi / 2)) % 4]; X, Z = CX + math.cos(a) * 24, CZ + math.sin(a) * 24
        if k % 24 in (0, 23): continue
        K.ball((X, 202 + 1.5 * math.sin(a * 4), Z), 1.05, t.crystal if k % 3 else [t.lamp], 'air', k)
        if k % 6 == 3: K.line((X, 201, Z), (X, 201 - rng.uniform(4, 9), Z), 1.1, t.rock, 'air', k, .3)
    log('lobby')
