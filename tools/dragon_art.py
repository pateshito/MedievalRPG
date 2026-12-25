"""The four dragons: body, three coats, saddle, armour and glow of each one, the icons of their breath, their scales and their eggs.

They are drawn with the pieces of mount_art.py, and the game reads them the same way: the wild ones are the same body, larger.

Run from the project root: python3 tools/dragon_art.py [kind ...] [--preview] [--check]
"""
import json, math, os, sys
from PIL import Image

import brush, mount_art as art
from mount_art import Mount, cells, cloud, dice, horny, ivory, lava, mix, scales, shade, skin

KINDS = ('fire_dragon', 'ice_dragon', 'venom_dragon', 'storm_dragon')
ASSETS = art.ASSETS

art.STYLES.update({
    'fire_dragon': dict(cloth=(66, 30, 34), second=(238, 168, 60), trim=(238, 168, 60), leather=(92, 50, 38), metal=(226, 172, 74), emblem='...o... ..oo... ..ooo.. .ooxoo. .oxxxo. ..oxo..'),
    'ice_dragon': dict(cloth=(44, 78, 140), second=(226, 240, 250), trim=(190, 214, 232), leather=(82, 90, 122), metal=(198, 212, 226), emblem='...o... .o.o.o. ..ooo.. ooooooo ..ooo.. .o.o.o. ...o...'),
    'venom_dragon': dict(cloth=(92, 50, 104), second=(196, 214, 70), trim=(150, 124, 78), leather=(86, 70, 48), metal=(146, 138, 82), emblem='...o... ...o... ..ooo.. .ooooo. .oxoxo. ..ooo..'),
    'storm_dragon': dict(cloth=(38, 44, 74), second=(248, 222, 96), trim=(118, 200, 236), leather=(60, 56, 78), metal=(210, 146, 92), emblem='...ooo. ..ooo.. .ooooo. ...oo.. ..oo... ..o....'),
})
art.MOTIFS.update({
    'fire_dragon': '...#... ..##... ..###.. .##.##. .#...#. ..###..', 'ice_dragon': '...#... .#.#.#. ..###.. ####### ..###.. .#.#.#. ...#...',
    'venom_dragon': '...#... ...#... ..###.. .#####. .#.#.#. ..###..', 'storm_dragon': '...###. ..###.. .#####. ...##.. ..##... ..#....',
})


# =====================================================================================================================
# The body all four share.

