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


def blade(steel, guard, grip, gem=None):
    """A short curved sword, from the grip at the lower left to its point."""
    out = Image.new('RGBA', (16, 16))
    # The back of the blade and its edge, which bends towards the point.
    back = [(5, 10), (6, 9), (7, 8), (8, 7), (9, 6), (10, 5), (11, 4), (12, 3), (12, 2), (13, 1)]
    for k, (x, y) in enumerate(back):
        out.putpixel((x, y), shade(steel, 0.62))
        out.putpixel((x + 1, y), shade(steel, 1.0 + 0.02 * k))
        if x + 1 < 15:
            out.putpixel((x + 1, y + 1), shade(steel, 1.22))
        if 2 <= k <= 7:
            out.putpixel((x + 2, y + 1), shade(steel, 0.8))
    for x, y in ((3, 9), (4, 9), (4, 10), (5, 11), (6, 12), (6, 13)):
        out.putpixel((x, y), shade(guard, 1.0 if (x + y) % 2 else 0.8))
    # The basket over the hand.
    for x, y in ((2, 10), (1, 11), (1, 12), (5, 14), (4, 15), (3, 15)):
        out.putpixel((x, y), shade(guard, 0.75 if y > 12 else 1.12))
    for x, y in ((4, 11), (3, 12), (4, 12), (3, 13), (2, 13), (2, 14)):
        out.putpixel((x, y), shade(grip, 1.1 if x > 2 else 0.8))
    out.putpixel((1, 14), shade(gem or guard, 1.2))
    out.putpixel((1, 15), shade(gem or guard, 0.7))
    return out


def sword(name, image):
    save(image, f'item/{name}')
    write(f'{ASSETS}models/item/{name}.json', {'parent': 'minecraft:item/handheld', 'textures': {'layer0': f'medievalrpg:item/{name}'}})


def treasure_map():
    """Old paper, folded, with an island, a dotted way and a red cross."""
    rnd, out = random.Random(5), Image.new('RGBA', (16, 16))
    for x in range(1, 15):
        for y in range(2, 14):
            if (x in (1, 14) and y in (2, 6, 7, 13)) or (y in (2, 13) and x in (5, 10)):
                continue
            by = 1.02 + rnd.uniform(-0.05, 0.05) - (0.16 if x in (5, 10) else 0) - (0.22 if x in (1, 14) or y in (2, 13) else 0)
            out.putpixel((x, y), shade((222, 194, 138), by))
    for x, y in ((3, 4), (4, 4), (3, 5), (4, 5), (5, 5), (4, 6), (11, 10), (12, 10), (12, 11), (11, 11)):
        out.putpixel((x, y), shade((128, 148, 84), 1 + rnd.uniform(-0.1, 0.1)))
    for x, y in ((4, 8), (5, 10), (7, 11), (9, 10)):
        out.putpixel((x, y), (96, 66, 40, 255))
    for x, y in ((9, 4), (11, 4), (10, 5), (9, 6), (11, 6)):
        out.putpixel((x, y), (188, 34, 30, 255))
    return out


