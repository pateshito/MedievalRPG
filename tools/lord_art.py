"""The armour of the lords of the evil peoples as the vanilla model wears it, its icons, and their weapons.

For each lord of {LORDS} it writes textures/models/armor/<lord>_layer_1.png and _2.png, the icons of the four pieces, taken
from them, and the models; besides, the pictures and models of the named weapons that royal_art.py does not draw, the tags of
the pieces and the models of the spawn eggs. The surfaces are those of tools/armor_looks.py, so both armours look alike.

Run from the project root: python3 tools/lord_art.py. A sheet with everything larger goes to build/previews/lords.png.
"""
import json, os, random, zlib
from PIL import Image, ImageDraw, ImageFont

import armor_looks, brush, royal_art, skill_icons
from royal_art import ASSETS, across, picture, poly
from skill_icons import ball, beam, blob, disk, group, path, white

LORDS = armor_looks.LORDS
PIECES = ('helmet', 'chestplate', 'leggings', 'boots')
MOD = 'medievalrpg:'


def rgb(text):
    return tuple(int(text[i:i + 2], 16) for i in (0, 2, 4))


def toned(color, tone):
    """The same as ArmorLooks.toned."""
    mix = lambda a, b, t: tuple(round(p + (q - p) * t) for p, q in zip(a, b))
    return mix((18, 12, 20), color, .18 + .82 * tone / .55) if tone < .55 else mix(color, (255, 251, 240), (tone - .55) * 1.15)


class Paint:
    def __init__(self, kind):
        self.kind = kind
        metal, trim, leather, gem = (rgb(c) for c in armor_looks.PALETTES[kind])
        self.colours = {armor_looks.METAL: metal, armor_looks.TRIM: trim, armor_looks.LEATHER: leather, armor_looks.GEM: gem, armor_looks.BONE: (216, 205, 176),
                        armor_looks.CLOTH: leather}

    def plate(self, name, x, y, w, h):
        rng = random.Random(zlib.crc32(('%s %s %d %d %d %d' % (self.kind, name, x, y, w, h)).encode()))
        tone, colour = armor_looks.worked(self.kind, x, y, w, h, rng)
        if colour == armor_looks.METAL:
            tone += .14 if y == 0 else -.18 if y == h - 1 or x == w - 1 else 0
        return toned(self.colours[colour], max(.05, min(1, tone)))

    def tone(self, colour, tone):
        return toned(self.colours[colour], tone)


