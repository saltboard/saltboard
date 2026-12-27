# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Per-sport scenes (water sports first)."""
import math
from shapely.geometry import Polygon, Point, box, LineString
from shapely.ops import unary_union
from shapely import affinity
from art import *
from figures import rider, along, swimmer, paddler, walker, hiker, road_bike, bike_shadow
from runner import add_runner

L_, D_ = PAL['light'], PAL['dark']

PALM_MIN_SCALE = 0.7  # the smallest a palm or another side prop is drawn in the share image


def deck_paint(sc, shape, deck='deck', rail='rail', stripe=None, thick=2.2, stripe_geom=None):
    """A board seen from the side-ish: a rail band (thickness) under the deck, an optional colour stripe."""
    sc.addp(affinity.translate(shape, 0, thick), rail, 1.0, 1.0)
    sc.addp(shape, deck)
    sc.mark(shape, affinity.translate(shape, 0, thick))
    if stripe is not None and stripe_geom is not None:
        sc.addp(stripe_geom.intersection(shape), stripe)


def surfboard_on(sc, x, y, rot, L=62, W=15, squash=0.42, nose=0.85, tail=0.55, stripe='accent', flip=False,
                 deck='deck', fins=True):
    b = board(L, W, nose=nose, tail=tail, squash=squash)
    st = box(-L * 0.02, -W, L * 0.10, W)  # cross stripe near the middle
    st2 = box(-L / 2, -0.7, L / 2, 0.7)  # stringer
    g = place(b, x, y, rot, flipx=flip)
    stg = place(unary_union([st, st2.intersection(b.buffer(-1.2))]), x, y, rot, flipx=flip)
    if fins:
        fin = Polygon([(-L / 2 + 5, W * squash / 2), (-L / 2 + 9, W * squash / 2), (-L / 2 + 6.5, W * squash / 2 + 4.2),
                       (-L / 2 + 4.6, W * squash / 2 + 3.6)]).buffer(0.5)
        sc.addp(place(fin, x, y + 1.8, rot, flipx=flip), 'rail')
    deck_paint(sc, g, stripe=stripe, stripe_geom=stg)
    return g


def add_rider(sc, g):
    """A rider silhouette (figures.py) in the scene's ink: calm, one colour, no face or detail. Part of the core."""
    sc.figure(g)


def spray(cx, cy, dirx=-1, n=7, spread=26, size=1.0, rise=14, seed=0):
    """Droplets thrown back from a board edge."""
    import random
    r = random.Random(seed)
    g = []
    for i in range(n):
        t = (i + 0.5) / n
        x = cx + dirx * t * spread + r.uniform(-2, 2)
        y = cy - math.sin(t * math.pi * 0.9) * rise + r.uniform(-2, 2)
        g.append(Point(x, y).buffer((1.9 - 1.2 * t) * size, quad_segs=8))
    return unary_union(g)


def boat(x, y, s=1.0, facing=-1):
    """Wake boat seen from the side, bow toward `facing` (-1 = left). (x, y) = stern at the waterline.

    Realistic proportions, about 3.5 rider heights long (a 40-unit rider next to a 148-unit
    hull): a long low hull with a raked bow, a low windscreen, a swim platform at the stern and a low wake tower
    (an arch) over the middle-back.
    """
    # built facing left with the stern at x = 0, waterline y = 0
    hull = Polygon([(0, -11), (-70, -12), (-118, -12.5), (-150, -16), (-134, -4), (-120, 2.5), (-6, 3), (0, -1)])
    hull = hull.buffer(1.0, quad_segs=6).buffer(-0.4, quad_segs=6)
    deck = Polygon([(-10, -11), (-112, -12.2), (-104, -15.5), (-16, -14.2)]).buffer(0.6, quad_segs=6)
    shade = box(-150, -3, 2, 4).intersection(hull)
    stripe = Polygon([(-2, -7.5), (-128, -9.2), (-133, -11.2), (-1, -9.8)]).intersection(hull)
    glass = Polygon([(-100, -14), (-80, -14), (-84, -21), (-94, -21)]).buffer(0.8)
    platform = box(-1, -5.5, 13, -2.5).buffer(0.7, quad_segs=4)
    tower = unary_union([
        stroke([(-30, -14), (-44, -36)], 2.4), stroke([(-74, -14), (-60, -36)], 2.4),
        stroke([(-62, -36.5), (-42, -36.5)], 3.4),
    ])
    parts = dict(hull=hull, shade=shade, stripe=stripe, deck=deck, glass=glass, tower=tower, platform=platform)
    out = {}
    for k, g in parts.items():
        if facing > 0:
            g = affinity.scale(g, -1, 1, origin=(0, 0))
        out[k] = affinity.translate(affinity.scale(g, s, s, origin=(0, 0)), x, y)
    return out


def tower_top(x, y, s=1.0):
    """The tow point on top of `boat`'s tower (facing left), for a boat with its stern at (x, y)."""
    return (x - 52 * s, y - 36.5 * s)


def add_boat(sc, b):
    sc.mark(b['hull'], b['tower'], b['platform'], group='boat')
    sc.addp(b['tower'], 'ink', 0.9, 0.85)
    sc.addp(b['platform'], 'hull_shade')
    sc.addp(b['hull'], 'hull')
    sc.addp(b['shade'], 'hull_shade')
    sc.addp(b['stripe'], 'stripe')
    sc.addp(b['deck'], 'hull_shade')
    sc.addp(b['glass'], 'glass')


def wake_profile(c, base, A, sl=34, sr=90, x0=X0, x1=X1, step=2.0):
    pts = []
    n = int((x1 - x0) / step)
    for i in range(n + 1):
        x = x0 + i * step
        s = sl if x < c else sr
        bump = A * math.exp(-((x - c) / s) ** 2)
        ripple = 1.6 * math.sin(2 * math.pi * x / 70 + 0.8)
        pts.append((x, base - bump - ripple * (1 - bump / A)))
    return pts


# ------------------------------------------------------------------ water sports

