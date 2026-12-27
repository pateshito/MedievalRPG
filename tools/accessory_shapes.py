"""How the accessories look when they are worn: boxes, in model pixels, over a person of the size of the game's (see accessory_art.py).

The bones are those of client/TrinketLayer.java:
  head, body     as in the game, with the head from y -8 to 0 and the body from 0 to 12; what is worn touches their surface
  hand           the forearm of each hand, centred: 4 wide, the hand ends at y 10
  wrist          the same, only of the left arm
  finger         the same, of the hand that has the ring
  hip            what hangs from the belt, and swings: from its knot down
  cape           what falls from the shoulders, and flies: from the neck down and back
Each box is (x, y, z, w, h, d, paint, more...): the paint is a material and {front} rows of letters over its front, {glow} light of its own.
"""
SHAPES = {}
BARE = set()  # Those that cover the hair and what grows on the head.


def shape(name, *parts, covers=False):
    SHAPES[name] = parts
    if covers:
        BARE.add(name)


def part(bone, *boxes, turn=(0, 0, 0), pivot=(0, 0, 0)):
    return dict(bone=bone, boxes=boxes, turn=turn, pivot=pivot)


def box(x, y, z, w, h, d, paint, **more):
    return dict(at=(x, y, z), size=(w, h, d), paint=paint, **more)


def mirror(*boxes):
    """The same on both sides."""
    out = []
    for b in boxes:
        x, y, z = b['at']
        out += [b, dict(b, at=(-x - b['size'][0], y, z))]
    return out


# ---- hats

def band(y, h, paint, r=4.4, t=0.8):
    """A ring around the head."""
    return [box(-r, y, -r, 2 * r, h, t, paint), box(-r, y, r - t, 2 * r, h, t, paint), *mirror(box(-r, y, -r + t, t, h, 2 * r - 2 * t, paint))]


shape('straw_hat', part('head', box(-7, -7.2, -7, 14, 1, 14, 'straw'), box(-4.2, -10.6, -4.2, 8.4, 3.6, 8.4, 'straw'), box(-4.4, -8.4, -4.4, 8.8, 1.2, 8.8, 'red'),
                        box(4.2, -8.8, -1.2, 0.8, 1.8, 2, 'red')), covers=True)
shape('explorer_hat', part('head', box(-5.6, -7.4, -6.6, 11.2, 0.9, 13.2, 'leather'), *mirror(box(-6.2, -9, -5.6, 0.9, 2.2, 11.2, 'leather')),
                           box(-4.1, -11, -4.1, 8.2, 3.8, 8.2, 'leather'), box(-4.3, -8.6, -4.3, 8.6, 1.3, 8.6, 'dark'), box(-1, -9, -4.8, 2, 2, 0.6, 'gold'),
                           box(-1, -11.4, -3.6, 2, 0.6, 7.2, 'dark')), covers=True)
flowers = []
for i, (x, z) in enumerate([(-3.6, -5), (-1, -5.2), (1.7, -5), (4, -3), (4.2, -0.4), (4, 2.2), (2, 3.9), (-0.8, 4.1), (-3.4, 3.9), (-5.6, 2), (-5.8, -0.6), (-5.6, -3.2)]):
    paint = ('red', 'yellow', 'white', 'pink', 'blue')[i % 5]
    y = -7.9 + (i % 2) * 0.5
    flowers += [box(x, y, z, 1.8, 1.8, 1.4, paint, front=('.o.', 'oyo', '.o.') if paint != 'yellow' else None)]
shape('flower_crown', part('head', *band(-7.4, 1.3, 'leaf'), *flowers))
shape('feathered_cap', part('head', box(-4.4, -9.4, -4.4, 8.8, 3.2, 8.8, 'leaf'), box(-3.6, -10.8, -2.8, 7.2, 1.6, 7, 'leaf'), box(-3.4, -7.4, -7.6, 6.8, 0.9, 3.4, 'leaf'),
                            box(-4.6, -7.4, -4.6, 9.2, 1.2, 9.2, 'leather')),
      part('head', box(0, -7, -1, 0.6, 7, 2, 'red'), box(-0.1, -7.6, -0.4, 0.7, 2, 1, 'white'), pivot=(4.6, -7.2, -1.4), turn=(-0.65, 0, 0.18)), covers=True)
