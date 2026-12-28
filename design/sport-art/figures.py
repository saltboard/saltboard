# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Small flat rider figures of the court and pool scenes and the geometry that all figures share.

A rider is a one-colour silhouette built from tapered capsules (limbs), a capsule (torso) and a circle (head), posed by
a few joints: the hip, the neck, the two feet and the two hands. Knees and elbows are solved with two-bone IK, so the limbs always
connect whatever the pose, and the proportions stay the same in every scene. Coordinates are screen coordinates
(y grows down). Drawn for Saltboard: no third-party art.
"""
import math

from shapely import affinity
from shapely.geometry import LineString, Point, box
from shapely.ops import unary_union


def _cap(a, b, w):
    return LineString([a, b]).buffer(w / 2, quad_segs=10)


def taper(a, b, ra, rb):
    """A tapered capsule: the convex hull of a circle of radius ra at a and one of radius rb at b."""
    return Point(a).buffer(ra, quad_segs=10).union(Point(b).buffer(rb, quad_segs=10)).convex_hull


def ik(root, end, l1, l2, bend):
    """Middle joint of a two-bone chain from root to end; bend = +1 / -1 picks the side the joint bulges to
    (+1 = to the right of the root->end direction in screen coordinates)."""
    dx, dy = end[0] - root[0], end[1] - root[1]
    d = math.hypot(dx, dy)
    d = max(min(d, l1 + l2 - 1e-6), abs(l1 - l2) + 1e-6)
    a = math.atan2(dy, dx)
    # law of cosines: angle at the root between the chain and the first bone
    cos_t = (l1 * l1 + d * d - l2 * l2) / (2 * l1 * d)
    t = math.acos(max(-1.0, min(1.0, cos_t)))
    ang = a + bend * t
    return root[0] + l1 * math.cos(ang), root[1] + l1 * math.sin(ang)


def ground_shadow(cx, cy, rx, ry):
    """A flat elliptical shadow centred at (cx, cy) with radii rx and ry."""
    return affinity.scale(Point(cx, cy).buffer(1.0, quad_segs=24), rx, ry)


def stroke_line(pts, w):
    return LineString(pts).buffer(w / 2, quad_segs=8, cap_style='round')


def treadmill(x, gy, s=1.0):
    """A treadmill, the runner facing right: a long low deck (its belt about 2 m, a little stretched so that a whole stride fits)
    with a roller at each end, two uprights at the front up to a console at about 1.3 m, side handrails. s = units per metre.
    Returns (frame, belt)."""
    L = 2.1 * s
    deck_top = gy - 0.2 * s
    belt = box(x - L / 2, deck_top, x + L / 2, deck_top + 0.05 * s)
    base = unary_union([box(x - L / 2 - 0.05 * s, deck_top + 0.05 * s, x + L / 2 + 0.1 * s, gy - 0.03 * s)
                        .buffer(0.02 * s),
                        Point(x - L / 2, deck_top + 0.06 * s).buffer(0.08 * s),
                        Point(x + L / 2, deck_top + 0.06 * s).buffer(0.08 * s)])
    up_base = (x + L / 2 - 0.05 * s, deck_top)
    top = (x + L / 2 - 0.25 * s, gy - 1.3 * s)
    upright = _cap(up_base, top, 0.05 * s)
    console = affinity.rotate(box(top[0] - 0.22 * s, top[1] - 0.12 * s, top[0] + 0.12 * s, top[1] + 0.04 * s)
                              .buffer(0.02 * s), -18, origin=top)
    rail = _cap((x + L / 2 - 0.18 * s, gy - 1.05 * s), (x + L / 2 - 0.6 * s, gy - 1.02 * s), 0.035 * s)
    return unary_union([base, upright, console, rail]), belt
