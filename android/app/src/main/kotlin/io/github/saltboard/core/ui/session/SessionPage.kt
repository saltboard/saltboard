// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.SaltboardMainTopBar
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.rememberTopBarScroll
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.ClearOfBars
import io.github.saltboard.core.ui.translucent.LocalTranslucentChrome
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.StuckUnderTopBar
import io.github.saltboard.core.ui.translucent.StuckZone
import io.github.saltboard.core.ui.translucent.TranslucentBottomBarContainer
import io.github.saltboard.core.ui.translucent.liftedOntoBar
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import kotlin.math.roundToInt

/**
 * Wider than this (dp) the cards and the buttons under them stand in the middle: lines stay
 * readable on a tablet.
 */
internal val SESSION_PAGE_WIDTH = 640.dp

/** The bar at the top of a [SessionPage]; [menu] is one button. */
class SessionPageBar(
    val title: String,
    val subtitle: String?,
    val onBack: () -> Unit,
    val menu: (@Composable () -> Unit)?,
)

/** What a [SessionPage] is loading: [isRefreshing] after a pull, [revalidating] on its own. */
class SessionPageLoad(
    val isRefreshing: Boolean,
    val revalidating: Boolean,
    val onRefresh: () -> Unit,
)

/**
 * The page of one activity and of joined sessions: the [bar] of the main screens, the cards of
 * [content] one under the other, and Share in full width at the bottom, always in reach (null while
 * there is nothing to share). All cards are composed at once, so the map keeps its tiles and its
 * place while the page is scrolled; scrolling only moves them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionPage(
    bar: SessionPageBar,
    load: SessionPageLoad,
    onShare: (() -> Unit)?,
    snackbar: SnackbarHostState,
    content: @Composable SessionPageScope.() -> Unit,
) {
    val topBarScroll = rememberTopBarScroll()
    val scroll = rememberScrollState()
    Scaffold(
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardMainTopBar(
                title = bar.title,
                subtitle = bar.subtitle,
                onBack = bar.onBack,
                menu = bar.menu,
                scroll = topBarScroll,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (onShare != null) TranslucentBottomBarContainer { ShareButton(onShare) }
        },
    ) { padding ->
        SaltboardScreenContent(padding) {
            SaltboardPullToRefreshBox(
                isRefreshing = load.isRefreshing,
                onRefresh = load.onRefresh,
                modifier = Modifier.fillMaxSize(),
                topBarScroll = topBarScroll,
            ) {
                val page = remember(scroll) { PagePlace(scroll) }
                val chrome = LocalTranslucentChrome.current.top
                val density = LocalDensity.current
                ClearOfBars(stuck = { page.stuck(with(density) { chrome.roundToPx() }) }) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(scroll)
                            .onPlaced { page.content = it }
                            .padding(
                                PaddingValues(
                                    start = SaltboardSpacing.gutter,
                                    top = SaltboardSpacing.xxs,
                                    end = SaltboardSpacing.gutter,
                                    bottom = SaltboardSpacing.m,
                                ).withTranslucentChrome(),
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            Modifier.widthIn(max = SESSION_PAGE_WIDTH).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
                        ) {
                            remember(page) { SessionPageScope(this, page) }.content()
                        }
                    }
                }
                SaltboardRefreshBar(
                    visible = load.revalidating && !load.isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}

/** The scrolled column of a page, and what stays in sight on it ([SessionPageScope.Sticky]). */
internal class PagePlace(val scroll: ScrollState) {
    var content: LayoutCoordinates? by mutableStateOf(null)

    /** Where the sticky part stands in the column, and its height (px); 0 without one. */
    var home by mutableIntStateOf(0)
    var height by mutableIntStateOf(0)

    /** The focus is on the sticky part, which cannot cover itself. */
    var hasFocus by mutableStateOf(false)

    /** How far (px) the sticky part covers the cards under a top bar of [chrome] px. */
    fun stuck(chrome: Int): Int = if (hasFocus || scroll.value + chrome <= home) 0 else height
}

/** The cards of a [SessionPage]. */
class SessionPageScope internal constructor(column: ColumnScope, private val page: PagePlace) :
    ColumnScope by column {
    /**
     * Keeps [content] in sight: it scrolls with the page until it reaches the top bar and stays
     * there, over the cards that scroll under it; with translucent bars it is a part of the top bar
     * then ([liftedOntoBar]), else it has the colour of the page. It is as wide as the page with
     * its gutters, which [content] keeps free itself. There is one of it, so TalkBack reads it
     * once. The scroll position is read while it is placed and drawn, never while it is composed or
     * measured.
     *
     * @param room the space above and below [content] in the strip, for what would touch the top
     *   bar without it. It lies in the gaps to the cards around, which stay as wide as they are:
     *   at most [SaltboardSpacing.cardGap].
     */
    @Composable
    fun Sticky(room: Dp = 0.dp, content: @Composable () -> Unit) {
        val scroll = page.scroll
        val place = page
        DisposableEffect(page) {
            onDispose {
                page.height = 0
                page.hasFocus = false
            }
        }
        val density = LocalDensity.current
        val chrome = with(density) { LocalTranslucentChrome.current.top.roundToPx() }
        StuckUnderTopBar(
            remember(page, chrome, density) {
                derivedStateOf {
                    StuckZone(
                        height = page.height,
                        progress = StuckZone.progress(scroll.value + chrome - page.home, density),
                    )
                }
            },
        )
        Box(
            Modifier
                .overGaps(room)
                .onFocusChanged { page.hasFocus = it.hasFocus }
                .onSizeChanged { page.height = it.height }
                .zIndex(1f)
                .pagePart("chips")
                .onPlaced { sticky ->
                    val column = page.content?.takeIf { it.isAttached } ?: return@onPlaced
                    page.home = column.localPositionOf(sticky, Offset.Zero).y.roundToInt()
                },
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .offset {
                        IntOffset(0, (scroll.value + chrome - place.home).coerceAtLeast(0))
                    }
                    .liftedOntoBar(solid = MaterialTheme.colorScheme.background)
                    // A tap beside the chips stays off the card that lies under them.
                    .pointerInput(Unit) {}
                    .padding(vertical = room),
            ) { content() }
        }
    }
}

/** Takes the gutters of the page at both sides, too, and [room] of the gaps above and below. */
private fun Modifier.overGaps(room: Dp): Modifier = layout { measurable, constraints ->
    val gutter = SaltboardSpacing.gutter.roundToPx()
    val width = constraints.maxWidth + 2 * gutter
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    val above = room.roundToPx()
    layout(constraints.maxWidth, placeable.height - 2 * above) { placeable.place(-gutter, -above) }
}

/**
 * Names a part of a page, "map" or "charts", for the QA screenshots, which scroll to it
 * (android/docs/qa-screenshots.md). Nothing for the eye or for TalkBack.
 */
fun Modifier.pagePart(key: String): Modifier = testTag(PAGE_PART_TAG + key)

/** What the test tag of a [pagePart] starts with. */
const val PAGE_PART_TAG = "part:"

/** The one action of the page, always in reach. */
@Composable
private fun ShareButton(onShare: () -> Unit) {
    Button(
        onClick = onShare,
        shapes = saltboardButtonShapes(),
        modifier = Modifier
            .widthIn(max = SESSION_PAGE_WIDTH)
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Icon(
            Icons.Filled.Share,
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize),
        )
        Text(
            stringResource(R.string.share_action),
            modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
        )
    }
}
