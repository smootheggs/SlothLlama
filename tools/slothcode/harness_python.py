"""slothcode's Python test harness: runs one exercise's unittest file and writes what happened as JSON.

Started by slothcode.py with `python3 -I`, so neither this folder nor the user's site-packages is
on sys.path; the work folder is added last, so a solution can't stand in for a standard module.
Usage: harness_python.py <work dir> <test module> <solution file name> <result path>
"""
import json
import os
import sys
import time
import traceback
import unittest

MSG_MAX = 2000
TESTS_MAX = 200


WORK = []


def short(text: str) -> str:
    # The private folder's path means nothing to the learner (and differs each run).
    for w in WORK:
        text = text.replace(w + os.sep, "")
    text = text.strip()
    return text if len(text) <= MSG_MAX else text[:MSG_MAX] + " …"


class Result(unittest.TestResult):
    """Each test's name, status and a short message; where it went wrong in the solution, if it did."""

    def __init__(self, solution_path: str):
        super().__init__()
        self.solution_path = solution_path
        self.records = []

    def _name(self, test) -> str:
        if type(test).__name__ == "_FailedTest":  # the test module (so the solution) didn't import
            return "import"
        case = getattr(test, "test_case", None)  # a subTest: its test and its parameters
        if case is not None:
            return f"{getattr(case, '_testMethodName', case.id())} {test._subDescription()}"
        return getattr(test, "_testMethodName", None) or test.id()

    def _record(self, test, status: str, message: str = "") -> None:
        if len(self.records) < TESTS_MAX:
            self.records.append({"name": short(self._name(test)), "status": status, "message": short(message)})

    def _error_text(self, err) -> str:
        etype, value, tb = err
        # Only the frames in the solution: where the learner's code went wrong, not the harness's.
        frames = [f for f in traceback.extract_tb(tb) if os.path.basename(f.filename) == self.solution_path]
        lines = [f"line {f.lineno}: {f.line}" for f in frames[-3:] if f.line]
        return "\n".join(lines + traceback.format_exception_only(etype, value))

    def addSuccess(self, test):
        super().addSuccess(test)
        self._record(test, "pass")

    def addFailure(self, test, err):
        super().addFailure(test, err)
        self._record(test, "fail", str(err[1]))

    def addError(self, test, err):
        super().addError(test, err)
        self._record(test, "error", self._error_text(err))

    def addSkip(self, test, reason):
        super().addSkip(test, reason)
        self._record(test, "skip", reason)

    def addSubTest(self, test, subtest, err):
        super().addSubTest(test, subtest, err)
        if err is None:
            return
        failed = issubclass(err[0], subtest.failureException)
        self._record(subtest, "fail" if failed else "error", str(err[1]) if failed else self._error_text(err))

    def addExpectedFailure(self, test, err):
        super().addExpectedFailure(test, err)
        self._record(test, "pass")

    def addUnexpectedSuccess(self, test):
        super().addUnexpectedSuccess(test)
        self._record(test, "fail", "expected to fail, but passed")


def main() -> None:
    work, test_module, solution, out = sys.argv[1:5]
    WORK.extend(sorted({work.rstrip(os.sep), os.path.realpath(work)}, key=len, reverse=True))
    os.chdir(work)
    sys.path.append(work)
    started = time.monotonic()
    result = Result(solution)
    try:
        suite = unittest.TestLoader().loadTestsFromName(test_module)
    except BaseException as e:  # a solution that doesn't even import: say why, as the only result
        if isinstance(e, (KeyboardInterrupt, SystemExit)):
            raise
        result.records.append({"name": "import", "status": "error", "message": short("".join(traceback.format_exception_only(type(e), e)))})
        suite = unittest.TestSuite()
    suite.run(result)
    summary = {
        "tests": result.records,
        "ran": result.testsRun,
        "ms": int((time.monotonic() - started) * 1000),
        "python": sys.version.split()[0],
    }
    with open(out, "w", encoding="utf-8") as f:
        json.dump(summary, f)


if __name__ == "__main__":
    main()
