"""Low-poly models of the eight races, for villagers and players. One description per race and sex (boxes on the bones
of a humanoid: head, body, arms, legs, with extra pieces such as ears, beards, tusks, snouts or tails) gives:

  art/blockbench/<race>_<sex>.bbmodel      Blockbench project (Modded Entity, box UV), to open and edit in Blockbench
  art/blockbench/previews/<race>.png       front, three-quarter and side views of both sexes and their skins
  assets/medievalrpg/textures/entity/race/<race>_<sex>_<n>.png   two painted skins per race and sex (128x64)
  src/main/java/rpg/medievalrpg/client/model/RaceModelLayers.java   the same boxes as Minecraft layer definitions

Run from the project root: python3 tools/race_models.py
"""
import base64, io, json, math, os, random, uuid
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ART = os.path.join(ROOT, 'art', 'blockbench')
TEXTURES = os.path.join(ROOT, 'src/main/resources/assets/medievalrpg/textures/entity/race')
JAVA = os.path.join(ROOT, 'src/main/java/rpg/medievalrpg/client/model/RaceModelLayers.java')
TW, TH = 128, 64  # texture width and height

# ---------------------------------------------------------------------------------------------------------------------
# Model description. Coordinates are Minecraft model space (pixels, y down, the neck at y = neck, feet at y = 24).
# A bone has a pivot and boxes relative to it; a box has a material that the painter uses.


class Box:
    def __init__(self, x, y, z, w, h, d, material, face=None):
        self.x, self.y, self.z, self.w, self.h, self.d = x, y, z, w, h, d
        self.material, self.face = material, face
        self.u = self.v = 0


class Bone:
    def __init__(self, name, pivot, boxes, rotation=(0, 0, 0), parent=None):
        self.name, self.pivot, self.boxes, self.rotation, self.parent = name, pivot, boxes, rotation, parent


def humanoid(head, body, arm, leg, extras=(), arm_drop=2):
    """head, body, arm, leg: (w, h, d). Heights add up to 32 so a model fills the same 1.8 blocks a race is scaled
    from. extras: bones hung on the named parents."""
    hw, hh, hd = head
    bw, bh, bd = body
    aw, ah, ad = arm
    lw, lh, ld = leg
    neck = 24 - lh - bh
    assert hh + bh + lh == 32, (head, body, leg)
    bones = [
        Bone('head', (0, neck, 0), [Box(-hw / 2, -hh, -hd / 2, hw, hh, hd, 'head', face='front')]),
        Bone('hat', (0, neck, 0), []),
        Bone('body', (0, neck, 0), [Box(-bw / 2, 0, -bd / 2, bw, bh, bd, 'body')]),
        Bone('right_arm', (-bw / 2 - aw / 2, neck + arm_drop, 0), [Box(-aw / 2, -arm_drop, -ad / 2, aw, ah, ad, 'arm')]),
        Bone('left_arm', (bw / 2 + aw / 2, neck + arm_drop, 0), [Box(-aw / 2, -arm_drop, -ad / 2, aw, ah, ad, 'arm')]),
        Bone('right_leg', (-bw / 4 if bw >= 8 else -lw / 2, neck + bh, 0), [Box(-lw / 2, 0, -ld / 2, lw, lh, ld, 'leg')]),
        Bone('left_leg', (bw / 4 if bw >= 8 else lw / 2, neck + bh, 0), [Box(-lw / 2, 0, -ld / 2, lw, lh, ld, 'leg')]),
    ]
    for extra in extras:
        bones.append(extra(dict(neck=neck, head=head, body=body, arm=arm, leg=leg)))
    return bones


def piece(name, parent, offset, boxes, rotation=(0, 0, 0)):
    """A bone hung on {parent}, its pivot {offset} from the parent's pivot."""
    def make(size):
        return Bone(name, offset, boxes(size) if callable(boxes) else boxes, rotation, parent)
    return make


# Pieces shared by several races ------------------------------------------------------------------------------------

def ears(length, height, droop, name='ear'):
    """Pointed ears on both sides of the head, swept back and up."""
    def left(s):
        hw, hh, hd = s['head']
        return Bone(name + '_left', (hw / 2, -hh * 0.55, 0), [Box(0, -height / 2, -1, 1, height, length, 'skin')],
                    (math.radians(droop), math.radians(35), 0), 'head')
    def right(s):
        hw, hh, hd = s['head']
        return Bone(name + '_right', (-hw / 2, -hh * 0.55, 0), [Box(-1, -height / 2, -1, 1, height, length, 'skin')],
                    (math.radians(droop), math.radians(-35), 0), 'head')
    return [left, right]


