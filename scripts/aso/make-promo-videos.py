#!/usr/bin/env python3
"""VixPlay — short promo videos for the Google Ads App campaign (YouTube placements).

Three ~21 s videos, landscape 16:9 (1920x1080), square 1:1 (1080x1080) and vertical 9:16
(1080x1920, for YouTube Shorts), built from the same authentic raw screenshots and brand pieces as
the store art and ad images (generate-assets.py, make-ad-images.py, brand.py): the app's real UI,
the dark brand background, Rubik and the VixPlay logo. Frames are drawn with Pillow and encoded
by encode-video.swift (AVFoundation), so nothing beyond Pillow and the Xcode tools is needed.

Scenes: icon + logo -> "Your shows, in order" (Home) -> "Skip the intro" (player) -> "Next episode
at the credits" -> "Subtitles, speed & more" (options) -> end card "Free on Google Play".
Claims stay to what every recent version does (see docs/marketing/google-ads-app-campaign.md).

Music: an original track from make-promo-music.py (synthesised, no third-party audio), encoded to
AAC with macOS's afconvert and muxed in by mux-audio.swift without re-encoding. --no-music skips it.

Usage:  python3 scripts/aso/make-promo-videos.py [--out DIR] [--only v|h|s] [--fps 30]
"""
from __future__ import annotations
import argparse, importlib.util, math, os, subprocess, sys, tempfile
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import brand  # noqa: E402

_spec = importlib.util.spec_from_file_location("store_assets", os.path.join(HERE, "generate-assets.py"))
sa = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(sa)

LAVENDER = (0xD9, 0xD3, 0xFF)
FORMATS = {"h": ("16x9", 1920, 1080), "s": ("1x1", 1080, 1080), "v": ("9x16", 1080, 1920)}

# (seconds, raw screenshot, headline, subline). None = intro / end card.
SCENES = [
    (2.6, None, None, None),
    (4.0, "01_home", "Your shows, in order", "Pick up the next episode in one tap."),
    (4.0, "03_skip_intro", "Skip the intro", "One tap, or let VixPlay do it."),
    (4.0, "04_next_episode", "Next episode at the credits", "Keep watching without a pause."),
    (4.0, "05_options", "Subtitles, speed & more", "Plays MKV, MP4 and WebM."),
    (3.0, "END", None, None),
]
XFADE = 0.35   # seconds of cross-fade between scenes


def ease_out(t: float) -> float:
    t = min(1.0, max(0.0, t))
    return 1 - (1 - t) ** 3


def ease_in_out(t: float) -> float:
    t = min(1.0, max(0.0, t))
    return 4 * t ** 3 if t < 0.5 else 1 - (-2 * t + 2) ** 3 / 2


def with_alpha(img: Image.Image, a: float) -> Image.Image:
    if a >= 0.999:
        return img
    out = img.copy()
    out.putalpha(img.getchannel("A").point(lambda v: round(v * max(0.0, a))))
    return out


class Fmt:
    def __init__(self, key: str):
        self.key = key
        self.name, self.W, self.H = FORMATS[key]
        self.u = min(self.W, self.H) / 1080          # size unit
        self.landscape = self.W > self.H
        bg = sa.vgradient((self.W, self.H), sa.BG_TOP, sa.BG_BOTTOM).convert("RGBA")
        sa.accent_glow(bg, int(self.W * (0.25 if self.landscape else 0.5)), 0, int(min(self.W, self.H) * 0.55),
                       sa.BRAND_START, alpha=80)
        sa.accent_glow(bg, int(self.W * 0.9), self.H, int(min(self.W, self.H) * 0.45), sa.BRAND_END, alpha=45)
        self.bg = bg

    def px(self, v: float) -> int:
        return round(v * self.u)


