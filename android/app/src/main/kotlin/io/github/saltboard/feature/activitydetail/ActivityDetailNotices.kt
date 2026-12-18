// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppContainer
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.art.CardDecoration
import io.github.saltboard.core.ui.art.CardDecorationStrategy
import io.github.saltboard.core.ui.art.SportHeaderCard
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.cardDecoration
import io.github.saltboard.core.ui.art.effectiveSceneSetting
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ChannelBadge
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.FullScreenState
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardHintActionButton
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SaltboardRetryIcon
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.SkeletonText
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.components.stateIcon
import io.github.saltboard.core.ui.fullScreenMessageRes
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.map.TrackMap
import io.github.saltboard.core.ui.map.TrackMapDefaults
import io.github.saltboard.core.ui.map.TrackRun
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.openActivityInGarminConnect
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.units.UnitSystem
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlinx.coroutines.launch

/**
 * Why runs, laps or the watch model are missing ([FitNotice]): a hint card with Retry for a failed
 * download (disabled while a retry runs), a quiet note when Garmin has no file or it cannot be
 * read.
 */
@Composable
internal fun FitNoticeView(notice: FitNotice, onRetry: () -> Unit) {
    if (!notice.retry) {
        NoteRow(stringResource(notice.bodyRes))
        return
    }
    SaltboardHintCard(
        title = stringResource(notice.titleRes),
        body = stringResource(notice.bodyRes),
        icon = notice.reason.noticeIcon(),
        tone = SaltboardHintTone.Neutral,
        action = {
            SaltboardHintActionButton(
                label = stringResource(R.string.action_retry),
                onClick = onRetry,
                icon = SaltboardRetryIcon,
                enabled = !notice.retrying,
            )
        },
    )
}

/**
 * Why the map and charts are missing ([DetailsNotice]): a hint card with Retry, disabled while a
 * retry runs.
 */
@Composable
internal fun DetailsNoticeView(notice: DetailsNotice, onRetry: () -> Unit) {
    SaltboardHintCard(
        title = stringResource(notice.titleRes),
        body = stringResource(notice.bodyRes),
        icon = notice.reason.noticeIcon(),
        tone = SaltboardHintTone.Neutral,
        action = {
            SaltboardHintActionButton(
                label = stringResource(R.string.action_retry),
                onClick = onRetry,
                icon = SaltboardRetryIcon,
                enabled = !notice.retrying,
            )
        },
    )
}

/** The icon of a notice that explains a failed download: offline or any other failure. */
internal fun FitReason.noticeIcon() =
    if (this == FitReason.Offline) Icons.Outlined.CloudOff else Icons.Outlined.ErrorOutline

@Composable
internal fun NoteRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
