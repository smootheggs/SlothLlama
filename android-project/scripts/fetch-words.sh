#!/usr/bin/env bash
# (3.0.6) Builds the offline dictionaries of English, Spanish, German, French and Italian, and the thesauruses
# of all eight languages (assets/words), from pinned sources, each checked against its SHA-256 so a changed file
# stops the build:
#   Open English WordNet 2026 (CC BY 4.0): English words, meanings, examples, opposites.
#   Wiktionary (CC BY-SA 3.0 / GFDL), as extracted by Vuizur/Wiktionary-Dictionaries (the four other languages in
#     English), open-dsl-dict/wiktionary-dict (English into each, and genders) and doozan/spanish_data (genders).
#   german-nouns (CC BY-SA 4.0, from German Wiktionary): genders and plurals.
#   Open Multilingual Wordnet 2.0 and the Cantonese Wordnet (CC BY 4.0): synonyms, each wordnet under its own licence.
#   OpenThesaurus in German and Spanish, and the French thesaurus by F. Labbé (LGPL 2.1), from LibreOffice.
#   FrequencyWords (MIT, lists CC BY-SA 4.0) and ipa-dict (MIT): how common a word is, and how it sounds.
# All of it is read as data by scripts/build_words.py; nothing in it runs.
set -euo pipefail

VUIZUR=https://raw.githubusercontent.com/Vuizur/Wiktionary-Dictionaries/be0cfb8d614470bc8b9d9006ddff8b921cd5c2e3
DSL=https://raw.githubusercontent.com/open-dsl-dict/wiktionary-dict/74c2c11f3398606ef334dd6d0d3ecb9555a44faf
OFFICE=https://raw.githubusercontent.com/LibreOffice/dictionaries/79195b017e6d70151337856c59e7d13d311d6630
DOOZAN=https://raw.githubusercontent.com/doozan/spanish_data/d23e4048b98f58fa75da92aa44295af418c31cd6
CANTO=https://raw.githubusercontent.com/lmorgadodacosta/CantoneseWN/6434cbc1d692d3061266352aa223a8df4a9c883e
FREQ=https://raw.githubusercontent.com/hermitdave/FrequencyWords/525f9b560de45753a5ea01069454e72e9aa541c6
IPA=https://raw.githubusercontent.com/open-dict-data/ipa-dict/972cd67dd5f96bc5660e28070cde26e3928abcd7
OEWN=https://github.com/globalwordnet/english-wordnet/releases/download/2026-edition
OMW=https://github.com/omwn/omw-data/releases/download/v2.0
NOUNS=https://files.pythonhosted.org/packages/3f/e5/466f9559d9b2a413a1f5de3dac398d36ddafd1abfaa942660277234dc8e1

