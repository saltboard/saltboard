// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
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
import io.github.saltboard.core.ui.components.PageRow
import io.github.saltboard.core.ui.components.SaltboardSubPage
import io.github.saltboard.core.ui.components.SegmentedGroup
import io.github.saltboard.core.ui.components.SubPageColumn
import io.github.saltboard.core.ui.components.SwitchListItem
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.haptics.linkOut
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.openInBrowser
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.LocalTranslucentChrome
import io.github.saltboard.di.saltboardViewModel
import kotlinx.coroutines.launch

/**
 * Height of the Settings footer scene (docs/ux-art.md §2), without the space behind the bottom
 * bars.
 */
private val SETTINGS_FOOTER_HEIGHT = 130.dp

/**
 * SETTINGS (product.md "Settings"): key note + create/replace key and the profile picture, units,
 * language (the app language; the AI note and the report link for translations only), appearance,
 * updates, legal, about, clearing saved data and the reset to defaults, the hidden developer
 * options (once on), log out. [onOpenLanguage] opens the language picker, [onArrangeToday] the page
 * that moves and hides the cards of Today, [onOpenDeveloperOptions] the developer options;
 * [appLanguage] is the app language the Language section shows. Each section is a [SegmentedGroup].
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
                it.reset,
                it.updates,
                it.developerOptions,
                it.profilePicture,
            )
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resetOutcome by viewModel.resetOutcome.collectAsStateWithLifecycle()
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clearedText = stringResource(R.string.settings_cache_cleared)
    val notComplete = stringResource(R.string.settings_not_complete)
    val turnedOn = stringResource(R.string.dev_options_turned_on)
    val alreadyOn = stringResource(R.string.dev_options_already_on)
    val surfArt = LocalSurfArt.current
    // A complete reset leads to Today, which says so.
    ResetMessage(
        resetOutcome?.takeUnless { it.complete },
        snackbar,
        mayShow = viewModel::mayShowResetMessage,
        onShown = viewModel::resetMessageShown,
    )

    SaltboardSubPage(stringResource(R.string.settings_title), onBack, snackbar) {
        // With "Surf art" the footer scene runs to the bottom edge.
        SubPageColumn(bottom = if (surfArt) 0.dp else SaltboardSpacing.gutter) {
            SectionTitle(stringResource(R.string.settings_section_key))
            AccountGroup(
                showPicture = state.showProfilePicture,
                onShowPicture = viewModel::setShowProfilePicture,
                // Replacing the key wipes it: confirm first (same dialog as Log out).
                onReplaceKey = { confirmSignOut = true },
            )

            // Applied at once on every screen (LocalUnitSystem), no restart (docs/ux-units.md 3).
            SectionTitle(stringResource(R.string.units_title))
            SegmentedGroup {
                row { UnitsRow(state.unitSystem, viewModel::setUnitSystem, it) }
                row { ClockFormatRow(state.clockFormat, viewModel::setClockFormat, it) }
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
                onReport = linkOut {
                    openInBrowser(
                        it,
                        AboutLinks.translationMistakeUrl(
                            stringsTag,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE,
                        ),
                    )
                },
            )

            SectionTitle(stringResource(R.string.settings_section_appearance))
            AppearanceGroup(state, viewModel, surfArt, onArrangeToday)

            // Optional update check (ADR 0011, 0012), only on builds distributed through
            // GitHub; hidden in dev builds, which never check for updates.
            if (viewModel.updateCheckAvailable) {
                SectionTitle(stringResource(R.string.settings_section_updates))
                UpdateCheckGroup(state.updateCheckMode, viewModel::setUpdateCheckMode)
            }

            SectionTitle(stringResource(R.string.settings_section_legal))
            LegalGroup(
                // The Garmin Connect app when installed, otherwise the website.
                onOpenConnect = linkOut { openGarminConnectApp(it, preferStore = false) },
                onOpenLicenses = onOpenLicenses,
            )

            SectionTitle(stringResource(R.string.settings_section_about))
            AboutGroup(
                onVersionTap = {
                    versionTapMessage(viewModel.tapVersion(), turnedOn, alreadyOn)
                        ?.let { scope.launch { snackbar.showSnackbar(it) } }
                },
                onClearCache = {
                    viewModel.clearCache { complete ->
                        val text = if (complete) clearedText else notComplete
                        scope.launch { snackbar.showSnackbar(text) }
                    }
                },
                onReset = { confirmReset = true },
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
            if (surfArt) FooterScene()
        }
    }

    if (confirmReset) {
        ResetDialog(
            weightHidden = !state.showWeight,
            onReset = {
                confirmReset = false
                viewModel.resetToDefaults()
            },
            onDismiss = { confirmReset = false },
        )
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
 * Settings → Appearance: how the app looks and what it shows. "Surf mode" (docs/ux-art.md §4) is
 * there only with [surfArt], the background scenes and playful comparisons, on; the numbers always
 * stay.
 */
