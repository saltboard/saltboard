// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/**
 * "Add a weigh-in in Garmin Connect" (docs/ux-snapshot-tab.md §1.2 Weight, §2): a quiet text
 * button with a trailing open-in-new icon (it leaves Saltboard) and the supporting text "In Garmin
 * Connect: Health stats › Weight." Shown when there is no weigh-in or the latest is out of date;
 * neutral, never a reminder. Saltboard is read-only, so the weigh-in is added in Garmin Connect.
 *
 * @param onClick opens Garmin Connect.
 * @param enabled false in a skeleton: laid out only, never focused or tapped.
 */
@Composable
fun AddWeighInHint(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
        TextButton(
            onClick = onClick,
            enabled = enabled,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.heightIn(min = SaltboardSizes.minTouchTarget),
        ) {
            Text(stringResource(R.string.snapshot_weight_hint_button))
            Spacer(Modifier.width(SaltboardSpacing.xs))
            // Decorative: the label says where the button goes.
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            stringResource(R.string.snapshot_weight_hint_text),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SaltboardSpacing.s),
        )
    }
}
