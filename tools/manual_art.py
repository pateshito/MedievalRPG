"""The icon of the adventurer's manual: a crimson leather book with iron corners, a gold rhombus and a ribbon.

It writes textures/item/adventurers_manual.png and models/item/adventurers_manual.json.
Run from the project root: python3 tools/manual_art.py
"""
import json, os
from PIL import Image

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/medievalrpg')
INKS = {'o': (45, 18, 16), 'd': (92, 28, 24), 'r': (142, 42, 34), 'l': (176, 62, 48), 'g': (213, 168, 94), 'y': (246, 214, 140),
        'i': (120, 116, 112), 'I': (170, 166, 160), 'p': (238, 220, 182), 'q': (200, 176, 134), 'b': (58, 92, 140), 'B': (40, 64, 102)}
ROWS = ['................',
        '...oooooooooo...',
        '..odIillllliIo..',
        '..odirrrrrrrio..',
        '..odrrrrgrrrro..',
        '..odrrrgygrrro..',
        '..odrrgyrygrro..',
        '..odrgyrrrygro..',
        '..odrrgyrygrro..',
        '..odrrrgygrrro..',
        '..odrrrrgrrrro..',
        '..odirrrrrrrio..',
        '..odIirrrrriIo..',
        '..oqppppppbppo..',
        '...ooooooobBoo..',
        '..........bB....']


def main():
    image = Image.new('RGBA', (16, 16))
    for y, row in enumerate(ROWS):
        assert len(row) == 16, (y, len(row))
        for x, ink in enumerate(row):
            if ink != '.':
                image.putpixel((x, y), INKS[ink] + (255,))
    image.save(os.path.join(ASSETS, 'textures/item/adventurers_manual.png'))
    with open(os.path.join(ASSETS, 'models/item/adventurers_manual.json'), 'w') as f:
        json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'medievalrpg:item/adventurers_manual'}}, f, indent=2)
        f.write('\n')


if __name__ == '__main__':
    main()
