"""Composes the mod's own music and plays it with an orchestra: the fights with lords and with the king, the war, the two
capitals, the halls under the guilds, the sea and those who rob on it, and the feasts of the villages, besides the short calls that announce something.

Every piece is written here as notes, turned into MIDI, played by fluidsynth with a General MIDI soundfont and saved as
src/main/resources/assets/medievalrpg/sounds/music/*.ogg. Each is played twice in a row and only the second time is kept, so
that it begins with the echo of its own end and loops without a seam.

Needs fluidsynth, ffmpeg with libvorbis and a soundfont (GeneralUser GS, whose licence allows any use of what is played with it):
    SOUNDFONT=/path/GeneralUser-GS.sf2 python3 tools/music.py [names]
"""
import concurrent.futures, glob, os, random, re, struct, subprocess, sys, tempfile

OUT = 'src/main/resources/assets/medievalrpg/sounds/'
TICKS = 480
STEPS = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}
# General MIDI programs, from 0.
BELLS, DULCIMER, ORGAN, ACCORDION, LUTE, CELLO, BASS, TREMOLO, PIZZICATO, HARP, TIMPANI = 14, 15, 19, 21, 24, 42, 43, 44, 45, 46, 47
STRINGS, SLOW_STRINGS, CHOIR, TRUMPET, TROMBONE, TUBA, HORN, BRASS, OBOE, ENGLISH_HORN, BASSOON = 48, 49, 52, 56, 57, 58, 60, 61, 68, 69, 70
FLUTE, RECORDER, WHISTLE, WARM_PAD, BOWED_PAD, HALO, FIDDLE, SHAWM, TAIKO, MUSIC_BOX, CELESTA = 73, 74, 78, 89, 92, 94, 110, 111, 116, 10, 8
KICK, SNARE, LOW_TOM, MID_TOM, CRASH, TAMBOURINE, SIDE, CLOSED, CYMBAL, SHAKER, LOW_CONGA, HIGH_CONGA = 36, 38, 41, 45, 49, 54, 37, 42, 55, 70, 64, 63


def pitch(name):
    letter, sign, octave = re.fullmatch(r'([A-G])([#b]?)(-?\d)', name).groups()
    return 12 * (int(octave) + 1) + STEPS[letter] + {'': 0, '#': 1, 'b': -1}[sign]


def chord(name, octave=3):
    """The notes of Dm, Bb, A7, Csus4, D5... from the given octave up."""
    root, kind = re.fullmatch(r'([A-G][#b]?)(.*)', name).groups()
    base = pitch(root + str(octave))
    return [base + step for step in {'': (0, 4, 7), 'm': (0, 3, 7), '7': (0, 4, 7, 10), 'm7': (0, 3, 7, 10), 'maj7': (0, 4, 7, 11), 'sus4': (0, 5, 7), 'sus2': (0, 2, 7), '5': (0, 7, 12), 'dim': (0, 3, 6), 'add9': (0, 4, 7, 14)}[kind]]


