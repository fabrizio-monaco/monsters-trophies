"""Minimal Minecraft 26.3 client for automated playtests against an offline-mode server."""
import os, re, socket, struct, threading, time, uuid, zlib

def vi(n):
    n &= 0xffffffff; o = b''
    while True:
        b = n & 0x7f; n >>= 7
        o += bytes([b | (0x80 if n else 0)])
        if not n: return o
def st(s): b = s.encode(); return vi(len(b)) + b
def rvi(b, p):
    r = s = 0
    while True:
        c = b[p]; p += 1; r |= (c & 0x7f) << s; s += 7
        if not c & 0x80: return r - (1 << 32) if r >> 31 else r, p
def pos(x, y, z): return struct.pack('>Q', ((x & 0x3ffffff) << 38) | ((z & 0x3ffffff) << 12) | (y & 0xfff))
def nbt(b, p, t):
    if t in (1, 2, 3, 4, 5, 6): f = ' bhiqfd'[t]; return struct.unpack_from('>' + f, b, p)[0], p + struct.calcsize('>' + f)
    if t == 8: n = struct.unpack_from('>H', b, p)[0]; return b[p+2:p+2+n].decode('utf8', 'replace'), p + 2 + n
    if t == 11: n = struct.unpack_from('>i', b, p)[0]; return struct.unpack_from(f'>{n}i', b, p + 4), p + 4 + 4 * n
    if t in (7, 12): n = struct.unpack_from('>i', b, p)[0]; return None, p + 4 + n * {7: 1, 11: 4, 12: 8}[t]
    if t == 9:
        e, n = b[p], struct.unpack_from('>i', b, p + 1)[0]; p += 5; o = []
        for _ in range(n): v, p = nbt(b, p, e); o.append(v)
        return o, p
    o = {}
    while b[p]:
        e = b[p]; k, p = nbt(b, p + 1, 8); o[k], p = nbt(b, p, e)
    return o, p + 1
def plain(c):
    if isinstance(c, str): return c
    if isinstance(c, list): return ''.join(map(plain, c))
    if '' in c: return plain(c[''])
    return str(c.get('text', '')) + (c.get('translate', '') + ' '.join(map(plain, c.get('with', []))) if 'translate' in c else '') + ('*' if 'sprite' in c or 'player' in c else '') + plain(c.get('extra', []))
def strings(c):
    if isinstance(c, str): return c + ' '
    return ''.join(map(strings, c.values() if isinstance(c, dict) else c)) if isinstance(c, (dict, list)) else ''
def text(b):
    c = nbt(b, 1, b[0])[0]; return plain(c)
def dialog(b):
    v, p = rvi(b, 0); c = nbt(b, p + 1, b[p])[0]; return strings(c)
def buttons(b):
    v, p = rvi(b, 0); c = nbt(b, p + 1, b[p])[0]; return [(plain(a['label']), a.get('action')) for a in c.get('actions', []) if isinstance(a, dict)]

