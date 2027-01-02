#!/usr/bin/env python3
"""(3.0.6) Builds the offline dictionaries and thesauruses for English, Spanish, German, French and Italian, and the
thesauruses for Japanese, Mandarin and Cantonese, as assets/words/<language>.words. Sources and licences are in
fetch-words.sh, which pins each one; everything here is read as data, and nothing in it is run.

A .words file is meant to be read where it lies in the APK, with no copy made on the tablet:
  "SLWORDS1", then a big-endian 32-bit length, then that many bytes of zlib-compressed JSON:
      {"lang": "de", "tables": {"w": {"at": n, "blocks": [["first key", bytes, raw bytes], ...]}, ...}}
  then each table's blocks, one after another: zlib-compressed lines "key TAB value", sorted by the key's UTF-8 bytes.
  A key's lines are never split between two blocks. "at" is counted from the end of the JSON.
Tables:
  w  a headword's entries: {"w", "p" part of speech, "g" gender, "n" plural, "i" sound, "r" how common (1 the most), "s" senses:
     [{"d" meaning, "l" label, "x" examples, "y" words for the same, "z" words close to it, "a" opposites}]}
  f  an inflected form: "form TAB headword" (form empty when it's the key itself)
  e  an English word: the headwords that mean it, the most used first, "\\x1f" between
  s  a word's synonyms: "word TAB group group ..."; g  a group of words for one thing, by its number: {"l" which, "w" words}
     (English has neither: its senses carry theirs)
  t  (English only) translations: {"de": [{"l" sense, "w": [{"w" word, "g" gender, "r" reading, "t" traditional, "n" note}]}]}
A key is the word folded: lower case, without accents (see fold; WordsFile.fold in the app does the same).

Usage: build_words.py <sources dir> <out dir> [language ...]
"""
import collections
import csv
import gzip
import html
import json
import os
import re
import struct
import sys
import unicodedata
import zlib
from xml.etree import ElementTree

MAGIC = b"SLWORDS1"
BLOCK = 48 * 1024
RARE, MAX_CLOSE = 60_000, 10
MAX_SENSES, MAX_TEXT, MAX_GROUPS, MAX_GROUP = 12, 240, 12, 30
NAMES = {"de": "German", "es": "Spanish", "fr": "French", "it": "Italian"}
LETTERS = {"ß": "ss", "œ": "oe", "æ": "ae", "ø": "o", "ł": "l", "đ": "d", "’": "'", "ʼ": "'"}


def fold(text):
    out = []
    for c in unicodedata.normalize("NFD", text.lower()):
        if unicodedata.category(c) != "Mn":
            out.append(LETTERS.get(c, c))
    return " ".join("".join(out).split())


def clip(text, n=MAX_TEXT):
    text = " ".join(text.split())
    return text if len(text) <= n else text[: n - 1].rstrip() + "…"


