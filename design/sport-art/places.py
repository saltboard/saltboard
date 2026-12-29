# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The places that a person can choose for the image (docs/ux-art.md §7.8): a city, a forest and a park.

- The city is a riverside promenade with a calm skyline beyond the water. No building in it is a real one, and nothing is written on any.
- The forest is a clearing between tall trunks, conifers and broadleaved trees mixed, with far trees in the haze behind them.
- The park is a lawn with a pond and a small bridge between round trees.

Each has one environment, from the sky down to the ground at row GROUND, which all its sports share, so that it is in the data once. In
winter snow lies on the ground, the roofs and the boughs; the 'bare' palettes have bare trees and dull grass for the sports that need clear ground.
All leave the sky free over `settings.PASS`, where the sun and the moon stand."""
import random

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

import props
import settings
from art import HORIZON, VH, X0, X1, stroke
from figures import taper
from settings import DAY, PLACES, SEEN, SET, fill_below, g2, line
from sky import moon_glade, sun_glint
from snow import bare_shape, bare_tree, grove
from water_gear import curve, ribbon

GROUND = 150  # the row where the ground begins in every place

# ------------------------------------------------------------------ palettes
# Each is that of the countryside, or of the winter, with the colours of the place: far and near buildings (wall1 to wall3), their windows and
# the quay of the city; the three depths of trees and their trunks in the forest; the trees behind the lawn and the pond of the park.
CITY = {
    'light': dict(ground=g2('#E2DCCF', '#CBC3B3'), ground2='#BDB4A3', haze='#C3D3DD', wall1='#E8CDB0', wall2='#D9B79C', wall3='#B9C6CE',
                  pane='#8FA9B8', quay='#A9A79F', edge='#F1EDE3', railing='#6F8794', green='#86BC74', copse='#5FA562',
                  shore=[(0, '#4F9AAE', 1), (1, '#8CC6CB', 1)]),
    'dark': dict(ground=g2('#3A4260', '#2C3450'), ground2='#2A314C', haze='#26365F', wall1='#2D3357', wall2='#272D50', wall3='#222A4C',
                 pane='#FFD489', quay='#2F3A58', edge='#465074', railing='#404D76', green='#244A50', copse='#1F4A56',
                 shore=[(0, '#1B4263', 1), (1, '#28536F', 1)]),
}
FOREST = {
    'light': dict(ground=g2('#A8C47C', '#7FA45C'), ground2='#6E9150', far1='#CFE3CB', far2='#A9CDA2', far3='#86B783', prop='#3C7F63', prop2='#2C664F', bole='#8C6B4C', bole2='#6E523A', leaf='#5AA35C', leaf2='#3F8449', fir='#3C7F63', fir2='#2C664F',
                  fern='#5C9F52', glow='#FFF3C2'),
    'dark': dict(ground=g2('#2B4C58', '#1D3944'), ground2='#1B3540', far1='#23405F', far2='#1C3551', far3='#172D45', prop='#163A46', prop2='#102B37', bole='#33364F', bole2='#23263C', leaf='#1B4250', leaf2='#143341', fir='#163A46', fir2='#102B37',
                 fern='#1A3D48', glow='#9DB4DC'),
}
PARK = {
    'light': dict(far1='#C3DFBC', far2='#8FC387', far3='#6DAE6B', pond='#7CC3D0', bank='#5E9B52', wood='#A9794F', wood2='#7A5A3C', seat='#C98D54'),
    'dark': dict(far1='#23405F', far2='#1C3A52', far3='#183347', pond='#2B5A7C', bank='#1B3646', wood='#6A5C6E', wood2='#4B4054', seat='#86707C'),
}
SNOWY = {
    'city': {'light': dict(quay='#B7C2CD', green='#E8EFF6', edge='#FFFFFF', copse='#D3DEEA', shore=[(0, '#5A86A2', 1), (1, '#8FB9CF', 1)]), 'dark': dict(quay='#3B4C75', green='#354A79', edge='#45588A', copse='#40568A', shore=[(0, '#1E4163', 1), (1, '#28547F', 1)])},
    'forest': {'light': dict(far1='#DCE7F1', far2='#B9CDDD', far3='#8FAEBC', bole='#7C6656', bole2='#5F4D42', fir='#3E746C', fir2='#2D5C57', fern='#C9D7E6'),
               'dark': dict(far1='#30487A', far2='#263C69', far3='#1D3157', fern='#293C67')},
    'park': {'light': dict(far1='#DCE7F1', far2='#C3D2E1', far3='#A9BDD0', pond='#A9CFE0', bank='#C9D7E6'),
             'dark': dict(far1='#30487A', far2='#2A4171', far3='#233861', pond='#28547F', bank='#293C67', wood='#9C8794', wood2='#7A6A80', seat='#B79C9C')},
}
BARE = {'light': dict(far1='#D5DAD0', far2='#BDC3B6', far3='#A9AD9C', pond='#9CC4D2', bank='#A8A27F'),
        'dark': dict(far1='#2F4168', far2='#28395E', far3='#223150', pond='#28547F', bank='#2C334B')}
TWIG = {'light': '#6B5B50', 'dark': '#1B2740'}  # the bare trees of a snowy winter

for _name, _own in (('city', CITY), ('forest', FOREST), ('park', PARK)):
    SET[_name] = {t: {**SET['countryside'][t], **_own[t]} for t in ('light', 'dark')}
    SET[_name + '_winter'] = {t: {**SET['winter'][t], **{k: v for k, v in _own[t].items() if k not in ('ground', 'ground2')}, **SNOWY[_name][t], **({'prop': TWIG[t]} if _name != 'forest' else {})}
                              for t in ('light', 'dark')}
    DAY[_name + '_winter'] = DAY['winter']
for _name, _own in (('city', CITY), ('park', PARK)):
    SET[_name + '_bare'] = {t: {**SET['bare'][t], **_own[t], **(BARE[t] if _name == 'park' else dict(copse=SET['bare'][t]['prop2'], green=SET['bare'][t]['ground2']))} for t in ('light', 'dark')}
    DAY[_name + '_bare'] = DAY['bare']
settings.LABEL.update({name + season: 'a %s%s' % (name, words) for name in PLACES for season, words in (('', ''), ('_winter', ' under snow'), ('_bare', ' in a winter without snow'))})
DAY['city'] = dict(shore=[(0, '#4FA9C6', 1), (1, '#94D6DB', 1)])


# ------------------------------------------------------------------ the city
GAPS = ((174, 276), (394, 488))  # where the skyline is low: places for the sun, on land and over the water (`water_shore.SUN_GAPS`)
OPEN = (299, 324)  # low too, so that the raised blade of the kayak is seen against the sky
LANTERNS = (324, 373)  # the buildings here end under the lamps of the promenade
TOWERS = {284.6: 54, 373.8: 45}  # the tall buildings beside the lamps: place and height


def low(x, w=0.0):
    """Whether a building from [x] to [x] + [w] stands in a gap."""
    return any(a < x + w and x < b for a, b in GAPS)


def shaped(b):
    """The far building [b], as high as its place wants it."""
    x, w, h, form = b
    if x in TOWERS:
        return x, w, TOWERS[x], 'step'
    if x < OPEN[1] and x + w > OPEN[0]:
        return x, w, 4.2, 'flat'
    return x, w, min(h, 26) if LANTERNS[0] - 1 <= x + w and x < LANTERNS[1] else h, form


def blocks(seed, high, small, width, apart):
    """A row of buildings as (x, width, height, form): [high] ones, and [small] ones in the gaps. The form is flat, stepped, a gable or a hipped roof."""
    r = random.Random(seed)
    out, x = [], SEEN[0] - 10
    while x < SEEN[1] + 10:
        w = r.uniform(*width)
        h = r.uniform(*(small if low(x, w) else high))
        out.append((round(x, 1), round(w, 1), round(h, 1), r.choice(('gable', 'flat', 'flat') if low(x, w) else ('flat', 'flat', 'step', 'slant'))))
        x += w + (r.uniform(*apart) if r.random() < 0.4 else 0)
    return out


def building(x, w, h, form):
    """The outline of one building on the far bank."""
    y = HORIZON + 1
    top = HORIZON - h
    if form == 'gable':
        return Polygon([(x, y), (x, top + 2.6), (x + w / 2, top), (x + w, top + 2.6), (x + w, y)])
    if form == 'step':
        return unary_union([box(x, top + 7, x + w, y), box(x + 0.2 * w, top, x + 0.8 * w, y)])
    if form == 'slant':
        return Polygon([(x, y), (x, top + 5), (x + w, top), (x + w, y)])
    return box(x, top, x + w, y)


def panes(x, w, h, form, r, share):
    """The windows of a building in rows, the [share] of them that is seen."""
    out, rows = [], int((h - 9) / 5)
    n = max(1, int((w - 2) / 3.6))
    side = (w - (n - 1) * 3.6 - 1.5) / 2
    lowest = 5.5
    for i in range(rows):
        for j in range(n):
            px, py = x + side + 3.6 * j, HORIZON - lowest - 5 * i
            if form == 'step' and py - 2.4 < HORIZON - h + 8.5 and not x + 0.2 * w + 0.8 < px < x + 0.8 * w - 2.2:
                continue
            if r.random() < share:
                out.append(box(round(px, 1), round(py - 2.4, 1), round(px, 1) + 1.5, round(py, 1)))
    return out


def skyline(sc):
    """The buildings on the far bank: tall ones in the haze and nearer ones of three colours, with their windows, of which some are lit at night.
    In winter snow lies on their roofs."""
    far = [shaped(b) for b in blocks(3, (22, 58), (3, 4), (7, 14), (2, 9))]
    near = [(x, w, 5.6, 'flat') if x < OPEN[1] and x + w > OPEN[0] + 6 else (x, w, h, form) for x, w, h, form in blocks(8, (13, 27), (5.4, 6.8), (10, 18), (0, 5))]
    assert TOWERS.keys() <= {b[0] for b in far}, 'a tower has no building'
    base = box(X0, HORIZON - 2.4, X1, HORIZON + 1)
    hazy = unary_union([building(*b) for b in far] + [base])
    sc.addp(hazy, 'haze')
    r = random.Random(12)
    sc.gaps = GAPS
    lit = [p for b in far if b[2] > 12 and b[0] not in TOWERS for p in panes(*b, r, 0.30)]
    towers = [p for b in far if b[0] in TOWERS for p in panes(*b, r, 0.6)]
    shapes = [building(*b) for b in near]
    for i, key in enumerate(('wall1', 'wall2', 'wall3')):
        sc.addp(unary_union(shapes[i::3]), key)
    # What the near ones hide of the far windows is not there.
    front = unary_union(shapes).buffer(0.6)
    lit, towers = [[p for p in row if not p.intersects(front)] for row in (lit, towers)]
    assert len(towers) >= 8, 'the towers are dark'
    lit += [p for b in near if b[2] > 12 for p in panes(*b, r, 0.72)]
    with sc.only('light', 'day'):
        sc.addp(unary_union(lit + towers), 'pane', 0.55)
    with sc.only('dark'):
        sc.addp(unary_union([p for i, p in enumerate(lit) if i * 7 % 5 < 3] + towers), 'pane', 1, 0.85)
    if sc.snowy:
        caps = [g.difference(affinity.translate(g, 0, 1.5)) for g in shapes + [building(*b) for b in far]]
        sc.addp(unary_union(caps), 'snow', 0.95, 0.8)


def bank_trees(sc):
    """The trees along the far bank, over the wall of its quay."""
    r = random.Random(5)
    trees, x = [], SEEN[0]
    while x < SEEN[1]:
        h = r.uniform(4.5, 7.5) * (0.62 if low(x) else 1)
        trees.append(Point(round(x, 1), HORIZON - 0.42 * h).buffer(0.5 * h, quad_segs=3))
        x += h * r.uniform(0.7, 1.1) + (r.uniform(6, 22) if r.random() < 0.2 else 0)
    sc.addp(unary_union(trees), 'copse')
    sc.addp(box(X0, HORIZON - 0.8, X1, HORIZON + 2.2), 'quay')


def city(sc):
    """The river with the skyline beyond it and the promenade on this side, behind a railing."""
    skyline(sc)
    bank_trees(sc)
    sc.addg(box(X0, HORIZON + 2, X1, GROUND + 4), 'shore', HORIZON, GROUND)
    sun_glint(sc, sc.sun_x, GROUND - 4)
    moon_glade(sc, GROUND - 4)
    r = random.Random(4)
    ripples, x = [], SEEN[0]
    while x < SEEN[1]:
        w = r.uniform(10, 26)
        y = r.choice((131, 136, 141))
        ripples.append(stroke([(x, y), (x + w, y)], 0.9))
        x += w + r.uniform(4, 26)
    sc.addp(unary_union(ripples), 'foam', 0.45, 0.2)


def city_ground(sc):
    """The promenade: slabs of stone from the edge of the quay to the viewer, behind a railing."""
    sc.addg(box(X0, GROUND, X1, VH + 2), 'ground', GROUND, VH)
    sc.addp(box(X0, GROUND, X1, GROUND + 2.4), 'edge')
    sc.addp(box(X0, GROUND + 2.4, X1, GROUND + 3.4), 'ground2')
    sc.addp(box(X0, 160, X1, 167.4), 'green')  # the strip in which the trees of the street stand
    sc.addp(box(X0, 159.2, X1, 160.2).union(box(X0, 167.2, X1, 168.2)), 'edge')
    posts = [box(x - 0.6, GROUND - 9.6, x + 0.6, GROUND + 0.4) for x in range(SEEN[0], SEEN[1], 20)]
    rails = [box(X0, GROUND - y - 0.45, X1, GROUND - y + 0.45) for y in (9.4, 6.2, 3.0)]
    for g in (rails, posts):
        sc.addp(unary_union(g), 'railing')


# ------------------------------------------------------------------ the forest
def fir(x, y, h, w=0.2):
    """A far conifer: a slim outline with two shoulders."""
    return Polygon([(x - w * h, y), (x - 0.10 * h, y - 0.42 * h), (x - 0.135 * h, y - 0.40 * h), (x, y - h), (x + 0.135 * h, y - 0.40 * h), (x + 0.10 * h, y - 0.42 * h), (x + w * h, y)])


def leafy(x, y, h):
    """A far broadleaved tree: a crown of three lobes on a short trunk."""
    lobes = [Point(round(x + dx * h, 1), y - up * h).buffer(size * h, quad_segs=5 if size * h > 14 else 4 if size * h > 9 else 3) for dx, up, size in ((-0.15, 0.50, 0.23), (0.17, 0.46, 0.22), (0.01, 0.72, 0.27))]
    return unary_union(lobes + [box(x - 0.035 * h, y - 0.4 * h, x + 0.035 * h, y)])


CLEARING = (180, 246)  # where the trees are far and low, around `settings.PASS`


def wood(seed, foot, high, small, apart, clearings=(CLEARING,), firs=0.55):
    """A wall of trees with its foot at row [foot], [high] ones and [small] ones in the [clearings], conifers and broadleaved trees mixed."""
    r = random.Random(seed)
    trees, x = [fill_below(line(foot - 3, 1.2, 150, 0.4))], SEEN[0]
    while x < SEEN[1]:
        # The trees grow towards both sides of a clearing.
        away = min(1.0, min(max(a - x, x - b, 0) for a, b in clearings) / 30)
        h = r.uniform(*small) + (r.uniform(*high) - r.uniform(*small)) * away
        trees.append((fir if r.random() < firs else leafy)(round(x, 1), foot, round(h, 1)))
        x += h * r.uniform(*apart)
    return unary_union(trees).simplify(0.45)  # they are far


def haze(sc):
    """The haze between the farthest trees, down to the ground, so that no sky shows under them."""
    sc.addp(box(X0, HORIZON - 1, X1, GROUND), 'far1')


# The near trees: x, the row of the foot, the width of the trunk and whether it is a conifer. None stands behind a figure.
TRUNKS = ((-38, 162, 7, True), (8, 155, 6, False), (52, 164, 8, True), (98, 156, 6, False), (130, 154, 5, True), (160, 163, 7.5, False), (177, 154, 4.4, True), (347, 154, 5, True), (367, 163, 7.5, False),
          (389, 156, 5, True), (416, 165, 8, True), (446, 157, 6, False), (470, 155, 6, True), (512, 158, 7, False), (556, 155, 6, True), (602, 159, 7, False), (640, 156, 6, True))


BOUGHS = bare_shape(0, 72, 66)  # the bare crown of a tall broadleaved tree in winter, over x 0
CROWN = unary_union([Point(dx, dy).buffer(size, quad_segs=5) for dx, dy, size in ((-13, 58, 12), (11, 52, 14), (-6, 40, 16), (9, 70, 9), (-16, 73, 7), (4, 27, 13), (15, 36, 10), (-1, 62, 12))])


def tiers(w=7.5):
    """The crown of a tall conifer around x 0, over a bare trunk: boughs that hang down a little, narrow at the top."""
    out, top, half = [], 6.0, 1.05 * w
    for i in range(6):
        low_ = top + 15 + 0.6 * i
        out.append(Polygon([(0, top), (0.42 * half, top + 7), (half, low_), (0.55 * half, low_ - 1), (0.2 * half, low_ + 1.6), (-0.25 * half, low_ - 0.6), (-0.6 * half, low_ + 1.2),
                            (-half, low_ - 0.6), (-0.42 * half, top + 7)]))
        top, half = top + 10.4, half + 0.27 * w
    return out


def tall_trees(sc):
    """The tall trunks at the edge of the clearing, whose crowns begin high above the people: a post shows only the trunks and the lowest boughs. The
    crowns are the same shapes at each place, so that they are in the data once."""
    trunks = unary_union([g for i, (x, y, w, _) in enumerate(TRUNKS) for g in (
        taper((x, y), (x + (0.8 if i % 2 else -0.8), 22), w / 2, 0.28 * w).intersection(box(x - w, 0, x + w, y + 0.6)),
        Polygon([(x - 0.85 * w, y + 0.6), (x - 0.45 * w, y - 5), (x + 0.45 * w, y - 5), (x + 0.85 * w, y + 0.6)]))])
    sc.addp(trunks, 'bole')
    sc.addp(unary_union([box(x + 0.05 * w, 20, x + w, y + 1) for x, y, w, _ in TRUNKS]).intersection(trunks), 'bole2', 0.7)
    firs = tiers()
    conifer = [(unary_union(firs), 'fir'),
               # Each tier lies in the shade of the one above.
               (unary_union([below.intersection(affinity.translate(up, 0.6, 4.4)) for up, below in zip(firs, firs[1:])]), 'fir2')]
    if sc.snowy:
        lying = [below.difference(affinity.translate(below, 0, 2.6)).difference(up) for up, below in zip([Polygon()] + firs, firs)]
        conifer.append((unary_union(lying), 'snow'))
    broad = [(BOUGHS, 'bole')] if sc.cold else [(CROWN, 'leaf'), (CROWN.intersection(affinity.translate(CROWN, 6, 5)), 'leaf2')]
    for kind, crown in ((False, broad), (True, conifer)):
        for x in [x for x, _, _, fir_ in TRUNKS if fir_ == kind]:
            for g, key in crown:
                sc.addp(affinity.translate(g, x, 0), key)


def forest(sc):
    """Three walls of trees, one behind the other in the haze, and the tall trunks in front of them."""
    haze(sc)
    sc.addp(wood(2, 132, (44, 62), (12, 17), (0.24, 0.44)), 'far1')
    sc.addp(wood(6, 141, (40, 74), (14, 20), (0.26, 0.5)), 'far2')
    sc.addp(wood(9, 149, (26, 44), (8, 13), (0.3, 0.7), ((176, 250),)), 'far3')
    forest_floor(sc)
    tall_trees(sc)


def forest_floor(sc):
    """The floor of the forest behind a hem of ferns, with the light that falls through the trees and single ferns."""
    r = random.Random(3)
    ferns, x = [], SEEN[0]
    while x < SEEN[1]:
        w = r.uniform(5, 10)
        ferns.append(affinity.scale(Point(round(x, 1), GROUND + 1).buffer(1, quad_segs=3), w, r.uniform(3, 6.5)))
        x += w * r.uniform(0.9, 2.4)
    sc.addp(unary_union(ferns), 'fern')
    sc.addg(fill_below(line(GROUND, 1.2, 170, 0.5)), 'ground', GROUND - 4, VH)
    spots = [affinity.scale(Point(round(r.uniform(*SEEN)), round(r.uniform(155, 209))).buffer(1, quad_segs=3), r.uniform(9, 26), r.uniform(0.9, 2.0)) for _ in range(30)]
    if sc.snowy:
        sc.addp(unary_union(spots), 'ground2', 0.45, 0.5)
        return
    sc.addp(unary_union(spots), 'glow', 0.3, 0.07)
    tufts = [Polygon([(x + d, y), (x + d * 2.1, y - up), (x + d + 1.7, y)]) for x, y, up in ((round(r.uniform(*SEEN)), round(r.uniform(154, 167)), r.uniform(4, 7)) for _ in range(40))
             for d in (-3.4, -1.2, 1.0, 3.0)]
    sc.addp(unary_union(tufts), 'fern')


# ------------------------------------------------------------------ the park
def park(sc):
    """Two rows of round trees behind the lawn."""
    haze(sc)
    sc.addp(wood(4, 131, (30, 44), (9, 13), (0.26, 0.5), firs=0.22), 'far1')
    sc.addp(wood(7, 143, (24, 42), (13, 18), (0.36, 0.62), firs=0.1), 'far2')


def bridge(sc, x, y, half):
    """A small arched footbridge of wood over the pond, [half] to each side of [x], with its rails."""
    def arch(lift, w, d=0.0):
        return stroke([(x + half * i / 8, y - d - lift * (1 - (i / 8) ** 2)) for i in range(-8, 9)], w)

    sc.addp(unary_union([box(x + dx - 0.6, y - 5, x + dx + 0.6, y + 3.4) for dx in (-0.5 * half, 0.5 * half)]), 'wood2')
    posts = [box(x + half * i / 4 - 0.55, y - 12.5 - 6 * (1 - (i / 4) ** 2) + (2 if abs(i) == 4 else 0), x + half * i / 4 + 0.55, y - 6 * (1 - (i / 4) ** 2)) for i in range(-4, 5)]
    sc.addp(unary_union(posts + [arch(6, 1.2, 11), arch(6, 0.8, 6.5)]), 'wood')
    sc.addp(arch(6, 2.6), 'wood2')
    if sc.snowy:
        sc.addp(unary_union([arch(6, 1.0, 12), arch(6, 1.1, 1.6)]), 'snow')


def park_ground(sc):
    """The lawn with a pond, a small bridge over it and the path that winds across the bridge."""
    sc.addg(fill_below(line(GROUND - 8, 1.6, 170, 0.5)), 'ground', GROUND - 12, VH)
    sc.addp(unary_union([ribbon(curve([(384, 144), (352, 145.5), (324, 147), (298, 150), (272, 154.5), (246, 156)]), [1.2, 2.2, 3.2, 3.8]),
                         ribbon(curve([(204, 156), (176, 157), (140, 160), (70, 161), (SEEN[0], 157)]), [3.8, 4.2, 4.6])]), 'paving')
    sc.addp(affinity.translate(POND.buffer(1.5, quad_segs=4), 0, 0.4), 'bank')
    sc.addp(POND, 'pond')
    if not sc.snowy:  # under snow the pond is frozen, without ripples
        sc.addp(unary_union([stroke([(x, y), (x + w, y)], 0.8) for x, y, w in ((240, 159.4, 9), (221, 157.4, 8), (190, 156, 13), (184, 159.4, 10))]), 'foam', 0.6, 0.3)
    bridge(sc, *BRIDGE)


BRIDGE = (226, 157, 22)  # the middle of the bridge, the row of its ends and half its span
_SHORE = [(262, 159), (254, 155), (239, 153.4), (222, 154), (206, 152.6), (188, 154), (177, 157), (186, 160.6), (206, 162), (229, 161), (247, 162.4)]
POND = Polygon(curve(_SHORE + _SHORE[:1], 4)).buffer(0)
DRY = 3  # how far the foot of a tree and a bench are from the water at least


def on_grass(sc, half, foot):
    """Where the part painted last may stand: [half] to each side of its middle, and down to row [foot], it is clear of the pond and the bridge. The
    image moves it sideways only."""
    wet = POND.buffer(DRY).union(box(BRIDGE[0] - BRIDGE[2], BRIDGE[1] - 20, BRIDGE[0] + BRIDGE[2], BRIDGE[1] + 4).buffer(DRY))
    at = [x for x in range(*SEEN) if not box(x - half, foot - 14, x + half, foot + 0.5).intersects(wet)]
    ends = [x for x in at if x - 1 not in at], [x for x in at if x + 1 not in at]
    sc.parts[-1]['on'] = [list(span) for span in zip(*ends)]


def park_props(sc):
    """What stands on the lawn, in the order in which it takes the room of an image: a large tree, a bench and a small tree. A trunk or a bench is
    never in the pond or before the bridge (`on_grass`)."""
    for x, y, size in ((387, 164, 1.08), (None, None, None), (358, 160, 0.68)):
        if x is None:
            bench(sc, 330, 163)
            on_grass(sc, 12, 163)
            continue
        with sc.part('Prop', min_scale=props.MIN_SCALE):
            if sc.cold:
                grove(sc, bare_tree, (x, y, 78 * size))
            else:
                props.tree(sc, x, y, 1.15 * size)
        on_grass(sc, 4, y)


def bench(sc, x, y):
    """A park bench [x], seen from the front."""
    with sc.part('Prop'):
        sc.addp(unary_union([box(x + dx - 0.8, y - 5, x + dx + 0.8, y) for dx in (-9, 9)] + [box(x + dx - 0.6, y - 13, x + dx + 0.6, y - 5) for dx in (-9, 9)]), 'stone2')
        sc.addp(unary_union([box(x - 12, y - up - 2.2, x + 12, y - up) for up in (4.8, 8, 11)]), 'seat')
        if sc.snowy:
            sc.addp(box(x - 12, y - 14.4, x + 12, y - 13).union(box(x - 12, y - 7.8, x + 12, y - 6.8)), 'snow')


# ------------------------------------------------------------------ on the water
def shore(sc):
    """The far shore of a water in the place of [sc]: the skyline of the city, or the forest down to the water."""
    if sc.place == 'city':
        skyline(sc)
        bank_trees(sc)
        return
    sc.gaps = GAPS
    for seed, high, small, apart, key in ((2, (30, 46), (4.5, 7), (0.3, 0.55), 'far1'), (6, (18, 34), (4, 6.5), (0.3, 0.55), 'far2'), (9, (10, 20), (3, 5), (0.4, 0.8), 'far3')):
        trees = wood(seed, HORIZON - 0.5, high, small, apart, GAPS)
        sc.addp(trees.intersection(box(X0, 0, X1, HORIZON + 1)), key)
    sc.addp(box(X0, HORIZON - 0.6, X1, HORIZON + 1.4), 'fern')


# ------------------------------------------------------------------ what a place offers
ALL, BUILT, GREEN, WOODS = ('city', 'forest', 'park'), ('city', 'park'), ('forest', 'park'), ('forest',)
SHORES = ('city', 'forest')  # a water with the skyline or the forest on its far shore

# The places that make sense for each sport. The others have none: a hall, a piste and a steep slope of snow are places of their own, and the wave of
# the surfer needs the sea or its own river.
SPORTS = {**dict.fromkeys(('run', 'walk', 'bike', 'inline'), ALL), **dict.fromkeys(('gravel', 'xc_ski', 'xc_skate', 'snowshoe', 'ice_skate'), GREEN),
          **dict.fromkeys(('trail', 'hike', 'mtb', 'golf'), WOODS),
          **dict.fromkeys(('skate', 'scooter', 'track', 'tennis', 'padel', 'pickleball', 'basketball', 'football'), BUILT),
          **dict.fromkeys(('wakesurf', 'wakeboard', 'kitesurf', 'windsurf', 'wingfoil', 'foil', 'sup', 'waterski', 'scull', 'kayak', 'sailing', 'open_water'), SHORES)}
# Those that differ under snow: the courts are in the hall then, and nobody skates or plays golf on a snowy forest floor.
IN_SNOW = {**dict.fromkeys(('tennis', 'padel', 'pickleball', 'basketball', 'golf'), ()), 'inline': BUILT}
SNOW_ONLY = ('xc_ski', 'xc_skate', 'snowshoe', 'ice_skate')


def places_of(sport):
    """The settings of the places that [sport] has, those of the summer first."""
    all_ = SPORTS.get(sport, ())
    return [p for p in all_ if sport not in SNOW_ONLY] + [p + '_winter' for p in IN_SNOW.get(sport, all_)]


NAME = {'city': 'City', 'forest': 'Forest', 'park': 'Park', 'city_winter': 'CityWinter', 'forest_winter': 'ForestWinter', 'park_winter': 'ParkWinter'}  # in the app

BACKDROP = {'city': (city, city_ground), 'forest': (forest,), 'park': (park, park_ground)}


def env(sc):
    """The sky, the backdrop and the ground of the place of [sc]: the same for all its sports."""
    sc.sky_key = 'place ' + sc.place
    settings.sky(sc)
    for paint in BACKDROP[sc.place]:
        paint(sc)
    sc.split = len(sc.layers)
