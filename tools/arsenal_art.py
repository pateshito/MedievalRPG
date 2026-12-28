#!/usr/bin/env python3
"""The weapons (arsenal/Kind.java, Make.java and Relic.java) and their metals: pictures, models and how each sort is held.

  assets/medievalrpg/textures/item, block and mob_effect/*.png
  assets/medievalrpg/models/item and block/*.json, blockstates/*.json
  assets/medievalrpg/models/item/held/*.json       how large each sort is in the hand, and where it is taken
  art/blockbench/previews/arsenal.png, relics.png  every icon, larger

Run from the project root: python3 tools/arsenal_art.py
"""
import json
import math
import pathlib
import random
import re
import zlib
from PIL import Image

import brush

ROOT = pathlib.Path("src/main/resources/assets/medievalrpg")
SOURCE = pathlib.Path("src/main/java/rpg/medievalrpg/arsenal")
COLORS = dict(wooden=(152, 118, 82), stone=(142, 142, 146), copper=(214, 122, 88), bronze=(178, 126, 54), iron=(206, 208, 212), silver=(196, 212, 236), steel=(136, 148, 168),
              golden=(244, 204, 64), diamond=(84, 220, 210), mithril=(150, 206, 250), netherite=(84, 74, 82),
              wood=(140, 98, 56), dark_wood=(92, 62, 44), pale_wood=(204, 176, 128), leather=(134, 80, 48), black=(58, 52, 68), string=(214, 214, 214), white=(240, 240, 236),
              red=(200, 44, 48), blood=(148, 22, 38), ember=(255, 128, 36), flame=(255, 206, 70), venom=(126, 220, 66), green=(70, 140, 62), leaf=(222, 128, 44), purple=(134, 72, 190),
              ender=(44, 150, 128), pink=(240, 120, 170), bone=(228, 218, 186), ice=(150, 222, 252), blue=(62, 104, 206), navy=(46, 62, 118), sculk=(20, 92, 104), soul=(92, 236, 232),
              coral=(238, 92, 124), sand=(224, 196, 128), rust=(158, 92, 60), stormy=(96, 116, 176), spark=(250, 246, 150), star=(252, 226, 120), moon=(226, 232, 250), bark=(110, 80, 52),
              flint=(94, 98, 110), brass=(224, 172, 78), hide=(120, 88, 62), fur=(178, 140, 100), rose=(214, 52, 76), obsidian=(48, 36, 74), meteor=(98, 72, 78), gold=(240, 190, 66))
TONES = {name: brush.ramp(color) for name, color in COLORS.items()}


class Art(brush.Icon):
    """Drawn along the diagonal of the picture: {a} goes from the lower left corner to the upper right one and {b} across, towards the lower right.
    The game strikes with the side of the negative {b}: edges, and the belly of what is curved, go there."""
    tones = TONES

    def __init__(self, size=32):
        super().__init__()
        self.size = size
        self.all = [(x, y, (x + size - 1 - y) / 2, (x - size + 1 + y) / 2) for x in range(size) for y in range(size)]

    def paint(self, name, inside, level=3, solid=True):
        """{inside} says of each (a, b) whether it is painted; {level} is a tone or gives it."""
        for x, y, a, b in self.all:
            if inside(a, b):
                self.set([(x, y)], name, level(a, b) if callable(level) else level, solid)

    def shaft(self, start, end, name, width=0.5, wrap=None, every=4, curve=lambda a: 0):
        self.paint(name, lambda a, b: start <= a <= end and abs(b - curve(a)) <= width, lambda a, b: 4 if b < curve(a) - .1 and width > .5 else 3 if b <= curve(a) else 1.9)
        if wrap:
            self.paint(wrap, lambda a, b: start <= a <= end and abs(b - curve(a)) <= width and (a + b) % every < every / 2, lambda a, b: 3 if b <= curve(a) else 2)

    def blade(self, start, end, name, width, curve=lambda a: 0, tip=3, edge=None, fuller=None, teeth=0, back=None):
        def half(a):
            w = width(a) if callable(width) else width
            w = w * min(1, (end - a) / tip) if tip else w
            return w + (.5 if teeth and a % teeth < 1 and a < end - tip else 0)

        def tone(a, b):
            d = b - curve(a)
            return 4 if d <= -half(a) + .55 else 3 if d <= 0 else 2 if d < half(a) - .4 else 2.9
        self.paint(name, lambda a, b: start <= a <= end and abs(b - curve(a)) <= half(a) + .01, tone)
        if fuller:
            self.paint(fuller, lambda a, b: start + 1 <= a <= end - tip - 1 and abs(b - curve(a)) <= .25, 2)
        if edge:
            self.paint(edge, lambda a, b: start <= a <= end and -half(a) - .01 <= b - curve(a) <= -half(a) + .55, 3.9)
        if back:
            self.paint(back, lambda a, b: start <= a <= end and half(a) - .55 <= b - curve(a) <= half(a) + .01, 2.6)

    def guard(self, at, half, name, thick=.5, bend=0.0):
        """{bend} takes the ends towards the tip, or back if it is negative."""
        self.paint(name, lambda a, b: abs(b) <= half and abs(a - at - bend * (abs(b) / half) ** 2) <= thick, lambda a, b: 4 if b < -half * .4 else 3 if b < half * .4 else 2)

    def disc(self, at, across, radius, name, solid=True, flat=None):
        """A knob or a stone, lit from above."""
        self.paint(name, lambda a, b: math.hypot(a - at, b - across) * 1.414 <= radius, flat or (lambda a, b: 4 if (b - across) - 0 < -radius * .25 else 3 if b - across < radius * .3 else 2), solid)

    def axe(self, at, out, root, flare, side, name, edge=None, start=.5, hook=0):
        """A head on one side of the shaft, that opens towards the edge. {hook} lets the lower horn hang."""
        def reach(a):
            return out - 1.6 * ((a - at) / flare) ** 2

        def inside(a, b):
            b *= side
            if not start <= b <= reach(a):
                return False
            t = (b - start) / (out - start)
            low = root + (flare + hook - root) * t ** 1.5
            return -low <= a - at <= root + (flare - root) * t ** 1.5
        self.paint(name, inside, lambda a, b: (3.3 if a > at else 2.6) if side < 0 else (3 if a > at else 2))
        self.paint(edge or name, lambda a, b: inside(a, b) and b * side > reach(a) - 1.1, 4 if side < 0 else 3.6)

    def block(self, low, high, left, right, name, bands=None):
        """The head of a hammer across the shaft."""
        self.paint(name, lambda a, b: low <= a <= high and left <= b <= right,
                   lambda a, b: 4 if a > high - .8 or b < left + .6 else 1.7 if a < low + .8 else 2.1 if b > right - .6 else 3)
        if bands:
            for side in (left + 1.5, right - 1.5):
                self.paint(bands, lambda a, b: low <= a <= high and abs(b - side) <= .3, lambda a, b: 4 if a > at_mid(low, high) else 2.5)

    def line(self, points, name, level=3, width=0.7, solid=True):
        """Through points in pixels of the picture."""
        cells = set()
        for (x0, y0), (x1, y1) in zip(points, points[1:]):
            steps = int(max(abs(x1 - x0), abs(y1 - y0)) * 2) + 1
            for i in range(steps + 1):
                cells.add((round(x0 + (x1 - x0) * i / steps), round(y0 + (y1 - y0) * i / steps)))
        if width >= 1:
            cells |= {(x + dx, y + dy) for x, y in cells for dx, dy in ((0, 1), (1, 0), (1, 1))[:1 + 2 * (width >= 2)]}
        self.set(cells, name, level, solid)

    def sparks(self, name, points, level=4):
        """Loose pixels of light, without an outline."""
        self.set([p for p in points if p not in self.cells], name, level, False)


def at_mid(low, high):
    return (low + high) / 2


def seeded(name):
    return random.Random(zlib.crc32(name.encode()))


# ---- the sorts. Each takes the materials of what it is made of, so that the weapons with a name can change them.

def dagger(i, metal, grip="wood", guard=None, gem=None, curve=0, edge=None, width=1, teeth=0, end=14.4):
    bend = lambda a: -curve * ((a - 5) / 9) ** 2 if a > 5 else 0
    i.shaft(1.5, 4.5, grip)
    i.blade(5.5, end, metal, width, bend, 3, edge, teeth=teeth)
    i.guard(5, 2.5, guard or metal)
    i.disc(1.3, 0, 1, gem or guard or metal)


