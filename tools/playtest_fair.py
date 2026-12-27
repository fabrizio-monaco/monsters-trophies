"""Tries out unfair tactics: every check passes if the game prevents the trick. Usage: playtest_fair.py <server dir>"""
from playlib import *
from bot import vi
a, b = Bot('SlimeBot', 'en_us'), Bot('BlazeBot', 'de_de'); until(lambda: a.pos and b.pos, 10); time.sleep(.5)
a.cmd('mt bots 0'); time.sleep(.3); a.cmd('mt join slime'); b.cmd('mt join blaze'); time.sleep(.3); con('mt start', .7); con('effect clear @a resistance'); con('mt skip 35')
W = 'execute in monsterstrophies:arena '
head = lambda m: 'player_head[custom_data={PublicBukkitValues:{"monsterstrophies:id":"trophy:%s"}}]' % m
def give(p, m): con(f'item replace entity {p.name_} hotbar.4 with {head(m)}'); time.sleep(.25)
def has(p, m): return 'trophy:' + m in inv(p)
def block(x, y, z, kind): return 'YES' in con(W + f'if block {x} {y} {z} {kind} run say YES')
def ground(): return 'YES' in con(W + 'positioned 1046 100 -640 if entity @e[type=item_display,tag=dropped_trophy,distance=..300] run say YES')
def speed(p): return 'speed' in con(f'data get entity {p.name_} active_effects', .3)
# 1 building: seal the gate to the enemy's mine and cover the jump pad
con('give SlimeBot lime_concrete[can_place_on={blocks:["lime_concrete","lapis_block"]},custom_data={PublicBukkitValues:{"monsterstrophies:id":"bridge"}}] 32')
for n, x, y, z in (('seal enemy gate', 1012, 81, -590), ('cover jump pad', 1047, 87, -642), ('block enemy pedestals', 1079, 82, -670)):
    con(W + f'run setblock {x} {y} {z} lime_concrete'); con(W + f'run setblock {x} {y+1} {z} air'); con(W + f'run setblock {x} {y+2} {z} air'); tp(a, x + 1.5, y + 2, z - 1.5); hold(a, 'bridge'); a.click(x, y, z, 1); time.sleep(.4)
    check('no way to ' + n, not block(x, y + 1, z, 'lime_concrete'))
tp(a, 1046.5, 88, -671.5); hold(a, 'bridge'); con(W + 'run setblock 1046 87 -670 air')
a.click(1046, 87, -671, 3); time.sleep(.4); check('bridge can be built', block(1046, 87, -670, 'lime_concrete'))
con(W + 'run fill 1066 81 -636 1076 81 -621 stone'); con(W + 'run fill 1066 82 -636 1076 84 -621 air')
# 2 hiding with a trophy in places nobody else can enter
give(a, 'blaze'); tp(a, 995.5, 82, -673.5); time.sleep(.6); check('no hiding in the mine', near(a, 995.5, 82, -673.5), a.pos)
tp(a, 1079.5, 82, -606.5); time.sleep(4); check('no hiding in the shop', a.pos[1] > 80, a.pos)
check('thieves are slower', not speed(a)); 
# 3 throwing the trophy away before dying, dying with it
tp(a, 1070.5, 82, -625.5); hold(a, 'trophy:blaze'); con('execute as SlimeBot run say x', .1); a.send(41, b'\x05' + b'\0' * 8 + b'\0' + b'\0'); time.sleep(.5)
check('thrown trophy lies visibly on the ground', ground() and not has(a, 'blaze'), inv(a)[-600:]); check('speed is back', speed(a))
tp(b, 1070.5, 82, -625.5); check('owners recover their trophy', until(lambda: not ground(), 4) and not has(b, 'blaze')); check('reward for that', amount(b, 'gold_nugget') > 0)
give(a, 'enderman'); tp(a, 1070.5, 82, -625.5); time.sleep(.3); con('damage SlimeBot 100 minecraft:player_attack by BlazeBot', .8); check('dead thief drops the trophy', ground())
check('bounty for stopping a thief', amount(b, 'gold_nugget') >= 6, amount(b, 'gold_nugget')); tp(b, 1072.5, 82, -632.5); time.sleep(1.6); tp(b, 1070.5, 82, -625.5); check('others can take it', until(lambda: has(b, 'enderman'), 3))
# 4 logging out
con('clear BlazeBot gold_nugget'); con('give BlazeBot gold_nugget 20'); con('clear SlimeBot gold_nugget'); con('damage BlazeBot 1 minecraft:player_attack by SlimeBot', .3); b.close(); time.sleep(.8)
check('logging out drops the trophy', ground()); check('fleeing from a fight counts as defeat', amount(a, 'gold_nugget') >= 10, amount(a, 'gold_nugget'))
b = Bot('BlazeBot', 'de_de'); until(lambda: b.pos, 8); time.sleep(1); check('back in the shop without loot', near(b, 1076.5, 71, -673.5) and not has(b, 'enderman') and amount(b, 'gold_nugget') == 0, b.pos)
# 5 sniping from the glide pad while invulnerable; first from somewhere else to be sure that the test client can shoot
con('give SlimeBot bow'); con('give SlimeBot arrow 5')
def shoot():
    s = hold(a, '"minecraft:bow"'); a.use(); time.sleep(1.3); a.send(41, vi(6) + b'\0' * 8 + b'\0' + vi(a.seq + 1)); time.sleep(.4); return amount(a, 'arrow')
tp(a, 1070.5, 82, -625.5); n = shoot(); check('shooting works', n == 4, n); tp(a, 1025.5, 124, -634.5); time.sleep(.4); n2 = shoot(); check('no shooting while invulnerable', n2 == n, (n, n2))
# 6 alarm
con('mt skip 125'); con('give SlimeBot diamond 2'); tp(a, 1072.5, 71, -604.5); a.click(1070, 74, -605, 5); time.sleep(.4); b.log.clear(); a.log.clear()
tp(a, 1045.5, 155, -635.5); hold(a, '"beheader"'); a.dig(1043, 155, -636, 2); time.sleep(.6)
check('stolen', b.has('chat', 'gestohlen'), (a.log[-3:], b.log)); check('no false alarm for the owners', not b.has('title', 'gestohlen'), b.log); check('owners know that nothing is lost', b.has('chat', 'verliert nichts'), b.log)
check('client fine', not a.error and not b.error, (a.error, b.error)); print('RESULT', 'OK' if not fails else fails)
