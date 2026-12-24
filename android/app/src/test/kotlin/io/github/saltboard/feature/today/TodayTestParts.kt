// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.repository.Part
import java.io.IOException
import java.time.ZoneId

/** The 28 days before a day and the day itself, as the two requests of the context bring them. */
internal class TodayContext(val days: List<DailySummaryV2>, val sleep: List<DailySleep>)

/**
 * The model of a day whose requests have all settled: the day's own [parts] and the [context]
 * (null = its requests failed).
 */
internal fun TodayModelBuilder.build(
    parts: TodayParts,
    context: TodayContext?,
    zone: ZoneId,
): TodayModel {
    val failed = Part.Failed(GarminException.Network(IOException("synthetic")))
    return build(
        parts.copy(
            context = context?.let { Part.Loaded(it.days) } ?: failed,
            nights = context?.let { Part.Loaded(it.sleep) } ?: failed,
        ),
        zone,
    )
}