class Bot(threading.Thread):
    def __init__(s, name, locale='en_us', port=int(os.environ.get('MT_PORT', 25565))):
        super().__init__(daemon=True); s.name_ = name; s.locale = locale; s.port = port
        s.state = 'login'; s.comp = -1; s.log = []; s.count = {}; s.times = {}; s.pos = None; s.hp = 20; s.seq = 0; s.lock = threading.Lock(); s.error = None; s.entities = {}; s.effects = []; s.spawned = {}; s.camera = None; s.buttons = []
        s.sock = socket.create_connection(('127.0.0.1', port)); s.buf = b''
        s.raw(vi(0) + vi(777) + st('127.0.0.1') + struct.pack('>H', port) + vi(2)); s.raw(vi(0) + st(name) + uuid.uuid3(uuid.NAMESPACE_DNS, name).bytes)
        s.start()
    def raw(s, d):
        with s.lock:
            if s.comp >= 0: d = vi(len(d)) + zlib.compress(d) if len(d) >= s.comp else vi(0) + d
            s.sock.sendall(vi(len(d)) + d)
    def send(s, i, d=b''): s.raw(vi(i) + d)
    def need(s, n):
        while len(s.buf) < n:
            r = s.sock.recv(65536)
            if not r: raise EOFError
            s.buf += r
    def packet(s):
        n = 1
        while True:
            s.need(n)
            if not s.buf[n-1] & 0x80: break
            n += 1
        l, p = rvi(s.buf, 0); s.need(p + l); d = s.buf[p:p+l]; s.buf = s.buf[p+l:]
        if s.comp >= 0:
            u, q = rvi(d, 0); d = zlib.decompress(d[q:]) if u else d[q:]
        i, q = rvi(d, 0); return i, d[q:]
    def run(s):
        try:
            while True:
                i, d = s.packet()
                try: s.handle(i, d)
                except (KeyError, IndexError, struct.error, TypeError) as e: s.log.append(('parse', f'{i} {e!r} {d[:80]}'))
        except Exception as e: s.error = s.error or repr(e)
    def handle(s, i, d):
        if s.state == 'login':
            if i == 3: s.comp = rvi(d, 0)[0]
            elif i == 0: s.error = d.decode('utf8', 'replace')
            elif i == 2:
                s.send(3); s.state = 'config'
                s.send(0, st(s.locale) + b'\x04' + vi(0) + b'\x01\x7f' + vi(1) + b'\x00\x01' + vi(0))
        elif s.state == 'config':
            if i == 2: s.error = text(d)
            elif i == 3: s.send(3); s.state = 'play'
            elif i == 4: s.send(4, d)
            elif i == 5: s.send(5, d)
            elif i == 15: s.send(7, d)
        else:
            s.count[i] = s.count.get(i, 0) + 1
            for t in re.findall(rb'\d+:\d\d', d) if i in (9, 101, 112) else (): s.times.setdefault(i, []).append(t.decode())
            if i == 45: s.send(28, d)
            elif i == 62: s.send(45, d)
            elif i == 11: s.send(11, struct.pack('>f', 20))
            elif i == 50: s.send(44)
            elif i == 73:
                t, p = rvi(d, 0); v = struct.unpack_from('>6d2fi', d, p); f = v[8]; o = s.pos or (0, 0, 0)
                s.pos = tuple(v[k] + (o[k] if f >> k & 1 else 0) for k in range(3)); s.send(0, vi(t) + struct.pack('>3d2f', *s.pos, v[6], v[7]))
            elif i == 106:
                s.hp = struct.unpack_from('>f', d)[0]
                if s.hp <= 0: s.send(12, vi(0))
            elif i == 1:
                e, p = rvi(d, 0); s.entities[d[p:p+16]] = e; q = rvi(d, p + 16)[1]; s.spawned[e] = struct.unpack_from('>3d', d, q)
            elif i == 32: s.error = text(d)
            elif i == 95: s.camera = rvi(d, 0)[0]
            elif i == 78:
                n, p = rvi(d, 0)
                for _ in range(n): e, p = rvi(d, p); s.spawned.pop(e, None)
            elif i == 135: s.effects.append(d)
            elif i in (124, 89, 116, 114, 143):
                if i == 143: s.buttons = buttons(d)
                s.log.append(({124: 'chat', 89: 'bar', 116: 'title', 114: 'sub', 143: 'dialog'}[i], (dialog if i == 143 else text)(d)))
    # actions
    def move(s, x=None, y=None, z=None):
        if x is not None: s.pos = (x, y, z)
        s.send(30, struct.pack('>3d', *s.pos) + b'\x01')
    def cmd(s, c): s.send(7, st(c))
    def slot(s, n): s.send(54, struct.pack('>h', n))
    def use(s): s.seq += 1; s.send(67, vi(0) + vi(s.seq) + struct.pack('>2f', 0, 0))
    def click(s, x, y, z, face=1): s.seq += 1; s.send(66, vi(0) + pos(x, y, z) + vi(face) + struct.pack('>3f', .5, .5, .5) + b'\x00\x00' + vi(s.seq))
    def dig(s, x, y, z, secs):
        s.send(33, b'\x01'); time.sleep(.1); s.seq += 1; s.send(41, vi(0) + pos(x, y, z) + b'\x01' + vi(s.seq)); time.sleep(secs)
        s.seq += 1; s.send(41, vi(3) + pos(x, y, z) + b'\x01' + vi(s.seq))
    def attack(s, other): s.send(1, vi(s.entities[uuid_of(other.name_)]))
    def press(s, label):
        a = next(a for l, a in s.buttons if label in l); ids = a['additions']['id']
        n = b'\x0a' + b'\x0b\x00\x02id' + struct.pack('>i4i', 4, *ids) + b'\x00'
        s.send(68, st(a['id']) + vi(len(n)) + n)
    def interact(s, eid): s.send(26, vi(eid) + vi(0) + b'\x00\x00')
    def attack_id(s, eid): s.send(1, vi(eid))
    def has(s, kind, pattern): return any(k == kind and re.search(pattern, t) for k, t in s.log)
    def close(s): s.sock.close()

def uuid_of(name):
    import hashlib
    h = bytearray(hashlib.md5(('OfflinePlayer:' + name).encode()).digest()); h[6] = h[6] & 0x0f | 0x30; h[8] = h[8] & 0x3f | 0x80; return bytes(h)
