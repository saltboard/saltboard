# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Sport art for Saltboard (android/docs/design.md "Surf art").

Scenes are lists of filled shapes in a 600 x 216 viewport (header) or 600 x 48 (band). The same data is written
as SVG (previews) and as Kotlin (`SportArtData.kt`), so the previews show exactly what the app draws.
"""
import contextlib
import math
from shapely.geometry import Polygon, MultiPolygon, LineString, Point, box
from shapely.geometry.polygon import orient
from shapely.ops import unary_union
from shapely import affinity

VW, VH = 600, 216
HORIZON = 124
X0, X1 = -420, 1020  # waves and full-bleed shapes extend past the viewport for wide screens


# ------------------------------------------------------------------ paints
def solid(c, a=1.0):
    return ('solid', c, a)


def lin(x0, y0, x1, y1, *stops):
    """stops: (offset, '#RRGGBB', alpha)"""
    return ('lin', x0, y0, x1, y1, list(stops))


# ------------------------------------------------------------------ geometry helpers
def cap(a, b, w):
    return LineString([a, b]).buffer(w / 2, quad_segs=12)


def stroke(pts, w, round_=True):
    return LineString(pts).buffer(w / 2, quad_segs=10 if round_ else 1, cap_style='round' if round_ else 'flat')


def wave_pts(y, amp, lam, phase=0.0, x0=X0, x1=X1, sharp=0.0, step=3.0):
    """Trochoid-ish wave line: sharp 0 = sine, up to ~0.8 = peaked crests (crests point up, y down)."""
    pts = []
    n = int((x1 - x0) / step)
    for i in range(n + 1):
        x = x0 + i * step
        t = 2 * math.pi * x / lam + phase
        s = math.sin(t)
        # peaked crests: push the upper half up and flatten troughs
        v = s if sharp == 0 else (s + sharp * (s ** 3 - s) * -0.5)
        pts.append((x, y - amp * v))
    return pts


def band(y, amp, lam, phase=0.0, bottom=VH + 2, sharp=0.0):
    top = wave_pts(y, amp, lam, phase, sharp=sharp)
    return Polygon(top + [(X1, bottom), (X0, bottom)])


def crest_foam(y, amp, lam, phase=0.0, w=1.6, frac=0.34, x0=X0, x1=X1, sharp=0.0, lift=0.0):
    """Short foam strokes riding on each crest of a wave line."""
    parts = []
    k0 = math.floor((x0 * 2 * math.pi / lam + phase) / (2 * math.pi)) - 1
    k1 = math.ceil((x1 * 2 * math.pi / lam + phase) / (2 * math.pi)) + 1
    for k in range(k0, k1 + 1):
        # crest where sin(t) = 1 -> t = pi/2 + 2 pi k
        tc = math.pi / 2 + 2 * math.pi * k
        xc = (tc - phase) * lam / (2 * math.pi)
        half = frac * lam / 2
        if xc + half < x0 or xc - half > x1:
            continue
        pts = [p for p in wave_pts(y - lift, amp, lam, phase, xc - half, xc + half, sharp=sharp, step=2.0)]
        if len(pts) >= 2:
            parts.append(stroke(pts, w))
    return unary_union(parts)


def board(L, W, nose=0.6, tail=0.75, squash=1.0):
    """Board outline along x (nose at +L/2). nose/tail: 0 = blunt, 1 = pointed."""
    pts = []
    n = 48
    for i in range(n + 1):
        t = i / n
        x = -L / 2 + L * t
        u = 2 * t - 1  # -1 tail .. 1 nose
        e = nose if u > 0 else tail
        p = 2.0 + 2.5 * (1 - e)  # superellipse exponent: larger = blunter
        half = W / 2 * max(0.0, 1 - abs(u) ** p) ** (1 / p * (1.6 if e > 0.5 else 1.0))
        pts.append((x, half * squash))
    top = pts
    bot = [(x, -y) for x, y in pts[::-1]]
    return Polygon(top + bot[1:-1]).buffer(0.4, quad_segs=6)


def place(g, x, y, rot=0.0, s=1.0, flipx=False):
    if flipx:
        g = affinity.scale(g, -1, 1, origin=(0, 0))
    if s != 1:
        g = affinity.scale(g, s, s, origin=(0, 0))
    if rot:
        g = affinity.rotate(g, rot, origin=(0, 0))
    return affinity.translate(g, x, y)


def wave_y(pts, x):
    for (ax, ay), (bx, by) in zip(pts, pts[1:]):
        if ax <= x <= bx:
            t = (x - ax) / (bx - ax) if bx != ax else 0
            return ay + (by - ay) * t
    return pts[-1][1]


def slope_deg(pts, x, dx=4):
    return math.degrees(math.atan2(wave_y(pts, x + dx) - wave_y(pts, x - dx), 2 * dx))


# ------------------------------------------------------------------ palette
# "Barrel Shaka" palette (design.md 7): deep blue -> aqua water, white foam, amber -> coral sunset.
PAL = {
    'light': dict(
        sky=[(0, '#FFF6E8', 1), (0.62, '#FFE2C2', 1), (1, '#FFC9A6', 1)],
        sun=[(0, '#FFC24B', 1), (1, '#FF7A3D', 1)],
        sun_glint='#FFB15A',
        far=[(0, '#8DEBDF', 1), (1, '#38C2C4', 1)],
        w1='#24AFBE', w2='#1494AE', w3='#0B7597', w4='#0A5A86',
        foam='#FFFFFF', foam_a=0.85,
        ink='#0B3550',  # dark lines: ropes, masts
        hull='#FFFFFF', hull_shade='#D5E3EA', stripe='#0A5A86', glass='#7FD6E8',
        deck='#FFFFFF', rail='#0B3550', accent='#FF7A3D', accent2='#FFC24B', accent3='#E8505B',
        under='#06345E',
        sand=[(0, '#F7DDB0', 1), (1, '#E9BE86', 1)], sand2='#DDAE74',
        hill1='#7FD3B8', hill2='#3FB08F', hill3='#1E8C74', mtn='#6E8FB4', mtn2='#4C6F96', snow='#FFFFFF',
        road='#7A8E9C', path='#DDA66A', dash='#FFC24B', palm='#0F5C55', trunk='#9A6A3A', tile='#BDEFF0',
        shadow='#06121F',  # the small shadow under a figure (Scene.shadow)
    ),
    'dark': dict(
        sky=[(0, '#06121F', 1), (0.55, '#0B2A44', 1), (1, '#3A3352', 1)],
        sun=[(0, '#FF9A4A', 1), (1, '#E8505B', 1)],
        sun_glint='#FF8A4A',
        far=[(0, '#1C6F86', 1), (1, '#0E5574', 1)],
        w1='#0D5E7E', w2='#0A4C6E', w3='#073C5E', w4='#052B4E',
        foam='#E8FBFF', foam_a=0.62,
        ink='#CFE6F2',
        hull='#E3EDF2', hull_shade='#9FB6C4', stripe='#2C8FC0', glass='#3FA9C8',
        deck='#EEF6F8', rail='#05223B', accent='#FF8A4A', accent2='#FFC24B', accent3='#F0606A',
        under='#021A30',
        sand=[(0, '#4A3D4A', 1), (1, '#2E2734', 1)], sand2='#3B303D',
        hill1='#1F5F5A', hill2='#174C49', hill3='#103A39', mtn='#2C4766', mtn2='#203752', snow='#D7E9F2',
        road='#1B2731', path='#8C6A4C', dash='#E0A63E', palm='#1F6E61', trunk='#6B4A2E', tile='#1D5D6E',
        shadow='#06121F',
    ),
}


# The opacity of a person in the scene ink (light, dark): every scene script paints figures with it, and
# gen_local_kt.py writes it for the contrast test of a figure on the road.
FIGURE_ALPHA = {'light': 0.95, 'dark': 0.92}


def sun_spans(sc, end=None):
    """Where the centre of the sun of [sc] may stand so that it is seen whole: from x to x, in steps of 4 units. A hill or
    peak in front (any wide shape painted later, up to layer [end]) may rise over at most 0.4 of it and must do so evenly,
    as at a real sunset; more on one side reads as a sun that is cut off."""
    part = next((p for p in sc.parts if p['kind'] == 'Sun'), None)
    if part is None:
        return []
    props = {i for p in sc.parts for i in p['layers']}
    front = unary_union([g for i, (g, _) in enumerate(sc.layers[:end])
                         if i > part['layers'][0] and i not in props and g.bounds[2] - g.bounds[0] > 300])
    x0, y0, x1, y1 = part['box']
    middle, spans = (x0 + x1) / 2, []
    for x in range(20, 581, 4):
        halves = [affinity.translate(part['shape'].intersection(half), x - middle)
                  for half in (box(x0, y0, middle, y1), box(middle, y0, x1, y1))]
        left, right = [h.intersection(front).area / h.area for h in halves]
        if max(left, right) <= 0.4 and abs(left - right) <= 0.1:
            if spans and spans[-1][1] == x - 4:
                spans[-1][1] = x
            else:
                spans.append([x, x])
    return spans


def join(a, b):
    """The bounding box of two bounding boxes; [a] may be None."""
    return b if a is None else (min(a[0], b[0]), min(a[1], b[1]), max(a[2], b[2]), max(a[3], b[3]))


class Scene:
    def __init__(self, name, w=VW, h=VH):
        self.name, self.w, self.h = name, w, h
        self.layers = []  # (geom, {'light': paint, 'dark': paint})
        # The core of the scene: the figure and its gear, always whole in the share image. One bounding box per group
        # (figure, boat, kite, net ...), so that the sun may stand in the free space between them.
        self.core = {}
        self.person = None  # the person alone: what the size of the figure is measured by
        self.lines = []  # boxes along the ropes and kite lines of the core
        # What the share image may move, scale or leave out (`part`): dicts of kind, layers, box and min_scale.
        self.parts = []

    def mark(self, *geoms, group='figure'):
        """Adds geometries to a group of the scene's core."""
        for g in geoms:
            if g is not None and not g.is_empty:
                self.core[group] = join(self.core.get(group), g.bounds)

    def mark_line(self, a, b, n=8):
        """Adds a rope or a kite line from [a] to [b] to the core, as [n] small boxes along it."""
        at = [(a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n) for i in range(n + 1)]
        self.lines += [LineString(p).bounds for p in zip(at, at[1:])]

    def reach(self):
        """The bounding box of the whole core, ropes and lines included."""
        box_ = None
        for b in list(self.core.values()) + self.lines:
            box_ = join(box_, b)
        return box_

    @contextlib.contextmanager
    def part(self, kind, whole=None, min_scale=1.0):
        """Everything painted inside the block is one part of the scene that is not its core (docs/ux-art.md 7.6):

        - 'Prop' (palm, tree, buoy, lighthouse): moves sideways to where it is whole, shrinks to [min_scale], or goes
        - 'Landmark' (summit flag, glass wall): stays where it is, and goes when there is no room for it
        - 'Scenery' (the small trees of a row): stays where it is, and goes when an edge would cut it
        - 'Window': stays, and goes when the text panel would hide a piece of it

        [whole] is the geometry that must be whole; by default all that is painted."""
        n = len(self.layers)
        yield
        layers = list(range(n, len(self.layers)))
        bounds = whole.bounds if whole is not None else None
        painted = unary_union([self.layers[i][0] for i in layers]).bounds
        self.parts.append(dict(kind=kind, layers=layers, box=bounds or painted, painted=painted, min_scale=min_scale))

    def sun(self, g):
        """Marks the layer painted last as the sun [g]; `sun_layer` adds the reflection."""
        self.parts.append(dict(kind='Sun', layers=[len(self.layers) - 1], box=g.bounds, painted=g.bounds,
                               min_scale=1.0, shape=g))

    def sun_layer(self):
        """Marks the layer painted last as the sun's reflection: it stays under the sun."""
        next(p for p in self.parts if p['kind'] == 'Sun')['layers'].append(len(self.layers) - 1)

    def add(self, g, light, dark=None):
        if g is None or g.is_empty:
            return
        self.layers.append((g, {'light': light, 'dark': dark or light}))

    def addp(self, g, key, a=1.0, a_dark=None):
        """Paint from the palette key (same key in light and dark)."""
        self.add(g, solid(PAL['light'][key], a), solid(PAL['dark'][key], a if a_dark is None else a_dark))

    def shadow(self, g):
        """The small flat shadow under a figure (runner.runner_shadow, figures.bike_shadow): part of the core, painted
        before the figure. A fixed deep blue rather than the ink, which is light in the dark theme."""
        self.addp(g, 'shadow', 0.22, 0.40)
        self.mark(g)

    def figure(self, g):
        """A person (figures.py) in the scene ink at FIGURE_ALPHA; part of the core."""
        self.person = join(self.person, g.bounds)
        self.addp(g, 'ink', FIGURE_ALPHA['light'], FIGURE_ALPHA['dark'])
        self.mark(g)


