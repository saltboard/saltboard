# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The icon's composition: the wave on top, centred, over a symmetric X of two boards, fitted into the safe zone."""
from shapely import affinity
from shapely.ops import unary_union

from geometry import C, board, place, safe_radius, stringer
from wave import wave_parts


def mirror_x(g):
    return affinity.scale(g, -1, 1, origin=(C, 0))


def fit(geoms, r):
    """Uniform scale and move so the union of geoms, centred by its bounding box, fits a circle of radius r."""
    u = unary_union(geoms)
    minx, miny, maxx, maxy = u.bounds
    dx, dy = C - (minx + maxx) / 2, C - (miny + maxy) / 2
    k = r / safe_radius(affinity.translate(u, dx, dy))
    return lambda gg: affinity.scale(affinity.translate(gg, dx, dy), k, k, origin=(C, C))


def build(ws, wy, by, ang, L, Wb, r):
    """Compose the wave (scale ws, top at wy) and the X of boards (length L, width Wb, crossing at by, board A
    rotated by ang: tail lower left, nose upper right; board B mirrored), then fit everything into radius r.
    Returns the geometries in canvas coordinates: sil, tube, foam, surf, {A,B}_outline, {A,B}_stringer."""
    wp = wave_parts()
    minx, miny, maxx, maxy = wp['sil'].bounds

    def t(x):
        return affinity.translate(affinity.scale(x, ws, ws, origin=(0, 0)), C - (minx + maxx) / 2 * ws, wy - miny * ws)

    g = dict(sil=t(wp['sil']), tube=t(wp['tube']), foam=t(wp['foam']), surf=t(wp['surf']))
    for k, v in (('outline', board(L, Wb)), ('stringer', stringer(L))):
        a = place(v, C, by, ang)
        g['A_' + k] = a
        g['B_' + k] = mirror_x(a)
    f = fit(list(g.values()), r)
    return {k: f(v) for k, v in g.items()}


def boards_layers(g, fills, gap=1.1, clip=None):
    """Paint list (geometry, fill) for the X: board B underneath, with a gap cut around board A on top; everything
    minus clip (the wave's halo)."""
    cut_hi = g['A_outline'].buffer(gap, quad_segs=12)
    out = []
    for who in ('B', 'A'):
        items = [(g[who + '_outline'], fills['deck_' + who]),
                 (g[who + '_stringer'].intersection(g[who + '_outline']), fills['stringer'])]
        for geom, f in items:
            if who == 'B':
                geom = geom.difference(cut_hi)
            if clip is not None:
                geom = geom.difference(clip)
            out.append((geom, f))
    return out


def mono_cut(g, gap):
    """One-colour silhouette for the themed icon: overlaps separated by gaps, stringers and tube cut out, so the
    layering still reads at 48 px."""
    a = g['A_outline']
    b = g['B_outline'].difference(a.buffer(gap, quad_segs=12))
    bo = unary_union([a, b]).difference(g['sil'].buffer(gap, quad_segs=12))
    bo = bo.difference(unary_union([g['A_stringer'], g['B_stringer']]))
    return unary_union([bo, g['sil'].difference(g['tube'])])
