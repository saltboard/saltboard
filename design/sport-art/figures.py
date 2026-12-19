# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Small flat rider figures shared by the sport scenes (scenes.py) and the card bands (design/card-bands).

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


def _taper(a, b, ra, rb):
    """A tapered capsule: the convex hull of a circle of radius ra at a and one of radius rb at b."""
    return Point(a).buffer(ra, quad_segs=10).union(Point(b).buffer(rb, quad_segs=10)).convex_hull


def _ik(root, end, l1, l2, bend):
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


def rider(hip, neck, feet, hands, h=40.0, knee_bend=(-1, -1), elbow_bend=(1, 1), head_tilt=0.0, build=1.0,
          toes=None):
    """A rider silhouette.

    hip, neck: torso joints; feet, hands: two points each (front first); the feet are the ankles. h: standing height
    (feet to the top of the head), which sets the limb lengths and widths. knee_bend / elbow_bend: IK side per limb.
    head_tilt: degrees the head leans from the neck->hip line (positive = towards +x). build: thickness of the limbs
    and torso (1 = the sturdy silhouette of the small figures; lower for big ones such as the cyclist). toes: two toe
    points (front first) for a figure whose feet show, such as the runner: a foot capsule from each ankle to its toe;
    without them the shin ends in its rounded end.

    Limbs are tapered capsules, wide at the body and narrow at the hands and feet (radii as fractions of the limb's
    width): thigh 0.5 -> 0.42, shin 0.5 -> 0.34, upper arm 0.5 -> 0.42, forearm 0.42 -> 0.36. A closing pass rounds
    the joints, so the outline has no lumps where the parts meet.
    """
    thigh, shin = 0.25 * h, 0.25 * h
    upper, fore = 0.17 * h, 0.16 * h
    w_torso, w_leg, w_shin, w_arm = (0.17 * h * build, 0.115 * h * build, 0.095 * h * build, 0.075 * h * build)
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
    for i, (foot, bend) in enumerate(zip(feet, knee_bend)):
        knee = _ik(hip, foot, thigh, shin, bend)
        parts.append(_taper(hip, knee, 0.5 * w_leg, 0.42 * w_leg))
        parts.append(_taper(knee, foot, 0.5 * w_shin, 0.34 * w_shin))
        if toes is not None:
            parts.append(_cap(foot, toes[i], 0.8 * w_shin))
    # arms from the shoulder (just below the neck)
    shoulder = (neck[0] - sx / sl * w_torso * 0.25, neck[1] - sy / sl * w_torso * 0.25)
    for hand, bend in zip(hands, elbow_bend):
        elbow = _ik(shoulder, hand, upper, fore, bend)
        parts.append(_taper(shoulder, elbow, 0.5 * w_arm, 0.42 * w_arm))
        parts.append(_taper(elbow, hand, 0.42 * w_arm, 0.36 * w_arm))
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


def paddler(bx, by, h):
    """A stand-up paddler on a board deck at (bx, by), facing right: standing upright, feet parallel, the top hand
    on the T-grip and the lower hand a quarter down the shaft; the paddle is about the rider's height plus a hand,
    its blade (angled forward) in the water ahead of the feet. Returns (rider, shaft, grip, blade_centre, angle)."""
    k = h / 50.0
    grip = (bx + 13 * k, by - 41 * k)
    end = (bx + 29 * k, by + 12 * k)
    low = (grip[0] + (end[0] - grip[0]) * 0.22, grip[1] + (end[1] - grip[1]) * 0.22)
    body = rider(hip=(bx - 1.5 * k, by - 27.5 * k), neck=(bx + 2.5 * k, by - 45 * k),
                 feet=((bx + 3 * k, by - 0.5 * k), (bx - 7 * k, by - 0.5 * k)), hands=(low, grip), h=h,
                 knee_bend=(-1, -1), elbow_bend=(1, 1))
    shaft = LineString([grip, (end[0] - (end[0] - grip[0]) * 0.18, end[1] - (end[1] - grip[1]) * 0.18)])
    ang = math.degrees(math.atan2(end[0] - grip[0], end[1] - grip[1]))
    blade_c = (end[0] - (end[0] - grip[0]) * 0.1, end[1] - (end[1] - grip[1]) * 0.1)
    return body, shaft, grip, blade_c, ang


def _mirror(g, x, facing):
    return g if facing > 0 else affinity.scale(g, -1, 1, origin=(x, 0))


