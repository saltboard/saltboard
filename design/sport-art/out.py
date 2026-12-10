# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Writers: SVG previews and Kotlin data."""
import io
from shapely.geometry import Polygon, MultiPolygon, GeometryCollection
from shapely.geometry.polygon import orient
import cairosvg
from PIL import Image

PREC = 1


def _ring(coords):
    pts = list(coords)[:-1]
    s = 'M%s,%s' % (_f(pts[0][0]), _f(pts[0][1]))
    for x, y in pts[1:]:
        s += 'L%s,%s' % (_f(x), _f(y))
    return s + 'Z'


def _f(v):
    r = round(v, PREC)
    if r == int(r):
        return str(int(r))
    return ('%.' + str(PREC) + 'f') % r


def polys(g):
    if isinstance(g, Polygon):
        return [g]
    if isinstance(g, (MultiPolygon, GeometryCollection)):
        out = []
        for p in g.geoms:
            out += polys(p)
        return out
    return []


def path_d(g, simplify=0.12):
    g = g.simplify(simplify, preserve_topology=True)
    d = ''
    for p in polys(g):
        if p.is_empty:
            continue
        p = orient(p, 1.0)
        d += _ring(p.exterior.coords)
        for i in p.interiors:
            d += _ring(i.coords)
    return d


def _hex(c):
    return c.lstrip('#').upper()


def svg_paint(paint, gid, defs):
    if paint[0] == 'solid':
        return 'fill="%s" fill-opacity="%.3f"' % (paint[1], paint[2])
    _, x0, y0, x1, y1, stops = paint
    st = ''.join('<stop offset="%s" stop-color="%s" stop-opacity="%.3f"/>' % (o, c, a) for o, c, a in stops)
    defs.append('<linearGradient id="%s" gradientUnits="userSpaceOnUse" x1="%s" y1="%s" x2="%s" y2="%s">%s</linearGradient>'
                % (gid, x0, y0, x1, y1, st))
    return 'fill="url(#%s)"' % gid


def scene_svg_body(sc, theme, prefix='g'):
    defs, body = [], []
    for i, (g, paints) in enumerate(sc.layers):
        d = path_d(g)
        if not d:
            continue
        attr = svg_paint(paints[theme], '%s%d%s' % (prefix, i, theme), defs)
        body.append('<path d="%s" %s/>' % (d, attr))
    return '<defs>%s</defs>%s' % (''.join(defs), ''.join(body))


def render_png(svg, w, h):
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=w, output_height=h)
    return Image.open(io.BytesIO(png)).convert('RGBA')


# ------------------------------------------------------------------ Kotlin
def kt_paint(p):
    if p[0] == 'solid':
        a = round(p[2] * 255)
        return 'S(0x%02X%s)' % (a, _hex(p[1]))
    _, x0, y0, x1, y1, stops = p
    st = ', '.join('%sf to 0x%02X%s' % (_f(o) if o not in (0, 1) else int(o), round(a * 255), _hex(c)) for o, c, a in stops)
    return 'G(%sf, %sf, %sf, %sf, %s)' % (_f(x0), _f(y0), _f(x1), _f(y1), st)


def kt_scene(sc, fn):
    lines = ['/** %s (%d layers). */' % (sc.name, len(sc.layers)),
             'private fun %s(): ArtScene = ArtScene(' % fn,
             '    width = %sf, height = %sf, anchor = ArtAnchor.%s,' % (sc.w, sc.h, sc.anchor.capitalize()),
             '    layers = listOf(']
    for g, paints in sc.layers:
        d = path_d(g)
        if not d:
            continue
        lines.append('        L("%s", %s, %s),' % (d, kt_paint(paints['light']), kt_paint(paints['dark'])))
    lines += ['    ),', ')', '']
    return '\n'.join(lines)
