#!/usr/bin/env python3
"""VixPlay — ASO promotional composition pipeline.

Turns AUTHENTIC app screenshots (--raw) into Google-Play-ready promo screenshots
(1080x1920) + a 1024x500 feature graphic (also Amazon's promotional image), in the app's
brand: Rubik, the indigo->violet tokens and the VixPlay logo (scripts/aso/brand.py). It never
invents UI — the device screenshot is the only app content; we add a dark background, a
headline/subtitle and an accent frame. Landscape (player) captures are stacked upright,
several to an image, so they stay readable in the portrait frame.

Usage:  python3 scripts/aso/generate-assets.py [--raw DIR] [--out DIR]
Missing raw sources are skipped with a warning, so partial runs work.
"""
from __future__ import annotations
import argparse, importlib.util, os, sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import brand  # noqa: E402  (scripts/aso/brand.py)

ROOT = brand.ROOT
APP_ICON = os.path.join(ROOT, "config-vix-play", "player-design-assets", "launcher-icon-v2", "playstore",
                        "ic_launcher-web-512.png")

# Brand tokens (from CLAUDE.md / theme/Color.kt)
BRAND_START = (0x6D, 0x5B, 0xFF)   # indigo
BRAND_END   = (0xB2, 0x4B, 0xFF)   # violet
BG_TOP      = (0x17, 0x15, 0x20)
BG_BOTTOM   = (0x0A, 0x09, 0x0F)
CONTENT     = (0xF2, 0xF3, 0xF5)   # headline
MUTED       = (0xA0, 0xA3, 0xAD)   # subtitle

PHONE = (1080, 1920)
FEATURE = (1024, 500)

# (output name, raw sources, headline, subtitle). Raw captures come from the sample library
# (scripts/aso/make-sample-library.py) on the Amazon debug build (no ads), Dark theme, phone
# portrait for the library screens and landscape for the player.
SCREENS = [
    ("01_home",    ["01_home"],          "Your shows, in order",       "Pick up the next episode in one tap."),
    ("02_show",    ["02_show"],          "Every episode, tracked",     "Seasons, progress and what's next."),
    ("03_player",  ["03_skip_intro", "04_next_episode", "05_options"],
                                         "Made for binge-watching",    "Skip intros. Next episode at the credits."),
    ("04_library", ["06_library"],       "All your videos, organized", "MP4, MKV, WebM and more."),
]


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def vgradient(size, top, bottom):
    w, h = size
    base = Image.new("RGB", (1, h))
    for y in range(h):
        base.putpixel((0, y), lerp(top, bottom, y / max(1, h - 1)))
    return base.resize((w, h))


def hgradient_strip(w, h, c0, c1):
    strip = Image.new("RGB", (w, 1))
    for x in range(w):
        strip.putpixel((x, 0), lerp(c0, c1, x / max(1, w - 1)))
    return strip.resize((w, h))


def accent_glow(canvas, cx, cy, radius, color, alpha=90):
    glow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(glow)
    d.ellipse([cx - radius, cy - radius, cx + radius, cy + radius], fill=color + (alpha,))
    glow = glow.filter(ImageFilter.GaussianBlur(radius // 2))
    canvas.alpha_composite(glow)


def rounded_mask(size, radius):
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size[0] - 1, size[1] - 1], radius, fill=255)
    return m


def wrap(draw, text, fnt, max_w):
    words, lines, cur = text.split(), [], ""
    for w in words:
        t = (cur + " " + w).strip()
        if draw.textlength(t, font=fnt) <= max_w:
            cur = t
        else:
            lines.append(cur); cur = w
    if cur:
        lines.append(cur)
    return lines


def place_screenshot(canvas, shot, box, radius=40, border=4):
    """Fit `shot` inside `box`=(x,y,w,h), rounded + shadow + gradient border, centered."""
    bx, by, bw, bh = box
    sw, sh = shot.size
    scale = min(bw / sw, bh / sh)
    nw, nh = int(sw * scale), int(sh * scale)
    shot = shot.resize((nw, nh), Image.LANCZOS).convert("RGBA")
    x = bx + (bw - nw) // 2
    y = by + (bh - nh) // 2
    # drop shadow
    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle([x - 6, y + 10, x + nw + 6, y + nh + 22], radius + 8, fill=(0, 0, 0, 150))
    canvas.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(26)))
    # gradient border card (slightly larger, behind)
    bcard = hgradient_strip(nw + 2 * border, nh + 2 * border, BRAND_START, BRAND_END).convert("RGBA")
    bcard.putalpha(rounded_mask(bcard.size, radius + border))
    canvas.alpha_composite(bcard, (x - border, y - border))
    # the real screenshot, rounded
    shot.putalpha(rounded_mask((nw, nh), radius))
    canvas.alpha_composite(shot, (x, y))


