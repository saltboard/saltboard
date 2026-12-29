# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0
"""Draws the invented town and its two tracks, checks them, and writes the two test fixtures (README.md)."""
import gzip
import json
import math
import sys
from pathlib import Path

from shapely.geometry import LineString, Point, box
from shapely.ops import unary_union
from shapely.strtree import STRtree

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "fixtures/fit"))

import make_synthetic_fit as fit  # noqa: E402
from ground import HALF, beach, breakwaters, golf, islet, land, piers, water  # noqa: E402
from houses import buildings, fair, green, pitch, sand, wood  # noqa: E402
from run import foot, plaza, run, run_seconds  # noqa: E402
from shapes import polys  # noqa: E402
from streets import blocks, bridges, paths, prom, roads  # noqa: E402
from wakesurf import wake, wave_idx  # noqa: E402

FIXTURES = ROOT / "android/app/src/test/resources/fixtures"
# What the maps of the pictures can show: the full-screen map around the wakesurf session at any bearing, and the map of
# the shared run. TownMapTest holds that every camera lies in it.
EXTRACT = Point(860, -660).buffer(1500, quad_segs=12).union(box(-2200, -720, 2280, 1100))
# The place of (0, 0): open ocean, as for every synthetic track. One metre here is one at that latitude.
LAT, LON = fit.CENTER
EARTH = 6_378_137.0


def lat_lon(x, y):
    """Mercator: straight lines and angles of the plan stay as they are on the map."""
    k = 1 / (EARTH * math.cos(math.radians(LAT)))
    north = math.asinh(math.tan(math.radians(LAT))) + y * k
    return math.degrees(math.atan(math.sinh(north))), LON + math.degrees(x * k)


def check():
    """The rules of the drawing and the numbers of the tracks. TownTracksTest checks the two tracks again in the written
    files (their ways, their distances to shore and piers, their numbers), TownMapTest the drawn area and the colours. Only
    this checks the roads: that they cross water on bridges alone, that bridges end on land and that no street is loose."""
    res = {}
    br = unary_union([l.buffer(1.5) for _, l in bridges] + [foot.buffer(1.5)])
    res["roads over water off a bridge"] = sum(l.difference(br).intersection(water).length > .5 for _, l in roads)
    quay = water.difference(unary_union(piers))
    res["paths over water off a bridge"] = sum(l.difference(br).intersection(quay).length > 1 for _, l in paths)
    res["bridge ends in water"] = sum(water.contains(Point(l.coords[k])) for _, l in bridges for k in (0, -1))
    tree, loose = STRtree([l for _, l in roads]), 0
    for i, (_, l) in enumerate(roads):
        for k in (0, -1):
            p = Point(l.coords[k])
            inside = abs(p.x) < HALF - 5 and abs(p.y) < HALF - 5
            if inside and not l.is_ring and not any(j != i for j in tree.query(p.buffer(3), predicate="intersects")):
                loose += 1
    res["loose road ends"] = loose
    ways = unary_union([l.buffer(9) for l in prom] + [l.buffer(12) for _, l in bridges] + [foot.buffer(8)])
    res["run off the promenade"] = round(run.difference(ways).length)
    track, walls = LineString(wake), unary_union([breakwaters, *piers])
    res["wakesurf on land"] = track.intersects(land) or track.intersects(walls)
    assert not any(res.values()), res
    waves = [LineString(wake[a:b + 1]) for a, b in wave_idx]
    res |= {
        "bridges": len(bridges), "streets": len(roads), "blocks": len(blocks), "buildings": len(buildings),
        "run": f"{run.length:.0f} m in {run_seconds} s",
        "wakesurf": f"{track.length:.0f} m in {len(wake) - 1} s",
        "wakesurf to the shore": round(track.distance(land)), "to piers and walls": round(track.distance(walls)),
        "waves": [round(l.length, 1) for l in waves],
        "waves to the shore": [round(l.distance(land)) for l in waves],
        "least distance of two waves": round(min(waves[i].distance(waves[j]) for i in range(5) for j in range(i))),
    }
    assert all(abs(l.length - w[0]) < 1 for l, w in zip(waves, fit.RUNS)), res
    return res