def rapier(i, metal, grip="leather", guard=None, gem=None, width=.5, edge=None, end=30.5, twist=False):
    guard = guard or metal
    i.shaft(2.5, 8, grip, .5, "black" if grip != "black" else "leather", 2)
    i.blade(9, end, metal, width, lambda a: .35 * math.sin(a * 1.1) if twist else 0, 6, edge)
    # The basket that covers the hand.
    i.paint(guard, lambda a, b: 2.6 <= math.hypot(a - 5.8, b - .6) <= 3.5 and b > 0, lambda a, b: 3 if a > 6 else 2)
    i.paint(guard, lambda a, b: abs(a - 8.6 + .06 * b * b) <= .7 and abs(b) <= 3.6, lambda a, b: 4 if b < -.5 else 3 if b < 1.5 else 2)
    i.disc(2, 0, 1.6, gem or guard)


def katana(i, metal, grip="black", guard="golden", cord="red", edge=None, width=1, back=None):
    bend = lambda a: 1.9 * ((a - 17) / 14) ** 2 * (1 if a > 17 else .9) - 1.9
    grip_bend = lambda a: bend(9) + (9 - a) * .16
    i.shaft(1.5, 9, grip, .75, cord, 3, grip_bend)
    i.blade(10, 30, metal, width, lambda a: bend(a), 3.5, edge or metal, back=back)
    i.paint(guard, lambda a, b: abs(a - 9.7) <= .6 and abs(b - bend(9)) <= 2, lambda a, b: 4 if b < bend(9) else 2)


def scimitar(i, metal, grip="leather", guard="golden", gem=None, edge=None, swell=1.5, fuller=None, back=None):
    bend = lambda a: 3.2 * ((a - 15) / 13) ** 2 - 3.2 if a > 8 else 3.2 * (7 / 13) ** 2 - 3.2 - (a - 8) * .3
    i.shaft(2.5, 8, grip, .75, None, 3, bend)
    i.blade(9, 29, metal, lambda a: 1 + (swell - .2) * max(0, math.sin((a - 9) / 19 * math.pi * .95)) ** 1.5, bend, 5, edge, fuller, back=back)
    i.paint(guard, lambda a, b: abs(a - 8.6 + .12 * (b - bend(8))) <= .7 and abs(b - bend(8)) <= 3, lambda a, b: 4 if b < bend(8) else 2.4)
    i.disc(2, bend(2), 1.7, gem or guard)


def greatsword(i, metal, grip="leather", guard=None, gem=None, width=2, edge=None, fuller=True, half=5.5, bend=1.2, teeth=0, end=30.6, tip=4, low=None):
    guard = guard or metal
    i.shaft(2, 8.5, grip, .75, "black" if grip != "black" else "leather", 3)
    i.blade(9.5, end, metal, width, tip=tip, edge=edge, fuller=(fuller if isinstance(fuller, str) else metal) if fuller else None, teeth=teeth)
    if low:
        i.blade(9.5, 13.5, low, 1, tip=1)
    i.guard(9, half, guard, .75, bend)
    i.disc(1.8, 0, 1.8, gem or guard)
    if gem:
        i.disc(9, 0, 1.6, gem)


def battleaxe(i, metal, shaft="wood", edge=None, band=None, single=False, out=8.2, flare=5, hook=0, spike=True, wrap="leather"):
    i.shaft(1.5, 26, shaft, .75)
    i.shaft(3, 9.5, wrap, .75, "black", 3)
    i.axe(20.5, out, 1.8, flare, -1, metal, edge, hook=hook)
    if single:
        i.block(19.3, 21.8, .5, 3.4, metal)
    else:
        i.axe(20.5, out, 1.8, flare, 1, metal, edge, hook=hook)
    i.block(18.6, 22.4, -1, 1, band or metal)
    if spike:
        i.blade(25, 30, metal, 1, tip=4)
    i.disc(1.6, 0, 1.5, band or metal)


def warhammer(i, metal, shaft="wood", band=None, face=None, low=18.5, high=24.8, half=6.3, wrap="leather", pick=False):
    i.shaft(1.5, 27, shaft, .75)
    i.shaft(3, 9.5, wrap, .75, "black", 3)
    if pick:
        i.paint(metal, lambda a, b: 0 <= b <= 9 and abs(a - 21.6 + .06 * b * b) <= 2.4 * (1 - b / 9.2), lambda a, b: 3 if a > 21 else 2)
        i.block(low, high, -half, 1.5, metal, None)
    else:
        i.block(low, high, -half, half, metal, None)
        i.block(low, high, half - 1.2, half, face or metal)
    i.block(low, high, -half, -half + 1.2, face or metal)
    i.paint(band or metal, lambda a, b: low - .6 <= a <= high + .6 and abs(b) <= 1.1, lambda a, b: 4 if b < 0 else 2)
    i.disc(27.6, 0, 1.5, band or metal)
    i.disc(1.6, 0, 1.5, band or metal)


def spear(i, metal, shaft="wood", tie="leather", edge=None, width=2, start=22.5, wings=False, tassel=None, gem=None):
    i.shaft(.8, 23, shaft, .5)
    i.shaft(10, 14, tie, .5, "black", 2)
    if tassel:
        i.paint(tassel, lambda a, b: 17.6 <= a <= 21.5 and abs(b) <= 1.6 - (a - 17.6) * .2, lambda a, b: 3.6 if b < 0 else 2.3)
    i.blade(start, 31, metal, lambda a: width * (.45 + .55 * min(1, (a - start) / 2.2)), tip=6, edge=edge)
    i.paint(tie, lambda a, b: start - 2.4 <= a <= start - .6 and abs(b) <= 1, lambda a, b: 3 if b < 0 else 2)
    if wings:
        i.guard(start - .4, 3.4, metal, .6, 1.8)
    if gem:
        i.disc(start - .2, 0, 1.6, gem)
    i.disc(1, 0, 1, metal)


def halberd(i, metal, shaft="wood", edge=None, tie=None, hook=True, out=7.8, flare=4.6):
    i.shaft(.8, 26, shaft, .5)
    i.axe(20, out, 1.6, flare, -1, metal, edge, hook=1.2)
    if hook:
        i.paint(metal, lambda a, b: .5 <= b <= 6.4 and abs(a - 20.4 + .10 * b * b) <= 1.7 * (1 - b / 7), lambda a, b: 3 if a > 20 else 2)
    i.block(17.6, 22.4, -.8, .8, tie or metal)
    i.blade(23, 31, metal, 1.4, tip=6, edge=edge)
    i.disc(1, 0, 1, metal)


def scythe(i, metal, shaft="wood", edge=None, tie="leather", thick=4.2, drop=8.5, long=24, handles=True):
    i.shaft(.8, 27, shaft, .5)
    if handles:
        for at in (9, 15):
            i.paint(shaft, lambda a, b: abs(a - at) <= .5 and 0 <= b <= 2.6, lambda a, b: 3 if b < 1 else 2)
    # From the top of the shaft to the left, falling towards the point.
    for x in range(32):
        u = (28 - x) / long
        if not 0 <= u <= 1:
            continue
        top = 1.6 + drop * u ** 2.2
        width = thick * (1 - u) ** .55 * (.75 + .5 * math.sin(math.pi * min(1, u * 1.2)))
        cells = [y for y in range(32) if top <= y <= top + width]
        for y in cells or [round(top)]:
            i.set([(x, y)], metal, 4 if y - top < .9 else 3 if y < top + width - 1.6 else 2)
        if cells and width > 1.6:
            i.set([(x, cells[-1])], edge or metal, 4)
    i.paint(tie, lambda a, b: 24.6 <= a <= 27.4 and abs(b) <= 1.1, lambda a, b: 3 if b < 0 else 2)


def quarterstaff(i, metal, shaft="wood", wrap="leather", both=True, start=1.2, end=29.8):
    i.shaft(start, end, shaft, .75)
    i.shaft(12, 19, wrap, .75, "black", 3)
    for low, high in ((end - 4.2, end + .4), (start - .4, start + 4.2)) if both else ((start - .4, start + 3),):
        i.paint(metal, lambda a, b: low <= a <= high and abs(b) <= 1.05, lambda a, b: 4 if b < 0 else 2.2)
        for ring in (low + .3, high - .3):
            i.paint(metal, lambda a, b: abs(a - ring) <= .3 and abs(b) <= 1.6, lambda a, b: 4 if b < 0 else 3)


