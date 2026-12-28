# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The elliptical and the stair climber of the gym (docs/ux-art.md §8.5), laid out in metres so that feet and hands are where the
machine puts them."""
import math

from shapely import affinity
from shapely.geometry import LineString, Point, Polygon, box
from shapely.ops import unary_union

from art import disc, outlined, solid
from family_scene import IndoorScene
from figures import ground_shadow, stroke_line
from halls import gym, pair
from land_figures import FOOT, SOLE, SPINE, TALL
from water_figures import person

FLAT = ((-0.036, SOLE), (0.095, SOLE))  # the heel and the toe of a flat foot


def _bar(points, w):
    return LineString(points).buffer(w / 2, cap_style='flat', join_style='mitre')


class Metres:
    """Places in metres around (x, gy): ahead of it and up from the floor."""

    def __init__(self, x, gy, h):
        self.x, self.gy, self.m = x, gy, h / TALL

    def __call__(self, ahead, up):
        return (self.x + ahead * self.m, self.gy - up * self.m)

    def ankle(self, ahead, top, h):
        """The ankle of a flat foot on a step or a pedal at height [top]."""
        return (self.x + ahead * self.m, self.gy - top * self.m - (SOLE + FOOT) * h)


# The frame of a machine, and its steps, pedals and far side: at night darker than the person, who is the lightest.
STEEL, DEEP_STEEL = ('#0B3550', '#8299B4'), ('#0B3550', '#22324A')


def steel(sc, g, colours=STEEL):
    """A piece of the frame."""
    with sc.finely():
        sc.add(g, *pair(colours))
    sc.mark(g)


def on_top(body, tops, what):
    """Fails generation when a foot of [body] is not on its pedal or step, a (left end, right end, row) of the scene."""
    for shoe, (x0, x1, y) in zip(body.shoes, tops):
        a, _, b, low = shoe.bounds
        assert abs(low - y) < 0.4 and x0 - 1 <= a and b <= x1 + 1.6, '%s: a foot at x %.1f..%.1f, row %.1f, beside %.1f..%.1f, row %.1f' % (what, a, b, low, x0, x1, y)


# ------------------------------------------------------------------ elliptical
PIVOT, BELOW, ABOVE = (0.60, 1.02), 0.74, 0.50  # where the swinging arms turn, and how far they reach down to the pedals and up to the grips
CRANK, THROW = (-0.80, 0.36), 0.25  # the axle of the flywheel and the throw of its crank


def elliptical_side(P, turn):
    """One side of the machine with its crank at [turn] degrees: the arm, the pedal bar from the arm to the crank, the pedal. The upper
    end of an arm goes back when its pedal goes forward. Returns (arm, bar, crank, pedal, grip, pedal as (from, to, top) in metres)."""
    a = math.radians(turn)
    pin = (CRANK[0] + THROW * math.cos(a), CRANK[1] + THROW * math.sin(a))
    s = THROW * math.cos(a) / BELOW
    c = math.sqrt(1 - s * s)
    low = (PIVOT[0] + BELOW * s, PIVOT[1] - BELOW * c)
    grip = (PIVOT[0] - ABOVE * s - 0.13, PIVOT[1] + ABOVE * c)
    t = 0.42
    mid = (low[0] + (pin[0] - low[0]) * t, low[1] + (pin[1] - low[1]) * t)
    top = mid[1] + 0.075
    arm = stroke_line([P(*low), P(PIVOT[0], PIVOT[1]), P(PIVOT[0] - ABOVE * s * 0.8, PIVOT[1] + ABOVE * 0.8 * c), P(*grip), P(grip[0] - 0.06, grip[1] + 0.05)], 0.05 * P.m)
    bar = stroke_line([P(*low), P(*pin)], 0.05 * P.m)
    crank = stroke_line([P(*CRANK), P(*pin)], 0.06 * P.m)
    pedal = Polygon([P(mid[0] - 0.19, top), P(mid[0] + 0.21, top), P(mid[0] + 0.24, top + 0.05), P(mid[0] + 0.24, top - 0.055), P(mid[0] - 0.19, top - 0.055)])
    return arm, bar, crank, pedal, grip, (mid[0] - 0.19, mid[0] + 0.21, top)


def elliptical(k):
    sc = IndoorScene('Elliptical: upright on the pedals, each hand on the arm that swings against its foot', k)
    gym(sc)
    sc.foreground()
    x, gy, h = 300, 199, 50
    P = Metres(x, gy, h)
    m = P.m
    near, far = elliptical_side(P, 16), elliptical_side(P, 196)
    sc.shadow(ground_shadow(x, gy + 0.4, 1.12 * m, 1.7))
    # The far side first, then the frame with its flywheel, then the near side.
    for g in far[:4]:
        steel(sc, g, DEEP_STEEL)
    frame = unary_union([_bar([P(-1.06, 0.03), P(1.02, 0.03)], 0.07 * m), _bar([P(0.88, 0.05), P(0.90, 1.52)], 0.075 * m), _bar([P(PIVOT[0], PIVOT[1]), P(0.89, 1.02)], 0.07 * m),
                         _bar([P(-0.80, 0.05), P(-0.80, 0.36)], 0.09 * m)])
    steel(sc, frame)
    axle = [round(v) for v in P(*CRANK)]
    with sc.exactly():
        sc.gear(disc(*axle, 8.6), 'accent')
        sc.addp(disc(*axle, 5.2), 'deck', 0.9)
    steel(sc, affinity.rotate(box(*P(0.83, 1.74), *P(0.95, 1.50)).buffer(0.02 * m), 18, origin=P(0.89, 1.62)))
    feet = [P.ankle((side[5][0] + side[5][1]) / 2 - 0.03, side[5][2], h) for side in (near, far)]
    hip = P(0.07, 1.285)
    neck = (hip[0] + math.sin(math.radians(7)) * SPINE * h, hip[1] - math.cos(math.radians(7)) * SPINE * h)
    hands = [P(*near[4]), P(*far[4])]
    body = person(h, hip, neck, feet, hands, (-1, -1), (1, 1), (FLAT, FLAT), shoulders=0.02, hips=0.01, look=-2, build=0.97)
    on_top(body, [(P(a, 0)[0], P(b, 0)[0], P(0, top)[1]) for a, b, top in (near[5], far[5])], 'elliptical')
    assert feet[0][0] > feet[1][0] and hands[0][0] < hands[1][0], 'hand and foot of one side swing together'
    assert all(12 <= f <= 75 for f in body.knee_flex), 'knees %s' % (body.knee_flex,)
    steel(sc, near[2])
    sc.gear(near[1], 'accent2')
    sc.figure(body.shape)
    sc.gear(unary_union(body.shoes).buffer(0.1), 'accent3')
    steel(sc, near[3], DEEP_STEEL)
    sc.gear(near[0], 'accent2')
    sc.figure(Point(hands[0]).buffer(0.038 * h))  # the fist around the grip
    return sc


# ------------------------------------------------------------------ stairs
RISE, DEPTH = 0.20, 0.27  # one step of the climber


def stairs(k):
    sc = IndoorScene('Stairs: a stair climber, one foot pushing on a step and the other one a step higher, a hand on the rail', k)
    gym(sc)
    sc.foreground()
    x, gy, h = 300, 198, 49
    P = Metres(x, gy, h)
    m = P.m

    def step(i):
        """The step [i]: (from, to, top) in metres."""
        return (-0.62 + DEPTH * i, -0.62 + DEPTH * (i + 1), 0.22 + RISE * i)

    sc.shadow(ground_shadow(x + 0.05 * m, gy + 0.4, 0.86 * m, 1.7))
    rail = [P(0.76, 0.86), P(0.77, 1.74), P(0.68, 1.78), P(0.24, 1.60)]  # the grips reach back from the console, so they hide no leg
    steel(sc, stroke_line([(a - 1.6, b - 2.2) for a, b in rail[2:]], 0.045 * m))
    outline = [P(-0.66, 0.0), P(-0.66, 0.10)]
    for i in range(5):
        a, b, top = step(i)
        outline += [P(a, top - RISE if i else 0.10), P(a, top), P(b, top)]
    stairs_ = Polygon(outline + [P(step(4)[1], 0.0)])
    steel(sc, stairs_, DEEP_STEEL)
    # The tread of each step and the housing over the lower part of the belt.
    treads = [_bar([P(a, top - 0.02), P(b, top - 0.02)], 0.05 * m) for a, b, top in map(step, range(5))]
    sc.gear(unary_union(treads), 'accent2')
    housing = Polygon([P(-0.64, 0.0), P(-0.50, 0.03), P(0.42, 0.71), P(0.84, 0.86), P(0.86, 0.0)]).buffer(0.02 * m)
    with sc.finely():
        sc.add(housing, solid('#FFFFFF'), solid('#8BA2BC'), outlined('#FFFFFF'))
    sc.mark(housing)
    sc.add(Polygon([P(-0.22, 0.10), P(0.42, 0.57), P(0.70, 0.66), P(0.70, 0.10)]).buffer(0.02 * m), *pair(('#FF7A3D', '#C9743F')))
    steel(sc, unary_union([_bar([P(0.76, 0.9), P(0.80, 1.86)], 0.07 * m),
                         affinity.rotate(box(*P(0.62, 2.04), *P(0.76, 1.78)).buffer(0.02 * m), 20, origin=P(0.70, 1.9))]))
    low, high = step(2), step(3)
    feet = [P.ankle((s[0] + s[1]) / 2 - 0.03, s[2], h) for s in (high, low)]
    hip = P(0.06, low[2] + 0.94)
    lean = math.radians(9)
    neck = (hip[0] + math.sin(lean) * SPINE * h, hip[1] - math.cos(lean) * SPINE * h)

    def on_rail(t):
        (ax, ay), (bx, by) = rail[3], rail[2]
        return (ax + (bx - ax) * t, ay + (by - ay) * t)

    body = person(h, hip, neck, feet, (on_rail(0.22), on_rail(0.50)), (-1, -1), (1, 1), (FLAT, FLAT), shoulders=0.02, hips=0.01, look=-6, build=0.97)
    on_top(body, [(P(a, 0)[0], P(b, 0)[0], P(0, top)[1]) for a, b, top in (high, low)], 'stairs')
    assert body.knee_flex[0] >= body.knee_flex[1] + 20, 'no step: knees %s' % (body.knee_flex,)
    sc.figure(body.shape)
    sc.gear(unary_union(body.shoes).buffer(0.1), 'accent3')
    sc.gear(stroke_line(rail, 0.05 * m), 'accent')
    sc.figure(Point(on_rail(0.22)).buffer(0.032 * h))
    return sc


MACHINES = {'elliptical': elliptical, 'stairs': stairs}
