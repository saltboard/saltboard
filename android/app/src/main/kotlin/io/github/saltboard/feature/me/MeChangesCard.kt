// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ChangeRow
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.HrvStatusMath
import io.github.saltboard.core.metric.HrvStatusShare
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.MetricTextRow
import io.github.saltboard.core.ui.components.RowsCard
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.differenceText
import io.github.saltboard.core.ui.components.hrvStatusShareText
import io.github.saltboard.core.ui.components.quietRowDetailStyle
import io.github.saltboard.core.ui.components.rowTitle
import io.github.saltboard.core.ui.components.rowValue
import io.github.saltboard.core.ui.components.spokenDifference
import io.github.saltboard.core.ui.components.spokenRowValue
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme

/*
 * "Over the last months" and "Below the reference" (docs/ux-me.md section 5): neutral cards of rows
 * that state a value, the value before or the reference, and open the metric. No colour judges.
 */

/** The groups of [changes], each under its name, then the HRV, which belongs to none. */
@Composable
internal fun MeChangesCard(
    changes: MeChanges,
    onOpen: ((DetailMetric, DetailRange) -> Unit)?,
    modifier: Modifier = Modifier,
) = RowsCard(R.string.me_changes_title, modifier) {
    changes.groups.entries.forEachIndexed { i, (group, rows) ->
        if (i > 0) RowsDivider()
        GroupName(group)
        rows.forEach { row -> ChangeRowItem(row, onOpen) }
    }
    changes.hrv?.let { share ->
        if (changes.groups.isNotEmpty()) RowsDivider()
        val title = rowTitle(DetailMetric.Hrv)
        val text = hrvStatusShareText(share)
        MetricTextRow(
            metric = DetailMetric.Hrv,
            title = title,
            detail = text,
            value = null,
            spoken = spokenList(listOf(title, text)),
            onOpen = onOpen?.let { open -> { open(DetailMetric.Hrv, DetailRange.D30) } },
        )
    }
    if (changes.partial) {
        WholeWordsText(
            stringResource(R.string.trends_partial),
            quietRowDetailStyle(),
            Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xs),
            color = SaltboardTheme.topics.neutral.secondaryContent,
        )
    }
}

/** What lies below its reference for adults, with the source of the reference. */
@Composable
internal fun BelowReferenceCard(
    rows: List<BelowReference>,
    onOpen: (DetailMetric, DetailRange) -> Unit,
    modifier: Modifier = Modifier,
) = RowsCard(R.string.me_reference_title, modifier) {
    rows.forEach { row ->
        val sleep = row.metric == DetailMetric.Sleep
        val reference = if (sleep) {
            stringResource(R.string.me_reference_sleep, GuideNumbers.sleepHours())
        } else {
            stringResource(R.string.me_reference_intensity, GuideNumbers.weeklyIntensityMinutes())
        }
        val title = if (sleep) {
            stringResource(R.string.me_reference_sleep_title, GuideNumbers.baselineDays())
        } else {
            stringResource(
                R.string.me_reference_intensity_title,
                Format.integer(ChangeRules.WEEKS),
            )
        }
        MetricTextRow(
            metric = row.metric,
            title = title,
            detail = reference,
            value = rowValue(row.metric, row.value),
            spoken = spokenList(listOf(title, spokenRowValue(row.metric, row.value), reference)),
            onOpen = { onOpen(row.metric, DetailRange.D30) },
        )
    }
}

@Composable
private fun RowsDivider() = HorizontalDivider(
    Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xs),
    color = MaterialTheme.colorScheme.outlineVariant,
)

private val ChangeGroup.nameRes: Int
    @StringRes get() = when (this) {
        ChangeGroup.Improving -> R.string.me_changes_improving
        ChangeGroup.Higher -> R.string.me_changes_higher
        ChangeGroup.Lower -> R.string.me_changes_lower
        ChangeGroup.Steady -> R.string.me_changes_steady
    }

