// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.translucent.TranslucentTopBarContainer

/** What the period top bar shows and does (docs/ux-period-navigation.md section 1). */
data class PeriodBarState(
    /** "December", "1 – 7 Dec", "Today"... */
    val title: String,
    /** "This month", "Week", the date when the title is relative... */
    val subtitle: String,
    /** Orders periods for the title animation: older periods have a smaller value (e.g. start epoch day). */
    val order: Long,
    val isCurrent: Boolean,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    /** "Updated 3 min ago" / "Offline · updated 14:05" (live data only); null hides it. */
    val freshness: String? = null,
    /**
     * The subtitle names the period and the title stays (a metric detail: the title is the
     * metric): TalkBack announces the subtitle instead of the title when the period changes.
     */
    val announcesSubtitle: Boolean = false,
)

/** TalkBack/tooltip labels of the bar's actions for one period kind (day, week or month). */
data class PeriodBarLabels(
    val openPicker: String,
    val previous: String,
    val next: String,
    val goToCurrent: String,
)

/**
 * Pinned top bar of Today, Week, Month and the pushed Day screen: tappable period title (opens the picker)
 * with an animated change, subtitle + channel badge, and ⟲ ‹ › ⚙ actions so no scrolling is needed.
 *
 * Uses the material3 1.5.0 `TopAppBar(title, subtitle, …)` overload (M3E subtitle typography and spacing); each
 * slot animates on its own. Action buttons use `IconButtonDefaults.shapes()`, so they morph on press, and ‹ ›
 * sit close together as one control. Use [androidx.compose.material3.TopAppBarDefaults.pinnedScrollBehavior].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaltboardPeriodTopBar(
    state: PeriodBarState,
    labels: PeriodBarLabels,
    onOpenPicker: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onGoToCurrent: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    /** Tapping the freshness text refreshes (like a pull). */
    onRefresh: (() -> Unit)? = null,
) {
    val largeFont = LocalDensity.current.fontScale > 1.3f
    val target = TitleTarget(state.title, state.subtitle, state.order)
    val translucent = LocalSaltboardLook.current.isTranslucentBars
    // Translucent bars: same bar with no container, on a translucent band that content scrolls
    // under.
    TranslucentTopBarContainer {
        TopAppBar(
            modifier = modifier,
            title = {
                PeriodTitle(target, labels.openPicker, onOpenPicker, !state.announcesSubtitle)
            },
            subtitle = {
                PeriodSubtitle(
                    target,
                    labels.openPicker,
                    onOpenPicker,
                    state.freshness,
                    onRefresh,
                    announced = state.announcesSubtitle,
                )
            },
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                }
            },
            actions = {
                if (!state.isCurrent) {
                    IconButton(onClick = onGoToCurrent, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Filled.Today, contentDescription = labels.goToCurrent)
                    }
                }
                // ‹ › read as one control: 2 dp apart, 8 dp from their neighbours.
                Row(
                    modifier = Modifier.padding(horizontal = SaltboardSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = onPrevious,
                        enabled = state.canGoBack,
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = labels.previous,
                        )
                    }
                    IconButton(
                        onClick = onNext,
                        enabled = state.canGoForward,
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = labels.next,
                        )
                    }
                }
                if (onSettings != null) {
                    if (largeFont) {
                        OverflowMenu(onSettings)
                    } else {
                        IconButton(onClick = onSettings, shapes = IconButtonDefaults.shapes()) {
                            Icon(
                                Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.settings_title),
                            )
                        }
                    }
                }
            },
            scrollBehavior = scrollBehavior,
            colors = if (translucent) {
                translucentTopAppBarColors()
            } else {
                TopAppBarDefaults.topAppBarColors()
            },
        )
    }
}

@Composable
private fun OverflowMenu(onSettings: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    // The popup anchors to this box, i.e. to the button (M3E menu).
    Box {
        IconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes()) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.period_more_options),
            )
        }
        SaltboardOverflowMenu(
            expanded = open,
            onDismissRequest = { open = false },
            items = listOf(
                SaltboardMenuItem(
                    stringResource(R.string.settings_title),
                    Icons.Filled.Settings,
                    onSettings,
                ),
            ),
        )
    }
}

private data class TitleTarget(val title: String, val subtitle: String, val order: Long)

