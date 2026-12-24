#!/usr/bin/env bash
# (1.70) The design system's ratchet. Text sizes typed by hand, colours written as hex outside
# the theme, Android Toasts and (2.18) corners typed by hand may only go down: each count must stay at or under the number in
# docs/design/baseline.txt. Lower a number there when a change removes some.
set -euo pipefail
cd "$(dirname "$0")/.."
SRC=app/src/main/java
sizes=$(grep -rhoE "fontSize = [0-9.]+\.sp" --include=*.kt "$SRC" | wc -l)
hexes=$(grep -rhoE "Color\(0x[0-9A-Fa-f]{6,8}\)" --include=*.kt "$SRC" --exclude-dir=theme | wc -l)
toasts=$(grep -rhoE "Toast\.makeText" --include=*.kt "$SRC" | wc -l)
# (2.18) Corners typed by hand outside the theme, where SlothShapes has five.
corners=$(grep -rhoE "RoundedCornerShape\([0-9]+\.dp\)" --include=*.kt "$SRC" --exclude-dir=theme | wc -l)
fail=0
check() {
  local name=$1 now=$2
  local most
  most=$(grep -E "^$name=" docs/design/baseline.txt | cut -d= -f2)
  if [ "$now" -gt "$most" ]; then
    echo "::error::$name: $now, more than the $most allowed. Use SlothType, SlothPalette or AppMessages instead."
    fail=1
  else
    echo "$name: $now (at most $most)"
  fi
}
check text_sizes "$sizes"
check hex_colours "$hexes"
check toasts "$toasts"
check corners "$corners"
# (1.86) Not a ratchet: none allowed. Android rejects these patterns at run time.
# (1.94.1) Not a ratchet: Kotlin nests block comments, so "/*" inside a comment (a path like
# sync/in/*.sync) opens one that never closes and the file stops compiling.
if grep -rnE '^\s*(\*|//).*/\*' --include=*.kt "$SRC"; then
  echo "::error::A comment above contains /*, which Kotlin reads as the start of a nested comment."
  fail=1
fi
perl scripts/check-regex.pl $(grep -rlE "Regex\(" --include=*.kt "$SRC") || fail=1
exit $fail
