"""How each class wears an armour as a look: the boxes over its clothes and the pictures of every kind of armour.

A look is made of three things. The class gives the shape of each piece (LOOKS), the armour gives how its surface is worked
and an ornament (MOTIFS), and its palette gives the colours. The boxes are written for a human body; the game fits them to
every race (client/model/ArmorLooks.java), so nothing here depends on the race. It writes:

  assets/medievalrpg/armor_looks.json                 boxes, palettes and which armour is of which kind
  assets/medievalrpg/textures/entity/looks/<kind>.png tones, not colours: red is how light, green which colour of the palette

The people of the story (FIGURES) wear looks of their own, not those of a class. What only they use has a place just in the
pictures of their kind, so changing it leaves the pictures of every other kind alone.

Run from the project root: python3 tools/armor_looks.py
"""
import json, math, os, random, zlib
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/medievalrpg')
SIZE = 256
HEIGHT = 208
STRETCH = .6  # How far the picture of a box of the special classes may be from its size.
METAL, TRIM, CLOTH, LEATHER, GEM, BONE = range(6)  # The colours of a palette. The cloth is the one the player dyed.

LOOKS = {}
current = None
# Those of the story who are not dressed as any class: their look and their kind of armour have the same name.
FIGURES = ('corrector', 'chronicler')
# The classes that only some races can take. Anybody can wear their looks.
SPECIALS = ('necromancer', 'plague_alchemist', 'beast_master', 'colossus', 'rune_guardian', 'moon_dancer', 'totem_shaman', 'monster_hunter')


def look(job, slot, keeps=False, closed=False):
    """Starts a piece. {keeps}: the hat, the hood or the cape of the class stay under it. {closed}: it covers the nose."""
    global current
    current = LOOKS.setdefault(job, {}).setdefault(slot, {'keeps': keeps, 'closed': closed, 'boxes': []})['boxes']


def box(bone, x, y, z, w, h, d, role, turn=None, at=None, side='both', face=False):
    """In pixels of a human: the head goes from y -8 to 0 and x and z from -4 to 4; the body from 0 to 12, 8 wide and 4 deep;
    the limbs from 0 to 12 around their own middle, the right one, whose outer side is -x. With {at}, the box is
    relative to that point and turns {turn} degrees around it. {face}: it goes over the face, further out if the jaw is."""
    current.append({'bone': bone, 'box': [x, y, z, w, h, d], 'role': role, 'turn': turn, 'at': at, 'side': side, 'face': face})


def pair(bone, x, y, z, w, h, d, role, turn=None, at=None):
    """A box of the head or the body and its reflection."""
    box(bone, x, y, z, w, h, d, role, turn, at, 'right')
    box(bone, x, y, z, w, h, d, role, turn, at, 'left')


def shell(bone, top, bottom, grow, role):
    half, deep = 4, 4 if bone == 'head' else 2
    box(bone, -half - grow, top, -deep - grow, 2 * (half + grow), bottom - top, 2 * (deep + grow), role)


def ring(bone, top, bottom, grow, role, side='both'):
    """Around a limb. The inner side stays short of the other leg, or their fronts would flicker."""
    inner = grow if bone in ('arm', 'fore') else -.05
    box(bone, -2 - grow, top, -2 - grow, 4 + grow + inner, bottom - top, 4 + 2 * grow, role, side=side)


def sabaton(role, tip, high=9.6):
    box('foot', -2.5, high, -4.45, 4.45, 12.05 - high, 6.95, role)
    box('foot', -1.6, high - .3, -4.9, 2.7, 1.5, 2, tip)


# Heads -----------------------------------------------------------------------------------------------------------------

look('warrior', 'head')
shell('head', -9, -5.6, .9, 'plate')
shell('head', -6.2, -5, 1.15, 'trim')
box('head', -.7, -5.3, -5.6, 1.4, 3.2, .9, 'trim')
pair('head', -5, -5, -1.5, 1.1, 4.6, 6.4, 'plate')
box('head', -4.9, -5, 3.9, 9.8, 5, 1.1, 'plate')
box('head', -.8, -10.2, -4.4, 1.6, 1.6, 9, 'trim')

look('knight', 'head', closed=True)
shell('head', -9, -4.9, .95, 'plate')
box('head', -5, -4.1, -5.4, 10, 4.7, 1.4, 'visor', face=True)
box('head', -5.05, -5.1, -5.5, 10.1, 1, 3, 'trim')
pair('head', -5, -4.9, -4.2, 1.1, 5.2, 9.2, 'plate')
box('head', -4.9, -4.9, 3.9, 9.8, 5.4, 1.1, 'plate')
box('head', -1, -4, 0, 2, 4, 6, 'feather', at=(0, -8.6, -1.5), turn=(-14, 0, 0))
box('head', -.8, -2.5, 4.5, 1.6, 7, 2.5, 'feather', at=(0, -8.6, -1), turn=(-14, 0, 0))

look('paladin', 'head')
shell('head', -9, -5.2, .9, 'plate')
shell('head', -6, -5, 1.1, 'trim')
box('head', -1, -8.6, -5.5, 2, 3.2, 1, 'gem')
pair('head', -5.05, -5, -5.1, 2.3, 5, 1.2, 'plate')
pair('head', -5, -5, -4, 1.1, 5, 9, 'plate')
box('head', -4.9, -5, 3.9, 9.8, 5.2, 1.1, 'plate')
pair('head', -.5, -6, -1, 1, 6, 3, 'wing', at=(-5.2, -5, 0), turn=(-24, 0, -10))
pair('head', -.45, -4.4, 1.6, 1, 4.4, 3, 'wing', at=(-5.2, -5, 0), turn=(-34, 0, -10))

look('archer', 'head')
shell('head', -8.9, -6.6, .8, 'leather')
shell('head', -7, -6, 1.05, 'trim')
box('head', -3.4, -6.8, -8, 6.8, .9, 4, 'plate')
box('head', -2.4, -9.6, -3.6, 4.8, 1.4, 7.6, 'leather')
box('head', -.5, -7, -.5, 1, 7, 2, 'feather', at=(4.6, -6.6, 1.5), turn=(-34, 0, 12))
pair('head', -4.9, -6, 0, 1, 3.6, 3, 'leather')

look('ranger', 'head', keeps=True)
box('head', -5.3, -7.9, -5.5, 10.6, 1.5, 11.2, 'trim')
box('head', -2.3, -8.9, -6, 4.6, 3.2, 1.1, 'plate')
pair('head', -.6, -4, -.6, 1.2, 4, 1.2, 'horn', at=(-3.4, -8.6, -4.4), turn=(24, 0, -22))
pair('head', -5.4, -6.4, -3.8, .9, 4.2, 4.4, 'plate')

look('assassin', 'head', closed=True)
shell('head', -8.9, -5.9, .85, 'cloth')
box('head', -4.85, -5.9, -1, 9.7, 6, 5.9, 'cloth')
box('head', -4.9, -3.1, -5.1, 9.8, 3.6, 5, 'cloth', face=True)
box('head', -3, -2.8, -5.7, 6, 2.6, .9, 'plate', face=True)
box('head', -5.05, -7.2, -5.05, 10.1, 1.4, 10.1, 'trim')
box('head', -2.2, -8, -5.6, 4.4, 2.4, .8, 'plate')
pair('head', -1, 0, 0, 1.6, 6, .8, 'cloth', at=(-.9, -6.4, 5), turn=(16, 0, 12))

look('mage', 'head')
box('head', -7, -7.6, -7, 14, 1, 14, 'cloth')
shell('head', -9.2, -7.4, .75, 'plate')
box('head', -3.6, -3.4, -3.6, 7.2, 3.6, 7.2, 'cloth', at=(0, -9, 0), turn=(-6, 0, 0))
box('head', -2.4, -6.8, -2.2, 4.8, 3.6, 4.8, 'cloth', at=(0, -9, 0), turn=(-9, 0, 3))
box('head', -2.6, -4.2, -2.6, 5.4, 1, 5.4, 'trim', at=(0, -9, 0), turn=(-9, 0, 3))
box('head', -1.2, -9.8, -.6, 2.4, 3.4, 2.4, 'plate', at=(0, -9, 0), turn=(-16, 0, 5))
box('head', -1.3, -9.4, -5.7, 2.6, 2.6, 1, 'gem')
pair('head', -7.2, -7.8, -3, 1, 1.4, 6, 'trim')

look('sorcerer', 'head')
box('head', -4.9, -7.4, -4.9, 9.8, 1.6, 9.8, 'plate')
box('head', -1.3, -9.2, -5.7, 2.6, 4, 1.1, 'trim')
box('head', -.7, -8, -6.2, 1.4, 1.6, .8, 'gem')
pair('head', -1, -4, -1, 2, 4.6, 2, 'horn', at=(-4, -7, -2.6), turn=(20, 0, -36))
pair('head', -.7, -7, .2, 1.4, 3.6, 1.4, 'horn', at=(-4, -7, -2.6), turn=(-6, 0, -30))
pair('head', -5, -5.9, -2.6, .9, 5.2, 2.4, 'plate')

look('cleric', 'head')
shell('head', -9, -6.4, .75, 'cloth')
shell('head', -7.2, -5.8, 1, 'trim')
box('head', -4.2, -13.2, -4.6, 8.4, 5, 1.6, 'cloth')
box('head', -4.2, -13.2, 3, 8.4, 5, 1.6, 'cloth')
box('head', -2.6, -14.8, -4.55, 5.2, 1.8, 1.5, 'plate')
box('head', -2.6, -14.8, 3.05, 5.2, 1.8, 1.5, 'plate')
box('head', -.8, -13, -5.1, 1.6, 6, .8, 'trim')
box('head', -2.4, -11.6, -5.05, 4.8, 1.5, .7, 'trim')
box('head', -.7, -11.6, -5.5, 1.4, 1.5, .7, 'gem')
pair('head', -1, 0, 0, 1.8, 7, .7, 'cloth', at=(-2.4, -6.2, 4.8), turn=(8, 0, 4))

look('druid', 'head')
box('head', -4.9, -7.6, -4.9, 9.8, 1.7, 9.8, 'scale')
pair('head', -.8, -2.6, -.5, 1.6, 3, 1, 'leaf', at=(-2.4, -7, -5), turn=(12, 0, -14))
box('head', -1, -10, -5.6, 2, 3.4, 1, 'leaf')
pair('head', -.6, -6, -.6, 1.2, 6.4, 1.2, 'horn', at=(-3.2, -7.4, -1), turn=(-12, 0, -24))
pair('head', -3.2, -4.8, -.5, 3, 1.1, 1.1, 'horn', at=(-3.2, -7.4, -1), turn=(-12, 0, -24))
pair('head', -.5, -8.4, -1.8, 1.1, 3, 1.1, 'horn', at=(-3.2, -7.4, -1), turn=(-4, 0, -24))
pair('head', -5.1, -5.9, -.6, .8, 3.6, 2.6, 'leaf')

look('engineer', 'head')
shell('head', -9, -5.9, .85, 'leather')
shell('head', -6.4, -5.4, 1.1, 'plate')
box('head', -1, -9.8, -4.2, 2, 1.2, 8.4, 'plate')
pair('head', -4.2, -8.6, -6.2, 3.6, 3, 1.6, 'trim')
pair('head', -3.6, -8.1, -6.6, 2.4, 2, .8, 'gem')
pair('head', -5.7, -5.6, -1.7, 1.6, 3.8, 3.8, 'plate')
pair('head', -6.2, -4.8, -.9, .8, 2.2, 2.2, 'trim')

look('necromancer', 'head')
shell('head', -9, -5.8, .8, 'cloth')
box('head', -4.8, -5.8, 0, 9.6, 6.6, 4.9, 'cloth')
box('head', -3, -10.2, -6, 6, 4, 2, 'horn')
pair('head', -2.4, -8.8, -6.3, 1.6, 1.4, .8, 'gem')
box('head', -1.6, -6.4, -5.8, 3.2, 1.2, 1.2, 'horn')
pair('head', -.6, -5, -.6, 1.2, 5, 1.2, 'horn', at=(-3.6, -8.6, -2.4), turn=(10, 0, -16))
pair('head', -.6, -6, -.6, 1.2, 6, 1.2, 'horn', at=(-3.8, -8.4, 1.4), turn=(-8, 0, -24))
box('head', -.6, -6, -.6, 1.2, 6, 1.2, 'horn', at=(0, -8.6, 4.2), turn=(-18, 0, 0))

look('plague_alchemist', 'head', closed=True)
shell('head', -8.9, -5.9, .85, 'leather')
box('head', -4.9, -5.9, -.6, 9.8, 6, 5.5, 'leather')
box('head', -2.4, -4.5, -7.4, 4.8, 4.4, 3.4, 'plate', face=True)
box('head', -1.6, 0, -4, 3.2, 3.2, 4, 'plate', at=(0, -4.2, -7), turn=(12, 0, 0), face=True)
box('head', -1, .3, -3.4, 2, 2, 3.6, 'trim', at=(0, -3.4, -10.6), turn=(24, 0, 0), face=True)
pair('head', -4.1, -8.4, -6, 3.6, 3.2, 1.6, 'trim')
pair('head', -3.5, -7.8, -6.5, 2.4, 2, .8, 'gem')
pair('head', -5.3, -4, -3.4, 1, 3, 3, 'trim')

look('beast_master', 'head')
shell('head', -9.2, -6.2, .9, 'fur')
box('head', -4.9, -6.2, 1.4, 9.8, 7, 3.7, 'fur')
box('head', -2.6, -9.6, -8.4, 5.2, 3, 4, 'fur')
box('head', -1.2, -9.9, -9, 2.4, 1.2, 1, 'leather')
pair('head', -2.4, -6.8, -8.3, 1, 2, 1, 'horn')
pair('head', -4.7, -6.4, -5.6, 1, 2.2, 1, 'horn')
pair('head', -3.2, -9.9, -5.6, 1.4, 1.2, 1, 'gem')
pair('head', -1.2, -4, -.6, 2.4, 4, 1.2, 'fur', at=(-3.4, -8.8, -.6), turn=(-8, 0, -16))

look('colossus', 'head')
shell('head', -9.2, -5, 1.1, 'plate')
box('head', -4.6, -11, -3.6, 9.2, 2, 7.6, 'plate')
box('head', -5.6, -6.9, -6.2, 11.2, 2.2, 2, 'plate')
pair('head', -5.7, -5, -4.6, 2, 5.6, 5, 'plate')
box('head', -5.1, -5, 3.4, 10.2, 5.2, 1.8, 'plate')
box('head', -2.1, -13, -1.6, 4, 2.4, 4, 'plate', at=(.8, 0, .6), turn=(0, 12, 0))
pair('head', -5.3, -9.4, -1.4, 10.6, .9, 2, 'leather')

