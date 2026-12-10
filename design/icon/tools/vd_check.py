# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Render the shipped VectorDrawables back to PNG (background + foreground composited, monochrome beside it) to check
the conversion.

Usage: python3 vd_check.py <res/drawable dir> <out.png>
"""
import io
import re
import sys

import cairosvg
from PIL import Image


def vd2svg(path):
    with open(path) as f:
        s = f.read()
    out = []
    for blk in s.split('<path')[1:]:
        a = dict(re.findall(r'android:(\w+)="([^"]*)"', blk.split('/>')[0]))
        out.append(f'<path d="{a["pathData"]}" fill="#{a["fillColor"][3:]}"/>')
    return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">' + ''.join(out) + '</svg>'


def png(path, px=512):
    data = cairosvg.svg2png(bytestring=vd2svg(path).encode(), output_width=px, output_height=px)
    return Image.open(io.BytesIO(data)).convert('RGBA')


if __name__ == '__main__':
    res, dst = sys.argv[1], sys.argv[2]
    im = png(f'{res}/ic_launcher_background.xml')
    im.alpha_composite(png(f'{res}/ic_launcher_foreground.xml'))
    mono = png(f'{res}/ic_launcher_monochrome.xml')
    sheet = Image.new('RGBA', (1024, 512), '#222')
    sheet.paste(im, (0, 0))
    sheet.paste(mono, (512, 0), mono)
    sheet.save(dst)
