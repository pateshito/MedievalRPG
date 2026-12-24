"""The token, the dishes and the stall of the village feasts (npc/FestivalGoods.java).

Run from the project root: python3 tools/festival_art.py. A sheet with everything larger goes to build/previews/festival.png.
"""
import json, os, random
from PIL import Image

from hall_art import dump
from royal_art import ASSETS, picture, poly
from skill_icons import ball, beam, blob, disk, group, path

MOD = 'medievalrpg:'


def dots(cells, tone, level):
    return blob(set(cells), tone, level)


def plate(y=12):
    return poly([(1, y), (15, y), (12.5, y + 3), (3.5, y + 3)], 't', 3)


ITEMS = {
    # A wooden coin with a ribbon and a star.
    'festival_token': [poly([(4, 8), (7, 9), (5, 15.4), (2.6, 13.8)], 'r', 3), poly([(12, 8), (9, 9), (11, 15.4), (13.4, 13.8)], 'r', 2), ball(8, 6.6, 5.6, 'w'), disk(8, 6.6, 4.3, 'w', 3),
                       dots([(8, 3), (7, 4), (8, 4), (5, 6), (6, 6), (7, 6), (8, 6), (9, 6), (10, 6), (6, 7), (7, 7), (8, 7), (9, 7), (6, 8), (9, 8), (7, 5), (8, 5)], 'g', 4)],
    'harvest_pie': [plate(), poly([(2, 12), (3.6, 6.4), (8, 4.4), (12.4, 6.4), (14, 12)], 'g', 2), poly([(3.4, 10), (4.4, 7), (8, 5.4), (11.6, 7), (12.6, 10)], 'g', 3), dots([(5, 8), (7, 7), (9, 7), (11, 8), (6, 10), (8, 9), (10, 10)], 'r', 3)],
    'moonpetal_tart': [plate(), poly([(2, 12), (3, 8), (13, 8), (14, 12)], 'w', 3), disk(8, 7.4, 5.2, 'b', 4), dots([(5, 6), (8, 5), (11, 6), (6, 8), (10, 8), (8, 8)], 'j', 4), dots([(5, 7), (8, 6), (11, 7)], 'g', 4)],
    'anvil_stout': [poly([(3, 4), (11, 4), (10.4, 15), (3.6, 15)], 'w', 2), beam((3, 7), (11, 7), 0.5, 't'), beam((3.4, 12.4), (10.8, 12.4), 0.5, 't'), path([(11, 6), (14, 6.4), (14, 11), (11, 12)], 1.4, 't'),
                    ball(5, 3.4, 2.2, 'b'), ball(8.4, 2.8, 2.3, 'b'), ball(10.4, 4, 1.6, 'b')],
    'summit_roast': [plate(), ball(7.4, 7.6, 5, 'o'), ball(5.8, 6, 2, 'g'), beam((11, 9), (15, 5), 1, 'b'), ball(15, 4.4, 1.3, 'b'), dots([(5, 10), (8, 11), (10, 9)], 'w', 1)],
    'popping_fritters': [plate(), ball(4.6, 9.6, 2.8, 'g'), ball(11, 9.6, 2.8, 'g'), ball(7.8, 6.4, 2.9, 'o'), dots([(7, 1), (4, 3), (12, 3), (13, 6), (2, 6)], 'r', 4), dots([(8, 2), (3, 4), (11, 4)], 'g', 4)],
    'spark_candy': [beam((8, 9), (8, 15.4), 0.7, 'b'), ball(8, 6, 5, 'a'), path([(8, 2.6), (11, 5), (9, 9), (5.4, 7.4), (7, 5)], 1, 'b'), dots([(2, 2), (14, 3), (2, 10), (14, 9)], 'g', 4)],
    'ember_skewer': [beam((1.4, 14.6), (14.6, 1.4), 0.6, 'w'), ball(4.6, 11.4, 2.5, 'r'), ball(8, 8, 2.5, 'o'), ball(11.4, 4.6, 2.5, 'r'), dots([(4, 11), (8, 7), (11, 4)], 'g', 4), dots([(6, 13), (10, 9), (13, 6)], 'o', 4)],
    'smoked_river_fish': [plate(), poly([(1.6, 8), (5, 5), (10, 5), (13, 8), (10, 11), (5, 11)], 'o', 2), poly([(12, 8), (15.4, 4.8), (15.4, 11.2)], 'o', 1), dots([(4, 7)], 'k', 0), dots([(7, 6), (9, 6), (7, 9), (9, 9), (8, 7)], 'g', 4)],
    'shadow_mushrooms': [plate(), beam((5, 7), (5, 12), 1.1, 'b'), beam((11, 9), (11, 12), 0.9, 'b'), poly([(1.4, 7.4), (2.6, 3.6), (5, 2.4), (7.6, 3.6), (8.8, 7.4)], 'm', 2), poly([(8, 9.4), (9, 6.6), (11, 5.8), (13, 6.6), (14.2, 9.4)], 'm', 3),
                         dots([(4, 4), (6, 5), (3, 6), (11, 7), (12, 8)], 'a', 4)],
}


