#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Tests for the steps "Install the WebP encoder" and "Convert to WebP" of .github/workflows/qa-render.yml: their own
scripts install the encoder (from PyPI, Linux on x86-64 with Python 3.13 or 3.14) and convert synthetic PNGs.
Run: tools/test-qa-render-webp.py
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
WIDTH, HEIGHT = 61, 50


def script(step):
    """The `run: |` block of a step."""
    match = re.search(rf"^      - name: {re.escape(step)}\n(?:        .*\n)*?        run: \|\n((?:          .*\n|\n)+)",
                      WORKFLOW, re.MULTILINE)
    assert match, f"the step {step!r} is not in qa-render.yml"
    return textwrap.dedent(match[1])


def chunk(name, body):
    return struct.pack(">I", len(body)) + name + body + struct.pack(">I", zlib.crc32(name + body))


def png(pixels, channels=4, depth=8, extra=b""):
    """A PNG of WIDTH x HEIGHT with these pixels, without line filters."""
    stride = len(pixels) // HEIGHT
    raw = b"".join(b"\0" + pixels[y * stride:(y + 1) * stride] for y in range(HEIGHT))
    header = struct.pack(">IIBBBBB", WIDTH, HEIGHT, depth, {3: 2, 4: 6}[channels], 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + extra + chunk(b"IDAT", zlib.compress(raw))
            + chunk(b"IEND", b""))


def pixels(alpha=lambda index: 255):
    """Noise next to a flat area, in RGBA."""
    noise = random.Random(442)
    return b"".join((noise.randbytes(3) if index % WIDTH < 20 else b"\x12\x80\xfe") + bytes([alpha(index)])
                    for index in range(WIDTH * HEIGHT))


class ConvertToWebp(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.temp.cleanup)
        subprocess.run(["bash", "-c", script("Install the WebP encoder")], check=True,
                       env={**os.environ, "RUNNER_TEMP": cls.temp.name})
        sys.path.insert(0, os.path.join(cls.temp.name, "webp-encoder"))
        cls.addClassCleanup(sys.path.pop, 0)
        from PIL import Image
        cls.image = Image

    def convert(self, prepare=lambda script: script, **files):
        with tempfile.TemporaryDirectory() as folder:
            step, out = pathlib.Path(folder, "step.py"), pathlib.Path(folder, "out")
            step.write_text(prepare(script("Convert to WebP")), "utf-8")
            out.mkdir()
            for name, data in files.items():
                (out / f"{name}.png").write_bytes(data)
            result = subprocess.run([sys.executable, "-I", step], capture_output=True, text=True, check=False,
                                    timeout=120, env={**os.environ, "RUNNER_TEMP": self.temp.name, "OUT": str(out)})
            rgba = {}
            for path in out.glob("*.webp"):
                with self.image.open(path) as image:
                    rgba[path.stem] = image.convert("RGBA").tobytes()
            return result, {path.name: path.read_bytes() for path in out.iterdir()}, rgba

    def test_every_pixel_stays_the_same(self):
        images = {
            "opaque": pixels(),
            "translucent": pixels(lambda index: index % 256),
            "transparent": pixels(lambda index: 0),  # with colours that nobody sees
        }
        result, files, rgba = self.convert(**{name: png(data) for name, data in images.items()})
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual({f"{name}.webp" for name in images}, set(files))
        self.assertEqual(images, rgba)

    def test_rgb_images_are_converted_too(self):
        rgb = random.Random(1).randbytes(3 * WIDTH * HEIGHT)
        result, _, rgba = self.convert(image=png(rgb, channels=3))
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual(b"".join(rgb[i:i + 3] + b"\xff" for i in range(0, len(rgb), 3)), rgba["image"])

    def test_same_pixels_give_the_same_file_without_metadata(self):
        extra = chunk(b"tEXt", b"Comment\0secret") + chunk(b"gAMA", struct.pack(">I", 45455))
        result, files, _ = self.convert(plain=png(pixels()), tagged=png(pixels(), extra=extra))
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual(files["plain.webp"], files["tagged.webp"])
        data = files["plain.webp"]
        self.assertEqual((b"RIFF", len(data) - 8, b"WEBP", b"VP8L"), struct.unpack("<4sI4s4s", data[:16]))
        self.assertLessEqual(len(data) - 20 - struct.unpack("<I", data[16:20])[0], 1, "one chunk only")

    def test_other_pixels_keep_the_png_and_fail_the_run(self):
        def lossy(text):
            self.assertIn("lossless=True", text)
            return text.replace("lossless=True", "lossless=False")

        result, files, _ = self.convert(prepare=lossy, image=png(pixels()))
        self.assertEqual(1, result.returncode, result.stderr)
        self.assertIn("other pixels", result.stdout)
        self.assertIn("image.png", files)

    def test_a_killed_process_fails_the_run(self):
        def killed(text):
            start = "    if path.is_symlink()"
            self.assertIn(start, text)
            return text.replace(start, "    os.kill(os.getpid(), 9)\n" + start)

        result, files, _ = self.convert(prepare=killed, image=png(pixels()))
        self.assertEqual(1, result.returncode, result.stderr)
        self.assertEqual({"image.png"}, set(files))

    def test_unreadable_and_unexpected_files_fail_the_run(self):
        good = png(pixels())
        broken = {
            "cut": good[:-200],
            "text": b"not a PNG",
            "empty": b"",
            "crc": good.replace(b"IHDR", b"IHDX", 1),
            "deep": png(bytes(8 * WIDTH * HEIGHT), depth=16),
            "colour": png(bytes(3 * WIDTH * HEIGHT), channels=3, extra=chunk(b"tRNS", bytes(6))),
        }
        for name, data in broken.items():
            with self.subTest(name):
                result, files, _ = self.convert(good=good, bad=data)
                self.assertEqual(1, result.returncode, result.stderr)
                self.assertIn("::error::'bad.png' cannot become a WebP", result.stdout)
                self.assertIn("bad.png", files)


if __name__ == "__main__":
    unittest.main()