def wakesurf():
    sc = Scene('Wakesurf: a wake boat heading left and the board riding the face of its wake')
    add_sky_sea(sc, sun_x=452)
    add_swell(sc, skip=('w3', 'w4'))
    base, c, A = 182, 352, 46
    prof = wake_profile(c, base, A)
    wake = Polygon(prof + [(X1, VH + 2), (X0, VH + 2)])
    sc.add(wake, lin(0, base - A, 0, base + 18, (0, L_['w2'], 1), (0.55, L_['w3'], 1), (1, L_['w4'], 1)),
           lin(0, base - A, 0, base + 18, (0, D_['w1'], 1), (0.55, D_['w3'], 1), (1, D_['w4'], 1)))
    # foamy crest: thick at the peak, thinning down the back; a small curl spilling over the face
    crest = [(p[0], p[1] + 1.2) for p in prof if c - 26 <= p[0] <= c + 58]
    lip = unary_union([stroke(crest[i:i + 2], 5.0 * (1 - i / len(crest)) ** 1.3 + 0.8) for i in range(len(crest) - 1)])
    cy0 = wave_y(prof, c - 24)
    curl = Polygon([(c - 24, cy0 - 1.5), (c - 33, cy0 + 2), (c - 38, cy0 + 8), (c - 31, cy0 + 5), (c - 22, cy0 + 3)]).buffer(1.0)
    sc.addp(unary_union([lip, curl]), 'foam', 0.95, 0.8)
    sc.mark(lip.intersection(box(X0, 0, c + 10, VH)), curl, group='wave')
    # foam texture on the back of the wake
    streaks = unary_union([stroke([(c + 22 + i * 16, wave_y(prof, c + 22 + i * 16) + 7 + i * 2),
                                   (c + 34 + i * 16, wave_y(prof, c + 34 + i * 16) + 8 + i * 2)], 1.4) for i in range(5)])
    sc.addp(streaks, 'foam', 0.6, 0.45)
    # near swell in front
    sc.addp(band(206, 3.6, 120, 1.1), 'w4')
    sc.addp(crest_foam(206, 3.6, 120, 1.1, w=1.5, frac=0.3, lift=0.6), 'foam', 0.6, 0.45)
    # the boat: stern just left of the wake
    b = boat(252, 176, s=1.0, facing=-1)
    add_boat(sc, b)
    sc.addp(unary_union([stroke([(256 + i * 6, 172 + (i % 2) * 2), (262 + i * 6, 172 + (i % 2) * 2)], 1.6) for i in range(5)]),
            'foam', 0.9, 0.7)
    # board on the face, flat on the water and pointing down the line towards the boat
    # (wakesurf is riding the face gently, not launching off it)
    bx = c - 54
    rot = slope_deg(prof, bx)
    by = wave_y(prof, bx) - 1.5
    # nose towards the boat (left), so the fin sits under the tail, away from the boat
    surfboard_on(sc, bx, by, rot, L=48, W=17, nose=0.5, tail=0.3, squash=0.5, flip=True)
    # the surfer, ropeless, facing the boat: upright and relaxed, hips over the feet, knees only slightly bent,
    # feet about shoulder width, arms loose
    ff, bf = along((bx, by), rot, -8.5, -4.5), along((bx, by), rot, 8.5, -4.5)
    mx, my = (ff[0] + bf[0]) / 2, (ff[1] + bf[1]) / 2
    add_rider(sc, rider(hip=(mx + 0.4, my - 17.8), neck=(mx - 0.8, my - 32.6), feet=(ff, bf),
                        hands=((mx - 9.5, my - 18), (mx + 9, my - 17)), h=40, knee_bend=(1, 1),
                        elbow_bend=(1, -1)))
    # a thin foam trail on the surface behind the tail, no spray burst
    trail = [(x, wave_y(prof, x) + 0.8) for x in range(int(bx + 22), int(bx + 44), 2)]
    sc.addp(unary_union([stroke(trail[i:i + 2], 2.2 - 1.2 * i / len(trail)) for i in range(len(trail) - 1)]),
            'foam', 0.9, 0.75)
    return sc



def chop(sc, calm=False):
    if calm:
        add_swell(sc, rows=[('w1', 148, 1.4, 70, 0.3), ('w2', 168, 1.8, 96, 1.7), ('w3', 188, 2.2, 120, 0.9),
                            ('w4', 206, 2.6, 150, 2.4)])
    else:
        add_swell(sc)


def bindings(L, W, squash):
    h = W * squash
    return unary_union([box(-L * 0.24 - 3, -h * 0.55, -L * 0.24 + 3, h * 0.55).buffer(1.2),
                        box(L * 0.24 - 3, -h * 0.55, L * 0.24 + 3, h * 0.55).buffer(1.2)])


def twin_tip(sc, x, y, rot, L=52, W=16, squash=0.5, straps=True):
    b = board(L, W, nose=0.25, tail=0.25, squash=squash)
    g = place(b, x, y, rot)
    stripe = place(box(-L / 2, -W, -L * 0.36, W).union(box(L * 0.36, -W, L / 2, W)), x, y, rot)
    deck_paint(sc, g, deck='deck', stripe='accent', stripe_geom=stripe)
    if straps:
        sc.addp(place(bindings(L, W, squash), x, y - 1.5, rot), 'rail')
    return g


def rooster(cx, cy, dirx=1, scale=1.0, seed=1):
    """Fan of spray behind a board."""
    import random
    r = random.Random(seed)
    g = []
    for i in range(16):
        t = i / 15
        a = math.radians(25 + 50 * t)
        d = (8 + 22 * r.random()) * scale
        g.append(Point(cx + dirx * math.cos(a) * d, cy - math.sin(a) * d * 0.8).buffer((2.4 - 1.4 * d / (30 * scale)) * scale, quad_segs=8))
    return unary_union(g)


