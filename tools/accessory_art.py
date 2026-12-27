#!/usr/bin/env python3
"""The accessories (accessory/Trinket.java): how they look when they are worn, and their icons.

  assets/medievalrpg/accessories/shapes.json       the boxes of tools/accessory_shapes.py, with the place of each face in the texture
  assets/medievalrpg/textures/entity/accessories.png    that texture
  assets/medievalrpg/textures/item/*.png, models/item/*.json
  art/blockbench/previews/accessories.png          every icon, larger

Run from the project root: python3 tools/accessory_art.py
"""
import json
import math
import pathlib
import random
import zlib
from PIL import Image

import brush
from accessory_data import SLOTS
from accessory_shapes import BARE, SHAPES

ASSETS = pathlib.Path("src/main/resources/assets/medievalrpg")
COLORS = dict(gold=(240, 190, 70), bronze=(198, 128, 72), silver=(198, 208, 222), iron=(142, 150, 164), black=(62, 56, 74), dark=(92, 66, 54), leather=(150, 96, 58),
              red=(204, 48, 52), ember=(255, 132, 40), frost=(136, 214, 250), venom=(128, 224, 72), blue=(64, 104, 196), navy=(48, 66, 124), white=(238, 236, 228),
              bone=(230, 218, 184), purple=(118, 66, 164), pink=(244, 140, 176), yellow=(250, 212, 74), amber=(255, 190, 62), teal=(38, 104, 116), cyan=(74, 236, 226),
              leaf=(88, 158, 70), fur=(158, 120, 88), hide=(112, 78, 60), straw=(226, 190, 104), stone=(140, 142, 150), wood=(168, 116, 68), web=(226, 226, 236),
              troll=(108, 134, 88), pearl=(240, 228, 236), sky=(112, 184, 232))
TONES = {name: brush.ramp(color) for name, color in COLORS.items()}
LETTERS = dict(g='gold', B='bronze', s='silver', i='iron', k='black', d='dark', l='leather', r='red', e='ember', f='frost', v='venom', b='blue', n='navy', w='white', o='bone',
               p='purple', P='pink', y='yellow', a='amber', t='teal', c='cyan', m='leaf', u='fur', h='hide', S='straw', T='stone', W='wood', x='web', z='troll', q='pearl', K='sky')
SOFT = {'fur': 1.1, 'hide': 0.5, 'straw': 0.9, 'leather': 0.45, 'dark': 0.4, 'troll': 0.8, 'stone': 0.7, 'wood': 0.6, 'bone': 0.4, 'leaf': 0.4, 'blue': 0.3, 'red': 0.25,
        'purple': 0.3, 'navy': 0.25, 'sky': 0.35, 'web': 0.4}
# What the letters of the fronts in accessory_shapes.py mean. The others are the box's own paint, and o its light tone.
FRONT = {'g': ('gold', 2.6), 'G': ('gold', 4), 'F': ('frost', 4), 'k': ('black', 1), 'y': ('yellow', 3), 's': ('silver', 3), 'w': ('white', 3), 'W': ('white', 4), 'r': ('red', 3), 'v': ('venom', 4)}


def tone(name, level):
    level = max(0.4, min(4, level))
    low = min(3, int(level))
    return tuple(round(a + (b - a) * (level - low)) for a, b in zip(TONES[name][low], TONES[name][low + 1]))


# ---- worn

LIGHT = dict(top=0.6, bottom=-1.1, front=0.1, back=0, left=-0.3, right=-0.3)
SIDES = ('top', 'bottom', 'front', 'back', 'left', 'right')  # In the order of client/TrinketLayer.java.


