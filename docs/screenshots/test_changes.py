#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Tests of changes.py: the text a person gives, the range of commits in real repositories, the lists with hostile and with
very many titles, and what a later run replaces in a description."""
import os
import pathlib
import re
import subprocess
import sys
import tempfile
import unittest

import changes

BASE, HEAD = "a" * 40, "b" * 40
REPOSITORY = "https://github.com/o/r"


def lists(*titles, room=changes.MAX_BODY) -> str:
    return changes.folded_lists(list(titles), room)


def filled(body=changes.EMPTY, text="", titles=("feat: a",)) -> str:
    return changes.filled(body, text, (BASE, list(titles)), REPOSITORY, HEAD)


class TextTest(unittest.TestCase):
    def test_a_sentence_or_two_stay_as_they_are(self):
        for text in ("", "Closes #99", "Part of #23. Żółty @somebody, see o/r#4 and docs/readme/README.pl.md.", "a" * 300):
            with self.subTest(text):
                self.assertEqual(text, changes.checked_text(f" {text}\n"))

    def test_other_texts_are_refused_without_repeating_them(self):
        for text in ("a" * 301, "one\n\ntwo", "one\rtwo", "a\x1b[0m", "See https://claude.ai/code/session_1",
                     "See claude.ai/code/session_1", "See WWW.example.org", "See example.org:443/x", "a <!-- b", "## Title",
                     "```", "- [x] done", "> quote"):
            with self.subTest(text), self.assertRaises(ValueError) as caught:
                changes.checked_text(text)
            self.assertNotIn(text, str(caught.exception))

    def test_the_check_before_the_render_takes_the_text_from_the_environment(self):
        for text, code in (("Closes #99", 0), ("", 0), ("a\n::error::b", 1)):
            run = subprocess.run([sys.executable, "-I", changes.__file__, "check"], env={**os.environ, "TEXT": text},
                                 capture_output=True, text=True, check=False)
            self.assertEqual((code, code), (run.returncode, run.stderr.count("::error::")))


class HistoryTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = pathlib.Path(folder.name)
        self.root = self.folder / "full"
        self.git("init", "--quiet", str(self.root), cwd=self.folder)

    def git(self, *arguments, cwd=None) -> str:
        person = {f"GIT_{role}_{key}": "test@example.org" for role in ("AUTHOR", "COMMITTER") for key in ("NAME", "EMAIL")}
        env = {**os.environ, **person, "GIT_CONFIG_GLOBAL": os.devnull, "GIT_CONFIG_NOSYSTEM": "1"}
        return subprocess.run(["git", *arguments], cwd=cwd or self.root, env=env, check=True, capture_output=True,
                              text=True).stdout.strip()

    def commit(self, title, path="app.kt") -> str:
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(title, encoding="utf-8")
        self.git("add", ".")
        self.git("commit", "--quiet", "--message", title)
        return self.git("rev-parse", "HEAD")

    def test_the_commits_after_the_last_change_of_an_image_newest_first(self):
        self.commit("feat: start")
        self.commit("docs: first images", "docs/screenshots/a.webp")
        self.commit("feat: before the images")
        base = self.commit("docs: images", "docs/screenshots/b.webp")
        self.assertEqual((base, []), changes.commits_since_images("HEAD", self.root))
        self.commit("docs: only the text beside the images", "docs/screenshots/README.md")
        head = self.commit("fix: ü (#2)")
        self.commit("feat: after the run started")
        self.assertEqual((base, ["fix: ü (#2)", "docs: only the text beside the images"]),
                         changes.commits_since_images(head, self.root))

    def test_a_history_that_does_not_reach_the_last_change_is_no_answer(self):
        self.commit("feat: start")
        self.assertIsNone(changes.commits_since_images("HEAD", self.root))
        base = self.commit("docs: images", "docs/screenshots/a.webp")
        self.commit("feat: a")
        self.commit("feat: b")
        for depth, answer in ((2, None), (3, None), (4, (base, ["feat: b", "feat: a"]))):
            clone = self.folder / str(depth)
            self.git("clone", "--quiet", "--depth", str(depth), self.root.as_uri(), str(clone), cwd=self.folder)
            with self.subTest(depth):
                self.assertEqual(answer, changes.commits_since_images("HEAD", clone))


class ListTest(unittest.TestCase):
    def test_one_folded_list_for_each_type_in_a_fixed_order(self):
        self.assertEqual(
            "<details><summary>Features (2)</summary>\n\n- `feat(today)!: b (#2)`\n- `feat: a (#1)`\n\n</details>\n\n"
            "<details><summary>Documentation (1)</summary>\n\n- `docs: c`\n\n</details>",
            lists("docs: c", "feat(today)!: b (#2)", "feat: a (#1)"))
        text = lists(*(f"{kind}: x" for kind in reversed([*changes.TYPES, "unknown"])))
        self.assertEqual([*changes.TYPES.values(), "Other"], re.findall(r"<summary>(.+) \(1\)</summary>", text))
        self.assertTrue(text.startswith("<details><summary>Features (1)</summary>"))

    def test_a_title_without_a_known_type_goes_to_other(self):
        text = lists("wip: a", "feature: b", "Feat: c", "feat d", "Merge pull request #1")
        self.assertEqual(["Other (5)"], re.findall("<summary>(.+)</summary>", text))

    def test_the_types_are_those_of_the_commits_check(self):
        commits = (changes.ROOT / ".github/workflows/commits.yml").read_text(encoding="utf-8")
        self.assertEqual(set(re.search(r"re='\^\(([a-z|]+)\)", commits)[1].split("|")), set(changes.TYPES))

    def test_a_title_is_inert_inline_code(self):
        for title, code in (
            ("fix: closes #1, @somebody </details> <!-- x -->", "`fix: closes #1, @somebody </details> <!-- x -->`"),
            ("fix: `a` and ``b", "```fix: `a` and ``b```"),
            ("fix: `@somebody`", "`` fix: `@somebody` ``"),
            ("a\r\n## b\u2028c\u202ed", "`a ## b c d`"),
            ("", "`(no title)`"),
        ):
            with self.subTest(title):
                self.assertEqual(code, changes.inert(title))
        self.assertEqual(changes.MAX_TITLE + 2, len(changes.inert("a" * 5000)))

    def test_long_lists_keep_the_newest_titles_and_the_true_numbers(self):
        titles = [f"{kind}: {number} {'x' * 80}" for number in range(2000) for kind in ("feat", "ci")] + ["fix: only"]
        text = lists(*titles, room=20_000)
        self.assertLessEqual(len(text), 20_000)
        self.assertGreater(len(text), 15_000)
        for part in ("Features (2000)", "Continuous integration (2000)", "- `fix: only`", "- `feat: 0 "):
            self.assertIn(part, text)
        shown = text.count("- `feat: ")
        self.assertEqual(2, text.count(f"- and {2000 - shown} older, see the comparison"))
        self.assertEqual(3, text.count("</details>"))


class DescriptionTest(unittest.TestCase):
    def test_the_text_then_the_range_then_the_lists(self):
        self.assertEqual(
            "<!-- text -->\n\nCloses #99\n\n<!-- changes -->\n\n1 commit on `main` since the images were last changed, from "
            f"`aaaaaaaa` to `bbbbbbbb` ([comparison]({REPOSITORY}/compare/{BASE}...{HEAD})):\n\n"
            "<details><summary>Features (1)</summary>\n\n- `feat: a`\n\n</details>\n\n<!-- end of changes -->",
            filled(text="Closes #99"))
        self.assertIn("2 commits on", filled(titles=["a", "b"]))

    def test_no_commit_and_no_history_are_said(self):
        self.assertIn("No commit on `main`", filled(titles=[]))
        self.assertIn("is not listed", changes.filled(changes.EMPTY, "", None, REPOSITORY, HEAD))

    def test_a_later_run_replaces_the_list_and_the_text_and_nothing_else(self):
        first = filled(f"Top\n\n{changes.EMPTY}\n\n- [x] ticked", "Closes #1", ["fix: <!-- changes -->", "fix: old"])
        later = filled(first.replace("\n", "\r\n"), "Closes #2", ["feat: new"])
        self.assertEqual(filled(f"Top\n\n{changes.EMPTY}\n\n- [x] ticked", "Closes #2", ["feat: new"]), later)

    def test_a_later_run_without_a_text_keeps_the_one_that_is_there(self):
        self.assertEqual(filled(text="Closes #1", titles=["feat: new"]),
                         filled(filled(text="Closes #1"), titles=["feat: new"]))

    def test_without_its_place_the_list_goes_on_top(self):
        self.assertEqual(f"{filled(text='Closes #1')}\n\nBy hand", filled("By hand", "Closes #1"))

    def test_a_very_long_list_leaves_the_rest_of_the_description_whole(self):
        table = "| row |\n" * 1000
        body = filled(f"{changes.EMPTY}\n\n{table}", "Closes #1", [f"fix: {'x' * 90}"] * 5000)
        self.assertLessEqual(len(body), changes.MAX_BODY)
        self.assertTrue(body.endswith(f"\n\n{table}"))
        self.assertIn("Fixes (5000)", body)


if __name__ == "__main__":
    unittest.main()