def wakeboard():
    sc = Scene('Wakeboard: a boat tows the board, which jumps over the wake')
    add_sky_sea(sc, sun_x=452)
    chop(sc)
    b = boat(214, 168, s=0.82, facing=-1)
    # the wake: two foam ridges spreading from the stern in a V (the far one higher, the near one lower)
    for k, (dy, x_end) in enumerate(((-7, 430), (9, 470))):
        pts = [(x, 168 + dy * (x - 216) / (x_end - 216) + 1.4 * math.sin(x / 9)) for x in range(216, x_end, 2)]
        sc.addp(unary_union([stroke(pts[i:i + 2], 3.4 * (1 - i / len(pts)) + 0.6) for i in range(len(pts) - 1)]),
                'foam', 0.9, 0.7)
    add_boat(sc, b)
    tow = tower_top(214, 168, 0.82)
    handle = (354, 104)
    sc.addp(stroke([tow, handle], 1.1), 'ink', 0.9, 0.85)
    sc.mark_line(tow, handle)
    sc.addp(stroke([(handle[0] - 1, handle[1] - 4.5), (handle[0] + 1, handle[1] + 4.5)], 2.2), 'ink')
    # board in the air, nose up, a shadow on the water, spray from the take-off
    twin_tip(sc, 370, 118, -16, L=54, W=17)
    # the rider in the air over the wake, both hands on the handle, leaning back from the rope
    ff, bf = along((370, 118), -16, -9, -6), along((370, 118), -16, 9, -6)
    mx, my = (ff[0] + bf[0]) / 2, (ff[1] + bf[1]) / 2
    add_rider(sc, rider(hip=(mx + 4, my - 12), neck=(mx + 4, my - 27), feet=(ff, bf),
                        hands=((handle[0] + 1, handle[1] - 2), (handle[0] + 2, handle[1] + 2)), h=40,
                        knee_bend=(1, 1), elbow_bend=(-1, -1)))
    shadow = affinity.scale(Point(372, 168).buffer(18, quad_segs=16), 1, 0.16)
    sc.addp(shadow, 'w4', 0.5, 0.6)
    sc.mark(shadow)
    sc.addp(spray(352, 150, dirx=-1, n=7, spread=22, rise=12, seed=5), 'foam', 0.9, 0.75)
    return sc


def surf():
    sc = Scene('Surf: a curling wave from the right and the board on its face')
    add_sky_sea(sc, sun_x=214, sun_r=26)
    chop(sc)
    face = [(X0, 196), (120, 194), (200, 188), (260, 176), (305, 156), (338, 132), (360, 114), (378, 104),
            (400, 99), (424, 101), (448, 110), (476, 126), (512, 146), (560, 160), (620, 168), (X1, 172)]
    body = Polygon(face + [(X1, VH + 2), (X0, VH + 2)]).buffer(0)
    sc.add(body, lin(0, 98, 0, 210, (0, L_['w1'], 1), (0.45, L_['w3'], 1), (1, L_['w4'], 1)),
           lin(0, 98, 0, 210, (0, D_['w1'], 1), (0.45, D_['w3'], 1), (1, D_['w4'], 1)))
    # tube: a dark crescent hollow under the lip
    cx, cy = 392, 122
    hollow = Point(cx, cy).buffer(16, quad_segs=24).difference(Point(cx + 7, cy + 5).buffer(13, quad_segs=24))
    sc.addp(hollow.intersection(body), 'under', 0.7, 0.85)
    # the lip: foam riding over the crest and pitching down on the left
    lip_pts = [(cx + 19 * math.cos(math.radians(a)), cy - 19 * math.sin(math.radians(a)) + 2) for a in range(-10, 196, 4)]
    n = len(lip_pts)
    lip = unary_union([stroke(lip_pts[i:i + 2], 1.4 + 5.2 * math.sin(math.pi * (i / n) ** 0.8)) for i in range(n - 1)])
    back = [(p[0], p[1] + 1.5) for p in face if 404 <= p[0] <= 470]
    lip = unary_union([lip, unary_union([stroke(back[i:i + 2], 4.5 * (1 - i / len(back)) + 0.5) for i in range(len(back) - 1)])])
    sc.addp(lip, 'foam', 0.95, 0.85)
    sc.mark(hollow.intersection(body), lip, group='wave')
    # face lines
    for k in range(3):
        pts = [(x, wave_y(face, x) + 12 + 9 * k) for x in range(250 + 24 * k, 372, 3)]
        sc.addp(stroke(pts, 1.3), 'foam', 0.4, 0.3)
    bx, by = 312, 160
    surfboard_on(sc, bx, by, -26, L=64, W=16, nose=0.9, tail=0.5, squash=0.45)
    # the surfer crouched on the face, facing the curl, front arm reaching along the wave
    ff, bf = along((bx, by), -26, 9, -4), along((bx, by), -26, -9, -4)
    mx, my = (ff[0] + bf[0]) / 2, (ff[1] + bf[1]) / 2
    add_rider(sc, rider(hip=(mx - 3, my - 13), neck=(mx + 2, my - 27), feet=(ff, bf),
                        hands=((mx + 17, my - 22), (mx - 14, my - 14)), h=40,
                        knee_bend=(-1, -1), elbow_bend=(1, -1)))
    sc.addp(spray(bx + 28, by - 16, dirx=1, n=7, spread=18, rise=12, seed=7), 'foam', 0.95, 0.8)
    sc.addp(band(208, 3.0, 120, 0.4), 'w4')
    return sc


def kite_shape(span=120, depth=30, thick=13):
    """Leading-edge-inflatable kite seen from the front: a crescent."""
    outer = affinity.scale(Point(0, 0).buffer(1, quad_segs=48), span / 2, depth + thick)
    inner = affinity.translate(affinity.scale(Point(0, 0).buffer(1, quad_segs=48), span / 2 - 6, depth + 2), 0, thick)
    k = outer.difference(inner).intersection(box(-span, -depth - thick - 2, span, thick * 0.6))
    return k.buffer(1.2, quad_segs=6).buffer(-0.6)


