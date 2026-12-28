# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The people of the land scenes: runner, walker, hiker, skateboarder, inline skater and scooter rider, side-on.

They are `water_figures.person` silhouettes. `posed` takes the angles of the limbs, as a coach would describe them, and
stands the figure on the ground; the checks here hold what makes each gait readable, and generation fails without it."""
import math
from dataclasses import dataclass, replace

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from figures import ground_shadow, stroke_line, taper
from water_figures import FOREARM, HEAD, SHIN, THIGH, UPPER_ARM, person

HEEL, TOE, SOLE = -0.036, 0.095, 0.03  # of a flat foot: behind, ahead of and under the ankle, in shares of the height
SPINE = 0.285
TALL = 1.8  # metres: the height of a person
FOOT = 0.018  # the radius of the toe, which is the thickness of the sole


@dataclass
class Figure:
    """A person of the land scenes, facing right (1) or left (-1), whose lowest sole is on the ground line."""

    body: object  # water_figures.Body
    h: float
    ground: float
    facing: int
    neck: tuple
    legs: tuple  # front leg first: thigh forward from straight down, bend of the knee, toe down, in degrees
    arms: tuple  # front arm first: upper arm forward from straight down, bend of the elbow (negative = to the back)

    def lift(self, i):
        """How far foot [i] is above the ground, in shares of the height."""
        return (self.ground - self.body.shoes[i].bounds[3]) / self.h

    def back(self, up, out):
        """A point beside the spine: [up] from the hip to the neck (0 to 1), [out] behind it in shares of the height."""
        (hx, hy), (nx, ny) = self.body.hip, self.neck
        ln = math.hypot(nx - hx, ny - hy)
        ux, uy = (nx - hx) / ln, (ny - hy) / ln
        return (hx + (nx - hx) * up + self.facing * uy * out * self.h, hy + (ny - hy) * up - self.facing * ux * out * self.h)


def posed(x, ground, h, lean, legs, arms, facing=1, look=0.0, shoulders=0.02, hips=0.01, build=1.0, waist=None):
    """A person whose hip is over [x] and whose lowest sole is at [ground]. [lean]: the trunk, degrees forward. [legs] and
    [arms]: see `Figure`, the front one first, in the direction of [facing]."""
    def turn(p, a, r):
        """From p, r along a direction that is [a] degrees forward of straight down."""
        return (p[0] + facing * math.sin(math.radians(a)) * r * h, p[1] + math.cos(math.radians(a)) * r * h)

    def rotated(dx, dy, a):
        c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
        return (facing * (dx * c - dy * s), dx * s + dy * c)

    def build_at(y):
        hip = (x, y)
        neck = turn(hip, 180 - lean, SPINE)
        up = math.radians(lean)
        ux, uy = facing * math.sin(up), -math.cos(up)
        feet, hands, soles = [], [], []
        for i, (thigh, bend, down) in enumerate(legs):
            side = (hips if i == 0 else -hips) * h * facing
            socket = (hip[0] + side * abs(uy), hip[1] + side * ux * facing)
            feet.append(turn(turn(socket, thigh, THIGH * 0.9999), thigh - bend, SHIN * 0.9999))
            soles.append((rotated(HEEL, SOLE, down), rotated(TOE, SOLE, down)))
        for i, (upper, bend) in enumerate(arms):
            side = (shoulders if i == 0 else -shoulders) * h * facing
            joint = (neck[0] - ux * 0.035 * h + side * abs(uy), neck[1] - uy * 0.035 * h + side * ux * facing)
            hands.append(turn(turn(joint, upper, UPPER_ARM * 0.9999), upper + bend, FOREARM * 0.9999))
        return neck, person(h, hip, neck, feet, hands, (-facing,) * 2, [facing if bend >= 0 else -facing for _, bend in arms], soles, shoulders=shoulders,
                            hips=hips, look=look * facing, build=build, waist=waist)

    _, body = build_at(ground)
    neck, body = build_at(ground - (max(s.bounds[3] for s in body.shoes) - ground))
    return Figure(body, h, ground, facing, neck, tuple(legs), tuple(arms))


def moved(f, dy):
    """The figure [dy] lower."""
    def down(p):
        return p[0], p[1] + dy

    b = f.body
    body = replace(b, shape=affinity.translate(b.shape, 0, dy), hands=tuple(map(down, b.hands)), feet=tuple(map(down, b.feet)),
                   head=down(b.head), hip=down(b.hip), shoes=tuple(affinity.translate(s, 0, dy) for s in b.shoes))
    return replace(f, body=body, neck=down(f.neck), ground=f.ground + dy)


def runner(x, ground, h, facing=1):
    """A runner at toe-off."""
    f = posed(x, ground, h, 9, ((54, 72, -4), (-27, 9, 52)), ((18, 92), (-52, 88)), facing, look=4, build=0.95)
    check_stride(f)
    return f


def check_stride(f):
    """What makes a run and not a lunge: only the toe of the back foot is on the ground, that leg is almost straight, the
    front thigh is lifted 45 to 60 degrees with the foot clear of the ground, the elbows are bent about 90 degrees, and the
    arm on the side of the back leg is in front."""
    assert abs(f.lift(1)) < 0.002 and f.lift(0) >= 0.08, 'the feet are %.2f and %.2f up' % (f.lift(0), f.lift(1))
    assert f.body.knee_flex[1] <= 15, 'the back knee is bent by %.0f' % f.body.knee_flex[1]
    assert 45 <= f.legs[0][0] <= 60, 'the front thigh is lifted by %.0f' % f.legs[0][0]
    assert all(75 <= a <= 105 for a in f.body.elbow_flex), 'elbows %s' % (f.body.elbow_flex,)
    assert f.arms[0][0] > 0 > f.arms[1][0], 'the arms do not swing'


def walker(x, ground, h, facing=1):
    """A walker at heel strike: the front leg straight on its heel, the back foot rolling over its toe, the arms swinging."""
    f = posed(x, ground, h, 3, ((25, 4, -20), (-13, 30, 30)), ((32, 22), (-38, 8)), facing, build=0.95)
    assert max(abs(f.lift(i)) for i in (0, 1)) < 0.012, 'a walker has both feet on the ground: %.3f, %.3f' % (f.lift(0), f.lift(1))
    assert f.legs[0][2] < 0 < f.legs[1][2], 'no heel strike'
    assert f.arms[0][0] >= 20 and f.arms[1][0] <= -20, 'the arms do not swing'
    return f


def pack(f, low=0.05, high=1.0, depth=0.15):
    """A rucksack on the back of [f], from the hip to the shoulders."""
    pts = [f.back(low, 0.03), f.back(low + 0.04, depth), f.back(high - 0.22, depth + 0.012), f.back(high, depth * 0.62),
           f.back(high, 0.02)]
    return Polygon(pts).buffer(-0.02 * f.h).buffer(0.035 * f.h, quad_segs=8)


def vest(f):
    """A running vest: the small flat pack high on the back and the strap over the chest."""
    bag = Polygon([f.back(0.42, 0.05), f.back(0.45, 0.115), f.back(0.88, 0.11), f.back(0.97, 0.04)]).buffer(0.016 * f.h, quad_segs=6)
    strap = stroke_line([f.back(0.97, 0.03), f.back(0.84, -0.05), f.back(0.62, -0.062), f.back(0.46, 0.0)], 0.028 * f.h)
    return unary_union([bag, strap])


def cap(f, brim=0.115):
    """A cap: its crown on the head and the peak to the front."""
    (cx, cy), r = f.body.head, HEAD * f.h
    crown = Point(cx, cy).buffer(r * 1.06, quad_segs=16).intersection(box(cx - 2 * r, cy - 2 * r, cx + 2 * r, cy - r * 0.18))
    peak = stroke_line([(cx + f.facing * r * 0.5, cy - r * 0.3), (cx + f.facing * brim * f.h, cy - r * 0.18)], 0.022 * f.h)
    return unary_union([crown, peak])


def helmet(head, r, facing=1, tilt=0.0):
    """A cycle helmet on a head of radius [r]: a smooth shell, a little longer than the head and lower at the back."""
    cx, cy = head
    shell = affinity.scale(Point(-0.1, -0.16).buffer(1, quad_segs=24), 1.26, 1.08)
    above = Polygon([(2, -0.46), (-2, 0.18), (-2, -3), (2, -3)])
    g = shell.intersection(above).buffer(-0.12, quad_segs=8).buffer(0.12, quad_segs=8)
    g = affinity.translate(affinity.scale(g, facing * r, r, origin=(0, 0)), cx, cy)
    return affinity.rotate(g, tilt * facing, origin=head)


def shadow(f, x0, x1, height=0.035, slope=0.0):
    """The soft flat shadow on the ground under [f], from [x0] to [x1] of its height around the hip; on a path that climbs by
    [slope] degrees in the direction of the figure it climbs too, through the toe of the back foot."""
    cx = f.body.hip[0] + f.facing * (x0 + x1) / 2 * f.h
    toe = (f.body.shoes[1].bounds[2 if f.facing > 0 else 0], f.ground)
    return affinity.rotate(ground_shadow(cx, f.ground + 0.002 * f.h, (x1 - x0) / 2 * f.h, height * f.h), -slope * f.facing, origin=toe)


def trekking_pole(hand, tip):
    """A pole from a little above the hand to its tip, with a small basket."""
    ux, uy = hand[0] - tip[0], hand[1] - tip[1]
    ln = math.hypot(ux, uy)
    top = (hand[0] + ux / ln * 1.6, hand[1] + uy / ln * 1.6)
    low = (tip[0] + ux * 0.09, tip[1] + uy * 0.09)
    return unary_union([taper(top, tip, 0.62, 0.42), stroke_line([(low[0] - 1.1, low[1]), (low[0] + 1.1, low[1])], 0.9)])


def hiker(x, ground, h, slope, facing=1):
    """A hiker going up a [slope] (degrees), the front foot higher on it, with a rucksack and two poles, one planted ahead
    and one behind. [ground]: the height of the path under the back foot. Returns (figure, rucksack, poles)."""
    f = posed(x, ground, h, 14, ((46, 52, -slope), (-17, 8, 16)), ((34, 62), (-50, 20)), facing, look=-4, build=0.98)
    rise = math.tan(math.radians(slope))

    def path(px):
        """The height of the path at px: it runs through the toe of the back foot."""
        return f.ground - (px - f.body.shoes[1].bounds[2 if facing > 0 else 0]) * facing * rise

    front = f.body.shoes[0]
    gap = path(f.body.feet[0][0]) - front.bounds[3]
    assert -0.02 * h < gap < 0.05 * h, 'the front foot is %.1f above the path' % gap
    ahead, behind = f.body.hands
    assert (f.body.hip[0] - behind[0]) * facing > 0.1 * h, 'the hand of the back pole is hidden behind the body'
    tips = [(px, path(px)) for px in (ahead[0] + facing * 0.13 * h, behind[0] - facing * 0.17 * h)]
    return f, pack(f), unary_union([trekking_pole(hd, t) for hd, t in zip(f.body.hands, tips)])


# ------------------------------------------------------------------ wheels
def skateboard(x, gy, h):
    """A skateboard side-on, wheels on the ground line gy: a deck with both kicktails up, two trucks and two wheels.
    About 0.52 of the rider's height long. Returns (deck, trucks and wheels, the height of the deck)."""
    half, top = 0.26 * h, gy - 0.082 * h
    deck = stroke_line([(x - half, top - 0.045 * h), (x - half * 0.74, top), (x + half * 0.74, top), (x + half, top - 0.045 * h)],
                       0.028 * h)
    r = 0.031 * h
    parts = [Point(wx, gy - r).buffer(r, quad_segs=12) for wx in (x - half * 0.56, x + half * 0.56)]
    parts += [taper((wx, top), (wx, gy - r), 0.03 * h, 0.012 * h) for wx in (x - half * 0.56, x + half * 0.56)]
    return deck, unary_union(parts), top - 0.014 * h


