// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import android.app.UiModeManager
import android.graphics.Bitmap
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.R
import io.github.saltboard.core.legal.OssLicense
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.theme.CornerStyle
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.auth.AccountNumber
import io.github.saltboard.feature.share.PLACE_CHIP_TAG
import io.github.saltboard.feature.share.PreviewShareCard
import io.github.saltboard.feature.share.ShareCard
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.navigation.ActivityDetailRoute
import io.github.saltboard.navigation.AllMetricsRoute
import io.github.saltboard.navigation.ArrangeTodayRoute
import io.github.saltboard.navigation.DayRoute
import io.github.saltboard.navigation.DeveloperOptionsRoute
import io.github.saltboard.navigation.FilteredActivitiesRoute
import io.github.saltboard.navigation.JoinedRoute
import io.github.saltboard.navigation.LanguageRoute
import io.github.saltboard.navigation.LicenseTextRoute
import io.github.saltboard.navigation.LicensesRoute
import io.github.saltboard.navigation.MetricDetailRoute
import io.github.saltboard.navigation.NetworkLogEntryRoute
import io.github.saltboard.navigation.NetworkLogRoute
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.SettingsRoute
import io.github.saltboard.navigation.ShareRoute
import io.github.saltboard.navigation.TopLevelDestination
import java.io.File
import java.nio.file.Files
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Renders the screen the "QA screenshots" workflow asked for (android/docs/qa-screenshots.md):
 * the whole app as the phone shows it ([SaltboardRoot]) with a [SyntheticAccount], in every
 * combination of language, font scale, window, theme and scroll position ([QaRequest.cases]) of
 * every set of settings ([QaSets]),
 * or the share image alone ([showShareImage]), one PNG each in `app/build/qa-screenshots/`. On
 * the JVM with Robolectric's native graphics. Run on request only, with
 * the inputs in `QA_SCREENSHOT_*` environment variables:
 * `gradle :app:testDebugUnitTest --tests '*ScreenshotRenderTest*' -PqaScreenshots`.
 *
 * An image waits most of its time for the screen to settle, so the cases are dealt out to four
 * subclasses ([ScreenshotRenderTestPart1] and so on), which Gradle runs in a process each: a
 * class never leaves its process, but the images do not depend on each other.
 *
 * The parameter is the case's index (the request is read again inside the test), so nothing
 * crosses from the runner's class loader into Robolectric's.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
abstract class ScreenshotRenderTest(private val index: Int, private val name: String) {
    private val out: String? = System.getProperty(OUT)
    private val case: QaCase? by lazy { out?.let { allCases()[index] } }

    private val compose = createAndroidComposeRule<ComponentActivity>()

    /** The phone's settings are set before the activity starts. */
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(PhoneSettingsRule()).around(compose)

