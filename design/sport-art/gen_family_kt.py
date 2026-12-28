# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Writes SportArtFamilyData.kt: the family scenes of families.py (docs/ux-art.md §8).

Every family sport is built in every scene setting; its layers split into an environment and a foreground
(`FamScene.foreground()`). Each distinct environment and foreground is written once as a part, and every
(sport, setting) names its two parts, so the 5 identical snowy settings of a winter sport, or the one look of an
indoor sport, cost nothing extra.

    python3 gen_family_kt.py
"""
import os
import re

import families
import land
import places
from art import check_bottom_row, check_standing
from family_scene import APP_SETTINGS
from gen_local_kt import MOTIF as LOCAL_MOTIF
from out import KT_HELPERS, KT_IMPORTS, all_spans, kt_core, kt_layer, kt_part, layer_index, share
from sky import check_lights

# SPDX header of the generated file (REUSE, CONTRIBUTING.md "Licence headers"). The year is the year the
# file was first generated: it stays on every regeneration, never the current year or a range.
# REUSE-IgnoreStart
SPDX_HEADER = (
    "// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors\n"
    "// SPDX-License-Identifier: Apache-2.0\n\n"
)
# REUSE-IgnoreEnd

HERE = os.path.dirname(os.path.abspath(__file__))
KT_OUT = os.path.join(HERE, '../../android/app/src/generated/kotlin/io/github/saltboard/core/ui/art/SportArtFamilyData.kt')
# A coast in winter is a place of its own for the water sports only (settings.WATER_SETTINGS).
SETTING = {'tropical': ['Tropical'], 'coast': ['Coast'], 'countryside': ['Countryside'], 'winter': ['Winter', 'WinterCoast'],
           'mountains': ['Mountains'], 'desert': ['Desert'], **{k: [name] for k, name in places.NAME.items()}}


def layer_rows(layers):
    return tuple(row for row in (kt_layer(g, paints) for g, paints in layers) if row)


def half(sc, start, end):
    """The layers [start] to [end] of a scene (its environment or its foreground) and the parts painted there."""
    index = layer_index(sc, start, end)
    spans = all_spans(sc, end)
    rows = tuple(kt_part(p, index, spans) for p in sc.parts if p['layers'][0] in index)
    return layer_rows(sc.layers[start:end]), rows


def light_places(sc, end=None):
    """The places of the suns and the moon, without those of the clouds, before which a slope of the foreground may rise."""
    return {kind: spans for kind, spans in all_spans(sc, end).items() if isinstance(kind, str)}


def main():
    parts, part_names = {}, []

    def part_id(rows, what):
        if rows not in parts:
            parts[rows] = len(parts)
            part_names.append(what)
        return parts[rows]

    def halves(sc, key, k):
        """The numbers of the environment and the foreground of the scene [sc] of the sport [key] in the setting [k]."""
        assert sc.split is not None, key
        check_bottom_row(sc)
        check_standing(sc)
        check_lights(sc)
        # The environment is shared by several sports, so no foreground may hide its suns or moon.
        assert light_places(sc) == light_places(sc, sc.split), '%s: the foreground hides the light of the sky in %s' % (key, k)
        return (part_id(half(sc, 0, sc.split), 'environment of %s in %s' % (key, k)),
                part_id(half(sc, sc.split, len(sc.layers)), 'foreground of %s in %s' % (key, k)))

    motif_when, core_when = [], []
    for key, (fam, fn) in families.FAMILY.items():
        motif = families.MOTIF[key]
        groups = {}
        built = []
        for k in APP_SETTINGS + places.places_of(key):
            sc = fn(k)
            built.append(sc)
            env, fg = halves(sc, key, k)
            groups.setdefault((env, fg), []).append(k)
        items = list(groups.items())
        if len(items) == 1:
            (env, fg), _ = items[0]
            motif_when.append('        SportMotif.%s -> %d to %d' % (motif, env, fg))
        else:
            # the largest group becomes the else branch
            items.sort(key=lambda it: -len(it[1]))
            branches = []
            for (env, fg), ks in items[1:]:
                branches.append('            %s -> %d to %d' % (
                    ', '.join('SceneSetting.' + name for k in ks for name in SETTING[k]), env, fg))
            (env, fg), _ = items[0]
            branches.append('            else -> %d to %d' % (env, fg))
            motif_when.append('        SportMotif.%s -> when (setting) {\n%s\n        }' % (motif, '\n'.join(branches)))
        core_when.append('        SportMotif.%s -> %s' % (motif, kt_core(built)))
    for key, fn in land.LAND.items():
        # The other scenes of these sports are whole ones in SportArtData.kt and SportArtLocalData.kt.
        ids = [(k, halves(fn(k), key, k)) for k in places.places_of(key)]
        motif_when.append('        SportMotif.%s -> when (setting) {\n%s\n            else -> null\n        }' % (
            LOCAL_MOTIF[key], '\n'.join('            SceneSetting.%s -> %d to %d' % (places.NAME[k], *pair) for k, pair in ids)))
    names = {**LOCAL_MOTIF, **families.MOTIF}
    place_when = ['        SportMotif.%s -> setOf(%s)' % (names[key], ', '.join('SceneSetting.' + places.NAME[k] for k in places.places_of(key))) for key in places.SPORTS]
    part_when = '\n'.join('        %d -> part%d()' % (i, i) for i in range(len(parts)))
    fns = []
    for rows, i in parts.items():
        fns.append('/** Part %d: %s (%d layers). */\nprivate fun part%d() = SceneHalf(\n    listOf(\n%s\n    ),\n    listOf(\n%s\n    ),\n)\n' % (
            i, part_names[i], len(rows[0]), i, '\n'.join('        %s,' % r for r in rows[0]),
            '\n'.join('        %s,' % r for r in rows[1])))
    body = '''// GENERATED by design/sport-art/gen_family_kt.py - do not edit by hand.
// Family scenes (docs/ux-art.md §8): winter, board, racket, running, cycling and indoor sports in every scene setting.
@file:Suppress("ktlint", "FunctionName", "MaxLineLength", "LargeClass", "CyclomaticComplexMethod")

package io.github.saltboard.core.ui.art

%s

%s
/** The scene of a family sport in [setting], or of any sport on land in a place that the person chose (its environment, then its foreground); null for the others. */
internal fun familyScene(motif: SportMotif, setting: SceneSetting): ArtScene? {
    val (environment, foreground) = familyPartIds(motif, setting) ?: return null
    return familyPart(environment).with(familyPart(foreground))
}

/** The settings of the places that a person can choose for [motif]; empty for a sport that has none. */
internal fun scenePlaces(motif: SportMotif): Set<SceneSetting> = when (motif) {
%s
    else -> emptySet()
}

/** The core of a family sport's scene, the same in every setting; null for the other sports. */
internal fun familyCore(motif: SportMotif): SceneCore? = when (motif) {
%s
    else -> null
}

/** The family sports (the ones [familyScene] draws). */
internal val FAMILY_MOTIFS: Set<SportMotif> = setOf(%s)

private fun familyPartIds(motif: SportMotif, setting: SceneSetting): Pair<Int, Int>? = when (motif) {
%s
    else -> null
}

private fun familyPart(id: Int): SceneHalf = when (id) {
%s
    else -> error("No part $id")
}

''' % (KT_IMPORTS, KT_HELPERS, '\n'.join(place_when), '\n'.join(core_when), ', '.join('SportMotif.' + families.MOTIF[k] for k in families.FAMILY),
       '\n'.join(motif_when), part_when) + '\n'.join(fns)
    body = re.sub(r'0x([0-9A-F]{8})\b(?!L)', r'0x\1L', body)
    with open(KT_OUT, 'w') as f:
        f.write(SPDX_HEADER + body)
    share([os.path.join(os.path.dirname(KT_OUT), name) for name in ('SportArtData.kt', 'SportArtLocalData.kt', 'SportArtFamilyData.kt')])
    print('wrote', os.path.normpath(KT_OUT), len(body), 'bytes,', len(parts), 'parts')


if __name__ == '__main__':
    main()
