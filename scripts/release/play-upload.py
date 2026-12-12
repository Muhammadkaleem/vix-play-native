#!/usr/bin/env python3
"""
Upload a signed AAB to a Google Play testing track (internal by default).

Uses the Google Play Developer API (androidpublisher v3) directly: standard-library Python plus the
system `openssl` to sign the service-account token, so there is nothing to install and no Gradle
plugin to keep in step with AGP.

    python3 scripts/release/play-upload.py --check          # key + access only, changes nothing
    python3 scripts/release/play-upload.py                  # upload the play release bundle to internal
    python3 scripts/release/play-upload.py --notes "Fixes"  # with release notes (en-US)
    python3 scripts/release/play-upload.py --draft          # upload, then roll out by hand in the console

The service-account key is read from $PLAY_SERVICE_ACCOUNT_JSON, else play-service-account.json in
the project root (git-ignored). One-time setup: see scripts/release/README.md.
"""
import argparse
import base64
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_dex  # noqa: E402  (scripts/release/check_dex.py)

PACKAGE = "com.devbytes.vixplayer.app"
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
DEFAULT_AAB = os.path.join(ROOT, "app/build/outputs/bundle/playRelease/app-play-release.aab")
DEFAULT_KEY = os.path.join(ROOT, "play-service-account.json")
API = f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{PACKAGE}"
UPLOAD_API = f"https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/{PACKAGE}"
SCOPE = "https://www.googleapis.com/auth/androidpublisher"
TESTING_TRACKS = ("internal", "alpha", "beta")  # alpha = closed testing, beta = open testing


class PlayError(Exception):
    pass


def b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


def sign_rs256(message: bytes, private_key_pem: str) -> bytes:
    """RS256 via openssl; the key goes through a pipe, never to disk."""
    read_fd, write_fd = os.pipe()
    proc = subprocess.Popen(
        ["openssl", "dgst", "-sha256", "-sign", f"/dev/fd/{read_fd}"],
        stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE, pass_fds=(read_fd,),
    )
    os.close(read_fd)
    with os.fdopen(write_fd, "wb") as w:
        w.write(private_key_pem.encode())
    signature, err = proc.communicate(message)
    if proc.returncode != 0 or not signature:
        raise PlayError(f"Couldn't sign the token with the service-account key: {err.decode().strip()}")
    return signature


def access_token(key_path: str) -> str:
    try:
        with open(key_path) as f:
            key = json.load(f)
    except FileNotFoundError:
        raise PlayError(
            f"No service-account key at {key_path}.\n"
            "Set PLAY_SERVICE_ACCOUNT_JSON or pass --key (setup: scripts/release/README.md)."
        )
    if key.get("type") != "service_account":
        raise PlayError(f"{key_path} isn't a service-account key (type = {key.get('type')!r}).")
    token_uri = key.get("token_uri", "https://oauth2.googleapis.com/token")
    now = int(time.time())
    header = b64url(json.dumps({"alg": "RS256", "typ": "JWT"}).encode())
    claims = b64url(json.dumps({
        "iss": key["client_email"], "scope": SCOPE, "aud": token_uri, "iat": now, "exp": now + 3600,
    }).encode())
    signing_input = f"{header}.{claims}".encode()
    jwt = f"{header}.{claims}.{b64url(sign_rs256(signing_input, key['private_key']))}"
    body = urllib.parse.urlencode({
        "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer", "assertion": jwt,
    }).encode()
    reply = request("POST", token_uri, None, body, "application/x-www-form-urlencoded")
    return reply["access_token"]


def request(method, url, token, body=None, content_type="application/json", timeout=120):
    headers = {"Content-Type": content_type} if body is not None else {}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, data=body, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read()
    except urllib.error.HTTPError as e:
        raise PlayError(explain(e.code, e.read().decode(errors="replace")))
    except urllib.error.URLError as e:
        raise PlayError(f"Network error: {e.reason}")
    return json.loads(raw) if raw else {}


def explain(status: int, raw: str) -> str:
    """Google's error message, plus what to do about the common ones."""
    try:
        err = json.loads(raw)
        message = err.get("error_description") or err.get("error", {}).get("message") or raw
    except (ValueError, AttributeError):
        message = raw
    text = f"HTTP {status}: {message}"
    lower = message.lower()
    if "has not been used in project" in lower or "is disabled" in lower:
        text += "\n→ Enable the Google Play Android Developer API in that Google Cloud project, wait a few minutes, retry."
    elif "version code" in lower and ("already" in lower or "used" in lower):
        text += "\n→ Play already has this versionCode. Bump versionCode in app/build.gradle.kts and rebuild."
    elif "not sent for review" in lower or "changesnotsentforreview" in lower:
        text += "\n→ Retry with --not-for-review, then press \"Send for review\" in Play Console's Publishing overview."
    elif status in (401, 403):
        text += ("\n→ The service account needs access to VixPlay in Play Console → Users and permissions "
                 "(\"Release apps to testing tracks\"). New access can take a while to apply.")
    elif "account not found" in lower:
        text += "\n→ That service account was deleted, or the JSON is from another project. Download a new key."
    elif "invalid_grant" in lower or "invalid grant" in lower or "invalid jwt" in lower:
        text += "\n→ The key was revoked or the Mac's clock is off. Create a new JSON key if it persists."
    return text


