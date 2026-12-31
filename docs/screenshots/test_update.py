#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Tests of update.py: the settings of the render, which rendered file becomes which image, what a file has to be and
when two images differ. Installs the Pillow of requirements.txt (from PyPI) into a temporary folder."""
import datetime
import io
import json
import pathlib
import struct
import subprocess
import sys
import tempfile
import unittest

import update

CONFIG = {
    "inputs": {"languages": "en", "system": "theme=light,dark"},
    "sets": {"today": {"screen": "today"}, "share-image": {"screen": "share-image", "system": "theme=light"}},
}
TODAY = "set1_today_typical-day_loaded_en_fs100_411x891_{}.webp"
SHARE = "set2_share-image_typical-day_loaded_en_fs100_1080x1920_light_at-run-time-of-day-story-map.webp"
ROOT = update.HERE.parent.parent


def install_pillow() -> None:
    """Makes the pinned Pillow the one that `update` imports, for the tests of this module and of test_publish.py."""
    folder = tempfile.TemporaryDirectory()
    unittest.addModuleCleanup(folder.cleanup)
    subprocess.run([sys.executable, "-I", "-m", "pip", "install", "--quiet", "--isolated", "--require-hashes",
                    "--only-binary", ":all:", "--no-deps", "--target", folder.name, "-r",
                    str(update.HERE / "requirements.txt")], check=True)
    sys.path.insert(0, folder.name)
    unittest.addModuleCleanup(sys.path.remove, folder.name)


setUpModule = install_pillow


def picture(size=(1233, 2673), stroke=False):
    """A flat screen with a card and some strokes like text; `stroke` adds one more."""
    from PIL import Image, ImageDraw

    image = Image.new("RGB", size, (240, 243, 241))
    draw = ImageDraw.Draw(image)
    draw.rectangle((60, 300, 1100, 900), fill=(249, 211, 148))
    for x in range(100, 500 + 40 * stroke, 40):
        draw.rectangle((x, 400, x + 5, 424), fill=(60, 40, 0))
    return image


def webp(image, **options) -> bytes:
    out = io.BytesIO()
    image.save(out, "WEBP", **options)
    return out.getvalue()


def rendered(**options) -> bytes:
    return webp(picture(**options), lossless=True)


class UpdateTest(unittest.TestCase):
    def test_the_settings_have_the_shared_inputs_and_every_set_in_order(self):
        settings = update.settings(CONFIG, datetime.date(2026, 12, 29))
        self.assertEqual("en", settings["languages"])
        self.assertEqual("theme=light,dark date=2026-12-29", settings["system"])
        self.assertEqual([{"screen": "today"}, {"screen": "share-image", "system": "theme=light date=2026-12-29"}],
                         json.loads(settings["sets"]))

    def test_every_image_of_sets_json_shows_the_day(self):
        settings = update.settings(update.read_config(), datetime.date(2026, 12, 29))
        for inputs in json.loads(settings["sets"]):
            with self.subTest(inputs["screen"]):
                self.assertEqual(1, {**settings, **inputs}["system"].split().count("date=2026-12-29"))

    def test_every_run_of_a_month_shows_the_third_last_day_of_the_month_before(self):
        for year, month, shown in (
            (2027, 1, "2026-12-29"), (2027, 3, "2027-02-26"), (2028, 3, "2028-02-27"), (2027, 5, "2027-04-28"),
            (2027, 7, "2027-06-28"), (2027, 8, "2027-07-29"), (2027, 12, "2027-11-28"),
        ):
            run = datetime.date(year, month, 1)
            while run.month == month:
                with self.subTest(run=str(run)):
                    self.assertEqual(shown, str(update.shown_day(run)))
                run += datetime.timedelta(days=1)

    def test_the_script_prints_the_day_and_the_settings_of_a_day(self):
        def printed(*arguments: str) -> str:
            return subprocess.run([sys.executable, "-I", str(update.HERE / "update.py"), *arguments], check=True,
                                  stdout=subprocess.PIPE, text=True).stdout

        before = datetime.datetime.now(datetime.UTC).date()
        day = datetime.date.fromisoformat(printed("day").strip())
        after = datetime.datetime.now(datetime.UTC).date()
        self.assertIn(day, (update.shown_day(before), update.shown_day(after)))
        self.assertEqual(update.settings(update.read_config(), day), json.loads(printed("settings", str(day))))

    def test_today_trends_and_activities_show_the_same_account(self):
        sets = json.loads((update.HERE / "sets.json").read_text(encoding="utf-8"))["sets"]
        self.assertEqual({"every-sport"}, {sets[name].get("data_set") for name in ("today", "trends", "activities")})

    def test_a_set_of_one_theme_has_one_image_without_the_theme(self):
        files = [TODAY.format("dark"), TODAY.format("light"), SHARE]
        self.assertEqual(
            {"today-dark.webp": files[0], "today-light.webp": files[1], "share-image.webp": SHARE},
            update.plan(CONFIG, files),
        )

    def test_names_that_are_not_exactly_the_images_of_the_sets_are_refused(self):
        light, dark = TODAY.format("light"), TODAY.format("dark")
        for files, message in (
            ([light, dark], "no image for share-image.webp"),
            ([light, SHARE], "no image for today-dark.webp"),
            ([light, dark, SHARE, light.replace("set1", "set3")], "set3"),
            ([light, dark, SHARE, SHARE.replace("_light", "_dark")], "_dark"),
            ([light, dark, SHARE, "today.webp"], "today.webp"),
            ([light, dark, SHARE, "../" + light], "not an image"),
            ([light, dark, SHARE, light + "\n::error::"], r"\\n::error::"),
            ([light, dark, SHARE, light.replace(".webp", "_at-end.webp")], "more than one image"),
        ):
            with self.subTest(message), self.assertRaisesRegex(ValueError, message):
                update.plan(CONFIG, files)

    def test_sets_json_fits_one_run_and_names_the_images_of_this_folder(self):
        config = update.read_config()
        self.assertLessEqual(len(config["sets"]), 9)
        self.assertEqual("en", config["inputs"]["languages"])
        for name, inputs in config["sets"].items():
            self.assertRegex(name, r"^[a-z-]+$")
            self.assertTrue(all(isinstance(value, str) for value in inputs.values()), name)
        committed = {path.name for path in update.HERE.glob("*.webp")}
        self.assertLessEqual(committed, set(update.images(config).values()), "an image without a set: delete it")
        for name in committed:
            update.check_image((update.HERE / name).read_bytes())

    def test_pillow_is_the_encoder_of_the_render(self):
        render = (ROOT / ".github/workflows/qa-render.yml").read_text(encoding="utf-8")
        pins = [line.strip() for line in (update.HERE / "requirements.txt").read_text(encoding="utf-8").splitlines()
                if line and not line.startswith("#")]
        self.assertEqual(3, len(pins))
        self.assertIn(pins, [[line.strip() for line in render.splitlines()[at:at + 3]]
                             for at in range(len(render.splitlines()))])

    def test_a_rendered_image_becomes_a_small_one_and_the_same_one_every_time(self):
        image = update.convert(rendered())
        self.assertEqual((720, 1561), update.webp_size(image, b"VP8 "))
        self.assertEqual(image, update.convert(rendered()))

    def test_metadata_never_reaches_the_repository(self):
        with self.assertRaisesRegex(ValueError, "not a WebP with one VP8L image"):
            update.convert(webp(picture(), lossless=True, exif=b"Exif\0\0secret"))

    def test_hostile_files_are_refused(self):
        good = rendered()
        huge = bytearray(good)
        huge[21:25] = struct.pack("<I", 0x3FFF | 0x3FFF << 14)
        animated = io.BytesIO()
        picture().save(animated, "WEBP", save_all=True, lossless=True, append_images=[picture(stroke=True)])
        for what, data in {
            "empty": b"", "text": b"<svg onload=alert(1)>" * 9, "lossy": webp(picture()), "cut": good[:len(good) // 2],
            "appended": good + b"PK\3\4", "broken pixels": good[:40] + bytes(len(good) - 40),
            "huge": bytes(huge), "animated": animated.getvalue(),
            "small": rendered(size=(300, 600)), "wide": rendered(size=(2673, 1233)),
        }.items():
            with self.subTest(what), self.assertRaises(ValueError):
                update.convert(data)

    def test_only_an_image_as_convert_writes_it_passes_the_last_check(self):
        good = update.convert(rendered())
        update.check_image(good)
        for what, data in {
            "lossless": rendered(), "appended": good + b"\0\0", "too large": good + bytes(update.MAX_BYTES),
            "other width": webp(picture(size=(721, 1500))), "too high": webp(picture(size=(720, 2500))),
            "metadata": webp(picture(size=(720, 1561)), exif=b"Exif\0\0secret"), "png": b"\x89PNG\r\n\x1a\n" + bytes(40),
        }.items():
            with self.subTest(what), self.assertRaises(ValueError):
                update.check_image(data)

    def test_another_encoding_is_no_visible_change_and_a_stroke_is_one(self):
        small, stroke = (picture(stroke=value).resize((720, 1561)) for value in (False, True))
        old = webp(small, quality=85, method=6)
        self.assertFalse(update.visible_change(old, webp(small, quality=80, method=3)))
        self.assertTrue(update.visible_change(old, webp(stroke, quality=85, method=6)))
        self.assertTrue(update.visible_change(old, webp(small.resize((720, 1560)))))

    def test_a_slightly_different_colour_of_a_whole_screen_is_a_visible_change(self):
        for path in update.HERE.glob("*.webp"):
            with self.subTest(path.name):
                darker = update._decode(path.read_bytes()).point(lambda value: max(0, value - 12))
                self.assertTrue(update.visible_change(path.read_bytes(), webp(darker, quality=85, method=6)))

    def test_encoding_the_images_of_this_folder_again_is_no_visible_change(self):
        from PIL import Image

        for path in update.HERE.glob("*.webp"):
            with self.subTest(path.name), Image.open(path) as image:
                self.assertFalse(update.visible_change(path.read_bytes(), webp(image.convert("RGB"), quality=80, method=6)))


if __name__ == "__main__":
    unittest.main()
