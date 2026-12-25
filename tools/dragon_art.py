"""The four dragons: body, three coats, saddle, armour and glow of each one, the icons of their breath, their scales and their eggs.

They are drawn with the pieces of mount_art.py, and the game reads them the same way. Each one has four stages, and those that
are ridden and the wild ones share them: the same bones, that the years cover with horns, spines, scars and holes. The game
draws each stage in its size, and what has just come out of the egg is the first one, smaller and all head.

Run from the project root: python3 tools/dragon_art.py [kind ...] [--preview] [--check]
"""
import json, math, multiprocessing, os, sys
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

STAGES = (1, 2, 3, 4)
# How large the game draws each stage, how long its horns and spines are, and how much of its first colours it has lost.
SIZE, HORNS, OLD = {1: 0.65, 2: 1.0, 3: 1.4, 4: 1.9}, {1: 0.5, 2: 0.68, 3: 0.86, 4: 1}, {1: 0.45, 2: 0.65, 3: 0.86, 4: 1}
art.STYLES.update({'%s_%d' % (kind, stage): art.STYLES[kind] for kind in KINDS for stage in STAGES})
art.MOTIFS.update({'%s_%d' % (kind, stage): art.MOTIFS[kind] for kind in KINDS for stage in STAGES})


def spines(m, tag, places, wide=1):
    """Along the back: (part, y, z, height, depth, lean)."""
    count = {}
    for on, y, z, high, deep, lean in places:
        count[on] = count.get(on, -1) + 1
        m.part(('spine_seat_%d' % count[on]) if on == 'body' and z <= 8 else 'spine_%s_%d' % (on, count[on]), on, (0, y, z), (-wide / 2, -high, -deep / 2, wide, high + 1, deep, tag, dict(cut_top=('slant', max(1, high - 1)))), turn=(-lean, 0, 0))


# =====================================================================================================================
# Its body. The oldest are lean, scarred and with the head low; the younger ones are still whole.

# Its legs, for standing: how long each piece is, how far from the hip the ankle is (down and back) and which way the first
# joint goes. The hind ones have one piece more, always at the same slant. The game has the same numbers.
FRONT, HIND = ((15, 13), (25, 3), 1, None), ((14, 12), (28, 2), -1, (8, -24))


def bent(leg):
    (a, b), (down, back), way, shank = leg
    if shank:
        down, back = down - shank[0] * math.cos(math.radians(shank[1])), back - shank[0] * math.sin(math.radians(shank[1]))
    far, slant = math.hypot(down, back), math.atan2(back, down)
    first = slant + way * math.acos((a * a + far * far - b * b) / (2 * a * far))
    second = math.atan2(back - a * math.sin(first), down - a * math.cos(first))
    turns = [first, second] + ([math.radians(shank[1])] if shank else []) + [0]
    return [math.degrees(t - (turns[i - 1] if i else 0)) for i, t in enumerate(turns)]


