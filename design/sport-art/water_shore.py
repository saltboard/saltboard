# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The far shores of the waters (docs/ux-art.md 7.1): a water sport away from the coast is on a lake or a river, so the land closes
the horizon; on a coast in winter snowy islands stand in the open sea. One shore per setting stands in every water scene, right
behind the water; it is low, or open sea, where the sun sets, so that the sun stays whole."""
import copy
import math
import random

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

import settings
import water
from art import HORIZON, X0, X1
from out import path_d
from snow import rock_bands, snowy_side

# The settings whose water is a lake with a far shore, and those whose water has any land in the distance; the coast and the tropical
# default are an open sea.
LAKES = ['countryside', 'winter', 'mountains', 'desert']
SHORES = LAKES + ['winter_coast']

# The scenes of the sports that need other water inland than at sea.
INLAND = {'surf': water.surf_inland}

# The shore is painted after the sky, the sun and the far water: the first three layers of `art.add_sky_sea`.
SHORE_AT = 3

SUN_GAPS = ((205, 268), (400, 480))  # where the far land is low, left and right of the rider: places for the sun


def rise(x, low=0.0):
    """How high the land may be at x: from [low] in the gaps of the sun to 1 away from them."""
    t = min(1.0, min(max(a - x, x - b, 0) for a, b in SUN_GAPS) / 60)
    return low + (1 - low) * t * t * (3 - 2 * t)


def land(height, step=6):
    """The land above the waterline: [height] in units at x."""
    return Polygon([(X0, HORIZON + 1)] + [(x, HORIZON - height(x)) for x in range(X0, X1 + 1, step)] + [(X1, HORIZON + 1)])


def hills(sc, key, base, amp, lam, phase, low):
    g = land(lambda x: base + amp * (0.5 + 0.5 * math.sin(2 * math.pi * x / lam + phase)) * rise(x, low))
    sc.addp(g, key)
    return g


SPRUCE = ((0.24, 0.0, 0.55), (0.18, 0.3, 0.8), (0.12, 0.55, 1.0))  # half width, foot and top of each tier


def spruce(x, y, h):
    return unary_union([Polygon([(x - w * h, y - b * h), (x, y - t * h), (x + w * h, y - b * h)]) for w, b, t in SPRUCE])


def leafy(x, y, h):
    return unary_union([Point(x - 0.3 * h, y - 0.38 * h).buffer(0.36 * h, quad_segs=3),
                        Point(x + 0.3 * h, y - 0.36 * h).buffer(0.36 * h, quad_segs=3),
                        Point(x, y - 0.64 * h).buffer(0.38 * h, quad_segs=3)])


def tree_line(sc, tree, seed, size, gap, key='prop'):
    """A row of trees on the shore, in groups, small in the gaps of the sun. Returns them."""
    r = random.Random(seed)
    trees, white, x = [], [], settings.SEEN[0]
    while x < settings.SEEN[1]:
        h = r.uniform(*size) * (0.45 + 0.55 * rise(x))
        trees.append(tree(x, HORIZON + 0.6, h))
        white += snowy_side(x, HORIZON + 0.6, h, SPRUCE)
        x += h * r.uniform(*gap) + (r.uniform(8, 26) if r.random() < 0.13 else 0)
    g = unary_union(trees)
    sc.addp(g, key)
    if sc.setting == 'winter':
        sc.addp(unary_union(white).intersection(g), 'snow', 0.95, 0.85)
    return g


def mirror(sc, g, key, depth, a=0.3):
    """The land in the flat water under it."""
    sc.addp(affinity.scale(g, 1, -depth, origin=(0, HORIZON + 1)).intersection(box(X0, HORIZON + 1, X1, HORIZON + 16)),
            key, a, a)


def shore(setting):
    """The far shore of [setting] as a scene of its own that holds nothing else."""
    sc = settings.LocalScene('The far shore of the water in %s' % settings.LABEL[setting], 'winter' if setting == 'winter_coast' else setting)
    if setting == 'countryside':
        hills(sc, 'back1', 5, 22, 300, 0.4, 0.0)
        near = hills(sc, 'back2', 3, 12, 210, 2.0, 0.0)
        trees = tree_line(sc, leafy, 5, (7, 12), (0.9, 1.5))
        mirror(sc, near.union(trees), 'prop', 0.5)
        sc.addp(box(X0, HORIZON - 0.4, X1, HORIZON + 1.4), 'prop2')
    elif setting == 'winter':
        hills(sc, 'back2', 5, 28, 260, 0.2, 0.0)
        near = hills(sc, 'back1', 4, 14, 200, 2.4, 0.0)
        trees = tree_line(sc, spruce, 9, (9, 16), (0.5, 1.2))
        mirror(sc, near.union(trees), 'back2', 0.5, 0.45)
        # The snow lies down to the water, above a thin line of ice.
        sc.addp(land(lambda x: 2.4 + 0.8 * math.sin(x / 17)), 'snow')
        sc.addp(box(X0, HORIZON + 0.4, X1, HORIZON + 1.6), 'back2')
    elif setting == 'mountains':
        ridge = [(X0, 40), (-330, 62), (-250, 30), (-170, 66), (-90, 34), (0, 58), (60, 36), (112, 66), (140, 40), (166, 30),
                 (200, 3), (272, 3), (334, 58), (396, 3), (486, 3), (530, 34), (566, 52), (620, 30), (700, 64), (790, 32),
                 (870, 58), (950, 34), (X1, 50)]
        rock = Polygon([(X0, HORIZON + 1)] + [(x, HORIZON - h) for x, h in ridge] + [(X1, HORIZON + 1)])
        sc.addp(rock, 'back1')
        tops = [p for a, p, b in zip(ridge, ridge[1:], ridge[2:]) if p[1] > a[1] and p[1] > b[1] and p[1] > 40]
        sc.addp(unary_union([Polygon([(x, HORIZON - h), (x + 58, HORIZON + 1), (x + 10, HORIZON + 1), (x - 4, HORIZON - h * 0.45)])
                             for x, h in tops]).intersection(rock), 'back2')
        sc.addp(settings.snowcaps([(x, HORIZON - h) for x, h in tops for _ in (0, 1)], 15).intersection(rock), 'snow', 0.95, 0.9)
        near = hills(sc, 'ground2', 3, 9, 240, 1.0, 0.0)
        trees = tree_line(sc, spruce, 4, (9, 16), (0.4, 0.85))
        mirror(sc, near.union(trees), 'prop', 0.5)
        sc.addp(box(X0, HORIZON - 0.4, X1, HORIZON + 1.4), 'prop2')
    elif setting == 'winter_coast':
        islands(sc)
        return sc
    else:
        far = hills(sc, 'back1', 5, 20, 280, 0.9, 0.0)
        # The lee sides of the bare hills are in shade.
        sc.addp(affinity.translate(far, 26, 5).intersection(far), 'ground2', 0.55, 0.5)
        near = hills(sc, 'back2', 3, 9, 190, 2.9, 0.0)
        mirror(sc, near, 'back2', 0.6)
        sc.addp(box(X0, HORIZON - 0.8, X1, HORIZON + 1.2), 'ground2')
    check_shore(sc)
    return sc


ISLANDS = [(X0, 14), (-330, 34), (-250, 16), (-170, 30), (-90, -8), (-20, -8), (30, 14), (88, 31), (128, 20), (160, 14), (192, -8), (280, -8), (304, 12),
           (328, 25), (350, 33), (374, 20), (390, 9), (404, -8), (486, -8), (530, 18), (572, 34), (620, 17), (680, 30), (760, -8), (860, 24), (X1, 18)]


def islands(sc):
    """Low rounded islands in the open sea, white with bands of dark rock and a few spruces, bare rock where they meet the water; the
    gaps between them are open to the horizon."""
    crest = [(x, HORIZON - h) for x, h in ISLANDS]
    rock = Polygon([(X0, HORIZON + 40)] + water.curve(crest, 5) + [(X1, HORIZON + 40)]).buffer(0).intersection(box(X0, 0, X1, HORIZON + 1))
    summits = [b for a, b, c in zip(crest, crest[1:], crest[2:]) if b[1] < a[1] and b[1] < c[1]]
    sc.addp(rock, 'peak')
    sc.addp(unary_union([Polygon([(x + 2, y - 2), (x + 0.02 * d, y + 0.3 * d), (x + 0.3 * d, y + 0.55 * d), (x + 0.18 * d, HORIZON + 1), (x + 3 * d, HORIZON + 1),
                                  (x + 3 * d, y - 2)]) for x, y in summits for d in (HORIZON - y,)]).intersection(rock), 'back2')
    sc.addp(rock_bands(rock, summits), 'rock', 0.85, 0.9)
    trees = [(x, HORIZON - 1.4 - up, h) for x, up, h in ((58, 6, 12), (67, 5, 15), (100, 7, 13), (170, 1, 10), (312, 3, 11), (319, 4, 15), (329, 3, 9),
                                                                           (372, 3, 14), (380, 1, 10), (548, 5, 14), (558, 5, 11), (600, 4, 13))]
    g = unary_union([spruce(*tree) for tree in trees])
    sc.addp(g, 'prop')
    sc.addp(unary_union([side for tree in trees for side in snowy_side(*tree, SPRUCE)]).intersection(g), 'snow', 0.95, 0.85)
    sc.addp(rock.intersection(land(lambda x: 1.8 + 1.1 * math.sin(x / 5) * math.sin(x / 13))), 'rock')
    mirror(sc, rock, 'peak', 0.5, 0.35)


def check_shore(sc):
    """Fails generation when open sea shows between the land and the sky."""
    horizon = unary_union([g for g, p in sc.layers if p['light'][2] == 1.0]).intersection(
        box(X0 + 1, HORIZON - 2, X1 - 1, HORIZON + 0.4))
    assert horizon.area > 0.999 * (X1 - X0 - 2) * 2.4, '%s: the horizon is open' % sc.name


def with_shore(motif, setting, paints):
    """The scene of [motif] on the water of [setting], which has land in the distance. [paints] maps a layer of the sport's scene to
    its paints in the water palette."""
    base = (INLAND.get(motif) if setting in LAKES else None) or water.WATER_SCENES[motif]
    base = base()
    sc = copy.copy(base)
    layers = [(g, paints.get(i, p)) for i, (g, p) in enumerate(base.layers)]
    assert [p['kind'] for p in base.parts][:1] == ['Sun'] and base.parts[0]['layers'] == [1, 3], base.name
    far = [(g, p) for g, p in shore(setting).layers if path_d(g)]
    sc.layers = layers[:SHORE_AT] + far + layers[SHORE_AT:]
    sc.parts = [dict(p, layers=[i if i < SHORE_AT else i + len(far) for i in p['layers']]) for p in base.parts]
    return sc
