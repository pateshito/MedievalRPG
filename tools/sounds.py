"""Synthesises the mod's own sounds: what the skills of each kind of class sound like, the roars of the lords and the small
noises of a feast. Writes src/main/resources/assets/medievalrpg/sounds/<group>/*.ogg and the entries of sounds.json of all that
does not speak (tools/villager_voice.py writes the voices), the music and the calls of tools/music.py included.

Needs only the standard library and ffmpeg with libvorbis. Run from the project root:
    python3 tools/sounds.py [names]
"""
import array, concurrent.futures, json, math, os, random, subprocess, sys

from music import CALLS, MUSIC, OUT

RATE = 44100
TAU = 2 * math.pi


class Sound:
    def __init__(self, seconds, seed=1):
        self.out = [0.0] * int(seconds * RATE)
        self.rng = random.Random(seed)

    def envelope(self, n, total, attack, curve):
        """Up in attack seconds, and then down to nothing: the greater the curve, the sooner."""
        t = n / RATE
        up = t / attack if t < attack else 1.0
        return up * (1 - n / total) * math.exp(-curve * t)

    def tone(self, start, seconds, low, high=None, volume=0.5, attack=0.004, curve=4.0, harmonics=((1, 1.0),), bend=1.0, wobble=(0, 0), rough=0.0):
        """From one pitch to another; harmonics are (multiple, weight), wobble the depth and speed of a vibrato, rough a growl."""
        high = low if high is None else high
        total, first = int(seconds * RATE), int(start * RATE)
        phase, grain = 0.0, 0.0
        for n in range(min(total, len(self.out) - first)):
            part = (n / total) ** bend
            freq = low * (high / low) ** part
            if wobble[0]:
                freq *= 1 + wobble[0] * math.sin(TAU * wobble[1] * n / RATE)
            if rough and n % 220 == 0:
                grain = self.rng.uniform(-rough, rough)
            phase += freq * (1 + grain) / RATE
            value = 0.0
            for times, weight in harmonics:
                if freq * times < 16000:
                    value += weight * math.sin(TAU * phase * times)
            self.out[first + n] += value * volume * self.envelope(n, total, attack, curve)
        return self

    def noise(self, start, seconds, low, high=None, volume=0.5, attack=0.004, curve=4.0, width=0.6, bend=1.0, flutter=0.0):
        """Air or rubble around a pitch that goes from low to high; the greater the width, the less of a pitch it has."""
        high = low if high is None else high
        total, first = int(seconds * RATE), int(start * RATE)
        band = deep = 0.0
        for n in range(min(total, len(self.out) - first)):
            freq = min(9000, low * (high / low) ** ((n / total) ** bend))
            f = 2 * math.sin(math.pi * freq / RATE)
            treble = self.rng.uniform(-1, 1) - deep - width * band
            band += f * treble
            deep += f * band
            value = band
            if flutter:
                value *= 1 - 0.5 * (1 + math.sin(TAU * flutter * n / RATE)) * 0.8
            self.out[first + n] += value * volume * self.envelope(n, total, attack, curve)
        return self

    def bell(self, start, freq, seconds=1.2, volume=0.3, curve=3.5):
        return self.tone(start, seconds, freq, volume=volume, attack=0.002, curve=curve, harmonics=((1, 1), (2.76, 0.4), (5.4, 0.18), (8.9, 0.07)))

    def ring(self, start, volume=0.25, base=2100, seconds=0.7):
        """Steel against steel."""
        for times, weight in ((1, 1), (1.48, 0.8), (2.13, 0.6), (2.91, 0.45), (3.77, 0.3)):
            self.tone(start, seconds * (1.1 - times * 0.15), base * times, volume=volume * weight, attack=0.001, curve=9)
        return self

    def boom(self, start, volume=0.9, low=95, seconds=0.7):
        return self.tone(start, seconds, low, low * 0.32, volume, 0.003, 4, ((1, 1), (2, 0.25)), 0.5).noise(start, 0.12, 900, 200, volume * 0.6, 0.001, 20, 1.2)

    def throat(self, start, seconds, low, high, volume, formants, rough=0.12, breath=0.35, rate=27, bend=1.0):
        """A great throat: a buzz that breaks up, filtered by the shape of the mouth, and air."""
        total, first = int(seconds * RATE), int(start * RATE)
        states = [[0.0, 0.0] for _ in formants]
        phase = sub = grain = 0.0
        for n in range(min(total, len(self.out) - first)):
            part = n / total
            freq = low * (high / low) ** (part ** bend) * (1 + 0.05 * math.sin(TAU * 5.3 * n / RATE))
            if n % 180 == 0:
                grain = self.rng.uniform(-rough, rough)
            phase = (phase + freq * (1 + grain) / RATE) % 1
            sub = (sub + freq * 0.5 * (1 + grain) / RATE) % 1
            buzz = (1 - 2 * phase) + 0.7 * (1 - 2 * sub) + self.rng.uniform(-breath, breath) * 2.2
            buzz *= 1 - 0.45 * (1 + math.sin(TAU * rate * n / RATE)) / 2
            value = 0.0
            for (centre, weight, narrow), state in zip(formants, states):
                f = 2 * math.sin(math.pi * centre * (1.15 - 0.3 * part) / RATE)
                treble = buzz - state[1] - narrow * state[0]
                state[0] += f * treble
                state[1] += f * state[0]
                value += weight * state[0]
            swell = min(1, part / 0.12) * min(1, (1 - part) / 0.4)
            self.out[first + n] += math.tanh(value * 1.6) * volume * swell
        return self


