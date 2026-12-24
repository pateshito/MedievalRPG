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
    """Sixteen by sixteen pixels, each with its colour and that of the outline it asks for. {tones} has the ramp of each material."""
    tones = {}

    def __init__(self):
        self.cells = {}

    def set(self, points, name, level=3, solid=True):
        tones = self.tones[name]
        for x, y in points:
            if 0 <= x < 16 and 0 <= y < 16:
                self.cells[x, y] = tones[max(0, min(4, int(level)))], tones[0] if solid else None

    def relief(self, points, name, depth=3, strength=0.62, middle=2.75):
        """A rounded thing: each pixel lit by the slope of its height, that grows from the edge inwards."""
        points = set(points)
        height = {}
        for p in points:
            height[p] = min((math.hypot(p[0] - a, p[1] - b) for a in range(-1, 17) for b in range(-1, 17) if (a, b) not in points), default=depth)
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
                        self.set([(15 - x, y + top)], name, max(1, level - (x < 6)))

    def image(self):
        out = Image.new('RGBA', (16, 16))
        for (x, y), (color, dark) in self.cells.items():
            out.putpixel((x, y), tuple(color) + (255,))
        for (x, y), (color, dark) in self.cells.items():
            for a, b in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if dark and 0 <= a < 16 and 0 <= b < 16 and (a, b) not in self.cells:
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
