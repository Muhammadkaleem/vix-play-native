#!/usr/bin/env python3
"""VixPlay — a made-up sample library for store screenshots.

Draws original landscape art in numpy/PIL and encodes it into MP4s (1 fps H.264, a keyframe
every 2 min, + AAC),
so screenshots never show third-party video. Three "shows" with SxxEyy file names (so Series
Mode groups them) and a Nature folder:

  Harbour Lights/   S01E01–E06  — every episode shares a 40 s title theme at 0:50 and the
                                  same closing music in its last 45 s, so the app's own audio
                                  detection finds Skip intro and End credits
  Northbound/       S01E01–E04, S02E01–E02
  The Quiet Orchard/ S01E01–E03
  Nature/           five short clips

Each episode's other audio is a seeded random note sequence (no two episodes alike), so only
the theme and credits match across episodes. Keep the device volume down: it's synth noodling.

Usage:  python3 scripts/aso/make-sample-library.py [OUT_DIR]
        then: adb push OUT_DIR/. /sdcard/Movies/
Needs numpy, Pillow and imageio-ffmpeg (or ffmpeg on PATH).
"""
from __future__ import annotations
import os, shutil, subprocess, sys, tempfile
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
FONT_BOLD = os.path.join(ROOT, "app", "src", "main", "res", "font", "rubik_bold.ttf")
W, H = 1920, 1080
RATE = 16000  # audio sample rate


def ffmpeg_exe() -> str:
    try:
        import imageio_ffmpeg
        return imageio_ffmpeg.get_ffmpeg_exe()
    except Exception:
        exe = shutil.which("ffmpeg")
        if not exe:
            sys.exit("ffmpeg not found (pip install imageio-ffmpeg)")
        return exe


# ───────────────────────────── drawing helpers ─────────────────────────────

def hexc(s: str) -> np.ndarray:
    s = s.lstrip("#")
    return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.float32)


YY, XX = np.mgrid[0:H, 0:W].astype(np.float32)


def vgrad(stops) -> np.ndarray:
    """Vertical gradient; stops = [(0..1, '#rrggbb'), ...]."""
    y = np.linspace(0, 1, H)
    col = np.stack([np.interp(y, [p for p, _ in stops], [hexc(c)[i] for _, c in stops]) for i in range(3)], -1)
    return np.repeat(col[:, None, :], W, axis=1).astype(np.float32)


def blend(canvas, mask, color, alpha=1.0):
    m = (mask * alpha)[..., None]
    col = color if isinstance(color, np.ndarray) and color.ndim == 3 else np.asarray(color, np.float32)
    canvas *= 1 - m
    canvas += col * m


def add_light(canvas, mask, color, strength=1.0):
    canvas += mask[..., None] * np.asarray(color, np.float32) * strength


def radial(cx, cy, r, sx=1.0, sy=1.0):
    d2 = ((XX - cx) / (r * sx)) ** 2 + ((YY - cy) / (r * sy)) ** 2
    return np.exp(-d2)


def blur(mask, radius):
    img = Image.fromarray(np.clip(mask * 255, 0, 255).astype(np.uint8))
    return np.asarray(img.filter(ImageFilter.GaussianBlur(radius)), np.float32) / 255


def ridge(rng, base, amp, octaves=5, sharp=False, freq=1.0):
    """1-D fractal height line across the width (y values, smaller = higher)."""
    x = np.arange(W, dtype=np.float32) / W
    y = np.zeros(W, np.float32)
    a, f = amp, freq
    for i in range(octaves):
        ph = rng.uniform(0, 2 * np.pi)
        if sharp and i == 0:
            # One ridged octave gives peaks; the finer ones stay smooth so peaks don't turn to needles.
            s = np.sin(np.pi * f * x * rng.uniform(1.2, 2.2) + ph)
            y += a * (1 - np.abs(s) * 2)
        else:
            y += a * np.sin(2 * np.pi * f * x * rng.uniform(1.5, 3.0) + ph)
        a *= 0.42 if sharp else 0.5
        f *= 2.1
    return base - y


def below(line, soft=1.2):
    """Coverage mask of everything under a per-column y line (antialiased)."""
    return np.clip((YY - line[None, :]) / soft + 0.5, 0, 1)


class Shapes:
    """Antialiased polygon/ellipse masks drawn at 2×."""

    def __init__(self):
        self.img = Image.new("L", (W * 2, H * 2), 0)
        self.d = ImageDraw.Draw(self.img)

    def poly(self, pts, v=255):
        self.d.polygon([(x * 2, y * 2) for x, y in pts], fill=v)

    def rect(self, x0, y0, x1, y1, v=255):
        self.d.rectangle([x0 * 2, y0 * 2, x1 * 2, y1 * 2], fill=v)

    def ellipse(self, x0, y0, x1, y1, v=255):
        self.d.ellipse([x0 * 2, y0 * 2, x1 * 2, y1 * 2], fill=v)

    def line(self, pts, width, v=255):
        self.d.line([(x * 2, y * 2) for x, y in pts], fill=v, width=round(width * 2))

    def mask(self):
        return np.asarray(self.img.resize((W, H), Image.LANCZOS), np.float32) / 255


def stars(canvas, rng, n=420, top=0.6, horizon=None):
    xs = rng.uniform(0, W, n)
    ys = rng.uniform(0, H * top, n) ** 1.0
    b = rng.uniform(0.25, 1.0, n) ** 2
    m = np.zeros((H, W), np.float32)
    for x, y, v in zip(xs.astype(int), ys.astype(int), b):
        m[y, x] = max(m[y, x], v)
    m = np.maximum(m, blur(m, 1.2) * 2.2)
    if horizon is not None:
        m *= np.clip((horizon - YY) / (H * 0.25), 0, 1)
    add_light(canvas, m, (235, 238, 255), 0.95)


