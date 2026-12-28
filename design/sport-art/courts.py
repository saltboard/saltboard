# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The racket and court sports (docs/ux-art.md §8.3) and the sports hall, which the indoor sports share."""
import math

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import PAL, VH, X0, X1, lin, solid, stroke
from family_scene import FamScene, land_env
from figures import rider

M = 44 / 1.8  # units per metre for a 44-unit (1.8 m) player


def strung(hand, angle, length, head_l, head_w):
    """A strung racket (tennis, badminton, squash) from the grip at `hand`, pointing at `angle` (degrees, screen):
    a handle and throat, then an oval head ring with the string bed. Returns (frame, strings)."""
    a = math.radians(angle)
    ux, uy = math.cos(a), math.sin(a)
    shaft_end = (hand[0] + ux * (length - head_l), hand[1] + uy * (length - head_l))
    centre = (hand[0] + ux * (length - head_l / 2), hand[1] + uy * (length - head_l / 2))
    oval = affinity.rotate(affinity.scale(Point(0, 0).buffer(1, quad_segs=24), head_l / 2, head_w / 2), angle,
                           origin=(0, 0))
    oval = affinity.translate(oval, *centre)
    ring = oval.difference(oval.buffer(-0.55))
    shaft = stroke([(hand[0] - ux * 1.2, hand[1] - uy * 1.2), shaft_end], 0.9)
    return unary_union([ring, shaft]), oval.buffer(-0.5)


def paddle(hand, angle, length, head_l, head_w, holes=False):
    """A solid paddle (padel, pickleball, table tennis): a short handle and a solid face; padel faces have holes."""
    a = math.radians(angle)
    ux, uy = math.cos(a), math.sin(a)
    centre = (hand[0] + ux * (length - head_l / 2), hand[1] + uy * (length - head_l / 2))
    face = affinity.rotate(affinity.scale(Point(0, 0).buffer(1, quad_segs=24), head_l / 2, head_w / 2), angle,
                           origin=(0, 0))
    face = affinity.translate(face, *centre)
    handle = stroke([(hand[0] - ux * 1.0, hand[1] - uy * 1.0), (hand[0] + ux * (length - head_l), hand[1] + uy *
                                                                 (length - head_l))], 1.1)
    g = unary_union([face, handle])
    if holes:
        g = g.difference(unary_union([Point(centre[0] + dx, centre[1] + dy).buffer(0.35)
                                      for dx in (-1.4, 0, 1.4) for dy in (-1.4, 0, 1.4)]))
    return g


def ball(sc, x, y, r, key='accent2'):
    b = Point(x, y).buffer(r, quad_segs=12)
    sc.gear(b, key)
    return b


COURT_TOP, COURT_BOTTOM = 166, 198  # far and near sideline rows of the outdoor courts
NET_X = 318  # the near net post
DEPTH = (16, -32)  # screen offset from the near sideline to the far one (a slightly oblique view)


def hall_env(sc):
    """An indoor sports hall, the same in every setting: a pale wall with high windows and a wooden floor."""
    wall = {'light': ('#E7EDF1', '#D3DDE4'), 'dark': ('#1D2731', '#16202A')}
    sc.add(box(X0, -2, X1, 152), lin(0, 0, 0, 152, (0, wall['light'][0], 1), (1, wall['light'][1], 1)),
           lin(0, 0, 0, 152, (0, wall['dark'][0], 1), (1, wall['dark'][1], 1)))
    panes = unary_union([box(x, 30, x + 46, 84) for x in range(-60, 680, 78)])
    with sc.part('Window'):
        sc.add(panes, lin(0, 30, 0, 84, (0, PAL['light']['sky'][1][1], 1), (1, PAL['light']['sky'][2][1], 1)),
               lin(0, 30, 0, 84, (0, PAL['dark']['sky'][1][1], 1), (1, PAL['dark']['sky'][2][1], 1)))
        sc.add(unary_union([box(x + 22, 30, x + 24, 84) for x in range(-60, 680, 78)]), solid('#FFFFFF', 0.7),
               solid('#3A4A58', 0.8))
    sc.add(box(X0, 140, X1, 152), solid('#C3CED7'), solid('#26323D'))
    sc.add(box(X0, 152, X1, VH + 2), lin(0, 152, 0, VH, (0, '#E2BE8C', 1), (1, '#C99B62', 1)),
           lin(0, 152, 0, VH, (0, '#5A4636', 1), (1, '#45362A', 1)))
    sc.add(unary_union([stroke([(X0, y), (X1, y)], 0.6) for y in (160, 171, 184, 199)]), solid('#B38653', 0.5),
           solid('#2F251D', 0.6))


