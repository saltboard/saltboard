# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Writes SportArtLocalData.kt: the local scenes of docs/ux-art.md §7.

- Land sports: one full scene per (sport, setting) from settings.py.
- Water sports: per (sport, setting) only the paints of the environment layers that change (layer index -> light and dark
  paint), and per setting one far shore; the app joins them with the sport's scene, so no geometry is duplicated.
- The ground colours of every setting, for the contrast tests.
- The road and paving colours of every setting and the figure ink, for the contrast test of a person on the road.

    python3 gen_local_kt.py
"""
import os
import re

import land
import scenes
import settings
import water_shore
from art import FIGURE_ALPHA, PAL, check_bottom_row, check_standing, sun_spans
from out import kt_paint, kt_scene, path_d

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
         'windsurf': 'Windsurf', 'wingfoil': 'Wingfoil', 'foil': 'Foil', 'sup': 'Sup', 'waterski': 'Waterski', 'run': 'Run',
         'trail': 'Trail', 'walk': 'Walk', 'hike': 'Hike', 'open_water': 'OpenWater', 'bike': 'Bike',
         'strength': 'Strength', 'cardio': 'Cardio'}
SETTING = {'coast': 'Coast', 'countryside': 'Countryside', 'winter': 'Winter', 'mountains': 'Mountains',
           'desert': 'Desert'}
SETTING_ALL = dict(SETTING, tropical='Tropical')


def water_paints(motif, setting):
    """Layer index -> light and dark paint for every environment layer of the sport's scene that the water of [setting]
    recolours, in the order of the layers the Kotlin scene keeps (empty geometries are skipped there too)."""
    palette = settings.WATER_OF_SETTING[setting]
    if palette is None:
        return {}
    inland = water_shore.INLAND if setting in water_shore.SHORES else {}
    sc = inland.get(motif, scenes.SCENES[motif])()
    maps = {t: settings.water_colours(palette, t) for t in ('light', 'dark')}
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
        return water_shore.lake(motif, setting, paints)
    sc = scenes.SCENES[motif]()
    sc.layers = [(g, paints.get(i, p)) for i, (g, p) in enumerate(sc.layers)]
    return sc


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
            parts.append(kt_scene(sc, fn))
            land_when.append('        SportMotif.%s to SceneSetting.%s -> %s()' % (MOTIF[m], SETTING[k], fn))
    water_when, sun_when, shore_when, fns, suns = [], [], [], {}, {}
    for m in settings.WATER_MOTIFS:
        for k in settings.SETTINGS:
            sc = local_water(m, k)
            check_bottom_row(sc)
            check_standing(sc)
            if k in water_shore.SHORES:
                spans = ', '.join('SceneSpan(%df, %df)' % tuple(s) for s in sun_spans(sc))
                assert suns.setdefault(k, spans) == spans, '%s: other places for the sun in %s' % (m, k)
            rows = '\n'.join('        %d to (%s to %s),' % (i, kt_paint(p['light']), kt_paint(p['dark']))
                             for i, p in water_paints(m, k).items())
            if not rows:
                continue
            if rows not in fns:
                fns[rows] = 'water%s%s' % (MOTIF[m], SETTING[k])
                parts.append('/** %s on the water of %s: environment layer index -> (light, dark) paint. */\n'
                             'private fun %s(): Map<Int, Pair<ArtPaint, ArtPaint>> = mapOf(\n%s\n)\n'
                             % (MOTIF[m], settings.LABEL[k], fns[rows], rows))
            water_when.append('        SportMotif.%s to SceneSetting.%s -> %s()' % (MOTIF[m], SETTING[k], fns[rows]))
    for k in water_shore.SHORES:
        fn = 'shore%s' % SETTING[k]
        sun_when.append('    SceneSetting.%s -> listOf(%s)' % (SETTING[k], suns[k]))
        shore_when.append('    SceneSetting.%s -> %s()' % (SETTING[k], fn))
        parts.append('private fun %s(): List<ArtLayer> = listOf(\n%s\n)\n' % (fn, '\n'.join(
            '    L("%s", %s, %s),' % (path_d(g), kt_paint(p['light']), kt_paint(p['dark']))
            for g, p in water_shore.shore(k).layers if path_d(g))))
    grounds = []
    for k in settings.SETTINGS:
        for theme in ('light', 'dark'):
            p = settings.pal(k, theme)
            cols = [c for _, c, _ in p['ground']] + [p['ground2']]
            grounds.append('        SceneSetting.%s to %s -> listOf(%s)' % (
                SETTING[k], 'true' if theme == 'dark' else 'false', ', '.join(argb(c) for c in cols)))
    roads = []
    for k in ['tropical'] + settings.SETTINGS:
        for theme in ('light', 'dark'):
            p = settings.pal(k, theme)
            roads.append('        SceneSetting.%s to %s -> listOf(%s)' % (
                SETTING_ALL[k], 'true' if theme == 'dark' else 'false', ', '.join(argb(p[key]) for key in ('road', 'paving'))))
    inks = ['0x%02X%sL' % (round(FIGURE_ALPHA[t] * 255), PAL[t]['ink'].lstrip('#').upper()) for t in ('dark', 'light')]
    body = '''// GENERATED by design/sport-art/gen_local_kt.py - do not edit by hand.
// Local scenes (docs/ux-art.md §7): the land sports in each scene setting, the water palettes and the far shores.
@file:Suppress("ktlint", "FunctionName", "MaxLineLength", "LargeClass", "CyclomaticComplexMethod")

package io.github.saltboard.core.ui.art

private fun L(d: String, light: ArtPaint, dark: ArtPaint) = ArtLayer(d, light, dark)

private fun S(argb: Long) = ArtPaint.Solid(argb)

private fun G(x0: Float, y0: Float, x1: Float, y1: Float, vararg stops: Pair<Float, Long>) = ArtPaint.Linear(x0, y0, x1, y1, stops.toList())

/** The land scene of [motif] in [setting]; null for the tropical setting and for sports without local scenes. */
internal fun localLandScene(motif: SportMotif, setting: SceneSetting): ArtScene? = when (motif to setting) {
%s
    else -> null
}

/** The paints that the water of [setting] gives the environment layers of [motif]'s scene (layer index -> light, dark). */
internal fun waterPaints(motif: SportMotif, setting: SceneSetting): Map<Int, Pair<ArtPaint, ArtPaint>> = when (motif to setting) {
%s
    else -> emptyMap()
}

/** The far shore of the lakes of [setting]; empty where the water is an open sea. */
internal fun waterShore(setting: SceneSetting): List<ArtLayer> = when (setting) {
%s
    else -> emptyList()
}

/** Where a [waterShore] is painted among the layers of a water scene: after its sky, sun and far water. */
internal const val WATER_SHORE_AT = %d

/** The places of the sun over the [waterShore] of [setting], the same in every water scene (the generator checks it). */
internal fun waterShoreSun(setting: SceneSetting): List<SceneSpan> = when (setting) {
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

/** The scene ink a person is painted in, ARGB with its opacity: the contrast test lays it over the road. */
internal fun sceneFigureInk(dark: Boolean): Long = if (dark) %s else %s

''' % ('\n'.join(land_when), '\n'.join(water_when), '\n'.join(shore_when), water_shore.SHORE_AT,
       '\n'.join(sun_when), '\n'.join(grounds), '\n'.join(roads), inks[0], inks[1]) + '\n'.join(parts)
    body = re.sub(r'0x([0-9A-F]{8})\b(?!L)', r'0x\1L', body)
    with open(KT_OUT, 'w') as f:
        f.write(SPDX_HEADER + body)
    print('wrote', os.path.normpath(KT_OUT), len(body), 'bytes')


if __name__ == '__main__':
    main()
