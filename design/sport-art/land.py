# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The land scenes, each in every setting (docs/ux-art.md §7): running, trail running, walking, hiking and cycling. The figure and its gear stand at the same place in every setting; the road, the plants and the
land behind them follow the setting."""
import math

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

import props
import settings
from art import HORIZON, VH, X0, X1, check_feet, stroke
from bikes import add_bike, bike_shadow, road_bike
from land_figures import cap, hiker, runner, shadow, vest, walker
from settings import LABEL, LocalScene, fill_below, line
from places import park_props
from lamps import beam, headlamp, spark, street_lamp
from snow import add_cast
from water_gear import curve, ribbon
from winter_figures import beanie, dressed, mittens

BY_THE_SEA = ('tropical', 'coast')  # the settings whose land scenes look out to the sea
LAMPS = BY_THE_SEA + ('countryside', 'winter', 'bare')  # where lamps stand along a road or a paved path, but not in the wild


def beside_both(sc, left, right, near, far, seat=True):
    """The large group of props at [left] or [right], on the side where the sun is not, with its foot at row [near], and the small
    one on the other side at row [far]. [seat]: whether the lawn of a park with its bench is there. In a place that the person chose they stand at the same spots for
    all sports, so that they are in the data once."""
    if sc.place == 'park' and seat:
        park_props(sc)
        return
    if sc.place and seat:
        left, right, near, far = 196, 392, 164, 163
    big, small = (left, right) if sc.sun_x >= 300 else (right, left)
    props.beside(sc, big, near)
    props.beside(sc, small, far, far=True)


def add_person(sc, f, surface, soles, under=(-0.38, 0.2), slope=0.0):
    """Paints a `land_figures.Figure` with its shadow; the feet [soles] that carry it have to stand on [surface].
    [under]: how far the shadow reaches behind and ahead of the hip, in shares of the height; [slope]: how
    steeply the ground climbs."""
    check_feet(sc, surface, soles)
    stand(sc, shadow(f, *under, slope=slope), (f.body.hip[0], f.ground), f.body.shape)
    sc.figure(dressed(f).body.shape if sc.cold else f.body.shape)


def stand(sc, spot, foot, *shapes, night=None):
    """The shadow of a figure and its gear, the [shapes] that stand at [foot]: the small flat [spot] under it, and under the low sun
    of the winter their long blue shadow. The spot is part of the core either way, so the core is the same in every setting.
    [night]: see `add_cast`."""
    if not sc.cold:
        sc.shadow(spot)
        return
    sc.mark(spot)
    add_cast(sc, unary_union(shapes), *foot, sc.sun_x, a=0.42 if sc.snowy else 0.3, night=night)


def way_light(sc, f, slope=0.0, wild=True):
    """In the [wild], where no lamp stands, a headlamp shows the way at night (`lamps.headlamp`); elsewhere only in an image without a
    lamp and the moon."""
    return headlamp(sc, f.body, f.h, f.ground, slope, spare=not wild)


def warm(sc, body, h, lean, colour, hat=True):
    """In winter: a woollen hat and mittens. They cover the head and the hands, so they do not change the core."""
    if not sc.cold:
        return
    with sc.finely():
        sc.piece(unary_union([mittens(body, h)] + ([beanie(body, h, lean)] if hat else [])), colour)


def add_shoes(sc, f, key='accent'):
    """Coloured shoes, which keep the feet readable in a small picture."""
    sc.gear(unary_union(f.body.shoes).buffer(0.1), key)


def has_lamps(sc):
    """Whether lamps stand along the way in the setting of [sc]."""
    return sc.setting in LAMPS or sc.place in ('city', 'park')


# ------------------------------------------------------------------ roads
def bend(points, widths):
    """A road or path in perspective: a smooth centre line through [points] whose half-width runs through [widths]."""
    return ribbon(curve(points), [2 * w for w in widths])


def promenade(sc, top, bottom):
    """A paved path along the shore from row [top] to row [bottom]: a verge and a low wall between it and the beach, a pale edge
    and the joints of the slabs. It runs across the whole picture, parallel to the water. Returns the paving."""
    verge = fill_below(line(top - 8, 0.8, 90, 0.7)).intersection(box(X0, 0, X1, top))
    sc.addp(verge, 'verge')
    tufts = unary_union([Polygon([(x, top - 6), (x + d, top - 11.5), (x + 2.4, top - 6)]) for i, x in enumerate(range(X0, X1, 13))
                         for d in (-0.6, 2.6) if i % 5 not in (1, 2)])
    sc.addp(tufts, 'verge')
    sc.addp(box(X0, top - 4, X1, top + 0.4), 'stone')
    sc.addp(box(X0, top - 4.8, X1, top - 2.8), 'kerb')
    return slabs(sc, top, bottom)


def slabs(sc, top, bottom):
    """A paved way from row [top] to row [bottom] across the whole picture. Returns the paving."""
    paving = box(X0, top, X1, bottom)
    sc.addp(paving, 'paving')
    # The joints run away from the viewer to the horizon above the middle of the picture.
    joints = [Polygon([(x + (300 - x) * 0.18, top), (x + (300 - x) * 0.18 + 0.7, top), (x + 0.9, bottom), (x, bottom)])
              for x in range(X0 - 60, X1 + 60, 52)]
    sc.addp(unary_union(joints).intersection(paving), 'stone', 0.45, 0.6)
    sc.addp(box(X0, bottom - 1.6, X1, bottom), 'kerb')
    return paving


# The road of a run inland: it comes in from the left foreground and bends away to a vanishing point near the sun, so the
# side-on runner, facing right, runs along it. It stays above the scene's bottom row (`art.check_bottom_row`).
RUN_ROAD = [(X0, 199), (0, 199), (150, 199), (262, 198.5), (338, 193), (386, 180), (404, 166), (424, 154), (452, 146), (476, 142)]
RUN_AT = (270, 202, 44)  # the runner's x, the ground under the toe and the height


def run_road(sc):
    """A quiet road without a centre line: asphalt with pale edges, in winter under a thin layer of snow with the tracks of wheels,
    between banks. Returns the road."""
    mid = curve(RUN_ROAD)
    n = len(mid) - 1
    half = [13.0 * min(1.0, max(0.06, (y - 140) / 58)) for _, y in mid]
    near, far = [], []
    for i, (x, y) in enumerate(mid):
        (ax, ay), (bx, by) = mid[max(i - 1, 0)], mid[min(i + 1, n)]
        ln = math.hypot(bx - ax, by - ay)
        nx, ny = -(by - ay) / ln, (bx - ax) / ln
        near.append((x + nx * half[i], y + ny * half[i]))
        far.append((x - nx * half[i], y - ny * half[i]))
    road = Polygon(far + near[::-1]).buffer(0)
    sc.addp(road, 'road')
    if sc.snowy:
        tracks = [ribbon([(x + (fx - x) * t, y + (fy - y) * t) for (x, y), (fx, fy) in zip(near, far)], [4.2, 4.2, 3.8, 0.4]) for t in (0.34, 0.72)]
        sc.addp(unary_union(tracks), 'print', 0.7, 0.8)
    edge = ('snow', 0.95, 0.85, 2.4) if sc.snowy else ('deck', 0.6, 0.3, 1.2)
    sc.addp(unary_union([ribbon(side, [edge[3], edge[3], edge[3], 0.4]) for side in (near, far)]), *edge[:3])
    return road


PLACE_PATH = [(X0, 204), (140, 204), (270, 202), (350, 197), (420, 189), (500, 181), (X1, 174)]  # through a forest or a park, below the pond


def winding(sc, points, widths):
    """The path of a forest, of earth, or of a park, paved with pale edges. Returns its surface."""
    way = bend(points, widths)
    if sc.place == 'park':
        sc.addp(way.buffer(1.1), 'kerb')
    sc.addp(way, 'paving' if sc.place == 'park' else 'path')
    return way


def run(k):
    sc = LocalScene('Run in %s: along %s' % (LABEL[k], 'the shore' if k in BY_THE_SEA else 'a quiet road that bends away'), k)
    settings.env(sc, 152 if k in BY_THE_SEA else 142)
    x, y, h = RUN_AT
    if k in BY_THE_SEA:
        surface = promenade(sc, 184, 211)
        beside_both(sc, 178, 350, 175, 174)
    elif sc.place:
        beside_both(sc, 178, 356, 167, 165)
        surface = slabs(sc, 168.2, 211) if sc.place == 'city' else winding(sc, PLACE_PATH, (9, 9, 8.4, 6.6, 5.2, 4.2, 3))
    else:
        surface = run_road(sc)
        beside_both(sc, 176, 346, 176 if k == 'desert' else 167, 160)
    if has_lamps(sc):
        for at in (216, 338) if k in BY_THE_SEA else (344,):
            street_lamp(sc, at, 186 if k in BY_THE_SEA or sc.place == 'city' else 178)
    f = runner(x, y, h)
    with way_light(sc, f, wild=not has_lamps(sc)):
        add_person(sc, f, surface, f.body.shoes[1:])
        add_shoes(sc, f)
        warm(sc, f.body, h, 6, 'accent')
    return sc


# ------------------------------------------------------------------ trail
TRAIL_AT = (262, 203, 44)
TRAIL_NEAR = [(X0, 206), (60, 206), (180, 205), (262, 201.5), (318, 195), (356, 187), (376, 180), (374, 174.5), (362, 171)]
TRAIL_FAR = [(368, 174), (352, 169.5), (334, 166), (326, 161), (342, 156.5), (360, 153.5), (362, 149.5), (352, 146)]
TRAIL_CREST = [(X0, 184), (120, 187), (200, 189), (262, 187), (318, 179), (362, 171.5), (410, 170), (500, 177), (620, 172), (X1, 184)]


def curve_through(points):
    """A smooth line of hills through [points]."""
    return curve(points, 6)


def hill(sc, y, amp, lam, ph, shade=0.0):
    g = fill_below([(x, y - amp * (0.5 + 0.5 * math.sin(2 * math.pi * x / lam + ph)) ** 1.6) for x in range(X0, X1 + 1, 6)])
    sc.addg(g, 'ground', y - amp, VH)
    if shade:
        sc.addp(g, 'ground2', shade, shade)
    return g


def green(sc):
    """In the tropical trail and hike scenes the ground is the green of the forest, not the sand of the beach."""
    if sc.setting == 'tropical':
        for t, stops in (('light', ('#63BE86', '#2F9168')), ('day', ('#63BE86', '#2F9168')), ('dark', ('#265A63', '#193F4E'))):
            sc.P[t] = dict(sc.P[t], ground=[(0, stops[0], 1), (1, stops[1], 1)], ground2=stops[1], path='#5C5060' if t == 'dark' else '#C9835A')


def trail(k):
    sc = LocalScene('Trail run in %s: a narrow path that winds into the hills' % LABEL[k], k)
    green(sc)
    if sc.place:
        settings.env(sc, 150)
    else:
        settings.sky(sc, sun_r=26)
        settings.backdrop(sc, 150)
        hill(sc, 146, 16, 230, 0.2, 0.45)
    far = hill(sc, 170, 25, 300, 0.25, 0.2)
    sc.addp(bend(TRAIL_FAR, (2.7, 2.4, 2.0, 1.6, 1.2, 0.6)).intersection(far), 'path')
    if k == 'tropical':
        props.palms(sc, (208, 168, 66, -0.12), (222, 170, 48, 0.16))
        for x, y, s in ((392, 172, 1.0), (180, 178, 1.15)):
            with sc.part('Prop', min_scale=props.MIN_SCALE):
                props.bush(sc, x, y, s)
    else:
        # Where the sun stands on the left there are only small ones, clear of the path that winds up on the right.
        if sc.sun_x >= 300:
            props.beside(sc, 190, 172)
        else:
            props.beside(sc, 178, 172, far=True)
            props.beside(sc, 306, 163, far=True)
    front = fill_below(curve_through(TRAIL_CREST))
    sc.addg(front, 'ground', 170, VH)
    path = bend(TRAIL_NEAR, (5.6, 5.6, 5.6, 5.6, 5.0, 4.0, 2.8)).intersection(front)
    sc.addp(path, 'path')
    if sc.snowy:
        footprints(sc, [(TRAIL_AT[0] - 26 - 13 * i, 204.2 + (1.5 if i % 2 else -1.1)) for i in range(16)]
                   + [(290, 197.6), (303, 199.0), (315, 194.2), (328, 194.6), (339, 189.6), (351, 189.0)])
    else:
        props.stones(sc, [(186, 197, 2.4), (193, 198, 1.5), (322, 205, 2.8), (331, 206, 1.7), (398, 192, 2.0), (120, 197, 2.2), (452, 200, 2.6)])
    x, y, h = TRAIL_AT
    f = runner(x, y, h)
    with way_light(sc, f, slope=0.12):
        add_person(sc, f, path, f.body.shoes[1:])
        add_shoes(sc, f)
        sc.gear(vest(f), 'accent2')
        if not sc.snowy:
            sc.gear(cap(f), 'accent')
        warm(sc, f.body, h, 6, 'accent')
    return sc


# ------------------------------------------------------------------ walk
def footprints(sc, places):
    """The prints that a person leaves in sand or snow."""
    sc.addp(unary_union([affinity.scale(Point(p).buffer(1, quad_segs=8), 3.1, 1.0) for p in places]), 'print', 0.9, 0.9)


WALK_AT = (300, 195, 48)


def walk(k):
    sand = k in BY_THE_SEA + ('desert', 'winter', 'forest_winter', 'park_winter')
    sc = LocalScene('Walk in %s: %s' % (LABEL[k], 'footprints behind the walker' if sand else 'a country path'), k)
    settings.env(sc, 160 if k in BY_THE_SEA else 152, wavy=not sand)
    x, y, h = WALK_AT
    if sc.place == 'city':
        surface = slabs(sc, 168.2, 211)
    elif sand:
        surface = box(X0, 182, X1, 212)
        footprints(sc, [(x - 16 - 15.5 * i, y - 0.6 + (1.7 if i % 2 else -1.7)) for i in range(1, 12)])
    else:
        surface = bend([(X0, 197), (120, 196), (240, 194), (300, 193.5), (372, 192), (470, 187), (600, 184), (X1, 183)], (6.6, 6.4, 5.4, 4.6))
        sc.addp(surface, 'paving' if sc.place == 'park' else 'path')
        props.stones(sc, [(210, 184, 2.2), (352, 204, 2.6), (360, 205, 1.6)])
    beside_both(sc, 196, 384, 180, 172)
    if k in ('countryside', 'winter') or sc.place and has_lamps(sc):
        street_lamp(sc, 352, 186)
    f = walker(x, y, h)
    with way_light(sc, f, wild=k in ('mountains', 'desert') or sc.place == 'forest'):
        add_person(sc, f, surface, f.body.shoes, under=(-0.3, 0.3))
        add_shoes(sc, f)
        warm(sc, f.body, h, 3, 'accent')
    return sc


# ------------------------------------------------------------------ hike
HIKE_AT = (292, 198, 46)
HIKE_SLOPE = 12
HIKE_NEAR = [(X0, 208), (120, 208), (212, 207.4), (244, 206.5), (268, 203), (292, 197.9), (316, 192.8), (338, 187.8), (358, 181.5), (356, 175), (342, 170.5)]
HIKE_FAR = [(348, 173), (332, 168.5), (318, 164), (324, 157.5), (342, 152), (344, 146.5), (334, 142)]


def summit_flag(sc, x, y):
    """The flag on a high summit: left out where the pill or the edge would cover it."""
    with sc.part('Landmark'):
        sc.addp(stroke([(x, y + 1), (x, y - 12)], 1.4), 'ink', 0.9, 0.85)
        sc.addp(Polygon([(x + 0.6, y - 12), (x + 12, y - 8.5), (x + 0.6, y - 5)]).buffer(0.5), 'accent')


def mountain(sc):
    """What the hiker climbs: a rocky peak under snow in the mountains and in winter, a forested ridge with a cloud in the
    tropics, round hills in the countryside, the headland on a coast, bare rock behind the dunes in the desert."""
    k = sc.setting
    if k in ('mountains', 'winter'):
        tops = [(X0, 100), (-250, 60), (-150, 104), (-60, 72), (40, 110), (104, 84), (190, 115), (228, 122.5), (266, 115), (326, 80), (386, 110), (440, 88),
                (505, 112), (600, 70), (700, 108), (800, 64), (900, 108), (X1, 80)]
        settings.peaks(sc, tops, 'back1', 'back2', 17)
        summit_flag(sc, 326, 80)
    elif k == 'tropical':
        def ridge(rows, key, shade):
            g = fill_below(curve_through(rows))
            sc.addp(g, key)
            s = -1 if sc.sun_x >= 300 else 1
            folds = [Polygon([(x, y - 1), (x + s * 7, y + 16), (x + s * 3, y + 34), (x + s * 12, VH), (x + s * 40, VH), (x + s * 26, y + 26)])
                     for x, y in shade]
            sc.addp(unary_union(folds).intersection(g).intersection(settings.BEHIND), 'hill3' if key == 'hill2' else 'hill2', 0.55, 0.6)

        ridge([(X0, 104), (-200, 84), (0, 106), (110, 88), (190, 100), (262, 98), (420, 106), (560, 84), (760, 104), (X1, 90)], 'hill1',
              ((110, 90), (250, 101), (560, 86)))
        ridge([(X0, 118), (-120, 112), (80, 122), (190, 116), (250, 100), (300, 82), (338, 77), (380, 88), (430, 104), (520, 118), (700, 108),
               (X1, 120)], 'hill2', ((300, 84), (338, 79), (384, 91), (252, 101)))
        cloud = unary_union([affinity.scale(Point(x, y).buffer(1, quad_segs=16), w, d) for x, y, w, d in
                             ((300, 94, 30, 5), (326, 90.5, 22, 6.4), (352, 95, 30, 4.6), (276, 97, 20, 3.4))])
        # By day the sky has clouds of its own.
        with sc.only('light', 'dark'):
            sc.addp(cloud, 'cloud', 0.92, 0.5)
    elif k == 'countryside':
        for rows, key in (([(X0, 100), (-100, 112), (60, 100), (160, 118), (240, 119), (300, 98), (350, 82), (404, 85), (480, 104), (640, 96), (X1, 110)], 'back1'),
                          ([(X0, 126), (0, 114), (150, 125), (250, 126), (330, 110), (420, 114), (540, 104), (700, 122), (X1, 112)], 'back2')):
            g = fill_below(curve_through(rows))
            sc.addp(g, key)
        for x, y, s in ((268, 124, 0.3), (279, 122, 0.24), (396, 115, 0.34), (408, 116, 0.26)):
            with sc.part('Scenery'):
                props.tree(sc, x, y, s)
    elif k == 'coast':
        settings.sea(sc, 180)
        land = curve_through([(246, 144), (256, 135), (274, 130), (284, 121), (298, 115), (308, 101), (324, 95), (340, 84), (372, 78), (430, 77),
                              (520, 84), (700, 74), (X1, 80)])
        water = curve([(246, 144), (262, 146.5), (282, 150), (306, 153.5)])
        g = Polygon(land + [(X1, 205), (306, 205)] + water[::-1]).buffer(0)
        sc.addp(g, 'back2')
        face = Polygon([(200, 90), (308, 90), (324, 95), (328, 108), (322, 118), (328, 132), (320, 146), (324, 205), (200, 205)])
        sc.addp(g.intersection(face), 'stone2')
        stacks = [Polygon([(a, 143.5 + d), (a + 3, 137 - d), (a + 8, 136 - d), (a + 13, 144 + d)]) for a, d in ((226, 0), (237, 2))]
        sc.addp(unary_union(stacks), 'stone2')
        settings.foam_line(sc, [(220, 144), (234, 144.2)] + [(x, y + 0.6) for x, y in water])
    else:
        rock = Polygon([(236, VH), (248, 106), (256, 102), (262, 90), (286, 88), (292, 97), (304, 95), (312, 79), (354, 77), (363, 85), (384, 88),
                        (396, 103), (440, 105), (452, 96), (560, 94), (572, 108), (X1, 110), (X1, VH)]).intersection(settings.BEHIND)
        sc.addp(rock, 'back2')
        sc.addp(props.dark_side(sc, rock, 318, tilt=20).intersection(rock), 'prop', 0.55, 0.6)
        sc.addp(unary_union([stroke([(200, y), (X1, y - 1.5)], 1.6) for y in (98, 110)]).intersection(rock), 'prop2', 0.45, 0.5)
        settings.dunes(sc, ((HORIZON - 5, 4, 330, 3.6, 'back1'), (HORIZON + 10, 5, 240, 2.9, 'back3')))


def hike(k):
    sc = LocalScene('Hike in %s: a path that narrows as it climbs' % LABEL[k], k)
    green(sc)
    if sc.place:
        settings.env(sc, 150)
    else:
        settings.sky(sc, 206, 24)
        mountain(sc)
    if k == 'coast':
        middle = fill_below(curve_through([(X0, 178), (180, 177), (252, 171), (296, 157), (312, 149.5), (340, 142), (420, 136), (600, 140), (X1, 138)]))
        sc.addp(middle, 'back1')
    else:
        if not sc.place:
            hill(sc, 156, 14, 260, 5.2, 0.3)
        middle = hill(sc, 176, 20, 330, 0.9, 0.12)
    # In a forest it goes on behind the fold of the hill, between the trunks.
    far = [(348, 173), (337, 168.5), (342, 164), (356, 160), (372, 156), (390, 151)] if sc.place else HIKE_FAR
    sc.addp(bend(far, (2.7, 2.3, 1.9, 1.5, 1.0, 0.5)).intersection(middle), 'path')
    if k == 'countryside':
        props.signpost(sc, 234, 188, 0.95)
    elif k == 'coast':
        props.cairn(sc, 236, 196, 0.9)
    elif k == 'tropical':
        props.palms(sc, (210, 186, 84, -0.1), (230, 189, 60, 0.12))
    if k in BY_THE_SEA + ('countryside',):
        props.beside(sc, 402, 173, far=True)
    else:
        props.beside(sc, 384, 169)
    front = fill_below(curve_through([(X0, 200), (160, 199), (232, 198), (268, 192), (316, 180), (356, 170), (410, 170), (520, 180), (X1, 186)]))
    if k == 'coast':
        sc.addp(front, 'back1')
        sc.addp(front, 'back2', 0.3, 0.3)
    else:
        sc.addg(front, 'ground', 168, VH)
    path = bend(HIKE_NEAR, (5.8, 5.8, 5.8, 5.6, 5.2, 4.4, 2.9)).intersection(front)
    sc.addp(path, 'path')
    if sc.snowy:
        footprints(sc, [(268 - 14 * i, 203.6 + min(i, 3) * 1.1 + (1.2 if i % 2 else -1.2)) for i in range(14)])
    else:
        props.stones(sc, [(262, 192, 2.2), (330, 200, 2.6), (339, 200.5, 1.6), (210, 198, 2.0), (384, 190, 2.4)])
    x, y, h = HIKE_AT
    f, pack, poles = hiker(x, y + 3.6, h, HIKE_SLOPE)
    with way_light(sc, f, slope=math.tan(math.radians(HIKE_SLOPE))):
        sc.gear(poles, 'ink')
        sc.gear(pack, 'accent')
        add_person(sc, f, path, f.body.shoes, under=(-0.3, 0.3), slope=HIKE_SLOPE)
        warm(sc, f.body, h, 6, 'accent2')
    return sc


# ------------------------------------------------------------------ bike
BIKE_AT = (278, 181, 15.4)  # the rear hub's x, the ground under the tyres and the wheel radius


def wheel_tracks(sc, rows):
    """The tracks that wheels have pressed into the thin snow of a road, along [rows]."""
    sc.addp(unary_union([fill_below(line(y, 0.35, 130, y)).difference(fill_below(line(y + 2.8, 0.35, 90, y))) for y in rows]), 'print', 0.7, 0.8)


def ride(sc, b, spot, frame, fall=0.0):
    """A bike and its rider with their shadow, in winter with mittens, at night with a light in front and a red one behind. [fall]: how
    many units the way falls over one unit forward."""
    x0, _, x1, y1 = b['wheels'].bounds
    front, rear = [b[key].centroid.coords[0] for key in ('front', 'rear')]
    beam(sc, *front, 1.3 * (x1 - x0) * 0.62, y1, slope=-fall)
    stand(sc, spot, ((x0 + x1) / 2, y1), *(b[key] for key in ('wheels', 'frame', 'parts', 'rider')))
    add_bike(sc, b, frame)
    if sc.cold:
        with sc.finely():
            sc.piece(b['mittens'], frame)
    spark(sc, *front, 1.3)
    spark(sc, *rear, 1.0, '#FF5A52')


def bike(k):
    sc = LocalScene('Cycling in %s: a road bike on the road' % LABEL[k], k)
    settings.env(sc, 148 if k in BY_THE_SEA else 150, sun_x=None if k == 'desert' else settings.PASS)
    if k in BY_THE_SEA:
        sc.addp(fill_below(line(161, 0.8, 90, 0.7)), 'verge')
        sc.addp(box(X0, 166.4, X1, 169), 'kerb')
    if not sc.snowy:
        beside_both(sc, 214, 396, 165, 165)
    if sc.place == 'park':
        slabs(sc, 168, 187)
    else:
        sc.addp(box(X0, 168, X1, 187), 'road')
    if sc.snowy:
        wheel_tracks(sc, (173, 180))
        sc.addp(unary_union([box(X0, 166, X1, 169), box(X0, 186, X1, 189)]), 'snow', 0.95, 0.85)
    elif sc.place != 'park':
        sc.addp(unary_union([stroke([(x, 176), (x + 14, 176)], 1.5) for x in range(X0, X1, 40)]), 'dash', 0.9)
    if sc.place == 'city':
        sc.addp(unary_union([box(X0, 166.4, X1, 168.4), box(X0, 186.6, X1, 188.6)]), 'edge')
    sc.addg(box(X0, 187, X1, VH + 2), 'ground', 150, VH)
    if sc.snowy:
        # After the road, on which their long shadows fall.
        beside_both(sc, 214, 396, 165, 165)
    if has_lamps(sc):
        for x in (350,) if sc.place else (226, 350):  # in a city and a park the moon stands on the left
            street_lamp(sc, x, 168)
    ride(sc, road_bike(*BIKE_AT), bike_shadow(*BIKE_AT), 'accent')
    return sc


LAND = {'run': run, 'trail': trail, 'walk': walk, 'hike': hike, 'bike': bike}
