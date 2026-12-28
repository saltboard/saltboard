// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.haptics.opening
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.TranslucentTopBarContainer
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome

/**
 * The frame of the pages of `feature/settings` and `feature/devoptions`: the large [title] that
 * collapses on scroll, the way back, the [actions] of the page as icon buttons, and its messages on
 * [snackbar]. The [content] scrolls: a [SubPageColumn], or a lazy list with the same padding.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaltboardSubPage(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = { SaltboardTopAppBar(title, onBack, scrollBehavior, actions) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) { content() }
    }
}

/**
 * The scrolling content of a [SaltboardSubPage]: its parts one below the other, clear of the bars.
 * A page whose last part runs to the edge of the window takes no space at the [bottom].
 */
@Composable
fun SubPageColumn(
    modifier: Modifier = Modifier,
    bottom: Dp = SaltboardSpacing.gutter,
    content: @Composable ColumnScope.() -> Unit,
) {
    val padding = PaddingValues(
        start = SaltboardSpacing.gutter,
        top = SaltboardSpacing.gutter,
        end = SaltboardSpacing.gutter,
        bottom = bottom,
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding.withTranslucentChrome()),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
        content = content,
    )
}

/**
 * The bar of a [SaltboardSubPage], M3 Expressive's `MediumFlexibleTopAppBar`: a large title that
 * collapses to a small bar on scroll, with the channel badge, always visible, on the subtitle line.
 * With the translucent bars it is transparent on their band, which content scrolls under. The main
 * screens have their own ([SaltboardMainTopBar]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SaltboardTopAppBar(
    title: String,
    onBack: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    actions: @Composable RowScope.() -> Unit = {},
) = TranslucentTopBarContainer {
    MediumFlexibleTopAppBar(
        title = {
            // A heading, so TalkBack users can jump to the screen's title.
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
        },
        subtitle = { ChannelBadge() },
        navigationIcon = {
            IconButton(onClick = opening(onBack), shapes = saltboardIconButtonShapes()) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
        actions = actions,
        scrollBehavior = scrollBehavior,
        colors = if (LocalSaltboardLook.current.isTranslucentBars) {
            TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            )
        } else {
            TopAppBarDefaults.topAppBarColors()
        },
    )
}