/** Newer periods come from the end side, older ones from the start side (like the reversed pager). */
@Composable
private fun periodTransition(): AnimatedContentTransitionScope<TitleTarget>.() -> ContentTransform {
    val motion = MaterialTheme.motionScheme
    return {
        val newer = targetState.order > initialState.order
        val enter =
            slideInHorizontally(motion.fastSpatialSpec<IntOffset>()) { w -> if (newer) w else -w } +
                fadeIn(motion.defaultEffectsSpec<Float>())
        val exit =
            slideOutHorizontally(motion.fastSpatialSpec<IntOffset>()) { w ->
                if (newer) -w else w
            } +
                fadeOut(motion.defaultEffectsSpec<Float>())
        enter togetherWith exit
    }
}

/**
 * The period title; [announced]: a polite live region, so TalkBack reads a new period.
 *
 * One line: a long title (a metric name in German or Portuguese, a week range at 200 % font)
 * first steps down from `titleLarge` to `titleMedium`, and what still does not fit ends in an
 * ellipsis, so a cut title always shows that it is cut and never reads as a shorter word
 * ("Body" for "Body Battery"). It stays one line because the pinned bar has a fixed height that
 * also holds the subtitle (android/docs/design.md §4.1); TalkBack reads the whole title.
 */
@Composable
private fun PeriodTitle(
    target: TitleTarget,
    openPickerLabel: String,
    onOpenPicker: () -> Unit,
    announced: Boolean,
) {
    val titleStyle = MaterialTheme.typography.titleLarge.tabularNumbers()
    val minSize = MaterialTheme.typography.titleMedium.fontSize
    val color = LocalContentColor.current
    AnimatedContent(
        targetState = target,
        transitionSpec = periodTransition(),
        contentKey = { it.title to it.order },
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = openPickerLabel,
                onClick = onOpenPicker,
            )
            .padding(end = SaltboardSpacing.xxs)
            .clipToBounds()
            .then(if (announced) Modifier.politeLiveRegion() else Modifier),
        label = "periodTitle",
    ) { t ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = t.title,
                style = titleStyle.copy(color = color),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = minSize,
                    maxFontSize = titleStyle.fontSize,
                ),
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
    }
}

/** Parts of the subtitle row, placed by [PeriodSubtitle]'s layout. */
private enum class SubtitlePart { Period, Separator, Freshness, Badge }

/** The narrowest an ellipsized subtitle part may get before the freshness part is dropped. */
private val SubtitleMinPart = 48.dp

/**
 * `period text · Updated 3 min ago  BETA` (badge: [ChannelBadge]). Widths come from [PeriodSubtitleWidths]: the badge keeps its
 * intrinsic width (never wraps or overlaps), the period text ellipsizes first, then the freshness text, which is
 * dropped when even that does not fit; the "·" is drawn only between two present parts. With
 * [announced] the period text is a polite live region ([PeriodBarState.announcesSubtitle]).
 */
