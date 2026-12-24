"""Synthesises the villagers' babbling voices: one short vowel blip per sound file, in the spirit of a sped-up,
pitch-shifted murmur. The game plays one blip per letter and shifts its pitch to give each villager their voice.

Every race has its own timbre: a base pitch, formants scaled for the size of its throat and a texture (a giant's
rumble, an orc's growl, a goblin's nasal buzz, a gnome's quick chirp, an elf's breath, a dwarf's gravel, a dark elf's
whisper, a dead man's rattle, a rat's squeak, a lizard's hiss...).

Writes src/main/resources/assets/medievalrpg/sounds/voice/<race>/*.ogg and sounds.json.
Needs only the standard library and ffmpeg with libvorbis. Run from the project root:
    python3 tools/villager_voice.py
"""
import json, math, os, random, struct, subprocess, tempfile, wave

ROOT = 'src/main/resources/assets/medievalrpg/'
RATE = 22050

# Vowel formants (Hz) and their bandwidths, roughly an average adult voice.
VOWELS = {
    'a': [(800, 80), (1200, 90), (2500, 120)],
    'e': [(450, 70), (1900, 100), (2550, 120)],
    'i': [(300, 60), (2300, 100), (3000, 130)],
    'o': [(500, 70), (850, 80), (2400, 120)],
    'u': [(330, 60), (800, 80), (2300, 120)],
}


class Timbre:
    """f0: base pitch of the samples (the game scales it from ~0.6x to ~1.6x). formant: scale of the vowel formants
    (a bigger throat lowers them). length: seconds per blip. rolloff: how fast the harmonics fade (lower is buzzier).
    breath: noise mixed through the vowel. growl: depth and rate of a rough amplitude flutter. jitter: random wobble of
    the pitch from one cycle to the next (gravel). sub: weight of a tone an octave down (rumble). nasal: an extra
    resonance near 1.2 kHz with a dip below it. vibrato: depth of a slow pitch wave. drive: soft clipping. echo: weight
    of a short delayed copy (a big chest)."""

    def __init__(self, f0, formant=1.0, length=0.085, rolloff=1.1, breath=0.0, growl=(0.0, 0.0), jitter=0.0, sub=0.0,
                 nasal=0.0, vibrato=0.0, drive=0.0, echo=0.0, decay=32):
        self.__dict__.update(locals())
        del self.__dict__['self']


TIMBRES = {
    'human': Timbre(180),
    'elf': Timbre(205, formant=1.08, rolloff=1.35, breath=0.22, vibrato=0.025, decay=26),
    'dark_elf': Timbre(175, formant=1.04, rolloff=1.4, breath=0.45, length=0.09, decay=24),
    'dwarf': Timbre(150, formant=0.92, rolloff=0.95, jitter=0.05, drive=0.35, growl=(0.15, 38)),
    'orc': Timbre(125, formant=0.84, rolloff=0.85, sub=0.35, drive=0.6, growl=(0.35, 30), length=0.09),
    'beastfolk': Timbre(140, formant=0.88, rolloff=1.0, sub=0.2, growl=(0.45, 24), breath=0.12, vibrato=0.02),
    'goblin': Timbre(245, formant=1.22, rolloff=0.75, nasal=1.2, jitter=0.02, length=0.07, decay=40),
    'gnome': Timbre(230, formant=1.14, rolloff=1.0, nasal=0.45, vibrato=0.03, jitter=0.012, length=0.07, decay=36),
    'giant': Timbre(95, formant=0.76, rolloff=1.05, sub=0.5, length=0.12, echo=0.35, decay=20, growl=(0.12, 16)),
    'undead': Timbre(118, formant=1.02, rolloff=1.55, breath=0.6, jitter=0.07, growl=(0.3, 21), length=0.1, echo=0.3, decay=20),
    'ratman': Timbre(275, formant=1.3, rolloff=0.8, nasal=0.9, breath=0.18, jitter=0.04, length=0.06, decay=44),
    'lizardman': Timbre(122, formant=0.9, rolloff=1.2, breath=0.5, growl=(0.5, 46), length=0.095, decay=24),
    'demon': Timbre(98, formant=0.86, rolloff=0.8, sub=0.6, drive=0.8, growl=(0.25, 34), echo=0.4, length=0.1, decay=22),
    'troll': Timbre(88, formant=0.74, rolloff=0.9, sub=0.45, drive=0.5, growl=(0.45, 18), jitter=0.04, length=0.12, decay=20),
}