def kitesurf():
    sc = Scene('Kitesurf: a crescent kite in the sky, lines down to a twin-tip on the chop')
    add_sky_sea(sc, sun_x=470)
    chop(sc)
    kx, ky = 200, 50
    k = place(kite_shape(), kx, ky, -14)
    struts = unary_union([place(box(x - 2.2, -60, x + 2.2, 20), kx, ky, -14) for x in (-34, -12, 12, 34)]).intersection(k)
    lead = place(kite_shape(120, 30, 13).difference(affinity.translate(kite_shape(120, 30, 13), 0, 5)), kx, ky, -14).intersection(k)
    sc.add(k, lin(kx - 60, 0, kx + 60, 0, (0, L_['accent3'], 1), (1, L_['accent'], 1)),
           lin(kx - 60, 0, kx + 60, 0, (0, D_['accent3'], 1), (1, D_['accent'], 1)))
    sc.mark(k, group='kite')
    sc.addp(struts, 'accent2', 0.95)
    sc.addp(lead, 'deck', 0.9, 0.85)
    # lines from both wing tips to the bar
    tipl = place(Point(-57, 4), kx, ky, -14).coords[0]
    tipr = place(Point(57, 4), kx, ky, -14).coords[0]
    bar = (346, 122)
    sc.addp(unary_union([stroke([tipl, bar], 0.9), stroke([tipr, (bar[0] + 2, bar[1])], 0.9)]), 'ink', 0.75, 0.6)
    sc.mark_line(tipl, bar)
    sc.mark_line(tipr, bar)
    sc.addp(stroke([(bar[0] - 7, bar[1] + 1), (bar[0] + 7, bar[1] - 1)], 2.4), 'ink')
    # the rider slightly in the air: board lifted off the chop, its shadow and the take-off spray below
    bx, by, rot = 356, 138, 8
    shadow = affinity.scale(Point(bx + 4, 172).buffer(17, quad_segs=16), 1, 0.16)
    sc.addp(shadow, 'w4', 0.5, 0.6)
    sc.mark(shadow)
    splash = rooster(bx + 22, 170, dirx=1, scale=0.8, seed=2)
    sc.addp(splash, 'foam', 0.95, 0.8)
    sc.mark(splash)
    twin_tip(sc, bx, by, rot, L=50, W=16)
    ff, bf = along((bx, by), rot, -9, -6), along((bx, by), rot, 9, -6)
    mx, my = (ff[0] + bf[0]) / 2, (ff[1] + bf[1]) / 2
    add_rider(sc, rider(hip=(mx + 5, my - 13), neck=(mx + 4, my - 28), feet=(ff, bf),
                        hands=((bar[0] - 2, bar[1] + 1), (bar[0] + 3, bar[1] + 1)), h=40,
                        knee_bend=(1, 1), elbow_bend=(-1, -1)))
    return sc


def windsurf():
    sc = Scene('Windsurf: a board with a mast and a full sail')
    add_sky_sea(sc, sun_x=470)
    chop(sc)
    bx, by = 300, 164
    foot = (bx - 6, by - 3)
    top = (bx - 20, 44)
    clew = (bx + 66, by - 30)
    sail = Polygon([foot, top, (bx + 18, 70), (bx + 50, 104), clew, (bx + 10, by - 10)]).buffer(1.4, quad_segs=6)
    sc.add(sail, lin(bx, 44, bx, by, (0, L_['accent3'], 1), (1, L_['accent'], 1)),
           lin(bx, 44, bx, by, (0, D_['accent3'], 1), (1, D_['accent'], 1)))
    sc.mark(sail)
    panel = Polygon([(bx - 4, 96), (bx + 34, 96), (bx + 50, 104), (bx + 62, by - 34), (bx - 3, by - 20)]).intersection(sail)
    sc.addp(panel, 'accent2', 0.95)
    window = Polygon([(bx - 2, 78), (bx + 22, 82), (bx + 30, 94), (bx + 0, 92)]).buffer(1.2)
    sc.addp(window, 'glass', 0.9)
    battens = unary_union([stroke([(bx - 17 + 3 * i, 62 + 22 * i), (bx + 20 + 14 * i, 72 + 20 * i)], 1.0) for i in range(4)]).intersection(sail)
    sc.addp(battens, 'deck', 0.7, 0.6)
    sc.addp(stroke([foot, top], 2.4), 'ink', 0.95, 0.9)
    sc.addp(stroke([(bx - 8, by - 44), clew], 2.0), 'ink', 0.9, 0.85)  # boom
    surfboard_on(sc, bx + 4, by, -3, L=92, W=20, nose=0.8, tail=0.4, squash=0.42, flip=True)
    sc.addp(spray(bx - 44, by - 2, dirx=-1, n=6, spread=18, rise=8, seed=4), 'foam', 0.9, 0.75)
    # the sailor behind the mast, both hands on the boom, hips out and leaning back against the sail
    boom_y = lambda x: by - 44 + (x - (bx - 8)) * 14 / 74
    feet = ((bx + 16, by - 4.6), (bx + 34, by - 4.0))
    add_rider(sc, rider(hip=(bx + 31, by - 22), neck=(bx + 35, by - 38), feet=feet,
                        hands=((bx + 18, boom_y(bx + 18)), (bx + 32, boom_y(bx + 32))), h=44,
                        knee_bend=(1, 1), elbow_bend=(-1, -1)))
    return sc


def wing_shape():
    """Hand-held inflatable wing: a wide rounded delta with a leading-edge tube."""
    pts = []
    for i in range(41):
        t = i / 40
        a = math.pi * (0.06 + 0.88 * t)
        pts.append((-math.cos(a) * 52, -math.sin(a) * 30))
    body = Polygon(pts + [(30, 10), (0, 26), (-30, 10)]).buffer(2, quad_segs=6)
    tube = LineString(pts).buffer(4.2, quad_segs=8)
    strut = stroke([(0, -30), (0, 22)], 5)
    return body, tube.intersection(body.buffer(3)), strut.intersection(body)


