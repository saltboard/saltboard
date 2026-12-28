# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Contact sheets of the places that a person can choose (places.py): every sport that has any, in each of its places and seasons, under each
light (previews/places-*).

    python3 preview_places.py previews
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont

import families
import land
import places
from art import THEMES
from gen_local_kt import local_water
from out import render_png, save_sheet, scene_svg_body

HERE = os.path.dirname(os.path.abspath(__file__))
FONT = os.path.join(HERE, '../../android/app/src/main/res/font/roboto_flex.ttf')
WIDE, CW, CH, PAD, LAB = 300, 400, 288, 10, 34


def scene(sport, place):
    if sport in land.LAND:
        return land.LAND[sport](place)
    return families.FAMILY[sport][1](place) if sport in families.FAMILY else local_water(sport, place)


def sheet(theme):
    columns = list(places.NAME)
    img = Image.new('RGB', (PAD + len(columns) * (CW + PAD), PAD + len(places.SPORTS) * (LAB + CH + PAD)), (0xF7, 0xFA, 0xF9))
    d, font = ImageDraw.Draw(img), ImageFont.truetype(FONT, 24)
    for row, sport in enumerate(places.SPORTS):
        for place in places.places_of(sport):
            x, y = PAD + columns.index(place) * (CW + PAD), PAD + row * (LAB + CH + PAD)
            d.text((x, y), '%s, %s' % (sport, place), fill='#171D1C', font=font)
            svg = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="%s 0 %s 216" width="%d" height="%d">%s</svg>' % (
                300 - WIDE / 2, WIDE, CW, CH, scene_svg_body(scene(sport, place), theme))
            img.paste(render_png(svg, CW, CH).convert('RGB'), (x, y + LAB))
    return img


if __name__ == '__main__':
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, 'previews')
    os.makedirs(out, exist_ok=True)
    for name in THEMES:
        save_sheet(sheet(name), os.path.join(out, 'places-%s' % name))
