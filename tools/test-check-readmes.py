#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Tests of check-readmes.py: a small repository with three languages, changed in one place per test."""
import importlib.util
import pathlib
import tempfile
import unittest

SCRIPT = pathlib.Path(__file__).resolve().parent / "check-readmes.py"
spec = importlib.util.spec_from_file_location("check_readmes", SCRIPT)
check_readmes = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check_readmes)

LOCALES = '<locale android:name="en" /><locale android:name="pl" /><locale android:name="in" />'
NAMES = "".join(
    f'<string name="language_name_{code}" translatable="false">{name}</string>\n'
    for code, name in (("en", "English"), ("pl", "Polski"), ("in", "Bahasa Indonesia"))
)
MAIN = """# App

[Bahasa Indonesia](docs/readme/README.id.md) · **English** · [Polski](docs/readme/README.pl.md)

A paragraph
of two lines.

> A quote
> of two lines.

## Why

- **One**: see [privacy](PRIVACY.md#the-short-version).
  More of it.
- **Two**

| A | B |
|---|---|
| 1 | 2 |

<img alt="A screen" src="image.webp">

<a href="docs/screenshots/a-light.webp"><picture><source srcset="docs/screenshots/a-dark.webp"><img alt="A" src="docs/screenshots/a-light.webp"></picture></a>

<!-- The end of the part that every translation in docs/readme/ has too. -->

## For developers
"""
POLISH = """# Aplikacja

[Bahasa Indonesia](README.id.md) · [English](../../README.md) · **Polski**

Akapit w jednej linii.

> Cytat w jednej linii.

## Dlaczego

- **Raz**: zobacz [prywatność](../../PRIVACY.md#the-short-version).
- **Dwa**

| A | B |
|---|---|
| 1 | 2 |

<img alt="Ekran" src="../../image.webp">

<a href="../screenshots/a-light.webp"><picture><source srcset="../screenshots/a-dark.webp"><img alt="A" src="../screenshots/a-light.webp"></picture></a>

---

Reszta: [README](../../README.md).
"""
INDONESIAN = POLISH.replace("[Bahasa Indonesia](README.id.md)", "**Bahasa Indonesia**").replace(
    "**Polski**", "[Polski](README.pl.md)"
)


class CheckReadmesTest(unittest.TestCase):
    def errors(self, **changed: str | None) -> list[str]:
        files = {
            "android/app/src/main/res/xml/locales_config.xml": LOCALES,
            "android/app/src/main/res/values/strings.xml": NAMES,
            "PRIVACY.md": "# Privacy\n\n## The *short* version\n",
            "image.webp": "",
            "docs/screenshots/a-light.webp": "",
            "docs/screenshots/a-dark.webp": "",
            "README.md": MAIN,
            "docs/readme/README.pl.md": POLISH,
            "docs/readme/README.id.md": INDONESIAN,
        }
        paths = {"main": "README.md", "polish": "docs/readme/README.pl.md", "extra": "docs/readme/README.xx.md"}
        files.update({paths[key]: text for key, text in changed.items()})
        with tempfile.TemporaryDirectory() as folder:
            root = pathlib.Path(folder)
            for path, text in files.items():
                if text is not None:
                    (root / path).parent.mkdir(parents=True, exist_ok=True)
                    (root / path).write_text(text, encoding="utf-8")
            return check_readmes.check(root)

    def fails(self, message: str, **changed: str | None) -> None:
        errors = self.errors(**changed)
        self.assertTrue(any(message in error for error in errors), f"{message!r} not in {errors}")

    def test_the_same_part_in_every_language_passes(self):
        self.assertEqual([], self.errors())

    def test_a_missing_and_an_unknown_language_fail(self):
        self.fails("README.pl.md is missing (Polski)", polish=None)
        self.fails("README.xx.md belongs to no shipped language", extra=POLISH)

    def test_an_incomplete_or_wrong_language_line_fails(self):
        self.fails("the language line", polish=POLISH.replace("[English](../../README.md) · ", ""))
        self.fails("the language line", polish=POLISH.replace("**Polski**", "[Polski](README.pl.md)"))
        self.fails("missing: Polski", main=MAIN.replace(" · [Polski](docs/readme/README.pl.md)", ""))
        self.fails("no language line", polish=POLISH.replace(" · ", " "))

    def test_a_translation_with_other_blocks_fails(self):
        self.fails("missing: ##", polish=POLISH.replace("## Dlaczego", "### Dlaczego"))
        self.fails("missing: -", polish=POLISH.replace("- **Dwa**\n", ""))
        self.fails("missing: | x3", polish=POLISH.replace("| 1 | 2 |\n", ""))
        self.fails("missing: paragraph", polish=POLISH.replace("Akapit w jednej linii.\n\n", ""))

    def test_a_translation_with_other_links_or_images_fails(self):
        self.fails(
            "missing: PRIVACY.md#the-short-version",
            polish=POLISH.replace("[prywatność](../../PRIVACY.md#the-short-version)", "prywatność"),
        )
        self.fails("missing: image.webp", polish=POLISH.replace('<img alt="Ekran" src="../../image.webp">\n\n', ""))

    def test_a_broken_link_and_an_image_without_text_fail(self):
        self.fails("LICENCE does not exist", main=MAIN + "[licence](LICENCE)\n")
        self.fails("PRIVACY.md has no heading #long", main=MAIN + "[privacy](PRIVACY.md#long)\n")
        self.fails("an image has no alternative text", polish=POLISH.replace("Ekran", ""))

    def test_a_screenshot_that_is_no_link_to_its_file_fails(self):
        message = "docs/screenshots/a-light.webp is not a link to its file"
        link = '<a href="../screenshots/a-light.webp">'
        self.fails(f"README.pl.md: {message}", polish=POLISH.replace(link, "").replace("</a>", ""))
        self.fails(f"README.pl.md: {message}", polish=POLISH.replace(link, '<a href="../screenshots/a-dark.webp">'))
        self.fails(f"README.md: {message}", main=MAIN + "![A](docs/screenshots/a-light.webp)\n")
        self.fails(f"README.md: {message}", main=MAIN + '<img alt="A" src="docs/screenshots/a-light.webp">\n')

    def test_a_link_inside_a_picture_or_to_the_dark_screenshot_fails(self):
        link = '<a href="docs/screenshots/a-light.webp">'
        inside = MAIN.replace(link, "").replace("</picture></a>", "</a></picture>")
        inside = inside.replace('<img alt="A"', f'{link}<img alt="A"')
        self.fails("README.md: docs/screenshots/a-light.webp is not a link to its file", main=inside)
        dark = '<a href="docs/screenshots/a-dark.webp"><img alt="A" src="docs/screenshots/a-dark.webp"></a>\n'
        self.fails("README.md: docs/screenshots/a-dark.webp is not a link to its file", main=MAIN + dark)

    def test_a_linked_screenshot_without_a_file_fails(self):
        image = '<a href="docs/screenshots/b.webp"><img alt="B" src="docs/screenshots/b.webp"></a>\n'
        self.fails("docs/screenshots/b.webp does not exist", main=MAIN + image)

    def test_a_missing_end_fails(self):
        self.fails("no end of the translated part", polish=POLISH.replace("\n---\n", "\n"))
        self.fails("no end of the translated part", main=MAIN.replace("<!-- The end", "<!-- An end"))


if __name__ == "__main__":
    unittest.main()
