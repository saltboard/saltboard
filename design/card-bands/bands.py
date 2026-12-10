# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Sport bands: the picture at the bottom of a water sport's stats card (android/docs/design.md section 10, "Sport
bands"; docs/ux-art.md §6.2).

A band is the card wave (drawn by the app from its own parametric layers) plus a small scene on top of it: a
rider, a boat or a kite, and the bit of water the rider needs (a wake, a curling wave). The scene lives in a
viewport `width x 100` units whose height is the whole band; the app scales it to the band height and puts the
viewport so that the scene's group (boat, rope, rider, kite, wake crest: `Band.group`) is centred on the card. Every shape carries a *role*, not a colour: the app paints the roles
from the theme (the wave's back / middle / front tones and foam, a calm ink, an accent), so the band follows light,
dark and dynamic colour exactly like the wave.

Viewport rows: the app's wave layers fill rows WATER_TOP..100 (the band's water is 46 % of its height). Local water
shapes are drawn in the front tone and reach the bottom (row >= EDGE_ROW at their side ends), so they merge with the
app's front layer whatever the card width.
"""
import math
import os
import sys

from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union
from shapely import affinity

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '../sport-art'))

from art import board, place, stroke  # noqa: E402
from figures import rider, along  # noqa: E402

H = 100.0
# The app's water: bottom 46 % of the band (CARD_BAND_WATER_FRACTION in CardBandLayout.kt).
WATER_FRACTION = 0.46
WATER_TOP = H * (1 - WATER_FRACTION)
# Local water shapes end at their sides at or below this row, under the front layer's lowest trough.
EDGE_ROW = 96.0
# Thinnest line the band draws (units; 100 units = 46..60 dp, so 2.2 units >= 1 dp).
MIN_LINE = 2.2
RIDER_H = 36.0

ROLES = ('Back', 'Middle', 'Front', 'Foam', 'Ink', 'Accent')


class Band:
    def __init__(self, key, name, width, anchor, about):
        self.key, self.name, self.width, self.anchor, self.about = key, name, width, anchor, about
        self.layers = []  # (geometry, role)
        # The group the band is centred by (boat, rope and rider are one group): every Ink and
        # Accent shape, plus what `mark` adds (the wake crest).
        self.group = None

    def mark(self, g):
        b = g.bounds
        a = self.group
        self.group = b if a is None else (min(a[0], b[0]), min(a[1], b[1]), max(a[2], b[2]), max(a[3], b[3]))

    def add(self, g, role):
        assert role in ROLES, role
        if g is not None and not g.is_empty:
            # nothing reaches past the band's bottom edge (the card clips there anyway)
            g = g.intersection(box(-1e4, -1e4, 1e4, H + 2))
            self.layers.append((g, role))
            if role in ('Ink', 'Accent'):
                self.mark(g)

    def top(self):
        """Highest row any shape reaches (0 = the band's top)."""
        return min(g.bounds[1] for g, _ in self.layers)


def water_patch(profile):
    """A front-tone water body under a surface line given as points left to right; closed down to the bottom."""
    pts = list(profile)
    return Polygon(pts + [(pts[-1][0], H + 2), (pts[0][0], H + 2)]).buffer(0)


def bump(x0, x1, c, base, height, sl, sr, step=1.0):
    """A wake-like bump: flat at `base`, rising to `base - height` at `c` (Gaussian sides sl / sr wide)."""
    pts = []
    x = x0
    while x <= x1:
        s = sl if x < c else sr
        pts.append((x, base - height * math.exp(-((x - c) / s) ** 2)))
        x += step
    return pts


def taper_stroke(pts, w0, w1):
    """A line that thins from w0 to w1 along its points."""
    n = len(pts) - 1
    return unary_union([stroke(pts[i:i + 2], w0 + (w1 - w0) * i / n) for i in range(n)])


def dots(pts, r):
    return unary_union([Point(p).buffer(r, quad_segs=8) for p in pts])


def boat_side(x, y, s):
    """A wake boat seen from the side, bow to the left, stern at (x, y) on the waterline (a
    realistic boat, about 3.5 rider heights long): a long low hull with a raked bow, a hull stripe cut out, a low
    windscreen, a swim platform at the stern and a low wake tower (an arch). Returns (hull, tower, tower top), all
    ink; at s = 1 the hull is 128 units long."""
    hull = Polygon([(0, -9), (-60, -10), (-100, -10.5), (-128, -13.5), (-114, -3), (-102, 2), (-6, 3), (0, 1)])
    hull = hull.buffer(1.0, quad_segs=6).buffer(-0.5, quad_segs=6)
    platform = box(-1, -4.6, 11, -2.2).buffer(0.6, quad_segs=4)
    screen = Polygon([(-86, -10), (-64, -10), (-68, -15.5), (-78, -15.5)]).buffer(0.6, quad_segs=4)
    stripe = Polygon([(-5, -5.2), (-110, -6.6), (-111, -5.2), (-5, -3.9)])
    body = unary_union([hull, platform, screen]).difference(stripe)
    tower = unary_union([stroke([(-28, -10), (-41, -27)], 2.6), stroke([(-64, -10), (-53, -27)], 2.6),
                         stroke([(-55, -27.5), (-39, -27.5)], 3.6)])

    def put(g):
        return affinity.translate(affinity.scale(g, s, s, origin=(0, 0)), x, y)

    return put(body), put(tower), put(Point(-47, -27.5).buffer(0.1))


def kite_shape(span, depth, thick):
    """Leading-edge-inflatable kite seen from the front: a crescent (as in the sport scenes)."""
    outer = affinity.scale(Point(0, 0).buffer(1, quad_segs=48), span / 2, depth + thick)
    inner = affinity.translate(affinity.scale(Point(0, 0).buffer(1, quad_segs=48), span / 2 - 5, depth + 2), 0, thick)
    k = outer.difference(inner).intersection(box(-span, -depth - thick - 2, span, thick * 0.6))
    return k.buffer(1.0, quad_segs=6).buffer(-0.5)


def ride_board(x, y, rot, L, W, nose=0.5, tail=0.4):
    """A board (side view, flattened) centred at (x, y), deck up."""
    return place(board(L, W, nose=nose, tail=tail, squash=0.42), x, y, rot)


def grow(g, k, origin):
    """g scaled by k about origin (a rider and its board grow together, feet staying on the deck)."""
    return affinity.scale(g, k, k, origin=origin)


def fin(bx, by, rot, L, tail):
    """A small fin under the tail of a board centred at (bx, by), `tail` = +1 if the tail is the board's +x end
    (before rotation), -1 for the -x end: the fin always sits at the back, away from the direction of travel."""
    t = tail * (L / 2 - 5)
    pts = [along((bx, by), rot, t - 2.2 * tail, 1.6), along((bx, by), rot, t + 2.4 * tail, 1.6),
           along((bx, by), rot, t + 1.6 * tail, 6.0)]
    return Polygon(pts).buffer(0.5)


def stance(bx, by, rot, half, lift):
    """The two feet on a board: `half` units either side of its centre, `lift` above its middle line."""
    a, b = along((bx, by), rot, -half, -lift), along((bx, by), rot, half, -lift)
    return a, b, ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)


