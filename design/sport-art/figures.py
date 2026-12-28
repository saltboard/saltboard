# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Small flat rider figures of the snow, court and pool scenes and the geometry that all figures share.

A rider is a one-colour silhouette built from tapered capsules (limbs), a capsule (torso) and a circle (head), posed by
a few joints: the hip, the neck, the two feet and the two hands. Knees and elbows are solved with two-bone IK, so the limbs always
connect whatever the pose, and the proportions stay the same in every scene. Coordinates are screen coordinates
(y grows down). Drawn for Saltboard: no third-party art.
"""
import math

from shapely import affinity
from shapely.geometry import LineString, Point, Polygon, box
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


# ------------------------------------------------------------------ snow and board-family figures (families.py)
# Every figure below takes an `origin` and a `rot` (degrees, screen rotation of the ground under the feet, positive =
# descending to the right) and is posed in the ground's own frame: x along the ground (forwards), y across it (negative
# = up, away from the snow or deck). `along` maps that frame to the screen. Travelling right unless mirrored.


def _frame(origin, rot):
    return lambda dx, dy: along(origin, rot, dx, dy)


def ski(origin, rot, length, at=0.0, lift=0.0, w=1.7, tip=2.4, heel_up=0.0):
    """A ski in the ground frame: its centre `at` along the ground from origin, its base `lift` above it; the tip
    (front, +x) turns up by `tip`. heel_up tilts it (degrees, tail up) for a ski in the air."""
    P = _frame(origin, rot + heel_up)
    a, b = at - length * 0.47, at + length * 0.53
    pts = [P(a, -lift), P(b - 4.5, -lift), P(b - 2.2, -lift - tip * 0.35), P(b, -lift - tip)]
    return stroke_line(pts, w)


def stroke_line(pts, w):
    return LineString(pts).buffer(w / 2, quad_segs=8, cap_style='round')


def pole(hand, tip, w=0.9, basket=1.4):
    """A ski or trekking pole from the grip at `hand` to `tip`, a small basket a little above the tip."""
    bx = (hand[0] + (tip[0] - hand[0]) * 0.9, hand[1] + (tip[1] - hand[1]) * 0.9)
    return unary_union([_cap(hand, tip, w), Point(bx).buffer(basket, quad_segs=8)])


def pole_towards(hand, towards, length):
    """The tip of a pole of `length` held at `hand`, pointing at `towards`."""
    dx, dy = towards[0] - hand[0], towards[1] - hand[1]
    d = math.hypot(dx, dy) or 1.0
    return (hand[0] + dx / d * length, hand[1] + dy / d * length)


def alpine_skier(origin, rot, h=40.0):
    """A downhill skier on a piste falling at `rot`, travelling right: skis parallel and about hip width apart (seen
    from the side the uphill ski leads by half a boot), ankles and knees flexed so the shins press into the boot
    tongues, the body perpendicular to the slope with the hips over the middle of the feet, hands forward at waist
    height and the poles pointing back, tips clear of the snow. Ski about the skier's height minus a head, pole about
    0.68 of the height. Returns (body, skis, poles)."""
    k = h / 40.0
    P = _frame(origin, rot)
    feet = (P(1.4 * k, -2.0 * k), P(-0.4 * k, -2.0 * k))
    hip = P(-1.6 * k, -19.4 * k)
    neck = P(3.0 * k, -33.6 * k)
    hands = (P(10.5 * k, -21.5 * k), P(8.5 * k, -20.8 * k))
    body = rider(hip=hip, neck=neck, feet=feet, hands=hands, h=h, knee_bend=(-1, -1), elbow_bend=(1, 1),
                 head_tilt=8)
    skis = unary_union([ski(origin, rot, 0.92 * h, at=1.4 * k, lift=0.6 * k, w=1.7 * k),
                        ski(origin, rot, 0.92 * h, at=-0.4 * k, lift=0.0, w=1.7 * k)])
    poles = unary_union([pole(hd, pole_towards(hd, P(-14 * k, -3 * k), 0.66 * h), 0.9 * k, 1.3 * k)
                         for hd in hands])
    return body, skis, poles


def snowboarder(origin, rot, h=40.0):
    """A snowboarder riding down a slope falling at `rot`, nose to the right: sideways on the board, feet on the
    bindings about shoulder width apart (0.3 of the height) straddling the centre, knees and ankles bent with the hips
    centred between the feet, shoulders in line with the board, the front arm reaching towards the nose, the back arm
    relaxed over the tail, the head turned down the hill. Returns (body, board, bindings)."""
    k = h / 40.0
    P = _frame(origin, rot)
    half = 6.2 * k
    lift = 2.6 * k
    feet = (P(half, -lift), P(-half, -lift))
    hip = P(0.0, -19.2 * k)
    neck = P(0.8 * k, -33.6 * k)
    hands = (P(13.5 * k, -21 * k), P(-11.5 * k, -19.5 * k))
    body = rider(hip=hip, neck=neck, feet=feet, hands=hands, h=h, knee_bend=(-1, 1), elbow_bend=(1, -1),
                 head_tilt=12)
    L = 0.86 * h
    # thin side-on board: both ends turned up (twin), no fins
    pts = [(-L / 2, -2.6 * k), (-L / 2 + 3.5 * k, 0), (L / 2 - 3.5 * k, 0), (L / 2, -2.6 * k)]
    deck = LineString(pts).buffer(1.15 * k, quad_segs=6, cap_style='round')
    deck = affinity.translate(affinity.rotate(deck, rot, origin=(0, 0)), origin[0], origin[1])
    binds = unary_union([_cap(P(x - 1.6 * k, -1.6 * k), P(x + 1.6 * k, -1.6 * k), 2.4 * k) for x in (half, -half)])
    return body, deck, binds


def ski_tourer(origin, rot, h=40.0):
    """A ski tourer skinning up a slope rising to the right (rot negative): upright, a slight forward lean, the front
    ski sliding ahead, the back heel lifted off its ski (the touring binding pivots at the toe, the ski stays flat on
    the snow), the pole opposite the front foot planted beside it, a backpack. Returns (body, skis, poles)."""
    k = h / 40.0
    P = _frame(origin, rot)
    # gravity-upright body: built in screen coordinates around the frame's points
    ff, bf = P(6.5 * k, -1.8 * k), P(-6.5 * k, -1.8 * k)
    bf = (bf[0] + 0.8 * k, bf[1] - 2.6 * k)  # heel up: the boot pivots on its toe
    mid = ((ff[0] + bf[0]) / 2, (ff[1] + bf[1]) / 2)
    hip = (mid[0] - 0.6 * k, mid[1] - 18.0 * k)
    neck = (hip[0] + 4.2 * k, hip[1] - 14.6 * k)
    hand_f, hand_b = (hip[0] + 9.5 * k, hip[1] - 2.0 * k), (hip[0] - 6.0 * k, hip[1] - 1.0 * k)
    body = rider(hip=hip, neck=neck, feet=(ff, bf), hands=(hand_f, hand_b), h=h, knee_bend=(-1, -1),
                 elbow_bend=(1, -1), head_tilt=4)
    pack = affinity.rotate(box(hip[0] - 5.6 * k, hip[1] - 13.5 * k, hip[0] - 0.6 * k, hip[1] - 2.5 * k)
                           .buffer(1.2 * k), 14, origin=hip)
    skis = unary_union([ski(origin, rot, 0.9 * h, at=6.5 * k, w=1.7 * k), ski(origin, rot, 0.9 * h, at=-5.7 * k,
                                                                                 lift=0.4 * k, w=1.7 * k)])
    tip_f = P(8.5 * k, 0)  # planted beside the front foot
    tip_b = pole_towards(hand_b, P(-17 * k, -2 * k), 0.7 * h)
    poles = unary_union([pole(hand_f, tip_f, 0.9 * k, 1.3 * k), pole(hand_b, tip_b, 0.9 * k, 1.3 * k)])
    return unary_union([body, pack]), skis, poles


def xc_classic(origin, h=40.0):
    """A cross-country skier in the classic diagonal stride on flat tracks, facing right: the front leg bent over its
    gliding ski, the back leg extended behind after the kick with its heel off the ski (the ski stays in the track),
    the opposite arm forward planting its pole at an angle (basket beside the front foot), the other arm stretched
    back with its pole trailing. Classic skis about 1.1 of the height, poles about 0.83. Returns (body, skis, poles)."""
    k = h / 40.0
    x, y = origin
    hip = (x - 0.6 * k, y - 19.6 * k)
    # the back leg straight after the kick: 99.5 % of its length from the hip to a lifted heel
    reach = 0.995 * 0.5 * h
    ff, bf = (x + 6.5 * k, y - 1.8 * k), (hip[0] - math.sqrt(reach ** 2 - (15.1 * k) ** 2), y - 4.5 * k)
    neck = (hip[0] + 6.6 * k, hip[1] - 13.4 * k)
    hand_f, hand_b = (hip[0] + 12.0 * k, hip[1] - 11.0 * k), (hip[0] - 12.0 * k, hip[1] + 1.0 * k)
    body = rider(hip=hip, neck=neck, feet=(ff, bf), hands=(hand_f, hand_b), h=h, knee_bend=(-1, -1),
                 elbow_bend=(1, -1), head_tilt=6)
    skis = unary_union([ski(origin, 0, 1.1 * h, at=6.5 * k, w=1.5 * k, tip=2.6 * k),
                        ski(origin, 0, 1.1 * h, at=-10.0 * k, lift=0.3 * k, w=1.5 * k, tip=2.6 * k)])
    tip_f = (ff[0] + 1.0 * k, y - 0.2 * k)
    tip_b = pole_towards(hand_b, (hand_b[0] - 30 * k, hand_b[1] + 15 * k), 0.83 * h)
    poles = unary_union([pole(hand_f, tip_f, 0.85 * k, 1.2 * k),
                         pole(hand_b, tip_b, 0.85 * k, 1.2 * k)])
    return body, skis, poles


def xc_skater(origin, h=40.0):
    """A skate skier in the V2 (one-skate) technique, facing right: gliding on the bent front leg, the push leg
    extended back and out with its ski edged and angled away (foreshortened from the side), both poles planted
    together, hands high at about face height. Skate poles reach the chin (about 0.9 of the height), skate skis are
    about the skier's height. Returns (body, skis, poles)."""
    k = h / 40.0
    x, y = origin
    ff, bf = (x + 3.5 * k, y - 1.8 * k), (x - 12.0 * k, y + 2.6 * k)
    hip = (x - 2.0 * k, y - 18.0 * k)
    neck = (hip[0] + 6.4 * k, hip[1] - 13.4 * k)
    hands = ((hip[0] + 12.5 * k, hip[1] - 13.0 * k), (hip[0] + 10.5 * k, hip[1] - 12.0 * k))
    body = rider(hip=hip, neck=neck, feet=(ff, bf), hands=hands, h=h, knee_bend=(-1, -1), elbow_bend=(1, 1),
                 head_tilt=6)
    glide = ski(origin, 0, 1.0 * h, at=3.5 * k, w=1.5 * k, tip=2.2 * k)
    # the push ski points out towards the viewer: shorter on screen and angled down at its tip
    push = ski((bf[0], bf[1] + 1.6 * k), 10, 0.62 * h, at=0, w=1.6 * k, tip=1.2 * k)
    poles = unary_union([pole(hd, (hd[0] - 6.5 * k + i * 2.0 * k, y - 0.4 * k), 0.85 * k, 1.2 * k)
                         for i, hd in enumerate(hands)])
    return body, unary_union([glide, push]), poles


