// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.saltboardSheetContainerColor
import io.github.saltboard.core.ui.translucent.saltboardSheetShape

/**
 * ⓘ next to "No new estimate since ‹date›" (docs/ux-fitness-metrics.md sections 2.1 and 3), on
 * the Fitness card and the VO2max detail hero: a sheet says which activities update VO2max. It
 * is its own TalkBack button ("Why VO2max is not updating"), never inside a clickable tile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Vo2StaleInfoButton(modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.fitness_vo2_stale_why)
    IconButton(
        onClick = { open = true },
        modifier = modifier,
        shapes = IconButtonDefaults.shapes(),
    ) {
        Icon(Icons.Outlined.Info, contentDescription = title)
    }
    if (!open) return
    ModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = saltboardSheetShape(),
        containerColor = saltboardSheetContainerColor(),
    ) {
        Column(
            Modifier.padding(horizontal = SaltboardSpacing.l).padding(bottom = SaltboardSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.fitness_vo2_info),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