def court_env(sc):
    """Outdoor courts in the setting's environment; in winter the game moves into the hall."""
    if sc.app_setting == 'winter':
        hall_env(sc)
    else:
        land_env(sc)


def court(sc, colour, line='#FFFFFF', surround=None, x0=150, x1=470, extra=()):
    """The court surface between the sidelines, seen slightly obliquely, with its lines."""
    dx, dy = DEPTH
    poly = Polygon([(x0, COURT_BOTTOM), (x1, COURT_BOTTOM), (x1 + dx, COURT_TOP), (x0 + dx, COURT_TOP)])
    if surround:
        sc.add(poly.buffer(10, join_style=2), solid(surround[0]), solid(surround[1]))
    sc.add(poly, solid(colour[0]), solid(colour[1]))
    lines = [stroke([(x0, COURT_BOTTOM), (x1, COURT_BOTTOM)], 1.0), stroke([(x0 + dx, COURT_TOP), (x1 + dx, COURT_TOP)], 0.8),
             stroke([(x0, COURT_BOTTOM), (x0 + dx, COURT_TOP)], 0.9), stroke([(x1, COURT_BOTTOM), (x1 + dx, COURT_TOP)], 0.9)]
    for x in extra:
        lines.append(stroke([(x, COURT_BOTTOM), (x + dx, COURT_TOP)], 0.8))
    sc.add(unary_union(lines), solid(line, 0.95), solid(line, 0.75))


def net(sc, height_m, post_m=None, mesh=True):
    """The net across the court: posts at both sidelines and the mesh between, `height_m` high in the middle."""
    dx, dy = DEPTH
    hc = height_m * M
    hp = (post_m or height_m) * M
    near, far = (NET_X, COURT_BOTTOM), (NET_X + dx, COURT_TOP)
    top = [(near[0], near[1] - hp), ((near[0] + far[0]) / 2, (near[1] + far[1]) / 2 - hc), (far[0], far[1] - hp)]
    body = Polygon([near, top[0], top[1], top[2], far])
    sc.addp(body, 'ink', 0.25, 0.35)
    if mesh:
        sc.addp(unary_union([stroke([(near[0] + dx * t, near[1] + dy * t), (near[0] + dx * t, near[1] + dy * t - hc * 1.1)],
                                    0.35) for t in [i / 10 for i in range(11)]]).intersection(body), 'ink', 0.3, 0.3)
    tape = stroke(top, 1.1)
    posts = unary_union([stroke([near, top[0]], 1.4), stroke([far, top[2]], 1.2)])
    sc.addp(tape, 'deck', 0.95, 0.9)
    sc.addp(posts, 'ink', 0.9, 0.85)
    sc.mark(posts, tape, group='net')


