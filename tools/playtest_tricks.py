"""Bow, potions and special items of computer players. Usage: playtest_tricks.py <server dir>"""
from playlib import *
a = Bot('SlimeBot', 'en_us'); until(lambda: a.pos, 10); time.sleep(.5)
def match(team, level='hard'):
    a.cmd('mt join ' + team); time.sleep(.4); con('mt bots status'); a.cmd(f'mt bots 3 {level} 1'); until(lambda: a.has('title', '') and a.pos[1] < 100, 14); time.sleep(.5); con('mt bots arm'); con('effect clear SlimeBot resistance')
def e(name): return f'@e[type=mannequin,tag=bot,name={name},limit=1]'
def seen(kind): return 'SEEN' in con(f'execute in monsterstrophies:arena positioned 1046 100 -640 if entity @e[type={kind},distance=..300] run say SEEN', .06)
def provoke(name, dx, dz, dmg=1):
    con(f'execute as {e(name)} at @s run tp SlimeBot ~{dx} ~ ~{dz}', .1); con(f'damage {e(name)} {dmg} minecraft:player_attack by SlimeBot', .05)
def status(name): return next((l for l in con('mt bots status', .15).split('\n') if name + ' [' in l), '')
match('slime')
# open ground in the base of each bot; people get healed so that the test can go on
con('effect give SlimeBot regeneration 60 5 true')
def bow():
    provoke('Funki', -9, 9); return until(lambda: seen('arrow'), 4)
check('bow', any(bow() for _ in range(4)), status('Funki')); n = status('Funki'); check('arrow used', re.search('arrows (\\d+)', n) and int(re.search('arrows (\\d+)', n)[1]) < 8, n)
def poison():
    provoke('Webster', 4, 4); return until(lambda: 'potions 0' in status('Webster'), 3)
check('poison thrown', any(poison() for _ in range(4)), status('Webster')); check('poisoned', until(lambda: 'poison' in con('data get entity SlimeBot active_effects', .1), 2))
con('effect clear SlimeBot poison'); provoke('Ender', 3, 3); check('dragon cheer', until(lambda: 'strength' in con(f'data get entity {e("Ender")} active_effects', .1), 3), status('Ender'))
provoke('Funki', 3, 0, 20); check('flaming wall', until(lambda: 'resistance' in con(f'data get entity {e("Funki")} active_effects', .1), 4), status('Funki'))
con('mt stop', 1); time.sleep(.5); a.log.clear(); match('blaze')
con('give SlimeBot diamond 2'); tp(a, 1070.5 + 2, 71, -673.5); con('effect give SlimeBot regeneration 60 5 true')
def sticky(thief):
    provoke('Glibber', -4, 4); return until(lambda: 'potions 0' in status('Glibber'), 3)
check('no sticky potion without trophy', not sticky(False), status('Glibber'))
con('item replace entity SlimeBot hotbar.5 with player_head[custom_data={PublicBukkitValues:{"monsterstrophies:id":"trophy:slime"}}]')
check('sticky potion against thief', any(sticky(True) for _ in range(4)), status('Glibber'))
check('no bot stuck', 'Bot stuck' not in open(D + '/out.log', errors='replace').read()); check('client fine', not a.error, a.error)
print('RESULT', 'OK' if not fails else fails)
