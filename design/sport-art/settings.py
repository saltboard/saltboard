# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The settings of the land scenes (docs/ux-art.md §7) and the water palettes.

A setting is a palette (SET) and an environment: `sky`, `backdrop` (what lies between the sky and the ground), `ground` and the
side props of props.py. land.py and families.py put the sports into it. The water sports keep their figures and gear: the app
recolours their water (WATER) and adds a far shore inland.

Settings: tropical (the default: a sandy shore with palms), coast (temperate: dunes with grass, a cool sea, a headland),
countryside (green hills and trees, no sea), winter (snow, snowy pines, pale sky), mountains (rocky peaks with snow caps above an
alpine meadow), desert (dunes, gravel and acacias, no sea, no palms).
"""
import math
import random

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import COARSE, DAY_SKY, HORIZON, PAL, THEMES, VH, X0, X1, Scene, lin, solid, stroke, wave_pts, wave_y
from out import widest
from props import tree
from sky import lights, moon_glade, sun_glint
from snow import SEEN, bare_tree, forest, snow_peaks

SETTINGS = ['coast', 'countryside', 'winter', 'mountains', 'desert']

# There are many land scenes, so their landscape is simplified harder; figures, wheels and props keep their round outlines.
SIMPLIFY = 0.3
WIDE = 150


def g3(top, mid, bottom, at=0.62):
    return [(0, top, 1), (at, mid, 1), (1, bottom, 1)]


def g2(top, bottom):
    return [(0, top, 1), (1, bottom, 1)]


NIGHT_SKY = PAL['dark']['sky']

# Per-setting paints on top of PAL (the subject paints - ink, deck, accents, road dashes - stay the same).
# Keys: sky (3 stops), sun (2, by day), far/w1..w4 (sea), ground (2 stops), ground2 (shade), back1/back2 (far scenery),
# prop/prop2 (foliage), trunk, path, print (footprints), road; in winter also peak and rock (white mountains), cast (the shadows on
# the snow), spray (snow in the air), ice and crack (a frozen lake).
SET = {
    'coast': {
        'light': dict(sky=g3('#F3F7F8', '#DCEAF0', '#F7D9C4'), sun=g2('#FFD27A', '#FF9F66'), sun_glint='#F6B27A',
                      far=g2('#A6D3D9', '#6FAAB9'), w1='#4E95AA', w2='#3B8099', w3='#2D6B86', w4='#1F5573',
                      ground=g2('#EEE0C4', '#D9C39C'), ground2='#CDB48A', back1='#8FB089', back2='#6F9A73',
                      prop='#6E9A5A', prop2='#4E7F4A', trunk='#8A6A48', path='#C9AC7E', print='#C7A97A',
                      road='#7C8E9C',
                      shore=[(0, '#2F6F8C', 1), (0.5, '#4F9AAE', 1), (0.82, '#8CC6CB', 1), (1, '#CFE6E1', 1)], wet='#C9B58E',
                      verge='#9DB67C', paving='#D3CDBF', kerb='#F1EDE3', stone='#9A9A94', stone2='#77797A'),
        'dark': dict(sky=NIGHT_SKY,
                     far=g2('#2F6288', '#1C4767'), w1='#24526F', w2='#1C4460', w3='#15354E', w4='#0E263B',
                     ground=g2('#4D5270', '#363B57'), ground2='#3B405E', back1='#33526A', back2='#25405A',
                     prop='#4C6B70', prop2='#3A5763', trunk='#55494A', path='#565470', print='#33385A',
                     road='#232C45',
                     shore=[(0, '#1A4566', 1), (0.5, '#225070', 1), (0.82, '#2C5B79', 1), (1, '#386883', 1)], wet='#41476A',
                     verge='#32505A', paving='#3A4260', kerb='#6B7698', stone='#4F5874', stone2='#3B4460'),
    },
    'countryside': {
        'light': dict(sky=g3('#F3F8FA', '#DDEEF3', '#FBE2C8'), sun=g2('#FFD27A', '#FF9F66'),
                      ground=g2('#9FCC84', '#74B062'), ground2='#5E9B52', back1='#BCD9B0', back2='#93C287',
                      prop='#4F9A55', prop2='#3B7F45', trunk='#7A5A3C', path='#C9A070', print='#5E8E4E',
                      road='#7C8E9C',
                      paving='#D8CDB8', kerb='#EFE8D8', stone='#A09A90', stone2='#7F7A72'),
        'dark': dict(sky=NIGHT_SKY,
                     ground=g2('#2C5262', '#1D3B4C'), ground2='#1B3646', back1='#33547A', back2='#274868',
                     prop='#1F4A56', prop2='#163848', trunk='#4A3F45', path='#565066', print='#1B3646',
                     road='#232C45',
                     paving='#3A4260', kerb='#6B7698', stone='#55607A', stone2='#3E4862'),
    },
    'winter': {
        'light': dict(sky=g3('#EEF3F9', '#D8E4F0', '#F2D4D6'), sun=g2('#FFE0A6', '#FFB48C'), sun_glint='#F4BFA0',
                      far=g2('#B7CFDF', '#8AAEC6'), w1='#6C97B2', w2='#5A86A2', w3='#48728F', w4='#355E7A',
                      ground=g2('#FFFFFF', '#E1EAF4'), ground2='#C9D7E6', back1='#EAF1F8', back2='#BACDE2',
                      prop='#2E5E5A', prop2='#22504C', trunk='#6B5440', path='#D8E1EB', print='#A3B9D1',
                      road='#CBD6E1', snow='#FFFFFF', peak='#FBFDFF', rock='#5E7288', cast='#7E9DC2', spray='#A9C0DA',
                      ice=[(0, '#C4DCE8', 1), (1, '#8FB9CF', 1)], crack='#5F93AF',
                      paving='#CBD6E1', kerb='#FFFFFF', stone='#8C97A3', stone2='#6F7B88'),
        'dark': dict(sky=g3('#0B1638', '#1D3264', '#4A5189'),
                     far=g2('#315A80', '#22466A'), w1='#264E74', w2='#1E4163', w3='#173351', w4='#10253F',
                     ground=g2('#3B517E', '#2D4170'), ground2='#293C67', back1='#3F5783', back2='#2E4573',
                     prop='#16324A', prop2='#0F2439', trunk='#3A3440', path='#3B5282', print='#20335C',
                     road='#33487A', snow='#93AEDA', peak='#7E9ACB', rock='#22365A', cast='#1B2E58', spray='#8FABD8',
                     ice=[(0, '#28547F', 1), (1, '#1C4169', 1)], crack='#86AEDB',
                     paving='#36486F', kerb='#93AEDA', stone='#55688F', stone2='#42547A'),
    },
    'mountains': {
        'light': dict(sky=g3('#EEF6FB', '#D3E8F4', '#F8DCC0'), sun=g2('#FFD27A', '#FF9F66'),
                      ground=g2('#A7CF86', '#6FAE5E'), ground2='#5C9A52', back1='#8C9DB2', back2='#6A7E96',
                      prop='#2F6650', prop2='#245744', trunk='#6B5440', path='#C9A070', print='#5E8E4E',
                      road='#7C8E9C', snow='#FFFFFF',
                      paving='#D8CDB8', kerb='#EFE8D8', stone='#9BA3AD', stone2='#757F8B'),
        'dark': dict(sky=NIGHT_SKY,
                     ground=g2('#2B4F62', '#1C3A4C'), ground2='#1A3445', back1='#3F5684', back2='#2C4069',
                     prop='#17394A', prop2='#102B3B', trunk='#3F3841', path='#565066', print='#1A3445',
                     road='#232C45', snow='#B4C8EA',
                     paving='#3A4260', kerb='#6B7698', stone='#55647F', stone2='#3F4C68'),
    },
    'desert': {
        'light': dict(sky=g3('#FFF4E2', '#FFDDB2', '#FFBE8E'), sun=g2('#FFC24B', '#FF7A3D'),
                      ground=g2('#F4C98A', '#E3A963'), ground2='#D69552', back1='#EDBB82', back3='#E9B274', back2='#C97A4C',
                      prop='#B56C45', prop2='#97553A', trunk='#8A6A48', path='#C98A4E', print='#CF9358',
                      road='#8F7B70',
                      leaf='#8A9150', leaf2='#69723B', paving='#DCC7A6', kerb='#F0E2C8', stone='#A58B78', stone2='#7F685A'),
        'dark': dict(sky=NIGHT_SKY,
                     ground=g2('#54506E', '#3B3956'), ground2='#403D5C', back1='#5A5680', back3='#565278', back2='#403C62',
                     prop='#4A4368', prop2='#363254', trunk='#55494A', path='#36334F', print='#3A3757',
                     road='#232C45',
                     leaf='#3D5058', leaf2='#2C3E4A', paving='#3E3F5C', kerb='#726F92', stone='#5F5C7C', stone2='#474564'),
    },
}


# Winter without lying snow, for sports on small wheels, which need clear ground: bare trees, dull grass and a dry path under the
# sky of the winter.
SET['bare'] = {
    'light': dict(SET['winter']['light'], ground=g2('#D3CFB6', '#B5B08F'), ground2='#A8A27F', back1='#CBCDBE', back2='#B4BDB9', prop='#5B4E45',
                  prop2='#77685B', paving='#D5D3CE', kerb='#F1EFEA', stone='#A09A90', stone2='#7F7A72', snow='#FFFFFF'),
    'dark': dict(SET['winter']['dark'], ground=g2('#474E68', '#31384F'), ground2='#2C334B', back1='#3B4C70', back2='#304163', prop='#1B2740',
                 prop2='#27334E', paving='#3A4260', kerb='#6B7698', stone='#55607A', stone2='#3E4862', snow='#93AEDA'),
}


# The tropical default: the palette of art.py with sand, green hills and palms.
SET['tropical'] = {
    'light': dict(ground=PAL['light']['sand'], ground2=PAL['light']['sand2'], back1=PAL['light']['hill1'],
                  back2=PAL['light']['hill2'], prop='#2F9A72', prop2='#1F7F63', print=PAL['light']['sand2'],
                  shore=[(0, '#0F7FA6', 1), (0.45, '#1FAFBE', 1), (0.8, '#6FDDD2', 1), (1, '#C9F5E8', 1)], wet='#DDB47E',
                  verge='#6FB67A', cloud='#FFF7EA', paving='#E3D3B8', kerb='#FBF1DE', stone='#A8998A', stone2='#83766B'),
    'dark': dict(ground=PAL['dark']['sand'], ground2=PAL['dark']['sand2'], back1=PAL['dark']['hill1'],
                 back2=PAL['dark']['hill2'], prop='#235E5A', prop2='#18484C', print='#33375C',
                 shore=[(0, '#17496F', 1), (0.45, '#1B5878', 1), (0.8, '#24627C', 1), (1, '#2F6C85', 1)], wet='#40456A',
                 verge='#28525A', cloud='#5A6796', paving='#3A4060', kerb='#6D7599', stone='#545B7A', stone2='#3F4664'),
}


# By day a setting has the colours of its evening under a clear blue sky, paler over snow and hazy over the desert.
DAY = {
    'tropical': dict(shore=[(0, '#1790B4', 1), (0.45, '#24B4C3', 1), (0.8, '#72DFD4', 1), (1, '#C9F5E8', 1)]),
    'coast': dict(far=g2('#ACE0E9', '#6FC0D4'), w1='#57AECB', w2='#459EBF', w3='#3990B2', w4='#3387AA',
                  shore=[(0, '#3A93B5', 1), (0.5, '#5CB4CB', 1), (0.82, '#94D6DB', 1), (1, '#D2EFE9', 1)]),
    'winter': dict(sky=g3('#6DB6E6', '#A6D3F0', '#E3F2FB'), far=g2('#C3DDEB', '#97BFD8'), w1='#79ABCA', w2='#669BBD', w3='#578EB1', w4='#4E86AA'),
    'desert': dict(sky=g3('#55B0E8', '#A0D6F0', '#EDF0E4')),
}
DAY['bare'] = DAY['winter']

# The places that a person can choose for the image (places.py), each also in winter: with snow, or with the 'bare' palette for sports that need
# clear ground.
PLACES = ('city', 'forest', 'park')


def clear(setting):
    """The palette without lying snow for a sport that needs clear ground in [setting]; None where no snow lies anyway."""
    return setting[:-len('winter')] + 'bare' if setting.endswith('winter') else None


def pal(setting, theme):
    if theme == 'day':
        return dict(pal(setting, 'light'), sky=DAY_SKY) | DAY.get(setting, {})
    p = dict(PAL[theme])
    p.update(SET[setting][theme])
    return p


class LocalScene(Scene):
    """A scene whose palette keys resolve in its setting's palette."""

    def __init__(self, name, setting):
        super().__init__(name)
        self.setting = setting
        self.place = setting.split('_')[0] if setting.split('_')[0] in PLACES else None  # city, forest or park
        self.snowy = setting.split('_')[-1] == 'winter'
        self.bare = setting.split('_')[-1] == 'bare'
        self.cold = self.snowy or self.bare  # people wear hats and the low sun throws long shadows
        self.split = None  # the number of its first foreground layer (`foreground`)
        self.P = {t: pal(setting, t) for t in THEMES}
        self.lit = True
        self.sun_x = None  # where the sun and the moon are painted: what stands beside the road is lit from there

    def foreground(self):
        """Everything added from now on is the foreground (the subject and what it stands on), which the app joins with an environment that
        several sports share (gen_family_kt.py). In a place that the person chose it has begun with the end of `places.env`, the same for all sports."""
        if not self.place:
            self.split = len(self.layers)

    def add(self, g, light, dark=None, day=None):
        if g is None or g.is_empty:
            return
        if widest(g) > WIDE:
            g = g.simplify(SIMPLIFY, preserve_topology=True).buffer(0)
        super().add(g, light, dark, day)

    def addp(self, g, key, a=1.0, a_dark=None):
        self.add(g, solid(self.P['light'][key], a), solid(self.P['dark'][key], a if a_dark is None else a_dark), solid(self.P['day'][key], a))

    def addg(self, g, key, y0, y1):
        """A vertical gradient from the palette's stop list."""
        self.add(g, *[lin(0, y0, 0, y1, *self.P[t][key]) for t in ('light', 'dark', 'day')])


