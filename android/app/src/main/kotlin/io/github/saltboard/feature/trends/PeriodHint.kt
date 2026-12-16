// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.data.network.GarminException

/**
 * The one hint card of a Week or Month page (docs/ux-empty-states.md section 5), shown under the
 * attribution only when the whole period has no data. A partly empty period shows none.
 */
enum class PeriodHint {
    /** The current week or month, nothing synced yet: "Nothing synced this week yet". */
    NothingSyncedYet,

    /** A past week or month without any watch data: "No watch data this week". */
    NoWatchData,

    /**
     * The current period of a new user (no watch data in the 28 days before it, no activity ever):
     * the Welcome card with the surf postcard, as on Today.
     */
    Welcome,

    /** No connection and nothing cached for the period. */
    Offline,

    /** Another error and nothing cached for the period. */
    Failed,

    /** HTTP 429 and nothing cached for the period. */
    RateLimited,

    ;

    /**
     * The period could not be loaded at all (offline, failed or rate limited with nothing to
     * show): the card says so, so the cards whose parts failed are left out under it.
     */
    val isError: Boolean get() = this == Offline || this == Failed || this == RateLimited

    companion object {
        /**
         * The hint of a period page, or null for none. [hasSummary] is false while nothing was
         * built for the period (no cache): then a request in flight ([loading]) shows the skeleton,
         * and an [error] picks the offline / failed / rate-limit card. A built summary that
         * [isEmpty] shows the error card only when one of its parts failed ([failedAny]); otherwise
         * it is a period without data, [isCurrent] telling "nothing synced yet" from "no watch
         * data", and [newUser] turning "nothing synced yet" into the Welcome card. While the
         * summary's parts have not [settled], no hint is decided (it would flash). A login error
         * shows nothing (the app goes to Login).
         */
        fun classify(
            hasSummary: Boolean,
            isEmpty: Boolean,
            isCurrent: Boolean,
            loading: Boolean,
            error: GarminException?,
            failedAny: Boolean,
            newUser: Boolean = false,
            settled: Boolean = true,
        ): PeriodHint? {
            if (error?.requiresLogin == true) return null
            if (!hasSummary) {
                return if (loading || error == null) null else errorHint(error)
            }
            if (!isEmpty || !settled) return null
            if (failedAny) return errorHint(error)
            return when {
                !isCurrent -> NoWatchData
                newUser -> Welcome
                else -> NothingSyncedYet
            }
        }

        /**
         * The hint of the page of [state]: [classify] with its summary, where a part that failed
         * names the reason ([FailedParts.error]) before the load has ended.
         */
        fun of(state: TrendsUiState): PeriodHint? {
            val summary = state.content.data
            return classify(
                hasSummary = summary != null,
                isEmpty = summary?.isEmpty == true,
                isCurrent = state.isCurrent,
                loading = state.content.isLoading || state.content.isRefreshing,
                error = state.content.error ?: summary?.failed?.error,
                failedAny = summary?.failed?.any == true,
                newUser = isNewUser(summary?.baselineHasData, state.anyActivityEver),
                settled = summary?.hintReady ?: true,
            )
        }

        /**
         * True when an empty current period belongs to a new user: the 28 days before it have no
         * watch data ([baselineHasData] false, not unknown) and Garmin lists no activity at all
         * ([anyActivityEver] false, not unknown). Unknown never shows the Welcome card.
         */
        fun isNewUser(baselineHasData: Boolean?, anyActivityEver: Boolean?): Boolean =
            baselineHasData == false && anyActivityEver == false

        private fun errorHint(error: GarminException?): PeriodHint = when (error) {
            is GarminException.Network -> Offline
            is GarminException.RateLimited -> RateLimited
            else -> Failed
        }
    }
}
