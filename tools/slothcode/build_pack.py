#!/usr/bin/env python3
"""Builds learn-code/python from a checkout of Exercism's Python track at a pinned commit.

Usage, from the repository root (run with -I, so nothing in the checkout can shadow a module):

    git clone https://github.com/exercism/python.git /tmp/exercism-python
    git -C /tmp/exercism-python checkout 01871d023532e390f3daf43b215ada2789c4e72c
    python3 -I tools/slothcode/build_pack.py /tmp/exercism-python
    python3 -I tools/slothcode/build_pack.py --check     (what CI runs: the committed pack)

The checkout is read as data and never run: each file is parsed with `ast`, and a test or
example that imports or calls anything outside the policy below stops the build. What comes out
is committed, so a change to it shows up in review. Every file's SHA-256 goes into PACK.json,
and the runner checks them before it uses a test.
"""
import ast
import hashlib
import json
import os
import shutil
import subprocess
import sys

TRACK_REPO = "https://github.com/exercism/python"
TRACK_COMMIT = "01871d023532e390f3daf43b215ada2789c4e72c"
PACK_VERSION = 1
OUT = os.path.join("learn-code", "python")

# Nine concept modules, easiest first; the order inside each is the order to do them in.
CONCEPTS = [
    ("functions", "Functions and control flow", ["two-fer", "leap", "raindrops", "darts", "collatz-conjecture"]),
    ("strings", "Strings and text", ["reverse-string", "isogram", "pangram", "rna-transcription", "rotational-cipher"]),
    ("lists", "Lists and sequences", ["resistor-color-duo", "secret-handshake", "flatten-array", "sieve", "list-ops"]),
    ("dicts", "Dicts and sets", ["word-count", "scrabble-score", "anagram", "etl", "allergies"]),
    ("errors", "Errors and validation", ["isbn-verifier", "luhn", "phone-number", "bob"]),
    ("classes", "Types and classes", ["clock", "matrix", "grade-school", "high-scores", "bank-account"]),
    ("state", "State and recursion", ["matching-brackets", "binary-search", "run-length-encoding", "sublist"]),
    ("refactoring", "Refactoring and clean APIs", ["markdown", "dnd-character", "bowling", "ocr-numbers"]),
    ("programs", "Files, parsing and programs", ["tournament", "grep", "rest-api"]),
]

# Refactoring exercises: the starting file already works (it passes every test) and the task is
# to make it readable while it keeps passing. Any other exercise's stub must fail its tests.
REFACTOR = {"markdown"}

# What a test may import, besides the exercise's own module.
TEST_IMPORTS = {"unittest", "unittest.mock", "io", "json"}
# What an example (the exemplar) may import: the standard library's plain-computation modules.
EXAMPLE_IMPORTS = {"collections", "itertools", "functools", "json", "math", "random", "re", "string",
                   "threading", "typing", "dataclasses", "enum", "operator", "datetime"}
# Calls that are never in a test or an example; open() only where the exercise is about files.
BANNED_CALLS = {"exec", "eval", "compile", "__import__", "breakpoint", "input"}
OPEN_ALLOWED = {"grep"}
# Names that reach outside the process, as module roots.
BANNED_ROOTS = {"os", "sys", "subprocess", "socket", "shutil", "pathlib", "importlib", "ctypes", "urllib",
                "http", "pickle", "marshal", "builtins", "multiprocessing", "signal", "asyncio"}

DOCS = ["introduction.md", "instructions.md", "instructions.append.md", "hints.md"]
MAX_FILE = 256 * 1024


def check(path: str, allowed: set, own: str, slug: str) -> None:
    text = open(path, encoding="utf-8").read()
    tree = ast.parse(text, filename=path)
    for n in ast.walk(tree):
        if isinstance(n, ast.Import):
            for a in n.names:
                if a.name not in allowed and a.name != own:
                    sys.exit(f"{path}: imports {a.name}")
        elif isinstance(n, ast.ImportFrom):
            if n.level or (n.module not in allowed and n.module != own):
                sys.exit(f"{path}: imports from {n.module}")
        elif isinstance(n, ast.Call) and isinstance(n.func, ast.Name):
            if n.func.id in BANNED_CALLS or (n.func.id == "open" and slug not in OPEN_ALLOWED):
                sys.exit(f"{path}: calls {n.func.id}()")
        elif isinstance(n, ast.Name) and n.id in BANNED_ROOTS:
            sys.exit(f"{path}: uses {n.id}")
        elif isinstance(n, ast.Attribute) and n.attr.startswith("__") and n.attr not in {"__init__", "__name__", "__eq__"}:
            sys.exit(f"{path}: reaches {n.attr}")


def sha(path: str) -> str:
    return hashlib.sha256(open(path, "rb").read()).hexdigest()