def sun(canvas, x, y, r, core, glow, glow_r):
    add_light(canvas, radial(x, y, glow_r), hexc(glow), 0.55)
    add_light(canvas, radial(x, y, glow_r * 0.35), hexc(glow), 0.45)
    disc = np.clip((r - np.hypot(XX - x, YY - y)) / 1.5 + 0.5, 0, 1)
    blend(canvas, disc, hexc(core))


def mountains(canvas, rng, base, amp, top, bottom, haze=None, haze_amt=0.0, sharp=True, snow=None, octaves=6):
    line = ridge(rng, base, amp, octaves=octaves, sharp=sharp)
    m = below(line)
    t = np.clip((YY - line.min()) / max(1, (base + amp) - line.min()), 0, 1)[..., None]
    col = hexc(top) * (1 - t) + hexc(bottom) * t
    if haze is not None:
        col = col * (1 - haze_amt) + hexc(haze) * haze_amt
    if snow is not None:
        snow_line = line + 40 + ridge(rng, 0, 18, octaves=4)
        s = m * np.clip((snow_line[None, :] - YY) / 2 + 0.5, 0, 1)
        col = col * (1 - s[..., None] * 0.85) + hexc(snow) * (s[..., None] * 0.85)
    blend(canvas, m, col)
    return line


def mist(canvas, y, height, color, strength, rng=None):
    band = np.exp(-((YY - y) / height) ** 2)
    if rng is not None:
        wob = 0.7 + 0.3 * np.sin(XX / rng.uniform(140, 260) + rng.uniform(0, 6))
        band *= wob
    blend(canvas, band, hexc(color), strength)


def water(canvas, horizon, tint, rng, darken=0.62, ripple=6.0, sun_x=None, sun_col=None):
    """Mirror everything above `horizon` into the water below it, with ripples and shimmer."""
    rows = np.arange(horizon, H)
    depth = (rows - horizon).astype(np.float32)
    src = np.clip(horizon - 1 - depth * 0.92, 0, horizon - 1).astype(int)
    refl = canvas[src].copy()
    # horizontal ripple: shift each row
    shift = (np.sin(depth * 0.9 + rng.uniform(0, 6)) * (1 + depth / 90) * ripple / 6).astype(int)
    for i, s in enumerate(shift):
        if s:
            refl[i] = np.roll(refl[i], s, axis=0)
    t = (depth / max(1, H - horizon))[:, None, None]
    tintc = hexc(tint)
    refl = refl * darken * (1 - 0.35 * t) + tintc * (0.25 + 0.35 * t)
    canvas[horizon:] = refl
    # shimmer lines
    sh = np.zeros((H, W), np.float32)
    for _ in range(260):
        y = int(horizon + (rng.uniform(0, 1) ** 1.6) * (H - horizon))
        x = rng.uniform(0, W)
        ln = rng.uniform(30, 220) * (1 + (y - horizon) / 300)
        x0, x1 = int(max(0, x - ln / 2)), int(min(W, x + ln / 2))
        sh[y, x0:x1] = rng.uniform(0.15, 0.5)
    sh = blur(sh, 0.8) * 1.6
    add_light(canvas, sh, (200, 210, 235), 0.22)
    if sun_x is not None:
        col = np.exp(-((XX - sun_x) / 90) ** 2) * (YY > horizon) * np.exp(-(YY - horizon) / 520)
        brk = (np.sin(YY * 1.7 + np.sin(XX / 37) * 3) > -0.1).astype(np.float32)
        add_light(canvas, blur(col * brk, 1.0), hexc(sun_col), 0.9)


def grain_out(canvas, rng) -> Image.Image:
    canvas = canvas + rng.normal(0, 0.9, canvas.shape)
    return Image.fromarray(np.clip(canvas, 0, 255).astype(np.uint8))


# ───────────────────────────── scene pieces ─────────────────────────────

def lighthouse(canvas, x, base_y, height, body, stripe, lamp, beam_dir=-1, beam=True, lit=1.0):
    s = Shapes()
    w0, w1 = height * 0.19, height * 0.13
    s.poly([(x - w0 / 2, base_y), (x + w0 / 2, base_y), (x + w1 / 2, base_y - height), (x - w1 / 2, base_y - height)])
    tower = s.mask()
    blend(canvas, tower, hexc(body))
    st = Shapes()
    for k in (0.22, 0.52):
        y0, y1 = base_y - height * (k + 0.13), base_y - height * k
        ww0 = w0 + (w1 - w0) * (k + 0.13)
        ww1 = w0 + (w1 - w0) * k
        st.poly([(x - ww1 / 2, y1), (x + ww1 / 2, y1), (x + ww0 / 2, y0), (x - ww0 / 2, y0)])
    blend(canvas, st.mask() * tower, hexc(stripe), 0.9)
    top = base_y - height
    g = Shapes()
    g.rect(x - w1 * 0.42, top - height * 0.11, x + w1 * 0.42, top)
    g.poly([(x - w1 * 0.62, top - height * 0.11), (x + w1 * 0.62, top - height * 0.11), (x, top - height * 0.2)])
    g.rect(x - w1 * 0.68, top - 4, x + w1 * 0.68, top + 3)
    blend(canvas, g.mask(), hexc(body) * 0.55)
    lx, ly = x, top - height * 0.06
    add_light(canvas, radial(lx, ly, height * 0.05), hexc(lamp), 1.6 * lit)
    add_light(canvas, radial(lx, ly, height * 0.22), hexc(lamp), 0.55 * lit)
    if beam:
        ang = np.arctan2(YY - ly, (XX - lx) * beam_dir)
        dist = np.hypot(XX - lx, YY - ly)
        cone = np.exp(-((ang + 0.03) / 0.07) ** 2) * np.exp(-dist / 1100) * (dist > 8)
        add_light(canvas, blur(cone, 3), hexc(lamp), 0.55 * lit)


