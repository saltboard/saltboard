// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.localTime
import io.github.saltboard.core.ui.LocalAppClock
import java.time.Instant
import java.time.LocalTime
import kotlinx.coroutines.delay

/**
 * The scenes of the day on the beach of the steps card ([StepsBeach], docs/ux-art.md section 2.1),
 * each [from] a fixed local time until the next one. Only the phone's clock decides: the real
 * sunrise and sunset would need the location, which the app never asks for.
 *
 * It is the light of the moment of looking, on today and on every earlier day alike, and says
 * nothing about the day shown: two days side by side during a swipe have one sky.
 */
internal enum class BeachScene(val from: LocalTime) {
    /** The sun comes out of the sea in a pink and yellow sky. */
    Dawn(LocalTime.of(5, 0)),

    /** The sun stands high in a clear blue sky. */
    Day(LocalTime.of(8, 0)),

    /** The sun is halfway down and the light is warm. */
    Golden(LocalTime.of(16, 0)),

    /** The sun touches the water in an orange and violet sky. */
    Dusk(LocalTime.of(17, 30)),

    /** The moon and the stars, past midnight until dawn. */
    Night(LocalTime.of(19, 0)),
    ;

    companion object {
        /** The scene at [time] of a day. */
        fun at(time: LocalTime): BeachScene = entries.lastOrNull { time >= it.from } ?: Night
    }
}

/**
 * Milliseconds until the clock's next scene begins in its time zone; at least a second, so that a
 * clock which is set back at that moment is not asked again and again.
 */
internal fun AppClock.millisToNextBeachScene(): Long {
    val now = Instant.ofEpochMilli(nowMillis()).atZone(zone)
    val next = BeachScene.entries.firstOrNull { it.from > now.toLocalTime() }
    val day = if (next == null) now.toLocalDate().plusDays(1) else now.toLocalDate()
    val begins = day.atTime((next ?: BeachScene.entries.first()).from).atZone(zone)
    return (begins.toInstant().toEpochMilli() - nowMillis()).coerceAtLeast(MIN_WAIT_MILLIS)
}

/**
 * The scene of the present time. It is read again whenever the screen resumes, when the phone's
 * time or time zone is set, and, while the screen is shown, when the next scene begins: one wait
 * until then, which ends with the screen, no polling and no alarm. A screen with several pages
 * reads it once, above them.
 */
@Composable
internal fun rememberBeachScene(): BeachScene {
    val clock = LocalAppClock.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var scene by remember(clock) { mutableStateOf(BeachScene.at(clock.localTime())) }
    LaunchedEffect(clock, lifecycleOwner, rememberClockChanges()) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                scene = BeachScene.at(clock.localTime())
                delay(clock.millisToNextBeachScene())
            }
        }
    }
    return scene
}

/**
 * How often the phone's time or time zone was set while composed. The phone can do both by itself,
 * without pausing the app, so the lifecycle says nothing about it.
 */
@Composable
private fun rememberClockChanges(): Int {
    val context = LocalContext.current
    var changes by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                changes++
            }
        }
        val filter = IntentFilter(Intent.ACTION_TIMEZONE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
        }
        // Only the system can send these broadcasts, so the receiver needs no export flag.
        context.registerReceiver(receiver, filter)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return changes
}

private const val MIN_WAIT_MILLIS = 1_000L