@Composable
private fun AppearanceGroup(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    surfArt: Boolean,
    onArrangeToday: () -> Unit,
) = SegmentedGroup {
    row { shapes -> ThemeRow(state.theme, viewModel::setTheme, shapes) }
    row { shapes -> ColorStyleRow(state.colorStyle, viewModel::setColorStyle, shapes) }
    row { shapes ->
        SwitchListItem(
            title = R.string.settings_dynamic_color,
            hint = R.string.settings_dynamic_color_hint,
            checked = state.useDynamicColor,
            onCheckedChange = viewModel::setUseDynamicColor,
            shapes = shapes,
        )
    }
    row { shapes ->
        SwitchListItem(
            title = R.string.settings_translucent_bars,
            hint = R.string.settings_translucent_bars_hint,
            checked = state.useTranslucentBars,
            onCheckedChange = viewModel::setUseTranslucentBars,
            shapes = shapes,
        )
    }
    row { shapes ->
        SwitchListItem(
            title = R.string.settings_smooth_corners,
            hint = R.string.settings_smooth_corners_hint,
            checked = state.useSmoothCorners,
            onCheckedChange = viewModel::setUseSmoothCorners,
            shapes = shapes,
        )
    }
    row { shapes ->
        SwitchListItem(
            title = R.string.settings_surf_art,
            hint = R.string.settings_surf_art_hint,
            checked = surfArt,
            onCheckedChange = viewModel::setSurfArt,
            shapes = shapes,
        )
    }
    if (surfArt) {
        row { shapes ->
            SwitchListItem(
                title = R.string.surf_mode,
                hint = R.string.settings_surf_mode_hint,
                checked = state.surfMode,
                onCheckedChange = viewModel::setSurfMode,
                shapes = shapes,
            )
        }
    }
    row { shapes ->
        PageRow(R.string.arrange_title, R.string.arrange_settings_hint, shapes, onArrangeToday)
    }
    // "Show weight" (product.md §3 Settings): off hides every weigh-in in the app.
    row { shapes ->
        SwitchListItem(
            title = R.string.settings_show_weight,
            hint = R.string.settings_show_weight_hint,
            checked = state.showWeight,
            onCheckedChange = viewModel::setShowWeight,
            shapes = shapes,
        )
    }
}

/**
 * "The end of the beach" (docs/ux-art.md §2): tonal, full-bleed, under the last item. With the
 * translucent bars it also fills the space behind the bottom bars: it reports its own height but
 * draws further, over the column's chrome padding.
 */
@Composable
private fun FooterScene() {
    val chromeBottom = LocalTranslucentChrome.current.bottom
    SurfScene(
        SurfSceneVariant.Footer,
        Modifier
            .bleedHorizontally(SaltboardSpacing.gutter)
            .layout { measurable, constraints ->
                val extra = chromeBottom.roundToPx()
                val placeable = measurable.measure(constraints)
                layout(placeable.width, (placeable.height - extra).coerceAtLeast(0)) {
                    placeable.place(0, 0)
                }
            }
            .height(SETTINGS_FOOTER_HEIGHT + chromeBottom),
    )
}

/** A row of text: its [title] and [hint] are one statement, which TalkBack reads together. */
@Composable
internal fun TextRow(@StringRes title: Int, @StringRes hint: Int, shapes: ListItemShapes) =
    SegmentedListItem(
        shapes = shapes,
        modifier = Modifier.semantics(mergeDescendants = true) {},
        supportingContent = { Text(stringResource(hint)) },
    ) { Text(stringResource(title)) }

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
