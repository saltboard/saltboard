// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import java.util.Locale

/*
 * Names of Garmin activity types (`typeKey`, e.g. `wakesurfing`) in the app's language
 * (docs/ux-i18n.md 8): Garmin sends codes, never words, so the app translates the codes it knows
 * and writes any other code as English words ("ice_skating" → "Ice skating"). A raw key never
 * reaches the screen.
 */

private val TYPE_NAMES: Map<String, Int> = mapOf(
    "running" to R.string.act_type_running,
    "treadmill_running" to R.string.act_type_treadmill_running,
    "trail_running" to R.string.act_type_trail_running,
    "indoor_running" to R.string.act_type_indoor_running,
    "track_running" to R.string.act_type_track_running,
    "walking" to R.string.act_type_walking,
    "casual_walking" to R.string.act_type_casual_walking,
    "speed_walking" to R.string.act_type_speed_walking,
    "hiking" to R.string.act_type_hiking,
    "mountaineering" to R.string.act_type_mountaineering,
    "cycling" to R.string.act_type_cycling,
    "road_biking" to R.string.act_type_road_biking,
    "mountain_biking" to R.string.act_type_mountain_biking,
    "gravel_cycling" to R.string.act_type_gravel_cycling,
    "indoor_cycling" to R.string.act_type_indoor_cycling,
    "e_bike_fitness" to R.string.act_type_e_bike_fitness,
    "lap_swimming" to R.string.act_type_lap_swimming,
    "open_water_swimming" to R.string.act_type_open_water_swimming,
    "wakesurfing" to R.string.act_type_wakesurfing,
    "wakeboarding" to R.string.act_type_wakeboarding,
    "surfing" to R.string.act_type_surfing,
    "stand_up_paddleboarding" to R.string.act_type_stand_up_paddleboarding,
    "kayaking" to R.string.act_type_kayaking,
    "rowing" to R.string.act_type_rowing,
    "indoor_rowing" to R.string.act_type_indoor_rowing,
    "kiteboarding" to R.string.act_type_kiteboarding,
    "windsurfing" to R.string.act_type_windsurfing,
    "sailing" to R.string.act_type_sailing,
    "strength_training" to R.string.act_type_strength_training,
    "indoor_cardio" to R.string.act_type_indoor_cardio,
    "hiit" to R.string.act_type_hiit,
    "yoga" to R.string.act_type_yoga,
    "pilates" to R.string.act_type_pilates,
    "elliptical" to R.string.act_type_elliptical,
    "stair_climbing" to R.string.act_type_stair_climbing,
    "resort_skiing" to R.string.act_type_resort_skiing,
    "resort_skiing_snowboarding" to R.string.act_type_resort_skiing_snowboarding,
    "resort_snowboarding" to R.string.act_type_resort_snowboarding,
    "paddelball" to R.string.act_type_padel,
    "padel" to R.string.act_type_padel,
    "incident_detected" to R.string.act_type_incident_detected,
    "multi_sport" to R.string.act_type_multi_sport,
    "other" to R.string.act_type_other,
)

/** `wakeboarding_v2`, `resort_skiing_snowboarding_ws`: Garmin's version suffixes. */
private val VERSION_SUFFIX = Regex("(_v\\d+|_ws)$")

/** [typeKey] in lower case without Garmin's version suffix. */
fun normalizedTypeKey(typeKey: String): String = typeKey.lowercase().replace(VERSION_SUFFIX, "")

/** The string resource naming [typeKey]; null for a type the app has no name for. */
@StringRes
fun activityTypeNameRes(typeKey: String): Int? = TYPE_NAMES[normalizedTypeKey(typeKey)]

/**
 * The English fallback for a type without a name: the key in words ("ice_skating" → "Ice
 * skating"), or null for an empty key.
 */
fun humanizedTypeKey(typeKey: String): String? = normalizedTypeKey(typeKey)
    .replace('_', ' ')
    .trim()
    .replaceFirstChar { it.titlecase(Locale.ROOT) }
    .ifEmpty { null }

/** Display name of a Garmin `typeKey` ("Wakesurf"; "Other" for a missing key). */
@Composable
fun activityTypeLabel(typeKey: String?): String {
    val key = typeKey.orEmpty()
    return activityTypeNameRes(key)?.let { stringResource(it) }
        ?: humanizedTypeKey(key)
        ?: stringResource(R.string.act_type_other)
}
