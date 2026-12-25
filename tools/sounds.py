"""Synthesises the mod's own sounds: what the skills of each kind of class sound like, the roars of the lords and the small
noises of a feast. Writes src/main/resources/assets/medievalrpg/sounds/<group>/*.ogg and the entries of sounds.json of all that
does not speak (tools/villager_voice.py writes the voices), the music and the calls of tools/music.py included.

Needs only the standard library and ffmpeg with libvorbis. Run from the project root:
    python3 tools/sounds.py [names]
"""
import array, concurrent.futures, functools, json, math, os, random, subprocess, sys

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


# ---- the dragons: a voice for each people, that breaks as they grow

PEOPLES = ('fire', 'ice', 'venom', 'storm')
# For each stage, from the cub to the oldest: how much higher it speaks, how much smaller its mouth is and how long its breath lasts.
PITCH, MOUTH, BREATH = (3.4, 1.85, 1.45, 1.18, 1), (2.1, 1.5, 1.28, 1.12, 1), (0.34, 0.6, 0.74, 0.88, 1)
# Of each people: the lowest note of the oldest, the shape of its mouth, how much its voice breaks, its air, and how fast it shakes.
THROATS = {
    'fire': (58, ((300, 1, 0.3), (690, 0.9, 0.25), (1450, 0.5, 0.3), (2700, 0.25, 0.45)), 0.2, 0.35, 21),
    'ice': (88, ((520, 1, 0.16), (1350, 0.8, 0.14), (3100, 0.35, 0.2)), 0.04, 0.22, 7),
    'venom': (50, ((420, 1, 0.22), (880, 0.9, 0.2), (1900, 0.35, 0.35)), 0.16, 0.7, 10),
    'storm': (74, ((610, 1, 0.25), (1750, 0.9, 0.22), (3300, 0.6, 0.3)), 0.36, 0.25, 46),
}


class Dragon(Sound):
    """What one of a people says at a stage; seconds are those of the oldest."""

    def __init__(self, people, stage, seconds, seed):
        self.people, self.stage, self.long, self.mouth = people, stage, BREATH[stage], MOUTH[stage]
        self.base, self.shape, self.rough, self.air, self.rate = THROATS[people]
        self.base *= PITCH[stage]
        super().__init__(seconds * self.long + 0.35, seed * 40 + PEOPLES.index(people) * 8 + stage)

    def say(self, start, seconds, low, high, volume, bend=1.0, rate=None, mouth=1.0, rough=None):
        """From one note to another, in times its lowest one."""
        shape = [(min(5000, centre * self.mouth * mouth), weight, narrow) for centre, weight, narrow in self.shape]
        return self.throat(start * self.long, seconds * self.long, self.base * low, self.base * high, volume, shape, self.rough if rough is None else rough, self.air, (rate or self.rate) * self.mouth ** 0.5, bend)

    def element(self, start, seconds, many, volume=1.0):
        """What burns, cracks, boils or sparks in its throat."""
        rng, up = self.rng, self.mouth ** 0.6
        for _ in range(many):
            at = (start + rng.random() * seconds) * self.long
            if self.people == 'fire':  # Embers.
                self.noise(at, 0.05 + rng.random() * 0.05, (900 + rng.random() * 2600) * up, 420, 0.55 * volume, 0.001, 26, 0.9)
            elif self.people == 'ice':  # Glass, and what splits under it.
                self.bell(at, (2100 + rng.random() * 2900) * up, 0.4, 0.11 * volume, 9)
                if rng.random() < 0.4:
                    self.noise(at, 0.04, 6200, 2600, 0.5 * volume, 0.001, 32, 1)
            elif self.people == 'venom':  # Bubbles.
                self.tone(at, 0.07 + rng.random() * 0.06, (140 + rng.random() * 240) * up, (460 + rng.random() * 420) * up, 0.34 * volume, 0.01, 7)
            else:  # Sparks, several from each.
                for n in range(3):
                    self.noise(at + n * (0.012 + rng.random() * 0.02), 0.03, 6500, 2400, 0.34 * volume, 0.0006, 45, 0.7)
        return self

    def under(self, start, seconds, volume):
        """What makes the ground shake; the young ones hardly have any."""
        much = volume * (0, 0.15, 0.4, 0.75, 1)[self.stage]
        if much:
            self.tone(start * self.long, seconds * self.long, 58, 38, much, 0.12, 0.5, ((1, 1), (2.02, 0.5), (3.1, 0.25)), wobble=(0.05, 9), rough=0.12)
        return self

    def wind(self, start, seconds, low, high, volume, attack=0.2, curve=0.8, width=0.5, bend=1.0, flutter=0.0):
        up = self.mouth ** 0.6
        return self.noise(start * self.long, seconds * self.long, low * up, high * up, volume, attack * self.long, curve, width, bend, flutter)