shape('monocle', part('head', box(-3.5, -5.2, -4.9, 3, 3, 0.7, 'gold', front=('ggg', 'gFg', 'ggg')), box(-3.9, -3.2, -4.7, 0.5, 4.2, 0.5, 'gold')))
spikes = []
for x, z, h in [(-4.5, -4.5, 3.4), (-1, -4.6, 4.4), (3.5, -4.5, 3), (-4.6, -0.6, 2.8), (3.6, -0.6, 1.2), (-4.5, 3.5, 3), (-0.6, 3.6, 3.6), (3.5, 3.5, 2.4)]:
    spikes.append(box(x, -7.4 - h, z, 1.1 if x != -1 else 2, h, 1.1, 'black'))
shape('fallen_crown', part('head', *band(-8, 2, 'black', 4.6, 0.9), *band(-6.6, 0.6, 'gold', 4.7, 0.9), *spikes, box(-1, -9.4, -5, 2, 2, 0.8, 'purple', glow=True),
                           *mirror(box(-3.9, -7.6, -5, 1.1, 1.1, 0.6, 'purple', glow=True))))
shape('plague_mask', part('head', box(-4.2, -6.4, -4.9, 8.4, 6, 1.2, 'hide'), box(-1.4, -4, -8.4, 2.8, 2.4, 3.6, 'hide'), box(-0.9, -3.3, -10.8, 1.8, 1.7, 2.5, 'hide'),
                          *mirror(box(-3.6, -6.1, -5.5, 2.4, 2.4, 0.9, 'gold', front=('gGg', 'Gvg', 'ggg')), box(-3, -5.5, -5.7, 1.2, 1.2, 0.5, 'venom', glow=True),
                                  box(-4.5, -5.2, -4, 0.6, 1, 8, 'dark')),
                          box(-5.8, -7.6, -5.8, 11.6, 0.8, 11.6, 'black'), box(-4.2, -10.6, -4.2, 8.4, 3.2, 8.4, 'black'), box(-4.4, -8.4, -4.4, 8.8, 1, 8.8, 'purple')), covers=True)


# ---- necklaces

def chain(paint, t=0.6, y=3.4):
    """Around the neck and down to the middle of the chest."""
    return [part('body', *mirror(box(-3.3, -0.4, -2.3, t, 0.7, 4.8, paint)), box(-3.3, -0.3, 2, 6.6, 0.7, t, paint)),
            part('body', box(-0.3, 0, -0.4, t, y + 1.2, 0.5, paint), pivot=(-3, -0.2, -2.1), turn=(0, 0, -0.68)),
            part('body', box(-0.3, 0, -0.4, t, y + 1.2, 0.5, paint), pivot=(3, -0.2, -2.1), turn=(0, 0, 0.68))]


shape('healing_pendant', *chain('silver'), part('body', box(-1.6, 2.8, -2.9, 3.2, 3.2, 0.8, 'white', front=('www', 'www', 'www')), box(-0.5, 3.1, -3.1, 1, 2.6, 0.4, 'red'),
                                               box(-1.3, 3.9, -3.1, 2.6, 1, 0.4, 'red')))
teeth = [box(x, y, -2.9, 0.8, h, 0.8, 'bone') for x, y, h in [(-2.9, 0.9, 1.6), (-1.8, 2.1, 2), (-0.4, 3.2, 2.8), (1, 2.1, 2), (2.1, 0.9, 1.6)]]
shape('tooth_necklace', *chain('leather'), part('body', *teeth, box(-1.3, 3, -2.8, 0.8, 0.8, 0.8, 'red'), box(0.5, 3, -2.8, 0.8, 0.8, 0.8, 'red')))
pearls = [box(x, y, -2.95, 1, 1, 1, 'pearl') for x, y in [(-3.4, 0), (-2.7, 1.1), (-1.8, 2.1), (0.8, 2.1), (1.7, 1.1), (2.4, 0)]] + [box(-0.7, 2.7, -3.2, 1.4, 1.4, 1.2, 'pearl')]
shape('pearl_necklace', part('body', *mirror(box(-3.4, -0.5, -2, 0.9, 0.9, 0.9, 'pearl'), box(-3.4, -0.5, -0.5, 0.9, 0.9, 0.9, 'pearl'), box(-3.4, -0.5, 1, 0.9, 0.9, 0.9, 'pearl')),
                             *[box(x, -0.4, 2.1, 0.9, 0.9, 0.9, 'pearl') for x in (-2.4, -1, 0.3, 1.6)], *pearls))
