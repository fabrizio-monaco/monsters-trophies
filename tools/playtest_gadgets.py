"""Buys every shop item through the dialog and uses the team gadgets. Usage: playtest_gadgets.py <server dir>"""
from playlib import *

names = ['slime', 'blaze', 'enderman', 'cave_spider']
bots = {n: Bot(f'Bot_{n}'[:16], 'de_de' if n == 'blaze' else 'en_us') for n in names}
check('four join', until(lambda: all(b.pos for b in bots.values()), 10), [b.error for b in bots.values()])
for n, b in bots.items(): b.cmd('mt join ' + n)
time.sleep(.4); con('mt start', .6)
for b in bots.values():
    for item, n in (('emerald', 6), ('diamond', 11), ('gold_nugget', 128), ('lapis_lazuli', 5)): con(f'give {b.name_} {item} {n}', .05)
W = 'execute in monsterstrophies:arena '
shop = {'slime': (1079.0, 71, -601.5), 'blaze': (1084.0, 71, -670.5), 'enderman': (1015.0, 71, -601.5), 'cave_spider': (1015.0, 71, -670.5)}
gear = {'slime': ('sticky_ball', 'sticky_potion'), 'blaze': ('flaming_rod', 'flaming_wall'), 'enderman': ('dragon_staff', 'dragon_cheer'), 'cave_spider': ('spider_legs', 'spider_poison')}
for n, b in bots.items(): tp(b, *shop[n])
time.sleep(.3)
def keeper(b, n):
    x, y, z = shop[n]
    u = [int(v) for v in re.findall(r'-?\d{5,}', con(W + f'positioned {x} {y} {z} run data get entity @e[type=mannequin,sort=nearest,limit=1] UUID', .3).split('data:')[-1])]
    return b.entities.get(__import__('struct').pack('>4i', *u[:4])) if len(u) >= 4 else None
for n, b in bots.items():
    eid = keeper(b, n); check(n + ' merchant', eid is not None)
    if eid is None: continue
    b.interact(eid); until(lambda: b.buttons, 3); first = len(b.buttons)
    for i in range(first - 4):
        if i in (0, 1) and n != 'slime': continue
        b.press(b.buttons[i][0]); time.sleep(.25)
    got = inv(b); check(n + ' gadgets', all(f'"{g}"' in got for g in gear[n]), b.log[-3:])
    check(n + ' only own gadgets', not any(f'"{g}"' in got for m in names if m != n for g in gear[m]))
b = bots['slime']
for tab, want in ((-3, ('diamond_sword', 'golden_sword', 'iron_sword', 'infinity_bow', 'arrow')), (-2, ('diamond_chestplate', 'golden_chestplate', 'iron_boots')), (-1, ('iron_pickaxe', 'golden_pickaxe', 'diamond_pickaxe'))):
    b.press(b.buttons[tab][0]); time.sleep(.3); offers = [l for l, _ in b.buttons[:-4]]
    con(f'give {b.name_} diamond 9', .05); con(f'give {b.name_} emerald 9', .05); con(f'give {b.name_} gold_nugget 100', .05); con(f'give {b.name_} lapis_lazuli 9', .1)
    for l in offers: b.press(l); time.sleep(.2)
    got = inv(b) + con(f'data get entity {b.name_} equipment', .3); missing = [w for w in want if f'"{w}"' not in got]
    check('category ' + '/'.join(want[:2]), not missing, (missing, offers, b.log[-3:]))
con('mt skip 10')
def duel(thrower, victim):
    tp(bots[victim], 1048.5, 90, -636.5); tp(bots[thrower], 1048.5, 90, -639.5); con(f'effect clear {bots[victim].name_}', .1)
def effects(n): return con(f'data get entity {bots[n].name_} active_effects', .3)
duel('slime', 'blaze'); s = hold(bots['slime'], '"sticky_potion"'); bots['slime'].use(); time.sleep(.8); r = effects('blaze')
check('sticky potion', 'slowness' in r and 'weakness' in r, (s, r)); r = con(f'attribute {bots["blaze"].name_} jump_strength get', .3); check('no jumping', re.search(r' is 0(\.0)?\b', r), r)
duel('cave_spider', 'enderman'); s = hold(bots['cave_spider'], '"spider_poison"'); bots['cave_spider'].use(); time.sleep(.8); r = effects('enderman'); check('spider poison', 'poison' in r, (s, r))
for n, item, eff in (('blaze', 'flaming_wall', 'fire_resistance'), ('enderman', 'dragon_cheer', 'strength')):
    s = hold(bots[n], f'"{item}"'); bots[n].use(); time.sleep(1.9); r = effects(n); check(item, eff in r, (s, r))
duel('blaze', 'slime'); hold(bots['blaze'], '"flaming_rod"'); con(f'effect clear {bots["blaze"].name_}'); tp(bots['blaze'], 1048.5, 90, -638.0); time.sleep(.6); bots['blaze'].attack(bots['slime']); time.sleep(.3)
r = con(f'data get entity {bots["slime"].name_} Fire', .3); check('flaming rod', int((re.search(r'data: (-?\d+)s', r) or [0, 0])[1]) > 0, r)
con('mt stop', .6)
print('parse problems', [t for x in bots.values() for k, t in x.log if k == 'parse'][:3], 'untranslated', [t for x in bots.values() for _, t in x.log if 'mt.' in t][:3], [x.error for x in bots.values()]); print('RESULT', 'OK' if not fails else fails)
