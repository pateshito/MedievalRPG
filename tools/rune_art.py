"""What dwarves use: the icons, models and recipes of the runestone, the runes and the forge.

Its table and its window are those of all the races, from bench_art.py. A sheet goes to art/blockbench/previews/runes.png.

Run from the project root: python3 tools/rune_art.py
"""
import json, os
from PIL import Image

import brush
import race_models as rm
import robot_art as ra

DATA = 'src/main/resources/data'
STONE = brush.ramp((128, 130, 140))
# Colour, what it takes besides runestones, how many of these, and its sign. The colours are those of Rune.java.
RUNES = {
    'temper': (0xC9CED8, 'iron_ingot', 1, ('..#..', '.###.', '#.#.#', '..#..', '..#..', '..#..', '..#..')),
    'fury': (0xE0483C, 'flint', 1, ('#....', '##...', '#.#..', '#..#.', '#.#..', '##...', '#....')),
    'stone': (0xA59A8C, 'deepslate', 1, ('#...#', '#...#', '##.##', '#.#.#', '#...#', '#...#', '#...#')),
    'haste': (0xE08A4C, 'redstone', 1, ('#...#', '.#.#.', '..#..', '#...#', '.#.#.', '..#..', '..#..')),
    'frost': (0x8AD8F0, 'packed_ice', 1, ('..#..', '#.#.#', '.###.', '..#..', '.###.', '#.#.#', '..#..')),
    'mountain': (0x7C9A5C, 'obsidian', 1, ('..#..', '.#.#.', '#...#', '..#..', '.#.#.', '#...#', '#...#')),
    'ember': (0xFF9A30, 'blaze_powder', 2, ('...#.', '..#..', '.#...', '#....', '.#...', '..#..', '...#.')),
    'hearth': (0xF06A3A, 'magma_cream', 2, ('#####', '#...#', '#.#.#', '#.#.#', '#...#', '#...#', '#...#')),
    'seam': (0xF4CC48, 'gold_ingot', 2, ('..#..', '.#.#.', '#...#', '.#.#.', '..#..', '.#.#.', '#...#')),
    'thirst': (0xB02848, 'fermented_spider_eye', 2, ('#...#', '#...#', '.#.#.', '..#..', '..#..', '..#..', '..#..')),
    'thunder': (0xB08CFF, 'lightning_rod', 3, ('...#.', '..#..', '.#...', '.###.', '...#.', '..#..', '.#...')),
    'oath': (0xFFE9A0, 'diamond', 3, ('#...#', '##.##', '#.#.#', '#.#.#', '#.#.#', '..#..', '..#..'))}
TABLET = ('................', '....#######.....', '...##########...', '..###########...', '..############..', '..############..', '..############..', '..############..',
          '..############..', '..############..', '..############..', '..############..', '..############..', '...###########..', '....########....', '................')


class Icon(brush.Icon):
    tones = {'stone': STONE}


def tablet():
    art = Icon()
    art.relief({(x, y) for y, row in enumerate(TABLET) for x, c in enumerate(row) if c == '#'}, 'stone', 2)
    art.set([(3, 11), (4, 12), (11, 3), (12, 4)], 'stone', 1)
    return art


def plain():
    """A runestone with nothing on it: the cuts of a mason and a vein that shines."""
    art = tablet()
    art.tones = dict(art.tones, vein=brush.ramp((96, 176, 214)))
    art.set([(5, 4), (6, 5), (6, 6), (7, 7), (8, 8), (8, 9), (9, 10), (10, 11), (9, 7), (10, 6)], 'vein', 3)
    art.set([(6, 5), (8, 8), (10, 6)], 'vein', 4)
    return art.image()


def rune(color, sign):
    art = tablet()
    rgb = (color >> 16, color >> 8 & 255, color & 255)
    art.tones = dict(art.tones, sign=brush.ramp(rgb), glow=brush.ramp(tuple((a + b) // 2 for a, b in zip(rgb, (128, 130, 140)))))
    cut = {(x + 5, y + 4) for y, row in enumerate(sign) for x, c in enumerate(row) if c == '#'}
    art.set({(x + 1, y + 1) for x, y in cut} - cut, 'stone', 1)
    art.set(cut, 'sign', 3)
    art.set({(x, y) for x, y in cut if (x, y - 1) not in cut}, 'sign', 4)
    return art.image()


def dump(path, value):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(value, f, indent=2)
        f.write('\n')


def main():
    icons = {'runestone': plain(), **{'rune_' + name: rune(color, sign) for name, (color, _, _, sign) in RUNES.items()}}
    for name, image in icons.items():
        image.save('%s/textures/item/%s.png' % (ra.ASSETS, name))
        dump('%s/models/item/%s.json' % (ra.ASSETS, name), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'medievalrpg:item/' + name}})
    for name, (_, item, stones, _) in RUNES.items():
        dump('%s/medievalrpg/recipe/rune_%s.json' % (DATA, name), {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'group': 'medievalrpg:runes',
             'ingredients': [{'item': 'medievalrpg:runestone'}] * stones + [{'item': 'minecraft:' + item}], 'result': {'id': 'medievalrpg:rune_' + name, 'count': 1}})
    dump(DATA + '/medievalrpg/recipe/rune_forge.json', {'type': 'minecraft:crafting_shaped', 'category': 'building', 'pattern': ['iri', 'ppp', 'p p'],
         'key': {'i': {'item': 'minecraft:iron_ingot'}, 'r': {'item': 'medievalrpg:runestone'}, 'p': {'tag': 'minecraft:planks'}}, 'result': {'id': 'medievalrpg:rune_forge', 'count': 1}})
    dump(DATA + '/medievalrpg/loot_table/blocks/rune_forge.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'medievalrpg:rune_forge'}],
         'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    page = Image.new('RGBA', (7 * 104, 2 * 104), (139, 139, 139, 255))
    for i, image in enumerate(icons.values()):
        big = image.resize((96, 96), Image.NEAREST)
        page.paste(big, (i % 7 * 104 + 4, i // 7 * 104 + 4), big)
    page.save(os.path.join(rm.ART, 'previews', 'runes.png'))


if __name__ == '__main__':
    main()
