# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Scene families beyond the first sports: winter, the board family, racket and court sports, and more running and
cycling scenes (docs/ux-art.md §8).

A family scene is built for every scene setting (`APP_SETTINGS`, the tropical default first) from shared parts: an
environment (sky, backdrop, ground, side props) and a foreground (the subject: the figure, its equipment and what it
stands on). `FamScene.foreground()` marks where the foreground starts, so the generator (gen_family_kt.py) can store
each distinct environment and foreground once and the app joins them (SportArtFamilyData.kt).

- Winter sports always get snow: their environment is the alpine one in every setting except the tropical one, which
  is Surf mode's nonchalant twist (a piste running down to a tropical beach, a palm under snow, a surfboard stuck in
  the snow like a pair of skis outside a lodge).
- Land sports (skate, inline, scooter, outdoor courts, track, gravel, MTB) take the setting's environment (settings.py).
- Indoor sports (badminton, table tennis, squash, treadmill, indoor bike) look the same everywhere.
"""
import math
import random

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

import props
import settings
from art import HORIZON, PAL, VH, X0, X1, board, lin, solid, stroke
from bikes import add_bike, bike_shadow, gravel_bike, mtb, trainer_bike, turned
from figures import (alpine_skier, ground_shadow, ice_skater, rider, ski_tourer, snowboarder, snowshoer, treadmill, xc_classic,
                     xc_skater)
from land import BY_THE_SEA, add_person, add_shoes, beside_both, promenade
from land_figures import inline_skater, runner, scooter_rider, skateboarder
from props import pine
from settings import LocalScene, fill_below, line, snowcaps

APP_SETTINGS = ['tropical'] + settings.SETTINGS


class FamScene(LocalScene):
    """A family scene: paints resolve in `palette` (a settings.SET key); `setting` is the app's scene setting."""

    def __init__(self, name, setting, palette=None):
        super().__init__(name, palette or setting)
        self.app_setting = setting
        self.split = None

    def foreground(self):
        """Everything added from now on is the foreground (the subject and what it stands on)."""
        self.split = len(self.layers)

    def addt(self, g, key, a=1.0, a_dark=None):
        """A paint from the tropical palette whatever the scene's own palette (the Surf-mode twist)."""
        self.add(g, solid(PAL['light'][key], a), solid(PAL['dark'][key], a if a_dark is None else a_dark))

    def fig(self, g):
        """A person in the scene ink, part of the core."""
        self.figure(g)


# ------------------------------------------------------------------ winter environment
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


def alpine_peaks():
    """The outline of the peaks behind every snow sport, and its summits and valleys in turn."""
    r = random.Random(7)
    base, x, up = HORIZON + 4, X0, True
    pts = []
    while x < X1:
        x += 84 * r.uniform(0.6, 1.1)
        pts.append((x, base - (r.uniform(40, 62) if up else r.uniform(8, 22)) * 1.25))
        up = not up
    return Polygon([(X0, base)] + pts + [(X1 + 50, base), (X1 + 50, VH + 2), (X0, VH + 2)]).buffer(0), pts


def winter_env(sc, ground_y=150):
    """The environment of a winter sport: alpine peaks above snowy hills, or the Surf-mode twist in the tropical
    setting. The ground is snow in both."""
    if sc.app_setting == 'tropical':
        T = PAL
        sc.add(box(X0, -2, X1, HORIZON + 40), lin(0, 0, 0, HORIZON, *T['light']['sky']),
               lin(0, 0, 0, HORIZON, *T['dark']['sky']))
        sun = Point(452, HORIZON + 2).buffer(28, quad_segs=24).intersection(box(X0, -2, X1, HORIZON))
        sc.add(sun, lin(0, HORIZON - 28, 0, HORIZON, *[(o, c, 1) for o, c, _ in T['light']['sun']]),
               lin(0, HORIZON - 28, 0, HORIZON, *[(o, c, 1) for o, c, _ in T['dark']['sun']]))
        sc.sun(sun)
        sc.add(box(X0, HORIZON, X1, VH + 2), lin(0, HORIZON, 0, VH, *T['light']['far']),
               lin(0, HORIZON, 0, VH, *T['dark']['far']))
        sc.addt(fill_below(line(140, 1.8, 70, 0.3)), 'w1')
        sc.add(fill_below(line(ground_y - 6, 2.0, 160, 0.5)), lin(0, ground_y - 8, 0, VH, *T['light']['sand']),
               lin(0, ground_y - 8, 0, VH, *T['dark']['sand']))
        sc.addt(stroke(line(ground_y - 6, 2.0, 160, 0.5), 2.0), 'foam', 0.9, 0.7)
        top = line(ground_y, 3.0, 170, 0.5)
        sc.addg(fill_below(top), 'ground', ground_y - 4, VH)
        return top
    sc.addg(box(X0, -2, X1, HORIZON + 40), 'sky', 0, HORIZON)
    sun = Point(140, HORIZON + 2).buffer(22, quad_segs=24).intersection(box(X0, -2, X1, HORIZON))
    sc.addg(sun, 'sun', HORIZON - 22, HORIZON)
    sc.sun(sun)
    mtn, pk = alpine_peaks()
    sc.addp(mtn, 'back2')
    sc.addp(mtn.intersection(unary_union([Polygon([(x, y), (x + 52, HORIZON + 6), (x + 6, HORIZON + 6)])
                                          for x, y in pk[::2]])), 'ground2')
    sc.addp(snowcaps(pk, depth=16).intersection(mtn), 'snow', 0.97, 0.9)
    sc.addp(fill_below(line(HORIZON + 6, 6, 240, 2.2)), 'back1')
    for i, x in enumerate(range(40, 620, 30)):
        with sc.part('Scenery'):
            pine(sc, x, HORIZON + 12 + (i % 2) * 3, 0.26 + 0.04 * (i % 3), snow=True)
    top = line(ground_y, 3.0, 170, 0.5)
    sc.addg(fill_below(top), 'ground', ground_y - 4, VH)
    sc.addp(fill_below(line(ground_y + 24, 4, 240, 1.4)), 'ground2', 0.3, 0.4)
    return top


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