look('rune_guardian', 'head')
shell('head', -9.4, -4.9, 1, 'plate')
shell('head', -5.9, -4.8, 1.25, 'trim')
box('head', -1.1, -10.6, -5.8, 2.2, 5.2, 11.2, 'trim')
box('head', -2, -8.8, -6.3, 4, 1.4, .8, 'gem')
box('head', -.6, -9.8, -6.4, 1.2, 4, .8, 'gem')
pair('head', -5.4, -4.9, -5, 2.2, 5.6, 3, 'plate')
pair('head', -5.7, -3.6, -4.2, .8, 2.4, 1.2, 'gem')
box('head', -5, -4.9, 3.8, 10, 5.4, 1.3, 'plate')

look('moon_dancer', 'head')
box('head', -4.8, -7.3, -4.8, 9.6, 1, 9.6, 'trim')
box('head', -2.4, -9, -6, 4.8, 1.6, 1, 'trim')
pair('head', -.8, -3.4, -.5, 1.6, 3.8, 1, 'trim', at=(-2.3, -8, -5.5), turn=(0, 0, -38))
pair('head', -.5, -3.2, -.5, 1, 3.4, 1, 'trim', at=(-4.4, -10.6, -5.5), turn=(0, 0, 12))
box('head', -.8, -7.7, -6.4, 1.6, 1.6, .8, 'gem')
pair('head', -5.2, -7, -.8, .8, 4.6, 1.6, 'cloth')
box('head', -2.6, 0, 0, 5.2, 9, .8, 'cloth', at=(0, -6.6, 4.8), turn=(12, 0, 0))

look('totem_shaman', 'head')
box('head', -4.9, -7.2, -4.9, 9.8, 1.4, 9.8, 'leather')
box('head', -4, -12.4, -6.4, 8, 6.4, 2, 'plate')
pair('head', -3.1, -10.6, -6.8, 2.2, 1.4, .8, 'gem')
box('head', -.8, -10.4, -7.4, 1.6, 2.6, 1.4, 'trim')
box('head', -2.6, -7.6, -6.8, 5.2, 1, .8, 'horn')
box('head', -.9, -7, -.4, 1.8, 7, .8, 'feather', at=(0, -11.8, -5), turn=(-8, 0, 0))
pair('head', -.9, -6.4, -.4, 1.8, 6.4, .8, 'feather', at=(-1.8, -11.6, -5), turn=(-8, 0, -20))
pair('head', -.9, -5.4, -.4, 1.8, 5.6, .8, 'feather', at=(-3.4, -11, -5), turn=(-8, 0, -42))
pair('head', -5.2, -5.8, -1, .8, 4.8, 2, 'trim')

look('monster_hunter', 'head')
box('head', -7, -7.7, -7, 14, 1, 14, 'leather')
shell('head', -11.4, -7.6, .3, 'leather')
shell('head', -8.9, -7.6, .6, 'trim')
box('head', -1.1, -9.4, -5.1, 2.2, 2, .8, 'gem')
box('head', -.5, -3.4, -5, 1, 3.6, 10, 'leather', at=(6.6, -7, 0), turn=(0, 0, 18))
box('head', -.5, -6, -1.4, 1, 6, 3, 'feather', at=(5, -8.6, 1.6), turn=(-42, 0, 8))
pair('head', -.5, -2.6, -.5, 1, 3, 1, 'horn', at=(-3, -7.6, -5.6), turn=(26, 0, -10))
box('head', -4.9, -2.6, -5, 9.8, 3, 5, 'cloth', face=True)

# Chests: the torso and the arms ------------------------------------------------------------------------------------------

look('warrior', 'chest')
shell('body', -.3, 7, .85, 'plate')
shell('body', 7, 9.6, .6, 'mail')
shell('body', 9.6, 11.2, .95, 'leather')
box('body', -1.4, 9.3, -3.4, 2.8, 2.1, .7, 'trim')
pair('body', -3.7, 1, -3.4, 3.5, 4.2, .8, 'plate')
box('body', -4.95, -.6, -2.95, 9.9, 1.2, 5.9, 'trim')
box('arm', -3.4, -1.4, -3, 5.6, 3.4, 6, 'plate')
box('arm', -3.7, 1.7, -3.2, 5.6, 1.1, 6.4, 'trim')
box('arm', -3, 2.7, -2.7, 5.1, 1.8, 5.4, 'plate')
ring('fore', 6.2, 9.4, .6, 'leather')
box('fore', -3, 6.4, -2.2, .9, 2.8, 4.4, 'plate')

look('knight', 'chest')
shell('body', -.3, 7.4, .95, 'plate')
shell('body', 7.4, 9.8, .75, 'plate')
shell('body', 9.8, 11.4, 1.05, 'trim')
box('body', -1, .8, -3.7, 2, 6.8, 1, 'plate')
box('body', -4.4, -1.6, -3.2, 8.8, 2, 6.4, 'plate')
box('body', -4.6, -1.9, -3.4, 9.2, .8, 6.8, 'trim')
box('arm', -3.9, -1.9, -3.3, 6.2, 3.6, 6.6, 'plate')
box('arm', -4.2, 1.3, -3.5, 6.2, 1, 7, 'trim')
box('arm', -3.4, 2.1, -3, 5.6, 2, 6, 'plate')
ring('arm', 4, 6.1, .55, 'plate')
box('fore', -3, 5.2, -2.8, 5.4, 1.8, 5.4, 'trim')
ring('fore', 6.6, 9.8, .75, 'plate')
box('fore', -3.1, 9.2, -3, 5.7, 1, 6, 'trim')

look('paladin', 'chest')
shell('body', -.3, 7.2, .9, 'plate')
shell('body', 7.2, 9.7, .65, 'plate')
shell('body', 9.7, 11.2, 1, 'trim')
box('body', -.8, 1, -3.5, 1.6, 5.6, .8, 'trim')
box('body', -2.6, 2.2, -3.45, 5.2, 1.5, .7, 'trim')
box('body', -.9, 2, -3.9, 1.8, 1.9, .7, 'gem')
box('body', -4.6, -2.8, 1.8, 9.2, 3.2, 1.2, 'trim')
box('arm', -3.8, -2, -3.3, 6, 4, 6.6, 'plate')
box('arm', -4.1, 1.7, -3.5, 6.1, 1.1, 7, 'trim')
box('arm', -.5, -4.4, -2.4, 1, 4.6, 4.8, 'wing', at=(-2.6, -1.4, 0), turn=(0, 0, -34))
ring('fore', 6.2, 9.7, .7, 'plate')
box('fore', -3, 6, -2.9, 5.5, 1, 5.7, 'trim')

look('archer', 'chest', keeps=True)
shell('body', 0, 6.4, .55, 'leather')
shell('body', 9.4, 10.8, .8, 'leather')
box('body', -.9, -5.6, -.3, 1.8, 11.6, .7, 'trim', at=(0, 5, -2.8), turn=(0, 0, 38))
box('body', .4, .8, -3.2, 3.8, 4.4, .8, 'plate')
box('body', -1.1, 9.1, -3.3, 2.2, 2, .7, 'trim')
box('arm', -3.2, -1.2, -2.9, 5.2, 3, 5.8, 'plate', side='left')
box('arm', -3.4, 1.5, -3.1, 5.2, .9, 6.2, 'trim', side='left')
box('arm', -3, 2.2, -2.7, 4.8, 1.6, 5.4, 'plate', side='left')
ring('fore', 5.8, 9.8, .6, 'leather')
box('fore', -2.2, 6, -3.2, 4.4, 3.6, .9, 'plate', side='left')
box('fore', -2.8, 8.9, -2.8, 5.6, .9, 5.6, 'trim')

look('ranger', 'chest', keeps=True)
shell('body', .6, 7, .6, 'leather')
box('body', -5, -.9, -3.1, 10, 2.6, 6.2, 'fur')
pair('body', -3.6, 2.4, -3.2, 3.1, 4, .7, 'scale')
shell('body', 9.4, 10.9, .85, 'leather')
box('body', -1.2, 9.1, -3.4, 2.4, 2.1, .7, 'trim')
box('arm', -3.3, -1.5, -2.9, 5.4, 2.6, 5.8, 'fur')
box('arm', -3, .8, -2.7, 4.8, 2.6, 5.4, 'scale')
ring('fore', 6, 9.6, .6, 'leather')
box('fore', -3, 6.4, -2.1, .8, 2.8, 4.2, 'plate')

look('assassin', 'chest')
shell('body', 0, 7, .5, 'cloth')
box('body', -2.4, 1, -3.1, 4.8, 2.4, .8, 'plate')
box('body', -1.8, 3.6, -3, 3.6, 1.8, .7, 'plate')
box('body', -1.3, 5.6, -2.9, 2.6, 1.6, .7, 'plate')
box('body', -.7, -5.8, -.2, 1.4, 11.8, .5, 'leather', at=(0, 5, -2.7), turn=(0, 0, 40))
box('body', -.7, -5.8, -.2, 1.4, 11.8, .5, 'leather', at=(0, 5, -2.7), turn=(0, 0, -40))
shell('body', 9.3, 10.7, .75, 'trim')
box('body', -4.4, -1.4, -2.9, 8.8, 1.9, 5.8, 'cloth')
box('arm', -3, -1, -2.6, 4.6, 1.8, 5.2, 'plate')
box('arm', -2.8, .9, -2.4, 3.6, 1.6, 4.8, 'plate')
box('arm', -.5, -3.4, -.8, 1, 3.4, 1.6, 'horn', at=(-2.6, -.4, 0), turn=(0, 0, -48))
ring('fore', 5.8, 9.6, .5, 'leather')
box('fore', -3.1, 6, -1, .9, 5.6, 1.6, 'blade')

look('mage', 'chest')
box('body', -4.7, -1.4, -3.1, 9.4, 1.8, 6.2, 'plate')
box('body', -4.9, .2, -3.3, 9.8, 1, 6.6, 'trim')
box('body', -4.5, -3.4, 1.7, 9, 3, 1.1, 'trim')
box('body', -1.5, 1, -3.7, 3, 3, 1, 'trim')
box('body', -.9, 1.6, -4.1, 1.8, 1.8, .8, 'gem')
pair('body', -3.4, 1.2, -2.9, 1.1, 8.4, .7, 'trim')
shell('body', 9.2, 10.8, .8, 'plate')
box('body', -1, 9, -3.4, 2, 2, .8, 'gem')
box('arm', -4.4, -1.7, -3.2, 6.6, 1.6, 6.4, 'plate')
box('arm', -4.7, -.3, -3.4, 6.7, 1, 6.8, 'trim')
box('arm', -3.6, .6, -2.8, 5.4, 2.2, 5.6, 'cloth')
box('fore', -3.4, 7.6, -3.3, 6.6, 1.2, 6.8, 'trim')
ring('fore', 5.8, 7.7, .55, 'plate')

look('sorcerer', 'chest')
box('body', -4.6, -.6, -2.9, 9.2, 1.6, 5.8, 'plate')
pair('body', -4.2, 1.7, -3.1, 3.5, 1.1, 1, 'horn')
pair('body', -4, 3.6, -3.1, 3.3, 1.1, 1, 'horn')
pair('body', -3.7, 5.5, -3, 3, 1.1, 1, 'horn')
box('body', -.6, .6, -3.3, 1.2, 7, 1, 'plate')
box('body', -1, 1.2, -3.9, 2, 2.2, .8, 'gem')
shell('body', 9.2, 10.8, .85, 'trim')
box('arm', -3.6, -1.6, -3, 5.8, 2.6, 6, 'plate')
box('arm', -3.8, .7, -3.2, 5.8, 1, 6.4, 'trim')
box('arm', -.8, -5, -.8, 1.6, 5.2, 1.6, 'horn', at=(-2.8, -.8, -1.4), turn=(8, 0, -32))
box('arm', -.6, -3.6, -.6, 1.2, 3.8, 1.2, 'horn', at=(-3, -.4, 1.6), turn=(-10, 0, -50))
box('fore', -3.4, 7.6, -3.3, 6.6, 1.2, 6.8, 'plate')
box('fore', -.5, -3, -.5, 1, 3, 1, 'horn', at=(-2.8, 7.2, 0), turn=(0, 0, -36))

look('cleric', 'chest')
box('body', -4.7, -1.2, -3, 9.4, 1.9, 6, 'trim')
pair('body', -3.7, .6, -3, 2, 10, .8, 'cloth')
pair('body', -3.6, 7.6, -3.3, 1.8, 2, .7, 'trim')
box('body', -1.7, 1.6, -3.4, 3.4, 3.4, .9, 'plate')
box('body', -.8, 2.5, -3.8, 1.6, 1.6, .8, 'gem')
shell('body', 9, 10.4, .75, 'trim')
box('arm', -3.6, -1.7, -3.1, 5.8, 2.8, 6.2, 'plate')
box('arm', -3, -2.3, -2.4, 4.4, 1, 4.8, 'trim')
box('arm', -3.3, .9, -2.8, 5.2, 1.8, 5.6, 'plate')
box('fore', -2.9, 7.6, -2.9, 5.8, 1.2, 5.9, 'trim')
ring('fore', 5.8, 7.7, .5, 'plate')

look('druid', 'chest')
box('body', -5.1, -1.1, -3.3, 10.2, 1.9, 6.6, 'leaf')
box('body', -4.8, .7, -3.1, 9.6, 1.9, 6.2, 'scale')
pair('body', -3.4, 2.4, -3, 2.9, 3, .8, 'scale')
box('body', -2, 5.2, -2.9, 4, 2, .7, 'scale')
box('body', -1.1, 1, -3.9, 2.2, 2.2, .9, 'gem')
shell('body', 9.2, 10.7, .8, 'leather')
box('arm', -3.7, -1.7, -3.1, 5.9, 2, 6.2, 'leaf')
box('arm', -3.9, .1, -3.2, 5.8, 2, 6.4, 'scale')
box('arm', -3.4, 1.9, -2.8, 5.1, 1.7, 5.6, 'leaf')
box('arm', -.5, -3.8, -.5, 1, 4, 1, 'horn', at=(-2.4, -1.4, 0), turn=(-12, 0, -28))
ring('fore', 6, 9.4, .55, 'scale')

