# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Preview sheets of the local scenes (docs/ux-art.md §7): one row per land sport, one column per setting
(tropical first), in light and dark; and the water sports in their water palettes.

    python3 preview_settings.py OUT_DIR
"""
import os
import sys

from PIL import Image, ImageDraw

import land
import scenes
import settings
from art import VH, VW
from out import render_png, scene_svg_body
from gen_local_kt import local_water

CROP = 420  # the share image shows 420 of the 600 viewport units
SCALE = 1.2


def tile(sc, theme):
    x0 = (VW - CROP) / 2
    w, h = int(CROP * SCALE), int(VH * SCALE)
    svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="%s 0 %s %s" width="%d" height="%d">%s</svg>'
           % (x0, CROP, VH, w, h, scene_svg_body(sc, theme)))
    return render_png(svg, w, h)


def sheet(rows, theme, path):
    tiles = [[tile(sc, theme) for sc in row] for row in rows]
    tw, th = tiles[0][0].size
    gap = 10
    cols = max(len(r) for r in tiles)
    img = Image.new('RGBA', (cols * (tw + gap) + gap, len(tiles) * (th + gap) + gap), (90, 90, 90, 255))
    for r, row in enumerate(tiles):
        for c, t in enumerate(row):
            img.paste(t, (gap + c * (tw + gap), gap + r * (th + gap)))
    img.convert('RGB').quantize(colors=256, dither=Image.Dither.NONE).save(path, optimize=True)
    print('wrote', path)


if __name__ == '__main__':
    out = sys.argv[1] if len(sys.argv) > 1 else '/tmp/local-scenes'
    os.makedirs(out, exist_ok=True)
    on_land = [[scenes.SCENES[m]()] + [land.LAND[m](k) for k in settings.SETTINGS] for m in land.LAND]
    water = [[scenes.SCENES[m]()] + [local_water(m, k) for k in settings.SETTINGS] for m in settings.WATER_MOTIFS]
    for theme in ('light', 'dark'):
        sheet(on_land, theme, os.path.join(out, 'local-scenes-land-%s.png' % theme))
        sheet(water, theme, os.path.join(out, 'local-scenes-water-%s.png' % theme))
