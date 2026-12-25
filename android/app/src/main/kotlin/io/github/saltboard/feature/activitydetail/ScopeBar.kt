// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.ChoiceChip
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers

/**
 * Accent of the longest wave on the map and in the list: amber, distinct from every activity color and
 * visible on both the light and the dark basemap (always paired with the "Longest" label).
 */
internal val LONGEST_RUN_ACCENT = Color(0xFFE38A00)

/** Words of a [ScopeSet]: its noun in both cases, the whole and its chip, the star's word, the count. */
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
        ScopeNoun.Wave -> stringResource(R.string.act_noun_wave) to
            stringResource(R.string.act_noun_wave_title)

        ScopeNoun.Run -> stringResource(R.string.act_noun_run) to
            stringResource(R.string.act_noun_run_title)

        ScopeNoun.Lap -> stringResource(R.string.act_noun_lap) to
            stringResource(R.string.act_noun_lap_title)

        ScopeNoun.Split -> stringResource(R.string.act_noun_split) to
            stringResource(R.string.act_noun_split_title)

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
        ScopeNoun.Wave -> pluralStringResource(R.plurals.act_count_waves, set.count, set.count)

        ScopeNoun.Run -> pluralStringResource(R.plurals.act_count_runs, set.count, set.count)

        ScopeNoun.Lap -> pluralStringResource(R.plurals.act_count_laps, set.count, set.count)

        ScopeNoun.Split -> pluralStringResource(R.plurals.act_count_splits, set.count, set.count)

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
            when (set.noun) {
                ScopeNoun.Wave -> R.string.act_wave_longest
                ScopeNoun.Run -> R.string.act_run_longest
                else -> R.string.act_laps_fastest
            },
        ),
        count = count,
    )
}

/** What the strong card says about its scope: two lines, and one text for TalkBack. */
internal data class ScopeText(val title: String, val detail: String?, val spoken: String)

/** "Whole run · 9 laps", or "Lap 3 of 9 · Fastest" with "7:12 – 7:19 AM" for the [selected] entry. */
@Composable
internal fun scopeText(scopes: ScopeSet, selected: RunScope?): ScopeText {
    val words = scopeWords(scopes)
    if (selected == null) {
        return ScopeText(
            title = "${words.wholeName} · ${words.count}",
            detail = null,
            spoken = stringResource(
                R.string.act_scope_announce_whole,
                words.wholeName,
                words.count,
            ),
        )
    }
    val place = scopes.entries.indexOf(selected) + 1
    val entry =
        stringResource(R.string.act_scope_entry_of, words.nounTitle, place, scopes.count)
    return ScopeText(
        title = if (selected.isLongest) "$entry · ${words.star}" else entry,
        detail = selected.clockText(is24HourClock()),
        spoken = stringResource(
            R.string.act_scope_announce_entry,
            words.nounTitle,
            place,
            scopes.count,
            if (selected.isLongest) ", " + words.star.lowercase() else "",
            words.noun,
            // An entry without GPS says so, as its note does: the map draws no route for it.
            if (selected.hasGps) "" else " " + stringResource(scopes.noun.noGps),
        ),
    )
}

/** Test tag of the row of chips, and with the place of an entry (from 1) after it, of its chip. */
const val SCOPE_CHIPS_TAG = "scope-chips"

/**
 * The one selector of a lap, wave, split or interval (docs/ux-activity-extras.md 2.3): a row of chips,
 * the whole activity, then 1 to n with a star on the longest wave or the fastest lap. The strong
 * card, the map, the charts and the marked row of the table follow it. The chosen chip is scrolled
 * into view and has a cross: a second tap shows the whole activity again.
 */
@Composable
internal fun ScopeBar(scopes: ScopeSet, selected: Int?, onSelect: (Int?) -> Unit) {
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
    LazyRow(
        modifier = Modifier.edgeSpring(edge, edgeHaptics).testTag(SCOPE_CHIPS_TAG),
        state = chipState,
        contentPadding = PaddingValues(horizontal = SaltboardSpacing.gutter),
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        overscrollEffect = null,
    ) {
        item(key = "whole") {
            ChoiceChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                canUndo = false,
                // The label is read by the full name alone, never "Whole session, Session".
                label = {
                    Text(
                        words.wholeChip,
                        modifier = Modifier.clearAndSetSemantics {
                            contentDescription = words.wholeName
                        },
                    )
                },
            )
        }
        itemsIndexed(scopes.entries, key = { _, entry -> entry.number }) { i, entry ->
            EntryChip(
                entry,
                words,
                chosen = selected == entry.number,
                onSelect = onSelect,
                modifier = Modifier.testTag("$SCOPE_CHIPS_TAG${i + 1}"),
            )
        }
    }
}

/** The chip of one [entry]; while it is [chosen] a tap goes back to the whole activity. */
@Composable
private fun EntryChip(
    entry: RunScope,
    words: ScopeWords,
    chosen: Boolean,
    onSelect: (Int?) -> Unit,
    modifier: Modifier,
) {
    val description = if (entry.isLongest) {
        stringResource(
            R.string.act_scope_entry_starred,
            words.nounTitle,
            entry.number,
            words.star.lowercase(),
        )
    } else {
        stringResource(R.string.act_scope_entry, words.nounTitle, entry.number)
    }
    val showWhole = stringResource(R.string.act_lap_show_whole)
    ChoiceChip(
        selected = chosen,
        onClick = { onSelect(entry.number.takeUnless { chosen }) },
        label = {
            Text(
                Format.integer(entry.number),
                modifier = Modifier.clearAndSetSemantics { contentDescription = description },
                style = MaterialTheme.typography.labelLarge.tabularNumbers(),
            )
        },
        // The label of the tap alone: its action is the chip's own.
        modifier = if (chosen) {
            modifier.semantics { onClick(label = showWhole, action = null) }
        } else {
            modifier
        },
        leadingIcon = chipIcon(Icons.Filled.Star).takeIf { entry.isLongest },
        trailingIcon = chipIcon(Icons.Filled.Close).takeIf { chosen },
    )
}

/** Decorative: the chip's description and the label of its tap say what it means. */
private fun chipIcon(icon: ImageVector): @Composable () -> Unit = {
    Icon(icon, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
}
