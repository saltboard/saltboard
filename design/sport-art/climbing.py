# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Climbing on an indoor bouldering wall (docs/ux-art.md §8.5): low enough to climb without a rope, over a thick mat."""
from dataclasses import replace

from shapely import affinity
from shapely.geometry import Polygon, box
from shapely.ops import unary_union

from art import X0, X1
from family_scene import IndoorScene
from halls import check_ink, hall, pair
from land_figures import TALL
from water_figures import person

WALL_TOP, MAT_TOP = 83, 188  # the wall is about 3.5 m high, so that the lamps of the hall hang over it
# The holds: (outline as (x, y) in centimetres); the same few shapes in all colours.
SHAPES = {'jug': [(-13, -4), (-8, -8), (6, -9), (13, -3), (10, 5), (0, 8), (-10, 5)], 'edge': [(-12, -3), (11, -5), (13, 1), (0, 5), (-12, 4)],
          'sloper': [(-15, 5), (-12, -5), (-3, -10), (8, -8), (15, 2), (12, 8), (-8, 9)], 'foot': [(-7, -3), (6, -4), (7, 3), (-5, 4)]}


def hold(x, y, m, shape):
    """The hold [shape] whose middle is at (x, y), on whole tenths so that the shapes are shared."""
    g = Polygon([(px * m / 100, py * m / 100) for px, py in SHAPES[shape]]).buffer(0.5, quad_segs=3)
    return affinity.translate(g, round(x, 1), round(y, 1))


def climber(x, y, h):
    """A climber seen from behind, [y] the row of the lower foot: that leg straight, the other foot high with its knee turned out, one hand reaching for the
    next hold, the other one holding on, the hips close to the wall."""
    def P(right, up):
        return (x + right * h, y - up * h)

    feet = (P(0.20, 0.035), P(-0.27, 0.27))
    hands = (P(0.27, 1.04), P(-0.26, 0.92))
    body = person(h, P(0, 0.505), P(0.035, 0.785), feet, hands, (1, -1), (1, -1), (((-0.018, 0.03), (0.022, 0.03)),) * 2, shoulders=0.1, hips=0.05, look=6)
    body = replace(body, shape=Polygon(body.shape.exterior))  # no gap between the arm and the neck
    assert body.knee_flex[0] <= 25 and body.knee_flex[1] >= 60, 'the legs: %s' % (body.knee_flex,)
    assert body.elbow_flex[0] <= 30, 'the reaching arm is bent by %.0f' % body.elbow_flex[0]
    middle = (body.feet[0][0] + body.feet[1][0]) / 2
    assert abs(body.hip[0] - middle) < 0.12 * h, 'the climber falls off to one side'
    return body


def climbing(k):
    sc = IndoorScene('Climbing: a boulderer on an indoor wall over a thick mat, one hand reaching for the next hold', k)
    hall(sc)
    sc.foreground()
    left = 236
    panels = (('#DCE3E6', '#4A5262'), ('#CFD9DE', '#434B5B'), ('#E6EBED', '#525A6A'))
    for colours in panels:
        check_ink(colours)
    # The free edge of the wall with its thickness, then the panels, which run out of the picture on the right.
    sc.add(Polygon([(left - 7, WALL_TOP + 3), (left, WALL_TOP), (left, MAT_TOP), (left - 7, MAT_TOP)]), *pair(('#9DB0B9', '#2F3746')))
    edges = [(left, left), (296, 306), (366, 352), (440, 446), (X1, X1)]
    for i, ((a, b), (c, d)) in enumerate(zip(edges, edges[1:])):
        sc.add(Polygon([(a, WALL_TOP), (c, WALL_TOP), (d, MAT_TOP), (b, MAT_TOP)]), *pair(panels[i % 3]))
    sc.add(box(left - 7, WALL_TOP - 3, X1, WALL_TOP + 1), *pair(('#5F7885', '#262E3B')))
    x, y, h = 306, 172, 56
    m = h / TALL
    body = climber(x, y, h)
    # The other problems of the wall, then the one that is climbed, in one colour.
    others = {('#E8505B', '#C06876'): [(252, 97, 'jug'), (262, 122, 'edge'), (250, 156, 'sloper'), (286, 95, 'edge'), (358, 107, 'jug'), (372, 142, 'edge'), (348, 170, 'sloper'), (398, 96, 'sloper')],
              ('#4FB39A', '#4E9B8C'): [(268, 109, 'foot'), (274, 172, 'jug'), (348, 93, 'foot'), (380, 116, 'sloper'), (392, 164, 'jug'), (360, 128, 'foot'), (338, 150, 'edge'), (408, 134, 'edge')]}
    for colours, places in others.items():
        g = unary_union([hold(a, b, m, s) for a, b, s in places])
        assert not g.intersects(body.shape), 'a hold of another problem is under the climber'
        sc.add(g, *pair(colours))
    (rx, ry), (lx, ly) = body.hands
    (fx, fy), (gx, gy) = body.feet
    grips = [hold(rx + 1, ry - 1.0, m, 'jug'), hold(lx - 1, ly - 0.6, m, 'jug'), hold(fx, fy + 0.045 * h + 1, m, 'edge'), hold(gx, gy + 0.045 * h + 1, m, 'sloper')]
    route = grips + [hold(314, 92, m, 'sloper'), hold(330, 184, m, 'foot')]
    sc.gear(unary_union(grips), 'accent')
    sc.piece(unary_union(route[4:]), 'accent')
    # The mat, whose front falls to the floor.
    sc.add(box(X0, MAT_TOP, X1, 200), *pair(('#4C8FD6', '#1E467C')))
    sc.add(box(X0, 200, X1, 211), *pair(('#2F6DB0', '#17365F')))
    sc.add(unary_union([box(a, MAT_TOP, a + 0.8, 211) for a in range(-400, 1020, 74)]), *pair(('#2A5F9C', '#142E52')))
    sc.figure(body.shape)
    sc.gear(unary_union(body.shoes).buffer(0.1), 'accent3')
    bag = affinity.translate(Polygon([(-0.045 * h, -0.03 * h), (0.045 * h, -0.03 * h), (0.04 * h, 0.06 * h), (-0.04 * h, 0.06 * h)]).buffer(0.012 * h), body.hip[0], body.hip[1] - 0.05 * h)
    sc.gear(bag, 'accent2')
    sc.addp(box(bag.bounds[0], bag.bounds[1], bag.bounds[2], bag.bounds[1] + 1.2).intersection(bag), 'deck')
    assert MAT_TOP - body.shape.bounds[3] > 0.2 * m, 'the climber stands on the mat'
    return sc


CLIMBING = {'climbing': climbing}
