// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The package rules of `android/docs/architecture.md` §2, checked on every import (and fully
 * qualified reference) in `src/main/kotlin`:
 *
 * - a feature never uses another feature;
 * - a feature uses only `core.*`, `data.repository`, `data.model`, `data.error`, `R`, `BuildConfig`
 *   and the documented public types ([FEATURE_PUBLIC_TYPES], [PACKAGE_FEATURES]);
 * - `core.*` never uses `di`, `feature` or `navigation`;
 * - `core.ui` uses no `data` package except `data.model` and `data.error`, and the pure `core`
 *   packages never use `core.ui`;
 * - a package of `core.ui` uses only those before it in [UI_LAYERS] (android/docs/patterns.md
 *   "Shared UI");
 * - `data.*` never uses `core.ui`, `feature` or `navigation`;
 * - `data.network` and `data.request` never use `data.repository`, which is built on them;
 * - `data.model` and `data.error` use no other `data` package except `data.json`;
 * - `di` never uses `feature` or `navigation`.
 *
 * Known violations are listed in `src/test/resources/architecture-allowlist.txt`, one per line
 * with the issue that removes it (`#1` or higher). The test fails on a violation that is not
 * listed and on a listed one that no longer exists, so the list only shrinks.
 *
 * Paging goes through the shared pager (#49, android/docs/design.md §2.4): a raw `HorizontalPager`
 * only in [SHARED_PAGER], and a hand-written drag gesture (any direction: a gesture cannot be
 * told apart from a swipe by name alone) only where a drag is not paging ([DRAG_ALLOWED]: chart
 * scrubbing, the floating tab bar's lens and the rows of "Arrange Today").
 *
 * Rounded corners come only from the corner source (#42, android/docs/design.md §2.3 "Smooth
 * corners"): no `RoundedCornerShape`, `CircleShape`, `drawRoundRect`, `RoundRect` or
 * `CornerRadius` outside [CORNER_SOURCE], so rounded rectangles follow the corner style and fully
 * rounded elements have round ends.
 *
 * The experimental Material 3 Expressive APIs are opted into only in [EXPRESSIVE_FILES]
 * (android/AGENTS.md), so a change of such an API touches one file.
 *
 * The frame of a page and the place of a row in its group are built once ([ONE_PLACE],
 * android/docs/patterns.md "A page of Settings").
 *
 * MapLibre is used only in [MAPLIBRE_FILES] (#234), which check `LocalMapEngine` or
 * `AppContainer.mapEngine` first: anywhere else a MapLibre call would crash the JVM renders and
 * tests, where its native library does not load.
 *
 * `LocalAppContainer` is read only in [VIEW_MODEL_FACTORY] and `navigation/` (#17): a screen gets
 * its ViewModel from `saltboardViewModel` and everything else as parameters, so it can be previewed
 * and Compose-tested without a container.
 */
class ArchitectureRulesTest {
    private val root: File = listOf(File("src/main/kotlin"), File("app/src/main/kotlin"))
        .first { it.isDirectory }
        .resolve(BASE_PACKAGE.replace('.', '/'))

    private val violations: Set<Entry> by lazy {
        dependencies().mapNotNull { dep ->
            violation(dep.sourcePackage, dep.target)?.let { Entry(dep.file, dep.target) }
        }.toSet()
    }

    private val allowlist: List<Entry> by lazy { readAllowlist() }

    @Test
    fun noViolationOutsideTheAllowlist() {
        val new = violations - allowlist.toSet()
        assertTrue(
            "Package rules broken (android/docs/architecture.md §2):\n" +
                new.sorted().joinToString("\n") { "${it.line()}  (${violationOf(it)})" },
            new.isEmpty(),
        )
    }

    @Test
    fun everyAllowlistEntryIsStillNeeded() {
        val stale = allowlist.toSet() - violations
        assertTrue(
            "Remove these lines from $ALLOWLIST, they no longer match a violation:\n" +
                stale.sorted().joinToString("\n") { it.line() },
            stale.isEmpty(),
        )
    }

    @Test
    fun allowlistHasNoDuplicates() {
        val dupes = allowlist.groupBy { it }.filterValues { it.size > 1 }.keys
        assertTrue("Duplicate lines in $ALLOWLIST: $dupes", dupes.isEmpty())
    }

    @Test
    fun allowlistLinesNeedAnIssueNumber() {
        assertEquals(
            Entry("feature/x/A.kt", "data.network.GarminException"),
            parseAllowlistLine("feature/x/A.kt -> data.network.GarminException #10"),
        )
        listOf(
            "feature/x/A.kt -> data.network.GarminException #0",
            "feature/x/A.kt -> data.network.GarminException #07",
            "feature/x/A.kt -> data.network.GarminException #",
            "feature/x/A.kt -> data.network.GarminException",
        ).forEach { line ->
            val error = assertThrows(IllegalStateException::class.java) {
                parseAllowlistLine(line)
            }
            assertTrue(
                "'$line' is not in the message: ${error.message}",
                error.message.orEmpty().contains("'$line'"),
            )
        }
    }

    @Test
    fun pagingGoesThroughTheSharedPager() {
        val found = root.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            pagingViolations(file.relativeTo(root).invariantSeparatorsPath, file.readText())
        }.toList()
        assertTrue(
            "Use SaltboardHorizontalPager for paging, no raw pager or hand-written drag gesture " +
                "(android/docs/design.md §2.4):\n" +
                found.joinToString("\n"),
            found.isEmpty(),
        )
    }

    @Test
    fun pagingRuleFindsRawPagersAndSwipeGestures() {
        assertEquals(
            listOf(
                "feature/x/A.kt:2 raw HorizontalPager",
                "feature/x/A.kt:3 raw HorizontalPager",
                "feature/x/A.kt:5 raw HorizontalPager",
                "feature/x/A.kt:6 hand-written drag gesture",
            ),
            pagingViolations("feature/x/A.kt", PAGING_SAMPLE),
        )
        assertEquals(emptyList<String>(), pagingViolations(SHARED_PAGER, PAGING_SAMPLE))
        assertEquals(
            emptyList<String>(),
            pagingViolations("core/ui/chart/C.kt", "detectHorizontalDragGestures { }"),
        )
    }

    /** A row that scrolls would take the page's rule for the bars above and below it. */
    @Test
    fun rowsThatScrollKeepThePlatformsFocusRule() {
        val found = root.walkTopDown().filter { it.extension == "kt" }
            .filter { SIDEWAYS.containsMatchIn(it.readText()) }
            .filterNot { "SidewaysScroll {" in it.readText() }
            .map { it.relativeTo(root).invariantSeparatorsPath }.toList()
        assertEquals("Wrap the row in SidewaysScroll (ClearOfBars.kt)", emptyList<String>(), found)
    }

    @Test
    fun roundedCornersComeFromTheCornerSource() {
        val found = root.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            cornerViolations(file.relativeTo(root).invariantSeparatorsPath, file.readText())
        }.toList()
        assertTrue(
            "Build rounded rectangles with SaltboardTheme.corners, so they follow the corner " +
                "style, and pills with SaltboardCorners.Full (android/docs/design.md §2.3):\n" +
                found.joinToString("\n"),
            found.isEmpty(),
        )
    }

    @Test
    fun cornerRuleFindsShapesBuiltOutsideTheSource() {
        assertEquals(
            listOf(
                "feature/x/A.kt:2 rounded shape outside the corner source",
                "feature/x/A.kt:3 rounded shape outside the corner source",
                "feature/x/A.kt:4 rounded shape outside the corner source",
                "feature/x/A.kt:5 rounded shape outside the corner source",
                "feature/x/A.kt:6 rounded shape outside the corner source",
            ),
            cornerViolations("feature/x/A.kt", CORNER_SAMPLE),
        )
        assertEquals(emptyList<String>(), cornerViolations(CORNER_SOURCE, CORNER_SAMPLE))
    }

    @Test
    fun everyPackageOfCoreUiHasALayer() {
        val packages = root.resolve("core/ui").listFiles().orEmpty().filter { it.isDirectory }
        assertEquals(UI_LAYERS.drop(1).sorted(), packages.map { it.name }.sorted())
    }

    @Test
    fun layersOfCoreUiUseOnlyThoseBefore() {
        assertNull(violation("core.ui.theme", "core.ui.Format"))
        assertNull(violation("core.ui.motion", "core.ui.haptics.ScrollHaptics"))
        assertNull(violation("core.ui.chart", "core.ui.chart.PlotSpan"))
        assertNull(violation("core.ui.chart", "core.ui.components.WholeWordsText"))
        assertNotNull(violation("core.ui", "core.ui.theme.Topic"))
        assertNotNull(violation("core.ui.haptics", "core.ui.motion.EdgeSpring"))
        assertNotNull(violation("core.ui.theme", "core.ui.components.SaltboardCard"))
        assertNotNull(violation("core.ui.chart", "core.ui.map.TrackMap"))
    }

    @Test
    fun experimentalExpressiveApisStayInTheirFiles() {
        val found = root.walkTopDown().filter { it.extension == "kt" }
            .filter { EXPRESSIVE.containsMatchIn(it.readText()) }
            .map { it.relativeTo(root).invariantSeparatorsPath }.toSet()
        assertEquals(
            "Wrap an experimental M3E API in SaltboardExpressive.kt (android/AGENTS.md)",
            EXPRESSIVE_FILES,
            found,
        )
    }

    @Test
    fun expressiveRuleFindsEveryWayToOptIn() {
        val name = "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi"
        assertTrue(EXPRESSIVE.containsMatchIn("package x\n\nimport $name\n"))
        assertTrue(EXPRESSIVE.containsMatchIn("import $name as Expressive"))
        assertTrue(EXPRESSIVE.containsMatchIn("    @OptIn($name::class)"))
        assertTrue(EXPRESSIVE.containsMatchIn("@OptIn(ExperimentalMaterial3ExpressiveApi::class)"))
        assertFalse(EXPRESSIVE.containsMatchIn("/** Not [$name]. */\n * $name\n    // $name"))
    }

    @Test
    fun framesAndPlacesOfRowsAreBuiltOnce() {
        val sources = root.walkTopDown().filter { it.extension == "kt" }
            .associate { it.relativeTo(root).invariantSeparatorsPath to it.readText() }
        ONE_PLACE.forEach { (call, files) ->
            assertEquals(
                "$call only here (android/docs/patterns.md \"A page of Settings\")",
                files,
                sources.filterValues { "$call(" in it }.keys,
            )
        }
    }

    @Test
    fun mapLibreOnlyBehindTheMapSeam() {
        val found = root.walkTopDown().filter { it.extension == "kt" }.mapNotNull { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath
            path.takeIf { it !in MAPLIBRE_FILES && MAPLIBRE.containsMatchIn(file.readText()) }
        }.toList()
        assertTrue(
            "Draw maps with core/ui/map (TrackMap, which reads LocalMapEngine); MapLibre is " +
                "used only in $MAPLIBRE_FILES (android/AGENTS.md):\n" + found.joinToString("\n"),
            found.isEmpty(),
        )
    }

    @Test
    fun appContainerOnlyInTheViewModelFactoryAndNavigation() {
        val found = root.walkTopDown().filter { it.extension == "kt" }.mapNotNull { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath
            path.takeIf { containerViolation(it, file.readText()) }
        }.toList()
        assertTrue(
            "Read LocalAppContainer only in $VIEW_MODEL_FACTORY and navigation/; pass what a " +
                "screen needs through its ViewModel or parameters (android/AGENTS.md):\n" +
                found.joinToString("\n"),
            found.isEmpty(),
        )
    }

    @Test
    fun containerRuleSkipsCommentsAndAllowedFiles() {
        val code = "val c = LocalAppContainer.current"
        assertTrue(containerViolation("feature/x/AScreen.kt", code))
        assertFalse(containerViolation("feature/x/AScreen.kt", "/** Not [LocalAppContainer]. */"))
        assertFalse(containerViolation("navigation/SaltboardApp.kt", code))
        assertFalse(containerViolation(VIEW_MODEL_FACTORY, code))
    }

    @Test
    fun scannerFindsImportsAndQualifiedReferences() {
        val deps = dependencies()
        assertTrue("no sources found under $root", deps.isNotEmpty())
        val navigation = deps.filter { it.sourcePackage == "navigation" }.map { it.target }
        assertTrue(navigation.any { it.startsWith("feature.") })
        val fromCode = scan("feature/x/A.kt", QUALIFIED_SAMPLE)
        assertEquals(
            listOf("core.ui.Format", "data.network.GarminLimits.MAX_DAYS"),
            fromCode.map { it.target },
        )
        assertTrue(fromCode.all { it.sourcePackage == "feature.x" })
    }

    @Test
    fun rulesMatchTheArchitecture() {
        // Allowed.
        assertNull(violation("feature.today", "feature.today.TodayModel"))
        assertNull(violation("feature.today", "core.ui.Format"))
        assertNull(violation("feature.today", "data.repository.GarminRepository"))
        assertNull(violation("feature.today", "data.model.Daily"))
        assertNull(violation("feature.today", "R"))
        assertNull(violation("feature.login", "data.auth.SessionManager"))
        assertNull(violation("feature.settings", "data.update.UpdateChecker"))
        assertNull(violation("feature.update", "data.update.UpdateNotice"))
        assertNull(violation("feature.activities", "data.activities.ActivityIndexStore"))
        assertNull(violation("feature.me", "data.activities.ActivityIndex"))
        assertNull(violation("feature.settings", "data.devlog.DeveloperOptions"))
        assertNull(violation("feature.devoptions", "data.devlog.NetworkLogEntry"))
        assertNull(violation("feature.today", "di.saltboardViewModel"))
        assertNull(violation("feature.settings", "data.prefs.AppPreferences"))
        assertNull(violation("feature.activities", "data.cache.CachePolicy"))
        assertNull(violation("feature.share", "data.fit.GarminProducts"))
        assertNull(violation("core.ui", "data.model.Daily"))
        assertNull(violation("core.ui", "data.error.GarminException"))
        assertNull(violation("feature.today", "data.error.GarminException"))
        assertNull(violation("feature.activities", "data.repository.GarminLimits"))
        assertNull(violation("core.ui.theme", "core.metric.ActivityGroup"))
        assertNull(violation("core.ui.chart", "core.metric.DetailMetric"))
        assertNull(violation("core.metric", "data.model.Daily"))
        assertNull(violation("data.repository", "core.time.DateRange"))
        assertNull(violation("data.network", "data.request.CacheOnlyRequest"))
        assertNull(violation("data.repository", "data.request.SyncStatus"))
        assertNull(violation("data.model", "data.json.GarminJson"))
        assertNull(violation("data.model", "core.units.LengthUnit"))
        assertNull(violation("di", "data.network.HttpClients"))
        assertNull(violation("navigation", "feature.today.TodayScreen"))
        // Broken.
        assertNotNull(violation("feature.today", "feature.trends.TrendsScreen"))
        assertNotNull(violation("feature.today", "data.network.GarminEndpoints"))
        assertNotNull(violation("feature.today", "data.auth.TokenManager"))
        assertNotNull(violation("feature.today", "data.update.UpdateChecker"))
        assertNotNull(violation("feature.today", "data.activities.ActivityIndexStore"))
        assertNotNull(violation("feature.today", "data.devlog.NetworkLog"))
        assertNotNull(violation("feature.devoptions", "data.network.NetworkLogInterceptor"))
        assertNotNull(violation("feature.today", "data.cache.ResponseCache"))
        assertNotNull(violation("feature.share", "data.fit.FitParser"))
        assertNotNull(violation("feature.settings", "data.prefs.DataStoreShareOptionsStore"))
        assertNotNull(violation("feature.today", "di.AppContainer"))
        assertNotNull(violation("feature.today", "navigation.Routes"))
        assertNotNull(violation("core.ui", "di.AppContainer"))
        assertNotNull(violation("core.time", "feature.today.TodayModel"))
        assertNotNull(violation("core.legal", "navigation.Routes"))
        assertNotNull(violation("core.ui.components", "data.network.GarminApi"))
        assertNotNull(violation("core.metric", "core.ui.theme.SaltboardColors"))
        assertNotNull(violation("data.prefs", "core.ui.Format"))
        assertNotNull(violation("data.sync", "feature.today.TodayModel"))
        assertNotNull(violation("data.cache", "navigation.Routes"))
        assertNotNull(violation("data.network", "data.repository.GarminRepository"))
        assertNotNull(violation("data.request", "data.repository.GarminRepository"))
        assertNotNull(violation("data.model", "data.fit.FitParser"))
        assertNotNull(violation("data.model", "data.error.GarminException"))
        assertNotNull(violation("data.error", "data.network.GarminApi"))
        assertNotNull(violation("di", "feature.share.ShareFiles"))
    }

    /** Every reference from a main source file to another `io.github.saltboard` declaration. */
    private fun dependencies(): List<Dependency> =
        root.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            scan(file.relativeTo(root).invariantSeparatorsPath, file.readText())
        }.toList()

    private fun scan(path: String, text: String): List<Dependency> {
        val lines = text.lines()
        val pkg = lines.firstNotNullOfOrNull { PACKAGE.matchEntire(it.trim())?.groupValues?.get(1) }
            ?: error("$path has no package")
        val source = pkg.removePrefix(BASE_PACKAGE).removePrefix(".")
        return lines.asSequence()
            .map { it.trim() }
            .filterNot { it.startsWith("package ") || it.startsWith("*") || it.startsWith("/") }
            .flatMap { line -> REFERENCE.findAll(line).map { it.groupValues[1] } }
            .distinct()
            .map { Dependency(path, source, it) }
            .toList()
    }

    /** Raw pagers and swipe gestures in the source file at [path] with [text], one line each. */
    private fun pagingViolations(path: String, text: String): List<String> {
        val pagerAllowed = path == SHARED_PAGER
        val dragAllowed = path == SHARED_PAGER || DRAG_ALLOWED.any { path.startsWith(it) }
        return text.lines().mapIndexedNotNull { index, raw ->
            val line = raw.trim()
            val problem = when {
                line.startsWith("*") || line.startsWith("/") -> null
                !pagerAllowed && RAW_PAGER.containsMatchIn(line) -> "raw HorizontalPager"
                !dragAllowed && DRAG_GESTURE.containsMatchIn(line) -> "hand-written drag gesture"
                else -> null
            }
            problem?.let { "$path:${index + 1} $it" }
        }
    }

    /** True when the file at [path] with [text] reads `LocalAppContainer` where it must not. */
    private fun containerViolation(path: String, text: String): Boolean {
        if (path == VIEW_MODEL_FACTORY || path.startsWith("navigation/")) return false
        return text.lines().any { raw ->
            val line = raw.trim()
            val comment = line.startsWith("*") || line.startsWith("/")
            !comment && LOCAL_APP_CONTAINER.containsMatchIn(line)
        }
    }

    /** Rounded shapes built outside [CORNER_SOURCE] in the file at [path] with [text]. */
    private fun cornerViolations(path: String, text: String): List<String> {
        if (path == CORNER_SOURCE) return emptyList()
        return text.lines().mapIndexedNotNull { index, raw ->
            val line = raw.trim()
            val comment = line.startsWith("*") || line.startsWith("/")
            if (!comment && ROUNDED_SHAPE.containsMatchIn(line)) {
                "$path:${index + 1} rounded shape outside the corner source"
            } else {
                null
            }
        }
    }

    private fun violationOf(entry: Entry): String? {
        val pkg = entry.file.substringBeforeLast('/', "").replace('/', '.')
        return violation(pkg, entry.target)
    }

    private fun readAllowlist(): List<Entry> {
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream(ALLOWLIST)) {
            "$ALLOWLIST is missing"
        }
        return stream.bufferedReader().readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map(::parseAllowlistLine)
    }

    /**
     * One allowlist line as an [Entry]. The issue number must be `#1` or higher, so every listed
     * break names the issue that removes it.
     */
    private fun parseAllowlistLine(line: String): Entry {
        val match = checkNotNull(ALLOWLIST_LINE.matchEntire(line)) {
            "$ALLOWLIST: '$line' is not '<file>.kt -> <target> #<issue>' (issue #1 or higher)"
        }
        return Entry(match.groupValues[1], match.groupValues[2])
    }

    /** A reference from [file] (path below the base package) in [sourcePackage] to [target]. */
    private data class Dependency(val file: String, val sourcePackage: String, val target: String)

    /** One violation: [file] (path below the base package) uses [target]. */
    private data class Entry(val file: String, val target: String) : Comparable<Entry> {
        fun line() = "$file -> $target"

        override fun compareTo(other: Entry) = ORDER.compare(this, other)

        private companion object {
            val ORDER = compareBy<Entry>({ it.file }, { it.target })
        }
    }

    /**
     * Code in [sources] must not use [forbidden], apart from [except]. Names are packages or
     * declarations below the base package; each covers everything inside it.
     */
    private class Rule(
        val name: String,
        val sources: List<String>,
        val forbidden: List<String>,
        val except: List<String> = emptyList(),
    ) {
        fun isBrokenBy(source: String, target: String) =
            source.under(sources) && target.under(forbidden) && !target.under(except)
    }

    private companion object {
        const val BASE_PACKAGE = "io.github.saltboard"
        const val ALLOWLIST = "architecture-allowlist.txt"

        val PACKAGE = Regex("""package ([\w.]+)""")
        val REFERENCE = Regex("""\bio\.github\.saltboard\.(\w+(?:\.\w+)*)""")
        val ALLOWLIST_LINE = Regex("""(\S+\.kt) -> (\S+) +#[1-9]\d*""")

        /** The only file that may use foundation's `HorizontalPager` directly. */
        const val SHARED_PAGER = "core/ui/components/SaltboardHorizontalPager.kt"

        /**
         * Where a drag gesture is not paging: chart scrubbing, the floating tab bar's lens and the
         * rows of "Arrange Today", which move up and down.
         */
        val DRAG_ALLOWED = listOf(
            "core/ui/chart/",
            "navigation/FloatingTabBar.kt",
            "feature/arrange/ArrangeTodayScreen.kt",
        )
        val SIDEWAYS = Regex("""\b(LazyRow|horizontalScroll|HorizontalPager)\(""")
        val RAW_PAGER = Regex("""(?<![\w.])HorizontalPager\s*\(|pager\.HorizontalPager\b""")
        val DRAG_GESTURE = Regex(
            """\b(?:detectHorizontalDragGestures|detectDragGestures|horizontalDrag|draggable|""" +
                """anchoredDraggable|swipeable)\b""",
        )

        /**
         * The packages of `core.ui` from the lowest to the highest; "" is `core.ui` itself. Each
         * uses only itself and those before it.
         */
        val UI_LAYERS = listOf(
            "",
            "haptics",
            "motion",
            "theme",
            "art",
            "translucent",
            "components",
            "chart",
            "map",
            "session",
        )

        /** The wrappers of the experimental APIs, and the type scale, which the theme needs. */
        val EXPRESSIVE_FILES = setOf(
            "core/ui/components/SaltboardExpressive.kt",
            "core/ui/theme/TypeRoles.kt",
        )

        /** The name of the opt-in on a line that is not a comment: imported or written in full. */
        val EXPRESSIVE = Regex(
            """^(?![ \t]*[*/]).*\bExperimentalMaterial3ExpressiveApi\b""",
            RegexOption.MULTILINE,
        )

        /**
         * Calls that a shared composable makes for everybody, and the files that make them: the
         * collapsing bar (`SaltboardSubPage`, `SaltboardMainTopBar`) and the shapes of a row
         * (`SegmentedGroup`; the network log is a lazy list, which has no group around its rows).
         */
        val ONE_PLACE = mapOf(
            "exitUntilCollapsedScrollBehavior" to setOf(
                "core/ui/components/MainTopBar.kt",
                "core/ui/components/SaltboardSubPage.kt",
            ),
            "segmentedShapes" to setOf(
                "core/ui/components/SegmentedGroup.kt",
                "feature/devoptions/NetworkLogRow.kt",
            ),
        )

        /**
         * The files that call MapLibre, each behind the map engine (#234): the map, its stand-in
         * switch and setup, the tile cache wipe and the Share map snapshot.
         */
        val MAPLIBRE_FILES = setOf(
            "core/ui/map/TrackMap.kt",
            "core/ui/map/TrackMapController.kt",
            "core/ui/map/TrackMapParts.kt",
            "core/ui/map/MapLibreSetup.kt",
            "core/ui/map/MapTileCache.kt",
            "feature/share/ShareMapImage.kt",
        )
        val MAPLIBRE = Regex(
            """^import org\.maplibre\.|\bMapLibreSetup\.ensure\(""",
            RegexOption.MULTILINE,
        )

        /** The one file besides `navigation/` that reads `LocalAppContainer` (#17). */
        const val VIEW_MODEL_FACTORY = "di/SaltboardViewModel.kt"
        val LOCAL_APP_CONTAINER = Regex("""\bLocalAppContainer\b""")

        /** The one file that builds rounded shapes: every other file asks it (#42). */
        const val CORNER_SOURCE = "core/ui/theme/SaltboardCorners.kt"
        val ROUNDED_SHAPE = Regex(
            """\b(?:RoundedCornerShape|AbsoluteRoundedCornerShape|CircleShape|drawRoundRect|""" +
                """addRoundRect|RoundRect|CornerRadius)\b|Outline\.Rounded\b""",
        )

        val CORNER_SAMPLE =
            """
            /** A [RoundedCornerShape( in a comment is fine. */
            import androidx.compose.foundation.shape.RoundedCornerShape
            Modifier.clip(CircleShape)
            drawRoundRect(color, cornerRadius = CornerRadius(4f))
            Path().apply { addRoundRect(RoundRect(rect)) }
            val outline = Outline.Rounded(roundRect)
            corners.fillRoundRect(this, color, radius = 4f)
            Modifier.clip(SaltboardCorners.Full)
            val radius = rememberDisplayCornerRadius()
            """.trimIndent()

        val PAGING_SAMPLE =
            """
            /** Not a [HorizontalPager( call: comments are skipped. */
            import androidx.compose.foundation.pager.HorizontalPager
            HorizontalPager(state) { page -> Text(page.toString()) }
            SaltboardHorizontalPager(state) { }
            foundation.pager.HorizontalPager (state) { }
            Modifier.pointerInput(Unit) { detectHorizontalDragGestures { _, _ -> } }
            """.trimIndent()

        val QUALIFIED_SAMPLE =
            """
            package io.github.saltboard.feature.x

            import io.github.saltboard.core.ui.Format

            /** See [io.github.saltboard.data.auth.TokenManager]. */
            val limit = io.github.saltboard.data.network.GarminLimits.MAX_DAYS
            // io.github.saltboard.di.AppContainer
            """.trimIndent()

        /** Packages and generated classes every feature may use. */
        val FEATURE_ALLOWED =
            setOf("core", "data.repository", "data.model", "data.error", "R", "BuildConfig")

        /**
         * Types outside [FEATURE_ALLOWED] that every feature may use (android/docs/architecture.md
         * §2): the ViewModel factory, the session API, the settings and share-option stores, how
         * far back VO2max was read, the cache freshness rules and the device model names of the
         * attribution.
         */
        val FEATURE_PUBLIC_TYPES = setOf(
            "di.saltboardViewModel",
            "data.auth.SessionEnd",
            "data.auth.SessionManager",
            "data.auth.SignOutReason",
            "data.prefs.AppPreferences",
            "data.prefs.ShareOptionsStore",
            "data.prefs.Vo2HistoryDepth",
            "data.cache.CachePolicy",
            "data.fit.GarminProducts",
        )

        /**
         * Features that may use the public API of data packages: `data.update`, `data.activities`,
         * `data.reset` and the developer options' `data.devlog` (#224).
         */
        val PACKAGE_FEATURES = mapOf(
            "settings" to listOf("data.update", "data.devlog", "data.reset"),
            "update" to listOf("data.update"),
            "activities" to listOf("data.activities"),
            "me" to listOf("data.activities"),
            "devoptions" to listOf("data.devlog"),
        )

        /** Pure `core` packages: no UI. */
        val PURE_CORE =
            listOf("core.time", "core.stats", "core.metric", "core.units", "core.coroutines")

        /** The rules for every package outside `feature`. */
        val RULES = listOf(
            Rule(
                "core uses di, feature or navigation",
                listOf("core"),
                listOf("di", "feature", "navigation"),
            ),
            Rule(
                "core.ui uses data",
                listOf("core.ui"),
                listOf("data"),
                except = listOf("data.model", "data.error"),
            ),
            Rule("pure core uses core.ui", PURE_CORE, listOf("core.ui")),
            Rule(
                "data uses core.ui, feature or navigation",
                listOf("data"),
                listOf("core.ui", "feature", "navigation"),
            ),
            Rule(
                "data.network or data.request uses data.repository",
                listOf("data.network", "data.request"),
                listOf("data.repository"),
            ),
            Rule(
                "data.model uses another data package",
                listOf("data.model"),
                listOf("data"),
                except = listOf("data.model", "data.json"),
            ),
            Rule(
                "data.error uses another data package",
                listOf("data.error"),
                listOf("data"),
                except = listOf("data.error", "data.json"),
            ),
            Rule("di uses feature or navigation", listOf("di"), listOf("feature", "navigation")),
        )

        /**
         * Why [source] (package below the base package) must not use [target] (declaration below
         * the base package), or null when the reference is allowed.
         */
        fun violation(source: String, target: String): String? = if (source.under("feature")) {
            featureViolation(source.split('.')[1], target)
        } else {
            RULES.firstOrNull { it.isBrokenBy(source, target) }?.name
                ?: "core.ui uses a layer above its own".takeIf { breaksUiLayers(source, target) }
        }

        private fun breaksUiLayers(source: String, target: String) = source.under("core.ui") &&
            target.under("core.ui") && uiLayer(target) > uiLayer(source)

        /** The place in [UI_LAYERS] of [name], a package or a declaration in `core.ui`. */
        private fun uiLayer(name: String): Int =
            UI_LAYERS.indexOf(name.removePrefix("core.ui").removePrefix(".").substringBefore('.'))
                .coerceAtLeast(0)

        private fun featureViolation(feature: String, target: String): String? = when {
            target.under("feature.$feature") -> null
            target.under("feature") -> "feature uses another feature"
            target.under(FEATURE_ALLOWED) || target.under(FEATURE_PUBLIC_TYPES) -> null
            PACKAGE_FEATURES[feature]?.let { target.under(it) } == true -> null
            else -> "feature uses a package outside its allowed dependencies"
        }
    }
}

/** True when this name is [prefix] or a declaration inside it. */
private fun String.under(prefix: String) = this == prefix || startsWith("$prefix.")

/** True when this name is under one of [prefixes]. */
private fun String.under(prefixes: Collection<String>) = prefixes.any { under(it) }