@Composable
private fun PeriodSubtitle(
    target: TitleTarget,
    openPickerLabel: String,
    onOpenPicker: () -> Unit,
    freshness: String?,
    onRefresh: (() -> Unit)?,
    announced: Boolean,
) {
    val refreshLabel = stringResource(R.string.freshness_refresh)
    Layout(
        content = {
            // Also opens the picker, so the title + subtitle block is one tall touch target.
            AnimatedContent(
                targetState = target,
                transitionSpec = periodTransition(),
                contentKey = { it.subtitle to it.order },
                modifier = Modifier
                    .layoutId(SubtitlePart.Period)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = openPickerLabel,
                        onClick = onOpenPicker,
                    )
                    .clipToBounds()
                    .then(if (announced) Modifier.politeLiveRegion() else Modifier),
                label = "periodSubtitle",
            ) { t ->
                Text(t.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (freshness != null) {
                Text(
                    "·",
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.layoutId(SubtitlePart.Separator),
                )
                // Outside the animated part: it changes every minute and must not slide like a new period.
                Text(
                    text = freshness,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.layoutId(SubtitlePart.Freshness).then(
                        if (onRefresh != null) {
                            Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = refreshLabel,
                                onClick = onRefresh,
                            )
                        } else {
                            Modifier
                        },
                    ),
                )
            }
            ChannelBadge(Modifier.layoutId(SubtitlePart.Badge))
        },
    ) { measurables, constraints ->
        fun part(id: SubtitlePart): Measurable? = measurables.firstOrNull { it.layoutId == id }
        val natural = Constraints(maxHeight = constraints.maxHeight)
        val gap = SaltboardSpacing.xs.roundToPx()
        val badge = part(SubtitlePart.Badge)?.measure(natural)
        val periodPart = part(SubtitlePart.Period)
        val freshnessPart = part(SubtitlePart.Freshness)
        val separatorPart = part(SubtitlePart.Separator)
        val separatorNatural = separatorPart?.measure(natural)
        val allotment = PeriodSubtitleWidths.allot(
            maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE,
            badge = badge?.width ?: 0,
            gap = gap,
            separator = separatorNatural?.width ?: 0,
            period = periodPart?.maxIntrinsicWidth(constraints.maxHeight) ?: 0,
            freshness = freshnessPart?.maxIntrinsicWidth(constraints.maxHeight),
            minPart = SubtitleMinPart.roundToPx(),
        )
        fun fixedWidth(width: Int) =
            Constraints(maxWidth = width.coerceAtLeast(0), maxHeight = constraints.maxHeight)
        val period = periodPart?.measure(fixedWidth(allotment.period))
        val freshnessText = allotment.freshness?.let { width ->
            freshnessPart?.measure(fixedWidth(width))
        }
        val separator = separatorNatural?.takeIf { allotment.separator && freshnessText != null }
        val placed = listOfNotNull(period?.takeIf { it.width > 0 }, separator, freshnessText, badge)
        val width = (placed.sumOf { it.width } + gap * (placed.size - 1).coerceAtLeast(0))
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (
            placed.maxOfOrNull {
                it.height
            } ?: 0
            ).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            var x = 0
            placed.forEach { p ->
                p.placeRelative(x, (height - p.height) / 2)
                x += p.width + gap
            }
        }
    }
}

// ---------------------------------------------------------------- previews (360/384/412 dp × font 1.0/1.3/2.0)

private val PreviewLabels = PeriodBarLabels(
    openPicker = "Choose week",
    previous = "Previous week",
    next = "Next week",
    goToCurrent = "Go to this week",
)

/** This week with freshness (live), last week (closed: no freshness, ⟲ shown) and offline. */
@Composable
private fun PeriodBarPreviews() {
    SaltboardTheme(dynamicColor = false) {
        Column {
            listOf(
                PeriodBarState(
                    "30 Nov – 6 Dec",
                    "This week",
                    2,
                    isCurrent = true,
                    canGoBack = true,
                    canGoForward = false,
                    freshness = "Updated 3 min ago",
                ),
                PeriodBarState(
                    "23 – 29 Nov",
                    "Last week",
                    1,
                    isCurrent = false,
                    canGoBack = true,
                    canGoForward = true,
                ),
                PeriodBarState(
                    "30 Nov – 6 Dec",
                    "This week",
                    2,
                    isCurrent = true,
                    canGoBack = true,
                    canGoForward = false,
                    freshness = "Offline · updated 14:05",
                ),
            ).forEach { state ->
                SaltboardPeriodTopBar(state, PreviewLabels, onOpenPicker = {
                }, onPrevious = {
                }, onNext = {}, onGoToCurrent = {}, onSettings = {}, onRefresh = {})
            }
        }
    }
}

@Preview(name = "Period bar 360 dp", widthDp = 360, showBackground = true)
@Composable
private fun PeriodBarPreview360() = PeriodBarPreviews()

@Preview(
    name = "Period bar 384 dp, font 1.3",
    widthDp = 384,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PeriodBarPreview384Font13() = PeriodBarPreviews()

@Preview(name = "Period bar 412 dp", widthDp = 412, showBackground = true)
@Composable
private fun PeriodBarPreview412() = PeriodBarPreviews()

@Preview(name = "Period bar 360 dp, font 2.0", widthDp = 360, fontScale = 2f, showBackground = true)
@Composable
private fun PeriodBarPreview360Font20() = PeriodBarPreviews()

@Preview(name = "Period bar 412 dp, font 2.0", widthDp = 412, fontScale = 2f, showBackground = true)
@Composable
private fun PeriodBarPreview412Font20() = PeriodBarPreviews()

/** A polite live region: TalkBack reads the node's new text after what it is saying. */
private fun Modifier.politeLiveRegion(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }
