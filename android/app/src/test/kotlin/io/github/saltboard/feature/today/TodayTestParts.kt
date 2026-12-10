// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.Part
import java.io.IOException
import java.time.ZoneId

/**
 * The model of a day whose requests have all settled: the day's own [parts] and the [context]
 * (null = its request failed).
 */
internal fun TodayModelBuilder.build(
    parts: TodayParts,
    context: TodayContext?,
    zone: ZoneId,
): TodayModel = build(
    parts.copy(
        context = context?.let { Part.Loaded(it) }
            ?: Part.Failed(GarminException.Network(IOException("synthetic"))),
    ),
    zone,
)
