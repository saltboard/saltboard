#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Tests for tools/check-workflow-caches.py with synthetic workflows.
Run: tools/test-check-workflow-caches.py
"""

import pathlib
import subprocess
import sys
import tempfile
import textwrap
import unittest

SCRIPT = pathlib.Path(__file__).resolve().with_name("check-workflow-caches.py")
DOC = "docs/ci-cache.md"
NEEDS_NONE = "needs cache-mode: none"
NEEDS_READ = "needs cache-mode: read or none"


class CheckWorkflowCaches(unittest.TestCase):
    def check(self, *problems, files=None, **workflows):
        """Checks the workflows (name=text) and expects one error with each of the texts, in order. Errors about the
        table count only when the files have one: the other tests are not about it."""
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            texts = {f".github/workflows/{name}.yml": text for name, text in workflows.items()} | (files or {})
            for name, text in texts.items():
                path = root / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(textwrap.dedent(text))
            run = subprocess.run([sys.executable, SCRIPT, root], capture_output=True, text=True)
        self.assertEqual(run.stderr, "")
        found = [line for line in run.stdout.splitlines() if line.startswith("::error")]
        self.assertEqual(run.returncode, 1 if found else 0)
        errors = [line for line in found if DOC in texts or not line.startswith(f"::error file={DOC}::")]
        self.assertEqual(len(errors), len(problems), run.stdout)
        for error, problem in zip(errors, problems):
            self.assertIn(problem, error)

    def job(self, body, *problems, top="", files=None):
        """Checks a workflow with one job of these lines."""
        text = f"on: push\n{top}\njobs:\n  a:\n" + textwrap.indent(textwrap.dedent(body), "    ")
        self.check(*problems, w=text, files=files)

    def test_a_job_without_environment_and_secret_may_use_the_cache(self):
        self.job("""
            steps:
              - uses: actions/checkout@0
              - uses: gradle/actions/setup-gradle@0
              - uses: actions/cache@0
              - run: echo "secrets.TOKEN is only text here"
            """)

    def test_an_environment_needs_cache_mode_none(self):
        for environment in ("environment: release", "environment: {name: release}", "environment:\n  name: release",
                            '"environment": dev', "environment: ${{ inputs.where }}"):
            with self.subTest(environment):
                self.job(environment, NEEDS_NONE)
                self.job(environment + "\ncache-mode: read", NEEDS_NONE)
                self.job(environment + "\ncache-mode: write-only", NEEDS_NONE)
                self.job(environment + "\ncache-mode: none")
                self.job(environment + "\n'cache-mode': \"none\"")

    def test_a_secret_needs_cache_mode_none(self):
        for step in ("env: {T: '${{ secrets.T }}'}", "run: echo ${{secrets.T}}", "with: {t: \"${{ SECRETS['T'] }}\"}",
                     "run: |\n    echo ${{ toJSON(secrets) }}", "with: {t: \"${{ inputs.a || secrets [ 'T' ] }}\"}",
                     "run: >-\n    echo ${{ github.token\n    || secrets.T }}",
                     "run: echo ${{ format('{0}}}', secrets.T) }}"):
            with self.subTest(step):
                self.job(f"steps:\n- {step}", NEEDS_NONE)
                self.job(f"cache-mode: none\nsteps:\n- {step}")
        self.job("secrets: inherit\nuses: ./.github/workflows/b.yml", NEEDS_NONE)
        self.job("secrets: {t: x}\nuses: ./.github/workflows/b.yml", NEEDS_NONE)
        self.job("runs-on: x", NEEDS_NONE, top="env: {T: '${{ secrets.T }}'}")

    def test_one_signed_job_decides_for_the_whole_workflow(self):
        build = "steps: [{uses: actions/checkout@0}, {run: gradle assembleRelease}]"
        for sign in ("environment: release", "env: {T: '${{ secrets.T }}'}", "uses: ./b.yml\n    secrets: inherit"):
            with self.subTest(sign):
                sign = f"  sign:\n    cache-mode: none\n    needs: build\n    {sign}\n"
                self.check("job build needs cache-mode: none", w=f"jobs:\n  build:\n    {build}\n{sign}")
                self.check("job build uses no cache: actions/cache", w=(
                    f"cache-mode: none\njobs:\n  build:\n    steps: [{{uses: actions/cache@0}}]\n{sign}"))
                self.check(w=f"cache-mode: none\njobs:\n  build:\n    {build}\n{sign}")

    def test_words_that_only_look_like_the_secrets_context(self):
        self.job("steps:\n- run: echo ${{ inputs.secrets }} ${{ inputs.a }} secrets ${{ steps.my-secrets.outputs.x }}")

    def test_the_job_overrides_the_workflow(self):
        self.job("environment: release", top="cache-mode: none")
        self.job("environment: release\ncache-mode: write", NEEDS_NONE, top="cache-mode: none")
        self.job("environment: release\ncache-mode: none", top="cache-mode: read")

    def test_no_step_of_a_signed_build_asks_for_a_cache(self):
        for step, reason in {
            "uses: actions/cache@0": "actions/cache",
            "uses: 'Actions/Cache/restore@0'": "actions/cache/restore",
            "{uses: actions/cache@0, with: {path: x}}": "actions/cache",
            "uses: gradle/actions/setup-gradle@0": "cache-disabled: true",
            "uses: gradle/actions/setup-gradle@0\n  with: {cache-read-only: true}": "cache-disabled: true",
            "uses: gradle/actions/setup-gradle@0\n  with:\n    cache-disabled: false # true": "cache-disabled: true",
            "uses: gradle/actions/setup-gradle@0\n  env:\n    cache-disabled: true": "cache-disabled: true",
            "uses: actions/setup-java@0\n  with: {cache: gradle}": "cache: gradle",
            "with:\n    'cache': \"gradle\"\n  uses: actions/setup-java@0": "cache: gradle",
            "uses: actions/setup-node@0": "package-manager-cache: false",
            "uses: actions/setup-go@0": "cache: false",
        }.items():
            with self.subTest(step):
                self.job(f"environment: release\ncache-mode: none\nsteps:\n- {step}", reason)

    def test_steps_with_the_cache_switched_off(self):
        self.job("""
            environment: release
            cache-mode: none
            steps:
              - uses: actions/setup-java@0
                with: {java-version: "21"}
              - uses: gradle/actions/setup-gradle@0
                with:
                  # cache-disabled: false
                  "cache-disabled": 'true'
              - uses: actions/setup-go@0
                with: {cache: false}
              - run: "echo 'uses: actions/cache@0'"
            """)

    def test_an_alias_counts_as_what_it_stands_for(self):
        self.check(*["uses no cache: actions/cache"] * 2, w="""
            cache-mode: none
            jobs:
              a:
                steps: &steps
                  - uses: actions/cache@0
              b:
                environment: release
                steps: *steps
            """)

    def test_local_composite_actions_are_read(self):
        action = {".github/actions/x/action.yml": "runs:\n  steps:\n    - uses: ./.github/actions/y\n",
                  ".github/actions/y/action.yaml": "runs:\n  steps:\n    - uses: actions/cache@0\n"
                                                  "    - uses: ./.github/actions/x\n"}
        for uses in ("./.github/actions/x", "$/.github/actions/x"):
            with self.subTest(uses):
                self.job(f"environment: release\ncache-mode: none\nsteps:\n- uses: {uses}", "actions/cache",
                         files=action)
        self.job("steps:\n- uses: ./missing", "no action.yml")

    def test_another_commit_never_writes_the_cache(self):
        for step in ("with: {ref: '${{ inputs.sha }}'}", "with:\n    repository: a/b", "with: {REF: x}"):
            step = f"steps:\n- uses: actions/checkout@0\n  {step}"
            with self.subTest(step):
                self.job(step, NEEDS_READ)
                self.job(f"cache-mode: write\n{step}", NEEDS_READ)
                self.job(f"cache-mode: write-only\n{step}", NEEDS_READ)
                self.job(f"cache-mode: read\n{step}")
                self.job(step, top="cache-mode: none")

    def test_a_job_without_a_cache_calls_no_workflow_with_one(self):
        call = "uses: ./.github/workflows/b.yml"
        for called, problems in {
            "cache-mode: none\njobs: {x: {}, y: {}}": [],
            "cache-mode: none\njobs: {x: {}, y: {cache-mode: read}}": ["calls a workflow with a cache in job y"],
            "jobs: {x: {}, y: {cache-mode: none}}": ["calls a workflow with a cache in job x"],
        }.items():
            files = {".github/workflows/b.yml": called}
            with self.subTest(called):
                self.job(call, *problems, top="cache-mode: none", files=files)
                self.job(f"cache-mode: read\n{call}", top="cache-mode: none", files=files)
                self.job(call, files=files)

    def test_unknown_values(self):
        self.job("cache-mode: off", "job a: unknown cache-mode: off")
        self.job("cache-mode: ${{ inputs.mode }}", "unknown cache-mode")
        self.job("runs-on: x", "unknown cache-mode: None", top="cache-mode: None")

    def table(self, rows, *problems, **workflows):
        """Checks the workflows against a table with these rows."""
        self.check(*problems, files={DOC: f"| Workflow: jobs | Code | Cache | Why |\n|---|---|---|---|\n{rows}\n"},
                   **workflows)

    def test_the_table_gives_what_a_job_may_do_with_the_cache(self):
        gradle = "steps: [{uses: gradle/actions/setup-gradle@0, with: {%s}}]"
        for job, level in {
            gradle % "": "write",
            gradle % "cache-read-only: \"${{ github.ref != 'refs/heads/main' }}\"": "write",
            gradle % "cache-read-only: true": "read",
            gradle % "cache-read-only: true, cache-write-only: true": "write",
            gradle % "cache-disabled: true": "none",
            "cache-mode: read, " + gradle % "": "read",
            "cache-mode: none, " + gradle % "": "none",
            "cache-mode: write-only, " + gradle % "": "write",
            "steps: [{uses: actions/cache@0}]": "write",
            "steps: [{uses: actions/cache/restore@0}]": "read",
            "steps: [{uses: actions/setup-java@0, with: {cache: gradle}}]": "write",
            "uses: ./.github/workflows/called.yml": "write",
            "cache-mode: read, uses: ./.github/workflows/called.yml": "read",
            "uses: a/b/.github/workflows/c.yml@0": "write",
        }.items():
            called = f"jobs: {{x: {{{gradle % 'cache-disabled: true'}}}, y: {{{gradle % ''}}}}}"
            rows = "| `called.yml`: `x` | a | **none** | b |\n| `called.yml`: `y` | a | **write** | b |\n"
            with self.subTest(job):
                workflows = {"called": called, "w": f"jobs: {{a: {{{job}}}}}"}
                self.table(rows + f"| `w.yml`: `a` | a | **{level}** on `main` | b |", **workflows)
                other = "read" if level != "read" else "write"
                self.table(rows + f"| `w.yml`: `a` | a | **{other}** | b |",
                           f"job a of w.yml: the table says {other}, the workflow {level}", **workflows)
                self.table(rows, f"job a of w.yml is not in the table (cache: {level})", **workflows)

    def test_the_rows_of_the_table(self):
        build = "{steps: [{uses: gradle/actions/setup-gradle@0}]}"
        workflow = f"jobs: {{a: {build}, b: {build}, c: {{steps: [{{run: x}}]}}}}"
        good = "| `w.yml`: `a`, `b` | x | **write** | y |"
        self.table(good, w=workflow)
        self.table(f"{good}\n| `w.yml`: `c` | x | **none** | y |", w=workflow)
        self.table(f"{good}\n| `w.yml`: `c` | x | **read** | y |", "the workflow none", w=workflow)
        self.table(f"{good}\n| `w.yml`: `d` | x | **none** | y |", "no job d in w.yml", w=workflow)
        self.table(f"{good}\n| `old.yml`: `a` | x | **none** | y |", "no job a in old.yml", w=workflow)
        self.table(f"{good}\n| `w.yml`: `a` | x | **write** | y |", "twice", w=workflow)
        for row in ("| `w.yml` | x | **none** | y |", "| `w.yml`: `c` | x | none | y |", "| `w.yml`: `c` | x | **no** | y |",
                    "| `w.yml`: `c` | **none** | y |"):
            with self.subTest(row):
                self.table(f"{good}\n{row}", "cannot read the row of w.yml", w=workflow)

    def test_a_missing_document_fails(self):
        with tempfile.TemporaryDirectory() as temp:
            path = pathlib.Path(temp, ".github/workflows/w.yml")
            path.parent.mkdir(parents=True)
            path.write_text("jobs: {}")
            run = subprocess.run([sys.executable, SCRIPT, temp], capture_output=True, text=True)
        self.assertIn(f"::error file={DOC}::the file with the table of the caches is missing", run.stdout)
        self.assertEqual(run.returncode, 1)

    def test_files_that_cannot_be_checked(self):
        self.check("cannot be checked", w="jobs: [")
        self.check("cannot be checked", w="- a\n")
        self.check("no workflow", files={"README.md": ""})
        self.check(NEEDS_NONE, files={".github/workflows/w.yaml": "jobs: {a: {environment: release}}"})


if __name__ == "__main__":
    unittest.main()