class Piece:
    def __init__(self, tempo, beats=4, seed=1, gain=0.0):
        self.tempo, self.beats, self.rng, self.gain = tempo, beats, random.Random(seed), gain
        self.voices, self.notes, self.length = {}, [], 0.0

    def voice(self, name, program, volume=100, pan=64, reverb=60):
        channel = len(self.voices)
        channel += channel >= 9
        self.voices[name] = (channel, program, volume, pan, reverb)
        return self

    def note(self, voice, at, length, key, force=90):
        self.notes.append((voice, at + self.rng.uniform(-0.008, 0.008), length, key, max(1, min(127, int(force + self.rng.uniform(-5, 5))))))
        self.length = max(self.length, at + length)

    def line(self, voice, bar, text, force=90, up=0, legato=0.95):
        """D4/1 F4/.5 r/2 D4+A4/1: notes with their length in beats, from the beginning of a bar."""
        at = bar * self.beats
        for word in text.replace('|', ' ').split():
            names, length = word.split('/')
            accent = names.endswith('!')
            for name in names.rstrip('!').split('+'):
                if name != 'r':
                    self.note(voice, at, float(length) * legato, pitch(name) + up, force + 14 * accent)
            at += float(length)
        return self

    def chords(self, voice, bar, names, each=None, octave=3, force=70, legato=1.02):
        each = each or self.beats
        for k, name in enumerate(names.split()):
            for key in chord(name, octave):
                self.note(voice, bar * self.beats + k * each, each * legato, key, force)
        return self

    def figure(self, voice, bar, names, steps, step=0.5, octave=3, force=80, each=None, legato=0.7):
        """Every chord broken in the order of steps: 0 is its root, 1 the next note, 3 the root an octave up; '-' is silence."""
        each = each or self.beats
        for k, name in enumerate(names.split()):
            keys = chord(name, octave)[:3]
            for n, which in enumerate(steps.split()):
                if n * step >= each or which == '-':
                    continue
                accent = which.endswith('!')
                which = int(which.rstrip('!'))
                self.note(voice, bar * self.beats + k * each + n * step, step * legato, keys[which % 3] + 12 * (which // 3), force + 16 * accent)
        return self

    def drums(self, bar, bars, pattern, step=0.25, force=90):
        """pattern: {drum: 'x--o'}, x strong, o soft, X very strong."""
        for b in range(bars):
            for drum, hits in pattern.items():
                for n, hit in enumerate(hits.replace(' ', '')):
                    if hit != '-':
                        self.note('drums' if isinstance(drum, int) else drum[0], (bar + b) * self.beats + n * step, step, drum if isinstance(drum, int) else pitch(drum[1]), force * {'x': 1, 'o': 0.62, 'X': 1.3}[hit])
        return self

    def midi(self, times):
        """The whole piece as a file; its last bar is full."""
        whole = -(-round(self.length, 3) // self.beats) * self.beats
        tracks = [struct.pack('>BBB', 0xFF, 0x51, 3) + int(60_000_000 / self.tempo).to_bytes(3, 'big')]
        tracks = [b'\x00' + tracks[0] + b'\x00\xff\x2f\x00']
        for name in list(self.voices) + ['drums']:
            channel, program, volume, pan, reverb = self.voices.get(name, (9, 0, 104, 64, 50))
            events = [(0, 0, bytes([0xC0 | channel, program]))] + [(0, 0, bytes([0xB0 | channel, control, value])) for control, value in ((7, volume), (10, pan), (91, reverb), (93, 0))]
            for voice, at, length, key, force in self.notes:
                if voice != name:
                    continue
                for n in range(times):
                    start = max(0, int((at + n * whole) * TICKS))
                    events += [(start, 2, bytes([0x90 | channel, key, force])), (start + max(20, int(length * TICKS)), 1, bytes([0x80 | channel, key, 0]))]
            events.sort(key=lambda event: event[:2])
            data, now = b'', 0
            for at, _, event in events:
                data += variable(at - now) + event
                now = at
            tracks.append(data + b'\x00\xff\x2f\x00')
        return (b'MThd' + struct.pack('>IHHH', 6, 1, len(tracks), TICKS) + b''.join(b'MTrk' + struct.pack('>I', len(track)) + track for track in tracks)), whole * 60 / self.tempo


def variable(value):
    out = [value & 0x7F]
    while value := value >> 7:
        out.insert(0, value & 0x7F | 0x80)
    return bytes(out)


# ---- the fights

def boss():
    """D minor, fast: strings that never stop, drums, and brass that answers."""
    p = Piece(152, seed=3)
    p.voice('low', BASS, 118).voice('ostinato', STRINGS, 88, 44).voice('trem', TREMOLO, 78, 84).voice('brass', BRASS, 104, 74).voice('horn', HORN, 108, 52).voice('choir', CHOIR, 92, 64, 90).voice('timpani', TIMPANI, 116).voice('taiko', TAIKO, 120).voice('bone', TROMBONE, 100, 80)
    first, second, third = 'Dm Dm Bb C Dm Dm Gm A', 'Dm Bb F C Gm Dm A A', 'Bb C Dm Dm Gm Bb A A'
    kit = {KICK: 'x-----x-x-------', SNARE: '----x--o----x-oo', CLOSED: 'o-o-o-o-o-o-o-o-'}
    storm = {('taiko', 'D2'): 'X--x--x-X--x--xx', ('taiko', 'A2'): '--o---o---o--o--', ('timpani', 'D2'): 'x-------x---x---'}
    bar = 0
    for part, names in enumerate((first, second, first, third, second)):
        p.figure('ostinato', bar, names, '0! 0 2 0 3! 0 2 1', 0.5, 3, 82 + 4 * (part % 3)).figure('ostinato', bar, names, '0 0 2 0 3 0 2 1', 0.5, 4, 58)
        p.figure('low', bar, names, '0! - 0 0! - 0 0! 0', 0.5, 1, 98).figure('bone', bar, names, '0! - - 0! - - 0! -', 0.5, 2, 70 if part else 54)
        p.drums(bar, 8, storm, force=88 if part else 74)
        if part:
            p.drums(bar, 8, kit, force=78)
        p.drums(bar, 1, {CRASH: 'x---------------'}, force=84)
        p.drums(bar + 7, 1, {SNARE: 'x-x-xxx-xxxxxxxx', ('timpani', 'A2'): '--------xxxxxxxx'}, force=88)
        bar += 8
    theme = 'D4/1.5 E4/.5 F4/1 A4/1 | G4/1.5 F4/.5 E4/1 D4/1 | F4/1.5 G4/.5 A4/1 C5/1 | Bb4/1 A4/1 G4/2 | Bb4/1.5 A4/.5 G4/1 Bb4/1 | A4/2 F4/1 D4/1 | E4/2 A4/1 G4/1 | E4/1 C#4/1 A3/2'
    p.line('horn', 8, theme, 100).line('brass', 8, theme, 70, -12)
    p.line('horn', 16, 'D4/3 r/1 | D4/3 r/1 | D4/3 r/1 | E4/3 r/1 | F4/3 r/1 | F4/3 r/1 | G4/3 r/1 | A4/3 r/1', 86).chords('trem', 16, first, octave=4, force=74)
    p.chords('choir', 24, third, octave=4, force=92).line('brass', 24, 'D5/2 F5/2 | E5/2 G5/2 | F5/3 E5/1 | D5/4 | D5/2 Bb4/2 | D5/2 F5/2 | E5/4 | C#5/2 E5/2', 86)
    p.line('horn', 32, theme, 106).line('brass', 32, theme, 92, 12).chords('choir', 32, second, octave=3, force=84).line('bone', 32, theme, 78, -12)
    return p


def dragon():
    """E phrygian, wings and fire: low brass that climbs, a choir that shouts and a melody that soars over it all."""
    p = Piece(140, seed=11)
    p.voice('low', BASS, 120).voice('strings', STRINGS, 94, 44).voice('trem', TREMOLO, 84, 86).voice('bone', TROMBONE, 110, 78).voice('horn', HORN, 112, 50).voice('choir', CHOIR, 104, 64, 100).voice('trumpet', TRUMPET, 90, 82).voice('taiko', TAIKO, 124).voice('timpani', TIMPANI, 116)
    one, two, three = 'Em Em F Em Em G F Em', 'Am F C G Am F Bsus4 B', 'Em F G F Am G F Em'
    wings = {('taiko', 'E2'): 'X--X--X-X--X--x-', ('taiko', 'B1'): '------x-------xx', ('timpani', 'E2'): 'x-------x-----x-'}
    kit = {KICK: 'x--x--x-x--x----', SNARE: '----x-------x-oo', CLOSED: 'o-oo-oo-o-oo-oo-'}
    bar = 0
    for part, names in enumerate((one, three, two, three, two)):
        p.figure('strings', bar, names, '0! 0 1 0 0 2! 0 1', 0.5, 3, 80 + 4 * part).figure('low', bar, names, '0! - - 0! - - 0! -', 0.5, 1, 104)
        p.drums(bar, 8, wings, force=(70, 84, 82, 92, 96)[part])
        if part:
            p.drums(bar, 8, kit, force=70 + 4 * part)
        p.drums(bar, 1, {CRASH: 'x---------------'}, force=84)
        p.drums(bar + 7, 1, {('taiko', 'E2'): 'x-x-x-xxxxxxxxxx', SNARE: '--------x-xxxxxx'}, force=90)
        bar += 8
    roar = 'E2/1.5 F2/.5 G2/2 | E2/4 | F2/1.5 G2/.5 A2/2 | E2/4 | E2/1.5 G2/.5 B2/2 | G2/4 | F2/2 A2/2 | E2/4'
    soar = 'E4/3 B4/1 | A4/2 F4/2 | G4/1.5 A4/.5 B4/2 | C5/2 A4/2 | E5/3 D5/1 | B4/2 G4/2 | A4/1 G4/1 F4/2 | E4/4'
    glide = 'C5/2 E5/2 | F5/3 E5/1 | E5/2 D5/1 C5/1 | D5/3 B4/1 | C5/2 E5/2 | A5/3 G5/1 | F#5/2 E5/2 | D#5/4'
    p.line('bone', 0, roar, 108).line('bone', 8, roar, 100, 12).chords('trem', 0, one, octave=4, force=66)
    p.line('horn', 8, soar, 104).chords('choir', 16, two, octave=4, force=88).line('trumpet', 16, glide, 84).line('horn', 16, glide, 92, -12)
    p.line('bone', 24, roar, 112, 12).chords('choir', 24, three, octave=4, force=92).line('horn', 24, soar, 108).line('trumpet', 24, soar, 82, 12)
    p.line('trumpet', 32, glide, 96).line('horn', 32, glide, 104, -12).chords('choir', 32, two, octave=4, force=96).chords('trem', 32, two, octave=5, force=70)
    return p


def king():
    """G minor in three: an organ, a choir and the drums of a coronation, for whoever raises a sword against a crown."""
    p = Piece(138, 3, seed=5)
    p.voice('organ', ORGAN, 84, 64, 90).voice('low', BASS, 118).voice('strings', STRINGS, 96, 44).voice('choir', CHOIR, 102, 70, 100).voice('trumpet', TRUMPET, 92, 80).voice('horn', HORN, 106, 50).voice('timpani', TIMPANI, 120).voice('taiko', TAIKO, 116).voice('bells', BELLS, 78, 64, 100)
    one, two = 'Gm Gm Eb F Gm Cm D D', 'Eb F Bb Gm Cm Gm D D'
    song = 'G4/2 A4/1 | Bb4/2 D5/1 | C5/2 Bb4/1 | A4/2 F4/1 | Bb4/2 A4/1 | G4/1 Eb4/1 G4/1 | F#4/3 | D4/3'
    high = 'G5/2 F5/1 | F5/2 Eb5/1 | D5/3 | D5/1 Eb5/1 D5/1 | C5/2 Eb5/1 | D5/2 Bb4/1 | A4/2 Bb4/1 | A4/1 F#4/1 D4/1'
    march = {('timpani', 'G2'): 'X-----x-x-x-', ('taiko', 'G1'): 'X---x---x-xx', SNARE: 'x---o-o-x-oo'}
    bar = 0
    for part, names in enumerate((one, one, two, one, two, one)):
        p.figure('strings', bar, names, '0! 1 2 3 2 1', 0.5, 3, 84).figure('low', bar, names, '0! 0 0', 1, 1, 100, legato=0.8)
        p.drums(bar, 8, march, force=(66, 82, 88, 74, 92, 94)[part])
        p.drums(bar, 1, {CRASH: 'x-----------'}, force=80)
        p.drums(bar + 7, 1, {('timpani', 'D2'): 'x-xxxxxxxxxx'}, force=90)
        if part != 3:
            p.chords('organ', bar, names, octave=3, force=72)
        if part >= 1:
            p.chords('choir', bar, names, octave=4, force=76 + 4 * part)
        bar += 8
    p.line('horn', 8, song, 104).line('trumpet', 16, high, 92).line('horn', 16, high, 84, -12).line('horn', 24, song, 92).line('bells', 24, 'G4/3 | r/3 | Eb4/3 | r/3 | G4/3 | r/3 | D4/3 | D4/3', 84)
    p.line('trumpet', 32, high, 104).line('horn', 32, high, 96, -12).line('trumpet', 40, song, 100, 12).line('horn', 40, song, 104)
    return p


def war():
    """A minor, a march: drums that come closer, horns of both sides."""
    p = Piece(104, seed=7)
    p.voice('low', BASS, 120).voice('strings', STRINGS, 100, 46).voice('trem', TREMOLO, 82, 84).voice('horn', HORN, 112, 50).voice('bone', TROMBONE, 104, 78).voice('taiko', TAIKO, 124).voice('timpani', TIMPANI, 116).voice('choir', CHOIR, 88, 64, 90).voice('trumpet', TRUMPET, 88, 82)
    one, two = 'Am Am F G Am Dm E E', 'F G Am C Dm Am E Am'
    drums = {('taiko', 'A1'): 'X---x-x-X---xxx-', ('taiko', 'E2'): '--o---o---o---oo', SNARE: 'x-ooo-x-x-ooo-xx', ('timpani', 'A2'): 'x-------x-------'}
    bar = 0
    for part, names in enumerate((one, two, one, two)):
        p.figure('low', bar, names, '0! - 0 0 0! - 0 0', 0.5, 1, 104).figure('strings', bar, names, '0! - 0 0 2! - 1 2', 0.5, 3, 88, legato=0.6).figure('strings', bar, names, '0! - 0 0 2! - 1 2', 0.5, 2, 80, legato=0.6)
        p.drums(bar, 8, drums, force=(68, 84, 86, 96)[part])
        p.drums(bar, 1, {CRASH: 'x---------------'}, force=70 + 8 * part)
        bar += 8
    call = 'A3/1.5 E4/.5 E4/2 | A4/1.5 G4/.5 E4/2 | F4/1.5 E4/.5 C4/1 F4/1 | G4/2 D4/2 | A4/1.5 B4/.5 C5/1 B4/1 | A4/1 F4/1 D4/2 | E4/3 F4/.5 E4/.5 | B3/2 E4/2'
    answer = 'C5/1.5 A4/.5 F4/2 | B4/1.5 G4/.5 D4/2 | C5/1 B4/1 A4/2 | G4/1 E4/1 C4/2 | F4/1.5 G4/.5 A4/2 | E4/1.5 F4/.5 G4/1 A4/1 | G#4/2 B4/2 | A4/4'
    p.line('horn', 0, call, 96).line('horn', 8, answer, 100).line('bone', 8, answer, 84, -12).chords('trem', 8, two, octave=4, force=70)
    p.line('horn', 16, call, 104).line('trumpet', 16, call, 82, 12).chords('choir', 16, one, octave=3, force=88)
    p.line('trumpet', 24, answer, 96).line('horn', 24, answer, 104).line('bone', 24, answer, 94, -12).chords('choir', 24, two, octave=4, force=92)
    return p


# ---- the places

def crown():
    """D major, unhurried: a harp under an oboe, and the horns of the towers of Kingsburg."""
    p = Piece(88, seed=11, gain=-2)
    p.voice('harp', HARP, 104, 50, 80).voice('strings', SLOW_STRINGS, 84, 64, 90).voice('oboe', OBOE, 92, 76, 80).voice('flute', FLUTE, 88, 54, 80).voice('horn', HORN, 88, 48, 90).voice('low', CELLO, 92, 70).voice('timpani', TIMPANI, 80).voice('lute', LUTE, 80, 84)
    one, two = 'D A Bm G D G A A', 'G A D Bm Em A D D'
    song = 'F#4/1.5 G4/.5 A4/2 | C#5/1 B4/1 A4/2 | B4/1.5 A4/.5 F#4/2 | G4/1 A4/.5 G4/.5 D4/2 | F#4/1 A4/1 D5/2 | B4/1 A4/.5 G4/.5 B4/2 | A4/3 G4/.5 F#4/.5 | E4/4'
    other = 'D5/1.5 C#5/.5 B4/2 | C#5/1 D5/1 E5/2 | F#5/1.5 E5/.5 D5/2 | D5/1 C#5/.5 B4/.5 F#4/2 | G4/1 B4/1 E5/2 | C#5/1.5 B4/.5 A4/2 | D5/4 | r/4'
    bar = 0
    for part, names in enumerate((one, one, two, one)):
        p.figure('harp', bar, names, '0 2 3 4 5 4 3 2', 0.5, 3, 76, legato=2).figure('low', bar, names, '0 2', 2, 2, 66, legato=1)
        if part:
            p.chords('strings', bar, names, octave=3, force=58 + 6 * part)
            p.figure('lute', bar, names, '- 3 - 4 - 5 - 4', 0.5, 3, 56)
        bar += 8
    p.line('oboe', 0, song, 82).line('flute', 8, song, 80, 12).line('horn', 8, 'D4/4 | C#4/4 | D4/4 | B3/4 | A3/4 | B3/4 | C#4/4 | E4/4', 66)
    p.line('oboe', 16, other, 88).line('horn', 16, other, 72, -12).line('flute', 24, song, 84, 12).line('oboe', 24, song, 84).line('horn', 24, 'A3/2 D4/2 | E4/4 | D4/2 F#4/2 | D4/4 | F#4/4 | G4/4 | E4/4 | A4/4', 74)
    p.drums(24, 8, {('timpani', 'D2'): 'o-------o-------'}, force=60)
    return p


def legion():
    """C minor with a Phrygian second, slow: the dark capital under its red sky."""
    p = Piece(72, seed=13, gain=-1)
    p.voice('choir', CHOIR, 100, 64, 110).voice('low', BASS, 116, 64, 80).voice('strings', SLOW_STRINGS, 88, 50, 90).voice('reed', ENGLISH_HORN, 96, 76, 90).voice('bells', BELLS, 84, 40, 110).voice('taiko', TAIKO, 112, 64, 90).voice('pad', BOWED_PAD, 62, 64, 100).voice('tuba', TUBA, 88)
    one, two = 'Cm Cm Db Cm Cm Fm Db G', 'Ab Db Cm Cm Fm Db G Cm'
    song = 'G4/2 Ab4/1 G4/1 | Eb4/3 D4/.5 C4/.5 | Db4/2 F4/1 Eb4/1 | C4/4 | C5/2 B4/1 G4/1 | Ab4/1 G4/1 F4/2 | F4/1 Eb4/.5 Db4/.5 F4/2 | G4/4'
    other = 'Eb5/2 C5/1 Ab4/1 | F4/1 Ab4/1 Db5/2 | C5/3 B4/1 | C5/1 G4/1 Eb4/2 | F4/1.5 G4/.5 Ab4/2 | Db5/1 C5/1 Ab4/2 | G4/1 Ab4/.5 G4/.5 B4/2 | C5/4'
    bar = 0
    for part, names in enumerate((one, two, one)):
        p.figure('low', bar, names, '0! - 0 0', 1, 1, 88, legato=1).figure('tuba', bar, names, '0', 4, 1, 60, legato=0.9).chords('choir', bar, names, octave=3, force=66 + 8 * part).chords('pad', bar, names, octave=3, force=60)
        p.figure('strings', bar, names, '0 2 3 2', 1, 3, 62 + 6 * part, legato=1.1)
        p.drums(bar, 8, {('taiko', 'C2'): 'X-----o-x-------', ('taiko', 'G2'): '------------o-o-'}, force=76 + 6 * part)
        for b in range(0, 8, 4):
            p.line('bells', bar + b, 'C4/4', 92)
        bar += 8
    p.line('reed', 0, song, 86).line('reed', 8, other, 92).line('reed', 16, song, 92).line('choir', 16, song, 72, 12)
    return p


def dungeon():
    """Almost nothing: a low note that breathes, drops, and a tune that somebody forgot down there."""
    p = Piece(58, seed=17, gain=-2)
    p.voice('drone', CELLO, 88, 64, 110).voice('pad', WARM_PAD, 74, 50, 110).voice('halo', HALO, 50, 80, 120).voice('box', MUSIC_BOX, 84, 78, 120).voice('harp', HARP, 88, 46, 120).voice('bells', BELLS, 60, 64, 127).voice('trem', TREMOLO, 58, 84, 110).voice('taiko', TAIKO, 96, 64, 120).voice('choir', CHOIR, 58, 64, 127)
    names = 'Em Em C Em Am Em F Bsus4 Em C Am Em F C Bsus4 B Em Em F Em'
    p.chords('pad', 0, names, octave=3, force=60).chords('halo', 4, 'Am Em F Bsus4 Em C Am Em F C Bsus4 B', octave=4, force=52)
    for b, name in enumerate(names.split()):
        low = chord(name, 2)[0]
        p.note('drone', b * 4, 4.1, low, 70)
        p.note('drone', b * 4 + 0.1, 4, low + 7, 46)
        if b % 2 == 0:
            p.note('taiko', b * 4, 1, 36, 60)
            p.note('taiko', b * 4 + 0.6, 1, 36, 40)
        for _ in range(2):
            p.note('box', b * 4 + p.rng.randrange(8) / 2, 1, p.rng.choice(chord(name, 5)), p.rng.randrange(36, 58))
    p.line('harp', 4, 'E4/1 A4/1 C5/2 | B4/1.5 G4/.5 E4/2 | C5/1 A4/1 F4/2 | F#4/4', 72, legato=2).line('harp', 12, 'A4/1 C5/1 F4/2 | G4/1.5 E4/.5 C4/2 | E4/1 F#4/1 B3/2 | D#4/4', 74, legato=2)
    p.chords('choir', 8, 'Em C Am Em', octave=4, force=56).chords('trem', 14, 'Bsus4 B', octave=4, force=54).line('bells', 0, 'E3/4', 60).line('bells', 10, 'A3/4', 54).line('bells', 16, 'E3/4', 64)
    return p


# ---- the feasts

def festival():
    """A jig in G for the villages of the Crown: whistle, fiddle, lute and whatever can be hit. A beat is an eighth note."""
    p = Piece(352, 6, seed=19, gain=-1)
    p.voice('whistle', RECORDER, 100, 50, 50).voice('fiddle', FIDDLE, 88, 80, 50).voice('lute', LUTE, 100, 40, 40).voice('box', ACCORDION, 66, 88, 50).voice('low', PIZZICATO, 112, 64, 40).voice('taiko', TAIKO, 92, 64, 40).voice('flute', FLUTE, 84, 60, 50)
    a, b = 'G G C D G Em C D', 'G D Em C G D C G'
    tune = 'G4/1 B4/1 D5/1 G5/2 D5/1 | B4/1 D5/1 B4/1 G4/2 B4/1 | C5/1 E5/1 C5/1 G4/2 C5/1 | D5/1 C5/1 B4/1 A4/3 | G4/1 B4/1 D5/1 G5/2 A5/1 | B5/1 A5/1 G5/1 E5/2 G5/1 | E5/1 D5/1 C5/1 E5/1 D5/1 C5/1 | A4/1 B4/1 C5/1 D5/3'
    turn = 'B5/2 G5/1 D5/2 G5/1 | A5/2 F#5/1 D5/3 | G5/1 F#5/1 E5/1 B4/2 E5/1 | G5/1 E5/1 C5/1 E5/3 | D5/1 G5/1 B5/1 D5/1 G5/1 B5/1 | A5/1 G5/1 F#5/1 D5/2 F#5/1 | E5/1 G5/1 E5/1 D5/1 C5/1 A4/1 | G4/3 G4/3'
    beat = {('taiko', 'G2'): 'x--o-o', TAMBOURINE: 'o-ox-o', KICK: 'x-----', SIDE: '---x--'}
    bar = 0
    for part, (names, song) in enumerate(((a, tune), (a, tune), (b, turn), (b, turn), (a, tune), (b, turn))):
        p.figure('lute', bar, names, '0! 2 3 4 3 2', 1, 3, 82, legato=1.2).figure('low', bar, names, '0! - - 2 - -', 1, 2, 92)
        if part:
            p.drums(bar, 8, beat, 1, 74 + 3 * part)
            p.figure('box', bar, names, '- 1 2 - 1 2', 1, 4, 62).figure('box', bar, names, '- 2 3 - 2 3', 1, 4, 56)
        p.line('fiddle' if part in (1, 3) else 'whistle', bar, song, 92)
        if part >= 4:
            p.line('fiddle', bar, song, 88).line('flute', bar, song, 74, 12)
        bar += 8
    return p


def festival_dark():
    """How the peoples of the Legion dance: a shawm, hammered strings and far too many drums."""
    p = Piece(132, seed=23, gain=-1)
    p.voice('shawm', SHAWM, 84, 56, 50).voice('dulcimer', DULCIMER, 100, 84, 50).voice('low', BASS, 114).voice('taiko', TAIKO, 124, 64, 40).voice('fiddle', FIDDLE, 80, 40, 50).voice('choir', CHOIR, 78, 64, 70).voice('tuba', TUBA, 88)
    a, b = 'E5 E5 F E5 E5 Am F E5', 'Am G F E5 Am G F E5'
    tune = 'E4/.5 F4/.5 G#4/.5 A4/.5 B4/1 B4/1 | C5/.5 B4/.5 A4/.5 G#4/.5 B4/1 E4/1 | F4/.5 A4/.5 C5/.5 A4/.5 F4/1 A4/1 | G#4/.5 F4/.5 E4/.5 F4/.5 E4/2 | E4/.5 F4/.5 G#4/.5 A4/.5 B4/1 E5/1 | C5/.5 D5/.5 C5/.5 B4/.5 A4/1 C5/1 | A4/.5 G#4/.5 F4/.5 G#4/.5 A4/.5 G#4/.5 F4/1 | E4/1 E4/1 E4/2'
    turn = 'E5/1 C5/.5 D5/.5 E5/1 A4/1 | D5/1 B4/.5 C5/.5 D5/1 G4/1 | C5/1 A4/.5 B4/.5 C5/1 F4/1 | B4/.5 A4/.5 G#4/.5 F4/.5 E4/2 | E5/1 F5/.5 E5/.5 C5/1 A4/1 | D5/1 E5/.5 D5/.5 B4/1 G4/1 | C5/.5 B4/.5 A4/.5 G#4/.5 A4/.5 G#4/.5 F4/.5 A4/.5 | G#4/1 F4/1 E4/2'
    beat = {('taiko', 'E2'): 'X--x--x-X-x-x---', ('taiko', 'B2'): '--o--o-o--o--oxx', LOW_CONGA: 'x---x---x---x-x-', HIGH_CONGA: '--oo--oo--oo--oo', TAMBOURINE: '----x-------x---'}
    bar = 0
    for part, (names, song) in enumerate(((a, tune), (a, tune), (b, turn), (a, tune))):
        p.drums(bar, 8, beat, force=78 + 5 * part)
        p.figure('low', bar, names, '0! 0 - 0 0! - 0 0', 0.5, 1, 100).figure('dulcimer', bar, names, '0! 2 3 2 0 2 3 5', 0.5, 3, 78, legato=1).figure('tuba', bar, names, '0! - - -', 1, 1, 74)
        if part:
            p.line('shawm', bar, song, 84)
        if part != 1:
            p.line('fiddle', bar, song, 88)
        if part >= 2:
            p.chords('choir', bar, names, octave=3, force=80)
        bar += 8
    return p


def sea():
    """D dorian, long swells in six: a concertina that breathes with the waves, a whistle, a fiddle, and the horns when land is far."""
    p = Piece(196, 6, seed=31, gain=-1)
    p.voice('box', ACCORDION, 72, 84, 60).voice('harp', HARP, 100, 44, 80).voice('whistle', RECORDER, 98, 54, 90).voice('fiddle', FIDDLE, 84, 78, 80).voice('low', CELLO, 104, 64, 60).voice('strings', SLOW_STRINGS, 86, 64, 100).voice('horn', HORN, 98, 48, 100).voice('taiko', TAIKO, 88, 64, 60)
    a, b = 'Dm C Dm G Dm C Am Dm', 'F C G Dm F C Am7 Dm'
    tune = 'D4/2 A4/1 A4/2 B4/1 | C5/2 B4/1 G4/3 | A4/2 F4/1 D4/2 F4/1 | G4/3 B4/3 | A4/2 D5/1 D5/2 C5/1 | B4/2 G4/1 E4/3 | C4/2 E4/1 G4/2 E4/1 | D4/6'
    turn = 'F5/3 C5/2 D5/1 | E5/2 D5/1 C5/3 | B4/2 C5/1 D5/2 G4/1 | A4/6 | F5/3 A5/2 G5/1 | E5/2 C5/1 G4/3 | A4/2 C5/1 B4/2 G4/1 | A4/3 D4/3'
    under = 'F4/3 F4/3 | E4/3 E4/3 | D4/3 A3/3 | D4/3 G4/3 | F4/3 A4/3 | G4/3 C4/3 | E4/3 C4/3 | D4/6'
    p.figure('harp', 0, 'Dm Dm C Dm', '0! 2 3 4 3 2', 1, 3, 66, legato=1.6).chords('box', 2, 'C Dm', octave=4, force=50)
    bar = 4
    for part, (names, song) in enumerate(((a, tune), (a, tune), (b, turn), (a, tune), (b, turn))):
        p.figure('harp', bar, names, '0! 2 3 4 3 2', 1, 3, 70 + 3 * part, legato=1.6).figure('low', bar, names, '0! - - 2 - -', 1, 2, 78 + 3 * part, legato=2.6)
        if part:
            p.chords('box', bar, names, octave=4, force=46 + 4 * part).drums(bar, 8, {('taiko', 'D2'): 'x--o--', TAMBOURINE: '---o-o'}, 1, 60 + 5 * part)
        p.line('fiddle' if part == 1 else 'whistle', bar, song, 86 + 2 * part)
        if part >= 2:
            p.chords('strings', bar, names, octave=3, force=60 + 5 * part)
        if part >= 3:
            p.line('fiddle', bar, song, 82, 0 if part == 3 else -12).line('horn', bar, under if part == 3 else song, 80 if part == 3 else 88, 0 if part == 3 else -12)
        bar += 8
    p.figure('harp', bar, 'Dm C Dm Dm', '0! 2 3 4 3 2', 1, 3, 64, legato=1.6).chords('strings', bar, 'Dm C Dm Dm', octave=3, force=58)
    return p


def corsairs():
    """D minor, a gallop in six with the wind behind: low strings that chase, brass from the other deck, and a fiddle that laughs at both."""
    p = Piece(420, 6, seed=37)
    p.voice('low', BASS, 122).voice('strings', STRINGS, 100, 44).voice('cello', CELLO, 112, 78).voice('bone', TROMBONE, 108, 82).voice('horn', HORN, 112, 50).voice('trumpet', TRUMPET, 92, 80).voice('fiddle', FIDDLE, 92, 58).voice('choir', CHOIR, 98, 64, 90).voice('taiko', TAIKO, 124, 64, 40).voice('timpani', TIMPANI, 116)
    a, b, c = 'Dm Dm Bb A Dm Gm A Dm', 'F C Gm Dm Bb F Edim A', 'Gm Gm Dm Dm Eb Eb A A7'
    chase = 'D3/2 E3/1 F3/2 G3/1 | A3/3 D3/3 | Bb3/2 A3/1 G3/2 F3/1 | E3/3 C#3/3 | D3/2 F3/1 A3/2 D4/1 | Bb3/2 A3/1 G3/3 | A3/1 G3/1 F3/1 E3/2 C#3/1 | D3/6'
    song = 'A4/4 F4/1 A4/1 | C5/3 G4/3 | Bb4/2 A4/1 G4/2 Bb4/1 | A4/4 D4/2 | D5/4 C5/1 Bb4/1 | A4/3 C5/3 | Bb4/2 G4/1 E4/2 G4/1 | A4/3 C#5/3'
    laugh = 'D5/1 E5/1 F5/1 E5/1 D5/1 C#5/1 | D5/1 A4/1 F4/1 D4/3 | D5/1 C5/1 Bb4/1 F5/1 D5/1 Bb4/1 | C#5/1 E5/1 A5/1 E5/3 | F5/1 E5/1 D5/1 A5/1 F5/1 D5/1 | G5/1 F5/1 E5/1 D5/1 Bb4/1 G4/1 | A4/1 C#5/1 E5/1 G5/1 E5/1 C#5/1 | D5/6'
    storm = 'G2/3 Bb2/3 | D3/6 | F2/3 A2/3 | D3/6 | Eb3/3 G2/3 | Bb2/6 | A2/3 C#3/3 | E3/6'
    drums = {('taiko', 'D2'): 'X-xx-x', ('timpani', 'D2'): 'x-----'}
    kit = {KICK: 'x--x-x', SNARE: '---X-o', CLOSED: 'x-ox-o'}
    bar = 0
    for part, names in enumerate((a, a, b, a, c, b, a)):
        p.figure('strings', bar, names, '0! 0 2 3 2 0', 1, 3, 76 + 3 * part).figure('low', bar, names, '0! - 0 0 - 0', 1, 1, 102)
        p.drums(bar, 8, drums, 1, 78 + 3 * part)
        if part and part != 4:
            p.drums(bar, 8, kit, 1, 72 + 3 * part)
        p.drums(bar, 1, {CRASH: 'x-----'}, 1, 86).drums(bar + 7, 1, {('taiko', 'D2'): 'xoxxxxxxXxXx', SNARE: '------xxxxxx'}, 0.5, 88)
        bar += 8
    p.line('cello', 0, chase, 108).line('cello', 8, chase, 104).line('horn', 8, chase, 96, 12)
    p.line('horn', 16, song, 106).chords('choir', 16, b, octave=4, force=72)
    p.line('fiddle', 24, laugh, 100).line('cello', 24, chase, 100)
    p.line('bone', 32, storm, 112, 12).chords('choir', 32, c, octave=4, force=96)
    p.line('trumpet', 40, song, 92).line('horn', 40, song, 104, -12).chords('choir', 40, b, octave=4, force=88)
    p.line('fiddle', 48, laugh, 100).line('trumpet', 48, chase, 86, 12).line('bone', 48, chase, 108).chords('choir', 48, a, octave=4, force=88)
    return p


def margin():
    """A minor waltz on a white page: a music box that somebody winds up again, a cello that remembers, and a tune of five
    notes, E D G E A, that is only finished the last time."""
    p = Piece(84, 3, seed=29, gain=-2)
    p.voice('box', MUSIC_BOX, 108, 58, 100).voice('bell', CELESTA, 80, 80, 100).voice('harp', HARP, 88, 48, 90).voice('cello', CELLO, 100, 70, 80).voice('strings', SLOW_STRINGS, 80, 64, 100).voice('halo', HALO, 50, 64, 110).voice('flute', FLUTE, 84, 76, 90)
    one, two = 'Am Em F C Dm Am E E', 'F G Em Am Dm G C E'
    song = 'E5/2 D5/1 | G5/2 E5/1 | A5/1.5 G5/.5 F5/1 | E5/3 | F5/1 E5/1 D5/1 | C5/1 B4/1 A4/1 | B4/2 C5/1 | B4/3'
    other = 'A4/1 C5/1 F5/1 | D5/2 B4/1 | G5/1.5 F#5/.5 G5/1 | E5/2 C5/1 | F5/1 E5/1 D5/1 | B4/1 D5/1 G5/1 | E5/2 G5/1 | G#5/3'
    last = 'E5/2 D5/1 | G5/2 E5/1 | A5/3 | G5/1 E5/1 C5/1 | D5/1 F5/1 A5/1 | C5/1 E5/1 A4/1 | B4/1 G#4/1 B4/1 | A4/3'
    p.line('box', 0, song, 84).figure('harp', 4, 'Dm Am E E', '0 2 4', 1, 3, 52, legato=2)
    bar = 8
    for part, names in enumerate((one, two, one)):
        p.figure('harp', bar, names, '0 2 4', 1, 3, 62 + 4 * part, legato=2).chords('halo', bar, names, octave=4, force=44)
        if part:
            p.chords('strings', bar, names, octave=3, force=56 + 8 * part)
        bar += 8
    p.line('cello', 8, song, 86, -24).line('box', 8, 'r/2 A5/1 | r/2 B5/1 | r/2 C6/1 | r/2 G5/1 | r/2 A5/1 | r/2 E5/1 | r/2 G#5/1 | r/2 E5/1', 58)
    p.line('flute', 16, other, 80).line('cello', 16, 'F3/3 | G3/3 | E3/3 | A3/3 | D3/3 | G3/3 | C3/3 | E3/3', 74)
    p.line('box', 24, last, 90).line('bell', 24, last, 62, 12).line('cello', 24, last, 88, -24).line('flute', 24, 'C5/3 | B4/3 | C5/3 | E5/3 | F5/3 | E5/3 | D5/3 | C5/3', 62)
    return p


# ---- the calls: they are played once

def call(tempo, voices, lines, chords=(), drums=()):
    p = Piece(tempo, seed=29)
    for k, (name, program, volume) in enumerate(voices):
        p.voice(name, program, volume, 64 + (k % 2 * 2 - 1) * 12 * (k > 0), 90)
    for voice, text, force, up in lines:
        p.line(voice, 0, text, force, up)
    for voice, names, each, octave, force in chords:
        p.chords(voice, 0, names, each, octave, force)
    for pattern, bars in drums:
        p.drums(0, bars, pattern)
    return p


CALLS = {
    # A lord sees whoever comes for them.
    'boss/appear': lambda: call(96, [('bone', TROMBONE, 118), ('low', BASS, 124), ('choir', CHOIR, 108), ('trem', TREMOLO, 104), ('taiko', TAIKO, 127), ('tuba', TUBA, 120)],
                                [('bone', 'D3/.5 D3/.5 Ab3!/3', 112, 0), ('tuba', 'D2/.5 D2/.5 Ab2!/3', 112, 0), ('low', 'D2/.5 D2/.5 D2!/3', 116, 0)], [('choir', 'Ddim Ddim', 2, 4, 96), ('trem', 'Ddim Ddim', 2, 4, 90)], [({('taiko', 'D2'): 'X-X-X-----------', CRASH: '----x-----------'}, 1)]),
    # One of them has fallen.
    'boss/fall': lambda: call(108, [('trumpet', TRUMPET, 112), ('horn', HORN, 116), ('strings', STRINGS, 108), ('low', BASS, 118), ('timpani', TIMPANI, 118), ('choir', CHOIR, 96)],
                              [('trumpet', 'D4/.5 F#4/.5 A4/.5 D5/1.5 C5/.5 D5/.5 | E5/1 F#5!/3', 106, 0), ('horn', 'D3/.5 F#3/.5 A3/.5 D4/1.5 C4/.5 D4/.5 | A3/1 D4!/3', 106, 0)], [('strings', 'D D C D', 2, 3, 92), ('choir', 'D D C D', 2, 4, 84), ('low', 'D5 D5 C5 D5', 2, 1, 96)],
                              [({('timpani', 'D2'): 'x-x-x-x-x-------', CRASH: '------x---------'}, 1)]),
    'king/duel': lambda: call(120, [('trumpet', TRUMPET, 118), ('horn', HORN, 114), ('timpani', TIMPANI, 122)], [('trumpet', 'G4/.33 G4/.33 G4/.34 G4/1 D5/1 G4/1 | Bb4/1 D5!/3', 110, 0), ('horn', 'G3/.33 G3/.33 G3/.34 G3/1 G3/1 G3/1 | G3/1 G3!/3', 106, 0)], (),
                              [({('timpani', 'G2'): 'x-xxx---x---x-xx'}, 1), ({CRASH: '----------------'}, 1)]),
    # The horns of each side: bright and open, and low and crooked.
    'war/horn_crown': lambda: call(84, [('horn', HORN, 127), ('trumpet', TRUMPET, 96)], [('horn', 'G3/.75 D4/.25 D4/1 G4!/2', 118, 0), ('horn', 'G3/.75 G3/.25 G3/1 D4!/2', 112, 0), ('trumpet', 'r/2 G4/2', 84, 0)]),
    'war/horn_legion': lambda: call(66, [('tuba', TUBA, 127), ('bone', TROMBONE, 120), ('shawm', SHAWM, 52)], [('tuba', 'C2/1 Db2!/2.6', 124, 0), ('bone', 'C3/1 Db3!/2.6', 116, 0), ('bone', 'G2/1 G2!/2.6', 112, 0), ('shawm', 'C4/1 Db4/2.4', 80, 0)]),
    'war/victory': lambda: call(126, [('trumpet', TRUMPET, 116), ('horn', HORN, 116), ('strings', STRINGS, 104), ('timpani', TIMPANI, 118)], [('trumpet', 'C5/.5 C5/.5 C5/.5 G4/.5 C5/1 E5/1 | D5/.5 E5/.5 F5/.5 D5/.5 E5!/2.5', 108, 0), ('horn', 'C4/2 G3/2 | G3/2 C4/2.5', 106, 0)], [('strings', 'C C G C', 2, 3, 90)],
                                 [({('timpani', 'C2'): 'x-x-x-x-x---x---', SNARE: 'x-ooo-oox-ooo-oo'}, 1), ({CRASH: 'x---------------'}, 1)]),
    'war/defeat': lambda: call(69, [('horn', HORN, 112), ('strings', SLOW_STRINGS, 116), ('low', CELLO, 116), ('bells', BELLS, 104)], [('horn', 'E4/1 D4/.5 C4/.5 B3/1 A3!/2.5', 98, 0), ('bells', 'A3/4', 104, 0)], [('strings', 'Am E Am', 2, 3, 90), ('low', 'A5 E5 A5', 2, 2, 90)]),
    'festival/start': lambda: call(150, [('whistle', RECORDER, 116), ('fiddle', FIDDLE, 98), ('lute', LUTE, 114), ('bells', BELLS, 84)], [('whistle', 'G4/.5 B4/.5 D5/.5 G5/1 F#5/.5 E5/.5 F#5/.5 | G5!/2', 108, 0), ('fiddle', 'G4/.5 B4/.5 D5/.5 G5/1 D5/.5 C5/.5 D5/.5 | B4!/2', 96, 0), ('lute', 'G3+B3+D4/1.5 G3+B3+D4/1 C4+E4+G4/1 D4+F#4+A4/.5 | G3+B3+D4+G4!/2', 98, 0), ('bells', 'r/4 | G4/2', 80, 0)], (),
                                    [({TAMBOURINE: 'x-x-x-x-x-x-xxxx', KICK: 'x-----x---x-----'}, 1)]),
    'festival/prize': lambda: call(160, [('bell', CELESTA, 120), ('trumpet', TRUMPET, 92), ('harp', HARP, 116)], [('bell', 'G5/.25 B5/.25 D6/.25 G6/1.5', 110, 0), ('trumpet', 'D5/.25 D5/.25 D5/.25 G5!/1.25', 92, 0), ('harp', 'G3/.25 B3/.25 D4/.25 G4+B4+D5+G5/1.5', 104, 0)]),
}
MUSIC = {'music/' + piece.__name__: piece for piece in (boss, dragon, king, war, crown, legion, dungeon, festival, festival_dark, margin, sea, corsairs)}


def soundfont():
    found = [os.environ['SOUNDFONT']] if 'SOUNDFONT' in os.environ else glob.glob('/usr/share/sound*/**/*.sf2', recursive=True) + glob.glob(os.path.expanduser('~/.local/share/Steam/compatibilitytools.d/*/files/share/soundfonts/GeneralUser-GS.sf2'))
    if not found:
        sys.exit('No soundfont: set SOUNDFONT to a General MIDI .sf2')
    return found[0]


def loudness(path):
    text = subprocess.run(['ffmpeg', '-hide_banner', '-nostats', '-i', path, '-af', 'ebur128=peak=sample', '-f', 'null', '-'], capture_output=True, text=True).stderr
    return float(re.findall(r'I:\s+(-?[\d.]+) LUFS', text)[-1]), float(re.findall(r'Peak:\s+(-?[\d.]+) dBFS', text)[-1])


def render(name):
    loops = name in MUSIC
    piece = (MUSIC if loops else CALLS)[name]()
    data, seconds = piece.midi(2 if loops else 1)
    with tempfile.TemporaryDirectory() as folder:
        midi, wav, cut = (os.path.join(folder, part) for part in ('a.mid', 'a.wav', 'b.wav'))
        with open(midi, 'wb') as handle:
            handle.write(data)
        subprocess.run(['fluidsynth', '-ni', '-a', 'file', '-F', wav, '-r', '44100', '-g', '0.45', '-o', 'synth.reverb.room-size=0.75', '-o', 'synth.reverb.level=0.75', soundfont(), midi], check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        first, last = (int(seconds * 44100), int(seconds * 2 * 44100)) if loops else (0, int((seconds + 0.6) * 44100))
        trim = 'atrim=start_sample=%d:end_sample=%d,asetpts=PTS-STARTPTS' % (first, last)
        if not loops:
            trim += ',afade=t=out:st=%.2f:d=1.2' % (seconds - 0.6)
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-af', trim] + ([] if loops else ['-ac', '1']) + [cut], check=True)
        loud, peak = loudness(cut)
        gain = min((-19 if loops else -15) + piece.gain - loud, -1.5 - peak + (4 if loops else 3))
        path = OUT + name + '.ogg'
        os.makedirs(os.path.dirname(path), exist_ok=True)
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', cut, '-af', 'volume=%.2fdB,alimiter=limit=0.84:level=0:attack=2:release=60' % gain, '-c:a', 'libvorbis', '-q:a', '2' if loops else '3', '-map_metadata', '-1', '-fflags', '+bitexact', path], check=True)
    return '%-22s %5.1f s  %6.1f LUFS  gain %+5.1f  %4d KB' % (name, seconds, loud, gain, os.path.getsize(path) // 1024)


def main():
    names = [name for name in list(MUSIC) + list(CALLS) if not sys.argv[1:] or any(part in name for part in sys.argv[1:])]
    with concurrent.futures.ThreadPoolExecutor(6) as pool:
        for line in pool.map(render, names):
            print(line)


if __name__ == '__main__':
    main()
