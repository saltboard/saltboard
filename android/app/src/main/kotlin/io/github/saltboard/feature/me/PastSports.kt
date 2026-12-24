// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.MetricListRow
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.quietRowDetailStyle
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.sportName
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.icon
import io.github.saltboard.data.activities.ActivityIndex
import io.github.saltboard.data.activities.IndexedActivity
import io.github.saltboard.data.activities.PastSport
import io.github.saltboard.data.activities.SportsInUse
import io.github.saltboard.data.repository.GarminRepository
import java.time.LocalDate

/**
 * The sports that are over on [today] ([SportsInUse]), as far as the phone knows them without
 * asking Garmin: from an [index] that was read to its end, and the lists of the days since then that
 * are in the cache. Empty when one of those days is not known, as the sport could be back, and with
 * an index older than [MAX_DAYS_SINCE] days. An index of today is enough by itself, but a list of
 * today in the cache can hold an activity recorded after it was read. Garmin's leftovers ("Other")
 * are no sport by name.
 */
internal suspend fun GarminRepository.pastSports(
    index: ActivityIndex?,
    today: LocalDate,
): List<PastSport> {
    val read = index?.wholeOn ?: return emptyList()
    if (read.isBefore(today.minusDays(MAX_DAYS_SINCE))) return emptyList()
    val later = DateRange(minOf(read, today), today).days().map { day ->
        cachedOnly { activitiesIn(DateRange.day(day)) }
            ?: if (read.isBefore(today)) return emptyList() else emptyList()
    }
    val entries = index.entries + later.flatten().map(IndexedActivity::from)
    return SportsInUse.of(entries, today).past.filter { it.group != ActivityGroup.Other }
}

/** An index read before that says too little about now. */
internal const val MAX_DAYS_SINCE = 14L

/**
 * "Not recently": the sports of earlier times with the month of their last activity, as quiet as
 * the other rows at the end of the page. A tap opens the list of that sport.
 */
@Composable
internal fun PastSportsRows(
    sports: List<PastSport>,
    onOpen: (ActivityGroup) -> Unit,
    modifier: Modifier = Modifier,
) = Column(
    modifier
        .fillMaxWidth()
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
        .padding(vertical = SaltboardSpacing.xs),
) {
    WholeWordsText(
        stringResource(R.string.sports_not_recently),
        MaterialTheme.typography.titleSmall,
        Modifier
            .padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xxs)
            .semantics { heading() },
    )
    sports.forEach { sport ->
        val name = sportName(sport.group)
        val last = stringResource(
            R.string.sports_last,
            Format.date(sport.last, DateSkeleton.MONTH_YEAR),
        )
        MetricListRow(
            spoken = spokenParts(name, last),
            onOpen = { onOpen(sport.group) },
            clickLabel = R.string.activities_show,
            leading = {
                Icon(
                    sport.group.icon(),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = SaltboardTheme.colors.forActivity(sport.group),
                )
            },
            main = {
                WholeWordsText(name, MaterialTheme.typography.titleSmall)
                WholeWordsText(
                    last,
                    quietRowDetailStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            aside = {},
        )
    }
}