def wide_ears(length, height):
    """Big goblin ears that stand out sideways."""
    def left(s):
        hw, hh, hd = s['head']
        return Bone('ear_left', (hw / 2, -hh * 0.5, 0), [Box(0, -height / 2, -1, length, height, 2, 'skin')],
                    (0, math.radians(-15), math.radians(-12)), 'head')
    def right(s):
        hw, hh, hd = s['head']
        return Bone('ear_right', (-hw / 2, -hh * 0.5, 0), [Box(-length, -height / 2, -1, length, height, 2, 'skin')],
                    (0, math.radians(15), math.radians(12)), 'head')
    return [left, right]


def nose(w, h, d, drop=0.45):
    def make(s):
        hw, hh, hd = s['head']
        return Bone('nose', (0, -hh * drop, -hd / 2), [Box(-w / 2, -h / 2, -d, w, h, d, 'skin')], parent='head')
    return make


def beard(w, h, d, material='hair'):
    def make(s):
        hw, hh, hd = s['head']
        return Bone('beard', (0, -hh * 0.3, -hd / 2), [Box(-w / 2, 0, -d + 0.5, w, h, d, material)],
                    (math.radians(-8), 0, 0), 'head')
    return make


def hair_back(w, h, d):
    def make(s):
        hw, hh, hd = s['head']
        return Bone('hair', (0, -hh, hd / 2), [Box(-w / 2, 0, -0.5, w, h, d, 'hair')], (math.radians(8), 0, 0), 'head')
    return make


def topknot(w, h, d):
    def make(s):
        hw, hh, hd = s['head']
        return Bone('topknot', (0, -hh, 1), [Box(-w / 2, -h, -d / 2, w, h, d, 'hair')], (math.radians(-15), 0, 0), 'head')
    return make


def tusks():
    def left(s):
        hw, hh, hd = s['head']
        return Bone('tusk_left', (hw / 2 - 2, -1.5, -hd / 2), [Box(-0.5, -3, -1, 1, 3, 1, 'bone')], parent='head')
    def right(s):
        hw, hh, hd = s['head']
        return Bone('tusk_right', (-hw / 2 + 2, -1.5, -hd / 2), [Box(-0.5, -3, -1, 1, 3, 1, 'bone')], parent='head')
    return [left, right]


def brow():
    def make(s):
        hw, hh, hd = s['head']
        return Bone('brow', (0, -hh * 0.62, -hd / 2), [Box(-hw / 2, -1, -1, hw, 1.5, 1, 'skin')], parent='head')
    return make


def snout(w, h, d):
    def make(s):
        hw, hh, hd = s['head']
        return Bone('snout', (0, -2, -hd / 2), [Box(-w / 2, -h, -d, w, h, d, 'snout')], parent='head')
    return make


def animal_ears():
    def left(s):
        hw, hh, hd = s['head']
        return Bone('ear_left', (hw / 2 - 1.5, -hh, 0), [Box(-1, -3, -0.5, 2, 3, 1, 'fur')], (0, 0, math.radians(15)), 'head')
    def right(s):
        hw, hh, hd = s['head']
        return Bone('ear_right', (-hw / 2 + 1.5, -hh, 0), [Box(-1, -3, -0.5, 2, 3, 1, 'fur')], (0, 0, math.radians(-15)), 'head')
    return [left, right]


def tail(length):
    def make(s):
        bw, bh, bd = s['body']
        return Bone('tail', (0, bh - 2, bd / 2), [Box(-1, -1, 0, 2, 2, length, 'fur')], (math.radians(-40), 0, 0), 'body')
    return make


def skirt(w, h, d):
    """A tunic's skirt below the belt, hung on the body."""
    def make(s):
        bw, bh, bd = s['body']
        return Bone('skirt', (0, bh, 0), [Box(-w / 2, -1, -d / 2, w, h, d, 'cloth')], parent='body')
    return make


def belt(material='leather'):
    def make(s):
        bw, bh, bd = s['body']
        return Bone('belt', (0, bh * 0.66, 0), [Box(-bw / 2 - 0.5, 0, -bd / 2 - 0.5, bw + 1, 1.5, bd + 1, material)], parent='body')
    return make


def pauldrons(material='metal'):
    def left(s):
        aw, ah, ad = s['arm']
        return Bone('pauldron_left', (0, -2, 0), [Box(-aw / 2 - 0.5, -1, -ad / 2 - 0.5, aw + 1, 3, ad + 1, material)], parent='left_arm')
    def right(s):
        aw, ah, ad = s['arm']
        return Bone('pauldron_right', (0, -2, 0), [Box(-aw / 2 - 0.5, -1, -ad / 2 - 0.5, aw + 1, 3, ad + 1, material)], parent='right_arm')
    return [left, right]


def cloak(w, h):
    def make(s):
        bw, bh, bd = s['body']
        return Bone('cloak', (0, 0, bd / 2), [Box(-w / 2, 0, 0, w, h, 1, 'cloak')], (math.radians(6), 0, 0), 'body')
    return make


