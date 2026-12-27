#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""README check (CI, "Repository checks"): the part of README.md for people who use the app exists in every shipped
language, as docs/readme/README.<BCP 47 tag>.md.

It fails when
- a language of the app (locales_config.xml) has no file, or a file has no language;
- a language line does not name every language once, in the order of README.md, with the file's own language as text;
- a translation does not have the same headings, paragraphs, list items and table rows, links and images as README.md;
- a relative link or image leads nowhere (heading anchors included), or an image has no alternative text;
- a screenshot (docs/screenshots/) is not a link to its own file, the light one of a light and dark pair.

The part of README.md starts after the language line and ends at END; a translation's ends at its last "---".

Usage: tools/check-readmes.py [<repository root>]
"""
import collections
import html
import pathlib
import posixpath
import re
import sys

MAIN = "README.md"
FOLDER = "docs/readme"
SCREENSHOTS = "docs/screenshots/"
END = "<!-- The end of the part that every translation"
LOCALES = "android/app/src/main/res/xml/locales_config.xml"
NAMES = "android/app/src/main/res/values/strings.xml"

LANGUAGE = re.compile(r"\*\*([^*\[\]]+)\*\*|\[([^\[\]]+)\]\(([^()\s]+)\)")
LINK = re.compile(r"\]\(([^()\s]+)\)|<(https?://[^>\s]+)>|\b(?:href|src|srcset)=\"([^\"]+)\"")
IMAGE = re.compile(r"<img\b[^>]*>|!\[([^\]]*)\]\([^()\s]+")
SOURCE = re.compile(r"\bsrc=\"([^\"]*)\"|!\[[^\]]*\]\(([^()\s]+)")
# An image, alone or in a <picture>, as the only content of a link to the same file, never the dark one. A link inside a
# <picture> does not count: the image has to be the direct child of the <picture>, or the dark one never shows.
OPENS_ITSELF = re.compile(
    r"<a href=\"([^\"]+)(?<!-dark\.webp)\">(?:<img\b[^>]*\bsrc=\"\1\"[^>]*>"
    r"|<picture>(?:<source\b[^>]*>)*<img\b[^>]*\bsrc=\"\1\"[^>]*></picture>)</a>(?!\s*</picture>)"
)
ALT = re.compile(r"\balt=\"([^\"]*)\"")


def languages(root: pathlib.Path) -> dict[str, str]:
    """Every shipped language: its README's path and its name in its own language."""
    config = (root / LOCALES).read_text(encoding="utf-8")
    strings = (root / NAMES).read_text(encoding="utf-8")
    found = {}
    for code in re.findall(r'<locale android:name="([^"]+)"', config):
        key = "language_name_" + code.lower().replace("-", "_")
        name = re.search(rf'name="{key}"[^>]*>([^<]+)<', strings)
        if not name:
            raise ValueError(f"{NAMES} has no {key}")
        # Android's legacy code for Indonesian; BCP 47 has "id" (docs/ux-i18n.md section 1).
        tag = "id" if code == "in" else code
        found[MAIN if tag == "en" else f"{FOLDER}/README.{tag}.md"] = html.unescape(name[1])
    return found


def language_line(text: str) -> tuple[int, list[tuple[str, str | None]]] | None:
    """Where the text after the language line starts, and the line's languages: name and link (None: only text)."""
    for match in re.finditer(r"^.+ · .+$", text, re.MULTILINE):
        parts = [LANGUAGE.fullmatch(part) for part in match[0].split(" · ")]
        if all(parts):
            return match.end(), [(part[1] or part[2], part[3]) for part in parts]
    return None


def user_part(path: str, text: str, start: int) -> str | None:
    """The part of [text] that every language has, or None without its end."""
    if path == MAIN:
        end = text.find(END, start)
    else:
        end = text.rfind("\n---\n", start)
    return None if end < 0 else text[start:end]


def shape(part: str) -> list[str]:
    """The blocks of the text in their order: heading levels, list items, table rows, quotes and paragraphs."""
    blocks = []
    previous = ""
    for line in part.splitlines():
        marker = re.match(r"(#+) |([-*]) |\d+(\.) |(\|)|(>)", line)
        if marker and not (marker[5] and previous.startswith(">")):
            block = next(group for group in marker.groups() if group)
            blocks.append(f"| x{line.count('|')}" if block == "|" else block)
        elif not marker and line and not line[0].isspace() and not line.startswith("<") and not previous:
            blocks.append("paragraph")
        previous = line
    return blocks


def targets(path: str, text: str) -> list[str]:
    """The links and images of [text], relative ones as paths from the repository root."""
    found = []
    for groups in LINK.findall(text):
        target = next(group for group in groups if group)
        if not re.match(r"[a-z]+:", target):
            file, hash_, anchor = target.partition("#")
            target = posixpath.normpath(posixpath.join(posixpath.dirname(path), file)) if file else path
            target += hash_ + anchor
        found.append(target)
    return found