def dragon_roar(people, stage, k):
    s = Dragon(people, stage, 3.9, 1 + k)
    more = 1 + 0.12 * k
    if people == 'fire':  # From the bottom of a furnace: it opens, tears and dies away.
        s.say(0, 3.6, 1.5 * more, 0.7, 1.0, 0.6).say(0.1, 3.2, 2.4 * more, 1.2, 0.45, 0.7, 33, 1.9, 0.3).under(0, 3.4, 0.55)
        return s.wind(0.05, 3.3, 700, 210, 0.6, 0.25, 0.7, 0.6, flutter=23).element(0.2, 3, 26)
    if people == 'ice':  # A howl that goes up, stays and comes down, and the lake that cracks with it.
        s.say(0, 1.3, 0.9, 1.75 * more, 0.55, 0.7).say(1.05, 2.7, 1.75 * more, 0.8, 0.75, 1.5)
        for times, volume in ((1, 0.5), (1.01, 0.42), (2.01, 0.2), (3.02, 0.08)):
            s.tone(0.1 * s.long, 1.2 * s.long, s.base * 2.2 * times, s.base * 4.3 * more * times, volume, 0.2 * s.long, 0.1, bend=0.7, wobble=(0.012, 5)).tone(1.0 * s.long, 2.6 * s.long, s.base * 4.3 * more * times, s.base * 1.8 * times, volume, 0.1, 0.5, bend=1.6, wobble=(0.02, 5.5))
        return s.under(0.3, 3, 0.4).wind(0, 3.6, 1500, 2600, 0.5, 0.6, 0.5, 0.12, flutter=3).element(1, 2.4, 18)
    if people == 'venom':  # It gargles, and a hiss goes on when the voice is gone.
        s.say(0, 2.7, 1.25 * more, 0.8, 1.0, 0.8, 9 + 2 * k).say(0.15, 2.3, 2.6, 1.6 * more, 0.4, 1, 14, 1.7).under(0, 2.8, 0.45)
        return s.wind(0.5, 3.3, 4200, 2700, 0.75, 0.9, 0.5, 0.35, flutter=12).element(0, 2.9, 34, 1.2)
    # Lightning first, then the shriek, then the thunder that rolls away.
    s.wind(0, 0.35, 7000, 900, 0.7, 0.001, 8, 0.8).say(0.05, 2.0, 3.1 * more, 1.1, 0.9, 0.55).say(0.05, 2.5, 1.5, 0.75, 0.6, 0.7, 29, 0.6)
    for n in range(4):
        s.wind(0.7 + n * 0.55 + 0.2 * s.rng.random(), 1.3, 210 - 25 * n, 70, 1.1 - 0.2 * n, 0.08, 1.8, 0.7, flutter=8 + n)
    return s.under(0.2, 3.4, 0.7).element(0, 2.2, 22)


def dragon_growl(people, stage, k):
    if stage == 0:  # A cub does not growl: it calls.
        s = Dragon(people, stage, 2.6, 5 + k)
        first, last = ((1.1, 1.9), (1.7, 1.2)) if k else ((1.2, 1.7), (1.5, 2.2))
        s.say(0, 0.55, *first, 0.8, rough=0.05).say(0.8, 0.85, *last, 0.9, rough=0.07)
        if people == 'ice':
            s.tone(0.8 * s.long, 0.3, s.base * 4, s.base * 5.2, 0.35, 0.03, 4, wobble=(0.02, 9))
        elif people == 'venom':
            s.wind(1.2, 1.2, 4200, 3200, 0.5, 0.1, 3, 0.3, flutter=24)
        elif people == 'storm':
            s.say(1.8, 0.4, 2.4, 1.6, 0.7)
        return s.element(0.1, 1.7, 6, 0.9)
    s = Dragon(people, stage, 1.9, 5 + k)
    low = 0.8 - 0.08 * k
    if people == 'fire':
        return s.say(0, 1.7, low, low * 0.86, 0.9, rate=13 + 2 * k, mouth=0.72, rough=0.25).wind(0.05, 1.6, 300, 170, 0.45, 0.3, 0.8, 0.6, flutter=13).element(0.1, 1.5, 9, 0.8).under(0, 1.7, 0.3)
    if people == 'ice':  # A moan, as of a glacier.
        s.say(0, 1.7, low, low * 1.15, 0.6, rate=5).tone(0.05 * s.long, 1.6 * s.long, s.base * 1.7, s.base * (1.35 + 0.5 * k), 0.4, 0.3 * s.long, 0.6, ((1, 1), (1.5, 0.35), (2.01, 0.4)), wobble=(0.02, 4))
        return s.wind(0, 1.7, 1300, 900, 0.4, 0.4, 0.6, 0.14).element(0.4, 1.2, 7, 0.8).under(0, 1.6, 0.2)
    if people == 'venom':  # A rattle and a hiss.
        s.say(0, 1.5, low, low * 0.9, 0.8, rate=8 + k, mouth=0.85).wind(0.1, 1.7, 3900, 3000, 0.55, 0.3, 0.7, 0.3, flutter=26 - 5 * k)
        return s.element(0, 1.6, 13).under(0, 1.6, 0.2)
    s.say(0, 1.6, low, low * 0.7, 0.8, mouth=0.75, rate=34 + 7 * k).wind(0, 1.8, 190, 75, 1.0, 0.25, 0.7, 0.7, flutter=7)
    return s.element(0.1, 1.5, 9, 0.8).under(0, 1.7, 0.4)


def dragon_hurt(people, stage, k):
    s = Dragon(people, stage, 0.95, 9 + k)
    s.say(0, 0.85, 2.7, 1.3, 1.0, 0.6, mouth=1.15)
    if people == 'ice':
        s.tone(0, 0.7 * s.long, s.base * 6, s.base * 3, 0.35, 0.01, 2, ((1, 1), (2.01, 0.4)))
    elif people == 'venom':
        s.wind(0.05, 0.9, 4600, 2500, 0.8, 0.03, 2.5, 0.4, flutter=18)
    elif people == 'storm':
        s.wind(0, 0.2, 7000, 1500, 0.55, 0.001, 14, 0.8).say(0, 0.5, 4.2, 2.6, 0.5)
    else:
        s.wind(0, 0.8, 900, 300, 0.6, 0.02, 3, 0.7)
    return s.element(0, 0.7, 8).under(0, 0.8, 0.3)


def dragon_death(people, stage, k):
    """A last roar that falls apart, and the air that leaves it."""
    s = Dragon(people, stage, 4.6, 12)
    s.say(0, 1.9, 2.2, 1.2, 1.0, 0.8).say(1.7, 2.1, 1.25, 0.42, 0.8, 0.8, max(6, s.rate * 0.45)).under(0, 3.6, 0.5).element(0, 3.6, 24)
    if people == 'fire':  # Its fire goes out.
        s.wind(2.4, 2.1, 2600, 600, 0.8, 0.15, 1.4, 0.7)
    elif people == 'ice':  # It breaks.
        s.tone(0.1 * s.long, 3.6 * s.long, s.base * 4.6, s.base * 1.1, 0.4, 0.2, 0.6, ((1, 1), (1.01, 0.8), (2.02, 0.4)), 0.8, (0.03, 5))
        s.element(3, 1.3, 22, 1.5)
    elif people == 'venom':  # It drowns.
        s.wind(1.6, 2.9, 3600, 1500, 0.7, 0.5, 0.7, 0.35, flutter=9).element(2, 2.4, 34, 1.4)
    else:  # The storm goes away.
        for n in range(4):
            s.wind(1.6 + n * 0.65, 1.5, 170 - 20 * n, 62, 1.0 - 0.18 * n, 0.12, 1.5, 0.7, flutter=6 + n)
    return s


