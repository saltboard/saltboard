# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""What stands on the blocks: buildings by district, greens, pitches, woods, the golf course, and the pontoons."""
import math
import random

import numpy as np
import shapely
from shapely import affinity
from shapely.geometry import LineString, Point, box
from shapely.ops import unary_union
from shapely.strtree import STRtree

from ground import (
    SEED, beach, cape, golf, head_park, hill_lake, hills, inner_water, islet, lake_park, marina, ne_park, piers, pond_park,
    water)
from shapes import blob, polys, spline
from streets import angle, blocks, bridges, park_paths, paths, roads, thin

green, wood, sand, pitch, buildings, residential = [pond_park, lake_park, head_park, cape, ne_park], [], [], [], [], []
CLS_HALF = {"minor": 5.5, "tertiary": 9, "secondary": 9, "primary": 10, "link": 6, "motorway": 14}
road_area = unary_union([l.buffer(CLS_HALF[c]) for c, l in roads])
for k, (p, _) in enumerate([t for t in blocks if t[1] == "park"]): paths += [("path", l) for l in park_paths(p.buffer(-3), inner_water, 40 + k, 2)]
path_area = unary_union([l.buffer(4) for _, l in paths])
taken = unary_union([road_area, path_area])
shapely.prepare(taken)
def rect_at(p, th, w, d): return affinity.translate(affinity.rotate(box(-w / 2, -d / 2, w / 2, d / 2), th, origin=(0, 0), use_radians=True), p[0], p[1])

def rows(area, w, d, gap, rnd, skip=.08, front=4, depth_rows=1):
    """Buildings along the edges of a plot, each parallel to its street."""
    out = []
    for row in range(depth_rows):
        ring_ = area.buffer(-(front + d[1] / 2 + row * (d[1] + 14)), join_style=2)
        for q in polys(ring_):
            b = q.exterior; s = rnd.uniform(0, 12)
            while s < b.length - 4:
                ww, dd = rnd.uniform(*w), rnd.uniform(*d)
                a_, c_ = b.interpolate(s), b.interpolate(min(b.length, s + ww))
                if rnd.random() > skip and a_.distance(c_) > ww * .93:
                    th = math.atan2(c_.y - a_.y, c_.x - a_.x)
                    m = ((a_.x + c_.x) / 2, (a_.y + c_.y) / 2)
                    r = rect_at(m, th, ww, dd)
                    if area.contains(r) and not any(r.distance(o) < 2.5 for o in out[-40:] + out[:6]): out.append(r)
                s += ww + rnd.uniform(*gap)
    return out

def ell(p, th, w, d, rnd):
    r = rect_at(p, th, w, d); k = rnd.random()
    if k < .45:
        q = rect_at((p[0] + rnd.choice((-1, 1)) * w * .32 * math.cos(th) - d * .75 * math.sin(th), p[1] + w * .3 * math.sin(th) + d * .75 * math.cos(th)), th, w * .34, d * 1.1)
        r = max(polys(unary_union([r, q])), key=lambda z: z.area)
    return r

