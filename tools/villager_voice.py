"""Synthesises the villagers' babbling voice: one short vowel blip per sound file, in the spirit of a sped-up,
pitch-shifted murmur. The game plays one blip per letter and shifts its pitch to give each villager their voice.

Writes src/main/resources/assets/medievalrpg/sounds/voice/*.ogg and sounds.json.
Needs only the standard library and ffmpeg with libvorbis. Run from the project root:
    python3 tools/villager_voice.py
"""
import json, math, os, random, struct, subprocess, tempfile, wave

ROOT = 'src/main/resources/assets/medievalrpg/'
RATE = 22050
F0 = 180.0           # base pitch of the samples; the game scales it from ~0.55x (deep) to ~2x (high child voice)
LENGTH = 0.085       # seconds per blip
rng = random.Random(11)

# Vowel formants (Hz) and their bandwidths, roughly an average adult voice.
VOWELS = {
    'a': [(800, 80), (1200, 90), (2500, 120)],
    'e': [(450, 70), (1900, 100), (2550, 120)],
    'i': [(300, 60), (2300, 100), (3000, 130)],
    'o': [(500, 70), (850, 80), (2400, 120)],
    'u': [(330, 60), (800, 80), (2300, 120)],
}


def resonance(freq, formants):
    gain = 0.0
    for centre, width in formants:
        gain += 1.0 / (1.0 + ((freq - centre) / (width / 2)) ** 2)
    return gain


def blip(formants, glide, burst):
    samples = int(RATE * LENGTH)
    phase = 0.0
    harmonics = int(4800 / F0)
    weights = [(1.0 / k ** 1.1) * (0.08 + resonance(k * F0, formants)) for k in range(1, harmonics + 1)]
    out = []
    noise_state = 0.0
    for n in range(samples):
        t = n / RATE
        progress = n / samples
        f0 = F0 * (1.0 + glide * (0.5 - progress))      # a slight rise or fall gives each blip a syllable shape
        phase += 2 * math.pi * f0 / RATE
        value = sum(w * math.sin(k * phase) for k, w in enumerate(weights, start=1))
        attack = min(1.0, t / 0.006)
        decay = math.exp(-max(0.0, t - 0.02) * 32)
        value *= attack * decay
        if burst and t < 0.018:                           # a breathy consonant onset
            noise_state = 0.55 * noise_state + 0.45 * (rng.random() * 2 - 1)
            value += noise_state * 1.4 * (1 - t / 0.018)
        out.append(value)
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


os.makedirs(ROOT + 'sounds/voice', exist_ok=True)
sounds = {}
for vowel, formants in VOWELS.items():
    for variant, (glide, burst) in enumerate([(0.10, False), (-0.12, True)]):
        name = f'{vowel}{variant}'
        write_ogg(f'{ROOT}sounds/voice/{name}.ogg', blip(formants, glide, burst))
        sounds[f'voice.{name}'] = {'sounds': [{'name': f'medievalrpg:voice/{name}', 'preload': True}]}

with open(ROOT + 'sounds.json', 'w') as handle:
    json.dump(sounds, handle, indent=2)
    handle.write('\n')
print('wrote', len(sounds), 'voice blips')
