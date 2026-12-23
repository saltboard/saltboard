#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Tests for tools/run-focused-tests.py with synthetic test sources and a stand-in for Gradle, which writes the next
of the given results and records its arguments.
Run: tools/test-run-focused-tests.py
"""

import json
import os
import pathlib
import subprocess
import sys
import tempfile
import unittest

SCRIPT = pathlib.Path(__file__).resolve().with_name("run-focused-tests.py")
SOURCES = {
    "sleep/SleepTest.kt": "package a.sleep\n\nclass SleepTest {\n}\n",
    "sleep/SleepScoreTest.kt": "package a.sleep\n\ninternal class SleepScoreTest(val x: Int) : Base()\n",
    "week/WeekTest.kt": "package a.week\n\nclass FakeWeek\n\nclass WeekTest {\n    class InnerTest\n}\n",
    "week/BaseTest.kt": "package a.week\n\nabstract class BaseTest\n",
}
GRADLE = """#!{python}
import json, pathlib, sys
state = pathlib.Path({state!r})
calls = json.loads(state.read_text()) if state.exists() else []
rounds = json.loads({rounds!r})
code, xml = rounds[len(calls)]
folder = pathlib.Path("app/build/test-results/testDebugUnitTest")
calls.append(dict(arguments=sys.argv[1:], stale=folder.exists()))
state.write_text(json.dumps(calls))
if xml:
    folder.mkdir(parents=True)
    (folder / "TEST-a.xml").write_text(xml)