# ------------------------------------------------------------------ the four bands

def wakesurf():
    b = Band('wakesurf', 'Wakesurf', 330, 0.55,
             'A long wake boat heading left; its wake is a long wave behind the stern, and a few rider lengths back '
             'the surfer rides its face, ropeless, the board flat on the water and angled down the line.')
    # the wake: a long clean wave, not a bump. Flat water under the boat, the face rising
    # gently from the stern to the crest about three rider lengths back, the crest spilling a little towards the
    # boat, then a long smooth back tapering away.
    stern, crest_x, crest_y, base = 150, 258, 57, 87.5
    prof = [(12, EDGE_ROW), (26, base)]
    prof += [(x, base + 0.8 * math.sin(x / 6.0)) for x in range(30, stern, 3)]
    prof += [(x, base - (base - crest_y) * ((x - stern) / (crest_x - stern)) ** 1.7) for x in range(stern, crest_x + 1)]
    prof += [(x, crest_y + (EDGE_ROW - crest_y) * (1 - (1 - (x - crest_x) / 200) ** 2)) for x in range(crest_x + 1, 453)]
    hull, tower, _ = boat_side(stern, base - 0.5, 1.0)
    b.add(tower, 'Ink')
    b.add(hull, 'Ink')
    b.add(water_patch(prof), 'Front')
    # foam: the stern wash, the crest spilling a little forward, a long thinning line down the back
    b.add(unary_union([stroke([(154 + i * 9, base + 0.5 + (i % 2)), (159 + i * 9, base + 0.5 + (i % 2))], MIN_LINE)
                       for i in range(2)]), 'Foam')
    back = [(x, y + 1.0) for x, y in prof if crest_x - 6 <= x <= crest_x + 110]
    b.add(taper_stroke(back[::2], 4.4, MIN_LINE), 'Foam')
    lip = Polygon([(crest_x - 6, crest_y - 1.2), (crest_x - 14, crest_y + 1.0), (crest_x - 17, crest_y + 4.5),
                   (crest_x - 12, crest_y + 3.2), (crest_x - 4, crest_y + 2.6)]).buffer(0.8)
    b.add(lip, 'Foam')
    b.mark(lip)
    # the surfer: about two rider lengths behind the stern, on the face, the board flat on it and pointing down
    # the line towards the boat; a relaxed stance, knees slightly bent, arms low. No spray, no air.
    bx = 206
    fy = _y(prof, bx)
    slope = math.degrees(math.atan2(_y(prof, bx + 3) - _y(prof, bx - 3), 6))
    by = fy - 1.6
    # nose towards the boat (left): the pointier end on the -x side, the fin under the tail (+x)
    fig = [place(board(36, 11, nose=0.6, tail=0.3, squash=0.42), bx, by, slope + 180),
           fin(bx, by, slope, 36, 1)]
    ff, bf, (mx, my) = stance(bx, by, slope, 7.5, 2.4)
    # upright and relaxed: hips over the feet, knees only slightly bent, arms loose
    fig.append(rider(hip=(mx + 0.3, my - 15.2), neck=(mx - 0.6, my - 27.8), feet=(ff, bf),
                     hands=((mx - 8, my - 15.5), (mx + 7.5, my - 14.5)), h=34, knee_bend=(1, 1),
                     elbow_bend=(1, -1)))
    b.add(unary_union(fig), 'Ink')
    # a thin foam trail on the surface behind the tail
    trail = [(x, _y(prof, x) + 0.6) for x in range(int(bx + 16), int(bx + 34), 2)]
    b.add(taper_stroke(trail, MIN_LINE * 1.2, MIN_LINE * 0.9), 'Foam')
    return b


