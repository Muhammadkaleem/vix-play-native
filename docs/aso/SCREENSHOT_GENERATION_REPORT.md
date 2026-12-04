# VixPlay — Store Screenshot Generation

Last regenerated **2026-12-04** for the brush-lettered VixPlay logo (Kaushan Script) and the
Rubik UI font. The previous set (October, Inter, a Google test banner on Home) is retired.

## Current set

| Asset | Size | Where |
|---|---|---|
| `01_home.png` · "Your shows, in order" | 1080×1920 | Play phone screenshots; Amazon tablet screenshots |
| `02_show.png` · "Every episode, tracked" | 1080×1920 | 〃 |
| `03_player.png` · "Made for binge-watching" (Skip intro, Next episode, options panel) | 1080×1920 | 〃 |
| `04_library.png` · "All your videos, organized" | 1080×1920 | 〃 |
| `feature_graphic_1024x500.png` | 1024×500 | Play feature graphic; Amazon promotional image (`config-vix-play/player-design-assets/store/amazon/promotional_1024x500.png`) |
| `firetv_screenshot_0{1..6}_*.png` | 1920×1080 | Amazon Fire TV screenshots |
| `firetv_icon_1280x720.png`, `firetv_background_1920x1080.png` | | Amazon Fire TV icon / background (`config-vix-play/player-design-assets/store/amazon/`) |

The finished screenshots are kept **out of the repo**: `~/Desktop/VixPlay Play Store Assets/`
(Play set + `raw/`) and `~/Desktop/VixPlay Amazon Assets/` (Fire TV set, promo image,
`tablet-screenshots/`). The raw phone captures they're built from are in `assets/store/raw/`.

## Content

All app content comes from the made-up sample library (`scripts/aso/make-sample-library.py`:
drawn landscapes, synth music, three "shows" and a Nature folder), never a personal library.
Captured on the **Amazon debug build** (no ads, no Pro card), **Dark theme**, status bar in demo
mode (9:41). Phone: Pixel 10 Pro emulator, portrait for the library screens and landscape for
the player. TV: Android TV 1080p emulator, driven with the remote.

## Pipeline

```bash
bash scripts/aso/capture-screenshots.sh --serial <id>  # guided capture -> assets/store/raw/
python3 scripts/aso/generate-assets.py                  # raw -> assets/store/final/ (4 promos + feature graphic)
python3 scripts/aso/validate-assets.py                  # dims, 9:16, PNG, < 8 MB
python3 scripts/aso/make-firetv-assets.py               # Fire TV icon + background
```

- `scripts/aso/brand.py` holds the fonts (Rubik) and draws the logo as the app does: "VixPlay"
  in Kaushan Script, filled indigo -> violet -> magenta (the first half of `WordmarkSpectrum`).
- Play limits a screenshot's long side to twice its short side, so the 1280×2856 phone
  captures can't be uploaded as they are; the composer frames them in 1080×1920.
- The player is landscape, so `03_player` stacks three upright player shots rather than
  rotating one.
- Fire TV screenshots are screencaps saved as RGB (Amazon rejects transparency); they need no
  composing.

## Gaps
- The TV launcher banner inside the app (`res/drawable-xhdpi/tv_banner.png`) still has the old
  wordmark; changing it needs a new build.
- Formats copy says "MP4, MKV, WebM and more." AVI isn't promised (no software video decoder).
