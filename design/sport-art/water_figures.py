# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The person that every figure is built on (water.py, land_figures.py, gym_figures.py): a one-colour silhouette posed by its joints.

A `person` has shoulders and hips of their own width, since a board rider stands sideways and shows the chest, and feet with a heel and a toe. Every joint is given and nothing is stretched: a hand or foot that its limb
cannot reach fails generation. A `Body` keeps its joints, so that the scene can check that the hands are on the grip and
the feet on the board.
"""
import math
from dataclasses import dataclass

from shapely.geometry import Point, Polygon
from shapely.ops import unary_union

from figures import ik, taper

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
    elbow_flex: tuple  # the same for the elbows
    shoes: tuple  # the shape of each foot


def two_bones(root, end, l1, l2, bend, what):
    """The middle joint of a limb (`figures.ik`). A limb that would have to stretch fails generation."""
    d = math.dist(root, end)
    assert abs(l1 - l2) < d <= l1 + l2 + 1e-6, '%s: %.1f long, needs %.1f' % (what, l1 + l2, d)
    return ik(root, end, l1, l2, bend)


def flex(root, joint, end):
    """How far a joint is bent, in degrees: 0 for a straight limb."""
    a = math.atan2(joint[1] - root[1], joint[0] - root[0])
    b = math.atan2(end[1] - joint[1], end[0] - joint[0])
    return abs((math.degrees(b - a) + 180) % 360 - 180)


def person(h, hip, neck, feet, hands, knees, elbows, soles, shoulders=0.0, hips=0.0, look=0.0, build=1.0, arms=(1.0, 1.0),
           legs=(1.0, 1.0), skull=1.0, throat=(1.0, 1.0), waist=None, elbow_r=0.032, closing=0.022):
    """A person of standing height [h].

    [hip] and [neck] are the ends of the spine; [feet] are the two ankles and [hands] the two hands, front first; [knees]
    and [elbows] say to which side each joint bulges (`two_bones`). [soles]: the heel and the toe of each foot, relative to
    its ankle, as shares of h. [shoulders] and [hips] are the half widths that show, as shares of h: about 0.1 and 0.05 when
    the chest faces the viewer, 0 from the side; the front one lies on the side of the front hand. [look] tilts the head
    from the line of the spine, in degrees. [arms] and [legs]: the length that shows of a limb that also points at the viewer.
    [skull]: the size of the head, for a figure that is drawn larger than the others. [throat]: the length and the width of the
    neck. [waist]: the radius of the trunk between the ribs and the hips, as a share of h, for a figure that would look like a tube.
    [elbow_r]: the radius of the elbows, and [closing]: how wide a notch between the limbs may be and still be filled, both as shares of h."""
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
    pelvis = [Point(p).buffer(0.062 * r) for p in socket]
    middle = Point((hip[0] + 0.62 * sx, hip[1] + 0.62 * sy)).buffer((0.078 + 0.45 * shoulders) * r)
    if waist:
        narrow = Point((hip[0] + 0.27 * sx, hip[1] + 0.27 * sy)).buffer(waist * r)
        parts = [unary_union(chest + [middle, narrow]).convex_hull, unary_union(pelvis + [narrow]).convex_hull]
    else:
        parts = [unary_union(chest + pelvis + [middle]).convex_hull]
    a = math.atan2(sy, sx) + math.radians(look)
    head = (neck[0] + math.cos(a) * NECK * throat[0] * h, neck[1] + math.sin(a) * NECK * throat[0] * h)
    parts += [Point(head).buffer(HEAD * h * skull, quad_segs=16), taper(neck, head, 0.045 * throat[1] * r, 0.036 * throat[1] * r)]
    bent, elbow_flex, shoes = [], [], []
    for i in (0, 1):
        knee = two_bones(socket[i], feet[i], THIGH * h * legs[i], SHIN * h * legs[i], knees[i], 'leg %d' % i)
        bent.append(flex(socket[i], knee, feet[i]))
        parts += [taper(socket[i], knee, 0.062 * r, 0.047 * r), taper(knee, feet[i], 0.047 * r, 0.03 * r)]
        heel, toe = [(feet[i][0] + dx * h, feet[i][1] + dy * h) for dx, dy in soles[i]]
        shoes.append(unary_union([Point(feet[i]).buffer(0.03 * r), Point(heel).buffer(0.02 * r),
                                  Point(toe).buffer(0.018 * r)]).convex_hull)
        elbow = two_bones(shoulder[i], hands[i], UPPER_ARM * h * arms[i], FOREARM * h * arms[i], elbows[i], 'arm %d' % i)
        elbow_flex.append(flex(shoulder[i], elbow, hands[i]))
        parts += [taper(shoulder[i], elbow, 0.041 * r, elbow_r * r), taper(elbow, hands[i], elbow_r * r, 0.025 * r),
                  Point(hands[i]).buffer(0.029 * r)]
    # A closing pass fills the notches where the limbs meet the body.
    shape = unary_union(parts + shoes).buffer(closing * h, quad_segs=8).buffer(-closing * h, quad_segs=8)
    return Body(shape, head, tuple(hip), tuple(feet), tuple(hands), tuple(bent), tuple(elbow_flex), tuple(shoes))


def frame(x, y, h, facing=1, rot=0.0):
    """Maps a pose to the screen: (forward, up) in shares of [h] from the point (x, y) between the feet, turned by [rot]
    degrees (positive = the nose of the board points down)."""
    c, s = math.cos(math.radians(rot)), math.sin(math.radians(rot))

    def at(forward, up):
        fx, fy = forward * c + up * s, forward * s - up * c
        return (x + facing * fx * h, y + fy * h)

    return at


def polygon(points, r=0.0):
    return Polygon(points).buffer(r, quad_segs=6)
