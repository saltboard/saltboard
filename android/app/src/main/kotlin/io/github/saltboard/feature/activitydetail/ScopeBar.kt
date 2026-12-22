// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.units.UnitSystem
import kotlin.math.min

/**
 * Accent of the longest run on the map and in the list: amber, distinct from every activity color and
 * visible on both the light and the dark basemap (always paired with the "Longest" label).
 */
internal val LONGEST_RUN_ACCENT = Color(0xFFE38A00)

/** Words of a [ScopeSet]: lowercase and title-case noun, the whole-scope chip and its full name, the star word. */
private data class ScopeWords(
    val noun: String,
    val nounTitle: String,
    val wholeChip: String,
    val wholeName: String,
    val star: String,
    val count: String,
)

@Composable
private fun scopeWords(set: ScopeSet): ScopeWords {
    val (noun, title) = when (set.noun) {
        ScopeNoun.Run -> stringResource(R.string.act_noun_run) to
            stringResource(R.string.act_noun_run_title)

        ScopeNoun.Lap -> stringResource(R.string.act_noun_lap) to
            stringResource(R.string.act_noun_lap_title)

        ScopeNoun.Split -> if (LocalUnitSystem.current == UnitSystem.Imperial) {
            stringResource(R.string.act_noun_split_mi) to
                stringResource(R.string.act_noun_split_title_mi)
        } else {
            stringResource(R.string.act_noun_split) to stringResource(R.string.act_noun_split_title)
        }

        ScopeNoun.Interval -> stringResource(R.string.act_noun_interval) to
            stringResource(R.string.act_noun_interval_title)
    }
    val wholeName = when (set.whole) {
        WholeNoun.Session -> stringResource(R.string.act_scope_session_cd)
        WholeNoun.Run -> stringResource(R.string.act_whole_run)
        WholeNoun.Walk -> stringResource(R.string.act_whole_walk)
        WholeNoun.Hike -> stringResource(R.string.act_whole_hike)
        WholeNoun.Ride -> stringResource(R.string.act_whole_ride)
        WholeNoun.Swim -> stringResource(R.string.act_whole_swim)
        WholeNoun.Activity -> stringResource(R.string.act_whole_activity)
    }
    val count = when (set.noun) {
        ScopeNoun.Run -> pluralStringResource(R.plurals.act_count_runs, set.count, set.count)

        ScopeNoun.Lap -> pluralStringResource(R.plurals.act_count_laps, set.count, set.count)

        ScopeNoun.Split -> pluralStringResource(
            if (LocalUnitSystem.current ==
                UnitSystem.Imperial
            ) {
                R.plurals.act_count_splits_mi
            } else {
                R.plurals.act_count_splits
            },
            set.count,
            set.count,
        )

        ScopeNoun.Interval -> pluralStringResource(
            R.plurals.act_count_intervals,
            set.count,
            set.count,
        )
    }
    return ScopeWords(
        noun = noun,
        nounTitle = title,
        wholeChip = if (set.whole ==
            WholeNoun.Session
        ) {
            stringResource(R.string.act_whole_session)
        } else {
            wholeName
        },
        wholeName = wholeName,
        star = stringResource(
            if (set.noun ==
                ScopeNoun.Run
            ) {
                R.string.act_run_longest
            } else {
                R.string.act_laps_fastest
            },
        ),
        count = count,
    )
}

/**
 * Whole-activity / entry scope (ux-activity-extras.md §7, docs/ux-activity-extras.md 2.3): a row of single-select chips
 * ("Session" or "Whole run", then 1..n, a star on the longest run or fastest lap). Drives the map, stats and charts.
 * Opaque surface so it can stick under the top bar. The "‹ label ›" stepper lives in a floating toolbar ([RunStepper]).
 */
