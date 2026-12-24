"""The scrap armour, the gadgets of the gnomes, their tools and their bench: textures, icons and models of items.

It paints with the materials of the steam robot (tools/robot_art.py), so everything looks cut from the same scrap. It writes:

  textures/models/armor/scrap_layer_1.png, _2.png    the armour as it is worn (vanilla 64 x 32 layout)
  textures/entity/gadgets.png                        the gadgets over the armour; same boxes as client/GadgetLayer.java
  textures/entity/gadget_machines.png                turret, mine and hook; same boxes as client/MachineRenderers.java
  textures/item/*.png, models/item/*.json            armour, gadgets and tools
  textures/block/gadget_bench_*.png                  the bench (its model is written by hand)
  textures/block/camp_stove_*.png, models/block      the stove
  art/blockbench/previews/gadgets.png                every icon, larger, and the armour textures

Run from the project root: python3 tools/gadget_art.py
"""
import json, os, random, zlib
from PIL import Image

import brush
import race_models as rm
import robot_art as ra
from brush import faces

COPPER, DARK_COPPER = (196, 118, 74), (160, 92, 56)
IRON, DULL = (138, 132, 126), (112, 108, 106)
METAL = dict(plates=[IRON, COPPER, DULL], pipe=COPPER, rust=0.14, verdigris=0.05, wood=(112, 78, 46))


def dice(name):
    return random.Random(zlib.crc32(name.encode()))


def painter(image, x0, y0, keep=lambda x, y: True):
    def put(x, y, c):
        if keep(x, y):
            image.putpixel((x0 + x, y0 + y), tuple(int(v) for v in c[:3]) + (255,))
    return put


# The scrap armour is drawn with ramps of tones: plates of copper and iron on leather, held with brass.
TONES = {name: brush.ramp(color) for name, color in dict(copper=(214, 122, 74), iron=(152, 160, 172), brass=(232, 178, 70), leather=(116, 76, 52), green=(96, 184, 156),
                                                         red=(206, 52, 44), face=(244, 236, 212), dark=(74, 62, 72)).items()}

# As orange as that of the robot also in the shadow.
TONES['copper'] = ((58, 30, 24), (124, 66, 40), (172, 98, 58), (212, 130, 78), (244, 174, 116))


class Piece(brush.Icon):
    tones = TONES


LETTERS = dict({c: (name, i + 1) for name, letters in (('copper', '1234'), ('iron', 'abcd'), ('brass', 'wxyz'), ('leather', 'pqrs')) for i, c in enumerate(letters)},
               v=('green', 3), R=('red', 3), W=('face', 4), K=('dark', 0))
# Halves are mirrored; the breastplate is not the same on both sides.
SCRAP = {
    'scrap_helmet': ('.......z', '....334y', '...3443y', '..34433y', '..34333y', '..33323x', '.zyyyyyy', '.dccbKKK', '.cvcbKKK', '.cccb...', '.bccb...', '..bb....'),
    'scrap_chestplate': ('...sr......rs...', '.344yr....ry443.', '34433yrrrry33432', '3433zddc4433z332', 'yyyydcWWc443yyyx', '.ppdcWWRWc433pp.', '...dcWRWWc432...',
                         '...dccWWcb432...', '...dcccccb332...', '...cvccccb3v2...', '...bcccbbb322...', '...rqqyzzyqqp...', '...qbbbqqbbbp...'),
    'scrap_leggings': ('..rqyqqz', '..sr4433', '..s34432', '..s3432q', '..rqrq..', '..yzyx..', '..dzcb..', '..ddcb..', '..yxxw..', '..3432..', '..3432..', '..3321..', '..qppp..'),
    'scrap_boots': ('', '..yzyy..', '..rqrq..', '..dccb..', '..dvcb..', '..dccb..', '..zyyx..', '.dddccb.', '3443332.', '3433332.', 'yyyyyyx.', '.ppppp..')}


def scrap_icons():
    made = {}
    for name, rows in SCRAP.items():
        piece = Piece()
        piece.text(rows, LETTERS, 1, len(rows[0] or rows[1]) == 8)
        made[name] = piece.image()
    return made


