"""Four teams, dialog shop, bridges, bookshelves, arena and jump pads. Usage: playtest_items.py <server dir>"""
from playlib import *

names = ['slime', 'blaze', 'enderman', 'cave_spider']
bots = {n: Bot(f'Bot_{n}'[:16], 'en_us') for n in names}
check('four join', until(lambda: all(b.pos for b in bots.values()), 10), [b.error for b in bots.values()])
for n, b in bots.items(): b.cmd('mt join ' + n)
time.sleep(.4); b = bots['cave_spider']; b.cmd('mt teams'); time.sleep(.4); print('  buttons:', [l for l, _ in b.buttons])
con('mt start', .6)
bases = {'slime': (1081.5, 82, -604.5), 'blaze': (1081.5, 82, -673.5), 'enderman': (1012.5, 82, -604.5), 'cave_spider': (1012.5, 82, -673.5)}
check('four teams start', all(near(bots[n], *bases[n]) for n in names), {n: bots[n].pos for n in names})
# arena: wait there while the rest is tested
e = bots['enderman']; con(f'effect give {e.name_} resistance 60 4'); tp(e, 1081.5, 82, -690.5); check('arena gate', until(lambda: near(e, 1095.5, 81, -736.5)), e.pos)
con(f'effect give {e.name_} fire_resistance 60'); tp(e, 1089.5, 81, -744.5); t0 = time.time()
s = bots['slime']; tp(s, 995.5, 82, -673.5); check('mine gate', until(lambda: near(s, 966.5, 83, -668.5)))
tp(bots['blaze'], 1012.5, 82, -587.5); check('blaze mine', until(lambda: near(bots['blaze'], 1011.5, 78, -544.5)), bots['blaze'].pos)
tp(bots['blaze'], 1024.5, 77, -545.5); check('way back', until(lambda: near(bots['blaze'], 1012.5, 87, -587.5)), bots['blaze'].pos)
# bridge
con(f'give {b.name_} gold_nugget 20'); con(f'give {b.name_} diamond 5'); con(f'give {b.name_} lapis_lazuli 10')
tp(b, 1019.5, 71, -673.5); b.click(1023, 73, -674, 4); b.click(1023, 75, -674, 4); time.sleep(.4)
check('bookshelf bought', 'bookshelf' in inv(b), b.log[-3:]); tp(b, 1012.5, 71, -671.5); hold(b, '"bookshelf"'); b.click(1012, 70, -676); time.sleep(.3)
W = 'execute in monsterstrophies:arena '
check('bookshelf placed', 'YES' in con(W + 'if block 1012 71 -676 bookshelf run say YES'), slot_of(b, '"bookshelf"'))
tp(b, 1046.5, 88, -671.5); hold(b, '"bridge"'); b.click(1046, 87, -671, 3); time.sleep(.3)
check('bridge placed', 'YES' in con(W + 'if block 1046 87 -670 blue_concrete run say YES'), b.log[-2:])
tp(b, 1012.5, 82, -673.5); b.click(1014, 81, -673); time.sleep(.3); check('no building elsewhere', 'YES' in con(W + 'if block 1014 82 -673 air run say YES'))
# merchant dialog
r = con(W + f'positioned 1016.5 71 -670.5 run data get entity @e[type=mannequin,sort=nearest,limit=1] UUID', .5); u = [int(x) for x in re.findall(r'-?\d{5,}', r.split('data:')[-1])]
tp(b, 1014.5, 71, -670.5); time.sleep(.5)
import struct
eid = b.entities.get(struct.pack('>4i', *u[:4])) if len(u) >= 4 else None
check('merchant visible', eid is not None, r)
if eid is not None:
    b.attack_id(eid); check('merchant left click', until(lambda: b.has('dialog', 'Shop of the')), b.log[-2:]); print('  shop:', [l for l, _ in b.buttons])
    b.log.clear(); b.interact(eid); check('merchant right click', until(lambda: b.has('dialog', 'Shop of the')), b.log[-2:])
    print('  action:', b.buttons[0][1], b.buttons[-1][1]); b.press('Beheader'); time.sleep(.7); check('dialog purchase', '"beheader"' in inv(b), b.log[-3:]); b.press('Tools'); time.sleep(.5); b.press('Diamond Pickaxe'); time.sleep(.6)
    check('dialog category and pickaxe', '"diamond_pickaxe"' in inv(b), (b.buttons[:3], b.log[-2:]))
    tp(b, 1046.5, 88, -671.5); hold(b, '"diamond_pickaxe"'); b.dig(1046, 87, -670, .6); time.sleep(.3); check('bridge broken', 'YES' in con(W + 'if block 1046 87 -670 air run say YES'))
# jump pad
b.effects.clear(); tp(b, 1046.5, 89, -639.5); check('jump pad', until(lambda: b.effects or b.has('bar', 'Jump')), b.log[-2:])
con(W + 'run setblock 1046 88 -639 redstone_lamp')
# arena result
time.sleep(max(0, 21 - (time.time() - t0)))
r = con(W + 'positioned 1089 81 -745 run execute if entity @e[type=zombie,distance=..45] if entity @e[type=skeleton,distance=..45] run say MOBS'); check('arena monsters', 'MOBS' in r, (r, e.pos, e.hp))
e.cmd('mt leave'); con(W + 'positioned 1089 81 -745 run tp @e[type=zombie,distance=..45,limit=1] 1090 81 -743'); 
con(f'damage @e[type=zombie,limit=1,sort=nearest] 1', .1)
r = con(W + f'positioned 1089 81 -745 run damage @e[type=zombie,limit=1,sort=nearest] 100 player_attack by {e.name_}', .6); check('arena reward', amount(e, 'gold_nugget') >= 1, (r, e.log[-2:]))
con('mt stop', .6); check('lobby', near(b, 1043.5, 201, -639.5)); check('bookshelf reset', 'YES' in con(W + 'if block 1012 71 -676 air run say YES'))
print('parse problems', [t for x in bots.values() for k, t in x.log if k == 'parse'][:3], [x.error for x in bots.values()]); print('RESULT', 'OK' if not fails else fails)
