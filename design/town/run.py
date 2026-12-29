# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""The run: one loop around the marina on the promenade of both banks, over a footbridge and the bridge of the shore road.
It starts and ends on the square by a bridge."""
import numpy as np
from shapely.geometry import LineString, Point
from shapely.ops import substring, unary_union

from ground import marina, off, x2
from houses import rect_at, road_area
from shapes import Noise
from streets import angle, bridges, paths, prom, prom_ring

RUN_PACE = 312  # seconds per kilometre

def smooth_noise(line, step, amp, seed, scale):
    na, nb_ = Noise(seed), Noise(seed + 1); n = max(2, int(line.length / step)); out = []
    for k in range(n + 1):
        p = line.interpolate(k / n, normalized=True); s = k * step
        out.append((p.x + amp * (na(s / scale) + .4 * na(s / scale * 2.7 + 50)), p.y + amp * (nb_(s / scale) + .4 * nb_(s / scale * 2.7 + 50))))
    return LineString(out)

# run: promenade ring from the footbridge over the north basin's mouth to the shore road's bridge and back
bridge_shore = min((l for c, l in bridges), key=lambda l: l.distance(Point(1050, 160)))
n_bank = max(prom, key=lambda l: l.length)
ring_line = LineString(prom_ring.coords)
mouth = [(812, 497), (968, 395)]
fa = ring_line.interpolate(ring_line.project(Point(mouth[0]))); fb = ring_line.interpolate(ring_line.project(Point(mouth[1])))
foot = LineString([fa, fb]); paths.append(("footbridge", foot))
def on_ring(a_, b_, via):
    """Part of the promenade ring between two points, on the side that passes via."""
    s, e = ring_line.project(a_), ring_line.project(b_); L = ring_line.length
    one = substring(ring_line, s, e) if s < e else LineString(list(substring(ring_line, e, s).coords)[::-1])
    if s < e: two = LineString(list(substring(ring_line, 0, s).coords)[::-1] + list(substring(ring_line, e, L).coords)[::-1])
    else: two = LineString(list(substring(ring_line, s, L).coords) + list(substring(ring_line, 0, e).coords))
    return one if one.distance(Point(via)) < two.distance(Point(via)) else two
side_walk = off(bridge_shore, 5)
cross = [p for p in getattr(side_walk.intersection(ring_line), "geoms", [side_walk.intersection(ring_line)]) if not p.is_empty]
cross.sort(key=lambda p: p.y); south_end, north_end = cross[0], cross[-1]
plaza_pt = min(getattr(x2.intersection(ring_line), "geoms"), key=lambda p: p.y)
legs = [on_ring(plaza_pt, fa, (-1040, 370)), foot, on_ring(fb, north_end, (1040, 330)), LineString([north_end, south_end]), on_ring(south_end, plaza_pt, (500, 440))]
pts = []
for l in legs: pts += list(l.coords)[(1 if pts else 0):]
loop = LineString(pts); loop = substring(loop, 25, loop.length - 25)  # start and end on two sides of the square
def round_off(line, step=6, win=3):
    n = int(line.length / step); c = np.array([line.interpolate(k / n, normalized=True).coords[0] for k in range(n + 1)]); o = c.copy()
    for k in range(1, n): 
        w = min(win, k, n - k); o[k] = c[k - w:k + w + 1].mean(axis=0)
    return LineString(o)
run = smooth_noise(round_off(loop), 7, 1.5, 201, 46)
plaza = unary_union([rect_at((plaza_pt.x + 3, plaza_pt.y - 14), angle(plaza_pt.x, plaza_pt.y, 0), 74, 32)]).difference(marina.buffer(3)).difference(road_area)
run_seconds = round(run.length / 1000 * RUN_PACE)
