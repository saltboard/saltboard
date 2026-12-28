#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Tests for the step "Compress the PNGs" of .github/workflows/qa-render.yml: its script runs against synthetic PNGs,
and a decoder written independently of it compares the pixels.
Run: tools/test-qa-render-png.py
"""

import os
import pathlib
import random
import re
import struct
import subprocess
import sys
import tempfile
import textwrap
import unittest
import zlib

WORKFLOW = (pathlib.Path(__file__).resolve().parent.parent / ".github/workflows/qa-render.yml").read_text("utf-8")
STEP = re.search(r"^      - name: Compress the PNGs\n(?:        .*\n)*?        run: \|\n((?:          .*\n|\n)+)",
                 WORKFLOW, re.MULTILINE)
SCRIPT = textwrap.dedent(STEP[1])
SIGNATURE = b"\x89PNG\r\n\x1a\n"


def predict(kind, left, up, corner):
    if kind == 4:
        p = left + up - corner
        return min((left, up, corner), key=lambda value: abs(p - value))  # the first one wins a tie
    return (0, left, up, (left + up) // 2)[kind]


def filtered(lines, channels, kinds):
    """The lines with PNG line filters, one of `kinds` after the other."""
    out, up = b"", bytes(len(lines[0]))
    for y, line in enumerate(lines):
        kind = kinds[y % len(kinds)]
        out += bytes([kind]) + bytes(
            (value - predict(kind, line[i - channels] if i >= channels else 0, up[i],
                             up[i - channels] if i >= channels else 0)) & 255
            for i, value in enumerate(line))
        up = line
    return out


def png(lines, channels, kinds=(0, 1, 2, 3, 4), extra=(), idat=None):
    def chunk(name, body):
        return struct.pack(">I", len(body)) + name + body + struct.pack(">I", zlib.crc32(name + body))

    header = struct.pack(">IIBBBBB", len(lines[0]) // channels, len(lines), 8, {3: 2, 4: 6}[channels], 0, 0, 0)
    pixels = zlib.compress(filtered(lines, channels, kinds), 1) if idat is None else idat
    middle = len(pixels) // 2
    return b"".join([SIGNATURE, chunk(b"IHDR", header), *(chunk(*item) for item in extra),
                     chunk(b"IDAT", pixels[:middle]), chunk(b"IDAT", pixels[middle:]), chunk(b"IEND", b"")])


def read(data):
    """The chunks other than IDAT, and the pixels as RGBA lines."""
    assert data.startswith(SIGNATURE)
    parts, idat, offset = {}, b"", len(SIGNATURE)
    while offset < len(data):
        (length,), name = struct.unpack(">I", data[offset:offset + 4]), data[offset + 4:offset + 8]
        body = data[offset + 8:offset + 8 + length]
        assert struct.unpack(">I", data[offset + 8 + length:offset + 12 + length])[0] == zlib.crc32(name + body)
        if name == b"IDAT":
            idat += body
        else:
            parts[name] = body
        offset += 12 + length
    width, height, depth, colour = struct.unpack(">IIBB", parts[b"IHDR"][:10])
    assert depth == 8
    channels = {2: 3, 6: 4}[colour]
    raw, stride, lines, up = zlib.decompress(idat), width * channels, [], bytes(width * channels)
    assert len(raw) == height * (stride + 1)
    for y in range(height):
        kind, *line = raw[y * (stride + 1):(y + 1) * (stride + 1)]
        for i in range(stride):
            first = i < channels
            line[i] = (line[i] + predict(kind, 0 if first else line[i - channels], up[i],
                                         0 if first else up[i - channels])) & 255
        up = bytes(line)
        lines.append(up if channels == 4 else
                     b"".join(up[i:i + 3] + b"\xff" for i in range(0, stride, 3)))
    return parts, lines


def picture(alpha, width=61, height=50):
    """Flat areas, thin lines and a little noise, in RGBA, like a screen of the app."""
    noise = random.Random(442)
    lines = []
    for y in range(height):
        line = bytearray()
        for x in range(width):
            colour = (noise.randbytes(3) if x < 3 else b"\xff\x01\x7f" if (x * y) % 7 == 1 else b"\x12\x80\xfe")
            line += colour + bytes([alpha(x, y)])
        lines.append(bytes(line))
    return lines


class Compress(unittest.TestCase):
    def run_step(self, **images):
        with tempfile.TemporaryDirectory() as folder:
            script, out = pathlib.Path(folder, "step.py"), pathlib.Path(folder, "out")
            script.write_text(SCRIPT, "utf-8")
            out.mkdir()
            for name, data in images.items():
                (out / f"{name}.png").write_bytes(data)
            result = subprocess.run([sys.executable, "-I", script], env={**os.environ, "OUT": str(out)},
                                    capture_output=True, text=True, check=False)
            return result, {path.stem: path.read_bytes() for path in out.iterdir()}

    def test_opaque_images_keep_every_pixel_without_the_alpha_channel(self):
        lines = picture(lambda x, y: 255)
        extra = [(b"sBIT", b"\x08\x08\x08\x08"), (b"sRGB", b"\0")]
        images = {f"filter{kind}": png(lines, 4, [kind], extra) for kind in range(5)}
        images["mixed"] = png(lines, 4, extra=extra)
        result, after = self.run_step(**images)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        for name, data in after.items():
            with self.subTest(name):
                parts, pixels = read(data)
                self.assertEqual(lines, pixels)
                self.assertEqual(2, parts[b"IHDR"][9])
                self.assertEqual((b"\x08\x08\x08", b"\0"), (parts[b"sBIT"], parts[b"sRGB"]))
                self.assertLess(len(data), len(images[name]))
        self.assertEqual(1, len(set(after.values())), "the same pixels give the same bytes")

    def test_one_translucent_pixel_keeps_the_alpha_channel(self):
        lines = picture(lambda x, y: 254 if (x, y) == (60, 49) else 255)
        result, after = self.run_step(image=png(lines, 4, extra=[(b"sBIT", b"\x08\x08\x08\x08")]))
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        parts, pixels = read(after["image"])
        self.assertEqual((lines, 6, b"\x08\x08\x08\x08"), (pixels, parts[b"IHDR"][9], parts[b"sBIT"]))

    def test_other_kinds_and_compressed_files_stay_as_they_are(self):
        opaque = png(picture(lambda x, y: 255), 4)
        _, once = self.run_step(image=opaque)
        other = png([bytes(30)] * 4, 3)
        result, after = self.run_step(image=once["image"], other=other)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual({"image": once["image"], "other": other}, after)

    def test_unreadable_pixels_fail_the_run(self):
        lines = picture(lambda x, y: 255)
        raw = filtered(lines, 4, [0])
        broken = {
            "short": zlib.compress(raw[:-1]),
            "long": zlib.compress(raw + b"\0"),
            "filter": zlib.compress(b"\x05" + raw[1:]),
            "stream": b"not zlib data",
        }
        for name, idat in broken.items():
            with self.subTest(name):
                result, _ = self.run_step(good=png(lines, 4), bad=png(lines, 4, idat=idat))
                self.assertEqual(1, result.returncode, result.stderr)
                self.assertIn("::error::The pixels cannot be read, bad.png", result.stdout)


if __name__ == "__main__":
    unittest.main()
