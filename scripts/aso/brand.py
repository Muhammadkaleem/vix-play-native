"""VixPlay brand drawing shared by the store-asset scripts (generate-assets.py,
make-firetv-assets.py): the app's fonts and the VixPlay logo.

The logo is the one the app draws (ui/common/VixPlayWordmark.kt): "VixPlay" in Kaushan Script,
filled with the WordmarkSpectrum brand gradient (ui/theme/Color.kt). The app shows half of the
spectrum at a time; a still image uses the first half, indigo -> violet -> magenta, which is
also what the app shows when animations are off.
"""
from __future__ import annotations
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
FONT_DIR = os.path.join(ROOT, "app", "src", "main", "res", "font")

# ui/theme/Color.kt
BRAND_START = (0x6D, 0x5B, 0xFF)   # indigo
BRAND_END = (0xB2, 0x4B, 0xFF)     # violet
MAGENTA = (0xE8, 0x45, 0x8F)
LOGO_STOPS = [(0.0, BRAND_START), (0.5, BRAND_END), (1.0, MAGENTA)]

_RUBIK = {"regular": "rubik_regular.ttf", "medium": "rubik_medium.ttf",
          "semibold": "rubik_semibold.ttf", "bold": "rubik_bold.ttf"}


def rubik(weight: str, size: int) -> ImageFont.FreeTypeFont:
    """Rubik, the app's UI font. Fails loudly if the file is missing rather than falling
    back to PIL's bitmap font (which would ship a broken-looking store image)."""
    return ImageFont.truetype(os.path.join(FONT_DIR, _RUBIK[weight]), size)


def logo_font(size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(os.path.join(FONT_DIR, "kaushan_script.ttf"), size)


def _gradient(w: int, h: int, stops) -> Image.Image:
    """A left-to-right RGB gradient through `stops` [(position 0..1, (r, g, b)), ...]."""
    strip = Image.new("RGB", (max(w, 2), 1))
    n = strip.width - 1
    for x in range(strip.width):
        t = x / n
        for (p0, c0), (p1, c1) in zip(stops, stops[1:]):
            if t <= p1 or (p1 == stops[-1][0]):
                u = 0.0 if p1 == p0 else min(1.0, max(0.0, (t - p0) / (p1 - p0)))
                strip.putpixel((x, 0), tuple(round(c0[i] + (c1[i] - c0[i]) * u) for i in range(3)))
                break
    return strip.resize((w, h))


def logo(size: int, text: str = "VixPlay", stops=LOGO_STOPS, ss: int = 3) -> Image.Image:
    """The VixPlay logo as an RGBA image cropped to its ink, `size` = font size in px.
    Drawn `ss` times larger and scaled down so the brush edges stay smooth."""
    f = logo_font(size * ss)
    l, t, r, b = f.getbbox(text)
    pad = size * ss // 4
    mask = Image.new("L", (r - l + 2 * pad, b - t + 2 * pad), 0)
    ImageDraw.Draw(mask).text((pad - l, pad - t), text, font=f, fill=255)
    box = mask.getbbox()
    mask = mask.crop(box)
    w, h = mask.size
    img = _gradient(w, h, stops).convert("RGBA")
    img.putalpha(mask)
    return img.resize((max(1, w // ss), max(1, h // ss)), Image.LANCZOS)
