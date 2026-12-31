// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SceneSetting
import java.time.LocalDate

/**
 * One share image with synthetic data ([previewModel]), for the tests of the image and the QA
 * screenshots: [sport] in [format] and [style], with the map card, the route alone or neither.
 */
data class PreviewCase(
    val sport: PreviewSport,
    val format: ShareFormat,
    val mapMode: ShareMapMode,
    val style: ShareStyle,
    /** Surf mode on: the tropical scene (the snow sports' twist) whatever the auto setting. */
    val surfMode: Boolean = false,
    /** The phone's dark mode, which "Match theme" follows. */
    val darkTheme: Boolean = false,
    /**
     * Where the activity was, or the chosen place; null is the setting without a position (the
     * sport's own).
     */
    val scene: SceneSetting? = null,
    /** "Surf art": the sport's scene; the generic backdrop without it. */
    val surfArt: Boolean = true,
    /** "Show Saltboard". */
    val showBrand: Boolean = true,
    val deviceModel: String? = "fenix 8",
    /** Joined sessions on the image; 1 is a single activity. */
    val parts: Int = 1,
    /** "Show activity name". */
    val showName: Boolean = false,
    /**
     * The hour (0 to 23) in the middle of the activity on the clock of its place, which picks the
     * light of the style "Time of day": the synthetic activities have no position.
     */
    val hour: Int = DEFAULT_HOUR,
    /**
     * The run is the one around the marina of the invented town ([townRun]), on that town's map.
     */
    val inTown: Boolean = false,
    /** The day of the activity, or of all joined sessions. */
    val date: LocalDate = DEFAULT_DATE,
) {
    /** What the case shows, for the messages of the tests. */
    val label: String
        get() = "%s-%s-%s-%s".format(
            if (surfMode) "surfmode" else style.name.lowercase(),
            format.name.lowercase(),
            when (mapMode) {
                ShareMapMode.Map -> "map"
                ShareMapMode.RouteOnly -> "route"
                ShareMapMode.None -> "nomap"
            },
            sport.key,
        )

    companion object {
        /** In the morning, by daylight. */
        const val DEFAULT_HOUR = 10
        val DEFAULT_DATE: LocalDate = LocalDate.of(2026, 12, 5)
    }
}