look('engineer', 'chest', keeps=True)
shell('body', .4, 6.6, .6, 'leather')
box('body', -3.4, 1, -3.4, 6.8, 5.6, .9, 'plate')
box('body', -2.9, 2.2, -3.8, 2.4, 2.4, .7, 'trim')
box('body', .6, 1.8, -3.8, 2, 3.6, .7, 'visor')
shell('body', 9.3, 10.9, .9, 'leather')
box('body', -1.2, 9, -3.5, 2.4, 2.2, .7, 'trim')
box('arm', -3.8, -1.9, -3.3, 6, 3.8, 6.6, 'plate', side='right')
box('arm', -4.1, 1.6, -3.5, 6, 1, 7, 'trim', side='right')
box('arm', -2, -3.6, -1, 2, 2, 2, 'trim', side='right')
box('arm', -3, -1, -2.7, 4.8, 2.2, 5.4, 'leather', side='left')
box('fore', -3.1, 5.8, -3, 5.9, 4, 6, 'plate', side='left')
box('fore', -3.4, 6.6, -1.2, .8, 2.4, 2.4, 'trim', side='left')
ring('fore', 6.4, 9.4, .55, 'leather', side='right')

look('necromancer', 'chest')
box('body', -4.8, -1, -3, 9.6, 2, 6, 'cloth')
box('body', -2, .8, -4, 4, 3.4, 1.6, 'horn')
pair('body', -1.6, 2, -4.4, 1.2, 1.2, .8, 'gem')
pair('body', -4.4, 5, -3, 3.6, 1.1, 1, 'horn')
pair('body', -4.2, 7, -3, 3.4, 1.1, 1, 'horn')
box('body', -.6, 4.2, -3.2, 1.2, 5, 1, 'horn')
for y in (.6, 3, 5.4, 7.8):
    box('body', -1, y, 2, 2, 1.6, 1.4, 'horn')
box('body', -5, -5, -.4, 10, 5.4, .9, 'cloth', at=(0, 0, 2.8), turn=(-34, 0, 0))
shell('body', 9.2, 10.6, .7, 'leather')
box('arm', -3.4, -1.7, -2.8, 5.2, 1.8, 5.6, 'plate')
for z, lean in ((-1.7, -36), (0, -52), (1.7, -36)):
    box('arm', -.5, -4.4, -.5, 1, 4.6, 1, 'horn', at=(-2.6, -1.2, z), turn=(z * -7, 0, lean))
box('arm', -3, .1, -2.6, 4.8, 2.4, 5.2, 'cloth')
box('fore', -3.4, 7.4, -3.3, 6.6, 1.6, 6.8, 'cloth')
ring('fore', 5.8, 7.6, .5, 'plate')

look('plague_alchemist', 'chest')
shell('body', .4, 7, .55, 'leather')
box('body', -3.4, .8, -3.2, 6.8, 6.4, .9, 'plate')
box('body', -.8, -5.8, -.4, 1.6, 11.6, .8, 'leather', at=(0, 4.6, -3.3), turn=(0, 0, 42))
for x, y in ((-2.6, 5.2), (-.6, 3.4), (1.4, 1.6)):
    box('body', x, y, -4.4, 1.2, 2, 1.2, 'gem')
shell('body', 9.2, 10.9, .9, 'leather')
pair('body', -3.9, 9, -4.4, 2, 2.4, 2, 'gem')
pair('body', -3.4, 8.2, -3.9, 1, 1, 1, 'leather')
box('body', -2.6, 1, 2.6, 5.2, 6, 3, 'gem')
box('body', -2.8, 6.6, 2.5, 5.6, 1.6, 3.3, 'leather')
box('body', -1, -.8, 3.2, 2, 2, 2, 'trim')
box('arm', -3.2, -1.2, -2.8, 5, 2.8, 5.6, 'leather')
box('arm', -3.4, 1.5, -3, 5, .9, 6, 'trim')
ring('fore', 5.4, 9.8, .7, 'leather')
box('fore', -3, 5.2, -2.9, 5.6, 1, 5.8, 'trim')

look('beast_master', 'chest')
box('body', -5.2, -1.5, -3.4, 10.4, 3, 6.8, 'fur')
box('body', -4.6, 1.4, 2.3, 9.2, 9, 1, 'fur')
box('body', -.8, -5.8, -.4, 1.6, 11.6, .8, 'leather', at=(0, 5, -2.7), turn=(0, 0, 40))
box('body', -.8, -5.8, -.4, 1.6, 11.6, .8, 'leather', at=(0, 5, -2.7), turn=(0, 0, -40))
box('body', -1.4, 3.6, -3.8, 2.8, 2.8, .9, 'plate')
for x, y in ((-2.8, 1.6), (-1.5, 2.2), (.5, 2.2), (1.8, 1.6)):
    box('body', x, y, -3.7, 1, 2, .8, 'horn')
shell('body', 9.4, 10.9, .8, 'leather')
box('arm', -3.6, -2, -3, 5.4, 3, 6, 'fur')
box('arm', -2, -2.6, -3.2, 4, 3, 4.2, 'horn', at=(-1.6, -2, 0), turn=(8, 0, -8), side='left')
box('arm', -1.2, -1.4, -5.8, 2.6, 2, 3, 'horn', at=(-1.6, -2, 0), turn=(8, 0, -8), side='left')
box('arm', -3.2, .8, -2.7, 4.9, 2, 5.4, 'plate', side='right')
ring('fore', 5.6, 8.8, .6, 'leather')
for z in (-1.7, -.5, .7):
    box('fore', -3.2, 7.6, z, 1, 4, 1, 'horn')

look('colossus', 'chest')
shell('body', -.4, 6.4, 1.1, 'plate')
box('body', -4.4, .6, -4.2, 5, 5, 1.4, 'plate')
box('body', .8, 1.6, -4, 3.6, 4, 1.2, 'plate')
shell('body', 8, 11.4, 1.3, 'leather')
box('body', -2, 7.6, -4.6, 4, 4, 1.6, 'plate')
box('body', -.9, 8.7, -5, 1.8, 1.8, .7, 'trim')
box('body', -3.4, .8, 3, 6.8, 5, 1.6, 'plate')
box('arm', -4.8, -2.8, -3.6, 7, 4, 7.2, 'plate', side='left')
box('arm', -4, -5, -2.4, 5, 2.4, 5, 'plate', side='left')
box('arm', -1, -3, -1, 2, 3.4, 2, 'plate', at=(-3, -4.4, .8), turn=(-8, 0, -24), side='left')
box('arm', -4, -2.2, -3.2, 6, 3, 6.4, 'plate', side='right')
box('arm', -3.2, 1.2, -2.8, 5.2, .9, 5.6, 'leather')
ring('fore', 5.6, 9.8, 1, 'plate')
box('fore', -3.2, 7.2, -3.2, 6.35, .9, 6.4, 'leather')

look('rune_guardian', 'chest')
shell('body', -.4, 7.4, 1, 'plate')
box('body', -3, .4, -4, 6, 6.4, 1.2, 'plate')
box('body', -.6, 1.2, -4.4, 1.2, 4.8, .8, 'gem')
pair('body', -2.2, 1.2, -4.4, 1.2, 2.2, .8, 'gem')
box('body', -2.2, 3.2, -4.35, 4.4, 1, .8, 'gem')
box('body', -4.8, -1.8, -3.4, 9.6, 1.8, 6.8, 'trim')
shell('body', 8.8, 11, 1.15, 'trim')
box('body', -1.4, 8.4, -4, 2.8, 2.8, 1, 'plate')
box('body', -3.8, -.8, 3, 7.6, 10.2, 1.8, 'plate')
box('body', -.6, .8, 4.4, 1.2, 7, .8, 'gem')
pair('body', -2.6, 1.6, 4.4, 1.2, 2.2, .8, 'gem')
box('arm', -4.6, -2.6, -3.6, 6.8, 5, 7.2, 'plate')
box('arm', -4.8, 2, -3.8, 6.8, 1, 7.6, 'trim')
box('arm', -5, -1.2, -1.6, .8, 2.2, 1.2, 'gem')
box('arm', -5, -1.2, .4, .8, 2.2, 1.2, 'gem')
ring('fore', 5.8, 9.8, .8, 'plate')
box('fore', -3.1, 9, -3, 5.7, 1, 6, 'trim')
box('fore', -3.4, 6.6, -.6, .8, 2.2, 1.2, 'gem')

look('moon_dancer', 'chest')
box('body', -1.1, -6, -.5, 2.2, 12, 1, 'plate', at=(.4, 3.4, -2.6), turn=(0, 0, 46))
box('body', -1.1, -6, -.5, 2.2, 12, 1, 'plate', at=(.4, 3.4, 2.6), turn=(0, 0, -46))
shell('body', 9.4, 10.6, .65, 'trim')
box('body', -1.8, 4.6, -3.7, 3.6, 1.4, .9, 'trim')
pair('body', -.6, -2.6, -.45, 1.2, 3, .9, 'trim', at=(-1.6, 5.2, -3.3), turn=(0, 0, -28))
box('body', -.7, 3, -3.8, 1.4, 1.4, .8, 'gem')
box('arm', -3.2, -1.6, -2.8, 5, 1.9, 5.6, 'plate', side='left')
box('arm', -3.4, .2, -2.9, 5, .9, 5.8, 'trim', side='left')
box('arm', -.5, -5, -.9, 1, 5.4, 1.8, 'trim', at=(-2.8, -1, -1.7), turn=(26, 0, -30), side='left')
box('arm', -.5, -5, -.9, 1, 5.4, 1.8, 'trim', at=(-2.8, -1, 1.7), turn=(-26, 0, -30), side='left')
ring('arm', 2.4, 3.6, .4, 'trim', side='right')
ring('fore', 6, 9.6, .4, 'cloth', side='right')
box('fore', -2.8, 6, -2.8, 5.6, .9, 5.6, 'trim', side='right')
box('fore', -3.6, 5.6, -3.5, 7, 3, 7, 'cloth', side='left')
box('fore', -3.8, 8.4, -3.7, 7.4, .9, 7.4, 'trim', side='left')

look('totem_shaman', 'chest')
box('body', -4.7, -.6, -3, 9.4, 1.4, 6, 'trim')
box('body', -4.3, 1, -3.3, 8.6, 1, 1, 'gem')
box('body', -3.6, 2.4, -3.4, 7.2, 1, 1, 'horn')
box('body', -2.6, 3.8, -3.5, 5.2, 1, 1, 'gem')
box('body', -1.6, 4.8, -3.9, 3.2, 3.4, 1.2, 'plate')
shell('body', 9.2, 10.8, .8, 'leather')
box('body', -2, -7, 2.8, 4, 14, 3, 'plate')
pair('body', -1.5, -5.6, 5.4, 1, 1.4, .8, 'gem')
box('body', -.8, -4.4, 5.6, 1.6, 1.6, 1.6, 'trim')
pair('body', -1.4, 1, 5.4, 1, 1.4, .8, 'gem')
box('body', -1.4, 3.4, 5.4, 2.8, 1, .8, 'horn')
pair('body', -7.6, -1.6, -.5, 7.6, 3.6, 1, 'wing', at=(-1.6, -5, 4), turn=(0, 0, 16))
box('arm', -3.8, -2.2, -3.2, 5.8, 3.8, 6.4, 'plate', side='left')
box('arm', -4.2, -1.2, -1.8, .8, 1.4, 1.2, 'gem', side='left')
box('arm', -4.2, -1.2, .6, .8, 1.4, 1.2, 'gem', side='left')
box('arm', -3.2, -1.4, -2.8, 5, 1.8, 5.6, 'leather', side='right')
for z, lean in ((-1.8, -40), (0, -58), (1.8, -40)):
    box('arm', -.4, -5, -.9, .8, 5.6, 1.8, 'feather', at=(-2.6, -1, z), turn=(z * -8, 0, lean), side='right')
ring('fore', 5.8, 7, .55, 'gem')
ring('fore', 7, 8.2, .55, 'horn')
ring('fore', 8.2, 9.4, .55, 'trim')

look('monster_hunter', 'chest')
shell('body', .2, 7.4, .6, 'leather')
pair('body', -4.4, .1, -3.4, 2.4, 7.4, 1, 'leather')
for y in (1.6, 3.6, 5.6):
    box('body', -2, y, -3.1, 4, .9, .8, 'trim')
box('body', -.8, -5.8, -.4, 1.6, 11.6, .8, 'leather', at=(0, 4.6, -3.6), turn=(0, 0, 42))
for x, y in ((-2.6, 5.2), (-.6, 3.4), (1.4, 1.6)):
    box('body', x, y, -4.6, 1.2, 2, 1.2, 'gem')
box('body', -4.7, -3, 1.6, 9.4, 3.6, 1.1, 'leather')
pair('body', -4.8, -2.2, -2.2, 1, 2.8, 4, 'leather')
shell('body', 9.2, 10.9, .9, 'leather')
box('body', -1.2, 9, -3.6, 2.4, 2.2, .8, 'trim')
box('arm', -3.6, -2, -3, 5.4, 3, 6, 'scale', side='right')
for z, lean in ((-1.7, -36), (0, -52), (1.7, -36)):
    box('arm', -.5, -4, -.5, 1, 4.2, 1, 'horn', at=(-2.8, -1.4, z), turn=(z * -7, 0, lean), side='right')
box('arm', -3, -1, -2.7, 4.8, 2.2, 5.4, 'leather', side='left')
box('fore', -3.4, 6.6, -3.3, 6.6, 3, 6.8, 'leather')
box('fore', -3.6, 7.4, -1, .8, 1.4, 2, 'trim')

# Legs ------------------------------------------------------------------------------------------------------------------

look('warrior', 'legs')
box('leg', -2.9, -.4, -2.9, 4.6, 4, 1.1, 'plate')
box('leg', -3, -.2, -2.2, 1.1, 4.4, 4.4, 'plate')
box('leg', -2.8, 3.2, -3, 4.4, .8, 1.1, 'trim')
ring('leg', .4, 5.4, .5, 'mail')
box('shin', -1.9, 5, -2.9, 3.6, 2, 1.3, 'plate')

look('knight', 'legs')
shell('body', 11, 12.8, .85, 'plate')
ring('leg', .2, 5.4, .65, 'plate')
box('leg', -3.2, -.2, -2.4, 1.1, 4, 4.8, 'plate')
box('leg', -3.35, 3.2, -2.5, 1.1, .9, 5, 'trim')
box('shin', -2.2, 4.8, -3.3, 4, 2.4, 1.7, 'plate')
box('shin', -1.2, 5.3, -3.8, 2.2, 1.4, .9, 'trim')
box('shin', -3.3, 5, -1.3, 1.1, 2, 2.6, 'trim')

