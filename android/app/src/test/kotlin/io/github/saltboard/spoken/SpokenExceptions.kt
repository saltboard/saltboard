// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import io.github.saltboard.spoken.SpokenRule.Abbreviation
import io.github.saltboard.spoken.SpokenRule.Name
import io.github.saltboard.spoken.SpokenRule.Nameless
import io.github.saltboard.spoken.SpokenRule.Range
import io.github.saltboard.spoken.SpokenRule.Renamed
import io.github.saltboard.spoken.SpokenRule.Sign
import io.github.saltboard.spoken.SpokenRule.StrayAction
import io.github.saltboard.spoken.SpokenRule.Twice
import io.github.saltboard.spoken.SpokenRule.Unheard
import io.github.saltboard.spoken.SpokenRule.Unit

/**
 * A rule that is broken on some screens, by design or until the issue in [reason] is solved.
 *
 * @property text what the broken stops say, in [language]; in the other languages the exception
 *   holds for the rule on the same screens.
 * @property on the transcripts that show it. One that no longer does fails: the exception goes
 *   with the fault.
 */
internal class SpokenException(
    val reason: String,
    val rules: Set<SpokenRule>,
    val text: Regex,
    val on: Set<String>,
    val language: String = SpokenTranscriptsTest.LANGUAGE,
)

internal object SpokenExceptions {
    /**
     * What is wrong with the [problems] of the screen [name]: no exception, or, when they are
     * [all] that the exceptions are about, one too many.
     */
    fun check(
        name: String,
        language: String,
        problems: List<SpokenProblem>,
        all: Boolean,
    ): List<String> {
        val here = ALL.filter { name in it.on }
        fun SpokenException.allows(problem: SpokenProblem) = problem.rule in rules &&
            (language != this.language || text.containsMatchIn(problem.stop.spoken))

        val broken = problems.filter { problem -> here.none { it.allows(problem) } }.map { "$it" }
        val solved = here.filter { all && it.language == language && problems.none(it::allows) }
            .map { "Solved, take $name out of the exception “${it.text}”: ${it.reason}" }
        return (broken + solved).distinct()
    }

    /** A fault that the transcripts show and that has no issue of its own yet. */
    private const val FOUND = "found by the transcripts (#545)"

    private val METRICS = SpokenCases.ALL.map {
        it.name
    }.filter { it.startsWith("metric-") }.toSet()

    private fun exception(reason: String, rule: SpokenRule, text: String, vararg on: String) =
        SpokenException(reason, setOf(rule), Regex(text), on.toSet())

    private val TODAY = arrayOf(
        "today",
        "today_offline",
        "today_old",
        "today_refresh-failed",
        "today_two-wakesurf-sessions",
        "day",
    )

    val ALL: List<SpokenException> = listOf(
        SpokenException("#540", setOf(Sign), Regex("""(Today|Yesterday) · """), METRICS),
        exception(
            "#540",
            Sign,
            " · ",
            "today_offline",
            "today_old",
            "week_partly-loaded-period_offline",
            "settings",
            "activity-detail_run-with-laps",
            "activity-detail_wakesurf-session",
            "metric-fitness-age",
            "metric-heart-rate",
            "metric-sleep",
            "metric-stress",
            "metric-vo2-max",
            "metric-vo2-max-all_vo2max-six-years",
        ),
        exception(
            "#540",
            Name,
            "VO2max",
            "all-metrics",
            "arrange-today",
            "me_changing-months",
            "me_nine-days",
            "metric-fitness-age",
            "metric-vo2-max",
            "metric-vo2-max-all_vo2max-six-years",
        ),
        exception("#541", Renamed, "^Previous (day|week)", "today", "week"),
        exception("#543", Unheard, "Time of day", "share-screen_run-with-laps"),
        exception("#544", Range, "–", *TODAY, "week", "week_partly-loaded-period_offline", "month"),
        exception("#544", Range, "–", "joined-session_two-wakesurf-sessions"),
        SpokenException("#544", setOf(Range), Regex("–"), METRICS),

        // What the transcripts found, and what has no issue of its own yet.
        exception("$FOUND: title and chart", Twice, "^Heart rate, Heart rate over", *TODAY),
        exception("$FOUND: the steps are at no stop", StrayAction, "^Heart rate", *TODAY),
        exception("$FOUND: the row says its new place too", Renamed, "^On, Sleep", "arrange-today"),
        exception(
            FOUND,
            Unit,
            "(km|mi) a day|under 7 h",
            "week",
            "week_partly-loaded-period_offline",
            "month",
        ),
        exception("$FOUND: lines of the chart", Unit, "(at |^)7 h|6h 54m|20 min", "metric-sleep"),
        exception("$FOUND: the marked point", Unit, "bpm · |± 3 bpm", "metric-heart-rate"),
        exception("$FOUND: as #543", Unheard, "^The shaded band", "metric-heart-rate"),
        exception(
            "$FOUND: legends",
            Sign,
            "±|^Dots = ",
            "metric-heart-rate",
            "metric-sleep",
            "metric-vo2-max",
        ),
        exception(FOUND, Sign, "(minutes|days) / week", "metric-fitness-age"),
        exception(FOUND, Unit, "55 bpm", "metric-fitness-age"),
        SpokenException(
            "$FOUND: as #543",
            setOf(Unheard),
            Regex("tydzień, Średnia z 6 tyg"),
            setOf("metric-fitness-age"),
            language = "pl",
        ),
        exception(
            FOUND,
            Unit,
            "^Auto lap every",
            "activity-detail_run-with-laps",
            "activity-detail-lap-2_walk-with-indoor-laps",
            "activity-map_run-with-laps",
        ),
        SpokenException(
            "$FOUND: intervals",
            setOf(Sign, Unit),
            Regex(" × |^Grey = |^Pool 25 m"),
            setOf("activity-detail_pool-swim", "activity-detail_strength-workout"),
        ),
        SpokenException(
            "$FOUND: the sheet of a number, as #543",
            setOf(Sign, Unit, Unheard),
            Regex("^≈ 1 palm|25 m|^Elev. gain"),
            setOf("activity-detail_run-with-laps"),
        ),
        SpokenException(
            "$FOUND: the texts of the preview image are stops, as written",
            setOf(Abbreviation, Sign, Unheard, Unit),
            Regex("^Avg |^RUN · |^Run, 5.23 km"),
            setOf("share-screen_run-with-laps"),
        ),
        exception(FOUND, Unit, "200 m around", "share-screen_run-with-laps"),

        // By design.
        exception("the stand-in for the real map", Nameless, "^$", "activity-map_run-with-laps"),
        SpokenException(
            "addresses and answers of the API, for developers",
            setOf(Sign, Unit),
            Regex("GET |/|404"),
            setOf("network-log", "network-log-entry"),
        ),
        exception("the licence as its authors wrote it", Sign, "Apache License", "licence-text"),
    )
}
