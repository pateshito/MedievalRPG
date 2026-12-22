"""The scrap armour, the gadgets of the gnomes, their tools and their bench: textures, icons and models of items.

It paints with the materials of the steam robot (tools/robot_art.py), so everything looks cut from the same scrap. It writes:

  textures/models/armor/scrap_layer_1.png, _2.png    the armour as it is worn (vanilla 64 x 32 layout)
  textures/entity/gadgets.png                        the gadgets over the armour; same boxes as client/GadgetLayer.java
  textures/item/*.png, models/item/*.json            armour, gadgets and tools
  textures/block/gadget_bench_*.png                  the bench (its model is written by hand)
  art/blockbench/previews/gadgets.png                every icon, larger, and the armour textures

Run from the project root: python3 tools/gadget_art.py
"""
import json, os, random, zlib
from PIL import Image

import race_models as rm
import robot_art as ra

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


def faces(u, v, w, h, d):
    """The faces of a box in the vanilla layout, as (name, x, y, width, height)."""
    return (('top', u + d, v, w, d), ('bottom', u + d + w, v, w, d), ('right', u, v + d, d, h), ('front', u + d, v + d, w, h),
            ('left', u + d + w, v + d, d, h), ('back', u + 2 * d + w, v + d, w, h))


def armour_layer(inner):
    image = Image.new('RGBA', (64, 32))

    def box(part, u, v, w, h, d, metals, keep):
        for i, (name, x, y, fw, fh) in enumerate(faces(u, v, w, h, d)):
            ra.plate(painter(image, x, y, lambda a, b, n=name: keep(n, a, b)), fw, fh, metals[i % len(metals)], dice(part + name), METAL)

    if inner:
        # Trousers: a belt on the body and plates down to the shins.
        box('belt', 16, 16, 8, 12, 4, [DARK_COPPER], lambda n, x, y: n not in ('top', 'bottom') and y >= 7)
        box('leg', 0, 16, 4, 12, 4, [IRON, COPPER, DULL], lambda n, x, y: n == 'top' or n != 'bottom' and y < 9)
        for x in range(16, 40):
            image.putpixel((x, 28), ra.mul(COPPER, 1.2) + (255,))
        for x, y in ((23, 28), (24, 28), (23, 29), (24, 29)):
            image.putpixel((x, y), ra.COMMON['brass'] + (255,))
        return image

    def helmet(n, x, y):
        if n == 'bottom':
            return False
        return y < 4 or x in (0, 7) and y < 7 if n == 'front' else y < 7

    box('head', 0, 0, 8, 8, 8, [COPPER, IRON, DULL, IRON], helmet)
    for name, x, y, w, h in faces(0, 0, 8, 8, 8):  # A copper rim round the brow.
        if name not in ('top', 'bottom'):
            for a in range(w):
                image.putpixel((x + a, y + 3), ra.mul(COPPER, 1.18 if a % 3 else 0.8) + (255,))
    box('chest', 16, 16, 8, 12, 4, [IRON, DULL, COPPER, IRON], lambda n, x, y: n != 'bottom' and not (n == 'front' and y < 1 and 2 <= x <= 5))
    for y in range(20, 32):  # A strap of copper down the breast, and a brass plate where it crosses the belt.
        image.putpixel((22, y), ra.mul(COPPER, 1.1 if y % 3 else 0.7) + (255,))
    for x in range(16, 40):
        image.putpixel((x, 29), ra.mul(DARK_COPPER, 1.15 if x % 4 else 0.75) + (255,))
    box('shoulder', 40, 16, 4, 12, 4, [COPPER, DULL, IRON], lambda n, x, y: n == 'top' or n != 'bottom' and y < 5)
    box('boot', 0, 16, 4, 12, 4, [DULL, IRON, DARK_COPPER], lambda n, x, y: n == 'bottom' or n != 'top' and y >= 8)
    return image


# What each box of GadgetLayer is made of: u, v, width, height, depth, material of robot_art.
WORN = ((0, 0, 3, 8, 3, 'pipe'), (0, 12, 2, 2, 2, 'dark'), (12, 0, 8, 1, 1, 'brass'), (12, 4, 6, 6, 1, 'armour'), (40, 0, 1, 8, 1, 'steel'),
        (46, 0, 2, 2, 3, 'brass'), (28, 4, 3, 3, 2, 'lamp'), (28, 10, 3, 3, 1, 'gauge'), (38, 10, 1, 1, 1, 'brass'))


def worn():
    image = Image.new('RGBA', (64, 32))
    for u, v, w, h, d, part in WORN:
        for name, x, y, fw, fh in faces(u, v, w, h, d):
            ra.paint_face(part, name, fw, fh, painter(image, x, y), lambda *_: None, dice(part + name), dict(METAL, pipe=COPPER))
    return image


