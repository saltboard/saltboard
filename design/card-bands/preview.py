# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Contact sheets of the sport bands on an activity stats card mock (previews/), light and dark, at three phone
widths, next to the default wave and a plain card for comparison.

    python3 preview.py            # writes previews/*.png

The mock follows the app: card = screen width - 32 dp, 8 dp padding, a 3-column stat grid, then the decoration's
own inset (paint.py mirrors the app's rules). Text is mock data.
"""
import io
import os
import sys

import cairosvg
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, '../sport-art'))

import bands  # noqa: E402
import paint  # noqa: E402
from out import path_d  # noqa: E402

DPR = 2
FONT = os.path.join(HERE, '../../android/app/src/main/res/font/roboto_flex.ttf')
OUT = os.path.join(HERE, 'previews')
SCREENS = [360, 412, 600]
GUTTER = 16
RADIUS = 16  # MaterialTheme.shapes.large
PAD = 8
TILE_H = 58
ROW_GAP = 4

STATS = [('1:12:40', '', 'Duration'), ('18.4', 'km', 'Distance'), ('24.1', 'km/h', 'Max speed'),
         ('132', 'bpm', 'Avg heart rate'), ('611', 'kcal', 'Calories'), ('3.1', '', 'Aerobic TE')]

# What each row of the sheet shows: (label, kind of decoration, band key or None)
ROWS = [
    ('Wakesurfing: SportBand(Wakesurf)', 'band', 'wakesurf'),
    ('Wakeboarding: SportBand(Wakeboard)', 'band', 'wakeboard'),
    ('Kitesurfing: SportBand(Kite)', 'band', 'kite'),
    ('Surfing: SportBand(Surf)', 'band', 'surf'),
    ('Windsurf, wingfoil, SUP, waterski: Wave (default)', 'wave', None),
    ('Run, ride, walk, gym, swims: None (plain card)', 'none', None),
]


def font(size, weight=400):
    f = ImageFont.truetype(FONT, int(size * DPR))
    try:
        f.set_variation_by_axes([weight])
    except Exception:
        try:
            f.set_variation_by_name('Regular')
        except Exception:
            pass
    return f


def hexc(c):
    return '#%02X%02X%02X' % c


def wave_inset(width):
    band = min(max(width * 0.06, 20), 26)
    crest = min(l[0] - l[1] * (1 + paint.HARMONIC) for l in paint.WAVE_LAYERS)
    return band, max(band * (1 - crest) + paint.CLEARANCE - PAD, 0)


def band_geometry(b, width):
    """(art height, water height, art left, scale, inset) as the app computes them."""
    art = paint.band_height(width)
    s = art / bands.H
    vw = b.width * s
    g0, g1 = b.group[0] * s, b.group[2] * s
    left = width / 2 - (g0 + g1) / 2
    left = min(max(left, paint.SIDE - g0), width - paint.SIDE - g1)
    top = b.top() / bands.H
    inset = max(art * (1 - top) + paint.CLEARANCE - PAD, 0)
    return art, art * paint.WATER_FRACTION, left, s, inset


def wave_svg(width, h, band, cols, dx_px=0):
    out = []
    keys = ['Back', 'Middle', 'Front']
    top = h - band
    for i, layer in enumerate(paint.WAVE_LAYERS):
        pts = []
        x = -2.0
        while x <= width + 2:
            pts.append((x, top + paint.wave_y(layer, x, width) * band))
            x += 1.0
        d = 'M' + 'L'.join('%.2f,%.2f' % p for p in pts)
        out.append('<path d="%sL%.1f,%.1fL-2,%.1fZ" fill="%s"/>' % (d, width + 2, h + 1, h + 1, hexc(cols[keys[i]])))
        if i == 2:
            out.append('<path d="%s" fill="none" stroke="%s" stroke-width="1.5" stroke-linecap="round"/>'
                       % (d, hexc(cols['Foam'])))
    return ''.join(out)


def card_png(kind, key, width, theme):
    s = paint.SCHEMES[theme]
    cols = paint.colors(s, theme == 'dark')
    rows = 2
    content = PAD + rows * TILE_H + (rows - 1) * ROW_GAP + PAD
    if kind == 'wave':
        band, inset = wave_inset(width)
    elif kind == 'band':
        b = next(f() for f in bands.BANDS if f.__name__ == {'kite': 'kite'}.get(key, key))
        art, water, left, sc, inset = band_geometry(b, width)
    else:
        inset = 0
    h = content + inset
    body = ''
    if kind == 'wave':
        body = wave_svg(width, h, band, cols)
    elif kind == 'band':
        body = wave_svg(width, h, water, cols)
        g = ''
        for geom, role in b.layers:
            d = path_d(geom, simplify=0.05)
            if d:
                g += '<path d="%s" fill="%s"/>' % (d, hexc(cols[role]))
        body += '<g transform="translate(%.2f,%.2f) scale(%.4f)">%s</g>' % (left, h - art, sc, g)
    svg = ('<svg xmlns="http://www.w3.org/2000/svg" width="%d" height="%d" viewBox="0 0 %d %d">'
           '<defs><clipPath id="c"><rect width="%d" height="%d" rx="%d"/></clipPath></defs>'
           '<g clip-path="url(#c)"><rect width="%d" height="%d" fill="%s"/>%s</g></svg>'
           % (width * DPR, h * DPR, width, h, width, h, RADIUS, width, h, s['card'], body))
    img = Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode()))).convert('RGBA')
    d = ImageDraw.Draw(img)
    col_w = (width - 2 * PAD - 2 * ROW_GAP) / 3
    for i, (num, unit, label) in enumerate(STATS):
        r, c = divmod(i, 3)
        x = PAD + c * (col_w + ROW_GAP) + 8
        y = PAD + r * (TILE_H + ROW_GAP) + 8
        f = font(22, 500)
        d.text((x * DPR, y * DPR), num, fill=s['on'], font=f)
        if unit:
            nw = d.textlength(num, font=f) / DPR
            d.text(((x + nw + 3) * DPR, (y + 8) * DPR), unit, fill=s['onv'], font=font(12, 500))
        d.text((x * DPR, (y + 30) * DPR), label, fill=s['onv'], font=font(12))
    # a hairline where the content ends (padding included): the decoration must stay below it
    return img, content


def sheet(theme, rows=ROWS, screens=SCREENS, title=None):
    s = paint.SCHEMES[theme]
    cards = [[card_png(kind, key, w - 2 * GUTTER, theme)[0] for w in screens] for _, kind, key in rows]
    col_w = [(w + 8) * DPR for w in screens]
    label_h = 30 * DPR
    head = 40 * DPR
    H = head + sum(label_h + max(im.height for im in row) + 18 * DPR for row in cards)
    W = sum(col_w) + 16 * DPR
    img = Image.new('RGBA', (W, H), paint.rgb(s['surface']) + (255,))
    d = ImageDraw.Draw(img)
    d.text((16 * DPR, 12 * DPR), title or ('Sport bands on the stats card: %s theme' % theme), fill=s['on'],
           font=font(16, 600))
    x = 8 * DPR
    for w, cw in zip(screens, col_w):
        d.text((x + GUTTER * DPR, 30 * DPR), '%d dp screen (card %d dp)' % (w, w - 2 * GUTTER), fill=s['onv'],
               font=font(11))
        x += cw
    y = head
    for (label, _, _), row in zip(rows, cards):
        d.text((24 * DPR, y + 8 * DPR), label, fill=s['on'], font=font(13, 600))
        y += label_h
        x = 8 * DPR
        for im, cw in zip(row, col_w):
            img.alpha_composite(im, (x + GUTTER * DPR, y))
            x += cw
        y += max(im.height for im in row) + 18 * DPR
    return img


def share_sheet():
    """The share image's sport scenes of the four band sports (the 420-unit share crop), tropical light and
    dark, and the cool / cold water palettes of the local scenes: the riders match the bands."""
    import scenes
    import gen_local_kt
    from out import scene_svg_body, render_png
    keys = [('wakesurf', 'Wakesurf'), ('wakeboard', 'Wakeboard'), ('kitesurf', 'Kite'), ('surf', 'Surf')]
    cols = [('Tropical, light', None, 'light'), ('Tropical, dark', None, 'dark'), ('Cool water, light', 'cool', 'light'),
            ('Cold water, dark', 'cold', 'dark')]
    cw, ch = 420, 151
    pad, head, lab = 12, 50, 22
    W = pad + (cw + pad) * len(cols)
    H = head + len(keys) * (lab + ch + pad)
    img = Image.new('RGB', (W * DPR, H * DPR), (0xF7, 0xFA, 0xF9))
    d = ImageDraw.Draw(img)
    d.text((pad * DPR, 10 * DPR), 'Share image scenes of the band sports (share crop, 420 of 600 units)',
           fill='#171D1C', font=font(15, 600))
    x = pad
    for title, _, _ in cols:
        d.text(((x + 4) * DPR, 32 * DPR), title, fill='#3F4947', font=font(12))
        x += cw + pad
    y = head
    for key, label in keys:
        d.text((pad * DPR, y * DPR), label, fill='#171D1C', font=font(13, 600))
        x = pad
        for title, water, theme in cols:
            sc = gen_local_kt.water_scene(key, water) if water else scenes.SCENES[key]()
            x0 = (600 - cw) / 2
            svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="%s 0 %s 216" width="%d" height="%d" '
                   'preserveAspectRatio="none">%s</svg>' % (x0, cw, cw * DPR, ch * DPR, scene_svg_body(sc, theme)))
            img.paste(render_png(svg, cw * DPR, ch * DPR).convert('RGB'), (x * DPR, (y + lab) * DPR))
            x += cw + pad
        y += lab + ch + pad
    return img


def main():
    os.makedirs(OUT, exist_ok=True)
    share_sheet().save(os.path.join(OUT, 'share-scenes.png'), optimize=True)
    for theme in ('light', 'dark'):
        sheet(theme).convert('RGB').save(os.path.join(OUT, 'bands-%s.png' % theme), optimize=True)
    # one sheet per band: light above dark at the three widths, the band first, the default wave below
    for label, kind, key in ROWS[:4]:
        parts = [sheet(t, rows=[(label, kind, key), ROWS[4]], title='%s: %s theme' % (label.split(':')[0], t))
                 for t in ('light', 'dark')]
        img = Image.new('RGB', (parts[0].width, sum(p.height for p in parts)))
        y = 0
        for p in parts:
            img.paste(p.convert('RGB'), (0, y))
            y += p.height
        img.save(os.path.join(OUT, 'band-%s.png' % key), optimize=True)
    for f in bands.BANDS:
        bands.check(f())
    print('wrote', OUT)


if __name__ == '__main__':
    main()
