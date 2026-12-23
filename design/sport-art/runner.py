# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The runner of the running scenes: the figure, its shadow and its feet on the surface it runs on."""
from art import check_feet
from figures import foot_shape, ground_shadow, mirror, rider

# The runner's feet in units of a 46-unit-tall runner, relative to the ground point under the hips (front first).
RUNNER_ANKLES = ((5.8, -3.1), (-15.2, -5.1))
RUNNER_TOES = ((10.4, -2.7), (-14.7, -0.4))
RUNNER_BUILD = 0.8


def runner(x, y, h, facing=1):
    """A runner mid-stride, feet at the ground line y (x = under the hips), facing right (+1) or left: the body
    leaning 10 degrees forward, the front foot reaching ahead of the hips, the back foot pushing off with its toe on
    the ground, the arms bent and swinging opposite the legs. A lean build (0.8) with visible feet. Pose in units of
    a 46-unit-tall runner, scaled by h."""
    k = h / 46.0

    def P(dx, dy):
        return (x + dx * k, y + dy * k)

    g = rider(hip=P(0, -21.6), neck=P(2.6, -36.6), feet=[P(*a) for a in RUNNER_ANKLES],
              hands=(P(12.9, -32.9), P(-5.3, -23.3)), h=h, knee_bend=(-1, -1), elbow_bend=(1, 1), head_tilt=4,
              build=RUNNER_BUILD, toes=[P(*t) for t in RUNNER_TOES])
    return mirror(g, x, facing)


def runner_feet(x, y, h, facing=1):
    """The two foot shapes (front first) of a `runner` with the same arguments, for `art.check_feet`."""
    k = h / 46.0
    return [mirror(foot_shape((x + a[0] * k, y + a[1] * k), (x + t[0] * k, y + t[1] * k), h, RUNNER_BUILD), x, facing)
            for a, t in zip(RUNNER_ANKLES, RUNNER_TOES)]


def add_runner(sc, surface, x, y, h, facing=1):
    """Paints a `runner` with its shadow on [sc], with both feet on [surface] (`art.check_feet`)."""
    check_feet(sc, surface, runner_feet(x, y, h, facing))
    sc.shadow(runner_shadow(x, y, h, facing))
    sc.figure(runner(x, y, h, facing))


def runner_shadow(x, y, h, facing=1):
    """The small flat shadow under a `runner` with the same arguments: an ellipse on the ground line."""
    k = h / 46.0
    return ground_shadow(x - 2.0 * k * facing, y + 0.4 * k, 10.0 * k, 1.4 * k)