def runner(x, y, h, facing=1):
    """A runner mid-stride, feet at the ground line y (x = under the hips), facing right (+1) or left: the body
    leaning 10 degrees forward, the front foot reaching ahead of the hips, the back foot pushing off with its toe on
    the ground, the arms bent and swinging opposite the legs. A lean build (0.8) with visible feet. Pose in units of
    a 46-unit-tall runner, scaled by h."""
    k = h / 46.0

    def P(dx, dy):
        return (x + dx * k, y + dy * k)

    g = rider(hip=P(0, -21.6), neck=P(2.6, -36.6), feet=(P(5.8, -3.1), P(-15.2, -5.1)),
              hands=(P(12.9, -32.9), P(-5.3, -23.3)), h=h, knee_bend=(-1, -1), elbow_bend=(1, 1), head_tilt=4,
              build=0.8, toes=(P(10.4, -2.7), P(-14.7, -0.4)))
    return _mirror(g, x, facing)


def runner_shadow(x, y, h, facing=1):
    """The small flat shadow under a `runner` with the same arguments: an ellipse on the ground line."""
    k = h / 46.0
    return ground_shadow(x - 2.0 * k * facing, y + 0.4 * k, 10.0 * k, 1.4 * k)


def ground_shadow(cx, cy, rx, ry):
    """A flat elliptical shadow centred at (cx, cy) with radii rx and ry."""
    return affinity.scale(Point(cx, cy).buffer(1.0, quad_segs=24), rx, ry)


def bike_shadow(x0, gy, r, wheel=0.67, base=0.99):
    """The small flat shadow under the wheels of a bike with its rear hub at x0, tyres on the ground line gy and wheel
    radius r: `road_bike`, `gravel_bike` and `trainer_bike` with their defaults; `mtb` with wheel=0.74, base=1.2
    (wheel diameter and wheelbase in metres)."""
    m = 2 * r / wheel
    return ground_shadow(x0 + base / 2 * m, gy + 0.4, base / 2 * m + 0.9 * r, 1.4)


def walker(x, y, h, facing=1, lean=0.02):
    """A walker mid-step: upright, a short stride, straight-ish legs, arms swinging a little."""
    g = rider(hip=(x, y - 0.52 * h), neck=(x + lean * h, y - 0.85 * h),
              feet=((x + 0.13 * h, y), (x - 0.12 * h, y - 0.01 * h)),
              hands=((x + 0.09 * h + lean * h, y - 0.5 * h), (x - 0.07 * h, y - 0.5 * h)), h=h,
              knee_bend=(-1, -1), elbow_bend=(1, -1))
    return _mirror(g, x, facing)


def hiker(x, y, h, facing=1):
    """A hiker going uphill: leaning into the slope with a backpack and a trekking pole planted ahead.
    Returns (body, pole)."""
    body = walker(x, y, h, 1, lean=0.08)
    pack = affinity.rotate(box(x - 0.13 * h, y - 0.83 * h, x - 0.02 * h, y - 0.56 * h).buffer(0.03 * h), -10,
                           origin=(x, y - 0.7 * h))
    hand = (x + 0.17 * h, y - 0.5 * h)
    pole = LineString([(hand[0] - 0.01 * h, hand[1] - 0.06 * h), (x + 0.27 * h, y)]).buffer(0.018 * h)
    return _mirror(unary_union([body, pack]), x, facing), _mirror(pole, x, facing)


def road_bike(x0, gy, r):
    """A road bike with its rider, side view facing right, rear hub at x0, tyres on the ground line gy, wheel
    radius r. Real proportions (a 0.67 m wheel, 0.99 m wheelbase, 0.4 m chainstay, saddle 0.95 m and hoods 0.89 m
    above the ground, a 1.78 m rider seated with hands on the hoods and feet on the pedals).
    Returns dict(frame, wheels, parts, rider)."""
    m = 2 * r / 0.67  # units per metre

    def P(dx, up):
        return (x0 + dx * m, gy - up * m)

    rear, front = P(0, 0.335), P(0.99, 0.335)
    bb = P(0.40, 0.265)
    seat = P(0.21, 0.90)
    head_top, head_low = P(0.84, 0.86), P(0.86, 0.76)
    w = 0.035 * m
    frame = unary_union([_cap(rear, bb, w), _cap(bb, seat, w), _cap(seat, rear, w * 0.8),
                         _cap(seat, head_top, w), _cap(head_low, bb, w * 1.1), _cap(head_top, front, w)])
    wheels = unary_union([Point(c).buffer(r, quad_segs=24).difference(Point(c).buffer(r * 0.82, quad_segs=24))
                          for c in (rear, front)])
    hood = P(0.93, 0.89)
    bar = unary_union([_cap(head_top, hood, w * 0.9), _cap(hood, P(0.95, 0.81), w * 0.9),
                       _cap(P(0.95, 0.81), P(0.91, 0.78), w * 0.9)])
    saddle = _cap(P(0.13, 0.955), P(0.28, 0.955), w * 1.3)
    ang = math.radians(22)
    crank = 0.17 * m
    p1 = (bb[0] + crank * math.cos(ang), bb[1] + crank * math.sin(ang))
    p2 = (bb[0] - crank * math.cos(ang), bb[1] - crank * math.sin(ang))
    parts = unary_union([bar, saddle, _cap(p1, p2, w * 0.8), Point(bb).buffer(w * 1.6),
                         Point(rear).buffer(w), Point(front).buffer(w)])
    h = 1.78 * m
    hip = P(0.22, 1.0)
    body = rider(hip=hip, neck=(hip[0] + 0.40 * m, hip[1] - 0.36 * m), feet=(p1, p2),
                 hands=(hood, (hood[0] - 0.02 * m, hood[1] + 0.01 * m)), h=h,
                 knee_bend=(-1, -1), elbow_bend=(1, 1), head_tilt=-25, build=0.62)
    return dict(frame=frame, wheels=wheels, parts=parts, rider=body)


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