def flat(*groups):
    out = []
    for group in groups:
        out.extend(group if isinstance(group, list) else [group])
    return out


RACES = {
    'human': {
        'male': lambda: humanoid((8, 8, 8), (8, 12, 4), (4, 12, 4), (4, 12, 4), flat(nose(2, 2, 1), belt())),
        'female': lambda: humanoid((8, 8, 8), (8, 12, 4), (3, 12, 4), (4, 12, 4),
                                   flat(hair_back(8, 10, 2), skirt(9, 6, 5), belt())),
    },
    'elf': {
        'male': lambda: humanoid((8, 8, 7), (7, 13, 3), (3, 13, 3), (3, 11, 3), flat(ears(5, 3, -20), belt(), cloak(7, 15))),
        'female': lambda: humanoid((8, 8, 7), (7, 13, 3), (3, 13, 3), (3, 11, 3),
                                   flat(ears(5, 3, -20), hair_back(8, 12, 2), skirt(8, 7, 4))),
    },
    'dark_elf': {
        'male': lambda: humanoid((8, 8, 7), (7, 13, 3), (3, 13, 3), (3, 11, 3),
                                 flat(ears(6, 3, -10), topknot(3, 4, 3), pauldrons('cloth'), belt())),
        'female': lambda: humanoid((8, 8, 7), (7, 13, 3), (3, 13, 3), (3, 11, 3),
                                   flat(ears(6, 3, -10), hair_back(8, 14, 2), skirt(8, 7, 4))),
    },
    'dwarf': {
        'male': lambda: humanoid((10, 10, 9), (11, 12, 6), (4, 11, 4), (4, 10, 5),
                                 flat(nose(3, 3, 2, 0.5), beard(8, 9, 2), belt(), pauldrons())),
        'female': lambda: humanoid((10, 10, 9), (11, 12, 6), (4, 11, 4), (4, 10, 5),
                                   flat(nose(2, 2, 1, 0.5), hair_back(10, 11, 2), skirt(12, 5, 7), belt())),
    },
    'goblin': {
        'male': lambda: humanoid((10, 9, 9), (7, 12, 4), (3, 13, 3), (3, 11, 3),
                                 flat(wide_ears(6, 4), nose(2, 4, 3, 0.4), belt('cloth'))),
        'female': lambda: humanoid((10, 9, 9), (7, 12, 4), (3, 13, 3), (3, 11, 3),
                                   flat(wide_ears(6, 4), nose(2, 3, 2, 0.4), topknot(3, 3, 3), skirt(8, 5, 5))),
    },
    'orc': {
        'male': lambda: humanoid((9, 9, 9), (10, 12, 6), (5, 13, 5), (5, 11, 5),
                                 flat(tusks(), brow(), pauldrons('leather'), belt())),
        'female': lambda: humanoid((9, 9, 9), (10, 12, 6), (4, 13, 5), (5, 11, 5),
                                   flat(tusks(), topknot(3, 4, 3), skirt(11, 5, 7), belt())),
    },
    'beastfolk': {
        'male': lambda: humanoid((8, 8, 8), (8, 12, 4), (4, 12, 4), (4, 12, 4),
                                 flat(snout(4, 3, 3), animal_ears(), tail(8), belt())),
        'female': lambda: humanoid((8, 8, 8), (8, 12, 4), (3, 12, 4), (4, 12, 4),
                                   flat(snout(4, 3, 3), animal_ears(), tail(8), skirt(9, 5, 5))),
    },
    'giant': {
        'male': lambda: humanoid((8, 8, 8), (12, 12, 7), (5, 14, 5), (5, 12, 6),
                                 flat(beard(7, 6, 2), belt(), cloak(12, 16), pauldrons('fur'))),
        'female': lambda: humanoid((8, 8, 8), (12, 12, 7), (5, 14, 5), (5, 12, 6),
                                   flat(hair_back(8, 12, 2), skirt(13, 6, 8), belt(), pauldrons('fur'))),
    },
}

# ---------------------------------------------------------------------------------------------------------------------
# Palettes: two skins per race and sex.

def hexc(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))