def piste(x0=X0, x1=X1, top=126.0, drop=72.0, centre=300.0, width=62.0, rising=False):
    """A piste profile: a smooth S from `top` down by `drop` around `centre` (falling to the right, or rising)."""
    pts = []
    for x in range(int(x0), int(x1) + 1, 4):
        u = (x - centre) / width
        f = 1 / (1 + math.exp(-u))
        if rising:
            f = 1 - f
        pts.append((x, top + drop * f))
    return pts


def slope_at(pts, x):
    from art import wave_y
    y = wave_y(pts, x)
    a = math.degrees(math.atan2(wave_y(pts, x + 3) - wave_y(pts, x - 3), 6))
    return y, a


def add_piste(sc, pts, pines=((150, 0.55), (196, 0.45))):
    """The piste surface over the ground: snow with a shaded edge, corduroy lines along it and pines on its crest."""
    from art import wave_y
    surf = fill_below(pts)
    for x, s in pines:
        with sc.part('Scenery'):
            pine(sc, x, wave_y(pts, x) + 2, s, snow=True)
    sc.addg(surf, 'ground', min(p[1] for p in pts), VH)
    sc.addp(stroke(pts, 1.6), 'ground2', 0.9, 0.9)
    lines = unary_union([stroke([(x, y + 7 + 6 * j) for x, y in pts], 0.8) for j in range(4)])
    # Clear of the scene's bottom row (art.check_bottom_row): the lines end at y 212.
    sc.addp(lines.intersection(surf).intersection(box(X0, -2, X1, 212)), 'ground2', 0.45, 0.5)


def powder(cx, cy, dirx=-1, n=9, spread=22, rise=12, size=1.0, seed=3):
    """Snow thrown from the edges of skis or a board."""
    import random
    r = random.Random(seed)
    parts = []
    for i in range(n):
        t = (i + 0.5) / n
        x = cx + dirx * t * spread + r.uniform(-1.5, 1.5)
        y = cy - math.sin(t * math.pi * 0.85) * rise + r.uniform(-1.5, 1.5)
        parts.append(Point(x, y).buffer((2.2 - 1.3 * t) * size, quad_segs=8))
    return unary_union(parts)


# ------------------------------------------------------------------ winter scenes
def alpine_ski(k):
    sc = FamScene('Alpine skiing: a skier carving down a groomed piste', k, 'winter')
    winter_env(sc)
    sc.foreground()
    pts = piste()
    add_piste(sc, pts)
    x = 300
    y, a = slope_at(pts, x)
    body, skis, poles = alpine_skier((x, y), a, h=42)
    sc.addp(powder(x - 18, y - 1, dirx=-1, spread=24, rise=10, seed=4), 'ground2', 0.95, 0.9)
    twist_props(sc, palm_x=215, palm_y=142, board_x=395, board_y=194, palm_s=0.6, board_s=0.8, slope=True)
    sc.gear(poles, 'ink', 0.9, 0.85)
    sc.fig(body)
    sc.gear(skis, 'accent')
    return sc


def snowboard(k):
    sc = FamScene('Snowboarding: a rider sideways on the board, riding down the piste', k, 'winter')
    winter_env(sc)
    sc.foreground()
    pts = piste()
    add_piste(sc, pts)
    x = 302
    y, a = slope_at(pts, x)
    body, deck, binds = snowboarder((x, y), a, h=42)
    sc.addp(powder(x - 20, y - 1, dirx=-1, spread=24, rise=12, seed=6), 'ground2', 0.95, 0.9)
    twist_props(sc, palm_x=215, palm_y=142, board_x=395, board_y=194, palm_s=0.6, board_s=0.8, slope=True)
    sc.fig(body)
    sc.gear(deck, 'accent3')
    sc.gear(binds, 'ink', 0.95, 0.9)
    return sc


def ski_touring(k):
    sc = FamScene('Ski touring: a tourer skinning up the slope, a zigzag skin track below', k, 'winter')
    winter_env(sc)
    sc.foreground()
    pts = piste(top=124, drop=76, centre=318, width=70, rising=True)
    add_piste(sc, pts, pines=((470, 0.55), (512, 0.45)))
    from art import wave_y
    # the skin track: zigzags up the slope to the tourer
    zz = [(196, 206), (250, 196), (222, 190), (290, wave_y(pts, 290) + 1.5)]
    sc.addp(unary_union([stroke(zz[i:i + 2], 1.6) for i in range(3)]), 'ground2', 0.9, 0.9)
    x = 300
    y, a = slope_at(pts, x)
    body, skis, poles = ski_tourer((x, y), a, h=42)
    twist_props(sc, palm_x=200, palm_y=204, board_x=405, board_y=152, palm_s=0.8, board_s=0.8, slope=True)
    sc.gear(poles, 'ink', 0.9, 0.85)
    sc.fig(body)
    sc.gear(skis, 'accent2')
    return sc


