#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Prints what a change touches that can change the dependencies of the Gradle build; nothing when nothing can.

    tools/dependency-changes.py <base commit>

ci.yml ("Dependency verification") writes the checksums only when this prints something. It compares HEAD with the
base and rather names a file once too often than misses one: any change counts to the version catalog, the checksum
file, the Gradle settings and properties, build-logic, the script that writes the checksums and the Gradle version
of ci.yml. In the other build scripts (*.gradle.kts) a change counts unless it is only in comments, in whitespace or
in statements known to declare no dependency (HARMLESS), and those count too when they name a configuration.
"""

import re
import subprocess
import sys

# Every change of these files counts (pathspecs of git diff).
ALWAYS = [
    "android/gradle",
    "android/gradle.properties",
    "android/settings.gradle.kts",
    "android/build-logic",
    "tools/write-verification-metadata.sh",
    "tools/dependency-changes.py",
]
SCRIPTS = ":(glob)android/**/*.gradle.kts"
WORKFLOW = ".github/workflows/ci.yml"

# Statements of a build script that declare no dependency: how tasks run, and parts of the android block.
HARMLESS = re.compile(r"tasks\s*\.")
HARMLESS_ANDROID = re.compile(r"(defaultConfig|signingConfigs|packaging)\s*\{")
# With one of these words in it, such a statement may still bring a dependency.
SUSPECT = re.compile(
    r"\blibs\b|\bdependencies\b|configurations?\b|classpath|\bplugins?\b|repositor|\bapply\b|(?<!inputs\.)\bfiles\s*\("
    r"|jacoco|toolchain"
    r"|\"[^\"\s:]+:[^\"\s:]+(:[^\"\s]*)?\"",
    re.IGNORECASE,
)


def end_of_string(text: str, start: int) -> int:
    """The index after the Kotlin string that starts at [start], templates included."""
    quote = '"""' if text.startswith('"""', start) else '"'
    i = start + len(quote)
    while i < len(text):
        if quote == '"' and text[i] == "\\":
            i += 2
        elif text.startswith("${", i):
            i += 2
            depth = 1
            while depth:
                if text[i] == '"':
                    i = end_of_string(text, i)
                    continue
                depth += {"{": 1, "}": -1}.get(text[i], 0)
                i += 1
        elif text.startswith(quote, i):
            i += len(quote)
            while quote == '"""' and text.startswith('"', i):
                i += 1
            return i
        else:
            i += 1
    raise ValueError("a string without an end")


def end_of_comment(text: str, start: int) -> int:
    """The index after the comment that starts at [start]; block comments nest in Kotlin."""
    if text.startswith("//", start):
        end = text.find("\n", start)
        return len(text) if end < 0 else end
    depth, i = 1, start + 2
    while depth:
        if text.startswith("/*", i):
            depth, i = depth + 1, i + 2
        elif text.startswith("*/", i):
            depth, i = depth - 1, i + 2
        elif i >= len(text):
            raise ValueError("a comment without an end")
        else:
            i += 1
    return i


def statements(text: str) -> list[str]:
    """The top-level statements of [text], without comments and with single spaces; a line break ends one."""
    found, current, depth, i = [], "", 0, 0
    while i < len(text):
        char = text[i]
        if char == '"':
            end = end_of_string(text, i)
            current += text[i:end]
            i = end
            continue
        if text.startswith(("//", "/*"), i):
            i = end_of_comment(text, i)
            char = " "
            current += char
            continue
        depth += {"(": 1, "[": 1, "{": 1, ")": -1, "]": -1, "}": -1}.get(char, 0)
        if depth < 0:
            raise ValueError("a bracket without a start")
        if char == "\n" and depth == 0:
            found.append(current.strip())
            current = ""
        elif not char.isspace():
            current += char
        elif not current.endswith((" ", "\n")):
            # A line break inside a block still separates its statements.
            current += "\n" if char == "\n" else " "
        elif char == "\n":
            current = current[:-1] + "\n"
        i += 1
    if depth:
        raise ValueError("a bracket without an end")
    return [statement for statement in [*found, current.strip()] if statement]


def relevant(text: str, harmless: re.Pattern = HARMLESS) -> list[str]:
    """The statements of a build script that can change its dependencies."""
    kept = []
    for statement in statements(text):
        if re.match(r"android\s*\{", statement) and statement.endswith("}"):
            body = statement[statement.index("{") + 1 : -1]
            kept += ["android {", *relevant(body, HARMLESS_ANDROID), "}"]
        elif not harmless.match(statement) or SUSPECT.search(statement):
            kept.append(statement)
    return kept


def git(*arguments: str) -> str:
    return subprocess.run(["git", *arguments], check=True, capture_output=True, text=True).stdout


def content(commit: str, path: str) -> str:
    """The file at [commit], empty when it is not there."""
    return git("show", f"{commit}:{path}") if git("ls-tree", commit, "--", path) else ""


def gradle_version(workflow: str) -> list[str]:
    return re.findall(r"^\s*GRADLE_VERSION:.*$", workflow, re.MULTILINE)


def changes(base: str) -> list[str]:
    found = git("diff", "--name-only", "--no-renames", base, "HEAD", "--", *ALWAYS).splitlines()
    for path in git("diff", "--name-only", "--no-renames", base, "HEAD", "--", SCRIPTS).splitlines():
        if path in found:
            continue
        try:
            same = relevant(content(base, path)) == relevant(content("HEAD", path))
        except (ValueError, IndexError):
            same = False  # Not understood: it counts.
        if not same:
            found.append(path)
    if gradle_version(content(base, WORKFLOW)) != gradle_version(content("HEAD", WORKFLOW)):
        found.append(f"{WORKFLOW} (GRADLE_VERSION)")
    return found


if __name__ == "__main__":
    print("\n".join(changes(sys.argv[1])), end="")
