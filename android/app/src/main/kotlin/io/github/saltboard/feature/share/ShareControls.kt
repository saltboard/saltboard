// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import io.github.saltboard.R
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.components.ChoiceChip
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import kotlin.math.roundToInt

/** "Story 9:16 | Post 4:5": the [labels] of [ShareFormat], in its order. */
@Composable
internal fun FormatChoice(
    labels: List<String>,
    selected: ShareFormat,
    onSelect: (ShareFormat) -> Unit,
) = ConnectedChoiceRow(
    options = ShareFormat.entries,
    selected = selected,
    label = { labels[it.ordinal] },
    onSelect = onSelect,
    wraps = true,
)

/** What is under the route: the map, only the route, or neither. */
@Composable
internal fun MapChoice(selected: ShareMapMode, onSelect: (ShareMapMode) -> Unit) =
    ConnectedChoiceRow(
        options = ShareMapMode.entries,
        selected = selected,
        label = { stringResource(it.labelRes()) },
        onSelect = onSelect,
        wraps = true,
    )

private fun ShareMapMode.labelRes(): Int = when (this) {
    ShareMapMode.Map -> R.string.share_map_map
    ShareMapMode.RouteOnly -> R.string.share_map_route
    ShareMapMode.None -> R.string.share_map_none
}

/**
 * "Save image" and the wider "Share…" side by side while every word of their labels fits its
 * button; otherwise (a long word at a large font) one under the other, each as wide as both.
 */
@Composable
internal fun ExportButtons(
    enabled: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) = Layout(
    content = {
        OutlinedButton(
            onSave,
            enabled = enabled,
            shapes = saltboardButtonShapes(),
            colors = saveColors(),
            border = saveBorder(enabled),
        ) {
            Text(stringResource(R.string.share_save), textAlign = TextAlign.Center)
        }
        Button(onShare, enabled = enabled, shapes = saltboardButtonShapes()) {
            Text(stringResource(R.string.share_share), textAlign = TextAlign.Center)
        }
    },
    modifier = modifier.fillMaxWidth(),
) { buttons, constraints ->
    val width = constraints.maxWidth
    val gap = SaltboardSpacing.s.roundToPx()
    val saveWidth = ((width - gap) / (1 + SHARE_TO_SAVE)).roundToInt()
    val shares = listOf(saveWidth, width - gap - saveWidth)
    // The least width of a button is that of the longest word of its label.
    val beside = buttons.zip(shares).all { (button, share) ->
        button.minIntrinsicWidth(Constraints.Infinity) <= share
    }
    val placed = buttons.zip(shares).map { (button, share) ->
        button.measure(Constraints.fixedWidth(if (beside) share else width))
    }
    val between = SaltboardSpacing.xs.roundToPx()
    val height = if (beside) placed.maxOf { it.height } else placed.sumOf { it.height } + between
    layout(width, height) {
        val (save, share) = placed
        save.placeRelative(0, 0)
        if (beside) {
            share.placeRelative(saveWidth + gap, 0)
        } else {
            share.placeRelative(0, save.height + between)
        }
    }
}

/**
 * The label of "Save image". On a translucent bar it needs the strength of a subtitle there, which
 * reads over every content (android/docs/translucent-bars.md §3).
 */
@Composable
private fun saveColors(): ButtonColors = if (LocalSaltboardLook.current.isTranslucentBars) {
    ButtonDefaults.outlinedButtonColors(
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
} else {
    ButtonDefaults.outlinedButtonColors()
}

/**
 * The outline of "Save image". On a translucent bar it is the full `outline`: the quieter one of a
 * button on a plain page would vanish over some content.
 */
@Composable
private fun saveBorder(enabled: Boolean): BorderStroke {
    val standard = ButtonDefaults.outlinedButtonBorder(enabled)
    if (!enabled || !LocalSaltboardLook.current.isTranslucentBars) return standard
    return BorderStroke(standard.width, MaterialTheme.colorScheme.outline)
}

/** How much wider "Share…" is than "Save image" beside it. */
private const val SHARE_TO_SAVE = 1.4f

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = SaltboardSpacing.xs),
    )
}

/** Where a scene is set, as a phrase for the Surf mode hint ("snow", "the mountains"). */
internal fun sceneSettingLabel(setting: SceneSetting): Int = when (setting) {
    SceneSetting.Tropical -> R.string.scene_setting_tropical

    SceneSetting.Coast -> R.string.scene_setting_coast

    SceneSetting.Countryside -> R.string.scene_setting_countryside

    SceneSetting.Winter, SceneSetting.WinterCoast -> R.string.scene_setting_winter

    SceneSetting.Mountains -> R.string.scene_setting_mountains

    SceneSetting.Desert -> R.string.scene_setting_desert

    // Only a person chooses these (PlaceChoice); the hint names what the app works out.
    SceneSetting.City, SceneSetting.Forest, SceneSetting.Park -> R.string.scene_setting_countryside

    SceneSetting.CityWinter, SceneSetting.ForestWinter, SceneSetting.ParkWinter ->
        R.string.scene_setting_winter
}

/**
 * "Automatic | City | Forest | Park": the scene follows the activity ([selected] null) or is a
 * place that the person chooses, one of the [places] that the sport has.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaceChoice(
    places: List<ScenePlace>,
    selected: ScenePlace?,
    onSelect: (ScenePlace?) -> Unit,
) = FlowRow(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
    (listOf(null) + places).forEach { place ->
        ChoiceChip(
            selected = place == selected,
            onClick = { onSelect(place) },
            label = { Text(stringResource(placeLabel(place))) },
            modifier = Modifier.testTag(PLACE_CHIP_TAG + (place?.name ?: "")),
            canUndo = false,
        )
    }
}

/** The test tag of the chip of a [ScenePlace], followed by its name, and of the automatic place. */
internal const val PLACE_CHIP_TAG = "share-place"

/** The name of [place]; null is the place that the app works out from the activity. */
private fun placeLabel(place: ScenePlace?): Int = when (place) {
    null -> R.string.share_scene_auto
    ScenePlace.City -> R.string.share_scene_city
    ScenePlace.Forest -> R.string.share_scene_forest
    ScenePlace.Park -> R.string.share_scene_park
}

/**
 * The name of [style]; for "Time of day" TalkBack also says which light the image has
 * ([timeOfDay]).
 */
@Composable
internal fun StyleLabel(style: ShareStyle, timeOfDay: SceneLight) {
    val spoken = stringResource(
        when (timeOfDay) {
            SceneLight.HighSun -> R.string.share_style_time_day
            SceneLight.LowSun -> R.string.share_style_time_low_sun
            SceneLight.Moon -> R.string.share_style_time_night
        },
    ).takeIf { style == ShareStyle.TimeOfDay }
    Text(
        styleName(style),
        modifier = if (spoken == null) {
            Modifier
        } else {
            Modifier.semantics { contentDescription = spoken }
        },
    )
}

@Composable
private fun styleName(style: ShareStyle): String = stringResource(
    when (style) {
        ShareStyle.TimeOfDay -> R.string.share_style_time
        ShareStyle.Day -> R.string.share_style_day
        ShareStyle.Sunset -> R.string.share_style_sunset
        ShareStyle.Night -> R.string.share_style_night
        ShareStyle.MatchTheme -> R.string.share_style_match
    },
)
