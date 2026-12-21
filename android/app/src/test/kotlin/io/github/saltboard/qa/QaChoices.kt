// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.metric.DetailMetric

/**
 * The screens the "QA screenshots" workflow can render (android/docs/qa-screenshots.md). Its
 * `screen` input lists every [key]; `QaWorkflowTest` keeps the two in step.
 */
data class QaScreen(val kind: Kind, val metric: DetailMetric? = null) {
    enum class Kind(val key: String) {
        Today("today"),
        Week("week"),
        Month("month"),
        Day("day"),
        Activities("activities"),
        ActivitiesFiltered("activities-filtered"),
        ActivityDetail("activity-detail"),
        Metric("metric"),
        Settings("settings"),
        Language("language"),
        Licences("licences"),
        LicenceText("licence-text"),
        Login("login"),
        DeveloperOptions("developer-options"),
        NetworkLog("network-log"),
        NetworkLogEntry("network-log-entry"),
    }

    /** The workflow's name for the screen: the kind, or `metric-<metric>` for a metric detail. */
    val key: String get() = metric?.let { "metric-${kebab(it.name)}" } ?: kind.key

    companion object {
        /** Every screen: each kind once, the metric detail once per [DetailMetric]. */
        val ALL: List<QaScreen> = Kind.entries.flatMap { kind ->
            if (kind == Kind.Metric) {
                DetailMetric.entries.map { QaScreen(kind, it) }
            } else {
                listOf(QaScreen(kind))
            }
        }

        fun parse(key: String): QaScreen = ALL.firstOrNull { it.key == key.trim() }
            ?: throw QaInputException(
                "Unknown screen '$key'. Screens: ${ALL.joinToString { it.key }}",
            )

        /** `HeartRate` → `heart-rate`, `Vo2Max` → `vo2-max`. */
        internal fun kebab(name: String): String =
            name.replace(Regex("(?<=[a-z0-9])(?=[A-Z])"), "-").lowercase()
    }
}

/** Synthetic data sets ([SyntheticAccount]); never a real person's data. */
enum class QaDataSet(val key: String) {
    /** Three years of everyday data with activities every other day. */
    TypicalDay("typical-day"),

    /** A signed-in account without any data. */
    EmptyAccount("empty-account"),

    /**
     * Typical data, but the sleep and HRV requests are not cached and never answer: their cards
     * keep loading; offline they fail, so their cards show their own failure.
     */
    PartlyLoadedPeriod("partly-loaded-period"),

    /** Typical data with the last VO2max estimate 75 days back. */
    Vo2MaxOlderThan60Days("vo2max-older-than-60-days"),

    /** Typical data with the resting heart rate 8 bpm above usual for the last three days. */
    RestingHrInsight("resting-hr-insight"),

    /** Typical data with one weigh-in only, about two and a half years back. */
    WeighInYearsBack("weigh-in-years-back"),

    /** Typical data; the newest activity is a run whose FIT file has laps. */
    RunWithLaps("run-with-laps"),

    /** Typical data; the newest activity is a wakesurf session. */
    WakesurfSession("wakesurf-session"),

    /**
     * Typical data; the newest activity is an indoor rowing session with a distance, its split per
     * 500 m and a FIT file with 500 m laps.
     */
    RowingWithLaps("rowing-with-laps"),
    ;

    companion object {
        fun parse(key: String): QaDataSet = entries.firstOrNull { it.key == key.trim() }
            ?: throw QaInputException(
                "Unknown data set '$key'. Data sets: ${entries.joinToString { it.key }}",
            )
    }
}

/** How Garmin answers while the screen is shown ([SyntheticGarminRepository]). */
enum class QaState(val key: String) {
    /** Everything is cached and fresh. */
    Loaded("loaded"),

    /** Nothing is cached and no request answers: skeletons. */
    Loading("loading"),

    /** Nothing is cached and every request fails with a server error (HTTP 500). */
    Failed("failed"),

    /** No connection: the cached data from three hours ago is shown, marked offline. */
    Offline("offline"),

    /** Nothing is cached and Garmin answers HTTP 429 (ten minutes' cool-down). */
    RateLimited("429"),

    /**
     * The app opened again after a night: the cached data from ten hours ago is shown at once
     * and the background refresh behind it stays in flight.
     */
    ColdStart("cold-start"),
    ;

    companion object {
        fun parse(key: String): QaState = entries.firstOrNull { it.key == key.trim() }
            ?: throw QaInputException(
                "Unknown state '$key'. States: ${entries.joinToString { it.key }}",
            )
    }
}

/** A workflow input the job cannot use; its message says what is wrong and what is allowed. */
class QaInputException(message: String) : IllegalArgumentException(message)
