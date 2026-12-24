"""What human hunters use: textures, icons, models, recipes, tags and loot of the block.

It writes textures/item, textures/block, textures/models/armor, models, blockstates and the data files that go with them,
and a sheet with everything larger in art/blockbench/previews/hunter.png.

Run from the project root: python3 tools/hunter_art.py
"""
import json, math, os, random, zlib
from PIL import Image

import gadget_art as ga
import race_models as rm
import robot_art as ra

DATA = 'src/main/resources/data'
OUT = (30, 22, 20)
HIDE, BONE, STRAP, IRON, WOOD = (104, 98, 62), (218, 208, 178), (92, 56, 34), (150, 152, 158), (104, 70, 42)
PREY = {'zombie': (92, 138, 74), 'skeleton': (216, 211, 190), 'spider': (142, 47, 58), 'creeper': (89, 192, 74),
        'enderman': (162, 82, 214), 'blaze': (240, 160, 48)}
MATERIAL = {'zombie': 'tough_hide', 'skeleton': 'dense_bone', 'spider': 'chitin', 'creeper': 'volatile_gland',
            'enderman': 'void_membrane', 'blaze': 'living_ember'}
PIECES = ('helmet', 'chestplate', 'leggings', 'boots')


def dice(name):
    return random.Random(zlib.crc32(name.encode()))


def shaded(shape, base, name, light=None):
    """An icon from a set of cells: lit from the upper left, darker to the lower right, with an outline round it."""
    image, rng = Image.new('RGBA', (16, 16)), dice(name)
    for x, y in shape:
        for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            p = (x + a, y + b)
            if p not in shape and 0 <= p[0] < 16 and 0 <= p[1] < 16:
                image.putpixel(p, OUT + (255,))
    for x, y in shape:
        f = 1.05 + (0.22 if (x - 1, y) not in shape or (x, y - 1) not in shape else 0) - (0.3 if (x + 1, y) not in shape or (x, y + 1) not in shape else 0)
        image.putpixel((x, y), ra.mul((light or (lambda *_: base))(x, y), f * rng.uniform(0.93, 1.06)) + (255,))
    return image


def cells(*rows):
    return {(x, y) for y, row in enumerate(rows) for x, c in enumerate(row) if c != '.'}


def put(image, color, *points):
    for p in points:
        if 0 <= p[0] < 16 and 0 <= p[1] < 16:
            image.putpixel(p, tuple(color) + (255,))


def thick(points, r):
    return {(x, y) for x in range(1, 15) for y in range(1, 15) for a, b in points if math.hypot(x - a, y - b) <= r}


def line(a, b, n=24):
    return [(a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n) for i in range(n + 1)]


