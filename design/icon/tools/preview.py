# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Preview sheets for the app icon, and the WCAG contrast of every art colour against the background.

The sheets show the icon at 48/96/192 px in the circle, squircle and rounded-square launcher masks on a dark and a
light wallpaper, themed (monochrome) icons in two wallpaper tints, and a 48 px home-screen row.

Usage: python3 preview.py [svg dir, default ../src] [out dir, default ../previews]
Writes preview_dark.png, preview_light.png, icon_512_{circle,squircle,rounded}.png, themed_512.png.
Needs the Inter font (/usr/share/fonts/opentype/inter) for the labels.
"""
import io
import math
import os
import sys

import cairosvg
from PIL import Image, ImageDraw, ImageFilter, ImageFont

import icon as art

HERE = os.path.dirname(os.path.abspath(__file__))
SS = 3   # supersampling of the masks and layers
SHAPES = ('circle', 'squircle', 'rounded')
SIZES = (48, 96, 192)
# Themed-icon tints, as Android 13+ picks them from the wallpaper: light mode = pale container + dark art,
# dark mode = dark container + pale art. Two hues each so the sheet shows the tint really follows the wallpaper.
THEMED = {'light': [('#D6E8F2', '#0F3A52'), ('#F3DFD2', '#5A2E12')],
          'dark': [('#13303F', '#BFE3F2'), ('#33263A', '#EBD4F2')]}


def font(s, bold=True):
    return ImageFont.truetype('/usr/share/fonts/opentype/inter/Inter-%s.otf' % ('Bold' if bold else 'Medium'), s)


def wallpaper(w, h, dark):
    """Soft blurred gradient wallpaper, like a phone home screen."""
    im = Image.new('RGB', (w, h), '#0E1220' if dark else '#EEF1F6')
    d = ImageDraw.Draw(im)
    blobs = ([((0.15, 0.2), 0.45, '#2B2F6B'), ((0.85, 0.15), 0.4, '#3A1F4F'), ((0.6, 0.85), 0.5, '#123C4A'),
              ((0.05, 0.9), 0.35, '#2A1838')] if dark else
             [((0.15, 0.2), 0.45, '#CFDDF7'), ((0.85, 0.15), 0.4, '#F6D9E4'), ((0.6, 0.85), 0.5, '#D3EEE9'),
              ((0.05, 0.9), 0.35, '#F3E7CF')])
    for (x, y), r, c in blobs:
        R = r * max(w, h)
        d.ellipse([x * w - R, y * h - R, x * w + R, y * h + R], fill=c)
    return im.filter(ImageFilter.GaussianBlur(max(w, h) * 0.12))


def put(sheet, im, x, y):
    sheet.paste(im, (int(x), int(y)), im)


def layer(path, px):
    """One 108 dp layer rendered so that its central 72 dp (the visible part of an adaptive icon) is px wide."""
    full = int(round(px * 108 / 72))
    data = cairosvg.svg2png(url=path, output_width=full * SS, output_height=full * SS)
    im = Image.open(io.BytesIO(data)).convert('RGBA').resize((full, full), Image.LANCZOS)
    o = (full - px) // 2
    return im.crop((o, o, o + px, o + px))


def mask(shape, px):
    s = px * SS
    m = Image.new('L', (s, s), 0)
    d = ImageDraw.Draw(m)
    if shape == 'circle':
        d.ellipse([0, 0, s - 1, s - 1], fill=255)
    elif shape == 'rounded':
        d.rounded_rectangle([0, 0, s - 1, s - 1], radius=s * 0.22, fill=255)
    else:
        n = 4.2
        pts = []
        for i in range(720):
            t = 2 * math.pi * i / 720
            c, si = math.cos(t), math.sin(t)
            pts.append((s / 2 + s / 2 * abs(c) ** (2 / n) * (1 if c >= 0 else -1),
                        s / 2 + s / 2 * abs(si) ** (2 / n) * (1 if si >= 0 else -1)))
        d.polygon(pts, fill=255)
    return m.resize((px, px), Image.LANCZOS)


def icon(src, px, shape='squircle', tint=None):
    if tint:
        bgc, fgc = tint
        a = layer(f'{src}/monochrome.svg', px).split()[3]
        img = Image.composite(Image.new('RGBA', (px, px), fgc), Image.new('RGBA', (px, px), bgc), a)
    else:
        img = layer(f'{src}/background.svg', px)
        img.alpha_composite(layer(f'{src}/foreground.svg', px))
    out = Image.new('RGBA', (px, px), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask(shape, px))
    return out


def sheet(src, out, dark):
    W, H = 1330, 790
    S = wallpaper(W, H, dark).convert('RGBA')
    d = ImageDraw.Draw(S)
    tc, sub = ('#F2F4F8', '#AEB6C4') if dark else ('#1B1F27', '#566070')
    mode = 'dark' if dark else 'light'
    d.text((40, 28), 'Saltboard icon, %s wallpaper' % mode, fill=tc, font=font(30))
    y = 90
    d.text((40, y), 'Launcher masks at 48 / 96 / 192 px', fill=sub, font=font(20, False))
    y += 36
    x = 40
    for shape in SHAPES:
        x0 = x
        for px in SIZES:
            put(S, icon(src, px, shape), x, y + (192 - px))
            if px == 48:
                d.text((x + 24, y + 200), 'Saltboard', fill=tc, font=font(12, False), anchor='mt')
            x += px + 22
        d.text((x0, y + 222), shape, fill=sub, font=font(16, False))
        x += 30
    y += 270
    d.text((40, y), 'Themed icons (Android 13+, monochrome layer tinted from the wallpaper)', fill=sub,
           font=font(20, False))
    y += 36
    x = 40
    for tint in THEMED[mode]:
        for shape in SHAPES:
            put(S, icon(src, 96, shape, tint), x, y)
            put(S, icon(src, 48, shape, tint), x + 24, y + 112)
            x += 118
        x += 20
    y += 210
    d.text((40, y), 'Home screen @ 48 px', fill=sub, font=font(20, False))
    y += 36
    for j, tint in enumerate([None, THEMED[mode][0], THEMED[mode][1]]):
        for k, shape in enumerate(SHAPES):
            xx = 40 + j * 360 + k * 100
            put(S, icon(src, 48, shape, tint), xx + 26, y)
            d.text((xx + 50, y + 56), 'Saltboard', fill=tc, font=font(12, False), anchor='mt')
    S.convert('RGB').save(out)


def lum(h):
    r, g, b = (int(h[i:i + 2], 16) / 255 for i in (1, 3, 5))

    def f(v):
        return v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4

    return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)


def contrast(a, b):
    la, lb = sorted((lum(a), lum(b)), reverse=True)
    return (la + 0.05) / (lb + 0.05)


if __name__ == '__main__':
    src = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, '..', 'src')
    out = sys.argv[2] if len(sys.argv) > 2 else os.path.join(HERE, '..', 'previews')
    os.makedirs(out, exist_ok=True)
    for k, v in art.PALETTE.items():
        if k != 'BG':
            print('%-10s %s  %.2f:1 vs BG' % (k, v, contrast(v, art.BG)))
    print('LIP vs WAVE %.2f:1, TUBE vs WAVE %.2f:1, AMBER vs CORAL %.2f:1' % (
        contrast(art.LIP, art.WAVE), contrast(art.TUBE, art.WAVE), contrast(art.AMBER, art.CORAL)))
    sheet(src, f'{out}/preview_dark.png', True)
    sheet(src, f'{out}/preview_light.png', False)
    for shape in SHAPES:
        icon(src, 512, shape).save(f'{out}/icon_512_{shape}.png')
    T = Image.new('RGBA', (1024, 512), (0, 0, 0, 0))
    put(T, icon(src, 512, 'circle', THEMED['light'][0]), 0, 0)
    put(T, icon(src, 512, 'circle', THEMED['dark'][0]), 512, 0)
    T.save(f'{out}/themed_512.png')
