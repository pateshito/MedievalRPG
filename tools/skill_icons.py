"""The icons of the skills: textures/gui/skill/<skill>.png, one of 16 x 16 for each skill of skills.json and ultimates.json.

Each one is a picture on the tile of its class: the colour tells the class and the frame tells the kind (a square with a
bright rim for actives, a round medal for passives, gold with studs for the ultimate). Pictures are grids of letters, each letter
a material that is lit from the upper left by brush.py, and lines with volume (blades, shafts, rays). The skills of the
engineer that show an item of the mod keep it.

The pictures of each class are in skill_pictures.py. Run from the project root: python3 tools/skill_icons.py
It also writes a sheet with all of them, larger and with their names, in build/previews/skill_icons.png.
"""
import json, math, os, sys
from PIL import Image, ImageDraw, ImageFont

import brush

ASSETS = 'src/main/resources/assets/medievalrpg'
DATA = 'src/main/resources/data/medievalrpg/skills'
OUT = ASSETS + '/textures/gui/skill'
CLASSES = {'warrior': (178, 50, 44), 'knight': (84, 116, 172), 'archer': (44, 140, 128), 'ranger': (82, 134, 60), 'assassin': (104, 70, 142),
           'mage': (58, 84, 204), 'sorcerer': (180, 52, 130), 'paladin': (204, 152, 48), 'cleric': (108, 172, 204), 'druid': (126, 112, 50),
           'engineer': (180, 104, 62), 'necromancer': (158, 196, 170), 'plague_alchemist': (176, 204, 28), 'beast_master': (214, 164, 112),
           'colossus': (130, 122, 114), 'rune_guardian': (248, 112, 16), 'moon_dancer': (196, 184, 236), 'totem_shaman': (40, 206, 176),
           'monster_hunter': (112, 28, 58)}
# The letter of each material. In capitals, its highlight. Besides, x is almost black, * white and a comma
# a seam: the shadow of the letter before it.
MATERIALS = {'i': (176, 184, 200), 'g': (232, 178, 60), 'w': (146, 96, 54), 'l': (128, 78, 48), 'r': (204, 48, 44), 'b': (232, 220, 188), 'k': (78, 70, 88),
             'f': (244, 122, 34), 'y': (253, 212, 88), 'e': (146, 210, 244), 'a': (70, 128, 240), 'v': (170, 100, 240), 'n': (92, 172, 66), 'p': (160, 220, 52),
             's': (226, 172, 130), 'm': (116, 82, 168), 'o': (212, 126, 74), 't': (146, 144, 138), 'q': (240, 230, 204), 'u': (116, 82, 50), 'j': (240, 126, 168),
             'z': (92, 216, 208), 'h': (226, 232, 242), 'd': (108, 130, 62)}
TONES = {letter: brush.ramp(color) for letter, color in MATERIALS.items()}
FONT = '/usr/share/fonts/TTF/DejaVuSansCondensed.ttf'
DARK, WHITE = (22, 16, 26), (255, 255, 250)


class Art(brush.Icon):
    tones = TONES

    def flat(self, points, color):
        for p in points:
            if 0 <= p[0] < 16 and 0 <= p[1] < 16:
                self.cells[p] = color, DARK


# ---- what pictures are made of: each of these gives a layer, a function that paints on an empty Art

def rows_of(text, mirror=False):
    rows = text.split()
    width = max(map(len, rows))
    assert all(len(row) == width for row in rows), (text, [len(row) for row in rows])
    return [row + row[::-1].lower() for row in rows] if mirror else rows


def grid(text, dx=0, dy=0, swap='', mirror=False, flip=False, down=False, depth=2, strength=0.62):
    """Letters centred on the tile and moved by dx, dy. swap='ig' paints the iron of it as gold."""
    rows = rows_of(text, mirror)
    if flip:
        rows = [row[::-1] for row in rows]
    if down:
        rows = rows[::-1]
    other = {}
    for a, b in zip(swap[::2], swap[1::2]):
        other[a], other[a.upper()] = b, b.upper()
    left, top = (16 - len(rows[0])) // 2 + dx, (16 - len(rows)) // 2 + dy

    def paint(art):
        zones, lights, seams = {}, [], []
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                c, p = other.get(c, c), (left + x, top + y)
                if c == ',':
                    before = next((b for b in reversed(row[:x]) if b not in ',.x*'), None) or next(b for b in row[x:] if b not in ',.x*')
                    seams.append((p, other.get(before, before).lower()))
                    continue
                if c == 'x' or c == '*':
                    art.flat([p], DARK if c == 'x' else WHITE)
                elif c != '.':
                    zones.setdefault(c.lower(), set()).add(p)
                    if c.isupper():
                        lights.append((p, c.lower()))
        for name, points in zones.items():
            art.relief(points, name, depth, strength)
        for p, name in lights:
            art.set([p], name, 4)
        for p, name in seams:
            art.set([p], name, 1)
    return paint


