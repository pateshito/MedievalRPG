"""The seal and the key of the guild halls, and the altar where their founders are called (stronghold/GuildHalls.java).

Run from the project root: python3 tools/hall_art.py. A sheet with everything larger goes to build/previews/halls.png.
"""
import json, os, random, zlib
from PIL import Image

import royal_art
from royal_art import ASSETS, picture, poly
from skill_icons import ball, beam, blob, disk, group, path

MOD = 'medievalrpg:'
ITEMS = {
    # Red wax on a ribbon, with the four marks of the guilds.
    'guild_seal': [poly([(3.4, 8), (6.4, 9.4), (4.6, 15.4), (3.4, 13.6), (1.4, 14.4)], 'g', 2), poly([(12.4, 8), (9.4, 9.4), (11.2, 15.4), (12.4, 13.6), (14.4, 14.4)], 'g', 3),
                   disk(8, 6.4, 6.2, 'r', 3), disk(8, 6.4, 4.4, 'r', 2), blob({(8, 3), (7, 4), (8, 4), (5, 6), (6, 6), (10, 6), (11, 6), (8, 8), (7, 9), (8, 9)}, 'g', 4), ball(8, 6.4, 1.4, 'g')],
    # Old, heavy, and it is warm.
    'founder_key': [beam((7.4, 8.6), (14, 2), 0.9, 'g'), beam((11.4, 4.8), (13.6, 7), 0.8, 'g'), beam((13.2, 3), (15.2, 5), 0.8, 'g'), ball(5, 11, 4, 'g'), disk(5, 11, 1.9, 'k', 1), ball(5, 11, 1.3, 'a')],
}
# The mark of each guild on the top of its altar, and the colour of its light.
GUILDS = {
    'adventurers': ((156, 232, 255), ('..x..x..', '...xx...', '...xx...', '..x..x..', '.x....x.', 'xx....xx')),
    'merchants': ((255, 208, 64), ('..xxxx..', '.x....x.', '.x.xx.x.', '.x.xx.x.', '.x....x.', '..xxxx..')),
    'smiths': ((255, 122, 32), ('xxxxxxx.', '.xxxxxxx', '...xx...', '...xx...', '..xxxx..', '.xxxxxx.')),
    'mages': ((154, 140, 255), ('...xx...', '...xx...', 'xxxxxxxx', '.xxxxxx.', '.xx..xx.', 'xx....xx')),
}


def stone(name, x, y):
    rng = random.Random(zlib.crc32(('%s %d %d' % (name, x, y)).encode()))
    edge = 26 if y == 0 or x == 0 else -26 if y == 15 or x == 15 else 0
    v = 92 + edge + rng.randint(-9, 9)
    return v, v, v + 8


def lit(colour, much):
    return tuple(round(c * much + 60 * (1 - much)) for c in colour)


def top(guild):
    colour, mark = GUILDS[guild]
    out = Image.new('RGB', (16, 16))
    for x in range(16):
        for y in range(16):
            ring = max(abs(x - 7.5), abs(y - 7.5))
            out.putpixel((x, y), lit(colour, .55) if ring == 5.5 and (x + y) % 3 else stone('top', x, y))
    for y, row in enumerate(mark):
        for x, one in enumerate(row):
            if one == 'x':
                out.putpixel((4 + x, 5 + y), lit(colour, 1 - y * .06))
    return out


def side(guild):
    colour = GUILDS[guild][0]
    out = Image.new('RGB', (16, 16))
    for x in range(16):
        for y in range(16):
            c = stone('side', x, y)
            if y in (3, 12):
                c = tuple(v - 30 for v in c)
            # Three hollows, one for each seal.
            if 5 <= y <= 10 and x % 5 in (1, 2, 3) and 0 < x < 15:
                deep = y in (5, 10) or x % 5 in (1, 3)
                c = tuple(v // 2 for v in c) if deep else lit(colour, .95)
            out.putpixel((x, y), c)
    return out


def dump(path_, value):
    os.makedirs(os.path.dirname(path_), exist_ok=True)
    with open(path_, 'w') as f:
        json.dump(value, f, indent=2)
        f.write('\n')


def main():
    sheet = []
    for name, layers in ITEMS.items():
        image = picture(layers)
        image.save('%s/textures/item/%s.png' % (ASSETS, name))
        dump('%s/models/item/%s.json' % (ASSETS, name), {'parent': 'minecraft:item/generated', 'textures': {'layer0': MOD + 'item/' + name}})
        sheet.append(image)
    for guild in GUILDS:
        for part, image in (('top', top(guild)), ('side', side(guild))):
            image.save('%s/textures/block/founder_altar_%s_%s.png' % (ASSETS, guild, part))
            sheet.append(image)
        texture = MOD + 'block/founder_altar_%s_' % guild
        dump('%s/models/block/founder_altar_%s.json' % (ASSETS, guild), {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
            'top': texture + 'top', 'side': texture + 'side', 'bottom': 'minecraft:block/polished_deepslate'}})
    dump('%s/blockstates/founder_altar.json' % ASSETS, {'variants': {'guild=' + guild: {'model': MOD + 'block/founder_altar_' + guild} for guild in GUILDS}})
    dump('%s/models/item/founder_altar.json' % ASSETS, {'parent': MOD + 'block/founder_altar_adventurers'})
    page = Image.new('RGB', (10 * 136, 144), (222, 202, 160))
    for i, image in enumerate(sheet):
        big = image.convert('RGBA').resize((128, 128), Image.NEAREST)
        page.paste(big, (8 + i * 136, 8), big)
    os.makedirs('build/previews', exist_ok=True)
    page.save('build/previews/halls.png')


if __name__ == '__main__':
    main()