def houses(canvas, rng, x0, x1, ground, body, window, lit_frac=0.45, scale=1.0):
    s = Shapes()
    wins = []
    x = x0
    while x < x1:
        w = rng.uniform(70, 140) * scale
        h = rng.uniform(70, 170) * scale
        roof = rng.uniform(25, 55) * scale
        s.rect(x, ground - h, x + w, ground)
        if rng.uniform() < 0.75:
            s.poly([(x - 4, ground - h), (x + w + 4, ground - h), (x + w / 2, ground - h - roof)])
        else:
            s.rect(x - 2, ground - h - 8 * scale, x + w + 2, ground - h)
        for wy in np.arange(ground - h + 18 * scale, ground - 22 * scale, 34 * scale):
            for wx in np.arange(x + 14 * scale, x + w - 22 * scale, 30 * scale):
                if rng.uniform() < lit_frac:
                    wins.append((wx, wy, 12 * scale, 16 * scale))
        x += w + rng.uniform(2, 16) * scale
    blend(canvas, s.mask(), hexc(body))
    ws = Shapes()
    for wx, wy, ww, wh in wins:
        ws.rect(wx, wy, wx + ww, wy + wh)
    wm = ws.mask()
    blend(canvas, wm, hexc(window))
    add_light(canvas, blur(wm, 9), hexc(window), 1.3)
    return wins


def window_reflections(canvas, rng, wins, horizon, color):
    m = np.zeros((H, W), np.float32)
    for wx, wy, ww, _ in wins:
        if rng.uniform() < 0.7:
            y0 = int(horizon + (horizon - wy) * 0.15)
            y1 = int(min(H - 1, y0 + rng.uniform(40, 120)))
            x = int(wx + ww / 2)
            for y in range(y0, y1, 3):
                xx = int(x + np.sin(y * 0.8) * 4)
                if 0 <= xx < W - 4:
                    m[y, xx - 2:xx + 3] = rng.uniform(0.3, 0.8)
    add_light(canvas, blur(m, 1.5), hexc(color), 0.9)


def boats(canvas, rng, horizon, color, light, n=4, xs=None, big=False):
    s = Shapes()
    lights = []
    xs = xs if xs is not None else rng.uniform(120, W - 400, n)
    for x in xs:
        y = horizon + rng.uniform(40, 220)
        k = 0.6 + (y - horizon) / 300
        L = rng.uniform(90, 150) * k * (1.8 if big else 1)
        h = L * 0.16
        s.poly([(x, y - h), (x + L, y - h), (x + L * 0.85, y), (x + L * 0.12, y)])
        s.rect(x + L * 0.3, y - h - L * 0.12, x + L * 0.6, y - h)
        mast = x + L * 0.45
        s.line([(mast, y - h), (mast, y - h - L * 0.9)], max(2, L * 0.02))
        s.poly([(mast + 2, y - h - L * 0.85), (mast + 2, y - h - L * 0.12), (mast + L * 0.38, y - h - L * 0.14)], 200)
        lights.append((mast, y - h - L * 0.9))
    m = s.mask()
    blend(canvas, m, hexc(color))
    for lx, ly in lights:
        add_light(canvas, radial(lx, ly, 5), hexc(light), 1.2)
        add_light(canvas, radial(lx, ly, 22), hexc(light), 0.35)


def ferry(canvas, rng, horizon, x, body, window):
    s = Shapes()
    L, y = 620, horizon + 22
    s.poly([(x, y - 46), (x + L, y - 46), (x + L - 40, y), (x + 30, y)])
    s.rect(x + 90, y - 92, x + L - 120, y - 46)
    s.rect(x + 200, y - 124, x + L - 260, y - 92)
    s.rect(x + 330, y - 160, x + 360, y - 124)
    blend(canvas, s.mask(), hexc(body))
    ws = Shapes()
    for wx in np.arange(x + 106, x + L - 140, 22):
        ws.rect(wx, y - 80, wx + 12, y - 66)
    for wx in np.arange(x + 50, x + L - 60, 26):
        if rng.uniform() < 0.8:
            ws.rect(wx, y - 36, wx + 10, y - 26)
    wm = ws.mask()
    blend(canvas, wm, hexc(window))
    add_light(canvas, blur(wm, 7), hexc(window), 1.4)
    add_light(canvas, radial(x + 345, y - 166, 9), hexc("#ff5a4a"), 1.2)


def pines(canvas, rng, line_fn, x0, x1, color, size=(40, 120), density=1.0, haze=None, haze_amt=0.0):
    s = Shapes()
    x = x0
    while x < x1:
        hgt = rng.uniform(*size)
        wid = hgt * rng.uniform(0.32, 0.42)
        gy = line_fn(x)
        for k in range(4):
            ty = gy - hgt * (0.25 + k * 0.22)
            ww = wid * (1 - k * 0.2)
            s.poly([(x - ww / 2, ty + hgt * 0.32), (x + ww / 2, ty + hgt * 0.32), (x, ty - hgt * 0.12)])
        s.rect(x - wid * 0.05, gy - hgt * 0.25, x + wid * 0.05, gy + 4)
        x += wid * rng.uniform(0.35, 0.9) / density
    col = hexc(color)
    if haze is not None:
        col = col * (1 - haze_amt) + hexc(haze) * haze_amt
    blend(canvas, s.mask(), col)


