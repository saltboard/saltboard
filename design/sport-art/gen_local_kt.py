# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Writes SportArtLocalData.kt: the local scenes of docs/ux-art.md §7.

- Land sports: one full scene per (sport, setting) from settings.py.
- Water sports: per (sport, setting) only the paints of the environment layers that change (layer index -> its paint in
  each light), and per setting one far shore; the app joins them with the sport's scene, so no geometry is duplicated.
- The ground colours of every setting, for the contrast tests.
- The road and paving colours of every setting and the figure ink, for the contrast test of a person on the road.

    python3 gen_local_kt.py
"""
import functools
import os
import re

import land
import places
import scenes
import settings
import water_shore
from art import PAL, THEMES, check_bottom_row, check_standing, cloud_spans
from out import KT_HELPERS, KT_IMPORTS, all_spans, kt_layer, kt_paint, kt_scene, kt_spans, path_d
from sky import CLOUDS, check_lights, cloud

# SPDX header of the generated file (REUSE, CONTRIBUTING.md "Licence headers"). The year is the year the
# file was first generated: it stays on every regeneration, never the current year or a range.
# REUSE-IgnoreStart
SPDX_HEADER = (
    "// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors\n"
    "// SPDX-License-Identifier: Apache-2.0\n\n"
)
# REUSE-IgnoreEnd

HERE = os.path.dirname(os.path.abspath(__file__))
KT_OUT = os.path.join(HERE, '../../android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/SportArtLocalData.kt')

MOTIF = {'wakesurf': 'Wakesurf', 'wakeboard': 'Wakeboard', 'surf': 'Surf', 'kitesurf': 'Kitesurf',
         'windsurf': 'Windsurf', 'wingfoil': 'Wingfoil', 'foil': 'Foil', 'sup': 'Sup', 'waterski': 'Waterski',
         'scull': 'Scull', 'kayak': 'Kayak', 'sailing': 'Sailing', 'run': 'Run',
         'trail': 'Trail', 'walk': 'Walk', 'hike': 'Hike', 'open_water': 'OpenWater', 'bike': 'Bike'}
SETTING = {'coast': 'Coast', 'countryside': 'Countryside', 'winter': 'Winter', 'mountains': 'Mountains',
           'desert': 'Desert'}
SETTING_ALL = dict(SETTING, tropical='Tropical', winter_coast='WinterCoast', **places.NAME)
LAND_OF = dict({k: k for k in SETTING_ALL}, winter_coast='winter')  # a coast in winter is a place of its own for the water sports only


def water_paints(motif, setting):
    """Layer index -> its paints for every environment layer of the sport's scene that the water of [setting]
    recolours, in the order of the layers the Kotlin scene keeps (empty geometries are skipped there too)."""
    palette = settings.WATER_OF_SETTING[setting]
    if palette is None:
        return {}
    inland = water_shore.INLAND if setting in water_shore.LAKES else {}
    sc = inland.get(motif, scenes.SCENES[motif])()
    maps = {t: settings.water_colours(palette, t) for t in THEMES}
    out = {}
    for i, (g, paints) in enumerate(sc.layers):
        assert path_d(g), '%s: layer %d is empty' % (sc.name, i)
        new = {t: settings.recolour(paints[t], t, maps[t]) or paints[t] for t in maps}
        if new != paints:
            out[i] = new
    return out


def local_water(motif, setting):
    """The scene of a water sport in [setting], as the app joins it."""
    paints = water_paints(motif, setting)
    if setting in water_shore.SHORES:
        return water_shore.with_shore(motif, setting, paints)
    sc = scenes.SCENES[motif]()
    sc.layers = [(g, paints.get(i, p)) for i, (g, p) in enumerate(sc.layers)]
    return sc


def common(own, free):
    """What two lists of places have in common."""
    return [[max(a, c), min(b, d)] for a, b in own for c, d in free if max(a, c) <= min(b, d)]


def shore_places(setting):
    """Kind -> the places that the far shore of [setting] leaves free for a light of the sky, and for all the clouds."""
    sc = water_shore.with_shore('foil', setting, {})
    spans = {kind: free for kind, free in all_spans(sc).items() if isinstance(kind, str)}
    first = next(p for p in sc.parts if p['kind'] == 'Cloud')
    # Each sport has clouds of its own (sky.CLOUDS); these places suit all of them.
    every = [dict(first, shape=g, box=g.bounds) for at in {at for row in CLOUDS for at in row} for g in (cloud(*at),)]
    return dict(spans, Cloud=functools.reduce(common, [cloud_spans(sc, part) for part in every]))


def argb(c):
    return '0xFF%sL' % c.lstrip('#').upper()


def main():
    parts = []
    land_when = []
    for m in land.LAND:
        for k in settings.SETTINGS:
            fn = 'local%s%s' % (MOTIF[m], SETTING[k])
            sc = land.LAND[m](k)
            check_bottom_row(sc)
            check_standing(sc)
            check_lights(sc)
            parts.append(kt_scene(sc, fn))
            land_when += ['        SportMotif.%s to SceneSetting.%s -> %s()' % (MOTIF[m], SETTING_ALL[app], fn)
                          for app, of in LAND_OF.items() if of == k]
    water_when, sun_when, shore_when, fns, suns = [], [], [], {}, {}
    for m in settings.WATER_MOTIFS:
        for k in settings.WATER_SETTINGS + [p for p in places.places_of(m)]:
            sc = local_water(m, k)
            check_bottom_row(sc)
            check_standing(sc)
            check_lights(sc)
            if k in water_shore.SHORES:
                # The app gives the lights of the sky and the clouds the places that both the sport's water and the land leave free.
                free = suns.setdefault(k, shore_places(k))
                inland = water_shore.INLAND if k in water_shore.LAKES else {}
                own = all_spans(inland.get(m, scenes.SCENES[m])())
                for kind, spans in all_spans(sc).items():
                    cloud = not isinstance(kind, str)
                    both = common(own[kind], free['Cloud' if cloud else kind])
                    assert (both or cloud) and all(any(a <= c and d <= b for a, b in spans) for c, d in both), '%s in %s: the %s has the places %s, not %s' % (
                        m, k, kind, spans, both)
            rows = '\n'.join('        %d to P(%s),' % (i, ', '.join(kt_paint(p[t]) for t in THEMES))
                             for i, p in water_paints(m, k).items())
            if not rows:
                continue
            if rows not in fns:
                fns[rows] = 'water%s%s' % (MOTIF[m], SETTING_ALL[k])
                parts.append('/** %s on the water of %s: environment layer index -> its paints. */\n'
                             'private fun %s(): Map<Int, ArtPaints> = mapOf(\n%s\n)\n'
                             % (MOTIF[m], settings.LABEL[k], fns[rows], rows))
            water_when.append('        SportMotif.%s to SceneSetting.%s -> %s()' % (MOTIF[m], SETTING_ALL[k], fns[rows]))
    for k in water_shore.SHORES:
        fn = 'shore%s' % SETTING_ALL[k]
        sun_when += ['    SceneSetting.%s to ScenePartKind.%s -> listOf(%s)' % (SETTING_ALL[k], kind, kt_spans(s)) for kind, s in suns[k].items()]
        shore_when.append('    SceneSetting.%s -> %s()' % (SETTING_ALL[k], fn))
        parts.append('private fun %s(): List<ArtLayer> = listOf(\n%s\n)\n' % (fn, '\n'.join(
            '    %s,' % row for row in (kt_layer(g, p) for g, p in water_shore.shore(k).layers) if row)))
    (shore_at,) = {scene().shore_at for scene in (*water_shore.water.WATER_SCENES.values(), *water_shore.INLAND.values())}
    grounds = []
    for k in settings.WATER_SETTINGS + list(places.NAME):
        for theme in ('light', 'dark'):
            p = settings.pal(LAND_OF[k], theme)
            cols = [c for _, c, _ in p['ground']] + [p['ground2']]
            grounds.append('        SceneSetting.%s to %s -> listOf(%s)' % (
                SETTING_ALL[k], 'true' if theme == 'dark' else 'false', ', '.join(argb(c) for c in cols)))
    roads = []
    for k in SETTING_ALL:
        for theme in ('light', 'dark'):
            p = settings.pal(LAND_OF[k], theme)
            # Small wheels take the clear path of the bare winter (families.on_wheels).
            colours = [p['road'], p['paving']] + ([settings.pal(settings.clear(LAND_OF[k]), theme)['paving']] if settings.clear(LAND_OF[k]) in settings.SET else [])
            roads.append('        SceneSetting.%s to %s -> listOf(%s)' % (
                SETTING_ALL[k], 'true' if theme == 'dark' else 'false', ', '.join(map(argb, colours))))
    inks = [argb(PAL[t]['ink']) for t in ('dark', 'light')]
    body = '''// GENERATED by design/sport-art/gen_local_kt.py - do not edit by hand.
// Local scenes (docs/ux-art.md §7): the land sports in each scene setting, the water palettes and the far shores.
@file:Suppress("ktlint", "FunctionName", "MaxLineLength", "LargeClass", "CyclomaticComplexMethod")

package io.github.saltboard.core.ui.art

%s

%s
private fun P(light: ArtPaint?, day: ArtPaint?, dark: ArtPaint?) = ArtPaints(light, day, dark)

/** The land scene of [motif] in [setting]; null for the tropical setting and for sports without local scenes. */
internal fun localLandScene(motif: SportMotif, setting: SceneSetting): ArtScene? = when (motif to setting) {
%s
    else -> null
}

/** The paints that the water of [setting] gives the environment layers of [motif]'s scene (by layer index). */
internal fun waterPaints(motif: SportMotif, setting: SceneSetting): Map<Int, ArtPaints> = when (motif to setting) {
%s
    else -> emptyMap()
}

/** The land in the distance behind the water of [setting]; empty where nothing but the sea is seen. */
internal fun waterShore(setting: SceneSetting): List<ArtLayer> = when (setting) {
%s
    else -> emptyList()
}

/** Where a [waterShore] is painted among the layers of a water scene: after its sky with the lights and its far water. */
internal const val WATER_SHORE_AT = %d

/** The places over the [waterShore] of [setting] where the land leaves a light of the sky or a cloud ([kind]) whole. */
internal fun waterShoreFree(setting: SceneSetting, kind: ScenePartKind): List<SceneSpan> = when (setting to kind) {
%s
    else -> emptyList()
}

/** The ground colours of [setting] (gradient stops, then the shade), opaque ARGB: the contrast tests read them. */
internal fun sceneGroundColors(setting: SceneSetting, dark: Boolean): List<Long> = when (setting to dark) {
%s
    else -> emptyList()
}

/** The colours of the road and of the paved path in [setting], opaque ARGB: the contrast test reads them. */
internal fun sceneRoadColors(setting: SceneSetting, dark: Boolean): List<Long> = when (setting to dark) {
%s
    else -> error("No road for $setting")
}

/** The scene ink a person is painted in, opaque ARGB: the contrast tests lay it over the road and the snow. */
internal fun sceneFigureInk(dark: Boolean): Long = if (dark) %s else %s

''' % (KT_IMPORTS, KT_HELPERS, '\n'.join(land_when), '\n'.join(water_when), '\n'.join(shore_when), shore_at,
       '\n'.join(sun_when), '\n'.join(grounds), '\n'.join(roads), inks[0], inks[1]) + '\n'.join(parts)
    body = re.sub(r'0x([0-9A-F]{8})\b(?!L)', r'0x\1L', body)
    with open(KT_OUT, 'w') as f:
        f.write(SPDX_HEADER + body)
    print('wrote', os.path.normpath(KT_OUT), len(body), 'bytes')


if __name__ == '__main__':
    main()