# ---- the skills

def strike(k):
    s = Sound(0.75, k)
    return s.noise(0, 0.16, 500 + 90 * k, 2600, 0.5, 0.05, 6, 0.5).boom(0.09, 0.85, 120 - 12 * k, 0.35).ring(0.09, 0.2, 1500 + 260 * k, 0.55).noise(0.09, 0.2, 2600, 900, 0.5, 0.001, 18, 0.9)


def cleave(k):
    s = Sound(0.9, k)
    return s.noise(0, 0.42, 260, 2300 + 300 * k, 0.95, 0.13, 3, 0.35, 1.4).noise(0.1, 0.4, 700, 4200, 0.35, 0.12, 4, 0.3).ring(0.2, 0.13, 1900 + 350 * k, 0.6).tone(0.05, 0.4, 150, 70, 0.35, 0.05, 5)


def arrow(k):
    s = Sound(0.8, k)
    s.tone(0, 0.22, 210 + 25 * k, 150, 0.7, 0.001, 16, ((1, 1), (2, 0.6), (3, 0.4), (5, 0.2)), wobble=(0.03, 42))
    return s.noise(0.01, 0.06, 1800, 700, 0.6, 0.001, 30, 0.8).noise(0.04, 0.5, 3400 + 300 * k, 1500, 0.4, 0.03, 5, 0.12, flutter=34)


def arcane(k):
    s = Sound(1.1, k)
    s.tone(0, 0.35, 380 + 50 * k, 1500, 0.35, 0.02, 3, ((1, 1), (1.5, 0.5), (2.01, 0.4)), wobble=(0.04, 23))
    s.tone(0.12, 0.5, 1700, 420, 0.32, 0.004, 5, ((1, 1), (2.02, 0.4), (3.01, 0.2)), 0.6).boom(0.13, 0.4, 150, 0.35)
    for n in range(5):
        s.bell(0.16 + n * 0.055, 1250 * 1.19 ** ((n * 3 + k) % 7), 0.45, 0.085, 7)
    return s


def frost(k):
    s = Sound(1.2, k)
    s.noise(0, 0.6, 5200, 2300, 0.4, 0.03, 4, 0.25)
    for n in range(12):
        s.bell(0.03 + n * 0.03 + s.rng.random() * 0.03, 2100 + s.rng.random() * 3400, 0.4, 0.085, 11)
    return s.noise(0.02, 0.05, 6500, 3000, 0.6, 0.001, 30, 1).noise(0.12, 0.05, 5200, 2600, 0.45, 0.001, 30, 1).tone(0, 0.7, 900, 620, 0.16, 0.02, 4, ((1, 1), (1.505, 0.7)))