def outer(kind):
    p, out = Paint(kind), Image.new('RGBA', (64, 32))
    metal, trim, leather, gem = armor_looks.METAL, armor_looks.TRIM, armor_looks.LEATHER, armor_looks.GEM
    # What stands up from the brow of each: the rows of the front of the second layer of the head.
    crests = {
        'warlord': ('h......h', 'hh....hh', '.h.hh.h.'), 'bomb_king': ('...gg...', '.gg..gg.', '.gg..gg.'), 'night_matron': ('t......t', 'tt....tt', '.tt..tt.'),
        'mountain_eater': ('..mmm...', '.mmmmm.m', 'mmmmmmmm'), 'lich': ('h.h.h.hh', 'h.hhhh.h', 'hhhgghhh'), 'plague_king': ('........', 'f..hh..f', '..hhhh..'),
        'tide_lord': ('...tt...', 't..tt..t', '.t.gg.t.'), 'archdemon': ('h..gg..h', 'hh.gg.hh', '.hh..hh.'), 'dark_king': ('t..tt..t', 't.tttt.t', 'tttggttt'),
        'fallen_champion': ('...ff...', '...ff...', 'tttfgttt'), 'smuggler_queen': ('........', '.tttttt.', 'tttggttt'),
        'forge_master': ('.m....m.', '.m....m.', 'tttttttt'), 'lost_archmage': ('g..gg..g', '.g.tt.g.', 'tttggttt'),
        'corrector': ('.mmmmmm.', '.mmmmgg.', 'gggggggg')}

    def head(name, x, y, w, h):
        if name == 'bottom':
            return None
        if name == 'top':
            return p.plate(name, x, y, w, h)
        if y > (5 if name == 'back' else 4 if name != 'front' else 7):
            return None
        if kind == 'corrector' and name == 'front' and 3 <= y <= 5 and 0 < x < 7:  # A white mask, crossed out over one eye.
            return p.tone(metal, .1) if y == 4 and x in (2, 5) else p.tone(gem, .6) if x == 5 else p.tone(trim, .8 - y * .02)
        if name == 'front' and y > 2:
            if x in (0, 7):
                return p.plate(name, x, y, w, h)
            return p.tone(metal, .35) if x in (3, 4) and y < 6 and kind not in ('night_matron', 'plague_king') else None
        return p.tone(trim, .7 if x % 3 else .85) if y == 2 else p.plate(name, x, y, w, h)

    def crest(name, x, y, w, h):
        if name == 'bottom' or name == 'top':
            return None
        rows = crests[kind]
        if y >= len(rows) or name == 'back' and kind not in ('lich', 'dark_king'):
            return None
        c = rows[y][x if name in ('front', 'back') else 0 if name == 'right' and x > 5 or name == 'left' and x < 2 else 3]
        if name in ('right', 'left') and 2 <= x <= 5 and kind not in ('lich', 'dark_king'):
            return None
        return {'.': None, 'h': p.tone(armor_looks.BONE, .85 - y * .15), 't': p.tone(trim, .8 - y * .08), 'g': p.tone(gem, .85 - y * .1), 'm': p.plate(name, x, y, w, h),
                'f': p.tone(armor_looks.BONE, .45)}[c]

    def body(name, x, y, w, h):
        if name == 'bottom' or y > 10 and name != 'top':
            return None
        if kind == 'corrector' and (name == 'top' or y == 0):
            return p.tone(trim, .8 if x % 2 else .5)
        if kind == 'corrector' and name == 'front' and y < 9 and 2 <= x <= 6:  # The bib, written on, and the seal beside it.
            if x > 4:
                return p.tone(gem, .75 if (x, y) == (5, 3) else .55) if y in (3, 4) else p.tone(leather, .5) if x == 5 else p.plate(name, x, y, w, h)
            return p.tone(gem, .6) if y == 5 and x < 4 else p.tone(trim, .4 if y % 2 and x < 4 - (y == 7) else .75)
        if name == 'front':
            if y == 0 and 2 <= x <= 5:
                return None
            if (x, y) in ((3, 4), (4, 4), (3, 5), (4, 5)):
                return p.tone(gem, .95 if (x, y) == (3, 4) else .7 if x + y < 9 else .5)
            if y == 9:
                return p.tone(leather, .6 - x * .02)
        if kind == 'lich' and name == 'front' and y in (2, 6, 8) and x not in (3, 4):
            return p.tone(armor_looks.BONE, .75 - y * .02)
        if kind in ('warlord', 'plague_king', 'dark_king') and (name == 'top' or y < 2):
            return p.tone(armor_looks.BONE, .3 + (x * 7 + y * 3) % 5 * .09)
        return p.tone(trim, .7) if y == 10 else p.plate(name, x, y, w, h)

    def arm(name, x, y, w, h):
        if name == 'bottom' or 5 <= y < 7 and name != 'top' or y > 10:
            return None
        if y == 4 or y == 7:
            return p.tone(trim, .75 - x * .05)
        if name != 'top' and y == 2 and x == 1:
            return p.tone(gem, .8)
        return p.plate(name, x, y, w, 5 if y < 5 else 11)

    def boot(name, x, y, w, h):
        if name == 'top' or name != 'bottom' and y < 7:
            return None
        if name == 'bottom':
            return p.tone(leather, .3)
        return p.tone(trim, .75 - x * .05) if y == 7 else p.tone(gem, .8) if name == 'front' and y == 9 and x in (1, 2) else p.plate(name, x, y - 7, w, 5)

    brush.wrap(out, 0, 0, 8, 8, 8, head)
    brush.wrap(out, 32, 0, 8, 8, 8, crest)
    brush.wrap(out, 16, 16, 8, 12, 4, body)
    brush.wrap(out, 40, 16, 4, 12, 4, arm)
    brush.wrap(out, 0, 16, 4, 12, 4, boot)
    return out


