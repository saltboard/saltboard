// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppContainer
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.art.CardDecoration
import io.github.saltboard.core.ui.art.CardDecorationStrategy
import io.github.saltboard.core.ui.art.SportHeaderCard
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.cardDecoration
import io.github.saltboard.core.ui.art.effectiveSceneSetting
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ChannelBadge
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.FullScreenState
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardHintActionButton
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SaltboardRetryIcon
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.SkeletonText
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.components.stateIcon
import io.github.saltboard.core.ui.fullScreenMessageRes
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.map.TrackMap
import io.github.saltboard.core.ui.map.TrackMapDefaults
import io.github.saltboard.core.ui.map.TrackRun
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.openActivityInGarminConnect
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.units.UnitSystem
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlinx.coroutines.launch

/**
 * The charts of one scope ([current] run or lap, null = the whole activity): the details'
 * heart-rate and speed cards, their placeholders while the details load ([layout]), and the FIT
 * charts and HR zones.
 */
@Composable
internal fun ScopeCharts(
    ui: ActivityDetailUi,
    current: RunScope?,
    runs: RunsUi?,
    layout: DetailsLayout,
    activityColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap)) {
        // FIT charts and HR zones (docs/ux-activity-extras.md 5) replace the details-based HR and
        // speed cards where they have the same metric.
        val fitCharts = ui.charts?.forScope(current?.number)
        val hr = (if (current == null) ui.heartRate else current.heartRate)
            .takeUnless { fitCharts?.hasHeartRate == true }
        val speed = (if (current == null) ui.speed else current.speed)
            .takeUnless { fitCharts?.hasSpeed == true }
        // Session scope shades each run; a run scope already shows only that run's window.
        val bands = if (current == null) runs?.chartBands.orEmpty() else emptyList()
        hr?.let {
            HeartRateCard(it, dimmed = ui.waterHrCaveat, color = activityColor, runBands = bands)
        }
        speed?.let { SpeedCard(it, color = activityColor, runBands = bands) }
        // The details charts the summary promises hold their place while the details load.
        val pending = layout.pendingCharts(
            ui,
            heartRateCovered = hr != null || fitCharts?.hasHeartRate == true,
            speedCovered = speed != null || fitCharts?.hasSpeed == true,
            runBands = bands.isNotEmpty(),
        )
        pending.heartRate?.let { slot ->
            ChartPlaceholder(
                label = stringResource(R.string.act_loading_heart_rate_chart),
                title = stringResource(R.string.act_chart_heart_rate),
                note = heartRateNote(ui.waterHrCaveat, bands).takeIf { slot.note },
            )
        }
        pending.speed?.let { slot ->
            ChartPlaceholder(
                label = stringResource(R.string.act_loading_speed_chart),
                title = stringResource(R.string.act_chart_speed),
                note = speedNote(bands).takeIf { slot.note },
            )
        }
        fitCharts?.let {
            ActivityChartsSection(it, activityColor, waterHrNote = ui.waterHrCaveat)
        }
    }
}

/**
 * A details chart while the details load: the same [ChartCardFrame] as the real card, with its
 * [title] and [note] (null = none, see [ChartSlot]) as [SkeletonText] of the real words, so the
 * lines wrap exactly as the real card's, and a [ChartSkeleton] of the chart's height; read by
 * TalkBack as one [label] node.
 */
@Composable
internal fun ChartPlaceholder(label: String, title: String, note: String?) {
    val typography = MaterialTheme.typography
    ChartCardFrame(
        title = { SkeletonText(title, typography.titleMedium) },
        note = note?.let { { SkeletonText(it, typography.labelMedium) } },
        modifier = Modifier.loadingCard(label),
    ) {
        ChartSkeleton()
    }
}