def message_bottle():
    """A bottle on its side, green, with a rolled paper inside and a cork."""
    out = Image.new('RGBA', (16, 16))
    glass = {(x, y) for x in range(2, 11) for y in range(6, 13) if not (x in (2, 10) and y in (6, 12))} | {(11, 8), (11, 9), (11, 10), (12, 8), (12, 9), (12, 10)}
    for x, y in glass:
        edge = any((x + a, y + c) not in glass for a, c in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        out.putpixel((x, y), (54, 122, 104, 255) if edge else (142, 208, 186, 205))
    for x in range(4, 10):
        for y, by in ((8, 1.05), (9, 0.95), (10, 0.8)):
            out.putpixel((x, y), shade((232, 212, 164), by))
    out.putpixel((6, 8), (184, 40, 34, 255))
    out.putpixel((6, 9), (150, 28, 26, 255))
    for x, y in ((4, 7), (5, 7)):
        out.putpixel((x, y), (236, 252, 246, 255))
    for x, y, by in ((13, 8, 1.1), (13, 9, 1), (13, 10, 0.8), (14, 8, 1), (14, 9, 0.9), (14, 10, 0.7)):
        out.putpixel((x, y), shade((168, 120, 70), by))
    return out


def felt(colour):
    rnd, out = random.Random(7), Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            out.putpixel((x, y), shade(colour, 1 + rnd.uniform(-0.12, 0.12)))
    return out


def skull():
    out = Image.new('RGBA', (16, 16))
    rows = ('..xxxxx..', '.xxxxxxx.', '.x..x..x.', '.x..x..x.', '.xxx.xxx.', '..xxxxx..', '..x.x.x..', 'x.......x', '.xx...xx.', '...xxx...', '.xx...xx.', 'x.......x')
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c == 'x':
                out.putpixel((x + 3, y + 2), shade((226, 220, 204), 1.05 - 0.02 * y))
    return out


def tricorne():
    """A hat with three points, one of them ahead, with its brim turned up and a plume. A head fills from 1.6 to 14.4."""
    parts = [box((1.2, 12.4, 1.2), (14.8, 17.6, 14.8), 'felt'), box((2.4, 17.6, 2.4), (13.6, 18.8, 13.6), 'felt'), box((1, 12.6, 1), (15, 13.8, 15), 'gold'),
             # The brim, and behind it goes straight up.
             box((-1.6, 11.8, 0), (17.6, 12.6, 17.6), 'felt'), box((-1.6, 12.4, 16.6), (17.6, 18.4, 17.8), 'felt'), box((-1.8, 18.2, 16.4), (17.8, 19, 18), 'gold'),
             box((5, 11.8, -4), (11, 12.6, 0), 'felt'), box((7, 11.8, -6), (9, 12.6, -4), 'felt')]
    for s in (-1, 1):
        # Each side goes from a corner at the back to the point ahead.
        turn = {'origin': [8 + s * 9, 12.4, 17], 'axis': 'y', 'angle': 22.5 * -s}
        x = 8 + s * 9
        parts.append(box((x - 0.6, 12.2, -6), (x + 0.6, 17.4, 17), 'felt', turn))
        parts.append(box((x - 0.8, 17.2, -6.2), (x + 0.8, 18, 17.2), 'gold', turn))
    emblem = {'from': [3.5, 12.6, 1.1], 'to': [12.5, 18.4, 1.1], 'faces': {'north': {'uv': [3, 2, 12, 14], 'texture': '#skull'}}}
    parts.append(emblem)
    for k, (y, z) in enumerate(((17, 14), (19, 15.5), (20.6, 17.5), (21.4, 20))):
        parts.append(box((14 + k * 0.3, y, z), (16.2 + k * 0.2, y + 2.2, z + 3), 'plume'))
    return {'render_type': 'minecraft:cutout', 'gui_light': 'side',
            'textures': {'particle': 'medievalrpg:item/tricorne_felt', 'felt': 'medievalrpg:item/tricorne_felt', 'gold': 'medievalrpg:block/ship_brass', 'plume': 'medievalrpg:item/tricorne_plume', 'skull': 'medievalrpg:item/tricorne_skull'},
            'display': {'gui': {'rotation': [22, 208, 0], 'translation': [0.4, -4, 0], 'scale': [0.58, 0.58, 0.58]}, 'ground': {'translation': [0, 0, 0], 'scale': [0.4, 0.4, 0.4]}, 'fixed': {'rotation': [0, 180, 0], 'translation': [0, -4, 0], 'scale': [0.6, 0.6, 0.6]},
                        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 1, 0], 'scale': [0.4, 0.4, 0.4]}, 'firstperson_righthand': {'rotation': [0, 225, 0], 'translation': [0, 1, 0], 'scale': [0.4, 0.4, 0.4]}}, 'elements': parts}


def egg(name):
    write(f'{ASSETS}models/item/{name}_spawn_egg.json', {'parent': 'minecraft:item/template_spawn_egg'})


if __name__ == '__main__':
    save(iron(), 'block/ship_iron')
    save(brass(), 'block/ship_brass')
    block('ship_wheel', wheel())
    block('ship_cannon', cannon())
    item('cannonball', ball())
    sword('cutlass', blade((188, 194, 204), (150, 112, 60), (74, 48, 32)))
    sword('captain_sabre', blade((206, 226, 236), (226, 176, 66), (92, 24, 30), (200, 40, 50)))
    save(felt((38, 34, 42)), 'item/tricorne_felt')
    save(felt((168, 32, 36)), 'item/tricorne_plume')
    save(skull(), 'item/tricorne_skull')
    write(f'{ASSETS}models/item/tricorne.json', tricorne())
    item('treasure_map', treasure_map())
    item('message_bottle', message_bottle())
    egg('pirate')
    egg('pirate_captain')