look('paladin', 'legs')
shell('body', 11, 12.6, .8, 'plate')
box('body', -2, 11.4, -3.4, 4, 7.6, .8, 'cloth')
box('body', -2.1, 18, -3.5, 4.2, 1.1, .9, 'trim')
box('body', -.5, 12.6, -3.7, 1, 4.6, .6, 'trim')
ring('leg', .3, 5.4, .55, 'plate')
box('leg', -3.1, 0, -2.4, 1.1, 3.6, 4.8, 'plate')
box('shin', -2, 5, -3.1, 3.8, 2.2, 1.5, 'trim')

look('archer', 'legs')
box('leg', -2.8, .4, -2.7, 4.3, 4.2, 1, 'leather')
box('leg', -3, .2, -2, 1.1, 4.6, 4, 'plate', side='right')
box('leg', -3, .4, -1.6, 1.4, 3, 3.2, 'leather', side='left')
box('leg', -3.2, .3, -1.7, 1.2, 1, 3.4, 'trim', side='left')
box('leg', -2.7, 2.8, -2.8, 4.3, .8, 5.4, 'trim')
box('shin', -1.8, 5.2, -2.8, 3.4, 1.7, 1.2, 'leather')

look('ranger', 'legs')
shell('body', 10.8, 12, .9, 'fur')
box('leg', -2.8, .2, -2.8, 4.4, 5, 1, 'leather')
box('leg', -3, .2, -2.4, 1.1, 5.2, 4.8, 'leather')
box('leg', -3.2, 1.4, -1.6, .8, 2.6, 3.2, 'scale')
box('shin', -1.9, 5, -2.9, 3.6, 2, 1.3, 'plate')

look('assassin', 'legs')
box('leg', -2.6, 2.2, -2.6, 4.4, 1, 5.2, 'leather')
box('leg', -2.6, .2, -2.8, 3.2, 1.8, .9, 'plate')
box('leg', -2.4, 3.6, -2.7, 3, 1.6, .8, 'plate')
box('leg', -3.2, .6, -1.4, .8, 4.6, 1, 'blade', side='right')
box('leg', -3.2, .6, .4, .8, 4.6, 1, 'blade', side='right')
box('shin', -1.7, 5.2, -2.8, 3.2, 1.6, 1.2, 'plate')

look('mage', 'legs')
box('body', -2, 11, -3.9, 4, 9.4, .8, 'plate')
box('body', -2.2, 19.6, -4.05, 4.4, 1.2, 1, 'trim')
box('body', -.8, 13.4, -4.2, 1.6, 1.8, .7, 'gem')
shell('body', 10.8, 12, 1.25, 'trim')
box('leg', -3.75, .4, -2.6, .9, 6, 5.2, 'trim')

look('sorcerer', 'legs')
shell('body', 10.8, 12.1, 1.25, 'plate')
pair('body', -3.8, 11.8, -4, 2.8, 6, .8, 'plate')
pair('body', -.5, 0, -.3, 1, 3, .7, 'horn', at=(-2.4, 17.4, -3.6), turn=(0, 0, 0))
box('body', -1, 11, -4.2, 2, 2.4, .8, 'gem')
box('leg', -3.8, .2, -2, .9, 4.4, 4, 'plate')

look('cleric', 'legs')
shell('body', 10.8, 12, 1.2, 'trim')
pair('body', -3.5, 11.4, -3.95, 2, 9, .8, 'cloth')
pair('body', -3.6, 19.4, -4.1, 2.2, 1.4, 1, 'trim')
box('body', -1.2, 11, -4, 2.4, 2.6, .9, 'plate')
box('leg', -3.75, .4, -2.2, .9, 5, 4.4, 'plate')

look('druid', 'legs')
shell('body', 10.8, 12, 1.25, 'leather')
pair('body', -4.2, 11.6, -4, 2.6, 4, .8, 'leaf')
box('body', -1.5, 11.8, -4.1, 3, 5.6, .8, 'scale')
box('leg', -3.85, 0, -2.6, .9, 3, 5.2, 'leaf')
box('leg', -3.7, 2.6, -2.2, .9, 3, 4.4, 'scale')

look('engineer', 'legs')
ring('leg', .4, 5.2, .5, 'leather')
box('leg', -3.2, .6, -1.8, 1.1, 3.4, 3.6, 'plate', side='right')
box('leg', -3.5, .6, -1.7, 1.6, 2.6, 3.4, 'leather', side='left')
box('leg', -3.7, .4, -1.8, 1.6, .9, 3.6, 'trim', side='left')
box('shin', -2, 4.8, -3.1, 3.8, 2.2, 1.5, 'plate')
box('shin', -.9, 5.3, -3.6, 1.6, 1.2, .8, 'trim')

look('necromancer', 'legs')
shell('body', 10.8, 12.1, 1.25, 'cloth')
pair('body', -4.2, 11.8, -3.9, 2.6, 9, .8, 'cloth')
pair('body', -.5, 0, -.4, 1, 4, .8, 'horn', at=(-1, 11.6, -3.9), turn=(-4, 0, 6))
box('body', -1.5, 10.6, -4.4, 3, 2.6, 1.4, 'horn')
box('leg', -3.75, .4, -2.2, .9, 5.6, 4.4, 'cloth')
box('shin', -1.8, 5, -3.8, 3.4, 2, 1, 'horn')

look('plague_alchemist', 'legs')
box('body', -3.4, 11, -3.3, 6.8, 7.6, .9, 'leather')
box('body', -2.4, 12.4, -3.9, 2.6, 2.6, .8, 'plate')
box('body', .8, 14.8, -3.9, 2, 2, .8, 'trim')
box('leg', -4.2, .8, -1.2, 2, 2.4, 2, 'gem', side='left')
box('leg', -3.9, 0, -.7, 1, 1, 1, 'leather', side='left')
box('leg', -3.4, .6, -1.8, 1.4, 3.4, 3.6, 'leather', side='right')
box('shin', -1.9, 5, -2.9, 3.6, 2, 1.3, 'plate')

look('beast_master', 'legs')
shell('body', 10.8, 12.4, 1, 'fur')
box('body', -2, 11.8, -3.6, 4, 6.4, .8, 'leather')
box('body', -2.2, 17.6, -3.85, 4.4, 1.2, 1.1, 'fur')
box('leg', -3.2, .2, -2.8, 4.9, 4, 5.6, 'fur')
box('leg', -3.8, .4, -.8, 1, 3, 1, 'horn', side='right')
box('leg', -3.8, .4, .6, 1, 3, 1, 'horn', side='right')
box('shin', -1.6, 5, -3.1, 3, 2, 1.3, 'plate')

look('colossus', 'legs')
shell('body', 11, 13, 1.2, 'plate')
box('leg', -4, -.2, -2.8, 1.8, 5.6, 5.6, 'plate')
box('leg', -4.3, 2, -2.9, 1.8, .9, 5.8, 'leather')
box('leg', -2.8, .4, -3.2, 4.4, 4, 1.4, 'plate')
box('body', -2, 12, -4.4, 4, 5.6, 1, 'leather')
box('shin', -2.6, 4.8, -3.6, 4.4, 2.6, 2, 'plate')

look('rune_guardian', 'legs')
shell('body', 11, 12.8, 1.1, 'trim')
box('body', -2.6, 11.4, -4.2, 5.2, 7.6, 1.1, 'plate')
box('body', -2.8, 18.4, -4.3, 5.6, 1, 1.3, 'trim')
box('body', -.6, 12.6, -4.6, 1.2, 4.8, .8, 'gem')
pair('body', -1.8, 14, -4.6, 1.2, 1.2, .8, 'gem')
box('leg', -3.5, 0, -2.8, 1.4, 5, 5.6, 'plate')
box('leg', -3.7, 4.2, -2.9, 1.4, 1, 5.8, 'trim')
box('shin', -2.2, 4.8, -3.3, 4, 2.4, 1.7, 'plate')

look('moon_dancer', 'legs')
shell('body', 10.8, 11.8, 1.05, 'trim')
box('body', .4, 11.4, -3.7, 3.8, 9.4, .8, 'cloth')
box('body', .3, 20, -3.8, 4, .9, 1, 'trim')
box('body', -3.4, 11.4, -3.6, 2, 6, .8, 'cloth')
box('body', -3.5, 16.8, -3.7, 2.2, .9, 1, 'trim')
pair('body', -1.2, 0, -.4, 2.4, 6.6, .8, 'cloth', at=(-2, 11.2, 3.2), turn=(14, 0, 8))
box('leg', -3.6, .2, -2.4, .9, 6, 4.8, 'cloth', side='left')
ring('leg', 2.6, 3.6, .4, 'trim', side='right')
box('shin', -1.6, 5.2, -2.8, 3, 1.4, 1, 'trim')

look('totem_shaman', 'legs')
shell('body', 10.8, 12, 1.1, 'trim')
for i, x in enumerate((-4.4, -2.6, -.9, .8, 2.6)):
    box('body', x, 11.6, -3.9 - i % 2 * .08, 1.8, 6.4 if i % 2 else 7, .8, 'feather')
box('leg', -3.6, .2, -2.6, .8, 5.6, 1.8, 'feather')
box('leg', -3.6, .2, -.8, .8, 6.4, 1.8, 'feather')
box('leg', -3.6, .2, 1, .8, 5.6, 1.8, 'feather')
box('shin', -1.8, 4.8, -3.1, 3.4, 2.6, 1.3, 'plate')
box('shin', -1, 5.4, -3.5, 1.8, 1, .8, 'gem')

look('monster_hunter', 'legs')
shell('body', 10.8, 12.2, 1, 'leather')
pair('body', -4.6, 11.6, -3.5, 2.8, 8.4, .8, 'leather')
pair('body', -4.7, 19.2, -3.6, 3, .9, 1, 'trim')
box('leg', -3.5, .2, -2.6, .9, 6, 5.2, 'leather')
box('leg', -4.2, 1.6, -1.4, 1, 2.8, 2.8, 'trim', side='left')
box('leg', -4.5, 2.2, -.7, .8, 1.4, 1.4, 'plate', side='left')
box('leg', -3.8, .8, -1.6, 1.2, 3, 3, 'plate', side='right')
box('shin', -1.9, 5, -2.9, 3.6, 2, 1.3, 'leather')

# Feet ------------------------------------------------------------------------------------------------------------------

look('warrior', 'feet')
ring('shin', 7, 11.2, .65, 'leather')
box('shin', -2, 6.8, -3.2, 3.8, 3.4, 1.1, 'plate')
box('shin', -2.8, 6.6, -2.8, 4.8, .9, 5.6, 'trim')
sabaton('leather', 'plate')

look('knight', 'feet')
ring('shin', 6.9, 11.2, .75, 'plate')
box('shin', -.6, 7, -3.3, 1.2, 3.4, .9, 'trim')
box('shin', -2.95, 6.6, -2.95, 4.9, .9, 5.9, 'trim')
sabaton('plate', 'trim')

look('paladin', 'feet')
ring('shin', 6.9, 11.2, .7, 'plate')
box('shin', -2.9, 6.6, -2.9, 4.85, .9, 5.8, 'trim')
box('shin', -.45, -3, -.3, .9, 3.4, 2.6, 'wing', at=(-2.9, 8.8, .6), turn=(-28, 0, -12))
sabaton('plate', 'trim')

look('archer', 'feet')
ring('shin', 7.4, 11.2, .55, 'leather')
box('shin', -2.8, 7, -2.8, 4.75, 1.4, 5.6, 'trim')
sabaton('leather', 'leather')

look('ranger', 'feet')
ring('shin', 7.4, 11.2, .55, 'leather')
box('shin', -2.9, 6.6, -2.9, 4.85, 1.8, 5.8, 'fur')
box('shin', -1.7, 8.4, -3, 3.2, 2, .9, 'scale')
sabaton('leather', 'plate')

look('assassin', 'feet')
ring('shin', 7, 11.2, .45, 'cloth')
box('shin', -1.6, 7, -2.8, 3, 3, .8, 'plate')
box('shin', -2.55, 8.2, -2.55, 4.5, .8, 5.1, 'leather')
sabaton('cloth', 'plate', 10)

look('mage', 'feet')
box('shin', -3.65, 10.2, -3.5, 5.6, 1, 7, 'trim')
sabaton('cloth', 'plate', 10.2)
box('foot', -.9, 9.4, -5.6, 1.4, 1.6, 1.4, 'trim')

look('sorcerer', 'feet')
ring('shin', 7, 11.2, .5, 'leather')
sabaton('leather', 'plate', 10)
box('foot', -.45, -2.6, -.45, .9, 2.8, .9, 'horn', at=(-.4, 10.6, -4.6), turn=(38, 0, 0))

look('cleric', 'feet')
box('shin', -3.65, 10.2, -3.5, 5.6, 1, 7, 'cloth')
sabaton('leather', 'trim', 10.2)

look('druid', 'feet')
ring('shin', 7.4, 11.2, .5, 'leather')
box('shin', -3.6, 10.2, -3.4, 5.5, 1.1, 6.8, 'leaf')
sabaton('scale', 'leaf', 10)

look('engineer', 'feet')
ring('shin', 7.2, 11.2, .65, 'leather')
box('shin', -2.8, 7.6, -2.8, 4.75, .9, 5.6, 'trim')
box('shin', -2.8, 9.6, -2.8, 4.75, .9, 5.6, 'trim')
sabaton('plate', 'trim', 9.2)

look('necromancer', 'feet')
ring('shin', 7, 11.2, .57, 'cloth')
box('shin', -2.7, 7.4, -2.7, 4.6, .9, 5.4, 'horn')
sabaton('cloth', 'horn', 10)

look('plague_alchemist', 'feet')
ring('shin', 7.2, 11.2, .6, 'leather')
box('shin', -2.8, 6.8, -2.8, 4.75, 1.4, 5.6, 'leather')
box('shin', -2.8, 9.4, -2.8, 4.75, .9, 5.6, 'trim')
sabaton('leather', 'trim', 9.8)

look('beast_master', 'feet')
ring('shin', 7.4, 11.2, .7, 'fur')
box('shin', -2.8, 8.4, -2.8, 4.75, .9, 5.6, 'leather')
sabaton('fur', 'leather', 10)
for x in (-2.2, -.9, .4):
    box('foot', x, 10.8, -5.4, 1, 1.2, 1.6, 'horn')

look('colossus', 'feet')
ring('shin', 6.8, 11.2, .9, 'plate')
box('shin', -3.1, 8.4, -3.1, 5, .9, 6.2, 'leather')
sabaton('plate', 'plate', 9)

