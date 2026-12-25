"""What belongs to the ships and to the sea: the wheel, the cannon, its balls and the icons of what is found out there.

Run from the project root: python3 tools/sea_art.py
"""
import json, math, os, random
from PIL import Image, ImageDraw

ASSETS = 'src/main/resources/assets/medievalrpg/'
LOOT = 'src/main/resources/data/medievalrpg/loot_table/blocks/'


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


# ---- textures of the blocks

def iron():
    rnd, out = random.Random(4), Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            by = 1.18 - 0.05 * abs(y - 5) + rnd.uniform(-0.07, 0.07)
            out.putpixel((x, y), shade((62, 64, 74), by))
    for x in (0, 15):
        for y in range(16):
            out.putpixel((x, y), shade((62, 64, 74), 0.65))
    return out


def brass():
    rnd, out = random.Random(9), Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            out.putpixel((x, y), shade((206, 158, 62), 1.12 - 0.04 * y + rnd.uniform(-0.06, 0.06)))
    return out


# ---- models

def box(a, b, texture, turn=None, faces='north east south west up down'):
    """A box whose faces take their piece of the texture from its size, wherever it is."""
    w, h, d = (min(16, b[i] - a[i]) for i in range(3))
    size = {'north': (w, h), 'south': (w, h), 'east': (d, h), 'west': (d, h), 'up': (w, d), 'down': (w, d)}
    out = {'from': list(a), 'to': list(b), 'faces': {f: {'uv': [0, 0, *size[f]], 'texture': '#' + texture} for f in faces.split()}}
    if turn:
        out['rotation'] = turn
    return out


def wheel():
    parts = [box((5, 0, 5), (11, 2, 11), 'dark'), box((6, 2, 6), (10, 9, 10), 'wood'), box((5, 9, 5.5), (11, 11, 10.5), 'dark'),
             box((7, 11.5, 5), (9, 14.5, 10.5), 'brass')]
    middle = [8, 13, 7.5]
    for angle in (0, 45):
        turn = {'origin': middle, 'axis': 'z', 'angle': angle} if angle else None
        for s in (-1, 1):
            # The rim: eight pieces, four straight and four turned.
            y, x = 13 + s * 5.5, 8 + s * 5.5
            parts.append(box((5.4, y - 0.7, 6.8), (10.6, y + 0.7, 8.2), 'wood', turn))
            parts.append(box((x - 0.7, 10.4, 6.8), (x + 0.7, 15.6, 8.2), 'wood', turn))
        parts.append(box((0.2, 12.5, 7), (15.8, 13.5, 8), 'dark', turn))
        parts.append(box((7.5, 5.2, 7), (8.5, 20.8, 8), 'dark', turn))
    return {'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout',
            'textures': {'particle': 'minecraft:block/spruce_planks', 'wood': 'minecraft:block/stripped_spruce_log', 'dark': 'minecraft:block/dark_oak_planks', 'brass': 'medievalrpg:block/ship_brass'}, 'elements': parts}


def cannon():
    tilt = {'origin': [8, 8, 9], 'axis': 'x', 'angle': 0}
    parts = [
        # The carriage and its wheels.
        box((4, 2, 3), (6, 7, 15), 'wood'), box((10, 2, 3), (12, 7, 15), 'wood'), box((6, 3, 5), (10, 5, 14), 'dark'),
        box((2, 0, 3.5), (4, 4, 7.5), 'dark'), box((12, 0, 3.5), (14, 4, 7.5), 'dark'), box((2, 0, 11), (4, 4, 15), 'dark'), box((12, 0, 11), (14, 4, 15), 'dark'),
        # The barrel goes out over the side.
        box((5, 6, 6), (11, 12, 15), 'iron'), box((5.6, 6.6, -5), (10.4, 11.4, 6), 'iron'), box((5, 6, -8), (11, 12, -5), 'iron'),
        box((4.7, 5.7, 7), (11.3, 12.3, 8.5), 'brass'), box((5.3, 6.3, -1), (10.7, 11.7, 0), 'brass'), box((6.8, 7.8, -8.1), (9.2, 10.2, -8), 'mouth', None, 'north'),
        box((7, 8, 15), (9, 10, 17), 'brass'), box((3.5, 8, 9), (12.5, 9.5, 10.5), 'iron')]
    return {'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout',
            'textures': {'particle': 'medievalrpg:block/ship_iron', 'iron': 'medievalrpg:block/ship_iron', 'brass': 'medievalrpg:block/ship_brass', 'mouth': 'minecraft:block/black_concrete',
                         'wood': 'minecraft:block/spruce_planks', 'dark': 'minecraft:block/dark_oak_planks'}, 'elements': parts}


def block(name, model):
    write(f'{ASSETS}models/block/{name}.json', model)
    write(f'{ASSETS}models/item/{name}.json', {'parent': f'medievalrpg:block/{name}', 'display': {'gui': {'rotation': [25, 215, 0], 'translation': [0, 0, 0], 'scale': [0.55, 0.55, 0.55]}}})
    write(f'{ASSETS}blockstates/{name}.json', {'variants': {f'facing={way}': {'model': f'medievalrpg:block/{name}', **({'y': 90 * k} if k else {})} for k, way in enumerate(('north', 'east', 'south', 'west'))}})
    write(f'{LOOT}{name}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'medievalrpg:{name}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})


# ---- icons

def ball():
    out = Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            dx, dy = x - 7.5, y - 7.5
            far = math.hypot(dx, dy)
            if far > 5.4:
                continue
            by = 0.55 if far > 4.6 else 1.15 - 0.09 * math.hypot(dx + 2, dy + 2.2)
            out.putpixel((x, y), shade((84, 88, 100), by))
    out.putpixel((5, 5), (196, 202, 214, 255))
    out.putpixel((6, 5), (150, 156, 170, 255))
    return out


def item(name, image):
    save(image, f'item/{name}')
    write(f'{ASSETS}models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'medievalrpg:item/{name}'}})


if __name__ == '__main__':
    save(iron(), 'block/ship_iron')
    save(brass(), 'block/ship_brass')
    block('ship_wheel', wheel())
    block('ship_cannon', cannon())
    item('cannonball', ball())
