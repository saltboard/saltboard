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


def _shin_width(h, build):
    return 0.095 * h * build


def rider(hip, neck, feet, hands, h=40.0, knee_bend=(-1, -1), elbow_bend=(1, 1), head_tilt=0.0, build=1.0):
    """A rider silhouette.

    hip, neck: torso joints; feet, hands: two points each (front first); the feet are the ankles. h: standing height
    (feet to the top of the head), which sets the limb lengths and widths. knee_bend / elbow_bend: IK side per limb.
    head_tilt: degrees the head leans from the neck->hip line (positive = towards +x). build: thickness of the limbs
    and torso.

    Limbs are tapered capsules, wide at the body and narrow at the hands and feet (radii as fractions of the limb's
    width): thigh 0.5 -> 0.42, shin 0.5 -> 0.34, upper arm 0.5 -> 0.42, forearm 0.42 -> 0.36. A closing pass rounds
    the joints, so the outline has no lumps where the parts meet.
    """
    thigh, shin = 0.25 * h, 0.25 * h
    upper, fore = 0.17 * h, 0.16 * h
    w_torso, w_leg, w_shin, w_arm = (0.17 * h * build, 0.115 * h * build, _shin_width(h, build), 0.075 * h * build)
    head_r = 0.085 * h * (0.5 + 0.5 * build)
    parts = []
    # torso: a capsule from the hip to the neck, a little wider at the chest
    parts.append(_cap(hip, neck, w_torso))
    chest = (hip[0] + (neck[0] - hip[0]) * 0.7, hip[1] + (neck[1] - hip[1]) * 0.7)
    parts.append(Point(chest).buffer(w_torso * 0.5, quad_segs=12))
    # head above the neck, along the spine
    sx, sy = neck[0] - hip[0], neck[1] - hip[1]
    sl = math.hypot(sx, sy) or 1.0
    ang = math.atan2(sy, sx) + math.radians(head_tilt)
    hc = (neck[0] + math.cos(ang) * head_r * 1.45, neck[1] + math.sin(ang) * head_r * 1.45)
    parts.append(Point(hc).buffer(head_r, quad_segs=16))
    parts.append(_cap(neck, hc, w_arm * 1.1))
    # legs
    for foot, bend in zip(feet, knee_bend):
        knee = ik(hip, foot, thigh, shin, bend)
        parts.append(taper(hip, knee, 0.5 * w_leg, 0.42 * w_leg))
        parts.append(taper(knee, foot, 0.5 * w_shin, 0.34 * w_shin))
    # arms from the shoulder (just below the neck)
    shoulder = (neck[0] - sx / sl * w_torso * 0.25, neck[1] - sy / sl * w_torso * 0.25)
    for hand, bend in zip(hands, elbow_bend):
        elbow = ik(shoulder, hand, upper, fore, bend)
        parts.append(taper(shoulder, elbow, 0.5 * w_arm, 0.42 * w_arm))
        parts.append(taper(elbow, hand, 0.42 * w_arm, 0.36 * w_arm))
    g = unary_union(parts).buffer(0.6, quad_segs=8).buffer(-0.6, quad_segs=8)
    return g.buffer(0.15, quad_segs=6).buffer(-0.15, quad_segs=6)


def along(origin, rot_deg, dx, dy=0.0):
    """The point dx along and dy across a line through origin at rot_deg (screen rotation, as shapely's rotate
    on y-down coordinates: positive turns clockwise on screen)."""
    r = math.radians(rot_deg)
    return (origin[0] + dx * math.cos(r) - dy * math.sin(r), origin[1] + dx * math.sin(r) + dy * math.cos(r))


def swimmer(x, y, s=1.0, facing=1):
    """A freestyle swimmer at the waterline y, travelling towards `facing` (+1 = right): the head with the cap,
    the shoulder and back just breaking the surface, one arm recovering with a high elbow towards its entry in
    front of the head. Returns (body, cap); the underwater part is left out, the sea covers it."""
    def g(pts):
        return [(x + facing * px * s, y + py * s) for px, py in pts]

    head_c = g([(7, -2.2)])[0]
    head = Point(head_c).buffer(4.2 * s, quad_segs=16)
    cap = head.intersection(box(head_c[0] - 6 * s, head_c[1] - 6 * s, head_c[0] + 6 * s, head_c[1] - 0.6 * s))
    if facing > 0:
        cap = cap.difference(Point(head_c[0] + 3.4 * s, head_c[1] + 0.4 * s).buffer(2.0 * s))
    back = affinity.scale(Point(g([(-9, 1.2)])[0]).buffer(1, quad_segs=24), 13 * s, 3.2 * s)
    sh, el, ha = g([(0, -0.5), (-3, -12), (10, -7)])
    arm = unary_union([_cap(sh, el, 3.0 * s), _cap(el, ha, 2.7 * s), Point(ha).buffer(1.6 * s)])
    body = unary_union([head, back, arm]).intersection(box(-1e4, -1e4, 1e4, y + 0.8 * s))
    return body, cap


def mirror(g, x, facing):
    return g if facing > 0 else affinity.scale(g, -1, 1, origin=(x, 0))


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