def aurora(canvas, rng, colors, base=380, n=3):
    acc = np.zeros((H, W, 3), np.float32)
    for i in range(n):
        c = hexc(colors[i % len(colors)])
        x = np.arange(W, dtype=np.float32)
        center = base - i * 50 + 70 * np.sin(x / rng.uniform(260, 420) + rng.uniform(0, 6)) + 30 * np.sin(x / 97 + i)
        height = 170 + 90 * np.sin(x / rng.uniform(300, 500) + rng.uniform(0, 6))
        d = (center[None, :] - YY)
        m = np.where(d > 0, np.exp(-d / height[None, :]), np.exp(-(d / 14) ** 2))
        stri = 0.55 + 0.45 * np.sin(x / rng.uniform(5, 9) + np.sin(x / 61) * 4) ** 2
        m = m * stri[None, :] * np.clip(0.4 + 0.6 * np.sin(x / rng.uniform(500, 800) + rng.uniform(0, 6)), 0.1, 1)[None, :]
        acc += blur(m * 0.9, 6)[..., None] * c
    canvas += acc * 0.62


def orchard_trees(canvas, rng, hill, x0, x1, row_y_off, size, canopy, trunk, light_side=None, light=None):
    s = Shapes()
    hi = Shapes()
    x = x0
    while x < x1:
        gy = hill(x) + row_y_off
        r = size * rng.uniform(0.85, 1.15)
        s.rect(x - r * 0.08, gy - r * 1.1, x + r * 0.08, gy)
        s.ellipse(x - r, gy - r * 2.3, x + r, gy - r * 0.7)
        s.ellipse(x - r * 0.7, gy - r * 2.7, x + r * 0.8, gy - r * 1.3)
        if light_side is not None:
            o = r * 0.35 * light_side
            hi.ellipse(x - r * 0.6 + o, gy - r * 2.5, x + r * 0.7 + o, gy - r * 1.2)
        x += size * rng.uniform(2.6, 3.4)
    m = s.mask()
    blend(canvas, m, hexc(canopy))
    if light is not None:
        blend(canvas, hi.mask() * m, hexc(light), 0.35)


def farmhouse(canvas, x, ground, body, roof, window):
    s = Shapes()
    s.rect(x, ground - 120, x + 210, ground)
    r = Shapes()
    r.poly([(x - 14, ground - 118), (x + 224, ground - 118), (x + 105, ground - 200)])
    r.rect(x + 150, ground - 205, x + 172, ground - 150)
    blend(canvas, s.mask(), hexc(body))
    blend(canvas, r.mask(), hexc(roof))
    w = Shapes()
    w.rect(x + 30, ground - 92, x + 62, ground - 56)
    w.rect(x + 140, ground - 92, x + 172, ground - 56)
    w.rect(x + 92, ground - 70, x + 118, ground)
    wm = w.mask()
    blend(canvas, wm, hexc(window))
    add_light(canvas, blur(wm, 10), hexc(window), 1.1)


def train(canvas, rng, y, x0, cars, body, window):
    s = Shapes()
    ws = Shapes()
    x = x0
    for i in range(cars):
        L = 150 if i else 120
        s.rect(x, y - 44, x + L, y)
        if i == 0:
            s.poly([(x - 30, y), (x, y - 44), (x, y)])
        for wx in np.arange(x + 14, x + L - 16, 22):
            ws.rect(wx, y - 34, wx + 12, y - 22)
        x += L + 8
    s.rect(x0 - 40, y + 2, x + 40, y + 6)
    blend(canvas, s.mask(), hexc(body))
    wm = ws.mask()
    blend(canvas, wm, hexc(window))
    add_light(canvas, blur(wm, 6), hexc(window), 1.2)
    add_light(canvas, radial(x0 - 30, y - 20, 14), hexc("#fff3c4"), 1.4)
    beam = np.exp(-((YY - (y - 18)) / 30) ** 2) * np.clip((x0 - 30 - XX) / 600, 0, 1) * np.exp(-np.clip(x0 - XX, 0, None) / 700)
    add_light(canvas, beam, hexc("#fff3c4"), 0.5)


def dunes(canvas, rng, specs):
    for base, amp, lit, shade in specs:
        line = ridge(rng, base, amp, octaves=3, sharp=False, freq=0.6)
        m = below(line)
        slope = np.gradient(line)
        side = np.clip(0.5 + slope * 0.08, 0, 1)[None, :]
        t = np.clip((YY - line[None, :]) / 260, 0, 1)
        col = (hexc(lit) * side[..., None] + hexc(shade) * (1 - side[..., None])) * (1 - 0.35 * t[..., None])
        blend(canvas, m, col)


# ───────────────────────────── scenes ─────────────────────────────

PALETTES = {
    "dusk":   dict(sky=[(0, "#1c1d4a"), (0.45, "#6b3f78"), (0.62, "#f0866a"), (0.66, "#ffc38a")], sun=("#fff0c8", "#ff9a5c"), land="#1a1426", lamp="#ffd27a", water="#2a1f3c"),
    "night":  dict(sky=[(0, "#05081a"), (0.5, "#102044"), (0.66, "#27467a")], sun=("#eef2ff", "#7d9cff"), land="#070a16", lamp="#ffd98a", water="#0b1430"),
    "fog":    dict(sky=[(0, "#3a4656"), (0.5, "#6d8090"), (0.66, "#9fb0b8")], sun=("#f2f4f2", "#c9d4d6"), land="#2b343d", lamp="#ffe6a8", water="#4a5a66"),
    "dawn":   dict(sky=[(0, "#2a3570"), (0.4, "#7a6aa8"), (0.6, "#f4a8a0"), (0.66, "#ffd9b8")], sun=("#fff6e8", "#ffb39a"), land="#2a2440", lamp="#ffe3a0", water="#3b3560"),
    "golden": dict(sky=[(0, "#2e5a9c"), (0.45, "#8fb0d8"), (0.62, "#ffd49a"), (0.66, "#ffe6b0")], sun=("#fffbe8", "#ffc46a"), land="#3a2e2a", lamp="#ffe3a0", water="#35506e"),
    "storm":  dict(sky=[(0, "#1b232c"), (0.45, "#3b4a58"), (0.66, "#6a7c86")], sun=("#dfe6ea", "#93a6b0"), land="#151b22", lamp="#ffd27a", water="#26323c"),
}


