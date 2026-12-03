#!/usr/bin/env bash
# Build the signed Google Play bundle and put it on the internal testing track.
#   scripts/release/upload-internal.sh                    # roll out to internal testers
#   scripts/release/upload-internal.sh --notes "Fixes"    # with release notes
#   scripts/release/upload-internal.sh --draft            # upload as a draft
# Bump versionCode in app/build.gradle.kts first: Play never takes the same one twice.
set -euo pipefail
cd "$(dirname "$0")/../.."
./gradlew bundlePlayRelease
python3 scripts/release/play-upload.py --track internal "$@"
