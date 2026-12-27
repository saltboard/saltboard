# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The beach of the steps card (docs/ux-art.md §2.1), drawn by `core/ui/art/StepsBeach.kt`.

The beach has one fixed size, so all of it is generated, in dp of its window. The sea, the sand, the palm, the boards and
the footprints are one set of shapes. A scene of the day (`SCENES`) gives them their colours and adds the lights of its
sky (sun, moon, stars) with their reflection on the water. The previews draw the same shapes as the app.

    python3 steps_beach.py               # writes StepsBeachData.kt and the preview into $SURF_WORK (default /tmp/surf-scene)

`--no-preview` writes only the Kotlin file. Requirements: Python 3 with shapely and cairosvg.
"""
import math
import os
import sys

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from surf_scene import FULL, HERE, SPDX_HEADER, WORK, argb, cubic, full_motif, path_d, quad, stroke, wave_pts

KT_OUT = os.path.join(HERE, '../../android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/StepsBeachData.kt')

# ------------------------------------------------------------------ shapes
# The window, in dp: the round top is a half circle.
BEACH_W, BEACH_H = 112.0, 120.0
HORIZON = 52.0

# How far a layer reaches under the one before it. Not further: along the window's edges every layer is cut with
# anti-aliasing, so a layer that runs on underneath would shine through there as a hairline.
UNDERLAP = 1.5

# How far the layers reach past the window's sides and bottom.
BLEED = 4.0

# The island's origin and scale. The leaves stay clear of the round top, which smooth corners make a little narrower than
# the half circle of the previews.
ISLAND = (74.5, 89.0, 0.5)

# Where the palm and the boards stand on the sand.
PALM_FOOT = (65.5, 88)
BOARD_FEET = ((92.5, 90), (99, 90.5))

# Between the leaves, the moon and the round top.
STARS = ((12, 41, 0.9), (17, 27, 1.1), (55, 21, 1.1), (62, 8, 1.1), (45, 40, 0.9), (55, 47, 0.8), (80, 14, 0.9),
         (30, 45, 0.8), (101, 41, 0.9), (50, 7, 0.8))

# Faint ones above the sunset, high up, where the sky is already dark.
DUSK_STARS = ((50, 7, 0.7), (62, 8, 0.8), (80, 14, 0.7), (33, 17, 0.7))


def shoreline(*ys):
    """A layer of the beach from its upper edge, which rises towards the end side, to below the window."""
    y0, y1, y2, y3, y4, y5 = ys
    edge = cubic((-BLEED, y0), (22, y1), (40, y2), (62, y3)) + \
        cubic((62, y3), (84, 2 * y3 - y2), (98, y4), (BEACH_W + BLEED, y5))[1:]
    return Polygon(edge + [(BEACH_W + BLEED, BEACH_H + BLEED), (-BLEED, BEACH_H + BLEED)])


def down(g):
    return affinity.translate(g, 0, UNDERLAP)


def foot(side):
    """A bare footprint about 11 units long that points up; side is 1 for the right foot, -1 for the left."""
    def ellipse(x, y, rx, ry):
        return affinity.scale(Point(x, y).buffer(1, quad_segs=10), rx, ry, origin=(x, y))

    sole = ellipse(0, -1.3, 2.35, 2.7).union(ellipse(0.35, 2.9, 1.65, 1.95)).convex_hull
    toes = [Point(x, y).buffer(r, quad_segs=6) for x, y, r in
            ((-1.35, -5.15, 1.05), (0.55, -5.25, 0.78), (1.95, -4.6, 0.66), (2.95, -3.55, 0.55))]
    shape = unary_union([sole.difference(ellipse(-3.45, 1, 1.35, 2.4))] + toes)
    return shape if side > 0 else affinity.scale(shape, -1, 1, origin=(0, 0))


def footprints():
    """The five footprints from the bottom start corner to the palm, first to last, left and right in turn."""
    p0, p1, p2 = (11.5, 108.0), (36.5, 111.0), (55.5, 93.5)
    out = []
    for i in range(5):
        t = 0.04 + i * 0.225
        x = (1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0]
        y = (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1]
        dx = (1 - t) * (p1[0] - p0[0]) + t * (p2[0] - p1[0])
        dy = (1 - t) * (p1[1] - p0[1]) + t * (p2[1] - p1[1])
        n = math.hypot(dx, dy)
        side = -1 if i % 2 == 0 else 1
        scale = 1.08 - 0.095 * i  # smaller with the distance
        offset = 3.6 * side
        g = affinity.rotate(affinity.scale(foot(side), scale, scale, origin=(0, 0)),
                            math.degrees(math.atan2(dy, dx)) + 90, origin=(0, 0))
        out.append(affinity.translate(g, x - dy / n * offset, y + dx / n * offset))
    return out


def wave(i):
    """The water below the i-th wave line; the first one is the horizon."""
    line = wave_pts(BEACH_W, HORIZON + 7 * i, 1.4 + 0.6 * i, 80 + 24 * i, i * 1.3 + 0.4)
    return Polygon(line + [(BEACH_W + 10, BEACH_H), (-10, BEACH_H)]).intersection(
        box(-BLEED, 0, BEACH_W + BLEED, BEACH_H))


def place(g):
    """A shape of the island in motif units, at its place on the beach."""
    x, y, scale = ISLAND
    return affinity.translate(affinity.scale(g, scale, scale, origin=(0, 0)), x, y)


def beach_shapes():
    """The shapes of every scene, back to front: the sky, then the sea, the sand and what stands on it with colour keys."""
    foam = shoreline(84, 88, 75, 73, 72, 66)
    wet = shoreline(87, 91, 78, 76, 75, 69)
    sand = shoreline(91, 95, 82, 80, 79, 73)
    waves = [wave(i) for i in range(3)]
    sky = box(-BLEED, -BLEED, BEACH_W + BLEED, HORIZON + 2.5)
    sea = [(water.difference(down(waves[i + 1] if i < 2 else foam)).difference(down(foam)), 'sea%d' % i)
           for i, water in enumerate(waves)]
    ground = [(foam.difference(down(wet)), 'foam'), (wet.difference(down(sand)), 'wet'), (sand, 'sand')]
    standing = [(place(g), key) for g, key in full_motif() if key != 'sand']
    return sky, sea, ground, standing


def crescent(x, y, r, lit, tilt):
    """The lit part of a moon, `lit` of its width, its horns at the ends of a diameter.

    The edge of the light is half an ellipse on that diameter, as on the real moon; a circle cut out of another would let
    the horns reach too far round.
    """
    limb = [(r * math.cos(a), r * math.sin(a)) for a in (math.radians(d) for d in range(-90, 91, 6))]
    edge = [(r * (1 - 2 * lit) * math.cos(a), r * math.sin(a)) for a in (math.radians(d) for d in range(84, -90, -6))]
    return affinity.translate(affinity.rotate(Polygon(limb + edge), tilt, origin=(0, 0)), x, y)


def reflection(x, widths):
    """Stripes on the water right under a light at x, the first near the horizon."""
    return unary_union([stroke([(x - w / 2 + 1, y), (x + w / 2 - 1, y)], 2)
                        for w, y in zip(widths, (HORIZON + 5, HORIZON + 11, HORIZON + 17, HORIZON + 23))])


# ------------------------------------------------------------------ scenes
# The light of a scene and its colours in both themes. The light is a sun or a moon (x, y, radius) with the widths of its
# stripes on the water. A low sun also has its shadow: the length of the palm's, the size (w, h) of the crown at its end and
# the length of the boards'. The dark theme has colours of its own: the same hues with less light, because a noon sky would
# glare on the dark card, and a veil over the light colours turns the pale skies grey.
GREENS = dict(palm=FULL['light']['palm'], palm2=FULL['light']['palm2'])
DIM_GREENS = dict(palm='#0E4741', palm2='#1A7060')
# The palm stands before the night sky here, not on it as a silhouette, so its greens are light ones.
NIGHT_PALM = dict(palm='#2C8474', palm2='#45A88F', trunk='#A0754C')

SCENES = {
    'Dawn': dict(
        sun=(21, 50, 11), stripes=(24, 14), shadow=(33, (21, 9), 11.5),
        light=dict(sky=('#F7BBD0', '#FFD9CF', '#FFF0BE'), disc=('#FFE58A', '#FFB45E'), halo=('#FFF3B0', 0.55),
                   sea=('#C4E8E0', '#8FD3D3', '#66BAC6'), glint=('#FFE58A', 0.8), foam='#FFFFFF', wet='#DDB292',
                   sand=('#F6DCC0', '#E8BE9C'), shade='#D3A88A', foot='#93583C', **GREENS),
        dark=dict(sky=('#73507F', '#B0748B', '#D2A284'), disc=('#F7D083', '#E99C5C'), halo=('#F7D79A', 0.3),
                  sea=('#7DA5A9', '#4C8490', '#316A7B'), glint=('#F7D083', 0.65), foam='#CFC8CC', wet='#806262',
                  sand=('#A68B83', '#8A706D'), shade='#775B5C', foot='#3F2430', **DIM_GREENS)),
    'Day': dict(
        sun=(38, 23, 10), stripes=(20, 12),
        light=dict(sky=('#58B9EE', '#93D5F6', '#D3F0FA'), disc=('#FFE873', '#FFCB3D'), halo=('#FFF6C4', 0.5),
                   sea=('#7FE3DC', '#35BFC6', '#1FA6BC'), glint=('#FFFFFF', 0.6), foam='#FFFFFF', wet='#E3BE84',
                   sand=('#FBE8BE', '#F0CD94'), shade='#DDBB85', foot='#99652F', **GREENS),
        dark=dict(sky=('#1F5F94', '#3F86B4', '#7FB4CB'), disc=('#F7D66E', '#EAB643'), halo=('#F3DFA0', 0.28),
                  sea=('#3E9CA0', '#1F7C8A', '#14647A'), glint=('#DDEFF2', 0.45), foam='#C8D6D8', wet='#8A775A',
                  sand=('#AE9E80', '#93826A'), shade='#7F6E54', foot='#46301C', **DIM_GREENS)),
    'Golden': dict(
        sun=(31, 34, 12), stripes=(26, 18, 10), shadow=(21.5, (18, 7.5), 9),
        light=dict(sky=('#8FC1D6', '#FBE0AE', '#FFB25E'), disc=('#FFF0A0', '#FFC23C'), halo=('#FFF0B0', 0.45),
                   sea=('#8CCFBC', '#44A9A8', '#2A8C9A'), glint=('#FFE08A', 0.75), foam='#FFF6E4', wet='#D9A263',
                   sand=('#F6D299', '#E2AC69'), shade='#CC9656', foot='#895224', **GREENS),
        dark=dict(sky=('#41697F', '#B0926E', '#D08A4A'), disc=('#FFDC80', '#EFA63C'), halo=('#FFDF9A', 0.25),
                  sea=('#5A948A', '#2F7479', '#1E5A68'), glint=('#FFD77E', 0.6), foam='#D8CBB8', wet='#82603C',
                  sand=('#B08C60', '#906D47'), shade='#775634', foot='#3C210C', **DIM_GREENS)),
    'Dusk': dict(
        sun=(28, 52, 14), stripes=(28, 20, 13, 7), shadow=(34, (21, 9), 11.5),
        light=dict(sky=('#4A3B7C', '#B4527F', '#FF9C5C'), disc=('#FFC04F', '#F4553F'), halo=('#FFB066', 0.35),
                   sea=('#A5638C', '#6F4F8A', '#4C417C'), glint=('#FFB25C', 0.8), foam='#F6D9DC', wet='#A27380',
                   sand=('#D3A398', '#A97B82'), shade='#9A7080', foot='#542D43', palm='#0C4148', palm2='#125A5E'),
        dark=dict(sky=('#2C2352', '#7A355F', '#D0703F'), disc=('#FFAC4C', '#E04C3C'), halo=('#FF9A55', 0.28),
                  sea=('#774668', '#4F3867', '#352D5A'), glint=('#FFA653', 0.7), foam='#CDB0B8', wet='#6B4858',
                  sand=('#977274', '#7F5D6A'), shade='#6B4A5C', foot='#1D0B20', palm='#082F36', palm2='#0B4149')),
    'Night': dict(
        moon=(36, 24, 10.5), stripes=(18, 12, 7),
        light=dict(sky=('#0B1C3D', '#153461', '#2E5286'), disc=('#FFF4D2',) * 2, halo=('#A9C1EA', 0.13),
                   sea=('#28598A', '#1C4675', '#143763'), glint=('#E9F1FF', 0.6), foam='#C3D6EC', wet='#5F678A',
                   sand=('#858BAC', '#6B7294'), shade='#686E92', foot='#1A1E38', **NIGHT_PALM),
        dark=dict(sky=('#07142B', '#0E264A', '#203E68'), disc=('#F3E7C4',) * 2, halo=('#A9C1EA', 0.12),
                  sea=('#1D4770', '#143658', '#0E2A49'), glint=('#DCE7F8', 0.5), foam='#A3B7D0', wet='#4B5270',
                  sand=('#6B7192', '#5F6587'), shade='#575D7E', foot='#0D1024', **NIGHT_PALM)),
}

THEMES = ('light', 'dark')


def colours(name, theme):
    """The paints of the shapes of a scene by colour key."""
    scene = SCENES[name][theme]
    out = {key: FULL[theme][key] for key in ('board1', 'board2', 'stringer', 'trunk')}
    if theme == 'dark':
        out['trunk'] = '#7A5330'
    out.update(scene)
    out.update(('sea%d' % i, colour) for i, colour in enumerate(scene['sea']))
    out['sky'] = (0, HORIZON, tuple(zip((0, 0.6, 1), scene['sky'])))
    out['sand'] = (70, BEACH_H, tuple(zip((0, 1), scene['sand'])))
    return out


def stars(places):
    return unary_union([Point(x, y).buffer(r, quad_segs=6) for x, y, r in places])


def lights(name):
    """The sun or the moon and the stars of a scene, behind the sea: (geometry, paint in light, paint in dark)."""
    scene = SCENES[name]
    x, y, r = scene.get('sun') or scene['moon']

    def disc(theme):
        top, bottom = scene[theme]['disc']
        return top if top == bottom else (y - r, y + r, ((0, top), (1, bottom)))

    halos, discs = [scene[t]['halo'] for t in THEMES], [disc(t) for t in THEMES]
    if 'moon' in scene:
        assert all(math.hypot(sx - x, sy - y) > r + 4 for sx, sy, _ in STARS), 'a star behind the moon'
        # The dark part of the moon is a little lighter than the sky.
        return [(stars(STARS), ('#FFFFFF', 0.85), ('#FFFFFF', 0.7)), (Point(x, y).buffer(r, quad_segs=24), *halos),
                (crescent(x, y, r, 0.3, 32), *discs)]
    sea = down(wave(0))
    high = [(stars(DUSK_STARS), ('#FFFFFF', 0.55), ('#FFFFFF', 0.45))] if name == 'Dusk' else []
    return high + [
        (Point(x, y).buffer(r + 4.5, quad_segs=24).difference(sea), *halos),
        (Point(x, y).buffer(r, quad_segs=24).difference(sea), *discs)]


def glint(name):
    """The reflection of the scene's light, right under it: (geometry, paint in light, paint in dark)."""
    scene = SCENES[name]
    return (reflection((scene.get('sun') or scene['moon'])[0], scene['stripes']), *(scene[t]['glint'] for t in THEMES))


