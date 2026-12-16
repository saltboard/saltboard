# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Generate the water-sport activity-type icons (android/docs/design.md section 10.2).

Writes android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/WaterSportIcons.kt: one filled 24 x 24
ImageVector per board/boat water sport and `SportMotif.typeIcon()`, which `ActivityGlyph` shows instead of the
group's generic Material "Surfing" icon. With --preview also design/icons/sport-types/preview.png: before (Material
"Surfing" for every water sport) and after, in the activity glyph (Cookie9 tint + water accent) at 24 and 48 dp,
light and dark, plus the large glyphs.

The Material surfer leans forward as if diving under the water, with the hips bent the wrong way. So every rider
here follows design/sport-art/README.md, Figure rules:
- the rider travels right and faces the nose; fins sit under the tail (left), never the nose; twin-tips are
  symmetric with a fin at each end;
- board riders stand upright-ish: chest up, torso over the board, knees slightly bent, hips pushed back toward
  the tail (never a forward dive), arms out for balance; towed riders lean back against the rope with the handle
  at the hips and arms nearly straight;
- equipment to scale as far as 24 dp allows: the kite high on long lines, the windsurf sail taller than the
  sailor with its clew toward the tail, the SUP paddle about the rider's height plus a hand.

All art is drawn here from scratch (no third-party icon data, nothing for NOTICE), in the Material filled manner:
24 x 24 grid, one colour tinted by the caller, limbs about 2 units, gaps of [GAP] where parts overlap.

