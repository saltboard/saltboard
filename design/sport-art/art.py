# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Sport art for Saltboard (android/docs/design.md "Surf art").

Scenes are lists of filled shapes in a 600 x 216 viewport (header) or 600 x 48 (band). The same data is written
as SVG (previews) and as Kotlin (`SportArtData.kt`), so the previews show exactly what the app draws.
"""
import contextlib
import functools
import math
from shapely.geometry import Polygon, LineString, Point, box
from shapely.ops import unary_union
from shapely import affinity

VW, VH = 600, 216
HORIZON = 124
X0, X1 = -420, 1020  # waves and full-bleed shapes extend past the viewport for wide screens


# ------------------------------------------------------------------ paints
def solid(c, a=1.0):
    return ('solid', c, a)


CONTOUR = 1.5  # units: the width of the line around a shape, half of which shows


def outlined(c):
    """The colour [c] with a contour in the ink of the figure."""
    return ('outlined', c, 1.0)


def lin(x0, y0, x1, y1, *stops):
    """stops: (offset, '#RRGGBB', alpha)"""
    return ('lin', x0, y0, x1, y1, list(stops))


def rad(x, y, rx, ry, *stops, turn=0.0):
    """Light around (x, y) that fades out to an oval of the half axes rx and ry, turned by [turn] degrees; stops as in `lin`."""
    return ('rad', x, y, rx, ry, list(stops), turn)


# ------------------------------------------------------------------ geometry helpers
def cap(a, b, w):
    return LineString([a, b]).buffer(w / 2, quad_segs=12)


def arc(at, start, end, n):
    """[n] + 1 points of the curve [at](degrees) from [start] to [end]. The data holds whole tenths, and on a small circle that rounding
    is a visible dent, so between the ends each point is the one near its place where the curve passes closest to the grid."""
    def off(t):
        x, y = at(t)
        return math.hypot(x - round(x, 1), y - round(y, 1))

    step = (end - start) / n
    ts = [start] + [min((start + step * (i + d / 100) for d in range(-25, 26)), key=off) for i in range(1, n)] + [end]
    return [tuple(round(v, 1) for v in at(t)) for t in ts]


def disc(x, y, r):
    """A circle that stays round in the data; its middle (x, y) lies on the grid of whole tenths."""
    n = max(10, math.ceil(180 / math.degrees(math.acos(1 - 0.1 / r))))
    return Polygon(arc(lambda t: (x + r * math.cos(math.radians(t)), y + r * math.sin(math.radians(t))), 0, 360, n)[:-1])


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
        sail='#E8505B', sail2='#FF7A3D', sail3='#FFC24B',  # the cloth of a sail and a wing; at night it is dimmer where the rider stands before it (sail2)
        sand=[(0, '#F7DDB0', 1), (1, '#E9BE86', 1)], sand2='#DDAE74',
        hill1='#7FD3B8', hill2='#3FB08F', hill3='#1E8C74', snow='#FFFFFF',
        road='#7A8E9C', path='#DDA66A', dash='#FFC24B', palm='#17766A', palm2='#0F5A54', trunk='#9A6A3A', trunk2='#7A522C',
        shadow='#06121F',  # the small shadow under a figure (Scene.shadow)
    ),
    'dark': dict(
        # The night: the light of the moon is blue, and what it falls on keeps little of its own colour.
        sky=[(0, '#0A1434', 1), (0.6, '#1A2C5E', 1), (1, '#484482', 1)],
        far=[(0, '#2B6A96', 1), (1, '#17466F', 1)],
        w1='#1D5580', w2='#17446D', w3='#113459', w4='#0B2546',
        foam='#CFE0F4', foam_a=0.55,
        ink='#CFE6F2',
        hull='#E3EDF2', hull_shade='#9FB6C4', stripe='#2C8FC0', glass='#2C6C94',
        deck='#EEF6F8', rail='#05223B', accent='#FF8F52', accent2='#FFC24B', accent3='#FF8A90',
        sail='#EE7480', sail2='#CC5A2E', sail3='#EDB04A',
        sand=[(0, '#4C5078', 1), (1, '#33375A', 1)], sand2='#3B3F64',
        hill1='#24506B', hill2='#1A3F58', hill3='#122F45', snow='#C4D6EE',
        road='#232C45', path='#5C5060', dash='#C9A35A', palm='#22705F', palm2='#174F4C', trunk='#6A5346', trunk2='#4A3B3A',
        shadow='#06121F',
    ),
}
# The day: the colours of the evening under the clear sky of the Steps card's day, whose sun stands high (sky.py), on brighter water. What a
# person rides or wears has a thin dark contour (`outlined`), as its bright colours are too close to those of the day.
DAY_SKY = [(0, '#58B9EE', 1), (0.6, '#93D5F6', 1), (1, '#D3F0FA', 1)]
PAL['day'] = dict(PAL['light'], sky=DAY_SKY, w1='#2DB6C8', w2='#24A3BD', w3='#1C93B1', w4='#1A87A9')

THEMES = ('light', 'day', 'dark')  # the three lights of a scene: the low sun, the high sun and the moon


def by_light(paint):
    """The paint that [paint] makes of the palette of each light, in the order that `Scene.add` takes."""
    return [paint(PAL[theme]) for theme in ('light', 'dark', 'day')]


def opaque(paint, least=1.0):
    """Whether [paint] covers what is behind it: its opacity is [least] or more everywhere. None is a layer that is not there."""
    if paint is None:
        return False
    return paint[2] >= least if paint[0] in ('solid', 'outlined') else all(a >= least for _, _, a in paint[5])


SEEN_THROUGH = 0.8  # a layer less opaque than this in one theme, such as a fence or haze, does not hide the sun


BESIDE_TOWERS = 3  # how far a light of the sky stands from the high buildings beside its gap (`Scene.gaps`)

# The light that a scene is under, by the theme of its paints: what shines in the sky then, and how much of it the land may hide.
SKY_LIGHT = {'light': ('Sun', 0.4), 'day': ('HighSun', 0.0), 'dark': ('Moon', 0.0)}


def light_spans(sc, theme, end=None):
    """Where the centre of the low sun ([theme] 'light'), the high sun ('day') or the moon ('dark') of [sc] may stand so that it is seen
    whole: from x to x, in steps of 4 units. A hill or peak in front (any wide shape painted later, up to layer [end]) may rise over at
    most 0.4 of the low sun and must do so evenly, as at a real sunset; more on one side reads as a sun that is cut off. The high sun and
    the moon stand higher, and nothing hides them; in a scene with a lit side they also stay on their side of the figure. What one sees through (`SEEN_THROUGH`) does not count."""
    kind, most = SKY_LIGHT[theme]
    part = next((p for p in sc.parts if p['kind'] == kind), None)
    if part is None:
        return []
    x0, _, x1, _ = part['box']
    side = (20, 580) if theme == 'light' or not sc.lit else (20, 280) if (x0 + x1) / 2 < 300 else (320, 580)
    spans = free_spans(sc, part, theme, most, side, end)
    room = (x1 - x0) / 2 + BESIDE_TOWERS
    return [[max(a, c + room), min(b, d - room)] for a, b in spans for c, d in sc.gaps if max(a, c + room) <= min(b, d - room)] if sc.gaps else spans


def cloud_spans(sc, part, end=None):
    """Where the centre of the cloud [part] of [sc] may stand so that no hill or peak hides any of it, as in `light_spans`."""
    return free_spans(sc, part, 'day', 0.0, (20, 580), end)


def free_spans(sc, part, theme, most, side, end):
    """The places from [side] to [side] where the land in front hides at most the share [most] of [part] under the light [theme]."""
    props = {i for p in sc.parts for i in p['layers']}
    before = tuple(i for i, (g, paints) in enumerate(sc.layers[:end])
                   if i > part['layers'][0] and i not in props and g.bounds[2] - g.bounds[0] > 300
                   and paints[theme] and all(p is None or opaque(p, SEEN_THROUGH) for p in paints.values()))
    if before not in sc.fronts:
        sc.fronts[before] = unary_union([sc.layers[i][0] for i in before])
    front = sc.fronts[before]
    x0, y0, x1, y1 = part['box']
    middle, spans = (x0 + x1) / 2, []
    for x in range(side[0], side[1] + 1, 4):
        halves = [affinity.translate(part['shape'].intersection(half), x - middle)
                  for half in (box(x0, y0, middle, y1), box(middle, y0, x1, y1))]
        left, right = [h.intersection(front).area / h.area for h in halves]
        if max(left, right) <= most and abs(left - right) <= 0.1:
            if spans and spans[-1][1] == x - 4:
                spans[-1][1] = x
            else:
                spans.append([x, x])
    return spans


# How far an outline may leave the drawn one when points are dropped: the round outlines of people, gear and props are kept finer
# than those of the landscape, the water and its foam.
FINE, COARSE = 0.05, 0.12


def join(a, b):
    """The bounding box of two bounding boxes; [a] may be None."""
    return b if a is None else (min(a[0], b[0]), min(a[1], b[1]), max(a[2], b[2]), max(a[3], b[3]))


class Scene:
    def __init__(self, name, w=VW, h=VH):
        self.name, self.w, self.h = name, w, h
        self.sky_key = name  # picks the clouds of the day (`sky.clouds`); the scenes that share an environment have the same
        self.layers = []  # (geom, {'light': paint, 'dark': paint})
        # The core of the scene: the figure and its gear, always whole in the share image. One bounding box per group
        # (figure, boat, kite, net ...), so that the sun may stand in the free space between them.
        self.core = {}
        self.person = None  # the person alone: what the size of the figure is measured by
        self.lines = []  # boxes along the ropes and kite lines of the core
        # What the share image may move, scale or leave out (`part`): dicts of kind, layers, box and min_scale.
        self.parts = []
        self.themes = THEMES  # the lights in which what is painted now is there (`only`)
        self.gaps = ()  # where the land is so low that a sun or a moon stands in open sky, beside a skyline (`light_spans`); empty = everywhere
        self.lit = False  # whether what stands in the scene has a side to the light and one in the shade (land scenes)
        self.exact = False  # whether the points of what is painted now are kept as they are (`exactly`)
        self.loose = set()  # layers of a part that need not be whole: the shadow of a tree and the snow at its foot
        self.fronts = {}  # what `free_spans` has joined, by the numbers of the layers
        self.fine = False  # whether what is painted now keeps the FINE outline

    @contextlib.contextmanager
    def finely(self):
        """What is painted inside the block keeps the FINE outline."""
        before, self.fine = self.fine, True
        yield
        self.fine = before

    @contextlib.contextmanager
    def exactly(self):
        """What is painted inside the block keeps all its points: round shapes whose points are chosen for the grid (`arc`)."""
        self.exact = True
        yield
        self.exact = False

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

        - 'Prop' (palm, tree, rock, buoy): moves sideways to where it is whole, shrinks to [min_scale], or goes
        - 'Lamp' (street lamp, floodlight): moves a little sideways to where it is whole, or goes
        - 'Headlamp' (a lamp on the forehead and its beam): stays, only in an image without the moon and a 'Lamp'
        - 'Landmark' (summit flag, glass wall): stays where it is, and goes when there is no room for it
        - 'Scenery' (the small trees of a row): stays where it is, and goes when an edge would cut it
        - 'Window': stays, and goes when the text panel would hide a piece of it

        [whole] is the geometry that must be whole; by default all that is painted but the [loose] layers."""
        n = len(self.layers)
        with self.finely() if kind in ('Prop', 'Landmark') else contextlib.nullcontext():
            yield
        layers = list(range(n, len(self.layers)))
        bounds = whole.bounds if whole is not None else None
        painted = functools.reduce(join, [self.layers[i][0].bounds for i in layers])
        if self.loose.intersection(layers) and not bounds:
            bounds = functools.reduce(join, [self.layers[i][0].bounds for i in layers if i not in self.loose])
        self.parts.append(dict(kind=kind, layers=layers, box=bounds or painted, painted=painted, min_scale=min_scale))

    @contextlib.contextmanager
    def only(self, *themes):
        """What is painted inside the block is there in these lights only: 'light' under the low sun, 'day' under the high sun, 'dark' under
        the moon."""
        assert self.themes == THEMES, '%s: one light inside another' % self.name
        self.themes = themes
        yield
        self.themes = THEMES

    def sky_light(self, kind, g, layers=1, room=None):
        """Marks the last [layers] as the 'Sun', the 'HighSun' or the 'Moon', whose disc is [g]; `reflected` adds the reflection. [room]: what has to be
        whole in the image, by default the disc."""
        n = len(self.layers)
        whole = (room or g).bounds
        self.parts.append(dict(kind=kind, layers=list(range(n - layers, n)), box=whole, painted=whole, min_scale=1.0, shape=g))

    def reflected(self, kind):
        """Marks the layer painted last as the reflection of the 'Sun', the 'HighSun' or the 'Moon': it stays under it."""
        next(p for p in self.parts if p['kind'] == kind)['layers'].append(len(self.layers) - 1)

    def add(self, g, light, dark=None, day=None):
        """Paints [g] under each light; without a [dark] or a [day] paint as under the low sun."""
        if g is None or g.is_empty:
            return
        if not self.exact:
            g = g.simplify(FINE if self.fine else COARSE, preserve_topology=True)
        paints = {'light': light, 'day': day or light, 'dark': dark or light}
        self.layers.append((g, {t: paints[t] if t in self.themes else None for t in THEMES}))

    def addp(self, g, key, a=1.0, a_dark=None):
        """Paint from the palette key (the same key in every light)."""
        self.add(g, solid(PAL['light'][key], a), solid(PAL['dark'][key], a if a_dark is None else a_dark), solid(PAL['day'][key], a))

    def shadow(self, g):
        """The small flat shadow under a figure (land_figures.shadow, bikes.bike_shadow): part of the core, painted
        before the figure. A fixed deep blue rather than the ink, which is light in the dark theme."""
        self.addp(g, 'shadow', 0.22, 0.40)
        self.mark(g)

    def piece(self, g, key):
        """Something that a person rides, holds or wears in the bright colour [key], by day with a contour (`outlined`)."""
        self.add(g, solid(PAL['light'][key]), solid(PAL['dark'][key]), outlined(PAL['day'][key]))

    def gear(self, g, key, a=1.0, a_dark=None):
        """Equipment that belongs to the core (bike, board, rucksack, racket ...)."""
        with self.finely():
            if key in ('ink', 'rail', 'stripe'):
                self.addp(g, key, a, a_dark)
            else:
                self.piece(g, key)
        self.mark(g)

    def cord(self, g, key):
        """A rope or a chain of the core in the colour [key]. It is too thin for a contour, so by day it is dark."""
        with self.finely():
            self.add(g, solid(PAL['light'][key]), solid(PAL['dark'][key]), solid(PAL['day']['ink']))
        self.mark(g)

    def figure(self, g):
        """A person in the scene ink, opaque, so that nothing behind shines through; part of the core."""
        self.person = join(self.person, g.bounds)
        with self.finely():
            self.addp(g, 'ink')
        self.mark(g)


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


def check_standing(sc):
    """Fails generation when the sky shows under something that stands on the horizon: the sun, wherever the share image may move
    it (`light_spans`). What is painted later has to cover the row under its flat foot."""
    props = {i for p in sc.parts for i in p['layers']}
    for part in (p for p in sc.parts if p['kind'] == 'Sun'):
        x0, _, x1, y1 = part['box']
        cover = unary_union([g for i, (g, paints) in enumerate(sc.layers) if i > part['layers'][0] and i not in props
                             and opaque(paints['light'])])
        for a, b in light_spans(sc, 'light'):
            row = box(a - (x1 - x0) / 2, y1, b + (x1 - x0) / 2, y1 + 0.6)
            assert row.difference(cover).area < 1e-3, '%s: the sky shows under the sun' % sc.name


FOOT_MARGIN = 2.0  # how far inside its surface a sole stands: past the kerb or snow bank (at most 1.2 wide inside)


def check_feet(sc, surface, soles):
    """Fails generation when one of the [soles], the feet that carry a figure, is not on [surface] (road, path, track) with
    FOOT_MARGIN to its edges. The sole is the lowest 0.5 of a foot."""
    inside = surface.buffer(-FOOT_MARGIN)
    for foot in soles:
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