def venom(k):
    s = Sound(0.9, k)
    for n in range(9):
        at = n * 0.055 + s.rng.random() * 0.03
        s.tone(at, 0.09, 190 + s.rng.random() * 260, 620 + s.rng.random() * 300, 0.34, 0.01, 6)
    return s.noise(0, 0.55, 3200, 1100, 0.36, 0.02, 5, 0.4).noise(0, 0.12, 800, 300, 0.7, 0.002, 14, 0.8)


def holy(k):
    s = Sound(1.5, k)
    for n, freq in enumerate((523.25, 659.25, 783.99, 1046.5)):
        s.tone(n * 0.02, 1.3, freq, volume=0.15, attack=0.05, curve=2.2, harmonics=((1, 1), (2, 0.4), (3, 0.18)), wobble=(0.006, 5.5))
    return s.bell(0, 1046.5, 1.3, 0.24, 3).bell(0.05, 1568, 1.1, 0.12, 4).boom(0, 0.55, 130, 0.45).noise(0, 0.7, 2400, 6000, 0.16, 0.05, 4, 0.5)


def shadow(k):
    s = Sound(1.3, k)
    s.tone(0, 1.0, 175, 82, 0.42, 0.16, 2, ((1, 1), (1.06, 0.8), (2.1, 0.4), (3.16, 0.3)), wobble=(0.05, 7))
    s.noise(0, 0.9, 420, 1500, 0.55, 0.25, 2, 0.18, flutter=11).noise(0.18, 0.7, 1900, 500, 0.3, 0.1, 3, 0.12)
    return s.boom(0.24, 0.6, 90, 0.6)


def wild(k):
    s = Sound(1.0, k)
    s.noise(0, 0.6, 380, 1200, 0.6, 0.08, 4, 0.4, flutter=17)
    for n in range(8):
        s.noise(0.04 + n * 0.045, 0.05, 1500 + s.rng.random() * 1800, 700, 0.4, 0.002, 20, 0.7)
    return s.tone(0.02, 0.45, 145, 95, 0.55, 0.01, 6, ((1, 1), (2.3, 0.4))).tone(0.1, 0.6, 587, 784, 0.13, 0.06, 4, ((1, 1), (2, 0.2)), wobble=(0.02, 6))


def quake(k):
    s = Sound(1.5, k)
    s.boom(0, 1.0, 82, 1.0).boom(0.06, 0.5, 58, 1.1).noise(0, 1.1, 220, 90, 0.9, 0.004, 3, 0.7)
    for n in range(16):
        s.noise(0.05 + s.rng.random() * 0.7, 0.05 + s.rng.random() * 0.05, 500 + s.rng.random() * 1700, 250, 0.4, 0.001, 24, 0.9)
    return s


def nova(k):
    s = Sound(1.4, k)
    s.tone(0, 0.22, 240, 980, 0.3, 0.06, 1, ((1, 1), (1.5, 0.5))).boom(0.2, 0.9, 110, 0.8).noise(0.2, 0.8, 1600, 260, 0.75, 0.004, 4, 0.5)
    for n, freq in enumerate((440, 660, 880, 1320)):
        s.bell(0.2 + n * 0.012, freq, 1.0, 0.13, 4)
    return s


def dash(k):
    s = Sound(0.55, k)
    return s.noise(0, 0.38, 420, 3000 + 400 * k, 1.0, 0.1, 4, 0.3, 0.8).noise(0.02, 0.3, 1500, 5200, 0.3, 0.08, 6, 0.25).tone(0, 0.2, 120, 60, 0.4, 0.004, 9)


def heal(k):
    s = Sound(1.7, k)
    for n, freq in enumerate((587.33, 739.99, 880, 1174.66, 1479.98)):
        s.bell(n * 0.075, freq, 1.3, 0.2, 3.2).tone(n * 0.075, 1.1, freq / 2, volume=0.11, attack=0.09, curve=2)
    return s.noise(0, 1.0, 3500, 7000, 0.08, 0.2, 2, 0.4)


