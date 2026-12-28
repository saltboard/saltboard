#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Tests of update.py, without Pillow: the request for the render and which rendered file becomes which image."""
import json
import unittest

import update

CONFIG = {
    "inputs": {"languages": "en", "system": "theme=light,dark"},
    "sets": {"today": {"screen": "today"}, "share-image": {"screen": "share-image", "system": "theme=light"}},
}
TODAY = "set1_today_typical-day_loaded_en_fs100_411x891_{}.webp"
SHARE = "set2_share-image_typical-day_loaded_en_fs100_1080x1920_light_at-run-sunset-story-map.webp"


class UpdateTest(unittest.TestCase):
    def test_the_request_has_the_shared_inputs_and_every_set_in_order(self):
        body = update.request(CONFIG, "12")
        self.assertEqual("main", body["ref"])
        self.assertEqual("12", body["inputs"]["number"])
        self.assertEqual("en", body["inputs"]["languages"])
        self.assertEqual(list(CONFIG["sets"].values()), json.loads(body["inputs"]["sets"]))

    def test_a_set_of_one_theme_has_one_image_without_the_theme(self):
        files = [TODAY.format("dark"), TODAY.format("light"), SHARE]
        self.assertEqual(
            {"today-dark.webp": files[0], "today-light.webp": files[1], "share-image.webp": SHARE},
            update.plan(CONFIG, files),
        )

    def test_a_missing_set_an_unknown_file_and_two_images_of_a_theme_are_refused(self):
        light = TODAY.format("light")
        for files, message in (
            ([light], "no image for share-image"),
            ([light, SHARE, "set3_me_typical-day_loaded_en_fs100_411x891_light.webp"], "set3"),
            ([light, SHARE, "today.webp"], "today.webp"),
            ([light, light.replace(".webp", "_at-end.webp"), SHARE], "more than one image"),
        ):
            with self.subTest(message), self.assertRaisesRegex(ValueError, message):
                update.plan(CONFIG, files)

    def test_sets_json_fits_one_run(self):
        config = json.loads((update.HERE / "sets.json").read_text(encoding="utf-8"))
        self.assertLessEqual(len(config["sets"]), 9)
        for name, inputs in config["sets"].items():
            self.assertRegex(name, r"^[a-z-]+$")
            self.assertTrue(all(isinstance(value, str) for value in inputs.values()), name)


if __name__ == "__main__":
    unittest.main()
