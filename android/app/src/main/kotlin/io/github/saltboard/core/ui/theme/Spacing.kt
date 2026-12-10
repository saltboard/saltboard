// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.ui.unit.dp

/** Spacing tokens on the 4/8 dp grid (design.md 2.3). Use these instead of ad-hoc dp values. */
object SaltboardSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val s = 12.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    val xxl = 48.dp

    /** Screen side padding on compact width (24 dp from medium width up). */
    val gutter = 16.dp
    val gutterWide = 24.dp
    val cardPadding = 16.dp
    val cardGap = 12.dp
    val sectionGap = 24.dp
    val numberToLabel = 4.dp
}

/** Chart heights (design.md 5). */
object SaltboardSizes {
    val chartInCard = 160.dp
    val chartOnDetail = 200.dp
    val minTouchTarget = 48.dp
}
