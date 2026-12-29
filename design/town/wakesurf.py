# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""The wakesurf session: a boat comes out of the marina, five waves follow the beach, and it goes home. One position a
second, so distance, times and speeds come from the track alone."""
import math
import sys
from pathlib import Path

import numpy as np
from shapely.geometry import LineString, Point

from ground import COAST
from shapes import Noise, spline

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "fixtures/fit"))

from make_synthetic_fit import RUNS  # noqa: E402

# Each wave's lane (metres off the shore line), where it starts along the shore, and its direction along it.
LANES = [(152, 1210, -1), (138, 700, -1), (215, 410, 1), (292, 1070, -1), (370, 480, 1)]
SHORE_START = 5060  # metres along the drawn shore line that count as 0 in LANES
# From between the heads of the breakwaters to the first wave, and back from the last one.
WAY_OUT = [(1790, -240), (1846, -240), (1890, -285), (1878, -365), (1770, -430), (1600, -480)]
WAY_HOME = [(1600, -610), (1800, -550), (1915, -440), (1940, -320), (1888, -225), (1805, -204)]
TOP_SPEED = 8.6     # m/s on the way home

shore_line = spline(COAST, 12)


def lane(off, start, length, way):
    """A wave's path: along the shore at a distance that changes a little, exactly length metres long."""
    bow = Noise(int(off * 7 + start) % 997)
    pts = []
    for k in range(int(length / 5) + 40):
        s = SHORE_START + start + way * k * 5
        a, b = (np.array(shore_line.interpolate(s + d).coords[0]) for d in (-90, 90))
        t = (b - a) / np.linalg.norm(b - a)
        pts.append((a + b) / 2 + np.array([t[1], -t[0]]) * (off + 9 * bow(k / 34)))
    line = LineString(pts)
    n = round(length / 5)
    return np.array([line.interpolate(length * k / n).coords[0] for k in range(n + 1)])


def heading(p, q):
    return math.atan2(q[1] - p[1], q[0] - p[0])


def turn(p, hp, q, hq, radius):
    """The shortest way of arc, line and arc from p with heading hp to q with heading hq."""
    best = None
    for s1 in (1, -1):
        for s2 in (1, -1):
            c1 = p + radius * s1 * np.array([-math.sin(hp), math.cos(hp)])
            c2 = q + radius * s2 * np.array([-math.sin(hq), math.cos(hq)])
            dist, h = np.linalg.norm(c2 - c1), heading(c1, c2)
            straight = dist
            if s1 != s2:
                if dist < 2 * radius:
                    continue
                h += s1 * math.asin(2 * radius / dist)
                straight = math.sqrt(dist * dist - 4 * radius * radius)
            a1, a2 = (s1 * (h - hp)) % (2 * math.pi), (s2 * (hq - h)) % (2 * math.pi)
            total = radius * (a1 + a2) + straight
            if best is None or total < best[0]:
                best = (total, s1, s2, a1, a2, h, c1, c2)
    _, s1, s2, a1, a2, h, c1, c2 = best
    out = []
    for c, s, h0, a in ((c1, s1, hp, a1), (c2, s2, h, a2)):
        for x in np.linspace(0, a, max(2, int(a * radius / 4))):
            out.append(c + radius * s * np.array([math.sin(h0 + s * x), -math.cos(h0 + s * x)]))
    return out


def ride(points, seconds, top):
    """points once a second: a quick start, about even speed, the top speed on the way, over exactly their length."""
    line = LineString(points)
    x = (np.arange(seconds) + .5) / seconds
    shape = np.minimum(1, x * seconds / 4) * (1 + .05 * np.sin(9 * x + 1))
    mean = line.length / seconds
    # A bump at two thirds of the way that lifts the speed there to top.
    bump = np.exp(-((x - .66) / .09) ** 2)
    lo, hi = 0.0, 5.0
    for _ in range(60):
        m = (lo + hi) / 2
        v = shape + m * bump
        lo, hi = (m, hi) if v.max() / v.mean() * mean < top else (lo, m)
    v = shape + lo * bump
    s = np.concatenate([[0], np.cumsum(v)]) / v.sum() * line.length
    return [np.array(line.interpolate(d).coords[0]) for d in s]


def drift(p, h, seconds, noise):
    """The rider waits in the water: a slow, quiet drift that turns with the swell and never crosses itself."""
    out, p = [], np.array(p)
    for k in range(seconds):
        a = h + .5 * noise(k / 40)
        p = p + (.9 * math.exp(-k / 6) + .22) * np.array([math.cos(a), math.sin(a)])
        out.append(p)
    return out


def session():
    """The positions, one a second, and the first and last second of each wave."""
    lanes = [lane(off, start, metres, way) for (metres, *_), (off, start, way) in zip(RUNS, LANES)]
    noise = Noise(301)
    out = LineString(spline([*WAY_OUT, *lanes[0][:4:3]], 8).coords)
    out = LineString([*out.coords[:-1], tuple(lanes[0][3])])
    out = LineString([*(p for p in out.coords if out.project(Point(p)) < out.project(Point(lanes[0][0]))), tuple(lanes[0][0])])
    track, waves = ride(out.coords, round(out.length / 5), 7), []
    waits = [0, 14, 18, 62, 20]  # seconds in the water before each wave
    for k, path in enumerate(lanes):
        if k:
            h = heading(*track[-2:])
            track += drift(track[-1], h, waits[k], noise)
            way = LineString([track[-1], *turn(track[-1], h, path[0], heading(*path[:2]), 26)])
            track += ride(way.coords, round(way.length / 3.4), 4.6)[1:]
        first = len(track) - 1
        track += ride(path, RUNS[k][1], RUNS[k][2])[1:]
        waves.append((first, len(track) - 1))
    track += drift(track[-1], heading(*track[-2:]), 22, noise)
    home = spline([track[-1], *WAY_HOME], 8)
    track += ride(home.coords, round(home.length / 6.2), TOP_SPEED)[1:]
    return track, waves


wake, wave_idx = session()