LONG = dict(low=2.4, high=28.6, belly=7.2, recurve=0.0, thick=1.0)
SHORT = dict(low=5.4, high=25.6, belly=5.6, recurve=2.6, thick=1.0)


def arc(a, low, high, belly, recurve, **_):
    """How far the stave is from the line of the string. The horns of a recurved one turn forward."""
    u = abs(a - (low + high) / 2) / ((high - low) / 2)
    return -belly * (1 - u ** 2.2) - recurve * max(0, u - .72) / .28 * .8


def bow(i, metal, shape, stave="wood", grip="leather", string="string", pull=0, tips=None, arrow=("wood", "iron", "white"), middle=None):
    """{pull} from 0 to 3: the horns come closer to the archer as the string goes back."""
    squeeze = pull * .55
    form = dict(shape, low=shape["low"] + squeeze, high=shape["high"] - squeeze, belly=shape["belly"] + pull * .35)
    centre = (form["low"] + form["high"]) / 2
    ends = [(a, arc(a, **form)) for a in (form["low"] + .3, form["high"] - .3)]
    nock = 0 if not pull else (3.4, 6.2, 8.6)[pull - 1]
    # The string, from horn to horn by way of the fingers.
    for a0, b0 in ends:
        to = (centre, nock if pull else (b0 + 0))
        steps = 60
        i.set({(round((a0 + (to[0] - a0) * t / steps) + (b0 + (to[1] - b0) * t / steps)), round(i.size - 1 - (a0 + (to[0] - a0) * t / steps) + (b0 + (to[1] - b0) * t / steps))) for t in range(steps + 1)},
              string, 2 if string == "string" else 3, False)
    i.paint(stave, lambda a, b: form["low"] <= a <= form["high"] and abs(b - arc(a, **form)) <= form["thick"] * (1.05 - .45 * (abs(a - centre) / (form["high"] - centre)) ** 2) + .15,
            lambda a, b: 4 if b < arc(a, **form) - .4 else 3 if b < arc(a, **form) + .3 else 2)
    for sign in (-1, 1):
        i.paint(tips or metal, lambda a, b: abs(a - centre) >= (form["high"] - centre) - 2.2 and form["low"] <= a <= form["high"] and (a - centre) * sign > 0 and abs(b - arc(a, **form)) <= .8, lambda a, b: 4 if b < arc(a, **form) else 2.6)
        i.paint(metal, lambda a, b: abs(a - centre - sign * 3.4) <= .6 and abs(b - arc(a, **form)) <= 1.3, lambda a, b: 4 if b < arc(a, **form) else 2.6)
    i.paint(middle or grip, lambda a, b: abs(a - centre) <= 2.6 and abs(b - arc(a, **form)) <= 1.2, lambda a, b: 3.2 if b < arc(a, **form) else 2)
    if pull and arrow:
        wood, head, feather = arrow
        tip = nock - 17
        i.paint(wood, lambda a, b: abs(a - centre) <= .3 and tip + 2 <= b <= nock, 3)
        i.paint(head, lambda a, b: abs(a - centre) <= .3 + .6 * (b - tip) / 2 and tip <= b <= tip + 2.2, 4)
        i.paint(feather, lambda a, b: abs(a - centre) <= .8 and nock - 2.6 <= b <= nock - .4, lambda a, b: 4 if a > centre else 3)


def crossbow(i, metal, stock="wood", limb=None, string="string", pull=0, load=None, trim=None, belly=4.2, plate=None):
    limb = limb or metal
    centre, front = 15.5, -9.5
    curve = lambda a: front + (.05 + .008 * pull) * (a - centre) ** 2
    half = 11.5 - .5 * pull
    i.paint(stock, lambda a, b: abs(a - centre) <= (1.6 if b < 8 else 1.6 + (b - 8) * .28) and front <= b <= 14.4, lambda a, b: (3 if (round(a + b) + round(a - b)) % 4 else 2.4) if a > centre else 2)
    i.paint(plate or "black", lambda a, b: abs(a - centre) <= .3 and front + 2 <= b <= 4, 1.6)
    i.paint(limb, lambda a, b: abs(a - centre) <= half and abs(b - curve(a)) <= 1.15 - .4 * abs(a - centre) / half, lambda a, b: 4 if b < curve(a) - .3 else 3 if b < curve(a) + .3 else 2)
    i.paint(trim or metal, lambda a, b: abs(a - centre) <= 2.4 and abs(b - front - .4) <= 1.4, lambda a, b: 4 if b < front + .2 else 2.6)
    i.paint(trim or metal, lambda a, b: abs(a - centre) <= 2.2 and abs(b - 5) <= .7, lambda a, b: 4 if a > centre else 2.6)
    i.paint(trim or metal, lambda a, b: abs(a - centre) <= 5 and b >= 14, 2.6)
    # The stirrup.
    i.paint(metal, lambda a, b: 1.4 <= math.hypot(a - centre, b - front + 2.6) <= 2.3 and b < front - 1, lambda a, b: 3 if a > centre else 2)
    nock = (curve(centre + half), -1, 1.8, 4.2)[pull]
    for sign in (-1, 1):
        a0, b0 = centre + sign * (half - .5), curve(centre + half - .5)
        i.set({(round((a0 + (centre - a0) * t / 60) + (b0 + (nock - b0) * t / 60)), round(31 - (a0 + (centre - a0) * t / 60) + (b0 + (nock - b0) * t / 60))) for t in range(61)}, string, 3, False)
    if load == "arrow":
        i.paint("pale_wood", lambda a, b: abs(a - centre) <= .55 and front - 2 <= b <= 4, lambda a, b: 3 if a > centre else 2)
        i.paint("steel", lambda a, b: abs(a - centre) <= 1.4 * (b - front + 4.6) / 3 and front - 4.6 <= b <= front - 1.6, 4)
    elif load == "firework":
        i.paint("white", lambda a, b: abs(a - centre) <= 1.1 and front - 1 <= b <= 4, lambda a, b: 4 if round(b) % 4 < 2 else 2.4)
        i.paint("red", lambda a, b: abs(a - centre) <= 2 * (b - front + 5) / 4 and front - 5 <= b <= front - 1, lambda a, b: 4 if a > centre else 2.6)


def throwing_knife(i, metal, grip="black", edge=None, ring=None, width=1, curve=0):
    bend = lambda a: -curve * ((a - 5) / 9) ** 2 if a > 5 else 0
    i.shaft(3.5, 6, grip, .5, "leather", 2)
    i.blade(6.5, 14.4, metal, lambda a: width * (.7 + .3 * math.sin((a - 6) / 8 * math.pi)), bend, 3.5, edge)
    i.paint(ring or metal, lambda a, b: .8 <= math.hypot(a - 2, b) * 1.414 <= 2, lambda a, b: 4 if b < 0 else 2)


def throwing_axe(i, metal, shaft="wood", edge=None, band=None, back=False):
    i.shaft(1.5, 12.6, shaft)
    i.axe(10.4, 4.4, 1, 2.6, -1, metal, edge, hook=.8)
    if back:
        i.axe(10.4, 3.6, 1, 2.2, 1, metal, edge)
    else:
        i.block(9.8, 11.2, .5, 1.6, band or metal)
    i.disc(1.4, 0, .8, band or metal)


KINDS = dict(dagger=dagger, rapier=rapier, katana=katana, scimitar=scimitar, greatsword=greatsword, battleaxe=battleaxe, warhammer=warhammer, spear=spear, halberd=halberd, scythe=scythe,
             quarterstaff=quarterstaff, throwing_knife=throwing_knife, throwing_axe=throwing_axe)
SMALL = {"dagger", "throwing_knife", "throwing_axe"}
BOWS = dict(longbow=LONG, shortbow=SHORT)


def plain(kind, make):
    """What a sort looks like in a material: the handles change a little too, so that the poor ones look poor."""
    poor, rich = make in ("wooden", "stone"), make in ("golden", "diamond", "mithril")
    shaft = dict(wooden="bark", stone="bark", netherite="black", mithril="pale_wood", silver="dark_wood", steel="dark_wood", diamond="dark_wood").get(make, "wood")
    trim = dict(diamond="golden", mithril="silver", golden="golden", netherite="golden", silver="silver").get(make, "bronze" if make == "bronze" else make)
    tie = "hide" if poor else "leather"
    return dict(
        dagger=dict(grip=shaft, guard=trim),
        rapier=dict(grip="hide" if poor else "leather", guard=trim),
        katana=dict(grip="bark" if poor else "black", guard=trim if make != "iron" else "black", cord="hide" if poor else dict(golden="red", diamond="navy", mithril="blue", netherite="red", silver="navy").get(make, "leather")),
        scimitar=dict(grip=tie, guard=trim),
        greatsword=dict(grip=tie, guard=trim, fuller=not poor),
        battleaxe=dict(shaft=shaft, band=trim, wrap=tie, spike=not poor),
        warhammer=dict(shaft=shaft, band=trim, wrap=tie),
        spear=dict(shaft=shaft, tie=tie, wings=rich or make == "netherite"),
        halberd=dict(shaft=shaft, tie=trim),
        scythe=dict(shaft=shaft, tie=tie),
        quarterstaff=dict(shaft=shaft, wrap=tie),
        throwing_knife=dict(grip="hide" if poor else "black", ring=trim),
        throwing_axe=dict(shaft=shaft, band=trim))[kind]