# <sha256> <where it goes> <url>
SOURCES="
be50dc11319ddfa8fa51ec33b8fe0e9283bff0bcce90f4f159415cee5055d2f6 wiktionary/de.tsv $VUIZUR/German-English%20Wiktionary%20dictionary.tsv
257534ae13b3c44efe295cac8a99480df9e276d73ab9883fef9941064b6a97d3 wiktionary/es.tsv $VUIZUR/Spanish-English%20Wiktionary%20dictionary.tsv
b1e0eb3ae60ac9145c01bf5195a9fd1a3021a9d03770ac4e82d754ef93215a7f wiktionary/fr.tsv $VUIZUR/French-English%20Wiktionary%20dictionary.tsv
ffd074433c5b4e020e98ca2d18b2ac20dcd5fd356b39c1b76be564a95fd57b53 wiktionary/it.tsv $VUIZUR/Italian-English%20Wiktionary%20dictionary.tsv
8204c6edc0a5f9966c7a74d1e3a33242bde26e172b834db3c6cd39203ec43f67 pairs/fr-en.txt $DSL/src/fr-en-enwiktionary.txt
713cf589ddeb629d28bef33b23ae2a3e4e85261e549cef6908c361ece5ccff8e pairs/it-en.txt $DSL/src/it-en-enwiktionary.txt
2abb73d05d79f61ed270e6dfc217e2dff733d3a777589093b5dc5b4bb7a5f55b pairs/en-es.txt $DSL/src/en-es-enwiktionary.txt
c4d17b411a279ce91de5a0bbecd77969934db2bbaf3b0fce9d8f8c38c0b2082c pairs/en-de.txt $DSL/src/en-de-enwiktionary.txt
cf95f8fbe82a23d81297593878dc46b78fe78671814098ff68abc78186f053a7 pairs/en-fr.txt $DSL/src/en-fr-enwiktionary.txt
8274e7af607c10b0f605d9db2e16205ca905d7ce63a9957464327d1f7f758dd1 pairs/en-it.txt $DSL/src/en-it-enwiktionary.txt
400c2323cf3ddcf92f0f7ab0149d518cce1da2eb24e7a8d03ebc6535d0270e00 pairs/en-ja.txt $DSL/src/en-ja-enwiktionary.txt
aef252b9ef75d6fb09b4de56d0076dcbf5c05ab87cca95030381988ba8e92e21 pairs/en-zh.txt $DSL/src/en-cmn-enwiktionary.txt
cae18340c59738350b8abe7d7822edb76a8f26d177c3f7cdc68fb0187ca25693 thesaurus/de.dat $OFFICE/de/th_de_DE_v2.dat
ee0b7ad7dfede636aa5d5509cbbcbab59bef4cb8cbdff01f9528b15bd139b889 thesaurus/es.dat $OFFICE/es/th_es_v2.dat
52efa736c37f98d7f0abfe5dd4345b6f712880ca0ca664c15a8168d9475a0b46 thesaurus/fr.dat $OFFICE/fr_FR/dictionaries/thes_fr.dat
405accab10106f6d09152f2f5865ec3545fbcf40817b5416b4b99a077f303a87 licences/lgpl-de $OFFICE/de/README_thesaurus.txt
874580e808ffd19bd28b9b6bddc3c1c1b691fd092287cc26bacf29060a0faa83 licences/lgpl-es $OFFICE/es/README_th_es.txt
431a690c5be7741eeaa0e9654aeb75ed2b0af337492e622e8393d090b4612b3e licences/lgpl-fr $OFFICE/fr_FR/dictionaries/README_thes_fr.txt
3ed3e38fc545ee0d0d2492e1c2e6fa971c60f1964defd33fcc24bb5bbecb94af es-en.data $DOOZAN/es-en.data
315214d9113ae8ede3d8b28e972e3be0530660c0efb0eed3258eb3311a0b5d34 cantown.tsv $CANTO/cantown.tsv
5351ff405b1126ef555791dd4d9798a48e3e9a501a9fc481a9da957752cfb458 freq/en.txt $FREQ/content/2018/en/en_50k.txt
dcff3ad4316192f4dc4ff7d26e637c6ff314ef1ca0f3f720c5649018a71056c0 freq/es.txt $FREQ/content/2018/es/es_50k.txt
d9e50546fd7e8b6fe6542a2b33c51d1331092b2a3916ec09f80d97856068705b freq/de.txt $FREQ/content/2018/de/de_50k.txt
f81f7c570b6433764da99aa30f4dfb08d81c5926301377b709af23a13b1f9596 freq/fr.txt $FREQ/content/2018/fr/fr_50k.txt
bb96cdcb56d28342c1e909db6b2525448b7767136b7e86a2ccc649a1be66fc19 freq/it.txt $FREQ/content/2018/it/it_50k.txt
e08d916cc953f85f7dfa0df530f6d7931f14ce804d053602662d8649b5fac829 licences/freq $FREQ/LICENSE
d36d11dbcc226468a22f0fb3a0794ee0ce142bf277e26e517a8bfd0de1ec2653 ipa/de.txt $IPA/data/de.txt
5c1f7afc5afcf8083075430fbd31d293d2ab272c78c92a739acc5a5f05caf4b4 ipa/es_ES.txt $IPA/data/es_ES.txt
4b4133e294dd3f49f98fcb02bbce1da3f1ed481d7c768e8b4ed93936464dc4cf ipa/fr_FR.txt $IPA/data/fr_FR.txt
2c6a7e4c71f834a8fc0114fa4f65ca85e80bc4b4dc7ed08746963a09a7b0d177 licences/ipa $IPA/LICENSE
4be64823834af267cb311995bcd46fca7a64f1c7d5b5f21c3fd747f78b861c5c oewn.xml.gz $OEWN/english-wordnet-2026.xml.gz
c369a2ad773a31e182ac4cc753132fa7c31ad423586d6783bacce08090cb8d7d omw.tar.xz $OMW/omw-2.0.tar.xz
0f113c59ea331aae750bc03c7b6c7217bae975c6677b4df8d8932093093f509f german_nouns.whl $NOUNS/german_nouns-1.2.5-py3-none-any.whl
"