def add_sky_sea(sc, sun_x=470, sun_r=30, glint=True):
    """Sky, sun and far sea."""
    L, D = PAL['light'], PAL['dark']
    sky = box(X0, -2, X1, HORIZON + 1)
    sc.add(sky, lin(0, 0, 0, HORIZON, *L['sky']), lin(0, 0, 0, HORIZON, *D['sky']))
    if sun_x is not None:
        sun = Point(sun_x, HORIZON + 2).buffer(sun_r, quad_segs=24).intersection(box(X0, -2, X1, HORIZON))
        sc.add(sun, lin(0, HORIZON - sun_r, 0, HORIZON, *[(0, L['sun'][0][1], 1), (1, L['sun'][1][1], 1)]),
               lin(0, HORIZON - sun_r, 0, HORIZON, *[(0, D['sun'][0][1], 1), (1, D['sun'][1][1], 1)]))
        sc.sun(sun)
    sea = box(X0, HORIZON, X1, VH + 2)
    sc.add(sea, lin(0, HORIZON, 0, VH, *L['far']), lin(0, HORIZON, 0, VH, *D['far']))
    if sun_x is not None and glint:
        # sun glints: short horizontal dashes under the sun, shrinking toward the viewer
        g = []
        for i, (dy, half) in enumerate([(5, 22), (10, 16), (15, 11), (20, 7)]):
            off = (-1) ** i * 3
            g.append(stroke([(sun_x - half + off, HORIZON + dy), (sun_x + half + off, HORIZON + dy)], 1.8))
        sc.add(unary_union(g), solid(L['sun_glint'], 0.8), solid(D['sun_glint'], 0.55))
        sc.sun_layer()