def xc_tracks(sc, y, classic=True):
    """Groomed cross-country trail: a pair of classic tracks, or the wide corduroy of a skating lane."""
    if classic:
        sc.addp(unary_union([stroke([(X0, yy), (X1, yy)], 1.1) for yy in (y + 0.6, y + 3.4, y + 9.6, y + 12.4)]),
                'ground2', 0.9, 0.9)
    else:
        sc.addp(unary_union([stroke([(X0, y + 1 + 3.2 * j), (X1, y + 1 + 3.2 * j)], 0.7) for j in range(7)]),
                'ground2', 0.55, 0.6)


def xc_ski(k):
    sc = FamScene('Cross-country skiing (classic): diagonal stride in the groomed tracks', k, 'winter')
    winter_env(sc)
    sc.foreground()
    y = 186
    xc_tracks(sc, y)
    body, skis, poles = xc_classic((300, y + 0.5), h=42)
    twist_props(sc)
    sc.gear(poles, 'ink', 0.9, 0.85)
    sc.fig(body)
    sc.gear(skis, 'accent')
    return sc


def xc_skate(k):
    sc = FamScene('Cross-country skiing (skate): V2 skating on the corduroy, both poles planted', k, 'winter')
    winter_env(sc)
    sc.foreground()
    y = 186
    xc_tracks(sc, y - 4, classic=False)
    body, skis, poles = xc_skater((300, y), h=42)
    twist_props(sc)
    sc.gear(poles, 'ink', 0.9, 0.85)
    sc.fig(body)
    sc.gear(skis, 'accent3')
    return sc


def snowshoe(k):
    sc = FamScene('Snowshoeing: a walker on snowshoes leaving a trail of prints in deep snow', k, 'winter')
    winter_env(sc)
    sc.foreground()
    y = 188
    prints = [affinity.scale(Point(220 + i * 15, y + (3 if i % 2 else -1)).buffer(3, quad_segs=10), 2.0, 0.55)
              for i in range(5)]
    sc.addp(unary_union(prints), 'ground2', 0.8, 0.85)
    body, shoes, poles = snowshoer((304, y), h=42)
    twist_props(sc)
    sc.gear(poles, 'ink', 0.9, 0.85)
    sc.fig(body)
    sc.gear(shoes, 'accent')
    return sc


def ice_skate(k):
    sc = FamScene('Ice skating: a skater stroking across a frozen lake', k, 'winter')
    winter_env(sc)
    sc.foreground()
    # the frozen lake: pale ice with a few scratch lines
    lake = affinity.scale(Point(300, 190).buffer(1, quad_segs=48), 250, 22)
    sc.addp(lake, 'w1', 0.35, 0.5)
    sc.addp(lake.buffer(-3), 'far' if False else 'ground2', 0.55, 0.6)
    sc.addp(unary_union([stroke([(200 + 30 * j, 186 + 4 * (j % 3)), (236 + 30 * j, 188 + 4 * (j % 3))], 0.7)
                         for j in range(6)]).intersection(lake), 'snow', 0.9, 0.8)
    body, skates = ice_skater((300, 190), h=42)
    twist_props(sc, palm_y=172, board_y=170)
    sc.fig(body)
    sc.gear(skates, 'ink', 0.95, 0.9)
    return sc


# ------------------------------------------------------------------ land environment (every setting)
def land_env(sc, ground_y=150):
    """The setting's sky, backdrop, ground and side props: a group of them, and a smaller one on the side of the sun."""
    settings.env(sc, ground_y)
    beside_both(sc, 196, 392, 164, 163)


PATH_Y = 184  # where the wheels touch the promenade


def path_env(sc):
    """The paved path of the skate, inline and scooter scenes: a promenade above the beach, a park path inland."""
    land_env(sc)
    if sc.setting in BY_THE_SEA:
        promenade(sc, 170, 193)
        return
    if sc.setting == 'winter':
        sc.addp(box(X0, 168, X1, 170.5), 'snow', 0.95, 0.85)
    sc.addp(box(X0, 170, X1, 193), 'paving')
    sc.addp(unary_union([box(X0, 170, X1, 171.2), box(X0, 191.8, X1, 193)]), 'kerb')
    joints = [Polygon([(x + (300 - x) * 0.18, 171), (x + (300 - x) * 0.18 + 0.7, 171), (x + 0.9, 192), (x, 192)])
              for x in range(X0 - 60, X1 + 60, 52)]
    sc.addp(unary_union(joints), 'stone', 0.45, 0.6)


# ------------------------------------------------------------------ board family (land)
def skate(k):
    sc = FamScene('Skateboarding: a skater rolling along the promenade, low with the arms out', k)
    path_env(sc)
    sc.foreground()
    body, deck, wheels = skateboarder(300, PATH_Y, 52)
    sc.shadow(ground_shadow(300, PATH_Y + 0.2, 17, 1.6))
    sc.gear(wheels, 'ink', 0.95, 0.9)
    sc.fig(body.shape)
    sc.gear(deck, 'accent')
    return sc


def inline(k):
    sc = FamScene('Inline skating: a skater pushing off along the promenade', k)
    path_env(sc)
    sc.foreground()
    body, boots, wheels = inline_skater(300, PATH_Y, 50)
    sc.shadow(ground_shadow(299, PATH_Y + 0.4, 21, 1.7))
    sc.fig(body)
    sc.gear(boots, 'accent3')
    sc.gear(wheels, 'ink', 0.95, 0.9)
    return sc


