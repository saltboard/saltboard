// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.saltboard.BuildConfig
import io.github.saltboard.R
import io.github.saltboard.core.platform.BuildChannel
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.glass.GlassTopBarContainer
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.vibe.LocalSurfArt
import io.github.saltboard.core.ui.vibe.SurfPostcard
import io.github.saltboard.data.network.GarminException
import kotlin.math.roundToInt

/**
 * The build-channel tag shown in every top app bar (product.md: a build that is not a stable
 * release always says so): "DEV", "CANARY", "NIGHTLY" or "BETA" from the version name
 * ([BuildChannel.ofApp]); nothing for a stable release. One line at its intrinsic width: it never
 * wraps letter by letter when its row is tight (the row shortens its other parts instead). The
 * label is not translated (a channel name); TalkBack reads a translated description instead.
 */
@Composable
fun ChannelBadge(
    modifier: Modifier = Modifier,
    channel: BuildChannel? = BuildChannel.ofApp(BuildConfig.VERSION_NAME, BuildConfig.DEV_BUILD),
) {
    if (channel == null) return
    val (container, content) = channelBadgeColors(channel, MaterialTheme.colorScheme)
    val description = stringResource(channel.descriptionRes)
    Badge(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        containerColor = container,
        contentColor = content,
    ) {
        Text(
            stringResource(channel.labelRes),
            color = content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Tonal container/content pairs of the colour scheme, one per channel (no fixed colours, so
 * dynamic colour, dark theme and high contrast keep the scheme's own contrast): beta tertiary,
 * nightly primary, canary error (the most likely to be broken), dev the inverse surface.
 */
internal fun channelBadgeColors(channel: BuildChannel, scheme: ColorScheme): Pair<Color, Color> =
    when (channel) {
        BuildChannel.Beta -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        BuildChannel.Nightly -> scheme.primaryContainer to scheme.onPrimaryContainer
        BuildChannel.Canary -> scheme.errorContainer to scheme.onErrorContainer
        BuildChannel.Dev -> scheme.inverseSurface to scheme.inverseOnSurface
    }

private val BuildChannel.labelRes: Int
    get() = when (this) {
        BuildChannel.Beta -> R.string.channel_beta
        BuildChannel.Nightly -> R.string.channel_nightly
        BuildChannel.Canary -> R.string.channel_canary
        BuildChannel.Dev -> R.string.channel_dev
    }

private val BuildChannel.descriptionRes: Int
    get() = when (this) {
        BuildChannel.Beta -> R.string.channel_beta_description
        BuildChannel.Nightly -> R.string.channel_nightly_description
        BuildChannel.Canary -> R.string.channel_canary_description
        BuildChannel.Dev -> R.string.channel_dev_description
    }

/**
 * Top app bar of the non-period screens (Activities, Settings, filtered Activities): optional back arrow,
 * optional settings gear, the channel badge always visible.
 *
 * With a [scrollBehavior] (use `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()` and pass its
 * `nestedScrollConnection` to the screen's `Modifier.nestedScroll`) it is the M3 Expressive
 * `MediumFlexibleTopAppBar`: a large title at the top that collapses to a small bar on scroll, with
 * [subtitle] (e.g. a count) and the channel badge on the subtitle line. Without one it is a small pinned bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaltboardTopAppBar(
    title: String,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    subtitle: String? = null,
) {
    val navigationIcon: @Composable () -> Unit = {
        if (onBack != null) {
            IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        }
    }
    val actions: @Composable RowScope.() -> Unit = {
        if (onSettings != null) {
            IconButton(onClick = onSettings, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.settings_title),
                )
            }
        }
    }
    // A heading, so TalkBack users can jump to the screen's title.
    val titleText: @Composable () -> Unit = {
        Text(
            title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
    }
    val subtitleLine: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            if (subtitle != null) Text(subtitle, maxLines = 1)
            ChannelBadge()
        }
    }
    if (LocalSaltboardLook.current.isGlass) {
        // Floating bar: the same bar, transparent, on a glass band that content scrolls under.
        GlassTopBarContainer {
            if (scrollBehavior != null) {
                MediumFlexibleTopAppBar(
                    title = titleText,
                    subtitle = subtitleLine,
                    navigationIcon = navigationIcon,
                    actions = actions,
                    scrollBehavior = scrollBehavior,
                    colors = glassTopAppBarColors(),
                )
            } else {
                TopAppBar(
                    title = titleText,
                    subtitle = subtitleLine,
                    navigationIcon = navigationIcon,
                    actions = actions,
                    colors = glassTopAppBarColors(),
                )
            }
        }
        return
    }
    if (scrollBehavior != null) {
        MediumFlexibleTopAppBar(
            title = titleText,
            subtitle = subtitleLine,
            navigationIcon = navigationIcon,
            actions = actions,
            scrollBehavior = scrollBehavior,
        )
    } else {
        TopAppBar(
            title = titleText,
            subtitle = subtitleLine,
            navigationIcon = navigationIcon,
            actions = actions,
        )
    }
}

/** Top app bar colors for the floating bar: no container in either scroll state; the glass band behind is the surface. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun glassTopAppBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = Color.Transparent,
)

/**
 * The one card surface of the app (design.md: filled Card, surfaceContainerLow, large shape).
 * Every screen uses this so Today, Week/Month, detail and Settings look the same.
 */
@Composable
fun SaltboardCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        content = content,
    )
}

/** First load without cache: 3 skeleton cards (design.md 4). Blocks are Highest on a Low card, so they show. */
@Composable
fun SkeletonCards(modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    val shape = MaterialTheme.shapes.extraSmall
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap)) {
        listOf(160.dp, 120.dp, 200.dp).forEach { h ->
            SaltboardCard(Modifier.height(h)) {
                Column(
                    Modifier.padding(SaltboardSpacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
                ) {
                    Box(Modifier.width(96.dp).height(16.dp).clip(shape).background(block))
                    Box(Modifier.width(160.dp).height(32.dp).clip(shape).background(block))
                    Box(Modifier.fillMaxWidth().height(12.dp).clip(shape).background(block))
                }
            }
        }
    }
}

/**
 * A chart while its data loads: a `surfaceContainerHighest` block of the chart's [height], no text
 * (docs/ux-empty-states.md section 2). Metric detail's History and Day cards and Activity detail's
 * chart placeholders use it, so a loading chart has the size of the real one.
 */
@Composable
fun ChartSkeleton(modifier: Modifier = Modifier, height: Dp = SaltboardSizes.chartOnDetail) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

/**
 * The skeleton of a text not shown yet: [text] (the real words, or a stand-in of the same length)
 * laid out in [style] with a transparent colour over a `surfaceContainerHighest` block, so the
 * block has the real text's size, wrapping included, at any width, font scale and language.
 * Decorative: the loading card around it carries the TalkBack label.
 */
@Composable
fun SkeletonText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    Box(modifier.clearAndSetSemantics {}) {
        Box(
            Modifier
                .matchParentSize()
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Text(text, style = style, color = Color.Transparent)
    }
}

/** First load of a list without cache: [rows] list-row skeletons (48 dp glyph block + 2 text bars). */
@Composable
fun ListSkeleton(modifier: Modifier = Modifier, rows: Int = 6) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    val shape = MaterialTheme.shapes.extraSmall
    Column(
        modifier.fillMaxWidth().padding(SaltboardSpacing.gutter),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
    ) {
        repeat(rows) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
            ) {
                Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.medium).background(block))
                Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
                    Box(Modifier.width(180.dp).height(16.dp).clip(shape).background(block))
                    Box(Modifier.width(120.dp).height(12.dp).clip(shape).background(block))
                }
            }
        }
    }
}

