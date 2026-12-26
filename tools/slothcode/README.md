# slothcode: Learn › Code's runner, in Termux

SlothLlama has no internet permission and never runs code. When you test an exercise, Termux
does it with `slothcode`, from this repository, on your solution, and writes one results file
back for SlothLlama to read.

## Setting it up (once)

1. In Termux, let it see shared storage, and install Python:

       termux-setup-storage
       pkg install python

2. Link the runner from your clone of this repository (the one you `git pull` into):

       ln -sf ~/slothllama/tools/slothcode/slothcode "$PREFIX/bin/slothcode"

3. Check:

       slothcode doctor

   It checks Python (3.10 or newer), that every pack file matches `PACK.json`, and that it can
   write to `~/storage/shared/Documents/SlothCode/results`. That's the folder SlothLlama asks
   you to choose (Learn › Code, 2.70). Set `SLOTHCODE_SHARED` to use another one.

Updating the runner or the packs is a `git pull`: the link always points at the current files.

## Using it

    slothcode list python                    the 40 exercises, by concept
    slothcode start python leap --local      the starting file in ~/.slothcode/solutions, to edit in Termux
    slothcode test python leap --local       test that file
    slothcode test python leap --sha256 <hex>
                                             test the file SlothLlama saved in the shared folder
                                             (SlothLlama copies this command, with the hash, for you)

It prints what passed and what didn't, with each failing test's message and the line of your
code it stopped on. The exit code is 0 when all pass, 1 when some fail, 2 when it refused.

## How it keeps your phone safe

Your solution is your code, so it's run, but carefully.

- **The file is copied before anything else.** Then it's checked: it must be a plain file (links
  aren't followed), at most 64 KB, and UTF-8 text. When it comes from the shared folder, its
  SHA-256 must match the one SlothLlama put in the command. The hash travels on the clipboard,
  not in the folder, so an app that changes your file there can't change the hash too.
- **The tests come from `learn-code/` in this repository** and must match `PACK.json`. Nothing
  in the shared folder is ever run except your solution.
- **They run in a fresh private folder** (mode 0700, in Termux's own temp space), deleted
  afterwards.
- **Limits:**
  - 12 s of CPU, and 20 s on the clock. At the end, the whole process group is killed, so
    anything the code started goes too.
  - Files of at most 8 MB, and 64 open files.
  - 512 MB of memory, for everything the tests start together. It's watched while they run,
    not set as a limit on address space: Android's allocator (and Go, Java and Node) reserve
    gigabytes they never use, so `ulimit -v` would stop them at start-up.
- **Environment:** `HOME` is the private folder, and nothing of yours is passed on (no tokens,
  no SSH agent, no git settings). The web proxies point at a closed port, so polite HTTP
  libraries fail at once.
- **What it can't do:** without root, Termux can't take the network away. A solution that
  imports `socket`, `urllib`, `requests`, `subprocess` and the like gets a warning in the
  results. If you want hard denial while you study, turn Termux's network off in Android's
  settings or use a no-root firewall.
- **Results** are written whole to `results/<track>-<slug>.json` in the shared folder: beside
  the target, synced, then renamed. They hold each test's name, status and a short message, the
  first 16 KB of output, the warnings, and your solution as tested. SlothLlama treats all of it
  as data.

## Tests

    python3 -I tools/slothcode/tests/test_slothcode.py

These run on a small pack made inside the tests, so no Exercism code runs on a developer
machine. CI also runs `slothcode verify-pack`.

## Lessons (2.71)

    python3 -I tools/slothcode/build_lessons.py           write learn-code/python/LESSONS.json
    python3 -I tools/slothcode/build_lessons.py --check   CI: it matches, and every claim holds

The lessons are written in `lessons_python.py` (data only). Building them runs each snippet,
from this repository only, with a 2-second limit each, to prove what the lesson says about it.
