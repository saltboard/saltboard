#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Tests for the dependency store of .github/workflows/qa-render.yml: the scripts of its steps "Take the dependency
store", "Prepare the dependency store" and "Check the inputs" run against synthetic files and a local stand-in for the
REST API.
Run: tools/test-qa-render-store.py
"""

import hashlib
import http.server
import io
import json
import os
import pathlib
import re
import shutil
import stat
import subprocess
import sys
import tempfile
import textwrap
import threading
import time
import unittest
import zipfile

GITHUB = pathlib.Path(__file__).resolve().parent.parent / ".github"
WORKFLOW = (GITHUB / "workflows/qa-render.yml").read_text("utf-8")
WORKFLOW_CI = (GITHUB / "workflows/ci.yml").read_text("utf-8")
JAR = b"synthetic jar"
POM = b"<project/>"
JAR_PATH = f"files-2.1/group.id/name/1.0/{'a' * 40}/name-1.0.jar"
POM_PATH = f"files-2.1/group.id/name/1.0/{'b' * 39}/name-1.0.pom"
INDEX_PATH = "metadata-2.107/descriptors/group.id/name/1.0/0123abcd/descriptor.bin"
STORE = {JAR_PATH: JAR, POM_PATH: POM, INDEX_PATH: b"index", "metadata-2.107/module-artifact.bin": b"index"}


def script(step):
    """The `run: |` block of a step."""
    match = re.search(rf"^      - name: {re.escape(step)}\n(?:        .*\n|\n)*?        run: \|\n((?:          .*\n|\n)+)",
                      WORKFLOW, re.MULTILINE)
    assert match, f"the step {step!r} is not in qa-render.yml"
    return textwrap.dedent(match[1])


def checksums(*contents):
    lines = "".join(f'<sha256 value="{hashlib.sha256(c).hexdigest()}" origin="test"/>\n' for c in contents)
    return f"<verification-metadata>\n{lines}</verification-metadata>\n".encode()


def archive(files):
    """A zip of (name or ZipInfo, content) pairs."""
    data = io.BytesIO()
    with zipfile.ZipFile(data, "w") as out:
        for name, content in files:
            out.writestr(name, content)
    return data.getvalue()


def entry(name, mode):
    info = zipfile.ZipInfo(name)
    info.external_attr = mode << 16
    return info


class Api(http.server.BaseHTTPRequestHandler):
    """`…/artifacts/<id>/zip` redirects to a download address that serves `Api.content` in the asked ranges."""

    content = b""
    authorization = {}
    # The ranges asked for, how many answers are cut in half, whether ranges are served and the size it claims.
    ranges = []
    cuts = 0
    serves_ranges = True
    size = None
    # Added to the start a range answer claims, and the seconds before each byte it sends.
    shift = 0
    delay = 0

    def do_GET(self):
        Api.authorization[self.path] = self.headers.get("Authorization")
        if self.path == "/repos/owner/caller/actions/artifacts/7/zip":
            self.send_response(302)
            self.send_header("Location", f"http://127.0.0.1:{self.server.server_port}/signed")
            self.end_headers()
        elif self.path == "/signed":
            start, end = map(int, re.fullmatch(r"bytes=([0-9]+)-([0-9]+)", self.headers["Range"]).groups())
            Api.ranges.append((start, end))
            content = Api.content[start:end + 1] if Api.serves_ranges else Api.content
            self.send_response(206 if Api.serves_ranges else 200)
            if Api.serves_ranges:
                self.send_header("Content-Range", f"bytes {start + Api.shift}-{end}/{Api.size or len(Api.content)}")
            self.send_header("Content-Length", str(len(content)))
            self.end_headers()
            if len(content) > 1 and Api.cuts > 0:
                Api.cuts -= 1
                content = content[:len(content) // 2]
            if Api.delay and len(content) > 1:
                self.trickle(content)
            else:
                self.wfile.write(content)
        else:
            self.send_error(404)

    def trickle(self, content):
        try:
            for byte in content:
                self.wfile.write(bytes([byte]))
                time.sleep(Api.delay)
        except OSError:  # the step has gone away
            self.close_connection = True

    def log_message(self, *args):
        pass


class StoreTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Api)
        threading.Thread(target=cls.server.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()

    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = pathlib.Path(directory.name).resolve()
        self.modules = self.root / "home/.gradle/caches/modules-2"
        for folder in ("home", "temp", "work/android/gradle"):
            (self.root / folder).mkdir(parents=True)
        self.list = self.root / "work/android/gradle/verification-metadata.xml"
        self.list.write_bytes(checksums(JAR, POM))

    def run_step(self, step, constants=None, **env):
        """Runs a step, with other values for some of its constants."""
        (self.root / "output").write_text("")
        source = script(step)
        for name, value in (constants or {}).items():
            source, count = re.subn(rf"^{name} = .+$", f"{name} = {value}", source, flags=re.MULTILINE)
            self.assertEqual(count, 1, name)
        return subprocess.run(
            [sys.executable, "-I", "-c", source], cwd=self.root / "work", capture_output=True, text=True,
            env={"HOME": str(self.root / "home"), "RUNNER_TEMP": str(self.root / "temp"), "GH_TOKEN": "synthetic",
                 "GITHUB_API_URL": f"http://127.0.0.1:{self.server.server_port}", "GITHUB_REPOSITORY": "owner/caller",
                 "GITHUB_OUTPUT": str(self.root / "output"), "GRADLE_VERSION": "9.6.1", **env})

    def take(self, content, artifact=7, digest=None, range_size=None, max_seconds=None, cuts=0, serves_ranges=True,
             size=None, shift=0, delay=0):
        Api.content, Api.cuts, Api.serves_ranges, Api.size = content, cuts, serves_ranges, size
        Api.shift, Api.delay = shift, delay
        Api.authorization, Api.ranges = {}, []
        digest = digest or hashlib.sha256(content).hexdigest()
        constants = {"RANGE": range_size, "MAX_SECONDS": max_seconds}
        result = self.run_step("Take the dependency store", {name: value for name, value in constants.items() if value},
                               DEPENDENCY_STORE=f"{artifact}@sha256:{digest}")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(list((self.root / "temp").iterdir()), [], "nothing stays in the temporary folder")
        return result.stdout

    def files(self):
        return {str(path.relative_to(self.modules)): path.read_bytes()
                for path in self.modules.rglob("*") if path.is_file()} if self.modules.exists() else None

    def assert_left_out(self, output, reason):
        self.assertRegex(output, f"^::warning::Without the dependency store.*{reason}")
        self.assertIsNone(self.files())

    def test_takes_the_store_without_sending_the_token_to_the_download_address(self):
        output = self.take(archive(STORE.items()))
        self.assertIn("4 files from the dependency store, 0 without", output)
        self.assertEqual(self.files(), STORE)
        self.assertEqual(Api.authorization, {
            "/repos/owner/caller/actions/artifacts/7/zip": "Bearer synthetic", "/signed": None})

    def test_downloads_in_ranges(self):
        content = archive(STORE.items())
        self.take(content, range_size=100)
        self.assertEqual(self.files(), STORE)
        last = len(content) - 1
        self.assertEqual(sorted(Api.ranges), sorted(
            [(0, 0), *((start, min(start + 99, last)) for start in range(0, last + 1, 100))]))
        self.assertIsNone(Api.authorization["/signed"], "no range request carries the token")

    def test_goes_on_after_a_lost_connection_but_not_for_ever(self):
        content = archive(STORE.items())
        self.take(content, cuts=2)
        self.assertEqual(self.files(), STORE)
        self.assertEqual(len(Api.ranges), 4)
        self.assertEqual(Api.ranges[2][0], len(content) // 2)
        shutil.rmtree(self.modules)
        self.assert_left_out(self.take(content, cuts=3), "the download was cut")
        self.assert_left_out(self.take(content, range_size=100, cuts=10**6), "the download was cut")

    def test_a_changed_range_fails_the_digest_of_the_whole_file(self):
        content = archive(STORE.items())
        digest = hashlib.sha256(content).hexdigest()
        self.assert_left_out(self.take(content.replace(JAR, JAR.upper()), digest=digest, range_size=100),
                             "another digest")

    def test_refuses_an_address_without_ranges_and_a_file_that_is_too_large(self):
        content = archive(STORE.items())
        self.assert_left_out(self.take(content, serves_ranges=False), "serves no ranges")
        self.assert_left_out(self.take(content, shift=1), "serves no ranges")
        self.assert_left_out(self.take(content, size=3 * 2**30 + 1), "larger than allowed")
        self.assertEqual(Api.ranges, [(0, 0)], "nothing of a file that is too large is downloaded")

    def test_gives_up_a_download_that_never_ends(self):
        self.assert_left_out(self.take(archive(STORE.items()), max_seconds=1, delay=0.05), "takes longer than 1 s")

    def test_leaves_out_files_without_a_checksum_of_the_commit(self):
        self.list.write_bytes(checksums(JAR))
        self.assertIn("3 files from the dependency store, 1 without", self.take(archive(STORE.items())))
        self.assertNotIn(POM_PATH, self.files())
        self.assertIn(JAR_PATH, self.files())

    def test_leaves_out_a_changed_file(self):
        self.take(archive({**STORE, JAR_PATH: b"another jar"}.items()))
        self.assertNotIn(JAR_PATH, self.files())

    def test_refuses_names_outside_the_store(self):
        inside = f"files-2.1/group.id/name/1.0/{'a' * 40}/"
        for name in ("/etc/evil", "../evil", f"{inside}../../evil", "files-2.1/../../../init.d/evil.gradle",
                     "metadata-2.107/../../init.d/evil.bin", "metadata-2.107/evil.gradle", "init.d/evil.gradle",
                     "modules-2.lock", "gc.properties", "resources-2.1/x", f"{inside}..", f"{inside}a\\b",
                     f"{inside}a\nb", "files-2.1/", "files-2.1/name-1.0.jar"):
            with self.subTest(name):
                self.assert_left_out(self.take(archive([*STORE.items(), (name, JAR)])), "unexpected entry")

    def test_refuses_links_and_other_special_files(self):
        for kind in (stat.S_IFLNK, stat.S_IFDIR, stat.S_IFIFO, stat.S_IFCHR):
            with self.subTest(kind):
                content = archive([(entry(JAR_PATH, kind | 0o777), b"/etc/passwd")])
                self.assert_left_out(self.take(content), "unexpected entry")

    def test_refuses_a_file_that_appears_twice(self):
        self.assert_left_out(self.take(archive([(JAR_PATH, JAR), (entry(JAR_PATH, 0), b"x")])), "appears twice")

    def test_refuses_too_much(self):
        content = bytearray(archive([(JAR_PATH, JAR)]))
        # The uncompressed size in the central directory, 24 bytes after its signature: 4 GiB - 2.
        at = content.index(b"PK\x01\x02") + 24
        content[at:at + 4] = b"\xfe\xff\xff\xff"
        self.assert_left_out(self.take(bytes(content)), "larger than allowed")
        many = archive([(f"metadata-2.107/{n}.bin", b"") for n in range(20001)])
        self.assert_left_out(self.take(many), "larger than allowed")

    def test_refuses_another_digest_a_missing_artifact_and_a_broken_zip(self):
        self.assert_left_out(self.take(archive(STORE.items()), digest="0" * 64), "another digest")
        self.assert_left_out(self.take(b"", artifact=8), "HTTP 404")
        self.assert_left_out(self.take(b"not a zip"), "zip")

    def test_refuses_an_encrypted_and_a_damaged_archive_after_its_first_files(self):
        content = archive([*STORE.items(), ("metadata-2.107/last.bin", b"last file")])
        encrypted = bytearray(content)
        # The first flag bit of the last file, 6 bytes into its local header and 8 into its central directory entry.
        encrypted[content.rindex(b"PK\x03\x04") + 6] |= 1
        encrypted[content.rindex(b"PK\x01\x02") + 8] |= 1
        self.assert_left_out(self.take(bytes(encrypted)), "encrypted")
        self.assert_left_out(self.take(content.replace(b"last file", b"lost file")), "Bad CRC-32")

    def test_a_commit_without_checksums_takes_no_store(self):
        self.list.unlink()
        self.assert_left_out(self.take(archive(STORE.items())), "no dependency checksums")
        self.assertEqual(Api.authorization, {}, "nothing is downloaded")

    def test_never_mixes_with_earlier_downloads(self):
        (self.modules / "files-2.1").mkdir(parents=True)
        self.assertIn("already has downloads", self.take(archive(STORE.items())))
        self.assertEqual(self.files(), {})

    def test_prepares_what_the_run_downloaded(self):
        others = {"modules-2.lock": b"", "gc.properties": b"", "resources-2.1/x/y": b"x",
                  "metadata-2.107/x.lock": b"", f"files-2.1/g/n/1/{'c' * 40}/n-1.pom": b"without a checksum"}
        for name, content in {**STORE, **others}.items():
            path = self.modules / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(content)
        (self.modules / "metadata-2.107/link.bin").symlink_to("/etc/passwd")
        result = self.run_step("Prepare the dependency store")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(self.files(), STORE)
        digest = hashlib.sha256(self.list.read_bytes()).hexdigest()
        self.assertEqual((self.root / "output").read_text(), f"name=dependencies-9.6.1-{digest}\n")

    def inputs(self, store, repository="saltboard/saltboard-qa-media", ref="refs/heads/main", event="schedule",
               settings="{}", cache="none"):
        env = {"SHA": "a" * 40, "SETTINGS": settings, "ARTIFACT_NAME": "name", "RETENTION_DAYS": "1",
               "DEPENDENCY_STORE": store, "GRADLE_CACHE": cache, "GITHUB_REPOSITORY": repository, "GITHUB_REF": ref, "GITHUB_SHA": "a" * 40,
               "GITHUB_EVENT_NAME": event, "GITHUB_OUTPUT": str(self.root / "output"), "PATH": os.environ["PATH"]}
        for name in ("SOURCE_REPOSITORY", "STORE_REPOSITORY", "SETTINGS_KEYS"):
            env[name] = re.search(rf"^  {name}: (.+)$", WORKFLOW, re.MULTILINE)[1]
        return subprocess.run(["bash", "-e", "-c", script("Check the inputs")], env=env, capture_output=True,
                              text=True).returncode == 0

    def test_who_may_write_a_store(self):
        self.assertTrue(self.inputs("write"))
        self.assertTrue(self.inputs("write", event="workflow_dispatch"))
        self.assertFalse(self.inputs("write", repository="saltboard/saltboard"))
        self.assertFalse(self.inputs("write", repository="fork/saltboard-qa-media"))
        self.assertFalse(self.inputs("write", ref="refs/heads/feature"))
        self.assertFalse(self.inputs("write", ref="refs/tags/main"))
        for event in ("push", "pull_request", "workflow_run"):
            self.assertFalse(self.inputs("write", event=event))

    def test_the_form_of_the_input(self):
        self.assertTrue(self.inputs("none", repository="fork/repo", event="push"))
        self.assertTrue(self.inputs(f"7@sha256:{'0' * 64}", repository="fork/repo"))
        for store in ("", "read", "7", f"7@sha256:{'0' * 63}", f"7@md5:{'0' * 64}", f"x@sha256:{'0' * 64}",
                      f"7@sha256:{'0' * 64}\nwrite", "write "):
            with self.subTest(store):
                self.assertFalse(self.inputs(store))

    def test_only_the_source_repository_renders_with_its_gradle_cache(self):
        store = f"7@sha256:{'0' * 64}"
        self.assertTrue(self.inputs("none", repository="saltboard/saltboard", cache="main"))
        self.assertFalse(self.inputs(store, repository="saltboard/saltboard", cache="main"))
        for repository in ("saltboard/saltboard-qa-media", "fork/saltboard"):
            for value in ("none", store, "write"):
                self.assertFalse(self.inputs(value, repository=repository, cache="main"))
        for cache in ("", "read", "main\nnone"):
            self.assertFalse(self.inputs("none", repository="saltboard/saltboard", cache=cache))

    def test_a_fork_renders_without_the_cache_instead_of_being_refused(self):
        self.assertTrue(self.inputs("none", repository="fork/saltboard", cache="none"))
        for name in ("qa-screenshots.yml", "readme-screenshots.yml"):
            passed = re.findall(r"^      gradle_cache: (.+)$", (GITHUB / "workflows" / name).read_text("utf-8"), re.MULTILINE)
            self.assertEqual(passed, ["${{ github.repository == 'saltboard/saltboard' && 'main' || 'none' }}"], name)

    def test_a_call_of_another_repository_gets_the_job_without_a_cache(self):
        render, cached = WORKFLOW.split("\njobs:\n")[1].split("\n  render-cached:\n")
        condition = "inputs.gradle_cache == 'main' && github.repository == 'saltboard/saltboard'"
        self.assertIn(f"\n    if: ${{{{ !({condition}) }}}}\n", render)
        self.assertIn(f"\n    if: {condition}\n", cached)
        self.assertIn("\ncache-mode: none\n", WORKFLOW)
        self.assertNotIn("cache-mode", render)
        self.assertIn("\n    cache-mode: read\n", cached)
        self.assertIn("GRADLE_BUILD_ACTION_CACHE_KEY_JOB: tests\n", render)
        self.assertIn("\n  tests:\n", WORKFLOW_CI, "the job whose cache entry the render takes")
        self.assertIn("cache-disabled: ${{ github.job != 'render-cached' }}\n          cache-read-only: true\n", render)

    def test_the_sets_setting(self):
        def accepts(sets):
            return self.inputs("none", settings=json.dumps({"languages": "en", "sets": sets}))

        for sets in ("", " ", "[{}]", "[{},{}]", '[{"screen":"week","system":""},{"screen":"week"}]'):
            with self.subTest(sets):
                self.assertTrue(accepts(sets))
        for sets in ('[{"screen":"week","screen":"today"}]', '[{},{"seed":"1","\\u0073eed":"2"}]', "[{}] [{}]", "[{}",
                     r'[{"screen":"a\n::error::b"}]', r'[{"a\tb":"c"}]', r'[{"screen":"\u0000"}]', '[{"screen":"a\nb"}]',
                     "[" * 20000):
            with self.subTest(sets[:40]):
                self.assertFalse(accepts(sets))


if __name__ == "__main__":
    unittest.main()
