// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

/*
 * The data sets about the activity list: every sport, sports that are over, and activities that are
 * hard to show.
 */

/** The sports of the newest days, one a day, newest first; empty keeps the usual turns. */
internal val QaDataSet.shownSports: List<SyntheticActivityKind>
    get() = when (this) {
        QaDataSet.EverySport -> listOf(
            SyntheticActivityKind.Running,
            SyntheticActivityKind.Cycling,
            SyntheticActivityKind.LapSwimming,
            SyntheticActivityKind.Wakesurfing,
            SyntheticActivityKind.Hiking,
            SyntheticActivityKind.Strength,
            SyntheticActivityKind.Skiing,
        )

        QaDataSet.UnusualActivities -> listOf(
            SyntheticActivityKind.Skiing,
            SyntheticActivityKind.Running,
            SyntheticActivityKind.Walking,
        )

        else -> emptyList()
    }

/**
 * The sport of a day [daysAgo] whose turn [usual] has. In [QaDataSet.PastSports] the gym ended five
 * months ago, and the rides more than a year before that; [QaDataSet.OneSport] has one for all.
 */
internal fun QaDataSet.sportOn(daysAgo: Long, usual: SyntheticActivityKind) = when {
    this == QaDataSet.OneSport -> SyntheticActivityKind.Wakesurfing
    this != QaDataSet.PastSports -> usual
    usual in GYM && daysAgo < GYM_ENDED -> SyntheticActivityKind.LapSwimming
    usual == SyntheticActivityKind.Hiking && daysAgo > RIDES_ENDED -> SyntheticActivityKind.Cycling
    else -> usual
}

/**
 * [activity], of a day [daysAgo], with what is unusual about it in this data set. In
 * [QaDataSet.UnusualActivities] the newest three are nameless and bare, seconds, and a day long,
 * the last one with a long name that ends in an emoji.
 */
internal fun QaDataSet.unusual(daysAgo: Long, activity: SyntheticActivity): SyntheticActivity {
    // The data set of which this activity is the newest one.
    val own = if (this ==
        QaDataSet.UnusualActivities
    ) {
        UNUSUAL[daysAgo]
    } else {
        takeIf { daysAgo == 0L }
    }
    return when (own) {
        QaDataSet.BareActivity ->
            activity.copy(name = null, measured = false, fitFixture = NO_FILE)

        QaDataSet.ShortActivity ->
            activity.copy(durationSeconds = 25.0, distanceMeters = 60.0, fitFixture = NO_FILE)

        QaDataSet.LongActivity -> activity.copy(
            name = "Walk around the whole island in one day and one night \uD83C\uDF05",
            durationSeconds = 26 * 3_600.0 + 14 * 60,
            // At the speed of its file.
            distanceMeters = 106_245.0,
        )

        QaDataSet.NoHeartRate -> activity.copy(heartRate = false, fitFixture = NO_FILE)

        else -> activity
    }
}

/**
 * The newest days of [QaDataSet.UnusualActivities], each as in the data set of that activity alone.
 */
private val UNUSUAL =
    mapOf(0L to QaDataSet.BareActivity, 1L to QaDataSet.ShortActivity, 2L to QaDataSet.LongActivity)

/** No fixture has this name: Garmin has no file of the activity. */
private const val NO_FILE = "none"

private val GYM = setOf(SyntheticActivityKind.Strength, SyntheticActivityKind.IndoorRowing)
private const val GYM_ENDED = 150L
private const val RIDES_ENDED = 480L
