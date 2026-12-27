# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Surf art (docs/ux-art.md): the island motif of the background scenes, and the beach of the steps card.

The scenes are drawn by `core/ui/art/SurfScene.kt`. The sky, sun, waves, foam and glint are parametric there (they
stretch with the box); this generator writes only the fixed-shape island motif (sand bar, palm, coconuts, two boards)
and the full palette into `SurfSceneData.kt`, and renders previews that mirror the Kotlin layout. Original art, no
third-party data: every shape is drawn by this script.

The beach of the steps card has one fixed size, so the whole scene is generated: its layers and its footprints, in dp of
its window. The previews draw the same shapes as the app.

Motif units: the palm is 100 units tall; the origin is the island's centre on the horizon; y grows downwards.

    python3 surf_scene.py                # writes SurfSceneData.kt and previews into $SURF_WORK (default /tmp/surf-scene)

Requirements: Python 3 with shapely, cairosvg and Pillow. Placements and rules:
`docs/ux-art.md` §2, §5.
"""
import io
import math
import os
import sys

from shapely import affinity
from shapely.geometry import LineString, Point, Polygon, box
from shapely.geometry.polygon import orient
from shapely.ops import unary_union

# SPDX header of the generated file (REUSE, CONTRIBUTING.md "Licence headers"). The year is the year the
# file was first generated: it stays on every regeneration, never the current year or a range.
# REUSE-IgnoreStart
SPDX_HEADER = (
    "// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors\n"
    "// SPDX-License-Identifier: Apache-2.0\n\n"
)
# REUSE-IgnoreEnd

HERE = os.path.dirname(os.path.abspath(__file__))
KT_OUT = os.path.join(HERE, '../../android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/SurfSceneData.kt')
WORK = os.environ.get('SURF_WORK', '/tmp/surf-scene')

# ------------------------------------------------------------------ palette (full mode)
FULL = {
    'light': dict(sky=('#FFF6E8', '#FFE2C2', '#FFC9A6'), sun=('#FFC24B', '#FF7A3D'),
                  sea=('#8DEBDF', '#38C2C4', '#24AFBE', '#1494AE', '#0B7597'), foam='#FFFFFF',
                  sand=('#F7DDB0', '#E9BE86'), palm='#0F5C55', palm2='#1E8C74', trunk='#9A6A3A',
                  board1='#FFB23F', board2='#FF6B5B', stringer='#FFF6E6', stars=False),
    'dark': dict(sky=('#06121F', '#0B2A44', '#3A3352'), sun=('#FF9A4A', '#E8505B'),
                 sea=('#1C6F86', '#0D5E7E', '#0A4C6E', '#073C5E', '#052B4E'), foam='#E8FBFF',
                 sand=('#4A3D4A', '#2E2734'), palm='#0F3B37', palm2='#1F6E61', trunk='#6B4A2E',
                 board1='#E0A63E', board2='#E0605A', stringer='#EEDCC0', stars=True),
}

# Tonal (watermark) alphas of `primary` over `surface`; the cap is 0.16 (ux-art.md section 3).
TONAL_SUN = 0.07
TONAL_SEA = (0.05, 0.07, 0.09)
TONAL_ISLAND = 0.12
TONAL_PALM = 0.16

PALM = 100.0  # palm height in motif units


# ------------------------------------------------------------------ geometry helpers
def quad(p0, p1, p2, n=24):
    return [((1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0],
             (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1]) for t in (i / n for i in range(n + 1))]


def cubic(p0, p1, p2, p3, n=24):
    out = []
    for i in range(n + 1):
        t = i / n
        a, b, c, d = (1 - t) ** 3, 3 * (1 - t) ** 2 * t, 3 * (1 - t) * t * t, t ** 3
        out.append((a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0], a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1]))
    return out


def stroke(pts, w):
    return LineString(pts).buffer(w / 2, quad_segs=8, cap_style='round')


def palm_parts(x, y, h=PALM, lean=0.25):
    """Palm rooted at (x, y): trunk, seven leaves (two greens), two coconuts."""
    tx, ty = x + lean * h, y - h
    trunk = stroke(quad((x, y), (x + lean * h * 0.1, y - h * 0.55), (tx, ty)), h * 0.07)
    leaves = []
    for ang, ln, col in ((-170, 0.55, 'palm'), (-140, 0.5, 'palm2'), (-95, 0.42, 'palm'), (-55, 0.5, 'palm2'),
                         (-15, 0.56, 'palm'), (150, 0.38, 'palm2'), (30, 0.4, 'palm2')):
        a = math.radians(ang)
        ex, ey = tx + math.cos(a) * h * ln, ty + math.sin(a) * h * ln + h * 0.12
        mx, my = tx + math.cos(a) * h * ln * 0.5, ty + math.sin(a) * h * ln * 0.5 - h * 0.1
        w = h * 0.07
        pts = quad((tx, ty), (mx, my - w), (ex, ey)) + quad((ex, ey), (mx, my + w), (tx, ty))[1:]
        leaves.append((Polygon(pts).buffer(0), col))
    nuts = unary_union([Point(tx - h * 0.02, ty + h * 0.04).buffer(h * 0.035, quad_segs=8),
                        Point(tx + h * 0.04, ty + h * 0.05).buffer(h * 0.035, quad_segs=8)])
    return trunk, leaves, nuts


def board_parts(x, y, h, ang):
    """A surfboard standing in the sand: outline and stringer, rotated by ang degrees."""
    w = h * 0.27
    pts = cubic((0, -h), (w * 0.6, -h * 0.9), (w * 0.55, -h * 0.2), (w * 0.35, 0)) + \
        cubic((-w * 0.35, 0), (-w * 0.55, -h * 0.2), (-w * 0.6, -h * 0.9), (0, -h))
    shape = Polygon(pts).buffer(0)
    string = stroke([(0, -h * 0.95), (0, -h * 0.05)], h * 0.03)

    def place(g):
        return affinity.translate(affinity.rotate(g, ang, origin=(0, 0)), x, y)

    return place(shape), place(string)


def full_motif():
    """Layers (geometry, paint key) back to front. Island width 1.5 x palm height."""
    iw = 150.0
    island = Polygon(quad((-iw / 2, 11), (0, -15), (iw / 2, 11)))
    layers = [(island, 'sand')]
    trunk, leaves, nuts = palm_parts(-iw * 0.12, -1.5)
    layers.append((trunk, 'trunk'))
    layers += [(g, c) for g, c in leaves]
    layers.append((nuts, 'trunk'))
    b1, s1 = board_parts(iw * 0.2, 1.5, PALM * 0.42, 12)
    b2, s2 = board_parts(iw * 0.27, 3, PALM * 0.38, 22)
    layers += [(b1, 'board1'), (s1.intersection(b1), 'stringer'), (b2, 'board2'), (s2.intersection(b2), 'stringer')]
    return layers


def tonal_motif():
    """Disjoint layers (geometry, alpha): drawn as opaque blends, so overlaps never add up past the cap."""
    iw = 180.0
    island = Polygon(quad((-iw / 2, 10), (0, -20), (iw / 2, 10)))
    trunk, leaves, nuts = palm_parts(-iw * 0.1, -1.5)
    palm = unary_union([trunk, nuts] + [g for g, _ in leaves])
    return [(island.difference(palm), TONAL_ISLAND), (palm, TONAL_PALM)]


# ------------------------------------------------------------------ the beach of the steps card
# The window, in dp: the round top is a half circle.
BEACH_W, BEACH_H = 112.0, 120.0
BEACH_HORIZON = 52.0
BEACH_SUN_X = 25.0
BEACH_SUN_R = 13.0

# How far a layer reaches under the one before it. Not further: along the window's edges every layer is cut with
# anti-aliasing, so a layer that runs on underneath would shine through there as a hairline.
UNDERLAP = 1.5

# How far the layers reach past the window's sides and bottom.
BLEED = 4.0

# The island's origin and scale. The leaves stay clear of the round top, which smooth corners make a little narrower than
# the half circle of the previews.
BEACH_ISLAND = (74.5, 89.0, 0.5)

BEACH = {
    'light': dict(sand=('#F7DDB0', '#E9BE86'), wet='#E3B77E', shadow='#D9B382', foot='#A8743F',
                  palm=FULL['light']['palm'], palm2=FULL['light']['palm2'], trunk=FULL['light']['trunk']),
    # The palm stands before the night sky here, not on it as a silhouette: its greens are a step lighter than in the
    # other scenes, so that it is seen at 112 dp.
    'dark': dict(sand=('#6B5A63', '#54464F'), wet='#7C6A73', shadow='#483B45', foot='#1E1826',
                 palm='#2C8474', palm2='#45A88F', trunk='#A0754C'),
}

# Between the leaves and the round top.
BEACH_STARS = ((23, 24), (39, 10), (52, 21), (13, 38), (62, 8), (37, 32))


def shoreline(*ys):
    """A layer of the beach from its upper edge, which rises towards the end side, to below the window."""
    y0, y1, y2, y3, y4, y5 = ys
    edge = cubic((-BLEED, y0), (22, y1), (40, y2), (62, y3)) + \
        cubic((62, y3), (84, 2 * y3 - y2), (98, y4), (BEACH_W + BLEED, y5))[1:]
    return Polygon(edge + [(BEACH_W + BLEED, BEACH_H + BLEED), (-BLEED, BEACH_H + BLEED)])


def foot(side):
    """A bare footprint about 11 units long that points up; side is 1 for the right foot, -1 for the left."""
    def ellipse(x, y, rx, ry):
        return affinity.scale(Point(x, y).buffer(1, quad_segs=10), rx, ry, origin=(x, y))

    sole = ellipse(0, -1.3, 2.35, 2.7).union(ellipse(0.35, 2.9, 1.65, 1.95)).convex_hull
    toes = [Point(x, y).buffer(r, quad_segs=6) for x, y, r in
            ((-1.35, -5.15, 1.05), (0.55, -5.25, 0.78), (1.95, -4.6, 0.66), (2.95, -3.55, 0.55))]
    shape = unary_union([sole.difference(ellipse(-3.45, 1, 1.35, 2.4))] + toes)
    return shape if side > 0 else affinity.scale(shape, -1, 1, origin=(0, 0))


def footprints():
    """The five footprints from the bottom start corner to the palm, first to last, left and right in turn."""
    p0, p1, p2 = (11.5, 108.0), (36.5, 111.0), (55.5, 93.5)
    out = []
    for i in range(5):
        t = 0.04 + i * 0.225
        x = (1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0]
        y = (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1]
        dx = (1 - t) * (p1[0] - p0[0]) + t * (p2[0] - p1[0])
        dy = (1 - t) * (p1[1] - p0[1]) + t * (p2[1] - p1[1])
        n = math.hypot(dx, dy)
        side = -1 if i % 2 == 0 else 1
        scale = 1.08 - 0.095 * i  # smaller with the distance
        offset = 3.6 * side
        g = affinity.rotate(affinity.scale(foot(side), scale, scale, origin=(0, 0)),
                            math.degrees(math.atan2(dy, dx)) + 90, origin=(0, 0))
        out.append(affinity.translate(g, x - dy / n * offset, y + dx / n * offset))
    return out


def beach_layers():
    """The beach without footprints: layers (geometry, paint in light, paint in dark), back to front.

    A paint is a colour, or (y of the first stop, y of the last, stops) of a vertical gradient. All are opaque but the
    stars and the glint.
    """
    themes = ('light', 'dark')
    hz = BEACH_HORIZON

    def paints(value):
        return tuple(value(FULL[t], BEACH[t]) for t in themes)

    def down(g):
        return affinity.translate(g, 0, UNDERLAP)

    foam = shoreline(84, 88, 75, 73, 72, 66)
    wet = shoreline(87, 91, 78, 76, 75, 69)
    sand = shoreline(91, 95, 82, 80, 79, 73)
    sea = []
    for i in range(3):
        line = wave_pts(BEACH_W, hz + 7 * i, 1.4 + 0.6 * i, 80 + 24 * i, i * 1.3 + 0.4)
        sea.append(Polygon(line + [(BEACH_W + 10, BEACH_H), (-10, BEACH_H)])
                   .intersection(box(-BLEED, 0, BEACH_W + BLEED, BEACH_H)))
    layers = [(box(-BLEED, -BLEED, BEACH_W + BLEED, hz + 2.5),
               *paints(lambda p, b: (0, hz, ((0, p['sky'][0]), (0.6, p['sky'][1]), (1, p['sky'][2])))))]
    stars = unary_union([Point(x, y).buffer(1.1, quad_segs=6) for x, y in BEACH_STARS])
    layers.append((stars, ('#FFFFFF', 0.0), ('#FFFFFF', 0.7)))
    sun = Point(BEACH_SUN_X, hz).buffer(BEACH_SUN_R, quad_segs=24)
    layers.append((sun.difference(down(sea[0])),
                   *paints(lambda p, b: (hz - BEACH_SUN_R, hz + BEACH_SUN_R, ((0, p['sun'][0]), (1, p['sun'][1]))))))
    for i, band in enumerate(sea):
        layers.append((band.difference(down(sea[i + 1] if i < 2 else foam)).difference(down(foam)),
                       *paints(lambda p, b: p['sea'][i])))
    glint = unary_union([stroke([(BEACH_SUN_X - w / 2 + 1, y), (BEACH_SUN_X + w / 2 - 1, y)], 2)
                         for w, y in ((26, hz + 5), (16, hz + 11))])
    layers.append((glint, *paints(lambda p, b: (p['sun'][0], 0.55))))
    layers.append((foam.difference(down(wet)), *paints(lambda p, b: blend(p['sea'][2], p['foam'], 0.85))))
    layers.append((wet.difference(down(sand)), *paints(lambda p, b: b['wet'])))
    layers.append((sand, *paints(lambda p, b: (70, BEACH_H, ((0, b['sand'][0]), (1, b['sand'][1]))))))

    x, y, scale = BEACH_ISLAND

    def place(g):
        return affinity.translate(affinity.scale(g, scale, scale, origin=(0, 0)), x, y)

    shadow = affinity.scale(Point(-14, 2).buffer(1, quad_segs=16), 22, 4, origin=(-14, 2))
    layers.append((place(shadow), *paints(lambda p, b: b['shadow'])))
    for g, key in full_motif():
        if key != 'sand':
            layers.append((place(g), *paints(lambda p, b: b.get(key, p.get(key)))))
    return layers


# ------------------------------------------------------------------ path data
def path_d(g, digits=1, tolerance=0.08):
    def _f(v):
        r = round(v, digits)
        return str(int(r)) if r == int(r) else repr(r)

    g = g.simplify(tolerance, preserve_topology=True)
    polys = [g] if g.geom_type == 'Polygon' else list(g.geoms)
    d = ''
    for p in polys:
        if p.is_empty or p.geom_type != 'Polygon':
            continue
        p = orient(p, 1.0)
        for ring in [p.exterior] + list(p.interiors):
            pts = list(ring.coords)[:-1]
            d += 'M%s,%s' % (_f(pts[0][0]), _f(pts[0][1])) + ''.join('L%s,%s' % (_f(x), _f(y)) for x, y in pts[1:]) + 'Z'
    return d


def argb(c, a=1.0):
    return '0x%02X%sL' % (round(a * 255), c.lstrip('#').upper())


def kt_paint(theme, key):
    p = FULL[theme]
    if key == 'sand':
        a, b = p['sand']
        return 'ArtPaint.Linear(0f, -2f, 0f, 11f, listOf(0f to %s, 1f to %s))' % (argb(a), argb(b))
    return 'ArtPaint.Solid(%s)' % argb(p[key])


def kt_beach_paint(paint):
    if isinstance(paint, str):
        return 'ArtPaint.Solid(%s)' % argb(paint)
    if len(paint) == 2:
        return 'ArtPaint.Solid(%s)' % argb(*paint)
    y0, y1, stops = paint
    return 'ArtPaint.Linear(0f, %gf, 0f, %gf, listOf(%s))' % (
        y0, y1, ', '.join('%gf to %s' % (at, argb(c)) for at, c in stops))


def beach_path(g):
    return path_d(g, digits=2, tolerance=0.02)


def kt_beach():
    lines = ['/** The size of the beach of the steps card, in dp: the units of its shapes. */',
             'internal const val STEPS_BEACH_WIDTH = %gf' % BEACH_W,
             'internal const val STEPS_BEACH_HEIGHT = %gf' % BEACH_H, '',
             '/** The beach of the steps card without footprints, back to front; the stars have no colour in light. */',
             'internal val StepsBeachLayers: List<ArtLayer> = listOf(']
    lines += ['    ArtLayer("%s", %s, %s),' % (beach_path(g), kt_beach_paint(light), kt_beach_paint(dark))
              for g, light, dark in beach_layers()]
    lines += [')', '', '/** The footprints on that beach, from the first at the start corner to the last at the palm. */',
              'internal val StepsBeachFootprints: List<ArtLayer> = listOf(']
    lines += ['    ArtLayer("%s", %s, %s),' % (beach_path(g), *(kt_beach_paint(BEACH[t]['foot']) for t in BEACH))
              for g in footprints()]
    return lines + [')', '']


def kt_palette(name, theme):
    p = FULL[theme]
    return ('internal val %s = SurfPalette(\n'
            '    sky = listOf(%s),\n    sun = listOf(%s),\n    sea = listOf(%s),\n'
            '    foam = %s,\n    stars = %s,\n)\n') % (
        name, ', '.join(argb(c) for c in p['sky']), ', '.join(argb(c) for c in p['sun']),
        ', '.join(argb(c) for c in p['sea']), argb(p['foam']), 'true' if p['stars'] else 'false')


def motif_top(layers):
    return -min(g.bounds[1] for g, _ in layers if not g.is_empty) / PALM


def write_kotlin():
    full = full_motif()
    tonal = tonal_motif()
    top = max(motif_top(full), motif_top([(g, None) for g, _ in tonal]))
    lines = [
        '// GENERATED by design/surf-scene/surf_scene.py - do not edit by hand.',
        '// The island motif of the surf scenes (docs/ux-art.md) in motif units: the palm is 100 units tall,',
        '// the origin is the island centre on the horizon, y grows downwards; and the beach of the steps card, in dp.',
        '@file:Suppress("ktlint", "MaxLineLength")',
        '',
        'package io.github.saltboard.core.ui.art',
        '',
        '/** How far the motif reaches above the horizon, as a multiple of the palm height (leaf tips included). */',
        'internal const val SURF_MOTIF_TOP = %.3ff' % top,
        '',
        '/** Tonal alphas of `primary` over `surface` for the sun and the three sea bands (back to front). */',
        'internal const val SURF_TONAL_SUN_ALPHA = %sf' % TONAL_SUN,
        'internal val SurfTonalSeaAlphas: List<Float> = listOf(%s)' % ', '.join('%sf' % a for a in TONAL_SEA),
        '',
        '/** Full-colour motif: sand bar, palm, coconuts, two boards; light and dark paints. */',
        'internal val SurfMotifFull: List<ArtLayer> = listOf(',
    ]
    for g, key in full:
        d = path_d(g)
        if d:
            lines.append('    ArtLayer("%s", %s, %s),' % (d, kt_paint('light', key), kt_paint('dark', key)))
    lines += [')', '', '/** Tonal motif: disjoint island and palm shapes with their alpha of `primary`. */',
              'internal val SurfMotifTonal: List<TonalLayer> = listOf(']
    for g, a in tonal:
        lines.append('    TonalLayer("%s", %sf),' % (path_d(g), a))
    lines += [')', '', '/** The fixed surf palette, light (dawn sky). */', kt_palette('SurfPaletteLight', 'light'),
              '/** The fixed surf palette, dark (dusk sky with stars). */', kt_palette('SurfPaletteDark', 'dark')]
    lines += kt_beach()
    with open(KT_OUT, 'w') as f:
        f.write(SPDX_HEADER + '\n'.join(lines))
    print('wrote', os.path.normpath(KT_OUT), 'motif top', round(top, 3))


# ------------------------------------------------------------------ previews (mirror SurfScene.kt)
# Variant specs: mode, horizon fraction, sun x, island x, palm dp, bottom fade dp. Keep in step with SurfSceneSpec.
SPECS = {
    'Login': ('full', 0.79, 0.36, 0.80, 130, 0),
    'LoginCompact': ('full', 0.70, 0.36, 0.80, 76, 0),
    'Postcard': ('full', 0.66, 0.68, 0.24, 70, 0),
    'Footer': ('tonal', 0.55, 0.30, 0.72, 70, 0),
    'ListEnd': ('tonal', 0.60, 0.50, 0.20, 80, 0),
}
SURFACE = {'light': '#F7FAF9', 'dark': '#0E1413'}
PRIMARY = {'light': '#006B5F', 'dark': '#53DBC9'}
STARS = ((0.08, 0.1), (0.28, 0.22), (0.44, 0.08), (0.6, 0.3), (0.9, 0.14), (0.15, 0.4), (0.82, 0.42))


def wave_pts(w, y, amp, lam, ph):
    pts, x = [], -10.0
    while x <= w + 10:
        pts.append((x, y - amp * math.sin(2 * math.pi * x / lam + ph)))
        x += 4.0
    return pts


def blend(base, over, a):
    b = [int(base[i:i + 2], 16) for i in (1, 3, 5)]
    o = [int(over[i:i + 2], 16) for i in (1, 3, 5)]
    return '#%02X%02X%02X' % tuple(round(bb + (oo - bb) * a) for bb, oo in zip(b, o))


def scene_svg(variant, theme, w, h, palm=None, defs_id='s'):
    mode, hf, sx, ix, palm_dp, fade = SPECS[variant]
    palm_dp = palm if palm is not None else palm_dp
    hz = h * hf
    top = max(motif_top(full_motif()), motif_top([(g, None) for g, _ in tonal_motif()]))
    palm_dp = min(palm_dp, (hz - 4) / top)  # the whole palm stays inside the box (SurfSceneLayout.fitPalm)
    out, defs = [], []
    if mode == 'full':
        p = FULL[theme]
        defs.append('<linearGradient id="%ssky" x1="0" y1="0" x2="0" y2="%s" gradientUnits="userSpaceOnUse">'
                    '<stop offset="0" stop-color="%s"/><stop offset="0.6" stop-color="%s"/><stop offset="1" stop-color="%s"/>'
                    '</linearGradient>' % (defs_id, hz, *p['sky']))
        out.append('<rect width="%s" height="%s" fill="url(#%ssky)"/>' % (w, h, defs_id))
        if p['stars']:
            for a, b in STARS:
                out.append('<circle cx="%s" cy="%s" r="1.2" fill="#FFFFFF" opacity="0.7"/>' % (w * a, hz * b))
        r = min(w * 0.12, hz * 0.45)
        defs.append('<linearGradient id="%ssun" x1="0" y1="%s" x2="0" y2="%s" gradientUnits="userSpaceOnUse">'
                    '<stop offset="0" stop-color="%s"/><stop offset="1" stop-color="%s"/></linearGradient>'
                    % (defs_id, hz - r, hz + r, *p['sun']))
        out.append('<circle cx="%s" cy="%s" r="%s" fill="url(#%ssun)"/>' % (w * sx, hz, r, defs_id))
        for i, col in enumerate(p['sea']):
            yy = hz + i * (h - hz) / 5.5
            pts = wave_pts(w, yy, 2 + i, 90 + 30 * i, i * 1.3)
            line = 'M' + ' L'.join('%.1f %.1f' % q for q in pts)
            out.append('<path d="%s L%s %s L-10 %s Z" fill="%s"/>' % (line, w + 10, h, h, col))
            if i:
                out.append('<path d="%s" fill="none" stroke="%s" stroke-width="1.4" opacity="0.5" '
                           'stroke-dasharray="18 26"/>' % (line, p['foam']))
        for k in range(4):
            out.append('<rect x="%s" y="%s" width="%s" height="2.4" rx="1.2" fill="%s" opacity="0.55"/>'
                       % (w * sx - 30 + k * 6, hz + 8 + k * 9, 60 - k * 12, p['sun'][0]))
        s = palm_dp / PALM
        g = ['<g transform="translate(%s %s) scale(%s)">' % (w * ix, hz, s)]
        for geom, key in full_motif():
            if key == 'sand':
                defs.append('<linearGradient id="%ssand" x1="0" y1="-2" x2="0" y2="11" gradientUnits="userSpaceOnUse">'
                            '<stop offset="0" stop-color="%s"/><stop offset="1" stop-color="%s"/></linearGradient>'
                            % (defs_id, *p['sand']))
                fill = 'url(#%ssand)' % defs_id
            else:
                fill = p[key]
            g.append('<path d="%s" fill="%s"/>' % (path_d(geom), fill))
        out.append(''.join(g) + '</g>')
    else:
        surf, prim = SURFACE[theme], PRIMARY[theme]
        out.append('<rect width="%s" height="%s" fill="%s"/>' % (w, h, surf))
        out.append('<circle cx="%s" cy="%s" r="%s" fill="%s"/>' % (w * sx, hz, min(w * 0.07, h * 0.22),
                                                                   blend(surf, prim, TONAL_SUN)))
        for i, a in enumerate(TONAL_SEA):
            pts = wave_pts(w, hz + 12 * i, 2.5, 110 + 30 * i, i)
            line = 'M' + ' L'.join('%.1f %.1f' % q for q in pts)
            out.append('<path d="%s L%s %s L-10 %s Z" fill="%s"/>' % (line, w + 10, h, h, blend(surf, prim, a)))
        s = palm_dp / PALM
        g = ['<g transform="translate(%s %s) scale(%s)">' % (w * ix, hz, s)]
        for geom, a in tonal_motif():
            g.append('<path d="%s" fill="%s"/>' % (path_d(geom), blend(surf, prim, a)))
        out.append(''.join(g) + '</g>')
        if fade:
            defs.append('<linearGradient id="%sfade" x1="0" y1="%s" x2="0" y2="%s" gradientUnits="userSpaceOnUse">'
                        '<stop offset="0" stop-color="%s" stop-opacity="0"/><stop offset="1" stop-color="%s"/>'
                        '</linearGradient>' % (defs_id, h - fade, h, surf, surf))
            out.append('<rect y="%s" width="%s" height="%s" fill="url(#%sfade)"/>' % (h - fade, w, fade, defs_id))
    return '<defs>%s</defs>%s' % (''.join(defs), ''.join(out))


def beach_svg(theme, count, defs_id='b'):
    """The beach with its first count footprints under the window's round top."""
    r = BEACH_W / 2
    window = 'M0 %g L0 %g A%g %g 0 0 1 %g %g L%g %g Z' % (BEACH_H, r, r, r, BEACH_W, r, BEACH_W, BEACH_H)
    defs, out = ['<clipPath id="%swindow"><path d="%s"/></clipPath>' % (defs_id, window)], []
    prints = [(g, BEACH['light']['foot'], BEACH['dark']['foot']) for g in footprints()[:count]]
    for i, (g, light, dark) in enumerate(beach_layers() + prints):
        paint = light if theme == 'light' else dark
        alpha = 1
        if len(paint) == 3:
            y0, y1, stops = paint
            fill = 'url(#%s%d)' % (defs_id, i)
            defs.append('<linearGradient id="%s%d" x1="0" y1="%g" x2="0" y2="%g" gradientUnits="userSpaceOnUse">%s'
                        '</linearGradient>' % (defs_id, i, y0, y1, ''.join(
                            '<stop offset="%g" stop-color="%s"/>' % stop for stop in stops)))
        elif isinstance(paint, str):
            fill = paint
        else:
            fill, alpha = paint
        out.append('<path d="%s" fill="%s" fill-opacity="%g"/>' % (beach_path(g), fill, alpha))
    return '<defs>%s</defs><g clip-path="url(#%swindow)">%s</g>' % (''.join(defs), defs_id, ''.join(out))