ICONS = {
    'scrap_helmet': ("................", "................", "................", "....kkkkkkkk....", "...kcllmmlock...", "..kclwlmmllook..", "..kclllmmlmmok..",
                     "..kyggyggyggbk..", "..kocddkkddork..", "..koodk..kdork..", "..kmmdk..kdmdk..", "..kkmdk..kdmkk..", "...kkkk..kkkk...", "................",
                     "................", "................"),
    'scrap_chestplate': ("................", "..kkkk....kkkk..", ".kcoork..koorrk.", ".kccoork.kloork.", "kclooomkkmloorrk", "kcokllmcommmkrok", ".kk.kllmcomdkkk.",
                         "....klwlcomdk...", "....kllmcodmk...", "....klymcoydk...", "....kllmcommk...", "....kggybbggk...", "....krmmcomdk...", "....kddmcoddk...",
                         ".....kkkkkkk....", "................"),
    'scrap_leggings': ("................", "...kkkkkkkkkk...", "...kgggyyggbk...", "...kcoommmorrk..", "...kcoolmmorrk..", "...kcllkkmmork..", "...kcllk.kmmdk..",
                       "...klylk.kmydk..", "...kllmk.kmmdk..", "...kcook.korrk..", "...kcoork.korrk.", "...kllmk.kmmdk..", "...klmdk.kmddk..", "...kkkkk.kkkkk..",
                       "................", "................"),
    'scrap_boots': ("................", "................", "................", "..kkkk....kkkk..", "..kcork..kcork..", "..kcork..kcork..", "..klmdk..klmdk..",
                    "..klmdk..klmdk..", "..kggbkk.kggbkk.", ".klllmdkklllmdk.", ".kcccorkkcccork.", ".kddddkkkddddkk.", ".kkkkkk..kkkkkk.", "................",
                    "................", "................"),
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
}
HANDHELD = ('hand_drill',)
GUN = {'thirdperson_righthand': {'rotation': [0, 90, 0], 'translation': [0, 3, 1], 'scale': [0.7, 0.7, 0.7]},
       'thirdperson_lefthand': {'rotation': [0, -90, 0], 'translation': [0, 3, 1], 'scale': [0.7, 0.7, 0.7]},
       'firstperson_righthand': {'rotation': [0, 95, 0], 'translation': [1.1, 3.2, 1.1], 'scale': [0.68, 0.68, 0.68]},
       'firstperson_lefthand': {'rotation': [0, -85, 0], 'translation': [1.1, 3.2, 1.1], 'scale': [0.68, 0.68, 0.68]}}


def icons():
    made = {}
    for name, rows in ICONS.items():
        assert len(rows) == 16 and all(len(row) == 16 for row in rows), (name, [(i, len(r)) for i, r in enumerate(rows) if len(r) != 16], len(rows))
        image = made[name] = Image.new('RGBA', (16, 16))
        for y, row in enumerate(rows):
            for x, ink in enumerate(row):
                if ink != '.':
                    image.putpixel((x, y), ra.INKS[ink] + (255,))
        image.save(os.path.join(ra.ASSETS, 'textures/item', name + '.png'))
        model = {'parent': 'minecraft:item/' + ('handheld' if name in HANDHELD else 'generated'), 'textures': {'layer0': 'medievalrpg:item/' + name}}
        if name == 'rivet_gun':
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


def main():
    armour = os.path.join(ra.ASSETS, 'textures/models/armor')
    os.makedirs(armour, exist_ok=True)
    layers = [armour_layer(False), armour_layer(True)]
    for i, layer in enumerate(layers):
        layer.save(os.path.join(armour, 'scrap_layer_%d.png' % (i + 1)))
    over = worn()
    over.save(os.path.join(ra.ASSETS, 'textures/entity/gadgets.png'))
    pictures = list(icons().values()) + list(bench().values())
    page = Image.new('RGBA', (8 * 72, 3 * 72 + 264), (139, 139, 139, 255))
    for i, image in enumerate(pictures):
        big = image.resize((64, 64), Image.NEAREST)
        page.paste(big, (i % 8 * 72 + 4, i // 8 * 72 + 4), big)
    for i, image in enumerate(layers + [over]):
        big = image.resize((256, 128), Image.NEAREST)
        page.paste(big, (i % 2 * 264 + 4, 3 * 72 + i // 2 * 132), big)
    page.save(os.path.join(rm.ART, 'previews', 'gadgets.png'))


if __name__ == '__main__':
    main()
