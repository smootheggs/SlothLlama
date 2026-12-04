#!/usr/bin/env python3
"""
(1.95) Builds assets/atlas/demonyms.json: what each country's people are called, as words the
Sloth Express can look for in a headline ("Venezuelan", "venezolano", "vénézuélien").

Inputs, read here as data only:
  countries.json  mledoze/countries (github.com/mledoze/countries) at commit
                  5d15c0ff8c87ef2f1f8e944093522d4b2de2dd5b, SHA-256
                  c48c0d479fc71799c8f5b1b1a6eee4a4a6a86f626c29b9db62b542bf1b8d8741.
                  Open Database License (ODbL) 1.0: English and French demonyms are taken from it.
  SPANISH below   Spanish demonyms, written for SlothLlama (masculine singular; the other forms
                  are made from it).

Output, by ISO 3166 alpha-3 code: {"en": [...], "fr": [...], "es": [...]}, each a list of words
or stems (a stem ends in "*" and takes its endings: "venezolan*" is venezolano, venezolana,
venezolanos, venezolanas). The output is a database derived from mledoze/countries, so it is
under the ODbL too (assets/atlas/LICENSE-countries-ODbL.txt).

Usage: build_demonyms.py <countries.json> <out demonyms.json>
"""
import hashlib, json, sys

PINNED = "c48c0d479fc71799c8f5b1b1a6eee4a4a6a86f626c29b9db62b542bf1b8d8741"

SPANISH = {
    "ARG": "argentino", "BOL": "boliviano", "BRA": "brasileño", "CHL": "chileno", "COL": "colombiano",
    "CRI": "costarricense", "CUB": "cubano", "DOM": "dominicano", "ECU": "ecuatoriano", "SLV": "salvadoreño",
    "GTM": "guatemalteco", "HND": "hondureño", "MEX": "mexicano", "NIC": "nicaragüense", "PAN": "panameño",
    "PRY": "paraguayo", "PER": "peruano", "PRI": "puertorriqueño", "URY": "uruguayo", "VEN": "venezolano",
    "ESP": "español", "GNQ": "ecuatoguineano", "USA": "estadounidense", "CAN": "canadiense", "HTI": "haitiano",
    "JAM": "jamaicano", "GBR": "británico", "IRL": "irlandés", "FRA": "francés", "DEU": "alemán",
    "ITA": "italiano", "PRT": "portugués", "NLD": "neerlandés", "BEL": "belga", "CHE": "suizo",
    "AUT": "austriaco", "SWE": "sueco", "NOR": "noruego", "DNK": "danés", "FIN": "finlandés",
    "GRC": "griego", "POL": "polaco", "UKR": "ucraniano", "RUS": "ruso", "TUR": "turco",
    "CHN": "chino", "JPN": "japonés", "KOR": "surcoreano", "PRK": "norcoreano", "TWN": "taiwanés",
    "HKG": "hongkonés", "IND": "indio", "PAK": "pakistaní", "IRN": "iraní", "IRQ": "iraquí",
    "ISR": "israelí", "PSE": "palestino", "SAU": "saudí", "SYR": "sirio", "LBN": "libanés",
    "JOR": "jordano", "EGY": "egipcio", "MAR": "marroquí", "DZA": "argelino", "NGA": "nigeriano",
    "ZAF": "sudafricano", "ETH": "etíope", "KEN": "keniano", "AUS": "australiano", "NZL": "neozelandés",
    "VNM": "vietnamita", "THA": "tailandés", "PHL": "filipino", "IDN": "indonesio", "MYS": "malasio",
    "SGP": "singapurense", "AFG": "afgano",
}

def strip_accent_last(s):
    return s.replace("é", "e").replace("á", "a").replace("í", "i").replace("ó", "o").replace("ú", "u")

# A stem ("venezolan*") only where six letters or more come before the ending: a shorter one
# would take other words too ("chin*" would take Chinatown, "indi*" Indiana).
STEM = 6

def spanish_forms(m):
    """The forms to look for, as a stem where it's long enough to be safe."""
    if m.endswith("o"):
        stem = m[:-1]
        return [stem + "*"] if len(stem) >= STEM else [m, stem + "a", m + "s", stem + "as"]
    if m.endswith("és") or m.endswith("án"):  # francés: francesa, franceses; alemán: alemana, alemanes
        base = strip_accent_last(m)
        return [m, base + "a", base + "es", base + "as"]
    if m.endswith("ol"):  # español
        return [m, m + "a", m + "es", m + "as"]
    if m.endswith("í"):  # iraní: iraníes, iranís
        return [m, m + "es", m + "s"]
    return [m, m + "s"]  # belga, costarricense, etíope, vietnamita

def plural_en(w):
    if w.endswith(("ese", "ss", "ch", "sh", "s")):
        return None
    return w + "s"

# Shorter English names people use beside the long ones (never "US", which is also "us").
ENGLISH_ALSO = {"SAU": ["Saudi", "Saudis"], "GBR": ["Briton", "Britons"], "HKG": ["Hongkonger", "Hongkongers"]}

def parts(w):
    """"Antiguan, Barbudan" names two peoples: each is a word of its own."""
    return [p.strip() for p in w.split(",") if p.strip()] if w else []

def english_forms(m, f, also=()):
    out = []
    for w in parts(m) + parts(f) + list(also):
        if w and w not in out:
            out.append(w)
            p = plural_en(w)
            if p and p not in out:
                out.append(p)
    return out

def french_forms(m, f):
    ms, fs = parts(m), parts(f)
    if len(ms) != 1 or len(fs) != 1:
        return list(dict.fromkeys(w for pair in zip(ms, fs + ms[len(fs):]) for w in pair))
    m, f = ms[0], fs[0]
    if f.startswith(m) and len(m) >= STEM:
        return [m + "*"]
    return [w for w in dict.fromkeys([m, f, m + "s", f + "s"]) if w]

def main(src, out):
    raw = open(src, "rb").read()
    got = hashlib.sha256(raw).hexdigest()
    if got != PINNED:
        sys.exit(f"countries.json isn't the pinned file: {got}")
    countries = json.loads(raw)
    d = {}
    for c in countries:
        a3 = c.get("cca3")
        if not a3 or len(a3) != 3:
            continue
        dem = c.get("demonyms") or {}
        entry = {}
        en = dem.get("eng") or {}
        if en.get("m"):
            entry["en"] = english_forms(en.get("m", "").strip(), en.get("f", "").strip(), ENGLISH_ALSO.get(a3, ()))
        fr = dem.get("fra") or {}
        if fr.get("m"):
            entry["fr"] = french_forms(fr.get("m", "").strip(), fr.get("f", "").strip())
        if a3 in SPANISH:
            entry["es"] = spanish_forms(SPANISH[a3])
        if entry:
            d[a3] = entry
    missing = sorted(set(SPANISH) - set(d))
    for a3 in missing:
        d[a3] = {"es": spanish_forms(SPANISH[a3])}
    doc = {
        "format": "slothllama-demonyms", "v": 1,
        "source": "mledoze/countries 5d15c0ff (ODbL 1.0); Spanish written for SlothLlama",
        "d": dict(sorted(d.items())),
    }
    with open(out, "w", encoding="utf-8") as f:
        json.dump(doc, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    print(f"{len(d)} countries → {out}")

if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
