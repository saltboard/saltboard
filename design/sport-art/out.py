# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Writers: SVG previews and Kotlin data."""
import hashlib
import io
import re
from collections import Counter
from shapely.geometry import Polygon, MultiPolygon, GeometryCollection
from shapely.geometry.polygon import orient
import cairosvg
from art import sun_spans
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


def widest(g):
    """The width of the widest piece of [g]."""
    return max((p.bounds[2] - p.bounds[0] for p in polys(g) if not p.is_empty), default=0)


def path_d(g):
    """The outline of [g] as SVG path data. `Scene.add` has already dropped the points that nobody sees."""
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


# The functions that the rows of each generated file are written with.
KT_HELPERS = '''/** The outline [shape] (rings of relative steps, which the fill closes) from its first point ([x], [y]). */
private fun L(x: Float, y: Float, shape: String, light: ArtPaint, dark: ArtPaint) = ArtLayer("M$x,$y$shape", light, dark)

private fun S(argb: Long) = ArtPaint.Solid(argb)

private fun G(x0: Float, y0: Float, x1: Float, y1: Float, vararg stops: Pair<Float, Long>) = ArtPaint.Linear(x0, y0, x1, y1, stops.toList())
'''


def shape(d):
    """The path [d] of `path_d` as its first point and a shape that does not depend on where it stands: the steps from point
    to point, in whole tenths so that they add up exactly, and to the first point of the next ring."""
    rings = [[tuple(round(float(v) * 10) for v in p.split(',')) for p in ring[1:].split('L')] for ring in d.split('Z')[:-1]]

    def step(a, b):
        return '%s,%s' % (_f((b[0] - a[0]) / 10), _f((b[1] - a[1]) / 10))

    steps, last = '', None
    for ring in rings:
        steps += ('m' + step(last, ring[0]) if last else '') + 'l' + ' '.join(map(step, ring, ring[1:]))
        last = ring[-1]
    x, y = rings[0][0]
    return x / 10, y / 10, steps


def kt_layer(g, paints):
    """The Kotlin row of a layer; None for one without a path."""
    d = path_d(g)
    if not d:
        return None
    x, y, steps = shape(d)
    return 'L(%sf, %sf, "%s", %s, %s)' % (_f(x), _f(y), steps, kt_paint(paints['light']), kt_paint(paints['dark']))


def share_shapes(body, earlier=()):
    """The Kotlin [body] with every shape that several layers draw written once, as a constant that they name. The name comes
    from the shape itself, so a new or changed shape leaves the other names alone. A constant of one of the [earlier] files, which
    are generated first, is named instead of written again."""
    literal = re.compile(r'"(l[-\d., lm]+)"')
    there = {}
    for path in earlier:
        with open(path) as f:
            there.update((s, name) for name, s in re.findall(r'const val (P_\w+) = "([^"]+)"', f.read()))
    shared = {s: 'P_' + hashlib.sha256(s.encode()).hexdigest()[:8]
              for s, n in Counter(literal.findall(body)).items() if n > 1 or s in there}
    assert len(set(shared.values())) == len(shared), 'two shapes with one name'
    body = literal.sub(lambda m: shared.get(m[1], m[0]), body)
    return body + '\n' + ''.join('internal const val %s = "%s"\n' % (name, s) for s, name in sorted(shared.items(), key=lambda it: it[1]) if s not in there)


def kt_box(b):
    return 'SceneBox(%.1ff, %.1ff, %.1ff, %.1ff)' % tuple(b)


def kt_part(part, index, spans):
    """One part of a scene (art.py `Scene.part`); [index] maps a layer to its place in the Kotlin list and [spans] are
    those of the sun (art.py `sun_spans`)."""
    layers = ', '.join(str(index[i]) for i in part['layers'] if i in index)
    if part['kind'] == 'Sun':
        return 'sunPart(listOf(%s), %s, listOf(%s))' % (
            layers, kt_box(part['box']), ', '.join('SceneSpan(%df, %df)' % tuple(s) for s in spans))
    return 'ScenePart(ScenePartKind.%s, listOf(%s), %s, %s, %sf)' % (
        part['kind'], layers, kt_box(part['box']), kt_box(part['painted']), _f(part['min_scale']))


def kt_core(scenes_):
    """The core of a sport: the same in every setting, which this checks."""
    first = scenes_[0]

    def boxes(sc):
        return ([sc.person] if sc.person else []) + list(sc.core.values()) + sc.lines

    for sc in scenes_:
        a, b = boxes(sc), boxes(first)
        assert list(sc.core) == list(first.core) and len(a) == len(b) and all(
            abs(p - q) < 0.2 for m, n in zip(a, b) for p, q in zip(m, n)), '%s: another core: %s, %s' % (sc.name, a, b)
    person = kt_box(first.person) if first.person else 'null'
    return 'SceneCore(%s, listOf(%s), listOf(%s))' % (
        person, ', '.join(map(kt_box, first.core.values())), ', '.join(map(kt_box, first.lines)))


def layer_index(sc, start=0, end=None):
    """Layer index in the scene -> index among the layers with a path, from [start] to [end]."""
    index = {}
    for i in range(start, len(sc.layers) if end is None else end):
        if path_d(sc.layers[i][0]):
            index[i] = len(index)
    return index


def kt_scene(sc, fn):
    lines = ['/** %s (%d layers). */' % (sc.name, len(sc.layers)),
             'private fun %s(): ArtScene = ArtScene(' % fn,
             '    width = %sf, height = %sf,' % (sc.w, sc.h),
             '    layers = listOf(']
    for g, paints in sc.layers:
        row = kt_layer(g, paints)
        if row:
            lines.append('        %s,' % row)
    index = layer_index(sc)
    lines += ['    ),', '    parts = listOf(']
    lines += ['        %s,' % kt_part(p, index, sun_spans(sc)) for p in sc.parts]
    lines += ['    ),', ')', '']
    return '\n'.join(lines)