PALETTES = {
    'human': [dict(skin='#e0b494', hair='#5a3a22', cloth='#3f5f8a', cloth2='#c9b28a', leather='#6b4428', eye='#3a5f9a'),
              dict(skin='#a8754f', hair='#1f1712', cloth='#8a3a2f', cloth2='#d8c9a3', leather='#4e321d', eye='#3b2a1c')],
    'elf': [dict(skin='#f1d6be', hair='#e7cf7a', cloth='#3e7a46', cloth2='#cfe0b8', leather='#7a5a36', eye='#3f9a6a', cloak='#2d5a34'),
            dict(skin='#e9c9ae', hair='#b9773d', cloth='#3b5e8c', cloth2='#e3e0cc', leather='#6a4b2c', eye='#5a8acf', cloak='#2e4466')],
    'dark_elf': [dict(skin='#6d6580', hair='#eeeaf2', cloth='#2b2236', cloth2='#6a3a7a', leather='#2e2a33', eye='#d24a5a'),
                 dict(skin='#57506a', hair='#cfc8db', cloth='#1e2430', cloth2='#3a5a7a', leather='#25222b', eye='#e0b040')],
    'dwarf': [dict(skin='#d59a7c', hair='#9c3e1e', cloth='#6a2f24', cloth2='#a07a4a', leather='#5a3a22', eye='#2e4a6a', metal='#8a8f96'),
              dict(skin='#c08566', hair='#2b221c', cloth='#2f4a3a', cloth2='#8a6a3a', leather='#4a3020', eye='#4a3020', metal='#9a7a3a')],
    'goblin': [dict(skin='#7aa04a', hair='#2e2a1a', cloth='#6a5a3a', cloth2='#8a3a2a', leather='#4e3b24', eye='#e8d040'),
               dict(skin='#5e8a46', hair='#3a2a1a', cloth='#4a4a30', cloth2='#6a6a3a', leather='#3e2e1c', eye='#e86a30')],
    'orc': [dict(skin='#7d8a5a', hair='#151210', cloth='#5a3a28', cloth2='#8a2a22', leather='#3e2a1a', eye='#c83a2a', bone='#e8e0c0'),
            dict(skin='#6a7258', hair='#2a1f18', cloth='#4a4a52', cloth2='#6a5a3a', leather='#35261a', eye='#e0a030', bone='#ddd2b0')],
    'beastfolk': [dict(skin='#b8834e', fur='#9a6a3e', snout='#d8b48a', hair='#6a4426', cloth='#4a6a3a', cloth2='#c8a86a', leather='#5a3a22', eye='#d8a020'),
                  dict(skin='#8a8a8a', fur='#6e6e72', snout='#c8c8c0', hair='#4a4a4e', cloth='#7a3a2a', cloth2='#c8b890', leather='#3e3e42', eye='#7ac0e0')],
    'giant': [dict(skin='#c9a98a', hair='#c7c2b8', cloth='#5a6a7a', cloth2='#9a8a6a', leather='#5a4030', eye='#3a6a9a', fur='#e8e2d6', cloak='#5a4a3a'),
              dict(skin='#a88c74', hair='#7a5a3a', cloth='#6a4a3a', cloth2='#8a8a6a', leather='#4a3528', eye='#4a6a4a', fur='#8a6a4a', cloak='#3a4a3a')],
}


def material_color(material, palette, female):
    p = {k: hexc(v) for k, v in palette.items()}
    return {
        'head': p['skin'], 'skin': p['skin'], 'hair': p['hair'], 'cloth': p['cloth'], 'body': p['cloth'],
        'arm': p['cloth'], 'leg': p['cloth2'] if not female else p['cloth'], 'leather': p['leather'],
        'metal': p.get('metal', (140, 142, 150)), 'bone': p.get('bone', (232, 224, 196)), 'fur': p.get('fur', p['hair']),
        'snout': p.get('snout', p['skin']), 'cloak': p.get('cloak', p['cloth2']),
    }[material]


# ---------------------------------------------------------------------------------------------------------------------
# UV packing (box UV) and painting.

def box_size(box):
    return int(math.ceil(box.w)), int(math.ceil(box.h)), int(math.ceil(box.d))


