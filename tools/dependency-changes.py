#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Prints what a change touches that can change the dependencies of the Gradle build; nothing when nothing can.

    tools/dependency-changes.py <base commit>

ci.yml ("Dependency verification") writes the checksums only when this prints something. It compares HEAD with the
base and knows what does not count, so that everything else does: every file of android/ counts except the app's
sources, docs and settings of the checkers (OTHER), and every Gradle file elsewhere. In the two build scripts
(SCRIPTS) a change counts unless it is only in comments, in whitespace, or in `tasks.…` statements that use no
name outside KNOWN.
"""

import re
import subprocess
import sys

BUILD = "android/"
# Files of android/ that Gradle's dependencies never come from.
OTHER = re.compile(
    r"android/(app/src/|docs/|config/detekt/"
    r"|(app/lint-baseline\.xml|app/proguard-rules\.pro|\.editorconfig|\.gitignore|AGENTS\.md|CLAUDE\.md)$)"
)
# Gradle files count wherever they are: a build can include or apply them.
GRADLE = re.compile(r"(^|/)([^/]*\.gradle(\.[^/]*)?|gradle\.properties|[^/]*\.versions\.toml)$")
TOOLS = ["tools/write-verification-metadata.sh", "tools/dependency-changes.py"]
SCRIPTS = ["android/build.gradle.kts", "android/app/build.gradle.kts"]

# The Gradle and Java version and Gradle's environment: they choose the variants and versions of plugins.
WORKFLOW = ".github/workflows/ci.yml"
WORKFLOW_LINES = re.compile(r"^.*(?:GRADLE_|gradle-version|java-version).*$", re.MULTILINE | re.IGNORECASE)

# A statement that says how tasks run declares no dependency as long as it uses only the names below, those of the
# test settings. A name that is missing here only starts the job once more than needed; a name that can reach a
# configuration, a dependency or an extension stays out.
HARMLESS = re.compile(r"tasks\s*\.")
KNOWN = set(
    """
    tasks withType Test configureEach register doLast doFirst group description println
    inputs outputs upToDateWhen doNotCacheIf files robolectricJars withPropertyName systemProperty robolectricJarDir
    testLogging events exceptionFormat showStandardStreams org gradle api testing logging TestExceptionFormat FULL
    include exclude it in isDirectory testPart maxHeapSize maxParallelForks forkEvery jvmArgs
    Runtime getRuntime availableProcessors coerceIn coerceAtLeast coerceAtMost
    rtlPreviews qaScreenshots qaScreenshotInputs forEach name value lowercase
    layout buildDirectory dir file get asFile path providers environmentVariable gradleProperty orNull orEmpty
    val if else true false null
    """.split()
)
CHARACTER = re.compile(r"'(\\u[0-9a-fA-F]{4}|\\.|[^'\\\n])'")


def end_of_string(text: str, start: int) -> int:
    """The index after the Kotlin string that starts at [start], templates included."""
    if text[start - 1 : start] == "$":
        raise ValueError("a string with its own template sign")
    quote = '"""' if text.startswith('"""', start) else '"'
    i = start + len(quote)
    while i < len(text):
        if quote == '"' and text[i] == "\\":
            i += 2
        elif text.startswith("${", i):
            i = end_of_template(text, i)
        elif text.startswith(quote, i):
            i += len(quote)
            while quote == '"""' and text.startswith('"', i):
                i += 1
            return i
        elif quote == '"' and text[i] == "\n":
            break
        else:
            i += 1
    raise ValueError("a string without an end")


def end_of_template(text: str, start: int) -> int:
    """The index after the `${…}` that starts at [start]."""
    depth, i = 1, start + 2
    while depth:
        if i >= len(text):
            raise ValueError("a template without an end")
        end = end_of_token(text, i)
        if end == i:
            depth += {"{": 1, "}": -1}.get(text[i], 0)
            end += 1
        i = end
    return i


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


def end_of_token(text: str, start: int) -> int:
    """The index after the string, character or comment that starts at [start], or [start] when none does."""
    if text.startswith(("//", "/*"), start):
        return end_of_comment(text, start)
    if text[start] == '"':
        return end_of_string(text, start)
    if text[start] == "'":
        character = CHARACTER.match(text, start)
        if not character:
            raise ValueError("a character without an end")
        return character.end()
    return start


def statements(text: str) -> list[str]:
    """The top-level statements of [text], without comments and with single spaces; a line break or `;` ends one."""
    found, current, depth, i = [], "", 0, 0
    while i < len(text):
        char, end = text[i], end_of_token(text, i)
        if end > i and char != "/":
            current += text[i:end]
            i = end
            continue
        if end > i:  # A comment separates like a space.
            char = " "
        depth += {"(": 1, "[": 1, "{": 1, ")": -1, "]": -1, "}": -1}.get(char, 0)
        if depth < 0:
            raise ValueError("a bracket without a start")
        if char in "\n;" and depth == 0:
            found.append(current.strip())
            current = ""
        elif not char.isspace():
            current += char
        elif char == "\n":  # A line break inside a block still separates its statements.
            current = current.rstrip(" \n") + "\n"
        elif not current.endswith((" ", "\n")):
            current += " "
        i = max(end, i + 1)
    if depth:
        raise ValueError("a bracket without an end")
    return [statement for statement in [*found, current.strip()] if statement]


def names(code: str) -> set[str]:
    """The names [code] uses, those in string templates included; the text of strings is left out."""
    found, rest, i = set(), "", 0
    while i < len(code):
        end = end_of_token(code, i)
        if code[i] == '"':
            j = i
            while (j := code.find("$", j, end)) >= 0:
                if code.startswith("${", j):
                    after = end_of_template(code, j)
                    found |= names(code[j + 2 : after - 1])
                    j = after
                else:
                    found |= set(re.findall(r"\$(`|[^\W\d]\w*)", code[j:end])[:1])
                    j += 1
        rest += " " if end > i else code[i]
        i = max(end, i + 1)
    return found | {word for word in re.findall(r"\w+|`", rest) if not word[0].isdigit()}


def relevant(text: str) -> list[str]:
    """The statements of a build script that can change its dependencies."""
    return [each for each in statements(text) if not HARMLESS.match(each) or not names(each) <= KNOWN]


def git(*arguments: str) -> str:
    return subprocess.run(["git", *arguments], check=True, capture_output=True, encoding="utf-8").stdout


def content(commit: str, path: str) -> str:
    """The file at [commit], empty when it is not there."""
    return git("show", f"{commit}:{path}") if git("ls-tree", commit, "--", path) else ""


def same_dependencies(base: str, path: str) -> bool:
    try:
        return relevant(content(base, path)) == relevant(content("HEAD", path))
    except ValueError:
        return False  # Not understood: it counts.


def changes(base: str) -> list[str]:
    found = []
    # -z: names as they are, not quoted.
    for path in git("diff", "--name-only", "--no-renames", "-z", base, "HEAD").split("\0")[:-1]:
        if path in SCRIPTS:
            counts = not same_dependencies(base, path)
        elif path == WORKFLOW:
            counts = WORKFLOW_LINES.findall(content(base, path)) != WORKFLOW_LINES.findall(content("HEAD", path))
        else:
            in_build = path.startswith(BUILD) and not OTHER.match(path)
            counts = in_build or path in TOOLS or bool(GRADLE.search(path))
        if counts:
            found.append(path)
    return found


if __name__ == "__main__":
    print("\n".join(changes(sys.argv[1])), end="")