def streak(foot, end, w0, w1):
    """A straight shadow on the sand from the foot of something to its end, a little wider there."""
    (x0, y0), (x1, y1) = foot, end
    n = math.hypot(x1 - x0, y1 - y0)
    px, py = (y0 - y1) / n / 2, (x1 - x0) / n / 2
    return unary_union([Polygon([(x0 + px * w0, y0 + py * w0), (x1 + px * w1, y1 + py * w1),
                                 (x1 - px * w1, y1 - py * w1), (x0 - px * w0, y0 - py * w0)]),
                        Point(foot).buffer(w0 / 2, quad_segs=8), Point(end).buffer(w1 / 2, quad_segs=8)])


def crown_shadow(x, y, w, h):
    """The shadow of the leaves, w wide and h high, flat as the sand is seen from the side.

    Five blunt leaves that hang at their tips like those of the palm; none points back along the trunk's shadow.
    """
    leaves = []
    for tx, ty, lift in ((-0.5, 0.1, 0.3), (0.12, -0.5, 0.1), (0.5, -0.06, 0.34), (0.36, 0.5, 0.0), (-0.24, 0.5, 0.0)):
        tip, middle = (tx * w, ty * h), (tx * w * 0.55, ty * h * 0.4 - lift * h)
        line = quad((0, 0), middle, tip)
        # Wide in the middle and still 2 wide near the tip, so that it stays a leaf at the size on the card.
        leaves.append(unary_union([Point(p).buffer(1.05 + 0.55 * math.sin(math.pi * n / 24), quad_segs=6)
                                   for n, p in enumerate(line)]))
    crown = unary_union([*leaves, affinity.scale(Point(0, 0).buffer(1, quad_segs=12), 3, 1.9)])
    x0, y0, x1, y1 = crown.bounds
    return affinity.translate(affinity.scale(crown, w / (x1 - x0), h / (y1 - y0), origin=(0, 0)), x, y)