def half(text, *args, **more):
    """Only the left half of something with two equal sides."""
    return grid(text, *args, mirror=True, **more)


def square(px, py, ax, ay, bx, by):
    """How far along a segment (0 to 1) and how far to its right a point is."""
    ux, uy = bx - ax, by - ay
    size = math.hypot(ux, uy) or 1
    return ((px - ax) * ux + (py - ay) * uy) / size / size, ((px - ax) * -uy + (py - ay) * ux) / size


def beam(a, b, width, name, tip=0, tail=0, level=3):
    """A bar from {a} to {b}: its side towards the light is brighter. {tip} and {tail} are the parts of its length that get narrow."""
    def paint(art):
        ux, uy = b[0] - a[0], b[1] - a[1]
        lit = 1 if -uy + ux < 0 else -1  # Which side looks to the upper left.
        for x in range(16):
            for y in range(16):
                t, off = square(x, y, *a, *b)
                if not -0.02 <= t <= 1.02:
                    continue
                room = width * min(1, (1.02 - t) / tip if tip else 1, (t + 0.02) / tail if tail else 1)
                if abs(off) <= max(room, 0.5 if width >= 0.5 else width):
                    side = -off * lit / max(width, 0.6)
                    art.set([(x, y)], name, level + (1 if side < -0.25 else -1 if side > 0.4 else 0))
    return paint


def path(points, width, name, level=3):
    """A bent line of round section."""
    dense = [(a[0] + (b[0] - a[0]) * i / 24, a[1] + (b[1] - a[1]) * i / 24) for a, b in zip(points, points[1:]) for i in range(25)]

    def paint(art):
        cells = {(x, y) for x in range(16) for y in range(16) if any(math.hypot(x - p, y - q) <= width for p, q in dense)}
        art.relief(cells, name, 2, 0.6, level)
    return paint


def arc(cx, cy, r, start, end, width, name, level=3, thin=False):
    """Part of a ring, in degrees clockwise from the right. With {thin}, it begins as a point."""
    def paint(art):
        for x in range(16):
            for y in range(16):
                far, turn = math.hypot(x - cx, y - cy), (math.degrees(math.atan2(y - cy, x - cx)) - start) % 360
                if turn > end - start or not far:
                    continue
                part = turn / (end - start)
                if abs(far - r) <= (width * max(0.35, min(1, part * 1.6)) if thin else width):
                    lit = (x - cx + y - cy) / far * (1 if far > r else -1)
                    art.set([(x, y)], name, level + (lit < -0.5) - (lit > 0.6) if width > 0.6 else level + (thin and part > 0.7) - (thin and part < 0.3))
    return paint


def ball(cx, cy, r, name, shine=True):
    def paint(art):
        art.relief({(x, y) for x in range(16) for y in range(16) if math.hypot(x - cx, y - cy) <= r}, name, 4, 0.6)
        if shine:
            art.flat([(round(cx - r * 0.42), round(cy - r * 0.42))], WHITE)
    return paint


def disk(cx, cy, r, name, level=3):
    """A round plate, flat but for its rim."""
    def paint(art):
        for x in range(16):
            for y in range(16):
                far, lean = math.hypot(x - cx, y - cy), x + y - cx - cy
                if far <= r:
                    art.set([(x, y)], name, level + (far > r - 1.2) * ((lean < -r * 0.6) - (lean > r * 0.6)))
    return paint


def star(cx, cy, out, in_, count, name, turn=0.0):
    """A burst with {count} points, lit in the middle."""
    def paint(art):
        for x in range(16):
            for y in range(16):
                far = math.hypot(x - cx, y - cy)
                part = (math.atan2(y - cy, x - cx) / (2 * math.pi) * count + turn) % 1
                if far <= in_ + (out - in_) * abs(part * 2 - 1):
                    art.set([(x, y)], name, 4 if far < in_ * 0.7 else 3 if far < (in_ + out) / 2 else 2)
    return paint


