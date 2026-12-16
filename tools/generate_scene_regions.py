# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Local scenes (docs/ux-art.md §7): the offline region grid behind the scene classifier.

Rasterises Natural Earth 1:50m land, lakes and desert regions (public domain) into a 0.25 degree grid and writes it,
run-length encoded, into `SceneRegionData.kt`. Every cell is one of:

    0 water   - sea or a large lake
    1 inland  - land more than COAST_KM from water
    2 coast   - land within COAST_KM of water
    3 desert  - inland land inside a Natural Earth desert region (sandy and rocky deserts only)

The app only looks the activity's start point up in this table; nothing leaves the phone.

    python3 tools/generate_scene_regions.py NE_DIR     # NE_DIR holds the three GeoJSON files named below

Get the inputs from https://github.com/nvkelso/natural-earth-vector (folder geojson/): ne_50m_land.geojson,
ne_50m_lakes.geojson, ne_50m_geography_regions_polys.geojson. Requirements: Python 3 with numpy, scipy and Pillow.
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

# SPDX header of the generated file (REUSE, CONTRIBUTING.md "Licence headers"). The year is the year the
# file was first generated: it stays on every regeneration, never the current year or a range.
# REUSE-IgnoreStart
SPDX_HEADER = (
    "// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors\n"
    "// SPDX-License-Identifier: Apache-2.0\n\n"
)
# REUSE-IgnoreEnd

HERE = os.path.dirname(os.path.abspath(__file__))
KT_OUT = os.path.join(HERE, '../android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/SceneRegionData.kt')

CELLS_PER_DEGREE = 4
W, H = 360 * CELLS_PER_DEGREE, 180 * CELLS_PER_DEGREE
COAST_KM = 40.0
KM_PER_DEGREE = 111.2
# Natural Earth "Desert" regions left out: farmland (Punjab) and the semi-arid scrub of the Caatinga.
NOT_DESERT = {'PUNJAB', 'CAATINGAS'}
# Arid interiors that Natural Earth names no desert region for (our own coarse boxes: lat min, lat max, lon min,
# lon max): the Najd and the Arabian interior, the Dasht-e Kavir, the Australian outback, the Mojave and Great Basin.
ARID_BOXES = [(17.0, 30.0, 38.0, 56.0), (31.0, 36.0, 51.0, 58.0), (-31.0, -19.0, 118.0, 142.0),
              (33.0, 38.0, -118.0, -112.0)]
# Run-length code: base-64 digits, 5 value bits each, the 6th bit set on every digit but the last.
DIGITS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_'


def rings(geometry):
    """Outer and inner rings of a (Multi)Polygon: lists of (lon, lat)."""
    t, c = geometry['type'], geometry['coordinates']
    polys = [c] if t == 'Polygon' else c if t == 'MultiPolygon' else []
    for poly in polys:
        yield poly[0], [r for r in poly[1:]]


def to_px(ring):
    return [((lon + 180.0) * CELLS_PER_DEGREE, (90.0 - lat) * CELLS_PER_DEGREE) for lon, lat in ring]


def rasterise(features, keep=lambda f: True):
    """A boolean mask (H x W) of the polygons; cell centres decide (PIL fills pixel centres inside the ring)."""
    img = Image.new('L', (W, H), 0)
    draw = ImageDraw.Draw(img)
    for f in features:
        if not keep(f) or f.get('geometry') is None:
            continue
        for outer, holes in rings(f['geometry']):
            if len(outer) >= 3:
                draw.polygon(to_px(outer), fill=1)
            for hole in holes:
                if len(hole) >= 3:
                    draw.polygon(to_px(hole), fill=0)
    return np.array(img, dtype=bool)


def load(ne_dir, name):
    with open(os.path.join(ne_dir, name), encoding='utf-8') as f:
        return json.load(f)['features']


