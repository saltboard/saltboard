#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The steps of the README screenshots workflow (.github/workflows/readme-screenshots.yml) that talk to GitHub.

    python3 publish.py prepare <folder> <Pillow's folder>
        read-only: checks and converts the images of this run's render, and writes those that differ visibly from the
        ones in the repository to <folder>
    python3 publish.py push
        checks the prepared images again, commits them to a branch and opens the pull request, or adds a commit to the
        open one

Both read artifacts of their own run only, as zips in memory: nothing is unpacked to a path that an artifact names. The
token (GITHUB_TOKEN) goes only into the header of REST calls, never to the address an artifact is downloaded from.
"""
import base64
import datetime
import hashlib
import io
import json
import os
import pathlib
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
import zipfile
import zlib

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import changes  # `python3 -I` leaves this folder out of the path until here
import update

FOLDER = "docs/screenshots"
BOT = "github-actions[bot]"
BRANCH = re.compile(r"docs/readme-screenshots-[1-9][0-9]{0,19}")
SHA = re.compile(r"[0-9a-f]{40}")
TITLE = "docs(readme): new screenshots of the app"
MAX_ARTIFACT_BYTES = 64 * 2**20
SETTING = ("Settings > Actions > General > Workflow permissions: \"Allow GitHub Actions to create and approve pull "
           "requests\"")
CHECKS = ("Its checks wait for a person: open the pull request, click **Approve workflows to run** and look at every "
          "image.")


class Problem(Exception):
    """Why the run stops, in words for its log."""


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


class GitHub:
    """The REST calls of one repository."""

    def __init__(self, repository: str, token: str, api: str) -> None:
        self.root = f"{api}/repos/{repository}/"
        self.token = token
        self.opener = urllib.request.build_opener(_NoRedirect)

    def _open(self, method: str, path: str, body: dict | None = None):
        request = urllib.request.Request(
            self.root + path, method=method, data=None if body is None else json.dumps(body).encode(),
            headers={"Authorization": f"Bearer {self.token}", "Accept": "application/vnd.github+json",
                     "X-GitHub-Api-Version": "2022-11-28", "Content-Type": "application/json"})
        return self.opener.open(request, timeout=60)

    def send(self, method: str, path: str, body: dict | None = None) -> tuple[int, object]:
        """The HTTP status and the JSON answer, None for an error or an empty answer."""
        try:
            with self._open(method, path, body) as response:
                raw = response.read()
                return response.status, json.loads(raw) if raw else None
        except urllib.error.HTTPError as error:
            return error.code, None
        except (OSError, ValueError) as error:
            raise Problem(f"{method} {path} failed: {error!a}") from None

    def call(self, method: str, path: str, body: dict | None = None):
        status, answer = self.send(method, path, body)
        if status not in (200, 201):
            raise Problem(f"{method} {path} answered HTTP {status}")
        return answer

    def download(self, artifact: int) -> bytes:
        """An artifact's zip. The API redirects to a signed address, which never gets the token."""
        try:
            with self._open("GET", f"actions/artifacts/{artifact}/zip") as response:
                raise Problem(f"HTTP {response.status} instead of the address of an artifact")
        except urllib.error.HTTPError as error:
            address = error.headers.get("Location", "") if error.code in (302, 307) else ""
        except OSError as error:
            raise Problem(f"the artifact cannot be downloaded: {error!a}") from None
        if urllib.parse.urlsplit(address).scheme != "https":
            raise Problem("GitHub gives no address for the artifact")
        try:
            with urllib.request.urlopen(address, timeout=120) as response:
                data = response.read(MAX_ARTIFACT_BYTES + 1)
        except OSError as error:
            raise Problem(f"the artifact cannot be downloaded: {error!a}") from None
        if len(data) > MAX_ARTIFACT_BYTES:
            raise Problem("the artifact is larger than allowed")
        return data


