# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The light that people bring into the night (docs/ux-art.md 7.7): street lamps along a paved path, floodlights over a court or a
track, a headlamp in the forest and the lights of a bike. They are painted at night only (`Scene.only`).

Lamps light the ground softly: the figure and its gear keep 3:1 on every pool of light (`NightSceneTest`)."""
import contextlib
import math

from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

from art import X0, X1, rad, solid, stroke

SPILL = 0.16  # how strong the light of a floodlight is on the ground
LOWEST = 212  # no light reaches the scene's bottom row (`art.check_bottom_row`)

BULB, WARM, WHITE = '#FFF0C9', '#FFCB7D', '#E9F1FF'  # the lamp itself, the light of a street lamp, that of floodlights and headlamps
POST, POST_LIT = '#58658C', '#8F9BC0'


def oval(x, y, rx, ry, segments=10):
    return affinity.scale(Point(x, y).buffer(1, quad_segs=segments), rx, ry)


def pool(sc, x, y, rx, ry, colour=WARM, a=0.2):
    """A pool of light on the ground around (x, y), brightest in its middle."""
    sc.add(oval(x, y, rx, ry), rad(x, y, rx, ry, (0, colour, a), (0.55, colour, 0.6 * a), (1, colour, 0)))


def glow(sc, x, y, r, colour=WARM, a=0.55):
    """The light around a lamp."""
    sc.add(oval(x, y, r, r, 8), rad(x, y, r, r, (0, colour, a), (0.3, colour, 0.36 * a), (1, colour, 0)))


def cone(sc, x, y, tx, ty, spread, a, colour=WHITE):
    """The light in the air from a lamp at (x, y) towards (tx, ty). It fades along its way and towards its sides, which open by [spread]
    degrees each, so it has no edge that one could see: it is dark before the shape ends."""
    reach, way = math.hypot(tx - x, ty - y), math.atan2(ty - y, tx - x)
    side = math.tan(math.radians(spread))

    def at(along, across):
        return (x + math.cos(way) * along - math.sin(way) * across, y + math.sin(way) * along + math.cos(way) * across)

    end = 1.02 * reach
    sc.add(Polygon([at(0, -0.6), at(end, -0.6 - end * side), at(end, 0.6 + end * side), at(0, 0.6)]).intersection(box(X0, 0, X1, LOWEST)),
           rad(x, y, reach, 0.72 * reach * side, (0, colour, a), (0.5, colour, 0.52 * a), (1, colour, 0), turn=math.degrees(way)))


def street_lamp(sc, x, y, h=92):
    """A lamp [h] high whose foot stands at (x, y) on the far side of a path, with its light on the path."""
    head = y - h
    post = unary_union([box(x - 0.75, head + 2, x + 0.75, y), box(x - 1.5, y - 7, x + 1.5, y)])
    cap = Polygon([(x - 6.2, head + 1.6), (x - 3.4, head - 1.4), (x + 3.4, head - 1.4), (x + 6.2, head + 1.6)]).buffer(0.4)
    with sc.only('dark'), sc.part('Lamp', whole=post.union(cap)):
        pool(sc, x, y + 7, 40, 7.6)
        cone(sc, x, head + 3, x, y + 7, 19, 0.27, WARM)
        glow(sc, x, head + 3, 26)
        sc.add(post, solid(POST))
        sc.add(cap, solid(POST_LIT))
        sc.add(box(x - 4.6, head + 2, x + 4.6, head + 4.4).buffer(0.5), solid(BULB))


def floodlight(sc, x, y, h, to):
    """A mast [h] high behind a court, its foot at (x, y), whose lamps look down to the side [to] (1 = right) of the picture. Its
    pool of light on the ground goes with the mast where an image has no room for it."""
    head = y - h
    rows = [(x + to * dx, head + dy) for dy in (0, 4.8) for dx in (-5.4, 0, 5.4)]
    mast = Polygon([(x - 1.3, y), (x - 0.7, head), (x + 0.7, head), (x + 1.3, y)])
    frame = unary_union([box(x - 7.6, head + dy - 0.7, x + 7.6, head + dy + 0.7) for dy in (0, 4.8)] + [box(px - 0.5, head, px + 0.5, head + 4.8) for px in (x - 5.4, x + 5.4)])
    with sc.only('dark'), sc.part('Lamp', whole=mast.union(frame.buffer(1.5))):
        pool(sc, x + to * 42, y + 26, 48, 15, WHITE, SPILL)
        cone(sc, x, head + 2.4, x + to * 38, y + 10, 21, 0.28)
        glow(sc, x, head + 2.2, 30, WHITE)
        sc.add(mast, solid(POST))
        sc.add(frame, solid(POST))
        sc.add(unary_union([Point(p).buffer(1.9, quad_segs=5) for p in rows]), solid('#FFFBEA'))


def beam(sc, x, y, ahead, ground, facing=1, slope=0.0):
    """The soft cone of a lamp at (x, y) that shines down the way: it meets the ground, at row [ground] under the lamp, [ahead] units in
    front, where its pool of light lies over its end. [slope]: how many units the ground climbs over one unit forward. Painted before the
    figure."""
    tx, ty = x + facing * ahead, ground - slope * ahead
    turn = -facing * math.degrees(math.atan(slope))
    rx, ry = 0.56 * ahead, 0.13 * ahead
    with sc.only('dark'):
        cone(sc, x, y, tx + (tx - x) * 0.08, ty + (ty - y) * 0.08, 17, 0.42)
        sc.add(affinity.rotate(oval(tx, ty, rx, ry), turn, origin=(tx, ty)), rad(tx, ty, rx, ry, (0, WHITE, 0.3), (0.5, WHITE, 0.17), (1, WHITE, 0), turn=turn))


def spark(sc, x, y, r, colour=BULB):
    """A small lamp and its glow. Painted after the figure."""
    with sc.only('dark'), sc.finely():
        glow(sc, x, y, r * 4.5, colour, 0.9)
        sc.add(Point(x, y).buffer(r, quad_segs=4), solid(colour))


@contextlib.contextmanager
def headlamp(sc, body, h, ground, slope=0.0, ahead=1.35, spare=False):
    """A person of height [h] with a lamp on the forehead, who faces right: its cone lies behind all that is painted inside the block, the
    lamp in front of it. [ground] and [slope]: see `beam`. [spare]: only for an image that has no room for a street lamp or the moon."""
    x, y = body.head[0] + 0.062 * h, body.head[1] - 0.026 * h
    band = stroke([(body.head[0] - 0.055 * h, y - 0.004 * h), (x, y)], 0.022 * h)

    def light():
        return sc.part('Headlamp', whole=band) if spare else contextlib.nullcontext()

    with light():
        beam(sc, x, y, ahead * h, ground, slope=slope)
    yield
    with light():
        with sc.only('dark'), sc.finely():
            sc.add(band, solid('#2A3357'))
        spark(sc, x, y, 0.026 * h)