def dragon(kind, neck=0, slim=0, tail=(7, 8, 8, 8), membrane='rag'):
    """{neck}: pixels more in each piece of the neck; {slim}: how much narrower the body is on each side."""
    m = Mount(kind)
    s = slim
    m.part('body', None, (0, 5, 0), (-6 + s, -6, -12, 12 - 2 * s, 13, 11, 'scale'), (-5 + s, -5.5, -1.5, 10 - 2 * s, 12, 10, 'scale'), (-5 + s, -5, 8, 10 - 2 * s, 10, 7, 'scale'),
           (-4 + s, 6, -11.5, 8 - 2 * s, 2, 10, 'belly'), (-3.5 + s, 5.6, -1.5, 7 - 2 * s, 2, 10, 'belly'), (-4 + s, -4.5, -13.5, 8 - 2 * s, 11, 2, 'belly'))
    m.part('neck', 'body', (0, -1.5, -11), (-3.5, -4, -8 - neck, 7, 8, 9 + neck, 'scale'), (-2.5, 3, -7.6 - neck, 5, 2, 8 + neck, 'belly'), turn=(-38, 0, 0))
    m.part('neck_1', 'neck', (0, 0, -7 - neck), (-3, -3.5, -7 - neck, 6, 7, 8 + neck, 'scale'), (-2, 2.6, -6.6 - neck, 4, 2, 7 + neck, 'belly'), turn=(-14, 0, 0))
    m.part('neck_2', 'neck_1', (0, 0, -6 - neck), (-2.5, -3, -6 - neck, 5, 6, 7 + neck, 'scale'), (-1.5, 2.2, -5.6 - neck, 3, 2, 6 + neck, 'belly'), turn=(16, 0, 0))
    m.part('head', 'neck_2', (0, -0.5, -5 - neck), (-3.5, -4, -6, 7, 7, 7, 'head'), (-2.5, -1.6, -13, 5, 3, 7, 'muzzle'), (-3, -2.4, -13.4, 6, 2, 3, 'nose'), (-4, -4.6, -6.4, 8, 2, 4, 'brow'), turn=(40, 0, 0))
    m.part('jaw', 'head', (0, 1.6, -2), (-2.5, 0, -10.4, 5, 2, 10, 'chin'), (-1.5, -0.5, -9.6, 3, 1, 8, 'throat'), (-3, -0.6, -3.6, 6, 3, 4, 'chin'), turn=(5, 0, 0))
    m.pair('fang_%s', 'head', (-2.1, 1.2, -12.2), (-0.5, 0, -0.5, 1, 2, 1, 'tooth'), (-0.5, 0, 1.7, 1, 1, 1, 'tooth'), (-0.5, 0, 3.9, 1, 1, 1, 'tooth'))
    m.pair('fang_low_%s', 'jaw', (-2, 0.2, -9.4), (-0.5, -2, -0.5, 1, 2, 1, 'tooth'))
    on, size = 'body', ((4, 4), (3, 3), (3, 2), (2, 1))
    for i, long_ in enumerate(tail):
        wide, up = size[i]
        name = 'tail' + ('_%d' % i if i else '')
        m.part(name, on, (0, -1.5, 14) if i == 0 else (0, 0, tail[i - 1] - 0.6), (-wide + 0.5 * (i > 1), -up - 0.5, -0.5, 2 * wide - (i > 1), 2 * up + 1, long_, 'scale'), turn=((-24, 9, 9, 8)[i], 0, 0))
        on = name
    m.pair('leg_front_%s', None, (-5.5 + s, 9, -7.5), (-2.5, -4, -3, 5, 11, 6, 'scale'))
    m.pair('leg_front_%s_low', 'leg_front_%s', (0, 6, 0), (-2, -1, -2, 4, 8, 4, 'shin'), (-2.5, 6, -3.6, 5, 3, 6, 'paw'), *[(x, 7, -5.4, 1, 2, 3, 'claw') for x in (-2.4, -0.5, 1.4)])
    m.pair('leg_hind_%s', None, (-4.6 + s, 8, 9.5), (-3, -4.5, -4, 6, 12, 9, 'scale'))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (0, 6.5, 2), (-2, -1, -2, 4, 8, 4, 'shin'), (-2.5, 6.5, -4.6, 5, 3, 7, 'paw'), *[(x, 7.5, -6.4, 1, 2, 3, 'claw') for x in (-2.4, -0.5, 1.4)])
    # The wings lie open; the game folds them.
    m.pair('wing_%s', 'body', (-4.5 + s, -5, -8), (-14, -1.5, -1.5, 15, 3, 3, 'arm'), (-13.5, 0, 1, 14, 0, 16, 'membrane', dict(cut_back=(membrane, 4, 7) if membrane == 'scallop' else (membrane, 5))))
    m.pair('wing_%s_tip', 'wing_%s', (-13.5, 0, 0), (-20, -1, -1, 20, 2, 2, 'arm'), (-20, 0, 0.8, 20, 0, 18, 'membrane', dict(cut_back=('slant', 13))), (-0.5, -0.6, 0, 1, 1, 17, 'finger'), (-1, -3, -1.6, 2, 3, 2, 'claw'))
    m.pair('wing_%s_finger', 'wing_%s_tip', (-1, 0, 0), (-0.5, -0.6, 0, 1, 1, 16, 'finger'), turn=(0, -38, 0))
    art.saddle(m, -5.5, 2, 10 - 2 * s, 11, 10, (-5 + s, -5.5, 1, 10 - 2 * s, 12, 2), back=3, cloth_opts=dict(cut=('point', 4)))
    m.second = (24 - 5 + 5.5, 11)
    art.bridle(m, (-2.6, 0, -9.6), (-2.5, -1.6, -10, 5, 3, 1), (-3.5, -4, -1, 7, 7, 1), reins=('head', (-3.8, 0, -4), 14, (30, -5, 0)))
    m.part('armor_head', 'head', (0, 0, 0), (-3, -5.4, -6.8, 6, 2, 7, 'plate', dict(motif=False)), (-2, -3, -12.6, 4, 2, 6, 'lames', dict(along='z')))
    m.pair('armor_cheek_%s', 'armor_head', (-3.5, 0, 0), (-0.8, -2.4, -5.4, 1, 5, 6, 'plate', dict(cut=('slant', 2))))
    for i, (on, wide, up, long_) in enumerate((('neck', 7, 4, 7 + neck), ('neck_1', 6, 3.5, 6 + neck))):
        m.part('armor_neck_%d' % i, on, (0, 0, 0), (-wide / 2 - 1, -up - 1, -long_, wide + 2, 5, long_, 'lames', dict(along='z', band=4)))
    m.part('armor_chest', 'body', (0, 0, 0), (-5 + s, -4, -14.6, 10 - 2 * s, 11, 2, 'plate', dict(cut=('point', 4), motif=True)))
    m.pair('armor_shoulder_%s', 'armor_chest', (-6 + s, 0, 0), (-1.2, -2, -11.6, 1, 9, 9, 'plate', dict(cut=('point', 3), motif=True)))
    m.part('armor_rump', 'body', (0, 0, 0), (-5.5 + s, -6, 8.4, 11 - 2 * s, 2, 6, 'lames', dict(along='z')))
    m.pair('armor_flank_%s', 'armor_rump', (-5.5 + s, 0, 0), (-1, -4.4, 8.2, 1, 9, 6, 'plate', dict(cut=('point', 4))))
    m.pair('armor_greave_%s', 'leg_front_%s_low', (0, 0, 0), (-2.5, -2, -2.8, 5, 7, 2, 'plate'))
    return m