def shadow(name):
    """The shadows of the palm and the boards on the sand: (geometry, paint in light, paint in dark).

    All of them follow one light: the line from the point on the horizon under the sun or the moon through the foot of the
    palm or the board, towards the viewer. A high light throws small pools instead. One path, so that no overlap is darker.
    """
    scene = SCENES[name]
    if 'shadow' in scene:
        reach, (w, h), board = scene['shadow']
        sun_x = scene['sun'][0]

        def end(foot, length):
            dx, dy = foot[0] - sun_x, foot[1] - HORIZON
            n = math.hypot(dx, dy)
            return foot[0] + dx / n * length, foot[1] + dy / n * length

        tip = end(PALM_FOOT, reach)
        parts = [streak(PALM_FOOT, tip, 2.5, 4), crown_shadow(*tip, w, h)]
        parts += [streak(foot, end(foot, board), 2.6, 2.2) for foot in BOARD_FEET]
    else:
        parts = [affinity.scale(Point(x, y).buffer(1, quad_segs=16), rx, ry, origin=(x, y)) for x, y, rx, ry in
                 ((70, 90.5, 13, 2.4), *((x + 1.5, y + 0.3, 4, 1) for x, y in BOARD_FEET))]
    return (unary_union(parts), *(scene[t]['shade'] for t in THEMES))