def tennis(k):
    sc = FamScene('Tennis: a serve at the baseline of a hard court, the net in front', k)
    court_env(sc)
    sc.foreground()
    court(sc, ('#3E78B2', '#1F3F63'), surround=('#5E9C6E', '#2A4A36'), x0=120, x1=520, extra=(218, 418))
    net(sc, 0.914, 1.07)
    h = 44
    x, gy = 238, 190
    # trophy-to-contact: the racket arm straight up and a little forward, the toss arm coming down
    hip = (x + 1.0, gy - 0.5 * h)
    neck = (x + 5.5, gy - 0.81 * h)
    hand = (x + 10.0, gy - 1.13 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 4, gy - 1.5), (x - 4.5, gy - 3.5)),
                 hands=(hand, (x + 7, gy - 0.6 * h)), h=h, knee_bend=(-1, -1), elbow_bend=(1, 1), head_tilt=-14)
    frame, strings = strung(hand, -64, 0.69 * M, 0.31 * M, 0.25 * M)
    sc.add(strings, solid('#FFFFFF', 0.35), solid('#FFFFFF', 0.2))
    sc.gear(frame, 'accent3')
    sc.figure(body)
    ball(sc, hand[0] + 9.5, hand[1] - 15.5, 1.5, 'accent2')
    return sc


def padel(k):
    sc = FamScene('Padel: a forehand in front of the glass back wall, the net in the middle', k)
    court_env(sc)
    sc.foreground()
    dx, dy = DEPTH
    x0, x1 = 150, 490
    # glass back wall (3 m) with the mesh above it (to 4 m) behind the player, on the far half of the court end
    glass = Polygon([(x0, COURT_BOTTOM), (x0 + dx, COURT_TOP), (x0 + dx, COURT_TOP - 3 * M), (x0, COURT_BOTTOM - 3 * M)])
    mesh_ = Polygon([(x0, COURT_BOTTOM - 3 * M), (x0 + dx, COURT_TOP - 3 * M), (x0 + dx, COURT_TOP - 4 * M),
                     (x0, COURT_BOTTOM - 4 * M)])
    court(sc, ('#2F6DB5', '#1A3C66'), surround=('#7A8A96', '#2C3640'), x0=x0, x1=x1, extra=(236, 400))
    with sc.part('Landmark'):
        sc.add(glass, solid('#DDF2F7', 0.45), solid('#9FD6E6', 0.18))
        sc.addp(unary_union([stroke([(x0, COURT_BOTTOM), (x0, COURT_BOTTOM - 4 * M)], 1.4),
                             stroke([(x0 + dx, COURT_TOP), (x0 + dx, COURT_TOP - 4 * M)], 1.0)]), 'ink', 0.85, 0.8)
        sc.addp(unary_union([stroke([(x0 + dx * t, COURT_BOTTOM + dy * t), (x0 + dx * t, COURT_BOTTOM + dy * t - 4 * M)],
                                    0.3) for t in (0.25, 0.5, 0.75)] +
                            [stroke([(x0, COURT_BOTTOM - y), (x0 + dx, COURT_TOP - y)], 0.3) for y in (78, 84, 90)]
                            ).intersection(mesh_), 'ink', 0.5, 0.5)
    net(sc, 0.88, 0.92)
    h = 44
    x, gy = 262, 190
    hip = (x - 1, gy - 0.47 * h)
    neck = (x + 4.0, gy - 0.79 * h)
    hand = (x + 12, gy - 0.46 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 6, gy - 1.5), (x - 7, gy - 2.0)), hands=(hand, (x - 7, gy - 0.6 * h)),
                 h=h, knee_bend=(-1, -1), elbow_bend=(1, -1), head_tilt=10)
    sc.gear(paddle(hand, -8, 0.455 * M, 0.3 * M, 0.26 * M, holes=True), 'accent3')
    sc.figure(body)
    ball(sc, hand[0] + 14.5, hand[1] - 1.5, 1.5, 'accent2')
    return sc


