# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Contact sheet of every sport's tropical scene with its figure (previews/sports-{light,day,dark}.png): the share-image
crop (420 of 600 units), to check the figure rules (README.md).

    python3 preview_sports.py previews
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont

import scenes
from art import THEMES
from out import render_png, scene_svg_body

HERE = os.path.dirname(os.path.abspath(__file__))
FONT = os.path.join(HERE, '../../android/app/src/main/res/font/roboto_flex.ttf')
CW, CH, PAD, LAB, COLS, DPR = 420, 151, 12, 22, 4, 2


def sheet(theme):
    keys = list(scenes.SCENES)
    rows = (len(keys) + COLS - 1) // COLS
    W, H = PAD + COLS * (CW + PAD), PAD + rows * (LAB + CH + PAD)
    bg = (0xF7, 0xFA, 0xF9) if theme != 'dark' else (0x0E, 0x15, 0x14)
    fg = '#171D1C' if theme != 'dark' else '#DEE4E2'
    img = Image.new('RGB', (W * DPR, H * DPR), bg)
    d = ImageDraw.Draw(img)
    font = ImageFont.truetype(FONT, 13 * DPR)
    for i, key in enumerate(keys):
        x = PAD + (i % COLS) * (CW + PAD)
        y = PAD + (i // COLS) * (LAB + CH + PAD)
        d.text((x * DPR, y * DPR), key, fill=fg, font=font)
        svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="%s 0 %s 216" width="%d" height="%d" '
               'preserveAspectRatio="none">%s</svg>' % ((600 - CW) / 2, CW, CW * DPR, CH * DPR,
                                                         scene_svg_body(scenes.SCENES[key](), theme)))
        img.paste(render_png(svg, CW * DPR, CH * DPR).convert('RGB'), (x * DPR, (y + LAB) * DPR))
    return img


def main(out):
    os.makedirs(out, exist_ok=True)
    for theme in THEMES:
        path = os.path.join(out, 'sports-%s.png' % theme)
        sheet(theme).save(path, optimize=True)
        print('wrote', path)


if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, 'previews'))