def scooter(k):
    sc = FamScene('Scooter: a rider kicking a scooter along the promenade', k)
    path_env(sc)
    sc.foreground()
    body, frame, wheels, lid = scooter_rider(300, PATH_Y, 49)
    sc.shadow(ground_shadow(302, PATH_Y + 0.2, 21, 1.6))
    sc.gear(frame, 'accent2')
    sc.fig(body.shape)
    sc.gear(wheels, 'ink', 0.95, 0.9)
    sc.gear(lid, 'accent2')
    return sc


BOARD = {'skate': skate, 'inline': inline, 'scooter': scooter}


# ------------------------------------------------------------------ racket family
M = 44 / 1.8  # units per metre for a 44-unit (1.8 m) player


def strung(hand, angle, length, head_l, head_w):
    """A strung racket (tennis, badminton, squash) from the grip at `hand`, pointing at `angle` (degrees, screen):
    a handle and throat, then an oval head ring with the string bed. Returns (frame, strings)."""
    a = math.radians(angle)
    ux, uy = math.cos(a), math.sin(a)
    shaft_end = (hand[0] + ux * (length - head_l), hand[1] + uy * (length - head_l))
    centre = (hand[0] + ux * (length - head_l / 2), hand[1] + uy * (length - head_l / 2))
    oval = affinity.rotate(affinity.scale(Point(0, 0).buffer(1, quad_segs=24), head_l / 2, head_w / 2), angle,
                           origin=(0, 0))
    oval = affinity.translate(oval, *centre)
    ring = oval.difference(oval.buffer(-0.55))
    shaft = stroke([(hand[0] - ux * 1.2, hand[1] - uy * 1.2), shaft_end], 0.9)
    return unary_union([ring, shaft]), oval.buffer(-0.5)


def paddle(hand, angle, length, head_l, head_w, holes=False):
    """A solid paddle (padel, pickleball, table tennis): a short handle and a solid face; padel faces have holes."""
    a = math.radians(angle)
    ux, uy = math.cos(a), math.sin(a)
    centre = (hand[0] + ux * (length - head_l / 2), hand[1] + uy * (length - head_l / 2))
    face = affinity.rotate(affinity.scale(Point(0, 0).buffer(1, quad_segs=24), head_l / 2, head_w / 2), angle,
                           origin=(0, 0))
    face = affinity.translate(face, *centre)
    handle = stroke([(hand[0] - ux * 1.0, hand[1] - uy * 1.0), (hand[0] + ux * (length - head_l), hand[1] + uy *
                                                                 (length - head_l))], 1.1)
    g = unary_union([face, handle])
    if holes:
        g = g.difference(unary_union([Point(centre[0] + dx, centre[1] + dy).buffer(0.35)
                                      for dx in (-1.4, 0, 1.4) for dy in (-1.4, 0, 1.4)]))
    return g


def ball(sc, x, y, r, key='accent2'):
    b = Point(x, y).buffer(r, quad_segs=12)
    sc.gear(b, key)
    return b


COURT_TOP, COURT_BOTTOM = 166, 198  # far and near sideline rows of the outdoor courts
NET_X = 318  # the near net post
DEPTH = (16, -32)  # screen offset from the near sideline to the far one (a slightly oblique view)


def hall_env(sc):
    """An indoor sports hall, the same in every setting: a pale wall with high windows and a wooden floor."""
    wall = {'light': ('#E7EDF1', '#D3DDE4'), 'dark': ('#1D2731', '#16202A')}
    sc.add(box(X0, -2, X1, 152), lin(0, 0, 0, 152, (0, wall['light'][0], 1), (1, wall['light'][1], 1)),
           lin(0, 0, 0, 152, (0, wall['dark'][0], 1), (1, wall['dark'][1], 1)))
    panes = unary_union([box(x, 30, x + 46, 84) for x in range(-60, 680, 78)])
    with sc.part('Window'):
        sc.add(panes, lin(0, 30, 0, 84, (0, PAL['light']['sky'][1][1], 1), (1, PAL['light']['sky'][2][1], 1)),
               lin(0, 30, 0, 84, (0, PAL['dark']['sky'][1][1], 1), (1, PAL['dark']['sky'][2][1], 1)))
        sc.add(unary_union([box(x + 22, 30, x + 24, 84) for x in range(-60, 680, 78)]), solid('#FFFFFF', 0.7),
               solid('#3A4A58', 0.8))
    sc.add(box(X0, 140, X1, 152), solid('#C3CED7'), solid('#26323D'))
    sc.add(box(X0, 152, X1, VH + 2), lin(0, 152, 0, VH, (0, '#E2BE8C', 1), (1, '#C99B62', 1)),
           lin(0, 152, 0, VH, (0, '#5A4636', 1), (1, '#45362A', 1)))
    sc.add(unary_union([stroke([(X0, y), (X1, y)], 0.6) for y in (160, 171, 184, 199)]), solid('#B38653', 0.5),
           solid('#2F251D', 0.6))


def court_env(sc):
    """Outdoor courts in the setting's environment; in winter the game moves into the hall."""
    if sc.app_setting == 'winter':
        hall_env(sc)
    else:
        land_env(sc)


