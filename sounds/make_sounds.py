"""Generates the six Tank Royale sounds from scratch: no recordings, no third-party material.

Usage: python make_sounds.py OUTPUT_DIR
The files are 44.1 kHz, 16 bit, stereo WAV, and the same every time. README.md tells how they are used.
"""
import sys
import wave
from pathlib import Path

import numpy as np

SR = 44100
rng = np.random.default_rng(2026)


def t(sec):
    return np.arange(int(sec * SR)) / SR


def noise(sec):
    return rng.standard_normal(int(sec * SR))


def band(x, lo=0.0, hi=SR / 2, order=2):
    """Zero-phase filter in the frequency domain, padded so nothing wraps around."""
    n = len(x)
    f = np.fft.rfftfreq(2 * n, 1 / SR)
    h = np.ones_like(f)
    if lo > 0:
        h *= 1 / np.sqrt(1 + (lo / np.maximum(f, 1e-3)) ** (2 * order))
    if hi < SR / 2:
        h *= 1 / np.sqrt(1 + (f / hi) ** (2 * order))
    return np.fft.irfft(np.fft.rfft(x, 2 * n) * h)[:n]


def closing(x, start, end, tau):
    """Low-pass whose cutoff falls from start to end, as when a blast loses its brightness."""
    cuts = np.geomspace(start, end, 9)
    layers = np.array([band(x, hi=c) for c in cuts])
    now = end + (start - end) * np.exp(-np.arange(len(x)) / SR / tau)
    pos = np.clip(np.log(now / start) / np.log(end / start) * 8, 0, 7.9999)
    i = pos.astype(int)
    f = pos - i
    k = np.arange(len(x))
    return layers[i, k] * (1 - f) + layers[i + 1, k] * f


def norm(x):
    return x / max(1e-9, np.abs(x).max())


def sweep(sec, f0, f1, tau, decay, fm=0.0, ratio=1.41):
    x = t(sec)
    f = f1 + (f0 - f1) * np.exp(-x / tau)
    p = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(p + fm * np.exp(-x / decay) * np.sin(p * ratio)) * np.exp(-x / decay)


def metal(sec, modes, decay, bright=1.0):
    """A struck plate: tones that do not form a chord, the high ones dying first."""
    x = t(sec)
    out = np.zeros_like(x)
    for i, f in enumerate(modes):
        d = decay / (1 + 0.35 * i)
        a = bright ** i / (1 + 0.25 * i)
        for detune in (0.997, 1.004):
            out += a * np.sin(2 * np.pi * f * detune * x + rng.uniform(0, 6.28)) * np.exp(-x / d)
    return norm(out) * np.minimum(1, x / 0.0006)


def crackle(sec, rate, decay, lo=2500):
    x = t(sec)
    hits = (rng.random(len(x)) < rate / SR * np.exp(-x / decay)) * rng.uniform(-1, 1, len(x))
    tail = np.exp(-t(0.004) / 0.0007) * rng.standard_normal(int(0.004 * SR))
    return norm(band(np.convolve(hits, tail)[: len(x)], lo=lo) * np.exp(-x / decay / 2))


class Mix:
    def __init__(self, sec):
        self.b = np.zeros((int(sec * SR), 2))

    def add(self, x, gain=1.0, at=0.0, pan=0.0):
        i = int(at * SR)
        x = x.copy()
        k = len(x) // 4
        x[-k:] *= np.cos(np.linspace(0, np.pi / 2, k)) ** 2  # no part may stop abruptly
        n = min(len(x), len(self.b) - i)
        a = (pan + 1) * np.pi / 4
        self.b[i : i + n, 0] += x[:n] * gain * np.cos(a) * 1.414
        self.b[i : i + n, 1] += x[:n] * gain * np.sin(a) * 1.414
        return self

    def room(self, sec, wet, hi=5000):
        n = len(self.b)
        for c in (0, 1):
            ir = band(noise(sec), 120, hi) * np.exp(-t(sec) / (sec / 5))
            ir[: int(0.006 * SR)] = 0
            ir /= np.sqrt((ir ** 2).sum())
            m = n + len(ir)
            self.b[:, c] += wet * np.fft.irfft(np.fft.rfft(self.b[:, c], m) * np.fft.rfft(ir, m), m)[:n]
        return self

    def save(self, path, peak_db, drive=1.5):
        x = self.b - self.b.mean(axis=0)
        x = np.tanh(x / np.abs(x).max() * drive)
        n = int(0.03 * SR)
        x[-n:] *= np.linspace(1, 0, n)[:, None] ** 2
        x *= 10 ** (peak_db / 20) / np.abs(x).max()
        with wave.open(str(path), "wb") as w:
            w.setnchannels(2)
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes((x * 32767).round().astype("<i2").tobytes())


def click(ms=2.5):
    return norm(band(noise(0.03), lo=1800) * np.exp(-t(0.03) / (ms / 1000)))


