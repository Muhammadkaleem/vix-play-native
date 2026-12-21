#!/usr/bin/env python3
"""VixPlay — Google Play tablet screenshots (7-inch and 10-inch).

Reads the real tablet captures in assets/store/raw/tablet/ (Pixel Tablet emulator, 2560x1600,
Amazon debug build in Dark theme, made-up sample library) and writes four 2560x1440 landscape
store images to assets/store/play/tablet/.

Layout (common store-screenshot practice): a headline on the left, the real screen in a tablet
frame on the right, one background that runs on from one image to the next, and on some images
an enlarged detail of the screen. Everything is drawn in the app's own fonts and brand colours.

Usage:  python3 scripts/aso/make-tablet-assets.py
Needs numpy and Pillow.
"""
from __future__ import annotations

import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(__file__))
from brand import BRAND_END, BRAND_START, MAGENTA, logo, rubik  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RAW = os.path.join(ROOT, "assets", "store", "raw", "tablet")
OUT = os.path.join(ROOT, "assets", "store", "play", "tablet")

W, H = 2560, 1440
BG_TOP = (0x17, 0x15, 0x24)
BG_BOTTOM = (0x0A, 0x0A, 0x0F)
TEXT = (0xF4, 0xF3, 0xFA)
MUTED = (0xB4, 0xB1, 0xC6)
APP_BG = (0x12, 0x13, 0x16)   # dark theme background, used to blank the status bar

# (raw file, tag, headline, subtitle, detail crop in raw pixels or None)
SLIDES = [
    ("1_player.png", "SKIP INTRO",
     "Skip the intro. Every episode.",
     "VixPlay finds the intro in your episodes, or you mark it once for the whole show.",
     (2230, 1286, 2540, 1396)),
    ("2_home.png", "CONTINUE WATCHING",
     "Pick up right where you left off.",
     "Your place, the next episodes and your shows, all on one screen.",
     None),
    ("3_show.png", "SHOWS IN ORDER",
     "Every episode, tracked.",
     "Seasons in order, what you've watched, and how much is left.",
     (20, 856, 860, 1000)),
    ("4_library.png", "ALL YOUR VIDEOS",
     "MKV, MP4 and HD, all organized.",
     "Folders and thumbnails for every video on your tablet.",
     None),
]


def panorama(n: int) -> Image.Image:
    """One background for all slides, so the set reads as one continuous strip."""
    pw = W * n
    ys = np.linspace(0, 1, H)[:, None, None]
    base = (np.array(BG_TOP) * (1 - ys) + np.array(BG_BOTTOM) * ys)
    img = np.broadcast_to(base, (H, pw, 3)).astype(np.float32).copy()
    yy, xx = np.mgrid[0:H, 0:pw]
    glows = [(1750, 380, 900, BRAND_START, 0.55), (3900, 1150, 1000, BRAND_END, 0.45),
             (6300, 300, 950, MAGENTA, 0.30), (8600, 1100, 1000, BRAND_START, 0.50),
             (200, 1300, 700, BRAND_END, 0.30)]
    for cx, cy, r, col, a in glows:
        d = np.sqrt((xx - cx) ** 2 + ((yy - cy) * 1.2) ** 2) / r
        k = (np.clip(1 - d, 0, 1) ** 2.2 * a)[..., None]
        img = img * (1 - k) + np.array(col, np.float32) * k
    out = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGB").convert("RGBA")
    # A soft brand-coloured wave running through every slide.
    wave = Image.new("L", (pw, H), 0)
    dw = ImageDraw.Draw(wave)
    pts = [(x, 1180 + 130 * np.sin(x / 900.0) + 60 * np.sin(x / 310.0)) for x in range(0, pw + 20, 20)]
    dw.line(pts, fill=255, width=5)
    wave = wave.filter(ImageFilter.GaussianBlur(1.5))
    xs = np.linspace(0, 1, pw)
    stops = [BRAND_START, BRAND_END, MAGENTA, BRAND_START]
    pos = np.linspace(0, 1, len(stops))
    grad = np.stack([np.interp(xs, pos, [s[i] for s in stops]) for i in range(3)], -1)
    color = Image.fromarray(np.broadcast_to(grad[None], (H, pw, 3)).astype(np.uint8), "RGB").convert("RGBA")
    color.putalpha(wave.point(lambda v: int(v * 0.55)))
    out.alpha_composite(color)
    return out


def rounded(img: Image.Image, r: int) -> Image.Image:
    m = Image.new("L", img.size, 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, img.size[0] - 1, img.size[1] - 1), r, fill=255)
    out = img.convert("RGBA")
    out.putalpha(m)
    return out