def group(*layers):
    """Several things in one layer: no outline between them."""
    def paint(art):
        for layer in layers:
            layer(art)
    return paint


def comet(tail, head, r, name, core, wide=0.9):
    """A ball of something with its trail."""
    def paint(art):
        far = math.hypot(head[0] - tail[0], head[1] - tail[1])
        ux, uy = (head[0] - tail[0]) / far, (head[1] - tail[1]) / far
        outer, inner = set(), set()
        for x in range(16):
            for y in range(16):
                t, off = square(x, y, *tail, *head)
                round_ = math.hypot(x - head[0], y - head[1])
                wave = 0.55 * math.sin(t * far * 1.9 + (2 if off > 0 else 0))
                if round_ <= r or 0 <= t <= 1 and abs(off) <= r * wide * t + wave * (t < 0.85):
                    outer.add((x, y))
                if round_ <= r * 0.62 or 0.3 <= t <= 1 and abs(off) <= r * 0.6 * (t - 0.25):
                    inner.add((x, y))
        art.relief(outer, name, 2, 0.6)
        art.set(inner, core, 4)
        art.set({p for p in inner if math.hypot(p[0] - head[0], p[1] - head[1]) > r * 0.62}, core, 3)
        art.flat([(round(head[0] + ux * 0.3), round(head[1] + uy * 0.3)), (round(head[0] - 0.4), round(head[1] - 0.4))], WHITE)
    return paint


def net(cx, cy, r, name, step=4):
    """Cords crossed in diagonal, inside a circle."""
    return lambda art: art.set({(x, y) for x in range(16) for y in range(16) if math.hypot(x - cx, y - cy) <= r and ((x + y) % step == 0 or (x - y) % step == 0)}, name, 3)


def blob(points, name, level=None):
    """Loose pixels, with volume if no tone is said."""
    return lambda art: art.relief(points, name, 2, 0.6) if level is None else art.set(points, name, level)


def white(*points):
    return lambda art: art.flat(points, WHITE)


def marks(text, x, y):
    """Details on the layer behind, without an outline: letters from the corner {x}, {y}, the capitals brighter."""
    def paint(art):
        for j, row in enumerate(text.split()):
            for i, c in enumerate(row):
                if c in 'x*':
                    art.cells[x + i, y + j] = DARK if c == 'x' else WHITE, None
                elif c != '.':
                    art.set([(x + i, y + j)], c.lower(), 4 if c.isupper() else 3, False)
    return paint


def bone(a, b, width=0.9, knob=1.3, name='b'):
    """A shaft with two knobs at each end."""
    size = math.hypot(b[0] - a[0], b[1] - a[1])
    nx, ny = -(b[1] - a[1]) / size * knob, (b[0] - a[0]) / size * knob
    return group(beam(a, b, width, name), *[ball(p[0] + nx * s, p[1] + ny * s, knob, name, False) for p in (a, b) for s in (-0.95, 0.95)])


def rays(cx, cy, near, far, count, name, turn=0.0, level=4, second=0):
    """Rays around a point; every other one is {second} shorter."""
    def paint(art):
        for i in range(count):
            a = 2 * math.pi * (i + turn) / count
            end = far - (second if i % 2 else 0)
            for k in range(int((end - near) * 4) + 1):
                r = near + k / 4
                art.set([(round(cx + math.cos(a) * r), round(cy + math.sin(a) * r))], name, level - (r > near + (end - near) * 0.6))
    return paint


def spark(x, y, name='y', size=1):
    """A glint of four points."""
    def paint(art):
        for r in range(1, size + 1):
            art.set([(x + r, y), (x - r, y), (x, y + r), (x, y - r)], name, 4 if r < size or size == 1 else 3)
        art.flat([(x, y)], WHITE)
    return paint


def plus(x, y, name='n'):
    return blob({(x, y), (x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)}, name, 4)


def speed(*lines, name='h'):
    """Lines behind something that moves: x, y, length."""
    def paint(art):
        for x, y, size in lines:
            for i in range(size):
                art.set([(x + i, y)], name, 2 + (i * 3 > size) + (i * 3 > size * 2))
    return paint