def court(sc, colour, line='#FFFFFF', surround=None, x0=150, x1=470, extra=()):
    """The court surface between the sidelines, seen slightly obliquely, with its lines."""
    dx, dy = DEPTH
    poly = Polygon([(x0, COURT_BOTTOM), (x1, COURT_BOTTOM), (x1 + dx, COURT_TOP), (x0 + dx, COURT_TOP)])
    if surround:
        sc.add(poly.buffer(10, join_style=2), solid(surround[0]), solid(surround[1]))
    sc.add(poly, solid(colour[0]), solid(colour[1]))
    lines = [stroke([(x0, COURT_BOTTOM), (x1, COURT_BOTTOM)], 1.0), stroke([(x0 + dx, COURT_TOP), (x1 + dx, COURT_TOP)], 0.8),
             stroke([(x0, COURT_BOTTOM), (x0 + dx, COURT_TOP)], 0.9), stroke([(x1, COURT_BOTTOM), (x1 + dx, COURT_TOP)], 0.9)]
    for x in extra:
        lines.append(stroke([(x, COURT_BOTTOM), (x + dx, COURT_TOP)], 0.8))
    sc.add(unary_union(lines), solid(line, 0.95), solid(line, 0.75))


def net(sc, height_m, post_m=None, mesh=True):
    """The net across the court: posts at both sidelines and the mesh between, `height_m` high in the middle."""
    dx, dy = DEPTH
    hc = height_m * M
    hp = (post_m or height_m) * M
    near, far = (NET_X, COURT_BOTTOM), (NET_X + dx, COURT_TOP)
    top = [(near[0], near[1] - hp), ((near[0] + far[0]) / 2, (near[1] + far[1]) / 2 - hc), (far[0], far[1] - hp)]
    body = Polygon([near, top[0], top[1], top[2], far])
    sc.addp(body, 'ink', 0.25, 0.35)
    if mesh:
        sc.addp(unary_union([stroke([(near[0] + dx * t, near[1] + dy * t), (near[0] + dx * t, near[1] + dy * t - hc * 1.1)],
                                    0.35) for t in [i / 10 for i in range(11)]]).intersection(body), 'ink', 0.3, 0.3)
    tape = stroke(top, 1.1)
    posts = unary_union([stroke([near, top[0]], 1.4), stroke([far, top[2]], 1.2)])
    sc.addp(tape, 'deck', 0.95, 0.9)
    sc.addp(posts, 'ink', 0.9, 0.85)
    sc.mark(posts, tape, group='net')


def tennis(k):
    sc = FamScene('Tennis: a serve at the baseline of a hard court, the net in front', k)
    court_env(sc)
    sc.foreground()
    court(sc, ('#3E78B2', '#1F3F63'), surround=('#5E9C6E', '#2A4A36'), x0=120, x1=520, extra=(218, 418))
    net(sc, 0.914, 1.07)
    h = 44
    x, gy = 238, 190
    # trophy-to-contact: the racket arm straight up and a little forward, the toss arm coming down
    hip = (x + 1.0, gy - 0.5 * h)
    neck = (x + 5.5, gy - 0.81 * h)
    hand = (x + 10.0, gy - 1.13 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 4, gy - 1.5), (x - 4.5, gy - 3.5)),
                 hands=(hand, (x + 7, gy - 0.6 * h)), h=h, knee_bend=(-1, -1), elbow_bend=(1, 1), head_tilt=-14)
    frame, strings = strung(hand, -64, 0.69 * M, 0.31 * M, 0.25 * M)
    sc.add(strings, solid('#FFFFFF', 0.35), solid('#FFFFFF', 0.2))
    sc.gear(frame, 'accent3')
    sc.fig(body)
    ball(sc, hand[0] + 9.5, hand[1] - 15.5, 1.5, 'accent2')
    return sc


def padel(k):
    sc = FamScene('Padel: a forehand in front of the glass back wall, the net in the middle', k)
    court_env(sc)
    sc.foreground()
    dx, dy = DEPTH
    x0, x1 = 150, 490
    # glass back wall (3 m) with the mesh above it (to 4 m) behind the player, on the far half of the court end
    glass = Polygon([(x0, COURT_BOTTOM), (x0 + dx, COURT_TOP), (x0 + dx, COURT_TOP - 3 * M), (x0, COURT_BOTTOM - 3 * M)])
    mesh_ = Polygon([(x0, COURT_BOTTOM - 3 * M), (x0 + dx, COURT_TOP - 3 * M), (x0 + dx, COURT_TOP - 4 * M),
                     (x0, COURT_BOTTOM - 4 * M)])
    court(sc, ('#2F6DB5', '#1A3C66'), surround=('#7A8A96', '#2C3640'), x0=x0, x1=x1, extra=(236, 400))
    with sc.part('Landmark'):
        sc.add(glass, solid('#DDF2F7', 0.45), solid('#9FD6E6', 0.18))
        sc.addp(unary_union([stroke([(x0, COURT_BOTTOM), (x0, COURT_BOTTOM - 4 * M)], 1.4),
                             stroke([(x0 + dx, COURT_TOP), (x0 + dx, COURT_TOP - 4 * M)], 1.0)]), 'ink', 0.85, 0.8)
        sc.addp(unary_union([stroke([(x0 + dx * t, COURT_BOTTOM + dy * t), (x0 + dx * t, COURT_BOTTOM + dy * t - 4 * M)],
                                    0.3) for t in (0.25, 0.5, 0.75)] +
                            [stroke([(x0, COURT_BOTTOM - y), (x0 + dx, COURT_TOP - y)], 0.3) for y in (78, 84, 90)]
                            ).intersection(mesh_), 'ink', 0.5, 0.5)
    net(sc, 0.88, 0.92)
    h = 44
    x, gy = 262, 190
    hip = (x - 1, gy - 0.47 * h)
    neck = (x + 4.0, gy - 0.79 * h)
    hand = (x + 12, gy - 0.46 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 6, gy - 1.5), (x - 7, gy - 2.0)), hands=(hand, (x - 7, gy - 0.6 * h)),
                 h=h, knee_bend=(-1, -1), elbow_bend=(1, -1), head_tilt=10)
    sc.gear(paddle(hand, -8, 0.455 * M, 0.3 * M, 0.26 * M, holes=True), 'accent3')
    sc.fig(body)
    ball(sc, hand[0] + 14.5, hand[1] - 1.5, 1.5, 'accent2')
    return sc


