# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The people of the gym with what they train on: a rower on an ergometer, a lifter with a barbell, a rope jumper. The checks hold
what a coach would look at, and generation fails without it. Sizes are in metres for a person of `TALL` metres."""
import math
from dataclasses import replace

from shapely import affinity
from shapely.geometry import LineString, Point, Polygon, box
from shapely.ops import unary_union

from figures import stroke_line, taper
from land_figures import SPINE, TALL, posed
from water_figures import person


def _bar(points, w):
    """A straight bar or tube through [points] with square ends."""
    return LineString(points).buffer(w / 2, cap_style='flat', join_style='mitre')


# ------------------------------------------------------------------ rowing
SEAT = 0.37  # the height of the seat's top
LAY_BACK = 17  # how far the rower leans back at the end of the drive, in degrees


def rower(x, gy, h):
    """A rower at the end of the drive on an ergometer whose flywheel is on the right: the legs nearly straight, a slight lay-back,
    the handle at the lower ribs, the chain straight to the flywheel. [x]: under the hips. Returns the person and the
    parts of the machine by name."""
    m = h / TALL

    def P(dx, up):
        return (x + dx * m, gy - up * m)

    hip = P(0, SEAT + 0.10)
    a = math.radians(LAY_BACK)
    neck = (hip[0] - math.sin(a) * SPINE * h, hip[1] - math.cos(a) * SPINE * h)
    foot = P(0.86, 0.30)
    hand = P(0.035, 0.725)
    body = person(h, hip, neck, (foot, (foot[0] - 0.01 * h, foot[1])), (hand, (hand[0] - 0.012 * h, hand[1] + 0.004 * h)), (-1, -1), (1, 1),
                  (((-0.012, 0.042), (0.052, -0.085)),) * 2, shoulders=0.015, hips=0.008, look=10, build=0.9)
    hub = P(1.36, 0.42)
    chain_at = P(1.10, 0.66)
    wheel = Point(hub).buffer(0.27 * m, quad_segs=24)
    gear = dict(
        rail=_bar([P(-0.72, 0.29), P(1.02, 0.25)], 0.075 * m),
        frame=unary_union([_bar([P(-0.62, 0.29), P(-0.62, 0.02)], 0.05 * m), _bar([P(-0.80, 0.02), P(-0.44, 0.02)], 0.05 * m),
                           _bar([P(1.00, 0.27), P(1.24, 0.03)], 0.06 * m), _bar([P(1.12, 0.02), P(1.72, 0.02)], 0.05 * m),
                           _bar([P(1.44, 0.30), P(1.58, 0.02)], 0.06 * m), _bar([P(1.20, 0.58), P(1.02, 1.02)], 0.035 * m)]),
        wheel=wheel,
        vent=unary_union([taper((hub[0] + math.cos(t) * 0.09 * m, hub[1] + math.sin(t) * 0.09 * m),
                                (hub[0] + math.cos(t + 0.3) * 0.21 * m, hub[1] + math.sin(t + 0.3) * 0.21 * m), 0.012 * m, 0.022 * m)
                          for t in [i * math.pi / 5 for i in range(10)]]),
        housing=Polygon([P(1.04, 0.70), P(1.30, 0.72), P(1.30, 0.55), P(1.10, 0.55)]).buffer(0.02 * m),
        rest=affinity.rotate(box(*P(0.905, 0.42), *P(0.945, 0.18)), -28, origin=P(0.92, 0.30)),
        seat=box(*P(-0.16, SEAT), *P(0.15, SEAT - 0.05)).buffer(0.012 * m),
        chain=stroke_line([hand, chain_at], 0.022 * m),
        handle=stroke_line([(hand[0] + 0.02 * m, hand[1] - 0.05 * m), (hand[0] + 0.02 * m, hand[1] + 0.05 * m)], 0.06 * m),
        screen=affinity.rotate(box(*P(0.93, 1.17), *P(1.10, 1.00)).buffer(0.015 * m), -20, origin=P(1.02, 1.08)))
    check_drive(body, gear, m, (hub, chain_at), gy)
    return body, gear


def check_drive(body, gear, m, wheel, gy):
    """The end of the drive: the knees almost straight, the handle at the ribs, the seat on the rail, the chain level."""
    (hub, chain_at) = wheel
    assert all(4 <= k <= 28 for k in body.knee_flex), 'the legs are not nearly extended: %s' % (body.knee_flex,)
    up = (body.hip[1] - body.hands[0][1]) / (SPINE * TALL * m)
    assert 0.48 <= up <= 0.75, 'the handle is at %.2f of the back, not at the lower ribs' % up
    behind = body.shape.intersection(box(body.hip[0] - TALL * m, body.hip[1] - 0.25 * m, body.hip[0], body.hip[1] - 0.10 * m)).bounds[0]
    assert behind < body.hip[0] - 0.27 * m, 'the elbow does not show behind the back'
    assert hub[0] > body.feet[0][0], 'the flywheel is not in front'
    slope = math.degrees(math.atan2(abs(chain_at[1] - body.hands[0][1]), chain_at[0] - body.hands[0][0]))
    assert slope <= 8, 'the chain climbs by %.0f degrees' % slope
    assert gear['seat'].buffer(0.6).intersects(gear['rail']) and gear['rail'].bounds[0] < gear['seat'].bounds[0], 'the seat is off the rail'
    assert abs(gear['frame'].bounds[3] - gy) < 0.1 * m, 'the ergometer floats'


# ------------------------------------------------------------------ strength
PLATE, BAR = 0.225, 2.2  # the radius of a full-size plate and the length of an Olympic bar
BAR_TURN = 24  # the bar is seen this many degrees from the front


def lifter(x, gy, h):
    """A deadlift at lockout, seen from the front and a little from the side: upright with a neutral back, the arms straight down,
    the bar at the upper thighs over the middle of the flat feet. Returns the person and the belt
    and the pieces of the barbell by name."""
    m = h / TALL
    flat = math.radians(BAR_TURN)

    def on_bar(t):
        """The place [t] metres along the bar from its middle: the right end is nearer to the viewer, so a little lower."""
        return (x + t * math.cos(flat) * m, bar_y + t * 0.005 * m)

    hip = (x, gy - 0.535 * h)
    neck = (x, hip[1] - SPINE * h)
    bar_y = gy - 0.4655 * h
    grip = 0.41
    feet = [(x + s * 0.105 * h, gy - 0.05 * h) for s in (1, -1)]
    body = person(h, hip, neck, feet, (on_bar(grip), on_bar(-grip)), (-1, 1), (-1, 1),
                  (((-0.02, 0.028), (0.045, 0.032)), ((0.02, 0.028), (-0.045, 0.032))), shoulders=0.112, hips=0.05, build=1.08, throat=(1.0, 1.35))
    # The slope from the neck to the shoulders.
    yoke = unary_union([taper((x, neck[1] - 0.02 * h), (x + s * 0.112 * h, neck[1] + 0.03 * h), 0.045 * h, 0.05 * h) for s in (1, -1)])
    body = replace(body, shape=unary_union([body.shape, yoke]).buffer(0.012 * h).buffer(-0.012 * h))
    middle = sum(f.centroid.x for f in body.shoes) / 2
    assert abs(on_bar(0)[0] - middle) <= 0.02 * h, 'the bar is not over the middle of the feet'
    assert all(f <= 15 for f in body.elbow_flex + body.knee_flex), 'no lockout: %s, %s' % (body.elbow_flex, body.knee_flex)
    wide = math.sin(flat)

    def disc(t, r):
        return affinity.scale(Point(on_bar(t)).buffer(r * m, quad_segs=20), wide, 1)

    plates, rims, hubs = [], [], []
    for s in (-1, 1):
        for i, r in enumerate((PLATE, PLATE, 0.16)):
            t0, t1 = [s * (0.68 + 0.075 * i + d) for d in (0.0, 0.06)]
            g = unary_union([disc(t0, r), disc(t1, r)]).convex_hull
            plates.append((i, g))
            near = max(t0, t1)
            rims.append((i, s, disc(near, r).difference(disc(near, r * 0.86))))
            hubs.append((i, s, disc(near, r * 0.3)))
    low = max(g.bounds[3] for _, g in plates)
    assert low < gy - 0.2 * h, 'the plates are on the floor'
    d = 2 * PLATE * m / h
    assert 0.24 <= d <= 0.26, 'a plate is %.2f of the lifter' % d
    (hx, hy) = hip
    belt = Polygon([(hx - 0.112 * h, hy - 0.085 * h), (hx + 0.112 * h, hy - 0.085 * h), (hx + 0.106 * h, hy - 0.035 * h), (hx - 0.106 * h, hy - 0.035 * h)])
    return body, dict(bar=stroke_line([on_bar(-BAR / 2), on_bar(BAR / 2)], 0.034 * m), sleeves=unary_union(
        [stroke_line([on_bar(s * 0.66), on_bar(s * BAR / 2)], 0.055 * m) for s in (-1, 1)]), plates=plates, rims=rims, hubs=hubs,
        belt=belt)


# ------------------------------------------------------------------ cardio
def rope_jumper(x, gy, h):
    """A rope jumper running on the spot, the chest turned to the viewer, as the rope is seen from the front: one knee high, the other
    foot on its ball, the elbows at the sides, and the rope swinging over the head. Returns the figure, the half of the rope behind the
    person and the one before, and the handles."""
    f = posed(x, gy, h, 4, ((74, 96, 12), (-3, 10, 34)), ((16, 66), (-16, -66)), look=2, shoulders=0.072, hips=0.035)
    assert f.lift(0) >= 0.2 and abs(f.lift(1)) < 0.002, 'the knee is not lifted'
    (ax, ay), (bx, by) = f.body.hands
    handles = [stroke_line([(px, py), (px + d * 0.055 * h, py - 0.03 * h)], 0.026 * h) for (px, py), d in (((ax, ay), 1), ((bx, by), -1))]
    ends = [(ax + 0.055 * h, ay - 0.03 * h), (bx - 0.055 * h, by - 0.03 * h)]
    top = (x - 0.02 * h, gy - 1.30 * h)

    def swing(end, out):
        """From a handle over the head: a Bezier curve that bows [out] and arrives level at the top."""
        p = (end, (end[0] + out * h, end[1] - 0.34 * h), (top[0] + out * 1.5 * h, top[1]), top)
        return [tuple(sum(c * q[i] for c, q in zip(((1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t ** 3), p)) for i in (0, 1))
                for t in [i / 24 for i in range(25)]]

    ropes = [stroke_line(swing(end, out), 0.02 * h) for end, out in zip(ends, (0.30, -0.30))]
    assert min(r.bounds[1] for r in ropes) < f.body.shape.bounds[1] - 0.05 * h, 'the rope hits the head'
    return f, ropes, unary_union(handles)


def kettlebell(x, gy, m):
    """A 16 kg kettlebell, 0.28 m high."""
    ball = Point(x, gy - 0.10 * m).buffer(0.105 * m, quad_segs=12).intersection(box(x - m, gy - m, x + m, gy))
    ring = affinity.scale(Point(x, gy - 0.215 * m).buffer(0.075 * m, quad_segs=10), 1, 0.9)
    return ball.union(ring.difference(affinity.scale(Point(x, gy - 0.215 * m).buffer(0.045 * m, quad_segs=8), 1, 0.9)))


def dumbbell(x, gy, m):
    """A hexagonal dumbbell that lies on the floor, seen from the side."""
    r = 0.07 * m
    ends = [box(x + s * 0.12 * m - 0.05 * m, gy - 2 * r, x + s * 0.12 * m + 0.05 * m, gy).buffer(-0.02 * m).buffer(0.02 * m) for s in (-1, 1)]
    return unary_union(ends + [taper((x - 0.1 * m, gy - r), (x + 0.1 * m, gy - r), 0.02 * m, 0.02 * m)])
