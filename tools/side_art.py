"""The icons of the war between the Crown and the Legion: the war banner, the letter of the Dark King and the royal pardon.

Run from the project root: python3 tools/side_art.py. It writes textures/item and models/item of each.
"""
import json
import os

from PIL import Image

ASSETS = 'src/main/resources/assets/medievalrpg'
INKS = {
    'k': (24, 18, 26), 'K': (44, 34, 48), 'd': (66, 50, 72), 'r': (120, 24, 28), 'R': (168, 40, 40), 'w': (226, 220, 204), 'W': (178, 168, 150),
    'b': (62, 40, 24), 'B': (98, 66, 38), 'n': (136, 96, 56), 'i': (150, 152, 160), 'I': (212, 214, 220),
    'p': (222, 200, 154), 'P': (240, 224, 186), 'q': (184, 156, 108), 'Q': (128, 100, 62), 'l': (104, 82, 56),
    'g': (214, 164, 48), 'G': (250, 214, 104), 'h': (146, 100, 26), 'u': (46, 78, 150), 'U': (78, 118, 200), 'v': (30, 50, 104),
}
ICONS = {
    'war_banner': [
        '.......iI.......',
        '......iIIi......',
        '.nBBBBBnBBBBBBn.',
        '..kKKKKKKKKKKk..',
        '..kKKwwwwwwKKk..',
        '..kKwwwwwwwwKk..',
        '..kKwkkwwkkwKk..',
        '..kKwkkwwkkwKk..',
        '..kKKwwkkwwKKk..',
        '..kKKKwwwwKKKk..',
        '..kKKKWkWkKKKk..',
        '..kRKKKKKKKKRk..',
        '..rRRKKRRKKRRr..',
        '..rRr.rRRr.rRr..',
        '...r...nB...r...',
        '.......nB.......',
    ],
    'black_letter': [
        '................',
        '..QQQQQQQQQQQ...',
        '..QKKKKKKKKKKQ..',
        '..QKdKKKKKKdKQ..',
        '..QKKdKKKKdKKQ..',
        '..QKKKdKKdKKKQ..',
        '..QKKKKrrKKKKQ..',
        '..QKKKrRRrKKKQ..',
        '..QKKrRwwRrKKQ..',
        '..QKdrRwwRrdKQ..',
        '..QKKKrRRrKKKQ..',
        '..QKKKKrrKKKKQ..',
        '..QKKKKKKKKKKQ..',
        '..QQQQQQQQQQQQ..',
        '................',
        '................',
    ],
    'royal_pardon': [
        '................',
        '..QqqqqqqqqqqQ..',
        '.QPPPPPPPPPPPPQ.',
        '.QqqqqqqqqqqqqQ.',
        '..QPPPPPPPPPPQ..',
        '..QPllllPlllPQ..',
        '..QPPPPPPPPPPQ..',
        '..QPlllPllllPQ..',
        '..QPPPPPPPPPPQ..',
        '..QPllllPPhhPQ..',
        '..QPPPPPPhGGhQ..',
        '.QqqqqqqhGggGhQ.',
        '.QPPPPPPhgGGghQ.',
        '..QqqqqqqhgghQ..',
        '........uUvUu...',
        '........uv.vu...',
    ],
}


def main():
    for name, rows in ICONS.items():
        icon = Image.new('RGBA', (16, 16))
        assert len(rows) == 16, name
        for y, row in enumerate(rows):
            assert len(row) == 16, (name, y, len(row))
            for x, ink in enumerate(row):
                if ink != '.':
                    icon.putpixel((x, y), INKS[ink] + (255,))
        icon.save(os.path.join(ASSETS, f'textures/item/{name}.png'))
        with open(os.path.join(ASSETS, f'models/item/{name}.json'), 'w') as f:
            json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': f'medievalrpg:item/{name}'}}, f, indent=2)
            f.write('\n')


if __name__ == '__main__':
    main()
