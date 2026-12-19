"""Low-poly models of the eight races, for villagers and players, man and woman, with every look a player can choose.

Each model is boxes on the bones of a humanoid (head, body, arms, legs) plus pieces hung on them: ears, noses, tusks,
tails, and every optional piece of the look as a group of bones the game shows or hides:

  style      hair styles: a hair layer half a pixel larger than the head, plus long hair, braids, buns, crests...
  beard      beards and moustaches (one empty choice for races without them)
  nose       noses (the beastfolk's muzzles)
  ears       ears
  accessory  earrings, headband, eye patch, circlet, necklace, scarf, horns...
  outfit     clothes: the race's everyday clothes (villagers) and one outfit per class, a layer over the body, arms
             and legs a quarter of a pixel larger, plus the class's own piece (a mage's hat, an archer's quiver...)

The face is painted in the game from stamps: eyes, brows, mouth and marks (scars, freckles, paint) drawn over the
bare face of the head. Every texel whose colour the player chooses (skin, hair, eyes, both cloths, the colour of
marks) is in a mask; the game paints the chosen colours over it.

From this one description the script writes:

  art/blockbench/<race>_<sex>.bbmodel           Blockbench project (Modded Entity, box UV)
  art/blockbench/previews/<race>.png            every outfit, front and back
  art/blockbench/previews/<race>_heads.png      every hair style, beard, nose, ear, accessory and face stamp
  textures/entity/race/<key>_base.png, _mask    the painted texture and its mask
  textures/entity/race/<key>_face.png, _mask    the face stamps, one row per kind
  client/model/RaceModelLayers.java             the boxes as Minecraft layer definitions, pivots, groups, face

Run from the project root: python3 tools/race_models.py [race ...]
"""
import base64, io, json, math, os, random, uuid, zlib
from multiprocessing import Pool
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ART = os.path.join(ROOT, 'art', 'blockbench')
TEXTURES = os.path.join(ROOT, 'src/main/resources/assets/medievalrpg/textures/entity/race')
JAVA = os.path.join(ROOT, 'src/main/java/rpg/medievalrpg/client/model/RaceModelLayers.java')
TW = 256  # texture width; the height grows from 256 to 512 when a model needs it
HAIR_INFLATE = 0.5
LAYER_INFLATE = 0.25  # clothes over the body, arms and legs

# The optional groups, in the order the game numbers them, and the letter their bones' names start with.
CATEGORIES = ('style', 'beard', 'nose', 'ears', 'accessory', 'outfit')
PREFIX = dict(style='s', beard='b', nose='n', ears='e', accessory='a', outfit='o')
# Outfit 0 is the race's everyday clothes; then one per class, in the catalogue's order.
CLASSES = ('warrior', 'knight', 'archer', 'ranger', 'assassin', 'mage', 'sorcerer', 'paladin', 'cleric', 'druid')

# =====================================================================================================================
# Geometry. Minecraft model space: pixels, y down, the model faces -z. The neck is at y = neck, the feet at y = 24.


class Box:
    """A box relative to its bone's pivot, painted as {part}: a key into the model's paint specs."""

    def __init__(self, x, y, z, w, h, d, part, inflate=0.0):
        assert all(float(v).is_integer() for v in (w, h, d)), (part, w, h, d)
        self.x, self.y, self.z, self.w, self.h, self.d = x, y, z, int(w), int(h), int(d)
        self.part, self.inflate = part, inflate
        self.u = self.v = 0


class Bone:
    def __init__(self, name, pivot, boxes, rotation=(0, 0, 0), parent=None):
        self.name, self.pivot, self.boxes, self.rotation, self.parent = name, pivot, boxes, rotation, parent


class Model:
    def __init__(self, key, s, paint, face):
        self.key, self.bones, self.paint, self.arm_length = key, s['bones'], paint, s['arm'][1]
        self.boxes = tuple(s['head']) + tuple(s['body']) + tuple(s['arm']) + tuple(s['leg'])
        self.groups = s['groups']  # category -> list of choices -> bone names
        self.face = face  # Face: anchors and stamps
        self.th = 256

    def hidden(self, look):
        """Bones not drawn with {look}: category -> chosen index (missing categories take choice 0)."""
        shown, every = set(), set()
        for category, choices in self.groups.items():
            for names in choices:
                every.update(names)
            if choices:
                shown.update(choices[look.get(category, 0) % len(choices)])
        return every - shown

    def count(self, category):
        return max(1, len(self.groups[category]))


def deg(*angles):
    return tuple(math.radians(a) for a in angles)


def humanoid(head, body, arm, leg):
    """head, body, arm, leg: (w, h, d); head, body and leg heights add up to 32, the height of a player model. The
    arms follow the vanilla layout (pivot a pixel outside the shoulder, the box a pixel past it) so held items and the
    first-person arm sit where Minecraft expects them."""
    hw, hh, hd = head
    bw, bh, bd = body
    aw, ah, ad = arm
    lw, lh, ld = leg
    assert hh + bh + lh == 32, (head, body, leg)
    neck = 24 - lh - bh
    leg_x = min(bw / 2 - lw / 2, lw / 2 + 0.5)
    return dict(neck=neck, head=head, body=body, arm=arm, leg=leg, groups={c: [] for c in CATEGORIES}, bones=[
        Bone('head', (0, neck, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, 'head')]),
        Bone('hat', (0, neck, 0), []),
        Bone('body', (0, neck, 0), [Box(-bw / 2, 0, -bd / 2, bw, bh, bd, 'body')]),
        Bone('right_arm', (-(bw / 2 + 1), neck + 2, 0), [Box(-(aw - 1), -2, -ad / 2, aw, ah, ad, 'arm')]),
        Bone('left_arm', (bw / 2 + 1, neck + 2, 0), [Box(-1, -2, -ad / 2, aw, ah, ad, 'arm')]),
        Bone('right_leg', (-leg_x, neck + bh, 0), [Box(-lw / 2, 0, -ld / 2, lw, lh, ld, 'leg')]),
        Bone('left_leg', (leg_x, neck + bh, 0), [Box(-lw / 2, 0, -ld / 2, lw, lh, ld, 'leg')]),
    ])


def arm_centre(s, side):
    """x of the arm box centre relative to the arm pivot."""
    aw = s['arm'][0]
    return 1 - aw / 2 if side == 'right' else aw / 2 - 1


def add(s, *bones):
    s['bones'].extend(bones)


SIDES = (('right', -1), ('left', 1))

# Pieces ---------------------------------------------------------------------------------------------------------------


def belt(s, row, part='belt'):
    """A belt bulging half a pixel around the body, its top {row} pixels below the neck."""
    bw, bh, bd = s['body']
    add(s, Bone('belt', (0, row, 0), [Box(-bw / 2, 0, -bd / 2, bw, 2, bd, part, 0.5)], parent='body'))


def skirt(s, top, length, part='skirt', flare=1, name='skirt'):
    """A skirt, robe or the tail of a tunic hung from the body at {top}, wider than the body by {flare} on each side."""
    bw, bh, bd = s['body']
    add(s, Bone(name, (0, top, 0), [Box(-bw / 2 - flare, 0, -bd / 2 - flare, bw + 2 * flare, length, bd + 2 * flare, part)],
                parent='body'))


def cloak(s, length, part='cloak', name='cloak', flare=1):
    bw, bh, bd = s['body']
    add(s, Bone(name, (0, 0, bd / 2 + (0.5 if flare > 1 else 0)), [Box(-bw / 2 - flare, 0, 0, bw + 2 * flare, length, 1, part)],
                deg(3, 0, 0), 'body'))


def hood(s, part='hood', name='hood'):
    """A hood lying on the shoulders, behind the neck."""
    bw, bh, bd = s['body']
    add(s, Bone(name, (0, 0, bd / 2), [Box(-3, -1, -1, 6, 3, 3, part)], deg(-10, 0, 0), 'body'))


def mantle(s, part='mantle', name='mantle'):
    """A fur mantle round the shoulders, over the top of the body and arms."""
    bw, bh, bd = s['body']
    add(s, Bone(name, (0, 0, 0), [Box(-bw / 2 - 1, -1, -bd / 2 - 1, bw + 2, 3, bd + 2, part)], parent='body'))


def pauldrons(s, part='pauldron', sides=('right', 'left'), name='pauldron', grow=1, height=3):
    aw, ah, ad = s['arm']
    for side in sides:
        cx = arm_centre(s, side)
        add(s, Bone(name + '_' + side, (cx, -2, 0),
                    [Box(-aw / 2 - grow / 2, -height / 2, -ad / 2 - grow / 2, aw + grow, height, ad + grow, part)],
                    deg(0, 0, 6 if side == 'right' else -6), side + '_arm'))


def bracers(s, part='bracer'):
    aw, ah, ad = s['arm']
    for side in ('right', 'left'):
        cx = arm_centre(s, side)
        add(s, Bone('bracer_' + side, (cx, ah - 8, 0), [Box(-aw / 2, 0, -ad / 2, aw, 3, ad, part, 0.3)], parent=side + '_arm'))


def boots(s, height, part='boot'):
    """Boot tops a little wider than the leg."""
    lw, lh, ld = s['leg']
    for side in ('right', 'left'):
        add(s, Bone('boot_' + side, (0, lh - height, 0), [Box(-lw / 2, 0, -ld / 2, lw, 2, ld, part, 0.35)], parent=side + '_leg'))


def muzzle(s, w, h, d, row, part='muzzle'):
    hw, hh, hd = s['head']
    add(s, Bone('muzzle', (0, -hh + row, -hd / 2), [Box(-w / 2, 0, -d, w, h, d, part)], parent='head'))


def brow_ridge(s, row):
    hw, hh, hd = s['head']
    add(s, Bone('brow', (0, -hh + row, -hd / 2), [Box(-hw / 2, 0, -1, hw, 2, 1, 'brow')], parent='head'))


def jaw(s, w, h, d, row):
    hw, hh, hd = s['head']
    add(s, Bone('jaw', (0, -hh + row, -hd / 2), [Box(-w / 2, 0, -d, w, h, d, 'jaw')], parent='head'))


def tusks(s, x, length, row, depth):
    """Tusks rising from the jaw in front of the face."""
    hw, hh, hd = s['head']
    for side, sign in SIDES:
        add(s, Bone('tusk_' + side, (sign * x, -hh + row, -hd / 2 - depth), [Box(-0.5, -length, 0, 1, length, 1, 'tusk')],
                    deg(-10, 0, sign * 8), 'head'))


def tail(s, base, tip):
    """A bushy tail: a thick base and a lighter tip, hanging down and back from the lower back."""
    bw, bh, bd = s['body']
    add(s, Bone('tail', (0, bh - 2, bd / 2), [Box(-1.5, -1.5, 0, 3, 3, base, 'tail'),
                                             Box(-1, -1, base, 2, 2, tip, 'tail_tip')], deg(-55, 0, 0), 'body'))


# =====================================================================================================================
# Painting. A part's paint spec maps each face to a grid of tokens (strings, one per row, as seen from outside) or a
# list of row tokens ('bands'). Tokens name palette colours; '.' is transparent.

TOKENS = {
    # token: (palette key, brightness, texture)
    's': ('skin', 1.0, 'skin'), 'S': ('skin', 0.86, 'skin'), 'X': ('skin', 0.66, 'skin'), 'r': ('blush', 1.0, 'skin'),
    'l': ('lip', 1.0, 'skin'), 'm': ('skin', 0.58, 'flat'),
    'H': ('hair', 1.0, 'hair'), 'h': ('hair', 0.78, 'hair'), 'b': ('hair', 0.62, 'flat'), 'y': ('hair', 1.18, 'hair'),
    'W': ('sclera', 1.0, 'flat'), 'E': ('eye', 1.0, 'flat'), 'e': ('eye', 0.7, 'flat'), 'P': ('pupil', 1.0, 'flat'),
    'G': ('eye', 1.1, 'flat'), 'k': ('ink', 1.0, 'flat'), 't': ('tooth', 1.0, 'flat'), 'B': ('bone', 1.0, 'flat'),
    'C': ('cloth', 1.0, 'cloth'), 'c': ('cloth', 0.78, 'cloth'), 'D': ('cloth2', 1.0, 'cloth'), 'd': ('cloth2', 0.78, 'cloth'),
    'T': ('trim', 1.0, 'cloth'), 'u': ('trim', 0.75, 'cloth'), 'A': ('apron', 1.0, 'cloth'),
    'L': ('leather', 1.0, 'leather'), 'K': ('leather', 0.68, 'leather'), 'R': ('rope', 1.0, 'cloth'),
    'M': ('metal', 1.0, 'metal'), 'N': ('metal', 0.7, 'metal'), 'g': ('gold', 1.0, 'metal'), 'j': ('gem', 1.0, 'flat'),
    'F': ('fur', 1.0, 'fur'), 'f': ('fur_light', 1.0, 'fur'), 'O': ('fur', 0.7, 'fur'), 'o': ('fur_light', 0.82, 'fur'),
    'p': ('paint', 1.0, 'flat'), 'Q': ('cloak', 1.0, 'cloth'), 'q': ('cloak', 0.75, 'cloth'), 'n': ('nail', 1.0, 'flat'),
}


def grid(*rows):
    return list(rows)


def fill(token, w, h):
    return [token * w for _ in range(h)]


def bands_grid(bands, w):
    return [token * w for token in bands]


def overlay(base, patch, x=0, y=0):
    """Copies the non-space characters of {patch} onto {base} at x, y."""
    out = [list(row) for row in base]
    for j, row in enumerate(patch):
        for i, ch in enumerate(row):
            if ch != ' ' and 0 <= y + j < len(out) and 0 <= x + i < len(out[0]):
                out[y + j][x + i] = ch
    return [''.join(row) for row in out]