def text_block(f: Fmt, headline: str, subline: str, max_w: int, align_center: bool) -> Image.Image:
    """Headline (Rubik Bold), a short brand bar, subline (Rubik Medium) on a transparent layer."""
    hf = brand.rubik("bold", f.px(78 if not f.landscape else 68))
    sf = brand.rubik("medium", f.px(38 if not f.landscape else 36))
    probe = ImageDraw.Draw(Image.new("RGBA", (1, 1)))
    hl = sa.wrap(probe, headline, hf, max_w)
    sl = sa.wrap(probe, subline, sf, max_w)
    lh, ls = f.px(92), f.px(50)
    h = len(hl) * lh + f.px(34) + len(sl) * ls + f.px(10)
    layer = Image.new("RGBA", (max_w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)

    def x_for(line, font):
        return (max_w - d.textlength(line, font=font)) / 2 if align_center else 0

    y = 0
    for line in hl:
        d.text((x_for(line, hf), y), line, font=hf, fill=sa.CONTENT)
        y += lh
    bar = sa._bar(f.px(96), f.px(8))
    layer.alpha_composite(bar, (round((max_w - bar.width) / 2) if align_center else 0, y + f.px(6)))
    y += f.px(34)
    for line in sl:
        d.text((x_for(line, sf), y), line, font=sf, fill=LAVENDER)
        y += ls
    return layer


def card(shot: Image.Image, w: int, radius: int, border: int, max_h: int | None = None) -> Image.Image:
    """The screenshot at width w (rounded, gradient border, soft shadow) on its own RGBA layer.
    With max_h the card is cut off at that height (a tall phone screen 'running off' the frame)."""
    h = round(shot.height * w / shot.width)
    s = shot.resize((w, h), Image.LANCZOS).convert("RGBA")
    if max_h and h > max_h:
        s = s.crop((0, 0, w, max_h))
        h = max_h
    pad = radius + 40
    layer = Image.new("RGBA", (w + 2 * pad, h + 2 * pad), (0, 0, 0, 0))
    shadow = Image.new("RGBA", layer.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([pad - 6, pad + 12, pad + w + 6, pad + h + 26], radius + 8,
                                             fill=(0, 0, 0, 170))
    layer.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(24)))
    edge = sa.hgradient_strip(w + 2 * border, h + 2 * border, sa.BRAND_START, sa.BRAND_END).convert("RGBA")
    edge.putalpha(sa.rounded_mask(edge.size, radius + border))
    layer.alpha_composite(edge, (pad - border, pad - border))
    s.putalpha(sa.rounded_mask((w, h), radius))
    layer.alpha_composite(s, (pad, pad))
    return layer


