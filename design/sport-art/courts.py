# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The racket and court sports (docs/ux-art.md §8.3). A court is laid out in metres and seen through a `view.View`, so that its lines,
net and walls are where the rules of the sport put them. A place on a court is (metres from the net on the player's side,
metres from the middle line to the player's right)."""
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

import settings
from art import VH, X0, X1, solid
from court_figures import ahead, dinker, forehand, lunger, paddle, ready, server, shuttle, smasher, strung
from family_scene import FamScene, IndoorScene
from figures import ground_shadow
from halls import check_ink, fade, hall, pair
from lamps import floodlight
from land import add_shoes, beside_both
from land_figures import TALL
from view import View

EDGE = 150  # the row where the surround of an outdoor court begins, at the foot of its hedge
LOWEST = 212  # no line reaches the scene's bottom row (`art.check_bottom_row`)


class Court:
    """A court of [length] x [width] metres around a player who stands [back] metres from the net and [side] metres right of the
    middle line, at the point of the [view] where the figure is."""

    def __init__(self, view, length, width, back, side):
        self.view, self.half, self.wide, self.back, self.side = view, length / 2, width / 2, back, side

    def place(self, d, s, z=0.0):
        """The place [d] metres from the net (negative = beyond it) and [s] metres right of the middle line, for the `View`."""
        return self.back - d, s - self.side, z

    def at(self, d, s, z=0.0):
        return self.view.at(*self.place(d, s, z))

    def area(self, d0, d1, s0, s1):
        return self.view.area(*[self.place(*p) for p in ((d0, s0), (d1, s0), (d1, s1), (d0, s1))])

    def across(self, d, s0=None, s1=None, width=0.05):
        """A line parallel to the net, [d] metres from it."""
        return self.view.line(self.place(d, -self.wide if s0 is None else s0), self.place(d, self.wide if s1 is None else s1), width)

    def along(self, s, d0=None, d1=None, width=0.05):
        """A line from one end to the other, [s] metres from the middle."""
        return self.view.line(self.place(self.half if d0 is None else d0, s), self.place(-self.half if d1 is None else d1, s), width)

    def bounds(self):
        """The baselines and the sidelines."""
        return [self.across(self.half), self.across(-self.half), self.along(self.wide), self.along(-self.wide)]


def floor(sc, g, colours):
    """Paints a playing surface, on which the figure stands."""
    check_ink(colours)
    sc.add(g, *pair(colours))


def lay(sc, colours, *lines):
    """Paints the lines of a court."""
    g = unary_union(lines)
    assert g.bounds[3] <= LOWEST, '%s: a line reaches row %.1f' % (sc.name, g.bounds[3])
    sc.add(g, *pair(colours))


def surround(sc, colours):
    """The ground around an outdoor court, from its hedge to the viewer."""
    for row in zip(*colours):
        check_ink(row)
    sc.add(box(X0, EDGE, X1, VH + 2), *fade(colours, EDGE, VH))


def court_env(sc, x=300, trees=0):
    """The place of an outdoor court: the land of the setting behind a clipped hedge, with its trees or palms behind that. In
    winter the game is under a roof, unless the scene has the palette of a winter without snow. [trees]: see `settings.backdrop`."""
    if sc.snowy:
        hall(sc)
        return
    sc.sky_key += ' court %d' % x
    settings.env(sc, EDGE, trees=trees)
    if sc.setting != 'coast':  # the dune grass is lower than the hedge
        beside_both(sc, x - 88, x + 92, EDGE - 1, EDGE - 3, seat=False)
    foot = box(X0, EDGE - 5, X1, EDGE + 1)
    leaves = unary_union([Point(px, EDGE - 11.5).buffer(3.6, quad_segs=4) for px in range(-80, 690, 5)] + [box(X0, EDGE - 11.5, X1, EDGE + 1)])
    # Each by the low sun, by night and by day: duller in winter, like the grass.
    green, shade = (('#6F8B6A', '#1D4A3C', '#7C9A75'), ('#556F52', '#163A30', '#64815F')) if sc.bare else (('#4E9A6B', '#1D4A3C', '#62B07F'), ('#357A55', '#163A30', '#4A9468'))
    for g, (low, night, day) in ((leaves, green), (foot, shade)):
        sc.add(g, *pair((low, night)), solid(day))


def net(sc, court, post, middle, over=0.0, group='net', near=None, deep=None):
    """The net: [post] metres high at its posts, [middle] in the middle, reaching [over] metres past the sidelines. [deep]: the height
    of its mesh, when it hangs clear of the floor; by default it reaches down to it."""
    ends = (-court.wide - over, court.wide + over if near is None else near)
    steps = [ends[0] + (ends[1] - ends[0]) * i / 8 for i in range(9)]

    def top(s):
        t = min(1.0, abs(s) / abs(ends[0]))
        return middle + (post - middle) * t

    def low(s):
        return top(s) - deep if deep else 0.0

    v = court.view
    assert not deep or all(low(s) > 0.5 for s in steps), '%s: the mesh does not hang clear of the floor' % sc.name
    body = Polygon([court.at(0, s, low(s)) for s in steps] + [court.at(0, s, top(s)) for s in steps[::-1]])
    sc.addp(body, 'ink', 0.3, 0.3)
    threads = [v.line(court.place(0, ends[0] + (ends[1] - ends[0]) * i / 16), court.place(0, ends[0] + (ends[1] - ends[0]) * i / 16, 2), 0.0, 0.3)
               for i in range(1, 16)]
    threads += [v.line(court.place(0, a, low(a) + (top(a) - low(a)) * z), court.place(0, b, low(b) + (top(b) - low(b)) * z), 0.0, 0.3) for z in (0.25, 0.5, 0.75)
                for a, b in zip(steps, steps[1:])]
    sc.addp(unary_union(threads).intersection(body), 'ink', 0.45, 0.4)
    tape = unary_union([v.line(court.place(0, a, top(a) - 0.03), court.place(0, b, top(b) - 0.03), 0.075, 1.0) for a, b in zip(steps, steps[1:])])
    posts = unary_union([v.line(court.place(0, s), court.place(0, s, top(s) + 0.03), 0.07, 1.2) for s in (ends[0],) + ((ends[1],) if near is None else ())])
    sc.addp(tape, 'deck', 0.98, 0.95)
    sc.addp(posts, 'ink')
    if group:
        sc.mark(posts, tape, group=group)
    return top


def floodlights(sc, *masts):
    """The [masts] that light the court at night, each (x, the side it looks to). The light of each lies on the ground only where the image has
    room for it. In winter the game is under the lamps of the hall."""
    if sc.snowy:
        return
    for at, to in masts:
        floodlight(sc, at, EDGE + 2, 80, to)


def player(sc, f, shoes='accent'):
    """The figure [f] with its shadow, which reaches under both feet."""
    x0, _, x1, _ = unary_union(f.body.shoes).bounds
    sc.shadow(ground_shadow((x0 + x1) / 2, f.ground + 0.01 * f.h, (x1 - x0) / 2 + 0.06 * f.h, 0.032 * f.h))
    sc.figure(f.body.shape)
    add_shoes(sc, f, shoes)


def check_behind(f, line, what):
    """Fails generation when a sole of [f] is on or past the [line], a line that runs away from the viewer on the side the player faces."""
    for shoe in f.body.shoes:
        x0, _, x1, y1 = shoe.bounds
        sole = shoe.intersection(box(x0, y1 - 0.5, x1, y1))
        (ax, ay), (bx, by) = [pick(line.exterior.coords, key=lambda p: p[1]) for pick in (min, max)]
        at = ax + (bx - ax) * (y1 - ay) / (by - ay)
        assert sole.bounds[2] < at and not sole.intersects(line), '%s: the foot at x %.1f..%.1f, the line at %.1f' % (what, x0, x1, at)


def add_strung(sc, racket, colour):
    frame, bed, strings = racket
    sc.add(bed, solid('#FFFFFF', 0.45), solid('#FFFFFF', 0.16))
    sc.add(strings, solid('#FFFFFF', 0.9), solid('#FFFFFF', 0.5))
    sc.gear(frame, colour)


BALL_AT_MOST = 2.2  # how much larger than life a ball may be drawn
OPTIC = ('#D6E93C', '#DDEB63')  # the yellow of a tennis ball


def ball(sc, at, m, size, colours=OPTIC, least=1.8):
    """A ball of [size] metres across with a radius of [least] units or more, so that an eye can find it, but not much larger than life.
    A thin dark edge parts it from any sky. It is never drawn on one of the small trees, which stay where they are."""
    r = max(size * m / 2, least)
    assert r <= BALL_AT_MOST * size * m / 2, '%s: the ball is %.1f times its size' % (sc.name, r / (size * m / 2))
    edge = Point(at).buffer(r * 1.2, quad_segs=8)
    for part in sc.parts:
        assert part['kind'] != 'Scenery' or not box(*part['box']).intersects(edge), '%s: the ball is lost on a tree' % sc.name
    with sc.finely():
        sc.addp(edge, 'rail', 0.55)
        sc.add(Point(at).buffer(r, quad_segs=8), *pair(colours))
    sc.mark(edge)


# ------------------------------------------------------------------ tennis
def tennis(k):
    sc = FamScene('Tennis: a serve from behind the baseline of a clay court, the net with its lower middle beyond', k)
    court_env(sc, 330, trees=40)
    sc.foreground()
    x, gy, h = 262, 193, 50
    m = h / TALL
    # 23.77 x 8.23 m between the singles sidelines, the doubles ones 1.37 m farther out; the service line 6.40 m from the net.
    c = Court(View(x, gy, m, 13, 60), 23.77, 8.23, 11.885 + 0.9, 1.3)
    surround(sc, (('#D98A5E', '#C4714A'), ('#573633', '#452D2F')))
    floor(sc, c.area(c.half, -c.half, -5.485, 5.485), ('#CE7145', '#6A3D35'))
    lay(sc, ('#FFFFFF', '#DFD3CC'), *c.bounds(), c.along(-5.485), c.along(5.485), c.across(-c.half, -5.485, 5.485), c.across(c.half, -5.485, 5.485),
        c.across(6.40), c.across(-6.40), c.along(0, 6.40, -6.40), c.along(0, c.half, c.half - 0.25))
    floodlights(sc, (218, 1), (420, -1))
    top = net(sc, c, 1.07, 0.914, over=0.914)
    assert top(0) < top(c.wide), 'the net is not lower in the middle'
    sc.addp(c.view.line(c.place(0, 0), c.place(0, 0, 0.9), 0.05, 0.9), 'deck', 0.95)
    f = server(x, gy, h)
    check_behind(f, c.across(c.half), 'the server stands on the baseline')
    player(sc, f)
    hand = f.body.hands[1]
    add_strung(sc, strung(hand, 196, m, 0.685, 0.34, 0.26), 'accent2')
    toss = f.body.hands[0]
    ball(sc, (toss[0] + 0.09 * m, toss[1] - 0.86 * m), m, 0.067)
    return sc


# ------------------------------------------------------------------ padel
GLASS_TO_LINE = 3.05  # from the glass to the service line
GLASS, FENCE = 3.0, 4.0  # the height of the glass and of the mesh fence on top


def padel(k):
    sc = FamScene('Padel: a forehand in the glass corner of the court, the mesh fence above it and along the side', k)
    court_env(sc, 300)
    sc.foreground()
    x, gy, h = 300, 194, 47
    m = h / TALL
    # 20 x 10 m; the service line 6.95 m from the net, so about 3 m from the glass.
    c = Court(View(x, gy, m, 9.0, -8), 20.0, 10.0, 10 - 2.35, 3.8)
    near = c.wide - 0.1
    surround(sc, (('#B9C4C6', '#9DABAF'), ('#303D4C', '#253140')))
    floor(sc, c.area(c.half, -c.half, -c.wide, near).intersection(box(X0, 0, X1, LOWEST)), ('#4C8FD6', '#1E467C'))
    lay(sc, ('#FFFFFF', '#CBD8E4'), c.across(6.95, -c.wide, near), c.across(-6.95, -c.wide, 0), c.along(0, 6.95, -6.95))
    floodlights(sc, (186, 1), (402, -1))
    v = c.view

    def wall(places, low, high):
        return v.area(*[c.place(d, s, low) for d, s in places], *[c.place(d, s, high) for d, s in places[::-1]])

    def fence(d0, d1, s0, s1, low, high, every=2 / 3):
        """The wires of a mesh fence between two places, from [low] to [high]."""
        n = round((abs(d0 - d1) + abs(s0 - s1)) / every)
        posts = [(d0 + (d1 - d0) * i / n, s0 + (s1 - s0) * i / n) for i in range(1, n)]
        rows = [z for z in [i * 0.6 for i in range(1, 7)] if low < z < high]
        return [v.line(c.place(d, s, low), c.place(d, s, high), 0, 0.35) for d, s in posts] + [
            v.line(c.place(d0, s0, z), c.place(d1, s1, z), 0, 0.35) for z in rows]

    def rail(d0, d1, s0, s1, *heights):
        return [v.line(c.place(d0, s0, z), c.place(d1, s1, z), 0.05, 0.9) for z in heights]

    def post(d, s, z):
        return v.line(c.place(d, s), c.place(d, s, z), 0.07, 1.0)

    glass = (('#E4F6FA', '#9FD6E6'), 0.5, 0.22)
    end, side = c.half, -c.wide
    step, low_end = end - 2, end - 4  # where the glass of the side steps down, and where it ends
    sc.add(wall([(end, side), (step, side)], 0, GLASS).union(wall([(step, side), (low_end, side)], 0, 2.0)), *pair(*glass))
    sc.addp(unary_union(fence(end, step, side, side, GLASS, FENCE) + fence(step, low_end, side, side, 2.0, 3.0) +
                        fence(low_end, -end, side, side, 0, 3.0)), 'ink', 0.45, 0.4)
    sc.addp(unary_union(rail(end, step, side, side, GLASS, FENCE) + rail(step, -end, side, side, 3.0) + rail(step, low_end, side, side, 2.0) +
                        [post(end - 2 * i, side, FENCE if i < 2 else 3.0) for i in range(11)]), 'ink', 0.95, 0.75)
    # The wall behind the player is left out where the pill or an edge would cover a piece of it.
    with sc.part('Landmark'):
        sc.add(wall([(end, near), (end, side)], 0, GLASS), *pair(*glass))
        shine = [v.area(c.place(end, a, 0.3), c.place(end, a - 0.5, 0.3), c.place(end, a - 2.0, 2.8), c.place(end, a - 1.5, 2.8)) for a in (3.4, 0.2)]
        sc.add(unary_union(shine), solid('#FFFFFF', 0.45), solid('#FFFFFF', 0.12))
        sc.addp(unary_union(fence(end, end, near, side, GLASS, FENCE, 0.8)), 'ink', 0.45, 0.4)
        sc.addp(unary_union(rail(end, end, near, side, GLASS, FENCE) + [post(end, s, FENCE) for s in (-3, -1, 1, 3, near)]), 'ink', 0.95, 0.75)
    net(sc, c, 0.92, 0.88, near=2.2, group=None)
    assert abs(c.half - 6.95 - GLASS_TO_LINE) < 0.01 and c.half - c.back < 3, 'the player is not between the glass and the service line'
    f = forehand(x, gy, h)
    check_behind(f, c.across(6.95, -c.wide, near), 'the player is past the service line')
    player(sc, f)
    hand = f.body.hands[0]
    face, handle, holes = paddle(hand, 98, m, 0.455, 0.29, 0.26, holes=True)
    sc.gear(handle, 'rail')
    sc.gear(face, 'accent')
    sc.addp(holes, 'rail', 0.85, 0.9)
    ball(sc, (face.centroid.x + 0.42 * m, face.centroid.y - 0.05 * m), m, 0.065)
    return sc


# ------------------------------------------------------------------ pickleball
KITCHEN = 2.13


def pickleball(k):
    sc = FamScene('Pickleball: a dink from behind the kitchen line of an open court, the holed ball over the low net', k)
    court_env(sc, 330)
    sc.foreground()
    x, gy, h = 262, 193, 52
    m = h / TALL
    # 13.41 x 6.10 m; the kitchen reaches 2.13 m from the net and has no middle line.
    c = Court(View(x, gy, m, 12, 7), 13.41, 6.10, KITCHEN + 0.75, 1.7)
    surround(sc, (('#8CC3A0', '#6BA987'), ('#254A42', '#1D3A39')))
    floor(sc, c.area(c.half, -c.half, -c.wide, c.wide), ('#45A0AE', '#1A4858'))
    floor(sc, c.area(KITCHEN, -KITCHEN, -c.wide, c.wide), ('#9A8BD0', '#413870'))
    lay(sc, ('#FFFFFF', '#C9D8DC'), *c.bounds(), c.across(KITCHEN), c.across(-KITCHEN), c.along(0, c.half, KITCHEN), c.along(0, -KITCHEN, -c.half))
    floodlights(sc, (218, 1), (420, -1))
    net(sc, c, 0.914, 0.864, over=0.3)
    f = dinker(x, gy, h)
    check_behind(f, c.across(KITCHEN), 'the player stands in the kitchen')
    player(sc, f)
    hand = f.body.hands[0]
    face, handle, _ = paddle(hand, 74, m, 0.40, 0.28, 0.20)
    sc.gear(handle, 'rail')
    sc.gear(face, 'accent')
    at, r = c.view.at(2.55, 0, 1.45), 0.074 * m
    ball(sc, at, m, 2 * 0.074)
    sc.addp(unary_union([Point(at[0] + dx * r, at[1] + dy * r).buffer(r * 0.17, quad_segs=3)
                         for dx, dy in ((-0.45, -0.3), (0.1, -0.55), (0.5, -0.1), (0.0, 0.05), (-0.4, 0.4), (0.3, 0.5))]), 'rail', 0.75)
    return sc


# ------------------------------------------------------------------ badminton
BADMINTON_MESH = 0.76  # the height of the mesh, which hangs clear of the floor


def badminton(k):
    sc = IndoorScene('Badminton: a jump smash, the shuttle cork first over the high net', k)
    hall(sc)
    sc.foreground()
    x, gy, h = 262, 196, 48
    m = h / TALL
    # 13.40 x 6.10 m, the singles sidelines 0.46 m inside; the short service line 1.98 m from the net, the net 1.55 m at the posts.
    c = Court(View(x, gy, m, 12, 15), 13.40, 6.10, 3.3, 1.9)
    floor(sc, c.area(c.half + 0.8, -c.half - 0.8, -c.wide - 0.6, c.wide + 0.15).intersection(box(X0, 0, X1, LOWEST + 1)), ('#3F9A78', '#24604D'))
    lay(sc, ('#FFFFFF', '#CFE0DA'), *c.bounds(), c.along(c.wide - 0.46), c.along(-c.wide + 0.46), c.across(1.98), c.across(-1.98),
        c.along(0, c.half, 1.98), c.along(0, -1.98, -c.half), c.across(c.half - 0.76), c.across(-c.half + 0.76))
    net(sc, c, 1.55, 1.524, deep=BADMINTON_MESH)
    f = smasher(x, gy - 0.26 * m, h)
    sc.shadow(ground_shadow(x, gy, 0.24 * h, 0.026 * h))
    hand = f.body.hands[0]
    racket = strung(hand, 158, m, 0.67, 0.25, 0.2, rim=0.02)
    add_strung(sc, racket, 'accent')
    sc.figure(f.body.shape)
    add_shoes(sc, f)
    tip = ahead(hand, 158, 0.62 * m)
    skirt, ribs, cork = shuttle((tip[0] + 0.42 * m, tip[1] + 0.06 * m), 66, m)
    sc.gear(skirt.buffer(0.35), 'rail')
    sc.addp(skirt, 'hull')
    sc.addp(ribs, 'rail', 0.6)
    sc.gear(cork, 'accent3')
    return sc


# ------------------------------------------------------------------ table tennis
TABLE, TABLE_W, TABLE_H, TT_NET = 2.74, 1.525, 0.76, 0.1525
MAT = ('#D9694F', '#7C4138')


def table_tennis(k):
    sc = IndoorScene('Table tennis: a player over bent knees at the end of the table, the bat in front', k)
    hall(sc)
    sc.foreground()
    x, gy, h = 250, 197, 56
    m = h / TALL
    v = View(x, gy, m, 6.5, 16, horizon=140)
    u0 = 0.92  # from the player to the end of the table
    u1, half = u0 + TABLE, TABLE_W / 2
    sc.add(v.area((u0 - 2.0, -2.6), (u1 + 1.4, -2.6), (u1 + 1.4, 0.98), (u0 - 2.0, 0.98)), *pair(MAT))
    check_ink(MAT)
    spot = v.area((u0, -half), (u1, -half), (u1, half), (u0, half))
    sc.addp(spot, 'shadow', 0.22, 0.35)
    legs = [v.line((u, s, 0), (u, s, TABLE_H - 0.04), 0.055, 1.3) for u in (u0 + 0.35, u1 - 0.35) for s in (-half + 0.18, half - 0.18)]
    assert len(legs) == 4 and all(max(a.bounds[0], b.bounds[0]) > min(a.bounds[2], b.bounds[2]) for i, a in enumerate(legs) for b in legs[i + 1:]), (
        'the table does not show four legs')
    sc.addp(unary_union(legs), 'ink')
    corners = [(u0, -half), (u1, -half), (u1, half), (u0, half)]
    top = v.area(*[(u, s, TABLE_H) for u, s in corners])
    apron = v.area((u0, half, TABLE_H), (u1, half, TABLE_H), (u1, half, TABLE_H - 0.07), (u0, half, TABLE_H - 0.07)).union(
        v.area((u0, -half, TABLE_H), (u0, half, TABLE_H), (u0, half, TABLE_H - 0.07), (u0, -half, TABLE_H - 0.07)))
    f = ready(x, gy, h)
    player(sc, f)
    sc.gear(apron, 'stripe')
    sc.add(top, *pair(('#1F7FA6', '#1F6E96')))
    edges = [((u0, half), (u1, half)), ((u0, -half), (u1, -half)), ((u0, -half), (u0, half)), ((u1, -half), (u1, half)), ((u0, 0), (u1, 0))]
    sc.addp(unary_union([v.line((*a, TABLE_H), (*b, TABLE_H), 0.02, 0.7) for a, b in edges]), 'deck', 0.95, 0.85)
    mid, out = (u0 + u1) / 2, half + 0.1525
    mesh_ = v.area((mid, -out, TABLE_H), (mid, out, TABLE_H), (mid, out, TABLE_H + TT_NET), (mid, -out, TABLE_H + TT_NET))
    sc.addp(mesh_, 'rail', 0.55, 0.6)
    sc.piece(v.line((mid, -out, TABLE_H + TT_NET), (mid, out, TABLE_H + TT_NET), 0.02, 0.9), 'deck')
    sc.mark(top, unary_union(legs), mesh_, group='table')
    hand = f.body.hands[0]
    face, handle, _ = paddle(hand, 128, m, 0.27, 0.17, 0.155)
    sc.gear(handle, 'path')
    sc.gear(face, 'accent3')
    ball(sc, (face.centroid.x + 0.5 * m, face.centroid.y - 0.16 * m), m, 0.04, ('#FFFFFF', '#FFFFFF'), least=0.9)
    return sc


# ------------------------------------------------------------------ squash
COURT_L, COURT_W, OUT, SERVICE, TIN, CEILING = 9.75, 6.40, 4.57, 1.78, 0.48, 5.6
SHORT = 5.44  # from the front wall to the short line


def squash_court(sc, v, d, s):
    """A squash court seen through its glass right wall: the front wall with the red out line, service line and tin, the left wall with
    its falling out line, a wooden floor and the ceiling. The player is [d] metres from the front wall and [s] from the left one.
    The boards and lines of the floor end at the right wall, whose foot runs through the picture, and no wall ends in the air."""
    def P(front, left, z=0.0):
        return d - front, left - s, z

    back, beyond = 12.0, 11.0  # how far the court runs out of the picture behind the player, and the front wall past the right one
    assert v.at(*P(0, beyond))[0] > 480 and v.at(*P(back, 0))[0] < 120, 'a wall ends in the picture'
    wood, left_wall, front_wall = ('#E3BF8A', '#6A5341'), ('#CBD7DC', '#4B5060'), ('#E2EAEC', '#5A5C68')
    for surface in (wood, left_wall, front_wall):
        check_ink(surface)
    # The ground outside the court, one colour down to the bottom of the picture.
    sc.add(box(X0, -2, X1, VH + 2), *pair(('#8FA6B0', '#35424D')))
    court_ = v.area(P(0, 0), P(0, COURT_W), P(back, COURT_W), P(back, 0))
    assert court_.bounds[3] <= LOWEST and v.at(*P(back, COURT_W))[0] < 100, 'the floor stops in the picture'
    sc.add(court_, *pair(wood))
    sc.add(unary_union([v.line(P(0, a), P(back, a), 0, 0.5) for a in [i * 0.8 for i in range(1, 8)]]).intersection(court_), *pair(('#CFA468', '#594537')))
    corner, high = v.at(*P(0, 0)), v.at(*P(0, 0, 9))
    sc.add(Polygon([v.at(*P(back, 0)), corner, high, (high[0], -2), (X0, -2), (X0, v.at(*P(back, 0))[1])]), *pair(left_wall))
    end = v.at(*P(0, beyond))
    assert end[1] <= LOWEST, 'the front wall reaches the bottom of the picture'
    sc.add(Polygon([corner, end, (X1, end[1]), (X1, -2), (corner[0], -2)]), *pair(front_wall))
    # The ceiling: one plane over both walls, so that no wall runs up behind a map.
    rows = [v.at(*P(back, 0, CEILING)), v.at(*P(0, 0, CEILING)), v.at(*P(0, beyond, CEILING))]
    sc.add(Polygon([(X0, -2), (X0, rows[0][1])] + rows + [(X1, rows[2][1]), (X1, -2)]), *pair(('#A9BBC4', '#3E434A')))
    red = ('#D9483B', '#E0604F')
    sc.add(v.area(P(0, 0), P(0, COURT_W), P(0, COURT_W, TIN), P(0, 0, TIN)), *pair(('#AFBFC7', '#54565B')))
    lines = [v.line(P(0, 0, z), P(0, COURT_W, z), 0.05, 1.0) for z in (TIN, SERVICE, OUT)]
    lines += [v.line(P(0, 0, OUT), P(COURT_L, 0, 2.13), 0.05, 1.0)]
    half = COURT_W / 2
    lines += [v.line(P(SHORT, 0), P(SHORT, COURT_W), 0.05, 1.0), v.line(P(SHORT, half), P(COURT_L, half), 0.05, 1.0)]
    for side, box_ in ((0, 1.6), (COURT_W, COURT_W - 1.6)):
        lines += [v.line(P(SHORT, box_), P(SHORT + 1.6, box_), 0.05, 1.0), v.line(P(SHORT + 1.6, side), P(SHORT + 1.6, box_), 0.05, 1.0)]
    sc.add(unary_union(lines), *pair(red))
    assert unary_union(lines[4:]).difference(court_.buffer(1.5)).is_empty, 'a line of the floor runs past the wall'
    # The glass wall that the viewer looks through: its foot, its corner post at the front wall and its top rail.
    glass = [v.line(P(0, COURT_W), P(back, COURT_W), 0.05, 1.2), v.line(P(0, COURT_W), P(0, COURT_W, CEILING), 0.05, 1.0)]
    sc.addp(unary_union(glass), 'rail', 0.85)
    return lambda front, left, z: v.at(*P(front, left, z))


def squash(k):
    sc = IndoorScene('Squash: a lunge in a closed white court, the small dark ball on its way to the front wall', k)
    x, gy, h = 285, 190, 50
    m = h / TALL
    at = squash_court(sc, View(x, gy, m, 17, 20), 4.6, 5.2)
    sc.foreground()
    f = lunger(x, gy, h)
    player(sc, f)
    add_strung(sc, strung(f.body.hands[0], 84, m, 0.685, 0.24, 0.2), 'accent')
    ball(sc, at(1.2, 4.2, 1.05), m, 0.04, ('#0B3550', '#05223B'), least=1.2)
    return sc


RACKET = {'tennis': tennis, 'padel': padel, 'pickleball': pickleball, 'badminton': badminton,
          'table_tennis': table_tennis, 'squash': squash}
