# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""What shines in the sky of a scene and its reflection on the water: the low sun of the evening, the high sun by day with a few clouds, the
moon and the stars at night.

A scene has all of them, each in its own light (`Scene.only`), and the app draws the ones of the light that it asks for (docs/ux-art.md
7.7). The high sun and the moon stand above the place of the low sun, so the lit sides of a scene are right for all of them. They
are the sun and the moon of the beach on the Steps card."""
import math
import random
import zlib

from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import HORIZON, PAL, VH, X0, X1, arc, by_light, disc, lin, opaque, rad, solid, stroke

# ------------------------------------------------------------------ the sun
def sun_glint(sc, sun_x, bottom):
    """The reflection of the sun on the water above row [bottom]: short horizontal dashes, shorter toward the viewer."""
    g = []
    for i, (dy, half) in enumerate([(5, 22), (10, 16), (15, 11), (20, 7)]):
        if HORIZON + dy < bottom:
            off = (-1) ** i * 3
            g.append(stroke([(sun_x - half + off, HORIZON + dy), (sun_x + half + off, HORIZON + dy)], 1.8))
    with sc.only('light'):
        sc.add(unary_union(g), solid(PAL['light']['sun_glint'], 0.8))
        sc.reflected('Sun')
    with sc.only('day'):
        sc.add(high_glint(sun_x, bottom), solid('#FFFFFF', 0.6))
        sc.reflected('HighSun')


def high_glint(x, bottom):
    """The stripes that a sun high over [x] lays on the water above row [bottom]: fewer and narrower than those of a low one."""
    return unary_union([stroke([(x - half, HORIZON + dy), (x + half, HORIZON + dy)], 1.8) for dy, half in ((5, 12), (11, 7)) if HORIZON + dy < bottom])


# ------------------------------------------------------------------ the high sun
SUN_R = 10.0
SUN_Y = 84.0  # so that a post, which begins at row 65 or above, shows it whole
SUN_GLOW = 26.0
CLOUD = '#FFFFFF'


def high_sun(sc, x):
    """The sun of the day over [x] with its light in the air."""
    whole = disc(x, SUN_Y, SUN_R)
    with sc.only('day'), sc.exactly():
        sc.add(Point(x, SUN_Y).buffer(SUN_GLOW, quad_segs=8), rad(x, SUN_Y, SUN_GLOW, SUN_GLOW, (0.36, '#FFF6C4', 0.75), (0.6, '#FFF6C4', 0.26), (1, '#FFF6C4', 0)))
        sc.add(whole, lin(0, SUN_Y - SUN_R, 0, SUN_Y + SUN_R, (0, '#FFE873', 1), (1, '#FFCB3D', 1)))
        sc.sky_light('HighSun', whole, layers=2)


# The two silhouettes of a cloud: its puffs as (place, height, radius) in shares of its width.
PUFFS = (((-0.30, 0.10, 0.10), (-0.10, 0.17, 0.16), (0.13, 0.13, 0.13), (0.32, 0.08, 0.08)),
         ((-0.35, 0.065, 0.07), (-0.19, 0.12, 0.10), (0.07, 0.18, 0.18), (0.27, 0.11, 0.11), (0.38, 0.06, 0.065)))


def cloud(x, y, w, kind=0, mirrored=False):
    """A soft cloud [w] wide on a flat foot at row [y] around [x], with one of the two silhouettes."""
    s = -1 if mirrored else 1
    body = unary_union([Point(x + s * dx * w, y - up * w).buffer(r * w, quad_segs=5) for dx, up, r in PUFFS[kind]]
                       + [stroke([(x - 0.44 * w, y - 0.045 * w), (x + 0.44 * w, y - 0.045 * w)], 0.09 * w)])
    return body.buffer(0.03 * w).buffer(-0.03 * w).intersection(box(x - w, y - w, x + w, y))


# Where the clouds of a scene stand, by place and kind of scene (`clouds`), so that not every sky looks the same: `cloud` as arguments.
CLOUDS = (((262, 92, 46), (372, 84, 60, 1), (196, 60, 54, 1, True), (420, 44, 44, 0, True), (300, 26, 50, 1)),
          ((338, 90, 40, 1, True), (238, 81, 58), (400, 62, 50, 0, True), (180, 40, 56, 1), (330, 22, 44)),
          ((244, 94, 38, 0, True), (348, 87, 54, 1, True), (228, 62, 46, 1), (384, 42, 60), (262, 20, 46, 1, True)),
          ((306, 89, 48, 1), (404, 94, 34), (250, 60, 60, 0, True), (352, 38, 42, 1, True), (190, 22, 52)))


def clouds(sc):
    """A few clouds by day. Each is a part that moves sideways to where it is whole and nothing but the land is before it, or goes."""
    for at in CLOUDS[zlib.crc32(sc.sky_key.encode()) % len(CLOUDS)]:
        with sc.only('day'), sc.part('Cloud'):
            sc.add(cloud(*at), solid(CLOUD, 0.8))
        sc.parts[-1]['shape'] = cloud(*at)


# ------------------------------------------------------------------ the moon
MOON_R = 9.0  # the sun has 21 to 32
GLOW = 36.0  # how far its light reaches in the air
MOON_Y = 83.0  # so that a post, which begins at row 65 or above, shows it whole
MOON = dict(disc='#F3E7C4', dark='#4C5C94', halo='#A9C1EA', glint='#DCE7F8')
LIT = 0.36  # how much of its width is lit
TILT = math.degrees(math.atan2(3, 4))  # how far it leans, as its light comes from below the horizon; so its tips lie on the grid of the data


def crescent(x, y):
    """The lit part of the moon at (x, y), like that of `steps_beach.crescent`: its outer edge is half a circle, its inner one half an ellipse
    on the same diameter."""
    c, s = math.cos(math.radians(TILT)), math.sin(math.radians(TILT))

    def edge(width):
        def at(t):
            across, along = width * math.cos(math.radians(t)), MOON_R * math.sin(math.radians(t))
            return x + across * c - along * s, y + across * s + along * c
        return at

    return Polygon(arc(edge(MOON_R), -90, 90, 12) + arc(edge(MOON_R * (1 - 2 * LIT)), 90, -90, 12)[1:-1])


def moon(sc, x):
    """The moon over [x]: its light in the air, the whole disc a little lighter than the sky, so that no star shines through its dark
    part, and the part that is lit."""
    whole = disc(x, MOON_Y, MOON_R)
    with sc.only('dark'), sc.exactly():
        sc.add(Point(x, MOON_Y).buffer(GLOW, quad_segs=8), rad(x, MOON_Y, GLOW, GLOW, *[(at, MOON['halo'], a) for at, a in ((0.2, 0.34), (0.45, 0.13), (1, 0))]))
        sc.add(whole, solid(MOON['dark']))
        sc.add(crescent(x, MOON_Y), solid(MOON['disc']))
        sc.sky_light('Moon', whole, layers=3, room=box(x - 14, MOON_Y - MOON_R, x + 14, MOON_Y + MOON_R))  # the light on the water is whole too


GLADE = ((3.5, 7), (7.5, 10), (12, 5.5), (17, 9), (23, 12), (30, 6), (38, 12.5), (47, 8), (57, 13.5), (68, 7), (79, 11))


def moon_glade(sc, bottom):
    """The path of light that the moon lays on the water above row [bottom], straight under it: dashes of uneven length, thicker toward
    the viewer."""
    x = next(p for p in sc.parts if p['kind'] == 'Moon')['shape'].centroid.x
    dashes = [stroke([(x - half + off, HORIZON + dy), (x + half + off, HORIZON + dy)], 1.3 + dy / 60)
              for i, (dy, half) in enumerate(GLADE) for off in ((-1) ** i * 1.6,) if HORIZON + dy < bottom - 1.5]
    with sc.only('dark'):
        sc.add(unary_union(dashes), lin(0, HORIZON, 0, VH, (0, MOON['glint'], 0.62), (1, MOON['glint'], 0.22)))
        sc.reflected('Moon')


# ------------------------------------------------------------------ the stars
# What an image can show of the sky: an image with a map reaches far above the scene (`ShareScenePlacementTest`).
STARS_X, STARS_TOP, STARS_LOW = (8, 506), -466, 116
NEAR, FAR = 20, 31  # how far apart they are in the scene, and in the sky above it, which only an image with a map shows
CLEAR_ROW = 1.6  # the top row of the scene is stretched behind the text, so no star touches it


def star_field():
    """(small stars, large ones): an even scatter without a pattern, sparser towards the horizon."""
    r = random.Random(41)
    small, large, taken = [], [], []
    for _ in range(4000):
        x, y = r.uniform(*STARS_X), r.uniform(STARS_TOP, STARS_LOW)
        if abs(y) < CLEAR_ROW + 1 or y > 40 and r.random() < (y - 40) / 110 or any(math.dist((x, y), p) < (NEAR if y > 0 else FAR) for p in taken):
            continue
        taken.append((x, y))
        big = len(taken) % 5 == 0
        size = r.uniform(0.8, 1.05) if big else r.uniform(0.45, 0.7)
        (large if big else small).append(Point(x, y).buffer(size, quad_segs=3 if big else 1))
    return unary_union(small), unary_union(large)


STARS = star_field()


def stars(sc, within=None):
    """The stars, behind everything that stands in the sky; [within]: only in this shape, such as the panes of a window."""
    with sc.only('dark'), sc.finely():
        for g, a in zip(STARS, (0.62, 0.9)):
            sc.add(g if within is None else unary_union([s for s in g.geoms if within.contains(s)]),
                   lin(0, 30, 0, STARS_LOW, (0, '#FFFFFF', a), (1, '#FFFFFF', 0.35 * a)))


# ------------------------------------------------------------------ the whole sky
def lights(sc, sun, sun_paint):
    """The stars, the sun ([sun] with its [sun_paint]) and the moon over it, right after the sky and before the land. The scene is lit from
    there (`sun_x`)."""
    sc.sun_x = sun.centroid.x
    stars(sc)
    with sc.only('light'):
        sc.add(sun, sun_paint)
        sc.sky_light('Sun', sun)
    high_sun(sc, sc.sun_x)
    clouds(sc)
    moon(sc, sc.sun_x)


def add_sky_sea(sc, sun_x, sun_r):
    """The sky with its lights and the far sea of a water scene. The far shore of a lake is painted after it (`shore_at`)."""
    sc.add(box(X0, -2, X1, HORIZON + 1), *by_light(lambda P: lin(0, 0, 0, HORIZON, *P['sky'])))
    sun = Point(sun_x, HORIZON + 2).buffer(sun_r, quad_segs=24).intersection(box(X0, -2, X1, HORIZON))
    lights(sc, sun, lin(0, HORIZON - sun_r, 0, HORIZON, *PAL['light']['sun']))
    sc.add(box(X0, HORIZON, X1, VH + 2), *by_light(lambda P: lin(0, HORIZON, 0, VH, *P['far'])))
    sc.shore_at = len(sc.layers)
    sun_glint(sc, sun_x, VH)


def check_lights(sc):
    """Fails generation when the lights of an outdoor scene break their rules. By day one high sun over the low one, with its reflection straight
    under it. At night no sun, one moon where the light comes from, its reflection
    straight under it, and the stars in the sky only, behind the land and the sea and clear of the row that is stretched."""
    parts = {kind: [p for p in sc.parts if p['kind'] == kind] for kind in ('Sun', 'HighSun', 'Moon')}
    if not parts['Sun']:
        return
    (the_sun,), (the_moon,) = parts['Sun'], parts['Moon']
    assert all(sc.layers[i][1]['dark'] is None for i in the_sun['layers']), '%s: a sun at night' % sc.name
    assert all(sc.layers[i][1]['light'] is None for i in the_moon['layers']), '%s: a moon by day' % sc.name
    (high,) = parts['HighSun']
    assert all(sc.layers[i][1]['day'] is None for i in the_sun['layers']), '%s: a low sun by day' % sc.name
    assert all(sc.layers[i][1][t] is None for i in high['layers'] for t in ('light', 'dark')), '%s: the high sun at another time' % sc.name
    assert abs(high['shape'].centroid.x - sc.sun_x) < 0.1, '%s: the high sun is not over the low one' % sc.name
    x = the_moon['shape'].centroid.x
    assert abs(x - the_sun['shape'].centroid.x) < 0.1 and abs(x - sc.sun_x) < 0.1, '%s: two directions of light' % sc.name
    for i in the_moon['layers'][3:]:
        x0, y0, x1, _ = sc.layers[i][0].bounds
        assert abs((x0 + x1) / 2 - x) < 2 and y0 > HORIZON, '%s: the reflection is not under the moon' % sc.name
    field = [i for i, (g, _) in enumerate(sc.layers) if any(g.equals_exact(s, 0.2) for s in STARS)]
    assert field == [1, 2], '%s: the stars are not right behind the lights of the sky' % sc.name
    solid_land = unary_union([g for g, p in sc.layers[max(the_moon['layers'][:3]):] if opaque(p['dark'])])
    assert box(0, HORIZON + 0.5, 600, VH).difference(solid_land).area < 1, '%s: the sky shows below the horizon' % sc.name
    for i in field:
        assert not sc.layers[i][0].intersects(box(X0, -CLEAR_ROW / 2, X1, CLEAR_ROW)), 'a star in the row that is stretched behind the text'
