"""What belongs to the villages of the players: the founding table and the drawing the builder works from.

Run from the project root: python3 tools/hold_art.py
"""
import json, math, os, random
from PIL import Image

ASSETS = 'src/main/resources/assets/medievalrpg/'
LOOT = 'src/main/resources/data/medievalrpg/loot_table/blocks/'
MOD = 'medievalrpg:'


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def save(image, name):
    path = f'{ASSETS}textures/{name}.png'
    os.makedirs(os.path.dirname(path), exist_ok=True)
    image.save(path)


def shade(colour, by):
    return tuple(max(0, min(255, int(c * by))) for c in colour[:3]) + (255,)


OAK, DARK, PAPER, INK, RED, GOLD = (122, 78, 44), (74, 46, 28), (228, 208, 160), (92, 62, 40), (150, 34, 36), (222, 172, 70)


def wood(colour, seed, planks=True):
    rnd, out = random.Random(seed), Image.new('RGBA', (16, 16))
    grain = [rnd.uniform(0.9, 1.1) for _ in range(16)]
    for y in range(16):
        for x in range(16):
            by = grain[y] + rnd.uniform(-0.05, 0.05)
            if planks and y % 5 == 4:
                by *= 0.7
            if planks and y % 5 == 0:
                by *= 1.12
            out.putpixel((x, y), shade(colour, by))
    return out


def chart():
    """A map of the land: a river, woods, some houses and the seal of the village."""
    rnd, out = random.Random(12), Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            out.putpixel((x, y), shade(PAPER, (0.82 if edge == 0 else 1) + rnd.uniform(-0.04, 0.04)))
    for x in range(1, 15):
        y = int(round(4.5 + 1.8 * math.sin(x / 2.4)))
        out.putpixel((x, y), (96, 142, 160, 255))
        if x % 3:
            out.putpixel((x, y + 1), (128, 168, 178, 255))
    for x, y in ((2, 9), (4, 10), (2, 12), (5, 13), (12, 2), (10, 1)):
        out.putpixel((x, y), (88, 120, 62, 255))
        out.putpixel((x, y + 1), (110, 82, 50, 255))
    for x, y in ((9, 9), (12, 10), (10, 12)):
        out.putpixel((x, y), (160, 54, 40, 255))
        out.putpixel((x + 1, y), (184, 74, 52, 255))
        out.putpixel((x, y + 1), INK + (255,))
        out.putpixel((x + 1, y + 1), INK + (255,))
    for x, y in ((6, 8), (7, 9), (8, 10), (6, 10), (7, 11)):
        out.putpixel((x, y), shade(INK, 1.3))
    return out


def cloth():
    """The runner that hangs over the front, with a golden tower on it."""
    rnd, out = random.Random(5), Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            by = 1 + rnd.uniform(-0.05, 0.05) - (0.12 if x % 4 == 3 else 0)
            out.putpixel((x, y), shade(GOLD if y in (0, 11) or x in (0, 9) else RED, by))
    rows = ['x.xx.x', 'xxxxxx', '.xxxx.', '.x..x.', '.x..x.', '.xxxx.']
    for j, row in enumerate(rows):
        for i, c in enumerate(row):
            if c == 'x':
                out.putpixel((2 + i, 3 + j), shade(GOLD, 1.08 - 0.04 * j))
    return out


def plain(colour, seed, light=0.0):
    rnd, out = random.Random(seed), Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            out.putpixel((x, y), shade(colour, 1.1 - 0.02 * y + rnd.uniform(-0.05, 0.05) + light))
    return out


def box(a, b, texture, uv=None, faces='north east south west up down', turn=None):
    w, h, d = (min(16, b[i] - a[i]) for i in range(3))
    size = {'north': (w, h), 'south': (w, h), 'east': (d, h), 'west': (d, h), 'up': (w, d), 'down': (w, d)}
    out = {'from': list(a), 'to': list(b), 'faces': {f: {'uv': (uv or {}).get(f, [0, 0, *size[f]]), 'texture': '#' + texture} for f in faces.split()}}
    if turn:
        out['rotation'] = turn
    return out


