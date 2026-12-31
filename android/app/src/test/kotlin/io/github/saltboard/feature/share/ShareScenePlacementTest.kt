// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.ui.geometry.Offset
import io.github.saltboard.core.ui.art.ArtPaint
import io.github.saltboard.core.ui.art.ArtScene
import io.github.saltboard.core.ui.art.NightSceneTest
import io.github.saltboard.core.ui.art.SceneBox
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.ScenePart
import io.github.saltboard.core.ui.art.ScenePartKind
import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.art.ScenePlacement
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.bounds
import io.github.saltboard.core.ui.art.rings
import io.github.saltboard.core.ui.art.sceneSettings
import io.github.saltboard.core.ui.art.sportArtScene
import io.github.saltboard.core.ui.art.sportCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules of the share image's composition (docs/ux-activity-extras.md 3.2) for every sport in
 * every scene setting, as Story and Post, with and without a map: the core is whole and large, the
 * sun is whole or absent, and no prop is cut or hidden. The panel and the pill are where the card
 * lays them out ([ShareSceneRenderTest] checks the same rules against the rendered card), for a
 * usual panel, a tall one, and a pill on the right as in Arabic.
 */
class ShareScenePlacementTest {
    /**
     * [scene] is what is there under [light]; the cases of one sport and setting share its layers.
     */
    private class Case(
        val motif: SportMotif,
        val setting: SceneSetting,
        val format: ShareFormat,
        val map: Boolean,
        val tall: Boolean,
        val rightToLeft: Boolean,
        val light: SceneLight = SceneLight.LowSun,
        val scene: ArtScene = sportArtScene(motif, setting).under(light),
    ) {
        val covers = covers(format, map, if (tall) 160f else 0f, rightToLeft)
        val parts = scene.parts
        val core = sportCore(motif, setting)
        val place = shareScenePlacement(format, map, core, parts, covers)

        override fun toString() =
            "$motif $setting $format map=$map tall=$tall rightToLeft=$rightToLeft $light"
    }

    private val cases = SportMotif.entries.flatMap { motif ->
        sceneSettings(motif).flatMap { setting ->
            val scene = sportArtScene(motif, setting)
            SceneLight.entries.flatMap { light ->
                val there = scene.under(light)
                ShareFormat.entries.flatMap { format ->
                    listOf(false, true).flatMap { map ->
                        listOf(false to false, true to false, false to true).map { (tall, rtl) ->
                            Case(motif, setting, format, map, tall, rtl, light, there)
                        }
                    }
                }
            }
        }
    }

