"""What the special classes put in the world: runes, totems, traps and the flask of the plague.

  textures/entity/special/rune_*.png     circles of light, grey: the game gives them their colour
  textures/entity/special/totem_*.png    same boxes as totem() in client/SpecialRenderers.java
  textures/entity/special/trap_*.png     same boxes as trap() there
  textures/entity/special/rat.png        same boxes as rat() there
  textures/item/plague_flask.png and its model

Run from the project root: python3 tools/special_art.py
"""
import json, math, os, random, zlib
from PIL import Image, ImageDraw, ImageFilter

import brush

ASSETS = 'src/main/resources/assets/medievalrpg/'
OUT = ASSETS + 'textures/entity/special/'


def dice(name):
    return random.Random(zlib.crc32(name.encode()))


# ---- runes: strokes of each sign, in a square of -1 to 1

SIGNS = {
    'fire': [[(0, -.75), (.5, .05), (.3, .6), (-.3, .6), (-.5, .05), (0, -.75)], [(-.18, .4), (0, 0), (.18, .4)]],
    'ward': [[(-.5, -.5), (.5, -.5), (.5, .1), (0, .7), (-.5, .1), (-.5, -.5)], [(0, -.5), (0, .4)]],
    'frost': [[(0, -.7), (0, .7)], [(-.6, -.35), (.6, .35)], [(-.6, .35), (.6, -.35)], [(-.2, -.6), (0, -.4), (.2, -.6)], [(-.2, .6), (0, .4), (.2, .6)]],
    'mend': [[(0, -.65), (0, .65)], [(-.55, 0), (.55, 0)], [(-.35, -.45), (0, -.65), (.35, -.45)], [(-.35, .45), (0, .65), (.35, .45)]],
    'thunder': [[(-.65, -.4), (-.3, .1), (0, -.4), (.3, .1), (.65, -.4)], [(0, -.1), (0, .7)], [(-.25, .45), (0, .7), (.25, .45)]],
    'anchor': [[(0, -.7), (0, .65)], [(-.55, .2), (-.4, .55), (0, .7), (.4, .55), (.55, .2)], [(-.3, -.35), (.3, -.35)]],
}


