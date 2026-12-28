"""The benches of the races: one table and one window for all, each with the adornments of its race.

  models/block/race_bench.json                     the table; that of each race only changes the textures
  textures/block/race_bench_wood.png               the wood they all have
  textures/block/<bench>_{top,trim,front,props}.png
  models/block/weapon_table.json, textures/block/weapon_table*.png    that of the weapons, which belongs to nobody
  textures/gui/sprites/bench/<race>_*.png          corners of the window and what is behind the player
  textures/item/empty_slot_*.png                   what goes in each empty slot
  art/blockbench/previews/benches.png

Run from the project root: python3 tools/bench_art.py
"""
import json, math, os, random, zlib
from PIL import Image

import armor_details
import brush
import race_models as rm
import robot_art as ra

R = {name: brush.ramp(color) for name, color in dict(wood=(150, 104, 62), strap=(122, 66, 40), bone=(226, 214, 180), fur=(196, 166, 122), iron=(172, 178, 192), brass=(232, 178, 70),
                                                     red=(196, 48, 44), dark=(70, 58, 70), blue=(52, 92, 158), line=(170, 210, 240), glass=(96, 176, 214), poison=(89, 192, 74),
                                                     moss=(70, 92, 62), glow=(255, 176, 60), wax=(238, 226, 196), stone=(112, 114, 124), slate=(70, 72, 82), gold=(232, 184, 72), rune=(110, 206, 240)).items()}
R['copper'] = armor_details.T['copper']
BENCHES = {'human': 'hunter_table', 'gnome': 'gadget_bench', 'dwarf': 'rune_forge'}
CORNER = 28


class Art(brush.Icon):
    tones = R
    size = CORNER


def dice(name):
    return random.Random(zlib.crc32(name.encode()))


def tile(paint):
    image = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            image.putpixel((x, y), tuple(paint(x, y)) + (255,))
    return image


# ---- the table