def pack(bones):
    """First-fit packing of every box's UV rectangle (2d+2w wide, d+h high) into the 128x64 texture, biggest first,
    scanning an occupancy grid so small pieces fill the gaps left by big ones."""
    boxes = [b for bone in bones for b in bone.boxes]
    used = [[False] * TW for _ in range(TH)]
    def free(x, y, rw, rh):
        return all(not used[yy][xx] for yy in range(y, y + rh) for xx in range(x, x + rw))
    for box in sorted(boxes, key=lambda b: -(2 * box_size(b)[2] + 2 * box_size(b)[0]) * (box_size(b)[2] + box_size(b)[1])):
        w, h, d = box_size(box)
        rw, rh = 2 * d + 2 * w, d + h
        spot = next(((x, y) for y in range(TH - rh + 1) for x in range(TW - rw + 1) if free(x, y, rw, rh)), None)
        if spot is None:
            raise SystemExit('texture full while packing %s' % box.material)
        box.u, box.v = spot
        for yy in range(spot[1], spot[1] + rh):
            for xx in range(spot[0], spot[0] + rw):
                used[yy][xx] = True


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def paint(bones, palette, female, seed):
    rng = random.Random(seed)
    img = Image.new('RGBA', (TW, TH), (0, 0, 0, 0))
    px = img.load()
    for bone in bones:
        for box in bone.boxes:
            w, h, d = box_size(box)
            base = material_color(box.material, palette, female)
            u, v = box.u, box.v
            faces = {  # name: (x0, y0, width, height, brightness)
                'top': (u + d, v, w, d, 1.12), 'bottom': (u + d + w, v, w, d, 0.72),
                'right': (u, v + d, d, h, 0.88), 'front': (u + d, v + d, w, h, 1.0),
                'left': (u + d + w, v + d, d, h, 0.88), 'back': (u + 2 * d + w, v + d, w, h, 0.8)}
            for name, (x0, y0, fw, fh, light) in faces.items():
                for yy in range(fh):
                    for xx in range(fw):
                        # Low-poly look: flat colour with a little noise and darker edges.
                        edge = 0.9 if xx in (0, fw - 1) or yy in (0, fh - 1) else 1.0
                        noise = 1 + rng.uniform(-0.05, 0.05)
                        px[x0 + xx, y0 + yy] = shade(base, light * edge * noise) + (255,)
            detail(px, bone, box, palette, female, faces, rng)
    return img