shape('sun_amulet', *chain('gold'), part('body', box(-1.1, 3, -3.1, 2.2, 2.2, 0.9, 'amber', glow=True), box(-0.4, 2, -2.8, 0.8, 4.2, 0.5, 'gold'), box(-2.1, 3.7, -2.8, 4.2, 0.8, 0.5, 'gold')),
      part('body', box(-1.4, -1.4, -0.3, 2.8, 2.8, 0.5, 'gold'), pivot=(0, 4.1, -2.5), turn=(0, 0, 0.785)))
shape('moon_amulet', *chain('silver'), part('body', box(-1.8, 2.6, -2.9, 3.6, 3.6, 0.7, 'silver', front=('.ss.', 'ss..', 'ss..', '.sss'), cut=True), box(0.3, 3.6, -3, 0.9, 0.9, 0.6, 'frost', glow=True)))
shape('everflame_pendant', *chain('gold', 0.8), part('body', box(-1.3, 2.7, -3.5, 2.6, 2.4, 1.4, 'ember', glow=True), box(-0.8, 5.1, -3.3, 1.6, 1, 1.1, 'ember', glow=True),
                                               box(-1.7, 2.4, -3.2, 3.4, 0.7, 1.2, 'gold'), *mirror(box(-1.8, 3, -3.2, 0.6, 1.8, 1.1, 'gold'))))
shape('guild_medal', part('body', *mirror(box(-3.4, -0.4, -2.3, 1.2, 0.6, 4.7, 'blue'))),
      part('body', box(-0.6, 0, -0.4, 1.2, 4.4, 0.5, 'blue'), pivot=(-2.8, -0.2, -2.1), turn=(0, 0, -0.6)),
      part('body', box(-0.6, 0, -0.4, 1.2, 4.4, 0.5, 'blue'), pivot=(2.8, -0.2, -2.1), turn=(0, 0, 0.6)),
      part('body', box(-1.7, 3.2, -3, 3.4, 3.4, 0.8, 'gold', front=('gGg', 'GrG', 'gGg')), box(-0.6, 4.3, -3.2, 1.2, 1.2, 0.4, 'red')))
shape('bone_trophy', *chain('leather'), part('body', box(-1.5, 2.6, -3.5, 3, 2.3, 1.6, 'bone', front=('ttt', 'ktk')), box(-0.9, 4.8, -3.4, 1.8, 1, 1.3, 'bone', front=('tkt',))),
      part('body', box(-2.8, -0.4, -0.3, 5.6, 0.8, 0.6, 'bone'), pivot=(0, 4.2, -2.4), turn=(0, 0, 0.6)), part('body', box(-2.8, -0.4, -0.3, 5.6, 0.8, 0.6, 'bone'), pivot=(0, 4.2, -2.4), turn=(0, 0, -0.6)))


# ---- bracelets

def cuff(paint, y=4.2, h=1.9, out=0, **more):
    return box(-2 - out, y, -2 - out, 4 + 2 * out, h, 4 + 2 * out, paint, **more)


shape('archer_bracer', part('wrist', cuff('leather', 3.4, 5), cuff('dark', 4.2, 0.6, 0.15), cuff('dark', 7, 0.6, 0.15), box(-0.5, 3.8, -2.35, 1, 4.2, 0.4, 'silver')))
shape('spiked_bracelet', part('wrist', cuff('dark', 4, 2.6), cuff('iron', 4, 0.5, 0.12), cuff('iron', 6.1, 0.5, 0.12),
                              *[box(x, 4.8, z, w, 0.9, d, 'silver') for x, z, w, d in ((2, -1.5, 1.5, 0.9), (2, 0.6, 1.5, 0.9), (-1.6, -3.4, 0.9, 1.5), (0.6, -3.4, 0.9, 1.5), (-1.6, 2, 0.9, 1.4), (0.6, 2, 0.9, 1.4))]))