def rally(k):
    """A short horn, near, and a drum under it."""
    s = Sound(1.3, k)
    brass = ((1, 1), (2, 0.75), (3, 0.6), (4, 0.42), (5, 0.3), (6, 0.2), (7, 0.12))
    for at, long, freq in ((0, 0.24, 196), (0.22, 0.95, 293.66)):
        s.tone(at, long, freq * 0.985, freq, 0.24, 0.035, 1.2, brass, 0.2, (0.006, 5.5)).tone(at, long, freq * 1.5, volume=0.09, attack=0.05, curve=1.6, harmonics=brass)
    return s.boom(0, 0.6, 100, 0.4).boom(0.22, 0.8, 92, 0.6)


def summon(k):
    s = Sound(1.3, k)
    s.noise(0, 1.0, 200, 700, 0.7, 0.3, 2, 0.4, flutter=9).tone(0, 1.0, 98, 196, 0.35, 0.3, 1.5, ((1, 1), (1.5, 0.7), (2.02, 0.4)), wobble=(0.03, 6))
    for n in range(10):
        s.noise(0.25 + n * 0.06, 0.05, 900 + s.rng.random() * 900, 400, 0.4, 0.001, 22, 0.8)
    return s.boom(0.55, 0.6, 85, 0.6)


# ---- the ultimates: each begins by drawing breath

def rise(s, high=1.0):
    return s.noise(0, 0.5, 200, 2600 * high, 0.55, 0.42, 0.4, 0.3, 1.6).tone(0, 0.5, 70, 420 * high, 0.3, 0.4, 0.2, ((1, 1), (2, 0.5)), 1.8)


def ultimate_might(k):
    s = rise(Sound(2.7, 3), 0.8)
    s.boom(0.5, 1.1, 88, 1.3).boom(0.56, 0.7, 60, 1.6).ring(0.5, 0.3, 1250, 1.5).ring(0.52, 0.22, 1810, 1.3).noise(0.5, 1.6, 1900, 160, 0.95, 0.003, 2.6, 0.6)
    return s.throat(0.42, 1.0, 150, 105, 0.3, ((520, 1, 0.3), (1100, 0.6, 0.3)))


def ultimate_arrow(k):
    s = rise(Sound(2.4, 4), 1.4)
    for n in range(14):
        at = 0.48 + n * 0.055
        s.tone(at, 0.16, 190 + s.rng.random() * 60, 140, 0.32, 0.001, 18, ((1, 1), (2, 0.6), (3, 0.4))).noise(at, 0.4, 3000 + s.rng.random() * 1700, 1300, 0.22, 0.03, 6, 0.12)
        s.noise(at + 0.32, 0.07, 700 + s.rng.random() * 500, 260, 0.36, 0.001, 22, 0.8)
    return s.boom(0.5, 0.7, 105, 0.7).boom(1.2, 0.7, 88, 0.9)


def ultimate_arcane(k):
    s = rise(Sound(2.9, 5), 1.8)
    s.boom(0.5, 1.0, 100, 1.2).noise(0.5, 1.5, 3600, 300, 0.6, 0.003, 3, 0.4).tone(0.5, 1.2, 2200, 220, 0.3, 0.003, 2.6, ((1, 1), (1.5, 0.6), (2.02, 0.4)), 0.5, (0.05, 19))
    for n in range(16):
        s.bell(0.52 + n * 0.07, 660 * 2 ** (s.rng.choice((0, 3, 5, 7, 10, 12, 15, 19)) / 12), 0.9, 0.1, 5)
    return s


