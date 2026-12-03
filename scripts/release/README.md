# Uploading to Google Play testing tracks

`play-upload.py` sends the signed Play bundle to a testing track through the Google Play Developer
API. It uses standard-library Python and the system `openssl`, so there is nothing to install.
`upload-internal.sh` builds the bundle first and then uploads it.

```bash
python3 scripts/release/play-upload.py --check      # key and access only; changes nothing
scripts/release/upload-internal.sh                  # build + roll out to internal testers
scripts/release/upload-internal.sh --notes "Fixes"  # with release notes (en-US)
scripts/release/upload-internal.sh --draft          # upload; roll it out by hand in the console
python3 scripts/release/play-upload.py --track beta # an already-built bundle to open testing
```

Bump `versionCode` in `app/build.gradle.kts` before each upload. The script refuses unsigned
bundles and the Amazon bundle (same package name, but no ads).

## One-time setup

1. **Google Cloud Console** — pick a project (the Firebase one, `devbytes-d260c`, is fine):
   *APIs & Services → Library → Google Play Android Developer API → Enable*.
2. *IAM & Admin → Service accounts → Create service account* (e.g. `play-upload`); it needs no
   Cloud roles. Open it → *Keys → Add key → JSON*. The JSON downloads once — keep it private.
3. **Play Console** → *Users and permissions → Invite new users* → the service account's email
   (`…@….iam.gserviceaccount.com`) → *App permissions* → VixPlay →
   **Release apps to testing tracks** (and *View app information*). Leave production rights off,
   so this key can never touch the live release.
4. Save the JSON as `play-service-account.json` in the project root (git-ignored), or point
   `PLAY_SERVICE_ACCOUNT_JSON` at it.
5. `python3 scripts/release/play-upload.py --check` → "OK — signed in…". A new invitation can take
   up to a day to apply; a 403 before then is normal.
