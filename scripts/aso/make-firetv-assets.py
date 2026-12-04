#!/usr/bin/env python3
"""VixPlay — Amazon Fire TV listing assets.

Draws the two Fire TV images the Amazon listing requires, from the launcher-icon-v2 Orbit
source (config-vix-play/player-design-assets/launcher-icon-v2/source/orbit-square.svg),
redrawn here in PIL so no SVG renderer is needed:

  firetv_icon_1280x720.png        App icon: Orbit mark + the VixPlay logo (Kaushan Script in
                                  the brand gradient, as the app draws it; scripts/aso/brand.py)
  firetv_background_1920x1080.png Background: brand glow + a faint Orbit ring, no text

Both are RGB (Amazon rejects transparency for Fire TV assets).

With --tv-banner it instead writes the app's Android TV launcher banner (the same lockup,
320x180) to app/src/main/res/drawable-xhdpi/tv_banner.png.

Usage:  python3 scripts/aso/make-firetv-assets.py [OUT_DIR]
        (default OUT_DIR: config-vix-play/player-design-assets/store/amazon)
        python3 scripts/aso/make-firetv-assets.py --tv-banner
"""
from __future__ import annotations
import math, os, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import brand  # noqa: E402  (scripts/aso/brand.py)

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
DEFAULT_OUT = os.path.join(ROOT, "config-vix-play", "player-design-assets", "store", "amazon")
TV_BANNER = os.path.join(ROOT, "app", "src", "main", "res", "drawable-xhdpi", "tv_banner.png")

# Tokens from the Orbit SVG / ui/theme/Color.kt
BG_A = (0x16, 0x17, 0x1F)
BG_B = (0x0E, 0x0F, 0x14)
INDIGO = (0x6D, 0x5B, 0xFF)
VIOLET = (0xB2, 0x4B, 0xFF)
RING = (0x4A, 0x45, 0x60)
WHITE = (0xF2, 0xF3, 0xF5)
SS = 4  # supersampling factor for smooth edges


def lerp(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def diagonal_gradient(size, c0, c1):
    """Smooth top-left→bottom-right gradient, lightly dithered so dark tones don't band."""
    w, h = size
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    t = (xx / w + yy / h) / 2
    rgb = np.stack([c0[i] + (c1[i] - c0[i]) * t for i in range(3)], axis=-1)
    rgb += np.random.default_rng(7).uniform(-0.6, 0.6, rgb.shape)
    return Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8))


def dither(img: Image.Image) -> Image.Image:
    a = np.asarray(img.convert("RGB")).astype(np.float32)
    a += np.random.default_rng(11).uniform(-0.8, 0.8, a.shape)
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))


def orbit_mark(size: int) -> Image.Image:
    """The Orbit mark on a transparent square, `size` px, drawn in the SVG's 108-unit space."""
    big = size * SS
    k = big / 108.0
    layer = Image.new("RGBA", (big, big), (0, 0, 0, 0))

    # Ring + dot, rotated -18° about the centre (SVG: rotate(-18 54 54)).
    ring = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(ring)
    sw = 3.5 * k
    d.ellipse([27 * k, (54 - 13.5) * k, 81 * k, (54 + 13.5) * k], outline=RING + (255,), width=round(sw))
    r = 4.5 * k
    d.ellipse([74.7 * k - r, 45.3 * k - r, 74.7 * k + r, 45.3 * k + r], fill=VIOLET + (255,))
    ring = ring.rotate(18, resample=Image.BICUBIC, center=(54 * k, 54 * k))  # PIL rotates CCW
    layer.alpha_composite(ring)

    # Play triangle with rounded joins (stroke 5 in the SVG) and an indigo→violet gradient.
    tri = Image.new("L", (big, big), 0)
    td = ImageDraw.Draw(tri)
    pts = [(45 * k, 41 * k), (45 * k, 67 * k), (70 * k, 54 * k)]
    td.polygon(pts, fill=255)
    td.line(pts + [pts[0]], fill=255, width=round(5 * k), joint="curve")
    for p in pts:
        rr = 2.5 * k
        td.ellipse([p[0] - rr, p[1] - rr, p[0] + rr, p[1] + rr], fill=255)
    grad = Image.new("RGBA", (big, big))
    gp = grad.load()
    x0, y0, x1, y1 = 45 * k, 41 * k, 70 * k, 67 * k
    dx, dy = x1 - x0, y1 - y0
    norm = dx * dx + dy * dy
    for y in range(big):
        for x in range(big):
            t = ((x - x0) * dx + (y - y0) * dy) / norm
            gp[x, y] = lerp(INDIGO, VIOLET, min(1, max(0, t))) + (255,)
    layer.paste(grad, (0, 0), tri)

    return layer.resize((size, size), Image.LANCZOS)