def materials():
    made = {}
    hide = cells('', '..xx......xx', '..xxxx..xxxx', '...xxxxxxxxx', '...xxxxxxxxxx', '....xxxxxxxxx', '....xxxxxxxx', '...xxxxxxxxx', '...xxxxxxxxxx',
                 '..xxxxxxxxxxx', '..xxxxxxxxxxxx', '..xxxxx..xxxxx', '..xxx......xxx', '...x........x')
    made['tough_hide'] = shaded(hide, ra.mul(PREY['zombie'], 0.95), 'hide')
    put(made['tough_hide'], (66, 88, 50), (6, 5), (7, 6), (10, 8), (5, 9), (9, 10), (11, 5))
    made['dense_bone'] = shaded(thick(line((4, 12), (12, 4)), 1.5) | thick([(3, 11), (5, 13), (11, 3), (13, 5)], 1.6), BONE, 'bone')
    chitin = thick([(8, 8)], 5.6) - thick([(8, 14)], 3)
    made['chitin'] = shaded(chitin, (112, 40, 50), 'chitin', lambda x, y: (150, 58, 66) if (x + y) % 5 == 0 else (104, 36, 46))
    put(made['chitin'], (232, 160, 160), (5, 5), (6, 4), (5, 6))
    made['volatile_gland'] = shaded(thick([(8, 9)], 4.4) | thick(line((8, 5), (10, 2)), 1.2), PREY['creeper'], 'gland')
    put(made['volatile_gland'], (214, 255, 190), (6, 7), (7, 6), (6, 8))
    put(made['volatile_gland'], (40, 96, 34), (9, 10), (10, 9), (8, 12), (11, 11))
    membrane = {(x, y) for x in range(2, 14) for y in range(2, 14) if abs(x - 7.5) + abs(y - 7.5) < 6.6 + 1.3 * math.sin(x * 1.9 + y)}
    made['void_membrane'] = shaded(membrane, (52, 32, 74), 'membrane', lambda x, y: (104, 56, 142) if (x * 3 + y * 5) % 7 < 2 else (44, 28, 62))
    put(made['void_membrane'], (226, 150, 255), (6, 6), (9, 9), (10, 5), (5, 10))
    ember = thick([(8, 9)], 4) | cells('', '', '........x', '.......xx', '......xxx.x', '.....xxxxxx')
    made['living_ember'] = shaded(ember, PREY['blaze'], 'ember', lambda x, y: (255, 232, 128) if math.hypot(x - 8, y - 9.5) < 2 else (246, 158, 44) if math.hypot(x - 8, y - 9) < 3.4 else (206, 82, 28))
    return made


def essence(prey):
    flask = thick([(8, 10)], 4.2) | {(x, y) for x in (7, 8, 9) for y in range(3, 7)}
    glass, c = (190, 206, 206), PREY[prey]
    image = shaded(flask, glass, prey, lambda x, y: (WOOD if y < 4 else glass) if y < 8 else c)
    put(image, ra.mul(c, 1.5), (6, 9), (6, 10), (9, 11), (8, 9))
    put(image, (246, 250, 250), (5, 8), (7, 5))
    return image


def tools():
    made = {}
    knife = shaded(thick(line((6, 9), (12, 2)), 1.25), IRON, 'knife')
    handle = shaded(thick(line((3, 12), (5, 10)), 1.1), STRAP, 'grip')
    knife.alpha_composite(handle)
    put(knife, BONE, (5, 9), (6, 10), (4, 8), (7, 11))
    made['hunting_knife'] = knife

    book = shaded({(x, y) for x in range(3, 13) for y in range(2, 14)}, (96, 40, 34), 'bestiary', lambda x, y: (70, 28, 26) if x < 5 else (222, 206, 166) if y > 11 else (112, 46, 38))
    put(book, BONE, (7, 5), (8, 5), (9, 5), (10, 5), (7, 6), (8, 7), (9, 7), (10, 6), (7, 7), (10, 7), (8, 8), (9, 8), (7, 4), (8, 4), (9, 4), (10, 4))
    put(book, (40, 16, 16), (8, 6), (9, 6))
    made['bestiary'] = book

    blade = thick(line((6, 9), (13, 2)), 1.3) | {(9, 3), (11, 7), (8, 5), (9, 9)}
    sword = shaded(blade, BONE, 'sword', lambda x, y: (190, 192, 196) if x + y > 14 else BONE)
    sword.alpha_composite(shaded(thick(line((2, 13), (5, 10)), 0.9), STRAP, 'hilt'))
    put(sword, ra.mul(HIDE, 1.2), (4, 8), (5, 9), (6, 10), (7, 11))
    put(sword, OUT, (3, 7), (8, 12))
    made['hunter_sword'] = sword

    staff = shaded(thick(line((2, 13), (10, 5)), 0.9), WOOD, 'staff')
    staff.alpha_composite(shaded(thick([(11.5, 4)], 2), PREY['creeper'], 'orb', lambda x, y: (214, 255, 190) if (x, y) == (11, 3) else PREY['creeper']))
    put(staff, BONE, (8, 4), (9, 3), (12, 7), (11, 8), (8, 5), (10, 8), (5, 10), (6, 9))
    made['hunter_staff'] = staff

    for pull in range(4):
        # The limbs go from the upper left to the lower right, and the string comes back towards the lower left corner.
        bow = Image.new('RGBA', (16, 16))
        back = (0, 1.5, 3, 4.2)[pull]
        ends, middle = ((2.5, 3), (13, 13.5)), (7.6 - back, 8.4 + back)
        for part in (line(ends[0], middle, 40), line(middle, ends[1], 40)):
            for x, y in part:
                put(bow, (226, 222, 210), (round(x), round(y)))
        arc = [((1 - t) ** 2 * ends[0][0] + 2 * t * (1 - t) * 14.6 + t * t * ends[1][0], (1 - t) ** 2 * ends[0][1] + 2 * t * (1 - t) * 1.4 + t * t * ends[1][1])
               for t in (i / 40 for i in range(41))]
        limb = shaded(thick(arc, 0.95), BONE, 'bow', lambda x, y: STRAP if abs(x - 11) + abs(y - 5) < 3 else BONE)
        bow.alpha_composite(limb)
        if pull:
            for x, y in line(middle, (12 - back / 3, 4 + back / 3), 30):
                put(bow, WOOD, (round(x), round(y)))
            put(bow, IRON, (13, 3), (12, 3), (13, 4))
        made['hunter_bow' + ('_pulling_%d' % (pull - 1) if pull else '')] = bow
    return made


