// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.BuildConfig
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLanguage
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.SurfScene
import io.github.saltboard.core.ui.art.SurfSceneVariant
import io.github.saltboard.core.ui.art.bleedHorizontally
import io.github.saltboard.core.ui.components.ClockFormatToggle
import io.github.saltboard.core.ui.components.SaltboardTopAppBar
import io.github.saltboard.core.ui.components.UnitSystemToggle
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.openInBrowser
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.LocalTranslucentChrome
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.di.saltboardViewModel
import kotlinx.coroutines.launch

/** Height of the Settings footer scene (docs/ux-art.md §2), without the space behind the bottom bars. */
private val SETTINGS_FOOTER_HEIGHT = 130.dp

/**
 * SETTINGS (product.md "Settings"): key note + create/replace key, units, language (the app
 * language; the AI note and the report link for translations only), appearance, updates, legal,
 * about, the hidden developer options (once on), log out. [onOpenLanguage] opens the language
 * picker, [onArrangeToday] the page that moves and hides the cards of Today,
 * [onOpenDeveloperOptions] the developer options; [appLanguage] is the app language the Language
 * section shows.
 * M3 Expressive segmented lists (design.md §12): each section is a group of
 * [SegmentedListItem]s, first and last rounded more, separated by [ListItemDefaults.SegmentedGap].
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenLanguage: () -> Unit,
    onArrangeToday: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    appLanguage: AppLanguage,
) {
    val viewModel =
        saltboardViewModel {
            SettingsViewModel(
                it.preferences,
                it.session,
                it.repository,
                it.updates,
                it.developerOptions,
            )
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clearedText = stringResource(R.string.settings_cache_cleared)
    val turnedOn = stringResource(R.string.dev_options_turned_on)
    val alreadyOn = stringResource(R.string.dev_options_already_on)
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
            val chromeBottom = LocalTranslucentChrome.current.bottom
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
                        ).withTranslucentChrome(),
                    ),
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
            ) {
                SectionTitle(stringResource(R.string.settings_section_key))
                SegmentedGroup {
                    SegmentedListItem(shapes = ListItemDefaults.segmentedShapes(0, 3)) {
                        Text(stringResource(R.string.settings_key_note))
                    }
                    SegmentedListItem(
                        onClick = { openInBrowser(context, SessionManager.CREATE_KEY_URL) },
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
                                    state.unitSystem,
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
                                    state.clockFormat,
                                    viewModel::setClockFormat,
                                    Modifier.fillMaxWidth(),
                                )
                            }
                        },
                    ) { Text(stringResource(R.string.settings_clock_format_item)) }
                }

                // The app language (docs/ux-i18n.md 1.1), the AI note and the link to report a
                // mistake (1), which names only the shipped language of the strings and the
                // version.
                val language = appLanguage
                val stringsTag = remember { AppLocale.stringsTag() }
                SectionTitle(stringResource(R.string.settings_section_language))
                LanguageGroup(
                    current = currentLanguageLabel(language),
                    canChoose = language.canChoose,
                    onOpenLanguage = onOpenLanguage,
                    onReport = {
                        openInBrowser(
                            context,
                            AboutLinks.translationMistakeUrl(
                                stringsTag,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.VERSION_CODE,
                            ),
                        )
                    },
                )

                SectionTitle(stringResource(R.string.settings_section_appearance))
                val appearanceItems = if (surfArt) 7 else 6
                SegmentedGroup {
                    // The whole row toggles, and TalkBack reads label + state as one switch.
                    SegmentedListItem(
                        checked = state.useDynamicColor,
                        onCheckedChange = { checked ->
                            haptics.performHapticFeedback(
                                if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                            )
                            viewModel.setUseDynamicColor(checked)
                        },
                        shapes = ListItemDefaults.segmentedShapes(0, appearanceItems),
                        trailingContent = {
                            Switch(checked = state.useDynamicColor, onCheckedChange = null)
                        },
                    ) { Text(stringResource(R.string.settings_dynamic_color)) }
                    ExperimentalSwitch(
                        title = R.string.settings_translucent_bars,
                        hint = R.string.settings_translucent_bars_hint,
                        checked = state.useTranslucentBars,
                        onCheckedChange = viewModel::setUseTranslucentBars,
                        index = 1,
                        count = appearanceItems,
                    )
                    ExperimentalSwitch(
                        title = R.string.settings_smooth_corners,
                        hint = R.string.settings_smooth_corners_hint,
                        checked = state.useSmoothCorners,
                        onCheckedChange = viewModel::setUseSmoothCorners,
                        index = 2,
                        count = appearanceItems,
                    )
                    // Background scenes and playful comparisons (docs/ux-art.md §4); the numbers always stay.
                    SegmentedListItem(
                        checked = surfArt,
                        onCheckedChange = { checked ->
                            haptics.performHapticFeedback(
                                if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                            )
                            viewModel.setSurfArt(checked)
                        },
                        shapes = ListItemDefaults.segmentedShapes(3, appearanceItems),
                        supportingContent = {
                            Text(stringResource(R.string.settings_surf_art_hint))
                        },
                        trailingContent = { Switch(checked = surfArt, onCheckedChange = null) },
                    ) { Text(stringResource(R.string.settings_surf_art)) }
                    // "Surf mode" (docs/ux-art.md §4), only with Surf art on.
                    if (surfArt) {
                        SegmentedListItem(
                            checked = state.surfMode,
                            onCheckedChange = { checked ->
                                val feedback = if (checked) {
                                    HapticFeedbackType.ToggleOn
                                } else {
                                    HapticFeedbackType.ToggleOff
                                }
                                haptics.performHapticFeedback(feedback)
                                viewModel.setSurfMode(checked)
                            },
                            shapes = ListItemDefaults.segmentedShapes(4, appearanceItems),
                            supportingContent = {
                                Text(stringResource(R.string.settings_surf_mode_hint))
                            },
                            trailingContent = {
                                Switch(checked = state.surfMode, onCheckedChange = null)
                            },
                        ) { Text(stringResource(R.string.surf_mode)) }
                    }
                    SegmentedListItem(
                        onClick = onArrangeToday,
                        shapes = ListItemDefaults.segmentedShapes(
                            appearanceItems - 2,
                            appearanceItems,
                        ),
                        supportingContent = {
                            Text(stringResource(R.string.arrange_settings_hint))
                        },
                        trailingContent = {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                            )
                        },
                    ) { Text(stringResource(R.string.arrange_title)) }
                    // "Show weight" (product.md §3 Settings): off hides every weigh-in in the app.
                    SegmentedListItem(
                        checked = state.showWeight,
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
                        trailingContent = {
                            Switch(checked = state.showWeight, onCheckedChange = null)
                        },
                    ) { Text(stringResource(R.string.settings_show_weight)) }
                }

                // Optional update check (ADR 0011, 0012), only on builds distributed through
                // GitHub; hidden in dev builds, which never check for updates.
                if (viewModel.updateCheckAvailable) {
                    SectionTitle(stringResource(R.string.settings_section_updates))
                    UpdateCheckGroup(state.updateCheckMode, viewModel::setUpdateCheckMode)
                }

                SectionTitle(stringResource(R.string.settings_section_legal))
                LegalGroup(
                    // The Garmin Connect app when installed, otherwise the website.
                    onOpenConnect = { openGarminConnectApp(context, preferStore = false) },
                    onOpenLicenses = onOpenLicenses,
                )

                SectionTitle(stringResource(R.string.settings_section_about))
                AboutGroup(
                    onVersionTap = {
                        versionTapMessage(viewModel.tapVersion(), turnedOn, alreadyOn)
                            ?.let { scope.launch { snackbar.showSnackbar(it) } }
                    },
                    onClearCache = {
                        viewModel.clearCache { scope.launch { snackbar.showSnackbar(clearedText) } }
                    },
                )

                // Hidden until the version is tapped 7 times (#224, docs/developer-options.md).
                DeveloperOptionsSection(state.developerOptions, onOpenDeveloperOptions)

                OutlinedButton(
                    onClick = { confirmSignOut = true },
                    shapes = saltboardButtonShapes(),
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
                // "The end of the beach" (docs/ux-art.md §2): tonal, full-bleed, under the last
                // item. With the translucent bars it also fills the space behind the bottom bars
                // ([chromeBottom]); the column then adds no padding.
                if (surfArt) {
                    SurfScene(
                        SurfSceneVariant.Footer,
                        Modifier
                            .bleedHorizontally(SaltboardSpacing.gutter)
                            .layout { measurable, constraints ->
                                // Reports 130 dp but draws [chromeBottom] further, over the
                                // column's chrome padding.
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
                TextButton(
                    onClick = {
                        confirmSignOut = false
                        viewModel.signOut()
                    },
                    shapes = saltboardButtonShapes(),
                ) { Text(stringResource(R.string.settings_log_out)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmSignOut = false },
                    shapes = saltboardButtonShapes(),
                ) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/**
 * The switch of an experimental appearance option ("Translucent bars", docs/translucent-bars.md;
 * "Smooth corners", design.md §2.3): the [title] string, the [hint] below it, item [index] of a
 * segmented group of [count]; the option applies at once, without a restart.
 */
@Composable
internal fun ExperimentalSwitch(
    @StringRes title: Int,
    @StringRes hint: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int,
    count: Int,
) {
    val haptics = LocalHapticFeedback.current
    SegmentedListItem(
        checked = checked,
        onCheckedChange = { on ->
            haptics.performHapticFeedback(
                if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
            )
            onCheckedChange(on)
        },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        supportingContent = { Text(stringResource(hint)) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    ) { Text(stringResource(title)) }
}

/** One segmented list group: items 2 dp apart (M3 Expressive spacing between segments). */
@Composable
internal fun SegmentedGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        content = content,
    )
}

/** The snackbar text after a tap on the version: [turnedOn], [alreadyOn] or none. */
private fun versionTapMessage(tap: VersionTap, turnedOn: String, alreadyOn: String): String? =
    when (tap) {
        VersionTap.TurnedOn -> turnedOn
        VersionTap.AlreadyOn -> alreadyOn
        VersionTap.Counted -> null
    }

/** The title of a Settings section, a heading for TalkBack. */
@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = SaltboardSpacing.xs).semantics { heading() },
    )
}