park_n = 0
for i, (b, kind) in enumerate(sorted(blocks, key=lambda t: (round(t[0].centroid.x), round(t[0].centroid.y)))):
    rnd = random.Random(SEED * 7919 + i)
    c = b.representative_point()
    lot = b.difference(taken)
    lot = [p for p in polys(lot.buffer(-2).buffer(1)) if p.area > 250]
    if not lot: continue
    big = max(lot, key=lambda p: p.area); lo, hi = thin(big)
    pick = rnd.random()
    if kind == "verge":
        if pick < .75: (wood if pick < .3 else green).append(big)
        continue
    if kind == "park":
        big = max(polys(b.buffer(-1).difference(road_area)), key=lambda p: p.area); green.append(big)
        for k in range(5):
            w_ = blob(rnd.uniform(*big.bounds[::2]), rnd.uniform(*big.bounds[1::2]), rnd.uniform(24, 60), rnd.uniform(14, 30), rnd.uniform(0, 180), i * 9 + k, .35, 8)
            wood += [p for p in polys(w_.intersection(big.buffer(-6))) if p.area > 200]
        continue
    if kind == "campus":
        th = angle(c.x, c.y, 0); m = big.centroid; f_ = big.buffer(-14); X, Y = math.cos(th), math.sin(th)
        pitch += [q for q in (rect_at((m.x + X * d_, m.y + Y * d_), th + math.pi / 2, 100, 62) for d_ in (-.27 * hi,)) if f_.contains(q)]
        built = []
        for a_, b_, w_, d_ in ((.12, .18, 74, 17), (.12, -.2, 58, 16), (.30, 0, 17, 70), (.02, 0, 40, 30)):
            q = rect_at((m.x + X * a_ * hi - Y * b_ * lo, m.y + Y * a_ * hi + X * b_ * lo), th, w_, d_)
            if f_.contains(q): built.append(q)
        if len(built) < 3: green.append(max(polys(b.buffer(-1).difference(road_area)), key=lambda p: p.area)); continue
        buildings += built; residential.append(b); continue
    if kind != "trade" and big.area > 3500 and pick < {"marina": .07, "old": .05, "town": .055, "villa": .05, "resort": .16}.get(kind, 0):
        green.append(big); 
        if rnd.random() < .5 and lo > 70:
            pitch.append(rect_at((big.centroid.x, big.centroid.y), angle(c.x, c.y, 0), 74, 44).intersection(big.buffer(-6)))
        continue
    if kind in ("town", "villa", "old", "front", "resort"): residential.append(b)
    for a in lot:
        if kind == "villa":
            buildings += rows(a, (11, 18), (9, 13), (9, 17), rnd, .12, 5)
        elif kind == "town":
            if pick > .82: buildings += rows(a, (30, 58), (13, 17), (10, 22), rnd, .1, 4)
            elif pick > .74 and lo > 60:
                p = a.centroid
                if a.contains(p): buildings.append(ell((p.x, p.y), angle(p.x, p.y, 0), hi * .45, lo * .24, rnd).intersection(a.buffer(-4)))
            else: buildings += rows(a, (13, 25), (10, 14), (5, 12), rnd, .08, 4)
        elif kind == "front":
            buildings += rows(a, (22, 58), (14, 20), (9, 40), rnd, .16, 5)
        elif kind == "old":
            buildings += rows(a, (12, 30), (10, 14), (0.4, 3), rnd, .06, 1.5)
        elif kind == "trade":
            buildings += rows(a, (30, 78), (22, 40), (8, 20), rnd, .06, 6)
        elif kind == "marina":
            # towers on podiums
            for t in rows(a, (24, 38), (22, 30), (20, 42), rnd, .1, 7):
                if rnd.random() < .22: t = Point(t.centroid).buffer(14, quad_segs=4)
                buildings.append(t)
        else:  # resort: loose, larger houses among green
            buildings += [ell((t.centroid.x, t.centroid.y), angle(t.centroid.x, t.centroid.y, 0) + rnd.choice((0, 1.57)), rnd.uniform(38, 62), 15, rnd) for t in rows(a, (52, 74), (24, 30), (12, 30), rnd, .12, 5)]
ok = []
for b in buildings:
    for q in polys(b):
        if q.area > 60 and not taken.intersects(q) and not water.intersects(q) and not beach.intersects(q): ok.append(q)
tree = STRtree(ok); drop = set()
for i, q in enumerate(ok):
    if i in drop: continue
    for j in tree.query(q, predicate="intersects"):
        if j > i: drop.add(int(j))
buildings = [q for i, q in enumerate(ok) if i not in drop]

# golf: fairways, greens and bunkers; woods in the hills and parks
gr = random.Random(77); fair = []
gc = golf.buffer(-42)
line_pts = [(-2520, -300), (-2350, -760), (-2130, -640), (-2330, -260), (-2080, -330), (-1870, -390), (-1980, 60), (-1760, 120), (-1700, -60), (-1640, 380), (-1820, 560), (-1900, 270), (-2200, 420), (-2180, 60), (-2420, 80)]
for a_, b_ in zip(line_pts, line_pts[1:]):
    d_ = math.dist(a_, b_)
    if d_ < 150: continue
    ux, uy = (b_[0] - a_[0]) / d_, (b_[1] - a_[1]) / d_; k = gr.uniform(-34, 34)
    s_, e_ = 40 / d_, 1 - 45 / d_
    P0 = (a_[0] + ux * 40, a_[1] + uy * 40); P2 = (b_[0] - ux * 45, b_[1] - uy * 45); P1 = ((P0[0] + P2[0]) / 2 - uy * k, (P0[1] + P2[1]) / 2 + ux * k)
    sp = spline([P0, P1, P2], 14)
    f = unary_union([sp.interpolate(t, normalized=True).buffer(15 + 9 * math.sin(t * 3.1) + gr.uniform(-2, 3)) for t in np.linspace(0, 1, 14)]).buffer(8).buffer(-8)
    f = f.intersection(gc).difference(inner_water.buffer(6))
    fair += polys(f)
    for sd in (-1, 1):
        if gr.random() < .75:
            q = (P2[0] - uy * sd * 27 + gr.uniform(-6, 6), P2[1] + ux * sd * 27 + gr.uniform(-6, 6))
            bk = blob(q[0], q[1], gr.uniform(9, 14), gr.uniform(5, 8), gr.uniform(0, 180), gr.randint(0, 999), .3, 6)
            if gc.contains(bk) and not inner_water.intersects(bk): sand.append(bk)
