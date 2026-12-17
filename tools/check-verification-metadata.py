#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Checks that Gradle dependency verification stays on (CONTRIBUTING.md "Dependency verification").

Fails when
 1. android/gradle/verification-metadata.xml is missing or is not a Gradle verification file;
 2. <verify-metadata> is not true (POM and Gradle module metadata are verified too);
 3. <trusted-artifacts> trusts anything but sources and javadoc jars, which IDEs download and builds never use;
 4. a component has no artifacts, or an artifact has no SHA-256 checksum (a SHA-1 or MD5 alone is too weak);
 5. android/gradle.properties, a workflow or an action turns verification off or lenient, or a workflow or
    an action writes the file (--write-verification-metadata, which skips verification; only
    tools/write-verification-metadata.sh does that);
 6. a build script or build-logic source sets the verification mode itself (DependencyVerificationMode);
 7. a setup-gradle step that can save the Gradle cache does not set `cache-cleanup: never`: verification reads
    the cached .pom and .module files without marking them used, so setup-gradle's cleanup deletes them and every
    later job downloads them again, until Maven Central answers HTTP 429 (#210).
Usage: tools/check-verification-metadata.py [<repository root>]
"""

import pathlib
import re
import sys
import xml.etree.ElementTree as ET

NS = "{https://schema.gradle.org/dependency-verification}"
METADATA = "android/gradle/verification-metadata.xml"
ALLOWED_TRUST = {
    (".*-javadoc[.]jar", "true"),
    (".*-sources[.]jar", "true"),
}
# A switch that turns verification off or makes it lenient, or a run that writes the file instead of verifying.
WEAKENING = re.compile(
    r"dependency[.-]verification(?:\s*[=:]\s*|\s+)['\"]?(?:off|lenient)"
    r"|\s-F\s*['\"]?(?:off|lenient)"
    r"|--write-verification-metadata",
    re.IGNORECASE,
)
# The build setting the mode in code (startParameter.dependencyVerificationMode); no build script needs it.
BUILD_WEAKENING = re.compile(r"[Dd]ependencyVerificationMode")

SETUP_GRADLE = re.compile(r"^(\s*)(?:-\s+)?uses:\s*gradle/actions/setup-gradle@")

errors = []


def error(path, message):
    errors.append(f"::error file={path}::{message}")


def check_metadata(root):
    path = root / METADATA
    if not path.is_file():
        error(METADATA, "missing: run tools/write-verification-metadata.sh (CONTRIBUTING.md \"Dependency verification\")")
        return
    try:
        tree = ET.parse(path).getroot()
    except ET.ParseError as e:
        error(METADATA, f"not valid XML: {e}")
        return
    if tree.tag != f"{NS}verification-metadata":
        error(METADATA, "not a Gradle dependency verification file")
        return
    config = tree.find(f"{NS}configuration")
    verify = config.findtext(f"{NS}verify-metadata") if config is not None else None
    if (verify or "").strip() != "true":
        error(METADATA, "<verify-metadata> must be true")
    for trust in [t for block in tree.iter(f"{NS}trusted-artifacts") for t in block]:
        key = (trust.get("file"), trust.get("regex"))
        if trust.tag != f"{NS}trust" or set(trust.attrib) != {"file", "regex"} or key not in ALLOWED_TRUST:
            error(METADATA, f"trusted artifact not allowed: {dict(trust.attrib)} (only sources and javadoc jars)")
    components = tree.find(f"{NS}components")
    count = 0
    for component in components if components is not None else []:
        name = ":".join(component.get(k, "?") for k in ("group", "name", "version"))
        artifacts = component.findall(f"{NS}artifact")
        if not artifacts:
            error(METADATA, f"{name} has no artifacts")
        for artifact in artifacts:
            count += 1
            if artifact.find(f"{NS}sha256") is None:
                error(METADATA, f"{name} {artifact.get('name')} has no sha256 checksum")
    if count == 0:
        error(METADATA, "no artifact checksums: run tools/write-verification-metadata.sh")


def check_switches(root):
    files = [root / "android/gradle.properties"]
    github = root / ".github"
    if github.is_dir():
        files += sorted(p for p in github.rglob("*") if p.suffix in (".yml", ".yaml") and p.is_file())
    for path in files:
        if not path.is_file():
            continue
        rel = path.relative_to(root).as_posix()
        for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            if line.lstrip().startswith("#"):
                continue
            if WEAKENING.search(line):
                error(f"{rel},line={number}", "dependency verification must stay strict here")
    android = root / "android"
    scripts = [*android.rglob("*.gradle.kts"), *android.glob("build-logic/src/**/*.kt")]
    # Generated files under build/ and .gradle/ are skipped (build-logic is a source folder, not build/).
    for path in sorted(p for p in scripts if not {"build", ".gradle"} & set(p.relative_to(android).parts[:-1])):
        rel = path.relative_to(root).as_posix()
        for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            if BUILD_WEAKENING.search(line):
                error(f"{rel},line={number}", "the build must not set the dependency verification mode")


def setup_gradle_steps(lines):
    """(line number, {input: value}) of every setup-gradle step: the `with:` inputs of the step that `uses:` it."""
    for index, line in enumerate(lines):
        match = SETUP_GRADLE.match(line)
        if not match:
            continue
        # The step's keys are indented like `uses:` after a leading "- "; its inputs deeper, under `with:`.
        key_indent = len(match.group(1)) + (2 if line.lstrip().startswith("-") else 0)
        inputs, in_with = {}, False
        for following in lines[index + 1:]:
            stripped = following.strip()
            if not stripped or stripped.startswith("#"):
                continue
            indent = len(following) - len(following.lstrip())
            if indent < key_indent or (indent == key_indent and stripped.startswith("-")):
                break
            if indent == key_indent:
                in_with = stripped == "with:"
            elif in_with and ":" in stripped:
                key, value = stripped.split(":", 1)
                inputs[key.strip()] = value.split(" #")[0].strip().strip("'\"")
        yield index + 1, inputs


def saves_cache(inputs):
    """Whether a setup-gradle step with these `with:` inputs can save the cache: `cache-disabled: true` and
    `cache-read-only: true` keep it from saving, unless `cache-write-only: true` overrides `cache-read-only`."""
    if inputs.get("cache-disabled") == "true":
        return False
    return inputs.get("cache-read-only") != "true" or inputs.get("cache-write-only") == "true"


def check_cache_cleanup(root):
    github = root / ".github"
    if not github.is_dir():
        return
    for path in sorted(p for p in github.rglob("*") if p.suffix in (".yml", ".yaml") and p.is_file()):
        rel = path.relative_to(root).as_posix()
        for number, inputs in setup_gradle_steps(path.read_text(encoding="utf-8").splitlines()):
            if not saves_cache(inputs):
                continue
            if inputs.get("cache-cleanup") != "never":
                error(f"{rel},line={number}", "a setup-gradle step that saves the cache sets 'cache-cleanup: never': "
                      "the cleanup deletes the .pom and .module files that verification needs (#210)")


def main():
    root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else pathlib.Path(__file__).resolve().parent.parent)
    check_metadata(root)
    check_switches(root)
    check_cache_cleanup(root)
    for line in errors:
        print(line)
    if errors:
        return 1
    print(f"{METADATA}: dependency verification is on, every artifact has a SHA-256 checksum.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
