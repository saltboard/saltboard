// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [SegmentedGroup] gives every row the shapes of its place, also when a row comes or goes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SegmentedGroupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theRowsAreCounted() {
        var extra by mutableStateOf(false)
        val drawn = mutableMapOf<String, Shape>()
        val expected = mutableMapOf<Int, List<Shape>>()
        compose.setContent {
            (1..3).forEach { count ->
                expected[count] =
                    List(count) { ListItemDefaults.segmentedShapes(it, count).shape }
            }
            SegmentedGroup {
                row { drawn["first"] = it.shape }
                if (extra) row { drawn["extra"] = it.shape }
                row { drawn["last"] = it.shape }
            }
            SegmentedGroup { row { drawn["only"] = it.shape } }
        }
        fun shapes(vararg rows: String) = compose.runOnIdle { rows.map { drawn[it] } }
        assertEquals(expected[2], shapes("first", "last"))
        assertEquals(expected[1], shapes("only"))
        extra = true
        assertEquals(expected[3], shapes("first", "extra", "last"))
        extra = false
        assertEquals(expected[2], shapes("first", "last"))
    }
}
