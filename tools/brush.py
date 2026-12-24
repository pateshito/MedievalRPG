"""How the newer icons and armours of the mod are drawn: a ramp of five tones for each material and one light, from the upper left.

Used by hunter_art.py and gadget_art.py.
"""
import colorsys, math
from PIL import Image


def ramp(base):
    """From the outline (0) to the highlight (4): the shadows lean to violet and the lights to yellow."""
    h, s, v = colorsys.rgb_to_hsv(*(c / 255 for c in base))

    def tone(value, towards, much, rich):
        turn = (towards - h + 0.5) % 1 - 0.5
        r, g, b = colorsys.hsv_to_rgb((h + turn * much) % 1, min(1, s * rich), min(1, value))
        return int(r * 255), int(g * 255), int(b * 255)
    return (tone(v * 0.27, 0.72, 0.22, 1.15), tone(v * 0.5, 0.72, 0.14, 1.12), tone(v * 0.75, 0.72, 0.06, 1.05), tone(v, 0.14, 0, 1),
            tone(v * 1.22 + 0.06, 0.14, 0.12, 0.72))


class Icon:
    """A square of {size} pixels, sixteen if nothing else is said, each with its colour and that of the outline it asks for. {tones} has the ramp of each material."""
    tones = {}
    size = 16

    def __init__(self):
        self.cells = {}

    def set(self, points, name, level=3, solid=True):
        tones = self.tones[name]
        for x, y in points:
            if 0 <= x < self.size and 0 <= y < self.size:
                self.cells[x, y] = tones[max(0, min(4, int(level)))], tones[0] if solid else None

    def relief(self, points, name, depth=3, strength=0.62, middle=2.75):
        """A rounded thing: each pixel lit by the slope of its height, that grows from the edge inwards."""
        points = set(points)
        height = {}
        for p in points:
            height[p] = min((math.hypot(p[0] - a, p[1] - b) for a in range(-1, self.size + 1) for b in range(-1, self.size + 1) if (a, b) not in points), default=depth)
            height[p] = min(depth, height[p])
        at = lambda x, y: height.get((x, y), 0)
        for x, y in points:
            slope = at(x + 1, y) - at(x - 1, y) + at(x, y + 1) - at(x, y - 1)
            self.set([(x, y)], name, max(1, min(4, round(middle + strength * slope))))

    def text(self, rows, legend, top=0, mirror=False):
        """Pixels written as letters: legend gives the material and tone of each. A mirrored half is a little darker on the right."""
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c in legend:
                    name, level = legend[c]
                    self.set([(x, y + top)], name, level)
                    if mirror:
                        self.set([(self.size - 1 - x, y + top)], name, max(1, level - (x < 6)))

    def image(self):
        out = Image.new('RGBA', (self.size, self.size))
        for (x, y), (color, dark) in self.cells.items():
            out.putpixel((x, y), tuple(color) + (255,))
        for (x, y), (color, dark) in self.cells.items():
            for a, b in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if dark and 0 <= a < self.size and 0 <= b < self.size and (a, b) not in self.cells:
                    out.putpixel((a, b), tuple(dark) + (255,))
        return out


def faces(u, v, w, h, d):
    """The faces of a box in the vanilla layout, as (name, x, y, width, height)."""
    return (('top', u + d, v, w, d), ('bottom', u + d + w, v, w, d), ('right', u, v + d, d, h), ('front', u + d, v + d, w, h),
            ('left', u + d + w, v + d, d, h), ('back', u + 2 * d + w, v + d, w, h))


def wrap(out, u, v, w, h, d, paint):
    for name, x0, y0, fw, fh in faces(u, v, w, h, d):
        for y in range(fh):
            for x in range(fw):
                c = paint(name, x, y, fw, fh)
                if c is not None:
                    out.putpixel((x0 + x, y0 + y), tuple(c) + (255,))


# ---- icons of armour, taken from the armour itself

def front(layer, u, v, w, h, d, side='front'):
    x, y = next((x, y) for name, x, y, _, _ in faces(u, v, w, h, d) if name == side)
    return layer.crop((x, y, x + w, y + h))


def outlined(image, much=0.3):
    out = image.copy()
    for y in range(image.height):
        for x in range(image.width):
            if image.getpixel((x, y))[3]:
                continue
            near = [image.getpixel((a, b)) for a, b in ((x, y + 1), (x + 1, y), (x - 1, y), (x, y - 1)) if 0 <= a < image.width and 0 <= b < image.height]
            near = [c for c in near if c[3]]
            if near:
                out.putpixel((x, y), tuple(int(c * much) for c in near[0][:3]) + (255,))
    return out


def shaded(image, much):
    return Image.merge('RGBA', [band.point(lambda c: int(c * much)) for band in image.split()[:3]] + [image.getchannel('A')])


def worn_icon(piece, outer, inner, details=None, whole=True):
    """The icon of a piece of armour: what is seen of it from the front, with the same pixels as when it is worn. {details}
    paints what stands out of it. Without {whole}, only a layer to put over the icon: no outline and nothing behind."""
    out = Image.new('RGBA', (16, 16))

    def put(image, x, y):
        out.alpha_composite(image, (x, y)) if x >= 0 else out.alpha_composite(image.crop((-x, 0, image.width, image.height)), (0, y))

    def picked(image, columns, rows):
        made = Image.new('RGBA', (len(columns), len(rows)))
        for x, a in enumerate(columns):
            for y, b in enumerate(rows):
                made.putpixel((x, y), image.getpixel((a, b)))
        return made

    flip = lambda image: image.transpose(Image.FLIP_LEFT_RIGHT)
    if piece == 'helmet':
        if whole:
            put(shaded(front(outer, 0, 0, 8, 8, 8, 'back'), 0.3), 4, 5)
        # A pixel wider than the head on each side.
        face = front(outer, 0, 0, 8, 8, 8)
        put(picked(face, (0, 0, 1, 2, 3, 4, 5, 6, 7, 7), range(8)), 3, 5)
    elif piece == 'chestplate':
        put(front(outer, 16, 16, 8, 12, 4), 4, 3)
        arm = picked(front(outer, 40, 16, 4, 12, 4), (0, 1, 2), range(11))
        if whole:  # The shadow of the arm on the side of the body.
            arm.paste(shaded(arm.crop((2, 4, 3, 11)), 0.6), (2, 4))
        put(arm, 1, 3)
        put(flip(arm), 12, 3)
    elif piece == 'leggings':
        leg = front(inner, 0, 16, 4, 12, 4).crop((0, 0, 4, 9))
        put(leg, 3, 6)
        put(flip(leg), 9, 6)
        put(picked(front(inner, 16, 16, 8, 12, 4), (0, 1, 2, 3, 3, 4, 4, 5, 6, 7), range(7, 12)), 3, 1)
    else:
        boot = picked(front(outer, 0, 16, 4, 12, 4), (0, 1, 1, 2, 3), (7, 8, 8, 9, 9, 10, 10, 11))
        toe = boot.crop((0, 5, 1, 8))
        for x, image, tip in ((2, boot, 1), (9, flip(boot), 14)):
            put(image, x, 4)
            put(toe, tip, 9)
    if details:
        details(out)
    return outlined(out) if whole else out