shape('gladiator_bracelet', part('wrist', cuff('bronze', 3.4, 4.2, 0.1), cuff('gold', 3.3, 0.7, 0.3), cuff('gold', 7.1, 0.7, 0.3), box(-1, 4.5, -2.7, 2, 2, 0.7, 'red'), box(2, 4.5, -1, 0.6, 2, 2, 'gold')))
shape('festival_bracelet', part('wrist', cuff('red', 4.2, 0.7), cuff('yellow', 4.9, 0.7, 0.1), cuff('blue', 5.6, 0.7), *[box(x, 4.4, z, 1.1, 1.1, 1.1, c) for x, z, c in ((-1.5, -2.8, 'yellow'), (0.5, -2.8, 'pink'), (1.9, -0.6, 'leaf'))],
                                box(2, 6, -0.8, 0.4, 2.8, 0.7, 'red'), box(2, 6, 0.3, 0.4, 2.2, 0.7, 'yellow')))
shape('storm_bracelet', part('wrist', cuff('silver', 3.8, 2.8), cuff('navy', 4.6, 1.1, 0.15), box(-0.9, 4.2, -2.9, 1.8, 1.8, 0.9, 'frost', glow=True), box(2, 4.2, -0.9, 0.8, 1.8, 1.8, 'frost', glow=True)))
shape('claw_bracelet', part('wrist', cuff('fur', 3.6, 2.6, 0.35), cuff('red', 6.1, 0.6, 0.1)),
      *[part('wrist', box(0, 0, 0, 0.9, 3.8, 0.8, 'bone'), box(0.1, 3.4, 0.4, 0.7, 1.4, 0.7, 'bone'), pivot=(2.2, 6, z), turn=(0, 0, -0.12)) for z in (-1.7, -0.4, 0.9)])


# ---- gloves

def glove(paint, cuffed, *more, out=0.0):
    return part('hand', box(-2 - out, 6.3, -2 - out, 4 + 2 * out, 3.9 + out, 4 + 2 * out, paint), box(-2.25 - out, 5.1, -2.25 - out, 4.5 + 2 * out, 1.4, 4.5 + 2 * out, cuffed), *more)


shape('gardener_gloves', glove('leaf', 'straw', box(-1, 7.4, -2.3, 2, 1.6, 0.4, 'yellow', front=('.o.', 'oyo'))))
shape('boxing_gloves', glove('red', 'white', box(-2.7, 7, -2.7, 5.4, 3.6, 5.4, 'red'), box(-1.4, 6, -3, 2.8, 1.2, 1, 'red')))
shape('thief_gloves', glove('black', 'dark', box(-2.1, 7.4, -2.25, 4.2, 0.6, 4.5, 'dark'), box(-0.5, 5.4, -2.6, 1, 0.8, 0.5, 'silver')))
shape('builder_gloves', glove('leather', 'straw', box(-2.2, 8, -2.2, 4.4, 0.7, 4.4, 'dark'), box(-1.2, 6.5, -2.4, 2.4, 1.2, 0.5, 'iron')))
shape('molten_gloves', glove('black', 'black', *[box(x, 6.6, z, w, 3, d, 'ember', glow=True) for x, z, w, d in ((-1.3, -2.15, 0.6, 4.3), (0.6, -2.15, 0.6, 4.3), (-2.15, -0.5, 4.3, 0.7))],
                             box(-2.35, 5.5, -2.35, 4.7, 0.5, 4.7, 'ember', glow=True), *[box(x, 8.2, -2.8, 0.9, 0.9, 0.8, 'black') for x in (-1.9, -0.45, 1)]))
shape('silk_gloves', glove('purple', 'web', box(-2.15, 6.5, -2.15, 4.3, 3.6, 4.3, 'web', front=('w..w', '.ww.', '.ww.', 'w..w'), cut=True), box(-0.6, 5.2, -2.7, 1.2, 1.2, 0.6, 'red')))


# ---- rings: around one finger, with what is on it in front

def ring(metal, *gem):
    return part('finger', box(-1.05, 8.1, -2.35, 1.3, 1, 4.7, metal), *gem)


def gem(paint, s=1.3, **more):
    return box(-0.4 - s / 2, 8.6 - s / 2, -2.9, s, s, 0.8, paint, **more)