def harbour_scene(seed, pal, ferry_on=False, fog=False, beam=True) -> Image.Image:
    rng = np.random.default_rng(seed)
    p = PALETTES[pal]
    hz = 690
    c = vgrad(p["sky"] + [(1.0, p["sky"][-1][1])])
    if pal in ("night", "storm"):
        stars(c, rng, 380 if pal == "night" else 120, horizon=hz)
    sx, sy = rng.uniform(560, 900), rng.uniform(380, 520) if pal != "night" else rng.uniform(170, 260)
    sun(c, sx, sy, 34 if pal == "night" else 46, *p["sun"], 360 if pal != "night" else 240)
    mountains(c, rng, hz - 40, 70, p["land"], p["land"], haze=p["sky"][-1][1], haze_amt=0.55, sharp=False, octaves=4)
    mountains(c, rng, hz - 8, 30, p["land"], p["land"], haze=p["sky"][-1][1], haze_amt=0.25, sharp=False, octaves=4)
    wins = houses(c, rng, -20, 720, hz + 2, p["land"], p["lamp"], lit_frac=0.5 if pal in ("night", "dusk", "storm", "fog") else 0.15, scale=0.85)
    water(c, hz, p["water"], rng, sun_x=sx, sun_col=p["sun"][1])
    window_reflections(c, rng, wins, hz, p["lamp"])
    # rocky headland + lighthouse on the right
    xs = np.arange(W, dtype=np.float32)
    head = ridge(rng, hz + 40, 18, octaves=4, sharp=False) - np.clip((xs - 1290) / 3, 0, 150)
    head = np.where(xs < 1290, head + np.clip(1290 - xs, 0, None) ** 1.35 * 0.35, head)  # slopes down into the water
    blend(c, below(head.astype(np.float32)), hexc(p["land"]) * 0.8)
    lighthouse(c, 1640, float(head[1640]) + 10, 360, "#dfe0e6" if pal not in ("night", "storm") else "#8a8ea4", "#a8404a", p["lamp"], beam=beam,
               lit=1.0 if pal in ("night", "dusk", "storm", "fog") else 0.5)
    if ferry_on:
        ferry(c, rng, hz, 760, p["land"], p["lamp"])
    boats(c, rng, hz, p["land"], p["lamp"], n=4, xs=rng.uniform(80, 1100, 4))
    if fog:
        mist(c, hz - 20, 120, p["sky"][-1][1], 0.55, rng)
        mist(c, hz + 120, 90, p["sky"][-1][1], 0.35, rng)
    add_light(c, radial(W / 2, H / 2, 1300) - 1, (40, 40, 60), 0.6)  # vignette
    return grain_out(c, rng)


def north_scene(seed, pal, aurora_on=False, train_on=False) -> Image.Image:
    rng = np.random.default_rng(seed)
    night = pal == "night"
    p = PALETTES[pal]
    c = vgrad(p["sky"] + [(1.0, p["sky"][-1][1])])
    if night:
        stars(c, rng, 520, top=0.7)
    if aurora_on:
        aurora(c, rng, ["#3dffa8", "#5ad8ff", "#b24bff"], base=420)
    if not night:
        sun(c, rng.uniform(1100, 1500), rng.uniform(300, 420), 40, *p["sun"], 320)
    snow = "#dfe8f4" if not night else "#8ea4c8"
    l1 = mountains(c, rng, 560, 220, "#4a5a7e" if not night else "#1c2846", "#2c3a5a" if not night else "#101a30",
                   haze=p["sky"][-1][1], haze_amt=0.45, snow=snow)
    l2 = mountains(c, rng, 700, 160, "#2c3650" if not night else "#0d1426", "#1b2238" if not night else "#080d1a",
                   haze=p["sky"][-1][1], haze_amt=0.2, snow=snow)
    track = 820
    if train_on:
        flat = np.full(W, track + 6, np.float32)
        blend(c, below(flat), hexc("#151a2a") if night else hexc("#2a3042"))
        train(c, rng, track, 520, 6, "#0a0d16" if night else "#1a1f2c", "#ffd98a")
    else:
        flat = ridge(rng, track + 10, 14, octaves=3, sharp=False)
        blend(c, below(flat), hexc("#151a2a") if night else hexc("#2a3042"))
    fg = ridge(rng, 930, 40, octaves=4, sharp=False)
    pines(c, rng, lambda x: fg[int(np.clip(x, 0, W - 1))] + 6, -40, W + 40, "#05070d" if night else "#14192a", size=(90, 220), density=1.2)
    blend(c, below(fg), hexc("#05070d") if night else hexc("#14192a"))
    mist(c, 760, 60, p["sky"][-1][1], 0.25 if not night else 0.12, rng)
    add_light(c, radial(W / 2, H / 2, 1300) - 1, (40, 40, 60), 0.6)
    return grain_out(c, rng)