@Composable
internal fun ScopeBar(
    scopes: ScopeSet,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chipState = rememberLazyListState()
    // A drag against either end of the row: one "wall" double click (design.md §8) and the
    // pager's stretch and spring-back (§2.4).
    val edgeHaptics = rememberScrollHaptics(chipState.interactionSource)
    val edge = rememberEdgeSpring(chipState.interactionSource)
    val words = scopeWords(scopes)
    val selectedIndex =
        selected?.let { n -> scopes.entries.indexOfFirst { it.number == n } + 1 } ?: 0
    LaunchedEffect(selectedIndex) {
        val visible = chipState.layoutInfo.visibleItemsInfo
        val fullyVisible = visible.any {
            it.index == selectedIndex && it.offset >= 0 &&
                it.offset + it.size <= chipState.layoutInfo.viewportEndOffset
        }
        if (!fullyVisible) chipState.animateScrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = SaltboardSpacing.xs),
    ) {
        LazyRow(
            modifier = Modifier.edgeSpring(edge, edgeHaptics),
            state = chipState,
            contentPadding = PaddingValues(horizontal = SaltboardSpacing.gutter),
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            overscrollEffect = null,
        ) {
            item(key = "whole") {
                FilterChip(
                    selected = selected == null,
                    onClick = { onSelect(null) },
                    label = { Text(words.wholeChip) },
                    modifier = Modifier.semantics { contentDescription = words.wholeName },
                )
            }
            items(scopes.entries, key = { it.number }) { entry ->
                val cd = if (entry.isLongest) {
                    stringResource(
                        R.string.act_scope_entry_starred,
                        words.nounTitle,
                        entry.number,
                        words.star.lowercase(),
                    )
                } else {
                    stringResource(R.string.act_scope_entry, words.nounTitle, entry.number)
                }
                FilterChip(
                    selected = selected == entry.number,
                    onClick = { onSelect(entry.number) },
                    label = {
                        Text(
                            Format.integer(entry.number),
                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                        )
                    },
                    leadingIcon = if (entry.isLongest) {
                        {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.semantics { contentDescription = cd },
                )
            }
        }
    }
}

/** Test tag of the stepper's "next" button: the QA renders step to a lap with it, as a finger. */
const val SCOPE_NEXT_TAG = "scope-next"

/** "‹ Lap 3 of 9 ›" in the floating toolbar: steps through the whole activity and its entries. */
@Composable
internal fun RunStepper(scopes: ScopeSet, selected: Int?, onSelect: (Int?) -> Unit) {
    val count = scopes.count
    val numbers = scopes.entries.map { it.number }
    val words = scopeWords(scopes)
    val motion = MaterialTheme.motionScheme
    val position = selected?.let { numbers.indexOf(it) } ?: -1
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { onSelect(if (position <= 0) null else numbers[position - 1]) },
            shapes = saltboardIconButtonShapes(),
            enabled = selected != null,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.act_scope_previous, words.noun),
            )
        }
        val current = scopes.scope(selected)
        val is24Hour = is24HourClock()
        val wholeLabel = "${words.wholeName} · ${words.count}"
        val announcement = if (current == null) {
            stringResource(R.string.act_scope_announce_whole, words.wholeName, words.count)
        } else {
            stringResource(
                R.string.act_scope_announce_entry,
                words.nounTitle,
                position + 1,
                count,
                if (current.isLongest) ", " + words.star.lowercase() else "",
                words.noun,
                // An entry without GPS says so, as its note does: the map draws no route for it.
                if (current.hasGps) "" else " " + stringResource(scopes.noun.noGps),
            )
        }
        val entryLabel = current?.let { entry ->
            listOfNotNull(
                stringResource(R.string.act_scope_entry_of, words.nounTitle, position + 1, count),
                if (entry.isLongest) words.star else null,
                entry.clockText(is24Hour),
            ).joinToString(" · ")
        }
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                val direction = if ((targetState ?: 0) >= (initialState ?: 0)) 1 else -1
                (
                    slideInHorizontally(motion.fastSpatialSpec()) { w -> direction * w / 3 } +
                        fadeIn(motion.defaultEffectsSpec())
                    ) togetherWith
                    (
                        slideOutHorizontally(motion.fastSpatialSpec()) { w -> -direction * w / 3 } +
                            fadeOut(motion.defaultEffectsSpec())
                        )
            },
            contentAlignment = Alignment.Center,
            label = "scope-label",
            modifier = Modifier
                .widthIn(min = 120.dp, max = 220.dp)
                .semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = announcement
                },
        ) { sel ->
            Text(
                if (sel == null) wholeLabel else entryLabel ?: wholeLabel,
                style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        IconButton(
            onClick = { onSelect(if (position < 0) numbers.first() else numbers[position + 1]) },
            shapes = saltboardIconButtonShapes(),
            enabled = numbers.isNotEmpty() && position < numbers.lastIndex,
            modifier = Modifier.testTag(SCOPE_NEXT_TAG),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.act_scope_next, words.noun),
            )
        }
    }
}
