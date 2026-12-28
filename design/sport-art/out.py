# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Writers: SVG previews and Kotlin data."""
import hashlib
import io
import math
import re
from collections import Counter
from shapely.geometry import Polygon, MultiPolygon, GeometryCollection
from shapely.geometry.polygon import orient
import cairosvg
from art import CONTOUR, PAL, SKY_LIGHT, THEMES, cloud_spans, light_spans
from PIL import Image

PREC = 1


def _ring(coords):
    """A ring without the points that the rounding makes equal; nothing for one that is only a line or a dot then."""
    pts = ['%s,%s' % (_f(x), _f(y)) for x, y in coords]
    pts = [p for p, after in zip(pts, pts[1:]) if p != after]
    return 'M' + 'L'.join(pts) + 'Z' if len(set(pts)) > 2 else ''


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


# ------------------------------------------------------------------ curves
# The points of an outline lie on the shape that was drawn; the app joins them by curves (`core/ui/art/SceneOutline.kt`), and so
# do the previews. The two have to agree.
CORNER = 40.0  # degrees: an outline that turns more at a point has a corner there
# Units: an edge that a curve would leave by more is a straight one, such as that of an arm. More for the landscape, shapes at least
# LARGE wide, whose points are farther from each other (`settings.SIMPLIFY`).
BULGE, LARGE, LARGE_BULGE = 0.2, 150, 0.6


def _directions(pts):
    """For each edge of the closed ring [pts] the directions (radians) of the curve at its start and at its end, None for a corner."""
    n = len(pts)
    bulge = LARGE_BULGE if max(x for x, _ in pts) - min(x for x, _ in pts) >= LARGE else BULGE
    edge = [(pts[(i + 1) % n][0] - pts[i][0], pts[(i + 1) % n][1] - pts[i][1]) for i in range(n)]
    length = [math.hypot(*e) for e in edge]
    way = [math.atan2(e[1], e[0]) for e in edge]
    start, end = [None] * n, [None] * n
    for i in range(n):
        before, after = length[i - 1], length[i]
        turn = (way[i] - way[i - 1] + math.pi) % (2 * math.pi) - math.pi
        if not before or not after or abs(turn) > math.radians(CORNER):
            continue
        # The circle through the three points turns by the share of each edge on it.
        off = turn * before / (before + after)
        a, b = abs(off) * before / 4 <= bulge, abs(turn - off) * after / 4 <= bulge
        if a and b:
            end[i - 1] = start[i] = way[i - 1] + off
        elif a:
            end[i - 1] = way[i] if abs(turn) * before / 4 <= bulge else None
        elif b:
            start[i] = way[i - 1] if abs(turn) * after / 4 <= bulge else None
    # Up to a corner the curve runs on as an arc.
    return [(2 * w - e if s is None else s, 2 * w - s if e is None else e, ln, w, False) if s is not None or e is not None else (w, w, ln, w, True)
            for s, e, ln, w in zip(start, end, length, way)]


def curved(d):
    """The path [d] of `path_d` with curves through its points."""
    out = ''
    for ring in d.split('Z')[:-1]:
        pts = [tuple(map(float, p.split(','))) for p in ring[1:].split('L')]
        out += 'M%g,%g' % pts[0]
        for (x0, y0), (x1, y1), (a, b, length, way, straight) in zip(pts, pts[1:] + pts[:1], _directions(pts)):
            if straight:
                out += 'L%g,%g' % (x1, y1)
                continue
            u, v = [length / (3 * math.cos((t - way) / 2) ** 2) for t in (a, b)]
            out += 'C%.3f,%.3f %.3f,%.3f %g,%g' % (x0 + math.cos(a) * u, y0 + math.sin(a) * u, x1 - math.cos(b) * v, y1 - math.sin(b) * v, x1, y1)
        out += 'Z'
    return out


def _hex(c):
    return c.lstrip('#').upper()


def svg_paint(paint, gid, defs):
    if paint[0] == 'solid':
        return 'fill="%s" fill-opacity="%.3f"' % (paint[1], paint[2])
    if paint[0] == 'outlined':
        return 'fill="%s"' % paint[1]
    kind, x0, y0, x1, y1, stops = paint[:6]
    st = ''.join('<stop offset="%s" stop-color="%s" stop-opacity="%.3f"/>' % (o, c, a) for o, c, a in stops)
    if kind == 'rad':
        defs.append('<radialGradient id="%s" gradientUnits="userSpaceOnUse" cx="0" cy="0" r="1" gradientTransform="translate(%s %s) rotate(%s) scale(%s %s)">%s'
                    '</radialGradient>' % (gid, x0, y0, paint[6], x1, y1, st))
        return 'fill="url(#%s)"' % gid
    defs.append('<linearGradient id="%s" gradientUnits="userSpaceOnUse" x1="%s" y1="%s" x2="%s" y2="%s">%s</linearGradient>'
                % (gid, x0, y0, x1, y1, st))
    return 'fill="url(#%s)"' % gid


def scene_svg_body(sc, theme, prefix='g'):
    defs, body = [], []
    for i, (g, paints) in enumerate(sc.layers):
        d = path_d(g) if paints[theme] else ''
        if not d:
            continue
        attr = svg_paint(paints[theme], '%s%d%s' % (prefix, i, theme), defs)
        if paints[theme][0] == 'outlined':
            body.append('<path d="%s" fill="none" stroke="%s" stroke-width="%s" stroke-linejoin="round"/>' % (curved(d), PAL[theme]['ink'], CONTOUR))
        body.append('<path d="%s" %s/>' % (curved(d), attr))
    return '<defs>%s</defs>%s' % (''.join(defs), ''.join(body))


def render_png(svg, w, h):
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=w, output_height=h)
    return Image.open(io.BytesIO(png)).convert('RGBA')


def save_sheet(img, path):
    """Writes the preview sheet [img] to [path] with the ending of its format: half as large and in WebP, a tenth of the bytes of a PNG, as every change
    of a scene writes its sheets anew."""
    path += '.webp'
    img.convert('RGB').resize((img.width // 2, img.height // 2), Image.Resampling.LANCZOS).save(path, quality=60, method=6)
    print('wrote', path)


# ------------------------------------------------------------------ Kotlin
def kt_paint(p):
    if p is None:
        return 'null'
    if p[0] == 'solid':
        a = round(p[2] * 255)
        return 'S(0x%02X%s)' % (a, _hex(p[1]))
    if p[0] == 'outlined':
        return 'O(0xFF%s)' % _hex(p[1])
    kind, x0, y0, x1, y1, stops = p[:6]
    st = ', '.join('%sf to 0x%02X%s' % (_f(o) if o not in (0, 1) else int(o), round(a * 255), _hex(c)) for o, c, a in stops)
    if kind == 'rad':
        return 'R(%sf, %sf, %sf, %sf, %sf, %s)' % (_f(x0), _f(y0), _f(x1), _f(y1), _f(p[6]), st)
    return 'G(%sf, %sf, %sf, %sf, %s)' % (_f(x0), _f(y0), _f(x1), _f(y1), st)


KT_IMPORTS = '\n'.join('import io.github.saltboard.core.ui.art.ScenePartKind.%s' % kind for kind in ('Headlamp', 'Lamp', 'Landmark', 'Prop', 'Scenery', 'Window'))

# The functions that the rows of each generated file are written with.
KT_HELPERS = '''/** The outline [shape] (rings of relative steps, which the fill closes) from its first point ([x], [y]), with its paint under the low sun, the high sun and the moon. */
private fun A(x: Float, y: Float, shape: String, light: ArtPaint?, day: ArtPaint?, dark: ArtPaint?) = ArtLayer("M$x,$y$shape", light, dark, day)

/** An outline with one paint under both suns. */
private fun L(x: Float, y: Float, shape: String, light: ArtPaint, dark: ArtPaint) = A(x, y, shape, light, light, dark)

/** An outline that is there under both suns only. */
private fun D(x: Float, y: Float, shape: String, light: ArtPaint) = A(x, y, shape, light, light, null)

/** An outline that is there under the low sun only. */
private fun E(x: Float, y: Float, shape: String, light: ArtPaint) = A(x, y, shape, light, null, null)

/** An outline that is there under the high sun only. */
private fun H(x: Float, y: Float, shape: String, day: ArtPaint) = A(x, y, shape, null, day, null)

/** An outline that is there at night only. */
private fun N(x: Float, y: Float, shape: String, dark: ArtPaint) = A(x, y, shape, null, null, dark)

private fun S(argb: Long) = ArtPaint.Solid(argb)

private fun O(argb: Long) = ArtPaint.Outlined(argb)

private fun G(x0: Float, y0: Float, x1: Float, y1: Float, vararg stops: Pair<Float, Long>) = ArtPaint.Linear(x0, y0, x1, y1, stops.toList())

/** A box from its left, top, right and bottom edge. */
private fun B(left: Float, top: Float, right: Float, bottom: Float) = SceneBox(left, top, right, bottom)

private fun V(from: Float, to: Float) = SceneSpan(from, to)

/** The part of the [layers] in [box]. */
private fun Q(kind: ScenePartKind, minScale: Float, box: SceneBox, vararg layers: Int) = ScenePart(kind, layers.asList(), box, box, minScale)

/** The part of the [layers] that has to stay in [spans]. */
private fun Q(kind: ScenePartKind, minScale: Float, box: SceneBox, painted: SceneBox, spans: List<SceneSpan>, vararg layers: Int) =
    ScenePart(kind, layers.asList(), box, painted, minScale, spans)

/** The part of the [layers], painted in a larger box than the one that has to be whole. */
private fun Q(kind: ScenePartKind, minScale: Float, box: SceneBox, painted: SceneBox, vararg layers: Int) =
    ScenePart(kind, layers.asList(), box, painted, minScale)

private fun R(x: Float, y: Float, rx: Float, ry: Float, turn: Float, vararg stops: Pair<Float, Long>) = ArtPaint.Radial(x, y, rx, ry, turn, stops.toList())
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
    light, day, dark = [paints[t] for t in THEMES]
    if light == day:
        name, shown = ('L' if dark else 'D', (light, dark)) if light else ('N', (dark,))
    elif not light and not dark:
        name, shown = 'H', (day,)
    elif not day and not dark:
        name, shown = 'E', (light,)
    else:
        return 'A(%sf, %sf, "%s", %s)' % (_f(x), _f(y), steps, ', '.join(kt_paint(p) for p in (light, day, dark)))
    return '%s(%sf, %sf, "%s", %s)' % (name, _f(x), _f(y), steps, ', '.join(kt_paint(p) for p in shown if p))


def share(paths):
    """Writes every shape and every layer that several scenes draw only once in the generated Kotlin files [paths]: a shape, which may
    stand anywhere, as a constant, and a layer that returns in the same place and paint, such as a figure in each setting, as a
    function, both in the first file that has them. The names come from the content, so a change leaves the other names alone. The
    last writer calls it, when all files are fresh."""
    files = {}
    for path in paths:
        with open(path) as f:
            files[path] = f.read()
        assert 'const val P_' not in files[path], 'run the three writers one after the other (README.md)'
    _write_once(files, r'"(l[-\d., lm]+)"', 'P_', 'internal const val %s = "%s"', '%s')
    _write_once(files, r'(?m)(?<=^        )([ALDEHN]\(.{60,}\))(?=,$)', 'l_', 'internal fun %s() = %s', '%s()')
    for path, text in files.items():
        with open(path, 'w') as f:
            f.write(text)


def _write_once(files, pattern, prefix, definition, use):
    """Replaces what [pattern] finds more than once in the [files] by its name and defines it in the first file that has it."""
    pattern = re.compile(pattern)
    found = Counter(m[1] for text in files.values() for m in pattern.finditer(text))
    names = {what: prefix + hashlib.sha256(what.encode()).hexdigest()[:8] for what, n in found.items() if n > 1}
    assert len(set(names.values())) == len(names), 'two shapes with one name'
    there = set()
    for path, text in files.items():
        mine = {m[1] for m in pattern.finditer(text) if m[1] in names} - there
        there |= mine
        text = pattern.sub(lambda m: use % names[m[1]] if m[1] in names else m[0], text)
        files[path] = text.rstrip('\n') + '\n\n' + ''.join(definition % (names[w], w) + '\n' for w in sorted(mine, key=names.get))


def kt_box(b):
    return 'B(%sf, %sf, %sf, %sf)' % tuple(map(_f, b))


def kt_spans(spans):
    return ', '.join('V(%df, %df)' % tuple(s) for s in spans)


def all_spans(sc, end=None):
    """Kind -> the places of the low sun, the high sun and the moon (art.py `light_spans`), and box -> those of each cloud."""
    spans = {kind: light_spans(sc, theme, end) for theme, (kind, _) in SKY_LIGHT.items()}
    for part in sc.parts:
        if part['kind'] == 'Cloud':
            spans[part['box']] = cloud_spans(sc, part, end)
    return spans


def kt_part(part, index, spans):
    """One part of a scene (art.py `Scene.part`); [index] maps a layer to its place in the Kotlin list and [spans] are
    those of the lights of the sky by their kind (`all_spans`)."""
    layers = ', '.join(str(index[i]) for i in part['layers'] if i in index)
    if part['kind'] in spans:
        return '%sPart(listOf(%s), %s, listOf(%s))' % (part['kind'][0].lower() + part['kind'][1:], layers, kt_box(part['box']), kt_spans(spans[part['kind']]))
    if part['kind'] == 'Cloud':
        return 'cloudPart(%s, %s, listOf(%s))' % (layers, kt_box(part['box']), kt_spans(spans[part['box']]))
    if 'on' in part:
        return 'Q(%s, %sf, %s, %s, listOf(%s), %s)' % (part['kind'], _f(part['min_scale']), kt_box(part['box']), kt_box(part['painted']), kt_spans(part['on']), layers)
    boxes = [kt_box(part['box'])] + [kt_box(part['painted'])] * (kt_box(part['painted']) != kt_box(part['box']))
    return 'Q(%s, %sf, %s, %s)' % (part['kind'], _f(part['min_scale']), ', '.join(boxes), layers)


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
    index, spans = layer_index(sc), all_spans(sc)
    lines += ['    ),', '    parts = listOf(']
    lines += ['        %s,' % kt_part(p, index, spans) for p in sc.parts]
    lines += ['    ),', ')', '']
    return '\n'.join(lines)