shape('ember_ring', ring('gold', gem('ember', 1.6, glow=True)))
shape('frost_ring', ring('silver', gem('frost', 1.5, glow=True), box(-0.7, 7.3, -2.8, 0.6, 2.6, 0.5, 'white')))
shape('venom_ring', ring('black', gem('venom', 1.6, glow=True)))
shape('blood_ring', ring('black', gem('red', 1.5), box(-0.7, 9.2, -2.7, 0.6, 0.8, 0.5, 'red')))
shape('miner_ring', ring('iron', gem('stone', 1.7), box(-0.7, 8.3, -3.1, 0.6, 0.6, 0.4, 'frost')))
shape('fisher_ring', ring('silver', gem('blue', 1.4), box(-1.5, 8.3, -2.8, 0.6, 0.6, 0.5, 'pearl')))
shape('piglin_ring', ring('gold', box(-1.25, 7.9, -2.45, 1.7, 1.4, 4.9, 'gold'), box(-1.1, 8.2, -2.8, 1.4, 0.8, 0.5, 'gold', front=('gkg',))))
shape('signet_ring', ring('gold', box(-1.4, 7.6, -2.9, 2, 2, 0.8, 'gold'), box(-0.9, 8.1, -3.1, 1, 1, 0.4, 'red')))
shape('giant_ring', ring('stone', box(-1.5, 7.6, -2.6, 2.2, 1.9, 5.2, 'stone'), box(-0.9, 8.1, -2.8, 1, 0.9, 0.4, 'amber', glow=True)))


# ---- charms

def hung(paint, *boxes, knot='leather'):
    return part('hip', box(-0.25, -0.4, -0.25, 0.5, 1.6, 0.5, knot), *boxes)


shape('rabbit_charm', hung('', box(-0.8, 1.2, -0.7, 1.6, 2.6, 1.4, 'fur'), box(-1, 3.6, -1.4, 2, 1.1, 2.2, 'white'), box(-0.9, 1, -0.8, 1.8, 0.7, 1.6, 'gold')))
shape('cloud_feather', hung('', box(-0.2, 1, -0.2, 0.4, 5.4, 0.4, 'white')), part('hip', box(-1, 0, -0.15, 2, 4.4, 0.3, 'frost', front=('.w.', 'www', 'www', 'wfw', '.f.'), cut=True), pivot=(0, 1.8, -0.2), turn=(0, 0.3, 0.08)))
shape('champion_relic', hung('', box(-1.4, 1.2, -0.5, 2.8, 3.2, 1, 'silver', front=('sss', 'sgs', '.g.')), box(-0.4, 1.7, -0.8, 0.8, 1.8, 0.5, 'gold', glow=True)))
shape('lucky_coin', hung('', box(-1.3, 1.2, -0.3, 2.6, 2.6, 0.7, 'gold', front=('gGg', 'GkG', 'gGg'))))
shape('hourglass', hung('', box(-1.1, 1.1, -1.1, 2.2, 0.6, 2.2, 'gold'), box(-0.8, 1.7, -0.8, 1.6, 1.4, 1.6, 'frost'), box(-0.4, 3, -0.4, 0.8, 0.5, 0.8, 'amber'), box(-0.8, 3.4, -0.8, 1.6, 1.4, 1.6, 'amber'),
                        box(-1.1, 4.7, -1.1, 2.2, 0.6, 2.2, 'gold')))
shape('echo_charm', hung('', box(-0.7, 1.2, -0.6, 1.4, 3.4, 1.2, 'teal'), box(-0.3, 1.8, -0.75, 0.6, 2.4, 0.4, 'cyan', glow=True), box(-0.4, 4.4, -0.4, 0.8, 1, 0.8, 'teal')))
shape('leaf_brooch', part('body', box(-0.9, -1.3, -0.4, 1.8, 2.6, 0.5, 'leaf'), box(-0.2, -1.8, -0.6, 0.5, 3.8, 0.4, 'gold'), pivot=(2.5, 2.2, -2.3), turn=(0, 0, 0.6)))
shape('goblin_firecracker', hung('', box(-1.8, 1.2, -0.6, 1.1, 3.2, 1.1, 'red'), box(-0.55, 1.2, -0.6, 1.1, 3.2, 1.1, 'red'), box(0.7, 1.2, -0.6, 1.1, 3.2, 1.1, 'red'), box(-1.9, 2.4, -0.75, 3.8, 0.7, 1.4, 'yellow'),
                                 box(0.9, 0.5, -0.2, 0.5, 0.8, 0.5, 'ember', glow=True)))
