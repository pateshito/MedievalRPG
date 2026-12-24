"""What human hunters use: textures, icons, models, recipes, tags and loot of the block.

It writes textures/item, textures/block, textures/models/armor, models, blockstates and the data files that go with them,
and a sheet with everything larger in art/blockbench/previews/hunter.png.

Run from the project root: python3 tools/hunter_art.py
"""
import colorsys, json, math, os, random, zlib
from PIL import Image

import gadget_art as ga
import race_models as rm
import robot_art as ra

DATA = 'src/main/resources/data'
HIDE = (104, 116, 70)
PREY = {'zombie': (92, 138, 74), 'skeleton': (216, 211, 190), 'spider': (142, 47, 58), 'creeper': (89, 192, 74),
        'enderman': (162, 82, 214), 'blaze': (240, 160, 48),
        'slime': (122, 203, 92), 'witch': (154, 90, 168), 'phantom': (106, 127, 208), 'guardian': (79, 184, 166),
        'wither_skeleton': (104, 104, 122), 'troll': (196, 128, 96)}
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


# ---- the brush: ramps of five tones and a light from the upper left

def ramp(base):
    """From the outline (0) to the highlight (4): the shadows lean to violet and the lights to yellow."""
    h, s, v = colorsys.rgb_to_hsv(*(c / 255 for c in base))

    def tone(value, towards, much, rich):
        turn = (towards - h + 0.5) % 1 - 0.5
        r, g, b = colorsys.hsv_to_rgb((h + turn * much) % 1, min(1, s * rich), min(1, value))
        return int(r * 255), int(g * 255), int(b * 255)
    return (tone(v * 0.27, 0.72, 0.22, 1.15), tone(v * 0.5, 0.72, 0.14, 1.12), tone(v * 0.75, 0.72, 0.06, 1.05), tone(v, 0.14, 0, 1),
            tone(v * 1.22 + 0.06, 0.14, 0.12, 0.72))


R = {name: ramp(color) for name, color in dict(PREY, hide=(142, 104, 66), moss=HIDE, bone=(226, 214, 180), strap=(122, 66, 40), iron=(172, 178, 192),
                                               wood=(136, 88, 50), fur=(196, 172, 130), gold=(226, 172, 66), red=(186, 50, 48), page=(232, 216, 176),
                                               glass=(188, 214, 222), dark=(74, 62, 72), stone=(136, 136, 126)).items()}


class Icon:
    """Sixteen by sixteen pixels, each with its colour and that of the outline it asks for."""

    def __init__(self):
        self.cells = {}

    def set(self, points, name, level=3, solid=True):
        tones = R[name]
        for x, y in points:
            if 0 <= x < 16 and 0 <= y < 16:
                self.cells[x, y] = tones[max(0, min(4, int(level)))], tones[0] if solid else None

    def relief(self, points, name, depth=3, strength=0.62, middle=2.75):
        """A rounded thing: each pixel lit by the slope of its height, that grows from the edge inwards."""
        points = set(points)
        height = {}
        for p in points:
            height[p] = min((math.hypot(p[0] - a, p[1] - b) for a in range(-1, 17) for b in range(-1, 17) if (a, b) not in points), default=depth)
            height[p] = min(depth, height[p])
        at = lambda x, y: height.get((x, y), 0)
        for x, y in points:
            slope = at(x + 1, y) - at(x - 1, y) + at(x, y + 1) - at(x, y - 1)
            self.set([(x, y)], name, max(1, min(4, round(middle + strength * slope))))

    def text(self, rows, legend, top=0, mirror=False):
        """Pixels written as letters: legend gives the material and tone of each. A mirrored half is a little darker on the right."""
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c in legend:
                    name, level = legend[c]
                    self.set([(x, y + top)], name, level)
                    if mirror:
                        self.set([(15 - x, y + top)], name, max(1, level - (x < 6)))

    def image(self):
        out = Image.new('RGBA', (16, 16))
        for (x, y), (color, dark) in self.cells.items():
            out.putpixel((x, y), tuple(color) + (255,))
        for (x, y), (color, dark) in self.cells.items():
            for a, b in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if dark and 0 <= a < 16 and 0 <= b < 16 and (a, b) not in self.cells:
                    out.putpixel((a, b), tuple(dark) + (255,))
        return out


def cells(*rows):
    return {(x, y) for y, row in enumerate(rows) for x, c in enumerate(row) if c != '.'}


def disc(cx, cy, r):
    return {(x, y) for x in range(16) for y in range(16) if math.hypot(x - cx, y - cy) <= r}


def line(a, b, n=40):
    return [(a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n) for i in range(n + 1)]


def dots(points):
    return {(round(x), round(y)) for x, y in points}


def thick(points, r):
    return {(x, y) for x in range(16) for y in range(16) if any(math.hypot(x - a, y - b) <= r for a, b in points)}


