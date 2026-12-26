"""slothcode: runs SlothLlama's coding exercises in Termux.

SlothLlama (offline, and never running code itself) shows the lesson and keeps your solution in a
shared folder; this runs the pinned tests from your own repo clone on it, inside Termux, and
writes one small results file back. Started by the `slothcode` wrapper with `python3 -I`.

    slothcode doctor                      check Python, the packs and the shared folder
    slothcode list [track]                the exercises, in order
    slothcode start <track> <slug> [--local]
                                          put the exercise's starting file where you'll edit it
    slothcode test <track> <slug> --sha256 <hex>
                                          test the solution in the shared folder (the command
                                          SlothLlama copies for you, with your file's SHA-256)
    slothcode test <track> <slug> --local test the solution you edit in Termux (~/.slothcode)
    slothcode verify-pack [track]         every example passes its tests and no stub does, except a
                                          refactoring exercise's, which must (CI)

Your solution is copied into a fresh private folder before anything else, then checked: its
SHA-256 against the one SlothLlama gave you (so a file changed by another app is refused), its
size, that it's a plain file and not a link. The tests come from learn-code/<track> in this
repository and are checked against PACK.json. They run with a CPU and file-size limit, a watch
on memory, a wall-clock timeout that ends every process they started, HOME set to the private
folder, and web proxies pointed at nothing.
"""
import ast
import hashlib
import hmac
import json
import os
import re
import resource
import shutil
import signal
import stat
import subprocess
import sys
import tempfile
import time