def armour():
    """The shapes of the scrap armour in hide, with the brightest metal turned to bone."""
    made = {}
    icons = ga.icons()

    def tan(image, name):
        out, rng = Image.new('RGBA', image.size), dice(name)
        for y in range(image.height):
            for x in range(image.width):
                r, g, b, a = image.getpixel((x, y))
                if not a:
                    continue
                light = (r + g + b) / 3
                yellow = r > b + 70 and g > b + 40
                base = BONE if yellow else HIDE if r - b < 40 else STRAP
                c = OUT if light < 48 else ra.mul(base, max(0.6, min(1.25, 0.55 + light / 220)) * rng.uniform(0.95, 1.05))
                out.putpixel((x, y), tuple(int(v) for v in c) + (255,))
        return out

    for piece in PIECES:
        made['hunter_' + piece] = tan(icons['scrap_' + piece], piece)
    layers = []
    for inner in (False, True):
        image, rng = ga.armour_layer(inner), dice('layer%d' % inner)
        out = Image.new('RGBA', image.size)
        for y in range(image.height):
            for x in range(image.width):
                if image.getpixel((x, y))[3]:
                    seam = y % 6 == 3 and x % 2 == 0
                    base = STRAP if y % 6 == 4 else HIDE
                    out.putpixel((x, y), ra.mul(BONE if seam else base, rng.uniform(0.86, 1.1)) + (255,))
        if not inner:  # Fangs over the brow and ribs across the breast.
            for x in (9, 11, 12, 14):
                for y in (11, 12):
                    out.putpixel((x, y), ra.mul(BONE, 1 if y == 11 else 0.85) + (255,))
            for y in (22, 24, 26):
                for x in range(20, 28):
                    if x not in (23, 24):
                        out.putpixel((x, y), ra.mul(BONE, 1.05 if x < 24 else 0.9) + (255,))
        layers.append(out)
    return made, layers


