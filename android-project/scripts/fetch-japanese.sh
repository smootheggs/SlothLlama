#!/usr/bin/env bash
# (2.63) Builds the offline Japanese dictionary (assets/japanese/japanese.db) and the Japanese stroke
# data (assets/strokes-ja) from pinned sources, each checked so a changed file stops the build:
#   JMdict (English) and KANJIDIC2 (English), EDRDG, CC BY-SA 4.0, as jmdict-simplified's release
#   3.6.2+20261026175559 publishes them: each archive checked against its SHA-256.
#   KanjiVG (CC BY-SA 3.0) at a pinned commit: every kanji/*.svg checked against a manifest hash
#   (the SHA-256 of each file's name and SHA-256, in order), as GitHub's archives aren't byte-stable.
#   (2.65) Kanjium's pitch accents (accents.txt, CC BY-SA 4.0) at a pinned commit, checked against
#   its SHA-256, with its licence.
# All of it is read as data by scripts/build_japanese.py and scripts/build_kanjivg.py; nothing in
# it runs.
set -euo pipefail

TAG=3.6.2+20261026175559
TAG_URL=3.6.2%2B20261026175559
BASE=https://github.com/scriptin/jmdict-simplified/releases/download/$TAG_URL
JMDICT=jmdict-eng-$TAG.json.tgz
JMDICT_SHA256=809d104fe3c1e0ab328ff265bdc52b5eed1f9b669088fd199ef4e713812958a3
KANJIDIC=kanjidic2-en-$TAG.json.tgz
KANJIDIC_SHA256=67d8e89363a112d9c6e9a008dcc40d56b2e2c3320182c2698b4b41877cd2fd03
KANJIVG_COMMIT=9b39713b8901dbd8ac7fc69d27935168e3e44553
KANJIVG_MANIFEST=d56c5d087e946eeff97864330d7d447bfbeee07e93e07c7c1bfc84d7962cb8d6
KANJIVG_LICENCE_SHA256=d255e07978fd16ddfec38bc59dc9d857b885dd44ddbf4e79baf207d30746bdcc
KANJIUM_COMMIT=9ebca4589565c696e7c39e089e2e928ad65f678c
KANJIUM_RAW=https://raw.githubusercontent.com/mifunetoshiro/kanjium/$KANJIUM_COMMIT
ACCENTS_SHA256=8bd0dd127dab32ceec94cb03ab1ba6b68858ea73421dfa1731af2f373deb4f20
KANJIUM_LICENCE_SHA256=638cc6f2d958b1add3883e8d5d73e32ae999ecdc0a4b4d1a83994b3d5b8e69e9

PROJECT="$(cd "$(dirname "$0")/.." && pwd)"
BUILD_JA="$PROJECT/scripts/build_japanese.py"
BUILD_KVG="$PROJECT/scripts/build_kanjivg.py"
OUT="$PROJECT/app/src/main/assets/japanese"
STROKES="$PROJECT/app/src/main/assets/strokes-ja"
STAMP="$OUT/PINNED"
WANT="$JMDICT_SHA256 $KANJIDIC_SHA256 $KANJIVG_MANIFEST $ACCENTS_SHA256 $(cat "$BUILD_JA" "$BUILD_KVG" | sha256sum | cut -d' ' -f1)"

if [ -f "$OUT/japanese.db" ] && [ -f "$STROKES/COPYING" ] && [ "$(cat "$STAMP" 2>/dev/null)" = "$WANT" ]; then
  echo "Japanese dictionary already built: $OUT"
  exit 0
fi

WORK="$(mktemp -d)"
trap 'rm -rf -- "$WORK"' EXIT
fetch() { # <url> <sha256> <file>
  curl -fsSL --retry 3 -o "$WORK/$3" "$1"
  local got
  got="$(sha256sum "$WORK/$3" | cut -d' ' -f1)"
  if [ "$got" != "$2" ]; then
    echo "::error::$3 isn't the pinned file (SHA-256 $got, expected $2)"
    exit 1
  fi
}
fetch "$BASE/$JMDICT" "$JMDICT_SHA256" jmdict.tgz
fetch "$BASE/$KANJIDIC" "$KANJIDIC_SHA256" kanjidic.tgz
fetch "$KANJIUM_RAW/data/source_files/raw/accents.txt" "$ACCENTS_SHA256" accents.txt
fetch "$KANJIUM_RAW/LICENSE.txt" "$KANJIUM_LICENCE_SHA256" kanjium-licence.txt
# KanjiVG's archive isn't byte-stable, so its files are checked one by one below, by the manifest.
curl -fsSL --retry 3 -o "$WORK/kanjivg.tgz" "https://codeload.github.com/KanjiVG/kanjivg/tar.gz/$KANJIVG_COMMIT"