shape('pocket_magnet', hung('', box(-1.4, 1.1, -0.5, 2.8, 1, 1, 'red'), *mirror(box(-1.4, 2, -0.5, 1, 1.6, 1, 'red'), box(-1.4, 3.5, -0.5, 1, 0.9, 1, 'silver')), box(-0.5, 0.7, -0.7, 1, 1, 1.4, 'bronze')))
shape('soul_lantern', hung('', box(-1.1, 1.1, -1.1, 2.2, 0.6, 2.2, 'iron'), box(-0.8, 1.7, -0.8, 1.6, 2.2, 1.6, 'cyan', glow=True), *mirror(box(-1.05, 1.6, -1.05, 0.4, 2.4, 0.4, 'iron'), box(-1.05, 1.6, 0.65, 0.4, 2.4, 0.4, 'iron')),
                           box(-1.1, 3.8, -1.1, 2.2, 0.6, 2.2, 'iron'), knot='iron'))
shape('tide_conch', hung('', box(-1.1, 1.2, -0.9, 2.2, 1.8, 1.8, 'pink'), box(-0.8, 2.9, -0.7, 1.6, 1.2, 1.4, 'pearl'), box(-0.4, 4, -0.4, 0.8, 1.1, 0.8, 'pink'), box(0.7, 1.5, -1.1, 0.8, 1.8, 1.2, 'pearl')))


# ---- over the clothes

shape('scaffold_harness', part('body', *[b for z in (-2.3, 1.9) for b in mirror(box(-3.1, 0, z, 1.1, 10.4, 0.5, 'leather'))], *mirror(box(-3.1, -0.4, -2.3, 1.1, 0.6, 4.6, 'leather')),
                               box(-3.1, 4, -2.4, 6.2, 1.1, 0.5, 'leather'), box(-3.1, 4, 1.9, 6.2, 1.1, 0.5, 'leather'), box(-1, 3.5, -2.8, 2, 2, 0.6, 'gold', front=('ggg', 'gkg', 'ggg')),
                               box(-4.15, 9.4, -2.3, 8.3, 1.4, 4.6, 'leather'), *mirror(box(-3, 9.2, -2.7, 1, 1.8, 0.6, 'iron')), box(-0.8, 3.4, 2.3, 1.6, 2.4, 0.7, 'iron')))
shape('fur_mantle', part('body', box(-6.6, -1, -3, 13.2, 2.4, 6, 'fur'), box(-4.8, 1.2, -3, 9.6, 2, 6, 'fur'), box(-3.4, 3, -2.8, 6.8, 1.6, 5.8, 'fur'), box(-2.2, 4.4, -2.6, 4.4, 1.4, 0.8, 'fur'), box(-0.9, 0.4, -3.4, 1.8, 1.6, 0.7, 'bone'),
                         box(-4.6, 3, 1.8, 9.2, 5, 1.2, 'fur')))
crest = ('nnnnnn', 'nnnnnn', 'nwnnwn', 'nwwwwn', 'nnwwnn', 'nnwwnn', 'nnwwnn', 'nwwwwn', 'nnnnnn', 'nnnnnn', 'yyyyyy', 'nnnnnn')
shape('militia_tabard', part('body', box(-3, 0, -2.45, 6, 12, 0.5, 'blue', front=crest), box(-3, 0, 2, 6, 12, 0.5, 'blue'), *mirror(box(-3, -0.35, -2.4, 1.6, 0.5, 4.8, 'blue'))),
      part('body', box(-3, 12, -2.6, 6, 3.4, 0.5, 'blue', front=('nnnnnn', 'yyyyyy', 'y.yy.y'), cut=True), box(-3, 12, 2.1, 6, 3.4, 0.5, 'blue', cut=True)))
shape('forge_apron', part('body', box(-3.2, 1.6, -2.5, 6.4, 10.4, 0.5, 'leather'), box(-3.6, 11.8, -2.7, 7.2, 4, 0.5, 'leather'), *mirror(box(-2.6, -0.3, -2.4, 0.8, 2.2, 0.5, 'dark'), box(-2.6, -0.4, -2.4, 0.8, 0.5, 4.8, 'dark')),
                          box(-4.1, 9.4, -2.25, 8.2, 0.9, 4.5, 'dark'), box(-2, 7, -2.9, 4, 3, 0.5, 'dark'), box(-1.4, 5.4, -3.1, 0.7, 3.4, 0.5, 'bronze'), box(-2.1, 4.8, -3.3, 2.1, 1.1, 0.8, 'iron'),
                          box(0.7, 5.8, -3, 0.6, 2, 0.5, 'iron'), box(-0.8, 2.6, -2.8, 1.6, 1.6, 0.5, 'ember', glow=True)))
