# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The barrel wave: a hand-drawn Bezier silhouette split into body, tube, lip (foam) and whitewater line.

Local units, the tube opens to the right; `compose.build` scales and places it on the canvas.
"""
import math
import re

from shapely.geometry import Polygon
from shapely.ops import unary_union

from geometry import brush_pts

# Crest, curling lip, tube and sea band as one closed path.
WAVE = ('M1,31 C7,29.5 8.5,7 23,3 C31,0.8 38.5,6 38.5,14.5 C38.5,20.5 34.5,25 28.8,25.3 '
        'C32,22.5 33,16.5 29.5,13 C26.5,10 20.5,10.5 18.3,15.5 C16.6,19.5 17.2,24 19.6,26.6 '
        'C27,27.4 38,27.0 46.5,27.3 C48.6,27.4 47.6,31.2 43.5,31.9 C32,33.4 14,33.5 4,32.6 C1.5,32.4 -0.5,31.6 1,31 Z')
TUBE_END = 241     # index in the sampled WAVE points where the tube ends and the sea surface starts


def bez(p0, p1, p2, p3, n=40):
    """n points along a cubic Bezier, without p0."""
    out = []
    for i in range(1, n + 1):
        t = i / n
        u = 1 - t
        out.append((u ** 3 * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t ** 3 * p3[0],
                    u ** 3 * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t ** 3 * p3[1]))
    return out


def pathpts(d):
    """Minimal M/C/L path parser -> list of points."""
    toks = re.findall(r'[MCLZ]|-?[\d.]+', d)
    i = 0
    pts = []
    cmd = None

    def nums(k):
        return [float(x) for x in toks[i:i + k]]

    while i < len(toks):
        if toks[i] in 'MCLZ':
            cmd = toks[i]
            i += 1
            continue
        if cmd == 'M':
            x, y = nums(2)
            i += 2
            pts.append((x, y))
            cmd = 'L'
        elif cmd == 'L':
            x, y = nums(2)
            i += 2
            pts.append((x, y))
        elif cmd == 'C':
            a = nums(6)
            i += 6
            pts += bez(pts[-1], (a[0], a[1]), (a[2], a[3]), (a[4], a[5]))
    return pts


def wave_parts(d=WAVE, foam_w=4.0, foam_range=(14, 112)):
    """Split the wave into sil (whole silhouette), tube (inside of the barrel), foam (lip band) and surf (whitewater)."""
    pts = pathpts(d)
    sil = Polygon(pts).buffer(0)
    cl = sil.buffer(2.2, quad_segs=24).buffer(-2.2, quad_segs=24)
    holes = cl.difference(sil.buffer(0.02))
    hs = sorted(list(holes.geoms) if hasattr(holes, 'geoms') else [holes], key=lambda p: -p.area)
    tube = unary_union([hs[0], Polygon(hs[0].exterior)]).buffer(0)
    for hole in (cl.interiors if hasattr(cl, 'interiors') else []):
        tube = tube.union(Polygon(hole))
    tube = tube.difference(sil).buffer(0.02).buffer(-0.02)
    a, b = foam_range
    crest = pts[a:b]
    foam = Polygon(brush_pts(crest, lambda t: 0.15 + foam_w * math.sin(math.pi * t) ** 0.8)).buffer(0).intersection(sil)
    sp = pts[TUBE_END - 1:TUBE_END + 39]
    # thin whitewater line just below the surface, from under the lip out to the shoulder
    sp = [(x, y + 1.3) for x, y in sp[6:]]
    surf = Polygon(brush_pts(sp, lambda t: 0.1 + 1.5 * math.sin(math.pi * min(1, t * 1.1)) ** 0.5 * (1 - t) ** 0.4)
                   ).buffer(0).intersection(sil.buffer(-0.4))
    return dict(sil=sil, tube=tube, foam=foam, surf=surf)
