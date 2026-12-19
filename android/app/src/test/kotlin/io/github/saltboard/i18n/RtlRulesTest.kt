// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Right-to-left rules that code review would otherwise have to catch (docs/ux-i18n.md 2.2):
 *
 * - directional icons (arrows, chevrons, trends, "open in") come from `Icons.AutoMirrored`, so
 *   they flip in Arabic; art, logos and progress rings are drawn without auto-mirroring;
 * - layouts use start/end, never the absolute left/right APIs;
 * - every chart in `core/ui/chart` that draws on a `Canvas` maps x through the layout direction
 *   ([PlotSpan] or `LayoutDirection`), because `Canvas` does not mirror by itself (a chart drawn
 *   through `ChartCanvas` is mapped there);
 * - right-to-left translations: a string whose first strong character is Latin or a placeholder
 *   starts with U+200F RIGHT-TO-LEFT MARK, so the paragraph still reads right to left; unit symbols
 *   are distinct, so `MeasureUnit.fromSymbol` can read them back.
 */
class RtlRulesTest {
    private val res: File = listOf(File("src/main/res"), File("app/src/main/res"))
        .first { it.isDirectory }
    private val sources: File = res.resolveSibling("kotlin")
    private val code: List<File> by lazy {
        sources.walkTopDown().filter { it.extension == "kt" }.toList()
    }

    @Test
    fun directionalIconsAutoMirror() {
        val bad = code.flatMap { file ->
            DIRECTIONAL_ICON.findAll(file.readText()).map { "${file.name}: ${it.value}" }.toList()
        }
        assertTrue("Use Icons.AutoMirrored.* for: $bad", bad.isEmpty())
    }

    @Test
    fun noAbsoluteLeftOrRightLayout() {
        val bad = code.flatMap { file ->
            ABSOLUTE_LAYOUT.findAll(file.readText()).map { "${file.name}: ${it.value}" }.toList()
        }
        assertTrue("Use start/end instead of: $bad", bad.isEmpty())
    }

    @Test
    fun customVectorArtDoesNotAutoMirror() {
        // Sport scenes and metric icons are pictures (a surfer riding right is not "forward").
        val bad = code.filter { file ->
            file.readText().let { "ImageVector.Builder(" in it && "autoMirror = true" in it }
        }
        assertTrue("Art must not auto-mirror: ${bad.map { it.name }}", bad.isEmpty())
    }

    @Test
    fun everyChartFollowsTheLayoutDirection() {
        val charts = File(sources, "io/github/saltboard/core/ui/chart").listFiles().orEmpty()
            .filter { it.extension == "kt" && CANVAS.containsMatchIn(it.readText()) }
        assertTrue("no charts found", charts.isNotEmpty())
        val bad = charts.filterNot { f ->
            f.readText().let { "PlotSpan" in it || "LayoutDirection" in it }
        }
        assertTrue("Map x through PlotSpan: ${bad.map { it.name }}", bad.isEmpty())
    }

    @Test
    fun rightToLeftStringsStartRightToLeft() {
        val problems = mutableListOf<String>()
        for (dir in rtlFolders()) {
            for ((name, text) in texts(dir)) {
                if (text.startsWith(RLM) || ARABIC.find(text) == null) continue
                val first = FIRST_STRONG.find(text)?.value ?: continue
                if (!ARABIC.matches(first)) problems += "${dir.name}: $name starts with '$first'"
            }
        }
        assertTrue("Start these with &#x200F;:\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    @Test
    fun rightToLeftUnitSymbolsAreDistinct() {
        for (dir in rtlFolders()) {
            val symbols = texts(dir).filter { it.first.startsWith("unit_symbol_") }
            val dupes = symbols.groupBy { it.second }.filterValues { it.size > 1 }
            assertTrue("${dir.name}: shared unit symbols $dupes", dupes.isEmpty())
        }
    }

    private fun rtlFolders(): List<File> =
        res.listFiles { f -> f.isDirectory && f.name.substringAfter("values-", "") in RTL_FOLDERS }
            .orEmpty().toList()

    /** Every string and plural item of [dir] as (name, text). */
    private fun texts(dir: File): List<Pair<String, String>> {
        val factory = DocumentBuilderFactory.newInstance()
        return dir.listFiles { f -> f.name.startsWith("strings") }.orEmpty().flatMap { file ->
            val root = factory.newDocumentBuilder().parse(file).documentElement
            val strings = root.getElementsByTagName("string").let { list ->
                (0 until list.length).map { list.item(it) as Element }
                    .map { it.getAttribute("name") to it.textContent }
            }
            val items = root.getElementsByTagName("item").let { list ->
                (0 until list.length).map { list.item(it) as Element }.map {
                    val plural = (it.parentNode as Element).getAttribute("name")
                    "$plural/${it.getAttribute("quantity")}" to it.textContent
                }
            }
            strings + items
        }
    }

    private companion object {
        const val RLM = '‏'

        /** `values-<lang>` folders of right-to-left languages. */
        val RTL_FOLDERS = setOf("ar", "fa", "iw", "he", "ur")

        val ARABIC = Regex("[؀-ۿ]")

        /** A Compose `Canvas(` call; not `ChartCanvas(`, which maps x itself. */
        val CANVAS = Regex("""(?<!\w)Canvas\(""")

        /** The first letter, placeholder or opening sign: it decides the paragraph direction. */
        val FIRST_STRONG = Regex("[A-Za-z؀-ۿ%≈«]")

        /** Material icons that point left or right but are not taken from `Icons.AutoMirrored`. */
        val DIRECTIONAL_ICON = Regex(
            """Icons\.(?:Default|Filled|Outlined|Rounded|Sharp|TwoTone)\.""" +
                """(?:ArrowBack\w*|ArrowForward\w*|KeyboardArrowLeft|KeyboardArrowRight|""" +
                """Chevron(?:Left|Right)|NavigateBefore|NavigateNext|Trending(?:Up|Down|Flat)|""" +
                """OpenInNew|Send|Logout|Login|ExitToApp|Undo|Redo|List|Sort|Help\w*|""" +
                """DirectionsRun|DirectionsWalk|DirectionsBike|LastPage|FirstPage|ReadMore)\b""",
        )

        /** Absolute (not mirrored) layout APIs. */
        val ABSOLUTE_LAYOUT = Regex(
            """\b(?:Arrangement\.Absolute|AbsoluteAlignment|absolutePadding|absoluteOffset|""" +
                """TextAlign\.Left|TextAlign\.Right)\b""",
        )
    }
}
