"""The steam robot of the gnomes: model, textures and the pictures of its parts.

Boxes on bones, like the races (tools/race_models.py, whose boxes, packing and Blockbench writer it uses), painted by
material instead of by grid: riveted plates, staves, pipes, coal... Each chassis is the same model with other metals.
Every module is a group of bones the game shows when it is fitted. It writes:

  art/blockbench/steam_robot.bbmodel                 Blockbench project (Modded Entity, box UV)
  art/blockbench/previews/steam_robot.png            the four chassis and every module
  textures/entity/robot/<chassis>.png                and glow.png, what shines with the fire lit
  textures/entity/robot/<specialty>.png              the paint of the specialties of the engineer
  client/model/SteamRobotLayer.java                  the boxes as a Minecraft layer definition
  textures/item/*.png, models/item/*.json            scrap, gear, boiler, frame, wrench and modules
  textures/gui/sprites                               the bar of the pressure and two icons

Run from the project root: python3 tools/robot_art.py
"""
import json, math, os, random, zlib
from PIL import Image

import race_models as rm
from race_models import Bone, Box, deg

ASSETS = os.path.join(rm.ROOT, 'src/main/resources/assets/medievalrpg')
OUT = os.path.join(ASSETS, 'textures/entity/robot')
JAVA = os.path.join(rm.ROOT, 'src/main/java/rpg/medievalrpg/client/model/SteamRobotLayer.java')
ARM_TOOLS = ('claw', 'iron_fist', 'saw', 'drill', 'harvester', 'steam_cannon', 'steam_jet', 'mortar', 'borer', 'tower_shield')
OTHERS = ('iron_plating', 'spiked_plating', 'large_boiler', 'economizer', 'spring_legs', 'stride_legs', 'floats',
          'cargo_chest', 'headlamp', 'repair_arm', 'reactive_plating', 'shoulder_gun', 'prospector', 'clockwork_pilot')

bones = []


def bone(name, pivot, *boxes, turn=(0, 0, 0), parent=None):
    bones.append(Bone(name, pivot, [Box(*b) for b in boxes], deg(*turn), parent))