def pickleball(k):
    sc = FamScene('Pickleball: a dink at the kitchen line, the ball arcing over the low net', k)
    court_env(sc)
    sc.foreground()
    kitchen = 2.13 * M
    court(sc, ('#2E7AA8', '#1B4561'), surround=('#5FA67A', '#2A4F3A'), x0=150, x1=490,
          extra=(NET_X - kitchen, NET_X + kitchen))
    net(sc, 0.86, 0.91)
    h = 44
    x, gy = NET_X - kitchen - 10, 190
    hip = (x, gy - 0.45 * h)
    neck = (x + 6.0, gy - 0.75 * h)
    hand = (x + 12, gy - 0.38 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 6, gy - 1.5), (x - 6, gy - 2.0)), hands=(hand, (x - 5, gy - 0.6 * h)),
                 h=h, knee_bend=(-1, -1), elbow_bend=(1, -1), head_tilt=16)
    sc.gear(paddle(hand, 18, 0.40 * M, 0.26 * M, 0.2 * M), 'accent')
    sc.fig(body)
    bx, by = NET_X - 4, gy - 1.25 * M
    b = ball(sc, bx, by, 1.8, 'accent2')
    sc.add(unary_union([Point(bx + ddx, by + ddy).buffer(0.38) for ddx, ddy in ((-0.7, -0.4), (0.6, 0.3), (0, 0.9))]),
           solid('#FFFFFF', 0.8), solid('#FFFFFF', 0.6))
    sc.addp(stroke([(hand[0] + 9, hand[1] + 1), (bx - 8, by + 1.5), (bx - 2.5, by + 0.4)], 0.6), 'deck', 0.6, 0.4)
    del b
    return sc


def badminton(k):
    sc = FamScene('Badminton: a jump smash under the hall lights, the shuttle above the high net', k)
    hall_env(sc)
    sc.foreground()
    court(sc, ('#3F8F6E', '#24503E'), x0=150, x1=490, extra=(NET_X - 1.98 * M, NET_X + 1.98 * M))
    net(sc, 1.524, 1.55)
    h = 44
    x, gy = 262, 184  # airborne: feet off the floor
    hip = (x, gy - 0.5 * h)
    neck = (x + 1.5, gy - 0.82 * h)
    hand = (x + 4.0, gy - 1.13 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 6, gy - 3), (x - 6, gy + 1)), hands=(hand, (x + 11, gy - 0.78 * h)),
                 h=h, knee_bend=(-1, 1), elbow_bend=(1, 1), head_tilt=-10)
    frame, strings = strung(hand, -58, 0.665 * M, 0.23 * M, 0.2 * M)
    sc.add(strings, solid('#FFFFFF', 0.35), solid('#FFFFFF', 0.2))
    sc.gear(frame, 'accent3')
    sc.fig(body)
    sc.addp(affinity.scale(Point(x, 194).buffer(9, quad_segs=12), 1, 0.2), 'ink', 0.18, 0.3)
    # the shuttle comes in cork first, dropping towards the player: the cork leads (down-left), the skirt trails
    cx, cy = hand[0] + 9, hand[1] - 7
    cork = Point(cx, cy).buffer(1.0, quad_segs=10)
    skirt = affinity.rotate(Polygon([(cx + 0.6, cy - 0.9), (cx + 4.2, cy - 2.2), (cx + 4.6, cy + 1.8),
                                     (cx + 0.6, cy + 0.9)]), -30, origin=(cx, cy))
    sc.gear(skirt, 'deck', 0.95, 0.9)
    sc.gear(cork, 'accent')
    return sc


def table_tennis(k):
    sc = FamScene('Table tennis: a forehand at the end of the table', k)
    hall_env(sc)
    sc.foreground()
    h = 44
    gy = 196
    top = gy - 0.76 * M
    tl = 2.74 * M
    tx0 = 286
    dx, dy = 12, -10
    table = Polygon([(tx0, top), (tx0 + tl, top), (tx0 + tl + dx, top + dy), (tx0 + dx, top + dy)])
    sc.add(table, solid('#1F6E8C'), solid('#174E66'))
    sc.add(box(tx0, top, tx0 + tl, top + 1.6), solid('#16526A'), solid('#0F3A4A'))
    sc.addp(unary_union([stroke([(tx0, top), (tx0 + tl, top)], 0.6), stroke([(tx0 + 0.5 * dx, top + 0.5 * dy),
                                                                           (tx0 + tl + 0.5 * dx, top + 0.5 * dy)], 0.4)]),
            'deck', 0.9, 0.8)
    legs = unary_union([box(x, top + 1.6, x + 1.6, gy) for x in (tx0 + 6, tx0 + tl - 8)])
    sc.addp(legs, 'ink', 0.85, 0.8)
    nx = tx0 + tl / 2
    netg = Polygon([(nx, top), (nx + dx, top + dy), (nx + dx, top + dy - 0.1525 * M), (nx, top - 0.1525 * M)])
    sc.addp(netg, 'ink', 0.5, 0.5)
    sc.addp(stroke([(nx, top - 0.1525 * M), (nx + dx, top + dy - 0.1525 * M)], 0.7), 'deck', 0.95, 0.9)
    sc.mark(table, legs, group='table')
    x = tx0 - 16
    hip = (x, gy - 0.48 * h)
    neck = (x + 6.0, gy - 0.78 * h)
    hand = (x + 12.5, gy - 0.62 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 6, gy - 1.5), (x - 6, gy - 2.0)), hands=(hand, (x + 1, gy - 0.6 * h)),
                 h=h, knee_bend=(-1, -1), elbow_bend=(1, -1), head_tilt=14)
    sc.gear(paddle(hand, -40, 0.26 * M, 0.16 * M, 0.15 * M), 'accent3')
    sc.fig(body)
    ball(sc, hand[0] + 10, hand[1] - 5, 1.0, 'deck')
    return sc