def spines(m, tag, places, wide=1):
    """Along the back: (part, y, z, height, depth, lean)."""
    count = {}
    for on, y, z, high, deep, lean in places:
        count[on] = count.get(on, -1) + 1
        m.part('spine_%s_%d' % (on, count[on]), on, (0, y, z), (-wide / 2, -high, -deep / 2, wide, high + 1, deep, tag, dict(cut_top=('slant', max(1, high - 1)))), turn=(-lean, 0, 0))


BACK = (('neck', -4, -5), ('neck', -4, -1), ('neck_1', -3.5, -5), ('neck_1', -3.5, -1), ('neck_2', -3, -4), ('body', -6, -10), ('body', -6, -6.5), ('body', -5, 11), ('tail', -4, 2), ('tail', -4, 5.5), ('tail_1', -3, 2), ('tail_1', -3, 5.5), ('tail_2', -2, 3))


def along(heights, deep, lean):
    return [(on, y, z, high, deep, lean) for (on, y, z), high in zip(BACK, heights) if high]


# =====================================================================================================================
# The four.

def fire_dragon():
    m = dragon('fire_dragon', membrane='scallop')
    m.pair('horn_%s', 'head', (-2.6, -3.4, -0.4), (-1.5, -1.5, -1, 3, 3, 6, 'horn'), turn=(28, -16, 0))
    m.pair('horn_%s_1', 'horn_%s', (0, 0, 4.6), (-1, -1, 0, 2, 2, 6, 'horn'), turn=(-26, 12, 0))
    m.pair('horn_%s_2', 'horn_%s_1', (0, 0, 5.6), (-0.5, -0.5, 0, 1, 1, 4, 'horn_tip'), turn=(-22, 8, 0))
    m.pair('horn_low_%s', 'head', (-3.2, 1, -0.6), (-0.5, -0.5, 0, 1, 1, 5, 'horn_tip'), turn=(-10, -28, 0))
    spines(m, 'spine', along((3, 3, 3, 3, 2, 4, 4, 4, 3, 3, 3, 2, 2), 3, 34), 2)
    m.part('tail_blade', 'tail_3', (0, 0, 7), (-3.5, -0.5, 0, 7, 1, 7, 'spine', dict(cut_back=('point', 6), cut_front=('point', 2))), (-0.5, -2.5, 0, 1, 5, 6, 'spine', dict(cut_back=('point', 4))))
    return m


def ice_dragon():
    m = dragon('ice_dragon', membrane='rag')
    m.pair('horn_%s', 'head', (-2.4, -3.6, -1), (-1, -7, -1, 2, 8, 2, 'crystal', dict(cut_top=('slant', 1))), turn=(-50, 0, -18))
    m.pair('horn_mid_%s', 'head', (-3, -2.2, -0.6), (-0.5, -6, -0.5, 1, 7, 1, 'crystal'), turn=(-66, 0, -42))
    m.pair('horn_low_%s', 'head', (-3.2, 0.2, -0.6), (-0.5, -4, -0.5, 1, 5, 1, 'crystal'), turn=(-76, 0, -70))
    m.part('horn_front', 'head', (0, -4, -4.6), (-0.5, -5, -0.5, 1, 6, 1, 'crystal'), turn=(-44, 0, 0))
    m.part('beard', 'jaw', (0, 2, -8), *[(x, -0.5, z, 1, h, 1, 'icicle') for x, z, h in ((-0.5, -1, 4), (-1.8, 1, 3), (0.8, 1.4, 3), (-0.5, 3.4, 2))])
    spines(m, 'crystal', along((4, 5, 4, 5, 3, 6, 7, 5, 5, 4, 4, 3, 3), 2, 30), 2)
    for i, (z, x, turn) in enumerate(((-8.4, 2.6, 28), (-4.6, 3, 34), (10, 2.6, 30))):
        m.pair('shard_%s_' + str(i), 'body', (-x, -5.6, z), (-0.5, -4, -0.5, 1, 5, 2, 'crystal', dict(cut_top=('slant', 1))), turn=(-26, 0, -turn))
    m.part('tail_star', 'tail_3', (0, 0, 7), (-1, -1, -1, 2, 2, 7, 'crystal'), *[])
    for i, (a, b) in enumerate(((0, 40), (0, -40), (40, 0), (-40, 0))):
        m.part('tail_star_%d' % i, 'tail_star', (0, 0, 0), (-0.5, -0.5, 0, 1, 1, 6, 'crystal'), turn=(a, b, 0))
    return m


