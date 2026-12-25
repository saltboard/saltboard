// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.saltboard.core.ui.haptics.opening

/**
 * A tap that leaves the app: [open] starts the browser, Garmin Connect or the email app, with the
 * click of a tap that leads elsewhere (android/docs/design.md §8).
 */
@Composable
fun linkOut(open: (Context) -> Unit): () -> Unit {
    val context = LocalContext.current
    return opening { open(context) }
}

/** Opens [url] in a Custom Tab, falling back to any browser. */
fun openInBrowser(context: Context, url: String) {
    val uri = Uri.parse(url)
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
    } catch (e: ActivityNotFoundException) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

object GarminConnectLinks {
    /** Package of the Garmin Connect app on Google Play. */
    const val APP_PACKAGE = "com.garmin.android.apps.connectmobile"

    const val HOME_URL = "https://connect.garmin.com/"

    /** Web page of one activity; the Garmin Connect app opens the same link when it handles it. */
    fun activityUrl(activityId: Long): String =
        "https://connect.garmin.com/modern/activity/$activityId"
}

/**
 * Opens [url] in the Garmin Connect app when it is installed and handles the link, otherwise in the browser.
 * `startActivity` with an explicit package needs no `<queries>` entry (package visibility only filters lookups).
 */
fun openInGarminConnect(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .setPackage(GarminConnectLinks.APP_PACKAGE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        openInBrowser(context, url)
    } catch (e: SecurityException) {
        openInBrowser(context, url)
    }
}

/**
 * "Open in Garmin Connect" for one activity (docs/product.md: Saltboard is a
 * companion to Connect).
 */
fun openActivityInGarminConnect(context: Context, activityId: Long) =
    openInGarminConnect(context, GarminConnectLinks.activityUrl(activityId))

/**
 * One way of opening Garmin Connect; [openGarminConnectApp] tries them in the order
 * [garminConnectTargets] gives until one starts.
 */
sealed interface GarminConnectTarget {
    /** The installed app's launcher activity (`PackageManager.getLaunchIntentForPackage`). */
    data object LaunchApp : GarminConnectTarget

    /** A Connect web link handed to the app itself (explicit package), as for one activity. */
    data class AppLink(val url: String) : GarminConnectTarget

    /** The app's Play Store page in the store app (`market://`). */
    data class Store(val url: String) : GarminConnectTarget

    /** A web page in a Custom Tab or browser; always opens, so it is the last step. */
    data class Web(val url: String) : GarminConnectTarget
}

/** Play Store page of the Garmin Connect app in the store app. */
private const val GARMIN_CONNECT_MARKET_URL =
    "market://details?id=${GarminConnectLinks.APP_PACKAGE}"

/** The same Play Store page on the web, for phones without the store app. */
private const val GARMIN_CONNECT_STORE_URL =
    "https://play.google.com/store/apps/details?id=${GarminConnectLinks.APP_PACKAGE}"

/** Connect's web app root; the app's link filter covers `/modern/` pages (the activity links). */
private const val GARMIN_CONNECT_MODERN_URL = "https://connect.garmin.com/modern/"

/**
 * The order in which [openGarminConnectApp] tries to open Garmin Connect: the installed app's
 * launcher when [appInstalled] (so an installed app is never sent to Google Play), then a Connect link handed to the app (the way the per-activity button opens
 * it), then, when [preferStore], the Play Store app and its web page, and finally the Connect
 * website. Without [preferStore] (Settings: "the app when installed, otherwise the website") the
 * store is skipped.
 */
fun garminConnectTargets(
    appInstalled: Boolean,
    preferStore: Boolean = true,
): List<GarminConnectTarget> = buildList {
    if (appInstalled) add(GarminConnectTarget.LaunchApp)
    add(GarminConnectTarget.AppLink(GARMIN_CONNECT_MODERN_URL))
    if (preferStore) {
        add(GarminConnectTarget.Store(GARMIN_CONNECT_MARKET_URL))
        add(GarminConnectTarget.Web(GARMIN_CONNECT_STORE_URL))
    } else {
        add(GarminConnectTarget.Web(GarminConnectLinks.HOME_URL))
    }
}

/**
 * Opens the Garmin Connect app so the watch syncs ("Open Garmin Connect" in the hint cards,
 * docs/ux-empty-states.md section 4.1), or, when it is not installed, its Play Store page
 * ([preferStore]) or the Connect website. A link out, never a write. Finding the launcher needs
 * the `<queries><package/></queries>` entry in the manifest (package visibility, Android 11+): an
 * implicit MAIN/LAUNCHER intent to an invisible package fails, while the per-activity web link
 * works because browsable links are always visible.
 */
fun openGarminConnectApp(context: Context, preferStore: Boolean = true) {
    val launch = context.packageManager.getLaunchIntentForPackage(GarminConnectLinks.APP_PACKAGE)
    for (target in garminConnectTargets(launch != null, preferStore)) {
        val started = when (target) {
            GarminConnectTarget.LaunchApp -> launch != null && tryStart(context, launch)

            is GarminConnectTarget.AppLink -> tryStart(
                context,
                Intent(Intent.ACTION_VIEW, Uri.parse(target.url))
                    .setPackage(GarminConnectLinks.APP_PACKAGE),
            )

            is GarminConnectTarget.Store -> tryStart(
                context,
                Intent(Intent.ACTION_VIEW, Uri.parse(target.url)),
            )

            is GarminConnectTarget.Web -> {
                openInBrowser(context, target.url)
                true
            }
        }
        if (started) return
    }
}

/** Starts [intent] in a new task; false when nothing can (or may) handle it. */
private fun tryStart(context: Context, intent: Intent): Boolean {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        return false
    } catch (e: SecurityException) {
        return false
    }
    return true
}

/**
 * Opens the user's email app with [address] filled in (`mailto:`). Does nothing when no email app is
 * installed: a missing app must never crash Settings.
 */
fun openEmail(context: Context, address: String) {
    runCatching {
        context.startActivity(
            Intent(
                Intent.ACTION_SENDTO,
                Uri.parse("mailto:$address"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