def wakeboard():
    b = Band('wakeboard', 'Wakeboard', 340, 0.55,
             'A long wake boat tows the rider on a rope; the rider is in the air above the wake beside the boat\'s '
             'track, both hands on the handle.')
    stern, base = 140, 87.5
    # a low wake bump (the wakeboard wake is small and steep) under the rider and the boat's wash
    prof = [(12, EDGE_ROW), (26, base)] + [(x, base + 0.8 * math.sin(x / 6.0)) for x in range(30, stern, 3)]
    prof += bump(stern, 460, 262, base, 13, 22, 50)
    prof += [(462, EDGE_ROW)]
    hull, tower, top = boat_side(stern, base - 0.5, 1.0)
    b.add(tower, 'Ink')
    b.add(hull, 'Ink')
    b.add(water_patch(prof), 'Front')
    for dy, x_end in ((-2, 240), (3, 300)):
        pts = [(x, base + 0.5 + dy * (x - stern) / (x_end - stern)) for x in range(stern + 4, x_end, 2)]
        b.add(taper_stroke(pts, 3.2, MIN_LINE), 'Foam')
    crest = [(x, y + 1.0) for x, y in prof if 254 <= x <= 300]
    b.add(taper_stroke(crest, 3.4, MIN_LINE), 'Foam')
    # the board's shadow on the water, a little spray from the take-off
    b.add(affinity.scale(Point(296, 90).buffer(14, quad_segs=16), 1, 0.17), 'Middle')
    b.add(dots([(268, 74), (264, 70), (260, 75), (272, 70)], 1.5), 'Foam')
    tx, ty = top.centroid.x, top.centroid.y
    handle = (274, 44)
    bx, by, rot, k = 292, 62, -14, 1.0
    fig = [ride_board(bx, by, rot, 36, 12, nose=0.2, tail=0.2)]
    ff, bf, (mx, my) = stance(bx, by, rot, 8, 3)
    fig.append(rider(hip=(mx + 4, my - 11), neck=(mx + 4, my - 24.5), feet=(ff, bf),
                     hands=((handle[0] + 1.5, handle[1] - 1.5), (handle[0] + 2.5, handle[1] + 2)), h=RIDER_H,
                     knee_bend=(1, 1), elbow_bend=(-1, -1)))
    fig.append(stroke([(handle[0] - 0.8, handle[1] - 4), (handle[0] + 0.8, handle[1] + 4)], 3.0 / k))
    b.add(grow(unary_union(fig), k, (bx, by)), 'Ink')
    b.add(stroke([(tx, ty), handle], MIN_LINE * 0.9), 'Ink')
    return b