Usage: python3 tools/generate_water_sport_icons.py [--preview]   (needs shapely; cairosvg for --preview)
"""

from __future__ import annotations

import math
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

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/WaterSportIcons.kt"
PREVIEW = ROOT / "design/icons/sport-types/preview.png"

GAP = 0.9  # clearance cut into equipment around the rider, so the figure stays separate at 24 dp
LIMB = 2.2
ARM = 1.9
TORSO = 2.8
HEAD = 1.9

# Material "Surfing" (Apache-2.0, already in the app through material-icons-extended): the "before" column only.
MATERIAL_SURFING = (
    "M21,23c-1.03,0-2.06-0.25-3-0.75h0c-1.89,1-4.11,1-6,0c-1.89,1-4.11,1-6,0C5.05,22.75,4.03,23,3,23H2l0-2h1 "
    "c1.04,0,2.08-0.35,3-1c1.83,1.3,4.17,1.3,6,0c1.83,1.3,4.17,1.3,6,0c0.91,0.65,1.96,1,3,1h1v2H21z M17,1.5c-1.1,0-2,"
    "0.9-2,2 s0.9,2,2,2s2-0.9,2-2S18.1,1.5,17,1.5z M14.43,8.48L12.18,10L16,13v3.84c0.53,0.38,1.03,0.78,1.49,1.17C16.81,"
    "18.59,15.94,19,15,19 c-1.2,0-2.27-0.66-3-1.5c-0.73,0.84-1.8,1.5-3,1.5c-0.33,0-0.65-0.05-0.96-0.14C5.19,16.9,3,"
    "14.72,3,13.28C3,12.25,4.01,12,4.85,12 c0.98,0,2.28,0.31,3.7,0.83l-0.53-3.1C7.91,9.06,8.2,8.35,8.8,7.94l2.15-1.45"
    "l-2-0.37L6.13,8.05L5,6.4L8.5,4l5.55,1.03 c0.45,0.09,0.93,0.37,1.22,0.89l0.88,1.55C17.01,8.98,18.64,10,20.5,10v2C17.91,"
    "12,15.64,10.58,14.43,8.48z M10.3,11.1l0.44,2.65 c0.92,0.42,2.48,1.27,3.26,1.75V14L10.3,11.1z"
)


# ---------------------------------------------------------------- geometry helpers


def disc(x, y, r):
    return Point(x, y).buffer(r, quad_segs=24)


def line(pts, w=LIMB):
    return LineString(pts).buffer(w / 2, cap_style="round", join_style="round", quad_segs=12)


def poly(pts):
    return Polygon(pts).buffer(0)


def bez(p0, p1, p2, p3, n=32):
    pts = []
    for i in range(n + 1):
        t = i / n
        a, b, c, d = (1 - t) ** 3, 3 * (1 - t) ** 2 * t, 3 * (1 - t) * t**2, t**3
        pts.append((a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0], a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1]))
    return pts


def wave_line(x0, x1, y, amp=0.6, length=5.0, w=1.8):
    n = 80
    pts = [(x0 + (x1 - x0) * i / n, y + amp * math.sin(2 * math.pi * (x0 + (x1 - x0) * i / n) / length)) for i in range(n + 1)]
    return line(pts, w)


def board(tail, nose, width, twin=False, rocker=0.5):
    """Side view of a board from [tail] to [nose]: a slim deck with the nose kicked up by [rocker] (both ends if
    [twin]). Returns the board outline."""
    length = math.dist(tail, nose)
    n = 48
    top, bot = [], []
    for i in range(n + 1):
        u = i / n
        kick = rocker * max(0.0, (u - 0.8) / 0.2) ** 2
        if twin:
            kick = max(kick, rocker * max(0.0, (0.2 - u) / 0.2) ** 2)
        half = width / 2 * (0.55 + 0.45 * math.sin(math.pi * min(1.0, max(0.0, u))) ** 0.35)
        top.append((u * length, -kick - half))
        bot.append((u * length, -kick + half))
    g = poly(top + bot[::-1]).buffer(0.25, quad_segs=8).buffer(-0.25, quad_segs=8)
    angle = math.degrees(math.atan2(nose[1] - tail[1], nose[0] - tail[0]))
    return affinity.translate(affinity.rotate(g, angle, origin=(0, 0)), *tail)


def fin(x, y, h=1.6, w=1.4):
    """A fin hanging under the board at (x, y) (its root), raked back toward the tail (left)."""
    return poly([(x + w / 2, y), (x - w / 2, y), (x - w * 0.9, y + h), (x - w * 0.35, y + h * 0.9)])


def rider(head, shoulder, hip, back_knee, back_foot, front_knee, front_foot, back_hand, front_hand,
          back_elbow=None, front_elbow=None):
    """A one-colour figure posed by its joints (screen coordinates, y down)."""
    arms_back = [back_hand] + ([back_elbow] if back_elbow else []) + [shoulder]
    arms_front = [shoulder] + ([front_elbow] if front_elbow else []) + [front_hand]
    return unary_union([
        disc(*head, HEAD),
        line([hip, shoulder], TORSO),
        line(arms_back + arms_front[1:], ARM),
        line([back_foot, back_knee, hip, front_knee, front_foot], LIMB),
    ])


def compose(figure, *equipment):
    """Equipment cut back [GAP] around the figure, then the figure on top."""
    eq = unary_union(list(equipment))
    return unary_union([eq.difference(figure.buffer(GAP, quad_segs=12)), figure])


# ---------------------------------------------------------------- glyphs


def surf_rider(back_hand=(7.6, 12.0)):
    """Wakesurf and surf: an upright surfer riding right. Chest up, torso over the board, knees slightly bent, hips
    back over the tail, arms out; board level with a fin under the tail."""
    fig = rider(head=(12.7, 4.3), shoulder=(12.2, 7.5), hip=(10.6, 12.0),
                back_knee=(8.4, 14.4), back_foot=(7.8, 17.4), front_knee=(13.6, 14.0), front_foot=(15.0, 17.4),
                back_hand=back_hand, back_elbow=(9.8, 9.4), front_hand=(18.6, 8.8), front_elbow=(15.8, 8.0))
    deck = board((3.0, 19.0), (21.6, 19.0), 1.9)
    return fig, [deck, fin(5.2, 19.6)]


def wakesurf():
    fig, eq = surf_rider()
    return compose(fig, *eq)


def surf():
    """The surfer of [wakesurf] with a small breaking crest behind him (left), its lip curling toward him."""
    fig, eq = surf_rider(back_hand=(8.0, 9.4))
    outline = (bez((0.0, 18.6), (0.8, 18.2), (0.4, 12.6), (2.4, 11.2))
               + bez((2.4, 11.2), (4.2, 10.0), (6.4, 11.0), (5.8, 12.9))[1:]
               + bez((5.8, 12.9), (5.4, 14.0), (4.2, 14.0), (4.2, 13.2))[1:]
               + bez((4.2, 13.2), (3.0, 14.4), (3.0, 16.6), (4.0, 18.6))[1:])
    crest = poly(outline).buffer(0.25, quad_segs=8).buffer(-0.25, quad_segs=8)
    return compose(fig, *eq, crest)


def towed(head, shoulder, hip, back_knee, back_foot, front_knee, front_foot, handle):
    """A towed rider leaning back against the rope: both arms nearly straight to the handle at the hips."""
    fig = rider(head, shoulder, hip, back_knee, back_foot, front_knee, front_foot, handle, handle)
    return fig


def wakeboard():
    """Twin-tip with a fin at each end, rider leaning back (away from the boat on the right), handle at the hips,
    rope to the right edge."""
    handle = (14.6, 12.0)
    fig = towed(head=(8.4, 4.6), shoulder=(9.0, 7.8), hip=(10.0, 12.4), back_knee=(8.6, 15.0), back_foot=(7.4, 17.6),
                front_knee=(13.0, 14.6), front_foot=(14.4, 17.6), handle=handle)
    deck = board((4.0, 19.0), (18.0, 19.0), 1.8, twin=True, rocker=0.7)
    rope = line([(15.6, 11.8), (23.2, 9.6)], 1.1)
    bar = line([(14.8, 10.6), (14.8, 13.4)], 1.4)
    return compose(fig, deck, fin(6.0, 19.6, 1.3, 1.2), fin(16.8, 19.6, 1.3, 1.2), rope, bar)


def waterski():
    """One ski seen from the side (the pair overlaps), tip curved up toward the boat; the skier leans back,
    knees bent, handle at the hips, rope to the right."""
    handle = (15.0, 12.2)
    fig = towed(head=(8.8, 4.4), shoulder=(9.4, 7.6), hip=(10.6, 12.4), back_knee=(9.4, 15.0), back_foot=(9.4, 17.8),
                front_knee=(13.4, 14.8), front_foot=(13.4, 17.8), handle=handle)
    ski = board((3.6, 19.2), (21.2, 19.2), 1.4, rocker=1.6)
    rope = line([(16.0, 12.0), (23.2, 9.8)], 1.1)
    bar = line([(15.2, 10.8), (15.2, 13.6)], 1.4)
    return compose(fig, ski, fin(6.0, 19.6, 1.2, 1.2), rope, bar)


def kitesurf():
    """A crescent kite high at the top right on long lines to a bar in front of the hips; the rider leans back
    against it on a twin-tip."""
    fig = towed(head=(6.6, 9.4), shoulder=(7.2, 12.0), hip=(8.2, 15.2), back_knee=(7.0, 17.4), back_foot=(5.8, 19.4),
                front_knee=(10.6, 17.2), front_foot=(11.8, 19.4), handle=(11.4, 14.4))
    deck = board((2.8, 20.8), (14.8, 20.8), 1.6, twin=True, rocker=0.6)
    outer = bez((10.4, 6.2), (11.0, -0.6), (22.2, -1.0), (23.0, 6.6))
    inner = bez((23.0, 6.6), (20.4, 4.6), (13.4, 4.4), (10.4, 6.2))
    kite = poly(outer + inner[1:])
    lines = unary_union([line([(11.4, 14.4), (11.0, 6.6)], 0.8), line([(11.4, 14.4), (22.4, 6.8)], 0.8)])
    bar = line([(10.6, 14.4), (12.4, 14.4)], 1.4)
    return compose(fig, deck, kite, lines, bar)


def windsurf():
    """Board travelling right, mast foot ahead of the middle, the sail taller than the sailor with its clew toward
    the tail; the sailor stands behind the mast, hands on the boom, leaning back."""
    fig = rider(head=(9.0, 6.6), shoulder=(9.4, 9.6), hip=(9.4, 13.6), back_knee=(7.6, 15.8), back_foot=(7.0, 18.0),
                front_knee=(11.6, 15.8), front_foot=(12.4, 18.0), back_hand=(12.8, 10.8), front_hand=(14.6, 10.2),
                back_elbow=(11.0, 11.4), front_elbow=(12.2, 9.4))
    deck = board((2.2, 19.4), (22.0, 19.4), 1.8)
    mast_foot, mast_top = (15.6, 18.6), (15.0, 0.8)
    sail = poly([mast_top, (15.6, 17.2), (5.2, 16.2), (4.4, 15.2)] + bez((4.4, 15.2), (7.0, 8.4), (11.0, 3.4), mast_top)[1:])
    mast = line([mast_top, mast_foot], 1.2)
    return compose(fig, deck, fin(4.6, 20.0), sail, mast)


def wingfoil():
    """The board flying on its foil: mast a little behind the middle, front wing toward the nose, stabiliser at the
    back; the rider holds the wing up and ahead with both hands."""
    fig = rider(head=(10.2, 6.2), shoulder=(10.0, 9.2), hip=(8.8, 12.8), back_knee=(7.0, 14.4), back_foot=(6.6, 16.4),
                front_knee=(11.6, 14.0), front_foot=(12.2, 16.4), back_hand=(14.2, 8.0), front_hand=(16.2, 9.4),
                back_elbow=(12.2, 8.0), front_elbow=(13.2, 10.0))
    deck = board((3.4, 17.8), (17.6, 17.8), 1.8)
    mast = line([(11.0, 18.6), (11.6, 22.0)], 1.1)
    front_wing = line([(10.4, 22.2), (15.4, 22.2)], 1.2)
    stab = line([(7.6, 22.0), (9.8, 22.0)], 0.9)
    fuse = line([(8.0, 22.1), (14.4, 22.1)], 0.7)
    wing = poly(bez((13.4, 6.4), (15.0, 0.6), (21.6, 1.2), (23.0, 5.0)) + bez((23.0, 5.0), (21.6, 9.6), (17.6, 11.2), (15.8, 10.6))[1:]
                + [(14.8, 9.4)])
    strut = line([(14.6, 8.6), (21.6, 3.4)], 0.7)
    return compose(fig, deck, mast, front_wing, stab, fuse, wing.difference(strut))


def foil():
    """A surf or e-foil rider flying above the water: surf stance over a short board, arms out for balance, the
    mast (about half the rider's height) under the front foot, front wing toward the nose, stabiliser at the back."""
    fig = rider(head=(13.0, 3.4), shoulder=(12.6, 6.4), hip=(11.2, 10.4), back_knee=(9.0, 11.8), back_foot=(8.4, 14.2),
                front_knee=(14.0, 11.6), front_foot=(14.6, 14.2), back_hand=(7.2, 8.6), front_hand=(18.4, 7.4),
                back_elbow=(9.6, 7.4), front_elbow=(15.8, 6.8))
    deck = board((5.4, 15.6), (18.0, 15.6), 1.8)
    mast = line([(12.4, 16.4), (13.0, 21.4)], 1.1)
    front_wing = line([(11.8, 21.6), (17.2, 21.6)], 1.2)
    stab = line([(7.4, 21.4), (9.6, 21.4)], 0.9)
    fuse = line([(7.8, 21.5), (15.8, 21.5)], 0.7)
    return compose(fig, deck, mast, front_wing, stab, fuse)


def sup():
    """An upright paddler on a long board: feet parallel, top hand on the T-grip, lower hand a quarter down the
    shaft, paddle about the rider's height plus a hand with its blade in the water ahead of the feet."""
    fig = rider(head=(10.6, 3.6), shoulder=(10.8, 6.8), hip=(10.0, 11.6), back_knee=(9.6, 14.6), back_foot=(9.6, 17.8),
                front_knee=(11.6, 14.6), front_foot=(11.8, 17.8), back_hand=(13.6, 4.0), front_hand=(15.4, 10.2),
                back_elbow=(12.6, 6.0), front_elbow=(13.4, 9.4))
    deck = board((1.8, 19.2), (22.4, 19.2), 1.8, rocker=0.6)
    shaft = line([(13.4, 3.2), (17.8, 18.6)], 1.1)
    grip = line([(12.4, 3.4), (14.4, 2.8)], 1.3)
    blade = poly([(17.0, 17.4), (18.8, 16.9), (20.0, 21.6), (18.2, 22.2)]).buffer(0.3)
    return compose(fig, deck, fin(4.2, 19.8), shaft, grip, blade)


GLYPHS = [
    ("Wakesurf", wakesurf, "A ropeless wakesurfer riding right: chest up, hips back, arms out, fin at the tail."),
    ("Surf", surf, "The same surfer with a small breaking crest behind him."),
    ("Wakeboard", wakeboard, "A wakeboarder on a twin-tip leaning back against the rope, handle at the hips."),
    ("Waterski", waterski, "A water-skier leaning back, ski tip up, handle at the hips."),
    ("Kitesurf", kitesurf, "A kitesurfer on a twin-tip leaning back, a crescent kite high on long lines."),
    ("Windsurf", windsurf, "A windsurfer before a sail taller than him, its clew toward the tail."),
    ("Wingfoil", wingfoil, "A wing foiler on a board flying on its foil, holding the wing up and ahead."),
    ("Foil", foil, "A surf or e-foil rider flying on the foil, arms out, no wing or kite."),
    ("Sup", sup, "An upright stand-up paddler, paddle blade in the water ahead of the feet."),
]


# ---------------------------------------------------------------- output


def path_data(g) -> str:
    polys = list(g.geoms) if isinstance(g, MultiPolygon) else [g]
    out = []
    for p in polys:
        if p.geom_type != "Polygon" or p.area < 0.05:
            continue
        for ring in [p.exterior, *p.interiors]:
            pts = ring.simplify(0.02).coords[:-1]
            out.append("M" + "L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + "Z")
    return "".join(out)


def kotlin(data: list[tuple[str, str, str]]) -> str:
    out = [
        "package io.github.saltboard.core.ui.art",
        "",
        "import androidx.compose.ui.graphics.Color",
        "import androidx.compose.ui.graphics.PathFillType",
        "import androidx.compose.ui.graphics.SolidColor",
        "import androidx.compose.ui.graphics.vector.ImageVector",
        "import androidx.compose.ui.graphics.vector.addPathNodes",
        "import androidx.compose.ui.unit.dp",
        "",
        "// GENERATED by tools/generate_water_sport_icons.py; edit the script, not this file. Drawn for",
        "// the app (no third-party icon data). Riders follow design/sport-art/README.md, Figure rules. Tinted by the",
        "// caller.",
        "",
        "/** Filled 24 dp activity-type icons of the board and boat water sports (design.md 10.2). */",
        "object WaterSportIcons {",
    ]
    for name, doc, d in data:
        out += [
            f"    /** {doc} */",
            f"    val {name}: ImageVector by lazy {{",
            "        ImageVector.Builder(",
            f'            name = "WaterSport{name}",',
            "            defaultWidth = 24.dp,",
            "            defaultHeight = 24.dp,",
            "            viewportWidth = 24f,",
            "            viewportHeight = 24f,",
            "        )",
            "            .addPath(",
            "                pathData = addPathNodes(",
            f'                    "{d}",',
            "                ),",
            "                pathFillType = PathFillType.EvenOdd,",
            "                fill = SolidColor(Color.Black),",
            "            )",
            "            .build()",
            "    }",
            "",
        ]
    out[-1:] = ["}", ""]
    out += [
        "/**",
        " * The type icon for a board or boat water sport, or null for every other motif (they keep their",
        " * group's Material icon). Open-water swimming is not a board sport and keeps the swimmer.",
        " */",
        "fun SportMotif.typeIcon(): ImageVector? = when (this) {",
    ]
    for name, _, _ in data:
        out.append(f"    SportMotif.{name} -> WaterSportIcons.{name}")
    out += ["    else -> null", "}", ""]
    return "\n".join(out)


def preview(data: list[tuple[str, str, str]], target: Path) -> None:
    """Before (Material Surfing) and after, in the activity glyph at 24 dp and 48 dp (2x), light and dark."""
    import cairosvg

    themes = [("#F4FBF8", "#191C1B", "#00897B", "#FFFFFF"), ("#0E1513", "#E0E3E1", "#4DD0C4", "#FFFFFF")]
    cookie = cookie9()
    n = len(data)
    cw = 190
    width, height = 40 + cw * n, 540
    out = ""
    for t, (bg, ink, accent, foam) in enumerate(themes):
        y0 = t * height
        out += f'<rect x="0" y="{y0}" width="{width}" height="{height}" fill="{bg}"/>'
        out += (f'<text x="20" y="{y0 + 30}" font-family="Inter" font-size="18" fill="{ink}">'
                f'Water-sport type icons, {"dark" if t else "light"}: before (Material Surfing) / after</text>')
        for i, (name, _, d) in enumerate(data):
            x = 20 + i * cw
            out += f'<text x="{x + 6}" y="{y0 + 62}" font-family="Inter" font-size="14" fill="{ink}">{name}</text>'
            # large after
            out += f'<g transform="translate({x},{y0 + 72}) scale(5)"><path d="{d}" fill="{ink}" fill-rule="evenodd"/></g>'
            for k, (dd, label) in enumerate(((MATERIAL_SURFING, "before"), (d, "after"))):
                for j, size in enumerate((48, 96)):  # the glyph container at 1x (48 dp list) and 2x
                    gx, gy = x + j * 64, y0 + 210 + k * 150 + (48 if j == 0 else 0)
                    out += glyph_svg(dd, gx, gy, size, cookie, accent, foam, bg)
                out += f'<text x="{x}" y="{y0 + 322 + k * 150}" font-family="Inter" font-size="12" fill="{ink}">{label}</text>'
            # bare 24 px
            out += f'<g transform="translate({x + 90},{y0 + 72})"><path d="{d}" fill="{ink}" fill-rule="evenodd"/></g>'
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{2 * height}">{out}</svg>'
    target.parent.mkdir(parents=True, exist_ok=True)
    cairosvg.svg2png(bytestring=svg.encode(), write_to=str(target))


def cookie9() -> str:
    """Approximation of MaterialShapes.Cookie9Sided in a unit square, as an SVG path."""
    pts = []
    for i in range(361):
        a = math.radians(i)
        r = 0.5 * (1 - 0.07 * (1 + math.cos(9 * a)) / 2) / (1 - 0.0)
        pts.append((0.5 + r * math.cos(a - math.pi / 2), 0.5 + r * math.sin(a - math.pi / 2)))
    return "M" + "L".join(f"{x:.4f},{y:.4f}" for x, y in pts) + "Z"


def glyph_svg(d, x, y, size, cookie, color, foam, bg) -> str:
    """ActivityGlyph: 16 % tint in the cookie, the water accent at the bottom, the icon at half size, centred."""
    s = size
    top = s * 0.79
    wave = "M" + "L".join(
        f"{s * i / 24:.2f},{top - s * 0.035 * math.sin(2 * math.pi * (s * i / 24) / (s * 0.5) + 0.6):.2f}" for i in range(25))
    return (
        f'<g transform="translate({x},{y})"><clipPath id="c{x}_{y}"><path transform="scale({s})" d="{cookie}"/></clipPath>'
        f'<g clip-path="url(#c{x}_{y})"><rect width="{s}" height="{s}" fill="{color}" fill-opacity="0.16"/>'
        f'<path d="{wave}L{s},{s}L0,{s}Z" fill="{color}" fill-opacity="0.30"/>'
        f'<path d="{wave}" fill="none" stroke="{foam}" stroke-opacity="0.75" stroke-width="{s * 0.03}" stroke-linecap="round"/></g>'
        f'<g transform="translate({s / 4},{s / 4}) scale({s / 48})"><path d="{d}" fill="{color}" fill-rule="evenodd"/></g></g>'
    )


def main() -> None:
    data = [(name, doc, path_data(fn())) for name, fn, doc in GLYPHS]
    OUT.write_text(SPDX_HEADER + kotlin(data))
    print(f"wrote {OUT} ({sum(len(d) for _, _, d in data)} chars of path data)")
    if "--preview" in sys.argv:
        preview(data, PREVIEW)
        print(f"wrote {PREVIEW}")


if __name__ == "__main__":
    main()
