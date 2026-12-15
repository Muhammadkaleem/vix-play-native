#!/usr/bin/env python3
"""VixPlay — images for a Google Ads App campaign.

Google Ads takes up to 20 images per App-campaign ad group in three shapes: landscape 1.91:1
(1200x628), square 1:1 (1200x1200) and portrait 4:5 (1200x1500). This draws one of each from the
same authentic raw screenshots and brand pieces as the store art (generate-assets.py, brand.py):
the app's real UI, the dark brand background, Rubik and the VixPlay logo. Text is kept short and
away from the edges, since Google crops and overlays some placements.

Usage:  python3 scripts/aso/make-ad-images.py [--raw DIR] [--out DIR]
"""
from __future__ import annotations
import argparse, importlib.util, os, sys
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import brand  # noqa: E402  (scripts/aso/brand.py)

_spec = importlib.util.spec_from_file_location(
    "store_assets", os.path.join(os.path.dirname(os.path.abspath(__file__)), "generate-assets.py"))
sa = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(sa)

TAGLINE = "Your shows, in order."
SUBLINE = "Skip intros. Pick up where you stopped."
CHIPS = ("Skip Intro", "Subtitles", "MKV · MP4 · WebM", "Free")
LAVENDER = (0xD9, 0xD3, 0xFF)


def _dark(size):
    canvas = sa.vgradient(size, sa.BG_TOP, sa.BG_BOTTOM).convert("RGBA")
    sa.accent_glow(canvas, size[0] // 2, 0, int(size[0] * 0.5), sa.BRAND_START, alpha=70)
    return canvas


def _chips(canvas, x, y, labels, size=22):
    d = ImageDraw.Draw(canvas)
    f = brand.rubik("regular", size)
    h = size + 20
    for label in labels:
        w = round(d.textlength(label, font=f)) + 2 * (size - 6)
        pill = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        ImageDraw.Draw(pill).rounded_rectangle([x, y, x + w, y + h], h // 2, fill=(255, 255, 255, 30),
                                               outline=(255, 255, 255, 70), width=1)
        canvas.alpha_composite(pill)
        d.text((x + size - 6, y + 9), label, font=f, fill=sa.CONTENT)
        x += w + 12
    return x


def _header(canvas, x, y, icon, logo_px):
    """App icon + the VixPlay logo beside it; returns the y below them."""
    canvas.alpha_composite(sa._app_icon(icon), (x, y))
    mark = brand.logo(logo_px)
    canvas.alpha_composite(mark, (x + icon + 24, y + (icon - mark.height) // 2))
    return y + icon


def _bleed_shot(canvas, shot, x, y, w, radius=44, border=5):
    """A portrait screenshot scaled to width `w`, its top at y, running off the bottom edge."""
    h = round(shot.height * w / shot.width)
    shot = shot.resize((w, h), Image.LANCZOS).convert("RGBA")
    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([x - 8, y + 8, x + w + 8, y + h + 40], radius + 8, fill=(0, 0, 0, 160))
    canvas.alpha_composite(shadow.filter(sa.ImageFilter.GaussianBlur(30)))
    card = sa.hgradient_strip(w + 2 * border, h + 2 * border, sa.BRAND_START, sa.BRAND_END).convert("RGBA")
    card.putalpha(sa.rounded_mask(card.size, radius + border))
    canvas.alpha_composite(card, (x - border, y - border))
    shot.putalpha(sa.rounded_mask((w, h), radius))
    canvas.alpha_composite(shot, (x, y))


def landscape(raw):
    """1200x628: the sample library's aurora scene, logo and tagline on the left, the player
    (Skip intro showing) on the right."""
    W, H = 1200, 628
    bg = sa._scene().resize((W, round(W * 1080 / 1920)), Image.LANCZOS)
    top = max(0, (bg.height - H) // 2)
    canvas = bg.crop((0, top, W, top + H)).resize((W, H)).convert("RGBA")
    shade = Image.new("L", (W, 1))
    for x in range(W):
        shade.putpixel((x, 0), round(235 * max(0.0, 1 - x / (W * 0.62)) ** 1.1))
    canvas.paste(Image.new("RGBA", (W, H), sa.BG_BOTTOM + (255,)), (0, 0), shade.resize((W, H)))
    M = 60
    y = _header(canvas, M, 70, 84, 88) + 44
    d = ImageDraw.Draw(canvas)
    d.text((M, y), TAGLINE, font=brand.rubik("bold", 44), fill=sa.CONTENT)
    y += 64
    for line in sa.wrap(d, SUBLINE, brand.rubik("medium", 26), 420):
        d.text((M, y), line, font=brand.rubik("medium", 26), fill=LAVENDER)
        y += 36
    _chips(canvas, M, y + 34, CHIPS[:2], size=20)
    sa.place_screenshot(canvas, raw["03_skip_intro"], (560, 120, 600, 390), radius=22, border=4)
    return canvas.convert("RGB")


def square(raw):
    """1200x1200: logo, tagline, and the player with Skip intro showing."""
    W = H = 1200
    canvas = _dark((W, H))
    M = 84
    y = _header(canvas, M, 84, 104, 104) + 64
    d = ImageDraw.Draw(canvas)
    d.text((M, y), TAGLINE, font=brand.rubik("bold", 76), fill=sa.CONTENT)
    y += 98
    d.text((M, y), SUBLINE, font=brand.rubik("medium", 38), fill=sa.MUTED)
    y += 82
    _chips(canvas, M, y, CHIPS, size=24)
    sa.place_screenshot(canvas, raw["03_skip_intro"], (60, y + 96, W - 120, H - y - 96 - 70), radius=30, border=5)
    return canvas.convert("RGB")


def portrait(raw):
    """1200x1500: logo and tagline over the Home screen, which runs off the bottom edge."""
    W, H = 1200, 1500
    canvas = _dark((W, H))
    M = 84
    y = _header(canvas, M, 84, 104, 104) + 60
    d = ImageDraw.Draw(canvas)
    d.text((M, y), TAGLINE, font=brand.rubik("bold", 76), fill=sa.CONTENT)
    y += 98
    d.text((M, y), SUBLINE, font=brand.rubik("medium", 38), fill=sa.MUTED)
    y += 104
    _bleed_shot(canvas, raw["01_home"], (W - 760) // 2, y, 760)
    return canvas.convert("RGB")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--raw", default=os.path.join(brand.ROOT, "assets", "store", "raw"))
    ap.add_argument("--out", default=os.path.expanduser("~/Desktop/Others/VixPlay Campaign/google-ads"))
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    raw = {n: Image.open(os.path.join(a.raw, n + ".png")).convert("RGB") for n in ("01_home", "03_skip_intro")}
    for name, fn in (("landscape_1200x628", landscape), ("square_1200x1200", square), ("portrait_1200x1500", portrait)):
        img = fn(raw)
        dst = os.path.join(a.out, f"vixplay_ad_{name}.png")
        img.save(dst, "PNG", optimize=True)
        print(f"  wrote {dst}  {img.size[0]}x{img.size[1]}  {os.path.getsize(dst) // 1024} KB")


if __name__ == "__main__":
    main()
