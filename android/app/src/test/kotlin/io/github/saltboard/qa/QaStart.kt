// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.navigation.TopLevelDestination

/** Where a cold start opens the app: a [tab] and, for Trends, the [length] it shows. */
data class QaStart(
    val tab: TopLevelDestination = TopLevelDestination.Today,
    val length: TrendsPeriod? = null,
) {
    /** Trends with weeks or months. */
    constructor(length: TrendsPeriod) : this(TopLevelDestination.Trends, length)
}