/**
 * Empty / error state used on every screen: the icon in an expressive shape container ([SaltboardStateIcon]),
 * bodyLarge text and an optional button that morphs on press.
 * Fills the width; wrap it in a full-size centered Box for a full-screen state.
 *
 * @param postcard true for empty states (no data, filtered list, first sync): with "Surf art" on, the surf postcard
 *   replaces the icon (docs/ux-art.md §2). Errors keep the icon (they stay plain).
 */
@Composable
fun SaltboardStateView(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    postcard: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(
            horizontal = SaltboardSpacing.l,
            vertical = SaltboardSpacing.xxl,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
    ) {
        if (postcard && LocalSurfArt.current) SurfPostcard() else SaltboardStateIcon(icon)
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction, shapes = ButtonDefaults.shapes()) { Text(actionLabel) }
        }
    }
}

/** State icon for an error: CloudOff when offline, ErrorOutline otherwise. */
fun GarminException?.stateIcon(): ImageVector =
    if (this is GarminException.Network) Icons.Outlined.CloudOff else Icons.Outlined.ErrorOutline

/** [SaltboardStateView] centered on the whole screen. */
@Composable
fun FullScreenState(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        SaltboardStateView(icon, text, actionLabel = actionLabel, onAction = onAction)
    }
}

// ---------------------------------------------------------------- numbers

/**
 * Number in [numberStyle] followed by a smaller, regular-weight unit in onSurfaceVariant (design.md 2.2).
 * The number span carries no absolute size: render it with `style = numberStyle`, so auto-size can shrink it.
 * The unit is sized relative to the number, so it shrinks with it.
 */