def pickleball(k):
    sc = FamScene('Pickleball: a dink at the kitchen line, the ball arcing over the low net', k)
    court_env(sc)
    sc.foreground()
    kitchen = 2.13 * M
    court(sc, ('#2E7AA8', '#1B4561'), surround=('#5FA67A', '#2A4F3A'), x0=150, x1=490,
          extra=(NET_X - kitchen, NET_X + kitchen))
    net(sc, 0.86, 0.91)
    h = 44
    x, gy = NET_X - kitchen - 10, 190
    hip = (x, gy - 0.45 * h)
    neck = (x + 6.0, gy - 0.75 * h)
    hand = (x + 12, gy - 0.38 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 6, gy - 1.5), (x - 6, gy - 2.0)), hands=(hand, (x - 5, gy - 0.6 * h)),
                 h=h, knee_bend=(-1, -1), elbow_bend=(1, -1), head_tilt=16)
    sc.gear(paddle(hand, 18, 0.40 * M, 0.26 * M, 0.2 * M), 'accent')
    sc.figure(body)
    bx, by = NET_X - 4, gy - 1.25 * M
    b = ball(sc, bx, by, 1.8, 'accent2')
    sc.add(unary_union([Point(bx + ddx, by + ddy).buffer(0.38) for ddx, ddy in ((-0.7, -0.4), (0.6, 0.3), (0, 0.9))]),
           solid('#FFFFFF', 0.8), solid('#FFFFFF', 0.6))
    sc.addp(stroke([(hand[0] + 9, hand[1] + 1), (bx - 8, by + 1.5), (bx - 2.5, by + 0.4)], 0.6), 'deck', 0.6, 0.4)
    del b
    return sc


def badminton(k):
    sc = FamScene('Badminton: a jump smash under the hall lights, the shuttle above the high net', k)
    hall_env(sc)
    sc.foreground()
    court(sc, ('#3F8F6E', '#24503E'), x0=150, x1=490, extra=(NET_X - 1.98 * M, NET_X + 1.98 * M))
    net(sc, 1.524, 1.55)
    h = 44
    x, gy = 262, 184  # airborne: feet off the floor
    hip = (x, gy - 0.5 * h)
    neck = (x + 1.5, gy - 0.82 * h)
    hand = (x + 4.0, gy - 1.13 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 6, gy - 3), (x - 6, gy + 1)), hands=(hand, (x + 11, gy - 0.78 * h)),
                 h=h, knee_bend=(-1, 1), elbow_bend=(1, 1), head_tilt=-10)
    frame, strings = strung(hand, -58, 0.665 * M, 0.23 * M, 0.2 * M)
    sc.add(strings, solid('#FFFFFF', 0.35), solid('#FFFFFF', 0.2))
    sc.gear(frame, 'accent3')
    sc.figure(body)
    sc.addp(affinity.scale(Point(x, 194).buffer(9, quad_segs=12), 1, 0.2), 'ink', 0.18, 0.3)
    # the shuttle comes in cork first, dropping towards the player: the cork leads (down-left), the skirt trails
    cx, cy = hand[0] + 9, hand[1] - 7
    cork = Point(cx, cy).buffer(1.0, quad_segs=10)
    skirt = affinity.rotate(Polygon([(cx + 0.6, cy - 0.9), (cx + 4.2, cy - 2.2), (cx + 4.6, cy + 1.8),
                                     (cx + 0.6, cy + 0.9)]), -30, origin=(cx, cy))
    sc.gear(skirt, 'deck', 0.95, 0.9)
    sc.gear(cork, 'accent')
    return sc


