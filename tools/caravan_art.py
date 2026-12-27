"""The cart of the caravans, with the same boxes as cart() in client/CaravanRenderers.java.

  textures/entity/caravan/cart.png    the wood, the canvas and the goods
  textures/entity/caravan/trim.png    the bands and the hem of the canvas, grey: the game gives them the colour of each race

Run from the project root: python3 tools/caravan_art.py
"""
import os, random, zlib
from PIL import Image

import brush

OUT = 'src/main/resources/assets/medievalrpg/textures/entity/caravan/'
WOOD, DARK, PALE = brush.ramp((142, 98, 60)), brush.ramp((98, 66, 44)), brush.ramp((184, 140, 88))
IRON, CLOTH, SACK = brush.ramp((112, 112, 122)), brush.ramp((226, 214, 186)), brush.ramp((190, 158, 108))
RED, GOLD, BRASS = brush.ramp((158, 52, 44)), brush.ramp((222, 176, 78)), brush.ramp((196, 150, 66))
GREY = brush.ramp((206, 206, 206))


def dice(name):
    return random.Random(zlib.crc32(name.encode()))


def planks(tones, name, across=False, every=4):
    """Boards along the longer side, or across it, each a little different, with their nails."""
    rnd, shade = dice(name), {}

    def paint(face, x, y, w, h):
        lies = (w >= h) != across
        board, along, end = (y, x, w) if lies else (x, y, h)
        tone = shade.setdefault((face, board // every), rnd.choice((2, 3, 3)))
        if board % every == every - 1: return tones[1]
        if along in (1, end - 2) and board % every == 1 and end > 8: return IRON[3]
        if board % every == 0: tone = min(4, tone + 1)
        return tones[max(1, tone - (rnd.random() < .14))]
    return paint


def rod(tones, name):
    rnd = dice(name)

    def paint(face, x, y, w, h):
        if face == 'top': return tones[4 if rnd.random() < .3 else 3]
        if face == 'bottom': return tones[1]
        return tones[max(1, (3 if y == 0 else 2) - (rnd.random() < .15))]
    return paint


def canvas(name, hem):
    """Cloth over hoops: a shadow by each of them, folds between and a few patches."""
    rnd = dice(name)
    patches = [(rnd.randrange(2, 20), rnd.randrange(1, 6)) for _ in range(2)]

    def paint(face, x, y, w, h):
        along = y if face in ('top', 'bottom') else x
        across = x if face in ('top', 'bottom') else y
        if min(w, h) == 1: return CLOTH[2]
        tone = 3
        if along % 8 == 0: tone = 4
        elif along % 8 in (1, 7): tone = 2 if along % 8 == 1 else 3
        elif rnd.random() < .1: tone = 2
        if hem and across == max(0, (w if face in ('top', 'bottom') else h) - 1): tone = 1
        if name != 'top' and face == 'right':
            for a, b in patches:
                if a <= along < a + 3 and b <= across < b + 2: return PALE[4 if (along + across) % 2 else 3]
        if face in ('bottom', 'left') and name != 'side': tone = max(1, tone - 1)
        return CLOTH[tone]
    return paint


def trim(hem):
    def paint(face, x, y, w, h):
        along = y if face in ('top', 'bottom') else x
        across = x if face in ('top', 'bottom') else y
        end = (w if face in ('top', 'bottom') else h) - 1
        if min(w, h) == 1: return None
        if along % 24 in (0, 1, 22, 23): return GREY[4 if along % 24 in (0, 23) else 3]
        if hem and end - 3 <= across < end:
            # Little triangles over the hem.
            return GREY[3] if abs(along % 6 - 2.5) < across - (end - 4) else None
        return None
    return paint


def crate(face, x, y, w, h):
    if x in (0, w - 1) or y in (0, h - 1): return PALE[4 if x == 0 or y == 0 else 2]
    if x == y or x == w - 1 - y: return PALE[3]
    return PALE[1 if (y if w >= h else x) % 3 == 0 else 2]


def barrel(face, x, y, w, h):
    if face in ('top', 'bottom'): return DARK[1] if x in (0, w - 1) or y in (0, h - 1) else WOOD[3 if x % 3 else 1]
    if y in (1, h - 2): return IRON[4 if x == 1 else 3 if x < w - 2 else 2]
    return WOOD[(2, 4, 3, 3, 2, 3, 2, 1)[x % 8]]


def sack(name):
    rnd = dice(name)

    def paint(face, x, y, w, h):
        if face == 'top':
            away = max(abs(x - (w - 1) / 2), abs(y - (h - 1) / 2))
            return RED[3] if 1 <= away < 2 else SACK[4 if away < 1 else 3]
        tone = 3 if 0 < x < w - 1 else 2
        if y == h - 1: tone = 1
        return SACK[max(1, tone - ((x + y) % 2 == 0 and rnd.random() < .5))]
    return paint


def chest(face, x, y, w, h):
    if face == 'front' and 4 <= x <= 5 and 2 <= y <= 4: return BRASS[4 if y == 2 else 3]
    if x in (0, w - 1) or y in (0, h - 1): return BRASS[3 if x == 0 or y == 0 else 2]
    if face not in ('top', 'bottom') and y == 3: return DARK[0]
    return DARK[3 if (x + y) % 5 else 2]


def rug(face, x, y, w, h):
    if h == w or face in ('front', 'back'): return RED[4 if (x, y) == (1, 1) else 2]
    along = y if face in ('top', 'bottom') else x
    if along in (0, 15): return GOLD[4]
    if along in (3, 12): return GOLD[2]
    return RED[3 if face == 'top' or along % 4 else 2]


def lantern(face, x, y, w, h):
    if face in ('top', 'bottom') or y in (0, h - 1): return IRON[2]
    return (255, 236, 160) if x == 1 else (250, 186, 84)


def rim(face, x, y, w, h):
    # The tyre is outside.
    return IRON[3 if y % 3 else 2] if face in ('top', 'bottom') else IRON[2] if y == 0 else WOOD[3 if x % 4 else 1]


def main():
    os.makedirs(OUT, exist_ok=True)
    cart, bands = Image.new('RGBA', (256, 128)), Image.new('RGBA', (256, 128))
    for u, v, w, h, d, paint in (
            (0, 0, 20, 2, 32, planks(WOOD, 'floor')), (0, 34, 1, 6, 32, planks(WOOD, 'side', every=3)),
            (66, 34, 1, 9, 24, canvas('side', True)), (0, 72, 1, 9, 24, canvas('slope', False)), (50, 72, 12, 1, 24, canvas('top', False)),
            (128, 0, 2, 2, 28, rod(DARK, 'shaft')), (128, 30, 18, 2, 5, planks(PALE, 'seat')), (128, 38, 20, 6, 1, planks(WOOD, 'front', every=3)),
            (128, 46, 20, 4, 1, planks(WOOD, 'back')), (128, 52, 24, 2, 2, rod(IRON, 'axle')),
            (188, 0, 2, 2, 7, rim), (228, 0, 1, 14, 1, rod(PALE, 'spoke')), (232, 0, 4, 3, 3, rod(IRON, 'hub')),
            (128, 60, 10, 9, 9, crate), (168, 60, 8, 10, 8, barrel), (128, 80, 8, 7, 7, sack('large')), (160, 80, 10, 8, 8, chest),
            (200, 60, 3, 3, 16, rug), (200, 84, 6, 5, 5, sack('small')), (212, 0, 3, 4, 3, lantern), (212, 10, 1, 9, 1, rod(IRON, 'post'))):
        brush.wrap(cart, u, v, w, h, d, paint)
    for u, v, w, h, d, paint in ((66, 34, 1, 9, 24, trim(True)), (0, 72, 1, 9, 24, trim(False)), (50, 72, 12, 1, 24, trim(False))):
        brush.wrap(bands, u, v, w, h, d, paint)
    cart.save(OUT + 'cart.png')
    bands.save(OUT + 'trim.png')


if __name__ == '__main__':
    main()
