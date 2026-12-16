# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Generate the surf-art metric icon family (android/docs/design.md section 10.1 "Metric icons").

Writes:
- android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/MetricIcons.kt: `MetricGlyph` (one entry per glyph,
  with a `mono` and a `duo` ImageVector) and the full-colour coconut (`MetricIcons.CoconutLight` / `CoconutDark`).
- design/icons/metrics/<glyph>-mono.svg and <glyph>-duo.svg: the exported glyphs (24 x 24).
- design/icons/metrics/contact-sheet.png with --preview: every glyph at 48 px and at real size (18 and 24 dp at
  2x/3x), mono and duo, light and dark.

All art is drawn here from scratch with shapely (no third-party icon data, so nothing goes into NOTICE), in the
Material Symbols manner: 24 x 24 grid, live area 2..22, 2-unit strokes with round caps, one colour. Each glyph has
a `main` part (the recognisable symbol) and an `accent` part (mostly the surf detail: a sea line, a water level,
sand ripples). `mono` fills both at full alpha for M3E icon slots tinted with theme colours; `duo` draws the
accent at [ACCENT_ALPHA], for places that already use colour (Today rings and card headers). Both take their
colour from `Icon(tint = ...)`. The accent is cut back [GAP] units around the main part so they never touch.

The coconut with a straw (Sweat loss) is the existing hand-drawn art: design/icons/metrics/coconut-*.svg (48 x 48),
converted with the SVG reader of tools/generate_comparison_icons.py.