def glow(canvas: Image.Image, cx, cy, radius, color, alpha):
    g = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    ImageDraw.Draw(g).ellipse([cx - radius, cy - radius, cx + radius, cy + radius], fill=color + (alpha,))
    g = g.filter(ImageFilter.GaussianBlur(radius * 0.55))
    canvas.alpha_composite(g)


def lockup(size, mark_px: int, logo_px: int, gap: int):
    """The Orbit mark beside the VixPlay logo, centred in `size` on what's visible (the mark's
    square has wide empty margins). Returns (mark, mark_xy, word, word_xy)."""
    W, H = size
    mark = orbit_mark(mark_px)
    mark = mark.crop(mark.getbbox())
    word = brand.logo(logo_px)
    x = round((W - (mark.width + gap + word.width)) / 2)
    # The script's y tail hangs below the line; centre on the letters' body, not the tail.
    return (mark, (x, (H - mark.height) // 2),
            word, (x + mark.width + gap, (H - word.height) // 2 + round(word.height * 0.06)))


def firetv_icon() -> Image.Image:
    W, H = 1280, 720
    canvas = diagonal_gradient((W, H), BG_A, BG_B).convert("RGBA")
    glow(canvas, 360, 360, 300, INDIGO, 40)
    mark, mxy, word, wxy = lockup((W, H), 600, 200, 52)
    canvas.alpha_composite(mark, mxy)
    canvas.alpha_composite(word, wxy)
    return dither(canvas)


def tv_banner(mark_px=760, logo_px=228, gap=44) -> Image.Image:
    """Android TV launcher banner (app/src/main/res/drawable-xhdpi/tv_banner.png, 320x180):
    the Fire TV icon's lockup, filling about as much as the old banner did (24 px sides) since
    the launcher shows it small. Drawn at 4x and scaled down."""
    S = 4
    W, H = 320 * S, 180 * S
    canvas = diagonal_gradient((W, H), BG_A, BG_B).convert("RGBA")
    mark, mxy, word, wxy = lockup((W, H), mark_px, logo_px, gap)
    glow(canvas, mxy[0] + mark.width // 2, H // 2, 300, INDIGO, 40)
    canvas.alpha_composite(mark, mxy)
    canvas.alpha_composite(word, wxy)
    return canvas.convert("RGB").resize((W // S, H // S), Image.LANCZOS)


def firetv_background() -> Image.Image:
    W, H = 1920, 1080
    canvas = diagonal_gradient((W, H), BG_A, BG_B).convert("RGBA")
    glow(canvas, 1480, 760, 620, VIOLET, 70)
    glow(canvas, 1700, 300, 420, INDIGO, 45)

    # A large, faint Orbit ring sweeping across the right side — brand texture, no text/logo.
    # Drawn on a padded 2× canvas so the rotated ring is never clipped, then cropped back.
    pad = 1200
    big = Image.new("RGBA", ((W + 2 * pad) * 2, (H + 2 * pad) * 2), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    cx, cy, rx, ry = (1500 + pad) * 2, (560 + pad) * 2, 760 * 2, 300 * 2
    d.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], outline=RING + (150,), width=14)
    big = big.rotate(18, resample=Image.BICUBIC, center=(cx, cy))
    big = big.crop((pad * 2, pad * 2, (pad + W) * 2, (pad + H) * 2)).resize((W, H), Image.LANCZOS)
    canvas.alpha_composite(big)

    # Darken the left half so text Amazon draws over it stays readable.
    shade = Image.new("L", (W, 1))
    for x in range(W):
        shade.putpixel((x, 0), round(150 * max(0.0, 1 - x / (W * 0.6))))
    shade = shade.resize((W, H))
    canvas.paste(Image.new("RGBA", (W, H), BG_B + (255,)), (0, 0), shade)
    return dither(canvas)


def main():
    if "--tv-banner" in sys.argv:
        img = tv_banner()
        img.save(TV_BANNER, optimize=True)
        print(f"{TV_BANNER}  {img.size[0]}x{img.size[1]} {img.mode}")
        return
    out = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_OUT
    os.makedirs(out, exist_ok=True)
    for name, img in (("firetv_icon_1280x720.png", firetv_icon()),
                      ("firetv_background_1920x1080.png", firetv_background())):
        path = os.path.join(out, name)
        img.save(path, optimize=True)
        print(f"{path}  {img.size[0]}x{img.size[1]} {img.mode}")


if __name__ == "__main__":
    main()