# What a post without a map shows around the figure of a land scene (`ShareScenePlacementTest`): a summit there is whole.
IN_POST, TOP_OF_POST = (150, 430), 74

# What stands behind the ground ends above the scene's bottom row (`art.check_bottom_row`), where the ground covers it.
BEHIND = box(X0, -2, X1, 205)


def line(y, amp, lam, ph=0.0, step=8.0):
    return wave_pts(y, amp, lam, ph, step=step)


def fill_below(pts):
    return Polygon(pts + [(X1, VH + 2), (X0, VH + 2)])


# ------------------------------------------------------------------ environment
PASS = 212  # where the hills and peaks are low, so that the sun is seen between them


def sun_side(setting):
    """Where the sun stands beside the figure: over the sea or the dunes on the right, before it on the left where a headland
    is on the right, and in the gap of the hills on the left."""
    return 440 if setting in ('tropical', 'desert') else 196 if setting == 'coast' else PASS


def sky(sc, sun_x=None, sun_r=28):
    """The sky with the moon and the stars or the sun, whose flat foot the backdrop covers (`art.check_standing`)."""
    sun_x = sun_side(sc.setting) if sun_x is None else sun_x
    # The sky runs well below the horizon, so troughs in the backdrop never open a gap.
    sc.addg(box(X0, -2, X1, HORIZON + 40), 'sky', 0, HORIZON)
    r = sun_r * (1.15 if sc.setting == 'desert' else 0.8 if sc.cold else 1.0)
    sun = Point(sun_x, HORIZON + 2).buffer(r, quad_segs=24).intersection(box(X0, -2, X1, HORIZON))
    lights(sc, sun, lin(0, HORIZON - r, 0, HORIZON, *sc.P['light']['sun']))