# ---- those with a name

def widow_kiss(i):
    dagger(i, "black", "purple", "purple", "venom", curve=1, edge="venom")
    i.set([(6, 9)], "red", 4)


def pilferer(i):
    dagger(i, "rust", "hide", "golden", "golden", width=1, teeth=2, edge="iron", end=13)
    i.set([(4, 13)], "red", 3)


def shadowstep(i):
    dagger(i, "obsidian", "black", "navy", "purple", edge="purple")
    i.sparks("purple", [(9, 3), (13, 7), (6, 6), (14, 4)], 3)


def plague_needle(i):
    rapier(i, "rust", "hide", "bone", "venom", edge="venom")
    i.disc(8.6, 0, 2.6, "bone")
    i.set([(7, 22), (9, 24)], "black", 0)  # The eyes of the rat.
    i.sparks("venom", [(22, 13), (26, 9), (18, 18)], 3)


def swordfish(i):
    i.shaft(2.5, 7, "blue", .75, "navy", 3)
    i.blade(9, 30.5, "stormy", .75, tip=8, edge="moon", teeth=3)
    i.paint("blue", lambda a, b: abs(b) <= 3.2 * (1 - abs(a - 9) / 4.4) + .2 and 6 <= a <= 13, lambda a, b: 4 if b < -.8 else 3 if b < 1 else 2)
    i.paint("moon", lambda a, b: 7 <= a <= 12 and 1.2 <= b <= 3.2 * (1 - abs(a - 9) / 4.4), 3)
    i.paint("navy", lambda a, b: 8 <= a <= 11.6 and -4.6 <= b <= -2.2 and a + b < 7.4, 3)  # The fin.
    i.set([(10, 20)], "white", 4)
    i.paint("blue", lambda a, b: 1 <= a <= 3 and abs(b) <= (3 - a) * 1.5 + .4, lambda a, b: 3 if b < 0 else 2)  # The tail.


def ender_fang(i):
    rapier(i, "ender", "obsidian", "purple", "pink", width=.75, edge="soul")
    i.disc(8.6, 0, 1.8, "venom")
    i.set([(8, 23)], "black", 0)
    i.sparks("pink", [(16, 10), (24, 14), (27, 9), (13, 14), (20, 7)], 3)


def echo_blade(i):
    katana(i, "sculk", "black", "sculk", "soul", edge="soul", back="navy")
    i.sparks("soul", [(17, 19), (21, 15), (25, 11), (20, 20), (24, 16)], 3)
    i.sparks("sculk", [(19, 22), (23, 18), (27, 14)], 3)


def hellbrand(i):
    katana(i, "blood", "black", "black", "ember", edge="flame", width=1.25, back="black")
    i.sparks("ember", [(19, 18), (23, 14), (27, 9), (18, 16), (28, 6), (22, 12)], 3)
    i.sparks("flame", [(20, 15), (25, 10)], 4)


def dawnblade(i):
    scimitar(i, "golden", "white", "golden", "ember", edge="flame", swell=2, fuller="ember")
    for x, y in ((11, 22), (7, 19), (9, 25), (5, 22)):
        i.set([(x, y)], "flame", 4)
    i.sparks("flame", [(22, 13), (27, 7), (17, 18)], 4)


def leafblade(i):
    scimitar(i, "leaf", "bark", "green", "red", edge="flame", swell=2.6, fuller="red")
    bend = lambda a: 3.2 * ((a - 15) / 13) ** 2 - 3.2
    for vein in (13, 16, 19, 22):
        i.paint("red", lambda a, b: 0 < abs(b - bend(a)) <= 2 and abs(a - vein - abs(b - bend(a))) <= .3, 3)
    i.line([(7, 28), (9, 30), (11, 29)], "green", 3)


def blood_oath(i):
    scimitar(i, "steel", "black", "blood", "red", edge="red", swell=1.8, fuller="blood", back="black")
    i.sparks("red", [(17, 7), (14, 7), (10, 12)], 3)


def pupil(i):
    scimitar(i, "steel", "blue", "iron", "blue", swell=1.2)
    for a in (14, 17, 20):
        i.paint("spark", lambda x, y: abs(x - a) <= .3 and abs(y + 3) <= .3, 4)


def oathkeeper(i):
    greatsword(i, "iron", "blue", "golden", "red", width=2.25, fuller="golden", half=6.5, bend=2)
    i.disc(9, 6, 1.4, "golden"), i.disc(9, -6, 1.4, "golden")


def glacier(i):
    greatsword(i, "ice", "navy", "ice", "blue", width=2.5, fuller="white", half=6, bend=-1.6, teeth=4, edge="white")
    i.paint("ice", lambda a, b: 9.5 <= a <= 15 and abs(abs(b) - 3.6 + (a - 9.5) * .2) <= .5, 4)
    i.sparks("white", [(12, 9), (25, 16), (17, 5), (29, 9)], 4)


def dragonbane(i):
    greatsword(i, "steel", "red", "bone", "ember", width=2.75, fuller="red", half=6.5, bend=3, edge="bone", tip=6)
    i.paint("bone", lambda a, b: 9.5 <= a <= 16 and abs(abs(b) - 3.4 - (a - 9.5) * .16) <= .45 and a < 15, lambda a, b: 4 if b < 0 else 2.6)


def skullsplitter(i):
    battleaxe(i, "netherite", "bark", "red", "bone", out=8.6, flare=5.2, hook=1, wrap="hide")
    i.disc(20.5, 0, 3.4, "bone")
    i.set([(18, 9), (19, 9), (21, 11), (21, 12)], "black", 0)
    i.set([(19, 12)], "black", 1)


def gilded_cleaver(i):
    i.shaft(1.5, 12, "black", .75, "leather", 3)
    i.paint("golden", lambda a, b: 12 <= a <= 27 and -5 <= b <= 1.5 and a - b <= 30, lambda a, b: 4 if b < -3.9 else 3 if (a - b) % 5 > 1 else 2.4)
    i.paint("flame", lambda a, b: 12 <= a <= 27 and -5 <= b <= -4.2 and a - b <= 30, 4)
    i.paint("blood", lambda a, b: math.hypot(a - 24, b + .6) <= .9, 1)
    i.block(11, 12.6, -1.6, 1.6, "netherite")
    i.disc(1.6, 0, 1.6, "golden")


def gallows_axe(i):
    battleaxe(i, "steel", "black", "iron", "netherite", single=True, out=9.4, flare=6, hook=2.4, spike=False)
    i.paint("sand", lambda a, b: 13 <= a <= 16.4 and abs(b) <= 1, lambda a, b: 3 if round(a * 2) % 3 else 1.6)  # The rope.
    i.line([(17, 17), (19, 20), (18, 23)], "sand", 3)


def mountain_heart(i):
    warhammer(i, "stone", "dark_wood", "golden", "netherite", 17.4, 25.4, 6.6)
    i.disc(21.4, 0, 3, "ember")
    i.disc(21.4, 0, 1.4, "flame")
    for side in (-1, 1):
        i.paint("ember", lambda a, b: 2.4 <= b * side <= 5.4 and abs(a - 21.4 - .7 * math.sin(b * 2.2)) <= .35, 3)


def tree_trunk(i):
    i.paint("bark", lambda a, b: 1 <= a <= 28 and abs(b) <= .8 + 3 * max(0, (a - 9) / 19) ** 1.1, lambda a, b: (4 if b < -2 else 3 if b < .6 else 2) - (.9 if round(b * 1.4 + math.sin(a)) % 3 == 0 else 0))
    i.paint("pale_wood", lambda a, b: a > 26.4 and a <= 28.4 and abs(b) <= 3.4, lambda a, b: 3.6 if round(abs(b)) % 2 else 2.4)
    i.line([(12, 15), (9, 12), (9, 10)], "bark", 3, 1)
    i.line([(22, 14), (26, 17), (28, 17)], "bark", 2, 1)
    i.set([(8, 9), (9, 9), (10, 10), (8, 10), (29, 17), (29, 16), (28, 18), (28, 16)], "green", 3)
    i.set([(9, 8), (30, 16), (10, 9)], "green", 4)