PROJECT="$(cd "$(dirname "$0")/.." && pwd)"
SCRIPT="$PROJECT/scripts/build_words.py"
OUT="$PROJECT/app/src/main/assets/words"
STAMP="$OUT/PINNED"
WANT="$(cat "$SCRIPT" "$0" | sha256sum | cut -d' ' -f1)"

if [ -f "$OUT/en.words" ] && [ "$(cat "$STAMP" 2>/dev/null)" = "$WANT" ]; then
  echo "Dictionaries already built: $OUT"
  exit 0
fi

WORK="$(mktemp -d)"
trap 'rm -rf -- "$WORK"' EXIT
while read -r sha file url; do
  [ -n "$sha" ] || continue
  mkdir -p "$WORK/in/$(dirname "$file")"
  curl -fsSL --retry 3 -o "$WORK/in/$file" "$url"
  got="$(sha256sum "$WORK/in/$file" | cut -d' ' -f1)"
  [ "$got" = "$sha" ] || { echo "::error::$file isn't the pinned file (SHA-256 $got, expected $sha)"; exit 1; }
done <<<"$SOURCES"

# Only the files named come out of the archives, each to the name it's given here.
python3 -I - "$WORK/in" <<'PY'
import os, re, shutil, sys, tarfile, zipfile
home = sys.argv[1]
os.makedirs(home + "/omw"); os.makedirs(home + "/licences", exist_ok=True)
LIMIT = 400 * 1024 * 1024
names = {"es": "es", "it": "it", "iwn": "iwn", "fr": "fr", "ja": "ja", "cmn": "zh", "en": "en30"}
with tarfile.open(home + "/omw.tar.xz") as t:
    for m in t:
        found = re.fullmatch(r"omw-2\.0/omw-(\w+)/(omw-\w+\.xml|LICENSE)", m.name)
        if not found or found[1] not in names or not m.isfile():
            continue
        if m.size > LIMIT:
            sys.exit("::error::%s is too big" % m.name)
        to = "/licences/omw-" + found[1] if found[2] == "LICENSE" else "/omw/" + names[found[1]] + ".xml"
        with open(home + to, "wb") as f:
            shutil.copyfileobj(t.extractfile(m), f)
with zipfile.ZipFile(home + "/german_nouns.whl") as z:
    for name, to in (("german_nouns/nouns.csv", "/german_nouns.csv"), ("german_nouns-1.2.5.dist-info/LICENSE", "/licences/cc-by-sa-4.0")):
        if z.getinfo(name).file_size > LIMIT:
            sys.exit("::error::%s is too big" % name)
        with z.open(name) as src, open(home + to, "wb") as f:
            shutil.copyfileobj(src, f)
PY

python3 -I "$SCRIPT" "$WORK/in" "$WORK/out"