def skater(origin, h=40.0, wheels=False):
    """A skater stroking to the right (ice skates, or inline skates with `wheels`): low, the body leaning forward,
    the gliding knee bent over its toes, the push leg extended behind and out with the blade (or the wheel line) on
    its inside edge, arms swinging opposite the legs. Returns (body, skates)."""
    k = h / 40.0
    x, y = origin
    lift = 4.0 * k if wheels else 3.2 * k
    ff, bf = (x + 3.0 * k, y - lift), (x - 13.0 * k, y - lift + 2.2 * k)
    hip = (x - 2.5 * k, y - 18.0 * k)
    neck = (hip[0] + 9.0 * k, hip[1] - 11.4 * k)
    hand_f, hand_b = (hip[0] + 13.0 * k, hip[1] - 4.0 * k), (hip[0] - 9.0 * k, hip[1] - 9.0 * k)
    body = rider(hip=hip, neck=neck, feet=(ff, bf), hands=(hand_f, hand_b), h=h, knee_bend=(-1, -1),
                 elbow_bend=(1, 1), head_tilt=8)
    parts = []
    for i, (fx, fy) in enumerate((ff, bf)):
        boot = box(fx - 2.2 * k, fy - 1.2 * k, fx + 3.4 * k, fy + 1.2 * k).buffer(0.6 * k)
        parts.append(boot)
        if wheels:
            parts.append(box(fx - 2.6 * k, fy + 1.0 * k, fx + 3.8 * k, fy + 1.7 * k))
            for j in range(4):
                parts.append(Point(fx - 2.2 * k + j * 1.9 * k, fy + 2.9 * k).buffer(1.05 * k, quad_segs=8))
        else:
            parts.append(box(fx - 3.4 * k, fy + 2.4 * k, fx + 4.6 * k, fy + 3.0 * k))
            parts.append(box(fx - 1.8 * k, fy + 1.0 * k, fx - 1.0 * k, fy + 2.6 * k))
            parts.append(box(fx + 2.4 * k, fy + 1.0 * k, fx + 3.2 * k, fy + 2.6 * k))
    skates = unary_union(parts)
    # the push foot points out and back: tilt its skate a little
    return body, skates


def skateboard(x, gy, h=40.0, length=None):
    """A skateboard side-on, rolling right, wheels on the ground line gy: a deck with both kicktails up, two trucks
    and two visible wheels (about 55 mm: tiny next to a person). Deck about 0.45 of the rider's height (0.8 m), about
    10 cm off the ground. Returns (deck, trucks_and_wheels); the deck's top-centre is (x, gy - 0.06 h)."""
    k = h / 40.0
    L = length or 0.45 * h
    top = gy - 2.6 * k
    deck = stroke_line([(x - L / 2, top - 1.6 * k), (x - L / 2 + 2.4 * k, top), (x + L / 2 - 2.4 * k, top),
                        (x + L / 2, top - 1.6 * k)], 0.9 * k)
    parts = []
    for wx in (x - L * 0.32, x + L * 0.32):
        parts.append(Polygon([(wx - 1.4 * k, top + 0.4 * k), (wx + 1.4 * k, top + 0.4 * k),
                              (wx + 0.5 * k, gy - 1.3 * k), (wx - 0.5 * k, gy - 1.3 * k)]))
        parts.append(Point(wx, gy - 1.25 * k).buffer(1.25 * k, quad_segs=10))
    return deck, unary_union(parts)


