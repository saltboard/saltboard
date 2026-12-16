# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Generate android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/ComparisonIcons.kt from design/comparisons/*.svg.

The playful comparison icons of docs/ux-activity-extras.md 1.5 (palm tree for elevation gain, pool for open-water
distance) as Compose ImageVectors: color variants with fixed paints, and one-color "mono" glyphs that take their tint
from `Icon`. The coconut with a straw is in the metric icon family (tools/generate_metric_icons.py, which reuses
the SVG reader below). Original art, no third-party data: the SVGs are drawn from scratch for Saltboard.

The SVGs are plain 48 x 48 artboards (path, ellipse, circle, rect, g, one linearGradient, one clipPath). Things an
ImageVector cannot express are converted here: ellipses and rounded rects become arc paths, a dashed stroke becomes
separate short strokes, group opacity is multiplied into each child's alpha. Edit the SVGs, then run:

    python3 tools/generate_comparison_icons.py
"""

from __future__ import annotations

import math
import re
import xml.etree.ElementTree as ET
from pathlib import Path

# SPDX header of the generated file (REUSE, CONTRIBUTING.md "Licence headers"). The year is the year the
# file was first generated: it stays on every regeneration, never the current year or a range.
# REUSE-IgnoreStart
SPDX_HEADER = (
    "// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors\n"
    "// SPDX-License-Identifier: Apache-2.0\n\n"
)
# REUSE-IgnoreEnd

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "design/comparisons"
OUT = ROOT / "android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/ComparisonIcons.kt"
NS = "{http://www.w3.org/2000/svg}"

ICONS = [
    ("PalmColor", "icon-palm-light.svg", "Palm tree with a height tick (elevation gain), fixed paints."),
    ("PalmMono", "icon-palm-mono.svg", "One-color palm glyph for the elevation tile; tinted by `Icon`."),
    ("PoolColor", "icon-pool-light.svg", "Pool with lane ropes (open-water distance), fixed paints."),
    ("PoolMono", "icon-pool-mono.svg", "One-color pool glyph for the distance tile; tinted by `Icon`."),
]


def color(value: str | None) -> str | None:
    if value is None or value == "none":
        return None
    value = value.strip()
    if value.startswith("#") and len(value) == 7:
        return "0xFF" + value[1:].upper()
    raise ValueError(f"unsupported color {value}")


def num(v: str) -> str:
    f = float(v)
    return f"{f:g}f" if "e" not in f"{f:g}" else f"{f:.4f}f"


def ellipse_path(cx: float, cy: float, rx: float, ry: float) -> str:
    return (f"M{cx - rx:g},{cy:g} A{rx:g},{ry:g} 0 1,0 {cx + rx:g},{cy:g} "
            f"A{rx:g},{ry:g} 0 1,0 {cx - rx:g},{cy:g} Z")


def rect_path(x: float, y: float, w: float, h: float, r: float) -> str:
    if r <= 0:
        return f"M{x:g},{y:g} H{x + w:g} V{y + h:g} H{x:g} Z"
    return (f"M{x + r:g},{y:g} H{x + w - r:g} A{r:g},{r:g} 0 0,1 {x + w:g},{y + r:g} V{y + h - r:g} "
            f"A{r:g},{r:g} 0 0,1 {x + w - r:g},{y + h:g} H{x + r:g} A{r:g},{r:g} 0 0,1 {x:g},{y + h - r:g} "
            f"V{y + r:g} A{r:g},{r:g} 0 0,1 {x + r:g},{y:g} Z")


def polyline_points(d: str) -> list[tuple[float, float]]:
    """Points of an M/L-only path (used for dashed strokes)."""
    tokens = re.findall(r"[ML]|-?\d*\.?\d+", d)
    pts, i = [], 0
    while i < len(tokens):
        if tokens[i] in ("M", "L"):
            i += 1
            continue
        pts.append((float(tokens[i]), float(tokens[i + 1])))
        i += 2
    return pts


def dashes(d: str, array: list[float], offset: float) -> list[str]:
    """Splits an M/L polyline into the visible dash segments of a stroke-dasharray (pattern walked explicitly)."""
    pts = polyline_points(d)
    lengths = [math.hypot(x1 - x0, y1 - y0) for (x0, y0), (x1, y1) in zip(pts, pts[1:])]
    total = sum(lengths)

    def point_at(s: float) -> tuple[float, float]:
        for (p0, p1), seg in zip(zip(pts, pts[1:]), lengths):
            if s <= seg or seg == lengths[-1]:
                f = min(1.0, s / seg) if seg > 0 else 0.0
                return p0[0] + (p1[0] - p0[0]) * f, p0[1] + (p1[1] - p0[1]) * f
            s -= seg
        return pts[-1]

    def corners_between(a: float, b: float) -> list[tuple[float, float]]:
        out, acc = [], 0.0
        for i, seg in enumerate(lengths[:-1]):
            acc += seg
            if a < acc < b:
                out.append(pts[i + 1])
        return out

    out = []
    pos = -offset
    i = 0
    while pos < total:
        length = array[i % len(array)]
        if i % 2 == 0:
            a, b = max(pos, 0.0), min(pos + length, total)
            if b > a:
                chain = [point_at(a), *corners_between(a, b), point_at(b)]
                out.append("M" + " L".join(f"{x:.3f},{y:.3f}" for x, y in chain))
        pos += length
        i += 1
    return out


class Gen:
    def __init__(self, svg: ET.Element):
        self.grads: dict[str, str] = {}
        self.clips: dict[str, str] = {}
        self.lines: list[str] = []
        for grad in svg.iter(NS + "linearGradient"):
            stops = ", ".join(
                f"{float(s.get('offset')):g}f to Color({color(s.get('stop-color'))})" for s in grad.findall(NS + "stop"))
            self.grads[grad.get("id")] = (
                f"Brush.linearGradient({stops}, start = Offset({num(grad.get('x1'))}, {num(grad.get('y1'))}), "
                f"end = Offset({num(grad.get('x2'))}, {num(grad.get('y2'))}))")
        for clip in svg.iter(NS + "clipPath"):
            self.clips[clip.get("id")] = clip.find(NS + "path").get("d")

    def paint(self, value: str | None) -> str | None:
        if value is None or value == "none":
            return None
        m = re.match(r"url\(#(.+)\)", value)
        if m:
            return self.grads[m.group(1)]
        return f"SolidColor(Color({color(value)}))"

    def emit(self, el: ET.Element, inherited: dict[str, str], indent: str) -> None:
        tag = el.tag.replace(NS, "")
        attrs = {**inherited, **{k: v for k, v in el.attrib.items() if k not in ("d", "id", "clip-path", "x", "y",
                                                                                   "width", "height", "rx", "ry",
                                                                                   "cx", "cy", "r")}}
        # Opacity multiplies down the tree.
        attrs["opacity"] = str(float(inherited.get("opacity", "1")) * float(el.get("opacity", "1")))
        if tag in ("defs", "linearGradient", "clipPath", "stop"):
            return
        if tag in ("g", "svg"):
            clip = el.get("clip-path")
            if clip:
                cid = re.match(r"url\(#(.+)\)", clip).group(1)
                self.lines.append(f'{indent}.addGroup(clipPathData = addPathNodes("{self.clips[cid]}"))')
            for child in el:
                self.emit(child, attrs, indent)
            if clip:
                self.lines.append(f"{indent}.clearGroup()")
            return
        if tag == "path":
            d = el.get("d")
        elif tag == "ellipse":
            d = ellipse_path(float(el.get("cx")), float(el.get("cy")), float(el.get("rx")), float(el.get("ry")))
        elif tag == "circle":
            r = float(el.get("r"))
            d = ellipse_path(float(el.get("cx")), float(el.get("cy")), r, r)
        elif tag == "rect":
            d = rect_path(float(el.get("x")), float(el.get("y")), float(el.get("width")), float(el.get("height")),
                          float(el.get("rx", "0")))
        else:
            raise ValueError(f"unsupported element {tag}")
        alpha = float(attrs.get("opacity", "1"))
        fill = self.paint(attrs.get("fill", "#000000" if "stroke" not in attrs else "none"))
        stroke = self.paint(attrs.get("stroke"))
        width = attrs.get("stroke-width", "1")
        cap = {"round": "StrokeCap.Round", "square": "StrokeCap.Square"}.get(attrs.get("stroke-linecap"), "StrokeCap.Butt")
        join = {"round": "StrokeJoin.Round", "bevel": "StrokeJoin.Bevel"}.get(attrs.get("stroke-linejoin"), "StrokeJoin.Miter")
        rule = "PathFillType.EvenOdd" if attrs.get("fill-rule") == "evenodd" else "PathFillType.NonZero"
        dash = attrs.get("stroke-dasharray")
        paths = [d]
        if dash and stroke:
            paths = dashes(d, [float(x) for x in dash.replace(",", " ").split()], float(attrs.get("stroke-dashoffset", "0")))
        for p in paths:
            args = [f'pathData = addPathNodes("{p}")', f"pathFillType = {rule}"]
            if fill and not (dash and stroke):
                args += [f"fill = {fill}", f"fillAlpha = {alpha:g}f"]
            if stroke:
                args += [f"stroke = {stroke}", f"strokeAlpha = {alpha:g}f", f"strokeLineWidth = {num(width)}",
                         f"strokeLineCap = {cap}", f"strokeLineJoin = {join}"]
            self.lines.append(f"{indent}.addPath(" + ", ".join(args) + ")")


def generate() -> str:
    out = [
        "// GENERATED by tools/generate_comparison_icons.py from design/comparisons/*.svg - do not edit.",
        "// Comparison icons of docs/ux-activity-extras.md 1.5 (48 x 48 viewport).",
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
        "/** Comparison icons; the `*Mono` ones are one-color glyphs tinted by `Icon`, the others have fixed paints. */",
        "object ComparisonIcons {",
    ]
    for name, file, doc in ICONS:
        svg = ET.parse(SRC / file).getroot()
        gen = Gen(svg)
        gen.emit(svg, {}, " " * 12)
        out += [
            f"    /** {doc} */",
            f"    val {name}: ImageVector by lazy {{",
            f'        ImageVector.Builder(name = "{name}", defaultWidth = 48.dp, defaultHeight = 48.dp, '
            "viewportWidth = 48f, viewportHeight = 48f)",
            *gen.lines,
            "            .build()",
            "    }",
            "",
        ]
    out[-1:] = ["}", ""]
    return "\n".join(out).replace("\n\n\n", "\n\n")


if __name__ == "__main__":
    OUT.write_text(SPDX_HEADER + generate())
    print(f"wrote {OUT}")
