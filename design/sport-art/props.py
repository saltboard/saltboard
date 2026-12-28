# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""What stands beside the road in the land scenes: palms, trees, dune grass, acacias and rocks, lit from the side of the sun."""
import math
import random

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from figures import taper

MIN_SCALE = 0.7  # the smallest a prop is drawn in the share image


def lit(sc, x):
    """The side the light comes from at [x]: 1 = from the right."""
    return 1 if sc.sun_x is None or sc.sun_x >= x else -1


def dark_side(sc, g, x, tilt=0.0):
    """The half of [g] away from the sun, past a line through [x] that leans by [tilt] over 100 units of height."""
    s = -lit(sc, x)
    x0, y0, x1, y1 = g.bounds
    lean = tilt * (y1 - y0) / 100
    return g.intersection(Polygon([(x - s * lean, y0 - 1), (x + s * lean, y1 + 1), (x + s * 200, y1 + 1), (x + s * 200, y0 - 1)]))


# ------------------------------------------------------------------ palms
def _frond(heart, angle, length, droop, width):
    """A feathered frond: a rib that leaves the [heart] at [angle] (degrees above the horizontal) and droops, with leaflets on
    both sides, the lower ones longer as they hang and all shorter towards the thin tip. One closed outline with a tooth for each leaflet."""
    r = math.radians(angle)

    def rib(t):
        return (heart[0] + math.cos(r) * length * t, heart[1] - math.sin(r) * length * t + droop * length * (0.55 * t * t + 0.6 * t ** 3))

    n = 12
    sides = {1: [], -1: []}
    for i in range(n):
        t = 0.10 + 0.90 * i / (n - 1)
        (ax, ay), (bx, by) = rib(t), rib(t + 0.02)
        ln = math.hypot(bx - ax, by - ay)
        ux, uy = (bx - ax) / ln, (by - ay) / ln
        reach = width * math.sin(math.pi * (0.24 + 0.76 * t))
        for s in sides:
            nx, ny = -uy * s, ux * s
            hang = 1.15 if ny > 0 else 0.62
            sides[s] += [(ax + nx * reach * 0.16, ay + ny * reach * 0.16),
                         (ax + ux * reach * 0.62 + nx * reach * hang, ay + uy * reach * 0.62 + ny * reach * hang + 0.12 * reach)]
    return Polygon([heart] + sides[1] + [rib(1.06)] + sides[-1][::-1]).buffer(0)


FRONDS_BACK = ((78, 0.36, 0.30), (32, 0.43, 0.52), (152, 0.43, 0.52), (-14, 0.38, 0.42), (196, 0.38, 0.42))
FRONDS_FRONT = ((54, 0.43, 0.60), (112, 0.40, 0.46), (134, 0.44, 0.64), (8, 0.45, 0.46), (173, 0.45, 0.46), (-44, 0.31, 0.30),
                (226, 0.31, 0.30))


def palm_shape(x, y, h, lean, seed=0):
    """A coconut palm whose crown sits [h] above its foot (x, y): a slender trunk with a swollen base that curves up as it leans
    by [lean] of its height, and long drooping fronds. Returns (trunk, back fronds, front fronds, coconuts, heart)."""
    r = random.Random(seed)
    curve = [(x + lean * h * t ** 1.7, y - h * t) for t in [i / 12 for i in range(13)]]

    def half(t):
        return h * (0.0125 + 0.024 * math.exp(-t * 11) + 0.004 * (1 - t))

    trunk = unary_union([taper(a, b, half(i / 12), half((i + 1) / 12)) for i, (a, b) in enumerate(zip(curve, curve[1:]))])
    trunk = trunk.intersection(box(x - h, y - 2 * h, x + h, y + 0.2))
    heart = curve[-1]

    def crown(rows):
        return unary_union([_frond(heart, a + r.uniform(-7, 7) - lean * 40, ln * h * r.uniform(0.94, 1.06), droop, 0.082 * h)
                            for a, ln, droop in rows])

    nuts = unary_union([Point(heart[0] + dx * h, heart[1] + dy * h).buffer(0.021 * h, quad_segs=6)
                        for dx, dy in ((-0.026, 0.028), (0.022, 0.03), (0.0, 0.045))])
    return trunk, crown(FRONDS_BACK), crown(FRONDS_FRONT), nuts, heart


CROWNS_APART = 0.3  # the least distance of the hearts of two palms in a group, as a share of their heights together