def old(kind, stage, membrane=9):
    m = Mount('%s_%d' % (kind, stage))
    m.stage, long_horn = stage, HORNS[stage]
    m.part('body', None, (0, -10, 0), (-12, -12, -24, 24, 25, 20, 'scale'), (-8 - (stage < 4), -9, -6, 16 + 2 * (stage < 4), 18, 20, 'core' if stage == 4 else 'scale'), (-10, -11, 12, 20, 20, 15, 'scale'), (-7, -16, -23, 14, 6, 18, 'scale'),
           (-4, -13, -7, 8, 5, 21, 'scale'), (-8, -9, -27, 16, 19, 4, 'belly'), (-5, 11, -23, 10, 6, 17, 'belly'), (-4, 8, -7, 8, 3, 20, 'belly'))
    for i, (z, long_, turn) in enumerate(((-4, 19, 4), (0.4, 18, 0), (4.8, 16, -4), (9.2, 13, -8))):  # Its ribs: what burns inside is seen between them.
        if stage < 3:  # The young ones have flesh over them.
            break
        if stage == 3:
            m.pair('rib_%s_' + str(i), 'body', (-8, -8, z), (-2, -1, -1, 3, long_ - 4, 2, 'bone'), turn=(turn, 0, -4))
            continue
        m.pair('rib_%s_' + str(i), 'body', (-8, -9, z), (-2.4, -1, -1, 3, long_, 2, 'bone'), turn=(turn, 0, -5))
        m.pair('rib_low_%s_' + str(i), 'rib_%s_' + str(i), (-1.4, long_ - 1.6, 0), (-1, 0, -0.9, 2, 7, 2, 'bone', dict(cut=('rag', 2))), turn=(0, 0, -62))
    m.part('neck', 'body', (0, -5, -21), (-7, -8, -14, 14, 16, 17, 'scale'), (-5, 6.6, -13.4, 10, 3, 15, 'belly'), turn=(-14, 0, 0))
    m.part('neck_1', 'neck', (0, 0, -13), (-6, -7, -13, 12, 14, 15, 'scale'), (-4, 5.6, -12.6, 8, 3, 14, 'belly'), turn=(-2, 0, 0))
    m.part('neck_2', 'neck_1', (0, 0, -12), (-5, -6, -13, 10, 12, 15, 'scale'), (-3, 4.6, -12.6, 6, 3, 14, 'belly'), turn=(12, 0, 0))
    m.part('head', 'neck_2', (0, -1, -11), (-6, -7, -10, 12, 11, 13, 'skull'), (-4, -3.6, -27, 8, 6, 18, 'muzzle'), (-2, -5.6, -25, 4, 3, 17, 'ridge'), (-5, -4.8, -30, 10, 6, 6, 'snout'), turn=(16, 0, 0))
    m.pair('brow_%s', 'head', (-4.4, -6.6, -9), (-3, -2, -5, 6, 3, 13, 'ridge', dict(cut_front=('slant', 2))), turn=(13, -7, -13))
    m.pair('cheek_%s', 'head', (-5.6, -0.4, -6), (-2, -1.5, -6, 3, 4, 13, 'ridge'), turn=(-6, -9, 0))
    m.pair('spur_%s', 'cheek_%s', (-1, 0.4, 6), (-0.9, -1, 0, 2, 2, 7, 'horn'), *([(-0.4, -0.5, 6, 1, 1, 5, 'horn_tip')] if stage > 2 else []), turn=(-6, -24, 0))
    m.part('jaw', 'head', (0, 3.4, -2), (-4, 0, -25, 8, 3, 24, 'chin'), (-3, -0.6, -23.6, 6, 1, 20, 'throat'), (-6.5, -2.6, -7, 13, 7, 9, 'chin'), turn=(9, 0, 0))
    m.part('chin', 'jaw', (0, 2.4, -22), (-1, 0, -1.6, 2, 2 + stage * 3 // 4, 3, 'horn', dict(cut=('point', 1))), turn=(26, 0, 0))
    m.pair('fang_%s', 'head', (-4, 0.6, -28), (-1, 0, -1, 2, 5 if stage > 2 else 3, 2, 'tooth'), *([(-0.5, 4.6, -0.5, 1, 3, 1, 'tooth')] if stage > 2 else [(-0.5, 2.6, -0.5, 1, 2, 1, 'tooth')]), turn=(8, 0, 4))
    m.pair('teeth_%s', 'head', (-3.7, 2, -24.6), *[(-0.5, 0, z, 1, max(1, round(high * (0.4 + 0.15 * stage))), 1, 'tooth') for z, high in ((0, 3), (2, 2), (4.2, 5), (6.4, 3), (8.4, 2), (10.6, 4), (13, 2))])
    m.pair('fang_low_%s', 'jaw', (-3.4, 0.6, -23.6), *([(-1, -4, -1, 2, 5, 2, 'tooth'), (-0.5, -6.6, -0.5, 1, 3, 1, 'tooth')] if stage > 2 else [(-1, -2, -1, 2, 3, 2, 'tooth'), (-0.5, -3.6, -0.5, 1, 2, 1, 'tooth')]), turn=(-6, 0, -8))
    m.pair('teeth_low_%s', 'jaw', (-3.6, 0.4, -20.4), *[(-0.5, -high, z, 1, high + 1, 1, 'tooth') for z, high in ((0, 2), (2.2, 4), (4.4, 2), (6.6, 3), (8.8, 2), (11, 3)) for high in [max(1, round(high * (0.4 + 0.15 * stage)))]])
    on, before = 'body', 0
    for i, (wide, up, long_) in enumerate(((16, 15, 16), (13, 12, 16), (10, 10, 15), (8, 8, 15), (6, 6, 14), (4, 4, 14))):
        name = 'tail_%d' % i if i else 'tail'
        m.part(name, on, (0, -3, 25) if i == 0 else (0, 0, before - 1), (-wide / 2, -up / 2, -1, wide, up, long_ + 1, 'scale'), *([(-wide / 2 + 2, up / 2 - 0.8, 0, wide - 4, 2, long_ - 1, 'belly')] if i < 4 else []), turn=((-16, 4, 5, 5, 4, 2)[i], 0, 0))
        on, before = name, long_
    # Legs with every joint: the game bends them so that the paws stay where they step.
    front, hind = bent(FRONT), bent(HIND)
    m.pair('leg_front_%s', None, (-12, -6, -15), (-6, -7, -7, 11, 14, 14, 'scale'), (-4.5, 5, -4.5, 8, 12, 9, 'scale'), turn=(front[0], 0, 0))
    m.pair('leg_front_%s_low', 'leg_front_%s', (-0.5, 15, 0), (-4, -3, -4, 8, 9, 8, 'shin'), (-3, 5, -3, 6, 9, 6, 'shin'), turn=(front[1], 0, 0))
    m.pair('leg_front_%s_foot', 'leg_front_%s_low', (0, 13, 0), (-4.5, -2, -5, 9, 7, 9, 'paw'), turn=(front[2], 0, 0))
    m.pair('leg_hind_%s', None, (-10, -9, 19), (-7, -8, -9, 12, 16, 17, 'scale'), (-5, 6, -6, 9, 10, 11, 'scale'), turn=(hind[0], 0, 0))
    m.pair('leg_hind_%s_low', 'leg_hind_%s', (-0.5, 14, 0), (-4, -3, -4, 8, 9, 9, 'scale'), (-3, 5, -3, 6, 8, 7, 'shin'), turn=(hind[1], 0, 0))
    m.pair('leg_hind_%s_shank', 'leg_hind_%s_low', (0, 12, 0), (-2.5, -2, -2.5, 5, 11, 5, 'shin'), turn=(hind[2], 0, 0))
    m.pair('leg_hind_%s_foot', 'leg_hind_%s_shank', (0, 8, 0), (-5, -2, -5, 10, 7, 9, 'paw'), turn=(hind[3], 0, 0))
    for leg, on, at, lean in (('leg_front', '_low', (0, 0, 3), 40), ('leg_hind', '_shank', (0, 0, 1.6), 62)):
        m.pair('spike_%s_' + leg[4:], leg + '_%s' + on, at, (-1, -1, 0, 2, 3, 6, 'horn'), *([(-0.5, -0.5, 5.4, 1, 1, 4, 'horn_tip')] if stage > 2 else []), turn=(lean, 0, 0))
        for i, (x, yaw) in enumerate(((-3.2, 15), (0, 0), (3.2, -15))):
            m.pair('%s_%%s_toe_%d' % (leg, i), leg + '_%s_foot', (x, 1.6, -4), (-1.5, -1.6, -6, 3, 5, 7, 'paw'), (-1, -1, -10, 2, 3, 5, 'claw'), (-0.5, 0.6, -13, 1, 2, 4, 'claw'), turn=(0, yaw, 0))
        m.pair(leg + '_%s_thumb', leg + '_%s_foot', (3.4, 1, 3), (-1, -1, 0, 2, 2, 4, 'claw'), turn=(-24, 30, 0))
    # Its wings: thirty-four blocks from one end to the other, in three lengths, each with a sail that swings behind it.
    # The young ones have whole sails, and every year tears them more.
    ragged = ('rag', membrane + 4) if stage > 2 else ('scallop', 3 + 2 * stage, 12)
    m.pair('wing_%s', 'body', (-10, -11, -15), (-8, -6, -6, 13, 13, 14, 'scale'), (-38, -4, -4, 31, 8, 8, 'arm'), (-37, 0, 2, 39, 0, 26, 'membrane'))
    m.pair('wing_%s_sail', 'wing_%s', (0, 0, 28), (-37, 0, 0, 39, 0, 30, 'membrane', dict(cut_back=ragged)))
    m.pair('wing_%s_mid', 'wing_%s', (-37, 0, 0), (-5, -5, -5, 10, 10, 10, 'arm'), (-46, -3, -3, 42, 6, 6, 'arm'), (-45, 0, 2, 45, 0, 26, 'membrane'), (-1, -1.4, 1, 3, 3, 27, 'finger'))
    m.pair('wing_%s_mid_sail', 'wing_%s_mid', (0, 0, 28), (-45, 0, 0, 45, 0, 36, 'membrane', dict(cut_back=('scallop', 9, 15))), (-1, -1, -0.5, 2, 2, 35, 'finger'), (-0.5, -0.5, 34, 1, 1, 6, 'claw'))
    m.pair('wing_%s_tip', 'wing_%s_mid', (-45, 0, 0), (-3, -3.5, -3.5, 7, 7, 7, 'arm'), (-60, -1.5, -1.5, 58, 3, 3, 'arm'), (-59, 0, 1, 59, 0, 27, 'membrane', dict(cut_back=('corner', 18, 21))), (-1, -1, 1, 2, 2, 27, 'finger'))
    m.pair('wing_%s_tip_sail', 'wing_%s_tip', (0, 0, 28), (-39, 0, 0, 39, 0, 34, 'membrane', dict(cut_back=('slant', 33))), (-1, -0.8, -0.5, 2, 2, 36, 'finger'), (-0.5, -0.5, 35, 1, 1, 6, 'claw'))
    m.pair('wing_%s_ray', 'wing_%s_tip', (-1, 0, 1), (-1, -0.9, 0, 2, 2, 44, 'finger'), turn=(0, -58, 0))
    m.pair('hook_%s', 'wing_%s_mid', (0, -3, -3), (-1.5, -12, -1.5, 3, 12, 4, 'claw'), *[(-1, -17, -1, 2, 6, 3, 'claw'), (-0.5, -21, -0.4, 1, 5, 2, 'claw')][:max(0, stage - 2)], turn=(34, 0, 0))
    if stage > 1:
        m.pair('hook_low_%s', 'wing_%s_tip', (0, -2, -2), (-1, -8, -1, 2, 8, 3, 'claw'), (-0.5, -12, -0.4, 1, 5, 2, 'claw'), turn=(40, 0, 0))
    m.pair('wing_%s_nail', 'wing_%s_tip', (-59, 0, 0), (-10, -1, -1, 11, 2, 2, 'claw'), turn=(0, 22, 0))
    ridden(m, stage)
    return m


def ridden(m, stage):
    """What those with an owner wear. Whoever sits on it is always as large, so the seat is smaller the larger the dragon."""
    of = lambda blocks: max(1, round(blocks / SIZE[stage]))
    wide, deep, back = of(7), of(9), of(5)
    thick = max(1, of(2))
    m.part('saddle_blanket', 'body', (0, -16, -6), (-8, -1, -deep / 2 - 3, 16, 1, deep + 6, 'cloth'))
    m.pair('saddle_blanket_%s', 'saddle_blanket', (-8, 0, 0), (-1, -1, -deep / 2 - 3, 1, 5, deep + 6, 'cloth'))
    m.pair('saddle_side_%s', 'saddle_blanket', (-9, 4, 0), (-4, -1, -deep / 2 - 3, 4, 1, deep + 6, 'cloth'))
    m.pair('saddle_hang_%s', 'saddle_blanket', (-13, 3, 0), (-1, 0, -deep / 2 - 3, 1, 13, deep + 6, 'cloth', dict(cut=('fringe', 2), emblem=True)))
    m.part('saddle_girth', 'body', (0, 0, -6), (-12, -12, -1.5, 24, 25, 3, 'strap', dict(inflate=0.4)))
    m.part('saddle_seat', 'saddle_blanket', (0, -1, 0), (-wide / 2, -thick, -deep / 2, wide, thick, deep, 'leather'), (-wide / 2, -thick - back + thick, deep / 2 - thick, wide, back, thick, 'leather'),
           (-max(1, wide - 2) / 2, -thick - max(1, thick), -deep / 2 - thick, max(1, wide - 2), 2 * thick, thick, 'leather'))
    m.pair('saddle_stirrup_%s', 'saddle_blanket', (-wide / 2, 0, 0), (-1, -thick, -thick / 2, 1, of(8), thick, 'strap'), (-1 - thick / 2, of(8) - thick, -of(2), max(1, thick), of(4), of(4), 'stirrup'))
    m.part('saddle_bridle', 'head', (0, 0, 0), (-4, -3.6, -19, 8, 6, 2, 'strap', dict(inflate=0.4)), (-6, -7, -2, 12, 11, 2, 'strap', dict(inflate=0.4)))
    m.pair('saddle_ring_%s', 'saddle_bridle', (-4.4, 0, -18), (-1, -1.5, -1.5, 1, 3, 3, 'metal'))
    # Of iron: over its brow, its neck, its chest, its shoulders and its rump.
    m.part('armor_head', 'head', (0, 0, 0), (-5, -8.6, -8, 10, 2, 11, 'plate', dict(motif=False)), (-2.5, -6.8, -25, 5, 2, 17, 'lames', dict(along='z')))
    for i, (on, wide_, up) in enumerate((('neck', 14, 8), ('neck_1', 12, 7), ('neck_2', 10, 6))):
        m.part('armor_neck_%d' % i, on, (0, 0, 0), (-wide_ / 2 - 1, -up - 1, -12, wide_ + 2, 8, 11, 'lames', dict(along='z', band=4)))
    m.part('armor_chest', 'body', (0, 0, 0), (-9, -8, -29, 18, 20, 2, 'plate', dict(cut=('point', 6), motif=True)))
    m.pair('armor_shoulder_%s', 'body', (-12, -4, -17), (-7.6, -4, -8, 2, 16, 15, 'plate', dict(cut=('point', 5), motif=True)))
    m.part('armor_rump', 'body', (0, 0, 0), (-11, -12.4, 14, 22, 2, 12, 'lames', dict(along='z')))
    m.pair('armor_flank_%s', 'armor_rump', (-11, -11, 14), (-1, 0, 0, 1, 11, 12, 'plate', dict(cut=('point', 5))))
    m.pair('armor_greave_%s', 'leg_front_%s_low', (0, 0, 0), (-4.5, -3.6, -5, 9, 11, 2, 'plate'))
    m.pair('armor_greave_hind_%s', 'leg_hind_%s_low', (0, 0, 0), (-4.5, -3.6, -5, 9, 11, 2, 'plate'))


RIDGE = (('neck', -7.6, -10), ('neck', -7.6, -3), ('neck_1', -6.6, -10), ('neck_1', -6.6, -3), ('neck_2', -5.6, -10), ('neck_2', -5.6, -3), ('body', -15.6, -20), ('body', -15.6, -11), ('body', -12.6, -1), ('body', -12.6, 8), ('body', -10.6, 17), ('tail', -7, 3), ('tail', -7, 11),
         ('tail_1', -5.6, 4), ('tail_1', -5.6, 12), ('tail_2', -4.6, 5), ('tail_2', -4.6, 12), ('tail_3', -3.6, 5), ('tail_3', -3.6, 12), ('tail_4', -2.6, 6))


def crest(m, tag, heights, deep, lean, wide=2):
    # Where somebody may sit there are none, while the seat needs more room than there is between two of them.
    free = {1: (-11, -1, 8), 2: (-11, -1), 3: (), 4: ()}[m.stage]
    spines(m, tag, [(on, y, z, max(2, round(high * HORNS[m.stage])), max(1, round(deep * (0.55 + 0.45 * HORNS[m.stage]))), lean) for (on, y, z), high in zip(RIDGE, heights) if high and not (on == 'body' and z in free)], min(wide, 1 + (m.stage > 1) + (m.stage > 2)))


def horn(m, name, on, at, turn, *pieces):
    """A pair of horns in pieces: (thick, long, how much it bends up and out from the one before)."""
    before = 0
    pieces = pieces[:max(2, len(pieces) - 4 + m.stage)] if len(pieces) > 2 else pieces
    pieces = [(thick, max(2, round(long_ * (0.4 + 0.6 * HORNS[m.stage]))), up, out) for thick, long_, up, out in pieces]
    for i, (thick, long_, up, out) in enumerate(pieces):
        this = name + ('_%d' % i if i else '')
        m.pair(this, on, at if i == 0 else (0, 0, before - 0.8), (-thick / 2, -thick / 2, 0 if i else -2, thick, thick, long_ + (0 if i else 2), 'horn' if i < len(pieces) - 1 else 'horn_tip'), turn=turn if i == 0 else (up, out, 0))
        on, before = this, long_


def fire_dragon(stage):
    m = old('fire_dragon', stage)
    horn(m, 'horn_%s', 'head', (-4.4, -5.6, 0), (30, -30, 0), (5, 9, 0, 0), (4, 9, -26, 16), (3, 9, -26, 18), (2, 8, -24, 16), (1, 6, -14, 8))
    horn(m, 'horn_mid_%s', 'head', (-5.4, -2.6, 1), (4, -38, 0), (3, 8, 0, 0), (2, 7, -20, 16), (1, 6, -18, 12))
    m.part('horn_nose', 'head', (0, -5, -26), (-1, -6, -1, 2, 7, 4, 'horn', dict(cut_top=('slant', 4))), turn=(-24, 0, 0))
    crest(m, 'spine', (6, 7, 7, 8, 7, 6, 10, 11, 9, 9, 8, 8, 7, 7, 6, 6, 5, 5, 4, 4), 5, 34)
    m.part('tail_blade', 'tail_5', (0, 0, 12), (-7, -1, 0, 14, 2, 15, 'spine', dict(cut_back=('point', 13), cut_front=('point', 4))), (-1, -6, 0, 2, 12, 12, 'spine', dict(cut_back=('point', 9))))
    return m


def ice_dragon(stage):
    m = old('ice_dragon', stage, 11)
    for i, (x, y, z, high, lean, roll) in enumerate(((-2.6, -6.6, 0, 17, -44, -12), (-4.8, -5, 1, 14, -58, -34), (-5.6, -2, 1, 11, -70, -62), (-5.6, 1, 0, 8, -84, -88))):  # A crown of ice.
        m.pair('crown_%s_' + str(i), 'head', (x, y, z), (-1.5, -high, -1.5, 3, high + 2, 3, 'crystal', dict(cut_top=('slant', 2))), (-0.5, -high - 5, -0.5, 1, 6, 1, 'crystal'), turn=(lean, 0, roll))
    m.part('horn_front', 'head', (0, -6, -9), (-1, -10, -1, 2, 12, 2, 'crystal', dict(cut_top=('slant', 1))), turn=(-40, 0, 0))
    m.part('beard', 'jaw', (0, 2.6, -19), *[(x, -0.5, z, 2 if high > 6 else 1, high, 2 if high > 6 else 1, 'icicle') for x, z, high in ((-1, -2, 10), (-3.4, 1.6, 7), (1.6, 2, 8), (-0.8, 5.4, 9), (-3, 8.6, 5), (2, 9.4, 5))])
    crest(m, 'crystal', (8, 10, 9, 11, 9, 7, 14, 16, 12, 13, 11, 10, 9, 9, 8, 8, 6, 6, 5, 4), 3, 28, 3)
    for i, (x, y, z, high, roll) in enumerate(((-9, -11, -19, 12, 34), (-11, -8, -12, 9, 52), (-8.4, -10, 17, 11, 36), (-9.6, -6, 23, 8, 56))):
        m.pair('shard_%s_' + str(i), 'body', (x, y, z), (-1, -high, -1, 2, high + 1, 3, 'crystal', dict(cut_top=('slant', 2))), turn=(-24, 0, -roll))
    m.part('tail_star', 'tail_5', (0, 0, 12), (-2, -2, -1, 4, 4, 13, 'crystal'))
    for i, (a, b) in enumerate(((44, 0), (-44, 0), (0, 44), (0, -44), (28, 30), (-28, -30))):
        m.part('tail_star_%d' % i, 'tail_star', (0, 0, 2), (-1, -1, 0, 2, 2, 12, 'crystal'), turn=(a, b, 0))
    return m


def venom_dragon(stage):
    m = old('venom_dragon', stage, 12)
    for on, high, long_ in (('neck_1', 15, 13), ('neck_2', 19, 14)):  # The hood.
        m.pair('hood_%s_' + on[-1], on, (-4.6, 0, -6), (-high, -7, -long_ / 2 + 0.5, high, long_, 1, 'hood', dict(cut_front=('rag', 2), cut=('rag', 3))), turn=(0, 32, 8))
        for i, y in enumerate((-6, 0, 5)):
            m.pair('hood_rib_%s_' + on[-1] + '_%d' % i, 'hood_%s_' + on[-1], (0, y, -long_ / 2), (-high - 3, -0.5, -0.6, high + 4, 1, 2, 'bone'), turn=(0, 0, (18, 0, -18)[i]))
    horn(m, 'horn_%s', 'head', (-4, -6, -2), (74, -14, 0), (4, 7, 0, 0), (3, 7, -34, 6), (2, 7, -34, 8), (1, 5, -24, 8))
    horn(m, 'horn_back_%s', 'head', (-5.4, -3, 1), (8, -30, 0), (3, 8, 0, 0), (2, 8, 22, 6), (1, 6, 20, 8))
    m.part('sac', 'jaw', (0, 3, -9), (-5, -1, -8, 10, 7, 14, 'sac'), (-3.5, 4, -5, 7, 4, 9, 'sac'))
    for i, (x, z, high) in enumerate(((-3, -20, 9), (2, -15, 12), (3, -22, 6))):  # What drips from its mouth.
        m.part('drool_%d' % i, 'jaw', (x, 1, z), (-0.5, 0, -0.5, 1, high, 1, 'drool'))
    m.pair('whisker_%s', 'head', (-4.6, -1, -27), (-0.5, 0, 0, 1, 1, 15, 'whisker'), turn=(-26, -44, 0))
    crest(m, 'fin', (8, 9, 10, 11, 11, 9, 12, 12, 9, 9, 9, 9, 8, 8, 7, 7, 6, 6, 5, 5), 6, 20, 1)
    for i, (x, y, z, size) in enumerate(((-12, -5, -18, 5), (-12, 2, -10, 4), (-12, -9, -9, 4), (-10, -4, 17, 6), (-10, 3, 22, 4))):
        m.pair('wart_%s_' + str(i), 'body', (x, y, z), (-1.6, -size / 2, -size / 2, 3, size, size, 'sac'))
    m.part('tail_club', 'tail_5', (0, 0, 12), (-5, -5, -1, 10, 10, 11, 'sac'), turn=(12, 0, 0))
    horn(m, 'tail_sting_%s', 'tail_club', (-2, -1, 9), (-12, -12, 0), (3, 7, 0, 0), (2, 8, 30, 10), (1, 6, 30, 8))
    return m


def storm_dragon(stage):
    m = old('storm_dragon', stage)
    horn(m, 'horn_%s', 'head', (-4, -6, 0), (40, -24, 0), (4, 11, 0, 0), (3, 12, -20, 8), (2, 12, -14, 6), (1, 9, -10, 4))  # Antlers.
    horn(m, 'horn_fork_%s', 'horn_%s_1', (0, 0, 4), (52, -26, 0), (2, 8, 0, 0), (1, 8, -26, 8))
    horn(m, 'horn_low_%s', 'horn_%s', (0, 0, 5), (-46, -34, 0), (2, 8, 0, 0), (1, 8, 24, 10))
    if stage > 2:
        horn(m, 'horn_top_%s', 'horn_%s_2', (0, 0, 4), (48, -14, 0), (1, 9, 0, 0), (1, 5, -20, 0))
    m.pair('fin_%s', 'head', (-6, 0, 1), (-15, -5, 0, 15, 10, 1, 'hood', dict(cut=('slant', 6), cut_front=('rag', 3))), turn=(0, 50, -10))
    m.pair('whisker_%s', 'head', (-4.6, 0, -28), (-0.5, -0.5, 0, 1, 1, 22, 'whisker'), turn=(12, -30, 0))
    crest(m, 'rod', (10, 0, 11, 0, 10, 0, 15, 17, 0, 14, 12, 0, 11, 10, 0, 9, 0, 8, 0, 6), 2, 36)
    for side, turn in (('right', -26), ('left', 26)):
        m.part('tail_fork_' + side, 'tail_5', (0, 0, 12), (-1.5, -1, -1, 3, 2, 15, 'rod'), (-0.5, -7, 2, 1, 14, 12, 'hood', dict(cut_back=('rag', 4), cut_front=('point', 5))), turn=(0, turn, 0))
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


# The same when they are old, and last the colour of what burns inside them.
OLD_COATS = {
    'fire_dragon': (((44, 36, 40), (20, 16, 20), (92, 40, 32), (104, 28, 22), (38, 32, 34), (255, 122, 30)), ((92, 22, 22), (40, 12, 16), (128, 74, 48), (60, 22, 26), (30, 26, 28), (255, 150, 40)),
                    ((84, 72, 64), (42, 34, 32), (138, 108, 82), (118, 46, 28), (28, 24, 26), (255, 100, 26))),
    'ice_dragon': (((98, 122, 150), (44, 60, 88), (170, 184, 196), (78, 106, 142), (54, 66, 92), (120, 230, 255)), ((176, 186, 194), (96, 110, 128), (208, 212, 212), (100, 126, 154), (64, 74, 96), (90, 200, 255)),
                   ((38, 52, 84), (18, 26, 48), (110, 138, 166), (50, 84, 124), (112, 130, 154), (150, 246, 255))),
    'venom_dragon': (((48, 62, 40), (22, 32, 26), (120, 116, 72), (78, 46, 76), (46, 40, 34), (176, 240, 40)), ((54, 38, 64), (26, 18, 36), (122, 118, 82), (70, 90, 42), (40, 34, 38), (206, 90, 255)),
                     ((84, 74, 50), (44, 38, 30), (134, 124, 90), (54, 76, 48), (38, 30, 28), (130, 255, 100))),
    'storm_dragon': (((34, 36, 58), (15, 16, 32), (92, 98, 122), (48, 50, 88), (120, 98, 74), (150, 210, 255)), ((22, 54, 64), (10, 28, 38), (98, 124, 124), (84, 62, 38), (104, 70, 50), (120, 255, 240)),
                     ((64, 62, 74), (30, 30, 38), (124, 122, 130), (62, 40, 92), (142, 120, 80), (196, 130, 255))),
}


def socket(p):
    """The eye, deep in the skull and round the corner of it: 1 the slit, 2 what shines, 3 the hollow."""
    if p.tag != 'skull' or not p.upright or p.face == 'back':
        return 0
    back = p.f if p.side else -1 - min(p.l, 11 - p.l)  # From the corner: to the back it grows.
    if not -3 <= back <= 5 or not 2 <= p.t <= 6:
        return 0
    if back == 1 and p.t in (3, 4):
        return 1
    if -1 <= back <= 3 and p.t == 4 or 0 <= back <= 2 and p.t == 3:
        return 2
    return 3 if -2 <= back <= 4 or p.t in (3, 4) else 0


def palette(kind, v, stage):
    return [mix(young, old_, OLD[stage]) for young, old_ in zip(COATS[kind][v], OLD_COATS[kind][v])]


def ember(kind, p, stage):
    """How much each texel shines, 0 to 1; None where it does not. The older it is, the more of what burns inside is seen."""
    hides = (4 - stage) * 0.05
    if socket(p) == 2:
        return 1
    if p.tag == 'throat':
        return 0.6 + 0.4 * dice(p.lx, p.ly, p.lz, 91)
    if p.tag == 'core':  # Hollow, and lit from inside.
        near, gap = cells(p.X / 5, p.Y / 5, p.Z / 5, 93)
        return max(0.3, 0.95 - near) if gap < 0.16 or cloud(p.X / 4, p.Y / 4, p.Z / 4, 94) > 0.6 else None
    if p.tag == 'drool':
        return 0.8 - 0.05 * p.t
    if p.tag == 'snout' and p.face == 'front' and p.l in (1, 2, 7, 8) and p.t in (1, 2):
        return 0.55
    if kind == 'fire_dragon' and p.tag in ('scale', 'belly'):
        _, gap = cells(p.X / 7, p.Y / 7, p.Z / 7, 93)
        much = cloud(p.X / 11, p.Y / 9, p.Z / 11, 94)
        return min(1, 0.4 + (much - 0.5) * 1.8) if gap < 0.075 and much > 0.5 + hides else None
    if kind == 'ice_dragon':
        if p.tag in ('crystal', 'icicle'):
            return 0.8 if p.t < 3 and dice(p.lx, p.ly, p.lz, 95) > 0.35 else None
        if p.tag == 'scale':
            _, gap = cells(p.X / 9, p.Y / 9, p.Z / 9, 93)
            return 0.5 if gap < 0.045 and cloud(p.X / 9, p.Y / 9, p.Z / 9, 94) > 0.56 + hides else None
    if kind == 'venom_dragon' and p.tag in ('sac', 'hood', 'fin'):
        near, _ = cells(p.X / 4.5, p.Y / 4.5, p.Z / 4.5, 96)
        return 0.95 - near if near < 0.3 else None
    if kind == 'storm_dragon':
        if p.tag == 'rod' and p.t < 3 or p.tag == 'horn_tip':
            return 0.9
        if p.tag in ('scale', 'membrane'):
            a, b = (p.Z, p.Y) if p.tag == 'scale' else (p.lx, p.lz)
            bolt = abs((a + 4 * abs((b / 5) % 2 - 1) + 5 * cloud(a / 14, b / 14, 1, 97)) % 24 - 11)
            return 0.8 if bolt < 0.6 and cloud(p.X / 8, p.Y / 8, p.Z / 8, 98) > 0.45 + hides else None
    return None


def coat(kind, p, v, stage):
    body, back, belly, wing, horn, light = palette(kind, v, stage)
    look = socket(p)
    if look in (1, 3):
        return (8, 6, 9) if look == 1 or p.t < 5 else shade(back, 0.3)
    hot = ember(kind, p, stage)
    if hot is not None:
        return lava(hot) if kind == 'fire_dragon' else mix(mix(light, (0, 0, 0), 0.55), light, hot * 1.5) if hot < 0.66 else mix(light, (255, 255, 250), (hot - 0.66) * 1.2)
    grit = dice(p.lx, p.ly, p.lz, 90) - 0.5
    if p.tag == 'core':
        return mix((12, 8, 12), light, 0.08 + 0.1 * cloud(p.X / 4, p.Y / 4, p.Z / 4, 94))
    if p.tag == 'bone':  # Old bone, dirty by where it comes out.
        far = (p.t if p.box.size[1] > p.box.size[0] else p.b) / 14
        return shade(mix(mix((176, 164, 138), back, 0.55), (190, 180, 156), far), 2.8 + p.light() * 0.8 + grit * 0.9)
    if p.tag in ('horn', 'rod'):
        ring = -0.8 if p.f % 3 == 0 else 0.2
        return shade(horn, 2.8 + p.light() * 0.9 + (ring if p.tag == 'horn' else 0) + grit * 0.8)
    if p.tag == 'horn_tip':
        return shade(mix(horn, (206, 194, 170), 0.35), 3 + p.light() * 0.6 + grit * 0.4)
    if p.tag == 'tooth':
        root = p.t / max(1, p.box.size[1])
        return shade(mix((204, 190, 150), (120, 84, 60), 0.55 * (1 - root) if not p.part.startswith(('fang_low', 'teeth_low')) else 0.55 * root), 3 + p.light() * 0.6 + grit * 0.5)
    if p.tag == 'claw':
        return shade(mix(horn, (18, 14, 16), 0.45), 3.2 + p.light() * 0.6 + grit * 0.4)
    if p.tag in ('crystal', 'icicle'):
        facet = 0.8 if (p.l + (p.face in ('left', 'back'))) % 2 else -0.4
        return shade(mix(mix(light, (190, 220, 244), 0.4), back, min(0.85, p.t / 13)), 3 + facet * 0.7 + p.light() * 0.4 + grit * 0.5)
    if p.tag == 'spine':
        return shade(mix(horn, light, max(0, 0.3 - p.t * 0.08)), 2.8 + p.light() * 0.8 + grit * 0.8)
    if p.tag == 'belly':
        row = math.floor(p.lz if p.box.size[2] > 5 else p.ly) % 4
        return shade(mix(belly, back, 0.25), 2.8 + p.light() * 0.6 + (-1.2 if row == 0 else 0.4 if row == 1 else 0) + grit * 0.7)
    if p.tag == 'membrane':
        near, _ = cells(p.lx / 9, 0.5, p.lz / 9, 71)
        thin = min(1, (p.f + (26 if p.part.endswith('sail') else 0)) / 60)
        torn = (0.12 + 0.2 * thin) * {1: 0, 2: 0.35, 3: 0.75, 4: 1}[stage]
        if near < torn and thin > 0.25 and dice(p.lx // 14, 0, p.lz // 14, 72) > 0.35:
            return None  # Torn.
        if torn and near < torn + 0.08 and thin > 0.25:
            return shade(back, 1.2)
        vein = abs((p.lx * 0.55 + p.lz * 0.8) % 8 - 4) < 0.5
        level = 2.3 + thin * 1.0 + (cloud(p.lx / 6, p.lz / 6, 0, 99) - 0.5) * 1.5 + grit * 0.5 - (0.9 if vein else 0) - (0.8 if p.b < 2 and p.part.endswith('sail') else 0)
        return shade(mix(wing, back, max(0, 0.7 - thin * 1.2)), level - (0.35 if p.face == 'bottom' else 0))
    if p.tag in ('hood', 'fin'):
        ribs = (p.t if p.tag == 'hood' else p.f) % 3 == 0
        return shade(wing, 2.7 + p.light() * 0.6 + (-0.7 if ribs else 0.2) + grit * 0.7)
    if p.tag == 'sac':
        return skin(p, mix(mix(light, belly, 0.7), back, 0.3), 1.4, 0)
    if p.tag == 'whisker':
        return shade(mix(belly, horn, p.f / 15), 2.8 + grit)
    if p.tag == 'chin':
        return skin(p, mix(back, body, 0.5), 1.3, -0.1)
    if p.tag == 'muzzle' and p.side and p.under == 0:
        return shade((96, 40, 44), 1.6 + grit)  # Its gums.
    if p.tag == 'snout' and p.face == 'front' and p.l in (1, 2, 7, 8) and p.t in (1, 2):
        return (8, 6, 9)
    if p.tag in ('arm', 'finger'):
        return skin(p, mix(back, body, 0.45), 1.3, 0.1)
    # A scar with three claws across the shoulder.
    if stage > 2 and p.tag == 'scale' and p.part == 'body' and p.side:
        slash = (p.lz * 0.8 + p.ly) % 5
        if slash < 0.9 and -19 < p.lz < -7 and -7 < p.ly < 5:
            return shade((126, 70, 66), 2.6 + grit)
    high = max(0, min(1, (p.Y + 26) / 34)) if p.part.startswith(('body', 'tail')) else 0.15 if p.face == 'top' else 0.6
    base = mix(back, body, 0.1 + high * 1.1)
    if cloud(p.X / 8, p.Y / 9, p.Z / 6, 89) > 0.58:
        base = mix(base, back, 0.65)
    if p.tag in ('shin', 'paw', 'ridge'):
        base = mix(back, body, 0.45)
        if p.tag == 'paw' and p.face == 'top' and p.f % 3 == 0:
            base = mix(base, back, 0.6)  # Folds of hide over its toes.
    if p.tag in ('skull', 'muzzle', 'snout', 'ridge'):  # The skin is so thin that the skull is seen.
        base = mix(base, (150, 140, 122), 0.22 if p.tag == 'ridge' else 0.1)
        return skin(p, base, 1.6, 0.2 if p.tag == 'ridge' else -0.1)
    return scales(p, base, 3, 0.05, 1.0)


def glow(kind, p, stage):
    hot = ember(kind, p, stage)
    if hot is None or hot < 0.4:
        return None
    light = OLD_COATS[kind][0][5]
    return lava(hot) if kind == 'fire_dragon' else mix(mix(light, (0, 0, 0), 0.5), mix(light, (255, 255, 250), 0.5), hot)


for _kind in KINDS:
    for _stage in STAGES:
        _name = '%s_%d' % (_kind, _stage)
        setattr(art, _name, lambda make=globals()[_kind], stage=_stage: make(stage))
        setattr(art, _name + '_coat', lambda p, v, kind=_kind, stage=_stage: coat(kind, p, v, stage))
        setattr(art, _name + '_glow', lambda p, kind=_kind, stage=_stage: glow(kind, p, stage))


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


# They hold them high over their backs, folded twice.
FOLD, MID, TIP = euler((-0.34, -0.8, 0.36), (-0.1, 0.42, 0.9)), (0, math.radians(86), 0.05), (0, math.radians(38), 0.07)


def folded():
    pose = {}
    for side, sign in (('right', 1), ('left', -1)):
        for part, turn in (('', FOLD), ('_mid', MID), ('_tip', TIP), ('_sail', (0.12, 0, 0)), ('_mid_sail', (0.04, 0, 0)), ('_tip_sail', (-0.04, 0, 0))):
            pose['wing_' + side + part] = (turn[0], turn[1] * sign, turn[2] * sign)
    return pose


def preview(kind):
    close = [art.scene('%s_%d' % (kind, stage), [(35, 12, 0, False, None), (90, 6, 1, False, None), (12, 8, 2, False, None), (35, 25, 0, True, 'iron')], 420, folded(), 3.3) for stage in STAGES]
    art.stacked(close).save('%s/dragons_%s.png' % (art.PREVIEWS, kind))
    # All of them as large as they are beside one another.
    art.stacked([art.scene('%s_%d' % (kind, stage), [(35, 12, 0, False, None), (90, 6, 0, stage > 1, None)], int(60 + 190 * SIZE[stage]), folded(), 2 * SIZE[stage]) for stage in STAGES]).save('%s/dragons_%s_sizes.png' % (art.PREVIEWS, kind))


def make(job):
    kind, stage, check = job
    mount = globals()[kind](stage)
    art.settle(mount)
    art.pack(mount)
    json.dump(art.written(mount), open('%s/mounts/%s.json' % (ASSETS, mount.kind), 'w'), separators=(',', ':'))
    for name, image in art.textures(mount).items():
        image.save('%s/textures/entity/mount/%s_%s.png' % (ASSETS, mount.kind, name), optimize=True)
    art.report(mount)
    if check:
        for part, box, part2, box2, face in art.clashes(mount):
            print('   ', mount.kind, face, part.name, box.at, box.size, '-', part2.name, box2.at, box2.size)


def main():
    kinds = [a for a in sys.argv[1:] if not a.startswith('-')] or list(KINDS)
    print('fold', [round(a, 3) for a in FOLD], [round(a, 3) for a in MID], [round(a, 3) for a in TIP])
    with multiprocessing.Pool(min(12, os.cpu_count() or 1)) as pool:
        pool.map(make, [(kind, stage, '--check' in sys.argv) for kind in kinds for stage in STAGES], 1)
    icons()
    items()
    if '--preview' in sys.argv:
        with multiprocessing.Pool(len(kinds)) as pool:
            pool.map(preview, kinds, 1)


if __name__ == '__main__':
    main()