def face(box, side):
    """The picture of one side. Those with a drawing are as large as it."""
    w, h, d = box['size']
    paint = box['paint']
    rows = box.get(side)
    cut = box.get('cut')
    outline = box.get('front') or box.get('back')
    if cut and not rows and side in ('front', 'back') and d < 1:
        rows = [row[::-1] for row in outline or ()] or None
    wide, tall = {'top': (w, d), 'bottom': (w, d), 'front': (w, h), 'back': (w, h), 'left': (d, h), 'right': (d, h)}[side]
    wide, tall = (len(rows[0]), len(rows)) if rows else (max(1, round(wide)), max(1, round(tall)))
    if cut and outline and d < 1 and side in ('left', 'right'):
        tall = len(outline)
    out = Image.new('RGBA', (wide, tall))
    dice = random.Random(zlib.crc32(repr((sorted(box.items(), key=str), side)).encode()))
    rough = SOFT.get(paint, 0.12)
    strands = [dice.uniform(-rough, rough) for _ in range(wide)]
    for y in range(tall):
        for x in range(wide):
            level = 2.9 + LIGHT[side]
            if box.get('glow'):
                level = 3.4 + (0.6 if x == 0 and y == 0 else 0) - (0.5 if wide > 1 and x == wide - 1 and y == tall - 1 else 0)
            else:
                if tall > 2:
                    level += 0.45 if y == 0 else -0.55 if y == tall - 1 else 0
                if wide > 2:
                    level += 0.25 if x == 0 else -0.35 if x == wide - 1 else 0
                if paint in ('fur', 'troll', 'web', 'sky') or box.get('cut'):
                    level += strands[x] * 0.7 + dice.uniform(-rough, rough) * 0.4
                elif paint == 'straw':
                    level += 0.5 if (x + y) % 2 else -0.35
                else:
                    level += dice.uniform(-rough, rough)
            name = paint
            if rows:
                letter = rows[y][x]
                if letter == '.' and cut:
                    continue
                if letter in FRONT:
                    name, base = FRONT[letter]
                    level += base - 3
                elif letter == 'o':
                    level += 0.8
            elif cut and outline and d < 1:
                edge = outline[0 if side == 'top' else -1][min(x, len(outline[0]) - 1)] if side in ('top', 'bottom') else outline[y][0 if side == 'left' else -1]
                if edge == '.':
                    continue
            out.putpixel((x, y), tone(name, level) + (255,))
    return out


def worn():
    faces, boxes, shapes = {}, [], {}
    for name, parts in SHAPES.items():
        out = []
        for part in parts:
            each = []
            for box in part['boxes']:
                pictures = [face(box, side) for side in SIDES]
                keys = [(p.size, p.tobytes()) for p in pictures]
                faces.update(zip(keys, pictures))
                one = {'at': [round(v, 3) for v in box['at']], 'size': [round(v, 3) for v in box['size']], 'faces': keys}
                if box.get('glow'):
                    one['glow'] = True
                each.append(one)
                boxes.append(one)
            value = {'bone': part['bone'], 'boxes': each}
            if any(part['turn']) or any(part['pivot']):
                value.update(pivot=list(part['pivot']), turn=list(part['turn']))
            out.append(value)
        shapes[name] = {'parts': out, **({'covers': True} if name in BARE else {})}
    # The tallest first, in rows.
    wide, places, x, y, row = 256, {}, 0, 0, 0
    for key in sorted(faces, key=lambda k: (-k[0][1], -k[0][0], k[1])):
        w, h = key[0]
        if x + w > wide:
            x, y, row = 0, y + row, 0
        places[key] = (x, y, w, h)
        x, row = x + w, max(row, h)
    tall = next(size for size in (64, 128, 256, 512, 1024) if size >= y + row)
    sheet = Image.new('RGBA', (wide, tall))
    for key, (x, y, _, _) in places.items():
        sheet.paste(faces[key], (x, y))
    for box in boxes:
        box['faces'] = [list(places[key]) for key in box['faces']]
    (ASSETS / 'accessories').mkdir(exist_ok=True)
    (ASSETS / 'accessories/shapes.json').write_text(json.dumps({'texture': [wide, tall], 'shapes': shapes}, separators=(',', ':')) + '\n')
    sheet.save(ASSETS / 'textures/entity/accessories.png')
    print(len(shapes), 'shapes,', len(boxes), 'boxes,', len(faces), 'faces in', sheet.size)


# ---- icons

class Icon(brush.Icon):
    tones = TONES

    def art(self, *rows, x=1, y=1, depth=2, strength=0.62, middle=2.8):
        """Every patch of the same letter is a rounded thing of that material."""
        patches = {}
        for j, row in enumerate(rows):
            for i, letter in enumerate(row):
                if letter in LETTERS:
                    patches.setdefault(letter, set()).add((x + i, y + j))
        for letter, points in patches.items():
            self.relief(points, LETTERS[letter], depth, strength, middle)
        return self

    def dots(self, name, level, *points):
        self.set(points, name, level)
        return self


def oval(cx, cy, rx, ry):
    return {(x, y) for x in range(16) for y in range(16) if ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1}


def ring(metal, *stone, x=5, y=1, thick=2.0):
    icon = Icon()
    icon.relief(oval(7.5, 9.5, 5, 5) - oval(7.5, 9.5, 5 - thick, 5 - thick), metal, 2, 0.7)
    return icon.art(*stone, x=x, y=y)


def necklace(chain, *pendant, x=4, y=7):
    icon = Icon()
    loop = {(i, j) for i in range(16) for j in range(1, 12) if abs(math.hypot((i - 7.5) * 0.95, j - 4.2) - 5.6) < 0.62}
    for i, j in loop:
        icon.set([(i, j)], chain, 3.99 if (i + j) % 2 and i < 8 else 3 if (i + j) % 2 or i < 8 else 2)
    return icon.art(*pendant, x=x, y=y)


