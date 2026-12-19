# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Local scenes (docs/ux-art.md §7): the land-sport scenes in each scene setting, and the water palettes.

The tropical scenes of scenes.py stay the default. For the other settings the land sports (run, trail, walk, hike,
cycling, strength, cardio) keep their foreground (road, path, footprints, summit flag, bike, kettlebell, heartbeat)
and swap the environment: sky, backdrop, ground and the side props (palms become pines, deciduous trees, dune grass
or rocks). Water sports keep their geometry; the app recolours them with a palette map (WATER) instead.

Settings: coast (temperate coast: dune grass, cool sea, a lighthouse), countryside (green hills and trees, no sea),
winter (snow, snowy pines, pale sky), mountains (rocky peaks with snow caps above an alpine meadow), desert (dunes
and mesas, no sea, no palms).
"""
import math
import random

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import HORIZON, PAL, VH, X0, X1, Scene, crest_foam, lin, solid, stroke, wave_pts
from figures import bike_shadow, hiker, road_bike, runner, runner_shadow, walker

SETTINGS = ['coast', 'countryside', 'winter', 'mountains', 'desert']

# Coarser geometry than the tropical scenes: these are 35 scenes, so every path is simplified harder.
SIMPLIFY = 0.3


def g3(top, mid, bottom, at=0.62):
    return [(0, top, 1), (at, mid, 1), (1, bottom, 1)]


def g2(top, bottom):
    return [(0, top, 1), (1, bottom, 1)]


# Per-setting paints on top of PAL (the subject paints - ink, deck, accents, road dashes - stay the same).
# Keys: sky (3 stops), sun (2), far/w1..w4 (sea), ground (2 stops), ground2 (shade), back1/back2 (far scenery),
# prop/prop2 (foliage), trunk, path, print (footprints), road.
SET = {
    'coast': {
        'light': dict(sky=g3('#F3F7F8', '#DCEAF0', '#F7D9C4'), sun=g2('#FFD27A', '#FF9F66'), sun_glint='#F6B27A',
                      far=g2('#A6D3D9', '#6FAAB9'), w1='#4E95AA', w2='#3B8099', w3='#2D6B86', w4='#1F5573',
                      ground=g2('#EEE0C4', '#D9C39C'), ground2='#CDB48A', back1='#8FB089', back2='#6F9A73',
                      prop='#6E9A5A', prop2='#4E7F4A', trunk='#8A6A48', path='#C9AC7E', print='#C7A97A',
                      road='#7C8E9C', tower='#FFFFFF', tower2='#D9534F'),
        'dark': dict(sky=g3('#08131E', '#16293C', '#383B55'), sun=g2('#F0A060', '#C85A5A'), sun_glint='#D98A5A',
                     far=g2('#1D4C60', '#143D50'), w1='#164A5F', w2='#113D51', w3='#0C3143', w4='#082535',
                     ground=g2('#4C4640', '#35312E'), ground2='#2C2926', back1='#2E4A3A', back2='#223B2E',
                     prop='#2F4D34', prop2='#233D29', trunk='#5A4632', path='#6B5A45', print='#6E5D48',
                     road='#1B2731', tower='#D8E2E8', tower2='#B0484A'),
    },
    'countryside': {
        'light': dict(sky=g3('#F3F8FA', '#DDEEF3', '#FBE2C8'), sun=g2('#FFD27A', '#FF9F66'),
                      ground=g2('#9FCC84', '#74B062'), ground2='#5E9B52', back1='#BCD9B0', back2='#93C287',
                      prop='#4F9A55', prop2='#3B7F45', trunk='#7A5A3C', path='#C9A070', print='#5E8E4E',
                      road='#7C8E9C'),
        'dark': dict(sky=g3('#08131E', '#16293C', '#383B55'), sun=g2('#F0A060', '#C85A5A'),
                     ground=g2('#28473A', '#1D382D'), ground2='#173026', back1='#2B4560', back2='#25403A',
                     prop='#1F4A35', prop2='#173B2A', trunk='#4E3A28', path='#7A6046', print='#183225',
                     road='#1B2731'),
    },
    'winter': {
        'light': dict(sky=g3('#EEF3F9', '#D8E4F0', '#F2D4D6'), sun=g2('#FFE0A6', '#FFB48C'), sun_glint='#F4BFA0',
                      far=g2('#B7CFDF', '#8AAEC6'), w1='#6C97B2', w2='#5A86A2', w3='#48728F', w4='#355E7A',
                      ground=g2('#FFFFFF', '#E1EAF4'), ground2='#C9D7E6', back1='#E3ECF5', back2='#C3D3E4',
                      prop='#2E5E5A', prop2='#22504C', trunk='#6B5440', path='#C6D4E3', print='#A9BED4',
                      road='#8A9AAA', snow='#FFFFFF'),
        'dark': dict(sky=g3('#07101C', '#132540', '#2C3252'), sun=g2('#E8B080', '#B4646E'), sun_glint='#B88A80',
                     far=g2('#2A4A63', '#1F3D55'), w1='#1E3C55', w2='#183349', w3='#132A3E', w4='#0E2132',
                     ground=g2('#B4C4D6', '#8FA3BA'), ground2='#7A8FA8', back1='#6F86A2', back2='#58708E',
                     prop='#12302F', prop2='#0C2524', trunk='#3E3024', path='#7F93AC', print='#6E829C',
                     road='#1B2731', snow='#C8D6E6'),
    },
    'mountains': {
        'light': dict(sky=g3('#EEF6FB', '#D3E8F4', '#F8DCC0'), sun=g2('#FFD27A', '#FF9F66'),
                      ground=g2('#A7CF86', '#6FAE5E'), ground2='#5C9A52', back1='#8C9DB2', back2='#6A7E96',
                      prop='#2F6650', prop2='#245744', trunk='#6B5440', path='#C9A070', print='#5E8E4E',
                      road='#7C8E9C', snow='#FFFFFF'),
        'dark': dict(sky=g3('#07111D', '#132A42', '#353A55'), sun=g2('#F0A060', '#C85A5A'),
                     ground=g2('#26463A', '#1C382E'), ground2='#173026', back1='#2C3F57', back2='#213249',
                     prop='#143528', prop2='#0F2C21', trunk='#3E3024', path='#7A6046', print='#183225',
                     road='#1B2731', snow='#BFD0E2'),
    },
    'desert': {
        'light': dict(sky=g3('#FFF4E2', '#FFDDB2', '#FFBE8E'), sun=g2('#FFC24B', '#FF7A3D'),
                      ground=g2('#F4C98A', '#E3A963'), ground2='#D69552', back1='#EBB57A', back2='#C97A4C',
                      prop='#B56C45', prop2='#97553A', trunk='#8A6A48', path='#C98A4E', print='#CF9358',
                      road='#8F7B70'),
        'dark': dict(sky=g3('#06121F', '#0B2A44', '#3A3352'), sun=g2('#FF9A4A', '#E8505B'),
                     ground=g2('#5E4537', '#47342C'), ground2='#3B2B25', back1='#4E3A33', back2='#3E2A28',
                     prop='#4A2F2A', prop2='#3A2522', trunk='#4E3A28', path='#3A2A24', print='#3C2C25',
                     road='#1B2731'),
    },
}


# The tropical default as a setting, for the scene families (families.py) that build every setting, the tropical one
# included, from the same environment: the tropical palette of art.py with sand, green hills and palms.
SET['tropical'] = {
    'light': dict(ground=PAL['light']['sand'], ground2=PAL['light']['sand2'], back1=PAL['light']['hill1'],
                  back2=PAL['light']['hill2'], prop=PAL['light']['palm'], prop2=PAL['light']['palm'],
                  print=PAL['light']['sand2']),
    'dark': dict(ground=PAL['dark']['sand'], ground2=PAL['dark']['sand2'], back1=PAL['dark']['hill1'],
                 back2=PAL['dark']['hill2'], prop=PAL['dark']['palm'], prop2=PAL['dark']['palm'],
                 print=PAL['dark']['sand2']),
}


def pal(setting, theme):
    p = dict(PAL[theme])
    p.update(SET[setting][theme])
    return p


class LocalScene(Scene):
    """A scene whose palette keys resolve in its setting's palette."""

    def __init__(self, name, setting):
        super().__init__(name)
        self.setting = setting
        self.P = {t: pal(setting, t) for t in ('light', 'dark')}

    def add(self, g, light, dark=None):
        if g is None or g.is_empty:
            return
        g = g.simplify(SIMPLIFY, preserve_topology=True).buffer(0)
        super().add(g, light, dark)

    def addp(self, g, key, a=1.0, a_dark=None):
        self.add(g, solid(self.P['light'][key], a), solid(self.P['dark'][key], a if a_dark is None else a_dark))

    def addg(self, g, key, y0, y1):
        """A vertical gradient from the palette's stop list."""
        self.add(g, lin(0, y0, 0, y1, *self.P['light'][key]), lin(0, y0, 0, y1, *self.P['dark'][key]))


