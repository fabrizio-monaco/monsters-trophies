"""Stealing from bases, and computer team mates sharing through the chest. Usage: playtest_home.py <server dir>"""
from playlib import *
W = 'execute in monsterstrophies:arena '
a, b = Bot('SlimeBot', 'en_us'), Bot('BlazeBot', 'de_de'); until(lambda: a.pos and b.pos, 10); time.sleep(.5)
a.cmd('mt bots 0'); time.sleep(.3); a.cmd('mt join slime'); b.cmd('mt join blaze'); time.sleep(.3); con('mt start', .7)
H = 'player_head[custom_data={PublicBukkitValues:{"monsterstrophies:id":"trophy:%s"}}]'
AXE = 'diamond_axe[custom_data={PublicBukkitValues:{"monsterstrophies:id":"beheader"}},can_break={blocks:["minecraft:player_head"]}]'
def bring(p, base, m, x, z): con(f'item replace entity {p.name_} hotbar.4 with {H % m}'); tp(p, *base); hold(p, 'trophy:' + m); p.click(x, 82, z); time.sleep(.4)
def rob(p, x, z, dx=1.5): con(f'item replace entity {p.name_} hotbar.5 with {AXE}'); tp(p, x + dx, 82, z + .5); hold(p, '"beheader"'); p.dig(x, 83, z, 1.9); time.sleep(.6)
head = lambda x, z: 'YES' in con(W + f'if block {x} 83 {z} player_head run say YES')
SB, BB = (1081.5, 82, -604.5), (1081.5, 82, -673.5)
bring(b, BB, 'enderman', 1083, -676); bring(b, BB, 'slime', 1083, -672); check('two trophies at home', head(1083, -676) and head(1083, -672))
rob(a, 1083, -676, -1); check('fresh trophies are safe', head(1083, -676) and a.has('bar', 'still protected'), a.log[-3:])
con('mt skip 125'); a.log.clear(); b.log.clear(); rob(a, 1083, -676, -1)
check('stolen from the pedestal', not head(1083, -676) and 'trophy:enderman' in inv(a), a.log[-4:]); check('owners are alarmed', b.has('title', 'bestohlen') and b.has('chat', 'aus der Basis gestohlen'), b.log[-5:])
con('mt skip 60'); a.log.clear(); rob(a, 1083, -672, -1); check('only one at a time', head(1083, -672), a.log[-3:])
bring(a, SB, 'enderman', 1079, -603); check('counts for the thief', head(1079, -603) and b.has('chat', 'Schleime.*nach Hause'))
con('mt skip 125'); b.log.clear(); rob(a, 1083, -672, -1); check('own head can be freed', not head(1083, -672) and 'trophy:slime' not in inv(a) and b.has('chat', 'eigenen Kopf'), b.log[-4:])
con('mt skip 125'); rob(b, 1079, -603, 2); check('and stolen back', 'trophy:enderman' in inv(b) and a.has('title', 'robbed'), a.log[-4:]); bring(b, BB, 'enderman', 1083, -676); check('returned a second time', head(1083, -676))
con('mt stop', .8); check('pedestals empty after the match', not head(1083, -676)); b.close(); time.sleep(.4)
# team mates
a.log.clear(); a.cmd('mt join slime'); time.sleep(.3); a.cmd('mt bots 1 normal 3'); until(lambda: near(a, *SB), 14); con('gamemode creative SlimeBot'); tp(a, 1069.5, 202, -600); con('tick sprint 14000t', 7); con('tick sprint stop', .4)
gifts = [t for k, t in a.log if 'team chest' in t]; chest = con(W + 'run data get block 1075 71 -605 Items', .4); kinds = {k: sum(map(int, re.findall(r'id: "minecraft:%s", count: (\d+)' % k, chest))) + sum(map(int, re.findall(r'count: (\d+), Slot: \d+b, id: "minecraft:%s"' % k, chest))) for k in ('diamond', 'emerald', 'lapis_lazuli', 'gold_nugget')}
print('  gifts', len(gifts), kinds, gifts[:2]); check('team mates fill the chest', len(gifts) > 1 and 'lapis_lazuli' in chest, chest[-300:]); print('  ', *[l[l.find(']: ') + 3:][:170] for l in con('mt bots status', .3).split('\n') if '[slime]' in l], sep='\n  ')
check('untranslated', not [t for p in (a, b) for _, t in p.log if 'mt.' in t]); check('client fine', not a.error, a.error); con('gamemode adventure SlimeBot'); a.cmd('mt bots 0'); time.sleep(.3)
print('RESULT', 'OK' if not fails else fails)