def wingfoil():
    sc = Scene('Wingfoil: the board flies on its foil, the wing held above it')
    add_sky_sea(sc, sun_x=470)
    chop(sc, calm=True)
    bx, by = 316, 144
    body, tube, strut = wing_shape()
    # the rider stands on the flying board facing the nose (right) and holds the wing up and upwind (left)
    ff, bf = (bx + 7, by - 5), (bx - 8, by - 5)
    hip, neck = (bx + 1, by - 23), (bx - 1, by - 38)
    hands = ((bx - 9, by - 50), (bx + 4, by - 52))
    wx, wy, ws = bx - 4, by - 64, 0.72
    sc.add(place(body, wx, wy, -12, ws), lin(wx - 36, 0, wx + 36, 0, (0, L_['accent2'], 1), (1, L_['accent'], 1)),
           lin(wx - 36, 0, wx + 36, 0, (0, D_['accent2'], 1), (1, D_['accent'], 1)))
    sc.mark(place(body, wx, wy, -12, ws))
    sc.addp(place(Polygon([(-18, -10), (-4, -14), (-6, 4), (-20, 6)]).buffer(1.5), wx, wy, -12, ws), 'glass', 0.85)
    sc.addp(place(tube, wx, wy, -12, ws), 'deck', 0.95, 0.9)
    sc.addp(place(strut, wx, wy, -12, ws), 'accent3', 0.95)
    # the foil under the board (a real mast is 75-100 cm, about half the rider's height)
    add_foil(sc, bx - 6, by, surface=158)
    surfboard_on(sc, bx, by, -3, L=56, W=20, nose=0.5, tail=0.2, squash=0.48, fins=False)
    add_rider(sc, rider(hip=hip, neck=neck, feet=(ff, bf), hands=hands, h=40, knee_bend=(-1, -1),
                        elbow_bend=(1, -1)))
    return sc


def add_foil(sc, mx, by, surface, h=40.0, nose=1):
    """A hydrofoil under a board flying at `by`: the mast (about half the rider's height, 0.5 h = 90 cm) from the
    board's underside, a little behind its middle, down to a fuselage with the big front wing towards the nose and
    the small stabiliser at the back; the part under the `surface` row is washed over by the water. Spray where the
    mast cuts the surface and a thin trail behind it. nose: +1 = the board travels right."""
    k = h / 40.0
    bottom = by + 2 + 0.5 * h
    mast = stroke([(mx, by + 2), (mx + 1.2 * k, bottom)], 2.6 * k)
    fus = stroke([(mx - nose * 20 * k, bottom + 0.2), (mx + nose * 16 * k, bottom + 0.8)], 2.2 * k)
    fw = affinity.scale(Point(mx + nose * 11 * k, bottom + 1.4).buffer(8 * k, quad_segs=16), 1.35, 0.3)
    bw = affinity.scale(Point(mx - nose * 18 * k, bottom).buffer(5 * k, quad_segs=16), 1.25, 0.3)
    foil = unary_union([mast, fus, fw, bw])
    sc.addp(foil, 'rail', 0.95, 1.0)
    sc.mark(foil)
    sc.addp(box(X0, surface + 2, X1, VH + 2).intersection(foil.buffer(2)), 'w3', 0.55, 0.6)
    sc.addp(spray(mx - nose * 2, surface - 2, dirx=-nose, n=6, spread=18, rise=9, seed=8), 'foam', 0.9, 0.75)
    sc.addp(stroke([(mx - nose * 34 * k, surface + 2), (mx + nose * 2, surface - 1)], 1.6), 'foam', 0.9, 0.75)


def foil():
    sc = Scene('Foil (surf foil, e-foil): a rider flying on a foil board above the water, no wing or kite')
    add_sky_sea(sc, sun_x=452)
    chop(sc, calm=True)
    bx, by = 300, 146
    add_foil(sc, bx - 3, by, surface=166)
    # a short foil board, nose to the right, no fins (the foil is its fin)
    surfboard_on(sc, bx, by, -4, L=32, W=14, nose=0.55, tail=0.15, squash=0.42, fins=False, stripe="accent3")
    # surf stance: front foot over the mast, back foot over the tail, knees bent, arms out for balance
    ff, bf = along((bx, by), -4, 6.5, -3.6), along((bx, by), -4, -8.5, -3.6)
    mx, my = (ff[0] + bf[0]) / 2, (ff[1] + bf[1]) / 2
    add_rider(sc, rider(hip=(mx - 1.0, my - 16.4), neck=(mx + 2.4, my - 30.6), feet=(ff, bf),
                        hands=((mx + 15.5, my - 22.5), (mx - 14.5, my - 20.5)), h=40,
                        knee_bend=(-1, -1), elbow_bend=(1, -1)))
    return sc


def sup():
    sc = Scene('SUP: a long board on calm water and a paddle with its blade in the water')
    add_sky_sea(sc, sun_x=440, sun_r=34)
    chop(sc, calm=True)
    bx, by = 290, 166
    # the board: nose to the right, the fin under the tail (left)
    surfboard_on(sc, bx, by, 1, L=124, W=22, nose=0.7, tail=0.3, squash=0.36, stripe='accent')
    # deck pad
    sc.addp(place(box(-18, -3.4, 14, 3.4).buffer(1.2), bx - 4, by - 0.6, 1), 'accent2', 0.95)
    # the paddler stands on the pad; the paddle is about the rider's height plus a hand, its blade angled forward
    body, shaft, grip, blade_c, ang = paddler(bx - 4, by - 4, 50)
    blade = place(affinity.scale(Point(0, 0).buffer(1, quad_segs=24), 4.6, 11), blade_c[0], blade_c[1], -ang - 8)
    sc.addp(stroke(list(shaft.coords), 2.2), 'ink', 0.95, 0.9)
    sc.addp(stroke([(grip[0] - 5, grip[1] - 0.8), (grip[0] + 5, grip[1] + 0.8)], 2.8), 'ink', 0.95, 0.9)
    sc.addp(blade, 'accent')
    sc.addp(box(X0, 181, X1, VH + 2).intersection(blade.buffer(1)), 'w3', 0.6, 0.6)
    sc.addp(unary_union([LineString([(blade_c[0] - r, 181), (blade_c[0] + r, 181)]).buffer(0.8) for r in (8, 14)]),
            'foam', 0.8, 0.6)
    add_rider(sc, body)
    return sc