def line(y, amp, lam, ph=0.0, step=8.0):
    return wave_pts(y, amp, lam, ph, step=step)


def fill_below(pts):
    return Polygon(pts + [(X1, VH + 2), (X0, VH + 2)])


# ------------------------------------------------------------------ props (instead of palms)
def pine(sc, x, y, s=1.0, snow=False):
    """A spruce: trunk and three stacked tiers; with snow, a white cap on each tier."""
    sc.addp(box(x - 1.6 * s, y - 8 * s, x + 1.6 * s, y), 'trunk')
    tiers = []
    for i, (w, top, bot) in enumerate(((18, 40, 8), (14, 52, 22), (10, 62, 36))):
        tiers.append(Polygon([(x - w * s, y - bot * s), (x, y - top * s - 6 * s), (x + w * s, y - bot * s)]))
    body = unary_union(tiers)
    sc.addp(body, 'prop')
    sc.addp(body.intersection(box(x, y - 80 * s, x + 30 * s, y)), 'prop2')
    if snow:
        caps = []
        for w, top, bot in ((18, 40, 8), (14, 52, 22), (10, 62, 36)):
            apex = (x, y - top * s - 6 * s)
            tri = Polygon([(x - w * s, y - bot * s), apex, (x + w * s, y - bot * s)])
            band = Polygon([(x - w * s * 0.9, y - bot * s - 1 * s), (x - w * s * 0.45, y - bot * s - 4.5 * s),
                            (x, y - bot * s - 2 * s), (x + w * s * 0.5, y - bot * s - 5 * s),
                            (x + w * s * 0.9, y - bot * s - 1 * s), (x + w * s, y - bot * s + 0.5),
                            (x - w * s, y - bot * s + 0.5)])
            caps.append(band.intersection(tri))
            caps.append(tri.intersection(Point(apex).buffer(7 * s)))
        sc.addp(unary_union(caps), 'snow', 0.95, 0.9)


