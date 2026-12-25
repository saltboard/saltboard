// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.PeriodKind
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.TopBarForm
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.haptics.opening
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.translucent.TranslucentTopBarContainer
import io.github.saltboard.core.ui.windowWidthDp
import kotlin.math.roundToInt

/**
 * The top bar of the tabs, and of the day and metric screens pushed on them
 * (android/docs/design.md §3): [title] with ▾, which opens the picker, [subtitle] under it, then
 * ‹ ›; on Me the person's [picture] before the title, and the build's channel and the settings at
 * the end. It lies on the page's colour, without a divider.
 *
 * It is laid out here and not with M3's `TopAppBar`, whose fixed height cuts large text and which
 * has no place for the arrows under the date. Its form follows the effective width
 * ([CompactLayout.topBarForm]); heights are minimums, so the bar grows with its text.
 *
 * @param subtitle null when the title says everything.
 * @param picture stands before the title, [PICTURE_SIZE] high; only without a [period].
 * @param onSettings opens the settings: their one place is Me, with the [ChannelBadge] beside them,
 *   or under the title where large text needs the width.
 * @param menu a button with the screen's menu, in the place of the settings.
 * @param period the period shown and its steps; null on a screen without periods (Activities, Me).
 * @param scroll from [rememberTopBarScroll]; the screen's [SaltboardPullToRefreshBox] gets it too.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaltboardMainTopBar(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    period: BarPeriod? = null,
    onBack: (() -> Unit)? = null,
    picture: (@Composable () -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    menu: (@Composable () -> Unit)? = null,
    scroll: TopAppBarScrollBehavior? = null,
) {
    val channelBelow = onSettings != null && picture != null &&
        CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale())
    val last = menu ?: onSettings?.let { open ->
        @Composable { SettingsWithChannel(open, withChannel = !channelBelow) }
    }
    // Translucent bars: no container of its own, on a translucent band that content scrolls under.
    val page = if (LocalSaltboardLook.current.isTranslucentBars) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.background
    }
    val text = BarText(title, subtitle, period?.order ?: 0)
    val line = MaterialTheme.colorScheme.outlineVariant
    TranslucentTopBarContainer {
        Surface(
            modifier = modifier.fillMaxWidth().then(
                if (page == Color.Transparent) {
                    Modifier.drawBehind {
                        drawRect(line, androidx.compose.ui.geometry.Offset(0f, size.height - 1f))
                    }
                } else {
                    Modifier
                },
            ),
            color = page,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Box(
                Modifier
                    .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                    .then(if (scroll != null) Modifier.leavesWith(scroll) else Modifier),
            ) {
                val form = CompactLayout.topBarForm(windowWidthDp(), currentFontScale())
                // Beside a picture both lines wrap: there are no arrows to make room for.
                if (form == TopBarForm.OneRow || picture != null) {
                    OneRowBar(text, period, onBack, last, picture, channelBelow)
                } else {
                    StackedBar(text, period, onBack, last)
                }
            }
        }
    }
}

/**
 * The scroll behaviour of a [SaltboardMainTopBar], for the bar and the screen's
 * [SaltboardPullToRefreshBox]: it leaves with the content where large text in a narrow window would
 * make it cover too much ([TopBarForm.ScrollsAway]); null where it stays.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberTopBarScroll(): TopAppBarScrollBehavior? {
    val form = CompactLayout.topBarForm(windowWidthDp(), currentFontScale())
    if (form != TopBarForm.ScrollsAway) return null
    return TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
}

/**
 * The lists in this element move the top bar as [scroll] says. It lies inside pull-to-refresh
 * ([SaltboardPullToRefreshBox]), which takes the whole drag at the top of a list: outside it, the
 * bar would not come back under a finger.
 */
@OptIn(ExperimentalMaterial3Api::class)
internal fun Modifier.scrollsTopBar(scroll: TopAppBarScrollBehavior?): Modifier =
    if (scroll == null) this else nestedScroll(scroll.nestedScrollConnection)

/** Shows the whole bar again, for a jump to the top that no finger scrolls. */
@OptIn(ExperimentalMaterial3Api::class)
fun TopAppBarScrollBehavior.showBar() {
    state.heightOffset = 0f
}

/**
 * Moves the bar out over its top edge, by as much as [scroll] has taken from its height. Keyboard
 * focus on one of its buttons brings it back: the focus is never out of sight.
 */
