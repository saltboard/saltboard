# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""The lie of the land, drawn by hand as control points: coast, marina, lakes, beach, piers, the main roads with the
motorway, and the large parks."""
import math
import random

import numpy as np
from shapely import affinity
from shapely.geometry import LineString, Point, Polygon, box
from shapely.ops import polygonize, unary_union

from shapes import Noise, blob, lines, polys, spline

SEED = 455
R = random.Random(SEED)
HALF = 3900  # half the side of the square that is drawn; make.py cuts out what the pictures need
DOMAIN = box(-HALF, -HALF, HALF, HALF)

COAST = [(-4300, -3080), (-3800, -2900), (-3300, -2580), (-2850, -2440), (-2480, -2470), (-2180, -2590),
         (-1960, -2480), (-1840, -2210), (-1560, -1890), (-1000, -1500), (-300, -1090), (400, -720), (980, -350),
         (1290, -60), (1700, 330), (2040, 830), (2330, 1330), (2600, 1690), (2920, 1880), (3130, 2160),
         (3110, 2560), (3240, 3050), (3560, 3500), (4100, 3900), (4400, 4300)]
def rough(line):
    """Uneven shore: calm along the beach, rocky at the two headlands."""
    n1, n2, n3 = Noise(1), Noise(2), Noise(3)
    c = np.array(line.coords); t = np.gradient(c, axis=0); t /= np.linalg.norm(t, axis=1)[:, None]
    s = np.arange(len(c)) * (line.length / (len(c) - 1)); out = []
    for p, d, q in zip(c, t, s):
        h = max(math.exp(-(((p[0] + 2250) / 330) ** 2)), math.exp(-(((p[1] - 2250) / 420) ** 2)))
        a = 27 * n1(q / 430) + (5 + 13 * h) * n2(q / 95) + (1 + 9 * h) * n3(q / 34)
        out.append((p[0] - d[1] * a, p[1] + d[0] * a))
    return LineString(out)
coast = rough(spline(COAST, 12))
sea = Polygon(list(coast.coords) + [(5200, 4300), (5200, -5200), (-4300, -5200)]).buffer(0)

# marina: centreline with half width along it
MARINA = [(1500, -190, 62), (1340, 0, 52), (1130, 175, 56), (770, 415, 66), (280, 560, 60), (-240, 520, 78),
          (-560, 350, 60), (-800, 300, 66), (-960, 370, 74)]
_c = spline([m[:2] for m in MARINA], 10)
_s = [_c.project(Point(m[:2])) for m in MARINA]
nb = Noise(7)
arm = unary_union([Point(_c.interpolate(d)).buffer(float(np.interp(d, _s, [m[2] for m in MARINA])) + 5 * nb(d / 120))
                   for d in np.arange(0, _c.length + 1, 6)]).simplify(1.2)
def rect(cx, cy, w, h, rot): return affinity.rotate(box(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), rot)
basinN = rect(905, 510, 190, 210, -33).buffer(-14).buffer(14)
basinS = Polygon([(-235, 520), (-190, 372), (-120, 338), (15, 352), (62, 395), (70, 540)]).buffer(-22).buffer(22)
basinH = blob(-935, 292, 88, 100, 20, 14, .12, 7)
marina = unary_union([arm, basinN, basinS, basinH]).buffer(6).buffer(-6)
marina = max(polys(marina.buffer(14).buffer(-14)), key=lambda p: p.area)

def arm_wall(pts, w): return spline(pts, 8).buffer(w / 2)
breakwaters = unary_union([
    arm_wall([(1262, -70), (1375, -225), (1520, -330), (1700, -352), (1830, -312)], 24),
    arm_wall([(1420, 34), (1540, -10), (1660, -85), (1725, -185)], 22),
    arm_wall([(-2120, -2540), (-2010, -2680), (-1830, -2700), (-1700, -2610)], 16)])
islet = blob(2610, 740, 135, 66, 35, 5, .28)
lake = blob(-890, 905, 175, 78, 24, 12, .2, 10).union(blob(-760, 985, 80, 62, 0, 3)).buffer(12).buffer(-12)
pond1 = blob(-2340, -520, 62, 34, 30, 4); pond2 = blob(-2010, -120, 50, 60, 0, 8); pond3 = blob(1890, 1980, 60, 34, 50, 9)
hill_lake = blob(-2950, 3000, 190, 85, 60, 21, .3, 11)

open_water = unary_union([sea, marina]).difference(breakwaters).difference(islet)
inner_water = unary_union([lake, pond1, pond2, pond3, hill_lake])
water = open_water.union(inner_water)
land = DOMAIN.difference(unary_union([sea, marina]))
land = max(polys(land), key=lambda p: p.area)
mouth_area = Point(1330, 0).buffer(190)     # round quay heads at the outlet
land = land.difference(mouth_area).union(land.buffer(-34).buffer(34).intersection(mouth_area)).buffer(.01)
land = max(polys(land), key=lambda p: p.area)
sea = sea.union(mouth_area.difference(land).difference(marina))
open_water = unary_union([sea, marina]).difference(breakwaters).difference(islet); water = open_water.union(inner_water)

# beach: strip of changing width behind the shore
def beach_strip():
    nw = Noise(11); out = []
    for a, b, w in ((-1800, 1230, 52), (1560, 2600, 40), (-3900, -2650, 34)):
        ps = []
        for k in range(int(coast.length / 12)):
            p = coast.interpolate(k * 12)
            if a <= p.x <= b and p.y < 1800:
                e = min(1, (p.x - a) / 160, (b - p.x) / 160)
                ps.append(p.buffer(max(3, (w + 16 * nw(k / 14)) * e ** .5)))
        out.append(unary_union([x.union(y).convex_hull for x, y in zip(ps, ps[1:])]))
    return unary_union(out).intersection(land).difference(marina.buffer(35)).buffer(-3).buffer(3)
beach = beach_strip()
piers = [arm_wall([(470, -660), (493, -700), (516, -741)], 7), arm_wall([(742, -500), (770, -560)], 9), arm_wall([(905, -400), (934, -462)], 9), arm_wall([(-420, -1130), (-350, -1255), (-290, -1365)], 9), rect(-285, -1372, 62, 20, -61 + 90 - 0),
         arm_wall([(2085, 850), (2190, 800), (2275, 760)], 8), rect(2282, 757, 16, 44, 25)]

# ---------------------------------------------------------------- main roads
A = []  # (class, LineString)
def cut_at(line, at_start, target):
    """Moves one end of a road onto a road it meets, so that both share the junction."""
    c = list(line.coords)
    q = target.interpolate(target.project(Point(c[0] if at_start else c[-1])))
    if at_start: c[0] = (q.x, q.y)
    else: c[-1] = (q.x, q.y)
    return LineString(c)
def road(name, cls, pts, a=None, b=None):
    ln = spline(pts, 12)
    pts = list(pts)
    if a is not None:
        q = a.interpolate(a.project(Point(pts[0]))); pts[0] = (q.x, q.y)
    if b is not None:
        q = b.interpolate(b.project(Point(pts[-1]))); pts[-1] = (q.x, q.y)
    ln = spline(pts, 12)
    A.append((name, cls, ln)); return ln
E = 4100
shore = road("shore", "secondary", [(-E, -2660), (-3650, -2540), (-3280, -2270), (-2760, -2130), (-2300, -2140), (-1960, -1930), (-1640, -1640),
    (-1150, -1310), (-470, -890), (260, -510), (790, -200), (985, 40), (1125, 262), (1330, 540), (1660, 860), (1950, 1330),
    (2210, 1780), (2560, 2130), (2700, 2560), (2880, 3080), (3180, 3480), (3500, E)])
ring = road("ring", "secondary", [(1190, 360), (1090, 660), (720, 760), (300, 800), (-240, 765), (-640, 590), (-900, 575), (-1130, 520),
    (-1230, 330), (-1120, 110), (-880, 40), (-560, 95), (-140, 215), (260, 330), (560, 215), (800, 60), (950, 0)], shore, shore)
moto = spline([(-E, -800), (-3050, -200), (-2150, 600), (-1350, 1290), (-420, 1690), (480, 1800), (1180, 2130), (1700, 2760), (2060, 3400), (2280, E)], 14)
inner = road("inner", "primary", [(-E, -1560), (-3560, -1330), (-3000, -1290), (-2300, -960), (-1720, -330), (-1420, 120), (-1228, 340)], None, ring)
west = road("west", "primary", [(-1190, 450), (-1370, 720), (-1610, 1060), (-1960, 1500), (-2180, 2050), (-2230, 2560), (-2560, 3180), (-2700, E)], ring)
x1 = road("x1", "primary", [(-470, -890), (-590, -560), (-640, -190), (-610, 90), (-508, 370), (-420, 700), (-440, 1180), (-545, 1660), (-690, 2150),
    (-640, 2620), (-790, 3200), (-700, E)], shore)
x2 = road("x2", "secondary", [(260, -510), (150, -220), (110, 60), (195, 310), (262, 560), (300, 800), (440, 1240), (560, 1810), (760, 2330), (690, 2900),
    (860, 3400), (800, E)], shore)
x3 = road("x3", "tertiary", [(560, 215), (625, 460), (700, 762), (890, 1050), (1010, 1330)], ring, None)
i1 = road("i1", "secondary", [(-1610, 1060), (-1180, 1130), (-440, 1190), (400, 1140), (1010, 1330), (1420, 1330), (1950, 1330)], west, shore)
i3 = road("i3", "tertiary", [(-2990, -1700), (-2350, -1560), (-1760, -1090), (-1230, -760), (-640, -430), (130, -130), (560, 60), (800, 60)], None, ring)
s1 = road("s1", "secondary", [(-1960, -1930), (-1990, -1560), (-2230, -1290), (-2300, -960), (-2560, -520), (-2700, 110), (-2900, 800), (-2760, 1450), (-2180, 2050)], shore, west)
s2 = road("s2", "tertiary", [(-3010, -2180), (-2920, -1950), (-2990, -1700), (-3000, -1290), (-3260, -800), (-3230, -330), (-3480, 300), (-3330, 1000), (-2830, 1130)], shore, s1)
i4 = road("i4", "secondary", [(-2180, 2050), (-1600, 1980), (-1180, 2180), (-690, 2150), (0, 2360), (760, 2330), (1310, 2540), (1590, 2620), (2050, 2420), (2560, 2130)], west, shore)
i5 = road("i5", "tertiary", [(-2230, 2560), (-1600, 2780), (-760, 3030), (0, 2960), (690, 2900), (1420, 3200), (1950, 3200), (2420, 2950), (2850, 3000)], west, shore)
i6 = road("i6", "tertiary", [(-E, 650), (-3480, 300)], None, s2)
i7 = road("i7", "tertiary", [(-1180, -760 + 20), (-1270, -330), (-1120, 110)], i3, ring)
i8 = road("i8", "tertiary", [(-1150, -1310), (-1330, -1030), (-1230, -760)], shore, i3)
# trim ends that were drawn free
A = [(n, c, (cut_at(cut_at(l, True, s2), False, ring) if n == "i3" else cut_at(l, False, i1) if n == "x3" else l)) for n, c, l in A]

# motorway: two carriageways, two interchanges with ramps
def off(line, d):
    g = line.offset_curve(d); g = max(lines(g), key=lambda q: q.length)
    return g if Point(g.coords[0]).distance(Point(line.coords[0])) < Point(g.coords[-1]).distance(Point(line.coords[0])) else LineString(list(g.coords)[::-1])
motorway = [off(moto, 12), off(moto, -12)]
links = []
def interchange(cross, reach, stand):
    """Diamond: four ramps from the carriageways to the crossing road, curved like slip roads."""
    p = moto.intersection(cross); p = min(getattr(p, "geoms", [p]), key=lambda q: 0)
    s, c = moto.project(p), cross.project(p); ends = []
    side = 1 if Point(cross.interpolate(c + 40)).distance(off(moto, 60)) < Point(cross.interpolate(c - 40)).distance(off(moto, 60)) else -1
    for lr in (1, -1):
        e = cross.interpolate(c + lr * side * stand); ends.append(e)
        for fb in (1, -1):
            r = reach * R.uniform(.85, 1.15)
            a = off(moto, lr * 17)
            a0_ = off(moto, lr * 12)
            pts = [g_.interpolate(g_.project(moto.interpolate(s + fb * r * k))) for g_, k in ((a0_, 1), (a, .78))]
            b = off(moto, lr * 42); m = b.interpolate(b.project(moto.interpolate(s + fb * r * .42)))
            links.append(spline([(pts[0].x, pts[0].y), (pts[1].x, pts[1].y), (m.x, m.y), (e.x, e.y)], 10))
    return ends
ramp_ends = interchange(x1, 420, 78) + interchange(west, 400, 82) + interchange(i4, 380, 74)

# ---------------------------------------------------------------- green areas drawn by hand
def face_of(pt, net):
    return next(f for f in polygonize(unary_union(net)) if f.contains(Point(pt)))
moto_strip = moto.buffer(44).union(unary_union(links).buffer(16))
for l in links: moto_strip = moto_strip.union(Polygon(list(l.coords)).buffer(6).intersection(moto.buffer(80)))
net0 = [l for _, _, l in A] + [moto, DOMAIN.exterior, land.boundary]
golf = face_of((-2150, -400), net0).difference(moto_strip)
golf = golf.buffer(-20).intersection(Polygon(spline([(-2640, -560), (-2330, -900), (-1980, -560), (-1750, -260), (-1560, 60), (-1500, 330), (-1560, 640), (-1770, 820), (-2090, 540), (-2420, 260), (-2640, 0)], 12, True)))
golf = max(polys(golf), key=lambda p: p.area)
lake_park = face_of((-890, 760), net0).buffer(-9).intersection(Polygon(spline([(-1230, 640), (-900, 610), (-640, 640), (-470, 800), (-480, 1130), (-800, 1130), (-1190, 1085), (-1330, 900)], 12, True)))
lake_park = max(polys(lake_park), key=lambda p: p.area)
head_park = face_of((-1130, 330), net0).buffer(-9).intersection(Polygon(spline([(-1010, 480), (-1200, 480), (-1240, 330), (-1130, 120), (-1010, 130), (-1030, 300)], 12, True)))
head_park = max(polys(head_park.difference(marina.buffer(16))), key=lambda p: p.area)
cape = max(polys(land.intersection(Polygon([(-2560, -2250), (-2360, -2200), (-2050, -2070), (-1750, -2250), (-1900, -2800), (-2700, -2800)]))
    .difference(shore.buffer(12))), key=lambda p: p.area)
hills = Polygon(spline([(-E, 1500), (-3500, 1660), (-3060, 1830), (-2620, 2180), (-2430, 2560), (-2680, 3080), (-2840, 3600), (-2900, E + 200), (-E - 200, E + 200)], 14, True)).intersection(DOMAIN).difference(west.buffer(20)).difference(s1.buffer(14))
hills = max(polys(hills), key=lambda p: p.area)
ne_park = face_of((2350, 1650), net0).buffer(-10).intersection(Polygon(spline([(2190, 1440), (2420, 1560), (2640, 1760), (2960, 1960), (3060, 2250), (2940, 2560), (2700, 2340), (2540, 2070), (2280, 1800)], 12, True))).difference(beach)
ne_park = max(polys(ne_park), key=lambda p: p.area)
pond_park = pond3.buffer(38)
reserved = unary_union([pond_park, golf, lake_park, head_park, cape, hills, ne_park])