@Composable
fun numberWithUnit(
    number: String,
    unit: String?,
    numberStyle: TextStyle,
    unitStyle: TextStyle = MaterialTheme.typography.titleMedium,
): AnnotatedString {
    val unitSpan = unitSpan(numberStyle, unitStyle)
    return buildAnnotatedString {
        withStyle(numberSpan(numberStyle)) { append(number) }
        if (!unit.isNullOrEmpty()) {
            withStyle(unitSpan) { append(if (unit == "%") unit else " $unit") }
        }
    }
}

/** `7h 32m` with the h/m units set smaller (same rules as [numberWithUnit]). */
@Composable
fun durationText(
    seconds: Number,
    numberStyle: TextStyle,
    unitStyle: TextStyle = MaterialTheme.typography.titleMedium,
): AnnotatedString {
    val totalMinutes = (seconds.toDouble() / 60.0).roundToInt()
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    val unitSpan = unitSpan(numberStyle, unitStyle)
    val number = numberSpan(numberStyle)
    val hUnit = stringResource(R.string.unit_h)
    val mUnit = stringResource(R.string.unit_m)
    return buildAnnotatedString {
        if (h > 0) {
            withStyle(number) { append(Format.digits(h.toLong())) }
            withStyle(unitSpan) { append("$hUnit ") }
        }
        withStyle(number) { append(Format.digits(m.toLong(), if (h > 0) 2 else 1)) }
        withStyle(unitSpan) { append(mUnit) }
    }
}

private fun numberSpan(numberStyle: TextStyle): SpanStyle =
    numberStyle.toSpanStyle().copy(fontSize = TextUnit.Unspecified)

@Composable
private fun unitSpan(numberStyle: TextStyle, unitStyle: TextStyle): SpanStyle {
    val ratio = if (numberStyle.fontSize.isSp && unitStyle.fontSize.isSp &&
        numberStyle.fontSize.value > 0f
    ) {
        unitStyle.fontSize.value / numberStyle.fontSize.value
    } else {
        0.6f
    }
    return SpanStyle(
        fontSize = ratio.em,
        fontWeight = FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A hero or tile number that never truncates (design.md 8): one line, shrinking step by step down to
 * [minFontSize] when the text does not fit (large font scales, narrow tiles).
 */
@Composable
fun AutoSizeNumber(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    minFontSize: TextUnit = 14.sp,
) {
    val color = if (style.color != Color.Unspecified) style.color else LocalContentColor.current
    val max = if (style.fontSize.isSp) style.fontSize else 24.sp
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(
            minFontSize = smaller(minFontSize, max),
            maxFontSize = max,
        ),
    )
}

@Composable
fun AutoSizeNumber(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    minFontSize: TextUnit = 14.sp,
) = AutoSizeNumber(AnnotatedString(text), style, modifier, minFontSize)

private fun smaller(a: TextUnit, b: TextUnit): TextUnit = if (a.value <= b.value) a else b

// ---------------------------------------------------------------- change + status

/** Direction of a change line. */
enum class ChangeDirection { Up, Down, Same }

/**
 * Arrow icon + "signed number · Word", in one color (health.md 6: never color alone). The single change
 * indicator for Today and Week/Month, so the same delta looks and reads the same on every tab.
 */
@Composable
fun ChangeIndicator(
    direction: ChangeDirection,
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val icon = when (direction) {
        ChangeDirection.Up -> Icons.Filled.ArrowUpward
        ChangeDirection.Down -> Icons.Filled.ArrowDownward
        ChangeDirection.Same -> Icons.Filled.Remove
    }
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelLarge.tabularNumbers(), color = color)
    }
}

/** Garmin HRV status: icon + labelLarge text in the trend color. Same on Today and Week/Month; not clickable. */
@Composable
fun HrvStatus(status: String?, modifier: Modifier = Modifier) {
    val colors = SaltboardTheme.colors
    val (icon, tint, text) = when (status?.uppercase()) {
        "BALANCED" -> Triple(
            Icons.Filled.CheckCircle,
            colors.trendGood,
            stringResource(R.string.hrv_balanced),
        )

        "UNBALANCED" -> Triple(
            Icons.Filled.Warning,
            colors.trendWarn,
            stringResource(R.string.hrv_unbalanced),
        )

        "LOW" -> Triple(Icons.Filled.Warning, colors.trendWarn, stringResource(R.string.hrv_low))

        "POOR" -> Triple(Icons.Filled.Warning, colors.trendWarn, stringResource(R.string.hrv_poor))

        else -> Triple(
            Icons.Filled.Info,
            colors.trendNeutral,
            stringResource(R.string.hrv_building),
        )
    }
    Row(
        modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = tint)
    }
}