def orchard_scene(seed, pal, moon=False, rain=False) -> Image.Image:
    rng = np.random.default_rng(seed)
    p = PALETTES[pal]
    c = vgrad(p["sky"] + [(1.0, p["sky"][-1][1])])
    if moon:
        stars(c, rng, 300, top=0.55)
        sun(c, 1450, 230, 52, "#fff4d8", "#ffcf7a", 300)
    elif pal != "storm":
        sun(c, rng.uniform(1200, 1550), rng.uniform(430, 520), 52, *p["sun"], 420)
    far = mountains(c, rng, 620, 50, "#4d5a6e", "#4d5a6e", haze=p["sky"][-1][1], haze_amt=0.55, sharp=False, octaves=3)
    h1 = ridge(rng, 700, 45, octaves=3, sharp=False, freq=0.5)
    green_a = "#5a7a3c" if not moon else "#1f2e2a"
    green_b = "#3b5a2a" if not moon else "#141f1c"
    blend(c, below(h1), hexc(green_a))
    orchard_trees(c, rng, lambda x: h1[int(np.clip(x, 0, W - 1))], -20, W, 4, 26, "#3e6a30" if not moon else "#12201a", "#2a1c14",
                  light_side=1, light="#c9e08a" if not moon else "#3a5a4a")
    if not rain:
        farmhouse(c, 1180, int(h1[1290]) + 6, "#e7dccb" if not moon else "#5b5560", "#8a3a2c" if not moon else "#2e2430", "#ffd27a")
    h2 = ridge(rng, 860, 50, octaves=3, sharp=False, freq=0.45)
    blend(c, below(h2), hexc(green_b))
    orchard_trees(c, rng, lambda x: h2[int(np.clip(x, 0, W - 1))], -40, W + 40, 8, 46, "#355e28" if not moon else "#0f1a15", "#24180f",
                  light_side=1, light="#d8eb90" if not moon else "#2e4a3e")
    h3 = ridge(rng, 1010, 30, octaves=3, sharp=False, freq=0.4)
    blend(c, below(h3), hexc("#2c4620") if not moon else hexc("#0b1310"))
    if rain:
        r = np.zeros((H, W), np.float32)
        for _ in range(2600):
            x, y = rng.uniform(0, W), rng.uniform(0, H)
            ln = rng.uniform(20, 50)
            for k in range(int(ln)):
                yy, xx = int(y + k), int(x - k * 0.25)
                if 0 <= yy < H and 0 <= xx < W:
                    r[yy, xx] = 0.5
        add_light(c, blur(r, 0.7), (190, 200, 215), 0.4)
        mist(c, 680, 140, p["sky"][-1][1], 0.35, rng)
    add_light(c, radial(W / 2, H / 2, 1300) - 1, (40, 40, 60), 0.6)
    return grain_out(c, rng)


def nature_scene(kind, seed) -> Image.Image:
    rng = np.random.default_rng(seed)
    if kind == "desert":
        c = vgrad([(0, "#2b2a6a"), (0.4, "#c0607a"), (0.6, "#ffb070"), (1, "#ffcf90")])
        sun(c, 1300, 520, 70, "#fff2d0", "#ff9a50", 520)
        dunes(c, rng, [(640, 50, "#d08a5a", "#7a3e44"), (760, 70, "#e3a066", "#8a4440"), (900, 60, "#f0b070", "#93463c")])
    elif kind == "lake":
        c = vgrad([(0, "#1e4c8c"), (0.45, "#7fb0dc"), (0.6, "#e6eef0"), (1, "#e6eef0")])
        hz = 650
        mountains(c, rng, 470, 200, "#6a7ea0", "#3c4a66", haze="#c9d8e4", haze_amt=0.35, snow="#f4f8fb")
        sl = ridge(rng, hz - 4, 10, octaves=3, sharp=False)
        pines(c, rng, lambda x: sl[int(np.clip(x, 0, W - 1))], -20, W + 20, "#1d3328", size=(40, 110), density=1.6)
        blend(c, below(sl), hexc("#1d3328"))
        water(c, hz, "#2a4a66", rng, darken=0.8, ripple=3)
    elif kind == "cliffs":
        c = vgrad([(0, "#3b74b8"), (0.5, "#a6cde6"), (0.62, "#f2e6c8"), (1, "#f2e6c8")])
        hz = 600
        sun(c, 600, 300, 44, "#fffbe8", "#ffe2a0", 300)
        water(c, hz, "#1f5a78", rng, darken=0.55, ripple=8, sun_x=600, sun_col="#fff2c0")
        # Cliff on the left: a rough top edge falling to the sea, and a jagged face down to the water.
        top = (340 + np.arange(W) * 0.12 + ridge(rng, 0, 26, octaves=5)).astype(np.float32)
        rows = np.arange(H, dtype=np.float32)
        face = 860 + (rows - 340) * 0.32 + 26 * np.sin(rows / 23) + 14 * np.sin(rows / 7.3)
        m = below(top) * np.clip((face[:, None] - XX) / 1.5 + 0.5, 0, 1)
        t = np.clip((YY - 340) / 700, 0, 1)[..., None]
        shade = np.clip((face[:, None] - XX) / 260, 0, 1)[..., None]  # the face side is in shadow
        col = (hexc("#c9a882") * (1 - t) + hexc("#6a4e3a") * t) * (0.55 + 0.45 * shade)
        blend(c, m, col)
        y0 = hz + 150
        fx = face[y0]
        foam = np.exp(-((XX - fx - 30) / 70) ** 2) * np.exp(-((YY - y0 - 8 * np.sin(XX / 25)) / 16) ** 2)
        add_light(c, blur(foam, 4), (255, 255, 255), 0.55)
    elif kind == "aurora":
        c = vgrad([(0, "#03060f"), (0.6, "#0c1a33"), (1, "#16294a")])
        stars(c, rng, 600, top=0.75)
        aurora(c, rng, ["#3dffa8", "#7a5cff", "#4ad6ff"], base=470, n=4)
        line = mountains(c, rng, 820, 120, "#0b1222", "#05080f", snow="#3a4a6a")
        water(c, 870, "#0a1428", rng, darken=0.7, ripple=3)
    else:  # forest
        c = vgrad([(0, "#9fb6c0"), (0.5, "#d6e2dc"), (1, "#e9efe6")])
        for i, (base, col, amt) in enumerate([(560, "#6f8a86", 0.7), (680, "#4b6660", 0.5), (800, "#2f4840", 0.3), (940, "#16261f", 0.0)]):
            ln = ridge(rng, base, 40, octaves=4, sharp=False)
            pines(c, rng, lambda x, ln=ln: ln[int(np.clip(x, 0, W - 1))] + 8, -40, W + 40, col, size=(80 + i * 40, 160 + i * 60),
                  density=1.4, haze="#d6e2dc", haze_amt=amt)
            blend(c, below(ln), hexc(col) * (1 - amt) + hexc("#d6e2dc") * amt)
            mist(c, base - 20, 50, "#e6ece6", 0.45, rng)
    add_light(c, radial(W / 2, H / 2, 1300) - 1, (40, 40, 60), 0.5)
    return grain_out(c, rng)


