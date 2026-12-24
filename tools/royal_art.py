"""The regalia of the king, the named weapons of the captains and the warlord, and the two items of errands.

It writes textures/models/armor/royal_layer_1.png and _2.png (as worn), their icons, taken from them, the pictures of the
weapons and of the parcel and the locket, and the models of all of them. The weapons are not items of the mod: client/BossWeaponLooks.java
puts these models on the vanilla item that carries their name.

Run from the project root: python3 tools/royal_art.py. A sheet with everything larger goes to build/previews/regalia.png.
"""
import json, os
from PIL import Image, ImageDraw, ImageFont

import brush
import skill_icons
from skill_icons import ASSETS, Art, ball, beam, blob, disk, grid, group, path, white

T = {name: brush.ramp(color) for name, color in dict(gold=(236, 182, 62), red=(178, 34, 50), fur=(238, 232, 222), blue=(64, 116, 220), green=(56, 176, 104), plum=(92, 48, 104)).items()}
SPOT = (52, 40, 52)
PIECES = {'helmet': 'royal_crown', 'chestplate': 'royal_cuirass', 'leggings': 'royal_leggings', 'boots': 'royal_boots'}


def tone(name, level):
    return T[name][max(0, min(4, level))]


def ermine(x, y, level=3):
    """White fur with the black tips of the tails."""
    return SPOT if (x + (y // 2) * 2) % 4 == 1 and y % 2 == 0 else tone('fur', level + ((x + y) % 3 == 0))


def outer():
    """The crown, the cuirass with its mantle and the boots."""
    out = Image.new('RGBA', (64, 32))
    side = lambda x, w: -(x in (0, w - 1))

    def cap(name, x, y, w, h):  # Velvet inside the crown, and fur where it touches the head.
        if name == 'top':
            return tone('red', 3 + (2 <= x <= 5 and 2 <= y <= 5) + side(x, w) - (y in (0, 7)))
        if name == 'bottom' or y > 4:
            return None
        return ermine(x + (name in ('left', 'right')), 0, 3) if y == 4 else tone('red', 2 if y < 2 else 1)

    def crown(name, x, y, w, h):  # Drawn on the second layer of the head, which stands out from it.
        if name in ('top', 'bottom') or y > 3:
            return None
        if y == 0:
            return tone('gold', 4) if x in (0, 3, 4, 7) else None
        if y == 1:
            return tone('gold', 4 if x in (0, 3) else 3) if x not in (2, 5) else None
        if y == 2:
            return tone('gold', 4 if x % 3 == 0 else 3)
        if name == 'front' and x in (3, 4):
            return tone('red', 4 if x == 3 else 3)
        return tone('blue', 4) if x in (1, 6) else tone('gold', 3 if x < 5 else 2)

    def body(name, x, y, w, h):
        if name == 'bottom':
            return None
        if name == 'top':
            return ermine(x, y)
        if name == 'back':  # The cloak covers all of it.
            if y < 3:
                return ermine(x, y, 3 if y < 2 else 2)
            if y > 9:
                return ermine(x, y) if y == 11 else tone('gold', 3 + (x % 2 == 0))
            return tone('red', (3, 4, 2, 3, 3, 2, 4, 2)[x] - (y > 7))
        if name != 'front':
            return ermine(x, y) if y < 3 else tone('gold', 3 - (y % 3 == 2)) if y < 9 else tone('plum', 3 - x % 2) if y < 11 else tone('gold', 3)
        if y == 0 and 2 <= x <= 5:
            return None
        if y < 3:  # The mantle closes on the breast.
            return ermine(x, y) if y < 2 or x not in (3, 4) else tone('gold', 4)
        if (x, y) in ((3, 3), (4, 3), (3, 4), (4, 4)):  # A sapphire as a clasp.
            return tone('blue', 4 if (x, y) == (3, 3) else 3 if x + y < 8 else 2)
        if x in (0, 7) and y < 10:  # The edges of the cloak.
            return tone('red', 4 if x == 0 else 2)
        if y in (3, 4) and x in (2, 5):
            return tone('gold', 4 if x == 2 else 3)
        if y < 9:  # Gold plate with a ridge in the middle and shaped ribs.
            rib = y == 5 and x in (1, 2, 5, 6) or y == 8
            return tone('gold', (4 if x in (1, 3) else 2 if x == 6 else 3) - rib)
        if y == 9:
            return tone('plum', 4 - (x > 3))
        if y == 10:
            return tone('red', 3) if x in (3, 4) else tone('gold', 4 if x < 3 else 3)
        return tone('plum', 3 - x % 2)

    def arm(name, x, y, w, h):
        if name == 'bottom':
            return None
        if name == 'top':
            return ermine(x, y + 1)
        if y < 3:
            return ermine(x, y, 3 + side(x, w) + (x == 0))
        if y == 3:
            return tone('gold', 4 - (x > 1))
        if y < 7:
            return tone('red', (4, 3, 3, 2)[x] - (y == 6))
        if y < 11:  # Bracers.
            return tone('blue', 4) if name != 'back' and y == 8 and x == 1 else tone('gold', (4, 3, 3, 2)[x] - (y in (8, 9)) + (y == 7 and x == 1))
        return None

    def boot(name, x, y, w, h):
        if name == 'top' or name != 'bottom' and y < 7:
            return None
        if name == 'bottom' or y == 11:
            return tone('plum', 1)
        if y == 7:
            return ermine(x, 0)
        if y == 10:
            return tone('gold', (4, 4, 3, 2)[x])
        return tone('gold', 4) if name == 'front' and x == 1 and y == 8 else tone('red', (4, 3, 3, 2)[x] - (y == 9))

    brush.wrap(out, 0, 0, 8, 8, 8, cap)
    brush.wrap(out, 32, 0, 8, 8, 8, crown)
    brush.wrap(out, 16, 16, 8, 12, 4, body)
    brush.wrap(out, 40, 16, 4, 12, 4, arm)
    brush.wrap(out, 0, 16, 4, 12, 4, boot)
    return out


def inner():
    """The leggings: plum cloth, a gold belt and plates on thighs and knees."""
    out = Image.new('RGBA', (64, 32))

    def belt(name, x, y, w, h):
        if name in ('top', 'bottom') or y < 7:
            return None
        if y < 9:
            return tone('blue', 4 if x == 3 else 3) if name == 'front' and x in (3, 4) else tone('gold', 4 if y == 7 else 2)
        return tone('red', 3 - (x % 3 == 2)) if name == 'front' and 2 <= x <= 5 else tone('plum', 3 - x % 2)

    def leg(name, x, y, w, h):
        if name == 'top':
            return tone('plum', 2)
        if name == 'bottom' or y > 9:
            return None
        if name == 'front' and y in (1, 2, 3) and x in (1, 2):
            return tone('gold', 4 - (x == 2) - (y == 3))
        if y == 5 or y == 6 and name == 'front':  # Knees.
            return tone('gold', (4, 4, 3, 2)[x] - (y == 6))
        return tone('plum', (4, 3, 3, 2)[x] - (y > 6))

    brush.wrap(out, 16, 16, 8, 12, 4, belt)
    brush.wrap(out, 0, 16, 4, 12, 4, leg)
    return out


def dressed(layer):
    """The layer with the crown laid over the cap, as it is seen."""
    flat = layer.copy()
    flat.alpha_composite(layer.crop((32, 0, 64, 16)), (0, 0))
    return flat


def crown_icon(layer):
    """The same pixels as when it is worn, seen a little from above: the back of the crown shows over the velvet."""
    out, seen = Image.new('RGBA', (16, 16)), dressed(layer)
    wide = lambda image: image.resize((10, image.height), Image.NEAREST).crop((0, 0, 10, 5))
    out.alpha_composite(brush.shaded(wide(brush.front(layer, 32, 0, 8, 8, 8, 'back')), 0.72), (3, 3))
    top = layer.crop((8, 0, 16, 8)).resize((10, 3), Image.NEAREST)
    out.alpha_composite(top, (3, 6))
    out.alpha_composite(wide(brush.front(seen, 0, 0, 8, 8, 8)), (3, 8))
    return brush.outlined(out)


def armour_icons(one, two):
    made = {PIECES[piece]: brush.worn_icon(piece, one, two) for piece in ('chestplate', 'leggings', 'boots')}
    return dict({'royal_crown': crown_icon(one)}, **made)


# ---- weapons and errands, with the pieces of the skill icons

def poly(points, name, depth=2):
    """A filled shape with volume."""
    def paint(art):
        cells = set()
        for x in range(16):
            for y in range(16):
                inside = False
                for (ax, ay), (bx, by) in zip(points, points[1:] + points[:1]):
                    if (ay > y) != (by > y) and x < (bx - ax) * (y - ay) / (by - ay) + ax:
                        inside = not inside
                if inside:
                    cells.add((x, y))
        art.relief(cells, name, depth, 0.62)
    return paint


def across(*points):
    """The same points on the other side of the diagonal along which weapons are drawn."""
    return [(15 - y, 15 - x) for x, y in points]


BLADE = (11, 5.4), (9.6, 1.4), (7, 2.2), (4.4, -0.4), (0.4, 3.8), (1.4, 6.4), (3, 7), (2.6, 10), (6.2, 10.4), (8.4, 7.8)
GREAT = (8.8, 6.2), (7.6, 4.4), (10.2, -0.2), (5, 0.4), (0.4, 5), (-0.2, 10.2), (4.4, 7.6), (6.2, 8.8)
WEAPONS = {
    # The cleaver of the orcs: black iron, a chipped edge that never dries and a hook behind.
    'gutsplitter': [beam((1, 14), (13.4, 1.6), 0.8, 'l'), blob({(3, 12), (5, 10)}, 'g', 3), poly([(11, 4), (12.4, 6), (14.8, 5.4), (14.8, 9.8), (12, 8.4), (9.6, 6)], 'k'),
                    group(poly(list(BLADE), 'k'), beam((4, 0), (0.6, 3.6), 0.6, 'i', level=4), beam((1.4, 6.4), (3, 7.4), 0.4, 'i', level=4), beam((3, 7.4), (3, 10), 0.5, 'i', level=4),
                          blob({(1, 5), (2, 4), (2, 5), (3, 3), (4, 8), (4, 9), (5, 9), (3, 4), (3, 5), (4, 7)}, 'r', 3), blob({(8, 4), (6, 6)}, 'i', 3))],
    # The knife of a goblin grown to a sword: crooked, with teeth, a stolen emerald and coins on a string.
    'filcher': [path([(1.6, 13.6), (4.2, 11)], 0.8, 'l'), path([(5.2, 9.8), (8.4, 8), (11.2, 5.4), (12.8, 1.4)], 1.3, 'i'), blob({(6, 8), (8, 6), (10, 4), (11, 2)}, 'i', 1), blob({(7, 10), (9, 9), (11, 8), (13, 5)}, 'g', 4),
                beam((2.6, 8), (7, 12.4), 0.8, 'g'), disk(4.8, 10.2, 1.2, 'n', 4), path([(2, 14), (4.4, 14.4)], 0.4, 'w'), blob({(5, 14), (6, 14), (6, 13), (5, 13)}, 'g', 4)],
    # Slender and dark, with a violet edge and a moon for a guard.
    'nightfang': [path([(1.4, 14), (4, 11.2)], 0.7, 'm'), blob({(1, 14)}, 'h', 4), path([(5, 10.2), (8.6, 7.6), (12, 4.2), (14.4, 0.6)], 1.25, 'k'),
                  blob({(6, 8), (7, 7), (8, 6), (9, 5), (10, 4), (11, 3), (12, 2), (13, 1), (14, 0), (7, 8), (10, 5), (13, 2)}, 'v', 4),
                  path([(1.8, 9.4), (4, 8.4), (6.6, 11), (5.6, 13.2)], 0.6, 'h'), blob({(4, 10), (5, 10), (5, 11), (4, 11)}, 'v', 3), white((4, 10))],
    # A thigh bone with a boulder tied to it, and tusks in the boulder.
    'bonecrusher': [beam((2, 13), (9, 6), 1.1, 'b'), ball(1.8, 12, 1.3, 'b', False), ball(3.4, 13.4, 1.3, 'b', False), blob({(9, 0), (10, 0), (5, 0), (5, 1), (6, 1), (4, 5), (4, 6), (15, 0), (14, 1), (14, 0), (15, 5), (15, 6), (15, 11), (14, 10), (14, 11), (10, 11), (9, 11)}, 'b', 4),
                    ball(10, 5.6, 4.5, 't', False), blob({(8, 4), (9, 5), (9, 6), (10, 7), (12, 5), (12, 4)}, 't', 1), path([(5.6, 7.2), (8.4, 10)], 0.6, 'n')],
    # The axe of the warlord: two great blades of black and gold with fire in the cracks.
    'worldrender': [beam((0.6, 14.4), (14.4, 0.6), 0.85, 'w'), blob({(1, 14), (0, 14), (1, 15), (0, 15), (3, 12), (14, 0), (14, 1), (15, 0), (13, 1)}, 'g', 4),
                    *[group(poly(turn(*GREAT), 'k'), beam(*turn((9, 0), (5, 0.8)), 0.5, 'g', level=4), beam(*turn((4.8, 0.8), (0.8, 4.8)), 0.6, 'g', level=4), beam(*turn((0.8, 5), (0, 9)), 0.5, 'g', level=4),
                            blob(set(turn((3, 4), (4, 4), (5, 5), (4, 6), (6, 4))), 'f', 4)) for turn in (lambda *points: list(points), across)],
                    disk(7.5, 7.5, 1.5, 'g', 4), blob({(7, 7), (8, 7), (7, 8), (8, 8)}, 'r', 4), white((7, 7))],
}
ERRANDS = {
    'errand_parcel': [grid('.uuuuuuuuuuuu. uUUUUUUuuuuuuu uUuuuuuuuuuuuu uuuuuuuuuuuuuu u,,,,,,,,,,,,, uUuuuuuuuuuuuu uUuuuuuuuuuuuu uuuuuuuuuuuuuu uuuuuuuuuuuuuu uuuuuuuuuuuuu, .uuuuuuuuuuu,.', dy=1, swap='uo'),
                      group(beam((8, 3), (8, 13), 0.5, 'q'), beam((1, 8), (14, 8), 0.5, 'q')), group(path([(7, 3), (4, 0.6), (3, 2.4), (7, 3)], 0.42, 'q'), path([(8, 3), (11, 0.6), (12, 2.4), (8, 3)], 0.42, 'q')),
                      disk(7.6, 8.4, 2.4, 'r'), blob({(7, 8), (8, 8), (8, 9), (8, 7)}, 'r', 1)],
    'lost_keepsake': [path([(6, 5.4), (2.4, 4), (2, 1.6), (6, 0.6), (11, 0.8), (13.6, 2.6), (12.4, 4.6), (9, 5.4)], 0.42, 'g'), blob({(2, 3), (4, 1), (8, 1), (12, 1), (13, 4)}, 'g', 1), ball(7.5, 6, 1, 'g', False),
                      group(poly([(3, 8), (5, 6.4), (7.5, 8), (10, 6.4), (13, 8), (12.6, 11), (7.5, 15.6), (2.4, 11)], 'g', 3)), blob({(5, 9), (6, 9), (8, 9), (9, 9), (5, 10), (6, 10), (7, 10), (8, 10), (9, 10), (6, 11), (7, 11), (8, 11), (7, 12)}, 'r', 3),
                      blob({(5, 9), (6, 9)}, 'r', 4), white((4, 8))],
}


def picture(layers):
    """Like the skill icons, without a tile."""
    out = Image.new('RGBA', (16, 16))
    for layer in layers:
        art = Art()
        layer(art)
        for (x, y), (_, dark) in art.cells.items():
            for a, b in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if dark and (a, b) not in art.cells and 0 <= a < 16 and 0 <= b < 16:
                    out.putpixel((a, b), tuple(dark) + (255,))
        for (x, y), (color, _) in art.cells.items():
            if 0 <= x < 16 and 0 <= y < 16:
                out.putpixel((x, y), tuple(color) + (255,))
    return out


def worn(one, two, back=False):
    """The king from the front or from behind, on a grey body."""
    out, name = Image.new('RGBA', (18, 34)), 'back' if back else 'front'
    skin = lambda w, h: Image.new('RGBA', (w, h), (196, 160, 132, 255))
    flip = lambda image: image.transpose(Image.FLIP_LEFT_RIGHT)
    for at, size in (((5, 1), (8, 8)), ((5, 9), (8, 12)), ((1, 9), (4, 12)), ((13, 9), (4, 12)), ((5, 21), (8, 12))):
        out.paste(skin(*size), at)
    for layer in (two, dressed(one)):
        leg, arm = brush.front(layer, 0, 16, 4, 12, 4, name), brush.front(layer, 40, 16, 4, 12, 4, name)
        left, right = (flip(leg), leg) if back else (leg, flip(leg))
        out.alpha_composite(left, (5, 21))
        out.alpha_composite(right, (9, 21))
        out.alpha_composite(brush.front(layer, 16, 16, 8, 12, 4, name), (5, 9))
        if layer is not two:
            left, right = (flip(arm), arm) if back else (arm, flip(arm))
            out.alpha_composite(left, (1, 9))
            out.alpha_composite(right, (13, 9))
            out.alpha_composite(brush.front(layer, 0, 0, 8, 8, 8, name), (5, 1))
    return out


def main():
    one, two = outer(), inner()
    for i, layer in enumerate((one, two)):
        layer.save('%s/textures/models/armor/royal_layer_%d.png' % (ASSETS, i + 1))
    icons = armour_icons(one, two)
    weapons = {name: picture(layers) for name, layers in WEAPONS.items()}
    errands = {name: picture(layers) for name, layers in ERRANDS.items()}
    for name, image in dict(icons, **weapons, **errands).items():
        image.save('%s/textures/item/%s.png' % (ASSETS, name))
        parent = 'handheld_mace' if name == 'bonecrusher' else 'handheld' if name in weapons else 'generated'
        with open('%s/models/item/%s.json' % (ASSETS, name), 'w') as f:
            json.dump({'parent': 'minecraft:item/' + parent, 'textures': {'layer0': 'medievalrpg:item/' + name}}, f, indent=2)
            f.write('\n')
    page = Image.new('RGB', (1000, 940), (222, 202, 160))
    draw, font = ImageDraw.Draw(page), ImageFont.truetype(skill_icons.FONT, 13)
    for i, (name, image) in enumerate(list(icons.items()) + list(weapons.items()) + list(errands.items())):
        big, at = image.resize((144, 144), Image.NEAREST), (12 + i % 6 * 164, 12 + i // 6 * 180)
        page.paste(big, at, big)
        page.paste(image, (at[0] + 146, at[1]), image)
        draw.text((at[0], at[1] + 148), name, (50, 34, 24), font)
    for i, image in enumerate((worn(one, two), worn(one, two, True))):
        big = image.resize((18 * 16, 34 * 16), Image.NEAREST)
        page.paste(big, (12 + i * 300, 384), big)
    for i, layer in enumerate((one, two)):
        big = layer.resize((384, 192), Image.NEAREST)
        page.paste(big, (608, 384 + i * 210), big)
    os.makedirs('build/previews', exist_ok=True)
    page.save('build/previews/regalia.png')


if __name__ == '__main__':
    main()
