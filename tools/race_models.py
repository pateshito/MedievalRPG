"""Low-poly models of the eight races, for villagers and players, man and woman.

Each model is boxes on the bones of a humanoid (head, hat, body, arms, legs) plus pieces hung on them: ears, beards,
braids, muzzles, tusks, tails, skirts, belts, cloaks. The hat bone carries the hair as an outer layer, half a pixel
larger than the head, like the hat layer of a player skin. Every box is painted from pixel templates: a face drawn
pixel by pixel for each race, and bands and grids for clothes, so that a belt, a cuff or a boot top lines up across
the body, the arms and the legs.

From this one description the script writes:

  art/blockbench/<race>_<sex>.bbmodel        Blockbench project (Modded Entity, box UV) with both skins
  art/blockbench/previews/<race>.png         front, three-quarter, side and back views of both sexes and skins
  textures/entity/race/<race>_<sex>_<n>.png  two painted skins per model (128x128)
  client/model/RaceModelLayers.java          the boxes as Minecraft layer definitions, pivots and arm lengths

Run from the project root: python3 tools/race_models.py
"""
import base64, io, json, math, os, random, uuid, zlib
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ART = os.path.join(ROOT, 'art', 'blockbench')
TEXTURES = os.path.join(ROOT, 'src/main/resources/assets/medievalrpg/textures/entity/race')
JAVA = os.path.join(ROOT, 'src/main/java/rpg/medievalrpg/client/model/RaceModelLayers.java')
TW, TH = 128, 128  # texture width and height
HAIR_INFLATE = 0.5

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
    def __init__(self, key, bones, paint, arm_length, styles, beards):
        self.key, self.bones, self.paint, self.arm_length = key, bones, paint, arm_length
        self.styles = styles  # bone names of each hair style
        self.beards = beards or [[]]  # bone names of each beard; one empty choice when the model has none

    def hidden(self, style, beard):
        """Bones not drawn with hair style {style} and beard {beard}."""
        shown = set(self.styles[style % len(self.styles)]) | set(self.beards[beard % len(self.beards)])
        return {n for group in self.styles + self.beards for n in group} - shown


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
    hat = []  # The hair is on the head, one layer per style.
    return dict(neck=neck, head=head, body=body, arm=arm, leg=leg, styles=[], beards=[], bones=[
        Bone('head', (0, neck, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, 'head')]),
        Bone('hat', (0, neck, 0), hat),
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


# Pieces ---------------------------------------------------------------------------------------------------------------

def belt(s, row, part='belt'):
    """A belt bulging half a pixel around the body, its top {row} pixels below the neck."""
    bw, bh, bd = s['body']
    add(s, Bone('belt', (0, row, 0), [Box(-bw / 2, 0, -bd / 2, bw, 2, bd, part, 0.5)], parent='body'))


def skirt(s, top, length, part='skirt', flare=1):
    """A skirt or the tail of a tunic hung from the body at {top}, wider than the body by {flare} on each side."""
    bw, bh, bd = s['body']
    add(s, Bone('skirt', (0, top, 0), [Box(-bw / 2 - flare, 0, -bd / 2 - flare, bw + 2 * flare, length, bd + 2 * flare, part)],
                parent='body'))


def cloak(s, length, part='cloak'):
    bw, bh, bd = s['body']
    add(s, Bone('cloak', (0, 0, bd / 2), [Box(-bw / 2 - 1, 0, 0, bw + 2, length, 1, part)], deg(3, 0, 0), 'body'))


def hood(s, part='hood'):
    """A hood lying on the shoulders, behind the neck."""
    bw, bh, bd = s['body']
    add(s, Bone('hood', (0, 0, bd / 2), [Box(-3, -1, -1, 6, 3, 3, part)], deg(-10, 0, 0), 'body'))


def mantle(s, part='mantle'):
    """A fur mantle round the shoulders, over the top of the body and arms."""
    bw, bh, bd = s['body']
    add(s, Bone('mantle', (0, 0, 0), [Box(-bw / 2 - 1, -1, -bd / 2 - 1, bw + 2, 3, bd + 2, part)], parent='body'))


def pauldrons(s, part='pauldron', sides=('right', 'left')):
    aw, ah, ad = s['arm']
    for side in sides:
        cx = arm_centre(s, side)
        add(s, Bone('pauldron_' + side, (cx, -2, 0), [Box(-aw / 2 - 0.5, -1.5, -ad / 2 - 0.5, aw + 1, 3, ad + 1, part)],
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


def pointed_ears(s, length, height, lift, sweep=32):
    """Elf ears: thin, long, swept back and up from eye level."""
    hw, hh, hd = s['head']
    for side, sign in (('right', -1), ('left', 1)):
        x0 = 0 if sign > 0 else -1
        add(s, Bone('ear_' + side, (sign * hw / 2, -hh * 0.5, 0.5),
                    [Box(x0, -height + 1, -1, 1, height, length, 'ear')], deg(lift, sign * sweep, 0), 'head'))


def goblin_ears(s, length, height):
    """Big goblin ears, standing out sideways and a little up."""
    hw, hh, hd = s['head']
    for side, sign in (('right', -1), ('left', 1)):
        x0 = 0 if sign > 0 else -length
        add(s, Bone('ear_' + side, (sign * hw / 2, -hh * 0.55, 0.5),
                    [Box(x0, -height / 2, -1, length, height, 1, 'ear')], deg(0, sign * -20, sign * -14), 'head'))


def animal_ears(s):
    """Pointed animal ears on top of the head: a base and a tip."""
    hw, hh, hd = s['head']
    for side, sign in (('right', -1), ('left', 1)):
        add(s, Bone('ear_' + side, (sign * (hw / 2 - 1.5), -hh, 0.5),
                    [Box(-1.5, -2, -0.5, 3, 2, 1, 'animal_ear'), Box(-1, -3, -0.5, 2, 1, 1, 'animal_ear_mid'),
                     Box(-0.5, -4, -0.5, 1, 1, 1, 'animal_ear_tip')],
                    deg(-6, 0, sign * 10), 'head'))


def nose(s, w, h, d, row, part='nose', pitch=0):
    """A nose whose top is at face row {row}."""
    hw, hh, hd = s['head']
    add(s, Bone('nose', (0, -hh + row, -hd / 2), [Box(-w / 2, 0, -d, w, h, d, part)], deg(pitch, 0, 0), 'head'))


def muzzle(s, w, h, d, row):
    hw, hh, hd = s['head']
    add(s, Bone('muzzle', (0, -hh + row, -hd / 2), [Box(-w / 2, 0, -d, w, h, d, 'muzzle')], parent='head'))


def beard(s, w, h, d, row, part='beard'):
    """A beard starting at face row {row}, in front of the chin and over the chest."""
    hw, hh, hd = s['head']
    add(s, Bone('beard', (0, -hh + row, -hd / 2), [Box(-w / 2, 0, -d + 0.5, w, h, d, part)], deg(-6, 0, 0), 'head'))


def brow_ridge(s, row):
    hw, hh, hd = s['head']
    add(s, Bone('brow', (0, -hh + row, -hd / 2), [Box(-hw / 2, 0, -1, hw, 2, 1, 'brow')], parent='head'))


def jaw(s, w, h, d, row):
    hw, hh, hd = s['head']
    add(s, Bone('jaw', (0, -hh + row, -hd / 2), [Box(-w / 2, 0, -d, w, h, d, 'jaw')], parent='head'))


def tusks(s, x, length, row, depth):
    """Tusks rising from the jaw in front of the face."""
    hw, hh, hd = s['head']
    for side, sign in (('right', -1), ('left', 1)):
        add(s, Bone('tusk_' + side, (sign * x, -hh + row, -hd / 2 - depth), [Box(-0.5, -length, 0, 1, length, 1, 'tusk')],
                    deg(-10, 0, sign * 8), 'head'))


def hair_back(s, length, row=3, part='hair_back'):
    """Long hair hanging behind, from face row {row} down past the shoulders."""
    hw, hh, hd = s['head']
    add(s, Bone('hair_back', (0, -hh + row, hd / 2 + HAIR_INFLATE), [Box(-hw / 2, 0, 0, hw, length, 1, part)],
                deg(-8, 0, 0), 'head'))


def braids(s, length, x, part='braid', front=True):
    """Two braids from the sides of the head, hanging in front of the shoulders (or behind them)."""
    hw, hh, hd = s['head']
    for side, sign in (('right', -1), ('left', 1)):
        z = -hd / 2 + 1 if front else hd / 2 - 2
        add(s, Bone('braid_' + side, (sign * x, -3, z), [Box(-1, 0, -1, 2, length, 2, part)],
                    deg(-12 if front else -6, 0, sign * -4), 'head'))


def topknot(s, w, h, d, part='topknot', back=1.0):
    hw, hh, hd = s['head']
    add(s, Bone('topknot', (0, -hh - HAIR_INFLATE, back), [Box(-w / 2, -h, -d / 2, w, h, d, part)], deg(-15, 0, 0), 'head'))


def ponytail(s, length, part='ponytail'):
    hw, hh, hd = s['head']
    add(s, Bone('ponytail', (0, -hh + 2, hd / 2 + HAIR_INFLATE), [Box(-1, 0, -1, 2, length, 2, part)], deg(-8, 0, 0), 'head'))


def mohawk(s, part='mohawk'):
    hw, hh, hd = s['head']
    add(s, Bone('mohawk', (0, -hh - HAIR_INFLATE, 0), [Box(-1, -2, -hd / 2, 2, 2, hd, part)], parent='head'))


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
        rows.append(''.join(c if rng.random() > 0.35 * (t + 1) else '.' for c in cols.replace('H', 'h')))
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
                bands = self.bands * h if self.bands and len(self.bands) == 1 else self.bands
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


def paint(model, palette, seed, custom):
    """The texture painted with {palette}, and its mask: for every texel whose palette key the player chooses
    ({custom}: key -> channel), red is the channel and green the brightness factor times 128."""
    rng = random.Random(seed)
    img = Image.new('RGBA', (TW, TH), (0, 0, 0, 0))
    mask = Image.new('RGBA', (TW, TH), (0, 0, 0, 0))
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
                        if token == '.':
                            continue
                        noise = strand_noise(seed + b * 31 + zlib.crc32(name.encode()) % 97, i)
                        key, f = texel(token, noise, i / max(1, fw - 1), j / max(1, fh - 1), name, rng)
                        px[u + i, v + j] = shade(palette[key], f) + (255,)
                        if key in custom:
                            mx[u + i, v + j] = (custom[key], max(0, min(255, round(f * 128))), 0, 255)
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
# Hair styles and beards. Every model carries all its styles and beards as bones under the head, named s<n>_... and
# b<n>_...; the game shows only the chosen ones. A style is a hair layer on the head (half a pixel larger, like the hat
# layer of a skin) plus pieces such as long hair, braids or a bun.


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


def style(s, paint, hat=None, *pieces):
    """Adds hair style number len(styles): {hat} paints the hair layer (None for none), {pieces} add the rest."""
    n = len(s['styles'])
    hw, hh, hd = s['head']

    def layer():
        if hat is not None:
            add(s, Bone('hair', (0, 0, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, 'hair%d' % n, HAIR_INFLATE)], parent='head'))
            paint['hair%d' % n] = hat

    s['styles'].append(_tagged(s, 's%d_' % n, (layer,) + pieces))


def beard_style(s, *pieces):
    """Adds beard number len(beards); no pieces is the clean-shaven choice."""
    n = len(s['beards'])
    s['beards'].append(_tagged(s, 'b%d_' % n, pieces))


def cap(s, fringe=2, frame=0, side=4, back=None, circlet=False, buzz=False, crown=False):
    """A hair layer drawn from a few numbers: {fringe} rows over the forehead, locks {frame} rows down both sides of
    the face, the sides covered {side} rows down (and behind the ear down to {back}). {buzz} is shaved short, {crown}
    bald on top with hair round the back."""
    hw, hh, hd = s['head']
    back = hh if back is None else back
    t = 'h' if buzz else 'H'
    front, side_rows, back_rows = [], [], []
    for r in range(hh):
        if crown:
            row = '.' * hw
        elif r < fringe - 1:
            row = t * hw
        elif r == fringe - 1:
            row = ''.join('h' if i in (1, hw - 2) or (i == hw // 2 and hw > 8) else t for i in range(hw))
        elif r < frame:
            row = t + '.' * (hw - 2) + t
        else:
            row = '.' * hw
        if circlet and r == 1:
            row = t + ''.join('j' if i == (hw - 2) // 2 else 'g' for i in range(hw - 2)) + t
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


def bun(s, part='bun', high=False):
    hw, hh, hd = s['head']
    pivot = (0, -hh - HAIR_INFLATE, 1) if high else (0, -hh + 2, hd / 2 + HAIR_INFLATE)
    box = Box(-1.5, -3, -1.5, 3, 3, 3, part) if high else Box(-1.5, -1.5, 0, 3, 3, 2, part)
    add(s, Bone('bun', pivot, [box], parent='head'))


def stubble(s, mouth, part='stubble'):
    """A short beard as a thin layer over the jaw, leaving the mouth (face row {mouth}) clear."""
    hw, hh, hd = s['head']
    add(s, Bone('stubble', (0, 0, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, part, 0.25)], parent='head'))
    front = []
    for r in range(hh):
        if r < mouth - 1:
            front.append('.' * hw)
        elif r == mouth - 1:
            front.append('h' + '.' * (hw - 2) + 'h')
        elif r == mouth:
            front.append('HH' + '.' * (hw - 4) + 'HH')
        else:
            front.append('H' * hw)
    side = [''.join('H' if (r >= mouth - 1 and i >= hd - 2) or (r >= mouth and i >= hd - 4) else '.' for i in range(hd))
            for r in range(hh)]
    bottom = ['.' * hw] * (hd - 3) + ['H' * hw] * 3
    return Spec(front=front, side=side, back='.', top='.', bottom=bottom)


def hair_back_spec(length, hw=8, tips=2, seed=1):
    return Spec(bands=['H'] * (length - tips) + ['h'] * tips, back=strands(hw, length, tips, seed),
                front=fill('h', hw, length), side=fill('H', 1, length), top='H', bottom='h')


def braid_spec(length, bead='g'):
    bands = ['H', 'h'] * (length // 2) + ['H'] * (length % 2)
    bands[-3] = bead
    return Spec(bands=bands, top='H', bottom='h')


def ponytail_spec(length, tie='L'):
    return Spec(bands=['H', tie] + ['H'] * (length - 3) + ['h'], top='H', bottom='h')


def knot_spec(tie='L'):
    return Spec(bands=['H', 'H', tie, 'H'], top='H', bottom='h')


SHORT_BEARD = Spec(bands=['H'] * 4, front=grid('HhmmmmhH', 'HHHHHHHH', '.HHhHHH.', '..HHHH..'),
                   side=grid('HH', 'HH', 'H.', '..'), back=fill('h', 8, 4), top='H', bottom=grid('..HHHH..', '..HHHH..'))


# =====================================================================================================================
# The races. Faces leave the hair to the hair layer, so a shaved head shows skin.

def human(sex):
    female = sex == 'female'
    s = humanoid((8, 8, 8), (8, 12, 4), (3 if female else 4, 12, 4), (4, 12, 4))
    paint = {}
    if not female:
        face = grid('ssssssss',
                    'ssssssss',
                    'ssssssss',
                    'sbbssbbs',
                    'sWEssEWs',
                    'sssSSsss',
                    'sssmmsss',
                    'SssssssS')
        short = hair_spec(8, 8, 8,
                          grid('HHHHHHHH', 'HhHHHHhH', 'H.h..h.H', 'H......H', '........', '........', '........', '........'),
                          grid('HHHHHHHH', 'HHHHHHHH', 'HhHHHHHH', 'HHHHH..H', 'HHHH...H', 'hHH.....', 'Hh......', '........'),
                          back=grid(*(['HHHHHHHH'] * 6), 'hHHhHHHh', '.h.hh.h.'))
        style(s, paint, short)
        style(s, paint, cap(s, fringe=1, side=3, back=7), lambda: ponytail(s, 7))
        style(s, paint, cap(s, buzz=True, fringe=1, side=2, back=6))
        paint['ponytail'] = ponytail_spec(7)
        beard_style(s)
        beard_style(s, lambda: paint.setdefault('stubble', stubble(s, 6)))
        beard_style(s, lambda: paint.setdefault('stubble', stubble(s, 6)), lambda: beard(s, 8, 4, 2, 6, 'short_beard'))
        paint['short_beard'] = SHORT_BEARD
        belt(s, 9)
        skirt(s, 11, 3, 'tunic_tail', flare=0.5)
        paint['body'] = tunic_body(8, 12, 4, 9)
        paint['tunic_tail'] = Spec(bands=['C', 'C', 'T'], top='C', bottom='c')
        paint['arm'] = arm_spec(12, extra={0: 'C'})
        paint['leg'] = leg_spec(12, top='D', boot_rows=5)
        boots(s, 5)
    else:
        face = grid('ssssssss',
                    'ssssssss',
                    'ssssssss',
                    'sbbssbbs',
                    'sWEssEWs',
                    'srsSSsrs',
                    'sssllsss',
                    'SssssssS')
        long = hair_spec(8, 8, 8,
                         grid('HHHHHHHH', 'HHhHHhHH', 'Hh....hH', 'H......H', 'H......H', 'H......H', 'h......h', 'h......h'),
                         fill('H', 8, 8))
        style(s, paint, long, lambda: hair_back(s, 11))
        style(s, paint, cap(s, fringe=2, frame=5, side=5), lambda: braids(s, 10, 3.5))
        style(s, paint, cap(s, fringe=2, frame=3, side=4, back=6), lambda: bun(s))
        paint['hair_back'] = hair_back_spec(11)
        paint['braid'] = braid_spec(10, 'T')
        paint['bun'] = Spec(bands=['H', 'T', 'H'], top='H', bottom='h')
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
    paint['head'] = head_spec(face, 8, 8, 8)
    paint.setdefault('belt', belt_spec(8, 4))
    paint['boot'] = Spec(bands=['L', 'K'], top='L')
    return s, paint


def elf(sex, dark=False):
    female = sex == 'female'
    s = humanoid((8, 8, 8), (7, 11, 4), (3, 13, 3), (3, 13, 3))
    paint = {}
    eye = 'G' if dark else 'E'
    face = grid('ssssssss',
                'ssssssss',
                'ssssssss',
                'sbbssbbs' if not female else 'ssbssbss',
                'sW' + eye + 'ss' + eye + 'Ws',
                ('pssSSssp' if dark and not female else 'srsSSsrs' if female else 'sssSSsss'),
                'sssllsss' if female else 'sssmmsss',
                'SssssssS')
    pointed_ears(s, 5, 2, 32 if not dark else 24, 30)
    if not female:
        if dark:
            tail_hat = hair_spec(8, 8, 8,
                                 grid('HHHHHHHH', 'HyHHHHyH', 'H......H', 'H......H', '........', '........', '........', '........'),
                                 grid('HHHHHHHH', 'HHHHHHHH', 'HHHHHHHH', 'HHHHH..H', 'HHHH...H', 'HHH.....', 'HH......', 'H.......'))
            style(s, paint, tail_hat, lambda: ponytail(s, 9))
            style(s, paint, cap(s, fringe=2, frame=6, side=5), lambda: hair_back(s, 12))
            style(s, paint, cap(s, buzz=True, fringe=1, side=2, back=6), lambda: mohawk(s))
            paint['ponytail'] = ponytail_spec(9, 'M')
            paint['hair_back'] = hair_back_spec(12, seed=4)
            paint['mohawk'] = Spec(bands=['H', 'h'], top='H', bottom='h')
        else:
            swept = hair_spec(8, 8, 8,
                              grid('HHHHHHHH', 'HHyHHHHH', 'Hh...hHH', 'H.....hH', 'H......H', 'H......H', '........', '........'),
                              grid('HHHHHHHH', 'HHHHHHHH', 'HHHHHHHH', 'HHHHH..H', 'HHHH...H', 'HHHH...H', 'HHHH....', 'hHHh....'))
            style(s, paint, swept, lambda: hair_back(s, 6, row=5))
            style(s, paint, cap(s, fringe=1, side=3, back=7), lambda: ponytail(s, 9, 'ponytail'))
            style(s, paint, cap(s, fringe=2, frame=6, side=5), lambda: hair_back(s, 12, part='long_hair'))
            paint['hair_back'] = Spec(bands=['H'] * 5 + ['h'], back=strands(8, 6, 1, 2), top='H', bottom='h')
            paint['long_hair'] = hair_back_spec(12, seed=5)
            paint['ponytail'] = ponytail_spec(9, 'g')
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
        if dark:
            braid_hat = hair_spec(8, 8, 8,
                                  grid('HHHHHHHH', 'HyHHHHyH', 'H......H', 'H......H', 'H......H', 'h......h', '........', '........'),
                                  fill('H', 8, 8))
            style(s, paint, braid_hat, lambda: braids(s, 14, 0, front=False))
            style(s, paint, cap(s, fringe=2, frame=7, side=6, circlet=True), lambda: hair_back(s, 14))
            style(s, paint, cap(s, fringe=1, side=3, back=7), lambda: ponytail(s, 11))
            paint['braid'] = Spec(bands=['H', 'y', 'H', 'h', 'g', 'H', 'y', 'H', 'h', 'g', 'H', 'y', 'h', 'h'], top='H', bottom='h')
            paint['hair_back'] = hair_back_spec(14, seed=6)
            paint['ponytail'] = ponytail_spec(11, 'g')
        else:
            circlet = hair_spec(8, 8, 8,
                                grid('HHHHHHHH', 'HgggjggH', 'H......H', 'H......H', 'H......H', 'H......H', 'h......h', 'h......h'),
                                fill('H', 8, 8))
            style(s, paint, circlet, lambda: hair_back(s, 14))
            style(s, paint, cap(s, fringe=2, frame=4, side=5, circlet=True), lambda: braids(s, 14, 0, front=False))
            style(s, paint, cap(s, fringe=2, frame=3, side=4, back=6, circlet=True), lambda: bun(s))
            paint['hair_back'] = hair_back_spec(14, seed=3)
            paint['braid'] = braid_spec(14)
            paint['bun'] = Spec(bands=['H', 'g', 'H'], top='H', bottom='h')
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
    paint['head'] = head_spec(face, 8, 8, 8)
    paint['ear'] = Spec(bands=['s'], side=grid('SsssS', 'sSSss'), top='s', bottom='S')
    paint['belt'] = belt_spec(7, 4, buckle='M' if dark else 'g')
    paint['boot'] = Spec(bands=['L', 'K'], top='L')
    paint['cloak'] = Spec(bands=['Q'] * 16 + ['q'], front=fill('q', 9, 17),
                          back=[('Q' if j < 15 else 'q') * 9 if j % 5 else 'QQQQQQQQQ' for j in range(16)] + ['TqTqTqTqT'],
                          top='Q', bottom='q')
    paint['hood'] = Spec(bands=['Q', 'Q', 'q'], back=grid('QQQQQQ', 'QqQQqQ', 'qqqqqq'), top='Q', bottom='q')
    return s, paint


def dwarf(sex):
    female = sex == 'female'
    s = humanoid((9, 9, 8), (11, 12, 7), (4, 12, 4), (4, 11, 5))
    paint = {}
    if not female:
        face = grid('sssssssss',
                    'sssssssss',
                    'sssssssss',
                    'bbbbsbbbb',
                    'sWEsssEWs',
                    'srsssssrs',
                    'sssssssss',
                    'sssmmmsss',
                    'sssssssss')
        full = hair_spec(9, 9, 8,
                         grid('HHHHHHHHH', 'HHhHHHhHH', 'H.......H', 'H.......H', 'H.......H', 'H.......H', 'H.......H',
                              'H.......H', 'H.......H'),
                         grid('HHHHHHHH', 'HHHHHHHH', 'HHHHHHHH', 'HHHHH..H', 'HHHH...H', 'HHHH...H', 'HHHHHHHH', 'HHHHHHHH',
                              'hHHHHHHH'))
        style(s, paint, full)
        style(s, paint, cap(s, crown=True, back=8))
        style(s, paint, cap(s, fringe=1, side=4, back=7), lambda: topknot(s, 3, 4, 3, back=0))
        paint['topknot'] = knot_spec('M')
        nose(s, 3, 3, 2, 4)
        beard_style(s, lambda: beard(s, 9, 9, 2, 6))
        beard_style(s, lambda: forked_beard(s, 9, 10, 6))
        beard_style(s, lambda: beard(s, 9, 4, 2, 6, 'short_beard'))
        paint['beard'] = Spec(bands=['H'] * 9,
                              front=grid('hHHHHHHHh', 'HHhmmmhHH', 'HHHHHHHHH', 'HhHHHHHhH', 'HHHHHHHHH', '.HHhHhHH.',
                                         '.HHHHHHH.', '..HMMMH..', '...HHH...'),
                              side=grid('HH', 'HH', 'HH', 'HH', 'HH', 'HH', 'HH', '..', '..'),
                              back=grid('hhhhhhhhh', 'hhhhhhhhh', 'hhhhhhhhh', 'hhhhhhhhh', 'hhhhhhhhh', '.hhhhhhh.',
                                        '.hhhhhhh.', '..hhhhh..', '...hhh...'),
                              top='H', bottom=grid('..HHHHH..', '..HHHHH..'))
        paint['short_beard'] = Spec(bands=['H'] * 4, front=grid('hHHmmmHHh', 'HHHHHHHHH', '.HHhHHHH.', '..HHHHH..'),
                                    side=grid('HH', 'HH', 'H.', '..'), back=fill('h', 9, 4), top='H',
                                    bottom=grid('..HHHHH..', '..HHHHH..'))
        paint['beard_top'] = Spec(bands=['H'] * 3, front=grid('hHHmmmHHh', 'HHHHHHHHH', 'HHHH.HHHH'), back=fill('h', 9, 3),
                                  side=grid('HH', 'HH', 'HH'), top='H', bottom=grid('HHHH.HHHH', 'HHHH.HHHH'))
        paint['beard_fork'] = Spec(bands=['H', 'h', 'H', 'h', 'M', 'H', 'h'], top='H', bottom='h')
        paint['nose'] = Spec(bands=['s', 's', 'S'], front=grid('sss', 'sSs', 'XsX'), top='s', bottom='S')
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
        face = grid('sssssssss',
                    'sssssssss',
                    'sssssssss',
                    'sbbbsbbbs',
                    'sWEsssEWs',
                    'srsssssrs',
                    'sssssssss',
                    'ssslllsss',
                    'SsssssssS')
        framed = hair_spec(9, 9, 8,
                           grid('HHHHHHHHH', 'HhHHHHHhH', 'Hh.....hH', 'H.......H', 'H.......H', 'H.......H', 'h.......h',
                                '.........', '.........'),
                           fill('H', 8, 9))
        style(s, paint, framed, lambda: braids(s, 11, 4))
        style(s, paint, cap(s, fringe=2, frame=7, side=6), lambda: hair_back(s, 10))
        style(s, paint, cap(s, fringe=2, frame=3, side=4, back=7), lambda: bun(s))
        paint['braid'] = Spec(bands=['H', 'h', 'H', 'h', 'H', 'h', 'H', 'h', 'M', 'H', 'h'], top='H', bottom='h')
        paint['hair_back'] = hair_back_spec(10, hw=9, seed=7)
        paint['bun'] = Spec(bands=['H', 'M', 'H'], top='H', bottom='h')
        nose(s, 3, 2, 1, 4)
        paint['nose'] = Spec(bands=['s', 'S'], front=grid('sss', 'XsX'), top='s', bottom='S')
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
    paint['head'] = head_spec(face, 9, 9, 8)
    paint['boot'] = Spec(bands=['L', 'K'], top='L')
    return s, paint


def forked_beard(s, w, length, row):
    """A beard split in two braided forks below the chin."""
    hw, hh, hd = s['head']
    add(s, Bone('beard', (0, -hh + row, -hd / 2), [Box(-w / 2, 0, -1.5, w, 3, 2, 'beard_top')], deg(-6, 0, 0), 'head'))
    for side, sign in (('right', -1), ('left', 1)):
        add(s, Bone('fork_' + side, (sign * 2, -hh + row + 3, -hd / 2 - 0.5), [Box(-1, 0, -1, 2, length - 3, 2, 'beard_fork')],
                    deg(-8, 0, sign * -6), 'head'))


def goblin(sex):
    female = sex == 'female'
    s = humanoid((10, 9, 8), (7, 10, 4), (3, 13, 3), (3, 13, 3))
    paint = {}
    face = grid('ssssssssss',
                'ssssssssss',
                'sbbbssbbbs',
                'ssGGssGGss',
                'sSGPssPGSs',
                'ssssssssss',
                'sSkkkkkkSs',
                'ssktkktkss',
                'SssssssssS')
    goblin_ears(s, 6, 4)
    nose(s, 2, 2, 3, 4, pitch=18)
    paint['nose'] = Spec(bands=['s', 'S'], front=grid('ss', 'XX'), top='s', bottom='X')
    paint['ear'] = Spec(bands=['s'], front=grid('sSSSss', 'sSrrSs', 'sSrrSs', 'sSSSss'), back=fill('S', 6, 4),
                        top='s', bottom='S')
    if female:
        knot_hat = hair_spec(10, 9, 8,
                             grid('HHHHHHHHHH', 'Hh......hH', 'H........H', '..........', '..........', '..........',
                                  '..........', '..........', '..........'),
                             grid('HHHHHHHH', 'HHHHHHHH', 'HHHHHHH.', 'HHHHH...', 'HHHH....', 'HHH.....', 'HH......',
                                  'H.......', '........'))
        style(s, paint, knot_hat, lambda: topknot(s, 3, 4, 3))
        style(s, paint, cap(s, fringe=2, side=3, back=6), lambda: braids(s, 7, 4.5))
        style(s, paint, cap(s, fringe=2, frame=5, side=5), lambda: hair_back(s, 8))
        paint['topknot'] = Spec(bands=['H', 'H', 'R', 'H'], top='H', bottom='h')
        paint['braid'] = braid_spec(7, 'R')
        paint['hair_back'] = hair_back_spec(8, hw=10, seed=8)
        paint['ear'] = Spec(bands=['s'], front=grid('sSSSsg', 'sSrrSs', 'sSrrSs', 'sSSSss'), back=fill('S', 6, 4),
                            top='s', bottom='S')
        skirt(s, 6, 6, 'rags', flare=1)
        paint['body'] = Spec(bands=['C'] * 10,
                             front=sym('Csss', 'CCss', 'CCCs', 'CCCC', 'CcCC', 'CCCC', 'CCCC', 'CCCC', 'CCCC', 'CCCC', w=7),
                             back=fill('C', 7, 10), top='C')
        paint['rags'] = Spec(bands=['C'] * 5 + ['c'], front=sym('RRRRR', 'CCCCC', 'CcCCC', 'CCCcC', 'CCCCC', 'C.c.C', w=9),
                             back=sym('RRRRR', 'CCCCC', 'CCCCC', 'CcCCC', 'CCCCC', '.C.c.', w=9),
                             side=grid('RRRRRR', 'CCCCCC', 'CCcCCC', 'CCCCCC', 'CCCCCC', 'C.C.cC'), top='C', bottom='c')
        paint['arm'] = arm_spec(13, sleeve='s', cuff='L', cuff_rows=2, hand_rows=3, extra={})
        paint['leg'] = bare_leg_spec(13, 's', 0)
    else:
        style(s, paint, None, lambda: topknot(s, 2, 3, 2, 'tuft', back=0))
        style(s, paint, None)
        style(s, paint, None, lambda: mohawk(s))
        paint['tuft'] = Spec(bands=['H', 'H', 'h'], top='H', bottom='h')
        paint['mohawk'] = Spec(bands=['H', 'h'], top='H', bottom='h')
        belt(s, 7, 'rope')
        paint['body'] = Spec(bands=['L'] * 10,
                             front=sym('Lsss', 'LLss', 'LLss', 'LLss', 'KLLs', 'LLLs', 'LLKs', 'LLLs', 'DDDD', 'DDDD', w=7),
                             back=sym('LLLL', 'LLLL', 'LKLL', 'LLLL', 'LLLL', 'LLLK', 'LLLL', 'LLLL', 'DDDD', 'DDDD', w=7), top='L')
        paint['rope'] = Spec(bands=['R', 'R'], front=sym('RRRR', 'RRR.', w=7), top='R', bottom='R')
        paint['arm'] = arm_spec(13, sleeve='s', cuff='L', cuff_rows=2, hand_rows=3)
        paint['leg'] = Spec(bands=['D'] * 5 + ['s'] * 7 + ['S'],
                            front=grid('DDD', 'DDD', 'DdD', 'DDD', 'D.d', 'sss', 'sss', 'sss', 'sss', 'sss', 'sss', 'sss', 'nSn'),
                            bottom='S')
    paint['head'] = head_spec(face, 10, 9, 8, side=[('S' + 's' * 7) for _ in range(9)], back='s', top='s')
    return s, paint


def orc(sex):
    female = sex == 'female'
    s = humanoid((9, 9, 8), (11, 12, 6), (5 if not female else 4, 13, 5 if not female else 4), (5, 11, 5))
    paint = {}
    face = grid('SSSSSSSSS',
                'SSSSSSSSS',
                'sssssssss',
                'sssssssss',
                'sWEsssEWs',
                'spsXsXsps' if not female else 'sssXsXsss',
                'sssssssss',
                'sssssssss',
                'sssssssss')
    brow_ridge(s, 2)
    jaw(s, 7, 3, 2, 6)
    tusks(s, 2.5, 2 if not female else 1, 7, 2)
    paint['brow'] = Spec(bands=['s', 'S'], front=grid('SSSSSSSSS', 'SbbSSSbbS'), top='S', bottom='X')
    paint['jaw'] = Spec(bands=['s', 's', 'S'], front=grid('smmmmms', 'sssssss', 'SSSSSSS'), top='s', bottom='S')
    paint['tusk'] = Spec(bands=['B'], top='B', bottom='B')
    if not female:
        style(s, paint, None, lambda: mohawk(s))
        style(s, paint, cap(s, buzz=True, fringe=1, side=2, back=6), lambda: topknot(s, 3, 4, 3, back=1))
        style(s, paint, None)
        paint['mohawk'] = Spec(bands=['H', 'h'], top='H', bottom='h')
        paint['topknot'] = knot_spec('B')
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
        paint['kilt'] = Spec(bands=['F', 'F', 'F', 'O'], front=sym('FFFFFFL', 'FOFFFFL', 'FFFOFFL', 'O.OFO.O', w=13),
                             back=sym('FFFFFFF', 'FFOFFFF', 'FFFFOFF', '.OFO.OF', w=13), top='F', bottom='O')
        paint['arm'] = arm_spec(13, sleeve='s', cuff='L', cuff_rows=4, hand_rows=3)
        paint['leg'] = Spec(bands=['D'] * 5 + ['F', 'F', 'O', 'F', 'F', 'O'], bottom='K')
    else:
        warrior = hair_spec(9, 9, 8,
                            grid('HHHHHHHHH', 'HhHHHHHhH', 'H.......H', 'H.......H', '.........', '.........', '.........',
                                 '.........', '.........'),
                            grid('HHHHHHHH', 'HHHHHHHH', 'HHHHHHHH', 'HHHHH...', 'HHHH....', 'HHH.....', 'HH......',
                                 'H.......', '........'))
        style(s, paint, warrior, lambda: topknot(s, 3, 4, 3, back=2), lambda: ponytail(s, 9))
        style(s, paint, cap(s, fringe=2, frame=4, side=5), lambda: braids(s, 10, 4))
        style(s, paint, cap(s, buzz=True, fringe=1, side=2, back=6), lambda: mohawk(s))
        paint['topknot'] = Spec(bands=['H', 'H', 'B', 'H'], top='H', bottom='h')
        paint['ponytail'] = Spec(bands=['H', 'B', 'H', 'h', 'H', 'B', 'H', 'h', 'h'], top='H', bottom='h')
        paint['braid'] = braid_spec(10, 'B')
        paint['mohawk'] = Spec(bands=['H', 'h'], top='H', bottom='h')
        belt(s, 9)
        skirt(s, 11, 5, 'kilt', flare=1)
        paint['body'] = Spec(bands=['s'] * 12,
                             front=sym('ssssss', 'ssssss', 'LLLLLL', 'LLLLKL', 'LLLLLL', 'ssssss', 'ssssss', 'ssssss',
                                       'ssssss', 'ssssss', 'ssssss', 'ssssss', w=11),
                             back=sym('ssssss', 'ssssss', 'LLLLLL', 'LLLLLL', 'LLLLLL', *(['ssssss'] * 7), w=11), top='s')
        paint['kilt'] = Spec(bands=['F', 'F', 'F', 'F', 'O'], front=sym('FFFFFFF', 'FOFFFFF', 'FFFOFFF', 'FFFFFOF', 'O.OFO.O', w=13),
                             back=sym('FFFFFFF', 'FFOFFFF', 'FFFFOFF', 'FOFFFFF', '.OFO.OF', w=13), top='F', bottom='O')
        paint['arm'] = arm_spec(13, sleeve='s', cuff='L', cuff_rows=3, hand_rows=3)
        paint['leg'] = Spec(bands=['s'] * 5 + ['F', 'F', 'O', 'F', 'F', 'O'], bottom='K')
    paint['head'] = head_spec(face, 9, 9, 8, side=[('S' * 8) if j < 3 else ('S' + 's' * 7) for j in range(9)], back='S', top='S')
    paint['belt'] = belt_spec(11, 6, buckle='B')
    return s, paint


def beastfolk(sex):
    female = sex == 'female'
    s = humanoid((8, 7, 7), (8, 12, 4), (4 if not female else 3, 12, 4), (4, 13, 4))
    paint = {}
    face = grid('FFFFFFFF',
                'FFFFFFFF',
                'FffFFffF',
                'FEPFFPEF',
                'ffFFFFff',
                'ffFFFFff',
                'ffffffff')
    muzzle(s, 4, 3, 3, 4)
    animal_ears(s)
    tail(s, 4, 5)
    paint['muzzle'] = Spec(bands=['f', 'f', 'o'], front=grid('fkkf', 'ffff', 'omof'),
                           top=grid('FffF', 'FffF', 'fkkf'), side=grid('FFf', 'fff', 'omm'), bottom='o')
    paint['animal_ear'] = Spec(bands=['F'], front=grid('FrF', 'FrF'), top='F', bottom='F')
    paint['animal_ear_mid'] = Spec(bands=['F'], top='F', bottom='F')
    paint['animal_ear_tip'] = Spec(bands=['O'], top='O', bottom='O')
    paint['tail'] = Spec(bands=['F', 'F', 'F'], top=fill('F', 3, 4), bottom=fill('f', 3, 4), side=fill('F', 4, 3))
    paint['tail_tip'] = Spec(bands=['f', 'f'], top=grid('FF', 'Ff', 'ff', 'ff', 'ff'), bottom='f', side=fill('f', 5, 2))
    fur_side = ['F' * 7 for _ in range(7)]
    paint['head'] = Spec(front=face, side=fur_side, back='F', top='F', bottom='f')
    if not female:
        style(s, paint, None)
        style(s, paint, cap(s, fringe=1, side=3, back=7), lambda: hair_back(s, 7, row=1))
        style(s, paint, None, lambda: topknot(s, 2, 3, 2, 'tuft', back=0))
        paint['hair_back'] = hair_back_spec(7, seed=9)
        paint['tuft'] = Spec(bands=['H', 'H', 'h'], top='H', bottom='h')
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
        short = hair_spec(8, 7, 7,
                          grid('HHHHHHHH', 'Hh....hH', 'H......H', '........', '........', '........', '........'),
                          grid('HHHHHHH', 'HHHHHHH', 'HHHHHH.', 'HHHHH..', 'HHHH...', 'HHH....', 'hh.....'))
        style(s, paint, short)
        style(s, paint, cap(s, fringe=2, frame=6, side=5), lambda: hair_back(s, 10, row=2))
        style(s, paint, cap(s, fringe=1, side=3, back=6), lambda: ponytail(s, 8))
        paint['hair_back'] = hair_back_spec(10, seed=10)
        paint['ponytail'] = ponytail_spec(8, 'T')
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
    return s, paint


def giant(sex):
    female = sex == 'female'
    s = humanoid((8, 8, 8), (12, 12, 7), (5, 14, 5), (5, 12, 6))
    paint = {}
    if not female:
        face = grid('ssssssss',
                    'ssssssss',
                    'ssssssss',
                    'bbbssbbb',
                    'sWEssEWs',
                    'sssSSsss',
                    'sssmmsss',
                    'SssssssS')
        full = hair_spec(8, 8, 8,
                         grid('HHHHHHHH', 'HhHHHHhH', 'H......H', 'H......H', 'H......H', 'H......H', '........', '........'),
                         grid('HHHHHHHH', 'HHHHHHHH', 'HHHHHHHH', 'HHHHH..H', 'HHHH...H', 'HHHH...H', 'HHHHHHHH', 'hHHHHHHH'))
        style(s, paint, full)
        style(s, paint, cap(s, fringe=2, frame=6, side=5), lambda: hair_back(s, 10))
        style(s, paint, cap(s, crown=True, back=7))
        paint['hair_back'] = hair_back_spec(10, seed=11)
        beard_style(s, lambda: beard(s, 8, 8, 2, 5))
        beard_style(s, lambda: paint.setdefault('stubble', stubble(s, 6)), lambda: beard(s, 8, 4, 2, 6, 'short_beard'))
        beard_style(s)
        paint['beard'] = Spec(bands=['H'] * 8,
                              front=grid('HHHHHHHH', 'hHmmmmHh', 'HHHHHHHH', 'HhHHHHhH', 'HHHHHHHH', '.HHHHHH.', '..HMMH..', '...HH...'),
                              side=grid('HH', 'HH', 'HH', 'HH', 'HH', 'H.', '..', '..'),
                              back=grid(*(['hhhhhhhh'] * 5), '.hhhhhh.', '..hhhh..', '...hh...'), top='H',
                              bottom=grid('...HH...', '...HH...'))
        paint['short_beard'] = SHORT_BEARD
        belt(s, 9)
        paint['body'] = tunic_body(12, 12, 7, 9, laces=False, neck='round', under='c')
        paint['arm'] = arm_spec(14, cuff='T', cuff_rows=1, hand_rows=4, extra={0: 'C'})
        paint['leg'] = leg_spec(12, top='D', boot_rows=5, cuff='F', boot='O')
        boots(s, 5, 'fur_boot')
    else:
        face = grid('ssssssss',
                    'ssssssss',
                    'ssssssss',
                    'sbbssbbs',
                    'sWEssEWs',
                    'srsSSsrs',
                    'sssllsss',
                    'SssssssS')
        circlet = hair_spec(8, 8, 8,
                            grid('HHHHHHHH', 'HggggggH', 'H......H', 'H......H', 'H......H', 'H......H', 'h......h', 'h......h'),
                            fill('H', 8, 8))
        style(s, paint, circlet, lambda: braids(s, 13, 3.5))
        style(s, paint, cap(s, fringe=2, frame=7, side=6, circlet=True), lambda: hair_back(s, 14))
        style(s, paint, cap(s, fringe=2, frame=3, side=4, back=6), lambda: bun(s))
        paint['braid'] = Spec(bands=['H', 'h'] * 5 + ['g', 'H', 'h'], top='H', bottom='h')
        paint['hair_back'] = hair_back_spec(14, seed=12)
        paint['bun'] = Spec(bands=['H', 'g', 'H'], top='H', bottom='h')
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
    paint['head'] = head_spec(face, 8, 8, 8)
    paint['belt'] = belt_spec(12, 7, buckle='M')
    paint['fur_boot'] = Spec(bands=['F', 'O'], top='F')
    return s, paint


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

with open(os.path.join(ROOT, 'src/main/resources/assets/medievalrpg/race_appearance.json')) as _f:
    APPEARANCE = json.load(_f)

# Mask channels, the same numbers as RaceTextures in the game.
CHANNELS = {'skin': 1, 'blush': 2, 'lip': 3, 'hair': 4, 'eye': 5, 'cloth': 6, 'cloth2': 7, 'fur_light': 8}
CREAM = (242, 230, 204)

# Skin, hair, eyes, cloth, cloth2 of each race's first look, as indices into race_appearance.json.
DEFAULT_LOOKS = {
    'human': {'male': (1, 0, 0, 0, 0), 'female': (0, 4, 1, 2, 2)},
    'elf': {'male': (0, 0, 0, 4, 3), 'female': (1, 1, 0, 7, 3)},
    'dark_elf': {'male': (0, 0, 0, 8, 5), 'female': (1, 0, 0, 8, 5)},
    'dwarf': {'male': (0, 0, 0, 9, 3), 'female': (1, 1, 1, 2, 4)},
    'goblin': {'male': (0, 0, 0, 11, 3), 'female': (1, 1, 0, 6, 3)},
    'orc': {'male': (0, 0, 0, 6, 4), 'female': (1, 0, 0, 6, 4)},
    'beastfolk': {'male': (0, 0, 0, 4, 0), 'female': (1, 1, 0, 3, 0)},
    'giant': {'male': (0, 0, 0, 5, 6), 'female': (1, 1, 0, 0, 6)},
}


def custom_keys(race):
    keys = {k: v for k, v in CHANNELS.items() if k != 'fur_light'}
    if race == 'beastfolk':  # Their fur is their skin.
        keys.update(fur=CHANNELS['skin'], fur_light=CHANNELS['fur_light'])
    return keys


def mix(a, b, t):
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))


def channel_colours(race, look):
    """The colour of each mask channel for {look} (skin, hair, eyes, cloth, cloth2 indices); RaceTextures does the
    same in the game."""
    options = APPEARANCE['races'][race]
    pick = lambda values, i: hexc(values[i % len(values)])
    skin = pick(options['skin'], look[0])
    r, g, b = skin
    return {1: skin, 2: (min(255, r + 6), int(g * 0.86), int(b * 0.86)), 3: shade((r, int(g * 0.72), int(b * 0.72)), 0.88),
            4: pick(options['hair'], look[1]), 5: pick(options['eyes'], look[2]), 6: pick(APPEARANCE['cloth'], look[3]),
            7: pick(APPEARANCE['cloth2'], look[4]), 8: mix(skin, CREAM, 0.62)}


def look_palette(race, sex, look):
    p = dict(PALETTES[race][sex][0])
    for key, channel in custom_keys(race).items():
        p[key] = channel_colours(race, look)[channel]
    return p


def compose(base, mask, race, look):
    """What the game draws: the base texture with the chosen colours painted over the mask."""
    colours = channel_colours(race, look)
    out = base.copy()
    o, m = out.load(), mask.load()
    for y in range(TH):
        for x in range(TW):
            channel, factor, _, alpha = m[x, y]
            if alpha:
                o[x, y] = shade(colours[channel], factor / 128) + (255,)
    return out


# =====================================================================================================================
# UV packing.


def uv_size(box):
    w, h, d = box_size(box)
    return 2 * d + 2 * w, d + h


def pack(bones):
    """First-fit packing of every box's UV rectangle, biggest first, on an occupancy grid."""
    boxes = [b for bone in bones for b in bone.boxes]
    used = [[False] * TW for _ in range(TH)]

    def free(x, y, rw, rh):
        return all(not used[yy][xx] for yy in range(y, y + rh) for xx in range(x, x + rw))

    for box in sorted(boxes, key=lambda b: -uv_size(b)[0] * uv_size(b)[1]):
        rw, rh = uv_size(box)
        spot = next(((x, y) for y in range(TH - rh + 1) for x in range(TW - rw + 1) if free(x, y, rw, rh)), None)
        if spot is None:
            raise SystemExit('texture full while packing ' + box.part)
        box.u, box.v = spot
        for yy in range(spot[1], spot[1] + rh):
            for xx in range(spot[0], spot[0] + rw):
                used[yy][xx] = True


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
    hidden = model.hidden(0, 0)  # Other hair styles and beards start hidden; show them in the outliner.
    for bone in bones:
        p = pivots[bone.name]
        origin = [-p[0], 24 - p[1], p[2]]
        rx, ry, rz = (math.degrees(a) for a in bone.rotation)
        groups[bone.name] = {'name': bone.name, 'origin': origin, 'rotation': [-rx, -ry, rz], 'color': 0,
                             'uuid': str(uuid.uuid5(uuid.NAMESPACE_URL, model.key + bone.name)), 'export': True,
                             'mirror_uv': False, 'isOpen': False, 'locked': False, 'visibility': bone.name not in hidden, 'autouv': 0,
                             'children': []}
        for i, box in enumerate(bone.boxes):
            jx0, jy0, jz0 = p[0] + box.x, p[1] + box.y, p[2] + box.z
            jx1, jy1, jz1 = jx0 + box.w, jy0 + box.h, jz0 + box.d
            element_uuid = str(uuid.uuid5(uuid.NAMESPACE_URL, model.key + bone.name + str(i)))
            elements.append({'name': box.part, 'box_uv': True, 'rescale': False, 'locked': False, 'render_order': 'default',
                             'allow_mirror_modeling': True, 'from': [-jx1, 24 - jy1, jz0], 'to': [-jx0, 24 - jy0, jz1],
                             'autouv': 0, 'color': 0, 'inflate': box.inflate, 'visibility': bone.name not in hidden, 'origin': origin, 'uv_offset': [box.u, box.v],
                             'faces': {}, 'type': 'cube', 'uuid': element_uuid})
            groups[bone.name]['children'].append(element_uuid)
    outliner = []
    for bone in bones:
        (groups[bone.parent]['children'] if bone.parent else outliner).append(groups[bone.name])
    textures = []
    for n, skin in enumerate(skins):
        buf = io.BytesIO()
        skin.save(buf, 'PNG')
        textures.append({'path': '', 'name': '%s_%d.png' % (model.key, n), 'folder': 'entity/race', 'namespace': 'medievalrpg',
                         'id': str(n), 'width': TW, 'height': TH, 'uv_width': TW, 'uv_height': TH, 'particle': False,
                         'render_mode': 'default', 'render_sides': 'auto', 'visible': True, 'internal': True, 'saved': True,
                         'uuid': str(uuid.uuid5(uuid.NAMESPACE_URL, model.key + 'tex' + str(n))),
                         'source': 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()})
    return {'meta': {'format_version': '5.0', 'model_format': 'modded_entity', 'box_uv': True}, 'name': model.key,
            'model_identifier': model.key, 'modded_entity_entity_class': 'Villager', 'modded_entity_version': '1.17',
            'visible_box': [1, 2, 0], 'variable_placeholders': '', 'variable_placeholder_buttons': [], 'timeline_setups': [],
            'unhandled_root_fields': {}, 'resolution': {'width': TW, 'height': TH}, 'elements': elements,
            'outliner': outliner, 'textures': textures}


# =====================================================================================================================
# Java layer definitions.


def jnum(value):
    text = ('%.4f' % value).rstrip('0').rstrip('.')
    return ('0' if text in ('-0', '') else text) + 'F'


def java(models):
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
    w(' * sit in the hand.')
    w(' */')
    w('public final class RaceModelLayers {')
    w('    private RaceModelLayers() {}')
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
    w('    /** Number of hair styles and of beards (one, clean-shaven, when there are none) of each model. */')
    w('    public static final Map<String, int[]> CHOICES = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", new int[]{%d, %d})' % (m.key, len(m.styles), len(m.beards)) for m in models) + ');')
    w('')
    w('    /** Bones under the head that belong to one hair style (s<n>_...) or beard (b<n>_...). */')
    w('    public static final Map<String, String[]> OPTIONAL_PARTS = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", new String[]{%s})' % (
        m.key, ', '.join('"%s"' % n for group in m.styles + m.beards for n in group)) for m in models) + ');')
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
        w('        return LayerDefinition.create(mesh, %d, %d);' % (TW, TH))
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


def render(model, skin, yaw, scale=9, pitch=-10, hidden=()):
    """The model seen from the front turned {yaw} degrees; screen x is model +x, screen y is model +y."""
    links = chains(model.bones)
    tex = skin.load()
    size_w, size_h = 34 * scale, 40 * scale
    img = Image.new('RGBA', (size_w, size_h), (232, 224, 206, 255))
    out = img.load()
    depth = [[1e9] * size_w for _ in range(size_h)]
    light = (-0.35, -0.75, -0.55)
    norm = math.sqrt(sum(c * c for c in light))
    light = tuple(c / norm for c in light)

    def view(p):
        x, y, z = rot(p, 0, math.radians(yaw), 0)
        x, y, z = rot((x, y, z), math.radians(pitch), 0, 0)
        return x, y, z

    for bone in model.bones:
        if bone.name in hidden:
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
                # Faces whose outward normal points at the viewer (towards -z) are lit by how they face the light.
                facing = -n[2]
                bright = 0.78 + 0.3 * max(0.0, n[0] * light[0] + n[1] * light[1] + n[2] * light[2])
                if facing < 0:
                    bright *= 0.55  # the inside of a layer, seen through its holes
                u0, v0, fw, fh = uvs[name]
                sx = lambda p: size_w / 2 + p[0] * scale
                sy = lambda p: size_h - 4 * scale - (24 - p[1]) * scale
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


# =====================================================================================================================


def build(race, sex):
    s, paint = BUILDERS[race](sex)
    model = Model('%s_%s' % (race, sex), s['bones'], paint, s['arm'][1], s['styles'], s['beards'])
    names = [b.name for b in model.bones]
    assert len(names) == len(set(names)), (model.key, sorted(n for n in names if names.count(n) > 1))
    assert len(model.styles) == 3, (model.key, len(model.styles))
    missing = {box.part for bone in model.bones for box in bone.boxes} - set(paint)
    assert not missing, (model.key, missing)
    return model


def main(only=None):
    os.makedirs(os.path.join(ART, 'previews'), exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    models = []
    for race in BUILDERS:
        if only and race not in only:
            models.extend(build(race, sex) for sex in ('male', 'female'))
            for m in models[-2:]:
                pack(m.bones)
            continue
        views = (0, 35, 90, 180)
        rows = []
        for sex in ('male', 'female'):
            model = build(race, sex)
            pack(model.bones)
            default = DEFAULT_LOOKS[race][sex]
            base, mask = paint(model, look_palette(race, sex, default), zlib.crc32(model.key.encode()) & 0xffff, custom_keys(race))
            base.save(os.path.join(TEXTURES, model.key + '_base.png'))
            mask.save(os.path.join(TEXTURES, model.key + '_mask.png'))
            # Three looks: each hair style and beard, with other colours.
            looks = [tuple(v + n * (k + 1) for k, v in enumerate(default)) for n in range(3)]
            skins = [compose(base, mask, race, look) for look in looks]
            with open(os.path.join(ART, model.key + '.bbmodel'), 'w') as f:
                json.dump(bbmodel(model, skins), f, indent=1)
            for n, skin in enumerate(skins):
                hidden = model.hidden(n, n)
                rows.append([render(model, skin, yaw, hidden=hidden) for yaw in views])
            models.append(model)
        tile_w, tile_h = rows[0][0].size
        sheet = Image.new('RGBA', (tile_w * len(views), tile_h * len(rows)), (232, 224, 206, 255))
        for r, row in enumerate(rows):
            for c, tile in enumerate(row):
                sheet.paste(tile, (c * tile_w, r * tile_h))
        sheet.save(os.path.join(ART, 'previews', race + '.png'))
    os.makedirs(os.path.dirname(JAVA), exist_ok=True)
    with open(JAVA, 'w') as f:
        f.write(java(models))
    print('wrote', len(models), 'models')


if __name__ == '__main__':
    import sys
    main(set(sys.argv[1:]) or None)