# ------------------------------------------------------------------ Kotlin
def kt_paint(paint):
    if isinstance(paint, str):
        return 'ArtPaint.Solid(%s)' % argb(paint)
    if len(paint) == 2:
        return 'ArtPaint.Solid(%s)' % argb(*paint)
    y0, y1, stops = paint
    return 'ArtPaint.Linear(0f, %gf, 0f, %gf, listOf(%s))' % (
        y0, y1, ', '.join('%gf to %s' % (at, argb(c)) for at, c in stops))


def beach_path(g):
    return path_d(g, digits=2, tolerance=0.02)


def kt_layer(layer):
    g, light, dark = layer
    return 'ArtLayer("%s", %s, %s)' % (beach_path(g), kt_paint(light), kt_paint(dark))


def kt_list(name, items, indent):
    pad = ' ' * indent
    return ['%s%s = listOf(' % (pad, name)] + ['%s    %s,' % (pad, item) for item in items] + [pad + '),']


def kt_paints(name, theme):
    """The colours of a scene in one theme, in the order of the shapes."""
    c = colours(name, theme)
    _, sea, ground, standing = beach_shapes()
    lines = ['        %s = BeachPaints(' % theme, '            sky = %s,' % kt_paint(c['sky'])]
    for part, shapes in (('sea', sea), ('ground', ground), ('standing', standing)):
        lines += kt_list(part, (kt_paint(c[key]) for _, key in shapes), 12)
    return lines + ['            footprint = %s,' % kt_paint(c['foot']), '        ),']