private val ChangeGroup.icon: ImageVector
    get() = when (this) {
        ChangeGroup.Improving -> Icons.AutoMirrored.Rounded.TrendingUp
        ChangeGroup.Higher -> Icons.Filled.ArrowUpward
        ChangeGroup.Lower -> Icons.Filled.ArrowDownward
        ChangeGroup.Steady -> Icons.Filled.Remove
    }

@Composable
private fun GroupName(group: ChangeGroup) {
    Row(
        Modifier
            .padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xs)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Icon(group.icon, contentDescription = null, modifier = Modifier.size(20.dp))
        WholeWordsText(stringResource(group.nameRes), MaterialTheme.typography.titleSmall)
    }
}

/** [row] with its difference, which a steady one does not name. */
@Composable
private fun ChangeRowItem(row: ChangeRow, onOpen: ((DetailMetric, DetailRange) -> Unit)?) {
    val changed = row.change.direction != Direction.Same
    MetricTextRow(
        metric = row.metric,
        title = rowTitle(row.metric),
        detail = windowText(
            row.metric,
            rowValue(row.metric, row.recent),
            rowValue(row.metric, row.before),
        ),
        // One isolate around all of it: the sign goes with its number.
        value = if (changed) Bidi.isolate(Bidi.strip(differenceText(row))) else null,
        spoken = spokenList(
            listOfNotNull(
                rowTitle(row.metric, spoken = true),
                windowText(
                    row.metric,
                    spokenRowValue(row.metric, row.recent),
                    spokenRowValue(row.metric, row.before),
                ),
                if (changed) spokenDifference(row) else null,
            ),
        ),
        onOpen = onOpen?.let { open -> { open(row.metric, row.range) } },
    )
}

/** "last 28 days 10,180, before 8,950", with the window of [metric]. */
@Composable
private fun windowText(metric: DetailMetric, recent: String, before: String): String =
    when (metric) {
        DetailMetric.Vo2Max, DetailMetric.FitnessAge ->
            daysText(R.plurals.me_changes_days, Vo2Trend.HALF_DAYS, recent, before)

        DetailMetric.Sleep ->
            daysText(R.plurals.me_changes_nights, TrendMath.BASELINE_DAYS, recent, before)

        DetailMetric.Intensity -> stringResource(
            R.string.me_changes_weeks,
            Format.integer(ChangeRules.WEEKS),
            recent,
            before,
        )

        else -> daysText(R.plurals.me_changes_days, TrendMath.BASELINE_DAYS, recent, before)
    }

@Composable
private fun daysText(@PluralsRes text: Int, days: Int, recent: String, before: String): String =
    pluralStringResource(text, days, Format.integer(days), recent, before)

/** [MeChangesCard] while its past loads, in the size of a usual one. */
@Composable
internal fun MeChangesSkeleton(modifier: Modifier = Modifier) = CardSkeleton(
    label = loadingText(stringResource(R.string.me_changes_title)),
    tone = SaltboardTheme.topics.neutral,
    modifier = modifier,
    lines = 5,
) {
    MeChangesCard(USUAL_CHANGES, onOpen = null)
}

/** Six metrics in three groups and the HRV, for their size alone. */
private val USUAL_CHANGES: MeChanges = run {
    fun row(metric: DetailMetric, value: Double, direction: Direction = Direction.Same) =
        ChangeRow(metric, value, value, Change(1.0, direction, Tone.Neutral))
    MeChanges(
        groups = mapOf(
            ChangeGroup.Improving to listOf(row(DetailMetric.Vo2Max, 45.0, Direction.Up)),
            ChangeGroup.Higher to listOf(row(DetailMetric.Steps, 8_000.0, Direction.Up)),
            ChangeGroup.Steady to listOf(
                row(DetailMetric.FitnessAge, 40.0),
                row(DetailMetric.Intensity, 150.0),
                row(DetailMetric.Sleep, TrendMath.SHORT_NIGHT_SECONDS.toDouble()),
                row(DetailMetric.HeartRate, 50.0),
            ),
        ),
        hrv = HrvStatusShare(HrvStatusMath.BALANCED, days = 23, of = 28),
        partial = false,
    )
}