def venom_dragon():
    m = dragon('venom_dragon', membrane='rag')
    # A hood of skin on both sides of the neck, as large as its temper.
    for on, high in (('neck_1', 7), ('neck_2', 8)):
        m.pair('hood_%s_' + on[-1], on, (-2.4, -0.5, -3), (-high, -3, -3, high, 6, 1, 'hood', dict(cut_front=('rag', 1))), turn=(0, 30, 6))
    m.pair('horn_%s', 'head', (-2.4, -3.8, -3.6), (-1, -2, -1, 2, 3, 2, 'horn'), (-0.5, -4, -0.5, 1, 3, 1, 'horn_tip'), turn=(-24, 0, -14))
    m.pair('horn_back_%s', 'head', (-3, -3, 0), (-0.5, -0.5, 0, 1, 1, 5, 'horn'), turn=(14, -26, 0))
    m.part('sac', 'jaw', (0, 2, -3), (-2, -0.5, -4, 4, 3, 6, 'sac'), (-1.5, 2, -3, 3, 1, 4, 'sac'))
    m.pair('whisker_%s', 'head', (-2.6, 0, -11.6), (-0.5, 0, 0, 1, 1, 6, 'whisker'), turn=(-24, -46, 0))
    spines(m, 'fin', along((4, 4, 5, 5, 4, 4, 4, 3, 4, 4, 4, 3, 3), 4, 20))
    for i, (x, y, z, size) in enumerate(((-6, -2, -8, 2), (-5.2, 1, -3, 2), (-5.2, -2.6, 11, 3), (-5.4, 2, 5, 2))):
        m.pair('wart_%s_' + str(i), 'body', (x, y, z), (-0.8, -size / 2, -size / 2, 2, size, size, 'sac'))
    m.part('tail_club', 'tail_3', (0, 0, 7), (-2, -2, -0.5, 4, 4, 5, 'sac'), (-0.5, -0.5, 4, 1, 1, 6, 'horn_tip'), turn=(24, 0, 0))
    return m


def storm_dragon():
    m = dragon('storm_dragon', neck=1, slim=0.5, tail=(8, 9, 9, 9), membrane='rag')
    m.pair('horn_%s', 'head', (-2.4, -3.6, -1), (-1, -1, 0, 2, 2, 7, 'horn'), turn=(34, -18, 0))
    m.pair('horn_%s_1', 'horn_%s', (0, 0, 6.4), (-0.5, -0.5, 0, 1, 1, 7, 'horn'), turn=(-30, 6, 0))
    m.pair('horn_%s_2', 'horn_%s', (0, 0, 3), (-0.5, -0.5, 0, 1, 1, 5, 'horn'), turn=(42, -20, 0))
    m.pair('horn_%s_3', 'horn_%s_1', (0, 0, 2.6), (-0.5, -0.5, 0, 1, 1, 4, 'horn_tip'), turn=(44, -10, 0))
    m.pair('fin_%s', 'head', (-3.4, -0.4, -0.6), (-6, -2, 0, 6, 4, 1, 'hood', dict(cut=('slant', 2))), turn=(0, 52, -8))
    m.pair('whisker_%s', 'head', (-2.6, 0, -12), (-0.5, -0.5, 0, 1, 1, 9, 'whisker'), turn=(14, -34, 0))
    spines(m, 'rod', along((5, 0, 5, 0, 4, 7, 0, 6, 5, 0, 5, 0, 4), 1, 38))
    for side, turn in (('right', -26), ('left', 26)):
        m.part('tail_fork_' + side, 'tail_3', (0, 0, 8), (-1, -0.5, -0.5, 2, 1, 6, 'rod'), (-0.5, -3, 1, 1, 6, 5, 'hood', dict(cut_back=('rag', 2), cut_front=('point', 2))), turn=(0, turn, 0))
    return m