def squash(k):
    sc = FamScene('Squash: a forehand drive towards the front wall', k)
    hall_env(sc)
    sc.foreground()
    gy = 196
    wx = 360
    # the front wall: tin (0.48 m) and its board, service line (1.78 m), out line (4.57 m)
    # it ends a little above the out line, inside the scene, so that no strip of it runs up behind the panel
    top = 4.57 * M + 5
    wall = Polygon([(wx, gy), (wx + 14, gy - 26), (wx + 14, gy - 26 - top), (wx, gy - top)])
    sc.add(wall, solid('#F4F6F7'), solid('#2B3742'))
    sc.add(Polygon([(wx, gy), (wx + 14, gy - 26), (wx + 14, gy - 26 - 0.48 * M), (wx, gy - 0.48 * M)]),
           solid('#E25B45'), solid('#B4473A'))
    sc.add(unary_union([stroke([(wx, gy - 1.78 * M), (wx + 14, gy - 26 - 1.78 * M)], 0.9),
                        stroke([(wx, gy - 4.57 * M), (wx + 14, gy - 26 - 4.57 * M)], 0.9)]), solid('#E25B45'),
           solid('#B4473A'))
    sc.mark(box(wx, gy - 1.9 * M, wx + 14, gy), group='wall')
    h = 44
    x = 282
    hip = (x, gy - 0.42 * h)
    neck = (x + 8.0, gy - 0.7 * h)
    hand = (x + 16, gy - 0.34 * h)
    body = rider(hip=hip, neck=neck, feet=((x + 15, gy - 1.5), (x - 9, gy - 2.0)), hands=(hand, (x - 6, gy - 0.66 * h)),
                 h=h, knee_bend=(-1, -1), elbow_bend=(1, -1), head_tilt=16)
    frame, strings = strung(hand, 8, 0.686 * M, 0.25 * M, 0.21 * M)
    sc.add(strings, solid('#FFFFFF', 0.35), solid('#FFFFFF', 0.2))
    sc.gear(frame, 'accent')
    sc.fig(body)
    ball(sc, wx - 8, gy - 0.9 * M, 1.2, 'ink')
    return sc


RACKET = {'tennis': tennis, 'padel': padel, 'pickleball': pickleball, 'badminton': badminton,
          'table_tennis': table_tennis, 'squash': squash}


# ------------------------------------------------------------------ running and cycling
def track(k):
    sc = FamScene('Track running: a runner in lane on the tartan of a stadium track', k)
    land_env(sc)
    sc.foreground()
    # infield grass and the track in its warm tartan with white lane lines
    sc.add(box(X0, 156, X1, 168), solid('#6DB27A'), solid('#2C5238'))
    tartan = box(X0, 166, X1, VH + 2)
    sc.add(tartan, lin(0, 166, 0, VH, (0, '#D8673F', 1), (1, '#B9502F', 1)),
           lin(0, 166, 0, VH, (0, '#7A3A27', 1), (1, '#5E2C1F', 1)))
    sc.add(unary_union([stroke([(X0, y), (X1, y)], 0.7 + 0.12 * i) for i, y in enumerate((167, 175, 185, 197, 211))]),
           solid('#FFFFFF', 0.9), solid('#FFFFFF', 0.6))
    f = runner(300, 192.5, 46)
    add_person(sc, f, tartan, f.body.shoes[1:])
    add_shoes(sc, f, 'accent2')
    return sc


def treadmill_run(k):
    sc = FamScene('Treadmill: a runner mid-stride on the belt, facing the console', k)
    hall_env(sc)
    sc.foreground()
    gy = 196
    frame, belt = treadmill(309, gy, M)
    sc.gear(frame, 'ink', 0.85, 0.8)
    sc.gear(belt, 'rail', 0.95, 1.0)
    f = runner(300, gy - 0.2 * M, 44)
    post = frame.intersection(box(0, 0, 600, gy - 0.3 * M)).bounds[0]
    knee = f.body.shoes[0].bounds[2]
    assert post > max(f.body.hands[0][0], knee) + 0.1 * M, 'the runner hits the console'
    sc.fig(f.body.shape)
    add_shoes(sc, f)
    return sc


MTB_ANGLE = 9
MTB_LOW = 204.5  # the lowest centre line of the singletrack: its edges stay above the scene's bottom row