def wood():
    rng = dice('bench wood')
    grain = {(x, y): rng.random() for x in range(16) for y in range(16)}

    def planks(x, y):
        row = y % 4
        if row == 3 or x == (3, 11, 6, 13)[y // 4]:
            return R['wood'][1]
        return R['wood'][4 if row == 0 and grain[x // 3, y] > 0.35 else 3 if grain[x // 4, y] > 0.3 else 2]
    return tile(planks)


def forge(planks):
    """That of the dwarves: a slab of stone with a rune cut in it, bound in iron and gold."""
    rng = dice('dwarf')
    grain = {(x, y): rng.random() for x in range(16) for y in range(16)}
    sign = {(7, 4), (8, 4), (6, 5), (9, 5), (5, 6), (10, 6), (7, 6), (8, 6), (7, 7), (8, 7), (6, 8), (9, 8), (5, 9), (10, 9), (7, 10), (8, 10), (7, 11), (8, 11)}

    def top(x, y):
        depth = min(x, y, 15 - x, 15 - y)
        if depth == 0:
            return R['iron'][4 if 0 in (x, y) else 2]
        if depth == 1:
            return R['gold'][4] if x in (1, 14) and y in (1, 14) else planks.getpixel((x, y))[:3]
        if (x, y) in sign:
            return R['rune'][4 if (x, y - 1) not in sign else 3]
        return R['stone'][4 if depth == 2 and 2 in (x, y) else 1 if depth == 2 else 2 if grain[x // 2, y] < 0.25 else 3]

    def trim(x, y):
        return R['gold'][4] if y == 3 and x % 5 == 2 else R['iron'][4 if y == 2 else 3 if y == 3 else 2]

    def front(x, y):
        if x in (4, 11) or y in (5, 11):
            return R['gold'][4 if (x, y) in ((4, 5), (11, 5), (4, 11), (11, 11)) else 3 if y == 5 or x == 4 else 2]
        if (x, y) in ((7, 6), (8, 6), (6, 7), (9, 7), (7, 8), (8, 8), (7, 9), (8, 9), (6, 10), (9, 10)):
            return R['rune'][4 if y < 8 else 3]
        return R['slate'][3 if x < 8 else 2]

    # The same things in the same places as in the others: here a graven stone, a flask of melted gold, a chisel, a lantern and its hammer.
    stone = ('ssssssss', 'sddddddt', 'sdrddrdt', 'sdrrrrdt', 'sddrrddt', 'sddrrddt', 'sddddddt', 'tttttttt')
    letters = {'s': R['stone'][4], 't': R['stone'][2], 'd': R['stone'][3], 'r': R['rune'][4]}

    def props(x, y):
        if x < 8 and y < 8:
            return letters[stone[y][x]]
        if y < 8 and x < 12:
            return R['iron'][4 if x < 10 else 2] if y < 2 else R['gold'][4 if x == 8 or y == 2 else 3 if x < 11 else 2]
        if y < 8:
            return R['iron'][4 if x == 12 else 3 if x < 15 else 2]
        if x < 4:
            return R['iron'][3 if y in (8, 15) else 2] if y in (8, 15) or x in (0, 3) else R['glow'][4 if y < 12 else 3]
        if x < 8 and y < 12:
            return R['iron'][3 if y == 8 else 2]
        if x < 8:
            return R['stone'][4 if y == 12 else 3 if y < 15 else 2]
        return R['wood'][4 if x == 8 else 3 if x < 11 else 2]
    return {'top': tile(top), 'trim': tile(trim), 'front': tile(front), 'props': tile(props)}


def bench(race, planks):
    if race == 'dwarf':
        return forge(planks)
    human, rng = race == 'human', dice(race)
    grain = {(x, y): rng.random() for x in range(16) for y in range(16)}
    ring = lambda x, y: min(x, y, 15 - x, 15 - y)

    def top(x, y):
        """Wood with a rim, and in the middle what the race works on: a hide or a plan."""
        depth, corner = ring(x, y), x in (1, 14) and y in (1, 14)
        if depth == 0:
            return R['strap' if human else 'copper'][4 if 0 in (x, y) else 2]
        if depth == 1:
            return R['iron' if human else 'brass'][4] if corner else planks.getpixel((x, y))[:3]
        if human:
            if depth == 2:
                return R['bone'][3] if (x + y) % 2 == 0 else R['strap'][2]
            return R['strap'][2 if grain[x // 2, y // 2] < 0.2 else 4 if grain[x // 2, y // 2] > 0.85 else 3]
        if depth == 2:
            return R['line'][4 if (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)) else 3]
        away = math.hypot(x - 6.5, y - 6.5)
        if 1.8 < away < 3.1 or away <= 3.9 and (x in (6, 7) or y in (6, 7)) and away > 2:  # A gear, a rule and a few notes.
            return R['line'][4]
        return R['line'][3] if y == 11 and x > 4 or x == 11 and 4 < y < 10 and y % 2 else R['blue'][2 if (x + y) % 5 else 3]

    def trim(x, y):
        """Round the edge of the table (rows 2 to 4)."""
        if human:
            return R['bone'][4] if y == 3 and x % 3 == 1 else R['strap'][4 if y == 2 else 3 if y == 3 else 2]
        return R['brass'][4] if y == 3 and x % 5 == 2 else R['copper'][4 if y == 2 else 3 if y == 3 else 2]

    def front(x, y):
        """What hangs in front (columns 4 to 11, rows 5 to 11): a pelt, or a plate with pipes."""
        if human:
            return R['fur'][max(1, min(4, 5 - y // 4 - (grain[x, y // 3] < 0.35) + (grain[x, y // 3] > 0.85)))]
        if (x, y) in ((5, 6), (10, 6), (5, 10), (10, 10)):
            return R['brass'][4]
        if 7 <= x <= 8 and 7 <= y <= 9:
            return R['glow'][4 if y == 8 else 3]
        return R['iron'][3 if x < 8 else 2] if 6 <= x <= 9 and 6 <= y <= 10 else R['copper'][4 if y == 5 else 3 if x < 10 else 2]

    # What is on it: face (0,0 8x8), glass (8,0 4x8), blade (12,0 4x8), candle (0,8 4x8), flame (4,8 4x4), sides of the face (4,12 4x4), handle (8,8 4x8).
    skull = ('.cccccc.', 'cccccccc', 'cxxccxxc', 'cxrccrxc', 'cccxxccc', '.cccccc.', 'xcxcxcxc', 'cxcxcxcx')
    boiler = ('bbbbbbbb', 'bnccccnb', 'bcyyyyob', 'bcygGyob', 'bcyGgyob', 'bcyyyyob', 'bnoooonb', 'bbbbbbbb')
    letters = {'c': R['bone'][4], '.': R['bone'][3], 'x': R['dark'][0], 'r': R['red'][4]} if human else \
        {'b': R['brass'][3], 'n': R['brass'][4], 'c': R['copper'][4], 'o': R['copper'][3], 'y': R['iron'][2], 'g': R['glow'][4], 'G': R['glow'][3]}

    def props(x, y):
        if x < 8 and y < 8:
            return letters[(skull if human else boiler)[y][x]]
        if y < 8 and x < 12:
            return (R['wood'] if human else R['brass'])[4 if x < 10 else 2] if y < 2 else R['poison' if human else 'glass'][4 if x == 8 or y == 2 else 3 if x < 11 else 2]
        if y < 8:
            return R['iron'][4 if x == 12 else 3 if x < 15 else 2]
        if x < 4:
            return R['wax'][4 if x == 0 or y == 8 else 3 if x < 3 else 2] if human else R['brass'][4 if y in (8, 15) else 2] if y in (8, 9, 14, 15) or x in (0, 3) else R['glow'][4 if y < 12 else 3]
        if x < 8 and y < 12:
            return R['glow'][4 if y < 11 else 3] if human else R['brass'][4 if y == 8 else 3]
        if x < 8:
            return R['bone'][3 if y < 14 else 2] if human else R['copper'][4 if y == 12 else 3 if y < 15 else 2]
        return (R['strap'] if human else R['red'])[3 if y % 3 else 1]
    return {'top': tile(top), 'trim': tile(trim), 'front': tile(front), 'props': tile(props)}


def weapon_table():
    """An iron slab on thick legs, scarred by the work. {metal} is what the things on it are cut from."""
    rng = dice('weapon table')
    scars = {(3, 4), (4, 5), (5, 6), (10, 3), (11, 2), (9, 11), (10, 12), (11, 13), (4, 12), (5, 11)}

    def top(x, y):
        depth = min(x, y, 15 - x, 15 - y)
        if depth == 0:
            return R['wood'][4 if 0 in (x, y) else 2]
        if (x, y) in ((1, 1), (14, 1), (1, 14), (14, 14)):
            return R['iron'][4]
        if (x, y) in scars:
            return R['iron'][1]
        return R['iron'][3 if depth == 1 and 1 in (x, y) else 2 if rng.random() > 0.12 else 1]

    def side(x, y):
        return R['wood'][4 if y == 3 else 3 if y == 4 else 1] if y < 6 else R['iron'][3 if y % 5 == 1 else 2]

    def metal(x, y):
        # Blades and heads, the red leather of a grip, wood, and coals.
        if x < 8 and y < 8:
            return R['iron'][4 if x < 3 else 3 if x < 6 else 2]
        if y < 8:
            return R['red'][3 if (x + y) % 3 else 1]
        return R['wood'][3 if x % 4 else 2] if x < 8 else R['dark'][3 if y < 10 else 2 if x < 12 else 1]
    return {'': tile(top), '_side': tile(side), '_things': tile(metal)}


def dump(path, value):
    path = os.path.join(ra.ASSETS, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(value, f, indent=2)
        f.write('\n')


def models():
    sides = ('north', 'south', 'east', 'west', 'up', 'down')

    def box(x0, y0, z0, x1, y1, z1, texture, **other):
        return {'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': {n: {'texture': other.get(n, texture)} for n in sides}}

    def thing(x0, y0, z0, x1, y1, z1, u, v, w, h, front=None):
        piece = {'texture': '#props', 'uv': [u, v, u + w, v + h]}
        faces = dict({n: piece for n in sides}, **({'north': {'texture': '#props', 'uv': front}} if front else {}))
        return {'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': faces}

    edge = {n: '#trim' for n in ('north', 'south', 'east', 'west')}
    dump('models/block/race_bench.json', {'parent': 'minecraft:block/block', 'textures': {'wood': 'medievalrpg:block/race_bench_wood', 'particle': '#wood'}, 'elements':
        [box(0, 11, 0, 16, 14, 16, '#wood', up='#top', **edge)] + [box(x, 0, z, x + 3, 11, z + 3, '#wood') for x in (1, 12) for z in (1, 12)]
        + [box(2, 3, 2, 14, 5, 14, '#wood'), box(4, 4, 0.5, 12, 11, 1.5, '#front'),
           thing(1.5, 14, 9.5, 6.5, 19, 14.5, 4, 12, 4, 4, [0, 0, 8, 8]), thing(12, 14, 11, 14, 18, 13, 0, 8, 4, 8), thing(12.5, 18, 11.5, 13.5, 19.5, 12.5, 4, 8, 4, 4),
           thing(9, 14, 11.5, 11, 17, 13.5, 8, 0, 4, 8), thing(9.5, 14, 3, 10.5, 14.5, 8, 12, 0, 4, 8), thing(9.5, 14, 8, 10.5, 15, 11, 8, 8, 4, 8)]})
    for name in BENCHES.values():
        dump('models/block/%s.json' % name, {'parent': 'medievalrpg:block/race_bench', 'textures': {part: 'medievalrpg:block/%s_%s' % (name, part) for part in ('top', 'trim', 'front', 'props')}})
        dump('models/item/%s.json' % name, {'parent': 'medievalrpg:block/' + name})
        dump('blockstates/%s.json' % name, {'variants': {'facing=' + way: dict({'model': 'medievalrpg:block/' + name}, **({'y': turn} if turn else {}))
                                                        for way, turn in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})

    def cut(x0, y0, z0, x1, y1, z1, u, v, turn=None):
        piece = {'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': {n: {'texture': '#things', 'uv': [u, v, u + 7, v + 7]} for n in sides}}
        return dict(piece, rotation={'origin': [8, 13, 8], 'axis': 'y', 'angle': turn}) if turn else piece

    dump('models/block/weapon_table.json', {'parent': 'minecraft:block/block', 'textures': {'top': 'medievalrpg:block/weapon_table', 'side': 'medievalrpg:block/weapon_table_side',
        'things': 'medievalrpg:block/weapon_table_things', 'wood': 'medievalrpg:block/race_bench_wood', 'particle': '#wood'}, 'elements':
        [box(0, 10, 0, 16, 13, 16, '#wood', up='#top', **{n: '#side' for n in ('north', 'south', 'east', 'west')})] + [box(x, 0, z, x + 4, 10, z + 4, '#wood') for x in (1, 11) for z in (1, 11)]
        + [box(2, 2, 2, 14, 4, 14, '#wood')]
        # A sword half done, with its guard and grip; a small anvil, and the hammer on it.
        + [cut(2, 13, 4, 11, 13.6, 5.6, 0, 0, 22.5), cut(11, 13, 2.8, 12, 14, 6.8, 0, 0, 22.5), cut(12, 13, 4.3, 15, 13.8, 5.3, 8, 0, 22.5)]
        + [cut(3, 13, 10, 7, 14, 14, 8, 8), cut(4, 14, 11, 6, 15.5, 13, 8, 8), cut(2, 15.5, 10.5, 9, 17.5, 13.5, 8, 8)]
        + [cut(11, 13, 9.5, 14, 15, 11.5, 0, 0), cut(12, 13.5, 11.5, 13, 14.5, 15.5, 0, 8)]})
    dump('models/item/weapon_table.json', {'parent': 'medievalrpg:block/weapon_table'})
    dump('blockstates/weapon_table.json', {'variants': {'facing=' + way: dict({'model': 'medievalrpg:block/weapon_table'}, **({'y': turn} if turn else {}))
                                                        for way, turn in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})


# ---- the window

def disc(cx, cy, r):
    return {(x, y) for x in range(CORNER) for y in range(CORNER) if math.hypot(x - cx, y - cy) <= r}


def arms(race):
    """Along the top and down the left side, from the corner: bones tied with a strap, pipes with joints, or bars of iron with bands of gold."""
    art = Art()
    along = lambda x0, x1, y0, y1: [{(a, b) for a in range(x0, x1) for b in range(y0, y1)}, {(b, a) for a in range(x0, x1) for b in range(y0, y1)}]
    if race == 'human':
        for shaft, knob in zip(along(6, 23, 6, 9), ([(24, 5.4), (24, 9)], [(5.4, 24), (9, 24)])):
            art.relief(shaft | disc(*knob[0], 2.2) | disc(*knob[1], 2.2), 'bone')
        for x0 in (17,):
            for band in along(x0, x0 + 3, 5, 10):
                art.relief(band, 'strap', 1.5)
    elif race == 'dwarf':
        for bar in along(6, 25, 5, 10):
            art.relief(bar, 'iron', 2)
        for x0, x1 in ((16, 18), (23, 26)):
            for band in along(x0, x1, 4, 11):
                art.relief(band, 'gold', 1.5)
    else:
        for pipe in along(6, 25, 6, 9):
            art.relief(pipe, 'copper')
        for x0, x1 in ((17, 19), (24, 27)):
            for joint in along(x0, x1, 5, 10):
                art.relief(joint, 'brass', 1.5)
    return art.image()


def emblem(race, high):
    art = Art()
    c = CORNER / 2 - 0.5
    if race == 'human' and high:  # A skull.
        art.relief(disc(c, c - 1.5, 6.2) | {(x, y) for x in range(11, 17) for y in range(17, 21)}, 'bone')
        for x in (9, 10, 11, 16, 17, 18):
            for y in (12, 13, 14):
                if (x, y) not in ((9, 14), (18, 14)):
                    art.set([(x, y)], 'dark', 0)
        art.set([(10, 13), (17, 13)], 'red', 4)
        art.set([(13, 16), (14, 16), (12, 19), (12, 20), (15, 19), (15, 20)], 'dark', 0)
    elif race == 'human':  # Three claws on a patch of hide.
        art.relief(disc(c, c - 1, 6.4), 'strap')
        for i, x in enumerate((9, 13, 17)):
            for y in range(9, 19 + (i == 1) * 2):
                art.set([(x + d, y) for d in range(2 if y < 16 else 1)], 'bone', 4 if y < 13 else 3)
        art.set([(x, 9) for x in range(8, 20)], 'strap', 1)
    elif race == 'dwarf' and high:  # A hammer on an anvil-coloured shield.
        art.relief(disc(c, c, 7), 'slate')
        art.relief({(x, y) for x in range(13, 15) for y in range(11, 21)}, 'wood', 1.5)
        art.relief({(x, y) for x in range(8, 20) for y in range(8, 13)}, 'iron', 2)
        art.set([(x, y) for x in (10, 17) for y in range(8, 13)], 'gold', 4)
    elif race == 'dwarf':  # A stone with its rune.
        art.relief({(x, y) for x, y in disc(c, c, 7.4) if 8 <= x <= 19}, 'stone', 2)
        art.set([(13, 9), (14, 9), (12, 10), (15, 10), (11, 11), (16, 11), (13, 11), (14, 11), (13, 12), (14, 12), (12, 13), (15, 13), (11, 14), (16, 14), (13, 15), (14, 15), (13, 16), (14, 16), (13, 17), (14, 17)], 'rune', 4)
    elif high:  # A gear.
        teeth = {(x, y) for x, y in disc(c, c, 7.6) if math.cos(8 * math.atan2(y - c, x - c)) > 0.1}
        art.relief((disc(c, c, 6) | teeth) - disc(c, c, 1.6), 'brass')
        art.relief(disc(c, c, 3.6) - disc(c, c, 1.6), 'iron', 1.5)
        art.set(disc(c, c, 1.6), 'dark', 0)
    else:  # A gauge.
        art.relief(disc(c, c, 6.6), 'brass')
        art.set(disc(c, c, 4.6), 'wax', 4)
        art.set([(10, 16), (10, 11), (13, 9), (17, 11), (17, 16)], 'dark', 1)
        art.set([(13, 14), (14, 13), (15, 12), (16, 11)], 'red', 3)
        art.set([(13, 13), (14, 14)], 'dark', 0)
    return art.image()


def corners(race):
    made = {}
    for name in ('top_left', 'top_right', 'bottom_left', 'bottom_right'):
        image = arms(race)
        high, left = name.startswith('top'), name.endswith('left')
        if not left:
            image = image.transpose(Image.FLIP_LEFT_RIGHT)
        if not high:
            image = image.transpose(Image.FLIP_TOP_BOTTOM)
        at = lambda near: -6 if near else 6
        out = Image.new('RGBA', (CORNER + 12,) * 2)
        out.alpha_composite(image, (6, 6))
        out.alpha_composite(emblem(race, high), (6 + at(left), 6 + at(high)))
        made[race + '_' + name] = out.crop((6, 6, 6 + CORNER, 6 + CORNER))
    return made


def back(race):
    if race == 'human':  # A wall of dark boards.
        return tile(lambda x, y: R['wood'][0] if x % 8 == 7 else [c * 6 // 10 for c in R['wood'][2 if x % 8 else 3]] if (y + x // 8 * 7) % 16 else R['wood'][1])
    if race == 'dwarf':  # Blocks of dark stone.
        return tile(lambda x, y: R['slate'][0] if y % 8 == 7 or (x + y // 8 * 8) % 16 == 15 else R['slate'][2 if y % 8 == 0 else 1])
    return tile(lambda x, y: R['line'][1] if x % 8 == 0 or y % 8 == 0 else R['blue'][1])


GHOSTS = {
    'rune': ('................', '....########....', '...#........#...', '..#..........#..', '..#....##....#..', '..#...#..#...#..', '..#..#.##.#..#..', '..#....##....#..',
             '..#...#..#...#..', '..#..#....#..#..', '..#....##....#..', '..#....##....#..', '..#..........#..', '...#........#...', '....########....', '................'),
    'gadget': ('......####......', '...#..####..#...', '..############..', '...##########...', '...###....###...', '..###......###..', '####........####', '####........####',
               '####........####', '..###......###..', '...###....###...', '...##########...', '..############..', '...#..####..#...', '......####......', '................'),
    'essence': ('................', '.....######.....', '......#..#......', '......#..#......', '......#..#......', '.....##..##.....', '....#......#....', '...#........#...',
                '..#..........#..', '..############..', '..############..', '..############..', '...##########...', '....########....', '................', '................'),
    'improve': ('................', '.......##.......', '......####......', '.....######.....', '....########....', '...##########...', '..############..', '......####......',
                '......####......', '......####......', '......####......', '......####......', '................', '...##########...', '...##########...', '................')}


def ghost(rows):
    image = Image.new('RGBA', (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c == '#':
                image.putpixel((x, y), (86, 84, 88, 255))
    return image


def main():
    def save(path, image):
        path = os.path.join(ra.ASSETS, 'textures', path + '.png')
        os.makedirs(os.path.dirname(path), exist_ok=True)
        image.save(path)

    planks, shown = wood(), []
    save('block/race_bench_wood', planks)
    for race, name in BENCHES.items():
        for part, image in bench(race, planks).items():
            save('block/%s_%s' % (name, part), image)
            shown.append(image)
        for part, image in corners(race).items():
            save('gui/sprites/bench/' + part, image)
            shown.append(image)
        save('gui/sprites/bench/%s_back' % race, back(race))
        dump('textures/gui/sprites/bench/%s_back.png.mcmeta' % race, {'gui': {'scaling': {'type': 'tile', 'width': 16, 'height': 16}}})
        shown.append(back(race))
    for name, rows in GHOSTS.items():
        save('item/empty_slot_' + name, ghost(rows))
        shown.append(ghost(rows))
    for part, image in weapon_table().items():
        save('block/weapon_table' + part, image)
        shown.append(image)
    models()
    page = Image.new('RGBA', (9 * 120, (len(shown) + 8) // 9 * 120), (139, 139, 139, 255))
    for i, image in enumerate(shown):
        big = image.resize((112, 112), Image.NEAREST)
        page.paste(big, (i % 9 * 120 + 4, i // 9 * 120 + 4), big)
    page.save(os.path.join(rm.ART, 'previews', 'benches.png'))


if __name__ == '__main__':
    main()
