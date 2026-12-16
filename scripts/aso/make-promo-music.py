#!/usr/bin/env python3
"""VixPlay — an original backing track for the promo videos (make-promo-videos.py).

Synthesised from scratch (no samples, no third-party music), so it's free to use anywhere:
120 BPM, A minor -> F -> C -> G, a soft pad, bass, a plucked arpeggio and light drums. It follows
the videos' scenes: pad alone under the logo (0-2.6 s), the beat comes in with the first
screenshot, the full groove from "Skip the intro" (6.6 s), and everything settles on a C major
chord for the end card (18.6 s), fading out by 21.6 s.

Pure Python (standard library only). Writes a 44.1 kHz stereo 16-bit WAV.

Usage:  python3 scripts/aso/make-promo-music.py OUT.wav [--seconds 21.6]
"""
from __future__ import annotations
import argparse, math, random, struct, wave

SR = 44100
BPM = 120
BEAT = 60 / BPM            # 0.5 s
BAR = 4 * BEAT             # 2 s

# The videos cut every 2 bars after a 0.6 s pickup, so every cut lands on a bar line.
BEAT_IN = 2.6              # first screenshot
GROOVE_IN = 6.6            # "Skip the intro"
END_CARD = 18.6            # end card


def midi(n: float) -> float:
    return 440.0 * 2 ** ((n - 69) / 12)


# One chord per bar: (root MIDI note for the bass, chord tones for pad/arp)
PROGRESSION = [
    (45, [57, 60, 64, 69]),   # A minor
    (41, [57, 60, 65, 69]),   # F major (A C F A)
    (48, [55, 60, 64, 67]),   # C major
    (43, [55, 59, 62, 67]),   # G major
]
FINAL = (48, [55, 60, 64, 67, 72])   # C major, held under the end card


class Mix:
    def __init__(self, seconds: float):
        self.n = int(seconds * SR)
        self.l = [0.0] * self.n
        self.r = [0.0] * self.n

    def add(self, start: float, samples, gain: float, pan: float = 0.0):
        """Add mono `samples` at `start` seconds; pan -1 (left) .. 1 (right), equal power."""
        i0 = int(start * SR)
        gl = gain * math.cos((pan + 1) * math.pi / 4)
        gr = gain * math.sin((pan + 1) * math.pi / 4)
        l, r, n = self.l, self.r, self.n
        for k, s in enumerate(samples):
            i = i0 + k
            if i >= n:
                break
            if i >= 0:
                l[i] += s * gl
                r[i] += s * gr


def env_adsr(n: int, a: float, d: float, s: float, rel: float, hold: int):
    """Per-sample ADSR: attack a s, decay d s to level s, held until sample `hold`, release rel s."""
    out = []
    an, dn, rn = max(1, int(a * SR)), max(1, int(d * SR)), max(1, int(rel * SR))
    for i in range(n):
        if i < an:
            v = i / an
        elif i < an + dn:
            v = 1 - (1 - s) * (i - an) / dn
        elif i < hold:
            v = s
        else:
            v = s * max(0.0, 1 - (i - hold) / rn)
        out.append(v)
    return out


_TABLE_N = 2048
# one cycle of a soft saw: the first six harmonics at 1/h
_SAW = [sum(math.sin(2 * math.pi * h * k / _TABLE_N) / h for h in range(1, 7)) / 2.2 for k in range(_TABLE_N)]


def pad_note(freq: float, length: float, release: float = 0.8):
    """Warm pad: three slightly detuned soft-saw voices from a wavetable, one-pole low-pass."""
    n = int((length + release) * SR)
    env = env_adsr(n, 0.35, 0.4, 0.8, release, int(length * SR))
    out, y = [], 0.0
    steps = [freq * dt * _TABLE_N / SR for dt in (0.997, 1.0, 1.004)]
    ph = [random.random() * _TABLE_N for _ in steps]
    cutoff = 1 - math.exp(-2 * math.pi * 1800 / SR)
    tab, N = _SAW, _TABLE_N
    s0, s1, s2 = steps
    p0, p1, p2 = ph
    for i in range(n):
        v = tab[int(p0) % N] + tab[int(p1) % N] + tab[int(p2) % N]
        p0 += s0; p1 += s1; p2 += s2
        y += cutoff * (v / 3 - y)
        out.append(y * env[i])
    return out


