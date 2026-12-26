#!/usr/bin/env bash
# Downloads the sherpa-onnx Android library (offline speech recognition) and checks it against
# the pinned SHA-256, so a changed or tampered file stops the build.
set -euo pipefail
VERSION=1.13.8
SHA256=633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96
DIR="$(cd "$(dirname "$0")/.." && pwd)/app/libs"
FILE="$DIR/sherpa-onnx-$VERSION.aar"
mkdir -p "$DIR"
if [ ! -f "$FILE" ] || ! echo "$SHA256  $FILE" | sha256sum -c --status; then
  curl -fL --retry 3 -o "$FILE.part" \
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$VERSION/sherpa-onnx-$VERSION.aar"
  echo "$SHA256  $FILE.part" | sha256sum -c
  mv "$FILE.part" "$FILE"
fi
echo "sherpa-onnx $VERSION ready: $FILE"

# (2.44) Silero VAD (sherpa-onnx's copy), for long recordings cut where the speaker pauses:
# a model file read by sherpa-onnx, checked against its pinned SHA-256 like the library. Without
# it, recordings are cut at their quietest moments instead.
VAD_SHA256=9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6
VAD_DIR="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/assets/vad"
VAD="$VAD_DIR/silero_vad.onnx"
mkdir -p "$VAD_DIR"
if [ ! -f "$VAD" ] || ! echo "$VAD_SHA256  $VAD" | sha256sum -c --status; then
  curl -fL --retry 3 -o "$VAD.part" "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx"
  echo "$VAD_SHA256  $VAD.part" | sha256sum -c
  mv "$VAD.part" "$VAD"
fi
echo "Silero VAD ready: $VAD"