def skateboarder(x, gy, h):
    """A skateboarder rolling to the right: sideways on the board with a foot over each truck, the hips over its
    middle, the knees bent towards nose and tail, the shoulders turned and the arms out. Returns (person, deck, wheels)."""
    deck, wheels, top = skateboard(x, gy, h)

    def P(dx, up):
        return (x + dx * h, top - up * h)

    # The feet lie across the deck: from the side they are short.
    soles = (((-0.026, 0.026), (0.034, 0.028)), ((-0.034, 0.028), (0.026, 0.026)))
    body = person(h, P(0.018, 0.458), P(0.112, 0.742), (P(0.155, 0.044), P(-0.155, 0.044)), (P(0.42, 0.635), P(-0.27, 0.70)),
                  (-1, 1), (1, -1), soles, shoulders=0.075, hips=0.04, look=8)
    assert all(35 <= k <= 65 for k in body.knee_flex), 'a skater stands on open knees: %s' % (body.knee_flex,)
    assert abs(body.hip[0] - x) < 0.05 * h, 'the hips are not over the middle of the board'
    x0, _, x1, _ = deck.bounds
    assert all(x0 < s.bounds[0] and s.bounds[2] < x1 for s in body.shoes), 'a foot is off the board'
    return body, deck, wheels


def inline_boot(ankle, h, turn):
    """An inline skate under an ankle: a cuffed boot and four wheels in a row. Returns (boot, wheels)."""
    r, low = 0.026 * h, 0.088 * h
    x, y = ankle
    boot = unary_union([
        Polygon([(x - 0.045 * h, y - 0.075 * h), (x + 0.042 * h, y - 0.075 * h), (x + 0.05 * h, y + 0.0 * h),
                 (x + 0.105 * h, y + 0.022 * h), (x + 0.115 * h, y + 0.048 * h), (x - 0.055 * h, y + 0.048 * h)])
        .buffer(0.01 * h, quad_segs=6),
        box(x - 0.045 * h, y + 0.045 * h, x + 0.1 * h, y + 0.068 * h)])
    wheels = unary_union([Point(x + (-0.056 + 0.057 * i) * h, y + low).buffer(r, quad_segs=10) for i in range(4)])
    return tuple(affinity.rotate(g, turn, origin=ankle) for g in (boot, wheels))


