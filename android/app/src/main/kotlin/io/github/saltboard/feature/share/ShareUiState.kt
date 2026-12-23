// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.content.Intent
import io.github.saltboard.data.model.ActivityListItem

/**
 * State of the Share screen: the activity's [content] (null while loading), the [options] and which secondary
 * metrics the user swapped in ([metricOrder], indexes into [ShareContent.metrics]).
 */
data class ShareUiState(
    val content: ShareContent? = null,
    val options: ShareOptions = ShareOptions(),
    val metricOrder: List<Int> = listOf(0, 1, 2),
    val failed: Boolean = false,
    /** Where the last "Save image" or "Share…" stands; the screen reports the result once. */
    val export: ShareExport = ShareExport.Idle,
    /** "Surf mode" (docs/ux-art.md §4): the tropical scene wherever the activity was. */
    val surfMode: Boolean = false,
    /** "Show Saltboard" on the image. */
    val showBrand: Boolean = true,
    /** The sessions of the image and those that could join it. */
    val sessions: ShareSessions = ShareSessions(),
)

/** The joined sessions of the image, and what the screen offers about them (3.5). */
data class ShareSessions(
    /** How many sessions "Join" makes one image of; 0 without an offer. */
    val offer: Int = 0,
    /** The other sessions of the sport that day, for "Add session". */
    val addable: List<ActivityListItem> = emptyList(),
    /** More than one session is on the image. */
    val joined: Boolean = false,
    /** A part is still loading or missing: the image cannot be saved or shared yet. */
    val waiting: Boolean = false,
    /** The number (from 1) of the first part that could not be loaded. */
    val missingPart: Int? = null,
    /** The last change, which "Undo" takes back. */
    val changed: SessionsChange? = null,
)

/** What the user last did with the sessions of the image. */
enum class SessionsChange { Joined, Separated }

/** Where the rendered image goes: a copy in Pictures, or the Android share sheet. */
sealed interface ShareTarget {
    data object Pictures : ShareTarget

    /** The share sheet titled [chooserTitle], with the text [summary] apps may use as alt text. */
    data class Sheet(val summary: String, val chooserTitle: String) : ShareTarget
}

/** The state of an export ([ShareViewModel.export]). */
sealed interface ShareExport {
    /** Nothing running or left to report. */
    data object Idle : ShareExport

    /** Writing the image; another tap is ignored meanwhile. */
    data object Running : ShareExport

    /** Saved to Pictures: the screen says so. */
    data object Saved : ShareExport

    /** The share file is written: the screen starts [chooser]. */
    data class Ready(val chooser: Intent) : ShareExport

    /** The image could not be written: the screen says so. */
    data object Failed : ShareExport
}