def cracks(y=13, name='t'):
    """Ground that breaks open."""
    def paint(art):
        for x in range(1, 15):
            art.set([(x, y), (x, y + 1)], name, 3 if (x * 5) % 7 > 2 else 2)
        art.flat([(7, y), (8, y + 1), (4, y), (3, y + 1), (11, y), (12, y + 1)], DARK)
    return paint


def zigzag(points, name='y', width=0.8):
    """Lightning: a bright core and an edge of its colour."""
    def paint(art):
        path(points, width, name, 3)(art)
        for a, b in zip(points, points[1:]):
            for i in range(25):
                p = round(a[0] + (b[0] - a[0]) * i / 24), round(a[1] + (b[1] - a[1]) * i / 24)
                if p in art.cells and i % 2 == 0:
                    art.set([p], name, 4)
    return paint


def sword(hilt, tip, width=1.1, blade='i', guard='g', grip='l', wide=2.4, share=0.3):
    """From the pommel to the point."""
    at = lambda t: (hilt[0] + (tip[0] - hilt[0]) * t, hilt[1] + (tip[1] - hilt[1]) * t)
    size = math.hypot(tip[0] - hilt[0], tip[1] - hilt[1])
    nx, ny = -(tip[1] - hilt[1]) / size * wide, (tip[0] - hilt[0]) / size * wide

    def paint(art):
        beam(at(share), tip, width, blade, tip=0.3)(art)
        beam(hilt, at(share), 0.7, grip)(art)
        c = at(share)
        beam((c[0] - nx, c[1] - ny), (c[0] + nx, c[1] + ny), 0.62, guard)(art)
        art.set([(round(hilt[0]), round(hilt[1]))], guard, 4)
    return paint


def arrow(tail, tip, head='i', feather='r', shaft='w', big=2.2):
    size = math.hypot(tip[0] - tail[0], tip[1] - tail[1])
    ux, uy = (tip[0] - tail[0]) / size, (tip[1] - tail[1]) / size

    def paint(art):
        beam(tail, tip, 0.5, shaft)(art)
        for x in range(16):
            for y in range(16):
                along, off = (tip[0] - x) * ux + (tip[1] - y) * uy, (x - tip[0]) * -uy + (y - tip[1]) * ux
                if -0.4 <= along <= big + 0.3 and abs(off) <= along * 0.72 + 0.35:
                    art.set([(x, y)], head, 4 if off * (1 if ux - uy > 0 else -1) < 0 else 3 if abs(off) < 0.5 else 2)
                back = size - along
                if -0.3 <= back <= 2.6 and 0.5 < abs(off) <= 1.55 and size > 5:
                    art.set([(x, y)], feather, 4 if off < 0 else 3)
    return paint


# ---- the tile of each class

def tile(color, kind):
    """The background and the frame."""
    out, tones = Image.new('RGBA', (16, 16)), brush.ramp(color)
    mix = lambda a, b, t: tuple(int(p + (q - p) * t) for p, q in zip(a, b))
    gold = TONES['g']
    for x in range(16):
        for y in range(16):
            corner = min(x, 15 - x) + min(y, 15 - y)
            edge = min(x, 15 - x, y, 15 - y)
            if kind == 'passive':
                far = math.hypot(x - 7.5, y - 7.5)
                if far > 8.35:
                    continue
                if far > 7.35:
                    c = tones[0]
                elif far > 6.4:
                    lean = x + y - 15
                    c = mix(tones[3 if lean < -4 else 2 if lean < 5 else 1], (120, 112, 110), 0.35)
                else:
                    c = mix(mix(tones[1], (58, 50, 54), 0.55), tones[0], 0.15 + far / 16)
            else:
                if corner == 0:
                    continue
                if edge == 0:
                    c = tones[0] if kind == 'active' else gold[0]
                    if kind == 'active':
                        c = tones[4 if (x == 0 or y == 0) and corner > 1 and x + y < 13 else 3 if x == 0 or y == 0 else 2]
                    else:
                        c = gold[4 if (x == 0 or y == 0) and x + y < 14 else 3 if x == 0 or y == 0 else 2]
                elif kind == 'ultimate' and corner == 2:
                    c = tones[4] if x + y < 16 else tones[3]
                else:
                    far = math.hypot(x - 7.5, y - 7.5) / 9
                    c = mix(tones[1], tones[0], min(1, 0.1 + far * 0.9))
                    if kind == 'ultimate' and int((math.atan2(y - 7.5, x - 7.5) / math.pi + 1) * 8 + 0.5) % 2:
                        c = mix(c, tones[3], 0.3)
            out.putpixel((x, y), tuple(c) + (255,))
    return out