def main(checkout: str) -> None:
    head = subprocess.run(["git", "-C", checkout, "rev-parse", "HEAD"], capture_output=True, text=True, check=True).stdout.strip()
    if head != TRACK_COMMIT:
        sys.exit(f"{checkout} is at {head}, not the pinned {TRACK_COMMIT}")
    practice = os.path.join(checkout, "exercises", "practice")
    if os.path.isdir(OUT):
        shutil.rmtree(OUT)
    os.makedirs(OUT)
    shutil.copyfile(os.path.join(checkout, "LICENSE"), os.path.join(OUT, "LICENSE-exercism.txt"))
    exercises = []
    order = 0
    for concept_id, _, slugs in CONCEPTS:
        for slug in slugs:
            src = os.path.join(practice, slug)
            meta = json.load(open(os.path.join(src, ".meta", "config.json"), encoding="utf-8"))
            files = meta["files"]
            (solution,), (test,), (example,) = files["solution"], files["test"], files["example"]
            own = solution[:-3]
            for f in (solution, test, example):
                if "/" in f.replace(".meta/", "", 1) or ".." in f or not f.endswith(".py"):
                    sys.exit(f"{slug}: odd file name {f}")
            check(os.path.join(src, test), TEST_IMPORTS, own, slug)
            check(os.path.join(src, example), EXAMPLE_IMPORTS, own, slug)
            dst = os.path.join(OUT, slug)
            os.makedirs(dst)
            says_refactor = "refactoring exercise" in open(os.path.join(src, ".docs", "instructions.md"), encoding="utf-8").read().lower()
            if says_refactor != (slug in REFACTOR):
                sys.exit(f"{slug}: its instructions {'say' if says_refactor else 'do not say'} it's a refactoring exercise; update REFACTOR")
            entry = {
                "slug": slug, "concept": concept_id, "order": order, "module": own,
                "kind": "refactor" if slug in REFACTOR else "practice",
                "blurb": meta.get("blurb", ""), "source": meta.get("source", ""), "source_url": meta.get("source_url", ""),
                "files": {"solution": solution, "test": test, "example": "example.py", "docs": []},
                "sha256": {},
            }
            pairs = [(solution, solution), (test, test), (example, "example.py")]
            pairs += [(os.path.join(".docs", d), d) for d in DOCS if os.path.isfile(os.path.join(src, ".docs", d))]
            for rel, name in pairs:
                p = os.path.join(src, rel)
                if os.path.islink(p) or os.path.getsize(p) > MAX_FILE:
                    sys.exit(f"{p}: a link or too big")
                shutil.copyfile(p, os.path.join(dst, name))
                entry["sha256"][name] = sha(os.path.join(dst, name))
                if name.endswith(".md"):
                    entry["files"]["docs"].append(name)
            exercises.append(entry)
            order += 1
    pack = {
        "format": "slothcode-pack", "v": PACK_VERSION, "track": "python",
        "source": {"repo": TRACK_REPO, "commit": TRACK_COMMIT, "licence": "MIT", "licence_file": "LICENSE-exercism.txt"},
        "runtime": {"python": ">=3.10"},
        "concepts": [{"id": c, "title": t, "exercises": s} for c, t, s in CONCEPTS],
        "exercises": exercises,
    }
    with open(os.path.join(OUT, "PACK.json"), "w", encoding="utf-8") as f:
        json.dump(pack, f, indent=1, ensure_ascii=False, sort_keys=True)
        f.write("\n")
    print(f"{OUT}: {len(exercises)} exercises from {TRACK_COMMIT[:12]}")


def check_committed() -> None:
    """The committed pack, as CI sees it: every file PACK.json names is there, matches its SHA-256
    and nothing else is; every test and example still passes the import and call policy."""
    pack = json.load(open(os.path.join(OUT, "PACK.json"), encoding="utf-8"))
    if pack.get("format") != "slothcode-pack" or pack["source"]["commit"] != TRACK_COMMIT:
        sys.exit("PACK.json isn't the pinned pack")
    # LESSONS.json is ours, not Exercism's: build_lessons.py writes and checks it.
    named = {"PACK.json", "LICENSE-exercism.txt", "LESSONS.json"}
    for e in pack["exercises"]:
        d = os.path.join(OUT, e["slug"])
        for name, want in e["sha256"].items():
            p = os.path.join(d, name)
            if os.path.islink(p) or sha(p) != want:
                sys.exit(f"{p} doesn't match PACK.json")
            named.add(os.path.join(e["slug"], name))
        if e.get("kind") != ("refactor" if e["slug"] in REFACTOR else "practice"):
            sys.exit(f"{e['slug']}: kind {e.get('kind')!r} isn't what build_pack.py says")
        own = e["files"]["solution"][:-3]
        check(os.path.join(d, e["files"]["test"]), TEST_IMPORTS, own, e["slug"])
        check(os.path.join(d, e["files"]["example"]), EXAMPLE_IMPORTS, own, e["slug"])
    found = {os.path.relpath(os.path.join(r, f), OUT) for r, _, fs in os.walk(OUT) for f in fs}
    if found != named:
        sys.exit(f"files PACK.json doesn't name: {sorted(found - named)[:5]}; missing: {sorted(named - found)[:5]}")
    print(f"{OUT}: {len(pack['exercises'])} exercises match PACK.json and the policy")


if __name__ == "__main__":
    if len(sys.argv) == 2 and sys.argv[1] == "--check":
        check_committed()
    elif len(sys.argv) == 2:
        main(sys.argv[1])
    else:
        sys.exit(__doc__)
