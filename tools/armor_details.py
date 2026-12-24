"""What stands out of the scrap armour and of the hunter's: textures/entity/armor_details.png, with the same boxes as
client/ArmorDetailLayer.java, and the same things on the icons. Used by gadget_art.py and hunter_art.py.

Run from the project root: python3 tools/armor_details.py
"""
import os
from PIL import Image

import brush
import robot_art as ra

T = {name: brush.ramp(color) for name, color in dict(brass=(236, 184, 76), iron=(160, 168, 180), face=(246, 238, 214), red=(214, 52, 44), bone=(232, 220, 186),
                                                     fur=(214, 192, 154), leather=(122, 78, 52), green=(96, 184, 156)).items()}
T['copper'] = ((58, 30, 24), (136, 74, 44), (184, 106, 62), (222, 138, 82), (250, 184, 124))


def sheet():
    out = Image.new('RGBA', (64, 32))
    tone = lambda name, level: T[name][max(0, min(4, level))]
    turned = {'top': 1, 'front': 0, 'right': 0, 'left': -1, 'back': -1, 'bottom': -2}

    def crest(name, x, y, w, h):
        return tone('brass', (4 if x == 0 else 3) if name == 'top' and y % 3 else 2 if name == 'top' else 3 - (y == h - 1) + turned[name])

    def ear(name, x, y, w, h):  # A round cover with a bolt.
        if name in ('right', 'left'):
            if x in (1, 2) and y in (1, 2):
                return tone('brass', 4 if x + y == 2 else 3)
            return tone('copper', 4 if y == 0 else 2 if y == 3 else 3)
        return tone('copper', 3 + turned[name])

    def gauge(name, x, y, w, h):
        if name != 'front':
            return tone('brass', 3 + turned[name])
        if (x, y) in ((1, 1), (2, 1), (1, 2), (2, 2)):
            return tone('red', 3) if (x, y) == (2, 1) else tone('face', 4)
        return tone('brass', 4 if y == 0 or x == 0 else 2)

    def pauldron(name, x, y, w, h):
        if name == 'top':
            return tone('brass', 4) if (x, y) in ((1, 1), (3, 1), (1, 5), (3, 5)) else tone('copper', 4 if x + y < 5 else 3)
        if name == 'bottom':
            return tone('copper', 1)
        return tone('brass', 4 - (x % 2) + (turned[name] < 0) * -1) if y == h - 1 else tone('copper', 4 - y + turned[name])

    def horn(name, x, y, w, h):
        return tone('bone', 2 + turned[name] + (y == 0))

    def tip(name, x, y, w, h):
        return tone('bone', (4 if y < 2 else 3 if y == 2 else 2) + min(0, turned[name]))

    def fur(name, x, y, w, h):
        if name == 'bottom':
            return tone('fur', 1)
        if name != 'top' and y == h - 1 and x % 2:  # It ends in locks.
            return None
        return tone('fur', 3 + (x * 3 + y * 5) % 7 // 4 - (name != 'top' and y == 2) + min(0, turned[name]))

    for u, v, w, h, d, paint in ((0, 0, 2, 2, 10, crest), (24, 0, 1, 4, 4, ear), (34, 0, 4, 4, 1, gauge), (0, 12, 5, 3, 7, pauldron),
                                 (24, 8, 3, 2, 2, horn), (48, 0, 2, 4, 2, tip), (24, 12, 5, 3, 7, fur)):
        brush.wrap(out, u, v, w, h, d, paint)
    return out


def on_icon(race, piece):
    """What to paint on the icon of {piece} so that it has what stands out of the armour."""
    boxes = sheet()

    def put(out, u, v, w, h, d, x, y, flip=False):
        image = brush.front(boxes, u, v, w, h, d)
        out.alpha_composite(image.transpose(Image.FLIP_LEFT_RIGHT) if flip else image, (x, y))

    def helmet(out):
        if race == 'scrap':
            put(out, 0, 0, 2, 2, 10, 7, 3)
            for x in (2, 13):
                for y in range(4):
                    out.putpixel((x, 8 + y), T['copper'][(4, 3, 3, 2)[y]] + (255,))
        else:
            for x, flip in ((1, False), (12, True)):
                put(out, 24, 8, 3, 2, 2, x, 5, flip)
            for x in (1, 13):
                put(out, 48, 0, 2, 4, 2, x, 2, x > 8)

    def chest(out):
        v = 0 if race == 'scrap' else 24
        for x, flip in ((1, False), (11, True)):
            image = brush.front(boxes, v, 12, 5, 3, 7).crop((0, 0, 4, 3))
            out.alpha_composite(image.transpose(Image.FLIP_LEFT_RIGHT) if flip else image, (x, 2))
        if race == 'scrap':
            put(out, 34, 0, 4, 4, 1, 5, 6)
    return {'helmet': helmet, 'chestplate': chest}.get(piece)


def main():
    sheet().save(os.path.join(ra.ASSETS, 'textures/entity/armor_details.png'))


if __name__ == '__main__':
    main()