    @Test
    fun render() {
        assumeTrue("run with -PqaScreenshots", out != null)
        val case = checkNotNull(case)
        val request = case.request
        val locale = QaRequest.systemLocale(case.language)
        val usual = QaClock.ofRender(request.dataSet, request.system.time, request.system.date)
        val clock = QaClock.inState(usual, request.state)
        val account = SyntheticAccount(
            request.dataSet,
            QaClock.ofData(usual, request.state),
            seed = request.seed,
            values = request.values,
            inTown = request.inTown,
        )
        val container = QaContainer(
            compose.activity,
            SyntheticGarminRepository(account, request.state),
            locale,
            signedIn = request.screen.kind != QaScreen.Kind.Login,
            dir = Files.createTempDirectory("qa-prefs").toFile(),
            clock = clock,
            share = case.share,
            // Its address is part of an activity list, so an account without any has none.
            hasPicture = account.activities.isNotEmpty(),
        )
        runBlocking { container.applySettings(request.appSettings, start(request.screen)) }
        runBlocking { prepare(request.screen.kind, container) }
        case.share?.let { joinSessions(it, request, account, container) }
        AppLocale.load(container.appLanguage)
        FormatSymbols.load(compose.activity.resources)
        compose.mainClock.autoAdvance = false
        val node = if (request.screen.kind == QaScreen.Kind.ShareImage) {
            showShareImage(case, container)
        } else {
            showScreen(case, container, launchRoute(request.screen, account))
        }
        val image = QaSettingsQuestion.SCREENS[request.screen.kind]?.let {
            QaSettingsQuestion(compose, ::settle).openAndCapture(it)
        } ?: node.captureToImage().asAndroidBitmap()
        val dir = File(checkNotNull(out)).apply { mkdirs() }
        File(dir, case.fileName).outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it)
        }
    }

    /**
     * What the phone has when the screen of [kind] opens: the developer options' log, or for Me the
     * activity index that Activities has read, in the states that have cached data.
     */
    private suspend fun prepare(kind: QaScreen.Kind, container: QaContainer) {
        if (kind in DEVELOPER_SCREENS) {
            SyntheticNetworkLog.prepare(container.developerOptions, kind)
        }
        if (kind == QaScreen.Kind.Me) {
            container.repository.cachedOnly { container.activityIndex.sync() }
        }
    }

    /**
     * `share_parts` on a screen of the app: the newest sessions of the data set, joined before. The
     * question of "Replace key" knows their account; on Login the key was changed since then, so
     * they are set aside.
     */
    private fun joinSessions(
        share: QaShare,
        request: QaRequest,
        account: SyntheticAccount,
        container: QaContainer,
    ) {
        if (request.screen.kind == QaScreen.Kind.ShareImage || share.parts == 1) return
        val ids = account.activities.take(share.parts).map { it.id }.reversed()
        runBlocking {
            container.outings.edit { it.join(ids) }
            val kind = request.screen.kind
            if (kind == QaScreen.Kind.Login || kind == QaScreen.Kind.SettingsReplaceKey) {
                container.outings.accountReport()(AccountNumber(1))
            }
            if (kind == QaScreen.Kind.Login) container.outings.setAside()
        }
    }

    /** Draws the whole app on [route], steps to the case's lap or value and scroll position. */
    private fun showScreen(
        case: QaCase,
        container: QaContainer,
        route: Any?,
    ): SemanticsNodeInteraction {
        compose.setContent {
            QaMaps(case.request.inTown, case.share?.map ?: QaShareMap.There) {
                SaltboardRoot(container, route)
            }
        }
        settle()
        try {
            if (case.request.state.refreshes) {
                refreshShownPage(compose)
                settle()
            }
            case.request.screen.lap?.let { QaLapSelector(compose, ::settle).select(it) }
            case.request.screen.composition?.let {
                QaCompositionChoice(compose, compose.activity, ::settle).choose(it)
            }
            if (case.request.screen.kind == QaScreen.Kind.ActivityMap) {
                val open = compose.activity.getString(R.string.act_open_map)
                QaFullScreenMap(compose, open, ::settle).openTurned()
            }
            case.share?.scene?.place?.let { choosePlace(it) }
            QaScroller(compose, ::settle).scrollTo(case.scroll)
        } catch (e: QaInputException) {
            // Another case can fail too, in another process as well: each adds its line, which the
            // system appends in one piece.
            File(checkNotNull(out)).apply { mkdirs() }.resolve("error.txt")
                .appendText("${case.request.label}${e.message}\n")
            throw e
        }
        return compose.onRoot()
    }

    /** Taps the chip of [place] on the Share screen, whose sport has to have it. */
    private fun choosePlace(place: ScenePlace) {
        val chip = compose.onAllNodesWithTag(PLACE_CHIP_TAG + place.name)
        if (chip.fetchSemanticsNodes().isEmpty()) {
            throw QaInputException(
                "The Share screen offers no $place for the newest activity of this data set.",
            )
        }
        chip.onFirst().performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    /**
     * Draws the case's share image alone, one pixel per image pixel: the app's own [ShareCard] in
     * the app's theme, from synthetic data ([PreviewShareCard]).
     */
    private fun showShareImage(case: QaCase, container: QaContainer): SemanticsNodeInteraction {
        val share = checkNotNull(case.share)
        val (preview, smooth) = runBlocking {
            share.previewCase(container.preferences, case) to
                container.preferences.useSmoothCorners.first()
        }
        compose.setContent {
            SaltboardTheme(
                dynamicColor = false,
                corners = if (smooth) CornerStyle.Smooth else CornerStyle.Circular,
            ) {
                QaMaps { PreviewShareCard(preview, Modifier.testTag(SHARE_IMAGE_TAG)) }
            }
        }
        settle(SHARE_IMAGE_STEPS)
        val node = compose.onNodeWithTag(SHARE_IMAGE_TAG)
        val size = node.fetchSemanticsNode().size
        check(size.width == share.format.widthPx && size.height == share.format.heightPx) {
            "the share image is $size instead of ${share.size}"
        }
        return node
    }

    /**
     * Lets the screen load: background work (DataStore, the ViewModels' models) runs on real
     * threads, the UI on the test's clock, which only moves here, so endless animations
     * (skeletons, the refresh bar) never keep the test busy. Delayed work on the main thread
     * (prefetch settling) runs as the looper's clock moves on.
     */
    private fun settle(steps: Int = SETTLE_STEPS) {
        repeat(steps) {
            Thread.sleep(STEP_MILLIS)
            ShadowLooper.idleMainLooper(STEP_MILLIS, TimeUnit.MILLISECONDS)
            compose.mainClock.advanceTimeBy(STEP_MILLIS)
            compose.waitForIdle()
        }
    }

    /**
     * Sets the phone's language, window, density, theme, font size, Battery Saver and Reduce
     * transparency of [case] before the activity starts; restores the JVM's default locale
     * after.
     */
    private inner class PhoneSettingsRule : TestRule {
        override fun apply(base: Statement, description: Description): Statement =
            object : Statement() {
                override fun evaluate() {
                    val default = Locale.getDefault()
                    case?.let(::applyPhoneSettings)
                    try {
                        base.evaluate()
                    } finally {
                        Locale.setDefault(default)
                    }
                }
            }
    }

    private fun applyPhoneSettings(case: QaCase) {
        val system = case.request.system
        RuntimeEnvironment.setQualifiers(qualifiers(case))
        RuntimeEnvironment.setFontScale(case.fontScale)
        Locale.setDefault(QaRequest.systemLocale(case.language))
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.getSystemService(PowerManager::class.java))
            .setIsPowerSaveMode(system.batterySaver)
        Settings.Secure.putInt(
            app.contentResolver,
            REDUCE_TRANSPARENCY,
            if (system.reduceTransparency) 1 else 0,
        )
        shadowOf(app.getSystemService(UiModeManager::class.java)).setContrast(system.contrast)
    }

    companion object {
        private const val OUT = "qaScreenshots.out"
        private const val PNG_QUALITY = 100
        private const val SETTLE_STEPS = 60
        private const val STEP_MILLIS = 50L

        /** The share image has nothing to load: only its scene is placed after the layout. */
        private const val SHARE_IMAGE_STEPS = 5
        private const val SHARE_IMAGE_TAG = "share-image"

        /** The window a share image is drawn in: one px per dp, room for the taller Story. */
        private const val SHARE_IMAGE_WINDOW = "w1080dp-h1920dp"

        /** The Samsung "Reduce transparency and blur" flag the translucent bars look reads. */
        private const val REDUCE_TRANSPARENCY = "accessibility_reduce_transparency"

        /** The developer options' screens: the options on, the log filled (SyntheticNetworkLog). */
        private val DEVELOPER_SCREENS = setOf(
            QaScreen.Kind.DeveloperOptions,
            QaScreen.Kind.NetworkLog,
            QaScreen.Kind.NetworkLogEntry,
        )

        /** The workflow's inputs, as Gradle passes them on (app/build.gradle.kts). */
        internal val INPUTS = listOf(
            "screen",
            "data_set",
            "state",
            "app_settings",
            "languages",
            "system",
            "seed",
            "values",
            "scroll_to",
            QaSets.INPUT,
        )

        /** The screenshots of the run, set by set. */
        private fun allCases(): List<QaCase> = QaSets.parse(
            INPUTS.associateWith {
                System.getProperty("qaScreenshots.$it").orEmpty()
            },
        ).flatMap { it.cases() }

        /** The subclasses, and the processes Gradle runs them in (app/build.gradle.kts). */
        internal const val PARTS = 4

        /**
         * The parameters of subclass [part] (from 0): every fourth screenshot of the run, so that
         * the sets are spread evenly, each named by its file; none when the run has fewer
         * screenshots than parts. A bad input fails here, before any rendering, and its message is
         * also written to `error.txt` for the job summary; only the first part reports it.
         */
        internal fun part(part: Int): List<Array<Any>> {
            val out = System.getProperty(OUT) ?: return listOf(arrayOf(0, "skipped"))
            val cases = try {
                allCases()
            } catch (e: QaInputException) {
                if (part != 0) return emptyList()
                File(out).apply { mkdirs() }.resolve("error.txt").writeText(e.message.orEmpty())
                throw e
            }
            return cases.mapIndexed { i, case -> arrayOf<Any>(i, case.fileName) }
                .filterIndexed { i, _ -> i % PARTS == part }
        }

        /** Robolectric's resource qualifiers for [case]: locale, direction, window, theme. */
        fun qualifiers(case: QaCase): String {
            val locale = when (case.language) {
                "zh-Hans" -> "b+zh+Hans+CN"

                "zh-Hant" -> "b+zh+Hant+TW"

                else -> QaRequest.systemLocale(case.language).let {
                    if (it.country.isEmpty()) it.language else "${it.language}-r${it.country}"
                }
            }
            val direction = if (case.language.startsWith("ar")) "ldrtl" else "ldltr"
            val image = case.request.screen.kind == QaScreen.Kind.ShareImage
            val window = if (image) {
                SHARE_IMAGE_WINDOW
            } else {
                "w${case.window.width}dp-h${case.window.height}dp"
            }
            val density = if (image) "mdpi" else case.request.system.density
            val theme = if (case.dark) "night" else "notnight"
            return "$locale-$direction-$window-$theme-$density"
        }

        /**
         * Where a cold start opens: the screen's own tab, or the one it is pushed on. `week` and
         * `month` are the two lengths of Trends.
         */
        fun start(screen: QaScreen): QaStart = when (screen.kind) {
            QaScreen.Kind.Week, QaScreen.Kind.ActivitiesFiltered -> QaStart(TrendsPeriod.Week)

            QaScreen.Kind.Month, QaScreen.Kind.Day -> QaStart(TrendsPeriod.Month)

            QaScreen.Kind.Activities,
            QaScreen.Kind.ActivityDetail,
            QaScreen.Kind.ActivityDetailLap,
            QaScreen.Kind.ActivityMap,
            QaScreen.Kind.JoinedSession,
            QaScreen.Kind.ShareScreen,
            -> QaStart(TopLevelDestination.Activities)

            QaScreen.Kind.Me,
            QaScreen.Kind.AllMetrics,
            QaScreen.Kind.Settings,
            in QaSettingsQuestion.SCREENS,
            -> QaStart(TopLevelDestination.Me)

            else -> QaStart()
        }

        /** The screen pushed on top of [start], if the screen is not a tab itself. */
        fun launchRoute(screen: QaScreen, account: SyntheticAccount): Any? = when (screen.kind) {
            // The render then steps to the lap (QaLapSelector) or opens the map (QaFullScreenMap).
            QaScreen.Kind.ActivityDetail,
            QaScreen.Kind.ActivityDetailLap,
            QaScreen.Kind.ActivityMap,
            -> ActivityDetailRoute(newestActivity(account))

            QaScreen.Kind.JoinedSession -> JoinedRoute(newestActivity(account))

            QaScreen.Kind.ShareScreen -> ShareRoute(newestActivity(account))

            // Yesterday, as the Month calendar pushes it.
            QaScreen.Kind.Day -> DayRoute("${account.today.minusDays(1)}")

            QaScreen.Kind.ActivitiesFiltered -> filteredActivities(account)

            QaScreen.Kind.Metric -> checkNotNull(screen.metric).let {
                MetricDetailRoute(
                    it.name,
                    "${account.today.minusDays(if (screen.yesterday) 1 else 0)}",
                    (screen.range ?: it.defaultRange).name,
                    (screen.calories ?: CaloriesView.All).name,
                )
            }

            // The app's own licence, the longest text.
            QaScreen.Kind.LicenceText -> LicenseTextRoute(OssLicense.Apache2.name)

            // The newest synthetic entry: the extended 404 of an activity's details.
            QaScreen.Kind.NetworkLogEntry -> NetworkLogEntryRoute(SyntheticNetworkLog.NEWEST_ID)

            else -> PUSHED_SCREENS[screen.kind]
        }

        private fun newestActivity(account: SyntheticAccount): Long =
            account.activities.firstOrNull()?.id ?: throw QaInputException(
                "The data set ${account.dataSet.key} has no activity to open.",
            )

        /**
         * The screens pushed without arguments, by their kind. On the settings with a question the
         * render then opens it ([QaSettingsQuestion]).
         */
        private val PUSHED_SCREENS: Map<QaScreen.Kind, Any> = mapOf(
            QaScreen.Kind.AllMetrics to AllMetricsRoute,
            QaScreen.Kind.ArrangeToday to ArrangeTodayRoute,
            QaScreen.Kind.Settings to SettingsRoute,
            QaScreen.Kind.Language to LanguageRoute,
            QaScreen.Kind.Licences to LicensesRoute,
            QaScreen.Kind.DeveloperOptions to DeveloperOptionsRoute,
            QaScreen.Kind.NetworkLog to NetworkLogRoute,
        ) + QaSettingsQuestion.SCREENS.keys.associateWith { SettingsRoute }

        /**
         * The Activities list as the sports of Trends push it: the type group of the
         * newest activity (running without any) in the week (Monday to Sunday) of that activity,
         * or of today, so the list shows rows.
         */
        fun filteredActivities(account: SyntheticAccount): FilteredActivitiesRoute {
            val newest = account.activities.firstOrNull()
            val day: LocalDate = newest?.start?.toLocalDate() ?: account.today
            val start = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val group = newest?.let { ActivityGroup.fromTypeKey(it.type.typeKey) }
                ?: ActivityGroup.Run
            return FilteredActivitiesRoute(group.name, "$start", "${start.plusDays(6)}")
        }
    }
}