def detail(px, bone, box, palette, female, faces, rng):
    """Faces, hair, belts and clothes on top of the flat colours."""
    p = {k: hexc(v) for k, v in palette.items()}
    x0, y0, fw, fh, _ = faces['front']
    if box.material == 'head':
        hair = p['hair']
        # Hair over the top and the back, a fringe on the forehead.
        tx, ty, tw, th, _ = faces['top']
        for yy in range(th):
            for xx in range(tw):
                px[tx + xx, ty + yy] = shade(hair, 1.05 + rng.uniform(-0.06, 0.06)) + (255,)
        for name in ('back', 'left', 'right'):
            sx, sy, sw, sh, _ = faces[name]
            rows = sh if (name == 'back' and female) else max(2, sh // 3 + (2 if female else 0))
            for yy in range(min(sh, rows)):
                for xx in range(sw):
                    px[sx + xx, sy + yy] = shade(hair, 0.92 + rng.uniform(-0.06, 0.06)) + (255,)
        for xx in range(fw):
            fringe = 2 if (xx + 1) % 3 else 1
            for yy in range(fringe):
                px[x0 + xx, y0 + yy] = shade(hair, 1.0) + (255,)
        # Eyes, brows and mouth.
        ey = y0 + int(fh * 0.5)
        left_eye, right_eye = x0 + fw // 2 - 2 - (fw >= 10), x0 + fw // 2 + 1 + (fw >= 10)
        for ex in (left_eye, right_eye):
            px[ex, ey] = (245, 245, 245, 255)
            px[ex + (1 if ex == left_eye else -1), ey] = p['eye'] + (255,)
            px[ex, ey - 1] = shade(p['hair'], 0.7) + (255,)
            px[ex + (1 if ex == left_eye else -1), ey - 1] = shade(p['hair'], 0.7) + (255,)
        my = y0 + int(fh * 0.78)
        for mx in range(x0 + fw // 2 - 1, x0 + fw // 2 + 1):
            px[mx, my] = shade(p['skin'], 0.62) + (255,)
        # Rosy cheeks for the women.
        if female:
            px[left_eye - 1, ey + 2] = shade(p['skin'], 0.9)[:1] + shade(p['skin'], 0.8)[1:] + (255,)
            px[right_eye + 1, ey + 2] = shade(p['skin'], 0.9)[:1] + shade(p['skin'], 0.8)[1:] + (255,)
    elif box.material == 'body':
        # A collar of skin, a lighter band down the chest.
        for xx in range(fw // 2 - 1, fw // 2 + 1):
            px[x0 + xx, y0] = shade(p['skin'], 0.95) + (255,)
            px[x0 + xx, y0 + 1] = shade(p['skin'], 0.85) + (255,)
        for yy in range(2, fh):
            px[x0 + fw // 2, y0 + yy] = shade(p['cloth2'], 0.9) + (255,)
    elif box.material == 'arm':
        # Hands of skin at the bottom of the sleeve.
        for name in ('front', 'back', 'left', 'right'):
            sx, sy, sw, sh, _ = faces[name]
            for yy in range(sh - 3, sh):
                for xx in range(sw):
                    px[sx + xx, sy + yy] = shade(p['skin'], 0.95) + (255,)
        bx, by, bw, bh, _ = faces['bottom']
        for yy in range(bh):
            for xx in range(bw):
                px[bx + xx, by + yy] = shade(p['skin'], 0.8) + (255,)
    elif box.material == 'leg':
        # Boots.
        for name in ('front', 'back', 'left', 'right'):
            sx, sy, sw, sh, _ = faces[name]
            for yy in range(sh - 4, sh):
                for xx in range(sw):
                    px[sx + xx, sy + yy] = shade(p['leather'], 0.85 if yy == sh - 4 else 0.7) + (255,)
        bx, by, bw, bh, _ = faces['bottom']
        for yy in range(bh):
            for xx in range(bw):
                px[bx + xx, by + yy] = shade(p['leather'], 0.5) + (255,)
    elif box.material in ('leather', 'metal'):
        # A buckle in the middle of a belt; rivets on metal.
        if bone.name == 'belt':
            cx = x0 + fw // 2
            for yy in range(fh):
                px[cx, y0 + yy] = (214, 180, 80, 255)
        elif box.material == 'metal':
            for xx in range(0, fw, 2):
                px[x0 + xx, y0] = (200, 204, 210, 255)


# ---------------------------------------------------------------------------------------------------------------------
# Blockbench project.

def to_blockbench(bone_pivot_world, box, bone):
    """Java model space to Blockbench (Modded Entity): x flipped, y up from the feet (24 - y), z unchanged."""
    px, py, pz = bone_pivot_world
    jx0, jy0, jz0 = px + box.x, py + box.y, pz + box.z
    jx1, jy1, jz1 = jx0 + box.w, jy0 + box.h, jz0 + box.d
    return [-jx1, 24 - jy1, jz0], [-jx0, 24 - jy0, jz1]


def world_pivots(bones):
    by = {b.name: b for b in bones}
    out = {}
    def pivot(b):
        if b.name in out:
            return out[b.name]
        if b.parent:
            parent = pivot(by[b.parent])
            p = (parent[0] + b.pivot[0], parent[1] + b.pivot[1], parent[2] + b.pivot[2])
        else:
            p = b.pivot
        out[b.name] = p
        return p
    for b in bones:
        pivot(b)
    return out


def bbmodel(race, sex, bones, skins):
    pivots = world_pivots(bones)
    elements, groups = [], {}
    for bone in bones:
        group_uuid = str(uuid.uuid5(uuid.NAMESPACE_URL, race + sex + bone.name))
        p = pivots[bone.name]
        groups[bone.name] = {'name': bone.name, 'origin': [-p[0], 24 - p[1], p[2]],
                             'rotation': [-math.degrees(bone.rotation[0]), math.degrees(bone.rotation[1]),
                                          -math.degrees(bone.rotation[2])] if any(bone.rotation) else [0, 0, 0],
                             'color': 0, 'uuid': group_uuid, 'export': True, 'mirror_uv': False, 'isOpen': False,
                             'locked': False, 'visibility': True, 'autouv': 0, 'children': []}
        for i, box in enumerate(bone.boxes):
            frm, to = to_blockbench(p, box, bone)
            w, h, d = box_size(box)
            u, v = box.u, box.v
            element_uuid = str(uuid.uuid5(uuid.NAMESPACE_URL, race + sex + bone.name + str(i)))
            faces = {
                'north': {'uv': [u + d, v + d, u + d + w, v + d + h], 'texture': 0},
                'east': {'uv': [u, v + d, u + d, v + d + h], 'texture': 0},
                'south': {'uv': [u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h], 'texture': 0},
                'west': {'uv': [u + d + w, v + d, u + 2 * d + w, v + d + h], 'texture': 0},
                'up': {'uv': [u + d + w, v + d, u + d, v], 'texture': 0},
                'down': {'uv': [u + d + 2 * w, v, u + d + w, v + d], 'texture': 0},
            }
            elements.append({'name': box.material, 'box_uv': True, 'rescale': False, 'locked': False,
                             'render_order': 'default', 'allow_mirror_modeling': True, 'from': frm, 'to': to,
                             'autouv': 0, 'color': 0, 'origin': groups[bone.name]['origin'], 'uv_offset': [u, v],
                             'faces': faces, 'type': 'cube', 'uuid': element_uuid})
            groups[bone.name]['children'].append(element_uuid)
    outliner = []
    for bone in bones:
        if bone.parent:
            groups[bone.parent]['children'].append(groups[bone.name])
        else:
            outliner.append(groups[bone.name])
    textures = []
    for n, skin in enumerate(skins):
        buf = io.BytesIO(); skin.save(buf, 'PNG')
        textures.append({'path': '', 'name': '%s_%s_%d.png' % (race, sex, n), 'folder': 'entity/race',
                         'namespace': 'medievalrpg', 'id': str(n), 'width': TW, 'height': TH, 'uv_width': TW,
                         'uv_height': TH, 'particle': False, 'render_mode': 'default', 'render_sides': 'auto',
                         'visible': True, 'internal': True, 'saved': True,
                         'uuid': str(uuid.uuid5(uuid.NAMESPACE_URL, race + sex + 'tex' + str(n))),
                         'source': 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()})
    return {'meta': {'format_version': '5.0', 'model_format': 'modded_entity', 'box_uv': True},
            'name': '%s_%s' % (race, sex), 'model_identifier': '%s_%s' % (race, sex),
            'modded_entity_entity_class': 'Villager', 'modded_entity_version': '1.17', 'visible_box': [1, 1, 0],
            'variable_placeholders': '', 'variable_placeholder_buttons': [], 'timeline_setups': [],
            'unhandled_root_fields': {}, 'resolution': {'width': TW, 'height': TH},
            'elements': elements, 'outliner': outliner, 'textures': textures}


# ---------------------------------------------------------------------------------------------------------------------
# Java layer definitions.

def java_number(value):
    text = ('%.4f' % value).rstrip('0').rstrip('.')
    if text in ('-0', ''):
        text = '0'
    return text + 'F'


def java(models):
    lines = []
    out = lines.append
    out('package rpg.medievalrpg.client.model;')
    out('')
    out('import net.minecraft.client.model.geom.PartPose;')
    out('import net.minecraft.client.model.geom.builders.CubeDeformation;')
    out('import net.minecraft.client.model.geom.builders.CubeListBuilder;')
    out('import net.minecraft.client.model.geom.builders.LayerDefinition;')
    out('import net.minecraft.client.model.geom.builders.MeshDefinition;')
    out('import net.minecraft.client.model.geom.builders.PartDefinition;')
    out('')
    out('import java.util.Map;')
    out('')
    out('/**')
    out(' * Generated by tools/race_models.py from the same boxes as art/blockbench/*.bbmodel: do not edit by hand. The')
    out(' * pivots of the humanoid bones are also kept in {@link #PIVOTS}, so the model can put them back after the')
    out(' * vanilla humanoid animation, which assumes human proportions.')
    out(' */')
    out('public final class RaceModelLayers {')
    out('    private RaceModelLayers() {}')
    out('')
    out('    /** Head, body, right arm, left arm, right leg and left leg pivots (x, y, z) of each model. */')
    out('    public static final Map<String, float[][]> PIVOTS = Map.ofEntries(')
    entries = []
    for key, bones in models:
        by = {b.name: b for b in bones}
        parts = ', '.join('{%s, %s, %s}' % tuple(java_number(c) for c in by[n].pivot)
                          for n in ('head', 'body', 'right_arm', 'left_arm', 'right_leg', 'left_leg'))
        entries.append('            Map.entry("%s", new float[][]{%s})' % (key, parts))
    out(',\n'.join(entries) + ');')
    out('')
    out('    public static LayerDefinition create(String key) {')
    out('        return switch (key) {')
    for key, _ in models:
        out('            case "%s" -> %s();' % (key, key))
    out('            default -> throw new IllegalArgumentException("No race model " + key);')
    out('        };')
    out('    }')
    for key, bones in models:
        out('')
        out('    private static LayerDefinition %s() {' % key)
        out('        MeshDefinition mesh = new MeshDefinition();')
        out('        PartDefinition root = mesh.getRoot();')
        for bone in bones:
            parent = 'root' if not bone.parent else bone.parent
            cubes = 'CubeListBuilder.create()'
            for box in bone.boxes:
                cubes += '.texOffs(%d, %d).addBox(%s, %s, %s, %s, %s, %s, CubeDeformation.NONE)' % (
                    box.u, box.v, java_number(box.x), java_number(box.y), java_number(box.z),
                    java_number(box.w), java_number(box.h), java_number(box.d))
            pose = 'PartPose.offsetAndRotation(%s, %s, %s, %s, %s, %s)' % (
                tuple(java_number(c) for c in bone.pivot) + tuple(java_number(r) for r in bone.rotation))
            declare = 'PartDefinition %s = ' % bone.name if any(b.parent == bone.name for b in bones) else ''
            out('        %s%s.addOrReplaceChild("%s", %s, %s);' % (declare, parent, bone.name, cubes, pose))
        out('        return LayerDefinition.create(mesh, %d, %d);' % (TW, TH))
        out('    }')
    out('}')
    return '\n'.join(lines) + '\n'


# ---------------------------------------------------------------------------------------------------------------------
# Preview: a tiny textured software renderer, orthographic, painter's algorithm.

def rot(v, rx, ry, rz):
    x, y, z = v
    if rx:
        c, s = math.cos(rx), math.sin(rx); y, z = y * c - z * s, y * s + z * c
    if ry:
        c, s = math.cos(ry), math.sin(ry); x, z = x * c + z * s, -x * s + z * c
    if rz:
        c, s = math.cos(rz), math.sin(rz); x, y = x * c - y * s, x * s + y * c
    return (x, y, z)


def transforms(bones):
    """Each bone's chain of (pivot, rotation), parents first, ZYX like Minecraft's ModelPart."""
    by = {b.name: b for b in bones}
    def chain(b):
        return (chain(by[b.parent]) if b.parent else []) + [(b.pivot, b.rotation)]
    return {b.name: chain(b) for b in bones}


def apply(point, chain):
    x, y, z = point
    for pivot, (rx, ry, rz) in reversed(chain):
        x, y, z = rot((x, y, z), 0, 0, rz)
        x, y, z = rot((x, y, z), 0, ry, 0)
        x, y, z = rot((x, y, z), rx, 0, 0)
        x, y, z = x + pivot[0], y + pivot[1], z + pivot[2]
    return (x, y, z)


def render(bones, skin, yaw, size=160):
    chains = transforms(bones)
    tex = skin.load()
    quads = []
    for bone in bones:
        for box in bone.boxes:
            w, h, d = box_size(box)
            u, v = box.u, box.v
            x0, y0, z0 = box.x, box.y, box.z
            x1, y1, z1 = x0 + box.w, y0 + box.h, z0 + box.d
            # corners and UV rectangles per face (Minecraft box UV; front = north = -z)
            faces = [
                ([(x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)], (u + d, v + d, w, h)),  # north (front)
                ([(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], (u + 2 * d + w, v + d, w, h)),  # south
                ([(x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)], (u + d + w, v + d, d, h)),  # +x (left)
                ([(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)], (u, v + d, d, h)),  # -x (right)
                ([(x1, y0, z1), (x0, y0, z1), (x0, y0, z0), (x1, y0, z0)], (u + d, v, w, d)),  # top
            ]
            for corners, rect in faces:
                world = [apply(c, chains[bone.name]) for c in corners]
                view = [rot(rot(p, 0, yaw, 0), math.radians(-12), 0, 0) for p in world]
                quads.append((view, rect))
    img = Image.new('RGBA', (size, size), (236, 228, 210, 255))
    out = img.load()
    scale = size / 40.0
    def project(p):
        return (size / 2 - p[0] * scale, size * 0.9 - (24 - p[1]) * scale - 4, p[2])
    # back to front: larger z is farther from a viewer looking along +z after the turn
    quads.sort(key=lambda q: -sum(p[2] for p in q[0]) / 4)
    for view, (ru, rv, rw, rh) in quads:
        a, b, c, dd = [project(p) for p in view]
        ex, ey = b[0] - a[0], b[1] - a[1]
        fx, fy = dd[0] - a[0], dd[1] - a[1]
        det = ex * fy - ey * fx
        if abs(det) < 1e-6:
            continue
        xs = [a[0], b[0], c[0], dd[0]]; ys = [a[1], b[1], c[1], dd[1]]
        for py in range(max(0, int(min(ys))), min(size, int(max(ys)) + 1)):
            for px in range(max(0, int(min(xs))), min(size, int(max(xs)) + 1)):
                qx, qy = px + 0.5 - a[0], py + 0.5 - a[1]
                s = (qx * fy - qy * fx) / det
                t = (ex * qy - ey * qx) / det
                if 0 <= s < 1 and 0 <= t < 1:
                    color = tex[min(TW - 1, int(ru + s * rw)), min(TH - 1, int(rv + t * rh))]
                    if color[3]:
                        out[px, py] = color
    return img


# ---------------------------------------------------------------------------------------------------------------------

def main():
    os.makedirs(os.path.join(ART, 'previews'), exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    models = []
    for race, sexes in RACES.items():
        sheet = Image.new('RGBA', (160 * 6, 160 * 2), (236, 228, 210, 255))
        for row, (sex, make) in enumerate(sexes.items()):
            bones = make()
            pack(bones)
            skins = [paint(bones, palette, sex == 'female', hash((race, sex, n)) & 0xffff)
                     for n, palette in enumerate(PALETTES[race])]
            for n, skin in enumerate(skins):
                skin.save(os.path.join(TEXTURES, '%s_%s_%d.png' % (race, sex, n)))
            with open(os.path.join(ART, '%s_%s.bbmodel' % (race, sex)), 'w') as f:
                json.dump(bbmodel(race, sex, bones, skins), f, indent=1)
            for col, yaw in enumerate((0, math.radians(35), math.radians(90))):
                for n in range(2):
                    sheet.paste(render(bones, skins[n], yaw), ((col * 2 + n) * 160, row * 160))
            models.append(('%s_%s' % (race, sex), bones))
        sheet.save(os.path.join(ART, 'previews', '%s.png' % race))
    os.makedirs(os.path.dirname(JAVA), exist_ok=True)
    with open(JAVA, 'w') as f:
        f.write(java(models))
    print('wrote', len(models), 'models')


if __name__ == '__main__':
    main()