def troll_femur(i):
    i.shaft(3, 25, "bone", 1.1)
    for a, b, r in ((26, -2.8, 4), (26, 2.8, 4), (24, 0, 3), (2.8, -1.4, 2.2), (2.8, 1.4, 2.2)):
        i.disc(a, b, r, "bone")
    i.shaft(6.5, 11.5, "hide", 1.1, "black", 3)
    i.line([(19, 11), (20, 13), (22, 13)], "hide", 2)
    i.set([(16, 16), (17, 15)], "green", 3)


def fallen_star(i):
    i.shaft(1.5, 20, "navy", .75)
    i.shaft(3, 9.5, "black", .75, "golden", 3)
    points = lambda a, b: math.hypot(a - 21.5, b) * (1 + .34 * math.cos(5 * math.atan2(b, a - 21.5) + math.pi))
    i.paint("meteor", lambda a, b: points(a, b) <= 6.2, lambda a, b: 3.4 if b < -1 else 2.6 if b < 2 else 1.8)
    i.paint("ember", lambda a, b: points(a, b) <= 6.2 and abs(math.sin(a * 1.3) + math.cos(b * 1.7)) < .28, 4)
    i.disc(21.5, 0, 2.2, "star")
    i.sparks("star", [(12, 3), (15, 6), (28, 19), (27, 1), (9, 6)], 4)
    i.disc(1.6, 0, 1.5, "golden")


def fang_spear(i):
    spear(i, "bone", "bark", "hide", width=1.8, tassel="fur")
    for side in (-1, 1):
        i.paint("bone", lambda a, b: 21 <= a <= 26 and abs(b * side - 2.6 + .07 * (a - 23) ** 2) <= .55 * (1 - (a - 21) / 7) + .2, lambda a, b: 4 if side < 0 else 2.8)
    i.set([(17, 17), (15, 18)], "red", 3)


def dragonfang(i):
    spear(i, "blood", "black", "golden", "ember", 2.6, 21, wings=True, gem="flame")
    i.sparks("ember", [(22, 4), (28, 12), (20, 7)], 4)


def coral_spear(i):
    i.shaft(.8, 22, "sand", .5)
    i.shaft(10, 14, "blue", .5, "navy", 2)
    i.blade(21, 31, "coral", 1.1, tip=5)
    for side in (-1, 1):
        i.paint("coral", lambda a, b: 20 <= a <= 27.6 and abs(b * side - min(3.4, (a - 19.4) * 1.3)) <= .6, lambda a, b: 4 if side < 0 else 2.7)
        i.paint("pink", lambda a, b: 27 <= a <= 28.4 and abs(b * side - 3.4) <= .6, 4)
    i.paint("coral", lambda a, b: abs(a - 20.4) <= .8 and abs(b) <= 2.4, 3)
    i.set([(19, 14), (17, 13)], "moon", 4)


def forgotten_spear(i):
    spear(i, "sand", "bark", "blue", "copper", 2.4, 21.5, gem="blue")
    i.paint("bark", lambda a, b: abs(a - 25) <= .3 and abs(b) <= 1.4, 1.6)
    i.set([(26, 6)], "bark", 1)
    i.paint("green", lambda a, b: 5 <= a <= 6.4 and abs(b) <= .6, 3)


def steam_halberd(i):
    halberd(i, "brass", "dark_wood", "copper", "steel", hook=False)
    i.disc(18.8, 3.4, 4.4, "copper")
    i.disc(18.8, 3.4, 1.8, "iron")
    i.line([(23, 13), (26, 11), (26, 8)], "brass", 3, 1)
    i.sparks("white", [(26, 6), (28, 5), (27, 4), (29, 3)], 3)
    i.disc(1, 0, 1.6, "steel")


def gale_glaive(i):
    i.shaft(.8, 19, "pale_wood", .5)
    i.shaft(8, 13, "blue", .5, "white", 2)
    i.blade(19, 31, "moon", lambda a: 2.6 - .1 * (a - 19), lambda a: .05 * (a - 21) ** 2 - 1.4, 6, "ice")
    i.guard(18.6, 3, "sculk", .7, -1)
    i.sparks("ice", [(24, 18), (25, 17), (25, 16), (24, 15), (20, 22), (21, 21), (21, 20), (28, 13), (29, 12), (29, 11), (28, 10), (17, 3), (18, 2)], 3)


def liberator(i):
    halberd(i, "steel", "red", "iron", "golden")
    i.paint("white", lambda a, b: 11 <= a <= 16.5 and .6 <= b <= 4.4 - .4 * abs(a - 13.6), lambda a, b: 4 if a > 13.6 else 3)  # The banner.
    i.paint("red", lambda a, b: abs(a - 13.7) <= .5 and .6 <= b <= 3.6, 3)
    i.disc(20, -3.6, 1.4, "golden")


def soul_scythe(i):
    scythe(i, "netherite", "bone", "soul", "black", thick=5, drop=10, long=26, handles=False)
    i.disc(26, 0, 3, "bone")
    i.set([(25, 4), (27, 6)], "soul", 4)
    i.sparks("soul", [(9, 14), (12, 11), (7, 17), (18, 10), (14, 13)], 3)


def harvest_moon(i):
    scythe(i, "star", "dark_wood", "moon", "leaf", thick=6.6, drop=13, long=24)
    i.set([(18, 4), (13, 6), (14, 6)], "brass", 2)
    i.line([(6, 25), (4, 22)], "green", 3)
    i.set([(3, 21), (5, 21), (3, 22)], "flame", 3)
    i.sparks("moon", [(5, 4), (9, 14), (3, 9)], 4)


def blaze_staff(i):
    quarterstaff(i, "golden", "ember", "black", both=False)
    i.paint("flame", lambda a, b: 1.5 <= a <= 25 and abs(b) <= .3 and round(a) % 4 == 0, 4)
    i.disc(25.6, 0, 4, "flame")
    for a, b in ((22, -4), (22, 4), (28.6, 0)):
        i.disc(a, b, 1.8, "ember")
    i.sparks("ember", [(20, 3), (28, 11), (22, 1), (30, 8), (18, 6)], 4)


def archmage_staff(i):
    quarterstaff(i, "golden", "purple", "navy", both=False, end=22)
    for side in (-1, 1):
        i.paint("golden", lambda a, b: 20.5 <= a <= 29 and abs(b * side - 4 * math.sin(max(0, a - 20.5) / 8.5 * math.pi * .85) - .3) <= .7, lambda a, b: 4 if side < 0 else 2.7)
    i.disc(25.4, 0, 3, "soul")
    i.set([(25, 5)], "white", 4)
    i.sparks("soul", [(20, 4), (28, 12), (18, 7), (30, 3)], 3)


def thorn_staff(i):
    i.shaft(1, 25, "bark", .75, curve=lambda a: .7 * math.sin(a * .55))
    i.shaft(1, 25, "green", .4, curve=lambda a: 1.3 * math.sin(a * .8))
    for at, side in ((6, 1), (9, -1), (17, 1), (20, -1), (23, 1)):
        i.paint("silver", lambda a, b: abs(a - at) <= .5 and .9 <= b * side <= 2.6, 4)
    i.disc(26.6, 0, 4.2, "rose")
    i.disc(26.6, 0, 1.8, "red", flat=1.6)
    i.disc(23.6, -2.4, 1.6, "green"), i.disc(23.6, 2.4, 1.6, "green")
    i.disc(9.6, 1.8, 1.2, "red")


def venom_fang(i):
    throwing_knife(i, "bone", "green", "venom", "venom", 1.25, 1.2)
    i.sparks("venom", [(7, 2), (5, 2), (3, 6)], 4)


def star_knives(i):
    star = lambda a, b: math.hypot(a - 7.5, b) * (1 + .5 * math.cos(4 * math.atan2(b, a - 7.5) + math.pi))
    i.paint("star", lambda a, b: star(a, b) <= 3.4 and math.hypot(a - 7.5, b) > .8, lambda a, b: 4 if b < 0 else 3 if a > 7.5 else 2.3)
    i.paint("navy", lambda a, b: .5 < math.hypot(a - 7.5, b) <= 1.3, 3)


