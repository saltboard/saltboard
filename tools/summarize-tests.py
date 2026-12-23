#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Prints a Markdown summary of the unit tests: how many ran, the slowest classes and the line coverage.

    tools/summarize-tests.py <folder with JUnit XML results> <Kover XML report>

CI (ci.yml, "Coverage summary") writes it to the job log and the job summary, so a change that loses tests or
coverage is visible without the reports. A review aid, not a gate: missing files are reported, never an error.
"""

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

SLOWEST = 10


def tests(folder: Path) -> list[str]:
    suites = [ET.parse(file).getroot() for file in sorted(folder.glob("TEST-*.xml"))]
    if not suites:
        return ["No test results."]

    def total(name: str) -> int:
        return sum(int(suite.get(name, 0)) for suite in suites)

    slowest = sorted(suites, key=lambda suite: float(suite.get("time", 0)), reverse=True)[:SLOWEST]
    return [
        f"**{total('tests')} tests** in {len(suites)} classes, {total('skipped')} skipped, "
        f"{total('failures') + total('errors')} failed; "
        f"{sum(float(suite.get('time', 0)) for suite in suites):.0f} s of test time.",
        "",
        "| Slowest class | Tests | Seconds |",
        "|---|--:|--:|",
        *(f"| {s.get('name', '').rsplit('.', 1)[-1]} | {s.get('tests')} | {float(s.get('time', 0)):.1f} |" for s in slowest),
    ]


def lines(element: ET.Element) -> tuple[int, int]:
    """The covered and all lines of a report or package."""
    counter = element.find("counter[@type='LINE']")
    if counter is None:
        return 0, 0
    covered = int(counter.get("covered", 0))
    return covered, covered + int(counter.get("missed", 0))


def coverage(report: Path) -> list[str]:
    if not report.is_file():
        return ["No coverage report."]
    root = ET.parse(report).getroot()

    def row(name: str, element: ET.Element) -> str:
        covered, every = lines(element)
        return f"| {name} | {covered} / {every} | {100 * covered / every if every else 0:.1f} % |"

    packages = [p for p in root.findall("package") if lines(p)[1]]
    return [
        "| Line coverage | Lines | |",
        "|---|--:|--:|",
        row("**Total**", root),
        *(row(p.get("name", "").replace("/", "."), p) for p in packages),
    ]


if __name__ == "__main__":
    results, kover = map(Path, sys.argv[1:])
    print("\n".join(["### Unit tests", "", *tests(results), "", *coverage(kover)]))