def table():
    parts = [
        # Four turned legs, a rail and the board.
        *[box((x, 0, z), (x + 3, 11, z + 3), 'dark') for x in (1, 12) for z in (1, 12)],
        *[box((x - 0.5, 3, z - 0.5), (x + 3.5, 4, z + 3.5), 'oak') for x in (1, 12) for z in (1, 12)],
        box((4, 2, 7), (12, 4, 9), 'dark'), box((2, 2, 4), (4, 4, 12), 'dark'), box((12, 2, 4), (14, 4, 12), 'dark'),
        box((2, 9, 2), (14, 11, 14), 'oak'),
        box((0, 11, 0), (16, 13, 16), 'oak', {'up': [0, 0, 16, 16]}),
        # The map, held down at its corners.
        box((2, 13, 3), (13, 13.2, 13), 'chart', {'up': [0, 0, 16, 16]}),
        box((1.4, 13, 3), (2.6, 14.1, 13), 'paper'),
        # The runner over the front.
        box((3, 5, -0.15), (13, 13.1, 0.05), 'cloth', {'north': [0, 0, 10, 12], 'south': [0, 0, 10, 12]}),
        box((3, 13, -0.15), (13, 13.1, 2.6), 'cloth', {'up': [1, 1, 9, 2]}),
        # A candle, an inkwell with its quill and the seal.
        box((13.2, 13, 1.2), (15.4, 13.5, 3.4), 'brass'), box((13.7, 13.5, 1.7), (14.9, 16, 2.9), 'wax'),
        box((14.1, 16, 2.1), (14.5, 17, 2.5), 'flame'),
        box((13.3, 13, 10.5), (15.3, 14.6, 12.5), 'ink'),
        box((14.2, 14.2, 11.3), (14.6, 18.6, 11.7), 'paper', turn={'origin': [14.4, 14.2, 11.5], 'axis': 'z', 'angle': -22.5}),
        box((10.4, 13.2, 10.6), (12.2, 13.9, 12.4), 'cloth', {f: [2, 1, 4, 3] for f in ('up', 'north', 'south', 'east', 'west', 'down')}),
    ]
    textures = {name: MOD + 'block/founding_table_' + name for name in ('oak', 'dark', 'chart', 'cloth', 'brass', 'wax', 'flame', 'ink', 'paper')}
    return {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'textures': {'particle': textures['oak'], **textures}, 'elements': parts}


def drawing():
    """A rolled drawing of a house, in white over blue."""
    rnd, out = random.Random(3), Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for x in range(2, 14):
        for y in range(3, 14):
            out.putpixel((x, y), shade((52, 88, 138), 1 + rnd.uniform(-0.05, 0.05) - 0.012 * y))
    for x in range(1, 15):
        for y, by in ((2, 1.1), (3, 0.85), (13, 1.05), (14, 0.8)):
            out.putpixel((x, y), shade(PAPER, by))
    for x in (1, 14):
        out.putpixel((x, 2), shade(INK, 1.2))
        out.putpixel((x, 14), shade(INK, 0.9))
    white = (226, 236, 246, 255)
    for x, y in ((7, 5), (8, 5), (6, 6), (9, 6), (5, 7), (10, 7), (4, 8), (11, 8), (5, 9), (10, 9), (5, 10), (10, 10), (5, 11), (10, 11), (6, 11), (7, 11), (8, 11), (9, 11), (7, 9), (8, 9), (7, 10), (8, 10), (6, 8), (7, 8), (8, 8), (9, 8)):
        out.putpixel((x, y), white)
    for x, y in ((3, 5), (12, 5), (3, 11), (12, 11)):
        out.putpixel((x, y), (128, 164, 206, 255))
    return out


def main():
    for name, image in (('oak', wood(OAK, 2)), ('dark', wood(DARK, 7, False)), ('chart', chart()), ('cloth', cloth()), ('brass', plain((206, 158, 62), 4)), ('wax', plain((236, 226, 196), 6)),
                        ('flame', plain((255, 206, 92), 8, 0.1)), ('ink', plain((44, 44, 62), 9)), ('paper', plain(PAPER, 10))):
        save(image, 'block/founding_table_' + name)
    model = table()
    write(ASSETS + 'models/block/founding_table.json', model)
    write(ASSETS + 'models/item/founding_table.json', {'parent': MOD + 'block/founding_table'})
    write(ASSETS + 'blockstates/founding_table.json', {'variants': {'facing=' + way: {'model': MOD + 'block/founding_table', **({'y': turn} if turn else {})} for way, turn in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    save(drawing(), 'item/building_plan')
    write(ASSETS + 'models/item/building_plan.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': MOD + 'item/building_plan'}})
    write(LOOT + 'founding_table.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': MOD + 'founding_table'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})


if __name__ == '__main__':
    main()
