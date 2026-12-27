"""Plays a short two-team match with bots. Usage: playtest.py <server dir>"""
from playlib import *

a, b = Bot('SlimeBot', 'en_us'), Bot('BlazeBot', 'de_de')
check('join', until(lambda: a.pos and b.pos, 10), (a.error, b.error))
time.sleep(1); check('lobby position', near(a, 1043.5, 201, -639.5), a.pos)
a.cmd('mt join slime'); b.cmd('mt join blaze'); time.sleep(.4)
check('english', a.has('chat', 'You fight for the.*Slimes'), a.log); check('german', b.has('chat', 'Du kämpfst für Team.*Lohen'), b.log)
for d in ('teams', 'guide', 'stats'): a.cmd('mt ' + d)
check('dialogs', until(lambda: sum(k == 'dialog' for k, _ in a.log) == 3), a.log); check('dialog text', a.has('dialog', 'Choose your team'))
a.cmd('mt ready'); b.cmd('mt ready')
check('match starts', until(lambda: near(a, 1081.5, 82, -604.5) and near(b, 1081.5, 82, -673.5), 14), (a.pos, b.pos, a.error))
check('start hint', b.has('chat', 'Basis von Team.*Endermen'))
con('give SlimeBot diamond 12'); con('give SlimeBot gold_nugget 40'); con('give SlimeBot emerald 8'); con('give BlazeBot diamond 7')
tp(a, 1079.5, 82, -606.5); check('shop pad', until(lambda: near(a, 1086.5, 71, -604.5), 5), a.pos)
tp(a, 1072.5, 71, -604.5)
a.click(1070, 74, -605, 5); a.click(1070, 73, -605, 5); a.click(1070, 74, -604, 5); time.sleep(.5)
check('buy at signs', all(t in inv(a) for t in ('"beheader"', '"bridge"', '"sticky_ball"')), a.log[-4:] + [inv(a)[:1500]])
check('paid', amount(a, 'diamond') == 10 and amount(a, 'gold_nugget') == 36, (amount(a, 'diamond'), amount(a, 'gold_nugget')))
tp(b, 1092.5, 71, -600.5); 
tp(a, 995.5, 82, -673.5); check('mine gate', until(lambda: near(a, 966.5, 83, -668.5)), a.pos)
tp(b, 995.5, 82, -673.5); time.sleep(.5); check('gate closed for others', near(b, 995.5, 82, -673.5), b.pos)
tp(a, 969.5, 78, -664.5); hold(a, 'stone_pickaxe'); con('gamemode spectator BlazeBot'); con('gamemode adventure BlazeBot')
con('execute in monsterstrophies:arena run fill 968 77 -664 970 79 -664 air'); 
a.dig(968, 76, -665, 1.2); time.sleep(.4); check('mine lapis', amount(a, 'lapis_lazuli') == 1, (amount(a, 'lapis_lazuli'), a.pos))
tp(a, 1048.5, 155, -636.5); hold(a, '"beheader"'); a.dig(1050, 155, -636, 1.9); time.sleep(.5)
check('steal trophy', b.has('chat', 'Höhlenspinne.*gestohlen'), (a.log[-3:], a.pos)); check('trophy in hand', 'trophy:cave_spider' in inv(a))
floating = lambda: con('execute in monsterstrophies:arena positioned 1046 100 -640 if entity @e[type=item_display,tag=carried_trophy,distance=..300] run say FLOATING')
check('trophy floats above thief', 'FLOATING' in floating()); check('mask is no head', 'slime_block' in con(f'data get entity {a.name_} equipment.head', .35))
tp(a, 969.5, 78, -664.5); hold(a, 'stone_pickaxe'); a.dig(970, 80, -660, 1.9); time.sleep(.3); check('mining locked', amount(a, 'lapis_lazuli') == 1)
tp(a, 1081.5, 82, -604.5); s = hold(a, 'trophy:cave_spider'); a.click(1079, 82, -603); time.sleep(.3)
check('wrong pedestal', a.has('bar', 'matching pedestal'), (s, a.log[-3:])); a.click(1083, 82, -603); time.sleep(.4)
check('trophy returned', b.has('chat', 'Schleime.*nach Hause'), (s, a.log[-3:]))
check('floating trophy gone', 'FLOATING' not in floating())
tp(a, 1048.5, 155, -636.5)
for t in list(a.times.values()): t.clear()
time.sleep(3.2); tp(a, 1081.5, 82, -604.5); seen = {i: len(set(t)) for i, t in a.times.items()}
check('clock and final phase count', seen.get(112, 0) >= 5, a.times); check('lock bar counts', seen.get(9, 0) >= 2, a.times); check('trophy timer counts', seen.get(101, 0) >= 2, a.times)
# fight
con('mt skip 125'); tp(b, 1048.5, 90, -639.5); tp(a, 1048.5, 90, -638.0); con('effect clear BlazeBot resistance'); b.hp0 = b.hp; hold(a, 'stone_sword'); time.sleep(1.2)
hp = b.hp; a.attack(b); time.sleep(.6); first = b.hp; check('hit', first < hp, (hp, first)); print('  damage', hp - first)
for _ in range(12):
    if amount(b, 'diamond') == 0: break
    tp(b, 1048.5, 90, -639.5); a.attack(b); time.sleep(.45)