def resonance(freq, formants):
    gain = 0.0
    for centre, width in formants:
        gain += 1.0 / (1.0 + ((freq - centre) / (width / 2)) ** 2)
    return gain


def blip(timbre, formants, glide, burst, rng):
    formants = [(centre * timbre.formant, width * timbre.formant) for centre, width in formants]
    if timbre.nasal:
        formants = formants + [(1250, 160)]
    samples = int(RATE * timbre.length)
    harmonics = int(4800 / timbre.f0)
    weights = []
    for k in range(1, harmonics + 1):
        freq = k * timbre.f0
        weight = (1.0 / k ** timbre.rolloff) * (0.08 + resonance(freq, formants))
        if timbre.nasal:
            weight *= 1 + timbre.nasal * 0.6 / (1 + ((freq - 1250) / 90) ** 2)
            weight *= 1 - 0.6 / (1 + ((freq - 700) / 120) ** 2)
        weights.append(weight)
    out = []
    phase = 0.0
    sub_phase = 0.0
    noise_state = 0.0
    breath_state = 0.0
    wobble = 0.0
    for n in range(samples):
        t = n / RATE
        progress = n / samples
        if timbre.jitter and n % max(1, int(RATE / timbre.f0)) == 0:
            wobble = (rng.random() * 2 - 1) * timbre.jitter
        f0 = timbre.f0 * (1.0 + glide * (0.5 - progress)) * (1 + wobble)
        f0 *= 1 + timbre.vibrato * math.sin(2 * math.pi * 7 * t)
        phase += 2 * math.pi * f0 / RATE
        sub_phase += math.pi * f0 / RATE
        value = sum(w * math.sin(k * phase) for k, w in enumerate(weights, start=1))
        if timbre.sub:
            value += timbre.sub * sum(weights[:2]) * math.sin(sub_phase)
        if timbre.breath:
            breath_state = 0.7 * breath_state + 0.3 * (rng.random() * 2 - 1)
            value = value * (1 - timbre.breath * 0.5) + breath_state * timbre.breath * 3 * sum(weights[:3])
        depth, rate = timbre.growl
        if depth:
            value *= 1 - depth * (0.5 + 0.5 * math.sin(2 * math.pi * rate * t + rng.random() * 0.3))
        attack = min(1.0, t / 0.006)
        decay = math.exp(-max(0.0, t - 0.02) * timbre.decay)
        value *= attack * decay
        if burst and t < 0.018:  # a breathy consonant onset
            noise_state = 0.55 * noise_state + 0.45 * (rng.random() * 2 - 1)
            value += noise_state * 1.4 * (1 - t / 0.018) * sum(weights[:3])
        out.append(value)
    peak = max(abs(v) for v in out) or 1.0
    out = [v / peak for v in out]
    if timbre.drive:
        gain = 1 + timbre.drive * 3
        out = [math.tanh(v * gain) / math.tanh(gain) for v in out]
    if timbre.echo:
        delay = int(RATE * 0.023)
        out = out + [0.0] * delay
        out = [v + (out[i - delay] * timbre.echo if i >= delay else 0) for i, v in enumerate(out)]
    peak = max(abs(v) for v in out) or 1.0
    return [v / peak * 0.7 for v in out]


def write_ogg(path, data):
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as tmp:
        wav_path = tmp.name
    with wave.open(wav_path, 'wb') as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(RATE)
        wav.writeframes(b''.join(struct.pack('<h', int(v * 32767)) for v in data))
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav_path, '-c:a', 'libvorbis', '-q:a', '4', path],
                   check=True)
    os.remove(wav_path)


sounds = {}
for race, timbre in TIMBRES.items():
    rng = random.Random(f'{race}-11')
    os.makedirs(f'{ROOT}sounds/voice/{race}', exist_ok=True)
    for vowel, formants in VOWELS.items():
        for variant, (glide, burst) in enumerate([(0.10, False), (-0.12, True)]):
            name = f'{vowel}{variant}'
            write_ogg(f'{ROOT}sounds/voice/{race}/{name}.ogg', blip(timbre, formants, glide, burst, rng))
            sounds[f'voice.{race}.{name}'] = {'sounds': [{'name': f'medievalrpg:voice/{race}/{name}', 'preload': True}]}

# All that does not speak is of tools/sounds.py.
with open(ROOT + 'sounds.json') as handle:
    sounds.update({key: value for key, value in json.load(handle).items() if not key.startswith('voice.')})
with open(ROOT + 'sounds.json', 'w') as handle:
    json.dump(sounds, handle, indent=2)
    handle.write('\n')