def read_zip(data: bytes, most: int, limit: int) -> dict[str, bytes]:
    """The files of an untrusted zip: at most `most` files of at most `limit` bytes each. The caller checks the names,
    which never become paths."""
    files: dict[str, bytes] = {}
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            members = archive.infolist()
            if len(members) > most:
                raise Problem(f"the artifact holds {len(members)} files; at most {most} are expected")
            for member in members:
                if member.filename in files:
                    raise Problem(f"{member.filename!a} is in the artifact twice")
                with archive.open(member) as file:
                    content = file.read(limit + 1)
                if len(content) > limit:
                    raise Problem(f"{member.filename!a} is larger than allowed")
                files[member.filename] = content
    except (zipfile.BadZipFile, zlib.error, OSError, EOFError, ValueError, RuntimeError) as error:
        raise Problem(f"the artifact cannot be read: {error!a}") from None
    return files


def artifact(github: GitHub, run: str, name: str) -> bytes:
    """The zip of the one artifact with this name of this run."""
    answer = github.call("GET", f"actions/runs/{run}/artifacts?name={name}&per_page=100")
    found = [item for item in answer["artifacts"] if item["name"] == name and not item["expired"]]
    if len(found) != 1:
        raise Problem(f"the run has {len(found)} artifacts named {name} instead of one")
    return github.download(int(found[0]["id"]))


def open_pull(github: GitHub, repository: str) -> dict | None:
    """The open pull request of this workflow: the bot opened it, from a branch of this repository with its name."""
    found, page = [], 1
    while pulls := github.call("GET", f"pulls?state=open&base=main&per_page=100&page={page}"):
        found += [pull for pull in pulls if pull["user"]["login"] == BOT and BRANCH.fullmatch(pull["head"]["ref"])
                  and (pull["head"]["repo"] or {}).get("full_name") == repository]
        page += 1
    if len(found) > 1:
        numbers = ", ".join(f"#{pull['number']}" for pull in found)
        raise Problem(f"{numbers} are open pull requests of this workflow: close all but one and start a new run")
    return found[0] if found else None


def current_images(github: GitHub, commit: str) -> dict[str, bytes]:
    """The images of the README in a commit."""
    found = {}
    for item in github.call("GET", f"contents/{FOLDER}?ref={commit}"):
        if item["type"] == "file" and item["name"].endswith(".webp"):
            found[item["name"]] = base64.b64decode(github.call("GET", f"git/blobs/{item['sha']}")["content"])
    return found


def prepare(github: GitHub, env: dict[str, str], folder: pathlib.Path) -> tuple[dict[str, str], str]:
    """Writes the images that change to `folder`: the outputs for `push` and the text for the run summary."""
    config = update.read_config()
    names = update.images(config)
    files = read_zip(artifact(github, env["GITHUB_RUN_ID"], env["RENDERED"]), len(names), update.MAX_RENDERED_BYTES)
    try:
        planned = update.plan(config, list(files))
    except ValueError as error:
        raise Problem(str(error)) from None

    pull = open_pull(github, env["GITHUB_REPOSITORY"])
    base = pull["head"]["sha"] if pull else env["GITHUB_SHA"]
    old = current_images(github, base)
    folder.mkdir(parents=True)
    hashes = {}
    for name, file in planned.items():
        try:
            new = update.convert(files[file])
            changed = name not in old or update.visible_change(old[name], new)
        except ValueError as error:
            raise Problem(f"{name}: {error}") from None
        print(f"{name}  {len(new) // 1000} kB  {'changed' if changed else 'no visible change'}")
        if changed:
            (folder / name).write_bytes(new)
            hashes[name] = hashlib.sha256(new).hexdigest()

    where = f"the open pull request #{pull['number']}" if pull else "`main`"
    if hashes:
        text = f"{len(hashes)} of {len(planned)} images differ visibly from {where}: {', '.join(hashes)}."
    else:
        text = f"No image differs visibly from {where}, so there is nothing to commit and no pull request to open."
    return {"images": json.dumps(hashes) if hashes else "", "base": base}, text