def waterski():
    sc = Scene('Waterski: a pair of skis on a towline, spraying a rooster tail')
    add_sky_sea(sc, sun_x=470)
    chop(sc)
    # small boat far off on the left
    b = boat(170, 150, s=0.5, facing=-1)
    add_boat(sc, b)
    handle = (338, 137)
    sc.addp(stroke([tower_top(170, 150, 0.5), handle], 1.0), 'ink', 0.85, 0.75)
    sc.mark_line(tower_top(170, 150, 0.5), handle)
    sc.addp(stroke([(handle[0] - 1, handle[1] - 5), (handle[0] + 1, handle[1] + 5)], 2.4), 'ink')
    for k, (dx, dy) in enumerate(((14, -6), (0, 0))):
        x0, y0 = 290 + dx, 168 + dy
        pts = [(x0 + 76 - t, y0 - 0.06 * (76 - t)) for t in range(0, 68, 2)] + \
              [(x0 + 8 - 8 * math.sin(a), y0 - 3.5 - 5 * (1 - math.cos(a))) for a in [i * math.pi / 16 for i in range(9)]]
        pts = pts[::-1]
        ski = stroke(pts, 4.2)
        sc.mark(ski)
        sc.addp(affinity.translate(ski, 0, 1.6), 'rail')
        sc.addp(ski, 'accent' if k else 'accent3')
        sc.addp(box(x0 + 34, y0 - 7, x0 + 44, y0 - 3).buffer(1.0), 'rail')
    splash = spray(368, 164, dirx=1, n=9, spread=30, rise=13, size=1.2, seed=6)
    sc.addp(splash, 'foam', 0.95, 0.8)
    sc.mark(splash)
    # the skier: a foot in each binding, leaning back against the pull, arms nearly straight, handle at the hips
    ff, bf = (329, 160), (343, 154)
    add_rider(sc, rider(hip=(348, 139), neck=(354, 124), feet=(ff, bf),
                        hands=((handle[0] + 1, handle[1] - 1.5), (handle[0] + 1.5, handle[1] + 2)), h=42,
                        knee_bend=(1, 1), elbow_bend=(-1, -1)))
    return sc



# ------------------------------------------------------------------ other sports (phase 2)

def ground(sc, y=150, key='sand'):
    sc.add(box(X0, y, X1, VH + 2), lin(0, y, 0, VH, *L_[key]), lin(0, y, 0, VH, *D_[key]))


def hills(sc, rows):
    for key, y, amp, lam, ph in rows:
        pts = [(x, y - amp * (0.5 + 0.5 * math.sin(2 * math.pi * x / lam + ph)) ** 1.6) for x in range(X0, X1 + 1, 4)]
        sc.addp(Polygon(pts + [(X1, VH + 2), (X0, VH + 2)]), key)


def palm(sc, x, y, s=1.0, lean=8):
    with sc.part('Prop', min_scale=PALM_MIN_SCALE):
        _palm(sc, x, y, s, lean)


def _palm(sc, x, y, s, lean):
    top = (x + lean * s * 2.2, y - 64 * s)
    trunk = unary_union([stroke([(x + lean * s * 2.2 * t ** 1.5, y - 64 * s * t), (x + lean * s * 2.2 * (t + 0.1) ** 1.5, y - 64 * s * (t + 0.1))],
                               (5.5 - 2.5 * t) * s) for t in [i / 10 for i in range(10)]])
    sc.addp(trunk, 'trunk')
    fronds = []
    for a, ln, droop in ((160, 40, 14), (130, 34, 10), (95, 26, 4), (55, 34, 10), (20, 40, 14), (-10, 30, 16)):
        r = math.radians(a)
        pts = []
        for i in range(13):
            t = i / 12
            pts.append((top[0] + math.cos(r) * ln * s * t, top[1] - math.sin(r) * ln * s * t + droop * s * t * t))
        fronds.append(unary_union([stroke(pts[i:i + 2], (6.5 * math.sin(math.pi * (0.15 + 0.85 * i / 12)) + 1) * s) for i in range(12)]))
    sc.addp(unary_union(fronds), 'palm')
    sc.addp(unary_union([Point(top[0] + dx * s, top[1] + 3 * s).buffer(2.6 * s) for dx in (-3, 2)]), 'trunk')


def run():
    sc = Scene('Run: a coastal road bending away to the sunset, palms along the side')
    add_sky_sea(sc, sun_x=RUN_SUN_X, sun_r=28)
    ground(sc, 136)
    sc.addp(stroke([(X0, 136), (X1, 136)], 2.0), 'foam', 0.9, 0.7)
    road = run_road(sc)
    palm(sc, 128, 178, 1.0, lean=-8)
    palm(sc, 372, 152, 0.75, lean=8)
    add_runner(sc, road, *RUN_RUNNER)
    return sc


# The trail runner, facing left down the path: feet (x, y), height, facing. He stands where the path is flat enough for
# both feet to be clear of its edges (`art.check_feet`).
TRAIL_RUNNER = (246, 198.5, 40, -1)


def trail_path():
    """The trail-run path: an S winding down from the hills to y 196, then a tail out through the left edge at y 205,
    at most 12 wide, so it stays above the scene's bottom row (check_bottom_row)."""
    n = 40
    t0 = 0.76
    pts = [(300 + 70 * math.sin(t * 5.2) * (t ** 0.8), 132 + 84 * t) for t in [t0 * i / n for i in range(n + 1)]]
    (ax, ay), (bx, by) = pts[-2], pts[-1]
    ln = math.hypot(bx - ax, by - ay)
    c1 = (bx + 22 * (bx - ax) / ln, by + 22 * (by - ay) / ln)
    tail = []
    for i in range(1, 13):
        u = i / 12
        a, b, c, d = (1 - u) ** 3, 3 * u * (1 - u) ** 2, 3 * u * u * (1 - u), u ** 3
        tail.append((a * bx + b * c1[0] + c * 160 + d * 110, a * by + b * c1[1] + c * 205 + d * 205))
    pts += tail + [(X0, 205)]
    m = len(pts) - 1
    return unary_union([stroke(pts[i:i + 2], min(1.2 + 16 * (t0 * i / n) ** 1.4, 12)) for i in range(m)])


