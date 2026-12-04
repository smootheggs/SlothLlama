#!/usr/bin/env bash
# (1.93) Builds the stroke-order data (assets/strokes) from Make Me a Hanzi's graphics.txt and the
# Arphic Public License text, both at a pinned commit and checked against their SHA-256, so a
# changed file stops the build. The file is read as data by scripts/build_strokes.py; nothing in
# it runs. graphics.txt is derived from Arphic's free fonts: Arphic Public License (APL), whose
# text is kept unaltered beside the data, as the licence asks.
set -euo pipefail

COMMIT=bddc96d41bef78427ed0e034e9f7e31d71fd1b92
BASE=https://raw.githubusercontent.com/skishore/makemeahanzi/$COMMIT
GRAPHICS_SHA256=a28c478b5178e98f67f510b2d52fde08a69dc664654ef43498253b9b764d46ee
LICENCE_SHA256=3a5e90c0957524a89e48203febcd4492ca4393678abaa7e5b4d70f3ff32b386d

PROJECT="$(cd "$(dirname "$0")/.." && pwd)"
SCRIPT="$PROJECT/scripts/build_strokes.py"
OUT="$PROJECT/app/src/main/assets/strokes"
STAMP="$OUT/PINNED"
WANT="$GRAPHICS_SHA256 $LICENCE_SHA256 $(sha256sum "$SCRIPT" | cut -d' ' -f1)"

if [ -f "$OUT/ARPHICPL.TXT" ] && [ "$(cat "$STAMP" 2>/dev/null)" = "$WANT" ]; then
  echo "Stroke data already built: $OUT"
  exit 0
fi

WORK="$(mktemp -d)"
trap 'rm -rf -- "$WORK"' EXIT
fetch() { # <url> <sha256> <file>
  curl -fsSL --retry 3 -o "$WORK/$3" "$1"
  echo "$2  $WORK/$3" | sha256sum -c --quiet
}
fetch "$BASE/graphics.txt" "$GRAPHICS_SHA256" graphics.txt
fetch "$BASE/APL/english/ARPHICPL.TXT" "$LICENCE_SHA256" ARPHICPL.TXT

rm -rf "$WORK/out"
python3 -I "$SCRIPT" "$WORK/graphics.txt" "$WORK/ARPHICPL.TXT" "$WORK/out"
rm -rf "$OUT"
mkdir -p "$OUT"
mv "$WORK/out/"* "$OUT/"
echo "$WANT" > "$STAMP"
echo "Stroke data ready: $OUT"
