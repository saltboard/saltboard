// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaScreen
import io.github.saltboard.qa.QaState
import io.github.saltboard.spoken.ReaderNode.Flag

/** Something that happens on a screen, after which the transcript goes on. */
internal sealed interface SpokenStep

/** The phone loses its connection; nobody touches the screen. */
internal data object ConnectionLost : SpokenStep {
    override fun toString(): String = "The connection is lost"
}

/**
 * The stop that says [on], alone or else as a part, gets the focus and a double tap, or its own
 * [action].
 */
internal data class Tap(val on: String, val action: String? = null) : SpokenStep {
    override fun toString(): String =
        if (action == null) "Double tap on “$on”" else "“$action” on “$on”"

    fun find(stops: List<SpokenStop>): SpokenStop? {
        val able = stops.filter {
            if (action == null) Flag.Clickable in it.node else action in it.node.actions.values
        }
        return able.firstOrNull { it.words == on } ?: able.firstOrNull { on in it.spoken }
    }
}

/**
 * A screen of the QA job ([QaScreen]) in a state, for a transcript.
 *
 * @property settings app settings as in the job's `app_settings`.
 * @property joined how many of the newest sessions are one.
 * @property height the window's, in dp: a whole page, or the start of a long list.
 * @property steps taken one after the other once the screen is written down.
 */
internal data class SpokenCase(
    val screen: String,
    val dataSet: QaDataSet = QaDataSet.TypicalDay,
    val state: QaState = QaState.Loaded,
    val settings: String = METRIC,
    val joined: Int = 1,
    val height: Int = WHOLE_PAGE,
    val steps: List<SpokenStep> = emptyList(),
) {
    /** `activity-detail_run-with-laps`, `today_offline`: what is not the usual is named. */
    val name: String = listOfNotNull(
        screen,
        dataSet.key.takeIf { dataSet != QaDataSet.TypicalDay },
        state.key.takeIf { state != QaState.Loaded },
    ).joinToString("_")

    companion object {
        const val WHOLE_PAGE = 6000

        /** The phone is an American one, and the owner of the app reads kilometers. */
        const val METRIC = "units=metric"
    }
}

/** The transcripts, and the screens of the job that need none. */
internal object SpokenCases {
    /** The start of a list whose rows are all alike. */
    private const val LIST_START = 1300

    val ALL: List<SpokenCase> = today() + trends() + activities() + me() + metrics() + settings() +
        others()

    private fun today() = listOf(
        SpokenCase("today", steps = listOf(Tap("Previous day"))),
        SpokenCase("today", state = QaState.Loading),
        SpokenCase("today", state = QaState.Failed),
        SpokenCase("today", state = QaState.Offline),
        SpokenCase("today", state = QaState.Old, steps = listOf(ConnectionLost)),
        SpokenCase(
            "today",
            state = QaState.RefreshFailed,
            steps = listOf(Tap("Data from Garmin")),
        ),
        SpokenCase("today", QaDataSet.EmptyAccount),
        SpokenCase("today", QaDataSet.TwoWakesurfSessions, joined = 2),
        SpokenCase("day"),
        SpokenCase(
            "arrange-today",
            steps = listOf(
                Tap("Sleep", "Move down"),
                Tap("Sleep", "Move up"),
                Tap("Sleep"),
            ),
        ),
    )

    private fun trends() = listOf(
        SpokenCase("week", steps = listOf(Tap("Previous week"))),
        SpokenCase("week", QaDataSet.PartlyLoadedPeriod, QaState.Offline),
        SpokenCase("month", steps = listOf(Tap("This month"))),
    )