look('rune_guardian', 'feet')
ring('shin', 6.9, 11.2, .8, 'plate')
box('shin', -3, 6.5, -3, 4.95, 1, 6, 'trim')
box('shin', -.8, 7.8, -3.3, 1.2, 2.2, .8, 'gem')
sabaton('plate', 'trim', 9.2)

look('moon_dancer', 'feet')
ring('shin', 8, 11.2, .35, 'cloth')
box('shin', -2.5, 7.6, -2.5, 4.45, .8, 5, 'trim')
box('shin', -.5, -3, -.5, 1, 3.4, 1, 'trim', at=(-2.6, 8.6, .6), turn=(-20, 0, -24))
sabaton('cloth', 'trim', 10.2)

look('totem_shaman', 'feet')
ring('shin', 7.6, 11.2, .55, 'leather')
box('shin', -2.8, 6.8, -2.8, 4.75, .9, 5.6, 'gem')
box('shin', -2.8, 7.8, -2.8, 4.75, .9, 5.6, 'horn')
box('shin', -.4, -1, -.8, .8, 3.6, 1.6, 'feather', at=(-2.8, 7.6, 0), turn=(0, 0, 8))
sabaton('leather', 'plate', 10)

look('monster_hunter', 'feet')
ring('shin', 6.8, 11.2, .6, 'leather')
box('shin', -3, 6.4, -3, 4.95, 1.4, 6, 'leather')
box('shin', -1, 8, -3.1, 1.8, 1, .8, 'trim')
box('shin', -1, 8.9, -3.15, 1.8, 1, .8, 'trim')
sabaton('leather', 'trim')

# The people of the story ------------------------------------------------------------------------------------------------

look('corrector', 'head')  # The tall hat of a judge, with something crossed out on it, over a coif that hides the hair.
shell('head', -8.9, -5.8, .75, 'leather')
box('head', -4.7, -5.8, -.4, 9.4, 6, 5.2, 'leather')
box('head', -6.4, -9.1, -6.4, 12.8, 1, 12.8, 'leather')
box('head', -4.6, -10.5, -4.6, 9.2, 1.6, 9.2, 'stroke')
box('head', -4.3, -17.2, -4.3, 8.6, 6.5, 8.6, 'plate')
box('head', -4.8, -18.2, -4.8, 9.6, 1.4, 9.6, 'leather')
box('head', -4.4, -.7, -.4, 8.8, 1.4, .8, 'stroke', at=(0, -14, -4.6), turn=(0, 0, -26))
pair('head', -5.3, -6.4, -3.2, .8, 6.6, 2.6, 'trim')

look('corrector', 'chest')
shell('body', -.3, 9.4, .7, 'plate')
box('body', -2.5, .2, -3.25, 5, 8.7, .8, 'page')
pair('body', -1, -.4, -.5, 2, 9.2, 1, 'leather', at=(-3.4, .4, -3), turn=(0, 0, -7))
shell('body', 9.2, 10.8, .95, 'leather')
box('body', -1.1, 9, -3.6, 2.2, 2, .8, 'trim')
box('arm', -2.6, .8, -2.65, 4.8, 6, 5.3, 'plate')
box('arm', -3.3, -1.5, -3, 5.4, 2.6, 6, 'plate')
box('arm', -3.5, .9, -3.2, 5.6, .9, 6.4, 'leather')
ring('fore', 5.8, 8, .75, 'plate')
box('fore', -3.1, 7.4, -3.2, 5.7, 1.8, 6.4, 'trim')
ring('fore', 8.8, 12.4, .4, 'leather')

look('corrector', 'legs')
shell('body', 10.6, 12.2, 1.35, 'plate')
box('leg', -4.2, 0, -3.7, 1, 6.6, 7.4, 'plate')
box('leg', -3.9, .1, -4.1, 2.4, 6.4, .9, 'plate')
box('leg', -3.9, .1, 3.4, 5, 6.4, .9, 'plate')
box('shin', -4.4, 6, -3.9, 1, 4.6, 7.8, 'plate')
box('shin', -4.1, 6.1, -4.3, 2.4, 4.4, .9, 'plate')
box('shin', -4.1, 6.1, 3.6, 5.1, 4.4, .9, 'plate')
box('body', -1.5, 11.2, -4.6, 3, 9, .8, 'page')
box('body', -1.9, 10.6, -4.9, 3.8, 1, 1.3, 'trim')
box('body', -1.1, 19, -5, 2.2, 2.2, .8, 'seal')

look('corrector', 'feet')
ring('shin', 7.4, 11.2, .47, 'leather')
box('shin', -2.8, 9.4, -2.8, 4.75, 1.6, 5.6, 'trim')
sabaton('leather', 'leather', 10)
box('foot', -1, 10.9, -5.7, 1.6, 1.1, 1.4, 'leather')

look('chronicler', 'head')  # A hat that has seen all the roads, a little crooked, with her quill.
for bone_, x, y, z, w, h, d, role_ in (('head', -7.6, -.9, -7.4, 15.2, 1, 14.8, 'leather'), ('head', -4.8, -5, -4.8, 9.6, 4.2, 9.6, 'leather'),
                                       ('head', -3.9, -6.6, -3.4, 7.8, 1.8, 7.2, 'leather'), ('head', -5.1, -2.6, -5.1, 10.2, 1.8, 10.2, 'scarf')):
    box(bone_, x, y, z, w, h, d, role_, at=(0, -6.6, 0), turn=(-5, 0, 4))
pair('head', -2.8, -.5, -5.4, 3, 1, 10.8, 'leather', at=(-7.2, -6.9, 0), turn=(-5, 0, -24))
box('head', -.25, -12.6, -2.5, .5, 13, 5, 'quill', at=(5.3, -7.4, .2), turn=(-46, 0, 10))

look('chronicler', 'chest')
shell('body', -.2, 9.4, .65, 'plate')
box('body', -1.5, 1, -3, 3, 8.2, .7, 'trim')
box('body', -.8, -5.8, -.5, 1.6, 11.2, .9, 'leather', at=(-.4, 4.8, -2.9), turn=(0, 0, -36))
shell('body', 9, 10.6, .95, 'leather')
box('body', -1.1, 8.8, -3.4, 2.2, 2, .8, 'trim')
box('body', -5, -1.5, -3.5, 10, 2.4, 7, 'scarf')
box('body', -1.1, 0, -.4, 2.2, 6.6, .9, 'scarf', at=(-2, .2, -3.7), turn=(-3, 0, 8))
box('body', -1.5, -.9, -.6, 3, 2, 1.2, 'scarf', at=(-2, .4, -3.7), turn=(0, 0, 8))
# The book: two covers, the leaves between them and the back, on two straps.
for x, y, z, w, h, d, role_ in ((-4.4, -5.4, -1.7, 8.8, 10.8, .9, 'cover'), (-4.4, -5.4, 1.1, 8.8, 10.8, .9, 'cover'), (-3.8, -4.9, -.9, 7.8, 9.8, 2.2, 'leaves'),
                                (3.7, -5.4, -.9, .9, 10.8, 2.1, 'leather'), (-4.7, -3.4, -1.9, 9.6, 1.2, 4.1, 'leather'), (-4.7, 2.4, -1.9, 9.6, 1.2, 4.1, 'leather')):
    box('body', x, y, z, w, h, d, role_, at=(0, 6.8, 4.7), turn=(0, 0, 7))
for x, long_, lean, back in ((-3.6, 6.4, -20, 6), (-1.6, 5, -5, 10), (3.2, 5.6, 16, 7)):
    box('body', -.8, -long_, -.8, 1.6, long_, 1.6, 'page', at=(x, 1.8, 4.6), turn=(-back, 0, lean))
    box('body', -1, -long_ + 1.6, -1, 2, .9, 2, 'scarf', at=(x, 1.8, 4.6), turn=(-back, 0, lean))
box('body', .9, 9.2, -5.1, 4.4, 4.2, 2.2, 'leather')
box('body', .7, 8.9, -5.4, 4.8, 2.2, 2.8, 'cover')
box('body', 2.5, 10.6, -5.8, 1.2, 1.4, .8, 'trim')
box('body', 1.6, 7, -4.4, 2.8, 2.6, .8, 'page')
box('arm', -2.6, -.7, -2.7, 4.8, 7.4, 5.4, 'plate')
box('arm', -3, -1.1, -2.9, 5, 2, 5.8, 'leather')
box('fore', -2.55, 5.4, -2.6, 4.9, 1.8, 5.2, 'plate')
box('fore', -2.9, 7, -2.9, 5.5, 1.6, 5.8, 'trim')
ring('fore', 9.2, 12.1, .15, 'stain')

look('chronicler', 'legs')
shell('body', 10.3, 12.2, 1.05, 'plate')
box('body', -1.8, 11.6, 2.2, 3.6, 7.6, .9, 'plate')
box('leg', -3.5, 0, -3.1, 1, 6.6, 6.2, 'plate')
box('leg', -3.2, .1, -3.4, 2.8, 6.4, .9, 'plate')
box('leg', -3.2, .1, 2.6, 5, 6.4, .9, 'plate')
box('shin', -3.8, 6, -3.3, 1, 3.4, 6.6, 'plate')
box('shin', -3.4, 6.1, -3.6, 2.8, 3.2, .9, 'plate')
box('shin', -3.4, 6.1, 2.8, 5.1, 3.2, .9, 'plate')
box('leg', -3.8, 1.4, -2, .8, 4, 4, 'patch')
box('leg', -3.1, 2.6, -3.7, 2.6, 3, .8, 'patch', side='left')

look('chronicler', 'feet')
ring('shin', 7, 11.2, .55, 'leather')
box('shin', -2.8, 8.4, -2.8, 4.75, 1.4, 5.6, 'cover')
sabaton('leather', 'cover')

# Kinds of armour --------------------------------------------------------------------------------------------------------
# What each one adds to the head and the chest of every class.

ORNAMENTS = {}


def ornament(kind, slot):
    global current
    current = ORNAMENTS.setdefault(kind, {}).setdefault(slot, [])


ornament('chain', 'head')
box('head', -5, -1.4, 0, 10, 2.6, 5.2, 'mail')
ornament('chain', 'chest')
ring('arm', 2.8, 5.8, .42, 'mail')
ornament('gold', 'head')
for x in (-3.6, -.6, 2.4):
    box('head', x, -10.6 if x == -.6 else -9.9, -5.6, 1.2, 2.6, .9, 'trim')
ornament('gold', 'chest')
pair('body', -.7, 0, -.4, 1.4, 1.4, .8, 'gem', at=(-3.4, .8, -3.3), turn=(0, 0, 45))
ornament('diamond', 'head')
box('head', -1, -3, -1, 2, 3.4, 2, 'gem', at=(0, -8.2, -5), turn=(18, 45, 0))
ornament('diamond', 'chest')
box('arm', -.9, -3.4, -.9, 1.8, 3.6, 1.8, 'gem', at=(-1.8, -1.2, .8), turn=(-10, 30, -20))
box('arm', -.6, -2.4, -.6, 1.2, 2.6, 1.2, 'gem', at=(-3, -.8, -1), turn=(14, 20, -40))
ornament('netherite', 'head')
pair('head', -.8, -.8, 0, 1.6, 1.6, 5, 'horn', at=(-4.6, -6.6, -1.6), turn=(28, -24, 0))
ornament('netherite', 'chest')
box('arm', -.7, -2.8, -.7, 1.4, 3, 1.4, 'horn', at=(-3, -1, -1.6), turn=(10, 0, -46))
box('arm', -.7, -2.8, -.7, 1.4, 3, 1.4, 'horn', at=(-3, -1, 1.6), turn=(-10, 0, -46))
ornament('turtle', 'head')
box('head', -3.4, -10, -3.4, 6.8, 1.4, 6.8, 'scale')
ornament('turtle', 'chest')
box('body', -4, .6, 2.6, 8, 8.6, 1.6, 'scale')
box('body', -2.6, 2, 3.8, 5.2, 5.8, 1.2, 'scale')
ornament('scrap', 'head')
box('head', 2.6, -11, 1, 1.6, 3.4, 1.6, 'trim')
box('head', 2.3, -11.6, .7, 2.2, .9, 2.2, 'plate')
ornament('scrap', 'chest')
box('body', 1.4, 1, 2.6, 2, 8, 2, 'trim')
box('body', -3.4, 2.4, 2.6, 4, 4, 1.4, 'plate')
ornament('bone', 'head')
pair('head', -.5, 0, -.5, 1, 2.6, 1, 'horn', at=(-2, -6.2, -5.4), turn=(-8, 0, 0))
pair('head', -.45, 0, -.5, .9, 1.8, 1, 'horn', at=(-3.8, -6.2, -5.3), turn=(-8, 0, 0))
ornament('bone', 'chest')
box('arm', -3.2, -2.2, -2.7, 4.8, 1.4, 5.4, 'fur')
box('arm', -.5, -2.8, -.5, 1, 3, 1, 'horn', at=(-2.8, -1.4, 0), turn=(0, 0, -30))
ornament('royal', 'head')
for x in (-4.2, -.8, 2.6):
    box('head', x, -11.4 if x == -.8 else -10.4, -5.5, 1.6, 3.4, 1, 'trim')
box('head', -.6, -9.2, -5.9, 1.2, 1.2, .8, 'gem')
ornament('royal', 'chest')
box('body', -5, -1.2, -3.2, 10, 2.2, 6.4, 'fur')

# The lords, one for each evil people (stronghold/LordKind.java), and the dark king: nobody should take them for anybody else.

def horn(slot_bone, at, side_turn, segments, role='horn', back=0):
    """A horn that bends: each segment is (length, thickness, how much it turns more)."""
    x, y, z = at
    turn = side_turn
    for length, thick, more in segments:
        pair(slot_bone, -thick / 2, -length, -thick / 2, thick, length + .4, thick, role, at=(x, y, z), turn=(back, 0, turn))
        x += math.sin(math.radians(turn)) * length
        y -= math.cos(math.radians(turn)) * length
        z += math.sin(math.radians(back)) * -length
        turn += more


def spikes(bone, *each, role='horn'):
    """Spikes of a limb: (x, y, z, length, lean outwards, lean forwards)."""
    for x, y, z, length, out, fore in each:
        box(bone, -.6, -length, -.6, 1.2, length + .4, 1.2, role, at=(x, y, z), turn=(fore, 0, out))


