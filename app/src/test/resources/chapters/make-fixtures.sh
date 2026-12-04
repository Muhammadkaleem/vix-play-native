#!/bin/bash
# Regenerates the chapter fixtures in this folder (ChapterReaderTest). Needs ffmpeg with
# libx264 and libvpx: FFMPEG=/path/to/ffmpeg bash make-fixtures.sh
# The chapters come from meta.txt: Opening 0:00, The Heist 0:04, "Café — ending ✓" 0:09.5.
set -e
cd "$(dirname "$0")"
FF=${FFMPEG:-ffmpeg}
IN="-f lavfi -i testsrc=size=96x54:rate=4:duration=12 -f lavfi -i sine=frequency=440:duration=12 -i meta.txt -map 0:v -map 1:a -map_metadata 2 -map_chapters 2"
ENC="-c:v libx264 -preset ultrafast -crf 45 -c:a aac -b:a 16k -ac 1 -ar 22050 -shortest"
q="-hide_banner -loglevel error -y"
$FF $q $IN $ENC chapters.mkv
$FF $q $IN -c:v libvpx-vp9 -b:v 20k -c:a libopus -b:a 16k -shortest chapters.webm
$FF $q $IN $ENC -movflags +faststart chapters.mp4               # moov first; chapter track + chpl
$FF $q $IN $ENC chapters_moov_end.mp4                           # moov after mdat
$FF $q $IN $ENC chapters.mov
$FF $q $IN $ENC -movflags +disable_chpl chapters_track_only.mp4 # chapter track, no chpl
$FF $q -f lavfi -i testsrc=size=96x54:rate=4:duration=3 -c:v libx264 -preset ultrafast -crf 45 nochapters.mp4
$FF $q -f lavfi -i testsrc=size=96x54:rate=4:duration=3 -c:v libx264 -preset ultrafast -crf 45 nochapters.mkv