def rune(name):
    big = 256
    lines = Image.new('L', (big, big))
    draw = ImageDraw.Draw(lines)
    mid = big / 2

    def circle(r, width):
        draw.ellipse((mid - r, mid - r, mid + r, mid + r), outline=255, width=width)
    circle(122, 7)
    circle(94, 5)
    for i in range(24):
        a = math.pi * 2 * i / 24
        inner, outer = (100, 116) if i % 3 else (94, 120)
        draw.line((mid + math.cos(a) * inner, mid + math.sin(a) * inner, mid + math.cos(a) * outer, mid + math.sin(a) * outer), fill=255, width=5)
    for i in range(4):
        a = math.pi / 4 + math.pi / 2 * i
        x, y = mid + math.cos(a) * 80, mid + math.sin(a) * 80
        draw.polygon([(x, y - 9), (x + 9, y), (x, y + 9), (x - 9, y)], fill=255)
    for stroke in SIGNS[name]:
        draw.line([(mid + x * 72, mid + y * 72) for x, y in stroke], fill=255, width=12, joint='curve')
    glow = lines.filter(ImageFilter.GaussianBlur(9))
    size = 128
    out = Image.new('RGBA', (size, size))
    small, halo = lines.resize((size, size), Image.BOX), glow.resize((size, size), Image.BOX)
    for y in range(size):
        for x in range(size):
            line, light = small.getpixel((x, y)), halo.getpixel((x, y))
            away = math.hypot(x - (size - 1) / 2, y - (size - 1) / 2) * 2 / size
            floor = 40 if away < 0.95 else 0
            alpha = max(line, light * 2 // 3, floor)
            tone = 215 + int(40 * line / 255)
            if alpha > 25: out.putpixel((x, y), (tone, tone, tone, alpha))
    return out


# ---- totems

WOOD = brush.ramp((150, 104, 66))
PAINTS = dict(heal=(96, 196, 104), storm=(108, 150, 236), war=(206, 58, 48), earth=(188, 128, 62), fire=(240, 132, 40), wind=(196, 228, 226))
BONE = brush.ramp((232, 222, 196))


def box(image, u, v, w, h, d, paint):
    """Calls {paint}(face, x, y, width, height) for every pixel of each face of a box."""
    for face, x0, y0, fw, fh in (('top', u + d, v, w, d), ('bottom', u + d + w, v, w, d), ('right', u, v + d, d, h), ('front', u + d, v + d, w, h),
                                 ('left', u + d + w, v + d, d, h), ('back', u + d + w + d, v + d, w, h)):
        for y in range(fh):
            for x in range(fw):
                c = paint(face, x, y, fw, fh)
                if c: image.putpixel((x0 + x, y0 + y), tuple(c) + (255,))


# Faces of the two heads, by rows: # dark, o paint, + light paint, w bone, e glowing eye.
FACES = {
    'heal': (['oooooooo', 'o##oo##o', '#ee##ee#', 'o##oo##o', 'oo+oo+oo', '+oo##oo+', 'o+#ww#+o', 'oo####oo', 'oooooooo'], ['++ooo++', '#######', '#ee#ee#', 'oo#o#oo', 'o+###+o', 'o#www#o', 'oo###oo', 'ooooooo']),
    'storm': (['#oooooo#', '##o##o##', 'oe#oo#eo', 'o##++##o', 'oo++++oo', 'o######o', '#w#ww#w#', '#w#ww#w#', 'o######o'], ['+o+o+o+', 'ooooooo', '##ooo##', '#ee#ee#', 'oo+++oo', '#######', '#w#w#w#', 'o#####o']),
    'war': (['oo####oo', '##oooo##', '#e#oo#e#', 'oo#oo#oo', '+oo##oo+', '#oooooo#', '#w####w#', '#w#ww#w#', '########'], ['#o+++o#', '##ooo##', 'o##o##o', '#ee#ee#', '+o###o+', 'w#####w', 'w#w#w#w', 'o#####o']),
    'earth': (['oooooooo', '########', '#ee##ee#', '########', 'ooo##ooo', 'oo####oo', '+oooooo+', 'o######o', 'oooooooo'], ['ooooooo', '#######', '#e###e#', 'ooo#ooo', 'oo###oo', '+ooooo+', 'o#####o', 'ooooooo']),
    'fire': (['o+oooo+o', '+##oo##+', 'o#e##e#o', '+o#oo#o+', 'o++##++o', 'o######o', '#e#ee#e#', '#eeeeee#', 'o######o'], ['+o+o+o+', '#+ooo+#', '##o+o##', '#ee#ee#', 'o+###+o', '#eeeee#', 'o#eee#o', 'oo###oo']),
    'wind': (['oooooooo', 'o###o###', '##eoo#e#', 'o###o###', 'oo++++oo', 'ooo##ooo', 'oo#ee#oo', 'oo#ee#oo', 'ooo##ooo'], ['oo+++oo', 'o##o##o', '#ee#ee#', 'o##o##o', 'oo+++oo', 'oo###oo', 'o#eee#o', 'oo###oo']),
}


def totem(name):
    paint, rnd = brush.ramp(PAINTS[name]), dice('totem' + name)
    eye = tuple(min(255, int(c * 0.35 + 255 * 0.65)) for c in PAINTS[name])
    out = Image.new('RGBA', (64, 64))
    grain = {}

    def wood(face, x, y, w, h):
        if face in ('top', 'bottom'):
            ring = max(abs(x - (w - 1) / 2), abs(y - (h - 1) / 2))
            return WOOD[(3, 2, 4, 2, 1)[int(ring) % 5]]
        level = grain.setdefault((face, x, w), rnd.choice((2, 2, 3, 3, 3, 4)))
        if x in (0, w - 1): level = max(1, level - 1)
        return WOOD[max(1, level - (rnd.random() < .12))]

    def base(face, x, y, w, h):
        stone = brush.ramp((128, 122, 118))
        return stone[rnd.choice((2, 2, 3, 3, 1 if y else 4))]

    def head(rows, band):
        def paint_head(face, x, y, w, h):
            if face == 'front':
                mark = rows[y][x]
                return {'#': WOOD[0], 'o': wood(face, x, y, w, h), '+': paint[3], 'w': BONE[3], 'e': eye}[mark]
            if face in ('right', 'left', 'back'):
                if y in band: return paint[4 if y == band[0] else 2]
                if face == 'back' and 2 <= x < w - 2 and y == band[-1] + 2: return paint[3]
            return wood(face, x, y, w, h)
        return paint_head
    box(out, 0, 0, 10, 2, 10, base)
    box(out, 0, 12, 8, 9, 8, head(FACES[name][0], (0, 1)))
    box(out, 0, 30, 7, 8, 7, head(FACES[name][1], (6, 7)))
    # The beak, the wings with their feathers and the crest.
    box(out, 32, 12, 2, 2, 3, lambda face, x, y, w, h: BONE[3 if face == 'top' else 2] if name in ('wind', 'storm') else paint[3 if y == 0 else 1])

    def wing(face, x, y, w, h):
        if face not in ('front', 'back'): return WOOD[1]
        if x > 0 and y == h - 1 and x % 2: return None
        return (paint[4] if y == 0 else paint[3] if y < 3 else WOOD[2]) if x % 2 == 0 else (paint[2] if y < 3 else WOOD[1])
    box(out, 32, 18, 8, 5, 1, wing)
    box(out, 32, 30, 3, 4, 3, lambda face, x, y, w, h: paint[4 if face == 'top' else 3 if x < w - 1 else 2] if y < 2 else WOOD[2])
    return out


# ---- traps

def trap(name):
    out, rnd = Image.new('RGBA', (64, 32)), dice('trap' + name)
    iron, plank, rope = brush.ramp((142, 144, 152)), brush.ramp((132, 92, 58)), brush.ramp((206, 176, 122))

    def plate(face, x, y, w, h):
        if face not in ('top', 'bottom'):
            return None if name == 'snare' else (iron if name == 'spikes' else plank)[1]
        dx, dy = x - (w - 1) / 2, y - (h - 1) / 2
        if name == 'snare':
            # A noose and its end, over a few leaves.
            away = math.hypot(dx, dy)
            if 4.6 <= away <= 6.2: return rope[4 if (x + y) % 3 == 0 else 3 if away < 5.4 else 2]
            if abs(dx - dy) < 1 and 0 <= away < 4.6: return rope[2 + (x % 2)]
            return brush.ramp((92, 128, 58))[rnd.choice((2, 3))] if rnd.random() < .16 else None
        edge = x in (0, w - 1) or y in (0, h - 1)
        if name == 'spikes':
            if edge: return iron[4 if x == 0 or y == 0 else 1]
            return iron[0] if (x - 2) % 4 < 2 and (y - 2) % 4 < 2 else iron[2 + (rnd.random() < .3)]
        if edge: return iron[3 if x == 0 or y == 0 else 1]
        if y % 4 == 0: return plank[0]
        return (224, 96, 32) if abs(dx) + abs(dy) in (4, 5) else plank[2 + (rnd.random() < .35)]
    box(out, 0, 0, 14, 1, 14, plate)
    box(out, 0, 16, 1, 3, 1, lambda face, x, y, w, h: iron[4 if y == 0 else 3 if y == 1 else 2])
    box(out, 8, 16, 4, 3, 4, lambda face, x, y, w, h: brush.ramp((190, 54, 40))[4 if face == 'top' and (x, y) == (1, 1) else 1 if y == h - 1 else 3 if x else 2])
    return out


# ---- the rats of the ratmen

def rat():
    out, rnd = Image.new('RGBA', (48, 24)), dice('rat')
    fur, skin = brush.ramp((104, 88, 78)), brush.ramp((214, 146, 142))

    def coat(face, x, y, w, h):
        if face == 'bottom': return fur[4]
        return fur[1 if face == 'top' and x in (w // 2 - 1, w // 2) else 3 if rnd.random() < .3 else 2]

    def head(face, x, y, w, h):
        if face in ('left', 'right') and (x, y) == (1, 1): return (226, 40, 40)
        return coat(face, x, y, w, h)
    box(out, 0, 0, 4, 4, 7, coat)
    box(out, 0, 11, 3, 3, 2, coat)
    box(out, 22, 0, 3, 3, 3, head)
    box(out, 22, 6, 2, 2, 2, lambda face, x, y, w, h: skin[3] if face == 'front' and y == 0 else (240, 236, 220) if face == 'front' else fur[3])
    box(out, 34, 0, 2, 2, 1, lambda face, x, y, w, h: skin[2] if face == 'front' and y else fur[1])
    box(out, 10, 11, 1, 1, 8, lambda face, x, y, w, h: skin[3 if (x + y) % 3 else 1])
    box(out, 0, 16, 1, 2, 2, lambda face, x, y, w, h: skin[2] if y == h - 1 else fur[1])
    return out


# ---- the flask

def flask():
    rows = ['................', '......bbbb......', '......cccc......', '......gllg......', '......g..g......', '.....gg..gg.....', '....gl....gg....', '...gl......gg...',
            '...gvvVvvvvvg...', '..gvVVvvVvvvvg..', '..gvVvvvvvVvdg..', '..gvvvvVvvvddg..', '..gvvvvvvvvddg..', '...gvvvvvdddg...', '....gggggggg....', '................']
    tones = dict(b=(120, 82, 50), c=(88, 58, 38), g=(70, 92, 84), l=(236, 250, 240), v=(134, 204, 44), V=(206, 246, 110), d=(82, 146, 34))
    out = Image.new('RGBA', (16, 16))
    for y, row in enumerate(rows):
        for x, mark in enumerate(row):
            if mark in tones: out.putpixel((x, y), tones[mark] + (255,))
            elif 4 <= y <= 7 and 'g' in row[:x] and 'g' in row[x:]: out.putpixel((x, y), (188, 216, 208, 120))
    return out


def main():
    os.makedirs(OUT, exist_ok=True)
    made = {**{f'rune_{name}': rune(name) for name in SIGNS}, **{f'totem_{name}': totem(name) for name in PAINTS}, **{f'trap_{name}': trap(name) for name in ('snare', 'fire', 'spikes')}}
    for name, image in made.items(): image.save(f'{OUT}{name}.png')
    rat().save(OUT + 'rat.png')
    flask().save(ASSETS + 'textures/item/plague_flask.png')
    with open(ASSETS + 'models/item/plague_flask.json', 'w') as file:
        json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'medievalrpg:item/plague_flask'}}, file, indent=2)
        file.write('\n')


if __name__ == '__main__':
    main()