ornament('warlord', 'head')
horn('head', (-4.6, -6.6, 0), -78, [(3, 2.2, 38), (3, 1.7, 34), (2.4, 1.1, 0)])
pair('head', -.6, -2.6, -.6, 1.2, 3, 1.2, 'horn', at=(-2.6, -.6, -5.3), turn=(8, 0, -8))
box('head', -1.4, -9.4, -5.6, 2.8, 2.8, 1.2, 'horn')
ornament('warlord', 'chest')
box('body', -4.9, -.9, -3, 9.8, 2.2, 6, 'fur')
box('arm', -3.6, -2.7, -3, 5.2, 2.8, 6, 'plate')
spikes('arm', (-2.8, -1.8, -1.7, 3.6, -38, 12), (-3.2, -1.6, 1.4, 3.2, -52, -14), (-1.2, -2.4, 0, 3, -14, 0))
box('body', -1.7, 8.2, -3.9, 3.4, 3.2, 1.4, 'horn')
ornament('warlord', 'legs')
box('shin', -.7, -1.2, -.7, 1.4, 2, 1.4, 'horn', at=(-.2, 5.8, -3), turn=(62, 0, 0))

ornament('bomb_king', 'head')
box('head', -2.1, -13, -2.1, 4.2, 4.2, 4.2, 'plate')
box('head', -.8, -14, -.8, 1.6, 1.2, 1.6, 'trim')
box('head', -.35, -2.4, -.35, .7, 2.6, .7, 'leather', at=(0, -13.6, 0), turn=(0, 0, 24))
box('head', -.7, -3.4, -.7, 1.4, 1.4, 1.4, 'gem', at=(0, -13.6, 0), turn=(0, 0, 24))
pair('head', -1.5, -1.5, 0, 3, 3, 1.2, 'gem', at=(-2.1, -7.4, -5.9), turn=(-14, 0, 0))
ornament('bomb_king', 'chest')
for i, x in enumerate((-3.2, -.9, 1.4)):
    box('body', x, 2.2 + i * 2, -4.5, 2.2, 2.2, 2, 'plate')
    box('body', x + .7, 1.5 + i * 2, -3.9, .8, .8, .8, 'gem')
box('body', -3.4, .8, 2.7, 3, 8, 2.6, 'plate')
box('body', .4, .8, 2.7, 3, 8, 2.6, 'plate')
box('arm', -3.3, -2.5, -2.8, 4.9, 2.2, 5.6, 'trim')
ornament('bomb_king', 'legs')
box('leg', -3.2, 3, -1.2, 1.2, 3, 2.4, 'plate')

ornament('night_matron', 'head')
for x, y, turn, long in ((-2.6, -9.6, -52, 3.4), (-4.7, -11.6, -14, 3.4), (-5.3, -14.4, 24, 3)):
    pair('head', -.7, -long, -.6, 1.4, long + .5, 1.2, 'trim', at=(x, y, -1), turn=(0, 0, turn))
box('head', -1.1, -1.1, -.6, 2.2, 2.2, 1.2, 'gem', at=(0, -9.8, -4.6), turn=(0, 0, 45))
ornament('night_matron', 'chest')
spikes('arm', (-2, -1.6, -1.8, 4.6, -30, 24), (-2.6, -1.4, 0, 5.4, -44, 0), (-2, -1.6, 1.8, 4.6, -30, -24), role='trim')
pair('body', -.6, -9, -.3, 5, 10, .7, 'wing', at=(-1.8, 5.6, 2.9), turn=(14, 18, -42))
box('body', -1, -1, -.6, 2, 2, 1, 'gem', at=(0, 3, -3.4), turn=(0, 0, 45))
ornament('night_matron', 'feet')
box('foot', -.5, -3, -.4, 1, 3.2, .9, 'trim', at=(-2.3, 9.6, 0), turn=(0, 0, -28))

ornament('mountain_eater', 'head')
for x, y, z, w, h, d, lean in ((0, -8, -2.6, 3.6, 3, 3, 10), (-1, -8, .4, 4, 4, 3, -8), (.8, -7.6, 3, 3.4, 3, 3, -26)):
    box('head', -w / 2, -h, -d / 2, w, h + .6, d, 'plate', at=(x, y, z), turn=(-lean, 0, lean))
pair('head', -1, -2, -1, 2, 3.4, 2, 'horn', at=(-3, -.4, -5.2), turn=(10, 0, -14))
ornament('mountain_eater', 'chest')
box('arm', -4.4, -4.2, -3.4, 6, 4.6, 6.8, 'plate')
box('arm', -1.4, -2.8, -1.4, 2.8, 3, 2.8, 'plate', at=(-2.6, -3.6, .8), turn=(8, 24, -22))
box('body', -3, 1.4, -4.2, 6, 5, 1.8, 'plate')
box('body', -3.8, .4, 2.6, 7.6, 7, 2.6, 'plate')
ornament('mountain_eater', 'legs')
box('shin', -2.9, 5.2, -3.6, 4.6, 3, 1.6, 'plate')
ornament('mountain_eater', 'feet')
box('foot', -2.9, 9, -5, 4.8, 3.1, 3, 'plate')

ornament('lich', 'head')
for x, tall in ((-4.1, 3.4), (-2.2, 4.6), (0, 6.4), (2.2, 4.6), (4.1, 3.4)):
    box('head', x - .6, -8 - tall, -5.5, 1.2, tall + 1.4, 1.1, 'horn')
for x in (-3.4, 3.4):
    box('head', x - .6, -11.4, 3.8, 1.2, 4, 1.1, 'horn')
box('head', -.8, -9, -6, 1.6, 1.8, .9, 'gem')
ornament('lich', 'chest')
for i, y in enumerate((1.4, 3.6, 5.8, 8)):
    pair('body', -4.7 + i * .2, y, -3.6, 3.6 - i * .2, 1.1, 1.2, 'horn')
box('body', -.6, .6, -3.7, 1.2, 9.4, 1, 'horn')
box('arm', -3.5, -3.6, -2.2, 4, 3.8, 4.2, 'horn')
box('arm', -3.9, -2.4, -1.5, .6, 1.1, 1.1, 'gem')
box('arm', -3.9, -2.4, .4, .6, 1.1, 1.1, 'gem')
ornament('lich', 'legs')
box('leg', -3, .2, -2.7, 1, 5.6, 5.2, 'cloth')

ornament('plague_king', 'head')
box('head', -2, -10, -6.4, 4, 2.6, 5.4, 'horn')
box('head', -1.3, -8.8, -8.4, 2.6, 1.6, 2.4, 'horn')
pair('head', -1.7, -9.3, -6.7, .9, .9, .5, 'gem')
pair('head', -.9, -2.6, -.3, 1.8, 3, .7, 'fur', at=(-2.4, -9, -1.8), turn=(-10, 0, -30))
pair('head', -.45, 0, -.45, .9, 2.6, .9, 'trim', at=(-5, -2.8, -1), turn=(0, 0, 8))
ornament('plague_king', 'chest')
box('body', -4.9, -1, -3.1, 9.8, 2.8, 6.2, 'fur')
for x, y in ((-3.4, 7.4), (-1, 8), (1.4, 7.2)):
    box('body', x, y, -4.2, 1.7, 2.6, 1.5, 'gem')
    box('body', x + .35, y - .8, -3.9, 1, .9, .9, 'leather')
box('arm', -3.4, -2.4, -2.8, 5, 3, 5.6, 'fur')
spikes('arm', (-2.6, -1.6, 0, 3, -48, 0))
ornament('plague_king', 'legs')
box('leg', -2.9, 1, -2.8, 4.6, 4.6, 1, 'fur')

ornament('tide_lord', 'head')
for z, tall in ((-4, 3), (-1.8, 4.6), (.6, 5.4), (3, 4)):
    box('head', -.5, -7.6 - tall, z, 1, tall, 2.2, 'wing')
pair('head', -.4, -3.6, 0, .8, 5, 4, 'wing', at=(-4.9, -4.2, -.6), turn=(0, -34, -8))
box('head', -.9, -8.2, -5.8, 1.8, 1.8, .9, 'gem')
ornament('tide_lord', 'chest')
box('arm', -3.8, -3, -3, 5.4, 2.4, 6, 'scale')
box('arm', -4.2, -1.2, -2.6, 2.4, 2.6, 5.2, 'scale')
spikes('arm', (-2.4, -2.6, 1.8, 3.2, -26, -26), (-2.4, -2.6, -1.8, 3.2, -26, 26))
box('body', -.6, -.6, 2.6, 1.2, 9.6, 3, 'wing')
box('body', -1.3, 2, -3.9, 2.6, 2.6, 1.2, 'gem')
ornament('tide_lord', 'legs')
box('leg', -3.2, 0, -2.7, 1.2, 5.4, 5.2, 'scale')
ornament('tide_lord', 'feet')
box('foot', -3, 6.6, -.6, .9, 4, 3.4, 'wing')

ornament('archdemon', 'head')
horn('head', (-4.2, -7.4, -.6), -46, [(3.4, 2.4, -26), (3.2, 2, 50), (3, 1.5, 44), (2.4, 1, 0)], back=8)
box('head', -.8, -10.6, -5.7, 1.6, 3.4, 1.1, 'gem')
ornament('archdemon', 'chest')
box('body', -1.6, -1.6, -.7, 3.2, 3.2, 1.4, 'gem', at=(0, 4, -3.5), turn=(0, 0, 45))
box('arm', -3.8, -2.9, -3, 5.4, 3, 6, 'plate')
spikes('arm', (-3, -2, -1.8, 4, -34, 16), (-3, -2, 1.8, 4, -34, -16), role='gem')
pair('body', -.5, -12, -.4, 7, 13, .8, 'wing', at=(-1.6, 6, 2.9), turn=(12, 26, -48))
ornament('archdemon', 'legs')
spikes('shin', (-.2, 6.6, -2.7, 2.8, 0, 32))
ornament('archdemon', 'feet')
box('foot', -2.2, 9, -5, 1, 1.4, 1.8, 'gem')
box('foot', .4, 9, -5, 1, 1.4, 1.8, 'gem')

ornament('dark_king', 'head')
for x, tall in ((-4.6, 4.4), (-2.4, 3), (0, 6), (2.4, 3), (4.6, 4.4)):
    box('head', x - .8, -8.2 - tall, -5.8, 1.6, tall + 1, 1.2, 'trim')
for x in (-4.6, 0, 4.6):
    box('head', x - .8, -11.6, 4.4, 1.6, 4.2, 1.2, 'trim')
pair('head', -5.7, -11, -.8, 1.2, 3.8, 1.6, 'trim')
box('head', -1, -10, -6.4, 2, 2.2, .9, 'gem')
ornament('dark_king', 'chest')
box('body', -5.2, -1.6, -3.4, 10.4, 3, 6.8, 'fur')
box('arm', -3.8, -2.9, -3, 5.4, 3.2, 6, 'plate')
spikes('arm', (-2.8, -2, -1.8, 4, -34, 12), (-3.2, -1.8, 0, 5, -48, 0), (-2.8, -2, 1.8, 4, -34, -12), role='trim')
box('body', -1.4, -1.4, -.7, 2.8, 2.8, 1.2, 'gem', at=(0, 4.2, -3.4), turn=(0, 0, 45))
box('body', -4.6, 1, 2.8, 9.2, 13.5, .9, 'cloth')
ornament('dark_king', 'legs')
box('leg', -3.1, 0, -2.8, 1.1, 5.8, 5.4, 'cloth')
spikes('shin', (-.2, 6.4, -2.7, 2.4, 0, 28), role='trim')

# Those who founded the guilds and wait under their halls.

ornament('fallen_champion', 'head')
box('head', -.7, -13.4, -3.4, 1.4, 4.6, 7.6, 'fur')
box('head', -.9, -9.2, -4.6, 1.8, 1.4, 9.4, 'trim')
box('head', -4.7, -5.4, -5.4, 9.4, 1.4, 1.2, 'trim')
pair('head', -.5, -4.2, -5.3, 1.2, 4.6, 1.1, 'plate', at=(-2.9, -.2, 0), turn=(0, 0, 4))
ornament('fallen_champion', 'chest')
box('arm', -3.9, -3.2, -3.1, 5.6, 2.6, 6.2, 'plate')
box('arm', -4.3, -1, -2.8, 3.4, 2, 5.6, 'trim')
box('arm', -4.1, .8, -2.4, 2.4, 1.8, 4.8, 'plate')
box('body', -1.5, 2.2, -3.8, 3, 3.6, 1.2, 'gem')
pair('body', -4.6, .6, -3.5, 3, 1.2, 1, 'trim')
box('body', -4.4, .2, 2.7, 6.4, 14.5, .8, 'cloth')
box('body', 2, .2, 2.7, 2.6, 9, .8, 'cloth')
ornament('fallen_champion', 'legs')
box('leg', -3.1, 0, -2.8, 1.2, 5, 5.4, 'plate')
box('shin', -1.6, 4.8, -3.4, 3, 2.4, 1.4, 'trim')

ornament('smuggler_queen', 'head')
box('head', -6.6, -8.2, -6, 13.2, 1, 11.4, 'leather')
box('head', -4.4, -11.4, -4.2, 8.8, 3.6, 8.2, 'leather')
pair('head', -.5, -3, -5.6, 1, 3.4, 11, 'leather', at=(-6.4, -7.6, -.2), turn=(0, 0, -16))
box('head', -4.6, -9.2, -4.5, 9.2, 1.1, 8.8, 'trim')
box('head', -.4, -7.4, -1, .9, 8, 2.6, 'wing', at=(4.2, -9.6, .6), turn=(-26, 0, 24))
box('head', -1, -10.4, -5, 2, 2, .8, 'gem')
ornament('smuggler_queen', 'chest')
for i in range(5):
    box('body', -3.8 + i * 1.6, 1.4 + i * 1.7, -3.9, 1.7, 1.9, 1.6, 'gem' if i % 2 else 'leather')
pair('body', -5, -2.6, -.6, 2.4, 4.6, 4, 'cloth', at=(0, 0, 0), turn=(0, 0, 6))
box('body', -4.4, 8.4, -3.2, 8.8, 1.8, 6.4, 'trim')
box('arm', -3.4, -2.4, -2.8, 5, 1.6, 5.6, 'trim')
box('arm', -3.5, 6.2, -2.7, 4.8, 2.6, 5.4, 'cloth')
box('body', -4.6, 6, 2.7, 9.2, 9, .8, 'cloth')
ornament('smuggler_queen', 'legs')
box('leg', -3.7, 1.6, -1.6, 1.6, 3.6, 3.2, 'leather')
ornament('smuggler_queen', 'feet')
box('foot', -2.8, 5.6, -2.8, 4.8, 1.6, 5.6, 'leather')

