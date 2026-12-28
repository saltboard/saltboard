# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The people of the water scenes (water.py): one-colour silhouettes posed by their joints.

Unlike `figures.rider`, a `person` has shoulders and hips of their own width, since a board rider stands sideways and shows
the chest, and feet with a heel and a toe. Every joint is given and nothing is stretched: a hand or foot that its limb
cannot reach fails generation. A `Body` keeps its joints, so that the scene can check that the hands are on the grip and
the feet on the board.
"""
import math
from dataclasses import dataclass

from shapely.geometry import LineString, Point, Polygon
from shapely.ops import unary_union

# Lengths and radii as shares of the standing height.
THIGH, SHIN = 0.245, 0.245
UPPER_ARM, FOREARM = 0.17, 0.165
HEAD, NECK = 0.074, 0.135  # the head's radius; from the base of the neck to the middle of the head


@dataclass
class Body:
    """A person: the silhouette and its joints, the front limb first."""

    shape: object
    head: tuple
    hip: tuple
    feet: tuple
    hands: tuple
    knee_flex: tuple  # degrees each knee is bent, 0 = straight


def taper(a, b, ra, rb):
    """A limb: the convex hull of a circle of radius [ra] at [a] and one of radius [rb] at [b]."""
    return unary_union([Point(a).buffer(ra, quad_segs=10), Point(b).buffer(rb, quad_segs=10)]).convex_hull


def two_bones(root, end, l1, l2, bend, what):
    """The middle joint of a limb from [root] to [end]; [bend] +1 or -1 is the side it bulges to (+1 = to the right of
    the direction from root to end on the screen). A limb that would have to stretch fails generation."""
    dx, dy = end[0] - root[0], end[1] - root[1]
    d = math.hypot(dx, dy)
    assert abs(l1 - l2) < d <= l1 + l2 + 1e-6, '%s: %.1f long, needs %.1f' % (what, l1 + l2, d)
    t = math.acos(min(1.0, (l1 * l1 + d * d - l2 * l2) / (2 * l1 * d)))
    a = math.atan2(dy, dx) + bend * t
    return root[0] + l1 * math.cos(a), root[1] + l1 * math.sin(a)


def flex(root, joint, end):
    """How far a joint is bent, in degrees: 0 for a straight limb."""
    a = math.atan2(joint[1] - root[1], joint[0] - root[0])
    b = math.atan2(end[1] - joint[1], end[0] - joint[0])
    return abs((math.degrees(b - a) + 180) % 360 - 180)


def person(h, hip, neck, feet, hands, knees, elbows, soles, shoulders=0.0, hips=0.0, look=0.0, build=1.0, arms=(1.0, 1.0)):
    """A person of standing height [h].

    [hip] and [neck] are the ends of the spine; [feet] are the two ankles and [hands] the two hands, front first; [knees]
    and [elbows] say to which side each joint bulges (`two_bones`). [soles]: the heel and the toe of each foot, relative to
    its ankle, as shares of h. [shoulders] and [hips] are the half widths that show, as shares of h: about 0.1 and 0.05 when
    the chest faces the viewer, 0 from the side; the front one lies on the side of the front hand. [look] tilts the head
    from the line of the spine, in degrees. [arms]: the length that shows of an arm that also points at the viewer."""
    sx, sy = neck[0] - hip[0], neck[1] - hip[1]
    length = math.hypot(sx, sy)
    ux, uy = sx / length, sy / length
    side = 1 if (feet[0][0] - feet[1][0]) * -uy >= 0 else -1
    ax, ay = -uy * side, ux * side  # across the spine, to the front

    def across(p, w, down=0.0):
        return (p[0] + ax * w * h - ux * down * h, p[1] + ay * w * h - uy * down * h)

    shoulder = [across(neck, w, 0.035) for w in (shoulders, -shoulders)]
    socket = [across(hip, w) for w in (hips, -hips)]
    r = h * build
    chest = [Point(p).buffer(0.058 * r) for p in shoulder]
    waist = [Point(p).buffer(0.062 * r) for p in socket]
    middle = Point((hip[0] + 0.62 * sx, hip[1] + 0.62 * sy)).buffer((0.078 + 0.45 * shoulders) * r)
    parts = [unary_union(chest + waist + [middle]).convex_hull]
    a = math.atan2(sy, sx) + math.radians(look)
    head = (neck[0] + math.cos(a) * NECK * h, neck[1] + math.sin(a) * NECK * h)
    parts += [Point(head).buffer(HEAD * h, quad_segs=16), taper(neck, head, 0.045 * r, 0.036 * r)]
    bent = []
    for i in (0, 1):
        knee = two_bones(socket[i], feet[i], THIGH * h, SHIN * h, knees[i], 'leg %d' % i)
        bent.append(flex(socket[i], knee, feet[i]))
        parts += [taper(socket[i], knee, 0.062 * r, 0.047 * r), taper(knee, feet[i], 0.047 * r, 0.03 * r)]
        heel, toe = [(feet[i][0] + dx * h, feet[i][1] + dy * h) for dx, dy in soles[i]]
        parts.append(unary_union([Point(feet[i]).buffer(0.03 * r), Point(heel).buffer(0.02 * r),
                                  Point(toe).buffer(0.018 * r)]).convex_hull)
        elbow = two_bones(shoulder[i], hands[i], UPPER_ARM * h * arms[i], FOREARM * h * arms[i], elbows[i], 'arm %d' % i)
        parts += [taper(shoulder[i], elbow, 0.041 * r, 0.032 * r), taper(elbow, hands[i], 0.032 * r, 0.025 * r),
                  Point(hands[i]).buffer(0.029 * r)]
    # A closing pass fills the notches where the limbs meet the body.
    shape = unary_union(parts).buffer(0.022 * h, quad_segs=8).buffer(-0.022 * h, quad_segs=8)
    return Body(shape, head, tuple(hip), tuple(feet), tuple(hands), tuple(bent))


def frame(x, y, h, facing=1, rot=0.0):
    """Maps a pose to the screen: (forward, up) in shares of [h] from the point (x, y) between the feet, turned by [rot]
    degrees (positive = the nose of the board points down)."""
    c, s = math.cos(math.radians(rot)), math.sin(math.radians(rot))

    def at(forward, up):
        fx, fy = forward * c + up * s, forward * s - up * c
        return (x + facing * fx * h, y + fy * h)

    return at


def line_shape(a, b, w):
    return LineString([a, b]).buffer(w / 2, quad_segs=8)


def polygon(points, r=0.0):
    return Polygon(points).buffer(r, quad_segs=6)
