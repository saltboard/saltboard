# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The rooms of the indoor sports, the same in every setting: the gym and the sports hall. Both are bright: large windows with the
light of the sky by day, lamps that are on at night. What is painted here is the environment of a scene."""
from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import PAL, VH, X0, X1, disc, lin, solid, stroke
from lamps import glow
from sky import stars

FLOOR_Y = 152  # where the floor meets the back wall
WINDOW = (60, 128)  # the top and the sill of the windows
PANE, APART = 58, 84  # the width of a window and from one to the next

# Colours as (light, dark) pairs. The dark walls are lit by lamps; the figure's light ink keeps 3:1 on them.
GYM = dict(wall=(('#FBF5EA', '#F1E4D2'), ('#474457', '#575058')), base=('#D9C7B0', '#3A3642'),
           floor=(('#A9C6CC', '#7FA6B1'), ('#48616D', '#33495A')), seam=('#8DB0B9', '#3B525F'))
HALL = dict(wall=(('#F4F7F7', '#DFE8EA'), ('#434E60', '#525866')), base=('#B9CBD1', '#343D4A'),
            floor=(('#EFD3A4', '#DDB377'), ('#6A513C', '#574333')), seam=('#CFA468', '#5F4938'))


def pair(colours, a=1.0, a_dark=None):
    """The light and the dark paint of a pair of colours."""
    return solid(colours[0], a), solid(colours[1], a if a_dark is None else a_dark)


def fade(colours, y0, y1):
    """The two gradients from row [y0] to row [y1] of a pair of colour pairs."""
    return [lin(0, y0, 0, y1, (0, top, 1), (1, low, 1)) for top, low in colours]


def check_ink(colours):
    """Fails generation when the ink of the figure has less than 3:1 on a (light, dark) pair of colours behind it."""
    def light(c):
        r, g, b = [(v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4) for v in [int(c[i:i + 2], 16) / 255 for i in (1, 3, 5)]]
        return 0.2126 * r + 0.7152 * g + 0.0722 * b

    for theme, colour in zip(('light', 'dark'), colours):
        a, b = sorted((light(PAL[theme]['ink']), light(colour)))
        assert (b + 0.05) / (a + 0.05) >= 3, 'the figure has %.1f:1 on %s' % ((b + 0.05) / (a + 0.05), colour)


def windows(sc, floor_y, top=WINDOW[0], sill=WINDOW[1], patches=True):
    """Tall windows with the sky of the style, the light that falls through them on the floor, and pendant lamps between them, which
    shine at night. The same places in every room, so that the shapes are shared; [patches]: whether their light falls on a floor."""
    bar, lamp = top + 0.36 * (sill - top), top + 14
    middles = [300 + APART * i for i in range(-4, 5)]
    frames = unary_union([box(m - PANE / 2 - 2, top - 2, m + PANE / 2 + 2, sill + 2) for m in middles])
    panes = unary_union([box(m - PANE / 2, top, m + PANE / 2, sill) for m in middles])
    with sc.part('Window', whole=frames):
        sc.add(frames, *pair(('#FFFFFF', '#A39C97')))
        sky = [PAL[t]['sky'] for t in ('light', 'dark')]
        sc.add(panes, *[lin(0, top - 30, 0, sill, *stops) for stops in sky])
        stars(sc, within=panes)
        # Trees far outside, so that the panes read as glass.
        crowns = unary_union([affinity.scale(Point(m + dx, sill + 3).buffer(1, quad_segs=6), w, h) for m in middles
                              for dx, w, h in ((-20, 13, 15), (0, 12, 10), (19, 14, 18))]).intersection(panes)
        sc.add(crowns, *pair(('#8FC7A6', '#1D3A48'), 0.75, 1))
        sc.add(unary_union([box(m - 0.8, top, m + 0.8, sill) for m in middles] + [box(m - PANE / 2, bar, m + PANE / 2, bar + 1.2) for m in middles]),
               *pair(('#FFFFFF', '#A39C97')))
        sc.add(unary_union([box(m - PANE / 2 - 4, sill + 2, m + PANE / 2 + 4, sill + 4.5) for m in middles]), *pair(('#E3D3BE', '#8B837F')))
        if patches:
            sun_on_floor(sc, middles, floor_y)
        lamps = [m + APART / 2 for m in middles[:-1]]
        with sc.only('dark'):
            for m in lamps:
                glow(sc, m, lamp, 40, '#FFE2A6', 0.6)
        with sc.only('light'), sc.exactly():
            sc.add(unary_union([box(m - 0.6, 0, m + 0.6, lamp) for m in lamps]), solid('#0B3550'))
            sc.add(unary_union([disc(m, lamp, 5.2) for m in lamps]), solid('#FFFDF6'))
    # At night a lamp that is cut by the edge of the image would be a bright splinter there: it goes, and only its light stays.
    for m in lamps:
        globe = disc(m, lamp, 5.2)
        with sc.only('dark'), sc.exactly(), sc.part('Scenery', whole=globe):
            sc.add(box(m - 0.6, 0, m + 0.6, lamp), solid('#1B2938'))
            sc.add(globe, solid('#FFEFC9'))


def sun_on_floor(sc, middles, floor_y):
    """The light that falls through the windows at [middles] by day."""
    light = unary_union([Polygon([(m + a, floor_y + 4), (m + a + 25, floor_y + 4), (m + a + 8, floor_y + 34), (m + a - 18, floor_y + 34)])
                         for m in middles for a in (-34, -5)])
    sc.add(light, *pair(('#FFF3DC', '#FFE2A6'), 0.38, 0.0))


def room(sc, colours):
    """A room with a back wall, a skirting board and a floor from row FLOOR_Y down, with `windows`."""
    for surface in ('wall', 'floor'):
        for pair_ in zip(*colours[surface]):
            check_ink(pair_)
    sc.add(box(X0, -2, X1, FLOOR_Y), *fade(colours['wall'], 20, FLOOR_Y))
    sc.add(box(X0, FLOOR_Y - 4, X1, FLOOR_Y), *pair(colours['base']))
    sc.add(box(X0, FLOOR_Y, X1, VH + 2), *fade(colours['floor'], FLOOR_Y, VH))
    windows(sc, FLOOR_Y)


def gym(sc):
    """The gym: warm walls and a blue-grey rubber floor."""
    room(sc, GYM)


def hall(sc):
    """The sports hall: pale walls and a light wooden floor."""
    room(sc, HALL)
    sc.add(unary_union([stroke([(X0, y), (X1, y)], w) for y, w in ((158, 0.4), (166, 0.5), (177, 0.6), (192, 0.7), (210, 0.8))]),
           *pair(HALL['seam'], 0.6))
