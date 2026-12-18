// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.devoptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.SecureWindowEffect
import io.github.saltboard.core.ui.components.SaltboardTopAppBar
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import io.github.saltboard.data.devlog.NetworkLogEntry
import io.github.saltboard.di.saltboardViewModel
import kotlinx.coroutines.launch

/**
 * The network log of the developer options (#224): newest first, each row with its status as an
 * icon and a word; a row opens the entry in full; "Copy all" puts every row on the clipboard
 * (masked, marked sensitive), "Clear" empties the log. The window is `FLAG_SECURE` while it shows.
 */
@Composable
fun NetworkLogScreen(onBack: () -> Unit, onOpenEntry: (Long) -> Unit) {
    val viewModel = saltboardViewModel { NetworkLogViewModel(it.developerOptions) }
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.dev_log_title)
    val copied = stringResource(R.string.dev_log_copied)
    val cleared = stringResource(R.string.dev_log_cleared)
    SecureWindowEffect()
    NetworkLogScreenContent(
        entries = entries,
        snackbar = snackbar,
        onBack = onBack,
        onOpenEntry = onOpenEntry,
        onCopyAll = {
            copyLogToClipboard(context, label, viewModel.copyText(entries))
            scope.launch { snackbar.showSnackbar(copied) }
        },
        onClear = {
            viewModel.clear()
            scope.launch { snackbar.showSnackbar(cleared) }
        },
    )
}

/** The stateless network log for [entries] (newest first). */
@Composable
fun NetworkLogScreenContent(
    entries: List<NetworkLogEntry>,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onCopyAll: () -> Unit,
    onClear: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardTopAppBar(
                title = stringResource(R.string.dev_log_title),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
                extraActions = {
                    if (entries.isNotEmpty()) {
                        IconButton(onClick = onCopyAll, shapes = saltboardIconButtonShapes()) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.dev_log_copy_all),
                            )
                        }
                        IconButton(onClick = onClear, shapes = saltboardIconButtonShapes()) {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                contentDescription = stringResource(R.string.dev_log_clear),
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(SaltboardSpacing.gutter).withTranslucentChrome(),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                if (entries.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.dev_log_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                    NetworkLogRow(entry, index, entries.size) { onOpenEntry(entry.id) }
                }
            }
        }
    }
}
