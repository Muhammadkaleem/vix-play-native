# Fonts

The app uses three open-licensed (SIL OFL 1.1) typefaces, bundled in `app/src/main/res/font/` and wired up in `ui/theme/Type.kt`.

## Rubik (UI)
- Source: https://fonts.google.com/specimen/Rubik (static files from the family download)
- In `res/font/` (lowercase, no hyphens for Android resource names):
  - `rubik_regular.ttf` (400)
  - `rubik_medium.ttf` (500)
  - `rubik_semibold.ttf` (600)
  - `rubik_bold.ttf` (700)
- Static files, not the variable font: variation settings need API 26 and minSdk is 24.
- Licence text: `OFL-Rubik.txt` in this folder.

## Kaushan Script (the VixPlay logo only)
- Source: https://fonts.google.com/specimen/Kaushan+Script
- In `res/font/`: `kaushan_script.ttf` (400). Used only by `ui/common/VixPlayWordmark.kt`.
- Licence text: `OFL-KaushanScript.txt` in this folder.

## JetBrains Mono (timecodes)
- Source: https://www.jetbrains.com/lp/mono/  or  https://fonts.google.com/specimen/JetBrains+Mono
- Add: `jetbrainsmono_medium.ttf` (500)

## License
All three are SIL OFL 1.1 — free for commercial use and safe to embed in the APK. Keep the OFL license text with the font files and list them on your in-app "Open source licenses" screen.