fair_u = unary_union(fair)
for k in range(46):
    x0, y0, x1_, y1 = golf.bounds
    w_ = blob(gr.uniform(x0, x1_), gr.uniform(y0, y1), gr.uniform(16, 48), gr.uniform(12, 26), gr.uniform(0, 180), 500 + k, .35, 7)
    w_ = w_.intersection(golf.buffer(-6)).difference(fair_u.buffer(6)).difference(inner_water.buffer(5))
    wood += [p for p in polys(w_) if p.area > 250]
wood += polys(hills.difference(unary_union([blob(-3300, 2350, 260, 120, 40, 61, .3), blob(-3150, 3500, 210, 140, 10, 62, .3), hill_lake.buffer(25), blob(-3700, 2900, 170, 240, 10, 64, .3), blob(-2700, 2550, 120, 190, 10, 65, .3)])))
for area, n in ((cape, 5), (lake_park, 8), (ne_park, 9), (head_park, 4)):
    x0, y0, x1_, y1 = area.bounds
    for k in range(n):
        w_ = blob(gr.uniform(x0, x1_), gr.uniform(y0, y1), gr.uniform(30, 75), gr.uniform(18, 40), gr.uniform(0, 180), 900 + k + n * 31, .35, 8)
        wood += [p for p in polys(w_.intersection(area.buffer(-8)).difference(inner_water.buffer(8)).difference(path_area)) if p.area > 300]
green.append(islet.buffer(-13)); wood += polys(islet.buffer(-24).intersection(blob(2590, 730, 80, 50, 30, 12)))
wood = polys(unary_union(wood))
green.append(hills)

# pontoons in the marina
def pontoons(p, q, n, length, side):
    out = []
    for k in range(n):
        t = (k + .5) / n; x, y = p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t
        d = math.dist(p, q); nx, ny = -(q[1] - p[1]) / d * side, (q[0] - p[0]) / d * side
        out.append(LineString([(x - nx * 14, y - ny * 14), (x + nx * length, y + ny * length)]).buffer(1.9, cap_style=2))
    return out
def edge_of(poly, i):
    c = list(poly.minimum_rotated_rectangle.exterior.coords); return c[i], c[i + 1]
pont = []
quay = marina.buffer(-1)
def bank_pontoons(s0, s1_, step, length):
    ex = marina.exterior; s = s0
    while s < s1_:
        a_, b_ = ex.interpolate(s % ex.length), ex.interpolate((s + 4) % ex.length)
        ux, uy = b_.x - a_.x, b_.y - a_.y; n = math.hypot(ux, uy); ux, uy = ux / n, uy / n
        for sg in (1, -1):
            l = LineString([(a_.x + uy * sg * 3, a_.y - ux * sg * 3), (a_.x - uy * sg * length, a_.y + ux * sg * length)])
            if l.intersection(marina).length > length * .9 and marina.exterior.distance(Point(l.coords[-1])) > 12:
                pont.append(l.buffer(1.8, cap_style=2))
        s += step
ex = marina.exterior
for ptn, span, step, ln_ in (((985, 560), 150, 22, 58), ((-60, 335), 170, 24, 48), ((-990, 290), 150, 24, 40), ((-250, 598), 170, 26, 38), ((470, 474), 210, 26, 34), ((480, 620), 160, 26, 34), ((-560, 285), 120, 26, 34)):
    s = ex.project(Point(ptn)); bank_pontoons(s - span / 2, s + span / 2, step, ln_)
br_area = unary_union([l.buffer(16) for _, l in bridges])
piers += [p for p in pont if not p.intersects(br_area)]
