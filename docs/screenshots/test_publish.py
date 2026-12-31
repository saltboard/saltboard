#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Tests of publish.py against a GitHub in memory: hostile artifacts, a run without a change, the first pull request, the
next commit on it, and what stops a run. The permissions of the workflow's jobs too."""
import base64
import hashlib
import io
import json
import pathlib
import re
import stat
import tempfile
import unittest
import zipfile
from unittest import mock

import changes
import publish
import update
from test_update import ROOT, install_pillow, rendered

setUpModule = install_pillow

MAIN, HEAD, NEW = "a" * 40, "b" * 40, "c" * 40
ENV = {
    "GITHUB_REPOSITORY": "o/r", "GITHUB_SERVER_URL": "https://github.com", "GITHUB_RUN_ID": "77", "GITHUB_SHA": MAIN,
    "RENDERED": "rendered", "PREPARED": "prepared",
    "TEXT": "", "DAY": "2026-12-29",
}
CONFIG = {
    "inputs": {"system": "theme=light"},
    "sets": {"today": {"system": "theme=light,dark"}, "share-image": {}},
}
FILES = ["set1_today_x_light.webp", "set1_today_x_dark.webp", "set2_share-image_x_light.webp"]
NAMES = ["today-light.webp", "today-dark.webp", "share-image.webp"]


def zipped(files) -> bytes:
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as archive:
        for name, data in files:
            archive.writestr(name, data)
    return out.getvalue()


def pull(number=5, login=publish.BOT, ref="docs/readme-screenshots-12", repo="o/r"):
    return {"number": number, "user": {"login": login}, "head": {"ref": ref, "sha": HEAD, "repo": {"full_name": repo}},
            "body": f"By hand\n\n{changes.EMPTY}"}


class FakeGitHub(publish.GitHub):
    """Answers the calls publish.py makes; `refused` maps a method and the start of a path to an HTTP status."""

    def __init__(self, artifacts=None, pulls=(), images=None, refused=None):
        super().__init__("o/r", "token", "https://api")
        self.artifacts = artifacts or {}
        self.pulls = list(pulls)
        self.images = images or {}
        self.refused = refused or {}
        self.writes = []

    def download(self, artifact):
        return list(self.artifacts.values())[artifact]

    def send(self, method, path, body=None):
        for (verb, start), status in self.refused.items():
            if method == verb and path.startswith(start):
                return status, None
        if method != "GET":
            self.writes.append((method, path, body))
            answer = {"sha": NEW, "number": 9}
            return (201 if method == "POST" else 200), answer
        if path.startswith("actions/runs/77/artifacts"):
            return 200, {"artifacts": [{"id": at, "name": name, "expired": False}
                                       for at, name in enumerate(self.artifacts)]}
        if path.startswith("pulls?"):
            return 200, self.pulls if path.endswith("page=1") else []
        if path.startswith("contents/docs/screenshots?ref="):
            return 200, [{"type": "file", "name": name, "sha": name} for name in [*self.images, "README.md"]]
        if path.startswith("git/blobs/"):
            return 200, {"content": base64.encodebytes(self.images[path.removeprefix("git/blobs/")]).decode()}
        if path.startswith("git/commits/"):
            return 200, {"tree": {"sha": "d" * 40}}
        raise AssertionError(path)

    def written(self, method, start):
        return [body for verb, path, body in self.writes if verb == method and path.startswith(start)]


class PublishTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.rendered, cls.changed = rendered(), rendered(stroke=True)
        cls.image = update.convert(cls.rendered)

    def setUp(self):
        patch = mock.patch.object(update, "read_config", return_value=CONFIG)
        patch.start()
        self.addCleanup(patch.stop)
        patch = mock.patch.object(changes, "commits_since_images", return_value=("e" * 40, ["feat: new card (#3)"]))
        self.history = patch.start()
        self.addCleanup(patch.stop)

    def prepare(self, github):
        with tempfile.TemporaryDirectory() as folder:
            out = pathlib.Path(folder, "images")
            outputs, text = publish.prepare(github, ENV, out)
            return outputs, text, {path.name: path.read_bytes() for path in out.iterdir()}

    def push(self, github, files=None, hashes=None, base=MAIN, text=""):
        files = {NAMES[0]: self.image} if files is None else files
        github.artifacts = github.artifacts or {"prepared": zipped(files.items())}
        listed = hashes or {name: hashlib.sha256(data).hexdigest() for name, data in files.items()}
        return publish.push(github, {**ENV, "IMAGES": json.dumps(listed), "BASE": base, "TEXT": text})

    def test_only_images_with_a_visible_change_are_prepared(self):
        render = {"rendered": zipped(zip(FILES, [self.rendered, self.changed, self.rendered]))}
        old = {name: self.image for name in NAMES[:2]}
        outputs, text, files = self.prepare(FakeGitHub(render, images=old))
        self.assertEqual({"today-dark.webp", "share-image.webp"}, set(files))
        self.assertEqual({name: hashlib.sha256(data).hexdigest() for name, data in files.items()},
                         json.loads(outputs["images"]))
        self.assertEqual(MAIN, outputs["base"])
        self.assertIn("2 of 3 images", text)

    def test_without_a_change_nothing_is_listed_for_the_job_that_writes(self):
        render = {"rendered": zipped((name, self.rendered) for name in FILES)}
        old = dict.fromkeys(NAMES, self.image)
        outputs, text, files = self.prepare(FakeGitHub(render, images=old))
        self.assertEqual(("", {}), (outputs["images"], files))
        self.assertIn("No image differs visibly from `main`", text)
        outputs, text, _ = self.prepare(FakeGitHub(render, images=old, pulls=[pull()]))
        self.assertEqual(("", HEAD), (outputs["images"], outputs["base"]))
        self.assertIn("the open pull request #5", text)

    def test_hostile_renders_are_refused(self):
        good = list(zip(FILES, [self.rendered] * 3))
        link = zipfile.ZipInfo(FILES[0])
        link.external_attr = (stat.S_IFLNK | 0o777) << 16
        with mock.patch("warnings.warn"):
            twice = zipped([good[0], good[0], good[1]])
        cut = zipped(good)
        cases = {
            "no zip": b"no zip", "cut": cut[:len(cut) // 2], "a file more": zipped([*good, ("x", b"")]),
            "a file less": zipped(good[:2]), "a path": zipped([("../" + FILES[0], self.rendered), *good[1:]]),
            "twice": twice, "a link": zipped([(link, "/etc/passwd"), *good[1:]]),
            "a bomb": zipped([(FILES[0], bytes(update.MAX_RENDERED_BYTES + 1)), *good[1:]]),
            "no image": zipped([(FILES[0], b"#!/bin/sh"), *good[1:]]),
        }
        for what, data in cases.items():
            with self.subTest(what), self.assertRaises(publish.Problem):
                self.prepare(FakeGitHub({"rendered": data}))
        with self.assertRaisesRegex(publish.Problem, "0 artifacts"):
            self.prepare(FakeGitHub())

    def test_the_first_run_opens_a_pull_request_from_a_new_branch(self):
        github = FakeGitHub(images={NAMES[0]: self.image})
        text = self.push(github, {NAMES[0]: self.image, NAMES[2]: self.image}, text="Closes #99")
        self.assertIn("Opened #9 with 2 images", text)
        self.assertIn("Approve workflows to run", text)
        self.assertEqual([{"ref": "refs/heads/docs/readme-screenshots-77", "sha": NEW}], github.written("POST", "git/refs"))
        self.assertEqual([], github.written("PATCH", ""))
        [commit] = github.written("POST", "git/commits")
        self.assertEqual(([MAIN], publish.TITLE), (commit["parents"], commit["message"]))
        [tree] = github.written("POST", "git/trees")
        self.assertEqual([f"docs/screenshots/{name}" for name in (NAMES[2], NAMES[0])],
                         [entry["path"] for entry in tree["tree"]])
        [body] = [body["body"] for body in github.written("POST", "pulls")]
        self.assertEqual(["Problem", "Solution", "Tests", "Checklist"], re.findall(r"^## (.+)$", body, re.MULTILINE))
        self.assertIn(f"/blob/{MAIN}/docs/screenshots/{NAMES[0]}?raw=true", body)
        self.assertIn(f"/blob/{NEW}/docs/screenshots/{NAMES[0]}?raw=true", body)
        self.assertIn(f"| `{NAMES[2]}` | new |", body)
        self.history.assert_called_once_with(MAIN)
        problem = body.split("## Solution")[0]
        self.assertIn("\n\nCloses #99\n\n", problem)
        self.assertIn("- `feat: new card (#3)`", problem)
        self.assertIn(f"https://github.com/o/r/compare/{'e' * 40}...{MAIN}", problem)
        self.assertNotIn("- [x] Every image", body)
        self.assertIn("as on 29 December 2026", body.split("## Solution")[1].split("## Tests")[0])

    def test_the_title_passes_the_conventional_commits_check(self):
        commits = (ROOT / ".github/workflows/commits.yml").read_text(encoding="utf-8")
        self.assertRegex(publish.TITLE, re.search(r"re='(.+)'", commits)[1])

    def test_a_later_run_adds_a_commit_without_force_and_a_comment(self):
        github = FakeGitHub(pulls=[pull(1, login="somebody"), pull(2, repo="fork/r"), pull(3, ref="docs/other"), pull()])
        self.assertIn("Added 1 images to #5", self.push(github, base=HEAD))
        self.assertEqual([[HEAD]], [commit["parents"] for commit in github.written("POST", "git/commits")])
        self.assertEqual([{"sha": NEW, "force": False}],
                         github.written("PATCH", "git/refs/heads/docs/readme-screenshots-12"))
        [comment] = github.written("POST", "issues/5/comments")
        self.assertIn("as on 29 December 2026", comment["body"])
        self.assertEqual([], github.written("POST", "git/refs") + github.written("POST", "pulls"))

    def test_a_later_run_renews_the_list_and_the_text_in_the_description(self):
        github = FakeGitHub(pulls=[pull()])
        self.push(github, base=HEAD, text="Part of #23")
        [body] = [body["body"] for body in github.written("PATCH", "pulls/5")]
        self.assertTrue(body.startswith("By hand\n\n<!-- text -->\n\nPart of #23\n\n"))
        self.assertIn("- `feat: new card (#3)`", body)
        github = FakeGitHub(pulls=[pull()], refused={("PATCH", "pulls/5"): 422})
        with mock.patch("builtins.print") as log:
            self.assertIn("Added 1 images to #5", self.push(github, base=HEAD))
        self.assertIn("::warning::The description of #5", log.call_args[0][0])
        self.assertEqual(1, len(github.written("POST", "issues/5/comments")))

    def test_a_refused_text_stops_the_run_before_anything_is_written(self):
        github = FakeGitHub()
        with self.assertRaisesRegex(publish.Problem, "web address"):
            self.push(github, text="See claude.ai/code/session_1")
        self.assertEqual([], github.writes)

    def test_a_branch_that_changed_during_the_run_is_left_alone(self):
        for github, base in ((FakeGitHub(pulls=[pull()]), MAIN), (FakeGitHub(), HEAD), (FakeGitHub(), "main")):
            with self.subTest(base), self.assertRaisesRegex(publish.Problem, "start a new run"):
                self.push(github, base=base)
            self.assertEqual([], github.writes)
        with self.assertRaisesRegex(publish.Problem, "did not take the commit"):
            self.push(FakeGitHub(pulls=[pull()], refused={("PATCH", "git/refs"): 422}), base=HEAD)
        with self.assertRaisesRegex(publish.Problem, "#5, #6"):
            self.push(FakeGitHub(pulls=[pull(), pull(6)]))

    def test_a_missing_setting_is_named_and_leaves_no_branch(self):
        github = FakeGitHub(refused={("POST", "pulls"): 403})
        with self.assertRaisesRegex(publish.Problem, "Allow GitHub Actions to create and approve pull requests"):
            self.push(github)
        self.assertEqual(1, len(github.written("DELETE", "git/refs/heads/docs/readme-screenshots-77")))

    def test_prepared_images_are_checked_again_before_anything_is_written(self):
        good = {NAMES[0]: self.image}
        workflow = {".github/workflows/ci.yml": self.image}
        for what, files, hashes in (
            ("another path", workflow, None), ("another name", {"x.webp": self.image}, None), ("nothing", {}, {"x": ""}),
            ("another hash", good, {NAMES[0]: "0" * 64}), ("one more listed", good, {NAMES[0]: "", NAMES[1]: ""}),
            ("a lossless image", {NAMES[0]: self.rendered}, None), ("a script", {NAMES[0]: b"#!/bin/sh"}, None),
            ("too large", {NAMES[0]: self.image + bytes(update.MAX_BYTES)}, None),
        ):
            github = FakeGitHub()
            with self.subTest(what), self.assertRaises(publish.Problem):
                self.push(github, files, hashes)
            self.assertEqual([], github.writes)

    def test_only_the_job_that_publishes_can_write_and_it_runs_no_code_of_the_app(self):
        workflow = (ROOT / ".github/workflows/readme-screenshots.yml").read_text(encoding="utf-8")
        head, jobs = workflow.split("\njobs:\n")
        self.assertIn("\npermissions: {}\n", head)
        blocks = dict(re.findall(r"^  ([a-z]+):\n((?:    .*\n|\n)+)", jobs, re.MULTILINE))
        self.assertEqual(["settings", "render", "prepare", "publish"], list(blocks))
        writers = [name for name, block in blocks.items() if re.search(r":\s*[\"']?write", block)]
        self.assertEqual(["publish"], writers)
        self.assertEqual(["python3 -I docs/screenshots/publish.py push"], re.findall(r"run: (.+)", blocks["publish"]))

    def test_every_job_waits_for_the_check_of_the_branch_and_only_the_render_reads_a_cache(self):
        workflow = (ROOT / ".github/workflows/readme-screenshots.yml").read_text(encoding="utf-8")
        head, jobs = workflow.split("\njobs:\n")
        blocks = dict(re.findall(r"^  ([a-z]+):\n((?:    .*\n|\n)+)", jobs, re.MULTILINE))
        needs = {name: re.findall(r"^    needs: (.+)$", block, re.MULTILINE) for name, block in blocks.items()}
        self.assertEqual({"settings": [], "render": ["settings"], "prepare": ["render"], "publish": ["[settings, prepare]"]}, needs)
        self.assertNotRegex(jobs, r"always\(\)|cancelled\(\)|failure\(\)")
        first = blocks["settings"].split("    steps:\n")[1].split("\n      - ")[0]
        self.assertRegex(first, r'^      - name: Check the run\n(?s:.*)"\$GITHUB_REF" != refs/heads/main(?s:.*)exit 1')
        self.assertIn("\ncache-mode: none\n", head)
        cached = {name: re.findall(r"cache-mode: (.+)", block) for name, block in blocks.items() if "cache-mode" in block}
        self.assertEqual({"render": ["read"]}, cached)

    def test_the_day_is_worked_out_once_for_the_render_and_the_description(self):
        workflow = (ROOT / ".github/workflows/readme-screenshots.yml").read_text(encoding="utf-8")
        self.assertEqual(1, workflow.count("update.py day"))
        settings, publishing = workflow.split("\n  render:\n")[0], workflow.split("\n  publish:\n")[1]
        self.assertIn('update.py settings "$day"', settings)
        self.assertIn("day: ${{ steps.settings.outputs.day }}", settings)
        self.assertIn("DAY: ${{ needs.settings.outputs.day }}", publishing)

    def test_the_text_reaches_the_scripts_through_the_environment_and_is_checked_before_the_render(self):
        workflow = (ROOT / ".github/workflows/readme-screenshots.yml").read_text(encoding="utf-8")
        uses = [line.strip() for line in workflow.splitlines() if re.search(r"\$\{\{.*\b(inputs|event)\b", line)]
        self.assertEqual(["TEXT: ${{ inputs.text }}"] * 2, uses)
        settings, rest = workflow.split("\n  render:\n")
        self.assertIn("run: python3 -I docs/screenshots/changes.py check\n", settings)
        self.assertIn("fetch-depth: 0", rest.split("\n  publish:\n")[1])


if __name__ == "__main__":
    unittest.main()