check('kill message', a.has('chat', 'slain by') , a.log[-4:]); time.sleep(.6)
check('respawn in shop', near(b, 1076.5, 71, -673.5), b.pos); check('resources lost', amount(b, 'diamond') == 0)
check('kill gives levels', '2 experience levels' in con('experience query SlimeBot levels'))
# reconnect
b.close(); time.sleep(.6); check('disconnect notice', a.has('chat', 'lost the connection'), a.log[-3:]); b = Bot('BlazeBot', 'de_de')
check('reconnect', until(lambda: a.has('chat', 'back in the match'), 8) and until(lambda: near(b, 1076.5, 71, -673.5)), (b.pos, b.error, a.log[-2:]))
# late phase and victory
con('mt skip 1800'); time.sleep(.5); check('final phase', a.has('chat', 'Ores respawn faster'))
for x, z, m, px, pz in ((1043, -636, 'blaze', 1083, -607), (1050, -643, 'enderman', 1079, -603)):
    tp(a, 1072.5, 71, -604.5); a.click(1070, 74, -605, 5); time.sleep(.3); con('mt skip 125'); tp(a, x + (2 if x < 1046 else -2) + .5, 155, z + .5)
    hold(a, '"beheader"'); a.dig(x, 155, z, 1.9); time.sleep(.4); tp(a, 1081.5, 82, -604.5); hold(a, 'trophy:' + m); a.click(px, 82, pz); time.sleep(.4)
check('victory', a.has('title', 'Slimes.*win') and b.has('title', 'Schleime.*gewinnen'), (a.log[-5:], inv(a)[:300]))
check('giant winner', 'GIANT' in con('execute in monsterstrophies:arena positioned 1081 82 -605 if entity @e[type=slime,tag=victory_monster,distance=..5] run say GIANT'))
check('results board', con('execute in monsterstrophies:arena positioned 1081 86 -605 run execute as @e[tag=results,distance=..60] run say PART', .5).count('PART') > 15)
check('comeback nuggets', b.has('chat', 'Trostpreis'))
con('mt stop', .8); check('back to lobby', near(a, 1043.5, 201, -639.5), a.pos)
r = con('execute in monsterstrophies:arena if block 1083 83 -603 air if block 968 76 -665 lapis_ore if block 1050 155 -636 player_head run say RESETOK', .5); check('giant gone', 'GIANT' not in con('execute in monsterstrophies:arena positioned 1081 82 -605 if entity @e[tag=victory_monster,distance=..50] run say GIANT'))
check('map reset', 'RESETOK' in r, r)
a.cmd('mt tour'); time.sleep(4); check('camera tour', a.count.get(95, 0) > 0 and a.has('title', 'battlefield'), a.count.get(95)); 
print('packets: sidebar', a.count.get(112), 'bossbar', a.count.get(9), 'waypoint', a.count.get(141), 'particles', a.count.get(48), 'errors', a.error, b.error)
print('untranslated:', [t for bot in (a, b) for _, t in bot.log if 'mt.' in t][:3]); print('RESULT', 'OK' if not fails else fails)
