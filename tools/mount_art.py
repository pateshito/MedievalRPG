"""The mounts of the races and the steam car of the gnomes: model, coats, saddle, armour and the icon of what each one does.

Each creature is boxes on named parts, painted texel by texel from their place in space, so that belly, stripes and spots go
on from one box to the next. The model is written as data and the game builds its parts from it. From this file come:

  mounts/<kind>.json                          parts, pivots, boxes and their place in the texture
  textures/entity/mount/<kind>_<0..2>.png     the three coats
  textures/entity/mount/<kind>_saddle.png     the saddle, in the style of the race that rides it
  textures/entity/mount/<kind>_armor.png      the armour, grey: the game gives it the colour of the metal
  textures/entity/mount/<kind>_glow.png       what shines in the dark, for those that have it
  textures/gui/mount/<kind>.png               the icon of what it does
  textures/item/netherite_mount_armor.png

Run from the project root: python3 tools/mount_art.py [kind ...]
With --preview it also draws them in build/previews/mounts*.png; with --check it looks for faces on the same plane.
"""
import functools, json, math, os, sys
from PIL import Image, ImageDraw

import brush

ASSETS = 'src/main/resources/assets/medievalrpg'
PREVIEWS = 'build/previews'
SIDES = ('right', 'left')


# =====================================================================================================================
# Shapes. Vanilla entity space: pixels, y down, the ground at y = 24, the head to -z and the right side at -x.

class Box:
    def __init__(self, x, y, z, w, h, d, tag, **opts):
        self.at, self.size, self.tag = (x, y, z), (w, h, d), tag
        assert all(float(s).is_integer() for s in self.size), (tag, self.size)
        self.size = tuple(int(s) for s in self.size)
        # What ends in points above is thinner: the gaps between them have no walls and would be seen.
        self.inflate, self.opts = opts.pop('inflate', -0.3 if 'cut_top' in opts and 1 in (w, d) else 0), opts
        self.mirror, self.twin, self.uv = False, None, None

    def flipped(self):
        """The same box on the other side of the body, with the same place in the texture."""
        out = Box(-self.at[0] - self.size[0], self.at[1], self.at[2], *self.size, self.tag, inflate=self.inflate, **self.opts)
        out.mirror, out.twin = True, self
        return out


class Part:
    def __init__(self, name, parent, pivot, turn, boxes):
        self.name, self.parent, self.pivot, self.boxes = name, parent, tuple(pivot), boxes
        self.turn = tuple(math.radians(a) for a in turn)


class Mount:
    def __init__(self, kind):
        self.kind, self.parts, self.names, self.size = kind, [], {}, (64, 64)
        self.seat = self.second = (24, 0)

    def part(self, name, parent, pivot, *boxes, turn=(0, 0, 0)):
        """{pivot} counts from that of the parent. {turn} in degrees."""
        assert name not in self.names and (parent is None or parent in self.names), name
        made = [b if isinstance(b, Box) else Box(*b[:7], **(b[7] if len(b) > 7 else {})) for b in boxes]
        self.names[name] = part = Part(name, parent, pivot, turn, made)
        self.parts.append(part)
        return part

    def pair(self, name, parent, pivot, *boxes, turn=(0, 0, 0)):
        """Two equal parts, given as the one on the right. The %s of the names is the side."""
        side = lambda text, which: text % which if text and '%s' in text else text
        right = self.part(side(name, 'right'), side(parent, 'right'), pivot, *boxes, turn=turn)
        left = self.part(side(name, 'left'), side(parent, 'left'), (-pivot[0], pivot[1], pivot[2]), turn=(turn[0], -turn[1], -turn[2]))
        left.boxes = [b.flipped() for b in right.boxes]

    def matrices(self, pose=None):
        """The place of each part: rows of a 3 x 4 matrix. {pose} adds turns in radians to some."""
        out = {}
        for part in self.parts:
            turn = part.turn
            if pose and part.name in pose:
                turn = tuple(a + b for a, b in zip(turn, pose[part.name]))
            own = [row + [p] for row, p in zip(turned(*turn), part.pivot)]
            out[part.name] = joined(out[part.parent], own) if part.parent else own
        return out

    def owner(self, kind):
        """Whether a part belongs to the coat, the saddle or the armour."""
        return 'saddle' if kind.startswith('saddle') else 'armor' if kind.startswith('armor') else 'coat'


def turned(x, y, z):
    """Vanilla order: first x, then y, then z."""
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    return [[cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx], [sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx], [-sy, cy * sx, cy * cx]]


def joined(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) + (a[i][3] if j == 3 else 0) for j in range(4)] for i in range(3)]


def placed(m, p):
    return tuple(row[0] * p[0] + row[1] * p[1] + row[2] * p[2] + row[3] for row in m)


def faces(box):
    """Each face as (name, u, v, width, height, corner, step along u, step along v), in the space of its part."""
    (x0, y0, z0), (w, h, d), g = box.at, box.size, box.inflate
    x0, y0, z0 = x0 - g, y0 - g, z0 - g
    sx, sy, sz = [(s + 2 * g) / s if s else 1 for s in (w, h, d)]
    x1, y1, z1 = x0 + w + 2 * g, y0 + h + 2 * g, z0 + d + 2 * g
    u, v = box.uv or (0, 0)
    if box.mirror:
        x0, x1, sx = x1, x0, -sx
    return (('top', u + d, v, w, d, (x0, y0, z1), (sx, 0, 0), (0, 0, -sz)), ('bottom', u + d + w, v, w, d, (x0, y1, z1), (sx, 0, 0), (0, 0, -sz)),
            ('right', u, v + d, d, h, (x0, y0, z1), (0, 0, -sz), (0, sy, 0)), ('front', u + d, v + d, w, h, (x0, y0, z0), (sx, 0, 0), (0, sy, 0)),
            ('left', u + d + w, v + d, d, h, (x1, y0, z0), (0, 0, sz), (0, sy, 0)), ('back', u + 2 * d + w, v + d, w, h, (x1, y0, z1), (-sx, 0, 0), (0, sy, 0)))


def pack(mount):
    """A place in the texture for every box: the tallest first, each at the lowest gap of the skyline."""
    boxes = sorted((b for part in mount.parts for b in part.boxes if not b.twin), key=lambda b: (-(b.size[1] + b.size[2]), -(b.size[0] + b.size[2])))
    for wide, tall in ((64, 64), (128, 64), (128, 128), (256, 128), (256, 256), (512, 256), (512, 512)):
        sky, fits = [0] * wide, True
        for box in boxes:
            w, h, d = box.size
            bw, bh = 2 * (w + d), h + d
            best = min(((max(sky[x:x + bw]), x) for x in range(wide - bw + 1)), default=(tall, 0))
            if best[0] + bh > tall:
                fits = False
                break
            box.uv = best[1], best[0]
            sky[best[1]:best[1] + bw] = [best[0] + bh] * bw
        if fits:
            mount.size = wide, tall
            break
    else:
        raise SystemExit(mount.kind + ': the texture is too small')
    for part in mount.parts:
        for box in part.boxes:
            if box.twin:
                box.uv = box.twin.uv


# =====================================================================================================================
# Colour and noise.

@functools.lru_cache(None)
def ramp(base):
    return brush.ramp(base)


def shade(base, level):
    """A tone of a colour: 0 is its outline, 3 the colour and 4 its light. In steps, as if chosen from a palette."""
    level = max(0, min(4, round(level * 3) / 3))
    tones, low = ramp(tuple(int(c) for c in base[:3])), min(3, int(level))
    return tuple(int(a + (b - a) * (level - low)) for a, b in zip(tones[low], tones[low + 1]))


def mix(a, b, t):
    return tuple(int(p + (q - p) * max(0, min(1, t))) for p, q in zip(a, b))


def dice(a, b=0, c=0, seed=0):
    n = (math.floor(a) * 374761393 + math.floor(b) * 668265263 + math.floor(c) * 1440662683 + seed * 1274126177) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    n = ((n ^ (n >> 15)) * 2246822519) & 0xffffffff
    return ((n ^ (n >> 16)) & 0xffff) / 65535


def cloud(x, y, z, seed=0):
    """Soft noise, 0 to 1."""
    i, j, k = math.floor(x), math.floor(y), math.floor(z)
    ease = lambda t: t * t * (3 - 2 * t)
    a, b, c, out = ease(x - i), ease(y - j), ease(z - k), 0
    for di in (0, 1):
        for dj in (0, 1):
            for dk in (0, 1):
                out += (a if di else 1 - a) * (b if dj else 1 - b) * (c if dk else 1 - c) * dice(i + di, j + dj, k + dk, seed)
    return out


@functools.lru_cache(300000)
def cells(x, y, z, seed=0):
    """Distance to the nearest of some scattered points, and how much further the next one is."""
    i, j, k, near = math.floor(x), math.floor(y), math.floor(z), []
    for a in range(i - 1, i + 2):
        for b in range(j - 1, j + 2):
            for c in range(k - 1, k + 2):
                near.append(math.dist((x, y, z), (a + dice(a, b, c, seed), b + dice(a, b, c, seed + 1), c + dice(a, b, c, seed + 2))))
    near.sort()
    return near[0], near[1] - near[0]