def armour_layer(inner):
    """The armour as it is worn: each plate has its light and its shadow, and rust only gathers in the seams."""
    out = Image.new('RGBA', (64, 32))
    tone = lambda name, level: TONES[name][max(0, min(4, level))]

    def plate(name, x, y, w, h, level=3):
        """A sheet of metal {w} by {h}: bright above and on the left, dark below and on the right."""
        lit, shaded = x == 0 or y == 0, x == w - 1 or y == h - 1
        return tone(name, level + (lit and not shaded) - (shaded and not lit) - (y == h - 1 and x == w - 1))

    def helmet(name, x, y, w, h):
        if name == 'bottom':
            return None
        if name == 'top':  # A crest of brass over a dome of copper.
            return tone('brass', 4 if x == 3 else 2) if x in (3, 4) else plate('copper', x if x < 3 else x - 5, y, 3, h)
        if y < 3:
            if name in ('front', 'back') and x in (3, 4):
                return tone('brass', 4 if x == 3 else 2)
            if y == 1 and x in (1, 6):
                return tone('copper', 4)
            return tone('copper', (4, 3, 2)[y] - (x in (0, w - 1)) + (y == 2 and x in (1, 6)) * -1)
        if y == 3:
            return tone('brass', 4 if x % 3 == 1 else 3)
        if y > 6:
            return None
        if name == 'front':
            return tone('iron', 7 - y) if x in (0, 7) else None
        if name == 'back':  # Slits to breathe.
            return tone('iron', 0) if 2 <= x <= 5 and y == 5 else plate('iron', x, y - 4, w, 3)
        if 2 <= x <= 5:  # A round cover on each ear.
            return tone('green', 4 if x == 3 else 2) if x in (3, 4) and y == 5 else tone('copper', 4 if y == 4 else 3 if y == 5 else 2)
        return tone('iron', 7 - y)

    def cuirass(name, x, y, w, h):
        if name == 'bottom' or name == 'front' and y == 0 and 2 <= x <= 5:
            return None
        if name == 'top':
            return tone('leather', 3 if y in (1, 2) else 2)
        if y == 0:
            return tone('brass', 4 if x % 3 else 3)
        if y in (9, 10):
            if name == 'front' and 3 <= x <= 4:
                return tone('brass', 4 if y == 9 else 3)
            return tone('leather', 4 if y == 9 else 2)
        if y == 11:
            return plate('iron' if x % 4 < 2 else 'copper', x % 2, 0, 2, 2)
        if name == 'front':
            if x < 5:  # The iron side, with a gauge.
                gauge = {(2, 3): 'face', (1, 4): 'face', (2, 4): 'red', (3, 4): 'face', (2, 5): 'face'}.get((x, y))
                if gauge:
                    return tone(gauge, 4)
                if 1 <= x <= 3 and 3 <= y <= 5:
                    return tone('brass', 4 if y == 3 else 2)
                if (x, y) in ((1, 7), (3, 7)):
                    return tone('brass', 4)
                return plate('iron', x, y - 1, 5, 8)
            if (x, y) in ((6, 2), (6, 7)):
                return tone('brass', 4)
            if y == 5:  # Two sheets of copper, one over the other.
                return tone('green', 2 if x == 7 else 3) if x > 5 else tone('copper', 1)
            return plate('copper', x - 5, y - 1 if y < 5 else y - 6, 3, 5 if y < 5 else 3)
        if name == 'back':
            if x in (1, 6):  # Pipes at the sides of a plate.
                return tone('brass', 4) if y in (2, 7) else tone('copper', 4 if x == 1 else 3)
            if x in (0, 7):
                return tone('leather', 2)
            if 3 <= x <= 4 and y in (3, 5, 7):
                return tone('iron', 0)
            return plate('iron', x - 2, y - 1, 4, 8)
        return tone('brass', 3) if y in (3, 7) and x in (1, 2) else tone('leather', 1 if y in (4, 8) else 3 if x in (1, 2) else 2)

    def shoulder(name, x, y, w, h):
        if name == 'bottom':
            return None
        if name == 'top':
            return tone('brass', 4) if (x, y) in ((1, 1), (2, 1)) else plate('copper', x, y, 4, 4)
        if y < 3:
            return tone('copper', (4, 3, 2)[y] - (x == 3))
        if y == 3:
            return tone('brass', 4 if x % 2 == 0 else 3)
        if y == 4:
            return tone('iron', 3 - (x == 3))
        if y == 5:
            return tone('iron', 1)
        if y == 7 or y == 10:
            return tone('brass', 4 - (y == 10) - (x == 3))
        return tone('leather', 3 - (x in (0, 3))) if y in (8, 9) else None

    def boot(name, x, y, w, h):
        if name == 'top' or name != 'bottom' and y < 7:
            return None
        if name == 'bottom' or y == 11:
            return tone('leather', 1)
        if y == 7:
            return tone('brass', 4 - (x == 3))
        if y == 10 or name == 'front' and y == 9:  # The toe cap.
            return tone('copper', (4 if y == 9 else 3) - (x == 3))
        return tone('green', 3) if name in ('left', 'right') and (x, y) == (1, 8) else plate('iron', x, y - 8, 4, 2)

    def belt(name, x, y, w, h):
        if name in ('top', 'bottom') or y < 7:
            return None
        if name == 'front' and 3 <= x <= 4 and y in (7, 8):
            return tone('brass', 4 if y == 7 else 3)
        return tone('leather', (4, 2)[y - 7]) if y < 9 else plate('copper' if x // 2 % 2 else 'iron', x % 2, y - 9, 2, 3)

    def leg(name, x, y, w, h):
        if name == 'top':
            return tone('leather', 2)
        if name == 'bottom' or y > 8:
            return None
        if y < 3:
            return plate('copper', x, y, 4, 3) if name in ('left', 'right') else tone('leather', 3 - (x in (0, 3)))
        if y < 6:
            if name == 'front':
                return tone('brass', 4) if y == 4 and x == 1 else plate('iron', x, y - 3, 4, 3)
            return tone('leather', 1 if y == 4 else 2)
        return tone('brass', 3 + (x % 2 == 0)) if y == 6 else plate('copper' if name in ('front', 'back') else 'iron', x, y - 7, 4, 2)

    if inner:
        brush.wrap(out, 16, 16, 8, 12, 4, belt)
        brush.wrap(out, 0, 16, 4, 12, 4, leg)
    else:
        brush.wrap(out, 0, 0, 8, 8, 8, helmet)
        brush.wrap(out, 16, 16, 8, 12, 4, cuirass)
        brush.wrap(out, 40, 16, 4, 12, 4, shoulder)
        brush.wrap(out, 0, 16, 4, 12, 4, boot)
    return out


# What each box of GadgetLayer is made of: u, v, width, height, depth, material of robot_art.
WORN = ((0, 0, 3, 8, 3, 'pipe'), (0, 12, 2, 2, 2, 'dark'), (12, 0, 8, 1, 1, 'brass'), (12, 4, 6, 6, 1, 'armour'), (40, 0, 1, 8, 1, 'steel'),
        (46, 0, 2, 2, 3, 'brass'), (28, 4, 3, 3, 2, 'lamp'), (28, 10, 3, 3, 1, 'gauge'), (38, 10, 1, 1, 1, 'brass'),
        (0, 18, 7, 5, 1, 'porthole'), (16, 18, 4, 4, 2, 'pipe'), (30, 18, 2, 5, 2, 'pipe'), (40, 18, 4, 4, 1, 'red'), (50, 18, 1, 4, 3, 'leather'),
        (0, 26, 7, 9, 4, 'canvas'), (24, 26, 5, 4, 2, 'leather'), (24, 34, 8, 2, 2, 'red'))
# The same for MachineRenderers.
MACHINES = ((0, 0, 6, 3, 6, 'boiler'), (24, 0, 3, 2, 3, 'dark'), (36, 0, 2, 9, 2, 'steel'), (44, 0, 3, 1, 4, 'brass'),
            (0, 12, 6, 5, 8, 'red_plate'), (28, 12, 2, 2, 7, 'steel'), (46, 12, 3, 3, 2, 'brass'), (0, 26, 3, 3, 3, 'pipe'), (12, 26, 2, 4, 4, 'chest'),
            (24, 26, 2, 2, 1, 'lamp'), (0, 40, 1, 1, 5, 'steel'), (14, 40, 2, 2, 2, 'brass'), (24, 40, 1, 3, 1, 'steel'), (30, 40, 1, 1, 2, 'steel'),
            (0, 48, 8, 2, 8, 'boiler'), (32, 48, 3, 1, 3, 'red'), (44, 48, 1, 1, 1, 'brass'))


def fabric(put, w, h, base, rng, straps):
    for y in range(h):
        for x in range(w):
            edge = x in (0, w - 1) or y in (0, h - 1)
            put(x, y, ra.mul(base, (0.72 if edge else 1.04 - 0.02 * y) * rng.uniform(0.94, 1.05)))
    if straps and w > 5 and h > 5:
        for x in (1, w - 2):
            for y in range(h):
                put(x, y, ra.mul(ra.COMMON['leather'], 1.0 if y % 3 else 0.75))
            put(x, 3, ra.COMMON['brass'])


def sheet(boxes):
    image = Image.new('RGBA', (64, 64))
    for u, v, w, h, d, part in boxes:
        for name, x, y, fw, fh in faces(u, v, w, h, d):
            put, rng = painter(image, x, y), dice(part + name)
            if part in ('canvas', 'leather'):
                fabric(put, fw, fh, ra.COMMON[part], rng, part == 'canvas')
                continue
            ra.paint_face('brass' if part == 'porthole' else part, name, fw, fh, put, lambda *_: None, rng, dict(METAL, pipe=COPPER))
            if part == 'porthole' and name == 'front':  # A window of thick glass behind two bars.
                for a in range(1, fw - 1):
                    for b in range(1, fh - 1):
                        put(a, b, ra.COMMON['dark'] if a in (2, 4) else (150, 206, 214) if (a + b) % 4 else (214, 240, 240))
    return image


ICONS = {
    'helmet_lamp': ("................", "......kkkk......", ".....kygggk.....", "....kkkkkkkk....", "...kyggggggbk...", "...kgywwyyegk...", "...kgwwyyyegk...",
                    "...kgwyyyeegk...", "...kgyyyeeegk...", "...kgyyeeeegk...", "...kyggggggbk...", "....kkkkkkkk....", "..krBrkddkrBrk..", ".krBk.kkkk.kBrk.",
                    ".kkk........kkk.", "................"),
    'spy_goggles': ("................", "................", "................", "................", "..kkkkk..kkkkk..", ".kyggggkkyggggk.", "kBgSwsgkkgSwsgBk",
                    "kBgwSsgyygwSsgBk", "kBgSssgbbgSssgBk", "kBgssRgkkgssRgBk", ".kbgggbkkbgggbk.", "..kkkkk..kkkkk..", "................", "................",
                    "................", "................"),
    'jetpack': ("................", "...kkkk..kkkk...", "..kccork.kccork.", "..kcwork.kcwork.", "..kcoork.kcoork.", ".kyggggggggggbk.", "..kcoork.kcoork.",
                "..kcoorkkkcoork.", "..kcoorkBkcoork.", ".kyggggggggggbk.", "..kcoork.kcoork.", "..kkkkkk.kkkkkk.", "...kddk...kddk..", "..kddddk.kddddk.",
                "...eyye...eyye..", "....ee.....ee..."),
    'reinforced_plates': ("................", "..kkkkkkkkkkkk..", ".kwwllllllllmmk.", ".kwyllllllllydk.", ".kwllkkkkkkllmk.", ".kllkcccooorkmk.", ".kllkccooorrkmk.",
                          ".kllkcooyorrkmk.", ".kllkcooborrkdk.", ".kllkooorrrrkdk.", ".klmmkkkkkkmmdk.", ".klymmmmmmmmydk.", ".kmmmmmddddddk..", "..kkkkkkkkkkk...",
                          "................", "................"),
    'mending_arm': ("................", ".........kkk.kk.", "........kSsk.kSk", "........kSk...kk", "........kSsk.kSk", ".......kgSSkkSsk", "......kygbSSSsk.",
                    ".....kSkbkkkkk..", "....kSsk........", "...kSsk.........", "..kygk..........", ".kygybk.........", ".kgybbk.........", "kmmddddk........",
                    "kkkkkkkk........", "................"),
    'leg_pistons': ("................", "..kkkkk..kkkkk..", "..kyggk..kyggk..", "..kccok..kccok..", "..kcork..kcork..", "..kcork..kcork..", "..kyggk..kyggk..",
                    "...kSk....kSk...", "...kSk....kSk...", "...kSk....kSk...", "...kSk....kSk...", "..kyggk..kyggk..", "..klmdk..klmdk..", "..kkkkk..kkkkk..",
                    "................", "................"),
    'boot_springs': ("................", "...kkkkkkkkkk...", "...klllmmmddk...", "...kkkkkkkkkk...", "....kSSSSssk....", ".....kkkkkk.....", "....kSSSSssk....",
                     ".....kkkkkk.....", "....kSSSSssk....", ".....kkkkkk.....", "....kSSSSssk....", "...kkkkkkkkkk...", "..kcccooooorrk..", "..kkkkkkkkkkkk..",
                     "................", "................"),
    'scrap_magnet': ("................", "..kkkk....kkkk..", "..kwSk....kwSk..", "..kSsk....kSsk..", "..kkkk....kkkk..", "..kcok....kcok..", "..kcok....kcok..",
                     "..kcok....kcrk..", "..kcork..kcork..", "...kcorkkcork...", "...kccoooorrk...", "....kcooorrk....", ".....kkggkk.....", "......kbbk......",
                     "......kkkk......", "................"),
    'rivet_gun': ("................", "................", "................", "...........kkkk.", ".kkkkkkkkkkcork.", "kSsyllmmmmgcork.", "kksgmmmmddgcork.",
                  ".kkkkkkkkkgoork.", "......kSk.kgbk..", ".....kSsk.kBnk..", ".....kkk.kBnk...", ".........kBnk...", "........kBnk....", "........kkkk....",
                  "................", "................"),
    'hand_drill': ("................", ".kk.............", "kSskk...........", "kSssSkk.........", ".kSwssSkkk......", ".kssSwssgyk.....", "..kSssSgybkk....",
                   "...kSsgybkcok...", "...kkgybkcork...", "....kybkcoorkkk.", ".....kkcoorkBnk.", "......koorkBnk..", ".......kkkBnk...", ".........kBk....",
                   "..........k.....", "................"),
    'steam_bomb': ("................", "......kkkk......", ".....kRRRRk.....", "......kggk......", ".....kkkkkk.....", "....kccooork....", "...kcwcoooork...",
                   "...kccoooorrk...", "..kyggggggggbk..", "..kcoookkoorrk..", "..kcookwwkorrk..", "..kcoookkoorrk..", "..kyggggggggbk..", "...kcoooorrk....",
                   "....kkkkkkkk....", "................"),
    'diving_helmet': ("......kkkk......", "....kkyggbkk....", "...kclggggork...", "..kclcooooork...", "..kckkkkkkork...", ".kkkygggggbkkk..", ".kgkgSwwssgkgk..",
        ".kykgwwSssgkbk..", ".kykgwSsssgkbk..", ".kgkgSssssgkgk..", ".kkkygggggbkkk..", "..kckkkkkkork...", "..kcooooorrrk...", ".kygyggygggbbk..",
        ".kkkkkkkkkkkkk..", "................"),
    'safety_valve': ("................", ".....kkkkkk.....", "....kRRRRRRk....", ".....kkggkk.....", "......kgbk......", "...kkkkggkkkk...", "..kyggggggggbk..",
        "...kkkccorkkk...", ".....kcork.kkk..", ".kkkkkcorkkkok..", "kycccccooooookk.", "kyccoooooorrkSk.", ".kkkkkcorkkkk.k.", ".....kcork......",
        "....kyggbbk.....", "....kkkkkkk....."),
    'backpack': ("................", ".....kkkkkk.....", "....knkkkknk....", "...kRRRRRRRRk...", "..kRRRRRRRRRRk..", "..kkkkkkkkkkkk..", "..kwBwwllwwBmk..",
        "..kwBwwwllwBmk..", "..kwgwwwwwlgmk..", "..kwBkkkkkkBmk..", "..kwBknnnnkBmk..", "..kwBknyynkBmk..", "..klBknnnnkBdk..", "..kmBkkkkkkBdk..",
        "...kkkkkkkkkk...", "................"),
    'leg_pockets': ("................", ".kkkkkkkkkkkkkk.", ".kBBBBByyBBBBBk.", ".kkkkkkkkkkkkkk.", ".knnnnk..knnnnk.", "kknnnnkkkknnnnkk", "knnnnnnkknnnnnnk",
        "kkkkkkkkkkkkkkkk", "kBnnnnBkkBnnnnBk", "kBnyynBkkBnyynBk", "kBnggnBkkBnggnBk", "kBnnnnBkkBnnnnBk", "kBnnnnBkkBnnnnBk", "kBBBBBBkkBBBBBBk",
        ".kkkkkk..kkkkkk.", "................"),
    'climbing_claws': ("................", "................", ".kkkkkk.........", ".kcooork........", ".kcooork........", ".kyggggk........", ".kcooorkkkkk....",
        ".kllmmmmmmmdk...", ".klmmmmmmmmdkk..", ".kkkkkkkkkkkSSk.", "..kSk.kSk.kSkSk.", "..kSk.kSk.kSkkSk", "..ksk.ksk.ksk.kk", "...kk..kk..kk...",
        "................", "................"),
    'cable_hook': ("................", "............kk..", "..kkkkk....kSSk.", ".kmmmmmkkkkkSskk", ".kmSsSmkSwSSssSk", ".kmsdsmkkkkkSskk", ".kmSsSmkgbkkSSk.",
        ".kkmmmkkggbk.kk.", "..kkkkcooggk....", "....kcooorkk....", "....kkkkBnk.....", "......kBnk......", ".....kBnk.......", ".....kkk........",
        "................", "................"),
    'blowtorch': ("................", "............e...", "..........e.ye..", "..kkk...kkeyyye.", ".kRRRkkkkSkyywye", ".kkgkkSSSSkyyyye", "..kgkkkkkSkeyye.",
        ".kkkkk..kkk.ee..", ".kcork..........", ".kcwork.........", ".kcoork.........", ".kyggbk.........", ".kcoork.........", ".kcoork.........",
        "..kkkk..........", "................"),
    'tonic_injector': ("............kk..", "..........kkSSk.", ".........kSSSk..", "..........kSkk..", ".......kkkSk.k..", "......kgkSkgk...", ".....kwRRkgk....",
        "....kwRRRRk.....", "...kwRRRRk......", "...kgRRRk.......", "....kgRk........", "...kSkgk........", "..kSkkk.........", ".kSk............",
        ".kk.............", "................"),
    'steam_mine': ("................", "................", "................", "................", "......kkkk......", ".....kRRRRk.....", "...kkkkkkkkkk...",
        "..kyccccoooobk..", ".kclcwccoooorrk.", ".kccccyggbooork.", ".kccooyggboorrk.", ".kkccooooorrrkk.", ".kgkkkkkkkkkkgk.", "..kyggggggggbk..",
        "...kkkkkkkkkk...", "................"),
    'rivet_turret': ("................", "..kkkk..........", "..kcok..........", ".kkkkkkkkk......", ".kRRRRRRRkkkkkkk", ".kRyyRRRRkSSSSgk", ".kRyeRRRRkssssbk",
        ".kRRRRRRRkkkkkkk", ".kkkkkkkkk......", "....kddk........", "...kclork.......", "..kkkkkkkk......", ".kSkkkSkkSk.....", "kSk..kSk.kSk....",
        "kSk..kSk..kSk...", "kkk..kkk..kkk..."),
}
HANDHELD = ('hand_drill', 'tonic_injector')
GUNS = ('rivet_gun', 'cable_hook', 'blowtorch')
GUN = {'thirdperson_righthand': {'rotation': [0, 90, 0], 'translation': [0, 3, 1], 'scale': [0.7, 0.7, 0.7]},
       'thirdperson_lefthand': {'rotation': [0, -90, 0], 'translation': [0, 3, 1], 'scale': [0.7, 0.7, 0.7]},
       'firstperson_righthand': {'rotation': [0, 95, 0], 'translation': [1.1, 3.2, 1.1], 'scale': [0.68, 0.68, 0.68]},
       'firstperson_lefthand': {'rotation': [0, -85, 0], 'translation': [1.1, 3.2, 1.1], 'scale': [0.68, 0.68, 0.68]}}


def icons():
    made = scrap_icons()
    for name, rows in ICONS.items():
        assert len(rows) == 16 and all(len(row) == 16 for row in rows), (name, [(i, len(r)) for i, r in enumerate(rows) if len(r) != 16], len(rows))
        image = made[name] = Image.new('RGBA', (16, 16))
        for y, row in enumerate(rows):
            for x, ink in enumerate(row):
                if ink != '.':
                    image.putpixel((x, y), ra.INKS[ink] + (255,))
    for name, image in made.items():
        image.save(os.path.join(ra.ASSETS, 'textures/item', name + '.png'))
        model = {'parent': 'minecraft:item/' + ('handheld' if name in HANDHELD else 'generated'), 'textures': {'layer0': 'medievalrpg:item/' + name}}
        if name in GUNS:
            model['display'] = GUN
        with open(os.path.join(ra.ASSETS, 'models/item', name + '.json'), 'w') as f:
            json.dump(model, f, indent=2)
            f.write('\n')
    return made


def bench():
    made = {}
    for name, part in (('top', None), ('wood', 'wood'), ('metal', 'dark'), ('copper', None), ('scrap', None)):
        image = made[name] = Image.new('RGBA', (16, 16))
        put, rng = painter(image, 0, 0), dice('bench ' + name)
        if name == 'top':
            ra.staves(put, 16, 16, rng, METAL['wood'])
            rim = painter(image, 0, 0, lambda x, y: x in (0, 15) or y in (0, 15))
            ra.plate(rim, 16, 16, COPPER, rng, METAL, rivets=False)
            for x, y in ((0, 0), (15, 0), (0, 15), (15, 15), (7, 0), (7, 15), (0, 7), (15, 7)):
                put(x, y, ra.mul(COPPER, 1.4))
            for x, y in ((4, 9), (5, 10), (6, 10), (10, 5), (11, 5), (11, 6), (9, 11)):  # Scratches and burns.
                put(x, y, ra.mul(METAL['wood'], 0.5))
        elif name == 'scrap':
            for y in range(0, 16, 4):
                for x in range(0, 16, 4):
                    cell = painter(image, x, y)
                    ra.plate(cell, 4, 4, rng.choice([IRON, COPPER, DULL, DARK_COPPER]), rng, dict(METAL, rust=0.3), rivets=False)
        elif name == 'copper':
            ra.plate(put, 16, 16, COPPER, rng, METAL)
        else:
            ra.paint_face(part, 'front', 16, 16, put, lambda *_: None, rng, METAL)
        image.save(os.path.join(ra.ASSETS, 'textures/block', 'gadget_bench_%s.png' % name))
    return made


def stove():
    """A little iron stove: its textures, its model with the fire out and lit, and the model in the hand."""
    made = {}
    for name in ('side', 'top', 'front', 'front_lit', 'pipe'):
        image = made[name] = Image.new('RGBA', (16, 16))
        put, rng = painter(image, 0, 0), dice('stove ' + name.split('_')[0])
        if name == 'pipe':
            ra.tube(put, 16, 16, COPPER, rng, METAL)
        else:
            ra.plate(put, 16, 16, ra.COMMON['dark'] if name != 'top' else DULL, rng, dict(METAL, plates=[ra.COMMON['dark']], rust=0.06, verdigris=0))
        if name.startswith('front'):
            for x in range(4, 12):
                for y in range(7, 13):
                    if x in (4, 11) or y in (7, 12):
                        put(x, y, ra.mul(ra.COMMON['brass'], 1.1 if y == 7 else 0.85))
                    elif x % 2:
                        put(x, y, ra.COMMON['dark'])
                    else:
                        put(x, y, rng.choice(((255, 150, 40), (255, 200, 80), (240, 104, 24))) if name == 'front_lit' else (24, 18, 18))
        image.save(os.path.join(ra.ASSETS, 'textures/block', 'camp_stove_%s.png' % name))

    def box(x0, y0, z0, x1, y1, z1, sides, top, front=None):
        each = {n: {'texture': front if front and n == 'north' else sides} for n in ('north', 'south', 'east', 'west')}
        return {'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': dict(each, up={'texture': top}, down={'texture': top})}

    for lit in ('', '_lit'):
        model = {'parent': 'minecraft:block/block', 'textures': dict({k: 'medievalrpg:block/camp_stove_' + k for k in ('side', 'top', 'pipe')},
                                                                     front='medievalrpg:block/camp_stove_front' + lit, particle='medievalrpg:block/camp_stove_side'),
                 'elements': [box(3, 2, 3, 13, 10, 13, '#side', '#top', '#front'), box(2, 10, 2, 14, 11, 14, '#top', '#top'),
                              box(6, 11, 6, 10, 16, 10, '#pipe', '#side')]
                 + [box(x, 0, z, x + 2, 2, z + 2, '#top', '#top') for x in (3, 11) for z in (3, 11)]}
        with open(os.path.join(ra.ASSETS, 'models/block', 'camp_stove%s.json' % lit), 'w') as f:
            json.dump(model, f, indent=2)
            f.write('\n')
    with open(os.path.join(ra.ASSETS, 'models/item', 'camp_stove.json'), 'w') as f:
        json.dump({'parent': 'medievalrpg:block/camp_stove'}, f, indent=2)
        f.write('\n')
    turns = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
    states = {'facing=%s,lit=%s' % (way, lit): dict({'model': 'medievalrpg:block/camp_stove' + ('_lit' if lit == 'true' else '')}, **({'y': turn} if turn else {}))
              for way, turn in turns.items() for lit in ('false', 'true')}
    with open(os.path.join(ra.ASSETS, 'blockstates', 'camp_stove.json'), 'w') as f:
        json.dump({'variants': states}, f, indent=2)
        f.write('\n')
    return made


def main():
    armour = os.path.join(ra.ASSETS, 'textures/models/armor')
    os.makedirs(armour, exist_ok=True)
    layers = [armour_layer(False), armour_layer(True)]
    for i, layer in enumerate(layers):
        layer.save(os.path.join(armour, 'scrap_layer_%d.png' % (i + 1)))
    sheets = []
    for name, boxes in (('gadgets', WORN), ('gadget_machines', MACHINES)):
        sheets.append(sheet(boxes))
        sheets[-1].save(os.path.join(ra.ASSETS, 'textures/entity', name + '.png'))
    pictures = list(icons().values()) + list(bench().values()) + list(stove().values())
    rows = (len(pictures) + 7) // 8
    page = Image.new('RGBA', (8 * 72, rows * 72 + 132 + 264), (139, 139, 139, 255))
    for i, image in enumerate(pictures):
        big = image.resize((64, 64), Image.NEAREST)
        page.paste(big, (i % 8 * 72 + 4, i // 8 * 72 + 4), big)
    for i, image in enumerate(layers + sheets):
        big = image.resize((256, image.height * 4), Image.NEAREST)
        page.paste(big, (i % 2 * 264 + 4, rows * 72 + i // 2 * 132), big)
    page.save(os.path.join(rm.ART, 'previews', 'gadgets.png'))


if __name__ == '__main__':
    main()
