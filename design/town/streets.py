# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""The local streets: the land between the main roads is split again and again along curves that follow the nearest
main road or shore. Then roundabouts, bridges, promenades and paths."""
import math
import random

import numpy as np
from shapely.geometry import LineString, Point
from shapely.ops import linemerge, polygonize, split, substring, unary_union
from shapely.strtree import STRtree

from ground import (
    A, DOMAIN, SEED, beach, breakwaters, cape, coast, head_park, hills, i1, i3, i4, i5, inner, inner_water, lake_park,
    land, links, marina, moto, moto_strip, motorway, ne_park, ramp_ends, reserved, s1, sea, west, x1, x2)
from shapes import Noise, lines, polys, spline

_f = []
for ln, w in [(l, 1.0) for _, _, l in A] + [(moto, 1.2), (coast, .8), (LineString(marina.exterior.coords), .7)]:
    n = int(ln.length / 25)
    P = np.array([ln.interpolate(k * 25).coords[0] for k in range(n + 1)])
    if len(P) < 3: continue
    d = np.gradient(P, axis=0); a = 2 * np.arctan2(d[:, 1], d[:, 0])
    _f.append(np.c_[P, np.cos(a) * w, np.sin(a) * w])
F = np.vstack(_f)
twist = [Noise(31), Noise(32)]
def angle(x, y, wild):
    """Street direction: that of the main roads and shores around, turned a little by district."""
    w = 1 / ((F[:, 0] - x) ** 2 + (F[:, 1] - y) ** 2 + 80 ** 2) ** 1.5
    a = .5 * math.atan2((F[:, 3] * w).sum(), (F[:, 2] * w).sum())
    return a + wild * (twist[0](x / 260 + y / 610) + .6 * twist[1](y / 170 - x / 900))

def district(p):
    x, y = p.x, p.y; dm = marina.distance(p)
    if dm < 190: return "marina"
    if (x + 1420) ** 2 + (y + 1130) ** 2 < 620 ** 2: return "old"
    if -3900 < x < -2650 and -1300 < y < 300: return "trade"
    if 900 < x < 1500 and 1450 < y < 2000: return "trade"
    if y > .55 * x + 1500: return "villa"
    if y > .75 * x - 160 and x > 1000: return "resort"
    return "town"
#            target m2, wildness, longest:shortest side aimed at
KIND = {"marina": (13500, .05, 1.3), "old": (5200, .30, 1.4), "trade": (30000, .04, 1.5), "villa": (19000, .22, 2.3),
        "resort": (17000, .14, 1.6), "town": (10500, .08, 1.7)}

junctions = []      # junction points shared by streets on both sides of a road
streets = []        # (class, LineString)
def trace(p, base, poly, wild):
    """Curve through p along the field, both ways until it leaves poly."""
    side = []
    for sg in (1, -1):
        x, y = p; th = None; pts = []
        for _ in range(400):
            a = angle(x, y, wild) + base
            if th is None: a = a + (0 if sg == 1 else math.pi)
            else:
                while a - th > math.pi / 4 + 1e-9: a -= math.pi / 2
                while a - th < -math.pi / 4 - 1e-9: a += math.pi / 2
                a = th + max(-.10, min(.10, a - th))
            th = a; x += 9 * math.cos(a); y += 9 * math.sin(a); pts.append((x, y))
            if not poly.contains(Point(x, y)): break
        side.append(pts)
    return LineString(side[1][::-1] + [p] + side[0])

def flat(poly, q):
    """Whether the outline runs straight on at q, so that no street leaves there into poly yet."""
    b = poly.exterior; s = b.project(Point(q)); m, a_, c_ = (np.array(b.interpolate((s + k) % b.length).coords[0]) for k in (0, -9, 9))
    u, v = a_ - m, c_ - m
    return (u * v).sum() / (np.linalg.norm(u) * np.linalg.norm(v) + 1e-9) < -.9

def try_cut(poly, wild, base, jitter, rnd, snap=42):
    c = poly.centroid if poly.contains(poly.centroid) else poly.representative_point()
    mrr = poly.minimum_rotated_rectangle.exterior.coords
    ext = max(math.dist(mrr[0], mrr[1]), math.dist(mrr[1], mrr[2]))
    th = angle(c.x, c.y, wild) + base + math.pi / 2
    j = rnd.uniform(-jitter, jitter) * ext
    p = (c.x + j * math.cos(th), c.y + j * math.sin(th))
    if not poly.contains(Point(p)): return None
    ln = trace(p, base, poly, wild)
    ins = max(lines(ln.intersection(poly)), key=lambda q: q.length, default=None)
    if ins is None or ins.length < 30: return None
    pts = np.array(ins.coords)
    # bend the ends to a junction close by, so that streets cross instead of missing each other
    ends = [pts[0].copy(), pts[-1].copy()]; delta = []
    for e in ends:
        near = [q for q in junctions if abs(q[0] - e[0]) < snap and abs(q[1] - e[1]) < snap]
        near = [(math.dist(q, e), q) for q in near if poly.boundary.distance(Point(q)) < 1.5 and flat(poly, q)]
        delta.append(np.array(min(near)[1]) - e if near and min(near)[0] < snap else np.zeros(2))
    if np.allclose(delta[0] + ends[0], delta[1] + ends[1], atol=20): return None
    t = np.linspace(0, 1, len(pts))[:, None]
    pts = pts + delta[0] * (1 - t) ** 1.5 + delta[1] * t ** 1.5
    ln = LineString(pts)
    a, b = pts[0] - (pts[1] - pts[0]) / np.linalg.norm(pts[1] - pts[0]) * 3, pts[-1] + (pts[-1] - pts[-2]) / np.linalg.norm(pts[-1] - pts[-2]) * 3
    ext_ln = LineString([a, *pts, b])
    if not ext_ln.is_simple: return None
    parts = polys(split(poly, ext_ln))
    if len(parts) != 2: return None
    # leave no sharp wedge: the street meets the road it ends at under a fair angle
    for e, q in ((pts[0], pts[min(3, len(pts) - 1)]), (pts[-1], pts[max(-4, -len(pts))])):
        b = poly.exterior; s = b.project(Point(e)); u = np.array(b.interpolate((s + 6) % b.length).coords[0]) - np.array(b.interpolate((s - 6) % b.length).coords[0])
        v = np.array(q) - np.array(e); cosv = abs((u * v).sum()) / (np.linalg.norm(u) * np.linalg.norm(v) + 1e-9)
        if cosv > .56: return None
        cs_ = [math.dist(e, w_) for w_ in junctions if abs(w_[0] - e[0]) < 24 and abs(w_[1] - e[1]) < 24]
        if cs_ and 1.5 < min(cs_) < 24: return None
    return parts, LineString(pts)

def thin(p):
    c = p.minimum_rotated_rectangle.exterior.coords
    a, b = math.dist(c[0], c[1]), math.dist(c[1], c[2]); return min(a, b), max(a, b)

def divide(poly, kind, rnd, level, out):
    target, wild, aspect = KIND[kind]
    aim = target * rnd.uniform(.62, 1.75)
    lo, hi = thin(poly)
    if poly.area < aim * 1.35 or lo < 62:
        if not (hi > 240 and lo >= 40 and poly.area > 9000): out.append((poly, kind)); return
    th = angle(poly.centroid.x, poly.centroid.y, wild)
    # extent along and across the field decides which way to cut
    q = np.array(poly.exterior.coords); u = q @ np.array([math.cos(th), math.sin(th)]); v = q @ np.array([-math.sin(th), math.cos(th)])
    along, across = np.ptp(u), np.ptp(v)
    first = math.pi / 2 if along > across * (aspect if poly.area < target * 5 else 1.0) else 0.0
    best = None
    for n in range(14):
        base = first if n < 9 else (math.pi / 2 - first)
        r = try_cut(poly, wild, base, .10 + .02 * n, rnd)
        if r is None: continue
        parts, ln = r
        m = min(thin(p)[0] for p in parts); small = min(p.area for p in parts)
        if m < 38 or small < target * .3: continue
        best = r; break
    if best is None: out.append((poly, kind)); return
    parts, ln = best
    cls = "tertiary" if level == 0 and poly.area > 380000 and all(MAIN.distance(Point(ln.coords[k])) < 3 for k in (0, -1)) else "minor"
    streets.append((cls, ln)); junctions.extend([ln.coords[0], ln.coords[-1]])
    for p in parts: divide(p, kind, rnd, level + 1, out)

# land for building: what is left without beach, greens, motorway and the promenade strip
MAIN = unary_union([l for _, _, l in A])
build = land.difference(unary_union([beach.buffer(7), reserved, moto_strip, marina.buffer(17), coast.buffer(20), breakwaters.buffer(4)]))
for _, _, l in A:   # junctions of the main roads
    for q in (l.coords[0], l.coords[-1]): junctions.append(q)
faces = [f for f in polygonize(unary_union([MAIN, build.boundary])) if build.contains(f.representative_point()) and f.area > 900]
faces.sort(key=lambda f: (round(f.centroid.x), round(f.centroid.y)))
blocks, lanes = [], []
def plots(strip, cores_, rnd):
    """Cuts a long strip between a street and the shore into plots; footpaths lead through some gaps."""
    cuts = []
    for c in cores_ if thin(strip)[1] > 260 else []:
        b = c.exterior; s = rnd.uniform(60, 150)
        while s < b.length:
            p, q = (b.interpolate((s + k) % b.length) for k in (-6, 6)); d = p.distance(q)
            nx, ny = (q.y - p.y) / d, -(q.x - p.x) / d; m = b.interpolate(s)
            if b.is_ccw is False: nx, ny = -nx, -ny
            l = LineString([(m.x - nx * 2, m.y - ny * 2), (m.x + nx * 100, m.y + ny * 100)])
            if l.intersection(strip).length > 25: cuts.append(l); s += rnd.uniform(90, 250)
            else: s += 40
    out = [strip]
    for l in cuts:
        nxt = []
        for p in out: nxt += polys(split(p, l)) if l.crosses(p) else [p]
        out = nxt
        if rnd.random() < .6 and not l.intersects(moto_strip.buffer(8)):
            part = [q for q in lines(l.intersection(strip.buffer(9))) if q.length < 95]
            if part: lanes.append(part[0])
    res = []
    for p in out:
        if p.distance(reserved) < 6 or p.distance(moto_strip) < 6: res.append((p, "verge"))
        elif p.distance(beach) < 12: res.append((p, "front" if rnd.random() < .66 else "verge"))
        else: res.append((p, None))
    return res
for i, f in enumerate(faces):
    rnd = random.Random(SEED * 1000 + i)
    kind = district(f.representative_point())
    free = [l for l in lines(f.boundary.difference(MAIN.buffer(1.5))) if l.length > 30]
    core = f
    if free and f.area > 26000:
        # a row of plots along water, park or motorway, then a street: no street ends at a shore
        fr = unary_union(free); green_side = fr.intersection(reserved.buffer(4)); road_side = fr.intersection(moto_strip.buffer(4))
        core = f.difference(unary_union([green_side.buffer(7), road_side.buffer(rnd.uniform(16, 34)), fr.difference(unary_union([reserved, moto_strip]).buffer(4)).buffer(rnd.uniform(50, 66))])).buffer(-14).buffer(14).intersection(f)
        cs = [c for c in polys(core) if c.area > 9000 and thin(c)[0] > 50]
        # the frontage streets must reach main roads, otherwise the row stays one plot
        cs = [c for c in cs if c.boundary.intersection(MAIN.buffer(2)).length > 60]
        if not cs: blocks.append((f, kind)); continue
        for c in cs:
            c = c.simplify(1.0)
            for l in lines(linemerge(lines(c.boundary.difference(MAIN.buffer(2.0)))) if len(lines(c.boundary.difference(MAIN.buffer(2.0)))) > 1 else c.boundary.difference(MAIN.buffer(2.0))):
                if l.length < 40: continue
                k = list(l.coords)
                for end in (0, -1):
                    q = MAIN.interpolate(MAIN.project(Point(k[end])))
                    if q.distance(Point(k[end])) < 14: k[end] = (q.x, q.y)
                streets.append(("minor", LineString(k))); junctions.extend([k[0], k[-1]])
        for rest in polys(f.difference(unary_union(cs))):
            if rest.area < 700: continue
            for plot, k_ in plots(rest, cs, rnd): blocks.append((plot, k_ or kind))
        cores = cs
    else: cores = [f]
    for c in cores:
        if c.area > 300000 or kind in ("town", "villa"):
            sub = []
            # districts change inside a large face: split coarsely, then by the district of each part
            KIND["_"] = (90000, .08, 1.2); tmp = []
            divide(c, "_", rnd, 0, tmp)
            for p, _ in tmp:
                k_ = district(p.representative_point()); roll = rnd.random()
                if k_ in ("town", "villa") and p.area > 30000 and p.area < 130000 and thin(p)[0] > 130 and roll < .17: blocks.append((p, "park" if roll < .10 else "campus"))
                else: divide(p, k_, rnd, 2, blocks)
        else: divide(c, kind, rnd, 1, blocks)

# ---------------------------------------------------------------- roundabouts
def node(a, b): return a.intersection(b).representative_point() if a.intersects(b) else a.interpolate(a.project(Point(b.coords[0])))
rounds = []
for p, r in [(Point(inner.coords[-1]), 26), (Point(s1.coords[0]), 24), (Point(i1.coords[-1]), 26), (node(x1, i1), 28), (node(s1, inner), 26),
             (node(x2, i4), 25), (Point(i4.coords[-1]), 24), (ramp_ends[2], 20), (ramp_ends[3], 20), (node(west, i5), 24), (node(x1, i3), 22)]:
    rounds.append((p.buffer(r, quad_segs=8), p))
rb = unary_union([c for c, _ in rounds])
def trim(g): return [l for l in lines(g.difference(rb)) if l.length > 14]
roads = []
for _, c, l in A: roads += [(c, q) for q in trim(l)]
for c, l in streets: roads += [(c, q) for q in trim(l)]
for l in links: roads += [("link", q) for q in trim(l)]
for l in motorway: roads.append(("motorway", l))
for c, p in rounds: roads.append(("secondary", LineString(c.exterior.coords)))
# roads that cross a park are paths; the rest of the net stays off the water except on bridges
roads = [(c, l.intersection(DOMAIN)) for c, l in roads]
roads = [(c, q) for c, l in roads for q in lines(l)]
wet = marina.union(sea).buffer(2)
bridges = []
dry = []
for c, l in roads:
    inside = [q for q in lines(l.intersection(wet)) if q.length > 25]
    for q in inside:
        s0, s1_ = sorted((l.project(Point(q.coords[0])), l.project(Point(q.coords[-1]))))
        bridges.append((c, substring(l, max(0, s0 - 14), min(l.length, s1_ + 14))))
    dry.append((c, l))
roads = dry
# a street that stops a few metres short of the road it meets is drawn on to it
_t = STRtree([l for _, l in roads])
for i, (c, l) in enumerate(roads):
    if l.is_ring: continue
    k = list(l.coords)
    for e in (0, -1):
        p = Point(k[e]); near = [roads[j][1] for j in _t.query(p.buffer(16)) if j != i]
        d, q = min(((g.distance(p), g) for g in near), key=lambda t: t[0], default=(99, None))
        if .05 < d < 16:
            q = q.interpolate(q.project(p)); k = [(q.x, q.y)] + k if e == 0 else k + [(q.x, q.y)]
    roads[i] = (c, LineString(k))

# ---------------------------------------------------------------- promenades and paths
prom_ring = marina.buffer(9).exterior
prom_land = land.difference(sea.buffer(8))
prom = [l for l in lines(linemerge(lines(LineString(prom_ring.coords).intersection(prom_land)))) if l.length > 200]
prom = [l.simplify(.6) for l in prom]
paths = [("path", l) for l in prom] + [("path", l) for l in lanes]
bp = LineString(coast.coords)
back = unary_union([beach.buffer(6), coast.buffer(6)])
for l in lines(linemerge(lines(back.boundary.intersection(land.buffer(-3).difference(marina.buffer(9)).difference(sea.buffer(20)))))):
    if l.length > 300: paths.append(("path", l.simplify(1.2)))
def park_paths(area, holes, seed, n):
    r = random.Random(seed); out = []
    inner_ = area.buffer(-26).difference(holes.buffer(14))
    for q in polys(inner_):
        if q.area > 6000: out.append(LineString(q.buffer(-20).buffer(20).simplify(2).exterior.coords) if q.buffer(-20).area > 0 and q.buffer(-20).buffer(20).geom_type == "Polygon" else LineString(q.exterior.coords))
    x0, y0, x1_, y1 = area.bounds
    for _ in range(n):
        for _try in range(30):
            b = area.exterior; s = r.uniform(0, b.length); a_, c_ = b.interpolate(s), b.interpolate((s + b.length * r.uniform(.35, .6)) % b.length)
            mid = area.centroid; m = (mid.x + r.uniform(-.25, .25) * (x1_ - x0), mid.y + r.uniform(-.25, .25) * (y1 - y0))
            wob = lambda p, q: ((p[0] + q[0]) / 2 + r.uniform(-.16, .16) * math.dist(p, q), (p[1] + q[1]) / 2 + r.uniform(-.16, .16) * math.dist(p, q))
            l = spline([(a_.x, a_.y), wob((a_.x, a_.y), m), m, wob(m, (c_.x, c_.y)), (c_.x, c_.y)], 12)
            if l.within(area.buffer(3)) and not l.intersects(holes.buffer(6)): out.append(l); break
    return out
for area, seed, n in ((lake_park, 1, 3), (head_park, 2, 2), (cape, 3, 3), (ne_park, 4, 4), (hills, 5, 6)):
    paths += [("path", l) for l in park_paths(area, inner_water, seed, n)]
