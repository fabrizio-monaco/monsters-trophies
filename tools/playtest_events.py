"""Events, rescue feather and match point. Usage: playtest_events.py <server dir>"""
from playlib import *
a, b = Bot('SlimeBot', 'en_us'), Bot('BlazeBot', 'de_de'); until(lambda: a.pos and b.pos, 10); time.sleep(.5)
a.cmd('mt bots 0'); time.sleep(.3); a.cmd('mt join slime'); b.cmd('mt join blaze'); time.sleep(.3); con('mt start', .7)
W = 'execute in monsterstrophies:arena '
n0 = amount(a, 'feather'); check('everyone starts with a feather', n0 == 1, n0)
# rescue feather: not on the ground, but in the fall
hold(a, 'rescue_feather'); a.use(); time.sleep(.3); check('feather needs a fall', a.has('bar', 'while you are falling') and amount(a, 'feather') == 1, a.log[-2:])
tp(a, 1046.5, 88, -671.5); time.sleep(.3); a.move(); time.sleep(.2); tp(a, 1040.5, 70, -655.5); v0 = a.count.get(101, 0); hold(a, 'rescue_feather'); a.use(); time.sleep(.3)
m = con('data get entity SlimeBot Motion', .3); check('feather used up', amount(a, 'feather') == 0); check('slow falling afterwards', 'slow_falling' in con('data get entity SlimeBot active_effects', .3)); print('  motion', m[-90:].strip()); tp(a, 1081.5, 82, -604.5)
# crates
a.log.clear(); con('mt event crates', .5); check('crates announced', a.has('chat', 'Supply crates') and b.has('chat', 'Vorratskisten'), a.log)
spots = [p for p in ((1046, 88, -674), (1046, 88, -605), (1010, 80, -640), (1079, 80, -640)) if 'YES' in con(W + f'positioned {p[0]}.5 {p[1]} {p[2]}.5 if entity @e[tag=event_crate,distance=..3] run say YES')]
check('two crates at opposite edges', len(spots) == 2, spots)
for bot, p in zip((a, b), spots): tp(bot, p[0] + .5, p[1], p[2] + .5); time.sleep(.4); check('crate opened', amount(bot, 'diamond') == 1 and amount(bot, 'emerald') == 1 and amount(bot, 'gold_nugget') == 8, amount(bot, 'gold_nugget'))
check('crates gone', 'YES' not in con(W + 'positioned 1046 80 -640 if entity @e[tag=event_crate,distance=..200] run say YES'))
# moon
con('mt event moon', .5); e = con('data get entity SlimeBot active_effects', .3); check('moon jump', 'slow_falling' in e and 'jump_boost' in e, e); con('mt skip 46', 2); check('moon ends', 'jump_boost' not in con('data get entity SlimeBot active_effects', .3))
# gold rush
tp(a, 969.5, 78, -664.5); con(W + 'run fill 968 77 -664 970 79 -664 air'); hold(a, 'stone_pickaxe'); a.dig(968, 76, -665, 1.2); time.sleep(.4); check('ore mined', 'YES' in con(W + 'if block 968 76 -665 air run say YES'))
con('mt event gold_rush', .5); check('ores are back at once', 'YES' in con(W + 'if block 968 76 -665 lapis_ore run say YES')); con('mt skip 61', .3)
# bounty
con('effect clear @a resistance'); con('damage BlazeBot 100 minecraft:player_attack by SlimeBot', 1); con('clear BlazeBot'); con('mt event bounty', .6); check('bounty on the best fighter', b.has('chat', 'Besiegt.*SlimeBot'), b.log[-3:])
check('target glows', 'Glowing: 1b' in con('data get entity SlimeBot', .35)); con('effect clear @a resistance'); tp(b, 1070.5, 82, -625.5); con('damage SlimeBot 100 minecraft:player_attack by BlazeBot', .8); check('bounty paid', amount(b, 'gold_nugget') >= 12, amount(b, 'gold_nugget')); time.sleep(.8); check('glow ends', 'Glowing: 1b' not in con('data get entity SlimeBot', .35))
# match point: two trophies at home, the third in hand
H = 'player_head[custom_data={PublicBukkitValues:{"monsterstrophies:id":"trophy:%s"}}]'
for m, x, z in (('blaze', 1083, -607), ('enderman', 1079, -603)):
    con(f'item replace entity SlimeBot hotbar.4 with {H % m}'); tp(a, 1081.5, 82, -604.5); hold(a, 'trophy:' + m); a.click(x, 82, z); time.sleep(.4)
con('mt skip 125'); con('give SlimeBot diamond 2'); tp(a, 1072.5, 71, -604.5); a.click(1070, 74, -605, 5); time.sleep(.3); b.log.clear(); tp(a, 1048.5, 155, -636.5); hold(a, '"beheader"'); a.dig(1050, 155, -636, 1.9); time.sleep(.8)
check('match point announced', b.has('title', 'Matchball'), b.log[-5:]); check('decisive thief glows', 'Glowing: 1b' in con('data get entity SlimeBot', .35))
tp(a, 1081.5, 82, -604.5); hold(a, 'trophy:cave_spider'); a.click(1083, 82, -603); time.sleep(.6); check('victory', a.has('title', 'win'), a.log[-3:]); check('untranslated', not [t for p in (a, b) for _, t in p.log if 'mt.' in t]); check('client fine', not a.error and not b.error, (a.error, b.error))
print('RESULT', 'OK' if not fails else fails)
