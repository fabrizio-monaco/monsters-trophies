"""Shared helpers: console access, checks and inventory lookup."""
import os, re, sys, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bot import Bot
D = sys.argv[1]; fails = []
def con(c, wait=.25):
    p = os.path.getsize(D + '/out.log')
    with open(D + '/in', 'w') as f: f.write(c + '\n')
    time.sleep(wait)
    with open(D + '/out.log', errors='replace') as f: f.seek(p); return re.sub(r'\x1b\[[0-9;]*m', '', f.read())
import atexit
atexit.register(lambda: con("mt stop", .6))
def check(name, ok, info=''):
    print(('PASS ' if ok else 'FAIL ') + name, '' if ok else info, flush=True)
    if not ok: fails.append(name)
def until(f, secs=5):
    t = time.time()
    while time.time() - t < secs:
        if f(): return True
        time.sleep(.1)
    return False
def tp(b, x, y, z):
    con(f'execute in monsterstrophies:arena run tp {b.name_} {x} {y} {z}'); time.sleep(.2)
def near(b, x, y, z, r=2.5): return b.pos and sum((p - q) ** 2 for p, q in zip(b.pos, (x, y, z))) < r * r
def inv(b): return con(f'data get entity {b.name_} Inventory', .35)
def slot_of(b, tag):
    depth, start = 0, 0
    t = inv(b); t = t[t.find('data: ') + 6:]
    for i, c in enumerate(t):
        if c == '{':
            if depth == 0: start = i
            depth += 1
        elif c == '}':
            depth -= 1
            if depth == 0 and tag in t[start:i] and (m := re.search(r'\bSlot: (\d+)b', t[start:i])): return int(m.group(1))
    return -1
def hold(b, tag):
    s = slot_of(b, tag); b.slot(max(0, min(8, s))); time.sleep(.15); return s
def amount(b, item):
    return sum(int(n) for n in re.findall(r'(\d+) \[', con(f'clear {b.name_} {item} 0', .3))) or int((re.search(r'Found (\d+)', con(f'clear {b.name_} {item} 0', .3)) or [0, 0])[1])