def title_card(bg: Image.Image, title: str, dim=0.45) -> Image.Image:
    img = Image.blend(bg, Image.new("RGB", bg.size, (6, 7, 12)), dim)
    d = ImageDraw.Draw(img)
    font = ImageFont.truetype(FONT_BOLD, 112)
    spaced = " ".join(title.upper())
    l, t, r, b = d.textbbox((0, 0), spaced, font=font)
    x, y = (W - (r - l)) / 2 - l, (H - (b - t)) / 2 - t
    glow = Image.new("L", bg.size, 0)
    ImageDraw.Draw(glow).text((x, y), spaced, font=font, fill=255)
    img.paste(Image.new("RGB", bg.size, (255, 220, 160)), (0, 0), glow.filter(ImageFilter.GaussianBlur(18)).point(lambda v: v * 0.55))
    d.text((x, y), spaced, font=font, fill=(246, 244, 240))
    d.line([(W / 2 - 160, y + (b - t) + 70), (W / 2 + 160, y + (b - t) + 70)], fill=(246, 244, 240), width=3)
    return img


def credits_card(bg: Image.Image, title: str) -> Image.Image:
    img = Image.blend(bg, Image.new("RGB", bg.size, (4, 5, 8)), 0.82)
    d = ImageDraw.Draw(img)
    font = ImageFont.truetype(FONT_BOLD, 56)
    spaced = " ".join(title.upper())
    l, t, r, b = d.textbbox((0, 0), spaced, font=font)
    d.text(((W - (r - l)) / 2 - l, (H - (b - t)) / 2 - t), spaced, font=font, fill=(220, 220, 228))
    return img


# ───────────────────────────── audio ─────────────────────────────

SCALE = np.array([330, 392, 440, 523.25, 587.33, 659.25, 784, 880, 1046.5, 1174.7, 1318.5, 1568])


def notes(seconds, seed, amp=0.18, chords=False):
    rng = np.random.default_rng(seed)
    n = int(seconds * RATE)
    out = np.zeros(n, np.float32)
    t = 0
    while t < n:
        ln = int(rng.uniform(0.18, 0.55) * RATE)
        k = min(ln, n - t)
        tt = np.arange(k) / RATE
        env = np.minimum(1, tt / 0.012) * np.exp(-tt / (ln / RATE * 0.55))
        freqs = [rng.choice(SCALE)]
        if chords:
            freqs.append(freqs[0] * rng.choice([1.25, 1.335, 1.5]))
        sig = sum(np.sin(2 * np.pi * f * tt) + 0.35 * np.sin(4 * np.pi * f * tt) for f in freqs) / len(freqs)
        out[t:t + k] += (amp * env * sig).astype(np.float32)
        t += ln
    out += np.random.default_rng(seed + 7).normal(0, 0.004, n).astype(np.float32)
    return out


THEME = notes(40, 9001, amp=0.22, chords=True)
CREDITS = notes(45, 9002, amp=0.2, chords=True)


# ───────────────────────────── encoding ─────────────────────────────

def encode(out_path, scenes, audio, tmp):
    """scenes: [(PIL image, seconds)]; audio: float32 mono at RATE, same total length."""
    listing = os.path.join(tmp, "list.txt")
    with open(listing, "w") as f:
        for i, (img, secs) in enumerate(scenes):
            p = os.path.join(tmp, f"s{i}.png")
            img.save(p)
            f.write(f"file '{p}'\nduration {secs:.3f}\n")
        f.write(f"file '{os.path.join(tmp, f's{len(scenes) - 1}.png')}'\n")
    total = sum(s for _, s in scenes)
    pcm = (np.clip(audio[: int(total * RATE)], -1, 1) * 32767).astype("<i2").tobytes()
    cmd = [ffmpeg_exe(), "-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", listing,
           "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "pipe:0",
           "-map", "0:v", "-map", "1:a", "-vf", "fps=1,format=yuv420p",
           "-c:v", "libx264", "-preset", "veryfast", "-tune", "stillimage", "-crf", "23", "-g", "120",
           "-c:a", "aac", "-b:a", "40k", "-t", f"{total:.3f}", "-movflags", "+faststart", out_path]
    subprocess.run(cmd, input=pcm, check=True)


