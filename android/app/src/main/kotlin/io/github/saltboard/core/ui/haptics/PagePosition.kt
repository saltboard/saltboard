// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.haptics

/**
 * A scroll position (in pages, `currentPage + currentPageOffsetFraction`) this close to a whole
 * page is on that page: a settle ends a float rounding away from it.
 */
const val PAGE_EPSILON = 0.001f