def skateboarder(x, gy, h=40.0):
    """A skateboarder pushing, rolling right: the front foot on the board over the front bolts, the knee a little
    bent; the back foot pushing off the ground behind the tail; upright torso leaning slightly forward, arms loose.
    Returns (body, deck, trucks)."""
    k = h / 40.0
    deck, trucks = skateboard(x, gy, h)
    top = gy - 2.6 * k
    ff = (x + 4.0 * k, top - 0.9 * k)
    bf = (x - 15.0 * k, gy - 0.9 * k)
    hip = (x - 1.6 * k, gy - 21.2 * k)
    neck = (hip[0] + 3.8 * k, hip[1] - 14.8 * k)
    hands = ((hip[0] + 6.5 * k, hip[1] + 1.0 * k), (hip[0] - 7.0 * k, hip[1] + 0.5 * k))
    body = rider(hip=hip, neck=neck, feet=(ff, bf), hands=hands, h=h, knee_bend=(-1, -1), elbow_bend=(1, -1),
                 head_tilt=4)
    return body, deck, trucks


def scooter_rider(x, gy, h=40.0):
    """A kick-scooter rider, rolling right: the front foot on the low deck, the back foot kicking off the ground
    behind, both hands on the T-bar grips at about hip height (0.55 of the height above the ground), upright with a
    slight forward lean. Wheels about 200 mm (0.11 of the height across), deck about 5 cm off the ground.
    Returns (body, frame, wheels)."""
    k = h / 40.0
    r = 2.2 * k
    rear, front = (x - 7.5 * k, gy - r), (x + 9.5 * k, gy - r)
    deck_y = gy - 2.2 * k
    deck = box(rear[0] + 0.5 * k, deck_y - 0.9 * k, front[0] - 2.4 * k, deck_y + 0.3 * k)
    head = (front[0] - 2.2 * k, gy - 0.55 * h)
    column = _cap(front, head, 1.1 * k)
    bar = _cap((head[0] - 0.3 * k, head[1]), (head[0] + 0.3 * k, head[1] - 0.2 * k), 2.6 * k)
    frame = unary_union([deck.buffer(0.4 * k), column, bar, _cap((front[0] - 2.4 * k, deck_y - 0.3 * k), front,
                                                                  1.0 * k)])
    wheels = unary_union([Point(c).buffer(r, quad_segs=12).difference(Point(c).buffer(r * 0.45, quad_segs=8))
                          for c in (rear, front)])
    ff = (x + 1.2 * k, deck_y - 1.5 * k)
    bf = (x - 16.0 * k, gy - 0.9 * k)
    hip = (x - 3.0 * k, gy - 21.0 * k)
    neck = (hip[0] + 5.2 * k, hip[1] - 14.0 * k)
    hands = ((head[0] - 0.4 * k, head[1] + 0.3 * k), (head[0] - 1.4 * k, head[1] + 0.6 * k))
    body = rider(hip=hip, neck=neck, feet=(ff, bf), hands=hands, h=h, knee_bend=(-1, -1), elbow_bend=(1, 1),
                 head_tilt=4)
    return body, frame, wheels


def gravel_bike(x0, gy, r):
    """A gravel bike with its rider, facing right: road geometry (as `road_bike`) on wider tyres (about 45 mm, a
    thicker ring), drop bars flared outwards at the bottom, a frame bag in the main triangle; the rider seated, hands
    on the hoods. Returns dict(frame, wheels, parts, rider, bag)."""
    b = road_bike(x0, gy, r)
    m = 2 * r / 0.67

    def P(dx, up):
        return (x0 + dx * m, gy - up * m)

    rear, front = P(0, 0.335), P(0.99, 0.335)
    b['wheels'] = unary_union([Point(c).buffer(r, quad_segs=24).difference(Point(c).buffer(r * 0.74, quad_segs=24))
                               for c in (rear, front)])
    bag = Polygon([P(0.30, 0.78), P(0.74, 0.80), P(0.46, 0.40)]).buffer(-0.04 * m).buffer(0.02 * m)
    b['parts'] = unary_union([b['parts'], _cap(P(0.95, 0.81), P(0.97, 0.76), 0.03 * m)])
    b['bag'] = bag
    return b