def check_bundle(path: str) -> None:
    if not os.path.isfile(path):
        raise PlayError(f"No bundle at {path}. Build it first: ./gradlew bundlePlayRelease")
    with zipfile.ZipFile(path) as z:
        names = z.namelist()
        if not any(n.startswith("META-INF/") and n.endswith((".RSA", ".DSA", ".EC")) for n in names):
            raise PlayError(f"{path} isn't signed. Is keystore.properties in the project root?")
        # Both flavours share one applicationId, so Play would take the ad-free Amazon bundle.
        # Only the Play build carries Google's consent SDK (UMP).
        dexes = [n for n in names if n.startswith("base/dex/") and n.endswith(".dex")]
        if not any(b"Lcom/google/android/ump/" in z.read(n) for n in dexes):
            raise PlayError(f"{path} has no consent SDK, so it's the Amazon build. Upload app-play-release.aab.")
    # A method D8 may have miscompiled crashes the app on devices (VerifyError), as in 3.4.7 (85).
    problems = check_dex.check(path)
    if problems:
        raise PlayError(f"{path} has methods D8 may have miscompiled; don't upload it:\n  "
                        + "\n  ".join(problems))


def main() -> int:
    parser = argparse.ArgumentParser(description="Upload VixPlay's AAB to a Google Play testing track.")
    parser.add_argument("--aab", default=DEFAULT_AAB, help="bundle to upload (default: the play release bundle)")
    parser.add_argument("--track", default="internal", choices=TESTING_TRACKS,
                        help="internal (default), alpha = closed testing, beta = open testing")
    parser.add_argument("--key", default=os.environ.get("PLAY_SERVICE_ACCOUNT_JSON", DEFAULT_KEY),
                        help="service-account JSON key")
    parser.add_argument("--notes", help="release notes (en-US, up to 500 characters)")
    parser.add_argument("--draft", action="store_true",
                        help="create a draft release instead of rolling it out to testers")
    parser.add_argument("--not-for-review", action="store_true",
                        help="commit with changesNotSentForReview (send for review in the console yourself)")
    parser.add_argument("--check", action="store_true",
                        help="only check the key and access, and show the track; uploads nothing")
    args = parser.parse_args()

    if args.notes and len(args.notes) > 500:
        print(f"Release notes are {len(args.notes)} characters; Play allows 500.", file=sys.stderr)
        return 2

    edit_id = None
    token = None
    try:
        if not args.check:
            check_bundle(args.aab)
        token = access_token(args.key)
        edit_id = request("POST", f"{API}/edits", token, b"{}")["id"]

        if args.check:
            track = request("GET", f"{API}/edits/{edit_id}/tracks/{args.track}", token)
            print(f"OK — signed in and can read {PACKAGE}.")
            releases = track.get("releases", [])
            if not releases:
                print(f"{args.track}: no releases yet.")
            for r in releases:
                print(f"{args.track}: {r.get('name', '?')} · versionCodes {', '.join(r.get('versionCodes', []))} · {r.get('status')}")
            return 0

        size_mb = os.path.getsize(args.aab) / 1_000_000
        print(f"Uploading {os.path.basename(args.aab)} ({size_mb:.1f} MB)… Play checks the bundle as it arrives, so this can take a few minutes.")
        with open(args.aab, "rb") as f:
            bundle = request(
                "POST", f"{UPLOAD_API}/edits/{edit_id}/bundles?uploadType=media", token,
                f.read(), "application/octet-stream", timeout=1800,
            )
        version_code = str(bundle["versionCode"])
        print(f"Uploaded versionCode {version_code}.")

        release = {"versionCodes": [version_code], "status": "draft" if args.draft else "completed"}
        if args.notes:
            release["releaseNotes"] = [{"language": "en-US", "text": args.notes}]
        request("PUT", f"{API}/edits/{edit_id}/tracks/{args.track}", token,
                json.dumps({"track": args.track, "releases": [release]}).encode())

        commit_url = f"{API}/edits/{edit_id}:commit"
        if args.not_for_review:
            commit_url += "?changesNotSentForReview=true"
        request("POST", commit_url, token, b"{}")
        edit_id = None  # committed; nothing to clean up

        if args.draft:
            print(f"Draft release of {version_code} is on the {args.track} track. Roll it out in Play Console.")
        else:
            print(f"versionCode {version_code} is rolling out on the {args.track} track.")
        if args.not_for_review:
            print("Remember to send the changes for review in Play Console → Publishing overview.")
        return 0
    except PlayError as e:
        print(f"\n{e}", file=sys.stderr)
        return 1
    finally:
        if edit_id and token:  # leave nothing half-made in the console
            try:
                request("DELETE", f"{API}/edits/{edit_id}", token)
            except PlayError:
                pass


if __name__ == "__main__":
    sys.exit(main())
