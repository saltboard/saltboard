// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.saltboard.BuildConfig
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.openEmail
import io.github.saltboard.core.ui.openInBrowser
import java.time.Instant

private const val RELEASES_URL = "https://github.com/saltboard/saltboard/releases"

/** Rows of the About group. */
private const val ABOUT_ROWS = 7

/**
 * Settings → About: the version and build, the author, contributors, contact, email, releases
 * and Clear cache. Tapping the version calls [onVersionTap]: 7 taps turn on the hidden developer
 * options (#224), as on Android.
 */
@Composable
internal fun AboutGroup(onVersionTap: () -> Unit, onClearCache: () -> Unit) {
    val context = LocalContext.current
    val openIcon: @Composable () -> Unit = {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
    }
    SegmentedGroup {
        // CI build time (UTC in BuildConfig), shown in the phone's time zone.
        val builtAt = Instant.ofEpochMilli(BuildConfig.BUILD_TIME_MILLIS)
        val zone = LocalAppClock.current.zone
        val built = Format.buildTime(builtAt, zone, is24HourClock())
        SegmentedListItem(
            onClick = onVersionTap,
            shapes = ListItemDefaults.segmentedShapes(0, ABOUT_ROWS),
            supportingContent = {
                Text(stringResource(R.string.settings_build, built, BuildConfig.GIT_SHA))
            },
        ) {
            Text(
                stringResource(
                    R.string.settings_version,
                    BuildConfig.VERSION_NAME,
                    BuildConfig.VERSION_CODE,
                ),
            )
        }
        SegmentedListItem(
            shapes = ListItemDefaults.segmentedShapes(1, ABOUT_ROWS),
        ) { Text(stringResource(R.string.settings_made_by, AboutLinks.AUTHOR_NAME)) }
        SegmentedListItem(
            onClick = { openInBrowser(context, AboutLinks.CONTRIBUTORS_URL) },
            shapes = ListItemDefaults.segmentedShapes(2, ABOUT_ROWS),
            trailingContent = openIcon,
        ) { Text(stringResource(R.string.settings_contributors)) }
        SegmentedListItem(
            onClick = { openInBrowser(context, AboutLinks.CONTACT_URL) },
            shapes = ListItemDefaults.segmentedShapes(3, ABOUT_ROWS),
            trailingContent = openIcon,
        ) { Text(stringResource(R.string.settings_contact)) }
        SegmentedListItem(
            onClick = { openEmail(context, AboutLinks.CONTACT_EMAIL) },
            shapes = ListItemDefaults.segmentedShapes(4, ABOUT_ROWS),
            trailingContent = openIcon,
        ) { Text(stringResource(R.string.settings_email)) }
        SegmentedListItem(
            onClick = { openInBrowser(context, RELEASES_URL) },
            shapes = ListItemDefaults.segmentedShapes(5, ABOUT_ROWS),
            trailingContent = openIcon,
        ) { Text(stringResource(R.string.settings_releases)) }
        SegmentedListItem(
            onClick = onClearCache,
            shapes = ListItemDefaults.segmentedShapes(6, ABOUT_ROWS),
        ) { Text(stringResource(R.string.settings_clear_cache)) }
    }
}

/**
 * Settings → Developer options (#224): the section title and the row that opens their screen,
 * only when [shown] (the options are on).
 */
@Composable
internal fun DeveloperOptionsSection(shown: Boolean, onOpen: () -> Unit) {
    if (!shown) return
    SectionTitle(stringResource(R.string.dev_options_title))
    SegmentedGroup {
        SegmentedListItem(
            onClick = onOpen,
            shapes = ListItemDefaults.segmentedShapes(0, 1),
            supportingContent = { Text(stringResource(R.string.dev_options_hint)) },
            trailingContent = {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            },
        ) { Text(stringResource(R.string.dev_options_title)) }
    }
}