HERE = os.path.dirname(os.path.realpath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
VERSION = "1"

SOLUTION_MAX = 64 * 1024
OUTPUT_MAX = 16 * 1024
RESULT_MAX = 1024 * 1024
WALL_SECONDS = 20
CPU_SECONDS = 12
FILE_BYTES = 8 * 1024 * 1024
# Resident memory of everything the tests start, together. Watched, not set as a limit: Android's
# allocator (and the Go, Java and Node runtimes) reserve gigabytes of address space they never
# use, so a cap on virtual memory (ulimit -v) would stop them at start-up.
MEMORY_BYTES = 512 * 1024 * 1024
SLUG = re.compile(r"^[a-z0-9]+(?:-[a-z0-9]+)*$")
HEX64 = re.compile(r"^[0-9a-f]{64}$")

# Per track: the harness. (Later tracks add their runtime's own heap flag: GOMEMLIMIT, -Xmx,
# --max-old-space-size.)
TRACKS = {
    "python": {"harness": "harness_python.py"},
}

# Imports a test never needs: a solution with one gets a warning (a guard against mistakes and
# pasted code, not a sandbox: Termux can't take the network away without root).
OUTSIDE = {"socket", "ssl", "urllib", "http", "requests", "httpx", "aiohttp", "ftplib", "smtplib",
           "subprocess", "multiprocessing", "ctypes", "shutil", "webbrowser"}


class Refused(Exception):
    """Something the runner won't do, said plainly."""


# --- where things are -------------------------------------------------------------------------

def packs_dir() -> str:
    return os.environ.get("SLOTHCODE_PACKS") or os.path.join(REPO, "learn-code")


def shared_dir() -> str:
    return os.environ.get("SLOTHCODE_SHARED") or os.path.expanduser("~/storage/shared/Documents/SlothCode")


def local_dir() -> str:
    return os.environ.get("SLOTHCODE_HOME") or os.path.expanduser("~/.slothcode")


def temp_root() -> str:
    for d in (os.environ.get("TMPDIR"), os.path.join(os.environ.get("PREFIX", ""), "tmp") if os.environ.get("PREFIX") else None):
        if d and os.path.isdir(d):
            return d
    return tempfile.gettempdir()


# --- the pack ---------------------------------------------------------------------------------

def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def load_pack(track: str) -> dict:
    if track not in TRACKS:
        raise Refused(f"no track called {track!r} (there is: {', '.join(TRACKS)})")
    path = os.path.join(packs_dir(), track, "PACK.json")
    with open(path, "rb") as f:
        raw = f.read(RESULT_MAX + 1)
    if len(raw) > RESULT_MAX:
        raise Refused("PACK.json is too big")
    pack = json.loads(raw.decode("utf-8"))
    if pack.get("format") != "slothcode-pack" or pack.get("track") != track:
        raise Refused(f"{path} isn't a {track} pack")
    return pack


def exercise(pack: dict, slug: str) -> dict:
    if not SLUG.match(slug or ""):
        raise Refused(f"{slug!r} isn't an exercise name")
    for e in pack["exercises"]:
        if e["slug"] == slug:
            return e
    raise Refused(f"no exercise called {slug} in the {pack['track']} pack (slothcode list {pack['track']})")


def pack_file(track: str, e: dict, name: str) -> bytes:
    """A file of the pack, only if it's the one PACK.json names."""
    if name not in e["sha256"] or "/" in name or name.startswith("."):
        raise Refused(f"{name} isn't part of {e['slug']}")
    with open(os.path.join(packs_dir(), track, e["slug"], name), "rb") as f:
        data = f.read(SOLUTION_MAX * 4 + 1)
    if sha256(data) != e["sha256"][name]:
        raise Refused(f"{track}/{e['slug']}/{name} doesn't match PACK.json: the pack was changed (git status)")
    return data


# --- the solution -----------------------------------------------------------------------------

def read_plain(path: str, limit: int) -> bytes:
    """A regular file's bytes, never through a link, at most [limit]."""
    try:
        fd = os.open(path, os.O_RDONLY | getattr(os, "O_NOFOLLOW", 0) | getattr(os, "O_CLOEXEC", 0))
    except FileNotFoundError:
        raise Refused(f"there's no file at {path}")
    except OSError as e:
        raise Refused(f"can't read {path}: {e.strerror} (a link isn't followed)")
    try:
        st = os.fstat(fd)
        if not stat.S_ISREG(st.st_mode):
            raise Refused(f"{path} isn't a plain file")
        if st.st_size > limit:
            raise Refused(f"{path} is over {limit // 1024} KB")
        chunks, total = [], 0
        while True:
            b = os.read(fd, 65536)
            if not b:
                break
            total += len(b)
            if total > limit:
                raise Refused(f"{path} is over {limit // 1024} KB")
            chunks.append(b)
        return b"".join(chunks)
    finally:
        os.close(fd)


def no_links(base: str, *parts: str) -> str:
    """base/parts…, refusing any part that is a link."""
    path = base
    for p in parts:
        path = os.path.join(path, p)
        if os.path.islink(path):
            raise Refused(f"{path} is a link; slothcode doesn't follow links")
    return path


def solution_path(track: str, e: dict, local: bool) -> str:
    base = os.path.join(local_dir(), "solutions") if local else shared_dir()
    return no_links(base, track, e["slug"], e["files"]["solution"])


def solution_bytes(track: str, e: dict, local: bool, want_sha: str | None) -> bytes:
    data = read_plain(solution_path(track, e, local), SOLUTION_MAX)
    got = sha256(data)
    if not local:
        if not want_sha:
            raise Refused("a solution from the shared folder needs --sha256 (copy the command from SlothLlama), or use --local")
        if not hmac.compare_digest(got, want_sha):
            raise Refused("this file isn't the one SlothLlama gave you the SHA-256 for: it changed since, so it isn't run. Save it again in SlothLlama and copy the new command.")
    if b"\x00" in data:
        raise Refused("the solution isn't text")
    try:
        data.decode("utf-8")
    except UnicodeDecodeError:
        raise Refused("the solution isn't UTF-8 text")
    return data


def warnings_for(source: bytes) -> list:
    try:
        tree = ast.parse(source)
    except SyntaxError:
        return []
    found = set()
    for n in ast.walk(tree):
        names = [a.name for a in n.names] if isinstance(n, ast.Import) else [n.module or ""] if isinstance(n, ast.ImportFrom) else []
        for m in names:
            if m.split(".")[0] in OUTSIDE:
                found.add(m.split(".")[0])
    return [f"imports {m}: an exercise never needs the network or other programs" for m in sorted(found)]


# --- running ----------------------------------------------------------------------------------

def child_env(work: str) -> dict:
    env = {
        "HOME": work, "TMPDIR": os.path.join(work, "tmp"), "LANG": "C.UTF-8", "PYTHONUTF8": "1",
        "PYTHONDONTWRITEBYTECODE": "1", "PYTHONNOUSERSITE": "1", "PYTHONHASHSEED": "0",
        # Polite HTTP libraries go through these, and get nowhere.
        "http_proxy": "http://127.0.0.1:9", "https_proxy": "http://127.0.0.1:9", "all_proxy": "http://127.0.0.1:9",
        "HTTP_PROXY": "http://127.0.0.1:9", "HTTPS_PROXY": "http://127.0.0.1:9", "ALL_PROXY": "http://127.0.0.1:9",
        "no_proxy": "", "NO_PROXY": "",
    }
    # What Termux's own binaries need to start; nothing else of yours (no tokens, no SSH agent).
    for k in ("PATH", "PREFIX", "LD_LIBRARY_PATH", "ANDROID_ROOT", "ANDROID_DATA", "ANDROID_RUNTIME_ROOT", "ANDROID_TZDATA_ROOT"):
        if os.environ.get(k):
            env[k] = os.environ[k]
    return env


def limits():
    cpu = CPU_SECONDS

    def apply():
        resource.setrlimit(resource.RLIMIT_CPU, (cpu, cpu + 1))
        resource.setrlimit(resource.RLIMIT_FSIZE, (FILE_BYTES, FILE_BYTES))
        resource.setrlimit(resource.RLIMIT_CORE, (0, 0))
        resource.setrlimit(resource.RLIMIT_NOFILE, (64, 64))
    return apply


PAGE = os.sysconf("SC_PAGE_SIZE") if hasattr(os, "sysconf") else 4096


def group_rss(pgid: int) -> int:
    """Resident bytes of every process in group [pgid] (the tests and anything they started)."""
    total = 0
    try:
        pids = [p for p in os.listdir("/proc") if p.isdigit()]
    except OSError:
        pids = [str(pgid)]
    for p in pids:
        try:
            with open(f"/proc/{p}/stat", "rb") as f:
                fields = f.read().rsplit(b")", 1)[1].split()
            if int(fields[2]) != pgid:
                continue
            with open(f"/proc/{p}/statm", "rb") as f:
                total += int(f.read().split()[1]) * PAGE
        except (OSError, IndexError, ValueError):
            continue
    return total


def run_tests(track: str, e: dict, solution: bytes) -> dict:
    """The pinned tests on [solution] in a fresh private folder; what happened, as a dict."""
    spec = TRACKS[track]
    test_name = e["files"]["test"]
    tests = pack_file(track, e, test_name)
    work = tempfile.mkdtemp(prefix="slothcode-", dir=temp_root())
    started = time.monotonic()
    try:
        os.chmod(work, 0o700)
        os.mkdir(os.path.join(work, "tmp"), 0o700)
        for name, data in ((e["files"]["solution"], solution), (test_name, tests)):
            with open(os.path.join(work, name), "xb") as f:
                f.write(data)
        result_path = os.path.join(work, "result.json")
        with open(os.path.join(work, "output.txt"), "wb") as out:
            proc = subprocess.Popen(
                [sys.executable, "-I", os.path.join(HERE, spec["harness"]), work, test_name[:-3], e["files"]["solution"], result_path],
                cwd=work, env=child_env(work), stdin=subprocess.DEVNULL, stdout=out, stderr=subprocess.STDOUT,
                start_new_session=True, preexec_fn=limits(), close_fds=True,
            )
            stopped = None
            deadline = time.monotonic() + WALL_SECONDS
            try:
                while True:
                    try:
                        proc.wait(timeout=0.1)
                        break
                    except subprocess.TimeoutExpired:
                        pass
                    if group_rss(proc.pid) > MEMORY_BYTES:
                        stopped = "memory"
                        break
                    if time.monotonic() > deadline:
                        stopped = "timeout"
                        break
            finally:
                # Whatever the tests started goes too, timed out or not.
                try:
                    os.killpg(proc.pid, signal.SIGKILL)
                except (ProcessLookupError, PermissionError):
                    pass
                proc.wait()
        with open(os.path.join(work, "output.txt"), "rb") as f:
            output = f.read(OUTPUT_MAX).decode("utf-8", "replace")
        summary = None
        if os.path.isfile(result_path) and os.path.getsize(result_path) <= RESULT_MAX:
            try:
                with open(result_path, encoding="utf-8") as f:
                    summary = json.load(f)
            except (ValueError, OSError):
                summary = None
        return shape(track, e, solution, summary, output, stopped, proc.returncode, started)
    finally:
        shutil.rmtree(work, ignore_errors=True)


def shape(track, e, solution, summary, output, stopped, code, started) -> dict:
    tests = []
    for t in (summary or {}).get("tests", [])[:200]:
        if isinstance(t, dict) and t.get("status") in ("pass", "fail", "error", "skip"):
            tests.append({"name": str(t.get("name", ""))[:300], "status": t["status"], "message": str(t.get("message", ""))[:2000]})
    counts = {s: sum(1 for t in tests if t["status"] == s) for s in ("pass", "fail", "error", "skip")}
    if stopped:
        status = stopped
    elif summary is None:
        status = "crashed"
    elif not tests or any(t["name"] == "import" and t["status"] == "error" for t in tests):
        status = "error"
    elif counts["fail"] or counts["error"]:
        status = "failed"
    else:
        status = "passed"
    return {
        "format": "slothcode-result", "v": 1, "runner": VERSION,
        "track": track, "slug": e["slug"], "sha256": sha256(solution),
        "at": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "status": status, "counts": counts, "tests": tests,
        "output": output, "exit": code, "ms": int((time.monotonic() - started) * 1000),
        "python": (summary or {}).get("python", ""),
        "warnings": warnings_for(solution),
        "solution": solution.decode("utf-8", "replace"),
    }


def write_result(result: dict) -> str:
    """Into the shared folder's results/, whole: written beside it, synced, then renamed."""
    d = no_links(shared_dir(), "results")
    os.makedirs(d, exist_ok=True)
    if os.path.islink(d):
        raise Refused(f"{d} is a link")
    target = os.path.join(d, f"{result['track']}-{result['slug']}.json")
    data = json.dumps(result, ensure_ascii=False).encode("utf-8")
    fd, tmp = tempfile.mkstemp(prefix=".result-", dir=d)
    try:
        with os.fdopen(fd, "wb") as f:
            f.write(data)
            f.flush()
            os.fsync(f.fileno())
        os.replace(tmp, target)
    except BaseException:
        try:
            os.unlink(tmp)
        except OSError:
            pass
        raise
    return target


# --- commands ---------------------------------------------------------------------------------

def say_result(r: dict) -> None:
    c = r["counts"]
    total = sum(c.values())
    if r["status"] == "passed":
        print(f"✓ {r['track']} {r['slug']}: all {total} passed ({r['ms']} ms)")
    elif r["status"] == "timeout":
        print(f"✗ {r['track']} {r['slug']}: stopped after {WALL_SECONDS} s (a loop that never ends?)")
    elif r["status"] == "memory":
        print(f"✗ {r['track']} {r['slug']}: stopped at {MEMORY_BYTES // (1024 * 1024)} MB of memory (a list that never stops growing?)")
    elif r["status"] == "crashed":
        print(f"✗ {r['track']} {r['slug']}: the tests stopped without results")
    else:
        print(f"✗ {r['track']} {r['slug']}: {c['pass']} of {total} passed")
    for t in r["tests"]:
        if t["status"] in ("fail", "error"):
            first = t["message"].splitlines()[-1] if t["message"] else ""
            print(f"  {t['status']}: {t['name']}  {first}"[:200])
    for w in r["warnings"]:
        print(f"  ⚠ {w}")
    if r["status"] in ("crashed", "timeout", "memory") and r["output"].strip():
        print("  output:\n    " + "\n    ".join(r["output"].strip().splitlines()[-12:]))


def cmd_test(args: list) -> int:
    if len(args) < 2:
        raise Refused("slothcode test <track> <slug> --sha256 <hex> | --local")
    track, slug, rest = args[0], args[1], args[2:]
    local = "--local" in rest
    want = None
    if "--sha256" in rest:
        i = rest.index("--sha256")
        want = (rest[i + 1] if i + 1 < len(rest) else "").lower()
        if not HEX64.match(want):
            raise Refused("--sha256 needs the 64-character hex SlothLlama gives you")
    if local and want:
        raise Refused("use --sha256 for the shared folder or --local for ~/.slothcode, not both")
    pack = load_pack(track)
    e = exercise(pack, slug)
    solution = solution_bytes(track, e, local, want)
    r = run_tests(track, e, solution)
    r["pack"] = pack["source"]["commit"]
    r["from"] = "local" if local else "shared"
    say_result(r)
    try:
        where = write_result(r)
        print(f"  results for SlothLlama: {where}")
    except (OSError, Refused) as err:
        print(f"  (couldn't write the results for SlothLlama: {err}; run termux-setup-storage?)")
    if "--json" in rest:
        print(json.dumps(r))
    return 0 if r["status"] == "passed" else 1


def cmd_start(args: list) -> int:
    if len(args) < 2:
        raise Refused("slothcode start <track> <slug> [--local]")
    track, slug = args[0], args[1]
    local = "--local" in args[2:]
    pack = load_pack(track)
    e = exercise(pack, slug)
    path = solution_path(track, e, local)
    if os.path.exists(path):
        print(f"already there: {path}")
        return 0
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "xb") as f:
        f.write(pack_file(track, e, e["files"]["solution"]))
    print(f"start here: {path}")
    return 0