def build():
    """Minecraft model space: pixels, y down, facing -z, the ground at y = 24."""
    bone('head', (0, 24, 0))  # Unused: the renderer of the previews looks for it.
    # The body: a big barrel with the top open, held by hoops, with a furnace for a mouth and two gauges for eyes.
    bone('body', (0, 9, 0),
         (-8, -2, -7, 16, 2, 14, 'floor'),
         (-8, -14, -7, 16, 12, 2, 'staves'), (-8, -14, 5, 16, 12, 2, 'staves'),
         (-8, -14, -5, 2, 12, 10, 'staves_side'), (6, -14, -5, 2, 12, 10, 'staves_side'),
         (-5, 0, -4, 10, 3, 8, 'hip'))
    bone('hoops', (0, 0, 0),
         (-9, -15, -8, 18, 2, 2, 'rim'), (-9, -15, 6, 18, 2, 2, 'rim'),
         (-9, -15, -6, 2, 2, 12, 'rim_side'), (7, -15, -6, 2, 2, 12, 'rim_side'),
         (-8, -4, -7, 16, 2, 14, 'hoop', 0.4), parent='body')
    bone('mouth', (0, -9, -7), (-5, 0, -1, 10, 6, 1, 'furnace'), (-6, 5, -2, 12, 1, 2, 'brass'),
         (-6, -1, -2, 12, 1, 2, 'patch'), parent='body')
    bone('right_eye', (-4, -11, -7), (-2, -2, -2, 4, 4, 2, 'gauge'), parent='body', turn=(0, 0, 4))
    bone('left_eye', (4, -11.5, -7), (-1.5, -1.5, -2, 3, 3, 2, 'gauge_small'), parent='body', turn=(0, 0, -6))
    bone('patch_a', (8, -8, 1), (-0.5, -3, -3, 1, 6, 5, 'patch'), parent='body', turn=(7, 0, 0))
    bone('patch_b', (-8, -9, -1), (-0.5, -2, -2, 1, 5, 4, 'patch_b'), parent='body', turn=(-9, 0, 0))
    # The boiler on its back, with a crooked chimney, and the coal basket beside it.
    bone('boiler', (0, -13, 7), (-5, 0, 0, 9, 14, 6, 'boiler'), (-6, 3, -0.5, 11, 1, 7, 'brass'), (-6, 10, -0.5, 11, 1, 7, 'brass'),
         (-4, 14, 1, 7, 2, 4, 'dark'), parent='body')
    bone('chimney', (3.5, -1, 3.5), (-1.5, -8, -1.5, 3, 9, 3, 'pipe'), parent='boiler', turn=(-4, 0, 3))
    bone('chimney_top', (0, -8, 0), (-1.5, -5, -1.5, 3, 5, 3, 'pipe_b'), (-2.5, -7, -2.5, 5, 2, 5, 'dark'), parent='chimney', turn=(5, 0, -11))
    bone('valve', (-2, 0, 3), (-1, -3, -1, 2, 3, 2, 'brass'), (-2, -4, -0.5, 4, 1, 1, 'red'), parent='boiler')
    bone('basket', (6, 3, 2.5), (-2, 0, -3, 5, 7, 6, 'basket'), (-1.5, -1, -2.5, 4, 1, 5, 'coal'), parent='boiler')
    bone('gauge_pipe', (-6, 6, 2), (-2, -1, -1, 3, 2, 2, 'pipe_x'), (-3, -7, -1, 2, 8, 2, 'pipe_b'), parent='boiler')
    for side, sign in (('right', -1), ('left', 1)):
        odd = side == 'left'
        bone(side + '_arm', (sign * 10.5, -3, 0),
             (-3, -4, -3, 6, 6, 6, 'shoulder_b' if odd else 'shoulder'), (-2, 2, -2, 4, 7, 4, 'pipe_arm' if odd else 'limb'),
             turn=(6, 0, -sign * 5))
        bone(side + '_forearm', (0, 9, 0), (-2.5, -1.5, -2.5, 5, 3, 5, 'joint'), (-2, 1, -2, 4, 6, 4, 'limb' if odd else 'pipe_arm'),
             (-3, 5, -3, 6, 2, 6, 'cuff'), parent=side + '_arm', turn=(-52, 0, 0))
        tools(side)
        bone(side + '_leg', (sign * 4.5, 11, 0), (-2, -1, -2, 4, 7, 4, 'limb'), (-2.5, -1.5, -2.5, 5, 3, 5, 'joint'), turn=(-14, 0, 0))
        bone(side + '_shin', (0, 6, 0), (-2.5, -1, -2.5, 5, 6, 5, 'shin_b' if odd else 'shin'), parent=side + '_leg', turn=(26, 0, 0))
        bone(side + '_foot', (0, 5, 0), (-3.5, 0, -5.5, 7, 3, 9, 'foot'), (-2.5, -0.5, -6.5, 5, 2, 1, 'brass'), parent=side + '_shin', turn=(-12, 0, 0))
        # Legs
        bone(side + '_spring_legs', (0, 0, 0), *[(-3, i * 2 - 1, -3, 6, 1, 6, 'coil', 0.2) for i in range(3)], parent=side + '_shin')
        bone(side + '_stride_legs', (sign * 3, 0, 0), (-1, -2, -1, 2, 8, 2, 'piston'), (-0.5, 5, -3, 1, 6, 1, 'blade_flat'), (-1.5, -3, -1.5, 3, 2, 3, 'brass'),
             parent=side + '_leg')
        bone(side + '_floats', (sign * 4.5, 0, -1), (-2, -3, -6, 4, 6, 12, 'float'), (-2, -3, -4, 4, 6, 1, 'brass', 0.3), (-2, -3, 3, 4, 6, 1, 'brass', 0.3),
             parent=side + '_foot')
    plating('iron_plating', 'armour')
    plating('spiked_plating', 'armour_dark')
    plating('reactive_plating', 'armour_brass')
    bone('large_boiler', (-0.5, 0, 0), (-6, 1, 0, 11, 12, 8, 'boiler_big'), (-7, 4, -0.5, 13, 1, 9, 'brass'), (-7, 9, -0.5, 13, 1, 9, 'brass'),
         (-5, -7, 3, 3, 8, 3, 'pipe'), (-6, -9, 2, 5, 2, 5, 'dark'), parent='boiler')
    bone('economizer', (0, 0, 0), *[(-6, 1 + i * 3, 5.5, 11, 1, 2, 'pipe_x') for i in range(4)],
         (-7, 1, 5.5, 1, 10, 2, 'pipe_b'), (5, 1, 5.5, 1, 10, 2, 'pipe_b'), parent='boiler')
    bone('cargo_chest', (0, -2, 7), (-7, 0, 0, 14, 5, 7, 'chest_lid'), (-7, 5, 0, 14, 7, 7, 'chest'), (-1, 3, 7, 2, 4, 1, 'brass'), parent='boiler')
    bone('headlamp', (0, -15, -7), (-0.5, -4, -0.5, 1, 4, 1, 'dark'), (-2.5, -9, -2.5, 5, 5, 5, 'lamp'), (-2, -10, -2, 4, 1, 4, 'brass'),
         (-3, -4.5, -3, 6, 1, 6, 'brass'), parent='body')
    bone('repair_arm', (-8, -15, 5), (-1.5, -2, -1.5, 3, 3, 3, 'joint'), (-0.5, -9, -0.5, 1, 7, 1, 'piston'), parent='body', turn=(-18, 0, -12))
    bone('repair_hand', (0, -9, 0), (-0.5, -0.5, -7, 1, 1, 7, 'piston_z'), (-1.5, -1, -8, 3, 2, 1, 'brass'), (-1.5, -1, -10, 1, 2, 2, 'steel'), (0.5, -1, -10, 1, 2, 2, 'steel'),
         parent='repair_arm', turn=(28, -24, 0))
    # Those of the specialties.
    bone('shoulder_gun', (-6, -15, 5), (-1.5, -4, -1.5, 3, 4, 3, 'dark'), (-2.5, -8, -4, 5, 4, 8, 'red_plate'), (-1, -7, -13, 2, 2, 9, 'steel'),
         (-1.5, -7.5, -14, 3, 3, 2, 'brass'), (-4.5, -8, -1, 2, 5, 4, 'fist_band'), parent='body', turn=(4, 0, 0))
    bone('prospector', (-6, -15, 5), (-0.5, -8, -0.5, 1, 8, 1, 'piston'), (-3.5, -14, -1, 7, 7, 1, 'brass'), (-2, -12.5, -2, 4, 4, 1, 'gauge'),
         (-0.5, -11, -5, 1, 1, 3, 'steel'), (-1, -11.5, -6, 2, 2, 1, 'red'), parent='body', turn=(-10, 14, 0))
    bone('clockwork_pilot', (-0.5, 6.5, 6), (-4, -4, 0, 8, 8, 2, 'fist_band'), (-1, -1, 2, 2, 2, 3, 'steel'), parent='boiler')
    bone('clockwork_key', (0, 0, 5), (-1, -1, 0, 2, 2, 1, 'brass'), (-6, -2.5, 0, 5, 5, 1, 'brass'), (1, -2.5, 0, 5, 5, 1, 'brass'), parent='clockwork_pilot', turn=(0, 0, 24))


