# VixPlay — Google Ads App campaign (installs, ~$5 a day)

A first, small paid test: a Google Ads **App campaign** for **app installs** on Android. Google
shows the ads across Search, Google Play, YouTube and Display, and optimises for installs. The
goal of the first month is to learn what an install costs and whether those users stay, not to
earn the money back (AdMob earned ~$0.12 in four weeks at today's traffic, see
`docs/monetisation/`).

## Before spending anything

1. **Check what's in production on Google Play** (Play Console → Releases overview). Ads send
   people to the store listing, so they get the production version. It must be a build you're
   happy with. 3.4.7 (85), which crashed, only went to internal testing.
2. **Store listing:** the screenshots and feature graphic from 2026-12-04 are what people see
   after tapping an ad. Nothing to change.
3. **Don't tap your own ads**, on Google or inside VixPlay. On Google it spends your budget;
   inside the app it breaks AdMob's rules.

## Assets

### Text (all within Google's limits: headlines ≤ 30 characters, descriptions ≤ 90)

Headlines:

```
Plays MKV, MP4 & WebM
Skip Intros, Binge Faster
Your Shows, Always in Order
Free Offline Video Player
Subtitles, Speed & PiP
```

Descriptions:

```
Watching a series? VixPlay keeps episodes in order and skips the intro for you.
Plays MKV, MP4 and WebM with subtitles, speed control and Picture in Picture.
Swipe for volume and brightness, double-tap to skip, hold the screen to speed up.
Load subtitles from a file or find them online, then fix their timing in a tap.
Keep private videos behind a PIN. Free, and no account needed.
```

Kept to features every recent version has. No "best", no "every format" (AC-3/DTS audio isn't
supported), no "no ads" (the Play build has ads), and no other app's name.

### Images

`~/Desktop/Others/VixPlay Campaign/google-ads/`, made by `python3 scripts/aso/make-ad-images.py`
from the real screenshots in `assets/store/raw/` (the ones in use are also kept in
`assets/marketing/google-ads/`):

- `vixplay_ad_landscape_1200x628.png` (1.91:1)
- `vixplay_ad_square_1200x1200.png` (1:1)
- `vixplay_ad_portrait_1200x1500.png` (4:5)

### Videos

Google Ads takes videos only as YouTube links. Upload the three promo videos from
`~/Desktop/Others/VixPlay Campaign/` to YouTube as **Unlisted**:

- `VixPlay-promo-16x9.mp4` (landscape)
- `VixPlay-promo-1x1.mp4` (square)
- `VixPlay-promo-9x16.mp4` (vertical, for YouTube Shorts placements)

They're silent. Add a track in YouTube Studio → Editor → Audio (the Audio Library's music is free
to use) before using them: silent video ads do worse.

## Setting it up

1. **Google Ads account** at ads.google.com. If it offers a "Smart campaign", choose **Switch to
   Expert Mode**. Pick the billing country and currency carefully: currency can't be changed
   later. Payment details are entered by you.
2. **Link Google Play** so installs are counted: Play Console → Setup → Linked services → Google
   Ads → link the Ads account (or accept the request from Google Ads → Tools → Data manager).
3. **Link Firebase** (optional now, needed later for retention-based bidding): Firebase console →
   Project settings → Integrations → Google Ads → Link.
4. **Conversion:** Goals → Conversions → New conversion action → App → Google Play →
   **Installs (first opens)**. If Firebase's `first_open` is imported too, keep only one of the two
   as *primary*, or installs are counted twice.
5. **New campaign** → Objective **App promotion** → Campaign type **App** → **App installs** →
   Platform **Android** → find **VixPlay** (package `com.devbytes.vixplayer.app`).
   Name: `VixPlay – Installs – PK/IN – EN`.
6. **Locations:** Pakistan and India (low install costs, and the app is translated into Urdu and
   Hindi). **Languages:** English (the language of the ad text).
7. **Budget:** **$5 a day** (or the same in your account's currency). Google may spend up to twice
   that on a single day but no more than 30.4 × the daily budget in a month (~$152).
8. **Bidding:** focus on **Install volume**, track **Installs**, and leave **Target cost per
   install empty** for the first 1–2 weeks so Google can learn what an install costs. Set a
   target later, near the cost you actually see.
9. **Ad group:** paste the 5 headlines and 5 descriptions, upload the 3 images, add the 3 YouTube
   links.
10. **Publish.** Google reviews new ads, usually within a business day.

## After launch

- **Leave it alone for 7–14 days.** Each change restarts Google's learning period.
- Then check:
  - Google Ads: installs, cost per install, which assets Google rates "Best" / "Low".
  - Firebase Analytics: day-1 and day-7 retention of new users, by country.
  - Play Console → Statistics: installs and uninstalls by country.
- **Next step depends on what you see:**
  - Cheap installs and people stay → raise the budget a little at a time (≤ 20 % every few days),
    or add a country with its own-language ads (Indonesia, Brazil, Mexico; the app is translated).
  - Cheap installs but people leave in a day → the ads attract the wrong people: change the
    text and images before spending more.
  - Expensive installs → try other countries, or replace the "Low"-rated assets.
- Swap assets Google rates "Low" for new ones; keep the "Best" ones.
