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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import io.github.saltboard.data.devlog.NetworkLogEntry.Body
import io.github.saltboard.data.devlog.NetworkLogEntry.Kind
import io.github.saltboard.data.devlog.NetworkLogLevel
import io.github.saltboard.di.saltboardViewModel
import kotlinx.coroutines.launch

/**
 * One network log entry in full (#224): status, request, and at the extended level Garmin's
 * answer; "Copy" puts this entry on the clipboard (masked, marked sensitive). Goes back when the
 * entry is gone (cleared, or the app was restarted: the log does not survive the process). The
 * window is `FLAG_SECURE` while it shows.
 */
@Composable
fun NetworkLogEntryScreen(entryId: Long, onBack: () -> Unit) {
    val viewModel = saltboardViewModel { NetworkLogViewModel(it.developerOptions) }
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val entry = entries.firstOrNull { it.id == entryId }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.dev_log_entry_title)
    val copied = stringResource(R.string.dev_log_copied)
    SecureWindowEffect()
    if (entry == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    NetworkLogEntryScreenContent(
        entry = entry,
        snackbar = snackbar,
        onBack = onBack,
        onCopy = {
            copyLogToClipboard(context, label, viewModel.copyText(listOf(entry)))
            scope.launch { snackbar.showSnackbar(copied) }
        },
    )
}

/** The stateless entry screen for [entry]. */
@Composable
fun NetworkLogEntryScreenContent(
    entry: NetworkLogEntry,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onCopy: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardTopAppBar(
                title = stringResource(R.string.dev_log_entry_title),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
                extraActions = {
                    IconButton(onClick = onCopy, shapes = saltboardIconButtonShapes()) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.dev_log_copy),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(PaddingValues(SaltboardSpacing.gutter).withTranslucentChrome()),
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
            ) {
                EntryStatus(entry)
                Text(headline(entry), style = technicalStyle(MaterialTheme.typography.bodyLarge))
                if (entry.kind != Kind.Request) {
                    Text(entry.target, style = technicalStyle())
                }
                if (entry.kind == Kind.Request) EntryBody(entry)
            }
        }
    }
}

/** The status icon in its colour with the status line, read as one statement. */
@Composable
private fun EntryStatus(entry: NetworkLogEntry) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(entry.outcome.icon, contentDescription = null, tint = entry.outcome.color())
        Text(statusLine(entry), style = MaterialTheme.typography.titleMedium)
    }
}

/** Garmin's answer: the body at the extended level, or why there is none. */
@Composable
private fun EntryBody(entry: NetworkLogEntry) {
    Text(
        stringResource(R.string.dev_log_response),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
    val note = when (val body = entry.body) {
        Body.None -> if (entry.level == NetworkLogLevel.Basic) R.string.dev_log_body_basic else null

        Body.Hidden -> R.string.dev_log_body_hidden

        is Body.Binary -> R.string.dev_log_body_binary

        is Body.Text -> when {
            body.value.isEmpty() -> R.string.dev_log_body_empty
            body.truncated -> R.string.dev_log_body_truncated
            else -> null
        }
    }
    note?.let {
        Text(
            stringResource(it),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    (entry.body as? Body.Text)?.value?.takeIf { it.isNotEmpty() }?.let {
        Text(it, style = technicalStyle(MaterialTheme.typography.bodySmall))
    }
}
