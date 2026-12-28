// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.art.Comparison
import io.github.saltboard.core.ui.art.ComparisonIcons
import io.github.saltboard.core.ui.art.ComparisonUnit
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.art.MetricIcons
import io.github.saltboard.core.ui.readInWords
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.saltboardSheetShape
import io.github.saltboard.core.ui.unitStandsFirst

/*
 * The parts of a stat tile that are more than a number (docs/ux-activity-extras.md 1): its icon
 * (the full-colour coconut for sweat loss with Surf art on) and its info sheet, which holds
 * "Garmin estimate" for sweat loss and the playful comparison ("≈ 1½ palms"). Tiles never show
 * either inline, so every tile in a row keeps the same height.
 */

/** Light or dark paints for the fixed-palette coconut (does not follow dynamic color, like sport art). */
@Composable
private fun isDarkSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/**
 * The tile's metric icon (design.md 10.1), decorative next to its label: the full-colour coconut
 * for sweat loss when [surfArt] is on, otherwise the mono glyph in `onSurfaceVariant`.
 */
@Composable
fun StatTileIcon(glyph: MetricGlyph, surfArt: Boolean, size: Dp = 18.dp) {
    if (glyph == MetricGlyph.SweatLoss && surfArt) {
        Image(
            if (isDarkSurface()) MetricIcons.CoconutDark else MetricIcons.CoconutLight,
            contentDescription = null,
            modifier = Modifier.size(size),
        )
    } else {
        MetricIcon(glyph, size = size, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The info sheet of [item] (opened by tapping a tile with [StatItem.hasInfoSheet]): the label as
 * title, the value, then the [StatInfo] paragraphs (sweat loss with "Garmin estimate", wrist HR in
 * water, unreliable elevation) and with [surfArt] the comparison with what one unit is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatInfoSheet(item: StatItem, surfArt: Boolean, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = saltboardSheetShape(),
    ) {
        Column(
            Modifier.padding(horizontal = SaltboardSpacing.l).padding(bottom = SaltboardSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            ) {
                statGlyph(item.label)?.let { StatTileIcon(it, surfArt, size = 32.dp) }
                val label = stringResource(item.label)
                Text(
                    label,
                    Modifier.readInWords(label),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            StatValueText(item, estimate = item.info == StatInfo.SweatLoss)
            infoTexts(item.info).forEach {
                val text = stringResource(it)
                Text(
                    text,
                    Modifier.readInWords(text),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            item.comparison?.takeIf { surfArt }?.let { ComparisonBlock(it) }
        }
    }
}

/** The paragraphs of the sheet for [info], in reading order. */
internal fun infoTexts(info: StatInfo?): List<Int> = when (info) {
    StatInfo.SweatLoss -> listOf(R.string.act_sweat_info_text)

    StatInfo.WaterHeartRate -> listOf(
        R.string.act_water_hr_note,
        R.string.act_water_hr_sheet,
        R.string.act_hr_avg_max_sheet,
    )

    StatInfo.UnreliableElevation -> listOf(R.string.act_elevation_unreliable_note)

    null -> emptyList()
}

/**
 * "2,283 ml · Garmin estimate" (with [estimate]) as one text: the number in the metric style, the
 * unit and the attribution smaller, so it wraps as a whole at large font sizes.
 */
@Composable
private fun StatValueText(item: StatItem, estimate: Boolean) {
    val typography = MaterialTheme.typography
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val estimateText = stringResource(R.string.act_sweat_garmin_estimate)
    Text(
        buildAnnotatedString {
            val unit = item.value.unit
            val unitSpan = typography.titleMedium.toSpanStyle().copy(color = muted)
            if (unitStandsFirst(unit)) withStyle(unitSpan) { append("$unit ") }
            append(item.value.number)
            if (unit.isNotEmpty() && !unitStandsFirst(unit)) {
                withStyle(unitSpan) { append(" $unit") }
            }
            if (estimate) {
                withStyle(typography.bodyMedium.toSpanStyle().copy(color = muted)) {
                    append(" · $estimateText")
                }
            }
        },
        style = typography.headlineSmall.metricNumber(),
    )
}

/**
 * The comparison in the sheet: a 24 dp mono glyph, "≈ 1½ palms" and what one unit is ("For
 * scale: a tall coconut palm is about 82 ft.", [ComparisonUnit.size]); TalkBack hears the unit
 * as a word.
 */
@Composable
private fun ComparisonBlock(c: Comparison) {
    val pool = c.unit == ComparisonUnit.PoolLength
    val size = c.unit.size(LocalUnitSystem.current)
    val scale = if (pool) R.string.cmp_pool_info else R.string.cmp_palm_info
    val spokenScale = stringResource(scale, spokenMeasure(size))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Icon(
            if (pool) ComparisonIcons.PoolMono else ComparisonIcons.PalmMono,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Text(comparisonText(c), style = MaterialTheme.typography.titleMedium)
    }
    Text(
        stringResource(scale, Bidi.inSentence(size.text)),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.semantics { contentDescription = spokenScale },
    )
}

/** "≈ 1½ palms". */
@Composable
fun comparisonText(c: Comparison): String {
    val count = if (c.isOne) 1 else 2
    return when (c.unit) {
        ComparisonUnit.Palm -> pluralStringResource(R.plurals.cmp_palms, count, c.numberText)

        ComparisonUnit.PoolLength -> pluralStringResource(
            R.plurals.cmp_pool_lengths,
            count,
            c.numberText,
        )
    }
}