def inline_skater(x, gy, h):
    """An inline skater pushing off: low over the gliding leg, whose skate stands with all its wheels on the ground under the bent
    knee; the other leg is stretched behind and its skate leaves the ground. Returns (person, boots, wheels)."""
    f = posed(x, gy, h, 36, ((55, 66, 0), (-44, 8, 24)), ((48, 52), (-64, 16)), 1, look=-20)
    dy = gy - 0.114 * h - f.body.feet[0][1]
    glide, push = [inline_boot((fx, fy + dy), h, turn) for (fx, fy), turn in zip(f.body.feet, (0, 24))]
    lift = (gy - push[1].bounds[3]) / h
    assert all(abs(w.bounds[3] - gy) < 0.01 * h for w in glide[1].geoms), 'the gliding skate is not on the ground'
    assert 0.0 <= lift <= 0.08, 'the pushing skate is %.2f above the ground' % lift
    return (moved(f, dy).body, *(unary_union(part) for part in zip(glide, push)))


def scooter_rider(x, gy, h):
    """A kick scooter rolling to the right: one foot on the low deck, the other leg straight behind the wheel after the push, the
    rider upright behind a tall handlebar held with both hands. Returns (person, frame, wheels, helmet)."""
    r = 0.062 * h
    rear, front = (x - 0.17 * h, gy - r), (x + 0.33 * h, gy - r)
    deck_y = gy - 0.055 * h
    head = (front[0] - 0.085 * h, gy - 0.60 * h)
    neck = (front[0] - 0.02 * h, gy - 0.16 * h)
    frame = unary_union([
        stroke_line([(rear[0] + 0.02 * h, deck_y), (front[0] - 0.13 * h, deck_y), neck], 0.034 * h),
        stroke_line([front, neck, head], 0.026 * h),
        stroke_line([(rear[0] - 0.055 * h, rear[1] - 0.045 * h), (rear[0] + 0.02 * h, rear[1] - 0.08 * h),
                     (rear[0] + 0.07 * h, deck_y)], 0.018 * h)])
    bar = stroke_line([(head[0] - 0.05 * h, head[1] - 0.012 * h), (head[0] + 0.02 * h, head[1])], 0.04 * h)
    wheels = unary_union([Point(c).buffer(r, quad_segs=16).difference(Point(c).buffer(r * 0.42, quad_segs=10))
                          for c in (rear, front)] + [bar])
    top = deck_y - 0.017 * h

    def P(dx, up):
        return (x + dx * h, top - up * h)

    foot = P(0.055, 0.046)
    hip = P(-0.005, 0.50)
    spine = 0.29
    a = math.radians(13)
    shoulder = (hip[0] + math.sin(a) * spine * h, hip[1] - math.cos(a) * spine * h)
    knee_a, bend = math.radians(-34), math.radians(2)
    kick = (hip[0] + math.sin(knee_a) * THIGH * h + math.sin(knee_a - bend) * SHIN * h,
            hip[1] + math.cos(knee_a) * THIGH * h + math.cos(knee_a - bend) * SHIN * h)
    t = math.radians(58)
    back = tuple((dx * math.cos(t) - dy * math.sin(t), dx * math.sin(t) + dy * math.cos(t)) for dx, dy in ((HEEL, SOLE), (TOE, SOLE)))
    body = person(h, hip, shoulder, (foot, kick), ((head[0] - 0.02 * h, head[1] - 0.01 * h), (head[0] - 0.05 * h, head[1])),
                  (-1, -1), (1, 1), (((HEEL, 0.028), (TOE, 0.03)), back), shoulders=0.02, hips=0.01, look=2)
    toe = body.shoes[1].bounds
    assert body.knee_flex[1] <= 15 and 0.02 * h <= gy - toe[3] <= 0.1 * h, 'the pushing leg kneels'
    assert toe[2] < rear[0] - r, 'the pushing foot is on the wheel'
    return body, frame, wheels, helmet(body.head, HEAD * h)