def mtb(x0, gy, r):
    """A full-suspension mountain bike with a rider in the attack position, facing right, on flat ground (rotate the
    group for a slope): 29-inch wheels on wide tyres, a long wheelbase (1.2 m), a suspension fork and a rear shock, a
    wide flat bar about 1.05 m up, the dropper saddle lowered; the rider stands on level pedals with knees and
    elbows bent, hips back over the saddle, chest low, looking ahead. Returns dict(frame, wheels, parts, rider)."""
    m = 2 * r / 0.74

    def P(dx, up):
        return (x0 + dx * m, gy - up * m)

    w = 0.04 * m
    rear, front = P(0, 0.37), P(1.20, 0.37)
    bb = P(0.44, 0.33)
    seat_top = P(0.30, 0.78)
    head_top, head_low = P(0.98, 0.98), P(1.03, 0.86)
    pivot = P(0.40, 0.48)
    frame = unary_union([_cap(bb, seat_top, w), _cap(seat_top, head_top, w * 1.1), _cap(head_low, bb, w * 1.3),
                         _cap(rear, pivot, w * 0.9), _cap(rear, bb, w * 0.9),
                         _cap(P(0.20, 0.55), P(0.52, 0.70), w * 0.8)])
    fork = unary_union([_cap(head_low, front, w * 1.05), _cap(P(1.01, 0.82), P(1.10, 0.55), w * 1.5)])
    wheels = unary_union([Point(c).buffer(r, quad_segs=24).difference(Point(c).buffer(r * 0.72, quad_segs=24))
                          for c in (rear, front)])
    bar = unary_union([_cap(head_top, P(0.99, 1.05), w), _cap(P(0.94, 1.05), P(1.04, 1.05), w * 1.1)])
    saddle = _cap(P(0.22, 0.83), P(0.36, 0.83), w * 1.2)
    shock = _cap(P(0.36, 0.58), P(0.56, 0.68), w * 1.4)
    crank = 0.17 * m
    p1, p2 = (bb[0] + crank, bb[1]), (bb[0] - crank, bb[1])
    parts = unary_union([fork, bar, saddle, shock, _cap(p1, p2, w * 0.8), Point(bb).buffer(w * 1.6),
                         Point(rear).buffer(w), Point(front).buffer(w)])
    h = 1.78 * m
    hip = P(0.30, 1.04)
    grip = P(1.0, 1.05)
    body = rider(hip=hip, neck=(hip[0] + 0.42 * m, hip[1] - 0.30 * m), feet=(p1, p2),
                 hands=(grip, (grip[0] - 0.02 * m, grip[1] + 0.01 * m)), h=h, knee_bend=(-1, -1),
                 elbow_bend=(1, 1), head_tilt=-30, build=0.62)
    return dict(frame=frame, wheels=wheels, parts=parts, rider=body)


def trainer_bike(x0, gy, r):
    """A road bike on a direct-drive smart trainer, facing right: the rear wheel taken off and the frame clamped on
    the trainer (a flywheel housing with legs), the front wheel on a riser block; the rider seated, hands on the
    hoods. Returns dict(frame, wheels, parts, rider, trainer)."""
    b = road_bike(x0, gy, r)
    m = 2 * r / 0.67

    def P(dx, up):
        return (x0 + dx * m, gy - up * m)

    rear, front = P(0, 0.335), P(0.99, 0.335)
    b['wheels'] = Point(front).buffer(r, quad_segs=24).difference(Point(front).buffer(r * 0.82, quad_segs=24))
    unit = Point(rear).buffer(0.20 * m, quad_segs=24)
    legs = unary_union([_cap(P(-0.05, 0.25), P(-0.30, 0.0), 0.04 * m), _cap(P(0.05, 0.25), P(0.28, 0.0), 0.04 * m),
                        _cap(P(-0.36, 0.0), P(0.34, 0.0), 0.04 * m)])
    cassette = Point(rear).buffer(0.07 * m, quad_segs=16)
    riser = box(front[0] - 0.16 * m, gy - 0.05 * m, front[0] + 0.16 * m, gy).buffer(0.01 * m)
    b['trainer'] = unary_union([unit.difference(cassette), legs, riser])
    b['parts'] = unary_union([b['parts'], cassette])
    return b


def treadmill(x, gy, s=1.0):
    """A treadmill, the runner facing right: a long low deck (belt about 1.5 m) with a roller at each end, two uprights
    at the front up to a console at about 1.3 m, side handrails. s = units per metre. Returns (frame, belt)."""
    L = 1.6 * s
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
    rail = _cap((x + L / 2 - 0.18 * s, gy - 1.05 * s), (x + 0.05 * s, gy - 1.0 * s), 0.035 * s)
    return unary_union([base, upright, console, rail]), belt
