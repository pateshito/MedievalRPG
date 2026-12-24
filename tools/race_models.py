"""Low-poly models of the nine races, for villagers and players, man and woman, with every look a player can choose,
and of the trolls of the evil strongholds, which nobody can play.

Each model is boxes on the bones of a humanoid (head, body, arms, legs) plus pieces hung on them: ears, noses, tusks,
tails, and every optional piece of the look as a group of bones the game shows or hides:

  style      hair styles: a fitted hair layer plus long hair, braids, buns, crests...
  beard      beards and moustaches, with an empty choice for a clean shave
  nose       noses (the beastfolk's muzzles)
  ears       ears
  accessory  earrings, headband, eye patch, circlet, necklace, scarf, horns...
  outfit     clothes: everyday clothes (villagers) and one outfit per class. Each outfit follows the same elbows
             and knees. The palms, fingers and thumbs are shared across all the outfits. The gnomes only have two,
             everyday clothes and the engineer's, which nobody else wears. The special classes dress only the races
             that can take them (SPECIALS); their pieces have a place of their own in the texture, after everything
             else, so adding or changing one leaves every other pixel alone.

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
TW = 256  # texture width; the height grows from 256 when a model needs it
HAIR_INFLATE = 0.5
LAYER_INFLATE = 0.25  # clothes over the body, arms and legs

# The optional groups, in the order the game numbers them, and the letter their bones' names start with.
CATEGORIES = ('style', 'beard', 'nose', 'ears', 'accessory', 'outfit', 'breed')
PREFIX = dict(style='s', beard='b', nose='n', ears='e', accessory='a', outfit='o', breed='k')
# Outfit 0 is the race's everyday clothes; then one per class, in the catalogue's order.
CLASSES = ('warrior', 'knight', 'archer', 'ranger', 'assassin', 'mage', 'sorcerer', 'paladin', 'cleric', 'druid')
# The class of the gnomes. The game numbers it after the others; a model without it keeps its everyday clothes.
ENGINEER = 'engineer'
# The special classes and the races that can take them. The game numbers them after the engineer.
SPECIALS = {
    'necromancer': ('undead', 'demon', 'dark_elf'), 'plague_alchemist': ('ratman', 'goblin'), 'beast_master': ('beastfolk', 'lizardman'),
    'colossus': ('giant', 'troll'), 'rune_guardian': ('dwarf',), 'moon_dancer': ('elf', 'dark_elf'), 'totem_shaman': ('orc',),
    'monster_hunter': ('human',),
}


def specials(race):
    return tuple(job for job, races in SPECIALS.items() if race in races)


def outfit_names(race):
    return ('commoner', ENGINEER) if race == 'gnome' else ('commoner',) + CLASSES + specials(race)

# =====================================================================================================================
# Geometry. Minecraft model space: pixels, y down, the model faces -z. The neck is at y = neck, the feet at y = 24.


class Box:
    """A box relative to its bone's pivot, painted as {part}: a key into the model's paint specs."""

    def __init__(self, x, y, z, w, h, d, part, inflate=0.0):
        assert all(float(v).is_integer() for v in (w, h, d)), (part, w, h, d)
        self.x, self.y, self.z, self.w, self.h, self.d = x, y, z, int(w), int(h), int(d)
        self.part, self.inflate = part, inflate
        self.u = self.v = 0


def detailed_box(x, y, z, w, h, d, part, extra):
    """Give each side more UV space, then inset all six planes equally. Same bounds, one vanilla box,
    identical in Blockbench, the software renderer and Minecraft (CubeDeformation)."""
    inset = extra / 2
    return Box(x - inset, y - inset, z - inset, w + extra, h + extra, d + extra, part, -inset)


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
        if look.get('outfit', 0) % self.count('outfit'):
            # Mirrors ModelPart.skipDraw in RaceModel: the children keep their animation pivots.
            every.update(('body', 'right_arm', 'left_arm', 'right_leg', 'left_leg'))
        return (every - shown) | self.covered_parts(look.get('outfit', 0) % self.count('outfit'))

    def covered_parts(self, outfit):
        """Mirror the hood and hat rules of RaceModel.setLook without changing appearance choices."""
        # A lowered hood on the shoulders (e.g. the everyday elven cloak) leaves the hair visible.
        names = set(self.groups['outfit'][outfit])
        pieces = [bone.name for bone in self.bones if bone.parent == 'head' and bone.name in names]
        hood = any(n.endswith('_hood') for n in pieces)
        if not hood and not any(n.endswith('_hat') for n in pieces):
            return set()
        hair = ('mohawk', 'topknot', 'bun', 'ponytail')
        extras = ('headband', 'feather', 'circlet', 'horn')
        hidden = {n for style in self.groups['style'] for n in style if hood or any(k in n for k in hair)}
        hidden.update(n for accessory in self.groups['accessory'] for n in accessory if any(k in n for k in extras))
        crests = ('_mane_', '_crest') if hood else ('_mane_top', '_mane_crown', '_crest')
        hidden.update(n for breed in self.groups['breed'] for n in breed if any(k in n for k in crests) and not n.endswith('_chin'))
        return hidden

    def count(self, category):
        return max(1, len(self.groups[category]))


def deg(*angles):
    return tuple(math.radians(a) for a in angles)


def humanoid(head, body, arm, leg, *, reach=0, drop=0, stance=None):
    """head, body, arm, leg: (w, h, d); head, body and leg heights add up to 32, the height of a player model. The
    arms follow the vanilla layout (pivot a pixel outside the shoulder, the box a pixel past it) so held items and the
    first-person arm sit where Minecraft expects them. Reach and drop set the resting head position in pixels,
    while stance is the distance from the centre line to either hip."""
    hw, hh, hd = head
    bw, bh, bd = body
    aw, ah, ad = arm
    lw, lh, ld = leg
    assert hh + bh + lh == 32, (head, body, leg)
    neck = 24 - lh - bh
    leg_x = stance if stance is not None else min(bw / 2 - lw / 2, lw / 2 + 0.5)
    return dict(neck=neck, head=head, body=body, arm=arm, leg=leg, groups={c: [] for c in CATEGORIES}, bones=[
        Bone('head', (0, neck + drop, -reach), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, 'head')]),
        Bone('hat', (0, neck + drop, -reach), []),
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


def toe(s, paint, material, part, *, layer=False):
    """Extend the foot beyond the shin, on the same leg or trouser bone that owns it."""
    w, h, d = s['leg']
    rise = 3 if w >= 5 or material == 'paw' else 2
    depth = 3 if material == 'paw' or w >= 5 else 2
    if material == 'paw':
        paint[part] = Spec(bands=['F', 'O', 'O'], front=[row[:w] for row in ('FoFo', 'ofOf', 'nOnO')], top='F', bottom='O')
    elif material == 'bare':
        paint[part] = Spec(bands=['s', 'S'], front=grid('ssS', 'nSn') if w < 5 else grid('sssss', 'SsSsS', 'nSnSn'), top='s', bottom='S')
    else:
        rim, face, sole = {'plate': ('i', 'M', 'N'), 'fur': ('f', 'F', 'O'), 'hide': ('L', 'K', 'V'),
                            'hoof': ('~', '*', 'k')}[material]
        paint[part] = Spec(bands=[face] * (rise - 1) + [sole], top=[rim * w] + [face * w] * (depth - 1),
                           bottom=sole)
    for side, _ in SIDES:
        name = 'pants_' + side if layer else side + '_leg'
        leg = next(b for b in reversed(s['bones']) if b.name == name)
        leg.boxes.append(Box(-w / 2, h - rise, -d / 2 - depth + 0.4, w, rise, depth, part, 0.22 if layer else 0))


def arm_guards(s, paint, bands, start, *, grow=1, top=None, name='guard', part='guard'):
    """Raised sleeves and vambraces follow the arms, including in first person."""
    aw, _, ad = s['arm']
    w, d = aw + grow, ad + grow
    paint[part] = Spec(bands=bands, top=top or bands[0], bottom=bands[-1])
    for side, sign in SIDES:
        x = arm_centre(s, side) + sign * (grow / 2 - 0.15)
        add(s, Bone(name + '_' + side, (x, start - 2, 0),
                    [Box(-w / 2, 0, -d / 2, w, len(bands), d, part)], parent=side + '_arm'))


def bell_hem(s, paint, part, height):
    """Split a long skirt into a fitted upper panel and a flared lower bell, keeping the artwork aligned."""
    skirt_bone = next(b for b in s['bones'] if b.name == 'skirt')
    box, cloth = skirt_bone.boxes[0], paint[part]
    cut = box.h - height
    panels = {}
    for name, _, _, w, h in faces_of(box):
        if name in ('top', 'bottom'):
            continue
        rows = cloth.face(name, w, h)
        panels[name] = [row[0] + row + row[-1] for row in rows[cut:]]
        setattr(cloth, name, rows[:cut])
    box.h = cut
    hem = part + '_hem'
    paint[hem] = Spec(**panels, top=cloth.bands[cut], bottom=cloth.bottom)
    skirt_bone.boxes.append(Box(box.x - 1, cut, box.z - 1, box.w + 2, height, box.d + 2, hem))


def muzzle(s, w, h, d, row, part='muzzle'):
    hw, hh, hd = s['head']
    add(s, Bone('muzzle', (0, -hh + row, -hd / 2), [Box(-w / 2, 0, -d, w, h, d, part),
                                                     Box(-1, -0.45, -d - 0.65, 2, 1, 1, 'snout')], parent='head'))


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
                    deg(11, 0, sign * 17), 'head'))


def tail(s, base, tip):
    """A bent brush that curves out to the side, with a pale tip."""
    bw, bh, bd = s['body']
    add(s, Bone('tail', (0, bh - 2, bd / 2 - 0.4), [Box(-1.5, -1.5, 0, 3, 3, base, 'tail')],
                deg(-26, 37, 0), 'body'))
    add(s, Bone('brush', (0, 0, base - 0.6), [Box(-2, -2, 0, 4, 4, tip, 'tail_tip'),
                                               Box(-1, -1, tip, 2, 2, 2, 'tail_end')], deg(52, 12, 0), 'tail'))


# =====================================================================================================================
# Painting. A part's paint spec maps each face to a grid of tokens (strings, one per row, as seen from outside) or a
# list of row tokens ('bands'). Tokens name palette colours; '.' is transparent.

TOKENS = {
    # token: (palette key, brightness, texture)
    # Material highlights, creases and seams. Cloth and hair use the same tint channels as the base.
    # Extra shades use existing tint channels, including the iris and the skin-dependent lip colour.
    '1': ('eye', 0.45, 'flat'), '2': ('eye', 1.42, 'flat'), '3': ('lip', 1.16, 'flat'),
    '4': ('blush', 1.08, 'flat'), '5': ('lip', 0.84, 'flat'),
    # Portrait features: lash line, lip shadows, brow ink, cheek contour and war paint.
    '6': ('hair', 0.40, 'flat'), '7': ('lip', 0.64, 'flat'), '8': ('lip', 0.37, 'flat'),
    '9': ('hair', 0.52, 'flat'), '@': ('sclera', 1.24, 'flat'),
    ':': ('skin', 0.94, 'flat'), ';': ('skin', 1.055, 'flat'),
    '+': ('paint', 1.32, 'flat'), '-': ('paint', 0.68, 'flat'),
    'J': ('wool', 1.12, 'cloth'), 'I': ('wool', 0.78, 'cloth'),
    'v': ('leather', 1.45, 'leather'), 'V': ('leather', 0.45, 'leather'),
    'i': ('metal', 1.32, 'metal'), 'z': ('metal', 0.44, 'metal'),
    'w': ('gold', 1.26, 'metal'), 'U': ('gold', 0.60, 'metal'), 'a': ('apron', 0.74, 'cloth'),
    'Y': ('cloth', 1.18, 'cloth'), 'x': ('cloth', 0.54, 'cloth'), 'Z': ('cloth2', 1.18, 'cloth'),
    's': ('skin', 1.0, 'skin'), 'S': ('skin', 0.86, 'skin'), 'X': ('skin', 0.66, 'skin'), 'r': ('blush', 1.0, 'skin'),
    'l': ('lip', 1.0, 'skin'), 'm': ('skin', 0.58, 'flat'),
    '!': ('hair', 1.48, 'hair'),
    'H': ('hair', 1.0, 'hair'), 'h': ('hair', 0.78, 'hair'), 'b': ('hair', 0.62, 'flat'), 'y': ('hair', 1.18, 'hair'),
    'W': ('sclera', 1.0, 'flat'), 'E': ('eye', 1.0, 'flat'), 'e': ('eye', 0.7, 'flat'), 'P': ('pupil', 1.0, 'flat'),
    'G': ('eye', 1.1, 'flat'), 'k': ('ink', 1.0, 'flat'), 't': ('tooth', 1.0, 'flat'), 'B': ('bone', 1.0, 'flat'),
    'C': ('cloth', 1.0, 'cloth'), 'c': ('cloth', 0.78, 'cloth'), 'D': ('cloth2', 1.0, 'cloth'), 'd': ('cloth2', 0.78, 'cloth'),
    'T': ('trim', 1.0, 'cloth'), 'u': ('trim', 0.75, 'cloth'), 'A': ('apron', 1.0, 'cloth'),
    'L': ('leather', 1.0, 'leather'), 'K': ('leather', 0.68, 'leather'), 'R': ('rope', 1.0, 'cloth'),
    'M': ('metal', 1.0, 'metal'), 'N': ('metal', 0.7, 'metal'), 'g': ('gold', 1.0, 'metal'), 'j': ('gem', 1.0, 'flat'),
    'F': ('fur', 1.0, 'fur'), 'f': ('fur_light', 1.0, 'fur'), 'O': ('fur', 0.7, 'fur'), 'o': ('fur_light', 0.82, 'fur'),
    'p': ('paint', 1.0, 'flat'), 'Q': ('cloak', 1.0, 'cloth'), 'q': ('cloak', 0.75, 'cloth'), 'n': ('nail', 1.0, 'flat'),
    # Bare pink flesh, old bone in shadow, and horn.
    '&': ('flesh', 1.0, 'skin'), '%': ('flesh', 0.76, 'skin'), '#': ('bone', 0.70, 'flat'),
    '^': ('horn', 1.0, 'flat'), '~': ('horn', 0.68, 'flat'), '*': ('horn', 0.42, 'flat'),
    # The special classes: ghost light, toxin, rune light, embers, moon silver, turquoise, carved wood, stone and pelt.
    '(': ('ghost', 1.16, 'flat'), ')': ('ghost', 0.62, 'flat'),
    '[': ('toxin', 1.0, 'flat'), ']': ('toxin', 0.56, 'flat'), '$': ('toxin', 1.38, 'flat'),
    '=': ('rune', 1.0, 'flat'), '_': ('rune', 0.50, 'flat'),
    '?': ('ember', 1.0, 'metal'), ',': ('ember', 0.60, 'metal'),
    '<': ('silver', 1.0, 'metal'), '>': ('silver', 0.66, 'metal'),
    '{': ('turquoise', 1.0, 'flat'), '}': ('turquoise', 0.60, 'flat'),
    '|': ('wood', 1.24, 'leather'), '/': ('wood', 1.0, 'leather'), '0': ('wood', 0.62, 'leather'),
    'ς': ('stone', 1.24, 'leather'), 'σ': ('stone', 1.0, 'leather'), 'Σ': ('stone', 0.64, 'leather'),
    # Bare light skin, for the frogs.
    'φ': ('fur_light', 1.0, 'skin'), 'Φ': ('fur_light', 0.82, 'skin'),
    'ρ': ('pelt', 1.24, 'fur'), 'π': ('pelt', 1.0, 'fur'), 'Π': ('pelt', 0.64, 'fur'),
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
    painted = set()
    special = False
    for bone in sorted(model.bones, key=is_special):
        if is_special(bone) and not special:
            special, rng = True, random.Random(seed + 1)
        for b, box in enumerate(bone.boxes):
            if (box.u, box.v) in painted:
                continue
            painted.add((box.u, box.v))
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


HAIR_STYLES = ('short', 'buzz', 'bald', 'crown', 'long', 'shoulder', 'ponytail', 'high_ponytail', 'pigtails', 'braids',
               'back_braid', 'bun', 'high_bun', 'mohawk', 'fringe', 'curly', 'dreads', 'warrior_knot', 'swept')

# Patterns are drawn at ten texels wide. Keep both temples when fitting a wider forehead.
# Each cut has an outline, not just a different colour on the same straight hairline.
HAIRLINES = {
    'short':         ('hHyHHbyHHh', 'yHHbhHyhhH', 'Hbh.b...bh', 'b........b'),
    'buzz':          ('hHHyhhHyyh', 'bh......hb'),
    'crown':         (),
    'long':          ('hHyybbHyHh', 'HyHh..hHyH', 'yH......Hy', 'H........H'),
    'shoulder':      ('hHyHHhbHyh', 'yHHHhh.hyH', 'HHhb....Hy', 'Hb.......H'),
    'ponytail':      ('hHHyyyHHHh', 'HyHh..hHyH', 'hb......bh'),
    'high_ponytail': ('HyHHhhHHyH', 'hHh....hHh', 'b........b'),
    'pigtails':      ('hHyHbbHHyh', 'yHHhbbhHHy', 'HbhHhhHhbH', 'b..b..b..b'),
    'braids':        ('hHyHHHHyHh', 'yHHh..hHHy', 'Hh......hH', 'b........b'),
    'back_braid':    ('hyHHhhHHyh', 'HHh....hHH', 'hb......bh'),
    'bun':           ('yHHHhbhHyH', 'Hhh...bhHy', 'hb......hH'),
    'high_bun':      ('hHyybbyyHh', 'Hhh....hhH', 'b........b'),
    'mohawk':        ('...hHyH...', '....hh....'),
    'fringe':        ('HyHhHyHhHH', 'y!Hy!HHy!H', 'hHHHhHHhHh', 'Hbhbbhb.bH'),
    'curly':         ('yhbHyhHbyh', 'HyyhHbhyHH', 'bhHy.hhHbH', 'b.h....b.b'),
    'dreads':        ('yhHbyhHbyh', 'HhHyhhHhHH', 'b.Hb.hb..h'),
    'warrior_knot':  ('bhHHyyHHhb', '..hhHHhh..'),
    'swept':         ('hHyHHHhbHy', 'yHHHhh..hH', 'HHhb.....b', 'bb........'),
}

# Highlight, body and shade of the bindings used at the nape and in the beard.
BINDINGS = {
    'human': 'wgU', 'elf': 'wgU', 'dark_elf': 'ijN', 'dwarf': 'wgU',
    'giant': 'BgU', 'goblin': 'BRK', 'orc': 'tBa', 'beastfolk': 'TuK', 'gnome': 'wgU',
}


def hair_cap(s, cut, race):
    w, h, d = (n + 2 for n in s['head'])
    fringe = HAIRLINES[cut]
    short = cut in ('buzz', 'mohawk', 'warrior_knot')
    parted = cut in ('long', 'braids', 'pigtails', 'high_bun')
    pulled = cut in ('bun', 'high_bun', 'ponytail', 'high_ponytail', 'back_braid', 'warrior_knot')
    curls = cut == 'curly'
    crown = cut == 'crown'
    close = race in ('goblin', 'beastfolk')
    frame = {'braids': h - 3, 'shoulder': h - 2, 'long': h - 1, 'fringe': h - 2, 'curly': h - 2,
             'back_braid': h - 3, 'dreads': 4, 'bun': 4, 'swept': 4, 'short': 3}.get(cut, 2)
    nape = h - (3 if short else 1 if pulled or cut in ('short', 'crown', 'swept', 'pigtails') else 0)
    wave = ('hHyhHb', 'y!HbhH', 'HHbyyh', 'bhyHHb', 'HhHbhH')

    def panel(width, height, pixel):
        return [''.join(pixel(x, y) for x in range(width)) for y in range(height)]

    def front(i, y):
        edge = min(i, w - i - 1)
        if y < len(fringe) and (not close or y < 3 or not edge):
            return fringe[y][round(i * 9 / (w - 1))]
        if not edge and y < frame and not crown:
            return 'hHyHhb'[min(5, y - 1)]
        return '.'

    def side(i, y):
        if crown:
            return 'hyHHhb'[(i + y // 3) % 6] if 3 <= y < nape and i < d - 2 else '.'
        if y >= max(2 if short else 3, nape - max(0, i - 1), frame if i == d - 1 else 0):
            return '.'
        if short:
            return 'bhh9bhbH'[(i + y % 2) % 8]
        if curls:
            return wave[y % 4][(i + 3) % 6]
        if pulled or cut == 'swept':
            return 'hHyyHhbHh9'[(2 * y + i + (3 if cut == 'swept' else 0)) % 10]
        if cut == 'braids' and 1 <= y <= 2:
            return ('Hybh' if y == 1 else 'bhHy')[i % 4]
        return wave[min(y, 4)][(i + y // 4) % 6]

    def back(i, y):
        edge = min(i, w - i - 1)
        if (crown and y < 3) or y >= nape - (edge == 0 or (edge == 2 and not pulled)):
            return '.'
        if cut == 'mohawk' and abs(i - (w - 1) / 2) < 1.5:
            return 'HhyHh'[y % 5]
        if short:
            return 'hbhhHb9h'[(i + y % 2) % 8]
        if pulled or cut in ('braids', 'pigtails'):
            # Paired diagonals meet at the clasp. Reverse them for the two side braids.
            step = edge if cut in ('braids', 'pigtails') else -edge
            return 'byHHh9hHHh'[(y + step + 2) % 10]
        if curls:
            return wave[y % 4][(i + 3 * (y // 4)) % 6]
        return wave[min(y, 4)][(i + (y // 3 if cut == 'swept' else 0)) % 6]

    def top(i, y):
        if crown:
            return '.'
        if cut == 'mohawk' and abs(i - (w - 1) / 2) > 1.5:
            return '9bhhb'[(i + y * 2) % 5]
        if curls or cut == 'buzz':
            return wave[y % 4][i % 6] if curls else 'hbhHh'[(i + y * 2) % 5]
        if parted or pulled:
            return 'bhHyHHh9'[(min(i, w - 1 - i) + y // 2) % 8]
        return 'hHyHbHhyH'[(i + y // 2) % 9]

    return Spec(front=panel(w, h, front), side=panel(d, h, side), back=panel(w, h, back),
                top=panel(w, d, top), bottom='.')


def plait(length, metal, reverse=False, double=False):
    """Alternating crossings and a shaded cuff. Four texels across on a two-unit braid."""
    a, b, c = metal
    crossing = grid('!H96', 'hy!h', '69H!', 'h!yh')
    rows = [crossing[i % 4] for i in range(length)]
    for end in ([length // 2 - 1, length - 3] if double else [length - 3]):
        rows[end - 1:end + 1] = [b + a + b + c, c + b + b + c]
    rows[-2:] = ['hHyh', 'bhHb']
    if reverse:
        rows = [r[::-1] for r in rows]
    return Spec(front=rows, side=[r[::-1] for r in rows], back=rows, top='H', bottom='9')


def hair_library(s, paint, race):
    w, h, d = s['head']
    half, z = w / 2, d / 2
    long = s['body'][1] - 1
    mid = max(5, s['body'][1] // 2)
    shine, metal, shade = BINDINGS[race]
    elven = race in ('elf', 'dark_elf')
    high = race in ('beastfolk', 'goblin')
    # Keep slim temple pieces in front of the ears. Leave space for tusks, muzzles and cheek fur.
    temple = half + (0.55 if race in ('orc', 'beastfolk') else 0.18)

    def cut_parts(cut):
        if cut == 'bald':
            return
        prefix = 's%d_' % HAIR_STYLES.index(cut)

        def piece(name, pivot, boxes, pitch=0, roll=0):
            add(s, Bone(name, pivot, boxes, deg(pitch, 0, roll), 'head'))

        def block(name, x, y, depth, width, height, thick, spec, extra=0):
            paint[prefix + name] = spec
            return detailed_box(x, y, depth, width, height, thick, prefix + name, extra)

        grow = {'buzz': .13, 'crown': .24, 'curly': .75, 'warrior_knot': .2, 'mohawk': .19}.get(cut, .43)
        paint[prefix + 'cap'] = hair_cap(s, cut, race)
        shell = [Box(-half - 1, -h - 1, -z - 1, w + 2, h + 2, d + 2, prefix + 'cap', grow - 1)]
        piece('hair', (0, 0, 0), shell)
        if cut in ('buzz', 'crown'):
            return

        if cut in ('short', 'swept', 'fringe', 'ponytail'):
            # Different part, fall and volume even on characters wearing the same hair colour.
            x, y, tilt, width = {'short': (-.7, .21, -11, 4), 'swept': (-.8, .17, -17, 6),
                                 'fringe': (.3, .7, 5, 5), 'ponytail': (1.65, .45, 18, 3)}[cut]
            y -= .43 if high else 0
            rows = grid('hHyHhyHH', 'y!HHy!Hh', 'HhbhHhbh') if cut == 'fringe' else grid('bhHyHHhh', 'Hy!HHhhb', 'hHHhbb99')
            front = [r[:width + 1] for r in rows]
            piece('bangs', (x, -h + y, -z + .3),
                  [block('wave', -width / 2, -.6, -1.35, width, 2, 2,
                         Spec(front=front, bands=['H', 'y', 'h'], top='H', bottom='b'), 1)], roll=tilt)
            if cut != 'fringe':
                shell.append(block('lift', x - 1.55, -h - (1.32 if cut == 'swept' else .95), -z - .23, 3, 2, 4,
                                   Spec(front=grid('hyH', 'HHb'), top=grid('hHh', 'HHh', 'yHH', 'HyH'),
                                        bands=['H', 'h'], bottom='h')))

        if cut in ('long', 'shoulder', 'back_braid', 'braids', 'bun', 'fringe'):
            for side, sign in SIDES:
                length = {'long': h + 2, 'shoulder': h, 'braids': 4, 'back_braid': h - 2,
                          'bun': h - 3, 'fringe': h - 2}[cut] - (sign > 0 and cut in ('long', 'shoulder', 'bun'))
                row = ['hH', 'Hy', 'y!', 'Hy', 'hH', 'bh', 'hH', 'Hy', 'HH', 'Hh', 'hb', 'b9'][:length + 1]
                if cut == 'braids' or elven:
                    row[-2] = shine + metal
                row[-1] = 'bh'
                if sign > 0:
                    row = [r[::-1] for r in row]
                piece('temple_' + side, (sign * temple, -h + 1, -z + .2),
                      [block(side, -.5, 0, -1, 1, length, 2, Spec(front=row, bands=[r[0] for r in row], top='H', bottom='b'), 1)],
                      pitch=-6 if cut == 'long' else 3, roll=-sign * (6 if cut == 'shoulder' else 2))

        if cut in ('long', 'shoulder', 'curly'):
            length = {'long': long, 'shoulder': mid + 1, 'curly': mid}[cut]
            def fall(width, height, offset):
                weave = (('yhHbHH', 'Hby!Hh', 'hHhyhb', 'HHbhyH', 'by!HHb') if cut == 'curly' else
                         ('hHyHbH', 'Hy!HbH', 'hHyHbh', 'bhHHby', 'bhHhhH'))
                return [''.join(weave[(j + offset + i // 3) % 5][(i + (j // 3 if cut == 'curly' else 0)) % 6]
                                for i in range(width)) for j in range(height)]
            cascade = [block('mantle', -half, -.5, -.4, w, length, 2,
                             Spec(back=fall(w + 3, length + 3, 0), front=fall(w + 3, length + 3, 3),
                                  side=fall(5, length + 3, 1), top='H', bottom='b'), 3)]
            if cut == 'long':
                cascade.append(block('ends', 1 - half, length - 2.4, -.2, w - 2, 4, 1,
                                     Spec(front=fall(w - 2, 4, 1), back=fall(w - 2, 4, 0),
                                          bands=['H', 'h', 'H', 'b'], bottom='9')))
            # Positive pitch follows the back away from the body.
            piece('hair_back', (0, -h + 3.5, z + grow), cascade, 6 if cut == 'long' else 9)
            if cut == 'curly':
                for side, sign in SIDES:
                    piece('curl_' + side, (sign * (half - .2), -h + 1.7, -z + .9),
                          [block(side, -1.5, -1.5, -2, 3, 3, 3,
                                 Spec(front=grid('hyH','ybh','HHb'), side=grid('Hhb','hyH','bHH'),
                                      bands=['H', 'y', 'b'], bottom='b'))], roll=sign * 18)
                shell.append(block('curl', -2, -h - 1.52, -z - .57, 4, 3, 4,
                                   Spec(front=grid('hHyh','HybH','hHhy'), bands=['H','y','h'], bottom='b')))

        elif cut in ('ponytail', 'high_ponytail', 'pigtails'):
            twin = cut == 'pigtails'
            tall = cut == 'high_ponytail'
            length = mid + 1 if twin else (mid + 4 if tall else long - 2)
            for side, sign in (SIDES if twin else [('back', 0)]):
                root = (sign * (half + .5), -h + 1.4, 2.1) if twin else (0, -h + (.3 if tall else 3.2), z + .45)
                cuff = Spec(bands=['H', metal, shade], back=['hyH', metal + shine + metal, shade * 3], bottom='b')
                locks = grid('hH','Hy','yH','Hh','hb','hH')
                hair = [locks[i % 6] for i in range(length)]
                piece('ponytail_' + side, root,
                      [block('tie', -1.5, -1.4, -1.4, 3, 3, 3, cuff),
                       block('tail', -1, 1.32, -.62, 2, length, 2,
                             Spec(front=hair, back=hair, side=hair, top='H', bottom='b'))],
                      pitch=24 if tall else 12, roll=-sign * 13)

        elif cut in ('braids', 'back_braid'):
            if cut == 'braids':
                for side, sign in SIDES:
                    piece('braid_' + side, (sign * temple, -h + 4.1, -z + .15),
                          [block('braid_' + side, -1, 0, -1, 2, long - 1, 2,
                                 plait(long + 1, BINDINGS[race], sign > 0, race == 'dwarf'), 2)], -12, -sign * 4)
            else:
                piece('braid', (0, -h + 2.6, z + .24),
                      [block('braid', -1, 0, 0, 2, long + 1, 2, plait(long + 3, BINDINGS[race], double=True), 2),
                       block('clasp', -1.5, -.6, -.2, 3, 2, 2, Spec(front='h', back=[metal + shine + metal, shade + 'j' + shade],
                             bands=[metal, shade], top='H'))], 9)

        elif cut in ('bun', 'high_bun', 'warrior_knot'):
            low = cut == 'bun'
            knot = cut == 'warrior_knot'
            curl = grid('hyHHh', 'yHbhH', 'HhHyh', 'hHyHb', 'bHhh9')
            piece('topknot' if knot else 'bun', (0, -h + 2.4, z + 1.12) if low else (0, -h - 1.55, 1),
                  [block('twist', -1.5, -1.5, -1.5, 3, 3, 3,
                         Spec(front=curl, back=curl[::-1], side=curl, top=curl, bottom='b'), 2),
                   block('pin', -2.5, .2 if low else .9, -.5, 5, 1, 1,
                         Spec(front=[shine + metal + 'j' + metal + shine], bands=[metal], bottom=shade))],
                  pitch=-23 if knot else 6, roll=9 if low else 0)
            if knot:
                piece('topknot_end', (0, -h - 1.6, 1.72),
                      [block('tip', -1, -.65, 0, 2, 2, 4, Spec(bands=['H', 'h'], side=grid('yHhb', 'hHhb')))], -22)

        elif cut == 'mohawk':
            ridge = grid('bHyHhy!H', 'hHyHyyHh', 'hhHbHHhb')
            piece('mohawk', (0, -h, 0), [
                block('crest', -1, -2.65, -z, 2, 3, d, Spec(side=[r[:d] for r in ridge], bands=['y','H','h'], bottom='b')),
                block('point', -1, -3.85, -z + .25, 2, 2, 4, Spec(bands=['y','H'], side=grid('Hy!y','hHyH'), top='y'))
            ], pitch=-9)

        elif cut == 'dreads':
            for i in range(7):
                lateral = i in (0, 6)
                x = (i - 3) * ((half + .48) / 3 if lateral else (half - .5) / 2)
                length = long - (3, 1, 2, 0, 2, 1, 3)[i]
                rows = (['h','H','y','H','h','H'] * 3)[:length]
                rows[2 + i % 3] = metal
                if not i % 2:
                    rows[-2] = shine
                piece('lock%d' % i, (x, -h + 2.1, -.6 if lateral else z + .29),
                      [block('cord%d' % i, -.5, 0, -.4, 1, length, 1, Spec(bands=rows, bottom='9'))],
                      pitch=-7 if lateral else 8 + i % 2 * 5, roll=-x * 1.25)

    for cut in HAIR_STYLES:
        group(s, 'style', lambda cut=cut: cut_parts(cut))


# Beards ---------------------------------------------------------------------------------------------------------------

BEARDS = ('none', 'stubble', 'moustache', 'goatee', 'moustache_goatee', 'chops', 'short', 'long', 'forked', 'braided', 'huge')


# Keep the original order of each menu, including the shorter orc list. New choices follow 'none'.
BEARD_OPTIONS = {
    'elf': ('none', 'stubble', 'moustache', 'goatee', 'moustache_goatee', 'short'),
    'dark_elf': ('none', 'stubble', 'goatee', 'moustache_goatee', 'short', 'braided'),
    'goblin': ('none', 'moustache', 'goatee', 'moustache_goatee', 'chops', 'forked'),
    'orc': ('none', 'moustache', 'goatee', 'moustache_goatee', 'short', 'long', 'braided'),
    'beastfolk': ('none', 'goatee', 'chops', 'short', 'long', 'braided'),
}


def beard_library(s, paint, face, race):
    w, h, d = s['head']
    orc, beast = race == 'orc', race == 'beastfolk'
    dwarf, goblin = race == 'dwarf', race == 'goblin'
    elven = race in ('elf', 'dark_elf')
    shine, metal, shade = BINDINGS[race]
    lip = face.mouth - h
    chin = -.35 if beast else -.78 if orc else lip + .83
    jaw = -d / 2 - (1.25 if orc else .9 if beast else 0)
    span = 6 if beast or elven else 7 if orc or goblin else w
    s['beard_names'] = list(BEARD_OPTIONS.get(race, BEARDS))

    def part(key, spec):
        key = 'beard_' + key
        paint[key] = spec
        return key

    def stubble(sides_only=False):
        # A shallow shell allows small gaps between hairs without spending UV space on the scalp.
        rows = (('b.....', 'Hh....', 'yH....', 'Hhb...', 'hHh...', 'bhyh..') if sides_only else
                ('h.....', '.b....', 'bh....', 'H.b...', 'hh.b..', 'bHhhbh'))
        front = sym(*(row + row[-1] * ((w + 4) // 2 - 6) for row in rows), w=w + 3)
        side = grid('....h', '...bh', '...hH', '..hbh', '.hhHb', 'hbhhb')
        p = part('cheeks' if sides_only else 'stubble', Spec(front=front, side=side, bottom='b'))
        add(s, Bone('stubble', (0, 0, 0), [Box(-w / 2 - 1.5, -4.5, -d / 2 - 1.5, w + 3, 6, 5, p, -1.4)],
                    parent='head'))

    def chops():
        for side, sign in SIDES:
            rows = grid('9bh', 'bhH', 'hHy', 'hy!', 'bHy', 'hHH', 'bhb')
            if sign > 0:
                rows = [r[::-1] for r in rows]
            p = part('chop_' + side, Spec(front=rows, side=grid('bbh','bhH','hHy','HH!','hHy','hHH','bhb'),
                                         bands=['b','h','H','y','H','h','b'], bottom='9'))
            add(s, Bone('chop_' + side, (sign * (w / 2 - .42), -3.4 if beast else -3.7, -d / 2 + .25),
                        [detailed_box(-1, 0, -1, 2, 6, 2, p, 1)], deg(-5, 0, sign * (-14 if beast else 4)), 'head'))

    def whiskers(full=False):
        # Two independently angled wings meet below the nose. On orcs they fit between the tusks.
        width = 2 if orc else 4 if dwarf or goblin else 3
        y = -2.86 if orc else lip - (.35 if full else .3)
        depth = -d / 2 - (1.65 if orc else 0)
        for side, sign in SIDES:
            rows = grid('hy!Hyh', 'HyHHHy', 'bHhhHh', '9bhhb9') if full else grid('hHy!yh', 'HyHHhb','bhhhb9')
            rows = [r[:width + 2] for r in rows]
            if sign < 0:
                rows = [r[::-1] for r in rows]
            p = part(('thick_' if full else 'wing_') + side, Spec(front=rows, bands=['y','H','b'], top='H', bottom='b'))
            x = -.08 if sign > 0 else .08 - width
            height = 2 if full else 1
            boxes = [detailed_box(x, -.58, -1.65 if full else -.9, width, height, height, p, 2)]
            if not full and not orc and not elven:
                tip = part('curl', Spec(bands=['y','H','b'], front=['yH','Hh','bb'], top='H', bottom='9'))
                boxes.append(detailed_box(sign * (width - .22) - .5, -1.25, -.8, 1, 2, 1, tip, 1))
            add(s, Bone('whisker_' + side, (sign * (.85 if full else .05), y, depth),
                        boxes, deg(0, 0, sign * (21 if full else 12)), 'head'))

    def goatee():
        length = 4 if elven or goblin else 3
        pattern = grid('bhHyh','hy!Hb','bHHhb','hHyhh','bhHhb')[:length + 1]
        if dwarf or goblin or orc:
            pattern[-1] = shade + metal + shine + metal + shade
        root = part('chin', Spec(front=pattern, bands=['h','H','y','H','h'], bottom='b'))
        point = part('point', Spec(front=grid('hHy','Hyh','bhb'), bands=['H','h','b']))
        add(s, Bone('goatee', (0, chin, jaw),
                    [detailed_box(-2, 0, -1.08, 4, length, 2, root, 1),
                     detailed_box(-1, length - .19, -.95, 2, 2, 2, point, 1)], deg(-10, 0, 0), 'head'))

    def full_beard(cut):
        fork = cut == 'forked'
        braid = cut == 'braided'
        large = cut in ('long', 'huge')
        if not (orc or beast or goblin):
            stubble(sides_only=True)
        if (large or fork or braid) and not (beast or orc or goblin):
            whiskers(full=True)
        # Hand-shaded locks converge towards the point. Metal rings follow the local trim.
        levels = {'short': (2, 1, 1), 'long': (3, 2, 2, 2), 'huge': (4, 3, 3, 2, 1),
                  'forked': (3,), 'braided': (2, 2)}[cut]
        texture = ('9bhh996', 'hHyhbhH', 'H!H9hy!', 'hyb9yHH', 'bb6hHhb', '9hH!H9h', 'b!yHbhH')
        y = 0
        boxes = []
        for i, height in enumerate(levels):
            width = max(2, span - 2 * max(0, i - (cut == 'huge')))
            extra = 3 if i == 0 else 2
            if large and i == len(levels) - 2 and not beast:
                rows = sym(shade + metal + shade + metal, metal + shine + metal + shine,
                           shade + metal + shade + 'j', '9' + shade + metal + shade, w=width + extra)
                spec = Spec(front=rows, bands=[shade, shine, metal, shade], bottom='9')
            else:
                rows = [mirror_fill(texture[(j + y) % len(texture)], width + extra) for j in range(height + extra)]
                bands = ['H','y','H','h','b'] if not i else ['H','h','b']
                spec = Spec(front=rows, bands=bands, top='h', bottom='9')
            p = part(cut + '_fall%d' % i, spec)
            thick = 3 if cut == 'huge' or (beast and not i) else 2
            boxes.append(detailed_box(-width / 2, y, .65 - thick, width, height, thick, p, extra))
            y += height
        add(s, Bone('beard', (0, chin, jaw), boxes, deg(-7, 0, 0), 'head'))
        if fork or braid:
            for side, sign in (SIDES if fork else [('centre', 0)]):
                length = 5 if goblin else 7 if fork else 8
                p = part('plait_' + side, plait(length + 2, BINDINGS[race], sign > 0, double=braid))
                add(s, Bone('braid_' + side, (sign * (span / 4), y - .23, -.4),
                            [detailed_box(-1, 0, -1, 2, length, 2, p, 2)], deg(-4, 0, -sign * 12), 'beard'))

    makers = {'none': (), 'stubble': (stubble,), 'moustache': (whiskers,), 'goatee': (goatee,),
              'moustache_goatee': (whiskers, goatee), 'chops': (chops,)}
    for cut in s['beard_names']:
        group(s, 'beard', *makers.get(cut, (lambda cut=cut: full_beard(cut),)))


def grooming(s, paint, face, race, female):
    hair_library(s, paint, race)
    if female:
        # One empty choice hides the selector and maps every saved beard index to 'none'.
        s['beard_names'] = ['none']
        group(s, 'beard')
    else:
        beard_library(s, paint, face, race)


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
    paint[part] = Spec(bands=['s'], side=['s' * length, 'S' + 'r' * (length - 2) + 's'] +
                       ['S' * length] * (height - 2), top='s', bottom='S')
    for side, sign in SIDES:
        x0 = 0 if sign > 0 else -1
        boxes = [Box(x0, -height + 1, -1, 1, height, length, part)]
        if length >= 4:
            paint[part + '_point'] = Spec(bands=['s'], bottom='S')
            boxes.append(Box(x0, -height + 1, length - 1, 1, 1, 2, part + '_point'))
        add(s, Bone('ear_' + side, (sign * hw / 2, -hh * 0.5 if row is None else -hh + row, 0),
                    boxes, deg(lift, sign * sweep, 0), 'head'))


def goblin_ears(s, paint, n, length, height, droop=-14, turn=-20):
    """Big goblin ears, standing out sideways (drooping by {droop} degrees)."""
    hw, hh, hd = s['head']
    part = 'e%d_ear' % n
    base = length - 2
    inner = 'S' + 'r' * (base - 2) + 'S'
    paint[part] = Spec(bands=['s'], front=['s' * base] + [inner] * (height - 2) + ['S' * base], top='s', bottom='S')
    paint[part + '_tip'] = Spec(bands=['s', 'S'], top='s', bottom='S')
    for side, sign in SIDES:
        boxes = [Box(0 if sign > 0 else -base, -height / 2, -1, base, height, 1, part),
                 Box(base if sign > 0 else -length - 1, -height / 2, -1, 3, height - 2, 1, part + '_tip')]
        add(s, Bone('ear_' + side, (sign * (hw / 2 - 0.3), -hh * 0.54, 0), boxes,
                    deg(0, sign * turn, sign * droop), 'head'))


def animal_ears(s, paint, n, kind):
    """Animal ears on top of the head: pointed (fox), round (bear), tall (wolf) or floppy (dog)."""
    hw, hh, hd = s['head']
    p = 'e%d_' % n
    paint[p + 'base'] = Spec(bands=['F'], front=grid('FrF', 'FrF', 'FrF')[:2] if kind != 'round' else grid('FrF', 'FFF'),
                             top='F', bottom='F')
    paint[p + 'mid'] = Spec(bands=['O', 'F', 'F'], top='O', bottom='F')
    paint[p + 'tip'] = Spec(bands=['O'], top='O', bottom='O')
    for side, sign in SIDES:
        if kind == 'pointed':
            paint[p + 'base'] = Spec(bands=['O', 'F', 'F'], front=grid('OrrO', 'FrrF', 'FffF'), top='F')
            paint[p + 'mid'] = Spec(bands=['O', 'F'], front=grid('OO', 'Fo'), top='O')
            boxes = [Box(-2, -2.5, -1, 4, 3, 2, p + 'base'), Box(-1, -4.5, -1, 2, 2, 2, p + 'mid'),
                     Box(-0.5, -5.5, -0.5, 1, 1, 1, p + 'tip')]
            add(s, Bone('ear_' + side, (sign * (hw / 2 - 1.3), -hh, 0.4), boxes, deg(-13, -sign * 10, sign * 24), 'head'))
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
        if face.density > 1:
            # Below the tip of the longer noses, above the mouth even for the flat profile.
            paint[part] = Spec(bands=['U', 'g', 'U'], front=grid('g.g', 'w.U', 'Ugw'), top='U', bottom='g')
            ring_y = -.5 if hh == 8 else (.48 if hh == 7 else .2)
            ring = detailed_box(-.375, ring_y, -.14, .75, .75, .75, part, 2.25)
        else:
            paint[part] = Spec(bands=['g'], top='g', bottom='g')
            ring = Box(-0.5, 0, -0.5, 1, 1, 1, part)
        add(s, Bone('nose_ring', (0, -hh + e + 2, -hd / 2 - 0.6), [ring], parent='head'))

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
        if s.get('elf_circlet'):
            # The gem sits above the eyebrows instead of obscuring them.
            rim = sym('....gg', 'wgggwj', 'UgwUgj', '....Ug', w=12)
            paint[part] = Spec(bands=['.', 'g', 'U', '.'], front=rim, top='.', bottom='.')
            band = detailed_box(-4.625, -hh + .54, -4.625, 9.25, 1.25, 9.25, part, 2.75)
            add(s, Bone('circlet', (0, 0, 0), [band], parent='head'))
            return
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
# Class clothes replace the underlying body, arm and leg boxes. Merge the bare hand and foot pixels at
# generation time so every visible class uses a single opaque layer and keeps the full set of colour masks.


def cells(w, h, fn):
    return [''.join(fn(i, j) for i in range(w)) for j in range(h)]


def dressed(base, cloth, dims):
    """Transfer uncovered skin to the outer box, retaining the original palette tokens."""
    faces = {}
    for name, _, _, w, h in faces_of(Box(0, 0, 0, *dims, '')):
        rows = overlay(base.face(name, w, h), [row.replace('.', ' ') for row in cloth.face(name, w, h)])
        assert all('.' not in row and ' ' not in row for row in rows), (name, rows)
        faces[name] = rows
    return Spec(**faces)


# Thickness at the shoulder, waist and hem, then the panel angle (degrees), lift and side margin
# (model pixels). Half-pixel margins keep the front centred while leaving whole texels for the UVs.
FITTED_CUTS = {
    'human':     (.08, .04, .46, 18, 1,   .5),
    'elf':       (.03, .02, .37, 16, 1.5, .5),
    'dark_elf':  (.06, .03, .39, 17, 1.5, .5),
    'dwarf':     (.16, .12, .49, 19, 1,   1),
    'goblin':    (.05, .04, .35, 14, 1,   .5),
    'orc':       (.18, .10, .46, 18, 0,   1),
    'beastfolk': (.09, .04, .42, 16, 1,   .5),
    'giant':     (.15, .09, .48, 19, 0,   1),
    'gnome':     (.10, .07, .42, 16, 1,   .5),
}


def tailored_jacket(s, paint, prefix, body, job):
    """Cut a jacket along the ribs and belt. Each band can be resized without moving the neckline."""
    bw, bh, bd = s['body']
    fitted = s.get('fitted')
    shoulder, middle, hem, angle, lift, margin = fitted or (.33, .27, .31, 0, 0, 0)
    belt = round(bh * .72)
    ribs = min(belt - 2, 6)
    front = body.face('front', bw, bh)
    back = body.face('back', bw, bh)
    side = body.face('right', bd, bh)
    # A narrow inset at the waist. Resample the edges, keeping the central buckle and heraldry.
    def resize(rows, w):
        return [''.join(row[round(i * (len(row) - 1) / (w - 1))] for i in range(w)) for row in rows]

    for name, start, end, inset, grow in (
            ('jacket', 0, ribs, 0, shoulder), ('waist', ribs, belt + 1, 1, middle),
            ('hips', belt + 1, bh, 0, hem)):
        part = prefix + '_' + name
        w, d = bw - inset, bd - inset
        panel = resize(front[start:end], w)
        lining = resize(back[start:end], w)
        if name == 'jacket':
            # Pick out the collar, shoulder blades and the seam below the arms in the fabric's
            # existing dye channels. Leave metal trim and the embroidered crest intact.
            shade = str.maketrans('CYDZL', 'cCdDK')
            highlight = str.maketrans('CDL', 'YZv')
            for j, row in enumerate(lining):
                ridge = 1 if j <= 1 else 2
                lining[j] = ''.join(
                    token.translate(shade) if min(i, w - 1 - i) == 0 or (j == 0 and abs(i - (w-1)/2) < 2)
                    else token.translate(highlight) if j < 4 and min(i, w - 1 - i) == ridge
                    else token for i, token in enumerate(row))
            if fitted:
                row = math.ceil(ribs - lift)
                if row < len(panel):
                    panel[row] = panel[row][0] + panel[row][1:-1].translate(shade) + panel[row][-1]
        if fitted and name == 'waist':
            # Tapered seams and a contrasting sash picked out in the second dye.
            for j in range(len(panel) - 1):
                edge = 'N' if job in ('knight', 'paladin') else 'K' if job in ('archer', 'warrior') else 'd'
                panel[j] = edge + panel[j][1:-1] + edge
        paint[part] = Spec(front=panel, back=lining, side=resize(side[start:end], d),
                           top=body.top if start == 0 else side[start][0],
                           bottom=body.bottom if end == bh else side[end - 1][0])
        add(s, Bone(name, (0, start, 0), [Box(-w / 2, 0, -d / 2, w, end-start, d, part, grow)], parent='body'))

    if fitted:
        # A continuous, fully clothed front in the same fabric as the jacket. The top seam is its pivot.
        # With a flat fit or a visible chestplate the game hides this panel, leaving a complete jacket.
        rigid = job in ('knight', 'paladin')
        width = bw - int(2 * margin)
        height = 3 if bh == 10 else 4
        start = ribs - height - lift
        # Keep the motif on the same rows of the jacket. UVs use whole texels even at a half-pixel pivot.
        first_row = math.ceil(start)
        field = resize([row[1:-1] for row in front[first_row:first_row + height]], width)
        part = prefix + '_bodice'
        # Embed the inner edge in the jacket even at the steepest pitch and the narrowest waist.
        depth = 3
        lining = 'N' if rigid else 'K' if job in ('archer', 'warrior') else 'd' if job in ('druid', 'sorcerer') else 'c'
        paint[part] = Spec(front=field, back=field, right=[r[0] * depth for r in field],
                           left=[r[-1] * depth for r in field], top=field[0][0], bottom=lining)
        pitch = angle - (4 if rigid else 0)
        add(s, Bone('bodice', (0, start, -bd / 2 - shoulder - .035),
                    [Box(-width / 2, 0, 0, width, height, depth, part)], deg(-pitch, 0, 0), 'body'))


def outfit_layers(s, paint, prefix, body, arm, leg, job):
    aw, ah, ad = s['arm']
    lw, lh, ld = s['leg']
    tailored_jacket(s, paint, prefix, body, job)
    sleeve = s['fitted'][0] if s.get('fitted') else LAYER_INFLATE
    pants = .14 if s.get('fitted') and job not in ('knight', 'paladin') else LAYER_INFLATE
    for part, cloth in (('arm', arm), ('leg', leg)):
        paint[prefix + '_' + part] = dressed(paint[part], cloth, s[part])
    for side, sign in SIDES:
        x0 = -(aw - 1) if sign < 0 else -1
        add(s, Bone('sleeve_' + side, (0, 0, 0), [Box(x0, -2, -ad / 2, aw, ah, ad, prefix + '_arm', sleeve)],
                    parent=side + '_arm'))
        add(s, Bone('pants_' + side, (0, 0, 0), [Box(-lw / 2, 0, -ld / 2, lw, lh, ld, prefix + '_leg', pants)],
                    parent=side + '_leg'))


# Heraldry in a six-pixel field, embroidered on the backs of capes.
CRESTS = {
    'human':    ('g gg g', 'gggggg', ' g  g ', ' gggg ', '  gg  '),  # crown
    'orc':      ('g    g', 'gg  gg', ' gggg ', '  gg  ', ' g  g '),  # tusks
    'dwarf':    (' gggg ', 'gggggg', '  gg  ', '  gg  ', '  gg  '),  # hammer
    'beastfolk':('  gg  ', 'g    g', '  gg  ', ' gggg ', ' g  g '),  # paw
    'elf':      ('  gg  ', ' g  g ', 'g gg g', ' gggg ', '  gg  '),  # leaf
    'dark_elf': (' g  g ', 'g gg g', ' g  g ', '  gg  ', '  gg  '),  # crystal
    'goblin':   ('  ggg ', ' g  g ', '  gg  ', ' g g  ', 'g     '),  # key
    'giant':    ('  gg  ', ' g  g ', 'g gg g', '  gg  ', 'gggggg'),  # peak
}


def tapestry(race, width, length, sacred):
    cloth, shade, light = ('C', 'c', 'Y') if sacred else ('D', 'd', 'Z')
    edge = 'U' if sacred else 'K'
    def weave(i, j):
        seam = min(i, width - 1 - i)
        if seam == 0 or j == length - 1:
            return edge
        if j == length - 3:
            return 'g' if sacred else 'v'
        if j < 2 or seam == 2 and j > 4:
            return shade
        if seam == 1 and j < length - 3:
            return light
        return cloth

    field = cells(width, length, weave)
    emblem = [row.replace('g', 'g' if sacred else 'T') for row in CRESTS[race]]
    return overlay(field, emblem, (width - 6) // 2, 4)


# Six rows of seven stitches between the collar and the belt. Fit the chart to the
# actual torso, leaving hands, heads and leg pivots independent of class and sex.
# C/c/Y and D/d/Z use the player's two dyes. Metal, leather and bone keep their own colours.
CHEST_PANELS = {
    'human': {
        'warrior':  'vKDDDcc CvKDCYC YCvKCCc cCCgKcc CYCcvKC cccCcvg',
        'knight':   'gTDDDTg NCDDDCN NCDCDCN NCCCCCN NCDCDCN NCDCDCN',
        'archer':   'vLCccKv LvLCvKL KLLgKLL vLKvLKL LLvKVLL KvLKKLK',
        'ranger':   'DddTddD ZDDgDDZ dZDCZDd CcdgdcC CYcTcYC cCcTcCc',
        'assassin': 'KxdddxK cVxdxVc cxVxVxc cCvgvCc cxKxKxc cKxDxKc',
        'mage':     'gZDxDZg CgZdZgC CYgZgYC cCCjCCc cYCTCYc cCcgcCc',
        'sorcerer': 'YcdddcY CYxdxYC DCYxYCD dDCjCDd ZDdYdDZ dDdCdDd',
        'paladin':  'gwiMiwg iMigiMi MigigiM iggwggi MigggiM NiMgMiN',
        'cleric':   'gDCTCDg YDcgcDY CDYCYDC CZCjCZC CDYCYDC CgCCCgC',
        'druid':    'vLTTTLv CcvTvYC CcLgLcC dDvcvDd ZDCTCDZ dDdcdDd',
    },
    'elf': {
        'warrior':  'gYcDcYg CgYdYgC cCgZgCc YcCjCcY CYcgcYC cCYTYCc',
        'knight':   'igCCCgi MigYgiM gMigiMg CgMwMgC cCgjgCc cCYgYCc',
        'archer':   'LTCccgv vLTCgvK CvvwLKC CYgvKYC cgLKTCc gLKCcYc',
        'ranger':   'cDZZZDc YcDgDcY cYcDcYc CcYgYcC dCcTcCd DdCgCdD',
        'assassin': 'dZxxxZd cdZxZdc cCdgdCc xcCjCcx cxYgYxc cZcCcZc',
        'mage':     'YwZcZwY CYwDwYC cCYgYCc YccjccY cYgZgYc CgDcDgC',
        'sorcerer': 'gDZCZDg YgDCDgY cYgjgYc dCcgcCd DdYCYdD dDCTCDd',
        'paladin':  'wgiCigw iwgCgwi MigYgiM gMigiMg YgMwMgY CYgjgYC',
        'cleric':   'ZgYZYgZ CZgwgZC CYZgZYC YCcjcCY cYgZgYc YgDcDgY',
        'druid':    'DCgYgCD YDCgCDY cYCjCYc DcYgYcD DcYTYcD ZgcCcgZ',
    },
    'dark_elf': {
        'warrior':  'iNxxxNi zMNCNMz CzijizC cCxMxCc NxcicxN zNxCxNz',
        'knight':   'iNNdNNi NMzCzMN zMiDiMz CzijizC dCMiMCd zNzCzNz',
        'archer':   'zLDxDNi LzLDMiz VLVjizV cxNizxc cNiVLCc NiVDxLc',
        'ranger':   'iZdxdZi DzMjMzD dCzizCd cxDMDxc xCZxZCx cZxxxZc',
        'assassin': 'MNxxxNM xNMCMNx CxjMjxC dCzizCd xcZxZcx cxCxCxc',
        'mage':     'iCxxxCi ZxiCixZ cZxjxZc YxDMDxY cYDiDYc xcCjCcx',
        'sorcerer': 'iCCdCCi zYiCiYz CzijizC DCzizCD xCYdYCx iDCjCDi',
        'paladin':  'iNCDCNi MiNCNiM zMiDiMz NzijizN CNMiMNC xCNjNCx',
        'cleric':   'MDCxCDM iMDjDMi cZMiMZc CcDjDcC xZCiCZx DCxxxCD',
        'druid':    'iDcxcDi cMZYZMc CzMjMzC dCxixCd xZYdYZx YxDjDxY',
    },
    'dwarf': {
        'warrior':  'gMiNiMg NggwggN zMCgCMz gNCCCNg zggUggz NMNzNMN',
        'knight':   'iwgggwi gNMMMNg NzgggzN gMgDgMg NMgDgMN gNgggNg',
        'archer':   'gLKKKvg vLgKvLg LLvKvLL gKKwKKg vLvKvLv KgKUKgK',
        'ranger':   'gZDDDZg UggwggU cCLgLCc YCKgKCY vvvUvvv KKKgKKK',
        'assassin': 'NMxxxMN CNgxgNC xCNwNCx NzNCNzN xggUggx NxCDCxN',
        'mage':     'gDZgZDg YgCDCgY cggwggc CgDjDgC YgCDCgY cUgggUc',
        'sorcerer': 'gCYgYCg UCDCDCU DggwggD ZgDjDgZ dgDCDgd gggUggg',
        'paladin':  'gwiiiwg MgNNNgM gNgwgNg gNgjgNg MgNgNgM NggwggN',
        'cleric':   'gZDgDZg YgCCCgY CgDDDgC YgCjCgY CgCDCgC gggwggg',
        'druid':    'vRLLLRv gDCgCDg dYCCCYd DgCjCgD ZDgCgDZ KgLULgK',
    },
    'giant': {
        'warrior':  'BTTBTTB TuuTuuT cTgjgTc YCuguCY YCcTcCY cCYTYCc',
        'knight':   'BMiiiMB TNzMzNT MNCiCNM iCNjNCi CMNiNMC NCNMNCN',
        'archer':   'BTLLLTB TvKKKvT uTLKvTu LvRgvLL vKLvKLL KvKKvLK',
        'ranger':   'BTBBBTB uBTuTBu DTBTBTD CDuguDC YcDTDcY cCdTdCc',
        'assassin': 'NxDVDxN cNDVDNc CxNjNxC dCVMVCd xKcMcKx KxcNcxK',
        'mage':     'BiMTMiB TDgCgDT YTMjMTY cCTiTCc YCcMcCY cYCiCYc',
        'sorcerer': 'MijCjiM NCMiMCN dNCjCNd ZDzizDZ dCDjDCd CDNiNDC',
        'paladin':  'BTgwgTB TMigiMT NgMjMgN MiMgMiM iggwggi NMMgMMN',
        'cleric':   'BTTwTTB ZgTCTgZ dDCgCDd ZgCjCgZ CDYgYDC CTDiDTC',
        'druid':    'BTuBuTB TuTCTuT CDgYgDC dCDjDCd YdCTCdY cYDCDYc',
    },
    'goblin': {
        'warrior':  'MNLKKvK NgNvKCC zMvLKCc CKvRgYC dvgKKcC KLDcCcc',
        'knight':   'NNgLLKM zMMvKNg MDNCvKN gNDCgvK zMCdCLv NgiNNNN',
        'archer':   'vKLcCvK LgKKvLg KLLvKLL vvgKKvK CVKLCvC gCKKgKL',
        'ranger':   'RDDDgKD dZRKLLD dKvgDDZ YvKLCcC gKKYRCC KCCcCYc',
        'assassin': 'VLxxxKM gKVxKNz cKvgxVC xCxKVLc DZvKxgK gKKVLDd',
        'mage':     'DDgKKvK CCKvgYC YgLcCCR vKCCgCc gCCYKvK CCgKvLC',
        'sorcerer': 'MKCjCYK NggLKCc xKLCvgD KLVDDvK gCjCNgv DczzMNC',
        'paladin':  'KgMMggN NgNwgKN iMgNvKL zMvgjMM vKgNNgN gNgMiMg',
        'cleric':   'RDDgDRK YDCvKZY CgvKDCC vKgDgCY gYCZYvK CDKvKgD',
        'druid':    'RDYgKLc CcKLRZD DvKcCcR vggDLKC KLCvKgY DCYKRLD',
    },
    'orc': {
        'warrior':  'KsvKKsK vKsBsKv svKKKvs ssKBKss svKgKvs vKCsCKv',
        'knight':   'zMBzBMz NziBizN MNzCzNM BMNCNMB zNgCgNz NzNBNzN',
        'archer':   'vKsBsKv KvBKBvK sLvBvLs svKgvKs vKBKvKs KBKKLvK',
        'ranger':   'BLDDDLB KBLCLBK dKBgBKd CdvBvdC cKBcBKc KLCBCLK',
        'assassin': 'BKCxCKB xBKVKBx CxKBKxC dKVgVKd KVCDCVK BCxcxCB',
        'mage':     'BLDYDLB CBLgLBC YCBjBCY cCLBLCc CBLYLBC BcCDCcB',
        'sorcerer': 'BCjCjCB KBYCYBK dKBjBKd DCKBKCD CYjDjYC KBCjCBK',
        'paladin':  'BNgMgNB MBNwNBM NMBjBMN gNgBgNg MNgCgNM NgiBigN',
        'cleric':   'BKDYDKB DBLYLBD gDBjBDg YDLBLDY CBLYLBC BKDCDKB',
        'druid':    'BKCYCKB DBvCvBD vDBgBDv CdKBKdC vBDjDBv BKCYCKB',
    },
    'beastfolk': {
        'warrior':  'TCDRDCT vTCgCTv KcTBTcK CYcRcYC YcRgRcY cRDCDRc',
        'knight':   'gMCDCMg NgMDMgN CNgggNC dCNjNCd DgCMCgD gCNBNCg',
        'archer':   'TLCcCvT LvTRvKL KLLgvLK vLTKvLT TvKLRKv KKCRCKK',
        'ranger':   'RDZTZDR DRTgTRD cDCBCDc YcRTRcY cTCDCTc RCdCdCR',
        'assassin': 'DcxKxcD cDvKvDc xcTgTcx CxRDRxC xTcBcTx cDCxCDc',
        'mage':     'ZTCCCTZ YZTBTZY cYZgZYc CcDjDcC YcTRTcY cTDCDTc',
        'sorcerer': 'BCZYZCB DBCjCBD cDCBCDc ZcTYTcZ dCDgDCd CDjBjDC',
        'paladin':  'TgMwMgT MTgBgTM iMgwgMi NgMjMgN gMgBgMg MNgTgNM',
        'cleric':   'TZDgDZT YTCDCTY CDYBYDC YCTjTCY CTDRDTC ZRYCYRZ',
        'druid':    'RCYCYCR dRTCTRd YCDgDCY DYTBTYD cRCDCRc RDYRYDR',
    },
}


# Binding, braid, stud, shadow. The same edging runs through cuffs, hems and belts.
TRIMS = {
    'human': 'TgwK', 'elf': 'gwjU', 'dark_elf': 'Mijz', 'dwarf': 'gwMU',
    'giant': 'TBiN', 'goblin': 'RgvK', 'orc': 'aBtV', 'beastfolk': 'RTgK',
}

# Shapes of the martial shoulder pieces: growth, height, cant and surface.
SHOULDERS = {
    'human': (1, 3, 7, 'steel'), 'elf': (1, 4, 24, 'leaf'), 'dark_elf': (1, 4, 19, 'scale'),
    'dwarf': (3, 5, 3, 'plate'), 'giant': (2, 4, 11, 'pelt'), 'goblin': (2, 3, 17, 'scrap'),
    'orc': (3, 4, 13, 'hide'), 'beastfolk': (1, 3, 15, 'weave'),
}


def outfit_library(s, paint, race):
    """Cut the ten class outfits for this body. All variations are baked into the same model atlas."""
    hw, hh, hd = s['head']
    bw, bh, bd = s['body']
    aw, ah, ad = s['arm']
    lw, lh, ld = s['leg']
    waist = round(bh * .72)
    wrist = ah - (4 if ah >= 14 else 3)
    bare = race in ('beastfolk', 'goblin')
    trim, light, stud, dark = TRIMS[race]
    elven = race in ('elf', 'dark_elf')
    heavy = race in ('dwarf', 'giant', 'orc')

    border = {
        'human': ('101110', '202020'), 'elf': ('010100', '102010'),
        'dark_elf': ('102010', '010101'), 'dwarf': ('221122', '101101'),
        'giant': ('020002', '101010'), 'goblin': ('120010', '101201'),
        'orc': ('101010', '202020'), 'beastfolk': ('021120', '101101'),
    }[race]

    def embroidery(x, y, width, cloth, fold):
        """A repeating border sized from the nearest edge, including on odd-width bodies."""
        k = min(x, width - 1 - x)
        return (fold, trim, cloth)[int(border[y % 2][k % 6])]

    def uniform(p, job):
        chart = CHEST_PANELS[race][job].split()
        assert len(chart) == 6 and all(len(r) == 7 for r in chart)
        armour = job in ('knight', 'paladin')
        caster = job in ('mage', 'sorcerer', 'cleric', 'druid')
        primary, fold = ('D', 'd') if job in ('sorcerer', 'druid') else ('C', 'c')
        sash = 'C' if primary == 'D' else 'D'
        raised, base, shadow = ('i', 'M', 'N') if armour else ('Z' if primary == 'D' else 'Y', primary, fold)
        if job == 'archer':
            raised, base, shadow = 'v', 'L', 'K'
        if race == 'orc' and job in ('archer', 'warrior'):
            raised, base, shadow = 'S', 's', 'K'
            if s.get('fitted'):
                # A dyed tunic under the crossed rawhide straps.
                chart = [row.replace('s', 'C') for row in chart]
                raised, base, shadow = 'Y', 'C', 'c'

        def torso(width, face):
            def pixel(i, j):
                edge = min(i, width - 1 - i)
                centre = abs(i - (width - 1) / 2)
                if j == waist:
                    if face == 'front' and centre < 1.1:
                        return stud if centre < .5 else light
                    if edge == 1 and race in ('goblin', 'dwarf', 'orc'):
                        return trim
                    return sash if caster or job == 'assassin' else 'L'
                if j == waist + 1:
                    return dark if centre >= 1.1 or face != 'front' else trim
                if j >= waist + 2:
                    if j == bh - 1:
                        return embroidery(i, j, width, primary, fold)
                    return shadow if edge == 0 or i % 3 == 1 else base
                if face == 'front':
                    return chart[round(5 * j / (waist - 1))][round(6 * i / (width - 1))]
                if j in (0, waist - 1):
                    return trim if edge == 0 else shadow
                if job in ('archer', 'warrior', 'assassin') and abs(i - j * (width - 1) / waist) < .7:
                    return 'v' if job == 'archer' else 'K'
                if race == 'dwarf' and j % 3 == 0:
                    return dark if i % 3 else light
                return shadow if edge == 0 or i % 4 == 2 else raised if i == 1 else base
            result = cells(width, bh, pixel)
            if face == 'back' and job not in ('ranger', 'paladin', 'archer', 'assassin'):
                badge = [row.replace('g', light if armour else trim) for row in CRESTS[race]]
                result = overlay(result, badge, (width - 6) // 2, (waist - 5) // 2)
            return result

        def sleeve(width):
            def pixel(i, j):
                if j >= wrist:
                    return '.'
                if j == wrist - 1:
                    return dark
                if j == wrist - 2:
                    return light if i == width // 2 else trim
                if j >= wrist - 4 and not caster:
                    if job == 'assassin':
                        return sash if (i + j) % 3 == 0 else fold
                    if armour:
                        return 'i' if i == 1 else 'N' if not i else 'M'
                    return 'v' if i == 1 else 'L' if i else 'K'
                if j == 0:
                    return shadow
                if race == 'orc' and job in ('warrior', 'archer'):
                    return 'K' if j == 3 else '.'
                if j == 2 or (j == 3 and race in ('dwarf', 'giant', 'beastfolk')):
                    return embroidery(i, j, width, base, shadow)
                if race == 'goblin' and (i + j) % 5 == 1:
                    return 'L' if j < 4 else 'R'
                if elven and j == 4 + min(i, width - 1 - i):
                    return trim
                return shadow if i == 0 or j == wrist - 5 else raised if i == 1 else base
            return cells(width, ah, pixel)

        def trousers(width):
            boot = lh - (6 if job in ('archer', 'ranger', 'knight') else 5)
            def pixel(i, j):
                if bare and j >= lh - 2:
                    return '.'
                if j == 0 or j == lh - 1:
                    return 'N' if armour else 'V'
                if j < boot:
                    if armour:
                        if j < boot - 2:
                            return 'd' if i == 0 or j == 1 else 'D'
                        return 'N' if j == boot - 1 else 'M' if i % 2 else 'z'
                    if job == 'assassin':
                        return 'x' if i == 0 or j % 3 == 2 else 'C'
                    return 'd' if i == 0 or j % 4 == 3 else 'Z' if i == 1 and j < 3 else 'D'
                if j == boot:
                    return embroidery(i, j, width, 'M' if armour else 'L', dark)
                if armour:
                    if j == boot + 1 or job == 'paladin' and j == lh - 3:
                        return trim if i == width // 2 else 'N'
                    if race in ('elf', 'dark_elf') and i == width - 1:
                        return 'C'
                    return 'i' if i == 1 else 'N' if i == 0 else 'M'
                if race == 'giant' and j == boot + 1:
                    return 'B' if i % 2 else 'T'
                if job == 'assassin' or bare:
                    return 'K' if (j + i) % 3 else sash
                return 'v' if i == 1 and j == boot + 1 else 'L' if i == 1 else 'K'
            return cells(width, lh, pixel)

        body = Spec(front=torso(bw, 'front'), back=torso(bw, 'back'), side=torso(bd, 'side'), top=base, bottom=shadow)
        arm = Spec(front=sleeve(aw), back=sleeve(aw), side=sleeve(ad), top=base, bottom='.')
        leg = Spec(front=trousers(lw), back=trousers(lw), side=trousers(ld), top='d', bottom='.' if bare else 'V')
        outfit_layers(s, paint, p, body, arm, leg, job)
        # Reuse identical boot tips across classes. The legs and greaves above have their own artwork.
        shoe = {'goblin': 'bare', 'beastfolk': 'paw'}.get(race, 'plate' if armour else 'hide')
        toe(s, paint, shoe, 'outfit_toe_' + shoe, layer=True)

    def shoulders(p, job):
        grow, height, angle, material = SHOULDERS[race]
        one = job == 'warrior' and race in ('human', 'dark_elf', 'orc', 'goblin', 'beastfolk')
        sides = ('left', ) if one else ('right', 'left')
        if job == 'paladin':
            height += 1
        if job == 'warrior' and race in ('elf', 'dwarf'):
            height -= 1
        if job == 'knight':
            grow = max(1, grow - 1)
            angle = max(2, angle - 6)
        width, depth = aw + grow, ad + grow
        plate = job != 'warrior'
        def panel(w):
            def pixel(i, j):
                edge = min(i, w - 1 - i)
                if j == 0:
                    return light if edge else dark
                if j == height - 1:
                    return trim if edge % 2 or job == 'paladin' else dark
                if j == 1 and job == 'paladin' and edge == (w - 1) // 2:
                    return 'j'
                if material == 'leaf':
                    return 'g' if edge == j - 1 else 'Y' if j < 2 else 'C'
                if material == 'scale':
                    return 'i' if edge == j - 1 else 'z' if not edge else 'N'
                if material == 'plate':
                    if job == 'warrior':
                        return 'g' if edge == 1 else 'K' if j == 2 else 'L'
                    return 'g' if edge == 0 else 'w' if j == 2 and edge == 1 else 'N' if j == 3 else 'M'
                if material == 'pelt':
                    return 'B' if j == 1 and i % 3 else 'T' if j == 2 else 'N' if plate else 'K'
                if material == 'scrap':
                    return ('gKNMiv'[i % 6] if j == 1 else 'N')
                if material == 'hide':
                    return 'B' if edge == 1 and j == 1 else 'N' if plate else 'K' if j == 2 else 'L'
                if material == 'weave':
                    return embroidery(i, j, w, 'M' if plate else 'C', 'D')
                return 'i' if edge == 1 else 'M' if plate else 'L'
            return cells(w, height, pixel)
        key = p + '_pauldron'
        paint[key] = Spec(front=panel(width), back=panel(width), side=panel(depth), bottom=dark,
                          top=cells(width, depth, lambda x, y: trim if min(x, y, width-1-x, depth-1-y) == 0 else
                                    'M' if plate else 'C' if elven else 'L'))
        pauldrons(s, key, sides=sides, grow=grow, height=height)
        for bone in s['bones'][-len(sides):]:
            sign = -1 if bone.name.endswith('right') else 1
            bone.rotation = deg(0, 0, -sign * angle)
            bone.pivot = (bone.pivot[0] + sign * (grow * .31), -1.4, 0)
            if race in ('orc', 'dark_elf', 'elf', 'goblin'):
                # Leaf blades, crystal vanes, tusks and a brass rivet, all on the arm's existing pivot.
                height2 = {'orc': 3, 'dark_elf': 3, 'elf': 2, 'goblin': 1}[race]
                tone = {'orc': 'B', 'dark_elf': 'M', 'elf': 'g', 'goblin': 'g'}[race]
                paint[p + '_point'] = Spec(bands=[light, tone, dark], top=light, bottom=dark)
                bone.boxes.append(Box(sign * (width / 2 - 1) - .5, -height / 2 - height2 + .3, -1,
                                      1, height2, 2, p + '_point'))

    def apron(p, style):
        # Slender rectangular drops let both legs swing freely. Use two falls for a split surcoat.
        width, height, x = {
            'tabard': (4, 8, 0), 'forge': (bw - 2, 6, 0), 'leaf': (3, 8, 0),
            'sash': (2, 7, 1), 'pelt': (bw - 2, 5, 0), 'split': (2, 6, 2),
            'weave': (5, 5, 0), 'rag': (3, 4, 1), 'hide': (5, 6, 0),
        }[style]
        length = min(height, lh - 1)
        def pixel(i, j):
            k = min(i, width - 1 - i)
            if j >= length - 2:
                return embroidery(i, j, width, 'C', dark)
            if style in ('forge', 'hide'):
                return light if (k == 0 and j % 3 == 1) else 'K' if k == 0 else 'v' if j % 3 == 0 else 'L'
            if style == 'pelt':
                return ('T' if j < 2 else 'K') if i % 3 else 'B' if j == 0 else 'L'
            if style == 'weave':
                return 'C' if (i + j) % 3 == 1 else 'D' if k else trim
            if style == 'leaf':
                return trim if k == 1 else 'C' if j % 2 else 'c'
            if style == 'tabard':
                return trim if not k else 'D'
            return 'd' if i == 0 else 'D'
        part = p + '_drop'
        paint[part] = Spec(front=cells(width, length, pixel), bands=[dark, 'd'], bottom=dark)
        for side, sign in (SIDES if style == 'split' else [('front', 1)]):
            offset = sign * (bw / 2 - 1.5) if style == 'split' else x * (bw / 2 - 1.7)
            add(s, Bone('tabard_' + side, (offset, waist + 1.7, -bd / 2 - .34),
                        [Box(-width / 2, 0, -.75, width, length, 1, part)],
                        deg(-7, 0, -sign * (9 if style in ('sash', 'rag') else 3 if style == 'split' else 0)), 'body'))

    def pouch(p, size=3):
        part = p + '_pouch'
        paint[part] = Spec(bands=['v', 'K', 'L'], front=['v' * size, mirror_fill('Kg', size), 'L' * size], bottom='V')
        add(s, Bone('pouch', (-bw / 2 + 1, waist + .2, -bd / 2 - .45),
                    [Box(-size / 2, 0, -1.45, size, 3, 2, part)], deg(-4, 0, 6), 'body'))

    def cape(p, sacred):
        # A short hunting cape clears the beastfolk's tail.
        length = bh if race == 'beastfolk' else bh + lh - (3 if sacred else 5) - (2 if heavy else 0)
        flare = 2 if elven else 1
        w = bw + 2 * flare
        part = p + '_cape'
        field = tapestry(race, w, length, sacred)
        rows = cells(w, 2, lambda i, j: embroidery(i, j, w, 'C' if sacred else 'D', dark))
        field[-3:-1] = rows
        paint[part] = Spec(bands=['C' if sacred else 'D'], front=fill('c' if sacred else 'd', w, length),
                           back=field, top=trim, bottom=dark)
        cloak(s, length, part, name='cape', flare=flare)

    def quiver(p):
        length = 7 if race == 'goblin' else 10 if elven else 9
        width = 4 if heavy else 3
        part = p + '_quiver'
        back = cells(width, length, lambda i, j: light if j == 1 and i == 1 else trim if j in (0, length - 2)
                     else 'v' if i == 1 else 'L' if i == 2 else 'K')
        paint[part] = Spec(bands=['v', 'K'] + ['L'] * (length - 3) + [dark], top='V', bottom='K', back=back)
        paint[p + '_arrows'] = Spec(bands=[light, 'C', 'R', 'R'], front=['BC', 'CB', 'RL', 'RL'],
                                    back=['CB', 'BC', 'LR', 'LR'], top='B', bottom='R')
        add(s, Bone('quiver', (bw / 2 - 1.5, 1, bd / 2 + .35),
                    [Box(-width / 2, 0, 0, width, length, 2, part), Box(-1, -4, .5, 2, 4, 1, p + '_arrows')],
                    deg(7, 0, -14 if elven else -24), 'body'))

    def hood_or_mask(p, covered):
        depth = hd + int(covered)
        if covered:
            front = cells(hw, hh, lambda i, j: trim if j == 0 and i in (1, hw - 2) else
                          'D' if not j or i in (0, hw - 1) else 'd' if j == hh - 1 and i in (1, hw - 2) else '.')
            back = cells(hw, hh, lambda i, j: embroidery(i, j, hw, 'D', dark) if j >= hh - 2 else
                         'd' if i == hw // 2 else 'Z' if i == hw // 2 - 1 else 'D')
            side = fill('D', depth, hh - 2) + [trim * depth, 'd' * depth]
            paint[p + '_hood'] = Spec(front=front, side=side, back=back, top='D', bottom='.')
            add(s, Bone('hood', (0, 0, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, depth, p + '_hood', 1)], parent='head'))
        else:
            # Fit the mask below the eyes. Keep tusks and the muzzle visible.
            length = hh - s['face_eye'] - 1
            front = cells(hw, length, lambda i, j: trim if i == j or i == hw - 1 - j else 'x' if j == 0 else 'C')
            paint[p + '_mask'] = Spec(front=front, bands=['x', 'c', 'C'], top='.', bottom='c')
            add(s, Bone('mask', (0, 0, 0), [Box(-hw / 2, -length, -hd / 2, hw, length, hd, p + '_mask', .31)], parent='head'))

    def robe(p, job):
        top = waist + 2
        shortened = {'human': 0, 'elf': 0, 'dark_elf': 1, 'dwarf': 1, 'goblin': 3,
                     'giant': 2, 'orc': 2, 'beastfolk': 2}[race]
        length = bh + lh - 1 - top - shortened - (job == 'sorcerer')
        if job == 'druid':
            length = min(length, lh // 2 + 1)
        flare = 0 if heavy or race == 'goblin' else 1
        width, depth = bw + 2 * flare + bw % 2, bd + 2 * flare
        cloth, fold, accent = ('D', 'd', 'C') if job in ('druid', 'sorcerer') else ('C', 'c', 'D')
        def panel(w, front=False):
            def pixel(i, j):
                edge = min(i, w - 1 - i)
                mid = abs(i - (w - 1) / 2)
                if j >= length - 2:
                    return embroidery(i, j, w, accent, dark) if j == length - 2 else dark
                if front:
                    if job == 'cleric' and 1 <= mid < 2.5:
                        return light if j == length - 4 else accent
                    if job == 'sorcerer' and (mid == .5 or mid == 0):
                        return 'j' if j % 5 == 1 else accent
                    if job == 'mage' and mid <= 1:
                        return trim if j % 4 in (1, 2) else accent
                    if job == 'druid' and (i * 3 + j * 2) % 7 < 2:
                        return accent
                if race == 'dwarf' and j % 5 == 2:
                    return dark if edge != 1 else stud
                if race == 'goblin' and (i + 2*j) % 6 == 0:
                    return 'L'
                if elven and j > length - 6 and mid == (length - 2 - j) - (w % 2 == 0) * .5:
                    return trim
                if race in ('orc', 'beastfolk') and j == length - 4:
                    return accent if i % 2 else fold
                if edge == 0 or edge == 2 or not j:
                    return fold
                return trim if edge == 1 and race != 'giant' else cloth
            return cells(w, length, pixel)
        # Keep the waistband on the body. Below the hips the two halves of the
        # embroidered robe move with the thighs and fold at the knees.
        front, back, edge = panel(width, True), panel(width), panel(depth)
        band = bh - top
        part = p + '_robe'
        paint[part] = Spec(front=front[:band], back=back[:band], side=edge[:band], top=fold, bottom=dark)
        add(s, Bone('robe', (0, top, 0),
                    [Box(-width/2, 0, -depth/2, width, band, depth, part, .08 if flare else .52)], parent='body'))
        half = width // 2
        for side, sign in SIDES:
            name = p + '_fold_' + side
            start = 0 if sign < 0 else half
            paint[name] = Spec(front=[row[start:start+half] for row in front[band:]],
                               back=[row[half-start:width-start] for row in back[band:]],
                               side=edge[band:], top=fold, bottom=dark)
            leg = next(b for b in s['bones'] if b.name == side + '_leg')
            x = sign * half/2 - leg.pivot[0] - half/2
            # A tiny offset prevents coplanar panels along the centre seam.
            fold_box = Box(x, 0, -depth/2 + sign * .025, half, length-band, depth, name, .2 if flare else .42)
            pants = next(b for b in reversed(s['bones']) if b.name == 'pants_' + side)
            pants.boxes.append(fold_box)

    def cuffs(p, job):
        cloth, fold = ('D', 'd') if job == 'sorcerer' else ('C', 'c')
        bands = [fold, cloth, trim, light, dark] if job == 'mage' else [fold, trim, cloth, dark]
        if race == 'goblin':
            bands = bands[1:]
        arm_guards(s, paint, bands, wrist - len(bands), grow=1 if heavy or job == 'cleric' else 2, part=p + '_cuff')

    def hat(p):
        # A broad forge cap, swept elven tiaras, a bent travelling hat or an open animal circlet.
        if race in ('elf', 'dark_elf', 'beastfolk', 'orc'):
            height = 3 if elven else 2
            rim = cells(hw, height, lambda i, j: 'j' if abs(i - (hw-1)/2) < 1 and j == 1 else
                        trim if j == height - 1 else 'D' if j else 'C')
            paint[p + '_rim'] = Spec(bands=['C', 'D', trim], front=rim, top='.', bottom='.')
            add(s, Bone('hat', (0, -hh + .88, 0), [Box(-hw / 2, -height + .7, -hd / 2, hw, height, hd, p + '_rim', .62)], parent='head'))
            paint[p + '_spire'] = Spec(bands=[light, trim, 'D', 'C'], bottom=dark)
            for side, sign in SIDES:
                tall = 5 if race == 'dark_elf' else 4 if race == 'elf' else 3
                add(s, Bone('hat_' + side, (sign * (hw / 2 - 1.2), -hh, -hd / 2 + .4),
                            [Box(-.5, -tall, -1, 1, tall, 2, p + '_spire')], deg(-20, 0, sign * (31 if not elven else 16)), 'head'))
            return
        wide = 2 if race == 'dwarf' else 3 if race == 'giant' else 4
        brim, depth = hw + wide, hd + wide
        paint[p + '_brim'] = Spec(bands=[trim], top=cells(brim, depth, lambda i, j: 'C' if min(i, j, brim-i-1, depth-j-1) else trim),
                                 bottom='c')
        add(s, Bone('hat', (0, -hh - HAIR_INFLATE, 0),
                    [Box(-brim / 2, -1, -depth / 2, brim, 1, depth, p + '_brim')], parent='head'))
        height = 2 if race in ('giant', 'dwarf') else 3
        for i in range(2):
            paint[p + '_cone%d' % i] = Spec(bands=['C', 'c', 'D'] if i else [trim, 'C', 'D'], top='C', bottom='c')
        add(s, Bone('hat_cone', (0, -1, 0),
                    [Box(-(hw-2)/2, -height, -(hd-2)/2, hw-2, height, hd-2, p + '_cone0'),
                     Box(-(hw-4)/2, -height*2, -(hd-4)/2, hw-4, height, hd-4, p + '_cone1')],
                    deg(-6, 0, 14 if race == 'goblin' else 0), 'hat'))
        if race != 'dwarf':
            paint[p + '_tip'] = Spec(bands=[light, 'C', 'C'], top=light, bottom='c')
            add(s, Bone('hat_tip', (0, -height*2, 0),
                        [Box(-1, -3, -1, 2, 3, 2, p + '_tip')], deg(-27, 0, 20 if race=='goblin' else 0), 'hat_cone'))

    def collar(p):
        width = bw + (2 if elven else 1)
        height = 6 if race == 'dark_elf' else 3 if heavy else 4
        paint[p + '_collar'] = Spec(bands=[trim, 'C', 'D', 'd'], top=light, bottom='d')
        boxes = [Box(-width / 2, -height + 1, bd / 2 - .4, width, height, 1, p + '_collar')]
        for _, sign in SIDES:
            boxes.append(Box(sign * (width / 2 - .5) - .5, -height + 2, -bd / 2 + .6, 1, height-1, bd-1, p + '_collar'))
        add(s, Bone('collar', (0, 0, 0), boxes, parent='body'))

    def charm(p):
        width = 3 if heavy else 2
        paint[p + '_pendant'] = Spec(front=[trim * width, 'j' * width, light * width], bands=[trim, 'j', dark])
        if s.get('fitted'):
            # Fasten the pendant high on the neckline, clear of the adjustable panel.
            add(s, Bone('brooch', (0, .35, -bd / 2-.4),
                        [Box(-width / 2, 0, -1, width, 2, 1, p + '_pendant')], parent='body'))
            paint[p + '_pendant'] = Spec(front=[trim * width, 'j' * width], bands=[trim, 'j'], bottom=light)
        else:
            add(s, Bone('brooch', (0, 2.7, -bd / 2-.3), [Box(-width / 2, 0, -1, width, 3, 1, p + '_pendant')], parent='body'))

    def mantle_piece(p):
        width = bw + 2
        front = cells(width, 3, lambda i, j: light if j == 0 or j == 1 and i % 3 == 1 else
                      'T' if j == 1 else 'K' if i % 3 == 1 else 'u')
        paint[p + '_mantle'] = Spec(front=front, back=front, bands=['B', 'T', 'u'], top='T', bottom='K')
        mantle(s, p + '_mantle')

    def antlers(p):
        band = ''.join(stud if abs(i - (hw - 1) / 2) < 1 else trim if i % 2 else 'C' for i in range(hw))
        paint[p + '_band'] = Spec(bands=['C'], front=[band], top='.', bottom='.')
        add(s, Bone('leaf_band', (0, 0, 0), [Box(-hw / 2, -hh+1, -hd / 2, hw, 1, hd, p + '_band', .7)], parent='head'))
        height = {'human': 5, 'elf': 6, 'dark_elf': 5, 'dwarf': 3, 'giant': 6, 'orc': 4, 'goblin': 3, 'beastfolk': 3}[race]
        paint[p + '_antler'] = Spec(bands=[light, trim, 'B', 'a'], top=light, bottom=dark)
        for side, sign in SIDES:
            x = hw / 2 - (2.6 if race == 'beastfolk' else 1.3)
            add(s, Bone('antler_' + side, (sign * x, -hh - .2, -1),
                        [Box(-.5, -height, -.5, 1, height, 1, p + '_antler'),
                         Box(0 if sign>0 else -2, 1-height, -.5, 2, 1, 1, p + '_antler'),
                         Box(-.5, -height-1, -1.5, 1, 2, 1, p + '_antler')],
                        deg(-12, 0, sign * (32 if heavy else 17)), 'head'))

    def make_outfit(job, n):
        p = 'o%d' % n
        uniform(p, job)
        if job in ('warrior', 'knight', 'paladin'):
            shoulders(p, job)
            drops = {'human': 'tabard', 'elf': 'leaf', 'dark_elf': 'split', 'dwarf': 'forge',
                     'giant': 'pelt', 'orc': 'hide', 'goblin': 'rag', 'beastfolk': 'weave'}
            if job == 'knight':
                drops.update(dwarf='tabard', elf='split', dark_elf='leaf', orc='tabard', giant='tabard',
                             human='split', beastfolk='sash', goblin='tabard')
            if job == 'paladin':
                cape(p, True)
            if job != 'paladin' or race in ('human', 'elf', 'dark_elf', 'beastfolk'):
                apron(p, drops[race])
        elif job == 'archer':
            quiver(p)
            if race in ('elf', 'dark_elf', 'beastfolk'):
                apron(p, 'split' if race == 'dark_elf' else 'sash')
            elif race == 'giant':
                mantle_piece(p)
            else:
                pouch(p, 4 if race == 'dwarf' else 3)
        elif job == 'ranger':
            cape(p, False)
            if race == 'beastfolk':
                mantle_piece(p)
            else:
                hood_or_mask(p, True)
            if race in ('goblin', 'human', 'dwarf'):
                pouch(p)
            elif elven:
                apron(p, 'leaf' if race == 'elf' else 'split')
        elif job == 'assassin':
            hood_or_mask(p, False)
            if race in ('dwarf', 'goblin', 'giant'):
                pouch(p, 4 if heavy else 3)
            else:
                apron(p, 'split' if elven else 'sash')
        else:
            robe(p, job)
            if job != 'druid':
                cuffs(p, job)
            if job == 'mage':
                hat(p)
            elif job == 'sorcerer':
                collar(p)
                if elven or race == 'goblin':
                    charm(p)
            elif job == 'cleric':
                if race in ('giant', 'dwarf', 'beastfolk'):
                    mantle_piece(p)
                else:
                    paint[p + '_cowl'] = Spec(bands=[trim, 'D', 'd'], top=trim, bottom='d')
                    hood(s, p + '_cowl', name='cowl')
                charm(p)
            elif job == 'druid':
                mantle_piece(p)
                antlers(p)

    for n, job in enumerate(CLASSES, 1):
        group(s, 'outfit', lambda job=job, n=n: make_outfit(job, n))


def engineer_outfit(s, paint):
    """The working clothes of the gnomes: a dyed shirt under a leather apron, thick gloves, a belt of tools, a small
    pressure tank on the back and a pair of brass goggles over the hair."""
    hw, hh, hd = s['head']
    bw, bh, bd = s['body']
    aw, ah, ad = s['arm']
    lw, lh, ld = s['leg']
    waist = round(bh * .72)
    wrist = ah - 3

    def make():
        p = 'o1'

        def torso(width, face):
            def pixel(i, j):
                edge = min(i, width - 1 - i)
                if j == waist:
                    return 'g' if face == 'front' and abs(i - (width - 1) / 2) < 1 else 'v' if i % 3 == 1 else 'L'
                if j == waist + 1:
                    return 'U' if face == 'front' and abs(i - (width - 1) / 2) < 1 else 'K'
                if j > waist:
                    return 'd' if edge == 0 or j == bh - 1 else 'D'
                if face == 'front' and edge >= 1:
                    # The bib of the apron, riveted at the corners and sewn round a pocket.
                    if edge == 1:
                        return 'g' if j in (1, waist - 1) else 'K'
                    if j == 0:
                        return 'C'
                    return 'v' if j == 1 else 'K' if j == waist - 2 else 'L'
                if face == 'back' and (i == j or i == width - 1 - j):
                    return 'K' if j else 'v'  # Crossed braces.
                return 'c' if edge == 0 or j == 0 or i % 4 == 2 else 'Y' if i == 1 else 'C'
            return cells(width, bh, pixel)

        def sleeve(width):
            def pixel(i, j):
                if j >= wrist:
                    return '.'
                if j >= wrist - 3:
                    return 'v' if j == wrist - 3 else 'L' if i % 2 else 'K'
                if j == wrist - 4:
                    return 'u'
                return 'c' if i == 0 or j in (0, 4) else 'Y' if i == 1 else 'C'
            return cells(width, ah, pixel)

        def trousers(width):
            boot = lh - 5
            def pixel(i, j):
                if j < boot:
                    if 3 <= j <= 4:
                        return 'L' if 0 < i < width - 1 else 'K'  # Knee patches.
                    return 'd' if i == 0 or j == 0 else 'Z' if i == 1 and j < 3 else 'D'
                if j == boot:
                    return 'g' if i == width // 2 else 'v'
                if j == lh - 1:
                    return 'V'
                return 'N' if j == lh - 2 else 'v' if i == 1 and j == boot + 1 else 'K' if i % 2 == 0 else 'L'
            return cells(width, lh, pixel)

        body = Spec(front=torso(bw, 'front'), back=torso(bw, 'back'), side=torso(bd, 'side'), top='C', bottom='d')
        arm = Spec(front=sleeve(aw), back=sleeve(aw), side=sleeve(ad), top='C', bottom='.')
        leg = Spec(front=trousers(lw), back=trousers(lw), side=trousers(ld), top='d', bottom='V')
        outfit_layers(s, paint, p, body, arm, leg, ENGINEER)
        toe(s, paint, 'plate', 'outfit_toe_plate', layer=True)
        # The skirt of the apron.
        width = bw - 2
        paint[p + '_drop'] = Spec(front=cells(width, 6, lambda i, j: 'K' if min(i, width - 1 - i) == 0 or j == 5 else
                                              'g' if j == 1 and i in (1, width - 2) else 'v' if j == 0 else 'V' if (i, j) in ((2, 3), (3, 4)) else 'L'),
                                  bands=['K'], bottom='V')
        add(s, Bone('tabard_front', (0, waist + 1.7, -bd / 2 - .34), [Box(-width / 2, 0, -.75, width, 6, 1, p + '_drop')],
                    deg(-7, 0, 0), 'body'))
        # Gloves for red-hot iron.
        arm_guards(s, paint, ['v', 'L', 'L', 'K'], wrist - 3.5, grow=1, part=p + '_glove', name='guard')
        # A pouch on one hip, a spanner through the belt on the other.
        paint[p + '_pouch'] = Spec(bands=['v', 'K', 'L'], front=grid('vvv', 'KgK', 'LLL'), bottom='V')
        add(s, Bone('pouch', (-bw / 2 + .6, waist + .2, -bd / 2 - .2), [Box(-1.5, 0, -1.6, 3, 3, 2, p + '_pouch')], deg(-4, 14, 6), 'body'))
        paint[p + '_spanner'] = Spec(bands=['i', 'M', 'M', 'N', 'M', 'N'], top='i', bottom='z')
        paint[p + '_jaw'] = Spec(bands=['i', 'N'], front=grid('i.i', 'MNM'), back=grid('i.i', 'MNM'), top='i', bottom='N')
        add(s, Bone('spanner_pouch', (bw / 2 + .5, waist - 1.6, -.4),
                    [Box(-.5, 0, -.5, 1, 6, 1, p + '_spanner'), Box(-1.5, -2, -.5, 3, 2, 1, p + '_jaw')], deg(12, 90, 0), 'body'))
        # The tank: copper hoops, a gauge and a bent pipe up to the shoulder.
        paint[p + '_tank'] = Spec(bands=['g', 'M', 'M', 'N', 'M', 'g'], front=grid('gggg', 'iMMN', 'iMMN', 'NNNN', 'iMMN', 'gggg'),
                                  back=grid('UggU', 'iMMN', 'MwwN', 'NWWN', 'iMMN', 'UggU'), top='N', bottom='z')
        paint[p + '_pipe'] = Spec(bands=['g', 'U'], top='k', bottom='U')
        add(s, Bone('tank_pouch', (0, 1.4, bd / 2 + .3), [Box(-2, 0, 0, 4, 6, 3, p + '_tank'), Box(.8, -3, .8, 1, 3, 1, p + '_pipe')],
                    deg(3, 0, 0), 'body'))
        # Goggles pushed up over the forehead.
        strap = cells(hw, 2, lambda i, j: 'v' if j == 0 else 'K')
        paint[p + '_strap'] = Spec(bands=['v', 'K'], front=strap, back=strap, top='.', bottom='.')
        paint[p + '_lens'] = Spec(front=grid('UggU', 'gj@g', 'gjjg', 'UggU'), bands=['U', 'g', 'g', 'U'], top='g', bottom='U')
        boxes = [Box(-hw / 2, -hh + .1, -hd / 2, hw, 2, hd, p + '_strap', .72)]
        for _, sign in SIDES:
            boxes.append(Box(sign * 2.25 - 2, -hh - 1, -hd / 2 - 1.75, 4, 4, 1, p + '_lens', -.25))
        add(s, Bone('goggles', (0, 0, 0), boxes, parent='head'))

    group(s, 'outfit', make)


def special_outfits(s, paint, race):
    """The clothes of the special classes this race can take (SPECIALS), one cut for each and the materials of its race."""
    hw, hh, hd = s['head']
    bw, bh, bd = s['body']
    aw, ah, ad = s['arm']
    lw, lh, ld = s['leg']
    waist = round(bh * .72)
    wrist = ah - (4 if ah >= 14 else 3)
    female = bool(s.get('fitted'))
    furred = race in ('beastfolk', 'ratman', 'lizardman')
    front, rear = -bd / 2 - .34, bd / 2 + .34

    def edge(i, w):
        return min(i, w - 1 - i)

    def mid(i, w):
        return abs(i - (w - 1) / 2)

    def flesh(i, j, w):
        """The race's own skin, fur or scales, with a little relief."""
        if race == 'lizardman':
            return 'O' if j % 3 == 2 and (i + j // 3) % 2 else 'F'
        if furred:
            return 'O' if (i * 5 + j * 3) % 11 == 0 else 'F'
        return 'S' if edge(i, w) == 0 or j % 5 == 4 else 's'

    def chest(face, w, i, j):
        """A bare torso: breastbone, ribs and belly in front, spine and shoulder blades behind."""
        if furred:
            pale = face == 'front' and mid(i, w) < w / 2 - 2
            return ('o' if j % 3 == 2 else 'f') if pale else flesh(i, j, w)
        if face == 'front':
            if j == 4 and mid(i, w) > .6:
                return 'X' if edge(i, w) else 'S'
            if mid(i, w) < 1:
                return 'S'
            return ';' if j in (1, 2) and 1 <= edge(i, w) <= 3 else 'S' if j > 4 and j % 2 == 0 and edge(i, w) > 1 else 's'
        if face == 'back':
            return 'X' if mid(i, w) < 1 and j % 2 else 'S' if j in (3, 4) and edge(i, w) == 2 else 's'
        return 'S' if j % 4 == 3 else 's'

    def wear(p, job, torso, sleeve, trousers, shoe='hide', top='C', sole='V'):
        """The fitted layer. Each function gives the token of a face ('front', 'back' or 'side'): (face, width, column, row)."""
        def cloth(fn, dims, lid, bottom):
            w, h, d = dims
            return Spec(front=cells(w, h, lambda i, j: fn('front', w, i, j)), back=cells(w, h, lambda i, j: fn('back', w, i, j)),
                        side=cells(d, h, lambda i, j: fn('side', d, i, j)), top=lid, bottom=bottom)
        outfit_layers(s, paint, p, cloth(torso, s['body'], top, 'd'), cloth(sleeve, s['arm'], sleeve('side', ad, 1, 0), '.'),
                      cloth(trousers, s['leg'], trousers('side', ld, 1, 0), sole), job)
        toe(s, paint, shoe, 'outfit_toe_' + shoe, layer=True)

    def piece(name, parent, pivot, turn, *boxes):
        """A bone with its boxes: (x, y, z, w, h, d, part[, inflate])."""
        add(s, Bone(name, pivot, [Box(*b) for b in boxes], deg(*turn), parent))

    def fan(name, parent, blades, part):
        """Single boxes on pivots of their own, each called {name}_n: (pivot, turn, box)."""
        for n, (pivot, turn, size) in enumerate(blades):
            piece('%s_%d' % (name, n), parent, pivot, turn, (*size, part))

    def folds(p, panel, top, length, flare, inflate=None):
        """The skirts of a robe or a coat: a band on the hips and two halves that follow the thighs and fold at the knees.
        {panel}: (face, width, column, row), and the sides are 'right' and 'left', both with the front on the right."""
        width, depth = bw + 2 * flare + bw % 2, bd + 2 * flare
        grids = {face: cells(w, length, lambda i, j: panel(face, w, i, j)) for face, w in
                 (('front', width), ('back', width), ('right', depth), ('left', depth))}
        grids['left'] = [row[::-1] for row in grids['left']]
        band = bh - top
        grow = inflate if inflate is not None else .08 if flare else .52
        paint[p + '_robe'] = Spec(**{face: rows[:band] for face, rows in grids.items()}, top=grids['back'][0][1], bottom='.')
        piece('robe', 'body', (0, top, 0), (0, 0, 0), (-width / 2, 0, -depth / 2, width, band, depth, p + '_robe', grow))
        half = width // 2
        for side, sign in SIDES:
            start = 0 if sign < 0 else half
            name = p + '_fold_' + side
            hem = grids['back'][band][1]
            paint[name] = Spec(front=[row[start:start + half] for row in grids['front'][band:]],
                               back=[row[half - start:width - start] for row in grids['back'][band:]],
                               right=grids['right'][band:] if sign < 0 else '.', left=grids['left'][band:] if sign > 0 else '.',
                               top='.' if hem == '.' else hem, bottom='.')
            leg = next(b for b in s['bones'] if b.name == side + '_leg')
            pants = next(b for b in reversed(s['bones']) if b.name == 'pants_' + side)
            pants.boxes.append(Box(sign * half / 2 - leg.pivot[0] - half / 2, 0, -depth / 2 + sign * .025, half, length - band, depth,
                                   name, .2 if flare else .42))

    def shoulder_caps(p, part, grow, height, angle, sides=('right', 'left'), name='pauldron'):
        """Pieces lying on the shoulders, raised towards the outside."""
        pauldrons(s, part, sides=sides, grow=grow, height=height, name=name)
        found = {}
        for bone in s['bones'][-len(sides):]:
            sign = -1 if bone.name.endswith('right') else 1
            bone.rotation = deg(0, 0, -sign * angle)
            bone.pivot = (bone.pivot[0] + sign * grow * .31, -1.4, 0)
            found[sign] = bone
        return found

    # The pieces that several classes hang from their belts -------------------------------------------------------------

    def flask(p, name, x, z, turn, big=False):
        w = 3 if big else 2
        paint[p + '_flask%d' % w] = Spec(front=grid('U[U', '$[[', '[$]') if big else grid('$[', '[]'), top='U',
                                         bands=[']', '[', ']'] if big else ['[', ']'], bottom=']')
        paint[p + '_cork'] = Spec(bands=['R'], top='R', bottom='K')
        piece(name, 'body', (x, waist + .6, z), turn, (-w / 2, 0, -w / 2, w, w, w, p + '_flask%d' % w), (-.5, -1, -.5, 1, 1, 1, p + '_cork'))

    def necromancer(p):
        # Bone, and what each race binds it with: rust and verdigris, black horn over embers, or dark silver.
        bone, old, bind = {'undead': ('B', '#', 'N'), 'demon': ('B', '#', '~'), 'dark_elf': ('B', '#', 'M')}[race]

        def torn(i, j):
            return zlib.crc32(b'%d.%d.%d' % (i, j, len(race))) % 9

        def torso(face, w, i, j):
            m = mid(i, w)
            if j in (waist, waist + 1):
                return bind if j == waist and i % 3 == 1 else 'D' if j == waist else 'd'
            if j > waist:
                return 'c' if i % 3 == 1 else 'C'
            if face == 'front' and j < waist:
                # The ribs of somebody else, sewn over the robe.
                if j < 4:
                    return 'D' if m == w / 2 - 1.5 - (j + 1) // 2 else 'x'
                if m < 1:
                    return bone if j % 2 else old
                if j % 2 == 0 and m < w / 2 - 1 - (j > waist - 3):
                    return bone if m < w / 2 - 2 else old
                return 'x' if m < w / 2 - 1 else 'C'
            if face == 'back':
                if m < 1:
                    return bone if j % 2 else 'x'
                if j == 2 and m < w / 2 - 1 or j == 3 and 1 < m < 3:
                    return old
            return 'x' if not torn(i, j) else 'c' if edge(i, w) == 0 or i % 3 == 0 else 'C'

        def sleeve(face, w, i, j):
            if j >= wrist:
                return '.'
            if j >= wrist - 5:
                return ')' if (i + j) % 5 == 0 else 'D' if (i + j * 2) % 4 else 'd'  # Shrouds wound round the forearms.
            return 'x' if not torn(i, j) else 'c' if i == 0 or j == 3 else 'C'

        def trousers(face, w, i, j):
            return 'V' if j == lh - 1 else 'K' if j >= lh - 4 else 'd' if j % 3 == 2 else 'x'

        def robe(face, w, i, j):
            length = bh + lh - 2 - (waist + 2)
            fall = length - 1 - torn(i, 3) // 3 - (2 if (i + w) % 4 == 1 else 0)
            if j > fall:
                return '.'
            if j == fall:
                return ')' if torn(i, 5) < 4 else 'x'
            if face == 'front' and mid(i, w) < 1.6:
                if mid(i, w) < 1 and j % 5 == 2:
                    return '('
                return 'D' if mid(i, w) < 1 else bind if j % 5 == 2 else 'd'
            return 'x' if not torn(i, j) else 'c' if i % 3 == 0 else 'C'

        wear(p, 'necromancer', torso, sleeve, trousers)
        folds(p, robe, waist + 2, bh + lh - 2 - (waist + 2), 1)
        # Wide torn cuffs.
        arm_guards(s, paint, ['C', 'c', 'D', 'x'], wrist - 4, grow=2, part=p + '_cuff')
        for face, w in (('front', aw + 2), ('back', aw + 2), ('side', ad + 2)):
            setattr(paint[p + '_cuff'], face, cells(w, 4, lambda i, j: '.' if j == 3 and i % 2 else ')' if j == 2 and i % 3 == 1 else 'CcCx'[j]))
        paint[p + '_cuff'].bottom = '.'
        # A tall collar with its edge in rags.
        w = bw + 2
        paint[p + '_collar'] = Spec(front=cells(w, 6, lambda i, j: '.' if j < 2 and (i + j) % 3 == 0 else 'd' if j > 1 else 'D'),
                                    back=cells(w, 6, lambda i, j: '.' if j < 2 and (w - 1 - i + j) % 3 == 0 else 'x' if i % 3 == 0 else 'C'),
                                    bands=['.', 'D', 'C', 'c', 'C', 'c'], top='.', bottom='c')
        piece('collar', 'body', (0, .4, bd / 2 + .5), (-40, 0, 0), (-w / 2, -6, -.4, w, 6, 1, p + '_collar'))
        paint[p + '_wing'] = Spec(side=cells(4, 5, lambda i, j: '.' if j == 0 and i % 2 else 'D' if j == 0 else 'c' if i % 2 else 'C'), bands=['D', 'C', 'c', 'C', 'c'], top='.', bottom='c')
        for side, sign in SIDES:
            piece('collar_' + side, 'body', (sign * (bw / 2 - .3), .5, -1.2), (-8, 0, sign * 30), (-.5, -5, -1, 1, 5, 4, p + '_wing'))
        # Shoulder blades with ribs that rise from them.
        g = aw + 1
        cap = cells(g, 2, lambda i, j: bone if j == 0 else 'k' if i % 2 else old)
        paint[p + '_blade'] = Spec(front=cap, back=cap, side=cells(ad + 1, 2, lambda i, j: bone if j == 0 else 'k' if i % 2 else old), top=bone, bottom='k')
        paint[p + '_rib'] = Spec(bands=[bone, bone, old, bind], top=bone, bottom=old)
        for sign, cap in shoulder_caps(p, p + '_blade', 1, 2, 12).items():
            side = 'right' if sign < 0 else 'left'
            fan('spike_' + side, 'pauldron_' + side, [((sign * (aw / 2 - .2), -.6, z), (z * 9, 0, sign * lean), (-.5, -4, -.5, 1, 4, 1))
                                                     for z, lean in ((-ad / 2 + .3, 38), (0, 52), (ad / 2 - .3, 38))], p + '_rib')
        # The skull that closes the robe.
        paint[p + '_skull'] = Spec(front=[bone * 4, 'k' + bone * 2 + 'k', '(' + old * 2 + '(', '.tt.'], bands=[bone, bone, old, '.'], top=bone, bottom='.')
        piece('brooch', 'body', (0, .9 if not female else .3, front - (.5 if female else 0)), (-6, 0, 0), (-2, 0, -1.2, 4, 4, 2, p + '_skull'))
        # A lantern for a soul, on a chain.
        paint[p + '_lantern'] = Spec(front=[bind * 3, bind + '(' + bind, '(((', bind * 3], side=[bind * 3, bind + '(' + bind, '()(', bind * 3],
                                     back=[bind * 3, bind + '(' + bind, '(((', bind * 3], top=old, bottom='z')
        paint[p + '_chain'] = Spec(bands=[bind, 'z', bind], top='.', bottom='.')
        piece('lantern_tasset', 'body', (bw / 2 + .7, waist + .5, front + .8), (-4, 0, -5), (-.5, 0, -.5, 1, 3, 1, p + '_chain'), (-1.5, 3, -1.5, 3, 4, 3, p + '_lantern'))
        # A crown of finger bones.
        rim = lambda n: [''.join('N' if i % 3 == 1 else 'z' if i % 3 else old for i in range(n))]
        paint[p + '_band'] = Spec(bands=[old], front=overlay(rim(hw), ['(('], hw // 2 - 1), back=rim(hw), side=rim(hd), top='.', bottom='.')
        piece('crown', 'head', (0, 0, 0), (0, 0, 0), (-hw / 2, -hh + 1, -hd / 2, hw, 1, hd, p + '_band', .7))
        paint[p + '_finger'] = Spec(bands=[bone, old, bone, bone], top=bone, bottom=old)
        fan('finger', 'head', [((x, -hh + .9, z), (lean, 0, x * 3), (-.5, -tall, -.5, 1, tall, 1)) for x, z, lean, tall in
                               ((-3.4, -hd / 2 - .3, 8, 3), (3.4, -hd / 2 - .3, 8, 3), (-hw / 2 - .4, 0, 0, 4), (hw / 2 + .4, 0, 0, 4),
                                (-2, hd / 2 + .4, -8, 4), (2, hd / 2 + .4, -8, 4))], p + '_finger')

    def plague_alchemist(p):
        rat = race == 'ratman'

        def patch(i, j):
            return zlib.crc32(b'%d %d %s' % (i // 3, j // 3, race.encode())) % 5

        def torso(face, w, i, j):
            m = mid(i, w)
            if j == waist:
                return 'g' if face == 'front' and m < 1 else 'v' if i % 3 == 1 else 'L'
            if j == waist + 1:
                return 'V' if i % 2 else 'K'
            if j > waist:
                return 'd' if edge(i, w) == 0 or j == bh - 1 else 'D'
            if face == 'front' and edge(i, w):
                # The bib: patches, big stitches and what splashed on them.
                if edge(i, w) == 1 or j == 1:
                    return 'g' if j == 1 and edge(i, w) == 1 else 'R' if (i + j) % 2 else 'K'
                if j == 0:
                    return 'C'
                if (i, j) in ((3, 4), (2, 5), (3, 5), (4, waist - 1)):
                    return '[' if j != 5 or i != 2 else ']'
                return 'K' if patch(i, j) == 2 else 'v' if patch(i, j) == 0 else 'L'
            if face == 'back' and m > .9 and abs(m - abs(j - 3) * .8) < .7:
                return 'K'
            return 'R' if patch(i, j) == 1 and (i + j) % 3 == 0 else 'D' if patch(i, j) == 1 else 'c' if i % 4 == 0 or not j else 'C'

        def sleeve(face, w, i, j):
            if j >= wrist:
                return 'K' if j == wrist else 'L'  # Gloves.
            if j >= wrist - 5:
                return 'K'
            return 'R' if patch(i, j) == 1 and j % 2 else 'D' if patch(i, j) == 1 else 'c' if i == 0 or j == 3 else 'C'

        def trousers(face, w, i, j):
            if j >= lh - 2:
                return '.'
            if j >= lh - 6:
                return 'R' if j % 2 else 'K'
            return 'L' if 3 <= j <= 4 and 0 < i < w - 1 else 'd' if i == 0 or j == 0 else 'D'

        wear(p, 'plague_alchemist', torso, sleeve, trousers, 'paw' if rat else 'bare', sole='.')
        # The skirt of the apron, burnt by acids.
        w, h = bw - 1, min(7, lh - 3)
        paint[p + '_drop'] = Spec(front=cells(w, h, lambda i, j: '.' if j == h - 1 and i % 3 == 1 else 'R' if edge(i, w) == 0 and j % 2 or j == 3 and i % 2 else
                                              'K' if edge(i, w) == 0 or j == h - 1 else '[' if (i, j) in ((1, 4), (2, 4), (w - 2, 1)) else ']' if (i, j) in ((2, 5), (w - 3, 1)) else
                                              'D' if patch(i + 1, j + 2) == 1 else 'v' if j == 0 else 'L'), bands=['K'], bottom='.')
        piece('tabard_front', 'body', (0, waist + 1.7, front), (-7, 0, 0), (-w / 2, 0, -.75, w, h, 1, p + '_drop'))
        # Gauntlets up to the elbow.
        arm_guards(s, paint, ['v', 'L', 'K', 'L', 'K'], wrist - 4.4, grow=1, part=p + '_glove')
        paint[p + '_glove'].front = cells(aw + 1, 5, lambda i, j: 'g' if j == 1 and i == 1 else '[' if (i, j) in ((2, 3), (1, 4)) else 'vLKLK'[j])
        # Flasks on the belt.
        flask(p, 'flask_pouch_0', -bw / 2 + .9, front - 1, (-4, 0, 8))
        flask(p, 'flask_pouch_1', bw / 2 - .7, front - 1, (-4, 0, -6))
        flask(p, 'flask_pouch_2', bw / 2 + 1.3, .2, (0, 0, -9), True)
        # A demijohn in its wicker, with a hose that goes over the shoulder.
        paint[p + '_jar'] = Spec(front=['K' * 5] * 6, back=grid('UgggU', ']$]]]', '[$[[[', '[[[$[', 'RKRKR', 'KRKRK'),
                                 side=grid('UgU', ']]]', '[$[', '[[[', 'KRK', 'RKR'), top='U', bottom='K')
        paint[p + '_neck'] = Spec(bands=['R', 'U'], top='R', bottom='U')
        paint[p + '_hose'] = Spec(bands=['K', 'V'] * 4, top='K', bottom='K')
        piece('jar_pouch', 'body', (0, 1, rear), (4, 0, 0), (-2.5, 0, 0, 5, 6, 3, p + '_jar'), (-1, -2, .5, 2, 2, 2, p + '_neck'))
        piece('hose_pouch', 'body', (bw / 2 - 1.4, -.9, 0), (0, 0, 0), (-.5, -.3, -bd / 2 - .6, 1, 1, bd + 3, p + '_hose'), (-.5, .6, -bd / 2 - .8, 1, 4, 1, p + '_hose'))
        # The beak, stuffed with herbs, over the nose. It leaves the eyes free, and the goggles rest on the forehead.
        top = -hh + s['face_eye'] + 1
        w, h, d = (6, 5, 4) if rat else (4, 4, 4)
        paint[p + '_beak'] = Spec(front=cells(w, h, lambda i, j: 'K' if mid(i, w) < 1 else 'R'),
                                  side=cells(d, h, lambda i, j: 'K' if i == 0 or j == h - 1 and i % 2 else 'g' if i == 1 and j == 1 else 'V' if j == 2 and i > 1 else 'R'),
                                  back='K', top=cells(w, d, lambda i, j: 'K' if mid(i, w) < 1 and j % 2 or j == 0 else 'R'), bottom='K')
        paint[p + '_beak1'] = Spec(bands=['R', 'R', 'K'], side=grid('RRgR', 'VVRR', 'KRKR'), top=cells(w - 2, 4, lambda i, j: 'K' if mid(i, w - 2) < 1 and j % 2 else 'R'), bottom='V')
        paint[p + '_beak2'] = Spec(bands=['R', 'K'], top='R', bottom='V')
        z = -hd / 2 - d + .6
        piece('beak', 'head', (0, top + .1, 0), (0, 0, 0), (-w / 2, 0, z, w, h, d, p + '_beak', .12))
        piece('beak_middle', 'beak', (0, .2, z), (10, 0, 0), (-w / 2 + 1, 0, -3.6, w - 2, 3, 4, p + '_beak1'))
        piece('beak_tip', 'beak_middle', (0, .4, -3.4), (14, 0, 0), (-1, 0, -2.8, 2, 2, 3, p + '_beak2'))
        paint[p + '_strap'] = Spec(bands=['K'], top='.', bottom='.')
        paint[p + '_lens'] = Spec(front=grid('UggU', 'g$[U', 'g[]U', 'UggU'), bands=['U', 'g', 'g', 'U'], top='g', bottom='U')
        piece('goggles', 'head', (0, -hh, 0), (0, 0, 0), (-hw / 2, .7, -hd / 2, hw, 1, hd, p + '_strap', .72),
              *((sign * 2.25 - 2, -1.4, -hd / 2 - 1.75, 4, 4, 1, p + '_lens', -.25) for _, sign in SIDES))

    def beast_master(p):
        lizard = race == 'lizardman'

        def torso(face, w, i, j):
            m = mid(i, w)
            if j in (waist, waist + 1):
                return ('t' if j == waist and i % 3 == 1 else 'L') if j == waist else 'K'
            if j > waist:
                return 'Π' if (i + j) % 3 == 0 else 'π'
            if female and 2 <= j <= 5:
                # A band of hide laced in the middle.
                return 'Π' if j == 5 else 'R' if face == 'front' and m < 1 else 'ρ' if j == 2 and i % 2 else 'π'
            if face in ('front', 'back') and abs(m - abs(j - 4) * .85) < .75:
                return 'g' if j == 4 and m < 1 else 'v' if j % 3 == 0 else 'L'
            return chest(face, w, i, j)

        def sleeve(face, w, i, j):
            if j >= wrist:
                return '.'
            return 'K' if j == 4 else 'R' if j == 5 else 'p' if j == 7 and i % 2 else flesh(i, j, w)

        def trousers(face, w, i, j):
            if j >= lh - 2:
                return '.'
            if j < 6:
                return 'ρ' if j == 5 and i % 2 else 'Π' if j == 5 or i == 0 else 'd' if (i + j) % 4 == 0 else 'D'
            return 'R' if j in (8, 10) else 'K' if j == 9 else flesh(i, j, w)

        wear(p, 'beast_master', torso, sleeve, trousers, 'paw', top='F', sole='.')

        def fur(w, h, fringe=1):
            return cells(w, h, lambda i, j: '.' if j >= h - fringe and (i * 2 + j) % 3 == 0 else 'πππρΠπρ'[zlib.crc32(b'%d %d' % (i, (j + i % 3) // 3)) % 7])
        # A mantle of furs, two layers of it.
        w, d = bw + 4, bd + 3
        paint[p + '_mantle'] = Spec(front=fur(w, 3), back=fur(w, 3), side=fur(d, 3), top=fur(w, d, 0), bottom='Π')
        piece('mantle', 'body', (0, 0, 0), (0, 0, 0), (-w / 2, -1.3, -d / 2, w, 3, d, p + '_mantle'))
        g, d = aw + 2, ad + 2
        paint[p + '_tuft'] = Spec(front=fur(g, 4, 2), back=fur(g, 4, 2), side=fur(d, 4, 2), top=fur(g, d, 0), bottom='Π')
        shoulder_caps(p, p + '_tuft', 2, 4, 9)
        # The pelt on the back.
        length = bh - 1
        paint[p + '_pelt'] = Spec(front=fur(bw + 2, length, 2), back=overlay(fur(bw + 2, length, 2), ['Π' if j % 2 else '0' for j in range(length - 2)], bw // 2 + 1), bands=['π'], top='π', bottom='.')
        piece('cape', 'body', (0, 0, bd / 2 + .8), (7, 0, 0), (-bw / 2 - 1, 0, 0, bw + 2, length, 1, p + '_pelt'))
        # The head of the beast it was, on the left shoulder: a wolf's, or a skull among the lizardmen.
        x = bw / 2 + 1.6
        if lizard:
            paint[p + '_beast'] = Spec(front=grid('BBBB', 'kBBk', '#BB#'), side=grid('BBBB', 'BBkB', '##BB'), bands=['B', 'B', '#'], top='B', bottom='#')
            paint[p + '_snout'] = Spec(front=grid('kBk', 'ttt'), side=grid('BBB', 't#t'), bands=['B', '#'], top='B', bottom='#')
            paint[p + '_ear'] = Spec(bands=['#', 'B', '#'], top='B', bottom='#')
        else:
            paint[p + '_beast'] = Spec(front=grid('πρρπ', 'kππk', 'ΠρρΠ'), side=grid('Ππππ', 'ππkπ', 'ΠΠππ'), bands=['π', 'π', 'Π'], top='Π', bottom='Π')
            paint[p + '_snout'] = Spec(front=grid('kkk', 'tρt'), side=grid('ππρ', 'tΠt'), bands=['π', 'Π'], top='π', bottom='Π')
            paint[p + '_ear'] = Spec(bands=['Π', 'π', 'π'], top='Π', bottom='Π')
        piece('shoulder_beast', 'body', (x + .9, -2.2, -1.2), (10, 14, 8), (-2, -2.4, -2.6, 4, 3, 4, p + '_beast'), (-1.5, -1.2, -5.2, 3, 2, 3, p + '_snout'),
              (-2, -4.6, -.4, 1, 3, 1, p + '_ear'), (1, -4.6, -.4, 1, 3, 1, p + '_ear'))
        # Teeth on a cord.
        w = 6
        paint[p + '_teeth'] = Spec(front=grid('RKRRKR', 't.BB.t', '..tt..'), bands=['R', '.', '.'], top='R', bottom='.')
        piece('brooch', 'body', (0, 1.4 if not female else .2, front - (.5 if not female else 0)), (-8, 0, 0), (-w / 2, 0, -.8, w, 3, 1, p + '_teeth'))
        # Bracers with claws over the hands.
        arm_guards(s, paint, ['ρ', 'L', 'K', 'v'], wrist - 4, grow=1, part=p + '_bracer', name='bracer')
        paint[p + '_bracer'].front = cells(aw + 1, 4, lambda i, j: 't' if j == 2 and i % 2 else 'ρLKv'[j] if j or i % 2 else 'π')
        paint[p + '_claw'] = Spec(bands=['t', 'B', '#'], top='B', bottom='#')
        for side, sign in SIDES:
            x = arm_centre(s, side) + sign * (aw / 2 + .7)
            piece('bracer_claws_' + side, side + '_arm', (x, wrist - 2.4, 0), (0, 0, -sign * 9), *((-.5, 0, z - .5, 1, 3, 1, p + '_claw') for z in (-1.4, 0, 1.4)))
        # A loincloth of hide, a horn to call with and a coiled rope.
        w = 5 if bw % 2 else 4
        paint[p + '_drop'] = Spec(front=cells(w, 6, lambda i, j: '.' if j == 5 and i % 2 else 'K' if edge(i, w) == 0 else 'p' if (j == 2 and mid(i, w) < 1) or (j == 3 and mid(i, w) >= 1) else 'v' if j == 0 else 'D'), bands=['K'], bottom='.')
        piece('tabard_front', 'body', (0, waist + 1.7, front), (-7, 0, 0), (-w / 2, 0, -.75, w, 6, 1, p + '_drop'))
        paint[p + '_horn'] = Spec(bands=['g', 'B', 'a', 'B'], top='g', bottom='B')
        paint[p + '_horn1'] = Spec(bands=['#', 'k'], top='B', bottom='k')
        piece('horn_pouch', 'body', (-bw / 2 - .6, waist + .4, -.6), (24, 0, 10), (-1, 0, -1, 2, 4, 2, p + '_horn'), (-.5, 3.4, -.2, 1, 2, 1, p + '_horn1'))
        paint[p + '_coil'] = Spec(front=grid('LvL', 'v.K', 'KLK'), back=grid('LvL', 'K.v', 'KLK'), side=grid('v', 'L', 'K'), bands=['L'], top='v', bottom='K')
        piece('coil_pouch', 'body', (bw / 2 + .5, waist + .3, 0), (0, 90, 0), (-1.5, 0, -.5, 3, 3, 1, p + '_coil', .2))

    def colossus(p):
        troll = race == 'troll'
        tie = 'R' if troll else 'M'
        moss = 'Q' if troll else 'σ'

        def rock(w, h, mark=True):
            """A worked slab: a lit edge, a crack, and moss or a chisel mark."""
            def pixel(i, j):
                if j == 0 or i == 0:
                    return moss if (i * 3 + j) % 5 == 1 else 'ς'
                if j == h - 1 or i == w - 1:
                    return 'Σ'
                if mark and h > 3 and i - 1 == (j * 2) % 5:
                    return 'Σ'
                return 'ς' if (i * 7 + j * 5) % 9 == 0 else 'σ'
            return cells(w, h, pixel)

        def slab(name, w, h, d, **faces):
            paint[p + name] = Spec(**{**dict(front=rock(w, h), back=rock(w, h, False), side=rock(d, h, False), top=rock(w, d, False), bottom='Σ'), **faces})

        def torso(face, w, i, j):
            m = mid(i, w)
            if waist - 1 <= j <= waist + 1:
                return 'K' if j == waist else 'V'
            if j > waist:
                return 'd' if i % 3 == 0 else 'D'
            if female and 1 <= j <= 5:
                return 'R' if j in (1, 5) and i % 2 else 'K' if j in (1, 5) else 'd' if (i + j) % 4 == 0 else 'D'
            slope = i if face == 'front' else w - 1 - i
            if face != 'side' and abs(slope - j * w / waist) < .8:
                return tie if j % 2 else 'K' if troll else 'z'  # The rope or chain that holds the shoulder.
            return chest(face, w, i, j)

        def sleeve(face, w, i, j):
            return '.' if j >= wrist else 'R' if j == 5 else 'K' if j == 6 else flesh(i, j, w)

        def trousers(face, w, i, j):
            if troll and j >= lh - 2:
                return '.'
            if j < 4:
                return 'd' if j == 3 and i % 2 else 'D' if i else 'd'
            return 'R' if j == lh - 2 and not troll else 'K' if j >= lh - 3 and not troll else flesh(i, j, w)

        wear(p, 'colossus', torso, sleeve, trousers, 'bare', top='s', sole='.')
        # A girdle as wide as a hand, with a millstone for a buckle.
        w = bw
        belt_front = cells(w, 4, lambda i, j: tie if j in (0, 3) and i % 2 else 'V' if j in (0, 3) else 'g' if j == 1 and edge(i, w) == 1 else 'v' if j == 1 else 'L')
        paint[p + '_girdle'] = Spec(front=belt_front, back=belt_front, side=cells(bd, 4, lambda i, j: tie if j in (0, 3) and i % 2 else 'V' if j in (0, 3) else 'v' if j == 1 else 'L'), top='K', bottom='V')
        piece('girdle', 'body', (0, waist - 1.5, 0), (0, 0, 0), (-w / 2, 0, -bd / 2, w, 4, bd, p + '_girdle', .75))
        slab('_mill', 5, 5, 1, front=grid('.ςςς.', 'ςσΣσσ', 'ςΣkΣσ', 'σσΣσΣ', '.σΣΣ.'), back='.')
        piece('girdle_tasset', 'body', (0, waist - 2.2, -bd / 2 - 1), (0, 0, 0), (-2.5, 0, -1, 5, 5, 1, p + '_mill', .15))
        # Two storeys of rock on the left shoulder, one on the right.
        slab('_boulder', aw + 3, 4, ad + 2)
        slab('_crag', aw, 3, ad - 1)
        slab('_spur', 2, 3, 2)
        left = shoulder_caps(p, p + '_boulder', 3, 4, 7, ('left',), 'pauldron')[1]
        left.boxes[0] = Box(-(aw + 3) / 2, -2, -(ad + 2) / 2, aw + 3, 4, ad + 2, p + '_boulder')
        piece('pauldron_crag', 'pauldron_left', (.5, -2, 0), (4, 14, 5), (-aw / 2, -2.4, -(ad - 1) / 2, aw, 3, ad - 1, p + '_crag'), (aw / 2 - 1.6, -4.2, -1, 2, 3, 2, p + '_spur'))
        slab('_slab', aw + 1, 3, ad + 1, front=overlay(rock(aw + 1, 3), [tie, 'K', tie], 2), back=overlay(rock(aw + 1, 3), [tie, 'K', tie], 2))
        shoulder_caps(p, p + '_slab', 1, 3, 10, ('right',), 'pauldron')
        # A breastplate cut from a flagstone, hung from the neck.
        if not female:
            slab('_flag', 6, 5, 1, front=overlay(rock(6, 5), [tie, 'K'], 1))
            piece('brooch', 'body', (1.6, 1, front), (-4, 0, 7), (-3, 0, -.9, 6, 5, 1, p + '_flag'))
        # Stone on the forearms, the hips and the shins, roped on.
        w, d = aw + 1, ad + 1
        bands = lambda n: overlay(rock(n, 5), [''.join(tie if i % 2 else 'K' for i in range(n))], 0, 3)
        arm_guards(s, paint, ['σ'] * 5, wrist - 5, grow=1, part=p + '_vambrace')
        paint[p + '_vambrace'] = Spec(front=bands(w), back=bands(w), side=bands(d), top='ς', bottom='Σ')
        slab('_tasset', 4, 6, 1, front=overlay(rock(4, 6), [tie, tie], 1))
        for side, sign in SIDES:
            piece('tasset_' + side, 'body', (sign * (bw / 2 + .5), waist + 2, -1.2), (0, -sign * 78, 0), (-2, 0, -.6, 4, 6, 1, p + '_tasset'))
        paint[p + '_greave'] = Spec(front=rock(lw, 4), back=['R' * lw, 'K' * lw, 'R' * lw, 'K' * lw], side=overlay(rock(ld, 4), ['RKR'], 0, 1), top='ς', bottom='Σ')
        for side in ('right', 'left'):
            piece('boot_' + side, side + '_leg', (0, lh // 2 + 1, 0), (0, 0, 0), (-lw / 2, 0, -ld / 2, lw, 4, ld, p + '_greave', .45))
        # What cloth there is: a rag in front and another behind, and the end of the chain.
        w = 4
        paint[p + '_drop'] = Spec(front=cells(w, 6, lambda i, j: '.' if j == 5 and i in (1, 2) else 'd' if (i + j) % 3 == 0 else 'D'), bands=['d'], bottom='.')
        paint[p + '_drop'].back = paint[p + '_drop'].front
        piece('tabard_front', 'body', (0, waist + 2.2, front - .4), (-6, 0, 0), (-w / 2, 0, -.75, w, 6, 1, p + '_drop'))
        piece('tabard_back', 'body', (0, waist + 2.2, rear + .4), (6, 0, 0), (-w / 2, 0, -.25, w, 6, 1, p + '_drop'))
        links = ['M', 'z'] * 3 if not troll else ['R', 'K'] * 3
        paint[p + '_links'] = Spec(bands=links, top=links[0], bottom=links[1])
        piece('links_tasset', 'body', (-bw / 2 + 2.2, waist + 2, front - .9), (-4, 0, 6), (-.5, 0, -.5, 1, 6, 1, p + '_links'))

    def rune_guardian(p):
        RUNES = (('=.=', '===', '=.=', '=.=', '=.='), ('.=.', '===', '=.=', '.=.', '.=.'), ('==.', '=.=', '==.', '=.=', '=.='))

        def carve(field, n, x, y):
            """Cut rune {n}: lit inside, with a shadow under it."""
            field = overlay(field, [row.replace('.', ' ').replace('=', '_') for row in RUNES[n]], x, y + 1)
            return overlay(field, [row.replace('.', ' ') for row in RUNES[n]], x, y)

        def plate(w, h, n=None):
            field = cells(w, h, lambda i, j: '?' if j in (0, h - 1) and edge(i, w) else ',' if j in (0, h - 1) else 'i' if i == 0 else 'z' if i == w - 1 else
                          'g' if edge(i, w) == 1 and j in (1, h - 2) and h > 4 and w > 6 else 'N' if (i + j * 2) % 7 == 0 else 'M')
            return field if n is None else carve(field, n, (w - 3) // 2, max(1, (h - 5) // 2))

        def torso(face, w, i, j):
            m = mid(i, w)
            if j == waist:
                return '=' if face == 'front' and m < 1 else 'g' if i % 3 == 1 else 'L'
            if j == waist + 1:
                return '?' if face == 'front' and m < 2 else 'K'
            if j > waist:
                return 'c' if i % 4 == 0 else 'C'
            if face == 'front':
                if m < 3:
                    # Plates of the breast, one over the other.
                    row = (j - 1) % 4
                    return '?' if j == 0 else '=' if row == 1 and m == 1 or row == 2 and m < 1 else '_' if row == 2 and m == 1 else 'N' if row == 3 else 'M' if m < 2 or row else 'i'
                return '?' if m == 3 else 'c' if j % 3 == 2 else 'C'
            return '?' if j == waist - 1 else 'c' if i % 4 == 0 else 'Y' if j == 1 else 'C'

        def sleeve(face, w, i, j):
            if j >= wrist:
                return '.'
            return ',' if j == wrist - 1 else 'c' if i == 0 or j % 4 == 3 else 'Y' if i == 1 and j < 3 else 'C'

        def trousers(face, w, i, j):
            boot = lh - 5
            return 'd' if j < boot and (i == 0 or j == 0) else 'D' if j < boot else '?' if j == boot else 'z' if j == lh - 1 else 'N' if i == 0 or j == lh - 3 else 'M'

        length = bh + lh - 3 - (waist + 2)

        def skirts(face, w, i, j):
            if face == 'front' and mid(i, w) < 1:
                return '.' if j > 2 else 'K'
            if j >= length - 3:
                return ',' if j == length - 1 else '?' if j == length - 3 else ('=' if i % 4 == 1 else '_' if i % 4 == 2 else 'N')
            if face == 'front' and mid(i, w) < 2:
                return '?'
            return 'c' if i % 4 == 0 else 'Y' if i % 4 == 1 and j < 3 else 'C'

        wear(p, 'rune_guardian', torso, sleeve, trousers, 'plate')
        folds(p, skirts, waist + 2, length, 0, .6)
        # Square shoulders of carved stone and iron, a rune on each side.
        w, d = aw + 3, ad + 3
        paint[p + '_pauldron'] = Spec(front=plate(w, 5), back=plate(w, 5), side=overlay(plate(d, 5), ['= =', '===', '= ='], (d - 3) // 2, 1), top=plate(w, d), bottom='z')
        shoulder_caps(p, p + '_pauldron', 3, 5, 4)
        # The tablet of the ancestors on the back.
        field = carve(carve(cells(8, 12, lambda i, j: '.' if j == 0 and edge(i, 8) == 0 else 'ς' if j == 0 or i == 0 else 'Σ' if j == 11 or i == 7 else '?' if edge(i, 8) == 1 and 0 < j < 11 and j % 2 else
                                          'Σ' if (i * 5 + j * 3) % 11 == 0 else 'σ'), 0, 3, 1), 1, 2, 6)
        paint[p + '_tablet'] = Spec(front='Σ', back=field, bands=['ς'] + ['σ', 'Σ', 'σ'] * 4, top='ς', bottom='Σ')
        piece('tablet_pouch', 'body', (0, -1.6, rear + .1), (3, 0, 0), (-4, 0, 0, 8, 12, 2, p + '_tablet'))
        # A stiff collar, a slab that hangs over the skirts, gauntlets.
        w = bw + 1
        paint[p + '_collar'] = Spec(bands=['?', 'C', 'c'], top='?', bottom='c')
        piece('collar', 'body', (0, 0, 0), (0, 0, 0), (-w / 2, -2, bd / 2 - .4, w, 3, 1, p + '_collar'),
              *((sign * (w / 2 - .5) - .5, -1.6, -bd / 2 + .4, 1, 3, bd - 1, p + '_collar') for _, sign in SIDES))
        paint[p + '_slab'] = Spec(front=plate(5, 8, 2), bands=['i', 'M', 'N', 'M', 'N', 'M', 'N', ','], top='?', bottom='z')
        piece('tabard_front', 'body', (0, waist + 1.6, front - .5), (-6, 0, 0), (-2.5, 0, -.8, 5, 8, 1, p + '_slab'))
        arm_guards(s, paint, ['?', 'M', 'N', 'M', ','], wrist - 5, grow=1, part=p + '_gauntlet')
        for face, w in (('front', aw + 1), ('back', aw + 1), ('side', ad + 1)):
            setattr(paint[p + '_gauntlet'], face, overlay([t * w for t in '?MNM,'], ['=' * (w - 2), ' _' + ' ' * (w - 4)], 1, 2))
        # The brow of a helmet, open above.
        rim = lambda n: cells(n, 2, lambda i, j: 'N' if j == 0 and i % 3 else 'g' if j == 0 else ',' if i % 2 else '?')
        paint[p + '_brow'] = Spec(front=rim(hw), back=rim(hw), side=rim(hd), top='.', bottom='.')
        paint[p + '_sign'] = Spec(front=grid('i?i', '=N=', '===', ',=,'), bands=['i', 'M', 'N', ','], top='?', bottom='z')
        paint[p + '_cheek'] = Spec(bands=['?', 'M', 'N', 'M'], top='i', bottom=',')
        piece('crown', 'head', (0, -hh, 0), (0, 0, 0), (-hw / 2, .4, -hd / 2, hw, 2, hd, p + '_brow', .7), (-1.5, -1.5, -hd / 2 - 1.5, 3, 4, 1, p + '_sign'),
              *((sign * (hw / 2 + .6) - .5, 2.4, -2, 1, 4, 3, p + '_cheek') for _, sign in SIDES))

    def moon_dancer(p):
        dark = race == 'dark_elf'

        def across(face, w, i):
            """How far to the left of the wearer a column is, from 0 to 1."""
            return i / (w - 1) if face == 'front' else 1 - i / (w - 1) if face == 'back' else .5

        def torso(face, w, i, j):
            a = across(face, w, i)
            if j == waist:
                return '<' if i % 2 else '>'
            if j > waist:
                return 'd' if (i + j) % 4 == 0 else 'D'
            # One band crosses the breast from the left shoulder; the waist is bare.
            cut = 1 - a - j * .17
            if face == 'side':
                cut = -1 if j > 1 else 1
            cloth = cut < .12 or female and 2 <= j <= 5
            low = waist - 3 + (1 if a < .4 else 0)
            if cloth and j < low:
                if j == low - 1 or not female and 0 <= cut < .12 or female and j == 2 and a < .5:
                    return '<'
                return 'c' if (i + j) % 4 == 3 else 'Y' if (i + j) % 4 == 1 else 'C'
            return chest(face, w, i, j)

        def sleeve(face, w, i, j):
            if j >= wrist:
                return '.'
            if j >= wrist - 4:
                return '>' if (i + j) % 3 == 0 else 'Z'  # Bound wrists.
            return '<' if j == 3 else ';' if i == 1 and j < 3 else flesh(i, j, w)

        def trousers(face, w, i, j):
            if j < lh - 6:
                return 'd' if i == 0 else 'D'
            return '<' if j == lh - 6 else 'V' if j == lh - 1 else 'K' if j == lh - 2 else '>' if (i + j) % 3 == 0 else 'Z'

        length = bh + lh - 2 - (waist + 2)

        def veil(face, w, i, j):
            # The hem climbs from the left ankle to the right hip.
            a = {'right': 0, 'left': 1}.get(face, across(face, w, i))
            hem = round(3 + (length - 4) * a ** 1.4)
            if j > hem:
                return '.'
            if j == hem:
                return '<'
            if j == hem - 1:
                return '>' if i % 2 else 'D'
            return 'Y' if (i * 2 + j) % 7 == 0 else 'c' if i % 3 == 0 else '<' if (i * 5 + j * 3) % 19 == 0 else 'C'

        wear(p, 'moon_dancer', torso, sleeve, trousers, top='s')
        folds(p, veil, waist + 2, length, 1)

        def crescent(n, x, y):
            """A moon {n} texels wide, bitten by another whose centre is moved by x and y."""
            c, r = (n - 1) / 2, n / 2
            def pixel(i, j):
                if math.hypot(i - c, j - c) > r - .1 or math.hypot(i - c - x, j - c - y) < r * .78:
                    return '.'
                return '>' if n > 6 and j > c and math.hypot(i - c, j + 1 - c) > r - .1 else '<'
            return cells(n, n, pixel)

        def moon(name, n, x, y):
            face = crescent(n, x, y)
            paint[p + name] = Spec(front=face, back=[row[::-1] for row in face], bands=['.'], top='.', bottom='.')
        # A moon with its horns up on the brow, another that gathers the sashes behind, small ones on the belt and the shoulder.
        moon('_brow', 9, 0, -2.2)
        paint[p + '_thread'] = Spec(bands=['<'], front=[''.join('<' if i % 2 else '>' for i in range(hw))], top='.', bottom='.')
        paint[p + '_drop'] = Spec(bands=['j'], top='<', bottom='j')
        piece('tiara', 'head', (0, -hh, 0), (0, 0, 0), (-hw / 2, 1.3, -hd / 2, hw, 1, hd, p + '_thread', .62))
        piece('tiara_moon', 'tiara', (0, 2.2, -hd / 2 - .7), (-7, 0, 0), (-4.5, -9, -.9, 9, 9, 1, p + '_brow'), (-.5, -1.9, -1.4, 1, 1, 1, p + '_drop'))
        moon('_knot', 7, 0, -2)
        piece('clasp_back', 'body', (0, waist - 2, rear + .9), (4, 0, 0), (-3.5, -2, 0, 7, 7, 1, p + '_knot'))
        moon('_clasp', 5, 0, -1.3)
        piece('clasp_tasset', 'body', (0, waist - 1.4, front - .2), (0, 0, 0), (-2.5, 0, -.8, 5, 5, 1, p + '_clasp', -.2))
        blade = crescent(6, 0, 1.9)
        paint[p + '_blade'] = Spec(side=blade, bands=['.'], top='.', bottom='.')
        paint[p + '_cap'] = Spec(bands=['<', 'C'], front=cells(aw + 1, 2, lambda i, j: '<' if not j else 'C' if i % 2 else 'c'), top='C', bottom='c')
        cap = shoulder_caps(p, p + '_cap', 1, 2, 14, ('left',))[1]
        piece('pauldron_moon', cap.name, (aw / 2 + .2, -.5, 0), (0, 0, 24), (-.5, -4.6, -3, 1, 6, 6, p + '_blade'))
        # Long sashes: one in front, two behind, and a sleeve that only the left arm has.
        def sash(name, w, h):
            paint[p + name] = Spec(front=cells(w, h, lambda i, j: '.' if j == h - 1 and i % 2 else '<' if j == h - 2 else 'Z' if (i + j) % 4 == 0 else 'd' if i == 0 else 'D'), bands=['d'], top='D', bottom='.')
            paint[p + name].back = paint[p + name].front
        sash('_sash', 2, 10)
        sash('_ribbon', 3, 12)
        piece('tabard_front', 'body', (-bw / 2 + 1.6, waist + .8, front - .8), (-8, 0, 7), (-1, 0, -.6, 2, 10, 1, p + '_sash'))
        piece('tabard_back_right', 'body', (-1.4, waist + .6, rear + .7), (13, 0, 12), (-1.5, 0, -.4, 3, 12, 1, p + '_ribbon'))
        piece('tabard_back_left', 'body', (1.6, waist + .6, rear + .9), (19, 0, -9), (-1.5, 0, -.4, 3, 12, 1, p + '_ribbon'))
        w, d = aw + 3, ad + 3
        def bell(n):
            return cells(n, 5, lambda i, j: '.' if j == 4 and i % 3 == 1 else '<' if j == 3 else 'Y' if (i + j) % 4 == 0 else 'c' if i % 3 == 0 else 'C')
        paint[p + '_bell'] = Spec(front=bell(w), back=bell(w), side=bell(d), top='C', bottom='.')
        piece('guard_left', 'left_arm', (arm_centre(s, 'left') + .6, wrist - 6.6, 0), (0, 0, 0), (-w / 2, 0, -d / 2, w, 5, d, p + '_bell'))
        if dark:
            # Shards of the crystal of the caverns, on the shoulder that carries the moon.
            paint[p + '_shard'] = Spec(bands=['i', 'j', 'z'], top='i', bottom='j')
            fan('shoulder_shard', cap.name, [((x, -.6, z), (z * 10, 0, x * 16), (-.5, -tall, -.5, 1, tall, 1)) for x, z, tall in ((-.6, -1.2, 2), (.4, .2, 3), (-.4, 1.3, 2))], p + '_shard')

    def totem_shaman(p):
        BEADS = '{tp{gt'

        def torso(face, w, i, j):
            m = mid(i, w)
            if j == waist:
                return BEADS[i % 6]
            if j == waist + 1:
                return 'K' if i % 2 else 'L'
            if j > waist:
                return 'c' if i % 2 else 'C'
            if female and 2 <= j <= 5:
                return '{' if j == 3 and i % 3 == 1 else 'D' if j in (2, 5) else 'C' if (i + j) % 2 else 'c'
            # Turquoise spirals on the skin.
            if face == 'front' and m in (3, 4) and j == 3 or face == 'front' and m == 4 and 5 <= j <= 6 or face == 'front' and m == 2 and j == 6:
                return '{'
            if face == 'back' and j in (2, 5) and 1 <= m <= 3 or face == 'back' and m == 4 and 2 < j < 5:
                return '{'
            return chest(face, w, i, j)

        def sleeve(face, w, i, j):
            if j >= wrist:
                return '.'
            return '{' if j in (4, 6) and (i + j // 2) % 2 or j == 5 and not i % 2 else flesh(i, j, w)

        def trousers(face, w, i, j):
            if j < 3:
                return 'd' if i % 2 else 'D'
            if j >= lh - 5:
                return 'V' if j == lh - 1 else 'K' if j >= lh - 3 else BEADS[(i + j) % 6] if j == lh - 5 else 'R'
            return '{' if j == 4 and i % 2 else flesh(i, j, w)

        def straw(face, w, i, j):
            """Strips of bast and cloth, each as long as it came."""
            fall = 6 + zlib.crc32(b'%d %s' % (i, face.encode())) % 3
            if j > fall or j > 3 and (i * 3) % 7 == 0:
                return '.'
            if j == 0:
                return BEADS[i % 6]
            return 't' if j == fall and i % 3 == 0 else '{' if i % 5 == 2 and j > 1 else 'C' if i % 5 == 4 else 'u' if (i + j) % 3 == 0 else 'R'

        wear(p, 'totem_shaman', torso, sleeve, trousers, top='s')
        folds(p, straw, waist + 2, 9, 0, .6)
        # The totem on the back: a bird over two faces.
        pole = grid('|//|0', '{/|/{', 'k{/{k', '/||/0', '|gg/0', '00000', '|//|0', 'pk/kp', '/|//0', 'tktkt', '|kkk0', '00000', '{/{/{', '/{/{0')
        paint[p + '_pole'] = Spec(back=pole, front=cells(5, 14, lambda i, j: '0' if j % 5 == 0 else '/'), side=cells(4, 14, lambda i, j: '0' if j in (5, 11) else '{' if j in (2, 8) and i % 2 else '|' if i == 0 else '/'), top='|', bottom='0')
        wing = grid('|{//{//', '/|{//{/', '.0/|{//', '..0.0/|')
        paint[p + '_wing'] = Spec(front=wing, back=[row[::-1] for row in wing], bands=['|', '/', '0', '0'], top='|', bottom='0')
        paint[p + '_wing1'] = Spec(front=[row[::-1] for row in wing], back=wing, bands=['|', '/', '0', '0'], top='|', bottom='0')
        paint[p + '_bill'] = Spec(bands=['g', 'U'], top='g', bottom='U')
        piece('totem_pouch', 'body', (0, 7.6, rear + .2), (5, 0, 0), (-2.5, -14, 0, 5, 14, 4, p + '_pole'), (-1, -10.6, 3.6, 2, 2, 2, p + '_bill'))
        for side, sign in SIDES:
            piece('totem_pouch_' + side, 'totem_pouch', (sign * 2.4, -13.4, 2), (0, 0, -sign * 14), (-7 if sign < 0 else 0, 0, -.5, 7, 4, 1, p + ('_wing1' if sign > 0 else '_wing')))
        # A mask pushed up on the forehead, with its feathers.
        paint[p + '_visage'] = Spec(front=grid('|/{{{/|', '/pp/pp/', '/{k/k{/', '|//0//|', '/tktkt/', '.0///0.'), side=grid('/0', '|/', '{0', '|/', '/0', '.0'), back='0', top='|', bottom='0')
        piece('visage', 'head', (0, -hh + 2.3, -hd / 2 - .6), (-13, 0, 0), (-3.5, -6, -1.2, 7, 6, 2, p + '_visage', .1))
        for n, (x, lean, tall, tip) in enumerate(((-3, -34, 5, '{'), (-1.5, -15, 6, 't'), (0, 0, 7, 'p'), (1.5, 15, 6, 't'), (3, 34, 5, '{'))):
            paint[p + '_plume%d' % n] = Spec(bands=['k', tip, tip] + ['B' if tip != 't' else '{'] * (tall - 4) + ['R'], top='k', bottom='R')
            piece('visage_feather_%d' % n, 'visage', (x, -5.4, .2), (-6, 0, lean), (-.5, -tall, -.5, 1, tall, 1, p + '_plume%d' % n))
        # Carved shoulders: a face on the left, feathers on the right.
        w, d = aw + 2, ad + 2
        face = lambda n: overlay(cells(n, 4, lambda i, j: '|' if j == 0 else '0' if j == 3 else '/'), ['{ {', '   ', 'tkt'], (n - 3) // 2, 1)
        paint[p + '_idol'] = Spec(front=face(w), back=face(w), side=face(d), top='/', bottom='0')
        shoulder_caps(p, p + '_idol', 2, 4, 9, ('left',))
        paint[p + '_quill'] = Spec(front=grid('k', '{', '{', 'B', 'R'), back=grid('k', '{', '{', 'B', 'R'), side=grid('.k.', '{{}', '{{}', 'BB{', '.R.'), top='k', bottom='R')
        fan('shoulder_quill', 'right_arm', [((arm_centre(s, 'right') - 1.6, -1.6, z), (z * 9, 0, -lean), (-.5, -5, -1.5, 1, 5, 3)) for z, lean in ((-1.6, 46), (.2, 62), (2, 46))], p + '_quill')
        # Three strings of beads and a tooth.
        w = 7
        paint[p + '_beads'] = Spec(front=grid('{gt{tg{', 'p.{t{.p', '.tpgpt.', '...B...'), bands=['{', 't', '.', '.'], top='g', bottom='.')
        piece('brooch', 'body', (0, .2, front), (-6, 0, 0), (-w / 2, 0, -.9, w, 4, 1, p + '_beads'))
        arm_guards(s, paint, ['K', '{', 't', 'p', 'K'], wrist - 5, grow=1, part=p + '_bangle')
        for face, w in (('front', aw + 1), ('back', aw + 1), ('side', ad + 1)):
            setattr(paint[p + '_bangle'], face, cells(w, 5, lambda i, j: ('0' if i % 2 else '/') if j in (0, 4) else 't' if j == 2 and i % 2 else '{p{'[j - 1]))
        # A rattle on the hip.
        paint[p + '_gourd'] = Spec(bands=['|', '{', '/'], front=grid('|/|', '{t{', '/|0'), top='/', bottom='0')
        paint[p + '_grip'] = Spec(bands=['R', 'K', 'R'], top='R', bottom='K')
        piece('gourd_pouch', 'body', (bw / 2 + .4, waist + .6, front + .6), (-6, 0, -12), (-.5, 0, -.5, 1, 3, 1, p + '_grip'), (-1.5, 2.6, -1.5, 3, 3, 3, p + '_gourd'))

    def monster_hunter(p):
        def torso(face, w, i, j):
            m = mid(i, w)
            if j == waist:
                return 'i' if face == 'front' and m < 1 else 'L'
            if j == waist + 1:
                return 'K'
            if j > waist:
                return 'c' if i % 3 == 0 else 'C'
            if face == 'front':
                # Lapels over a quilted waistcoat, and the belt with the vials across it.
                strap = abs(i - (waist - 1 - j) * (w - 1) / (waist - 1))
                if strap < .8:
                    return '[' if j % 3 == 1 else 'i' if j % 3 == 2 else 'L'
                if strap < 1.6 and m < 3:
                    return 'V'
                if m < 2:
                    return 'g' if m < 1 and j % 2 and i < w / 2 else 'd' if (i + j) % 2 else 'D'
                return 'K' if m < 3 else 'c' if j % 4 == 3 else 'C'
            if face == 'back':
                if m < 1:
                    return 'x'
                if j == waist - 2 and m < 3:
                    return 'g' if m > 2 else 'K'
                # Three claw marks, mended with thread.
                if (i + j) in (5, 7, 9) and 1 < j < 6:
                    return 'R' if j % 2 else 'x'
            return 'c' if edge(i, w) == 0 or j == 0 else 'Y' if j == 1 else 'C'

        def sleeve(face, w, i, j):
            if j >= wrist:
                return 'K' if (i + j) % 3 else 'L'  # Gloves.
            return 'c' if i == 0 or j == 4 else 'g' if j == 2 and i == w // 2 else 'K' if j == 2 else 'Y' if i == 1 else 'C'

        def trousers(face, w, i, j):
            boot = lh - 7
            if j < boot:
                return 'd' if i == 0 or j == 0 else 'D'
            if j == lh - 1:
                return 'V'
            return 'v' if j == boot else 'g' if (j - boot) % 3 == 2 and i == w - 2 else 'V' if (j - boot) % 3 == 2 else 'L' if i == 1 else 'K'

        length = bh + lh - 3 - (waist + 2)

        def tails(face, w, i, j):
            m = mid(i, w)
            if face == 'front' and m < 1 + j * .28:
                return '.'
            if face == 'back' and m < 1 and j > 2:
                return 'x' if j < 7 else '.'
            if j == length - 1:
                return '.' if (i * 5) % 7 == 0 else 'x'
            if j == length - 2:
                return 'L'
            if face in ('right', 'left') and j in (3, 4) and 1 <= i <= 3:
                return 'K' if j == 3 else 'g' if i == 2 else 'c'  # Pockets.
            return 'c' if i % 4 == 0 else 'Y' if i % 4 == 1 and j < 2 else 'C'

        wear(p, 'monster_hunter', torso, sleeve, trousers)
        folds(p, tails, waist + 2, length, 1)
        # A wide hat with the brim turned up on one side, a band and a claw.
        brim, depth = hw + 6, hd + 5
        paint[p + '_brim'] = Spec(bands=['V'], top=cells(brim, depth, lambda i, j: 'V' if min(i, j, brim - 1 - i, depth - 1 - j) == 0 else 'v' if (i * 3 + j) % 13 == 0 else 'K'), bottom='V')
        crown = lambda n: cells(n, 4, lambda i, j: 'v' if j == 0 else 'C' if j == 2 else 'c' if j == 3 else 'g' if j == 2 else 'K')
        paint[p + '_crown'] = Spec(front=overlay(crown(hw), ['gg', 'gg'], hw // 2 - 1, 2), back=crown(hw), side=crown(hd), top=cells(hw, hd, lambda i, j: 'V' if mid(i, hw) < 1 and 1 < j < hd - 1 else 'K'), bottom='.')
        piece('wide_brim', 'head', (0, -hh - .3, 0), (-4, 0, 3), (-brim / 2, -.8, -depth / 2 - .5, brim, 1, depth, p + '_brim'), (-hw / 2, -4.6, -hd / 2, hw, 4, hd, p + '_crown', .3))
        paint[p + '_flap'] = Spec(bands=['v', 'K', 'V'], top='V', bottom='K')
        piece('brim_flap', 'wide_brim', (brim / 2 - .6, -.4, 0), (0, 0, 22), (-.5, -3, -(depth - 3) / 2, 1, 3, depth - 3, p + '_flap'))
        paint[p + '_quill'] = Spec(side=grid('.C.', 'CCc', 'CYc', 'CYc', '.R.'), bands=['C', 'C', 'c', 'c', 'R'], top='C', bottom='R')
        piece('brim_quill', 'wide_brim', (hw / 2 + .6, -2.2, 1.4), (-42, 0, 10), (-.5, -5, -1.5, 1, 5, 3, p + '_quill'))
        # The collar up against the cold.
        w = bw + 1
        paint[p + '_collar'] = Spec(bands=['L', 'C', 'c', 'C'], front='K', top='L', bottom='c')
        paint[p + '_lapel'] = Spec(bands=['L', 'C', 'c'], top='L', bottom='c')
        piece('collar', 'body', (0, 0, 0), (0, 0, 0), (-w / 2, -3, bd / 2 - .4, w, 4, 1, p + '_collar'),
              *((sign * (w / 2 - .5) - .5, -2, -bd / 2 + .2, 1, 3, bd - 1, p + '_lapel') for _, sign in SIDES))
        # The hide of the last one on the right shoulder, with its claws.
        g, d = aw + 2, ad + 2
        scales = lambda n: cells(n, 3, lambda i, j: 'L' if j == 2 else 'z' if (i + j) % 3 == 0 else 'N' if j else 'M')
        paint[p + '_hide'] = Spec(front=scales(g), back=scales(g), side=scales(d), top=cells(g, d, lambda i, j: 'z' if (i + j) % 3 == 0 else 'N'), bottom='V')
        shoulder_caps(p, p + '_hide', 2, 3, 11, ('right',))
        paint[p + '_claw'] = Spec(bands=['t', 'B', '#', 'K'], top='t', bottom='K')
        fan('spike', 'pauldron_right', [((-g / 2 + .9, -1, z), (z * 7, 0, -lean), (-.5, -tall, -.5, 1, tall, 1)) for z, lean, tall in ((-1.9, 40, 3), (0, 52, 4), (1.9, 40, 3))], p + '_claw')
        # Broad cuffs.
        arm_guards(s, paint, ['L', 'c', 'C', 'L'], wrist - 4, grow=2, part=p + '_cuff')
        paint[p + '_cuff'].front = cells(aw + 2, 4, lambda i, j: 'g' if i == 1 and j in (1, 2) else 'LcCL'[j])
        # On the belt: a trap, two vials and a skull to boast of.
        jaws = grid('z.z.z', 'M...M', 'Mz.zM', 'N.g.N', '.NNN.')
        paint[p + '_trap'] = Spec(front=jaws, back=jaws, bands=['.', 'M', 'M', 'N', '.'], top='.', bottom='N')
        piece('trap_pouch', 'body', (bw / 2 + .9, waist + .8, -.2), (0, -84, 0), (-2.5, 0, -.5, 5, 5, 1, p + '_trap'))
        paint[p + '_skull'] = Spec(front=grid('BBB', 'kBk', 't#t'), side=grid('BB', 'B#', '#.'), bands=['B', 'B', '#'], top='B', bottom='#')
        paint[p + '_fang'] = Spec(bands=['t', 'B'], top='t', bottom='#')
        piece('skull_pouch', 'body', (-bw / 2 + 1.2, waist + .4, front - .5), (-5, 0, 7), (-1.5, 0, -1.4, 3, 3, 2, p + '_skull'), (-2.2, -1, -.6, 1, 2, 1, p + '_fang'), (1.2, -1, -.6, 1, 2, 1, p + '_fang'))
        # The crossbow on the back.
        paint[p + '_stock'] = Spec(bands=['N', 'v', 'L', 'K', 'L', 'L', 'K', 'L', 'v', 'K'], top='N', bottom='K')
        bow = grid('..MMiMMiMM..', 'MMN......NMM')
        paint[p + '_bow'] = Spec(front=bow, back=bow, bands=['M', 'N'], top='M', bottom='N')
        piece('crossbow_pouch', 'body', (0, 4.6, rear + .5), (4, 0, 38), (-1, -5, 0, 2, 10, 2, p + '_stock'), (-6, -5.4, .6, 12, 2, 1, p + '_bow'))

    cuts = dict(necromancer=necromancer, plague_alchemist=plague_alchemist, beast_master=beast_master, colossus=colossus,
                rune_guardian=rune_guardian, moon_dancer=moon_dancer, totem_shaman=totem_shaman, monster_hunter=monster_hunter)
    for n, job in enumerate(specials(race), len(CLASSES) + 1):
        group(s, 'outfit', lambda job=job, n=n: cuts[job]('o%d' % n))


def is_special(bone):
    """Whether a bone belongs to the clothes of a special class. They are shared, packed and painted after the rest."""
    name = bone.name.split('_')[0]
    return name[0] == 'o' and name[1:].isdigit() and int(name[1:]) > len(CLASSES)


def share_clothing(s, paint):
    # Share UV space for identical lining, trousers, sleeves and trims, including all colour channels.
    patterns = {}
    clothing = {name for layer in s['groups']['outfit'] for name in layer}
    for bone in sorted(s['bones'], key=is_special):
        if bone.name not in clothing:
            continue
        for box in bone.boxes:
            spec = paint[box.part]
            pattern = tuple(tuple(spec.face(name, w, h)) for name, _, _, w, h in faces_of(box))
            box.part = patterns.setdefault((box_size(box), pattern), box.part)


# =====================================================================================================================
# The arm and leg pivots stay where the humanoid animator expects them. Bend everything distal to
# each joint together: cloth, the everyday limb, bracelets, hands, boot tops and toes.

def limb_panel(paint, box, start, stop):
    """Cut the texture at a whole row. Give the two inside faces fabric from the seam, not empty UVs."""
    source = paint[box.part]
    faces = {}
    for face, _, _, w, h in faces_of(box):
        rows = source.face(face, w, h)
        if face == 'top':
            if start:
                rows = [source.face('front', box.w, box.h)[start]] * h
        elif face == 'bottom':
            if stop < box.h:
                rows = [source.face('front', box.w, box.h)[stop - 1]] * h
        else:
            rows = rows[start:stop]
        faces[face] = rows
    part = '%s_%d_%d' % (box.part, start, stop)
    paint[part] = Spec(**faces)
    return part


def hand(s, paint, race, side, sign, joint):
    """A palm, a single row of curled fingers and an opposed thumb. The wrist belongs to the forearm."""
    aw, ah, ad = s['arm']
    paw = race == 'beastfolk'
    heavy = race in ('dwarf', 'orc', 'giant')
    height = 4 if ah >= 14 else 3
    w = aw - 1
    d = ad - (ad > 3)
    base, shade, high, nail = ('F', 'O', 'f', 'n') if paw else ('s', 'S', ';', ':')
    if race in ('orc', 'goblin'):
        nail = 'n'
    knuckles = ''.join(high if i % 2 == 0 else base for i in range(d))
    fingers = ''.join(nail if i % 2 == 0 else shade for i in range(d))
    paint['palm'] = Spec(bands=[shade, base], side=[base * d] * (height - 2) + [knuckles], top=shade, bottom=shade)
    paint['fingers'] = Spec(bands=[base], side=[fingers], top=shade, bottom=shade)
    paint['thumb'] = Spec(bands=[base, shade], front=[high, nail], top=high, bottom=shade)
    grow = .22 if heavy else .12
    wrist = (arm_centre(s, side), ah - 2 - height - joint.pivot[1] - .12, -joint.pivot[2])
    name = side + '_hand'
    add(s, Bone(name, wrist, [
        Box(-w/2, 0, -d/2, w, height - 1, d, 'palm', grow),
        Box(-w/2, height - 1, -d/2 + .08, w, 1, d, 'fingers', -.025),
    ], parent=joint.name))
    add(s, Bone(side + '_thumb', (-sign * (w/2 - .12), .33, -d/2 + .03),
                [Box(-.5, 0, -.5, 1, 2, 1, 'thumb', .07 if heavy else -.055)],
                deg(-19, 0, sign * 13), name))


def articulate(s, paint, race):
    # A short neck bridges the jaw and shoulders, including the forward head posture of goblins and orcs.
    by_name = {b.name: b for b in s['bones']}
    lift = {'human': .75, 'elf': .95, 'dark_elf': .9, 'dwarf': .45, 'goblin': .4,
            'orc': .45, 'beastfolk': .7, 'giant': .8, 'gnome': .4}[race]
    for part in ('head', 'hat'):
        x, y, z = by_name[part].pivot
        by_name[part].pivot = (x, y - lift, z)
    w = 5 if race in ('orc', 'giant', 'dwarf') else 3 if race in ('elf', 'dark_elf', 'goblin', 'gnome') else 4
    depth = min(4, w)
    tones = ['O', 'F', 'O'] if race == 'beastfolk' else ['X', 'S', ':']
    paint['neck'] = Spec(bands=tones)
    reach = by_name['head'].pivot[2]
    add(s, Bone('neck', (0, 0, reach * .55), [Box(-w/2, -2, -depth/2, w, 3, depth, 'neck', -.18)], parent='body'))

    # Build the hinges before their children so Blockbench and the Java layer have the same hierarchy.
    for side, sign in SIDES:
        for arm in (True, False):
            limb = 'arm' if arm else 'leg'
            parent = side + '_' + limb
            _, length, depth = s[limb]
            top = -2 if arm else 0
            cut = length // 2 + 1 if arm else (length + 1) // 2
            wrist = length - (4 if length >= 14 else 3) if arm else length
            # Overlap one row, with the axis towards the outside of the bend. The lower
            # section is a little slimmer so the two surfaces never fight when straight.
            axis = (0, top + cut - .5, depth * (.22 if arm else -.22))
            joint = Bone(side + ('_elbow' if arm else '_knee'), axis, [], parent=parent)
            s['bones'].insert(s['bones'].index(by_name[parent]) + 1, joint)
            for i, names in enumerate(s['groups']['outfit']):
                prefix = 'o%d_' % i
                layer = prefix + ('sleeve_' if arm else 'pants_') + side
                upper = by_name[layer if i else parent]
                box, *extras = upper.boxes
                above = limb_panel(paint, box, 0, cut)
                below = limb_panel(paint, box, cut - 1, wrist)
                upper.boxes = [Box(box.x, top, box.z, box.w, cut, box.d, above, box.inflate)]
                lower = [Box(box.x, -.5, box.z - axis[2], box.w, wrist - cut + 1, box.d,
                             below, box.inflate - (.16 if arm else .11))]
                for extra in extras:
                    if '_fold_' in extra.part:
                        # A long robe completely replaces the hidden trouser box above the knee, unless it is open.
                        if extra.h >= cut and not any('.' in row for row in paint[extra.part].face('front', extra.w, extra.h)[:cut]):
                            upper.boxes.clear()
                        if extra.h > cut:
                            part = limb_panel(paint, extra, cut - 1, extra.h)
                            lower.append(Box(extra.x, -.5, extra.z - axis[2], extra.w, extra.h - cut + 1,
                                             extra.d, part, extra.inflate + .09))
                            extra.part = limb_panel(paint, extra, 0, cut)
                            extra.h = cut
                        upper.boxes.append(extra)
                    else:
                        extra.y -= axis[1]
                        extra.z -= axis[2]
                        lower.append(extra)
                name = prefix + ('forearm_' if arm else 'shin_') + side
                add(s, Bone(name, (0, 0, 0), lower, parent=joint.name))
                names.append(name)

            for piece in by_name.values():
                if piece.parent != parent or not any(t in piece.name for t in ('_guard_', '_bracer_', '_boot_')):
                    continue
                x, y, z = piece.pivot
                if arm:
                    # Long caster cuffs start above the old elbow. Keep the decorated wrist end.
                    box = piece.boxes[0]
                    trim = max(0, round(axis[1] - .5 - y))
                    if trim:
                        box.part = limb_panel(paint, box, trim, box.h)
                        box.h -= trim
                        y += trim
                piece.parent = joint.name
                piece.pivot = (x, y - axis[1], z - axis[2])
            if arm:
                hand(s, paint, race, side, sign, joint)


# =====================================================================================================================
# Faces. The head's front is bare skin; the game draws the chosen marks, brows, eyes and mouth over it, in that order.
# Symmetric stamps are given as the left half of an eight-pixel face (' ' leaves the face as it is) and widened for
# nine- and ten-pixel faces; marks are whole rows. Rows are keyed by (anchor, offset): e eyes, b brows, m mouth,
# c chin (last row), t top.

FACE_KINDS = ('marks', 'brows', 'eyes', 'mouth')

EYES = (('normal', {0: ' We '}), ('dark', {0: ' EE '}), ('big', {0: ' WE ', 1: ' EE '}), ('small', {0: '  E '}),
        ('side', {0: ' EW '}), ('wide', {0: 'WE  '}), ('close', {0: '  WE'}), ('tired', {0: ' WE ', 1: ' XX '}),
        ('lined', {0: 'kWE '}), ('glow', {0: ' eG '}), ('narrow', {0: ' XE '}))
GOBLIN_EYES = (('normal', {0: ' GGP ', 1: ' SGe '}), ('round', {0: '  GG ', 1: '  GP '}), ('dull', {0: '  EE ', 1: '  EP '}),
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
GOBLIN_MOUTHS = (('grin', {0: '  kkk', 1: '  tSS'}), ('smile', {0: '  kkk', 1: '   tk'}), ('closed', {0: ' Skkk'}),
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
    def __init__(self, w, h, eye, brow, mouth, base='s', eyes=EYES, brows=BROWS, mouths=MOUTHS, marks=MARKS, raw=(), density=1):
        # Keep attachment anchors in model units, even for higher resolution artwork.
        self.w, self.h, self.density = w * density, h * density, density
        self.eye, self.brow, self.mouth, self.base = eye, brow, mouth, base
        self.sets = dict(marks=marks, brows=brows, eyes=eyes, mouth=mouths)
        self.raw = raw  # kinds whose halves are already ten pixels wide

    def anchor(self, key):
        name, offset = key
        return dict(e=self.eye * self.density, b=self.brow * self.density, m=self.mouth * self.density,
                    c=self.h - 1, t=0)[name] + offset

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
                    r = anchor * self.density + key
                    full = text if len(text) == self.w else widen_half(text, self.w, kind in self.raw)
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
    assert face_rect(model)[2:] == (face.w, face.h), model.key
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
            'boot_right', 'boot_left', 'cape', 'cowl', 'brooch', 'tasset', 'shoulder_right', 'shoulder_left',
            'apron', 'spike', 'spike_right', 'spike_left', 'guard_right', 'guard_left', 'felt_hat', 'felt_fold', 'felt_tip', 'pocket'}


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
    paint['head'] = head_spec(grid('SSSSSSSS', 'SssssssS', 'Ssssssss', 'ssssssss', 'ssssssss',
                                   'SssSSssS', 'SssssssS', 'SSssssSS'), 8, 8, 8)
    grooming(s, paint, face, 'human', female)
    nose_library(s, paint, face, [None, (2, 1, 1, 0), (2, 2, 1, 0), (1, 1, 1, 0), (3, 2, 1, 0), (2, 3, 1, -8)])
    humanlike_ears(s, paint, face)
    if not female:
        belt(s, 9)
        skirt(s, 11.55, 3, 'tunic_tail', flare=0.5)
        # Short, lined travelling coat with a diagonal baldric.
        paint['body'] = Spec(bands=['c', 'C', 'C', 'C', 'c', 'C', 'C', 'c', 'x', 'L'],
                             front=grid('vLTssTcC', 'KvLTTCYC', 'cKvLgCCc', 'CcKvLxCC', 'YCcKgLCC',
                                        'CCccKvLC', 'cYCcxKvL', 'CCccCCKV', 'xcxxxccx', 'KKKKKKKK',
                                        'cccxxccc', 'CYCccCYC'),
                             back=grid('ccTTTTLv', 'CYccccvK', 'CCCCCvKc', 'cCCCvKCC', 'CCCvKCCY',
                                       'CCvKCCCC', 'CvKcCCcC', 'vKcCCCCc', 'Kxxxxxxx', 'KKKKKKKK',
                                       'cccxxccc', 'CYCCCCYC'), top='C')
        paint['tunic_tail'] = Spec(bands=['c', 'C', 'u'], front=grid('ccccxcccc', 'CYCcxcCYC', 'TTTu.uTTT'),
                                   back=grid('ccccccccc', 'CYCcccCYC', 'uTTTuTTTu'), top='C', bottom='c')
        paint['arm'] = Spec(bands=['Y', 'C', 'c', 'C', 'C', 'c', 'T', 'L', 'K', 'S', 's', 's'],
                            front=grid('CYYC', 'CCCY', 'cCCC', 'YCCc', 'CCcC', 'xccx', 'uTTu', 'LvLg', 'KKKK',
                                       'SSSS', 'ssss', 'sSsS'), bottom='S')
        paint['leg'] = leg_spec(12, top='D', boot_rows=5, front=grid('dddd', 'DDdd', 'ZDDd', 'DDDD', 'dDDD',
                                                                     'DddD', 'DdDD', 'LLLL', 'KKKK', 'vLKg', 'KLLK', 'VVVV'))
        boots(s, 5)
    else:
        belt(s, 7, 'sash')
        skirt(s, 9, 9, 'dress', flare=1)
        paint['body'] = Spec(bands=['c', 'C', 'C', 'Y', 'C', 'c', 'L', 'K'],
                             front=grid('TssssssT', 'CTTssTTC', 'cLTTTTLc', 'CLvRRvLC', 'CKLRRLKC', 'cLvRRvLc',
                                        'cKLLLLKc', 'KKKKKKKK', 'KKKKKKKK', 'ccaAAacc', 'CCaAAaCC', 'CCaAAaCC'),
                             back=grid('CCTTTTCC', 'YCCCCCCY', 'CLvCCvLC', 'CCvLLvCC', 'CCKvvKCC', 'CvLccLvC',
                                       'LKCCCCKL', 'KKKKKKKK', 'KKKKKKKK', 'cccccccc', 'CYCccCYC', 'CYCCCCYC'), top='C')
        paint['sash'] = Spec(bands=['L', 'K'], front=grid('vLLgwLLv', 'KKKUUKKK'), top='L')
        paint['dress'] = Spec(bands=['x', 'c', 'C', 'C', 'Y', 'C', 'c', 'u', 'T'],
                              front=sym('xcaAa', 'cCaAA', 'CYaAA', 'cCaAA', 'CCaAA', 'cYaAA', 'CCaTT', 'ccaaa', 'TuTTu', w=10),
                              back=sym('xxxxx', 'cCcCc', 'CCcCY', 'CYcCC', 'CCcCc', 'CcCYC', 'CcCCC', 'cuuuc', 'TTuTT', w=10),
                              top='C', bottom='c')
        paint['arm'] = Spec(bands=['Y', 'C', 'c', 'C', 'C', 'c', 'u', 'T', 'K', 'S', 's', 's'], bottom='S')
        paint['leg'] = leg_spec(12, top='d', boot_rows=3)
        bell_hem(s, paint, 'dress', 5)
        arm_guards(s, paint, ['c', 'C', 'Y', 'C', 'c', 'T'], -0.25, grow=2, name='shoulder')
        paint['guard'].front = grid('ccCcc', 'cCYCc', 'CYCYC', 'cCYCc', 'ccCcc', 'TuTuT')
    if not female:
        # A folded travelling cloak with a short, off-centre fall and a brass pin.
        add(s, Bone('cowl', (0, 0, 0), [Box(-5, -0.65, -3.2, 10, 3, 7, 'cowl')], parent='body'))
        paint['cowl'] = Spec(bands=['J', 'J', 'I'], front=grid('JJJJIIJJJJ', 'IJJJJIJwgJ', 'IIIIIJIUgI'),
                             top='J', bottom='I')
        add(s, Bone('cape', (0, 0, 2.5), [Box(-2, 0, 0, 8, 14, 1, 'cape')], deg(12, 0, -6), 'body'))
        paint['cape'] = Spec(bands=['I'], back=grid('IIIIIJII', 'JJIIJIJJ', 'JIJJIJJI', 'IIJJIJJI',
                                  'IJJJIJJI', 'IJJJIJIJ', 'IJJIJJIJ', 'IJJIJJIJ', 'IJJIJJIJ', 'IJJIJJIJ',
                                  'IJJIJJIJ', 'IJJJJJJI', 'IuTTTTuI', 'IIJIIJII'), top='I', bottom='I')
        arm_guards(s, paint, ['K', 'v', 'L', 'K'], 5, part='vambrace')
        paint['vambrace'].front = grid('KKKKK', 'vLLvg', 'LLLKg', 'KKKKK')
    paint.setdefault('belt', Spec(bands=['L', 'K'], front=grid('vLLwgLLv', 'KKKUUKKK'), top='L'))
    paint['boot'] = Spec(bands=['v', 'K'], front=['vLLv', 'KLgK'], top='L')
    # Attach the pouch to the existing belt so the class outfits hide it with the belt.
    waist = next(bone for bone in s['bones'] if bone.name == 'belt')
    waist.boxes.append(Box(-4, -0.2, -4, 3, 3, 2, 'pouch'))
    paint['pouch'] = Spec(bands=['v', 'K', 'L'], front=grid('vvL', 'KgK', 'LLK'), top='L', bottom='V')
    return s, paint, face


def elf(sex, dark=False):
    female = sex == 'female'
    s = humanoid((8, 8, 8), (7, 11, 4), (3, 13, 3), (3, 13, 3))
    paint = {}
    face = Face(8, 8, eye=4, brow=3, mouth=6)
    paint['head'] = head_spec(bare_face(8, 8, 5), 8, 8, 8)
    grooming(s, paint, face, 'dark_elf' if dark else 'elf', female)
    nose_library(s, paint, face, [None, (1, 1, 1, 0), (2, 1, 1, 0), (2, 2, 1, -6)])
    lift = 38 if not dark else 15
    ear_choices(s, [lambda n: pointed_ears(s, paint, n, 5, 2, lift, 48 if dark else 40),
                    lambda n: pointed_ears(s, paint, n, 3, 2, 20, 24),
                    lambda n: pointed_ears(s, paint, n, 7, 2, 44, 26),
                    lambda n: pointed_ears(s, paint, n, 5, 2, -16, 34)])
    if not female:
        cloak(s, 17)
        hood(s)
        belt(s, 8)
        skirt(s, 10, 4, 'tunic_tail', flare=0.5)
        paint['body'] = Spec(bands=['C'] * 11, back=fill('C', 7, 11), top='C')
        paint['tunic_tail'] = Spec(bands=['C', 'C', 'C', 'T'], front=sym('CCCT', 'CCCT', 'CCCT', 'TTTT', w=8), top='C', bottom='c')
        paint['leg'] = leg_spec(13, top='D', boot_rows=7, cuff='L')
        boots(s, 7)
    else:
        belt(s, 6, 'sash')
        skirt(s, 8, 11, 'dress', flare=1)
        paint['body'] = Spec(bands=['C'] * 11, back=sym('CTTT', *(['CCCC'] * 10), w=7), top='C')
        paint['sash'] = Spec(bands=['T', 'u'], front=sym('TTTj', 'uuuu', w=7), top='T')
        paint['dress'] = Spec(bands=['C'] * 9 + ['T', 'u'],
                              front=sym('CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'CCCCT', 'TTTTT', 'uuuuu', w=9),
                              top='C', bottom='c')
        paint['leg'] = leg_spec(13, top='D', boot_rows=4, cuff='L')
    # An over-robe fitted across the shoulders, with a raised clasp at the throat.
    if female:
        bell_hem(s, paint, 'dress', 4)
        paint['dress'].front = sym('ccccc', 'cCTuT', 'cCCTT', 'cCYCg', 'CCcCT', 'cCCYT', 'CCcCT', w=9)
    else:
        next(b for b in s['bones'] if b.name == 'cloak').rotation = deg(10, 0, 0)
    if dark:
        # Folded gorget and tall, wing-like pauldrons.
        paint['gorget'] = Spec(bands=['N', 'd', 'D'], front=grid('NMMNNMMN', 'DNijjiND', 'ddNTTNdd'), top='N')
        add(s, Bone('cowl', (0, 0, 0), [Box(-4, -0.8, -3.15, 8, 3, 6, 'gorget')], parent='body'))
        paint['pauldron'] = Spec(bands=['M', 'N', 'D', 'd'], front=grid('ziMMz', 'NMjMN', 'dNTNd', 'ddNdd'), top='M')
        pauldrons(s, grow=2, height=4)
        for pad, (_, sign) in zip(s['bones'][-2:], SIDES):
            pad.rotation = deg(0, 0, -sign * 24)
            pad.pivot = (pad.pivot[0] + 0.35 * sign, -1.8, 0)
        paint['arm'] = Spec(bands=['N', 'z', 'D', 'd', 'C', 'C', 'N', 'M', 'z', 'N', 'S', 's', 's'])
        paint['body'].front = sym('dDMD', 'DdNT', 'CDdM', 'cCDj', 'CcDM', 'cCdN', 'ccDD', 'NdDN', 'dddd', 'cdDd', 'uTTu', w=7)
        paint['tasset'] = Spec(bands=['D', 'd'], front=grid('NNMNN', 'dNjNd', 'CdidC', 'CNdNC', 'cNdNc', 'dNMNd', '.zjz.', '..z..'))
        add(s, Bone('tasset', (0, 7.85 if female else 9.8, -2.85 if female else -2.35), [Box(-2.5, 0, -1, 5, 8, 1, 'tasset')],
                    deg(-8, 0, 0), 'body'))
    else:
        paint['leaf'] = Spec(bands=['Q', 'Q', 'q', 'T'], front=grid('QQgQQ', 'QqTqQ', 'TQqQT', 'qTuTq'),
                             back=grid('QQgQQ', 'QqTqQ', 'TQqQT', 'qTuTq'), top='Q')
        pauldrons(s, 'leaf', grow=2, height=4)
        for pad, (_, sign) in zip(s['bones'][-2:], SIDES):
            pad.rotation = deg(0, 0, sign * 18)
            pad.pivot = (pad.pivot[0], -1.35, 0)
        paint['leaf_pin'] = Spec(bands=['Q', 'T', 'q'], front=grid('QTTTQ', 'TgjgT', 'qTuTq'))
        add(s, Bone('brooch', (0, 0.2, -2.2), [Box(-2.5, 0, -1, 5, 3, 1, 'leaf_pin')], parent='body'))
        paint['arm'] = Spec(bands=['Q', 'q', 'C', 'Y', 'c', 'C', 'T', 'L', 'K', 'g', 'S', 's', 's'])
        paint['body'].front = sym('QqTg', 'CQqT', 'CCQT', 'cCCT', 'CcCg', 'cYCT', 'CcCT', 'cccu', 'CCCC', 'CCCT', 'cuTT', w=7)
    paint['belt'] = belt_spec(7, 4, buckle='M' if dark else 'g')
    paint['boot'] = Spec(bands=['L', 'K'], top='L')
    paint['cloak'] = Spec(bands=['Q'] * 16 + ['q'], front=fill('q', 9, 17),
                          back=tapestry('dark_elf' if dark else 'elf', 9, 17, False),
                          top='Q', bottom='q')
    paint['hood'] = Spec(bands=['Q', 'Q', 'q'], back=grid('QQQQQQ', 'QqQQqQ', 'qqqqqq'), top='Q', bottom='q')
    return s, paint, face


def dwarf_portraits():
    """Half rows are reflected, full rows allow directional glances, glints and one-sided scars.
    Keep each list in save order. Offsets are texels from the (model-space) feature anchor."""
    def stamp(name, start=0, *rows):
        assert all(len(row) in (9, 18) for row in rows), (name, rows)
        return name, dict(enumerate(rows, start))

    def mark(name, top=0, *rows):
        _, pattern = stamp(name, top, *rows)
        return name, {('t', y): row if len(row) == 18 else mirror_fill(row, 18) for y, row in pattern.items()}

    # Warm lashes, tinted irises, a shaded top edge and a pinpoint of light.
    eyes = (
        stamp('normal', 0, '...6kk6..', '...W@1W....W1@W...', '...W2EW..'),
        stamp('dark', 0, '..6kkk6..', '...1@P1....1P@1...', '...e1Ee..'),
        stamp('big', -1, '...6kk6..', '..kW1P1W.', '..6W@P1W..W@P1W6..', '...W2EGW.', '....eG...'),
        stamp('small', 0, '...666...', '...W1e...', '....G....'),
        stamp('side', 0, '..6kkk6..', '..@1WWW....@1WWW..', '..2EWW.....2EWW...'),
        stamp('wide', 0, '..kk66...', '..W@1W......W@1W..', '..W2EW...'),
        stamp('close', 0, '....66kk.', '....W@1W..W1@W....', '....W2EW.'),
        stamp('tired', 0, '.....SS..', '..66kk6..', '...WE1W..', '...SXXS..'),
        stamp('lined', -1, '..6......', '..kkkk6..', '..kW@1W....W1@Wk..', '...62E6..'),
        stamp('glow', 0, '...6kk6..', '..W2@GW....W2@GW..', '...G2@W..', '....2G...'),
        stamp('narrow', 0, '..6k6....', '...W1k6..', '....2eW..'),
        stamp('clear', 0, '..66kk6..', '...W@P1....1@PW...', '...W2E1..', '....G2...'),
        stamp('almond', 0, '..6kk6...', '...W@1k....k1@W...', '....2EW..'),
        stamp('winged', -1, '.6.k.....', '..kkkk6..', '...k@1W....W1@k...', '....2eW..'),
        stamp('laughing', 0, '....66...', '..6k..k..', '...S...6.'),
    )
    brows = (
        stamp('normal', -1, '...hb....', '..h..bbh.'),
        stamp('thick', -1, '...hbbh..', '..hbbbbh.'),
        stamp('light', 0, '...hh9h..'),
        stamp('angry', -1, '..hb.....', '....bb...', '......bb.'),
        stamp('worried', -1, '.....hbh.', '...hb....', '..h......'),
        stamp('arched', -1, '...hbb...', '..b...hh.'),
        stamp('unibrow', -1, '...hbh...', '..hbbbbbh', '........b'),
        stamp('short', 0, '....bbb..'),
        stamp('none'),
        stamp('soft', 0, '...Hhh...'),
        stamp('tapered', -1, '..Hhbb...', '......bh.'),
        stamp('angled', -1, '..Hbb....', '.....bb..', '.......h.'),
    )
    mouths = (
        stamp('normal', 0, '.......m7', '........4'),
        stamp('lips', 0, '......5l7', '.......34'),
        stamp('wide', 0, '.....m777', '.......rr'),
        stamp('smile', -1, '.....7...', '......775', '........3'),
        stamp('frown', 0, '.......77', '......7..'),
        stamp('grin', -1, '....7....', '.....7ttt', '......553'),
        stamp('fangs', 0, '.....7t88', '......t5l'),
        stamp('open', -1, '.......55', '.......88', '.......5l'),
        stamp('full', -1, '.......l.', '......577', '.......l3'),
        stamp('gentle', -1, '......l..', '.......75', '........4'),
        stamp('rose', 0, '.......l5', '........3'),
        stamp('berry', 0, '......775', '.......5l'),
        stamp('bright', -1, '.....5...', '......8tt', '.......5l'),
    )
    marks = (
        mark('none'),
        mark('freckles', 11, '...X..S....S..X...', '..S..X......X..S..', '....S........S....'),
        mark('blush', 11, '...44r...', '..4rrr4..', '...44....'),
        mark('scar_eye', 3, '...............5..', '..............5r..', '..............5...',
             '.............5....', '.............l....', '.............5....', '............5.....',
             '............5.....', '...........5r.....', '...........l......', '..........5.......'),
        mark('scar_cheek', 11, '.....l4...........', '....5r............', '...5r.............', '..l...............'),
        mark('war_paint', 11, '..ppp++..', '..+pp....', '...p.....', '...-.....'),
        mark('forehead', 3, '........+', '.......p.', '......p.g', '.......p.', '........-'),
        mark('stripes', 4, '...+.....', '...p.....', '...p.....', '...-.....', '...p.....',
             '...p.....', '...p.....', '...p.+...', '...p.p...', '...-.p...', '.....-...'),
        mark('chin', 16, '......p.+', '.......-p'),
        mark('mole', 12, '.............8....'),
        mark('claws', 10, '.....5............', '....l..5..........', '...5r.l...........',
             '..5r.5............', '....5.............'),
        mark('shadow', 7, '..+pp++..', '.-pppp+..', '..p......', '...+.....'),
        mark('flush', 11, '..44r4...', '..4rlr4..', '....4....'),
        mark('sun_kissed', 11, '..4Xrr4....4rrX4..', '..rr4X4....4X4rr..', '...S4........4S...'),
    )
    return Face(9, 9, eye=4, brow=3, mouth=7, eyes=eyes, brows=brows, mouths=mouths, marks=marks, density=2)


# Portrait artwork. The original choice names stay in save order. Each row describes a half face,
# except where light or an asymmetrical feature calls for the full width.
def portrait_stamps(race, female, face, width, height):
    template = dwarf_portraits()
    # The UV net of a box grows by the same amount on all three axes. Non-square heads get
    # one more vertical texel than twice the physical height. Bone anchors stay in model units.
    face.w, face.h, face.density = 2 * width, height + width, 2
    face.raw = ()
    eye = 6 if race == 'goblin' else 5 if race == 'beastfolk' else 7 if height == 8 else 8
    mouth = 13 if height == 8 else 14
    elf = race in ('elf', 'dark_elf')
    features = {}
    for kind in FACE_KINDS:
        # Reuse the common shapes in face space, keeping the eyes, lips and chin registered separately.
        stamps = {}
        for name, pattern in template.sets[kind]:
            rows = {}
            for offset, text in pattern.items():
                row = text if len(text) == 18 else mirror_fill(text, 18)
                if width == 8:
                    row = row[1:-1]
                elif width == 10:
                    row = '.' + row + '.'
                if kind == 'marks':
                    y = offset[1]
                    y += face.h - 18 if name == 'chin' else (0 if name == 'forehead' else eye - 8)
                else:
                    y = {'eyes': eye, 'brows': eye - 2, 'mouth': mouth}[kind] + offset
                rows[y] = row
            stamps[name] = rows
        features[kind] = stamps

    def draw(kind, name, y, *rows):
        assert all(len(row) in (width, 2 * width) for row in rows), (race, name, rows)
        features[kind][name] = {j: row if len(row) == 2 * width else mirror_fill(row, 2 * width)
                               for j, row in enumerate(rows, y)}

    def eyes(name, *rows, shift=0):
        draw('eyes', name, eye + shift, *rows)

    def brows(name, *rows, shift=0):
        draw('brows', name, eye - 2 + shift, *rows)

    def lips(name, *rows, shift=0):
        draw('mouth', name, mouth + shift, *rows)

    def mark(name, y, *rows):
        draw('marks', name, y, *rows)

    if width == 8:
        # Keep both pupils inside the strip left clear by the hair caps.
        eyes('wide', '.6kk6...', '..@1W...', '..2EW...')
        eyes('side', '..6kk6..', '..@1WW....@1WW..', '..2EWW....2EWW..')
        eyes('big', '...kk6..', '..W@P1W.', '..W2EEW.', '...G2...', shift=-1)
        eyes('lined', '.6......', '..kkk6..', '..k@1W..', '...2e6..', shift=-1)
        eyes('winged', '.k.k....', '..kkkk..', '...@1W..', '...2e...', shift=-1)
        brows('normal', '..hbbh..')
        brows('short', '...bbh..')
        mark('freckles', 10, '..X..S....S..X..', '....X......X....', '..S..........S..')
        mark('blush', 10, '..4rr4..', '..rrr...', '...4....')
        mark('forehead', 2, '.......+', '......p.', '.....p.g', '......-.', '.......p')
        mark('chin', 14, '.....+..', '......pp')
        mark('mole', 11, '............8...')
        eyes('clear', '..6kk6..', '..W@1W..', '..W2GW..')
        mark('sun_kissed', 10, '..4Xr4..', '..rr4X..', '...S4...')
    if race == 'human':
        eyes('normal', '..6kk6..' if female else '..9669..', '..W@1W..' if female else '..WePW..', '..W2EW..')
        if female:
            brows('short', '..hbb...')
            lips('lips', '.....5..', '......75', '.......3', shift=-1)
        else:
            brows('normal', '..bbbh..')
            lips('normal', '.....m77', '.......:')
            eyes('clear', '..6kk6..', '..W@1W..', '..W2EW..', '...::...')
    elif elf:
        # A high outer corner and longer sweep contrast with the angular ember eyes of dark elves.
        eyes('normal', '.6kk6...' if female else '..6kk6..', '..W@1k..' if female else '..W1eW..',
             '...2EW..' if female else '..WEGW..')
        eyes('glow', '.k6.....' if female else '..6.....', '..k11e..', '..E2@G..' if female else '..G1@E..', '...Ge...', shift=-1)
        eyes('almond', '..6kk...', '...@1k..', '...2EW..')
        eyes('narrow', '..k6....', '..W1k6..', '...Ge...')
        eyes('clear', '..6kk6..', '..W@1E..', '...2GW..')
        brows('normal', '..hbb...', '.....bh.', shift=-1)
        brows('short', '..9hb...')
        brows('light', '...HHh..')
        brows('angled', '.hbb....', '....bh..', '......b.', shift=-1)
        lips('normal', '......m7', '.......:')
        lips('lips', '.....l75', '......34')
        if race == 'dark_elf':
            lips('lips', '.....5..', '......75', '.......l', shift=-1)
            mark('war_paint', 10, '..+p....', '.p......', '..+.....')
            mark('forehead', 2, '.....+..', '......p.', '.......-', '......p.', '.......+')
            mark('shadow', 6, '.p++....', '..---p..', '.p....p.', '..+.....')
            eyes('dark', '..6kkk..', '..1@P1..', '...1e...')
        else:
            mark('forehead', 2, '....+...', '.....g.+', '......p.', '.......g')
            mark('war_paint', 10, '..+pp...', '...p....', '..+.....')
            mark('blush', 10, '..4rr...', '...44...')
    elif race == 'giant':
        eyes('normal', '..6kk6..' if female else '..9999..', '..W@1e..' if female else '..W1PW..',
             '..W2GW..' if female else '..W2EW..', '...::...' if female else '...SS...')
        eyes('narrow', '..666b..', '...WeE..', '...SS...')
        brows('normal', '..hbb...' if female else '..699...', '.....9..', shift=-1)
        brows('thick', '..hbb...', '.hbbbbh.', shift=-1)
        lips('normal', '.....m77', '......SS')
        lips('lips', '.....l75', '......34')
        mark('forehead', 1, '.......p', '.....p.+', '......pp', '.......-', '.......+')
        mark('war_paint', 10, '..p.++..', '..p.p...', '..+.-...', '....p...')
        mark('stripes', 9, '..p.....', '...p....', '....p...', '..+..p..', '...+....')
    elif race == 'dwarf':
        eyes('normal', '..66kk6..', '...W@1W..', '...WGEW..', '....SS...')
        brows('thick', '...hbbh..', '..9bbbbh.', shift=-1)
        lips('normal', '......m77', '.......::')
        mark('forehead', 2, '......ggg', '........p', '.......g+', '........p')
    elif race == 'gnome':
        # Big, wide awake eyes, tufted brows and always some colour in the cheeks.
        eyes('normal', '...6kkk6..' if female else '...6666...', '..W@11W...', '..W1PPW...', '..W2EGW...', shift=-1)
        eyes('big', '..6kkkk6..', '..W@11PW..', '..W1PPEW..', '..W2EGGW..', '...W2GW...', shift=-1)
        eyes('dark', '...kkkk...', '..1@PP1...', '..1PPP1...', '...1ee....', shift=-1)
        eyes('clear', '...6kk6...', '..W@11W...', '..W2PEW...', '..W2GGW...', shift=-1)
        eyes('round', '...6666...', '...@PP1...', '...1PP1...', '....11....', shift=-1)
        brows('normal', '...hbbh...' if female else '..bbbbh...', shift=-1)
        brows('thick', '..hbb.....', '.hbbbbbh..', '..h...b...', shift=-2)
        brows('light', '...hHHh...', shift=-1)
        brows('arched', '...hbbh...', '..b....h..', shift=-2)
        brows('worried', '.....hbh..', '...hb.....', '..h.......', shift=-2)
        lips('normal', '......7777', '........::')
        lips('smile', '.....7....', '......7777', '........44', shift=-1)
        lips('grin', '....7.....', '.....7tttt', '......7777', shift=-1)
        mark('blush', 10, '..4rr4....', '..rrrr....', '...44.....')
        mark('forehead', 2, '.........p', '........p.', '.......p.g', '........p.', '.........+')
        mark('war_paint', 10, '..pp+.....', '...+pp....', '..-.......')
    elif race == 'goblin':
        features['eyes'], features['mouth'] = {}, {}
        eyes('normal', '..66kkk...' if female else '...66kk...', '...G@P1e..' if female else '...e1PGe..', '...E2Pe...' if female else '...GEPG...', '....eG....')
        eyes('round', '....666...', '...G2@Ge..', '...E1PGe..', '....eEe...')
        eyes('dull', '...6666...', '...e11e...', '....EEe...', '....SSS...')
        eyes('huge', '...6kk6...', '..6G2@G6..', '..kG1P2k..', '...2EPG...', '....eG....', shift=-1)
        eyes('small', '....66....', '....GP....', '.....e....')
        eyes('squint', '....SS....', '...66kk6..', '....eGP...', '.....S....')
        eyes('wide', '..6kk.....', '..2@P1....', '..EePG....')
        eyes('clear', '...kkk6...', '...W@1W...', '...W2EW...', '....eG....')
        eyes('laughing', '....66....', '..6k..k...', '...S...6..')
        brows('normal', '..hbb.....' if female else '...hbh....', '......b...' if not female else '.....h....', shift=-1)
        lips('grin', '...7......' if female else '..7.......', '....7t7777' if female else '...kt8kk88', '.....t.:ss' if female else '....t.mmm.', shift=-1)
        lips('smile', '....7.....', '.....77ttt', '........55', shift=-1)
        lips('closed', '.....mmmmm', '.......:::')
        lips('fang', '.....7t88778877.....', '......t...55........')
        lips('teeth', '....888888', '....ktBttB', '.....57775', shift=-1)
        lips('small', '........78', '.........5')
        lips('gentle', '......7...', '.......775', shift=-1)
        mark('war_paint', 9, '..ppp.....', '...pp.....', '..+.......')
        mark('forehead', 2, '........+.', '.........p', '........g.', '.........-')
        mark('blush', 9, '...4rr4...', '...rrr....')
    elif race == 'orc':
        # The eyebrow and the lower lip are sculpted, so keep the original single choice for both.
        features['brows'] = features['mouth'] = {'none': {}}
        eyes('normal', '..6kkk6..' if female else '..66666..', '...W@1W..' if female else '...W11W..', '...W2EW..')
        eyes('glow', '...6kk6..', '...G@2e..', '...E2GW..')
        eyes('narrow', '..6kk....', '...E1k6..', '....GG...')
        eyes('tired', '..66666..', '...WE1W..', '...XSSX..')
        mark('forehead', 1, '.......p.', '......p.g', '.......+.')
        mark('scar_eye', 2, '..............5...', '.............5....', '.............5....', '.............5....',
             '.............5....', '.............5....', '.............5....', '.............l....', '.............5....', '..............5...', '...............l..')
        mark('war_paint', 10, '.++pp....', '..pp++...', '..-p.....', '..+......')
        eyes('laughing', '...666...', '..6...6..')
        mark('stripes', 8, '.+.......', '.p.......', '..p......', '...p.+...', '....p....')
        mark('chin', 12, '.p.......', 'p+.......', '.p.......')
        mark('shadow', 7, '..+--++..', '.p.....p.', '.pp......', '..+......')
        mark('mole', 11, '............8.....')
    elif race == 'beastfolk':
        features['eyes'], features['brows'], features['mouth'] = {}, {}, {'none': {}}
        eyes('normal', '.kkk6...' if female else '..kk6...', '..G@P...' if female else '..ePG...', '..E2P...' if female else '..2PG...', '...e....')
        eyes('round', '..6k6...', '.kG@P...', '..2EG...', '...e....')
        eyes('big', '..kk6...', '.k2@P1..', '.kGEPG..', '..eGG...', shift=-1)
        eyes('glow', '..kkk...', '.e2@2e..', '..EGG...')
        eyes('human', '..kk6...', '..W@1W..', '..W2EW..')
        eyes('slit', '..6kk...', '..2PG...', '..GPE...', '...1....')
        eyes('fierce', '.kk.....', '..Gkk...', '...1P...')
        eyes('laughing', '...kk...', '..k..k..')
        brows('normal', '..ffo...')
        brows('dark', '..OOO...')
        brows('thick', '..fof...', '.fofff..', shift=-1)
        brows('angry', '.OO.....', '...OO...', shift=-1)
        brows('none')
        mark('forehead', 1, '......p.', '.......+', '......g.', '.......p')
        mark('chin', 12, '..p.....', '...+....', '...-....')
        mark('mole', 9, '.............k..')
        mark('war_paint', 8, '.+pp....', '.-p.....', '..+.....')
        mark('scar_eye', 2, '.............5..', '............l...', '...........5....',
             '...........5....', '...........l....', '...........5....', '............l...', '.............5..')
    if race in ('orc', 'beastfolk'):
        # Bring the cheek accents out from behind the muzzle or the raised jaw.
        if race == 'orc':
            mark('freckles', 10, '.X..S........S..X.', '...X.S......S.X...', '..S............S..')
            mark('blush', 10, '..r4r....', '..rr4....')
            mark('scar_cheek', 10, '....l.............', '...5..............', '..5...............')
        else:
            mark('freckles', 8, '..O.o...', '...O....')
            mark('blush', 8, '..rr4...', '..4r....')
            mark('scar_cheek', 8, '....l...........', '...5............', '..5.............')
    for kind, stamps in features.items():
        # Preserve the sequence of the pre-portrait options, including intentionally blank ones.
        assert list(stamps)[:face.count(kind)] == face.names(kind), (race, kind)
        def anchor(y):
            if kind == 'marks':
                return 't', y
            return y - 2 * {'eyes': face.eye, 'brows': face.brow, 'mouth': face.mouth}[kind]
        face.sets[kind] = tuple((name, {anchor(y): row for y, row in rows.items()}) for name, rows in stamps.items())


def portrait_head(s, paint, race, female):
    hw, hh, hd = s['head']
    bone = next(b for b in s['bones'] if b.name == 'head')
    bone.boxes[0] = detailed_box(-hw / 2, -hh, -hd / 2, hw, hh, hd, 'head', hw)
    w, h, d = hw * 2, hh + hw, hd + hw
    if race == 'beastfolk':
        # A pale blaze between the eyes links the mask to the snout and the two cheek tufts.
        face = sym('OOFFFFFF', 'OFFOFFFO', 'FFOFFFOF', 'FFFFFOFf', 'OOOFOFff', 'FOOOOFff', 'FOOOOOFf',
                   'FFFOOFff', 'fFFffFff', 'ffofFfff', 'offfffff', 'foffffff', 'foffffff', 'ofofffff', 'ooofffff', w=w)
        side = ['OOFFFoFFFFFoFFF', 'FOOOFFoFFFFFFFO', 'FFOOOFoFFFFFFOO', 'FFFOOOOOFFFFOOO',
                'FFFFFOOOFFFOOOF', 'FoFFFFFFOFOOFFF', 'FOOFFFOOOFFOFFF', 'FFOOFFFOFFFFFff',
                'FFFOOFFFOFFfffF', 'FFFFOFFoFffofff', 'FFFFFFoffffofff'] + ['OFFFFFoffffffff'] * 4
        paint['head'] = Spec(front=face, side=side, back='F', top='F', bottom='f')
        return
    profile = ['S' * hw, 'S' + ':' * (hw - 1), 'S:' + 's' * (hw - 2)]
    profile.extend([':' + 's' * (hw - 1)] * (h - 6))
    profile.extend(['S:' + 's' * (hw - 2), 'S::' + 's' * (hw - 3), 'XS:' + ':' * (hw - 3)])
    if race in ('elf', 'dark_elf'):
        profile[8:12] = [':ssssss;', 'ss;;sss;', ':;;ssss4', '::sssss:']
        profile[-2:] = ['XS::ssss', 'XXS:::::']
    elif race == 'human':
        profile[9:12] = [':ssssss;', ':s;;sss4', ':ssssss:']
    elif race == 'giant':
        profile[3:5] = ['S::::ss:', ':sssssss']
        profile[9:12] = [':ssssss;', 'Ss;;sss;', 'S:sssssS']
        profile[-3:] = ['S::sssss', 'XS:sssss', 'XXS:::::']
    elif race == 'dwarf':
        profile[10:13] = [':sssssss;', 'S:s;;sss4', 'S:ssssss:']
    elif race == 'goblin':
        profile[8:12] = ['S:sssssss;', ':s;;ssssss', ':s;sssssss', 'S:ssssssss']
        profile[15:] = ['S::sssss;;', 'SS::ssssss', 'XS::::ssss', 'XXSS::::::']
    elif race == 'orc':
        profile[10:13] = ['S:ssssss;', ':ss;;ssXs', 'S:ssssssS']
    if female:
        # Taper the jaw in the shading, leaving the head, helmet and every face stamp aligned.
        profile[-3] = 'S:' + profile[-3][2:]
        profile[-2] = 'XS:' + profile[-2][3:]
        profile[-1] = ('XXSS' if race in ('elf', 'dark_elf', 'goblin') else 'XSS:') + profile[-1][4:]
    side = ['S' + 's' * (d - 1)] * (h - 3) + ['S' + ':' * (d - 1)] * 3
    if race in ('human', 'dwarf', 'giant', 'orc'):
        side = overlay(side, [';;s', 'sr:', 'sS:', ':s:'], d // 2 - 1, h // 2 - 1)
    paint['head'] = head_spec(sym(*profile, w=w), w, h, d, side=side)


def portrait_noses(s, paint, race, female):
    # Width, height, projection, pitch. Each existing nose keeps its own bone and choice index.
    shapes = {
        'human': [None, (1.55, .9, .69, 0), (1.55, 1.4, .8, 0), (1, .85, .53, 0),
                  (2.18, 1.13, .87, 0), (1.6, 1.75, 1.16, -6)],
        'elf': [None, (.95, .88, .48, 0), (1.48, .89, .68, 0), (1.25, 1.48, .84, -5)],
        'dark_elf': [None, (1, .9, .55, 0), (1.5, .96, .7, 0), (1.35, 1.55, .92, -7)],
        'dwarf': [(2.62, 1.66, 1.51, 0), (3.06, 1.34, 1.48, 0), (2.4, 1.5, 1.86, 0),
                  (1.85, 1.8, 1.37, -5), None],
        'giant': [None, (1.84, 1.34, .93, 0), (2.44, 1.27, 1.05, 0), (1.88, 1.88, 1.45, -6)],
        'orc': [None, (2.85, 1.06, 1.13, 0), (2.26, 1.56, 1.56, -5)],
        'gnome': [(2.9, 2.1, 2.1, 0), (2.4, 1.7, 1.7, 0), (2.6, 1.9, 2.9, 8), (3.4, 1.8, 1.9, 0), (1.8, 1.4, 1.2, 0)],
        'troll': [(2.7, 2.4, 3.3, 24), (2.2, 2.9, 3.6, 31), (3.1, 2.1, 2.9, 15)],
        'undead': [None, (1, .8, .5, 0), (1.5, .8, .6, 0)],
        'demon': [None, (1, .9, .55, 0), (1.5, .96, .7, 0), (1.35, 1.55, .92, -7)],
        'goblin': [(1.93, 1.51, 2.26, 5), (1.64, 1.54, 3.53, 9), (2.6, 1.49, 2.15, 4), (1.56, 1.13, 1.46, 4)],
    }
    _, hh, hd = s['head']
    tip = {'troll': 5.6, 'goblin': 6.04, 'dwarf': 6.56, 'orc': 6.17, 'gnome': 6.5}.get(race, 5.93)
    for bone in s['bones']:
        if not bone.name.endswith('_nose'):
            continue
        n = int(bone.name[1:bone.name.index('_')])
        width, height, depth, pitch = shapes[race][n]
        if female:
            width *= .92
            depth *= .9
        part = bone.boxes[0].part
        # UV dimensions are integers. Use a small inset for the subpixel bridge and smooth tip.
        tw = 5 if width >= 2.1 else 4 if width > 1.2 else 3
        th = 4 if height > 1.2 else 3
        inset = ((tw - width) + (th - height)) / 2
        w, h = tw - inset, th - inset
        extra = math.ceil(depth + inset + .05) - inset
        bone.pivot = (0, -hh + tip - h - math.sin(math.radians(pitch)) * depth, -hd / 2)
        bone.rotation = deg(pitch, 0, 0)
        bone.boxes = [detailed_box(-w / 2, 0, -depth, w, h, extra, part, inset)]
        bridge = {3: 's;s', 4: 's;;s', 5: 'ss;ss'}[tw]
        front = {3: ['r4r', 'SrS'], 4: [':44:', 'S::S'], 5: [':s4s:', ':X:X:']}[tw]
        if race in ('goblin', 'orc'):
            front = {3: ['s;s', 'XsX'], 4: [':;;:', 'XssX'], 5: [':s;s:', 'SXsXS']}[tw]
        elif race == 'gnome':
            # A ruddy bulb with its light on one side.
            bridge = {3: 's;s', 4: '4;;4', 5: '4;;s4'}[tw]
            front = {3: ['r;r', 'SrS'], 4: ['r;4r', 'SrrS'], 5: ['r;44r', 'SrrrS']}[tw]
        paint[part] = Spec(front=[bridge] * (th - 2) + front, bands=['s'] * (th - 1) + [':'], top=';', bottom='S')


def portrait_ears(s, paint, race):
    """Shade the inner ear separately from the edge. Retain the original silhouette and bone count."""
    for bone in s['bones']:
        if '_ear_' not in bone.name:
            continue
        for i, box in enumerate(bone.boxes):
            part = box.part
            if race == 'beastfolk':
                if part.endswith('_tip'):
                    paint[part] = Spec(bands=['O'], top='O', bottom='F')
                elif part.endswith('_mid'):
                    if box.w == 1:
                        paint[part] = Spec(bands=['O', 'F', 'F', 'O'], side=['OFF', 'Frr', 'Frf', 'oFF'], top='O', bottom='O')
                    else:
                        paint[part] = Spec(bands=['O', 'F', 'F'], front=['OO', 'Or', 'Fr'][:box.h], top='O')
                else:
                    paint[part] = Spec(bands=['F'], front=['OrrO', 'Fr4F', 'oFFo'] if box.w == 4 else ['OrO', 'F4F'],
                                       top='F', bottom='F')
                continue
            if i:
                paint[part] = Spec(bands=[';', 's', ':'], top=';', bottom='S')
                continue
            w, h, d = box.w, box.h, box.d
            bone.boxes[0] = detailed_box(box.x, box.y, box.z, w, h, d, part, 2)
            if race in ('goblin', 'troll'):
                mid = [';' * (w + 2), 's' + 'r' * w + 's'] + ['s' + 'l' * w + ':'] * (h - 2)
                mid += [':' + 'r' * w + ':', 'S' * (w + 2)]
                paint[part] = Spec(front=mid, bands=['s'] * h + [':', 'S'], top=';', bottom='S')
            else:
                edge = 'S' if race == 'dark_elf' else ':'
                inner = [';' * (d + 2), ':s' + 'r' * (d - 1) + 's', edge + 'l' * (d - 1) + '4s']
                if h == 3:
                    inner.append(':' + 'r' * (d - 1) + '4s')
                inner.append(':' * (d + 2))
                paint[part] = Spec(side=inner, bands=[';', 's', 'r', ':', 'S'], top=';', bottom='S')


def orc_features(s, paint, female):
    # Cut the overhang back to expose the whole iris. The tusks remain attached to the lower jaw.
    parts = {b.name: b for b in s['bones']}
    ridge = parts['brow']
    ridge.pivot = (0, -7.05, -4)
    ridge.boxes = [detailed_box(-4.25, 0, -.61, 8.5, 1.5, 1.5, 'brow', 3.5)]
    paint['brow'] = Spec(bands=['s', 's', 's', ':', 'S'], top='s', bottom='S',
                         front=sym(':sssss', 's;;;ss', 'sssss:', 'sbbssS' if female else ':bbs:;',
                                   'SssbbS' if female else 'XSSbbS', w=12))
    mouth = parts['jaw']
    mouth.pivot = (0, -2.71, -4)
    mouth.boxes[0] = detailed_box(-3.5, 0, -1.74, 7, 3, 2, 'jaw', 3)
    mouth.boxes[1] = Box(-2.5, 2.48, -1.43, 5, 1, 2, 'chin')
    paint['jaw'] = Spec(bands=[':', 's', 's', 's', ':', 'S'], top='s', bottom='S',
                        front=sym(':s::s', 'sXk77' if female else 'SXkmm', ':srrl' if female else ':s:SS',
                                  'ss;;s', 'S:::s', 'XSS::', w=10))
    paint['chin'] = Spec(bands=['S'], front=['S:::S'], bottom='X')
    for side, sign in SIDES:
        part = parts['tusk_' + side]
        part.pivot = (sign * 2.24, -.72, -6.24)
        part.rotation = deg(9, 0, sign * 13)
        length = 2 if female else 3
        part.boxes = [detailed_box(-.4, -length + .2, 0, .8, length - .2, .8, 'tusk', 1.2)]
    paint['tusk'] = Spec(bands=['t', 't', 'B', 'o'], top='t', bottom='B',
                         front=['tt', 'tB', 'BB', 'Ba'][:3 if female else 4])


def animal_features(s, paint, female):
    """Five distinct muzzles, with a light strip, whisker spots and a mouth below the nose."""
    paint['snout'] = Spec(bands=['k', 'P', 'k'], front=['6666', 'kPPk', 'kPPk'], top='6', bottom='k')
    for bone in s['bones']:
        if not bone.name.endswith('_muzzle'):
            continue
        n = int(bone.name[1])
        box = bone.boxes[0]
        w, h, d = box.w, box.h, box.d
        depth = (2.28, 1.69, 3.14, 2.34, 1.92)[n] - (.15 if female else 0)
        bone.pivot = (0, -2.83, -3.5)
        bone.boxes = [detailed_box(-w / 2, 0, -depth, w, h, d, box.part, 3),
                      detailed_box(-1, -.32, -depth - .37, 2, 1, 1, 'snout', 2)]
        front = [
            ['FffkffF', 'fffkfff', 'fofkfof', 'fomfmof', 'fffmfff', 'offfffo'],
            ['FffkffF', 'ffokoff', 'fofffof', 'ffmmmff', 'offfffo'],
            ['offkffo', 'fffkfff', 'fofkfof', 'fffmfff', 'fmmfmmf', 'offfffo'],
            ['FffkkffF', 'ffoffoff', 'foffffof', 'ffmmmmff', 'ffBffBff', 'ooffffoo'],
            ['FfkkfF', 'ffmmff', 'ofofof', 'fmffmf', 'offffo'],
        ][n]
        paint[box.part] = Spec(front=front, bands=['F'] + ['f'] * (h + 1) + ['o'], top='f', bottom='o')


# The species of the beastfolk -----------------------------------------------------------------------------------------
# They share the body, the head and all the clothes. Each has its own muzzles, ears, tail and pieces of the head, and a
# coat: how the fur everybody shares is painted for it. The order is the number saved with the character: add at the end.

BREEDS = ('fox', 'wolf', 'cat', 'tiger', 'lion', 'panther', 'bear', 'boar', 'rabbit', 'raccoon', 'frog')
# Colours no player chooses, as channels of the coat: ink, white and bare pink. RaceTextures has the same.
FIXED = {'ink': 10, 'bone': 11, 'flesh': 12}

# The left half of the face, sixteen texels wide by fifteen; the eyes are drawn over rows five to eight.
BREED_FACES = {
    'wolf': ('OFFFFFFO', 'OFFFFFOO', 'FFFFFFOO', 'FFffFFFO', 'FfffFFFO', 'FFFFFFFF', 'OFFFFFFF', 'OOFFFFFf', 'fOFFFfff', 'ffFFffff',
             'fffFffff', 'offfffff', 'ooffffff', 'oofoffff', 'ooooffff'),
    'cat': ('FOFOFFOF', 'FOFOFFOF', 'FFOFFOFO', 'FFFFFOFO', 'FFFFFFFF', 'OFFFFFFF', 'FFFFFFFF', 'OOFFFFff', 'FFFFFfff', 'OOOFffff',
            'FFFfffff', 'OOffffff', 'FFffffff', 'oFffffff', 'ooffffff'),
    'tiger': ('FFkFFkFk', 'FkkFFFkk', 'kFFFFkFk', 'kFFBBFFk', 'FkFBBFFF', 'FFFFFFFF', 'kkFFFFFF', 'FFFFFFFB', 'kkFFFFBB', 'FFFBBBBB',
              'kkkBBBBB', 'FBBBBBBB', 'kkBkBBBB', 'FBBBBBBB', 'kkBBBBBB'),
    'lion': ('FFFFFFFO', 'FFFFFFFO', 'FFFFFFFF', 'FFFffFFF', 'FFFffFFF', 'FFFFFFFF', 'OFFFFFFF', 'FFFFFFFf', 'FFFFFfff', 'FFFFffff',
             'FFFfffff', 'FFffffff', 'offfffff', 'offfffff', 'ooffffff'),
    'panther': ('OFFFFFFF', 'FFFOFFFF', 'FOFFFFOF', 'FFFFFFFF', 'FFFFFFFF', 'OFFFFFFF', 'OFFFFFFF', 'FFFFFFFO', 'FOFFFFOO', 'FFFFOOOO',
                'OFFOOOOO', 'FFOOOOOO', 'OFFOOOOO', 'OOFOOOOO', 'OOOOOOOO'),
    'bear': ('OFFFFFFF', 'FFFFFFFF', 'FFFFFFFF', 'FFFFFFFF', 'FFFFFFFF', 'FFFFFFFO', 'FFFFFFFO', 'OFFFFFFf', 'FFFFFfff', 'FFFFffff',
             'OFFFffff', 'FFFFffff', 'OFFFFfff', 'OOFFFFff', 'OOOOFFFF'),
    'boar': ('OFFFFOOO', 'FFFFFOOO', 'FFFFFFOO', 'OOOOFFFO', 'OOOOOFFF', 'FFFFFFFF', 'FFFFFFFF', 'OFFFFFFO', 'OFFFFFOO', 'FFFFFOOO',
             'OFFFFOOO', 'FOFFFFOO', 'OFFFFFOO', 'OOOFFFFO', 'OOOOOOOO'),
    'rabbit': ('FFFFFFFF', 'FFFFFFFF', 'FFFFFFFO', 'FFFffFFF', 'FFffffFF', 'FffffffF', 'FffffffF', 'FffffffB', 'FFffffBB', 'FFfFBBBB',
               'FFFBBBBB', 'fFBBBBBB', 'ffBBBBBB', 'offBBBBB', 'ooffBBBB'),
    'raccoon': ('FFFFFFFO', 'FFFFFFFO', 'FFFFFFFk', 'FBBBBFFk', 'BBBBBBFk', 'kkkkkkBk', 'kkkkkkkk', 'kkkkkkkB', 'kkkkkkBB', 'BkkkkBBB',
                'BBkkBBBB', 'FBBBBBBB', 'FFBBBBBB', 'oFFBBBBB', 'ooffffff'),
    'frog': ('Ssssssss', 'ssssssss', 'ssssssss', 'ssssssss', 'ssssssss', 'Ssssssss', 'ssssssss', 'sssssssS', 'ssssssss', 'ssssssss',
             'φφφφφφφφ', 'φφφφφφφφ', 'φφφφφφφφ', 'Φφφφφφφφ', 'ΦΦφφφφφφ'),
}


# What frogs choose instead of a beard and a hair style: how their skin is painted, in the colour other species have in
# their hair, and what grows on their heads. New ones at the end: the choices are saved by number.
FROG_PATTERNS = ('spots', 'plain', 'blotches', 'stripes', 'bands', 'dart')
FROG_HEADS = ('smooth', 'crest', 'horns', 'warts', 'sac', 'gills')


def frog_skin(pattern, part, face, i, j, w, h, token):
    """The token of a texel of the frogs' bare skin."""
    if part in ('mane', 'bib'):  # They wear a scarf where the others have fur.
        return {'F': 'C', 'O': 'c', 'f': 'D', 'o': 'd'}.get(token, token)
    if token == 'n':
        return 'φ'
    if part == 'head' and face in ('right', 'left'):
        token = 'f' if j > 9 else 'F'
    elif part == 'head':
        token = {'top': 'F', 'back': 'F', 'bottom': 'f'}.get(face, token)
    light = token in 'fo'
    plain = {'F': 's', 'O': 'S', 'f': 'φ', 'o': 'Φ'}[token]
    if light and pattern != 'dart':
        return plain
    middle = abs(i - (w - 1) / 2)
    drawn = {
        'plain': False,
        'spots': (i * 7 + j * 5 + (j // 3) * 4) % 23 in (0, 1),
        'blotches': (i // 3 * 5 + (j + i // 3) // 3 * 3) % 7 in (0, 3) and (i % 3 + (j + i // 3) % 3) != 4,
        'stripes': (abs(middle - w * .28) < .8 if face in ('top', 'back', 'front') else j % 6 == 1) and part not in ('palm', 'fingers', 'thumb'),
        'bands': j % 4 < 2 and face not in ('top', 'bottom') if part != 'head' else j % 5 in (2, 3),
        'dart': (i // 2 + (j // 3) * 2 + (j // 5)) % 5 in (0, 1, 2) and (i + j * 2) % 7 != 0,
    }[pattern]
    return ('h' if token in 'Oo' else 'H') if drawn else plain


def coat(breed, part, face, i, j, w, h, token):
    """The token a texel of the shared fur has on {breed}. {token} is the fox's: F and O of its colour, f and o of the light one."""
    light = token in 'fo'
    if part == 'head':
        rows = BREED_FACES[breed]
        if face == 'front':
            return rows[j][min(i, w - 1 - i)]
        if face == 'bottom':
            return {'tiger': 'B', 'panther': 'O', 'rabbit': 'B', 'raccoon': 'B', 'bear': 'F', 'boar': 'O'}.get(breed, 'f')
        # Rows of the sides follow the edge of the face, so the cheeks and the masks go round the head.
        near = {'right': w - 1 - i, 'left': i}.get(face)
        if face == 'top':
            i, j = min(i, w - 1 - i), h - 1 - j
        elif face == 'back':
            i = min(i, w - 1 - i)
        if breed == 'tiger':
            if near is not None and j > 10 and near < 7:
                return 'k' if j == 12 and near < 5 else 'B'
            stripes = ('...kkk....kk....', '................', '................', 'kk....kkk.....kk', '................', '................') if near is None \
                else ('....k....k....k.', '....kk...kk...k.', '.........k....k.')
            return 'k' if stripes[j % len(stripes)][(i if near is None else near) % 16] == 'k' else 'F'
        if breed == 'cat':
            if near is not None:
                return 'f' if j > 11 and near < 6 else 'O' if j % 3 == 1 and near % 7 != 6 else 'F'
            return 'O' if i % 3 == 1 else 'F'
        if breed == 'raccoon':
            if near is not None:
                return 'k' if 5 <= j <= 8 and near < 6 else 'B' if (j in (3, 4) or 9 <= j <= 10) and near < 7 else 'F' if (near + j) % 5 else 'O'
            return 'O' if i % 4 == 3 else 'F'
        if breed == 'wolf':
            if near is not None:
                return 'f' if j > 8 and near < 9 - (j % 2) else 'O' if j < 3 or near > 10 else 'F'
            return 'O' if i > 3 or j % 4 == 0 else 'F'
        if breed == 'rabbit':
            return 'B' if near is not None and j > 9 and near < 5 else 'O' if face == 'back' and i > 5 and j > 9 else 'F'
        if breed == 'lion':
            return 'f' if near is not None and j > 10 and near < 6 else 'F'
        if breed == 'boar':
            return 'h' if near is None and i > 5 else 'O' if (i * 3 + j) % 7 == 0 else 'F'
        if breed == 'panther':
            return 'O' if (i // 2 * 3 + j // 2 * 5) % 7 == 0 else 'F'
        return 'O' if (i * 7 + j * 5) % 19 == 0 else 'F'
    paws = part in ('palm', 'fingers', 'thumb', 'toe')
    lower = paws or part.endswith(('_6_9', '_6_13'))
    middle = abs(i - (w - 1) / 2) < w / 4
    if breed == 'wolf':
        return 'O' if face == 'back' and middle and not lower else token
    if breed == 'cat':
        if light:
            return token
        return 'O' if not paws and face not in ('top', 'bottom') and j % 3 == 1 else 'F'
    if breed == 'tiger':
        if light:
            return 'B'
        if paws:
            return 'O' if token == 'O' else 'F'
        row = ('kk.k', '....', '.kkk', '....', 'k..k')[(j + (face in ('left', 'back')) * 2) % 5]
        return 'k' if face not in ('top', 'bottom') and row[i % 4] == 'k' else 'F'
    if breed == 'lion':
        return 'F' if token == 'O' and not paws else token
    if breed == 'panther':
        return 'O' if light or (i // 2 * 3 + j // 2 * 5) % 7 == 0 else 'F'
    if breed == 'bear':
        return 'F' if light else token
    if breed == 'boar':
        return 'h' if face == 'back' and middle and not lower else 'O' if light or lower and token == 'O' else 'F'
    if breed == 'rabbit':
        return 'B' if light or part == 'toe' else 'F'
    if breed == 'raccoon':
        return 'k' if lower else 'O' if token == 'O' else token
    return token


def coat_mask(model, breed, pattern='spots'):
    """What the coat of {breed} ({pattern}: that of the frogs) changes of the mask: red the channel and green the brightness times 128, nothing elsewhere."""
    custom = custom_keys('beastfolk')
    out = Image.new('RGBA', (TW, model.th), (0, 0, 0, 0))
    px = out.load()
    seed = zlib.crc32((model.key + breed).encode()) & 0xffff
    rng = random.Random(seed)
    done = set()
    own = {name for category in ('breed', 'nose', 'ears', 'style') for names in model.groups[category] for name in names}
    if breed == 'frog':
        own -= set(model.groups['breed'][BREEDS.index('frog')])  # The skin of its jaw goes on with the rest.
    for bone in model.bones:
        if bone.name in own:
            continue  # They are of a species already.
        for box in bone.boxes:
            if (box.u, box.v) in done:
                continue
            done.add((box.u, box.v))
            for name, u, v, fw, fh in faces_of(box):
                rows = model.paint[box.part].face(name, fw, fh)
                for j in range(fh):
                    for i in range(fw):
                        if breed == 'frog' and rows[j][i] in 'FfOon':
                            token = frog_skin(pattern, box.part, name, i, j, fw, fh, rows[j][i])
                            if box.part == 'head' and name == 'front' and token not in 'Hh':
                                token = BREED_FACES['frog'][j][min(i, fw - 1 - i)]
                        elif rows[j][i] in 'FfOo':
                            token = coat(breed, box.part, name, i, j, fw, fh, rows[j][i])
                        else:
                            continue
                        key, f = texel(token, strand_noise(seed, i), i / max(1, fw - 1), j / max(1, fh - 1), name, rng)
                        px[u + i, v + j] = (custom[key] if key in custom else FIXED[key], max(0, min(255, round(f * 128))), 0, 255)
    return out


def breed_library(s, paint, female):
    """The muzzles, ears, tails and heads of the species, after the fox's own."""
    hw, hh, hd = s['head']
    kinds = s['breeds'] = {'fox': (list(range(len(s['groups']['nose']))), list(range(len(s['groups']['ears']))))}
    by = {b.name: b for b in s['bones']}

    # The tail keeps its two joints, without boxes of their own, for whatever hangs from them.
    fox_tail, fox_brush = by['tail'].boxes, by['brush'].boxes
    by['tail'].boxes, by['brush'].boxes = [], []
    ruffs = [by['ruff_right'], by['ruff_left']]
    for ruff in ruffs:
        s['bones'].remove(ruff)
    group(s, 'breed', lambda: add(s, *ruffs), lambda: add(s, Bone('tail_base', (0, 0, 0), fox_tail, parent='tail'),
                                                          Bone('tail_brush', (0, 0, 0), fox_brush, parent='brush')))

    def snout(w, h, d, front, *, y=-2.83, tip=(2, 1), pink=False, back='F', teeth=False, tusks=0):
        """A muzzle with a nose on its end. {front} is its face, three texels larger than the box each way."""
        def make():
            p = 'n%d_' % len(s['groups']['nose'])
            assert len(front) == h + 3 and {len(row) for row in front} == {w + 3}, front
            side = [back * 2 + front[k][0] * (d + 1) for k in range(h + 3)]
            paint[p + 'snout'] = Spec(front=list(front), side=side, back='F', bottom=front[-1][len(front[0]) // 2],
                                      top=[back * (w + 3)] * (d + 1) + [front[0]] * 2)
            paint[p + 'tip'] = Spec(bands=['&' if pink else 'k'], top='&' if pink else '6', bottom='%' if pink else 'k')
            boxes = [detailed_box(-w / 2, 0, -d, w, h, d, p + 'snout', 3)]
            if tip:
                boxes.append(detailed_box(-tip[0] / 2, -.25, -d - .4, tip[0], tip[1], 1, p + 'tip', 1))
            add(s, Bone('muzzle', (0, y, -hd / 2), boxes, parent='head'))
            if teeth:
                paint[p + 'teeth'] = Spec(bands=['t', 'B'], front=['t8t', 't8t'], top='t', bottom='B')
                add(s, Bone('teeth', (0, h - .2, -d + .2), [Box(-1.5, 0, -.5, 3, 2, 1, p + 'teeth', -.3)], parent='muzzle'))
            if tusks:
                paint[p + 'tusk'] = Spec(bands=['t', 't', 'B'], top='t', bottom='#')
                for side_, sign in SIDES:
                    add(s, Bone('tusk_' + side_, (sign * (w / 2 + .1), h - .6, -d + 1.6), [Box(-.5, -tusks, -.5, 1, tusks, 1, p + 'tusk')],
                                deg(12, 0, sign * 20), 'muzzle'))
        return make

    def ear(boxes, x, rotation, *, y=0, z=.4):
        """A pair of ears of {boxes}: (x, y, z, w, h, d, rows of the inner side, token behind) for the left one."""
        def make():
            p = 'e%d_' % len(s['groups']['ears'])
            for side_, sign in SIDES:
                parts = []
                for k, (bx, bout, bz, w, h, d, front, behind) in enumerate(boxes):
                    part = '%s%d_%s' % (p, k, side_)
                    rows = list(front) if sign > 0 else [row[::-1] for row in front]
                    paint[part] = Spec(front=rows, bands=[behind], top=behind, bottom=behind)
                    parts.append(Box(bx if sign > 0 else -bx - w, bout, bz, w, h, d, part))
                rx, ry, rz = rotation
                add(s, Bone('ear_' + side_, (sign * (hw / 2 - x), -hh + y, z), parts, deg(rx, sign * ry, sign * rz), 'head'))
        return make

    def cheeks(token, tip, size=4, turn=23):
        def make():
            for side_, sign in SIDES:
                part = 'k%d_ruff_%s' % (len(s['groups']['breed']), side_)
                front = [token * 2] + [token + tip] * (size - 2) + ['.' + tip]
                paint[part] = Spec(front=front if sign < 0 else [row[::-1] for row in front], side=[token * 3] * (size - 1) + [tip * 3],
                                   back=[token * 2] * size, top=token, bottom=tip)
                add(s, Bone('ruff_' + side_, (sign * 3.4, -3.9, -1.9), [Box(-1, 0, -1.5, 2, size, 3, part)], deg(14, sign * -6, -sign * turn), 'head'))
        return make

    def whiskers(token='f', y=-1.7, z=-1.2):
        def make():
            part = 'k%d_whisker' % len(s['groups']['breed'])
            paint[part] = Spec(bands=[token], top=token, bottom=token)
            for side_, sign in SIDES:
                for name, up, tilt in (('whisker_', 0, -9), ('bristle_', .55, 11)):
                    add(s, Bone(name + side_, (sign * 2, y + up, -hd / 2 + z), [Box(0 if sign > 0 else -4, -.5, -.5, 4, 1, 1, part, -.43)],
                                deg(0, -sign * 24, sign * tilt), 'head'))
        return make

    def tail_of(base, end, *, tip=None):
        """{base} and {end}: thickness, length, bands along the tail and how much thinner. {tip}: a tuft on the end."""
        def make():
            n = len(s['groups']['breed'])
            for name, parent, piece in (('tail', 'tail', base), ('brush', 'brush', end)):
                if not piece:
                    continue
                size, length, rings, thin = piece
                part = 'k%d_%s' % (n, name)
                rows = (rings * length)[:length]
                paint[part] = Spec(top=[c * size for c in reversed(rows)], bottom=[c * size for c in rows], right=[rows[::-1]] * size, left=[rows] * size,
                                   front=rows[0], back=rows[-1])
                boxes = [Box(-size / 2, -size / 2, 0, size, size, length, part, -thin)]
                if tip and name == 'brush':
                    token, big, far = tip
                    paint['k%d_tuft' % n] = Spec(bands=[token], top=token, bottom=token)
                    boxes.append(Box(-big / 2, -big / 2, length - 1, big, big, far, 'k%d_tuft' % n))
                add(s, Bone('tail_' + ('base' if name == 'tail' else name), (0, 0, 0), boxes, parent=parent))
        return make

    def piece(name, box, spec, pivot=(0, 0, 0), rotation=(0, 0, 0)):
        def make():
            part = 'k%d_%s' % (len(s['groups']['breed']), name)
            paint[part] = spec
            add(s, Bone(name, pivot, [Box(*box, part)], deg(*rotation), 'head'))
        return make

    def breed(name, noses, ears, *pieces, shared=()):
        first = len(s['groups']['nose'])
        for make in noses:
            group(s, 'nose', *([make] if make else []))
        chosen = [group(s, 'ears', make) for make in ears] + list(shared)
        kinds[name] = (list(range(first, first + len(noses))), chosen)
        group(s, 'breed', *pieces)

    pointed, rounded, tall, floppy = range(4)
    breed('wolf', [snout(4, 3, 4, ['FOOOOOF', 'FFfOfFF', 'fffffff', 'fffkfff', 'ffmkmff', 'offffoo'], back='O'),
                   snout(4, 3, 5, ['FOOOOOF', 'FffOffF', 'fofkfof', 'ffmkmff', 'fBfffBf', 'offfffo'], back='O'),
                   snout(3, 3, 4, ['OOOOOO', 'FfOOfF', 'ffffff', 'ffkkff', 'fmffmf', 'offffo'], back='O')],
          [ear([(-1.5, -2.6, -1, 3, 3, 2, ['OrO', 'FrF', 'FrF'], 'O'), (-1, -3.6, -.6, 2, 1, 1, ['OO'], 'O'), (-.5, -4.3, -.5, 1, 1, 1, ['O'], 'O')], 1.4, (-6, -14, 15)),
           ear([(-1.5, -2.6, -1, 3, 3, 2, ['OrO', 'FrF', 'FrF'], 'O'), (-1.6, -3.4, -.6, 1, 1, 1, ['O'], 'O')], 1.2, (-2, -22, 30))],
          cheeks('F', 'f', 5, 26), tail_of((3, 4, 'FFOO', 0), (4, 6, 'FFOFOO', 0), tip=('O', 2, 3)), shared=(tall,))
    breed('cat', [snout(3, 2, 1, ['FFffFF', 'ffffff', 'ffkkff', 'fkffkf', 'offffo'], pink=True, tip=(1, 1)),
                  snout(4, 2, 1, ['FfffffF', 'fffffff', 'fofkfof', 'fkkfkkf', 'offfffo'], tip=(1, 1))],
          [ear([(-1.5, -2, -.5, 3, 2, 1, ['FrF', 'rrr'], 'F'), (-1, -3, -.5, 2, 1, 1, ['FF'], 'O'), (-.5, -4, -.5, 1, 1, 1, ['O'], 'O')], 1.5, (-8, -18, 17)),
           ear([(-1.5, -2, -.5, 3, 2, 1, ['FrF', 'rrr'], 'F'), (-1, -3, -.5, 2, 1, 1, ['FF'], 'O'), (-.5, -4, -.5, 1, 1, 1, ['O'], 'O')], .9, (4, -30, 48), y=.7)],
          whiskers(), tail_of((2, 4, 'FFOF', 0), (2, 9, 'OFFOFFOFO', .2)), shared=(pointed,))
    great = [snout(5, 3, 2, ['FFFFFFFF', 'ffffffff', 'foffffof', 'ffokkoff', 'fkkffkkf', 'offffffo'], tip=(3, 1)),
             snout(5, 3, 3, ['FFFFFFFF', 'ffffffff', 'fofkkfof', 'ffmkkmff', 'fBmmmmBf', 'offffffo'], tip=(3, 1))]
    white = [snout(5, 3, 2, ['FFFFFFFF', 'BBBBBBBB', 'BkBBBBkB', 'BBBkkBBB', 'BkkBBkkB', 'BBBBBBBB'], tip=(3, 1), pink=True),
             snout(5, 3, 3, ['FFFFFFFF', 'BBBBBBBB', 'BkBkkBkB', 'BBmkkmBB', 'BtmmmmtB', 'BBBBBBBB'], tip=(3, 1))]
    dark = [snout(5, 3, 2, ['FFFFFFFF', 'OFFFFFFO', 'OkFFFFkO', 'OOFkkFOO', 'OkkOOkkO', 'OOOOOOOO'], tip=(3, 1)),
            snout(5, 3, 3, ['FFFFFFFF', 'OFFFFFFO', 'OkFkkFkO', 'OOmkkmOO', 'OtmmmmtO', 'OOOOOOOO'], tip=(3, 1))]

    def round_ear(inner, behind, size=3):
        return ear([(-size / 2, -size + .5, -.5, size, size, 1, ['.' + behind * (size - 2) + '.'] + [behind + inner * (size - 2) + behind] * (size - 1), behind)],
                   1.1, (-4, -14, 26))

    breed('tiger', white, [round_ear('B', 'k'), round_ear('r', 'k', 4)], cheeks('B', 'k', 4, 19), whiskers('B'),
          tail_of((2, 4, 'FkFF', -.2), (2, 9, 'kFFkFFkkk', 0)))
    if female:
        manes = [piece('mane_chin', (-3, 0, -2, 6, 2, 4), Spec(bands=['f', 'o'], top='f', bottom='o'), (0, -.6, -.4)), cheeks('F', 'H', 4, 26)]
    else:
        def locks(w, h, d):
            # Strands of uneven length, darker towards their ends.
            tones, rnd = 'yHHhHhhb', random.Random(w * 100 + h * 10 + d)

            def side(width):
                ends = [rnd.choice((0, 1, 1, 2)) for _ in range(width)]
                lifts = [rnd.choice((0, 0, 1)) for _ in range(width)]
                return [''.join('.' if j >= h - ends[i] else tones[min(7, j * 7 // max(1, h - 1) + lifts[i])] for i in range(width)) for j in range(h)]
            return Spec(front=side(w), back=side(w), side=side(d), top='H', bottom='.')

        manes = [piece('mane_top', (-4, -1, -1, 8, 2, 3), Spec(bands=['y', 'H'], top='H', bottom='h'), (0, -hh, 1.2), (-6, 0, 0)),
                 piece('mane_crown', (-2, -1, -1, 4, 2, 2), Spec(bands=['y', 'H'], top='y', bottom='h'), (0, -hh + .3, -2.4), (16, 0, 0)),
                 piece('mane_right', (-1.4, 0, -1.5, 2, 9, 5), locks(2, 9, 5), (-hw / 2 - .1, -hh + .6, -.6), (0, -8, 13)),
                 piece('mane_left', (-.6, 0, -1.5, 2, 9, 5), locks(2, 9, 5), (hw / 2 + .1, -hh + .6, -.6), (0, 8, -13)),
                 piece('mane_back', (-4, 0, -1, 8, 10, 2), locks(8, 10, 2), (0, -hh - .6, hd / 2 + .2), (9, 0, 0)),
                 piece('mane_nape', (-5, 0, -1, 10, 6, 3), locks(10, 6, 3), (0, -3.4, hd / 2 - .8), (14, 0, 0)),
                 piece('mane_chin', (-3, 0, -2, 6, 4, 3), locks(6, 4, 3), (0, -.8, -.9), (-8, 0, 0))]
    breed('lion', great, [round_ear('r', 'F', 4), round_ear('f', 'O', 4)], *manes, whiskers(), tail_of((2, 4, 'F', 0), (1, 8, 'F', -.1), tip=('h', 3, 4)))
    breed('panther', dark, [round_ear('O', 'F'), round_ear('r', 'O', 4)], whiskers('o'), tail_of((2, 4, 'F', 0), (2, 10, 'FFFFFFFFOO', .15)))
    breed('bear', [snout(4, 3, 3, ['FFFFFFF', 'fffffff', 'fffkfff', 'fffkfff', 'fmmmmmf', 'offfffo'], y=-3.1, tip=(3, 2)),
                   snout(5, 3, 3, ['FFFFFFFF', 'ffffffff', 'fffkkfff', 'ffmkkmff', 'fmttttmf', 'offffffo'], y=-3.1, tip=(3, 2))],
          [ear([(-1.5, -2, -.5, 3, 3, 1, ['.F.', 'FfF', 'FfF'], 'F')], .9, (0, -10, 22), y=.2),
           ear([(-2, -3, -.5, 4, 4, 1, ['.FF.', 'FffF', 'FffF', 'FFFF'], 'F')], .9, (0, -10, 26), y=.6)],
          cheeks('F', 'O', 4, 17), piece('nape', (-3, 0, 0, 6, 4, 2), Spec(bands=['F', 'O', 'F', 'O'], top='F', bottom='O'), (0, -3.6, hd / 2 - .4), (8, 0, 0)),
          tail_of((3, 2, 'F', 0), None))
    boar_front = ['OOOOOOO', 'FOOOOOF', 'FFOOOFF', 'FFFOFFF', 'OFFFFFO', 'OOOOOOO']

    def boar(tusk, length):
        body = snout(4, 3, length, boar_front, y=-3, tip=None, back='O', tusks=tusk)

        def make():
            body()
            p = 'n%d_' % len(s['groups']['nose'])
            paint[p + 'disc'] = Spec(front=['&&&&&', '&k&k&', '&k&k&', '%%%%%'], bands=['%'], top='&', bottom='%')
            add(s, Bone('disc', (0, .1, -length - .5), [Box(-2.5, -.5, 0, 5, 4, 1, p + 'disc', -.15)], parent='muzzle'))
        return make

    bristles = Spec(bands=['y', 'H', 'h'], side=['yHyHyHHy', 'HyHhHyHh', 'hHhhhHhh'], top='H', bottom='h')
    breed('boar', [boar(2, 4), boar(3, 4), boar(0, 5)],
          [ear([(-1, -3, -.5, 3, 3, 1, ['.FO', 'FrO', 'FrF'], 'O'), (0, -4, -.5, 1, 1, 1, ['O'], 'O')], 1.2, (6, -20, 42), y=.5)],
          piece('crest', (-1, -2.4, -4, 2, 3, 8), bristles, (0, -hh, 0), (-5, 0, 0)), cheeks('F', 'O', 4, 18),
          tail_of((1, 4, 'F', 0), (1, 3, 'F', 0), tip=('h', 2, 2)), shared=(floppy,))
    lop = [(-1.5, 0, -1, 3, 8, 1, ['FFF'] + ['FrF'] * 5 + ['FFF', '.F.'], 'F')]
    breed('rabbit', [snout(3, 2, 1, ['FffffF', 'BBffBB', 'BBBBBB', 'BkBBkB', 'BBBBBB'], pink=True, tip=(1, 1), teeth=True),
                     snout(4, 2, 1, ['FfffffF', 'BBfffBB', 'BBBBBBB', 'BkBBBkB', 'BBBBBBB'], tip=(1, 1), teeth=True)],
          [ear([(-1.5, -8, -.5, 3, 8, 1, ['.F.', 'FFF', 'FrF', 'FrF', 'FrF', 'FrF', 'FrF', 'FFF'], 'F')], 2, (-7, -10, 9)),
           ear([(-1.5, -4, -.5, 3, 4, 1, ['FrF'] * 4, 'F'), (-1.5, -7, -1.5, 3, 4, 1, ['.F.', 'FFF', 'FFF', 'FFF'], 'O')], 2, (-7, -10, 14)),
           ear(lop, .3, (0, 0, -9), y=.3, z=.8)],
          whiskers('B', z=-.4), tail_of((4, 3, 'B', .1), None))
    breed('raccoon', [snout(3, 2, 3, ['BkkkkB', 'BBkkBB', 'BBBBBB', 'BBkkBB', 'BBBBBB'], back='k'),
                      snout(3, 2, 2, ['BFkkFB', 'BBBBBB', 'BBBBBB', 'BkBBkB', 'BBBBBB'], back='F')],
          [ear([(-1.5, -2, -.5, 3, 3, 1, ['FBF', 'BkB', 'BkB'], 'F')], 1.2, (-4, -12, 20)),
           ear([(-1.5, -2, -.5, 3, 3, 1, ['kBk', 'BFB', 'BFB'], 'k'), (-.5, -3, -.5, 1, 1, 1, ['k'], 'k')], 1.2, (-4, -12, 20))],
          cheeks('B', 'F', 4, 27), whiskers('B'), tail_of((3, 4, 'FkkF', 0), (4, 7, 'FkkFFkk', 0), tip=('k', 2, 2)))

    def bulge(size, x, y, front=None):
        """Eyes on top of the head, with the colour the player chooses and a lying pupil."""
        front = front or {3: ['sss', 'EPE', 'GPG'], 4: ['ssss', 'EGGE', 'PPPP', 'eEEe']}[size]
        return ear([(-size / 2, -size + 1, -size / 2, size, size, size, front, 's')], x, (0, 0, 0), y=y, z=(size - hd) / 2 - .3)

    wide = Spec(front=['O' * 10, 'f' * 10, 'offffffffo'], side=['O' * 7, 'f' * 7, 'o' * 7], back=['F' * 10, 'f' * 10, 'o' * 10], top='F', bottom='f')
    chin = Spec(bands=['f', 'f', 'o'], top='f', bottom='o')
    breed('frog', [None, snout(4, 1, 1, ['sssssss', 'sksssks', 'sssssss', 'SSSSSSS'], y=-3.9, tip=None, back='s')],
          [bulge(3, 1, -.7), bulge(4, 1.4, .2), bulge(3, 1, -.4, ['sss', 'SSS', 'EPE'])],
          piece('jaw', (-5, 0, -4, 10, 3, 7), wide, (0, -3, -.3)), piece('throat', (-3, 0, -3, 6, 2, 4), chin, (0, -.7, -.5)))
    assert tuple(kinds) == BREEDS

    # What grows on the heads of the frogs, after the hair styles of the others.
    def bump(name, x, y, z, w, h, d, spec, rotation=(0, 0, 0), grow=0.0, at=(0, 0, 0)):
        def make():
            paint['frog_' + name.rstrip('0123456789')] = spec
            add(s, Bone(name, at, [Box(x, y, z, w, h, d, 'frog_' + name.rstrip('0123456789'), grow)], deg(*rotation), 'head'))
        return make

    fin = Spec(side=['..HH....', '.HyHH.H.', 'HyHHyHHH', 'HhHhHhHh'], front=['.', '.', 'H', 'h'], back=['.', '.', 'y', 'H'], top='.', bottom='h')
    horn = Spec(bands=['H', 's'], top='H', bottom='s')
    wart = Spec(bands=['S'], top=';', bottom='S')
    frond = Spec(front=['HHHh'], back=['hHHH'], top=['HHHh'], bottom='h', side='H')
    heads = {
        'smooth': (), 'crest': (bump('crest', -.5, -4, -3.5, 1, 4, 8, fin, at=(0, -hh, 0)),),
        'horns': tuple(bump('horn%d' % k, -.5, -2, -.5, 1, 2, 1, horn, (0, 0, sign * 16), at=(sign * (hw / 2 - 1), -hh - 2.4, -1.4))
                       for k, (_, sign) in enumerate(SIDES)),
        'warts': tuple(bump('wart%d' % k, x - .5, y - .5, z - .5, 1, 1, 1, wart, grow=-.12)
                       for k, (x, y, z) in enumerate([(-1.6, -hh, 1.4), (.9, -hh, .2), (2.4, -hh, 2.2), (-.4, -hh, 3), (-4, -5.2, .6), (-4, -4.2, 2.3),
                                                      (4, -5.4, 1.6), (4, -4.4, -.8), (.6, -5.6, -3.5), (-2, -5, -3.5)])),
        'sac': (bump('sac', -3, 0, -4, 6, 4, 4, Spec(bands=['φ', 'φ', 'φ', 'Φ'], top='φ', bottom='Φ'), at=(0, -1.1, -1.4), grow=.1),),
        'gills': tuple(bump('gill%d' % (k * 3 + n), 0 if sign > 0 else -4, -.5, -.5, 4, 1, 1, frond, (0, -sign * 34, sign * tilt), at=(sign * 3.7, y, 1.6))
                       for k, (_, sign) in enumerate(SIDES) for n, (y, tilt) in enumerate([(-5.6, -36), (-4.4, -10), (-3.2, 16)])),
    }
    assert tuple(heads) == FROG_HEADS
    kinds['frog'] += ([group(s, 'style', *pieces) for pieces in heads.values()],)


def finish_portrait(s, paint, race, sex, face):
    if race == 'dwarf' and sex == 'female':
        return  # The reference portrait already has a high-resolution head, nose and ears.
    female = sex == 'female'
    portrait_stamps(KIN.get(race, race), female, face, *s['head'][:2])
    portrait_head(s, paint, KIN.get(race, race), female)
    if race in ('ratman', 'lizardman'):
        beast_portrait(s, paint, race)
        return
    portrait_ears(s, paint, race)
    if race == 'beastfolk':
        animal_features(s, paint, female)
        breed_library(s, paint, female)
    else:
        portrait_noses(s, paint, race, female)
    if race == 'orc':
        orc_features(s, paint, female)
    elif race == 'undead':
        undead_features(s, paint, female)
    elif race == 'demon':
        demon_features(s, paint, female)


def dwarf_head(s, paint):
    hw, hh, hd = s['head']
    head = next(b for b in s['bones'] if b.name == 'head')
    head.boxes[0] = detailed_box(-hw / 2, -hh, -hd / 2, hw, hh, hd, 'head', 9)
    # Temple shadows, a little light on the cheekbones and a softly shaded jaw.
    face = sym('SSSSSSSSS', 'SS:::::::', 'S:::sssss', 'S:sssssss', ':sssss;;;', ':ssssssss',
               ':ssssssss', ':ssssssss', ':ssssssss', ':ssssssss', ':ssssssss', ':s;;ssss4',
               ':sssssssS', '::sssssss', 'S:sssssss', 'S::ssss;;', 'XS::sssss', 'XSS::::::', w=18)
    # A flush ear on the side texture is visible without either projecting ear.
    side = ['S:' + 's' * 15] * 15 + ['S:' + 's' * 14 + ':', 'SS' + ':' * 15, 'XS' + ':' * 14 + 'S']
    side = overlay(side, [';;s', 'sr:', 'sS:', ':s:'], 6, 8)
    paint['head'] = head_spec(face, 18, 18, 17, side=side)

    def sculpt(name, row, depth, projection, extra, front):
        # Front rows and columns are texels. The inset sets the contour independently of the UV grid.
        w, h = len(front[0]) - extra, len(front) - extra
        paint[name] = Spec(front=front, bands=['s'] * (len(front) - 1) + [':'], top=';', bottom=':')
        box = detailed_box(-w / 2, 0, -projection, w, h, depth, name, extra)
        add(s, Bone('nose', (0, -hh + row, -hd / 2), [box], parent='head'))

    # Leave the eyes above the bridge clear and keep the lip line below the tip.
    group(s, 'nose', lambda: sculpt('n0_nose', 5.26, 1.2, .89, 2.8, ['ss;ss', ':s4s:', 'SrsrS', ':X:X:']))
    group(s, 'nose', lambda: sculpt('n1_nose', 4.95, 1.5, .72, 2.5, ['s;s;', 's;;s', ':44:', 'S::S']))
    group(s, 'nose', lambda: sculpt('n2_nose', 4.69, 1.75, 1.42, 2.25, ['ssss', ':;;:', 'r44r', 'X::X']))
    group(s, 'nose')  # Flat, shaded on the head.
    group(s, 'nose', lambda: sculpt('button_nose1', 5.46, 1, .55, 2, [';4;', 'r4r', 'SrS']))
    group(s, 'nose', lambda: sculpt('button_nose2', 5.44, 1, .67, 2, ['s;;s', 'r44r', 'S::S']))

    def ears(n, pointed):
        part = 'e%d_ear' % n
        if pointed:
            paint[part] = Spec(bands=[';', 's', 'r', ':'], side=grid(';;sss:', ':srrrs', 'S:5l4s', 'S::ss:'),
                               top='s', bottom='S')
            lift, sweep, z, depth = 29, 15, -.85, 4
        else:
            paint[part] = Spec(bands=[';', 's', 'r', 's', ':'], side=grid(':;;:', ';rrs', 'sl5s', 'sr4s', ':ss:'),
                               top='s', bottom='S')
            lift, sweep, z, depth = 5, 8, -.92, 2
        for side, sign in SIDES:
            box = detailed_box(0 if sign > 0 else -1, -1, z, 1, 2 if pointed else 3, depth, part, 2)
            add(s, Bone('ear_' + side, (sign * (hw / 2 - .13), -hh + (5 if pointed else 4.1), .32),
                        [box], deg(lift, sign * sweep, 0), 'head'))

    ear_choices(s, [None, lambda n: ears(n, False), lambda n: ears(n, True)])


def dwarf(sex):
    female = sex == 'female'
    s = humanoid((9, 9, 8), (11, 13, 7), (4, 12, 4), (5, 10, 5), reach=0.8, stance=2.7)
    paint = {}
    face = dwarf_portraits() if female else Face(9, 9, eye=4, brow=3, mouth=7)
    grooming(s, paint, face, 'dwarf', female)
    if female:
        dwarf_head(s, paint)
    else:
        paint['head'] = head_spec(bare_face(9, 9, 6, shade_row=False), 9, 9, 8)
        noses = [(3, 3, 2, 0), (4, 2, 2, 0), (3, 2, 3, 0), (2, 3, 2, -6), None]
        for v in noses:
            n = len(s['groups']['nose'])
            group(s, 'nose', *([lambda v=v, n=n: nose(s, paint, n, v[0], v[1], v[2], face.eye, v[3])] if v else []))
        humanlike_ears(s, paint, face)
    if not female:
        pauldrons(s, grow=2, height=4)
        rim = grid('NiMMiN', 'gNMMNg', 'NgwwgN', 'zzNNzz')
        paint['pauldron'] = Spec(bands=['M', 'N', 'g', 'z'], front=rim, back=rim, side=rim,
                                 top=grid('NNNNNN', 'NiggiN', 'MgMMgM', 'MgMMgM', 'NiggiN', 'NNNNNN'), bottom='z')
        belt(s, 8)
        paint['body'] = Spec(bands=['C'] * 12,
                             front=sym('CCCCss', 'CCCCCs', 'CCCCCT', 'CCCCCT', 'CCCCCT', 'CCCCCT', 'CCCCCT', 'CCCCCT',
                                       'CCCCCT', 'CCCCCT', 'cccccc', 'cccccc', w=11),
                             back=fill('C', 11, 12), top='C')
        paint['arm'] = Spec(bands=['M', 'z', 'c', 'C', 'c', 'K', 'v', 'L', 'K', 'S', 's', 's'],
                            side=grid('NNNN', 'zzzz', 'cCCc', 'YCCY', 'cCCc', 'KKKK', 'LggL', 'vgLv', 'KKKK',
                                      'SSSS', 'ssss', 'sSsS'), bottom='S')
        boots(s, 5)
        paint['belt'] = Spec(bands=['v', 'K'], front=sym('vLgUgw', 'KKKUgV', w=11), top='L', bottom='K')
    else:
        belt(s, 8)
        skirt(s, 10, 7, 'dress', flare=1)
        paint['body'] = Spec(bands=['C'] * 12,
                             front=sym('LvTTss', 'CKgTTs', 'CcLgTT', 'CcvLgU', 'CcLLvA', 'CcLvKA', 'CcvLLA', 'cxKKKA',
                                       'cccccc', 'cccccc', 'cccccc', 'cccccc', w=11),
                             back=fill('C', 11, 12), top='C')
        paint['dress'] = Spec(bands=['x', 'c', 'C', 'Y', 'C', 'u', 'T'],
                              front=sym('xcxaaaa', 'cCaAAaA', 'CCaAaUA', 'cYaAUgU', 'CCaAaUA', 'ccauuuu', 'TgTTgTT', w=13),
                              top='C', bottom='c')
        paint['arm'] = Spec(bands=['Y', 'C', 'c', 'g', 'c', 'C', 'K', 'g', 'U', 'S', 's', 's'], bottom='S')
        paint['belt'] = Spec(bands=['L', 'K'], front=sym('vLgUgw', 'KKKUgV', w=11), top='L')
    paint['body'].back = sym('LLCCCT', 'KvLccC', 'cKvLCC', 'CCKvLC', 'YCCKgL', 'cCKvLK',
                             'CKvLCC', 'KvLccc', 'KKKKKK', 'KKKKKK', 'cCcCcC', 'CuTTTu', w=11)
    # The smith's overhanging leather hem and short, plated boots.
    paint['body'].front.append('cuTTTuTTTuc')
    paint['body'].back.append('c' * 11)
    paint['boot'] = Spec(bands=['L', 'K'], front=['MiMiM', 'NgggN'], top='M')
    if female:
        bell_hem(s, paint, 'dress', 4)
        arm_guards(s, paint, ['N', 'g', 'K', 'L', 'K'], 4, grow=2)
    else:
        add(s, Bone('apron', (0, 9.8, -3.4), [Box(-3.5, 0, -1, 7, 6, 1, 'apron')],
                    deg(-7, 0, 0), 'body'))
        paint['apron'] = Spec(bands=['K'], front=grid('vLLLLLv', 'LgKgKgL', 'LKvgvKL', 'LLKgKLL', 'KLLvLLK', 'VKKKKKV'))
    paint['leg'] = Spec(bands=['D', 'd', 'D', 'D', 'c', 'N', 'M', 'N', 'M', 'z'],
                        front=grid('ddddd', 'DDDdD', 'DDDDd', 'DDdDD', 'ddddd', 'NiiiN', 'NMgMN', 'NMMMN', 'MiiiM', 'zzzzz'))
    return s, paint, face


def goblin(sex):
    female = sex == 'female'
    s = humanoid((10, 9, 8), (7, 10, 4), (3, 13, 3), (3, 13, 3), reach=1.65, drop=1.1, stance=1.9)
    paint = {}
    face = Face(10, 9, eye=3, brow=2, mouth=6, eyes=GOBLIN_EYES, mouths=GOBLIN_MOUTHS, raw=('eyes', 'mouth'))
    paint['head'] = head_spec(blank_face(grid('ssssssssss', 'ssssssssss', 'ssssssssss', 'ssssssssss', 'sSssssssSs',
                                              'ssssssssss', 'sSssssssSs', 'ssssssssss', 'SssssssssS')),
                              10, 9, 8, side=[('S' + 's' * 7) for _ in range(9)], back='s', top='s')
    grooming(s, paint, face, 'goblin', female)
    for v in [(2, 2, 3, 12), (2, 2, 5, 25), (3, 2, 3, 10), (2, 1, 2, 10)]:
        n = len(s['groups']['nose'])
        group(s, 'nose', lambda v=v, n=n: nose(s, paint, n, v[0], v[1], v[2], face.eye + 1, v[3]))
    ear_choices(s, [lambda n: goblin_ears(s, paint, n, 6, 4, droop=-25, turn=-25),
                    lambda n: goblin_ears(s, paint, n, 8, 5, droop=-8),
                    lambda n: goblin_ears(s, paint, n, 6, 4, droop=32, turn=-10),
                    lambda n: goblin_ears(s, paint, n, 4, 3, droop=-24)])
    if female:
        skirt(s, 6, 6, 'rags', flare=1)
        paint['body'] = Spec(bands=['C'] * 10, back=fill('C', 7, 10), top='C',
                             front=grid('KLsssLK', 'LvLsLvL', 'CKvLvKC', 'CcKgKcC', 'cCCcCCc', 'CCcCcCC',
                                        'ccLLLcc', 'KKKKKKK', 'CCCCCCC', 'ccCcCcc'))
        paint['rags'] = Spec(bands=['C'] * 5 + ['c'],
                             front=grid('IJJJJJJJI', 'KggKKKKKK', 'CYCcCCYCC', 'cCcCCcCcC', 'CCcCYCCcC', 'ccTCcuTTc'),
                             back=sym('RRRRR', 'CCCCC', 'CCCCC', 'CcCCC', 'CCCCC', 'cCccC', w=9),
                             side=grid('RRRRRR', 'CCCCCC', 'CCcCCC', 'CCCCCC', 'CCCCCC', 'CcCccC'), top='C', bottom='c')
    else:
        belt(s, 7, 'rope')
        paint['rope'] = Spec(bands=['J', 'I'], front=grid('JJIggIJ', 'IIIUgII'), bottom='I')
        paint['body'] = Spec(bands=['L'] * 10,
                             front=grid('KsssssL', 'vLsSsLK', 'KvLSLvK', 'LKLsvLL', 'LvKgKvL', 'KKLvLKK', 'LKvLKLK',
                                        'KVVVVVK', 'DDDDDDD', 'ddDDddd'),
                             back=sym('LLLL', 'LLLL', 'LKLL', 'LLLL', 'LLLL', 'LLLK', 'LLLL', 'LLLL', 'DDDD', 'DDDD', w=7), top='L')
    paint['arm'] = arm_spec(13, sleeve='s', cuff='L', cuff_rows=2, hand_rows=3)
    # A cross-body pack with a brass snap, tied with a contrasting sash.
    arm_guards(s, paint, ['V', 'v', 'L', 'K'], 6, part='hide')
    paint['hide'].front = grid('KKKK', 'vLLv', 'KgKg', 'VKKV')
    paint['satchel'] = Spec(bands=['v', 'K', 'L', 'K'], front=grid('vLLv', 'KKKK', 'LggL', 'KLLK'), bottom='V')
    add(s, Bone('tasset', (2.3, 6 if female else 6.9, -2.6), [Box(-2, 0, -1.7, 4, 4, 2, 'satchel')],
                deg(-5, 0, -9), 'body'))
    paint['leg'] = Spec(bands=['D', 'd', 'D', 'D', 'K', 'v', 'S', 's', 'S', 's', 'L', 'K', 'S'], bottom='S')
    return s, paint, face


def gnome(sex):
    """Half the height of a person, a good part of it head: a bulb of a nose, ears like handles and hair standing up."""
    female = sex == 'female'
    s = humanoid((10, 9, 8), (8, 12, 5), (3, 11, 3), (4, 11, 4), reach=.5, drop=.5, stance=2.1)
    paint = {}
    face = Face(10, 9, eye=4, brow=2, mouth=7)
    paint['head'] = head_spec(bare_face(10, 9, 6, shade_row=False), 10, 9, 8)
    grooming(s, paint, face, 'gnome', female)
    for v in [(3, 2, 2, 0), (2, 2, 2, 0), (3, 2, 3, 0), (4, 2, 2, 0), (2, 2, 2, 0)]:
        n = len(s['groups']['nose'])
        group(s, 'nose', lambda v=v, n=n: nose(s, paint, n, v[0], v[1], v[2], face.eye + 1, v[3]))
    ear_choices(s, [lambda n: pointed_ears(s, paint, n, 4, 3, 24, 62, row=6),
                    lambda n: pointed_ears(s, paint, n, 3, 3, 10, 70, row=6),
                    lambda n: pointed_ears(s, paint, n, 6, 3, 30, 56, row=6),
                    lambda n: side_ears(s, paint, n, face.eye)])
    # Everyday clothes: a coat with odd buttons, or a pinafore, thick socks and the pointed cap everybody wears.
    belt(s, 8)
    paint['belt'] = Spec(bands=['L', 'K'], front=grid('vLgwwgLv', 'KKUggUKK'), top='L')
    if female:
        skirt(s, 9.6, 5, 'dress', flare=1)
        paint['body'] = Spec(bands=['T', 'C', 'C', 'c', 'C', 'C', 'c', 'C', 'L', 'K', 'c', 'c'],
                             front=grid('CTssssTC', 'CKTssTKC', 'cKATTAKc', 'CKAAAAKC', 'CKAggAKC', 'cKAAAAKc', 'CKaAAaKC', 'cKaaaaKc',
                                        'LLLLLLLL', 'KKKKKKKK', 'cccccccc', 'cccccccc'),
                             back=grid('CCTTTTCC', 'KCCCCCCK', 'CKCccCKC', 'CCKccKCC', 'cCCKKCCc', 'CCKccKCC', 'CKCCCCKC', 'KccccccK',
                                       'LLLLLLLL', 'KKKKKKKK', 'cccccccc', 'cccccccc'), top='C')
        paint['dress'] = Spec(bands=['c', 'C', 'C', 'u', 'T'], front=grid('ccAAAAAAcc', 'CYAAaAAAYC', 'CCAaAAaACC', 'uuAAAAAAuu', 'TTaaaaaaTT'),
                              top='C', bottom='c')
    else:
        skirt(s, 9.6, 3, 'coat', flare=1)
        paint['body'] = Spec(bands=['C', 'C', 'Y', 'C', 'C', 'c', 'C', 'c', 'L', 'K', 'c', 'c'],
                             front=grid('TTssssTT', 'CTTssTTC', 'CcTTTTcC', 'CCcgxCCC', 'YCCcxCCY', 'CCCgxcCC', 'CcCcxCcC', 'cCCgxCCc',
                                        'LLLLLLLL', 'KKKKKKKK', 'cccxxccc', 'cccxxccc'),
                             back=grid('TTTTTTTT', 'CCCccCCC', 'YCCccCCY', 'CCCccCCC', 'CLLccCCC', 'CLvccCCC', 'CCCccCCC', 'cCCccCCc',
                                       'LLLLLLLL', 'KKKKKKKK', 'cccccccc', 'cccccccc'), top='C')
        paint['coat'] = Spec(bands=['c', 'C', 'T'], front=grid('ccccxxcccc', 'CYCCxxCCYC', 'TuTTxxTTuT'), top='C', bottom='c')
    paint['arm'] = Spec(bands=['Y', 'C', 'C', 'c', 'C', 'C', 'u', 'T', 'S', 's', 's'], bottom='S')
    paint['leg'] = Spec(bands=['D', 'd', 'D', 'D', 'T', 'R', 'T', 'v', 'L', 'K', 'V'], bottom='V')
    boots(s, 4)
    paint['boot'] = Spec(bands=['v', 'K'], front=['vLLv', 'KggK'], top='L')
    # A rolled brim, then three pieces that fall over to one side.
    brim = cells(10, 2, lambda i, j: 'T' if j == 0 else 'u' if i % 2 else 'T')
    paint['felt_brim'] = Spec(bands=['T', 'u'], front=brim, back=brim, top='D', bottom='.')
    paint['felt_low'] = Spec(bands=['D', 'D', 'd'], top='D', bottom='d')
    paint['felt_mid'] = Spec(bands=['D', 'Z', 'D', 'd'], top='D', bottom='d')
    paint['felt_end'] = Spec(bands=['Z', 'D', 'd'], top='Z', bottom='d')
    paint['felt_bob'] = Spec(bands=['w', 'g'], top='w', bottom='U')
    add(s, Bone('felt_hat', (0, -9, 0), [Box(-5, -.9, -4, 10, 2, 8, 'felt_brim', 1.3), Box(-4, -3.6, -3, 8, 3, 6, 'felt_low', .45)],
                deg(-5, 0, 3), 'head'))
    add(s, Bone('felt_fold', (0, -3.6, .4), [Box(-2.5, -4, -2, 5, 4, 4, 'felt_mid', .3)], deg(-14, 0, 14), 'felt_hat'))
    add(s, Bone('felt_tip', (0, -3.8, .2), [Box(-1, -3, -1, 2, 3, 2, 'felt_end', .2), Box(-1, -5, -1, 2, 2, 2, 'felt_bob', -.2)],
                deg(-30, 0, 34), 'felt_fold'))
    return s, paint, face


def orc(sex):
    female = sex == 'female'
    s = humanoid((9, 9, 8), (11, 12, 6), (5 if not female else 4, 13, 5 if not female else 4),
                 (5, 11, 5), reach=1.7, drop=0.85, stance=2.85)
    paint = {}
    face = Face(9, 9, eye=4, brow=2, mouth=7, brows=NONE, mouths=NONE)
    paint['head'] = head_spec(grid('SSSSSSSSS', 'SSSSSSSSS', 'sssssssss', 'sssssssss', 'sssssssss', 'sssXsXsss',
                                   'sssssssss', 'sssssssss', 'sssssssss'),
                              9, 9, 8, side=[('S' * 8) if j < 3 else ('S' + 's' * 7) for j in range(9)], back='S', top='S')
    brow_ridge(s, 2)
    jaw(s, 7, 3, 2, 6)
    chin = s['bones'][-1]
    chin.rotation = deg(7, 0, 0)
    chin.boxes.append(Box(-2.5, 2.8, -1.5, 5, 1, 2, 'chin'))
    paint['chin'] = Spec(bands=['S'], front=['XSSSX'], bottom='X')
    tusks(s, 2.35, 3 if not female else 2, 8, 2.55)
    paint['brow'] = Spec(bands=['s', 'S'], front=grid('SsssssssS', 'bbXSSSXbb'), top='S', bottom='X')
    paint['jaw'] = Spec(bands=['s', 's', 'S'], front=grid('XkmmmkX', 'SsssssS', 'XSSSSSX'), top='s', bottom='S')
    paint['tusk'] = Spec(bands=['t', 'B', 'a'], top='t', bottom='a')
    grooming(s, paint, face, 'orc', female)
    nose_library(s, paint, face, [None, (3, 1, 1, 0), (2, 2, 2, -10)])
    ear_choices(s, [lambda n: pointed_ears(s, paint, n, 4, 2, 21, 54, row=4), None])
    if not female:
        pauldrons(s, sides=('left',), grow=2, height=4)
        s['bones'][-1].rotation = deg(0, 0, 12)
        add(s, Bone('spike', (1, -1.8, 0), [Box(-1, -2, -1, 2, 2, 2, 'spike'),
                                            Box(-0.5, -3.5, -0.5, 1, 2, 1, 'spike')],
                    deg(-10, 0, 19), 'pauldron_left'))
        paint['spike'] = Spec(bands=['t', 'B'], top='t', bottom='a')
        hide = grid('vLLvLLv', 'LBNLNBL', 'KKvLvKK', 'VKVVVKV')
        paint['pauldron'] = Spec(bands=['v', 'L', 'K', 'V'], front=hide, back=hide, side=hide, top='L', bottom='V')
        belt(s, 9)
        skirt(s, 11, 4, 'kilt', flare=1)
        paint['body'] = Spec(bands=['s'] * 12,
                             front=grid('SSSSSSSSKvL', 'SssssssKvLK', 'ssSsssKvLKs', 'sssssKwLKss', 'sSSSKvLKSSs',
                                        'sssKvLKssss', 'ssKvLKsSsss', 'sKvLKssssss', 'KvLKSSSSSSS', 'KKKKKKKKKKK',
                                        'KKKKKKKKKKK', 'SSSSSSSSSSS'),
                             back=grid('LvKSSSSSSSS', 'KLvKssssssS', 'sKLvKssSSss', 'ssKLvKsssss', 'sssKLvKSSss',
                                       'ssssKLvKsss', 'ssSssKLvKss', 'ssssssKLvKs', 'SSSSSSSKLvK', 'KKKKKKKKKKK',
                                       'KKKKKKKKKKK', 'SSSSSSSSSSS'), top='s')
    else:
        belt(s, 9)
        skirt(s, 11, 5, 'kilt', flare=1)
        paint['body'] = Spec(bands=['s', 'S', 'L', 'L', 'K', 'V', 's'],
                             front=sym('SvKsss', 'SKvKss', 'vLvLvB', 'KLvLBL', 'LLKBLK', 'VKVVVV', 'SSSSSS',
                                       'ssssss', 'sSssss', 'ssssss', 'ssssss', 'ssssss', w=11),
                             back=sym('sKLsss', 'ssKLss', 'LLLvLL', 'KKKKKK', 'vLLvLL', 'VVVVVV', *['ssssss'] * 6, w=11),
                             top='s')
    paint['belt'] = Spec(bands=['L', 'K'], front=sym('LvKVBB', 'KKVVBV', w=11), top='K', bottom='V')
    paint['arm'] = Spec(bands=['S', 's', 'X', 's', 's', 'S', 'K', 'v', 'L', 'V', 'S', 's', 's'], bottom='S')
    paint['arm'].side = sym('Sss', 'sss', 'Xss', 'sXs', 'ssX', 'SSS', 'KKK', 'vLv', 'LNL', 'VVV',
                            'SSS', 'sss', 'sSs', w=s['arm'][2])
    rows = 5 if female else 4
    paint['kilt'] = Spec(bands=['F'] * (rows - 1) + ['O'],
                         front=sym('OVLKKKL', 'FKLKVKv', 'OFLKVKL', 'OOFKVKK', 'VOVVVVO', w=13)[:rows],
                         back=sym('OFOFFOF', 'FOFFFOF', 'FFOFFFO', 'OFOOFOO', 'FOOOOFO', w=13)[:rows],
                         top='F', bottom='O')
    if female:
        pauldrons(s, sides=('right',), grow=2, height=4)
        paint['pauldron'] = Spec(bands=['L', 'K', 'B', 'V'], front=grid('vLLvLv', 'KKBBKK', 'LBKKBL', 'VVVVVV'))
        s['bones'][-1].rotation = deg(0, 0, -14)
    # Biceps are part of the civilian outfit so the shirt sleeves replace them on class models.
    arm_guards(s, paint, ['S', 's', 's', 's', 'S'], -0.15, grow=1, name='shoulder', part='biceps')
    paint['biceps'].side = sym('SSS', 'ssS', 'Sss', 'ssS', 'SSX', w=s['arm'][2] + 1)
    arm_guards(s, paint, ['V', 'v', 'L', 'K', 'V'], 5.5, part='hide')
    paint['hide'].front = sym('VVVV', 'vLvL', 'LBBL', 'KLLK', 'VVVV', w=s['arm'][0] + 1)
    paint['leg'] = Spec(bands=['s' if female else 'D'] * 5 + ['V', 'F', 'O', 'L', 'K', 'V'], bottom='V')
    return s, paint, face


def muzzle_spec(w, h, d):
    front = ['f' + 'k' * (w - 2) + 'f'] + ['f' * w] * (h - 2) + ['o' + 'm' * (w - 2) + 'o']
    top = ['F' + 'f' * (w - 2) + 'F'] * (d - 1) + ['f' + 'k' * (w - 2) + 'f']
    side = ['F' * (d - 1) + 'f'] + ['f' * d] * (h - 2) + ['o' * (d - 1) + 'm']
    return Spec(bands=['f'] * (h - 1) + ['o'], front=front, top=top, side=side, bottom='o')


def beastfolk(sex):
    female = sex == 'female'
    s = humanoid((8, 7, 7), (8, 12, 4), (4 if not female else 3, 12, 4), (4, 13, 4), reach=0.7, stance=2.2)
    paint = {}
    face = Face(8, 7, eye=3, brow=2, mouth=6, base='F', eyes=BEAST_EYES, brows=BEAST_BROWS, mouths=NONE)
    paint['head'] = Spec(front=grid('OFFFFFFO', 'FFOFFOFF', 'FFFffFFF', 'OOFffFOO', 'fffFFfff', 'ffffffff', 'offffffo'),
                         side=grid('OOFFFFF', 'FOOFFFF', 'FFOFFFF', 'FFFFOOO', 'OFFFOFf', 'FFOffff', 'FOoffff'),
                         back='F', top='F', bottom='f')
    # Splay the cream ruff out towards the cheekbones.
    for side, sign in SIDES:
        part = 'ruff_' + side
        front = grid('OF', 'Ff', 'ff', 'of')
        paint[part] = Spec(front=front if sign < 0 else [row[::-1] for row in front],
                           side=grid('OFF', 'FFf', 'off', 'ooo'), back=grid('FF', 'OF', 'ff', 'oo'), top='O', bottom='o')
        add(s, Bone(part, (sign * 3.4, -3.7, -2.15), [Box(-1, 0, -1.5, 2, 4, 3, part)],
                    deg(14, sign * -6, -sign * 23), 'head'))
    tail(s, 4, 5)
    paint['tail_end'] = Spec(bands=['f', 'o'], top='f', bottom='o')
    paint['tail'] = Spec(bands=['F', 'F', 'F'], top=fill('F', 3, 4), bottom=fill('f', 3, 4), side=fill('F', 4, 3))
    paint['tail_tip'] = Spec(bands=['F', 'f', 'f', 'o'], top=grid('FFFF', 'FOOF', 'fFFf', 'ffff', 'offo'),
                             bottom='o', side=grid('ofFOF', 'fffFF', 'ffFOO', 'offoo'), back=grid('offo', 'ffff', 'ffff', 'offo'))
    grooming(s, paint, face, 'beastfolk', female)
    paint['snout'] = Spec(bands=['k'], top='k', bottom='k')
    for w, h, d in [(4, 3, 3), (4, 2, 2), (4, 3, 4), (5, 3, 3), (3, 2, 3)]:
        n = len(s['groups']['nose'])
        part = 'n%d_muzzle' % n
        paint[part] = muzzle_spec(w, h, d)
        group(s, 'nose', lambda w=w, h=h, d=d, part=part: muzzle(s, w, h, d, 4, part))
    ear_choices(s, [lambda n, k=k: animal_ears(s, paint, n, k) for k in ('pointed', 'round', 'tall', 'floppy')])
    # Leather harness, contrasting cuffs and a raised clasp in the weave.
    if female:
        belt(s, 8, 'sash')
        skirt(s, 10, 6, 'wrap', flare=1)
        paint['body'] = Spec(bands=['F', 'F', 'C', 'C', 'C', 'c', 'F'],
                             front=grid('FFffffFF', 'FffffffF', 'vTTTTTTv', 'cCYCCYCc', 'CCcTTcCC', 'CCTjjTCC',
                                        'ccTggTcc', 'FffffffF', 'FFffffFF', 'FffffffF', 'FFFFFFFF', 'FFFFFFFF'),
                             back=sym('FFFF', 'FFFF', 'CCCC', 'CCCC', 'CCCC', 'CCCC', *['FFFF'] * 6, w=8), top='F')
        paint['sash'] = Spec(bands=['T', 'u'], front=sym('TTTj', 'uuuu', w=8), top='T')
        paint['wrap'] = Spec(bands=['c', 'C', 'C', 'C', 'c', 'T'],
                             front=grid('cccccccccc', 'CYCcCCLTCC', 'CCYCcCLTCY', 'YCCCcCLTCC', 'ccuuccuguc', 'TTTTTTTTTT'),
                             top='C', bottom='c')
    else:
        belt(s, 9)
        paint['body'] = Spec(bands=['F'] * 9 + ['D'] * 3,
                             front=grid('vLFffFLv', 'KLffffLK', 'KLffffLK', 'LvLffLvL', 'FKvggvKF', 'FFKjjKFF',
                                        'FFfggfFF', 'LFffffFL', 'KOoffoOK', 'DDDDDDDD', 'DDDDDDDD', 'DDDDDDDD'),
                             back=grid('vLFFFFLv', 'KvLFFLvK', 'LKvLLvKL', 'LLKggKLL', 'LLLKKLLL', 'LLvKKvLL',
                                       'LvKLLKvL', 'vKLLLLKv', 'KKKKKKKK', 'DDDDDDDD', 'DDDDDDDD', 'DDDDDDDD'), top='L')
        paint['belt'] = belt_spec(8, 4, buckle='M')
    paint['arm'] = Spec(bands=['F', 'O', 'F', 'F', 'O', 'F', 'F', 'K', 'v', 'K', 'O', 'O'], bottom='O')
    arm_guards(s, paint, ['K', 'v', 'L', 'V'], 6.1)
    if not female:
        add(s, Bone('cowl', (0, -0.2, 0), [Box(-5, 0, -3.5, 10, 3, 7, 'mane'),
                                            Box(-3, 2.6, -3.15, 6, 2, 2, 'bib')], parent='body'))
        paint['mane'] = Spec(bands=['F', 'f', 'o'], front=sym('FFfff', 'Ffoff', 'OofFo', w=10))
        paint['bib'] = Spec(bands=['f', 'o'], front=grid('ofFFfo', 'OoggoO'))
    trousers = ['F'] * 7 if female else ['D', 'D', 'D', 'd', 'D', 'd', 'F']
    paint['leg'] = Spec(bands=trousers + ['F', 'O', 'F', 'f', 'O', 'O'],
                        front=bands_grid(trousers, 4) + grid('FOOF', 'OFOF', 'FFFF', 'foof', 'OOOO', 'nOnO'), bottom='O')
    return s, paint, face


def giant(sex):
    female = sex == 'female'
    s = humanoid((8, 8, 8), (12, 12, 7), (5, 14, 5), (5, 12, 6), reach=0.7, stance=2.95)
    paint = {}
    face = Face(8, 8, eye=4, brow=3, mouth=6)
    paint['head'] = head_spec(bare_face(8, 8, 5), 8, 8, 8)
    grooming(s, paint, face, 'giant', female)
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
    for pad, (_, sign) in zip(s['bones'][-2:], SIDES):
        pad.rotation = deg(0, 0, 17 * sign)
        pad.pivot = (pad.pivot[0], -2.35, 0)
        pad.boxes.append(Box(-3.5, 1, -3.5, 7, 3, 7, 'pelt'))
    paint['pelt'] = Spec(bands=['F', 'O', 'K'], front=grid('FoFfFoF', 'OFoffFO', 'KOKOFOK'), bottom='O')
    arm_guards(s, paint, ['z', 'M', 'N', 'M', 'z'], 5.15, grow=2)
    paint['guard'].front = grid('NzNNNzN', 'iMMgMMi', 'NNgNgNN', 'MMMgMMM', 'zzNNNzz')
    if female:
        bell_hem(s, paint, 'dress', 4)
    paint['rune'] = Spec(bands=['L', 'K', 'L', 'K', 'L', 'K'], front=grid('vLNgNLv', 'LKvMvKL', 'KLgMgLK', 'LvMMMvL',
                                   'LKNMNKL', 'KLLMLLK', 'vLNMNLv', 'KLgggLK', 'VKKKKKV'), bottom='V')
    add(s, Bone('tasset', (0, 9.65 if female else 10.85, -4.25 if female else -3.8), [Box(-3.5, 0, -1, 7, 9, 1, 'rune')],
                deg(-6, 0, 0), 'body'))
    paint['fur_boot'] = Spec(bands=['F', 'O'], top='F')
    return s, paint, face


def troll(sex):
    """Hunched, with arms down to the knees, a great drooping nose, tusks and stones growing out of the back."""
    female = sex == 'female'
    s = humanoid((8, 8, 8), (12, 13, 7), (5, 17, 5), (5, 11, 6), reach=3.1, drop=2.6, stance=3.1)
    paint = {}
    face = Face(8, 8, eye=4, brow=3, mouth=6)
    paint['head'] = head_spec(bare_face(8, 8, 5), 8, 8, 8)
    grooming(s, paint, face, KIN['troll'], female)
    nose_library(s, paint, face, [(3, 3, 3, 14), (2, 4, 3, 20), (4, 2, 3, 6)])
    ear_choices(s, [lambda n: goblin_ears(s, paint, n, 5, 3), lambda n: goblin_ears(s, paint, n, 7, 4, droop=8)])
    jaw(s, 8, 3, 1, 6)
    paint['jaw'] = Spec(bands=['s', 'S', 'X'], front=grid('SmmmmmmS', 'sSSssSSs', 'XSSSSSSX'), top='s', bottom='X')
    tusks(s, 2.9, 3 if not female else 2, 7, 1.3)
    paint['tusk'] = Spec(bands=['t', 'B', 'a'], top='t', bottom='a')
    # Stones and moss down the bent back; they show through whatever the troll wears.
    for n, (x, y, w, h, d, turn) in enumerate(((-2.6, 1.6, 4, 4, 3, 17), (2.7, 2.9, 4, 3, 3, -14), (-.4, 6.1, 5, 4, 2, 5))):
        add(s, Bone('stone_%d' % n, (x, y, 3.1), [Box(-w / 2, -h / 2, 0, w, h, d, 'stone_%d' % n)], deg(-13, turn / 2, turn), 'body'))
        paint['stone_%d' % n] = Spec(bands=['Q', 'M'] + ['M', 'N', 'N'][:h - 2], top='Q', bottom='N',
                                     back=[('QqQMQ' if j == 0 else 'MqMNM' if j == 1 else 'NMMNM')[:w] for j in range(h)])
    belt(s, 10)
    skirt(s, 12, 4, 'kilt', flare=1)
    paint['belt'] = Spec(bands=['R', 'K'], front=sym('RKRtBt', 'KRKBtB', w=12), top='K', bottom='V')
    paint['kilt'] = Spec(bands=['F', 'F', 'O', 'O'], front=sym('FOFFLKL', 'OFFFKLK', 'FOFOLKK', 'O.O.KVK', w=14),
                         back=sym('FFOFFOF', 'OFFFOFF', 'FOOFOFO', '.O.OO.O', w=14), top='F', bottom='O')
    chest = ['SSssss', 'Ssssss', 'sSs;;s', 'ssSSSS', 'ss;;;;', 'sS;;;;', 'sSSSSS', 'ss;;;s', 'Sss;;;', 'KKKKKK', 'KKKKKK', 'SSSSSS', 'SSSSSS']
    if female:
        chest[1:6] = ['vLssss', 'KvLLLL', 'LLvLvL', 'KLLKLK', 'VKVVKV']
    paint['body'] = Spec(bands=['s'] * 13, front=sym(*chest, w=12),
                         back=sym('SSSssX', 'sSsssX', 'ssSssX', 'sssSsX', 'sssSsX', 'ssSssX', 'sSsssX', 'sssssX', 'ssssss',
                                  'KKKKKK', 'KKKKKK', 'SSSSSS', 'SSSSSS', w=12), top='s')
    paint['arm'] = Spec(bands=['S', 's', 's', 's', 'S', 's', 's', 'X', 's', 's', 's', 'R', 'K', 'R', 's', 's', 'S'], bottom='S')
    paint['leg'] = Spec(bands=['s', 's', 's', 'S', 's', 's', 'S', 's', 's', 's', 'S'], bottom='S')
    pauldrons(s, sides=('left',), grow=2, height=4)
    paint['pauldron'] = Spec(bands=['t', 'B', 'L', 'V'], top='B', bottom='V', front=grid('tBtBtBt', 'BaBaBaB', 'LKvLvKL', 'V.V.V.V'))
    s['bones'][-1].rotation = deg(0, 0, 10)
    arm_guards(s, paint, ['K', 'R', 'K', 'V'], 9.2, part='hide')
    return s, paint, face


def undead(sex):
    """A corpse that got up again: a skull under tight skin, bare ribs, thin limbs and what is left of a shroud."""
    female = sex == 'female'
    s = humanoid((8, 8, 8), (8, 12, 4), (3, 12, 3), (3, 12, 3), reach=0.8, drop=0.5, stance=2.0)
    paint = {}
    face = Face(8, 8, eye=4, brow=3, mouth=6)
    paint['head'] = head_spec(bare_face(8, 8, 5), 8, 8, 8)
    grooming(s, paint, face, KIN['undead'], female)
    nose_library(s, paint, face, [None, (1, 1, 1, 0), (2, 1, 1, 0)])
    ear_choices(s, [None, lambda n: side_ears(s, paint, n, face.eye - 1),
                    lambda n: side_ears(s, paint, n, face.eye - 1, 'pointed')])
    # A loose jawbone with its teeth bare, hanging a little open.
    add(s, Bone('jaw', (0, -1.6, -4), [detailed_box(-2.6, 0, -.55, 5, 2, 2, 'jaw', 3)], deg(7, 0, 0), 'head'))
    paint['jaw'] = Spec(bands=['B', '#', 'S', 'S', 'X'], top='k', bottom='X',
                        front=['ktktktkt', 'tBtBtBtB', '#BB##BB#', 'S#BBBB#S', 'XS####SX'])
    # Ribs standing out from the hollow chest. They show through whatever is thrown over them.
    rib = ['kBkBBkBk', 'BBBttBBB', 'k#kBBk#k', 'BBBttBBB', 'k#kBBk#k', '.BB##BB.', '.kkBBkk.']
    shroud = ['CcCSSCcC', 'cCkkkkCc'] if female else ['CcSSSSSS', 'CCcSkkkS']
    paint['body'] = Spec(bands=['S', 's', 'S', 's', 's', 'S', 'X', 'X', 'C', 'c', 'C', 'c'],
                         front=grid(*shroud, *[row.replace('.', 'X') for row in rib], 'cCCcCCcC', 'CcCCcCCc', 'cxCcCcxc'),
                         back=grid('CCcCCcCC', 'cCCBBCCc', 'CcSttScC', 'XBBBBBBX', 'CXSttSXc', 'XBBBBBBX', 'XSSttSSX',
                                   'XXS##SXX', 'XXXBBXXX', 'cCCcCCcC', 'CcCCcCCc', 'cxCcCcxc'), top='S', bottom='x')
    belt(s, 9, 'rope')
    paint['rope'] = Spec(bands=['R', 'K'], front=grid('RRKRRKRR', 'KRKKRRKK'), bottom='K')
    skirt(s, 11, 7 if female else 5, 'rags', flare=1)
    ragged = sym('CCcCc', 'cCCcC', 'CcCCc', 'cxCcC', 'C.cxC', w=10)
    if female:
        ragged = sym('CCcCc', 'cCCcC', 'CcCCc', 'cxCcC', 'CCcxC', 'c.CcC', '..x.c', w=10)
    paint['rags'] = Spec(front=ragged, back=ragged, side=[row[:6] for row in ragged], bands=['C'], top='C', bottom='.')
    # One shoulder wrapped in the rest of the shroud, with a rusted buckle.
    add(s, Bone('cowl', (0, 0, 0), [Box(-4.5, -.7, -2.8, 9, 3, 6, 'cowl')], deg(0, 0, 4), 'body'))
    paint['cowl'] = Spec(bands=['D', 'd', 'x'], top='D', bottom='d',
                         front=grid('DdDDdDDdD', 'dDDggDdDd', '.d.xDdx.d'), back=grid('DdDDdDDdD', 'dDdDDdDDd', 'xd.dDxd.x'),
                         side=grid('DdDDdD', 'dDDdDd', 'x.dDx.'))
    add(s, Bone('cape', (0, 0, 2.3), [Box(-4, 0, 0, 8, 15, 1, 'cape')], deg(8, 0, 3), 'body'))
    tatters = ['dDDdDDDd', 'DDdDDdDD', 'DDDDdDDd'] * 4 + ['DD.dDDxD', 'xD..D.dD', '.x..x..x']
    paint['cape'] = Spec(back=tatters, front=tatters, bands=['.'], top='D', bottom='.')
    paint['arm'] = Spec(bands=['S', 's', 'S', 's', 'X', 'B', 'B', '#', 'B', 'S', 's', 'X'],
                        front=grid('SsS', 'sSs', 'SsS', 'sSX', 'XSX', 'kBk', '#BB', 'kB#', 'BtB', 'SsS', 'sSs', 'nXn'), bottom='X')
    paint['leg'] = Spec(bands=['D', 'd', 'D', 'd', 'x', 'S', 'B', '#', 'B', 'S', 's', 'X'],
                        bottom='X')
    arm_guards(s, paint, ['c', 'C', 'c', 'x'], 0.2, name='shoulder', part='sleeve')
    paint['sleeve'].bands = ['C', 'c', 'C', 'x']
    return s, paint, face


def undead_features(s, paint, female):
    """Sunken sockets, a nose that is only a hole and cheeks drawn over the bone, on the finished portrait."""
    head = paint['head']
    head.front = overlay(head.front, sym('        ', '  S:    ', ' S:     ', '        ', '  SXX   ', ' SXkkkX ', ' XkkkkkX',
                                         ' XkkkkkX', ' SXkkkXS', '  SXXXSk', '   SS  k', ' XX   Xk', ' XkX   S', '  XX  tt', '      tt',
                                         ' X      ', w=16))
    side = list(head.side)
    head.side = overlay(side, ['SXXXX', ' SXkX', '  SXS'], 7, 11)


def rat_ears(s, paint, n, size, turn):
    """Round, thin ears standing up from the sides of the head."""
    hw, hh, hd = s['head']
    part = 'e%d_ear' % n
    edge, inner = 'O' + 'F' * size + 'O', 'F' + '&' * size + 'F'
    front = [edge.replace('O', '.')] + ['F' + '&' * size + 'F'] * 2 + ['F' + '%' * size + 'F'] * (size - 3) + [inner, edge]
    paint[part] = Spec(front=front, back=[row.replace('&', 'O').replace('%', 'F') for row in front], bands=['O'] * (size + 2),
                       top='F', bottom='O')
    for side, sign in SIDES:
        x = -size / 2 + sign * size * .3
        add(s, Bone('ear_' + side, (sign * (hw / 2 - .6), -hh + 1.1, .6),
                    [detailed_box(x, -size + .4, -.4, size, size, 1, part, 2)], deg(-8, -sign * turn, sign * 27), 'head'))


def ratman(sex):
    """Hunched and quick: a long whiskered snout with chisel teeth, thin ears, a bare tail and a coat of patches."""
    female = sex == 'female'
    s = humanoid((8, 7, 7), (7, 12, 4), (3, 13, 3), (3, 13, 4), reach=2.4, drop=1.5, stance=2.0)
    paint = {}
    face = Face(8, 7, eye=3, brow=2, mouth=6, base='F', eyes=BEAST_EYES, brows=BEAST_BROWS, mouths=NONE)
    paint['head'] = Spec(front=['F' * 8] * 7, side=['F' * 7] * 7, back='F', top='F', bottom='f')
    grooming(s, paint, face, KIN['ratman'], female)
    for width, length, drop in ((4, 4, 16), (3, 5, 20), (5, 3, 10), (4, 5, 8)):
        n = len(s['groups']['nose'])
        group(s, 'nose', lambda width=width, length=length, drop=drop, n=n: rat_snout(s, paint, n, width, length, drop))
    ear_choices(s, [lambda n: rat_ears(s, paint, n, 5, 18), lambda n: rat_ears(s, paint, n, 4, 24),
                    lambda n: rat_ears(s, paint, n, 6, 12), lambda n: rat_ears(s, paint, n, 5, 40)])
    # The tail keeps the two hinges of the beastfolk, so it sways with the same movements.
    add(s, Bone('tail', (0, 10.6, 1.7), [Box(-1, -1, 0, 2, 2, 7, 'tail')], deg(-34, 16, 0), 'body'))
    add(s, Bone('brush', (0, 0, 6.6), [Box(-.5, -.5, 0, 1, 1, 8, 'tail_tip')], deg(38, 14, 0), 'tail'))
    rings = '&&&%&&&'
    paint['tail'] = Spec(top=[c * 2 for c in rings], bottom=[c * 2 for c in rings], side=[rings, rings[::-1]], front='F', back='S',
                         bands=['&', '%'])
    paint['tail_tip'] = Spec(top=list('&&%&&%&&'), bottom=list('%&%%&%%&'), side=['&&%&&%&&'], bands=['&'], front='&', back='%')
    belt(s, 8, 'rope')
    paint['rope'] = Spec(bands=['R', 'K'], front=grid('RKRgRKR', 'KRKUKRK'), bottom='K')
    # A coat of stolen cloth, sewn with big stitches.
    paint['body'] = Spec(bands=['C', 'c', 'C', 'D', 'd', 'C', 'c', 'C', 'K', 'C', 'c', 'x'],
                         front=grid('CcfffcC', 'cTfffTc', 'DdTfTCC', 'dDtTcCY', 'DdDTCcC', 'tctTLvL', 'CcCTvKL', 'cCcTLLK', 'KKKKKKK',
                                    'CcCxDdt', 'cCcxdDd', 'xCcxDdD'),
                         back=grid('CcCCcCC', 'cCCcCCc', 'CCDdDCC', 'cCtDdCc', 'CcDdtCC', 'CCdDdcC', 'cCtctCC', 'CcCCcCC', 'KKKKKKK',
                                   'cCCcCCc', 'CcDDcCC', 'xCddCxc'), top='c', bottom='x')
    skirt(s, 11, 7 if female else 4, 'rags', flare=1)
    long_ = ['CcCxDdtDd', 'cCcxdDdDd', 'CcCxtcCcC', 'cCcxCcCcC', 'CxCcCcxCc', 'c.CxcC.cx', 'x..x.c..x']
    paint['rags'] = Spec(front=long_ if female else long_[:2] + long_[5:], back=long_ if female else long_[:2] + long_[5:],
                         bands=['C', 'c', 'x', '.'] if not female else ['C', 'c', 'C', 'c', 'C', 'x', '.'], top='C', bottom='.')
    # A lowered hood and a satchel with whatever was lying about.
    add(s, Bone('cowl', (0, -.3, 0), [Box(-4.5, -.4, -3, 9, 3, 6, 'cowl')], deg(5, 0, 0), 'body'))
    paint['cowl'] = Spec(bands=['Q', 'q', 'q'], front=grid('QqQQqQQqQ', 'qQQqgqQQq', '.qq.q.qq.'), top='Q', bottom='q')
    paint['satchel'] = Spec(bands=['v', 'K', 'L', 'K'], front=grid('vLLv', 'KggK', 'LKKL', 'KLLK'), bottom='V')
    add(s, Bone('tasset', (-2.6, 8.6, -2.5), [Box(-2, 0, -1.7, 4, 4, 2, 'satchel')], deg(-6, 0, 8), 'body'))
    paint['arm'] = Spec(bands=['C', 'c', 'C', 'C', 'x', 'F', 'O', 'F', 'R', 'K', 'R', '&', '%'], bottom='%')
    paint['leg'] = Spec(bands=['D', 'd', 'D', 'd', 'D', 'x', 'F', 'O', 'F', 'R', 'K', '&', '%'], bottom='%')
    arm_guards(s, paint, ['K', 'v', 'K'], 8.6, part='hide')
    return s, paint, face


def rat_snout(s, paint, n, width, length, pitch):
    """A snout in two steps that ends in a pink nose, with the chisel teeth under it and whiskers to the sides."""
    hw, hh, hd = s['head']
    p = 'n%d_' % n
    paint[p + 'snout'] = Spec(bands=['F', 'f', 'o'], top=['F' * (width + 2)] * 6, bottom='o',
                              front=['F' * (width + 2), 'fkfkfkfk'[:width + 2], 'f' * (width + 2), 'fmmmmmmmm'[:width + 1] + 'f', 'o' * (width + 2)],
                              side=['FFFFFF', 'fFfFFf', 'fkfkff', 'fffmmm', 'oooooo'])
    paint[p + 'tip'] = Spec(bands=['f', 'o'], front=['&&&', '%8%', 'ott'], top=['&&&'] * 2 + ['FfF'] * 3, bottom='o')
    paint[p + 'teeth'] = Spec(bands=['t', 'B'], front=['t8t', 'tBt', 'BkB'], top='t', bottom='B')
    paint[p + 'whisker'] = Spec(bands=['f'], top='f', bottom='o')
    first = length - 1.6
    add(s, Bone('snout', (0, -hh + 3.6, -hd / 2 + .3), [
        detailed_box(-width / 2, 0, -first, width, 3, 4, p + 'snout', 2),
        Box(-1.5, .25, -length - .2, 3, 3, 5, p + 'tip', -.45)], deg(pitch, 0, 0), 'head'))
    add(s, Bone('teeth', (0, 1.55, -length + .55), [Box(-1.5, 0, -.5, 3, 3, 1, p + 'teeth', -.4)], parent='snout'))
    for side, sign in SIDES:
        for name, y, tilt in (('whisker_', 1.2, -13), ('bristle_', 1.7, 12)):
            add(s, Bone(name + side, (sign * width * .4, y, -length + 1.6), [Box(0 if sign > 0 else -4, -.5, -.5, 4, 1, 1, p + 'whisker', -.42)],
                        deg(0, -sign * 28, sign * tilt), 'snout'))


def frill(s, paint, n, kind):
    """What a lizard has where others have ears: folded fins, backswept horns or a collar of skin."""
    hw, hh, hd = s['head']
    p = 'e%d_' % n
    if kind == 'fins':
        paint[p + 'fin'] = Spec(side=['..-.F', '.-p-F', '-p-pF', '.-p-F', '..-pF', '...-F'], front='.', back='.', top='.', bottom='.')
        for side, sign in SIDES:
            add(s, Bone('ear_' + side, (sign * hw / 2, -hh * .58, 1.2), [Box(0 if sign > 0 else -1, -3.4, -.5, 1, 6, 5, p + 'fin', -.2)],
                        deg(14, sign * 34, 0), 'head'))
    elif kind == 'horns':
        paint[p + 'horn'] = Spec(bands=['^', '~'], top='^', bottom='~')
        paint[p + 'point'] = Spec(bands=['B'], top='B', bottom='#')
        for side, sign in SIDES:
            add(s, Bone('ear_' + side, (sign * (hw / 2 - 1.1), -hh + .8, 2.2),
                        [Box(-1, -1, 0, 2, 2, 3, p + 'horn'), Box(-.5, -.8, 3, 1, 1, 3, p + 'point')], deg(21, sign * 15, 0), 'head'))
    elif kind == 'collar':
        paint[p + 'collar'] = Spec(front=['...FpppF...', '.Fp-p-p-pF.', 'Fp-p-p-p-pF', 'p-p-p-p-p-p', 'Fp-p-p-p-pF', 'p-p-p-p-p-p', '.Fp-p-p-pF.', '..Fp...pF..'],
                                   bands=['F'], top='.', bottom='.')
        paint[p + 'collar'].back = paint[p + 'collar'].front
        add(s, Bone('ear_collar', (0, -hh * .5, 2.6), [Box(-5.5, -4.6, 0, 11, 8, 0, p + 'collar')], deg(-12, 0, 0), 'head'))


def lizard_snout(s, paint, n, width, height, length):
    """A flat, wide snout with nostrils on top and a row of teeth along the closed jaw."""
    hw, hh, hd = s['head']
    p = 'n%d_' % n
    w, d = width + 2, length + 2
    paint[p + 'snout'] = Spec(bands=['F'] * height + ['F', 'O'], bottom='o', back='F',
                              top=[('FO' + 'F' * (w - 4) + 'OF')] + ['F' * w] * (d - 3) + ['Fk' + 'F' * (w - 4) + 'kF', 'O' * w],
                              front=['F' * w, 'Fk' + 'F' * (w - 4) + 'kF'] + ['F' * w] * (height - 1) + ['O' * w],
                              side=['F' * d] * (height + 1) + ['O' * d])
    paint[p + 'jaw'] = Spec(front=['tftftftft'[:w], 'o' * w, 'o' * w], side=['tftftftftf'[:d], 'f' * d, 'o' * d], bands=['f'], top='k', bottom='o')
    top = -hh + 6.9 - height - 1.5
    add(s, Bone('snout', (0, top, -hd / 2), [detailed_box(-width / 2, 0, -length, width, height, length, p + 'snout', 2),
                                          detailed_box(-width / 2 + .15, height - .05, -length + .25, width, 1, length, p + 'jaw', 2)],
                deg(5, 0, 0), 'head'))


def lizardman(sex):
    """Broad and scaled, with a flat snout, a back full of spines and a tail as thick as a leg."""
    female = sex == 'female'
    s = humanoid((8, 7, 7), (9, 12, 5) if not female else (8, 12, 4), (4, 13, 4), (4, 13, 4), reach=1.9, drop=.9, stance=2.4)
    paint = {}
    face = Face(8, 7, eye=3, brow=2, mouth=6, base='F', eyes=BEAST_EYES, brows=BEAST_BROWS, mouths=NONE)
    paint['head'] = Spec(front=['F' * 8] * 7, side=['F' * 7] * 7, back='F', top='F', bottom='f')
    grooming(s, paint, face, KIN['lizardman'], female)
    for size in ((6, 2, 4), (5, 2, 5), (6, 3, 3), (4, 2, 6)):
        n = len(s['groups']['nose'])
        group(s, 'nose', lambda size=size, n=n: lizard_snout(s, paint, n, *size))
    ear_choices(s, [lambda n: frill(s, paint, n, 'fins'), lambda n: frill(s, paint, n, 'horns'),
                    lambda n: frill(s, paint, n, 'collar'), None])
    bw, bh, bd = s['body']
    add(s, Bone('tail', (0, 9.6, bd / 2 - .6), [Box(-2, -2, 0, 4, 4, 6, 'tail'), Box(-.5, -3.4, 1, 1, 2, 5, 'spine_tail')], deg(-38, 8, 0), 'body'))
    add(s, Bone('brush', (0, 0, 5.6), [Box(-1.5, -1.5, 0, 3, 3, 5, 'tail_tip'), Box(-1, -1, 5, 2, 2, 5, 'tail_end')], deg(27, 12, 0), 'tail'))
    paint['tail'] = Spec(top=['FOOF', 'FFFF', 'OFFO', 'FFFF', 'FOOF', 'FFFF'], bottom=['ffff', 'oooo'] * 3, bands=['F', 'F', 'F', 'f'],
                         front='F', back='O')
    paint['tail_tip'] = Spec(top=['FOF', 'FFF', 'OFO', 'FFF', 'FOF'], bottom=['fff', 'ooo'] * 2 + ['fff'], bands=['F', 'F', 'f'], back='O')
    paint['tail_end'] = Spec(top=['FF', 'OO', 'FF', 'OO', 'OO'], bottom=['ff', 'oo', 'ff', 'oo', 'oo'], bands=['F', 'f'], back='O')
    paint['spine_tail'] = Spec(side=['p.p.p', '-p-p-'], bands=['p', '-'], top=['p', '.', 'p', '.', 'p'], bottom='-')
    for n, (y, h) in enumerate(((.6, 3), (3.6, 3), (6.6, 2))):
        add(s, Bone('spine_%d' % n, (0, y, bd / 2 - .3), [Box(-.5, 0, 0, 1, h, 2, 'spine_%d' % n)], deg(-24, 0, 0), 'body'))
        paint['spine_%d' % n] = Spec(side=['p-', 'p-', '.-'][:h], bands=['p', '-', '-'][:h], top='p', bottom='-')
    plates = ['ooOOoo', 'ffffff', 'oooooo']
    paint['body'] = Spec(bands=['F'] * 9 + ['K', 'K', 'F'],
                         front=[('FO' + (plates[1 + j % 2] * 2)[:bw - 4] + 'OF') for j in range(9)] + ['K' * bw, 'K' * bw, 'F' * bw],
                         back=[('F' * bw) if j % 3 else ('FO' * bw)[:bw] for j in range(9)] + ['K' * bw, 'K' * bw, 'F' * bw], top='F')
    if female:
        paint['body'].front[1:5] = ['FLvLLvLF', 'LKCCCCKL', 'vCYggYCv', 'LKCccCKL']
    belt(s, 9)
    paint['belt'] = belt_spec(bw, bd, buckle='t')
    skirt(s, 11, 6, 'wrap', flare=1)
    w = bw + 2
    paint['wrap'] = Spec(front=['T' * w, 'C' * w, 'CcC' + 'D' * (w - 6) + 'CcC', 'cCc' + 'D' * (w - 6) + 'cCc', 'x.C' + 'd' * (w - 6) + 'C.x', '..x' + 'T' * (w - 6) + 'x..'],
                         bands=['T', 'C', 'c', 'C', 'c', 'x'], top='C', bottom='.')
    # A collar of shells and teeth, a shoulder plate cut from a carapace.
    add(s, Bone('cowl', (0, 0, 0), [Box(-bw / 2, -.4, -bd / 2 - .4, bw, 3, bd + 1, 'collar')], parent='body'))
    paint['collar'] = Spec(bands=['L', 'T', '.'], front=[('vLKL' * 3)[:bw], ('tjTg' * 3)[:bw], ('t.B.' * 3)[:bw]], top='L', bottom='.')
    pauldrons(s, sides=('right',), grow=2, height=4)
    paint['pauldron'] = Spec(bands=['j', 'M', 'N', 'z'], front=grid('MiMMiM', 'NMMiMN', 'zNMMNz', '.zNNz.')[:4], top='M', bottom='N')
    s['bones'][-1].rotation = deg(0, 0, 11)
    paint['arm'] = Spec(bands=['F', 'O', 'F', 'F', 'O', 'F', 'F', 'R', 'K', 'R', 'F', 'F', 'O'], bottom='O')
    arm_guards(s, paint, ['K', 'L', 'v', 'K'], 6.4)
    paint['leg'] = Spec(bands=['F', 'F', 'O', 'F', 'F', 'O', 'F', 'F', 'O', 'F', 'F', 'F', 'O'], bottom='O')
    return s, paint, face


def beast_portrait(s, paint, race):
    """Rats and lizards share the head of the beastfolk; the markings of the coat are theirs."""
    if race == 'ratman':
        front = sym('OOFFFFFO', 'OFFFFFOO', 'FFFFFFFO', 'FFFOOOFF', 'FFOOOOOF', 'FOOkkkOF', 'FOOkkkOF', 'FFOOOOFf',
                    'FFFFFFff', 'FfFFFfff', 'fffFffff', 'ffffffff', 'offfffff', 'oofffFff', 'ooooffff', w=16)
    else:
        front = sym('OFFOFFOF', 'FOFFOFFO', 'FFOFFOFF', 'OOOOOOFF', 'FOOkkkOF', 'FOkkkkOF', 'FOkkkkOF', 'FFOOOOFF',
                    'OFFOFFOF', 'FOFFOFFF', 'ffOFFOFF', 'offfffff', 'ffffffff', 'offofffo', 'oooooooo', w=16)
    head = paint['head']
    head.front = front
    d = len(head.side[0])
    if race == 'lizardman':
        head.side = [('FFO' * 6)[j % 3:][:d] for j in range(10)] + ['f' * d, 'o' * d] * 2 + ['o' * d]
        head.top = [('OFF' * 6)[j % 3:][:16] for j in range(d)]
        head.back = [('FOF' * 6)[j % 3:][:16] for j in range(15)]


def horned(s, paint, n, kind):
    """The horns of a demon, chosen where other peoples choose their ears; the pointed ears come with them."""
    hw, hh, hd = s['head']
    pointed_ears(s, paint, n, 3, 2, 14, 30)
    p = 'e%d_' % n
    paint[p + 'root'] = Spec(bands=['*', '~', '*'], top='*', bottom='*')
    paint[p + 'mid'] = Spec(bands=['~', '^', '~', '*'], top='^', bottom='*')
    paint[p + 'end'] = Spec(bands=['^', '^', '~'], top='^', bottom='~')
    for side, sign in SIDES:
        x = sign * (hw / 2 - 1.1)
        if kind == 'bull':  # Out to the sides, then straight up.
            add(s, Bone('horn_' + side, (x, -hh + 1.2, -.6), [Box(-.5 if sign > 0 else -3.5, -1, -1, 4, 2, 2, p + 'root')], deg(0, 0, -sign * 18), 'head'))
            add(s, Bone('horn_mid_' + side, (sign * 3, .2, 0), [Box(-.75, -4, -.75, 2, 4, 2, p + 'mid', -.2)], deg(0, 0, sign * 14), 'horn_' + side))
            add(s, Bone('horn_end_' + side, (sign * .1, -3.7, 0), [Box(-.4, -3, -.4, 1, 3, 1, p + 'end')], deg(0, 0, -sign * 24), 'horn_mid_' + side))
        elif kind == 'swept':  # Back over the skull.
            add(s, Bone('horn_' + side, (x, -hh + .6, -1.6), [Box(-1, -3, -1, 2, 3, 2, p + 'root')], deg(-38, 0, sign * 14), 'head'))
            add(s, Bone('horn_mid_' + side, (0, -2.7, 0), [Box(-1, -4, -1, 2, 4, 2, p + 'mid', -.2)], deg(-37, 0, sign * 6), 'horn_' + side))
            add(s, Bone('horn_end_' + side, (0, -3.6, 0), [Box(-.5, -3, -.5, 1, 3, 1, p + 'end')], deg(31, 0, 0), 'horn_mid_' + side))
        elif kind == 'ram':  # Curled round the ears.
            add(s, Bone('horn_' + side, (x, -hh + 1.4, .4), [Box(-.6 if sign > 0 else -2.4, -1.5, -1.5, 3, 3, 3, p + 'root')], deg(0, 0, sign * 9), 'head'))
            add(s, Bone('horn_mid_' + side, (sign * 1.6, .2, 1.2), [Box(-1, -.8, -.5, 2, 4, 2, p + 'mid')], deg(12, 0, 0), 'horn_' + side))
            add(s, Bone('horn_end_' + side, (0, 3.2, .4), [Box(-.5, -1, -3.2, 1, 1, 3, p + 'end')], deg(-14, sign * 12, 0), 'horn_mid_' + side))
        else:  # One whole, one broken.
            whole = sign > 0
            add(s, Bone('horn_' + side, (x, -hh + .7, -2.2), [Box(-1, -3, -1, 2, 3, 2, p + 'root')], deg(16, 0, sign * 17), 'head'))
            if whole:
                add(s, Bone('horn_mid_' + side, (0, -2.8, 0), [Box(-.75, -4, -.75, 2, 4, 2, p + 'mid', -.25)], deg(-20, 0, -sign * 11), 'horn_' + side))
                add(s, Bone('horn_end_' + side, (.2, -3.6, .2), [Box(-.5, -3, -.5, 1, 3, 1, p + 'end')], deg(-16, 0, -sign * 7), 'horn_mid_' + side))


def demon(sex):
    """Tall and horned, on hooves, with embers glowing through the cracks of the hide."""
    female = sex == 'female'
    s = humanoid((8, 8, 8), (9, 12, 5) if not female else (8, 12, 4), (4 if not female else 3, 13, 4), (4, 12, 4), reach=.5, stance=2.35)
    paint = {}
    face = Face(8, 8, eye=4, brow=3, mouth=6)
    paint['head'] = head_spec(bare_face(8, 8, 5), 8, 8, 8)
    grooming(s, paint, face, KIN['demon'], female)
    nose_library(s, paint, face, [None, (1, 1, 1, 0), (2, 1, 1, 0), (2, 2, 1, -6)])
    ear_choices(s, [lambda n, k=k: horned(s, paint, n, k) for k in ('bull', 'swept', 'ram', 'broken')])
    bw, bh, bd = s['body']
    add(s, Bone('tail', (0, 10, bd / 2 - .5), [Box(-1, -1, 0, 2, 2, 7, 'tail')], deg(-42, -14, 0), 'body'))
    add(s, Bone('brush', (0, 0, 6.6), [Box(-.5, -.5, 0, 1, 1, 6, 'tail_tip'), Box(-2, -.5, 5.6, 4, 1, 3, 'spade'), Box(-1, -.5, 8.6, 2, 1, 2, 'spade_end')],
                deg(56, -10, 0), 'tail'))
    paint['tail'] = Spec(top=['sS', 'ss', 'Ss', 'ss', 'sS', 'ss', 'Ss'], bands=['s', 'S'], bottom='S')
    paint['tail_tip'] = Spec(bands=['S'], top='s', bottom='X')
    paint['spade'] = Spec(top=['.~~.', '*~~*', '****'], bottom=['.**.', '*~~*', '****'], bands=['*'])
    paint['spade_end'] = Spec(top=['~~', '**'], bottom=['**', '**'], bands=['*'])
    chest = ['SssssSsss', 'sSss+ssSs', 'ssS+p+Sss', 'sSSs+sSSs', 'ssss+ssss', 'sSs+p+sSs', 'ssSs+sSss', 'SssS+Ssss', 'KvLLgLLvK', 'KKKKUKKKK', 'DDdDDDdDD', 'dDDdDdDDd']
    if female:
        chest = ['sSssssSs', 'NMs++sMN', 'zMMppMMz', 'cNMMMMNc', 'xCNzzNCx', 'cCcppcCc', 'CcC++CcC', 'cCcppcCc', 'KvLggLvK', 'KKKUUKKK', 'DDdDDdDD', 'dDDddDDd']
    spine = ['sSsskssSs', 'ssSkpkSss', 'sssSkSsss', 'sSskpksSs', 'ssssksSss', 'Sssk+ksss', 'ssSsksSss', 'ssssksSss']
    paint['body'] = Spec(bands=['s'] * 8 + ['K', 'K', 'D', 'd'], front=chest,
                         back=[(row if not female else row[:4] + row[5:]) for row in spine] + ['K' * bw, 'K' * bw, 'D' * bw, 'd' * bw], top='s')
    belt(s, 8)
    paint['belt'] = belt_spec(bw, bd, buckle='g')
    skirt(s, 10, 9 if female else 7, 'warskirt', flare=1)
    w = bw + 2
    rows = 9 if female else 7
    mid = 'T' * (w - 8)
    plate = ['zNMz' + mid + 'zMNz', 'NMiN' + mid + 'NiMN', 'cNNc' + mid + 'cNNc'] + ['CcCx' + 'D' * (w - 8) + 'xCcC'] * (rows - 5) + \
            ['cC.x' + 'd' * (w - 8) + 'x.Cc', 'x..T' + 'T' * (w - 8) + 'T..x']
    paint['warskirt'] = Spec(front=plate, back=['c' * w] + ['CcCCcCCcCCc'[:w]] * (rows - 2) + ['x.CxC.xC.xC'[:w]], bands=['M', 'N', 'c'] + ['C'] * (rows - 4) + ['x'],
                             top='C', bottom='.')
    pauldrons(s, grow=2, height=4)
    for pad, (_, sign) in zip(s['bones'][-2:], SIDES):
        pad.rotation = deg(0, 0, -sign * 17)
    aw = s['arm'][0]
    paint['pauldron'] = Spec(bands=['i', 'M', 'N', 'z'], front=[('iMMMMi')[:aw + 2], ('MNpNMN')[:aw + 2], ('NzNNzN')[:aw + 2], ('z.zz.z')[:aw + 2]], top='M', bottom='z')
    for side, sign in SIDES:
        x = arm_centre(s, side) + sign * 1.6
        add(s, Bone('spike_' + side, (x, -3.6, 0), [Box(-.5, -3, -.5, 1, 3, 1, 'thorn')], deg(0, 0, sign * 24), side + '_arm'))
    paint['thorn'] = Spec(bands=['^', '~', '*'], top='^')
    paint['arm'] = Spec(bands=['s', 'S', 's', 's', 'S', 's', 's', 'S', 's', 's', 'S', 'X', 'k'],
                        front=[('sS+s' if j in (2, 5) else 's+ps' if j in (3, 4) else 'ssSs')[:aw] for j in range(11)] + ['XSXS'[:aw], 'nknk'[:aw]], bottom='k')
    arm_guards(s, paint, ['N', 'M', 'p', 'N', 'z'], 6.2)
    paint['leg'] = Spec(bands=['D', 'd', 'D', 'd', 'D', 'K', 'O', 'F', 'O', 'F', '*', '*'], bottom='k')
    return s, paint, face


def demon_features(s, paint, female):
    """Embers in the cracks of the brow and the cheeks, and two fangs over the lip."""
    paint['head'].front = overlay(paint['head'].front, sym(' X      ', '  X     ', '        ', '        ', '        ', '        ', '        ',
                                                           '        ', '        ', '        ', ' X      ', '  X     ', '        ', '        ', '        ', '        ', w=16))
    paint['fang'] = Spec(bands=['t', 't', 'B'], top='t', bottom='B')
    for side, sign in SIDES:
        add(s, Bone('fang_' + side, (sign * 1.55, -1.7, -4.05), [Box(-.5, -.1, -.4, 1, 2, 1, 'fang', -.18)], deg(6, 0, -sign * 5), 'head'))


BUILDERS = {
    'human': human,
    'elf': lambda sex: elf(sex),
    'dark_elf': lambda sex: elf(sex, dark=True),
    'dwarf': dwarf,
    'goblin': goblin,
    'orc': orc,
    'beastfolk': beastfolk,
    'giant': giant,
    'troll': troll,
    'gnome': gnome,
    'undead': undead,
    'ratman': ratman,
    'lizardman': lizardman,
    'demon': demon,
}
# A people that shares the hair, clothes and proportions of another.
KIN = {'troll': 'giant', 'undead': 'human', 'ratman': 'beastfolk', 'lizardman': 'beastfolk', 'demon': 'human'}

# =====================================================================================================================
# Palettes: two looks per race and sex. Keys not given fall back to DEFAULTS; colours are hex.

DEFAULTS = dict(wool='#973e35', sclera='#ecebe2', pupil='#141418', ink='#1b1512', tooth='#efe9d6', bone='#e7dfc4', gold='#e0b04a',
                metal='#9ba1a8', gem='#4fc3d9', rope='#b49a68', nail='#d9c8b0', paint='#7a2a22', apron='#e6dcc0',
                glow='#ff5a4a', mouth='#7a4038', fur='#8a6a4a', fur_light='#d9c3a0', cloak='#3a5a34',
                flesh='#c48c84', horn='#6b5a4c', ghost='#9ec4aa', toxin='#b0cc1c', rune='#5ce0ee', ember='#f87010',
                silver='#d2cfe6', turquoise='#28ceb0', wood='#8a5c34', stone='#827a72', pelt='#b08050')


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
        'male': [palette(pelt='#6e5f54', skin='#b88050', fur='#b4743e', fur_light='#ecd8b8', hair='#7a4a26', eye='#e0a020', cloth='#4a6a3a', cloth2='#5a4a36', trim='#c8a86a', leather='#5a3a22', ink='#1e1612', mouth='#5a3a2a'),
                 palette(skin='#8a8a8a', fur='#7a7a80', fur_light='#dcdcd4', hair='#4a4a4e', eye='#7ac8e8', cloth='#7a3a2a', cloth2='#4a4038', trim='#c8b890', leather='#3e3e42', ink='#161618', mouth='#4a3a3a')],
        'female': [palette(pelt='#6e5f54', skin='#c08a58', fur='#c27e44', fur_light='#f2e2c4', hair='#8a5228', eye='#e0a020', cloth='#3a6a6a', cloth2='#5a4a36', trim='#e0c88a', leather='#5a3a22', gem='#e05a5a', ink='#1e1612', blush='#e0a0a0', mouth='#5a3a2a'),
                   palette(skin='#9a9a9a', fur='#8e8e94', fur_light='#e8e8e0', hair='#5a5a60', eye='#9ad86a', cloth='#6a3a5a', cloth2='#4a4038', trim='#d8c8a0', leather='#3e3e42', gem='#6ab4f0', ink='#161618', blush='#d8a8b0', mouth='#4a3a3a')],
    },
    'giant': {
        'male': [palette(skin='#cfae8e', hair='#d4cfc4', eye='#3a6a9a', cloth='#5a6a7a', cloth2='#5a4e40', trim='#c8b07a', leather='#5a4030', fur='#ece6da', fur_light='#fbf8f0', metal='#a8aeb6'),
                 palette(skin='#ad9076', hair='#8a5a32', eye='#4a6a4a', cloth='#6a4a3a', cloth2='#4a4a3e', trim='#a8b4b8', leather='#4a3528', fur='#8a6a4a', fur_light='#c0a07a', metal='#b8a070')],
        'female': [palette(skin='#d8b898', hair='#e8e2d4', eye='#3a6a9a', cloth='#4a5a7a', cloth2='#4a4438', trim='#d8c08a', leather='#5a4030', fur='#ece6da', fur_light='#fbf8f0', gold='#d8c08a', gem='#5ab0e0'),
                   palette(skin='#b49880', hair='#9a6a3a', eye='#4a6a4a', cloth='#6a3a3a', cloth2='#4a4038', trim='#c8a85a', leather='#4a3528', fur='#8a6a4a', fur_light='#c0a07a', gold='#c8a85a', gem='#e06a4a')],
    },
    'gnome': {
        'male': [palette(skin='#e8b896', hair='#e8e4dc', eye='#3f8a8a', cloth='#a8452a', cloth2='#4a5a50', trim='#d8b46a', leather='#7a4a26', metal='#b8794a',
                         gold='#d9a441', gem='#7fe0d0', wool='#c9a24a')],
        'female': [palette(skin='#f0c8a8', hair='#d0702a', eye='#5a8a3a', cloth='#3f7a6a', cloth2='#5a4636', trim='#e8d090', leather='#7a4a26', metal='#b8794a',
                           gold='#d9a441', gem='#7fe0d0', wool='#c9a24a')],
    },
    'troll': {
        'male': [palette(skin='#6f8578', hair='#2e3a2c', eye='#e8b030', sclera='#d8cf9a', cloth='#4a4436', cloth2='#3a3428', trim='#8a7a52', leather='#54402c',
                         fur='#5c4c3a', fur_light='#8f8068', metal='#7d817a', cloak='#5c7a3c', mouth='#2c2a24')],
        'female': [palette(skin='#7d8f7c', hair='#4a3a2a', eye='#e8b030', sclera='#d8cf9a', cloth='#4a4436', cloth2='#3a3428', trim='#8a7a52', leather='#54402c',
                           fur='#5c4c3a', fur_light='#8f8068', metal='#7d817a', cloak='#5c7a3c', mouth='#2c2a24')],
    },
    'undead': {
        'male': [palette(skin='#8f9a86', hair='#4a4a44', eye='#58e0c8', sclera='#17150f', pupil='#0c0f0e', cloth='#3a3e44', cloth2='#2e2a30', trim='#7d7a68',
                         leather='#3a2e26', metal='#7a6a58', gold='#9a8a4a', bone='#cfc7a8', tooth='#ddd5b8', gem='#58e0c8', rope='#6e6450', fur='#4a4640', nail='#4a4238')],
        'female': [palette(skin='#a3a694', hair='#d8d4c4', eye='#58e0c8', sclera='#17150f', pupil='#0c0f0e', cloth='#3a3e44', cloth2='#2e2a30', trim='#7d7a68',
                           leather='#3a2e26', metal='#7a6a58', gold='#9a8a4a', bone='#cfc7a8', tooth='#ddd5b8', gem='#58e0c8', rope='#6e6450', fur='#4a4640', nail='#4a4238')],
    },
    'ratman': {
        'male': [palette(skin='#6a5646', fur='#6a5646', fur_light='#a89880', hair='#3a2e26', eye='#e83a2a', cloth='#54503a', cloth2='#3f4a36', trim='#8f9a3a', leather='#4a3826',
                         metal='#7f7a68', gold='#a08a3a', gem='#9adf3a', rope='#8a7850', cloak='#3a4a2e', flesh='#c98a82', ink='#161210', nail='#d8c8a8')],
        'female': [palette(skin='#8a8078', fur='#8a8078', fur_light='#c4bcb0', hair='#5a4a40', eye='#e8b030', cloth='#54503a', cloth2='#3f4a36', trim='#8f9a3a', leather='#4a3826',
                           metal='#7f7a68', gold='#a08a3a', gem='#9adf3a', rope='#8a7850', cloak='#3a4a2e', flesh='#d0958c', ink='#161210', nail='#d8c8a8')],
    },
    'lizardman': {
        'male': [palette(skin='#4f7a4a', fur='#4f7a4a', fur_light='#c8c890', hair='#2a3a2a', eye='#f0b020', cloth='#2a6a6a', cloth2='#5a4a32', trim='#d8b85a', leather='#5a4428',
                         metal='#5f8a86', gold='#d8b04a', gem='#3fd0c0', rope='#b8a060', cloak='#2a5a5a', horn='#4a4034', ink='#121810', nail='#e0d8b8')],
        'female': [palette(skin='#3f7a78', fur='#3f7a78', fur_light='#c8c890', hair='#2a3a2a', eye='#f0b020', cloth='#2a6a6a', cloth2='#5a4a32', trim='#d8b85a', leather='#5a4428',
                           metal='#5f8a86', gold='#d8b04a', gem='#3fd0c0', rope='#b8a060', cloak='#2a5a5a', horn='#4a4034', ink='#121810', nail='#e0d8b8')],
    },
    'demon': {
        'male': [palette(skin='#9a2f28', hair='#1a1214', eye='#ffb020', sclera='#1e0c0a', cloth='#2e2226', cloth2='#241c20', trim='#c86a24', leather='#33221e', metal='#4a444c',
                         gold='#d08a30', gem='#ff7a20', fur='#2a1c1c', fur_light='#4a3030', cloak='#3a1418', horn='#4a3c38', paint='#ff8a28', nail='#1e1614')],
        'female': [palette(skin='#b04a5a', hair='#efe4d8', eye='#ffb020', sclera='#1e0c0a', cloth='#2e2226', cloth2='#241c20', trim='#c86a24', leather='#33221e', metal='#4a444c',
                           gold='#d08a30', gem='#ff7a20', fur='#2a1c1c', fur_light='#4a3030', cloak='#3a1418', horn='#4a3c38', paint='#ff8a28', nail='#1e1614')],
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

# Presets only set existing appearance fields. Hair, skin, colours, ears and equipment are independent.
FACE_PRESETS = {
    'dwarf_female': {
        'serene': dict(eyes='clear', brows='light', nose='4', mouth='gentle', marks='flush'),
        'freckled': dict(eyes='almond', brows='soft', nose='3', mouth='rose', marks='sun_kissed'),
        'bold': dict(eyes='normal', brows='angled', nose='5', mouth='lips', marks='scar_cheek'),
        'joyful': dict(eyes='laughing', brows='none', nose='4', mouth='bright', marks='blush'),
        'elegant': dict(eyes='winged', brows='tapered', nose='3', mouth='berry', marks='mole'),
        'classic': dict(eyes='normal', brows='thick', nose='0', mouth='lips', marks='blush'),
    }
}


def face_presets(model):
    for name, features in FACE_PRESETS.get(model.key, {}).items():
        yield name, {kind: (model.names[kind] if kind in CATEGORIES else model.face.names(kind)).index(value)
                     for kind, value in features.items()}


# Each race's first look: colour swatch indices (skin, hair, eyes, cloth, cloth2, paint) and choices by name.
DEFAULT_LOOKS = {
    'human': {'male': dict(colours=(1, 0, 0, 0, 0, 0), style='short', beard='none', eyes='normal', brows='normal', mouth='normal'),
              'female': dict(colours=(0, 4, 1, 2, 2, 0), style='long', eyes='normal', brows='short', mouth='lips', marks='blush')},
    'elf': {'male': dict(colours=(0, 0, 0, 4, 3, 4), style='shoulder', brows='normal'),
            'female': dict(colours=(1, 1, 0, 7, 3, 4), style='long', brows='short', mouth='lips', marks='blush', accessory='circlet')},
    'dark_elf': {'male': dict(colours=(0, 0, 0, 8, 5, 3), style='ponytail', eyes='glow', marks='war_paint'),
                 'female': dict(colours=(1, 0, 0, 8, 5, 3), style='back_braid', eyes='glow', brows='short', mouth='lips')},
    'dwarf': {'male': dict(colours=(0, 0, 0, 9, 3, 0), style='short', beard='long', brows='thick'),
              'female': dict(colours=(1, 1, 1, 2, 4, 0), style='braids', beard='none',
                             **FACE_PRESETS['dwarf_female']['serene'])},
    'goblin': {'male': dict(colours=(0, 0, 0, 11, 3, 0), style='mohawk', mouth='grin'),
               'female': dict(colours=(1, 1, 0, 6, 3, 0), style='warrior_knot', mouth='grin', accessory='earrings')},
    'orc': {'male': dict(colours=(0, 0, 0, 6, 4, 0), style='mohawk', marks='war_paint'),
            'female': dict(colours=(1, 0, 0, 6, 4, 0), style='warrior_knot')},
    'beastfolk': {'male': dict(colours=(0, 0, 0, 4, 0, 0), style='bald'),
                  'female': dict(colours=(1, 1, 0, 3, 0, 0), style='short', accessory='earrings')},
    'giant': {'male': dict(colours=(0, 0, 0, 5, 6, 0), style='short', beard='long', brows='thick'),
              'female': dict(colours=(1, 1, 0, 0, 6, 0), style='braids', mouth='lips', marks='blush')},
    'gnome': {'male': dict(colours=(0, 0, 0, 0, 12, 0), style='short', beard='chops', brows='thick', mouth='smile', marks='blush'),
              'female': dict(colours=(1, 1, 1, 4, 0, 0), style='pigtails', brows='normal', mouth='smile', marks='blush')},
    'troll': {'male': dict(colours=(0, 0, 0, 6, 4, 0), style='mohawk', eyes='glow', brows='angry'),
              'female': dict(colours=(1, 1, 0, 6, 4, 0), style='dreads', eyes='glow', brows='angry')},
    'undead': {'male': dict(colours=(0, 0, 0, 12, 5, 8), style='crown', eyes='glow', brows='none', mouth='normal'),
               'female': dict(colours=(1, 1, 0, 12, 5, 8), style='long', eyes='glow', brows='none', mouth='normal')},
    'ratman': {'male': dict(colours=(0, 0, 0, 11, 7, 0), style='bald', eyes='glow'),
               'female': dict(colours=(1, 1, 1, 6, 7, 0), style='warrior_knot', eyes='glow', accessory='earrings')},
    'lizardman': {'male': dict(colours=(0, 0, 0, 3, 3, 7), style='bald', eyes='slit'),
                  'female': dict(colours=(2, 1, 1, 9, 3, 5), style='bald', eyes='slit', accessory='necklace')},
    'demon': {'male': dict(colours=(0, 0, 0, 18, 11, 7), style='short', beard='goatee', eyes='glow', brows='angry', mouth='fangs'),
              'female': dict(colours=(1, 1, 0, 18, 11, 7), style='long', eyes='glow', brows='angry', mouth='lips')},
}


def portrait_presets(race, sex):
    """Six portraits per model. Use named choices so saves and the individual edit controls stay independent."""
    def preset(eyes, brows, nose, mouth, marks):
        return dict(eyes=eyes, brows=brows, nose=str(nose), mouth=mouth, marks=marks)

    defaults = DEFAULT_LOOKS[race][sex]
    beast = KIN.get(race, race) == 'beastfolk'
    first = preset(defaults.get('eyes', 'normal'), defaults.get('brows', 'none' if race == 'orc' else 'normal'),
                   0, defaults.get('mouth', 'none' if beast or race == 'orc' else 'normal'),
                   defaults.get('marks', 'none'))
    if race == 'orc':
        variants = (preset('clear', 'none', 1, 'none', 'freckles'),
                    preset('narrow', 'none', 2, 'none', 'stripes'),
                    preset('laughing', 'none', 0, 'none', 'blush'),
                    preset('glow', 'none', 1, 'none', 'forehead'),
                    preset('dark', 'none', 2, 'none', 'scar_eye'))
    elif beast:
        variants = (preset('round', 'normal', 1, 'none', 'freckles'),
                    preset('fierce', 'angry', 2, 'none', 'war_paint'),
                    preset('laughing', 'none', 4 if race == 'beastfolk' else 1, 'none', 'blush'),
                    preset('glow', 'dark', 3, 'none', 'forehead'),
                    preset('slit', 'thick', 0, 'none', 'scar_eye'))
    elif race == 'goblin':
        variants = (preset('clear', 'light', 3, 'gentle', 'sun_kissed'),
                    preset('squint', 'angry', 1, 'fang', 'war_paint'),
                    preset('laughing', 'arched', 3, 'teeth', 'blush'),
                    preset('round', 'angled', 0, 'small', 'forehead'),
                    preset('dull', 'thick', 2, 'closed', 'scar_eye'))
    else:
        calm, brave, happy, mystic, scar = {
            'human': (3, 4, 1, 0, 5), 'elf': (1, 3, 0, 1, 2), 'dark_elf': (0, 2, 1, 0, 3),
            'dwarf': (4, 1, 0, 3, 2), 'giant': (1, 2, 0, 1, 3), 'troll': (1, 2, 0, 1, 2), 'gnome': (4, 3, 1, 2, 0),
            'undead': (1, 2, 0, 1, 2), 'demon': (1, 3, 0, 2, 1)
        }[race]
        female = sex == 'female'
        variants = (preset('clear', 'soft', calm, 'gentle', 'sun_kissed' if female else 'freckles'),
                    preset('narrow', 'angry', brave, 'frown', 'war_paint'),
                    preset('laughing', 'arched', happy, 'bright' if female else 'grin', 'blush'),
                    preset('winged' if female else 'glow', 'tapered', mystic, 'berry' if female else 'normal', 'forehead'),
                    preset('almond' if female else 'tired', 'angled', scar, 'wide', 'scar_eye'))
    return dict(zip(('signature', 'calm', 'defiant', 'joy', 'mystic', 'veteran'), (first,) + variants))


for _race in BUILDERS:
    for _sex in ('male', 'female'):
        _key = _race + '_' + _sex
        if _key not in FACE_PRESETS:
            FACE_PRESETS[_key] = portrait_presets(_race, _sex)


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


def custom_keys(race):
    keys = {k: v for k, v in CHANNELS.items() if k != 'fur_light'}
    if KIN.get(race, race) == 'beastfolk':  # Their fur is their skin.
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


def compose(model, base, mask, atlas, atlas_mask, look, coat=None):
    """What the game draws: the base with the chosen stamps on the face, then the chosen colours over the mask."""
    out, m = base.copy(), mask.copy()
    if coat:
        m.alpha_composite(coat)
    o, mm = out.load(), m.load()
    a, am = atlas.load(), atlas_mask.load()
    fu, fv, fw, fh = face_rect(model)
    for k, kind in enumerate(FACE_KINDS):
        n = look[kind] % model.face.count(kind)
        if kind in ('eyes', 'brows') and model.names['breed'][look.get('breed', 0)] == 'frog':
            continue  # Their eyes are on top of the head.
        for j in range(fh):
            for i in range(fw):
                texel = a[n * fw + i, k * fh + j]
                if texel[3]:
                    o[fu + i, fv + j] = texel
                    mm[fu + i, fv + j] = am[n * fw + i, k * fh + j]
    colours = channel_colours(look) | {channel: hexc(DEFAULTS[key]) for key, channel in FIXED.items()}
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


def pack_gaps(boxes, height, placed=()):
    """Try the holes under the skyline before doubling the texture. Each bit represents a used column. The boxes already
    {placed} stay where they are."""
    rows = [0] * height
    for box in placed:
        w, h = uv_size(box)
        for y in range(box.v, box.v + h):
            rows[y] |= ((1 << w) - 1) << box.u
    for box in boxes:
        w, h = uv_size(box)
        mask = (1 << w) - 1
        for y in range(height - h + 1):
            used = 0
            for row in rows[y:y + h]:
                used |= row
            x = 0
            while x + w <= TW:
                overlap = used & (mask << x)
                if not overlap:
                    break
                x = overlap.bit_length()
            if x + w <= TW:
                box.u, box.v = x, y
                for i in range(y, y + h):
                    rows[i] |= mask << x
                break
        else:
            return False
    return True


def pack(model):
    # Reuse a rectangle only for exact copies of a named part. Mirrored or differently
    # painted pieces have their own names. All shared faces use the same tint mask, too.
    slots = {}
    copies = []
    late = []
    for bone in sorted(model.bones, key=is_special):
        for box in bone.boxes:
            original = slots.setdefault((box.part, box_size(box)), box)
            if original is not box:
                copies.append((box, original))
            elif is_special(bone):
                late.append(box)
    order = lambda b: (-uv_size(b)[1], -uv_size(b)[0])
    boxes = sorted((b for b in slots.values() if b not in late), key=order)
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
        if ok or (th == 256 and pack_gaps(boxes, th)):
            # The special classes fill the holes; the texture only grows by what is missing.
            while not pack_gaps(sorted(late, key=order), th, boxes):
                th += 32
            for box, original in copies:
                box.u, box.v = original.u, original.v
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


def bbmodel(model, skins, look):
    bones = model.bones
    pivots = world_pivots(bones)
    elements, groups = [], {}
    hidden = model.hidden(look)  # Other choices start hidden; show them in the outliner.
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
    w('import java.util.List;')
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
    w('    /** The groups of bones, in the order of {@link #GROUPS}: hair style, beard, nose, ears, accessory, outfit, species. */')
    w('    public static final String[] CATEGORIES = %s;' % jstrings(CATEGORIES))
    w('    public static final int BALD_STYLE = %d;' % HAIR_STYLES.index('bald'))
    w('')
    w('    /** The face stamps, drawn in this order: marks, brows, eyes, mouth. */')
    w('    public static final String[] FACE_KINDS = %s;' % jstrings(FACE_KINDS))
    w('')
    w('    /** Starting points in the face tab. Only the individual choices are saved. */')
    w('    public record FacePreset(String name, int eyes, int brows, int nose, int mouth, int marks) {}')
    w('    public static final Map<String, List<FacePreset>> FACE_PRESETS = FacePresets.MAP;')
    w('')
    # A class of its own: Java limits how much one class can set up.
    w('    private static final class FacePresets {')
    w('        static final Map<String, List<FacePreset>> MAP = Map.ofEntries(')
    entries = []
    for model in models:
        items = ['new FacePreset("%s", %d, %d, %d, %d, %d)' %
                 (name, v['eyes'], v['brows'], v['nose'], v['mouth'], v['marks']) for name, v in face_presets(model)]
        if items:
            entries.append('            Map.entry("%s", List.of(\n                    %s))' %
                           (model.key, ',\n                    '.join(items)))
    w(',\n'.join(entries) + ');')
    w('    }')
    w('')
    w('    /** The clothes a figure may be asked to wear: the everyday ones first, then one per class. Not every model has')
    w('     * them all: {@link #NAMES} lists its own. */')
    w('    public static final String[] OUTFITS = %s;' % jstrings(('commoner',) + CLASSES + (ENGINEER,) + tuple(SPECIALS)))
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
    w('    public static final Map<String, String[][]> NAMES = Names.MAP;')
    w('')
    # A class of its own: Java limits how much one class can set up.
    w('    private static final class Names {')
    w('        static final Map<String, String[][]> MAP = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", new String[][]{%s})' % (
        m.key, ', '.join(jstrings(m.names[c]) for c in CATEGORIES) + ', ' + ', '.join(jstrings(m.face.names(k)) for k in FACE_KINDS))
        for m in models) + ');')
    w('    }')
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
    w('    public static final Map<String, String[]> OPTIONAL_PARTS = OptionalParts.MAP;')
    w('')
    # A class of its own: Java limits how much one class can set up.
    w('    private static final class OptionalParts {')
    w('        static final Map<String, String[]> MAP = Map.ofEntries(')
    w(',\n'.join('            Map.entry("%s", new String[]{%s})' % (
        m.key, ', '.join('"%s"' % bone_path(m, n) for c in CATEGORIES for names in m.groups[c] for n in names)) for m in models) + ');')
    w('    }')
    w('')
    w('    /** The species of the beastfolk, in the order they are saved, and which muzzles and ears of the model each may choose. */')
    w('    public static final String[] BREEDS = %s;' % jstrings(BREEDS))
    breeds = next(m for m in models if m.breeds).breeds
    w('    /** What the frogs choose instead of a hair style, among those of the model, and instead of a beard: how their skin is painted. */')
    w('    public static final int[] FROG_HEADS = {%s};' % ', '.join(str(n) for n in breeds['frog'][2]))
    w('    public static final String[] FROG_PATTERNS = %s;' % jstrings(FROG_PATTERNS))
    for at, name in enumerate(('NOSES', 'EARS')):
        assert all(m.breeds in ({}, breeds) for m in models)
        w('    public static final int[][] BREED_%s = {%s};' % (name, ', '.join('{%s}' % ', '.join(str(n) for n in breeds[b][at]) for b in BREEDS)))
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
    """Apply Minecraft's rotationZYX (x acts first on the point), then translate to the pivot."""
    x, y, z = point
    for pivot, (rx, ry, rz) in reversed(chain):
        x, y, z = rot((x, y, z), rx, ry, rz)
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


def render(model, skin, yaw, scale=9, pitch=-10, hidden=(), head_only=False, head_offset=-1):
    """The model seen from the front turned {yaw} degrees; screen x is model +x, screen y is model +y. {head_only}
    draws the head and what hangs from it, framed on the head."""
    links = chains(model.bones)
    root_of = roots(model.bones)
    tex = skin.load()
    if head_only:
        size_w = size_h = 28 * scale
    else:
        size_w, size_h = 34 * scale, 48 * scale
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
        centre_y = view((0, head_pivot[1] - model.boxes[1] / 2 + head_offset, 0))[1]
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
    kin = KIN.get(race, race)
    finish_portrait(s, paint, race, sex, face)
    s['elf_circlet'] = race in ('elf', 'dark_elf')
    s['face_eye'] = face.eye
    material = {'beastfolk': 'paw', 'goblin': 'bare', 'dwarf': 'plate', 'giant': 'fur', 'troll': 'bare',
                'undead': 'bare', 'ratman': 'paw', 'lizardman': 'paw', 'demon': 'hoof'}.get(race, 'hide')
    toe(s, paint, material, 'toe')
    tag_existing(s, 'outfit', EVERYDAY)
    if sex == 'female':
        s['fitted'] = FITTED_CUTS[kin]
    if race == 'gnome':
        engineer_outfit(s, paint)
    else:
        outfit_library(s, paint, kin)
        special_outfits(s, paint, race)
    articulate(s, paint, kin)
    share_clothing(s, paint)
    accessory_library(s, paint, face)
    model = Model('%s_%s' % (race, sex), s, paint, face)
    model.names = {
        'style': list(HAIR_STYLES) + (['frog_' + name for name in FROG_HEADS] if race == 'beastfolk' else []),
        'beard': s.get('beard_names', ['none']),
        'nose': [str(n) for n in range(model.count('nose'))],
        'ears': [str(n) for n in range(model.count('ears'))],
        'accessory': list(ACCESSORIES),
        'outfit': list(outfit_names(race)),
        'breed': list(BREEDS) if race == 'beastfolk' else ['none'],
    }
    names = [b.name for b in model.bones]
    assert len(names) == len(set(names)), (model.key, sorted(n for n in names if names.count(n) > 1))
    for category in CATEGORIES:
        assert len(model.names[category]) == model.count(category), (model.key, category)
    missing = {box.part for bone in model.bones for box in bone.boxes} - set(paint)
    assert not missing, (model.key, missing)
    model.breeds = s.get('breeds', {})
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
    for breed in list(model.breeds)[1:-1]:
        coat_mask(model, breed).save(os.path.join(TEXTURES, '%s_coat_%s.png' % (model.key, breed)))
    for pattern in FROG_PATTERNS if model.breeds else ():
        coat_mask(model, 'frog', pattern).save(os.path.join(TEXTURES, '%s_coat_frog_%s.png' % (model.key, pattern)))
    skin = compose(model, base, mask, atlas, atlas_mask, look)
    with open(os.path.join(ART, model.key + '.bbmodel'), 'w') as f:
        json.dump(bbmodel(model, [skin], look), f, indent=1)
    return model, look, (base, mask, atlas, atlas_mask)


def previews(race):
    """Every outfit (front and back, both sexes) and a sheet of heads with every choice of the head."""
    rows, heads = [], []
    for sex in ('male', 'female'):
        model, look, images = textures(race, sex)
        if race == 'gnome':
            look['outfit'] = 1  # Their everyday cap would hide the hair on the sheet of heads.
        front, back = [], []
        for n in range(model.count('outfit')):
            v = default_look(model, race, sex)
            if n:
                job = model.names['outfit'][n]
                dyes = APPEARANCE['races'][race].get('classes', {}).get(job, APPEARANCE['classes'][job])
                v['colours'].update(cloth=hexc(dyes[0]), cloth2=hexc(dyes[1]))
            v['outfit'] = n
            skin = compose(model, *images, v)
            hidden = model.hidden(v)
            front.append(render(model, skin, 30, scale=5, hidden=hidden))
            back.append(render(model, skin, 200, scale=5, hidden=hidden))
        rows += [front, back]
        for category in ('style', 'beard', 'nose', 'ears', 'accessory'):
            if category == 'beard' and model.count(category) == 1:
                continue
            if sex == 'female' and category != 'style' and race != 'dwarf':
                continue
            row = []
            # The other species have a sheet of their own.
            own = len(HAIR_STYLES) if category == 'style' else model.count(category)
            for n in model.breeds['fox'][category == 'ears'] if model.breeds and category in ('nose', 'ears') else range(own):
                v = dict(look, colours=dict(look['colours']))
                v[category] = n
                if category != 'style':
                    v['style'] = model.names['style'].index('short')
                else:
                    v['beard'] = 0
                if category in ('style', 'beard'):
                    v['accessory'] = 0
                skin = compose(model, *images, v)
                yaw = 60 if category == 'ears' else 15 if category == 'beard' else 35
                if category == 'style' and HAIR_STYLES[n] in ('long', 'ponytail', 'high_ponytail', 'back_braid',
                                                             'bun', 'dreads'):
                    yaw = 140
                # A long beard can extend twelve units below the chin.
                offset = 3 if category == 'beard' else 1 if category == 'style' else -1
                row.append(render(model, skin, yaw, scale=6, head_only=True, head_offset=offset,
                                  hidden=model.hidden(v)))
            heads.append(row)
        presets = [dict(look, **features) for _, features in face_presets(model)]
        if presets:
            heads.append([render(model, compose(model, *images, v), 0, scale=6, pitch=0, head_only=True,
                                 hidden=model.hidden(v)) for v in presets])
        if sex == 'male' or presets:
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
    if race == 'beastfolk':
        breed_previews()
    sheet(rows).save(os.path.join(ART, 'previews', race + '.png'))
    sheet(heads).save(os.path.join(ART, 'previews', race + '_heads.png'))
    return race


def breed_look(model, sex, breed, noses=0, ears=0):
    """The first look of a species of the beastfolk, as Looks and RaceTextures make it in the game."""
    look = default_look(model, 'beastfolk', sex)
    own = APPEARANCE['races']['beastfolk']['breeds'].get(breed, {})
    look['colours'].update({name: hexc(own[name][0]) for name in ('skin', 'hair') if name in own})
    look.update(breed=BREEDS.index(breed), nose=model.breeds[breed][0][noses], ears=model.breeds[breed][1][ears])
    if breed == 'frog':
        look.update(style=model.breeds[breed][2][0], beard=0)
    return look


def breed_previews():
    """A sheet with every species: its muzzles and ears, and the whole figure from the front and from behind, of both sexes."""
    rows = []
    for breed in BREEDS:
        row = []
        for sex in ('male', 'female'):
            model = build('beastfolk', sex)
            custom, first = custom_keys('beastfolk'), default_look(model, 'beastfolk', sex)
            colours = look_palette('beastfolk', sex, first)
            images = paint(model, colours, zlib.crc32(model.key.encode()) & 0xffff, custom) + face_atlas(model, colours, custom)
            coat = coat_mask(model, breed) if breed != 'fox' else None
            noses, ears = model.breeds[breed][:2]
            for n in range(max(len(noses), len(ears)) if sex == 'male' else 1):
                look = breed_look(model, sex, breed, n % len(noses), n % len(ears))
                row.append(render(model, compose(model, *images, look, coat), 35, scale=6, head_only=True, hidden=model.hidden(look)))
            look = breed_look(model, sex, breed)
            for yaw in (30, 200):
                row.append(render(model, compose(model, *images, look, coat), yaw, scale=5, hidden=model.hidden(look)))
        rows.append(row)
    for sex, yaw in (('male', 35), ('female', 200)):
        model, custom = build('beastfolk', sex), custom_keys('beastfolk')
        colours = look_palette('beastfolk', sex, default_look(model, 'beastfolk', sex))
        images = paint(model, colours, zlib.crc32(model.key.encode()) & 0xffff, custom) + face_atlas(model, colours, custom)
        row = []
        for n, (head, pattern) in enumerate(zip(model.breeds['frog'][2], FROG_PATTERNS)):
            look = dict(breed_look(model, sex, 'frog', n % 2, n % 3), style=head)
            own = APPEARANCE['races']['beastfolk']['breeds']['frog']
            look['colours'].update(skin=hexc(own['skin'][n]), hair=hexc(own['hair'][n]))
            row.append(render(model, compose(model, *images, look, coat_mask(model, 'frog', pattern)), yaw, scale=5, hidden=model.hidden(look)))
        rows.append(row)
    sheet(rows).save(os.path.join(ART, 'previews', 'beastfolk_breeds.png'))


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

