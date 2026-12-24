// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import android.os.Bundle
import io.github.saltboard.BuildConfig

/**
 * Marks the activity's saved state with the build that saved it. A back stack names its screens, and
 * the navigation library stops the app when one of them does not exist: a state saved by another
 * build may hold such a screen. Android normally drops the state when it installs an update; where
 * one survives, the app takes it as a cold start ([LaunchPolicy]).
 */
internal object SavedByBuild {
    private const val KEY = "io.github.saltboard.saved_by_build"

    fun mark(state: Bundle, build: Int = BuildConfig.VERSION_CODE) = state.putInt(KEY, build)

    /** [state] when this [build] saved it, else null. */
    fun ownOrNull(state: Bundle?, build: Int = BuildConfig.VERSION_CODE): Bundle? =
        state?.takeIf { it.containsKey(KEY) && it.getInt(KEY) == build }
}