/** A details chart card: [title], an optional [note] line under it, then the chart ([content]). */
@Composable
internal fun ChartCard(title: String, note: String?, content: @Composable () -> Unit) {
    ChartCardFrame(
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        note = note?.let {
            {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        content = content,
    )
}

/**
 * The layout of a details chart card, shared by [ChartCard] and [ChartPlaceholder] so a placeholder
 * has the real card's padding and spacing: [title], an optional [note] line, then the chart.
 */
@Composable
private fun ChartCardFrame(
    title: @Composable () -> Unit,
    note: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SaltboardCard(modifier) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            title()
            note?.invoke()
            content()
        }
    }
}

/** Runs shaded on a session chart: 12% of the activity color (ux-activity-extras.md §7). */
private const val RUN_BAND_ALPHA = 0.12f

/** Legend under the chart title when runs are shaded, so the bands are not explained by color alone. */
@Composable
private fun runBandsNote(runBands: List<ClosedFloatingPointRange<Double>>): String? =
    if (runBands.isEmpty()) null else stringResource(R.string.act_chart_runs_legend)

/**
 * The heart-rate card's note line: the water-sport caveat ([dimmed]) and the runs legend; null =
 * none ([heartRateCardHasNote], the rule its placeholder follows too).
 */
@Composable
private fun heartRateNote(
    dimmed: Boolean,
    runBands: List<ClosedFloatingPointRange<Double>>,
): String? {
    if (!heartRateCardHasNote(dimmed, runBands.isNotEmpty())) return null
    return listOfNotNull(
        if (dimmed) stringResource(R.string.act_water_hr_note) else null,
        runBandsNote(runBands),
    ).joinToString(" · ")
}

/** The speed card's note line: the runs legend; null = none ([speedCardHasNote]). */
@Composable
private fun speedNote(runBands: List<ClosedFloatingPointRange<Double>>): String? =
    if (speedCardHasNote(runBands.isNotEmpty())) runBandsNote(runBands) else null

/** Chart description with the number of shaded runs appended for TalkBack. */
@Composable
private fun withRunBands(
    description: String,
    runBands: List<ClosedFloatingPointRange<Double>>,
): String = if (runBands.isEmpty()) {
    description
} else {
    description + ". " +
        pluralStringResource(R.plurals.act_chart_runs_description, runBands.size, runBands.size)
}

@Composable
private fun HeartRateCard(
    series: ChartSeries,
    dimmed: Boolean,
    color: Color,
    runBands: List<ClosedFloatingPointRange<Double>> = emptyList(),
) {
    val description = withRunBands(
        stringResource(
            R.string.act_hr_chart_description,
            Format.integer(series.average),
            Format.integer(series.max),
        ),
        runBands,
    )
    ChartCard(
        title = stringResource(R.string.act_chart_heart_rate),
        note = heartRateNote(dimmed, runBands),
    ) {
        SaltboardLineChart(
            x = series.x,
            y = series.y,
            height = SaltboardSizes.chartOnDetail,
            // Dim only the line, not the axis labels (contrast).
            color = if (dimmed) color.copy(alpha = 0.6f) else color,
            areaFill = true,
            unit = stringResource(R.string.unit_bpm),
            gapThreshold = 1.0,
            contentDescription = description,
            xBands = runBands,
            xBandColor = color.copy(alpha = RUN_BAND_ALPHA),
        )
    }
}

@Composable
private fun SpeedCard(
    series: ChartSeries,
    color: Color,
    runBands: List<ClosedFloatingPointRange<Double>> = emptyList(),
) {
    val units = LocalUnitSystem.current
    val top = Measure(Format.decimal(series.max), units.speedUnit)
    val description =
        withRunBands(
            stringResource(R.string.act_speed_chart_description, spokenMeasure(top)),
            runBands,
        )
    ChartCard(title = stringResource(R.string.act_chart_speed), note = speedNote(runBands)) {
        SaltboardLineChart(
            x = series.x,
            y = series.y,
            height = SaltboardSizes.chartOnDetail,
            color = color,
            unit = units.speedUnit.symbol,
            gapThreshold = 1.0,
            contentDescription = description,
            xBands = runBands,
            xBandColor = color.copy(alpha = RUN_BAND_ALPHA),
        )
    }
}
