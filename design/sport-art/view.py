# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The camera of the courts and halls: a place in metres becomes a point of the scene, so that lines, nets, walls and lane ropes
have their true size and place, and everything runs to one horizon."""
import math

from shapely.geometry import Polygon

from art import HORIZON


class View:
    """A camera that looks level over a court. A place is (u, v, z) in metres from the figure's place on the floor: [u] to where the
    figure faces, [v] to its right hand and [z] up. The figure stands at the point ([x], [y]) of the scene, where a metre is
    [scale] units long, [far] metres from the camera; [turn]: how far its direction points away from the viewer, in degrees, 0 =
    straight to the right of the picture."""

    def __init__(self, x, y, scale, far, turn=0.0, horizon=HORIZON):
        self.x, self.y, self.scale, self.far, self.horizon = x, y, scale, far, horizon
        self.c, self.s = math.cos(math.radians(turn)), math.sin(math.radians(turn))

    def metre(self, u, v):
        """How long a metre is at a place, in units of the scene."""
        depth = self.far + u * self.s - v * self.c
        assert depth > 0.5, 'the place %.1f, %.1f is behind the camera' % (u, v)
        return self.scale * self.far / depth

    def at(self, u, v, z=0.0):
        k = self.metre(u, v)
        return (self.x + (u * self.c + v * self.s) * k, self.horizon + (self.y - self.horizon) * k / self.scale - z * k)

    def area(self, *places):
        return Polygon([self.at(*p) for p in places])

    def line(self, a, b, width=0.05, least=0.7):
        """A line between two places, [width] metres wide, and at least [least] units, so that a far one is still seen."""
        (ax, ay), (bx, by) = self.at(*a), self.at(*b)
        ln = math.hypot(bx - ax, by - ay)
        nx, ny = -(by - ay) / ln, (bx - ax) / ln
        ra, rb = [max(self.metre(p[0], p[1]) * width, least) / 2 for p in (a, b)]
        return Polygon([(ax + nx * ra, ay + ny * ra), (bx + nx * rb, by + ny * rb), (bx - nx * rb, by - ny * rb), (ax - nx * ra, ay - ny * ra)])