def inner(kind):
    p, out = Paint(kind), Image.new('RGBA', (64, 32))

    def belt(name, x, y, w, h):
        if name in ('top', 'bottom') or y < 7:
            return None
        if y < 9:
            return p.tone(armor_looks.GEM, .8) if name == 'front' and x in (3, 4) and y == 7 else p.tone(armor_looks.LEATHER, .6 - (y - 7) * .15)
        return p.plate(name, x, y - 9, w, 4)

    def leg(name, x, y, w, h):
        if name in ('top', 'bottom') or y > 9:
            return None
        if y in (4, 5) and name == 'front':
            return p.tone(armor_looks.TRIM, .8 - (y - 4) * .2 - x * .03)
        return p.plate(name, x, y, w, 10)

    brush.wrap(out, 16, 16, 8, 12, 4, belt)
    brush.wrap(out, 0, 16, 4, 12, 4, leg)
    return out


def helmet_icon(kind, layer):
    out = Image.new('RGBA', (16, 16))
    flat = royal_art.dressed(layer)
    back = brush.shaded(brush.front(layer, 0, 0, 8, 8, 8, 'back'), .3)
    out.alpha_composite(back, (4, 6))
    face, crest = brush.front(layer, 0, 0, 8, 8, 8), brush.front(layer, 32, 0, 8, 8, 8)
    wide = lambda image: image.resize((10, 8), Image.NEAREST)
    out.alpha_composite(wide(face), (3, 6))
    out.alpha_composite(wide(crest), (3, 3))
    return brush.outlined(out)


# ---- the weapons

