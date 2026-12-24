"""What human hunters use: textures, icons, models, recipes, tags and loot of the block.

It writes textures/item, textures/block, textures/models/armor, models, blockstates and the data files that go with them,
and a sheet with everything larger in art/blockbench/previews/hunter.png.

Run from the project root: python3 tools/hunter_art.py
"""
import json, math, os, random, zlib
from PIL import Image

import gadget_art as ga
import race_models as rm
import robot_art as ra

DATA = 'src/main/resources/data'
OUT = (30, 22, 20)
HIDE, BONE, STRAP, IRON, WOOD = (104, 98, 62), (218, 208, 178), (92, 56, 34), (150, 152, 158), (104, 70, 42)
PREY = {'zombie': (92, 138, 74), 'skeleton': (216, 211, 190), 'spider': (142, 47, 58), 'creeper': (89, 192, 74),
        'enderman': (162, 82, 214), 'blaze': (240, 160, 48),
        'slime': (122, 203, 92), 'witch': (154, 90, 168), 'phantom': (106, 127, 208), 'guardian': (79, 184, 166),
        'wither_skeleton': (90, 90, 102), 'troll': (168, 118, 90)}
MATERIAL = {'zombie': 'tough_hide', 'skeleton': 'dense_bone', 'spider': 'chitin', 'creeper': 'volatile_gland',
            'enderman': 'void_membrane', 'blaze': 'living_ember', 'slime': 'viscous_core', 'witch': 'cursed_lock',
            'phantom': 'night_wing', 'guardian': 'prismatic_spine', 'wither_skeleton': 'withered_bone', 'troll': 'troll_sinew'}
# The faces and signs on the breast of the armour: d, m and l are the three tones of the monster, x black, w white, r its other colour.
SIGNS = {
    'zombie': ('.mmmmmm.', 'mmldmmmm', 'mmmmmdmm', 'mxxmmxxm', 'mxrmmrxm', 'mmmddmmm', 'mdxwxwdm', '.mddddm.'),
    'skeleton': ('.llllll.', 'llllllll', 'lxxllxxl', 'lxxllxxl', 'lllxxlll', '.llllll.', '.xlxlxl.', '.lxlxlx.'),
    'spider': ('m......m', '.m.dd.m.', '..dddd..', 'mrddddrm', '.drrrrd.', 'mddddddm', '.m.dd.m.', 'm......m'),
    'creeper': ('mmlmmmlm', 'mxxmmxxm', 'lxxmmxxm', 'mmmxxmmm', 'mmxxxxml', 'mlxxxxmm', 'mmxmmxmm', 'mmmmlmmm'),
    'enderman': ('.xxxxxx.', 'xxxxxxxx', 'xxxxxxxx', 'lrmxxmrl', 'xxxxxxxx', 'xxxxxxxx', '.xxxxxx.', '..m..m..'),
    'blaze': ('...l....', '..ll..l.', '.lrl.ll.', '.lrrlrl.', 'lrrwrrrl', 'mrwwwrrm', '.mrwwrm.', '..mmmm..'),
    'slime': ('.mmmmmm.', 'mlllmmmm', 'mlxxmxxm', 'mmxxmxxm', 'mmmmmmmm', 'mmmmxmmm', 'mmmmmmmd', '.dddddd.'),
    'witch': ('....dd..', '...ddd..', '..dddd..', '..rrwr..', '.dddddd.', 'dddddddd', '..mxmx..', '..mmlm..'),
    'phantom': ('........', 'd......d', 'md....dm', 'mmdmmdmm', 'lmmrrmml', '.lmmmml.', '..l..l..', '...mm...'),
    'guardian': ('r..mm..r', '.rmmmmr.', '.mwwwwm.', 'mmwxrwmm', 'mmwxxwmm', '.mwwwwm.', '.rmmmmr.', 'r..mm..r'),
    'wither_skeleton': ('.dddddd.', 'dmmddmmd', 'dxxddxxd', 'dxwddwxd', 'dddxxddd', '.dmddmd.', '.xdxdxd.', '.dxdxdx.'),
    'troll': ('.mmmmmm.', 'mdddddmm', 'mxrmmrxm', 'mmmddmmm', 'mmdmmdmm', 'wmxxxxmw', 'wwmmmmww', '.w.dd.w.')}
SECOND = {'zombie': (200, 60, 50), 'skeleton': (200, 60, 50), 'spider': (240, 40, 40), 'creeper': (30, 60, 26), 'enderman': (240, 170, 255), 'blaze': (255, 214, 90),
          'slime': (40, 90, 30), 'witch': (92, 170, 70), 'phantom': (150, 240, 120), 'guardian': (232, 122, 60), 'wither_skeleton': (240, 240, 240), 'troll': (240, 200, 60)}
PIECES = ('helmet', 'chestplate', 'leggings', 'boots')


def dice(name):
    return random.Random(zlib.crc32(name.encode()))