def palms(sc, *each):
    """A group of palms, each (x, y, height, lean): one prop. Their trunks and hearts have to be whole; the ends of the fronds
    may run out of the picture, as the crown of a tall palm does in a photo."""
    shapes = [palm_shape(*p, seed=i + int(p[2])) for i, p in enumerate(each)]
    for (_, _, _, _, a), (_, _, _, _, b), p, q in zip(shapes, shapes[1:], each, each[1:]):
        assert math.dist(a, b) >= CROWNS_APART * (p[2] + q[2]), 'two crowns merge into one'
    whole = unary_union([g for trunk, _, _, nuts, _ in shapes for g in (trunk, nuts)])
    with sc.part('Prop', whole=whole, min_scale=MIN_SCALE):
        for trunk, back, front, nuts, _ in shapes:
            sc.addp(back, 'palm2')
            sc.addp(trunk, 'trunk')
            sc.addp(dark_side(sc, trunk, trunk.centroid.x), 'trunk2', 0.5)
            sc.addp(front, 'palm')
            sc.addp(nuts, 'trunk')


# ------------------------------------------------------------------ trees
def pine(sc, x, y, s=1.0, snow=False):
    """A spruce: trunk and three stacked tiers; with snow, a white cap on each tier."""
    sc.addp(box(x - 1.6 * s, y - 8 * s, x + 1.6 * s, y), 'trunk')
    rows = ((18, 40, 8), (14, 52, 22), (10, 62, 36))
    tiers = [Polygon([(x - w * s, y - bot * s), (x, y - top * s - 6 * s), (x + w * s, y - bot * s)]) for w, top, bot in rows]
    body = unary_union(tiers)
    sc.addp(body, 'prop')
    sc.addp(dark_side(sc, body, x), 'prop2')
    if snow:
        caps = []
        for tri, (w, top, bot) in zip(tiers, rows):
            band = Polygon([(x - w * s * 0.9, y - bot * s - 1 * s), (x - w * s * 0.45, y - bot * s - 4.5 * s),
                            (x, y - bot * s - 2 * s), (x + w * s * 0.5, y - bot * s - 5 * s),
                            (x + w * s * 0.9, y - bot * s - 1 * s), (x + w * s, y - bot * s + 0.5),
                            (x - w * s, y - bot * s + 0.5)])
            caps.append(band.intersection(tri))
            caps.append(tri.intersection(Point(x, y - top * s - 6 * s).buffer(7 * s)))
        sc.addp(unary_union(caps), 'snow', 0.95, 0.9)


def tree(sc, x, y, s=1.0):
    """A deciduous tree: a trunk with two boughs and a round crown of blobs."""
    sc.addp(unary_union([taper((x, y), (x + 0.6 * s, y - 24 * s), 2.6 * s, 1.5 * s),
                         taper((x + 0.4 * s, y - 15 * s), (x + 8 * s, y - 27 * s), 1.3 * s, 0.8 * s),
                         taper((x + 0.4 * s, y - 17 * s), (x - 7 * s, y - 27 * s), 1.2 * s, 0.8 * s)]), 'trunk')
    crown = unary_union([Point(x + dx * s, y - dy * s).buffer(r * s) for dx, dy, r in
                         ((-12, 31, 10), (12, 32, 10.5), (-6, 43, 12), (7, 45, 11.5), (0, 33, 11))])
    sc.addp(crown, 'prop')
    side = -lit(sc, x)
    sc.addp(crown.intersection(affinity.translate(crown, side * 9 * s, 6 * s)), 'prop2')


def acacia(sc, x, y, s=1.0):
    """An umbrella thorn: a forked trunk under a wide flat crown."""
    sc.addp(unary_union([taper((x, y), (x + 1 * s, y - 14 * s), 2.2 * s, 1.5 * s),
                         taper((x + 1 * s, y - 14 * s), (x - 14 * s, y - 34 * s), 1.4 * s, 0.7 * s),
                         taper((x + 1 * s, y - 14 * s), (x + 15 * s, y - 35 * s), 1.4 * s, 0.7 * s),
                         taper((x + 1 * s, y - 14 * s), (x + 2 * s, y - 36 * s), 1.1 * s, 0.7 * s)]), 'trunk')
    crown = unary_union([affinity.scale(Point(x + dx * s, y - dy * s).buffer(r * s), 1, k) for dx, dy, r, k in
                         ((-13, 37, 13, 0.36), (13, 38, 14, 0.36), (0, 41, 17, 0.34))])
    sc.addp(crown, 'leaf')
    sc.addp(crown.intersection(affinity.translate(crown, -lit(sc, x) * 4 * s, 3.4 * s)), 'leaf2')