def episode(out_dir, show, code, title, minutes, scenes3, seed, shared=False, tmp=None):
    total = minutes * 60
    a, b, c3 = scenes3
    if shared:
        cold, intro, cred = 50, 40, 45
        audio = np.concatenate([notes(cold, seed), THEME, notes(total - cold - intro - cred, seed + 1), CREDITS])
        parts = [(a, cold), (title_card(a, show), intro), (a, total * 0.4 - cold - intro), (b, total * 0.35),
                 (c3, total * 0.25 - cred), (credits_card(c3, show), cred)]
    else:
        audio = notes(total, seed, amp=0.12)
        parts = [(a, total * 0.4), (b, total * 0.35), (c3, total * 0.25)]
    path = os.path.join(out_dir, f"{show} - {code} - {title}.mp4")
    encode(path, parts, audio, tmp)
    print("  ", os.path.relpath(path, os.path.dirname(out_dir)))


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "build", "sample-library")
    tmp = tempfile.mkdtemp(prefix="vixplay-sample-")
    try:
        d = os.path.join(out, "Harbour Lights"); os.makedirs(d, exist_ok=True)
        hl = [("S01E01", "The Keeper's Lamp", 26, [("dusk", {}), ("dusk", dict(beam=False)), ("night", {})]),
              ("S01E02", "Low Tide", 24, [("golden", dict(beam=False)), ("dusk", {}), ("night", {})]),
              ("S01E03", "Fog Warning", 25, [("fog", dict(fog=True)), ("storm", {}), ("night", {})]),
              ("S01E04", "The Night Ferry", 27, [("night", dict(ferry_on=True)), ("night", {}), ("dawn", {})]),
              ("S01E05", "Salt and Iron", 24, [("storm", {}), ("fog", dict(fog=True)), ("dusk", {})]),
              ("S01E06", "Last Light", 28, [("dawn", {}), ("golden", dict(beam=False)), ("dusk", {})])]
        for i, (code, title, mins, sc) in enumerate(hl):
            imgs = [harbour_scene(100 + i * 10 + k, pal, **kw) for k, (pal, kw) in enumerate(sc)]
            episode(d, "Harbour Lights", code, title, mins, imgs, 1000 + i * 7, shared=True, tmp=tmp)

        d = os.path.join(out, "Northbound"); os.makedirs(d, exist_ok=True)
        nb = [("S01E01", "Departure", 22, [("golden", dict(train_on=True)), ("dawn", {}), ("night", dict(aurora_on=True))]),
              ("S01E02", "Frozen Pass", 23, [("dawn", {}), ("night", dict(train_on=True)), ("golden", {})]),
              ("S01E03", "The Signal House", 21, [("night", dict(aurora_on=True)), ("golden", dict(train_on=True)), ("dawn", {})]),
              ("S01E04", "Aurora Line", 24, [("night", dict(aurora_on=True, train_on=True)), ("dawn", {}), ("golden", {})]),
              ("S02E01", "Thaw", 22, [("golden", {}), ("night", dict(aurora_on=True)), ("dawn", dict(train_on=True))]),
              ("S02E02", "Crossing", 23, [("dawn", dict(train_on=True)), ("golden", {}), ("night", dict(aurora_on=True))])]
        for i, (code, title, mins, sc) in enumerate(nb):
            imgs = [north_scene(300 + i * 10 + k, pal, **kw) for k, (pal, kw) in enumerate(sc)]
            episode(d, "Northbound", code, title, mins, imgs, 3000 + i * 7, tmp=tmp)

        d = os.path.join(out, "The Quiet Orchard"); os.makedirs(d, exist_ok=True)
        qo = [("S01E01", "First Bloom", 28, [("golden", {}), ("dawn", {}), ("dusk", {})]),
              ("S01E02", "Harvest Moon", 27, [("night", dict(moon=True)), ("golden", {}), ("dusk", {})]),
              ("S01E03", "Rain on the Hill", 29, [("storm", dict(rain=True)), ("fog", {}), ("golden", {})])]
        for i, (code, title, mins, sc) in enumerate(qo):
            imgs = [orchard_scene(500 + i * 10 + k, pal, **kw) for k, (pal, kw) in enumerate(sc)]
            episode(d, "The Quiet Orchard", code, title, mins, imgs, 5000 + i * 7, tmp=tmp)

        d = os.path.join(out, "Nature"); os.makedirs(d, exist_ok=True)
        for i, (name, kind, mins) in enumerate([("Desert Dunes at Dusk", "desert", 4), ("Mirror Lake", "lake", 6),
                                                ("Coastal Cliffs", "cliffs", 3), ("Northern Lights", "aurora", 5),
                                                ("Misty Pine Forest", "forest", 4)]):
            img = nature_scene(kind, 700 + i)
            path = os.path.join(d, f"{name}.mp4")
            encode(path, [(img, mins * 60)], notes(mins * 60, 7000 + i, amp=0.1), tmp)
            print("  ", os.path.relpath(path, out))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "--preview":
        # Render one frame of each scene kind to check the art without encoding anything.
        out = sys.argv[2] if len(sys.argv) > 2 else "."
        os.makedirs(out, exist_ok=True)
        for name, img in [("harbour_dusk", harbour_scene(100, "dusk")), ("harbour_night_ferry", harbour_scene(130, "night", ferry_on=True)),
                          ("harbour_fog", harbour_scene(120, "fog", fog=True)), ("north_aurora_train", north_scene(330, "night", aurora_on=True, train_on=True)),
                          ("north_golden", north_scene(300, "golden", train_on=True)), ("orchard_golden", orchard_scene(500, "golden")),
                          ("orchard_moon", orchard_scene(510, "night", moon=True)), ("desert", nature_scene("desert", 700)),
                          ("lake", nature_scene("lake", 701)), ("cliffs", nature_scene("cliffs", 702)),
                          ("aurora", nature_scene("aurora", 703)), ("forest", nature_scene("forest", 704)),
                          ("title", title_card(harbour_scene(100, "dusk"), "Harbour Lights"))]:
            img.save(os.path.join(out, name + ".png"))
            print(name)
    else:
        main()