def checked_images(data: bytes, listed: str) -> dict[str, bytes]:
    """The prepared images. The job that made them decoded untrusted files, so everything about them is checked again:
    names of sets.json only, the listed hashes, the container, the size."""
    known = set(update.images(update.read_config()).values())
    hashes = json.loads(listed)
    files = read_zip(data, len(known), update.MAX_BYTES)
    if not files or set(files) != set(hashes) or not set(files) <= known:
        raise Problem("the prepared images are not the listed ones")
    for name, content in files.items():
        if hashlib.sha256(content).hexdigest() != hashes[name]:
            raise Problem(f"{name} has another SHA-256 than listed")
        try:
            update.check_image(content)
        except ValueError as error:
            raise Problem(f"{name}: {error}") from None
    return dict(sorted(files.items()))


def comparison(env: dict[str, str], names: list[str], old: set[str], before: str, after: str) -> str:
    """A table with the old and the new version of each image. The addresses name commits, so they stay valid."""
    def cell(name: str, commit: str, what: str) -> str:
        address = f"{env['GITHUB_SERVER_URL']}/{env['GITHUB_REPOSITORY']}/blob/{commit}/{FOLDER}/{name}?raw=true"
        return f'<img src="{address}" width="300" alt="{name}, {what}">'

    rows = [f"| `{name}` | {cell(name, before, 'before') if name in old else 'new'} | {cell(name, after, 'after')} |"
            for name in names]
    return "\n".join(["| Image | Before | After |", "|---|---|---|", *rows])


def rendered_from(env: dict[str, str]) -> str:
    run = f"{env['GITHUB_SERVER_URL']}/{env['GITHUB_REPOSITORY']}/actions/runs/{env['GITHUB_RUN_ID']}"
    day = datetime.date.fromisoformat(env["DAY"])
    return f"rendered from {env['GITHUB_SHA']} with synthetic data only, as on {day.day} {day:%B %Y} ([run]({run}))"


def pull_text(env: dict[str, str], table: str) -> str:
    """The description, by .github/PULL_REQUEST_TEMPLATE.md. A ticked box is what the workflow did itself."""
    return f"""## Problem

The app looks different from the screenshots in the README.

{changes.EMPTY}

## Solution

New images, {rendered_from(env)}. Only images with a visible change are replaced. How they are made:
`docs/screenshots/README.md`.

{table}

A later run of the workflow adds a commit here and a comment with its images, and renews the list under Problem.

## Tests

The workflow checked name, format, size and SHA-256 of every image. It cannot see whether an image is good: that is the
review.

## Checklist

- [x] PR title follows Conventional Commits
- [ ] The description names the issue of this update (`AGENTS.md`: every change starts as an issue)
- [ ] Every image looked at: the right screen, nothing cut off, no placeholder, "Data from Garmin" visible
- [ ] Alternative texts in `README.md` and every `docs/readme/README.*.md`, and the table in `docs/screenshots/README.md`,
  still say what the images show (change them on this branch)

<details><summary>Not applicable (5)</summary>

- Tests for new logic: only images change
- New strings / RTL: no strings of the app
- Network hosts, permissions, SDKs, dependencies: none
- `NOTICE` and the licence list: no new third-party components
- Docs: the way the images are made stays the same

</details>
"""