def grass(sc, x, y, s=1.0, seed=0):
    """Marram grass on a dune: a fan of thin blades that bend over."""
    r = random.Random(seed)
    blades = []
    for i in range(11):
        a = math.radians(-62 + 124 * i / 10 + r.uniform(-6, 6))
        ln = (17 + r.uniform(-5, 6)) * s
        tip = (x + math.sin(a) * ln * 1.1, y - math.cos(a) * ln)
        mid = (x + math.sin(a) * ln * 0.45, y - math.cos(a) * ln * 0.62)
        foot = x + (i - 5) * 0.5 * s
        blades.append(taper((foot, y), mid, 0.75 * s, 0.6 * s).union(taper(mid, tip, 0.6 * s, 0.2 * s)))
    sc.addp(unary_union(blades), 'prop' if seed % 2 else 'prop2')


def bush(sc, x, y, s=1.0):
    """A low round bush."""
    g = unary_union([Point(x + dx * s, y - dy * s).buffer(r * s) for dx, dy, r in ((-7, 4, 5.5), (0, 7, 7), (8, 4.5, 6))])
    g = g.intersection(box(x - 40 * s, y - 40 * s, x + 40 * s, y + 0.3))
    sc.addp(g, 'prop')
    sc.addp(g.intersection(affinity.translate(g, -lit(sc, x) * 4 * s, 3.5 * s)), 'prop2')


def rocks(sc, x, y, s=1.0):
    """Two boulders, each with the face away from the sun in the shade."""
    big = Polygon([(x - 14 * s, y), (x - 12 * s, y - 8 * s), (x - 4 * s, y - 14 * s), (x + 5 * s, y - 11 * s), (x + 10 * s, y)])
    small = Polygon([(x + 8 * s, y), (x + 11 * s, y - 6 * s), (x + 17 * s, y - 7 * s), (x + 21 * s, y)])
    for g, at in ((small, x + 15 * s), (big, x - 1 * s)):
        g = g.buffer(1.0 * s, quad_segs=3).intersection(box(x - 99, y - 99, x + 99, y + 0.4))
        sc.addp(g, 'stone')
        sc.addp(dark_side(sc, g, at, tilt=60 * s), 'stone2')


def stones(sc, places, key='stone'):
    """Single flat stones on the ground, each (x, y, half width)."""
    sc.addp(unary_union([affinity.scale(Point(x, y).buffer(r, quad_segs=3), 1.0, 0.62) for x, y, r in places]), key)


def signpost(sc, x, y, s=1.0):
    """A wooden signpost with two blank arms."""
    with sc.part('Prop', min_scale=MIN_SCALE):
        sc.addp(box(x - 1.2 * s, y - 40 * s, x + 1.2 * s, y), 'trunk')
        for top, d in ((37, 1), (28, -1)):
            sc.addp(Polygon([(x - d * 4 * s, y - top * s), (x + d * 13 * s, y - top * s), (x + d * 17 * s, y - (top - 3) * s),
                             (x + d * 13 * s, y - (top - 6) * s), (x - d * 4 * s, y - (top - 6) * s)]), 'path')


def cairn(sc, x, y, s=1.0):
    """A pile of flat stones, as walkers build them beside a path."""
    with sc.part('Prop', min_scale=MIN_SCALE):
        for i, (dx, up, w, hh) in enumerate(((0, 3, 11, 3.4), (-1, 8.6, 8.6, 2.8), (1, 13.2, 6.6, 2.3), (0, 17, 4.4, 1.9))):
            sc.addp(affinity.scale(Point(x + dx * s, y - up * s).buffer(1, quad_segs=6), w * s, hh * s), 'stone2' if i % 2 else 'stone')


def beside(sc, x, y, far=False):
    """The side props of a setting as one uneven group around [x]: two of different size, or one smaller one farther away."""
    k = sc.setting
    if k == 'tropical':
        if far:
            palms(sc, (x, y - 8, 62, -0.14))
        else:
            palms(sc, (x - 13, y, 104, -0.12), (x + 16, y + 3, 78, 0.13))
        return
    rows = [(x, y - 3, 0.62)] if far else [(x + 22, y - 4, 0.68), (x - 5, y, 1.08)]
    with sc.part('Prop', min_scale=MIN_SCALE):
        for i, (px, py, s) in enumerate(rows):
            if k == 'coast':
                grass(sc, px - 6 * s, py, s * 1.1, i * 2)
                grass(sc, px + 7 * s, py + 1.5, s * 0.85, i * 2 + 1)
            elif k == 'countryside':
                tree(sc, px, py, s * 1.15)
            elif k in ('winter', 'mountains'):
                pine(sc, px, py, s, snow=k == 'winter')
            elif i == len(rows) - 1:
                acacia(sc, px, py, s * 1.25)
            else:
                rocks(sc, px + 8, py + 6, s)