def dump(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"))


def good(word):
    return 0 < len(word) <= 60 and not re.search(r"[\t\n\x1f<>{}]", word)


# --- the file ---

def write(path, lang, tables):
    head, body = {"lang": lang, "tables": {}}, []
    at = 0
    for name, rows in tables.items():
        lines = sorted({(k.encode(), v.encode()) for k, v in rows if k}) if name != "w" else sorted(((k.encode(), v.encode()) for k, v in rows if k), key=lambda r: r[0])
        blocks, raw, first, last, size = [], [], None, None, 0
        start = at

        def close():
            nonlocal raw, first, size, at
            if raw:
                text = b"".join(raw)
                packed = zlib.compress(text, 9)
                blocks.append([first.decode(), len(packed), len(text)])
                body.append(packed)
                at += len(packed)
            raw, first, size = [], None, 0

        for k, v in lines:
            if size >= BLOCK and k != last:
                close()
            if first is None:
                first = k
            line = k + b"\t" + v + b"\n"
            raw.append(line)
            size += len(line)
            last = k
        close()
        head["tables"][name] = {"at": start, "blocks": blocks}
    packed = zlib.compress(dump(head).encode(), 9)
    with open(path + ".part", "wb") as f:
        f.write(MAGIC + struct.pack(">I", len(packed)) + packed)
        for b in body:
            f.write(b)
    os.replace(path + ".part", path)
    return {n: sum(b[1] for b in t["blocks"]) for n, t in head["tables"].items()}


# --- reading the sources ---

def lines(path, encoding="utf-8"):
    with open(path, encoding=encoding, errors="replace") as f:
        for line in f:
            yield line.rstrip("\r\n")


def ranks(src, lang):
    """How common each form is, 1 the most, from film subtitles."""
    out = {}
    for n, line in enumerate(lines(f"{src}/freq/{lang}.txt"), 1):
        out.setdefault(line.split(" ")[0], n)
    return out


def sounds(src, *names):
    out = {}
    for name in names:
        for line in lines(f"{src}/ipa/{name}.txt"):
            word, _, said = line.partition("\t")
            said = said.split(",")[0].strip().strip("/")
            if said and len(said) <= 60:
                out.setdefault(word, said)
    return out


TAG = re.compile(r"<[^>]{0,40}>")
ITEM = re.compile(r"<li>(.*?)</li>", re.S)
PART = re.compile(r"<i>([^<]{1,30})</i><br>\s*<ol>(.*?)</ol>", re.S)
LABEL = re.compile(r"^\(([^()]{1,80})\)\s+(?=\S)")
POS = {"adj": "adjective", "adv": "adverb", "prep": "preposition", "conj": "conjunction", "pron": "pronoun", "det": "determiner", "intj": "interjection",
       "num": "numeral", "name": "name", "prep_phrase": "phrase", "proverb": "proverb", "phrase": "phrase", "verb": "verb", "noun": "noun", "article": "article",
       "particle": "particle", "contraction": "contraction", "prefix": "prefix", "suffix": "suffix", "abbrev": "abbreviation"}
SKIP = {"character", "symbol", "punct", "romanization", "diacritic"}


def wiktionary(src, lang):
    """(headword, its forms, part of speech, senses) from Vuizur's Wiktionary files."""
    for line in lines(f"{src}/wiktionary/{lang}.tsv"):
        names, _, text = line.partition("\t")
        word, *forms = (html.unescape(n).strip() for n in names.split("|"))
        if not good(word):
            continue
        for pos, inner in PART.findall(text):
            if pos in SKIP:
                continue
            senses = []
            for item in ITEM.findall(inner):
                d = html.unescape(TAG.sub("", item)).strip()
                m = LABEL.match(d)
                label = m.group(1) if m else ""
                d = d[m.end():] if m else d
                if d and not any(s["d"] == clip(d) for s in senses):
                    senses.append({"d": clip(d), **({"l": clip(label, 60)} if label else {})})
            if senses:
                yield word, forms, POS.get(pos, pos), senses[:MAX_SENSES]


ENTRY = re.compile(r"^(.+?) \{([^}]{1,20})\}((?: \{[^}]{1,20}\}| \[[^\]]*\]| \([^)]*\))*) ::")
GENDERS = {"m": "m", "f": "f", "n": "n", "mf": "mf", "m|f": "mf", "m-f": "mf"}


def genders(src, lang):
    """A noun's gender, from the older Wiktionary lists that give it: "maison {f} :: house"."""
    out = {}
    for line in lines(f"{src}/pairs/{lang}-en.txt"):
        m = ENTRY.match(line)
        if m:
            tags = re.findall(r"\{([^}]+)\}", "{" + m.group(2) + "}" + m.group(3))
            g = next((GENDERS[t] for t in tags if t in GENDERS), None)
            if g:
                was = out.get(m.group(1))
                out[m.group(1)] = g if was in (None, g) else "mf"
    return out


def spanish_genders(src):
    out, word = {}, None
    fresh = False
    for line in lines(f"{src}/es-en.data"):
        if line == "_____":
            fresh = True
        elif fresh:
            word, fresh = line, False
        elif line.startswith("  g: "):
            g = {"m": "m", "f": "f", "mf": "mf", "mfbysense": "mf", "m; f": "mf"}.get(line[5:].strip())
            if g:
                was = out.get(word)
                out[word] = g if was in (None, g) else "mf"
    return out


def german_nouns(src):
    """Gender, plural and every case form of German nouns."""
    gender, plural, forms = {}, {}, collections.defaultdict(set)
    with open(f"{src}/german_nouns.csv", encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            w = row["lemma"]
            if not good(w):
                continue
            g = [row[c] for c in ("genus", "genus 1", "genus 2", "genus 3") if row.get(c) in ("m", "f", "n")]
            if g:
                gender.setdefault(w, "/".join(dict.fromkeys(g)))
            p = row.get("nominativ plural") or row.get("nominativ plural 1")
            if p and good(p):
                plural.setdefault(w, p)
            for k, v in row.items():
                if v and k and k.split(" ")[0] in ("nominativ", "genitiv", "dativ", "akkusativ") and good(v):
                    forms[w].add(v)
    return gender, plural, forms


PAIR = re.compile(r"^(.+?) \{([^}]{1,20})\}(?: \[([^\]]*)\])?(?: \((.*)\))? :: (.+)$")
CLOSE = {"[": "]", "{": "}", "(": ")"}


def pieces(text):
    """Split at the commas that aren't inside brackets or a /reading, romaji/."""
    out, now, shut = [], [], []
    for c in text:
        if shut and c == shut[-1]:
            shut.pop()
        elif c in CLOSE and not (shut and shut[-1] == "/"):
            shut.append(CLOSE[c])
        elif c == "/" and not shut:
            shut.append("/")
        elif c in ",;" and not shut:
            out.append("".join(now))
            now = []
            continue
        now.append(c)
    out.append("".join(now))
    return [p.strip() for p in out if p.strip()]


HAN = re.compile(r"^[\u3400-\u9fff\uf900-\ufaff]+$")


def translated(text, to):
    """The words of one translation line, each with what's said about it."""
    out = []
    for piece in pieces(text):
        notes = [n.strip() for n in re.findall(r"\[([^\]]*)\]", piece)]
        tags = re.findall(r"\{([^}]*)\}", piece)
        said = re.search(r"/([^/]*)/", piece)
        word = " ".join(re.sub(r"\[[^\]]*\]|\{[^}]*\}|/[^/]*/|\([^)]*\)", " ", piece).split())
        if not good(word) or len(word) > 50:
            continue
        entry = {"w": word}
        g = "".join(t for t in tags if t in ("m", "f", "n"))
        if g:
            entry["g"] = g
        if said:
            # Kana rather than romaji, when both are given.
            entry["r"] = clip(said.group(1).split(",")[0], 60)
        if "traditional" in notes and out and to == "zh" and len(word) == len(out[-1]["w"]):
            out[-1]["t"] = word
            continue
        notes = [n for n in notes if n not in ("simplified", "traditional")]
        if notes:
            entry["n"] = clip("; ".join(notes), 40)
        # "高興, 高兴 /gāoxìng/": the traditional form stands before the simplified one that has the reading.
        if to == "zh" and out and "r" in entry and "r" not in out[-1] and len(out[-1]["w"]) == len(word) and out[-1]["w"] != word and HAN.match(word) and HAN.match(out[-1]["w"]):
            entry["t"] = out.pop()["w"]
        if all(o["w"] != word for o in out):
            out.append(entry)
    return out[:8]


def translations(src, to):
    """English word to its translations by sense, from Wiktionary's tables: "bright {adj} (vivid) :: lebhaft"."""
    out = collections.defaultdict(list)
    for line in lines(f"{src}/pairs/en-{to}.txt"):
        m = PAIR.match(line)
        if m and good(m.group(1)) and len(out[m.group(1)]) < 8:
            words = translated(m.group(5), to)
            row = {**({"l": clip(m.group(4), 90)} if m.group(4) else {}), "w": words}
            if words and row not in out[m.group(1)]:
                out[m.group(1)].append(row)
    return {w: rows for w, rows in out.items() if rows}


def mythes(path):
    """A MyThes thesaurus: "word|2", then that many lines of "(part)|synonym|synonym"."""
    it = lines(path, "iso-8859-1")
    encoding = next(it).strip()
    it = lines(path, {"ISO8859-1": "iso-8859-1"}.get(encoding, "utf-8"))
    next(it)
    for head in it:
        word, _, n = head.rpartition("|")
        if not n.isdigit():
            continue
        groups = []
        for _ in range(int(n)):
            line = next(it, "")
            groups.append([w.strip() for w in line.split("|")[1:] if w.strip()])
        yield word, groups


def definitions(src):
    """Each concept's English meaning, by its interlingual id, and by WordNet 3.0's own number for the Cantonese."""
    out = {}
    with gzip.open(f"{src}/oewn.xml.gz") as f:
        for _, e in ElementTree.iterparse(f):
            if e.tag == "Synset":
                d = e.find("Definition")
                if d is not None and d.text and e.get("ili"):
                    out[e.get("ili")] = clip(d.text, 90)
            if e.tag in ("Synset", "LexicalEntry"):
                e.clear()
    return out


def concepts(path, tidy=lambda w: w):
    """A WordNet in another language: word to its concepts, concept to its words and interlingual id."""
    of, words, ili = collections.defaultdict(list), collections.defaultdict(list), {}
    for _, e in ElementTree.iterparse(path):
        if e.tag == "LexicalEntry":
            w = tidy(e.find("Lemma").get("writtenForm"))
            for s in e.findall("Sense"):
                if good(w) and s.get("synset") not in of[w]:
                    of[w].append(s.get("synset"))
                    words[s.get("synset")].append(w)
            e.clear()
        elif e.tag == "Synset":
            ili[e.get("id")] = e.get("ili")
            e.clear()
    return of, words, ili


class Thesaurus:
    """Groups of words for one thing, each kept once however many words lead to it."""

    def __init__(self, common=None):
        self.ids, self.groups, self.of = {}, [], collections.defaultdict(list)
        self.common = common or {}

    def add(self, word, label, words):
        words = sorted((w for w in dict.fromkeys([word, *words]) if good(w)), key=lambda w: self.common.get(w.lower(), 10 ** 6))
        mine = self.of[word]
        if len(words) < 2 or len(mine) >= MAX_GROUPS:
            return
        # The same words under another meaning add nothing.
        if any(set(words) <= set(self.groups[i]["w"]) for i in mine):
            return
        words = words[:MAX_GROUP]
        key = (label, *words)
        if key not in self.ids:
            self.ids[key] = len(self.groups)
            self.groups.append({**({"l": label} if label else {}), "w": words})
        mine.append(self.ids[key])

    def linked(self, path, meanings, tidy=lambda w: w):
        of, words, ili = concepts(path, tidy)
        for w, ids in of.items():
            for i in ids:
                self.add(w, meanings.get(ili.get(i), ""), words[i])

    def tables(self):
        return {"s": [(fold(w), w + "\t" + " ".join(map(str, ids))) for w, ids in self.of.items() if ids],
                "g": [(f"{i:06d}", dump(g)) for i, g in enumerate(self.groups)]}


# --- the languages ---

CLITICS = {
    "es": re.compile(r"(?:ndo|[aeiouáéíó]r|[aeoáéó]|[aeií]d|mos)(?:me|te|se|nos|os|lo|la|los|las|le|les)+$"),
    "it": re.compile(r"(?:ndo|[aeiou]r|to|ta|te|ti)(?:mi|ti|si|ci|vi|lo|la|li|le|ne|gli|me|te|se|ce|ve|glie)+$"),
}
WORDY = re.compile(r"[;,]")


def glosses(senses):
    """The plain English words a headword means: "house; home" gives both."""
    for n, s in enumerate(senses):
        for piece in WORDY.split(re.sub(r"\([^)]*\)", " ", s["d"])):
            piece = re.sub(r"^(?:to|a|an|the)\s+", "", " ".join(piece.split()).strip(" .!?:"))
            if piece and len(piece) <= 40 and piece.count(" ") <= 3 and not re.search(r"\b(?:of|form|spelling|inflection)\b", piece):
                yield n, piece


def foreign(src, lang, meanings):
    common = ranks(src, lang)
    sound = sounds(src, {"de": "de", "es": "es_ES", "fr": "fr_FR"}[lang]) if lang != "it" else {}
    plural, more = {}, {}
    if lang == "de":
        gender, plural, more = german_nouns(src)
    elif lang == "es":
        gender = spanish_genders(src)
    else:
        gender = genders(src, lang)
    far = 10 ** 6
    entries, forms, means = [], set(), collections.defaultdict(list)
    heads = set()
    for word, inflected, pos, senses in wiktionary(src, lang):
        heads.add(word)
        r = common.get(word.lower(), 0)
        entry = {"w": word, "p": pos}
        if pos in ("noun", "name") and gender.get(word):
            entry["g"] = gender[word]
        if pos == "noun" and plural.get(word):
            entry["n"] = plural[word]
        if sound.get(word):
            entry["i"] = sound[word]
        if r:
            entry["r"] = r
        entry["s"] = senses
        entries.append((fold(word), entry))
        for form in set(inflected) | (more.get(word, set()) if pos == "noun" else set()):
            # A verb with pronouns on its end is found by taking them off.
            if good(form) and form != word and (" " not in form or " " in word) and not (pos == "verb" and lang in CLITICS and CLITICS[lang].search(form) and len(inflected) > 60):
                forms.add((form, word))
        for n, g in glosses(senses):
            means[fold(g)].append((n, r or far, word, g, pos))
    entries.sort(key=lambda e: (e[0], e[1].get("r", far)))
    tables = {"w": [(k, dump(e)) for k, e in entries]}
    tables["f"] = [(fold(f), ("" if fold(f) == f else f) + "\t" + w) for f, w in forms]
    # First meanings before later ones, then the most used.
    tables["e"] = [(k, "\x1f".join(list(dict.fromkeys(w for _, _, w, _, _ in sorted(v, key=lambda x: (min(x[0], 2), x[1]))))[:40])) for k, v in means.items()]

    same = Thesaurus(common)
    if lang == "de":
        for w, groups in mythes(f"{src}/thesaurus/de.dat"):
            for g in groups:
                same.add(w, "", g)
    elif lang == "es":
        for w, groups in mythes(f"{src}/thesaurus/es.dat"):
            for g in groups:
                same.add(w, "", g)
    for name in {"fr": ["fr"], "it": ["it", "iwn"], "es": ["es"]}.get(lang, []):
        same.linked(f"{src}/omw/{name}.xml", meanings)
    if lang == "fr":
        for w, groups in mythes(f"{src}/thesaurus/fr.dat"):
            for g in groups:
                same.add(w, "", g)
    # Words with one and the same meaning in the dictionary are near each other too: thin thesauruses gain the most.
    for k, v in means.items():
        by_pos = collections.defaultdict(dict)
        for n, r, w, g, pos in sorted(v, key=lambda x: (x[0], x[1])):
            if n < 3 and r < far:
                by_pos[pos].setdefault(w, g)
        for pos, ws in by_pos.items():
            if 2 <= len(ws) <= 12:
                for w, g in ws.items():
                    if len(same.of[w]) < 5:
                        same.add(w, g, list(ws))
    tables.update(same.tables())
    return tables, {"headwords": len(heads), "forms": len(forms), "synonyms": len(tables["s"])}


def english(src):
    common = ranks(src, "en")
    members, text, examples, opposite, entries, sense_word = collections.defaultdict(list), {}, {}, collections.defaultdict(list), [], {}
    lesser = {}
    linked = collections.defaultdict(lambda: collections.defaultdict(list))
    with gzip.open(f"{src}/oewn.xml.gz") as f:
        for _, e in ElementTree.iterparse(f):
            if e.tag == "LexicalEntry":
                lemma = e.find("Lemma")
                w = lemma.get("writtenForm")
                said = {p.get("variety", ""): p.text for p in lemma.findall("Pronunciation") if p.text}
                ids = []
                for n, s in enumerate(e.findall("Sense")):
                    ids.append((s.get("id"), s.get("synset")))
                    lesser[w, s.get("synset")] = n > 1
                    members[s.get("synset")].append(w)
                    sense_word[s.get("id")] = w
                    for rel in s.findall("SenseRelation"):
                        if rel.get("relType") == "antonym":
                            opposite[s.get("id")].append(rel.get("target"))
                entries.append((w, lemma.get("partOfSpeech"), said.get("US") or said.get("") or next(iter(said.values()), ""), [x.get("writtenForm") for x in e.findall("Form")], ids))
                e.clear()
            elif e.tag == "Synset":
                d = e.find("Definition")
                text[e.get("id")] = d.text if d is not None and d.text else ""
                examples[e.get("id")] = [x.text for x in e.findall("Example") if x.text][:2]
                for rel in e.findall("SynsetRelation"):
                    if rel.get("relType") in ("similar", "hyponym", "hypernym", "also"):
                        linked[e.get("id")][rel.get("relType")].append(rel.get("target"))
                e.clear()
    names = {"n": "noun", "v": "verb", "a": "adjective", "s": "adjective", "r": "adverb"}
    rows, forms, heads = [], set(), set()
    far = 10 ** 6

    def close(i, p, same):
        """Words close to the ones for [i], which aren't its synonyms: the finer ones (stroll, for walk), the wider, and those beside it."""
        near = linked[i]
        if p in ("a", "s"):
            # A head word has the finer ones round it; one of those has the head, and the others round that.
            groups = [near["similar"], near["also"], [x for h in near["similar"] for x in linked[h]["similar"]] if p == "s" else []]
        else:
            groups = [near["hyponym"] + near["also"], near["hypernym"]] + ([[x for h in near["hypernym"] for x in linked[h]["hyponym"]]] if p == "v" else [])
        out = []
        for g in groups:
            # Names of people, places and kinds (Labrador) aren't words to write instead; nor are ones hardly anyone uses.
            found = {}
            for t in g:
                for x in members[t] if t != i else ():
                    if x not in same and x.islower() and common.get(x, far) < RARE and good(x):
                        found[x] = found.get(x, True) and lesser[x, t]
            # Words that mostly mean this before those that seldom do (to mouse is to walk, but hardly ever).
            out += [x for x in sorted(found, key=lambda x: (found[x], common[x])) if x not in out]
        return out[:MAX_CLOSE]
    for w, p, said, inflected, ids in entries:
        if not good(w):
            continue
        heads.add(w)
        senses = []
        for sid, i in ids[:MAX_SENSES]:
            s = {"d": clip(text.get(i, ""))}
            if examples.get(i):
                s["x"] = [clip(x, 140) for x in examples[i]]
            near = sorted((x for x in dict.fromkeys(members[i]) if x != w), key=lambda x: common.get(x.lower(), far))[:MAX_GROUP]
            if near:
                s["y"] = near
            beside = close(i, p, set(members[i]))
            if beside:
                s["z"] = beside
            against = list(dict.fromkeys(sense_word[t] for t in opposite.get(sid, []) if t in sense_word))
            if against:
                s["a"] = against[:8]
            if s["d"]:
                senses.append(s)
        r = common.get(w.lower(), 0)
        rows.append((fold(w), {"w": w, "p": names.get(p, p), **({"i": said.strip("/")} if said else {}), **({"r": r} if r else {}), "s": senses}))
        for x in inflected:
            if x and good(x) and x != w:
                forms.add((x, w))
    rows.sort(key=lambda e: e[0])
    words = collections.defaultdict(dict)
    for to in ("es", "de", "fr", "it", "ja", "zh"):
        for w, found in translations(src, to).items():
            words[w][to] = found
    tables = {
        "w": [(k, dump(e)) for k, e in rows],
        "f": [(fold(f), ("" if fold(f) == f else f) + "\t" + w) for f, w in forms],
        "t": [(fold(w), dump(t)) for w, t in words.items()],
    }
    return tables, {"headwords": len(heads), "forms": len(forms), "translated": len(words)}


def asian(src, lang, meanings):
    same = Thesaurus()
    if lang == "yue":
        # WordNet 3.0's numbers, which the Japanese one names its concepts by too: that gives their meanings.
        ili = concepts(f"{src}/omw/en30.xml")[2] if os.path.exists(f"{src}/omw/en30.xml") else {}
        by = {k.split("-", 2)[2]: v for k, v in ili.items()}
        of, words = collections.defaultdict(list), collections.defaultdict(list)
        for line in lines(f"{src}/cantown.tsv"):
            p = line.split("\t")
            if len(p) >= 3 and p[1] == "yue:lemma" and good(p[2]):
                of[p[2]].append(p[0])
                words[p[0]].append(p[2])
        for w, ids in of.items():
            for i in ids:
                same.add(w, meanings.get(by.get(i), ""), words[i])
    else:
        # "競走+する": the word without the mark of how it's used.
        same.linked(f"{src}/omw/{lang}.xml", meanings, lambda w: w.replace("+する", "する").split("+")[0])
    tables = same.tables()
    return tables, {"synonyms": len(tables["s"])}


def main(a):
    src, out = a[0], a[1]
    os.makedirs(out, exist_ok=True)
    meanings = definitions(src)
    for lang in a[2:] or ["en", "es", "de", "fr", "it", "ja", "zh", "yue"]:
        tables, said = english(src) if lang == "en" else foreign(src, lang, meanings) if lang in NAMES else asian(src, lang, meanings)
        path = f"{out}/{lang}.words"
        sizes = write(path, lang, tables)
        print(f"{lang}: {os.path.getsize(path):,} bytes, {said}, {sizes}")


if __name__ == "__main__":
    main(sys.argv[1:])
