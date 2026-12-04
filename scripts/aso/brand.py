"""VixPlay brand drawing shared by the store-asset scripts (generate-assets.py,
make-firetv-assets.py): the app's fonts and the VixPlay logo.

The logo is the one the app draws (ui/common/VixPlayWordmark.kt): "VixPlay" in Kaushan Script,
filled with the WordmarkSpectrum brand gradient (ui/theme/Color.kt). The app shows half of the
spectrum at a time; a still image uses the first half, indigo -> violet -> magenta, which is
also what the app shows when animations are off.
"""
from __future__ import annotations
import os
import numpy as np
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


def _gradient(w: int, h: int, stops) -> np.ndarray:
    xs = np.linspace(0.0, 1.0, max(w, 2))
    rgb = np.stack([np.interp(xs, [s[0] for s in stops], [s[1][i] for s in stops]) for i in range(3)], axis=-1)
    return np.broadcast_to(rgb[None, :, :], (h, w, 3))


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
    rgb = _gradient(w, h, stops).astype(np.uint8)
    img = Image.fromarray(np.dstack([rgb, np.asarray(mask)]), "RGBA")
    return img.resize((max(1, w // ss), max(1, h // ss)), Image.LANCZOS)