def write_kotlin():
    sky, sea, ground, standing = beach_shapes()
    lines = [
        '// GENERATED by design/surf-scene/steps_beach.py - do not edit by hand.',
        '// The beach of the steps card (docs/ux-art.md section 2.1), in dp of its window.',
        '@file:Suppress("ktlint", "MaxLineLength")',
        '',
        'package io.github.saltboard.core.ui.art',
        '',
        '/** The size of the beach of the steps card, in dp: the units of its shapes. */',
        'internal const val STEPS_BEACH_WIDTH = %gf' % BEACH_W,
        'internal const val STEPS_BEACH_HEIGHT = %gf' % BEACH_H,
        '',
        '/** The shapes of the beach, the same in every scene. */',
        'internal val StepsBeachShapes: BeachShapes = BeachShapes(',
        '    sky = "%s",' % beach_path(sky),
    ]
    for part, shapes in (('sea', sea), ('ground', ground), ('standing', standing)):
        lines += kt_list(part, ('"%s"' % beach_path(g) for g, _ in shapes), 4)
    lines += kt_list('footprints', ('"%s"' % beach_path(g) for g in footprints()), 4)
    lines += [')', '', '/** The light and the colours of each scene. */',
              'internal val StepsBeachScenes: Map<BeachScene, BeachSceneArt> = mapOf(']
    for name in SCENES:
        lines.append('    BeachScene.%s to BeachSceneArt(' % name)
        lines += kt_list('lights', (kt_layer(layer) for layer in lights(name)), 8)
        lines.append('        glint = %s,' % kt_layer(glint(name)))
        lines.append('        shadow = %s,' % kt_layer(shadow(name)))
        for theme in THEMES:
            lines += kt_paints(name, theme)
        lines.append('    ),')
    with open(KT_OUT, 'w') as f:
        f.write(SPDX_HEADER + '\n'.join(lines + [')', '']))
    print('wrote', os.path.normpath(KT_OUT))


