// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/**
 * Data-source attribution (AGENTS.md "Product rules", docs/product.md "Attributed"):
 * "Data from Garmin [device model]", or "Data from Garmin" when the API gives no model. Shown in
 * plain text right under a screen's title, never only in a tooltip or footnote (Garmin API Brand
 * Guidelines). No Garmin logo, only the name.
 *
 * [viaConnectOnly] = the item was recorded by a non-Garmin device or entered by hand, so it is attributed to
 * Garmin Connect (where it came from) rather than to a Garmin device. [color] overrides the
 * `onSurfaceVariant` ink, e.g. on the fixed dark sea of the sport header card.
 */
@Composable
fun GarminSourceLabel(
    modifier: Modifier = Modifier,
    deviceModel: String? = null,
    viaConnectOnly: Boolean = false,
    color: Color = Color.Unspecified,
) {
    val ink = color.takeOrElse { MaterialTheme.colorScheme.onSurfaceVariant }
    val text = when {
        viaConnectOnly -> stringResource(R.string.source_garmin_connect)
        !deviceModel.isNullOrBlank() -> stringResource(R.string.source_garmin_device, deviceModel)
        else -> stringResource(R.string.source_garmin)
    }
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Icon(
            Icons.Outlined.Watch,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = ink,
        )
    }
}
