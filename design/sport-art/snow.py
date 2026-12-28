# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""What snow does to a landscape: white peaks with bands of rock above a tree line, spruces that carry it on their boughs, bare
trees, and the long blue shadows of a low sun. settings.py, land.py and winter.py build their winter from it."""
import math
import random

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import HORIZON, VH, X0, X1
from figures import taper

# Loose stones and small trees stand here only: the share image never shows more of a land scene (`ShareScenePlacementTest`).
SEEN = (-60, 660)


# ------------------------------------------------------------------ shadows
def cast(g, x, y, sun_x, length=0.9):
    """The shadow of [g], which stands at (x, y), on level snow: away from the sun that lies on the horizon at [sun_x], so towards the
    viewer. [length]: that of the shadow of something one unit high."""
    dx, dy = x - sun_x, (y - HORIZON) * 0.9
    ln = math.hypot(dx, dy)
    kx, ky = dx / ln * length, dy / ln * length * 0.72
    # A point u above the foot lands kx * u beside it and ky * u in front of it.
    flat = affinity.affine_transform(g, [1, -kx, 0, -ky, kx * y, y + ky * y])
    return flat.simplify(0.45).buffer(0).intersection(box(X0, 0, X1, 211.5))


# ------------------------------------------------------------------ trees
TIERS = ((0.30, 0.02, 0.44), (0.245, 0.25, 0.64), (0.19, 0.46, 0.82), (0.125, 0.66, 1.0))  # half width, foot and top, in shares of the height


def _bough(x, y, h, w, low, top):
    """One tier of a spruce: boughs that hang down a little at their ends, with a ragged lower edge."""
    left = [(-1, 0), (-0.52, 0.42), (0, 1)]
    edge = [(1, 0), (0.62, 0.10), (0.42, -0.02), (0.12, 0.10), (-0.14, -0.02), (-0.44, 0.10), (-0.66, 0.0)]
    pts = left + [(-px, py) for px, py in left[1::-1]] + edge[1:]
    return Polygon([(x + px * w * h, y - (low + py * (top - low)) * h) for px, py in pts]).buffer(0)


def spruce(sc, x, y, h):
    """A spruce [h] high in deep snow: the snow lies on top of its boughs and has buried its trunk, blue on the side away from the
    sun."""
    away = 1 if sc.sun_x is not None and sc.sun_x < x else -1
    tiers = [_bough(x, y, h, *t) for t in TIERS]
    body = unary_union(tiers)
    shade = box(x if away > 0 else x - h, y - 2 * h, x + h if away > 0 else x, y + 1)
    sc.addp(body, 'prop')
    sc.addp(body.intersection(shade), 'prop2')
    snow, above = [], None
    for tier, (w, low, top) in reversed(list(zip(tiers, TIERS))):
        lying = tier.difference(affinity.translate(tier, 0, 0.085 * h))
        lumps = unary_union([Point(x + px * w * h, y - (low + (1 - abs(px)) * (top - low)) * h + 0.075 * h).buffer(0.034 * h, quad_segs=3)
                             for px in (-0.62, -0.3, 0.12, 0.5)])
        lying = lying.union(lumps.intersection(tier))
        snow.append(lying if above is None else lying.difference(above))
        above = tier if above is None else above.union(tier)
    snow = unary_union(snow)
    sc.addp(snow, 'snow')
    sc.addp(snow.intersection(shade), 'back2', 0.75, 0.6)
    drift = Point(0, 0).buffer(1, quad_segs=6).intersection(box(-2, -2, 2, 0.35))
    sc.addp(affinity.translate(affinity.scale(drift, 0.27 * h, 0.075 * h, origin=(0, 0)), x, y + 0.01 * h), 'snow')


def bare_tree(sc, x, y, h):
    """A tree without its leaves: a trunk that forks into boughs and twigs."""
    limbs = []

    def grow(px, py, angle, length, r, depth):
        ex, ey = px + math.sin(math.radians(angle)) * length, py - math.cos(math.radians(angle)) * length
        limbs.append(taper((px, py), (ex, ey), r, r * 0.62))
        if depth:
            for turn, share in ((-30 - 3 * depth, 0.70), (6, 0.78), (31, 0.66)):
                grow(px + (ex - px) * (1.0 if turn == 6 else 0.82), py + (ey - py) * (1.0 if turn == 6 else 0.82), angle * 0.8 + turn, length * share,
                     r * 0.60, depth - 1)

    grow(x, y, 2, 0.34 * h, 0.032 * h, 3)
    sc.addp(unary_union(limbs), 'prop')


def forest(sc, foot, size, seed, gap=(0.6, 1.15), clear=()):
    """A row of small spruces in uneven groups along the line [foot](x), dusted with snow: part of the background, so one shape. No tree
    stands in the ranges [clear]."""
    r = random.Random(seed)
    trees, white, x = [], [], SEEN[0]
    while x < SEEN[1]:
        h = r.uniform(*size)
        if not any(a < x < b for a, b in clear):
            y = foot(x) + 0.8
            tiers = [Polygon([(x - w * h, y - low * h), (x, y - top * h), (x + w * h, y - low * h)]) for w, low, top in
                     ((0.26, 0.0, 0.62), (0.19, 0.34, 1.0))]
            trees += tiers
            # Snow on the boughs of the side of the light.
            white += [Polygon([(x, y - top * h), (x - w * h, y - low * h), (x - 0.45 * w * h, y - (low + 0.03) * h), (x + 0.3 * w * h, y - (top - 0.42 * (top - low)) * h)])
                      for w, low, top in ((0.26, 0.0, 0.62), (0.19, 0.34, 1.0))]
        x += h * r.uniform(*gap) + (r.uniform(6, 26) if r.random() < 0.16 else 0)
    trees = unary_union(trees)
    sc.addp(trees, 'prop', 0.92, 0.95)
    sc.addp(unary_union(white).intersection(trees), 'snow', 0.9, 0.8)


# ------------------------------------------------------------------ peaks
def _band(a, b, deep, seed):
    """A band of rock from [a] to [b]: its upper edge almost straight, the lower one cut into teeth by the snow in its gullies, up to
    [deep] long."""
    r = random.Random(seed)
    n = max(4, int(math.dist(a, b) / 4.2))
    top, low = [], []
    for i in range(n + 1):
        t = i / n
        x, y = a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t
        full = math.sin(math.pi * min(1, 0.12 + t * 0.88)) ** 0.6
        top.append((x, y + r.uniform(-0.5, 0.5)))
        low.append((x + r.uniform(-0.8, 0.8), y + 0.6 + deep * full * (r.uniform(0.6, 1.0) if i % 2 else r.uniform(0.12, 0.35))))
    return Polygon(top + low[::-1]).buffer(0)


def rock_bands(mountain, summits):
    """The steep rock where no snow holds: bands right under the ridges and across the faces of each peak."""
    bands = []
    for i, (x, y) in enumerate(summits):
        if not SEEN[0] - 40 < x < SEEN[1] + 40:
            continue
        d = HORIZON + 4 - y

        def at(px, py, x=x, y=y, d=d):
            return x + px * d, y + py * d

        for k, (a, b, deep) in enumerate(((at(0.03, 0.13), at(0.42, 0.40), 0.20), (at(-0.44, 0.37), at(-0.06, 0.20), 0.17), (at(-0.52, 0.60), at(0.02, 0.50), 0.15),
                                          (at(0.20, 0.55), at(0.72, 0.70), 0.15), (at(-1.0, 0.72), at(-0.58, 0.66), 0.12))):
            bands.append(_band(a, b, deep * d, 10 * i + k))
    return unary_union(bands).intersection(mountain.buffer(-0.7))


def snow_peaks(sc, tops, summits, faces):
    """High peaks through [tops], white from the summit to the foot: the sides away from the sun ([faces]) in blue shade, with bands
    of dark rock."""
    mountain = Polygon(tops + [(X1, 205), (X0, 205)])
    sc.addp(mountain, 'peak')
    sc.addp(faces, 'back2')
    sc.addp(rock_bands(mountain, summits), 'rock', 0.85, 0.9)


def drifts(sc, rows):
    """Soft hollows in level snow: each (x, y, half width)."""
    sc.addp(unary_union([affinity.scale(Point(x, y).buffer(1, quad_segs=8), w, w * 0.07) for x, y, w in rows]).intersection(
        box(X0, 0, X1, VH - 4)), 'ground2', 0.45, 0.5)