def tree(sc, x, y, s=1.0):
    """A deciduous tree: trunk and a round crown of three blobs, lit from the left."""
    sc.addp(stroke([(x, y), (x + 1 * s, y - 26 * s)], 4 * s), 'trunk')
    crown = unary_union([Point(x - 9 * s, y - 30 * s).buffer(12 * s), Point(x + 9 * s, y - 31 * s).buffer(12 * s),
                         Point(x, y - 44 * s).buffer(14 * s)])
    sc.addp(crown, 'prop')
    sc.addp(crown.intersection(box(x + 2 * s, y - 80 * s, x + 40 * s, y)), 'prop2')


def grass(sc, x, y, s=1.0, seed=0):
    """Marram grass on a dune: a fan of thin blades."""
    r = random.Random(seed)
    blades = []
    for i in range(9):
        a = math.radians(-60 + 120 * i / 8 + r.uniform(-6, 6))
        ln = (16 + r.uniform(-4, 6)) * s
        tip = (x + math.sin(a) * ln, y - math.cos(a) * ln)
        mid = (x + math.sin(a) * ln * 0.5, y - math.cos(a) * ln * 0.55)
        blades.append(stroke([(x, y), mid, tip], 1.6 * s))
    sc.addp(unary_union(blades), 'prop' if seed % 2 else 'prop2')


def rocks(sc, x, y, s=1.0):
    big = Polygon([(x - 14 * s, y), (x - 11 * s, y - 9 * s), (x - 3 * s, y - 14 * s), (x + 6 * s, y - 10 * s),
                   (x + 10 * s, y)]).buffer(1.2 * s)
    small = Polygon([(x + 8 * s, y), (x + 11 * s, y - 6 * s), (x + 17 * s, y - 7 * s), (x + 20 * s, y)]).buffer(1 * s)
    sc.addp(unary_union([big, small]), 'prop')
    sc.addp(big.intersection(box(x - 2 * s, y - 20 * s, x + 12 * s, y)), 'prop2')