def kite():
    b = Band('kite', 'Kite', 230, 0.58,
             'A crescent kite in the sky, its lines down to the rider, who is slightly in the air above the chop.')
    # the kite, top left, tilted; its canopy is the accent, the leading edge the ink
    kx, ky, kr = 64, 28, -10
    k = place(kite_shape(78, 16, 8), kx, ky, kr)
    lead = place(kite_shape(78, 16, 8).difference(affinity.translate(kite_shape(78, 16, 8), 0, 3.2)), kx, ky, kr)
    b.add(k.difference(lead.buffer(0.01)), 'Accent')
    b.add(lead.intersection(k), 'Ink')
    tipl = along((kx, ky), kr, -37, 4)
    tipr = along((kx, ky), kr, 37, 4)
    bar = (150, 50)
    # the water under the rider (a slightly raised chop), the board's shadow and the take-off spray
    prof = [(x, EDGE_ROW - 8 * math.exp(-((x - 170) / 40) ** 2) + 1.2 * math.sin(x / 7.0)) for x in range(60, 330, 2)]
    b.add(water_patch(prof), 'Front')
    b.add(affinity.scale(Point(172, 90).buffer(14, quad_segs=16), 1, 0.17), 'Middle')
    b.add(dots([(190, 84), (195, 80), (199, 85), (186, 80), (203, 79)], 1.5), 'Foam')
    bx, by, rot, k = 168, 68, 8, 1.1
    fig = [ride_board(bx, by, rot, 34, 11, nose=0.2, tail=0.2)]
    ff, bf, (mx, my) = stance(bx, by, rot, 8, 3)
    fig.append(rider(hip=(mx + 5, my - 11.5), neck=(mx + 4, my - 25), feet=(ff, bf),
                hands=((bar[0] - 2, bar[1] + 1), (bar[0] + 3, bar[1] + 1)), h=RIDER_H,
                knee_bend=(1, 1), elbow_bend=(-1, -1)))
    fig.append(stroke([(bar[0] - 6, bar[1] + 1), (bar[0] + 6, bar[1] - 1)], 3.0 / k))
    b.add(grow(unary_union(fig), k, (bx, by)), 'Ink')
    bg = (bx + (bar[0] - bx) * k, by + (bar[1] - by) * k)
    b.add(unary_union([stroke([tipl, bg], MIN_LINE * 0.9), stroke([tipr, (bg[0] + 2, bg[1])], MIN_LINE * 0.9)]),
          'Ink')
    return b


