// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.BuildConfig
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.ClockFormatToggle
import io.github.saltboard.core.ui.components.SaltboardTopAppBar
import io.github.saltboard.core.ui.components.UnitSystemToggle
import io.github.saltboard.core.ui.glass.LocalGlassChrome
import io.github.saltboard.core.ui.glass.SaltboardScreenContent
import io.github.saltboard.core.ui.glass.saltboardScaffoldInsets
import io.github.saltboard.core.ui.glass.withGlassChrome
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.openEmail
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.openInBrowser
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.vibe.LocalSurfArt
import io.github.saltboard.core.ui.vibe.SurfScene
import io.github.saltboard.core.ui.vibe.SurfSceneVariant
import io.github.saltboard.core.ui.vibe.bleedHorizontally
import io.github.saltboard.data.network.GarminEndpoints
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Height of the Settings footer scene (docs/ux-art.md §2), without the space behind the bottom bars. */
private val SETTINGS_FOOTER_HEIGHT = 130.dp

private const val RELEASES_URL = "https://github.com/saltboard/saltboard/releases"

/**
 * SETTINGS (product.md "Settings"): key note + create/replace key, units, language (translations
 * only), appearance, updates, legal, about, log out.
 * M3 Expressive segmented lists (design.md §12): each section is a group of
 * [SegmentedListItem]s, first and last rounded more, separated by [ListItemDefaults.SegmentedGap].
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenLicenses: () -> Unit) {
    val viewModel =
        saltboardViewModel {
            SettingsViewModel(it.preferences, it.session, it.repository, it.updates)
        }
    val dynamicColor by viewModel.useDynamicColor.collectAsStateWithLifecycle()
    val floatingBar by viewModel.useFloatingBar.collectAsStateWithLifecycle()
    val surfArt by viewModel.surfArt.collectAsStateWithLifecycle()
    val showWeight by viewModel.showWeight.collectAsStateWithLifecycle()
    val surfMode by viewModel.surfMode.collectAsStateWithLifecycle()
    val units by viewModel.unitSystem.collectAsStateWithLifecycle()
    val clockFormat by viewModel.clockFormat.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clearedText = stringResource(R.string.settings_cache_cleared)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val openIcon: @Composable () -> Unit = {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardTopAppBar(
                title = stringResource(R.string.settings_title),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            val surfArt = LocalSurfArt.current
            val chromeBottom = LocalGlassChrome.current.bottom
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    // With "Surf art" the footer scene runs to the bottom edge, so the column has no bottom padding.
                    .padding(
                        PaddingValues(
                            start = SaltboardSpacing.gutter,
                            top = SaltboardSpacing.gutter,
                            end = SaltboardSpacing.gutter,
                            bottom = if (surfArt) 0.dp else SaltboardSpacing.gutter,
                        ).withGlassChrome(),
                    ),
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
            ) {
                SectionTitle(stringResource(R.string.settings_section_key))
                SegmentedGroup {
                    SegmentedListItem(shapes = ListItemDefaults.segmentedShapes(0, 3)) {
                        Text(stringResource(R.string.settings_key_note))
                    }
                    SegmentedListItem(
                        onClick = { openInBrowser(context, GarminEndpoints.CREATE_KEY_URL) },
                        shapes = ListItemDefaults.segmentedShapes(1, 3),
                        trailingContent = openIcon,
                    ) { Text(stringResource(R.string.login_create_key)) }
                    SegmentedListItem(
                        // Replacing the key wipes it: confirm first (same dialog as Log out).
                        onClick = { confirmSignOut = true },
                        shapes = ListItemDefaults.segmentedShapes(2, 3),
                        supportingContent = {
                            Text(stringResource(R.string.settings_replace_key_hint))
                        },
                    ) { Text(stringResource(R.string.settings_replace_key)) }
                }

                // Applied at once on every screen (LocalUnitSystem), no restart (docs/ux-units.md 3).
                SectionTitle(stringResource(R.string.units_title))
                SegmentedGroup {
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(0, 2),
                        supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s)) {
                                Text(stringResource(R.string.settings_units_hint))
                                UnitSystemToggle(
                                    units,
                                    viewModel::setUnitSystem,
                                    Modifier.fillMaxWidth(),
                                )
                            }
                        },
                    ) { Text(stringResource(R.string.settings_units_item)) }
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(1, 2),
                        supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s)) {
                                Text(stringResource(R.string.settings_clock_format_hint))
                                ClockFormatToggle(
                                    clockFormat,
                                    viewModel::setClockFormat,
                                    Modifier.fillMaxWidth(),
                                )
                            }
                        },
                    ) { Text(stringResource(R.string.settings_clock_format_item)) }
                }

                // Only when the strings are a translation (docs/ux-i18n.md 1): the AI note and the
                // link to report a mistake, which names only the shipped language and the version.
                val translationTag = remember { AppLocale.translationTag() }
                if (translationTag != null) {
                    SectionTitle(stringResource(R.string.settings_section_language))
                    TranslationGroup(
                        machineMade = booleanResource(R.bool.translation_machine_made),
                        onReport = {
                            openInBrowser(
                                context,
                                AboutLinks.translationMistakeUrl(
                                    translationTag,
                                    BuildConfig.VERSION_NAME,
                                    BuildConfig.VERSION_CODE,
                                ),
                            )
                        },
                    )
                }

                SectionTitle(stringResource(R.string.settings_section_appearance))
                val appearanceItems = if (surfArt) 5 else 4
                SegmentedGroup {
                    // The whole row toggles, and TalkBack reads label + state as one switch.
                    SegmentedListItem(
                        checked = dynamicColor,
                        onCheckedChange = { checked ->
                            haptics.performHapticFeedback(
                                if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                            )
                            viewModel.setUseDynamicColor(checked)
                        },
                        shapes = ListItemDefaults.segmentedShapes(0, appearanceItems),
                        trailingContent = {
                            Switch(checked = dynamicColor, onCheckedChange = null)
                        },
                    ) { Text(stringResource(R.string.settings_dynamic_color)) }
                    // Experimental look (docs/floating-bar.md); applied at once, no restart.
                    SegmentedListItem(
                        checked = floatingBar,
                        onCheckedChange = { checked ->
                            haptics.performHapticFeedback(
                                if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                            )
                            viewModel.setUseFloatingBar(checked)
                        },
                        shapes = ListItemDefaults.segmentedShapes(1, appearanceItems),
                        supportingContent = {
                            Text(stringResource(R.string.settings_floating_bar_hint))
                        },
                        trailingContent = { Switch(checked = floatingBar, onCheckedChange = null) },
                    ) { Text(stringResource(R.string.settings_floating_bar)) }
                    // Background scenes and playful comparisons (docs/ux-art.md §4); the numbers always stay.
                    SegmentedListItem(
                        checked = surfArt,
                        onCheckedChange = { checked ->
                            haptics.performHapticFeedback(
                                if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                            )
                            viewModel.setSurfArt(checked)
                        },
                        shapes = ListItemDefaults.segmentedShapes(2, appearanceItems),
                        supportingContent = {
                            Text(stringResource(R.string.settings_surf_art_hint))
                        },
                        trailingContent = { Switch(checked = surfArt, onCheckedChange = null) },
                    ) { Text(stringResource(R.string.settings_surf_art)) }
                    // "Surf mode" (docs/ux-art.md §4), only with Surf art on.
                    if (surfArt) {
                        SegmentedListItem(
                            checked = surfMode,
                            onCheckedChange = { checked ->
                                val feedback = if (checked) {
                                    HapticFeedbackType.ToggleOn
                                } else {
                                    HapticFeedbackType.ToggleOff
                                }
                                haptics.performHapticFeedback(feedback)
                                viewModel.setSurfMode(checked)
                            },
                            shapes = ListItemDefaults.segmentedShapes(3, appearanceItems),
                            supportingContent = {
                                Text(stringResource(R.string.settings_surf_mode_hint))
                            },
                            trailingContent = {
                                Switch(checked = surfMode, onCheckedChange = null)
                            },
                        ) { Text(stringResource(R.string.surf_mode)) }
                    }
                    // "Show weight" (ux-snapshot-tab.md §1.4): off hides every weigh-in in the app.
                    SegmentedListItem(
                        checked = showWeight,
                        onCheckedChange = { checked ->
                            val feedback = if (checked) {
                                HapticFeedbackType.ToggleOn
                            } else {
                                HapticFeedbackType.ToggleOff
                            }
                            haptics.performHapticFeedback(feedback)
                            viewModel.setShowWeight(checked)
                        },
                        shapes = ListItemDefaults.segmentedShapes(
                            appearanceItems - 1,
                            appearanceItems,
                        ),
                        supportingContent = {
                            Text(stringResource(R.string.settings_show_weight_hint))
                        },
                        trailingContent = { Switch(checked = showWeight, onCheckedChange = null) },
                    ) { Text(stringResource(R.string.settings_show_weight)) }
                }

                // Optional update check (ADR 0011, 0012), only on builds distributed through
                // GitHub; hidden in dev builds, which never check for updates.
                if (viewModel.updateCheckAvailable) {
                    val updateMode by viewModel.updateCheckMode.collectAsStateWithLifecycle()
                    SectionTitle(stringResource(R.string.settings_section_updates))
                    UpdateCheckGroup(updateMode, viewModel::setUpdateCheckMode)
                }

                // Disclaimer, data source, privacy and trademarks
                // (AGENTS.md "Product rules", PRIVACY.md, docs/health.md).
                SectionTitle(stringResource(R.string.settings_section_legal))
                SegmentedGroup {
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(0, 6),
                        supportingContent = {
                            Text(stringResource(R.string.settings_unofficial_text))
                        },
                    ) { Text(stringResource(R.string.settings_unofficial_title)) }
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(1, 6),
                        supportingContent = { Text(stringResource(R.string.settings_source_text)) },
                    ) { Text(stringResource(R.string.settings_source_title)) }
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(2, 6),
                        supportingContent = {
                            Text(stringResource(R.string.settings_privacy_text))
                        },
                    ) { Text(stringResource(R.string.settings_privacy_title)) }
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(3, 6),
                        supportingContent = {
                            Text(stringResource(R.string.settings_trademarks_text))
                        },
                    ) { Text(stringResource(R.string.settings_trademarks_title)) }
                    SegmentedListItem(
                        // The Garmin Connect app when installed, otherwise the website.
                        onClick = { openGarminConnectApp(context, preferStore = false) },
                        shapes = ListItemDefaults.segmentedShapes(4, 6),
                        trailingContent = openIcon,
                    ) { Text(stringResource(R.string.settings_open_connect)) }
                    SegmentedListItem(
                        onClick = onOpenLicenses,
                        shapes = ListItemDefaults.segmentedShapes(5, 6),
                        supportingContent = {
                            Text(stringResource(R.string.settings_licenses_hint))
                        },
                        trailingContent = {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                            )
                        },
                    ) { Text(stringResource(R.string.settings_licenses)) }
                }

                SectionTitle(stringResource(R.string.settings_section_about))
                SegmentedGroup {
                    // CI build time (UTC in BuildConfig), shown in the phone's time zone.
                    val builtAt = Instant.ofEpochMilli(BuildConfig.BUILD_TIME_MILLIS)
                    val built = Format.buildTime(builtAt, ZoneId.systemDefault(), is24HourClock())
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(0, 7),
                        supportingContent = {
                            Text(
                                stringResource(R.string.settings_build, built, BuildConfig.GIT_SHA),
                            )
                        },
                    ) {
                        Text(
                            stringResource(
                                R.string.settings_version,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.VERSION_CODE,
                            ),
                        )
                    }
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(1, 7),
                    ) { Text(stringResource(R.string.settings_made_by, AboutLinks.AUTHOR_NAME)) }
                    SegmentedListItem(
                        onClick = { openInBrowser(context, AboutLinks.CONTRIBUTORS_URL) },
                        shapes = ListItemDefaults.segmentedShapes(2, 7),
                        trailingContent = openIcon,
                    ) { Text(stringResource(R.string.settings_contributors)) }
                    SegmentedListItem(
                        onClick = { openInBrowser(context, AboutLinks.CONTACT_URL) },
                        shapes = ListItemDefaults.segmentedShapes(3, 7),
                        trailingContent = openIcon,
                    ) { Text(stringResource(R.string.settings_contact)) }
                    SegmentedListItem(
                        onClick = { openEmail(context, AboutLinks.CONTACT_EMAIL) },
                        shapes = ListItemDefaults.segmentedShapes(4, 7),
                        trailingContent = openIcon,
                    ) { Text(stringResource(R.string.settings_email)) }
                    SegmentedListItem(
                        onClick = { openInBrowser(context, RELEASES_URL) },
                        shapes = ListItemDefaults.segmentedShapes(5, 7),
                        trailingContent = openIcon,
                    ) { Text(stringResource(R.string.settings_releases)) }
                    SegmentedListItem(
                        onClick = {
                            viewModel.clearCache {
                                scope.launch { snackbar.showSnackbar(clearedText) }
                            }
                        },
                        shapes = ListItemDefaults.segmentedShapes(6, 7),
                    ) { Text(stringResource(R.string.settings_clear_cache)) }
                }

                OutlinedButton(
                    onClick = { confirmSignOut = true },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text(stringResource(R.string.settings_log_out)) }
                Text(
                    stringResource(R.string.settings_footer),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                // "The end of the beach" (docs/ux-art.md §2): tonal, full-bleed, under the last item. With the
                // floating bar it also fills the space behind the bottom bars ([chromeBottom]); the column then adds no padding.
                if (surfArt) {
                    SurfScene(
                        SurfSceneVariant.Footer,
                        Modifier
                            .bleedHorizontally(SaltboardSpacing.gutter)
                            .layout { measurable, constraints ->
                                // Reports 130 dp but draws [chromeBottom] further, over the column's glass padding.
                                val extra = chromeBottom.roundToPx()
                                val placeable = measurable.measure(constraints)
                                layout(
                                    placeable.width,
                                    (placeable.height - extra).coerceAtLeast(0),
                                ) {
                                    placeable.place(0, 0)
                                }
                            }
                            .height(SETTINGS_FOOTER_HEIGHT + chromeBottom),
                    )
                }
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.settings_log_out_title)) },
            text = { Text(stringResource(R.string.settings_log_out_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    viewModel.signOut()
                }) { Text(stringResource(R.string.settings_log_out)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** One segmented list group: items 2 dp apart (M3 Expressive spacing between segments). */
@Composable
private fun SegmentedGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        content = content,
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = SaltboardSpacing.xs).semantics { heading() },
    )
}