class Scene:
    """A screenshot scene: text eases in, the screenshot rises in and slowly pushes in."""

    def __init__(self, f: Fmt, shot: Image.Image, headline: str, subline: str):
        self.f = f
        portrait_shot = shot.height > shot.width
        W, H, px = f.W, f.H, f.px
        if f.landscape:
            tw = px(800)
            self.text = text_block(f, headline, subline, tw, align_center=False)
            self.text_xy = (px(110), (H - self.text.height) // 2)
            if portrait_shot:
                self.card = card(shot, px(560), px(46), px(5), max_h=H - px(120))
                self.card_xy = (W - px(240) - self.card.width + px(86), px(120) - px(86))
            else:
                cw = W - px(110) - tw - px(160)
                self.card = card(shot, cw, px(26), px(4))
                self.card_xy = (W - px(70) - self.card.width + px(66), (H - self.card.height) // 2)
        else:
            tw = W - px(140)
            self.text = text_block(f, headline, subline, tw, align_center=True)
            top = px(150 if H > W else 70)
            self.text_xy = ((W - tw) // 2, top)
            y0 = top + self.text.height + px(60 if H > W else 40)
            if portrait_shot:
                cw = px(700 if H > W else 470)
                self.card = card(shot, cw, px(48), px(5), max_h=H - y0 + px(40))
            else:
                cw = W - px(48 if H > W else 80)
                if H > W:
                    # vertical video: drop the empty black letterbox bar on the left so the player
                    # comes out larger (the right bar holds Skip intro / Next episode, so it stays)
                    shot = shot.crop((_left_bar(shot), 0, shot.width, shot.height))
                self.card = card(shot, cw, px(28), px(4))
                if H > W:
                    inner = self.card.height - 2 * (px(28) + 40)
                    y0 += max(0, (H - px(120) - y0 - inner) // 2)
            pad = (self.card.width - cw) // 2
            self.card_xy = ((W - cw) // 2 - pad, y0 - pad)

    def draw(self, canvas: Image.Image, t: float, dur: float):
        f = self.f
        # screenshot: rises 6% of the height and fades in over 0.7 s, then a slow push-in
        k = ease_out(t / 0.7)
        zoom = 1.0 + 0.035 * ease_in_out(t / dur)
        c = self.card
        if zoom > 1.0005:
            c = c.resize((round(c.width * zoom), round(c.height * zoom)), Image.BILINEAR)
        x = self.card_xy[0] - (c.width - self.card.width) // 2
        y = self.card_xy[1] - (c.height - self.card.height) // 2 + round((1 - k) * f.H * 0.06)
        _paste(canvas, with_alpha(c, k), x, y)
        # text: 0.15 s after the shot, slides up 30 px
        kt = ease_out((t - 0.15) / 0.6)
        tx, ty = self.text_xy
        _paste(canvas, with_alpha(self.text, kt), tx, ty + round((1 - kt) * f.px(30)))


def _left_bar(shot: Image.Image) -> int:
    """Width of the pure-black column band at the left edge of a player screenshot."""
    grey = shot.convert("L")
    for x in range(shot.width // 3):
        if grey.crop((x, 0, x + 1, shot.height)).getextrema()[1] > 12:
            return x
    return 0


def _paste(canvas: Image.Image, layer: Image.Image, x: int, y: int):
    """alpha_composite that allows the layer to hang off the canvas edges."""
    l, t = max(0, -x), max(0, -y)
    r, b = min(layer.width, canvas.width - x), min(layer.height, canvas.height - y)
    if r <= l or b <= t:
        return
    canvas.alpha_composite(layer.crop((l, t, r, b)), (x + l, y + t))


class Intro:
    def __init__(self, f: Fmt):
        self.f = f
        self.icon = sa._app_icon(f.px(230))
        self.logo = brand.logo(f.px(170))
        self.tag = text_line(f, "The video player for your shows", f.px(44), LAVENDER)

    def draw(self, canvas, t, dur):
        f = self.f
        k = ease_out(t / 0.8)
        size = max(2, round(self.icon.width * (0.7 + 0.3 * k)))
        icon = self.icon.resize((size, size), Image.LANCZOS)
        gap = f.px(40)
        total_h = self.icon.height + gap + self.logo.height + f.px(40) + self.tag.height
        y = (f.H - total_h) // 2
        _paste(canvas, with_alpha(icon, k), (f.W - size) // 2, y + (self.icon.height - size) // 2)
        y += self.icon.height + gap
        kl = ease_out((t - 0.35) / 0.7)
        _paste(canvas, with_alpha(self.logo, kl), (f.W - self.logo.width) // 2, y + round((1 - kl) * f.px(24)))
        y += self.logo.height + f.px(40)
        kt = ease_out((t - 0.9) / 0.6)
        _paste(canvas, with_alpha(self.tag, kt), (f.W - self.tag.width) // 2, y)


class EndCard:
    def __init__(self, f: Fmt):
        self.f = f
        self.icon = sa._app_icon(f.px(170))
        self.logo = brand.logo(f.px(150))
        self.cta = cta_pill(f, "Free on Google Play")
        self.chips = chips(f, ("Skip Intro", "Subtitles", "MKV · MP4 · WebM", "No account"))

    def draw(self, canvas, t, dur):
        f = self.f
        gap = f.px(36)
        head_w = self.icon.width + f.px(30) + self.logo.width
        total_h = self.icon.height + gap + self.cta.height + gap + self.chips.height
        y = (f.H - total_h) // 2
        k = ease_out(t / 0.6)
        x = (f.W - head_w) // 2
        _paste(canvas, with_alpha(self.icon, k), x, y)
        _paste(canvas, with_alpha(self.logo, k), x + self.icon.width + f.px(30),
               y + (self.icon.height - self.logo.height) // 2)
        y += self.icon.height + gap
        kc = ease_out((t - 0.3) / 0.6)
        pulse = 1.0 + 0.03 * math.sin(max(0.0, t - 0.9) * 2 * math.pi / 1.2) * (1 if t > 0.9 else 0)
        cta = self.cta.resize((round(self.cta.width * pulse), round(self.cta.height * pulse)), Image.BILINEAR)
        _paste(canvas, with_alpha(cta, kc), (f.W - cta.width) // 2, y - (cta.height - self.cta.height) // 2)
        y += self.cta.height + gap
        kk = ease_out((t - 0.6) / 0.6)
        _paste(canvas, with_alpha(self.chips, kk), (f.W - self.chips.width) // 2, y)


def text_line(f: Fmt, text: str, size: int, color) -> Image.Image:
    font = brand.rubik("medium", size)
    d = ImageDraw.Draw(Image.new("RGBA", (1, 1)))
    w = round(d.textlength(text, font=font)) + 4
    layer = Image.new("RGBA", (w, round(size * 1.35)), (0, 0, 0, 0))
    ImageDraw.Draw(layer).text((2, 0), text, font=font, fill=color)
    return layer


def cta_pill(f: Fmt, text: str) -> Image.Image:
    font = brand.rubik("semibold", f.px(48))
    d = ImageDraw.Draw(Image.new("RGBA", (1, 1)))
    w = round(d.textlength(text, font=font)) + f.px(120)
    h = f.px(108)
    pill = sa.hgradient_strip(w, h, sa.BRAND_START, sa.BRAND_END).convert("RGBA")
    pill.putalpha(sa.rounded_mask((w, h), h // 2))
    l, t, r, b = font.getbbox(text)
    ImageDraw.Draw(pill).text(((w - (r - l)) / 2 - l, (h - (b - t)) / 2 - t), text, font=font, fill=(255, 255, 255))
    return pill


def chips(f: Fmt, labels) -> Image.Image:
    size = f.px(30)
    font = brand.rubik("regular", size)
    d = ImageDraw.Draw(Image.new("RGBA", (1, 1)))
    h = size + f.px(26)
    widths = [round(d.textlength(lb, font=font)) + 2 * f.px(24) for lb in labels]
    gap = f.px(14)
    max_w = f.W - f.px(120)
    rows, row = [], []
    for lb, w in zip(labels, widths):
        if row and sum(x for _, x in row) + gap * len(row) + w > max_w:
            rows.append(row); row = []
        row.append((lb, w))
    rows.append(row)
    total_w = max(sum(x for _, x in r) + gap * (len(r) - 1) for r in rows)
    layer = Image.new("RGBA", (total_w, len(rows) * h + (len(rows) - 1) * gap), (0, 0, 0, 0))
    dl = ImageDraw.Draw(layer)
    for i, r in enumerate(rows):
        x = (total_w - (sum(w for _, w in r) + gap * (len(r) - 1))) // 2
        y = i * (h + gap)
        for lb, w in r:
            dl.rounded_rectangle([x, y, x + w, y + h], h // 2, fill=(255, 255, 255, 28),
                                 outline=(255, 255, 255, 80), width=max(1, f.px(2)))
            l, t, rr, b = font.getbbox(lb)
            dl.text((x + (w - (rr - l)) / 2 - l, y + (h - (b - t)) / 2 - t), lb, font=font, fill=sa.CONTENT)
            x += w + gap
    return layer


def render(f: Fmt, raw: dict, fps: int, out: str, encoder: list[str] | None, stills: list[float] = ()):
    """Encode the video to `out`, or with `stills` save just those moments (seconds) as PNGs."""
    scenes = []
    for dur, shot, headline, sub in SCENES:
        if shot is None:
            scenes.append((dur, Intro(f)))
        elif shot == "END":
            scenes.append((dur, EndCard(f)))
        else:
            scenes.append((dur, Scene(f, raw[shot], headline, sub)))
    starts, t0 = [], 0.0
    for dur, _ in scenes:
        starts.append(t0); t0 += dur
    total = t0
    n = round(total * fps)
    proc = None if stills else subprocess.Popen(encoder + [str(f.W), str(f.H), str(fps), out], stdin=subprocess.PIPE)
    for i in (sorted({min(n - 1, round(s * fps)) for s in stills}) if stills else range(n)):
        t = i / fps
        frame = f.bg.copy()
        for j, (dur, sc) in enumerate(scenes):
            s0 = starts[j]
            end = s0 + dur
            if not (s0 - XFADE <= t < end + (XFADE if j < len(scenes) - 1 else 0)):
                continue
            local = t - s0
            if local < 0 or t >= end:
                # in the cross-fade window: draw onto a separate layer and blend
                a = (1 - (t - end) / XFADE) if t >= end else 0.0
                if a <= 0:
                    continue
                layer = Image.new("RGBA", frame.size, (0, 0, 0, 0))
                sc.draw(layer, min(local, dur), dur)
                frame.alpha_composite(with_alpha(layer, a))
            else:
                sc.draw(frame, local, dur)
        # fade in from black at the start, out to the background at the very end
        if t < 0.25:
            frame = Image.blend(Image.new("RGBA", frame.size, (0, 0, 0, 255)), frame, t / 0.25)
        if stills:
            frame.convert("RGB").save(f"{out[:-4]}_{t:05.2f}s.png")
            continue
        proc.stdin.write(frame.tobytes("raw", "BGRA"))
        if i % fps == 0:
            print(f"  {f.name}: {t:4.1f}/{total:.1f} s", end="\r", flush=True)
    if stills:
        return
    proc.stdin.close()
    if proc.wait() != 0:
        sys.exit(f"encoder failed for {out}")
    print()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--raw", default=os.path.join(brand.ROOT, "assets", "store", "raw"))
    ap.add_argument("--out", default=os.path.expanduser("~/Desktop/Others/VixPlay Campaign"))
    ap.add_argument("--only", choices=sorted(FORMATS), help="one format: h (16:9), s (1:1), v (9:16)")
    ap.add_argument("--fps", type=int, default=30)
    ap.add_argument("--stills", help="comma-separated seconds: save those frames as PNGs instead of a video")
    ap.add_argument("--no-music", action="store_true", help="leave the videos silent")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    names = {s[1] for s in SCENES if s[1] not in (None, "END")}
    raw = {n: Image.open(os.path.join(a.raw, n + ".png")).convert("RGB") for n in names}
    stills = [float(s) for s in a.stills.split(",")] if a.stills else []
    exe = mux = music = None
    work = tempfile.mkdtemp(prefix="vixplay-promo-")
    if not stills:
        # compile the Swift helpers once (swiftc), so each video doesn't pay the interpreter's start-up
        exe = os.path.join(work, "encode-video")
        subprocess.run(["swiftc", "-O", "-o", exe, os.path.join(HERE, "encode-video.swift")], check=True)
        if not a.no_music:
            mux = os.path.join(work, "mux-audio")
            subprocess.run(["swiftc", "-O", "-o", mux, os.path.join(HERE, "mux-audio.swift")], check=True)
            total = sum(s[0] for s in SCENES)
            wav, music = os.path.join(work, "music.wav"), os.path.join(work, "music.m4a")
            subprocess.run([sys.executable, os.path.join(HERE, "make-promo-music.py"), wav,
                            "--seconds", str(total)], check=True)
            subprocess.run(["afconvert", "-f", "m4af", "-d", "aac", "-b", "160000", wav, music], check=True)
    for key in ([a.only] if a.only else ["h", "s", "v"]):
        f = Fmt(key)
        out = os.path.join(a.out, f"VixPlay-promo-{f.name}.mp4")
        if stills or not music:
            render(f, raw, a.fps, out, [exe] if exe else None, stills)
            continue
        silent = os.path.join(work, f"silent-{f.name}.mp4")
        render(f, raw, a.fps, silent, [exe])
        subprocess.run([mux, silent, music, out], check=True)


if __name__ == "__main__":
    main()
