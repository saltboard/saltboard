# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Contact sheets of the family scenes (families.py): one row per sport, one column per distinct scene setting (the
tropical one is Surf mode), the share-image crop (420 of 600 units), light and dark (previews/family-<name>-*.png).

    python3 preview_families.py previews [family]
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont

import families
from family_scene import APP_SETTINGS
from out import path_d, render_png, scene_svg_body

HERE = os.path.dirname(os.path.abspath(__file__))
FONT = os.path.join(HERE, '../../android/app/src/main/res/font/roboto_flex.ttf')
CW, CH, PAD, LAB, DPR = 420, 151, 12, 22, 2
LABEL = {'tropical': 'tropical (Surf mode)'}


def distinct(key):
    """The settings whose scene differs, with the scene (the first of each identical group)."""
    _, fn = families.FAMILY[key]
    seen, out = set(), []
    for k in APP_SETTINGS:
        sc = fn(k)
        sig = tuple(path_d(g) + repr(p) for g, p in sc.layers)
        if sig in seen:
            continue
        seen.add(sig)
        out.append((k, sc))
    return out


def sheet(fam, theme, show_box=False):
    keys = [k for k, (f, _) in families.FAMILY.items() if f == fam]
    rows = [(k, distinct(k)) for k in keys]
    cols = max(len(r) for _, r in rows)
    W, H = PAD + cols * (CW + PAD), PAD + len(rows) * (LAB + CH + PAD)
    bg = (0xF7, 0xFA, 0xF9) if theme == 'light' else (0x0E, 0x15, 0x14)
    fg = '#171D1C' if theme == 'light' else '#DEE4E2'
    img = Image.new('RGB', (W * DPR, H * DPR), bg)
    d = ImageDraw.Draw(img)
    font = ImageFont.truetype(FONT, 13 * DPR)
    for r, (key, scs) in enumerate(rows):
        for c, (k, sc) in enumerate(scs):
            x = PAD + c * (CW + PAD)
            y = PAD + r * (LAB + CH + PAD)
            label = LABEL.get(k, k) if fam == 'winter' else k
            d.text((x * DPR, y * DPR), '%s - %s' % (key, label), fill=fg, font=font)
            body = scene_svg_body(sc, theme)
            if show_box:
                b = sc.reach()
                body += '<rect x="%s" y="%s" width="%s" height="%s" fill="none" stroke="red" stroke-width="0.6"/>' % (
                    b[0], b[1], b[2] - b[0], b[3] - b[1])
            svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="%s 0 %s 216" width="%d" height="%d" '
                   'preserveAspectRatio="none">%s</svg>' % ((600 - CW) / 2, CW, CW * DPR, CH * DPR, body))
            img.paste(render_png(svg, CW * DPR, CH * DPR).convert('RGB'), (x * DPR, (y + LAB) * DPR))
    return img


def main(out, only=None, show_box=False):
    os.makedirs(out, exist_ok=True)
    fams = sorted({f for f, _ in families.FAMILY.values()})
    for fam in fams:
        if only and fam != only:
            continue
        for theme in ('light', 'dark'):
            path = os.path.join(out, 'family-%s-%s.png' % (fam, theme))
            sheet(fam, theme, show_box).save(path, optimize=True)
            print('wrote', path)


if __name__ == '__main__':
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    main(args[0] if args else os.path.join(HERE, 'previews'), args[1] if len(args) > 1 else None,
         '--box' in sys.argv)