def shadow(canvas: Image.Image, box, r: int, blur: int, alpha: int, offset=(0, 30)):
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    x0, y0, x1, y1 = box
    ImageDraw.Draw(layer).rounded_rectangle((x0 + offset[0], y0 + offset[1], x1 + offset[0], y1 + offset[1]),
                                            r, fill=(0, 0, 0, alpha))
    canvas.alpha_composite(layer.filter(ImageFilter.GaussianBlur(blur)))


def wrap(draw, text, font, max_w):
    lines, cur = [], ""
    for word in text.split():
        t = (cur + " " + word).strip()
        if draw.textlength(t, font=font) <= max_w:
            cur = t
        else:
            lines.append(cur)
            cur = word
    lines.append(cur)
    return lines


def screen(raw: Image.Image) -> Image.Image:
    shot = raw.convert("RGB").copy()
    # Blank the status bar (emulator icons) on library screens; the player has none.
    top = shot.getpixel((shot.width // 2, 8))
    if sum(top) > 20:
        ImageDraw.Draw(shot).rectangle((0, 0, shot.width, 70), fill=APP_BG)
    return shot


def slide(bg: Image.Image, i: int, raw_name, tag, headline, subtitle, crop) -> Image.Image:
    c = bg.crop((i * W, 0, (i + 1) * W, H))
    d = ImageDraw.Draw(c)
    raw = Image.open(os.path.join(RAW, raw_name))

    # Tablet frame on the right.
    sw = 1500
    sh = round(sw * raw.height / raw.width)
    bez = 26
    fx1 = W - 110
    fx0 = fx1 - sw - 2 * bez
    fy0 = (H - sh - 2 * bez) // 2 + 10
    fy1 = fy0 + sh + 2 * bez
    shadow(c, (fx0, fy0, fx1, fy1), 70, 60, 170)
    d.rounded_rectangle((fx0, fy0, fx1, fy1), 70, fill=(8, 8, 11, 255), outline=(52, 50, 64, 255), width=3)
    shot = rounded(screen(raw).resize((sw, sh), Image.LANCZOS), 44)
    c.alpha_composite(shot, (fx0 + bez, fy0 + bez))
    d.ellipse((fx0 + bez // 2 - 5, (fy0 + fy1) // 2 - 5, fx0 + bez // 2 + 5, (fy0 + fy1) // 2 + 5), fill=(40, 40, 50, 255))

    # Text on the left.
    tx, max_w = 130, fx0 - 130 - 90
    f_tag, f_head, f_sub = rubik("semibold", 34), rubik("bold", 100), rubik("regular", 44)
    head = wrap(d, headline, f_head, max_w)
    sub = wrap(d, subtitle, f_sub, max_w)
    block = 70 + 40 + len(head) * 116 + 34 + len(sub) * 62
    y = (H - block) // 2 - 40
    tw = d.textlength(tag, font=f_tag)
    d.rounded_rectangle((tx, y, tx + tw + 56, y + 70), 35, fill=BRAND_START + (60,), outline=BRAND_END + (200,), width=2)
    d.text((tx + 28, y + 35), tag, font=f_tag, fill=TEXT, anchor="lm")
    y += 70 + 40
    for line in head:
        d.text((tx, y), line, font=f_head, fill=TEXT)
        y += 116
    y += 34
    for line in sub:
        d.text((tx, y), line, font=f_sub, fill=MUTED)
        y += 62
    lg = logo(70)
    c.alpha_composite(lg, (tx, H - 120 - lg.height // 2))

    # Enlarged detail from the screen, overlapping the frame's lower-left corner.
    if crop:
        part = screen(raw).crop(crop)
        scale = 1.45
        part = part.resize((round(part.width * scale), round(part.height * scale)), Image.LANCZOS)
        part = rounded(part, 28)
        px = fx0 - 90 if crop[0] < raw.width / 2 else fx1 - part.width - 60
        px = max(40, min(px, W - part.width - 40))
        py = fy1 - part.height + 40
        shadow(c, (px, py, px + part.width, py + part.height), 28, 40, 200, (0, 20))
        ring = Image.new("RGBA", (part.width + 8, part.height + 8), (0, 0, 0, 0))
        ImageDraw.Draw(ring).rounded_rectangle((0, 0, ring.width - 1, ring.height - 1), 32, outline=BRAND_END + (255,), width=4)
        c.alpha_composite(part, (px, py))
        c.alpha_composite(ring, (px - 4, py - 4))
    return c.convert("RGB")


def main():
    os.makedirs(OUT, exist_ok=True)
    bg = panorama(len(SLIDES))
    for i, s in enumerate(SLIDES):
        img = slide(bg, i, *s)
        name = os.path.join(OUT, f"{i + 1}_{s[0].split('_', 1)[1]}")
        img.save(name, optimize=True)
        print(name, img.size)


if __name__ == "__main__":
    main()