def trail():
    sc = Scene('Trail run: a dirt trail winding over green hills')
    add_sky_sea(sc, sun_x=440, sun_r=26, glint=False)
    hills(sc, [('hill1', 136, 22, 230, 0.2), ('hill2', 168, 26, 300, 2.4), ('hill3', 200, 20, 260, 4.1)])
    path = trail_path()
    sc.addp(path, 'path')
    add_runner(sc, path, *TRAIL_RUNNER)
    return sc


def walk():
    sc = Scene('Walk: a beach path along the water with a palm')
    add_sky_sea(sc, sun_x=458)
    add_swell(sc, rows=[('w1', 146, 2.0, 70, 0.3)])
    sc.add(Polygon(wave_pts(166, 3, 160, 0.5) + [(X1, VH + 2), (X0, VH + 2)]), lin(0, 160, 0, VH, *L_['sand']), lin(0, 160, 0, VH, *D_['sand']))
    sc.addp(stroke(wave_pts(166, 3, 160, 0.5), 2.2), 'foam', 0.9, 0.7)
    # footprints across the sand
    prints = []
    for i in range(9):
        x = 200 + i * 26
        y = 196 - i * 2.2 + (4 if i % 2 else -2)
        prints.append(affinity.rotate(affinity.scale(Point(x, y).buffer(2.6, quad_segs=10), 1.7, 0.9), -6, origin=(x, y)))
    sc.addp(unary_union(prints), 'path', 0.7, 0.9)
    palm(sc, 150, 186, 1.1, lean=7)
    add_rider(sc, walker(422, 178, 44))
    return sc


def summit_flag(sc):
    """The flag on the summit of the hike scenes: left out where the pill or the edge would cover it."""
    with sc.part('Landmark'):
        sc.addp(stroke([(318, 64), (318, 50)], 1.6), 'ink', 0.9, 0.85)
        sc.addp(Polygon([(318.8, 50), (331, 54), (318.8, 58)]).buffer(0.6), 'accent')


HIKER = (326, 190, 42)  # the hiker's feet (x, y) and height, in every setting


def hike():
    sc = Scene('Hike: snow-capped peaks, a zigzag trail and a flag on the summit')
    add_sky_sea(sc, sun_x=212, sun_r=24, glint=False)
    peaks = [(120, 124), (210, 82), (262, 108), (318, 64), (392, 114), (450, 92), (540, 124)]
    mtn = Polygon([(X0, 126)] + peaks + [(X1, 126), (X1, VH + 2), (X0, VH + 2)])
    sc.addp(mtn, 'mtn')
    shade = Polygon([(318, 64), (392, 114), (340, 126), (300, 126)]).union(Polygon([(210, 82), (262, 108), (230, 126), (200, 126)]))
    sc.addp(shade.intersection(mtn), 'mtn2')
    caps = unary_union([Polygon([(318, 64), (332, 76), (324, 74), (316, 82), (308, 75), (302, 78)]),
                        Polygon([(210, 82), (222, 92), (214, 90), (208, 96), (200, 90)])]).buffer(0.8)
    sc.addp(caps, 'snow', 0.95, 0.9)
    summit_flag(sc)
    hills(sc, [('hill2', 168, 20, 280, 1.3), ('hill3', 200, 16, 240, 3.0)])
    zz = [(300, 210), (352, 194), (290, 182), (336, 170), (300, 160)]
    sc.addp(unary_union([stroke(zz[i:i + 2], 4.2 - i * 0.6) for i in range(4)]), 'path')
    body, pole = hiker(*HIKER, facing=-1)
    sc.addp(pole, 'ink', 0.9, 0.85)
    add_rider(sc, body)
    return sc


