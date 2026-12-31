// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.core.ui.art.SceneClassifier
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.activityMetrics
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.GarminProducts
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.GarminProductNames
import java.time.LocalDate

/**
 * Everything the share image needs from one activity, or from joined sessions (3.2, 3.5): the
 * sport and date, the hero and secondary metrics, the GPS tracks, the wakesurf run starts and the
 * attribution. The start time is deliberately absent: date only (3.3).
 */
data class ShareContent(
    /**
     * The activity's name, shown only on request; null when joined sessions have different ones.
     */
    val name: String?,
    val typeKey: String,
    val sport: SessionSport,
    val date: LocalDate?,
    val place: String?,
    val hero: SessionMetric?,
    /**
     * Secondary metrics in default order: the first three are shown, the rest can be swapped in.
     */
    val metrics: List<SessionMetric>,
    /** One GPS track per session, in the order of [parts]; one without GPS is empty. */
    val tracks: List<List<LatLon>>,
    /** The starts of the wakesurf runs of a single activity; joined sessions show none. */
    val runStarts: List<LatLon>,
    val deviceModel: String?,
    val notFromGarmin: Boolean,
    val sweatMl: Double?,
    /** Units of every metric above and of the sweat line (docs/ux-units.md 5). */
    val units: UnitSystem = UnitSystem.Metric,
    /**
     * Where the activity happened, as a scene setting (docs/ux-art.md §7): worked out on the
     * phone from the start point, date and elevation; the coordinates never leave the device.
     */
    val sceneSetting: SceneSetting = SceneSetting.Tropical,
    /**
     * The light of the style "Time of day" ([shareLight]); the image never says the time itself.
     */
    val timeOfDay: SceneLight = SceneLight.LowSun,
    /** The joined sessions, two or more; empty for one activity. */
    val parts: List<SharePart> = emptyList(),
) {
    val hasTrack: Boolean get() = tracks.any { it.size >= 2 }
}

/**
 * Builds the share content of one activity; [fit] adds the device model (named by [productNames]),
 * wakesurf runs, pool intervals and the track when [details] have none. The image follows the
 * units setting ([units]), like the screens; a swim in a pool follows the pool
 * ([ActivityRuns.swimUnit]).
 */
fun buildShareContent(
    activity: Activity,
    details: ActivityDetails?,
    fit: ActivityRuns?,
    units: UnitSystem = UnitSystem.Metric,
    productNames: GarminProductNames = GarminProducts,
): ShareContent {
    val s = activity.summaryDTO ?: ActivitySummary()
    val sport = SessionSport.of(activity.typeKey)
    val metrics = activityMetrics(activity, fit, units)
    val track = trackOf(details, fit)
    val notFromGarmin =
        activity.metadataDTO?.manufacturer?.let { !it.equals("GARMIN", ignoreCase = true) } ?: false
    return ShareContent(
        name = activity.activityName?.trim()?.ifEmpty { null },
        typeKey = activity.typeKey,
        sport = sport,
        date = s.startLocalDateTime?.toLocalDate(),
        place = activity.locationName?.takeIf { it.isNotBlank() },
        hero = metrics.hero,
        metrics = metrics.others,
        tracks = listOf(track),
        runStarts = fit?.runs.orEmpty().mapNotNull { r ->
            r.lats.firstOrNull()?.let { lat -> lat to r.lons.first() }
        },
        deviceModel = if (notFromGarmin) null else fit?.device?.modelName(productNames),
        notFromGarmin = notFromGarmin,
        sweatMl = s.waterEstimated?.takeIf { it > 0.0 },
        units = units,
        sceneSetting = sceneSetting(activity.typeKey, s, startPlace(s, track)),
        timeOfDay = shareLight(listOf(s.shareTime), startPlace(s, track)),
    )
}

/** The details' polyline, else the FIT file's positions (#221). */
private fun trackOf(details: ActivityDetails?, fit: ActivityRuns?): List<LatLon> =
    ActivityRuns.trackOf(details, fit).mapNotNull { p ->
        val lat = p.lat ?: return@mapNotNull null
        val lon = p.lon ?: return@mapNotNull null
        if (p.valid == false) null else lat to lon
    }

/**
 * The start point, else the track's first one; null without a position. What is no place on earth,
 * such as 0,0, does not hide a real one.
 */
internal fun startPlace(s: ActivitySummary, track: List<LatLon>): LatLon? {
    val start = s.startLatitude?.let { lat -> s.startLongitude?.let { lat to it } }
    return (sequenceOf(start) + track).filterNotNull()
        .firstOrNull { (lat, lon) -> SceneClassifier.isPlace(lat, lon) }
}

/** The [start] picks the local scene, on the phone only. */
private fun sceneSetting(typeKey: String, s: ActivitySummary, start: LatLon?): SceneSetting =
    SceneClassifier.classify(
        lat = start?.first,
        lon = start?.second,
        date = s.startLocalDateTime?.toLocalDate(),
        elevationM = s.minElevation?.takeIf { !s.elevationUnreliable },
        motif = SportMotif.fromTypeKey(typeKey),
    )