def compose(color, kind, layers):
    """Each layer is cut out from the one behind with its outline."""
    out = tile(color, kind)
    Art.tones = dict(TONES, c=brush.ramp(tuple(min(255, int(c * 1.15)) for c in color)))
    inside = range(1, 15)
    for layer in layers:
        art = Art()
        layer(art)
        for (x, y), (_, dark) in art.cells.items():
            for a, b in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if dark and (a, b) not in art.cells and a in inside and b in inside:
                    out.putpixel((a, b), tuple(dark) + (255,))
        for (x, y), (c, _) in art.cells.items():
            out.putpixel((x, y), tuple(c) + (255,))
    return out


def borrowed(color, kind, item):
    """An item of the mod on the tile."""
    out = tile(color, kind)
    out.alpha_composite(Image.open('%s/textures/item/%s.png' % (ASSETS, item)).convert('RGBA'))
    return out


def skills():
    for file in ('skills', 'ultimates'):
        for skill in json.load(open('%s/%s.json' % (DATA, file)))['skills']:
            kind = 'ultimate' if file == 'ultimates' else skill['kind']
            yield skill['id'].split(':')[1], skill['class'].split(':')[1], kind, skill['icon']


def sheet(made, only=None):
    names = json.load(open(ASSETS + '/lang/es_es.json'))
    groups = {}
    for name, of, kind, _ in skills():
        if not only or of in only:
            groups.setdefault(of, []).append((name, kind))
    wide, tall, columns = 116, 122, 11
    # Only for the sheet; any font with accents will do.
    font = ImageFont.truetype(FONT, 10)
    page = Image.new('RGB', (columns * wide + 16, sum(24 + -(-len(v) // columns) * tall for v in groups.values()) + 8), (222, 202, 160))
    draw, y = ImageDraw.Draw(page), 6
    for of, list_ in groups.items():
        draw.text((10, y), names.get('class.medievalrpg.' + of, of).upper(), (120, 30, 24), ImageFont.truetype(FONT, 14))
        y += 24
        for i, (name, kind) in enumerate(sorted(list_, key=lambda e: ('active', 'passive', 'ultimate').index(e[1]))):
            big = made[name].resize((96, 96), Image.NEAREST)
            at = 10 + i % columns * wide, y + i // columns * tall
            page.paste(big, at, big)
            page.paste(made[name], (at[0] + 97, at[1]), made[name])
            draw.text((at[0], at[1] + 98), names.get('skill.medievalrpg.' + name, name)[:21], (50, 34, 24), font)
        y += -(-len(list_) // columns) * tall
    return page


def main():
    import skill_pictures
    os.makedirs(OUT, exist_ok=True)
    made, missing = {}, []
    for name, of, kind, icon in skills():
        if icon.startswith('medievalrpg:'):
            made[name] = borrowed(CLASSES[of], kind, icon.split(':')[1])
        elif name in skill_pictures.ALL:
            made[name] = compose(CLASSES[of], kind, skill_pictures.ALL[name])
        else:
            missing.append(name)
    assert not missing, 'without a picture: ' + ', '.join(missing)
    unknown = set(skill_pictures.ALL) - set(made)
    assert not unknown, 'pictures of no skill: ' + ', '.join(sorted(unknown))
    seen = {}
    for name, image in made.items():
        twin = seen.setdefault(image.tobytes(), name)
        assert twin == name, '%s is the same as %s' % (name, twin)
        image.save('%s/%s.png' % (OUT, name))
    for file in os.listdir(OUT):
        if file[:-4] not in made:
            os.remove('%s/%s' % (OUT, file))
    os.makedirs('build/previews', exist_ok=True)
    sheet(made).save('build/previews/skill_icons.png')
    if len(sys.argv) > 1:
        sheet(made, sys.argv[2:]).save(sys.argv[1])
    print(len(made), 'icons')


if __name__ == '__main__':
    main()
