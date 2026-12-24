"""The wedding ring and the hearth of a family (family/FamilyItems.java).

Run from the project root: python3 tools/family_art.py. Both larger go to build/previews/family.png.
"""
import os, random
from PIL import Image

from festival_art import shade
from hall_art import dump
from royal_art import ASSETS, picture, poly
from skill_icons import arc

MOD = 'medievalrpg:'
BRICK, MORTAR, WOOD, SOOT = (150, 78, 60), (112, 96, 84), (122, 82, 46), (38, 30, 28)


def bricks(seed, stone=BRICK):
    rng = random.Random(seed)
    out = Image.new('RGB', (16, 16))
    for x in range(16):
        for y in range(16):
            seam = y % 4 == 3 or (x + (y // 4 % 2) * 4) % 8 == 7
            tint = random.Random(seed * 99 + (x + (y // 4 % 2) * 4) // 8 * 7 + y // 4).randint(-14, 14)
            out.putpixel((x, y), shade(MORTAR if seam else stone, rng.randint(-5, 5) + (0 if seam else tint + (10 if y % 4 == 0 else 0))))
    return out


def front():
    """An arch with the fire inside, under a wooden shelf with a heart."""
    rng = random.Random(3)
    out = bricks(5)
    for x in range(16):
        for y in range(3):
            out.putpixel((x, y), shade(WOOD, (24, 4, -28)[y] + rng.randint(-5, 5)))
    for x in range(16):
        for y in range(5, 16):
            if ((x - 7.5) / 5.2) ** 2 + ((min(y, 10) - 10) / 5.0) ** 2 <= 1:
                out.putpixel((x, y), shade(SOOT, rng.randint(-4, 6)))
    for x in range(4, 12):
        out.putpixel((x, 14), shade(WOOD, -20 + rng.randint(-8, 8)))
        out.putpixel((x, 15), shade(SOOT, 20 if x % 2 else 6))
    tall = {4: 1, 5: 3, 6: 5, 7: 7, 8: 6, 9: 4, 10: 3, 11: 1}
    for x, high in tall.items():
        for i in range(high):
            heat = i / 7
            out.putpixel((x, 13 - i), (255, int(236 - 170 * heat), int(120 - 100 * heat)) if i < high - 1 else (222, 84, 26))
    for x, y in ((6, 0), (9, 0), (5, 1), (6, 1), (7, 1), (8, 1), (9, 1), (10, 1), (7, 2), (8, 2)):
        out.putpixel((x, y), (196, 44, 48))
    return out


def top():
    rng = random.Random(8)
    out = bricks(6)
    for x in range(16):
        for y in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            if edge < 2:
                out.putpixel((x, y), shade(WOOD, (18 if edge == 0 else -14) + rng.randint(-5, 5)))
            elif 5 <= x <= 10 and 5 <= y <= 10:
                out.putpixel((x, y), shade(SOOT, rng.randint(-4, 8) if 5 < x < 10 and 5 < y < 10 else 26))
    return out


def main():
    band = picture([arc(8, 10, 4.4, 0, 360, 1.3, 'g'), poly([(5, 4.6), (6.6, 1.4), (9.4, 1.4), (11, 4.6), (8, 7.6)], 'r', 4), poly([(6.6, 4.4), (7.4, 2.4), (8.6, 2.4), (9.4, 4.4), (8, 6)], 'r', 5)])
    band.save('%s/textures/item/wedding_ring.png' % ASSETS)
    dump('%s/models/item/wedding_ring.json' % ASSETS, {'parent': 'minecraft:item/generated', 'textures': {'layer0': MOD + 'item/wedding_ring'}})
    sheet = [band]
    for part, image in (('front', front()), ('side', bricks(4)), ('top', top())):
        image.save('%s/textures/block/family_hearth_%s.png' % (ASSETS, part))
        sheet.append(image)
    texture = MOD + 'block/family_hearth_'
    dump('%s/models/block/family_hearth.json' % ASSETS, {'parent': 'minecraft:block/orientable', 'textures': {'top': texture + 'top', 'front': texture + 'front', 'side': texture + 'side'}})
    dump('%s/models/item/family_hearth.json' % ASSETS, {'parent': MOD + 'block/family_hearth'})
    dump('%s/blockstates/family_hearth.json' % ASSETS, {'variants': {'facing=' + way: {'model': MOD + 'block/family_hearth', **({'y': turn} if turn else {})}
                                                                      for way, turn in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    page = Image.new('RGB', (len(sheet) * 104, 112), (222, 202, 160))
    for i, image in enumerate(sheet):
        big = image.convert('RGBA').resize((96, 96), Image.NEAREST)
        page.paste(big, (4 + i * 104, 8), big)
    os.makedirs('build/previews', exist_ok=True)
    page.save('build/previews/family.png')


if __name__ == '__main__':
    main()