def table():
    made = {}
    for name in ('top', 'wood', 'hide', 'bone'):
        image, rng = Image.new('RGBA', (16, 16)), dice('table' + name)
        for y in range(16):
            for x in range(16):
                if name in ('top', 'wood'):
                    c = ra.mul(WOOD, (0.7 if y % 4 == 3 else 1) * rng.uniform(0.9, 1.08))
                else:
                    c = ra.mul(HIDE if name == 'hide' else BONE, rng.uniform(0.86, 1.08))
                if name == 'top':
                    if 2 <= x <= 13 and 3 <= y <= 12:  # A hide stretched on it, held with pegs.
                        c = ra.mul((150, 112, 76), rng.uniform(0.92, 1.06))
                    if (x, y) in ((2, 3), (13, 3), (2, 12), (13, 12)):
                        c = BONE
                    if (x, y) in ((6, 6), (7, 7), (8, 6), (9, 8), (5, 9)):
                        c = (112, 40, 34)
                image.putpixel((x, y), tuple(int(v) for v in c) + (255,))
        made['hunter_table_' + name] = image
    return made


def dump(path, value):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(value, f, indent=2)
        f.write('\n')


def box(x0, y0, z0, x1, y1, z1, sides, top=None):
    faces = {n: {'texture': sides} for n in ('north', 'south', 'east', 'west', 'down')}
    if y1 > 16:  # The game would look for the texture out of the picture.
        for n, w in (('north', x1 - x0), ('south', x1 - x0), ('east', z1 - z0), ('west', z1 - z0)):
            faces[n]['uv'] = [0, 0, w, y1 - y0]
    return {'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': dict(faces, up={'texture': top or sides})}


