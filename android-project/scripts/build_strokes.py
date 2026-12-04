#!/usr/bin/env python3
"""(1.93) Packs Make Me a Hanzi's graphics.txt (Arphic Public License) into the app's stroke data.

Reads graphics.txt as data (one JSON object per line: character, strokes as SVG paths, medians)
and writes assets/strokes/<block>.txt: the characters whose code point >> 8 is <block> (hex),
one per line as  character TAB strokes-JSON TAB medians-JSON.  Each file starts with a "#" line
saying how and when it was changed from graphics.txt, as section 2a of the licence asks; the
licence itself (ARPHICPL.TXT) is copied unaltered beside them. Nothing in the input is run.

Usage: build_strokes.py <graphics.txt> <ARPHICPL.TXT> <out dir>
"""
import json
import os
import re
import sys

PATH_OK = re.compile(r"^[MLQCZ0-9 .\-]+$")
MAX_STROKES = 64


def main(graphics, licence, out):
    os.makedirs(out, exist_ok=True)
    blocks = {}
    kept = 0
    with open(graphics, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            try:
                item = json.loads(line)
            except ValueError:
                continue
            ch = item.get("character", "")
            strokes = item.get("strokes", [])
            medians = item.get("medians", [])
            if len(ch) != 1 or not strokes or len(strokes) != len(medians) or len(strokes) > MAX_STROKES:
                continue
            if not all(isinstance(p, str) and PATH_OK.match(p) for p in strokes):
                continue
            if not all(isinstance(m, list) and m and all(isinstance(pt, list) and len(pt) == 2 and all(isinstance(v, (int, float)) for v in pt) for pt in m) for m in medians):
                continue
            # A few medians have fractional points: whole numbers, like the rest.
            medians = [[[int(round(v)) for v in pt] for pt in m] for m in medians]
            row = ch + "\t" + json.dumps(strokes, separators=(",", ":")) + "\t" + json.dumps(medians, separators=(",", ":"))
            blocks.setdefault(ord(ch) >> 8, []).append(row)
            kept += 1
    notice = ("# Changed from Make Me a Hanzi's graphics.txt by SlothLlama's scripts/build_strokes.py: "
              "split by Unicode block and written as tab-separated lines; strokes unchanged, medians rounded to whole numbers. "
              "Licence: ARPHICPL.TXT (Arphic Public License).")
    for block, rows in blocks.items():
        with open(os.path.join(out, "%02x.txt" % block), "w", encoding="utf-8") as w:
            w.write(notice + "\n")
            w.write("\n".join(rows) + "\n")
    with open(licence, "rb") as r, open(os.path.join(out, "ARPHICPL.TXT"), "wb") as w:
        w.write(r.read())
    print("strokes: %d characters in %d files" % (kept, len(blocks)))


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
