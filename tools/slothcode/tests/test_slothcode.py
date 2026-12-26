"""Tests for the slothcode runner, on a small pack made here (no Exercism code is run).

    python3 -I tools/slothcode/tests/test_slothcode.py
"""
import hashlib
import io
import json
import os
import shutil
import sys
import tempfile
import time
import unittest
from contextlib import redirect_stdout

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.realpath(__file__))))
import slothcode  # noqa: E402

TESTS = '''import unittest
from add import add


class AddTest(unittest.TestCase):
    def test_small(self):
        self.assertEqual(add(1, 2), 3)

    def test_negative(self):
        self.assertEqual(add(-1, -2), -3)

    def test_each(self):
        for a, b, want in ((0, 0, 0), (2, 2, 4)):
            with self.subTest(a=a, b=b):
                self.assertEqual(add(a, b), want)
'''
EXAMPLE = "def add(a, b):\n    return a + b\n"
STUB = "def add(a, b):\n    pass\n"


class RunnerTests(unittest.TestCase):
    def setUp(self):
        self.root = tempfile.mkdtemp(prefix="sc-test-")
        self.packs = os.path.join(self.root, "packs")
        self.shared = os.path.join(self.root, "shared")
        self.local = os.path.join(self.root, "local")
        self.tmp = os.path.join(self.root, "tmp")
        os.makedirs(self.tmp)
        d = os.path.join(self.packs, "python", "add")
        os.makedirs(d)
        files = {"add.py": STUB, "add_test.py": TESTS, "example.py": EXAMPLE, "instructions.md": "Add two numbers.\n"}
        for name, text in files.items():
            with open(os.path.join(d, name), "w") as f:
                f.write(text)
        pack = {
            "format": "slothcode-pack", "v": 1, "track": "python",
            "source": {"repo": "test", "commit": "0" * 40, "licence": "MIT", "licence_file": ""},
            "concepts": [{"id": "functions", "title": "Functions", "exercises": ["add"]}],
            "exercises": [{
                "slug": "add", "concept": "functions", "order": 0, "module": "add", "blurb": "Add.",
                "files": {"solution": "add.py", "test": "add_test.py", "example": "example.py", "docs": ["instructions.md"]},
                "sha256": {n: hashlib.sha256(t.encode()).hexdigest() for n, t in files.items()},
            }],
        }
        with open(os.path.join(self.packs, "python", "PACK.json"), "w") as f:
            json.dump(pack, f)
        self.env = {k: os.environ.get(k) for k in ("SLOTHCODE_PACKS", "SLOTHCODE_SHARED", "SLOTHCODE_HOME", "TMPDIR", "SECRET_TOKEN")}
        os.environ.update({"SLOTHCODE_PACKS": self.packs, "SLOTHCODE_SHARED": self.shared, "SLOTHCODE_HOME": self.local,
                           "TMPDIR": self.tmp, "SECRET_TOKEN": "do-not-leak"})
        self.wall, self.cpu, self.mem = slothcode.WALL_SECONDS, slothcode.CPU_SECONDS, slothcode.MEMORY_BYTES

    def tearDown(self):
        for k, v in self.env.items():
            if v is None:
                os.environ.pop(k, None)
            else:
                os.environ[k] = v
        slothcode.WALL_SECONDS, slothcode.CPU_SECONDS, slothcode.MEMORY_BYTES = self.wall, self.cpu, self.mem
        shutil.rmtree(self.root, ignore_errors=True)

    def put(self, text: str, local: bool = False) -> str:
        base = os.path.join(self.local, "solutions") if local else self.shared
        d = os.path.join(base, "python", "add")
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, "add.py"), "w") as f:
            f.write(text)
        return hashlib.sha256(text.encode()).hexdigest()

    def run_cli(self, *args):
        out = io.StringIO()
        with redirect_stdout(out):
            code = slothcode.main(list(args))
        return code, out.getvalue()

    def result(self) -> dict:
        with open(os.path.join(self.shared, "results", "python-add.json")) as f:
            return json.load(f)

    def test_a_right_answer_passes_and_the_results_go_back(self):
        h = self.put(EXAMPLE)
        code, out = self.run_cli("test", "python", "add", "--sha256", h)
        self.assertEqual(0, code, out)
        r = self.result()
        self.assertEqual("passed", r["status"])
        self.assertEqual({"pass": 3, "fail": 0, "error": 0, "skip": 0}, r["counts"])
        self.assertEqual(h, r["sha256"])
        self.assertEqual(EXAMPLE, r["solution"])
        # Nothing is left behind: no work folder, no half-written result.
        self.assertEqual([], os.listdir(self.tmp))
        self.assertEqual(["python-add.json"], os.listdir(os.path.join(self.shared, "results")))

    def test_failures_say_which_test_and_why(self):
        h = self.put("def add(a, b):\n    return a - b\n")
        code, _ = self.run_cli("test", "python", "add", "--sha256", h)
        self.assertEqual(1, code)
        r = self.result()
        self.assertEqual("failed", r["status"])
        failed = {t["name"] for t in r["tests"] if t["status"] == "fail"}
        self.assertIn("test_small", failed)
        self.assertTrue(any(n.startswith("test_each (a=2, b=2)") for n in failed), failed)

    def test_the_shared_file_must_be_the_one_slothllama_hashed(self):
        self.put(EXAMPLE)
        code, _ = self.run_cli("test", "python", "add", "--sha256", "a" * 64)
        self.assertEqual(2, code)
        self.assertFalse(os.path.exists(os.path.join(self.shared, "results")))
        self.assertEqual(2, self.run_cli("test", "python", "add")[0])
        # Edited in Termux: no hash needed.
        self.put(EXAMPLE, local=True)
        self.assertEqual(0, self.run_cli("test", "python", "add", "--local")[0])

    def test_links_big_files_and_odd_names_are_refused(self):
        real = os.path.join(self.root, "elsewhere.py")
        with open(real, "w") as f:
            f.write(EXAMPLE)
        d = os.path.join(self.shared, "python", "add")
        os.makedirs(d)
        os.symlink(real, os.path.join(d, "add.py"))
        h = hashlib.sha256(EXAMPLE.encode()).hexdigest()
        self.assertEqual(2, self.run_cli("test", "python", "add", "--sha256", h)[0])
        os.unlink(os.path.join(d, "add.py"))
        big = "x = 1\n" * 20000
        self.assertEqual(2, self.run_cli("test", "python", "add", "--sha256", self.put(big))[0])
        self.assertEqual(2, self.run_cli("test", "python", "../add", "--local")[0])
        self.assertEqual(2, self.run_cli("test", "ruby", "add", "--local")[0])

    def test_a_changed_pack_is_not_used(self):
        with open(os.path.join(self.packs, "python", "add", "add_test.py"), "a") as f:
            f.write("\nimport os\n")
        self.assertEqual(2, self.run_cli("test", "python", "add", "--sha256", self.put(EXAMPLE))[0])

    def test_a_loop_that_never_ends_is_stopped_with_everything_it_started(self):
        slothcode.WALL_SECONDS, slothcode.CPU_SECONDS = 3, 2
        marker = os.path.join(self.root, "grandchild.pid")
        source = (
            "import subprocess, sys\n"
            f"p = subprocess.Popen(['sleep', '60'])\nopen({marker!r}, 'w').write(str(p.pid))\n"
            "def add(a, b):\n    while True:\n        pass\n"
        )
        started = time.monotonic()
        self.run_cli("test", "python", "add", "--sha256", self.put(source))
        self.assertLess(time.monotonic() - started, 10)
        r = self.result()
        self.assertIn(r["status"], ("timeout", "crashed"))
        self.assertTrue(any("subprocess" in w for w in r["warnings"]))
        pid = int(open(marker).read())
        time.sleep(0.2)
        # Gone, or a zombie left for init to reap: either way, not running.
        try:
            with open(f"/proc/{pid}/status") as f:
                state = next(l for l in f if l.startswith("State:"))
            self.assertIn("Z", state)
        except FileNotFoundError:
            pass

    def test_the_tests_see_a_private_home_and_none_of_your_environment(self):
        source = (
            "import os\n"
            "def add(a, b):\n"
            "    assert 'SECRET_TOKEN' not in os.environ, 'leaked'\n"
            "    assert os.environ['HOME'] == os.getcwd(), os.environ['HOME']\n"
            "    assert os.environ['https_proxy'].endswith(':9')\n"
            "    return a + b\n"
        )
        self.run_cli("test", "python", "add", "--sha256", self.put(source))
        self.assertEqual("passed", self.result()["status"], self.result()["tests"])

    def test_a_solution_that_does_not_parse_says_where(self):
        self.run_cli("test", "python", "add", "--sha256", self.put("def add(a, b)\n    return a + b\n"))
        r = self.result()
        self.assertEqual("error", r["status"])
        self.assertIn("SyntaxError", r["tests"][0]["message"])

    def test_writing_a_huge_file_is_stopped(self):
        source = "def add(a, b):\n    open('big', 'wb').write(b'x' * (20 * 1024 * 1024))\n    return a + b\n"
        self.run_cli("test", "python", "add", "--sha256", self.put(source))
        self.assertNotEqual("passed", self.result()["status"])

    def test_memory_that_keeps_growing_is_stopped(self):
        slothcode.MEMORY_BYTES = 150 * 1024 * 1024
        source = "def add(a, b):\n    keep = []\n    while True:\n        keep.append(b'x' * (8 * 1024 * 1024))\n"
        self.run_cli("test", "python", "add", "--sha256", self.put(source))
        self.assertIn(self.result()["status"], ("memory", "crashed"))
        self.assertEqual([], os.listdir(self.tmp))

    def test_start_puts_the_stub_where_you_edit_it(self):
        code, out = self.run_cli("start", "python", "add", "--local")
        self.assertEqual(0, code)
        with open(os.path.join(self.local, "solutions", "python", "add", "add.py")) as f:
            self.assertEqual(STUB, f.read())

    def test_verify_pack_wants_examples_to_pass_and_stubs_to_fail(self):
        self.assertEqual(0, self.run_cli("verify-pack", "python")[0])

    def test_a_stub_that_passes_is_wrong_unless_it_is_a_refactoring(self):
        path = os.path.join(self.packs, "python", "PACK.json")
        pack = json.load(open(path))
        e = pack["exercises"][0]
        with open(os.path.join(self.packs, "python", "add", "add.py"), "w") as f:
            f.write(EXAMPLE)
        e["sha256"]["add.py"] = hashlib.sha256(EXAMPLE.encode()).hexdigest()
        json.dump(pack, open(path, "w"))
        self.assertEqual(1, self.run_cli("verify-pack", "python")[0])
        e["kind"] = "refactor"
        json.dump(pack, open(path, "w"))
        code, out = self.run_cli("verify-pack", "python")
        self.assertEqual(0, code, out)
        self.assertIn("refactoring", out)

    def test_doctor_checks_the_pack_and_the_folder(self):
        code, out = self.run_cli("doctor")
        self.assertEqual(0, code, out)
        self.assertIn("python pack: 1 exercises", out)


class LessonCheckTests(unittest.TestCase):
    """(2.71) build_lessons.py's own tools: the checks that keep the lessons honest."""

    def setUp(self):
        import build_lessons
        self.b = build_lessons

    def test_a_loop_that_never_ends_is_stopped(self):
        started = time.monotonic()
        _, err = self.b.run("while True:\n    pass\n")
        self.assertIsInstance(err, self.b.Slow)
        self.assertLess(time.monotonic() - started, self.b.LIMIT_S + 2)

    def test_printed_text_and_failures(self):
        self.assertEqual(self.b.run("print(1, 2)")[0], "1 2\n")
        self.assertTrue(self.b.passes("def f():\n    return 1", "assert f() == 1"))
        self.assertFalse(self.b.passes("def f():\n    return 2", "assert f() == 1"))
        self.assertFalse(self.b.passes("def f(:", "assert True"))

    def test_lines_keep_their_indent(self):
        lines = [{"text": "def f():", "indent": 0}, {"text": "return 3", "indent": 1}]
        self.assertEqual(self.b.lines_of(lines), "def f():\n    return 3")


if __name__ == "__main__":
    unittest.main()
