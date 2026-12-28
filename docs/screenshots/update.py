#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The README's screenshots from the QA screenshots job (README.md in this folder). Requires Pillow.

    python3 update.py request <number>   prints the request that renders the sets of sets.json (Publish evidence)
    python3 update.py convert <folder>   writes the images of this folder from the reviewed images of that run
"""
import json
import pathlib
import re
import sys

HERE = pathlib.Path(__file__).resolve().parent
RENDERED = re.compile(r"set(\d+)_.*_(light|dark)(_at-.*)?\.webp")
WIDTH = 720
MAX_BYTES = 120_000


def request(config: dict, number: str) -> dict:
    """The body of the workflow dispatch: one run with every set, in the order of sets.json."""
    inputs = {"number": number, "description": "readme-screenshots", **config["inputs"]}
    inputs["sets"] = json.dumps(list(config["sets"].values()))
    return {"ref": "main", "inputs": inputs}


def plan(config: dict, files: list[str]) -> dict[str, str]:
    """The rendered file of each image: `<name>-<theme>.webp`, or `<name>.webp` for a set of one theme."""
    names = list(config["sets"])
    themes: dict[str, dict[str, str]] = {name: {} for name in names}
    for file in files:
        match = RENDERED.fullmatch(file)
        if not match or not 1 <= int(match[1]) <= len(names):
            raise ValueError(f"{file} is not an image of the sets in sets.json")
        found = themes[names[int(match[1]) - 1]]
        if match[2] in found:
            raise ValueError(f"{file}: its set has more than one image per theme")
        found[match[2]] = file
    missing = [name for name in names if not themes[name]]
    if missing:
        raise ValueError(f"no image for {', '.join(missing)}")
    return {
        f"{name}-{theme}.webp" if len(found) > 1 else f"{name}.webp": file
        for name, found in themes.items()
        for theme, file in found.items()
    }


def convert(config: dict, folder: pathlib.Path) -> None:
    from PIL import Image

    images = plan(config, sorted(path.name for path in folder.glob("*.webp")))
    for old in HERE.glob("*.webp"):
        old.unlink()
    for name, file in images.items():
        with Image.open(folder / file) as rendered:
            size = (WIDTH, round(WIDTH * rendered.height / rendered.width))
            image = rendered.convert("RGB").resize(size, Image.Resampling.LANCZOS)
        image.save(HERE / name, quality=85, method=6)
        kept = (HERE / name).stat().st_size
        print(f"{name}  {size[0]}x{size[1]}  {kept // 1000} kB")
        if kept > MAX_BYTES:
            raise ValueError(f"{name} is larger than {MAX_BYTES // 1000} kB")


def main(arguments: list[str]) -> None:
    config = json.loads((HERE / "sets.json").read_text(encoding="utf-8"))
    match arguments:
        case ["request", number]:
            print(json.dumps(request(config, number)))
        case ["convert", folder]:
            convert(config, pathlib.Path(folder))
        case _:
            sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
