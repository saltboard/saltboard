# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Curves, smooth noise and outlines, and the parts of a shape (metres, x east, y north)."""
import math
import random

import numpy as np
from shapely import affinity
from shapely.geometry import LineString, Polygon

def spline(pts, step=12.0, closed=False):
    """Centripetal Catmull-Rom through pts, resampled evenly."""
    p = [np.array(q, float) for q in pts]
    p = [p[-1]] + p + [p[0], p[1]] if closed else [2 * p[0] - p[1]] + p + [2 * p[-1] - p[-2]]
    out = []
    for i in range(len(p) - 3):
        a, b, c, d = p[i:i + 4]
        t = [0.0]
        for u, v in ((a, b), (b, c), (c, d)):
            t.append(t[-1] + max(1e-6, np.linalg.norm(v - u)) ** 0.5)
        n = max(2, int(np.linalg.norm(c - b) / 6))
        for s in np.linspace(t[1], t[2], n, endpoint=False):
            A1 = (t[1] - s) / (t[1] - t[0]) * a + (s - t[0]) / (t[1] - t[0]) * b
            A2 = (t[2] - s) / (t[2] - t[1]) * b + (s - t[1]) / (t[2] - t[1]) * c
            A3 = (t[3] - s) / (t[3] - t[2]) * c + (s - t[2]) / (t[3] - t[2]) * d
            B1 = (t[2] - s) / (t[2] - t[0]) * A1 + (s - t[0]) / (t[2] - t[0]) * A2
            B2 = (t[3] - s) / (t[3] - t[1]) * A2 + (s - t[1]) / (t[3] - t[1]) * A3
            out.append((t[2] - s) / (t[2] - t[1]) * B1 + (s - t[1]) / (t[2] - t[1]) * B2)
    out.append(p[-3] if closed else p[-2])
    if closed:
        out[-1] = out[0]
    ln = LineString(out)
    n = max(2, int(ln.length / step))
    return LineString([ln.interpolate(k / n, normalized=True) for k in range(n + 1)])

class Noise:
    """Smooth 1-d value noise in [-1, 1]."""
    def __init__(self, seed):
        self.v = np.random.default_rng(seed).uniform(-1, 1, 4096)
    def __call__(self, x):
        i = math.floor(x); f = x - i; f = f * f * f * (f * (f * 6 - 15) + 10)
        return self.v[i % 4096] * (1 - f) + self.v[(i + 1) % 4096] * f

def polys(g):
    if g.is_empty: return []
    if g.geom_type == "Polygon": return [g]
    return [p for q in getattr(g, "geoms", []) for p in polys(q)]

def lines(g):
    if g.is_empty: return []
    if g.geom_type == "LineString": return [g]
    if g.geom_type == "LinearRing": return [LineString(g.coords)]
    return [p for q in getattr(g, "geoms", []) for p in lines(q)]

def blob(cx, cy, rx, ry, rot, seed, rough=0.22, k=9):
    """A closed natural outline."""
    r = random.Random(seed)
    pts = []
    for i in range(k):
        a = 2 * math.pi * (i + r.uniform(-.25, .25)) / k
        m = 1 + r.uniform(-rough, rough)
        pts.append((rx * m * math.cos(a), ry * m * math.sin(a)))
    return affinity.translate(affinity.rotate(Polygon(spline(pts, 8, True)), rot, origin=(0, 0)), cx, cy)
