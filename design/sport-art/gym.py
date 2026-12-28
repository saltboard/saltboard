# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The scenes of the gym (docs/ux-art.md §8.5): rowing machine, cardio, strength, treadmill and indoor bike. One room, and in each its
own machine, mat or rack, so that they are told apart in a small picture."""
from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import X0, X1, check_feet
from bikes import add_bike, bike_shadow, trainer_bike
from family_scene import IndoorScene
from figures import ground_shadow, stroke_line, treadmill
from gym_figures import dumbbell, kettlebell, lifter, rope_jumper, rower
from halls import gym, pair
from land import add_shoes
from land_figures import TALL, runner

M = 44 / TALL  # units per metre for a runner or rider of 44 units
FLOOR = box(X0, 156, X1, 212)  # where feet may stand in the gym


def rack(sc, x, gy, m):
    """A rack with three shelves of dumbbells against the wall."""
    with sc.part('Prop', min_scale=0.8):
        w = 0.62 * m
        sc.add(unary_union([box(x - w - 1, gy - 1.02 * m, x - w + 1, gy), box(x + w - 1, gy - 1.02 * m, x + w + 1, gy)] +
                           [box(x - w, gy - up * m, x + w, gy - (up - 0.05) * m) for up in (0.24, 0.58, 0.92)]), *pair(('#0B3550', '#17222E')))
        for i, up in enumerate((0.24, 0.58, 0.92)):
            row = unary_union([dumbbell(x + (j - 1) * 0.39 * m, gy - up * m, m * (1.12 - 0.1 * i)) for j in range(3)])
            sc.addp(row, ('accent', 'accent2', 'accent3')[i])


def rowing(k):
    sc = IndoorScene('Indoor rowing: a rower at the end of the drive on an ergometer', k)
    gym(sc)
    sc.foreground()
    gy, h = 198, 68
    body, g = rower(278, gy, h)
    sc.shadow(ground_shadow(296, gy + 0.6, 55, 2.0))
    sc.gear(g['frame'], 'ink')
    sc.gear(g['wheel'], 'accent')
    sc.addp(g['vent'], 'deck', 0.9)
    sc.gear(g['housing'], 'ink')
    sc.gear(g['rail'], 'deck')
    sc.gear(g['seat'], 'ink')
    sc.gear(g['rest'], 'ink')
    sc.gear(g['screen'], 'ink')
    sc.gear(g['chain'], 'accent3')
    sc.figure(body.shape)
    sc.gear(unary_union(body.shoes).buffer(0.1), 'accent2')
    sc.gear(g['handle'], 'accent3')
    return sc


def cardio(k):
    sc = IndoorScene('Cardio: a rope jumper on a mat with one knee high, a box and a kettlebell beside', k)
    gym(sc)
    sc.foreground()
    gy, h = 193, 56
    m = h / TALL
    mat = Polygon([(258, 199), (346, 199), (336, 186), (268, 186)])
    sc.add(mat, *pair(('#E8505B', '#8E3B4C')))
    sc.add(Polygon([(258, 199), (346, 199), (346, 200.6), (258, 200.6)]), *pair(('#B93A47', '#6B2C3A')))
    with sc.part('Prop', min_scale=0.8):
        x, y = 384, 186
        sc.add(box(x - 0.38 * m, y - 0.6 * m, x + 0.38 * m, y), *pair(('#DDA66A', '#9A7350')))
        sc.add(Polygon([(x - 0.38 * m, y - 0.6 * m), (x - 0.26 * m, y - 0.72 * m), (x + 0.5 * m, y - 0.72 * m), (x + 0.38 * m, y - 0.6 * m)]),
               *pair(('#F0C48E', '#B58C64')))
        sc.add(Polygon([(x + 0.38 * m, y - 0.6 * m), (x + 0.5 * m, y - 0.72 * m), (x + 0.5 * m, y - 0.12 * m), (x + 0.38 * m, y)]),
               *pair(('#B9824C', '#7A5A3E')))
        sc.addp(affinity.scale(Point(x, y - 0.36 * m).buffer(0.1 * m, quad_segs=6), 1, 0.45), 'rail')
    with sc.part('Prop', min_scale=0.8):
        sc.addp(kettlebell(224, 191, m * 1.15), 'ink')
    f, (front, back), handles = rope_jumper(302, gy, h)
    check_feet(sc, mat, f.body.shoes[1:])
    sc.shadow(ground_shadow(302, gy + 0.5, 15, 1.7))
    sc.gear(back, 'accent')
    sc.figure(f.body.shape)
    add_shoes(sc, f, 'accent2')
    sc.gear(front, 'accent')
    sc.gear(handles, 'accent2')
    return sc


def strength(k):
    sc = IndoorScene('Strength: a deadlift at lockout on a platform, the bar over the middle of the feet', k)
    gym(sc)
    sc.foreground()
    gy, h = 194, 60
    platform = Polygon([(212, 203), (388, 203), (372, 180), (228, 180)])
    sc.add(platform, *pair(('#2F4C5E', '#1B2B38')))
    sc.add(Polygon([(263, 203), (337, 203), (331, 180), (269, 180)]), *pair(('#E9C795', '#7A5F47')))
    rack(sc, 396, 170, 50 / TALL)
    body, g = lifter(300, gy, h)
    check_feet(sc, platform, body.shoes)
    sc.shadow(ground_shadow(300, gy + 0.6, 40, 2.0))
    sc.figure(body.shape)
    sc.gear(unary_union(body.shoes).buffer(0.1), 'accent')
    sc.gear(g['belt'], 'accent')
    sc.gear(g['bar'], 'hull_shade')
    # What lies nearer to the viewer covers the rest: on the left the inner plates, on the right the outer ones.
    sc.gear(g['sleeves'], 'hull_shade')
    colours = ('accent3', 'accent2', 'stripe')
    left = [i for i in (2, 1, 0)]
    for s, order in ((-1, left), (1, left[::-1])):
        for i in order:
            sc.gear(g['plates'][i + (3 if s > 0 else 0)][1], colours[i])
            sc.addp(unary_union([q for j, t, q in g['rims'] + g['hubs'] if (j, t) == (i, s)]), 'rail', 0.35, 0.45)
    return sc


def treadmill_run(k):
    sc = IndoorScene('Treadmill: a runner mid-stride on the belt, facing the console', k)
    gym(sc)
    sc.foreground()
    gy = 196
    frame, belt = treadmill(309, gy, M)
    sc.shadow(ground_shadow(311, gy + 0.2, 31, 1.4))
    sc.gear(frame, 'ink')
    sc.gear(belt, 'rail', 0.95, 1.0)
    f = runner(300, gy - 0.2 * M, 44)
    post = frame.intersection(box(0, 0, 600, gy - 0.3 * M)).bounds[0]
    knee = f.body.shoes[0].bounds[2]
    assert post > max(f.body.hands[0][0], knee) + 0.1 * M, 'the runner hits the console'
    sc.figure(f.body.shape)
    add_shoes(sc, f)
    return sc


def indoor_bike(k):
    sc = IndoorScene('Indoor cycling: a road bike on a smart trainer before a screen with a virtual road', k)
    gym(sc)
    sc.foreground()
    gy = 196
    sc.shadow(bike_shadow(270, gy, 15))
    add_bike(sc, trainer_bike(270, gy, 15))
    with sc.part('Prop', min_scale=0.8):
        x, w, top, low = 376, 27, 140, 171
        sc.addp(unary_union([stroke_line([(x, low), (x, 192)], 2.4), stroke_line([(x - 13, 192.6), (x + 13, 192.6)], 2.0)]), 'ink')
        sc.addp(box(x - w - 1.6, top - 1.6, x + w + 1.6, low + 1.6).buffer(0.8), 'rail')
        picture = box(x - w, top, x + w, low)
        sc.add(picture, *pair(('#BFE6F2', '#4C86A6')))
        sc.addp(Point(x + 13, 152).buffer(4.6, quad_segs=10), 'accent2')
        sc.add(unary_union([affinity.scale(Point(x + dx, 163).buffer(1, quad_segs=12), rx, ry) for dx, rx, ry in ((-15, 21, 10), (14, 22, 6))])
               .union(box(x - w, 161, x + w, low)).intersection(picture), *pair(('#3FB08F', '#2C7D68')))
        sc.add(Polygon([(x - 13, low), (x + 7, low), (x + 1.4, 161.4), (x + 0.2, 161.4)]), *pair(('#F4F7F7', '#C6D4DC')))
    return sc


GYM_SCENES = {'rowing': rowing, 'cardio': cardio, 'strength': strength, 'treadmill': treadmill_run, 'indoor_bike': indoor_bike}
