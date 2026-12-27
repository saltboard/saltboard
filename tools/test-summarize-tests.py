#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Tests for tools/summarize-tests.py with synthetic test sources, results and coverage reports.
Run: tools/test-summarize-tests.py
"""

import pathlib
import subprocess
import sys
import tempfile
import unittest

SCRIPT = pathlib.Path(__file__).resolve().with_name("summarize-tests.py")
SOURCES = {
    "SleepTest.kt": "package a.sleep\n\nclass SleepTest {\n}\n",
    "WeekTest.kt": "package a.week\n\ninternal class WeekTest(val x: Int) : BaseTest()\n\nabstract class BaseTest\n",
    "RtlPreviewRenderTest.kt": "package a.chart\n\nclass RtlPreviewRenderTest\n",
}


def result(name, tests=2, time="1.5", failures=0):
    return (f"test-results/TEST-{name}.xml",
            f'<testsuite name="{name}" tests="{tests}" skipped="0" failures="{failures}" errors="0" time="{time}"/>')


def report(*lines):
    """A Kover report of one file with (line number, covered instructions)."""
    inside = "".join(f'<line nr="{nr}" mi="1" ci="{ci}" mb="0" cb="0"/>' for nr, ci in lines)
    return ("reports/kover/reportDebug.xml",
            f'<report><package name="a/sleep"><sourcefile name="Sleep.kt">{inside}</sourcefile></package></report>')


SLEEP, WEEK = result("a.sleep.SleepTest"), result("a.week.WeekTest", tests=3, time="4.0")


class SummarizeTests(unittest.TestCase):
    def summarize(self, parts, sources=SOURCES):
        """Exit code, summary and errors for {part: [(file, text)]}."""
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            (root / "sources").mkdir()
            for name, text in sources.items():
                (root / "sources" / name).write_text(text)
            for part, files in parts.items():
                (root / "parts" / part).mkdir(parents=True)
                for name, text in files:
                    file = root / "parts" / part / name
                    file.parent.mkdir(parents=True, exist_ok=True)
                    file.write_text(text)
            done = subprocess.run([sys.executable, SCRIPT, root / "sources", root / "parts"],
                                  capture_output=True, text=True, check=False)
            return done.returncode, done.stdout, done.stderr

    def fails(self, message, parts, sources=SOURCES):
        code, summary, errors = self.summarize(parts, sources)
        self.assertEqual(code, 1, errors)
        self.assertIn(f"::error::{message}\n", errors)
        self.assertIn(f"- {message}\n", summary)

    def test_every_class_once_passes_and_the_numbers_are_added_up(self):
        code, summary, errors = self.summarize({"part-1": [SLEEP], "part-2": [WEEK]})
        self.assertEqual((code, errors), (0, ""))
        self.assertIn("**5 tests** in 2 classes, 0 skipped, 0 failed; 6 s of test time.", summary)
        self.assertIn("| part-1 | 1 | 2 | 2 |\n| part-2 | 1 | 3 | 4 |\n", summary)
        self.assertIn("| WeekTest | 3 | 4.0 |\n| SleepTest | 2 | 1.5 |\n", summary)

    def test_failed_tests_are_counted(self):
        _, summary, _ = self.summarize({"part-1": [result("a.sleep.SleepTest", failures=1)], "part-2": [WEEK]})
        self.assertIn("1 failed", summary)

    def test_a_class_in_no_part_fails(self):
        self.fails("a.week.WeekTest ran in no part.", {"part-1": [SLEEP], "part-2": []})

    def test_a_class_without_a_test_that_ran_fails(self):
        self.fails("a.week.WeekTest ran in no part.", {"part-1": [SLEEP, result("a.week.WeekTest", tests=0)]})

    def test_no_parts_fail(self):
        self.fails("a.sleep.SleepTest ran in no part.", {})

    def test_a_class_in_two_parts_fails(self):
        self.fails("a.sleep.SleepTest ran more than once: part-1, part-2.",
                   {"part-1": [SLEEP], "part-2": [SLEEP, WEEK]})

    def test_a_class_that_the_sources_do_not_show_fails(self):
        self.fails("a.week.WeekChecks ran but is not among the test classes of the sources: a test class is a top-level "
                   "class whose name ends in Test.", {"part-1": [SLEEP, WEEK, result("a.week.WeekChecks")]})

    def test_no_sources_fail(self):
        self.fails("No test classes in the sources.", {"part-1": [SLEEP]}, sources={})

    def test_a_line_is_covered_when_any_part_ran_it(self):
        _, summary, _ = self.summarize({"part-1": [SLEEP, report((1, 0), (2, 5), (3, 0), (4, 1))],
                                        "part-2": [WEEK, report((1, 3), (2, 0), (3, 0), (4, 1))]})
        self.assertIn("| **Total** | 3 / 4 | 75.0 % |\n| a.sleep | 3 / 4 | 75.0 % |\n", summary)

    def test_no_report_at_all_says_where_coverage_is_measured(self):
        _, summary, _ = self.summarize({"part-1": [SLEEP], "part-2": [WEEK]})
        self.assertIn("No coverage report: CI measures coverage on main only.", summary)

    def test_a_part_without_a_report_is_named(self):
        code, summary, _ = self.summarize({"part-1": [SLEEP, report((1, 1))], "part-2": [WEEK]})
        self.assertEqual(code, 0)
        self.assertIn("No coverage: no report from part-2.", summary)


if __name__ == "__main__":
    unittest.main()
