# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The scenes of the water sports: gear and poses from real proportions (README.md, Figure rules). Lengths of gear are given in
rider heights, [h] being the height of the standing rider in viewport units."""
import contextlib
import math

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import PAL, VH, X0, X1, by_light, disc, lin, place, solid, stroke
from boats import BOATS
from figures import stroke_line
from water_figures import HEAD, frame, person, polygon
from water_gear import (WaterScene, calm, chop, curve, drops, flat, foil_board, hull_water, plume, ribbon, tow_boat, veil,
                        wake)

L_, D_ = PAL['light'], PAL['dark']


def soles(facing, front=(-0.03, 0.07), back=(-0.03, 0.07)):
    """The heel and the toe of both feet: how far behind and ahead of the ankle, in shares of the height."""
    return tuple(((facing * a, 0.024), (facing * b, 0.026)) for a, b in (front, back))


def shade(sc, shape, y0, y1, keys, stops=(0, 0.5, 1)):
    """Fills [shape] with a vertical gradient of water colours, which the water palettes recolour."""
    sc.add(shape, *by_light(lambda P: lin(0, y0, 0, y1, *[(o, P[k], 1) for o, k in zip(stops, keys)])))


def wakesurf():
    sc = WaterScene('Wakesurf: without a rope in the pocket of the wave behind a boat with its stern deep in the water', -1)
    flat(sc)
    h, x, y = 50, 356, 171
    stern = x - 1.22 * h
    # The far side of the wake.
    wake(sc, stern, [([(stern - 3, 165), (stern + 60, 160), (stern + 170, 157)], [3.2, 2.0, 0.5])])
    tow_boat(sc, stern, 171, 0.93, squat=3.0, crew=2)
    # The wave: it starts at the stern, stands up behind the rider and runs out far behind.
    base = 183
    crest = curve([(stern + 2, base - 9), (stern + 18, base - 9), (x - 24, base - 13), (x - 8, base - 22), (x + 8, base - 33),
                   (x + 20, base - 39), (x + 34, base - 39), (x + 56, base - 31), (x + 90, base - 19), (x + 140, base - 11),
                   (x + 230, base - 6), (X1, base - 5)])
    front = curve([(stern + 2, base - 9), (stern + 21, base - 4.5), (stern + 44, base + 2), (x + 20, base + 8)])
    foot = front[:-1] + curve([(x + 20, base + 8), (x + 70, base + 8.4), (x + 170, base + 7), (X1, base + 3)])
    wave = Polygon(crest + foot[::-1]).buffer(0)
    shade(sc, wave, base - 36, base + 6, ('w2', 'w3', 'w3'), (0, 0.7, 1))
    hull_water(sc, stern, 172.4, 0.93)
    sc.addp(ribbon(front, [2.0, 1.4, 1.2, 0.4]), 'foam', 0.5, 0.32)
    # The clean face: lines that sweep from the trough up to the lip.
    for k in range(4):
        line = curve([(x - 46 + 13 * k, base - 2 + 1.4 * k), (x - 14 + 11 * k, base - 6 + k), (x + 7 + 8 * k, base - 18 + 2 * k),
                      (x + 17 + 7 * k, base - 29 + 3 * k)])
        sc.addp(ribbon(line, [0.4, 1.3, 0.5]).intersection(wave), 'foam', 0.4, 0.26)
    lip = [p for p in crest if x - 26 <= p[0] <= x + 130]
    foam = unary_union([ribbon(lip, [0.5, 1.5, 4.5, 6.0, 4.6, 3.4, 2.4, 1.6, 1.0]),
                        polygon(curve([(x + 46, base - 36.5), (x + 28, base - 41), (x + 15, base - 41), (x + 5, base - 36), (x + 1, base - 28),
                                       (x + 7, base - 31), (x + 16, base - 34), (x + 28, base - 35), (x + 46, base - 34)]))]).buffer(14).buffer(-14)
    sc.addp(foam, 'foam', 0.95, 0.82)
    sc.mark(foam.intersection(box(X0, 0, x + 36, VH)), group='wave')
    sc.board(x, y, 7, 0.86 * h, 17, fins=True, squash=0.42)
    sc.spray(drops(x + 19, y - 2, 1, 15, 13, n=8, size=0.9, seed=4))
    P = frame(x, y - 1.2, h, -1, 7)
    body = person(h, P(-0.045, 0.395), P(0.01, 0.695), (P(0.24, 0.03), P(-0.28, 0.03)), (P(0.405, 0.66), P(-0.385, 0.72)),
                  (1, 1), (-1, 1), soles(-1), shoulders=0.075, hips=0.04, look=-10)
    assert all(40 <= k <= 62 for k in body.knee_flex), 'a low stance: %s' % (body.knee_flex,)
    sc.rider(body)
    return sc


def wakeboard():
    sc = WaterScene('Wakeboard: a jump over the wake with the handle at the front hip, on a long rope from the tower', -1)
    flat(sc)
    h, x, y = 46, 372, 126
    stern, level, s = 246, 158, 0.48
    wake(sc, stern, [([(stern, level), (stern + 70, level - 3), (stern + 260, level - 7)], [2.4, 2.0, 0.6]),
                     ([(stern, level + 2), (stern + 60, level + 6), (x - 30, level + 14), (x + 30, level + 24), (stern + 330, level + 36)],
                      [2.8, 3.0, 4.2, 3.0, 1.2])])
    tow = tow_boat(sc, stern, level, s, squat=1.0)
    hull_water(sc, stern, level + 1, s)
    P = frame(x, y, h, -1, -12)
    grip = P(0.02, 0.385)
    sc.addp(stroke([tow, grip], 0.9), 'ink', 0.85, 0.75)
    sc.mark_line(tow, grip)
    shadow = affinity.scale(Point(x + 3, level + 11).buffer(1, quad_segs=16), 19, 2.4)
    sc.shadow(shadow)
    sc.board(x, y, -12, 0.8 * h, 15, twin=True)
    bar = (P(0.02, 0.325), P(0.03, 0.445))
    body = person(h, P(-0.13, 0.245), P(-0.235, 0.555), (P(0.17, 0.06), P(-0.19, 0.06)), (P(0.02, 0.40), P(0.02, 0.37)),
                  (1, 1), (-1, -1), soles(-1), shoulders=0.04, hips=0.03, look=-14)
    boots = body.shape.intersection(unary_union([Point(f).buffer(0.08 * h) for f in body.feet])).buffer(0.5)
    sc.piece(stroke_line(bar, 2.2), 'accent2')
    sc.rider(body, [bar])
    sc.piece(boots, 'accent3')
    sc.spray(drops(x + 14, y + 26, 1, 16, 16, n=10, seed=5))
    return sc


def _surfer(sc, x, y, h, rot):
    """The board trims to the right with its nose down the line; low on it the surfer, the back foot over the fins."""
    sc.board(x, y, rot, 1.05 * h, 16, fins=True, squash=0.4)
    P = frame(x, y - 1.2, h, 1, rot)
    sc.rider(person(h, P(-0.10, 0.37), P(0.03, 0.665), (P(0.17, 0.03), P(-0.33, 0.03)), (P(0.41, 0.60), P(-0.31, 0.76)),
                    (-1, -1), (1, -1), soles(1), shoulders=0.075, hips=0.04, look=12))


def surf():
    sc = WaterScene('Surf: across the steep face of a wave whose lip throws over behind the surfer', 1, sun_x=440)
    chop(sc)
    x, y = 316, 160
    # The unbroken shoulder on the right, the peak and, on the left, the lip that has thrown.
    crest = curve([(236, 95), (262, 92), (290, 97), (318, 108), (350, 122), (392, 135), (450, 146), (540, 154),
                   (700, 158), (X1, 159)])
    face = Polygon(crest + [(X1, 194), (430, 193), (320, 191), (222, 192), (222, 120)]).buffer(0)
    shade(sc, face, 92, 192, ('w1', 'w2', 'w4'), (0, 0.4, 1))
    # The hollow under the lip.
    hollow = Polygon(curve([(220, 184), (206, 152), (214, 122), (238, 106), (268, 107), (284, 118), (286, 136), (276, 156),
                            (258, 172), (240, 182), (220, 184)]))
    shade(sc, hollow, 106, 182, ('w3', 'w4', 'w3'), (0, 0.6, 1))
    # The face is drawn up into the lip.
    for k in (0, 2, 3, 4):
        line = curve([(300 + 34 * k, 187 - 2 * k), (286 + 30 * k, 166 - 1.5 * k), (281 + 29 * k, 142 + 2.0 * k),
                      (288 + 27 * k, 112 + 8.5 * k)])
        sc.addp(ribbon(line, [0.4, 1.5, 0.5]).intersection(face), 'foam', 0.36, 0.24)
    # The lip throws over and falls in front of the hollow.
    outer = curve([(300, 100), (276, 90), (248, 88), (222, 96), (203, 114), (193, 140), (190, 168), (192, 186)])
    inner = curve([(224, 184), (212, 164), (211, 142), (218, 124), (232, 111), (252, 104), (272, 105), (300, 101)])
    sheet = Polygon(outer + inner).buffer(0)
    shade(sc, sheet, 88, 186, ('w1', 'w1', 'w2'))
    streaks = [ribbon(curve([(262 - 9 * k, 92 + 2 * k), (232 - 8 * k, 104 + 4 * k), (212 - 5 * k, 130 + 4 * k),
                             (207 - 5 * k, 176)]), [0.5, 1.7, 0.8]) for k in range(3)]
    sc.addp(unary_union(streaks).intersection(sheet), 'foam', 0.5, 0.32)
    edge = ribbon(curve([(306, 103), (284, 104), (268, 104), (250, 104), (232, 111), (218, 124), (211, 142), (212, 164), (220, 180)]),
                  [0.8, 2.0, 3.6, 4.2, 4.6, 5.4])
    sc.addp(edge, 'foam', 0.97, 0.85)
    # White water where the lip lands, and the part of the wave that has broken.
    puffs = [(222, 184, 9), (210, 178, 12), (196, 172, 13), (183, 177, 13), (170, 171, 12), (156, 176, 12), (142, 173, 10),
             (128, 178, 10), (112, 178, 9), (94, 181, 8), (74, 183, 7), (50, 184, 6), (20, 186, 5)]
    white = unary_union([Point(a, b).buffer(r) for a, b, r in puffs] + [
        Polygon([(-420, 187), (20, 184), (120, 176), (226, 184), (236, 192), (-420, 194)])]).intersection(box(X0, 0, X1, 194))
    sc.addp(white, 'foam', 0.97, 0.85)
    sc.addp(unary_union([Point(a + 3, b + 4).buffer(r * 0.72) for a, b, r in puffs[1:9]]).intersection(white), 'w1', 0.28, 0.4)
    sc.mark(sheet.union(edge).intersection(box(206, 0, X1, 180)), group='wave')
    sc.addp(ribbon([(p, 192 + math.sin(p / 23)) for p in range(236, 1020, 6)], [3.0, 1.4, 0.8, 0.6]), 'foam', 0.6, 0.4)
    _surfer(sc, x, y, 48, 9)
    sc.spray(plume(x - 17, y - 2, -1, 22, 15, seed=7))
    return sc


def surf_inland():
    sc = WaterScene('Surf inland: a small tidy wave across a river or a pool', 1, sun_x=440)
    flat(sc)
    x, y = 304, 168
    crest = curve([(X0, 158), (100, 157), (190, 151), (236, 146), (290, 145), (340, 149), (392, 155), (470, 159), (620, 161),
                   (X1, 161)], n=6)
    face = Polygon(crest + [(X1, 190), (X0, 190)]).buffer(0)
    shade(sc, face, 145, 190, ('w1', 'w2', 'w3'), (0, 0.4, 1))
    for k in (0, 1, 2, 5, 6, 7, 8):
        a = 176 + 33 * k
        sc.addp(ribbon(curve([(a + 16, 187), (a + 3, 178), (a - 3, 167), (a - 1, 154 + abs(k - 3) * 0.8)]), [0.4, 1.4, 0.5])
                .intersection(face), 'foam', 0.36, 0.24)
    lip = [p for p in crest if 90 <= p[0] <= 290]
    sc.addp(ribbon(lip, [0.8, 3.2, 4.8, 4.0, 2.0, 0.9, 0.3]), 'foam', 0.95, 0.82)
    sc.addp(ribbon([(p, 190 + 0.8 * math.sin(p / 19)) for p in range(X0, X1, 8)], [1.2, 2.2, 2.2, 1.2]), 'foam', 0.7, 0.5)
    _surfer(sc, x, y, 48, 6)
    sc.spray(plume(x - 17, y - 2, -1, 20, 13, seed=7))
    return sc


def kitesurf():
    sc = WaterScene('Kitesurf: the rider leans away from the kite in one line, the harness hooked to the bar', -1, sun_x=440)
    chop(sc)
    h, x, y = 46, 356, 168
    # The kite: a crescent of five cells, seen from below, high and ahead of the rider.
    kx, ky, turn = 248, 72, -24

    def arc(rx, ry, a, up=0.0):
        r = math.radians(a)
        return (rx * math.cos(r), -ry * math.sin(r) + up)

    angles = [4 + 172 * i / 48 for i in range(49)]
    front = [arc(50, 38, a) for a in angles]
    rear = [arc(47, 24, a, 1.5) for a in angles]

    def put(g):
        return place(g, kx, ky, turn)

    canopy = Polygon(front + rear[::-1]).buffer(0.8)
    sc.add(put(canopy), lin(kx - 50, 0, kx + 50, 0, (0, L_['accent3'], 1), (1, L_['accent'], 1)),
           lin(kx - 50, 0, kx + 50, 0, (0, D_['accent3'], 1), (1, D_['accent'], 1)))
    cells = [Polygon([front[i], front[i + 6], rear[i + 6], rear[i]]) for i in (9, 21, 33)]
    sc.addp(put(unary_union(cells).intersection(canopy)), 'accent2', 0.95)
    sc.addp(put(unary_union([stroke_line([front[i], rear[i]], 1.5) for i in (9, 15, 21, 27, 33, 39)])), 'deck', 0.9, 0.85)
    sc.addp(put(ribbon(front, [1.6, 3.8, 4.4, 3.8, 1.6])), 'deck', 0.97, 0.9)
    sc.mark(put(canopy), group='kite')
    # One straight line from the feet to the head, leaning away from the pull.
    P = frame(x, y - 1.4, h, -1, -36)
    bar_mid = P(0.235, 0.665)
    tips = [put(Point(p)).coords[0] for p in (front[0], front[-1])]
    ux, uy = kx - bar_mid[0], ky - bar_mid[1]
    ln = math.hypot(ux, uy)
    ux, uy = ux / ln, uy / ln
    bar = [(bar_mid[0] - uy * k, bar_mid[1] + ux * k) for k in (-6.5, 6.5)]
    ends = bar[::-1]
    sc.addp(unary_union([stroke([a, b], 0.8) for a, b in zip(ends, tips)]), 'ink', 0.75, 0.6)
    for a, b in zip(ends, tips):
        sc.mark_line(a, b)
    sc.board(x, y, -7, 0.8 * h, 15, twin=True)
    hook = P(0.05, 0.50)
    body = person(h, P(0.0, 0.50), P(-0.03, 0.825), (P(0.075, 0.045), P(-0.105, 0.02)),
                  ((bar_mid[0] - uy * 2.4, bar_mid[1] + ux * 2.4), (bar_mid[0] + uy * 2.4, bar_mid[1] - ux * 2.4)),
                  (1, 1), (-1, -1), soles(-1), shoulders=0.03, hips=0.03, look=-12)
    sc.addp(stroke([hook, bar_mid], 1.2), 'accent2')
    sc.rider(body, [bar])
    sc.piece(stroke_line([P(0.055, 0.475), P(-0.085, 0.485)], 0.07 * h), 'accent3')
    sc.piece(stroke_line(bar, 2.0), 'accent2')
    sc.piece(unary_union([stroke_line([(f[0] - 2.6, f[1] + 0.6), (f[0] + 2.4, f[1] + 0.9)], 2.4) for f in body.feet]), 'accent3')
    sc.spray(plume(x + 15, y + 2, 1, 30, 18, seed=2))
    return sc


def windsurf():
    sc = WaterScene('Windsurf: hanging from the boom with straight arms, the mast raked back', 1, sun_x=440)
    chop(sc)
    h, x, y = 56, 300, 172
    foot = (x + 12, y - 1.5)
    rake = math.radians(8)

    def M(up, back=0.0):
        """A point of the rig: [up] along the mast and [back] from it, in shares of h."""
        return (foot[0] - (math.sin(rake) * up + math.cos(rake) * back) * h, foot[1] - (math.cos(rake) * up - math.sin(rake) * back) * h)

    boom = (M(0.91), M(1.02, 1.02))
    top = M(2.1)
    leech = curve([top, M(1.98, 0.22), M(1.68, 0.50), M(1.36, 0.80), M(1.02, 1.0)])
    sail = Polygon(leech + curve([M(1.02, 1.0), M(0.62, 0.72), M(0.28, 0.36), M(0.13, 0.0)])[1:]).buffer(0.6)
    sc.add(sail, lin(0, top[1], 0, y, (0, L_['sail'], 1), (1, L_['sail2'], 1)), lin(0, top[1], 0, y, (0, D_['sail'], 1), (0.45, D_['sail2'], 1), (1, D_['sail2'], 1)))
    sc.addp(Polygon([M(1.44, -0.1), M(1.40, 1.2), M(1.04, 1.2), M(1.02, -0.1)]).intersection(sail), 'sail3', 0.95)
    sc.addp(Polygon([M(0.80, 0.09), M(0.84, 0.74), M(0.60, 0.58), M(0.38, 0.34), M(0.36, 0.09)]).buffer(0.8).intersection(sail),
            'glass', 0.9)
    sc.addp(unary_union([stroke([M(u, 0), M(u - 0.02, 1.2)], 0.9) for u in (1.84, 1.62, 1.40, 1.18)]).intersection(sail),
            'deck', 0.75, 0.6)
    sc.addp(stroke([foot, top], 2.0), 'ink', 0.95, 0.9)
    sc.mark(sail, stroke([foot, top], 2.0))
    sc.board(x, y, -3, 1.42 * h, 18, fins=True, squash=0.36)
    sc.addp(stroke_line(boom, 1.9), 'ink', 0.95, 0.9)
    P = frame(foot[0] - 0.06 * h, y - 1.6, h, 1)

    def on_boom(t):
        return (boom[0][0] + (boom[1][0] - boom[0][0]) * t, boom[0][1] + (boom[1][1] - boom[0][1]) * t)

    body = person(h, P(-0.30, 0.415), P(-0.507, 0.662), (P(0.0, 0.035), P(-0.28, 0.03)), (on_boom(0.18), on_boom(0.345)),
                  (-1, -1), (1, 1), soles(1), shoulders=0.02, hips=0.01, look=-4, arms=(1.0, 0.85))
    sc.straight(body, 35)
    assert body.head[1] - HEAD * h > max(p[1] for p in boom), 'the boom crosses the head'
    assert body.knee_flex[0] < 25, 'the front leg is bent by %.0f' % body.knee_flex[0]
    sc.rider(body, [boom])
    sc.spray(plume(x - 28, y + 1, -1, 28, 17, seed=4))
    return sc


def _wing(sc, hold, angle, h):
    """A hand wing of 1.7 rider heights span, seen from the rider's side. [hold]: the place of the front hand on the strut, a
    little behind the leading edge; [angle]: how far the front of the strut points up. Returns the strut."""
    a = math.radians(angle)

    def W(fwd, across):
        """[fwd] along the strut towards the wind, [across] towards the upper tip, in shares of h from the front hand."""
        return (hold[0] + (math.cos(a) * fwd - math.sin(a) * across) * h, hold[1] - (math.sin(a) * fwd + math.cos(a) * across) * h)

    edge = curve([W(-0.50, 0.76), W(-0.12, 0.60), W(0.10, 0.33), W(0.17, 0.03), W(0.12, -0.19), W(-0.03, -0.34), W(-0.28, -0.42)])
    back = curve([W(-0.28, -0.42), W(-0.42, -0.24), W(-0.64, 0.02), W(-0.52, 0.40), W(-0.50, 0.76)])
    cloth = Polygon(edge + back[1:-1]).buffer(0.6)
    ends = (W(-0.5, 0.9), W(0.2, -0.5))
    sc.add(cloth, lin(*ends[0], *ends[1], (0, L_['sail3'], 1), (1, L_['sail2'], 1)), lin(*ends[0], *ends[1], (0.05, D_['sail3'], 1), (0.42, D_['sail2'], 1), (1, D_['sail2'], 1)))
    for side, size in ((1, 1.0), (-1, 0.75)):
        window = Polygon([W(-0.14, 0.12 * side), W(-0.10, 0.30 * side * size), W(-0.34, 0.32 * side * size), W(-0.38, 0.12 * side)])
        sc.addp(window.buffer(0.9), 'glass', 0.9)
    sc.addp(ribbon(edge, [1.6, 4.4, 5.4, 4.4, 1.6]), 'deck', 0.97, 0.9)
    strut = (W(0.13, 0), W(-0.62, 0))
    sc.addp(ribbon([strut[0], W(-0.25, 0), strut[1]], [4.6, 3.8, 2.4]), 'accent3', 0.97)
    sc.mark(cloth, ribbon(edge, [1.6, 4.4, 5.4, 4.4, 1.6]))
    return strut


def wingfoil():
    sc = WaterScene('Wingfoil: both hands along the strut of the wing, its leading edge to the wind', 1, sun_x=440)
    calm(sc)
    h, x, y, surface = 52, 300, 152, 167
    P = frame(x, y - 1.4, h, 1, -4)
    front, angle = P(0.335, 0.81), 20
    strut = _wing(sc, front, angle, h)
    a = math.radians(angle)
    rear = (front[0] - math.cos(a) * 0.2 * h, front[1] + math.sin(a) * 0.2 * h)
    lowest = sc.core['figure'][3]
    foil_board(sc, x, y, -4, 0.98 * h, 17, x - 5, surface, h)
    clear = sc.deck.bounds[1] - lowest
    assert clear >= 0.25 * h, 'the tip of the wing is %.1f above the board, lower than the knees' % clear
    sc.rider(person(h, P(-0.10, 0.42), P(-0.015, 0.735), (P(0.17, 0.03), P(-0.21, 0.03)), (front, rear), (-1, -1), (1, 1),
                    soles(1), shoulders=0.05, hips=0.035, look=-4), [strut])
    return sc


def foil():
    sc = WaterScene('Foil: a rider flies above the water on a short board with a foil, without a wing or a kite', 1, sun_x=440)
    calm(sc)
    h, x, y, surface = 50, 300, 153, 169
    foil_board(sc, x, y, -4, 0.80 * h, 16, x - 4, surface, h)
    P = frame(x, y - 1.4, h, 1, -4)
    sc.rider(person(h, P(-0.07, 0.42), P(0.03, 0.735), (P(0.16, 0.03), P(-0.20, 0.03)), (P(0.42, 0.69), P(-0.31, 0.80)),
                    (-1, -1), (1, -1), soles(1), shoulders=0.075, hips=0.04, look=10))
    return sc


def sup():
    sc = WaterScene('SUP: a long board on calm water, the blade buried ahead of the feet', 1, sun_x=212)
    calm(sc)
    h, x, y = 58, 296, 168
    sc.board(x, y, -1, 1.85 * h, 20, fins=True, pad=(-0.24, 0.10), squash=0.34)
    P = frame(x - 7, y - 1.6, h, 1)
    grip, blade_top = P(0.255, 0.915), P(0.395, 0.03)
    dx, dy = blade_top[0] - grip[0], blade_top[1] - grip[1]
    ln = math.hypot(dx, dy)
    ux, uy = dx / ln, dy / ln
    surface = y + 6.5
    low = (grip[0] + ux * 0.345 * h, grip[1] + uy * 0.345 * h)
    # The blade is in the water beside the board, a little beyond the shaft's line.
    mid = (blade_top[0] + ux * 0.36 * h, blade_top[1] + uy * 0.36 * h)
    blade = place(affinity.scale(Point(0, 0).buffer(1, quad_segs=20), 0.075 * h, 0.17 * h), *mid, math.degrees(math.atan2(-ux, uy)) - 8)
    shaft = stroke_line([grip, (blade_top[0] + ux * 0.24 * h, blade_top[1] + uy * 0.24 * h)], 1.7)
    handle = stroke_line([(grip[0] - uy * 2.6, grip[1] + ux * 2.6), (grip[0] + uy * 2.6, grip[1] - ux * 2.6)], 2.4)
    sc.piece(blade, 'accent')
    assert blade.bounds[1] >= surface - 1.0, 'the blade is %.1f above the water' % (surface - blade.bounds[1])
    veil(sc, blade, surface, a=0.25)
    sc.addp(unary_union([stroke([(mid[0] - r, surface + 0.6 * i), (mid[0] + r * 0.8, surface + 0.6 * i)], 1.1)
                         for i, r in enumerate((9, 5))]), 'foam', 0.85, 0.6)
    sc.addp(unary_union([shaft, handle]), 'ink', 0.95, 0.9)
    sc.mark(blade, shaft, handle)
    body = person(h, P(-0.085, 0.48), P(0.018, 0.80), (P(0.075, 0.03), P(-0.06, 0.03)), (low, grip), (-1, -1), (1, 1),
                  soles(1), shoulders=0.03, hips=0.02, look=-6)
    # The upper arm passes under the chin and the hand is in front of the face, not on it.
    assert grip[0] - body.head[0] > 0.2 * h and abs(grip[1] - body.head[1]) < 0.05 * h, 'the hand is not at the eyes'
    sc.rider(body, [(grip, blade_top)])
    sc.spray(ribbon([(x - 0.86 * h, y + 5), (x - 1.1 * h, y + 6), (x - 1.5 * h, y + 6.5)], [1.8, 1.2, 0.4]), 0.8, 0.55)
    return sc


def waterski():
    sc = WaterScene('Waterski: leaning back on two skis with straight arms, the handle at the waist, behind a boat', -1)
    flat(sc)
    h, x, y = 48, 366, 174
    stern, level, s = 252, 155, 0.48
    wake(sc, stern, [([(stern, level), (stern + 80, level - 3), (stern + 260, level - 6)], [2.2, 1.8, 0.5]),
                     ([(stern, level + 2), (stern + 50, level + 7), (x - 10, level + 16), (stern + 330, level + 27)], [2.6, 2.6, 2.2, 0.8])])
    tow = tow_boat(sc, stern, level, s, squat=1.0)
    hull_water(sc, stern, level + 1, s)
    P = frame(x, y - 2, h, -1)
    waist = P(-0.058, 0.53)
    sc.addp(stroke([tow, waist], 0.9), 'ink', 0.85, 0.75)
    sc.mark_line(tow, waist)

    def ski(dx, dy, key):
        line = curve([(x + dx + 0.42 * h, y + dy + 1.6), (x + dx, y + dy), (x + dx - 0.36 * h, y + dy - 2.2),
                      (x + dx - 0.50 * h, y + dy - 5.0), (x + dx - 0.57 * h, y + dy - 9.4)])
        g = ribbon(line, [3.0, 3.6, 3.6, 3.0, 1.4])
        sc.addp(affinity.translate(g, 0, 1.4), 'rail')
        sc.piece(g, key)
        sc.mark(g)
        return g

    far = ski(-2.5, -4.2, 'accent3')
    near = ski(2.5, 0.0, 'accent')
    sc.deck = unary_union([far, near])
    feet = ((x + 0.5, y - 6.0), (x + 5.0, y - 2.4))
    body = person(h, P(-0.225, 0.41), P(-0.385, 0.69), feet, ((waist[0] + 0.4, waist[1] - 0.5), (waist[0] + 0.4, waist[1] + 0.5)),
                  (1, 1), (-1, -1), soles(-1), shoulders=0.0, hips=0.01, look=-20)
    sc.straight(body, 35)
    bar = ((waist[0], waist[1] - 4), (waist[0], waist[1] + 4))
    sc.piece(stroke_line(bar, 2.2), 'accent2')
    sc.rider(body, [bar])
    sc.spray(plume(x + 17, y + 1, 1, 26, 17, seed=6))
    return sc


def freestyle(sc, x, y, h, colour, hand=(0.375, 0.10), leash=False):
    """A freestyle swimmer of height [h] who swims to the right at the waterline [y], with a cap in [colour] and goggles. The body lies
    just under the surface in one line with the head; one arm recovers over the water with a high elbow, the other one reaches ahead
    below it; the feet make a small kick. [hand]: where the recovering hand is, (forward, up) in shares of h; [leash]: the line to a tow float. Returns the map from (forward, up) in shares of h to the
    scene, and the body."""
    def P(forward, up):
        return (x + forward * h, y - up * h)

    body = person(h, P(-0.22, -0.015), P(0.13, 0.025), (P(-0.70, 0.015), P(-0.70, -0.065)), (P(*hand), P(0.42, -0.06)),
                  (-1, -1), (-1, 1), (((-0.0, 0.0), (-0.085, 0.002)), ((-0.0, 0.0), (-0.085, 0.02))), look=0, build=0.92, skull=0.86)
    if leash:
        line = curve([P(-0.24, 0.0), P(-0.40, 0.03), P(-0.60, 0.035), P(-0.94, 0.03)])
        sc.addp(ribbon(line, [1.1, 1.1]), 'ink', 0.95, 0.85)
    sc.figure(body.shape)
    # The cap is a little longer than high, along the spine, and leaves the face free, which looks down at the waterline.
    turn = math.degrees(math.atan2(body.head[1] - body.hip[1], body.head[0] - body.hip[0]))
    skull = affinity.rotate(affinity.scale(Point(body.head).buffer(1, quad_segs=20), 0.068 * h, 0.058 * h), turn)
    hx, hy = (body.head[0] - x) / h, (y - body.head[1]) / h
    cap = skull.intersection(polygon([P(hx - 0.1, hy + 0.1), P(hx + 0.1, hy + 0.1), P(hx + 0.1, hy + 0.012), P(hx - 0.1, hy - 0.034)]))
    assert cap.bounds[2] - cap.bounds[0] <= 0.14 * h, 'the cap is larger than a head'
    sc.piece(cap, colour)
    sc.addp(Point(P(hx + 0.043, hy - 0.014)).buffer(0.014 * h), 'glass')
    veil(sc, body.shape, y, key='w2', a=0.4)
    return P, body


def open_water():
    sc = WaterScene('Open-water swim: freestyle past two buoys, a bright tow float behind the swimmer', 1, sun_x=440)
    calm(sc)
    # At night the far one stands beside the path of the moon, in which it would look like a sun, and both are dim.
    for bx, by, r, lights in ((196, 150, 9, None), (410, 142, 6, ('light', 'day')), (320, 142, 6, ('dark',))):
        buoy = disc(bx, by - r * 0.6, r).intersection(box(bx - r - 1, by - 3 * r, bx + r + 1, by + 1))
        with sc.only(*lights) if lights else contextlib.nullcontext(), sc.exactly(), sc.part('Prop'):
            sc.add(buoy, solid(L_['accent']), solid('#BE6A48'))
            sc.addp(box(bx - r, by - r * 0.9, bx + r, by - r * 0.5).intersection(buoy), 'deck', 0.95, 0.65)
            sc.addp(stroke([(bx - r * 1.6, by + 1.5), (bx + r * 1.6, by + 1.5)], 1.4), 'foam', 0.8, 0.6)
    h, x, y = 90, 304, 177
    P, body = freestyle(sc, x, y, h, 'accent2', leash=True)
    float_ = affinity.scale(Point(P(-1.04, 0.035)).buffer(1, quad_segs=20), 0.12 * h, 0.062 * h)
    gap = body.shape.bounds[0] - float_.bounds[2]
    assert gap >= 0.45 * (float_.bounds[2] - float_.bounds[0]), 'the float is %.1f from the feet' % gap
    sc.piece(float_, 'accent')
    sc.addp(box(P(-1.065, 0)[0], 0, P(-1.015, 0)[0], VH).intersection(float_), 'deck', 0.95, 0.9)
    sc.mark(float_)
    veil(sc, float_, y + 0.6, a=0.5)
    sc.addp(unary_union([ribbon(curve([P(-0.62, 0.0), P(-0.3, 0.004), P(0.05, -0.006), P(0.30, 0.0)]), [0.6, 1.6, 1.2, 2.0, 0.6]),
                         stroke([P(-1.20, -0.012), P(-0.86, -0.012)], 1.2)]), 'foam', 0.85, 0.6)
    kick = drops(P(-0.68, 0)[0], y - 1, -1, 0.07 * h, 0.17 * h, n=9, size=0.9, seed=12, start=40, end=120)
    sc.addp(kick, 'foam', 0.95, 0.8)
    sc.mark(kick)
    return sc


WATER_SCENES = {'wakesurf': wakesurf, 'wakeboard': wakeboard, 'surf': surf, 'kitesurf': kitesurf, 'windsurf': windsurf,
                'wingfoil': wingfoil, 'foil': foil, 'sup': sup, 'waterski': waterski, 'open_water': open_water, **BOATS}
