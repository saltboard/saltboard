#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The README's screenshots (README.md in this folder): what the render makes, and how its files become the images here.

    python3 update.py day              prints the day that the images of a run started now show, YYYY-MM-DD
    python3 update.py settings <day>   prints the settings that render sets.json on that day (`settings` of qa-render.yml)

publish.py uses the rest. Only `convert` and `visible_change` need Pillow; everything else is the standard library, so
the job that writes checks the images without decoding them.
"""
import datetime
import io
import json
import pathlib
import re
import struct
import sys

HERE = pathlib.Path(__file__).resolve().parent
RENDERED = re.compile(r"set([1-9])_[a-z0-9_-]+_(light|dark)(?:_at-[a-z0-9-]+)?\.webp")
WIDTH = 720
MAX_BYTES = 120_000
# A rendered image: a lossless WebP of a phone's window or of a share image.
MAX_RENDERED_BYTES = 8 * 2**20
MAX_RENDERED_SIDE = 4096
# Two images differ visibly when the mean colour of a square of so many pixels a side differs by more than this in one
# channel (0 to 255). Small squares find a changed stroke of a digit (3 x 12 px moves one by about 40 or more), large ones
# a slightly different colour of a card or background. Encoding the README's images again at another quality moves a small
# square by up to about 27 and a large one by up to about 4.
VISIBLE = {4: 30, 32: 6}


def read_config() -> dict:
    return json.loads((HERE / "sets.json").read_text(encoding="utf-8"))


def shown_day(run: datetime.date) -> datetime.date:
    """The third-last day of the month before the run. The calendar of Trends is nearly full then and still has days to
    come, and every run of a month shows the same day, so its images differ only when the app does."""
    return run.replace(day=1) - datetime.timedelta(days=3)


def settings(config: dict, day: datetime.date) -> dict[str, str]:
    """The settings of one render with every set, in the order of sets.json, all of them on `day`. A set with a `system`
    of its own replaces the shared one as a whole, so the date is added to both."""
    def dated(inputs: dict[str, str]) -> dict[str, str]:
        return {**inputs, "system": f"{inputs['system']} date={day}"} if "system" in inputs else inputs

    return {**dated(config["inputs"]), "sets": json.dumps([dated(inputs) for inputs in config["sets"].values()])}


def images(config: dict) -> dict[tuple[int, str], str]:
    """The image of each set (from 1) and theme: `<name>-<theme>.webp`, or `<name>.webp` for a set of one theme."""
    names = {}
    for number, (name, inputs) in enumerate(config["sets"].items(), 1):
        system = inputs.get("system", config["inputs"]["system"])
        themes = re.search(r"\btheme=([a-z,]+)", system)[1].split(",")
        for theme in themes:
            names[number, theme] = f"{name}-{theme}.webp" if len(themes) > 1 else f"{name}.webp"
    return names


def plan(config: dict, files: list[str]) -> dict[str, str]:
    """The rendered file of each image. The names are untrusted: exactly one file per image, and no other."""
    names = images(config)
    found: dict[str, str] = {}
    for file in files:
        match = RENDERED.fullmatch(file)
        name = names.get((int(match[1]), match[2])) if match else None
        if not name:
            raise ValueError(f"{file!a} is not an image of the sets in sets.json")
        if name in found:
            raise ValueError(f"{file!a}: {name} has more than one image")
        found[name] = file
    missing = [name for name in names.values() if name not in found]
    if missing:
        raise ValueError(f"no image for {', '.join(missing)}")
    return found


def webp_size(data: bytes, kind: bytes) -> tuple[int, int]:
    """Width and height of a WebP that is one plain still image: a RIFF header and a single chunk, `VP8L` (lossless) or
    `VP8 ` (lossy). Metadata, animation, transparency next to a lossy image and appended data need more and are refused."""
    if len(data) < 30 or data[:4] != b"RIFF" or data[8:12] != b"WEBP" or data[12:16] != kind:
        raise ValueError(f"not a WebP with one {kind.decode().strip()} image")
    riff, chunk = struct.unpack("<I", data[4:8])[0], struct.unpack("<I", data[16:20])[0]
    if riff != len(data) - 8 or 20 + chunk + chunk % 2 != len(data) or (chunk % 2 and data[-1]):
        raise ValueError("the WebP holds more or less than its one image")
    if kind == b"VP8L":
        bits = struct.unpack("<I", data[21:25])[0]
        if data[20] != 0x2F or bits >> 29:
            raise ValueError("no lossless image data")
        return (bits & 0x3FFF) + 1, (bits >> 14 & 0x3FFF) + 1
    if data[20] & 1 or data[23:26] != b"\x9d\x01\x2a":
        raise ValueError("no lossy image data")
    width, height = struct.unpack("<HH", data[26:30])
    return width & 0x3FFF, height & 0x3FFF


def check_image(data: bytes) -> None:
    """Refuses anything but an image as `convert` writes it: lossy WebP, WIDTH wide, at most MAX_BYTES."""
    if len(data) > MAX_BYTES:
        raise ValueError(f"larger than {MAX_BYTES // 1000} kB")
    width, height = webp_size(data, b"VP8 ")
    if width != WIDTH or not WIDTH <= height <= 3 * WIDTH:
        raise ValueError(f"{width}x{height} px instead of a portrait image {WIDTH} px wide")


def _decode(data: bytes):
    from PIL import Image

    try:
        with Image.open(io.BytesIO(data), formats=["WEBP"]) as image:
            return image.convert("RGB")
    except (OSError, SyntaxError, ValueError, Image.DecompressionBombError) as error:
        raise ValueError(f"cannot be decoded: {error!a}") from None


def convert(rendered: bytes) -> bytes:
    """The image for the README from a rendered one, which is untrusted: WebP, WIDTH px wide, without metadata."""
    from PIL import Image

    width, height = webp_size(rendered, b"VP8L")
    if width < WIDTH or not width <= height <= MAX_RENDERED_SIDE:
        raise ValueError(f"{width}x{height} px is not the size of a rendered screen")
    image = _decode(rendered).resize((WIDTH, round(WIDTH * height / width)), Image.Resampling.LANCZOS)
    out = io.BytesIO()
    # Only the pixels: nothing that the decoder found beside them.
    Image.frombytes("RGB", image.size, image.tobytes()).save(out, "WEBP", quality=85, method=6)
    data = out.getvalue()
    check_image(data)
    return data


def visible_change(old: bytes, new: bytes) -> bool:
    """Whether a person can see a difference, so that encoding the same picture again is none (VISIBLE)."""
    from PIL import ImageChops

    before, after = _decode(old), _decode(new)
    if before.size != after.size:
        return True
    return any(high > limit for side, limit in VISIBLE.items()
               for _, high in ImageChops.difference(before.reduce(side), after.reduce(side)).getextrema())


if __name__ == "__main__":
    match sys.argv[1:]:
        case ["day"]:
            print(shown_day(datetime.datetime.now(datetime.UTC).date()))
        case ["settings", day]:
            print(json.dumps(settings(read_config(), datetime.date.fromisoformat(day))))
        case _:
            sys.exit(__doc__)