def tools(side):
    fore = side + '_forearm'

    def tool(name, *boxes, sub='', at=(0, 7, 0), parent=None, turn=(0, 0, 0)):
        bone(side + '_' + name + sub, at, *boxes, parent=parent or fore, turn=turn)

    tool('claw', (-3, 0, -3, 6, 2, 6, 'dark'))
    for i, (x, z, rx, rz) in enumerate(((-2, -2.5, -16, 8), (2, -2.5, -16, -8), (0, 2.5, 18, 0))):
        tool('claw', (-1, 0, -0.5, 2, 5, 1, 'steel'), sub='_%d' % i, at=(x, 2, z), parent=side + '_claw', turn=(rx, 0, rz))
    tool('iron_fist', (-4, 0, -4, 8, 8, 8, 'fist'), (-4.5, 6, -4.5, 9, 3, 9, 'fist_band'), *[(-4 + i * 3, 9, -4, 2, 1, 8, 'steel') for i in range(3)])
    tool('saw', (-2, 0, -2, 4, 5, 4, 'dark'), (-1.5, 4, -1.5, 3, 3, 3, 'brass'), (1, 1, -5, 1, 5, 10, 'red_plate'))
    tool('saw', (-0.5, -5, -5, 1, 10, 10, 'saw'), sub='_wheel', at=(0, 8, 0), parent=side + '_saw')
    tool('saw', (-0.45, -5, -5, 1, 10, 10, 'saw'), sub='_wheel_b', at=(0, 0, 0), parent=side + '_saw_wheel', turn=(45, 0, 0))
    tool('drill', (-3.5, 0, -3.5, 7, 3, 7, 'fist_band'))
    tool('drill', (-3, 0, -3, 6, 3, 6, 'thread'), (-2, 3, -2, 4, 3, 4, 'thread'), (-1.5, 6, -1.5, 3, 2, 3, 'thread'), (-0.5, 8, -0.5, 1, 3, 1, 'steel'),
         sub='_bit', at=(0, 3, 0), parent=side + '_drill')
    tool('harvester', (-1, 0, -1, 2, 6, 2, 'piston'), (-6, 1, -1, 12, 2, 2, 'dark'), (-6, 2, -1, 1, 5, 2, 'dark'), (5, 2, -1, 1, 5, 2, 'dark'))
    tool('harvester', (-5, -1.5, -1.5, 10, 3, 3, 'wood'), (-5, -4, -0.5, 10, 8, 1, 'blade_flat'), (-5, -0.5, -4, 10, 1, 8, 'blade_flat'),
         sub='_reel', at=(0, 7, 0), parent=side + '_harvester')
    tool('steam_cannon', (-2.5, 0, -2.5, 5, 9, 5, 'cannon'), (-3.5, 8, -3.5, 7, 3, 7, 'fist_band'), (-2, 11.05, -2, 4, 0, 4, 'bore'),
         (-1, 1, -4.5, 2, 3, 2, 'gauge_tiny'), (-3, 2, -3, 6, 1, 6, 'brass'))
    tool('steam_jet', (-1.5, 0, -1.5, 3, 7, 3, 'pipe'), (-2.5, 7, -2.5, 5, 2, 5, 'brass'), (-2, 9.05, -2, 4, 0, 4, 'bore'), (-4, 0, -1.5, 2, 6, 3, 'red_plate'),
         (2, 0, -1.5, 2, 6, 3, 'red_plate'))
    tool('mortar', (-3.5, 0, -3.5, 7, 3, 7, 'fist_band'), (-3, 3, -3, 6, 6, 6, 'cannon'), (-4, 8, -4, 8, 3, 8, 'brass'), (-2.5, 11.05, -2.5, 5, 0, 5, 'bore'),
         (-1, 2, -5.5, 2, 4, 2, 'gauge_tiny'))
    tool('borer', (-4.5, 0, -4.5, 9, 3, 9, 'fist_band'))
    tool('borer', (-5, 0, -5, 10, 4, 10, 'thread'), (-4, 4, -4, 8, 3, 8, 'thread'), (-2.5, 7, -2.5, 5, 3, 5, 'thread'), (-1, 10, -1, 2, 2, 2, 'steel'),
         sub='_bit', at=(0, 3, 0), parent=side + '_borer')
    # Longer to the outside, so that it clears the barrel.
    x = -10 if side == 'right' else -4
    tool('tower_shield', (-2, 0, -2, 4, 5, 4, 'dark'), (x, 5, -10, 14, 2, 20, 'armour'), (x - 0.5, 4.5, -10.5, 15, 3, 2, 'brass'), (x - 0.5, 4.5, 8.5, 15, 3, 2, 'brass'),
         (x + 5, 7, -3, 4, 2, 6, 'brass'))


def plating(name, metal):
    spiked = metal == 'armour_dark'
    bone(name, (0, 0, 0), (-9, -10, -8, 3, 8, 2, metal), (6, -10, -8, 3, 8, 2, metal), (-6, -3, -9, 12, 4, 2, metal),
         (-10, -12, -5, 2, 11, 10, metal), (8, -12, -5, 2, 11, 10, metal), parent='body')
    for side, sign in (('right', -1), ('left', 1)):
        bone(side + '_' + name, (0, -4, 0), (-3.5, -1, -4, 7, 3, 8, metal), (sign * 3 - 1, 1, -4, 2, 4, 8, metal), parent=side + '_arm')
        bone(side + '_' + name + '_shin', (0, 0, -3), (-3, -2, -1, 6, 7, 1, metal), parent=side + '_shin')
        if spiked:
            for i, (z, tilt) in enumerate(((-2.5, 14), (2.5, -14))):
                bone('%s_%s_spike_%d' % (side, name, i), (sign, -1, z), (-0.5, -5, -0.5, 1, 5, 1, 'steel'), (-1, -2, -1, 2, 2, 2, 'steel'),
                     parent=side + '_' + name, turn=(tilt, 0, sign * 22))
    if spiked:
        for i, x in enumerate((-4, 0, 4)):
            bone('%s_front_%d' % (name, i), (x, -1, -9), (-0.5, -0.5, -4, 1, 1, 4, 'steel'), (-1, -1, -1.5, 2, 2, 2, 'steel'), parent=name, turn=(-8, 0, 0))
    if metal == 'armour_brass':  # The mouths its steam comes out of.
        for i, x in enumerate((-4, 0, 4)):
            bone('%s_front_%d' % (name, i), (x, -1, -9), (-1, -1, -2, 2, 2, 2, 'pipe'), parent=name, turn=(-8, 0, 0))


# =====================================================================================================================
# Painting by material.

WOOD = (118, 82, 48)
COMMON = dict(coal=(38, 36, 40), glass=(214, 224, 200), red=(150, 46, 34), canvas=(196, 176, 132), steel=(176, 182, 190), leather=(98, 62, 36),
              brass=(196, 148, 62), dark=(62, 58, 60))
CHASSIS = {
    # plates: metals the plates are cut from; pipe; rust: how much of it is eaten; tidy: straight, matching plates
    'scrap': dict(plates=[(134, 126, 118), (132, 92, 64), (108, 106, 108), (150, 112, 78), (98, 98, 88)], pipe=(140, 94, 64), rust=0.26, wood=(104, 76, 50)),
    'copper': dict(plates=[(190, 112, 70), (178, 100, 60), (200, 124, 80)], pipe=(206, 130, 82), rust=0.08, verdigris=0.12, wood=(120, 80, 46)),
    'iron': dict(plates=[(168, 168, 170), (156, 157, 161), (180, 180, 182)], pipe=(176, 112, 66), rust=0.05, wood=(110, 72, 42)),
    'steel': dict(plates=[(78, 84, 98), (70, 75, 88), (88, 94, 108)], pipe=(188, 142, 60), rust=0.0, wood=(72, 46, 34)),
}
RUST = (124, 72, 42)
VERDIGRIS = (92, 158, 134)