sys.exit(code)
"""


def results(*cases):
    """JUnit XML of (class, method, what is inside the test case)."""
    inside = "".join(f'<testcase classname="{c}" name="{m}">{body}</testcase>' for c, m, body in cases)
    return f"<testsuite>{inside}</testsuite>"


SLEEP = ("a.sleep.SleepTest", "adds", "")
FAILURE = '<failure message="expected:&lt;1&gt; 100 %&#10;second line">stack</failure>'
GREEN = (0, results(SLEEP))
RED = (1, results(SLEEP, ("a.sleep.SleepTest", "naps", FAILURE)))


class RunFocusedTests(unittest.TestCase):
    def run_script(self, classes, repeat="1", rounds=()):
        """Exit code, log, summary and the calls of Gradle."""
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            script = root / "tools" / SCRIPT.name
            script.parent.mkdir()
            script.write_bytes(SCRIPT.read_bytes())
            for name, text in SOURCES.items():
                file = root / "android/app/src/test/kotlin/a" / name
                file.parent.mkdir(parents=True, exist_ok=True)
                file.write_text(text)
            gradle, state, summary = root / "bin/gradle", root / "calls.json", root / "summary.md"
            gradle.parent.mkdir()
            gradle.write_text(GRADLE.format(python=sys.executable, state=str(state), rounds=json.dumps(rounds)))
            gradle.chmod(0o755)
            done = subprocess.run(
                [sys.executable, script], capture_output=True, text=True, check=False,
                env={"PATH": f"{gradle.parent}:{os.environ['PATH']}", "TEST_CLASSES": classes, "TEST_REPEAT": repeat,
                     "GITHUB_STEP_SUMMARY": str(summary)})
            calls = json.loads(state.read_text()) if state.exists() else []
            return done.returncode, done.stdout + done.stderr, summary.read_text(), calls

    def filters(self, classes):
        """What Gradle gets for the names; the stand-in fails so that nothing else is checked."""
        _, _, _, calls = self.run_script(classes, rounds=[(1, "")])
        arguments = calls[0]["arguments"]
        self.assertEqual(arguments[:2], [":app:testDebugUnitTest", "--rerun"])
        self.assertEqual(set(arguments[2::2]), {"--tests"})
        return arguments[3::2]

    def refused(self, message, classes="SleepTest", repeat="1"):
        code, log, summary, calls = self.run_script(classes, repeat)
        self.assertEqual((code, calls), (1, []), log)
        self.assertIn(f"::error::{message}", log)
        self.assertIn("**Failed**", summary)
        return log

    def test_names_become_full_names(self):
        self.assertEqual(self.filters("SleepTest"), ["a.sleep.SleepTest"])
        self.assertEqual(self.filters(" WeekTest,\n a.sleep.SleepTest.na* "), ["a.week.WeekTest", "a.sleep.SleepTest.na*"])
        self.assertEqual(self.filters("Sleep*Test SleepTest"), ["a.sleep.SleepScoreTest", "a.sleep.SleepTest"])

    def test_wrong_names_are_refused_before_gradle(self):
        for name in ("SleepTset", "BaseTest", "FakeWeek", "InnerTest", "a.week.SleepTest", "SleepTest WeekTset"):
            self.refused("No test class matches", name)
        for name in ("", "sleep", "--info", "SleepTest;id", "SleepTest.$(id)", "../SleepTest", "SleepTest.a.b", "Śpij"):
            self.refused("", name)
        self.assertNotIn("\n::warning::", self.refused("'x::warning::hi' is not", "x::warning::hi"))

    def test_repeat_is_limited(self):
        for repeat in ("", "0", "21", "-1", "1.5", "a", "٣"):
            self.refused("repeat must be a whole number from 1 to 20.", repeat=repeat)

    def test_too_many_classes_are_refused(self):
        many = {f"many/M{n}Test.kt": f"package a.many\n\nclass M{n}Test\n" for n in range(21)}
        SOURCES.update(many)
        self.addCleanup(lambda: [SOURCES.pop(name) for name in many])
        self.refused("The names match 21 classes, at most 20", "M*Test")

    def test_every_round_runs_without_the_results_of_the_last(self):
        code, log, summary, calls = self.run_script("SleepTest", "3", [GREEN] * 3)
        self.assertEqual(code, 0, log)
        self.assertEqual([call["stale"] for call in calls], [False] * 3)
        self.assertIn("**Passed**\n\n3 rounds of:\n\n- `a.sleep.SleepTest`", summary)

    def test_failures_are_counted_over_all_rounds(self):
        code, log, summary, calls = self.run_script("SleepTest", "3", [RED, GREEN, RED])
        self.assertEqual((code, len(calls)), (1, 3), log)
        self.assertIn("::error::a.sleep.SleepTest.naps failed in 2 of 3 rounds: expected:<1> 100 %25\n", log)
        self.assertIn("- a.sleep.SleepTest.naps failed in 2 of 3 rounds: expected:&lt;1&gt; 100 %\n", summary)

    def test_a_failure_without_a_message_is_reported(self):
        for message in ("", 'message=""', 'message=" &#10; "'):
            _, log, _, _ = self.run_script("SleepTest", rounds=[(1, results((*SLEEP[:2], f"<failure {message}/>")))])
            self.assertIn("::error::a.sleep.SleepTest.adds failed in 1 of 1 rounds: no message\n", log)

    def test_a_failed_build_ends_the_run(self):
        code, log, _, calls = self.run_script("SleepTest", "3", [(1, "")])
        self.assertEqual((code, len(calls)), (1, 1))
        self.assertIn("::error::Gradle failed in round 1 without a failing test", log)

    def test_a_name_without_a_test_fails(self):
        skipped = (0, results(SLEEP, ("a.week.WeekTest", "waits", "<skipped/>")))
        for name in ("SleepTest.gone", "WeekTest"):
            code, log, _, calls = self.run_script(f"SleepTest {name}", "3", [skipped])
            self.assertEqual((code, len(calls)), (1, 1), log)
            self.assertIn("::error::No test ran for a.", log)

    def test_a_parameterized_test_counts(self):
        case = (0, results(("a.sleep.SleepTest", "adds[a.b]", "")))
        for name in ("SleepTest", "SleepTest.adds", "SleepTest.a*"):
            self.assertEqual(self.run_script(name, rounds=[case])[0], 0)


if __name__ == "__main__":
    unittest.main()