def build(ne_dir):
    land = rasterise(load(ne_dir, 'ne_50m_land.geojson'))
    lakes = rasterise(load(ne_dir, 'ne_50m_lakes.geojson'))
    land &= ~lakes
    regions = load(ne_dir, 'ne_50m_geography_regions_polys.geojson')
    desert = rasterise(regions, lambda f: f['properties'].get('FEATURECLA') == 'Desert'
                       and f['properties'].get('NAME') not in NOT_DESERT)
    for lat0, lat1, lon0, lon1 in ARID_BOXES:
        r0, r1 = int((90 - lat1) * CELLS_PER_DEGREE), int((90 - lat0) * CELLS_PER_DEGREE)
        c0, c1 = int((lon0 + 180) * CELLS_PER_DEGREE), int((lon1 + 180) * CELLS_PER_DEGREE)
        desert[r0:r1, c0:c1] = True
    water = ~land
    # Distance (km) from every cell to the nearest water cell, rows scaled by cos(latitude); the grid wraps at 180.
    coast = np.zeros_like(land)
    dy_max = math.ceil(COAST_KM / (KM_PER_DEGREE / CELLS_PER_DEGREE))
    for row in range(H):
        if not land[row].any():
            continue
        lat = 90.0 - (row + 0.5) / CELLS_PER_DEGREE
        near = np.zeros(W, dtype=bool)
        for dy in range(-dy_max, dy_max + 1):
            r = row + dy
            if r < 0 or r >= H:
                continue
            ky = dy * KM_PER_DEGREE / CELLS_PER_DEGREE
            if abs(ky) > COAST_KM:
                continue
            kx_cell = KM_PER_DEGREE / CELLS_PER_DEGREE * max(math.cos(math.radians(lat)), 0.05)
            dx_max = min(int(math.sqrt(COAST_KM ** 2 - ky ** 2) / kx_cell), W // 2)
            src = water[r]
            # Any water within dx_max cells on this row: a 1-D dilation with wrap-around.
            grown = ndimage.maximum_filter1d(src.astype(np.uint8), size=2 * dx_max + 1, mode='wrap') > 0
            near |= grown
        coast[row] = land[row] & near
    grid = np.zeros((H, W), dtype=np.uint8)
    grid[land] = 1
    grid[coast] = 2
    grid[land & ~coast & desert] = 3
    return grid


def runs(grid):
    flat = grid.ravel()
    out = []
    start = 0
    for i in range(1, len(flat) + 1):
        if i == len(flat) or flat[i] != flat[start]:
            out.append((int(flat[start]), i - start))
            start = i
    return out


def encode(rs):
    text = []
    for cls, length in rs:
        v = (length - 1) * 4 + cls
        digits = []
        while True:
            digits.append(v & 31)
            v >>= 5
            if v == 0:
                break
        for k, d in enumerate(reversed(digits)):
            text.append(DIGITS[d | (32 if k < len(digits) - 1 else 0)])
    return ''.join(text)


def write_kotlin(grid):
    text = encode(runs(grid))
    chunk = 4000  # one Kotlin string literal per chunk (class-file constants are limited to 64 KB)
    parts = [text[i:i + chunk] for i in range(0, len(text), chunk)]
    counts = np.bincount(grid.ravel(), minlength=4)
    lines = [
        '// GENERATED by tools/generate_scene_regions.py - do not edit by hand.',
        '// Natural Earth 1:50m land, lakes and desert regions (public domain, https://www.naturalearthdata.com),',
        '// rasterised to a %g degree grid (docs/ux-art.md §7.2). Cells: %d water, %d inland, %d coast, %d desert.'
        % (1 / CELLS_PER_DEGREE, *counts),
        '@file:Suppress("ktlint", "MaxLineLength")',
        '',
        'package io.github.saltboard.core.ui.art',
        '',
        '/** Grid cells per degree of latitude and longitude. */',
        'internal const val SCENE_REGION_CELLS_PER_DEGREE = %d' % CELLS_PER_DEGREE,
        '',
        '/** Land within this many km of water counts as coast. */',
        'internal const val SCENE_REGION_COAST_KM = %d' % COAST_KM,
        '',
        '/**',
        ' * The region grid, row by row from 90 N and 180 W, run-length encoded: each run is (length - 1) * 4 + class',
        ' * as base-64 digits ([SCENE_REGION_DIGITS]) of 5 value bits, most significant first, bit 6 set on all',
        ' * but the last digit. Classes: 0 water, 1 inland, 2 coast, 3 desert.',
        ' */',
        'internal val SceneRegionRuns: List<String> = listOf(',
    ]
    lines += ['    "%s",' % p for p in parts]
    lines += [')', '', '/** The digit alphabet of [SceneRegionRuns]. */',
              'internal const val SCENE_REGION_DIGITS = "%s"' % DIGITS, '']
    with open(KT_OUT, 'w') as f:
        f.write(SPDX_HEADER + '\n'.join(lines))
    print('wrote', os.path.normpath(KT_OUT), 'runs', len(runs(grid)), 'chars', len(text), 'cells', counts)


def lookup(grid, lat, lon):
    row = min(max(int((90.0 - lat) * CELLS_PER_DEGREE), 0), H - 1)
    col = int((lon + 180.0) * CELLS_PER_DEGREE) % W
    return int(grid[row, col])


if __name__ == '__main__':
    g = build(sys.argv[1])
    write_kotlin(g)
    for name, lat, lon in (('Dubai', 25.20, 55.27), ('Oslo', 59.91, 10.75), ('Zakopane', 49.30, 19.95),
                           ('Lisbon', 38.72, -9.14), ('Chamonix', 45.92, 6.87), ('Queenstown', -45.03, 168.66),
                           ('Warsaw', 52.23, 21.01), ('Riyadh', 24.71, 46.68), ('Sahara', 23.0, 10.0),
                           ('Honolulu', 21.31, -157.86), ('Mid-Atlantic', 30.0, -40.0)):
        print('%-12s %s' % (name, ['water', 'inland', 'coast', 'desert'][lookup(g, lat, lon)]))