def shaded(shape, base, name, light=None):
    """An icon from a set of cells: lit from the upper left, darker to the lower right, with an outline round it."""
    image, rng = Image.new('RGBA', (16, 16)), dice(name)
    for x, y in shape:
        for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            p = (x + a, y + b)
            if p not in shape and 0 <= p[0] < 16 and 0 <= p[1] < 16:
                image.putpixel(p, OUT + (255,))
    for x, y in shape:
        f = 1.05 + (0.22 if (x - 1, y) not in shape or (x, y - 1) not in shape else 0) - (0.3 if (x + 1, y) not in shape or (x, y + 1) not in shape else 0)
        image.putpixel((x, y), ra.mul((light or (lambda *_: base))(x, y), f * rng.uniform(0.93, 1.06)) + (255,))
    return image


def cells(*rows):
    return {(x, y) for y, row in enumerate(rows) for x, c in enumerate(row) if c != '.'}


def put(image, color, *points):
    for p in points:
        if 0 <= p[0] < 16 and 0 <= p[1] < 16:
            image.putpixel(p, tuple(color) + (255,))


def thick(points, r):
    return {(x, y) for x in range(1, 15) for y in range(1, 15) for a, b in points if math.hypot(x - a, y - b) <= r}


def line(a, b, n=24):
    return [(a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n) for i in range(n + 1)]