# ------------------------------------------------------------------ preview (mirrors StepsBeach.kt)
def scene_layers(name, theme, count):
    """The scene with its first count footprints as (geometry, paint), back to front."""
    c = colours(name, theme)
    at = 1 + THEMES.index(theme)
    sky, sea, ground, standing = beach_shapes()

    def coloured(shapes):
        return [(g, c[key]) for g, key in shapes]

    return ([(sky, c['sky'])] + [(layer[0], layer[at]) for layer in lights(name)] + coloured(sea)
            + [(glint(name)[0], glint(name)[at])] + coloured(ground) + [(shadow(name)[0], shadow(name)[at])]
            + coloured(standing) + [(g, c['foot']) for g in footprints()[:count]])


def beach_svg(name, theme, count, defs_id='b'):
    """The beach under the window's round top."""
    r = BEACH_W / 2
    window = 'M0 %g L0 %g A%g %g 0 0 1 %g %g L%g %g Z' % (BEACH_H, r, r, r, BEACH_W, r, BEACH_W, BEACH_H)
    defs, out = ['<clipPath id="%swindow"><path d="%s"/></clipPath>' % (defs_id, window)], []
    for i, (g, paint) in enumerate(scene_layers(name, theme, count)):
        alpha = 1
        if len(paint) == 3:
            y0, y1, stops = paint
            fill = 'url(#%s%d)' % (defs_id, i)
            defs.append('<linearGradient id="%s%d" x1="0" y1="%g" x2="0" y2="%g" gradientUnits="userSpaceOnUse">%s'
                        '</linearGradient>' % (defs_id, i, y0, y1, ''.join(
                            '<stop offset="%g" stop-color="%s"/>' % stop for stop in stops)))
        elif isinstance(paint, str):
            fill = paint
        else:
            fill, alpha = paint
        out.append('<path d="%s" fill="%s" fill-opacity="%g"/>' % (beach_path(g), fill, alpha))
    return '<defs>%s</defs><g clip-path="url(#%swindow)">%s</g>' % (''.join(defs), defs_id, ''.join(out))


def render_preview():
    """Every scene in light and dark on the colour of the card, at the size on the card and enlarged."""
    import cairosvg
    os.makedirs(WORK, exist_ok=True)
    cards = {'light': '#F9D395', 'dark': '#67390F'}
    gap, big = 12, 3
    w = gap + len(SCENES) * (BEACH_W * big + gap)
    small, tall = BEACH_H + gap, BEACH_H * big + gap
    out, y = [], 0
    for theme, card in cards.items():
        out.append('<rect y="%g" width="%g" height="%g" fill="%s"/>' % (y, w, gap + small + tall, card))
        for n, name in enumerate(SCENES):
            for top, scale, count in ((y + gap, 1, 3), (y + gap + small, big, 5)):
                out.append('<g transform="translate(%g %g) scale(%d)">%s</g>' % (
                    gap + n * (BEACH_W * big + gap), top, scale,
                    beach_svg(name, theme, count, '%s%s%d' % (theme, name, scale))))
        y += gap + small + tall
    path = os.path.join(WORK, 'steps-beach.png')
    cairosvg.svg2png(bytestring=('<svg xmlns="http://www.w3.org/2000/svg" width="%g" height="%g">%s</svg>'
                                 % (w, y, ''.join(out))).encode(), write_to=path)
    print('wrote', path)


if __name__ == '__main__':
    write_kotlin()
    if '--no-preview' not in sys.argv:
        render_preview()