def marked(sc, draw):
    """Runs [draw] and adds what it painted to the subject group (side props stay whole in the share image)."""
    n = len(sc.layers)
    draw()
    sc.mark(*[g for g, _ in sc.layers[n:]])


def prop(sc, x, y, s=1.0, seed=0):
    """The setting's side prop where the tropical scene has a palm; part of the subject group."""
    marked(sc, lambda: _prop(sc, x, y, s, seed))


def _prop(sc, x, y, s, seed):
    k = sc.setting
    if k == 'coast':
        grass(sc, x - 8 * s, y, s, seed)
        grass(sc, x + 6 * s, y + 2, s * 0.8, seed + 1)
    elif k == 'countryside':
        tree(sc, x, y, s * 1.1)
    elif k == 'winter':
        pine(sc, x, y, s * 1.05, snow=True)
    elif k == 'mountains':
        pine(sc, x, y, s * 1.05)
    elif k == 'tropical':
        import scenes
        scenes.palm(sc, x, y, s, lean=8 if seed % 4 < 2 else -8)
    else:
        rocks(sc, x, y, s * 1.2)


# ------------------------------------------------------------------ environment
def sky(sc, sun_x=470, sun_r=30):
    # The sky runs well below the horizon, so troughs in the backdrop never open a gap.
    sc.addg(box(X0, -2, X1, HORIZON + 40), 'sky', 0, HORIZON)
    if sun_x is not None:
        k = sc.setting
        r = sun_r * (1.25 if k == 'desert' else 0.8 if k == 'winter' else 1.0)
        sun = Point(sun_x, HORIZON + 2).buffer(r, quad_segs=24).intersection(box(X0, -2, X1, HORIZON))
        sc.addg(sun, 'sun', HORIZON - r, HORIZON)


def peaks_shape(base=HORIZON + 2, seed=0, height=1.0, x0=X0, x1=X1, spacing=90):
    r = random.Random(seed)
    pts = [(x0, base)]
    x = x0
    up = True
    while x < x1:
        x += spacing * r.uniform(0.6, 1.1)
        y = base - (r.uniform(40, 62) if up else r.uniform(8, 22)) * height
        pts.append((x, y))
        up = not up
    pts += [(x1 + 50, base), (x1 + 50, VH + 2), (x0, VH + 2)]
    return Polygon(pts).buffer(0), [p for p in pts[1:-3]]


def snowcaps(peaks, depth=12):
    caps = []
    for i, (x, y) in enumerate(peaks):
        if i % 2:
            continue
        caps.append(Polygon([(x, y - 0.5), (x - depth * 1.2, y + depth), (x - depth * 0.4, y + depth * 0.7),
                             (x, y + depth * 1.1), (x + depth * 0.5, y + depth * 0.6), (x + depth * 1.1, y + depth)]))
    return unary_union(caps)