BONE_JAW = (12.4, 5.6), (10.4, 1.6), (6.4, 0.2), (2.2, 1.6), (0.2, 4.4), (1.8, 6), (4.6, 4.6), (7, 5), (8.8, 7.4)
SCYTHE = (12.6, 4.6), (11.6, 1.2), (8, -0.2), (3.6, 1), (0.2, 5.4), (0, 8.6), (3.6, 5), (7.4, 3.8), (10.2, 5.4)
HILT = lambda grip, guard: [beam((1.2, 14), (4, 11.2), 0.75, grip), beam((2.8, 8.2), (7, 12.4), 0.7, guard)]
WEAPONS = {
    # Dug up with its owner: a green blade, broken at the point.
    'gravebrand': HILT('u', 't') + [path([(5, 10.4), (9, 6.4), (12.4, 3)], 1.5, 't'), blob({(7, 7), (9, 6), (10, 4), (12, 4), (8, 9)}, 'z', 3), blob({(6, 9), (11, 3), (9, 5)}, 'd', 2), disk(1.4, 13.8, 1.1, 'b', 4)],
    # Two front teeth on a handle.
    'gnawer': [beam((1.4, 13.8), (6, 9.2), 0.8, 'u'), blob({(3, 11), (4, 12), (5, 9), (6, 10)}, 'w', 4), poly([(5.6, 7.4), (9, 0.8), (12.2, 1.2), (9.6, 9)], 'b', 3), poly([(7.8, 10.6), (14.4, 4.4), (14.6, 7.6), (9.8, 12)], 'b', 3),
               blob({(6, 7), (7, 9), (9, 11)}, 'o', 2)],
    # The jaw of something that lived in a lake.
    'jawbone': [beam((1, 14.4), (13, 2.4), 0.85, 'u'), blob({(3, 12), (4, 11), (6, 9)}, 'z', 3), poly(list(BONE_JAW), 'b', 2), blob({(2, 6), (4, 6), (6, 6), (1, 5), (8, 7)}, 'h', 4), blob({(11, 4), (12, 3), (10, 5)}, 'g', 4)],
    # Still warm.
    'cinderbrand': HILT('k', 'k') + [path([(5, 10.4), (8, 8), (10.4, 5), (13.8, 1)], 1.5, 'k'), blob({(6, 9), (7, 8), (8, 7), (9, 6), (10, 5), (11, 4), (12, 3), (13, 2)}, 'f', 3), blob({(8, 7), (11, 4)}, 'y', 4)],
    # A keg on a stick, and the fuse is lit.
    'shortfuse': [beam((1, 14), (9, 6), 0.8, 'w'), blob({(2, 13), (4, 11)}, 'g', 4), ball(10, 6, 4.2, 'k'), group(beam((6.6, 5.4), (10.6, 9.4), 0.55, 'g', level=4), beam((9.4, 2.6), (13.4, 6.6), 0.55, 'g', level=4)),
                  path([(12, 2.6), (13.4, 1.4), (14.4, 1.8)], 0.45, 'q'), blob({(15, 2), (14, 0), (15, 0)}, 'f', 4), blob({(15, 1)}, 'y', 4)],
    # A thin moon with a dark one inside it.
    'eclipse': [beam((1, 14.2), (4.6, 10.6), 0.7, 'm'), disk(1.2, 14, 1, 'h', 4), path([(4, 8), (3.4, 11.8), (7.6, 12)], 0.6, 'h'), path([(5.4, 10), (9.4, 8.2), (12.6, 5), (14.2, 0.8)], 1.5, 'x' if 'x' in skill_icons.MATERIALS else 'k'),
                path([(6, 8.4), (9.4, 6.4), (12, 3.6), (13.4, 0.8)], 0.55, 'v', 4), ball(5.6, 9.8, 1.4, 'v'), blob({(10, 7), (12, 5)}, 'h', 4)],
    # Half a hill.
    'avalanche': [beam((1, 14.4), (8, 7.4), 1, 'w'), blob({(3, 12), (5, 10)}, 'l', 2), poly([(5, 4.4), (8.6, -0.2), (13, 0), (15.8, 3.6), (15.4, 8), (11.4, 11), (7, 9.8)], 't', 3), blob({(7, 4), (8, 5), (9, 5), (10, 6), (10, 7), (12, 3), (13, 4)}, 't', 1),
                  blob({(6, 5), (7, 3), (9, 1), (10, 1), (14, 3), (12, 9), (11, 10)}, 'd', 3), blob({(12, 6), (11, 2)}, 'h', 4)],
    # The scythe: it knows everybody's name.
    'reaper': [beam((1, 14.8), (13.4, 2.4), 0.75, 'k'), blob({(3, 13), (5, 11), (7, 9)}, 'z', 4), poly(list(SCYTHE), 't', 2), path([(0.6, 7.8), (3.4, 3.6), (8, 1.4), (11.4, 2.4)], 0.5, 'z', 4), ball(12.6, 3.2, 1.5, 'b')],
    # A tooth as long as an arm, and it drips.
    'plaguefang': HILT('u', 'd') + [path([(5, 10.4), (9.4, 8.4), (12.4, 5), (13.2, 0.8)], 1.6, 'b'), blob({(8, 10), (10, 9), (12, 7), (13, 5)}, 'p', 3), blob({(9, 11), (9, 12), (12, 9), (12, 10), (14, 6)}, 'p', 4), ball(5, 10.4, 1.3, 'p')],
    # Three points and a storm between them.
    'stormtide': [beam((0.8, 14.6), (9, 6.4), 0.7, 'z'), blob({(2, 13), (4, 11), (6, 9)}, 'g', 4), beam((6.6, 5), (10.8, 9.2), 0.7, 'g'), beam((9, 6.4), (15, 0.4), 0.9, 'i'), path([(6.4, 5), (7.4, 2.4), (10.4, 0.4)], 0.65, 'i'),
                  path([(10.8, 9.2), (13.4, 8.2), (15.4, 5.2)], 0.65, 'i'), blob({(10, 3), (12, 5), (9, 4), (12, 1), (14, 3)}, 'e', 4), ball(8.8, 6.8, 1.2, 'a')],
    # A great blade that is all ember inside.
    'emberfall': [beam((0.8, 14.4), (4, 11.2), 0.9, 'k'), group(beam((1.8, 7.8), (7.6, 13.6), 0.9, 'k'), blob({(2, 8), (7, 13)}, 'f', 4)), poly([(3.8, 9.4), (11, 1.4), (15.6, -0.4), (14.2, 4.6), (6.4, 12)], 'k', 2),
                  path([(6, 9.8), (9, 6.8), (12, 3.8), (13.6, 1.8)], 0.8, 'f', 3), blob({(8, 7), (10, 5), (12, 3)}, 'y', 4), blob({(6, 7), (9, 9), (12, 6)}, 'r', 3), ball(5.2, 10.4, 1.1, 'y')],
    # The sword of the dark king: his crown is its guard.
    'kingsbane': [beam((0.8, 14.4), (4, 11.2), 0.9, 'l'), blob({(1, 14), (0, 15)}, 'g', 4), group(beam((1.6, 8.4), (7, 13.8), 0.8, 'g'), blob({(1, 7), (3, 8), (8, 14), (7, 12)}, 'g', 4)), poly([(4.2, 9.8), (11.4, 2), (15.6, -0.2), (13.6, 4.2), (6, 11.6)], 'k', 2),
                  path([(6, 9.8), (10, 5.8), (13.4, 2.2)], 0.6, 'r', 3), blob({(8, 9), (10, 7), (12, 5), (7, 6), (9, 4), (11, 2)}, 'g', 3), ball(4.6, 11, 1.4, 'r')],
    # A tournament sword, notched by a thousand pupils.
    'last_lesson': HILT('u', 'g') + [path([(5, 10.4), (9.4, 6), (14.2, 1.2)], 1.5, 'i'), path([(6.4, 9), (12.6, 2.8)], 0.4, 'i', 4), blob({(8, 6), (11, 5), (12, 2)}, 't', 2), ball(1.4, 13.8, 1.3, 'g'), blob({(4, 12), (3, 13)}, 'r', 3)],
    # Curved, light, and with a coin for a pommel.
    'fair_share': HILT('r', 'g') + [path([(5, 10.2), (9.6, 7.6), (12.6, 4.2), (13.4, 0.8)], 1.35, 't'), path([(6, 9), (10, 6.6), (12.6, 3)], 0.4, 'g', 4), disk(1.6, 13.6, 1.7, 'g', 4), blob({(1, 13), (2, 14)}, 'g', 2)],
    # The first tool the guild ever made.
    'first_hammer': [beam((1, 14.4), (9, 6.4), 0.95, 'w'), blob({(3, 12), (5, 10), (7, 8)}, 'g', 4), poly([(4.4, 4.6), (8.6, 0.2), (15.4, 7), (11.2, 11.4)], 'k', 3), path([(5.4, 5), (10.8, 10.4)], 0.7, 'f', 4), path([(8.8, 1.6), (14.2, 7)], 0.6, 'g', 4),
                     blob({(8, 5), (10, 7), (9, 6)}, 'y', 4)],
    # It has not moved since the night it was hung there.
    'fixed_star': [beam((0.8, 14.8), (10, 5.6), 0.7, 'm'), blob({(2, 13), (4, 11), (6, 9)}, 'g', 4), path([(8.4, 7.4), (8, 3.4), (11, 0.6)], 0.6, 'g'), path([(8.4, 7.4), (12.4, 7.8), (15.2, 5)], 0.6, 'g'),
                   ball(11.6, 4.2, 2.3, 'v'), blob({(11, 4), (12, 4), (11, 3), (12, 3)}, 'h', 4), blob({(15, 0), (14, 2), (9, 1), (14, 8)}, 'h', 4)],
    # Whatever it crosses out has never been.
    'red_quill': [poly([(0.4, 12.4), (1.6, 8.6), (4.4, 6), (7.4, 5.4), (8.4, 7.6), (10.6, 8.6), (10, 11.6), (7.4, 14.4), (3.6, 15.6)], 'r', 2), blob({(3, 7), (4, 6), (5, 6), (2, 9), (1, 11)}, 'r', 4),
                  blob({(3, 10), (4, 9), (5, 8), (6, 12), (7, 11), (8, 10), (4, 13)}, 'r', 1), beam((0, 15), (8, 7), 0.45, 'b', level=4),
                  group(poly([(7, 6.6), (9, 3.2), (12.4, 0.9), (16, -1), (14.4, 3.6), (12, 7), (9.2, 9)], 'k', 2), path([(9.4, 5.6), (13.4, 1.6)], 0.4, 'i', 4), blob({(11, 6), (12, 5), (13, 4)}, 'k', 1)),
                  beam((6.6, 6.4), (9.4, 9.2), 0.5, 'g', level=4), blob({(15, 0), (14, 1), (13, 2)}, 'r', 4)],
}
MACES = {'shortfuse', 'avalanche', 'first_hammer'}


