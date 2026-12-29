# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The snow scenes (docs/ux-art.md §8.1): each sport on ground of its own, so that they are told apart in a small picture.

- Downhill skiing and snowboarding: a groomed slope under high peaks, with the track that the turn has cut.
- Ski touring: the same peaks from a steep slope of untouched snow with one skin track.
- Cross-country: a trail in the forest, two pairs of grooves for the classic stride, ribbed snow with the herringbone marks of
  the skis for skating.
- Snowshoeing: deep snow between large spruces, with prints of the size of the shoes.
- Ice skating: the ice of a frozen lake with long curved cuts, between swept snow.

They look the same in every setting but the tropical one, Surf mode's twist: the snow runs down to a warm sea, with a palm
under snow and a surfboard stuck in it like a pair of skis outside a lodge."""
import math
import random

from shapely import affinity
from shapely.geometry import Point, box
from shapely.ops import unary_union

import props
import settings
import winter_figures as people
from art import HORIZON, PAL, VH, X0, X1, board, by_light, lin, stroke, wave_y
from family_scene import FamScene
from figures import ground_shadow
from land import beside_both
from settings import fill_below, line
from lamps import headlamp
from places import GROUND
from sky import lights, moon_glade
from snow import add_cast, drifts, forest, grove, spruce
from water_gear import curve, drops, ribbon

H = 45  # the height of the people
LOW = 48  # of those who ride or skate low, so that they are as large in the picture as the others
PASS = settings.PASS


# ------------------------------------------------------------------ Surf mode's twist
def palm_snowy(sc, x, y, s=1.0, lean=8):
    """A palm in the tropical palette with snow lying on its fronds (the Surf-mode twist)."""
    top = (x + lean * s * 2.2, y - 64 * s)
    trunk = unary_union([stroke([(x + lean * s * 2.2 * t ** 1.5, y - 64 * s * t),
                                 (x + lean * s * 2.2 * (t + 0.1) ** 1.5, y - 64 * s * (t + 0.1))], (5.5 - 2.5 * t) * s)
                         for t in [i / 10 for i in range(10)]])
    sc.addt(trunk, 'trunk')
    fronds, snow = [], []
    for a, ln, droop in ((160, 40, 14), (130, 34, 10), (95, 26, 4), (55, 34, 10), (20, 40, 14), (-10, 30, 16)):
        r = math.radians(a)
        pts = [(top[0] + math.cos(r) * ln * s * t, top[1] - math.sin(r) * ln * s * t + droop * s * t * t)
               for t in [i / 12 for i in range(13)]]
        fronds.append(unary_union([stroke(pts[i:i + 2], (6.5 * math.sin(math.pi * (0.15 + 0.85 * i / 12)) + 1) * s)
                                   for i in range(12)]))
        # snow on the upper side of the inner half of each frond
        snow.append(unary_union([stroke([(p[0], p[1] - 2.2 * s) for p in pts[1:8]], 2.6 * s)]))
    sc.addt(unary_union(fronds), 'palm')
    sc.addp(unary_union(snow).intersection(unary_union(fronds).buffer(1.2 * s)), 'snow', 0.95, 0.9)
    sc.addp(Point(top[0], top[1] - 1.5 * s).buffer(3.2 * s), 'snow', 0.95, 0.9)


def board_in_snow(sc, x, y, s=1.0):
    """A surfboard stuck upright in the snow, nose up, the tail (and its fins) buried."""
    b = board(52 * s, 14 * s, nose=0.85, tail=0.55, squash=1.0)
    g = affinity.translate(affinity.rotate(b, -84, origin=(0, 0)), x, y - 20 * s)
    g = g.intersection(box(X0, -10, X1, y + 2))
    sc.addt(g, 'deck')
    sc.addt(affinity.translate(affinity.rotate(box(-2 * s, -8, 4 * s, 8), -84, origin=(0, 0)), x, y - 20 * s)
            .intersection(g), 'accent')
    sc.addt(affinity.translate(affinity.rotate(box(-26 * s, -0.6 * s, 26 * s, 0.6 * s), -84, origin=(0, 0)), x,
                               y - 20 * s).intersection(g.buffer(-1.2 * s)), 'rail', 0.5, 0.5)
    sc.addp(affinity.scale(Point(x, y + 1).buffer(9 * s, quad_segs=12), 1, 0.3), 'ground2', 0.8, 0.8)


def twist_props(sc, palm_x=178, palm_y=176, board_x=430, board_y=172, palm_s=0.9, board_s=1.0, slope=False):
    """Surf mode's twist in the foreground (in front of a piste): a palm under snow and a surfboard stuck in the
    snow. On a [slope] they cannot move sideways. Nothing in the other settings."""
    if sc.app_setting != 'tropical':
        return
    kind = 'Scenery' if slope else 'Prop'
    with sc.part(kind, min_scale=props.MIN_SCALE):
        palm_snowy(sc, palm_x, palm_y, palm_s, lean=7)
    with sc.part(kind):
        board_in_snow(sc, board_x, board_y, board_s)


def beach_env(sc, y):
    """The tropical beach that the snow from row [y] runs down to."""
    sc.add(box(X0, -2, X1, HORIZON + 40), *by_light(lambda P: lin(0, 0, 0, HORIZON, *P['sky'])))
    sun = Point(452, HORIZON + 2).buffer(28, quad_segs=24).intersection(box(X0, -2, X1, HORIZON))
    lights(sc, sun, lin(0, HORIZON - 28, 0, HORIZON, *PAL['light']['sun']))
    sc.add(box(X0, HORIZON, X1, VH + 2), *by_light(lambda P: lin(0, HORIZON, 0, VH, *P['far'])))
    sc.addt(fill_below(line(140, 1.8, 70, 0.3)), 'w1')
    moon_glade(sc, y - 6)
    shore = line(y - 6, 2.0, 160, 0.5)
    sc.add(fill_below(shore), *by_light(lambda P: lin(0, y - 8, 0, VH, *P['sand'])))
    sc.addt(stroke(shore, 2.0), 'foam', 0.9, 0.7)


# ------------------------------------------------------------------ environments
def snow_ground(sc, y):
    sc.addg(fill_below(line(y, 3.0, 170, 0.5)), 'ground', y - 4, VH)
    sc.addp(fill_below(line(y + 24, 4, 240, 1.4)), 'ground2', 0.3, 0.4)


def alpine_env(sc, y=152):
    """High white peaks above a tree line."""
    sc.sky_key += ' peaks'
    if sc.app_setting == 'tropical':
        beach_env(sc, y)
    else:
        settings.sky(sc)
        settings.peaks(sc, settings.PEAKS, 'back1', 'back2', 0)
        foot = settings.low_at(HORIZON + 13, 5, 300)
        forest(sc, lambda x: wave_y(foot, x) + 2, (7, 14), 21, gap=(0.5, 1.0), clear=((192, 232),))
        sc.addp(fill_below(foot), 'back1')
    snow_ground(sc, y)


def snow_of(k):
    """The palette of a sport of the trails or the lake: that of the place in winter, else that of the winter."""
    return k if k in settings.SET and k.startswith(settings.PLACES) else 'winter'


def forest_env(sc, y=152):
    """Low white hills with spruces: the land of the cross-country trails."""
    if sc.app_setting == 'tropical':
        beach_env(sc, y)
    elif sc.place:
        settings.env(sc, y)
        return
    else:
        settings.sky(sc)
        settings.backdrop(sc, y)
    snow_ground(sc, y)


def beside_trail(sc, big=(386, 165, 74), small=(405, 167, 46), far=(196, 161, 44)):
    """Snowy spruces beside a trail, in an uneven group and one alone; under Surf mode the palm and the board."""
    if sc.app_setting == 'tropical':
        twist_props(sc, palm_x=190, palm_y=far[1], board_x=412, board_y=big[1])
        return
    if sc.place:
        beside_both(sc, *big[:2], *far[:2])
        return
    for group in ((big, small), (far,)):
        with sc.part('Prop', min_scale=props.MIN_SCALE):
            grove(sc, spruce, *group)


# ------------------------------------------------------------------ people
def shadow(sc, x, y, *shapes):
    """The long blue shadow of the figure and its gear, which stand at (x, y)."""
    g = unary_union([q for s in shapes for q in (s if isinstance(s, (list, tuple)) else [s])])
    add_cast(sc, g, x, y, sc.sun_x)


def wear(sc, body, lean, colour='accent', h=H):
    """The woollen hat and the mittens."""
    sc.gear(people.pompom(body, h, lean), 'accent2')
    sc.gear(people.beanie(body, h, lean), colour)
    sc.gear(people.mittens(body, h), colour)


def slope(sc, crest):
    """A slope of snow in front of the environment, bright along its crest. Returns its surface."""
    surface = fill_below(curve(crest, 6))
    sc.addg(surface, 'ground', min(y for _, y in crest) + 20, VH)
    return surface


def ridges(sc, surface, crest, rows, a=0.5):
    """The fine ribs that a groomer leaves, along the [crest]."""
    top = curve(crest, 4)
    ribs = unary_union([stroke([(x, y + d) for x, y in top], 0.7) for d in rows])
    sc.addp(ribs.intersection(surface).intersection(box(X0, 0, X1, 211.5)), 'ground2', a, a)


# ------------------------------------------------------------------ the slopes
PISTE = [(X0, 104), (40, 122), (150, 141), (250, 152), (340, 165), (430, 184), (540, 200), (X1, 206)]


def piste(sc):
    surface = slope(sc, PISTE)
    ridges(sc, surface, PISTE, (5, 9, 14, 20, 27, 35, 44, 54))
    if sc.app_setting == 'tropical':
        twist_props(sc, palm_x=196, palm_y=150, board_x=398, board_y=186, palm_s=0.72, board_s=0.8, slope=True)
        return
    for x, h in ((368, 46), (384, 30), (150, 38)):
        with sc.part('Scenery'):
            grove(sc, spruce, (x, wave_y(PISTE, x) + 3, h))


def carved(sc, points, tails, fall, width):
    """The track that the edges cut into the snow: a curve through [points] and on into each of the [tails], where it runs [fall]
    degrees downhill like the ski that cuts it."""
    c, s = math.cos(math.radians(fall)), math.sin(math.radians(fall))
    lines = []
    for x, y in tails:
        dx, dy = x - tails[-1][0], y - tails[-1][1]
        mid = curve([(px + dx, py + dy) for px, py in points] + [(x - d * c, y - d * s) for d in (18, 9, 0)], 8)
        (ax, ay), (bx, by) = mid[-3], mid[-1]
        assert abs(math.degrees(math.atan2(by - ay, bx - ax)) - fall) < 4, 'a track does not run into its ski'
        lines.append(ribbon(mid, [0.3, width * 0.7, width]))
    sc.addp(unary_union(lines), 'print', 0.95, 0.95)


def spray(sc, x, y, reach, rise, seed):
    """Snow that the edge throws up behind the tail, bright where the sun comes through. It stays low."""
    r = random.Random(seed)
    jets, bright = [], []
    for i in range(9):
        # Each jet leaves the edge a little farther back, rises and falls over; between them the snow behind shows through.
        up, far = r.uniform(0.25, 1.0), r.uniform(0.62, 1.0)
        a = x - 1.3 * i
        path = curve([(a, y - 0.3 * i), (a - 0.45 * far * reach, y - 0.75 * up * rise), (a - 0.85 * far * reach, y - 0.8 * up * rise + 0.1 * rise)], 4)
        (jets if i % 3 else bright).append(ribbon(path, [0.8, 1.7, 0.4]))
    dust = drops(x - 0.35 * reach, y - 0.2 * rise, -1, 0.75 * reach, rise, n=16, size=0.62, seed=seed, start=8, end=62)
    snow = unary_union(jets + [dust])
    sc.addp(snow, 'spray')
    sc.addp(unary_union(bright), 'snow', 0.95, 0.95)
    sc.mark(snow, *bright)


def alpine_ski(k):
    sc = FamScene('Alpine skiing: a skier in a carved turn on a groomed slope', k, 'winter')
    alpine_env(sc)
    sc.foreground()
    piste(sc)
    x, y = 288, 184
    s = people.alpine_skier(x, y, H, 22)
    carved(sc, [(200, 144), (234, 146), (248, 151), (234, 156), (214, 160), (218, 165)], s['tails'], s['fall'], 1.6)
    shadow(sc, x + 4, y + 3, s['body'].shape, s['skis'], s['poles'])
    spray(sc, x - 8, y + 9, 34, 13, 4)
    sc.gear(unary_union(s['poles']), 'ink')
    for i in (0, 1):
        sc.gear(s['bases'][i], 'ink')
        sc.gear(s['skis'][i], 'accent')
    sc.figure(s['body'].shape)
    sc.gear(unary_union(s['boots']), 'accent2')
    wear(sc, s['body'], s['lean'])
    return sc


def snowboard(k):
    sc = FamScene('Snowboarding: a rider sideways on the edge of the board, coming down the slope', k, 'winter')
    alpine_env(sc)
    sc.foreground()
    piste(sc)
    x, y = 300, 190
    s = people.snowboarder(x, y, LOW, 13)
    carved(sc, [(186, 154), (214, 163), (236, 173)], s['tails'], s['fall'], 3.0)
    shadow(sc, x, y, s['body'].shape, s['board'])
    spray(sc, x - 10, y + 1, 36, 19, 6)
    sc.gear(s['base'], 'ink')
    sc.gear(s['board'], 'accent3')
    sc.figure(s['body'].shape)
    sc.gear(unary_union(s['boots']), 'accent2')
    sc.gear(unary_union(s['binds']), 'ink')
    wear(sc, s['body'], s['lean'], 'accent3', LOW)
    return sc


CLIMB = [(X0, 199), (90, 197), (190, 187), (250, 173), (310, 154), (370, 131), (430, 111), (520, 88), (640, 70), (X1, 40)]
BEACH_CLIMB = [p for p in CLIMB if p[0] < 370] + [(372, 134), (420, 127.5), (480, 127), (X1, 127)]  # it leaves the sun of the beach free


def ski_touring(k):
    sc = FamScene('Ski touring: a tourer on skins up a steep slope of untouched snow', k, 'winter')
    alpine_env(sc)
    sc.foreground()
    slope(sc, BEACH_CLIMB if sc.app_setting == 'tropical' else CLIMB)
    drifts(sc, ((346, 168, 26), (404, 172, 34), (352, 190, 30), (206, 194, 20)))
    if sc.app_setting == 'tropical':
        twist_props(sc, palm_x=204, palm_y=196, board_x=372, board_y=146, palm_s=0.8, board_s=0.7, slope=True)
    x, y, climb = 279, 191, 18
    s = people.ski_tourer(x, y, H, climb)
    mid = curve([(X0, 211), (70, 210), (170, 207), (232, 201), (262, y + 6.2), (300, s['snow'](300) + 1.4)], 8)
    sc.addp(unary_union([ribbon([(px, py + d) for px, py in mid], [0.8, 1.3, 1.5]) for d in (-3.4, 0.4)]).intersection(box(X0, 0, X1, 211.6)),
            'print', 0.95, 0.95)
    f = s['figure']
    with headlamp(sc, f.body, H, f.ground, slope=math.tan(math.radians(climb))):
        shadow(sc, x + 6, y, f.body.shape, s['pack'], s['skis'])
        sc.gear(unary_union(s['poles']), 'ink')
        sc.gear(unary_union(s['skins']), 'ink')
        sc.gear(unary_union(s['skis']), 'accent2')
        sc.figure(f.body.shape)
        sc.gear(unary_union(s['boots']), 'accent3')
        sc.gear(s['pack'], 'accent')
        wear(sc, f.body, s['lean'])
    return sc


# ------------------------------------------------------------------ the trails
def xc_ski(k):
    sc = FamScene('Cross-country skiing (classic): the diagonal stride in the groomed tracks', k, snow_of(k))
    forest_env(sc)
    sc.foreground()
    x, y = 304, 189
    sc.addp(box(X0, y - 20, X1, y + 9), 'snow', 0.8, 0.04)
    for row in (y - 14.5, y - 11, y + 0.8, y + 5.2):
        sc.addp(box(X0, row - 0.8, X1, row + 0.8), 'print', 0.95, 0.95)
        sc.addp(box(X0, row + 0.8, X1, row + 1.5), 'snow', 1.0, 0.18)
    beside_trail(sc)
    s = people.classic_skier(x, y, H)
    f = s['figure']
    with headlamp(sc, f.body, H, y):
        shadow(sc, x, y, f.body.shape, s['skis'], s['poles'])
        sc.gear(unary_union(s['poles']), 'ink')
        sc.gear(unary_union(s['skis']), 'accent')
        sc.figure(f.body.shape)
        wear(sc, f.body, s['lean'])
    return sc


def xc_skate(k):
    sc = FamScene('Cross-country skiing (skating): a push off the turned-out ski, both poles planted', k, snow_of(k))
    forest_env(sc)
    sc.foreground()
    x, y = 300, 191
    # The ribs of the groomer, wider apart towards the viewer.
    sc.addp(box(X0, y - 23, X1, y + 17), 'snow', 0.9, 0.04)
    rows, row = [], y - 22.0
    while row < y + 16:
        gap = 1.9 + (row - y + 22) * 0.045
        rows.append(box(X0, row, X1, row + 0.42 * gap))
        row += gap
    sc.addp(unary_union(rows), 'back2', 0.62, 0.75)
    marks = []
    for i in range(22):
        # Each push leaves one long cut, turned out to one side and then to the other: a herringbone.
        at = x - 32 - 17 * i
        marks.append(ribbon([(at - 13, y - 2.5), (at + 13, y - 11)] if i % 2 else [(at - 13, y - 0.5), (at + 13, y + 9)], [0.8, 2.6, 0.8]))
    sc.addp(unary_union(marks), 'print', 1.0, 1.0)
    beside_trail(sc)
    s = people.skate_skier(x, y, H)
    f = s['figure']
    with headlamp(sc, f.body, H, y):
        shadow(sc, x, y, f.body.shape, s['skis'], s['poles'])
        sc.gear(unary_union(s['poles']), 'ink')
        sc.gear(unary_union(s['skis']), 'accent3')
        sc.figure(f.body.shape)
        wear(sc, f.body, s['lean'], 'accent3')
    return sc


def snowshoe(k):
    sc = FamScene('Snowshoeing: a walker on snowshoes leaving prints in deep snow', k, snow_of(k))
    forest_env(sc)
    sc.foreground()
    beside_trail(sc, big=(380, 176, 100), small=(404, 182, 60), far=(192, 168, 62))
    drifts(sc, ((360, 188, 30), (230, 178, 24), (420, 200, 40), (330, 176, 18)))
    x, y = 300, 193
    s = people.snowshoer(x, y, H)
    f = s['figure']
    # Prints as large as the shoes, one step apart, each with a wall of snow behind and the line that the tail drags.
    (ax, ay), (bx, by) = [people.ball(f, i) for i in (0, 1)]
    step = ax - bx
    prints, walls = [], []
    for i in range(1, 9):
        p = affinity.translate(people.snowshoe(people.SNOWSHOE * H), bx - 1.6 - step * i, by - (3.4 if i % 2 else 0.2))
        assert abs((p.bounds[2] - p.bounds[0]) - (s['shoes'][1].bounds[2] - s['shoes'][1].bounds[0])) < 0.6, 'a print of another size than the shoe'
        prints.append(p.union(stroke([(p.bounds[0], by - (3.4 if i % 2 else 0.2)), (p.bounds[0] - 4, by - (3.4 if i % 2 else 0.2) + 0.3)], 0.9)))
        walls.append(p.difference(affinity.translate(p, 0.6, 1.5)))
    sc.addp(unary_union(prints), 'print', 0.95, 0.95)
    sc.addp(unary_union(walls), 'cast', 0.75, 0.9)
    with headlamp(sc, f.body, H, y):
        shadow(sc, x, y, f.body.shape, s['shoes'], s['poles'])
        sc.gear(unary_union(s['poles']), 'ink')
        sc.gear(unary_union(s['shoes']), 'accent')
        sc.gear(unary_union(s['webs']), 'accent2')
        sc.figure(f.body.shape)
        wear(sc, f.body, s['lean'])
    return sc


# ------------------------------------------------------------------ the lake
PLACE_ICE = 169  # the far edge of the ice in the forest and the park


def check_bank(sc, ice, swept, cracks):
    """Fails when a tree or a bench reaches over the edge of the [ice] (its shadow and the snow around its foot may), or when one of the
    [cracks] runs over the [swept] snow at the edge or its shadow."""
    assert not cracks.intersects(swept), '%s: a crack runs over the swept snow' % sc.name
    for part in sc.parts:
        for i in part['layers'] if part['kind'] == 'Prop' else ():
            assert i in sc.loose or not sc.layers[i][0].intersects(ice), '%s: a tree or a bench stands on the ice' % sc.name


def ice_skate(k):
    sc = FamScene('Ice skating: a skater stroking across a frozen lake', k, snow_of(k))
    forest_env(sc, 150)
    sc.foreground()
    x, y = 302, 189
    # In a place the trees and the bench stand lower than those of the open land (`beside_trail`), so the ice begins below their feet.
    far, near = line(PLACE_ICE if sc.place else 161, 1.0, 120, 0.4), line(206, 1.6, 150, 1.1)
    ice = fill_below(far).difference(fill_below(near))
    sc.addg(ice, 'ice', 160, 208)
    if sc.place == 'forest':  # the snow of the bank covers the foot of the tall trunk that stands in the group of spruces
        sc.addg(affinity.scale(Point(416, 164).buffer(1, quad_segs=6), 13, 5.5), 'ground', GROUND - 4, VH)
    # The snow that was swept off the ice lies along its edges.
    heaps = unary_union([affinity.scale(Point(px, wave_y(far, px)).buffer(1, quad_segs=6), w, h) for px, w, h in
                         ((settings.SEEN[0] + 17 * i, 13 + 5 * (i * 7 % 3), 2.2 + 0.7 * (i * 5 % 3)) for i in range(43))])
    heaps_cast = affinity.translate(heaps, 1.5, 1.2)
    sc.addp(heaps_cast, 'cast', 0.5, 0.6)
    sc.addp(heaps, 'snow', 1.0, 0.24)
    beside_trail(sc, big=(388, 160, 60), small=(404, 161, 38), far=(190, 160, 38))
    down = 6 if sc.place else 0  # the left cracks begin near the edge of the ice
    cracks = [curve([(px, py + down) for px, py in points], 3) for points in ([(214, 173), (232, 171), (244, 174.5), (262, 172.5)], [(244, 174.5), (250, 179), (246, 183)])]
    cracks += [curve([(352, 176), (374, 179), (398, 176.5), (430, 180)], 3), curve([(374, 179), (380, 186), (372, 192)], 3)]
    cracks = unary_union([ribbon(c, [0.3, 0.9, 0.3]) for c in cracks])
    if sc.place:
        check_bank(sc, ice, heaps.union(heaps_cast), cracks)
    sc.addp(cracks, 'crack', 0.8, 0.6)
    cuts = [[(196, 200), (238, 199.5), (268, 196), (296, y + 0.5)], [(180, 187), (214, 191), (252, 191), (282, 184), (300, 176)],
            [(322, 200), (352, 197), (384, 189), (408, 180)], [(330, 183), (356, 187), (392, 198), (440, 201)], [(120, 178), (160, 183), (206, 181), (240, 177)]]
    sc.addp(unary_union([ribbon(curve(c), [0.3, 1.1, 0.8]) for c in cuts]), 'snow', 0.95, 0.75)
    s = people.ice_skater(x, y, LOW)
    f = s['figure']
    # By day a plain soft shadow, as under the others; else the reflection, which begins right under the blade that stands on the ice.
    mirrored = affinity.scale(unary_union([f.body.shape, *s['boots'], *s['blades']]), 1, -0.38, origin=(x, s['blades'][0].bounds[3])).simplify(0.2)
    assert mirrored.distance(s['blades'][0]) < 0.3 and mirrored.bounds[3] < 206, 'the reflection does not touch the blade'
    with sc.only('light', 'dark'):
        sc.addp(mirrored.intersection(ice), 'cast', 0.40, 0.5)
    with sc.only('day'):
        sc.addp(ground_shadow(x - 3, s['blades'][0].bounds[3] + 0.6, 24, 1.9), 'cast', 0.42)
    sc.addg(fill_below(near), 'ground', 204, VH)
    sc.addp(stroke(near, 1.4), 'snow', 1.0, 0.75)
    sc.figure(f.body.shape)
    sc.gear(unary_union(s['blades']), 'ink')
    sc.gear(unary_union(s['boots']), 'accent3')
    wear(sc, f.body, s['lean'], 'accent3', LOW)
    return sc


SNOW = {'alpine_ski': alpine_ski, 'snowboard': snowboard, 'ski_touring': ski_touring, 'xc_ski': xc_ski, 'xc_skate': xc_skate, 'snowshoe': snowshoe,
        'ice_skate': ice_skate}
