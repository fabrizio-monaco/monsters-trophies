"""Where can players go? Generous flood fill over all places to stand, used to protect the original routes."""
from collections import deque
import numpy as np
from world import X0, Z0, NX, NY, NZ

SOFT = ('air', 'torch', 'sign', 'vine', 'grass', 'fern', 'flower', 'pressure_plate', 'banner', 'mushroom', 'dandelion', 'poppy', 'button', 'ladder', 'web', 'water', 'tripwire', 'redstone_wire', 'rail', 'sapling', 'tulip', 'allium', 'orchid', 'bluet',
        'daisy', 'fire', 'lever', 'sugar_cane', 'hanging_roots', 'glow_lichen', 'light', 'sprouts', 'bush', 'cluster', 'bud', 'roots', 'moss_carpet', 'pale_hanging_moss', 'kelp', 'cave_vines', 'dripleaf_stem', 'petals', 'litter', 'weeping', 'twisting', 'lily_of', 'cornflower', 'rose', 'peony', 'lilac', 'fungus', 'eyeblossom', 'clump', 'spore_blossom', 'item_frame', 'peony')
HARD = ('froglight', 'shroomlight', 'red_mushroom_block', 'grass_block', 'mushroom_block', 'mushroom_stem', 'flowering_azalea_leaves', 'potted', 'flower_pot', 'end_rod', 'wall_mushroom', 'lightning', 'brushable', 'rose_quartz', 'azalea', 'leaves', 'trapdoor', 'stairs', 'roots_block', 'mangrove_roots', 'muddy_mangrove', 'shelf')
CLIMB = ('ladder', 'vine', 'water', 'scaffolding')

def solid_table(names):
    out = np.zeros(len(names), bool)
    for i, n in enumerate(names):
        b = n.partition('[')[0]
        out[i] = any(h in b for h in HARD) or not (any(s in b for s in SOFT) and b not in ('fire_coral_block', 'barrier') or b == 'lava' or b.endswith('carpet'))
        if b == 'barrier': out[i] = True
        if b in ('oak_fence_gate',) and 'open=true' in n: out[i] = False
        if b.endswith('door') and not b.endswith('trapdoor'): out[i] = False
    return out

def flood(arena, seeds, strict=False):
    """Set of (x, y, z) cells in which a player's feet can be. strict: only gaps of up to two blocks."""
    solid = solid_table(arena.names)[arena.b]; climb = np.array([any(c in n.partition('[')[0] for c in CLIMB) and 'mushroom' not in n for n in arena.names])[arena.b]
    tall = np.array([n.partition('[')[0].endswith(('_fence', '_wall', 'fence_gate')) for n in arena.names])[arena.b]
    free = ~solid; free2 = free.copy(); free2[:, :-1] &= free[:, 1:]; stand = free2.copy(); stand[:, 1:] &= solid[:, :-1]; stand[:, 0] = False
    reach = 3 if strict else 4
    jumps = [(dx, dz) for dx in range(-reach, reach + 1) for dz in range(-reach, reach + 1) if 0 < dx * dx + dz * dz <= reach * reach]
    seen = np.zeros_like(solid); q = deque()
    def land(x, y, z):
        while y > 0 and free2[x, y, z] and not stand[x, y, z] and not climb[x, y, z]: y -= 1
        if y > 0 and free2[x, y, z] and not seen[x, y, z]: seen[x, y, z] = True; q.append((x, y, z))
    for x, y, z in seeds: land(x - X0, y, z - Z0)
    while q:
        x, y, z = q.popleft()
        if climb[x, y, z]:
            for d in (1, -1):
                if free2[x, y + d, z] and not seen[x, y + d, z]: seen[x, y + d, z] = True; q.append((x, y + d, z))
        up = 1 if y + 2 < NY and free[x, y + 2, z] else 0
        for dx, dz in jumps:
            nx, nz = x + dx, z + dz
            if not (0 <= nx < NX and 0 <= nz < NZ): continue
            far = abs(dx) + abs(dz) > 1
            if far and not up: continue
            if far:  # the way there has to be open at head height
                n = max(abs(dx), abs(dz)); ok = True
                for i in range(1, n):
                    ax, az = x + round(dx * i / n), z + round(dz * i / n)
                    if not free2[ax, y + 1, az]: ok = False; break
                if not ok: continue
            for dy in ((up, 0) if up else (0,)):
                if y + dy < NY and free2[nx, y + dy, nz] and not (dy == 1 and tall[nx, y, nz]): land(nx, y + dy, nz); break
    return seen

SEEDS = {'lobby': (1046, 201, -640), 'spectate': (1046, 165, -640), 'tower': (1046, 155, -640), 'pad': (1046, 90, -640), 'island': (1026, 124, -634),
    **{f'base{i}': p for i, p in enumerate(((1081, 82, -605), (1012, 82, -674), (1081, 82, -674), (1012, 82, -605)))}, **{f'shop{i}': p for i, p in enumerate(((1086, 71, -605), (1007, 71, -674), (1076, 71, -674), (1007, 71, -605)))},
    **{f'mine{i}': p for i, p in enumerate(((966, 83, -669), (1077, 86, -553), (1011, 78, -545), (1133, 79, -686)))}, **{f'arena{i}': p for i, p in enumerate(((1013, 87, -729), (1140, 86, -609), (973, 80, -590), (1095, 81, -737)))}}
