# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Basketball, football and golf (docs/ux-art.md §8.6). Like the courts of the racket sports they are laid out in metres and seen through a
`view.View`. A place is (metres to where the player faces, to the player's right, up)."""
import math

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

import settings
from art import VH, X0, X1, disc, lin, solid, stroke
from court_figures import ahead
from courts import EDGE, LOWEST, ball, court_env, floor, lay, surround
from family_scene import FamScene
from figures import ground_shadow, stroke_line, taper
from halls import check_ink, fade, pair
from lamps import floodlight
from land import add_shoes, beside_both, stand, warm
from land_figures import TALL, posed
from settings import fill_below, line
from view import View
from water_gear import curve, ribbon

# The grass by palette, a dull one in the bare winter: its two shades from far to near, what is mown short and the putting green, each by day and at night.
GRASS = dict(long=(('#82C486', '#69AF72'), ('#23453A', '#1A362F')), short=('#9FD99A', '#2A5041'), green=('#C3EDB0', '#386B53'))
DULL = dict(long=(('#A5B585', '#92A476'), ('#313F3A', '#26332F')), short=('#BAC795', '#3B4A42'), green=('#CFDCA6', '#4C5F53'))


def clear_ground(name, k):
    """A sport on grass, which nobody plays in lying snow: in winter the ground is bare."""
    return FamScene(name, k, 'bare' if k == 'winter' else None)


def meadow(sc, top):
    """Grass from the line [top] down to the viewer. Returns its colours."""
    colours = DULL if sc.setting == 'bare' else GRASS
    for row in zip(*colours['long']):
        check_ink(row)
    check_ink(colours['short'])
    sc.add(fill_below(top), *fade(colours['long'], EDGE, VH))
    return colours


def fading(sc, g, colours):
    """What lies on the ground, [g] in its colours by day and at night. It fades away before the bottom of the scene, below which the image goes on."""
    sc.add(g.intersection(box(X0, EDGE, X1, LOWEST)), *[lin(0, 196, 0, LOWEST - 1, (0, c, 1), (1, c, 0)) for c in colours])


def on_grass(sc, f):
    """The figure [f] with its shadow, the long blue one of the winter too."""
    x0, _, x1, _ = unary_union(f.body.shoes).bounds
    spot = ground_shadow((x0 + x1) / 2, f.ground + 0.01 * f.h, (x1 - x0) / 2 + 0.04 * f.h, 0.032 * f.h)
    stand(sc, spot, (f.body.hip[0], f.ground), f.body.shape)
    sc.figure(f.body.shape)


def masts(sc, *places):
    """The floodlights at night, each (x, the side it looks to). Its light lies on the ground only where the image has room for the mast. In winter
    a game in the hall has the lamps of the hall."""
    if sc.setting != 'winter':
        for x, to in places:
            floodlight(sc, x, EDGE + 2, 80, to, spill=0.16)


def around(u, s, r, start, end, n=20):
    """A part of a circle on the ground around (u, s), as places."""
    return [(u + r * math.cos(math.radians(a)), s + r * math.sin(math.radians(a))) for a in [start + (end - start) * i / n for i in range(n + 1)]]


def chain(v, places, width=0.06):
    return unary_union([v.line(a, b, width) for a, b in zip(places, places[1:])])


# ------------------------------------------------------------------ basketball
RING, RING_R, BOARD_W, BOARD_H = 3.05, 0.225, 1.80, 1.05  # the height of the ring, its radius and the backboard


def shooter(x, ground, h):
    """The top of a jump shot, just before the release: off the floor, the ball over the forehead, the guide hand (the first one) at its side and
    the shooting hand under it, both elbows bent and one before the other."""
    return posed(x, ground, h, 3, ((17, 26, 44), (-13, 34, 54)), ((130, 52), (122, 70)), look=-14, shoulders=0.05, hips=0.028, waist=0.056)


def basketball(k):
    sc = FamScene('Basketball: a jump shot from the free-throw line, the ball over the forehead before the release, a ring with a net', k)
    court_env(sc, 330, trees=40)
    sc.foreground()
    x, gy, h = 244, 194, 45
    m = h / TALL
    v = View(x, gy, m, 11, 30)
    # The ring is 4.225 m from the free-throw line, the baseline 1.575 m behind it, the lane 4.9 m wide, the three-point line 6.75 m from the ring, the court 15 m wide.
    line_u = 0.35
    ring, base = line_u + 4.225, line_u + 5.80
    court = box(X0, EDGE, X1, LOWEST)
    surround(sc, (('#8AA6C6', '#7E9CBE'), ('#2B3C58', '#26364F')))
    out = ('#8FB7A8', '#29463F')
    floor(sc, v.area((base, -30), (base, 7.5), (base + 30, 7.5), (base + 30, -30)).union(v.area((base, -30), (base + 30, -30), (base + 30, -7.5), (-30, -7.5), (-30, -30))).intersection(court), out)
    floor(sc, v.area((base, -2.45), (base, 2.45), (line_u, 2.45), (line_u, -2.45)), ('#E08A5A', '#6A3D35'))
    side, turn = 6.6, math.degrees(math.asin(6.6 / 6.75))  # near the baseline the three-point line runs straight, 0.9 m inside the sideline
    three = [(base, -side)] + around(ring, 0, 6.75, 180 + turn, 180 - turn, 26) + [(base, side)]
    fading(sc, unary_union([
        v.line((base, -7.5), (base, 7.5)), v.line((base, -7.5), (-7.0, -7.5)), v.line((line_u, -2.45), (line_u, 2.45)), v.line((base, -2.45), (line_u, -2.45)), v.line((base, 2.45), (line_u, 2.45)),
        chain(v, around(line_u, 0, 1.8, 90, 270)), chain(v, three),
        chain(v, around(ring, 0, 1.25, 90, 270))]), ('#FFFFFF', '#C9D4DC'))
    masts(sc, (206, 1), (416, -1))    # The stand behind the baseline, its arm, the board and the ring.
    foot, board = base + 0.9, ring + 0.375
    post = unary_union([v.line((foot, 0), (foot, 0, 2.6), 0.16, 1.4), v.line((foot, 0, 2.55), (board, 0, 3.35), 0.11, 1.1), v.line((foot, 0, 2.0), (board, 0, 3.05), 0.08, 0.9)])
    sc.addp(post, 'ink')
    sc.gear(v.line((foot, 0, 0.0), (foot, 0, 1.6), 0.34, 3.0), 'accent3')

    def on_board(s0, s1, z0, z1):
        return v.area((board, s0, z0), (board, s1, z0), (board, s1, z1), (board, s0, z1))

    half = BOARD_W / 2
    sc.gear(on_board(-half, half, 2.90, 2.90 + BOARD_H), 'deck')
    target = on_board(-0.295, 0.295, 3.05, 3.50)
    sc.addp(target.difference(on_board(-0.235, 0.235, 3.11, 3.44)), 'accent3')
    hoop = [v.at(u, s, RING) for u, s in around(ring, 0, RING_R, 0, 360, 16)]
    low = [v.at(u, s, RING - 0.42) for u, s in around(ring, 0, RING_R * 0.55, 0, 360, 16)]
    net = unary_union([Polygon(hoop), Polygon(low)]).convex_hull
    threads = [stroke([hoop[i], low[(i + d) % 16]], 0.6) for i in range(0, 16, 2) for d in (2, -2)]
    sc.addp(net, 'deck', 0.35, 0.18)
    sc.addp(unary_union(threads).intersection(net), 'deck', 0.95, 0.8)
    rim = unary_union([stroke([a, b], 1.3) for a, b in zip(hoop, hoop[1:])] + [stroke([v.at(ring + RING_R, 0, RING), v.at(board, 0, RING)], 1.3)])
    sc.gear(rim, 'accent')
    sc.mark(post, net, group='basket')

    up = 0.30
    f = shooter(x, gy - up * m, h)
    sc.shadow(ground_shadow(x, gy, 0.22 * h, 0.028 * h))
    sc.figure(f.body.shape)
    add_shoes(sc, f, 'accent2')
    # The ball lies on the fingers: 0.24 m across, with its dark seams.
    r = round(0.12 * m * 1.15, 1)
    guide, hand = f.body.hands
    bx, by = [round(p) for p in ahead(hand, 147, 0.02 * h + r)]
    with sc.exactly():
        sc.gear(disc(bx, by, r), 'accent')
    circle = Point(bx, by).buffer(r)
    seams = [stroke([(bx - r, by - 0.4 * r), (bx + r, by + 0.4 * r)], 0.5), stroke([(bx - 0.4 * r, by + r), (bx + 0.4 * r, by - r)], 0.5)]
    sc.addp(unary_union(seams).intersection(circle), 'rail', 0.8)
    assert by + r < f.body.head[1] - 0.074 * h + r, 'the ball is not over the forehead'
    assert all(40 <= e <= 80 for e in f.body.elbow_flex), 'the elbows are bent by %.0f and %.0f' % f.body.elbow_flex
    assert math.dist(guide, (bx, by)) <= r + 0.045 * h, 'the guide hand is off the ball'
    top = v.at(ring, 0, RING)[1]
    assert top < f.body.head[1], 'the ring is lower than the head'
    return sc


# ------------------------------------------------------------------ football
GOAL_W, GOAL_H = 7.32, 2.44


def striker(x, ground, h):
    """The backswing of a shot: the standing foot flat beside the ball with a soft knee, the kicking leg far back with a bent knee, the
    trunk over the ball, the arm of the standing side out and back for balance."""
    f = posed(x, ground, h, 12, ((13, 26, 0), (-38, 84, 62)), ((48, 44), (-82, 22)), look=14, shoulders=0.035, hips=0.02, waist=0.052)
    assert abs(f.lift(0)) < 0.002 and f.lift(1) > 0.2, 'the kicking leg does not swing back'
    return f


def football(k):
    sc = clear_ground('Football: a player about to strike the ball, the goal with its net from the side', k)
    court_env(sc, 330, trees=40)
    sc.foreground()
    x, gy, h = 246, 194, 48
    m = h / TALL
    v = View(x, gy, m, 14, 30)
    grass = meadow(sc, [(X0, EDGE), (X1, EDGE)])
    # The stripes of the mower and the lines. The ball lies 9 m from the goal line, in the penalty area of 16.5 m, before the goal area
    # of 5.5 m, and to the right of the goal, which is so seen from its side.
    goal_u, mid = 9.0, -5.0
    pitch = box(X0, EDGE + 1, X1, LOWEST)

    def nearest(u):
        """How far to the right a stripe can be drawn before it is beside the camera."""
        return (v.far + u * v.s - 2.0) / v.c

    stripes = unary_union([v.area((u, -40), (u, nearest(u)), (u + 2.75, nearest(u + 2.75)), (u + 2.75, -40)) for u in [goal_u + 2.75 * i for i in (3, 1, -1, -3, -5)]])
    fading(sc, stripes, grass['short'])
    lay(sc, ('#FFFFFF', '#C6D8CC'), *[g.intersection(pitch) for g in (
        v.line((goal_u, -40), (goal_u, 13), 0.12), v.line((goal_u - 5.5, mid - 9.16), (goal_u - 5.5, mid + 9.16), 0.12),
        Point(v.at(goal_u - 5.5, mid + 9.16)).buffer(0.9), v.line((goal_u, mid - 9.16), (goal_u - 5.5, mid - 9.16), 0.12), v.line((goal_u, mid + 9.16), (goal_u - 5.5, mid + 9.16), 0.12))])
    masts(sc, (206, 1), (424, -1))
    ends, back = (mid - GOAL_W / 2, mid + GOAL_W / 2), goal_u + 1.6
    sides = [Polygon([v.at(goal_u, s), v.at(goal_u, s, GOAL_H), v.at(goal_u + 0.7, s, GOAL_H), v.at(back, s)]) for s in ends]
    rear = v.area((back, ends[0], 0), (back, ends[1], 0), (goal_u + 0.7, ends[1], GOAL_H), (goal_u + 0.7, ends[0], GOAL_H))
    roof = v.area((goal_u, ends[0], GOAL_H), (goal_u, ends[1], GOAL_H), (goal_u + 0.7, ends[1], GOAL_H), (goal_u + 0.7, ends[0], GOAL_H))
    mesh = unary_union(sides + [rear, roof])
    sc.addp(mesh, 'deck', 0.26, 0.12)
    n = 12
    threads = [stroke([v.at(back, s), v.at(goal_u + 0.7, s, GOAL_H), v.at(goal_u, s, GOAL_H)], 0.4) for s in [ends[0] + GOAL_W * i / n for i in range(n + 1)]]
    threads += [stroke([v.at(back - 0.9 * t, ends[0], GOAL_H * t), v.at(back - 0.9 * t, ends[1], GOAL_H * t)], 0.4) for t in (0.2, 0.4, 0.6, 0.8)]
    threads += [stroke([v.at(goal_u, s, GOAL_H * t), v.at(back - 0.9 * t, s, GOAL_H * t)], 0.4) for t in (0.2, 0.4, 0.6, 0.8) for s in ends]
    threads += [stroke([v.at(goal_u + d, s), v.at(goal_u + 0.7 * d / 1.6 + d * 0.0, s, GOAL_H)], 0.4) for d in (0.55, 1.1) for s in ends]
    sc.addp(unary_union(threads).intersection(mesh.buffer(0.2)), 'deck', 0.8, 0.5)
    posts = unary_union([v.line((goal_u, s), (goal_u, s, GOAL_H), 0.12, 1.8) for s in ends] + [v.line((goal_u, ends[0], GOAL_H - 0.06), (goal_u, ends[1], GOAL_H - 0.06), 0.12, 1.8)])
    sc.gear(posts, 'deck')
    sc.mark(mesh, posts, group='goal')

    f = striker(x, gy, h)
    on_grass(sc, f)
    add_shoes(sc, f, 'accent')
    warm(sc, f.body, h, 12, 'accent', hat=False)
    # The ball, 0.22 m across, beside the standing foot and nearer to the viewer, so that the heel shows behind it.
    r = round(0.11 * m * 1.25, 1)
    bx, by = round(f.body.shoes[0].bounds[2] - 0.4 * r), round(gy + 1.8 - r, 1)
    sc.shadow(ground_shadow(bx, by + r, 1.1 * r, 0.8))
    with sc.exactly():
        sc.gear(disc(bx, by, r), 'deck')
    patches = [Polygon([(bx + math.cos(math.radians(72 * i - 80)) * 0.42 * r, by + math.sin(math.radians(72 * i - 80)) * 0.42 * r) for i in range(5)])]
    patches += [Point(bx + math.cos(math.radians(72 * i - 80)) * 1.0 * r, by + math.sin(math.radians(72 * i - 80)) * 1.0 * r).buffer(0.32 * r, quad_segs=2) for i in range(5)]
    sc.addp(unary_union(patches).intersection(Point(bx, by).buffer(r)), 'rail')
    assert v.at(goal_u, ends[0])[0] > bx > f.body.hip[0], 'the ball is not between the player and the goal'
    return sc


# ------------------------------------------------------------------ golf
CLUB = 1.02  # a middle iron


def swinger(x, ground, h):
    """The finish of a full swing to the right: the weight on the straight front leg, the back foot on its toes, the chest to the target and the
    hands high beside the head."""
    f = posed(x, ground, h, -9, ((-3, 4, 0), (-20, 40, 54)), ((118, 96), (100, 104)), look=10, shoulders=0.06, hips=0.035, waist=0.056)
    assert f.body.knee_flex[0] <= 10 and f.legs[1][2] >= 45, 'the weight is not on the front leg'
    return f


def golf(k):
    sc = clear_ground('Golf: the finish of a swing on the fairway, the ball in the air, the green with its flag beyond a bunker', k)
    settings.env(sc, EDGE, trees=40)
    beside_both(sc, 216, 420, EDGE + 6, EDGE + 5)
    sc.foreground()
    x, gy, h = 250, 194, 50
    m = h / TALL
    # In winter it covers the hollows with the last snow too.
    grass = meadow(sc, line(EDGE + (2.5 if sc.setting == 'bare' else 6), 1.6, 170, 2.0))
    # The fairway narrows on its way to the green.
    fairway = Polygon([(X0, 212), (X0, 186), (180, 179), (300, 168), (352, 161), (398, 159), (410, 163), (384, 176), (350, 194), (330, 212)]).buffer(-4).buffer(4)
    fading(sc, fairway, grass['short'])
    gx, gy2 = 386, 160
    sand = affinity.scale(Point(gx - 44, gy2 + 5).buffer(1, quad_segs=8), 15, 3.0)
    sc.add(sand, *pair(('#F3DDAE', '#7A7690')))
    green = affinity.scale(Point(gx, gy2).buffer(1, quad_segs=14), 36, 5.6)
    sc.add(green, *pair(grass['green']))
    pole = stroke([(gx, gy2 + 0.6), (gx, gy2 - 25)], 1.1)
    flag = Polygon([(gx + 0.5, gy2 - 25), (gx + 13, gy2 - 21), (gx + 0.5, gy2 - 17)]).buffer(0.3)
    sc.add(affinity.scale(Point(gx, gy2 + 0.8).buffer(1, quad_segs=5), 2.4, 0.8), solid('#0B3550', 0.8))
    sc.addp(pole, 'ink')
    sc.gear(flag, 'accent3')
    sc.mark(pole, group='flag')
    f = swinger(x, gy, h)
    # The club hangs down behind the back from the hands.
    hand = f.body.hands[0]
    head = ahead(hand, -64, CLUB * m)
    shaft = taper(ahead(hand, 116, 0.05 * m), head, 0.75, 0.6)
    sc.addp(shaft, 'ink')
    sc.gear(stroke_line([head, ahead(head, 10, 0.11 * m)], 2.4), 'accent2')
    sc.mark(shaft)
    on_grass(sc, f)
    add_shoes(sc, f, 'accent')
    warm(sc, f.body, h, -5, 'accent')
    assert head[0] < f.body.hip[0] - 0.3 * h, 'the club is not behind the back'
    # The way of the ball, and the ball.
    at = (322, 98)
    tee = (f.body.shoes[0].bounds[2] + 3, gy - 1.5)
    sc.addp(ribbon(curve([tee, (280, 160), (299, 122), at]), [0.4, 0.8, 1.4]), 'deck', 0.6, 0.35)
    ball(sc, at, m, 0.043, ('#FFFFFF', '#FFFFFF'), least=1.3)
    return sc


BALL_GAMES = {'basketball': basketball, 'football': football, 'golf': golf}
