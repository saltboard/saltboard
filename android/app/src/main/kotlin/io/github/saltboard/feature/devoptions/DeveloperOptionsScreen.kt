// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.devoptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.SaltboardTopAppBar
import io.github.saltboard.core.ui.components.SwitchListItem
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import io.github.saltboard.di.saltboardViewModel

/**
 * Developer options (#224, docs/developer-options.md), pushed from Settings once the version has
 * been tapped 7 times: the switch that turns them off again (and closes this screen), "Extended
 * logs" with its health-data warning, and the way to the network log.
 */
@Composable
fun DeveloperOptionsScreen(onBack: () -> Unit, onOpenLog: () -> Unit) {
    val viewModel = saltboardViewModel { DeveloperOptionsViewModel(it.developerOptions) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    DeveloperOptionsScreenContent(
        state = state,
        onBack = onBack,
        onTurnOff = {
            viewModel.setEnabled(false)
            onBack()
        },
        onExtendedChange = viewModel::setExtended,
        onOpenLog = onOpenLog,
    )
}

/** The stateless Developer options screen for [state]. */
@Composable
fun DeveloperOptionsScreenContent(
    state: DeveloperOptionsUiState,
    onBack: () -> Unit,
    onTurnOff: () -> Unit,
    onExtendedChange: (Boolean) -> Unit,
    onOpenLog: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardTopAppBar(
                title = stringResource(R.string.dev_options_title),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        SaltboardScreenContent(padding) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(PaddingValues(SaltboardSpacing.gutter).withTranslucentChrome()),
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    SwitchListItem(
                        title = R.string.dev_options_switch,
                        hint = R.string.dev_options_switch_hint,
                        checked = state.enabled,
                        onCheckedChange = { on -> if (!on) onTurnOff() },
                        index = 0,
                        count = OPTION_ROWS,
                    )
                    SwitchListItem(
                        title = R.string.dev_log_extended,
                        hint = R.string.dev_log_extended_hint,
                        checked = state.extended,
                        onCheckedChange = onExtendedChange,
                        index = 1,
                        count = OPTION_ROWS,
                    )
                    SegmentedListItem(
                        onClick = onOpenLog,
                        shapes = ListItemDefaults.segmentedShapes(2, OPTION_ROWS),
                        supportingContent = { Text(stringResource(R.string.dev_log_open_hint)) },
                        trailingContent = {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                            )
                        },
                    ) { Text(stringResource(R.string.dev_log_title)) }
                }
                ExtendedWarning()
                Text(
                    stringResource(R.string.dev_log_privacy_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The warning that extended logs hold personal health data: an icon and the text, read as one
 * statement; always shown, so it is read before the switch is turned on.
 */
@Composable
private fun ExtendedWarning() {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Filled.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
        )
        Text(
            stringResource(R.string.dev_log_extended_warning),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Rows of the options group: the switch, extended logs, the network log. */
private const val OPTION_ROWS = 3