def bass_note(freq: float, length: float):
    n = int((length + 0.05) * SR)
    env = env_adsr(n, 0.005, 0.15, 0.6, 0.05, int(length * SR))
    return [(math.sin(2 * math.pi * freq * i / SR) + 0.25 * math.sin(4 * math.pi * freq * i / SR)) * env[i]
            for i in range(n)]


def pluck(freq: float, length: float = 0.35):
    """A bright plucked note: sine + octave triangle-ish, exponential decay."""
    n = int(length * SR)
    out = []
    for i in range(n):
        t = i / SR
        e = math.exp(-t * 9) * min(1.0, i / 60)
        v = math.sin(2 * math.pi * freq * t) + 0.35 * math.sin(4 * math.pi * freq * t) \
            + 0.12 * math.sin(6 * math.pi * freq * t)
        out.append(v * e)
    return out


def kick():
    n = int(0.35 * SR)
    out, ph = [], 0.0
    for i in range(n):
        t = i / SR
        f = 45 + 85 * math.exp(-t * 30)
        ph += 2 * math.pi * f / SR
        out.append(math.sin(ph) * math.exp(-t * 9) * min(1.0, i / 20))
    return out


def clap():
    n = int(0.22 * SR)
    out, y, prev = [], 0.0, 0.0
    for i in range(n):
        t = i / SR
        x = random.uniform(-1, 1)
        hp = x - prev; prev = x                      # crude high-pass
        y += 0.35 * (hp - y)                          # then soften
        # three quick bursts like a hand clap
        burst = sum(math.exp(-max(0.0, t - o) * 60) if t >= o else 0 for o in (0.0, 0.011, 0.022))
        out.append(y * (0.6 * burst + math.exp(-t * 18)))
    return out


def hat():
    n = int(0.06 * SR)
    out, prev = [], 0.0
    for i in range(n):
        x = random.uniform(-1, 1)
        hp = x - prev; prev = x
        out.append(hp * math.exp(-i / SR * 70))
    return out


def riser(length: float):
    """Soft filtered-noise swell into a section change."""
    n = int(length * SR)
    out, y = [], 0.0
    for i in range(n):
        k = i / n
        c = 0.02 + 0.25 * k
        y += c * (random.uniform(-1, 1) - y)
        out.append(y * k * k)
    return out


