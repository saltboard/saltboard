// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.annotation.StringRes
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.saltboard.BuildConfig
import io.github.saltboard.R
import io.github.saltboard.core.platform.BuildChannel
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.SurfPostcard
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.translucent.TranslucentTopBarContainer
import io.github.saltboard.data.error.GarminException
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
 * [extraActions] are icon buttons of the screen (the network log's Copy and Clear), before the gear.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaltboardTopAppBar(
    title: String,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    subtitle: String? = null,
    extraActions: @Composable RowScope.() -> Unit = {},
) {
    val navigationIcon: @Composable () -> Unit = {
        if (onBack != null) {
            IconButton(onClick = onBack, shapes = saltboardIconButtonShapes()) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        }
    }
    val actions: @Composable RowScope.() -> Unit = {
        extraActions()
        if (onSettings != null) {
            IconButton(onClick = onSettings, shapes = saltboardIconButtonShapes()) {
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
    if (LocalSaltboardLook.current.isTranslucentBars) {
        // Translucent bars: the same bar, transparent, on a translucent band that content scrolls
        // under.
        TranslucentTopBarContainer {
            if (scrollBehavior != null) {
                MediumFlexibleTopAppBar(
                    title = titleText,
                    subtitle = subtitleLine,
                    navigationIcon = navigationIcon,
                    actions = actions,
                    scrollBehavior = scrollBehavior,
                    colors = translucentTopAppBarColors(),
                )
            } else {
                TopAppBar(
                    title = titleText,
                    subtitle = subtitleLine,
                    navigationIcon = navigationIcon,
                    actions = actions,
                    colors = translucentTopAppBarColors(),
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

/**
 * Top app bar colors for translucent bars: no container in either scroll state; the translucent
 * band behind is the surface.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun translucentTopAppBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = Color.Transparent,
)

/**
 * The one card surface of the app (design.md §2.1, §2.3: filled Card, the neutral card's colours,
 * large shape). Every screen uses this so Today, Week/Month, detail and Settings look the same.
 */
@Composable
fun SaltboardCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val tone = SaltboardTheme.topics.neutral
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = tone.container,
            contentColor = tone.content,
        ),
        content = content,
    )
}

/** First load without cache: 3 skeleton cards (design.md 4). Highest blocks show on the neutral card. */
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
            Button(onClick = onAction, shapes = saltboardButtonShapes()) { Text(actionLabel) }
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
 * Number in [numberStyle] followed by a smaller, regular-weight unit in [unitColor]
 * (design.md 2.2).
 * The number span carries no absolute size: render it with `style = numberStyle`, so auto-size can shrink it.
 * The unit is sized relative to the number, so it shrinks with it.
 */
@Composable
fun numberWithUnit(
    number: String,
    unit: String?,
    numberStyle: TextStyle,
    unitStyle: TextStyle = MaterialTheme.typography.titleMedium,
    unitColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
): AnnotatedString {
    val unitSpan = unitSpan(numberStyle, unitStyle).copy(color = unitColor)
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
    val range = AutoSizeRange.of(style.fontSize, minFontSize)
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = range.min, maxFontSize = range.max),
    )
}

@Composable
fun AutoSizeNumber(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    minFontSize: TextUnit = 14.sp,
) = AutoSizeNumber(AnnotatedString(text), style, modifier, minFontSize)

/**
 * The font sizes [AutoSizeNumber] steps between: from the style's size ([max]; 24 sp when the
 * style has none in sp) down to [min], which is never above [max], so a style smaller than the
 * minimum keeps its own size.
 */
internal data class AutoSizeRange(val min: TextUnit, val max: TextUnit) {
    companion object {
        fun of(fontSize: TextUnit, minFontSize: TextUnit): AutoSizeRange {
            val max = if (fontSize.isSp) fontSize else 24.sp
            val min = if (minFontSize.value <= max.value) minFontSize else max
            return AutoSizeRange(min, max)
        }
    }
}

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
    val kind = HrvStatusKind.of(status)
    val tint = when (kind) {
        HrvStatusKind.Balanced -> colors.trendGood
        HrvStatusKind.Building -> colors.trendNeutral
        else -> colors.trendWarn
    }
    Row(
        modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Icon(kind.icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(stringResource(kind.word), style = MaterialTheme.typography.labelLarge, color = tint)
    }
}

/** Garmin's HRV status code as a translated word, never the raw code; "Building" without one. */
@Composable
fun hrvStatusWord(status: String?): String = stringResource(HrvStatusKind.of(status).word)

/**
 * Garmin's HRV status codes (health.md §2: BALANCED is good, UNBALANCED, LOW and POOR call for
 * attention), each with its translated [word] and [icon]; anything else is [Building].
 */
private enum class HrvStatusKind(@StringRes val word: Int, val icon: ImageVector) {
    Balanced(R.string.hrv_balanced, Icons.Filled.CheckCircle),
    Unbalanced(R.string.hrv_unbalanced, Icons.Filled.Warning),
    Low(R.string.hrv_low, Icons.Filled.Warning),
    Poor(R.string.hrv_poor, Icons.Filled.Warning),
    Building(R.string.hrv_building, Icons.Filled.Info),
    ;

    companion object {
        fun of(status: String?): HrvStatusKind = when (status?.uppercase()) {
            "BALANCED" -> Balanced
            "UNBALANCED" -> Unbalanced
            "LOW" -> Low
            "POOR" -> Poor
            else -> Building
        }
    }
}