def dump(path_, value):
    os.makedirs(os.path.dirname(path_), exist_ok=True)
    with open(path_, 'w') as f:
        json.dump(value, f, indent=2)
        f.write('\n')


def model(name, parent):
    dump('%s/models/item/%s.json' % (ASSETS, name), {'parent': 'minecraft:item/' + parent, 'textures': {'layer0': MOD + 'item/' + name}})


def tag(path_, values):
    """Adds what is missing to a tag of the game."""
    file = 'src/main/resources/data/minecraft/tags/%s.json' % path_
    known = json.load(open(file)) if os.path.exists(file) else {'values': []}
    known['values'] += [value for value in values if value not in known['values']]
    dump(file, known)


def main():
    shown = []
    for kind in LORDS:
        one, two = outer(kind), inner(kind)
        for i, layer in enumerate((one, two)):
            layer.save('%s/textures/models/armor/%s_layer_%d.png' % (ASSETS, kind, i + 1))
        icons = {piece: helmet_icon(kind, one) if piece == 'helmet' else brush.worn_icon(piece, one, two) for piece in PIECES}
        for piece, icon in icons.items():
            icon.save('%s/textures/item/%s_%s.png' % (ASSETS, kind, piece))
            model('%s_%s' % (kind, piece), 'generated')
        shown.append((kind, icons, royal_art.worn(one, two), royal_art.worn(one, two, True)))
        dump('%s/models/item/%s_spawn_egg.json' % (ASSETS, kind), {'parent': 'minecraft:item/template_spawn_egg'})
    for people in ('risen_soldier', 'ratman_raider', 'lizardman_hunter', 'demon_legionary'):
        dump('%s/models/item/%s_spawn_egg.json' % (ASSETS, people), {'parent': 'minecraft:item/template_spawn_egg'})
    for piece, name in zip(PIECES, ('head_armor', 'chest_armor', 'leg_armor', 'foot_armor')):
        tag('item/' + name, ['%s%s_%s' % (MOD, kind, piece) for kind in LORDS])
    weapons = {name: picture(layers) for name, layers in WEAPONS.items()}
    for name, image in weapons.items():
        image.save('%s/textures/item/%s.png' % (ASSETS, name))
        model(name, 'handheld_mace' if name in MACES else 'handheld')
    page = Image.new('RGB', (1500, 1900), (222, 202, 160))
    draw, font = ImageDraw.Draw(page), ImageFont.truetype(skill_icons.FONT, 13)
    for i, (kind, icons, front, back) in enumerate(shown):
        x, y = 8 + i % 5 * 298, 8 + i // 5 * 470
        draw.text((x, y), kind, (50, 34, 24), font)
        for k, image in enumerate((front, back)):
            big = image.resize((18 * 8, 34 * 8), Image.NEAREST)
            page.paste(big, (x + k * 146, y + 18), big)
        for k, icon in enumerate(icons.values()):
            big = icon.resize((72, 72), Image.NEAREST)
            page.paste(big, (x + k * 73, y + 300), big)
    for i, (name, image) in enumerate(weapons.items()):
        big = image.resize((160, 160), Image.NEAREST)
        page.paste(big, (8 + i % 9 * 165, 1430 + i // 9 * 200), big)
        draw.text((8 + i % 9 * 165, 1595 + i // 9 * 200), name, (50, 34, 24), font)
    os.makedirs('build/previews', exist_ok=True)
    page.save('build/previews/lords.png')


if __name__ == '__main__':
    main()