def stormcaller(i):
    throwing_axe(i, "stormy", "navy", "spark", "golden", True)
    i.sparks("spark", [(3, 3), (4, 4), (3, 5), (14, 11), (13, 12)], 4)


def harpoon(i):
    i.shaft(1.5, 10, "wood", .5)
    i.blade(9, 14.4, "iron", .75, tip=3)
    i.paint("iron", lambda a, b: abs(a - 11 + abs(b) * .9) <= .6 and abs(b) <= 2.6, lambda a, b: 4 if b < 0 else 2.6)
    i.line([(3, 9), (2, 11), (4, 13)], "sand", 3)
    i.set([(5, 9), (6, 10)], "sand", 3)


RELIC_BOWS = {
    "moonbow": dict(shape=dict(LONG, belly=8, recurve=2.4, thick=1.05), metal="silver", stave="moon", grip="navy", string="ice", tips="blue", arrow=("moon", "ice", "blue"),
                    after=lambda i, pull: i.sparks("star", [(4, 5), (9, 2), (2, 11)], 4)),
    "marrow_bow": dict(shape=dict(LONG, belly=6.6, recurve=1.2, thick=1.15), metal="bone", stave="bone", grip="hide", string="ice", tips="ice", arrow=("bone", "ice", "white"),
                       after=lambda i, pull: i.paint("hide", lambda a, b: a % 5 < .6 and abs(b - arc(a, **dict(LONG, belly=6.6 + pull * .35, recurve=1.2))) < .4, 2.4)),
    "tide_bow": dict(shape=dict(SHORT, belly=6.4, recurve=3.4), metal="golden", stave="sculk", grip="coral", string="soul", tips="coral", arrow=("sand", "coral", "soul"),
                     after=lambda i, pull: i.sparks("soul", [(5, 8), (8, 5), (3, 12)], 3)),
    "fair_bow": dict(shape=SHORT, metal="flame", stave="red", grip="blue", string="string", tips="flame", arrow=("white", "red", "flame"),
                     after=lambda i, pull: i.sparks("flame", [(4, 9), (9, 4)], 4) or i.sparks("pink", [(6, 6)], 4) or i.sparks("soul", [(3, 6), (7, 3)], 4)),
}
RELIC_CROSSBOWS = {
    "repeater": dict(metal="steel", stock="dark_wood", limb="bark", trim="brass", after=lambda i: i.block(12.6, 18.4, -3.4, 2, "brass") or i.block(13.6, 17.4, -2.4, 1, "wood")),
    "siege_crossbow": dict(metal="netherite", stock="bark", limb="steel", trim="red", after=lambda i: i.disc(15.5, -8.8, 2.4, "ember") or i.guard(15.5, 0.1, "red")),
}


# ---- the metals

def head(kind, make):
    """What is left of a weapon without what it is held by: only its metal. In the middle of the picture."""
    i, other = Art(16 if kind in SMALL else 32), "red"
    if kind in BOWS:
        bow(i, make, BOWS[kind], stave=make, grip=make, string=other)
    elif kind == "heavy_crossbow":
        crossbow(i, make, stock=other, string=other, plate=other)
    else:
        whole = ("band", "tie") if kind in ("battleaxe", "warhammer", "halberd") else ()
        KINDS[kind](i, make, **{part: (make if part in whole else other) if isinstance(what, str) else what for part, what in plain(kind, make).items()})
    left = {p for p, c in i.cells.items() if c[0] in TONES[make]}
    # Without the knobs and rings that are left alone.
    pieces = []
    while left:
        piece, edge = set(), [left.pop()]
        while edge:
            x, y = edge.pop()
            piece.add((x, y))
            near = {(x + a, y + b) for a in (-1, 0, 1) for b in (-1, 0, 1)} & left
            left -= near
            edge += near
        pieces.append(piece)
    kept = {p for piece in pieces if len(piece) * 4 >= max(map(len, pieces)) for p in piece}
    i.cells = {p: c for p, c in i.cells.items() if p in kept}
    if kind == "quarterstaff":  # Its two ends, side by side.
        i.cells = {(x - 8, y + 5) if x > 16 else (x + 8, y - 5): c for (x, y), c in i.cells.items()}
    dx, dy = (round((i.size - 1 - min(p[axis] for p in i.cells) - max(p[axis] for p in i.cells)) / 2) for axis in (0, 1))
    i.cells = {(x + dx, y + dy): c for (x, y), c in i.cells.items()}
    # The small ones fill the picture too.
    return i.image().crop((8, 8, 24, 24)) if i.size == 32 and all(9 <= n < 23 for p in i.cells for n in p) else i.image()


def fitting(make):
    i = Art(16)
    i.guard(8.5, 5, make, .5)
    for across in (-5, 5):
        i.disc(8.5, across, 1.3, make)
    i.paint(make, lambda a, b: 6.5 <= a <= 10 and abs(b) <= 1.1, lambda a, b: 4 if b < 0 else 2.4)
    i.paint("black", lambda a, b: 7.5 <= a <= 9 and abs(b) <= .3, 1)
    return i.image()


def grip():
    i = Art(16)
    i.shaft(3.5, 12, "wood", .8, "leather", 3)
    return i.image()


def shaft():
    i = Art(16)
    i.shaft(1, 14.5, "wood", .5)
    i.shaft(6, 9.5, "leather", .5)
    return i.image()


def bowstring():
    i = Art(16)
    i.paint("string", lambda a, b: 3.2 <= math.hypot(a - 7.5, (b) * 1.25) * 1.414 <= 6.6 and (round(a + b) + round(a - b)) % 5, lambda a, b: 4 if b < 0 else 2.6)
    i.paint("leather", lambda a, b: abs(a - 7.5) <= 1 and 1.5 <= b <= 5.5, 3)
    return i.image()


def ingot(name):
    """A bar seen from a corner: the top slants, the front is the long side and the end is in the shade."""
    i = Art(16)
    for y in range(4, 8):
        shift = 7 - y
        i.set([(x, y) for x in range(2 + shift, 11 + shift)], name, 4 if y < 6 else 3)
    for y in range(8, 12):
        i.set([(x, y) for x in range(2, 11)], name, 3 if y == 8 else 2)
    for x in range(11, 14):
        i.set([(x, y) for y in range(8 - (x - 10), 12 - (x - 10))], name, 1.6)
    i.set([(x, 7) for x in range(2, 11)], name, 4)
    i.set([(5, 6), (6, 6), (7, 5)], name, 4)
    return i.image()


def raw(name, bed):
    i, pick = Art(16), seeded("raw" + name)
    for cx, cy, r in ((6, 7, 4.2), (10.4, 9.6, 3.7), (5, 11.4, 2.6)):
        i.relief({(x, y) for x in range(16) for y in range(16) if math.hypot(x - cx, (y - cy) * 1.1) <= r}, bed, 3)
    inside = [p for p in i.cells]
    for cx, cy in ((5, 5), (8, 6), (4, 8), (10, 8), (12, 10), (8, 10), (5, 12), (10, 12)):
        i.set([p for p in ((cx, cy), (cx + 1, cy), (cx, cy + 1)) if p in i.cells], name, pick.choice((3, 4)))
    return i.image()


def blend(name, other):
    i, pick = Art(16), seeded("blend")
    heap = {(x, y) for x in range(16) for y in range(16) if 5 + abs(x - 7.6) ** 1.6 * .32 <= y <= 12 - abs(x - 7.6) * .12}
    i.relief(heap, name, 3)
    for p in heap:
        if pick.random() < .3:
            i.set([p], other, pick.choice((2, 3, 4)))
    return i.image()


def ore_layer(name, seed):
    """Only the veins: the stone under them is the game's own."""
    out, pick = Image.new("RGBA", (16, 16)), seeded(seed)
    tones = TONES[name]
    for cx, cy in ((3, 3), (10, 2), (6, 7), (12, 8), (2, 11), (9, 13), (13, 13)):
        cells = {(cx + dx, cy + dy) for dx, dy in ((0, 0), (1, 0), (0, 1), (-1, 0), (1, 1), (-1, 1), (0, -1), (2, 0)) if pick.random() < .72} | {(cx, cy)}
        for x, y in cells:
            if 0 <= x < 16 and 0 <= y < 16:
                up = (x, y - 1) in cells or (x - 1, y) in cells
                out.putpixel((x, y), (tones[2] if up and pick.random() < .6 else tones[4] if not up else tones[3]) + (255,))
        for x, y in cells:
            if (x + 1, y + 1) not in cells and x + 1 < 16 and y + 1 < 16 and out.getpixel((x + 1, y + 1))[3] == 0:
                out.putpixel((x + 1, y + 1), tones[1] + (170,))
    return out


