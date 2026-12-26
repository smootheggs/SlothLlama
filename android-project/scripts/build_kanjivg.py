#!/usr/bin/env python3
"""(2.63) Packs KanjiVG (CC BY-SA 3.0) into the app's stroke data, for kana and Japanese kanji.

KanjiVG draws each stroke as its centre line (an SVG path in a 109-unit box). The app's stroke
screens (Watch and Write) draw Make Me a Hanzi's data: each stroke's outline and its median
points, in a 1024-unit box with y up from 900 down. So each centre line is sampled into median
points, and widened into an outline of even width with round ends: the same screens then show
kana and the Japanese forms of kanji, unchanged.

Reads <kanjivg>/kanji/<hex>.svg (only the plain files, not the "-Kaisho" and other variants) as
text: the paths are parsed by a strict reader of the commands KanjiVG uses (M m C c S s L l Z z)
and anything else is refused. Nothing in the input is run.

Writes <out>/<block>.txt (code point >> 8, hex) in the same form as assets/strokes, each file
starting with a "#" line saying how it was changed from KanjiVG (as CC BY-SA asks), and the
licence (COPYING) copied unaltered beside them.

Usage: build_kanjivg.py <kanjivg dir> <out dir> [<only.txt>]
  only.txt: the kanji to keep, one per line (kana are always kept); without it, every kanji.
"""
import json
import math
import os
import re
import sys

PATH_D = re.compile(r'<path\b[^>]*?\sd="([^"]{1,4000})"')
TOKEN = re.compile(r"[MmCcSsLlZz]|-?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?")
NAME = re.compile(r"^([0-9a-f]{5})\.svg$")
MAX_STROKES = 64
BOX = 109.0
SCALE = 1024.0 / BOX
TOP = 900.0
HALF_WIDTH = 34.0      # in the 1024 box: about the width of Make Me a Hanzi's brush
SAMPLES = 8            # points along each cubic, before simplifying
MEDIAN_POINTS = 8      # points kept for a stroke's median


def parse(d):
    """A KanjiVG path as cubic segments [(p0, p1, p2, p3)] in KanjiVG units; None if it has anything else."""
    toks = TOKEN.findall(d)
    if not toks or re.sub(r"[\s,]", "", TOKEN.sub("", d)):
        return None
    i, cmd = 0, None
    cur = start = (0.0, 0.0)
    last_ctrl = None
    segs = []

    def num():
        nonlocal i
        v = float(toks[i])
        i += 1
        return v

    while i < len(toks):
        t = toks[i]
        if t.isalpha():
            cmd = t
            i += 1
            if cmd in "Zz":
                if cur != start:
                    segs.append((cur, cur, start, start))
                cur = start
                last_ctrl = None
                continue
        if cmd is None:
            return None
        try:
            if cmd in "Mm":
                x, y = num(), num()
                cur = (cur[0] + x, cur[1] + y) if cmd == "m" else (x, y)
                start = cur
                cmd = "l" if cmd == "m" else "L"
                last_ctrl = None
            elif cmd in "Ll":
                x, y = num(), num()
                p = (cur[0] + x, cur[1] + y) if cmd == "l" else (x, y)
                segs.append((cur, cur, p, p))
                cur, last_ctrl = p, None
            elif cmd in "Cc":
                a = [num() for _ in range(6)]
                if cmd == "c":
                    a = [a[0] + cur[0], a[1] + cur[1], a[2] + cur[0], a[3] + cur[1], a[4] + cur[0], a[5] + cur[1]]
                p1, p2, p3 = (a[0], a[1]), (a[2], a[3]), (a[4], a[5])
                segs.append((cur, p1, p2, p3))
                cur, last_ctrl = p3, p2
            elif cmd in "Ss":
                a = [num() for _ in range(4)]
                if cmd == "s":
                    a = [a[0] + cur[0], a[1] + cur[1], a[2] + cur[0], a[3] + cur[1]]
                p1 = (2 * cur[0] - last_ctrl[0], 2 * cur[1] - last_ctrl[1]) if last_ctrl else cur
                p2, p3 = (a[0], a[1]), (a[2], a[3])
                segs.append((cur, p1, p2, p3))
                cur, last_ctrl = p3, p2
            else:
                return None
        except (IndexError, ValueError):
            return None
    return segs or None


def point(seg, t):
    p0, p1, p2, p3 = seg
    u = 1 - t
    return (u ** 3 * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t ** 3 * p3[0],
            u ** 3 * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t ** 3 * p3[1])


def to_app(p):
    return (p[0] * SCALE, TOP - p[1] * SCALE)


def line_of(segs):
    pts = [to_app(segs[0][0])]
    for s in segs:
        for k in range(1, SAMPLES + 1):
            q = to_app(point(s, k / SAMPLES))
            if math.dist(q, pts[-1]) > 0.5:
                pts.append(q)
    return pts


SIMPLIFY = 3.0         # how far (1024 box) a simplified line may stray from the sampled one