def bracelet(paint, *more, x=1, y=1, wide=0):
    icon = Icon()
    outer = oval(7.5, 8.2, 6.6, 5.2 + wide)
    inner = oval(7.5, 6.4 - wide, 4.7, 2.7)
    icon.relief(outer, paint, 2, 0.6)
    icon.set(inner, paint, 1)
    icon.set({p for p in inner if (p[0], p[1] - 2) in inner}, paint, 1)
    for p in inner:
        if (p[0], p[1] - 2) in inner:
            icon.cells.pop(p, None)
    return icon.art(*more, x=x, y=y)


def glove(paint, cuff, *more, x=1, y=1):
    hand = ('..a.aa.a.....', '.aa.aa.aa....', '.aa.aa.aa....', '.aaaaaaaa....', '.aaaaaaaa.aa.', '.aaaaaaaaaaa.', '.aaaaaaaaaa..', '..aaaaaaaa...', '..aaaaaaa....', '.ccccccccc...', '.ccccccccc...',
            '.ccccccccc...')
    return Icon().art(*(row.replace('a', paint).replace('c', cuff) for row in hand), x=1, y=2).art(*more, x=x, y=y)


def cape(paint, clasp, *more, x=1, y=1, collar=None):
    rows = ('....cc.cc....', '...cccccccc..', '...aaaaaaaa..', '...aaaaaaaa..', '..aaaaaaaaa..', '..aaaaaaaaaa.', '..aaaaaaaaaa.', '.aaaaaaaaaaa.', '.aaaaaaaaaaa.', '.aaaaaaaaaaaa', 'aaaaaaaaaaaaa', 'aaaaaaaaaaaaa',
            'aa.aaaa.aaa.a')
    icon = Icon().art(*(row.replace('a', paint).replace('c', collar or paint) for row in rows), x=1, y=2, strength=0.5)
    for j in range(5, 15):
        for i in (5, 10):
            if (i, j) in icon.cells:
                icon.set([(i, j)], LETTERS[paint], 2)
    return icon.art(clasp * 2, clasp * 2, x=7, y=3).art(*more, x=x, y=y)


def belt(paint, *more, x=1, y=1):
    rows = ('..aaaaaaaaaa..', '.aa........aa.', 'aa..........aa', 'aa..........aa', 'aaa........aaa', 'aaaaaaaaaaaaaa', '.aaaaaaaaaaaa.', '..aaaaaaaaaa..')
    icon = Icon()
    icon.art(*(row.replace('a', paint) for row in rows), x=1, y=4)
    icon.set({(i, 4) for i in range(3, 13)} | {(2, 5), (13, 5)}, LETTERS[paint], 2)
    return icon.art(*more, x=x, y=y)


GEM = ('.aaaa.', 'aaaaaa', '.aaaa.', '..aa..')
gem = lambda letter: tuple(row.replace('a', letter) for row in GEM)


def pearls():
    icon = Icon()
    for x, y in ((1, 1), (13, 1), (1, 3), (13, 3), (2, 5), (12, 5), (3, 7), (11, 7), (5, 9), (9, 9)):
        icon.dots('pearl', 4, (x, y)).dots('pearl', 3, (x + 1, y), (x, y + 1)).dots('purple', 3, (x + 1, y + 1))
    icon.relief(oval(7.5, 11.5, 2.3, 2.3), 'pearl', 3, 0.7)
    return icon.dots('white', 4, (7, 10), (6, 11))


