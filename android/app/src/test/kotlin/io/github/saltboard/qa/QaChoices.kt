// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange

/**
 * The screens the "QA screenshots" workflow can render (android/docs/qa-screenshots.md). Its
 * `screen` input lists every [key]; `QaWorkflowTest` keeps the two in step. [lap] is the entry
 * of the activity detail's scope bar the render steps to ([QaLapSelector]), [range] the range a
 * metric detail opens on (null: its default), [yesterday] that it opens on a day that is over
 * instead of today and [composition] what the switch of the Weight detail shows (null: the weight;
 * [QaCompositionChoice]), [calories] what the calories open with (null: all of them).
 * `share-image` is no screen of the app but the image it shares, drawn alone at its real size
 * ([QaShare]). `settings-replace-key`, `settings-clear`,
 * `settings-reset` and `settings-log-out` are the settings with that question open over them
 * ([QaSettingsQuestion]), `activity-map` the full-screen map of the activity detail, turned
 * ([QaFullScreenMap]).
 */
data class QaScreen(
    val kind: Kind,
    val metric: DetailMetric? = null,
    val lap: Int? = null,
    val range: DetailRange? = null,
    val yesterday: Boolean = false,
    val composition: CompositionMetric? = null,
    val calories: CaloriesView? = null,
) {
    enum class Kind(val key: String) {
        Today("today"),
        Week("week"),
        Month("month"),
        Day("day"),
        Activities("activities"),
        ActivitiesFiltered("activities-filtered"),
        Me("me"),
        AllMetrics("all-metrics"),
        ActivityDetail("activity-detail"),
        ActivityDetailLap("activity-detail-lap"),
        ActivityMap("activity-map"),
        JoinedSession("joined-session"),
        Metric("metric"),
        ShareScreen("share-screen"),
        ShareImage("share-image"),
        ArrangeToday("arrange-today"),
        Settings("settings"),
        SettingsReplaceKey("settings-replace-key"),
        SettingsClear("settings-clear"),
        SettingsReset("settings-reset"),
        SettingsLogOut("settings-log-out"),
        Language("language"),
        Licences("licences"),
        LicenceText("licence-text"),
        Login("login"),
        DeveloperOptions("developer-options"),
        NetworkLog("network-log"),
        NetworkLogEntry("network-log-entry"),
    }

    /**
     * The workflow's name for the screen: the kind, `metric-<metric>` for a metric detail (with
     * `-<range>` when it opens on another range than its default, `-yesterday` when it opens on
     * that day, `-<value>` when the Weight detail shows another value, `-active` when the calories
     * are the active ones) or `activity-detail-lap-<n>`
     * for the activity detail with its lap n selected.
     */
    val key: String
        get() = metric?.let {
            listOfNotNull(
                "metric",
                kebab(it.name),
                range?.let { r -> kebab(r.name) },
                "yesterday".takeIf { yesterday },
                composition?.let { c -> kebab(c.name) },
                calories?.let { c -> kebab(c.name) },
            ).joinToString("-")
        } ?: lap?.let { "${kind.key}-$it" }
            ?: kind.key

    companion object {
        /** The highest lap a render can select: lap 4 of `walk-with-indoor-laps` is its last. */
        const val MAX_LAP = 4

        /**
         * Every screen: each kind once, the metric detail once per [DetailMetric] and once more
         * for VO2max over all years, for Body Battery of yesterday and for the weight on 7D and
         * with body fat, for the calories and the intensity minutes on the other ranges, and for
         * the active calories on every range; the activity detail with a lap selected once per lap
         * up to [MAX_LAP].
         */
        val ALL: List<QaScreen> = Kind.entries.flatMap { kind ->
            when (kind) {
                Kind.Metric -> DetailMetric.entries.map { QaScreen(kind, it) } +
                    QaScreen(kind, DetailMetric.Vo2Max, range = DetailRange.All) +
                    QaScreen(kind, DetailMetric.BodyBattery, yesterday = true) +
                    QaScreen(kind, DetailMetric.Weight, range = DetailRange.D7) +
                    QaScreen(kind, DetailMetric.Weight, composition = CompositionMetric.BodyFat) +
                    twoParts()

                Kind.ActivityDetailLap -> (1..MAX_LAP).map { QaScreen(kind, lap = it) }

                else -> listOf(QaScreen(kind))
            }
        }

        /** The metrics in two parts: bars of every width, and the calories in both views. */
        private fun twoParts(): List<QaScreen> {
            val ranges = listOf(DetailRange.D7, DetailRange.D90, DetailRange.Y1)
            val active = CaloriesView.Active
            return ranges.map { QaScreen(Kind.Metric, DetailMetric.Intensity, range = it) } +
                ranges.map { QaScreen(Kind.Metric, DetailMetric.Calories, range = it) } +
                (listOf(null) + ranges).map {
                    QaScreen(Kind.Metric, DetailMetric.Calories, range = it, calories = active)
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

    /** An account of nine full days: no usual, HRV status, VO2max or fitness age yet. */
    NineDays("nine-days"),

    /** An account of 20 nights: a usual and VO2max estimates, no HRV status or fitness age yet. */
    ThreeWeeks("three-weeks"),

    /** Five months of typical data: the last weeks have a time before, the months are too few. */
    FiveMonths("five-months"),

    /** One year of typical data. */
    OneYear("one-year"),

    /** Fourteen months of typical data: 13 own months. */
    FourteenMonths("fourteen-months"),

    /**
     * Three years in which the last weeks differ ([SyntheticChanges]): every group of "Over the
     * last months", both references, 36 own months.
     */
    ChangingMonths("changing-months"),

    /** Typical data seen on the Monday of the current week: no completed day of the week yet. */
    FirstDayOfWeek("first-day-of-week"),

    /** Typical data seen on the last day of the latest month whose calendar has six rows. */
    SixRowMonth("six-row-month"),

    /** Typical data with two days of every week without the watch. */
    DaysWithoutWatch("days-without-watch"),

    /**
     * Typical data in which every week has a day without the parts of its calories and intensity
     * minutes, days with one part only, and a day without a total ([QaParts]).
     */
    UnknownParts("unknown-parts"),

    /** Typical data of a person without a step goal. */
    NoStepGoal("no-step-goal"),

    /** Typical data with Garmin's automatic step goal: another one every day. */
    ChangingStepGoals("changing-step-goals"),

    /** Typical data of a watch without a barometer: no floors. */
    NoFloors("no-floors"),

    /** Typical data of a watch that does not measure the HRV. */
    NoHrv("no-hrv"),

    /** Typical data of a watch that does not measure the blood oxygen. */
    NoSpo2("no-spo2"),

    /** Typical data of a watch that does not estimate VO2max. */
    NoVo2Max("no-vo2max"),

    /**
     * Typical data, but the sleep and HRV requests are not cached and never answer: their cards
     * keep loading; offline they fail, so their cards show their own failure.
     */
    PartlyLoadedPeriod("partly-loaded-period"),

    /** Typical data with the last VO2max estimate 75 days back. */
    Vo2MaxOlderThan60Days("vo2max-older-than-60-days"),

    /**
     * Typical data with VO2max estimates in six calendar years, rising, and four cycling estimates
     * two and a half years back only.
     */
    Vo2MaxSixYears("vo2max-six-years"),

    /**
     * Typical data with VO2max estimates in four calendar years: three weeks at the end of the
     * first, two parts of the second with a long break between them, and all of the other two.
     */
    Vo2MaxUnevenYears("vo2max-uneven-years"),

    /** Typical data with the resting heart rate 8 bpm above usual for the last three days. */
    RestingHrInsight("resting-hr-insight"),

    /** Typical data with one weigh-in only, about two and a half years back. */
    WeighInYearsBack("weigh-in-years-back"),

    /**
     * Typical data with exactly three weigh-ins, all in the last eleven days: one 14-day average,
     * on 7D and on every longer range, and so no average line.
     */
    ThreeWeighIns("three-weigh-ins"),

    /** Typical data; the newest activity is a run whose FIT file has laps. */
    RunWithLaps("run-with-laps"),

    /** Typical data; the newest activity is a wakesurf session. */
    WakesurfSession("wakesurf-session"),

    /**
     * Typical data; the newest day has two wakesurf sessions with a short break (friends taking
     * turns), which the app offers to join. Offline the older one's FIT file is not on the
     * phone.
     */
    TwoWakesurfSessions("two-wakesurf-sessions"),

    /** Like [TwoWakesurfSessions], with three sessions in a row. */
    ThreeWakesurfSessions("three-wakesurf-sessions"),

    /**
     * Typical data; the newest activity is an indoor rowing session with a distance, its split per
     * 500 m and a FIT file with 500 m laps.
     */
    RowingWithLaps("rowing-with-laps"),

    /**
     * Typical data; the newest activity is a walk that went indoors, without details, so its track
     * comes from the FIT file: lap 2 has no GPS point and lap 3 only three drifting fixes (#274).
     */
    WalkWithIndoorLaps("walk-with-indoor-laps"),

    /**
     * Typical data; the newest activity is a 1,500 yd swim in a 25 yd pool, whose FIT file records
     * the pool in yards (#277).
     */
    YardPoolSwim("yard-pool-swim"),

    /** Typical data; the last seven days have an activity of each of the app's sports. */
    EverySport("every-sport"),

    /** Typical data of somebody who only wakesurfs: a list in one colour. */
    OneSport("one-sport"),

    /**
     * Typical data, but the last time in the gym was five months ago and the last ride 16 months
     * ago: both wait under "More sports" and stand under "Not recently" on Me.
     */
    PastSports("past-sports"),

    /**
     * Typical data; the newest activity has no name and no number, the one before took 25 seconds,
     * and the one before that 26 hours, with a long name that ends in an emoji.
     */
    UnusualActivities("unusual-activities"),

    /** Typical data; the newest activity is a swim in a 25 m pool with intervals. */
    PoolSwim("pool-swim"),

    /** Typical data; the newest activity is a swim in open water with laps and a track. */
    OpenWaterSwim("open-water-swim"),

    /** Typical data; the newest activity is a ride with laps. */
    RoadRide("road-ride"),

    /** Typical data; the newest activity is a hike without laps, so the app counts splits. */
    HikeWithSplits("hike-with-splits"),

    /** Typical data; the newest activity is a strength workout: no distance, no track. */
    StrengthWorkout("strength-workout"),

    /** Typical data; the newest activity is a sport the app has no group for. */
    SkiingDay("skiing-day"),

    /** Typical data; the newest activity took 25 seconds. */
    ShortActivity("short-activity"),

    /** Typical data; the newest activity is a walk of 26 hours, its long name ends in an emoji. */
    LongActivity("long-activity"),

    /**
     * Typical data; the newest activity is a ride without a heart rate, and Garmin has no file of
     * it.
     */
    NoHeartRate("no-heart-rate"),

    /** Typical data; the newest activity has no name and no number. */
    BareActivity("bare-activity"),

    /**
     * Typical data; the newest activity is a wakesurf session whose FIT file is not on the phone:
     * it is still loading, and with [QaState.Offline] it fails.
     */
    FileNotSaved("file-not-saved"),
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

    /**
     * Ten minutes past midnight without a connection: the phone has what it read at 22:40 the
     * evening before ([QaClock.inState]), and nothing under the new date. Only on Me and the list
     * of all metrics, which show the last day that is there ([AFTER_MIDNIGHT_SCREENS]).
     */
    AfterMidnight("after-midnight"),

    /** Cached data from two days ago and nothing in flight: its age names the day. */
    Old("old"),

    /**
     * Cached data from three hours ago; the render then refreshes it, as a pull does, and the
     * refresh fails with a server error (HTTP 500).
     */
    RefreshFailed("refresh-failed"),

    /** As [RefreshFailed], but Garmin answers the refresh with HTTP 429. */
    RefreshRateLimited("refresh-429"),
    ;

    /** The render refreshes the screen once it has loaded. */
    val refreshes: Boolean get() = this == RefreshFailed || this == RefreshRateLimited

    companion object {
        /** The screens [AfterMidnight] is about. */
        val AFTER_MIDNIGHT_SCREENS = setOf(QaScreen.Kind.Me, QaScreen.Kind.AllMetrics)

        fun parse(key: String): QaState = entries.firstOrNull { it.key == key.trim() }
            ?: throw QaInputException(
                "Unknown state '$key'. States: ${entries.joinToString { it.key }}",
            )
    }
}

/** A workflow input the job cannot use; its message says what is wrong and what is allowed. */
class QaInputException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)