def models(names):
    held = {'hunting_knife', 'hunter_sword', 'hunter_staff'}
    for name in names:
        if '_pulling_' in name:
            continue
        dump('%s/models/item/%s.json' % (ra.ASSETS, name), {'parent': 'minecraft:item/' + ('handheld' if name in held else 'generated'),
                                                         'textures': {'layer0': 'medievalrpg:item/' + name}})
    for i in range(3):
        dump('%s/models/item/hunter_bow_pulling_%d.json' % (ra.ASSETS, i), {'parent': 'medievalrpg:item/hunter_bow', 'textures': {'layer0': 'medievalrpg:item/hunter_bow_pulling_%d' % i}})
    # Drawn like the bow of the game: its string is towards the lower left.
    bow = {'parent': 'minecraft:item/bow', 'textures': {'layer0': 'medievalrpg:item/hunter_bow'},
           'overrides': [{'predicate': dict({'pulling': 1}, **({'pull': pull} if pull else {})), 'model': 'medievalrpg:item/hunter_bow_pulling_%d' % i}
                         for i, pull in enumerate((0, 0.65, 0.9))]}
    dump(ra.ASSETS + '/models/item/hunter_bow.json', bow)
    dump(ra.ASSETS + '/models/item/hunter_table.json', {'parent': 'medievalrpg:block/hunter_table'})
    legs = [box(x, 0, z, x + 3, 11, z + 3, '#wood') for x in (1, 12) for z in (1, 12)]
    dump(ra.ASSETS + '/models/block/hunter_table.json', {
        'parent': 'minecraft:block/block', 'textures': dict({n: 'medievalrpg:block/hunter_table_' + n for n in ('top', 'wood', 'hide', 'bone')}, particle='medievalrpg:block/hunter_table_wood'),
        'elements': [box(0, 11, 0, 16, 14, 16, '#wood', '#top')] + legs + [box(3, 4, 3, 13, 11, 13, '#hide'), box(2, 14, 10, 6, 17, 14, '#bone'),
                     box(3, 14, 9, 5, 15, 10, '#bone'), box(10, 14, 3, 11, 15, 9, '#bone'), box(12, 14, 11, 14, 16, 13, '#hide')]})
    dump(ra.ASSETS + '/blockstates/hunter_table.json', {'variants': {'facing=' + way: dict({'model': 'medievalrpg:block/hunter_table'}, **({'y': turn} if turn else {}))
                                                     for way, turn in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})


def data():
    m = 'medievalrpg:'
    keys = {'h': {'item': m + 'tough_hide'}, 'b': {'item': m + 'dense_bone'}, 'c': {'item': m + 'chitin'}, 'g': {'item': m + 'volatile_gland'},
            'i': {'item': 'minecraft:iron_ingot'}, 's': {'item': 'minecraft:string'}, 'l': {'item': 'minecraft:leather'}, 'p': {'tag': 'minecraft:planks'},
            'o': {'item': 'minecraft:bone'}, 'k': {'item': 'minecraft:book'}, 'w': {'item': 'minecraft:stick'}, 'f': {'item': 'minecraft:rotten_flesh'}}

    def shaped(name, category, *pattern):
        used = set(''.join(pattern)) - {' '}
        dump('%s/medievalrpg/recipe/%s.json' % (DATA, name), {'type': 'minecraft:crafting_shaped', 'category': category, 'pattern': list(pattern),
                                                             'key': {k: keys[k] for k in sorted(used)}, 'result': {'id': m + name, 'count': 1}})

    shaped('hunting_knife', 'equipment', ' i', 'os')
    shaped('hunter_table', 'building', 'lol', 'ppp', 'p p')
    dump(DATA + '/medievalrpg/recipe/bestiary.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': [keys['k'], keys['o'], keys['f']],
                                                     'result': {'id': m + 'bestiary', 'count': 1}})
    shaped('hunter_sword', 'equipment', ' i', 'bi', 'hb')
    shaped('hunter_bow', 'equipment', ' bs', 'c s', ' bs')
    shaped('hunter_staff', 'equipment', '  g', ' b ', 'w  ')
    shaped('hunter_helmet', 'equipment', 'hih', 'h h')
    shaped('hunter_chestplate', 'equipment', 'h h', 'hih', 'hch')
    shaped('hunter_leggings', 'equipment', 'hih', 'h h', 'h h')
    shaped('hunter_boots', 'equipment', 'h h', 'i i')
    dump(DATA + '/medievalrpg/loot_table/blocks/hunter_table.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': m + 'hunter_table'}],
                                                                                                        'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    tags = {'item/swords': ['hunter_sword'], 'item/enchantable/bow': ['hunter_bow'], 'item/enchantable/durability': ['hunter_bow', 'hunter_staff', 'hunting_knife'],
            'item/head_armor': ['hunter_helmet'], 'item/chest_armor': ['hunter_chestplate'], 'item/leg_armor': ['hunter_leggings'], 'item/foot_armor': ['hunter_boots'],
            'block/mineable/axe': ['hunter_table']}
    for path, values in tags.items():
        file = '%s/minecraft/tags/%s.json' % (DATA, path)
        tag = json.load(open(file)) if os.path.exists(file) else {'values': []}
        tag['values'] += [m + v for v in values if m + v not in tag['values']]
        dump(file, tag)


def main():
    pieces, layers = armour()
    items = dict(materials(), **{'essence_' + prey: essence(prey) for prey in PREY}, **tools(), **pieces)
    blocks = table()
    for name, image in items.items():
        image.save('%s/textures/item/%s.png' % (ra.ASSETS, name))
    for name, image in blocks.items():
        image.save('%s/textures/block/%s.png' % (ra.ASSETS, name))
    for i, layer in enumerate(layers):
        layer.save('%s/textures/models/armor/hunter_layer_%d.png' % (ra.ASSETS, i + 1))
    models(items)
    data()
    pictures = list(items.values()) + list(blocks.values())
    page = Image.new('RGBA', (8 * 72, (len(pictures) + 7) // 8 * 72 + 136), (139, 139, 139, 255))
    for i, image in enumerate(pictures):
        big = image.resize((64, 64), Image.NEAREST)
        page.paste(big, (i % 8 * 72 + 4, i // 8 * 72 + 4), big)
    for i, image in enumerate(layers):
        big = image.resize((256, 128), Image.NEAREST)
        page.paste(big, (i * 264 + 4, page.height - 132), big)
    page.save(os.path.join(rm.ART, 'previews', 'hunter.png'))


if __name__ == '__main__':
    main()