def snowshoe_shape(L, W):
    """A snowshoe seen from the side-above: a long flat oval with a tapered tail."""
    pts = []
    for i in range(33):
        t = i / 32
        a = math.pi * t
        pts.append((L * 0.32 * math.cos(a), -W / 2 * math.sin(a)))
    pts += [(-L * 0.68, 0.0)]
    top = Polygon(pts + [(L * 0.32, 0)]).buffer(0)
    return top


def snowshoer(origin, h=40.0):
    """A snowshoer walking right on deep snow: a wider gait than walking (the frames must clear each other), the front
    shoe lifted with its toe up, the back shoe flat with its tail dragging, the binding under the ball of the foot,
    poles with big baskets planted alternately. Snowshoes about 0.35 of the height long. Returns (body, shoes,
    poles)."""
    k = h / 40.0
    x, y = origin
    ff, bf = (x + 8.0 * k, y - 4.6 * k), (x - 7.5 * k, y - 1.2 * k)
    hip = (x + 0.2 * k, y - 20.2 * k)
    neck = (hip[0] + 3.4 * k, hip[1] - 14.6 * k)
    hand_f, hand_b = (hip[0] + 8.5 * k, hip[1] - 2.0 * k), (hip[0] - 6.5 * k, hip[1] - 0.5 * k)
    body = rider(hip=hip, neck=neck, feet=(ff, bf), hands=(hand_f, hand_b), h=h, knee_bend=(-1, -1),
                 elbow_bend=(1, -1), head_tilt=4)
    L = 0.35 * h
    s_front = affinity.translate(affinity.rotate(snowshoe_shape(L, 3.6 * k), -14, origin=(0, 0)),
                                 ff[0] - 1 * k, ff[1] + 1.4 * k)
    s_back = affinity.translate(affinity.rotate(snowshoe_shape(L, 3.6 * k), 0, origin=(0, 0)), bf[0] - 1 * k,
                                bf[1] + 1.2 * k)
    poles = unary_union([pole(hand_f, (hand_f[0] + 5 * k, y + 0.5 * k), 0.85 * k, 2.0 * k),
                         pole(hand_b, (hand_b[0] - 8 * k, y + 0.5 * k), 0.85 * k, 2.0 * k)])
    return body, unary_union([s_front, s_back]), poles


