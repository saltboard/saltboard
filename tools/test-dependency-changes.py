#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Tests for tools/dependency-changes.py: the repository's own build scripts, changed in a throwaway git repository.

Run: python3 tools/test-dependency-changes.py
"""

import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP = "android/app/build.gradle.kts"
BUILD = "android/build.gradle.kts"
WORKFLOW = ".github/workflows/ci.yml"


class DependencyChangesTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.repo = Path(folder.name)
        tracked = self.run_in(ROOT, "git", "ls-files", "android/*.gradle.kts", "android/gradle", "android/build-logic")
        for name in [*tracked.splitlines(), "android/gradle.properties", WORKFLOW, "tools/dependency-changes.py"]:
            (self.repo / name).parent.mkdir(parents=True, exist_ok=True)
            shutil.copy(ROOT / name, self.repo / name)
        self.git("init", "-q")
        self.commit()

    def run_in(self, folder, *command):
        return subprocess.run(command, cwd=folder, check=True, capture_output=True, text=True).stdout

    def git(self, *arguments):
        identity = ["-c", "user.name=test", "-c", "user.email=test@example.com", "-c", "commit.gpgsign=false"]
        return self.run_in(self.repo, "git", *identity, *arguments)

    def commit(self):
        self.git("add", "-A")
        self.git("commit", "-q", "--allow-empty", "-m", "test")

    def edit(self, name, old, new):
        path = self.repo / name
        text = path.read_text()
        self.assertIn(old, text, f"{name} changed: adapt this test")
        path.write_text(text.replace(old, new, 1))

    def changes(self):
        """What the script prints for the edits since the last commit."""
        self.commit()
        return self.run_in(self.repo, "python3", "tools/dependency-changes.py", "HEAD~1").splitlines()

    def write(self, name, text):
        path = self.repo / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(text.encode())

    def append(self, name, text):
        with (self.repo / name).open("a") as file:
            file.write(text)

    def test_nothing_that_matters(self):
        self.edit(APP, "dependencies {", "// A comment with \"libs.x\" { and /* in it.\ndependencies   {\n\n")
        self.edit(APP, 'exceptionFormat = org', 'showStandardStreams = true\n        exceptionFormat = org')
        self.edit(APP, "buildConfig = true", "// a line of its own\n        buildConfig = true // and one behind")
        self.append(APP, '\ntasks.register("hello") { doLast { println("${"}"} {" + \'"\') } }\n')
        self.edit(WORKFLOW, "name: CI", "name: CI # changed")
        for name in ["android/app/src/main/New.kt", "android/docs/new.md", "android/app/proguard-rules.pro", "a.toml"]:
            self.write(name, "val a = 1\n")
        self.assertEqual([], self.changes())

    def test_dependencies_of_a_build_script(self):
        for old, new in [
            ("dependencies {", 'dependencies {\n    implementation("a.b:c:1.0")'),
            ("implementation(libs.", "api(libs."),
            ("plugins {", 'plugins {\n    id("x")'),
            ("compose = true", "compose = false"),
            ('robolectricJars")', 'robolectricJar")'),
        ]:
            with self.subTest(new):
                self.edit(APP, old, new)
                self.assertEqual([APP], self.changes())

    def test_a_task_or_block_that_brings_a_dependency(self):
        for text in [
            'tasks.register("a") { inputs.files(configurations.detachedConfiguration()) }',
            'tasks.register<JavaExec>("b") { classpath = other }',
            'tasks.register("c") { x("com.example:tool:1.2.3") }',
            'val more = listOf("anything")',
            # No word that names a dependency, or not in one piece.
            'tasks.register("d") { project.getDependencies().add(where, "com.example" + ":tool:" + version) }',
            'tasks.register("e") { println("${extra("tool")}") }',
            'tasks.register("f") { println("$extra") }',
            "tasks.register(\"g\") { `extra tool`() }",
            'tasks.withType<Test>().configureEach { android.buildFeatures.compose = false }',
            "tasks.withType<Tool> { }",
            # A second statement on the line, and one on the next line.
            'tasks.register("h") { }; extra()',
            'tasks.register("i") { }\n    .also { extra() }',
            '// a comment that a lone carriage return ends\rextra()',
        ]:
            with self.subTest(text):
                self.append(BUILD, f"\n{text}\n")
                self.assertEqual([BUILD], self.changes())

    def test_a_change_that_a_character_hides(self):
        """The first quotation mark is a character: a reader that takes it for a string sees a comment behind it."""
        self.append(APP, "\nval a = '\"'; val b = \"//1\"\n")
        self.changes()
        self.edit(APP, "//1", "//2")
        self.assertEqual([APP], self.changes())

    def test_a_script_that_is_not_understood(self):
        for text in ["/* no end", 'val a = "no end', "tasks.x { ", "}", "val a = 'ab'", 'val a = $$"""${"""', '"${"']:
            with self.subTest(text):
                self.append(APP, f"\n{text}\n")
                self.assertEqual([APP], self.changes())
                self.git("reset", "-q", "--hard", "HEAD~1")

    def test_windows_line_ends(self):
        path = self.repo / APP
        path.write_bytes(path.read_bytes().replace(b"\n", b"\r\n"))
        self.assertEqual([], self.changes())
        path.write_bytes(path.read_bytes().replace(b"dependencies {", b'dependencies {\r\n    api("a:b:1")', 1))
        self.assertEqual([APP], self.changes())

    def test_new_files_that_gradle_reads(self):
        """Gradle prefers build.gradle to build.gradle.kts, and builds buildSrc without being told."""
        for name in [
            "android/settings.gradle",
            "android/app/build.gradle",
            "android/app/gradle.properties",
            "android/app/libs/tool.jar",
            "android/buildSrc/src/main/kotlin/Tool.kt",
            "android/build-logic/src/main/kotlin/Tool.kt",
            "android/more.toml",
            "android/\u0142/build.gradle.kts",
            "shared/tool.gradle.kts",
            "shared/tools.versions.toml",
            "tools/resolve-dependencies.init.gradle",
        ]:
            with self.subTest(name):
                self.write(name, "\n")
                self.assertEqual([name], self.changes())

    def test_a_renamed_build_script(self):
        (self.repo / APP).rename(self.repo / "android/app/app.gradle.kts")
        self.assertEqual(["android/app/app.gradle.kts", APP], self.changes())

    def test_new_and_deleted_build_scripts(self):
        new = "android/other/build.gradle.kts"
        (self.repo / "android/other").mkdir()
        (self.repo / new).write_text("dependencies { }\n")
        self.assertEqual([new], self.changes())
        (self.repo / new).unlink()
        self.assertEqual([new], self.changes())

    def test_files_that_always_count(self):
        for name, old, new in [
            ("android/gradle/libs.versions.toml", "[versions]", "[versions]\n# a comment"),
            ("android/gradle/verification-metadata.xml", "<components>", "<components> "),
            ("android/settings.gradle.kts", "google()", "google() // first"),
            ("android/gradle.properties", "caching=true", "caching=false"),
            ("android/build-logic/build.gradle.kts", "plugins {", "plugins { // comment"),
        ]:
            with self.subTest(name):
                self.edit(name, old, new)
                self.assertEqual([name], self.changes())

    def test_the_workflow(self):
        for old, new in [
            ("GRADLE_VERSION: ", "GRADLE_VERSION:  "),
            ("gradle-version: ${{ env.GRADLE_VERSION }}", 'gradle-version: "9.0"'),
            ('java-version: "21"', 'java-version: "25"'),
            ("env:\n", "env:\n  ORG_GRADLE_PROJECT_a: b\n"),
        ]:
            with self.subTest(new):
                self.edit(WORKFLOW, old, new)
                self.assertEqual([WORKFLOW], self.changes())


if __name__ == "__main__":
    unittest.main()