def storage(name):
    """Bars laid one on the other inside a frame."""
    out, tones = Image.new("RGBA", (16, 16)), TONES[name]
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                tone = 4 if y == 0 or x == 0 and y < 15 else 1
            elif x in (1, 14) or y in (1, 14):
                tone = 3
            else:
                row = (y - 2) % 4
                tone = (4, 3, 3, 2)[row]
                if row in (1, 2) and (x * 2 + y * 3) % 23 == 0:
                    tone = 4
            out.putpixel((x, y), tones[tone] + (255,))
    return out


def effect(name):
    i = Art(18)
    if name == "bleeding":
        for cx, top, r in ((7, 2, 4), (13, 9, 2.2)):
            i.relief({(x, y) for x in range(18) for y in range(18) if y >= top and math.hypot(x - cx, y - top - r * 1.6) <= r or top <= y <= top + r * 1.6 and abs(x - cx) <= (y - top) * .5}, "red", 3)
    elif name == "cracked":
        i.relief({(x, y) for x in range(18) for y in range(18) if 2 <= y <= 15 and abs(x - 8.5) <= (6 if y < 9 else 6 - (y - 9) * .95)}, "steel", 3)
        i.line([(10, 2), (8, 6), (11, 8), (7, 11), (9, 14)], "black", 0, 0)
        i.line([(8, 6), (4, 8)], "black", 0, 0)
    else:
        for cx, cy, r in ((5, 6, 3.6), (13, 5, 3), (9, 13, 3.4)):
            i.relief({(x, y) for x in range(18) for y in range(18) if math.hypot(x - cx, y - cy) * (1 + .38 * math.cos(5 * math.atan2(y - cy, x - cx) - math.pi / 2)) <= r}, "star", 2)
    return i.image()


def own_sword(make):
    i = Art(16)
    i.shaft(1.6, 4, plain("dagger", make)["grip"])
    i.blade(5, 14.6, make, 1, tip=2)
    i.guard(4.6, 3, plain("dagger", make)["guard"], .5)
    i.disc(1, 0, 1, plain("dagger", make)["guard"])
    return i.image()


def own_axe(make):
    i = Art(16)
    i.shaft(1.2, 12.6, plain("dagger", make)["grip"])
    i.axe(10.6, 4.4, 1.6, 2.9, -1, make)
    i.block(9.6, 11.8, .5, 2, make)
    return i.image()


# ---- how they are held

def multiply(m, n):
    return [[sum(m[r][k] * n[k][c] for k in range(3)) for c in range(3)] for r in range(3)]