coat = ('ny....yn', 'nny..ynn', 'nnyyyynn', 'nngnngnn', 'nnynnynn', 'nngnngnn', 'nnynnynn', 'nngnngnn', 'nnynnynn', 'nnnnnnnn', 'nnnnnnnn', 'nnnnnnnn')
shape('captain_coat', part('body', box(-4.05, -0.1, -2.2, 8.1, 12.1, 4.4, 'navy', front=coat, cut=True), box(-4.3, 12, -2.4, 2.9, 4.4, 0.7, 'navy'), box(1.4, 12, -2.4, 2.9, 4.4, 0.7, 'navy'),
                           box(-4.3, 12, 1.8, 8.6, 5, 0.7, 'navy'), box(-4.3, 16, 1.9, 8.6, 0.7, 0.8, 'gold'), *mirror(box(-7.4, -1.1, -2, 3.8, 0.9, 4, 'gold'), box(-7.7, -0.4, -1.9, 0.6, 1.5, 3.8, 'gold')),
                           *mirror(box(-3.4, -1, -2.6, 2, 1.8, 1, 'navy')), box(-4.2, 9, -2.35, 8.4, 1.2, 4.7, 'red')))
shape('troll_hide', part('body', box(-4.1, 1.6, -2.3, 8.2, 7, 4.6, 'troll'), box(-1, -0.4, -2.4, 5.2, 2.4, 4.8, 'troll'), box(-3.6, 8.4, -2.4, 2.6, 1.8, 4.8, 'troll'), box(1.6, 8.4, -2.4, 2, 2.4, 4.8, 'troll'),
                         *[box(x, y, -2.6, 0.6, 1.4, 0.4, 'bone') for x, y in ((-1.8, 3), (-0.4, 4), (1, 5))], *[box(3.4 + i * 1.3, -1.8 - (i == 1) * 0.6, z, 0.9, 1.8 + (i == 1) * 0.6, 0.9, 'bone') for i in range(3) for z in (-1.2, 0.6)],
                         box(3, -0.6, -2.4, 4.4, 1.8, 4.8, 'troll')))


# ---- capes

def cape(paint, rows=None, h=17, collar=None, clasp='gold', cut=False):
    w = 10
    return [part('cape', box(-w / 2, 0, 0, w, h, 0.7, paint, back=rows, cut=cut)),
            part('body', box(-4.5, -0.8, -2.5, 9, 1.3, 5.2, collar or paint), box(-3.6, -0.4, -2.9, 1.3, 1.3, 0.6, clasp), box(2.3, -0.4, -2.9, 1.3, 1.3, 0.6, clasp), box(-2.4, 0, -2.75, 4.8, 0.4, 0.4, clasp))]


shape('travelers_cloak', *cape('leaf', None, 17, None, 'bronze'))
feathers = ('ffffffffff',) * 3 + ('fwffwwffwf', 'ffffffffff', 'wffwffwffw', 'ffffffffff', 'fwffwwffwf', 'ffffffffff', 'wffwffwffw', 'ffffffffff', 'fwffwwffwf', 'ffffffffff', 'wffwffwffw', 'fw.fwwf.wf', '.w..ww..w.')
shape('gliding_cape', *cape('sky', feathers, 16, 'white', 'silver', cut=True))
stars = ('pppppppppp', 'pppppppppp', 'pppwpppppp', 'ppppppppWp', 'pppppppppp', 'pWppWWpppp', 'pppWWpppwp', 'pppWWppppp', 'pppWWWpppp', 'ppppWWWWpp', 'ppppppWppp', 'ppwppppppp', 'pppppppwpp', 'pppppppppp', 'pwpppppppp',
         'pppppWpppp', 'p.pp.ppp.p')
