# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The water, the boats and the boards of the water scenes (water.py), and what every water scene has to keep.

`WaterScene` knows which way the rider travels. It fails generation when a board points backwards, when spray flies ahead of
the tail, when a foot is off the board, a hand off its grip, or a wake is not behind its boat."""
import math
import random

from shapely import affinity
from shapely.geometry import LineString, Point, Polygon, box
from shapely.ops import unary_union

from art import VH, X0, X1, Scene, add_swell, band, board, place, stroke
from figures import stroke_line, taper
from sky import add_sky_sea, moon_glade

SUN_R = 28  # the same sun in every water scene, so that a shore leaves it whole at the same places
GRIP = 1.6  # how far the middle of a hand may be from the middle of what it holds


def curve(points, n=8):
    """A smooth line (Catmull-Rom) through [points]."""
    p = [points[0]] + list(points) + [points[-1]]
    out = []
    for a, b, c, d in zip(p, p[1:], p[2:], p[3:]):
        for i in range(n):
            t = i / n
            out.append(tuple(0.5 * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t
                                    + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t ** 3) for k in (0, 1)))
    return out + [tuple(points[-1])]


def ribbon(points, widths):
    """A line whose width runs smoothly through [widths] (from the first to the last point): lips, trails and wakes."""
    n = len(points) - 1

    def width(i):
        t = i / n * (len(widths) - 1)
        k = min(int(t), len(widths) - 2)
        return max(0.3, widths[k] + (widths[k + 1] - widths[k]) * (t - k))

    return unary_union([taper(points[i], points[i + 1], width(i) / 2, width(i + 1) / 2) for i in range(n)])


class WaterScene(Scene):
    """A scene on the water whose rider travels to the right ([travel] 1) or to the left (-1)."""

    def __init__(self, name, travel, sun_x=452):
        super().__init__(name)
        self.travel = travel
        self.deck = None  # the board the rider stands on
        add_sky_sea(self, sun_x, SUN_R)

    def tail(self):
        """How far forward the tail of the board is."""
        x0, _, x1, _ = self.deck.bounds
        return min(x0 * self.travel, x1 * self.travel)

    # -------------------------------------------------------------- gear
    def board(self, x, y, rot, length, width, stripe='accent', fins=False, pad=None, twin=False, squash=0.4):
        """A board with its middle at (x, y), its nose in the direction of travel and turned by [rot] degrees (positive
        = nose down). [twin]: the same nose and tail, for wakeboards and kiteboards; [pad]: a deck pad from and to (shares
        of the length from the middle)."""
        turn = rot * self.travel
        shape = board(length, width, 0.3 if twin else 0.8, 0.3 if twin else 0.45, squash)
        half = width * squash / 2

        def put(g):
            return place(g, x, y, turn, flipx=self.travel < 0)

        tip = put(Point(length / 2, 0)).x
        assert (tip - x) * self.travel > 0, '%s: the nose points backwards' % self.name
        self.deck = put(shape)
        rail = affinity.translate(self.deck, 0, 1.9)
        if fins:
            at = -length / 2 + 0.07 * length
            fin = Polygon([(at, half * 0.5), (at + 5, half * 0.8), (at + 1.6, half + 5.4), (at - 1.2, half + 5.0)]).buffer(0.4)
            self.addp(put(fin), 'rail')
            self.mark(put(fin), group='board')
        self.addp(rail, 'rail')
        self.piece(self.deck, 'deck')
        self.mark(self.deck, rail, group='board')
        if twin:
            marks = box(-length, -width, -length * 0.4, width).union(box(length * 0.4, -width, length, width))
        else:
            marks = unary_union([box(length * 0.27, -width, length * 0.33, width),
                                 box(-length / 2, -0.45, length / 2, 0.45)])
        self.addp(put(marks.intersection(shape)), stripe)
        if pad:
            self.addp(put(box(length * pad[0], -half * 0.8, length * pad[1], half * 0.8).buffer(0.8).intersection(shape)),
                      'accent2', 0.95)
        return put

    def rider(self, body, grips=()):
        """The person on the board, holding [grips]: one line per hand, or one for both."""
        reach = self.deck.buffer(2.4)
        for foot in body.feet:
            assert reach.contains(Point(foot)), '%s: the foot at %.1f, %.1f is not on the board' % ((self.name,) + foot)
        self.hold(body, grips)
        self.figure(body.shape)

    def hold(self, body, grips):
        for hand, grip in zip(body.hands, list(grips) * (2 // max(1, len(grips)))):
            off = LineString(grip).distance(Point(hand))
            assert off <= GRIP, '%s: the hand at %.1f, %.1f is %.1f off its grip' % ((self.name,) + tuple(hand) + (off,))

    def straight(self, body, most):
        """Fails generation when an arm of [body] is bent by more than [most] degrees."""
        assert max(body.elbow_flex) <= most, '%s: the elbows are bent by %.0f and %.0f' % ((self.name,) + body.elbow_flex)

    def spray(self, g, a=0.95, a_dark=0.8, behind=None):
        """Spray or foam that the board throws: only behind its tail, or behind [behind] (the mast of a foil)."""
        x0, _, x1, _ = g.bounds
        front = max(x0 * self.travel, x1 * self.travel)
        limit = (self.tail() + 0.16 * (self.deck.bounds[2] - self.deck.bounds[0])) if behind is None else behind * self.travel
        assert front <= limit + 1, '%s: spray at %.1f, ahead of the tail at %.1f' % (self.name, front, limit)
        self.addp(g, 'foam', a, a_dark)
        self.mark(g, group='spray')


def drops(x, y, direction, reach, rise, n=9, size=1.0, seed=0, start=20, end=70):
    """Drops thrown from (x, y) in a fan: [direction] 1 to the right; between [start] and [end] degrees above the water;
    the farther, the smaller."""
    r = random.Random(seed)
    g = []
    for i in range(n):
        t = (i + 0.5) / n
        d = math.sqrt(r.uniform(0.12, 1.0))
        a = math.radians(start + (end - start) * ((i * 0.618) % 1))
        g.append(Point(x + direction * math.cos(a) * d * reach, y - math.sin(a) * d * rise)
                 .buffer((1.9 - 1.1 * d + 0.3 * t) * size, quad_segs=6))
    return unary_union(g)


def plume(x, y, direction, reach, rise, seed=0, size=1.0):
    """A sheet of spray that a hard edge throws up: a solid fan with drops at its end. It starts at (x, y)."""
    crest = curve([(x, y), (x + direction * reach * 0.34, y - rise * 0.62), (x + direction * reach * 0.72, y - rise * 0.8),
                   (x + direction * reach, y - rise * 0.5)])
    foot = curve([(x + direction * reach, y - rise * 0.5), (x + direction * reach * 0.8, y - rise * 0.3),
                  (x + direction * reach * 0.86, y), (x + direction * reach * 0.4, y + 1.4), (x, y + 0.8)])
    sheet = Polygon(crest + foot[1:]).buffer(0)
    return unary_union([sheet, drops(x + direction * reach * 0.45, y - rise * 0.25, direction, reach * 0.8, rise, n=9,
                                     size=size, seed=seed, start=15, end=75)])


# ------------------------------------------------------------------ water
def flat(sc):
    """Flat water, for a lake at dawn and for every towed sport: straight bands with a few glints."""
    r = random.Random(3)
    for key, y in (('w1', 146), ('w2', 163), ('w3', 184), ('w4', 205)):
        sc.addp(band(y, 0.7, 210, y * 0.7), key)
        if key != 'w4':
            glints = [stroke([(x, y + dy), (x + w, y + dy)], 1.1)
                      for x, dy, w in ((x + r.uniform(-20, 20), r.uniform(5, 15), r.uniform(10, 22))
                                       for x in range(X0, X1, 76))]
            sc.addp(unary_union(glints), 'foam', 0.32, 0.2)
    moon_glade(sc, 206)


def chop(sc):
    """Wind waves."""
    add_swell(sc, rows=[('w1', 146, 1.8, 58, 0.3), ('w2', 164, 2.4, 80, 1.7), ('w3', 185, 3.0, 104, 0.9),
                        ('w4', 205, 3.4, 132, 2.4)])
    moon_glade(sc, 206)


def calm(sc):
    """A light ripple."""
    add_swell(sc, rows=[('w1', 147, 1.1, 74, 0.3), ('w2', 166, 1.4, 98, 1.7), ('w3', 187, 1.7, 124, 0.9),
                        ('w4', 206, 2.0, 156, 2.4)])
    moon_glade(sc, 206)


def veil(sc, shape, surface, key='w2', a=0.45):
    """The water over what is below the [surface] row: [shape] shows through it."""
    sc.addp(shape.buffer(0.3).intersection(box(X0, surface, X1, VH)), key, a, a)


# ------------------------------------------------------------------ boats
def tow_boat(sc, x, y, s, squat=0.0, crew=1):
    """A wake boat under way to the left, its stern at (x, y) on the water, about 140 [s] units long, with the driver and,
    for [crew] 2, a spotter who looks back. [squat]: how many degrees the stern sinks under its ballast and the bow rises.
    Returns the point on the tower where the rope is tied."""
    assert sc.travel < 0, 'the boat travels to the left'

    def put(g):
        return affinity.translate(affinity.scale(affinity.rotate(g, squat, origin=(-20, 0)), s, s, origin=(0, 0)), x,
                                  y + 0.55 * squat * s)

    top = curve([(0, -12.5), (-40, -13), (-84, -14.6), (-116, -17), (-138, -20)])
    keel = curve([(-138, -20), (-133, -12), (-120, -2.5), (-100, 4), (-60, 5), (0, 5)])
    hull = Polygon(top + keel[1:]).buffer(0.7)
    side = Polygon(curve([(0, -5), (-60, -5.5), (-110, -8.5), (-136, -17)]) + keel[1:]).buffer(0).intersection(hull)
    stripe = ribbon(curve([(0, -8), (-60, -9), (-104, -12), (-132, -17.6)]), [2.6, 2.6, 1.2]).intersection(hull)
    glass = Polygon([(-94, -15.6), (-76, -14.8), (-79, -24), (-84, -24)]).buffer(0.7)
    platform = box(-1, -5, 10, -2.4).buffer(0.6)
    tower = unary_union([stroke(curve([(-34, -13), (-41, -30), (-50, -38)]), 2.2),
                         stroke(curve([(-74, -14), (-66, -30), (-58, -38)]), 2.2), stroke([(-61, -38), (-46, -38)], 3.0)])
    people = [Point(-68, -23.5).buffer(3.4), taper((-67.5, -19), (-67, -12), 3.0, 4.2)]
    if crew > 1:
        people += [Point(-22, -22.5).buffer(3.4), taper((-22.5, -18), (-23, -11), 3.0, 4.2)]
    dry = box(X0, 0, X1, y + 1.5)  # the water hides the keel
    for g, key in ((tower, 'ink'), (unary_union(people), 'ink'), (platform, 'hull_shade'), (hull, 'hull'),
                   (side, 'hull_shade'), (stripe, 'stripe'), (glass, 'glass')):
        if key == 'hull':
            sc.piece(put(g).intersection(dry), key)
        else:
            sc.addp(put(g).intersection(dry), key, 0.95 if key == 'ink' else 1.0, 0.9 if key == 'ink' else 1.0)
    sc.mark(put(hull), put(tower), put(platform), group='boat')
    return put(Point(-53, -38)).coords[0]


def hull_water(sc, x, y, s):
    """The waterline of `tow_boat`: the water hides the keel, with the bow wave and the foam along the side."""
    length = 130 * s
    line = curve([(x + 12 * s, y), (x - length * 0.3, y + 0.4), (x - length * 0.62, y), (x - length * 0.8, y + 1.2),
                  (x - length * 0.95, y + 2.4)])
    sc.addp(ribbon(line, [2.6 * s, 2.0 * s, 4.4 * s, 0.6]), 'foam', 1.0, 0.8)


def wake(sc, stern, ridges):
    """The wake of a boat to the left whose stern is at x [stern]: [ridges] are (points, widths) of its foam lines."""
    for points, widths in ridges:
        assert min(p[0] for p in points) >= stern - 6, '%s: the wake begins ahead of the stern' % sc.name
        sc.addp(ribbon(curve(points), widths), 'foam', 0.9, 0.7)


# ------------------------------------------------------------------ foil
def add_foil(sc, x, y, surface, h):
    """A hydrofoil under a board that flies at the row [y]: the mast at x (half a rider's height long), a slim body with
    the large front wing towards the nose and the small one at the back. What is below the [surface] row shows through the
    water. The shadow of the board lies on the surface, apart from the wings below it."""
    t, deep = sc.travel, y + 0.52 * h
    half = (sc.deck.bounds[2] - sc.deck.bounds[0]) / 2
    shadow = affinity.scale(Point(x + t * 2, surface + 0.6).buffer(1, quad_segs=16), half * 0.8, 1.7)
    sc.addp(shadow, 'shadow', 0.2, 0.35)
    mast = Polygon([(x - 2.0, y + 1), (x + 2.0, y + 1), (x + 1.4, deep), (x - 1.4, deep)])
    tube = stroke_line([(x - t * 0.32 * h, deep), (x + t * 0.27 * h, deep)], 2.0)
    front = affinity.scale(Point(x + t * 0.2 * h, deep + 0.6).buffer(1, quad_segs=20), 0.24 * h, 0.05 * h)
    back = affinity.scale(Point(x - t * 0.31 * h, deep).buffer(1, quad_segs=16), 0.1 * h, 0.026 * h)
    foil = unary_union([mast, tube, front, back])
    sc.addp(foil, 'ink', 0.95, 0.9)
    sc.mark(foil, group='foil')
    veil(sc, foil, surface + 1.2, a=0.42)
    sc.spray(unary_union([ribbon([(x - t * 1, surface + 1), (x - t * 0.35 * h, surface + 1.6), (x - t * 0.8 * h, surface + 2)],
                                 [2.4, 1.6, 0.4]),
                          drops(x - t * 1.5, surface, -t, 0.36 * h, 0.22 * h, n=7, size=0.8, seed=8)]), behind=x + 1.5 * t)


def foil_board(sc, x, y, rot, length, width, mast, surface, h):
    """A board that flies at (x, y) on a foil whose mast is at x [mast]. The foil hangs from the board, so it is painted
    before it."""
    start = len(sc.layers)
    sc.board(x, y, rot, length, width, stripe='accent3', squash=0.42)
    flying = sc.layers[start:]
    del sc.layers[start:]
    add_foil(sc, mast, y, surface, h)
    sc.layers += flying
