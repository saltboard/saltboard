// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SkyLight
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.feature.share.PreviewCase
import io.github.saltboard.feature.share.PreviewSport
import io.github.saltboard.feature.share.ShareFormat
import io.github.saltboard.feature.share.ShareMapMode
import io.github.saltboard.feature.share.ShareOptions
import io.github.saltboard.feature.share.ShareStyle
import io.github.saltboard.feature.share.previewContent
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The share choices of the "QA screenshots" job: lists, file names and clear failures. */
class QaShareTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun parse(screen: String, settings: String, vararg inputs: Pair<String, String>) =
        QaRequest.parse(
            mapOf("screen" to screen, "app_settings" to settings, "languages" to "en") + inputs,
        )

    private fun failure(
        screen: String,
        settings: String,
        vararg inputs: Pair<String, String>,
    ): String = assertThrows(QaInputException::class.java) {
        parse(screen, settings, *inputs)
    }.message.orEmpty()

    @Test
    fun withoutChoicesTheImageHasTheAppsDefaults() {
        val case = parse("share-image", "").cases().single()
        val defaults = ShareOptions()
        assertEquals(
            QaShare(
                PreviewSport.Run,
                defaults.style,
                defaults.format,
                defaults.mapMode,
                scene = null,
            ),
            case.share,
        )
        assertEquals(
            "share-image_typical-day_loaded_en_fs100_1080x1920_light_" +
                "at-run-time-of-day-story-map.png",
            case.fileName,
        )
    }

    @Test
    fun everyCombinationIsOneImageNamedByItsChoices() {
        val request = parse(
            "share-image",
            "share_sport=run, share_style=day.sunset.night, share_format=all, " +
                "share_scene=winter.desert, surf_art=on",
        )
        val names = request.cases().map { it.fileName }
        assertEquals(3 * 2 * 2, names.size)
        assertEquals(names.size, names.toSet().size)
        val prefix = "share-image_typical-day_loaded_en_fs100"
        assertTrue("${prefix}_1080x1350_light_at-run-night-post-map-desert.png" in names)
        assertTrue(names.toString(), names.all { FILE_NAME.matches(it) })
        assertEquals(true, request.appSettings["surf_art"])
    }

    @Test
    fun everySportStyleBackgroundAndSceneCanBeChosen() {
        fun shares(settings: String) = parse("share-image", settings).cases().map { it.share }
        val sports = shares("share_sport=all")
        assertEquals(PreviewSport.entries, sports.map { it?.sport })
        assertTrue(
            parse("share-image", "share_sport=all").cases().all { FILE_NAME.matches(it.fileName) },
        )
        assertEquals(ShareStyle.entries, shares("share_style=all").map { it?.style })
        assertEquals(ShareFormat.entries, shares("share_format=all").map { it?.format })
        assertEquals(ShareMapMode.entries, shares("share_background=all").map { it?.background })
        assertEquals(SceneSetting.entries, shares("share_scene=all").map { it?.scene })
        assertEquals(
            listOf(SceneSetting.City, SceneSetting.Forest, SceneSetting.ParkWinter),
            shares("share_scene=city.forest.park-winter").map { it?.scene },
        )
        assertEquals(
            listOf(null, SceneSetting.Winter),
            shares("share_scene=default.winter").map { it?.scene },
        )
        // The sports whose checks depend on this job.
        assertEquals(
            listOf(
                PreviewSport.Run,
                PreviewSport.Trail,
                PreviewSport.Bike,
                PreviewSport.Mtb,
                PreviewSport.Rowing,
            ),
            shares("share_sport=run.trail.bike.mtb.rowing").map { it?.sport },
        )
        assertEquals(
            PreviewSport.OpenWater,
            shares("share_sport=open-water").single()?.sport,
        )
        val boats = listOf(PreviewSport.Scull, PreviewSport.Kayak, PreviewSport.Sailing)
        assertEquals(boats, shares("share_sport=scull.kayak.sailing").map { it?.sport })
    }

    @Test
    fun theShareScreenOpensWithTheChoices() {
        assertNull(parse("share-screen", "").cases().single().share)
        val case = parse(
            "share-screen",
            "share_style=match-theme share_background=route-only",
            "scroll_to" to "end",
        ).cases().single()
        assertTrue(case.fileName.endsWith("_411x914_light_at-match-theme-story-route-only-end.png"))
        val saved = runBlocking { QaShareOptionsStore(case.share).load("Run") }
        val options = ShareOptions.decode(saved)
        assertEquals(ShareStyle.MatchTheme, options.style)
        assertEquals(ShareMapMode.RouteOnly, options.mapMode)
        assertTrue(options.hideEnds)
        // The app's own default for a sport that starts in the water.
        val wakesurf = runBlocking { QaShareOptionsStore(case.share).load("Wakesurf") }
        assertFalse(ShareOptions.decode(wakesurf).hideEnds)
        assertNull(runBlocking { QaShareOptionsStore(null).load("Run") })
    }

    /** Joined sessions and the name switch, on the image and as the screen's remembered choice. */
    @Test
    fun partsAndTheNameCanBeChosen() {
        val names = parse(
            "share-image",
            "share_sport=wakesurf, share_parts=1.2.3, share_name=on.off",
        )
            .cases().map { it.fileName.substringAfter("_at-").removeSuffix(".png") }
        assertEquals(6, names.toSet().size)
        assertTrue(names.toString(), "wakesurf-3-parts-named-time-of-day-story-map" in names)
        assertTrue(names.toString(), "wakesurf-2-parts-time-of-day-story-map" in names)
        val outing = "data_set" to "two-wakesurf-sessions"
        val screen =
            parse("share-screen", "share_parts=2, share_name=on", outing).cases().single()
        assertEquals(2, screen.share?.parts)
        assertTrue(FILE_NAME.matches(screen.fileName))
        val saved = runBlocking { QaShareOptionsStore(screen.share).load("Wakesurf") }
        assertTrue(ShareOptions.decode(saved).showName)
        assertTrue(failure("share-screen", "share_parts=3", outing).contains("has 2"))
        assertTrue(failure("share-screen", "share_parts=2").contains("has 1"))
        assertTrue(failure("share-image", "share_parts=9").contains("1, 2, 3, 4, 5"))
        assertTrue(failure("share-image", "share_name=yes").contains("on, off"))
    }

    /** The frame of a map to come and the route alone, on the screen only. */
    @Test
    fun theMapOfTheScreenCanBeMissing() {
        val cases = parse("share-screen", "share_format=post, share_map=all").cases()
        assertEquals(QaShareMap.entries, cases.map { it.share?.map })
        val names = cases.map { it.fileName.substringAfter("_at-").removeSuffix(".png") }
        val post = "time-of-day-post-map"
        assertEquals(listOf(post, "$post-loading", "$post-failed"), names)
        assertTrue(cases.all { FILE_NAME.matches(it.fileName) })
        assertTrue(failure("share-image", "share_map=loading").contains("does not take share_map"))
        assertTrue(
            failure("share-screen", "share_map=failed, share_background=none")
                .contains("share_background=map"),
        )
    }

    /**
     * The hour in the middle of the activity picks the light of "Time of day" and of no other
     * style.
     */
    @Test
    fun theHourShowsEachLight() {
        val cases = parse("share-image", "share_hour=12.18.22").cases()
        assertEquals(listOf(12, 18, 22), cases.map { it.share?.hour })
        assertTrue(cases.first().fileName.endsWith("at-run-time-of-day-12h-story-map.png"))
        assertTrue(cases.all { FILE_NAME.matches(it.fileName) })
        val lights = cases.map { case ->
            val share = checkNotNull(case.share)
            val hour = checkNotNull(share.hour)
            val light = SkyLight.at(null, null, null, LocalTime.of(hour, 0))
            share.style.light(darkTheme = false, light)
        }
        assertEquals(listOf(SceneLight.HighSun, SceneLight.LowSun, SceneLight.Moon), lights)
        assertTrue(failure("share-image", "share_hour=24").contains("0 to 23"))
        val night = failure("share-image", "share_style=time-of-day.night, share_hour=12")
        assertTrue(night, night.contains("share_style=time-of-day"))
        assertTrue(failure("share-screen", "share_hour=12").contains("does not take"))
    }

    /** A sport takes its own places only, and the Share screen taps the chip of one. */
    @Test
    fun aPlaceIsOneThatTheSportHas() {
        val tennis = parse("share-image", "share_sport=tennis, share_scene=all").cases()
        assertTrue(tennis.any { it.share?.scene == SceneSetting.Park })
        assertTrue(tennis.none { it.share?.scene?.place == ScenePlace.Forest })
        val forest = failure("share-image", "share_sport=run.tennis, share_scene=forest")
        assertTrue(forest, forest.contains("tennis has no such place"))
        val screen = parse("share-screen", "share_scene=default.city.park").cases()
        assertEquals(
            listOf(null, ScenePlace.City, ScenePlace.Park),
            screen.map { it.share?.scene?.place },
        )
        assertTrue(screen.all { FILE_NAME.matches(it.fileName) })
        val winter = failure("share-screen", "share_scene=city-winter")
        assertTrue(winter, winter.contains("default, city, forest, park"))
    }

    @Test
    fun badChoicesFailWithTheAllowedOnes() {
        val style = failure("share-image", "share_style=neon")
        assertTrue(style, style.contains("all, time-of-day, day, sunset, night, match-theme"))
        val scene = failure("share-image", "share_scene=moon")
        assertTrue(scene, scene.contains("default, tropical, coast"))
        val twice = failure("share-image", "share_style=night, share_style=sunset")
        assertTrue(twice, twice.contains("given twice"))
        assertTrue(failure("today", "share_style=night").contains("does not take share_style"))
        assertTrue(failure("share-screen", "share_sport=run").contains("does not take"))
        assertTrue(failure("share-image", "share_styl=night").contains("share_style"))
    }

    /** The other screens with joined sessions take one number, which the name leaves out. */
    @Test
    fun theListTodayAndTheJoinedViewTakeTheParts() {
        val three = "data_set" to "three-wakesurf-sessions"
        listOf("today", "activities", "login").forEach { screen ->
            val case = parse(screen, "share_parts=3", three, "scroll_to" to "end").cases().single()
            assertEquals(3, case.share?.parts)
            assertTrue(case.fileName, case.fileName.endsWith("_light_at-end.png"))
            assertTrue(case.fileName, FILE_NAME.matches(case.fileName))
            assertNull(parse(screen, "").cases().single().share)
            assertNull(parse(screen, "share_parts=1", three).cases().single().share)
            assertTrue(failure(screen, "share_parts=1.3", three).contains("a set of its own"))
        }
        assertEquals(
            3,
            parse("settings-replace-key", "share_parts=3", three).cases().single().share?.parts,
        )
        assertEquals(
            2,
            parse("joined-session", "share_parts=2", three).cases().single().share?.parts,
        )
        listOf("", "share_parts=1").forEach {
            val message = failure("joined-session", it, three)
            assertTrue(message, message.contains("share_parts=2"))
        }
        assertTrue(failure("today", "share_parts=2").contains("two-wakesurf-sessions"))
        assertTrue(failure("today", "share_style=night", three).contains("share_style"))
        assertTrue(failure("week", "share_parts=2", three).contains("share_parts"))
    }

    @Test
    fun inputsThatChangeNothingInTheImageFail() {
        listOf(
            "data_set" to "run-with-laps",
            "state" to "offline",
            "seed" to "7",
            "values" to "steps=1",
            "scroll_to" to "end",
            "system" to "font_scale=2.0",
            "system" to "screen=360x800",
            "system" to "date=2026-11-28 time=1530",
        ).forEach {
            val message = failure("share-image", "", it)
            assertTrue(message, message.contains(it.first))
        }
        assertTrue(failure("share-image", "units=imperial").contains("units"))
        // The image alone takes the theme from `system`; on the Share screen the app's theme wins.
        assertTrue(failure("share-image", "theme=dark").contains("theme"))
        assertEquals(listOf(true), parse("share-screen", "theme=dark").cases().map { it.dark })
        val dark = parse(
            "share-image",
            "share_style=match-theme",
            "system" to "font_scale=1.0 screen=411x914 density=xxhdpi theme=light,dark",
        )
        assertEquals(listOf(false, true), dark.cases().map { it.dark })
    }

    /** One activity, joined sessions and the run in the invented town all follow the date. */
    @Test
    fun theDateIsTheDayOfTheSharedActivity() {
        val preferences = AppPreferences(
            PreferenceDataStoreFactory.create { File(folder.root, "qa.preferences_pb") },
        ) { "US" }
        for (settings in listOf("", "share_parts=3", "activity_place=town")) {
            val days = listOf("", "date=2024-02-29").map { system ->
                val case = parse("share-image", settings, "system" to system).cases().single()
                val share = checkNotNull(case.share)
                previewContent(runBlocking { share.previewCase(preferences, case) }).date
            }
            val expected = listOf(PreviewCase.DEFAULT_DATE, LocalDate.of(2024, 2, 29))
            assertEquals(settings, expected, days)
        }
    }

    @Test
    fun choicesThatHideEachOtherFail() {
        val dark = "system" to "theme=light,dark"
        listOf("", "share_style=night", "share_style=sunset.match-theme").forEach {
            val message = failure("share-image", it, dark)
            assertTrue(message, message.contains("share_style=match-theme"))
        }
        val surfMode = failure("share-image", "share_scene=default.winter, surf_mode=on")
        assertTrue(surfMode, surfMode.contains("surf_mode=on"))
        listOf("share_scene=winter, surf_art=off", "surf_mode=on, surf_art=off").forEach {
            val message = failure("share-image", it)
            assertTrue(message, message.contains("surf_art=off"))
        }
        listOf("surf_mode=on", "surf_art=off", "share_scene=winter, surf_mode=off").forEach {
            assertEquals(1, parse("share-image", it).cases().size)
        }
        // The Share screen itself follows the theme in every style.
        assertEquals(2, parse("share-screen", "share_style=night", dark).cases().size)
    }

    private companion object {
        /**
         * The image names the QA media repository accepts (its tools/check_evidence.py), with the
         * PNG ending that `qa-render.yml` replaces by `.webp`.
         */
        val FILE_NAME = Regex(
            "[a-z0-9-]+_[a-z0-9-]+_[a-z0-9-]+_[a-z]{2,3}(?:-[A-Za-z0-9]{2,8})*_fs[0-9]{2,3}" +
                "_[0-9]{3,4}x[0-9]{3,4}_(?:light|dark)(?:_at-[a-z0-9]+(?:-[a-z0-9]+)*)?\\.png",
        )
    }
}
