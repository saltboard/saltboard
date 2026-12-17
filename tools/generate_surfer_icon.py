# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Generate android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/SurferIcons.kt: the Activities tab glyph.

A surfer on a board riding a wave, drawn from scratch here (no third-party icon data, so nothing to add to NOTICE),
in the Material Symbols manner: 24 x 24 grid, 2-unit strokes, round caps, one colour tinted by the caller.
- The surfer is the hero (a solid wave would dominate and cramp the surfer in a corner): centred, riding right,
  board under the feet with the nose a touch down, knees bent, hips back, chest up, arms out for balance.
- The wave is a light supporting element: one 1.8-unit wavy water line under the board, identical in both states.
- SurferFilledIcon (selected): solid figure and solid board.
- SurferOutlinedIcon (unselected): the same figure, the board as a 1-unit outline (the figure is too thin to
  outline, as in Material's own figure icons).
The water line is cut back 1 unit around the surfer and the board, so the figure stays separate at 24 dp.

Usage: python3 tools/generate_surfer_icon.py [--preview out.png [--compare DIR]]
  (needs shapely; cairosvg for --preview). --compare DIR draws the other tab icons next to it from Material icon
  SVGs in DIR named <icon>_materialicons.svg and <icon>_materialiconsoutlined.svg (icon = today, date_range,
  calendar_month, directions_run), e.g. from github.com/google/material-design-icons src/action/<icon>/.
Check the preview at real size (24 and 48 px, the 2x/3x nav bar) in light and dark before shipping a change.
"""

from __future__ import annotations

import math
import re
import sys
from pathlib import Path

from shapely import affinity
from shapely.geometry import LineString, MultiPolygon, Point, Polygon
from shapely.ops import unary_union

# SPDX header of the generated file (REUSE, CONTRIBUTING.md "Licence headers"). The year is the year the
# file was first generated: it stays on every regeneration, never the current year or a range.
# REUSE-IgnoreStart
SPDX_HEADER = (
    "// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors\n"
    "// SPDX-License-Identifier: Apache-2.0\n\n"
)
# REUSE-IgnoreEnd

OUT = Path(__file__).resolve().parent.parent / "android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/SurferIcons.kt"

STROKE = 2.0  # Material Symbols stroke at weight 400
GAP = 1.0  # clearance cut into the wave around the surfer and the board


def bez(p0, p1, p2, p3, n=32):
    """Points of a cubic Bezier curve."""
    pts = []
    for i in range(n + 1):
        t = i / n
        a, b, c, d = (1 - t) ** 3, 3 * (1 - t) ** 2 * t, 3 * (1 - t) * t**2, t**3
        pts.append((a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0], a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1]))
    return pts


def path(*segs):
    """Joins point lists that share their end/start points."""
    out = []
    for s in segs:
        out.extend(s if not out else s[1:])
    return out


def line(pts, w=STROKE):
    return LineString(pts).buffer(w / 2, cap_style="round", join_style="round", quad_segs=12)


def disc(x, y, r):
    return Point(x, y).buffer(r, quad_segs=24)


def board_shape(nose, tail, width):
    """A surfboard outline: pointed nose at [nose], round tail at [tail], widest a little behind the middle."""
    n = 60
    length = math.dist(nose, tail)
    top = []
    for i in range(n + 1):
        u = i / n
        top.append((u * length, (math.sin(math.pi * u) ** 0.6) * (1 - 0.25 * (1 - u)) * width / 2))
    g = Polygon(top + [(x, -y) for x, y in reversed(top)]).buffer(0)
    angle = math.degrees(math.atan2(tail[1] - nose[1], tail[0] - nose[0]))
    return affinity.translate(affinity.rotate(g, angle, origin=(0, 0)), *nose)


def figure():
    """The rider, the hero of the glyph, travelling right: chest up, knees bent, hips back over the tail, arms out."""
    head = disc(13.4, 3.6, 2.0)
    torso = line([(11.4, 10.8), (12.8, 7.0)], 2.8)
    arms = line([(6.2, 10.0), (8.8, 8.0), (12.8, 7.0), (16.0, 7.6), (19.4, 9.6)], 2.0)
    legs = line([(8.4, 15.8), (8.6, 13.0), (11.4, 10.8), (14.6, 12.6), (15.8, 15.8)], 2.2)
    return unary_union([head, torso, arms, legs])


def board(filled: bool):
    """The board under the feet, nose right and a touch down. Outlined: a 1-unit outline of the same shape."""
    b = board_shape((22.4, 17.9), (3.4, 17.1), 3.4)
    return b if filled else b.difference(b.buffer(-1.0, quad_segs=12))


def wave_line():
    """A light wave line under the board: one 1.8-unit stroke with two soft swells, the way Material draws water."""
    pts = []
    for i in range(121):
        x = 1.4 + 21.2 * i / 120
        u = (x - 1.4) / 10.6
        y = 21.4 - 0.9 * math.sin(2 * math.pi * u - 0.4)
        pts.append((x, y))
    return line(pts, 1.8)


def glyph(filled: bool):
    fig, deck = figure(), board(filled)
    wave = wave_line().difference(unary_union([fig, board(True)]).buffer(GAP, quad_segs=12))
    return unary_union([wave, deck.difference(fig.buffer(GAP * 0.0001)), fig])


def path_data(g) -> str:
    polys = list(g.geoms) if isinstance(g, MultiPolygon) else [g]
    out = []
    for p in polys:
        for ring in [p.exterior, *p.interiors]:
            pts = ring.simplify(0.02).coords[:-1]
            out.append("M" + "L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + "Z")
    return "".join(out)


def vector(name: str, kdoc: str, d: str) -> str:
    return f'''/**
{kdoc}
 */
val {name}: ImageVector by lazy {{
    ImageVector.Builder(
        name = "{name.removesuffix("Icon")}",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
        .addPath(
            pathData = addPathNodes(
                "{d}",
            ),
            pathFillType = PathFillType.EvenOdd,
            fill = SolidColor(Color.Black),
        )
        .build()
}}
'''


def kotlin(filled: str, outlined: str) -> str:
    return (
        """package io.github.saltboard.core.ui.art

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// GENERATED by tools/generate_surfer_icon.py; edit the script, not this file. Drawn for the app (no
// third-party icon data). Tinted by the caller (`Icon` uses LocalContentColor).

"""
        + vector(
            "SurferFilledIcon",
            " * A surfer on a solid board over a wavy water line: the selected Activities tab (Material filled\n"
            " * style).",
            filled,
        )
        + "\n"
        + vector(
            "SurferOutlinedIcon",
            " * A surfer on an outlined board over a wavy water line: the unselected Activities tab (Material\n"
            " * outlined style) and the empty Activities list.",
            outlined,
        )
    )


def _material(folder: Path, name: str) -> str:
    txt = (folder / f"{name}.svg").read_text()
    ds = [d for d in re.findall(r'<path d="([^"]+)"', txt) if not re.fullmatch(r"M0 0h24v24H0(V0)?z", d)]
    return " ".join(ds)


def _icon(d: str, x: float, y: float, size: float, ink: str) -> str:
    return f'<g transform="translate({x},{y}) scale({size / 24})"><path d="{d}" fill="{ink}" fill-rule="evenodd"/></g>'


def preview(target: str, filled: str, outlined: str, compare: Path | None) -> None:
    """Light and dark: the glyph large, an icon strip at 24 and 48 px, the M3E bar and the floating tab bar at 3x."""
    import cairosvg

    tabs = []
    if compare:
        for icon in ["today", "date_range", "calendar_month"]:
            tabs.append((_material(compare, f"{icon}_materialicons"), _material(compare, f"{icon}_materialiconsoutlined")))
    tabs.append((filled, outlined))
    runner = (
        (_material(compare, "directions_run_materialicons"), _material(compare, "directions_run_materialiconsoutlined"))
        if compare
        else None
    )
    # surface, onSurfaceVariant, secondaryContainer, onSecondaryContainer, translucent tint, page behind the bar
    themes = [
        ("#F4FBF8", "#3F4946", "#CCE8E2", "#05201C", "#FFFFFF", ("#7FD3C4", "#F6C28B")),
        ("#0E1513", "#BEC9C5", "#334B47", "#CCE8E2", "#1B2422", ("#0D5E54", "#7A3E1C")),
    ]
    width, height = 1240, 470
    out = ""
    for t, (bg, ink, pill, sel, tint, page) in enumerate(themes):
        y0 = t * height
        out += f'<rect x="0" y="{y0}" width="{width}" height="{height}" fill="{bg}"/>'
        out += _icon(filled, 20, y0 + 20, 192, sel if t else ink)
        out += _icon(outlined, 232, y0 + 20, 192, ink)
        # Icon strip, outlined then filled (the Material running icon last, for comparison), at 24 px (1x) and 48 px (2x).
        for k, size in enumerate([24, 48]):
            yy = y0 + 24 + k * 50
            row = tabs + ([runner] if runner else [])
            for i, (f, o) in enumerate(row):
                out += _icon(o, 460 + i * (size + 16), yy, size, ink)
                out += _icon(f, 860 + i * (size + 16), yy, size, ink)
        # M3E navigation bar at 3x (72 px icons), the last tab selected, then the first one.
        for r, chosen in enumerate([len(tabs) - 1, 0]):
            yy = y0 + 150 + r * 110
            out += f'<rect x="440" y="{yy - 18}" width="780" height="104" fill="{bg}" stroke="{ink}" stroke-opacity="0.15"/>'
            for i, (f, o) in enumerate(tabs):
                cx = 440 + 780 / len(tabs) * (i + 0.5)
                if i == chosen:
                    out += f'<rect x="{cx - 84}" y="{yy - 12}" width="168" height="96" rx="48" fill="{pill}"/>'
                out += _icon(f if i == chosen else o, cx - 36, yy, 72, sel if i == chosen else ink)
        # Floating tab bar at 2x over a colourful page.
        yy = y0 + 380
        out += (
            f'<defs><linearGradient id="g{t}" x1="0" x2="1"><stop offset="0" stop-color="{page[0]}"/>'
            f'<stop offset="1" stop-color="{page[1]}"/></linearGradient></defs>'
            f'<rect x="20" y="{yy - 20}" width="{width - 40}" height="80" fill="url(#g{t})"/>'
            f'<rect x="40" y="{yy - 12}" width="{width - 80}" height="64" rx="32" fill="{tint}" fill-opacity="0.55"/>'
        )
        for i, (f, o) in enumerate(tabs):
            cx = 40 + (width - 80) / len(tabs) * (i + 0.5)
            chosen = i == len(tabs) - 1
            if chosen:
                out += f'<rect x="{cx - 90}" y="{yy - 8}" width="180" height="56" rx="28" fill="{pill}" fill-opacity="0.9"/>'
            out += _icon(f if chosen else o, cx - 24, yy, 48, sel if chosen else ("#191C1B" if t == 0 else "#E0E3E1"))
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{2 * height}">{out}</svg>'
    cairosvg.svg2png(bytestring=svg.encode(), write_to=target)


def main() -> None:
    filled = path_data(glyph(True))
    outlined = path_data(glyph(False))
    if "--preview" in sys.argv:
        compare = Path(sys.argv[sys.argv.index("--compare") + 1]) if "--compare" in sys.argv else None
        preview(sys.argv[sys.argv.index("--preview") + 1], filled, outlined, compare)
    OUT.write_text(SPDX_HEADER + kotlin(filled, outlined))
    print(f"wrote {OUT} ({len(filled)} + {len(outlined)} chars of path data)")


if __name__ == "__main__":
    main()