def icons():
    out = {
        'ember_ring': ring('gold', '..e...', '..ee.e', '.eaaee', 'eeaaae', '.eaae.').dots('white', 4, (7, 4)),
        'frost_ring': ring('silver', '..ff..', '.ffff.', '.ffff.', 'ffffff', '.ffff.').dots('white', 4, (7, 2), (6, 3), (7, 3)),
        'venom_ring': ring('black', '..vv..', '.vvvv.', 'vvvvvv', '.vvvv.').dots('white', 4, (7, 2)).dots('black', 1, (8, 3), (8, 4)),
        'blood_ring': ring('black', '..rr..', '.rrrr.', 'rrrrrr', 'rrrrrr', '.rrrr.').dots('white', 4, (6, 3)).dots('red', 3, (12, 7), (12, 8)),
        'miner_ring': ring('iron', '.TTTT.', 'TTTTTT', 'TTTTTT', '.TTTT.').dots('cyan', 4, (7, 2), (9, 3), (6, 3)).dots('gold', 4, (8, 4)),
        'fisher_ring': ring('silver', 'bb.bbb.', '.bbbbbb', '.bbbbb.', 'bb.bb..', x=4).dots('white', 4, (9, 2)).dots('black', 0, (9, 3)),
        'piglin_ring': ring('gold', 'gggggggg', 'gPPPPPPg', '.PPPPPP.', '.PPPPPP.', '..PPPP..', x=4, y=1, thick=2.4).dots('black', 0, (6, 3), (9, 3)).dots('red', 1, (7, 5), (8, 5)),
        'signet_ring': ring('gold', 'gggggg', 'grrrrg', 'grrrrg', 'grrrrg', 'gggggg', thick=2.2).dots('yellow', 4, (6, 2), (8, 2), (6, 3), (7, 3), (8, 3), (9, 3), (9, 2)),
        'giant_ring': ring('stone', 'TTTTTTTT', 'TTaaaaTT', 'TTaaaaTT', 'TTTTTTTT', x=4, thick=2.8).dots('white', 4, (6, 2)),

        'healing_pendant': necklace('silver', '..www...', '.wwwww..', 'wwwwwww.', 'wwwwwww.', '.wwwww..', '..www...', x=4, y=8).dots('red', 3, (7, 9), (7, 10), (7, 11), (7, 12), (6, 10), (6, 11), (8, 10), (8, 11), (5, 10), (9, 10), (9, 11), (5, 11)),
        'tooth_necklace': necklace('leather', 'oo.......oo', 'oo.oo.oo.oo', '.o.oo.oo.o.', '...oo.oo...', '...o...o...', x=2, y=8).dots('red', 3, (7, 9), (7, 10)),
        'pearl_necklace': pearls(),
        'sun_amulet': necklace('gold', '...gg...', '.g.gg.g.', '..aaaa..', 'ggaaaagg', 'ggaaaagg', '..aaaa..', '.g.gg.g.', '...gg...', x=4, y=7).dots('white', 4, (7, 10), (6, 10)),
        'moon_amulet': necklace('silver', '..sss..', '.sss...', 'sss....', 'sss....', 'sss...s', '.sssss.', '..sss..', x=4, y=8).dots('frost', 4, (9, 9), (10, 10), (9, 11)),
        'everflame_pendant': necklace('gold', '.gg.gg.', 'geeeeeg', 'geaaaeg', 'geaaaeg', '.geaeg.', '..geg..', '...g...', x=4, y=8).dots('white', 4, (6, 10)),
        'guild_medal': Icon().art('bb......bb', 'bbb....bbb', '.bbb..bbb.', '..bbbbbb..', '...bbbb...', x=3, y=1).art('..gggg..', '.gggggg.', 'gggrrggg', 'ggrrrrgg', 'ggrrrrgg', 'gggrrggg', '.gggggg.', '..gggg..', x=4, y=6).dots('white', 4, (6, 7), (5, 8)),
        'bone_trophy': necklace('leather', 'oo.oooo.oo', '.oooooooo.', '..oooooo..', '..oooooo..', '...oooo...', 'oo.oooo.oo', '.o......o.', x=3, y=8).dots('black', 0, (6, 10), (9, 10), (6, 11), (9, 11), (7, 12), (8, 12)),

        'straw_hat': Icon().art('.....SSSS.....', '....SSSSSS....', '...SSSSSSSS...', '...rrrrrrrr...', '...rrrrrrrr...', '.SSSSSSSSSSSS.', 'SSSSSSSSSSSSSS', 'SSSSSSSSSSSSSS', '.SSSSSSSSSSSS.', y=3).art('.r', 'rr', '.r', x=10, y=6),
        'explorer_hat': Icon().art('....ll.lll....', '...llllllll...', '...llllllll...', '...llllllll...', '...dddddddd...', 'l..dddddddd..l', 'llllllllllllll', '.llllllllllll.', '...llllllll...', y=3).art('gg', 'gg', x=5, y=7).dots('leather', 1, (8, 4), (8, 5)),
        'flower_crown': Icon().art('...mmmmmmmm...', '.mmm......mmm.', 'mm..........mm', 'mm..........mm', 'mmm........mmm', '.mmmmmmmmmmmm.', '...mmmmmmmm...', y=5),
        'feathered_cap': Icon().art('.........rr...', '........rrr...', '.......rrr....', '..mmm.rrr.....', '.mmmmmrrm.....', '.mmmmmmmmmm...', 'mmmmmmmmmmmm..', 'lllllllllllll.', 'llllllllllllll', '......mmmmmmmm', y=2).dots('white', 4, (11, 3), (10, 4), (9, 5)),
        'monocle': Icon().art('..gggg..', '.gggggg.', 'ggffffgg', 'ggffffgg', 'ggffffgg', 'ggffffgg', '.gggggg.', '..gggg..', x=2, y=2).dots('white', 4, (5, 4), (4, 5), (5, 5), (4, 6)).dots('gold', 3, (10, 9), (11, 11), (11, 13)).dots('gold', 4, (11, 10), (11, 12), (12, 14)),
        'fallen_crown': Icon().art('k.....k......k', 'k....kk.....kk', 'kk...kkk...kk.', 'kk..kkkk..kkk.', 'kkkkkkkkkkkkk.', '.kkkkkkkkkkkk.', '.kkkkkkkkkkkk.', '.gggggggggggg.', '..ggggggggggg.', y=3, middle=3.1).art('pp', 'pp', 'pp', x=7, y=7).dots('pink', 4, (7, 7)).dots('purple', 4, (3, 9), (4, 9), (11, 9), (12, 9)),
        'plague_mask': Icon().art('...kkkkkk.....', '...kkkkkk.....', '...pppppp.....', 'kkkkkkkkkkkk..', '..hhhhhhhh....', '..hhhhhhhhh...', '..hhhhhhhhhhh.', '..hhhhhhhhhhhh', '..hhhhhhh..hhh', '...hhhhh.....h', '...hhhh.......', y=2).art('ggg', 'gvg', 'ggg', x=6, y=6).dots('venom', 4, (7, 7)),

        'archer_bracer': Icon().art('...lllllll....', '..lllllllll...', '..lllllllll...', '..dddddddddd..', '...lllllllll..', '...lllllllll..', '...lllllllll..', '...dddddddddd.', '....lllllllll.', '....lllllllll.', '.....lllllll..', y=2).art('s', 's', '.', 's', 's', 's', '.', 's', 's', x=7, y=3),
        'spiked_bracelet': bracelet('dark', 's.....s.....s', 'ss...sss...ss', '.s....s....s.', x=1, y=11).dots('silver', 3, (0, 7), (15, 7), (1, 7), (14, 7)).dots('iron', 4, (4, 10), (7, 11), (11, 10)),
        'gladiator_bracelet': bracelet('gold', '.rrrr.', 'rrrrrr', 'rrrrrr', '.rrrr.', x=5, y=9, wide=0.8).dots('white', 4, (6, 10)).dots('bronze', 2, (2, 8), (3, 10), (12, 10), (13, 8)),
        'festival_bracelet': bracelet('red').art('ry', 'ry', 'r.', '.y', x=11, y=11),
        'storm_bracelet': bracelet('silver', '..ff..', '.ffff.', 'ffffff', '.ffff.', '..ff..', x=5, y=8).dots('white', 4, (7, 9), (6, 10), (8, 11), (7, 11)).dots('navy', 3, (2, 9), (3, 10), (12, 10), (13, 9)),
        'claw_bracelet': bracelet('fur', 'o..o..o', 'oo.oo.oo', 'oo.oo.oo', '.o..o..o', x=3, y=11).dots('red', 3, (2, 9), (3, 10), (5, 11), (10, 11), (12, 10), (13, 9)),

        'rabbit_charm': Icon().art('.......ll...', '......l..l..', '......l..l..', '.....ggggg..', '.....ggggg..', '....uuuuuu..', '....uuuuu...', '...uuuuuu...', '..uuuuuu....', '.wwwuuu.....', 'wwwwww......', 'wwwww.......', x=2, y=2),
        'cloud_feather': Icon().art('.........www', '.......wwwww', '......wwwwww', '.....wwwwww.', '....wwwwwww.', '...wwwwwww..', '...wwwwww...', '..wwwwww....', '..wwww......', '.ff.........', 'ff..........', 'f...........', x=2, y=2, strength=0.4, middle=3.2)
            .dots('frost', 3, (12, 4), (11, 5), (10, 6), (9, 7), (8, 8), (7, 9), (6, 10), (5, 11), (10, 9), (12, 7)),
        'champion_relic': Icon().art('.ssssssssss.', 'ssssssssssss', 'ssnnnnnnnnss', 'ssnnnnnnnnss', 'ssnnnnnnnnss', 'ssnnnnnnnnss', '.ssnnnnnnss.', '.ssnnnnnnss.', '..ssnnnnss..', '...ssnnss...', '....ssss....', '.....ss.....', x=2, y=2).art('..gg..', '..gg..', 'gggggg', '..gg..', '..gg..', x=5, y=5).dots('yellow', 4, (7, 5), (7, 6), (7, 7)),
        'lucky_coin': Icon().art('...gggggg...', '..gggggggg..', '.gggggggggg.', 'gggggggggggg', 'gggggggggggg', 'gggggggggggg', 'gggggggggggg', 'gggggggggggg', 'gggggggggggg', '.gggggggggg.', '..gggggggg..', '...gggggg...', x=2, y=2, depth=3)
            .dots('bronze', 2, (5, 5), (6, 5), (9, 5), (10, 5), (5, 6), (10, 6), (6, 9), (7, 10), (8, 10), (9, 9), (5, 8), (10, 8)).dots('white', 4, (4, 4), (5, 3), (12, 2), (13, 1), (12, 0), (11, 1)),
        'hourglass': Icon().art('gggggggggg', 'gggggggggg', '.ffffffff.', '.faaaaaaf.', '..faaaaf..', '...faaf...', '....aa....', '...faff...', '..ffaaff..', '.ffaaaaff.', '.faaaaaaf.', 'gggggggggg', 'gggggggggg', x=3, y=1).dots('white', 4, (5, 3), (5, 10)),
        'echo_charm': Icon().art('.....kk.....', '....k..k....', '....tttt....', '...tttttt...', '..tttttttt..', '..tttttttt..', '..tttttttt..', '..tttttttt..', '...tttttt...', '...tttttt...', '....tttt....', '.....tt.....', x=2, y=2).dots('cyan', 4, (7, 6), (8, 6), (6, 7), (9, 7), (7, 8), (8, 9), (7, 10), (7, 7), (8, 8)).dots('cyan', 3, (2, 6), (1, 8), (2, 10), (13, 6), (14, 8), (13, 10)),
        'leaf_brooch': Icon().art('.........mmm', '......mmmmmm', '....mmmmmmmm', '...mmmmmmmmm', '..mmmmmmmmm.', '..mmmmmmmmm.', '.mmmmmmmmm..', '.mmmmmmmm...', '.mmmmmmm....', '..mmmm......', '.gg.........', 'gg..........', x=2, y=2, depth=3).dots('gold', 4, (12, 3), (11, 4), (10, 5), (9, 6), (8, 7), (7, 8), (6, 9), (5, 10), (4, 11)).dots('gold', 3, (8, 5), (7, 6), (10, 8), (9, 9), (12, 6)),
        'goblin_firecracker': Icon().art('........l.aa', '......lll.ea', '.....l......', '.rrr.rrr.rrr', '.rrr.rrr.rrr', '.rrr.rrr.rrr', 'yyyyyyyyyyyy', 'yyyyyyyyyyyy', '.rrr.rrr.rrr', '.rrr.rrr.rrr', '.rrr.rrr.rrr', '.rrr.rrr.rrr', x=2, y=2).dots('white', 4, (13, 1), (14, 3)).dots('ember', 4, (11, 1), (14, 1)),
        'pocket_magnet': Icon().art('...rrrrrr...', '..rrrrrrrr..', '.rrrrrrrrrr.', '.rrrr..rrrr.', 'rrrr....rrrr', 'rrrr....rrrr', 'rrrr....rrrr', 'rrrr....rrrr', 'ssss....ssss', 'ssss....ssss', x=2, y=2).dots('yellow', 4, (7, 9), (8, 10), (7, 11), (8, 13), (4, 13), (11, 13)).dots('bronze', 4, (7, 3), (8, 3)),
        'soul_lantern': Icon().art('....iiii....', '...i....i...', '...iiiiii...', '..iiiiiiii..', '..iccccccii.'[:11] + '.', '..icccccci..', '..icccccci..', '..icccccci..', '..icccccci..', '..iiiiiiii..', '...iiiiii...', x=2, y=2).dots('white', 4, (7, 8), (8, 9), (7, 9), (8, 10), (7, 10), (7, 7)).dots('teal', 1, (6, 6), (9, 6)),
        'tide_conch': Icon().art('..........qq', '........PPq.', '......qqPP..', '....PPqqP...', '...PPPPqq...', '..qqPPPP....', '.qqqqPPPP...', 'PPqqqqPPP...', 'PPPPqqqPP...', 'PPPkkPqPP...', '.PPPkkPP....', '..PPPPP.....', x=2, y=2, depth=2)
            .dots('white', 4, (4, 8), (6, 6), (9, 4)).dots('purple', 2, (6, 11), (7, 12)),

        'scaffold_harness': Icon().art('.ll......ll.', '.lll....lll.', '.lll....lll.', '..lll..lll..', '..llllllll..', '...llggll...', '...lggggl...', '...llggll...', '..lll..lll..', '.lll....lll.', 'llllllllllll', 'liilllllliil', x=2, y=2).dots('black', 0, (7, 8), (8, 8)),
        'fur_mantle': Icon().art('...xxx..xxx...', '..xxxxxxxxxx..', '.xxxxxxxxxxxx.', 'xxxxxxxxxxxxxx', 'xxuxxuxxuxxuxx', 'uuuuuuuuuuuuuu', 'uuuuuuuuuuuuuu', 'uuuuuuuuuuuuuu', '.uuuuuuuuuuuu.', '.uuuuuuuuuuuu.', '..u.uuu.uuu.u.', y=3, strength=0.5)
            .art('gg', 'gg', x=7, y=6).dots('fur', 1, (3, 9), (3, 10), (6, 10), (6, 11), (9, 10), (9, 11), (12, 9), (12, 10)).dots('web', 2, (4, 5), (8, 4), (11, 5), (6, 6)),
        'militia_tabard': Icon().art('.bbb..bbb.', 'bbbb..bbbb', 'bbbbbbbbbb', 'bbbbbbbbbb', 'bbbbbbbbbb', 'bbbbbbbbbb', 'bbbbbbbbbb', 'bbbbbbbbbb', 'yyyyyyyyyy', 'bbbbbbbbbb', 'bbbbbbbbbb', 'yyyy..yyyy', '.bb....bb.', x=3, y=1, strength=0.45).art('w..w', 'wwww', '.ww.', '.ww.', 'wwww', x=6, y=4),
        'forge_apron': Icon().art('...dd..dd...', '..dd....dd..', '..llllllll..', '..llllllll..', '..llllllll..', 'dddddddddddd', '.llllllllll.', '.llllllllll.', '.llllllllll.', '.llllllllll.', '.llllllllll.', '..llllllll..', x=2, y=2, strength=0.45).art('ee', 'ee', x=7, y=5).art('iiii', '.BB.', '.BB.', '.BB.', x=6, y=9).dots('ember', 4, (4, 12), (11, 11)),
        'captain_coat': Icon().art('..nnn....nnn..', '.ggnnnwwnnngg.', '.gnnnnwwnnnng.', 'nnnynnwwnnynnn', 'nnnnynnnnynnnn', 'nn.nnynnynn.nn', 'nn.nngnngnn.nn', 'gg.rrrrrrrr.gg', '...nngnngnn...', '..nnnnnnnnnn..', '..nnnnggnnnn..', '..nnnn..nnnn..', '..gggg..gggg..', y=2),
        'troll_hide': Icon().art('zz..zz...zz...', 'zzzzzzz.zzzz..', '.zzzzzzzzzzzz.', '.zzzzzzzzzzzz.', '..zzzzzzzzzz..', '..zzzzzzzzzz..', '..zzzzzzzzzz..', '..zzzzzzzzzzz.', '.zzzzzzzzzzzzz', 'zzzzzz.zzzz.zz', 'zz.zz...zz....', y=3, depth=3).dots('leaf', 1, (6, 7), (9, 6), (10, 9), (5, 10), (8, 9)).dots('bone', 4, (3, 4), (6, 4), (10, 4)).dots('bone', 3, (3, 5), (6, 5), (10, 5)),

        'gardener_gloves': glove('m', 'S', '.P.', 'PyP', '.P.', x=5, y=6),
        'boxing_gloves': Icon().art('....rrrrrr...', '...rrrrrrrr..', '..rrrrrrrrrr.', '.rrrrrrrrrrr.', '.rrrrrrrrrrr.', '.rrrrrrrrrrr.', '.rrrrrrrrrr..', '..rrrrrrrr...', '...wwwwwww...', '...wwwwwww...', '...rrrrrrr...', y=2, depth=4).dots('red', 1, (3, 7), (4, 8), (5, 8), (6, 7), (6, 6)).dots('white', 4, (7, 4), (6, 5)),
        'thief_gloves': glove('k', 'd', '....s..', '....ss.', '...s...', '..s....', '.s.....', x=4, y=9).dots('dark', 3, (3, 7), (4, 7), (5, 7), (6, 7), (7, 7), (8, 7)),
        'builder_gloves': glove('l', 'S', 'iiii', 'iiii', x=4, y=7).dots('dark', 2, (2, 8), (3, 8), (8, 8), (9, 8)),
        'molten_gloves': glove('k', 'k').dots('ember', 4, (3, 5), (4, 6), (4, 7), (5, 8), (7, 5), (7, 6), (6, 7), (8, 8), (9, 7), (10, 7)).dots('amber', 4, (5, 7), (7, 8), (3, 12), (5, 12), (7, 12), (9, 12)),
        'silk_gloves': glove('p', 'k').dots('web', 4, (3, 4), (4, 5), (5, 6), (6, 7), (7, 8), (8, 9), (8, 5), (7, 6), (5, 8), (4, 9)).dots('web', 3, (3, 7), (9, 7), (6, 5), (6, 9)).art('rr', 'rr', x=5, y=11),

        'travelers_cloak': None, 'coin_pouch': None,
        'gliding_cape': Icon().art('......ss......', 'KK....ss....KK', 'KKKK.wwww.KKKK', 'KKKKKKKKKKKKKK', 'KKKKKKKKKKKKKK', 'KKKKKKKKKKKKKK', '.KKKKKKKKKKKK.', '.KKKKKKKKKKKK.', '..KK.KKKK.KK..', '..K...KK...K..', '......KK......', y=3, strength=0.45)
            .dots('white', 4, (2, 6), (3, 8), (4, 10), (5, 7), (6, 9), (7, 11), (13, 6), (12, 8), (11, 10), (10, 7), (9, 9), (8, 11)),
        'night_cloak': cape('p', 's', '.ww', 'ww.', 'ww.', 'www', '.ww', x=6, y=7, collar='k').dots('white', 4, (4, 8), (11, 7), (10, 12), (4, 12)),
        'war_cape': cape('r', 'g', 'y.yy.y', 'y.yy.y', 'yyyyyy', 'yyyyyy', '......', 'yyyyyy', x=5, y=7, collar='u').dots('red', 2, (7, 9), (8, 9)),

        'potion_belt': belt('l', '..WW...WW..', '..ww...ww..', '.rrrr.vvvv.', '.rrrr.vvvv.', '.rrrr.vvvv.', x=2, y=9).dots('white', 4, (4, 11), (9, 11)),
        'champion_belt': belt('d', '.gggggg.', 'gggggggg', 'ggrrrrgg', 'ggrrrrgg', 'gggggggg', '.gggggg.', x=4, y=8).dots('white', 4, (6, 10)).dots('gold', 3, (2, 10), (13, 10), (2, 9), (13, 9)),
        'rider_belt': belt('l', '..iiii..', '.i....i.', '.i....i.', '.i....i.', 'iiiiiiii', x=4, y=9),
        'runner_sash': belt('r', 'rrr.', 'rrrr', '.rrr', '.rrr', '.yyy', x=10, y=9).art('rr', 'rr', 'yy', x=8, y=11).dots('yellow', 3, (3, 9), (5, 10), (7, 10)),
        'innkeeper_spoon': Icon().art('.......WWWW', '......WWWWWW', '......WWWWWW', '......WWWWWW', '......WWWWW', '.....WWWW...', '....WW......', '...WW.......', '..WW........', '.WW.........', 'WW..........', 'l...........', x=2, y=2).art('.dd.', 'dddd', '.dd.', x=9, y=3).dots('ember', 4, (10, 4), (11, 4)),
        'rune_belt': belt('l', 'TTTT.TTTT.TTTT'[:14], 'TTTT.TTTT.TTTT'[:14], 'TTTT.TTTT.TTTT'[:14], 'TTTT.TTTT.TTTT'[:14], '.....TTTT.....', x=1, y=8).dots('cyan', 4, (2, 9), (3, 10), (7, 9), (7, 10), (8, 10), (7, 11), (12, 9), (12, 10), (13, 9)),
    }
    crown = out['flower_crown']
    for i, (x, y) in enumerate(((1, 6), (4, 9), (8, 10), (12, 8), (9, 4), (5, 4), (13, 5))):
        petals = ('red', 'white', 'pink', 'blue', 'pink', 'yellow', 'white')[i]
        crown.dots(petals, 4, (x, y - 1), (x - 1, y)).dots(petals, 3, (x + 1, y), (x, y + 1)).dots('yellow' if petals != 'yellow' else 'ember', 4, (x, y))
    party = out['festival_bracelet']
    for (x, y), (color, _) in list(party.cells.items()):
        if y > 8 and x < 12 or y > 6 and x < 3:
            party.set([(x, y)], ('red', 'yellow', 'blue', 'leaf')[(x + y) // 2 % 4], 4 if y < 11 else 3)
    return {name: icon for name, icon in out.items() if icon}


def main():
    worn()
    drawn = icons()
    assert set(drawn) == set(SLOTS), set(drawn) ^ set(SLOTS)
    sheet = Image.new('RGBA', (11 * 72, -(-len(drawn) // 11) * 72), (90, 90, 100, 255))
    for i, (name, icon) in enumerate(drawn.items()):
        picture = icon.image()
        picture.save(ASSETS / f'textures/item/{name}.png')
        (ASSETS / f'models/item/{name}.json').write_text(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": f"medievalrpg:item/{name}"}}, indent=2) + '\n')
        sheet.alpha_composite(picture.resize((64, 64), 0), (i % 11 * 72 + 4, i // 11 * 72 + 4))
    sheet.save('art/blockbench/previews/accessories.png')
    print(len(drawn), 'icons')


if __name__ == '__main__':
    main()