def shade(colour, by):
    return tuple(max(0, min(255, c + by)) for c in colour)


WOOD, CLOTH, WHITE = (150, 104, 58), (190, 48, 42), (240, 228, 200)


def front():
    """Planks under a cloth that hangs from the counter in points, red and white."""
    rng = random.Random(7)
    out = Image.new('RGB', (16, 16))
    for x in range(16):
        for y in range(16):
            c = shade(WOOD, rng.randint(-7, 7) - (30 if y % 5 == 4 else 0))
            fall = 6 + (2 - abs(x % 4 - 1.5) if x % 4 in (1, 2) else 0)
            if y < fall:
                c = shade(CLOTH if x // 4 % 2 == 0 else WHITE, rng.randint(-5, 5) - y * 3 - (26 if y >= fall - 1 else 0))
            if y == 0:
                c = shade(WOOD, 34)
            out.putpixel((x, y), c)
    # A star in the middle of the boards.
    for x, y in ((7, 10), (8, 10), (5, 11), (6, 11), (7, 11), (8, 11), (9, 11), (10, 11), (6, 12), (7, 12), (8, 12), (9, 12), (6, 13), (9, 13)):
        out.putpixel((x, y), shade((236, 182, 62), -8 * (y - 10)))
    return out


def side(top=False):
    rng = random.Random(9 + top)
    out = Image.new('RGB', (16, 16))
    for x in range(16):
        for y in range(16):
            c = shade(WOOD, rng.randint(-8, 8) + (10 if top else 0) - (30 if (y if top else x) % 5 == 4 else 0))
            if top and (x in (0, 15) or y in (0, 15)):
                c = shade(WOOD, -34)
            out.putpixel((x, y), c)
    if top:  # What is for sale: apples, a loaf and a cup.
        for cx, cy, r, colour in ((4, 5, 2.2, (196, 40, 36)), (6.4, 8, 2.2, (120, 176, 56)), (11, 5, 2.6, (214, 150, 74)), (11.4, 11, 2.2, (228, 188, 70)), (4.4, 11.6, 1.8, (236, 224, 196))):
            for x in range(16):
                for y in range(16):
                    far = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
                    if far <= r:
                        out.putpixel((x, y), shade(colour, int((cx - x) * 9 + (cy - y) * 9) - (34 if far > r - 0.7 else 0)))
    return out


def main():
    sheet = []
    for name, layers in ITEMS.items():
        image = picture(layers)
        image.save('%s/textures/item/%s.png' % (ASSETS, name))
        dump('%s/models/item/%s.json' % (ASSETS, name), {'parent': 'minecraft:item/generated', 'textures': {'layer0': MOD + 'item/' + name}})
        sheet.append(image)
    for part, image in (('front', front()), ('side', side()), ('top', side(True))):
        image.save('%s/textures/block/festival_stall_%s.png' % (ASSETS, part))
        sheet.append(image)
    texture = MOD + 'block/festival_stall_'
    dump('%s/models/block/festival_stall.json' % ASSETS, {'parent': 'minecraft:block/orientable', 'textures': {'top': texture + 'top', 'front': texture + 'front', 'side': texture + 'side'}})
    dump('%s/blockstates/festival_stall.json' % ASSETS, {'variants': {'facing=' + way: {'model': MOD + 'block/festival_stall', **({'y': turn} if turn else {})}
                                                                       for way, turn in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    page = Image.new('RGB', (len(sheet) * 104, 112), (222, 202, 160))
    for i, image in enumerate(sheet):
        big = image.convert('RGBA').resize((96, 96), Image.NEAREST)
        page.paste(big, (4 + i * 104, 8), big)
    os.makedirs('build/previews', exist_ok=True)
    page.save('build/previews/festival.png')


if __name__ == '__main__':
    main()
