#!/usr/bin/env bash
# The two apps' SharedLook.kt must match apart from the package line, so the look stays one.
set -euo pipefail
cd "$(dirname "$0")/.."
a=android-project/app/src/main/java/app/localmind/assistant/ui/theme/SharedLook.kt
b=lobster-app/app/src/main/java/app/slothlobster/ui/SharedLook.kt
if ! diff <(sed 1d "$a") <(sed 1d "$b") > /dev/null; then
  echo "::error::SharedLook.kt differs between SlothLlama and SlothLobster. Change both copies the same way."
  diff <(sed 1d "$a") <(sed 1d "$b") || true
  exit 1
fi
echo "SharedLook.kt: the same in both apps"
