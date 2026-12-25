// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.haptics

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * The app's haptic events, each mapped to one platform [HapticFeedbackType] (android/docs/design.md
 * §8). Played through Compose's `LocalHapticFeedback`, which uses the view's haptics: they follow
 * the system's touch-feedback setting and need no `VIBRATE` permission.
 */
enum class SaltboardHaptic(
    /** The platform feedback played for this event. */
    val type: HapticFeedbackType,
) {
    /**
     * A user swipe lands on a new page: a full click, clearly felt on every page; lighter than
     * `LongPress`, which is too heavy for fast swiping.
     */
    PageChange(HapticFeedbackType.VirtualKey),

    /**
     * A user drag pulls past the first or last page, or the end of a scrolling row: a "wall". A
     * double click, a different pattern from [PageChange], so "can't go further" never reads as
     * another page.
     */
    ScrollEdge(HapticFeedbackType.Reject),

    /**
     * A drag along the floating tab bar crosses into another tab: a full click (the platform's
     * click, one step above `SegmentTick`'s tick), once per tab crossed, as [PageChange] marks
     * each new page.
     */
    TabCrossing(HapticFeedbackType.VirtualKey),

    /** The drag along the floating tab bar ends and selects a tab: a light tick. */
    TabRelease(HapticFeedbackType.SegmentTick),

    /**
     * A tap leads to another page, tab, period or app, or back: the same full click as a swipe to
     * another day ([PageChange]).
     */
    Open(HapticFeedbackType.VirtualKey),

    /** A tap or a scrub changes a choice (a chip, a filter, the marked value of a chart). */
    Choice(HapticFeedbackType.SegmentTick),

    /** A switch goes on. */
    SwitchOn(HapticFeedbackType.ToggleOn),

    /** A switch goes off. */
    SwitchOff(HapticFeedbackType.ToggleOff),

    /** Pull to refresh is far enough: letting go refreshes. */
    PullThreshold(HapticFeedbackType.GestureThresholdActivate),

    /** What the person entered is refused (the key at sign-in). */
    Error(HapticFeedbackType.Reject),

    /** A row of "Arrange Today" is lifted and follows the finger, after a long press too. */
    RowLifted(HapticFeedbackType.GestureThresholdActivate),

    /** The lifted row changes places with the next one: a full click, as a drag across the tabs. */
    RowPassed(HapticFeedbackType.VirtualKey),

    /** The lifted row is let go: a light tick. */
    RowDropped(HapticFeedbackType.SegmentTick),
}

/** Plays [haptic]. */
fun HapticFeedback.perform(haptic: SaltboardHaptic) = performHapticFeedback(haptic.type)
