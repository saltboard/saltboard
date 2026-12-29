// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.BuildConfig
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.components.LinkRow
import io.github.saltboard.core.ui.components.PageRow
import io.github.saltboard.core.ui.components.SegmentedGroup
import io.github.saltboard.core.ui.haptics.linkOut
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.openEmail
import io.github.saltboard.core.ui.openInBrowser
import java.time.Instant

private const val RELEASES_URL = "https://github.com/saltboard/saltboard/releases"

/**
 * Settings → About: the version and build, the author, contributors, contact, email, releases
 * and what the app has stored: "Clear saved data" and "Reset to defaults" ([onReset] asks first).
 * Tapping the version calls [onVersionTap]: 7 taps turn on the hidden developer options (#224), as
 * on Android.
 */
@Composable
internal fun AboutGroup(onVersionTap: () -> Unit, onClearCache: () -> Unit, onReset: () -> Unit) {
    SegmentedGroup {
        row { shapes -> VersionRow(shapes, onVersionTap) }
        row { shapes ->
            SegmentedListItem(shapes = shapes) {
                Text(stringResource(R.string.settings_made_by, AboutLinks.AUTHOR_NAME))
            }
        }
        row { shapes ->
            val open = linkOut { openInBrowser(it, AboutLinks.CONTRIBUTORS_URL) }
            LinkRow(R.string.settings_contributors, shapes, open)
        }
        row { shapes ->
            val open = linkOut { openInBrowser(it, AboutLinks.CONTACT_URL) }
            LinkRow(R.string.settings_contact, shapes, open)
        }
        row { shapes ->
            val open = linkOut { openEmail(it, AboutLinks.CONTACT_EMAIL_URL) }
            LinkRow(R.string.settings_email, shapes, open)
        }
        row { shapes ->
            val open = linkOut { openInBrowser(it, RELEASES_URL) }
            LinkRow(R.string.settings_releases, shapes, open)
        }
        row { shapes ->
            StoredDataRow(
                R.string.settings_clear_cache,
                R.string.settings_clear_cache_hint,
                shapes,
                onClick = onClearCache,
            )
        }
        row { shapes -> ResetRow(shapes, onReset) }
    }
}

/** The version, and when and from which commit it was built, in the phone's time zone. */
@Composable
private fun VersionRow(shapes: ListItemShapes, onClick: () -> Unit) {
    val builtAt = Instant.ofEpochMilli(BuildConfig.BUILD_TIME_MILLIS)
    val built = Format.buildTime(builtAt, LocalAppClock.current.zone, is24HourClock())
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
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
        row { shapes ->
            PageRow(R.string.dev_options_title, R.string.dev_options_hint, shapes, onOpen)
        }
    }
}