shape('night_cloak', *cape('purple', stars, 17, 'black', 'silver', cut=True))
crown = ('yyyyyyyyyy', 'rrrrrrrrrr', 'rrrrrrrrrr', 'rryrrrryrr', 'rrrryyrrrr', 'ryrryyrryr', 'ryryyyyryr', 'ryyyyyyyyr', 'rryyrryyrr', 'rryyyyyyrr', 'rrrrrrrrrr', 'rryyyyyyrr', 'rrrrrrrrrr', 'yyyyyyyyyy', 'rrrrrrrrrr',
        'rr.rrrr.rr', 'r...rr...r')
shape('war_cape', *cape('red', crown, 17, 'fur', 'gold', cut=True))


# ---- belts

def belt(paint, *more, y=9.5, h=1.7):
    return part('body', box(-4.1, y, -2.15, 8.2, h, 4.3, paint), *more)


buckle = box(-1.1, 9.2, -2.7, 2.2, 2.3, 0.7, 'gold', front=('ggg', 'gkg', 'ggg'))
shape('coin_pouch', part('hip', box(-1.5, 0.6, -1, 3, 3, 1.8, 'leather'), box(-0.9, -0.2, -0.7, 1.8, 0.9, 1.3, 'leather'), box(-1.1, 0.4, -0.9, 2.2, 0.5, 1.7, 'gold')))
shape('potion_belt', belt('leather', buckle, *[b for x, c in ((-3.7, 'red'), (-2.4, 'venom'), (1.5, 'cyan'), (2.8, 'pink')) for b in
                                               (box(x, 9.9, -2.95, 1, 1.7, 1, c, glow=True), box(x + 0.2, 9.1, -2.75, 0.6, 0.8, 0.6, 'straw'))], box(-3.8, 10.2, -3.05, 2.6, 0.5, 1.2, 'dark'), box(1.4, 10.2, -3.05, 2.6, 0.5, 1.2, 'dark')))
shape('champion_belt', belt('dark', box(-2.4, 8.6, -2.9, 4.8, 3.6, 0.9, 'gold', front=('gGGGg', 'GgrgG', 'GgrgG', 'ggGgg')), box(-0.8, 9.6, -3.2, 1.6, 1.6, 0.6, 'red', glow=True), *mirror(box(-4.3, 9, -1.4, 0.6, 2.7, 2.8, 'gold')), h=2))
shape('rider_belt', belt('leather', *mirror(box(-1.4, 9, -2.75, 0.8, 2.6, 0.7, 'iron')), box(-1.4, 9, -2.75, 2.8, 0.8, 0.7, 'iron'), *mirror(box(-3.4, 11, -2.3, 0.8, 2.6, 0.5, 'leather'), box(-3.7, 13.2, -2.5, 1.4, 1.2, 0.8, 'iron'))))
shape('runner_sash', belt('red', box(2.4, 9.2, -2.9, 1.9, 2.2, 1.2, 'red'), h=2), part('body', box(-0.7, 0, -0.3, 1.5, 5.4, 0.5, 'red'), box(-0.7, 5, -0.35, 1.5, 0.8, 0.6, 'yellow'), pivot=(3.2, 11, -2.6), turn=(0, 0, -0.18)),
      part('body', box(-0.7, 0, -0.3, 1.4, 4.2, 0.5, 'red'), box(-0.7, 3.8, -0.35, 1.4, 0.8, 0.6, 'yellow'), pivot=(3.6, 11, -2.2), turn=(0, 0, -0.42)))
shape('innkeeper_spoon', belt('leather', buckle), part('hip', box(-0.35, -0.6, -0.35, 0.7, 4.4, 0.6, 'wood'), box(-1.2, 3.6, -1, 2.4, 1.9, 1.8, 'wood'), box(-0.8, 3.5, -0.6, 1.6, 0.4, 1, 'dark')))
plates = [box(x, 9.1, -2.85, 1.8, 2.5, 0.8, 'stone') for x in (-3.9, -1.9, 0.1, 2.1)] + [box(x + 0.6, 9.6, -3, 0.6, 1.5, 0.4, 'cyan', glow=True) for x in (-3.9, -1.9, 0.1, 2.1)]
shape('rune_belt', belt('leather', *plates, *mirror(box(-4.5, 9.1, -1, 0.7, 2.5, 2, 'stone')), box(-1, 9.1, 2, 2, 2.5, 0.8, 'stone')))