# =====================================================================================================================
# The coats: (scales, darker back, belly, membrane, horn and claws, second colour).

COATS = {
    'fire_dragon': (((172, 38, 30), (92, 20, 28), (232, 166, 84), (226, 104, 40), (62, 48, 50), (252, 178, 60)), ((58, 50, 56), (30, 26, 34), (188, 88, 46), (170, 44, 30), (196, 184, 164), (252, 132, 40)),
                    ((222, 146, 48), (146, 72, 34), (252, 226, 158), (198, 58, 38), (92, 50, 40), (255, 222, 110))),
    'ice_dragon': (((150, 196, 228), (76, 120, 184), (238, 246, 250), (186, 220, 242), (92, 116, 160), (180, 240, 255)), ((226, 234, 242), (140, 164, 200), (252, 252, 252), (120, 176, 224), (110, 130, 172), (150, 220, 255)),
                   ((66, 96, 168), (34, 50, 112), (188, 214, 238), (116, 206, 226), (206, 220, 236), (140, 250, 250))),
    'venom_dragon': (((88, 134, 54), (44, 78, 46), (206, 206, 108), (150, 78, 150), (74, 62, 46), (204, 232, 70)), ((98, 66, 124), (56, 36, 82), (186, 204, 118), (122, 168, 62), (66, 52, 60), (226, 150, 236)),
                     ((160, 134, 62), (92, 74, 44), (226, 214, 150), (82, 134, 82), (70, 52, 42), (170, 250, 120))),
    'storm_dragon': (((62, 72, 112), (32, 36, 66), (176, 190, 216), (88, 112, 176), (214, 178, 118), (255, 232, 110)), ((44, 112, 124), (24, 60, 78), (196, 226, 214), (232, 186, 84), (196, 120, 76), (140, 250, 255)),
                     ((112, 116, 128), (62, 64, 78), (222, 224, 228), (106, 78, 156), (226, 196, 120), (206, 150, 255))),
}


def eyes(p):
    """Where the eyes are, on the sides of the head: 1 the pupil, 2 the iris, 3 the lid."""
    if p.tag != 'head' or not p.side or not 1 <= p.f <= 3:
        return 0
    return {(1, 2): 2, (2, 2): 1, (3, 2): 2, (2, 3): 2, (3, 3): 2, (1, 3): 3}.get((p.f, p.t), 0)


def heat(kind, p):
    """How much each texel shines, 0 to 1; None where it does not."""
    if eyes(p) == 2:
        return 1
    if p.tag == 'throat':
        return 0.55 + 0.4 * dice(p.lx, p.ly, p.lz, 91)
    if kind == 'fire_dragon':
        if p.tag == 'nose' and p.face == 'front' and p.l in (1, 4):
            return 0.7
        if p.tag == 'belly':  # What burns inside is seen between its plates.
            row = math.floor(p.lz if p.box.size[2] > 4 else p.ly) % 3
            much = cloud(p.X / 4, p.Y / 4, p.Z / 5, 92)
            return 0.3 + much * 0.7 if row == 0 and much > 0.42 else None
        if p.tag == 'scale' and p.part in ('body', 'neck', 'neck_1'):
            _, gap = cells(p.X / 4.2, p.Y / 4.2, p.Z / 4.2, 93)
            much = cloud(p.X / 6, p.Y / 5, p.Z / 6, 94)
            return 0.35 + (much - 0.6) * 1.6 if gap < 0.08 and much > 0.6 else None
    if kind == 'ice_dragon' and p.tag in ('crystal', 'icicle'):
        return 0.75 if p.t < 2 and dice(p.lx, p.ly, p.lz, 95) > 0.4 else None
    if kind == 'venom_dragon' and p.tag in ('sac', 'hood', 'fin'):
        near, _ = cells(p.X / 3, p.Y / 3, p.Z / 3, 96)
        return 0.9 - near if near < 0.34 else None
    if kind == 'storm_dragon':
        if p.tag == 'rod' and p.t < 2 or p.tag == 'horn_tip':
            return 0.9
        if p.tag in ('scale', 'membrane'):
            a = p.Z if p.tag == 'scale' else p.X
            b = p.Y if p.tag == 'scale' else p.Z
            bolt = abs((a + 2.4 * abs((b / 3.2) % 2 - 1) + 3 * cloud(a / 9, b / 9, 1, 97)) % 15 - 7)
            return 0.8 if bolt < 0.55 and cloud(p.X / 5, p.Y / 5, p.Z / 5, 98) > 0.42 else None
    return None


