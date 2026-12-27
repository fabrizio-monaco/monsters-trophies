"""One player against computer opponents, sped up. Usage: playtest_bots.py <server dir> [seconds]"""
from playlib import *
LEVEL = sys.argv[3] if len(sys.argv) > 3 else 'hard'
SECS = int(sys.argv[2]) if len(sys.argv) > 2 else 55
COUNT = sys.argv[4] if len(sys.argv) > 4 else '1'
a = Bot('SlimeBot', 'en_us'); check('join', until(lambda: a.pos, 10), a.error); time.sleep(.6)
a.cmd('mt bots'); check('dialog', until(lambda: a.has('dialog', 'Play against the computer')), a.log)
a.cmd('mt join slime'); time.sleep(.3); a.cmd('mt bots 3 ' + LEVEL + ' ' + COUNT + ''); check('announced', until(lambda: a.has('chat', 'Computer opponents')), a.log[-4:])
check('alone against computers starts', until(lambda: near(a, 1081.5, 82, -604.5), 14), a.pos)
st = con('mt bots status', .4); check('three opponents', st.count('rescues') == 4 * int(COUNT) - 1, st)
# fight one: damage both ways, knockback, death, reward
E = '@e[type=mannequin,tag=bot,name=Funki,limit=1]'
con('effect clear SlimeBot resistance'); con(f'execute at {E} run tp SlimeBot ~1.5 ~ ~'); hp = a.hp; time.sleep(2.5)
if LEVEL != 'hard': check('passer-by left alone', a.hp == hp, (hp, a.hp))
health = lambda: float((re.search(r'data: ([\d.]+)f', con(f'data get entity {E} Health')) or [0, 0])[1])
con(f'effect give {E} regeneration 1 9'); h = health(); con(f'damage {E} 6 minecraft:player_attack by SlimeBot', .1); check('player hits bot', health() < h, (h, health()))
def beaten():
    con(f'execute at {E} run tp SlimeBot ~1.5 ~ ~', .5); return a.hp < 20
check('bot hits back', until(beaten, 12), a.hp); con('effect give SlimeBot resistance 60 4 true')
con(f'damage {E} 200 minecraft:player_attack by SlimeBot', .5); check('kill counted', a.has('chat', 'Funki.*SlimeBot|SlimeBot.*Funki'), a.log[-4:])
check('dead bot returns', until(lambda: 'Funki' in con(f'data get entity {E} CustomName', .2), 17))
con('gamemode creative SlimeBot'); tp(a, 1069.5, 202, -600)
log = lambda: open(D + '/out.log', errors='replace').read(); start = len(log())
con('tick sprint 36000t'); t = time.time(); last = ''; first = None
while time.time() - t < SECS:
    time.sleep(2.5 if first else .3); s = con('mt bots status', .3); new = [re.sub(r'.*INFO\]: ', '', l) for l in s.split('\n') if 'rescues' in l]
    if new and new != last: last = new; clock = re.search(r'Match time (\S+)', s)[1]; gears = [l.split(' at ')[0] + l[l.find(', carrying'):].replace(', beheader', ' b').replace('diamonds','d').replace('nuggets','n').replace('blocks','bl') for l in new]; (first or time.time() - t > SECS - 6) and print(clock, *gears, sep=' | ')
    if not first and 'has captured the trophy' in log()[start:]: first = re.search(r'Match time (\S+)', s)[1]; print('FIRST THEFT before', first)
    if re.search(r'won|wins|win ', log()[start:]) : break
con('tick sprint stop', .5); out = re.sub(r'\x1b\[[0-9;]*m', '', log()[start:])
ev = [re.sub(r'.*INFO\]: ', '', l) for l in out.split('\n') if re.search('captured|stolen|returned the|stuck|killed|fell|died|slain|win|Draw|sprint|completed', l)]
print(*ev[:60], sep='\n')
check('bots steal', 'has captured the trophy' in out); check('bots return trophies', 'returned the trophy' in out); check('no bot stuck', 'stuck' not in out, out.count('stuck'))
check('client fine', not a.error, a.error); con('gamemode adventure SlimeBot'); con('mt stop', .8)
check('bots gone', 'GONE' in con('execute in monsterstrophies:arena positioned 1046 100 -640 unless entity @e[type=mannequin,tag=bot,distance=..400] run say GONE'))
print('RESULT', 'OK' if not fails else fails)
