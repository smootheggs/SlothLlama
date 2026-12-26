#!/usr/bin/env python3
"""(2.63) Builds the offline Japanese dictionary (assets/japanese/japanese.db) from JMdict and
KANJIDIC2 (both by the Electronic Dictionary Research and Development Group, CC BY-SA 4.0), as
jmdict-simplified publishes them in JSON.

Reads both JSON files as data (nothing in them is run) and writes an SQLite file:
- entries: each word's written forms, readings, whether it's common, and its senses (parts of
  speech and English glosses, a few each), as compact JSON;
- terms: every written form and reading, to the entry, for lookups (common ones first);
- kanji: each character's on and kun readings, meanings, school grade, stroke count, JLPT level
  and frequency;
- pitch: (2.65) each word's pitch accent (Kanjium's accents.txt, CC BY-SA 4.0), by written form
  and reading: the downstep positions as given ("0", "2,0", "(副)1,(形動)0");
- meta: where it all came from, and its licence.
Also writes joyo.txt: the jōyō kanji (grades 1 to 8), for the stroke data.
(2.65) terms is a WITHOUT ROWID table keyed (term, rank, id), so its index isn't stored twice.

Usage: build_japanese.py <jmdict-eng.json> <kanjidic2-en.json> <out dir> [accents.txt]
"""
import re
import json
import os
import sqlite3
import sys

MAX_SENSES = 5
MAX_GLOSSES = 4
MAX_TEXT = 120


def clip(s, n=MAX_TEXT):
    s = " ".join(str(s).split())
    return s if len(s) <= n else s[: n - 1] + "…"


def senses_of(word):
    out = []
    for sense in word.get("sense", [])[:MAX_SENSES]:
        glosses = [clip(g.get("text", "")) for g in sense.get("gloss", []) if g.get("lang", "eng") == "eng" and g.get("text")]
        if not glosses:
            continue
        pos = [clip(p, 24) for p in sense.get("partOfSpeech", [])[:4]]
        misc = [clip(m, 24) for m in sense.get("misc", [])[:3]]
        out.append({"p": pos, "g": glosses[:MAX_GLOSSES], **({"m": misc} if misc else {})})
    return out


KANA = re.compile(r"^[\u3041-\u309f\u30a0-\u30ffー]{1,40}$")
ACCENT = re.compile(r"^[0-9,;()\u4e00-\u9fff]{1,40}$")


def pitch_rows(path):
    """(2.65) Kanjium's accents.txt: word, reading, accents, tab-separated; anything else skipped."""
    with open(path, encoding="utf-8") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) != 3:
                continue
            term, reading, acc = (p.strip() for p in parts)
            # A word written in kana has no separate reading: it is its own.
            if not reading and KANA.match(term):
                reading = term
            if not term or len(term) > 40 or not KANA.match(reading) or not ACCENT.match(acc) or not re.search(r"[0-9]", acc):
                continue
            yield term, reading, acc