def materials():
    made = {}
    hide = cells('', '..xx......xx', '..xxxx..xxxx', '...xxxxxxxxx', '...xxxxxxxxxx', '....xxxxxxxxx', '....xxxxxxxx', '...xxxxxxxxx', '...xxxxxxxxxx',
                 '..xxxxxxxxxxx', '..xxxxxxxxxxxx', '..xxxxx..xxxxx', '..xxx......xxx', '...x........x')
    made['tough_hide'] = shaded(hide, ra.mul(PREY['zombie'], 0.95), 'hide')
    put(made['tough_hide'], (66, 88, 50), (6, 5), (7, 6), (10, 8), (5, 9), (9, 10), (11, 5))
    made['dense_bone'] = shaded(thick(line((4, 12), (12, 4)), 1.5) | thick([(3, 11), (5, 13), (11, 3), (13, 5)], 1.6), BONE, 'bone')
    chitin = thick([(8, 8)], 5.6) - thick([(8, 14)], 3)
    made['chitin'] = shaded(chitin, (112, 40, 50), 'chitin', lambda x, y: (150, 58, 66) if (x + y) % 5 == 0 else (104, 36, 46))
    put(made['chitin'], (232, 160, 160), (5, 5), (6, 4), (5, 6))
    made['volatile_gland'] = shaded(thick([(8, 9)], 4.4) | thick(line((8, 5), (10, 2)), 1.2), PREY['creeper'], 'gland')
    put(made['volatile_gland'], (214, 255, 190), (6, 7), (7, 6), (6, 8))
    put(made['volatile_gland'], (40, 96, 34), (9, 10), (10, 9), (8, 12), (11, 11))
    membrane = {(x, y) for x in range(2, 14) for y in range(2, 14) if abs(x - 7.5) + abs(y - 7.5) < 6.6 + 1.3 * math.sin(x * 1.9 + y)}
    made['void_membrane'] = shaded(membrane, (52, 32, 74), 'membrane', lambda x, y: (104, 56, 142) if (x * 3 + y * 5) % 7 < 2 else (44, 28, 62))
    put(made['void_membrane'], (226, 150, 255), (6, 6), (9, 9), (10, 5), (5, 10))
    ember = thick([(8, 9)], 4) | cells('', '', '........x', '.......xx', '......xxx.x', '.....xxxxxx')
    made['living_ember'] = shaded(ember, PREY['blaze'], 'ember', lambda x, y: (255, 232, 128) if math.hypot(x - 8, y - 9.5) < 2 else (246, 158, 44) if math.hypot(x - 8, y - 9) < 3.4 else (206, 82, 28))
    core = thick([(8, 8)], 5.4)
    made['viscous_core'] = shaded(core, PREY['slime'], 'core', lambda x, y: (66, 134, 48) if math.hypot(x - 8.5, y - 8.5) < 2.4 else (132, 214, 102))
    put(made['viscous_core'], (226, 255, 210), (5, 5), (6, 4), (5, 6), (6, 5))
    lock = cells('', '', '......xx.xx', '.....xxxxxxx', '......xxxxx', '......xxxxx', '.....xxxxxxx', '....xxxx.xxxx', '...xxxx.xx.xxx', '...xxx..xx..xx',
                 '..xxx...xxx.xx', '..xx.....xx.x', '..xxx....xx', '....x...xx')
    made['cursed_lock'] = shaded(lock, (90, 58, 106), 'lock', lambda x, y: (196, 158, 70) if y in (4, 5) else (150, 98, 168) if (x + y) % 4 == 0 else (88, 56, 104))
    wing = cells('', '.xx', '.xxxxx', '..xxxxxxx', '..xxxxxxxxxx', '...xxxxxxxxxxx', '...xxxxxxxxxxxx', '....xxxxxxxxxxx', '....xxx.xxxx.xx', '.....x...xxx..x',
                 '.....x...xx...x', '.........x')
    made['night_wing'] = shaded(wing, PREY['phantom'], 'wing', lambda x, y: (176, 192, 236) if y == 1 + (x + 1) // 3 or x in (5, 9, 14) and y > 5 else (80, 98, 172))
    spine = {(round(3 + t * 9 + o * w), round(12 - t * 9 + o * w)) for t in [i / 40 for i in range(41)] for w in [2.3 * (1 - t) ** 0.8] for o in (-1, -0.6, -0.3, 0, 0.3, 0.6, 1)}
    made['prismatic_spine'] = shaded({p for p in spine if 0 < p[0] < 15 and 0 < p[1] < 15}, PREY['guardian'], 'spine',
                                     lambda x, y: ((232, 134, 70), (240, 178, 96), (110, 206, 190), (64, 158, 148))[min(3, (12 - y + x) // 5)])
    made['withered_bone'] = shaded(thick(line((4, 12), (12, 4)), 1.5) | thick([(3, 11), (5, 13), (11, 3), (13, 5)], 1.6), (72, 72, 82), 'withered')
    put(made['withered_bone'], (24, 22, 28), (7, 9), (8, 9), (9, 7), (6, 11), (11, 5))
    put(made['withered_bone'], (150, 150, 164), (10, 5), (5, 10))
    sinew = thick([(8 + 4.2 * math.cos(a / 8), 8 + 4.2 * math.sin(a / 8)) for a in range(44)], 1.3) | thick(line((12, 6), (13, 12)), 0.9)
    made['troll_sinew'] = shaded(sinew, PREY['troll'], 'sinew', lambda x, y: (206, 156, 122) if (x + y) % 3 == 0 else (160, 100, 78))
    return made


def essence(prey):
    flask = thick([(8, 10)], 4.2) | {(x, y) for x in (7, 8, 9) for y in range(3, 7)}
    glass, c = (190, 206, 206), PREY[prey]
    image = shaded(flask, glass, prey, lambda x, y: (WOOD if y < 4 else glass) if y < 8 else c)
    put(image, ra.mul(c, 1.5), (6, 9), (6, 10), (9, 11), (8, 9), (10, 10))
    put(image, ra.mul(SECOND[prey], 1), (8, 11), (9, 10), (7, 12))
    put(image, (196, 158, 70), (6, 6), (7, 6), (8, 6), (9, 6), (10, 6))
    put(image, (246, 250, 250), (5, 8), (7, 5))
    return image


def accent(image, points):
    """The {points} of an icon in grey, for the game to give them the colour of an essence, or of the plain material without one."""
    layer = Image.new('RGBA', (16, 16))
    # As bright as the plain material on the whole, whatever the colour of the icon there.
    lights = [sum(image.getpixel(p)[:3]) for p in points if image.getpixel(p)[3]] or [1]
    top = sum(lights) / len(lights) / 3 * 1.15
    for p in points:
        if image.getpixel(p)[3]:
            light = min(255, int(255 * min(1.1, sum(image.getpixel(p)[:3]) / 3 / top)))
            layer.putpixel(p, (light,) * 3 + (255,))
    return layer


def accents(items):
    """The parts of each piece of gear that show its essences: item -> three layers."""
    made = {}
    near = lambda points, r: thick(points, r)
    inside = lambda image: {(x, y) for x in range(16) for y in range(16) if image.getpixel((x, y))[3] and sum(image.getpixel((x, y))[:3]) > 90}
    limb = lambda *ts: [((1 - t) ** 2 * 2.5 + 2 * t * (1 - t) * 14.6 + t * t * 13, (1 - t) ** 2 * 3 + 2 * t * (1 - t) * 1.4 + t * t * 13.5) for t in ts]
    parts = {'hunter_sword': (near(line((8, 9), (13, 4)), 0.8), {(4, 8), (5, 9), (6, 10), (7, 11), (5, 10)}, near([(2, 13)], 1)),
             'hunter_staff': (near([(11.5, 4)], 1.9), {(8, 4), (9, 3), (12, 7), (11, 8), (8, 5), (10, 8)}, {(5, 10), (6, 9), (5, 11), (6, 10)}),
             'hunter_bow': (near(limb(0, 0.06, 0.12, 0.88, 0.94, 1), 1.1), near(limb(0.46, 0.5, 0.54), 1.2), near(limb(0.27, 0.73), 0.9))}
    for piece in PIECES:
        image = items['hunter_' + piece]
        bone = {p for p in inside(image) if image.getpixel(p)[2] > 110}
        strap = {p for p in inside(image) - bone if image.getpixel(p)[0] - image.getpixel(p)[2] > 34 and image.getpixel(p)[0] > image.getpixel(p)[1] * 1.25}
        rows = sorted(inside(image) - bone - strap, key=lambda p: (-p[1], p[0]))
        parts['hunter_' + piece] = (bone, strap, set(rows[:3]))
    for name, layers in parts.items():
        image = items[name]
        made[name] = [accent(image, points & inside(image)) for points in layers]
    return made


def tools():
    made = {}
    knife = shaded(thick(line((6, 9), (12, 2)), 1.25), IRON, 'knife')
    handle = shaded(thick(line((3, 12), (5, 10)), 1.1), STRAP, 'grip')
    knife.alpha_composite(handle)
    put(knife, BONE, (5, 9), (6, 10), (4, 8), (7, 11))
    made['hunting_knife'] = knife

    book = shaded({(x, y) for x in range(3, 13) for y in range(2, 14)}, (96, 40, 34), 'bestiary', lambda x, y: (70, 28, 26) if x < 5 else (222, 206, 166) if y > 11 else (112, 46, 38))
    put(book, BONE, (7, 5), (8, 5), (9, 5), (10, 5), (7, 6), (8, 7), (9, 7), (10, 6), (7, 7), (10, 7), (8, 8), (9, 8), (7, 4), (8, 4), (9, 4), (10, 4))
    put(book, (40, 16, 16), (8, 6), (9, 6))
    made['bestiary'] = book

    blade = thick(line((6, 9), (13, 2)), 1.3) | {(9, 3), (11, 7), (8, 5), (9, 9)}
    sword = shaded(blade, BONE, 'sword', lambda x, y: (190, 192, 196) if x + y > 14 else BONE)
    sword.alpha_composite(shaded(thick(line((2, 13), (5, 10)), 0.9), STRAP, 'hilt'))
    put(sword, ra.mul(HIDE, 1.2), (4, 8), (5, 9), (6, 10), (7, 11))
    put(sword, OUT, (3, 7), (8, 12))
    made['hunter_sword'] = sword

    staff = shaded(thick(line((2, 13), (10, 5)), 0.9), WOOD, 'staff')
    staff.alpha_composite(shaded(thick([(11.5, 4)], 2), PREY['creeper'], 'orb', lambda x, y: (214, 255, 190) if (x, y) == (11, 3) else PREY['creeper']))
    put(staff, BONE, (8, 4), (9, 3), (12, 7), (11, 8), (8, 5), (10, 8), (5, 10), (6, 9))
    made['hunter_staff'] = staff

    for pull in range(4):
        # The limbs go from the upper left to the lower right, and the string comes back towards the lower left corner.
        bow = Image.new('RGBA', (16, 16))
        back = (0, 1.5, 3, 4.2)[pull]
        ends, middle = ((2.5, 3), (13, 13.5)), (7.6 - back, 8.4 + back)
        for part in (line(ends[0], middle, 40), line(middle, ends[1], 40)):
            for x, y in part:
                put(bow, (226, 222, 210), (round(x), round(y)))
        arc = [((1 - t) ** 2 * ends[0][0] + 2 * t * (1 - t) * 14.6 + t * t * ends[1][0], (1 - t) ** 2 * ends[0][1] + 2 * t * (1 - t) * 1.4 + t * t * ends[1][1])
               for t in (i / 40 for i in range(41))]
        limb = shaded(thick(arc, 0.95), BONE, 'bow', lambda x, y: STRAP if abs(x - 11) + abs(y - 5) < 3 else BONE)
        bow.alpha_composite(limb)
        if pull:
            for x, y in line(middle, (12 - back / 3, 4 + back / 3), 30):
                put(bow, WOOD, (round(x), round(y)))
            put(bow, IRON, (13, 3), (12, 3), (13, 4))
        made['hunter_bow' + ('_pulling_%d' % (pull - 1) if pull else '')] = bow
    return made


def armour():
    """The shapes of the scrap armour in hide, with the brightest metal turned to bone."""
    made = {}
    icons = ga.icons()

    def tan(image, name):
        out, rng = Image.new('RGBA', image.size), dice(name)
        for y in range(image.height):
            for x in range(image.width):
                r, g, b, a = image.getpixel((x, y))
                if not a:
                    continue
                light = (r + g + b) / 3
                yellow = r > b + 70 and g > b + 40
                base = BONE if yellow else HIDE if r - b < 40 else STRAP
                c = OUT if light < 48 else ra.mul(base, max(0.6, min(1.25, 0.55 + light / 220)) * rng.uniform(0.95, 1.05))
                out.putpixel((x, y), tuple(int(v) for v in c) + (255,))
        return out

    for piece in PIECES:
        made['hunter_' + piece] = tan(icons['scrap_' + piece], piece)
    return made


def cloth(inner):
    """The leather of the armour, without essences: a hood with fangs, a fur collar, pads, bracers, a belt and laced boots."""
    shape, rng = ga.armour_layer(inner), dice('cloth%d' % inner)
    out = Image.new('RGBA', shape.size)
    fur = lambda: ra.mul((168, 146, 108), rng.uniform(0.72, 1.16))

    def part(u, v, w, h, d, paint):
        for name, x0, y0, fw, fh in ga.faces(u, v, w, h, d):
            for y in range(fh):
                for x in range(fw):
                    c = paint(name, x, y, fw, fh)
                    if c is not None:
                        out.putpixel((x0 + x, y0 + y), tuple(int(v) for v in c) + (255,))

    def leather(base, x, y, w, h):
        edge = 0.76 if x in (0, w - 1) else 1
        return ra.mul(base, edge * (1.1 - 0.35 * y / max(1, h)) * rng.uniform(0.92, 1.07))

    def trousers(name, x, y, w, h):
        if name == 'bottom' or name != 'top' and y >= 9:
            return None
        if name in ('front', 'back') and x == 1 and y % 2:
            return ra.mul(BONE, 0.8)
        if y in (5, 6) and name != 'top':  # Knee pads.
            return leather(STRAP if y == 6 else HIDE, x, y, w, h)
        return leather(ra.mul(HIDE, 0.82), x, y, w, h)

    def belt(name, x, y, w, h):
        if name in ('top', 'bottom') or y < 7:
            return None
        if y in (8, 9):
            return ra.mul((206, 164, 84), 1.1) if name == 'front' and x in (3, 4) else leather(STRAP, x, 0 if y == 8 else 6, w, 12)
        return leather(HIDE, x, y, w, h)

    def hood(name, x, y, w, h):
        if name == 'bottom':
            return None
        if name == 'top':
            return ra.mul(BONE, 0.95) if x in (3, 4) and y % 2 else leather(HIDE, x, 2, w, h)
        if name == 'front' and not (y < 3 or x in (0, 7) and y < 7):
            return ra.mul(BONE, 1.05 if y == 3 else 0.85) if y in (3, 4) and x in (1, 3, 4, 6) and (y == 3 or x in (1, 6)) else None
        if y >= 7:
            return None
        return leather(STRAP, x, 1, w, h) if y == 2 else fur() if y == 6 else leather(HIDE, x, y, w, h)

    def jerkin(name, x, y, w, h):
        if name in ('top',):
            return fur()
        if name == 'bottom':
            return None
        if y < 2:
            return None if name == 'front' and y == 0 and 2 <= x <= 5 else fur()
        if y == 10:
            return leather(STRAP, x, 1, w, h)
        if name in ('front', 'back') and x in (0, 7) and y % 2:
            return ra.mul(BONE, 0.85)
        return leather(HIDE if y < 10 else ra.mul(HIDE, 0.85), x, y, w, h)

    def sleeve(name, x, y, w, h):
        if name == 'bottom':
            return None
        if name == 'top':
            return leather(ra.mul(HIDE, 1.1), x, 0, w, h)
        if y < 4:
            return ra.mul(BONE, 0.95) if y == 3 and x % 2 else leather(ra.mul(HIDE, 1.12), x, y, w, h)
        if 7 <= y <= 10:
            return leather(STRAP, x, y - 6, w, 8) if y in (7, 10) or x % 2 == 0 else leather(HIDE, x, y, w, h)
        return None

    def boot(name, x, y, w, h):
        if name == 'top' or name != 'bottom' and y < 7:
            return None
        if name == 'bottom':
            return ra.mul(STRAP, 0.6)
        if y == 7:
            return fur()
        return ra.mul(BONE, 0.85) if name == 'front' and x in (1, 2) and (x + y) % 2 and y < 11 else leather(ra.mul(STRAP, 0.7 if y == 11 else 1.05), x, y - 7, w, 6)

    if inner:
        part(16, 16, 8, 12, 4, belt)
        part(0, 16, 4, 12, 4, trousers)
    else:
        part(0, 0, 8, 8, 8, hood)
        part(16, 16, 8, 12, 4, jerkin)
        part(40, 16, 4, 12, 4, sleeve)
        part(0, 16, 4, 12, 4, boot)
    return out


def skin(prey, name, x, y, w, h, rng):
    """How the hide of a monster covers a face of the armour, from 0 to {h}; None where the leather shows."""
    m, other = PREY[prey], SECOND[prey]
    dark, light = ra.mul(m, 0.6), ra.mul(m, 1.3)
    noise = rng.random()
    tone = lambda c: ra.mul(c, rng.uniform(0.9, 1.08))
    if prey == 'zombie':  # Patches sewn on.
        inside = (x // 3 + y // 3) % 2 == 0
        return None if not inside else tone(dark if x % 3 == 2 or y % 3 == 2 else m)
    if prey == 'skeleton':  # Ribs.
        return tone(light if x < w - 1 else m) if y % 3 == 1 else None
    if prey == 'spider':  # Hairy plates, with a web of a lighter red.
        return tone(light) if (x + y) % 5 == 0 or (x - y) % 5 == 0 else tone((52, 28, 34)) if noise < 0.8 else None
    if prey == 'creeper':
        return tone(light if noise < 0.2 else m if noise < 0.65 else dark) if noise < 0.85 else None
    if prey == 'enderman':
        return tone(other) if noise < 0.06 else tone(m) if noise < 0.14 else tone((26, 20, 34))
    if prey == 'blaze':  # Flames that climb from the lower edge.
        top = h * 0.35 + (x * 7 % 5) * h * 0.09
        return None if y < top else tone((255, 236, 150) if y > h * 0.9 else other if y > top + h * 0.3 else (226, 96, 30))
    if prey == 'slime':  # It drips from the upper edge.
        end = h * 0.35 + (x * 5 % 4) * h * 0.16
        return None if y > end else tone(light if x % 4 == 1 and y < end * 0.6 else dark if y > end - 1 else m)
    if prey == 'witch':  # Purple cloth with green lozenges.
        return tone(other) if abs(x % 4 - 1.5) + abs(y % 5 - 2) < 1.2 else tone(ra.mul(m, 0.62))
    if prey == 'phantom':  # Membranes between thin bones.
        return tone(light) if x % 4 == 0 else tone(m if noise < 0.7 else dark) if y > h * 0.15 + (x % 4) * h * 0.06 else None
    if prey == 'guardian':  # Scales, and spines at the edges.
        return tone(other) if y == h - 1 and x % 2 == 0 else tone(dark if (x + (y // 2) * 2) % 4 == 3 or y % 2 and x % 2 else m if y % 2 else light)
    if prey == 'wither_skeleton':  # Burnt bone with cracks.
        return tone((176, 176, 190)) if (x * 3 + y * 5) % 13 == 0 else tone((44, 42, 50) if y % 3 else (74, 74, 86))
    # Stones and moss of a troll.
    return tone((108, 124, 92)) if noise < 0.18 else tone(dark if (x + y // 3 * 2) % 4 == 0 or y % 3 == 2 else (134, 128, 116))


def dressed(prey, inner):
    """What the first essence makes of the armour: the hide on hood, pads, bracers, legs and boots, and the sign on the breast."""
    base, out, rng = cloth(inner), Image.new('RGBA', (64, 32)), dice(prey + str(inner))
    m = PREY[prey]
    tones = {'d': ra.mul(m, 0.6), 'm': m, 'l': ra.mul(m, 1.3), 'x': (16, 14, 18), 'w': (244, 244, 238), 'r': SECOND[prey]}

    def part(u, v, w, h, d, keep, rows):
        for name, x0, y0, fw, fh in ga.faces(u, v, w, h, d):
            for y in range(fh):
                for x in range(fw):
                    if not base.getpixel((x0 + x, y0 + y))[3] or not keep(name, x, y):
                        continue
                    from_y, height = rows if name not in ('top', 'bottom') else (0, fh)
                    c = skin(prey, name, x, y - from_y, fw, height, rng)
                    if c is not None:
                        out.putpixel((x0 + x, y0 + y), tuple(int(v) for v in c) + (255,))

    if inner:
        part(0, 16, 4, 12, 4, lambda n, x, y: n != 'top', (0, 9))
        return out
    part(0, 0, 8, 8, 8, lambda n, x, y: n == 'top' or y != 2 and y < 6 and not (n == 'front' and y > 2), (0, 6))
    part(40, 16, 4, 12, 4, lambda n, x, y: n == 'top' or y < 3 or y in (8, 9), (0, 4))
    part(0, 16, 4, 12, 4, lambda n, x, y: n != 'bottom' and 8 <= y < 11, (8, 3))
    part(16, 16, 8, 12, 4, lambda n, x, y: n == 'back' and 2 <= y < 10, (2, 8))
    for y, row in enumerate(SIGNS[prey]):
        for x, c in enumerate(row):
            if c != '.':
                out.putpixel((20 + x, 22 + y), tuple(int(v) for v in ra.mul(tones[c], rng.uniform(0.94, 1.05))) + (255,))
    return out


def trims(studs, inner):
    """In grey, for the colours of the second essence (belt, brow and edges) and the third (studs)."""
    out = Image.new('RGBA', (64, 32))

    def part(u, v, w, h, d, keep):
        for name, x0, y0, fw, fh in ga.faces(u, v, w, h, d):
            if name in ('top', 'bottom'):
                continue
            for y in range(fh):
                for x in range(fw):
                    if keep(name, x, y):
                        light = 255 if x % 3 != 2 else 200
                        out.putpixel((x0 + x, y0 + y), (light,) * 3 + (255,))

    if inner:
        part(0, 16, 4, 12, 4, (lambda n, x, y: y == 3 and x == 2) if studs else (lambda n, x, y: y == 6))
    elif studs:
        part(0, 0, 8, 8, 8, lambda n, x, y: n == 'front' and y == 1 and x in (3, 4))
        part(40, 16, 4, 12, 4, lambda n, x, y: y == 1 and x == 1)
        part(16, 16, 8, 12, 4, lambda n, x, y: n == 'front' and y == 10 and x in (3, 4) or y == 11 and x % 3 == 1)
        part(0, 16, 4, 12, 4, lambda n, x, y: y == 9 and x == 1 and n != 'front')
    else:
        part(0, 0, 8, 8, 8, lambda n, x, y: y == 2)
        part(40, 16, 4, 12, 4, lambda n, x, y: y in (3, 7))
        part(16, 16, 8, 12, 4, lambda n, x, y: y == 10)
        part(0, 16, 4, 12, 4, lambda n, x, y: y == 10)
    return out


def armour_layers():
    """File name -> image, for the three pieces worn outside (1) and the leggings (2)."""
    made = {}
    for inner in (False, True):
        end = '_layer_%d' % (2 if inner else 1)
        made['hunter' + end] = cloth(inner)
        for prey in PREY:
            made['hunter_%s%s' % (prey, end)] = dressed(prey, inner)
        made['hunter%s_trim' % end] = trims(False, inner)
        made['hunter%s_studs' % end] = trims(True, inner)
        # Never drawn: HunterGear.Armor changes it for that of the monster.
        made['hunter%s_essence' % end] = Image.new('RGBA', (64, 32))
    return made


def table():
    made = {}
    for name in ('top', 'wood', 'hide', 'bone'):
        image, rng = Image.new('RGBA', (16, 16)), dice('table' + name)
        for y in range(16):
            for x in range(16):
                if name in ('top', 'wood'):
                    c = ra.mul(WOOD, (0.7 if y % 4 == 3 else 1) * rng.uniform(0.9, 1.08))
                else:
                    c = ra.mul(HIDE if name == 'hide' else BONE, rng.uniform(0.86, 1.08))
                if name == 'top':
                    if 2 <= x <= 13 and 3 <= y <= 12:  # A hide stretched on it, held with pegs.
                        c = ra.mul((150, 112, 76), rng.uniform(0.92, 1.06))
                    if (x, y) in ((2, 3), (13, 3), (2, 12), (13, 12)):
                        c = BONE
                    if (x, y) in ((6, 6), (7, 7), (8, 6), (9, 8), (5, 9)):
                        c = (112, 40, 34)
                image.putpixel((x, y), tuple(int(v) for v in c) + (255,))
        made['hunter_table_' + name] = image
    return made


def dump(path, value):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(value, f, indent=2)
        f.write('\n')


def box(x0, y0, z0, x1, y1, z1, sides, top=None):
    faces = {n: {'texture': sides} for n in ('north', 'south', 'east', 'west', 'down')}
    if y1 > 16:  # The game would look for the texture out of the picture.
        for n, w in (('north', x1 - x0), ('south', x1 - x0), ('east', z1 - z0), ('west', z1 - z0)):
            faces[n]['uv'] = [0, 0, w, y1 - y0]
    return {'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': dict(faces, up={'texture': top or sides})}


def models(names):
    held = {'hunting_knife', 'hunter_sword', 'hunter_staff'}
    parts = ('hunter_sword', 'hunter_staff', 'hunter_bow') + tuple('hunter_' + piece for piece in PIECES)
    three = lambda name: {'layer%d' % i: 'medievalrpg:item/%s_part_%d' % (name, i) for i in (1, 2, 3)}
    for name in names:
        if '_pulling_' in name:
            continue
        dump('%s/models/item/%s.json' % (ra.ASSETS, name), {'parent': 'minecraft:item/' + ('handheld' if name in held else 'generated'),
                                                         'textures': dict({'layer0': 'medievalrpg:item/' + name}, **(three(name) if name in parts else {}))})
    for i in range(3):
        dump('%s/models/item/hunter_bow_pulling_%d.json' % (ra.ASSETS, i), {'parent': 'medievalrpg:item/hunter_bow', 'textures': {'layer0': 'medievalrpg:item/hunter_bow_pulling_%d' % i}})
    # Drawn like the bow of the game: its string is towards the lower left.
    bow = {'parent': 'minecraft:item/bow', 'textures': dict({'layer0': 'medievalrpg:item/hunter_bow'}, **three('hunter_bow')),
           'overrides': [{'predicate': dict({'pulling': 1}, **({'pull': pull} if pull else {})), 'model': 'medievalrpg:item/hunter_bow_pulling_%d' % i}
                         for i, pull in enumerate((0, 0.65, 0.9))]}
    dump(ra.ASSETS + '/models/item/hunter_bow.json', bow)
    dump(ra.ASSETS + '/models/item/hunter_table.json', {'parent': 'medievalrpg:block/hunter_table'})
    legs = [box(x, 0, z, x + 3, 11, z + 3, '#wood') for x in (1, 12) for z in (1, 12)]
    dump(ra.ASSETS + '/models/block/hunter_table.json', {
        'parent': 'minecraft:block/block', 'textures': dict({n: 'medievalrpg:block/hunter_table_' + n for n in ('top', 'wood', 'hide', 'bone')}, particle='medievalrpg:block/hunter_table_wood'),
        'elements': [box(0, 11, 0, 16, 14, 16, '#wood', '#top')] + legs + [box(3, 4, 3, 13, 11, 13, '#hide'), box(2, 14, 10, 6, 17, 14, '#bone'),
                     box(3, 14, 9, 5, 15, 10, '#bone'), box(10, 14, 3, 11, 15, 9, '#bone'), box(12, 14, 11, 14, 16, 13, '#hide')]})
    dump(ra.ASSETS + '/blockstates/hunter_table.json', {'variants': {'facing=' + way: dict({'model': 'medievalrpg:block/hunter_table'}, **({'y': turn} if turn else {}))
                                                     for way, turn in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})


def data():
    m = 'medievalrpg:'
    keys = {'h': {'item': m + 'tough_hide'}, 'b': {'item': m + 'dense_bone'}, 'c': {'item': m + 'chitin'}, 'g': {'item': m + 'volatile_gland'},
            'i': {'item': 'minecraft:iron_ingot'}, 's': {'item': 'minecraft:string'}, 'l': {'item': 'minecraft:leather'}, 'p': {'tag': 'minecraft:planks'},
            'o': {'item': 'minecraft:bone'}, 'k': {'item': 'minecraft:book'}, 'w': {'item': 'minecraft:stick'}, 'f': {'item': 'minecraft:rotten_flesh'}}

    def shaped(name, category, *pattern):
        used = set(''.join(pattern)) - {' '}
        dump('%s/medievalrpg/recipe/%s.json' % (DATA, name), {'type': 'minecraft:crafting_shaped', 'category': category, 'pattern': list(pattern),
                                                             'key': {k: keys[k] for k in sorted(used)}, 'result': {'id': m + name, 'count': 1}})

    shaped('hunting_knife', 'equipment', ' i', 'os')
    shaped('hunter_table', 'building', 'lol', 'ppp', 'p p')
    dump(DATA + '/medievalrpg/recipe/bestiary.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': [keys['k'], keys['o'], keys['f']],
                                                     'result': {'id': m + 'bestiary', 'count': 1}})
    shaped('hunter_sword', 'equipment', ' i', 'bi', 'hb')
    shaped('hunter_bow', 'equipment', ' bs', 'c s', ' bs')
    shaped('hunter_staff', 'equipment', '  g', ' b ', 'w  ')
    shaped('hunter_helmet', 'equipment', 'hih', 'h h')
    shaped('hunter_chestplate', 'equipment', 'h h', 'hih', 'hch')
    shaped('hunter_leggings', 'equipment', 'hih', 'h h', 'h h')
    shaped('hunter_boots', 'equipment', 'h h', 'i i')
    dump(DATA + '/medievalrpg/loot_table/blocks/hunter_table.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': m + 'hunter_table'}],
                                                                                                        'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    tags = {'item/swords': ['hunter_sword'], 'item/enchantable/bow': ['hunter_bow'], 'item/enchantable/durability': ['hunter_bow', 'hunter_staff', 'hunting_knife'],
            'item/head_armor': ['hunter_helmet'], 'item/chest_armor': ['hunter_chestplate'], 'item/leg_armor': ['hunter_leggings'], 'item/foot_armor': ['hunter_boots'],
            'block/mineable/axe': ['hunter_table']}
    for path, values in tags.items():
        file = '%s/minecraft/tags/%s.json' % (DATA, path)
        tag = json.load(open(file)) if os.path.exists(file) else {'values': []}
        tag['values'] += [m + v for v in values if m + v not in tag['values']]
        dump(file, tag)


def main():
    pieces, layers = armour(), armour_layers()
    items = dict(materials(), **{'essence_' + prey: essence(prey) for prey in PREY}, **tools(), **pieces)
    blocks = table()
    for name, image in items.items():
        image.save('%s/textures/item/%s.png' % (ra.ASSETS, name))
    for name, image in blocks.items():
        image.save('%s/textures/block/%s.png' % (ra.ASSETS, name))
    for name, layer in layers.items():
        layer.save('%s/textures/models/armor/%s.png' % (ra.ASSETS, name))
    parts = accents(items)
    for name, images in parts.items():
        for i, image in enumerate(images):
            image.save('%s/textures/item/%s_part_%d.png' % (ra.ASSETS, name, i + 1))
    models(items)
    data()
    pictures = list(items.values()) + list(blocks.values()) + [image for images in parts.values() for image in images]
    shown = [layers['hunter_layer_1'], layers['hunter_layer_2']]
    for prey in PREY:
        worn = layers['hunter_layer_1'].copy()
        worn.alpha_composite(layers['hunter_%s_layer_1' % prey])
        shown.append(worn)
    rows = (len(pictures) + 11) // 12 * 72
    page = Image.new('RGBA', (12 * 72, rows + (len(shown) + 2) // 3 * 136), (139, 139, 139, 255))
    for i, image in enumerate(pictures):
        big = image.resize((64, 64), Image.NEAREST)
        page.paste(big, (i % 12 * 72 + 4, i // 12 * 72 + 4), big)
    for i, image in enumerate(shown):
        big = image.resize((256, 128), Image.NEAREST)
        page.paste(big, (i % 3 * 288 + 4, rows + i // 3 * 136 + 4), big)
    page.save(os.path.join(rm.ART, 'previews', 'hunter.png'))


if __name__ == '__main__':
    main()
