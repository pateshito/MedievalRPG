"""The pictures of the story of the fifth founder: her pages and her quill, those who are crossed out and the blots.

It writes the icons of the four items of the story and their models, the two pictures of the blots (the ink that covers a
body of any race, and the red stroke over the face), the small book of the quest tracker.
The people of the story, the Corrector and the chronicler, are in tools/armor_looks.py, tools/lord_art.py and
tools/stronghold_loot.py; here they are only drawn, dressed as the game dresses them.

Run from the project root: python3 tools/story_art.py. A sheet with everything larger goes to build/previews/story_icons.png;
with --figures, the people go to build/previews/story_figures.png; with --check it looks for faces on the same plane.
"""
import json, math, os, random, re, sys, zlib
from PIL import Image, ImageDraw, ImageFont

import skill_icons
from lord_art import model, rgb, toned
from royal_art import ASSETS, picture
from skill_icons import beam

RED = (200, 32, 42)
PREVIEWS, BACK = 'build/previews', (150, 152, 148)


# The people --------------------------------------------------------------------------------------------------------------

# What the game hides of the clothes under a look that does not keep them (client/model/RaceModel.java).
UNDER = {'head': 'headband|feather|circlet|horn|mohawk|topknot|bun|bangs|curl|ponytail|crest', 'chest': 'pauldron|spike|collar|cowl|mantle|shoulder|guard|brooch|pouch|bodice',
         'legs': 'tabard|tasset|skirt|apron', 'feet': '^$'}
LIMBS = {'arm': 'arm', 'fore': 'arm', 'leg': 'leg', 'shin': 'leg', 'foot': 'leg'}


def written_looks():
    return json.load(open(ASSETS + '/armor_looks.json'))