def build(jmdict_path, kanjidic_path, out_dir, accents_path=None):
    with open(jmdict_path, encoding="utf-8") as f:
        jm = json.load(f)
    with open(kanjidic_path, encoding="utf-8") as f:
        kd = json.load(f)
    os.makedirs(out_dir, exist_ok=True)
    tmp = os.path.join(out_dir, "japanese.db.tmp")
    if os.path.exists(tmp):
        os.remove(tmp)
    con = sqlite3.connect(tmp)
    con.executescript("""
        CREATE TABLE entries (id INTEGER PRIMARY KEY, kanji TEXT NOT NULL, kana TEXT NOT NULL, common INTEGER NOT NULL, senses TEXT NOT NULL);
        CREATE TABLE terms (term TEXT NOT NULL, id INTEGER NOT NULL, rank INTEGER NOT NULL, PRIMARY KEY (term, rank, id)) WITHOUT ROWID;
        CREATE TABLE pitch (term TEXT NOT NULL, reading TEXT NOT NULL, accents TEXT NOT NULL, PRIMARY KEY (term, reading)) WITHOUT ROWID;
        CREATE TABLE kanji (literal TEXT PRIMARY KEY, onyomi TEXT NOT NULL, kunyomi TEXT NOT NULL, meanings TEXT NOT NULL,
            grade INTEGER NOT NULL, strokes INTEGER NOT NULL, jlpt INTEGER NOT NULL, freq INTEGER NOT NULL) WITHOUT ROWID;
        CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
    """)
    words = 0
    for w in jm.get("words", []):
        try:
            wid = int(w["id"])
        except (KeyError, ValueError, TypeError):
            continue
        senses = senses_of(w)
        if not senses:
            continue
        kanji = [k for k in w.get("kanji", []) if k.get("text")][:6]
        kana = [k for k in w.get("kana", []) if k.get("text")][:6]
        if not kana:
            continue
        common = any(k.get("common") for k in kanji) or any(k.get("common") for k in kana)
        con.execute("INSERT INTO entries VALUES (?,?,?,?,?)", (
            wid, "｜".join(clip(k["text"], 40) for k in kanji), "｜".join(clip(k["text"], 40) for k in kana), 1 if common else 0,
            json.dumps(senses, ensure_ascii=False, separators=(",", ":"))))
        for i, form in enumerate(kanji + kana):
            rank = (0 if form.get("common") else 10) + min(i, 9)
            con.execute("INSERT OR IGNORE INTO terms VALUES (?,?,?)", (clip(form["text"], 40), wid, rank))
        words += 1
    joyo = []
    chars = 0
    for c in kd.get("characters", []):
        lit = c.get("literal", "")
        if len(lit) != 1:
            continue
        rm = c.get("readingMeaning") or {}
        on, kun, means = [], [], []
        for g in rm.get("groups", []):
            for r in g.get("readings", []):
                (on if r.get("type") == "ja_on" else kun if r.get("type") == "ja_kun" else []).append(clip(r.get("value", ""), 20))
            means += [clip(m.get("value", ""), 40) for m in g.get("meanings", []) if m.get("lang", "en") == "en"]
        misc = c.get("misc") or {}
        grade = misc.get("grade") or 0
        strokes = (misc.get("strokeCounts") or [0])[0]
        con.execute("INSERT OR REPLACE INTO kanji VALUES (?,?,?,?,?,?,?,?)", (
            lit, "、".join(on[:8]), "、".join(kun[:10]), "; ".join(means[:6]), int(grade), int(strokes),
            int(misc.get("jlptLevel") or 0), int(misc.get("frequency") or 0)))
        if 1 <= int(grade) <= 8:
            joyo.append(lit)
        chars += 1
    pitches = 0
    if accents_path:
        for row in pitch_rows(accents_path):
            con.execute("INSERT OR REPLACE INTO pitch VALUES (?,?,?)", row)
            pitches += 1
    meta = {
        "source": "JMdict and KANJIDIC2 by the Electronic Dictionary Research and Development Group (EDRDG), via jmdict-simplified",
        "licence": "Creative Commons Attribution-ShareAlike 4.0 (CC BY-SA 4.0): https://www.edrdg.org/edrdg/licence.html",
        "jmdict": str(jm.get("dictDate", "")) + " " + str(jm.get("version", "")),
        "kanjidic": str(kd.get("dictDate", "")) + " " + str(kd.get("version", "")),
        "words": str(words), "kanji": str(chars), "pitch": str(pitches),
        "pitch_source": "Kanjium (github.com/mifunetoshiro/kanjium), accents.txt, CC BY-SA 4.0" if pitches else "",
    }
    con.executemany("INSERT INTO meta VALUES (?,?)", list(meta.items()))
    con.commit()
    con.execute("VACUUM")
    con.close()
    os.replace(tmp, os.path.join(out_dir, "japanese.db"))
    with open(os.path.join(out_dir, "joyo.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(joyo) + "\n")
    print("japanese: %d words, %d kanji (%d jōyō), %d pitch accents" % (words, chars, len(joyo), pitches))


if __name__ == "__main__":
    if len(sys.argv) not in (4, 5):
        sys.exit(__doc__)
    build(sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4] if len(sys.argv) == 5 else None)