@OptIn(ExperimentalMaterial3Api::class)
private fun Modifier.leavesWith(scroll: TopAppBarScrollBehavior): Modifier = this
    .clipToBounds()
    .layout { measurable, constraints ->
        val bar = measurable.measure(constraints)
        val height = (bar.height + scroll.state.heightOffset).roundToInt().coerceIn(0, bar.height)
        layout(bar.width, height) { bar.place(0, height - bar.height) }
    }
    .onSizeChanged { scroll.state.heightOffsetLimit = -it.height.toFloat() }
    .onFocusChanged { if (it.hasFocus) scroll.showBar() }

@Composable
private fun OneRowBar(
    text: BarText,
    period: BarPeriod?,
    onBack: (() -> Unit)?,
    last: (@Composable () -> Unit)?,
    picture: (@Composable () -> Unit)?,
    channelBelow: Boolean,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(start = startInset(onBack), end = SaltboardSpacing.xxs),
    ) {
        val back = if (onBack != null) ButtonSize else 0.dp
        val end = if (last != null) ButtonSize else 0.dp
        // Without room for it, the way back to the current period is in the picker, a tap on the
        // selected tab and a TalkBack action of the title.
        val hasRoom = CompactLayout.topBarHasSpareRoom(windowWidthDp(), currentFontScale()) ||
            wholeTextWidth(text) <= maxWidth - back - ButtonSize - StepsWidth - end
        val showCurrent = period?.isCurrent == false && hasRoom
        Row(
            Modifier.fillMaxWidth().heightIn(min = BAR_HEIGHT),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) BackButton(onBack)
            if (picture != null) {
                Box(Modifier.padding(end = SaltboardSpacing.s)) { picture() }
            }
            Column(Modifier.weight(1f).padding(vertical = SaltboardSpacing.xs)) {
                BarTitleBlock(
                    text,
                    period,
                    currentAction = !showCurrent,
                    modifier = Modifier.fillMaxWidth().heightIn(min = ButtonSize),
                )
                if (channelBelow) ChannelBadge()
            }
            TitleRowButtons(period, showCurrent, last)
        }
    }
}

/**
 * The bar of a narrow window or large text: the date has the whole width under the title. The
 * arrows stand beside the title, or under the date where a title of this screen does not fit beside
 * them ([stepsFitBesideTitle]).
 */
@Composable
private fun StackedBar(
    text: BarText,
    period: BarPeriod?,
    onBack: (() -> Unit)?,
    last: (@Composable () -> Unit)?,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(start = startInset(onBack), end = SaltboardSpacing.xxs)
            .padding(vertical = SaltboardSpacing.xxs),
    ) {
        val back = if (onBack != null) ButtonSize else 0.dp
        val end = if (last != null) ButtonSize else 0.dp
        val besideSteps = maxWidth - back - StepsWidth - end
        val stepsInRow = period != null && stepsFitBesideTitle(text.title, period, besideSteps)
        // Beside the title only where this title leaves room at its full size.
        val showCurrent = period?.isCurrent == false &&
            (!stepsInRow || wholeTitleWidth(text.title) + ROUNDING <= besideSteps - ButtonSize)
        val steps = if (stepsInRow) StepsWidth else 0.dp
        val current = if (stepsInRow && showCurrent) ButtonSize else 0.dp
        Column {
            Row {
                if (onBack != null) BackButton(onBack)
                BarTitleBlock(
                    text,
                    period,
                    currentAction = !showCurrent,
                    // The buttons lie over the end of the title's row; the date runs under them.
                    titleEnd = current + steps + end,
                    titleMinHeight = ButtonSize,
                    modifier = Modifier.weight(1f),
                )
            }
            if (period != null && !stepsInRow) {
                Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
                    StepButtons(period)
                    if (showCurrent) CurrentButton(period)
                }
            }
        }
        TitleRowButtons(
            period.takeIf { stepsInRow },
            showCurrent,
            last,
            Modifier.align(Alignment.TopEnd).height(ButtonSize),
        )
    }
}

/** The buttons at the end of the title's row: those of [period], if any, then the [last] one. */
@Composable
private fun TitleRowButtons(
    period: BarPeriod?,
    showCurrent: Boolean,
    last: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (period != null) {
            if (showCurrent) CurrentButton(period)
            StepButtons(period)
        }
        last?.invoke()
    }
}

/**
 * Whether every title the screen can show takes one line in [room], if need be at the smallest
 * size: decided by the widest one, not by the shown [title], so the arrows never move while the
 * user steps.
 */
@Composable
private fun stepsFitBesideTitle(title: String, period: BarPeriod, room: Dp): Boolean {
    val kinds = period.kinds
    val titles = if (kinds.isEmpty()) {
        listOf(title)
    } else {
        remember(kinds, Format.locale()) { kinds.flatMap { PeriodTitles.sampleTitles(it) } } +
            kinds.flatMap { it.words }.map { stringResource(it.word) }
    }
    val width = with(LocalDensity.current) { widestSmallTitle(titles).toDp() }
    return width + PICKER_ICON_SIZE + ROUNDING <= room
}