def table_tennis(k):
    sc = FamScene('Table tennis: a forehand at the end of the table', k)
    hall_env(sc)
    sc.foreground()
    h = 44
    gy = 196
    top = gy - 0.76 * M
    tl = 2.74 * M
    tx0 = 286
    dx, dy = 12, -10
    table = Polygon([(tx0, top), (tx0 + tl, top), (tx0 + tl + dx, top + dy), (tx0 + dx, top + dy)])
    sc.add(table, solid('#1F6E8C'), solid('#174E66'))
    sc.add(box(tx0, top, tx0 + tl, top + 1.6), solid('#16526A'), solid('#0F3A4A'))
    sc.addp(unary_union([stroke([(tx0, top), (tx0 + tl, top)], 0.6), stroke([(tx0 + 0.5 * dx, top + 0.5 * dy),
                                                                           (tx0 + tl + 0.5 * dx, top + 0.5 * dy)], 0.4)]),
            'deck', 0.9, 0.8)
    legs = unary_union([box(x, top + 1.6, x + 1.6, gy) for x in (tx0 + 6, tx0 + tl - 8)])
    sc.addp(legs, 'ink', 0.85, 0.8)
    nx = tx0 + tl / 2
    netg = Polygon([(nx, top), (nx + dx, top + dy), (nx + dx, top + dy - 0.1525 * M), (nx, top - 0.1525 * M)])
    sc.addp(netg, 'ink', 0.5, 0.5)
    sc.addp(stroke([(nx, top - 0.1525 * M), (nx + dx, top + dy - 0.1525 * M)], 0.7), 'deck', 0.95, 0.9)
    sc.mark(table, legs, group='table')
    x = tx0 - 16
    hip = (x, gy - 0.48 * h)
    neck = (x + 6.0, gy - 0.78 * h)
    hand = (x + 12.5, gy - 0.62 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 6, gy - 1.5), (x - 6, gy - 2.0)), hands=(hand, (x + 1, gy - 0.6 * h)),
                 h=h, knee_bend=(-1, -1), elbow_bend=(1, -1), head_tilt=14)
    sc.gear(paddle(hand, -40, 0.26 * M, 0.16 * M, 0.15 * M), 'accent3')
    sc.figure(body)
    ball(sc, hand[0] + 10, hand[1] - 5, 1.0, 'deck')
    return sc


def squash(k):
    sc = FamScene('Squash: a forehand drive towards the front wall', k)
    hall_env(sc)
    sc.foreground()
    gy = 196
    wx = 360
    # the front wall: tin (0.48 m) and its board, service line (1.78 m), out line (4.57 m)
    # it ends a little above the out line, inside the scene, so that no strip of it runs up behind the panel
    top = 4.57 * M + 5
    wall = Polygon([(wx, gy), (wx + 14, gy - 26), (wx + 14, gy - 26 - top), (wx, gy - top)])
    sc.add(wall, solid('#F4F6F7'), solid('#2B3742'))
    sc.add(Polygon([(wx, gy), (wx + 14, gy - 26), (wx + 14, gy - 26 - 0.48 * M), (wx, gy - 0.48 * M)]),
           solid('#E25B45'), solid('#B4473A'))
    sc.add(unary_union([stroke([(wx, gy - 1.78 * M), (wx + 14, gy - 26 - 1.78 * M)], 0.9),
                        stroke([(wx, gy - 4.57 * M), (wx + 14, gy - 26 - 4.57 * M)], 0.9)]), solid('#E25B45'),
           solid('#B4473A'))
    sc.mark(box(wx, gy - 1.9 * M, wx + 14, gy), group='wall')
    h = 44
    x = 282
    hip = (x, gy - 0.42 * h)
    neck = (x + 8.0, gy - 0.7 * h)
    hand = (x + 16, gy - 0.34 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 15, gy - 1.5), (x - 9, gy - 2.0)), hands=(hand, (x - 6, gy - 0.66 * h)),
                 h=h, knee_bend=(-1, -1), elbow_bend=(1, -1), head_tilt=16)
    frame, strings = strung(hand, 8, 0.686 * M, 0.25 * M, 0.21 * M)
    sc.add(strings, solid('#FFFFFF', 0.35), solid('#FFFFFF', 0.2))
    sc.gear(frame, 'accent')
    sc.figure(body)
    ball(sc, wx - 8, gy - 0.9 * M, 1.2, 'ink')
    return sc


RACKET = {'tennis': tennis, 'padel': padel, 'pickleball': pickleball, 'badminton': badminton,
          'table_tennis': table_tennis, 'squash': squash}