# ------------------------------------------------------------------ the run scene's road
# The run scenes (tropical and every local setting) share one road: it comes in from the left foreground and bends away
# to a vanishing point under the sun on the right, so the side-on runner, facing right, runs along it. It stays above
# the scene's bottom row (see `check_bottom_row`).
RUN_SUN_X = 452
RUN_ROAD_VP = (RUN_SUN_X, 138)
RUN_ROAD_BEND = ((420, 170), (330, 198), (150, 198))  # the other three control points of the cubic centre line
RUN_ROAD_Y = 198  # the near band, straight from the end of the bend out through the left edge
RUN_ROAD_HW = 14.0  # half-width of the near band
RUN_RUNNER = (270, 199, 44)  # the runner's feet (x, y) and height: in the near lane, clear of the kerb (`check_feet`)


def run_road_centre(n=40):
    """The road's centre line: (x, y, t) samples of the bend from the vanishing point (t 0) to the near band (t 1)."""
    (x0, y0), ((x1, y1), (x2, y2), (x3, y3)) = RUN_ROAD_VP, RUN_ROAD_BEND
    pts = []
    for i in range(n + 1):
        t = i / n
        a, b, c, d = (1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t ** 3
        pts.append((a * x0 + b * x1 + c * x2 + d * x3, a * y0 + b * y1 + c * y2 + d * y3, t))
    return pts


def run_road(sc, winter=False):
    """Paints the run road on [sc]: asphalt (`road`), kerbs along both edges (`deck`; snow banks in winter) and amber
    centre dashes (`dash`). The half-width grows along the bend's normal, 1.5 at the vanishing point to 14 on the
    near band. Returns the asphalt, for `runner.add_runner`."""
    mid = run_road_centre()
    near, far = [], []
    for i, (x, y, t) in enumerate(mid):
        ax, ay = mid[max(i - 1, 0)][:2]
        bx, by = mid[min(i + 1, len(mid) - 1)][:2]
        dx, dy = bx - ax, by - ay
        ln = math.hypot(dx, dy)
        nx, ny = dy / ln, -dx / ln  # the normal towards the viewer (down on the near band)
        hw = 1.5 + (RUN_ROAD_HW - 1.5) * t ** 1.3
        near.append((x + nx * hw, y + ny * hw))
        far.append((x - nx * hw, y - ny * hw))
    near.append((X0, RUN_ROAD_Y + RUN_ROAD_HW))
    far.append((X0, RUN_ROAD_Y - RUN_ROAD_HW))
    road = Polygon(far + near[::-1]).buffer(0)
    sc.addp(road, 'road')
    if winter:
        sc.addp(unary_union([stroke(near, 2.4), stroke(far, 2.4)]), 'snow', 0.95, 0.85)
    else:
        sc.addp(unary_union([stroke(near, 1.4), stroke(far, 1.4)]), 'deck', 0.55, 0.25)
    xy = [(x, y) for x, y, _ in mid]
    dashes = [stroke(xy[i:i + 2], 0.6 + 1.2 * mid[i][2]) for i in range(0, len(mid) - 1, 3)]
    # The near band continues the bike road's pattern: 14 long every 34.
    x = mid[-1][0] - 20
    while x > X0:
        dashes.append(stroke([(max(x - 14, X0), RUN_ROAD_Y), (x, RUN_ROAD_Y)], 1.8))
        x -= 34
    sc.addp(unary_union(dashes), 'dash', 0.95)
    return road


def check_bottom_row(sc):
    """Fails generation when a layer of [sc] touches the scene's bottom row without covering it across the whole
    width. The share image stretches that row (SportArtBackdrop) down to the image's bottom, so a shape that only
    partly covers it becomes a column with a corner below the scene."""
    row = box(X0, VH - 0.5, X1, VH + 2)
    for i, (g, _) in enumerate(sc.layers):
        part = g.intersection(row)
        if part.is_empty or part.area < 1e-6:
            continue
        assert row.difference(g).area < 1e-3, '%s: layer %d touches the bottom row at x %.1f..%.1f' % (
            sc.name, i, part.bounds[0], part.bounds[2])


FOOT_MARGIN = 2.0  # how far inside its surface a sole stands: past the kerb or snow bank (at most 1.2 wide inside)


def check_feet(sc, surface, feet):
    """Fails generation when a sole of [feet] (foot shapes) is not on [surface] (road, path, track) with FOOT_MARGIN to
    its edges. The sole is the lowest 0.5 of a foot."""
    inside = surface.buffer(-FOOT_MARGIN)
    for foot in feet:
        x0, _, x1, y1 = foot.bounds
        sole = foot.intersection(box(x0, y1 - 0.5, x1, y1))
        assert inside.contains(sole), '%s: the foot at x %.1f..%.1f, y %.1f is not on its surface' % (
            sc.name, x0, x1, y1)


def add_swell(sc, rows=None, skip=()):
    """Layered near-water bands with foam on the crests."""
    rows = rows or [
        ('w1', 146, 2.6, 64, 0.3),
        ('w2', 166, 3.4, 86, 1.7),
        ('w3', 186, 4.2, 108, 0.9),
        ('w4', 204, 4.8, 132, 2.4),
    ]
    for key, y, amp, lam, ph in rows:
        if key in skip:
            continue
        sc.addp(band(y, amp, lam, ph), key)
        sc.addp(crest_foam(y, amp, lam, ph, w=1.5, frac=0.32, lift=0.6), 'foam', PAL['light']['foam_a'] * 0.7,
                PAL['dark']['foam_a'] * 0.7)