/** What [title] and the ▾ behind it take on one line at the full size. */
@Composable
private fun wholeTitleWidth(title: String): Dp =
    with(LocalDensity.current) { fullTitle(title).width.toDp() } + PICKER_ICON_SIZE

/** What title and date take with each on one line at the full size. */
@Composable
private fun wholeTextWidth(text: BarText): Dp {
    val date = text.subtitle?.let { with(LocalDensity.current) { fullDate(it).width.toDp() } }
    return maxOf(wholeTitleWidth(text.title), date ?: 0.dp) + ROUNDING
}

/** The title starts on the content's edge; a back arrow brings its own inset. */
private fun startInset(onBack: (() -> Unit)?): Dp =
    if (onBack != null) SaltboardSpacing.xxs else SaltboardSpacing.gutter

@Composable
private fun BackButton(onClick: () -> Unit) = BarButton(
    Icons.AutoMirrored.Filled.ArrowBack,
    stringResource(R.string.action_back),
    opening(onClick),
)

/** The settings, and before them, [withChannel], what kind of build this is. */
@Composable
private fun SettingsWithChannel(onClick: () -> Unit, withChannel: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (withChannel) ChannelBadge(Modifier.padding(horizontal = SaltboardSpacing.xxs))
        BarButton(Icons.Filled.Settings, stringResource(R.string.settings_title), onClick)
    }
}

@Composable
private fun CurrentButton(period: BarPeriod) =
    BarButton(Icons.Filled.Today, period.labels.goToCurrent, opening(period.actions.onGoToCurrent))

/** ‹ and ›: close together, so they read as one control. */
@Composable
private fun StepButtons(period: BarPeriod) {
    Row(horizontalArrangement = Arrangement.spacedBy(STEP_GAP)) {
        BarButton(
            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            period.labels.previous,
            opening(period.actions.onPrevious),
            enabled = period.canGoBack,
        )
        BarButton(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            period.labels.next,
            opening(period.actions.onNext),
            enabled = period.canGoForward,
        )
    }
}

@Composable
private fun BarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, enabled = enabled, shapes = saltboardIconButtonShapes()) {
        Icon(icon, contentDescription = label)
    }
}

/** The bar in one row at 100 % font: title and date with the space around them. */
private val BAR_HEIGHT = 64.dp

/** The space between ‹ and ›. */
private val STEP_GAP = 2.dp

/** What rounding each part of the row to whole pixels can add up to. */
private val ROUNDING = 1.dp

/** What a button takes in the bar: its touch target. */
private val ButtonSize = SaltboardSizes.minTouchTarget

/** What ‹ and › take together. */
private val StepsWidth = ButtonSize * 2 + STEP_GAP

// ---------------------------------------------------------------- previews

/** Today, a past day, Activities and Me, one under the other. */
@Composable
private fun MainTopBarPreviews() {
    @Composable
    fun Bar(title: String, subtitle: String, current: Boolean) = SaltboardMainTopBar(
        title = title,
        subtitle = subtitle,
        period = BarPeriod(
            order = if (current) 1 else 0,
            kinds = listOf(PeriodKind.Day),
            isCurrent = current,
            canGoBack = true,
            canGoForward = !current,
            labels = BarPeriodLabels("Choose a day", "Previous day", "Next day", "Go to today"),
            actions = BarPeriodActions(
                onOpenPicker = {},
                onPrevious = {},
                onNext = {},
                onGoToCurrent = {},
            ),
        ),
    )
    SaltboardTheme(dynamicColor = false) {
        Column {
            Bar("Today", "Wednesday, Dec 23", current = true)
            Bar("Dec 21", "Monday", current = false)
            SaltboardMainTopBar("Activities", "Newest first")
            SaltboardMainTopBar("Me", "Since May 2022", onSettings = {})
        }
    }
}

@Preview(name = "Top bar 360 dp", widthDp = 360, showBackground = true)
@Composable
private fun MainTopBarPreview360() = MainTopBarPreviews()

@Preview(name = "Top bar 360 dp, font 1.3", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun MainTopBarPreview360Font13() = MainTopBarPreviews()

@Preview(name = "Top bar 411 dp", widthDp = 411, showBackground = true)
@Composable
private fun MainTopBarPreview411() = MainTopBarPreviews()

@Preview(name = "Top bar 360 dp, font 2.0", widthDp = 360, fontScale = 2f, showBackground = true)
@Composable
private fun MainTopBarPreview360Font20() = MainTopBarPreviews()