def backdrop(sc, sun_x=None):
    """What lies between the sky and the ground: sea, hills, snowy hills, peaks or mesas."""
    k = sc.setting
    if k == 'tropical':
        sc.addg(box(X0, HORIZON, X1, VH + 2), 'far', HORIZON, VH)
        sc.addp(fill_below(line(142, 2.0, 70, 0.3)), 'w1')
        sc.addp(crest_foam(142, 2.0, 70, 0.3, w=1.3, frac=0.3, lift=0.5), 'foam', 0.55, 0.4)
    elif k == 'coast':
        sc.addg(box(X0, HORIZON, X1, VH + 2), 'far', HORIZON, VH)
        sc.addp(fill_below(line(140, 1.6, 80, 0.4)), 'w1')
        sc.addp(crest_foam(140, 1.6, 80, 0.4, w=1.3, frac=0.3, lift=0.5), 'foam', 0.55, 0.4)
        # A headland with a lighthouse, on the side away from the sun.
        head = Polygon([(392, HORIZON + 1), (430, 108), (490, 102), (560, 104), (X1, 110), (X1, 150), (392, 150)])
        lx, ly = 466, 104
        if sun_x is not None and sun_x > 300:
            head = affinity.scale(head, -1, 1, origin=(300, 0))
            lx = 600 - lx
        sc.addp(head, 'back2')
        sc.addp(head.intersection(box(X0, 100, X1, 112)).buffer(0), 'back1')
        tower = Polygon([(lx - 5, ly), (lx - 3.4, ly - 28), (lx + 3.4, ly - 28), (lx + 5, ly)])
        sc.addp(tower, 'tower')
        sc.addp(tower.intersection(unary_union([box(lx - 6, ly - 10, lx + 6, ly - 6),
                                                box(lx - 6, ly - 22, lx + 6, ly - 18)])), 'tower2')
        sc.addp(box(lx - 4.4, ly - 34, lx + 4.4, ly - 28), 'ink', 0.85, 0.85)
        sc.addp(Polygon([(lx - 5, ly - 34), (lx, ly - 39), (lx + 5, ly - 34)]), 'tower2')
    elif k == 'countryside':
        sc.addp(fill_below(line(HORIZON - 6, 8, 260, 0.6)), 'back1')
        sc.addp(fill_below(line(HORIZON + 6, 10, 330, 2.2)), 'back2')
        for x, y, s in ((90, HORIZON + 4, 0.32), (110, HORIZON + 5, 0.26), (520, HORIZON - 2, 0.3), (548, HORIZON, 0.24)):
            tree(sc, x, y, s)
    elif k == 'winter':
        sc.addp(fill_below(line(HORIZON - 8, 9, 280, 0.9)), 'back2')
        sc.addp(fill_below(line(HORIZON + 4, 7, 220, 2.6)), 'back1')
        for i, x in enumerate(range(60, 600, 34)):
            if 200 < x < 420:
                continue
            pine(sc, x, HORIZON + 6 + (i % 2) * 3, 0.28 + 0.04 * (i % 3), snow=True)
    elif k == 'mountains':
        mtn, pk = peaks_shape(seed=4, height=1.15)
        sc.addp(mtn, 'back1')
        sc.addp(mtn.intersection(unary_union([Polygon([(x, y), (x + 60, HORIZON + 4), (x + 8, HORIZON + 4)])
                                              for x, y in pk[::2]])), 'back2')
        sc.addp(snowcaps(pk).intersection(mtn), 'snow', 0.95, 0.9)
    else:  # desert
        mesa = unary_union([Polygon([(60, HORIZON + 2), (78, 92), (150, 90), (166, HORIZON + 2)]),
                            Polygon([(470, HORIZON + 2), (486, 100), (530, 98), (548, HORIZON + 2)])])
        sc.addp(mesa, 'back2')
        sc.addp(mesa.intersection(box(X0, 88, X1, 98)), 'prop', 0.7, 0.7)
        sc.addp(fill_below(line(HORIZON + 2, 6, 300, 1.2)), 'back1')


def ground(sc, y, wavy=True):
    """The ground from row y down: sand and dune grass, meadow, snow or dunes."""
    k = sc.setting
    amp = 3.0 if wavy else 0.0
    top = line(y, amp, 170, 0.5)
    g = fill_below(top)
    sc.addg(g, 'ground', y - 4, VH)
    if k == 'desert':
        # Dune crests with a shaded lee side.
        for yy, a, lam, ph in ((y + 16, 6, 210, 1.0), (y + 36, 7, 260, 2.6)):
            pts = line(yy, a, lam, ph)
            sc.addp(fill_below(pts).intersection(g), 'ground2', 0.55, 0.6)
    elif k == 'winter':
        sc.addp(fill_below(line(y + 22, 4, 240, 1.4)).intersection(g), 'ground2', 0.35, 0.45)
    elif k in ('coast', 'tropical'):
        sc.addp(stroke(top, 2.0), 'foam', 0.9, 0.7)
    return top


def env(name, setting, y, sun_x=470, sun_r=30, wavy=True, props=()):
    sc = LocalScene(name, setting)
    sky(sc, sun_x, sun_r)
    backdrop(sc, sun_x)
    top = ground(sc, y, wavy)
    for i, (x, py, s) in enumerate(props):
        prop(sc, x, py, s, seed=i * 2)
    return sc, top