def cmd_list(args: list) -> int:
    for track in ([args[0]] if args else TRACKS):
        pack = load_pack(track)
        titles = {c["id"]: c["title"] for c in pack["concepts"]}
        last = None
        for e in sorted(pack["exercises"], key=lambda x: x["order"]):
            if e["concept"] != last:
                print(f"\n{track} · {titles.get(e['concept'], e['concept'])}")
                last = e["concept"]
            print(f"  {e['slug']:<22} {e['blurb'][:70]}")
    return 0


def cmd_doctor(args: list) -> int:
    ok = True
    v = sys.version_info
    print(f"{'✓' if v >= (3, 10) else '✗'} python {v.major}.{v.minor}.{v.micro}")
    ok &= v >= (3, 10)
    for track in TRACKS:
        try:
            pack = load_pack(track)
            bad = [f"{e['slug']}/{n}" for e in pack["exercises"] for n in e["sha256"] if not _matches(track, e, n)]
            print(f"{'✓' if not bad else '✗'} {track} pack: {len(pack['exercises'])} exercises from {pack['source']['commit'][:12]}"
                  + (f"; changed: {', '.join(bad[:5])}" if bad else ""))
            ok &= not bad
        except (OSError, ValueError, Refused) as err:
            print(f"✗ {track} pack: {err}")
            ok = False
    d = shared_dir()
    try:
        os.makedirs(no_links(d, "results"), exist_ok=True)
        fd, probe = tempfile.mkstemp(prefix=".probe-", dir=os.path.join(d, "results"))
        os.close(fd)
        os.unlink(probe)
        print(f"✓ shared folder: {d}")
    except (OSError, Refused) as err:
        print(f"✗ shared folder {d}: {err} (run termux-setup-storage, then choose this folder in SlothLlama)")
        ok = False
    return 0 if ok else 1