def unlinked(path: str, text: str) -> list[str]:
    """The screenshots of a README that do not open in full size: each has to be a link to its own file."""
    errors = []
    for image in IMAGE.finditer(OPENS_ITSELF.sub("", text)):
        source = SOURCE.search(image[0])
        file = posixpath.normpath(posixpath.join(posixpath.dirname(path), source[1] or source[2])) if source else ""
        if file.startswith(SCREENSHOTS):
            errors.append(f'{path}: {file} is not a link to its file: <a href="…"> around the whole image')
    return errors


def anchors(text: str) -> set[str]:
    """The anchors GitHub gives the headings of a Markdown file."""
    found = collections.Counter()
    result = set()
    for heading in re.findall(r"^#+ +(.+?) *#*$", re.sub(r"^```.*?^```", "", text, flags=re.M | re.S), re.M):
        plain = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", heading)
        slug = re.sub(r"[^\w\- ]", "", plain.lower()).replace(" ", "-")
        result.add(f"{slug}-{found[slug]}" if found[slug] else slug)
        found[slug] += 1
    return result


def broken(root: pathlib.Path, path: str, text: str) -> list[str]:
    """The relative links of a README that lead nowhere, and its images without an alternative text."""
    errors = []
    for target in dict.fromkeys(targets(path, text)):
        if re.match(r"[a-z]+:", target):
            continue
        file, _, anchor = target.partition("#")
        if file.startswith("../") or not (root / file).exists():
            errors.append(f"{path}: {file} does not exist")
        elif anchor and anchor not in anchors((root / file).read_text(encoding="utf-8")):
            errors.append(f"{path}: {file} has no heading #{anchor}")
    for image in IMAGE.finditer(text):
        alt = ALT.search(image[0])
        if not (alt[1] if alt else image[1] or "").strip():
            errors.append(f"{path}: an image has no alternative text: {image[0]}")
    return errors


def difference(expected: list[str], actual: list[str]) -> str:
    """What a translation lacks or has too much, or else that only the order differs."""
    missing = collections.Counter(expected) - collections.Counter(actual)
    extra = collections.Counter(actual) - collections.Counter(expected)
    parts = [
        f"{word} {', '.join(sorted(counter.elements()))}"
        for word, counter in (("missing:", missing), ("too much:", extra))
        if counter
    ]
    return "; ".join(parts) or "another order"


def check(root: pathlib.Path) -> list[str]:
    shipped = languages(root)
    present = {path.relative_to(root).as_posix() for path in (root / FOLDER).glob("*")} | {MAIN}
    errors = [f"{path} is missing ({shipped[path]})" for path in shipped if not (root / path).exists()]
    errors += [f"{path} belongs to no shipped language" for path in sorted(present - set(shipped))]

    order: list[str] = []
    main_part = ""
    for path in [MAIN, *(path for path in shipped if path != MAIN)]:
        if not (root / path).exists():
            continue
        text = (root / path).read_text(encoding="utf-8")
        errors += broken(root, path, text)
        errors += unlinked(path, text)
        line = language_line(text)
        part = user_part(path, text, line[0]) if line else None
        if not line or part is None:
            errors.append(f"{path}: no {'end of the translated part' if line else 'language line'}")
            if path == MAIN:
                return errors
            continue
        if path == MAIN:
            order = [name for name, _ in line[1]]
            main_part = part
            if sorted(order) != sorted(shipped.values()):
                errors.append(f"{path}: the language line: {difference(list(shipped.values()), order)}")
        files = {name: file for file, name in shipped.items()}
        folder = posixpath.dirname(path)
        expected = [
            (name, None if files[name] == path else posixpath.relpath(files[name], folder or "."))
            for name in order
            if name in files
        ]
        if path != MAIN or sorted(order) == sorted(shipped.values()):
            for wanted, given in zip(expected, line[1]):
                if wanted != given:
                    errors.append(f"{path}: the language line has {given} where {wanted} belongs")
                    break
            else:
                if len(expected) != len(line[1]):
                    errors.append(f"{path}: the language line has {len(line[1])} of {len(expected)} languages")
        if path != MAIN:
            if shape(part) != shape(main_part):
                errors.append(f"{path}: not the blocks of {MAIN}: {difference(shape(main_part), shape(part))}")
            links, main_links = targets(path, part), targets(MAIN, main_part)
            if sorted(links) != sorted(main_links):
                errors.append(f"{path}: not the links and images of {MAIN}: {difference(main_links, links)}")
    return errors


def main() -> None:
    root = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(__file__).resolve().parent.parent
    errors = check(root)
    for error in errors:
        print(f"::error::{error}")
    if errors:
        print(f"A change of the user part of {MAIN} updates every file of {FOLDER}/ in the same pull request.")
        sys.exit(1)
    print(f"{len(languages(root))} languages: complete, with the same blocks, links and images.")


if __name__ == "__main__":
    main()
