"""Watches the whole camera tour and checks that every scene is really seen. Takes 70 s. Usage: playtest_tour.py <server dir>"""
from playlib import *
S = [('battlefield', 1102, 148, -672), ('base', 1078, 86, -610), ('gates', 1016, 85, -670), ('mine', 982, 89, -674), ('arena', 1000, 90, -719), ('shop', 1090, 73, -605), ('bridge', 1049, 90, -613), ('tower', 1018, 134, -606), ('trophies', 1045, 156, -646), ('win', 1081, 83, -609)]
b = Bot('Bot_slime'); until(lambda: b.pos, 10); time.sleep(.5); b.cmd('mt tour')
titles = lambda: sum(k == 'title' for k, _ in b.log)
for i, (n, *want) in enumerate(S):
    until(lambda: titles() > i, 9); time.sleep(3); at = b.spawned.get(b.camera)
    check('scene ' + n, at and sum((p - q) ** 2 for p, q in zip(at, want)) < 16, (b.camera, at, want))
check('back in lobby', until(lambda: near(b, 1043.5, 201, -639.5), 9), b.pos)
print('RESULT', 'OK' if not fails else fails)
