# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Phone-size previews of the header art in light and dark (412 dp wide at 2x)."""
import os
import sys
from PIL import Image, ImageDraw, ImageFont
from art import VW, VH
from out import scene_svg_body, render_png
import scenes

DPR = 2
PHONE_W = 412
STATUS = 36
TOPBAR = 64
ART_EXTRA = 112
HEADER_H = STATUS + TOPBAR + ART_EXTRA
FONT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../android/app/src/main/res/font/roboto_flex.ttf')
SURF = {'light': (0xF7, 0xFA, 0xF9), 'dark': (0x0E, 0x14, 0x13)}
ON = {'light': (0x17, 0x1D, 0x1C), 'dark': (0xDE, 0xE4, 0xE2)}
ONV = {'light': (0x3F, 0x49, 0x47), 'dark': (0xBE, 0xC9, 0xC5)}
TONAL = {'light': (0xCC, 0xE8, 0xE2), 'dark': (0x33, 0x4B, 0x47)}
TILE = {'light': (0xEB, 0xF0, 0xEF), 'dark': (0x21, 0x2B, 0x2A)}


def font(sz, w=400):
    f = ImageFont.truetype(FONT, sz * DPR)
    try:
        f.set_variation_by_axes([100, 0, 100, w] if False else [w])
    except Exception:
        pass
    return f


def header_png(sc, theme, width_dp=PHONE_W, height_dp=HEADER_H):
    s = height_dp / VH
    vis_w = width_dp / s
    x0 = (VW - vis_w) / 2 if sc.anchor == 'center' else VW - vis_w
    svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="%.2f 0 %.2f %d" width="%d" height="%d" preserveAspectRatio="none">%s</svg>'
           % (x0, vis_w, VH, width_dp * DPR, height_dp * DPR, scene_svg_body(sc, theme)))
    return render_png(svg, width_dp * DPR, height_dp * DPR)


def phone(sc, theme, title='Wakesurfing', sub='Sun 2 Mar 2031, 18:25 · Lagoon Bay', h_dp=420):
    W, H = PHONE_W * DPR, h_dp * DPR
    img = Image.new('RGBA', (W, H), SURF[theme] + (255,))
    art = header_png(sc, theme)
    # bottom 28 dp corners
    mask = Image.new('L', art.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, -100, art.size[0] - 1, art.size[1] - 1], radius=28 * DPR, fill=255)
    img.paste(art, (0, 0), mask)
    d = ImageDraw.Draw(img)
    # status bar
    icon = (0x17, 0x1D, 0x1C) if theme == 'light' else (0xF0, 0xF0, 0xF0)
    d.text((24 * DPR, 9 * DPR), '17:42', fill=icon, font=font(14, 500))
    for i in range(3):
        d.rounded_rectangle([(PHONE_W - 70 + i * 18) * DPR, 12 * DPR, (PHONE_W - 58 + i * 18) * DPR, 24 * DPR], radius=3 * DPR, fill=icon)
    # top bar buttons (filled tonal 40 dp)
    cy = STATUS + 32
    for cx in (4 + 4 + 20, PHONE_W - 4 - 20 - 44, PHONE_W - 4 - 20):
        d.ellipse([(cx - 20) * DPR, (cy - 20) * DPR, (cx + 20) * DPR, (cy + 20) * DPR], fill=TONAL[theme])
        d.line([(cx - 7) * DPR, cy * DPR, (cx + 7) * DPR, cy * DPR], fill=ON[theme], width=2 * DPR)
    # beta badge
    bx = PHONE_W - 4 - 44 - 44 - 48
    d.rounded_rectangle([bx * DPR, (cy - 9) * DPR, (bx + 36) * DPR, (cy + 9) * DPR], radius=9 * DPR, fill=(0x00, 0x6B, 0x5F) if theme == 'light' else (0x53, 0xDB, 0xC9))
    d.text(((bx + 6) * DPR, (cy - 7) * DPR), 'BETA', fill=(255, 255, 255) if theme == 'light' else (0, 0x37, 0x31), font=font(11, 600))
    # content
    y = HEADER_H + 16
    gx = 16
    d.rounded_rectangle([gx * DPR, y * DPR, (gx + 48) * DPR, (y + 48) * DPR], radius=16 * DPR,
                        fill=(0xD6, 0xEC, 0xE5) if theme == 'light' else (0x1B, 0x3A, 0x33))
    d.text(((gx + 60) * DPR, (y + 2) * DPR), title, fill=ON[theme], font=font(22))
    d.text(((gx + 60) * DPR, (y + 30) * DPR), sub, fill=ONV[theme], font=font(14))
    y += 72
    for i in range(3):
        x = 16 + i * 128
        d.rounded_rectangle([x * DPR, y * DPR, (x + 120) * DPR, (y + 72) * DPR], radius=8 * DPR, fill=TILE[theme])
    return img


def sheet(names, out):
    tiles = []
    for n in names:
        sc = scenes.SCENES[n]()
        row = [phone(sc, t) for t in ('light', 'dark')]
        tiles.append(row)
    W = tiles[0][0].size[0]
    H = tiles[0][0].size[1]
    gap = 24
    img = Image.new('RGBA', (2 * W + 3 * gap, len(tiles) * (H + gap) + gap), (128, 128, 128, 255))
    for r, row in enumerate(tiles):
        for c, t in enumerate(row):
            img.paste(t, (gap + c * (W + gap), gap + r * (H + gap)))
    img.save(out)
    return img


if __name__ == '__main__':
    names = sys.argv[2:] or list(scenes.SCENES)
    sheet(names, sys.argv[1])
