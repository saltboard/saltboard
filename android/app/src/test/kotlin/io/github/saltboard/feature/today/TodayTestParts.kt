// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.DaySnapshot
import io.github.saltboard.data.repository.Part
import java.io.IOException
import java.time.ZoneId

/**
 * The parts of a day whose requests have all settled: the parts of [snapshot] and the [context]
 * (null = its request failed).
 */
internal fun settledParts(snapshot: DaySnapshot, context: TodayContext?): TodayParts = TodayParts(
    date = snapshot.date,
    summary = snapshot.summary,
    sleep = snapshot.sleep,
    hrv = snapshot.hrv,
    heartRate = snapshot.heartRate,
    bodyBattery = snapshot.bodyBattery,
    activities = snapshot.activities,
    weighIns = snapshot.weighIns,
    context = context?.let { Part.Loaded(it) }
        ?: Part.Failed(GarminException.Network(IOException("synthetic"))),
)

/** The model of a fully settled day ([settledParts]). */
internal fun TodayModelBuilder.build(
    snapshot: DaySnapshot,
    context: TodayContext?,
    zone: ZoneId,
): TodayModel = build(settledParts(snapshot, context), zone)