def _matches(track, e, name) -> bool:
    try:
        pack_file(track, e, name)
        return True
    except (OSError, Refused):
        return False


def cmd_verify_pack(args: list) -> int:
    """Every example passes all its tests, and every stub fails at least one: the tests test.
    A refactoring exercise's stub is working code to tidy, so it must pass them all as well."""
    bad = 0
    for track in ([args[0]] if args else TRACKS):
        pack = load_pack(track)
        for e in sorted(pack["exercises"], key=lambda x: x["order"]):
            ex = run_tests(track, e, pack_file(track, e, e["files"]["example"]))
            stub = run_tests(track, e, pack_file(track, e, e["files"]["solution"]))
            refactor = e.get("kind") == "refactor"
            good = ex["status"] == "passed" and (stub["status"] == "passed") == refactor
            print(f"{'✓' if good else '✗'} {track} {e['slug']}: example {ex['status']} "
                  f"({ex['counts']['pass']}/{sum(ex['counts'].values())}), stub {stub['status']}"
                  + (" (refactoring: it should)" if refactor else ""))
            if not good:
                bad += 1
                say_result(ex if ex["status"] != "passed" else stub)
    print(f"{'all good' if not bad else f'{bad} not right'}")
    return 0 if not bad else 1


COMMANDS = {"test": cmd_test, "start": cmd_start, "list": cmd_list, "doctor": cmd_doctor, "verify-pack": cmd_verify_pack}


def main(argv: list) -> int:
    if not argv or argv[0] in ("-h", "--help", "help") or argv[0] not in COMMANDS:
        print(__doc__.strip())
        return 0 if argv and argv[0] in ("-h", "--help", "help") else 2
    try:
        return COMMANDS[argv[0]](argv[1:])
    except Refused as err:
        print(f"slothcode: {err}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