def ultimate_holy(k):
    s = rise(Sound(3.2, 6), 1.2)
    for n, freq in enumerate((261.63, 392, 523.25, 659.25, 783.99, 1046.5)):
        s.tone(0.48, 2.5, freq, volume=0.13, attack=0.08, curve=1.1, harmonics=((1, 1), (2, 0.5), (3, 0.3), (4, 0.15)), wobble=(0.007, 5 + n * 0.3))
    return s.boom(0.5, 0.95, 98, 1.2).bell(0.5, 523.25, 2.4, 0.36, 1.6).bell(0.5, 784, 2.0, 0.2, 2).bell(1.0, 1046.5, 1.7, 0.2, 2.4).noise(0.5, 1.6, 5200, 2600, 0.2, 0.02, 2.4, 0.4)


def ultimate_shadow(k):
    s = rise(Sound(3.0, 7), 0.7)
    s.boom(0.5, 1.05, 74, 1.6).tone(0.5, 2.1, 110, 52, 0.45, 0.03, 1.2, ((1, 1), (1.06, 0.9), (1.5, 0.5), (2.12, 0.5), (3.2, 0.3)), wobble=(0.05, 6))
    for n in range(4):
        s.noise(0.5 + n * 0.16, 1.2, 700 + 420 * n, 1500 + 300 * n, 0.3, 0.3, 1.6, 0.08, flutter=5 + 2 * n)
    return s.throat(0.55, 1.6, 92, 58, 0.34, ((430, 1, 0.25), (950, 0.6, 0.2)), 0.2, 0.7, 19)


def ultimate_wild(k):
    s = rise(Sound(2.9, 8), 0.9)
    s.throat(0.42, 1.5, 105, 72, 0.62, ((480, 1, 0.3), (1050, 0.8, 0.28), (2300, 0.25, 0.4)), 0.16, 0.45, 31).boom(0.5, 0.95, 82, 1.2)
    for n in range(22):
        s.noise(0.55 + s.rng.random() * 1.2, 0.06, 700 + s.rng.random() * 2200, 350, 0.34, 0.001, 20, 0.8)
    return s.noise(0.5, 1.6, 260, 900, 0.6, 0.1, 1.8, 0.4, flutter=12)


# ---- the lords

def roar(k):
    s = Sound(2.3, 20 + k)
    base = (96, 118, 80)[k]
    s.throat(0, 2.0, base, base * 0.62, 0.8, ((470 + 60 * k, 1, 0.28), (980 + 90 * k, 0.8, 0.25), (2300, 0.3, 0.4)), 0.15, 0.4, 26 + 5 * k, 0.8)
    return s.throat(0.05, 1.8, base * 0.52, base * 0.36, 0.45, ((260, 1, 0.4), (620, 0.6, 0.3)), 0.2, 0.3, 17).noise(0.05, 1.7, 420, 180, 0.35, 0.2, 1.6, 0.6)


def wail(k):
    s = Sound(2.5, 30 + k)
    for times, volume in ((1, 0.2), (1.017, 0.18), (1.5, 0.1), (2.03, 0.08)):
        s.tone(0, 2.2, (330, 415)[k] * times, (196, 233)[k] * times, volume, 0.22, 0.7, ((1, 1), (2, 0.5), (3, 0.35), (4, 0.15)), 1.3, (0.035, 5.6), 0.03)
    return s.noise(0, 2.1, 900, 2100, 0.5, 0.4, 0.8, 0.1, flutter=6).tone(0, 2.0, 82, 55, 0.4, 0.2, 0.9, ((1, 1), (1.05, 0.8), (2, 0.4)))


# ---- the feasts

def pop(k):
    s = Sound(0.3, 40 + k)
    return s.noise(0, 0.05, 1500 + 500 * k, 500, 1.1, 0.0006, 40, 1.1).tone(0, 0.09, 520 + 130 * k, 160, 0.7, 0.001, 24).noise(0.02, 0.16, 5200, 2600, 0.16, 0.002, 18, 0.7)


def gate(k):
    s = Sound(1.0, 50)
    return s.bell(0, 880, 0.8, 0.32, 5).bell(0.08, 1318.5, 0.85, 0.3, 4.5).noise(0, 0.12, 2400, 5000, 0.12, 0.01, 12, 0.5)


# ---- the mounts

