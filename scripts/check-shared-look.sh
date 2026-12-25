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
# A text field's label lerps bodyLarge <-> bodySmall; lerp throws if their line heights mix em
# and sp (the 2.19 Settings crash). Both must be in em.
for role in bodyLarge bodySmall; do
  if ! grep -E "^\s*$role = TextStyle\(.*lineHeight = [^,]*\.em" "$a" > /dev/null; then
    echo "::error::SharedLook: $role's lineHeight must be in em (a text field's label lerps bodyLarge and bodySmall; em and sp can't mix)."
    exit 1
  fi
done
echo "SharedLook.kt: the same in both apps"
