"""Optional rules. Needs carrier-glow: true, short-game: true, time-limit-minutes: 60. Usage: playtest_options.py <server dir>"""
from playlib import *

def begin():
    a, b = Bot('Bot_slime'), Bot('Bot_blaze'); until(lambda: a.pos and b.pos, 10); a.cmd('mt join slime'); b.cmd('mt join blaze'); time.sleep(.4); con('mt start', .6); return a, b
def steal(a, x, z, m):
    con(f'give {a.name_} diamond 2'); tp(a, 1072.5, 71, -604.5); a.click(1070, 74, -605, 5); time.sleep(.3); con('mt skip 125')
    tp(a, x + 2.5, 155, z + .5); hold(a, '"beheader"'); a.dig(x, 155, z, 1.9); time.sleep(.4); check('stole ' + m, 'trophy:' + m in inv(a), a.log[-3:])
a, b = begin(); check('started', near(a, 1081.5, 82, -604.5), a.pos)
steal(a, 1043, -636, 'blaze'); tp(a, 1081.5, 82, -604.5)
check('carrier glow', until(lambda: 'Glowing: 1b' in con(f'data get entity {a.name_}', .15) or 'glowing' in con(f'data get entity {a.name_} active_effects', .15), 16))
tp(a, 1081.5, 82, -604.5); hold(a, 'trophy:blaze'); a.click(1083, 82, -607); time.sleep(.5)
check('short game won with one trophy', a.has('title', 'win'), a.log[-4:]); con('mt stop', .8); a.close(); b.close(); time.sleep(.6)
a, b = begin(); steal(a, 1043, -636, 'blaze'); tp(a, 1081.5, 82, -604.5)
F = 'execute in monsterstrophies:arena positioned 1046 100 -640 if entity @e[type=item_display,tag=carried_trophy,distance=..300] run say FLOATING'
check('floating before end', 'FLOATING' in con(F)); con('mt skip 3605', .8); check('nothing floats after end', 'FLOATING' not in con(F)); check('time limit ends match', a.has('title', '') and (a.has('chat', '(?i)draw|time') or a.has('title', '(?i)draw|win|time')), a.log[-5:]); print('  end:', a.log[-3:])
print('RESULT', 'OK' if not fails else fails)