def mul(c, f):
    return tuple(max(0, min(255, int(round(v * f)))) for v in c[:3])


def blend(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def blotches(w, h, share, rng):
    """Cells eaten by rust: a few seeds that spread."""
    cells = set()
    while share > 0 and len(cells) < share * w * h * rng.uniform(0.5, 1.3):
        x, y = rng.randrange(w), rng.randrange(h)
        for _ in range(rng.randint(2, 7)):
            cells.add((x, y))
            x, y = max(0, min(w - 1, x + rng.choice((-1, 0, 1)))), max(0, min(h - 1, y + rng.choice((0, 1, 1))))
        if len(cells) >= w * h:
            break
    return cells


def plate(put, w, h, base, rng, p, rivets=True):
    rust = blotches(w, h, p['rust'], rng)
    green = blotches(w, h, p.get('verdigris', 0), rng)
    seam = rng.randrange(3, w - 3) if w >= 12 and p['rust'] > 0.2 else None
    other = rng.choice(p['plates'])
    for y in range(h):
        for x in range(w):
            c = other if seam is not None and x > seam else base
            f = 1.08 - 0.16 * y / max(1, h - 1) + rng.uniform(-0.035, 0.035)
            if w > 2 and h > 2:
                if y == 0 or x == 0:
                    f *= 1.14
                if y == h - 1 or x == w - 1 or x == seam:
                    f *= 0.72
            if (x, y) in rust:
                c, f = blend(c, RUST, rng.uniform(0.6, 0.95)), f * rng.uniform(0.8, 1.0)
            elif (x, y) in green:
                c = blend(c, VERDIGRIS, rng.uniform(0.4, 0.8))
            put(x, y, mul(c, f))
    if rivets and w >= 5 and h >= 4:
        for x in ([1, w - 2] if w < 11 else [1, w // 2, w - 2]):
            for y in (1, h - 2):
                put(x, y, mul(base, 1.36))
                if y + 1 < h:
                    put(x, y + 1, mul(base, 0.6))


def staves(put, w, h, rng, wood):
    tone = 1.0
    for x in range(w):
        if x % 3 == 0:
            tone = rng.uniform(0.86, 1.1)
        for y in range(h):
            put(x, y, mul(wood, tone * (0.68 if x % 3 == 2 else 1) * (1 + rng.uniform(-0.06, 0.06)) * (1.06 - 0.14 * y / h)))


def tube(put, w, h, base, rng, p, along='y', bands=True):
    """A pipe seen from the side: light in the middle, dark at the edges, a joint every few pixels."""
    n, m = (w, h) if along == 'y' else (h, w)
    for i in range(n):
        round_ = 0.7 + 0.5 * math.sin(math.pi * (i + 0.65) / (n + 0.3))
        for j in range(m):
            f = round_ * rng.uniform(0.96, 1.04) * (0.78 if bands and j % 5 == 4 else 1.12 if bands and j % 5 == 0 and j else 1)
            c = blend(base, RUST, 0.7) if rng.random() < p['rust'] * 0.5 else base
            put(*((i, j) if along == 'y' else (j, i)), mul(c, f))


def paint_face(part, name, w, h, put, glow, rng, p):
    """One face of a box of {part}, {put}(x, y, colour) in its own pixels; {glow} paints what shines."""
    metals = p['plates']
    vertical = name not in ('top', 'bottom')
    if part in ('staves', 'staves_side', 'basket', 'wood', 'chest', 'chest_lid', 'floor', 'float'):
        wood = p['wood'] if part not in ('chest', 'chest_lid') else (134, 94, 52)
        staves(put, w, h, rng, wood)
        if part in ('chest', 'chest_lid', 'basket') and vertical:
            for x in range(w):
                for y in ((0, h - 1) if part != 'basket' else (0, 3)):
                    put(x, y, mul(COMMON['dark'], 1.15 if y == 0 else 0.9))
            for y in range(h):
                for x in (0, w - 1):
                    put(x, y, mul(COMMON['dark'], 1.0))
    elif part in ('rim', 'rim_side', 'hoop', 'cuff', 'fist_band'):
        plate(put, w, h, mul(metals[0], 0.86), rng, p, rivets=False)
        if w > 6 and vertical:
            for x in range(1, w, 4):
                put(x, h // 2, mul(metals[0], 1.4))
    elif part in ('brass', 'gear'):
        plate(put, w, h, COMMON['brass'], rng, dict(p, rust=p['rust'] * 0.3, plates=[COMMON['brass']]), rivets=False)
    elif part in ('red', 'red_plate'):
        plate(put, w, h, COMMON['red'], rng, dict(p, plates=[COMMON['red']]), rivets=part == 'red_plate')
    elif part in ('dark', 'joint', 'hip', 'bore'):
        base = COMMON['dark'] if part != 'bore' else (24, 22, 24)
        plate(put, w, h, base, rng, dict(p, rust=p['rust'] * 0.6, plates=[base]), rivets=part == 'joint')
    elif part in ('steel', 'blade_flat', 'piston', 'piston_z'):
        plate(put, w, h, COMMON['steel'], rng, dict(p, rust=p['rust'] * 0.4, plates=[COMMON['steel']]), rivets=False)
    elif part in ('pipe', 'pipe_b', 'pipe_arm', 'cannon'):
        base = p['pipe'] if part != 'pipe_b' else blend(p['pipe'], metals[0], 0.55)
        base = metals[-1] if part == 'cannon' else base
        tube(put, w, h, base, rng, p) if vertical else plate(put, w, h, mul(base, 0.75), rng, p, False)
    elif part == 'pipe_x':
        tube(put, w, h, p['pipe'], rng, p, along='x')
    elif part == 'coil':
        for x in range(w):
            for y in range(h):
                put(x, y, mul(COMMON['steel'], 1.15 if (x + y) % 3 else 0.7) if vertical else mul(COMMON['steel'], 0.6))
    elif part == 'coal':
        for x in range(w):
            for y in range(h):
                put(x, y, mul(COMMON['coal'], rng.choice((0.6, 0.9, 1.2, 1.7))))
    elif part == 'saw':
        for x in range(w):
            for y in range(h):
                if w < 5 or h < 5:
                    put(x, y, mul(COMMON['steel'], 0.9))
                    continue
                r = math.hypot(x - (w - 1) / 2, y - (h - 1) / 2)
                if r > w / 2 + 0.6:
                    continue
                put(x, y, mul(COMMON['brass'], 1) if r < 1.6 else mul(COMMON['steel'], 1.18 if r > w / 2 - 1.2 else 0.86 + 0.05 * ((x + y) % 2)))
    elif part == 'thread':
        for x in range(w):
            for y in range(h):
                put(x, y, mul(COMMON['steel'], (1.2, 0.95, 0.62)[(x + y) % 3]))
    elif part in ('gauge', 'gauge_small', 'gauge_tiny'):
        plate(put, w, h, COMMON['brass'], rng, dict(p, rust=0, plates=[COMMON['brass']]), rivets=False)
        if name == 'front' and w > 2:
            for x in range(1, w - 1) if w > 3 else (1,):
                for y in range(1, h - 1) if h > 3 else (1,):
                    put(x, y, COMMON['glass'])
                    glow(x, y, (255, 226, 150))
            put(w // 2, h // 2, (30, 24, 24))
            glow(w // 2, h // 2, None)
    elif part == 'furnace':
        plate(put, w, h, COMMON['dark'], rng, dict(p, plates=[COMMON['dark']]), rivets=False)
        if name == 'front':
            for x in range(1, w - 1):
                for y in range(1, h - 1):
                    if x % 2:
                        put(x, y, (40, 20, 14))
                        glow(x, y, rng.choice(((255, 150, 40), (255, 190, 70), (240, 104, 24))))
    elif part == 'lamp':
        for x in range(w):
            for y in range(h):
                edge = x in (0, w - 1) or y in (0, h - 1)
                put(x, y, mul(COMMON['brass'], 0.9) if edge else (255, 236, 170))
                if not edge:
                    glow(x, y, (255, 236, 170))
    elif part in ('armour', 'armour_dark', 'armour_brass'):
        base = {'armour': (190, 192, 196), 'armour_dark': (74, 70, 74), 'armour_brass': (164, 112, 62)}[part]
        plate(put, w, h, base, rng, dict(p, rust=min(p['rust'], 0.08), plates=[base], verdigris=0))
    else:  # shoulder, limb, shin, foot, patch, boiler, fist: cut from any of the metals at hand
        tone = random.Random(zlib.crc32(part.encode())).randrange(1000)
        plate(put, w, h, metals[tone % len(metals)], rng, p)


SPECIALTIES = {'artillery': (200, 68, 46), 'excavation': (232, 176, 44), 'bulwark': (76, 120, 184), 'invention': (88, 168, 76)}


def coat(model, specialty):
    """The paint that tells the specialty of its engineer, to put over any chassis: shoulders, hoop, cuffs and feet, chipped as everything else."""
    color, dark = SPECIALTIES[specialty], (44, 38, 40)
    img = Image.new('RGBA', (rm.TW, model.th))
    done = set()
    for each in model.bones:
        for box in each.boxes:
            if (box.u, box.v) in done or box.part not in ('shoulder', 'shoulder_b', 'hoop', 'cuff', 'foot'):
                continue
            done.add((box.u, box.v))
            for name, u, v, w, h in rm.faces_of(box):
                rng = random.Random(zlib.crc32(('coat %s %s %d %d' % (box.part, name, w, h)).encode()))
                for x in range(w):
                    for y in range(h):
                        side, edge = name not in ('top', 'bottom'), x in (0, w - 1) or y in (0, h - 1)
                        if name == 'bottom' or box.part == 'foot' and side and y > 0 or box.part in ('hoop', 'cuff') and not side or edge and rng.random() < 0.3 or rng.random() < 0.05:
                            continue
                        c = mul(color, rng.uniform(0.92, 1.04) * (1.12 if y == 0 else 0.86 if y == h - 1 else 1))
                        # Each has a pattern too, for whoever cannot tell the colours apart.
                        if box.part.startswith('shoulder') and side:
                            if specialty == 'excavation' and (x + y) % 4 < 2:
                                c = dark
                            elif specialty == 'artillery' and x in (2, 3):
                                c = (236, 226, 204)
                            elif specialty == 'bulwark' and y in (2, 3):
                                c = (222, 226, 232)
                            elif specialty == 'invention' and (x // 2 + y // 2) % 2:
                                c = mul(color, 0.62)
                        img.putpixel((u + x, v + y), tuple(min(255, int(i)) for i in c) + (255,))
    return img


def paint(model, chassis):
    img = Image.new('RGBA', (rm.TW, model.th))
    shine = Image.new('RGBA', (rm.TW, model.th))
    px, gx = img.load(), shine.load()
    done = set()
    for each in model.bones:
        for box in each.boxes:
            if (box.u, box.v) in done:
                continue
            done.add((box.u, box.v))
            for name, u, v, w, h in rm.faces_of(box):
                rng = random.Random(zlib.crc32(('%s %s %d %d' % (box.part, name, w, h)).encode()))

                def put(x, y, c):
                    px[u + x, v + y] = tuple(int(i) for i in c) + (255,)

                def glow(x, y, c):
                    gx[u + x, v + y] = (0, 0, 0, 0) if c is None else tuple(c) + (255,)

                if w and h:
                    paint_face(box.part, name, w, h, put, glow, rng, CHASSIS[chassis])
    return img, shine


# =====================================================================================================================


class Robot:
    key, th, paint = 'steam_robot', 256, {}

    def __init__(self):
        self.bones = bones

    def hidden(self, shown):
        """Bones not drawn when only the modules in {shown} are fitted (tools as (side, name))."""
        out = set()
        by = {b.name: b for b in self.bones}

        def under(b, root):
            return b.name == root or b.parent and under(by[b.parent], root)

        for side in ('right', 'left'):
            for tool in ARM_TOOLS:
                if (side, tool) not in shown:
                    out |= {b.name for b in self.bones if under(b, side + '_' + tool)}
        for other in OTHERS:
            if other not in shown:
                out |= {b.name for b in self.bones if any(under(b, r) for r in roots(other))}
        return out


def roots(module):
    names = {b.name for b in bones}
    return [n for n in (module, 'right_' + module, 'left_' + module, 'right_%s_shin' % module, 'left_%s_shin' % module) if n in names]


def render(model, skin, yaw, hidden, scale=7, pitch=17, wide=46, tall=52, turned=None):
    """Like the renderer of the races, with a wider frame and the bones in {turned} given other angles."""
    kept = [(b, b.rotation) for b in model.bones]
    frame = rm.Image.new('RGBA', (wide * scale, tall * scale), rm.BACKGROUND)
    out, depth, tex = frame.load(), {}, skin.load()
    for b in model.bones:
        if turned and b.name in turned:
            b.rotation = deg(*turned[b.name])
    links = rm.chains(model.bones)
    for b in model.bones:
        if b.name in hidden:
            continue
        for box in b.boxes:
            uvs = {n: (u, v, w, h) for n, u, v, w, h in rm.faces_of(box)}
            for name, *corners in rm.face_corners(box):
                O, A, B = (rm.rot(rm.rot(rm.to_model(c, links[b.name]), 0, math.radians(yaw), 0), math.radians(pitch), 0, 0) for c in corners)
                u0, v0, w, h = uvs[name]
                if not w or not h:
                    continue
                ex, ey = [A[i] - O[i] for i in range(3)], [B[i] - O[i] for i in range(3)]
                n = (ex[1] * ey[2] - ex[2] * ey[1], ex[2] * ey[0] - ex[0] * ey[2], ex[0] * ey[1] - ex[1] * ey[0])
                length = math.sqrt(sum(c * c for c in n)) or 1
                bright = 0.74 + 0.34 * max(0, (n[0] * 0.35 + n[1] * 0.75 + n[2] * 0.55) / length)
                ox, oy = wide * scale / 2 + O[0] * scale, (tall - 5) * scale - (24 - O[1]) * scale
                ax, ay, bx, by = ex[0] * scale, ex[1] * scale, ey[0] * scale, ey[1] * scale
                det = ax * by - ay * bx
                if abs(det) < 1e-6:
                    continue
                xs, ys = (ox, ox + ax, ox + bx, ox + ax + bx), (oy, oy + ay, oy + by, oy + ay + by)
                for y in range(max(0, int(min(ys))), min(tall * scale, int(max(ys)) + 1)):
                    for x in range(max(0, int(min(xs))), min(wide * scale, int(max(xs)) + 1)):
                        qx, qy = x + 0.5 - ox, y + 0.5 - oy
                        s, t = (qx * by - qy * bx) / det, (ax * qy - ay * qx) / det
                        if not (0 <= s < 1 and 0 <= t < 1):
                            continue
                        z = O[2] + s * ex[2] + t * ey[2]
                        if z >= depth.get((x, y), 1e9):
                            continue
                        c = tex[u0 + min(w - 1, int(s * w)), v0 + min(h - 1, int(t * h))]
                        if c[3] >= 128:
                            depth[x, y] = z
                            out[x, y] = tuple(int(v * bright) for v in c[:3]) + (255,)
    for b, rotation in kept:
        b.rotation = rotation
    return frame


def java(model):
    lines = ['package rpg.medievalrpg.client.model;', '',
             'import net.minecraft.client.model.geom.PartPose;', 'import net.minecraft.client.model.geom.builders.CubeDeformation;',
             'import net.minecraft.client.model.geom.builders.CubeListBuilder;', 'import net.minecraft.client.model.geom.builders.LayerDefinition;',
             'import net.minecraft.client.model.geom.builders.MeshDefinition;', '',
             '/** Generated by tools/robot_art.py from the same boxes as art/blockbench/steam_robot.bbmodel: do not edit by hand. */',
             'final class SteamRobotLayer {', '    private SteamRobotLayer() {}', '', '    static LayerDefinition create() {',
             '        var mesh = new MeshDefinition();', '        var root = mesh.getRoot();']
    for b in model.bones:
        if b.name == 'head':
            continue
        cubes = 'CubeListBuilder.create()'
        for box in b.boxes:
            grow = 'CubeDeformation.NONE' if not box.inflate else 'new CubeDeformation(%s)' % rm.jnum(box.inflate)
            cubes += '\n                .texOffs(%d, %d).addBox(%s, %s)' % (box.u, box.v, ', '.join(rm.jnum(v) for v in (box.x, box.y, box.z, box.w, box.h, box.d)), grow)
        parent = any(c.parent == b.name for c in model.bones)
        lines.append('        %s%s.addOrReplaceChild("%s", %s,\n                PartPose.offsetAndRotation(%s));' % (
            'var %s = ' % b.name if parent else '', b.parent or 'root', b.name, cubes, ', '.join(rm.jnum(v) for v in b.pivot + b.rotation)))
    lines += ['        return LayerDefinition.create(mesh, %d, %d);' % (rm.TW, model.th), '    }', '}', '']
    with open(JAVA, 'w') as f:
        f.write('\n'.join(lines))


# Items ----------------------------------------------------------------------------------------------------------------

INKS = {'k': (34, 26, 24), 'd': (74, 66, 66), 'm': (120, 112, 108), 'l': (168, 162, 158), 'w': (216, 214, 212), 'r': (124, 70, 40), 'o': (166, 100, 56),
        'c': (204, 130, 84), 'b': (112, 78, 34), 'g': (190, 142, 58), 'y': (238, 200, 104), 'B': (96, 64, 38), 'n': (134, 92, 54), 'R': (150, 46, 34),
        's': (110, 118, 128), 'S': (190, 198, 208), 'e': (255, 160, 50)}
ITEMS = {
    'scrap': ("................", "................", "......kkk.......", ".....kolok......", "....korrmlk.kk..", "...kklrdmmkkSwk.", "..kwwkkddkkSssk.",
              "..kmlwlkkorksk..", ".kkdmmlkoccrkkk.", "kccrkddkrooclwwk", "kroockkrkkrrkmmk", ".kkrrkmlwwkkdmdk", "..kklkdmmlwkkdk.", "...kdmkkddmk.kk.",
              "....kkk..kkk....", "................"),
    'gear': ("................", "......kkk.......", "..kk.kgyk.kk....", ".kgykkgykkgyk...", ".kbggggyyggyk...", "..kggggggggk....", ".kkggbkkbggkkk..",
             "kgyggk..kgygyyk.", "kbgggk..kgggggk.", ".kkggbkkbggkkk..", "..kggggggggk....", ".kgggbggggggk...", ".kbbkkbgkkbgk...", "..kk.kbbk.kk....",
             "......kkk.......", "................"),
    'boiler': ("......kkkk......", ".....kRRRRk.....", "......kggk......", "...kkkkggkkkk...", "..kclccoooorrk..", ".kyyygggggggbbk.", ".kclccooooorrk..",
               ".kclcckkkkorrk..", ".kclckyywbkrrk..", ".kclckywkbkrrk..", ".kclcckbbkorrk..", ".kclccokkoorrk..", ".kyyygggggggbbk.", "..kclccoooorrk..",
               "...kkkkkkkkkk...", "................"),
    'wrench': ("..........kk....", ".........kSk....", "........kSsk..k.", "........kSsk.kSk", "........kSsskSsk", ".........kSSSssk", "........kSSssskk",
               ".......kSSskkk..", "......kSSsk.....", ".....kSSsk......", "....kRRsk.......", "...kRRRk........", "..kRRRk.........", ".kRRRk..........",
               ".kRRk...........", "..kk............"),
    'iron_fist': ("................", "...kkk.kkk.kk...", "..kwwlkwwlkwlk..", "..kwlmkwlmklmk..", "..kwlmkwlmklmkk.", "..klmdklmdkmdklk", ".kkkkkkkkkkkkwlk", ".kwlllllllmmklmk",
                  ".klykmmmmkymkmdk", ".klmmmmmmmmdkdk.", ".klmmrrmmmmdkk..", ".klykrommkydk...", "..kkddddddkk....", "...kcoooork.....", "...kyggggbk.....", "....kkkkkk......"),
    'spring_legs': (".kkkkk...kkkkk..", ".kyggk...kyggk..", ".kkkkk...kkkkk..", ".kSSsk...kSSsk..", "..kkk.....kkk...", ".kSSsk...kSSsk..", "..kkk.....kkk...", ".kSSsk...kSSsk..",
                    "..kkk.....kkk...", ".kSSsk...kSSsk..", ".kkkkkk..kkkkkk.", "kllmmmdkkllmmmdk", "klmmmddkklmmmddk", "kkkkkkkkkkkkkkkk", "................", "................"),
    'harvester': ("......kkk.......", ".....koork......", ".....kcork......", ".....kcork......", "..kkkkkkkkkkkk..", "..kddmmmmmmddk..", "..kdkkkkkkkkdk..", "..kdkSwSwSwkdk..",
                  "..kdksSsSsSkdk..", ".kkykBnnnnBkykk.", ".kykknBBBBnkkyk.", ".kkykBnnnnBkykk.", "..kdkSsSsSskdk..", "..kkkwSwSwSkkk..", ".....k.k.k.k....", "................"),
}
# How far each module drawn from its boxes is turned, to show the side that says most of it.
SHOWN = {'saw': -62, 'drill': 30, 'steam_cannon': 35, 'steam_jet': 30,
         'iron_plating': 28, 'spiked_plating': 28, 'large_boiler': 205, 'economizer': 200,
         'stride_legs': 75, 'floats': 40, 'cargo_chest': 205, 'headlamp': 25, 'repair_arm': 60,
         'mortar': 35, 'borer': 30, 'tower_shield': 35, 'reactive_plating': 28, 'shoulder_gun': 55, 'prospector': 20, 'clockwork_pilot': 205,
         'robot_frame': 28, 'robot_arm': 50, 'robot_leg': 50}
# The pieces the robot is put together from: their first bone.
PIECES = {'robot_frame': 'body', 'robot_arm': 'right_arm', 'robot_leg': 'right_leg'}


def picture(model, skin, module):
    """A module as an item: its own boxes drawn at the size of an item, with a dark edge."""
    yaw = SHOWN[module]
    names = [n for n in roots(module) if not n.startswith('left_')] if module in ARM_TOOLS or module.endswith('legs') or module == 'floats' else roots(module)
    if module.endswith('_plating'):
        names = [module]
    if module in PIECES:
        names = [PIECES[module]]
    by = {b.name: b for b in model.bones}

    def of(b):
        return b.name in names or bool(b.parent) and of(by[b.parent])

    hidden = {b.name for b in model.bones if not of(b)}
    if module in PIECES:  # Without modules, and the frame without its boiler either.
        hidden |= model.hidden({('right', 'claw')})
        if module == 'robot_frame':
            hidden |= {b.name for b in model.bones if boiler(b, by)}
    turned = {'right_forearm': (150 if module != 'saw' else 128, 0, 0), 'right_arm': (0, 0, 32 if module != 'saw' else 0)} if module in ARM_TOOLS else {}
    if module == 'tower_shield':  # Held up, or only its edge would be seen.
        turned = {'right_forearm': (-90, 0, 0), 'right_arm': (0, 0, 0)}
    big = render(model, skin, yaw, hidden, scale=8, pitch=20, wide=80, tall=80, turned=turned)
    pixels = big.load()
    drawn = [(x, y) for x in range(big.size[0]) for y in range(big.size[1]) if pixels[x, y] != rm.BACKGROUND]
    x0, x1 = min(x for x, _ in drawn), max(x for x, _ in drawn)
    y0, y1 = min(y for _, y in drawn), max(y for _, y in drawn)
    step = max(x1 - x0 + 1, y1 - y0 + 1) / 14
    icon = Image.new('RGBA', (16, 16))
    ox, oy = (16 - (x1 - x0 + 1) / step) / 2, (16 - (y1 - y0 + 1) / step) / 2
    for i in range(16):
        for j in range(16):
            cell = []
            for a in range(4):
                for b in range(4):
                    x, y = int(x0 + (i - ox + (a + 0.5) / 4) * step), int(y0 + (j - oy + (b + 0.5) / 4) * step)
                    if x0 <= x <= x1 and y0 <= y <= y1 and pixels[x, y] != rm.BACKGROUND:
                        cell.append(pixels[x, y])
            if len(cell) >= 7:
                cell.sort(key=sum)
                c = cell[len(cell) // 2]
                icon.putpixel((i, j), mul(blend(c, (128, 122, 118), -0.12), 1.08) + (255,))
    edged = icon.copy()
    for i in range(16):
        for j in range(16):
            if icon.getpixel((i, j))[3] == 0 and any(0 <= i + a < 16 and 0 <= j + b < 16 and icon.getpixel((i + a, j + b))[3] for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                edged.putpixel((i, j), INKS['k'] + (255,))
    return edged


def boiler(bone, by):
    return bone.name == 'boiler' or bool(bone.parent) and boiler(by[bone.parent], by)


def item(name, image):
    image.save(os.path.join(ASSETS, 'textures/item', name + '.png'))
    parent = 'minecraft:item/handheld' if name == 'wrench' else 'minecraft:item/generated'
    with open(os.path.join(ASSETS, 'models/item', name + '.json'), 'w') as f:
        json.dump({'parent': parent, 'textures': {'layer0': 'medievalrpg:item/' + name}}, f, indent=2)
        f.write('\n')


def items(model, skins):
    made = {}
    for name, rows in ITEMS.items():
        made[name] = Image.new('RGBA', (16, 16))
        for y, row in enumerate(rows):
            assert len(row) == 16 and len(rows) == 16, (name, y, len(row))
            for x, ink in enumerate(row):
                if ink != '.':
                    made[name].putpixel((x, y), INKS[ink] + (255,))
    for module in SHOWN:
        made[module] = picture(model, skins['copper' if module in PIECES else 'iron' if 'plating' not in module else 'steel'], module)
    for name, image in made.items():
        item(name, image)
    page = Image.new('RGBA', (7 * 72, -(-len(made) // 7) * 72), (139, 139, 139, 255))
    for i, image in enumerate(made.values()):
        big = image.resize((64, 64), Image.NEAREST)
        page.paste(big, (i % 7 * 72 + 4, i // 7 * 72 + 4), big)
    page.save(os.path.join(rm.ART, 'previews', 'steam_robot_items.png'))


GEAR_ICON = ("...kkk...", ".kkgygkk.", ".kgyyygk.", "kgykkkygk", "kyykwkyyk", "kgykkkygk", ".kgyyygk.", ".kkgygkk.", "...kkk...")
STEAM_ICON = ("..kkkkk..", ".kwwwwwk.", "kwwkwkwwk", "kwwwwkwwk", "kwkwkwkwk", "kwwwRwwwk", ".kwRwwwk.", "..kkkkk..", "...kgk...")


def gauges():
    """The bar of the pressure, from the one of the health with other colours, and two icons for the bars of the robot."""
    sprites = os.path.join(ASSETS, 'textures/gui/sprites')
    bar = Image.open(os.path.join(sprites, 'bar_health.png')).convert('RGBA')
    for x in range(bar.size[0]):
        for y in range(bar.size[1]):
            r, g, b, a = bar.getpixel((x, y))
            tone = max(r, g, b) / 255
            bar.putpixel((x, y), mul((214, 196, 168), 0.25 + tone) + (a,))
    bar.save(os.path.join(sprites, 'bar_steam.png'))
    with open(os.path.join(sprites, 'bar_health.png.mcmeta')) as f, open(os.path.join(sprites, 'bar_steam.png.mcmeta'), 'w') as g:
        g.write(f.read())
    for name, rows in (('robot', GEAR_ICON), ('steam', STEAM_ICON)):
        icon = Image.new('RGBA', (9, 9))
        for y, row in enumerate(rows):
            for x, ink in enumerate(row):
                if ink != '.':
                    icon.putpixel((x, y), INKS[ink] + (255,))
        icon.save(os.path.join(sprites, 'icon', name + '.png'))


def main():
    build()
    model = Robot()
    model.paint = {box.part: None for b in bones for box in b.boxes}
    rm.pack(model)
    os.makedirs(OUT, exist_ok=True)
    skins = {}
    for chassis in CHASSIS:
        skins[chassis], shine = paint(model, chassis)
        skins[chassis].save(os.path.join(OUT, chassis + '.png'))
        shine.save(os.path.join(OUT, 'glow.png'))
    coats = {name: coat(model, name) for name in SPECIALTIES}
    for name, image in coats.items():
        image.save(os.path.join(OUT, name + '.png'))
    java(model)
    items(model, skins)
    gauges()
    bare = {('right', 'claw'), ('left', 'claw')}
    with open(os.path.join(rm.ART, 'steam_robot.bbmodel'), 'w') as f:
        json.dump(rm.bbmodel(model, list(skins.values()), bare), f, indent=1)
    rows = [[render(model, skin, yaw, model.hidden(bare)) for skin in skins.values()] for yaw in (28, 205)]
    pairs = [('iron_fist', 'saw', 'iron_plating', 'spring_legs', 'headlamp'), ('drill', 'harvester', 'spiked_plating', 'stride_legs', 'cargo_chest'),
             ('steam_cannon', 'steam_jet', 'large_boiler', 'floats', 'repair_arm'), ('iron_fist', 'steam_cannon', 'economizer', 'spring_legs', 'cargo_chest')]
    for yaw in (28, 205):
        rows.append([render(model, skins[c], yaw, model.hidden({('right', p[0]), ('left', p[1]), *p[2:]})) for c, p in zip(CHASSIS, pairs)])
    for yaw in (28, 205):
        rows.append([render(model, Image.alpha_composite(skin, image), yaw, model.hidden(bare)) for skin, image in zip(skins.values(), coats.values())])
    # Each with what only its specialty can use.
    own = (('mortar', 'steam_cannon', 'shoulder_gun'), ('borer', 'drill', 'prospector'), ('iron_fist', 'tower_shield', 'reactive_plating'), ('iron_fist', 'steam_jet', 'clockwork_pilot'))
    for yaw in (28, 205):
        rows.append([render(model, Image.alpha_composite(skin, image), yaw, model.hidden({('right', p[0]), ('left', p[1]), p[2]}))
                     for skin, image, p in zip(skins.values(), coats.values(), own)])
    rm.sheet(rows).save(os.path.join(rm.ART, 'previews', 'steam_robot.png'))


if __name__ == '__main__':
    main()