def render_beach():
    """Every number of footprints in light and dark, at the size on the card and enlarged."""
    import cairosvg
    cards = {'light': '#F9D395', 'dark': '#67390F'}
    gap, big = 12, 3
    w = gap + 6 * (BEACH_W * big + gap)
    small, tall = BEACH_H + gap, BEACH_H * big + gap
    out, y = [], 0
    for theme, card in cards.items():
        out.append('<rect y="%g" width="%g" height="%g" fill="%s"/>' % (y, w, gap + small + tall, card))
        for n in range(6):
            for top, scale in ((y + gap, 1), (y + gap + small, big)):
                out.append('<g transform="translate(%g %g) scale(%d)">%s</g>' % (
                    gap + n * (BEACH_W * big + gap), top, scale, beach_svg(theme, n, '%s%d%d' % (theme, n, scale))))
        y += gap + small + tall
    path = os.path.join(WORK, 'steps-beach.png')
    cairosvg.svg2png(bytestring=('<svg xmlns="http://www.w3.org/2000/svg" width="%g" height="%g">%s</svg>'
                                 % (w, y, ''.join(out))).encode(), write_to=path)
    print('wrote', path)


def render_previews():
    import cairosvg
    from PIL import Image
    os.makedirs(WORK, exist_ok=True)
    sizes = {'Login': (412, 508), 'LoginCompact': (412, 290), 'Postcard': (300, 160),
             'Footer': (412, 130), 'ListEnd': (412, 170)}
    scale = 2
    sheet_w = 2 * 412 * scale + 3 * 20
    rows = []
    for v, (w, h) in sizes.items():
        row = []
        for theme in ('light', 'dark'):
            svg = ('<svg xmlns="http://www.w3.org/2000/svg" width="%d" height="%d" viewBox="0 0 %d %d">%s</svg>'
                   % (w * scale, h * scale, w, h, scene_svg(v, theme, w, h, defs_id=v + theme)))
            png = cairosvg.svg2png(bytestring=svg.encode())
            row.append(Image.open(io.BytesIO(png)).convert('RGBA'))
        rows.append(row)
    sheet_h = sum(r[0].size[1] for r in rows) + 20 * (len(rows) + 1)
    sheet = Image.new('RGBA', (sheet_w, sheet_h), (0xD9, 0xDE, 0xDC, 255))
    y = 20
    for row in rows:
        x = 20
        for im in row:
            sheet.paste(im, (x, y))
            x += 412 * scale + 20
        y += row[0].size[1] + 20
    path = os.path.join(WORK, 'surf-scenes.png')
    sheet.save(path)
    print('wrote', path)


if __name__ == '__main__':
    write_kotlin()
    if '--no-preview' not in sys.argv:
        render_previews()
        render_beach()
