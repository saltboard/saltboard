// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.haptics

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback

/*
 * The feedback of a tap (android/docs/design.md §8): what the tap does decides, never which control
 * it is. A tap that leads elsewhere clicks, one that changes a choice ticks, a switch has its own
 * pair, and everything else is silent. A TalkBack double tap runs the same `onClick`, so it feels
 * the same.
 *
 * Opening a page clicks in `navigation/` and a link out in `linkOut`, so a card, a row or a button
 * that only passes its tap on adds nothing.
 */

/** [action] for a tap that leads elsewhere, with its click: back, close, another period. */
@Composable
fun opening(action: () -> Unit): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return {
        haptics.perform(SaltboardHaptic.Open)
        action()
    }
}

/**
 * A tap that leaves the app: [open] starts the browser, Garmin Connect or the email app, with the
 * click of a tap that leads elsewhere (android/docs/design.md §8).
 */
@Composable
fun linkOut(open: (Context) -> Unit): () -> Unit {
    val context = LocalContext.current
    return opening { open(context) }
}

/** [action] for a tap on a choice, with its tick when the tap [changes] what is chosen. */
@Composable
fun choosing(changes: Boolean = true, action: () -> Unit): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return {
        if (changes) haptics.perform(SaltboardHaptic.Choice)
        action()
    }
}

/** [onChange] of a switch, with the feedback for on or off. */
@Composable
fun switching(onChange: (Boolean) -> Unit): (Boolean) -> Unit {
    val haptics = LocalHapticFeedback.current
    return { on ->
        haptics.perform(if (on) SaltboardHaptic.SwitchOn else SaltboardHaptic.SwitchOff)
        onChange(on)
    }
}

/**
 * Runs what a tap does to the [period] a screen shows, and clicks when it is another one
 * afterwards: a picker closed on the shown day is silent.
 */
@Composable
fun periodTap(period: () -> Any): (change: () -> Unit) -> Unit {
    val haptics = LocalHapticFeedback.current
    return { change ->
        val before = period()
        change()
        if (period() != before) haptics.perform(SaltboardHaptic.Open)
    }
}