def ice_skater(origin, h=40.0):
    """An ice skater stroking to the right: low, the body leaning forward, the gliding knee bent over its toes, the push leg
    extended behind and out with the blade on its inside edge, arms swinging opposite the legs. Returns (body, skates)."""
    k = h / 40.0
    x, y = origin
    lift = 3.2 * k
    ff, bf = (x + 3.0 * k, y - lift), (x - 13.0 * k, y - lift + 2.2 * k)
    hip = (x - 2.5 * k, y - 18.0 * k)
    neck = (hip[0] + 9.0 * k, hip[1] - 11.4 * k)
    hand_f, hand_b = (hip[0] + 13.0 * k, hip[1] - 4.0 * k), (hip[0] - 9.0 * k, hip[1] - 9.0 * k)
    body = rider(hip=hip, neck=neck, feet=(ff, bf), hands=(hand_f, hand_b), h=h, knee_bend=(-1, -1),
                 elbow_bend=(1, 1), head_tilt=8)
    parts = []
    for fx, fy in (ff, bf):
        boot = box(fx - 2.2 * k, fy - 1.2 * k, fx + 3.4 * k, fy + 1.2 * k).buffer(0.6 * k)
        parts.append(boot)
        parts.append(box(fx - 3.4 * k, fy + 2.4 * k, fx + 4.6 * k, fy + 3.0 * k))
        parts.append(box(fx - 1.8 * k, fy + 1.0 * k, fx - 1.0 * k, fy + 2.6 * k))
        parts.append(box(fx + 2.4 * k, fy + 1.0 * k, fx + 3.2 * k, fy + 2.6 * k))
    skates = unary_union(parts)
    return body, skates


def treadmill(x, gy, s=1.0):
    """A treadmill, the runner facing right: a long low deck (belt about 2 m, a little stretched so that a whole stride fits) with a roller at each end, two uprights
    at the front up to a console at about 1.3 m, side handrails. s = units per metre. Returns (frame, belt)."""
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