def coat(kind, p, v):
    body, back, belly, wing, horn, light = COATS[kind][v]
    look = eyes(p)
    if look in (1, 3):
        return (18, 12, 16) if look == 1 else shade(back, 0.6)
    hot = heat(kind, p)
    if hot is not None:
        if kind == 'fire_dragon':
            return lava(hot)
        return mix(mix(light, (0, 0, 0), 0.35), (255, 255, 246), max(0, hot - 0.2)) if hot < 0.5 else mix(light, (255, 255, 246), (hot - 0.5) * 0.8)
    grit = dice(p.lx, p.ly, p.lz, 90) - 0.5
    if p.tag in ('horn', 'rod'):
        return horny(p, horn, 0) if p.box.size[2] <= 2 else shade(horn, 2.9 + p.light() * 0.6 + (-0.6 if p.f % 3 == 0 else 0.2) + grit * 0.5)
    if p.tag == 'horn_tip':
        return shade(mix(horn, (240, 230, 206), 0.45), 3 + p.light() * 0.6)
    if p.tag == 'tooth':
        return ivory(p)
    if p.tag == 'claw':
        return shade(horn, 3.3 - 0.4 * p.f + p.light() * 0.5)
    if p.tag in ('crystal', 'icicle'):
        facet = 0.7 if (p.l + (p.face in ('left', 'back'))) % 2 else -0.3
        return shade(mix(light, (150, 190, 236), min(1, p.t / 7)), 3.1 + facet * 0.7 + p.light() * 0.4 + grit * 0.4)
    if p.tag == 'spine':
        return shade(mix(horn, light, max(0, 0.45 - p.t * 0.15)), 3 + p.light() * 0.8 + grit * 0.5)
    if p.tag == 'belly':  # Broad plates across.
        row = math.floor(p.lz if p.box.size[2] > 4 else p.ly) % 3
        return shade(belly, 3 + p.light() * 0.6 + (-0.9 if row == 0 else 0.4 if row == 1 else 0) + grit * 0.5)
    if p.tag in ('membrane', 'hood', 'fin'):
        if p.tag == 'membrane':
            far = p.b if p.box.size[2] else 0
            vein = abs((p.lx * 0.55 + p.lz * 0.8) % 5 - 2.5) < 0.42
            thin = p.f / max(1, p.box.size[2])
            level = 2.5 + thin * 0.9 + (cloud(p.lx / 4, p.lz / 4, 0, 99) - 0.5) * 1.1 + grit * 0.35 - (0.8 if vein else 0) - (0.5 if far == 0 else 0)
            return shade(mix(wing, body, max(0, 0.55 - thin)), level - (0.35 if p.face == 'bottom' else 0))
        ribs = (p.t if p.tag == 'hood' else p.f) % 2 == 0
        return shade(wing, 2.9 + p.light() * 0.5 + (0.4 if ribs else -0.4) + grit * 0.5)
    if p.tag in ('arm', 'finger'):
        return skin(p, mix(body, back, 0.45), 0.9, 0.2)
    if p.tag == 'sac':
        return skin(p, mix(light, belly, 0.4), 1.1, 0.1)
    if p.tag == 'whisker':
        return shade(mix(belly, horn, p.f / 9), 3 + grit)
    if p.tag == 'chin':
        return skin(p, mix(belly, body, 0.35), 0.8, 0.1)
    if p.tag == 'muzzle' and p.side and p.under == 0:
        return shade(back, 1)
    if p.tag == 'nose' and p.face == 'front' and p.l in (1, 4):
        return shade(back, 0.4)
    # Scales, dark along the back and paler near the belly.
    high = max(0, min(1, (p.Y + 3) / 14)) if p.part.startswith(('body', 'tail')) else 0.3 if p.face == 'top' else 0.62
    base = mix(back, body, 0.15 + high * 1.1)
    stripe = cloud(p.X / 5, p.Y / 6, p.Z / 3.4, 89)
    if stripe > 0.62 and p.tag == 'scale':
        base = mix(base, back, 0.55)
    if p.tag in ('shin', 'paw', 'brow'):
        base = mix(body, back, 0.5)
    return scales(p, base, 2, 0.1, 0.75) if p.tag in ('scale', 'shin', 'paw') else skin(p, base, 1.0, 0.25 if p.tag == 'brow' else 0.05)


def glow(kind, p):
    hot = heat(kind, p)
    if hot is None or hot < 0.45:
        return None
    return lava(hot) if kind == 'fire_dragon' else mix((0, 0, 0), COATS[kind][0][5], 0.35 + hot * 0.45)