# ---------------------------------------------------------------- export: whole metres, each point from the one before
def enc(coords, close, unit=1):
    c, o = [(round(x / unit), round(y / unit)) for x, y in coords], []
    for p in c:
        if not o or p != o[-1]:
            o.append(p)
    if close and len(o) > 1 and o[0] == o[-1]:
        o.pop()
    if len(o) < (3 if close else 2):
        return None
    return [*o[0], *(v for p, q in zip(o, o[1:]) for v in (q[0] - p[0], q[1] - p[1]))]


def outlines(shapes, tolerance):
    """Polygons as lists of rings: the outline and its holes."""
    out = []
    for g in shapes:
        for p in polys(g.intersection(EXTRACT).simplify(tolerance)):
            rings = [enc(r.coords, True) for r in (p.exterior, *p.interiors)]
            if rings[0]:
                out.append([r for r in rings if r])
    return out


def houses():
    """Rectangles as centre, size and angle in steps of 3 degrees, the rest as outlines."""
    boxes, other = [], []
    for g in buildings:
        if not EXTRACT.contains(g):
            continue
        c = g.exterior.coords
        if len(c) == 5 and abs(g.minimum_rotated_rectangle.area / g.area - 1) < .01:
            a = math.degrees(math.atan2(c[1][1] - c[0][1], c[1][0] - c[0][0])) % 180
            boxes.append((round(g.centroid.x), round(g.centroid.y), round(math.dist(c[0], c[1])),
                          round(math.dist(c[1], c[2])), round(a / 3) % 60))
        else:
            other.append(g)
    boxes.sort(key=lambda b: (b[0] // 120, b[1] // 40, b))
    out, x, y = [], 0, 0
    for b in boxes:
        out += [b[0] - x, b[1] - y, *b[2:]]
        x, y = b[:2]
    return out, outlines(other, .8)


def by_class(ways, tolerance):
    out = {}
    for c, l in ways:
        l = l.simplify(tolerance).intersection(EXTRACT)
        for part in getattr(l, "geoms", [l]):
            e = enc(part.coords, False) if part.length else None
            if e:
                out.setdefault(c, []).append(e)
    return out


def export():
    boxes, other = houses()
    ways = [("promenade" if l in prom else c, l) for c, l in paths]
    town = {
        "origin": [LAT, LON], "extract": enc(EXTRACT.exterior.coords, True),
        "park": outlines(green, 1.5), "wood": outlines(wood, 2.5),
        "grass": outlines([golf, *fair], 1.5), "pitch": outlines(pitch, .5), "water": outlines([water], .7),
        "sand": outlines([beach, *sand, islet.difference(islet.buffer(-13))], 1.5), "pier": outlines(piers, .3),
        "square": outlines([plaza], .5), "roads": by_class(roads + ways, .9), "bridges": by_class(bridges, .5),
        "boxes": boxes, "buildings": other,
        # The run in decimetres.
        "run": enc(run.coords, False, .1), "runSeconds": run_seconds,
    }
    raw = json.dumps(town, separators=(",", ":")).encode()
    out = FIXTURES / "invented_town.json.gz"
    out.write_bytes(gzip.compress(raw, 9, mtime=0))
    print(out.name, len(raw), "bytes,", out.stat().st_size, "packed")
    fit.wakesurf("fit_wakesurf_town_synthetic.zip", fit.fictional_start("wakesurf_town", 2), fit.RUNS,
                 track=[lat_lon(*p) for p in wake], waves=wave_idx)


if __name__ == "__main__":
    for name, value in check().items():
        print(f"{name}: {value}")
    export()
