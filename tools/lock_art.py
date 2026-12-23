"""The art of the locked chests: the icon of the lockpick and the lock of the picking screen.

It writes textures/item/lockpick.png, models/item/lockpick.json and textures/gui/lock/{plate,cylinder,pick,wrench}.png.
Run from the project root: python3 tools/lock_art.py
"""
import json, math, os, random
from PIL import Image

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/medievalrpg')
INKS = {'o': (38, 32, 34), 'd': (84, 82, 92), 'i': (132, 132, 142), 'l': (184, 186, 194), 'w': (224, 226, 230),
        'c': (150, 84, 50), 'C': (196, 118, 72), 'k': (100, 52, 32)}
ICON = ['................',
        '............ooo.',
        '...........owwlo',
        '..........oloolo',
        '..........oo.oo.',
        '.........oo.....',
        '........olio....',
        '.......olio.....',
        '......olio......',
        '.....olio.......',
        '....okio........',
        '...oCck.........',
        '..oCcko.........',
        '.oCcko..........',
        '.ocko...........',
        '..oo............']
IRON = [(40, 36, 38), (62, 58, 62), (88, 84, 88), (114, 110, 112), (142, 138, 138), (172, 168, 164)]
BRASS = [(66, 40, 20), (104, 68, 30), (146, 100, 44), (184, 134, 62), (214, 168, 90), (240, 206, 134)]


def shade(ramp, light):
    return ramp[max(0, min(len(ramp) - 1, int(light * len(ramp))))] + (255,)


def disc(size, draw):
    """An image drawn pixel by pixel: draw(dx, dy, distance to the middle, angle) gives a colour or None."""
    image = Image.new('RGBA', (size, size))
    middle = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            dx, dy = x - middle, y - middle
            colour = draw(dx, dy, math.hypot(dx, dy), math.atan2(dy, dx))
            if colour:
                image.putpixel((x, y), colour)
    return image


def plate(rng):
    grain = {}

    def draw(dx, dy, d, a):
        if d > 55.5:
            return None
        lit = 0.5 - (dx + dy) / 150
        noise = grain.setdefault((int(dx) // 2, int(dy) // 2), rng.uniform(-0.06, 0.06))
        if d > 54:
            return IRON[0] + (255,)
        if d > 46:  # An iron ring with a bright inner edge.
            return shade(IRON, lit + 0.1 + noise + (0.2 if d < 47.5 else 0) - (0.25 if d > 52.5 else 0))
        for k in range(8):  # Rivets.
            rx, ry = 50 * math.cos(k * math.pi / 4 + math.pi / 8), 50 * math.sin(k * math.pi / 4 + math.pi / 8)
            if math.hypot(dx - rx, dy - ry) < 3:
                return shade(BRASS, 0.6 - (dx - rx + dy - ry) / 8)
        if d > 44.5:
            return BRASS[0] + (255,)
        if d < 26:
            return IRON[0] + (255,)
        if d < 28:
            return shade(BRASS, 0.2 - (dx + dy) / 120)
        if abs(d - 36) < 0.8:
            return shade(BRASS, 0.25)
        tick = (a / math.pi * 12 + 0.5) % 1
        if dy < 0 and 38 < d < 43 and abs(tick - 0.5) < 0.09:
            return BRASS[0] + (255,)
        return shade(BRASS, 0.55 - (dx + dy) / 170 + noise + 0.05 * math.sin(d * 2.4))

    # Rivets sit on the ring: drawn over it.
    base = disc(112, draw)
    middle = 55.5
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        rx, ry = middle + 50 * math.cos(a), middle + 50 * math.sin(a)
        for y in range(112):
            for x in range(112):
                d = math.hypot(x - rx, y - ry)
                if d < 3.2:
                    base.putpixel((x, y), BRASS[0] + (255,) if d > 2.4 else shade(BRASS, 0.65 - (x - rx + y - ry) / 7))
    return base


def cylinder(rng):
    def draw(dx, dy, d, a):
        if d > 23.5:
            return None
        if d > 22.3:
            return IRON[0] + (255,)
        if math.hypot(dx, dy + 5) < 5.2 or (abs(dx) < 2 + max(0, dy + 2) * 0.16 and -4 < dy < 14):  # The keyhole.
            edge = math.hypot(dx, dy + 5) > 4.2 and dy < -2
            return (30, 22, 20, 255) if edge else (12, 9, 10, 255)
        if abs(abs(dx) - 15) < 1 and abs(dy) < 1.6:
            return IRON[1] + (255,)
        return shade(IRON, 0.72 - (dx + dy) / 75 + rng.uniform(-0.05, 0.05) - (0.2 if d > 20.6 else 0))
    return disc(48, draw)


def pick():
    """Its tip at the left; the handle at the right."""
    image = Image.new('RGBA', (74, 7))
    for x in range(74):
        for y in range(7):
            colour = None
            if x < 50:
                if y in (2, 3, 4) and x > 1:
                    colour = {2: IRON[5], 3: IRON[4], 4: IRON[1]}[y]
                if x < 5 and y in (0, 1):
                    colour = IRON[5] if x < 3 else IRON[3]
            else:
                if 0 < y < 6 or 52 < x < 71:
                    colour = {0: BRASS[0], 1: (196, 118, 72), 2: (176, 100, 60), 3: (150, 84, 50), 4: (128, 68, 42), 5: (100, 52, 32), 6: BRASS[0]}[y]
                    if (x - 50) % 6 == 5 and 0 < y < 6:
                        colour = (78, 40, 26)
            if colour:
                image.putpixel((x, y), colour + (255,))
    return image


def wrench():
    """The bar that turns the cylinder, hanging from the keyhole."""
    image = Image.new('RGBA', (8, 52))
    for y in range(52):
        for x in range(8):
            if 2 <= x <= 5:
                image.putpixel((x, y), IRON[{2: 5, 3: 4, 4: 3, 5: 1}[x]] + (255,))
            elif y > 44 and x in (1, 6):
                image.putpixel((x, y), IRON[2] + (255,))
    return image


def main():
    rng = random.Random(7)
    icon = Image.new('RGBA', (16, 16))
    for y, row in enumerate(ICON):
        assert len(row) == 16, (y, len(row))
        for x, ink in enumerate(row):
            if ink != '.':
                icon.putpixel((x, y), INKS[ink] + (255,))
    icon.save(os.path.join(ASSETS, 'textures/item/lockpick.png'))
    with open(os.path.join(ASSETS, 'models/item/lockpick.json'), 'w') as f:
        json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'medievalrpg:item/lockpick'}}, f, indent=2)
        f.write('\n')
    folder = os.path.join(ASSETS, 'textures/gui/lock')
    os.makedirs(folder, exist_ok=True)
    for name, image in {'plate': plate(rng), 'cylinder': cylinder(rng), 'pick': pick(), 'wrench': wrench()}.items():
        image.save(os.path.join(folder, name + '.png'))


if __name__ == '__main__':
    main()
