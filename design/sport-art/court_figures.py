# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The players of the racket sports and what they hold. Every pose is a `land_figures.posed`: the angles of the limbs, with 0 =
straight down and 90 = straight ahead. Sizes are in metres."""
import math

from shapely import affinity
from shapely.geometry import Point, Polygon
from shapely.ops import unary_union

from art import stroke
from figures import taper
from land_figures import posed


def ahead(p, angle, d):
    """The point [d] from [p] in the direction [angle]."""
    a = math.radians(angle)
    return (p[0] + math.sin(a) * d, p[1] + math.cos(a) * d)


def _oval(centre, angle, length, width):
    g = affinity.scale(Point(0, 0).buffer(1, quad_segs=20), length / 2, width / 2)
    return affinity.translate(affinity.rotate(g, 90 - angle, origin=(0, 0)), *centre)


def strung(hand, angle, m, length, head, width, rim=0.028):
    """A strung racket from the grip in [hand]: a handle, a throat and an oval head of [head] x [width] with its strings; [m]: units
    per metre. Returns (frame, bed, strings)."""
    end = ahead(hand, angle, (length - head) * m)
    centre = ahead(hand, angle, (length - head / 2) * m)
    face = _oval(centre, angle, head * m, width * m)
    inner = face.buffer(-rim * m)
    throat = ahead(hand, angle, (length - head) * m * 0.62)
    side = [ahead(end, angle + s * 90, width * m * 0.24) for s in (1, -1)]
    fork = [taper(throat, ahead(p, angle, 0.04 * m), rim * 0.5 * m, rim * 0.5 * m) for p in side] if width > 0.24 else [
        taper(throat, end, rim * 0.45 * m, rim * 0.45 * m)]
    frame = unary_union([face.difference(inner), taper(ahead(hand, angle, -0.06 * m), throat, 0.021 * m, 0.017 * m)] + fork)
    a = math.radians(angle)
    ux, uy = math.sin(a), math.cos(a)
    lines = []
    for i in range(-3, 4):
        for (dx, dy), reach, step in (((ux, uy), head, width / 8), ((-uy, ux), width, head / 8)):
            ox, oy = centre[0] - dy * i * step * m, centre[1] + dx * i * step * m
            lines.append(stroke([(ox - dx * reach * m, oy - dy * reach * m), (ox + dx * reach * m, oy + dy * reach * m)], 0.25, False))
    return frame, inner, unary_union(lines).intersection(inner)


def paddle(hand, angle, m, length, head, width, holes=False):
    """A solid racket: a short handle and a face without strings. Returns (face, handle, holes): only a padel racket has the holes."""
    centre = ahead(hand, angle, (length - head / 2) * m)
    face = _oval(centre, angle, head * m, width * m)
    handle = taper(ahead(hand, angle, -0.05 * m), ahead(hand, angle, (length - head * 0.9) * m), 0.024 * m, 0.03 * m)
    drilled = []
    if holes:
        for i, j in ((-1, -1), (-1, 0), (-1, 1), (0, -1), (0, 0), (0, 1), (1, -1), (1, 0), (1, 1)):
            p = ahead(ahead(centre, angle, i * 0.066 * m), angle + 90, j * 0.062 * m)
            drilled.append(Point(p).buffer(0.017 * m, quad_segs=4))
    return face, handle, unary_union(drilled)


def shuttle(at, angle, m, size=2.4):
    """A shuttlecock that flies in the direction [angle], cork first, drawn a little larger than life ([size]). Returns (skirt, ribs, cork)."""
    r, ln = 0.014 * m * size, 0.075 * m * size

    def P(back, side):
        return ahead(ahead(at, angle, -back), angle + 90, side)

    skirt = Polygon([P(r, r), P(ln, 0.036 * m * size), P(ln * 1.08, 0.02 * m * size), P(ln, 0.0), P(ln * 1.08, -0.02 * m * size), P(ln, -0.036 * m * size),
                     P(r, -r)])
    ribs = unary_union([stroke([P(r, 0), P(ln, s * 0.018 * m * size)], 0.3, False) for s in (-1, 1)] + [
        stroke([P(ln * 0.6, 0.026 * m * size), P(ln * 0.6, -0.026 * m * size)], 0.3, False)])
    return skirt, ribs, Point(at).buffer(r * 1.35, quad_segs=8)


def server(x, ground, h):
    """The trophy pose of a serve: the free arm up to the ball, the racket arm bent behind the head, knees bent, the back arched."""
    f = posed(x, ground, h, -9, ((24, 40, 0), (-4, 36, 22)), ((168, -2), (-78, -98)), look=-22, shoulders=0.03)
    assert f.body.hands[0][1] < f.body.head[1] and f.body.hands[1][1] < f.body.head[1] + 0.12 * h, 'no trophy pose'
    return f


def forehand(x, ground, h):
    """A low forehand: a wide stance with bent knees, the racket arm in front, the free arm out behind for balance."""
    return posed(x, ground, h, 20, ((52, 62, 0), (-20, 38, 26)), ((52, 28), (-62, 34)), look=4, shoulders=0.03)


def dinker(x, ground, h):
    """The dink of pickleball: low on both knees behind the kitchen line, the paddle in front below the waist."""
    return posed(x, ground, h, 32, ((58, 78, 0), (6, 66, 16)), ((44, 18), (-44, 40)), look=2, shoulders=0.03)


def smasher(x, ground, h):
    """A jump smash: off the floor, the body arched, the racket arm stretched up to the shuttle, the legs kicked back."""
    return posed(x, ground, h, 4, ((26, 46, 40), (-20, 66, 50)), ((166, 6), (96, 62)), look=-16, shoulders=0.03)


def ready(x, ground, h):
    """A table tennis player over bent knees: the bat in front of the body, the free hand beside it."""
    return posed(x, ground, h, 34, ((54, 72, 0), (-8, 52, 20)), ((44, 78), (-30, 74)), look=-4, shoulders=0.03)


def lunger(x, ground, h):
    """The lunge of squash: the front knee over the foot, the back leg stretched, the racket arm low and in front."""
    f = posed(x, ground, h, 30, ((80, 80, 0), (-46, 14, 46)), ((62, 20), (-70, 30)), look=4, shoulders=0.03)
    assert f.body.knee_flex[1] <= 25, 'no lunge'
    return f
