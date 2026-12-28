# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The boats that a person moves alone (docs/ux-art.md §8.2): a single scull, a kayak and a sailing dinghy. Each is laid out in metres
and seen through a `view.View`: a place is (forward to the bow, to starboard, up from the water). The checks hold what a rower, a paddler and a
sailor would look at, and generation fails without it."""
import math

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import PAL, X0, X1, lin, solid, stroke
from figures import ik, stroke_line, taper
from land_figures import SPINE, TALL
from view import View
from water_figures import FOREARM, HEAD, UPPER_ARM, person
from water_gear import WaterScene, calm, chop, curve, ribbon, veil


def between(a, b, t):
    """The place at the share [t] of the way from [a] to [b]."""
    return tuple(p + (q - p) * t for p, q in zip(a, b))


def add_hull(sc, hull, key):
    """The hull in the colour [key]. It is a group of the core of its own, so that the sun may stand over it beside the person."""
    with sc.finely():
        sc.piece(hull, key)
    sc.mark(hull, group='boat')


def dipped(sc, blade, row, a=0.3):
    """Rings on the water at the [row] where a [blade] goes in, which shows through the water below it."""
    veil(sc, blade, row, a=a)
    x = blade.centroid.x
    sc.addp(unary_union([stroke([(x - r, row + 0.5 + 1.1 * i), (x + 0.8 * r, row + 0.5 + 1.1 * i)], 1.0) for i, r in enumerate((8, 4.5))]), 'foam', 0.85, 0.6)


# ------------------------------------------------------------------ rowing
HULL = 6.6  # a recreational single is 6 to 8 m long
SPREAD, INBOARD, OUTBOARD = 0.80, 0.88, 2.0  # from the middle of the boat to a rowlock; an oar of 2.88 m on both sides of it
SWEEP = -32  # degrees that the blades are ahead of the rowlocks towards the bow; at the end of the drive they are behind them


def scull():
    sc = WaterScene('Rowing: a single scull at the end of the drive, the rower facing the stern, both blades still in the water', 1, sun_x=440)
    calm(sc)
    x, y, h = 300, 171, 58
    m = h / TALL
    v = View(x, y, m, 11)

    def oar(side):
        """The oar on [side] (1 = starboard, nearer to the viewer): (handle, rowlock, neck of the blade, tip)."""
        s, c = math.sin(math.radians(SWEEP)), math.cos(math.radians(SWEEP))
        lock = (0.0, side * SPREAD, 0.40)
        fall = 0.205
        return [(d * s, side * (SPREAD + d * c), lock[2] - d * fall) for d in (-INBOARD, 0, OUTBOARD - 0.5, OUTBOARD)]

    def add_oar(side):
        handle, lock, neck, tip = [v.at(*p) for p in oar(side)]
        water = v.at(oar(side)[3][0], oar(side)[3][1])[1]
        blade = Polygon([(neck[0] + 1.2, neck[1] - 1.0), (tip[0] + 1.0, tip[1] - 4.0), (tip[0] - 2.4, tip[1] - 2.6), (tip[0] - 2.0, tip[1] + 4.0), (neck[0] - 0.4, neck[1] + 1.6)]).buffer(0.7)
        sc.gear(blade, 'accent')
        dipped(sc, blade, water)
        shaft = stroke_line([handle, neck], 1.7)
        sc.addp(shaft, 'ink')
        sc.addp(stroke_line([handle, between(handle, lock, 0.2)], 2.6), 'ink')
        sc.mark(shaft, blade)
        # The rigger: two stays from the edge of the hull that meet in the rowlock, through which the oar runs.
        rigger = unary_union([stroke_line([v.at(u, side * 0.16, 0.15), lock], 1.0) for u in (0.36, -0.36)])
        sc.addp(rigger, 'ink')
        return handle, unary_union([shaft, rigger])

    # The hull runs through the water with hardly a wake; the last strokes have left pairs of rings behind it.
    stern, bow = -0.53 * HULL, 0.47 * HULL
    sc.addp(ribbon([(v.at(stern - 0.2 - 0.45 * i, 0)[0], y + 0.4 + 0.25 * i) for i in range(6)], [1.6, 1.2, 0.4]), 'foam', 0.8, 0.55)
    for u, side in ((-1.9, 1), (-1.9, -1)):
        px, py = v.at(u, side * 2.4)
        sc.addp(unary_union([stroke([(px - r, py + 1.6 * i), (px + r, py + 1.6 * i)], 0.9) for i, r in ((0, 7), (1, 4))]), 'foam', 0.6, 0.4)
    far_hand, _ = add_oar(-1)
    near = [v.at(*p) for p in oar(1)]
    deck = curve([v.at(stern, 0, 0.13), v.at(stern * 0.6, 0, 0.17), v.at(-1.05, 0, 0.19), v.at(1.0, 0, 0.19), v.at(bow * 0.6, 0, 0.17), v.at(bow, 0, 0.12)])
    keel = curve([v.at(bow, 0, 0.12), v.at(bow - 0.35, 0, -0.02), v.at(bow * 0.5, 0, -0.06), v.at(stern * 0.5, 0, -0.06), v.at(stern + 0.35, 0, -0.02), v.at(stern, 0, 0.13)])
    hull = Polygon(deck + keel[1:-1]).buffer(0.5)
    # The rower faces the stern: the feet are fixed towards it, the legs have pushed the seat to the bow, the hands are at the lower ribs.
    hip = v.at(0.485, 0, 0.32)
    lean = math.radians(13)
    neck = (hip[0] + math.sin(lean) * SPINE * h, hip[1] - math.cos(lean) * SPINE * h)
    feet = (v.at(-0.37, 0.03, 0.25), v.at(-0.37, -0.03, 0.255))
    hands = (near[0], far_hand)
    toes = ((0.03, 0.04), (0.005, -0.085))
    body = person(h, hip, neck, feet, hands, (1, 1), (-1, -1), (toes, toes), shoulders=0.014, hips=0.0, look=-4, build=1.06, throat=(0.72, 1.1), waist=0.048, elbow_r=0.02, closing=0.009, arms=(1.0, 0.76))
    check_rower(body, neck, bow_at=v.at(bow, 0)[0], h=h)
    sc.figure(body.shape)
    sc.gear(unary_union([s for s in body.shoes]).buffer(0.1), 'accent3')
    sc.addp(stroke_line([(hip[0] - 0.09 * h, hip[1] + 0.066 * h), (hip[0] + 0.09 * h, hip[1] + 0.066 * h)], 1.6), 'rail')
    add_hull(sc, hull, 'deck')
    sc.addp(hull.buffer(0.3).intersection(box(X0, y - 1.6, X1, y + 4)), 'stripe')
    ball = Point(v.at(bow - 0.02, 0, 0.13)).buffer(1.5)  # the bow ball
    sc.gear(ball, 'accent2')
    veil(sc, hull, y + 0.5, a=0.5)
    _, oar_ = add_oar(1)
    sc.addp(oar_.intersection(hull), 'rail')  # dark at night too, before the white hull
    lock = v.at(*oar(1)[1])
    sc.addp(stroke([(lock[0] - 1.2, lock[1] - 1.7), (lock[0] - 1.0, lock[1] + 1.1), (lock[0] + 1.0, lock[1] + 1.1), (lock[0] + 1.2, lock[1] - 1.7)], 0.9), 'accent2')
    sc.figure(Point(near[0]).buffer(0.029 * h))
    return sc


def check_rower(body, neck, bow_at, h):
    """What a coach sees at the end of the drive: the back to the bow, the legs pushed down, a slight lay-back and the handles at the lower ribs, with
    the elbows past the back."""
    assert bow_at > body.hip[0] > body.feet[0][0], 'the rower does not face the stern'
    assert max(body.knee_flex) <= 30, 'the legs are not down: %s' % (body.knee_flex,)
    assert 0 < neck[0] - body.hip[0] < 0.12 * h, 'the lay-back is wrong'
    up = (body.hip[1] - body.hands[0][1]) / (SPINE * h)
    assert 0.4 <= up <= 0.7, 'the handles are at %.2f of the back' % up


# ------------------------------------------------------------------ kayak
def kayak():
    sc = WaterScene('Kayak: a paddler deep in a sea kayak, one blade beside the feet in the water, the other one high', 1, sun_x=440)
    calm(sc)
    x, y, h = 300, 174, 76
    m = h / TALL
    v = View(x, y, m, 9)
    stern, bow = -2.15, 2.35
    # The paddle: 2.15 m, the near blade low in front, the far one high; the hands wider apart than the shoulders.
    mid, low = (0.60, -0.05, 0.62), (1.02, 0.30, -0.36)
    high = tuple(2 * a - b for a, b in zip(mid, low))
    long = math.dist(low, high)
    assert 2.0 <= long <= 2.3, 'a paddle of %.2f m' % long
    low_hand, high_hand = between(mid, low, 0.24), between(mid, high, 0.32)
    a, b = v.at(*low), v.at(*high)
    turn = math.degrees(math.atan2(b[1] - a[1], b[0] - a[0]))

    def blade(end, other, twist):
        """A blade of 0.48 x 0.19 m at the [end] of the shaft."""
        k = 0.24 * m
        c = between(end, other, 0.23 / long)
        return affinity.translate(affinity.rotate(affinity.scale(Point(0, 0).buffer(1, quad_segs=16), k, 0.095 * m * twist), turn, origin=(0, 0)), *c)

    hip = v.at(-0.02, 0, 0.20)
    lean = math.radians(12)
    neck = (hip[0] + math.sin(lean) * SPINE * h, hip[1] - math.cos(lean) * SPINE * h)
    # The legs lie under the deck, where nobody sees them.
    foot = (hip[0] + 0.40 * h, hip[1] + 0.02 * h)
    toes = ((-0.01, 0.0), (0.02, 0.0))
    body = person(h, hip, neck, (foot, foot), (v.at(*low_hand), v.at(*high_hand)), (-1, -1), (1, 1), (toes, toes), shoulders=0.05, hips=0.02,
                  look=2, build=1.0)
    # Its deck is closed and low, and only the two ends rise a little.
    sheer = [(stern, 0.25), (stern + 0.3, 0.20), (-1.2, 0.165), (-0.5, 0.16), (0.5, 0.175), (1.2, 0.175), (bow - 0.35, 0.225), (bow, 0.30)]
    deck = curve([v.at(u, 0, z) for u, z in sheer])
    keel = curve([v.at(bow, 0, 0.30), v.at(bow - 0.16, 0, 0.12), v.at(bow - 0.55, 0, -0.03), v.at(0.6, 0, -0.10), v.at(-0.8, 0, -0.10), v.at(stern + 0.4, 0, -0.02), v.at(stern + 0.1, 0, 0.09),
                  v.at(stern, 0, 0.25)])
    hull = Polygon(deck + keel[1:-1]).buffer(0.6)
    shown = body.shape.difference(hull).intersection(unary_union([box(X0, 0, X1, hip[1] - 0.10 * h), box(X0, 0, hip[0] + 0.1 * h, hip[1] + 1)]))
    far = blade(b, a, 0.75)
    sc.gear(far, 'accent2')
    shaft = stroke_line([between(a, b, 0.16), between(b, a, 0.16)], 1.7)
    sc.addp(shaft, 'ink')
    sc.figure(shown)
    # The buoyancy aid and the spray deck, which closes the cockpit around the waist.
    (hx, hy), (nx, ny) = hip, neck
    vest = Polygon([(hx - 0.062 * h, hy - 0.075 * h), (hx + 0.082 * h, hy - 0.075 * h), (nx + 0.075 * h, ny + 0.075 * h), (nx + 0.02 * h, ny + 0.02 * h), (nx - 0.05 * h, ny + 0.03 * h),
                    (nx - 0.085 * h, ny + 0.10 * h)]).buffer(0.012 * h)
    sc.gear(vest, 'accent')
    # The near arm is in front of it.
    hand, shoulder = v.at(*low_hand), (nx - math.sin(lean) * 0.035 * h, ny + math.cos(lean) * 0.035 * h)
    elbow = ik(shoulder, hand, UPPER_ARM * h, FOREARM * h, 1)
    sc.figure(unary_union([taper(shoulder, elbow, 0.042 * h, 0.034 * h), taper(elbow, hand, 0.034 * h, 0.027 * h), Point(hand).buffer(0.03 * h)]))
    # The spray deck closes the cockpit around the waist: a dark skirt from the raised rim up to the body, before and behind it.
    rim, waist = 0.235, hy - 0.055 * h
    skirt = Polygon([v.at(-0.36, 0, rim), (hx - 0.075 * h, waist), (hx + 0.085 * h, waist), v.at(0.50, 0, rim)]).buffer(0.5)
    sc.addp(skirt, 'rail')
    sc.addp(stroke_line([v.at(-0.38, 0, 0.215), v.at(0.52, 0, 0.23)], 3.0), 'rail')
    add_hull(sc, hull, 'accent3')
    # The hull under the seam is white. On the deck two hatches and the line that runs around it.
    seam = curve([v.at(u, 0, 0.42 * z + 0.02) for u, z in sheer])
    sc.add(Polygon(seam + [(X1, seam[-1][1]), (X1, y + 9), (X0, y + 9), (X0, seam[0][1])]).buffer(0).intersection(hull), solid('#EDF3F6'), solid('#B4C6D6'))
    sc.addp(stroke(seam, 0.9).intersection(hull), 'rail')
    for u, half, z in ((-1.35, 0.17, 0.172), (1.35, 0.15, 0.182)):
        a_, b_ = v.at(u - half, 0, z), v.at(u + half, 0, z)
        sc.addp(stroke_line([a_, b_], 2.2), 'rail')
    line_ = curve([v.at(u, 0, 0.72 * z + 0.02) for u, z in sheer])
    sc.addp(stroke(line_[6:-6], 0.6).intersection(hull), 'deck', 0.9)
    veil(sc, hull, y + 0.5, a=0.5)
    sc.addp(ribbon([(v.at(bow - 0.45, 0)[0], y + 0.6), (v.at(0.4, 0)[0], y + 1.6), (v.at(stern, 0)[0], y + 1.4), (v.at(stern - 0.8, 0)[0], y + 2.4)], [2.2, 1.0, 1.4, 0.4]), 'foam', 0.85, 0.6)
    near = blade(a, b, 1.0)
    row = v.at(low[0], low[1])[1]
    sc.gear(near, 'accent2')
    dipped(sc, near, row)
    front = stroke_line([between(a, b, 0.16), v.at(*low_hand)], 1.7)
    sc.addp(front, 'ink')
    sc.addp(front.intersection(hull), 'rail')  # dark at night too, before the bright hull
    sc.mark(shaft)
    head = body.head
    assert v.at(*high_hand)[0] > head[0] + (HEAD + 0.02) * h, 'the upper hand is on the face'
    assert near.bounds[3] > row, 'the blade is out of the water'
    return sc


# ------------------------------------------------------------------ sailing
HEEL = 11  # degrees that the wind leans the boat over to port; it comes over the starboard side, which is nearer to the viewer
TRIM = 17  # degrees that the boom is let out, away from the wind like the jib


def sailing():
    sc = WaterScene('Sailing: a heeling dinghy with mainsail and jib, seen from behind; the sailor hikes out on the windward side', 1, sun_x=440)
    chop(sc)
    x, y, h = 296, 180, 46
    m = h / TALL
    view = View(x, y, m, 13, 66)
    lean = math.radians(HEEL)

    def at(u, v, z):
        """A place on the boat, which heels."""
        return view.at(u, v * math.cos(lean) - z * math.sin(lean), max(0.0, z * math.cos(lean) + v * math.sin(lean)))

    def beam(u):
        """Half the width of the deck."""
        return 0.76 * (1 - max(0.0, (u + 0.5) / 2.45) ** 2.2) if u > -0.5 else 0.76 - 0.10 * ((-0.5 - u) / 1.45) ** 2

    def sheer(u):
        """How high the deck is."""
        return 0.42 + 0.035 * (u + 0.6) ** 2 * (1 if u > -0.6 else 0.3)

    stern, bow = -1.95, 1.95
    us = [stern + (bow - stern) * i / 16 for i in range(17)]
    rim = [at(u, beam(u), sheer(u)) for u in us] + [at(u, -beam(u), sheer(u)) for u in us[::-1]]
    low = [at(u, side * beam(u) * 0.72, 0.0) for u in us[:-2] for side in (1, -1)]
    # The wake runs away from the stern; the bow throws a little water to leeward and to windward.
    trail = [view.at(stern - 0.1 - 0.6 * i, 0) for i in range(6)]
    assert trail[-1][0] < trail[0][0] and trail[-1][1] > trail[0][1], 'the wake is ahead of the boat'
    for side in (1, -1):
        edge = [p for p in [view.at(stern + 0.2 - 0.5 * i, side * (0.42 + 0.14 * i)) for i in range(9)] if p[1] < 209]
        sc.addp(ribbon(curve(edge), [2.6, 1.8, 1.0, 0.4]), 'foam', 0.9, 0.65)
    sc.addp(ribbon(trail, [2.0, 3.2, 1.6, 0.4]), 'foam', 0.45, 0.3)
    hull = unary_union([Point(p).buffer(0.4) for p in rim + low]).convex_hull
    sc.gear(hull, 'deck')
    # The transom, on which the rudder hangs, is in the shade, up to the corner where the side begins.
    corners = [at(stern, s * beam(stern), sheer(stern)) for s in (-1, 1)] + [at(stern, s * beam(stern) * 0.72, 0.0) for s in (1, -1)]
    sc.add(Polygon(corners).intersection(hull), solid('#B9CDD8'), solid('#8FA5B8'))
    sc.addp(stroke(corners[1:3], 0.8).intersection(hull), 'rail', 0.8)
    side_ = Polygon([at(u, beam(u), sheer(u) - 0.10) for u in us] + [at(u, beam(u), sheer(u) - 0.20) for u in us[::-1]])
    sc.addp(side_.buffer(0.1).intersection(hull), 'stripe')
    sc.add(Polygon(rim), solid('#D5E3EA'), solid('#5F7690'))
    well = [u for u in us if -1.75 <= u <= 0.25]
    sc.add(Polygon([at(u, beam(u) - 0.24, sheer(u)) for u in well] + [at(u, 0.24 - beam(u), sheer(u)) for u in well[::-1]]).buffer(0.3), solid('#A9C4D2'), solid('#1F3A55'))
    sc.addp(ribbon([at(u, beam(u) * 0.72, 0.0) for u in us[3:15]][::-1], [2.6, 1.8, 1.0, 0.6]), 'foam', 0.9, 0.65)

    # The rig, the jib farther from the viewer: the sails belly to leeward, both on the side away from the wind.
    foot, top = (0.42, 0.0, 0.45), (0.30, 0.0, 5.5)
    trim = math.radians(TRIM)

    def off(reach, z, belly=0.0):
        """A place on the mainsail, [reach] metres behind the mast."""
        a = trim * (1 + 0.25 * (z - 1) / 4.5)
        u = foot[0] - 0.12 * (z - 0.45) / 5
        return at(u - reach * math.cos(a) + belly * math.sin(a), -reach * math.sin(a) - belly * math.cos(a), z)

    boom = (off(0.0, 1.02), off(2.05, 1.06))
    leech = [off(2.0, 1.1), off(1.88, 1.9, 0.05), off(1.62, 2.8, 0.08), off(1.25, 3.7, 0.08), off(0.75, 4.6, 0.05), off(0.12, 5.4)]
    main = Polygon([off(0.0, 1.1)] + curve(leech, 4) + [off(0.0, 5.4)]).buffer(0.3)
    tack, head, clew = at(1.80, 0.0, 0.62), at(0.36, 0.0, 4.25), at(0.12, -0.50, 0.98)
    jib = Polygon(curve([tack, at(1.36, -0.05, 1.7), at(0.87, -0.06, 2.95), head], 4) + curve([head, at(0.45, -0.30, 3.0), at(0.33, -0.45, 1.9), clew], 4)[1:] +
                  curve([clew, at(0.75, -0.42, 0.78), tack], 4)[1:]).buffer(0.3)
    colours = [lin(0, head[1], 0, tack[1], (0, PAL[t]['sail'], 1), (0.55, PAL[t]['sail2'], 1), (1, PAL[t]['sail2'], 1)) for t in ('light', 'dark')]
    sc.add(jib, *colours)
    sc.gear(main, 'deck')
    sc.addp(Polygon([off(-0.2, 3.35), off(2.2, 3.15), off(2.2, 2.55), off(-0.2, 2.75)]).intersection(main), 'stripe')
    sc.addp(unary_union([stroke([off(-0.1, z), off(2.2, z - 0.12)], 0.6) for z in (1.75, 4.05, 4.75)]).intersection(main), 'stripe', 0.5)
    mast = stroke([at(*foot), at(*top)], 1.9)
    sc.addp(mast, 'rail')  # dark at night too, before the white sail
    sc.addp(stroke_line(boom, 1.7), 'rail')
    sc.addp(stroke([head, at(1.86, 0, 0.62)], 0.6), 'ink', 0.8)
    sc.mark(mast, main, jib)
    assert at(*top)[0] < at(*foot)[0] < at(0, 1, 0.4)[0], 'the boat does not heel away from the wind'
    assert boom[1][0] < boom[0][0], 'the boom points at the bow'

    # The sailor: the feet under the strap in the middle, the knees on the edge, the back out over the water.
    hip = at(-0.55, 0.98, 0.60)
    out = math.radians(52)
    neck = at(-0.50, 0.98 + 0.513 * math.sin(out), 0.60 + 0.513 * math.cos(out))
    feet = (at(-0.50, 0.26, 0.40), at(-0.60, 0.26, 0.40))
    sheet, tiller = at(-0.34, 0.90, 1.02), at(-0.80, 1.02, 0.78)
    rudder = at(stern, 0.0, 0.55)
    sc.addp(stroke_line([at(stern - 0.05, 0, 0.62), at(stern - 0.12, 0, 0.0)], 2.2), 'rail')
    sc.addp(stroke_line([rudder, at(-1.25, 0.06, 0.60)], 1.3), 'rail')
    sc.addp(stroke_line([at(-1.25, 0.06, 0.60), tiller], 1.0), 'ink')
    sc.addp(stroke([off(1.5, 1.04), at(-0.75, 0.0, 0.50), sheet], 0.7), 'ink', 0.9)
    toes = ((0.012, 0.03), (-0.06, -0.03))
    body = person(h, hip, neck, feet, (sheet, tiller), (1, 1), (-1, -1), (toes, toes), shoulders=0.03, hips=0.015, look=-22, legs=(0.84, 0.84), arms=(0.85, 0.85))
    assert body.hip[0] > at(-0.55, 0.76, 0.42)[0] and body.head[0] > body.hip[0] + 0.15 * h, 'the sailor does not hike out'
    sc.figure(body.shape)
    (hx, hy), (nx, ny) = hip, neck
    ux, uy = nx - hx, ny - hy
    vest = Polygon([(hx + ux * a - uy * b, hy + uy * a + ux * b) for a, b in ((0.22, -0.17), (0.22, 0.2), (0.85, 0.21), (1.0, 0.12), (1.0, -0.12), (0.85, -0.2))]).buffer(0.4)
    sc.gear(vest, 'accent2')
    return sc


BOATS = {'scull': scull, 'kayak': kayak, 'sailing': sailing}