def render(seconds: float, seed: int = 7) -> Mix:
    random.seed(seed)
    m = Mix(seconds)
    # segments: the intro (0 .. 2.6 s, a 0.6 s pickup plus one bar), then one bar each
    bounds = [0.0] + [BEAT_IN + i * BAR for i in range(int((END_CARD - BEAT_IN) / BAR) + 1)]
    for b, (start, end) in enumerate(zip(bounds, bounds[1:])):
        root, tones = PROGRESSION[b % len(PROGRESSION)]
        length = end - start
        for j, n in enumerate(tones):
            m.add(start, pad_note(midi(n), length, release=0.6), 0.10, pan=(-0.5 + j / 3))
        if start < BEAT_IN:
            # intro: a soft pluck on each beat after the first bar line (0.6 s)
            for q, t in enumerate(x * BEAT + 0.6 for x in range(4)):
                m.add(t, pluck(midi(tones[q % len(tones)] + 12), 0.6), 0.09, pan=-0.2 + 0.13 * q)
            continue
        light = start < GROOVE_IN        # 2.6 .. 6.6 s: build up to the full groove
        # bass: eighth-note pulse on the root, octave jump on the "and" of 4
        for e in range(8):
            note = root + (12 if e == 7 else 0)
            m.add(start + e * BEAT / 2, bass_note(midi(note), BEAT / 2 * 0.85), 0.20)
        # arpeggio: sixteenths up and down the chord
        pattern = [0, 1, 2, 3, 2, 1, 2, 3]
        for s16 in range(16):
            n = tones[pattern[s16 % 8]] + 12
            vel = (0.75 if s16 % 4 == 0 else 0.5) * (0.7 if light else 1.0)
            m.add(start + s16 * BEAT / 4, pluck(midi(n)), 0.07 * vel, pan=0.35 if s16 % 2 else -0.35)
    # --- drums
    t = BEAT_IN
    k = kick()
    c = clap()
    h = hat()
    beat_idx = 0
    while t < END_CARD - 0.01:
        if t >= GROOVE_IN or beat_idx % 2 == 0:      # half-time kick before the groove
            m.add(t, k, 0.55)
        if t >= GROOVE_IN and beat_idx % 2 == 1:
            m.add(t, c, 0.18, pan=0.1)
        if t >= GROOVE_IN:
            m.add(t + BEAT / 2, h, 0.10, pan=-0.3)
        t += BEAT
        beat_idx += 1
    # --- risers into the groove and into the end card
    m.add(GROOVE_IN - 1.0, riser(1.0), 0.08)
    m.add(END_CARD - 1.2, riser(1.2), 0.10)
    # --- end card: a C major chord with a last kick and a sparkle, ringing out
    root, tones = FINAL
    tail = seconds - END_CARD
    for j, n in enumerate(tones):
        m.add(END_CARD, pad_note(midi(n), tail * 0.85, release=tail * 0.4), 0.10, pan=(-0.6 + j * 0.3))
    m.add(END_CARD, bass_note(midi(root), 1.2), 0.22)
    m.add(END_CARD, k, 0.5)
    for j, n in enumerate([72, 76, 79, 84]):
        m.add(END_CARD + j * BEAT / 2, pluck(midi(n), 0.9), 0.06, pan=(-0.3 + j * 0.2))
    return m


def master(m: Mix, seconds: float):
    """Short stereo echo for width, soft clip, normalise to -1 dBFS, fade in/out."""
    d = int(BEAT * 0.75 * SR)
    l, r = m.l, m.r
    for i in range(m.n - 1, d - 1, -1):
        l[i] += 0.18 * r[i - d]
        r[i] += 0.18 * l[i - d]
    l[:] = [math.tanh(x * 1.2) for x in l]
    r[:] = [math.tanh(x * 1.2) for x in r]
    peak = max(max(abs(x) for x in l), max(abs(x) for x in r), 1e-9)
    g = 10 ** (-1 / 20) / peak
    fin, fout = int(0.15 * SR), int(1.0 * SR)
    for i in range(m.n):
        f = 1.0
        if i < fin:
            f = i / fin
        elif i > m.n - fout:
            f = max(0.0, (m.n - i) / fout)
        l[i] *= g * f
        r[i] *= g * f


def write_wav(m: Mix, path: str):
    with wave.open(path, "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        frames = bytearray()
        for a, b in zip(m.l, m.r):
            frames += struct.pack("<hh", int(max(-1, min(1, a)) * 32767), int(max(-1, min(1, b)) * 32767))
        w.writeframes(bytes(frames))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out")
    ap.add_argument("--seconds", type=float, default=21.6)
    a = ap.parse_args()
    m = render(a.seconds)
    master(m, a.seconds)
    write_wav(m, a.out)
    rms = math.sqrt(sum(x * x for x in m.l) / m.n)
    print(f"wrote {a.out}: {a.seconds} s, RMS {20 * math.log10(max(rms, 1e-9)):.1f} dBFS")


if __name__ == "__main__":
    main()