def painted(data, kind, cloth):
    """The same as ArmorLooks.texture."""
    metal, trim, leather, gem = (rgb(c) for c in data['palettes'][kind])
    colours = (metal, trim, cloth, leather, gem, (216, 205, 176))
    out = Image.open('%s/textures/entity/looks/%s.png' % (ASSETS, kind)).convert('RGBA')
    out.putdata([toned(colours[g // 40], r / 255) + (255,) if a else (0, 0, 0, 0) for r, g, b, a in out.get_flattened_data()])
    return out


def worn(data, job, kind, body):
    """The boxes of a look on a body, as ArmorLooks.fit makes them: (slot, chain of pivots, corner, size, texels, uv, reflected)."""
    import race_models
    size = dict(head=body.boxes[0:3], body=body.boxes[3:6], arm=body.boxes[6:9], leg=body.boxes[9:12])
    links = race_models.chains(body.bones)
    pivot = {bone.name: bone.pivot for bone in body.bones}
    out = []
    for slot in ('head', 'chest', 'legs', 'feet'):
        for box in data['looks'][job][slot]['boxes'] + data['ornaments'].get(kind, {}).get(slot, []):
            limb = LIMBS.get(box['bone'])
            for left in (False, True) if limb and 'side' not in box else (box.get('side') == 'left',):
                w, h, d = size[limb or box['bone']]
                across, deep = (4 if limb else 8), (8 if box['bone'] == 'head' else 4)
                offset, name = [0, 0, 0], box['bone']
                if limb:
                    name = '%s_%s' % ('left' if left else 'right', limb)
                    if limb == 'arm':
                        offset = [(1 if left else -1) * (w / 2 - 1), -2, 0]
                    if box['bone'] in ('fore', 'shin', 'foot'):
                        name = '%s_%s' % ('left' if left else 'right', 'elbow' if limb == 'arm' else 'knee')
                        offset = [a - b for a, b in zip(offset, pivot[name])]

                def place(axis, at):
                    person, race = ((-across / 2, across / 2), (-w / 2, w / 2)) if axis == 0 else ((-deep / 2, deep / 2), (-d / 2, d / 2)) if axis == 2 else \
                        ((-8, 0), (-h, 0)) if box['bone'] == 'head' else ((0, 12), (0, h)) if limb else ((0, 12, 24), (0, h, h + size['leg'][1]))
                    if at <= person[0]:
                        return race[0] + at - person[0]
                    for a, b, c, e in zip(person, person[1:], race, race[1:]):
                        if at <= b:
                            return c + (at - a) / (b - a) * (e - c)
                    return race[-1] + at - person[-1]

                at, long_ = box['box'][:3], box['box'][3:]
                chain = links[name]
                if 'turn' in box:
                    grown, side = (w / across + d / deep) / 2, -1 if left else 1
                    lo, hi = [a * grown for a in at], [(a + b) * grown for a, b in zip(at, long_)]
                    spot = [place(axis, box['at'][axis]) for axis in range(3)]
                    chain = chain + [((side * spot[0] + offset[0], spot[1] + offset[1], spot[2] + offset[2]),
                                      (math.radians(box['turn'][0]), side * math.radians(box['turn'][1]), side * math.radians(box['turn'][2])))]
                    offset = [0, 0, 0]
                else:
                    lo, hi = [place(axis, at[axis]) for axis in range(3)], [place(axis, at[axis] + long_[axis]) for axis in range(3)]
                if left:
                    lo[0], hi[0] = -hi[0], -lo[0]
                out.append((slot, chain, [a + b for a, b in zip(lo, offset)], [b - a for a, b in zip(lo, hi)], box['size'], box['uv'], left))
    return out


def quads(chain, corner, size, texels, uv, reflected=False):
    """The faces of a box in the space of the model: name, corner, the two edges and the rectangle of the picture."""
    import brush, race_models
    (x0, y0, z0), (x1, y1, z1) = corner, [a + b for a, b in zip(corner, size)]
    ends = {'front': ((x0, y0, z0), (x1, y0, z0), (x0, y1, z0)), 'back': ((x1, y0, z1), (x0, y0, z1), (x1, y1, z1)), 'right': ((x0, y0, z1), (x0, y0, z0), (x0, y1, z1)),
            'left': ((x1, y0, z0), (x1, y0, z1), (x1, y1, z0)), 'top': ((x0, y0, z1), (x1, y0, z1), (x0, y0, z0)), 'bottom': ((x0, y1, z1), (x1, y1, z1), (x0, y1, z0))}
    other = {'right': 'left', 'left': 'right'} if reflected else {}
    for name, u, v, w, h in brush.faces(*uv, *texels):
        o, a, b = (race_models.to_model(p, chain) for p in ends[other.get(name, name)])
        yield name, o, [q - p for p, q in zip(o, a)], [q - p for p, q in zip(o, b)], (u, v, w, h, reflected)


class Stage:
    """An orthographic picture with a depth for each pixel, lit as race_models.render does."""

    def __init__(self, wide, tall, scale, yaw, pitch=-8, floor=24, back=BACK):
        self.image = Image.new('RGB', (wide, tall), back)
        self.wide, self.tall, self.scale, self.yaw, self.pitch, self.floor = wide, tall, scale, math.radians(yaw), math.radians(pitch), floor
        self.depth = [1e9] * (wide * tall)

    def seen(self, v):
        import race_models
        return race_models.rot(race_models.rot(v, 0, self.yaw, 0), self.pitch, 0, 0)

    def draw(self, faces, source):
        pixels, texture, scale = self.image.load(), source.load(), self.scale
        for _, corner, along, down, (u, v, w, h, reflected) in faces:
            o, a, b = self.seen(corner), self.seen(along), self.seen(down)
            n = [along[1] * down[2] - along[2] * down[1], along[2] * down[0] - along[0] * down[2], along[0] * down[1] - along[1] * down[0]]
            size = math.sqrt(sum(c * c for c in n)) or 1
            n = [-c / size for c in n]
            if -self.seen(n)[2] < 0:
                n = [-c for c in n]
            light = .74 + .34 * max(0, sum(p * q for p, q in zip(self.seen(n), (-.35, -.75, -.55))))
            ox, oy = self.wide / 2 + o[0] * scale, self.tall - 4 * scale - (self.floor - o[1]) * scale
            ax, ay, bx, by = a[0] * scale, a[1] * scale, b[0] * scale, b[1] * scale
            det = ax * by - ay * bx
            if abs(det) < 1e-6:
                continue
            xs, ys = (ox, ox + ax, ox + bx, ox + ax + bx), (oy, oy + ay, oy + by, oy + ay + by)
            for py in range(max(0, int(min(ys))), min(self.tall, int(max(ys)) + 1)):
                for px in range(max(0, int(min(xs))), min(self.wide, int(max(xs)) + 1)):
                    qx, qy = px + .5 - ox, py + .5 - oy
                    s, t = (qx * by - qy * bx) / det, (ax * qy - ay * qx) / det
                    if 0 <= s < 1 and 0 <= t < 1:
                        z, k = o[2] + s * a[2] + t * b[2], py * self.wide + px
                        if z < self.depth[k]:
                            c = texture[u + min(w - 1, int((1 - s if reflected else s) * w)), v + min(h - 1, int(t * h))]
                            if c[3] > 25:
                                self.depth[k] = z
                                pixels[px, py] = tuple(min(255, int(q * light)) for q in c[:3])


class Person:
    """Somebody of a race in the clothes of a class, with a look over them. {choices} of their appearance, as race_models has them."""

    def __init__(self, race, sex, clothes, job=None, kind=None, cloth=(90, 42, 122), dyes=None, **choices):
        import race_models as races
        self.body = body = races.build(race, sex)
        look = races.default_look(body, race, sex)
        look['colours'].update(dyes or {})
        for name, value in choices.items():
            look[name] = body.names[name].index(value) if isinstance(value, str) else value
        look['outfit'] = body.names['outfit'].index(clothes)
        custom, colours = races.custom_keys(race), races.look_palette(race, sex, races.default_look(body, race, sex))
        base = races.paint(body, colours, zlib.crc32(body.key.encode()) & 0xffff, custom)
        self.skin = races.compose(body, *base, *races.face_atlas(body, colours, custom), look)
        hidden, links = body.hidden(look), races.chains(body.bones)
        data, self.over, self.boxes = written_looks(), None, []
        if job:
            for slot, words in UNDER.items():
                if not data['looks'][job][slot]['keeps']:
                    hidden |= {b.name for b in body.bones if re.search(words, b.name) and (slot != 'head' or b.parent == 'head') and (slot == 'head' or b.name[0] == 'o')}
            if not data['looks'][job]['head']['keeps']:
                hidden |= {b.name for b in body.bones if b.name[0] == 'o' and b.parent == 'head'}
            self.over, self.boxes = painted(data, kind, cloth), worn(data, job, kind, body)
        self.under = [q for bone in body.bones if bone.name not in hidden for b in bone.boxes
                      for q in quads(links[bone.name], [c - b.inflate for c in (b.x, b.y, b.z)], [c + 2 * b.inflate for c in (b.w, b.h, b.d)], (b.w, b.h, b.d), (b.u, b.v))]

    def shot(self, yaw, scale=9, wide=40, tall=56, pitch=-8):
        stage = Stage(wide * scale, tall * scale, scale, yaw, pitch)
        stage.draw(self.under, self.skin)
        for _, *box in self.boxes:
            stage.draw(quads(*box), self.over)
        return stage.image

    def clashes(self):
        """Pairs of faces of the look that lie on the same plane, look the same way and overlap: they would flicker."""
        planes, out = [], []
        for i, (slot, *box) in enumerate(self.boxes):
            planes += [(i, slot, name, o, a, b) for name, o, a, b, _ in quads(*box)]
        unit = lambda n: [c / (math.sqrt(sum(d * d for d in n)) or 1) for c in n]
        cross = lambda a, b: unit([a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]])
        dot = lambda a, b: sum(p * q for p, q in zip(a, b))
        planes = [(*p, cross(p[4], p[5]) if p[2] else None) for p in planes]
        for k, (i, slot, name, o, a, b, n) in enumerate(planes):
            for j, slot2, name2, o2, a2, b2, n2 in planes[k + 1:]:
                if i == j or abs(dot(n, n2)) < .9999 or (dot(n, n2) < 0) or abs(dot(n, o2) - dot(n, o)) > .02:
                    continue
                hit = True
                for edge in (a, b):
                    axis = unit(edge)
                    one = [0, dot(edge, axis)]
                    two = [dot([q - p for p, q in zip(o, c)], axis) for c in (o2, [p + q for p, q in zip(o2, a2)], [p + q for p, q in zip(o2, b2)], [p + q + r for p, q, r in zip(o2, a2, b2)])]
                    hit = hit and min(one[1], max(two)) - max(0, min(two)) > .3
                if hit:
                    out.append((slot, name, [round(c, 2) for c in self.boxes[i][2]], self.boxes[i][4], slot2, name2, [round(c, 2) for c in self.boxes[j][2]], self.boxes[j][4]))
        return out


def corrector():
    return Person('human', 'male', 'sorcerer', 'corrector', 'corrector', dyes={'cloth': (33, 28, 30), 'cloth2': (150, 26, 34), 'hair': (60, 56, 62), 'skin': (222, 196, 178)}, style='short')


def chronicler():
    return Person('human', 'female', 'warrior', 'chronicler', 'chronicler', dyes={'cloth': (126, 92, 58), 'cloth2': (92, 78, 66), 'hair': (150, 92, 50)}, style='shoulder', mouth=3)


def row(shots, back=BACK):
    page = Image.new('RGB', (sum(s.width for s in shots), max(s.height for s in shots)), back)
    x = 0
    for shot in shots:
        page.paste(shot, (x, page.height - shot.height))
        x += shot.width
    return page


# The items ---------------------------------------------------------------------------------------------------------------

PAGE = """
................
...QQQQQQQQ.q...
...Qqqqqqqqqqq..
...Qqlllllqlqq..
...Qqqqqqqqqqq..
...Qqllqllllqq..
..QQqqqqqqqqq...
..Qqqqqqqqqqqq..
..Qqqlxlllxqqq..
..Qqqqqqqqqqqq..
...qqqqqqqqqq...
...Qqlllqllqqq..
...Qqqqqqqqqqq..
...Qqllllqqqq...
....qqq.qq.q....
................"""
CROWN = """
................
................
.g......g.......
.Gg....Gg.......
.Gg...Ggg.......
.Ggg..Ggg.......
.GggggGgg.......
.Gggrgggg.......
.Gggggggg.......
.GGGGGGG........
.grggagggg......
.ggggggggg......
.gggggggg.......
................
................
................"""
BOTTLE = """
................
......uUu.......
......uUu.......
.....eeeee......
......EHe.......
.....EHHhe......
....EHHhhhe.....
...EHHhhhhhe....
...Ehqqqqqqe....
...Hqlllqq*h....
...Hqqqqq**h....
...Hqll***hh....
...Ehqq*hhhe....
....ehhhhhe.....
.....eeeee......
................"""


def solid(text):
    """Rows of letters as they are: each is a pixel, lit as grid says."""
    return skill_icons.grid(text.strip(), depth=2, strength=.5)


def halo(points, color, much):
    """Light around some pixels, under everything else."""
    def paint(image):
        out = Image.new('RGBA', image.size)
        for x in range(16):
            for y in range(16):
                far = min(math.hypot(x - a, y - b) for a, b in points)
                if image.getpixel((x, y))[3] == 0 and far < 2.3:
                    out.putpixel((x, y), color + (int(much * (1 - far / 2.6)),))
        out.alpha_composite(image)
        return out
    return paint


def feather():
    """A long white feather, a little bent, that turns blue at its tip and along the side away from the light."""
    def paint(art):
        for x in range(16):
            for y in range(16):
                along, off = skill_icons.square(x, y, 2.6, 12.4, 15, 0)
                off += 1.3 * math.sin(along * math.pi)
                half = 2.9 * math.sin(math.pi * min(1, .12 + along * .9)) ** .6 if 0 <= along <= 1.02 else 0
                if abs(off) > half or not half or abs(off) > half - 1 and round(along * 17) in (4, 8, 11):  # The barbs open.
                    continue
                if abs(off) < .5:
                    art.set([(x, y)], 'e', 2)
                elif along > .74 or off > half - 1:
                    art.set([(x, y)], 'a', 4 if off < 0 else 3)
                else:
                    art.set([(x, y)], 'h', 4 if off < 0 else 3)
    return paint


# The broken edge of the half crown, from top to bottom.
EDGE = [(9, 4), (8, 5), (9, 6), (10, 7), (9, 8), (8, 9), (10, 10), (11, 11), (9, 12)]


def items():
    page = picture([solid(PAGE)])
    for x, y in ((2, 9), (3, 9), (4, 9), (5, 8), (6, 8), (7, 8), (8, 7), (9, 7), (10, 7), (11, 7), (12, 6), (13, 6)):
        page.putpixel((x, y), RED + (255,))
    for x, y in ((5, 9), (6, 9), (9, 8), (10, 8)):
        page.putpixel((x, y), (140, 20, 30, 255))
    quill = picture([feather(), beam((0.6, 14.4), (3.4, 11.6), .5, 'g', level=4)])
    for (x, y), c in {(1, 13): (255, 255, 250), (0, 12): (255, 226, 120), (3, 14): (255, 214, 90), (1, 11): (255, 226, 120), (2, 15): (255, 226, 120), (4, 15): (255, 236, 170)}.items():
        quill.putpixel((x, y), c + (255,))
    crown = picture([solid(CROWN)])
    for i, p in enumerate(EDGE):
        crown.putpixel(p, ((255, 246, 200), (255, 214, 110))[i % 2] + (255,))
    crown = halo(EDGE, (255, 226, 130), 190)(crown)
    ink = picture([solid(BOTTLE)])
    return {'lost_page': page, 'chronicle_quill': quill, 'half_crown': crown, 'blank_ink': ink}


# The blots ---------------------------------------------------------------------------------------------------------------

def smooth(seed, wide, tall, cell):
    """Soft noise from 0 to 1 that meets itself at the edges."""
    rng = random.Random(seed)
    across, down = wide // cell, tall // cell
    knots = [[rng.random() for _ in range(across)] for _ in range(down)]
    ease = lambda t: t * t * (3 - 2 * t)

    def at(x, y):
        i, j, a, b = int(x // cell), int(y // cell), ease(x % cell / cell), ease(y % cell / cell)
        k = lambda p, q: knots[q % down][p % across]
        return (k(i, j) * (1 - a) + k(i + 1, j) * a) * (1 - b) + (k(i, j + 1) * (1 - a) + k(i + 1, j + 1) * a) * b
    return at


def scribble(rng, wide):
    """A line of handwriting: the pixels of its letters, three high, in words."""
    x, out = 0, []
    while x < wide:
        for _ in range(rng.randint(2, 6)):
            shape = rng.choice((((0, 1), (0, 2), (1, 2)), ((0, 0), (0, 1), (0, 2)), ((0, 2), (1, 1)), ((0, 1), (1, 1), (1, 2)), ((0, 2), (0, 1), (1, 0)), ((0, 1), (0, 2), (0, 3))))
            out += [(x + a, b) for a, b in shape]
            x += 2
        x += 2
    return out


def blot():
    """Ink that never dries, over all of a body. Any part of it may fall anywhere on it, so nothing in it has a place."""
    size, rng = 256, random.Random(5)
    broad, fine, wet = smooth(1, size, size, 16), smooth(2, size, size, 4), smooth(3, size, size, 8)
    light = [[.30 * broad(x, y) + .22 * fine(x, y) for x in range(size)] for y in range(size)]
    for x in range(size):  # The sheen lies on the upper edge of what is thicker.
        for y in range(size):
            slope = wet(x, y + 1) - wet(x - 1, y - 1)
            if slope > .12:
                light[y][x] += (slope - .12) * 4.6
    for _ in range(330):  # Drops that run down, with a bright head.
        x, y, long_ = rng.randrange(size), rng.randrange(size), rng.randint(3, 9)
        for i in range(long_):
            light[(y + i) % size][x] = .5 * i / long_ + .05
        light[(y + long_) % size][x] = .95
        light[(y + long_ + 1) % size][x] = .0
    out = Image.new('RGBA', (size, size))
    for y in range(size):
        for x in range(size):
            t = min(1, light[y][x])
            out.putpixel((x, y), tuple(round(a + (b - a) * t) for a, b in zip((11, 9, 15), (92, 90, 116))) + (255,))
    for line in range(3, size, 11):  # What was written of them, still to be read here and there.
        start = rng.randrange(12)
        for x, y in scribble(rng, size - start - 14):
            if fine(x // 2, line) + broad(x, line) > 1.0:
                at = ((x + start) % size, (line + y) % size)
                out.putpixel(at, tuple(min(255, c + a) for c, a in zip(out.getpixel(at)[:3], (38, 36, 36))) + (255,))
    for _ in range(260):  # Flecks of the paper under it.
        x, y = rng.randrange(size), rng.randrange(size)
        out.putpixel((x, y), (122, 116, 116, 255))
        if rng.random() < .4:
            out.putpixel(((x + 1) % size, y), (74, 70, 80, 255))
    return out


def strike():
    """Two strokes of a pen in a hurry, one over the other."""
    out, rng = Image.new('RGBA', (32, 16)), random.Random(11)
    for start, end, wave, width in (((1, 6.4), (30.5, 3.4), .5, 1.7), ((3, 12.6), (29, 8.6), 2.2, 1.45)):
        for x in range(32):
            t = (x - start[0]) / (end[0] - start[0])
            if not 0 <= t <= 1:
                continue
            middle = start[1] + (end[1] - start[1]) * t + .55 * math.sin(t * 7 + wave)
            half = width * (.55 + .6 * math.sin(math.pi * min(1, t * 1.15 + .12))) + rng.uniform(-.25, .25)
            for y in range(16):
                far = abs(y - middle)
                dry = t > .62 and (x * 3 + y * 7) % 5 == 0 and rng.random() < .75  # The pen runs dry at the end.
                if far <= half and not dry:
                    tone = 1.14 if y < middle - half * .3 else .72 if y > middle + half * .45 else .96
                    out.putpixel((x, y), tuple(min(255, round(c * tone * rng.uniform(.95, 1.05))) for c in RED) + (255,))
    for x, y in ((6, 9), (13, 14), (20, 7), (26, 12), (30, 6)):
        out.putpixel((x, y), (150, 22, 32, 255))
    return out


# The interface -------------------------------------------------------------------------------------------------------------

BOOK = """
................
................
.lllllll.llllll.
lQQQQQQqlqQrrQQl
lQqqqqqqlqqrrqql
lQtttqqqlqtrrtql
lQqqqqqqlqqrrqql
lQttttqqlqtrrqql
lQqqqqqqlqqrrqql
lQtttqqqlqtrrtql
lQqqqqqqlqqrrqql
lQqqqqqqlqqrrqql
llllllllLlrRrlll
...........r.r..
................
................"""


def icons_sheet(icons, book, strike_, blot_):
    page = Image.new('RGB', (1240, 900), (222, 202, 160))
    draw, font = ImageDraw.Draw(page), ImageFont.truetype(skill_icons.FONT, 13)

    def put(image, name, x, y, scale):
        big = image.convert('RGBA').resize((image.width * scale, image.height * scale), Image.NEAREST)
        page.paste(big, (x, y), big)
        draw.text((x, y + big.height + 4), name, (50, 34, 24), font)

    red = Image.open(ASSETS + '/textures/item/red_quill.png')
    for i, (name, image) in enumerate([*icons.items(), ('red_quill', red), ('story (gui)', book)]):
        put(image, name, 12 + i * 204, 10, 12)
        slot = Image.new('RGB', (36, 36), (139, 139, 139))
        slot.paste(image.resize((32, 32), Image.NEAREST), (2, 2), image.resize((32, 32), Image.NEAREST))
        page.paste(slot, (12 + i * 204 + 150, 206))
    put(strike_, 'blot_strike', 12, 260, 12)
    put(blot_, 'blot', 12, 500, 1)
    put(blot_.crop((0, 0, 64, 64)), 'blot, a corner', 290, 500, 5)
    blotted = Person('human', 'male', 'warrior')
    blotted.skin = blot_
    orc = Person('orc', 'female', 'mage')
    orc.skin = blot_
    page.paste(row([who.shot(yaw, 5, 34, 42) for who in (blotted, orc) for yaw in (0, 30)]), (410, 260))
    os.makedirs(PREVIEWS, exist_ok=True)
    page.save(PREVIEWS + '/story_icons.png')


def main():
    if '--check' in sys.argv:
        for who in (corrector(), chronicler()):
            for each in who.clashes():
                print(*each)
        return
    if '--figures' in sys.argv:
        rows = [row([who.shot(yaw) for yaw in (0, 35, 90, 180, 215)]) for who in (corrector(), chronicler())]
        page = Image.new('RGB', (rows[0].width, sum(r.height for r in rows)))
        for i, each in enumerate(rows):
            page.paste(each, (0, sum(r.height for r in rows[:i])))
        os.makedirs(PREVIEWS, exist_ok=True)
        page.save(PREVIEWS + '/story_figures.png')
        return
    icons, book, strike_, blot_ = items(), picture([solid(BOOK)]), strike(), blot()
    for name, image in icons.items():
        image.save('%s/textures/item/%s.png' % (ASSETS, name))
        model(name, 'handheld' if name == 'chronicle_quill' else 'generated')
    blot_.save(ASSETS + '/textures/entity/blot.png')
    strike_.save(ASSETS + '/textures/entity/blot_strike.png')
    book.save(ASSETS + '/textures/gui/story.png')
    icons_sheet(icons, book, strike_, blot_)


if __name__ == '__main__':
    main()