    private fun check(rule: (Case) -> String?) {
        val failures = cases.mapNotNull { case -> rule(case)?.let { "$case: $it" } }
        assertTrue(failures.take(20).joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun theCoreIsWholeAndClearOfThePanelAndThePill() = check { case ->
        val core = case.place.toImage(case.core.reach, case.format.widthPx.toFloat())
        val spaces = shareCoreSpaces(case.format, case.map, case.covers)
        "core $core is in none of $spaces".takeIf { spaces.none { it.grown(0.5f).holds(core) } }
    }

    @Test
    fun theFigureIsLarge() = check { case ->
        val height =
            (case.core.person ?: case.core.reach).height * case.place.scale / case.format.heightPx
        val least = LEAST_HEIGHT.getValue(case.format to case.map) * when (case.motif) {
            in LYING -> 0.5f
            in WITH_LARGE_GEAR -> 0.6f
            else -> 1f
        } * (if (case.tall) 0.7f else 1f)
        "figure of $height, at least $least".takeIf { height < least }
    }

    @Test
    fun aStandingRunnerIsFifteenPercentOfAPostWithoutAMap() {
        val case = Case(
            SportMotif.Run,
            SceneSetting.Tropical,
            ShareFormat.Post,
            map = false,
            tall = false,
            rightToLeft = false,
        )
        val person = checkNotNull(case.core.person)
        assertEquals(0.15f, person.height * case.place.scale / ShareFormat.Post.heightPx, 0.005f)
    }

    @Test
    fun everyPartIsWholeOrAbsent() = check { case ->
        case.shown().firstNotNullOfOrNull { (part, box) ->
            val window = part.kind == ScenePartKind.Window
            val image = SceneBox(
                0f,
                0f,
                case.format.widthPx.toFloat(),
                case.format.heightPx.toFloat(),
            )
            when {
                !window && !image.holds(box) -> "${part.kind} $box is cut by the edge"
                box.overlaps(case.covers.panel) -> "${part.kind} $box is under the panel"
                !window && box.overlaps(case.covers.pill) -> "${part.kind} $box is under the pill"
                else -> null
            }
        }
    }

    @Test
    fun nothingStandsBeforeTheSun() = check { case ->
        val shown = case.shown()
        val sun = shown.firstOrNull { it.first.kind.isSkyLight } ?: return@check null
        val width = case.format.widthPx.toFloat()
        val at = checkNotNull(case.place.parts[case.parts.indexOf(sun.first)])
        val before = case.parts.indices.filter { case.parts[it] !== sun.first }.mapNotNull { i ->
            // The fronds of a palm reach out of its box; the other parts are all in theirs.
            case.place.parts[i]?.let { place ->
                val part = case.parts[i]
                if (part.painted == part.box) place.of(part.box) else part.painted.moved(place.dx)
            }
        }.map { case.place.toImage(it, width) } +
            (case.core.boxes + case.core.lines).map { case.place.toImage(it, width) }
        when {
            !sun.first.clearOfLand(at.dx) -> "the land hides the sun at ${sun.second}"

            else -> {
                // The light of the high sun needs half its radius of free sky.
                val clear = if (sun.first.kind == ScenePartKind.HighSun) 4.9f else 0f
                val free = sun.second.grown(clear * case.place.scale)
                before.firstOrNull(free::overlaps)?.let { "$it is at ${sun.second}" }
            }
        }
    }

    @Test
    fun propsStandClearOfTheCoreAndOfEachOther() = check { case ->
        val width = case.format.widthPx.toFloat()
        val props = case.shown().filter { it.first.kind == ScenePartKind.Prop }.map { it.second }
        val core = case.core.boxes.map { case.place.toImage(it, width) }
        props.withIndex().firstNotNullOfOrNull { (i, prop) ->
            (core + props.drop(i + 1)).firstOrNull(prop::overlaps)?.let { "$prop is on $it" }
        }
    }

    @Test
    fun aCloudStandsAloneInTheSky() = check { case ->
        val width = case.format.widthPx.toFloat()
        val clouds = case.parts.indices.filter {
            case.parts[it].kind == ScenePartKind.Cloud && case.place.parts[it] != null
        }
        fun box(i: Int): SceneBox {
            val at = checkNotNull(case.place.parts[i])
            return case.place.toImage(at.ofPainted(case.parts[i]), width)
        }
        clouds.firstNotNullOfOrNull { i ->
            val before = case.parts.indices.filter { other ->
                val kind = case.parts[other].kind
                other != i && case.place.parts[other] != null &&
                    (kind.isSkyLight || kind in listOf(ScenePartKind.Prop, ScenePartKind.Cloud))
            }.map(::box) + case.core.boxes.map { case.place.toImage(it, width) }
            val dx = checkNotNull(case.place.parts[i]).dx
            when {
                !case.parts[i].clearOfLand(dx) -> "a hill hides a part of cloud $i"
                else -> before.firstOrNull(box(i)::overlaps)?.let { "cloud $i touches $it" }
            }
        }
    }

    @Test
    fun mostScenesKeepTheirSunAndAPropInAPost() {
        // The rules above also hold for an empty scene, so what they must leave is checked here.
        val posts = cases.filter { it.format == ShareFormat.Post && !it.map && !it.tall }
        fun share(kind: ScenePartKind): Float {
            val with = posts.filter { case -> case.parts.any { it.kind == kind } }
            return with.count { case -> case.shown().any { it.first.kind == kind } } /
                with.size.toFloat()
        }
        assertTrue("suns ${share(ScenePartKind.Sun)}", share(ScenePartKind.Sun) >= 0.5f)
        val high = share(ScenePartKind.HighSun)
        assertTrue("high suns $high", high >= 0.8f)
        assertTrue("clouds ${share(ScenePartKind.Cloud)}", share(ScenePartKind.Cloud) >= 0.8f)
        assertTrue("moons ${share(ScenePartKind.Moon)}", share(ScenePartKind.Moon) >= 0.8f)
        assertTrue("lamps ${share(ScenePartKind.Lamp)}", share(ScenePartKind.Lamp) >= 0.8f)
        assertTrue("props ${share(ScenePartKind.Prop)}", share(ScenePartKind.Prop) >= 0.8f)
    }

    @Test
    fun aHeadlampStepsInWhereNeitherTheMoonNorALampIsShown() {
        fun Case.has(vararg kinds: ScenePartKind) = shown().any { it.first.kind in kinds }
        check { case ->
            val able = case.parts.any { it.kind == ScenePartKind.Headlamp }
            val lit = case.has(ScenePartKind.Moon, ScenePartKind.Lamp)
            "a headlamp beside a light, or none in the dark"
                .takeIf { able && case.has(ScenePartKind.Headlamp) == lit }
        }
        val run = Case(
            SportMotif.Run,
            SceneSetting.Tropical,
            ShareFormat.Story,
            map = true,
            tall = false,
            rightToLeft = false,
            SceneLight.Moon,
        )
        assertTrue(run.has(ScenePartKind.Headlamp))
    }

    @Test
    fun aPitchInAPostHasItsFloodlightAtNight() = check { case ->
        val outdoor = case.parts.any { it.kind == ScenePartKind.Moon }
        val post = case.format == ShareFormat.Post && !case.map && !case.tall
        "no mast".takeIf {
            case.motif in NightSceneTest.FLOODLIT && outdoor && post &&
                case.shown().none { it.first.kind == ScenePartKind.Lamp }
        }
    }

    @Test
    fun theSunStaysOnTheSideThatLightsTheScene() = check { case ->
        // Trees, rocks and hills are painted with their dark side away from the sun. Under a map
        // the free strip is so narrow that the sun may have to stand on the other side.
        val sun = case.parts.indexOfFirst { it.kind.isSkyLight }
        val at = case.place.parts.getOrNull(sun)
        if (case.map || at == null || case.motif !in LIT) return@check null
        val drawn = case.parts[sun].box.centerX
        val figure = case.core.reach.centerX
        "the sun moves from $drawn to ${drawn + at.dx}, past the figure at $figure"
            .takeIf { (drawn < figure) != (drawn + at.dx < figure) }
    }

    @Test
    fun aLandSceneShowsNoMoreThanItsStonesCover() = check { case ->
        // The stones and tufts of grass lie only in this width (design/sport-art/settings.py
        // `SEEN`).
        if (case.motif.isWater || case.motif == SportMotif.OpenWater) return@check null
        val width = case.format.widthPx.toFloat()
        val seen = case.place.toScene(SceneBox(0f, 0f, width, 1f), width)
        "the image shows x ${seen.left} to ${seen.right}"
            .takeIf { seen.left < -60f || seen.right > 660f }
    }

    @Test
    fun aPostShowsEverySummitNearTheFigure() = check { case ->
        // No summit there is higher (design/sport-art/settings.py `TOP_OF_POST`). A tall panel
        // leaves room for the figure only.
        val usual = case.format == ShareFormat.Post && !case.map && !case.tall
        if (!usual || case.motif !in LIT) return@check null
        val width = case.format.widthPx.toFloat()
        val top = case.place.toScene(SceneBox(0f, 0f, width, 1f), width).top
        "the image begins at y $top".takeIf { top > 74f }
    }

    @Test
    fun noPropCoversMoreThanAThirdOfAnother() = check { case ->
        // The crowns of two palms would look like one.
        val painted = case.parts.zip(case.place.parts).mapNotNull { (part, at) ->
            at?.takeIf { part.kind == ScenePartKind.Prop }?.ofPainted(part)
        }
        painted.withIndex().firstNotNullOfOrNull { (i, a) ->
            painted.drop(i + 1).firstOrNull { b ->
                val shared = minOf(a.right, b.right) - maxOf(a.left, b.left)
                shared > minOf(a.width, b.width) / 3f + 0.01f
            }?.let { "$a merges with $it" }
        }
    }

    @Test
    fun noLeafIsBehindTheHeadInAnImageWithoutAMap() = check { case ->
        val person = case.core.person
        if (case.map || person == null || case.motif !in LIT) return@check null
        // Everyone leans forward or stands upright, so the head is not in the back half of the box.
        val head = person.copy(
            left = person.centerX - person.height * 0.1f,
            bottom = person.top + person.height * 0.2f,
        )
        val layers = case.scene.layers
        case.parts.zip(case.place.parts).firstNotNullOfOrNull { (part, at) ->
            if (part.kind != ScenePartKind.Prop || at == null) return@firstNotNullOfOrNull null
            val x = part.box.centerX
            val foot = part.box.bottom
            part.layers.flatMap { layers[it].rings().flatten() }.map { point ->
                Offset(x + at.dx + (point.x - x) * at.scale, foot + (point.y - foot) * at.scale)
            }.firstOrNull { it.x in head.left..head.right && it.y in head.top..head.bottom }
                ?.let { "a prop at $it is behind the head $head" }
        }
    }

    @Test
    fun inAParkNothingStandsInThePondOrBeforeTheBridge() = check { case ->
        // On a court or a pitch a hedge hides the pond.
        val lawn = case.setting.place == ScenePlace.Park && case.motif !in BEHIND_A_HEDGE
        if (!lawn) return@check null
        val moving = case.parts.flatMap { it.layers }
        val still = case.scene.layers.filterIndexed { i, _ -> i !in moving }
        fun painted(colours: Set<Long>) = still.filter { layer ->
            (layer.light as? ArtPaint.Solid)?.argb in colours
        }
        val pond = painted(POND).single().rings().single()
        val bridge = painted(BRIDGE).single().bounds()
        case.parts.zip(case.place.parts).firstNotNullOfOrNull { (part, at) ->
            if (part.kind != ScenePartKind.Prop || at == null) return@firstNotNullOfOrNull null
            // The trunk of a tree without its shadows, each of which is there under some lights
            // only, or the whole bench.
            val foot = part.box.bottom
            val points = part.layers.map { case.scene.layers[it] }
                .filter { it.light != null && it.day != null }
                .flatMap { it.rings().flatten() }
                .filter { it.y >= foot - TRUNK }
            fun x(of: Float) = part.box.centerX + at.dx + (of - part.box.centerX) * at.scale
            val base = SceneBox(
                x(points.minOf { it.x }),
                foot - TRUNK * at.scale,
                x(points.maxOf { it.x }),
                foot,
            )
            val wet = generateSequence(base.left) { it + 1f }.takeWhile { it <= base.right }
                .any { x -> listOf(base.top, foot).any { y -> pond.holds(Offset(x, y)) } }
            "a prop at $base is in the pond or before the bridge"
                .takeIf { wet || base.overlaps(bridge) }
        }
    }

    private fun List<Offset>.holds(at: Offset): Boolean = zip(drop(1) + first()).count { (a, b) ->
        a.y > at.y != b.y > at.y && at.x < (b.x - a.x) * (at.y - a.y) / (b.y - a.y) + a.x
    } % 2 == 1

    @Test
    fun theSummitFlagIsShownOnHighPeaksOnly() {
        sceneSettings(SportMotif.Hike).forEach { setting ->
            ShareFormat.entries.forEach { format ->
                val case = Case(
                    SportMotif.Hike,
                    setting,
                    format,
                    map = false,
                    tall = false,
                    rightToLeft = false,
                )
                assertEquals(
                    "$setting $format",
                    setting in setOf(
                        SceneSetting.Mountains,
                        SceneSetting.Winter,
                        SceneSetting.WinterCoast,
                    ),
                    case.shown().any { it.first.kind == ScenePartKind.Landmark },
                )
            }
        }
    }

    @Test
    fun aSummitFlagThatIsWholeStaysWhenItDoesNotFitInWithTheHiker() {
        // A title on two lines makes the panel of a story this much taller.
        val covers = covers(ShareFormat.Story, map = false, extra = 100f, rightToLeft = false)
        val scene = sportArtScene(SportMotif.Hike, SceneSetting.Mountains).under(SceneLight.LowSun)
        val core = sportCore(SportMotif.Hike, SceneSetting.Mountains)
        val place = shareScenePlacement(ShareFormat.Story, false, core, scene.parts, covers)
        val flag = scene.parts.indexOfFirst { it.kind == ScenePartKind.Landmark }
        val space = shareCoreSpaces(ShareFormat.Story, false, covers).single()
        val box = place.toImage(scene.parts[flag].box, ShareFormat.Story.widthPx.toFloat())
        assertTrue("$box is in $space", !space.holds(box))
        assertNotNull(place.parts[flag])
    }

    @Test
    fun thePadelCourtIsAlwaysClosedByItsGlassBackWall() = check { case ->
        if (case.motif != SportMotif.Padel) return@check null
        "the court ends in the open"
            .takeIf { case.shown().none { it.first.kind == ScenePartKind.Landmark } }
    }

    @Test
    fun everySceneSportHasARenderedPreview() {
        assertEquals(SportMotif.entries.toSet(), PREVIEW_MOTIFS.filterNotNull().toSet())
    }

    private fun Case.shown(): List<Pair<ScenePart, SceneBox>> =
        shownParts(parts, place, format.widthPx.toFloat())

    private companion object {
        /** The colours of the pond by season and of the bridge (design/sport-art/places.py). */
        val POND = setOf(0xFF7CC3D0, 0xFFA9CFE0, 0xFF9CC4D2)
        val BRIDGE = setOf(0xFFA9794F)

        /** The height (viewport units) up to which a trunk has no boughs, and that of a bench. */
        const val TRUNK = 14f

        val BEHIND_A_HEDGE = setOf(
            SportMotif.Tennis,
            SportMotif.Padel,
            SportMotif.Pickleball,
            SportMotif.Basketball,
            SportMotif.Football,
        )

        /** Least height of a standing figure as a share of the image, by format and map. */
        val LEAST_HEIGHT = mapOf(
            (ShareFormat.Post to false) to 0.125f,
            (ShareFormat.Post to true) to 0.099f,
            (ShareFormat.Story to false) to 0.088f,
            (ShareFormat.Story to true) to 0.074f,
        )

        /** The sports on land, whose props and hills have a light and a dark side. */
        val LIT = setOf(
            SportMotif.Run,
            SportMotif.Trail,
            SportMotif.Walk,
            SportMotif.Hike,
            SportMotif.Bike,
            SportMotif.Gravel,
            SportMotif.Mtb,
            SportMotif.Track,
            SportMotif.Skateboard,
            SportMotif.InlineSkate,
            SportMotif.Scooter,
            SportMotif.Football,
            SportMotif.Golf,
        ) + SportMotif.entries.filter { it.isWinter }

        /** Swimmers lie in the water. */
        val LYING = setOf(SportMotif.PoolSwim, SportMotif.OpenWater)

        /** The whole kite, boat or sail takes room from the person, who sits low in a boat. */
        val WITH_LARGE_GEAR = setOf(
            SportMotif.Kitesurf,
            SportMotif.Wakeboard,
            SportMotif.Waterski,
            SportMotif.Scull,
            SportMotif.Kayak,
            SportMotif.Sailing,
        )

        /**
         * Panel and pill as `ShareCard` lays them out, the panel at its measured height and [extra]
         * px.
         */
        fun covers(
            format: ShareFormat,
            map: Boolean,
            extra: Float,
            rightToLeft: Boolean,
        ): ShareCovers {
            val story = format == ShareFormat.Story
            val side = if (story) 66f else 48f
            val gap = if (story) 30f else 26f
            val height = (if (story) 484f else 448f) + extra
            val slotTop = format.safeTopPx + (if (story) 40f else 48f)
            val room = format.heightPx - format.safeBottomPx - slotTop -
                height - PILL_HEIGHT - 2 * gap
            val top = slotTop + shareTopHeight(format, map, parts = 0, room = room.toInt()) + gap
            val pillTop = top + height + gap
            val pillLeft = if (rightToLeft) format.widthPx - side - PILL_WIDTH else side
            return ShareCovers(
                SceneBox(side, top, format.widthPx - side, top + height),
                SceneBox(pillLeft, pillTop, pillLeft + PILL_WIDTH, pillTop + PILL_HEIGHT),
            )
        }

        const val PILL_HEIGHT = 108f
        const val PILL_WIDTH = 390f
    }
}

/**
 * The parts of a scene that [place] shows, with their boxes in pixels of an image [widthPx] wide.
 */
internal fun shownParts(
    parts: List<ScenePart>,
    place: ScenePlacement,
    widthPx: Float,
): List<Pair<ScenePart, SceneBox>> = parts.zip(place.parts).mapNotNull { (part, at) ->
    at?.let { part to place.toImage(it.of(part.box), widthPx) }
}
