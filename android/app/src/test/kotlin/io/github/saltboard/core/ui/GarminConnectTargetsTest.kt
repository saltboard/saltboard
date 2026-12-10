// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.core.ui.GarminConnectTarget.AppLink
import io.github.saltboard.core.ui.GarminConnectTarget.LaunchApp
import io.github.saltboard.core.ui.GarminConnectTarget.Store
import io.github.saltboard.core.ui.GarminConnectTarget.Web
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Open Garmin Connect": an installed app opens, never Google Play.
 */
class GarminConnectTargetsTest {
    @Test
    fun anInstalledAppIsLaunchedFirst() {
        val targets = garminConnectTargets(appInstalled = true)
        assertEquals(LaunchApp, targets.first())
        assertTrue(targets[1] is AppLink)
    }

    @Test
    fun withoutTheAppThePlayStoreComesBeforeTheWeb() {
        val targets = garminConnectTargets(appInstalled = false)
        assertTrue(LaunchApp !in targets)
        assertTrue(targets.first() is AppLink)
        val store = targets.indexOfFirst { it is Store }
        assertTrue(store > 0)
        assertEquals(Store("market://details?id=$PACKAGE"), targets[store])
        assertEquals(Web("https://play.google.com/store/apps/details?id=$PACKAGE"), targets.last())
    }

    @Test
    fun settingsFallsBackToTheWebsiteNotTheStore() {
        val targets = garminConnectTargets(appInstalled = false, preferStore = false)
        assertTrue(targets.none { it is Store })
        assertEquals(Web(GarminConnectLinks.HOME_URL), targets.last())
    }

    @Test
    fun theWebIsAlwaysTheLastStepAndTheOnlyOne() {
        listOf(true, false).forEach { installed ->
            listOf(true, false).forEach { store ->
                val targets = garminConnectTargets(installed, store)
                assertTrue(targets.last() is Web)
                assertEquals(1, targets.count { it is Web })
            }
        }
    }

    @Test
    fun theAppLinkGoesToConnect() {
        val link = garminConnectTargets(appInstalled = true).filterIsInstance<AppLink>().single()
        assertTrue(link.url.startsWith("https://connect.garmin.com/"))
    }

    private companion object {
        const val PACKAGE = "com.garmin.android.apps.connectmobile"
    }
}
