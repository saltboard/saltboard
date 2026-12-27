// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.update

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.components.SaltboardHintActionButton
import io.github.saltboard.core.ui.components.SaltboardStateIcon
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.haptics.linkOut
import io.github.saltboard.core.ui.openInBrowser
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.update.UpdateChecker
import io.github.saltboard.data.update.UpdateNotice

/** Widest the "Update required" content gets on a tablet or in landscape. */
private val REQUIRED_MAX_WIDTH = 560.dp

/** Diameter of the banner's leading icon circle (as the hint cards). */
private val BANNER_ICON_CIRCLE = 40.dp

/**
 * Wraps the whole app (ADR 0011): runs the due update checks whenever the app comes to the
 * foreground, and shows [UpdateRequiredScreen] instead of [content] while the installed version is
 * below the `minimum` of `app-versions.json`. Until the stored state is read (a few ms) nothing is
 * drawn, so the app never flashes before the blocking screen.
 */
@Composable
fun UpdateGate(updates: UpdateChecker, content: @Composable () -> Unit) {
    LifecycleStartEffect(updates) {
        updates.onForeground()
        onStopOrDispose { }
    }
    val state by updates.state.collectAsStateWithLifecycle()
    when (val gate = updateGateContent(state)) {
        UpdateGateContent.Waiting -> Box(Modifier.fillMaxSize())
        is UpdateGateContent.Required -> UpdateRequiredScreen(gate.notice)
        is UpdateGateContent.App -> content()
    }
}

/**
 * The Today update card for the current [UpdateChecker.state], or null when there is none (so
 * Today adds no empty item).
 */
@Composable
fun updateBannerSlot(updates: UpdateChecker): (@Composable () -> Unit)? {
    val state by updates.state.collectAsStateWithLifecycle()
    val notice = (updateGateContent(state) as? UpdateGateContent.App)?.banner ?: return null
    return { UpdateBanner(notice, onDismiss = { updates.dismiss(notice) }) }
}

/**
 * "Update required" (ADR 0011): a full screen with no way into the app except updating. "Update"
 * opens the channel's page in the browser (no in-app download); "Why?" opens the release notes of
 * the minimum version. The optional [UpdateNotice.Required.message] comes from
 * `app-versions.json` in English only and is marked as English for TalkBack. Scrolls at 200 %
 * font on a 320 dp phone. System back leaves the app as usual (never intercepted).
 */
@Composable
fun UpdateRequiredScreen(notice: UpdateNotice.Required, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Box(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = REQUIRED_MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(SaltboardSpacing.gutter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
            ) {
                SaltboardStateIcon(Icons.Rounded.SystemUpdate)
                Text(
                    stringResource(R.string.update_required_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(
                        R.string.update_required_body,
                        Bidi.isolate(notice.installed),
                        Bidi.isolate(notice.minimum),
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                notice.message?.let { DeveloperMessage(it) }
                Button(
                    onClick = linkOut { openInBrowser(it, notice.url) },
                    shapes = saltboardButtonShapes(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = SaltboardSizes.minTouchTarget),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(SaltboardSpacing.xs))
                    Text(stringResource(R.string.update_action_update))
                }
                TextButton(
                    onClick = linkOut { openInBrowser(it, notice.notesUrl) },
                    shapes = saltboardButtonShapes(),
                    modifier = Modifier.heightIn(min = SaltboardSizes.minTouchTarget),
                ) { Text(stringResource(R.string.update_required_why)) }
            }
        }
    }
}

/** The English note from `app-versions.json`, under a localized label. */
@Composable
private fun DeveloperMessage(message: String) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            Text(
                stringResource(R.string.update_message_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium.copy(localeList = LocaleList("en")),
            )
        }
    }
}

/**
 * The update card on Today (ADR 0011): "Update recommended" ([UpdateNotice.Recommended], from
 * `app-versions.json`) or "Version X available" ([UpdateNotice.Available], from the optional
 * update check). "Not now" hides it until a newer version comes; the main button opens the
 * update page in the browser. No notification is ever posted.
 */
@Composable
fun UpdateBanner(notice: UpdateNotice, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (title, body) = when (notice) {
        is UpdateNotice.Recommended ->
            stringResource(R.string.update_recommended_title) to
                stringResource(R.string.update_recommended_body, Bidi.isolate(notice.version))

        is UpdateNotice.Available ->
            stringResource(R.string.update_available_title, Bidi.isolate(notice.version)) to
                stringResource(R.string.update_available_body)

        is UpdateNotice.Required -> return
    }
    val message = (notice as? UpdateNotice.Recommended)?.message
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
        ),
        border = SaltboardTheme.cardBorder,
    ) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
            ) {
                Box(
                    Modifier
                        .size(BANNER_ICON_CIRCLE)
                        .clip(SaltboardCorners.Circle)
                        .background(colors.surfaceContainerLowest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
            }
            Text(body, style = MaterialTheme.typography.bodyMedium)
            message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium.copy(localeList = LocaleList("en")),
                )
            }
            // Wraps to two lines at a large font or on a narrow phone instead of squeezing.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                TextButton(
                    onClick = onDismiss,
                    shapes = saltboardButtonShapes(),
                    modifier = Modifier.heightIn(min = SaltboardSizes.minTouchTarget),
                ) { Text(stringResource(R.string.update_action_not_now)) }
                SaltboardHintActionButton(
                    label = stringResource(R.string.update_action_update),
                    onClick = linkOut { openInBrowser(it, notice.url) },
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                )
            }
        }
    }
}
