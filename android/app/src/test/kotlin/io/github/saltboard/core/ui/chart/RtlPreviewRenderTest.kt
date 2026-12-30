// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.LocaleRule
import java.io.File
import java.time.LocalTime
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every chart of `core/ui/chart` in the `ar-XB` pseudo-locale (right to left), next to the
 * same chart forced left to right, and checks that the time axis mirrors (docs/ux-i18n.md 2.2, 6):
 * each chart gets one strong red mark at the *start* of its time axis, which must sit in the left
 * half in LTR and in the right half in RTL. Also renders directional icons and an isolated
 * duration for a visual check. Run on request only
 * (`gradle :app:testDebugUnitTest --tests '*RtlPreviewRenderTest*' -PrtlPreviews`, the
 * "RTL previews" workflow); the PNGs land in `app/build/rtl-previews/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "ar-rXB-ldrtl-w400dp-h4000dp-mdpi",
    application = android.app.Application::class,
)
class RtlPreviewRenderTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun chartsMirrorTheirTimeAxisInRtl() {
        val out = System.getProperty("rtlPreviews.out")
        assumeTrue("run with -PrtlPreviews", out != null)
        FormatSymbols.load(compose.activity.resources)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column(
                    Modifier
                        .testTag(ROOT)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Directed(LayoutDirection.Ltr)
                    Directed(LayoutDirection.Rtl)
                }
            }
        }
        compose.waitForIdle()

        val dir = File(out!!).apply { mkdirs() }
        val sheet = compose.onNodeWithTag(ROOT).captureToImage().asAndroidBitmap()
        save(sheet, File(dir, "ar-XB-charts.png"))

        val problems = mutableListOf<String>()
        for (chart in CHARTS) {
            for (direction in LayoutDirection.entries) {
                val tag = "$chart-$direction"
                val image = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
                val x = redCentroid(image)
                if (x == null) {
                    problems += "$tag: no start mark drawn"
                    continue
                }
                val atStart = if (direction == LayoutDirection.Rtl) x > 0.5f else x < 0.5f
                val at = "%.2f".format(x)
                if (!atStart) problems += "$tag: the time axis starts at $at of the width"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** All sample charts in [direction]; Arabic strings and digits either way (ar-XB). */
    @Composable
    private fun Directed(direction: LayoutDirection) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$direction", style = MaterialTheme.typography.titleMedium)
                val labels = (1..7).map { Format.integer(it) }
                SaltboardColumnChart(
                    values = listOf(10.0, 2.0, 3.0, 2.0, 4.0, 3.0, 2.0),
                    labels = labels,
                    highlightIndex = 0,
                    goal = 6.0,
                    color = RED,
                    modifier = Modifier.testTag("column-$direction"),
                )
                // Data only in the first fifth of the range: the line must start at the start edge.
                SaltboardLineChart(
                    x = listOf(0.0, 1.0, 2.0),
                    y = listOf(10.0, 2.0, 2.0),
                    xRange = 0.0..10.0,
                    color = RED,
                    areaFill = true,
                    referenceLines = listOf(ChartReferenceLine(6.0, "Goal")),
                    modifier = Modifier.testTag("line-$direction"),
                )
                SaltboardRangeBarChart(
                    lows = listOf(5.0) + List(6) { 40.0 },
                    highs = listOf(95.0) + List(6) { 60.0 },
                    labels = labels,
                    yRange = 0.0..100.0,
                    color = RED,
                    highlightIndex = 0,
                    modifier = Modifier.testTag("range-$direction"),
                )
                PeriodBars(
                    PeriodBarData(
                        values = listOf(10.0, null, null, null, null, null, null),
                        labels = labels,
                    ),
                    PeriodBarColors(RED, Color.White, Color.Black, Color.Gray),
                    height = 80.dp,
                    line = PeriodBarLine(List(7) { 6.0 }, "Goal"),
                    modifier = Modifier.testTag("period-$direction"),
                )
                SmallLine(
                    listOf(5.0, 6.0, 5.0, null, null, null, null),
                    minRange = 1.0,
                    color = RED,
                    dot = Color.Black,
                    modifier = Modifier.height(36.dp).testTag("small-line-$direction"),
                )
                SaltboardDivergingBarChart(
                    bars = listOf(DivergingBar(1.0, 4.0, DivergingBarStyle.Strong)) +
                        List(5) { DivergingBar(1.0, -1.0, DivergingBarStyle.Muted) },
                    span = 5.0,
                    color = RED,
                    upLabel = "faster",
                    downLabel = "slower",
                    topAxis = Format.minutesSeconds(300),
                    zeroAxis = Format.minutesSeconds(330),
                    bottomAxis = Format.minutesSeconds(360),
                    description = "",
                    modifier = Modifier.testTag("laps-$direction"),
                )
                SaltboardStackedBar(
                    segments = listOf(
                        SaltboardStackSegment(3.0, RED),
                        SaltboardStackSegment(1.0, Color.Blue),
                    ),
                    modifier = Modifier.testTag("stack-$direction"),
                )
                // Visual only: back/forward/trend icons mirror; durations stay one isolated run.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Text(
                        stringResource(
                            R.string.today_sleep_tonight,
                            Format.duration(27_000),
                        ),
                        Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null)
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        Modifier.width(24.dp),
                    )
                }
                val window = Format.timeWindow(LocalTime.of(22, 30), LocalTime.of(23, 15), false)
                Text(window)
                Row(Modifier.fillMaxWidth()) {
                    Text(Format.bpm(132) + " · " + Format.duration(3_900))
                }
            }
        }
    }

    private fun save(image: Bitmap, file: File) =
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** Mean x (0..1 of the width) of the strong red pixels, or null when there are none. */
    private fun redCentroid(image: Bitmap): Float? {
        var sum = 0L
        var count = 0
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                val p = image.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (r > 200 && g < 80 && b < 80) {
                    sum += x
                    count++
                }
            }
        }
        return if (count == 0) null else sum.toFloat() / count / image.width
    }

    private companion object {
        const val ROOT = "rtl-root"
        val RED = Color(0xFFFF0000)
        val CHARTS = listOf("column", "line", "range", "period", "small-line", "laps", "stack")
    }
}