def mirror_fill(row, w):
    """A row given for the left half (and middle) made symmetric across width {w}."""
    half = row[:(w + 1) // 2]
    return half + half[:w // 2][::-1]


def strands(w, h, tips=2, seed=0):
    """Long hair seen from behind: darker strands down whole columns, ragged ends over the last {tips} rows."""
    rng = random.Random(seed)
    cols = ''.join('h' if rng.random() < 0.3 else 'H' for _ in range(w))
    rows = [cols] * (h - tips)
    for t in range(tips):
        rows.append(''.join(c if rng.random() > 0.35 * (t + 1) else 'b' for c in cols.replace('H', 'h')))
    return rows


def sym(*rows, w):
    return [mirror_fill(row, w) for row in rows]


class Spec:
    """How to paint one part: a grid per face, or bands for the vertical faces without a grid."""

    def __init__(self, bands=None, front=None, back=None, side=None, top=None, bottom=None, right=None, left=None):
        self.bands, self.front, self.back, self.side = bands, front, back, side
        self.top, self.bottom, self.right, self.left = top, bottom, right, left

    def face(self, name, w, h):
        """The face's grid: {w} columns by {h} rows, as seen from outside."""
        explicit = {'front': self.front, 'back': self.back, 'top': self.top, 'bottom': self.bottom,
                    'right': self.right, 'left': self.left}[name]
        if explicit is None and name in ('right', 'left') and self.side is not None:
            # The side grid is drawn as seen from the right: back on the left, front on the right.
            explicit = self.side if name == 'right' else [row[::-1] for row in self.side]
        if explicit is None:
            if name in ('top', 'bottom'):
                token = self.bands[0 if name == 'top' else -1] if self.bands else '.'
                explicit = fill(token, w, h)
            else:
                # Bands longer than the face are cut, shorter ones go on with their last row.
                bands = (list(self.bands) + [self.bands[-1]] * h)[:h] if self.bands else None
                explicit = bands_grid(bands, w) if bands else fill('.', w, h)
        if isinstance(explicit, str):
            explicit = fill(explicit, w, h)
        assert len(explicit) == h and all(len(row) == w for row in explicit), (name, w, h, explicit)
        return explicit


def hexc(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def shade(c, f):
    return tuple(max(0, min(255, int(round(v * f)))) for v in c)


def texel(token, kind_noise, fx, fy, face, rng):
    """The palette key of a token and how much lighter or darker this texel is than that colour."""
    key, bright, kind = TOKENS[token]
    f = bright
    # Light from above: top faces brighter, vertical faces fade towards their bottom.
    if face == 'top':
        f *= 1.06
    elif face == 'bottom':
        f *= 0.8
    else:
        f *= 1.03 - 0.09 * fy
    n = kind_noise
    if kind == 'skin':
        f *= 1 + rng.uniform(-0.015, 0.015)
    elif kind == 'hair':
        f *= 1 + n * 0.09 + rng.uniform(-0.03, 0.03)
    elif kind == 'fur':
        f *= 1 + n * 0.08 + rng.uniform(-0.035, 0.035)
    elif kind == 'cloth':
        f *= 1 + rng.uniform(-0.035, 0.035)
    elif kind == 'leather':
        f *= 1 + rng.uniform(-0.06, 0.05)
    elif kind == 'metal':
        f *= 1.12 - 0.22 * fy + rng.uniform(-0.03, 0.03)
    return key, f


def strand_noise(seed, column):
    """Hair and fur strands: each column a little lighter or darker, the same all down the strand."""
    return random.Random(seed * 1009 + column).uniform(-1, 1)


def box_size(box):
    return box.w, box.h, box.d


def faces_of(box):
    """Each face: (name, u, v, width, height) in the texture, following Minecraft's box UV layout."""
    w, h, d = box_size(box)
    u, v = box.u, box.v
    return [('top', u + d, v, w, d), ('bottom', u + d + w, v, w, d), ('right', u, v + d, d, h),
            ('front', u + d, v + d, w, h), ('left', u + d + w, v + d, d, h), ('back', u + 2 * d + w, v + d, w, h)]


def paint_texel(px, mx, x, y, token, noise, fx, fy, face, rng, palette, custom):
    key, f = texel(token, noise, fx, fy, face, rng)
    px[x, y] = shade(palette[key], f) + (255,)
    if key in custom:
        mx[x, y] = (custom[key], max(0, min(255, round(f * 128))), 0, 255)


def paint(model, palette, seed, custom):
    """The texture painted with {palette}, and its mask: for every texel whose palette key the player chooses
    ({custom}: key -> channel), red is the channel and green the brightness factor times 128."""
    rng = random.Random(seed)
    img = Image.new('RGBA', (TW, model.th), (0, 0, 0, 0))
    mask = Image.new('RGBA', (TW, model.th), (0, 0, 0, 0))
    px = img.load()
    mx = mask.load()
    for bone in model.bones:
        for b, box in enumerate(bone.boxes):
            spec = model.paint[box.part]
            for name, u, v, fw, fh in faces_of(box):
                rows = spec.face(name, fw, fh)
                for j in range(fh):
                    for i in range(fw):
                        token = rows[j][i]
                        if token in '. ':
                            continue
                        noise = strand_noise(seed + b * 31 + zlib.crc32(name.encode()) % 97, i)
                        paint_texel(px, mx, u + i, v + j, token, noise, i / max(1, fw - 1), j / max(1, fh - 1), name, rng,
                                    palette, custom)
    return img, mask


# =====================================================================================================================
# Templates shared by several races.

def arm_spec(ah, sleeve='C', cuff='T', hand='s', hand_rows=3, cuff_rows=1, bare_rows=0, extra=None):
    """Sleeve down the arm, a cuff, then the hand. {bare_rows} of skin between cuff and hand (short sleeves)."""
    rows = []
    sleeve_rows = ah - hand_rows - cuff_rows - bare_rows
    rows += [sleeve] * sleeve_rows + [cuff] * cuff_rows + ['s'] * bare_rows + [hand] * hand_rows
    if extra:
        for index, token in extra.items():
            rows[index] = token
    return Spec(bands=rows, bottom=hand)


def leg_spec(lh, top='D', boot='K', boot_rows=4, cuff='L', hem=None, hem_rows=0, sole='k', front=None):
    rows = [hem] * hem_rows + [top] * (lh - hem_rows - boot_rows) + [cuff] + [boot] * (boot_rows - 1)
    return Spec(bands=rows, bottom=sole, front=front)


def bare_leg_spec(lh, top, top_rows, skin='s', foot='S', toes='n'):
    rows = [top] * top_rows + [skin] * (lh - top_rows - 1) + [foot]
    return Spec(bands=rows, bottom=foot)


def tunic_body(w, h, d, belt_row, cloth='C', trim='T', neck='V', laces=True, skin='s', under=None):
    """A tunic: a trimmed neckline at the top front, lacing down the chest, optionally another colour under the belt."""
    front = [list(cloth * w) for _ in range(h)]
    mid = (w - 1) / 2
    if neck == 'V':
        # Two rows of skin narrowing down, edged with trim.
        for row, half in ((0, 1.5), (1, 0.5)):
            for i in range(w):
                if abs(i - mid) <= half:
                    front[row][i] = skin
                elif abs(i - mid) <= half + 1:
                    front[row][i] = trim
    elif neck == 'round':
        for i in range(w):
            if abs(i - mid) <= w / 2 - 3:
                front[0][i] = skin
            elif abs(i - mid) <= w / 2 - 2:
                front[0][i] = trim
    if laces:
        for row in range(2, belt_row):
            if w % 2:
                front[row][w // 2] = trim if row % 2 else 'u'
            else:
                front[row][w // 2 - 1 + row % 2] = trim
    bands = [cloth] * h
    if under:
        for row in range(belt_row + 2, h):
            bands[row] = under
            front[row] = list(under * w)
    back = [list(cloth * w) for _ in range(h)]
    for i in range(2, w - 2):
        back[0][i] = trim
    for row in range(h):
        if bands[row] != cloth:
            back[row] = list(bands[row] * w)
    return Spec(bands=bands, front=[''.join(r) for r in front], back=[''.join(r) for r in back], top=cloth)


def belt_spec(w, d, leather='L', buckle='g'):
    front = fill(leather, w, 2)
    mid = w // 2
    if w % 2:
        front = overlay(front, [buckle * 3, buckle + leather + buckle], mid - 1, 0)
    else:
        front = overlay(front, [buckle * 2, buckle * 2], mid - 1, 0)
    return Spec(bands=[leather, 'K'], front=front, top=leather, bottom='K')


def hair_spec(hw, hh, hd, front, side, back=None, top='H'):
    """The outer hair layer: {front} and {side} grids ('.' shows the face), back and top full unless given."""
    return Spec(front=front, side=side, back=back or fill('H', hw, hh), top=top, bottom='.')


def head_spec(face, hw, hh, hd, side=None, back='s', top='s'):
    side = side or [('S' + 's' * (hd - 1)) for j in range(hh)]
    return Spec(front=face, side=side, back=back, top=top, bottom='s')


# =====================================================================================================================
# Optional groups. Every piece of a choice is a bone (with its children) named <letter><n>_<name>: the game shows the
# bones of the chosen n of each category and hides the rest.


def _tagged(s, prefix, pieces):
    start = len(s['bones'])
    for piece in pieces:
        piece()
    names = []
    for bone in s['bones'][start:]:
        old = bone.name
        bone.name = prefix + old
        for other in s['bones'][start:]:
            if other.parent == old:
                other.parent = bone.name
        names.append(bone.name)
    return names


def group(s, category, *pieces):
    """Adds choice number len(groups[category]) made of the bones {pieces} add (none for an empty choice)."""
    n = len(s['groups'][category])
    s['groups'][category].append(_tagged(s, '%s%d_' % (PREFIX[category], n), pieces))
    return n


def tag_existing(s, category, names):
    """Makes bones already added (the race's everyday clothes) the first choice of {category}."""
    prefix = '%s0_' % PREFIX[category]
    assert not s['groups'][category], category
    renamed = []
    for bone in s['bones']:
        if bone.name in names:
            old = bone.name
            bone.name = prefix + old
            for other in s['bones']:
                if other.parent == old:
                    other.parent = bone.name
            renamed.append(bone.name)
    s['groups'][category].append(renamed)


# Hair -----------------------------------------------------------------------------------------------------------------


def style(s, paint, hat, *pieces, inflate=HAIR_INFLATE):
    """Adds hair style number len(styles): {hat} paints the hair layer (None for none), {pieces} add the rest."""
    n = len(s['groups']['style'])
    hw, hh, hd = s['head']

    def layer():
        if hat is not None:
            add(s, Bone('hair', (0, 0, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, 'hair%d' % n, inflate)], parent='head'))
            paint['hair%d' % n] = hat

    return group(s, 'style', layer, *pieces)


def cap(s, fringe=2, frame=0, side=4, back=None, buzz=False, crown=False, part_side=False):
    """A hair layer drawn from a few numbers: {fringe} rows over the forehead, locks {frame} rows down both sides of
    the face, the sides covered {side} rows down (and behind the ear down to {back}). {buzz} is shaved short, {crown}
    bald on top with hair round the back, {part_side} a fringe swept to one side."""
    hw, hh, hd = s['head']
    back = hh if back is None else back
    t = 'h' if buzz else 'H'
    front, side_rows, back_rows = [], [], []
    for r in range(hh):
        if crown:
            row = '.' * hw
        elif part_side and r < fringe + 1:
            # Longer on the left of the face, short on the right.
            reach = hw - 1 - r * 2 if r else hw
            row = ''.join(t if i < reach else '.' for i in range(hw)) if r else t * hw
            if r and row[0] == '.':
                row = t + row[1:]
        elif r < fringe - 1:
            row = t * hw
        elif r == fringe - 1:
            row = ''.join('h' if i in (1, hw - 2) or (i == hw // 2 and hw > 8) else t for i in range(hw))
        elif r < frame:
            row = t + '.' * (hw - 2) + t
        else:
            row = '.' * hw
        front.append(row)
        if crown:
            srow = ''.join('H' if 3 <= r < back and i < hd - 3 else '.' for i in range(hd))
            brow = ('H' if 3 <= r < back - 1 else 'h' if r == back - 1 else '.') * hw
        else:
            srow = ''.join(t if r < side or (r < back and i < hd - 3) or (r < frame and i == hd - 1) else '.'
                           for i in range(hd))
            if r < back - 1:
                brow = t * hw
            elif r == back - 1:
                brow = ''.join('h' if i % 3 else '.' for i in range(hw)) if back < hh else 'h' * hw
            else:
                brow = '.' * hw
        side_rows.append(srow)
        back_rows.append(brow)
    top = '.' if crown else t
    return Spec(front=front, side=side_rows, back=back_rows, top=top, bottom='.')


def hair_back(s, length, row=3, part='hair_back', width=None):
    """Long hair hanging behind, from face row {row} down past the shoulders."""
    hw, hh, hd = s['head']
    w = width or hw
    add(s, Bone('hair_back', (0, -hh + row, hd / 2 + HAIR_INFLATE), [Box(-w / 2, 0, 0, w, length, 1, part)],
                deg(-8, 0, 0), 'head'))


def braids(s, length, x, part='braid', front=True):
    """Two braids from the sides of the head, hanging in front of the shoulders (or behind them)."""
    hw, hh, hd = s['head']
    for side, sign in SIDES:
        z = -hd / 2 + 1 if front else hd / 2 - 2
        add(s, Bone('braid_' + side, (sign * x, -3, z), [Box(-1, 0, -1, 2, length, 2, part)],
                    deg(-12 if front else -6, 0, sign * -4), 'head'))


def back_braid(s, length, part):
    hw, hh, hd = s['head']
    add(s, Bone('braid', (0, -hh + 3, hd / 2 + HAIR_INFLATE), [Box(-1, 0, 0, 2, length, 2, part)], deg(-6, 0, 0), 'head'))


def topknot(s, w, h, d, part='topknot', back=1.0):
    hw, hh, hd = s['head']
    add(s, Bone('topknot', (0, -hh - HAIR_INFLATE, back), [Box(-w / 2, -h, -d / 2, w, h, d, part)], deg(-15, 0, 0), 'head'))


def ponytail(s, length, part='ponytail'):
    hw, hh, hd = s['head']
    add(s, Bone('ponytail', (0, -hh + 2, hd / 2 + HAIR_INFLATE), [Box(-1, 0, -1, 2, length, 2, part)], deg(-8, 0, 0), 'head'))


def high_ponytail(s, length, part):
    """A tail tied on the crown, swinging back."""
    hw, hh, hd = s['head']
    add(s, Bone('ponytail', (0, -hh, hd / 2 - 1.5), [Box(-1, -1, 0, 2, length, 2, part)], deg(28, 0, 0), 'head'))


def pigtails(s, length, part):
    hw, hh, hd = s['head']
    for side, sign in SIDES:
        x0 = -2 if sign < 0 else 0
        add(s, Bone('pigtail_' + side, (sign * (hw / 2 + HAIR_INFLATE), -hh + 2, 1.5), [Box(x0, 0, -1, 2, length, 2, part)],
                    deg(0, 0, -sign * 14), 'head'))


def dreads(s, length, part):
    """Thin locks hanging all round the back of the head."""
    hw, hh, hd = s['head']
    xs = [-hw / 2 + 1 + i * (hw - 2) / 4 for i in range(5)]
    for i, x in enumerate(xs):
        add(s, Bone('lock%d' % i, (x, -hh + 3, hd / 2 + HAIR_INFLATE), [Box(-0.5, 0, 0, 1, length - (i % 2) * 2, 1, part)],
                    deg(-7, 0, -x * 2), 'head'))
    for side, sign in SIDES:
        add(s, Bone('lock_' + side, (sign * (hw / 2 + HAIR_INFLATE), -hh + 4, 1), [Box(-0.5, 0, -0.5, 1, length - 3, 1, part)],
                    deg(0, 0, -sign * 6), 'head'))


def mohawk(s, part='mohawk'):
    hw, hh, hd = s['head']
    add(s, Bone('mohawk', (0, -hh - HAIR_INFLATE, 0), [Box(-1, -2, -hd / 2, 2, 2, hd, part)], parent='head'))


def bun(s, part='bun', high=False):
    hw, hh, hd = s['head']
    pivot = (0, -hh - HAIR_INFLATE, 1) if high else (0, -hh + 2, hd / 2 + HAIR_INFLATE)
    box = Box(-1.5, -3, -1.5, 3, 3, 3, part) if high else Box(-1.5, -1.5, 0, 3, 3, 2, part)
    add(s, Bone('bun', pivot, [box], parent='head'))


def hair_back_spec(length, hw=8, tips=2, seed=1):
    return Spec(bands=['H'] * (length - tips) + ['h'] * tips, back=strands(hw, length, tips, seed),
                front=fill('h', hw, length), side=fill('H', 1, length), top='H', bottom='h')


def braid_spec(length, bead='T'):
    bands = ['H', 'h'] * (length // 2) + ['H'] * (length % 2)
    bands[-3] = bead
    return Spec(bands=bands, top='H', bottom='h')


def tail_spec(length, tie='L'):
    return Spec(bands=['H', tie] + ['H'] * (length - 3) + ['h'], top='H', bottom='h')


HAIR_STYLES = ('short', 'buzz', 'bald', 'crown', 'long', 'shoulder', 'ponytail', 'high_ponytail', 'pigtails', 'braids',
               'back_braid', 'bun', 'high_bun', 'mohawk', 'fringe', 'curly', 'dreads', 'warrior_knot', 'swept')


def hair_library(s, paint, tie='L', bead='T'):
    """Every hair style, the same list for every race, sized to the head and the body."""
    hw, hh, hd = s['head']
    bh = s['body'][1]
    long_len = bh - 1
    mid = max(5, bh // 2)
    seed = hw * 7 + bh

    def p(name):
        return 's%d_%s' % (len(s['groups']['style']), name)

    style(s, paint, cap(s, fringe=2, side=4, back=hh - 1))                                            # short
    style(s, paint, cap(s, buzz=True, fringe=1, side=2, back=hh - 2))                                 # buzz
    style(s, paint, None)                                                                             # bald
    style(s, paint, cap(s, crown=True, back=hh - 1))                                                  # crown
    part = p('back')
    paint[part] = hair_back_spec(long_len, hw, seed=seed)
    style(s, paint, cap(s, fringe=2, frame=hh - 1, side=hh - 3), lambda: hair_back(s, long_len, part=part))  # long
    part = p('back')
    paint[part] = hair_back_spec(mid, hw, seed=seed + 1)
    style(s, paint, cap(s, fringe=2, frame=hh - 2, side=hh - 3), lambda: hair_back(s, mid, row=4, part=part))  # shoulder
    part = p('tail')
    paint[part] = tail_spec(long_len - 3, tie)
    style(s, paint, cap(s, fringe=1, side=3, back=hh - 1), lambda: ponytail(s, long_len - 3, part))   # ponytail
    part = p('tail')
    paint[part] = tail_spec(mid + 2, tie)
    style(s, paint, cap(s, fringe=1, side=3, back=hh - 1), lambda: high_ponytail(s, mid + 2, part))   # high ponytail
    part = p('tail')
    paint[part] = tail_spec(mid + 1, bead)
    style(s, paint, cap(s, fringe=2, frame=3, side=4, back=hh - 1), lambda: pigtails(s, mid + 1, part))  # pigtails
    part = p('braid')
    paint[part] = braid_spec(long_len - 1, bead)
    style(s, paint, cap(s, fringe=2, frame=hh - 3, side=hh - 3), lambda: braids(s, long_len - 1, hw / 2 - 0.5, part))  # braids
    part = p('braid')
    paint[part] = braid_spec(long_len + 1, bead)
    style(s, paint, cap(s, fringe=1, side=4, back=hh - 1), lambda: back_braid(s, long_len + 1, part))  # back braid
    part = p('bun')
    paint[part] = Spec(bands=['H', tie, 'H'], top='H', bottom='h')
    style(s, paint, cap(s, fringe=2, frame=3, side=4, back=hh - 2), lambda: bun(s, part))             # bun
    part = p('bun')
    paint[part] = Spec(bands=['H', 'H', tie], top='H', bottom='h')
    style(s, paint, cap(s, fringe=1, side=3, back=hh - 2), lambda: bun(s, part, high=True))           # high bun
    part = p('crest')
    paint[part] = Spec(bands=['H', 'h'], top='H', bottom='h')
    style(s, paint, cap(s, buzz=True, fringe=0, side=2, back=hh - 3), lambda: mohawk(s, part))        # mohawk
    style(s, paint, cap(s, fringe=3, frame=hh - 2, side=hh - 3, back=hh - 1))                        # long fringe
    part = p('back')
    paint[part] = hair_back_spec(mid - 1, hw, seed=seed + 2)
    style(s, paint, cap(s, fringe=2, frame=hh - 2, side=hh - 2), lambda: hair_back(s, mid - 1, row=4, part=part),
          inflate=1.0)                                                                                # curly
    part = p('lock')
    paint[part] = Spec(bands=['H', 'h', 'H', bead] + ['H', 'h'] * long_len, top='H', bottom='h')
    paint[part].bands = paint[part].bands[:long_len]
    style(s, paint, cap(s, fringe=1, side=4, back=hh - 1), lambda: dreads(s, long_len, part))        # dreads
    part = p('knot')
    paint[part] = Spec(bands=['H', 'H', tie, 'H'], top='H', bottom='h')
    style(s, paint, cap(s, buzz=True, fringe=1, side=2, back=hh - 3), lambda: topknot(s, 3, 4, 3, part, back=0.5))  # knot
    style(s, paint, cap(s, fringe=2, side=hh - 3, back=hh - 1, part_side=True))                      # swept
    assert len(s['groups']['style']) == len(HAIR_STYLES)


# Beards ---------------------------------------------------------------------------------------------------------------

BEARDS = ('none', 'stubble', 'moustache', 'goatee', 'moustache_goatee', 'chops', 'short', 'long', 'forked', 'braided', 'huge')


def stubble_spec(s, mouth, chops=False):
    """A short beard as a thin layer over the jaw, leaving the mouth (face row {mouth}) clear; {chops} only the
    sideburns down the cheeks."""
    hw, hh, hd = s['head']
    front = []
    for r in range(hh):
        if chops:
            front.append(('HH' + '.' * (hw - 4) + 'HH') if mouth - 3 <= r else '.' * hw)
        elif r < mouth - 1:
            front.append('.' * hw)
        elif r == mouth - 1:
            front.append('h' + '.' * (hw - 2) + 'h')
        elif r == mouth:
            front.append('HH' + '.' * (hw - 4) + 'HH')
        else:
            front.append('H' * hw)
    if chops:
        side = [''.join('H' if r >= mouth - 3 and i >= hd - 3 else 'H' if 2 <= r < mouth - 3 and i == hd - 3 else '.'
                        for i in range(hd)) for r in range(hh)]
        bottom = ['.' * hw] * (hd - 2) + [('HH' + '.' * (hw - 4) + 'HH')] * 2
    else:
        side = [''.join('H' if (r >= mouth - 1 and i >= hd - 2) or (r >= mouth and i >= hd - 4) else '.' for i in range(hd))
                for r in range(hh)]
        bottom = ['.' * hw] * (hd - 3) + ['H' * hw] * 3
    return Spec(front=front, side=side, back='.', top='.', bottom=bottom)


def beard_spec(w, h, seed, mouth_row=False):
    """A solid block of beard: strands down the front, the mouth showing through on its first row."""
    rng = random.Random(seed)
    cols = ''.join('h' if rng.random() < 0.3 else 'H' for _ in range(w))
    front = [cols] * h
    if mouth_row and w >= 5:
        front = ['H' + 'h' + 'm' * (w - 4) + 'h' + 'H'] + front[1:]
    return Spec(bands=['H'] * h, front=front, back=fill('h', w, h), top='H', bottom='h')


def stacked(s, paint, name, widths, heights, row, depth, front=0.0, pitch=-6, mouth=True):
    """A tapering beard: boxes {widths} wide and {heights} high, one under the other, from face row {row}."""
    hw, hh, hd = s['head']
    boxes, y = [], 0
    for i, (w, h) in enumerate(zip(widths, heights)):
        part = '%s%d' % (name, i)
        paint[part] = beard_spec(w, h, zlib.crc32(part.encode()) & 0xff, mouth_row=mouth and i == 0)
        boxes.append(Box(-w / 2, y, -depth + 0.5, w, h, depth, part))
        y += h
    add(s, Bone('beard', (0, -hh + row, -hd / 2 - front), boxes, deg(pitch, 0, 0), 'head'))


def beard_library(s, paint, face, front=0.0, only=None):
    """The beards, sized to the face; {front} is how far a jaw sticks out in front of it; {only} limits the list."""
    hw, hh, hd = s['head']
    m = face.mouth

    def b(name):
        return 'b%d_%s' % (len(s['groups']['beard']), name)

    def moustache():
        mw = hw - 4
        part = b('moustache')
        paint[part] = Spec(bands=['H'], front=fill('H', mw, 1), top='H', bottom='h')
        paint[part + '_end'] = Spec(bands=['H', 'h'], top='H', bottom='h')
        add(s, Bone('moustache', (0, -hh + m - 1, -hd / 2 - front),
                    [Box(-mw / 2, 0, -1, mw, 1, 1, part), Box(-mw / 2 - 1, 0, -1, 1, 2, 1, part + '_end'),
                     Box(mw / 2, 0, -1, 1, 2, 1, part + '_end')], parent='head'))

    def goatee():
        part = b('goatee')
        paint[part] = Spec(bands=['H', 'h'], top='H', bottom='h')
        gw = 2 if hw % 2 == 0 else 3
        add(s, Bone('goatee', (0, -hh + m + 1, -hd / 2 - front), [Box(-gw / 2, 0, -1, gw, 2, 1, part)], parent='head'))

    def layer(chops=False):
        part = b('stubble')
        paint[part] = stubble_spec(s, m, chops)
        add(s, Bone('stubble', (0, 0, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, part, 0.25)], parent='head'))

    def forked():
        part = b('top')
        paint[part] = beard_spec(hw, 3, 5, mouth_row=True)
        fork = b('fork')
        paint[fork] = Spec(bands=['H', 'h', 'H', 'h', 'T', 'H', 'h', 'H', 'h'], top='H', bottom='h')
        add(s, Bone('beard', (0, -hh + m, -hd / 2 - front), [Box(-hw / 2, 0, -1.5, hw, 3, 2, part)], deg(-6, 0, 0), 'head'))
        for side, sign in SIDES:
            add(s, Bone('fork_' + side, (sign * hw / 4, 3, -0.5), [Box(-1, 0, -1, 2, 7, 2, fork)], deg(-4, 0, sign * -8),
                        'beard'))

    def braided():
        part = b('top')
        paint[part] = beard_spec(hw, 3, 7, mouth_row=True)
        knot = b('braid')
        paint[knot] = Spec(bands=['H', 'h', 'H', 'T', 'H', 'h', 'H', 'T', 'h'], top='H', bottom='h')
        paint[part + '_low'] = beard_spec(hw - 2, 2, 8)
        add(s, Bone('beard', (0, -hh + m, -hd / 2 - front), [Box(-hw / 2, 0, -1.5, hw, 3, 2, part),
                                                              Box(-hw / 2 + 1, 3, -1.5, hw - 2, 2, 2, part + '_low')],
                    deg(-6, 0, 0), 'head'))
        add(s, Bone('beard_braid', (0, 5, -0.5), [Box(-1, 0, -1, 2, 8, 2, knot)], deg(-4, 0, 0), 'beard'))

    makers = {
        'none': (),
        'stubble': (layer,),
        'moustache': (moustache,),
        'goatee': (goatee,),
        'moustache_goatee': (moustache, goatee),
        'chops': (lambda: layer(True),),
        'short': (lambda: stacked(s, paint, b('short'), (hw, hw - 2, hw - 4), (2, 1, 1), m, 2, front),),
        'long': (lambda: stacked(s, paint, b('long'), (hw, hw - 2, hw - 4, max(2, hw - 6)), (3, 3, 2, 1), m, 2, front),),
        'forked': (forked,),
        'braided': (braided,),
        'huge': (lambda: stacked(s, paint, b('huge'), (hw, hw, hw - 2, hw - 4, max(2, hw - 6)), (3, 3, 3, 2, 2), m, 2,
                                 front, pitch=-4),),
    }
    s['beard_names'] = [name for name in BEARDS if only is None or name in only]
    for name in s['beard_names']:
        group(s, 'beard', *makers[name])


def no_beard(s):
    s['beard_names'] = ['none']
    group(s, 'beard')


# Ears and noses ---------------------------------------------------------------------------------------------------


def side_ears(s, paint, n, row, shape='round'):
    """Small ears on the sides of the head: round, or pointed back like a half-elf's."""
    hw, hh, hd = s['head']
    part = 'e%d_ear' % n
    if shape == 'round':
        paint[part] = Spec(bands=['s', 's', 'S'], side=grid('sS', 'SS', 'sS'), top='s', bottom='S')
        for side, sign in SIDES:
            add(s, Bone('ear_' + side, (sign * hw / 2, -hh + row, 0.5), [Box(0 if sign > 0 else -1, 0, -1, 1, 3, 2, part)],
                        parent='head'))
    else:
        paint[part] = Spec(bands=['s'], side=grid('SssS', 'sSSs'), top='s', bottom='S')
        for side, sign in SIDES:
            add(s, Bone('ear_' + side, (sign * hw / 2, -hh + row + 1, 0.5),
                        [Box(0 if sign > 0 else -1, -1, -1, 1, 2, 4, part)], deg(22, sign * 20, 0), 'head'))


def pointed_ears(s, paint, n, length, height, lift, sweep=32, row=None):
    """Elf ears: thin, long, swept back (and up by {lift} degrees) from eye level."""
    hw, hh, hd = s['head']
    part = 'e%d_ear' % n
    paint[part] = Spec(bands=['s'], side=[('S' + 's' * (length - 2) + 'S'), ('s' + 'S' * (length - 2) + 's')] +
                       ['s' * length] * (height - 2), top='s', bottom='S')
    for side, sign in SIDES:
        x0 = 0 if sign > 0 else -1
        add(s, Bone('ear_' + side, (sign * hw / 2, -hh * 0.5 if row is None else -hh + row, 0.5),
                    [Box(x0, -height + 1, -1, 1, height, length, part)], deg(lift, sign * sweep, 0), 'head'))


def goblin_ears(s, paint, n, length, height, droop=-14, turn=-20):
    """Big goblin ears, standing out sideways (drooping by {droop} degrees)."""
    hw, hh, hd = s['head']
    part = 'e%d_ear' % n
    inner = 'sS' + 'r' * (length - 4) + 'Ss' if length > 4 else 's' * length
    paint[part] = Spec(bands=['s'], front=[('sSSS' + 's' * length)[:length]] + [inner] * (height - 2) + ['s' + 'S' * (length - 2) + 's'],
                       back=fill('S', length, height), top='s', bottom='S')
    for side, sign in SIDES:
        x0 = 0 if sign > 0 else -length
        add(s, Bone('ear_' + side, (sign * hw / 2, -hh * 0.55, 0.5),
                    [Box(x0, -height / 2, -1, length, height, 1, part)], deg(0, sign * turn, sign * droop), 'head'))


def animal_ears(s, paint, n, kind):
    """Animal ears on top of the head: pointed (fox), round (bear), tall (wolf) or floppy (dog)."""
    hw, hh, hd = s['head']
    p = 'e%d_' % n
    paint[p + 'base'] = Spec(bands=['F'], front=grid('FrF', 'FrF', 'FrF')[:2] if kind != 'round' else grid('FrF', 'FFF'),
                             top='F', bottom='F')
    paint[p + 'mid'] = Spec(bands=['F'], top='F', bottom='F')
    paint[p + 'tip'] = Spec(bands=['O'], top='O', bottom='O')
    for side, sign in SIDES:
        if kind == 'pointed':
            boxes = [Box(-1.5, -2, -0.5, 3, 2, 1, p + 'base'), Box(-1, -3, -0.5, 2, 1, 1, p + 'mid'),
                     Box(-0.5, -4, -0.5, 1, 1, 1, p + 'tip')]
            add(s, Bone('ear_' + side, (sign * (hw / 2 - 1.5), -hh, 0.5), boxes, deg(-6, 0, sign * 10), 'head'))
        elif kind == 'round':
            boxes = [Box(-1.5, -2, -0.5, 3, 2, 1, p + 'base'), Box(-1, -3, -0.5, 2, 1, 1, p + 'mid')]
            add(s, Bone('ear_' + side, (sign * (hw / 2 - 1.5), -hh, 0.5), boxes, deg(0, 0, sign * 20), 'head'))
        elif kind == 'tall':
            boxes = [Box(-1.5, -2, -0.5, 3, 2, 1, p + 'base'), Box(-1, -5, -0.5, 2, 3, 1, p + 'mid'),
                     Box(-0.5, -6, -0.5, 1, 1, 1, p + 'tip')]
            add(s, Bone('ear_' + side, (sign * (hw / 2 - 1.5), -hh, 0.5), boxes, deg(-4, 0, sign * 6), 'head'))
        else:  # floppy: hanging down the sides of the head
            boxes = [Box(-1, 0, -1.5, 1, 4, 3, p + 'mid'), Box(-1, 4, -1, 1, 1, 2, p + 'tip')] if sign < 0 else \
                [Box(0, 0, -1.5, 1, 4, 3, p + 'mid'), Box(0, 4, -1, 1, 1, 2, p + 'tip')]
            add(s, Bone('ear_' + side, (sign * (hw / 2 + 0.5), -hh + 1, 0.5), boxes, deg(0, 0, -sign * 10), 'head'))


def nose(s, paint, n, w, h, d, row, pitch=0, skin='s'):
    """A nose whose top is at face row {row}, nostrils on its bottom row."""
    hw, hh, hd = s['head']
    part = 'n%d_nose' % n
    shade_ = 'S' if skin == 's' else 'O'
    front = [skin * w] * (h - 1) + [('X' + skin * (w - 2) + 'X') if w >= 3 else 'X' * w]
    if h >= 3 and w >= 3:
        front[1] = skin + shade_ + skin * (w - 2)
        front[1] = front[1][:w]
    paint[part] = Spec(bands=[skin] * (h - 1) + [shade_], front=front, top=skin, bottom=shade_)
    add(s, Bone('nose', (0, -hh + row, -hd / 2), [Box(-w / 2, 0, -d, w, h, d, part)], deg(pitch, 0, 0), 'head'))


def nose_library(s, paint, face, variants):
    """{variants}: (w, h, d, pitch) of each nose, or None for one only painted on the face."""
    for v in variants:
        n = len(s['groups']['nose'])
        if v is None:
            group(s, 'nose')
        else:
            w, h, d, pitch = v
            group(s, 'nose', lambda w=w, h=h, d=d, pitch=pitch, n=n: nose(s, paint, n, w, h, d, face.eye + 1, pitch))


# Accessories ----------------------------------------------------------------------------------------------------------

ACCESSORIES = ('none', 'earrings', 'nose_ring', 'headband', 'eye_patch', 'feather', 'circlet', 'necklace', 'scarf', 'horns')


def accessory_library(s, paint, face):
    hw, hh, hd = s['head']
    bw, bh, bd = s['body']
    e = face.eye

    def a(name):
        return 'a%d_%s' % (len(s['groups']['accessory']), name)

    def earrings():
        part = a('earring')
        paint[part] = Spec(bands=['g'], top='g', bottom='g')
        for side, sign in SIDES:
            add(s, Bone('earring_' + side, (sign * (hw / 2 + 0.6), -hh + e + 2, 0.5), [Box(-0.5, 0, -0.5, 1, 1, 1, part)],
                        parent='head'))

    def nose_ring():
        part = a('ring')
        paint[part] = Spec(bands=['g'], top='g', bottom='g')
        add(s, Bone('nose_ring', (0, -hh + e + 2, -hd / 2 - 0.6), [Box(-0.5, 0, -0.5, 1, 1, 1, part)], parent='head'))

    def headband():
        part = a('band')
        front = ['D' * hw, 'd' * hw]
        paint[part] = Spec(bands=['D', 'd'], front=front, back=['D' * (hw // 2 - 1) + 'TT' + 'D' * (hw - hw // 2 - 1), 'd' * hw],
                           top='.', bottom='.')
        add(s, Bone('headband', (0, 0, 0), [Box(-hw / 2, -hh + 1, -hd / 2, hw, 2, hd, part, 0.75)], parent='head'))

    def eye_patch():
        part = a('patch')
        c = 2 if hw >= 10 else 1
        front = []
        for r in range(hh):
            if r == e - 1:
                front.append(''.join('K' if c <= i <= c + 1 else 'L' for i in range(hw)))
            elif r in (e, e + 1):
                front.append(''.join('K' if c <= i <= c + 1 else '.' for i in range(hw)))
            else:
                front.append('.' * hw)
        side = [('L' * hd) if r == e - 1 else '.' * hd for r in range(hh)]
        back = [('L' * hw) if r == e - 1 else '.' * hw for r in range(hh)]
        paint[part] = Spec(front=front, side=side, back=back, top='.', bottom='.')
        add(s, Bone('eye_patch', (0, 0, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, part, 0.3)], parent='head'))

    def feather():
        part = a('feather')
        paint[part] = Spec(bands=['W', 'T', 'T', 'j', 'j'], top='W', bottom='T')
        add(s, Bone('feather', (hw / 2 + 0.4, -hh + 2, 1.5), [Box(0, -5, 0, 1, 5, 1, part)], deg(-18, 0, 14), 'head'))

    def circlet():
        part = a('circlet')
        front = ''.join('j' if i == (hw - 1) // 2 else 'g' for i in range(hw))
        paint[part] = Spec(bands=['g'], front=[front], top='.', bottom='.')
        add(s, Bone('circlet', (0, 0, 0), [Box(-hw / 2, -hh + 1, -hd / 2, hw, 1, hd, part, 0.65)], parent='head'))

    def necklace():
        part = a('necklace')
        mid = (bw - 1) / 2
        front = [''.join('g' if abs(i - mid) == mid - 1 - r else '.' for i in range(bw)) for r in range(2)]
        front.append(''.join('j' if abs(i - mid) < 1 else '.' for i in range(bw)))
        paint[part] = Spec(front=front, back=['g' * bw, '.' * bw, '.' * bw], side=['g' * bd, '.' * bd, '.' * bd],
                           top='.', bottom='.')
        add(s, Bone('necklace', (0, 0, 0), [Box(-bw / 2, 0, -bd / 2, bw, 3, bd, part, 0.35)], parent='body'))

    def scarf():
        part, end = a('scarf'), a('scarf_end')
        paint[part] = Spec(bands=['D', 'd'], top='D', bottom='d')
        paint[end] = Spec(bands=['D', 'D', 'd', 'T'], top='D', bottom='T')
        add(s, Bone('scarf', (0, 0, 0), [Box(-bw / 2, 0, -bd / 2, bw, 2, bd, part, 0.6)], parent='body'))
        add(s, Bone('scarf_end', (bw / 2 - 2.5, 1.5, -bd / 2 - 0.6), [Box(0, 0, -1, 2, 4, 1, end)], deg(-6, 0, 4), 'body'))

    def horns():
        part, tip = a('horn'), a('horn_tip')
        paint[part] = Spec(bands=['B'], top='B', bottom='B')
        paint[tip] = Spec(bands=['B', 'k'], top='B', bottom='k')
        for side, sign in SIDES:
            add(s, Bone('horn_' + side, (sign * (hw / 2 - 1.5), -hh, -0.5),
                        [Box(-1, -2, -1, 2, 2, 2, part), Box(-0.5, -4, -0.5, 1, 2, 1, tip)], deg(-25, 0, sign * 28), 'head'))

    makers = dict(none=(), earrings=(earrings,), nose_ring=(nose_ring,), headband=(headband,), eye_patch=(eye_patch,),
                  feather=(feather,), circlet=(circlet,), necklace=(necklace,), scarf=(scarf,), horns=(horns,))
    for name in ACCESSORIES:
        group(s, 'accessory', *makers[name])


# Outfits --------------------------------------------------------------------------------------------------------------
# Each class wears its own clothes: a layer a quarter of a pixel over the body, arms and legs (the hands stay bare, the
# base arm shows through), plus the class's own piece. C and c are the first cloth colour, D and d the second, both
# chosen by the player; T trim, L leather, M metal and g gold come from the race's palette.


def cells(w, h, fn):
    return [''.join(fn(i, j) for i in range(w)) for j in range(h)]


def outfit_layers(s, paint, prefix, body=None, arm=None, leg=None):
    """Adds the clothes layer over the body, both arms and both legs, painted {body}, {arm} and {leg}."""
    bw, bh, bd = s['body']
    aw, ah, ad = s['arm']
    lw, lh, ld = s['leg']
    if body is not None:
        paint[prefix + '_body'] = body
        add(s, Bone('jacket', (0, 0, 0), [Box(-bw / 2, 0, -bd / 2, bw, bh, bd, prefix + '_body', LAYER_INFLATE)], parent='body'))
    if arm is not None:
        paint[prefix + '_arm'] = arm
        for side, sign in SIDES:
            x0 = -(aw - 1) if sign < 0 else -1
            add(s, Bone('sleeve_' + side, (0, 0, 0), [Box(x0, -2, -ad / 2, aw, ah, ad, prefix + '_arm', LAYER_INFLATE)],
                        parent=side + '_arm'))
    if leg is not None:
        paint[prefix + '_leg'] = leg
        for side, sign in SIDES:
            add(s, Bone('pants_' + side, (0, 0, 0), [Box(-lw / 2, 0, -ld / 2, lw, lh, ld, prefix + '_leg', LAYER_INFLATE)],
                        parent=side + '_leg'))


def outfit_library(s, paint, race):
    """The ten class outfits, after the race's everyday clothes (outfit 0)."""
    hw, hh, hd = s['head']
    bw, bh, bd = s['body']
    aw, ah, ad = s['arm']
    lw, lh, ld = s['leg']
    belt_row = round(bh * 0.72)
    hand = 4 if ah >= 14 else 3
    bare = race in ('beastfolk', 'goblin')  # paws and bare feet stay out of boots
    mid = (bw - 1) / 2

    def arm_rows(rows):
        """{rows} down the arm, then the bare hand."""
        rows = list(rows)[:ah - hand]
        rows += [rows[-1]] * (ah - hand - len(rows))
        return Spec(bands=rows + ['.'] * hand, top=rows[0], bottom='.')

    def leg_rows(rows, sole='K'):
        rows = list(rows)[:lh]
        rows += [rows[-1]] * (lh - len(rows))
        if bare:
            rows[-2:] = ['.', '.']
        return Spec(bands=rows, top=rows[0], bottom='.' if bare else sole)

    def boots_rows(upper, boot='K', cuff='L', height=5):
        return [upper] * (lh - height) + [cuff] + [boot] * (height - 1)

    def belt_at(j, i, leather='L', buckle='M'):
        if j == belt_row:
            return buckle if abs(i - mid) < 1 else leather
        if j == belt_row + 1:
            return 'K'
        return None

    def robe(name, length, bands, front=None, flare=1):
        top = belt_row + 2
        length = min(length, bh + lh - 1 - top)
        part = name
        bands = (list(bands) + [bands[-1]] * length)[:length]
        paint[part] = Spec(bands=bands, front=front(bw + 2 * flare, length) if front else None, top=bands[0], bottom='c')
        skirt(s, top, length, part, flare=flare, name='robe')

    classes = []

    # Warrior: a quilted gambeson, leather bracers and boots, one big spiked pauldron.
    def warrior(p):
        quilt = lambda i, j: belt_at(j, i) or ('c' if j % 3 == 2 or (i % 3 == 1 and j % 3 == 0) else 'C')
        outfit_layers(s, paint, p, body=Spec(bands=['C'] * bh, front=cells(bw, bh, quilt), back=cells(bw, bh, quilt),
                                             side=cells(bd, bh, lambda i, j: belt_at(j, 1) or ('c' if j % 3 == 2 else 'C')),
                                             top='C'),
                      arm=arm_rows((['C', 'C', 'c'] * 6)[:ah - hand - 3] + ['K', 'L', 'K']),
                      leg=leg_rows(boots_rows('D')))
        rim = lambda i, j: ('M' if i % 3 == 1 else 'L') if j == 0 else 'M' if j == 1 else 'K'
        paint[p + '_pauldron'] = Spec(bands=['L', 'M', 'K', 'K'], front=cells(aw + 2, 4, rim), back=cells(aw + 2, 4, rim),
                                      top=cells(aw + 2, ad + 2, lambda i, j: 'M' if (i + j) % 3 == 0 else 'L'), bottom='K')
        paint[p + '_spike'] = Spec(bands=['N', 'M'], top='N', bottom='M')
        pauldrons(s, p + '_pauldron', sides=('left',), name='pauldron', grow=2, height=4)
        add(s, Bone('spike', (0.5, -2, 0), [Box(-0.5, -2, -0.5, 1, 2, 1, p + '_spike')], deg(0, 0, -14), 'pauldron_left'))

    # Knight: chain mail under a tabard, plate greaves, a pair of plate pauldrons.
    def knight(p):
        def body(i, j, back=False):
            b = belt_at(j, i, buckle='g')
            if b:
                return b
            if 1 <= i <= bw - 2:
                if i in (1, bw - 2):
                    return 'T'
                if not back and abs(i - mid) < 1 and 2 <= j <= 5 or j == 3 and abs(i - mid) < 2:
                    return 'D'
                return 'C'
            return 'M' if (i + j) % 2 else 'N'
        mail = lambda i, j: 'M' if (i + j) % 2 else 'N'
        outfit_layers(s, paint, p, body=Spec(bands=['M'] * bh, front=cells(bw, bh, body), back=cells(bw, bh, lambda i, j: body(i, j, True)),
                                             side=cells(bd, bh, mail), top='M'),
                      arm=Spec(bands=['M'] * (ah - hand) + ['.'] * hand,
                               front=cells(aw, ah, lambda i, j: '.' if j >= ah - hand else 'M' if j >= ah - hand - 2 else mail(i, j)),
                               back=cells(aw, ah, lambda i, j: '.' if j >= ah - hand else 'M' if j >= ah - hand - 2 else mail(i, j)),
                               side=cells(ad, ah, lambda i, j: '.' if j >= ah - hand else 'M' if j >= ah - hand - 2 else mail(i, j)),
                               top='M', bottom='.'),
                      leg=leg_rows(['N', 'M'] * ((lh - 6) // 2) + ['N'] * ((lh - 6) % 2) + ['M', 'N', 'M', 'M', 'M', 'N'], sole='N'))
        paint[p + '_pauldron'] = Spec(bands=['M', 'M', 'g'], top=cells(aw + 1, ad + 1, lambda i, j: 'g' if j == 0 else 'M'),
                                      bottom='N')
        pauldrons(s, p + '_pauldron', name='pauldron', grow=1, height=3)

    # Archer: a leather jerkin with a quiver strap, rolled sleeves and bracers, tall boots, a quiver of arrows.
    def archer(p):
        def jerkin(i, j, back=False):
            b = belt_at(j, i, leather='K', buckle='g')
            if b:
                return b
            if j == 0 and not back and abs(i - mid) < 2:
                return 'C'
            strap = (bw - 1 - i) if not back else i
            if abs(strap - j * (bw - 1) / (belt_row - 1)) < 0.8 and j < belt_row:
                return 'K'
            if not back and abs(i - mid) < 1 and j % 2 == 1 and j < belt_row:
                return 'K'
            return 'L'
        outfit_layers(s, paint, p, body=Spec(bands=['L'] * bh, front=cells(bw, bh, jerkin), back=cells(bw, bh, lambda i, j: jerkin(i, j, True)),
                                             top='L'),
                      arm=arm_rows(['C'] * (ah - hand - 4) + ['L', 'K', 'L', 'L']),
                      leg=leg_rows(boots_rows('D', height=6)))
        paint[p + '_quiver'] = Spec(bands=['L', 'K'] + ['L'] * 5 + ['K', 'L'], top='K', bottom='K')
        paint[p + '_arrows'] = Spec(bands=['W', 'T'], front=grid('WT', 'TW'), top=grid('WT'), bottom='R')
        add(s, Bone('quiver', (bw / 2 - 2, 1.5, bd / 2 + 0.5), [Box(-1.5, 0, 0, 3, 9, 2, p + '_quiver'),
                                                                Box(-1, -2, 0.5, 2, 2, 1, p + '_arrows')], deg(0, 0, -20), 'body'))

    # Ranger: a hooded cloak over a belted tunic.
    def ranger(p):
        tunic = lambda i, j: belt_at(j, i, buckle='g') or ('T' if abs(i - mid) < 1 and j < belt_row else 'C')
        outfit_layers(s, paint, p, body=Spec(bands=['C'] * bh, front=cells(bw, bh, tunic), top='C'),
                      arm=arm_rows(['C'] * (ah - hand - 2) + ['L', 'L']),
                      leg=leg_rows(boots_rows('D', height=5)))
        front = ['D' * hw] + ['D' + '.' * (hw - 2) + 'D'] * (hh - 2) + ['D' * 2 + '.' * (hw - 4) + 'D' * 2]
        paint[p + '_hood'] = Spec(front=front, side=fill('D', hd, hh), back=fill('D', hw, hh), top='D', bottom='.')
        add(s, Bone('hood', (0, 0, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, p + '_hood', 1.0)], parent='head'))
        length = bh + lh - 4
        paint[p + '_cloak'] = Spec(bands=['D'] * (length - 1) + ['d'], front=fill('d', bw + 2, length), top='D', bottom='d')
        cloak(s, length, p + '_cloak', flare=1)

    # Assassin: dark close-fitting clothes with crossed straps, wrapped forearms and shins, a mask over the face.
    def assassin(p):
        def suit(i, j):
            if j in (belt_row, belt_row + 1):
                return 'D'
            if j < belt_row and (abs(i - j * (bw - 1) / (belt_row - 1)) < 0.8 or abs((bw - 1 - i) - j * (bw - 1) / (belt_row - 1)) < 0.8):
                return 'K'
            return 'C'
        outfit_layers(s, paint, p, body=Spec(bands=['C'] * bh, front=cells(bw, bh, suit), top='C'),
                      arm=arm_rows(['C'] * ((ah - hand) // 2) + ['c', 'C'] * 6),
                      leg=leg_rows(['C'] * (lh // 2) + ['c', 'C'] * ((lh - 2 - lh // 2) // 2 + 1), sole='K'))
        e = s['face_eye']
        rows = lambda w: [('C' * w) if r > e else '.' * w for r in range(hh)]
        paint[p + '_mask'] = Spec(front=rows(hw), side=rows(hd), back=rows(hw), top='.', bottom='C')
        add(s, Bone('mask', (0, 0, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, p + '_mask', 0.3)], parent='head'))

    # Mage: a long robe with a sash and wide sleeves, a tall pointed hat.
    def mage(p):
        def gown(i, j, back=False):
            if j in (belt_row, belt_row + 1):
                return 'g' if abs(i - mid) < 1 and not back and j == belt_row else 'D'
            if not back and j < 3 and abs(abs(i - mid) - (2.5 - j)) < 0.8:
                return 'T'
            return 'C'
        outfit_layers(s, paint, p, body=Spec(bands=['C'] * bh, front=cells(bw, bh, gown), back=cells(bw, bh, lambda i, j: gown(i, j, True)),
                                             top='C'),
                      arm=arm_rows(['C'] * (ah - hand - 2) + ['T', 'T']), leg=leg_rows(['C']))
        robe(p + '_robe', 99, ['C'] * 30 + ['T'], front=lambda w, n: cells(w, n, lambda i, j: 'T' if j == n - 1 or abs(i - (w - 1) / 2) < 1 else 'C'))
        brim, b = hw + 4, hd + 4
        paint[p + '_brim'] = Spec(bands=['C'], top=cells(brim, b, lambda i, j: 'C'), bottom='c')
        paint[p + '_cone0'] = Spec(bands=['D', 'C', 'C'], top='C', bottom='c')
        paint[p + '_cone1'] = Spec(bands=['C', 'C', 'c'], top='C', bottom='c')
        paint[p + '_tip'] = Spec(bands=['C', 'C', 'g'], top='C', bottom='c')
        add(s, Bone('hat', (0, -hh - HAIR_INFLATE, 0), [Box(-brim / 2, -1, -b / 2, brim, 1, b, p + '_brim')], parent='head'))
        add(s, Bone('hat_cone', (0, -1, 0.5), [Box(-(hw - 2) / 2, -3, -(hd - 2) / 2, hw - 2, 3, hd - 2, p + '_cone0'),
                                               Box(-(hw - 4) / 2, -6, -(hd - 4) / 2 + 0.5, hw - 4, 3, hd - 4, p + '_cone1')],
                    deg(-8, 0, 0), 'hat'))
        add(s, Bone('hat_tip', (0, -6, 1), [Box(-1, -3, -1, 2, 3, 2, p + '_tip')], deg(-28, 0, 0), 'hat_cone'))

    # Sorcerer: a dark robe with runes, a high stiff collar.
    def sorcerer(p):
        def gown(i, j):
            if j in (belt_row, belt_row + 1):
                return 'C'
            if i in (0, bw - 1) or (abs(i - mid) < 1 and j < belt_row):
                return 'C'
            if j in (2, 5) and abs(i - mid) in (1.5, 2, 2.5):
                return 'j'
            return 'D'
        outfit_layers(s, paint, p, body=Spec(bands=['D'] * bh, front=cells(bw, bh, gown), top='D'),
                      arm=arm_rows(['D'] * 3 + ['C'] + ['D'] * (ah - hand - 6) + ['C', 'C']), leg=leg_rows(['D']))
        robe(p + '_robe', bh + lh - 3 - (belt_row + 2), ['D'] * 30,
             front=lambda w, n: cells(w, n, lambda i, j: 'C' if j >= n - 2 and (i + j) % 2 == 0 else 'd' if j >= n - 2 else 'D'))
        paint[p + '_collar'] = Spec(bands=['C', 'D', 'D', 'D', 'd'], top='C', bottom='d')
        paint[p + '_collar_side'] = Spec(bands=['C', 'D', 'D', 'd'], top='C', bottom='d')
        add(s, Bone('collar', (0, 0, 0), [Box(-bw / 2 - 0.5, -4, bd / 2 - 0.5, bw + 1, 5, 1, p + '_collar'),
                                          Box(-bw / 2 - 0.5, -3, -bd / 2 + 0.5, 1, 4, bd - 1, p + '_collar_side'),
                                          Box(bw / 2 - 0.5, -3, -bd / 2 + 0.5, 1, 4, bd - 1, p + '_collar_side')], parent='body'))

    # Paladin: a plate breastplate with a gold sun, plate arms and greaves, a cape and pauldrons.
    def paladin(p):
        def plate(i, j, back=False):
            b = belt_at(j, i, buckle='g')
            if b:
                return b
            if j == 0:
                return 'g'
            if not back and ((abs(i - mid) < 1 and 2 <= j <= 6) or (j == 4 and abs(i - mid) < 2.6)):
                return 'g'
            return 'N' if j > belt_row else 'M'
        outfit_layers(s, paint, p, body=Spec(bands=['M'] * bh, front=cells(bw, bh, plate), back=cells(bw, bh, lambda i, j: plate(i, j, True)),
                                             top='M'),
                      arm=arm_rows(['M'] * ((ah - hand) // 2 - 1) + ['N'] + ['M'] * 8 + ['g']),
                      leg=leg_rows(['D'] * (lh - 7) + ['M', 'N', 'M', 'M', 'M', 'M', 'N'], sole='N'))
        length = bh + lh - 4
        paint[p + '_cape'] = Spec(bands=['C'] * (length - 1) + ['T'], front=fill('c', bw + 2, length), top='C', bottom='T')
        cloak(s, length, p + '_cape', name='cape')
        paint[p + '_pauldron'] = Spec(bands=['M', 'M', 'g'], top=cells(aw + 1, ad + 1, lambda i, j: 'g' if i in (0, aw) else 'M'),
                                      bottom='N')
        pauldrons(s, p + '_pauldron', name='pauldron', grow=1, height=3)

    # Cleric: a robe with a stole hanging down the front, a cowl on the shoulders and a holy pendant.
    def cleric(p):
        stripe = lambda i, w: abs(abs(i - (w - 1) / 2) - 1.5) < 0.6
        def gown(i, j):
            if stripe(i, bw):
                return 'g' if j == bh - 3 else 'D'
            if j == 0 and abs(i - mid) < 2:
                return 'T'
            return 'C'
        outfit_layers(s, paint, p, body=Spec(bands=['C'] * bh, front=cells(bw, bh, gown), top='C'),
                      arm=arm_rows(['C'] * (ah - hand - 2) + ['D', 'D']), leg=leg_rows(['C']))
        robe(p + '_robe', bh + lh - 2 - (belt_row + 2), ['C'] * 30 + ['T'],
             front=lambda w, n: cells(w, n, lambda i, j: 'T' if j == n - 1 else 'D' if stripe(i, w) else 'C'))
        paint[p + '_cowl'] = Spec(bands=['D', 'D', 'd'], back=grid('DDDDDD', 'DdDDdD', 'dddddd'), top='D', bottom='d')
        hood(s, p + '_cowl', name='cowl')
        paint[p + '_pendant'] = Spec(bands=['g', 'j', 'g'], front=grid('gg', 'jj', 'gg'), top='g', bottom='g')
        add(s, Bone('pendant', (0, 2, -bd / 2 - LAYER_INFLATE), [Box(-1, 0, -1, 2, 3, 1, p + '_pendant')], parent='body'))

    # Druid: a leaf-patched robe tied with rope, a fur mantle and a crown of antlers.
    def druid(p):
        rng = random.Random(len(paint))
        leaves = {(i, j) for i in range(bw) for j in range(bh) if rng.random() < 0.18}
        def gown(i, j):
            if j == belt_row:
                return 'R'
            return 'C' if (i, j) in leaves else 'D'
        outfit_layers(s, paint, p, body=Spec(bands=['D'] * bh, front=cells(bw, bh, gown), back=cells(bw, bh, gown), top='D'),
                      arm=arm_rows(['D'] * (ah - hand - 4) + ['C', 'd', 'C', 'd']),
                      leg=leg_rows(['D'] * (lh - 5) + ['C', 'K', 'C', 'K', 'K']))
        robe(p + '_robe', max(4, lh // 2 + 1), ['D', 'D', 'C', 'D', 'd', 'C', 'd'],
             front=lambda w, n: cells(w, n, lambda i, j: 'd' if j == n - 1 and i % 2 else 'C' if (i * 7 + j * 3) % 5 == 0 else 'D'))
        paint[p + '_mantle'] = Spec(bands=['F', 'f', 'O'], top=cells(bw + 2, bd + 2, lambda i, j: 'f' if (i + j) % 4 == 0 else 'F'),
                                    bottom='O')
        mantle(s, p + '_mantle')
        paint[p + '_band'] = Spec(bands=['C'], front=[''.join('c' if i % 3 == 0 else 'C' for i in range(hw))], top='.', bottom='.')
        add(s, Bone('leaf_band', (0, 0, 0), [Box(-hw / 2, -hh + 1, -hd / 2, hw, 1, hd, p + '_band', 0.7)], parent='head'))
        paint[p + '_antler'] = Spec(bands=['B'], top='B', bottom='B')
        for side, sign in SIDES:
            branch = Box(0.5, -3, -0.5, 1, 1, 1, p + '_antler') if sign > 0 else Box(-1.5, -3, -0.5, 1, 1, 1, p + '_antler')
            add(s, Bone('antler_' + side, (sign * (hw / 2 - 1.5), -hh - 0.5, 0),
                        [Box(-0.5, -4, -0.5, 1, 4, 1, p + '_antler'), branch, Box(-0.5, -6, -1.5, 1, 2, 1, p + '_antler')],
                        deg(-8, 0, sign * 22), 'head'))

    makers = dict(warrior=warrior, knight=knight, archer=archer, ranger=ranger, assassin=assassin, mage=mage,
                  sorcerer=sorcerer, paladin=paladin, cleric=cleric, druid=druid)
    for name in CLASSES:
        n = len(s['groups']['outfit'])
        group(s, 'outfit', lambda name=name, n=n: makers[name]('o%d' % n))


# =====================================================================================================================
# Faces. The head's front is bare skin; the game draws the chosen marks, brows, eyes and mouth over it, in that order.
# Symmetric stamps are given as the left half of an eight-pixel face (' ' leaves the face as it is) and widened for
# nine- and ten-pixel faces; marks are whole rows. Rows are keyed by (anchor, offset): e eyes, b brows, m mouth,
# c chin (last row), t top.

FACE_KINDS = ('marks', 'brows', 'eyes', 'mouth')

EYES = (('normal', {0: ' WE '}), ('dark', {0: ' EE '}), ('big', {0: ' WE ', 1: ' EE '}), ('small', {0: '  E '}),
        ('side', {0: ' EW '}), ('wide', {0: 'WE  '}), ('close', {0: '  WE'}), ('tired', {0: ' WE ', 1: ' XX '}),
        ('lined', {0: 'kWE '}), ('glow', {0: ' GG '}), ('narrow', {0: ' XE '}))
GOBLIN_EYES = (('normal', {0: '  GG ', 1: ' SGP '}), ('round', {0: '  GG ', 1: '  GP '}), ('dull', {0: '  EE ', 1: '  EP '}),
               ('huge', {0: ' GGG ', 1: ' GGP '}), ('small', {0: '   G ', 1: '  GP '}), ('squint', {0: '  XX ', 1: '  GP '}),
               ('wide', {0: ' GG  ', 1: ' GP  '}))
BEAST_EYES = (('normal', {0: ' EP '}), ('round', {0: ' EE '}), ('big', {0: 'EEP '}), ('glow', {0: ' GP '}),
              ('human', {0: ' WE '}), ('slit', {0: ' EP ', 1: ' E  '}), ('fierce', {-1: ' k  ', 0: ' EP '}))
BROWS = (('normal', {0: ' bb '}), ('thick', {0: 'bbb '}), ('light', {0: ' hh '}), ('angry', {-1: ' b  ', 0: '  bb'}),
         ('worried', {-1: '  b ', 0: ' b  '}), ('arched', {-1: ' bb ', 0: 'b   '}), ('unibrow', {0: ' bbb'}),
         ('short', {0: '  b '}), ('none', {}))
BEAST_BROWS = (('normal', {0: ' ff '}), ('dark', {0: ' OO '}), ('thick', {0: 'fff '}), ('angry', {-1: ' O  ', 0: '  OO'}),
               ('none', {}))
MOUTHS = (('normal', {0: '   m'}), ('lips', {0: '   l'}), ('wide', {0: '  mm'}), ('smile', {0: '  m ', 1: '   m'}),
          ('frown', {0: '   m', 1: '  m '}), ('grin', {0: ' mtt'}), ('fangs', {0: '  mm', 1: '  t '}),
          ('open', {0: '  mm', 1: '  mm'}), ('full', {0: '  ll', 1: '   l'}))
GOBLIN_MOUTHS = (('grin', {0: ' Skkk', 1: '  ktk'}), ('smile', {0: '  kkk', 1: '   tk'}), ('closed', {0: ' Skkk'}),
                 ('fang', {0: '   kk', 1: '   kt'}), ('teeth', {0: ' kkkk', 1: ' tktk'}), ('small', {0: '    k'}))
MARKS = (('none', {}),
         ('freckles', {('e', 1): 'S S  S S', ('e', 2): ' S    S '}),
         ('blush', {('e', 1): ' r    r '}),
         ('scar_eye', {('e', -2): '     X  ', ('e', -1): '     X  ', ('e', 1): '     X  ', ('e', 2): '      X '}),
         ('scar_cheek', {('e', 1): ' X      ', ('e', 2): '  X     '}),
         ('war_paint', {('e', 1): ' pp  pp ', ('e', 2): ' p    p '}),
         ('forehead', {('t', 1): ' pppppp '}),
         ('stripes', {('e', -2): '  p  p  ', ('e', -1): '  p  p  ', ('e', 1): '  p  p  ', ('e', 2): '  p  p  '}),
         ('chin', {('c', -1): '   pp   ', ('c', 0): '  p  p  '}),
         ('mole', {('m', -1): '      k '}),
         ('claws', {('e', 1): 'X X     ', ('e', 2): ' X X    '}),
         ('shadow', {('e', 0): 'p      p'}))
NONE = (('none', {}),)


def widen_half(half, w, raw=False):
    """A left half given for an eight-pixel face, made a whole row {w} wide."""
    if not raw:
        if w == 9:
            half = half + half[-1]
        elif w == 10:
            half = ' ' + half
    return mirror_fill(half, w)


def widen_row(row, w):
    if w == 9:
        return row[:4] + ' ' + row[4:]
    if w == 10:
        return ' ' + row + ' '
    return row[:w]


class Face:
    def __init__(self, w, h, eye, brow, mouth, base='s', eyes=EYES, brows=BROWS, mouths=MOUTHS, marks=MARKS, raw=()):
        self.w, self.h, self.eye, self.brow, self.mouth, self.base = w, h, eye, brow, mouth, base
        self.sets = dict(marks=marks, brows=brows, eyes=eyes, mouth=mouths)
        self.raw = raw  # kinds whose halves are already ten pixels wide

    def anchor(self, key):
        name, offset = key
        return dict(e=self.eye, b=self.brow, m=self.mouth, c=self.h - 1, t=0)[name] + offset

    def stamps(self, kind):
        """Every stamp of {kind}: a grid of the face's size, ' ' where it leaves the face alone."""
        out = []
        for name, rows in self.sets[kind]:
            grid_ = [[' '] * self.w for _ in range(self.h)]
            for key, text in rows.items():
                if kind == 'marks':
                    r, full = self.anchor(key), widen_row(text, self.w)
                else:
                    anchor = dict(brows=self.brow, eyes=self.eye, mouth=self.mouth)[kind]
                    r, full = anchor + key, widen_half(text, self.w, kind in self.raw)
                if 0 <= r < self.h:
                    for i, ch in enumerate(full):
                        if ch != ' ':
                            grid_[r][i] = ch
            out.append([''.join(row) for row in grid_])
        return out

    def names(self, kind):
        return [name for name, rows in self.sets[kind]]

    def count(self, kind):
        return len(self.sets[kind])


FEATURE_TOKENS = set('WEePGbmlrktp')


def blank_face(face, token='s'):
    """A face grid with its eyes, brows, mouth and paint taken off: the stamps put them back."""
    return [''.join(token if ch in FEATURE_TOKENS else ch for ch in row) for row in face]


def face_atlas(model, palette, custom):
    """The stamps of every kind, one row per kind (marks, brows, eyes, mouth), one column per choice."""
    face = model.face
    columns = max(face.count(kind) for kind in FACE_KINDS)
    img = Image.new('RGBA', (face.w * columns, face.h * len(FACE_KINDS)), (0, 0, 0, 0))
    mask = Image.new('RGBA', img.size, (0, 0, 0, 0))
    px, mx = img.load(), mask.load()
    rng = random.Random(zlib.crc32(model.key.encode()))
    for k, kind in enumerate(FACE_KINDS):
        for n, stamp in enumerate(face.stamps(kind)):
            for j, row in enumerate(stamp):
                for i, token in enumerate(row):
                    if token in ' .':
                        continue
                    paint_texel(px, mx, n * face.w + i, k * face.h + j, token, 0, i / (face.w - 1), j / (face.h - 1),
                                'front', rng, palette, custom)
    return img, mask


# =====================================================================================================================
# The races: body, face, the race's own pieces, every choice of the look and the everyday clothes (outfit 0, tagged in
# build()). Faces are bare: the stamps draw eyes, brows and mouth.

EVERYDAY = {'belt', 'skirt', 'cloak', 'hood', 'mantle', 'pauldron_right', 'pauldron_left', 'bracer_right', 'bracer_left',
            'boot_right', 'boot_left'}


def ear_choices(s, makers):
    """One ear choice per maker (called with the choice number), None for no ears."""
    for maker in makers:
        n = len(s['groups']['ears'])
        group(s, 'ears', *([lambda maker=maker, n=n: maker(n)] if maker else []))


def humanlike_ears(s, paint, face):
    ear_choices(s, [None, lambda n: side_ears(s, paint, n, face.eye - 1),
                    lambda n: side_ears(s, paint, n, face.eye - 1, 'pointed')])


def bare_face(hw, hh, nose_row, shade_row=True):
    rows = ['s' * hw for _ in range(hh)]
    if shade_row:
        mid = (hw - 2) // 2
        rows[nose_row] = 's' * mid + 'SS' + 's' * (hw - mid - 2) if hw % 2 == 0 else 's' * (hw // 2) + 'S' + 's' * (hw // 2)
    rows[-1] = 'S' + 's' * (hw - 2) + 'S'
    return rows


def human(sex):
    female = sex == 'female'
    s = humanoid((8, 8, 8), (8, 12, 4), (3 if female else 4, 12, 4), (4, 12, 4))
    paint = {}
    face = Face(8, 8, eye=4, brow=3, mouth=6)
    paint['head'] = head_spec(bare_face(8, 8, 5), 8, 8, 8)
    hair_library(s, paint)
    beard_library(s, paint, face) if not female else no_beard(s)
    nose_library(s, paint, face, [None, (2, 1, 1, 0), (2, 2, 1, 0), (1, 1, 1, 0), (3, 2, 1, 0), (2, 3, 1, -8)])
    humanlike_ears(s, paint, face)
    if not female:
        belt(s, 9)
        skirt(s, 11, 3, 'tunic_tail', flare=0.5)
        paint['body'] = tunic_body(8, 12, 4, 9)
        paint['tunic_tail'] = Spec(bands=['C', 'C', 'T'], top='C', bottom='c')
        paint['arm'] = arm_spec(12, extra={0: 'C'})
        paint['leg'] = leg_spec(12, top='D', boot_rows=5)
        boots(s, 5)
    else:
        belt(s, 7, 'sash')
        skirt(s, 9, 9, 'dress', flare=1)
        paint['body'] = Spec(bands=['C'] * 12,
                             front=sym('TTsss', 'CTTss', 'CCTsT', 'CCCTu', 'CCCCT', 'CCCCu', 'CCCCT',
                                       'CCCCC', 'CCCCC', 'CCCCC', 'CCCCC', 'CCCCC', w=8),
                             back=sym('CCTTT', 'CCCCC', *(['CCCCC'] * 10), w=8), top='C')
        paint['sash'] = Spec(bands=['T', 'u'], front=sym('TTTT', 'uuuu', w=8), top='T')
        paint['dress'] = Spec(bands=['C'] * 8 + ['T'],
                              front=sym('CCAAA', 'CCAAA', 'CCAAA', 'CCAAA', 'CCAAA', 'CCAAA', 'CCAAA', 'CCAAA', 'TTTTT', w=10),
                              top='C', bottom='c')
        paint['arm'] = arm_spec(12, cuff='T', extra={0: 'C'})
        paint['leg'] = leg_spec(12, top='d', boot_rows=3)
    paint.setdefault('belt', belt_spec(8, 4))
    paint['boot'] = Spec(bands=['L', 'K'], top='L')
    return s, paint, face


def elf(sex, dark=False):
    female = sex == 'female'
    s = humanoid((8, 8, 8), (7, 11, 4), (3, 13, 3), (3, 13, 3))
    paint = {}
    face = Face(8, 8, eye=4, brow=3, mouth=6)
    paint['head'] = head_spec(bare_face(8, 8, 5), 8, 8, 8)
    hair_library(s, paint, tie='g' if not dark else 'M', bead='g')
    no_beard(s)
    nose_library(s, paint, face, [None, (1, 1, 1, 0), (2, 1, 1, 0), (2, 2, 1, -6)])
    lift = 32 if not dark else 24
    ear_choices(s, [lambda n: pointed_ears(s, paint, n, 5, 2, lift, 30),
                    lambda n: pointed_ears(s, paint, n, 3, 2, 20, 24),
                    lambda n: pointed_ears(s, paint, n, 7, 2, 44, 26),
                    lambda n: pointed_ears(s, paint, n, 5, 2, -16, 34)])
    if not female:
        cloak(s, 17)
        hood(s)
        belt(s, 8)
        skirt(s, 10, 4, 'tunic_tail', flare=0.5)
        paint['body'] = Spec(bands=['C'] * 11,
                             front=sym('CTss', 'CCTs', 'CCCT', 'CCCT', 'CCCu', 'CCCT', 'CCCu', 'CCCT', 'CCCC', 'CCCC', 'CCCC', w=7),
                             back=fill('C', 7, 11), top='C')
        paint['tunic_tail'] = Spec(bands=['C', 'C', 'C', 'T'], front=sym('CCCT', 'CCCT', 'CCCT', 'TTTT', w=8), top='C', bottom='c')
        paint['arm'] = arm_spec(13, cuff='L', hand_rows=3, cuff_rows=4, extra={0: 'C', 9: 'K'})
        paint['leg'] = leg_spec(13, top='D', boot_rows=7, cuff='L')
        boots(s, 7)
    else:
        belt(s, 6, 'sash')
        skirt(s, 8, 11, 'dress', flare=1)
        paint['body'] = Spec(bands=['C'] * 11,
                             front=sym('TTss', 'CTTs', 'CCTT', 'CCCT', 'CCCC', 'CCCC', 'CCCC', 'CCCC', 'CCCC', 'CCCC', 'CCCC', w=7),
                             back=sym('CTTT', *(['CCCC'] * 10), w=7), top='C')
        paint['sash'] = Spec(bands=['T', 'u'], front=sym('TTTj', 'uuuu', w=7), top='T')
        paint['dress'] = Spec(bands=['C'] * 9 + ['T', 'u'],
                              front=sym('CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'TTTTT', 'uuuuu', w=9),
                              top='C', bottom='c')
        paint['arm'] = arm_spec(13, cuff='T', hand_rows=3, cuff_rows=2, extra={0: 'C'})
        paint['leg'] = leg_spec(13, top='D', boot_rows=4, cuff='L')
    paint['belt'] = belt_spec(7, 4, buckle='M' if dark else 'g')
    paint['boot'] = Spec(bands=['L', 'K'], top='L')
    paint['cloak'] = Spec(bands=['Q'] * 16 + ['q'], front=fill('q', 9, 17),
                          back=[('Q' if j < 15 else 'q') * 9 if j % 5 else 'QQQQQQQQQ' for j in range(16)] + ['TqTqTqTqT'],
                          top='Q', bottom='q')
    paint['hood'] = Spec(bands=['Q', 'Q', 'q'], back=grid('QQQQQQ', 'QqQQqQ', 'qqqqqq'), top='Q', bottom='q')
    return s, paint, face


def dwarf(sex):
    female = sex == 'female'
    s = humanoid((9, 9, 8), (11, 12, 7), (4, 12, 4), (4, 11, 5))
    paint = {}
    face = Face(9, 9, eye=4, brow=3, mouth=7)
    paint['head'] = head_spec(bare_face(9, 9, 6, shade_row=False), 9, 9, 8)
    hair_library(s, paint, tie='M', bead='M')
    beard_library(s, paint, face)
    noses = [(3, 3, 2, 0), (4, 2, 2, 0), (3, 2, 3, 0), (2, 3, 2, -6), None] if not female else \
        [(3, 2, 1, 0), (2, 2, 1, 0), (3, 3, 2, 0), None]
    for v in noses:
        n = len(s['groups']['nose'])
        group(s, 'nose', *([lambda v=v, n=n: nose(s, paint, n, v[0], v[1], v[2], face.eye, v[3])] if v else []))
    humanlike_ears(s, paint, face)
    if not female:
        pauldrons(s)
        paint['pauldron'] = Spec(bands=['M', 'M', 'N'], front=grid('MgMgM', 'MMMMM', 'NNNNN'), back=grid('MgMgM', 'MMMMM', 'NNNNN'),
                                 top=grid('MMMMM', 'MgMgM', 'MMMMM', 'MgMgM', 'MMMMM'), bottom='N')
        belt(s, 8)
        paint['body'] = Spec(bands=['C'] * 12,
                             front=sym('CCCCss', 'CCCCCs', 'CCCCCT', 'CCCCCT', 'CCCCCT', 'CCCCCT', 'CCCCCT', 'CCCCCT',
                                       'CCCCCT', 'CCCCCT', 'cccccc', 'cccccc', w=11),
                             back=fill('C', 11, 12), top='C')
        paint['arm'] = arm_spec(12, cuff='L', cuff_rows=3, extra={0: 'C'})
        paint['leg'] = leg_spec(11, top='D', boot_rows=5, cuff='L')
        boots(s, 5)
        paint['belt'] = Spec(bands=['L', 'K'], front=sym('LLLggg', 'KKKgLg', w=11), top='L', bottom='K')
    else:
        belt(s, 8)
        skirt(s, 10, 7, 'dress', flare=1)
        paint['body'] = Spec(bands=['C'] * 12,
                             front=sym('TTTTss', 'CTTTTs', 'CCCCTT', 'CCCCAA', 'CCCCAA', 'CCCCAA', 'CCCCAA', 'CCCCAA',
                                       'CCCCAA', 'CCCCAA', 'CCCCAA', 'CCCCAA', w=11),
                             back=fill('C', 11, 12), top='C')
        paint['dress'] = Spec(bands=['C'] * 6 + ['T'],
                              front=sym('CCCAAAA', 'CCCAAAA', 'CCCAAAA', 'CCCAAAA', 'CCCAAAA', 'CCCAAAA', 'TTTTTTT', w=13),
                              top='C', bottom='c')
        paint['arm'] = arm_spec(12, cuff='T', cuff_rows=1, bare_rows=0, extra={0: 'C'})
        paint['leg'] = leg_spec(11, top='d', boot_rows=4, cuff='L')
        paint['belt'] = belt_spec(11, 7)
    paint['boot'] = Spec(bands=['L', 'K'], top='L')
    return s, paint, face


def goblin(sex):
    female = sex == 'female'
    s = humanoid((10, 9, 8), (7, 10, 4), (3, 13, 3), (3, 13, 3))
    paint = {}
    face = Face(10, 9, eye=3, brow=2, mouth=6, eyes=GOBLIN_EYES, mouths=GOBLIN_MOUTHS, raw=('eyes', 'mouth'))
    paint['head'] = head_spec(blank_face(grid('ssssssssss', 'ssssssssss', 'ssssssssss', 'ssssssssss', 'sSssssssSs',
                                              'ssssssssss', 'sSssssssSs', 'ssssssssss', 'SssssssssS')),
                              10, 9, 8, side=[('S' + 's' * 7) for _ in range(9)], back='s', top='s')
    hair_library(s, paint, tie='R', bead='R')
    no_beard(s)
    for v in [(2, 2, 3, 18), (2, 2, 5, 25), (3, 2, 3, 10), (2, 1, 2, 10)]:
        n = len(s['groups']['nose'])
        group(s, 'nose', lambda v=v, n=n: nose(s, paint, n, v[0], v[1], v[2], face.eye + 1, v[3]))
    ear_choices(s, [lambda n: goblin_ears(s, paint, n, 6, 4),
                    lambda n: goblin_ears(s, paint, n, 8, 5, droop=-8),
                    lambda n: goblin_ears(s, paint, n, 6, 4, droop=32, turn=-10),
                    lambda n: goblin_ears(s, paint, n, 4, 3, droop=-24)])
    if female:
        skirt(s, 6, 6, 'rags', flare=1)
        paint['body'] = Spec(bands=['C'] * 10,
                             front=sym('Csss', 'CCss', 'CCCs', 'CCCC', 'CcCC', 'CCCC', 'CCCC', 'CCCC', 'CCCC', 'CCCC', w=7),
                             back=fill('C', 7, 10), top='C')
        paint['rags'] = Spec(bands=['C'] * 5 + ['c'], front=sym('RRRRR', 'CCCCC', 'CcCCC', 'CCCcC', 'CCCCC', 'CccCC', w=9),
                             back=sym('RRRRR', 'CCCCC', 'CCCCC', 'CcCCC', 'CCCCC', 'cCccC', w=9),
                             side=grid('RRRRRR', 'CCCCCC', 'CCcCCC', 'CCCCCC', 'CCCCCC', 'CcCccC'), top='C', bottom='c')
        paint['arm'] = arm_spec(13, sleeve='s', cuff='L', cuff_rows=2, hand_rows=3, extra={})
        paint['leg'] = bare_leg_spec(13, 's', 0)
    else:
        belt(s, 7, 'rope')
        paint['body'] = Spec(bands=['L'] * 10,
                             front=sym('Lsss', 'LLss', 'LLss', 'LLss', 'KLLs', 'LLLs', 'LLKs', 'LLLs', 'DDDD', 'DDDD', w=7),
                             back=sym('LLLL', 'LLLL', 'LKLL', 'LLLL', 'LLLL', 'LLLK', 'LLLL', 'LLLL', 'DDDD', 'DDDD', w=7), top='L')
        paint['rope'] = Spec(bands=['R', 'R'], front=sym('RRRR', 'RRRR', w=7), top='R', bottom='R')
        paint['arm'] = arm_spec(13, sleeve='s', cuff='L', cuff_rows=2, hand_rows=3)
        paint['leg'] = Spec(bands=['D'] * 5 + ['s'] * 7 + ['S'],
                            front=grid('DDD', 'DDD', 'DdD', 'DDD', 'DDd', 'sss', 'sss', 'sss', 'sss', 'sss', 'sss', 'sss', 'nSn'),
                            bottom='S')
    return s, paint, face


def orc(sex):
    female = sex == 'female'
    s = humanoid((9, 9, 8), (11, 12, 6), (5 if not female else 4, 13, 5 if not female else 4), (5, 11, 5))
    paint = {}
    face = Face(9, 9, eye=4, brow=2, mouth=7, brows=NONE, mouths=NONE)
    paint['head'] = head_spec(grid('SSSSSSSSS', 'SSSSSSSSS', 'sssssssss', 'sssssssss', 'sssssssss', 'sssXsXsss',
                                   'sssssssss', 'sssssssss', 'sssssssss'),
                              9, 9, 8, side=[('S' * 8) if j < 3 else ('S' + 's' * 7) for j in range(9)], back='S', top='S')
    brow_ridge(s, 2)
    jaw(s, 7, 3, 2, 6)
    tusks(s, 2.5, 2 if not female else 1, 7, 2)
    paint['brow'] = Spec(bands=['s', 'S'], front=grid('SSSSSSSSS', 'SbbSSSbbS'), top='S', bottom='X')
    paint['jaw'] = Spec(bands=['s', 's', 'S'], front=grid('smmmmms', 'sssssss', 'SSSSSSS'), top='s', bottom='S')
    paint['tusk'] = Spec(bands=['B'], top='B', bottom='B')
    hair_library(s, paint, tie='B', bead='B')
    if not female:
        beard_library(s, paint, face, front=2, only=('none', 'moustache', 'goatee', 'moustache_goatee', 'short', 'long', 'braided'))
    else:
        no_beard(s)
    nose_library(s, paint, face, [None, (3, 1, 1, 0), (2, 2, 2, -10)])
    ear_choices(s, [lambda n: pointed_ears(s, paint, n, 3, 2, 12, 22, row=4), None])
    if not female:
        pauldrons(s, 'pauldron', sides=('left',))
        paint['pauldron'] = Spec(bands=['L', 'L', 'K'], front=grid('LBLLBL', 'LLLLLL', 'KKKKKK'),
                                 top=grid('BLLLLB', 'LLLLLL', 'LLBBLL', 'LLBBLL', 'LLLLLL', 'BLLLLB'), bottom='K')
        belt(s, 9)
        skirt(s, 11, 4, 'kilt', flare=1)
        paint['body'] = Spec(bands=['s'] * 12,
                             front=grid('ssssLssssss', 'sssssLsssss', 'ssSsssLsSss', 'sssssssLsss', 'ssssssssLss', 'sssBsBssssL',
                                        'ssssBssssss', 'sssssssssss', 'sSsssssssSs', 'sssssssssss', 'sssssssssss', 'sssssssssss'),
                             back=grid('ssssssssssL', 'sssssssssLs', 'ssssssssLss', 'sssssssLsss', 'ssssssLssss', 'sssssLsssss',
                                       'ssssLssssss', 'sssssssssss', 'sssssssssss', 'sssssssssss', 'sssssssssss', 'sssssssssss'),
                             top='s')
        paint['kilt'] = Spec(bands=['F', 'F', 'F', 'O'], front=sym('FFFFFFL', 'FOFFFFL', 'FFFOFFL', 'OFOFOOO', w=13),
                             back=sym('FFFFFFF', 'FFOFFFF', 'FFFFOFF', 'FOFOOOF', w=13), top='F', bottom='O')
        paint['arm'] = arm_spec(13, sleeve='s', cuff='L', cuff_rows=4, hand_rows=3)
        paint['leg'] = Spec(bands=['D'] * 5 + ['F', 'F', 'O', 'F', 'F', 'O'], bottom='K')
    else:
        belt(s, 9)
        skirt(s, 11, 5, 'kilt', flare=1)
        paint['body'] = Spec(bands=['s'] * 12,
                             front=sym('ssssss', 'ssssss', 'LLLLLL', 'LLLLKL', 'LLLLLL', 'ssssss', 'ssssss', 'ssssss',
                                       'ssssss', 'ssssss', 'ssssss', 'ssssss', w=11),
                             back=sym('ssssss', 'ssssss', 'LLLLLL', 'LLLLLL', 'LLLLLL', *(['ssssss'] * 7), w=11), top='s')
        paint['kilt'] = Spec(bands=['F', 'F', 'F', 'F', 'O'], front=sym('FFFFFFF', 'FOFFFFF', 'FFFOFFF', 'FFFFFOF', 'OFOFOOO', w=13),
                             back=sym('FFFFFFF', 'FFOFFFF', 'FFFFOFF', 'FOFFFFF', 'FOFOOOF', w=13), top='F', bottom='O')
        paint['arm'] = arm_spec(13, sleeve='s', cuff='L', cuff_rows=3, hand_rows=3)
        paint['leg'] = Spec(bands=['s'] * 5 + ['F', 'F', 'O', 'F', 'F', 'O'], bottom='K')
    paint['belt'] = belt_spec(11, 6, buckle='B')
    return s, paint, face


def muzzle_spec(w, h, d):
    front = ['f' + 'k' * (w - 2) + 'f'] + ['f' * w] * (h - 2) + ['o' + 'm' * (w - 2) + 'o']
    top = ['F' + 'f' * (w - 2) + 'F'] * (d - 1) + ['f' + 'k' * (w - 2) + 'f']
    side = ['F' * (d - 1) + 'f'] + ['f' * d] * (h - 2) + ['o' * (d - 1) + 'm']
    return Spec(bands=['f'] * (h - 1) + ['o'], front=front, top=top, side=side, bottom='o')


def beastfolk(sex):
    female = sex == 'female'
    s = humanoid((8, 7, 7), (8, 12, 4), (4 if not female else 3, 12, 4), (4, 13, 4))
    paint = {}
    face = Face(8, 7, eye=3, brow=2, mouth=6, base='F', eyes=BEAST_EYES, brows=BEAST_BROWS, mouths=NONE)
    paint['head'] = Spec(front=grid('FFFFFFFF', 'FFFFFFFF', 'FFFFFFFF', 'FFFFFFFF', 'ffFFFFff', 'ffFFFFff', 'ffffffff'),
                         side=['F' * 7 for _ in range(7)], back='F', top='F', bottom='f')
    tail(s, 4, 5)
    paint['tail'] = Spec(bands=['F', 'F', 'F'], top=fill('F', 3, 4), bottom=fill('f', 3, 4), side=fill('F', 4, 3))
    paint['tail_tip'] = Spec(bands=['f', 'f'], top=grid('FF', 'Ff', 'ff', 'ff', 'ff'), bottom='f', side=fill('f', 5, 2))
    hair_library(s, paint, tie='T', bead='T')
    no_beard(s)
    for w, h, d in [(4, 3, 3), (4, 2, 2), (4, 3, 4), (5, 3, 3), (3, 2, 3)]:
        n = len(s['groups']['nose'])
        part = 'n%d_muzzle' % n
        paint[part] = muzzle_spec(w, h, d)
        group(s, 'nose', lambda w=w, h=h, d=d, part=part: muzzle(s, w, h, d, 4, part))
    ear_choices(s, [lambda n, k=k: animal_ears(s, paint, n, k) for k in ('pointed', 'round', 'tall', 'floppy')])
    if not female:
        belt(s, 9)
        paint['body'] = Spec(bands=['F'] * 12,
                             front=sym('LLFf', 'LFff', 'LFff', 'LFff', 'LFff', 'LFff', 'LFff', 'LFff', 'LFff', 'DDDD', 'DDDD', 'DDDD', w=8),
                             back=sym('LLLL', 'LLLL', 'LLLL', 'LLLL', 'LLLL', 'LLLL', 'LLLL', 'LLLL', 'LLLL', 'DDDD', 'DDDD', 'DDDD', w=8),
                             top='L')
        paint['arm'] = arm_spec(12, sleeve='F', cuff='L', cuff_rows=3, hand='O', hand_rows=2)
        paint['leg'] = Spec(bands=['D'] * 6 + ['F'] * 5 + ['O', 'O'],
                            front=grid('DDDD', 'DDDD', 'DDDD', 'DdDD', 'DDDD', 'dDdD', 'FFFF', 'FFFF', 'FFFF', 'FFFF', 'FFFF', 'OOOO', 'nOnO'),
                            bottom='O')
        paint['belt'] = belt_spec(8, 4, buckle='M')
    else:
        belt(s, 8, 'sash')
        skirt(s, 10, 6, 'wrap', flare=1)
        paint['body'] = Spec(bands=['F'] * 12,
                             front=sym('Ffff', 'Ffff', 'CCCC', 'CCCC', 'CCCC', 'CCCT', 'Ffff', 'Ffff', 'FFff', 'Ffff', 'FFFF', 'FFFF', w=8),
                             back=sym('FFFF', 'FFFF', 'CCCC', 'CCCC', 'CCCC', 'CCCC', *(['FFFF'] * 6), w=8), top='F')
        paint['sash'] = Spec(bands=['T', 'u'], front=sym('TTTj', 'uuuu', w=8), top='T')
        paint['wrap'] = Spec(bands=['C'] * 5 + ['T'], front=grid('CCCCCCTCCC', 'CCCCCCTCCC', 'CCCCCCTCCC', 'CCCCCCTCCC', 'CCCCCCTCCC', 'TTTTTTTTTT'),
                             top='C', bottom='c')
        paint['arm'] = arm_spec(12, sleeve='F', cuff='T', cuff_rows=1, hand='O', hand_rows=2)
        paint['leg'] = Spec(bands=['F'] * 11 + ['O', 'O'], front=grid(*(['FFFF'] * 11), 'OOOO', 'nOnO'), bottom='O')
    return s, paint, face


def giant(sex):
    female = sex == 'female'
    s = humanoid((8, 8, 8), (12, 12, 7), (5, 14, 5), (5, 12, 6))
    paint = {}
    face = Face(8, 8, eye=4, brow=3, mouth=6)
    paint['head'] = head_spec(bare_face(8, 8, 5), 8, 8, 8)
    hair_library(s, paint, tie='L', bead='g')
    beard_library(s, paint, face) if not female else no_beard(s)
    nose_library(s, paint, face, [None, (2, 2, 1, 0), (3, 2, 1, 0), (2, 3, 2, -6)])
    humanlike_ears(s, paint, face)
    if not female:
        belt(s, 9)
        paint['body'] = tunic_body(12, 12, 7, 9, laces=False, neck='round', under='c')
        paint['arm'] = arm_spec(14, cuff='T', cuff_rows=1, hand_rows=4, extra={0: 'C'})
        paint['leg'] = leg_spec(12, top='D', boot_rows=5, cuff='F', boot='O')
        boots(s, 5, 'fur_boot')
    else:
        belt(s, 8)
        skirt(s, 10, 9, 'dress', flare=1)
        paint['body'] = Spec(bands=['C'] * 12,
                             front=sym('TTTsss', 'CTTTss', 'CCCTTT', 'CCCCCC', 'CCCCCC', 'CCCCCC', *(['CCCCCC'] * 6), w=12),
                             back=fill('C', 12, 12), top='C')
        paint['dress'] = Spec(bands=['C'] * 7 + ['T', 'u'],
                              front=sym('CCCCCCC', 'CCCCCCC', 'CCCCCCC', 'CCCCCCC', 'CCCCCCC', 'CCCCCCC', 'CCCCCCC', 'TjTTjTT', 'uuuuuuu', w=14),
                              top='C', bottom='c')
        paint['arm'] = arm_spec(14, cuff='T', cuff_rows=1, hand_rows=4, extra={0: 'C'})
        paint['leg'] = leg_spec(12, top='d', boot_rows=3, cuff='F', boot='O')
    mantle(s)
    pauldrons(s, 'fur_pauldron')
    paint['mantle'] = Spec(bands=['F', 'f', 'O'], front=sym('FFFFFFF', 'fFffffF', 'OOOOOOg', w=14),
                           back=sym('FFFFFFF', 'FfFFfFF', 'OOOOOOO', w=14), top=sym('FFFFFFF', 'FfFFFFF', 'FFF....', 'FFF....',
                                                                                    'FFF....', 'FFF....', 'FFF....', 'FfFFFFF', 'FFFFFFF', w=14),
                           bottom='O')
    paint['fur_pauldron'] = Spec(bands=['F', 'f', 'O'], top=grid('FFFFFF', 'FfFFfF', 'FFFFFF', 'FFfFFF', 'FfFFFF', 'FFFFFF'), bottom='O')
    paint['belt'] = belt_spec(12, 7, buckle='M')
    paint['fur_boot'] = Spec(bands=['F', 'O'], top='F')
    return s, paint, face


BUILDERS = {
    'human': human,
    'elf': lambda sex: elf(sex),
    'dark_elf': lambda sex: elf(sex, dark=True),
    'dwarf': dwarf,
    'goblin': goblin,
    'orc': orc,
    'beastfolk': beastfolk,
    'giant': giant,
}

# =====================================================================================================================
# Palettes: two looks per race and sex. Keys not given fall back to DEFAULTS; colours are hex.

DEFAULTS = dict(sclera='#ecebe2', pupil='#141418', ink='#1b1512', tooth='#efe9d6', bone='#e7dfc4', gold='#e0b04a',
                metal='#9ba1a8', gem='#4fc3d9', rope='#b49a68', nail='#d9c8b0', paint='#7a2a22', apron='#e6dcc0',
                glow='#ff5a4a', mouth='#7a4038', fur='#8a6a4a', fur_light='#d9c3a0', cloak='#3a5a34')


def palette(**colours):
    p = dict(DEFAULTS)
    p.update(colours)
    out = {k: hexc(v) for k, v in p.items()}
    out.setdefault('brow', shade(out['hair'], 0.62))
    out.setdefault('lip', shade((out['skin'][0], int(out['skin'][1] * 0.72), int(out['skin'][2] * 0.72)), 0.88))
    out.setdefault('blush', (min(255, out['skin'][0] + 6), int(out['skin'][1] * 0.86), int(out['skin'][2] * 0.86)))
    if 'mouth' not in colours:
        out['mouth'] = shade(out['skin'], 0.62)
    if 'brow' in colours:
        out['brow'] = hexc(colours['brow'])
    return out


PALETTES = {
    'human': {
        'male': [palette(skin='#e2b593', hair='#5b3a24', eye='#3b6fb0', cloth='#3f5f8c', cloth2='#6b5a44', trim='#c9b07a', leather='#6e4528'),
                 palette(skin='#a5714c', hair='#1d1612', eye='#4a321e', cloth='#8c3a2e', cloth2='#4a4a52', trim='#d8c49a', leather='#4e321d')],
        'female': [palette(skin='#efc7a6', hair='#a5602e', eye='#3f8a5a', cloth='#7a3550', cloth2='#4f3a33', trim='#e8d3a0', leather='#6e4528', apron='#efe6d0'),
                   palette(skin='#8e5c3c', hair='#20160f', eye='#5a3a22', cloth='#2f5c6e', cloth2='#3a3236', trim='#e3c27a', leather='#4e321d', apron='#e3dcc8')],
    },
    'elf': {
        'male': [palette(skin='#f3dac2', hair='#ecd27c', eye='#3fae72', cloth='#3f7a45', cloth2='#5b4a32', trim='#d9c46a', leather='#7a5a36', cloak='#2e5a36'),
                 palette(skin='#e8c9ac', hair='#b8743a', eye='#4f8fd8', cloth='#3b5e8c', cloth2='#4a4438', trim='#cfd8e0', leather='#6a4b2c', cloak='#2e4466')],
        'female': [palette(skin='#f6dfca', hair='#f0dc96', eye='#3fae72', cloth='#e9e3cc', cloth2='#5b4a32', trim='#5aa36a', leather='#7a5a36', gold='#e8c45a', gem='#55d08a'),
                   palette(skin='#ecd0b5', hair='#c26a36', eye='#5a9ae0', cloth='#3f6e9a', cloth2='#4a4438', trim='#e8e0c8', leather='#6a4b2c', gold='#d8dde2', gem='#6ab4f0')],
    },
    'dark_elf': {
        'male': [palette(skin='#8a80a2', hair='#f0ecf4', eye='#d23a4a', glow='#ff4a5a', cloth='#3a2e4a', cloth2='#2a2434', trim='#9a5ab4', leather='#403848', metal='#c9ccd6', cloak='#241c2e', paint='#e8e4f0', sclera='#cfc8dc'),
                 palette(skin='#756c8e', hair='#cfc8dc', eye='#e8b030', glow='#ffc43a', cloth='#26323f', cloth2='#20242e', trim='#4f8aaa', leather='#36323c', metal='#b8bcc6', cloak='#1a2230', paint='#6fd0e0', sclera='#c4c0d0')],
        'female': [palette(skin='#9086a8', hair='#f4f0f8', eye='#d23a4a', glow='#ff4a5a', cloth='#4a2e5c', cloth2='#2a2434', trim='#c9ccd6', leather='#2e2833', gold='#c9ccd6', gem='#ff4a6a', sclera='#d4cde0'),
                   palette(skin='#7a7194', hair='#d8d0e4', eye='#e8b030', glow='#ffc43a', cloth='#284454', cloth2='#20242e', trim='#c9b46a', leather='#26232c', gold='#c9b46a', gem='#ffc43a', sclera='#c8c4d4')],
    },
    'dwarf': {
        'male': [palette(skin='#d99c7c', hair='#a8441f', eye='#3a5a7a', cloth='#7a2f26', cloth2='#5e4a32', trim='#c9a24a', leather='#5a3a22', metal='#9aa0a8'),
                 palette(skin='#c48566', hair='#3a2c24', eye='#4a3420', cloth='#2f5240', cloth2='#4a3a2a', trim='#b8bcc4', leather='#4a3020', metal='#b0905a')],
        'female': [palette(skin='#e2a888', hair='#c0602a', eye='#3a6a5a', cloth='#6a3a5a', cloth2='#4a3a2a', trim='#d8b45a', leather='#5a3a22', apron='#d8ccb0'),
                   palette(skin='#c08566', hair='#5a3a26', eye='#4a3420', cloth='#3a4a6a', cloth2='#3a3028', trim='#c9a24a', leather='#4a3020', apron='#cfc4aa')],
    },
    'goblin': {
        'male': [palette(skin='#7fa64c', hair='#2a2a18', eye='#2a2a18', glow='#f0d43a', cloth='#6a5a3a', cloth2='#5a4a32', trim='#8a3a2a', leather='#5e4a2c', mouth='#3a2a1a', blush='#9a6a5a'),
                 palette(skin='#5f8c48', hair='#3a2a1a', eye='#2a2a18', glow='#f08a3a', cloth='#4a4a30', cloth2='#4a3a2a', trim='#6a6a3a', leather='#4a3a24', mouth='#2e2216', blush='#8a5a4a')],
        'female': [palette(skin='#86ad55', hair='#3a2a1a', eye='#2a2a18', glow='#f0d43a', cloth='#7a4a3a', cloth2='#5a4a32', trim='#a88a4a', leather='#5e4a2c', mouth='#3a2a1a', blush='#c0786a'),
                   palette(skin='#679450', hair='#1e1a10', eye='#2a2a18', glow='#e0e03a', cloth='#4a5a3a', cloth2='#4a3a2a', trim='#8a6a3a', leather='#4a3a24', mouth='#2e2216', blush='#b06a5a')],
    },
    'orc': {
        'male': [palette(skin='#7c9c50', hair='#151210', eye='#c8382a', sclera='#e0d8a8', cloth='#5a3a28', cloth2='#4a3a2c', trim='#8a2a22', leather='#4a3220', fur='#6a5038', paint='#8a2420'),
                 palette(skin='#6a8c58', hair='#2a1f18', eye='#e0a030', sclera='#d8d0a0', cloth='#4a4a52', cloth2='#3e362c', trim='#6a5a3a', leather='#3e2a1a', fur='#4a3a2e', paint='#2a4a8a')],
        'female': [palette(skin='#86a65a', hair='#1a1410', eye='#c8382a', sclera='#e4dcb0', cloth='#5a3a28', cloth2='#4a3a2c', trim='#8a2a22', leather='#5a3a24', fur='#7a5a3e'),
                   palette(skin='#73945e', hair='#2e2218', eye='#e0a030', sclera='#dcd4a8', cloth='#4a4a52', cloth2='#3e362c', trim='#6a5a3a', leather='#46301e', fur='#5a4632')],
    },
    'beastfolk': {
        'male': [palette(skin='#b88050', fur='#b4743e', fur_light='#ecd8b8', hair='#7a4a26', eye='#e0a020', cloth='#4a6a3a', cloth2='#5a4a36', trim='#c8a86a', leather='#5a3a22', ink='#1e1612', mouth='#5a3a2a'),
                 palette(skin='#8a8a8a', fur='#7a7a80', fur_light='#dcdcd4', hair='#4a4a4e', eye='#7ac8e8', cloth='#7a3a2a', cloth2='#4a4038', trim='#c8b890', leather='#3e3e42', ink='#161618', mouth='#4a3a3a')],
        'female': [palette(skin='#c08a58', fur='#c27e44', fur_light='#f2e2c4', hair='#8a5228', eye='#e0a020', cloth='#3a6a6a', cloth2='#5a4a36', trim='#e0c88a', leather='#5a3a22', gem='#e05a5a', ink='#1e1612', blush='#e0a0a0', mouth='#5a3a2a'),
                   palette(skin='#9a9a9a', fur='#8e8e94', fur_light='#e8e8e0', hair='#5a5a60', eye='#9ad86a', cloth='#6a3a5a', cloth2='#4a4038', trim='#d8c8a0', leather='#3e3e42', gem='#6ab4f0', ink='#161618', blush='#d8a8b0', mouth='#4a3a3a')],
    },
    'giant': {
        'male': [palette(skin='#cfae8e', hair='#d4cfc4', eye='#3a6a9a', cloth='#5a6a7a', cloth2='#5a4e40', trim='#c8b07a', leather='#5a4030', fur='#ece6da', fur_light='#fbf8f0', metal='#a8aeb6'),
                 palette(skin='#ad9076', hair='#8a5a32', eye='#4a6a4a', cloth='#6a4a3a', cloth2='#4a4a3e', trim='#a8b4b8', leather='#4a3528', fur='#8a6a4a', fur_light='#c0a07a', metal='#b8a070')],
        'female': [palette(skin='#d8b898', hair='#e8e2d4', eye='#3a6a9a', cloth='#4a5a7a', cloth2='#4a4438', trim='#d8c08a', leather='#5a4030', fur='#ece6da', fur_light='#fbf8f0', gold='#d8c08a', gem='#5ab0e0'),
                   palette(skin='#b49880', hair='#9a6a3a', eye='#4a6a4a', cloth='#6a3a3a', cloth2='#4a4038', trim='#c8a85a', leather='#4a3528', fur='#8a6a4a', fur_light='#c0a07a', gold='#c8a85a', gem='#e06a4a')],
    },
}

# =====================================================================================================================
# Appearance. The player (and each villager, at random) chooses skin, hair and eye colours, two cloth colours, a hair
# style and a beard; the colours are in race_appearance.json, shared with the game. The game paints the chosen colours
# over the mask; PALETTES above give the colours nobody chooses (leather, metal, trim...).


# =====================================================================================================================
# Appearance. The player (and each villager, at random) chooses the skin, hair, eye, cloth and mark colours and one of
# every group and face stamp. The swatches offered are in race_appearance.json, shared with the game; PALETTES above
# give the colours nobody chooses (leather, metal, trim...).

with open(os.path.join(ROOT, 'src/main/resources/assets/medievalrpg/race_appearance.json')) as _f:
    APPEARANCE = json.load(_f)

# Mask channels, the same numbers as RaceTextures in the game.
CHANNELS = {'skin': 1, 'blush': 2, 'lip': 3, 'hair': 4, 'eye': 5, 'cloth': 6, 'cloth2': 7, 'fur_light': 8, 'paint': 9}
CREAM = (242, 230, 204)
COLOURS = ('skin', 'hair', 'eyes', 'cloth', 'cloth2', 'paint')
CHOICES = CATEGORIES + FACE_KINDS  # every numbered choice of a look

# Each race's first look: colour swatch indices (skin, hair, eyes, cloth, cloth2, paint) and choices by name.
DEFAULT_LOOKS = {
    'human': {'male': dict(colours=(1, 0, 0, 0, 0, 0), style='short', beard='none', eyes='normal', brows='normal', mouth='normal'),
              'female': dict(colours=(0, 4, 1, 2, 2, 0), style='long', eyes='normal', brows='short', mouth='lips', marks='blush')},
    'elf': {'male': dict(colours=(0, 0, 0, 4, 3, 4), style='shoulder', brows='normal'),
            'female': dict(colours=(1, 1, 0, 7, 3, 4), style='long', brows='short', mouth='lips', marks='blush', accessory='circlet')},
    'dark_elf': {'male': dict(colours=(0, 0, 0, 8, 5, 3), style='ponytail', eyes='glow', marks='war_paint'),
                 'female': dict(colours=(1, 0, 0, 8, 5, 3), style='back_braid', eyes='glow', brows='short', mouth='lips')},
    'dwarf': {'male': dict(colours=(0, 0, 0, 9, 3, 0), style='short', beard='long', brows='thick'),
              'female': dict(colours=(1, 1, 1, 2, 4, 0), style='braids', beard='none', brows='thick', mouth='lips', marks='blush')},
    'goblin': {'male': dict(colours=(0, 0, 0, 11, 3, 0), style='mohawk', mouth='grin'),
               'female': dict(colours=(1, 1, 0, 6, 3, 0), style='warrior_knot', mouth='grin', accessory='earrings')},
    'orc': {'male': dict(colours=(0, 0, 0, 6, 4, 0), style='mohawk', marks='war_paint'),
            'female': dict(colours=(1, 0, 0, 6, 4, 0), style='warrior_knot')},
    'beastfolk': {'male': dict(colours=(0, 0, 0, 4, 0, 0), style='bald'),
                  'female': dict(colours=(1, 1, 0, 3, 0, 0), style='short', accessory='earrings')},
    'giant': {'male': dict(colours=(0, 0, 0, 5, 6, 0), style='short', beard='long', brows='thick'),
              'female': dict(colours=(1, 1, 0, 0, 6, 0), style='braids', mouth='lips', marks='blush')},
}


def swatches(race, name):
    if name in ('skin', 'hair', 'eyes'):
        return APPEARANCE['races'][race][name]
    return APPEARANCE[name]


def default_look(model, race, sex):
    """The race's first look: {'colours': {name: rgb}, category or face kind: index}."""
    d = DEFAULT_LOOKS[race][sex]
    look = {'colours': {name: hexc(swatches(race, name)[i % len(swatches(race, name))]) for name, i in zip(COLOURS, d['colours'])}}
    for category in CATEGORIES:
        names = model.names.get(category)
        look[category] = names.index(d[category]) if category in d and names and d[category] in names else 0
    for kind in FACE_KINDS:
        names = model.face.names(kind)
        look[kind] = names.index(d[kind]) if kind in d and d[kind] in names else 0
    return look


def varied_look(model, race, sex, n):
    """Look number {n} of the preview: the default with other colours and choices."""
    look = default_look(model, race, sex)
    rng = random.Random(n * 7919 + zlib.crc32(model.key.encode()))
    if n:
        for name in COLOURS:
            values = swatches(race, name)
            look['colours'][name] = hexc(values[rng.randrange(len(values))])
        for category in CATEGORIES:
            look[category] = rng.randrange(model.count(category))
        for kind in FACE_KINDS:
            look[kind] = rng.randrange(model.face.count(kind))
    return look


def custom_keys(race):
    keys = {k: v for k, v in CHANNELS.items() if k != 'fur_light'}
    if race == 'beastfolk':  # Their fur is their skin.
        keys.update(fur=CHANNELS['skin'], fur_light=CHANNELS['fur_light'])
    return keys


def mix(a, b, t):
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))


def channel_colours(look):
    """The colour of each mask channel; RaceTextures does the same in the game."""
    c = look['colours']
    skin = c['skin']
    r, g, b = skin
    return {1: skin, 2: (min(255, r + 6), int(g * 0.86), int(b * 0.86)), 3: shade((r, int(g * 0.72), int(b * 0.72)), 0.88),
            4: c['hair'], 5: c['eyes'], 6: c['cloth'], 7: c['cloth2'], 8: mix(skin, CREAM, 0.62), 9: c['paint']}


def look_palette(race, sex, look):
    p = dict(PALETTES[race][sex][0])
    colours = channel_colours(look)
    for key, channel in custom_keys(race).items():
        p[key] = colours[channel]
    return p


def face_rect(model):
    """Where the head's front is in the texture: u, v, width, height."""
    box = next(b for b in model.bones if b.name == 'head').boxes[0]
    return box.u + box.d, box.v + box.d, box.w, box.h


def compose(model, base, mask, atlas, atlas_mask, look):
    """What the game draws: the base with the chosen stamps on the face, then the chosen colours over the mask."""
    out, m = base.copy(), mask.copy()
    o, mm = out.load(), m.load()
    a, am = atlas.load(), atlas_mask.load()
    fu, fv, fw, fh = face_rect(model)
    for k, kind in enumerate(FACE_KINDS):
        n = look[kind] % model.face.count(kind)
        for j in range(fh):
            for i in range(fw):
                texel = a[n * fw + i, k * fh + j]
                if texel[3]:
                    o[fu + i, fv + j] = texel
                    mm[fu + i, fv + j] = am[n * fw + i, k * fh + j]
    colours = channel_colours(look)
    for y in range(model.th):
        for x in range(TW):
            channel, factor, _, alpha = mm[x, y]
            if alpha and channel in colours:
                o[x, y] = shade(colours[channel], factor / 128) + (255,)
    return out


# =====================================================================================================================
# UV packing: a skyline, tallest boxes first.


def uv_size(box):
    w, h, d = box_size(box)
    return 2 * d + 2 * w, d + h


def pack(model):
    boxes = sorted((b for bone in model.bones for b in bone.boxes), key=lambda b: (-uv_size(b)[1], -uv_size(b)[0]))
    for th in (256, 512):
        sky = [0] * TW
        ok = True
        for box in boxes:
            rw, rh = uv_size(box)
            best = None
            for x in range(0, TW - rw + 1):
                y = max(sky[x:x + rw])
                if best is None or y < best[1]:
                    best = (x, y)
            if best is None or best[1] + rh > th:
                ok = False
                break
            box.u, box.v = best
            for xx in range(best[0], best[0] + rw):
                sky[xx] = best[1] + rh
        if ok:
            model.th = th
            return
    raise SystemExit('texture full while packing ' + model.key)


# =====================================================================================================================
# Blockbench project. Blockbench's Modded Entity space is Minecraft's turned half a turn about z: x and y flip.


def world_pivots(bones):
    by = {b.name: b for b in bones}
    out = {}

    def pivot(b):
        if b.name not in out:
            if b.parent:
                parent = pivot(by[b.parent])
                out[b.name] = (parent[0] + b.pivot[0], parent[1] + b.pivot[1], parent[2] + b.pivot[2])
            else:
                out[b.name] = b.pivot
        return out[b.name]

    for b in bones:
        pivot(b)
    return out


def bbmodel(model, skins):
    bones = model.bones
    pivots = world_pivots(bones)
    elements, groups = [], {}
    hidden = model.hidden({})  # Other choices start hidden; show them in the outliner.
    for bone in bones:
        p = pivots[bone.name]
        origin = [-p[0], 24 - p[1], p[2]]
        rx, ry, rz = (math.degrees(a) for a in bone.rotation)
        groups[bone.name] = {'name': bone.name, 'origin': origin, 'rotation': [-rx, -ry, rz], 'color': 0,
                             'uuid': str(uuid.uuid5(uuid.NAMESPACE_URL, model.key + bone.name)), 'export': True,
                             'mirror_uv': False, 'isOpen': False, 'locked': False, 'visibility': bone.name not in hidden,
                             'autouv': 0, 'children': []}
        for i, box in enumerate(bone.boxes):
            jx0, jy0, jz0 = p[0] + box.x, p[1] + box.y, p[2] + box.z
            jx1, jy1, jz1 = jx0 + box.w, jy0 + box.h, jz0 + box.d
            element_uuid = str(uuid.uuid5(uuid.NAMESPACE_URL, model.key + bone.name + str(i)))
            elements.append({'name': box.part, 'box_uv': True, 'rescale': False, 'locked': False, 'render_order': 'default',
                             'allow_mirror_modeling': True, 'from': [-jx1, 24 - jy1, jz0], 'to': [-jx0, 24 - jy0, jz1],
                             'autouv': 0, 'color': 0, 'inflate': box.inflate, 'visibility': bone.name not in hidden,
                             'origin': origin, 'uv_offset': [box.u, box.v], 'faces': {}, 'type': 'cube', 'uuid': element_uuid})
            groups[bone.name]['children'].append(element_uuid)
    outliner = []
    for bone in bones:
        (groups[bone.parent]['children'] if bone.parent else outliner).append(groups[bone.name])
    textures = []
    for n, skin in enumerate(skins):
        buf = io.BytesIO()
        skin.save(buf, 'PNG')
        textures.append({'path': '', 'name': '%s_%d.png' % (model.key, n), 'folder': 'entity/race', 'namespace': 'medievalrpg',
                         'id': str(n), 'width': TW, 'height': model.th, 'uv_width': TW, 'uv_height': model.th,
                         'particle': False, 'render_mode': 'default', 'render_sides': 'auto', 'visible': True,
                         'internal': True, 'saved': True, 'uuid': str(uuid.uuid5(uuid.NAMESPACE_URL, model.key + 'tex' + str(n))),
                         'source': 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()})
    return {'meta': {'format_version': '5.0', 'model_format': 'modded_entity', 'box_uv': True}, 'name': model.key,
            'model_identifier': model.key, 'modded_entity_entity_class': 'Villager', 'modded_entity_version': '1.17',
            'visible_box': [1, 2, 0], 'variable_placeholders': '', 'variable_placeholder_buttons': [], 'timeline_setups': [],
            'unhandled_root_fields': {}, 'resolution': {'width': TW, 'height': model.th}, 'elements': elements,
            'outliner': outliner, 'textures': textures}


# =====================================================================================================================
# Java layer definitions.


def jnum(value):
    text = ('%.4f' % value).rstrip('0').rstrip('.')
    return ('0' if text in ('-0', '') else text) + 'F'


def jstrings(values):
    return '{' + ', '.join('"%s"' % v for v in values) + '}'


def bone_path(model, name):
    by = {b.name: b for b in model.bones}
    path = [name]
    while by[path[0]].parent:
        path.insert(0, by[path[0]].parent)
    return '/'.join(path)


def java(models, looks):
    out = []
    w = out.append
    w('package rpg.medievalrpg.client.model;')
    w('')
    w('import net.minecraft.client.model.geom.PartPose;')
    w('import net.minecraft.client.model.geom.builders.CubeDeformation;')
    w('import net.minecraft.client.model.geom.builders.CubeListBuilder;')
    w('import net.minecraft.client.model.geom.builders.LayerDefinition;')
    w('import net.minecraft.client.model.geom.builders.MeshDefinition;')
    w('import net.minecraft.client.model.geom.builders.PartDefinition;')
    w('')
    w('import java.util.Map;')
    w('')
    w('/**')
    w(' * Generated by tools/race_models.py from the same boxes as art/blockbench/*.bbmodel: do not edit by hand. The')
    w(' * pivots of the humanoid bones are kept in {@link #PIVOTS}, so the model can put them back after the vanilla')
    w(' * humanoid animation, which assumes human proportions, and the arm lengths in {@link #ARM_LENGTHS}, so held items')
    w(' * sit in the hand. Every choice of the look is a group of bones ({@link #OPTIONAL_PARTS}) or a face stamp.')
    w(' */')
    w('public final class RaceModelLayers {')
    w('    private RaceModelLayers() {}')
    w('')
    w('    /** The groups of bones, in the order of {@link #GROUPS}: hair style, beard, nose, ears, accessory, outfit. */')
    w('    public static final String[] CATEGORIES = %s;' % jstrings(CATEGORIES))
    w('')
    w('    /** The face stamps, drawn in this order: marks, brows, eyes, mouth. */')
    w('    public static final String[] FACE_KINDS = %s;' % jstrings(FACE_KINDS))
    w('')
    w('    /** Outfit n of every model: the everyday clothes first, then one per class. */')
    w('    public static final String[] OUTFITS = %s;' % jstrings(('commoner',) + CLASSES))
    w('')
    w('    /** Head, body, right arm, left arm, right leg and left leg pivots (x, y, z) of each model. */')
    w('    public static final Map<String, float[][]> PIVOTS = Map.ofEntries(')
    entries = []
    for model in models:
        by = {b.name: b for b in model.bones}
        parts = ', '.join('{%s, %s, %s}' % tuple(jnum(c) for c in by[n].pivot)
                          for n in ('head', 'body', 'right_arm', 'left_arm', 'right_leg', 'left_leg'))
        entries.append('            Map.entry("%s", new float[][]{%s})' % (model.key, parts))
    w(',\n'.join(entries) + ');')
    w('')
    w('    /** Length of the arms, in pixels: the hand is at its end. */')
    w('    public static final Map<String, Integer> ARM_LENGTHS = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", %d)' % (m.key, m.arm_length) for m in models) + ');')
    w('')
    w('    /** Size of the head, body, arm and leg boxes (width, height, depth each), in pixels: armour is fitted to them. */')
    w('    public static final Map<String, float[]> BONE_SIZES = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", new float[]{%s})' % (m.key, ', '.join('%gF' % v for v in m.boxes)) for m in models) + ');')
    w('')
    w('    /** Texture width and height of each model. */')
    w('    public static final Map<String, int[]> SIZES = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", new int[]{%d, %d})' % (m.key, TW, m.th) for m in models) + ');')
    w('')
    w('    /** Number of choices of each group ({@link #CATEGORIES}) of each model. */')
    w('    public static final Map<String, int[]> GROUPS = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", new int[]{%s})' % (m.key, ', '.join(str(m.count(c)) for c in CATEGORIES))
                 for m in models) + ');')
    w('')
    w('    /** The head\'s front in the texture (u, v, width, height), then the number of stamps of each face kind. */')
    w('    public static final Map<String, int[]> FACES = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", new int[]{%s})' % (
        m.key, ', '.join(str(v) for v in face_rect(m) + tuple(m.face.count(k) for k in FACE_KINDS))) for m in models) + ');')
    w('')
    w('    /** The names of every choice, groups then face kinds, for their labels. */')
    w('    public static final Map<String, String[][]> NAMES = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", new String[][]{%s})' % (
        m.key, ', '.join(jstrings(m.names[c]) for c in CATEGORIES) + ', ' + ', '.join(jstrings(m.face.names(k)) for k in FACE_KINDS))
        for m in models) + ');')
    w('')
    w('    /** Each model\'s first look: colours (skin, hair, eyes, cloth, cloth2, marks; 0xRRGGBB), then the choices of')
    w('     * every group and face kind. */')
    w('    public static final Map<String, int[]> DEFAULTS = Map.ofEntries(')
    rows = []
    for m in models:
        look = looks[m.key]
        values = ['0x%02X%02X%02X' % look['colours'][c] for c in COLOURS] + [str(look[c]) for c in CHOICES]
        rows.append('            Map.entry("%s", new int[]{%s})' % (m.key, ', '.join(values)))
    w(',\n'.join(rows) + ');')
    w('')
    w('    /** The bones of every choice, as their path from the root; the name starts with the group\'s letter and the')
    w('     * choice number (s3_..., o5_...). */')
    w('    public static final Map<String, String[]> OPTIONAL_PARTS = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", new String[]{%s})' % (
        m.key, ', '.join('"%s"' % bone_path(m, n) for c in CATEGORIES for names in m.groups[c] for n in names)) for m in models) + ');')
    w('')
    w('    public static LayerDefinition create(String key) {')
    w('        return switch (key) {')
    for model in models:
        w('            case "%s" -> %s();' % (model.key, model.key))
    w('            default -> throw new IllegalArgumentException("No race model " + key);')
    w('        };')
    w('    }')
    for model in models:
        w('')
        w('    private static LayerDefinition %s() {' % model.key)
        w('        MeshDefinition mesh = new MeshDefinition();')
        w('        PartDefinition root = mesh.getRoot();')
        for bone in model.bones:
            cubes = 'CubeListBuilder.create()'
            for box in bone.boxes:
                deformation = 'CubeDeformation.NONE' if not box.inflate else 'new CubeDeformation(%s)' % jnum(box.inflate)
                cubes += '\n                .texOffs(%d, %d).addBox(%s, %s, %s, %s, %s, %s, %s)' % (
                    box.u, box.v, jnum(box.x), jnum(box.y), jnum(box.z), jnum(box.w), jnum(box.h), jnum(box.d), deformation)
            pose = 'PartPose.offsetAndRotation(%s, %s, %s, %s, %s, %s)' % (
                tuple(jnum(c) for c in bone.pivot) + tuple(jnum(r) for r in bone.rotation))
            declare = 'PartDefinition %s = ' % bone.name if any(b.parent == bone.name for b in model.bones) else ''
            w('        %s%s.addOrReplaceChild("%s", %s,\n                %s);' % (
                declare, bone.parent or 'root', bone.name, cubes, pose))
        w('        return LayerDefinition.create(mesh, %d, %d);' % (TW, model.th))
        w('    }')
    w('}')
    return '\n'.join(out) + '\n'


# =====================================================================================================================
# Preview: a software renderer with a depth buffer, faces textured exactly as Minecraft maps box UV.


def rot(v, rx, ry, rz):
    x, y, z = v
    if rx:
        c, s = math.cos(rx), math.sin(rx)
        y, z = y * c - z * s, y * s + z * c
    if ry:
        c, s = math.cos(ry), math.sin(ry)
        x, z = x * c + z * s, -x * s + z * c
    if rz:
        c, s = math.cos(rz), math.sin(rz)
        x, y = x * c - y * s, x * s + y * c
    return (x, y, z)


def chains(bones):
    by = {b.name: b for b in bones}

    def chain(b):
        return (chain(by[b.parent]) if b.parent else []) + [(b.pivot, b.rotation)]

    return {b.name: chain(b) for b in bones}


def roots(bones):
    by = {b.name: b for b in bones}

    def root(b):
        return root(by[b.parent]) if b.parent else b.name

    return {b.name: root(b) for b in bones}


def to_model(point, chain):
    """A point in a bone's space to model space: each bone rotates (z, then y, then x) then moves to its pivot."""
    x, y, z = point
    for pivot, (rx, ry, rz) in reversed(chain):
        x, y, z = rot((x, y, z), 0, 0, rz)
        x, y, z = rot((x, y, z), 0, ry, 0)
        x, y, z = rot((x, y, z), rx, 0, 0)
        x, y, z = x + pivot[0], y + pivot[1], z + pivot[2]
    return (x, y, z)


def face_corners(box):
    """Each face: (name, origin corner, corner at u = 1, corner at v = 1), matching Minecraft's UV orientation."""
    g = box.inflate
    x0, y0, z0 = box.x - g, box.y - g, box.z - g
    x1, y1, z1 = box.x + box.w + g, box.y + box.h + g, box.z + box.d + g
    return [
        ('front', (x0, y0, z0), (x1, y0, z0), (x0, y1, z0)),
        ('back', (x1, y0, z1), (x0, y0, z1), (x1, y1, z1)),
        ('right', (x0, y0, z1), (x0, y0, z0), (x0, y1, z1)),
        ('left', (x1, y0, z0), (x1, y0, z1), (x1, y1, z0)),
        ('top', (x0, y0, z1), (x1, y0, z1), (x0, y0, z0)),
        ('bottom', (x0, y1, z1), (x1, y1, z1), (x0, y1, z0)),
    ]


BACKGROUND = (232, 224, 206, 255)


def render(model, skin, yaw, scale=9, pitch=-10, hidden=(), head_only=False):
    """The model seen from the front turned {yaw} degrees; screen x is model +x, screen y is model +y. {head_only}
    draws the head and what hangs from it, framed on the head."""
    links = chains(model.bones)
    root_of = roots(model.bones)
    tex = skin.load()
    if head_only:
        size_w = size_h = 24 * scale
    else:
        size_w, size_h = 34 * scale, 40 * scale
    img = Image.new('RGBA', (size_w, size_h), BACKGROUND)
    out = img.load()
    depth = [[1e9] * size_w for _ in range(size_h)]
    light = (-0.35, -0.75, -0.55)
    norm = math.sqrt(sum(c * c for c in light))
    light = tuple(c / norm for c in light)
    head_pivot = next(b for b in model.bones if b.name == 'head').pivot

    def view(p):
        x, y, z = rot(p, 0, math.radians(yaw), 0)
        x, y, z = rot((x, y, z), math.radians(pitch), 0, 0)
        return x, y, z

    if head_only:
        centre_y = view((0, head_pivot[1] - model.face.h / 2 - 1, 0))[1]
        sx = lambda p: size_w / 2 + p[0] * scale
        sy = lambda p: size_h / 2 + (p[1] - centre_y) * scale
    else:
        sx = lambda p: size_w / 2 + p[0] * scale
        sy = lambda p: size_h - 4 * scale - (24 - p[1]) * scale

    for bone in model.bones:
        if bone.name in hidden or (head_only and root_of[bone.name] != 'head'):
            continue
        for box in bone.boxes:
            uvs = {name: (u, v, fw, fh) for name, u, v, fw, fh in faces_of(box)}
            for name, o, a, b in face_corners(box):
                O, A, B = (view(to_model(p, links[bone.name])) for p in (o, a, b))
                ex = [A[i] - O[i] for i in range(3)]
                ey = [B[i] - O[i] for i in range(3)]
                nx = ex[1] * ey[2] - ex[2] * ey[1]
                ny = ex[2] * ey[0] - ex[0] * ey[2]
                nz = ex[0] * ey[1] - ex[1] * ey[0]
                nlen = math.sqrt(nx * nx + ny * ny + nz * nz) or 1
                n = (-nx / nlen, -ny / nlen, -nz / nlen)  # y points down, so the cross product points inwards
                facing = -n[2]
                bright = 0.78 + 0.3 * max(0.0, n[0] * light[0] + n[1] * light[1] + n[2] * light[2])
                if facing < 0:
                    bright *= 0.55  # the inside of a layer, seen through its holes
                u0, v0, fw, fh = uvs[name]
                ox, oy = sx(O), sy(O)
                ax, ay = sx(A) - ox, sy(A) - oy
                bx, by = sx(B) - ox, sy(B) - oy
                det = ax * by - ay * bx
                if abs(det) < 1e-6:
                    continue
                xs = [ox, ox + ax, ox + bx, ox + ax + bx]
                ys = [oy, oy + ay, oy + by, oy + ay + by]
                for py in range(max(0, int(min(ys))), min(size_h, int(max(ys)) + 1)):
                    for px in range(max(0, int(min(xs))), min(size_w, int(max(xs)) + 1)):
                        qx, qy = px + 0.5 - ox, py + 0.5 - oy
                        s = (qx * by - qy * bx) / det
                        t = (ax * qy - ay * qx) / det
                        if not (0 <= s < 1 and 0 <= t < 1):
                            continue
                        z = O[2] + s * ex[2] + t * ey[2]
                        if z >= depth[py][px]:
                            continue
                        c = tex[u0 + min(fw - 1, int(s * fw)), v0 + min(fh - 1, int(t * fh))]
                        if c[3] < 128:
                            continue
                        depth[py][px] = z
                        out[px, py] = (int(c[0] * bright), int(c[1] * bright), int(c[2] * bright), 255)
    return img


def sheet(rows, background=BACKGROUND):
    tile_w = max(t.size[0] for row in rows for t in row)
    tile_h = max(t.size[1] for row in rows for t in row)
    columns = max(len(row) for row in rows)
    out = Image.new('RGBA', (tile_w * columns, tile_h * len(rows)), background)
    for r, row in enumerate(rows):
        for c, tile in enumerate(row):
            out.paste(tile, (c * tile_w, r * tile_h))
    return out


# =====================================================================================================================


def build(race, sex):
    s, paint, face = BUILDERS[race](sex)
    s['face_eye'] = face.eye
    tag_existing(s, 'outfit', EVERYDAY)
    outfit_library(s, paint, race)
    accessory_library(s, paint, face)
    model = Model('%s_%s' % (race, sex), s, paint, face)
    model.names = {
        'style': list(HAIR_STYLES),
        'beard': s.get('beard_names', ['none']),
        'nose': [str(n) for n in range(model.count('nose'))],
        'ears': [str(n) for n in range(model.count('ears'))],
        'accessory': list(ACCESSORIES),
        'outfit': ['commoner'] + list(CLASSES),
    }
    names = [b.name for b in model.bones]
    assert len(names) == len(set(names)), (model.key, sorted(n for n in names if names.count(n) > 1))
    for category in CATEGORIES:
        assert len(model.names[category]) == model.count(category), (model.key, category)
    missing = {box.part for bone in model.bones for box in bone.boxes} - set(paint)
    assert not missing, (model.key, missing)
    pack(model)
    return model


def textures(race, sex):
    """Builds the model, writes its textures and Blockbench project, and returns it with its default look."""
    model = build(race, sex)
    look = default_look(model, race, sex)
    custom = custom_keys(race)
    base, mask = paint(model, look_palette(race, sex, look), zlib.crc32(model.key.encode()) & 0xffff, custom)
    atlas, atlas_mask = face_atlas(model, look_palette(race, sex, look), custom)
    base.save(os.path.join(TEXTURES, model.key + '_base.png'))
    mask.save(os.path.join(TEXTURES, model.key + '_mask.png'))
    atlas.save(os.path.join(TEXTURES, model.key + '_face.png'))
    atlas_mask.save(os.path.join(TEXTURES, model.key + '_face_mask.png'))
    skin = compose(model, base, mask, atlas, atlas_mask, look)
    with open(os.path.join(ART, model.key + '.bbmodel'), 'w') as f:
        json.dump(bbmodel(model, [skin]), f, indent=1)
    return model, look, (base, mask, atlas, atlas_mask)


def previews(race):
    """Every outfit (front and back, both sexes) and a sheet of heads with every choice of the head."""
    rows, heads = [], []
    for sex in ('male', 'female'):
        model, look, images = textures(race, sex)
        front, back = [], []
        for n in range(model.count('outfit')):
            v = varied_look(model, race, sex, n)
            v['outfit'] = n
            skin = compose(model, *images, v)
            hidden = model.hidden(v)
            front.append(render(model, skin, 30, scale=5, hidden=hidden))
            back.append(render(model, skin, 200, scale=5, hidden=hidden))
        rows += [front, back]
        for category in ('style', 'beard', 'nose', 'ears', 'accessory'):
            if sex == 'female' and category != 'style' and race != 'dwarf':
                continue
            row = []
            for n in range(model.count(category)):
                v = dict(look, colours=dict(look['colours']))
                v[category] = n
                if category != 'style':
                    v['style'] = model.names['style'].index('short')
                skin = compose(model, *images, v)
                row.append(render(model, skin, 35 if category != 'ears' else 60, scale=6, head_only=True,
                                  hidden=model.hidden(v)))
            heads.append(row)
        if sex == 'male':
            for kind in FACE_KINDS:
                row = []
                for n in range(model.face.count(kind)):
                    v = dict(look, colours=dict(look['colours']))
                    v[kind] = n
                    v['style'] = model.names['style'].index('bald')
                    v['beard'] = 0
                    skin = compose(model, *images, v)
                    row.append(render(model, skin, 0, scale=6, pitch=0, head_only=True, hidden=model.hidden(v)))
                heads.append(row)
    sheet(rows).save(os.path.join(ART, 'previews', race + '.png'))
    sheet(heads).save(os.path.join(ART, 'previews', race + '_heads.png'))
    return race


def main(only=None):
    os.makedirs(os.path.join(ART, 'previews'), exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    races = [r for r in BUILDERS if not only or r in only]
    if races:
        with Pool(min(len(races), os.cpu_count() or 1)) as pool:
            for race in pool.imap_unordered(previews, races):
                print('previews', race)
    models, looks = [], {}
    for race in BUILDERS:
        for sex in ('male', 'female'):
            model = build(race, sex)
            models.append(model)
            looks[model.key] = default_look(model, race, sex)
    os.makedirs(os.path.dirname(JAVA), exist_ok=True)
    with open(JAVA, 'w') as f:
        f.write(java(models, looks))
    print('wrote', len(models), 'models')


if __name__ == '__main__':
    import sys
    main(set(sys.argv[1:]) or None)