    private fun activities() = listOf(
        SpokenCase(
            "activities",
            QaDataSet.EverySport,
            height = LIST_START,
            steps = listOf(Tap("Walk and hike"), Tap("Period filter")),
        ),
        SpokenCase("activities", QaDataSet.TwoWakesurfSessions, height = LIST_START),
        SpokenCase("activities-filtered"),
        SpokenCase(
            "activity-detail",
            QaDataSet.RunWithLaps,
            steps = listOf(
                Tap("selected, Lap 2"),
                Tap("Selected, Lap 2"),
                Tap("Elevation gain"),
            ),
        ),
        SpokenCase("activity-detail", QaDataSet.PoolSwim),
        SpokenCase("activity-detail", QaDataSet.RoadRide),
        SpokenCase("activity-detail", QaDataSet.WakesurfSession),
        SpokenCase("activity-detail", QaDataSet.StrengthWorkout),
        SpokenCase("activity-detail", QaDataSet.FileNotSaved, QaState.Offline),
        SpokenCase("activity-detail-lap-2", QaDataSet.WalkWithIndoorLaps),
        SpokenCase("activity-map", QaDataSet.RunWithLaps),
        SpokenCase("joined-session", QaDataSet.TwoWakesurfSessions, joined = 2),
        SpokenCase("share-screen", QaDataSet.RunWithLaps, steps = listOf(Tap("Sunset"))),
    )

    private fun me() = listOf(
        SpokenCase("me", QaDataSet.ChangingMonths),
        SpokenCase("me", QaDataSet.NineDays),
        SpokenCase("all-metrics"),
    )

    private fun metrics() = listOf(
        SpokenCase(
            "metric-heart-rate",
            steps = listOf(
                Tap("Heart rate", "Previous point"),
                Tap("Heart rate", "Previous point"),
                Tap("Heart rate", "Next point"),
            ),
        ),
        SpokenCase("metric-hrv"),
        SpokenCase("metric-body-battery", steps = listOf(Tap("30 points", "Previous point"))),
        SpokenCase("metric-body-battery-yesterday"),
        SpokenCase("metric-stress"),
        SpokenCase("metric-spo2"),
        SpokenCase(
            "metric-sleep",
            steps = listOf(Tap("30 points", "Previous point"), Tap("90 days")),
        ),
        SpokenCase("metric-steps"),
        SpokenCase("metric-intensity"),
        SpokenCase("metric-calories", steps = listOf(Tap("Calories, Active"))),
        SpokenCase("metric-distance"),
        SpokenCase("metric-weight", steps = listOf(Tap("8 points", "Previous point"))),
        SpokenCase("metric-weight-body-fat"),
        SpokenCase("metric-weight", QaDataSet.ThreeWeighIns),
        SpokenCase("metric-vo2-max"),
        SpokenCase("metric-vo2-max-all", QaDataSet.Vo2MaxSixYears),
        SpokenCase("metric-fitness-age"),
    )

    private fun settings() = listOf(
        SpokenCase("settings", steps = listOf(Tap("Show weight"))),
        SpokenCase("settings-replace-key"),
        SpokenCase("settings-clear", steps = listOf(Tap("Clear"))),
        SpokenCase("settings-reset", steps = listOf(Tap("Reset"))),
        SpokenCase("settings-log-out"),
        SpokenCase("language"),
        SpokenCase("licences"),
    )

    private fun others() = listOf(
        SpokenCase("login"),
        SpokenCase("developer-options"),
        SpokenCase("network-log"),
        SpokenCase("network-log-entry"),
    )

    /** The screens of the job without a transcript, each with the reason. */
    val WITHOUT: Map<String, String> = mapOf(
        "share-image" to "an image, which no screen reader reads; share-screen describes it",
        "licence-text" to "one stop under the bar of licences, in the words of its authors",
        "activity-detail-lap-1" to "activity-detail-lap-2 with another lap",
        "activity-detail-lap-3" to "activity-detail-lap-2 with another lap",
        "activity-detail-lap-4" to "activity-detail-lap-2 with another lap",
        "metric-weight-d7" to "metric-weight on another range",
        "metric-intensity-d7" to "metric-intensity on another range",
        "metric-intensity-d90" to "metric-intensity on another range",
        "metric-intensity-y1" to "metric-intensity on another range",
        "metric-calories-d7" to "metric-calories on another range",
        "metric-calories-d90" to "metric-calories on another range",
        "metric-calories-y1" to "metric-calories on another range",
        "metric-calories-active" to "metric-calories with the other choice of its switch",
        "metric-calories-d7-active" to "metric-calories with another range and choice",
        "metric-calories-d90-active" to "metric-calories with another range and choice",
        "metric-calories-y1-active" to "metric-calories with another range and choice",
    )
}