Usage: python3 tools/generate_metric_icons.py [--preview]   (needs shapely; cairosvg for --preview)
Check the contact sheet at real size in light and dark before shipping a change.
"""

from __future__ import annotations

import math
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from shapely import affinity
from shapely.geometry import GeometryCollection, LineString, MultiPolygon, Point, Polygon, box
from shapely.ops import unary_union

sys.path.insert(0, str(Path(__file__).resolve().parent))
from generate_comparison_icons import Gen  # noqa: E402  (same folder; reuses the SVG -> ImageVector reader)

# SPDX header of the generated file (REUSE, CONTRIBUTING.md "Licence headers"). The year is the year the
# file was first generated: it stays on every regeneration, never the current year or a range.
# REUSE-IgnoreStart
SPDX_HEADER = (
    "// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors\n"
    "// SPDX-License-Identifier: Apache-2.0\n\n"
)
# REUSE-IgnoreEnd

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "design/icons/metrics"
OUT = ROOT / "android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/MetricIcons.kt"
NS = "{http://www.w3.org/2000/svg}"

STROKE = 2.0  # Material Symbols stroke at weight 400
GAP = 1.0  # clearance between the accent and the main part
ACCENT_ALPHA = 0.45  # duo-tone accent; >= 3:1 is carried by the main part, the accent is supporting detail


# ---------------------------------------------------------------- geometry helpers


def disc(x, y, r):
    return Point(x, y).buffer(r, quad_segs=24)


def ellipse(cx, cy, rx, ry):
    return affinity.translate(affinity.scale(Point(0, 0).buffer(1.0, quad_segs=24), rx, ry), cx, cy)


def line(pts, w=STROKE):
    return LineString(pts).buffer(w / 2, cap_style="round", join_style="round", quad_segs=12)


def rounded(x0, y0, x1, y1, r):
    return box(x0 + r, y0 + r, x1 - r, y1 - r).buffer(r, quad_segs=12)


def ring(cx, cy, r, w=STROKE):
    return disc(cx, cy, r + w / 2).difference(disc(cx, cy, r - w / 2))


def bez(p0, p1, p2, p3, n=32):
    pts = []
    for i in range(n + 1):
        t = i / n
        a, b, c, d = (1 - t) ** 3, 3 * (1 - t) ** 2 * t, 3 * (1 - t) * t**2, t**3
        pts.append((a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0], a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1]))
    return pts


def join(*segs):
    out = []
    for s in segs:
        out.extend(s if not out else s[1:])
    return out


def wave(x0, x1, y, amp, length, phase=0.0, n=80):
    """Points of a sine wave from x0 to x1 around y (screen y grows down; phase 0 starts on a rising crest)."""
    return [
        (x0 + (x1 - x0) * i / n, y - amp * math.sin(phase + 2 * math.pi * ((x1 - x0) * i / n) / length))
        for i in range(n + 1)
    ]


def below_wave(x0, x1, y, amp, length, phase=0.0, bottom=24.0):
    """The area under a sine wave (a water level), to be intersected with a shape."""
    top = wave(x0 - 2, x1 + 2, y, amp, length, phase - 2 * math.pi * 2 / length)
    return Polygon(top + [(x1 + 2, bottom), (x0 - 2, bottom)])


def heart(cx, top, w):
    """A classic heart [w] wide whose lobes start at [top]: two discs and the point."""
    r = w / 4 + 0.15
    left, right = disc(cx - w / 4, top + r, r), disc(cx + w / 4, top + r, r)
    tip = (cx, top + w * 0.92)
    a = 2.32  # where the sides leave the lobes (radians from +x, y down)
    lx, ly = cx - w / 4 - r * math.cos(math.pi - a), top + r + r * math.sin(a)
    rx, ry = cx + w / 4 + r * math.cos(math.pi - a), ly
    body = Polygon([(lx, ly), (cx - w / 4, top + r), (cx + w / 4, top + r), (rx, ry), tip])
    return unary_union([left, right, body]).buffer(0.3, quad_segs=12).buffer(-0.3, quad_segs=12)


def board(nose, tail, width):
    """A surfboard outline: pointed nose, round tail (as in tools/generate_surfer_icon.py)."""
    n = 60
    length = math.dist(nose, tail)
    top = []
    for i in range(n + 1):
        u = i / n
        top.append((u * length, (math.sin(math.pi * u) ** 0.6) * (1 - 0.25 * (1 - u)) * width / 2))
    g = Polygon(top + [(x, -y) for x, y in reversed(top)]).buffer(0)
    angle = math.degrees(math.atan2(tail[1] - nose[1], tail[0] - nose[0]))
    return affinity.translate(affinity.rotate(g, angle, origin=(0, 0)), *nose)


def clean(g, min_area):
    """Drops fragments smaller than [min_area] (slivers left by a cut)."""
    polys = list(g.geoms) if hasattr(g, "geoms") else [g]
    return unary_union([p for p in polys if p.area >= min_area])


def fit(g, x0, y0, x1, y1):
    """Scales [g] uniformly into the box and centres it."""
    minx, miny, maxx, maxy = g.bounds
    s = min((x1 - x0) / (maxx - minx), (y1 - y0) / (maxy - miny))
    g = affinity.scale(g, s, s, origin=(minx, miny))
    minx, miny, maxx, maxy = g.bounds
    return affinity.translate(g, (x0 + x1) / 2 - (minx + maxx) / 2, (y0 + y1) / 2 - (miny + maxy) / 2)


# ---------------------------------------------------------------- the glyphs
# Each returns (main, accent); accent may be empty.

EMPTY = GeometryCollection()


def steps():
    """Two bare footprints walking up the sand, over a ripple of sand."""
    def right_foot():
        ball = ellipse(0.0, -1.3, 2.35, 2.7)
        heel = ellipse(0.35, 2.9, 1.65, 1.95)
        sole = ball.union(heel).convex_hull.difference(ellipse(-3.45, 1.0, 1.35, 2.4))
        toes = [disc(-1.35, -5.15, 1.05), disc(0.55, -5.25, 0.78), disc(1.95, -4.6, 0.66), disc(2.95, -3.55, 0.55)]
        return unary_union([sole, *toes])

    right = affinity.rotate(right_foot(), 10, origin=(0, 0))
    left = affinity.rotate(affinity.scale(right_foot(), -1, 1, origin=(0, 0)), 10, origin=(0, 0))
    feet = unary_union([affinity.translate(left, 8.0, 14.6), affinity.translate(right, 15.6, 9.4)])
    feet = fit(feet, 3.0, 1.6, 21.0, 18.0)
    ripple = line(wave(3.0, 21.0, 21.2, 0.7, 6.0), 1.8)
    return feet, ripple


def distance():
    """A route: start dot, a wavy wake across, the map pin at the end."""
    pin_c, pin_r = (17.0, 7.4), 4.2
    pin = unary_union([disc(*pin_c, pin_r), Polygon([(pin_c[0] - 3.4, 9.9), (pin_c[0] + 3.4, 9.9), (17.0, 15.6)])])
    pin = pin.buffer(0.4, quad_segs=12).buffer(-0.4, quad_segs=12).difference(disc(*pin_c, 1.7))
    start = disc(5.0, 19.6, 2.4)
    track = line(bez((5.0, 19.6), (8.6, 14.4), (10.8, 21.6), (14.6, 18.2)), 1.8)
    return unary_union([pin, start]), track


def calories():
    """A flame with its inner tongue, burning over a line of sea."""
    outline = join(
        bez((11.0, 2.2), (13.8, 5.4), (18.2, 9.0), (17.6, 14.0)),
        bez((17.6, 14.0), (17.2, 18.2), (14.6, 19.8), (12.0, 19.8)),
        bez((12.0, 19.8), (9.0, 19.8), (6.4, 17.6), (6.4, 14.2)),
        bez((6.4, 14.2), (6.4, 11.4), (7.8, 9.6), (8.6, 8.8)),
        bez((8.6, 8.8), (8.8, 10.6), (9.6, 11.4), (10.4, 11.6)),
        bez((10.4, 11.6), (10.0, 8.0), (10.0, 5.0), (11.0, 2.2)),
    )
    tongue = unary_union([disc(12.0, 15.6, 2.3), Point(12.6, 10.4).buffer(0.3)]).convex_hull
    flame = fit(Polygon(outline).buffer(0).difference(tongue), 5.0, 1.8, 19.0, 18.4)
    sea = line(wave(3.0, 21.0, 21.2, 0.7, 6.0, math.pi), 1.8)
    return flame, sea


def intensity():
    """A lightning bolt over a breaking wave line."""
    bolt = Polygon([(14.6, 1.8), (6.0, 12.0), (11.2, 12.0), (9.2, 18.4), (18.0, 8.0), (12.8, 8.0)])
    bolt = bolt.buffer(-0.35, join_style="round").buffer(0.35, join_style="round", quad_segs=8)
    sea = line(wave(3.0, 21.0, 21.2, 0.9, 6.0), 1.8)
    return bolt, sea


def body_battery():
    """An upright battery charged to a wavy water level."""
    shell = rounded(6.0, 4.0, 18.0, 22.0, 2.6).difference(rounded(8.0, 6.0, 16.0, 20.0, 1.0))
    nub = rounded(9.5, 1.8, 14.5, 4.6, 0.9).difference(box(9, 3.6, 15, 5))
    inner = rounded(9.2, 7.2, 14.8, 18.8, 0.6)
    level = inner.intersection(below_wave(9.2, 14.8, 11.8, 0.9, 5.6))
    return unary_union([shell, nub]), level


def sleep():
    """A crescent moon over a calm sea."""
    moon = disc(10.6, 8.6, 6.8).difference(disc(14.8, 5.4, 5.8))
    star = disc(19.0, 4.0, 1.2)
    sea = unary_union([line(wave(3.0, 21.0, 18.4, 0.55, 9.0), 1.8), line(wave(7.0, 17.0, 21.4, 0.45, 5.0), 1.8)])
    return unary_union([moon, star]), sea


def heart_rate():
    """A heart with a wave running across it; in duo the sea below the wave is the accent."""
    h = heart(12.0, 3.0, 20.0)
    cut = line(wave(0.0, 24.0, 12.6, 1.1, 7.0, math.pi), 1.6)
    h = h.difference(cut)
    sea = h.intersection(below_wave(0.0, 24.0, 12.6, 1.1, 7.0, math.pi))
    return h.difference(sea), sea


def hrv():
    """An outlined heart crossed by a wave whose beat spacing varies (variability)."""
    outline = heart(12.0, 3.0, 20.0)
    outline = outline.difference(outline.buffer(-STROKE))
    pts = join(
        [(1.6, 12.0), (5.0, 12.0)],
        [(5.0, 12.0), (6.6, 8.6), (8.4, 15.0), (9.6, 12.0)],
        [(9.6, 12.0), (11.4, 12.0), (12.8, 9.6), (14.0, 14.4), (15.0, 12.0)],
        [(15.0, 12.0), (16.8, 12.0), (18.0, 10.4), (19.0, 13.2), (19.8, 12.0), (22.4, 12.0)],
    )
    beat = line(pts, 1.8)
    return beat, clean(outline.difference(beat.buffer(GAP)), 1.0)


def stress():
    """A gauge with its needle, over choppy water."""
    cx, cy, r = 12.0, 14.2, 8.4
    arc_pts = [(cx + r * math.cos(math.radians(a)), cy - r * math.sin(math.radians(a))) for a in range(180, -1, -4)]
    arc = line(arc_pts)
    ang = math.radians(48)
    needle = line([(cx, cy), (cx + 6.0 * math.cos(ang), cy - 6.0 * math.sin(ang))])
    hub = disc(cx, cy, 2.0)
    chop = line([(3.6, 21.4), (5.4, 19.8), (7.2, 21.4), (9.0, 19.8), (10.8, 21.4), (12.6, 19.8), (14.4, 21.4),
                 (16.2, 19.8), (18.0, 21.4), (19.8, 19.8)], 1.6)
    return unary_union([arc, needle, hub]), chop


def spo2():
    """A blood drop with two oxygen bubbles rising beside it; in duo the bubbles are the accent."""
    drop = unary_union([disc(9.6, 15.2, 5.6), Point(9.6, 2.6).buffer(0.5)]).convex_hull
    drop = drop.buffer(0.4, quad_segs=12).buffer(-0.4, quad_segs=12)
    glint = line([(6.6, 15.0), (7.0, 17.4), (8.8, 18.8)], 1.4)
    bubbles = unary_union([disc(18.4, 10.6, 2.6), disc(19.0, 4.4, 1.8)])
    return drop.difference(glint), bubbles


def weight():
    """A bathroom scale with its dial; a ripple on the platform."""
    shell = rounded(3.0, 3.0, 21.0, 21.0, 4.6).difference(rounded(5.0, 5.0, 19.0, 19.0, 2.8))
    arc = line([(12.0 + 4.0 * math.cos(math.radians(a)), 11.6 - 4.0 * math.sin(math.radians(a)))
                for a in range(180, -1, -6)], 1.8)
    needle = line([(12.0, 11.6), (12.0 + 2.6 * math.cos(math.radians(62)), 11.6 - 2.6 * math.sin(math.radians(62)))],
                  1.6)
    ripple = line(wave(7.4, 16.6, 15.8, 0.55, 4.6), 1.6)
    return unary_union([shell, arc, needle, disc(12.0, 11.6, 1.2)]), ripple


def vo2max():
    """Two bold lung lobes on a short windpipe, over a wave line."""
    trachea = line([(12.0, 2.4), (12.0, 9.2)])
    branches = line([(9.2, 11.0), (12.0, 8.8), (14.8, 11.0)], 1.8)
    left = ellipse(6.9, 12.4, 4.2, 6.6).difference(box(10.0, 0, 24, 24))
    left = left.buffer(0.3, quad_segs=12).buffer(-0.3, quad_segs=12)
    right = affinity.scale(left, -1, 1, origin=(12, 0))
    sea = line(wave(3.0, 21.0, 21.6, 0.6, 6.0), 1.6)
    return unary_union([trachea, branches, left, right]), sea


def fitness_age():
    """An hourglass running into a dune of sand."""
    caps = unary_union([line([(5.0, 2.8), (19.0, 2.8)]), line([(5.0, 21.2), (19.0, 21.2)])])
    glass_pts = join(bez((7.0, 3.6), (7.0, 9.0), (11.0, 10.2), (11.0, 12.0)),
                     bez((11.0, 12.0), (11.0, 13.8), (7.0, 15.0), (7.0, 20.4)))
    glass = unary_union([line(glass_pts, 1.8), affinity.scale(line(glass_pts, 1.8), -1, 1, origin=(12, 0))])
    dune = Polygon(join(bez((8.6, 19.4), (10.0, 16.2), (14.0, 16.2), (15.4, 19.4)), [(15.4, 19.4), (8.6, 19.4)]))
    dune = dune.buffer(0.3, quad_segs=8)
    top_sand = Polygon([(9.6, 6.6), (14.4, 6.6), (12.0, 10.0)]).buffer(0.3, quad_segs=8)
    stream = line([(12.0, 11.0), (12.0, 15.6)], 0.9)
    return unary_union([caps, glass]), unary_union([dune, top_sand, stream])


def duration():
    """A stopwatch; in duo its lower dial holds a water level."""
    face = ring(12.0, 13.4, 7.8)
    crown = rounded(10.0, 1.6, 14.0, 3.8, 0.8)
    stem = box(11.2, 3.4, 12.8, 5.0)
    hand = line([(12.0, 13.4), (12.0, 8.6)])
    hub = disc(12.0, 13.4, 1.6)
    water = disc(12.0, 13.4, 6.8 - GAP).intersection(below_wave(4.0, 20.0, 16.2, 0.8, 5.0))
    main = unary_union([face, crown, stem, hand, hub])
    return main, water.difference(main.buffer(GAP))


def speed():
    """A surfboard riding fast, with three speed lines behind it."""
    b = board((21.6, 5.6), (7.2, 18.6), 5.6)
    stringer = line([(18.6, 8.4), (9.4, 16.6)], 0.8)
    lines = unary_union([line([(3.0, 9.4), (9.8, 9.4)], 1.8), line([(5.0, 13.4), (8.8, 13.4)], 1.8),
                         line([(2.4, 17.4), (5.4, 17.4)], 1.8)])
    main = b.difference(stringer)
    return main, lines.difference(main.buffer(GAP))


def elevation():
    """A swell peaking high, its lip curling, with the up arrow of a climb."""
    peak = Polygon(join(bez((2.4, 21.0), (7.0, 20.6), (10.0, 6.0), (15.2, 6.0)),
                        bez((15.2, 6.0), (18.8, 6.0), (17.0, 11.0), (15.0, 10.4)),
                        bez((15.0, 10.4), (16.4, 15.6), (19.0, 20.6), (21.6, 21.0))))
    peak = peak.buffer(0.4, quad_segs=8).buffer(-0.4, quad_segs=8)
    arrow = unary_union([line([(5.0, 14.0), (5.0, 3.0)], 1.8), line([(2.4, 5.6), (5.0, 3.0), (7.6, 5.6)], 1.8)])
    return unary_union([peak, arrow.difference(peak.buffer(GAP))]), EMPTY


def power():
    """A lightning bolt in a ring."""
    bolt = Polygon([(13.4, 4.6), (7.4, 13.2), (11.2, 13.2), (10.2, 19.4), (16.6, 10.8), (12.8, 10.8)])
    bolt = bolt.buffer(-0.3, join_style="round").buffer(0.3, join_style="round", quad_segs=8)
    return bolt, ring(12.0, 12.0, 9.4)


def training():
    """A target (training effect) over a line of sea."""
    target = unary_union([ring(12.0, 10.4, 7.6), disc(12.0, 10.4, 3.0)])
    sea = line(wave(3.0, 21.0, 21.6, 0.6, 6.0), 1.6)
    return target, sea


def swim():
    """A freestyle swimmer: head, body along the surface and the arm reaching over, above a wave line."""
    head = disc(16.2, 12.6, 2.5)
    body = line([(3.0, 16.0), (12.0, 13.6)], 2.8)
    arm = line([(10.8, 13.4), (12.6, 6.0), (20.6, 8.6)], 2.2)
    arm = clean(arm.difference(head.buffer(GAP)), 1.0)
    sea = line(wave(2.6, 21.4, 19.6, 0.9, 6.0, math.pi), 1.8)
    return unary_union([head, body, arm]), sea


def water_temp():
    """A thermometer standing in two lines of sea."""
    stem = rounded(5.6, 2.2, 11.4, 16.0, 2.9)
    bulb = disc(8.5, 17.4, 4.2)
    glass = unary_union([stem, bulb])
    inside = unary_union([rounded(7.6, 4.2, 9.4, 16.0, 0.9), disc(8.5, 17.4, 2.2)])
    shell = glass.difference(inside)
    mercury = unary_union([disc(8.5, 17.4, 1.3), box(8.0, 9.2, 9.0, 17.0)])
    sea = unary_union([line(wave(14.6, 21.6, 13.0, 0.7, 3.6), 1.8), line(wave(14.6, 21.6, 18.0, 0.7, 3.6), 1.8)])
    return unary_union([shell, mercury]), sea


def waves():
    """A breaking wave: the back rising to a crest, the lip curling over a hollow, the face down to the sea."""
    outline = join(
        bez((2.0, 21.0), (7.0, 20.2), (8.0, 6.0), (14.0, 3.6)),
        bez((14.0, 3.6), (18.6, 1.8), (22.4, 4.8), (21.0, 8.6)),
        bez((21.0, 8.6), (20.2, 10.6), (17.6, 10.8), (17.2, 9.0)),
        bez((17.2, 9.0), (13.6, 10.4), (13.0, 18.0), (22.0, 21.0)),
    )
    crest = Polygon(outline).buffer(0).buffer(0.3, quad_segs=8).buffer(-0.3, quad_segs=8)
    return crest.intersection(box(0, 0, 24, 21.0)), EMPTY


def coconut():
    """The hand-drawn coconut with a straw (Sweat loss), scaled from its 48 x 48 mono source."""
    svg = ET.parse(SRC / "coconut-mono.svg").getroot()
    d = svg.find(NS + "path").get("d")
    polys = []
    for sub in re.findall(r"M[^M]+", d):
        nums = [float(v) for v in re.findall(r"-?\d*\.?\d+", sub)]
        pts = list(zip(nums[0::2], nums[1::2]))
        polys.append(Polygon(pts).buffer(0))
    g = GeometryCollection()
    for p in polys:  # evenodd
        g = g.symmetric_difference(p)
    return affinity.scale(g, 0.5, 0.5, origin=(0, 0)), EMPTY


# (enum name, function, KDoc)
GLYPHS = [
    ("Steps", steps, "Footprints walking up the sand (steps, cadence, stride)."),
    ("Distance", distance, "A route with a wavy wake to a map pin (distance)."),
    ("Calories", calories, "A flame over a line of sea (calories, active kcal)."),
    ("Intensity", intensity, "A lightning bolt over a breaking wave (intensity minutes)."),
    ("BodyBattery", body_battery, "An upright battery charged to a wavy water level (Body Battery)."),
    ("Sleep", sleep, "A crescent moon over a calm sea (sleep)."),
    ("HeartRate", heart_rate, "A heart with a wave across it (heart rate, resting heart rate)."),
    ("Hrv", hrv, "An outlined heart crossed by an uneven beat line (HRV)."),
    ("Stress", stress, "A gauge over choppy water (stress)."),
    ("Spo2", spo2, "A blood drop with oxygen bubbles rising (pulse ox, SpO2)."),
    ("Weight", weight, "A bathroom scale with a ripple on the platform (weight)."),
    ("Vo2Max", vo2max, "Two lung lobes over a wave line (VO2max)."),
    ("FitnessAge", fitness_age, "An hourglass running into a dune of sand (fitness age)."),
    ("Duration", duration, "A stopwatch holding a water level (duration, moving time, time on the water)."),
    ("Speed", speed, "A surfboard with speed lines (speed and pace)."),
    ("Elevation", elevation, "A swell peaking high with an up arrow (elevation gain)."),
    ("Power", power, "A lightning bolt in a ring (power)."),
    ("Training", training, "A target over a line of sea (training effect)."),
    ("Swim", swim, "A freestyle swimmer over a wave line (strokes, SWOLF)."),
    ("WaterTemp", water_temp, "A thermometer standing in the sea (water temperature)."),
    ("Waves", waves, "A breaking wave with its curling lip (wakesurf runs)."),
    ("SweatLoss", coconut, "The coconut with a straw (sweat loss)."),
]


# ---------------------------------------------------------------- output


def parts(name, fn):
    main, accent = fn()
    main = main.intersection(box(0, 0, 24, 24))
    if not accent.is_empty:
        accent = accent.intersection(box(0, 0, 24, 24)).difference(main.buffer(GAP * 0.999, quad_segs=12))
    return main, accent


def path_data(g) -> str:
    if g.is_empty:
        return ""
    polys = [p for p in getattr(g, "geoms", [g]) if isinstance(p, Polygon)]
    if isinstance(g, MultiPolygon) or isinstance(g, GeometryCollection):
        polys = []
        for p in g.geoms:
            polys.extend(p.geoms if isinstance(p, MultiPolygon) else [p] if isinstance(p, Polygon) else [])
    out = []
    for p in polys:
        if p.area < 0.05:
            continue
        for r in [p.exterior, *p.interiors]:
            pts = r.simplify(0.02).coords[:-1]
            out.append("M" + "L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + "Z")
    return "".join(out)


def svg_icon(main_d: str, accent_d: str, duo: bool, ink: str = "#000000") -> str:
    accent = (f'<path d="{accent_d}" fill="{ink}" fill-rule="evenodd"'
              f'{f" fill-opacity=\"{ACCENT_ALPHA}\"" if duo else ""}/>') if accent_d else ""
    return f'{accent}<path d="{main_d}" fill="{ink}" fill-rule="evenodd"/>'


def kotlin_vector(name: str, main_d: str, accent_d: str, duo: bool) -> list[str]:
    lines = [
        f"    val {name}: ImageVector by lazy {{",
        "        ImageVector.Builder(",
        f'            name = "{name}",',
        "            defaultWidth = 24.dp,",
        "            defaultHeight = 24.dp,",
        "            viewportWidth = 24f,",
        "            viewportHeight = 24f,",
        "        )",
    ]
    for d, alpha in ((accent_d, ACCENT_ALPHA if duo else 1.0), (main_d, 1.0)):
        if not d:
            continue
        lines += [
            "            .addPath(",
            f'                pathData = addPathNodes("{d}"),',
            "                pathFillType = PathFillType.EvenOdd,",
            "                fill = SolidColor(Color.Black),",
            f"                fillAlpha = {alpha:g}f,",
            "            )",
        ]
    lines += ["            .build()", "    }", ""]
    return lines


def coconut_color(name: str, file: str, doc: str) -> list[str]:
    svg = ET.parse(SRC / file).getroot()
    gen = Gen(svg)
    gen.emit(svg, {}, " " * 12)
    return [
        f"    /** {doc} */",
        f"    val {name}: ImageVector by lazy {{",
        f'        ImageVector.Builder(name = "{name}", defaultWidth = 48.dp, defaultHeight = 48.dp, '
        "viewportWidth = 48f, viewportHeight = 48f)",
        *gen.lines,
        "            .build()",
        "    }",
        "",
    ]


def generate(data) -> str:
    out = [
        "// GENERATED by tools/generate_metric_icons.py - do not edit. Drawn for the app (no third-party icon",
        "// data); the metric icon family of android/docs/design.md section 10.1.",
        '@file:Suppress("ktlint", "MaxLineLength")',
        "",
        "package io.github.saltboard.core.ui.art",
        "",
        "import androidx.compose.ui.geometry.Offset",
        "import androidx.compose.ui.graphics.Brush",
        "import androidx.compose.ui.graphics.Color",
        "import androidx.compose.ui.graphics.PathFillType",
        "import androidx.compose.ui.graphics.SolidColor",
        "import androidx.compose.ui.graphics.StrokeCap",
        "import androidx.compose.ui.graphics.StrokeJoin",
        "import androidx.compose.ui.graphics.vector.ImageVector",
        "import androidx.compose.ui.graphics.vector.addPathNodes",
        "import androidx.compose.ui.unit.dp",
        "",
        "/**",
        " * The surf-art metric icons (24 x 24). [mono] is one colour for M3E icon slots; [duo] draws the surf",
        f" * detail at {ACCENT_ALPHA:g} alpha for places that already use colour (rings, card headers). Both are",
        " * tinted by `Icon`. Mapping from metrics: `MetricGlyphs.kt`.",
        " */",
        "enum class MetricGlyph {",
    ]
    for name, _, doc in GLYPHS:
        out += [f"    /** {doc} */", f"    {name},", ""]
    out[-1:] = ["    ;", ""]
    out += [
        "    /** One colour at full alpha, tinted by `Icon`. */",
        "    val mono: ImageVector",
        "        get() = when (this) {",
        *[f"            {n} -> MetricIcons.{n}Mono" for n, _, _ in GLYPHS],
        "        }",
        "",
        "    /** The accent (surf detail) at reduced alpha, tinted by `Icon`. */",
        "    val duo: ImageVector",
        "        get() = when (this) {",
        *[f"            {n} -> MetricIcons.{n}Duo" for n, _, _ in GLYPHS],
        "        }",
        "}",
        "",
        "/** The vectors behind [MetricGlyph], and the full-colour coconut of the sweat-loss tile. */",
        "object MetricIcons {",
    ]
    for (name, _, _), (main_d, accent_d) in zip(GLYPHS, data):
        out += kotlin_vector(f"{name}Mono", main_d, accent_d, duo=False)
        out += kotlin_vector(f"{name}Duo", main_d, accent_d, duo=True)
    out += coconut_color("CoconutLight", "coconut-light.svg", "Coconut with a straw, light theme paints (sweat loss).")
    out += coconut_color("CoconutDark", "coconut-dark.svg", "Coconut with a straw, dark theme paints (sweat loss).")
    out[-1:] = ["}", ""]
    return "\n".join(out)


def contact_sheet(data, target: Path) -> None:
    import cairosvg

    cols = 4
    cell_w, cell_h = 400, 130
    rows = math.ceil(len(GLYPHS) / cols)
    themes = [("#F6FAF9", "#00677F", "#43474E", "light"), ("#111417", "#7FD0EC", "#C3C7CF", "dark")]
    width, height = cols * cell_w, len(themes) * (rows * cell_h + 40)
    body = ""
    y0 = 0
    for bg, accent_ink, mono_ink, label in themes:
        block_h = rows * cell_h + 40
        body += f'<rect x="0" y="{y0}" width="{width}" height="{block_h}" fill="{bg}"/>'
        body += (f'<text x="12" y="{y0 + 26}" font-family="sans-serif" font-size="18" fill="{mono_ink}">'
                 f"{label}: 48 px duo / mono, then 18 dp and 24 dp at 2x and 3x (mono)</text>")
        for i, ((name, _, _), (m, a)) in enumerate(zip(GLYPHS, data)):
            x = (i % cols) * cell_w + 12
            y = y0 + 40 + (i // cols) * cell_h
            body += f'<g transform="translate({x},{y}) scale(2)">{svg_icon(m, a, True, accent_ink)}</g>'
            body += f'<g transform="translate({x + 56},{y}) scale(2)">{svg_icon(m, a, False, mono_ink)}</g>'
            sx = x + 116
            for size in (36, 54, 48, 72):  # 18 dp @2x, 18 dp @3x, 24 dp @2x, 24 dp @3x
                body += (f'<g transform="translate({sx},{y}) scale({size / 24})">'
                         f"{svg_icon(m, a, False, mono_ink)}</g>")
                sx += size + 8
            body += (f'<text x="{x}" y="{y + 112}" font-family="sans-serif" font-size="15" '
                     f'fill="{mono_ink}">{name}</text>')
        y0 += block_h
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}">{body}</svg>'
    cairosvg.svg2png(bytestring=svg.encode(), write_to=str(target))


def main() -> None:
    data = []
    for name, fn, _ in GLYPHS:
        main_g, accent_g = parts(name, fn)
        data.append((path_data(main_g), path_data(accent_g)))
    SRC.mkdir(parents=True, exist_ok=True)
    for (name, _, _), (m, a) in zip(GLYPHS, data):
        slug = re.sub(r"(?<!^)(?=[A-Z])", "-", name).lower()
        for variant, duo in (("mono", False), ("duo", True)):
            (SRC / f"{slug}-{variant}.svg").write_text(
                '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="24" height="24">'
                f"{svg_icon(m, a, duo)}</svg>\n")
    OUT.write_text(SPDX_HEADER + generate(data))
    print(f"wrote {OUT} and {2 * len(GLYPHS)} SVGs")
    if "--preview" in sys.argv:
        contact_sheet(data, SRC / "contact-sheet.png")
        print(f"wrote {SRC / 'contact-sheet.png'}")


if __name__ == "__main__":
    main()