def snowcaps(peaks, depth=12):
    caps = []
    for i, (x, y) in enumerate(peaks):
        if i % 2:
            continue
        caps.append(Polygon([(x, y - 0.5), (x - depth * 1.2, y + depth), (x - depth * 0.4, y + depth * 0.7),
                             (x, y + depth * 1.1), (x + depth * 0.5, y + depth * 0.6), (x + depth * 1.1, y + depth)]))
    return unary_union(caps)


def rock_faces(mtn, tops, sun_x):
    """The faces of the peaks [tops] that turn away from the sun, from the summit down to the foot of the mountain."""
    s = -1 if sun_x >= tops[len(tops) // 2][0] else 1
    faces = []
    for x, y in tops:
        d = VH - y
        faces.append(Polygon([(x, y), (x - s * 0.02 * d, y + 0.16 * d), (x + s * 0.07 * d, y + 0.26 * d), (x, y + 0.40 * d),
                              (x + s * 0.12 * d, y + 0.62 * d), (x + s * 0.12 * d, VH), (x + s * 1.3 * d, VH)]))
    return unary_union(faces).intersection(mtn).intersection(BEHIND)


def sea(sc, y):
    """The sea down to a shore at row y: deep blue outside, turquoise over the sand bank, pale at the beach, with a line of
    breakers over the bank, foam along the sand and the strip that the last wave left wet."""
    sc.addg(box(X0, HORIZON, X1, y + 3), 'shore', HORIZON, y)
    sun_glint(sc, sc.sun_x, y - 4)
    moon_glade(sc, y - 4)
    r = random.Random(4)
    bank, x = [], X0
    while x < X1:
        w = r.uniform(16, 44)
        bank.append(stroke(wave_pts(HORIZON, 0.7, 40, x, x, x + w, step=4), 1.1))
        x += w + r.uniform(14, 50)
    # The same breakers on every shore, moved by whole tenths, so that they are one shape in the data.
    sc.addp(affinity.translate(unary_union(bank).simplify(COARSE), 0, round(0.55 * (y - HORIZON), 1)), 'foam', 0.75, 0.4)


def foam_line(sc, waterline):
    """The foam where the land meets the water. It lies on the water, so it may come towards the viewer only slowly: a steep line
    would climb the rock."""
    for (ax, ay), (bx, by) in zip(waterline, waterline[1:]):
        assert abs(by - ay) <= 0.5 * abs(bx - ax), '%s: the foam climbs at x %.0f' % (sc.name, ax)
    sc.addp(stroke(waterline, 1.6), 'foam', 0.9, 0.55)


def headland(sc, y):
    """A headland on the side away from the sun: its grassy back falls to a rocky tip that slopes into the water, where the foam
    lies. It runs out of the picture, so it is background."""
    s = 1 if sc.sun_x < 300 else -1

    def at(points):
        return [(300 + s * dx, HORIZON - up) for dx, up in points]

    top = [(34, -3), (44, 1), (52, 7), (60, 9), (72, 17), (84, 20), (100, 27), (130, 31), (180, 34), (260, 33), (760, 40)]
    land = Polygon(at(top + [(760, -9), (62, -9), (44, -6)])).buffer(0)
    sc.addp(land, 'back2')
    grass_ = Polygon(at([(66, 13), (72, 17), (84, 20), (100, 27), (130, 31), (180, 34), (260, 33), (760, 40), (760, 14), (300, 13), (200, 9),
                         (150, 15), (118, 11), (92, 15)])).buffer(0)
    sc.addp(grass_.intersection(land), 'back1')
    rocks_ = unary_union([Polygon(at([(a, -7), (a + 2, b), (a + 6, b + 1), (a + 11, -7)])) for a, b in ((22, -2), (31, 0), (46, -1))])
    sc.addp(rocks_, 'stone2')
    foam_line(sc, [(300 + s * dx, HORIZON + up) for dx, up in ((14, 6.6), (30, 7.6), (50, 7.2), (74, 9.2), (120, 8.8), (200, 9.6), (760, 9.4))])


def dunes(sc, rows):
    """Dunes one behind the other, each (y, height, wave length, phase, key): one smooth crest line per row, and the lee side of
    each crest in the shade."""
    for y, amp, lam, ph, key in rows:
        crest = line(y, amp, lam, ph, step=6)
        g = fill_below(crest)
        sc.addp(g, key)
        s = -1 if sc.sun_x >= 300 else 1
        lee = []
        for n in range(-4, 8):
            x = (math.pi / 2 + 2 * math.pi * n - ph) * lam / (2 * math.pi)
            slope = [(0.0, -1.0), (0.035, -0.45), (0.03, 0.05), (0.075, 0.6), (0.17, 1.05), (0.32, 1.2), (0.5, 1.0)]
            lee.append(Polygon([(x + s * u * lam, y + v * amp) for u, v in slope] + [(x + s * 0.5 * lam, y - amp - 1), (x, y - amp - 1)]))
        sc.addp(unary_union(lee).intersection(g), 'ground2', 0.45, 0.5)


def peaks(sc, tops, key, shade, snow):
    """Peaks through [tops] with their shaded faces: in winter white to the foot (`snow_peaks`), else rock in the colours [key] and
    [shade] with snow caps [snow] deep."""
    mtn = Polygon(tops + [(X1, 205), (X0, 205)])
    summits = peaks_of(tops)
    near = [y for x, y in summits if IN_POST[0] < x < IN_POST[1]]
    assert min(near) >= TOP_OF_POST, '%s: a summit at y %.0f is cut by the top of the image' % (sc.name, min(near))
    faces = rock_faces(mtn, summits, sc.sun_x)
    if sc.setting == 'winter':
        snow_peaks(sc, tops, summits, faces)
        return
    sc.addp(mtn, key)
    sc.addp(faces, shade)
    sc.addp(snowcaps([p for p in summits for _ in (0, 1)], snow).intersection(mtn), 'snow', 0.97, 0.9)


def low_at(y, amp, lam, x=PASS):
    """A line of hills with a hollow at [x]."""
    return line(y, amp, lam, -math.pi / 2 - 2 * math.pi * x / lam)


# The peaks of the mountains: their tops and the valleys between them, with a saddle of two slopes under the sun.
PEAKS = [(X0, 92), (-300, 62), (-200, 110), (-90, 60), (30, 104), (92, 78), (178, 114.5), (218, 122.5), (258, 114.5), (326, 77), (378, 100), (424, 84), (500, 112),
         (600, 64), (700, 108), (820, 60), (920, 106), (X1, 80)]


def peaks_of(tops):
    """The summits among [tops], a list of summits and valleys."""
    return [p for a, p, b in zip(tops, tops[1:], tops[2:]) if p[1] < a[1] and p[1] < b[1]]


def backdrop(sc, y, trees=0):
    """What lies between the sky and the ground that begins at row y: the sea, hills, snowy hills, peaks or dunes. [trees]: how far the
    small trees near the middle of the countryside stand from their usual place."""
    k = sc.setting
    if k in ('tropical', 'coast'):
        sea(sc, y)
        if k == 'coast':
            headland(sc, y)
    elif k == 'countryside':
        sc.addp(fill_below(low_at(HORIZON - 7.5, 6.5, 300)), 'back1')
        sc.addp(fill_below(low_at(HORIZON + 7, 9, 350)), 'back2')
        for x, py, s in ((262 + trees, HORIZON + 7, 0.24), (272 + trees, HORIZON + 6, 0.32), (384, HORIZON + 1, 0.34), (399, HORIZON + 1, 0.26)):
            with sc.part('Scenery'):
                tree(sc, x, py, s)
    elif k in ('winter', 'bare'):
        far, near = low_at(HORIZON - 9, 8, 300), low_at(HORIZON + 5, 7, 340)
        sc.addp(fill_below(far), 'back2')
        if k == 'winter':
            forest(sc, lambda x: wave_y(far, x), (4, 8), 5, clear=((180, 246),))
        sc.addp(fill_below(near), 'back1')
        if k == 'winter':
            forest(sc, lambda x: wave_y(near, x) + 1, (8, 15), 11, gap=(0.6, 1.3), clear=((170, 262),))
        else:
            for x, h in ((262, 15), (275, 21), (384, 22), (398, 17)):
                with sc.part('Scenery'):
                    bare_tree(sc, x, wave_y(near, x) + 1, h)
    elif k == 'mountains':
        peaks(sc, PEAKS, 'back1', 'back2', 12)
        sc.addp(fill_below(line(HORIZON + 14, 5, 230, 1.1)), 'ground2')
    else:  # desert
        dunes(sc, ((HORIZON - 6, 4.5, 330, 4.33, 'back1'), (HORIZON + 8, 5, 240, 1.83, 'back3')))


def ground(sc, y, wavy=True):
    """The ground from row y down: a sandy shore, meadow, snow or dunes."""
    k = sc.setting
    top = line(y, 1.5 if k in ('coast', 'tropical') else 3.0 if wavy else 0.0, 170, 0.5)
    g = fill_below(top)
    if k in ('coast', 'tropical'):
        sc.addp(g, 'wet')
        sc.addg(fill_below(line(y + 4, 1.7, 210, 1.3)), 'ground', y, VH)
        sc.addp(stroke(top, 2.0), 'foam', 0.95, 0.42)
        return
    sc.addg(g, 'ground', y - 4, VH)
    if k == 'desert':
        r = random.Random(7)
        gravel = [Point(r.uniform(*SEEN), r.uniform(166, 211)).buffer(r.uniform(0.5, 1.1), quad_segs=1) for _ in range(110)]
        sc.addp(fill_below(line(y + 22, 5, 260, 2.6)).intersection(g), 'ground2', 0.4, 0.5)
        sc.addp(unary_union(gravel), 'stone2', 0.55, 0.6)  # the same in every scene
    elif k in ('winter', 'bare'):
        sc.addp(fill_below(line(y + 22, 4, 240, 1.4)).intersection(g), 'ground2', 0.35, 0.45)
        if k == 'bare':
            # What is left of the last snow, in the hollows.
            sc.addp(unary_union([affinity.scale(Point(x + at * w, y + dy + down).buffer(1, quad_segs=6), w * part, w * 0.08) for x, dy, w in
                                 ((40, 9, 26), (165, 12, 19), (246, 7, 15), (352, 11, 22), (430, 8, 13), (520, 12, 26))
                                 for at, down, part in ((0, 0, 1), (0.8, 1.3, 0.7), (-0.7, -1.1, 0.5))]), 'snow', 0.9, 0.6)


def env(sc, y, sun_x=None, wavy=False, trees=0):
    """The sky, the backdrop and the ground from row y; [trees]: see `backdrop`. A place that the person chose has one environment for all sports."""
    if sc.place:
        import places  # builds on this module
        places.env(sc)
        return
    sky(sc, sun_x)
    backdrop(sc, y, trees)
    ground(sc, y, wavy)


LABEL = {'tropical': 'the tropics', 'coast': 'a temperate coast', 'countryside': 'the countryside', 'winter': 'snow', 'winter_coast': 'a snowy coast', 'bare': 'a winter without snow',
         'mountains': 'the mountains', 'desert': 'the desert'}


# ------------------------------------------------------------------ water palettes
# Water sports keep their figures and gear; their sky, sun and water take a cooler palette away from the tropics: "cool"
# (from the coast palette) on a temperate coast, in the countryside and in the mountains, "cold" (from the winter palette)
# in winter. The desert keeps the tropical water. Everywhere but on a coast a far shore closes the horizon (water_shore.py). A coast in
# winter is a place of its own for the water sports: the open sea and its waves under the cold sky, with snowy islands.
WATER = {'cool': 'coast', 'cold': 'winter'}
WATER_OF_SETTING = {'coast': 'cool', 'countryside': 'cool', 'mountains': 'cool', 'winter': 'cold', 'winter_coast': 'cold', 'desert': None}
WATER_SETTINGS = list(WATER_OF_SETTING)
WATER_OF_SETTING.update({'city': 'cool', 'forest': 'cool', 'city_winter': 'cold', 'forest_winter': 'cold'})
WATER_MOTIFS = ['wakesurf', 'wakeboard', 'surf', 'kitesurf', 'windsurf', 'wingfoil', 'foil', 'sup', 'waterski', 'scull', 'kayak', 'sailing', 'open_water']


def water_colours(water, theme):
    """Tropical colour -> water-palette colour for the environment paints (sky, sun, sea)."""
    t, s = PAL[theme], pal(WATER[water], theme)
    m = {}
    for key in ('sky', 'sun', 'far') if theme == 'light' else ('sky', 'far'):
        for (_, ca, _), (_, cb, _) in zip(t[key], s[key]):
            m[ca.upper()] = cb.upper()
    for key in ('w1', 'w2', 'w3', 'w4'):
        m[t[key].upper()] = s[key].upper()
    return m


def env_solids(theme):
    """Solid paints that are environment: the near-sea bands (never the subject's accents)."""
    t = PAL[theme]
    return {t[k].upper() for k in ('w1', 'w2', 'w3', 'w4')}


def recolour(paint, theme, m):
    """The paint in the water palette, or None when it is not an environment paint or not there in this light.

    Environment = a vertical gradient whose stops are all sky, sun or sea colours (the sun shares its colours
    with the kite and wing accents, but those gradients run sideways or include other colours), or a solid sea band.
    """
    if paint is None:
        return None
    if paint[0] == 'outlined':
        return None
    if paint[0] == 'solid':
        c = paint[1].upper()
        if c in env_solids(theme) and c in m:
            return ('solid', m[c], paint[2])
        return None
    kind, x0, y0, x1, y1, stops = paint[:6]
    if kind != 'lin' or x0 != x1 or not all(c.upper() in m for _, c, _ in stops):
        return None
    return ('lin', x0, y0, x1, y1, [(o, m[c.upper()], a) for o, c, a in stops])
