// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import io.github.saltboard.R
import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.legal.OpenSourceNotices
import io.github.saltboard.core.legal.OssComponent
import io.github.saltboard.core.legal.OssLicense
import io.github.saltboard.core.ui.components.SaltboardTopAppBar
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.haptics.linkOut
import io.github.saltboard.core.ui.openInBrowser
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.SidewaysScroll
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Open-source licences (Settings → Data and privacy): the third-party components the app ships or
 * shows ([OpenSourceNotices]), as M3 Expressive segmented lists like Settings. A component whose licence text ships
 * in the app opens [LicenseTextScreen]; the others open their licence page in the browser.
 */
@Composable
fun LicensesScreen(onBack: () -> Unit, onOpenLicense: (OssLicense) -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardTopAppBar(
                title = stringResource(R.string.licenses_title),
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
                Text(
                    stringResource(R.string.licenses_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LicenseSection(
                    stringResource(R.string.licenses_libraries),
                    OpenSourceNotices.libraries,
                    onOpenLicense,
                )
                LicenseSection(
                    stringResource(R.string.licenses_map_data),
                    OpenSourceNotices.mapData,
                    onOpenLicense,
                )
                LicenseSection(
                    stringResource(R.string.licenses_data_tables),
                    OpenSourceNotices.dataTables,
                    onOpenLicense,
                )
            }
        }
    }
}

@Composable
private fun LicenseSection(
    title: String,
    components: List<OssComponent>,
    onOpen: (OssLicense) -> Unit,
) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = SaltboardSpacing.xs).semantics { heading() },
    )
    LicenseGroup {
        components.forEachIndexed { index, component ->
            val license = component.license
            SegmentedListItem(
                onClick = if (license.asset != null) {
                    { onOpen(license) }
                } else {
                    linkOut { openInBrowser(it, license.url) }
                },
                shapes = ListItemDefaults.segmentedShapes(index, components.size),
                supportingContent = {
                    Text("${component.description}\n${license.title}")
                },
                trailingContent = {
                    Icon(
                        if (license.asset != null) {
                            Icons.AutoMirrored.Filled.KeyboardArrowRight
                        } else {
                            Icons.AutoMirrored.Filled.OpenInNew
                        },
                        contentDescription = null,
                    )
                },
            ) { Text(component.name) }
        }
    }
}

@Composable
private fun LicenseGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        content = content,
    )
}

/** Full text of one licence, read from `assets/licenses/`. */
@Composable
fun LicenseTextScreen(license: OssLicense, onBack: () -> Unit) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val text by produceState<String?>(initialValue = null, license) {
        value = license.asset?.let { asset ->
            suspendRunCatching {
                withContext(Dispatchers.IO) {
                    context.assets.open(asset).bufferedReader().use { it.readText() }
                }
            }.getOrNull()
        }
    }
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardTopAppBar(
                title = license.title,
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
                OutlinedButton(
                    onClick = linkOut { openInBrowser(it, license.url) },
                    shapes = saltboardButtonShapes(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    Text(
                        stringResource(R.string.licenses_open_website),
                        modifier = Modifier.padding(start = SaltboardSpacing.xs),
                    )
                }
                text?.let { LicenseBody(it) }
            }
        }
    }
}

/** Test tag of the licence text in [LicenseTextScreen]. */
internal const val LICENSE_BODY_TAG = "license-body"

/**
 * A licence text: pre-formatted English plain text, so it keeps its line breaks and scrolls
 * sideways for long lines. It is laid out left to right and left-aligned in every app language
 * (#257); in Arabic the bidi algorithm would otherwise right-align it and move punctuation to the
 * wrong end of the line, while the screen around it stays mirrored.
 */
@Composable
internal fun LicenseBody(text: String, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        SidewaysScroll {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    textDirection = TextDirection.Ltr,
                    textAlign = TextAlign.Start,
                ),
                modifier = modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag(LICENSE_BODY_TAG),
            )
        }
    }
}
