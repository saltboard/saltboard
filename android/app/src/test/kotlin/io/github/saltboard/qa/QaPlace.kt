// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.feature.share.PreviewSport

/**
 * The item `activity_place=town` of the `app_settings` input (android/docs/qa-screenshots.md, "The
 * invented town"): the wakesurf session or the shared run takes place in the invented town, with
 * its drawn track, the numbers of that track and the town's map under it. Without it every map is
 * the plain stand-in.
 */
object QaPlace {
    const val KEY = "activity_place"
    private const val TOWN = "town"

    /** The screens that show the map of the newest activity. */
    private val ACTIVITY = setOf(
        QaScreen.Kind.ActivityDetail,
        QaScreen.Kind.ActivityDetailLap,
        QaScreen.Kind.ActivityMap,
    )

    /** Whether [appSettings] asks for the town, and the text without that item. */
    fun split(appSettings: String): Pair<Boolean, String> {
        val (place, rest) = appSettings.split(',', ' ', '\n', '\t')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .partition { it.substringBefore('=') == KEY }
        if (place.any { it != "$KEY=$TOWN" }) {
            throw QaInputException("${place.joinToString()}: expected $KEY=$TOWN.")
        }
        return place.isNotEmpty() to rest.joinToString(",")
    }

    /** Fails when [request] puts something into the town that has no track there. */
    fun check(request: QaRequest) {
        if (!request.inTown) return
        val fits = when (request.screen.kind) {
            in ACTIVITY -> request.dataSet == QaDataSet.WakesurfSession

            QaScreen.Kind.ShareImage -> request.shares.all {
                it?.sport == PreviewSport.Run && it.parts == 1
            }

            else -> false
        }
        if (!fits) {
            throw QaInputException(
                "$KEY=$TOWN has two tracks: that of ${QaDataSet.WakesurfSession.key} on " +
                    "${ACTIVITY.joinToString { it.key }}, and that of share_sport=run with one " +
                    "part on ${QaScreen.Kind.ShareImage.key}.",
            )
        }
    }
}
