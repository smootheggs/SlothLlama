#!/usr/bin/env bash
# Refresh the bundled Public Suffix List (app/src/main/assets/psl) to a commit of
# github.com/publicsuffix/list, and record that commit and the file's SHA-256 in PINNED.
# Usage: scripts/update-psl.sh <40-hex commit>. Review the diff before committing it.
# Read as data only: the tarball is unpacked with Python's "data" filter, nothing in it is run.
set -euo pipefail
commit=${1:?give the publicsuffix/list commit (40 hex)}
[[ "$commit" =~ ^[0-9a-f]{40}$ ]] || { echo "not a commit id: $commit" >&2; exit 1; }
here=$(cd "$(dirname "$0")/.." && pwd)
out="$here/app/src/main/assets/psl"
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
curl -sSfL --proto '=https' -o "$work/list.tgz" "https://codeload.github.com/publicsuffix/list/tar.gz/$commit"
python3 -I - "$work/list.tgz" "$work/public_suffix_list.dat" <<'PY'
import sys, tarfile
with tarfile.open(sys.argv[1]) as t:
    m = next(x for x in t.getmembers() if x.isfile() and x.name.count('/') == 1 and x.name.endswith('/public_suffix_list.dat'))
    if m.size > 4 * 1024 * 1024: sys.exit("too big to be the list")
    data = t.extractfile(m).read()
if b"===BEGIN ICANN DOMAINS===" not in data or b"===BEGIN PRIVATE DOMAINS===" not in data: sys.exit("doesn't look like the list")
open(sys.argv[2], "wb").write(data)
PY
sha=$(sha256sum "$work/public_suffix_list.dat" | cut -d' ' -f1)
mkdir -p "$out"
cp "$work/public_suffix_list.dat" "$out/public_suffix_list.dat"
printf 'publicsuffix/list %s\npublic_suffix_list.dat sha256 %s\n' "$commit" "$sha" > "$out/PINNED"
echo "Pinned $commit ($sha)"