def road(sc, vx=300, vy=128, y1=VH + 2, w0=4, w1=210):
    n = 30
    left, right, mid = [], [], []
    for i in range(n + 1):
        t = i / n
        yy = vy + (y1 - vy) * t
        hw = (w0 + (w1 - w0) * t ** 1.15) / 2
        left.append((vx - hw, yy))
        right.append((vx + hw, yy))
        mid.append((vx, yy))
    sc.addp(Polygon(left + right[::-1]), 'road')
    if sc.setting == 'winter':
        # Snow banks along both edges.
        sc.addp(unary_union([stroke(left, 3.0), stroke(right, 3.0)]), 'snow', 0.95, 0.85)
    sc.addp(unary_union([stroke(mid[i:i + 2], 1.2 * (0.8 + 3.5 * i / n)) for i in range(0, n, 3)]), 'dash', 0.95)


# ------------------------------------------------------------------ land sports
LABEL = {'coast': 'a temperate coast', 'countryside': 'the countryside', 'winter': 'snow',
         'mountains': 'the mountains', 'desert': 'the desert'}


def figure(sc, g):
    """A person (figures.py) in the scene ink, as in the tropical scenes; part of the subject group."""
    sc.addp(g, 'ink', 0.95, 0.92)
    sc.mark(g)


def run(k):
    sc, _ = env('Run in %s: a road to the horizon' % LABEL[k], k, 138, sun_x=300, sun_r=28, wavy=False)
    road(sc, vx=300, vy=138)
    for i, (x, y, s) in enumerate(((168, 176, 1.0), (446, 170, 0.8))):
        prop(sc, x, y, s, seed=i * 2)
    sc.shadow(runner_shadow(272, 204, 46))
    figure(sc, runner(272, 204, 46))
    return sc


def trail(k):
    sc = LocalScene('Trail run in %s: a trail winding over the hills' % LABEL[k], k)
    sky(sc, 440, 26)
    backdrop(sc, 440)
    rows = [(136, 22, 230, 0.2, 0.55), (168, 26, 300, 2.4, 0.8), (200, 20, 260, 4.1, 1.0)]
    for y, amp, lam, ph, shade in rows:
        pts = [(x, y - amp * (0.5 + 0.5 * math.sin(2 * math.pi * x / lam + ph)) ** 1.6) for x in range(X0, X1 + 1, 8)]
        hill = fill_below(pts)
        sc.addg(hill, 'ground', y - amp, VH)
        if shade < 1:
            sc.addp(hill, 'ground2', 1 - shade, 1 - shade)
    pts = [(300 + 70 * math.sin(t * 5.2) * (t ** 0.8), 132 + 84 * t) for t in [i / 40 for i in range(41)]]
    sc.addp(unary_union([stroke(pts[i:i + 2], 1.2 + 16 * (i / 40) ** 1.4) for i in range(40)]), 'path')
    if k in ('winter', 'mountains'):
        marked(sc, lambda: pine(sc, 170, 168, 0.8, snow=k == 'winter'))
        marked(sc, lambda: pine(sc, 452, 150, 0.6, snow=k == 'winter'))
    elif k == 'countryside':
        marked(sc, lambda: tree(sc, 170, 168, 0.8))
    sc.shadow(runner_shadow(264, 196, 40, facing=-1))
    figure(sc, runner(264, 196, 40, facing=-1))
    return sc


def walk(k):
    sc, top = env('Walk in %s: footprints across the ground' % LABEL[k], k, 166, sun_x=458)
    prints = []
    for i in range(9):
        x = 200 + i * 26
        y = 196 - i * 2.2 + (4 if i % 2 else -2)
        prints.append(affinity.rotate(affinity.scale(Point(x, y).buffer(2.6, quad_segs=10), 1.7, 0.9), -6, origin=(x, y)))
    sc.addp(unary_union(prints), 'print', 0.8, 0.9)
    prop(sc, 150, 192, 1.1)
    if k != 'coast':
        prop(sc, 470, 178, 0.7, seed=3)
    figure(sc, walker(422, 178, 44))
    return sc


