# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Yoga and pilates on a mat in the gym (docs/ux-art.md §8.5): two poses that nobody takes for each other. The checks hold what a
teacher would correct, and generation fails without it. Lengths are shares of the height of the person."""
import math

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import check_feet, disc
from family_scene import IndoorScene
from figures import ground_shadow
from halls import check_ink, gym, pair
from water_figures import person

LONG = 1.02  # a mat of 1.83 m beside a person of 1.80 m


def warrior(x, gy, h):
    """The second warrior pose to the right, the chest to the viewer: the front knee over the ankle, the back leg straight with its foot
    turned out, the trunk upright over the hips, both arms level in one line."""
    def P(ahead, up):
        return (x + ahead * h, gy - up * h)

    hip, neck, sole = P(0, 0.335), P(0, 0.62), 0.05
    body = person(h, hip, neck, (P(0.292, sole), P(-0.4468, sole)), (P(0.4335, 0.588), P(-0.4335, 0.588)), (-1, -1), (-1, 1),
                  (((-0.036, 0.03), (0.095, 0.032)), ((-0.022, 0.032), (0.022, 0.034))), shoulders=0.1, hips=0.05, look=2)
    assert 65 <= body.knee_flex[0] <= 90 and body.knee_flex[1] <= 10, 'no warrior: the knees are bent by %.0f and %.0f' % body.knee_flex
    assert max(body.elbow_flex) <= 15 and abs(body.hands[0][1] - body.hands[1][1]) < 0.01 * h, 'the arms are not in one line'
    return body


def teaser(x, gy, h):
    """The teaser: balanced behind the seat bones, the straight trunk and the straight legs make a V, the toes are pointed and the arms
    reach along the legs."""
    legs, trunk, arms = [math.radians(a) for a in (46, 128, 34)]

    def to(p, a, d):
        return (p[0] + math.cos(a) * d * h, p[1] - math.sin(a) * d * h)

    hip = (x, gy - 0.064 * h)
    neck = to(hip, trunk, 0.285)
    shoulder = to(neck, trunk, -0.035)
    foot, hand = to(hip, legs, 0.487), to(shoulder, arms, 0.332)
    toes = ((0.0, 0.0), (math.cos(legs - 0.15) * 0.085, -math.sin(legs - 0.15) * 0.085))
    body = person(h, hip, neck, (foot, to(foot, legs - math.pi / 2, 0.012)), (hand, to(hand, arms + math.pi / 2, 0.012)), (-1, -1), (1, 1),
                  (toes, toes), shoulders=0.0, hips=0.0, look=16, build=0.95, skull=0.94)
    assert max(body.knee_flex) <= 14 and max(body.elbow_flex) <= 20, 'the legs or the arms are bent'
    assert body.shape.bounds[3] <= gy + 0.02 * h, 'the person is in the floor'
    return body


def mat(sc, x, gy, h, colours):
    """A mat seen from its long side and a little from above, the person at row [gy] in its middle. Returns it."""
    check_ink(colours)
    half = LONG * h / 2
    g = Polygon([(x - half - 4, gy + 5.4), (x + half + 4, gy + 5.4), (x + half - 4, gy - 6), (x - half + 4, gy - 6)])
    sc.add(g, *pair(colours))
    sc.add(box(x - half - 4, gy + 5, x + half + 4, gy + 6.4), *pair(('#0F5A54', '#143B3E')))
    return g


def yoga(k):
    sc = IndoorScene('Yoga: the second warrior pose on a mat, the front knee over the ankle, the arms in one line', k)
    gym(sc)
    sc.foreground()
    x, gy, h = 304, 195, 60
    ground = mat(sc, x - 0.04 * h, gy + 1.5, h, ('#4FB39A', '#1F5F5C'))
    with sc.part('Prop', min_scale=0.8):  # a rolled mat and two cork blocks
        sc.add(unary_union([box(392, 181, 408, 187), box(393, 175, 407, 181)]), *pair(('#DDA66A', '#9A7350')))
        sc.add(box(392, 180.6, 408, 181.4), *pair(('#B9824C', '#6F5138')))
    body = warrior(x, gy, h)
    check_feet(sc, ground, body.shoes)
    sc.shadow(ground_shadow(x - 0.04 * h, gy + 0.6, 0.46 * h, 1.9))
    sc.figure(body.shape)
    return sc


def pilates(k):
    sc = IndoorScene('Pilates: the teaser on a mat, trunk and legs in a V, the arms along the legs', k)
    gym(sc)
    sc.foreground()
    x, gy, h = 288, 194, 78
    mat(sc, x + 0.02 * h, gy, h, ('#C9A3DE', '#55447E'))
    with sc.part('Prop', min_scale=0.8), sc.exactly():  # an exercise ball
        sc.addp(ground_shadow(402, 186.2, 10, 1.7), 'shadow', 0.22, 0.4)
        sc.add(disc(402, 174.4, 11.6), *pair(('#7F9CCB', '#4B6192')))
        sc.add(affinity.rotate(affinity.scale(Point(397.6, 168.4).buffer(1, quad_segs=4), 3.5, 1.8), -40), *pair(('#B4C7E6', '#7288B6')))
    body = teaser(x, gy, h)
    sc.shadow(ground_shadow(x + 0.01 * h, gy + 0.6, 0.2 * h, 1.9))
    sc.figure(body.shape)
    return sc


MAT_SCENES = {'yoga': yoga, 'pilates': pilates}