def mtb_y(x):
    """The singletrack's centre line at x: falling to the right at MTB_ANGLE, eased off smoothly at both ends, so that it
    never passes MTB_LOW and never climbs over the horizon."""
    y = 178 + (x - 300) * math.tan(math.radians(MTB_ANGLE))
    low, high = MTB_LOW - 6, 162
    if y > low:
        return MTB_LOW - 6 * math.exp(-(y - low) / 6)
    return y if y >= high else high - 6 * (1 - math.exp((y - high) / 6))


def mtb_ride(k):
    sc = FamScene('Mountain biking: a rider in the attack position on a rocky singletrack', k)
    settings.env(sc, 146)
    props.beside(sc, 190 if sc.sun_x >= 300 else 372, 158)
    sc.foreground()
    # The hillside that the singletrack crosses, then the track itself: a dirt ribbon that falls gently to the right.
    trail = [(x, mtb_y(x)) for x in range(X0, X1 + 1, 6)]
    slope = 'verge' if k in BY_THE_SEA else 'ground2'
    sc.addp(fill_below([(x, y - 9 - 1.2 * math.sin(x / 13)) for x, y in trail]), slope)
    sc.addp(stroke(trail, 13), 'path')
    sc.addp(stroke([(x, y + 5.6) for x, y in trail], 1.8), 'stone2', 0.5, 0.6)
    props.stones(sc, [(x, mtb_y(x) + dy, r) for x, dy, r in ((188, -6, 4.0), (197, -5, 2.4), (214, 6, 2.6), (356, 7, 4.4), (366, 8, 2.6),
                                                            (398, -6, 3.0), (150, 6, 3.4), (440, 6, 3.4))])
    rx = 262
    gy = mtb_y(rx) + 1.5
    b = turned(mtb(rx, gy, 13.6), MTB_ANGLE, (rx, gy))
    sc.shadow(turned({'shadow': bike_shadow(rx, gy, 13.6, wheel=0.74, base=1.2)}, MTB_ANGLE, (rx, gy))['shadow'])
    add_bike(sc, b, 'accent3')
    return sc


def gravel(k):
    sc = FamScene('Gravel riding: a gravel bike on a dirt road', k)
    land_env(sc)
    sc.foreground()
    road = box(X0, 170, X1, 189)
    sc.addp(road, 'path')
    r = random.Random(5)
    # Two pale wheel tracks, and loose stones between and beside them, never on a tyre.
    sc.addp(unary_union([fill_below(line(y, 0.5, 120, y)).difference(fill_below(line(y + 3.4, 0.5, 90, y))) for y in (173, 181.4)]),
            'kerb', 0.22, 0.1)
    loose = [Point(r.uniform(*settings.SEEN), r.uniform(171, 188)).buffer(r.uniform(0.5, 1.1), quad_segs=1) for _ in range(130)]
    sc.addp(unary_union([p for p in loose if not (258 < p.centroid.x < 340 and p.centroid.y < 184)]), 'stone2', 0.75, 0.8)
    if k not in ('winter', 'desert'):
        blades = [Polygon([(x + d, 190.5), (x + d * 1.8, 190.5 - up), (x + d + 1.6, 190.5)])
                  for x, up in ((x + r.uniform(-9, 9), r.uniform(3, 6)) for x in range(*settings.SEEN, 26)) for d in (-2.0, 0.0, 2.0)]
        sc.addp(unary_union(blades), 'verge' if k in BY_THE_SEA else 'ground2')
    sc.shadow(bike_shadow(276, 183, 15.4))
    add_bike(sc, gravel_bike(276, 183, 15.4), 'accent2')
    return sc


def indoor_bike(k):
    sc = FamScene('Indoor cycling: a road bike on a smart trainer in the hall', k)
    hall_env(sc)
    sc.foreground()
    sc.shadow(bike_shadow(270, 196, 15))
    add_bike(sc, trainer_bike(270, 196, 15))
    return sc


RUN_BIKE = {'track': track, 'treadmill': treadmill_run, 'mtb': mtb_ride, 'gravel': gravel,
            'indoor_bike': indoor_bike}

WINTER = {'alpine_ski': alpine_ski, 'snowboard': snowboard, 'ski_touring': ski_touring, 'xc_ski': xc_ski,
          'xc_skate': xc_skate, 'snowshoe': snowshoe, 'ice_skate': ice_skate}

# Every family scene: key -> (Kotlin motif name, family, scene function).
FAMILY = {}
for _k, _f in WINTER.items():
    FAMILY[_k] = ('winter', _f)
for _k, _f in BOARD.items():
    FAMILY[_k] = ('board', _f)
for _k, _f in RACKET.items():
    FAMILY[_k] = ('racket', _f)
for _k, _f in RUN_BIKE.items():
    FAMILY[_k] = ('run_bike', _f)

MOTIF = {'alpine_ski': 'AlpineSki', 'snowboard': 'Snowboard', 'ski_touring': 'SkiTouring', 'xc_ski': 'XcClassic',
         'xc_skate': 'XcSkate', 'snowshoe': 'Snowshoe', 'ice_skate': 'IceSkate', 'skate': 'Skateboard',
         'inline': 'InlineSkate', 'scooter': 'Scooter', 'tennis': 'Tennis', 'padel': 'Padel',
         'pickleball': 'Pickleball', 'badminton': 'Badminton', 'table_tennis': 'TableTennis', 'squash': 'Squash',
         'track': 'Track', 'treadmill': 'Treadmill', 'mtb': 'Mtb', 'gravel': 'Gravel', 'indoor_bike': 'IndoorBike'}