def boom(sec, start, end, tau, decay):
    return norm(closing(noise(sec), start, end, tau) * np.exp(-t(sec) / decay))


def gunshot():
    m = Mix(0.6)
    m.add(click(), 0.5)
    m.add(sweep(0.5, 230, 46, 0.03, 0.12), 1.0)
    m.add(boom(0.4, 7000, 350, 0.03, 0.06), 0.6)
    m.add(sweep(0.4, 2100, 240, 0.045, 0.075, fm=1.6), 0.32)
    return m.room(0.35, 0.16), -6


def bullet_hit():
    m = Mix(1.0)
    m.add(click(3.5), 0.7)
    m.add(sweep(0.6, 150, 42, 0.04, 0.16), 0.95)
    m.add(boom(0.8, 8000, 260, 0.05, 0.13), 0.75)
    m.add(metal(0.7, [412, 659, 987, 1493, 2236, 3181], 0.2), 0.34, 0.004, -0.15)
    m.add(crackle(0.7, 420, 0.16), 0.3, 0.03, 0.2)
    return m.room(0.5, 0.2), -4


def bullets_collision():
    m = Mix(0.65)
    m.add(click(), 0.45)
    m.add(sweep(0.4, 2600, 420, 0.06, 0.09, fm=2.4), 0.5, 0, -0.5)
    m.add(sweep(0.4, 900, 1900, 0.07, 0.08, fm=2.0, ratio=1.73), 0.4, 0.012, 0.5)
    m.add(boom(0.4, 9000, 900, 0.04, 0.07), 0.5)
    m.add(sweep(0.3, 190, 80, 0.03, 0.06), 0.4)
    m.add(crackle(0.55, 700, 0.12, 3500), 0.4, 0.02)
    return m.room(0.4, 0.2, 7000), -7


def wall_collision():
    m = Mix(0.5)
    m.add(click(2), 0.2)
    m.add(sweep(0.4, 115, 50, 0.03, 0.09), 1.0)
    m.add(boom(0.3, 1800, 250, 0.03, 0.05), 0.6)
    m.add(metal(0.4, [143, 236, 377, 598, 871], 0.09, 0.9), 0.4)
    return m.room(0.3, 0.14, 2500), -7


def bots_collision():
    m = Mix(0.8)
    crunch = band(noise(0.3), 300, 3800) * np.exp(-t(0.3) / 0.07)
    crunch *= np.repeat(rng.random(60) ** 2, int(0.3 * SR) // 60 + 1)[: len(crunch)]
    m.add(click(2), 0.35)
    m.add(sweep(0.4, 130, 58, 0.03, 0.08), 0.85)
    m.add(metal(0.7, [231, 389, 613, 917, 1374, 2093], 0.17), 0.6, 0, -0.3)
    m.add(metal(0.6, [268, 437, 702, 1041, 1588], 0.13), 0.4, 0.037, 0.35)
    m.add(norm(crunch), 0.5, 0.005)
    return m.room(0.4, 0.18), -6


def death():
    m = Mix(3.4)
    m.add(click(5), 0.7)
    m.add(sweep(1.8, 105, 29, 0.09, 0.5), 1.1)
    m.add(boom(2.6, 9500, 130, 0.16, 0.55), 1.0)
    # The picture is built from many bursts within the first half second, so the sound is as well.
    for i in range(6):
        at = 0.05 + 0.42 * i / 5 + rng.uniform(-0.02, 0.02)
        m.add(boom(0.9, rng.uniform(2500, 6000), 200, 0.06, 0.16), 0.5 * 0.86 ** i, at, rng.uniform(-0.7, 0.7))
        m.add(sweep(0.5, rng.uniform(90, 150), 40, 0.04, 0.12), 0.35 * 0.86 ** i, at)
    m.add(norm(band(noise(3.2), 25, 160) * np.exp(-t(3.2) / 0.85)), 0.5, 0.05)
    # Pieces of the bot land from about 0.45 to 1.1 seconds after the blast at normal speed.
    for i in range(18):
        at = rng.uniform(0.45, 1.15)
        base = rng.uniform(420, 1900)
        pan = rng.uniform(-0.8, 0.8)
        hit = metal(0.3, [base, base * 1.58, base * 2.41, base * 3.3], rng.uniform(0.03, 0.09), 0.8)
        g = rng.uniform(0.06, 0.16)
        m.add(hit, g, at, pan)
        m.add(hit, g * 0.4, at + rng.uniform(0.07, 0.16), pan)
    return m.room(1.6, 0.3, 3500), -1


if __name__ == "__main__":
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    for make in (gunshot, bullet_hit, bullets_collision, wall_collision, bots_collision, death):
        mix, peak = make()
        mix.save(out / f"{make.__name__}.wav", peak)
        print(make.__name__, f"{len(mix.b) / SR:.2f} s")
