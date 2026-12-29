#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""What stands under Problem in the pull request of the README screenshots workflow: the optional text of the person who
starts it, and the commits on main since the images were last changed, in one folded list for each type.

    TEXT=... python3 changes.py check   refuses a text that cannot stand there, before anything is rendered

publish.py uses the rest.
"""
import os
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
IMAGES = "docs/screenshots/*.webp"
# GitHub takes 65,536 characters. The rest is a reserve, because it may count some characters as two.
MAX_BODY = 60_000
MAX_TEXT = 300
MAX_TITLE = 200
# The types of commits.yml, in the order of the lists.
TYPES = {
    "feat": "Features", "fix": "Fixes", "perf": "Performance", "refactor": "Refactoring", "docs": "Documentation",
    "test": "Tests", "build": "Build", "ci": "Continuous integration", "style": "Style", "chore": "Chores",
    "revert": "Reverts",
}
OTHER = "Other"
TITLE = re.compile(r"([a-z]+)(\([^()]*\))?!?: ")
# A web address with or without its scheme. Refusing all of them needs no list of the agents whose sessions have one.
ADDRESS = re.compile(r"://|\bwww\.|\b[a-z0-9-]+\.[a-z]{2,}(:[0-9]+)?/", re.IGNORECASE)
# The place in the description that a later run replaces. Each mark is a line of its own, which no title in a list is.
EMPTY = "<!-- text -->\n<!-- changes -->\n<!-- end of changes -->"
PLACE = re.compile(r"^<!-- text -->\n(.*?)^<!-- changes -->\n.*?^<!-- end of changes -->$", re.MULTILINE | re.DOTALL)


def checked_text(text: str) -> str:
    """The text as it stands in the description, or a ValueError that says what is wrong without repeating it."""
    text = text.strip()
    if len(text) > MAX_TEXT:
        raise ValueError(f"the text has {len(text)} characters; at most {MAX_TEXT} are allowed")
    if not text.isprintable():
        raise ValueError("the text has to be one paragraph, without line breaks or control characters")
    if ADDRESS.search(text):
        raise ValueError("the text must not hold a web address, such as a link to an AI agent session; name an issue "
                         "or pull request by its number")
    # Markup that opens a block or a comment could swallow the rest of the description.
    if text and (not text[0].isalnum() or "<" in text):
        raise ValueError("the text has to start with a letter or digit and must not hold \"<\"")
    return text


def commits_since_images(head: str, root: pathlib.Path = ROOT) -> tuple[str, list[str]] | None:
    """The commit that last changed the images, and the titles of the commits after it up to `head`, newest first. None
    when the history of the checkout does not reach back that far."""
    def log(*arguments: str) -> list[str]:
        out = subprocess.run(["git", "log", *arguments], cwd=root, check=True, stdout=subprocess.PIPE).stdout
        return out.decode("utf-8", "replace").removesuffix("\n").split("\n") if out else []

    found = log("-1", "--format=%H %P", head, "--", IMAGES)
    base, *parents = found[0].split() if found else [""]
    # The oldest commit of a cut history has no parent there and seems to add every file.
    return (base, log("--format=%s", f"{base}..{head}")) if parents else None


def inert(title: str) -> str:
    """A title as inline code, in which GitHub sees no mention, reference, closing keyword, link or HTML."""
    title = " ".join("".join(char if char.isprintable() else " " for char in title).split()) or "(no title)"
    if len(title) > MAX_TITLE:
        title = title[:MAX_TITLE - 1] + "…"
    fence = "`" * (max(map(len, re.findall("`+", title)), default=0) + 1)
    pad = " " if title[0] == "`" or title[-1] == "`" else ""
    return f"{fence}{pad}{title}{pad}{fence}"


def folded_lists(titles: list[str], room: int) -> str:
    """One <details> for each type that occurs. When they are longer than `room`, each keeps its newest titles and says how
    many it leaves out."""
    groups: dict[str, list[str]] = {name: [] for name in [*TYPES.values(), OTHER]}
    for title in titles:
        match = TITLE.match(title)
        groups[TYPES.get(match[1], OTHER) if match else OTHER].append(f"- {inert(title)}")

    def lists(most: int) -> str:
        blocks = []
        for name, lines in groups.items():
            if lines:
                rest = len(lines) - most
                shown = lines[:most] + ([f"- and {rest} older, see the comparison"] if rest > 0 else [])
                blocks.append(f"<details><summary>{name} ({len(lines)})</summary>\n\n" + "\n".join(shown)
                              + "\n\n</details>")
        return "\n\n".join(blocks)

    most = max(map(len, groups.values()))
    while len(text := lists(most)) > room and most:
        most = most * 9 // 10
    return text


def described(history: tuple[str, list[str]] | None, repository: str, head: str, room: int) -> str:
    """The line with the range and its comparison, and the lists. `repository` is the repository's web address."""
    if history is None:
        return ("What changed in the app is not listed: the last change of the images is not in the history that the "
                "workflow checked out.")
    base, titles = history
    if not titles:
        return f"No commit on `main` since the images were last changed (`{base[:8]}`)."
    count = "1 commit" if len(titles) == 1 else f"{len(titles)} commits"
    line = (f"{count} on `main` since the images were last changed, from `{base[:8]}` to `{head[:8]}` "
            f"([comparison]({repository}/compare/{base}...{head})):")
    return f"{line}\n\n{folded_lists(titles, room - len(line) - 2)}"


def filled(body: str, text: str, history: tuple[str, list[str]] | None, repository: str, head: str) -> str:
    """The description with this text and list in their place, or on top when somebody removed the place. Everything else
    stays, and so does the text that is there when the run has none: it may name the issue."""
    body = body.replace("\r\n", "\n")  # an edit in the browser
    place = PLACE.search(body)
    before, after = (body[:place.start()], body[place.end():]) if place else ("", f"\n\n{body}")
    text = text or (place[1].strip() if place else "")
    start = "<!-- text -->\n\n" + (f"{text}\n\n" if text else "") + "<!-- changes -->\n\n"
    end = "\n\n<!-- end of changes -->"
    room = MAX_BODY - sum(map(len, (before, start, end, after)))
    return before + start + described(history, repository, head, room) + end + after


if __name__ == "__main__":
    if sys.argv[1:] != ["check"]:
        sys.exit(__doc__)
    try:
        checked_text(os.environ["TEXT"])
    except ValueError as error:
        sys.exit(f"::error::{error}")