def turned(angles, v):
    x, y, z = (math.radians(a) for a in angles)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    m = multiply(multiply([[1, 0, 0], [0, cx, -sx], [0, sx, cx]], [[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]), [[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return [sum(m[r][c] * v[c] for c in range(3)) for r in range(3)]


# The game's own way of holding a sword, a bow and a crossbow: rotation, place and size, and the point of the picture that is in the fist.
HAND = dict(sword=dict(thirdperson_righthand=((0, -90, 55), (0, 4, .5), .85), thirdperson_lefthand=((0, 90, -55), (0, 4, .5), .85),
                       firstperson_righthand=((0, -90, 25), (1.13, 3.2, 1.13), .68), firstperson_lefthand=((0, 90, -25), (1.13, 3.2, 1.13), .68)),
            bow=dict(thirdperson_righthand=((-80, 260, -40), (-1, -2, 2.5), .9), thirdperson_lefthand=((-80, -280, 40), (-1, -2, 2.5), .9),
                     firstperson_righthand=((0, -90, 25), (1.13, 3.2, 1.13), .68), firstperson_lefthand=((0, 90, -25), (1.13, 3.2, 1.13), .68)),
            crossbow=dict(thirdperson_righthand=((-90, 0, -60), (2, .1, -3), .9), thirdperson_lefthand=((-90, 0, 30), (2, .1, -3), .9),
                          firstperson_righthand=((-90, 0, -55), (1.13, 3.2, 1.13), .68), firstperson_lefthand=((-90, 0, 35), (1.13, 3.2, 1.13), .68)))
TAKEN = dict(sword=(-4.5, -4.5), bow=(-2.5, 2.5), crossbow=(1, -1))
# Way, size next to the game's, the same in first person, and where the fist goes, along the diagonal and across.
HELD = dict(dagger=("sword", .82, .85, 3, 0), rapier=("sword", 1.45, 1.2, 5.5, 0), katana=("sword", 1.7, 1.3, 5.5, 0), scimitar=("sword", 1.45, 1.2, 5.5, -1), greatsword=("sword", 2.3, 1.7, 5.5, 0),
            battleaxe=("sword", 2.05, 1.6, 7, 0), warhammer=("sword", 2, 1.55, 7, 0), spear=("sword", 3, 2, 9.5, 0), halberd=("sword", 3, 2, 9.5, 0), scythe=("sword", 3, 2, 9.5, 0),
            quarterstaff=("sword", 2.4, 1.7, 11.5, 0), longbow=("bow", 1.75, 1.35, 15.5, -6), shortbow=("bow", 1.05, 1, 15.5, -5), heavy_crossbow=("crossbow", 1.45, 1.2, 15.5, 2),
            throwing_knife=("sword", .75, .8, 4, 0), throwing_axe=("sword", .95, .9, 3.5, 0))


# In first person the long ones lean away from the eyes, or most of them would be out of sight. In degrees; the game's own is 25.
LEAN = dict(rapier=45, katana=50, scimitar=42, greatsword=62, battleaxe=62, warhammer=62, spear=78, halberd=74, scythe=70, quarterstaff=72)


def held(kind):
    way, size, close, along, across = HELD[kind]
    pixels = 16 if kind in SMALL else 32
    fist = [(along + across + .5) / pixels * 16 - 8, (along - across + .5) / pixels * 16 - 8, 0]
    display = {}
    for view, (rotation, place, scale) in HAND[way].items():
        ours = scale * (close if view.startswith("first") else size)
        left = view.endswith("lefthand")
        # The left hand is the reflection of the right one: the game changes the sign of these three.
        base = (rotation[0], -rotation[1], -rotation[2]) if left else rotation
        if view.startswith("first") and kind in LEAN:
            rotation = (rotation[0], rotation[1], math.copysign(LEAN[kind], rotation[2]))
        real = (rotation[0], -rotation[1], -rotation[2]) if left else rotation
        # The fist stays where the game has it, whatever the size and the turn.
        moved = [a - b for a, b in zip(turned(base, [scale * one for one in (*TAKEN[way], 0)]), turned(real, [ours * one for one in fist]))]
        display[view] = dict(rotation=list(rotation), translation=[round(place[0] + (-moved[0] if left else moved[0]), 3), round(place[1] + moved[1], 3), round(place[2] + moved[2], 3)],
                             scale=[round(ours, 3), round(ours, 3), round(min(ours, scale * 1.4), 3)])
    return dict(parent="minecraft:item/generated", display=display)


# ---- all of it

def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")


def save(image, folder, name):
    path = ROOT / "textures" / folder / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)
    return image


def item_model(name, parent, **layers):
    write(ROOT / "models/item" / f"{name}.json", dict(parent=parent, textures={"layer0": f"medievalrpg:item/{name}"} | layers))


def bow_files(name, kind, draw):
    images = [draw(pull) for pull in range(4)]
    parent = f"medievalrpg:item/held/{kind}"
    save(images[0], "item", name)
    model = dict(parent=parent, textures=dict(layer0=f"medievalrpg:item/{name}"), overrides=[
        dict(predicate=dict(pulling=1) | (dict(pull=at) if at else {}), model=f"medievalrpg:item/{name}_pulling_{n}") for n, at in enumerate((0, .65, .9))])
    write(ROOT / "models/item" / f"{name}.json", model)
    for n in range(3):
        save(images[n + 1], "item", f"{name}_pulling_{n}")
        item_model(f"{name}_pulling_{n}", parent)
    return images[0]


def crossbow_files(name, draw):
    parent = "medievalrpg:item/held/heavy_crossbow"
    states = {"": (0, None), "_pulling_0": (1, None), "_pulling_1": (2, None), "_pulling_2": (3, None), "_arrow": (3, "arrow"), "_firework": (3, "firework")}
    for suffix, (pull, load) in states.items():
        save(draw(pull, load), "item", name + suffix)
        if suffix:
            item_model(name + suffix, parent)
    at = lambda suffix: f"medievalrpg:item/{name}{suffix}"
    write(ROOT / "models/item" / f"{name}.json", dict(parent=parent, textures=dict(layer0=at("")), overrides=[
        dict(predicate=dict(pulling=1), model=at("_pulling_0")), dict(predicate=dict(pulling=1, pull=.58), model=at("_pulling_1")), dict(predicate=dict(pulling=1, pull=1.0), model=at("_pulling_2")),
        dict(predicate=dict(charged=1), model=at("_arrow")), dict(predicate=dict(charged=1, firework=1), model=at("_firework"))]))
    return draw(0, None)


def sheet(images, columns, path, zoom=3):
    cell = 32 * zoom + 8
    out = Image.new("RGBA", (columns * cell, -(-len(images) // columns) * cell), (118, 126, 118, 255))
    for n, image in enumerate(images):
        out.alpha_composite(image.resize((32 * zoom, 32 * zoom), Image.NEAREST), (n % columns * cell + 4, n // columns * cell + 4))
    path.parent.mkdir(parents=True, exist_ok=True)
    out.save(path)


def main():
    kinds = [name.lower() for name in re.findall(r"^    ([A-Z_]+)\(Family", (SOURCE / "Kind.java").read_text(), re.M)]
    makes = [dict(wood="wooden").get(name.lower(), name.lower()) for name in re.findall(r"^    ([A-Z]+)\((?:Tiers|BlockTags)", (SOURCE / "Make.java").read_text(), re.M) if name != "RELIC"]
    relics = [(name.lower(), kind.lower()) for name, kind in re.findall(r"^    ([A-Z_]+)\(([A-Z_]+), (?:UNCOMMON|RARE|EPIC)", (SOURCE / "Relic.java").read_text(), re.M)]
    assert len(kinds) == 16 and len(makes) == 11 and len(relics) == 44, (len(kinds), len(makes), len(relics))
    source = (SOURCE / "Kind.java").read_text()
    simple = re.search(r"boolean simple\(\) \{.*?case ([A-Z_, ]+) ->", source, re.S).group(1).lower().split(", ")
    least = makes.index(re.search(r"Make LEAST = Make\.([A-Z]+);", source).group(1).lower())
    comes = lambda kind, make: kind in simple or makes.index(make) >= least
    for kind in kinds:
        write(ROOT / "models/item/held" / f"{kind}.json", held(kind))

    generic = []
    for kind in kinds:
        for make in makes:
            name = f"{make}_{kind}"
            if not comes(kind, make):
                generic.append(Image.new("RGBA", (32, 32)))
                continue
            wood = dict(wooden="bark", stone="bark", golden="pale_wood", diamond="dark_wood", mithril="pale_wood", netherite="black", silver="dark_wood", steel="dark_wood").get(make, "wood")
            if kind in BOWS:
                def draw(pull):
                    i = Art()
                    bow(i, make, BOWS[kind], stave=wood if make != "wooden" else "wooden", grip="hide" if make in ("wooden", "stone") else "leather", pull=pull)
                    return i.image()
                generic.append(bow_files(name, kind, draw))
            elif kind == "heavy_crossbow":
                def draw(pull, load):
                    i = Art()
                    crossbow(i, make, stock=wood, pull=pull, load=load)
                    return i.image()
                generic.append(crossbow_files(name, draw))
            else:
                i = Art(16 if kind in SMALL else 32)
                KINDS[kind](i, make, **plain(kind, make))
                generic.append(save(i.image(), "item", name))
                item_model(name, f"medievalrpg:item/held/{kind}")

    named = []
    for name, kind in relics:
        if kind in BOWS:
            look = dict(RELIC_BOWS[name])
            after, shape, metal = look.pop("after"), look.pop("shape"), look.pop("metal")

            def draw(pull):
                i = Art()
                bow(i, metal, shape, pull=pull, **look)
                after(i, pull)
                return i.image()
            named.append(bow_files(name, kind, draw))
        elif kind == "heavy_crossbow":
            look = dict(RELIC_CROSSBOWS[name])
            after = look.pop("after")

            def draw(pull, load):
                i = Art()
                crossbow(i, pull=pull, load=None, **look)
                after(i)
                if load:
                    top = Art()
                    crossbow(top, pull=pull, load=load, **look)
                    bare = Art()
                    crossbow(bare, pull=pull, load=None, **look)
                    i.cells |= {p: c for p, c in top.cells.items() if bare.cells.get(p) != c}
                return i.image()
            named.append(crossbow_files(name, draw))
        else:
            i = Art(16 if kind in SMALL else 32)
            globals()[name](i)
            named.append(save(i.image(), "item", name))
            item_model(name, f"medievalrpg:item/held/{kind}")

    parts = [save(image(), "item", name) for name, image in dict(weapon_grip=grip, weapon_shaft=shaft, bowstring=bowstring).items()]
    names = ["weapon_grip", "weapon_shaft", "bowstring"]
    for make in makes:
        if make in ("wooden", "stone", "netherite"):
            continue
        for name, image in [(f"{make}_fitting", fitting(make))] + [(f"{make}_{kind}_head", head(kind, make)) for kind in kinds if comes(kind, make)]:
            parts.append(save(image, "item", name))
            names.append(name)
    for name in names:
        item_model(name, "minecraft:item/generated")
    sheet(parts, 17, pathlib.Path("art/blockbench/previews/weapon_parts.png"), 2)

    metals = []
    for make in ("copper", "bronze", "silver", "steel", "mithril"):
        for name, image in ((f"{make}_sword", own_sword(make)), (f"{make}_axe", own_axe(make))):
            metals.append(save(image, "item", name))
            item_model(name, "minecraft:item/handheld")
    for name, image in dict(raw_silver=raw("silver", "stone"), silver_ingot=ingot("silver"), bronze_blend=blend("copper", "iron"), bronze_ingot=ingot("bronze"), steel_ingot=ingot("steel"),
                            raw_mithril=raw("mithril", "flint"), mithril_ingot=ingot("mithril")).items():
        metals.append(save(image, "item", name))
        item_model(name, "minecraft:item/generated")
    for metal in ("silver", "bronze", "steel", "mithril"):
        name = f"{metal}_block"
        metals.append(save(storage(metal), "block", name))
        write(ROOT / "models/block" / f"{name}.json", dict(parent="minecraft:block/cube_all", textures=dict(all=f"medievalrpg:block/{name}")))
    for name, metal, bed in (("silver_ore", "silver", "stone"), ("deepslate_silver_ore", "silver", "deepslate"), ("mithril_ore", "mithril", "deepslate")):
        metals.append(save(ore_layer(metal, name), "block", name))
        ends = "minecraft:block/deepslate_top" if bed == "deepslate" else "minecraft:block/stone"
        faces = lambda pick: {side: dict(texture=pick(side), cullface=side) for side in ("down", "up", "north", "south", "west", "east")}
        write(ROOT / "models/block" / f"{name}.json", dict(parent="minecraft:block/block", render_type="minecraft:cutout",
              textures=dict(bed=f"minecraft:block/{bed}", ends=ends, vein=f"medievalrpg:block/{name}", particle=f"minecraft:block/{bed}"),
              elements=[{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces(lambda side: "#ends" if side in ("up", "down") else "#bed")},
                        {"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces(lambda side: "#vein")}]))
    for name in ("silver_block", "bronze_block", "steel_block", "mithril_block", "silver_ore", "deepslate_silver_ore", "mithril_ore"):
        write(ROOT / "blockstates" / f"{name}.json", dict(variants={"": dict(model=f"medievalrpg:block/{name}")}))
        write(ROOT / "models/item" / f"{name}.json", dict(parent=f"medievalrpg:block/{name}"))
    for name in ("bleeding", "cracked", "stunned"):
        metals.append(save(effect(name), "mob_effect", name))

    sheet(generic, len(makes), pathlib.Path("art/blockbench/previews/arsenal.png"), 2)
    sheet(named, 9, pathlib.Path("art/blockbench/previews/relics.png"), 4)
    sheet(metals, 9, pathlib.Path("art/blockbench/previews/metals.png"), 3)
    print(sum(comes(kind, make) for kind in kinds for make in makes), "weapons,", len(named), "with a name and", len(metals), "metals and icons")


if __name__ == "__main__":
    main()