def dragon_scream(people, stage, k):
    """It falls upon somebody."""
    s = Dragon(people, stage, 1.9, 13)
    s.say(0, 1.7, 2.2, 4.6, 0.8, 1.4, 38, 1.5).wind(0, 1.8, 480, 3600, 0.7, 1.0, 0.05, 0.25, 1.5).under(0, 1.7, 0.4)
    if people == 'ice':
        s.tone(0, 1.7, s.base * 5, s.base * 13, 0.3, 0.5, 0.1, ((1, 1), (1.01, 0.8)), 1.5)
    elif people == 'venom':
        s.wind(0, 1.8, 2800, 5200, 0.6, 0.8, 0.05, 0.4, flutter=21)
    elif people == 'storm':
        s.tone(0, 1.75, 90, 420, 0.3, 0.6, 0.05, tuple((n, 1 / n) for n in range(1, 12)), 1.6, rough=0.2)
    return s.element(0.2, 1.4, 20)


def dragon_inhale(people, stage, k):
    s = Dragon(people, stage, 1.2, 14)
    low, high, width = {'fire': (260, 1900, 0.35), 'ice': (900, 3600, 0.1), 'venom': (420, 2600, 0.6), 'storm': (200, 2400, 0.3)}[people]
    s.wind(0, 1.15, low, high, 0.8, 0.9, 0.05, width, 1.6).say(0.1, 1.0, 0.75, 1.6, 0.4, 0.7, 17)
    if people == 'storm':  # It charges.
        s.tone(0, 1.15, 60, 480, 0.22, 0.9, 0.05, tuple((n, 1 / n) for n in range(1, 10)), 1.8, rough=0.1)
    return s.element(0.3, 0.8, 9)


def dragon_breath(people, stage, k):
    s = Dragon(people, stage, 2.8, 15)
    if people == 'fire':
        s.boom(0, 0.8, 80, 0.8).wind(0, 2.8, 520, 380, 1.0, 0.05, 0.25, 0.9, flutter=11).wind(0, 2.7, 2600, 1700, 0.4, 0.08, 0.3, 0.6, flutter=17)
        return s.say(0, 2.7, 1, 0.86, 0.5, rate=24).element(0, 2.6, 40)
    if people == 'ice':  # A blizzard through a crack.
        for low, high, volume in ((1700, 1300, 0.8), (2500, 3100, 0.5), (900, 700, 0.6)):
            s.wind(0, 2.8, low, high, volume, 0.12, 0.25, 0.1, flutter=2.6)
        return s.wind(0, 2.7, 6500, 5000, 0.5, 0.08, 0.3, 0.7, flutter=9).say(0, 2.6, 1, 1.1, 0.35).element(0, 2.6, 46)
    if people == 'venom':  # It spits, and what it spits boils.
        s.wind(0, 0.3, 1500, 400, 1.0, 0.002, 9, 0.9).wind(0, 2.8, 3500, 2300, 0.9, 0.05, 0.3, 0.6, flutter=19).wind(0, 2.6, 640, 420, 0.7, 0.05, 0.3, 0.6, flutter=8)
        return s.say(0, 2.5, 1.1, 0.9, 0.4).element(0, 2.6, 60, 1.3)
    s.boom(0, 0.9, 95, 0.7).wind(0, 0.3, 7000, 1500, 0.7, 0.001, 8, 0.8)  # An arc that does not let go.
    s.tone(0, 2.7, 104, 98, 0.35, 0.02, 0.2, tuple((n, 1 / n ** 0.7) for n in range(1, 30)), rough=0.35).tone(0, 2.7, 157, 148, 0.18, 0.02, 0.2, tuple((n, 1 / n ** 0.6) for n in range(1, 24)), rough=0.5)
    return s.wind(0, 2.8, 230, 90, 0.9, 0.05, 0.4, 0.7, flutter=9).element(0, 2.6, 70, 1.2)


def dragon_flap(people, stage, k):
    """Its wings: a sail that fills, and what falls from it."""
    s = Dragon(people, stage, 1.0, 16 + k)
    s.wind(0, 0.75, 170, 620 + 90 * k, 1.0, 0.16, 3, 0.6, 0.7).wind(0.22, 0.6, 420, 95, 1.1, 0.03, 5, 0.8).tone(0.22, 0.4, 68, 36, 0.8, 0.02, 7).noise(0.23, 0.08, 1500, 500, 0.45, 0.002, 22, 0.9)
    return s.element(0.2, 0.5, {'fire': 4, 'ice': 5, 'venom': 5, 'storm': 4}[people], 0.45)


