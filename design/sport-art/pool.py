# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The pool swim: a freestyle swimmer in a lane of a pool under a roof. Lanes, ropes, edge and starting blocks are laid out in
metres and seen through a `view.View`: (metres ahead of the swimmer, metres to the right of the middle of the lane, metres up)."""
from shapely.geometry import Polygon, box
from shapely.ops import unary_union

from art import VH, X0, X1, crest_foam
from family_scene import IndoorScene
from halls import HALL, check_ink, fade, pair, windows
from land_figures import TALL
from view import View
from water import freestyle
from water_gear import curve, drops, ribbon

LANE = 2.5  # the width of a lane
END = 2.8  # how far ahead of the swimmer the pool ends
SIDE = -LANE * 4.5  # the far side of the pool
DISC, PITCH = 0.11, 0.15  # the thickness of a rope's disc and from one to the next
FOOT_OF_WALL = 122
HORIZON = 100  # the eye is close to the water


def rope(v, side, start, detailed):
    """A lane rope [side] metres from the swimmer: discs close together, a coloured group and a white one in turn; in the distance
    ([detailed] off) only the groups. Returns (coloured, white)."""
    out, r = ([], []), 0.065
    if detailed:
        n = int((END - start) / PITCH)
        for i in range(n):
            u = END - (i + 0.9) * PITCH
            (ax, ay), (bx, by) = v.at(u, side), v.at(u + DISC, side)
            k = v.metre(u, side) * r
            out[i // 5 % 2].append(Polygon([(ax, ay - k * 0.8), (ax + k * 0.3, ay - k), (bx - k * 0.3, by - k), (bx, by - k * 0.8), (bx, by + k * 0.8),
                                            (ax, ay + k * 0.8)]))
        gaps = sorted(out[0] + out[1], key=lambda g: g.bounds[0])
        assert all(b.bounds[0] - a.bounds[2] < 0.5 * (a.bounds[2] - a.bounds[0]) for a, b in zip(gaps, gaps[1:])), 'the discs of a rope lie apart'
    else:
        step = 5 * PITCH
        for i in range(int((END - start) / step)):
            out[i % 2].append(v.line((END - (i + 1) * step, side, 0.02), (END - i * step, side, 0.02), 2 * r, 1.0))
    return [unary_union(g) for g in out]


def block(v, side):
    """A starting block at the end of the lane whose middle is [side] metres from the swimmer: a post and a platform that slopes to the
    water. Returns (post, platform, front)."""
    deck, w = 0.3, 0.27
    post = v.area((END + 0.35, side - 0.12, deck), (END + 0.35, side + 0.12, deck), (END + 0.35, side + 0.12, 0.9), (END + 0.35, side - 0.12, 0.9)).union(
        v.area((END + 0.35, side + 0.12, deck), (END + 0.6, side + 0.12, deck), (END + 0.6, side + 0.12, 0.95), (END + 0.35, side + 0.12, 0.9)))
    top = v.area((END + 0.08, side - w, 0.92), (END + 0.08, side + w, 0.92), (END + 0.78, side + w, 1.04), (END + 0.78, side - w, 1.04))
    front = v.area((END + 0.08, side - w, 0.92), (END + 0.08, side + w, 0.92), (END + 0.08, side + w, 0.80), (END + 0.08, side - w, 0.80)).union(
        v.area((END + 0.08, side + w, 0.92), (END + 0.78, side + w, 1.04), (END + 0.78, side + w, 0.92), (END + 0.08, side + w, 0.80)))
    return post, top, front


def pool(k):
    sc = IndoorScene('Pool swim: freestyle in a lane between ropes of discs, the tiled end of the pool with its starting blocks ahead', k)
    x, y, h = 292, 181, 96
    v = View(x, y, h / TALL, 5.0, 15, horizon=HORIZON)
    floor = FOOT_OF_WALL
    sc.add(box(X0, -2, X1, floor), *fade(HALL['wall'], 0, floor))
    windows(sc, floor, top=52, sill=104, patches=False)
    sc.add(box(X0, floor - 9, X1, floor), *pair(('#8FD3DA', '#3F7F8C')))
    sc.add(box(X0, floor, X1, VH + 2), *pair(('#EFE6D8', '#7B736E')))
    # The far side: a pale edge over a strip of tiles.
    near = 2.0

    def corner(u, side, z=0.0):
        return v.at(u, side, z)

    far_y = corner(-20, SIDE)[1]
    water = Polygon([(X0, far_y), corner(-20, SIDE), corner(END, SIDE), corner(END, near), (X1, corner(END, near)[1]), (X1, VH + 2), (X0, VH + 2)])
    assert corner(END, near)[1] < 212 and corner(END, near)[0] > 490, 'the end of the pool stops in the picture'
    colours = (('#7FDCE4', '#2BA9C6'), ('#2A8DA0', '#135E7A'))
    for row in zip(*colours):
        check_ink(row)
    sc.add(water, *fade(colours, far_y, VH))
    # The dark line on the bottom of every lane, seen through the water.
    marks = [v.line((-9, i * LANE, -0.25), (END - 1.4, i * LANE, -0.25), 0.25) for i in (-3, -2, -1)]
    sc.addp(unary_union(marks).intersection(water), 'w4', 0.28, 0.4)
    # The end wall: tiles above the water, and the pale edge of the deck.
    sc.add(v.area((END, SIDE), (END, near), (END, near, 0.3), (END, SIDE, 0.3)), *pair(('#3C9DB8', '#1B6680')))
    joints = [v.line((END, SIDE, 0.15), (END, near, 0.15), 0.0, 0.4)]
    joints += [v.line((END, SIDE + i * 0.4, 0), (END, SIDE + i * 0.4, 0.3), 0.0, 0.4) for i in range(1, int((near - SIDE) / 0.4))]
    sc.add(unary_union(joints), *pair(('#BFEAF0', '#5FA6B8'), 0.8))
    sc.add(v.area((END, SIDE, 0.3), (END, near, 0.3), (END + 0.35, near, 0.3), (END + 0.35, SIDE, 0.3)), *pair(('#FFFFFF', '#C9D3D6')))
    sc.add(Polygon([(X0, far_y - 1.4), corner(-20, SIDE, 0.12), corner(END, SIDE, 0.12), corner(END, SIDE), corner(-20, SIDE), (X0, far_y)]), *pair(('#FFFFFF', '#C9D3D6')))
    sc.foreground()
    for i in (-3, -2, -1):
        post, top, front = block(v, i * LANE)
        sc.addp(post, 'rail', 0.9)
        sc.addp(front, 'stripe')
        sc.add(top, *pair(('#FFFFFF', '#DCE4E7')))
    for i in (3, 2, 1, 0):
        coloured, white = rope(v, -LANE * (i + 0.5), -9 if i > 1 else -5.4, i <= 1)
        sc.addp(coloured, 'accent')
        sc.addp(white, 'hull')
    ripples = [crest_foam(row, 0.9, lam, ph, w=w, frac=0.3, x0=-60, x1=660) for row, lam, ph, w in ((149, 52, 0.4, 0.7), (196, 88, 2.2, 1.2), (207, 104, 0.6, 1.4))]
    # Ripples lie on the water only, not on the tiles of its edge.
    sc.addp(unary_union(ripples).intersection(water.buffer(-1.5)), 'foam', 0.6, 0.35)
    P, _ = freestyle(sc, x, y, h, 'accent3', hand=(0.33, 0.14))
    sc.addp(unary_union([ribbon(curve([P(-0.66, 0.0), P(-0.3, 0.004), P(0.05, -0.006), P(0.30, 0.0)]), [0.6, 1.6, 1.2, 2.0, 0.6]),
                         ribbon(curve([P(-0.84, 0.0), P(-0.78, 0.022), P(-0.70, 0.03), P(-0.62, 0.0)]), [0.6, 3.6, 4.2, 0.8])]), 'foam', 0.9, 0.75)
    kick = drops(P(-0.70, 0)[0], y + 2, -1, 0.10 * h, 0.15 * h, n=11, size=1.0, seed=12, start=40, end=120)
    sc.addp(kick, 'foam', 0.95, 0.8)
    sc.mark(kick)
    return sc