def simplify(pts, eps=SIMPLIFY):
    """Ramer-Douglas-Peucker: the fewest points that stay within eps of the line."""
    if len(pts) < 3:
        return pts
    a, b = pts[0], pts[-1]
    dx, dy = b[0] - a[0], b[1] - a[1]
    n = math.hypot(dx, dy)
    best, at = -1.0, 0
    for i in range(1, len(pts) - 1):
        p = pts[i]
        d = abs(dy * (p[0] - a[0]) - dx * (p[1] - a[1])) / n if n else math.dist(p, a)
        if d > best:
            best, at = d, i
    if best <= eps:
        return [a, b]
    return simplify(pts[:at + 1], eps)[:-1] + simplify(pts[at:], eps)


def median(pts):
    if len(pts) <= MEDIAN_POINTS:
        return [[int(round(x)), int(round(y))] for x, y in pts]
    step = (len(pts) - 1) / (MEDIAN_POINTS - 1)
    return [[int(round(pts[round(i * step)][0])), int(round(pts[round(i * step)][1]))] for i in range(MEDIAN_POINTS)]


def outline(pts, w=HALF_WIDTH):
    """The centre line widened by w on each side, with round ends, as an SVG path of M and L."""
    if len(pts) == 1:
        pts = [pts[0], (pts[0][0] + 0.1, pts[0][1])]
    left, right = [], []
    for i, p in enumerate(pts):
        a = pts[max(0, i - 1)]
        b = pts[min(len(pts) - 1, i + 1)]
        dx, dy = b[0] - a[0], b[1] - a[1]
        n = math.hypot(dx, dy) or 1.0
        nx, ny = -dy / n * w, dx / n * w
        left.append((p[0] + nx, p[1] + ny))
        right.append((p[0] - nx, p[1] - ny))

    def cap(c, frm, outward):
        """Half a circle round c from frm, bulging towards outward (a direction), so ends are round."""
        a0 = math.atan2(frm[1] - c[1], frm[0] - c[0])
        face = math.atan2(outward[1], outward[0])
        sweep = math.pi if math.cos(a0 + math.pi / 2 - face) > 0 else -math.pi
        return [(c[0] + w * math.cos(a0 + sweep * k / 6), c[1] + w * math.sin(a0 + sweep * k / 6)) for k in range(1, 6)]

    end_dir = (pts[-1][0] - pts[-2][0], pts[-1][1] - pts[-2][1])
    start_dir = (pts[0][0] - pts[1][0], pts[0][1] - pts[1][1])
    ring = left + cap(pts[-1], left[-1], end_dir) + right[::-1] + cap(pts[0], right[0], start_dir)
    ring = [(int(round(x)), int(round(y))) for x, y in ring]
    ring = [p for i, p in enumerate(ring) if i == 0 or p != ring[i - 1]]
    return "M %d %d " % ring[0] + " ".join("L %d %d" % p for p in ring[1:]) + " Z"


def main(src, out, only=None):
    kanji = os.path.join(src, "kanji")
    os.makedirs(out, exist_ok=True)
    blocks, kept = {}, 0
    for name in sorted(os.listdir(kanji)):
        m = NAME.match(name)
        if not m:
            continue
        ch = chr(int(m.group(1), 16))
        kana = "\u3040" <= ch <= "\u30ff"
        if not (kana or "\u3400" <= ch <= "\u9fff" or "\uf900" <= ch <= "\ufaff"):
            continue
        if not kana and only is not None and ch not in only:
            continue
        with open(os.path.join(kanji, name), encoding="utf-8") as f:
            text = f.read(512 * 1024)
        paths = [d for d in PATH_D.findall(text)]
        if not paths or len(paths) > MAX_STROKES:
            continue
        parsed = [parse(d) for d in paths]
        if any(p is None for p in parsed):
            continue
        lines = [simplify(line_of(p)) for p in parsed]
        row = ch + "\t" + json.dumps([outline(l) for l in lines], separators=(",", ":")) + "\t" + \
            json.dumps([median(l) for l in lines], separators=(",", ":"))
        blocks.setdefault(ord(ch) >> 8, []).append(row)
        kept += 1
    notice = ("# Changed from KanjiVG by SlothLlama's scripts/build_kanjivg.py: each stroke's centre line sampled into "
              "median points and widened into an outline, scaled to a 1024 box, split by Unicode block. "
              "Licence: COPYING (Creative Commons Attribution-Share Alike 3.0); KanjiVG by Ulrich Apel and contributors.")
    for block, rows in blocks.items():
        with open(os.path.join(out, "%02x.txt" % block), "w", encoding="utf-8") as w:
            w.write(notice + "\n" + "\n".join(rows) + "\n")
    with open(os.path.join(src, "COPYING"), "rb") as r, open(os.path.join(out, "COPYING"), "wb") as w:
        w.write(r.read())
    print("kanjivg: %d characters in %d files" % (kept, len(blocks)))


if __name__ == "__main__":
    if len(sys.argv) not in (3, 4):
        sys.exit(__doc__)
    keep = None
    if len(sys.argv) == 4:
        with open(sys.argv[3], encoding="utf-8") as f:
            keep = {line.strip() for line in f if len(line.strip()) == 1}
    main(sys.argv[1], sys.argv[2], keep)