def dragon_snore(people, stage, k):
    s = Dragon(people, stage, 3.9, 18)
    s.wind(0, 1.5, 240, 700, 0.5, 0.9, 0.2, 0.5, flutter=13).say(0.1, 1.4, 0.62, 0.78, 0.45, rate=11, mouth=0.6)
    s.wind(1.9, 1.9, 620, 190, 0.7, 0.35, 0.9, 0.6).say(1.9, 1.7, 0.72, 0.5, 0.6, rate=8, mouth=0.55)
    if people == 'ice':
        s.wind(1.9, 1.8, 1900, 1200, 0.5, 0.4, 0.8, 0.1)
    elif people == 'venom':
        s.wind(1.9, 1.9, 3600, 2900, 0.35, 0.4, 0.8, 0.4, flutter=16)
    elif people == 'storm':
        s.wind(1.7, 2.1, 150, 62, 1.0, 0.4, 0.8, 0.7, flutter=6)
    return s.element(1.9, 1.5, 7, 0.6)


# What is said in another way at each stage; the rest is the same, and the game only makes it higher.
STAGED = {'roar': (dragon_roar, 2), 'growl': (dragon_growl, 2), 'hurt': (dragon_hurt, 2), 'death': (dragon_death, 1)}
ALIKE = {'scream': (dragon_scream, 1), 'inhale': (dragon_inhale, 1), 'breath': (dragon_breath, 1), 'flap': (dragon_flap, 2), 'snore': (dragon_snore, 1)}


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
    'dragon/slam': (dragon_slam, 1, 1),
}
for who in PEOPLES:
    for call, (made, many) in STAGED.items():
        for age in range(5):
            SOUNDS['dragon/%s/%s_%d' % (who, call, age)] = (functools.partial(made, who, age), many, 1)
    for call, (made, many) in ALIKE.items():
        SOUNDS['dragon/%s/%s' % (who, call)] = (functools.partial(made, who, 4), many, call != 'breath')
ECHO = 'aecho=0.9:0.75:43|71|113|167:0.3|0.23|0.16|0.1,'


def file(name, k):
    count = SOUNDS[name][1] if name in SOUNDS else 1
    return name + ('' if count == 1 else '_' + 'ab'[k] if name[-1].isdigit() else str(k))


def subtitle(name):
    """All the dragons that do the same are read alike."""
    parts = name.split('/')
    if len(parts) < 3:
        return name.replace('/', '.')
    return 'dragon.' + ('chirp' if parts[2] == 'growl_0' else parts[2].split('_')[0])


def write(job):
    name, k = job
    make, count, echo = SOUNDS[name]
    out = make(k).out
    peak = max(max(out), -min(out), 1e-9)
    # A gentle squeeze: what matters of these sounds is their body, not their first instant.
    data = array.array('h', (int(32767 * 0.8 * math.tanh(value / peak * 1.7) / math.tanh(1.7)) for value in out))
    path = OUT + file(name, k) + '.ogg'
    os.makedirs(os.path.dirname(path), exist_ok=True)
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(RATE), '-ac', '1', '-i', '-', '-af', (ECHO if echo else '') + ('lowpass=f=5200:p=1,' if isinstance(make, functools.partial) else '') + 'highpass=f=32,alimiter=limit=0.86:level=0', '-c:a', 'libvorbis', '-q:a', '3', '-map_metadata', '-1',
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
        sounds[key] = {'subtitle': 'subtitles.medievalrpg.' + subtitle(name), 'sounds': [{'name': 'medievalrpg:' + file(name, k)} for k in range(count)]}
    with open(path, 'w') as handle:
        json.dump(sounds, handle, indent=2)


def main():
    jobs = [(name, k) for name, (_, count, _) in SOUNDS.items() for k in range(count) if not sys.argv[1:] or any(part in name for part in sys.argv[1:])]
    with concurrent.futures.ProcessPoolExecutor(12) as pool:
        for line in pool.map(write, jobs):
            print(line)
    entries()


if __name__ == '__main__':
    main()