for _kind in KINDS:
    setattr(art, _kind, globals()[_kind])
    setattr(art, _kind + '_coat', lambda p, v, kind=_kind: coat(kind, p, v))
    setattr(art, _kind + '_glow', lambda p, kind=_kind: glow(kind, p))


# =====================================================================================================================
# Icons, scales and eggs.

HEAD = '''
    ..n.....n....
    ...n.dddn....
    ....dddddd...
    ...dDDddddd..
    ..dDd*xdddd..
    ddddddddddd..
    dxddddddddd..
    .b.b.bdddd...
    ..eeeedddd...
    ......ddddd..
    .......dddd..'''
BREATH = {
    'fire_dragon': ((214, 74, 36), 'f'), 'ice_dragon': ((92, 160, 220), 'i'), 'venom_dragon': ((122, 168, 52), 'v'), 'storm_dragon': ((88, 96, 178), 's')}


def icons():
    import skill_icons
    from skill_icons import grid
    puff = '''
        .......z
        ....zz.Z
        .zz.zZZZ
        zzZZZZZZ
        .zzzZZZZ
        z..zzzz.
        ..z..z..'''
    for kind in KINDS:
        body, back, belly, wing, horn, light = COATS[kind][0]
        color, _ = BREATH[kind]
        kept = dict(skill_icons.TONES)
        skill_icons.TONES.update(d=brush.ramp(body), e=brush.ramp(belly), n=brush.ramp(horn), z=brush.ramp(light))
        skill_icons.compose(color, 'power', [grid(puff, dx=-3, dy=3), grid(HEAD, dx=1, dy=0)]).save('%s/textures/gui/mount/%s.png' % (ASSETS, kind))
        skill_icons.TONES.clear()
        skill_icons.TONES.update(kept)


SCALE = '''
......oo......
....ooOOoo....
...oOOOoooo...
..oOOoooooos..
..oOoooooooss.
.oOooooooooss.
.oOoooooooosS.
.ooooooooooss.
..oooooooosS..
..oooooooossS.
...ooooooss...
....ooooss....
.....ooss.....
......ss......'''


class Thing(brush.Icon):
    pass