# Each archive unpacked with Python's "data" filter: no links, devices or paths outside the folder.
python3 -I - "$WORK" <<'PY'
import hashlib, os, re, sys, tarfile
work = sys.argv[1]
def unpack(name, into, want):
    os.makedirs(into, exist_ok=True)
    with tarfile.open(os.path.join(work, name)) as t:
        members = [m for m in t.getmembers() if m.isfile() and want(m.name)]
        for m in members:
            if m.size > 400 * 1024 * 1024:
                sys.exit("::error::%s: %s is too big" % (name, m.name))
        t.extractall(into, members=members, filter="data")
unpack("jmdict.tgz", os.path.join(work, "jm"), lambda n: n.endswith(".json"))
unpack("kanjidic.tgz", os.path.join(work, "kd"), lambda n: n.endswith(".json"))
unpack("kanjivg.tgz", os.path.join(work, "kvg"), lambda n: re.search(r"/(kanji/[0-9a-f]{5}\.svg|COPYING)$", n) is not None)
PY

JM_JSON="$(find "$WORK/jm" -name '*.json' | head -1)"
KD_JSON="$(find "$WORK/kd" -name '*.json' | head -1)"
KVG_DIR="$(dirname "$(find "$WORK/kvg" -path '*/kanji' -type d | head -1)")"
[ -n "$JM_JSON" ] && [ -n "$KD_JSON" ] && [ -d "$KVG_DIR/kanji" ] || { echo "::error::A Japanese source archive held nothing usable"; exit 1; }

GOT_MANIFEST="$(cd "$KVG_DIR" && python3 -I -c '
import hashlib, os, re
h = hashlib.sha256()
for n in sorted(n for n in os.listdir("kanji") if re.match(r"^[0-9a-f]{5}\.svg$", n)):
    h.update(n.encode() + b"\0" + hashlib.sha256(open("kanji/" + n, "rb").read()).hexdigest().encode() + b"\n")
print(h.hexdigest())')"
[ "$GOT_MANIFEST" = "$KANJIVG_MANIFEST" ] || { echo "::error::KanjiVG isn't the pinned data (manifest $GOT_MANIFEST)"; exit 1; }
echo "$KANJIVG_LICENCE_SHA256  $KVG_DIR/COPYING" | sha256sum -c --quiet

rm -rf "$WORK/out" "$WORK/strokes"
python3 -I "$BUILD_JA" "$JM_JSON" "$KD_JSON" "$WORK/out" "$WORK/accents.txt"
python3 -I "$BUILD_KVG" "$KVG_DIR" "$WORK/strokes" "$WORK/out/joyo.txt"
rm -rf "$OUT" "$STROKES"
mkdir -p "$OUT"
mv "$WORK/out/japanese.db" "$OUT/"
mv "$WORK/strokes" "$STROKES"
cat > "$OUT/NOTICE.txt" <<'TXT'
Japanese dictionary: JMdict and KANJIDIC2 by the Electronic Dictionary Research and Development
Group (EDRDG), https://www.edrdg.org/, used under the Creative Commons Attribution-ShareAlike 4.0
licence (https://www.edrdg.org/edrdg/licence.html), in the JSON form published by jmdict-simplified
(https://github.com/scriptin/jmdict-simplified). Changed by SlothLlama's scripts/build_japanese.py:
kept to English glosses (at most five senses of four glosses each) and stored as SQLite.
Japanese stroke order: KanjiVG by Ulrich Apel and contributors (CC BY-SA 3.0), see strokes-ja/COPYING.
Pitch accents: Kanjium (https://github.com/mifunetoshiro/kanjium), accents.txt, used under the
Creative Commons Attribution-ShareAlike 4.0 licence; its pitch notation came from Uros O.'s free
database. Changed by SlothLlama's scripts/build_japanese.py: stored as SQLite by form and reading.
TXT
echo "$WANT" > "$STAMP"
echo "Japanese dictionary ready: $OUT"
