#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Compiles the app and runs only the chosen unit test classes, as often as asked.

    TEST_CLASSES="LoginViewModelTest ShareCardModelFormatTest.the*" TEST_REPEAT=5 tools/run-focused-tests.py

The "Focused tests" workflow (focused-tests.yml, CONTRIBUTING.md) runs it to check a fix or a flaky test without a full
CI run. A name is a test class, with or without its package, optionally with a method; `*` stands for any part of the
class or method name. Every name must match a class in the test sources before anything is built, and Gradle gets the
full names of the matched classes: with several `--tests`, Gradle itself fails only when none of them matches.
Each round runs the tests again (`--rerun`: neither "up to date" nor from the build cache), and a failed round does
not stop the next one, so the result says how often a test fails.
"""

import fnmatch
import html
import os
import re
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path

ANDROID = Path(__file__).resolve().parent.parent / "android"
# More is the work of the full CI run.
MAX_CLASSES = 20
MAX_REPEAT = 20
NAME = re.compile(r"(?P<package>(?:[a-z][a-z0-9_]*\.)*)(?P<name>[A-Z*][A-Za-z0-9_*]*)(?:\.(?P<method>[A-Za-z0-9_*]+))?")
PACKAGE = re.compile(r"^package ([\w.]+)$", re.MULTILINE)
CLASS = re.compile(r"^(?:internal )?class (\w+Test)\b", re.MULTILINE)


class InputError(Exception):
    """A wrong input; the message says what is allowed."""


def test_classes(sources: Path) -> list[str]:
    """The full names of the test classes; their names end in "Test"."""
    found = []
    for file in sorted(sources.rglob("*.kt")):
        text = file.read_text("utf-8")
        if package := PACKAGE.search(text):
            found += [f"{package[1]}.{name}" for name in CLASS.findall(text)]
    return found


def select(names: str, classes: list[str]) -> list[str]:
    """The `--tests` filters for the names of the input: `package.Class` or `package.Class.method`."""
    filters = []
    for name in re.split(r"[\s,]+", names.strip()):
        match = NAME.fullmatch(name)
        if not match:
            raise InputError(f"{ascii(name)} is not a test class: use names such as LoginViewModelTest, "
                             "ShareCardModelFormatTest.the* or Qa*Test, separated by spaces or commas.")
        found = [c for c in classes if fnmatch.fnmatchcase(c.rpartition(".")[2], match["name"])
                 and c.startswith(match["package"])]
        if not found:
            raise InputError(f"No test class matches {name}. Test classes are in android/app/src/test/kotlin.")
        filters += [f"{c}.{match['method']}" if match["method"] else c for c in found]
    filters = list(dict.fromkeys(filters))
    if len(filters) > MAX_CLASSES:
        raise InputError(f"The names match {len(filters)} classes, at most {MAX_CLASSES} run here; CI runs all of them.")
    return filters


def repeat_count(value: str) -> int:
    if not re.fullmatch(r"[0-9]{1,3}", value) or not 1 <= int(value) <= MAX_REPEAT:
        raise InputError(f"repeat must be a whole number from 1 to {MAX_REPEAT}.")
    return int(value)


def read_results(folder: Path) -> dict[str, str | None]:
    """Each test that ran, `package.Class.method`, with the first line of its failure or None. Skipped ones are left out."""
    results = {}
    for file in sorted(folder.glob("TEST-*.xml")):
        for case in ET.parse(file).getroot().iter("testcase"):
            if case.find("skipped") is None:
                failure = case.find("failure")
                lines = [] if failure is None else (failure.get("message") or "").strip().splitlines() or ["no message"]
                results[f"{case.get('classname')}.{case.get('name')}"] = lines[0][:300] if lines else None
    return results


def ran(wanted: str, results: dict[str, str | None]) -> bool:
    """Whether a test of the filter ran. A parameterized test is reported as `method[parameters]`."""
    return any(fnmatch.fnmatchcase(test.partition("[")[0], pattern)
               for test in results for pattern in (wanted, f"{wanted}.*"))


def run(filters: list[str], repeat: int, android: Path) -> list[str]:
    """Runs the rounds and returns the problems, one line each."""
    results = android / "app/build/test-results/testDebugUnitTest"
    command = ["gradle", ":app:testDebugUnitTest", "--rerun", *(part for f in filters for part in ("--tests", f))]
    failed, messages = Counter(), {}
    for number in range(1, repeat + 1):
        print(f"Round {number} of {repeat}", flush=True)
        shutil.rmtree(results, ignore_errors=True)
        exit_code = subprocess.run(command, cwd=android, check=False).returncode
        outcome = read_results(results)
        problems = {test: message for test, message in outcome.items() if message is not None}
        if exit_code != 0 and not problems:
            return [f"Gradle failed in round {number} without a failing test (a compile error or a method that does not "
                    "exist, for example); see the log."]
        print(f"Round {number}: {len(outcome)} tests ran, {len(problems)} failed.", flush=True)
        if missing := [f for f in filters if not ran(f, outcome)]:
            return [f"No test ran for {', '.join(missing)}: no such method, all tests skipped, or a render test, which "
                    "runs only in its own workflow.", *(f"{test} failed: {problems[test]}" for test in problems)]
        failed.update(problems.keys())
        messages |= problems
    return [f"{test} failed in {count} of {repeat} rounds: {messages[test]}" for test, count in failed.most_common()]


def main() -> int:
    try:
        repeat = repeat_count(os.environ.get("TEST_REPEAT", "1").strip())
        filters = select(os.environ.get("TEST_CLASSES", ""), test_classes(ANDROID / "app/src/test/kotlin"))
        problems = run(filters, repeat, ANDROID)
        done = "One round of:" if repeat == 1 else f"{repeat} rounds of:"
    except InputError as error:
        filters, problems, done = [], [str(error)], "Nothing ran."
    lines = ["### Focused tests", "", "**Failed**" if problems else "**Passed**", "", done, "",
             *(f"- `{f}`" for f in filters), "", *(f"- {html.escape(p)}" for p in problems)]
    if summary := os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(summary, "a", encoding="utf-8") as out:
            out.write("\n".join(lines) + "\n")
    for problem in problems:
        print("::error::" + problem.replace("%", "%25"))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