# What each part is, then the licences that ask to come with it, in full.
python3 -I - "$WORK/in/licences" "$WORK/out/LICENCES.txt" <<'PY'
import html, re, sys
home, out = sys.argv[1:3]
NOTICE = """The dictionaries and thesauruses of SlothLlama are made from these, changed by its scripts/build_words.py (put together by word, shortened, and stored in a form of its own):

Open English WordNet 2026, by the Open English WordNet community, from Princeton WordNet: CC BY 4.0. https://github.com/globalwordnet/english-wordnet
Wiktionary, by its contributors: CC BY-SA 3.0 and GFDL. https://en.wiktionary.org
  as extracted by Vuizur (Wiktionary-Dictionaries, with kaikki.org's data), by Matthias Buchmeier and the Open DSL Dictionary Project (wiktionary-dict), and by doozan (spanish_data)
German nouns, by gambolputty, from German Wiktionary: CC BY-SA 4.0. https://github.com/gambolputty/german-nouns
OpenThesaurus, by Daniel Naber and contributors (German), and by Marcelo Garrone and contributors (Spanish): LGPL 2.1
Dictionnaire des synonymes francais myThes, by Frederic Labbe: LGPL 2.1 or later
Open Multilingual Wordnet 2.0, by Francis Bond and others. https://omwn.org
  Spanish: Multilingual Central Repository 3.0 (CC BY 3.0). French: WOLF (CeCILL-C). Italian: MultiWordNet (CC BY 3.0) and ItalWordNet (ODC-BY 1.0). Japanese: Japanese WordNet, NICT. Chinese: Chinese Open WordNet
The Cantonese Wordnet, by Joanna Ut-Seong Sio and Luis Morgado da Costa: CC BY 4.0. https://github.com/lmorgadodacosta/CantoneseWN
FrequencyWords, by Hermit Dave, from OpenSubtitles 2018: MIT (code), CC BY-SA 4.0 (lists). https://github.com/hermitdave/FrequencyWords
ipa-dict, by the Open Dictionary Data project: MIT. https://github.com/open-dict-data/ipa-dict

The Creative Commons licences are at https://creativecommons.org/licenses/ (by/3.0, by/4.0, by-sa/3.0, by-sa/4.0). The sources themselves are at the addresses in scripts/fetch-words.sh, each at the version used. The licences that ask to be passed on in full follow.
"""
parts = [NOTICE]
for title, name in (("LGPL 2.1 (the German, Spanish and French thesauruses)", "lgpl-de"), ("Spanish thesaurus", "lgpl-es"), ("French thesaurus", "lgpl-fr"),
                    ("Spanish wordnet (MCR)", "omw-es"), ("French wordnet (WOLF)", "omw-fr"), ("Italian wordnet (MultiWordNet)", "omw-it"), ("Italian wordnet (ItalWordNet)", "omw-iwn"),
                    ("Japanese WordNet", "omw-ja"), ("Chinese Open WordNet", "omw-cmn"), ("Princeton WordNet 3.0", "omw-en"), ("FrequencyWords", "freq"), ("ipa-dict", "ipa")):
    raw = open(f"{home}/{name}", "rb").read()
    try:
        text = raw.decode("utf-8")
    except UnicodeDecodeError:
        text = raw.decode("iso-8859-1")
    if text.lstrip().lower().startswith("<!doctype html"):
        text = html.unescape(re.sub(r"<[^>]*>", "", re.sub(r"(?s)<(style|head)\b.*?</\1>", "", text)))
    parts.append("\n" + "=" * 60 + "\n" + title + "\n" + "=" * 60 + "\n\n" + re.sub(r"\n{3,}", "\n\n", text).strip() + "\n")
open(out, "w", encoding="utf-8").write("".join(parts))
PY

rm -rf "$OUT"
mkdir -p "$OUT"
mv "$WORK"/out/*.words "$WORK/out/LICENCES.txt" "$OUT/"
echo "$WANT" > "$STAMP"
echo "Dictionaries ready: $OUT"