def slant(us, vs):
    """Along the diagonal towards the upper right (u) and across it (v, downwards)."""
    return {((u + v) // 2, 15 - (u - v) // 2) for u in us for v in vs if (u + v) % 2 == 0}


def dice(name):
    return random.Random(zlib.crc32(name.encode()))


# ---- what monsters leave

def materials():
    made = {}

    hide = Icon()
    hide.relief(cells('', '.xxx......xxx', '.xxxxx..xxxxx', '..xxxxxxxxxxx', '...xxxxxxxxx', '...xxxxxxxxx', '...xxxxxxxxx', '....xxxxxxxx', '...xxxxxxxxx', '...xxxxxxxxx',
                      '..xxxxxxxxxxx', '.xxxxxxxxxxxxx', '.xxxx.xxx.xxxx', '.xx....x...xx'), 'zombie', 3, 0.5)
    hide.set({(5, 6), (6, 5), (8, 9), (9, 9), (9, 10)}, 'zombie', 1)
    hide.set({(4, 4), (4, 6), (4, 8), (10, 4), (10, 6), (10, 8)}, 'bone', 3)  # Stitches.
    hide.set({(7, 7), (7, 8)}, 'red', 2)
    made['tough_hide'] = hide

    bone = Icon()
    bone.relief(thick(line((4.5, 10.5), (10.5, 4.5)), 1.45) | disc(2.8, 10.6, 1.6) | disc(4.6, 12.4, 1.6) | disc(10.4, 2.7, 1.6) | disc(12.3, 4.6, 1.6), 'bone', 2, 0.75)
    bone.set({(7, 7), (8, 8)}, 'bone', 1)
    bone.set({(7, 8)}, 'bone', 2)
    made['dense_bone'] = bone

    chitin = Icon()
    shell = {(x, y) for x in range(16) for y in range(16) if ((x - 7.5) / 5.6) ** 2 + ((y - 7.6) / (6.4 if y > 7 else 6.1)) ** 2 <= 1}
    chitin.relief(shell, 'spider', 4, 0.6)  # The back of a beetle: a shield and two wing cases with ridges.
    chitin.set({p for p in shell if p[1] == 5 + (abs(p[0] - 7.5) > 3)}, 'spider', 0)
    chitin.set({(x, y) for x, y in shell if x in (7, 8) and y > 5}, 'spider', 1)
    chitin.set({(x, y) for x, y in shell if x in (4, 11) and 7 < y < 12}, 'spider', 1)
    chitin.set({(5, 3), (6, 3), (5, 7), (5, 8), (5, 9)}, 'spider', 4)
    chitin.set({(9, 8), (10, 8), (9, 9), (5, 11), (6, 11), (9, 11)}, 'red', 4)
    chitin.set({(1, 6), (0, 5), (1, 10), (0, 11), (14, 6), (15, 5), (14, 10), (15, 11), (2, 13), (13, 13), (5, 1), (4, 0), (10, 1), (11, 0)}, 'spider', 1, False)
    made['chitin'] = chitin

    gland = Icon()
    gland.relief(thick(line((8, 6), (6, 2)), 0.9) | thick(line((9, 6), (12, 3)), 0.9), 'red', 1)
    gland.relief(disc(7.8, 9.3, 4.7), 'creeper', 4, 0.6)
    gland.set({(8, 9), (9, 9), (8, 10), (9, 10), (10, 10), (9, 11), (10, 9)}, 'gold', 4)
    gland.set({(7, 10), (8, 11), (10, 11), (9, 8), (11, 10)}, 'creeper', 4)
    gland.set({(5, 11), (6, 12), (11, 7), (11, 8)}, 'creeper', 1)
    gland.set({(5, 7), (6, 6)}, 'page', 4)
    made['volatile_gland'] = gland

    veil = Icon()
    for x in range(16):  # A whirl torn out of the void.
        for y in range(16):
            dx, dy = x - 7.5, y - 7.5
            far, angle = math.hypot(dx, dy), math.atan2(dy, dx)
            if far > 5.6 + 1.1 * math.sin(angle * 3 + 0.6):
                continue
            wave = math.sin(angle * 2 - far * 1.15 + 1)
            veil.set([(x, y)], 'enderman', 1 if wave < -0.35 else 2 if wave < 0.35 else 3 if wave < 0.85 else 4)
    veil.set(disc(7.5, 7.5, 1.2), 'enderman', 0)
    veil.set({(7, 7), (8, 7)}, 'enderman', 4)
    made['void_membrane'] = veil

    ember = Icon()
    ember.relief(cells(*[''] * 9, '...xxxx.xxx', '..xxxxxxxxxx', '..xxxxxxxxxxx', '..xxxxxxxxxxx', '...xxxxxxxxx'), 'dark', 2, 0.6, 2)
    flame = cells('', '.......x', '.......xx', '....x..xx', '....x.xxx.x', '....xxxxx.xx', '...xxxxxxxxx', '...xxxxxxxxxx', '...xxxxxxxxxx', '...xxxxxxxxx', '....xxxxxxx')
    for x, y in flame:
        near = math.hypot((x - 7.5) * 1.1, (y - 9.5) * 0.75)
        name, level = ('page', 4) if near < 1.7 else ('blaze', 4) if near < 3 else ('blaze', 3) if near < 4.4 else ('red', 4)
        ember.set([(x, y)], name, level)
    ember.set({(4, 11), (5, 12), (8, 12), (9, 11), (10, 12)}, 'blaze', 4)
    made['living_ember'] = ember

    core = Icon()
    core.relief(disc(7.5, 7.5, 5.6), 'slime', 4, 0.62)
    core.relief(disc(8.4, 8.6, 2.6), 'moss', 2, 0.7, 1.9)
    core.set({(8, 8), (9, 8), (8, 9)}, 'gold', 4)
    core.set({(9, 9)}, 'gold', 3)
    core.set({(4, 5), (5, 4), (5, 5), (4, 6), (6, 4)}, 'page', 4)
    core.set({(10, 11), (11, 10)}, 'slime', 4)
    made['viscous_core'] = core

    lock = Icon()
    strands = cells('', '......xx.xx', '.....xxxxxxx', '......xxxxx', '......xxxxx', '......xxxxx', '.....xxxxxxx', '....xxxxxxxxx', '...xxxx.xxxxxx', '...xxx..xx.xxx', '..xxx..xxx..xx', '..xx...xx...xx',
                    '..xx...xx..xx', '...xx...xx.x')
    for x, y in strands:
        lock.set([(x, y)], 'witch', (3, 1, 2, 4)[(x * 2 + y // 3 + (y > 7) * (x // 5)) % 4] if y > 5 else 2 + (x % 2))
    lock.set({(x, y) for x in range(6, 11) for y in (4, 5)}, 'gold', 3)
    lock.set({(6, 4), (7, 4)}, 'gold', 4)
    lock.set({(8, 4), (8, 5)}, 'creeper', 4)
    made['cursed_lock'] = lock

    wing = Icon()
    joint, tips = (2.5, 3), ((14, 5.5), (12, 10.8), (7.6, 13), (3.4, 12.6))
    skin = set()
    for a, b in zip(tips, tips[1:]):  # Skin between the fingers, hollowed at the rim.
        for i in range(41):
            t = i / 40
            rim = 1 - 0.5 * t * (1 - t)
            end = (joint[0] + (a[0] + (b[0] - a[0]) * t - joint[0]) * rim, joint[1] + (a[1] + (b[1] - a[1]) * t - joint[1]) * rim)
            skin |= dots(line(joint, end))
    for x, y in skin:
        wing.set([(x, y)], 'phantom', 3 if (x + y) < 11 else 2 if (x * 2 + y) % 7 else 1)
    for tip in tips:
        wing.set(dots(line(joint, tip)), 'phantom', 4)
    wing.set({(2, 2), (2, 3), (3, 3), (3, 2)}, 'bone', 3)
    wing.set({(1, 1), (2, 1)}, 'bone', 4)
    made['night_wing'] = wing

    spine = Icon()
    for x, y in slant(range(3, 27), range(-5, 6)):
        u, v = x + 15 - y, x + y - 15
        if abs(v) > min((u - 2) * 0.9, (28 - u) * 0.27):
            continue
        name = 'blaze' if u > 20 + v % 2 else 'guardian'
        spine.set([(x, y)], name, 4 if v in (-2, -1) else 3 if v < -2 else 2 if v < 3 else 1)
    spine.set(slant(range(5, 20), (0,)), 'guardian', 1)
    spine.set({(5, 8), (6, 7), (7, 6)}, 'page', 4)
    spine.set(slant((8, 9, 14, 15), range(1, 4)), 'guardian', 1)
    made['prismatic_spine'] = spine

    withered = Icon()
    withered.relief(thick(line((4.5, 10.5), (10.5, 4.5)), 1.45) | disc(2.8, 10.6, 1.6) | disc(4.6, 12.4, 1.6) | disc(10.4, 2.7, 1.6) | disc(12.3, 4.6, 1.6), 'wither_skeleton', 2, 0.75, 2.5)
    withered.set({(6, 9), (7, 9), (7, 8), (8, 7), (9, 7), (11, 3)}, 'dark', 0)
    withered.set({(8, 8), (9, 6), (3, 12)}, 'enderman', 3)
    made['withered_bone'] = withered

    sinew = Icon()
    for i in range(120):  # Three turns of a twisted cord.
        a = i / 120 * 2 * math.pi
        for r, shift in ((4.9, 0), (3.6, 0.3)):
            p = (round(7.5 + r * math.cos(a)), round(7 + r * 0.92 * math.sin(a)))
            sinew.set([p], 'troll', (4, 3, 2)[int(a * 5 + shift * 9) % 3] - (r < 4 and p[1] < 7))
    sinew.set(dots(line((10, 11), (13, 14))) | dots(line((11, 10), (14, 12))), 'troll', 3)
    sinew.set({(5, 11), (6, 12), (5, 12), (4, 10), (5, 10)}, 'strap', 3)
    sinew.set({(4, 11)}, 'strap', 4)
    made['troll_sinew'] = sinew
    return {name: icon.image() for name, icon in made.items()}


# The look of what is inside each flask, five by three: x dark, l bright, r its other colour, w white.
FACES = {'zombie': ('.....', 'x...x', '.xx..'), 'skeleton': ('x...x', 'x.x.x', '.xxx.'), 'spider': ('r.r.r', 'r...r', '.....'), 'creeper': ('x...x', '..x..', '.x.x.'),
         'enderman': ('.....', 'rl.lr', '.....'), 'blaze': ('.w.w.', '.....', '.www.'), 'slime': ('x...x', '.....', '..x..'), 'witch': ('.r.r.', '..x..', '.xx..'),
         'phantom': ('r...r', '.r.r.', '.....'), 'guardian': ('.www.', 'wrxrw', '.www.'), 'wither_skeleton': ('w...w', '..x..', 'x.x.x'), 'troll': ('r...r', '..x..', 'w...w')}


def essence(prey):
    flask, m = Icon(), prey
    flask.set({(x, y) for x in (6, 7, 8, 9) for y in (1, 2)}, 'wood', 3)
    flask.set({(6, 1), (7, 1)}, 'wood', 4)
    flask.set({(9, 1), (9, 2), (8, 2)}, 'wood', 2)
    flask.set({(x, 3) for x in range(5, 11)}, 'gold', 3)
    flask.set({(5, 3), (6, 3)}, 'gold', 4)
    flask.set({(10, 3)}, 'gold', 2)
    flask.set({(6, 4), (6, 5)}, 'glass', 4)
    flask.set({(7, 4), (8, 4), (7, 5), (8, 5)}, 'glass', 3)
    flask.set({(9, 4), (9, 5)}, 'glass', 2)
    body = disc(7.5, 9.7, 4.75)
    flask.relief(body, 'glass', 2, 0.5, 3)
    inside = {p for p in disc(7.5, 9.9, 3.9) if p[1] > 6}
    for x, y in inside:
        far = math.hypot(x - 7.5, y - 10.4)
        flask.set([(x, y)], m, 4 if y == 7 else 3 if far < 3 else 2)
    for y, row in enumerate(FACES[prey]):
        for x, c in enumerate(row):
            if c != '.':
                color = {'x': R[m][0], 'l': (255, 236, 255), 'r': SECOND[prey], 'w': (250, 250, 240)}[c]
                flask.cells[5 + x, 9 + y] = color, None
    flask.set({(4, 8), (4, 9), (5, 7)}, 'glass', 4)
    flask.cells[4, 8] = (255, 255, 255), R['glass'][0]
    flask.set({(11, 11), (10, 12)}, 'glass', 3)
    return flask.image()


# ---- tools and weapons, with the points of the parts that take the colour of each essence

def tools():
    made, parts = {}, {}

    knife = Icon()
    for x, y in slant(range(12, 29), range(-3, 5)):
        u, v = x + 15 - y, x + y - 15
        upper = -1 if u < 23 else -2
        lower = 2 if 14 <= u <= 21 else 1 if u < 25 else 0 if u < 27 else -1
        if upper <= v <= lower:
            knife.set([(x, y)], 'iron', 4 if v == lower else 2 if v == upper else 3)
    knife.set(slant(range(3, 11), range(-1, 2)), 'bone', 3)
    knife.set(slant(range(3, 11), (1,)), 'bone', 2)
    knife.set(slant((5, 6, 8, 9), range(-1, 2)), 'strap', 3)
    knife.set(slant((10, 11), range(-2, 3)), 'gold', 3)
    knife.set(slant((10, 11), (-2, -1)), 'gold', 4)
    made['hunting_knife'] = knife

    book = Icon()
    book.text(('', '...DDDDDDDDDD', '..ByyCCCCCCyyA', '..ByCCCCCCCCyA', '..BCCCzzzzCCCA', '..ACCzggggzCCA', '..BCzgGxxGgzCA', '..BCzgGxxGgzCA', '..ACCzggggzCCA', '..BCCCzzzzCCCA', '..ByCCCCCCCCyA',
               '..ByyCCCCCCyyA', '..Bqppppppppq', '...qqpqprrqpq', '........rr'),
              {'A': ('red', 1), 'B': ('red', 2), 'C': ('red', 3), 'D': ('red', 4), 'y': ('gold', 4), 'z': ('gold', 2), 'g': ('creeper', 3), 'G': ('creeper', 4), 'x': ('dark', 0),
               'p': ('page', 4), 'q': ('page', 2), 'r': ('phantom', 3)})
    made['bestiary'] = book

    sword = Icon()
    edge = set()
    for x, y in slant(range(11, 29), range(-3, 5)):
        u, v = x + 15 - y, x + y - 15
        half = 2 if u < 25 else 1 if u < 27 else 0
        if abs(v) <= half:
            sword.set([(x, y)], 'iron', {-2: 4, -1: 4, 0: 2, 1: 3, 2: 3}[v])
        if v == half and u > 12 or v == 3 and u % 6 == 1 and u < 25:  # The other edge is made of teeth.
            edge.add((x, y))
    for x, y in edge:
        sword.set([(x, y)], 'bone', 4 if (x + y - 15) < 3 else 3)
    sword.set(slant(range(4, 9), range(-1, 2)), 'strap', 3)
    sword.set(slant((5, 8), range(-1, 2)), 'strap', 1)
    guard = slant((9, 10), range(-4, 5)) | slant((11, 12), (-5, 5, -4, 4)) | slant((13, 14), (-5, 5))
    sword.set(guard, 'bone', 3)
    sword.set({p for p in guard if p[0] + p[1] - 15 > 1}, 'bone', 2)
    sword.set({p for p in guard if p[0] + p[1] - 15 < -2}, 'bone', 4)
    gem = slant((9, 10), (-1, 0, 1))
    sword.set(gem, 'red', 3)
    sword.set(slant((10,), (0,)), 'red', 4)
    pommel = slant((2, 3), range(-1, 2))
    sword.set(pommel, 'gold', 3)
    made['hunter_sword'], parts['hunter_sword'] = sword, (edge, gem, pommel)

    staff = Icon()
    for x, y in slant(range(2, 18), (-1, 0, 1)):
        u, v = x + 15 - y, x + y - 15
        staff.set([(x, y)], 'wood', (4 if v < 0 else 3 if v == 0 else 2) - ((u + v * 2) % 6 == 0))
    band = slant((8, 9), range(-1, 2))
    staff.set(band, 'gold', 3)
    staff.set({(7, 12), (8, 12), (8, 13), (9, 14)}, 'red', 3)
    orb = disc(11, 4, 2.3)
    staff.relief(orb, 'creeper', 3, 0.6, 3)
    staff.cells[10, 3] = (255, 255, 255), None
    claws = {(8, 6), (8, 5), (8, 4), (8, 3), (9, 2), (9, 7), (10, 7), (11, 7), (12, 7), (13, 6), (9, 6)}
    staff.set(claws, 'bone', 3)
    staff.set({(8, 4), (8, 3), (9, 2), (8, 5)}, 'bone', 4)
    staff.set({(12, 7), (13, 6), (11, 7)}, 'bone', 2)
    made['hunter_staff'], parts['hunter_staff'] = staff, (orb, claws, band)

    for pull in range(4):
        # Like the bow of the game: it bulges to the upper left, where the arrow points, and the string comes back to the lower right.
        bow, name = Icon(), 'hunter_bow' + ('_pulling_%d' % (pull - 1) if pull else '')
        near, far = 1.6 + (0, 0.5, 1.1, 1.9)[pull], 14 - (0, 0.4, 0.7, 0.9)[pull]
        swell = 2.5 - (0, 0.3, 0.6, 0.9)[pull] * 0.5
        middle = (7.8, 9.4, 10.7, 12)[pull]
        for x, y in dots(line((far, near + 0.6), (middle, middle))) | dots(line((middle, middle), (near + 0.6, far))):
            bow.cells[x, y] = (222, 216, 200), None
        point = lambda t: tuple((1 - t) ** 2 * a + 2 * t * (1 - t) * swell + t * t * b for a, b in ((far, near), (near, far)))
        limb = {}
        for i in range(81):
            t = i / 80
            for p in thick([point(t)], 0.95):
                d = math.hypot(p[0] - point(t)[0], p[1] - point(t)[1])
                if p not in limb or d < limb[p][0]:
                    limb[p] = d, t
        for (x, y), (d, t) in limb.items():
            c = point(t)
            outer = (x - c[0]) + (y - c[1])
            bow.set([(x, y)], 'bone', 4 if outer < -0.35 else 2 if outer > 0.45 else 3)
        where = lambda *spans: {p for p, (d, t) in limb.items() if any(a <= t <= b for a, b in spans)}
        tips, grip, rings = where((0, 0.17), (0.83, 1)), where((0.42, 0.58)), where((0.29, 0.34), (0.66, 0.71))
        bow.set(grip, 'strap', 3)
        bow.set({p for p in grip if sum(p) > 2 * point(0.5)[0]}, 'strap', 2)
        bow.set(rings, 'gold', 3)
        if pull:
            start = (middle, middle)
            tip = (middle - 9.2, middle - 9.2)
            for x, y in dots(line(tip, start)):
                bow.cells[x, y] = R['wood'][4 if (x + y) % 4 else 3], None
            t = max(0, round(tip[0]))
            head = {(t, t), (t + 1, t), (t, t + 1), (t + 1, t + 1)}
            for p in head:
                bow.cells[p] = R['iron'][4 if p != (t + 1, t + 1) else 2], None
            m = round(middle)
            for p in ((m - 1, m - 2), (m - 2, m - 1), (m, m - 1), (m - 1, m)):
                bow.cells[p] = R['red'][4], None
            covered = dots(line(tip, start)) | head | {(m - 1, m - 2), (m - 2, m - 1), (m, m - 1), (m - 1, m)}
            tips, grip, rings = tips - covered, grip - covered, rings - covered
        made[name], parts[name] = bow, (tips, grip, rings)

    legend = {'1': ('hide', 1), '2': ('hide', 2), '3': ('hide', 3), '4': ('hide', 4), 'a': ('bone', 2), 'b': ('bone', 3), 'c': ('bone', 4), 'A': ('strap', 2), 'B': ('strap', 3),
              'f': ('fur', 2), 'g': ('fur', 3), 'h': ('fur', 4), 'y': ('gold', 4), 'x': ('dark', 0)}
    pieces = {
        'hunter_helmet': ('', 'c.......', 'cb...344', '.bb34443', '..b34433', '..333332', '..ABBBBy', '..3cb3cb', '..32bxbx', '..32xxxx', '..22xxxx', '..gfg...', '..fgf...'),
        'hunter_chestplate': ('', '..hhg...', '.44hhg..', '3443hhgg', '34433hhg', 'cbcb33hh', '3233cc3c', '22.3333b', '...3cc3c', '...2333b', '...23c3c', '...ABBBy', '...22333', '...12122'),
        'hunter_leggings': ('', '..ABBByy', '..343333', '..344333', '..34433.', '..34432.', '..3cb3..', '..cccb..', '..3bb2..', '..3432..', '..3432..', '..ABBA..', '..2322..', '..1211..'),
        'hunter_boots': ('', '', '.hghgh..', '.ghghf..', '..3443..', '..3c42..', '..34c2..', '..3c42..', '..ABBA..', '.34432..', '344432..', '3cb332..', '111111..')}
    for name, rows in pieces.items():
        icon = Icon()
        icon.text(rows, legend, 1, True)
        made[name] = icon
        find = lambda letters: {(a, y + 1) for y, row in enumerate(rows) for x, c in enumerate(row) if c in letters for a in (x, 15 - x)}
        parts[name] = find('abc'), find('AB'), find('y') if any('y' in row for row in rows) else find('f')
    images = {name: icon.image() for name, icon in made.items()}
    return images, {name: [accent(images[name], points) for points in spots] for name, spots in parts.items()}


def accent(image, points):
    """The {points} of an icon in grey, for the game to give them the colour of an essence, or of the plain material without one."""
    layer = Image.new('RGBA', (16, 16))
    points = [p for p in points if image.getpixel(p)[3]]
    lights = {p: max(image.getpixel(p)[:3]) for p in points}
    top = max(lights.values(), default=1)
    for p in points:
        light = int(255 * min(1, 0.12 + 0.88 * lights[p] / top))
        layer.putpixel(p, (light,) * 3 + (255,))
    return layer


# ---- the armour as it is worn

def wrap(out, u, v, w, h, d, paint):
    for name, x0, y0, fw, fh in ga.faces(u, v, w, h, d):
        for y in range(fh):
            for x in range(fw):
                c = paint(name, x, y, fw, fh)
                if c is not None:
                    out.putpixel((x0 + x, y0 + y), tuple(c) + (255,))


def cloth(inner):
    """Without essences: a hood with fangs, a fur collar, layered pads, bracers, a belt and boots with fur."""
    out = Image.new('RGBA', (64, 32))
    tone = lambda name, level: R[name][max(1, min(4, level))]
    side = lambda x, w: -1 if x in (0, w - 1) else 0

    def trousers(name, x, y, w, h):
        if name == 'bottom' or name != 'top' and y >= 9:
            return None
        if name == 'top':
            return tone('hide', 2)
        if y in (4, 5, 6) and name == 'front':
            return tone('bone', 4 if y == 4 else 3 if x < 3 else 2)
        if y in (4, 6):
            return tone('strap', 3)
        return tone('hide', 3 + side(x, w) - (y > 6) + (y == 1 and x == 1))

    def belt(name, x, y, w, h):
        if name in ('top', 'bottom') or y < 7:
            return None
        if y in (8, 9):
            return tone('gold', 4 if y == 8 else 3) if name == 'front' and x in (3, 4) else tone('strap', 4 if y == 8 else 2)
        return tone('hide', 3 + side(x, w) - (y > 9))

    def hood(name, x, y, w, h):
        if name == 'bottom':
            return None
        if name == 'top':
            return tone('bone', 4 if y % 3 == 0 else 2) if x in (3, 4) and y % 3 < 2 else tone('hide', 3 + (2 <= x <= 5) + side(x, w))
        if name == 'front' and y >= 3:
            if y in (3, 4) and x in (1, 6) or y == 3 and x in (2, 5):
                return tone('bone', 4 if y == 3 else 3)
            return None if x not in (0, 7) or y >= 7 else tone('hide', 2) if y < 6 else tone('fur', 3)
        if y >= 7:
            return None
        if y == 2:
            return tone('gold', 4) if name == 'front' and x in (3, 4) else tone('strap', 3 if x % 4 else 2)
        if y == 6:
            return tone('fur', 3 + (x % 3 == 0))
        return tone('hide', 4 - (y > 0) - (y > 3) + side(x, w))

    def jerkin(name, x, y, w, h):
        if name == 'top':
            return tone('fur', 3 + (x * 3 + y * 5) % 7 // 4)
        if name == 'bottom':
            return None
        if y < 2:
            return None if name == 'front' and y == 0 and 2 <= x <= 5 else tone('fur', 4 if y == 0 else 3 - (x % 3 == 1))
        if y == 10:
            return tone('gold', 4) if name == 'front' and x in (3, 4) else tone('strap', 3)
        if y == 11:
            return tone('hide', 2 + (x % 3 == 1))
        if name in ('front', 'back') and x in (3, 4):  # Lacing.
            return tone('bone', 4) if (y + x) % 2 else tone('hide', 1)
        if name == 'front' and y in (4, 6, 8) and x in (1, 2, 5, 6):
            return tone('bone', 4 if x in (1, 5) else 3)
        return tone('hide', 4 - (y > 3) - (y > 7) + side(x, w))

    def sleeve(name, x, y, w, h):
        if name == 'bottom':
            return None
        if name == 'top':
            return tone('hide', 4 - (x in (0, 3)))
        if y < 5:  # Two pads, the upper one over the other.
            if y in (2, 4):
                return tone('bone', 3 + side(x, w)) if y == 4 else tone('strap', 2)
            return tone('hide', (4 if y in (0, 3) else 3) + side(x, w))
        if 7 <= y <= 10:
            return tone('strap', 4 if y == 7 else 2 if y == 10 else 3 + side(x, w)) if y in (7, 10) or x not in (1, 2) else tone('hide', 3 if y == 8 else 2)
        return None

    def boot(name, x, y, w, h):
        if name == 'top' or name != 'bottom' and y < 7:
            return None
        if name == 'bottom':
            return tone('strap', 1)
        if y == 7:
            return tone('fur', 4 - (x == 2))
        if y == 11:
            return tone('strap', 1)
        return tone('bone', 3) if name == 'front' and (x + y) % 2 and x in (1, 2) else tone('strap', 4 - (y > 8) + side(x, w))

    if inner:
        wrap(out, 16, 16, 8, 12, 4, belt)
        wrap(out, 0, 16, 4, 12, 4, trousers)
    else:
        wrap(out, 0, 0, 8, 8, 8, hood)
        wrap(out, 16, 16, 8, 12, 4, jerkin)
        wrap(out, 40, 16, 4, 12, 4, sleeve)
        wrap(out, 0, 16, 4, 12, 4, boot)
    return out


def skin(prey, x, y, w, h, blotch):
    """How the hide of a monster covers a face {w} by {h} of the armour. {blotch} gives spots two pixels wide."""
    m, other = R[prey], ramp(SECOND[prey])
    edge = x in (0, w - 1)
    spot = blotch[(x // 2, y // 2)]
    last = y == h - 1
    if prey == 'zombie':  # Flesh in patches, sewn with thread.
        if x == w // 2 and h > 3:
            return R['bone'][3] if y % 2 else m[1]
        return other[2] if spot > 0.9 else m[2 if spot < 0.35 or edge else 3 if y else 4]
    if prey == 'skeleton':  # Ribs with shadow between them.
        return m[4 if not edge else 3] if y % 2 == 0 else R['dark'][1]
    if prey == 'spider':  # Black hair with red chevrons.
        reach = (y + abs(2 * x - w + 1) // 2) % 4
        return other[3] if reach == 0 else R['spider'][1] if reach == 1 else R['dark'][1 if edge else 0]
    if prey == 'creeper':
        return m[1 if spot < 0.18 else 2 if spot < 0.5 else 3 if spot < 0.8 else 4]
    if prey == 'enderman':  # Night with a violet glow from below.
        if (x * 5 + y * 3) % 11 == 0:
            return other[4]
        return m[2] if last else m[1] if y == h - 2 and x % 2 else ((38, 28, 50) if y == 0 else (24, 18, 32))
    if prey == 'blaze':  # Crust on top and fire underneath.
        depth = y - h * 0.3 - (0, 1.1, 0.3, 1.5)[x % 4] * h / 6
        return R['strap'][1 if edge else 2] if depth < 0 else R['red'][4] if depth < h * 0.17 else m[3] if depth < h * 0.4 else other[4]
    if prey == 'slime':  # Jelly that drips.
        drop = h * 0.55 + (0, 2, 1, 0)[x % 4] * h * 0.22
        return None if y > drop else m[1] if y > drop - 1 else m[4] if x % 4 == 1 and y < h * 0.5 else m[2 if edge else 3]
    if prey == 'witch':  # Folds of a robe with a green hem and gold stitches.
        return other[3] if last else R['gold'][3] if y == h - 2 and x % 2 == 0 and h > 3 else m[(3, 2, 1, 2)[x % 4]]
    if prey == 'phantom':  # Skin stretched between pale fingers.
        return m[4] if x % 4 == 0 else m[4] if last and x % 2 else m[(2, 3, 1)[x % 4 - 1] if y else 3]
    if prey == 'guardian':  # Rows of scales, and orange spines on the rim.
        if last and x % 2:
            return other[3]
        place = (x + (y // 2) * 2) % 4
        return m[4 if y % 2 == 0 and place in (1, 2) else 1 if y % 2 and place in (0, 3) else 3 if y % 2 == 0 else 2]
    if prey == 'wither_skeleton':  # Charred plates with a rim of ash.
        return (196, 198, 212) if y % 4 == 0 and x % 5 == 1 else m[3 if y % 4 == 0 else 0 if y % 4 == 3 else 1 if edge or spot < 0.4 else 2]
    # Slabs of a troll's hide, with a stripe of war paint.
    if y == h // 2 and h > 3:
        return R['red'][3 if x % 3 else 2]
    seam = (x + (y // 3) * 2) % 4 == 0
    return R['stone'][1 if seam or y % 3 == 2 else 4 if y % 3 == 0 else 3] if spot < 0.72 else R['moss'][3]


def dressed(prey, inner):
    """What the first essence makes of the armour: the hide on hood, pads, bracers, back, legs and boots, and the sign on the breast."""
    base, out, rng = cloth(inner), Image.new('RGBA', (64, 32)), dice(prey)
    blotch = {(x, y): rng.random() for x in range(8) for y in range(8)}
    m = R[prey]
    tones = {'d': m[1], 'm': m[2] if prey in ('skeleton',) else m[3], 'l': m[4], 'x': (18, 14, 22), 'w': (250, 248, 240), 'r': SECOND[prey]}

    def part(u, v, w, h, d, keep, rows):
        def paint(name, x, y, fw, fh):
            if not keep(name, x, y):
                return None
            start, height = rows if name not in ('top', 'bottom') else (0, fh)
            return skin(prey, x, y - start, fw, height, blotch)
        layer = Image.new('RGBA', (64, 32))
        wrap(layer, u, v, w, h, d, paint)
        for x in range(64):
            for y in range(32):
                if layer.getpixel((x, y))[3] and base.getpixel((x, y))[3]:
                    out.putpixel((x, y), layer.getpixel((x, y)))

    if inner:
        part(0, 16, 4, 12, 4, lambda n, x, y: n not in ('top', 'bottom') and y != 4 and not (n == 'front' and y in (5, 6)) and y != 6, (0, 9))
        return out
    part(0, 0, 8, 8, 8, lambda n, x, y: n == 'top' or n != 'bottom' and y < 2, (0, 2))
    part(0, 0, 8, 8, 8, lambda n, x, y: n not in ('top', 'bottom', 'front') and 3 <= y < 6, (3, 3))
    part(40, 16, 4, 12, 4, lambda n, x, y: n == 'top' or n != 'bottom' and y < 2, (0, 2))
    part(40, 16, 4, 12, 4, lambda n, x, y: n not in ('top', 'bottom') and y == 3, (2, 2))
    part(40, 16, 4, 12, 4, lambda n, x, y: n not in ('top', 'bottom') and y in (8, 9), (8, 2))
    part(0, 16, 4, 12, 4, lambda n, x, y: n not in ('top', 'bottom') and 8 <= y < 11, (8, 3))
    part(16, 16, 8, 12, 4, lambda n, x, y: n in ('back', 'left', 'right') and 2 <= y < 10, (2, 8))
    for y in range(22, 30):  # Dark under the sign, so that it stands out.
        for x in range(20, 28):
            out.putpixel((x, y), R['hide'][1 if x in (20, 27) or y in (22, 29) else 2] + (255,))
    for y, row in enumerate(SIGNS[prey]):
        for x, c in enumerate(row):
            if c != '.':
                out.putpixel((20 + x, 22 + y), tuple(tones[c]) + (255,))
    return out


def trims(studs, inner):
    """In grey, for the colours of the second essence (belt, brow and edges) and the third (studs)."""
    out = Image.new('RGBA', (64, 32))
    grey = lambda level: (level,) * 3

    def part(u, v, w, h, d, keep):
        wrap(out, u, v, w, h, d, lambda n, x, y, fw, fh: grey(255 if x % 3 != 2 else 205) if n not in ('top', 'bottom') and keep(n, x, y) else None)

    if inner:
        part(0, 16, 4, 12, 4, (lambda n, x, y: y == 5 and x in (1, 2) and n == 'front') if studs else (lambda n, x, y: y in (4, 6) and n != 'front'))
    elif studs:
        part(0, 0, 8, 8, 8, lambda n, x, y: n == 'front' and y == 2 and x in (3, 4))
        part(40, 16, 4, 12, 4, lambda n, x, y: y in (2, 4) and x % 2 == 1)
        part(16, 16, 8, 12, 4, lambda n, x, y: n == 'front' and y == 10 and x in (3, 4) or y == 11 and x % 3 == 1)
        part(0, 16, 4, 12, 4, lambda n, x, y: y == 10 and x in (1, 2) and n != 'front')
    else:
        part(0, 0, 8, 8, 8, lambda n, x, y: y == 2 and not (n == 'front' and x in (3, 4)))
        part(40, 16, 4, 12, 4, lambda n, x, y: y in (7, 10))
        part(16, 16, 8, 12, 4, lambda n, x, y: y == 10 and not (n == 'front' and x in (3, 4)))
        part(0, 16, 4, 12, 4, lambda n, x, y: y == 7)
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


# ---- the table

def table():
    made, rng = {}, dice('table')

    def new(name, paint):
        image = Image.new('RGBA', (16, 16))
        for y in range(16):
            for x in range(16):
                image.putpixel((x, y), tuple(paint(x, y)) + (255,))
        made['hunter_table_' + name] = image
        return image

    grain = {(x, y): rng.random() for x in range(16) for y in range(16)}

    def planks(x, y):
        row = y % 4
        level = 1 if row == 3 or x == (3, 11, 6, 13)[y // 4] and row < 3 else 4 if row == 0 and grain[x // 3, y] > 0.35 else 3 if grain[x // 4, y] > 0.3 else 2
        return R['wood'][level]

    def top(x, y):
        if x in (0, 15) or y in (0, 15):
            return R['wood'][4 if x == 0 or y == 0 else 2]
        if x in (1, 14) or y in (1, 14):
            return R['iron'][3] if (x, y) in ((1, 1), (14, 1), (1, 14), (14, 14)) else R['wood'][1]
        rim = x in (2, 13) or y in (2, 13)
        if rim:  # A mat of leather with a seam.
            return R['bone'][3] if (x + y) % 2 == 0 else R['strap'][2]
        return R['strap'][2 if grain[x // 2, y // 2] < 0.2 else 4 if grain[x // 2, y // 2] > 0.85 else 3]

    image = new('top', top)
    for x, y in ((5, 5), (6, 6), (7, 7), (10, 9), (9, 10), (8, 11)):  # Cuts.
        image.putpixel((x, y), R['strap'][1] + (255,))
    for x, y in ((9, 4), (10, 4), (10, 5), (11, 6), (4, 10)):
        image.putpixel((x, y), R['red'][2] + (255,))
    new('wood', planks)
    # A pelt that hangs: hair in locks, darker towards the end.
    new('hide', lambda x, y: R['fur'][max(1, min(4, 4 - y // 5 - (grain[x, y // 3] < 0.35) + (grain[x, y // 3] > 0.85)))])

    # The things on it, each in its corner: skull (0,0 8x8), glass (8,0 4x8), blade (12,0 4x8), candle (0,8 4x8), flame (4,8 4x4), handle (8,8 4x8).
    def props(x, y):
        if x < 8 and y < 8:
            face = ('.cccccc.', 'cccccccc', 'cxxccxxc', 'cxrccrxc', 'cccxxccc', '.cccccc.', 'xcxcxcxc', 'cxcxcxcx')[y][x]
            return {'c': R['bone'][4 if y < 2 else 3 if x < 6 else 2], '.': R['bone'][3], 'x': R['dark'][0], 'r': R['red'][4]}[face]
        if y < 8:
            return (R['glass'][4] if y < 2 else R['creeper'][4 if x == 8 else 3 if x < 11 else 2]) if x < 12 else R['iron'][4 if x == 12 else 3 if x < 15 else 2]
        if x < 4:
            return R['page'][4 if x == 0 or y == 8 else 3 if x < 3 else 2]
        if x < 8:
            return R['gold'][4] if y < 12 else R['page'][4]
        return R['strap'][3 if y % 3 else 1]
    new('props', props)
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
    parts = ('hunter_sword', 'hunter_staff') + tuple('hunter_' + piece for piece in PIECES)
    three = lambda name: {'layer%d' % i: 'medievalrpg:item/%s_part_%d' % (name, i) for i in (1, 2, 3)}
    for name in names:
        if '_pulling_' in name:
            continue
        dump('%s/models/item/%s.json' % (ra.ASSETS, name), {'parent': 'minecraft:item/' + ('handheld' if name in held else 'generated'),
                                                         'textures': dict({'layer0': 'medievalrpg:item/' + name}, **(three(name) if name in parts else {}))})
    for i in range(3):
        dump('%s/models/item/hunter_bow_pulling_%d.json' % (ra.ASSETS, i), {'parent': 'medievalrpg:item/hunter_bow', 'textures': dict({'layer0': 'medievalrpg:item/hunter_bow_pulling_%d' % i}, **three('hunter_bow_pulling_%d' % i))})
    bow = {'parent': 'minecraft:item/bow', 'textures': dict({'layer0': 'medievalrpg:item/hunter_bow'}, **three('hunter_bow')),
           'overrides': [{'predicate': dict({'pulling': 1}, **({'pull': pull} if pull else {})), 'model': 'medievalrpg:item/hunter_bow_pulling_%d' % i}
                         for i, pull in enumerate((0, 0.65, 0.9))]}
    dump(ra.ASSETS + '/models/item/hunter_bow.json', bow)
    dump(ra.ASSETS + '/models/item/hunter_table.json', {'parent': 'medievalrpg:block/hunter_table'})
    def thing(x0, y0, z0, x1, y1, z1, u, v, w, h, front=None):
        """Something on the table: its piece of the picture on every side, and {front} on the one that looks to whoever works."""
        piece = {'texture': '#props', 'uv': [u, v, u + w, v + h]}
        faces = {n: piece for n in ('north', 'south', 'east', 'west', 'up', 'down')}
        return {'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': dict(faces, **({'north': {'texture': '#props', 'uv': front}} if front else {}))}

    legs = [box(x, 0, z, x + 3, 11, z + 3, '#wood') for x in (1, 12) for z in (1, 12)]
    names = ('top', 'wood', 'hide', 'props')
    dump(ra.ASSETS + '/models/block/hunter_table.json', {
        'parent': 'minecraft:block/block', 'textures': dict({n: 'medievalrpg:block/hunter_table_' + n for n in names}, particle='medievalrpg:block/hunter_table_wood'),
        'elements': [box(0, 11, 0, 16, 14, 16, '#wood', '#top')] + legs + [
            box(2, 3, 2, 14, 5, 14, '#wood'), box(4, 4, 0.5, 12, 11, 1.5, '#hide'),
            thing(1.5, 14, 9.5, 6.5, 19, 14.5, 1, 0, 6, 1, [0, 0, 8, 8]), thing(12, 14, 11, 14, 18, 13, 0, 8, 4, 8), thing(12.5, 18, 11.5, 13.5, 19.5, 12.5, 4, 8, 4, 4),
            thing(9, 14, 11.5, 11, 17, 13.5, 8, 0, 4, 8), thing(9.5, 14, 3, 10.5, 14.5, 8, 12, 0, 4, 8), thing(9.5, 14, 8, 10.5, 15, 11, 8, 8, 4, 8)]})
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
    layers = armour_layers()
    gear, parts = tools()
    items = dict(materials(), **{'essence_' + prey: essence(prey) for prey in PREY}, **gear)
    blocks = table()
    for name, image in items.items():
        image.save('%s/textures/item/%s.png' % (ra.ASSETS, name))
    for name, image in blocks.items():
        image.save('%s/textures/block/%s.png' % (ra.ASSETS, name))
    for name, layer in layers.items():
        layer.save('%s/textures/models/armor/%s.png' % (ra.ASSETS, name))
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