def surf():
    b = Band('surf', 'Surf', 230, 0.60,
             'A wave curling over from the right, its lip pitching forward over a hollow; the surfer rides its face.')
    face = [(-60, EDGE_ROW), (20, 95), (60, 90), (92, 80), (116, 66), (134, 50), (148, 36), (160, 26), (174, 20),
            (190, 19), (206, 24), (224, 36), (246, 54), (272, 72), (300, 86), (340, 94), (380, EDGE_ROW)]
    body = water_patch(face)
    b.add(body, 'Front')
    # the hollow under the lip (deep water), then the lip: foam over the crest curling forward and down
    cx, cy, r = 170, 38, 13
    hollow = Point(cx, cy).buffer(r, quad_segs=24).difference(Point(cx + 6, cy + 4).buffer(r - 3, quad_segs=24))
    b.add(hollow.intersection(body), 'Back')
    b.mark(hollow.intersection(body))
    lip = [(cx + (r + 3) * math.cos(math.radians(a)), cy - (r + 3) * math.sin(math.radians(a)) + 1)
           for a in range(-20, 200, 5)]
    n = len(lip)
    b.add(unary_union([stroke(lip[i:i + 2], 1.8 + 3.6 * math.sin(math.pi * (i / n) ** 0.8)) for i in range(n - 1)]),
          'Foam')
    back = [(x, y + 1.2) for x, y in [(p[0], p[1]) for p in face] if 186 <= x <= 246]
    b.add(taper_stroke(back, 3.8, MIN_LINE), 'Foam')
    # two faint lines on the face
    for k in range(2):
        pts = [(x, _y(face, x) + 10 + 8 * k) for x in range(60 + 20 * k, 150, 3)]
        b.add(stroke(pts, MIN_LINE * 0.9), 'Middle')
    # the surfer on the face, facing the curl
    bx = 112
    by = _y(face, bx) + 5
    rot = -32
    fig = [ride_board(bx, by, rot, 42, 11, nose=0.9, tail=0.5), fin(bx, by, rot, 42, -1)]
    ff, bf, (mx, my) = stance(bx, by, rot, 8, 2.5)
    fig.append(rider(hip=(mx - 3, my - 11.5), neck=(mx + 2, my - 24.5), feet=(bf, ff),
                hands=((mx + 15, my - 19), (mx - 13, my - 12)), h=RIDER_H, knee_bend=(-1, -1),
                elbow_bend=(1, -1)))
    b.add(grow(unary_union(fig), 1.15, (bx, by)), 'Ink')
    b.add(dots([(bx + 24, by - 20), (bx + 28, by - 25), (bx + 31, by - 20), (bx + 25, by - 28)], 1.5), 'Foam')
    return b


def _y(pts, x):
    for (ax, ay), (bx, by) in zip(pts, pts[1:]):
        if ax <= x <= bx:
            return ay + (by - ay) * (x - ax) / (bx - ax)
    return pts[-1][1]


BANDS = [wakesurf, wakeboard, kite, surf]


def check(b):
    """Generator invariants (the app's tests check the Kotlin side)."""
    assert b.top() >= 0, (b.key, b.top())
    for g, role in b.layers:
        x0, y0, x1, y1 = g.bounds
        assert y1 <= H + 2.5, (b.key, role, g.bounds)
        if role == 'Accent':
            # accents (the kite) stay in the sky, over the plain card, never on the water
            assert y1 < WATER_TOP, (b.key, g.bounds)