def honk(k):
    """A goose: two notes through the nose, the second lower."""
    s = Sound(0.75, 60 + k)
    base = (330, 370, 300)[k]
    nose = ((900, 1, 0.16), (1500, 0.9, 0.16), (2700, 0.45, 0.25))
    s.throat(0, 0.2, base * 1.05, base * 1.3, 0.8, nose, 0.07, 0.25, 40, 0.7)
    if k < 2:
        s.throat(0.24, 0.36, base * 1.22, base * 0.8, 0.9, nose, 0.09, 0.3, 36, 0.8)
    return s


# ---- the wild dragons

def dragon_roar(k):
    """From the bottom of a cave: it opens, tears and dies away."""
    s = Sound(4.2, 70 + k)
    base = (62, 54)[k]
    maw = ((330, 1, 0.3), (720, 0.9, 0.25), (1500, 0.55, 0.3), (2900, 0.3, 0.45))
    s.throat(0, 3.6, base * 1.5, base * 0.7, 1.0, maw, 0.22, 0.35, 21 + 4 * k, 0.6)
    s.throat(0.1, 3.3, base * 2.35, base * 1.2, 0.5, ((900, 1, 0.2), (2100, 0.8, 0.3)), 0.3, 0.5, 33, 0.7)  # The shriek within.
    s.tone(0, 3.4, base * 0.75, base * 0.5, 0.55, 0.15, 0.5, ((1, 1), (2.02, 0.5), (3.1, 0.25)), wobble=(0.05, 9), rough=0.12)
    return s.noise(0.08, 3.1, 700, 220, 0.5, 0.25, 0.8, 0.5, flutter=23)


def dragon_growl(k):
    s = Sound(1.9, 74 + k)
    base = (48, 42)[k]
    s.throat(0, 1.7, base, base * 0.86, 0.9, ((210, 1, 0.35), (520, 0.8, 0.3), (1300, 0.3, 0.4)), 0.25, 0.4, 13 + 2 * k)
    return s.noise(0.05, 1.6, 300, 170, 0.4, 0.3, 0.8, 0.6, flutter=13 + 2 * k)


def dragon_inhale(k):
    s = Sound(1.2, 78)
    return s.noise(0, 1.1, 260, 1900, 0.7, 0.9, 0.05, 0.35, 1.6).throat(0.1, 1.0, 44, 96, 0.4, ((400, 1, 0.3), (1200, 0.6, 0.3)), 0.7, 0.1, 17)


def dragon_breath(k):
    s = Sound(2.9, 79)
    s.boom(0, 0.8, 80, 0.8).noise(0, 2.8, 520, 380, 0.9, 0.05, 0.25, 0.9, flutter=11).noise(0, 2.7, 2600, 1700, 0.35, 0.08, 0.3, 0.6, flutter=17)
    return s.throat(0, 2.7, 58, 50, 0.6, ((300, 1, 0.3), (800, 0.7, 0.3)), 0.06, 0.2, 24)


def dragon_scream(k):
    s = Sound(1.9, 80)
    s.throat(0, 1.7, 150, 330, 0.7, ((1100, 1, 0.2), (2300, 0.9, 0.25), (3600, 0.5, 0.3)), 0.3, 0.1, 38, 1.4)
    return s.noise(0, 1.8, 500, 3600, 0.6, 1.0, 0.05, 0.25, 1.5).tone(0, 1.7, 70, 130, 0.4, 0.4, 0.1, ((1, 1), (2, 0.5)), rough=0.1)


def dragon_slam(k):
    s = Sound(2.2, 81)
    s.boom(0, 1.1, 78, 1.6).boom(0.05, 0.7, 52, 1.9)
    for n in range(26):  # What it breaks.
        s.noise(0.06 + s.rng.random() ** 1.6 * 1.3, 0.09, 500 + s.rng.random() * 1700, 240, 0.4, 0.001, 18, 0.8)
    return s.noise(0, 1.6, 900, 130, 0.7, 0.004, 2.4, 0.8)


