// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.navigation.ShortNavBarLabelsRenderTest
import io.github.saltboard.qa.QaRequest
import org.robolectric.RuntimeEnvironment

/**
 * The phone and the app in a shipped [language] (its resources, formats and direction), in a window
 * of the [window] qualifiers where the usual one does not fit the test. Outside the compose rule,
 * so it is set before the activity starts.
 */
class ShippedLanguageRule(private val language: String, private val window: String? = null) :
    LocaleRule(phone = QaRequest.systemLocale(language).toLanguageTag()) {
    override fun before() {
        super.before()
        RuntimeEnvironment.setQualifiers(ShortNavBarLabelsRenderTest.qualifiers(language))
        window?.let { RuntimeEnvironment.setQualifiers("+$it") }
        FormatSymbols.load(RuntimeEnvironment.getApplication().resources)
    }
}

/** Every shipped language, as the parameters of a test class that runs once for each. */
fun shippedLanguages(): List<Array<Any>> = AppLocale.SHIPPED.map { arrayOf<Any>(it) }

/** A window to lay a component out in; its name is the test tag of what [InWindow] shows. */
data class WindowSize(val widthDp: Int, val fontScale: Float) {
    companion object {
        /** The phones and font sizes every component of the new look is measured at. */
        val PHONES = listOf(320, 360, 411).flatMap { width ->
            listOf(1f, 1.3f, 2f).map { WindowSize(width, it) }
        }
    }
}

/** [content] in the app's theme as in a window of [size], whatever the test's own window is. */
@Composable
fun InWindow(size: WindowSize, content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    val window = object : WindowInfo {
        override val isWindowFocused: Boolean = true
        override val containerSize = (size.widthDp * density).toInt().let { IntSize(it, 2 * it) }
    }
    CompositionLocalProvider(
        LocalDensity provides Density(density, size.fontScale),
        LocalWindowInfo provides window,
    ) {
        SaltboardTheme(darkTheme = false, dynamicColor = false) {
            Column(Modifier.testTag(size.toString()).requiredWidth(size.widthDp.dp)) { content() }
        }
    }
}

/** Where the node lies, also outside the test's window (`boundsInRoot` is clipped to it). */
val SemanticsNode.wholeBounds: Rect get() = Rect(positionInRoot, size.toSize())
