// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import io.github.saltboard.R
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.exposedTexts
import io.github.saltboard.testing.talkBackText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads for a stat tile of the activity detail ([StatTile]), from the tile's node as
 * accessibility gets it (#260): a pace per meters in words, "Average pace, 3:04 per 100 meters" and
 * "Average split, 2:05 per 500 meters", once, and the visible symbol ("/100 m") nowhere in the tile;
 * every other unit in words as well (#285).
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h914dp-mdpi",
    application = android.app.Application::class,
)
class StatTileTalkBackTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-US")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aSwimPaceTileReadsThePacePer100Meters() {
        val pace = ActivityFormat.pacePerLength(100.0 / 184, PaceLength.Swim100m)!!
        assertTileReads(
            StatItem(R.string.act_stat_avg_pace, pace),
            "Average pace, 3:04 per 100 meters",
        )
    }

    /** A swim in a yard pool: pace, distance and stroke distance in yards, in words. */
    @Test
    fun aYardPoolSwimTileReadsThePacePer100Yards() {
        val pace = ActivityFormat.pacePerLength(91.44 / 184, PaceLength.Swim100yd)!!
        assertTileReads(
            StatItem(R.string.act_stat_avg_pace, pace),
            "Average pace, 3:04 per 100 yards",
        )
    }

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h914dp-mdpi")
    fun polishYardsAgreeWithTheirNumber() {
        locales.usePhone("pl-PL")
        val distances = listOf(1.0, 22.0, 25.0).map {
            ActivityFormat.length(it * 0.9144, LengthUnit.Yards)!!
        }
        val stroke = StatValue("1,25", LengthUnit.Yards.measureUnit.symbol)
        compose.setContent {
            MaterialTheme {
                Column {
                    (distances + stroke).forEach {
                        StatTile(StatItem(R.string.act_stat_distance, it))
                    }
                }
            }
        }
        listOf("1 jard", "22 jardy", "25 jardów", "1,25 jarda").forEach { words ->
            assertTrue(words, tile(words).talkBackText().endsWith(", $words"))
        }
    }

    @Test
    fun aRowingSplitTileReadsTheSplitPer500Meters() {
        val split = ActivityFormat.pacePerLength(4.0, PaceLength.Rowing500m)!!
        assertTileReads(
            StatItem(R.string.act_stat_avg_split, split),
            "Average split, 2:05 per 500 meters",
        )
    }

    /** Every unit a tile can show is read in words, once, and its symbol never reaches TalkBack. */
    @Test
    fun otherTilesReadTheirUnitInWords() {
        val tiles = listOf(
            ActivityFormat.bpm(141.0)!! to "141 beats per minute",
            StatValue("162", "W") to "162 watts",
            StatValue("640", Format.kcalSymbol()) to "640 kilocalories",
            StatValue("22", Format.minutesSymbol()) to "22 minutes",
            StatValue("154", "spm") to "154 steps per minute",
        )
        compose.setContent {
            MaterialTheme {
                Column { tiles.forEach { StatTile(StatItem(R.string.act_stat_avg_hr, it.first)) } }
            }
        }
        val nodes = compose.onAllNodes(
            hasContentDescription("Average heart rate", substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertEquals(tiles.size, nodes.size)
        nodes.zip(tiles).forEach { (node, tile) ->
            node.assertReadsOnly("Average heart rate, ${tile.second}")
        }
    }

    /** A swim's "spm" is strokes, not steps. */
    @Test
    fun aStrokeRateTileReadsStrokes() =
        assertTileReads(strokeRate(22), "Stroke rate, 22 strokes per minute")

    @Test
    @Config(qualifiers = "pl-rPL-w411dp-h914dp-mdpi")
    fun polishRatesAgreeWithTheirNumber() {
        locales.usePhone("pl-PL")
        assertRatesRead("22 ruchy na minutę", "22 kroki na minutę")
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h914dp-mdpi")
    fun russianRatesAgreeWithTheirNumber() {
        locales.usePhone("ru-RU")
        assertRatesRead("22 гребка в минуту", "22 шага в минуту")
    }

    private fun strokeRate(value: Int) =
        StatItem(R.string.act_stat_stroke_rate, StatValue("$value", CADENCE_SYMBOL))

    /** How the tiles of a stroke rate and of a cadence of 22 read their value. */
    private fun assertRatesRead(strokes: String, steps: String) {
        val cadence = StatItem(R.string.act_stat_cadence, StatValue("22", CADENCE_SYMBOL))
        compose.setContent {
            MaterialTheme {
                Column {
                    StatTile(strokeRate(22))
                    StatTile(cadence)
                }
            }
        }
        listOf(strokes, steps).forEach { words ->
            val spoken = tile(words).talkBackText()
            assertTrue(spoken, spoken.endsWith(", $words"))
        }
    }

    /**
     * A tile with an info sheet (wrist HR in water) keeps its tap after `clearAndSetSemantics`: the
     * click action with its label "Show details" on the tile's node, and the caveat read with it.
     */
    @Test
    fun aTappableTileKeepsItsClickActionAndCaveat() {
        val hr = StatItem(R.string.act_stat_avg_hr, ActivityFormat.bpm(141.0)!!, dimmed = true)
        assertEquals(StatInfo.WaterHeartRate, hr.info)
        compose.setContent { MaterialTheme { StatTile(hr) } }
        val node = tile("Average heart rate")
        val click = node.config.getOrNull(SemanticsActions.OnClick)
        assertNotNull("click action", click)
        assertEquals("Show details", click!!.label)
        assertEquals(Role.Button, node.config.getOrNull(SemanticsProperties.Role))
        val spoken = node.talkBackText()
        assertTrue(spoken, spoken.startsWith("Average heart rate, 141"))
        assertTrue(spoken, spoken.endsWith(", Wrist heart rate is less accurate in water"))
    }

    /** The sheet of a tile names it, and explains it, in whole words too. */
    @Test
    fun theSheetOfATileIsReadInWholeWords() {
        val hr = StatItem(R.string.act_stat_avg_hr, ActivityFormat.bpm(141.0)!!, dimmed = true)
        compose.setContent { MaterialTheme { StatInfoSheet(hr, surfArt = false) {} } }
        listOf("Average heart rate", "Average heart rate is the average over").forEach {
            val read = compose.onAllNodes(
                hasContentDescription(it, substring = true),
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
            assertTrue(it, read.isNotEmpty())
        }
    }

    private fun assertTileReads(item: StatItem, spoken: String) {
        compose.setContent { MaterialTheme { StatTile(item) } }
        val tile = tile(spoken.substringBefore(","))
        assertEquals(spoken, tile.talkBackText())
        val texts = tile.exposedTexts()
        assertFalse(texts.toString(), texts.any { "/" in it })
    }

    /** The tile's own node in the unmerged tree: the one whose description starts with [label]. */
    private fun tile(label: String) = compose.onAllNodes(
        hasContentDescription(label, substring = true),
        useUnmergedTree = true,
    ).onFirst().fetchSemanticsNode()
}
