# Learn › Code: exercise packs

The exercises SlothLlama's Learn › Code teaches from, one folder per language track. SlothLlama
only shows them; the tests run in Termux, through `tools/slothcode`, never inside the app.

## python/ (2.70)

40 practice exercises from [Exercism's Python track](https://github.com/exercism/python), in
nine concept modules, easiest first. The commit is pinned in `tools/slothcode/build_pack.py`.
Each exercise folder holds:

- the instructions, plus any introduction, Python notes and hints, as Exercism wrote them;
- the starting file (the stub);
- the unittest tests;
- `example.py`, an exemplar that passes them.

`PACK.json` lists the concepts in order and gives every file's SHA-256; `slothcode` checks a
test's hash before it runs it.

`LESSONS.json` (2.71) is ours, not Exercism's: one lesson per concept, written in
`tools/slothcode/lessons_python.py`. Each has a worked example labelled by step, three
predict-the-output questions, lines to put in order (with a line or two that don't belong), a
bug to find, and recall cards. `tools/slothcode/build_lessons.py` writes it, and proves every
claim by running the lesson's own snippets: an example prints what it says, each prediction's
answer is what the code prints, every order of the lines is tried and each that passes is
accepted, distractors and bugs fail, fixes pass. CI runs it with `--check`.

| Module | Exercises |
|---|---|
| Functions and control flow | two-fer, leap, raindrops, darts, collatz-conjecture |
| Strings and text | reverse-string, isogram, pangram, rna-transcription, rotational-cipher |
| Lists and sequences | resistor-color-duo, secret-handshake, flatten-array, sieve, list-ops |
| Dicts and sets | word-count, scrabble-score, anagram, etl, allergies |
| Errors and validation | isbn-verifier, luhn, phone-number, bob |
| Types and classes | clock, matrix, grade-school, high-scores, bank-account |
| State and recursion | matching-brackets, binary-search, run-length-encoding, sublist |
| Refactoring and clean APIs | markdown, dnd-character, bowling, ocr-numbers |
| Files, parsing and programs | tournament, grep, rest-api |

**Licence.** Exercism's Python track is MIT-licensed (`python/LICENSE-exercism.txt`), and each
exercise's `PACK.json` entry keeps Exercism's source and source URL. The files are copied byte
for byte, so their hashes match the pinned commit; git's whitespace check is off for this folder
(`.gitattributes`), as their Markdown uses trailing spaces for line breaks.

**What's checked, and when.**

- **When the pack is made.** `build_pack.py` only reads the checkout: it parses every test and
  example with `ast` and runs none of it. It refuses:
  - a test that imports anything but `unittest`, `unittest.mock`, `io`, `json` or its own
    exercise;
  - an example that imports beyond a short list of computation modules;
  - any `exec`, `eval`, `compile`, `__import__`, `open` (except in grep, which is about files),
    `os`, `sys`, `subprocess` or `socket`.
- **In CI** (`.github/workflows/learn-code.yml`, read-only, no secrets):
  - `--check` re-runs the policy and the hashes on what's committed;
  - the runner's own tests run;
  - `slothcode verify-pack` checks that every example passes all its tests and that no stub
    does. That's the proof that the tests test. The exception is markdown, a refactoring
    exercise (`"kind": "refactor"` in PACK.json): its starting file is messy code that already
    works, and the task is to tidy it while every test keeps passing. So its stub must pass too.

**Making it again** (only to move to a newer Exercism commit; change `TRACK_COMMIT` first):

    git clone https://github.com/exercism/python.git /tmp/exercism-python
    git -C /tmp/exercism-python checkout <TRACK_COMMIT>
    python3 -I tools/slothcode/build_pack.py /tmp/exercism-python
    python3 -I tools/slothcode/build_pack.py --check

Then review the diff like any other change.