class Texel:
    """A pixel of a face: x, y in it, its place in the part (lx, ly, lz) and in the world (X, Y, Z), and how many pixels
    of the box are in front of it (f), behind (b), to its right (l) and above (t)."""
    def __init__(self, part, box, face, x, y, w, h, local, world):
        self.part, self.box, self.tag, self.opts = part.name, box, box.tag, box.opts
        self.face, self.x, self.y, self.w, self.h = face, x, y, w, h
        self.lx, self.ly, self.lz = local
        self.X, self.Y, self.Z = world
        (x0, y0, z0), (bw, bh, bd) = box.at, box.size
        self.l, self.t, self.f = (max(0, min(s - 1, int(c - o))) for c, o, s in zip(local, (x0, y0, z0), (bw, bh, bd)))
        self.b, self.under = bd - 1 - self.f, bh - 1 - self.t
        self.side, self.upright = face in SIDES, face not in ('top', 'bottom')
        self.m = abs(self.lx - (x0 + bw / 2))  # From the middle of the box.

    def stamp(self, rows, x, y, legend, where='side'):
        """A picture on a face. On the sides, x counts from the front; a missing letter paints nothing."""
        if self.side != (where == 'side') or not self.side and self.face != where:
            return None
        rows = rows.split()
        i, j = (self.f if self.side else self.l) - x, (self.t if self.upright else self.b if self.face == 'top' else self.f) - y
        return legend.get(rows[j][i]) if 0 <= j < len(rows) and 0 <= i < len(rows[j]) else None

    def grain(self, long=2, seed=0):
        """Short hairs along the box: down the sides and to the back on the top."""
        along, other = (self.ly, self.lz) if self.upright else (self.lz, self.ly)
        shift = dice(self.lx, other, seed=seed + 3) * long
        return dice(self.lx if not self.side else self.box.at[0], (along + shift) // long, other, seed)

    def light(self):
        """The light painted on every material: higher is lighter and the last row is dark."""
        if self.face == 'top':
            return 0.3
        if self.face == 'bottom':
            return -0.9
        out = 0.3 - 0.6 * (self.y + 0.5) / self.h
        if self.h > 2:
            out += 0.35 if self.y == 0 else -0.6 if self.y == self.h - 1 else 0
        return out - (0.15 if self.w > 3 and self.x in (0, self.w - 1) else 0)


def edge(kind, i, n, seed):
    """How many pixels an edge loses at {i} of {n}: ('rag', 3), ('point', 4), ('scallop', 2, 5)..."""
    shape, deep = kind[0], kind[1]
    across = 2 * (i + 0.5) / n - 1
    if shape == 'rag':
        return int(dice(i, seed, 5) * (deep + 0.99))
    if shape == 'tuft':  # Locks of three hairs, the middle one longer.
        return min(deep, int(dice(i // 3, seed, 9) * (deep - 0.01)) + (i % 3 != 1))
    if shape == 'point':
        return int(abs(across) * deep + 0.3)
    if shape == 'round':
        return round((1 - math.sqrt(max(0, 1 - across * across))) * deep)
    if shape == 'scallop':
        across = 2 * (i % kind[2] + 0.5) / kind[2] - 1
        return round((1 - math.sqrt(max(0, 1 - across * across))) * deep)
    if shape == 'fringe':
        return deep if i % 2 else 0
    if shape == 'corner':  # Only its first pixels, as many as kind[2].
        return int(max(0, 1 - (i + 0.5) / kind[2]) * deep + 0.3)
    if shape == 'slant':
        return int((1 - (i + 0.5) / n) * deep + 0.3)
    if shape == 'slant_back':
        return int((i + 0.5) / n * deep + 0.3)
    if shape == 'saw':
        return deep - round(abs((i % kind[2]) - (kind[2] - 1) / 2) * -2 * deep / kind[2] + deep)
    raise KeyError(shape)


def cut_away(p):
    """The edges of a box that are not straight: cut (below), cut_top, cut_back and cut_front."""
    opts, (w, h, d) = p.opts, p.box.size
    if not any(k.startswith('cut') for k in opts):
        return False
    seed = int(p.box.at[0] * 7 + p.box.at[2] * 13 + h * 3) & 255
    slab = min(w, d) <= 2
    along, n = (p.f, d) if (slab and d >= w) or (not slab and p.side) else (p.l, w)
    for name, left, end in (('cut', p.under, 'bottom'), ('cut_top', p.t, 'top')):
        if name in opts:
            if p.face == end and (not slab or end == 'bottom'):
                return True
            if left < edge(opts[name], along, n, seed):
                return True
    for name, left, end in (('cut_back', p.b, 'back'), ('cut_front', p.f, 'front')):
        if name in opts:
            i, n = (p.t, h) if h > w else (p.l, w)
            if left < edge(opts[name], i, n, seed + 1):
                return True
    return False


# =====================================================================================================================
# Materials.

def fur(p, base, rough=1.0, long=2, lift=0.0):
    lump = cloud(p.lx / 3 + 9, p.ly / 4.5, p.lz / 3.5, 1)
    return shade(base, 2.8 + lift + p.light() + (p.grain(long) - 0.5) * 0.9 * rough + (lump - 0.5) * 1.3 * rough)


def skin(p, base, rough=1.0, lift=0.0):
    """Bare hide: soft spots and a few wrinkles."""
    lump = cloud(p.lx / 2.5, p.ly / 2.5 + 7, p.lz / 2.5, 2)
    return shade(base, 2.85 + lift + p.light() + (lump - 0.5) * 1.5 * rough + (dice(p.lx, p.ly, p.lz, 4) - 0.5) * 0.5 * rough)


def hair(p, base, lift=0.0):
    """Long locks: mane and tail."""
    column = p.lz if p.side else p.lx
    lock = dice(column, p.box.at[1], p.face in SIDES, 6)
    return shade(base, 2.7 + lift + p.light() * 0.8 + (lock - 0.5) * 1.8 + (p.grain(3, 8) - 0.5) * 0.7)


def horny(p, base, rings=2, lift=0.0):
    """Horns: rings across and a pale tip up."""
    ring = -0.6 if rings and int(math.floor(p.ly)) % rings == 0 else 0.15
    return shade(base, 2.8 + lift + ring * (p.face not in ('top', 'bottom')) + (0.4 if p.x == 0 else -0.35 if p.x == p.w - 1 else 0) + (dice(p.lx, p.ly, p.lz, 5) - 0.5) * 0.5)


def ivory(p, base=(236, 224, 192), lift=0.0):
    stain = cloud(p.lx, p.ly / 2, p.lz, 11)
    return shade(base, 3 + lift + p.light() * 0.7 + (stain - 0.5) * 1.1)


def hoof(p, base=(66, 56, 54)):
    return shade(base, 2.9 + p.light() + (dice(p.lx, 0, p.lz, 3) - 0.5) * 0.7 + (0.5 if p.t == 0 and p.upright else 0))


def feathers(p, base, tip=None, size=3, lift=0.0):
    """Rows of round feathers, one over the next, with the edge of another colour."""
    a, b = (p.lz if p.side else p.lx), (p.ly if p.upright else p.lz)
    row = math.floor(b / size)
    a = math.floor(a) + (row % 2) * (size // 2 + 1)
    col, i, j = math.floor(a / (size + 1)), a % (size + 1), math.floor(b) % size
    rim = j == size - 1 or (j == size - 2 and i in (0, size) and size > 2)
    level = 2.85 + lift + p.light() * 0.8 + (dice(col, row, p.face in SIDES, 12) - 0.5) * 0.9 + (dice(a, b, 1, 13) - 0.5) * 0.35
    if rim and tip:
        return shade(tip, level)
    return shade(base, level + (-0.75 if rim else 0.3 if j == 0 else 0))


def quills(p, base, tip=None, wide=2, reach=3, lift=0.0):
    """Long feathers side by side, that end in another colour. For slabs whose feathers go down, or back with 'back'."""
    back = p.opts.get('quills') == 'back'
    a, left = (p.ly if p.side else p.lx, p.b) if back else (p.lz if p.side else p.lx, p.under)
    a = math.floor(a)
    stripe = a % (wide + 1)
    level = 2.9 + lift + (dice(a // (wide + 1), 3, 1, 14) - 0.5) * 0.7 + (-0.8 if stripe == wide else 0.35 if stripe == 0 else 0) + (dice(p.lx, p.ly, p.lz, 15) - 0.5) * 0.4
    return shade(tip if tip and left < reach + (dice(a // (wide + 1), 1, 1, 16) > 0.5) else base, level + (p.light() * 0.4 if p.upright else 0))


def scales(p, base, size=2, lift=0.0, dark=0.8):
    a, b = (p.lz if p.side else p.lx), (p.ly if p.upright else p.lz)
    row = math.floor(b / size)
    a = math.floor(a) + (row % 2)
    rim = a % (size + 1) == 0 or math.floor(b) % size == size - 1 and a % 2 == 0
    return shade(base, 2.95 + lift + p.light() + (dice(a // (size + 1), row, p.face in SIDES, 17) - 0.5) * 1.1 - (dark if rim else 0))



# =====================================================================================================================
# Saddles and armour.

LEATHER, IRON, GOLD, WOOD = (122, 74, 42), (158, 162, 172), (222, 168, 66), (128, 88, 52)
# How each race makes its saddles. cloth, second and trim: the colours of the blanket; weave: the drawing that repeats on it
# (o second colour, t trim, x dark); emblem: the one in the middle of its side.
STYLES = {
    'war_horse': dict(cloth=(170, 40, 38), second=(226, 176, 74), trim=(226, 176, 74), leather=(116, 68, 38), metal=IRON,
                      emblem='...o... o.ooo.o ooooooo o.ooo.o ..ooo.. .ooooo.'),
    'stag': dict(cloth=(74, 122, 70), second=(214, 224, 178), trim=(226, 200, 116), leather=(150, 104, 60), metal=(232, 206, 128),
                 emblem='...o... ..ooo.. .ooxoo. .oxxxo. ..oxo.. ...o... ...o...'),
    'spider': dict(cloth=(72, 38, 104), second=(196, 188, 222), trim=(196, 188, 222), leather=(52, 40, 58), metal=(178, 172, 200),
                   emblem='o.....o .o.o.o. ..ooo.. ooooooo ..ooo.. .o.o.o. o.....o'),
    'goat': dict(cloth=(52, 84, 128), second=(226, 214, 186), trim=(200, 138, 62), leather=(112, 66, 38), metal=(206, 146, 72),
                 weave='oo..oo.. .oo..oo. ..oo..oo .oo..oo.'),
    'dire_wolf': dict(cloth=(168, 126, 84), second=(158, 42, 34), trim=(158, 42, 34), leather=(92, 58, 40), metal=(112, 108, 108)),
    'boar': dict(cloth=(156, 128, 62), second=(104, 122, 52), trim=(88, 60, 40), leather=(104, 70, 42), metal=(168, 104, 62)),
    'mammoth': dict(cloth=(44, 98, 126), second=(232, 214, 170), trim=(196, 82, 44), leather=(120, 76, 46), metal=(218, 170, 84),
                    weave='...oo... ..oxxo.. .oxttxo. oxttttxo .oxttxo. ..oxxo.. ...oo... t..tt..t'),
    'goose': dict(cloth=(44, 132, 138), second=(240, 196, 88), trim=(206, 128, 72), leather=(142, 86, 48), metal=(214, 152, 70)),
    'spectral_steed': dict(cloth=(58, 62, 74), second=(122, 170, 152), trim=(118, 112, 104), leather=(62, 52, 50), metal=(108, 116, 112),
                           emblem='.ooooo. ooooooo oxxoxxo oooxooo .ooooo. .oxoxo.'),
    'giant_rat': dict(cloth=(124, 108, 74), second=(94, 116, 62), trim=(150, 124, 78), leather=(92, 66, 48), metal=(134, 108, 72)),
    'crocodile': dict(cloth=(34, 134, 122), second=(232, 176, 70), trim=(196, 62, 44), leather=(126, 88, 48), metal=(228, 178, 72),
                      weave='o.....o.o.o ooo.ooo.ooo ..o.o...o.. t.ttt.ttt.t'),
    'hellbeast': dict(cloth=(92, 20, 24), second=(236, 128, 40), trim=(48, 38, 44), leather=(50, 38, 42), metal=(92, 86, 96),
                      emblem='o.....o oo...oo .ooooo. .oxoxo. .ooooo. ..oxo.. ...o...'),
    'rhino': dict(cloth=(108, 112, 74), second=(176, 142, 90), trim=(82, 62, 46), leather=(98, 74, 52), metal=(128, 128, 126)),
    'runner_bird': dict(cloth=(200, 92, 44), second=(246, 214, 130), trim=(48, 128, 126), leather=(140, 90, 50), metal=(222, 180, 90),
                        weave='o...o... .o.o.o.o ..o...o. t.t.t.t.'),
    'steam_car': dict(cloth=(44, 132, 138), second=(240, 196, 88), trim=(206, 128, 72), leather=(142, 86, 48), metal=(214, 152, 70), emblem='.o.o.o. .ooooo. ooo.ooo .ooooo. .o.o.o.'),
}


def cloth(p, style):
    """The blanket: a trim all round, the weave and the emblem of the race."""
    long_, tall = (p.box.size[2], p.box.size[1]) if p.side else (p.box.size[0], p.box.size[1])
    i, back = (p.f, p.b) if p.side or not p.upright else (p.l, long_ - 1 - p.l)
    level = 2.9 + p.light() * 0.7 + (dice(p.lx, p.ly, p.lz, 31) - 0.5) * 0.7 + (cloud(p.lx / 3, p.ly / 3, p.lz / 3, 32) - 0.5) * 0.9
    level -= 0.25 * ((p.f + p.t + p.l) % 2)
    if p.opts.get('torn') and dice(p.f // 2, p.t // 2, p.l // 2, 33) > 0.82:
        return shade(style['trim'], level - 0.8)
    if p.opts.get('patched'):
        k, i2, j2 = dice(p.f // 5, p.t // 5, p.l // 6, 34), p.f % 5, (p.t if p.upright else p.l) % 5
        base = style['cloth'] if k < 0.45 else style['second'] if k < 0.75 else style['trim']
        return shade(base, level - (0.9 if i2 == 0 or j2 == 0 else 0) + (0.9 if (i2 == 1 or j2 == 1) and (i2 + j2) % 2 else 0))
    if min(i, back) == 0 or p.upright and p.under == 0:
        return shade(style['trim'], level + 0.2)
    if min(i, back) == 1 and p.box.size[2] > 8:
        return shade(style['cloth'], level - 0.8)
    emblem = p.opts.get('emblem') and style.get('emblem')
    if emblem and p.side:
        rows = emblem.split()
        got = p.stamp(emblem, long_ - len(rows[0]) - 2, max(1, (tall - len(rows)) // 2), {'o': 'o', 'x': 'x'})
        if got:
            return shade(style['second'], level + 0.3 if got == 'o' else level - 2)
    weave = style.get('weave')
    if weave and not p.opts.get('plain'):
        rows = weave.split()
        c = rows[(p.t if p.upright else p.l) % len(rows)][i % len(rows[0])]
        base = {'o': style['second'], 't': style['trim'], 'x': mix(style['cloth'], (0, 0, 0), 0.5)}.get(c)
        if base:
            return shade(base, level + 0.1)
    return shade(style['cloth'], level)


def saddle_paint(p, style):
    tag, grit = p.tag, dice(p.lx, p.ly, p.lz, 35) - 0.5
    if tag == 'cloth':
        return cloth(p, style)
    if tag == 'fur':
        return fur(p, style['cloth'], 1.5, 3, 0.1)
    if tag == 'cushion':  # Padded, with a button in each hollow, or the emblem on the back of the seat.
        emblem = p.opts.get('emblem') and p.stamp(style['emblem'], 2, 0 if p.h < 5 else 1, {'o': 1}, 'front')
        i, j = p.l if not p.side else p.f, p.t if p.upright else p.f
        if emblem:
            return shade(style['second'], 3.2 + grit * 0.6)
        if p.face == 'top' and i % 3 == 1 and j % 3 == 1:
            return shade(style['second'], 3)
        hollow = p.face == 'top' and (i % 3 == 1 or j % 3 == 1)
        return shade(style['cloth'], 3 + p.light() * 0.7 + grit * 0.6 - (0.5 if hollow else 0) + (0.5 if p.face == 'top' and i % 3 == 2 and j % 3 == 2 else 0))
    if tag == 'leather':
        seam = p.w > 4 and p.h > 3 and (p.x in (1, p.w - 2) or p.y in (1, p.h - 2)) and 0 < p.x < p.w - 1 and 0 < p.y < p.h - 1
        return shade(style['leather'], 2.9 + p.light() + grit * 0.6 + (0.6 if seam and (p.x + p.y) % 2 else -0.3 if seam else 0))
    if tag == 'strap':
        across = p.f if p.box.size[2] >= p.box.size[1] or not p.side else p.t
        if p.opts.get('studs') and (p.t if p.side else p.l) % 3 == 1:
            return shade(style['metal'], 3.4)
        return shade(style['leather'], 2.5 + p.light() * 0.6 + grit * 0.6 - 0.2 * (across % 2))
    if tag == 'metal':
        return shade(style['metal'], 3 + p.light() + grit * 0.7)
    if tag == 'stirrup':  # A ring of iron, seen from the side.
        if p.side and 0 < p.f < p.w - 1 and 0 < p.t < p.h - 1:
            return None
        return shade(style['metal'], 3 + p.light() + grit * 0.5)
    if tag == 'wood':
        return shade(WOOD, 2.8 + p.light() + (dice(p.lx if not p.side else p.lz, 0, 0, 36) - 0.5) * 1.3 + grit * 0.4)
    if tag == 'rope':
        return shade((194, 160, 104), 2.8 + p.light() * 0.6 + (0.6 if (p.f + p.t + p.l) % 2 else -0.6))
    if tag == 'bone':
        return ivory(p)
    if tag == 'red':
        return shade((186, 48, 40), 2.9 + p.light() + grit)
    if tag == 'second':
        return shade(style['second'], 2.9 + p.light() + grit * 0.7)
    if tag == 'trim':
        return shade(style['trim'], 2.9 + p.light() + grit * 0.7)
    if tag == 'roll':  # A blanket rolled up, tied with two straps.
        if min(p.l, p.box.size[0] - 1 - p.l) == 2:
            return shade(style['leather'], 2.4 + p.light())
        if p.side:
            return shade(style['second'], 2.2 + ((p.f + p.t) % 2) * 1.2)
        return shade(style['second'], 2.8 + p.light() + grit * 0.8)
    if tag == 'glass':
        return shade((126, 206, 214), 3.9 if p.x == 0 and p.y == 0 else 2.8 + grit * 0.4)
    if tag == 'fringe':
        return shade(style['trim'], 2.9 + p.light() + (0.5 if p.t == 0 else -0.4 * ((p.f + p.l) % 2)))
    if tag == 'plume':
        return quills(p, style['trim'], style['second'])
    if tag == 'gem':
        return shade(style['second'], 4 if p.x == 0 and p.y == 0 else 2.8 + grit)
    raise KeyError(tag)


# What is beaten in the middle of the plates that ask for it.
MOTIFS = {
    'war_horse': '...#... ...#... .#####. ...#... ...#... ...#...', 'stag': '...#... ..#.#.. .#.#.#. .#.#.#. ..###.. ...#...',
    'spider': '#..#..# .#.#.#. ..###.. ####### ..###.. .#.#.#. #.....#', 'goat': '..###.. .#...#. .#.#.#. .#.#.#. .##.##. ...#...',
    'dire_wolf': '#.....# #.....# ##...## .#####. ..#.#.. ..#.#..', 'mammoth': '..###.. .#...#. #..#..# #.###.# #..#..# .#...#. ..###..',
    'crocodile': '####### #.....# #.###.# #.#.#.# #.#...# #.#####', 'hellbeast': '#.....# ##...## .#####. .#.#.#. .#####. ..###..',
    'rhino': '...#... ..##... ..###.. .####.. .#####. #######', 'runner_bird': '#..#..# .#.#.#. ..###.. ...#... ...#... ...#...',
    'spectral_steed': '.#####. ####### #..#..# ###.### .#####. .#.#.#.', 'boar': '#.....# #.....# #.###.# .#####. ..#.#.. ..###..',
    'goose': '..#.#.. .#####. ##...## .#.#.#. ##...## .#####. ..#.#..', 'steam_car': '..#.#.. .#####. ##...## .#.#.#. ##...## .#####. ..#.#..', 'giant_rat': '.#...#. ###.### .#####. .#.#.#. ..###.. ...#...',
}


def grey(level):
    """Steel without colour: the game tints it. Light, so that the metals keep their brightness."""
    tones = (58, 112, 164, 208, 244)
    level = max(0, min(4, round(level * 3) / 3))
    low = min(3, int(level))
    c = int(tones[low] + (tones[low + 1] - tones[low]) * (level - low))
    return c, c, c


def armor_paint(p, kind):
    tag, (w, h) = p.tag, (p.w, p.h)
    grit = (dice(p.lx, p.ly, p.lz, 41) - 0.5) * 0.45 + (cloud(p.lx / 3, p.ly / 3, p.lz / 3, 42) - 0.5) * 0.7
    base = 2.75 + p.light() * 0.9 + grit
    low = p.opts.get('cut') and edge(p.opts['cut'], p.f if p.side else p.l, p.box.size[2] if p.side else p.box.size[0], int(p.box.at[0] * 7 + p.box.at[2] * 13 + p.box.size[1] * 3) & 255)
    last = p.upright and p.under == (low or 0)  # The rim follows the cut.
    rim = p.x in (0, w - 1) or p.y == 0 or p.y == h - 1 or last
    if tag == 'plate':
        if min(w, h) < 3:
            return grey(base + (0.5 if p.y == 0 else -0.3 if p.y == h - 1 else 0))
        if rim:
            return grey(3.9 if p.y == 0 or p.x == 0 else 2.0 if last or p.y == h - 1 else 3.0)
        if min(w, h) >= 7:
            motif = p.opts.get('motif') and MOTIFS[kind].split()
            if motif:
                rows, i, j = motif, p.x - (w - len(motif[0])) // 2, p.y - (h - len(motif)) // 2 + 1
                on = lambda i, j: 0 <= j < len(rows) and 0 <= i < len(rows[0]) and rows[j][i] == '#'
                if on(i, j):
                    return grey(4 if not on(i, j - 1) else 3.5)
                if on(i, j - 1) or on(i - 1, j):
                    return grey(base - 1.3)
            if p.x in (1, w - 2) and (p.y - 2) % 4 == 0 and p.under > (low or 0) + 1:
                return grey(4)
            if p.x in (1, w - 2) or p.y == 1:
                return grey(base - 0.8)
        return grey(base)
    if tag == 'lames':  # Bands one over the other.
        along = p.t if p.upright and p.opts.get('along') != 'z' else p.f
        n = p.opts.get('band', 3)
        if last and p.opts.get('cut'):
            return grey(1.8)
        k = along % n
        if k == 1 and n > 2 and (p.f + p.l if p.opts.get('along') != 'z' else p.t + p.l) % 4 == 1:
            return grey(4)
        return grey(base + (0.9 if k == 0 else -1.2 if k == n - 1 else 0))
    if tag == 'spike':
        return grey(3.2 + (0.5 if p.x == 0 else -0.6 if p.x == w - 1 else 0) + grit - (0.8 if p.y == h - 1 else 0))
    if tag == 'mail':
        i, j = (p.f if p.side else p.l) + 0, p.t if p.upright else p.f
        if last:
            return grey(3.4)
        return grey(2.9 + grit if (i + j) % 2 else 1.2 + (0.5 if j % 2 else 0))
    if tag == 'padding':  # Quilted cloth: dark, it takes little of the metal.
        i, j = p.f if p.side else p.l, p.t if p.upright else p.f
        return grey(0.45 if (i + j) % 4 == 0 or (i - j) % 4 == 0 else 1.05 + grit * 0.6 + (0.4 if last else 0))
    if tag == 'strap':
        return grey(0.7 + grit + (1.8 if (p.t + p.l) % 4 == 1 else 0))
    if tag == 'trim':
        return grey(3.7 - 0.9 * ((p.f + p.t + p.l) % 2) + p.light() * 0.4)
    raise KeyError(tag)


def saddle(m, y, z, wide, long_, drop, girth, seat=6, fur_=False, back=0, cloth_opts=None):
    """A saddle on the body: {y} the height of its back (in the space of the body), {z} the middle, {wide} the width of
    the back there, {girth} the (x, y, z, w, h, d) of the strap around the belly. The rider sits on it. {back}: how far the
    blanket goes on behind, where it shows the emblem."""
    half, opts, tag = wide / 2, {'cut': ('fringe', 1), 'emblem': True, **(cloth_opts or {})}, 'fur' if fur_ else 'cloth'
    if fur_:
        opts['cut'] = ('tuft', 3)
    m.part('saddle_blanket', 'body', (0, y, z), (-half - 1, -1, -long_ / 2, wide + 2, 1, long_ + back, tag))
    m.pair('saddle_blanket_%s', 'saddle_blanket', (-half, 0, 0), (-1, 0, -long_ / 2, 1, drop, long_ + back, tag, opts))
    m.part('saddle_girth', 'body', (0, 0, 0), (*girth, 'strap', dict(inflate=0.3)))
    deep = 10 if long_ >= 12 else 8
    m.part('saddle_seat', 'saddle_blanket', (0, -1, 0), (-seat / 2, -2, -deep / 2, seat, 2, deep, 'leather'), (-seat / 2 + 1, -5, -deep / 2 - 1, seat - 2, 4, 2, 'leather'),
           (-1, -6, -deep / 2 - 1.3, 2, 2, 2, 'metal'), (-seat / 2, -5, deep / 2 - 1, seat, 4, 2, 'leather'))
    m.pair('saddle_flap_%s', 'saddle_blanket', (-half - 1, 0, 0), (-1, -1.4, -3, 1, min(drop - 1, 8), 6, 'leather', dict(cut=('round', 2))))
    m.pair('saddle_stirrup_%s', 'saddle_flap_%s', (-1, 2, 0), (-0.6, 0, -0.5, 1, drop - 1, 1, 'strap'), (-1.2, drop - 1.5, -2, 2, 4, 4, 'stirrup'))
    top = y - 3 + m.names['body'].pivot[1]
    m.seat = (24 - top, z)


def bridle(m, head, *hoops, reins=None, parent='head'):
    """Straps around the head ({hoops}: boxes that hug it) and the reins: (part, pivot, length, turn)."""
    m.part('saddle_bridle', parent, (0, 0, 0), *[(*b, 'strap', dict(inflate=0.35)) for b in hoops])
    if head:
        m.pair('saddle_ring_%s', 'saddle_bridle', head, (-1, -1, -1, 1, 2, 2, 'metal'))
    if reins:
        on, pivot, length, turn = reins
        m.pair('saddle_reins_%s', on, pivot, (-0.5, 0, -0.5, 1, 1, length, 'strap'), turn=turn)


# =====================================================================================================================
# The creatures. For each one its shape, and its coat: the colour of a texel in each of the three.

DARK = (30, 24, 28)


def eye(p, x, y, iris, rows='dk* dkk', lid=DARK):
    """An eye on the side of a head: {x} from the front of its box. d is the lid, k the pupil, i the iris."""
    got = p.stamp(rows, x, y, {'d': 'd', 'k': 'k', 'i': 'i', '*': '*'})
    return got and {'d': lid, 'k': (20, 14, 18), 'i': iris, '*': (250, 246, 236)}[got]


def simple(p, horn=(92, 80, 70), hoof_=(66, 56, 54)):
    """What every coat paints the same."""
    if p.tag == 'hoof':
        return hoof(p, hoof_)
    if p.tag == 'horn':
        return horny(p, horn)
    if p.tag in ('tooth', 'tusk'):
        return ivory(p)
    if p.tag == 'claw':
        return shade((70, 60, 58), 3 + p.light() + (0.6 if p.x == 0 else 0))
    return None


# ---- war horse

def war_horse():
    m = Mount('war_horse')
    m.part('body', None, (0, 4, 0), (-6.5, -6, -5, 13, 12, 12, 'hide'), (-7, -6.5, -12, 14, 13, 8, 'hide'), (-5, -4, -14, 10, 10, 2, 'hide'),
           (-7, -7, 6, 14, 12, 9, 'hide'), (-5, -6, 14.5, 10, 9, 2, 'hide'), (-2.5, -7.5, -10, 5, 2, 9, 'hide'))
    m.part('neck', 'body', (0, -2, -9), (-4, -9, -5.5, 8, 12, 11, 'hide'), (-3, -17, -4, 6, 9, 8, 'hide'), turn=(30, 0, 0))
    m.part('mane', 'neck', (0, 0, 0), (-1.5, -10, 5, 3, 11, 3, 'mane', dict(cut_back=('rag', 2))), (-1.5, -19, 3, 3, 10, 3, 'mane', dict(cut_back=('rag', 1))),
           (-4, -18, -1, 1, 14, 6, 'mane', dict(cut=('tuft', 5), cut_front=('rag', 1))), (-5, -10, 0, 1, 11, 7, 'mane', dict(cut=('tuft', 6), cut_front=('rag', 1))))
    m.part('head', 'neck', (0, -15, -1), (-3.5, -5, -6, 7, 9, 8, 'head'), (-2.5, -4, -13, 5, 5, 8, 'muzzle'), (-3, -3.5, -15, 6, 5, 4, 'nose'), turn=(10, 0, 0))
    m.part('jaw', 'head', (0, 2, -4), (-2, -1, -10, 4, 2, 8, 'chin'), (-2.5, -1, -4, 5, 3, 4, 'chin'))
    m.pair('ear_%s', 'head', (-2.2, -4.5, 0.5), (-1, -4, -0.5, 2, 4, 1, 'ear', dict(cut_top=('slant', 1))), turn=(-8, 0, -10))
    m.part('forelock', 'head', (0, -5, -1), (-1.5, -1, -5.6, 3, 5, 6, 'mane', dict(cut=('rag', 3))))
    m.part('tail', 'body', (0, -5, 15.5), (-2, -1, -1, 4, 9, 4, 'mane'), turn=(22, 0, 0))
    m.part('tail_tip', 'tail', (0, 8, 1), (-2.5, -1.5, -2.5, 5, 12, 5, 'mane', dict(cut=('tuft', 5))), turn=(-14, 0, 0))
    m.pair('leg_front_%s', None, (-4, 9, -8), (-2.5, -4, -3.5, 5, 11, 7, 'hide'))
    m.pair('leg_front_%s_low', 'leg_front_%s', (0, 6.5, 0), (-2, -1, -2.5, 4, 6, 5, 'shin'), (-2.5, 6.5, -3.5, 5, 2, 6, 'hoof'), (-3, 2.5, -3, 6, 5, 7, 'feather', dict(cut=('tuft', 2))))
    m.pair('leg_hind_%s', None, (-4, 7, 10), (-3, -5, -4.5, 6, 10, 9, 'hide'), (-2.5, 4, -2, 5, 5, 6, 'hide'))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (0, 8.5, 1), (-2, -1, -2, 4, 6, 5, 'shin'), (-2.5, 6.5, -3, 5, 2, 6, 'hoof'), (-3, 2.5, -2.5, 6, 5, 7, 'feather', dict(cut=('tuft', 2))))
    # Saddle and armour.
    saddle(m, -6.5, -0.5, 13, 12, 10, (-6.5, -6, 0, 13, 12, 2), back=6)
    m.second = (24 - (4 - 7 - 1), 9)
    bridle(m, (-3, -0.5, -10), (-2.5, -4, -11, 5, 6, 1), (-3.5, -5, -3, 7, 9, 1), (-3.5, -4, -6, 7, 1, 7), reins=('neck', (-3.6, -14, -5), 13, (-62, 8, 0)))
    m.part('armor_head', 'head', (0, 0, 0), (-4, -6, -6.6, 8, 3, 7, 'plate'), (-3, -5, -14, 6, 3, 8, 'lames', dict(along='z')), (-3.5, -4.4, -15.6, 7, 3, 2, 'plate'))
    m.pair('armor_cheek_%s', 'armor_head', (-4, 0, 0), (-0.2, -0.5, -5.5, 1, 5, 6, 'plate', dict(cut=('round', 2))))
    m.part('armor_horn', 'armor_head', (0, -6, -5), (-1.5, -1, -1.5, 3, 2, 3, 'trim'), (-1, -4, -1, 2, 4, 2, 'spike'), (-0.5, -8, -0.5, 1, 5, 1, 'spike'), turn=(38, 0, 0))
    m.part('armor_neck', 'neck', (0, 0, 0), (-5.5, -5, -4.5, 11, 5, 12, 'lames'), (-5, -10, -3.5, 10, 5, 11, 'lames'), (-4.5, -15, -2.5, 9, 5, 8, 'lames'))
    m.part('armor_chest', 'body', (0, 0, 0), (-7.5, -3, -15, 15, 11, 3, 'plate', dict(cut=('scallop', 3, 5), motif=True)), (-2, 0, -16, 4, 4, 2, 'trim'))
    m.pair('armor_shoulder_%s', 'armor_chest', (-7, 0, 0), (-1, -5, -12.5, 1, 14, 6, 'plate', dict(cut=('round', 4))))
    m.part('armor_rump', 'body', (0, 0, 0), (-7.5, -8, 6.5, 15, 2, 9, 'lames', dict(along='z')))
    m.pair('armor_flank_%s', 'armor_rump', (-7, 0, 0), (-1, -6.5, 6.2, 1, 13, 10, 'plate', dict(cut=('scallop', 3, 5), motif=True)))
    m.part('armor_back', 'armor_rump', (0, 0, 0), (-6, -6, 15.7, 12, 9, 1, 'lames', dict(cut=('round', 3))))
    m.pair('armor_greave_%s', 'leg_front_%s_low', (0, 0, 0), (-2.5, -2, -3.4, 5, 5, 2, 'plate'))
    return m


def war_horse_coat(p, v):
    body, mane, shin, nose, feather = (((146, 84, 44), (44, 32, 32), (58, 40, 36), (62, 46, 44), (54, 40, 38)), ((62, 56, 66), (38, 34, 44), (56, 50, 58), (70, 58, 62), (226, 220, 212)),
                                       ((172, 172, 178), (222, 220, 216), (112, 112, 124), (96, 90, 96), (230, 226, 218)))[v]
    if p.tag == 'mane':
        return hair(p, mane)
    if p.tag == 'feather':
        return hair(p, feather, 0.2)
    if p.tag == 'hoof':
        return hoof(p, (74, 62, 58) if v != 2 else (110, 98, 88))
    if p.tag == 'ear':
        return shade((176, 122, 106), 2.2) if p.face == 'front' and p.t > 0 else fur(p, body, 0.6)
    if p.tag == 'head':
        got = eye(p, 1, 2, (90, 52, 30), 'dddd dkk* .kkk') or p.stamp('...... ...... ...... ...... ...... ...... .xx... ..xx..', 1, 0, {'x': shade(body, 2)})
        if got:
            return got
    if p.tag in ('nose', 'chin'):
        got = p.stamp('.xx xx.', 0, 1, {'x': shade(nose, 0.6)}) if p.tag == 'nose' else None
        if p.tag == 'nose' and p.face == 'front' and p.t == 1 and p.l in (1, 4):
            return shade(nose, 0.4)
        if v == 1 and p.tag == 'nose' and p.m < 2 and p.face in ('front', 'top'):
            return skin(p, (226, 196, 184))
        return got or skin(p, nose, 0.8, 0.3 if p.tag == 'nose' else 0)
    if v == 1 and p.tag in ('head', 'muzzle') and p.m < 1.2 and p.face in ('front', 'top') and not (p.tag == 'head' and p.face == 'top' and p.f > 4):
        return fur(p, (232, 226, 220), 0.4)
    if p.tag == 'muzzle':
        return fur(p, mix(nose, body, (p.b + 1) / 9), 0.7)
    if p.tag == 'shin':
        return fur(p, shin, 0.7)
    if p.part.startswith('leg'):
        body = mix(body, shin, (p.Y - 11) / 8)
    lift = 0.25 if p.Y < 0 else -0.45 * max(0, (p.Y - 5) / 6)
    if v == 2 and p.tag == 'hide':  # Dapples.
        near, _ = cells(p.X / 3.4, p.Y / 3.4, p.Z / 3.4, 51)
        body = mix((206, 206, 208), (126, 128, 140), (near - 0.32) * 3.2)
    if v == 1:  # The shine of a black coat.
        lift += 0.55 * (cloud(p.X / 4, p.Y / 2.5, p.Z / 6, 52) > 0.6)
    return fur(p, body, 0.75, 2, lift)


# ---- stag

def stag():
    m = Mount('stag')
    m.part('body', None, (0, 3, 0), (-5, -5, -6, 10, 11, 13, 'hide'), (-5.5, -5.5, -12, 11, 13, 8, 'hide'), (-4, -4, -13.5, 8, 9, 2, 'hide'),
           (-5.5, -6, 6, 11, 11, 7, 'hide'), (-4, -5, 12.5, 8, 9, 2, 'hide'))
    m.part('neck', 'body', (0, -1, -9), (-3.5, -7, -4.5, 7, 10, 9, 'hide'), (-2.5, -16, -3, 5, 10, 6, 'hide'),
           (-3, -8, -5.7, 6, 10, 2, 'ruff', dict(cut=('tuft', 4))), (-4, -6, -3.5, 8, 10, 7, 'ruff', dict(cut=('tuft', 4))), turn=(24, 0, 0))
    m.part('head', 'neck', (0, -15, 0), (-3, -5, -5, 6, 6, 7, 'head'), (-2, -3, -11, 4, 4, 7, 'muzzle'), (-1.5, -3.4, -11.6, 3, 2, 2, 'nose'), turn=(-6, 0, 0))
    m.part('jaw', 'head', (0, 1, -3), (-1.5, 0, -7, 3, 1, 7, 'chin'))
    m.pair('ear_%s', 'head', (-2.5, -3.5, 1), (-5, -1.5, -0.5, 5, 3, 1, 'ear', dict(cut=('slant', 1), cut_top=('slant', 1))), turn=(0, 14, 24))
    # The antlers: a beam in three pieces and the tines on it.
    m.pair('antler_%s', 'head', (-1.6, -4.5, -1), (-1, -7, -1, 2, 7, 2, 'antler'), (-1.5, -1, -1.5, 3, 2, 3, 'antler'), turn=(-34, 0, -34))
    m.pair('antler_brow_%s', 'antler_%s', (0, -1.5, -0.5), (-0.5, -6, -0.5, 1, 6, 1, 'tine'), turn=(76, 0, 14))
    m.pair('antler_mid_%s', 'antler_%s', (0, -6.4, 0), (-1, -8, -1, 2, 8, 2, 'antler'), turn=(20, 0, 14))
    m.pair('antler_trez_%s', 'antler_mid_%s', (0, -1.5, -0.5), (-0.5, -6, -0.5, 1, 6, 1, 'tine'), turn=(58, 0, -8))
    m.pair('antler_back_%s', 'antler_mid_%s', (0, -6, 0.5), (-0.5, -5, -0.5, 1, 5, 1, 'tine'), turn=(-46, 0, -24))
    m.pair('antler_top_%s', 'antler_mid_%s', (0, -7.4, 0), (-0.5, -8, -0.5, 1, 8, 1, 'tine'), turn=(24, 0, 24))
    m.pair('antler_fork_%s', 'antler_mid_%s', (0, -7, 0), (-0.5, -7, -0.5, 1, 7, 1, 'tine'), turn=(10, 0, -32))
    m.pair('antler_point_%s', 'antler_top_%s', (0, -4, 0), (-0.5, -4, -0.5, 1, 4, 1, 'tine'), turn=(44, 0, 0))
    m.part('tail', 'body', (0, -4, 14), (-1.5, -1, 0, 3, 6, 2, 'tail', dict(cut=('tuft', 2))), turn=(24, 0, 0))
    m.pair('leg_front_%s', None, (-3, 8.5, -8), (-2, -4, -3, 4, 10, 6, 'hide'), (-1.5, 5, -2, 3, 2, 4, 'hide'))
    m.pair('leg_front_%s_low', 'leg_front_%s', (0, 6.5, 0), (-1.5, -1, -1.5, 3, 8, 3, 'shin'), (-1.5, 6.5, -2.2, 3, 1, 4, 'shin'), (-1.5, 7, -2.5, 3, 2, 4, 'hoof'))
    m.pair('leg_hind_%s', None, (-3.2, 7, 9), (-2.5, -4, -4, 5, 9, 8, 'hide'), (-1.5, 4, -1.5, 3, 5, 5, 'hide'))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (0, 8, 1.5), (-1.5, -1, -1.5, 3, 8, 3, 'shin'), (-1.5, 6.5, -2.2, 3, 1, 4, 'shin'), (-1.5, 7, -2.5, 3, 2, 4, 'hoof'))
    saddle(m, -5.5, -0.5, 10, 13, 8, (-5, -5, 0, 10, 11, 2), back=5, cloth_opts=dict(cut=('point', 3)))
    m.second = (24 - (3 - 6 - 1), 9)
    bridle(m, (-2.2, -0.5, -8), (-2, -3, -8.5, 4, 5, 1), (-3, -5, -4.2, 6, 6, 1), reins=('neck', (-2.8, -13.5, -3), 12, (-66, 10, 0)))
    m.part('saddle_collar', 'neck', (0, 0, 0), (-4.5, -4, -4.6, 9, 2, 9, 'trim'), (-1, -3, -7.6, 2, 3, 1, 'gem'))
    m.part('armor_head', 'head', (0, 0, 0), (-2.5, -6, -5.8, 5, 2, 3, 'plate'), (-1.5, -4, -11, 3, 2, 6, 'lames', dict(along='z', band=2)), (-2.5, -4.6, -6, 5, 3, 2, 'plate'))
    m.pair('armor_cheek_%s', 'armor_head', (-3, 0, 0), (-0.6, -1.5, -5, 1, 3, 6, 'plate', dict(cut_back=('slant', 2))))
    m.part('armor_neck', 'neck', (0, 0, 0), (-4, -9, -2.5, 8, 4, 8, 'lames'), (-3.5, -13, -2, 7, 4, 6, 'lames'))
    m.part('armor_chest', 'body', (0, 0, 0), (-5, -2, -14.5, 10, 11, 2, 'plate', dict(cut=('point', 5), motif=True)))
    m.pair('armor_shoulder_%s', 'armor_chest', (-5.5, 0, 0), (-1, -4, -12.8, 1, 12, 6, 'plate', dict(cut=('slant_back', 6))), (-1.6, -5, -12.5, 2, 4, 5, 'plate', dict(cut_back=('slant', 2))))
    m.part('armor_rump', 'body', (0, 0, 0), (-6, -7, 6.5, 12, 1, 7, 'lames', dict(along='z')))
    m.pair('armor_flank_%s', 'armor_rump', (-5.5, 0, 0), (-1, -6, 6.2, 1, 11, 8, 'plate', dict(cut=('point', 5))), (-1.7, -6, 7.5, 1, 6, 5, 'plate', dict(cut=('point', 3))))
    m.pair('armor_leaf_%s', 'armor_neck', (-4, -8, 1), (-0.5, -7, -1.5, 1, 7, 3, 'spike', dict(cut_top=('point', 2))), turn=(-52, 0, -14))
    return m


def stag_coat(p, v):
    body, pale, ruff, horn = (((158, 92, 50), (222, 196, 154), (126, 74, 44), (196, 168, 124)), ((214, 208, 200), (244, 240, 230), (190, 186, 186), (232, 218, 186)),
                              ((96, 72, 54), (186, 160, 122), (60, 46, 42), (150, 122, 88)))[v]
    if p.tag == 'antler':
        return horny(p, horn, 3)
    if p.tag == 'tine':
        return shade(mix((244, 236, 214), horn, (p.t + 0.5) / 4), 2.9 + (0.4 if p.x == 0 else 0))
    if p.tag == 'hoof':
        return hoof(p, (58, 48, 46))
    if p.tag == 'ruff':
        return hair(p, ruff, 0.3)
    if p.tag == 'tail':
        return hair(p, pale if p.face != 'top' else body, 0.3)
    if p.tag == 'nose':
        return shade((50, 40, 44), 3.8 if p.y == 0 and p.l == 1 else 2.8)
    if p.tag == 'ear':
        return shade((214, 170, 146), 2.6) if p.face == 'front' and 0 < p.l and p.t == 1 else fur(p, body, 0.6)
    if p.tag == 'head':
        got = eye(p, 1, 2, (70, 40, 30), 'dkk* dkkk') or p.stamp('......x xx....x', 0, 4, {'x': shade(pale, 2.7)})
        if got:
            return got
    if p.tag == 'chin' or p.tag == 'muzzle' and p.f < 2 or p.tag == 'muzzle' and p.t == 3:
        return fur(p, pale, 0.5)
    if p.tag == 'muzzle':
        return fur(p, mix(ruff, body, 0.4 if p.face == 'top' else 0.8), 0.5)
    if p.tag == 'shin':
        return fur(p, mix(body, ruff, 0.75) if p.face != 'back' else pale, 0.6)
    if p.tag == 'hide' and (p.Z > 12.6 and abs(p.X) < 4.5 and p.Y < 8 or p.part == 'body' and p.Z > 11.4 and p.Y < 5 and abs(p.X) > 3.4 and p.side):
        return fur(p, (246, 240, 226), 0.5, 2, 0.1)  # The white rump.
    belly = p.part == 'body' and (p.Y > 6.6 + cloud(p.Z / 2, 0, 0, 53) * 2 or p.face == 'bottom')
    if belly:
        return fur(p, pale, 0.6, 2, -0.2)
    if v != 1 and p.part == 'body' and p.Y < 3 and p.Z > -6:  # The spots of a fallow deer.
        near, _ = cells(p.X / 2.6, p.Y / 2.6, p.Z / 2.6, 54)
        if near < (0.24 if v == 0 else 0.34):
            return fur(p, pale, 0.4)
    if p.part.startswith('leg'):
        body = mix(body, mix(body, ruff, 0.75), (p.Y - 10) / 5)
    if p.face == 'top' and p.m < 1.2 and p.part in ('body', 'neck'):
        body = mix(body, ruff, 0.6)
    return fur(p, body, 0.8, 2, 0.1)


# ---- spider

def spider():
    m = Mount('spider')
    m.part('body', None, (0, 12, 0), (-6, -4, -7, 12, 8, 10, 'shell'), (-5, -5, -5, 10, 1, 7, 'shell'), (-4, -3, -9, 8, 6, 2, 'shell'), (-2.5, -2, 2.5, 5, 5, 3, 'joint'))
    m.part('abdomen', 'body', (0, 0, 5), (-6.5, -7, 0.5, 13, 13, 11, 'belly'), (-8, -5, 2, 16, 10, 8, 'belly'), (-6, -6, 11, 12, 11, 3, 'belly'), (-5.5, -8.5, 3, 11, 2, 9, 'belly'),
           (-4, -4, 13.5, 8, 8, 2, 'belly'), (-1.5, 1, 15, 3, 3, 2, 'joint'), turn=(12, 0, 0))
    m.pair('spine_%s', 'abdomen', (-5, -7, 5), (-0.5, -4, -0.5, 1, 4, 1, 'spike'), (-0.5, -4, 3.5, 1, 4, 1, 'spike'), turn=(-24, 0, -24))
    m.part('head', 'body', (0, 0, -8.5), (-4.5, -4, -6, 9, 7, 6, 'head'), (-2.5, -5, -5, 5, 2, 5, 'head'))
    m.pair('eye_%s', 'head', (-1.6, -1.8, -6), (-1, -1, -0.8, 2, 2, 1, 'eye'))
    m.pair('fang_%s', 'head', (-2.2, 2, -4.6), (-1.5, -1, -2.5, 3, 4, 3, 'fang'), turn=(-8, 0, 0))
    m.part('jaw', 'head', (0, 2.5, -4.5))
    m.pair('mandible_%s', 'jaw', (-2.2, 2, -1), (-1, 0, -1.5, 2, 3, 2, 'fang'), (-0.5, 2.5, -1.2, 1, 3, 1, 'tooth'), turn=(-10, 0, -14))
    m.pair('palp_%s', 'head', (-3.6, 1, -5), (-1, -1, -5, 2, 2, 5, 'leg'), turn=(-12, 22, 0))
    m.pair('palp_%s_low', 'palp_%s', (0, 0, -4.6), (-0.5, -0.5, -4, 1, 1, 4, 'leg'), turn=(58, -14, 0))
    for i, (yaw, up, z, long_) in enumerate(((-46, 34, -5.5, 11), (-16, 38, -2.6, 10), (14, 38, 0.2, 10), (44, 34, 2.6, 12))):
        spider_leg(m, i, z, yaw, up, long_)
    saddle(m, -5, -1.2, 11, 9, 5, (-6, -4, -1, 12, 8, 2), cloth_opts=dict(cut=('point', 2)))
    m.second = (24 - 5, 9)
    bridle(m, (-4.6, 1.5, -5), (-4.5, -4, -2.5, 9, 7, 1), reins=('head', (-4.8, 0, -3.5), 9, (6, -8, 0)))
    m.part('armor_head', 'head', (0, 0, 0), (-5, -4.8, -4.4, 10, 3, 5, 'plate'), (-3, -5.8, -5.6, 6, 2, 6, 'lames', dict(along='z')))
    m.part('armor_horn', 'armor_head', (0, -5, -4), (-0.5, -5, -0.5, 1, 5, 1, 'spike'), (-1, -2, -1, 2, 2, 2, 'spike'), turn=(48, 0, 0))
    m.part('armor_chest', 'body', (0, 0, 0), (-6.6, -4.5, -8, 2, 7, 5, 'plate'), (4.6, -4.5, -8, 2, 7, 5, 'plate'))
    m.part('armor_back', 'abdomen', (0, 0, 0), (-7, -9.4, 2, 14, 3, 5, 'plate'), (-7, -9, 7.4, 14, 3, 4, 'plate'), (-6, -8.2, 11.8, 12, 3, 4, 'plate'), (-1.5, -10.2, 3, 3, 2, 10, 'trim'))
    m.pair('armor_flank_%s', 'armor_back', (-8, 0, 0), (-1, -6.4, 2.2, 1, 9, 10, 'plate', dict(cut=('scallop', 3, 5), motif=True)))
    m.pair('armor_spike_%s', 'armor_back', (-4.5, -9, 4.5), (-1, -2, -1, 2, 2, 2, 'spike'), (-0.5, -6, -0.5, 1, 5, 1, 'spike'), (-1, -1.6, 4, 2, 2, 2, 'spike'), (-0.5, -5.6, 4.5, 1, 5, 1, 'spike'), turn=(-12, 0, -26))
    for i in range(4):
        m.part('armor_leg_%d' % i, 'leg_%d' % i, (0, 0, 0), (-9, -2.4, -2, 6, 2, 4, 'plate'))
        m.part('armor_leg_%d' % (i + 4), 'leg_%d' % (i + 4), (0, 0, 0))
        m.names['armor_leg_%d' % (i + 4)].boxes = [b.flipped() for b in m.names['armor_leg_%d' % i].boxes]
    return m


def spider_leg(m, i, z, yaw, up, long_):
    """Three pieces: up to the knee, down, and a foot that is turned until it touches the ground."""
    hip = (-5.5, 12.5, z)
    lean, foot = -78, -14
    for _ in range(40):
        q = [[*row, 0] for row in turned(0, math.radians(yaw), math.radians(up))]
        low = joined([[*r[:3], h] for r, h in zip(q, hip)], [[*r, c] for r, c in zip(turned(0, 0, math.radians(lean)), (-long_, 0, 0))])
        end = joined(low, [[*r, c] for r, c in zip(turned(0, 0, math.radians(foot)), (-9.5, 0, 0))])
        floor = placed(end, (-10, 0, 0))[1]
        lean += (floor + 0.45 - 24) * 1.2
    legs = [('leg_%d', (0, yaw, up), hip, (-long_, -1.5, -1.5, long_, 3, 3, 'leg')),
            ('leg_%d_low', (0, 0, lean), (-long_ + 0.5, 0, 0), (-9.5, -1, -1, 10, 2, 2, 'leg')),
            ('leg_%d_foot', (0, 0, foot), (-9.5, 0, 0), (-10, -0.5, -0.5, 10, 1, 1, 'foot'))]
    for side in (0, 4):
        parent, twins = None, []
        for name, turn, pivot, box in legs:
            name = name % (i + side)
            if side:
                part = m.part(name, parent, (-pivot[0], pivot[1], pivot[2]), turn=(turn[0], -turn[1], -turn[2]))
                part.boxes = [b.flipped() for b in m.names[name.replace(str(i + 4), str(i), 1)].boxes]
            else:
                part = m.part(name, parent, pivot, box, turn=turn)
                if name.endswith(str(i)):
                    part.boxes.append(Box(-long_ - 0.8, -2, -2, 3, 4, 4, 'joint'))
            parent = name


SPIDER_MARK = '''.....oo..... ...oo..oo... ..o......o.. .oo.oooo.oo. ....oooo.... ooo.oooo.ooo ....oooo.... .oo..oo..oo. o....oo....o ....oooo.... ...oo..oo...'''


def spider_coat(p, v):
    shell, mark, joint, eyes = (((58, 48, 72), (166, 88, 226), (92, 62, 124), (206, 120, 255)), ((206, 204, 208), (104, 104, 126), (150, 150, 164), (206, 120, 255)),
                                ((138, 32, 38), (38, 22, 30), (84, 24, 32), (206, 120, 255)))[v]
    if p.tag == 'eye':
        return shade(eyes, 4 if p.x == 0 and p.y == 0 else 3)
    if p.tag == 'tooth':
        return ivory(p, (226, 206, 190)) if p.t < 2 else shade((120, 190, 90), 3)
    if p.tag == 'spike':
        return shade(mark if v else joint, 3.6 - p.t * 0.4)
    if p.tag == 'joint':
        return fur(p, joint, 1.1)
    if p.tag == 'fang':
        return fur(p, mix(shell, joint, 0.6), 1.2)
    if p.tag == 'head':
        if spider_eyes(p):
            return shade(eyes, 3.4)
        return fur(p, shell, 1.0, 2, 0.1)
    if p.tag in ('leg', 'foot'):
        band = math.floor(abs(p.lx) if p.part.startswith('leg') else abs(p.lz)) % 6
        if p.tag == 'foot':
            return shade(mix(shell, (24, 20, 26), 0.35), 3 + (0.5 if p.y == 0 else 0) + (dice(p.lx, 1, 2) - 0.5) * 0.8)
        return fur(p, mark if band == 0 and v != 0 or band == 5 and v == 0 else joint if band == 1 else shell, 1.0, 2, 0.15)
    if p.tag == 'belly':
        if p.face == 'top':  # The mark seems a face with many teeth.
            i, j = int(p.X + 6), int((p.lz - 2) * 1.0)
            rows = SPIDER_MARK.split()
            if 0 <= j < len(rows) and 0 <= i < 12 and rows[j][i] == 'o':
                return shade(mark, 3.2 + (dice(i, j) - 0.5))
        if p.side and p.t in (3, 4) and (p.f // 2) % 3 != 2:
            return shade(mark, 2.9 - 0.8 * (p.t == 4))
        if p.face == 'back' and p.box.size[0] == 8 and p.stamp('x......x .x....x. x.x..x.x .x.xx.x. ..x..x..', 0, 1, {'x': 1}, 'back'):
            return shade(mark, 3)
    near = cloud(p.X / 2.5, p.Y / 2.5, p.Z / 2.5, 55)
    return fur(p, mix(shell, joint, 0.55) if near > 0.62 else shell, 1.1, 2, 0.05)


def spider_eyes(p):
    return p.tag == 'head' and p.box.size[0] == 9 and (p.face == 'front' and ((p.l, p.t) in ((0, 1), (8, 1), (1, 4), (7, 4), (0, 3), (8, 3))) or p.side and (p.f, p.t) in ((1, 1), (2, 3)))


def spider_glow(p):
    if p.tag == 'eye':
        return (238, 190, 255) if p.x == 0 and p.y == 0 else (190, 96, 250)
    return (176, 84, 236) if spider_eyes(p) else None


# ---- goat

def goat():
    m = Mount('goat')
    m.part('body', None, (0, 6, 0), (-5.5, -5, -5, 11, 11, 12, 'hide'), (-6, -5.5, -10, 12, 12, 8, 'hide'), (-4.5, -4, -11.5, 9, 9, 2, 'hide'), (-5.5, -5, 5, 11, 10, 6, 'hide'), (-4, -4, 10.5, 8, 8, 1, 'hide'))
    m.pair('shag_%s', 'body', (-5.5, 2, 0), (-1.1, 0, -9.5, 1, 9, 9, 'shag', dict(cut=('tuft', 5))), (-0.8, 0, -0.5, 1, 8, 11, 'shag', dict(cut=('tuft', 5))))
    m.part('shag_front', 'body', (0, 0, -11.5), (-4, -2, -1, 8, 11, 1, 'shag', dict(cut=('point', 5))))
    m.part('neck', 'body', (0, -2, -8), (-3.5, -8, -4, 7, 11, 8, 'hide'), (-4, -5, -4.8, 8, 8, 7, 'shag', dict(cut=('tuft', 4))), turn=(36, 0, 0))
    m.part('head', 'neck', (0, -7, -1), (-3, -5, -5, 6, 7, 7, 'head'), (-2.5, -3, -10, 5, 5, 6, 'muzzle'), (-1.5, -3.3, -10.5, 3, 2, 1, 'nose'), turn=(-20, 0, 0))
    m.part('jaw', 'head', (0, 2, -3), (-2, 0, -6.5, 4, 1, 7, 'chin'), (-1.5, 1, -6, 3, 7, 3, 'beard', dict(cut=('tuft', 4))))
    m.pair('ear_%s', 'head', (-2.8, -2, 0.5), (-4, -1, -0.5, 4, 2, 1, 'ear'), turn=(0, 16, -18))
    # Great horns that curl back, down and to the front.
    m.pair('horn_%s', 'head', (-1.7, -4, -1.5), (-1.5, -5, -2, 3, 5, 4, 'horn'), turn=(-26, 0, -18))
    m.pair('horn_%s_1', 'horn_%s', (0, -4.4, 0), (-1.5, -6, -2, 3, 6, 4, 'horn', dict(inflate=-0.05)), turn=(-46, 0, -8))
    m.pair('horn_%s_2', 'horn_%s_1', (0, -5.3, 0), (-1.5, -5, -1.5, 3, 5, 3, 'horn'), turn=(-56, 0, -4))
    m.pair('horn_%s_3', 'horn_%s_2', (0, -4.4, 0), (-1, -5, -1.5, 2, 5, 3, 'horn'), turn=(-58, 0, 0))
    m.pair('horn_%s_4', 'horn_%s_3', (0, -4.4, 0), (-1, -4, -1, 2, 4, 2, 'horn', dict(inflate=-0.1)), turn=(-46, 0, 14))
    m.part('tail', 'body', (0, -4, 11), (-1.5, -4, -0.5, 3, 5, 2, 'shag', dict(cut_top=('rag', 2))), turn=(-28, 0, 0))
    m.pair('leg_front_%s', None, (-3.5, 11, -7), (-2.5, -3, -2.5, 5, 8, 5, 'hide'))
    m.pair('leg_front_%s_low', 'leg_front_%s', (0, 5, 0), (-1.5, -1, -1.5, 3, 8, 3, 'shin'), (-2, -0.8, -2, 4, 2, 4, 'shin'), (-2, 6, -2.5, 4, 2, 4, 'hoof'))
    m.pair('leg_hind_%s', None, (-3.4, 10, 7), (-2.5, -4, -3.5, 5, 9, 7, 'hide'))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (0, 5.5, 1), (-1.5, -1.5, -1.5, 3, 9, 3, 'shin'), (-2, -1.2, -2, 4, 2, 4, 'shin'), (-2, 6.5, -2.5, 4, 2, 4, 'hoof'))
    saddle(m, -5, 0, 11, 11, 8, (-5.5, -5, 1, 11, 11, 2), seat=6)
    m.second = (24 - 0, 8)
    bridle(m, (-2.7, 0.5, -7), (-2.5, -3, -8, 5, 5, 1), (-3, -5, -4, 6, 7, 1), reins=('neck', (-3.8, -6, -4), 9, (-60, 6, 0)))
    m.part('saddle_kegs', 'body', (0, 0, 0))
    m.pair('saddle_keg_%s', 'saddle_kegs', (-6, -1, 8.2), (-4, -2, -2, 3, 4, 4, 'wood'), (-4.2, -2.2, -2.2, 1, 4, 4, 'metal', dict(inflate=0.1)), (-2, -2.2, -2.2, 1, 4, 4, 'metal', dict(inflate=0.1)))
    m.part('armor_head', 'head', (0, 0, 0), (-3.5, -3.6, -5.8, 7, 3, 2, 'plate'), (-2, -4.2, -10.8, 4, 2, 6, 'lames', dict(along='z')), (-1.5, -5.2, -6.6, 3, 4, 2, 'trim'))
    m.part('armor_neck', 'neck', (0, 0, 0), (-4.5, -7, 0, 9, 7, 5, 'lames'))
    m.pair('armor_horn_%s', 'horn_%s_1', (0, 0, 0), (-2, -4, -2.5, 4, 2, 5, 'trim'))
    m.part('armor_chest', 'body', (0, 0, 0), (-6.5, -3, -13.2, 13, 9, 2, 'plate', dict(cut=('round', 4), motif=True)), (-7, -5, -11.4, 14, 2, 3, 'trim'))
    m.pair('armor_shoulder_%s', 'armor_chest', (-6, 0, 0), (-2, -4, -10.5, 2, 5, 6, 'plate'), (-1.8, 0, -10, 1, 6, 5, 'mail', dict(cut=('fringe', 1))))
    m.part('armor_rump', 'body', (0, 0, 0), (-6, -6, 6, 12, 1, 6, 'lames', dict(along='z')))
    m.pair('armor_flank_%s', 'armor_rump', (-6, 0, 0), (-1.6, -5, 5.8, 2, 6, 6, 'plate'), (-1.4, 1, 6, 1, 6, 6, 'mail', dict(cut=('fringe', 1))))
    return m


def goat_coat(p, v):
    body, shag, shin, horn = (((206, 194, 172), (232, 224, 206), (120, 100, 84), (122, 98, 72)), ((124, 92, 66), (92, 66, 50), (48, 38, 38), (88, 76, 68)),
                              ((58, 52, 58), (74, 66, 72), (226, 218, 204), (152, 132, 104)))[v]
    if p.tag == 'horn':
        return horny(p, mix(horn, (214, 196, 160), 0.6 if p.part.endswith('_4') else 0), 2)
    if p.tag == 'hoof':
        return hoof(p)
    if v == 2 and p.part in ('body', 'shag_right', 'shag_left') and p.Z > 1 + cloud(0, p.Y / 2, p.X / 3, 56) * 2:
        body = shag = (226, 218, 204)
    if p.tag in ('shag', 'beard'):
        return hair(p, shag, 0.3)
    if p.tag == 'nose':
        return shade((94, 66, 66), 3 if p.l != 1 else 2)
    if p.tag == 'ear':
        return shade((210, 160, 142), 2.6) if p.face == 'front' and p.l < 3 and p.t == 1 else fur(p, body, 0.6)
    if p.tag == 'head':  # Goats have a flat pupil in a yellow eye.
        got = eye(p, 1, 2, (226, 178, 66), 'dddd ikk* dddd', shade(body, 1.2)) or p.stamp('xxxx', 1, 1, {'x': shade(shin if v == 1 else shag, 3.4)})
        if got:
            return got
    if p.tag == 'chin' or p.tag == 'muzzle' and p.f < 2:
        return fur(p, mix(shag, (226, 200, 180), 0.5), 0.5)
    if p.tag == 'muzzle' and v and p.m < 1.6 and p.face in ('top', 'front'):
        return fur(p, (226, 218, 204) if v == 2 else (70, 52, 44), 0.5)
    if p.tag == 'shin':
        return fur(p, shin if p.Y < 20 or v != 1 else (214, 200, 180), 0.6)
    if p.part.startswith('leg'):
        body = mix(body, shin, (p.Y - 12) / 6)
    if v == 1 and p.face == 'top' and p.m < 1.6:
        body = (54, 40, 38)
    return fur(p, body, 1.1, 3, 0.15)


# ---- dire wolf

def dire_wolf():
    m = Mount('dire_wolf')
    m.part('body', None, (0, 8, 0), (-6, -6.5, -9, 12, 13, 10, 'hide'), (-5, -5, 0, 10, 10, 9, 'hide'), (-5.5, -5.5, 7, 11, 11, 7, 'hide'), (-4, -4.5, 13.5, 8, 8, 1, 'hide'))
    m.part('hackles', 'body', (0, -6, -5), (-5, -2, -6, 10, 3, 9, 'ruff', dict(cut_back=('tuft', 3))), *[(x, -4 - (x == -0.5), -6 + x, 1, 3 + (x == -0.5), 12, 'ruff', dict(cut_top=('rag', 2), cut_back=('rag', 2))) for x in (-1.5, -0.5, 0.5)],
           (-0.5, -1, 4, 1, 2, 11, 'ruff', dict(cut_top=('rag', 1))))
    m.part('neck', 'body', (0, -2, -9), (-4, -6, -4, 8, 9, 10, 'hide'), (-6.5, -6.5, -2, 13, 13, 5, 'ruff', dict(cut=('tuft', 5), cut_back=('rag', 2))),
           (-5.5, -5, -4.5, 11, 12, 4, 'ruff', dict(cut=('tuft', 4))), turn=(34, 0, 0))
    m.part('head', 'neck', (0, -4, -4), (-4.5, -5, -6, 9, 8, 7, 'head'), (-2.5, -1.5, -12, 5, 4, 7, 'muzzle'), (-1.5, -2.2, -12.7, 3, 2, 2, 'nose'), (-2, -2.4, -10.5, 4, 1, 5, 'muzzle'),
           (-5.5, -3, -2.5, 11, 8, 3, 'ruff', dict(cut=('tuft', 3))), turn=(-30, 0, 0))
    m.pair('fang_%s', 'head', (-2, 2.2, -11.2), (-0.7, 0, -0.5, 1, 3, 1, 'tooth'), (-0.6, 0, 2, 1, 1, 1, 'tooth'), (-0.6, 0, 4, 1, 1, 1, 'tooth'))
    m.part('jaw', 'head', (0, 2.5, -4.5), (-2, 0, -7, 4, 2, 8, 'chin'), (-1.5, -0.3, -6.6, 3, 1, 6, 'tongue'))
    m.pair('fang_low_%s', 'jaw', (-1.6, 0.4, -6.4), (-0.5, -2, -0.5, 1, 2, 1, 'tooth'))
    m.pair('ear_%s', 'head', (-3, -4.5, -1), (-1.5, -4, -0.5, 3, 4, 1, 'ear', dict(cut_top=('point', 2))), (-1, -2, 0.4, 2, 2, 1, 'ear'), turn=(-14, 14, -16))
    m.part('tail', 'body', (0, -4, 14), (-1.5, -1, -1.5, 3, 5, 3, 'hide'), (-2.5, 3, -2.5, 5, 6, 5, 'ruff'), turn=(42, 0, 0))
    m.part('tail_tip', 'tail', (0, 8.5, 0), (-2, -1, -2, 4, 7, 4, 'ruff', dict(cut=('tuft', 4))), turn=(-20, 0, 0))
    m.pair('leg_front_%s', None, (-4, 11, -5), (-2.5, -4, -3.5, 5, 10, 7, 'hide'), (-2.8, 1, 0, 5, 7, 4, 'ruff', dict(cut=('tuft', 4))))
    m.pair('leg_front_%s_low', 'leg_front_%s', (0, 5.5, 0), (-2, -1, -2, 4, 7, 4, 'shin'), (-2.5, 5.5, -4, 5, 2, 6, 'paw'), (-2, 6.6, -4.8, 4, 1, 1, 'toe'))
    m.pair('leg_hind_%s', None, (-3.8, 10, 9.5), (-2.5, -4, -4, 5, 10, 8, 'hide'))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (0, 5.5, 2), (-1.5, -2, -2, 3, 9, 4, 'shin'), (-2.5, 6.5, -4.5, 5, 2, 6, 'paw'), (-2, 7.6, -5.3, 4, 1, 1, 'toe'))
    saddle(m, -6, 1.6, 11, 11, 8, (-5, -5, 3, 10, 10, 2), seat=6, fur_=True)
    m.second = (24 - 1.5, 10)
    bridle(m, (-2.6, 0.8, -9), (-2.5, -1.5, -9.4, 5, 4, 1), (-4.5, -5, -1.6, 9, 8, 1), reins=('head', (-4.6, 0, -4), 12, (10, -6, 0)))
    m.part('saddle_bones', 'body', (0, 0, 0), (-0.5, -8.6, -4, 1, 1, 1, 'metal'))
    m.pair('saddle_skull_%s', 'saddle_bones', (-7, -1, 8.6), (-1.5, 0, -1.5, 2, 3, 3, 'bone'), (-1.2, 3, -1, 1, 1, 2, 'bone'), (-0.8, -3, -0.5, 1, 3, 1, 'rope'))
    m.part('armor_head', 'head', (0, 0, 0), (-5, -5.6, -6.6, 10, 2, 6, 'plate'), (-2.5, -3.2, -11, 5, 2, 5, 'lames', dict(along='z')), (-1, -6.4, -7, 2, 2, 7, 'trim'))
    m.pair('armor_brow_%s', 'armor_head', (-3.5, -5.6, -5), (-0.5, -4, -0.5, 1, 4, 1, 'spike'), (-1, -1, -1, 2, 2, 2, 'spike'), turn=(-30, 0, -24))
    m.pair('armor_cheek_%s', 'armor_head', (-4.5, 0, 0), (-1.3, -1, -5, 1, 4, 5, 'plate', dict(cut=('slant', 2))))
    m.part('armor_neck', 'neck', (0, 0, 0), (-7.2, -7.4, 0, 14, 8, 2, 'spike'), (-5, -7.8, -4, 10, 2, 7, 'lames', dict(along='z')))
    for i, (x, tilt) in enumerate(((-5, -34), (0, 0), (5, 34))):
        m.part('armor_collar_%d' % i, 'armor_neck', (x, -7.2, 1), (-0.5, -5, -0.5, 1, 5, 1, 'spike'), (-1, -2, -1, 2, 2, 2, 'spike'), turn=(-20, 0, tilt))
    m.part('armor_chest', 'body', (0, 0, 0), (-5, -2, -10.4, 10, 9, 2, 'plate', dict(cut=('point', 4), motif=True)))
    m.pair('armor_shoulder_%s', 'armor_chest', (-6, 0, 0), (-1.6, -5, -8.4, 2, 6, 7, 'plate'), (-1.2, 1, -8, 1, 7, 6, 'lames', dict(cut=('saw', 2, 3))))
    m.pair('armor_shoulder_spike_%s', 'armor_shoulder_%s', (-1.6, -2, -5), (-0.5, -4, -0.5, 1, 4, 1, 'spike'), (-1, -1.4, -1, 2, 2, 2, 'spike'), turn=(0, 0, -66))
    m.part('armor_rump', 'body', (0, 0, 0), (-5, -7.4, 8, 10, 2, 6, 'lames', dict(along='z')))
    m.pair('armor_flank_%s', 'armor_rump', (-5.5, 0, 0), (-1.4, -6, 7.6, 2, 8, 6, 'plate', dict(cut=('saw', 2, 3))))
    m.pair('armor_greave_%s', 'leg_front_%s_low', (0, 0, 0), (-2.5, -1.5, -2.8, 5, 5, 2, 'plate'))
    return m


def dire_wolf_coat(p, v):
    body, dark, pale, iris = (((112, 112, 120), (52, 50, 60), (176, 172, 168), (250, 190, 50)), ((128, 88, 58), (64, 44, 40), (190, 154, 112), (250, 210, 70)),
                              ((226, 224, 222), (160, 164, 178), (246, 244, 238), (110, 196, 240)))[v]
    if p.tag == 'tooth':
        return ivory(p, (244, 236, 212))
    if p.tag == 'tongue':
        return shade((186, 70, 76), 2.8 - (p.m < 0.6) * 0.6)
    if p.tag == 'nose':
        return shade((44, 38, 46), 3.8 if p.y == 0 and p.l == 1 else 2.6)
    if p.tag == 'toe':
        return shade((58, 50, 52), 3.4 if p.l % 3 != 1 else 1)
    if p.tag == 'ear':
        return shade((150, 104, 100), 2.2) if p.face == 'front' and p.t > 1 and p.m < 1 else fur(p, dark, 0.7)
    scar = shade((206, 128, 118), 3)
    if p.tag == 'head':
        got = p.stamp('dddd. .iki. ..dd.', 1, 1, {'d': shade(dark, 0.8), 'i': iris, 'k': (20, 14, 18)})
        if p.face == 'front':
            got = got or p.stamp('dd.....dd idd...ddi kid...dik', 0, 2, {'d': shade(dark, 0.8), 'i': iris, 'k': (20, 14, 18)}, 'front')
            if (p.l, p.t) in ((6, 0), (6, 1), (7, 4), (7, 5)):
                return scar
        if got:
            return got
        if p.face != 'top' and p.t > 4:
            return fur(p, pale, 0.6)
        return fur(p, mix(body, dark, 0.7 if p.face == 'top' or p.t < 2 else 0.2), 0.8)
    if p.tag == 'muzzle':
        if p.side and p.box.size[1] > 1 and (p.f, p.t) in ((3, 0), (4, 1), (4, 2)):
            return scar
        if p.side and p.under == 0:
            return shade((60, 38, 42), 2)  # The lip.
        return fur(p, mix(body, dark, 0.65) if p.t == 0 else pale, 0.7)
    if p.tag == 'chin':
        return shade((96, 44, 50), 2.4) if p.face == 'top' else fur(p, pale, 0.6)
    if p.tag == 'ruff':
        t = 0.75 if p.part == 'hackles' or p.face == 'top' else 0.55 - 0.9 * p.t / p.box.size[1] + 0.5 * dice(p.lx, 0, p.lz, 57)
        if p.part.startswith('leg'):
            t = 0.35 * p.t / 7
        if p.part == 'tail_tip':
            t = p.t / 6
        return hair(p, mix(mix(body, pale, 0.35), dark, t), 0.35)
    if p.tag in ('shin', 'paw'):
        return fur(p, mix(body, pale, 0.5) if p.tag == 'shin' else pale, 0.7, 2, -0.6 if p.tag == 'paw' and p.face == 'front' and p.l in (1, 3) and p.t else 0)
    if p.part == 'body' and p.side and abs(p.Y - 7 - (p.Z - 4) * 0.4) < 0.7 and 3 < p.Z < 9 or p.part == 'body' and p.side and abs(p.Y - 9.6 - (p.Z - 4) * 0.4) < 0.6 and 4 < p.Z < 8:
        return scar
    t = (p.Y - 2) / 11
    return fur(p, mix(dark, body, t * 2.4) if t < 0.42 else mix(body, pale, (t - 0.5) * 2), 1.2, 3, 0.15)


# ---- boar

def boar():
    m = Mount('boar')
    m.part('body', None, (0, 11, 0), (-7, -7, -9, 14, 13, 10, 'hide'), (-6.5, -6, 0, 13, 12, 8, 'hide'), (-6, -5, 7, 12, 11, 6, 'hide'), (-4.5, -4, 12.5, 9, 8, 1, 'hide'), (-4.5, -8, -8, 9, 2, 8, 'hide'))
    m.part('crest', 'body', (0, -7, 0), (-1, -4, -9, 1, 5, 12, 'bristle', dict(cut_top=('rag', 3))), (0, -4, -8.5, 1, 5, 12, 'bristle', dict(cut_top=('rag', 3))), (-2.6, -3.4, -8, 1, 4, 9, 'bristle', dict(cut_top=('rag', 3))),
           (1.6, -3.4, -8, 1, 4, 9, 'bristle', dict(cut_top=('rag', 3))), (-0.5, -1, 3, 1, 4, 9, 'bristle', dict(cut_top=('rag', 2))))
    m.part('neck', 'body', (0, -1, -8), (-6, -5.5, -4, 12, 12, 5, 'hide'), (-0.5, -8, -4, 1, 3, 5, 'bristle', dict(cut_top=('rag', 2))), turn=(6, 0, 0))
    m.part('head', 'neck', (0, 0, -3), (-5, -5, -6, 10, 10, 6, 'head'), (-3.5, -2.5, -11, 7, 7, 6, 'muzzle'), (-3, -2, -13.5, 6, 6, 3, 'muzzle'), (-3.5, -2.5, -14.5, 7, 6, 1, 'nose'),
           (-6, -1, -4, 12, 6, 3, 'jowl', dict(cut=('tuft', 2))), turn=(10, 0, 0))
    m.part('jaw', 'head', (0, 4, -4), (-2.5, 0, -8, 5, 2, 9, 'chin'))
    m.pair('tusk_%s', 'jaw', (-2.8, 1, -5.5), (-2, -1, -1, 3, 2, 2, 'tusk'), turn=(0, -14, 0))
    m.pair('tusk_%s_1', 'tusk_%s', (-1.4, 0, 0), (-1, -5, -1, 2, 5, 2, 'tusk', dict(inflate=-0.1)), turn=(20, 0, -24))
    m.pair('tusk_%s_2', 'tusk_%s_1', (0, -4.6, 0), (-0.5, -4, -0.5, 1, 4, 1, 'tusk'), turn=(-34, 0, 30))
    m.pair('ear_%s', 'head', (-4, -4.5, -1.5), (-3, -4, -0.5, 4, 5, 1, 'ear', dict(cut_top=('slant', 3))), turn=(24, 24, -30))
    m.part('tail', 'body', (0, -3, 13), (-0.5, 0, -0.5, 1, 6, 1, 'hide'), (-1, 5, -1, 2, 3, 2, 'bristle', dict(cut=('rag', 1))), turn=(22, 0, 0))
    m.pair('leg_front_%s', None, (-4.2, 14, -5.5), (-2.5, -3, -3, 5, 8, 6, 'hide'))
    m.pair('leg_front_%s_low', 'leg_front_%s', (0, 4.5, 0), (-2, -1, -2, 4, 5, 4, 'shin'), (-2, 3.5, -2.6, 4, 2, 4, 'hoof'))
    m.pair('leg_hind_%s', None, (-3.8, 13, 8.5), (-2.5, -4, -4, 5, 9, 8, 'hide'))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (0, 4.5, 1), (-2, -1, -2, 4, 6, 4, 'shin'), (-2, 4.5, -2.6, 4, 2, 4, 'hoof'))
    saddle(m, -6, 2.4, 13, 10, 7, (-6.5, -6, 3, 13, 12, 2), cloth_opts=dict(patched=True, cut=('rag', 2)))
    m.second = (24 - 5, 10)
    bridle(m, (-3.6, 1.5, -9), (-3.5, -2.5, -9.6, 7, 7, 1), (-5, -5, -1.4, 10, 10, 1), reins=('head', (-5.6, 0, -4), 12, (14, -4, 0)))
    m.part('saddle_junk', 'body', (0, 0, 0), (-0.5, -5.5, 11, 1, 1, 1, 'rope'))
    m.pair('saddle_pot_%s', 'saddle_junk', (-6.6, -2, 9.4), (-4, 0, -2, 4, 4, 4, 'metal'), (-4.5, -0.6, -2.5, 5, 1, 5, 'metal'), (-2.5, -3.4, -0.5, 1, 3, 1, 'rope'))
    m.part('armor_head', 'head', (0, 0, 0), (-4.5, -6, -7, 9, 3, 6, 'plate'), (-3, -3.6, -12, 6, 2, 6, 'lames', dict(along='z')), (-1, -7, -7.5, 2, 3, 7, 'trim'))
    m.part('armor_horn', 'armor_head', (0, -3, -10), (-1, -2, -1, 2, 2, 2, 'spike'), (-0.5, -6, -0.5, 1, 5, 1, 'spike'), turn=(34, 0, 0))
    m.pair('armor_cheek_%s', 'armor_head', (-6, 0, 0), (-0.8, -0.5, -4.6, 1, 5, 4, 'plate'))
    m.part('armor_chest', 'body', (0, 0, 0), (-7.6, -8.6, -8.4, 4, 3, 8, 'plate'), (3.6, -8.6, -8.4, 4, 3, 8, 'plate'))
    m.pair('armor_shoulder_%s', 'armor_chest', (-7, 0, 0), (-1.4, -6, -8.8, 2, 7, 9, 'plate', dict(motif=True)), (-1, 1, -8.2, 1, 5, 8, 'mail', dict(cut=('rag', 2))))
    m.pair('armor_shoulder_spike_%s', 'armor_shoulder_%s', (-1, -5, -4.5), (-1, -2, -1, 2, 2, 2, 'spike'), (-0.5, -6, -0.5, 1, 5, 1, 'spike'), turn=(0, 0, -44))
    m.part('armor_rump', 'body', (0, 0, 0), (-6.5, -6, 7.6, 13, 2, 6, 'lames', dict(along='z')))
    m.pair('armor_flank_%s', 'armor_rump', (-6, 0, 0), (-1.3, -4.4, 7.4, 1, 9, 6, 'plate', dict(cut=('saw', 2, 3))))
    return m


def boar_coat(p, v):
    body, bristle, pale, snout = (((104, 76, 58), (54, 40, 38), (148, 114, 84), (156, 104, 92)), ((170, 108, 62), (98, 56, 38), (208, 158, 104), (190, 126, 104)),
                                  ((84, 82, 90), (40, 38, 46), (132, 126, 128), (120, 96, 100)))[v]
    if p.tag in ('hoof', 'tusk'):
        return simple(p)
    if p.tag == 'bristle':
        return hair(p, mix(bristle, pale, 0.5) if p.t < 2 and dice(p.lx, p.lz, 2, 58) > 0.55 else bristle, 0.3)
    if p.tag == 'nose':
        if p.face == 'front' and p.t in (2, 3) and p.l in (1, 2, 4, 5):
            return shade(snout, 0.5 if p.l in (1, 5) or p.t == 2 else 1.2)
        return skin(p, snout, 0.6, 0.4)
    if p.tag == 'ear':
        return shade(snout, 2) if p.face == 'front' and p.t > 1 and 0 < p.l < 3 else fur(p, bristle, 0.7, 2, 0.2)
    if p.tag == 'head':
        got = p.stamp('ddd. ikd. .d..', 0, 2, {'d': shade(bristle, 1), 'i': (222, 84, 40), 'k': (24, 14, 18)})
        if p.face == 'front':
            got = got or p.stamp('ddd....ddd .id....di.', 0, 1, {'d': shade(bristle, 1), 'i': (222, 84, 40)}, 'front')
        if got:
            return got
        return fur(p, mix(body, bristle, 0.75 if p.face == 'top' and p.m < 3 else 0.25), 1.1)
    if p.tag == 'muzzle':
        if p.side and p.under == 1 and p.f < 5:
            return shade((60, 38, 40), 2.4)
        wrinkle = -0.9 if p.face == 'top' and p.f % 3 == 1 else 0
        return fur(p, mix(snout, body, 0.55 + 0.1 * p.f), 0.7, 2, wrinkle)
    if p.tag in ('jowl', 'chin'):
        return fur(p, pale, 1, 2, 0.1)
    if p.tag == 'shin':
        return fur(p, mix(body, bristle, 0.75), 0.7)
    if v == 2 and p.part in ('body', 'neck') and cloud(p.X / 4.5, p.Y / 4.5, p.Z / 4.5, 59) > 0.6:  # Blots of pink skin.
        return skin(p, (196, 148, 140), 0.9)
    if p.part == 'body' and v == 1 and p.side and math.floor(p.Y - cloud(p.Z / 3, 1, 1, 60) * 2) in (7, 11) and p.Z > -5:
        return fur(p, pale, 0.8)  # The stripes of a young one.
    t = (p.Y - 5) / 12
    return fur(p, mix(bristle, body, t * 3) if t < 0.33 else mix(body, pale, (t - 0.6) * 1.2), 1.4, 3, 0.15)


# ---- mammoth

def mammoth():
    m = Mount('mammoth')
    m.part('body', None, (0, -6, 0), (-15, -16, -19, 30, 28, 17, 'hide'), (-14, -14, -3, 28, 25, 14, 'hide'), (-14, -15, 10, 28, 26, 12, 'hide'), (-11, -12, 21.5, 22, 20, 2, 'hide'), (-10, -19, -17, 20, 4, 13, 'hide'))
    m.pair('fringe_%s', 'body', (-14.6, 7, 0), (-1, 0, -18, 2, 13, 17, 'shag', dict(cut=('tuft', 6))), (0, 0, -1, 2, 10, 23, 'shag', dict(cut=('tuft', 6))))
    m.part('fringe_front', 'body', (0, 4, -19), (-12, 0, -1, 24, 13, 2, 'shag', dict(cut=('tuft', 6))))
    m.part('neck', 'body', (0, -6, -18), (-10, -10, -5, 20, 20, 8, 'hide'), turn=(8, 0, 0))
    m.part('head', 'neck', (0, -3, -4), (-9, -12, -12, 18, 19, 13, 'head'), (-6.5, -17, -10, 13, 6, 10, 'dome'), (-7, -5, -14, 14, 9, 3, 'brow'), turn=(-4, 0, 0))
    m.part('topknot', 'head', (0, -17, -5), (-5.5, -1.4, -5.6, 11, 6, 9, 'shag', dict(cut=('tuft', 4))), (-3, -3, -4, 6, 2, 6, 'shag'))
    m.pair('sideburn_%s', 'head', (-9, 2, -6), (-0.8, -4, -4, 1, 13, 9, 'shag', dict(cut=('tuft', 6))))
    m.part('trunk', 'head', (0, -1, -12.5), (-4, -3, -4, 8, 12, 7, 'trunk'), turn=(-12, 0, 0))
    m.part('trunk_1', 'trunk', (0, 8.4, 0), (-3.5, 0, -3.5, 7, 9, 6, 'trunk'), turn=(10, 0, 0))
    m.part('trunk_2', 'trunk_1', (0, 8.4, -0.4), (-3, 0, -2.7, 6, 8, 5, 'trunk'), turn=(14, 0, 0))
    m.part('trunk_3', 'trunk_2', (0, 7.5, 0), (-2.5, 0, -2.2, 5, 6, 4, 'trunk'), turn=(-34, 0, 0))
    m.part('trunk_4', 'trunk_3', (0, 5.5, 0), (-2, 0, -1.7, 4, 5, 3, 'trunk'), turn=(-46, 0, 0))
    m.pair('tusk_%s', 'head', (-6, 4, -10.5), (-2.5, -2, -2.5, 5, 5, 5, 'gum'), (-2, 0, -2, 4, 9, 4, 'tusk'), turn=(-34, 0, 20))
    m.pair('tusk_%s_1', 'tusk_%s', (0, 8.4, 0), (-2, 0, -2, 4, 9, 4, 'tusk', dict(inflate=-0.12)), turn=(-34, 0, -4))
    m.pair('tusk_%s_2', 'tusk_%s_1', (0, 8.4, 0), (-1.5, 0, -1.5, 3, 9, 3, 'tusk'), turn=(-34, 0, -13))
    m.pair('tusk_%s_3', 'tusk_%s_2', (0, 8.4, 0), (-1, 0, -1, 2, 8, 2, 'tusk'), turn=(-30, 0, -14))
    m.part('jaw', 'head', (0, 6, -6), (-3.5, -1, -7, 7, 4, 9, 'chin'), (-2.5, 2.5, -6, 5, 6, 4, 'shag', dict(cut=('tuft', 4))))
    m.pair('ear_%s', 'head', (-8.6, -6, -2), (-7, -1, -0.5, 7, 10, 1, 'ear', dict(cut=('round', 4))), turn=(0, 52, 10))
    m.part('tail', 'body', (0, -8, 23), (-1.5, 0, -1.5, 3, 10, 3, 'hide'), turn=(14, 0, 0))
    m.part('tail_tip', 'tail', (0, 9.5, 0), (-2, 0, -2, 4, 8, 4, 'shag', dict(cut=('tuft', 4))), turn=(-8, 0, 0))
    m.pair('leg_front_%s', None, (-9, 4, -11), (-5, -4, -5.5, 10, 13, 11, 'hide'))
    m.pair('leg_front_%s_low', 'leg_front_%s', (0, 8, 0), (-4.5, -1, -5, 9, 11, 10, 'shin'), (-5, 9, -5.5, 10, 3, 11, 'foot'), (-4, 10, -6.1, 8, 2, 1, 'toe'))
    m.pair('leg_hind_%s', None, (-8.4, 4, 14), (-5, -5, -6, 10, 14, 12, 'hide'))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (0, 8, 0), (-4.5, -1, -5, 9, 11, 10, 'shin'), (-5, 9, -5.5, 10, 3, 11, 'foot'), (-4, 10, -6.1, 8, 2, 1, 'toe'))
    # A rug as big as a tent, and a bench with a rail on it.
    m.part('saddle_blanket', 'body', (0, -15, 3), (-15, -1, -7, 30, 1, 18, 'cloth'))
    m.pair('saddle_blanket_%s', 'saddle_blanket', (-15, 0, 0), (-0.9, 0, -7, 1, 15, 18, 'cloth'), (-1.1, 14.5, -7, 1, 3, 18, 'fringe', dict(cut=('fringe', 2))))
    m.part('saddle_girth', 'body', (0, 0, 0), (-14, -14, 0, 28, 25, 3, 'strap', dict(inflate=0.4, studs=True)))
    m.part('saddle_seat', 'saddle_blanket', (0, -1, 0), (-7, -2, -6, 14, 2, 15, 'leather'), (-7, -4, -6.6, 14, 3, 2, 'wood'), (-6, -8, 8, 12, 6, 2, 'wood'), (-6.5, -9, 7.7, 13, 2, 3, 'second'))
    m.pair('saddle_rail_%s', 'saddle_seat', (-7, -2, 0), (-0.6, -4, -5, 1, 1, 14, 'wood'), (-0.6, -3.5, -5, 1, 4, 1, 'wood'), (-0.6, -3.5, 2, 1, 4, 1, 'wood'))
    m.pair('saddle_bag_%s', 'saddle_blanket', (-15.8, 5, 6), (-4, 0, -4, 4, 8, 8, 'leather'), (-4.4, -0.4, -4.5, 5, 3, 9, 'leather'), (-4.9, 2, -1, 1, 2, 2, 'metal'))
    m.pair('saddle_stirrup_%s', 'saddle_blanket', (-16, 1, -3), (-0.6, 0, -1, 1, 12, 2, 'strap'), (-1.6, 11, -2.5, 3, 5, 5, 'stirrup'))
    m.seat, m.second = (24 + 6 + 15 + 3, 1.5), (24 + 6 + 15 + 3, 9)
    m.part('saddle_bridle', 'head', (0, 0, 0), (-9, -12, -7, 18, 19, 2, 'strap', dict(inflate=0.4, studs=True)))
    m.pair('saddle_tassel_%s', 'saddle_bridle', (-9.6, -4, -6), (-1, 0, -1, 2, 7, 2, 'fringe', dict(cut=('rag', 2))), (-1.2, -1.6, -1.2, 2, 2, 2, 'metal'))
    m.part('armor_head', 'head', (0, 0, 0), (-7.5, -17.8, -11, 15, 8, 5, 'plate'), (-7.5, -12.8, -13, 15, 7, 5, 'plate', dict(motif=True)), (-2, -18.6, -11.7, 4, 13, 2, 'trim'))
    m.pair('armor_brow_%s', 'armor_head', (-5, -14, -11), (-1.5, -3, -1.5, 3, 3, 3, 'spike'), (-1, -8, -1, 2, 5, 2, 'spike'), turn=(34, 0, -20))
    m.part('armor_trunk', 'trunk', (0, 0, 0), (-4.5, -2, -4.6, 9, 9, 3, 'lames'))
    m.part('armor_trunk_1', 'trunk_1', (0, 0, 0), (-4, 0.5, -4.1, 8, 7, 3, 'lames'))
    m.pair('armor_tusk_%s', 'tusk_%s_1', (0, 0, 0), (-2.5, 1, -2.5, 5, 3, 5, 'trim'), (-2.5, 6, -2.5, 5, 2, 5, 'trim'))
    m.pair('armor_shoulder_%s', 'body', (-15, 0, 0), (-1.6, -14, -18, 2, 12, 14, 'plate', dict(motif=True)), (-1.2, -2, -17.5, 1, 12, 13, 'lames', dict(band=4, cut=('scallop', 3, 6))))
    m.pair('armor_shoulder_spike_%s', 'armor_shoulder_%s', (-1.5, -11, -11), (-1.5, -3, -1.5, 3, 3, 3, 'spike'), (-1, -8, -1, 2, 5, 2, 'spike'), turn=(0, 0, -52))
    m.part('armor_chest', 'body', (0, 0, 0), (-11, 1, -22.4, 22, 9, 2, 'plate', dict(cut=('scallop', 3, 6))), (-12, -20, -18, 24, 2, 12, 'lames', dict(along='z', band=4)))
    m.part('armor_rump', 'body', (0, 0, 0), (-12, -16.4, 15, 24, 2, 8, 'lames', dict(along='z', band=4)))
    m.pair('armor_flank_%s', 'armor_rump', (-14, 0, 0), (-1.4, -14, 15, 1, 20, 8, 'plate', dict(cut=('scallop', 3, 4))))
    m.pair('armor_greave_%s', 'leg_front_%s_low', (0, 0, 0), (-5, -2, -6, 10, 9, 2, 'plate'))
    return m


def mammoth_coat(p, v):
    body, shag, bare, iris = (((122, 72, 44), (92, 50, 34), (146, 112, 92), (206, 150, 60)), ((74, 58, 54), (50, 38, 38), (112, 98, 96), (206, 150, 60)),
                              ((190, 184, 178), (224, 216, 202), (168, 146, 142), (120, 176, 206)))[v]
    if p.tag == 'tusk':
        t = (int(p.part[-1]) * 9 if p.part[-1].isdigit() else 0) + p.t
        return ivory(p, mix((214, 190, 140), (246, 238, 214), t / 24), 0.1 - 0.5 * (p.ly % 5 < 1))
    if p.tag == 'gum':
        return skin(p, bare, 0.8, -0.4)
    if p.tag in ('trunk', 'chin'):
        ring = -0.8 if p.upright and p.t % 3 == 2 else 0.1
        return skin(p, mix(body, bare, 0.75 if p.face == 'back' else 0.15 + 0.12 * int(p.part[-1]) if p.part[-1].isdigit() else 0.1), 0.8, ring)
    if p.tag == 'toe':
        return shade((214, 200, 172), 3 if p.l % 3 != 2 else 0.8)
    if p.tag == 'shag':
        return hair(p, mix(shag, body, 0.25 * p.t / 6), 0.35)
    if p.tag == 'ear':
        return skin(p, mix(bare, body, 0.3), 1) if p.face == 'front' and p.l < 6 and p.t > 0 else fur(p, body, 1)
    if p.tag == 'head':
        got = p.stamp('ddddd dikk* ddkkd .ddd.', 2, 5, {'d': shade(mix(bare, body, 0.5), 1.4), 'i': iris, 'k': (24, 16, 18), '*': (250, 244, 232)})
        if got:
            return got
    if p.tag == 'dome':
        return fur(p, mix(body, shag, 0.4), 1.4, 3, 0.2)
    if p.tag == 'brow':
        return fur(p, mix(body, bare, 0.2), 1, 3, 0.2)
    if p.tag in ('shin', 'foot'):
        return fur(p, mix(shag, body, 0.5) if p.tag == 'shin' else mix(bare, shag, 0.4), 1.2, 3)
    t = (p.Y + 25) / 34
    return fur(p, mix(mix(body, (230, 190, 130), 0.12), mix(shag, body, 0.35), t * 1.2), 1.5, 4, 0.25)


# ---- goose

def goose():
    m = Mount('goose')
    m.part('body', None, (0, 8, 0), (-6, -6, -7, 12, 11, 14, 'down'), (-5, -5, -9.5, 10, 10, 3, 'down'), (-5, -5.5, 6, 10, 9, 5, 'down'), (-4.5, 4, -5, 9, 2, 11, 'down'))
    m.part('tail', 'body', (0, -4.4, 10), (-4, -1, 0, 8, 2, 5, 'tail', dict(quills='back')), (-5, -1.6, -1, 10, 1, 5, 'tail', dict(quills='back', cut_back=('round', 3))),
           (-2.5, 0.6, 0, 5, 1, 7, 'tail', dict(quills='back', cut_back=('round', 2))), turn=(18, 0, 0))
    m.part('neck', 'body', (0, -2, -7.5), (-3.5, -6, -3, 7, 9, 7, 'neck'), turn=(26, 0, 0))
    m.part('neck_mid', 'neck', (0, -5, 0.5), (-2.5, -7, -2.5, 5, 9, 5, 'neck'), turn=(-34, 0, 0))
    m.part('neck_top', 'neck_mid', (0, -6, 0), (-2, -8, -2, 4, 9, 4, 'neck'), turn=(12, 0, 0))
    # The head hangs from the neck, that moves in one piece; its place is the end of the curve.
    end = joined(joined([[*r, c] for r, c in zip(turned(math.radians(-34), 0, 0), (0, -5, 0.5))], [[*r, c] for r, c in zip(turned(math.radians(12), 0, 0), (0, -6, 0))]), [[1, 0, 0, 0], [0, 1, 0, 0], [0, 0, 1, 0]])
    m.part('head', 'neck', placed(end, (0, -8, 0)), (-3, -4, -4.5, 6, 6, 7, 'head'), (-2.5, -4.6, -3, 5, 1, 5, 'head'), (-2, -1.5, -8, 4, 2, 4, 'beak'), (-1.5, -0.8, -10, 3, 1, 3, 'beak'), (-1.5, -2.8, -6, 3, 2, 3, 'knob'), turn=(-20, 0, 0))
    m.part('jaw', 'head', (0, 0.5, -4), (-1.5, 0, -5, 3, 1, 6, 'bill'))
    # Folded: the hand of the wing lies on the outside and goes up again from the lower edge.
    m.pair('wing_%s', 'body', (-6, -5, -1), (-1, 0, -6, 1, 10, 14, 'wing', dict(cut_back=('rag', 1))), (-1.5, -0.6, -6.5, 2, 4, 12, 'shoulder'))
    m.pair('wing_%s_tip', 'wing_%s', (-1, 10, 0), (-1, -10, -4, 1, 10, 17, 'quill', dict(cut_back=('slant', 5))), (-1.4, -4, -5, 1, 4, 9, 'wing'))
    m.pair('leg_%s', None, (-3, 12.5, 1), (-2, -2, -2.5, 4, 6, 5, 'down'), (-1.5, 3.5, -1.5, 3, 1, 3, 'down'))
    m.pair('leg_%s_low', 'leg_%s', (0, 4, 0), (-1, 0, -1, 2, 7, 2, 'shank'), (-1.5, 6, -1.6, 3, 1, 3, 'shank'), (-2.5, 6.5, -5.5, 5, 1, 5, 'web', dict(cut_front=('saw', 1, 2))), (-0.5, 6.4, 0.5, 1, 1, 2, 'shank'))
    saddle(m, -6, 0.4, 12, 10, 6, (-6, -6, -5, 12, 11, 2), cloth_opts=dict(cut=('scallop', 2, 5)))
    m.second = (24 - 2, 8)
    m.part('saddle_goggles', 'head', (0, 0, 0), (-3, -4, -2.6, 6, 6, 1, 'strap', dict(inflate=0.35)), (-3, -5.4, -4.4, 6, 1, 2, 'leather'))
    m.pair('saddle_lens_%s', 'saddle_goggles', (-1.6, -4.6, -4.6), (-1.5, -1.5, -0.8, 3, 3, 1, 'metal'), (-0.5, -0.5, -1.2, 1, 1, 1, 'glass', dict(inflate=0.3)))
    m.part('saddle_scarf', 'neck_mid', (0, -2, 0), (-3, -1, -3, 6, 2, 6, 'second'), (1, 0, 2.6, 2, 8, 1, 'second', dict(cut=('fringe', 1))))
    m.pair('saddle_reins_%s', 'neck', (-3.7, -5, 1), (-0.5, 0, -0.5, 1, 1, 9, 'strap'), turn=(-52, 0, 0))
    m.part('saddle_boiler', 'body', (0, 0, 0), (-0.5, -6.6, 6.6, 1, 1, 1, 'metal'))
    m.pair('saddle_flask_%s', 'saddle_boiler', (-4.4, -5.8, 7.4), (-1.5, -2, -1, 3, 3, 4, 'metal'), (-1, -1.4, -1.5, 2, 2, 5, 'glass'))
    m.part('armor_head', 'head', (0, 0, 0), (-3.5, -5.2, -4, 7, 3, 7, 'plate'), (-2, -3.6, -6.6, 4, 2, 3, 'plate'), (-0.5, -8, -3, 1, 4, 7, 'trim', dict(cut_top=('rag', 2))))
    m.part('armor_neck', 'neck', (0, 0, 0), (-4, -5, -3.6, 8, 5, 8, 'lames'))
    m.part('armor_neck_mid', 'neck_mid', (0, 0, 0), (-3, -6.6, -3, 6, 4, 6, 'lames'))
    m.part('armor_chest', 'body', (0, 0, 0), (-5.5, -3, -10.4, 11, 9, 2, 'plate', dict(cut=('round', 4), motif=True)))
    m.pair('armor_wing_%s', 'wing_%s_tip', (-1, -10, 0), (-1.3, -1.6, -5.4, 2, 5, 9, 'plate'), (-0.9, 3, -5, 1, 4, 8, 'lames', dict(cut=('scallop', 2, 4))))
    m.part('armor_rump', 'body', (0, 0, 0), (-5.5, -6.2, 9, 11, 3, 3, 'lames', dict(along='z')))
    m.pair('armor_leg_%s', 'leg_%s', (0, 0, 0), (-2.5, -0.5, -3.2, 5, 4, 2, 'plate'))
    return m


def goose_coat(p, v):
    # White; the grey of the wild ones; and with a black neck and a white cheek.
    body, wing, tip, neck, beak, leg = (((238, 236, 228), (228, 226, 222), (150, 152, 166), (242, 240, 232), (240, 142, 42), (236, 128, 40)),
                                        ((162, 146, 128), (124, 108, 98), (62, 54, 58), (142, 122, 104), (242, 146, 70), (240, 150, 96)),
                                        ((178, 156, 128), (112, 88, 70), (44, 38, 42), (44, 42, 50), (60, 56, 62), (74, 68, 70)))[v]
    if p.tag in ('beak', 'bill', 'knob'):
        if p.tag == 'beak' and p.side and p.box.size[2] == 4 and (p.f, p.t) == (2, 0):
            return shade(beak, 0.6)
        if p.tag == 'beak' and p.box.size[2] == 3 and p.f == 0:
            return shade(mix(beak, (240, 226, 200), 0.6), 3)
        return shade(beak, 2.9 + p.light() * 0.8 + (dice(p.lx, p.ly, p.lz, 61) - 0.5) * 0.5 - (0.7 if p.tag == 'knob' and not v else 0))
    if p.tag in ('shank', 'web'):
        return shade(leg, 2.9 + p.light() * 0.6 + (0.5 if p.tag == 'web' and p.l % 2 == 0 else -0.4) + (dice(p.lx, p.ly, p.lz, 62) - 0.5) * 0.5)
    if p.tag == 'head':
        got = eye(p, 1, 1, (60, 90, 150), 'dkk dk*', shade(neck, 1.4) if v else (240, 170, 70))
        if got:
            return got
        if v == 2 and p.t > 2 and (p.side and 2 < p.f or p.face == 'bottom'):
            return fur(p, (240, 236, 226), 0.4)
        return fur(p, neck, 0.6, 2, 0.1)
    if p.tag == 'neck':
        if v == 2 and p.part == 'neck' and p.t > 6:
            neck = body
        furrow = -0.5 if v == 1 and p.upright and (p.f + p.l) % 2 else 0  # The combed neck of a wild goose.
        return fur(p, neck, 0.7, 3, 0.1 + furrow)
    if p.tag == 'tail':
        return quills(p, body if v == 0 else (240, 236, 228) if p.box.at[1] > 0 else wing, None if v == 0 else (226, 218, 204) if v == 1 else tip)
    if p.tag == 'quill':
        near = p.b < 6 or p.under < 3
        return quills(p, mix(wing, tip, 0.25 + 0.6 * near) if v else wing, tip, 3, 4)
    if p.tag in ('wing', 'shoulder'):
        return feathers(p, wing, mix(wing, (250, 244, 232), 0.7) if v else mix(wing, tip, 0.35), 3)
    belly = p.Y > 12 or p.Z > 8 and p.Y > 6
    if v and belly:
        body = (232, 226, 214)
    if v == 1 and p.part == 'body' and not belly:
        return feathers(p, body, mix(body, (248, 238, 220), 0.7), 3)
    return feathers(p, body, mix(body, (120, 116, 130), 0.18), 3, 0.1) if p.part == 'body' else fur(p, body, 0.6)


# ---- spectral steed

def spectral_steed():
    m = Mount('spectral_steed')
    m.part('body', None, (0, 4, 0), (-1.5, -6, -11, 3, 3, 26, 'bone'), (-4.5, -4.5, -10, 9, 9, 15, 'soul'), (-5.5, -6.4, 8.6, 11, 6, 6, 'pelvis'), (-3.5, -1, 10, 7, 5, 4, 'pelvis'), (-1.5, 4.5, -11, 3, 2, 9, 'bone'))
    m.part('spines', 'body', (0, -6, 0), (-0.5, -3, -11, 1, 4, 25, 'bone', dict(cut_top=('saw', 2, 3))))
    m.part('ribs', 'body', (0, 0, 0), *[(-6.5 + abs(i - 1) * 0.4, -5.4, -11 + i * 3.4, 13 - (i > 3) * 2, 12 - max(0, i - 2) * 2, 2, 'rib') for i in range(5)])
    m.names['ribs'].boxes[4].at = (-5.5, -5.4, 2.6)
    m.pair('shoulder_%s', 'body', (-6.4, -5, -9), (-0.8, -1, -2.5, 1, 9, 5, 'plate_bone', dict(cut=('point', 3))), turn=(-14, 0, 0))
    m.part('shroud', 'body', (0, -5.8, 3), (-6, 0, 1.6, 12, 9, 2, 'rag', dict(cut=('rag', 5))))
    m.part('neck', 'body', (0, -3, -10), *[(-2 - (i % 2) * 0.5, -3.4 - i * 2.9, -2.5, 4 + i % 2, 3, 5, 'vertebra') for i in range(6)], (-1, -17, -1.6, 2, 18, 3, 'bone'), turn=(30, 0, 0))
    m.part('mane', 'neck', (0, 0, 0), (-0.5, -20, 2, 1, 21, 7, 'fire', dict(cut_back=('rag', 5))), (-2, -17, 1.6, 1, 16, 5, 'fire', dict(cut_back=('rag', 4))), (1, -17, 1.6, 1, 16, 5, 'fire', dict(cut_back=('rag', 4))))
    m.part('head', 'neck', (0, -16, -1), (-3, -4.6, -5, 6, 7, 7, 'skull'), (-2, -3.4, -12, 4, 4, 8, 'snout'), (-2.5, -2.4, -13.4, 5, 3, 3, 'snout'), (-2, 0.4, -12.6, 4, 1, 6, 'teeth'), turn=(12, 0, 0))
    m.pair('ear_%s', 'head', (-1.8, -4.2, 0.6), (-0.5, -3, -0.5, 1, 3, 1, 'bone'), turn=(-10, 0, -14))
    m.part('jaw', 'head', (0, 1.6, -1), (-2.5, -0.6, -3.4, 5, 4, 4, 'bone', dict(cut=('slant', 2))), (-1.5, 1, -11, 3, 1, 8, 'bone'), (-1.5, 0.2, -11, 3, 1, 5, 'teeth'))
    m.part('tail', 'body', (0, -5, 14.4), (-0.5, 0, -0.5, 1, 7, 1, 'bone'), (-1.5, 2, -1.5, 3, 8, 3, 'fire', dict(cut_top=('rag', 2))), turn=(26, 0, 0))
    m.part('tail_tip', 'tail', (0, 9, 0), (-2, -1, -2, 4, 11, 4, 'fire', dict(cut=('rag', 7))), (-0.5, -3, -4, 1, 12, 8, 'fire', dict(cut=('rag', 7), cut_back=('rag', 2))), turn=(-10, 0, 0))
    for where, z, thigh in (('front', -8, 4), ('hind', 11, 5)):
        m.pair('leg_%s_%%s' % where, None, (-4, 8, z), (-1.5, -4, -thigh / 2 - 0.5, 3, 6, thigh, 'bone'), (-1, 1, -1, 2, 7, 2, 'bone'), (-1.5, 6, -2, 3, 3, 4, 'bone'))
        m.pair('leg_%s_%%s_low' % where, 'leg_%s_%%s' % where, (0, 8, 0), (-1, 0, -1, 2, 7, 2, 'bone'), (-1.5, 4.4, -1.6, 3, 1, 3, 'bone'), (-2, 6, -2.6, 4, 2, 5, 'hoof'),
               (-2.5, 1, -1, 5, 6, 5, 'fire', dict(cut_top=('rag', 4), cut_back=('rag', 1))))
    saddle(m, -8.4, -0.4, 12, 12, 11, (-6, -5, 0, 12, 11, 2), back=5, cloth_opts=dict(cut=('rag', 5), torn=True))
    m.second = (24 - (4 - 9.4), 8)
    bridle(m, (-2.2, -0.5, -9), (-2, -3.4, -9.6, 4, 5, 1), (-3, -4.6, -1.4, 6, 7, 1), reins=('neck', (-2.9, -14, -3), 13, (-62, 8, 0)))
    m.part('armor_head', 'head', (0, 0, 0), (-3.5, -5.6, -5.6, 7, 2, 6, 'plate'), (-2.5, -4.4, -13.8, 5, 2, 9, 'lames', dict(along='z')))
    m.part('armor_crown', 'armor_head', (0, -5, -3), *[(x, -h, -0.5, 1, h, 1, 'spike') for x, h in ((-3.5, 3), (-2, 5), (-0.5, 7), (1, 5), (2.5, 3))], turn=(14, 0, 0))
    m.part('armor_neck', 'neck', (0, 0, 0), (-3.5, -5, -3.4, 7, 4, 6, 'lames', dict(cut=('rag', 1))), (-3.2, -10, -3.2, 6, 4, 6, 'lames', dict(cut=('rag', 1))))
    m.part('armor_chest', 'body', (0, 0, 0), (-7, -4, -13, 14, 11, 2, 'plate', dict(cut=('rag', 3), motif=True)))
    m.pair('armor_shoulder_%s', 'armor_chest', (-7, 0, 0), (-1, -6, -12, 1, 13, 6, 'plate', dict(cut=('rag', 5))), (-1.8, -7, -11.6, 3, 4, 5, 'plate'))
    m.pair('armor_shoulder_spike_%s', 'armor_shoulder_%s', (-1, -7, -9), (-0.5, -5, -0.5, 1, 5, 1, 'spike'), (-1, -1.4, -1, 2, 2, 2, 'spike'), turn=(0, 0, -30))
    m.part('armor_rump', 'body', (0, 0, 0), (-6.5, -9, 9, 13, 2, 6, 'lames', dict(along='z')))
    m.pair('armor_flank_%s', 'armor_rump', (-6.2, 0, 0), (-1.2, -7, 8.8, 1, 13, 6, 'plate', dict(cut=('rag', 5))))
    return m


GHOST = ((20, 74, 74), (46, 152, 138), (110, 226, 196), (214, 255, 236))


def ghost(heat):
    heat = max(0, min(2.99, heat * 3))
    return mix(GHOST[int(heat)], GHOST[int(heat) + 1], round((heat - int(heat)) * 3) / 3)


def spectral_fire(p):
    """How hot the ghost fire is, or None where there is none."""
    if p.tag == 'fire':
        along = p.f / max(1, p.box.size[2] - 1) if p.part == 'mane' else p.t / max(1, p.box.size[1] - 1)
        if p.part.endswith('_low'):
            along = 1 - along
        return 1.05 - 0.75 * along + (cloud(p.lx / 1.5, p.ly / 2.5, p.lz / 1.5, 63) - 0.5) * 0.9
    if p.tag == 'soul':
        return 0.12 + 0.75 * max(0, cloud(p.lx / 3, p.ly / 3, p.lz / 3, 64) - 0.35)
    if p.tag == 'skull' and p.side and p.t in (2, 3) and p.f in (1, 2):
        return 1.0 if (p.f, p.t) == (1, 2) else 0.72
    return None


def spectral_steed_glow(p):
    heat = spectral_fire(p)
    return ghost(heat) if heat is not None and heat > 0.3 else None


def spectral_steed_coat(p, v):
    bone, rag, hoof_ = (((222, 212, 184), (92, 76, 92), (72, 66, 64)), ((92, 84, 86), (120, 44, 42), (44, 40, 44)), ((158, 170, 168), (62, 84, 104), (58, 66, 74)))[v]
    heat = spectral_fire(p)
    if heat is not None:
        return ghost(heat)
    if p.tag == 'hoof':
        return hoof(p, hoof_)
    if p.tag == 'rag':
        return shade(rag, 2.6 + p.light() + (dice(p.lx, p.ly // 2, p.lz, 65) - 0.5) * 1.2)
    if p.tag == 'rib':  # A hoop: open in the middle and at the breastbone.
        if p.face in ('front', 'back') and 0 < p.l < p.w - 1 and 0 < p.t < p.h - 1 or p.face == 'bottom' and p.m < 3 or p.under == 0 and p.m < 3:
            return None
        return ivory(p, bone, -0.2 - (0.5 if p.f else 0))
    if p.tag == 'pelvis' and p.side and p.t in (2, 3) and p.f in (2, 3) and p.box.size[0] == 11:
        return shade(bone, 0.2)
    if p.tag == 'teeth':
        return shade(bone, 3.8 if (p.f if p.side else p.l) % 2 == 0 else 1.2)
    if p.tag == 'skull':
        if p.side and 0 < p.f < 4 and 1 <= p.t <= 4:
            return shade(bone, 0.1)
        if p.side and p.t == 5 and p.f > 2:
            return shade(bone, 1.2)
    if p.tag == 'snout' and (p.side and p.f in (0, 1) and p.t in (0, 1) and p.box.size[0] == 5 or p.face == 'front' and p.l in (1, 3) and p.t == 0):
        return shade(bone, 0.4)
    if p.tag == 'vertebra' and p.upright and p.t == 2:
        return shade(bone, 1.2)
    if p.tag == 'bone' and p.part == 'body' and p.upright and math.floor(p.lz) % 3 == 0:
        return shade(bone, 1.4)
    crack = cells(p.lx / 4, p.ly / 4, p.lz / 4, 66)[1] < 0.05
    return ivory(p, bone, -1.4 if crack else 0)


# ---- giant rat

def giant_rat():
    m = Mount('giant_rat')
    m.part('body', None, (0, 13, 0), (-5.5, -6.5, 0, 11, 12, 9, 'hide'), (-4.5, -5.5, 8.5, 9, 10, 2, 'hide'), (-5, -5.5, -5, 10, 11, 6, 'hide'), (-4.5, -4.5, -9, 9, 9, 5, 'hide'))
    m.part('tufts', 'body', (0, -6, 0), *[(x, -1.4, z, 1, 3, 5, 'hair', dict(cut_top=('rag', 2))) for x, z in ((-3, 1), (0, 3.4), (2, -0.6), (-1, -5))])
    m.part('neck', 'body', (0, -1, -8), (-4, -4, -3, 8, 8, 5, 'hide'), turn=(8, 0, 0))
    m.part('head', 'neck', (0, 0, -2), (-3.5, -4, -6, 7, 8, 6, 'head'), (-2.5, -2, -10, 5, 5, 5, 'muzzle'), (-1.5, -1.5, -12, 3, 3, 3, 'muzzle'), (-1, -2, -12.8, 2, 2, 2, 'nose'), (-1, 1.3, -11.6, 2, 3, 1, 'incisor'), turn=(6, 0, 0))
    m.pair('whisker_%s', 'head', (-2, 0, -10.6), (-6, -2, 0, 6, 4, 0, 'whisker'), turn=(0, 24, 0))
    m.part('jaw', 'head', (0, 3, -5), (-1.5, -0.2, -5.4, 3, 1, 6, 'chin'), (-0.5, -1.4, -5.2, 1, 2, 1, 'incisor'))
    m.pair('ear_%s', 'head', (-3, -3.4, -1.6), (-4, -5, -0.5, 6, 6, 1, 'ear', dict(cut_top=('round', 2), cut=('round', 2))), turn=(-12, 26, -12))
    m.pair('leg_front_%s', None, (-4, 16, -6), (-1.5, -2.5, -2, 3, 6, 4, 'hide'))
    m.pair('leg_front_%s_low', 'leg_front_%s', (0, 3, 0), (-1, -0.6, -1, 2, 5, 2, 'pink'), (-1.5, 4, -3, 3, 1, 4, 'paw'))
    m.pair('leg_hind_%s', None, (-4.6, 14.5, 5), (-2, -4, -4, 4, 9, 8, 'hide'))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (0, 4.5, 1.5), (-1, -1, -1, 2, 5, 3, 'pink'), (-1.5, 4, -6, 3, 1, 8, 'paw'))
    m.part('tail', 'body', (0, 0, 10), (-1.5, -1.5, -0.5, 3, 3, 9, 'scaly'), turn=(-14, 0, 0))
    m.part('tail_tip', 'tail', (0, 0, 8), (-1.5, -1.5, 0, 3, 3, 9, 'scaly', dict(inflate=-0.25)), turn=(-22, 0, 0))
    m.part('tail_tip_1', 'tail_tip', (0, 0, 8.6), (-1, -1, 0, 2, 2, 9, 'scaly'), turn=(24, 0, 0))
    m.part('tail_tip_2', 'tail_tip_1', (0, 0, 8.6), (-0.5, -0.5, 0, 1, 1, 9, 'scaly'), turn=(22, 0, 0))
    saddle(m, -6.5, 0.6, 11, 10, 7, (-5.5, -6.5, 2, 11, 12, 2), cloth_opts=dict(patched=True, cut=('rag', 3)))
    m.second = (24 - 6.5, 8)
    bridle(m, (-2.6, 0.6, -8), (-2.5, -2, -9, 5, 5, 1), (-3.5, -4, -1.4, 7, 8, 1), reins=('head', (-3.8, 0, -4), 9, (14, -4, 0)))
    m.pair('saddle_sack_%s', 'body', (-6, -4, 7), (-3, 0, -2.5, 3, 6, 5, 'trim'), (-2.6, -1, -1.5, 2, 1, 3, 'rope'), (-3.4, 2, -1, 1, 2, 2, 'red'))
    m.part('armor_head', 'head', (0, 0, 0), (-4, -4.6, -6.6, 8, 2, 5, 'plate'), (-2, -2.7, -11, 4, 2, 5, 'lames', dict(along='z', band=2)), (-0.5, -6, -6.4, 1, 3, 5, 'trim'))
    m.pair('armor_cheek_%s', 'armor_head', (-3.5, 0, 0), (-0.9, 0.4, -5.6, 1, 4, 5, 'plate', dict(cut=('slant_back', 2))))
    m.part('armor_neck', 'neck', (0, 0, 0), (-4.5, -4.6, -2.4, 9, 6, 4, 'mail', dict(cut=('fringe', 1))))
    m.pair('armor_shoulder_%s', 'body', (-4.5, 0, 0), (-1.2, -5, -8.6, 2, 6, 5, 'plate', dict(cut=('slant', 2))), (-0.8, 0, -8.4, 1, 6, 5, 'mail', dict(cut=('rag', 2))))
    m.pair('armor_shoulder_spike_%s', 'armor_shoulder_%s', (-0.6, -4.4, -6), (-0.5, -4, -0.5, 1, 4, 1, 'spike'), (-1, -1, -1, 2, 2, 2, 'spike'), turn=(-20, 0, -40))
    m.part('armor_rump', 'body', (0, 0, 0), (-5, -7.6, 6, 10, 2, 4, 'lames', dict(along='z')))
    m.pair('armor_flank_%s', 'leg_hind_%s', (0, 0, 0), (-2.8, -3, -3, 2, 7, 6, 'plate', dict(cut=('round', 2))))
    for name, size, length in (('tail', 4, 3), ('tail_tip', 4, 2)):
        m.part('armor_' + name, name, (0, 0, 0), (-size / 2, -size / 2, 2, size, size, length, 'trim'), (-size / 2, -size / 2, 6, size, size, 1, 'trim'))
    m.part('armor_tail_blade', 'tail_tip_2', (0, 0, 5), (-0.5, -2.5, 0, 1, 5, 5, 'spike', dict(cut_back=('point', 4))), (-1, -1, -1, 2, 2, 3, 'trim'))
    return m


def giant_rat_coat(p, v):
    body, dark, pale, pink, iris = (((116, 98, 82), (66, 54, 50), (164, 146, 122), (206, 142, 132), (30, 20, 24)), ((62, 58, 66), (36, 32, 42), (104, 98, 104), (150, 110, 118), (226, 60, 50)),
                                    ((226, 220, 208), (180, 168, 160), (244, 240, 230), (232, 164, 158), (214, 40, 54)))[v]
    if p.tag == 'incisor':
        return shade((246, 222, 150), 3.6 - 0.2 * p.t if p.l == 0 or p.box.size[0] == 1 else 2.6)
    if p.tag == 'whisker':
        return shade(mix(pale, dark, 0.25), 3) if p.t in (0, 3) else None
    if p.tag == 'nose':
        return shade((206, 118, 122), 3.9 if p.x == 0 and p.y == 0 else 2.8)
    if p.tag in ('pink', 'paw'):
        toe = p.tag == 'paw' and (p.face == 'front' and p.l == 1 or p.face == 'top' and p.f < 2 and p.l == 1)
        return shade((232, 220, 200), 3) if p.tag == 'paw' and p.face == 'front' and not toe else skin(p, pink, 0.8, -1 if toe else 0)
    if p.tag == 'scaly':
        ring = -0.9 if math.floor(p.lz) % 2 else 0.2
        return skin(p, mix(pink, dark, 0.3 if p.face == 'top' else 0.12), 0.7, ring)
    if p.tag == 'ear':
        if p.face == 'front' and 0 < p.l < 5 and 0 < p.t < 5:
            return skin(p, pink, 0.8, -0.3 if 1 < p.l < 4 and p.t > 1 else 0.2)
        return fur(p, dark, 0.6, 2, 0.4)
    if p.tag == 'head':
        got = p.stamp('dkk. dk*. .dd.', 1, 1, {'d': shade(dark, 0.8), 'k': iris, '*': (252, 240, 230)})
        if got:
            return got
    if p.tag == 'chin' or p.tag == 'muzzle' and p.under == 0:
        return fur(p, pale, 0.6)
    if p.tag == 'muzzle':
        return fur(p, mix(body, pale, 0.35), 0.8)
    if p.tag == 'hair':
        return hair(p, dark if dice(p.lx, 1, p.lz, 67) > 0.4 else body, 0.2)
    if p.part in ('body', 'leg_hind_right', 'leg_front_right') and cloud(p.X / 3 + 3, p.Y / 3, p.Z / 3, 68) > 0.7:  # Mange.
        sore = cloud(p.X / 1.3, p.Y / 1.3, p.Z / 1.3, 69) > 0.62
        return skin(p, mix(pink, body, 0.25) if not sore else (166, 78, 74), 1)
    t = (p.Y - 6) / 12
    return fur(p, mix(dark, body, t * 3.4) if t < 0.3 else mix(body, pale, (t - 0.55) * 2), 1.5, 2, 0.15)


# ---- crocodile

def crocodile():
    m = Mount('crocodile')
    m.part('body', None, (0, 15, 0), (-9, -4, -9, 18, 8, 19, 'hide'), (-7, -5, -8.5, 14, 2, 18, 'hide'), (-10, -2.5, -5, 20, 5, 11, 'hide'), (-7.5, 3.4, -8, 15, 1, 17, 'hide'))
    m.part('scutes', 'body', (0, -5, 0), *[(x, -h, -8 + abs(x) * 0.12, 1, 3, 17, 'scute', dict(cut_top=('saw', 2, 3))) for x, h in ((-6, 0.6), (-3.5, 1.4), (-1.2, 1.9), (0.2, 1.9), (2.5, 1.4), (5, 0.6))])
    m.part('neck', 'body', (0, -0.4, -8), (-7, -3.5, -4, 14, 7, 6, 'hide'), (-3, -4.5, -3.4, 2, 2, 4, 'scute'), (1, -4.5, -3.4, 2, 2, 4, 'scute'))
    m.part('head', 'neck', (0, 0, -3), (-6, -3, -7, 12, 5, 8, 'head'), (-4.5, -2, -11, 9, 4, 5, 'snout'), (-4, -1.5, -16, 8, 3, 6, 'snout'), (-2.5, -2.5, -16.2, 5, 2, 3, 'nose'))
    m.pair('brow_%s', 'head', (-3.6, -2.9, -4.4), (-2, -2, -2, 3, 3, 4, 'eye'))
    m.pair('teeth_%s', 'head', (-3.9, 1.4, -16), (-0.4, 0, 0.6, 1, 2, 9, 'teeth'))
    m.part('teeth_front', 'head', (0, 1.4, -15.6), (-3, 0, 0, 6, 2, 1, 'teeth'))
    m.part('jaw', 'head', (0, 2.2, -0.6), (-5, -0.4, -6.4, 10, 2, 7, 'chin'), (-3.5, -0.4, -14.6, 7, 2, 9, 'chin'))
    m.pair('teeth_low_%s', 'jaw', (-3, -0.2, -14.4), (-0.4, -2, 0.2, 1, 2, 8, 'teeth_low'))
    m.part('tail', 'body', (0, -0.4, 9), (-6, -3.5, 0, 12, 7, 7, 'hide'), (-4, -5, 0.4, 1, 3, 7, 'scute', dict(cut_top=('saw', 2, 3))), (3, -5, 0.4, 1, 3, 7, 'scute', dict(cut_top=('saw', 2, 3))))
    m.part('tail_tip', 'tail', (0, 0.4, 6.4), (-4, -3, 0, 8, 6, 7, 'hide'), (-2.5, -5.4, 0, 1, 3, 7, 'scute', dict(cut_top=('saw', 2, 3))), (1.5, -5.4, 0, 1, 3, 7, 'scute', dict(cut_top=('saw', 2, 3))))
    m.part('tail_tip_1', 'tail_tip', (0, 0.6, 6.6), (-2.5, -2.5, 0, 5, 5, 6, 'hide'), (-0.5, -5.4, 0, 1, 4, 6, 'scute', dict(cut_top=('saw', 2, 3))))
    m.part('tail_tip_2', 'tail_tip_1', (0, 0.5, 5.6), (-1.5, -1.5, 0, 3, 3, 6, 'hide'), (-0.5, -4, 0, 1, 3, 7, 'scute', dict(cut_top=('saw', 2, 3), cut_back=('slant', 2))))
    for where, z in (('front', -5), ('hind', 6)):
        m.pair('leg_%s_%%s' % where, None, (-8.4, 16, z), (-3, -2, -3, 5, 6, 6, 'hide'), turn=(0, 0, 30))
        m.pair('leg_%s_%%s_low' % where, 'leg_%s_%%s' % where, (-0.6, 3.4, 0.4), (-2, -1.4, -2, 4, 6, 4, 'hide'), (-3, 4.35, -4, 6, 1, 7, 'foot'), (-2.5, 4.35, -4.8, 5, 1, 1, 'claws'), turn=(0, 0, -30))
    saddle(m, -6.6, 0, 14, 10, 4, (-9, -5, -1, 18, 9, 2), cloth_opts=dict(cut=('fringe', 1)))
    m.pair('saddle_side_%s', 'saddle_blanket', (-8, 4, 0), (-2.4, 0, -5, 3, 1, 10, 'cloth'), (-3.2, 0.6, -5, 1, 5, 10, 'cloth', dict(cut=('fringe', 1), plain=True)))
    m.seat, m.second = (24 - 5.4, 0), (24 - 9, 7.4)
    bridle(m, (-4.6, 0, -9), (-4.5, -2, -9.4, 9, 4, 1), (-6, -3, -1.4, 12, 5, 1), reins=('head', (-5.6, -1, -8), 11, (12, -6, 0)))
    m.part('saddle_plumes', 'saddle_seat', (0, -4.4, 4.6), *[(x, -h, 0, 1, h, 1, 'plume') for x, h in ((-2.5, 5), (-1, 7), (0.4, 7), (1.8, 5))], turn=(-26, 0, 0))
    m.part('armor_head', 'head', (0, 0, 0), (-2, -4, -7.4, 4, 2, 7, 'plate'), (-4, -2.8, -11.4, 8, 2, 4, 'lames', dict(along='z')), (-1, -4.6, -10.6, 2, 3, 3, 'trim'))
    m.part('armor_horn', 'armor_head', (0, -2.6, -12.6), (-1, -2, -1, 2, 2, 2, 'spike'), (-0.5, -5, -0.5, 1, 4, 1, 'spike'), turn=(24, 0, 0))
    m.pair('armor_cheek_%s', 'armor_head', (-6, 0, 0), (-0.8, -1.4, -6, 1, 4, 6, 'plate'))
    m.part('armor_neck', 'neck', (0, 0, 0), (-7.5, -4.6, -4.4, 15, 6, 5, 'lames', dict(along='z')))
    m.pair('armor_shoulder_%s', 'body', (-9, 0, 0), (-1.8, -5.2, -8.6, 6, 2, 3, 'plate'), (-2, -4, -8.8, 1, 7, 4, 'plate', dict(cut=('scallop', 2, 4))))
    m.part('armor_rump', 'body', (0, 0, 0), (-8, -7.6, 5.6, 16, 3, 5, 'lames', dict(along='z', band=4)))
    m.pair('armor_flank_%s', 'armor_rump', (-9, 0, 0), (-1.8, -4.4, 5.2, 1, 7, 5, 'plate', dict(cut=('scallop', 2, 5))), (-1.6, -5.2, 5.4, 3, 2, 5, 'plate'))
    m.part('armor_tail', 'tail', (0, 0, 0), (-6.5, -5.8, 2, 13, 7, 4, 'plate'))
    m.part('armor_tail_tip', 'tail_tip', (0, 0, 0), (-4.5, -6, 2, 9, 7, 3, 'plate'))
    m.pair('armor_tail_spike_%s', 'armor_tail', (-6, -4, 4), (-1, -2, -1, 2, 3, 2, 'spike'), (-0.5, -5, -0.5, 1, 3, 1, 'spike'), turn=(0, 0, -50))
    return m


def crocodile_coat(p, v):
    body, dark, pale, scute = (((98, 118, 62), (50, 66, 44), (206, 196, 138), (70, 84, 48)), ((112, 90, 62), (62, 48, 42), (212, 188, 142), (82, 64, 46)),
                               ((196, 204, 192), (142, 158, 158), (238, 232, 212), (166, 178, 172)))[v]
    if p.tag in ('teeth', 'teeth_low'):
        i = p.f if p.box.size[2] > 1 else p.l
        tip = p.t if p.tag == 'teeth' else p.under
        if i % 2 or tip and dice(i, 1, 1, 70) < 0.3:
            return None
        return ivory(p, (240, 232, 204), 0.3)
    if p.tag == 'claws':
        return shade((58, 48, 44), 3) if p.l % 2 == 0 else None
    if p.tag == 'eye':  # A slit of a pupil under a heavy lid.
        got = p.stamp('dddd dik* dddd', 0, 0, {'d': shade(dark, 2), 'i': (238, 196, 60) if v != 2 else (110, 180, 226), 'k': (18, 18, 16), '*': shade(dark, 1)})
        if p.face == 'front' and p.t == 1 and p.l == 1:
            return (238, 196, 60) if v != 2 else (110, 180, 226)
        return got or scales(p, dark, 2, 0.4)
    if p.tag == 'nose':
        return shade(dark, 0.4) if p.face in ('front', 'top') and p.l in (1, 3) and (p.t == 0 and p.f == 0) else scales(p, dark, 2, 0.5)
    if p.tag == 'scute':
        return shade(scute, 3.2 - 0.5 * p.t + (0.5 if p.f % 3 == 1 else -0.4) + (dice(p.lx, p.ly, p.lz, 71) - 0.5) * 0.6)
    if p.tag == 'chin':
        if p.face == 'top':
            return shade((206, 116, 104), 2.8 + (dice(p.lx, 0, p.lz, 72) - 0.5) * 0.7 + (0.5 if p.m < 1.4 else -0.2))
        return scales(p, body, 2, 0) if p.t == 0 and p.upright else scales(p, pale, 2, 0, 0.5)
    if p.tag in ('snout', 'head') and p.face == 'bottom':
        return shade((186, 98, 92), 2.6)
    if p.face == 'bottom':
        return scales(p, pale, 3, 0.3, 0.6)
    if p.upright and p.part in ('head',) and p.under == 0:
        return scales(p, pale, 2, 0.1, 0.4)
    band = p.part in ('body', 'tail', 'tail_tip', 'tail_tip_1', 'tail_tip_2') and math.sin(p.Z * 0.95 + cloud(p.X / 3, p.Y / 3, p.Z / 3, 73) * 3.4) > 0.55
    low = p.Y > 16.4 + cloud(p.Z / 2, 2, 2, 74) * 2 and p.part in ('body', 'tail', 'neck', 'tail_tip')
    return scales(p, pale if low else dark if band else body, 2, 0.1, 0.5 if low else 0.8)


# ---- hellbeast

def hellbeast():
    m = Mount('hellbeast')
    m.part('body', None, (0, 4, 0), (-8, -7, -11, 16, 15, 11, 'hide'), (-6, -5.5, -1, 12, 11, 9, 'hide'), (-7, -6, 7, 14, 12, 7, 'hide'), (-5, -4.5, 13.5, 10, 9, 1, 'hide'), (-6, -8, -10, 12, 2, 8, 'hide'), (-5.5, 0, -13, 11, 8, 3, 'hide'))
    for i, (z, size) in enumerate(((-7, 6), (-2, 5), (3, 4), (8, 4))):
        m.part('spike_%d' % i, 'body', (0, -6 if i else -8, z), (-1, -2, -1.5, 2, 3, 3, 'spine'), (-0.5, -size, -0.6, 1, size - 1, 2, 'spine'), turn=(-30, 0, 0))
    m.part('neck', 'body', (0, -2, -10), (-5.5, -7, -5, 11, 11, 9, 'hide'), turn=(44, 0, 0))
    m.part('embers', 'neck', (0, 0, 0), *[(x, -9 - (x == 0), 1.6, 1, 11, 6, 'fire', dict(cut_back=('rag', 4), cut_top=('rag', 2))) for x in (-3.5, -0.5, 2.5)])
    m.part('head', 'neck', (0, -5, -1), (-5, -5, -7, 10, 9, 8, 'head'), (-3.5, -1.5, -12, 7, 5, 6, 'muzzle'), (-3, -2.2, -12.8, 6, 3, 3, 'nose'), (-5.5, -4.2, -7.6, 11, 2, 3, 'brow'), turn=(-34, 0, 0))
    m.part('jaw', 'head', (0, 3.4, -4), (-3, 0, -7.6, 6, 2, 8, 'chin'), (-2.5, -0.4, -7.2, 5, 1, 7, 'throat'), (-4, -1.6, -2, 8, 4, 4, 'hide'))
    m.pair('fang_%s', 'head', (-2.8, 3, -11.4), (-0.5, 0, -0.5, 1, 3, 1, 'tooth'), (-0.4, 0, 1.6, 1, 2, 1, 'tooth'), (-0.4, 0, 3.6, 1, 1, 1, 'tooth'))
    m.pair('fang_low_%s', 'jaw', (-2.4, 0.4, -7), (-0.5, -3, -0.5, 1, 3, 1, 'tooth'))
    m.pair('horn_%s', 'head', (-4, -3.6, -2.6), (-5, -2, -2, 6, 4, 4, 'horn'), turn=(0, -10, 14))
    m.pair('horn_%s_1', 'horn_%s', (-4.4, 0, 0), (-5, -1.5, -1.5, 6, 3, 3, 'horn'), turn=(0, -40, 34))
    m.pair('horn_%s_2', 'horn_%s_1', (-4.4, 0, 0), (-5, -1, -1, 5, 2, 2, 'horn_tip'), turn=(0, -24, 34))
    m.pair('ear_%s', 'head', (-4.6, -1.6, -0.6), (-4, -1, -0.5, 4, 2, 1, 'ear', dict(cut=('slant', 1))), turn=(0, 30, -14))
    m.part('tail', 'body', (0, -4, 13.6), (-1.5, -1.5, -0.5, 3, 3, 7, 'hide'), turn=(-34, 0, 0))
    m.part('tail_tip', 'tail', (0, 0, 6), (-1, -1, 0, 2, 2, 9, 'hide'), turn=(-30, 0, 0))
    m.part('tail_tip_1', 'tail_tip', (0, 0, 8.6), (-2, -2, -1, 4, 4, 4, 'spine'), (-0.5, -4, -1, 1, 8, 8, 'fire', dict(cut_back=('rag', 4), cut_top=('rag', 2), cut=('rag', 2))), (-4, -0.5, -1, 8, 1, 8, 'fire', dict(cut_back=('rag', 4))), turn=(40, 0, 0))
    m.pair('leg_front_%s', None, (-5, 9, -7), (-3.5, -5, -4, 7, 12, 8, 'hide'))
    m.pair('leg_front_%s_low', 'leg_front_%s', (0, 6, 0), (-2.5, -1, -2.5, 5, 8, 5, 'shin'), (-3, 6, -4.5, 6, 3, 7, 'paw'), (-3, 7, -6, 1, 2, 2, 'claw'), (-0.5, 7, -6, 1, 2, 2, 'claw'), (2, 7, -6, 1, 2, 2, 'claw'))
    m.pair('leg_hind_%s', None, (-4.4, 8, 10), (-3, -5, -4.5, 6, 12, 9, 'hide'))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (0, 6.5, 1.6), (-2, -1, -2, 4, 8, 4, 'shin'), (-2.5, 6.5, -4.6, 5, 3, 7, 'paw'), (-2.5, 7.5, -6, 1, 2, 2, 'claw'), (-0.5, 7.5, -6, 1, 2, 2, 'claw'), (1.5, 7.5, -6, 1, 2, 2, 'claw'))
    saddle(m, -6, 0.6, 12, 11, 10, (-6, -5.5, 1, 12, 11, 2), back=5, cloth_opts=dict(cut=('point', 4)))
    m.second = (24 - (4 - 7), 9)
    bridle(m, (-3.6, 1, -9), (-3.5, -1.5, -9.6, 7, 5, 1), (-5, -5, -0.6, 10, 9, 1), reins=('head', (-5.4, 0, -4), 13, (24, -6, 0)))
    m.pair('saddle_chain_%s', 'saddle_ring_%s', (-0.6, 0.6, 0), *[(-0.5, i * 1.6, -0.5 - (i % 2) * 0.5, 1, 1, 1 + i % 2, 'metal') for i in range(4)], turn=(30, 0, 0))
    m.part('armor_head', 'head', (0, 0, 0), (-3, -6.2, -7.8, 6, 3, 8, 'plate', dict(motif=False)), (-2.5, -3, -12.4, 5, 2, 5, 'lames', dict(along='z')))
    m.part('armor_horn', 'armor_head', (0, -5, -6), (-1.5, -2, -1.5, 3, 3, 3, 'trim'), (-1, -5, -1, 2, 3, 2, 'spike'), (-0.5, -9, -0.5, 1, 4, 1, 'spike'), turn=(44, 0, 0))
    m.pair('armor_cheek_%s', 'armor_head', (-5, 0, 0), (-0.8, -0.4, -6, 1, 5, 6, 'plate', dict(cut=('saw', 2, 3))))
    m.pair('armor_horn_%s', 'horn_%s', (0, 0, 0), (-4, -2.5, -2.5, 2, 5, 5, 'trim'))
    m.part('armor_chest', 'body', (0, 0, 0), (-6.5, -1, -14.4, 13, 10, 2, 'plate', dict(cut=('point', 4), motif=True)))
    m.pair('armor_shoulder_%s', 'armor_chest', (-8, 0, 0), (-1.6, -8.4, -11.6, 4, 8, 8, 'plate'), (-1.2, -1, -11.2, 1, 9, 7, 'lames', dict(cut=('saw', 3, 4))))
    for i, z in enumerate((-10, -6)):
        m.pair('armor_shoulder_spike_%s_' + str(i), 'armor_shoulder_%s', (0, -8, z + 0.5), (-1, -2, -1, 2, 2, 2, 'spike'), (-0.5, -6 + i, -0.5, 1, 5 - i, 1, 'spike'), turn=(-8, 0, -34))
    m.part('armor_rump', 'body', (0, 0, 0), (-7.5, -8.2, 8, 15, 2, 6, 'lames', dict(along='z')))
    m.pair('armor_flank_%s', 'armor_rump', (-7, 0, 0), (-1.4, -6.6, 7.8, 1, 13, 7, 'plate', dict(cut=('point', 5))))
    m.pair('armor_greave_%s', 'leg_front_%s_low', (0, 0, 0), (-3, -2, -3.6, 6, 7, 2, 'plate'), (-0.5, -3, -4.6, 1, 4, 2, 'spike'))
    return m


LAVA = ((86, 18, 20), (196, 46, 22), (250, 134, 32), (255, 232, 130))


def lava(heat):
    heat = max(0, min(2.99, heat * 3))
    return mix(LAVA[int(heat)], LAVA[int(heat) + 1], round((heat - int(heat)) * 3) / 3)


def hell_heat(p):
    """How much each texel burns: the flames, the eyes and the cracks of the skin. None where it is cold."""
    if p.tag == 'fire':
        along = p.f / max(1, p.box.size[2] - 1)
        return 1.0 - 0.75 * along + (cloud(p.lx / 1.5, p.ly / 2.5, p.lz / 2, 75) - 0.5) * 0.9
    if p.tag == 'throat':
        return 0.55 + 0.4 * dice(p.lx, p.ly, p.lz, 76)
    if p.tag == 'head' and p.side and p.t in (3, 4) and p.f in (1, 2) or p.tag == 'head' and p.face == 'front' and p.t in (3, 4) and p.l in (1, 2, 7, 8):
        return 1 if p.t == 3 else 0.7
    if p.tag == 'nose' and p.face == 'front' and p.t == 1 and p.l in (1, 4):
        return 0.6
    if p.tag in ('hide', 'shin') and p.part not in ('jaw', 'ear_right'):
        _, gap = cells(p.X / 4.6, p.Y / 4.6, p.Z / 4.6, 77)
        much = cloud(p.X / 5, p.Y / 5, p.Z / 5, 78) + (0.06 if p.Y > 8 else 0)
        if gap < 0.075 and much > 0.52:  # Hot in the middle of a crack, a dull red at its ends.
            return 0.22 + (much - 0.52) * 1.9 + (0.03 if gap < 0.04 else 0)
    return None


def hellbeast_glow(p):
    heat = hell_heat(p)
    return lava(heat) if heat is not None and heat > 0.3 else None


def hellbeast_coat(p, v):
    body, dark, horn, spine = (((74, 64, 68), (42, 34, 42), (92, 78, 72), (60, 50, 54)), ((142, 40, 34), (76, 22, 28), (62, 48, 48), (58, 34, 36)), ((158, 146, 138), (104, 92, 92), (58, 48, 52), (92, 78, 76)))[v]
    heat = hell_heat(p)
    if heat is not None:
        return lava(heat)
    if p.tag == 'horn':
        return shade(horn, 2.8 + (-0.6 if p.l % 2 else 0.2) + p.light() * 0.8)
    if p.tag == 'horn_tip':
        return shade(mix((226, 210, 180), horn, p.l / 5), 3 + p.light() * 0.6)
    if p.tag in ('tooth', 'claw'):
        return ivory(p) if p.tag == 'tooth' else shade((40, 32, 38), 3.4 - 0.4 * p.f)
    if p.tag == 'spine':
        return shade(spine, 3 + p.light() + (0.5 if p.t == 0 else 0))
    if p.tag == 'brow':
        return skin(p, dark, 0.9, 0.3)
    if p.tag == 'chin':
        return skin(p, dark, 0.8)
    if p.tag == 'nose':
        return skin(p, dark, 0.6, 0.2)
    if p.tag == 'head' and p.side and p.t in (2, 5) and p.f < 4:
        return shade(dark, 0.8)
    if p.tag == 'muzzle' and p.side and p.f % 2 == 1 and p.t < 2:
        return skin(p, dark, 0.8)  # Wrinkles of a growl.
    if p.tag in ('shin', 'paw'):
        body = mix(body, dark, 0.7)
    # Muscles: plates of skin, lighter in the middle, between the cracks.
    near, gap = cells(p.X / 4.6, p.Y / 4.6, p.Z / 4.6, 77)
    return skin(p, mix(body, dark, 0.8 if gap < 0.1 else max(0, near - 0.45)), 1.0, 0.45 - near * 0.7)


# ---- rhino

def rhino():
    m = Mount('rhino')
    m.part('body', None, (0, 3, 0), (-11, -11, -14, 22, 21, 11, 'hide'), (-10.5, -9.5, -4, 21, 21, 13, 'hide'), (-11, -10.5, 8, 22, 20, 9, 'hide'), (-9, -9, 16.5, 18, 16, 1, 'hide'), (-7, -12.4, -13, 14, 2, 9, 'hide'),
           (-11.6, -11.4, -4.6, 23, 20, 2, 'fold'), (-11.6, -11, 7.2, 23, 20, 2, 'fold'))
    m.part('neck', 'body', (0, -1, -13), (-8.5, -8, -5, 17, 16, 7, 'hide'), (-9, -8.6, -2, 18, 17, 2, 'fold'), turn=(6, 0, 0))
    m.part('head', 'neck', (0, 1, -4), (-6, -6, -9, 12, 12, 10, 'head'), (-5, -3.5, -16, 10, 9, 8, 'snout'), (-4, -4.6, -15.6, 8, 2, 6, 'snout'), turn=(16, 0, 0))
    m.part('jaw', 'head', (0, 5, -6), (-4, 0, -9, 8, 3, 10, 'chin'))
    m.part('horn', 'head', (0, -4, -13), (-2.5, -3, -2.5, 5, 4, 5, 'horn'), (-2, -7, -2, 4, 5, 4, 'horn'), turn=(26, 0, 0))
    m.part('horn_tip', 'horn', (0, -6.6, 0), (-1.5, -5, -1.4, 3, 5, 3, 'horn'), turn=(-14, 0, 0))
    m.part('horn_point', 'horn_tip', (0, -4.6, 0), (-1, -5, -0.9, 2, 5, 2, 'horn'), turn=(-14, 0, 0))
    m.part('horn_small', 'head', (0, -5.6, -7), (-1.5, -3, -1.5, 3, 4, 3, 'horn'), (-1, -6, -1, 2, 3, 2, 'horn'), turn=(12, 0, 0))
    m.pair('ear_%s', 'head', (-4.6, -5, -2.4), (-1.5, -5, -0.5, 3, 6, 1, 'ear', dict(cut_top=('round', 2))), turn=(-6, 24, -26))
    m.part('tail', 'body', (0, -5, 17), (-1, 0, -1, 2, 9, 2, 'hide'), (-1.5, 8, -1, 3, 4, 2, 'hair', dict(cut=('rag', 2))), turn=(12, 0, 0))
    m.pair('leg_front_%s', None, (-6.6, 11, -8.5), (-4.5, -4, -4.5, 9, 11, 9, 'hide'))
    m.pair('leg_front_%s_low', 'leg_front_%s', (0, 6, 0), (-3.5, -1, -3.5, 7, 7, 7, 'hide'), (-4, 4, -4.4, 8, 3, 8, 'foot'), (-3.5, 5, -5, 7, 2, 1, 'toe'))
    m.pair('leg_hind_%s', None, (-6.6, 11, 11), (-4.5, -5, -5, 9, 12, 10, 'hide'))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (0, 6, 0.4), (-3.5, -1, -3.5, 7, 7, 7, 'hide'), (-4, 4, -4.4, 8, 3, 8, 'foot'), (-3.5, 5, -5, 7, 2, 1, 'toe'))
    saddle(m, -10.4, 2, 21, 11, 10, (-10.5, -9.5, 0.6, 21, 21, 3), seat=8, fur_=True)
    m.second = (24 - (3 - 11), 11)
    bridle(m, (-5.2, 2, -12), (-5, -3.5, -12.6, 10, 9, 1), (-6, -6, -2, 12, 12, 1), reins=('head', (-6.4, 0, -6), 15, (12, -14, 0)))
    m.pair('saddle_log_%s', 'body', (-11.6, -8, 12.6), (-3, 0, -4, 3, 3, 9, 'wood'), (-3.3, -0.3, -2, 3, 3, 1, 'rope', dict(inflate=0.2)), (-3.3, -0.3, 2, 3, 3, 1, 'rope', dict(inflate=0.2)))
    m.pair('saddle_stone_%s', 'saddle_log_%s', (-1.4, 3, 0), (-0.5, 0, -0.5, 1, 3, 1, 'rope'), (-1.5, 3, -1.5, 3, 4, 3, 'metal'))
    m.part('armor_head', 'head', (0, 0, 0), (-5, -7.4, -9.6, 3, 4, 9, 'plate'), (2, -7.4, -9.6, 3, 4, 9, 'plate'), (-2, -7, -5, 4, 2, 5, 'plate'), (-2.5, -5.4, -11.4, 5, 3, 2, 'trim'))
    m.pair('armor_cheek_%s', 'armor_head', (-6, 0, 0), (-0.9, 0.4, -8.4, 1, 6, 7, 'plate', dict(cut=('round', 2))))
    m.part('armor_horn', 'horn', (0, 0, 0), (-3, -4, -3, 6, 3, 6, 'trim'))
    m.part('armor_horn_tip', 'horn_tip', (0, 0, 0), (-2, -3, -1.9, 4, 2, 4, 'trim'))
    m.part('armor_neck', 'neck', (0, 0, 0), (-9.6, -9.6, -5.4, 19, 13, 3, 'plate'))
    m.pair('armor_collar_%s', 'armor_neck', (-5, -9, -4), (-1.5, -2, -1.5, 3, 3, 3, 'spike'), (-1, -6, -1, 2, 4, 2, 'spike'), turn=(18, 0, -24))
    m.pair('armor_shoulder_%s', 'body', (-11, 0, 0), (-1.8, -12, -13.6, 3, 11, 8, 'plate', dict(motif=True)), (-1.4, -1, -13.2, 1, 10, 8, 'lames', dict(band=4, cut=('scallop', 2, 4))))
    m.part('armor_back', 'body', (0, 0, 0), (-8, -13.8, -12.6, 16, 2, 8, 'lames', dict(along='z', band=4)))
    m.pair('armor_shoulder_spike_%s', 'armor_shoulder_%s', (-1.4, -7, -9.6), (-1.5, -2, -1.5, 3, 3, 3, 'spike'), (-1, -6, -1, 2, 4, 2, 'spike'), turn=(0, 0, -64))
    m.part('armor_rump', 'body', (0, 0, 0), (-9, -12, 9.6, 18, 2, 8, 'lames', dict(along='z', band=4)))
    m.pair('armor_flank_%s', 'armor_rump', (-11, 0, 0), (-1.6, -11, 9.4, 2, 15, 8, 'plate', dict(cut=('round', 3))))
    m.pair('armor_greave_%s', 'leg_front_%s_low', (0, 0, 0), (-4, -3, -4.6, 8, 7, 2, 'plate'))
    return m


def rhino_coat(p, v):
    body, dark, pale, horn = (((132, 126, 128), (86, 80, 88), (166, 154, 148), (98, 86, 80)), ((82, 80, 84), (50, 48, 58), (112, 108, 104), (132, 116, 96)), ((190, 172, 142), (138, 116, 96), (218, 204, 174), (112, 92, 80)))[v]
    if p.tag == 'horn':
        t = {'horn': 0.1, 'horn_small': 0.2, 'horn_tip': 0.45, 'horn_point': 0.8}[p.part]
        return horny(p, mix(horn, (232, 218, 186), t), 3, 0.15)
    if p.tag == 'toe':
        return shade((206, 192, 168), 3 if p.l % 3 != 2 else 0.8)
    if p.tag == 'hair':
        return hair(p, (52, 44, 46))
    if p.tag == 'ear':
        return skin(p, (170, 122, 114), 0.8) if p.face == 'front' and p.l == 1 and p.t > 1 else skin(p, body, 0.8)
    if p.tag == 'head':
        got = p.stamp('.ddd. dik*d ddkkd .ddd.', 1, 3, {'d': shade(dark, 1.6), 'i': (190, 130, 60), 'k': (22, 16, 20), '*': (250, 244, 232)})
        if got:
            return got
    if p.tag == 'snout':
        if p.side and p.f in (1, 2) and p.t == 2 and p.box.size[1] > 2:
            return shade(dark, 0.4)
        if p.side and p.under == 1 and p.f < 6 or p.face == 'front' and p.under == 1 and p.box.size[1] > 2:
            return shade(dark, 1.2)
        if p.face == 'front' and p.t in (2, 3) and p.l in (1, 8) and p.box.size[1] > 2:
            return shade(dark, 0.4)
        return skin(p, mix(body, pale, 0.3), 1, 0.1 - 0.7 * (p.b % 3 == 1 and p.face != 'front'))
    if p.tag == 'chin':
        return skin(p, pale, 0.9)
    if v == 1:  # Moss on the back of the old ones.
        moss = cloud(p.X / 3.4, p.Y / 3.4, p.Z / 3.4, 79) + (0.2 if p.face == 'top' else 0) - max(0, p.Y + 4) / 26
        if moss > 0.62:
            return fur(p, (92, 118, 58), 1.4, 2, 0.1)
    if p.tag == 'fold':
        return skin(p, mix(body, pale, 0.35), 0.9, (0.3 if p.f else -1.1) if p.face != 'front' else -0.6)
    # Knobs of thick hide over the shoulder and the rump.
    knob = 0
    if p.part == 'body' and p.side and (p.Z < -5 or p.Z > 9) or p.part.startswith('leg'):
        near, _ = cells(p.X / 2.4, p.Y / 2.4, p.Z / 2.4, 80)
        knob = 0.7 if near < 0.33 else -0.25
    t = (p.Y - 4) / 12
    crease = -0.7 if cells(p.X / 6, p.Y / 5, p.Z / 6, 81)[1] < 0.06 else 0
    return skin(p, mix(body, pale, t * 0.6) if p.tag != 'foot' else mix(body, dark, 0.5), 1.1, knob + crease + 0.1)


# ---- runner bird

def runner_bird():
    m = Mount('runner_bird')
    m.part('body', None, (0, 1, 0), (-5.5, -6, -7, 11, 11, 13, 'down'), (-4.5, -5, -9, 9, 9, 3, 'down'), (-4.5, -5.6, 5.4, 9, 9, 4, 'down'), (-4, 4, -5, 8, 2, 9, 'down'), (-4, -7, -5, 8, 2, 10, 'down'))
    m.part('tail', 'body', (0, -4, 8.6), (-4, -1, 0, 8, 2, 4, 'down'), turn=(16, 0, 0))
    for i, (x, yaw, up, size) in enumerate(((-2.6, -26, 4, 11), (0, 0, 14, 13), (2.6, 26, 4, 11), (-1.4, -10, -16, 10), (1.4, 10, -16, 10))):
        m.part('plume_%d' % i, 'tail', (x, 0, 2.6), (-1.5, -0.5, 0, 3, 1, size, 'plume', dict(quills='back', cut_back=('round', 1))), turn=(up, yaw, 0))
    m.part('neck', 'body', (0, -2, -7.6), (-3.5, -4, -3.4, 7, 9, 7, 'collar', dict(cut_top=('rag', 1))), (-2.5, -9, -2.5, 5, 9, 5, 'neck'), (-2, -17, -2, 4, 10, 4, 'neck'), turn=(16, 0, 0))
    m.part('head', 'neck', (0, -16, -0.4), (-3, -4.6, -4.6, 6, 6, 7, 'head'), (-2, -3.4, -9.6, 4, 4, 5, 'beak'), (-1.5, -3, -11.6, 3, 4, 2, 'beak'), (-1, 0, -11.8, 2, 3, 1, 'beak'), turn=(-14, 0, 0))
    m.part('jaw', 'head', (0, 0.8, -3), (-1.5, 0, -7, 3, 1, 8, 'bill'))
    m.part('crest', 'head', (0, -4, -2), (-0.5, -7, -1, 1, 8, 4, 'crest', dict(cut_top=('slant', 3))), (-0.5, -6, 3, 1, 7, 3, 'crest', dict(cut_top=('slant', 2))), turn=(-24, 0, 0))
    m.pair('crest_%s', 'head', (-1.6, -4, -0.6), (-0.5, -6, -1.5, 1, 6, 3, 'crest', dict(cut_top=('slant', 2))), turn=(-36, 0, -20))
    m.pair('wing_%s', 'body', (-5.5, -4.6, -4), (-1, 0, -2, 1, 8, 11, 'wing', dict(cut=('slant', 2), cut_back=('rag', 1))), (-1.5, -0.6, -2.5, 2, 4, 7, 'shoulder'), (-0.8, 3, 8, 1, 4, 5, 'quill', dict(quills='back', cut_back=('slant', 2))))
    m.pair('leg_%s', None, (-3.6, 4, 0.4), (-2.5, -3, -3.5, 5, 9, 7, 'down'), (-1.5, 5, -1.5, 3, 4, 4, 'down'))
    m.pair('leg_%s_low', 'leg_%s', (0, 7.4, 1), (-1.5, -0.4, -1.5, 3, 11, 3, 'shank'), (-2, -0.6, -2, 4, 3, 4, 'knee'), (-0.8, 10.6, -7, 2, 2, 7, 'toes'), (-2.4, 10.6, -5.4, 1, 2, 5, 'toes'), (1.4, 10.6, -5.4, 1, 2, 5, 'toes'), (-0.5, 10.6, 1, 1, 2, 3, 'toes'),
           (-0.4, 9.8, -8, 1, 3, 1, 'claw'))
    saddle(m, -7, 0, 9, 10, 9, (-5.5, -6, -1, 11, 11, 2), cloth_opts=dict(cut=('point', 3)))
    m.names['saddle_blanket_right'].pivot, m.names['saddle_blanket_left'].pivot = (-5.6, 0.6, 0), (5.6, 0.6, 0)
    m.names['saddle_flap_right'].pivot, m.names['saddle_flap_left'].pivot = (-6.8, 0.4, 0), (6.8, 0.4, 0)
    m.names['saddle_blanket'].boxes.append(Box(-6.6, 0, -5, 13, 1, 10, 'cloth'))
    m.second = (24 - (1 - 6), 7.4)
    bridle(m, (-2.2, -0.6, -7), (-2, -3.4, -7.4, 4, 4, 1), (-3, -4.6, -1, 6, 6, 1), reins=('neck', (-2.6, -13, -2), 12, (-68, 8, 0)))
    m.part('saddle_beads', 'neck', (0, 0, 0), (-3, -7, -3, 6, 1, 6, 'second'), (-3, -5.6, -3, 6, 1, 6, 'trim'), (-1, -5.4, -3.8, 2, 3, 1, 'bone'))
    m.pair('saddle_feather_%s', 'saddle_blanket', (-6.8, 2, 3.4), (-0.5, 0, -1, 1, 8, 2, 'plume', dict(cut=('point', 1))), turn=(16, 0, 6))
    m.part('armor_head', 'head', (0, 0, 0), (-3.5, -5.4, -5.2, 7, 2, 6, 'plate'), (-1.5, -4.2, -9.8, 3, 2, 5, 'lames', dict(along='z', band=2)))
    m.pair('armor_cheek_%s', 'armor_head', (-3, 0, 0), (-0.8, -0.6, -3.8, 1, 3, 5, 'plate', dict(cut=('slant', 1))))
    m.part('armor_neck', 'neck', (0, 0, 0), (-3, -11.6, -3, 6, 4, 6, 'lames'), (-2.5, -15, -2.5, 5, 3, 5, 'lames'), (-4, -4, -4, 8, 4, 8, 'lames', dict(cut=('scallop', 1, 4))))
    m.part('armor_chest', 'body', (0, 0, 0), (-5, -3, -10.2, 10, 9, 2, 'plate', dict(cut=('point', 4), motif=True)))
    m.pair('armor_wing_%s', 'wing_%s', (0, 0, 0), (-2.2, -1.2, -3, 3, 5, 5, 'plate'), (-1.8, 3, -2.6, 1, 4, 5, 'lames', dict(cut=('slant_back', 3))))
    m.pair('armor_wing_blade_%s', 'armor_wing_%s', (-1.6, 0, 0), (-0.5, -5, -1, 1, 6, 3, 'spike', dict(cut_top=('slant', 3))), turn=(-50, 0, -16))
    m.part('armor_rump', 'body', (0, 0, 0), (-5, -7, 5.4, 10, 3, 4, 'lames', dict(along='z')))
    m.pair('armor_thigh_%s', 'leg_%s', (0, 0, 0), (-3.2, -2, -3, 1, 8, 6, 'plate', dict(cut=('point', 3))), (-2.4, 0, -4.2, 4, 6, 1, 'plate', dict(cut=('point', 2))))
    m.pair('armor_greave_%s', 'leg_%s_low', (0, 0, 0), (-2, 2.4, -2.4, 4, 7, 2, 'plate'))
    return m


def runner_bird_coat(p, v):
    body, edge_, wing, tip, neck, beak, leg = (
        ((190, 122, 62), (232, 182, 110), (40, 122, 134), (226, 84, 44), (222, 178, 124), (226, 168, 72), (196, 146, 96)),
        ((50, 46, 56), (88, 82, 94), (232, 226, 214), (184, 178, 176), (214, 148, 136), (196, 120, 98), (206, 142, 128)),
        ((52, 132, 86), (120, 186, 96), (212, 62, 48), (246, 196, 62), (70, 152, 162), (58, 54, 62), (92, 88, 92)))[v]
    if p.tag in ('beak', 'bill'):
        dark = p.tag == 'beak' and p.f < 1 and p.box.size[2] < 3
        if p.tag == 'beak' and p.side and p.box.size[2] == 5 and (p.b, p.t) == (1, 1):
            return shade(beak, 0.8)
        return shade(mix(beak, (60, 44, 44), 0.5 if dark else 0), 2.9 + p.light() * 0.8 + (dice(p.lx, p.ly, p.lz, 82) - 0.5) * 0.5)
    if p.tag == 'claw':
        return simple(p)
    if p.tag in ('shank', 'knee', 'toes'):
        if p.tag == 'toes' and p.f == 0:
            return shade((60, 50, 50), 3)
        return shade(leg, 2.9 + p.light() * 0.6 + (-0.7 if p.t % 2 and p.face in ('front', 'top') else 0.1) + (dice(p.lx, p.ly, p.lz, 83) - 0.5) * 0.7)
    if p.tag == 'head':
        got = p.stamp('dddd. ki*d. kkid. .dd..', 1, 1, {'d': shade(mix(neck, (30, 20, 30), 0.5), 1.6), 'i': (250, 206, 70), 'k': (20, 14, 18), '*': (252, 248, 236)})
        if got:
            return got
        if p.t > 3 and v != 1:
            return feathers(p, tip, None, 2)
        return fur(p, neck if v != 0 or p.t else body, 0.7)
    if p.tag == 'crest':
        return quills(p, tip if p.t < 3 else wing if v != 1 else (60, 54, 64), None, 1) if v != 1 else shade((60, 54, 64) if p.t > 2 else (232, 226, 214), 3 + (0.4 if p.f % 2 else -0.3))
    if p.tag == 'neck':
        ring = v == 0 and p.t % 5 == 3
        return fur(p, wing if ring else neck, 0.9, 2, 0.05)
    if p.tag == 'collar':
        return feathers(p, wing if v != 1 else body, tip if v != 1 else (232, 226, 214), 3)
    if p.tag == 'plume':
        return quills(p, wing if int(p.part[-1]) in (0, 2, 4) or v == 1 else tip, tip if int(p.part[-1]) in (0, 2, 4) else wing, 2, 3)
    if p.tag == 'quill':
        return quills(p, wing, tip, 2, 2)
    if p.tag in ('wing', 'shoulder'):
        if p.tag == 'wing' and p.under < 3:
            return quills(p, tip, None, 2)
        return feathers(p, mix(wing, body, 0.15), mix(wing, (255, 250, 230), 0.45) if p.tag == 'wing' else tip, 3)
    if p.part.startswith('leg'):
        return feathers(p, mix(body, edge_, 0.25), mix(body, (30, 20, 30), 0.3), 2) if p.t < 7 else fur(p, neck, 0.8)
    if p.Y > 5:
        body = mix(body, edge_, 0.6)
    return feathers(p, body, edge_, 3, 0.05)


# ---- steam car: the only one that is not alive. Scrap, copper and wood, as the robot of the gnomes.

def steam_car():
    m = Mount('steam_car')
    m.part('body', None, (0, 12, 0), (-6, 5, -15, 12, 2, 31, 'frame'),
           # The bonnet, with a grille for a mouth.
           (-6, -2, -15, 12, 7, 9, 'paint'), (-5, -3, -14.6, 10, 1, 9, 'paint'), (-4, -1, -16, 8, 5, 1, 'grille'), (-5, -2, -17, 10, 1, 2, 'brass'), (-5, 4, -17, 10, 1, 2, 'brass'),
           (6, 0, -14, 1, 2, 8, 'pipe_z'), (-6.4, -2.4, -10.5, 13, 8, 1, 'brass'),
           # The tub, of staves, and the benches in it.
           (-7, 4, -6, 14, 1, 18, 'wood'), (-7.5, -2.6, -6.5, 15, 7, 1, 'wood'), (-6, 2, -2, 12, 2, 7, 'wood'), (-6, -1, 5, 12, 5, 7, 'wood'),
           # Behind, the boiler and the coal.
           (-2.6, -7, 12.2, 10, 12, 5, 'boiler'), (-1.6, -8, 12.8, 8, 1, 4, 'boiler'), (-2.6, -5, 12.2, 10, 1, 5, 'brass', dict(inflate=0.35)), (-2.6, 1, 12.2, 10, 1, 5, 'brass', dict(inflate=0.35)),
           (-7.6, -2, 12.2, 5, 7, 5, 'basket'), (-7.1, -3, 12.7, 4, 2, 4, 'coal'), (-6.2, -4, 13.4, 2, 2, 2, 'coal'),
           (-9, 6.5, -11.5, 18, 1, 1, 'iron'), (-9, 5.5, 9.5, 18, 1, 1, 'iron'))
    m.pair('side_%s', 'body', (-7, 0, 0), (-1, -1, -6, 1, 6, 18, 'wood'), (-1.5, -2, -6.4, 2, 1, 19, 'brass'), (-1.3, -1, -3, 1, 6, 1, 'iron'), (-1.3, -1, 2, 1, 6, 1, 'iron'),
           (-4.4, 5, -5.4, 4, 1, 9, 'wood'))
    m.part('patch', 'body', (-6, 1.4, -8.4), (-0.6, -2, -1.5, 1, 4, 3, 'scrap'), turn=(12, 0, 0))
    m.part('patch_side', 'body', (8, 1.6, -0.4), (-0.5, -2, -2, 1, 4, 4, 'scrap'), turn=(-10, 0, 0))
    m.pair('lamp_%s', 'body', (-4.4, -4.6, -13.6), (-2.5, -2.5, -2, 5, 5, 3, 'lamp'), (-1.5, -1.5, 1, 3, 3, 1, 'brass'), (-3, -3.4, -2.6, 6, 1, 4, 'paint'), (-0.5, 2, -0.5, 1, 2, 1, 'iron'), turn=(0, 0, -5))
    for where, z, r, long_, wide in (('front', -11, 5, 4, 6), ('hind', 10, 6, 5, 4)):
        # A wheel: eight pieces of rim and eight spokes, half of them in a part turned an eighth.
        def spokes(end):
            return ((-1.5, -r, -long_ / 2, 3, 2, long_, 'rim'), (-1.5, r - 2, -long_ / 2, 3, 2, long_, 'rim'), (-1.5, -long_ / 2, -r, 3, long_, 2, 'rim'), (-1.5, -long_ / 2, r - 2, 3, long_, 2, 'rim'),
                    (-0.5, 2 - r, -0.5, 1, 2 * r - 4, 1, 'spoke'), (-0.5, -0.5, 2 - r, 1, 1, 2 * r - 4, 'spoke'), *end)
        m.pair('wheel_%s_%%s' % where, None, (-10.5, 24 - r, z), *spokes(((-1.7, -1.5, -1.5, 3, 3, 3, 'hub'), (-2.5, -0.5, -0.5, 1, 1, 1, 'iron', dict(inflate=0.2)))))
        m.pair('wheel_%s_%%s_x' % where, 'wheel_%s_%%s' % where, (0, 0, 0), *spokes(()), turn=(45, 0, 0))
        centre = (-10.6, 12 - r, z)
        for name, turn in (('', 0), ('_fore', 45), ('_aft', -45)):
            m.pair('guard_%s_%%s%s' % (where, name), 'body', centre, (-2, -r - 1.6, -long_ / 2 - 0.5, wide, 1, long_ + 1, 'paint'), turn=(turn, 0, 0))
    m.part('steering', 'body', (0, -5.6, -3.4), (-2.5, -2.5, -0.5, 5, 5, 1, 'wheel'), (-0.5, -0.5, -1, 1, 1, 2, 'brass'))
    m.part('column', 'body', (0, -5.6, -3.6), (-0.5, -0.5, -3.6, 1, 1, 4, 'iron'), (-1, 0, -3.4, 2, 4, 1, 'iron'))
    m.part('gauge', 'body', (4, -2.8, -5.8), (-1.5, -2.6, -0.5, 3, 3, 1, 'gauge'), turn=(-14, 0, 8))
    m.part('hooter', 'body', (-7.4, -2, -5), (-0.5, -2, -1, 1, 2, 1, 'brass'), (-0.5, -2.6, -4, 1, 1, 4, 'brass'), (-1, -3.1, -5, 2, 2, 1, 'brass'), (-1, -3.1, 0, 2, 2, 2, 'red'), turn=(0, 10, 0))
    m.part('chimney', 'body', (4.4, -7.6, 14.8), (-1.5, -7, -1.5, 3, 8, 3, 'pipe'), (-2, -1, -2, 4, 2, 4, 'brass'), turn=(-5, 0, 9))
    m.part('chimney_top', 'chimney', (0, -6.6, 0), (-1.5, -5, -1.5, 3, 5, 3, 'pipe'), (-2, -0.6, -2, 4, 1, 4, 'brass'), (-2.5, -7, -2.5, 5, 2, 5, 'soot'), turn=(6, 0, -17))
    m.part('valve', 'body', (0, -8, 14.8), (-1, -2, -1, 2, 2, 2, 'brass'), (-0.5, -3, -0.5, 1, 1, 1, 'iron'), (-2, -4, -0.5, 4, 1, 1, 'red'), (-0.5, -4, -2, 1, 1, 4, 'red'), turn=(0, 20, 0))
    # Cushions and bags: always on it.
    m.part('saddle_seat', 'body', (0, 0, 0), (-5.5, 1, -2, 11, 1, 6, 'cushion'), (-5.5, -2.4, 4, 11, 4, 1, 'cushion', dict(emblem=True)), (-6, -3, 3.8, 12, 1, 2, 'leather'))
    m.part('saddle_seat_hind', 'body', (0, 0, 0), (-5.5, -2, 5.8, 11, 1, 6, 'cushion'), (-5.5, -7.4, 11.2, 11, 6, 1, 'cushion', dict(emblem=True)), (-6, -8, 10.9, 12, 1, 2, 'leather'))
    m.part('saddle_bag_right', 'body', (-5.2, -1, 17.2), (-2, 0, 0, 5, 5, 2, 'leather'), (-2.3, -0.4, 0, 5, 2, 3, 'leather'), (0, 1, 2.6, 1, 2, 1, 'metal'))
    m.part('saddle_bag_left', 'body', (8.4, 1, -1.6), (0, 0, -2.5, 2, 4, 6, 'leather'), (0, -0.4, -3, 3, 2, 7, 'leather'), (2.5, 1, 0, 1, 2, 1, 'metal'))
    m.part('saddle_roll', 'body', (0, 0, 0), (-4.6, -9.6, 11.9, 6, 2, 2, 'roll'))
    m.seat, m.second = (11, 1.5), (14, 8)
    # Armour: bolted plates and a ram.
    m.part('armor_bumper', 'body', (0, 0, 0), (-9, 5, -19, 18, 3, 2, 'plate'), (-4, 5.4, -17.2, 2, 2, 4, 'trim'), (2, 5.4, -17.2, 2, 2, 4, 'trim'), (-2.5, 4.4, -21, 5, 4, 3, 'trim'), (-1.5, 5, -23, 3, 3, 2, 'spike'), (-0.5, 6, -25, 1, 1, 2, 'spike'))
    m.pair('armor_bumper_%s', 'armor_bumper', (-7, 6.5, -19), (-1, -1, -2, 2, 2, 2, 'spike'), (-0.5, -0.5, -5, 1, 1, 3, 'spike'), turn=(0, 14, 0))
    m.part('armor_hood', 'body', (0, 0, 0), (-1.5, -4, -16.4, 3, 2, 10, 'trim'), (-5.6, -3.6, -9.6, 11, 2, 4, 'lames', dict(along='z', band=2)))
    m.pair('armor_hood_%s', 'armor_hood', (-6, 0, 0), (-0.9, -2, -15.4, 1, 6, 5, 'plate', dict(cut=('slant_back', 2))))
    m.pair('armor_visor_%s', 'lamp_%s', (0, 0, 0), (-3.5, -4.2, -3.2, 7, 1, 5, 'plate'), (-3.5, -3.4, -2.6, 1, 4, 3, 'plate'))
    m.pair('armor_door_%s', 'side_%s', (-1, 0, 0), (-1.1, -3, -5.8, 1, 8, 8, 'plate', dict(motif=True)), (-1.4, -3.4, -6.2, 2, 1, 9, 'trim'))
    m.names['armor_door_left'].boxes = [Box(0.1, -3, -5.8, 1, 5, 8, 'plate'), Box(-0.6, -3.4, -6.2, 2, 1, 9, 'trim')]
    for where, r in (('front', 5), ('hind', 6)):
        m.pair('armor_guard_%s_%%s' % where, 'guard_%s_%%s' % where, (0, 0, 0), (-2.4, -r - 2.1, -2, 3, 1, 4, 'plate'))
        m.pair('armor_wheel_%s_%%s' % where, 'wheel_%s_%%s' % where, (-1.5, 0, 0), (-0.8, -2.5, -2.5, 1, 5, 5, 'plate', dict(cut=('round', 1), cut_top=('round', 1), inflate=0)), (-1.8, -1, -1, 1, 2, 2, 'trim'), (-3.4, -0.5, -0.5, 2, 1, 1, 'spike'))
        m.pair('armor_spike_%s_%%s' % where, 'armor_guard_%s_%%s' % where, (-1, -r - 2, 0), (-1, -1, -1, 2, 2, 2, 'spike'), (-0.5, -4, -0.5, 1, 3, 1, 'spike'), turn=(0, 0, -20))
    m.part('armor_boiler', 'body', (0, 0, 0), (-3.2, -4, 12.6, 11, 4, 5, 'lames', dict(band=4)), (-0.1, 1.8, 16.4, 6, 3, 1, 'plate'))
    return m


COPPER, BRASS, IRON_, SCRAP, PLANK, SOOT = (198, 118, 72), (204, 154, 64), (92, 88, 92), (150, 146, 142), (134, 90, 52), (58, 54, 58)


def riveted(p, base, bare, worn=0.3, rivets=True):
    """A plate: light above and to the left, bolts at its corners and the paint gone in places."""
    w, h = p.w, p.h
    level = 2.9 + p.light() * 0.8 + (dice(p.lx, p.ly, p.lz, 90) - 0.5) * 0.5 + (cloud(p.X / 3, p.Y / 3, p.Z / 3, 91) - 0.5) * 0.7
    rim = min(w, h) > 2 and (p.x in (0, w - 1) or p.y in (0, h - 1))
    if min(w, h) > 2:
        level += 0.45 if p.y == 0 or p.x == 0 else -0.6 if p.y == h - 1 or p.x == w - 1 else 0
    if rivets and min(w, h) >= 5 and (p.x in (1, w - 2) or w > 10 and p.x == w // 2):
        if p.y in (1, h - 2):
            return shade(bare, 4)
        if p.y in (2, h - 1):
            level -= 0.9
    gone = cloud(p.X / 2.2, p.Y / 2.2, p.Z / 2.2, 92) * 0.75 + (0.2 if rim else 0) + (dice(p.lx, p.ly, p.lz, 93) - 0.5) * 0.3
    return shade(bare if gone > 1 - worn else base, level)


def round_(p, base, along='y'):
    """A pipe: lighter in the middle, with a joint every five pixels."""
    if p.face in ('top', 'bottom') and along == 'y' or p.face in ('front', 'back') and along == 'z':
        return shade(base, 2.2 if p.face != 'top' else 2.8)
    across, n, down = (p.x, p.w, p.y) if along == 'y' else (p.y, p.h, p.x) if p.side else (p.x, p.w, p.y)
    joint = 0.6 if down % 5 == 0 else -0.6 if down % 5 == 4 else 0
    return shade(base, 1.9 + 1.4 * math.sin(math.pi * (across + 0.6) / (n + 0.2)) + joint + (dice(p.lx, p.ly, p.lz, 94) - 0.5) * 0.5)


def steam_fire(p):
    """What is lit: the lamps, the mouth and the door of the boiler. The colour, or None."""
    if p.tag == 'lamp' and p.face == 'front' and 0 < p.l < 4 and 0 < p.t < 4:
        return None if (p.l, p.t) in ((2, 2), (2, 3)) else (255, 246, 206) if (p.l, p.t) == (1, 1) else (255, 220, 128)
    if p.tag == 'grille' and p.face == 'front' and 0 < p.t < 4 and p.l in (1, 3, 4, 6):
        return ((255, 196, 84), (255, 154, 48), (232, 98, 28))[2 - min(2, int(p.t - 1 + dice(p.l, p.t, 3, 95) * 0.9))]
    if p.tag == 'boiler' and p.face == 'back' and p.box.size[1] == 12 and p.stamp('.xx. x..x xxxx', 3, 7, {'x': 1, '.': 0}, 'back') == 1:
        return (255, 158, 54) if p.t < 9 else (240, 108, 32)
    return None


def steam_car_glow(p):
    return steam_fire(p)


def steam_car_coat(p, v):
    # Red over copper, bottle green over iron and navy over brass.
    paint, bare, pipe, boiler = (((178, 58, 44), COPPER, COPPER, (190, 108, 66)), ((40, 104, 72), SCRAP, (176, 112, 66), (168, 160, 150)), ((50, 72, 128), BRASS, BRASS, (86, 94, 116)))[v]
    lit = steam_fire(p)
    if lit:
        return lit
    grit = (dice(p.lx, p.ly, p.lz, 96) - 0.5) * 0.6
    if p.tag == 'paint':
        if p.part == 'body' and p.face == 'top' and p.box.size[1] == 1 and p.m < 1 and v:
            return shade(bare, 3 + grit)  # A stripe along the bonnet.
        return riveted(p, paint, bare, 0.27 if v != 2 else 0.2, not p.part.startswith('guard'))
    if p.tag == 'scrap':
        return riveted(p, SCRAP if v != 1 else COPPER, (124, 72, 42), 0.36)
    if p.tag == 'boiler':
        door = p.face == 'back' and p.box.size[1] == 12 and 2 <= p.l <= 7 and 5 <= p.t <= 10
        return shade(IRON_, 2.6 + grit + (0.8 if p.t == 5 or p.l == 2 else -0.5)) if door else riveted(p, boiler, (112, 170, 146) if v == 0 else (124, 72, 42), 0.24)
    if p.tag in ('brass', 'hub'):
        return shade(BRASS, 2.9 + p.light() + grit + (0.7 if p.upright and p.box.size[1] == 1 and (p.f + p.l) % 4 == 1 else 0))
    if p.tag in ('iron', 'frame'):
        return riveted(p, IRON_ if p.tag == 'iron' else mix(IRON_, PLANK, 0.25), (124, 72, 42), 0.25, p.tag == 'frame')
    if p.tag == 'soot':
        return shade((26, 24, 28), 2) if p.face == 'top' and p.m < 1.6 and 0 < p.f < 4 else shade(SOOT, 2.9 + p.light() + grit)
    if p.tag in ('pipe', 'pipe_z'):
        return round_(p, pipe, 'z' if p.tag == 'pipe_z' else 'y')
    if p.tag == 'red':
        return shade((186, 48, 40), 3 + p.light() + grit)
    if p.tag == 'coal':
        return shade((60, 56, 64), 1.4 + dice(p.lx, p.ly, p.lz, 97) * 2.6)
    if p.tag in ('wood', 'basket'):
        along = (p.lz if p.side else p.lx) if p.upright else p.lx
        board = math.floor(along) // 3
        level = 2.75 + p.light() * 0.8 + (dice(board, p.box.at[2], p.side, 98) - 0.5) * 0.9 + grit - (0.8 if math.floor(along) % 3 == 2 else 0)
        if p.tag == 'basket' and p.upright and p.t in (0, 4):
            return shade(IRON_, 3.1 + grit)
        return shade(PLANK if v != 2 else (112, 70, 46), level)
    if p.tag == 'rim':  # Wood inside, a tyre of iron outside.
        outer = {'top': p.ly < 0, 'bottom': p.ly > 0, 'front': p.lz < 0, 'back': p.lz > 0}.get(p.face, False)
        far = max(abs(p.ly), abs(p.lz)) > (4 if p.box.size[1] + p.box.size[2] == 6 else 5)
        if outer and max(abs(p.ly), abs(p.lz)) > 3.5 and (p.box.size[1] == 2) == (p.face in ('top', 'bottom')) or p.side and far:
            return shade((78, 74, 80), 2.8 + grit + (0.6 if p.side and p.x == 0 else 0) - (0.7 if not p.side and p.l == 1 else 0))
        return shade(mix(PLANK, paint, 0.55), 3 + grit)
    if p.tag == 'spoke':
        return shade(mix(PLANK, (230, 190, 130), 0.25), 3 + grit)
    if p.tag == 'wheel':
        far = max(abs(p.lx), abs(p.ly))
        if p.face in ('front', 'back'):
            if abs(p.lx) > 1.6 and abs(p.ly) > 1.6:
                return shade((98, 58, 36), 2.6)
            if far < 1.6 and abs(p.lx) > 0.6 and abs(p.ly) > 0.6:
                return None
        return shade((112, 66, 40), 3 + grit + (0.4 if p.y == 0 else 0)) if far > 1.6 else shade(BRASS, 2.8 + grit)
    if p.tag in ('lamp', 'gauge'):
        if p.tag == 'gauge' and p.face == 'back' and (p.l, p.t) == (1, 1):
            return (226, 232, 208)
        if p.tag == 'lamp' and p.face == 'front' and 0 < p.l < 4 and 0 < p.t < 4:
            return (52, 34, 28)
        return shade(BRASS, 2.9 + p.light() + grit)
    if p.tag == 'grille':
        return shade(SOOT, 2.6 + grit + (0.8 if p.t == 0 else 0)) if p.face != 'front' or p.t in (0, 4) or p.l not in (1, 3, 4, 6) else shade((40, 20, 14), 2)
    raise KeyError(p.tag)


KINDS = ('war_horse', 'stag', 'spider', 'goat', 'dire_wolf', 'boar', 'mammoth', 'goose', 'spectral_steed', 'giant_rat', 'crocodile', 'hellbeast', 'rhino', 'runner_bird', 'steam_car')


# =====================================================================================================================
# The icons of what each one does, on the tile of the power of its race but with iron studs.

HORSE = '''
    ......k.o....
    .....kkOoo...
    ....kkOoooo..
    ...kkOoox*oo.
    ..kkoOoooooOo
    ..kkoOoooooxo
    .kkoOooo.oooo
    .kkoOoo...oo.
    .koOooo......
    kkoOoooo.....
    koOooooo.....'''


def bare(*layers):
    """Thin lines over the background, without the dark outline."""
    def paint(art):
        for layer in layers:
            layer(art)
        art.cells = {p: (c, None) for p, (c, _) in art.cells.items()}
    return paint


def pictures():
    from skill_icons import arc, ball, beam, blob, cracks, disk, grid, group, half, path, rays, spark, speed, star
    web = '''
        h.....h.....h
        .h....h....h.
        ..h.hhhhh.h..
        ...h..h..h...
        ..h.h.h.h.h..
        ..h..hhh..h..
        hhhhhhhhhhhhh
        ..h..hhh..h..
        ..h.h.h.h.h..
        ...h..h..h...
        ..h.hhhhh.h..
        .h....h....h.
        h.....h.....h'''
    return {
        'war_horse': ((204, 152, 48), [speed((0, 5, 5), (0, 8, 4), (0, 11, 3), name='y'), grid(HORSE, dx=1, dy=1), beam((7, 13.4), (15, 10), 0.8, 'w'), beam((12.4, 11.2), (15, 10), 0.8, 'i', level=4)]),
        'stag': ((112, 178, 84), [bare(arc(7.5, 22, 9.6, 215, 325, 0.6, 'p')), grid('''
            .........q.q..
            .........qqq.q
            ..........qqq.
            ..........oo..
            .q.......ooxo.
            .qoooooooOoooo
            ..oOOOooooo...
            ..oOooooooo...
            .ooo....oooo..
            oo.........oo.
            o............o''', dy=-2)]),
        'spider': ((124, 66, 176), [bare(grid(web, dx=1, dy=-1)), path([(1, 14.6), (4, 11.5), (8, 7.5)], 0.8, 'h'), ball(8, 6, 1.5, 'v')]),
        'goat': ((178, 112, 62), [star(7.5, 13, 5.4, 2.6, 9, 'y'), half('''
            .tttt..
            tTTttt.
            tT..ttt
            tT.ttqq
            ttttqQq
            .tt.qQq
            ...jqxq
            ....qQq
            ....qqq
            .....qq
            .....qj
            ......h''', dy=-2)]),
        'dire_wolf': ((112, 140, 50), [arc(7.5, 7.5, 6.8, 150, 210, 0.7, 'r'), arc(7.5, 7.5, 6.8, -30, 30, 0.7, 'r'), grid('''
            ..kKKkkkkkk..
            .kKKkkkkkkkk.
            .krrrrrrrrrk.
            .qr.qr.rq.rq.
            .q..q...q..q.
            .q.........q.''', dy=-4), grid('''
            ..q..q..q.q..
            .rq.rq.rq.qr.
            .krrrrrrrrrk.
            .kkkkkkkkkkk.
            ..kkkkkkkkk..''', dy=4)]),
        'boar': ((166, 186, 44), [ball(2.6, 12.2, 2.1, 'q', False), ball(5.4, 13.2, 1.5, 'q', False), speed((0, 4, 3), (0, 7, 2), name='q'), grid('''
            ....kkkk.....
            ..kkkkkkkk...
            .kuUUuuukkk..
            .uUUuuuuuuuk.
            uuUuuuuuuxuuu
            uuuuuuuuuuuus
            .uuuuuuuuubus
            .uuuuuuuu.b..
            .uuu...uuu...
            .xu.....ux...''', dx=1, dy=0)]),
        'mammoth': ((112, 150, 196), [rays(7.5, 12, 6, 9, 14, 'y', 0.5), cracks(), grid('''
            ..uuuuuuuu..
            ..uUUuuuuu..
            ..uUuuuuuu..
            ..uUuuuuuu..
            ..uuuuuuuu..
            .uuUuuuuuuu.
            .uUuuuuuuuu.
            .uUuuuuuuuu.
            uuuuuuuuuuuu
            uqQuqQuqQuqu
            uqquqquqquqq''', dy=-1)]),
        'goose': ((54, 168, 176), [bare(arc(3, 4, 9.4, 18, 78, 0.6, 'e'), arc(3, 4, 12, 28, 66, 0.6, 'e')), grid('''
            ............hh
            .........hhhHh
            ......hhhHHhhh
            ....hhHHhhhhh.
            ..hhHHhhhhhh..
            .hHHhhhhh,hh..
            .hHhh,hh,hh...
            hhhh,hh,hh....
            hhh,hh,hh.....
            hh,hh,hh......
            h,.h,.........''', dx=0, dy=-2)]),
        'spectral_steed': ((108, 164, 132), [disk(8, 7.5, 6.4, 'n', 1), grid(HORSE.replace('x*', 'xx'), dx=1, dy=1, swap='ozkh'), path([(1, 13), (2.4, 10), (1.6, 7.4), (4, 4)], 0.5, 'z', 4), spark(10, 5, 'h')]),
        'giant_rat': ((158, 140, 66), [grid('''
            .wwwwwww
            wWWwwwww
            ggggGggg
            wWwgxwww
            wWwwwwww
            wwwwwwww''', dx=3, dy=4), path([(11, 8), (12.6, 6.4), (11, 4.8), (12.4, 3)], 0.5, 'p', 4), spark(9, 7, 'y'), grid('''
            .tt.......
            tjjt......
            tjjttt....
            .tTTTttt..
            ttTtx*tttj
            tttttttttj
            ttttttttq.
            tttttt..q.''', dx=-2, dy=-2)]),
        'crocodile': ((40, 152, 136), [arc(7.5, 7.5, 6.4, 150, 300, 0.9, 'e', thin=True), arc(7.5, 7.5, 6.4, -30, 120, 0.9, 'e', thin=True), grid('''
            ........nnn.
            ..nn...nyxn.
            nnnNnnnNNnnn
            nNNNNNNNnnnn
            n*n*nn*nnnnn
            .q.q..q.rnnn
            q..q.q..rnnn
            nqnnqnnnnnnn
            .nnnnnnnnnn.''')]),
        'hellbeast': ((196, 40, 36), [grid('''
            .......f....f
            .....ff.ff...
            ...ffyyfffff.
            ffyyyYYyyffff
            fyyYYYYYyyff.
            .ffyyyYYyyfff
            ...ffyyyyff..
            .....ffff.ff.
            ......f.f....''', dx=2, dy=2), grid('''
            q..q......
            qq.qq.....
            .kkkkkk...
            kKKkkkkkk.
            kKkyxkkkkk
            kkkkkkkkxk
            kkkkkrb.b.
            kkkkrr....
            kkkkkrb.b.
            .kkkkkkkkk
            ..kkkkkkk.''', dx=-3, dy=1)]),
        'rhino': ((116, 124, 134), [star(12, 3.5, 3.2, 1.3, 5, 'y', 0.75), star(4, 2.8, 2.4, 1, 5, 'y', 0.75), grid('''
            ...........b.
            ..t.......bB.
            .ttt..b..bBb.
            tTTttbb.bBb..
            tTTttttbbb...
            tTttx*tttttt.
            tttttttttttt.
            tttttttttxtt.
            .ttttttttttk.
            ..ttttt.tt...''', dy=2)]),
        'runner_bird': ((204, 84, 50), [speed((0, 4, 5), (0, 7, 3), (0, 10, 4), name='y'), grid('''
            ........r.r..
            .........oo..
            ........ox*gg
            ........oOo.g
            r.......oO...
            rra.aaaaoo...
            .rraAAaaaa...
            ...aAaaaaa...
            ....aaaaa....
            ....g..gg....
            ..gg.....g...
            .g.......gg..''', dx=1, dy=0)]),
    }


def icons():
    import power_icons, skill_icons
    power_icons.STUD, skill_icons.tile = brush.ramp((176, 184, 200)), power_icons.tile
    made = {kind: skill_icons.compose(color, 'power', layers) for kind, (color, layers) in pictures().items()}
    made['steam_car'] = car_icon()
    assert set(made) == set(KINDS)
    for kind, image in made.items():
        image.save('%s/textures/gui/mount/%s.png' % (ASSETS, kind))
    made['netherite_mount_armor'] = armor_item()
    made['netherite_mount_armor'].save(ASSETS + '/textures/item/netherite_mount_armor.png')
    os.makedirs(PREVIEWS, exist_ok=True)
    made['steam_car item'] = car_item()
    made['steam_car item'].save(ASSETS + '/textures/item/steam_car.png')
    page = Image.new('RGB', (9 * 140 + 8, 2 * 146 + 8), (222, 202, 160))
    for i, (kind, image) in enumerate(made.items()):
        x, y, big = 8 + i % 9 * 140, 8 + i // 9 * 146, image.resize((112, 112), Image.NEAREST)
        page.paste(big, (x, y), big)
        page.paste(image, (x + 114, y), image)
        ImageDraw.Draw(page).text((x, y + 116), kind, (50, 34, 24))
    page.save(PREVIEWS + '/mounts_icons.png')


class Plate(brush.Icon):
    tones = {'n': ((26, 20, 26), (48, 40, 46), (72, 62, 68), (98, 86, 92), (134, 120, 126)), 'g': brush.ramp((214, 160, 72)), 'r': brush.ramp((112, 34, 40))}


def armor_item():
    """Armour for a mount, seen from its side: helmet, neck, chest and rump, with a cloth where the saddle goes."""
    rows = '''................
        ...n............
        ..nnn...........
        .nnNnn..........
        nnNnnnn.........
        nnn.nNnn........
        .n..nnNnn...nnn.
        ....nnnNgrrgnNnn
        ....nNnnggggnNnn
        ....nNnngrrgnnnn
        ....nnnngrrgnnnn
        ....nnnn.gg.nnnn
        ....nnnn....nnnn
        .....nn......nn.
        ................
        ................'''.split()
    art, zones, lights = Plate(), {}, []
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != '.':
                zones.setdefault(c.lower(), set()).add((x, y))
                if c.isupper():
                    lights.append((x, y))
    for name, points in zones.items():
        art.relief(points, name, 2, 0.75, 2.6)
    art.set(lights, 'n', 4)
    art.set([(5, 12), (6, 11), (13, 12), (14, 11), (5, 5)], 'n', 1)
    art.set([(3, 4), (6, 9), (13, 10)], 'g', 4)
    return art.image()


# ---- the steam car: the icon of its key, twice as fine as the others, and the item

CAR = {'r': brush.ramp((190, 66, 48)), 'c': brush.ramp((206, 124, 76)), 'g': brush.ramp((222, 168, 66)), 'w': brush.ramp((142, 96, 56)), 'k': brush.ramp((86, 82, 90)),
       't': brush.ramp((44, 142, 146)), 'y': brush.ramp((255, 214, 110)), 's': brush.ramp((224, 226, 226)), 'f': brush.ramp((248, 138, 44))}


def drawn(rows, size):
    """An icon from its letters: each a material of the car, in capitals its light."""
    art, zones, lights = brush.Icon(), {}, []
    art.tones, art.size = CAR, size
    for y, row in enumerate(rows.split()):
        assert len(row) == size, (y, row, len(row))
        for x, c in enumerate(row):
            if c not in '.x':
                zones.setdefault(c.lower(), set()).add((x, y))
                if c.isupper():
                    lights.append(((x, y), c.lower()))
            elif c == 'x':
                art.cells[x, y] = (26, 20, 24), None
    for name, points in zones.items():
        art.relief(points, name, 2, 0.6)
    for at, name in lights:
        art.set([at], name, 4)
    return art


def car_item():
    return drawn('''
        ................
        .kkk............
        ..c.............
        ..cc............
        .gCg............
        .cCc.t......k...
        .cCctt...k..gy..
        .gggtt..kk.gyY..
        .cCcwwww.rrrgg..
        .cCcwWwwRRrrrrf.
        rrrrwwwwRrrrrkf.
        rkkkrwwwrrkkkrf.
        kkgkkkkkkkkgkkg.
        kgGgk....kgGgk..
        kkgkk....kkgkk..
        .kkk......kkk...''', 16).image()


def car_icon():
    """Racing to the right in a cloud of steam."""
    import power_icons
    out = power_icons.tile((54, 168, 176), 'power').resize((32, 32), Image.NEAREST)
    puffs = drawn(CAR_PUFFS, 32)
    for art in (puffs, drawn(CAR_SIDE, 32)):
        for (x, y), (color, dark) in art.cells.items():
            for a, b in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if dark and (a, b) not in art.cells and 2 <= a < 30 and 2 <= b < 30:
                    out.putpixel((a, b), tuple(dark) + (255,))
        for at, (color, _) in art.cells.items():
            out.putpixel(at, tuple(color) + (255,))
    return out


CAR_PUFFS = '''
    ................................
    ................................
    ................................
    ................................
    ......ssss......................
    ....ssSSsss.....................
    ...ssSSssssss...................
    ...sSssssssss...................
    ....sssssss.....................
    ......ss........................
    ................................
    ................................
    ................................
    ..yyyy..........................
    ................................
    ................................
    ..yyy...........................
    ................................
    ................................
    ..yyyy..........................
    ................................
    ................................
    ................................
    ................................
    ................................
    ................................
    ................................
    ................................
    ................................
    ................................
    ................................
    ................................'''
CAR_SIDE = '''
    ................................
    ................................
    ................................
    ................................
    ................................
    ................................
    ................................
    ................................
    .........kkkkk..................
    ..........ccc...................
    ..........cCc...................
    .........ccCc...................
    .........gggg...................
    ........gCccg...tt..............
    ........cCccc...tT....k.ggg.....
    ........cCccc...tt...kk.gyYy....
    ........ggggg.tttt..k.k.gyyy....
    ........cCcccttttt.k....ggg.....
    ........cCcccwwwwwwwRRRRRRrr....
    ........cCcccwWwwwwwRrrrrrrrg...
    ......rrrrrrcwWwwwwwrrrrrrrfk...
    .....rrRRRrrrwwwwwwwrrrRRRrrf...
    ....rrkkkkkrrwwwwwwwrrkkkkrrfg..
    ....rkkwwwkkrwwwwwwwrkkwwkkrkg..
    ....kkwwgwwkkkkkkkkkkkwggwkkkg..
    ....kkwgGgwkkkkkkkkkkkwgGwkk....
    ....kkwwgwwkk........kkwwkk.....
    .....kkwwwkk..........kkkk......
    ......kkkkk.....................
    ................................
    ................................
    ................................'''


# =====================================================================================================================
# Textures.

def texels(mount, owner):
    """Every texel of the boxes of the coat, the saddle or the armour, once, with its pixel in the texture."""
    where = mount.matrices()
    for part in mount.parts:
        if mount.owner(part.name) != owner:
            continue
        for box in part.boxes:
            if box.twin:
                continue
            for face, u, v, w, h, (cx, cy, cz), du, dv in faces(box):
                for y in range(h):
                    for x in range(w):
                        local = tuple(c + a * (x + 0.5) + b * (y + 0.5) for c, a, b in zip((cx, cy, cz), du, dv))
                        yield Texel(part, box, face, x, y, w, h, local, placed(where[part.name], local)), (u + x, v + y)


def painted(mount, owner, paint):
    out = Image.new('RGBA', mount.size)
    for p, at in texels(mount, owner):
        if not cut_away(p):
            c = paint(p)
            if c is not None:
                out.putpixel(at, tuple(max(0, min(255, int(v))) for v in c[:3]) + (255,))
    return out


def textures(mount):
    kind = mount.kind
    coat = globals()[kind + '_coat']
    out = {str(v): painted(mount, 'coat', lambda p: coat(p, v)) for v in range(3)}
    out['saddle'] = painted(mount, 'saddle', lambda p: saddle_paint(p, STYLES[kind]))
    out['armor'] = painted(mount, 'armor', lambda p: armor_paint(p, kind))
    glow = globals().get(kind + '_glow')
    if glow:
        out['glow'] = painted(mount, 'coat', glow)
    return out


def written(mount):
    tidy = lambda values: [int(v) if float(v).is_integer() else round(v, 4) for v in values]
    return {'texture': list(mount.size), 'seat': tidy(mount.seat), 'second_seat': tidy(mount.second), 'parts': [
        {'name': part.name, 'parent': part.parent, 'pivot': tidy(part.pivot), 'rotation': tidy(part.turn), 'boxes': [
            {'uv': list(box.uv), 'from': tidy(box.at), 'size': tidy(box.size), 'mirror': box.mirror, 'inflate': box.inflate} for box in part.boxes]}
        for part in mount.parts]}


# =====================================================================================================================
# Previews: the model as the game draws it, read back from the json.

def loaded(kind):
    data, mount = json.load(open('%s/mounts/%s.json' % (ASSETS, kind))), Mount(kind)
    mount.size, mount.seat, mount.second = data['texture'], data['seat'], data['second_seat']
    for part in data['parts']:
        made = mount.part(part['name'], part['parent'], part['pivot'])
        made.turn = tuple(part['rotation'])
        for b in part['boxes']:
            box = Box(*b['from'], *b['size'], '', inflate=b['inflate'])
            box.uv, box.mirror = b['uv'], b['mirror']
            made.boxes.append(box)
    return mount


def outward(box, name):
    x, y, z = {'top': (0, -1, 0), 'bottom': (0, 1, 0), 'right': (-1, 0, 0), 'left': (1, 0, 0), 'front': (0, 0, -1), 'back': (0, 0, 1)}[name]
    return (-x if box.mirror else x), y, z


LIGHTS = [tuple(c / math.sqrt(0.04 + 1 + 0.49) for c in v) for v in ((0.2, -1, -0.7), (-0.2, -1, 0.7))]


class Shot:
    """An orthographic picture with a depth for each pixel. {yaw}: 0 looks at the face, 90 at its left side."""
    def __init__(self, wide, tall, scale, yaw, pitch, middle, floor, back=(222, 212, 190)):
        self.image, self.scale = Image.new('RGB', (wide, tall), back), scale
        self.pixels, self.depth = self.image.load(), [1e9] * (wide * tall)
        self.wide, self.tall, self.origin = wide, tall, (wide / 2, floor)
        self.middle = middle
        a, b = math.radians(yaw), math.radians(pitch)
        self.right = (math.cos(a), 0, math.sin(a))
        ahead = (-math.sin(a), 0, math.cos(a))  # Away from the eye.
        self.away = (ahead[0] * math.cos(b), math.sin(b), ahead[2] * math.cos(b))
        self.down = (-ahead[0] * math.sin(b), math.cos(b), -ahead[2] * math.sin(b))

    def project(self, p):
        p = (p[0] - self.middle[0], p[1] - self.middle[1], p[2] - self.middle[2])
        dot = lambda a: a[0] * p[0] + a[1] * p[1] + a[2] * p[2]
        return self.origin[0] + dot(self.right) * self.scale, self.origin[1] + dot(self.down) * self.scale, dot(self.away) * self.scale

    def draw(self, mount, layers, where):
        """{layers}: (owner or None for all, texture, tint, whether it shines)."""
        for owner, texture, tint, shines in layers:
            source = texture.load()
            for part in mount.parts:
                if mount.owner(part.name) != owner:
                    continue
                m = where[part.name]
                for box in part.boxes:
                    for face in faces(box):
                        self.face(face, m, outward(box, face[0]), source, tint, shines)

    def face(self, face, m, out, source, tint, shines):
        _, u, v, w, h, corner, du, dv = face
        if not w or not h:
            return
        spun = lambda a: tuple(row[0] * a[0] + row[1] * a[1] + row[2] * a[2] for row in m)
        x0, y0, z0 = self.project(placed(m, corner))
        flat = lambda a: tuple(self.scale * sum(p * q for p, q in zip(axis, a)) for axis in (self.right, self.down, self.away))
        a, b = spun(du), spun(dv)
        (ax, ay, az), (bx, by, bz) = flat(a), flat(b)
        det = ax * by - ay * bx
        if abs(det) < 1e-6:
            return
        n = spun(out)
        light = 1 if shines else min(1, 0.4 + 0.6 * sum(max(0, sum(p * q for p, q in zip(l, n))) for l in LIGHTS))
        light = tuple(light * t for t in tint)
        xs, ys = (x0, x0 + ax * w, x0 + bx * h, x0 + ax * w + bx * h), (y0, y0 + ay * w, y0 + by * h, y0 + ay * w + by * h)
        for py in range(max(0, int(min(ys))), min(self.tall, int(max(ys)) + 1)):
            qy = py + 0.5 - y0
            for px in range(max(0, int(min(xs))), min(self.wide, int(max(xs)) + 1)):
                qx = px + 0.5 - x0
                s, t = (qx * by - qy * bx) / det, (qy * ax - qx * ay) / det
                if 0 <= s < w and 0 <= t < h:
                    z, k = z0 + az * s + bz * t, py * self.wide + px
                    if z < self.depth[k] + (0.02 if shines else 0):
                        c = source[u + int(s), v + int(t)]
                        if c[3]:
                            self.depth[k] = z
                            self.pixels[px, py] = int(c[0] * light[0]), int(c[1] * light[1]), int(c[2] * light[2])


METALS = {'iron': (0.94, 0.95, 0.98), 'gold': (1.0, 0.82, 0.36), 'netherite': (0.42, 0.38, 0.40), 'diamond': (0.46, 0.92, 0.88)}


def bounds(mount, where):
    points = [placed(where[part.name], tuple(o + s * k for o, s, k in zip(box.at, box.size, corner))) for part in mount.parts for box in part.boxes
              for corner in ((i, j, k) for i in (0, 1) for j in (0, 1) for k in (0, 1))]
    return [(min(p[i] for p in points), max(p[i] for p in points)) for i in range(3)]


def scene(kind, views, tall=330, pose=None, zoom=None):
    """Pictures of a creature side by side. Each view: yaw, pitch, coat, saddle?, metal or None."""
    mount = loaded(kind)
    where, box = mount.matrices(pose), bounds(loaded(kind), loaded(kind).matrices())
    get = lambda name: Image.open('%s/textures/entity/mount/%s_%s.png' % (ASSETS, kind, name)).convert('RGBA')
    size = max(box[1][1] - box[1][0] + 7, 26)
    scale, shots = zoom or (tall - 36) / size, []
    for yaw, pitch, coat, saddled, metal in views:
        a = math.radians(yaw)
        wide = int((abs(math.cos(a)) * (box[0][1] - box[0][0]) + abs(math.sin(a)) * (box[2][1] - box[2][0])) * scale) + 20
        middle = tuple((lo + hi) / 2 for lo, hi in box)
        shot = Shot(wide, tall, scale, yaw, pitch, (middle[0], 24, middle[2]), tall - 26)
        layers = [('coat', get(coat), (1, 1, 1), False)]
        if saddled:
            layers.append(('saddle', get('saddle'), (1, 1, 1), False))
        if metal:
            layers.append(('armor', get('armor'), METALS[metal], False))
        if os.path.exists('%s/textures/entity/mount/%s_glow.png' % (ASSETS, kind)):
            layers.append(('coat', get('glow'), (1, 1, 1), True))
        for z in (box[2][0], box[2][1]):  # The ground: anything below it would hide this line.
            x, y, _ = shot.project((middle[0], 24, z))
        ImageDraw.Draw(shot.image).line((0, tall - 26, wide, tall - 26), (190, 178, 150))
        shot.draw(mount, layers, where)
        shots.append(shot.image)
    out, x = Image.new('RGB', (sum(s.width for s in shots) + 4 * len(shots), tall), (222, 212, 190)), 0
    for s in shots:
        out.paste(s, (x, 0))
        x += s.width + 4
    return out


def stacked(rows):
    out, y = Image.new('RGB', (max(r.width for r in rows), sum(r.height for r in rows)), (222, 212, 190)), 0
    for r in rows:
        out.paste(r, (0, y))
        y += r.height
    return out


def preview(kinds):
    os.makedirs(PREVIEWS, exist_ok=True)
    rows = []
    for kind in kinds:
        row = scene(kind, [(35, 14, 0, False, None), (90, 6, 0, False, None), (35, 14, 1, False, None), (35, 14, 2, False, None),
                           (35, 14, 0, True, 'iron'), (90, 6, 1, True, 'gold')], 240)
        ImageDraw.Draw(row).text((6, 4), kind, (60, 40, 30))
        rows.append(row)
    for i in range(0, len(rows), 5):
        stacked(rows[i:i + 5]).save('%s/mounts_%d.png' % (PREVIEWS, i // 5 + 1))
    if set(kinds) == set(KINDS):
        stacked(rows).save(PREVIEWS + '/mounts.png')


# =====================================================================================================================
# Checks.

def clashes(mount):
    """Pairs of faces that lie on the same plane, look the same way and overlap: they would flicker."""
    where, planes, out = mount.matrices(), [], []
    for part in mount.parts:
        m = where[part.name]
        for box in part.boxes:
            for name, _, _, w, h, corner, du, dv in faces(box):
                if w and h:
                    n = tuple(sum(row[k] * outward(box, name)[k] for k in range(3)) for row in m)
                    ends = [placed(m, tuple(c + a * i * w + b * j * h for c, a, b in zip(corner, du, dv))) for i, j in ((0, 0), (1, 0), (1, 1), (0, 1))]
                    planes.append((part, box, name, n, ends))
    for i, (part, box, name, n, ends) in enumerate(planes):
        far = sum(a * b for a, b in zip(n, ends[0]))
        for part2, box2, name2, n2, ends2 in planes[i + 1:]:
            if box2 is box or sum(a * b for a, b in zip(n, n2)) < 0.9999 or abs(sum(a * b for a, b in zip(n, ends2[0])) - far) > 0.04:
                continue
            # Both rectangles measured along the edges of the first one.
            hit = True
            for k in (1, 3):
                axis = [b - a for a, b in zip(ends[0], ends[k])]
                size = math.hypot(*axis)
                along = lambda e: [sum((q - o) * a for q, o, a in zip(p, ends[0], axis)) / size for p in e]
                one, two = along(ends), along(ends2)
                if min(max(one), max(two)) - max(min(one), min(two)) < 0.3:
                    hit = False
            if hit:
                out.append((part, box, part2, box2, name))
    return out


def settle(mount):
    """Shrinks or grows a hair the boxes that share a plane with another, until none does."""
    for turn in range(12):
        found = clashes(mount)
        if not found:
            return
        done = set()
        for part, box, part2, box2, _ in found:
            for b in (box, box2):
                if id(b.twin or b) in done:
                    break
            else:
                of, small = min(((part, box), (part2, box2)), key=lambda e: (mount.owner(e[0].name) == 'coat', math.prod(e[1].size)))
                source = small.twin or small
                done.add(id(source))
                source.inflate = round(source.inflate + (-0.06 if mount.owner(of.name) == 'coat' else 0.08) * (1 + turn % 3), 3)
                for other in mount.parts:
                    for b in other.boxes:
                        if b.twin is source:
                            b.inflate = source.inflate


def report(mount):
    where = mount.matrices()
    tops = lambda names: min((bounds_of(mount, where, n)[1][0] for n in names if n in mount.names), default=24)
    feet = [round(max(placed(where[p.name], tuple(o + s * k for o, s, k in zip(b.at, b.size, c)))[1] for b in p.boxes for c in ((0, 1, 0), (1, 1, 0), (0, 1, 1), (1, 1, 1))), 2)
            for p in mount.parts if p.name.startswith(('leg', 'wheel')) and p.boxes]
    box = bounds(mount, where)
    print('%-15s %s boxes %d+%d  seat %s second %s  head top %.1f  whole x %.1f..%.1f z %.1f..%.1f  lowest foot %s  same plane %d' % (
        mount.kind, mount.size, sum(len(p.boxes) for p in mount.parts if mount.owner(p.name) == 'coat'), sum(len(p.boxes) for p in mount.parts if mount.owner(p.name) != 'coat'),
        mount.seat, mount.second, 24 - tops(['head']), *box[0], *box[2], max(feet), len(clashes(mount))))


def bounds_of(mount, where, name):
    points = [placed(where[name], tuple(o + s * k for o, s, k in zip(b.at, b.size, c))) for b in mount.names[name].boxes for c in ((i, j, k) for i in (0, 1) for j in (0, 1) for k in (0, 1))]
    return [(min(p[i] for p in points), max(p[i] for p in points)) for i in range(3)]


def main():
    asked = [a for a in sys.argv[1:] if not a.startswith('-')]
    kinds = asked or list(KINDS)
    for folder in ('mounts', 'textures/entity/mount', 'textures/gui/mount', 'textures/item'):
        os.makedirs('%s/%s' % (ASSETS, folder), exist_ok=True)
    for kind in kinds:
        mount = globals()[kind]()
        settle(mount)
        pack(mount)
        json.dump(written(mount), open('%s/mounts/%s.json' % (ASSETS, kind), 'w'), separators=(',', ':'))
        for name, image in textures(mount).items():
            image.save('%s/textures/entity/mount/%s_%s.png' % (ASSETS, kind, name), optimize=True)
        report(mount)
        if '--check' in sys.argv:
            for part, box, part2, box2, face in clashes(mount):
                print('   ', face, part.name, box.at, box.size, '-', part2.name, box2.at, box2.size)
    if not asked:
        icons()
    if '--preview' in sys.argv:
        preview(kinds)


if __name__ == '__main__':
    main()
