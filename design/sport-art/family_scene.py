# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""What every family scene is built on (families.py): the scene with an environment and a foreground, and the environment of the
sports on land."""
import settings
from art import PAL, solid
from land import COLD, beside_both
from settings import LocalScene

APP_SETTINGS = ['tropical'] + settings.SETTINGS


class FamScene(LocalScene):
    """A family scene: paints resolve in `palette` (a settings.SET key); `setting` is the app's scene setting."""

    def __init__(self, name, setting, palette=None):
        super().__init__(name, palette or setting)
        self.app_setting = setting
        self.sky_key = 'family %s' % self.setting
        self.split = None

    def foreground(self):
        """Everything added from now on is the foreground (the subject and what it stands on)."""
        self.split = len(self.layers)

    def addt(self, g, key, a=1.0, a_dark=None):
        """A paint from the tropical palette whatever the scene's own palette (the Surf-mode twist)."""
        self.add(g, solid(PAL['light'][key], a), solid(PAL['dark'][key], a if a_dark is None else a_dark), solid(PAL['day'][key], a))


class IndoorScene(FamScene):
    """A scene in a gym, a hall or a pool: the same shapes and colours in every setting."""

    def __init__(self, name, setting):
        super().__init__(name, setting, 'tropical')


def land_env(sc, ground_y=150):
    """The setting's sky, backdrop, ground and side props."""
    settings.env(sc, ground_y)
    if sc.setting not in COLD:
        beside_land(sc)


def beside_land(sc):
    """The side props: a group of them, and a smaller one on the side of the sun. In winter a scene paints them after its road, on
    which their long shadows fall."""
    beside_both(sc, 196, 392, 164, 163)
