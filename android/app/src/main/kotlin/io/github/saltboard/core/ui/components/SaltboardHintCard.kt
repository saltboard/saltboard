// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.SurfScene
import io.github.saltboard.core.ui.art.SurfSceneVariant
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenSentences
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import java.time.Instant
import kotlinx.coroutines.delay

/**
 * The look of a [SaltboardHintCard]'s leading icon: [Info] (secondaryContainer) for a calm
 * situation, [Neutral] (surfaceContainerHighest) for errors and factual notes.
 */
enum class SaltboardHintTone { Info, Neutral }

/** Height of the Welcome card's surf postcard band (docs/ux-empty-states.md section 4.1). */
private val POSTCARD_BAND_HEIGHT = 84.dp

/** Diameter of the hint card's leading icon circle. */
private val HINT_ICON_CIRCLE = 40.dp

/**
 * Above this font scale the hint card's button takes the full width (docs/ux-empty-states.md
 * section 7).
 */
private const val FULL_WIDTH_BUTTON_FONT_SCALE = 1.5f

/**
 * The one hint card of a screen with missing data (docs/ux-empty-states.md section 4.1): an
 * outlined card with a leading icon in a 40 dp circle, a title, a body, one [action] and an
 * optional [caption] under it. It is never dismissible: it goes away when its state ends.
 *
 * TalkBack reads title, body and caption as one heading node, with a pause after each; the action
 * stays its own node.
 *
 * @param tone [SaltboardHintTone.Info] (secondaryContainer circle) or [SaltboardHintTone.Neutral]
 *   (neutral circle).
 * @param postcard true for the Welcome card: with "Surf art" on, an 84 dp band of the surf postcard
 *   is drawn across the card's top, the text below it.
 * @param action the button row, usually [SaltboardOpenGarminConnectButton] or
 *   [SaltboardHintActionButton].
 */
@Composable
fun SaltboardHintCard(
    title: String,
    body: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tone: SaltboardHintTone = SaltboardHintTone.Info,
    caption: String? = null,
    postcard: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.outlinedCardColors(containerColor = colors.surface),
    ) {
        if (postcard && LocalSurfArt.current) {
            SurfScene(
                SurfSceneVariant.Postcard,
                Modifier.fillMaxWidth().height(POSTCARD_BAND_HEIGHT),
            )
        }
        val spoken = spokenSentences(title, body, caption)
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding + SaltboardSpacing.xxs),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Column(
                Modifier.clearAndSetSemantics {
                    contentDescription = spoken
                    heading()
                },
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
                ) {
                    val (circle, tint) = when (tone) {
                        SaltboardHintTone.Info ->
                            colors.secondaryContainer to
                                colors.onSecondaryContainer

                        SaltboardHintTone.Neutral ->
                            colors.surfaceContainerHighest to
                                colors.onSurfaceVariant
                    }
                    Box(
                        Modifier
                            .size(HINT_ICON_CIRCLE)
                            .clip(SaltboardCorners.Circle)
                            .background(circle),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            if (action != null) action()
            if (caption != null) {
                Text(
                    caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

/** True when the font is so large that hint buttons should fill the width (no truncated labels). */
@Composable
private fun wideButtons(): Boolean = LocalDensity.current.fontScale >= FULL_WIDTH_BUTTON_FONT_SCALE

/**
 * "Open Garmin Connect ↗": an outlined button with a trailing "open in new" icon, a link out of the
 * app (never a primary action). TalkBack adds "opens another app".
 */
@Composable
fun SaltboardOpenGarminConnectButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.hint_open_garmin_connect)
    val spoken = stringResource(R.string.hint_open_garmin_connect_a11y)
    OutlinedButton(
        onClick = onClick,
        shapes = saltboardButtonShapes(),
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (wideButtons()) Modifier.fillMaxWidth() else Modifier),
    ) {
        // On the label, not the button: TalkBack would read both.
        Text(label, Modifier.clearAndSetSemantics { contentDescription = spoken })
        Spacer(Modifier.width(SaltboardSpacing.xs))
        Icon(
            Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * A tonal action of a hint card: Retry (with [icon] refresh) or "Go to today". Disabled while
 * [enabled] is false (Retry during Garmin's rate-limit pause).
 */
@Composable
fun SaltboardHintActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shapes = saltboardButtonShapes(),
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (wideButtons()) Modifier.fillMaxWidth() else Modifier),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(SaltboardSpacing.xs))
        }
        Text(label)
    }
}

/** The refresh icon of a Retry [SaltboardHintActionButton]. */
val SaltboardRetryIcon: ImageVector get() = Icons.Rounded.Refresh

/**
 * "Garmin needs a pause" (docs/ux-empty-states.md section 4.2): names the time of the next try,
 * [untilMillis] (epoch millis, null when Garmin gave none), and keeps Retry disabled until then; it
 * re-enables by itself when the pause ends.
 */
@Composable
fun SaltboardRateLimitedHintCard(
    untilMillis: Long?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clock = LocalAppClock.current
    var now by remember { mutableLongStateOf(clock.nowMillis()) }
    LaunchedEffect(untilMillis) {
        val wait = (untilMillis ?: 0L) - clock.nowMillis()
        if (wait > 0) delay(wait)
        now = clock.nowMillis()
    }
    val waiting = untilMillis != null && now < untilMillis
    val body = if (untilMillis != null && waiting) {
        // "Saltboard tries again later (14:05)" / "(2:05 PM)", in the user's time format.
        val time = Format.timeOfDay(
            Instant.ofEpochMilli(untilMillis).atZone(clock.zone).toLocalTime(),
            is24HourClock(),
        )
        stringResource(R.string.hint_rate_limited_body, time)
    } else {
        stringResource(R.string.hint_rate_limited_body_soon)
    }
    SaltboardHintCard(
        title = stringResource(R.string.hint_rate_limited_title),
        body = body,
        icon = Icons.Outlined.HourglassEmpty,
        tone = SaltboardHintTone.Neutral,
        modifier = modifier,
    ) {
        SaltboardHintActionButton(
            stringResource(R.string.action_retry),
            onRetry,
            icon = SaltboardRetryIcon,
            enabled = !waiting,
        )
    }
}
