#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Adds up the parts of the unit tests: proves that every test class ran in exactly one part, and prints a Markdown
summary of how many tests ran, the slowest classes, the parts and the line coverage.

    tools/summarize-tests.py <folder with the test sources> <folder with one folder per part>

CI runs the test classes in parallel jobs (ci.yml, "Android tests"; android/docs/code-quality-tooling.md 2). The folder
of a part holds its JUnit XML results and its Kover XML report, wherever they are in it. The test classes come from the
sources, not from the build that shares them out, so a class that no part takes is found. A missing class, one that ran
twice and one that is not in the sources are errors (exit code 1). Coverage is a review aid: a part without a report is
named, never an error.
"""

import importlib.util
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path

SLOWEST = 10
# Render images only on request (app/build.gradle.kts), never in the normal test run. The classes of the QA screenshots
# are no "…Test" by name.
ON_REQUEST = {"RtlPreviewRenderTest"}


def classes_in(sources: Path) -> set[str]:
    """The full names of the test classes, found in the same way as for "Focused tests"."""
    script = Path(__file__).resolve().with_name("run-focused-tests.py")
    spec = importlib.util.spec_from_file_location("run_focused_tests", script)
    focused = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(focused)
    return {name for name in focused.test_classes(sources) if name.rpartition(".")[2] not in ON_REQUEST}


def results(part: Path) -> list[ET.Element]:
    return [ET.parse(file).getroot() for file in sorted(part.rglob("TEST-*.xml"))]


def problems(expected: set[str], parts: dict[str, list[ET.Element]]) -> list[str]:
    ran = defaultdict(list)
    for part, suites in parts.items():
        for suite in suites:
            if int(suite.get("tests", 0)):
                ran[suite.get("name", "")].append(part)
    return [
        *(["No test classes in the sources."] if not expected else []),
        *(f"{name} ran in no part." for name in sorted(expected - ran.keys())),
        *(f"{name} ran more than once: {', '.join(where)}." for name, where in sorted(ran.items()) if len(where) > 1),
        *(f"{name} ran but is not among the test classes of the sources: a test class is a top-level class whose name "
          "ends in Test." for name in sorted(ran.keys() - expected)),
    ]


def total(suites: list[ET.Element], name: str) -> int:
    return sum(int(suite.get(name, 0)) for suite in suites)


def seconds(suites: list[ET.Element]) -> float:
    return sum(float(suite.get("time", 0)) for suite in suites)


def tests(parts: dict[str, list[ET.Element]]) -> list[str]:
    suites = [suite for part in parts.values() for suite in part]
    if not suites:
        return ["No test results."]
    slowest = sorted(suites, key=lambda suite: float(suite.get("time", 0)), reverse=True)[:SLOWEST]
    return [
        f"**{total(suites, 'tests')} tests** in {len(suites)} classes, {total(suites, 'skipped')} skipped, "
        f"{total(suites, 'failures') + total(suites, 'errors')} failed; {seconds(suites):.0f} s of test time.",
        "",
        "| Part | Classes | Tests | Seconds |",
        "|---|--:|--:|--:|",
        *(f"| {name} | {len(part)} | {total(part, 'tests')} | {seconds(part):.0f} |" for name, part in parts.items()),
        "",
        "| Slowest class | Tests | Seconds |",
        "|---|--:|--:|",
        *(f"| {s.get('name', '').rsplit('.', 1)[-1]} | {s.get('tests')} | {float(s.get('time', 0)):.1f} |" for s in slowest),
    ]


def coverage(folders: list[Path]) -> list[str]:
    """The line coverage of all parts together: a line is covered when the tests of any part ran it.
    Each source line counts once; Kover's own counters count it for every class compiled from it."""
    packages = defaultdict(dict)
    missing = []
    for folder in folders:
        reports = list(folder.rglob("reportDebug.xml"))
        if not reports:
            missing.append(folder.name)
        for report in reports:
            for package in ET.parse(report).getroot().iter("package"):
                lines = packages[package.get("name", "").replace("/", ".")]
                for source in package.iter("sourcefile"):
                    for line in source.iter("line"):
                        key = source.get("name"), line.get("nr")
                        lines[key] = lines.get(key, False) or line.get("ci") != "0"
    if len(missing) == len(folders):
        return ["No coverage report: CI measures coverage on main only."]
    if missing:
        return [f"No coverage: no report from {', '.join(missing)}."]

    def row(name: str, lines: list[bool]) -> str:
        return f"| {name} | {sum(lines)} / {len(lines)} | {100 * sum(lines) / len(lines) if lines else 0:.1f} % |"

    return [
        "| Line coverage | Lines | |",
        "|---|--:|--:|",
        row("**Total**", [covered for lines in packages.values() for covered in lines.values()]),
        *(row(name, list(lines.values())) for name, lines in sorted(packages.items()) if lines),
    ]


def main() -> int:
    sources, folder = map(Path, sys.argv[1:])
    folders = sorted(path for path in folder.iterdir() if path.is_dir()) if folder.is_dir() else []
    parts = {path.name: results(path) for path in folders}
    wrong = problems(classes_in(sources), parts)
    print("\n".join(["### Unit tests", "", *tests(parts), "", *coverage(folders)]))
    if wrong:
        print("\n".join(["", "**Not every test class ran exactly once:**", "", *(f"- {line}" for line in wrong)]))
    for line in wrong:
        print(f"::error::{line}", file=sys.stderr)
    return 1 if wrong else 0


if __name__ == "__main__":
    sys.exit(main())