def push(github: GitHub, env: dict[str, str]) -> str:
    """Commits the prepared images on top of the commit they were compared with; the text for the run summary."""
    repository, base, head = env["GITHUB_REPOSITORY"], env["BASE"], env["GITHUB_SHA"]
    try:
        note = changes.checked_text(env["TEXT"])
    except ValueError as error:
        raise Problem(str(error)) from None
    history = changes.commits_since_images(head)
    files = checked_images(artifact(github, env["GITHUB_RUN_ID"], env["PREPARED"]), env["IMAGES"])
    pull = open_pull(github, repository)
    if not SHA.fullmatch(base) or base != (pull["head"]["sha"] if pull else head):
        raise Problem("the pull request of this workflow was opened, closed or changed during the run: start a new run")

    old = {item["name"] for item in github.call("GET", f"contents/{FOLDER}?ref={base}")}
    entries = []
    for name, content in files.items():
        blob = github.call("POST", "git/blobs", {"content": base64.b64encode(content).decode(), "encoding": "base64"})
        entries.append({"path": f"{FOLDER}/{name}", "mode": "100644", "type": "blob", "sha": blob["sha"]})
    tree = github.call("POST", "git/trees",
                       {"base_tree": github.call("GET", f"git/commits/{base}")["tree"]["sha"], "tree": entries})
    commit = github.call("POST", "git/commits", {"message": TITLE, "tree": tree["sha"], "parents": [base]})["sha"]
    table = comparison(env, list(files), old, base, commit)

    def described(body: str) -> str:
        return changes.filled(body, note, history, f"{env['GITHUB_SERVER_URL']}/{repository}", head)

    if pull:
        # Without force GitHub takes only a commit on top of the branch, so nobody's commit is ever lost.
        status, _ = github.send("PATCH", f"git/refs/heads/{pull['head']['ref']}", {"sha": commit, "force": False})
        if status != 200:
            raise Problem(f"the branch of #{pull['number']} did not take the commit (HTTP {status}); if somebody pushed "
                          "to it during the run, start a new run")
        number = pull["number"]
        status, _ = github.send("PATCH", f"pulls/{number}", {"body": described(pull["body"] or "")})
        if status != 200:
            print(f"::warning::The description of #{number} could not be updated (HTTP {status}).")
        status, _ = github.send("POST", f"issues/{number}/comments", {
            "body": f"New images, {rendered_from(env)}. Each one and its alternative texts need a look again.\n\n{table}"})
        if status != 201:
            print(f"::warning::The comment with the new images could not be written (HTTP {status}).")
        return f"Added {len(files)} images to #{number}. {CHECKS}"

    branch = f"docs/readme-screenshots-{env['GITHUB_RUN_ID']}"
    status, _ = github.send("POST", "git/refs", {"ref": f"refs/heads/{branch}", "sha": commit})
    if status != 201:
        raise Problem(f"the branch {branch} cannot be created (HTTP {status})")
    status, pull = github.send("POST", "pulls", {
        "title": TITLE, "head": branch, "base": "main", "body": described(pull_text(env, table))})
    if status != 201:
        github.send("DELETE", f"git/refs/heads/{branch}")  # this run made it a moment ago
        raise Problem(f"the pull request cannot be opened (HTTP {status}). If {SETTING} is off, an administrator turns it "
                      "on; then \"Re-run failed jobs\" opens it without rendering again")
    return f"Opened #{pull['number']} with {len(files)} images. {CHECKS}"


def main(arguments: list[str]) -> None:
    env = dict(os.environ)
    github = GitHub(env["GITHUB_REPOSITORY"], env["GITHUB_TOKEN"], env["GITHUB_API_URL"])
    try:
        match arguments:
            case ["prepare", folder, pillow]:
                sys.path.insert(0, pillow)  # `python3 -I` takes no PYTHONPATH
                outputs, text = prepare(github, env, pathlib.Path(folder))
                with open(env["GITHUB_OUTPUT"], "a", encoding="utf-8") as file:
                    file.writelines(f"{key}={value}\n" for key, value in outputs.items())
            case ["push"]:
                text = push(github, env)
            case _:
                sys.exit(__doc__)
    except Problem as problem:
        sys.exit(f"::error::{problem}")
    print(text)
    with open(env["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as file:
        file.write(f"{text}\n")


if __name__ == "__main__":
    main(sys.argv[1:])
