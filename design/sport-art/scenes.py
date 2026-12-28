# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The tropical scene of every sport that is not a family sport: the water sports of water.py and the land sports of land.py."""
from functools import partial

from land import LAND
from water import WATER_SCENES

SCENES = {**WATER_SCENES, **{sport: partial(scene, 'tropical') for sport, scene in LAND.items()}}
