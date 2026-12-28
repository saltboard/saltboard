# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The bikes with their riders: road, gravel, mountain and the one on a trainer, side view facing right.

So the drive side shows: the chain runs from the big ring at the cranks to the cassette. Every function takes the rear hub's x,
the ground line gy under the tyres and the wheel radius r, and returns the shapes that `add_bike` paints."""
import math

from shapely import affinity
from shapely.geometry import LineString, Point, box
from shapely.ops import unary_union

from figures import ground_shadow
from land_figures import FOOT, HEEL, SOLE, TOE, helmet
from water_figures import HEAD, person

RIDER = 1.78  # metres


def _cap(a, b, w):
    return LineString([a, b]).buffer(w / 2, quad_segs=10)


def _tyre(c, r, inner):
    return Point(c).buffer(r, quad_segs=32).difference(Point(c).buffer(r * inner, quad_segs=32))


def bike_shadow(x0, gy, r, wheel=0.67, base=0.99):
    """The small flat shadow under the wheels: `road_bike`, `gravel_bike` and `trainer_bike` with the defaults, `mtb` with
    wheel=0.74, base=1.2 (wheel diameter and wheelbase in metres)."""
    m = 2 * r / wheel
    return ground_shadow(x0 + base / 2 * m, gy + 0.4, base / 2 * m + 0.9 * r, 1.4)


def _drive(rear, bb, m):
    """The big ring, the cassette and the two runs of the chain between them."""
    ring, sprocket = 0.092 * m, 0.045 * m
    w = 0.016 * m
    ux, uy = bb[0] - rear[0], bb[1] - rear[1]
    ln = math.hypot(ux, uy)
    nx, ny = -uy / ln, ux / ln
    runs = [_cap((rear[0] + s * nx * sprocket, rear[1] + s * ny * sprocket), (bb[0] + s * nx * ring, bb[1] + s * ny * ring), w)
            for s in (1, -1)]
    return unary_union(runs + [_tyre(bb, ring, 0.72), Point(bb).buffer(0.03 * m), Point(rear).buffer(sprocket)])


def _rider(m, hip, neck, pedals, hands, tilt, look, build):
    """A rider with the balls of both feet on the [pedals] and both [hands] on the bar. [tilt]: how far each toe points down.
    Returns dict(rider, helmet, shoes, mittens)."""
    h = RIDER * m
    feet, soles = [], []
    for pedal, down in zip(pedals, tilt):
        c, s = math.cos(math.radians(down)), math.sin(math.radians(down))
        heel, toe, ball = [((dx * c - dy * s), (dx * s + dy * c)) for dx, dy in ((HEEL, SOLE), (TOE, SOLE), (0.07, SOLE + FOOT))]
        feet.append((pedal[0] - ball[0] * h, pedal[1] - ball[1] * h))
        soles.append((heel, toe))
    body = person(h, hip, neck, feet, hands, (-1, -1), (1, 1), soles, shoulders=0.015, hips=0.01, look=look, build=build,
                  throat=(0.84, 1.75))
    assert all(25 <= k <= 125 for k in body.knee_flex), 'the saddle does not fit the rider: %s' % (body.knee_flex,)
    return dict(rider=body.shape, helmet=helmet(body.head, HEAD * h, tilt=-4), shoes=unary_union(body.shoes),
                mittens=unary_union([Point(p).buffer(0.034 * h, quad_segs=6) for p in hands]))


def road_bike(x0, gy, r, tyre=0.84):
    """A road bike in real proportions (a 0.67 m wheel, 0.99 m wheelbase, 0.4 m chainstay, saddle 0.95 m and hoods 0.89 m
    above the ground), its rider seated with the hands on the hoods. Returns dict(frame, wheels, parts, rider, helmet, shoes, mittens)
    and where the lights are (front, rear)."""
    m = 2 * r / 0.67  # units per metre

    def P(dx, up):
        return (x0 + dx * m, gy - up * m)

    rear, front, bb, seat = P(0, 0.335), P(0.99, 0.335), P(0.40, 0.265), P(0.21, 0.90)
    head_top, head_low = P(0.84, 0.86), P(0.865, 0.74)
    w = 0.035 * m
    frame = unary_union([_cap(rear, bb, w * 0.8), _cap(bb, seat, w), _cap(P(0.225, 0.84), rear, w * 0.7),
                         _cap(P(0.222, 0.84), P(0.842, 0.835), w), _cap(head_low, bb, w * 1.2), _cap(head_top, head_low, w * 1.5),
                         _cap(head_low, front, w)])
    hood = P(0.93, 0.89)
    bar = unary_union([_cap(head_top, hood, w * 0.9), _cap(hood, P(0.95, 0.81), w * 0.9), _cap(P(0.95, 0.81), P(0.91, 0.76), w * 0.9)])
    saddle = _cap(P(0.13, 0.955), P(0.28, 0.955), w * 1.3)
    ang, crank = math.radians(22), 0.17
    pedals = [P(0.40 + s * crank * math.cos(ang), 0.265 - s * crank * math.sin(ang)) for s in (1, -1)]
    parts = unary_union([bar, saddle, _cap(*pedals, w * 0.8), _drive(rear, bb, m), Point(front).buffer(w)])
    people = _rider(m, P(0.22, 1.035), P(0.62, 1.37), pedals, (hood, P(0.91, 0.90)), (0, 14), -12, 0.72)
    return dict(frame=frame, wheels=unary_union([_tyre(c, r, tyre) for c in (rear, front)]), parts=parts, front=Point(P(0.99, 0.83)).buffer(0.02 * m),
                rear=Point(P(0.165, 0.86)).buffer(0.02 * m), **people)


def gravel_bike(x0, gy, r):
    """A gravel bike: `road_bike` on wider tyres (about 45 mm), with drops that flare out."""
    b = road_bike(x0, gy, r, tyre=0.76)
    m = 2 * r / 0.67

    def P(dx, up):
        return (x0 + dx * m, gy - up * m)

    b['parts'] = unary_union([b['parts'], _cap(P(0.92, 0.77), P(0.89, 0.73), 0.03 * m)])
    return b


def mtb(x0, gy, r):
    """A full-suspension mountain bike on flat ground (the scene turns it with the slope): 29-inch wheels on wide tyres, a
    1.2 m wheelbase, a suspension fork under the head tube and a rear shock, a wide flat bar 1.05 m up, the saddle lowered. The
    rider stands on level pedals, knees and elbows bent, the hips back over the saddle."""
    m = 2 * r / 0.74

    def P(dx, up):
        return (x0 + dx * m, gy - up * m)

    w = 0.04 * m
    rear, front, bb = P(0, 0.37), P(1.20, 0.37), P(0.44, 0.33)
    head_top, head_low = P(0.965, 1.0), P(1.02, 0.84)
    # The top tube meets the head tube at its top and the down tube at its foot.
    frame = unary_union([_cap(bb, P(0.33, 0.72), w), _cap(P(0.33, 0.70), P(0.975, 0.96), w * 1.1), _cap(P(1.008, 0.87), bb, w * 1.4),
                         _cap(head_top, head_low, w * 1.9), _cap(rear, P(0.40, 0.48), w * 0.9), _cap(rear, bb, w * 0.9),
                         _cap(P(0.20, 0.55), P(0.52, 0.72), w * 0.8), _cap(rear, P(0.20, 0.55), w * 0.8)])
    fork = unary_union([_cap(head_low, front, w * 1.05), _cap(P(1.035, 0.80), P(1.11, 0.60), w * 1.7)])
    bar = unary_union([_cap(head_top, P(0.98, 1.06), w), _cap(P(0.93, 1.06), P(1.03, 1.06), w * 1.1)])
    seat = unary_union([_cap(P(0.33, 0.72), P(0.30, 0.82), w * 0.7), _cap(P(0.21, 0.83), P(0.37, 0.83), w * 1.2)])
    pedals = (P(0.61, 0.33), P(0.27, 0.33))
    parts = unary_union([fork, bar, seat, _cap(P(0.38, 0.60), P(0.56, 0.70), w * 1.4), _cap(*pedals, w * 0.8), _drive(rear, bb, m),
                         Point(front).buffer(w)])
    people = _rider(m, P(0.24, 1.10), P(0.66, 1.41), pedals, (P(1.0, 1.06), P(0.98, 1.07)), (-4, 4), -16, 0.74)
    return dict(frame=frame, wheels=unary_union([_tyre(c, r, 0.74) for c in (rear, front)]), parts=parts, front=Point(P(1.07, 1.03)).buffer(0.02 * m),
                rear=Point(P(0.21, 0.76)).buffer(0.02 * m), **people)


def trainer_bike(x0, gy, r):
    """A road bike on a direct-drive trainer: the frame clamped on the flywheel in place of the rear wheel, the front wheel on
    a block; indoors the rider wears no helmet."""
    b = road_bike(x0, gy, r)
    m = 2 * r / 0.67

    def P(dx, up):
        return (x0 + dx * m, gy - up * m)

    rear, front = P(0, 0.335), P(0.99, 0.335)
    b['wheels'] = _tyre(front, r, 0.84)
    unit = Point(rear).buffer(0.20 * m, quad_segs=24)
    legs = unary_union([_cap(P(-0.05, 0.25), P(-0.30, 0.0), 0.04 * m), _cap(P(0.05, 0.25), P(0.28, 0.0), 0.04 * m),
                        _cap(P(-0.36, 0.0), P(0.34, 0.0), 0.04 * m)])
    riser = box(front[0] - 0.16 * m, gy - 0.05 * m, front[0] + 0.16 * m, gy).buffer(0.01 * m)
    b['trainer'] = unary_union([unit.difference(Point(rear).buffer(0.07 * m, quad_segs=16)), legs, riser])
    del b['helmet']
    return b


def turned(b, degrees, origin):
    """The bike and its rider turned with the slope around [origin], where the rear wheel stands."""
    return {k: affinity.rotate(g, degrees, origin=origin) for k, g in b.items()}


def add_bike(sc, b, frame='accent'):
    """Paints a bike: wheels and parts in ink, the frame and the helmet in the [frame] colour, then the rider with
    white shoes, which keep the pedalling feet readable in front of the chain."""
    sc.gear(b['wheels'], 'ink')
    if 'trainer' in b:
        sc.gear(b['trainer'], 'ink', 0.8, 0.75)
    sc.gear(b['frame'], frame)
    sc.gear(b['parts'], 'ink')
    sc.figure(b['rider'])
    sc.gear(b['shoes'], 'deck')
    if 'helmet' in b:
        sc.gear(b['helmet'], frame)