def build_phone(shots, headline, subtitle):
    canvas = vgradient(PHONE, BG_TOP, BG_BOTTOM).convert("RGBA")
    accent_glow(canvas, PHONE[0] // 2, 120, 520, BRAND_START, alpha=70)
    d = ImageDraw.Draw(canvas)
    M = 72
    maxw = PHONE[0] - 2 * M
    hf = brand.rubik("bold", 74)
    sf = brand.rubik("medium", 38)
    y = 104
    for line in wrap(d, headline, hf, maxw)[:2]:
        d.text((M, y), line, font=hf, fill=CONTENT)
        y += 88
    y += 10
    d.text((M, y), subtitle, font=sf, fill=MUTED)
    y += 64
    canvas.alpha_composite(
        _bar(110, 8), (M, y)
    )
    y += 40
    if len(shots) == 1:
        place_screenshot(canvas, shots[0], (M, y, maxw, PHONE[1] - y - 80))
    else:  # landscape player captures, stacked at nearly full width
        sx, sw, gap = 40, PHONE[0] - 80, 36
        sh = min(round(sw * shots[0].height / shots[0].width), (PHONE[1] - y - 60 - gap * (len(shots) - 1)) // len(shots))
        y += max(0, (PHONE[1] - y - 60 - len(shots) * sh - gap * (len(shots) - 1)) // 2)
        for s in shots:
            place_screenshot(canvas, s, (sx, y, sw, sh), radius=28, border=4)
            y += sh + gap
    return canvas.convert("RGB")


def _bar(w, h):
    bar = hgradient_strip(w, h, BRAND_START, BRAND_END).convert("RGBA")
    bar.putalpha(rounded_mask((w, h), h // 2))
    return bar


def _scene():
    """The aurora night from the sample library (scripts/aso/make-sample-library.py), so the
    graphic uses the same original art as the screenshots."""
    spec = importlib.util.spec_from_file_location("samplelib", os.path.join(os.path.dirname(__file__), "make-sample-library.py"))
    lib = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(lib)
    return lib.north_scene(31, "night", aurora_on=True)


def _app_icon(size):
    icon = Image.open(APP_ICON).convert("RGBA").resize((size, size), Image.LANCZOS)
    icon.putalpha(rounded_mask((size, size), int(size * 0.22)))
    return icon


def build_feature():
    """1024x500: Google Play feature graphic and Amazon promotional image."""
    W, H = FEATURE
    bg = _scene().resize((W, round(W * 1080 / 1920)), Image.LANCZOS)
    top = (bg.height - H) // 2
    canvas = bg.crop((0, top, W, top + H)).convert("RGBA")
    # Darken the left so the logo and text stay readable over the sky.
    shade = Image.new("L", (W, 1))
    for x in range(W):
        shade.putpixel((x, 0), round(240 * max(0.0, 1 - x / (W * 0.74)) ** 1.1))
    canvas.paste(Image.new("RGBA", (W, H), BG_BOTTOM + (255,)), (0, 0), shade.resize((W, H)))
    M = 56
    canvas.alpha_composite(_app_icon(88), (M, 52))
    mark = brand.logo(104)
    canvas.alpha_composite(mark, (M - 4, 162))
    d = ImageDraw.Draw(canvas)
    y = 162 + mark.height + 22
    d.text((M, y), "Your videos. Your shows, in order.", font=brand.rubik("medium", 30), fill=(0xD9, 0xD3, 0xFF))
    y += 62
    cf = brand.rubik("regular", 19)
    x = M
    for label in ("Skip Intro", "Subtitles", "Picture-in-Picture", "Offline"):
        w = round(d.textlength(label, font=cf)) + 28
        pill = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        ImageDraw.Draw(pill).rounded_rectangle([x, y, x + w, y + 36], 18, fill=(255, 255, 255, 30),
                                               outline=(255, 255, 255, 70), width=1)
        canvas.alpha_composite(pill)
        d.text((x + 14, y + 7), label, font=cf, fill=CONTENT)
        x += w + 10
    return canvas.convert("RGB")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--raw", default=os.path.join(ROOT, "assets", "store", "raw"))
    ap.add_argument("--out", default=os.path.join(ROOT, "assets", "store", "final"))
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    made = 0
    for out, srcs, head, sub in SCREENS:
        paths = [os.path.join(a.raw, src + ".png") for src in srcs]
        missing = [p for p in paths if not os.path.exists(p)]
        if missing:
            print(f"  skip {out}: missing {', '.join(os.path.basename(p) for p in missing)}"); continue
        img = build_phone([Image.open(p).convert("RGB") for p in paths], head, sub)
        dst = os.path.join(a.out, out + ".png")
        img.save(dst, "PNG", optimize=True)
        print(f"  wrote final/{out}.png  {img.size[0]}x{img.size[1]}")
        made += 1
    fg = build_feature()
    fg.save(os.path.join(a.out, "feature_graphic_1024x500.png"), "PNG", optimize=True)
    print(f"  wrote feature_graphic_1024x500.png  {fg.size[0]}x{fg.size[1]}")
    print(f"Done: {made}/{len(SCREENS)} screenshots + feature graphic. Out: {a.out}")
    if made < len(SCREENS):
        print("  (run the capture script to produce the remaining raw screenshots)")


if __name__ == "__main__":
    main()