def pool():
    sc = Scene('Pool swim: lanes with float ropes under a sunset sky')
    add_sky_sea(sc, sun_x=458, glint=False)
    sc.addp(box(X0, HORIZON - 4, X1, HORIZON + 1), 'tile', 1.0, 1.0)
    sc.add(box(X0, HORIZON + 1, X1, VH + 2), lin(0, HORIZON, 0, VH, (0, L_['w1'], 1), (1, L_['w3'], 1)),
           lin(0, HORIZON, 0, VH, (0, D_['w1'], 1), (1, D_['w4'], 1)))
    for k, y in enumerate((140, 162, 192)):
        r = 2 + k * 1.4
        floats_a, floats_b = [], []
        for i, x in enumerate(range(X0, X1, int(10 + k * 6))):
            (floats_a if (i // 3) % 2 else floats_b).append(affinity.scale(Point(x, y).buffer(r, quad_segs=8), 1.5, 1))
        sc.addp(unary_union(floats_a), 'accent')
        sc.addp(unary_union(floats_b), 'deck')
    for k in range(4):
        y = 150 + 12 * k + (8 if k > 1 else 0)
        sc.addp(crest_foam(y, 1.4, 50 + 10 * k, k * 1.3, w=1.2, frac=0.4), 'foam', 0.5, 0.35)
    # a freestyle swimmer in the lane between the near ropes, the kick's splash behind
    sc.addp(spray(268, 176, dirx=-1, n=7, spread=16, rise=9, seed=13), 'foam', 0.95, 0.8)
    sc.mark(spray(268, 176, dirx=-1, n=7, spread=16, rise=9, seed=13))
    body, cap = swimmer(314, 178, 1.7)
    add_rider(sc, body)
    sc.addp(cap, 'accent')
    sc.addp(stroke([(272, 179.5), (334, 179.5)], 1.6), 'foam', 0.8, 0.6)
    return sc


def open_water():
    sc = Scene('Open-water swim: calm sea with two orange course buoys and a splash')
    add_sky_sea(sc, sun_x=460)
    add_swell(sc, rows=[('w1', 148, 1.6, 70, 0.3), ('w2', 168, 2.2, 96, 1.7), ('w3', 188, 2.8, 120, 0.9), ('w4', 206, 3.2, 150, 2.4)])
    for x, y, r in ((236, 150, 9), (400, 142, 6)):
        buoy = Point(x, y - r * 0.6).buffer(r, quad_segs=16).intersection(box(x - r - 1, y - 3 * r, x + r + 1, y + 1))
        with sc.part('Prop'):
            sc.addp(buoy, 'accent')
            sc.addp(box(x - r, y - r * 0.9, x + r, y - r * 0.5).intersection(buoy), 'deck', 0.95, 0.9)
            sc.addp(stroke([(x - r * 1.6, y + 1.5), (x + r * 1.6, y + 1.5)], 1.4), 'foam', 0.8, 0.6)
    # a freestyle swimmer heading for the far buoy: head and cap, the back at the surface, an arm recovering,
    # the kick's splash behind
    sc.addp(spray(290, 177, dirx=-1, n=7, spread=14, rise=8, seed=12), 'foam', 0.95, 0.8)
    sc.mark(spray(290, 177, dirx=-1, n=7, spread=14, rise=8, seed=12))
    sc.addp(stroke([(286, 180), (338, 180)], 1.8), 'foam', 0.9, 0.7)
    body, cap = swimmer(326, 179, 1.4)
    add_rider(sc, body)
    sc.addp(cap, 'accent')
    sc.addp(stroke([(334, 180.5), (346, 180.5)], 1.6), 'foam', 0.9, 0.7)
    return sc


def add_bike(sc, b):
    """Paints a `road_bike` (figures.py): frame in the accent, wheels and parts in ink, then the rider."""
    sc.addp(b['wheels'], 'ink', 0.95, 0.9)
    sc.addp(b['frame'], 'accent')
    sc.mark(b['wheels'], b['frame'])
    sc.addp(b['parts'], 'ink', 0.95, 0.9)
    add_rider(sc, b['rider'])


def bike():
    sc = Scene('Cycling: a road bike on a coastal road at sunset')
    add_sky_sea(sc, sun_x=212)
    ground(sc, 150)
    sc.addp(box(X0, 168, X1, 184), 'road')
    sc.addp(unary_union([stroke([(x, 176), (x + 14, 176)], 2.2) for x in range(X0, X1, 34)]), 'dash', 0.9)
    sc.shadow(bike_shadow(278, 180, 15))
    add_bike(sc, road_bike(278, 180, 15))
    palm(sc, 430, 166, 0.9, lean=6)
    return sc


def strength():
    sc = Scene('Strength: a kettlebell and a dumbbell on the beach')
    add_sky_sea(sc, sun_x=196)
    add_swell(sc, rows=[('w1', 146, 2.0, 70, 0.3)])
    sc.add(Polygon(wave_pts(160, 2.4, 170, 0.5) + [(X1, VH + 2), (X0, VH + 2)]), lin(0, 156, 0, VH, *L_['sand']), lin(0, 156, 0, VH, *D_['sand']))
    sc.addp(stroke(wave_pts(160, 2.4, 170, 0.5), 2.0), 'foam', 0.9, 0.7)
    # kettlebell
    kx, ky = 262, 176
    bell = Point(kx, ky).buffer(19, quad_segs=24).intersection(box(kx - 30, ky - 30, kx + 30, ky + 16))
    handle = Point(kx, ky - 20).buffer(13, quad_segs=24).difference(Point(kx, ky - 20).buffer(7.5, quad_segs=24)).difference(box(kx - 30, ky - 16, kx + 30, ky + 30))
    sc.addp(unary_union([bell, handle]).buffer(0.4), 'ink', 0.92, 0.85)
    sc.mark(bell, handle)
    sc.addp(affinity.scale(Point(kx - 6, ky - 5).buffer(4, quad_segs=12), 0.8, 1.4), 'deck', 0.35, 0.25)
    sc.addp(affinity.scale(Point(kx, ky + 17).buffer(22, quad_segs=16), 1, 0.12), 'sand2', 1.0, 1.0)
    # dumbbell
    dx, dy = 352, 186
    bar = stroke([(dx - 26, dy), (dx + 26, dy)], 3.2)
    plates = unary_union([box(dx + s * 14 - 4, dy - 11, dx + s * 14 + 4, dy + 11).buffer(2) for s in (-1, 1)] +
                         [box(dx + s * 21 - 3, dy - 8, dx + s * 21 + 3, dy + 8).buffer(1.5) for s in (-1, 1)])
    sc.addp(bar, 'ink', 0.92, 0.85)
    sc.addp(plates, 'accent')
    sc.mark(plates)
    palm(sc, 438, 178, 0.9, lean=8)
    return sc


def cardio():
    sc = Scene('Indoor cardio: a heartbeat line over the sunset and the sea')
    add_sky_sea(sc, sun_x=300, sun_r=30)
    add_swell(sc)
    y = 106
    pts = [(X0, y), (236, y), (250, y - 5), (262, y + 4), (276, y - 24), (292, y + 14), (304, y - 6), (316, y), (X1, y)]
    sc.addp(stroke(pts, 3.2), 'accent3', 0.95)
    sc.mark(box(236, y - 26, 316, y + 16))
    heart = unary_union([Point(-4.4, -2).buffer(5, quad_segs=12), Point(4.4, -2).buffer(5, quad_segs=12),
                         Polygon([(-9.2, -0.5), (9.2, -0.5), (0, 10)])])
    sc.addp(place(heart, 356, y, 0, 1.2), 'accent3')
    sc.mark(place(heart, 356, y, 0, 1.2))
    return sc


SCENES = {'wakesurf': wakesurf, 'wakeboard': wakeboard, 'surf': surf, 'kitesurf': kitesurf, 'windsurf': windsurf,
          'wingfoil': wingfoil, 'foil': foil, 'sup': sup, 'waterski': waterski,
          'run': run, 'trail': trail, 'walk': walk, 'hike': hike, 'pool': pool, 'open_water': open_water, 'bike': bike,
          'strength': strength, 'cardio': cardio}