def hike(k):
    sc = LocalScene('Hike in %s: peaks, a zigzag trail and a flag on the summit' % LABEL[k], k)
    sky(sc, 212, 24)
    peaks = [(120, 124), (210, 82), (262, 108), (318, 64), (392, 114), (450, 92), (540, 124)]
    mtn = Polygon([(X0, 126)] + peaks + [(X1, 126), (X1, VH + 2), (X0, VH + 2)])
    rock, rock2 = ('back2', 'prop') if k == 'desert' else ('back1', 'back2')
    sc.addp(mtn, rock)
    shade = Polygon([(318, 64), (392, 114), (340, 126), (300, 126)]).union(
        Polygon([(210, 82), (262, 108), (230, 126), (200, 126)]))
    sc.addp(shade.intersection(mtn), rock2)
    if k == 'winter':
        caps = unary_union([Polygon([(318, 64), (346, 86), (330, 84), (316, 98), (300, 88), (290, 92)]),
                            Polygon([(210, 82), (234, 100), (220, 98), (208, 108), (194, 98)]),
                            Polygon([(450, 92), (466, 104), (452, 102), (440, 106)])]).buffer(0.8)
    elif k == 'desert':
        caps = None
    else:
        caps = unary_union([Polygon([(318, 64), (332, 76), (324, 74), (316, 82), (308, 75), (302, 78)]),
                            Polygon([(210, 82), (222, 92), (214, 90), (208, 96), (200, 90)])]).buffer(0.8)
    if caps is not None:
        sc.addp(caps.intersection(mtn), 'snow' if 'snow' in sc.P['light'] else 'deck', 0.95, 0.9)
    sc.addp(stroke([(318, 64), (318, 50)], 1.6), 'ink', 0.9, 0.85)
    sc.addp(Polygon([(318.8, 50), (331, 54), (318.8, 58)]).buffer(0.6), 'accent')
    for y, amp, lam, ph in ((168, 20, 280, 1.3), (200, 16, 240, 3.0)):
        pts = [(x, y - amp * (0.5 + 0.5 * math.sin(2 * math.pi * x / lam + ph)) ** 1.6) for x in range(X0, X1 + 1, 8)]
        sc.addg(fill_below(pts), 'ground', y - amp, VH)
    sc.addp(fill_below([(x, 168 - 20 * (0.5 + 0.5 * math.sin(2 * math.pi * x / 280 + 1.3)) ** 1.6)
                        for x in range(X0, X1 + 1, 8)]).difference(
        fill_below([(x, 200 - 16 * (0.5 + 0.5 * math.sin(2 * math.pi * x / 240 + 3.0)) ** 1.6)
                    for x in range(X0, X1 + 1, 8)])), 'ground2', 0.45, 0.5)
    zz = [(300, 210), (352, 194), (290, 182), (336, 170), (300, 160)]
    sc.addp(unary_union([stroke(zz[i:i + 2], 4.2 - i * 0.6) for i in range(4)]), 'path')
    if k in ('winter', 'mountains', 'countryside'):
        prop(sc, 452, 196, 0.75)
    body, pole = hiker(326, 190, 30, facing=-1)
    sc.addp(pole, 'ink', 0.9, 0.85)
    figure(sc, body)
    return sc


def bike(k):
    sc, _ = env('Cycling in %s: a road bike on the road' % LABEL[k], k, 150, sun_x=212, wavy=False)
    sc.addp(box(X0, 168, X1, 184), 'road')
    if k == 'winter':
        sc.addp(unary_union([box(X0, 166, X1, 169), box(X0, 183, X1, 186)]), 'snow', 0.95, 0.85)
    sc.addp(unary_union([stroke([(x, 176), (x + 14, 176)], 2.2) for x in range(X0, X1, 34)]), 'dash', 0.9)
    sc.shadow(bike_shadow(278, 180, 15))
    b = road_bike(278, 180, 15)
    sc.addp(b['wheels'], 'ink', 0.95, 0.9)
    sc.addp(b['frame'], 'accent')
    sc.addp(b['parts'], 'ink', 0.95, 0.9)
    figure(sc, b['rider'])
    prop(sc, 430, 166, 0.9)
    prop(sc, 150, 164, 0.7, seed=5)
    return sc


