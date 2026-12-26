#!/usr/bin/env python3
"""Builds learn-code/python/LESSONS.json from lessons_python.py, proving every claim on the way.

    python3 -I tools/slothcode/build_lessons.py           write LESSONS.json
    python3 -I tools/slothcode/build_lessons.py --check   what CI runs: the committed file is what
                                                          this would write, and every claim holds

The snippets are this repository's own lesson code (nothing from outside), run here with a time
limit each:
  - an example prints exactly its output (and a refactoring's "before" prints the same);
  - each prediction's answer is what its code really prints;
  - the lines in order pass their check; every other order of the same lines is tried too, and
    each one that also passes is accepted (so a learner isn't marked wrong for a right answer);
    a distractor in its place fails;
  - a bug fails its check, and the fixed line makes it pass;
  - every lesson's concept is in the pack, in the pack's order, and card ids are unique.
"""
import contextlib
import io
import itertools
import json
import os
import signal
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import build_pack  # noqa: E402  (CONCEPTS: the pack's order)
import lessons_python  # noqa: E402

OUT = os.path.join("learn-code", "python", "LESSONS.json")
FORMAT = "slothcode-lessons"
VERSION = 1
LIMIT_S = 2.0
MAX_PARSONS_LINES = 8
CARD_KINDS = {"recall", "predict", "bug", "produce"}


class Slow(Exception):
    pass


def _alarm(signum, frame):
    raise Slow()


def run(code: str) -> tuple:
    """(printed text, the exception or None), with a time limit."""
    out = io.StringIO()
    signal.signal(signal.SIGALRM, _alarm)
    signal.setitimer(signal.ITIMER_REAL, LIMIT_S)
    err = None
    try:
        with contextlib.redirect_stdout(out):
            exec(compile(code, "<lesson>", "exec"), {"__name__": "__lesson__"})
    except BaseException as e:  # SyntaxError, AssertionError, RecursionError, Slow…
        if isinstance(e, KeyboardInterrupt):
            raise
        err = e
    finally:
        signal.setitimer(signal.ITIMER_REAL, 0)
    return out.getvalue(), err


def passes(code: str, check: str) -> bool:
    _, err = run(code + "\n\n" + check + "\n")
    return err is None


def printed(where: str, code: str) -> str:
    text, err = run(code)
    if err is not None:
        sys.exit(f"{where}: raised {type(err).__name__}: {err}")
    return text.rstrip("\n")


def lines_of(lines: list) -> str:
    return "\n".join("    " * l["indent"] + l["text"] for l in lines)


def build() -> dict:
    concepts = [c for c, _, _ in build_pack.CONCEPTS]
    lessons = lessons_python.LESSONS
    if [l["concept"] for l in lessons] != concepts:
        sys.exit("lessons_python.py: one lesson per concept, in the pack's order")
    ids = set()
    out = []
    for l in lessons:
        name = l["concept"]
        ex = l["example"]
        got = printed(f"{name} example", ex["code"])
        if got != ex["output"]:
            sys.exit(f"{name} example prints {got!r}, not {ex['output']!r}")
        if "before" in ex and printed(f"{name} before", ex["before"]) != ex["output"]:
            sys.exit(f"{name}: the code before the refactor prints something else")
        n = ex["code"].count("\n") + 1
        for s in ex["steps"]:
            if not s["lines"] or any(not 1 <= i <= n for i in s["lines"]):
                sys.exit(f"{name} example: step {s['label']!r} names a line that isn't there")
        for i, p in enumerate(l["predict"]):
            got = printed(f"{name} predict {i + 1}", p["code"])
            if got != p["output"]:
                sys.exit(f"{name} predict {i + 1}: prints {got!r}, the lesson says {p['output']!r}")

        pz = l["parsons"]
        sol = pz["lines"]
        if not 3 <= len(sol) <= MAX_PARSONS_LINES:
            sys.exit(f"{name} parsons: 3 to {MAX_PARSONS_LINES} lines")
        if not passes(lines_of(sol), pz["check"]):
            sys.exit(f"{name} parsons: the solution fails its own check")
        orders = []
        for perm in itertools.permutations(range(len(sol))):
            if passes(lines_of([sol[i] for i in perm]), pz["check"]):
                orders.append(list(perm))
        for d in pz["distractors"]:
            swapped = [dict(x) for x in sol]
            swapped[d["instead_of"]] = {"text": d["text"], "indent": d["indent"]}
            if passes(lines_of(swapped), pz["check"]):
                sys.exit(f"{name} parsons: the distractor {d['text']!r} passes the check, so it isn't wrong")
        lines_text = [x["text"] for x in sol]
        if len(set(lines_text)) != len(lines_text) or any(d["text"] in lines_text for d in pz["distractors"]):
            sys.exit(f"{name} parsons: two lines read the same")

        dg = l["diagnose"]
        code_lines = dg["code"].split("\n")
        if not 1 <= dg["line"] <= len(code_lines):
            sys.exit(f"{name} diagnose: no line {dg['line']}")
        if passes(dg["code"], dg["check"]):
            sys.exit(f"{name} diagnose: the buggy code passes its check")
        fixed = list(code_lines)
        fixed[dg["line"] - 1] = dg["fix"]
        if not passes("\n".join(fixed), dg["check"]):
            sys.exit(f"{name} diagnose: the fix doesn't pass the check")
        # One wrong line: changing any other line to the fix doesn't make it pass.
        for i in range(len(code_lines)):
            if i == dg["line"] - 1:
                continue
            other = list(code_lines)
            other[i] = dg["fix"]
            if passes("\n".join(other), dg["check"]):
                sys.exit(f"{name} diagnose: the fix also works on line {i + 1}")

        for card in l["cards"]:
            if card["id"] in ids or card["kind"] not in CARD_KINDS:
                sys.exit(f"{name}: card {card['id']!r} is a repeat or an odd kind")
            ids.add(card["id"])

        out.append({
            "concept": name,
            "idea": l["idea"],
            "example": ex,
            "predict": l["predict"],
            "parsons": {**pz, "orders": orders},
            "diagnose": dg,
            "cards": l["cards"],
        })
        print(f"  {name}: example, {len(l['predict'])} predictions, lines in order ({len(orders)} accepted), "
              f"a bug, {len(l['cards'])} cards")
    return {"format": FORMAT, "v": VERSION, "track": "python", "lessons": out}


def text_of(lessons: dict) -> str:
    return json.dumps(lessons, indent=1, ensure_ascii=False, sort_keys=True) + "\n"


if __name__ == "__main__":
    sys.setrecursionlimit(400)
    want = text_of(build())
    if sys.argv[1:] == ["--check"]:
        try:
            with open(OUT, encoding="utf-8") as f:
                have = f.read()
        except FileNotFoundError:
            sys.exit(f"{OUT} is missing: run build_lessons.py")
        if have != want:
            sys.exit(f"{OUT} isn't what lessons_python.py makes: run build_lessons.py and commit it")
        print(f"{OUT}: every claim holds, and it matches lessons_python.py")
    elif not sys.argv[1:]:
        with open(OUT, "w", encoding="utf-8") as f:
            f.write(want)
        print(f"{OUT}: written")
    else:
        sys.exit(__doc__)
