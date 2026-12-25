// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.rowDistance
import io.github.saltboard.core.ui.rowMetric
import io.github.saltboard.core.units.UnitSymbols
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.exposedTexts
import io.github.saltboard.testing.talkBackText
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The Activities row as drawn ([ActivityRow]) on a phone in [tag], with the formatting locale and
 * the unit symbols loaded the way `MainActivity` loads them: a walk of 1,700 m shows [walk] and a
 * pool swim of 1,500 m shows [swim], in the locale's separators and digits (#159: `1,7 km` in
 * German, never `1.7 km`), and a rowing machine session at 4 m/s shows the split [split], which
 * TalkBack reads as [spokenSplit] (#214), never as the symbol (#268). Grouping follows the JVM's
 * CLDR data, which Robolectric uses.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "w411dp-h914dp-mdpi",
    application = android.app.Application::class,
)
class ActivityRowLocaleTest(
    private val tag: String,
    private val walk: String,
    private val swim: String,
    private val split: String,
    private val spokenSplit: String,
) {
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The phone's language set before the activity starts, so its resources are [tag]'s. */
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val locale = Locale.forLanguageTag(tag)
                RuntimeEnvironment.setQualifiers("+b+${locale.language}+${locale.country}")
                base.evaluate()
            }
        }
    }.around(compose)

    @After
    fun tearDown() {
        AppLocale.unload()
        FormatSymbols.use()
        UnitSymbols.use(emptyMap())
    }

    @Test
    fun distancesUseTheAppLocale() {
        val locale = Locale.forLanguageTag(tag)
        AppLocale.load(FakeAppLanguage(system = listOf(tag)))
        val app = RuntimeEnvironment.getApplication()
        val config = Configuration(app.resources.configuration).apply { setLocale(locale) }
        FormatSymbols.load(app.createConfigurationContext(config).resources)
        val rows = listOf(
            item(1, "walking", 1_700.0),
            item(2, "lap_swimming", 1_500.0),
            item(3, "indoor_rowing", 2_000.0).copy(averageSpeed = 4.0),
        )
        compose.setContent {
            MaterialTheme {
                Column {
                    rows.forEach { ActivityRow(it, onClick = {}) }
                }
            }
        }
        // Drawn with the symbol; TalkBack hears the same number, in the locale's digits and
        // separators, with the unit in words (#278).
        assertEquals(walk, rowDistance(rows[0])?.text)
        assertEquals(swim, rowDistance(rows[1])?.text)
        listOf(walk, swim).forEachIndexed { i, text ->
            val spoken = rowNode("Activity ${i + 1}").talkBackText()
            val number = Bidi.strip(text).substringBeforeLast(' ')
            assertTrue("$number: $spoken", number in spoken)
            // The symbol itself, not the start of the word ("1,500 m" in "1,500 meters").
            val symbol = Regex(Regex.escape(text) + """(?!\p{L})""")
            assertFalse(spoken, symbol.containsMatchIn(spoken))
        }
        // The split is drawn as the symbol, and TalkBack hears it in words, never the symbol.
        assertEquals(split, rowMetric(rows[2])?.text)
        val row = rowNode("Activity 3")
        val spoken = row.talkBackText()
        assertTrue(spoken, spokenSplit in spoken)
        assertFalse(spoken, split in spoken)
        assertFalse(row.exposedTexts().toString(), row.exposedTexts().any { split in it })
    }

    /** The row of the activity [name], as accessibility gets it. */
    private fun rowNode(name: String) = compose.onAllNodes(
        hasClickAction() and hasContentDescription(name, substring = true),
        useUnmergedTree = true,
    ).onFirst().fetchSemanticsNode()

    private fun item(id: Long, type: String, meters: Double) = ActivityListItem(
        activityId = id,
        activityName = "Activity $id",
        activityType = ActivityType(typeKey = type),
        duration = 1_800.0,
        distance = meters,
    )

    companion object {
        private const val NBSP = '\u00A0'
        private const val NARROW_NBSP = '\u202F'
        private val FSI = Bidi.FSI
        private val PDI = Bidi.PDI
        private const val RLM = '\u200F'

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = listOf(
            arrayOf("de-DE", "1,7 km", "1.500 m", "2:05 /500 m", "2:05 pro 500 Meter"),
            arrayOf("pl-PL", "1,7 km", "1${NBSP}500 m", "2:05 /500 m", "2:05 na 500 metrów"),
            arrayOf(
                "fr-FR",
                "1,7 km",
                "1${NARROW_NBSP}500 m",
                "2:05 /500 m",
                "2:05 par 500 mètres",
            ),
            arrayOf("en-US", "1.7 km", "1,500 m", "2:05 /500 m", "2:05 per 500 meters"),
            arrayOf("it-IT", "1,7 km", "1.500 m", "2:05 /500 m", "2:05 ogni 500 metri"),
            arrayOf("nl-NL", "1,7 km", "1.500 m", "2:05 /500 m", "2:05 per 500 meter"),
            // The unit stands before the time ("per 500 meters, 2:05").
            arrayOf("ko-KR", "1.7 km", "1,500 m", "2:05 /500 m", "500미터당 2:05"),
            arrayOf("si-LK", "1.7 km", "1,500 m", "2:05 /500 m", "මීටර 500කට 2:05"),
            arrayOf("ta-IN", "1.7 km", "1,500 m", "2:05 /500 m", "500 மீட்டருக்கு 2:05"),
            // European Portuguese: the overrides on the Brazilian base keep "metros".
            arrayOf("pt-PT", "1,7 km", "1${NBSP}500 m", "2:05 /500 m", "2:05 por 500 metros"),
            // Arabic-Indic digits, the Arabic separators, the Arabic unit symbols (كم, م), and
            // one bidi isolate per value.
            arrayOf(
                "ar-EG",
                "${FSI}\u0661\u066B\u0667 \u0643\u0645$PDI",
                "${FSI}\u0661\u066C\u0665\u0660\u0660 \u0645$PDI",
                "${FSI}\u0662:\u0660\u0665 $RLM/\u0665\u0660\u0660 \u0645$PDI",
                "$RLM\u0662:\u0660\u0665 \u0644\u0643\u0644 \u0665\u0660\u0660 " +
                    "\u0645\u062A\u0631",
            ),
        )
    }
}
