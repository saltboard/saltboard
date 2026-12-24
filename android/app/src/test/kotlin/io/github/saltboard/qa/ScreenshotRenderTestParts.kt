// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/**
 * The first of the four parts of [ScreenshotRenderTest]. The parts differ only in their cases; the
 * `*ScreenshotRenderTest*` filter of `qa-render.yml` matches their names.
 */
class ScreenshotRenderTestPart1(index: Int, name: String) : ScreenshotRenderTest(index, name) {
    companion object {
        @JvmStatic
        @Parameters(name = "{1}")
        fun cases(): List<Array<Any>> = part(0)
    }
}

/** Part 2 of [ScreenshotRenderTest]. */
class ScreenshotRenderTestPart2(index: Int, name: String) : ScreenshotRenderTest(index, name) {
    companion object {
        @JvmStatic
        @Parameters(name = "{1}")
        fun cases(): List<Array<Any>> = part(1)
    }
}

/** Part 3 of [ScreenshotRenderTest]. */
class ScreenshotRenderTestPart3(index: Int, name: String) : ScreenshotRenderTest(index, name) {
    companion object {
        @JvmStatic
        @Parameters(name = "{1}")
        fun cases(): List<Array<Any>> = part(2)
    }
}

/** Part 4 of [ScreenshotRenderTest]. */
class ScreenshotRenderTestPart4(index: Int, name: String) : ScreenshotRenderTest(index, name) {
    companion object {
        @JvmStatic
        @Parameters(name = "{1}")
        fun cases(): List<Array<Any>> = part(3)
    }
}