def strength(k):
    sc, _ = env('Strength in %s: a kettlebell and a dumbbell' % LABEL[k], k, 160, sun_x=196)
    kx, ky = 262, 176
    bell = Point(kx, ky).buffer(19, quad_segs=24).intersection(box(kx - 30, ky - 30, kx + 30, ky + 16))
    handle = Point(kx, ky - 20).buffer(13, quad_segs=24).difference(Point(kx, ky - 20).buffer(7.5, quad_segs=24)) \
        .difference(box(kx - 30, ky - 16, kx + 30, ky + 30))
    sc.addp(affinity.scale(Point(kx, ky + 17).buffer(22, quad_segs=16), 1, 0.12), 'ground2', 1.0, 1.0)
    sc.addp(unary_union([bell, handle]).buffer(0.4), 'ink', 0.92, 0.85)
    sc.addp(affinity.scale(Point(kx - 6, ky - 5).buffer(4, quad_segs=12), 0.8, 1.4), 'deck', 0.35, 0.25)
    dx, dy = 352, 186
    bar = stroke([(dx - 26, dy), (dx + 26, dy)], 3.2)
    plates = unary_union([box(dx + s * 14 - 4, dy - 11, dx + s * 14 + 4, dy + 11).buffer(2) for s in (-1, 1)] +
                         [box(dx + s * 21 - 3, dy - 8, dx + s * 21 + 3, dy + 8).buffer(1.5) for s in (-1, 1)])
    sc.addp(bar, 'ink', 0.92, 0.85)
    sc.addp(plates, 'accent')
    prop(sc, 438, 178, 0.9)
    return sc


def cardio(k):
    sc, _ = env('Indoor cardio in %s: a heartbeat line over the landscape' % LABEL[k], k, 156, sun_x=300)
    y = 106
    pts = [(X0, y), (236, y), (250, y - 5), (262, y + 4), (276, y - 24), (292, y + 14), (304, y - 6), (316, y), (X1, y)]
    sc.addp(stroke(pts, 3.2), 'accent3', 0.95)
    heart = unary_union([Point(-4.4, -2).buffer(5, quad_segs=12), Point(4.4, -2).buffer(5, quad_segs=12),
                         Polygon([(-9.2, -0.5), (9.2, -0.5), (0, 10)])])
    sc.addp(affinity.translate(affinity.scale(heart, 1.2, 1.2, origin=(0, 0)), 356, y), 'accent3')
    return sc


LAND = {'run': run, 'trail': trail, 'walk': walk, 'hike': hike, 'bike': bike, 'strength': strength, 'cardio': cardio}


# ------------------------------------------------------------------ water palettes
# Water sports keep their geometry; their sky, sun, sea and beach take a cooler palette away from the tropics:
# "cool" (from the coast palette) on a temperate coast, in the countryside and in the mountains (lakes), "cold"
# (from the winter palette, snow on the shore) in winter. The desert keeps the tropical water.
WATER = {'cool': 'coast', 'cold': 'winter'}
WATER_OF_SETTING = {'coast': 'cool', 'countryside': 'cool', 'mountains': 'cool', 'winter': 'cold', 'desert': None}
WATER_MOTIFS = ['wakesurf', 'wakeboard', 'surf', 'kitesurf', 'windsurf', 'wingfoil', 'foil', 'sup', 'waterski', 'open_water']


def water_colours(water, theme):
    """Tropical colour -> water-palette colour for the environment paints (sky, sun, sea, sand)."""
    t, s = PAL[theme], SET[WATER[water]][theme]
    m = {}
    for key, skey in (('sky', 'sky'), ('sun', 'sun'), ('far', 'far'), ('sand', 'ground')):
        for (_, ca, _), (_, cb, _) in zip(t[key], s[skey]):
            m[ca.upper()] = cb.upper()
    for key, skey in (('w1', 'w1'), ('w2', 'w2'), ('w3', 'w3'), ('w4', 'w4'), ('sand2', 'ground2')):
        m[t[key].upper()] = s[skey].upper()
    return m


def env_solids(theme):
    """Solid paints that are environment: the near-sea bands and the wet sand (never the subject's accents)."""
    t = PAL[theme]
    return {t[k].upper() for k in ('w1', 'w2', 'w3', 'w4', 'sand2')}


def recolour(paint, theme, m):
    """The paint in the water palette, or None when it is not an environment paint.

    Environment = a vertical gradient whose stops are all sky, sun, sea or sand colours (the sun shares its colours
    with the kite and wing accents, but those gradients run sideways or include other colours), or a solid sea band.
    """
    if paint[0] == 'solid':
        c = paint[1].upper()
        if c in env_solids(theme) and c in m:
            return ('solid', m[c], paint[2])
        return None
    _, x0, y0, x1, y1, stops = paint
    if x0 != x1 or not all(c.upper() in m for _, c, _ in stops):
        return None
    return ('lin', x0, y0, x1, y1, [(o, m[c.upper()], a) for o, c, a in stops])