ornament('forge_master', 'head')
box('head', -4.8, -6.4, -6.2, 9.6, 5, 1.6, 'plate')
box('head', -3.2, -5, -6.7, 6.4, 1.5, .8, 'gem')
box('head', -5, -9.6, -4.8, 10, 1.6, 9.8, 'trim')
pair('head', -1.3, -4.4, -1.3, 2.6, 5, 2.6, 'plate', at=(-3.4, -8.6, 2.4), turn=(-10, 0, -10))
ornament('forge_master', 'chest')
box('arm', -4.6, -3.8, -2.2, 6.4, 1.8, 4.4, 'plate')
box('arm', -3.6, -2, -1.4, 4.4, 1.4, 2.8, 'plate')
box('arm', -4.2, -.8, -2.6, 5.6, 1.6, 5.2, 'trim')
box('body', -3.6, 1, 2.7, 7.2, 8.4, 3.2, 'plate')
box('body', -2.4, 3, 5.6, 4.8, 3.6, .8, 'gem')
pair('body', -1.1, -8, -1.1, 2.2, 9, 2.2, 'trim', at=(-2.5, 2, 4.6), turn=(-8, 0, -8))
pair('body', -.8, -9, -.8, 1.6, 1.2, 1.6, 'gem', at=(-2.5, 2, 4.6), turn=(-8, 0, -8))
box('body', -3.4, 2, -3.9, 6.8, 12, 1, 'leather')
box('body', -1.4, 3.4, -4.4, 2.8, 2.8, .8, 'gem')
ornament('forge_master', 'legs')
box('shin', -2.9, 4.4, -3.5, 4.6, 3, 1.4, 'plate')
ornament('forge_master', 'feet')
box('foot', -2.9, 9, -4.8, 4.8, 3.1, 2.8, 'trim')

ornament('lost_archmage', 'head')
for k in range(8):
    turn = k * 45
    box('head', -.5, -8.4 if k % 2 else -10.4, -.4, 1, 2.6 if k % 2 else 4.6, .8, 'trim' if k % 2 else 'gem', at=(0, -6, 5.6), turn=(0, 0, turn))
box('head', -4.8, -8.8, -4.8, 9.6, 1.2, 9.6, 'trim')
box('head', -.8, -.8, -.5, 1.6, 1.6, 1, 'gem', at=(0, -8.4, -5.3), turn=(0, 0, 45))
ornament('lost_archmage', 'chest')
pair('body', -.5, -7, -1, 1, 8, 5, 'cloth', at=(-3.8, 1.4, 1), turn=(-14, 0, -30))
for x, y, tall, out in ((-2.6, -1.6, 4.4, -28), (-1, -2.2, 3.2, -8), (-3.2, -.6, 3, -58)):
    box('arm', -.7, -tall, -.7, 1.4, tall, 1.4, 'gem', at=(x, y, 0), turn=(0, 0, out))
box('arm', -3.3, -2.2, -2.7, 4.8, 1.6, 5.4, 'trim')
box('body', -1.3, -1.3, -.6, 2.6, 2.6, 1.2, 'gem', at=(0, 3.6, -3.4), turn=(0, 0, 45))
box('body', -.8, 5.6, -3.4, 1.6, 9.4, .8, 'trim')
box('body', -4.6, 9, 2.6, 9.2, 6, .8, 'cloth')
box('arm', -3.4, 5.4, -2.8, 4.9, 4.2, 5.6, 'cloth')
ornament('lost_archmage', 'legs')
box('leg', -3, 0, -2.8, 1, 7.6, 5.6, 'cloth')
box('leg', -2.6, 0, 2.2, 4.4, 7.6, .9, 'cloth')

# The one who crosses people out: whoever wears his armour carries his ruff, his collar, his quills and his seal.

ornament('corrector', 'head')
box('head', -4.2, -6.5, -5, 8.4, 3.9, 1, 'mask', face=True)
ornament('corrector', 'chest')
box('body', -5.2, -1.7, -3.6, 10.4, 1.8, 7.2, 'pleat')
box('body', -5.6, -7.8, 0, 11.2, 8.4, .9, 'plate', at=(0, 0, 4), turn=(-10, 0, 0))
box('body', -5.2, -7.3, -.5, 10.4, 7.4, .8, 'page', at=(0, 0, 4), turn=(-10, 0, 0))
pair('body', -.5, -6.6, -6.4, .9, 7, 6.8, 'plate', at=(-5.6, .2, 4.4), turn=(-8, -10, -16))
pair('body', .1, -6.1, -5.9, .8, 6, 6.2, 'page', at=(-5.6, .2, 4.4), turn=(-8, -10, -16))
for i, (x, long_, lean) in enumerate(((-2.6, 14, -56), (-1.6, 15, -34), (1.6, 15, 34), (2.6, 14, 56))):
    box('body', -2.5, -long_, -.25, 5, long_, .5, 'quill' if i % 3 else 'plume', at=(x, 4.4, 5.4 + (i % 3 > 0) * .6), turn=(-8, 0, lean))
for y in (3, 5.2):
    box('body', -4.6, y, 3, 9.2, 2, 2.6, 'page')
pair('body', -3.2, 2.8, 2.8, 1.2, 4.6, 3, 'stroke')
box('body', -1.5, -1.5, -.5, 3, 3, 1, 'stroke', at=(2.9, 3.6, -3.9), turn=(0, 0, 45))
box('body', -1.3, -1.3, -.8, 2.6, 2.6, 1.4, 'seal', at=(2.9, 3.6, -3.9), turn=(0, 0, 8))
ornament('corrector', 'legs')
pair('body', -4.5, 10.4, 4.4, 4.2, 6.4, .9, 'plate')
pair('body', -4.8, 16.4, 4.65, 4.2, 6, .9, 'plate')

# The colours: metal, trim, leather and gem. The cloth is dyed by the player and the bone is always bone.
PALETTES = {
    'plain': ('9A9CA4', '6E7078', '6A4A32', '9FC0D8'),
    'leather': ('9A6540', 'C9A66B', '6E4528', 'B4783C'),
    'chain': ('8C919C', 'B4B9C4', '5A4636', '7F9BB8'),
    'iron': ('C4C8CE', '8A8F9A', '6A4A32', '6FA8D8'),
    'gold': ('F0C040', 'FFE48A', '8A3A2E', 'D8344A'),
    'diamond': ('4FD6CE', 'D8F6F2', '2C4E6E', '7AF0FF'),
    'netherite': ('4C444C', '8A6A4E', '32282E', 'FF7A2C'),
    'turtle': ('4FA650', 'C8B884', '6A5634', '8CE07A'),
    'scrap': ('A8683C', 'D0A048', '5C4030', '7ADCC8'),
    'bone': ('8A5236', 'E6DEC2', '5E3A26', 'C8442E'),
    'royal': ('E0B040', 'FFE9A0', '6A1E4A', 'C8243C'),
    'warlord': ('3E3A40', 'B02A1E', '4A2C1E', 'E04A22'),
    'bomb_king': ('B8742C', 'E8B840', '5A3A22', 'F05A1E'),
    'night_matron': ('2E2644', 'B9A8E6', '1E1830', 'C050F0'),
    'mountain_eater': ('7E8078', '5E7A40', '5A4A34', 'C8B060'),
    'lich': ('34424A', '6FB8A8', '26303A', '58F0C8'),
    'plague_king': ('5E5A34', '8E7A3C', '4A3626', 'A8D428'),
    'tide_lord': ('1E6E74', 'E0B858', '2A4A4A', '40D0F0'),
    'archdemon': ('4A1A1E', '8A2A1E', '2A1214', 'FF8A20'),
    'dark_king': ('26222C', 'C89A3C', '3A1420', 'E02038'),
    'fallen_champion': ('8E98A6', 'C8A24A', '5A1E22', '9CE8FF'),
    'smuggler_queen': ('3A5A5E', 'F0C24A', '4A2A34', 'FFD84A'),
    'forge_master': ('5A4A44', 'C8743A', '4A2E20', 'FF6A1E'),
    'lost_archmage': ('3E3A78', 'E8DCA0', '2A2450', '8A7CFF'),
    'corrector': ('34303C', 'E6D9BC', '201C24', 'C8202A'),
    'chronicler': ('B98848', 'E8D8B0', '6E4628', '5F88B0'),
}
KINDS = {
    'minecraft:leather': 'leather', 'minecraft:chainmail': 'chain', 'minecraft:iron': 'iron', 'minecraft:gold': 'gold', 'minecraft:diamond': 'diamond',
    'minecraft:netherite': 'netherite', 'minecraft:turtle': 'turtle', 'medievalrpg:scrap': 'scrap', 'medievalrpg:hunter': 'bone', 'medievalrpg:royal': 'royal',
}
LORDS = ('warlord', 'bomb_king', 'night_matron', 'mountain_eater', 'lich', 'plague_king', 'tide_lord', 'archdemon', 'dark_king',
         'fallen_champion', 'smuggler_queen', 'forge_master', 'lost_archmage', 'corrector')
KINDS.update({'medievalrpg:' + lord: lord for lord in LORDS})

# Paint ------------------------------------------------------------------------------------------------------------------

EMPTY = None


