# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The people of the snow scenes (winter.py) with their skis, boards, snowshoes, skates and poles, and the winter clothes that
the land scenes put on too.

The side-on figures are `land_figures.posed`; the alpine skier and the snowboarder, who turn towards the viewer, are
`water_figures.person`. A boot is fixed to its ski at the toe (`on_ski`) and a pole has the length of its sport (`planted`):
generation fails when it is not so."""
import math
from dataclasses import replace

from shapely import affinity
from shapely.geometry import LineString, Point, Polygon
from shapely.ops import unary_union

from figures import stroke_line, taper
from land_figures import HEEL, SOLE, TOE, moved, pack, posed
from water_figures import HEAD, person

# The length of a pole as a share of the skier's height: to the elbow downhill, to the armpit in the classic stride, to the
# chin or the mouth for skating.
POLE = {'alpine': 0.68, 'touring': 0.72, 'classic': 0.83, 'skate': 0.90, 'snowshoe': 0.68}
SNOWSHOE = 0.35  # the length of a snowshoe as a share of the height


def turn(dx, dy, degrees):
    """(dx, dy) turned clockwise on the screen."""
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    return dx * c - dy * s, dx * s + dy * c


# ------------------------------------------------------------------ clothes
def beanie(body, h, lean):
    """A woollen hat pulled over the ears, on a head that leans [lean] degrees forward."""
    r = HEAD * h
    crown = Polygon([(-1.12, 0.12), (-1.14, -0.3), (-0.92, -0.85), (-0.45, -1.2), (0.05, -1.27), (0.55, -1.1), (0.95, -0.68),
                     (1.1, -0.25), (1.1, -0.02)]).buffer(0.08, quad_segs=4)
    g = affinity.scale(crown, r, r, origin=(0, 0))
    return affinity.translate(affinity.rotate(g, lean * 0.8, origin=(0, 0)), *body.head)


def pompom(body, h, lean):
    dx, dy = turn(-0.08, -1.45, lean * 0.8)
    return Point(body.head[0] + dx * HEAD * h, body.head[1] + dy * HEAD * h).buffer(0.42 * HEAD * h, quad_segs=6)


def mittens(body, h):
    return unary_union([Point(p).buffer(0.039 * h, quad_segs=6) for p in body.hands])


def dressed(f):
    """The figure in a winter jacket, whose hem hangs over the hips."""
    # Low over the knee the jacket lies close to the back; its corners are round either way.
    (hx, hy), (nx, ny) = f.body.hip, f.neck
    low = math.degrees(math.atan2(abs(nx - hx), hy - ny)) > 28
    hem = Polygon([f.back(0.3, 0.058), f.back(0.1, 0.066 if low else 0.082), f.back(-0.1 if low else -0.16, 0.05 if low else 0.112), f.back(-0.2, -0.09),
                   f.back(0.1, -0.085), f.back(0.3, -0.07)])
    hem = hem.buffer(-0.022 * f.h, quad_segs=5).buffer(0.03 * f.h, quad_segs=5)
    shape = f.body.shape.union(hem).buffer(0.02 * f.h, quad_segs=6).buffer(-0.02 * f.h, quad_segs=6)
    return replace(f, body=replace(f.body, shape=shape))


# ------------------------------------------------------------------ skis and poles
def ball(f, i):
    """Where the toe of boot [i] is fixed to the ski: the front of its sole."""
    x, y = f.body.feet[i]
    dx, dy = turn(TOE, SOLE + 0.018, f.legs[i][2])
    return x + dx * f.h, y + dy * f.h


def ski(toe, angle, length, w, back=0.46, tip=0.05, tail=0.0):
    """A ski seen from the side whose binding is at [toe]: [back] of its [length] is behind it. The shovel bends up over the last
    seventh by [tip] of the length, and the tail by [tail]. [angle]: how far the front points down, in degrees."""
    a, b = -back * length, (1 - back) * length
    line = [(a, -tail * length), (a + 0.08 * length, 0), (b - 0.16 * length, 0), (b - 0.07 * length, -0.28 * tip * length), (b, -tip * length)]
    g = LineString(line).buffer(w / 2, quad_segs=4).union(taper((a, -tail * length), (0, 0), w * 0.42, w * 0.62)).union(
        taper((0, 0), (b - 0.16 * length, 0), w * 0.62, w * 0.45))
    return affinity.translate(affinity.rotate(g, angle, origin=(0, 0)), toe[0], toe[1] + 0.3 * w)


def on_ski(f, i, angle):
    """The binding of boot [i] on a ski at [angle]: only the toe is fixed, so the heel may be above the ski, never below."""
    lifted = f.legs[i][2] - angle
    assert -0.5 <= lifted <= 60, 'boot %d stands %.0f degrees to its ski' % (i, lifted)
    return ball(f, i)


def stick(hand, tip, h, basket=0.024):
    """A pole with a grip above the hand and a basket a little above the tip."""
    ux, uy = hand[0] - tip[0], hand[1] - tip[1]
    ln = math.hypot(ux, uy)
    ux, uy = ux / ln, uy / ln
    low = (tip[0] + ux * 0.05 * h, tip[1] + uy * 0.05 * h)
    return unary_union([taper((hand[0] + ux * 0.03 * h, hand[1] + uy * 0.03 * h), tip, 0.0125 * h, 0.008 * h),
                        stroke_line([(low[0] - uy * basket * h, low[1] + ux * basket * h), (low[0] + uy * basket * h, low[1] - ux * basket * h)],
                                    0.016 * h)])


def planted(hand, h, share, ground, side=-1, basket=0.024):
    """A pole of [share] of the height from the [hand] to the snow, whose row at x is [ground](x), behind (-1) or ahead (1)."""
    length = share * h
    at = [hand[0] + side * length * i / 200 for i in range(200)]
    x = min(at, key=lambda px: abs(math.dist(hand, (px, ground(px))) - length))
    tip = (x, ground(x))
    assert abs(math.dist(hand, tip) - length) < 0.02 * h, 'a pole of %.2f does not reach the snow' % share
    return stick(hand, tip, h, basket)


def trailing(hand, h, share, angle):
    """A pole in the air, pointing [angle] degrees below the horizontal, backwards."""
    a = math.radians(angle)
    return stick(hand, (hand[0] - math.cos(a) * share * h, hand[1] + math.sin(a) * share * h), h)


def striding(x, y, h, slope, lean, front, back, arms, apart=0.0, **pose):
    """A `posed` figure whose toes are both on a line that climbs by [slope] degrees through (x, y), x being the toe of the back
    foot; the front knee bends as far as that takes. The front foot, farther from us, is [apart] higher. [front]: the thigh and the angle of the foot; [back]: thigh, bend, foot.
    Returns (figure, the row of the snow at x)."""
    rise = math.tan(math.radians(slope))

    def at(bend):
        f = posed(x, y, h, lean, ((front[0], bend, front[1]), back), arms, **pose)
        (ax, ay), (bx, by) = ball(f, 0), ball(f, 1)
        return f, by - (ax - bx) * rise - apart - ay

    lo, hi = 0.0, 120.0
    for _ in range(40):
        mid = (lo + hi) / 2
        lo, hi = (mid, hi) if at(mid)[1] < 0 else (lo, mid)
    f, gap = at(lo)
    assert abs(gap) < 0.01 * h, 'the front foot is %.1f above the snow' % gap
    bx, by = ball(f, 1)
    shape = replace(f.body, shape=affinity.translate(f.body.shape, x - bx, y - by),
                    shoes=tuple(affinity.translate(s, x - bx, y - by) for s in f.body.shoes),
                    **{k: tuple((px + x - bx, py + y - by) for px, py in getattr(f.body, k)) for k in ('feet', 'hands')},
                    head=(f.body.head[0] + x - bx, f.body.head[1] + y - by), hip=(f.body.hip[0] + x - bx, f.body.hip[1] + y - by))
    f = replace(f, body=shape, neck=(f.neck[0] + x - bx, f.neck[1] + y - by), ground=f.ground + y - by)
    return f, lambda px: y - (px - x) * rise


def boot(ankle, down, h, cuff=0.10, sole=0.02, toe=1):
    """A stiff boot over the foot and the lower shin. [down]: the angle of its sole; the cuff leans a little forward. [toe]: 1 when it
    points to the right, -1 to the left."""
    pts = [(-0.05, SOLE + sole), (-0.052, -0.01), (-0.03, -cuff), (0.045, -cuff - 0.008), (0.052, -0.02), (0.098, 0.008), (0.112, SOLE + sole)]
    return Polygon([(ankle[0] + dx * h, ankle[1] + dy * h) for dx, dy in (turn(toe * px, py, down) for px, py in pts)]).buffer(0.006 * h, quad_segs=3)


# ------------------------------------------------------------------ the sports
def ski_tourer(x, y, h, slope):
    """A ski tourer on skins up a [slope]: a long stride, both toes in their pins, the heel of the back boot up, the skis flat on
    the snow, a rucksack. Returns dict(figure, skis, skins, boots, poles, pack, snow)."""
    apart = 0.035 * h
    f, snow = striding(x, y, h, slope, 17, (50, -slope), (-28, 10, 26), ((44, 40), (-38, 22)), apart=apart, look=-10, build=0.95)
    toes = [on_ski(f, i, -slope) for i in (0, 1)]
    skis = [ski(toe, -slope, 0.94 * h, 0.036 * h, tip=0.06) for toe in toes]
    skins = [affinity.translate(LineString([(-0.40 * h, 0), (0.40 * h, 0)]).buffer(0.011 * h, cap_style='flat'), 0, 0.034 * h) for _ in toes]
    skins = [affinity.translate(affinity.rotate(g, -slope, origin=(0, 0)), *toe) for g, toe in zip(skins, toes)]
    poles = [planted(hand, h, POLE['touring'], lambda px, d=d: snow(px) - d, -1) for hand, d in zip(f.body.hands, (apart, 0.0))]
    return dict(figure=dressed(f), skis=skis, skins=skins, poles=poles, snow=snow, pack=pack(f), lean=6,
                boots=[boot(a, leg[2], h) for a, leg in zip(f.body.feet, f.legs)])


def classic_skier(x, y, h):
    """A cross-country skier in the diagonal stride: gliding on the bent front leg, the back leg stretched after the kick, so
    that its ski turns on the tip and lifts its tail, with the boot pinned at the toe and the heel up. The arm opposite to the front leg
    plants its pole, the other swings back. Returns dict(figure, skis, poles)."""
    f = posed(x, y, h, 30, ((36, 55, 0), (-40, 10, 40)), ((64, 24), (-64, 6)), look=-20, build=0.95)
    length, front = 1.08 * h, 0.40  # the back ski touches the snow this far ahead of its binding
    lift = math.degrees(math.asin((y - ball(f, 1)[1]) / (front * length)))
    assert 4 <= lift <= 16, 'the back ski lifts its tail by %.0f degrees' % lift
    skis = [ski(on_ski(f, 0, 0), 0, length, 0.03 * h), ski(on_ski(f, 1, lift), lift, length, 0.03 * h)]
    ahead, behind = f.body.hands
    poles = [planted(ahead, h, POLE['classic'], lambda px: y, -1), trailing(behind, h, POLE['classic'], 16)]
    return dict(figure=dressed(f), skis=skis, poles=poles, lean=8)


def skate_skier(x, y, h):
    """A skating skier: all the weight on the gliding ski, the other leg stretched to the side after the push, nearer to us, with its
    ski turned out: the tails are close and the tips apart, a V. Both poles push at once, the hands in front of the face.
    Returns dict(figure, skis, poles)."""
    f = posed(x, y, h, 24, ((56, 78, 0), (-15, 2, 8)), ((78, 58), (68, 66)), look=-16, build=0.95)
    away, out = -2, 13
    glide, push = on_ski(f, 0, away), ball(f, 1)
    skis = [ski(glide, away, 1.0 * h, 0.03 * h, tip=0.035), ski(push, out, 0.92 * h, 0.032 * h, tip=0.025)]
    ends = [(p[0] + dx * h, p[1] + dy * h) for p, a, n in ((glide, away, 1.0), (push, out, 0.92))
            for dx, dy in (turn(-0.46 * n, 0, a), turn(0.54 * n, 0, a))]
    tails, tips = math.dist(ends[0], ends[2]), math.dist(ends[1], ends[3])
    assert ends[2][1] > ends[0][1] and tails < 0.7 * tips, 'the skis make no V: %.1f and %.1f' % (tails, tips)
    poles = [planted(hd, h, POLE['skate'], lambda px, d=d: glide[1] + d, -1) for hd, d in zip(f.body.hands, (-0.02 * h, 0.09 * h))]
    return dict(figure=dressed(f), skis=skis, poles=poles, lean=6)


def snowshoe(L):
    """A snowshoe from above, foreshortened: a round front and a frame that narrows to its tail, its binding at (0, 0)."""
    side = [(-0.60, 0.012), (-0.42, 0.07), (-0.1, 0.12), (0.16, 0.125), (0.30, 0.095), (0.38, 0.03)]
    pts = side + [(px, -py) for px, py in side[::-1]]
    return Polygon([(px * L, py * L * 0.8) for px, py in pts]).buffer(0.02 * L, quad_segs=4)


def snowshoer(x, y, h):
    """A walker on snowshoes: a wide stride, the front knee lifted high enough to clear the deep snow, the tail of the front shoe still
    dragging; two poles with large baskets. Returns dict(figure, shoes, webs, poles)."""
    f = posed(x, y, h, 10, ((48, 54, -14), (-20, 14, 14)), ((40, 48), (-46, 24)), look=-4, build=0.98)
    shoes, webs = [], []
    for i, tilt in ((0, -14), (1, 3)):
        fx, fy = ball(f, i)
        shoe = affinity.translate(affinity.rotate(snowshoe(SNOWSHOE * h), tilt, origin=(0, 0)), fx - 0.035 * h, fy + 0.006 * h)
        shoes.append(shoe)
        webs.append(shoe.buffer(-0.013 * h))
        long = math.dist(*[shoe.minimum_rotated_rectangle.exterior.coords[k] for k in (0, 1)]), math.dist(
            *[shoe.minimum_rotated_rectangle.exterior.coords[k] for k in (1, 2)])
        assert 0.32 <= max(long) / h <= 0.40, 'a snowshoe of %.2f' % (max(long) / h)
    poles = [planted(hand, h, POLE['snowshoe'], lambda px: y + 0.02 * h, side, basket=0.05) for hand, side in zip(f.body.hands, (1, -1))]
    return dict(figure=dressed(f), shoes=shoes, webs=webs, poles=poles, lean=5)


def ice_skate(ankle, down, h):
    """A skate under an ankle: a slim boot to above the ankle and a blade longer than the boot. Returns (boot, blade)."""
    def at(px, py):
        dx, dy = turn(px, py, down)
        return ankle[0] + dx * h, ankle[1] + dy * h

    shoe = Polygon([at(*p) for p in ((-0.052, 0.045), (-0.05, 0.012), (-0.032, -0.03), (-0.037, -0.105), (0.036, -0.105), (0.034, -0.034),
                                     (0.056, -0.002), (0.1, 0.012), (0.114, 0.045))]).buffer(0.008 * h, quad_segs=4)
    blade = unary_union([stroke_line([at(-0.09, 0.079), at(0.13, 0.079), at(0.155, 0.064)], 0.016 * h),
                         stroke_line([at(-0.025, 0.05), at(-0.032, 0.079)], 0.02 * h), stroke_line([at(0.07, 0.05), at(0.076, 0.079)], 0.02 * h)])
    return shoe, blade


BLADE = 0.087  # the edge of the blade under the ankle, as a share of the height


def ice_skater(x, y, h):
    """An ice skater pushing off: low over the gliding knee, the other leg stretched to the side with the blade on its edge, one arm
    ahead and the other behind. (x, y): the hip and the ice under the gliding blade. Returns dict(figure, boots, blades)."""
    f = posed(x, y, h, 40, ((58, 70, 0), (-50, 6, 30)), ((66, 28), (-78, 8)), look=-26, build=0.95)
    f = moved(f, y - BLADE * h - f.body.feet[0][1])
    boots, blades = zip(*(ice_skate(a, down, h) for a, down in zip(f.body.feet, (0, 34))))
    assert abs(blades[0].bounds[3] - y) < 0.01 * h and blades[1].bounds[3] < y, 'the gliding skate is not on the ice'
    return dict(figure=dressed(f), boots=boots, blades=blades, lean=16)


def edged(toe, angle, length, w, back=0.46, tip=0.04, tail=0.0):
    """A ski or board on its edge, seen a little from below: the top sheet and, under it, the strip of the base that shows."""
    top = ski(toe, angle, length, w, back, tip, tail)
    dx, dy = turn(0, 0.62 * w, angle)
    return top, affinity.translate(top, dx, dy)


def alpine_skier(x, y, h, fall):
    """A skier in a carved turn, coming down to the right and towards the viewer: both skis parallel on their edges, the legs inclined
    into the turn with the outer one, nearer to us, almost straight, the upper body above them, the hands wide and in front, a pole in
    each. [fall]: how steep the skis run, in degrees; (x, y): the ankle of the outer boot.
    Returns dict(body, skis, bases, boots, poles, tails, fall)."""
    def P(dx, up):
        return x + dx * h, y - up * h

    outer, inner = P(0.0, 0.0), P(0.17, 0.075)
    sole = tuple(turn(dx, dy, fall) for dx, dy in ((HEEL, SOLE), (TOE * 0.9, SOLE)))
    hip, neck = P(0.20, 0.425), P(0.37, 0.655)
    hands = P(0.66, 0.50), P(0.045, 0.52)
    body = person(h, hip, neck, (inner, outer), hands, (-1, -1), (1, -1), (sole, sole), shoulders=0.075, hips=0.045, look=-20, build=0.98)
    assert body.knee_flex[1] < body.knee_flex[0], 'the outer leg carries the turn: %s' % (body.knee_flex,)
    incline = math.degrees(math.atan2(hip[0] - outer[0], outer[1] - hip[1]))
    assert 18 <= incline <= 40, 'the legs lean by %.0f degrees' % incline
    pairs, tails = [], []
    for ax, ay in (inner, outer):
        dx, dy = turn(0.03, SOLE + 0.03, fall)
        pairs.append(edged((ax + dx * h, ay + dy * h), fall, 0.92 * h, 0.036 * h, back=0.5))
        tx, ty = turn(-0.45 * h, 0, fall)
        tails.append((ax + dx * h + tx, ay + dy * h + ty))
    poles = [stick(hd, (hd[0] + dx * h, hd[1] + dy * h), h) for hd, (dx, dy) in zip(hands, (_pole(152), _pole(160)))]
    return dict(body=body, skis=[a for a, _ in pairs], bases=[b for _, b in pairs], boots=[boot(a, fall, h, cuff=0.115) for a in (inner, outer)],
                poles=poles, lean=14, tails=tails, fall=fall)


def _pole(angle):
    """A downhill pole held clear of the snow, its tip [angle] degrees clockwise from the direction of travel."""
    return turn(POLE['alpine'], 0, angle)


def snowboarder(x, y, h, fall):
    """A snowboarder on the edge of the board: sideways, a foot over each binding, the knees bent over the toes, towards us, the hips
    low between the feet, the shoulders along the board, the front arm to the nose and the head turned there.
    (x, y): the middle of the board. Returns dict(body, board, base, binds, boots, tails, fall)."""
    def P(dx, up):
        a, b = turn(dx, -up, fall)
        return x + a * h, y + b * h

    front, back = P(0.175, 0.075), P(-0.175, 0.075)
    hip, neck = P(-0.02, 0.375), P(0.085, 0.655)
    soles = (tuple(turn(dx, dy, fall + 4) for dx, dy in ((-0.035, 0.028), (0.045, 0.03))), tuple(turn(dx, dy, fall - 4) for dx, dy in ((0.035, 0.028), (-0.045, 0.03))))
    body = person(h, hip, neck, (front, back), (P(0.46, 0.56), P(-0.28, 0.66)), (-1, 1), (1, -1), soles, shoulders=0.09, hips=0.05, look=10,
                  legs=(0.86, 0.86))
    assert all(45 <= k <= 100 for k in body.knee_flex), 'a snowboarder rides on bent knees: %s' % (body.knee_flex,)
    length = 0.88 * h
    deck, base = edged(P(0, 0.022), fall, length, 0.04 * h, back=0.5, tip=0.05, tail=0.05)
    binds = [Polygon([P(dx - 0.055, 0.03), P(dx - 0.05, 0.05), P(dx + 0.05, 0.05), P(dx + 0.055, 0.03)]).buffer(0.008 * h) for dx in (0.175, -0.175)]
    binds += [stroke_line([P(dx - s * 0.05, 0.05), P(dx - s * 0.062, 0.17)], 0.024 * h) for dx, s in ((0.175, 1), (-0.175, -1))]
    boots = [boot(front, fall, h), boot(back, fall, h, toe=-1)]
    # Duck stance: the toes point to the nose and to the tail, and each highback stands behind its heel.
    for shoe, ankle, highback in zip(boots, (front, back), binds[2:]):
        x0, _, x1, _ = shoe.bounds
        toe = 1 if x1 - ankle[0] > ankle[0] - x0 else -1
        assert (highback.centroid.x - ankle[0]) * toe < 0, 'a highback stands at the toes'
    return dict(body=body, board=deck, base=base, binds=binds, boots=boots, lean=10, tails=[P(-0.40, 0.022)], fall=fall)
