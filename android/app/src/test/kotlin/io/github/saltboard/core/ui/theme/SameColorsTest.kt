// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.material3.ColorScheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** Schemes are compared by all their colours, also by those that a new Material version adds. */
class SameColorsTest {
    @Test
    fun everyColorOfASchemeIsCompared() {
        // A Color is a Long for the JVM; its getters have a hash in their names.
        val colors = ColorScheme::class.java.methods.filter {
            it.name.startsWith("get") &&
                it.returnType == Long::class.javaPrimitiveType &&
                it.parameterCount == 0
        }
        val inScheme = colors.map { it.invoke(SaltboardLightColors) as Long }
        val compared = SaltboardLightColors.roles().map { it.value.toLong() }
        assertEquals(inScheme.sorted(), compared.sorted())
    }
}