def worked(kind, x, y, w, h, rng):
    """The surface of a plate of each kind: how light and of which colour."""
    tone = .60 - .16 * y / max(1, h - 1) + rng.uniform(-.025, .025)
    inside = 0 < x < w - 1 and 0 < y < h - 1
    if kind == 'leather':
        if inside and w > 3 and h > 3 and (x in (1, w - 2) and y % 2 or y in (1, h - 2) and x % 2):
            return .8, TRIM
        return tone + rng.uniform(-.06, .05), METAL
    if kind == 'chain':
        return (.6 if (x + y) % 2 else .42) + (.05 if y % 2 else -.03) - .08 * y / max(1, h), METAL
    if kind == 'gold':
        if inside and w > 3 and h > 3:
            wave = (y - h / 2) - math.sin(x * 1.25) * min(1.6, h / 4)
            if abs(wave) < .55:
                return .92, TRIM
            if abs(wave - 1) < .5:
                return .3, METAL
        return tone + .06, METAL
    if kind == 'diamond':
        band = (x + 2 * y) % 7
        return (.86 if band == 0 else .68 if band < 3 else .5 if band < 5 else .4), METAL
    if kind == 'netherite':
        if inside and rng.random() < .045:
            return .75, GEM
        return tone - .06 + (.1 if (x * 3 + y * 5) % 11 == 0 else 0), METAL
    if kind == 'turtle':
        cell = (x + (2 if (y // 3) % 2 else 0)) % 4
        return (.26 if y % 3 == 0 or cell == 0 else .7 if cell == 1 else .54), METAL
    if kind == 'scrap':
        patch = zlib.crc32(b'%d %d' % (x // 4, y // 3)) % 5
        if inside and x % 4 == 0 and y % 3 == 0:
            return .85, TRIM
        return tone + (-.14, 0, .1, .04, -.06)[patch] + rng.uniform(-.05, .05), TRIM if patch == 2 else METAL
    if kind == 'bone':
        if inside and y % 3 == 1:
            return .72, BONE
        return tone - .05 + rng.uniform(-.05, .05), METAL
    if kind == 'royal':
        if inside and w > 4 and h > 3 and (x - w // 2) % 4 == 0 and y % 3 == 1:
            return .95, TRIM
        return tone + .04, METAL
    if kind == 'warlord':  # Beaten black iron, with notches, and red where it was painted.
        if h > 4 and inside and (x + y * 2) % 13 == 0:
            return .85, METAL
        return (.55, TRIM) if h > 4 and y == h // 2 and x % 4 != 3 else (tone + rng.uniform(-.1, .07), METAL)
    if kind == 'bomb_king':  # Riveted brass, sooty at the bottom.
        if inside and x % 3 == 1 and y in (1, h - 2):
            return .95, TRIM
        return tone + .04 - (.2 * y / h if rng.random() < .5 else 0), METAL
    if kind == 'night_matron':  # Dark silk steel with thin lines of moonlight.
        if inside and (x + y) % 6 == 0:
            return .8, TRIM
        return tone + (.12 if (x - y) % 5 == 0 else 0), METAL
    if kind == 'mountain_eater':  # Slabs of stone with moss in the seams.
        seam = y % 4 == 3 or (x + (y // 4) * 3) % 6 == 0
        if seam:
            return .5 + rng.uniform(-.1, .1), TRIM
        return tone + rng.uniform(-.13, .13), METAL
    if kind == 'lich':  # Tarnished plates, with runes that glow.
        if inside and w > 3 and h > 3 and x % 4 == 2 and (y * 3 + x) % 5 < 2:
            return .8, GEM
        return tone - .04 + rng.uniform(-.07, .07), METAL
    if kind == 'plague_king':  # Patches sewn over patches, and mould.
        patch = zlib.crc32(b'%d %d' % (x // 3, y // 3)) % 6
        if x % 3 == 0 and y % 3 != 1:
            return .3, LEATHER
        return (.6, GEM) if patch == 5 and rng.random() < .6 else (tone + (-.12, .06, 0, .1, -.05, 0)[patch] + rng.uniform(-.06, .06), TRIM if patch == 1 else METAL)
    if kind == 'tide_lord':  # Scales of a fish, gold at the rim.
        row, cell = y // 2, (x + (y // 2) % 2 * 2) % 4
        if y == h - 1 and w > 3:
            return .8, TRIM
        return (.3 if y % 2 and cell == 0 else .78 if y % 2 == 0 and cell == 1 else tone), METAL
    if kind == 'archdemon':  # Crust that cools over the fire.
        crack = zlib.crc32(b'%d %d' % ((x * 2 + y) // 5, (y * 2 - x) // 5)) % 7
        if inside and (x * 2 + y) % 5 == 0 and crack < 4:
            return .55 + .25 * y / h, GEM
        return tone + rng.uniform(-.09, .05), METAL
    if kind == 'dark_king':  # Black steel chased with gold.
        if inside and w > 4 and h > 4 and (x in (1, w - 2) or y in (1, h - 2)):
            return .75, TRIM
        return tone + (.14 if (x + 2 * y) % 9 == 0 else 0), METAL
    if kind == 'fallen_champion':  # Good steel once, scratched by everybody who came down.
        if inside and (x * 3 - y * 2) % 11 == 0:
            return .3, METAL
        return (.7, TRIM) if y == h - 1 and w > 3 else (tone + .05 + rng.uniform(-.06, .06), METAL)
    if kind == 'smuggler_queen':  # Silk brocade: small coins in diagonals.
        if inside and (x + y) % 4 == 0 and (x - y) % 4 == 0:
            return .92, TRIM
        return tone + (.07 if (x + y) % 2 else -.05), METAL
    if kind == 'forge_master':  # Riveted plates, red hot at the lower edge.
        if inside and x % 4 == 1 and y == 1:
            return .9, TRIM
        if h > 4 and y >= h - 2:
            return .5 + .3 * (y == h - 1), GEM if rng.random() < .6 else TRIM
        return tone + rng.uniform(-.1, .06), METAL
    if kind == 'lost_archmage':  # The night sky, with its stars.
        star = zlib.crc32(b'%d %d %d' % (x, y, w)) % 13
        if inside and star == 0:
            return .98, TRIM
        return (.75, GEM) if inside and star == 1 else (tone - .05 + .12 * math.sin((x + y) * .8), METAL)
    if kind == 'corrector':  # Black cloth written all over, line by line, and here and there a word crossed out in red.
        if inside and w > 3 and h > 3 and y % 3 == 2:
            word = (x + zlib.crc32(b'%d %d' % (y, w))) // 4
            if zlib.crc32(b'red %d %d %d' % (word, y, w)) % 3 == 0:
                return .6, GEM
            if (x + zlib.crc32(b'%d %d' % (y, w))) % 4 and zlib.crc32(b'ink %d %d' % (word, y)) % 4:
                return .66 + rng.uniform(-.06, .06), METAL
        return tone - .06, METAL
    if kind == 'chronicler':  # Homespun, with patches of whatever there was, sewn on the road.
        sewn = zlib.crc32(b'%d %d %d' % (x // 4, y // 4, w)) % 7
        if w > 5 and h > 5 and sewn == 0:
            return (.34, METAL) if x % 4 in (0, 3) and y % 2 or y % 4 in (0, 3) and x % 2 else (.5 + rng.uniform(-.04, .04), TRIM if zlib.crc32(b'%d' % (x // 4)) % 2 else LEATHER)
        return tone + (.03 if (x + y) % 2 else -.02) + rng.uniform(-.03, .03), METAL
    if kind == 'iron' and inside and w > 4 and h > 3 and x in (1, w - 2) and y in (1, h - 2):
        return .95, METAL
    return tone, METAL


def texel(kind, role, face, x, y, w, h, rng):
    """One pixel of a face: (tone, colour), or nothing."""
    edge = .16 if y == 0 or face == 'top' and x == 0 else -.2 if y == h - 1 or x == w - 1 and w > 2 else .05 if x == 0 else 0
    if role in ('plate', 'visor', 'mail', 'scale'):
        if role == 'visor':
            if face == 'front' and 0 < x < w - 1 and (y == 1 or y > 2 and x % 2 and y < h - 1 and h > 3):
                return .04, METAL
        elif role == 'mail':
            return (.62 if (x + y) % 2 else .28) + (.08 if y % 2 else 0), METAL if kind != 'leather' else TRIM
        elif role == 'scale':
            row, cell = y // 2, (x + (y // 2) % 2 * 2) % 4
            tone, colour = worked(kind, x, y, w, h, rng)
            return (.24 if y % 2 and cell == 0 else .74 if y % 2 == 0 and cell in (1, 2) else tone), METAL
        tone, colour = worked(kind, x, y, w, h, rng)
        return tone + (edge if colour == METAL else 0), colour
    if role == 'trim':
        return .62 + edge * .8 + (.14 if (x + y) % 4 == 0 and w > 3 else 0), TRIM
    if role == 'cloth':
        if y == h - 1 and face not in ('top', 'bottom') and h > 3:
            return .66, TRIM
        return .5 - .1 * y / max(1, h - 1) + (.09 if x % 3 == 1 else -.07 if x % 3 == 2 else 0), CLOTH
    if role == 'leather':
        stitched = w > 4 and h > 2 and y == 1 and x % 2
        return (.85 if stitched else .5 + edge * .7 + rng.uniform(-.05, .05)), LEATHER
    if role == 'gem':
        return .95 if x == 0 and y == 0 else .72 if x + y < (w + h) / 2 - .5 else .45, GEM
    if role == 'feather':
        spine = x == w // 2
        return .78 if spine else .55 if (x + y) % 2 else .38, CLOTH
    if role == 'wing':
        return (.35 if y % 2 and x else .85) - .15 * x / max(1, w), TRIM
    if role == 'fur':
        return .5 + rng.uniform(-.24, .26) + (.12 if y == 0 else -.1 if y == h - 1 else 0), BONE
    if role == 'horn':
        return .8 - .5 * y / max(1, h) + rng.uniform(-.05, .05) if kind != 'netherite' else .7 - .4 * y / max(1, h), BONE if kind != 'netherite' else TRIM
    if role == 'leaf':
        vein = x == w // 2 or (x + y) % 3 == 0
        return (.78 if vein else .5) + edge * .5, METAL if kind != 'leather' else TRIM
    if role == 'blade':
        return (.95 if x == 0 else .6) if y < h - 2 else .3, METAL if y < h - 2 else LEATHER
    # Only on the people of the story.
    if role == 'page':  # Written on, and corrected.
        written = 0 < x < w - 1 and 0 < y < h - 1 and y % 2 == 1
        if written and zlib.crc32(b'%s %d %d' % (kind.encode(), y, h)) % 3 == 1:
            return .6, GEM
        if written and zlib.crc32(b'%d %d %d' % (x, y, w)) % 5:
            return .3, TRIM
        return .66 + edge * .5 + rng.uniform(-.03, .03), TRIM
    if role == 'leaves':  # The edge of a book.
        return (.7 if (y if face in ('top', 'bottom') else x) % 2 else .46) + rng.uniform(-.03, .03), TRIM
    if role == 'cover':
        far = min(x, w - 1 - x) + min(y, h - 1 - y)
        if w > 5 and h > 5:
            if far < 2:
                return .8, TRIM
            if w > 7 and h > 7 and abs(y - (h - 1) / 2) < 2 and 1 < x < w - 2:  # Whose book it is, crossed out.
                return (.25, LEATHER) if y == h // 2 and 2 < x < w - 3 else (.72, TRIM)
            if min(x, w - 1 - x) == 1 or min(y, h - 1 - y) == 1:
                return .3, LEATHER
        return .62 + edge * .6 + rng.uniform(-.04, .04), LEATHER
    if role == 'patch':
        return (.8 if (x + y) % 2 and (x in (0, w - 1) or y in (0, h - 1)) else .46 + rng.uniform(-.04, .04)), GEM
    if role in ('quill', 'plume'):  # Round at the tip, open here and there, and at the end only the shaft.
        off, last = x - w // 2 if w > 1 else 2, round(h * .66)
        wide = 0 if y == 0 or y >= last + 2 else 1 if y == 1 or y >= last else 2
        if face in ('top', 'bottom') or abs(off) > wide or w > 1 and (y, off) in ((5, 2), (7, -2), (last - 1, 2)):
            return None
        if not off:
            return .8 - .2 * y / h, TRIM
        colour = TRIM if role == 'plume' or kind == 'chronicler' and y > h * .3 else GEM
        return ((.5, .64, .4)[(y + abs(off)) % 3] + (.06 if off < 0 else -.04)) if colour == GEM else (.68, .75, .58)[(y + abs(off)) % 3], colour
    if role == 'seal':  # Wax, with something stamped on it.
        return (.34 if (x, y) == (w // 2, h // 2) else .64 + edge * .8), GEM
    if role == 'mask':
        if face == 'front' and y == 2 and min(x, w - 1 - x) in (1, 2):
            return .02, METAL
        if face == 'front' and x == 5 and y != 2:
            return .55, GEM
        return .74 + edge * .5, TRIM
    if role == 'pleat':
        return (.8 if x % 2 else .46) + edge * .4, TRIM
    if role == 'stroke':
        return .58 + rng.uniform(-.14, .14), GEM
    if role == 'scarf':
        return .56 + edge * .6 + (.1 if (x + 2 * y) % 5 == 0 else -.08 if (x + 2 * y) % 5 == 2 else 0), GEM
    if role == 'stain':  # Ink that no soap takes away.
        if face in ('top', 'bottom'):
            return None
        return (.02, METAL) if y >= h - 1 - rng.randrange(3) and rng.random() < .6 else None
    raise ValueError(role)


def faces(u, v, w, h, d):
    return [('top', u + d, v, w, d), ('bottom', u + d + w, v, w, d), ('right', u, v + d, d, h), ('front', u + d, v + d, w, h),
            ('left', u + d + w, v + d, d, h), ('back', u + 2 * d + w, v + d, w, h)]


def pack(pieces, late=()):
    """Gives every size and role a place. Equal boxes share it. The {late} ones, of the special classes, take the picture
    of another of much the same size, or go into the holes that the others leave: adding a class moves nothing."""
    places, sky = {}, [0] * SIZE
    order = lambda k: (-(k[2] + k[3]), -(k[1] + k[3]), k)
    for each in sorted({p['key'] for p in pieces}, key=order):
        role, w, h, d = each
        wide, high = 2 * (w + d), h + d
        x = min(range(SIZE - wide + 1), key=lambda i: max(sky[i:i + wide]))
        y = max(sky[x:x + wide])
        assert y + high <= HEIGHT, 'the texture is full'
        sky[x:x + wide] = [y + high] * wide
        places[each] = x, y
    rows = [0] * HEIGHT  # A bit for each used column.
    for (role, w, h, d), (x, y) in places.items():
        for row in range(y, y + h + d):
            rows[row] |= ((1 << 2 * (w + d)) - 1) << x
    for each in sorted({p['key'] for p in late} - set(places), key=order):
        role, w, h, d = each
        stretch = lambda k: sum(abs(math.log(a / b)) for a, b in zip(k[1:], each[1:]))
        alike = min((k for k in places if k[0] == role), key=stretch, default=None)
        if alike and stretch(alike) < STRETCH:
            for p in late:
                if p['key'] == each:
                    p['key'], p['size'] = alike, list(alike[1:])
            continue
        mask, high = (1 << 2 * (w + d)) - 1, h + d
        spots = ((x, y) for y in range(HEIGHT - high + 1) for x in range(SIZE - 2 * (w + d) + 1)
                 if not any(row & mask << x for row in rows[y:y + high]))
        places[each] = x, y = next(spots, (None, None))
        assert x is not None, 'the texture is full'
        for row in range(y, y + high):
            rows[row] |= mask << x
    return places, max(y + k[2] + k[3] for k, (x, y) in places.items())


def own_places(boxes, taken):
    """A place for each of the {boxes} of one kind, that nobody else uses, in the holes that {taken} leaves."""
    places, rows = dict(taken), [0] * HEIGHT
    for (role, w, h, d), (x, y) in taken.items():
        for row in range(y, y + h + d):
            rows[row] |= ((1 << 2 * (w + d)) - 1) << x
    for each in sorted({p['key'] for p in boxes} - set(places), key=lambda k: (-(k[2] + k[3]), -(k[1] + k[3]), k)):
        role, w, h, d = each
        mask, high = (1 << 2 * (w + d)) - 1, h + d
        places[each] = x, y = next((x, y) for y in range(HEIGHT - high + 1) for x in range(SIZE - 2 * (w + d) + 1)
                                   if not any(row & mask << x for row in rows[y:y + high]))
        for row in range(y, y + high):
            rows[row] |= mask << x
    return places


def main():
    pieces = [p for job, slots in LOOKS.items() if job not in SPECIALS + FIGURES for slot in slots.values() for p in slot['boxes']]
    pieces += [p for kind, slots in ORNAMENTS.items() if kind not in FIGURES for slot in slots.values() for p in slot]
    late = [p for job in SPECIALS for slot in LOOKS[job].values() for p in slot['boxes']]
    own = {kind: [p for slots in (LOOKS[kind], ORNAMENTS.get(kind, {})) for slot in slots.values() for p in (slot['boxes'] if 'boxes' in slot else slot)] for kind in FIGURES}
    for p in pieces + late + sum(own.values(), []):
        p['size'] = [max(1, round(v)) for v in p['box'][3:]]
        p['key'] = (p['role'], *p['size'])
    places, used = pack(pieces, late)
    # The classes can wear the armour of a lord of the story, but not that of the others.
    shared = {p['key'] for job, slots in LOOKS.items() if job not in FIGURES for slot in slots.values() for p in slot['boxes']}
    sheets = {kind: own_places(boxes, {k: at for k, at in places.items() if k in shared} if kind in LORDS else {}) for kind, boxes in own.items()}
    where = {id(p): sheets[kind][p['key']] for kind, boxes in own.items() for p in boxes}

    def written(p):
        out = {'bone': p['bone'], 'box': [round(v, 3) for v in p['box']], 'size': p['size'], 'uv': list(where.get(id(p)) or places[p['key']])}
        if p['side'] != 'both':
            out['side'] = p['side']
        if p['face']:
            out['face'] = True
        if p['turn']:
            out['turn'] = list(p['turn'])
        if p['at']:
            out['at'] = list(p['at'])
        return out

    data = {
        'looks': {job: {slot: {'keeps': each['keeps'], 'closed': each['closed'], 'boxes': [written(p) for p in each['boxes']]} for slot, each in slots.items()} for job, slots in LOOKS.items()},
        'ornaments': {kind: {slot: [written(p) for p in boxes] for slot, boxes in slots.items()} for kind, slots in ORNAMENTS.items()},
        'palettes': PALETTES, 'kinds': KINDS,
    }
    assert all(len(slots) == 4 for slots in LOOKS.values()) and len(LOOKS) == 11 + len(SPECIALS) + len(FIGURES)
    with open(os.path.join(ASSETS, 'armor_looks.json'), 'w') as f:
        json.dump(data, f, separators=(',', ':'))
        f.write('\n')
    out = os.path.join(ASSETS, 'textures/entity/looks')
    os.makedirs(out, exist_ok=True)
    for kind in PALETTES:
        img = Image.new("RGBA", (SIZE, HEIGHT))
        px = img.load()
        for (role, w, h, d), (u, v) in sheets.get(kind, places).items():
            for face, fu, fv, fw, fh in faces(u, v, w, h, d):
                rng = random.Random(zlib.crc32(('%s %s %s %d %d %d' % (kind, role, face, w, h, d)).encode()))
                for y in range(fh):
                    for x in range(fw):
                        painted = texel(kind, role, face, x, y, fw, fh, rng)
                        if painted is None:
                            continue
                        tone, colour = painted
                        if face == 'bottom':
                            tone *= .7
                        px[fu + x, fv + y] = (round(max(0, min(1, tone)) * 255), colour * 40, 0, 255)
        img.save(os.path.join(out, kind + '.png'))
    print('%d boxes, %d places, %d of %d rows used' % (len(pieces) + len(late), len(places), used, HEIGHT))


if __name__ == '__main__':
    main()
