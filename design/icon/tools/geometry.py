# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Geometry and SVG helpers for the app icon.

All coordinates are in the 108 x 108 adaptive-icon canvas, y down; the safe zone is the circle of radius 33 around
(54, 54). Shapes are shapely polygons; `P` turns one into a smoothed SVG <path>.
"""
import math
import os

from shapely import affinity
from shapely.geometry import LineString, Polygon, box
from shapely.geometry.polygon import orient

HDR = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="108" height="108">'
# Douglas-Peucker tolerance (dp) for the shipped paths: keeps the VectorDrawable pathData short with no visible change.
SIMPLIFY = 0.05
C = 54.0   # canvas centre


def save(out_dir, name, body):
    """Write one 108 x 108 SVG layer to <out_dir>/<name>.svg."""
    os.makedirs(out_dir, exist_ok=True)
    with open(f'{out_dir}/{name}.svg', 'w') as f:
        f.write(HDR + body + '</svg>\n')


def lerp(a, b, t):
    return a + (b - a) * t


def resample(pts, step=0.8):
    """Points along the polyline pts, evenly spaced by step."""
    out = [pts[0]]
    acc = 0
    for a, b in zip(pts, pts[1:]):
        d = math.dist(a, b)
        if d == 0:
            continue
        while acc + d >= step:
            t = (step - acc) / d
            a = (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)
            d = math.dist(a, b)
            out.append(a)
            acc = 0
        acc += d
    if math.dist(out[-1], pts[-1]) > 1e-6:
        out.append(pts[-1])
    return out


def cr_path(pts, closed=True):
    """Catmull-Rom spline through pts as an SVG cubic path string."""
    n = len(pts)
    s = "M%.2f,%.2f" % pts[0]
    rng = range(n) if closed else range(n - 1)
    for i in rng:
        p0 = pts[(i - 1) % n] if closed or i > 0 else pts[i]
        p1 = pts[i]
        p2 = pts[(i + 1) % n]
        p3 = pts[(i + 2) % n] if closed or i + 2 < n else p2
        c1 = (p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6)
        c2 = (p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6)
        s += " C%.2f,%.2f %.2f,%.2f %.2f,%.2f" % (*c1, *c2, *p2)
    return s + (" Z" if closed else "")


def gpath(g):
    """shapely (Multi)Polygon -> smoothed SVG path d. Holes are reversed so the nonzero fill rule works."""
    if g.is_empty:
        return ''
    polys = list(g.geoms) if hasattr(g, 'geoms') else [g]
    s = ''
    for p in polys:
        if p.geom_type != 'Polygon' or p.area < 0.05:
            continue
        p = orient(p, 1.0)
        for ring in [p.exterior] + list(p.interiors):
            pts = list(ring.coords)[:-1]
            pts = resample(pts + [pts[0]], 0.25)[:-1]
            ls = LineString(pts + [pts[0]]).simplify(SIMPLIFY, preserve_topology=False)
            pts = list(ls.coords)
            if len(pts) < 4:
                continue
            dense = []
            for a, b in zip(pts, pts[1:]):        # split long segments so Catmull-Rom cannot overshoot
                k = max(1, int(math.dist(a, b) / 1.8))
                dense += [(lerp(a[0], b[0], i / k), lerp(a[1], b[1], i / k)) for i in range(k)]
            s += cr_path(dense, True).replace('.00', '') + ' '
    return s.strip()


def P(g, fill):
    """One filled SVG path for the geometry g (empty string if g draws nothing)."""
    d = gpath(g)
    return f'<path d="{d}" fill="{fill}" />' if d else ''


def brush_pts(center, wfun):
    """Outline of a stroke along center whose full width at t in 0..1 is wfun(t) (no end caps)."""
    c = resample(center, 0.4)
    L = [0]
    for a, b in zip(c, c[1:]):
        L.append(L[-1] + math.dist(a, b))
    tot = L[-1]
    left, right = [], []
    for i, p in enumerate(c):
        a = c[max(i - 1, 0)]
        b = c[min(i + 1, len(c) - 1)]
        dx, dy = b[0] - a[0], b[1] - a[1]
        n = math.hypot(dx, dy) or 1
        nx, ny = -dy / n, dx / n
        w = wfun(L[i] / tot) / 2
        left.append((p[0] + nx * w, p[1] + ny * w))
        right.append((p[0] - nx * w, p[1] - ny * w))
    return left + right[::-1]


def board(L, W):
    """Wakesurf board outline, top view, along +x: wide square-ish tail at x=-L/2, round nose at x=+L/2."""
    tail_w, wide_at = 0.74, 0.46

    def half(t):
        if t <= wide_at:
            u = t / wide_at
            return W / 2 * lerp(tail_w, 1, math.sin(u * math.pi / 2) ** 0.8)
        u = (t - wide_at) / (1 - wide_at)
        return W / 2 * max(0, 1 - u ** 2.2) ** 0.55

    n = 120
    top = [(-L / 2 + L * i / n, half(i / n)) for i in range(n + 1)]
    pts = top + [(x, -y) for x, y in top[::-1][1:-1]]
    outline = Polygon(pts).buffer(0)
    r = W * 0.16    # round the tail corners
    return outline.buffer(-r, quad_segs=12).buffer(r, quad_segs=12)


def stringer(L, w=1.0, nose_gap=0.10, tail_gap=0.04):
    """Centre line of a board of length L, stopping short of nose and tail."""
    return box(-L / 2 + L * tail_gap, -w / 2, L / 2 - L * nose_gap, w / 2)


def place(g, cx, cy, ang):
    """Rotate by ang degrees (clockwise on screen, since y is down) and move to (cx, cy)."""
    return affinity.translate(affinity.rotate(g, ang, origin=(0, 0)), cx, cy)


def safe_radius(g, c=(C, C)):
    """Largest distance of the geometry's outline from the canvas centre."""
    polys = list(g.geoms) if hasattr(g, 'geoms') else [g]
    m = 0
    for p in polys:
        if p.geom_type != 'Polygon':
            continue
        for x, y in p.exterior.coords:
            m = max(m, math.dist((x, y), c))
    return m