def items():
    for kind in KINDS:
        body, back, belly, wing, horn, light = COATS[kind][0]
        Thing.tones = {'o': brush.ramp(body), 's': brush.ramp(mix(back, light, 0.3))}
        icon, points = Thing(), {}
        for y, row in enumerate(SCALE.split()):
            for x, c in enumerate(row):
                if c != '.':
                    points.setdefault(c.lower(), set()).add((x + 1, y + 1))
        icon.relief(set().union(*points.values()), 'o', 3, 0.6)
        for x, y in points['s']:
            icon.set([(x, y)], 's', 3 + (y % 3 == 0))
        for k in range(3):  # The rings it grew by.
            icon.set([(x, 4 + 3 * k + abs(x - 7) // 2) for x in range(4 + k // 2, 12 - k // 2)], 'o', 1)
        icon.set([(5, 4), (6, 3), (5, 5)], 'o', 4)
        art_ = icon.image()
        for x in range(16):
            for y in range(16):
                near = [(a, b) for a, b in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)) if (a, b) in icon.cells]
                if (x, y) not in icon.cells and near:
                    art_.putpixel((x, y), tuple(icon.cells[near[0]][1]) + (255,))
        art_.save('%s/textures/item/%s_scale.png' % (ASSETS, kind))
        egg(kind)


def egg(kind):
    """The shell: overlapping scales, with veins of what is inside."""
    body, back, belly, wing, horn, light = COATS[kind][0]
    out, bright = Image.new('RGBA', (16, 16)), Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            row = y // 4
            i, j = (x + (row % 2) * 2) % 4, y % 4
            rim = j == 3 and i in (1, 2) or j == 2 and i in (0, 3)
            base = mix(back, body, 0.25 + 0.6 * dice((x + (row % 2) * 2) // 4 % 4, row, 0, 80))
            level = 2.9 + (0.6 if j == 0 else 0) - (1.1 if rim else 0) + (dice(x, y, 1, 81) - 0.5) * 0.7
            hot = rim and dice(x // 2, y // 2, 2, 82) > 0.62
            out.putpixel((x, y), tuple(int(c) for c in (light if hot else shade(base, level))) + (255,))
    out.save('%s/textures/block/%s_egg.png' % (ASSETS, kind))
    cube = lambda x, y, w, h: {'from': [8 - w / 2, y, 8 - w / 2], 'to': [8 + w / 2, y + h, 8 + w / 2],
                               'faces': {face: {'texture': '#all', 'uv': [8 - w / 2, 16 - y - h, 8 + w / 2, 16 - y] if face not in ('up', 'down') else [8 - w / 2] * 2 + [8 + w / 2] * 2} for face in ('north', 'south', 'east', 'west', 'up', 'down')}}
    model = {'parent': 'minecraft:block/block', 'textures': {'all': 'medievalrpg:block/%s_egg' % kind, 'particle': 'medievalrpg:block/%s_egg' % kind},
             'elements': [cube(0, y, w, h) for y, w, h in ((0, 8, 1), (1, 10, 2), (3, 12, 5), (8, 10, 3), (11, 8, 2), (13, 6, 1), (14, 4, 1))]}
    models = ASSETS + '/models/'
    json.dump(model, open(models + 'block/%s_egg.json' % kind, 'w'), indent=1)
    json.dump({'variants': {'': {'model': 'medievalrpg:block/%s_egg' % kind}}}, open(ASSETS + '/blockstates/%s_egg.json' % kind, 'w'), indent=1)
    json.dump({'parent': 'medievalrpg:block/%s_egg' % kind}, open(models + 'item/%s_egg.json' % kind, 'w'), indent=1)
    json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'medievalrpg:item/%s_scale' % kind}}, open(models + 'item/%s_scale.json' % kind, 'w'), indent=1)
    for of in (kind, 'wild_' + kind):
        json.dump({'parent': 'minecraft:item/template_spawn_egg'}, open(models + 'item/%s_spawn_egg.json' % of, 'w'), indent=1)


# How the wings lie when folded, in degrees: the game has the same numbers.
def euler(arm, membrane):
    """The turn that takes the right wing, open, to the way {arm} with its skin towards {membrane}."""
    unit = lambda v: [c / math.sqrt(sum(a * a for a in v)) for c in v]
    x = [-c for c in unit(arm)]
    dot = sum(a * b for a, b in zip(x, membrane))
    z = unit([b - dot * a for a, b in zip(x, membrane)])
    y = [z[1] * x[2] - z[2] * x[1], z[2] * x[0] - z[0] * x[2], z[0] * x[1] - z[1] * x[0]]
    # Columns x, y, z of the matrix of turned(): its first column and last row give the three.
    return tuple(math.atan2(*pair) for pair in ((y[2], z[2]), (-x[2], math.hypot(y[2], z[2])), (x[1], x[0])))


FOLD, TIP = euler((-0.3, -0.62, 0.72), (-0.05, 0.75, 0.66)), (0, math.radians(82), 0.06)


def folded():
    pose = {}
    for side, sign in (('right', 1), ('left', -1)):
        pose['wing_' + side] = (FOLD[0], FOLD[1] * sign, FOLD[2] * sign)
        pose['wing_%s_tip' % side] = (TIP[0], TIP[1] * sign, TIP[2] * sign)
        pose['wing_%s_finger' % side] = (0, math.radians(26) * sign, 0)
    return pose


def preview(kinds):
    rows = []
    for kind in kinds:
        rows.append(art.scene(kind, [(35, 14, 0, False, None), (90, 6, 0, False, None), (35, 14, 1, False, None), (35, 14, 2, True, 'iron')], 300, folded(), 5.2))
        rows.append(art.scene(kind, [(20, 40, 0, False, None), (150, 24, 1, False, None)], 300, None, 4.4))
    for i in range(0, len(rows), 4):
        art.stacked(rows[i:i + 4]).save('%s/dragons_%d.png' % (art.PREVIEWS, i // 4 + 1))


def main():
    kinds = [a for a in sys.argv[1:] if not a.startswith('-')] or list(KINDS)
    print('fold', [round(a, 3) for a in FOLD], 'tip', [round(a, 3) for a in TIP])
    for kind in kinds:
        mount = getattr(art, kind)()
        art.settle(mount)
        art.pack(mount)
        json.dump(art.written(mount), open('%s/mounts/%s.json' % (ASSETS, kind), 'w'), separators=(',', ':'))
        for name, image in art.textures(mount).items():
            image.save('%s/textures/entity/mount/%s_%s.png' % (ASSETS, kind, name), optimize=True)
        art.report(mount)
        if '--check' in sys.argv:
            for part, box, part2, box2, face in art.clashes(mount):
                print('   ', face, part.name, box.at, box.size, '-', part2.name, box2.at, box2.size)
    icons()
    items()
    if '--preview' in sys.argv:
        preview(kinds)


if __name__ == '__main__':
    main()