# name: (what makes it, how many different ones, echo)
SOUNDS = {
    'skill/strike': (strike, 3, 0), 'skill/cleave': (cleave, 2, 0), 'skill/arrow': (arrow, 2, 0), 'skill/arcane': (arcane, 2, 1), 'skill/frost': (frost, 2, 1), 'skill/venom': (venom, 2, 0),
    'skill/holy': (holy, 1, 1), 'skill/shadow': (shadow, 2, 1), 'skill/wild': (wild, 2, 0), 'skill/quake': (quake, 2, 0), 'skill/nova': (nova, 2, 1), 'skill/dash': (dash, 2, 0), 'skill/heal': (heal, 1, 1),
    'skill/rally': (rally, 1, 1), 'skill/summon': (summon, 1, 1),
    'skill/ultimate_might': (ultimate_might, 1, 1), 'skill/ultimate_arrow': (ultimate_arrow, 1, 1), 'skill/ultimate_arcane': (ultimate_arcane, 1, 1), 'skill/ultimate_holy': (ultimate_holy, 1, 1),
    'skill/ultimate_shadow': (ultimate_shadow, 1, 1), 'skill/ultimate_wild': (ultimate_wild, 1, 1),
    'boss/roar': (roar, 3, 1), 'boss/wail': (wail, 2, 1), 'festival/pop': (pop, 3, 0), 'festival/gate': (gate, 1, 0), 'mount/honk': (honk, 3, 0),
    'dragon/roar': (dragon_roar, 2, 1), 'dragon/growl': (dragon_growl, 2, 1), 'dragon/inhale': (dragon_inhale, 1, 1), 'dragon/breath': (dragon_breath, 1, 0), 'dragon/scream': (dragon_scream, 1, 1), 'dragon/slam': (dragon_slam, 1, 1),
}
ECHO = 'aecho=0.9:0.75:43|71|113|167:0.3|0.23|0.16|0.1,'


def write(job):
    name, k = job
    make, count, echo = SOUNDS[name]
    out = make(k).out
    peak = max(max(out), -min(out), 1e-9)
    # A gentle squeeze: what matters of these sounds is their body, not their first instant.
    data = array.array('h', (int(32767 * 0.8 * math.tanh(value / peak * 1.7) / math.tanh(1.7)) for value in out))
    path = '%s%s%s.ogg' % (OUT, name, k if count > 1 else '')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(RATE), '-ac', '1', '-i', '-', '-af', (ECHO if echo else '') + 'highpass=f=32,alimiter=limit=0.86:level=0', '-c:a', 'libvorbis', '-q:a', '3', '-map_metadata', '-1',
                    '-fflags', '+bitexact', path], input=data.tobytes(), check=True)
    return '%-24s %4.1f s %3d KB' % (os.path.relpath(path, OUT), len(out) / RATE, os.path.getsize(path) // 1024)


def entries():
    """Everything in sounds.json but the voices, which stay as they are."""
    path = OUT + '../sounds.json'
    with open(path) as handle:
        sounds = {key: value for key, value in json.load(handle).items() if key.startswith('voice.')}
    for name in MUSIC:
        sounds[name.replace('/', '.')] = {'sounds': [{'name': 'medievalrpg:' + name, 'stream': True}]}
    for name in list(CALLS) + list(SOUNDS):
        count = SOUNDS[name][1] if name in SOUNDS else 1
        key = name.replace('/', '.')
        sounds[key] = {'subtitle': 'subtitles.medievalrpg.' + key, 'sounds': [{'name': 'medievalrpg:%s%s' % (name, k if count > 1 else '')} for k in range(count)]}
    with open(path, 'w') as handle:
        json.dump(sounds, handle, indent=2)


def main():
    jobs = [(name, k) for name, (_, count, _) in SOUNDS.items() for k in range(count) if not sys.argv[1:] or any(part in name for part in sys.argv[1:])]
    with concurrent.futures.ProcessPoolExecutor(8) as pool:
        for line in pool.map(write, jobs):
            print(line)
    entries()


if __name__ == '__main__':
    main()
