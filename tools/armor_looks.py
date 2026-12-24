"""How each class wears an armour as a look: the boxes over its clothes and the pictures of every kind of armour.

A look is made of three things. The class gives the shape of each piece (LOOKS), the armour gives how its surface is worked
and an ornament (MOTIFS), and its palette gives the colours. The boxes are written for a human body; the game fits them to
every race (client/model/ArmorLooks.java), so nothing here depends on the race. It writes:

  assets/medievalrpg/armor_looks.json                 boxes, palettes and which armour is of which kind
  assets/medievalrpg/textures/entity/looks/<kind>.png tones, not colours: red is how light, green which colour of the palette

Run from the project root: python3 tools/armor_looks.py
"""
import json, math, os, random, zlib
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/medievalrpg')
SIZE = 256
HEIGHT = 128
METAL, TRIM, CLOTH, LEATHER, GEM, BONE = range(6)  # The colours of a palette. The cloth is the one the player dyed.

LOOKS = {}
current = None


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
}
KINDS = {
    'minecraft:leather': 'leather', 'minecraft:chainmail': 'chain', 'minecraft:iron': 'iron', 'minecraft:gold': 'gold', 'minecraft:diamond': 'diamond',
    'minecraft:netherite': 'netherite', 'minecraft:turtle': 'turtle', 'medievalrpg:scrap': 'scrap', 'medievalrpg:hunter': 'bone', 'medievalrpg:royal': 'royal',
}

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
    raise ValueError(role)


def faces(u, v, w, h, d):
    return [('top', u + d, v, w, d), ('bottom', u + d + w, v, w, d), ('right', u, v + d, d, h), ('front', u + d, v + d, w, h),
            ('left', u + d + w, v + d, d, h), ('back', u + 2 * d + w, v + d, w, h)]


def pack(pieces):
    """Gives every size and role a place. Equal boxes share it."""
    places, sky = {}, [0] * SIZE
    for each in sorted({p['key'] for p in pieces}, key=lambda k: (-(k[2] + k[3]), -(k[1] + k[3]), k)):
        role, w, h, d = each
        wide, high = 2 * (w + d), h + d
        x = min(range(SIZE - wide + 1), key=lambda i: max(sky[i:i + wide]))
        y = max(sky[x:x + wide])
        assert y + high <= HEIGHT, 'the texture is full'
        sky[x:x + wide] = [y + high] * wide
        places[each] = x, y
    return places, max(sky)


def main():
    pieces = [p for job in LOOKS.values() for slot in job.values() for p in slot['boxes']]
    pieces += [p for kind in ORNAMENTS.values() for slot in kind.values() for p in slot]
    for p in pieces:
        p['size'] = [max(1, round(v)) for v in p['box'][3:]]
        p['key'] = (p['role'], *p['size'])
    places, used = pack(pieces)

    def written(p):
        out = {'bone': p['bone'], 'box': [round(v, 3) for v in p['box']], 'size': p['size'], 'uv': list(places[p['key']])}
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
    assert all(len(slots) == 4 for slots in LOOKS.values()) and len(LOOKS) == 11
    with open(os.path.join(ASSETS, 'armor_looks.json'), 'w') as f:
        json.dump(data, f, separators=(',', ':'))
        f.write('\n')
    out = os.path.join(ASSETS, 'textures/entity/looks')
    os.makedirs(out, exist_ok=True)
    for kind in PALETTES:
        img = Image.new("RGBA", (SIZE, HEIGHT))
        px = img.load()
        for (role, w, h, d), (u, v) in places.items():
            for face, fu, fv, fw, fh in faces(u, v, w, h, d):
                rng = random.Random(zlib.crc32(('%s %s %s %d %d %d' % (kind, role, face, w, h, d)).encode()))
                for y in range(fh):
                    for x in range(fw):
                        tone, colour = texel(kind, role, face, x, y, fw, fh, rng)
                        if face == 'bottom':
                            tone *= .7
                        px[fu + x, fv + y] = (round(max(0, min(1, tone)) * 255), colour * 40, 0, 255)
        img.save(os.path.join(out, kind + '.png'))
    print('%d boxes, %d places, %d of %d rows used' % (len(pieces), len(places), used, HEIGHT))


if __name__ == '__main__':
    main()
