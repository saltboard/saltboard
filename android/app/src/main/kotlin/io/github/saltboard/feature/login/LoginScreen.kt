// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.login

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.LocalClockFormat
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.SecureWindowEffect
import io.github.saltboard.core.ui.art.SurfEntrance
import io.github.saltboard.core.ui.art.SurfScene
import io.github.saltboard.core.ui.art.SurfSceneVariant
import io.github.saltboard.core.ui.art.fitPalm
import io.github.saltboard.core.ui.art.loginPalmHeight
import io.github.saltboard.core.ui.art.rememberSurfEntrance
import io.github.saltboard.core.ui.art.sheetOffsetDp
import io.github.saltboard.core.ui.components.ChannelBadge
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.theme.SaltboardShape
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.di.saltboardViewModel

/**
 * Login: wires [LoginViewModel] to the stateless [LoginScreenContent]; after signing in it says
 * when the clipboard was cleared and calls [onSignedIn].
 */
@Composable
fun LoginScreen(onSignedIn: () -> Unit) {
    val context = LocalContext.current
    val viewModel = saltboardViewModel {
        LoginViewModel(
            it.session,
            AndroidKeyClipboard(context),
            it.outings,
            saveUnitSystem = it.preferences::setUnitSystem,
            saveClockFormat = it.preferences::setClockFormat,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val clearedText = stringResource(R.string.login_clipboard_cleared)

    LaunchedEffect(state.signedIn) {
        if (state.signedIn) {
            if (state.clipboardCleared) {
                Toast.makeText(
                    context,
                    clearedText,
                    Toast.LENGTH_SHORT,
                ).show()
            }
            onSignedIn()
        }
    }

    val removedText = stringResource(R.string.login_joined_removed)
    val notRemovedText = stringResource(R.string.settings_not_complete)
    LaunchedEffect(state.joinedRemoved) {
        state.joinedRemoved?.let { removed ->
            val text = if (removed) removedText else notRemovedText
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            viewModel.joinedRemovalShown()
        }
    }

    LoginScreenContent(
        state = state,
        onKeyChange = viewModel::onKeyChange,
        onPaste = viewModel::pasteFromClipboard,
        onSignIn = viewModel::signIn,
        onUnitSystem = viewModel::setUnitSystem,
        onClockFormat = viewModel::setClockFormat,
        onRemoveJoined = viewModel::removeJoinedSessions,
    )
}

/**
 * Login from [state], without a ViewModel (previews and Compose tests) (docs/ux-art.md §5): a
 * full-bleed sunset scene with the app icon, wordmark and tagline in its text-safe zone, and the
 * form on a `surface` sheet below. With the keyboard open the scene collapses to a 250 dp header;
 * in landscape or from 600 dp wide the scene and the form are two panes. One entrance animation,
 * none with "Remove animations". The units and time toggles show [LocalUnitSystem] and
 * [LocalClockFormat] and report a tap to [onUnitSystem] and [onClockFormat]. [onRemoveJoined] is
 * called once the person has confirmed that joined sessions that were set aside go.
 *
 * Security (PRIVACY.md, docs/ux-art.md §5.4): the window is `FLAG_SECURE` while Login is shown,
 * the key field asks the keyboard not to learn it, and after signing in the clipboard is cleared if
 * it still holds the key.
 */
@Composable
fun LoginScreenContent(
    state: LoginUiState,
    onKeyChange: (String) -> Unit,
    onPaste: () -> Unit,
    onSignIn: () -> Unit,
    onUnitSystem: (UnitSystem) -> Unit,
    onClockFormat: (ClockFormat) -> Unit,
    onRemoveJoined: () -> Unit,
) {
    SecureWindowEffect()
    val entrance = rememberSurfEntrance()
    val form: @Composable ColumnScope.() -> Unit = {
        LoginForm(
            state,
            onKeyChange,
            onPaste,
            onSignIn,
            onUnitSystem,
            onClockFormat,
            onRemoveJoined,
        )
    }
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= TWO_PANE_MIN_WIDTH || maxWidth > maxHeight) {
                TwoPaneLogin(entrance, form)
            } else {
                CompactLogin(maxHeight, entrance, form)
            }
        }
    }
}

/** From this width (or in landscape) Login uses two panes (ux-art.md §5.3). */
private val TWO_PANE_MIN_WIDTH = 600.dp

/** How far the scene runs under the sheet, so its rounded corners show sea, not a gap. */
private val SHEET_OVERLAP = 32.dp

/** Height of the collapsed header while the keyboard is open (5.2). */
private val KEYBOARD_HEADER_HEIGHT = 250.dp

/** Share of the screen height above the sheet (5.1). */
private const val HEADER_FRACTION = 0.52f

/** Widest form in the two-pane layout. */
private val FORM_MAX_WIDTH = 480.dp

/**
 * Compact phone layout: scene behind a header of 52 % of [screenHeight] (250 dp with the keyboard
 * open, animated with the spatial spec), the sheet below. The sheet moves up with the keyboard, so
 * the field and Sign in stay visible.
 */
@Composable
private fun CompactLogin(
    screenHeight: Dp,
    entrance: SurfEntrance,
    form: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val motion = MaterialTheme.motionScheme
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val collapse by animateFloatAsState(
        if (imeVisible) 1f else 0f,
        motion.defaultSpatialSpec(),
        label = "collapse",
    )
    val minHeader = lerp(screenHeight * HEADER_FRACTION, KEYBOARD_HEADER_HEIGHT, collapse)
    var headerPx by remember { mutableIntStateOf(0) }
    var textBottomPx by remember { mutableFloatStateOf(0f) }
    val header = maxOf(minHeader, with(density) { headerPx.toDp() })
    val sceneHeight = header + SHEET_OVERLAP

    val full = SurfSceneVariant.Login
    val compact = SurfSceneVariant.LoginCompact
    val horizon = full.horizon + (compact.horizon - full.horizon) * collapse
    val horizonDp = sceneHeight.value * horizon
    val textBottomDp = with(density) { textBottomPx.toDp() }.value
    val palm = loginPalmHeight(full.palmDp, horizonDp, textBottomDp) * (1f - collapse) +
        fitPalm(compact.palmDp, horizonDp) * collapse

    Box(Modifier.fillMaxSize()) {
        SurfScene(
            full,
            Modifier.fillMaxWidth().height(sceneHeight),
            horizon = horizon,
            palmHeight = palm.dp,
            entrance = entrance,
        )
        Column(Modifier.fillMaxSize().imePadding()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeader)
                    .onSizeChanged { if (!imeVisible) headerPx = it.height else headerPx = 0 }
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(
                        start = SaltboardSpacing.l,
                        end = SaltboardSpacing.l,
                        top = SaltboardSpacing.l,
                        bottom = SaltboardSpacing.l,
                    ),
            ) {
                LoginHeader(compact = imeVisible, onTextBottom = { textBottomPx = it })
            }
            LoginSheet(entrance, Modifier.fillMaxWidth().weight(1f), form)
        }
    }
}

/**
 * Landscape / wide layout: the scene fills the leading pane (text-safe zone at its top), the form
 * the trailing one.
 */
@Composable
private fun TwoPaneLogin(entrance: SurfEntrance, form: @Composable ColumnScope.() -> Unit) {
    val density = LocalDensity.current
    var textBottomPx by remember { mutableFloatStateOf(0f) }
    Row(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val horizonDp = maxHeight.value * SurfSceneVariant.Login.horizon
            val textBottomDp = with(density) { textBottomPx.toDp() }.value
            SurfScene(
                SurfSceneVariant.Login,
                Modifier.fillMaxSize(),
                palmHeight = loginPalmHeight(
                    SurfSceneVariant.Login.palmDp,
                    horizonDp,
                    textBottomDp,
                ).dp,
                entrance = entrance,
            )
            Box(
                Modifier
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(SaltboardSpacing.l),
            ) {
                LoginHeader(compact = false, onTextBottom = { textBottomPx = it })
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .imePadding()
                .graphicsLayer {
                    translationY = entrance.sheetOffsetDp().dp.toPx()
                    alpha = entrance.sheetAlpha
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .widthIn(max = FORM_MAX_WIDTH)
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(SaltboardSpacing.l),
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
                content = form,
            )
        }
    }
}

/**
 * The `surface` sheet with 32 dp top corners (`extraLargeIncreased`); it slides up 24 dp and fades
 * in once.
 */
@Composable
private fun LoginSheet(
    entrance: SurfEntrance,
    modifier: Modifier,
    form: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.extraLargeIncreased.copy(
        bottomStart = CornerSize(0.dp),
        bottomEnd = CornerSize(0.dp),
    )
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.graphicsLayer {
            translationY = entrance.sheetOffsetDp().dp.toPx()
            alpha = entrance.sheetAlpha
        },
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(
                    start = SaltboardSpacing.l,
                    end = SaltboardSpacing.l,
                    top = SaltboardSpacing.xl,
                    bottom = SaltboardSpacing.l,
                ),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
            content = form,
        )
    }
}

/**
 * Scene ink for the text-safe zone (5.1): fixed colours with ≥ 7:1 on every sky stop, not
 * `onSurface`.
 */
private val WORDMARK_INK_LIGHT = Color(0xFF0B3550)
private val WORDMARK_INK_DARK = Color(0xFFF2F7F8)
private val TAGLINE_INK_LIGHT = Color(0xFF2E4A5C)
private val TAGLINE_INK_DARK = Color(0xFFC9D9E2)

/**
 * Icon, wordmark (a heading, auto-sized down to `headlineLarge` at large font scales) and tagline
 * on the sky; with [compact] (keyboard open) a 48 dp icon and the wordmark in `headlineMedium`,
 * cross-faded with the effects spec. [onTextBottom] reports the tagline's bottom (px, in the root)
 * for the palm's 24 dp rule.
 */
@Composable
private fun LoginHeader(compact: Boolean, onTextBottom: (Float) -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val ink = if (dark) WORDMARK_INK_DARK else WORDMARK_INK_LIGHT
    val tagInk = if (dark) TAGLINE_INK_DARK else TAGLINE_INK_LIGHT
    val motion = MaterialTheme.motionScheme
    val typography = MaterialTheme.typography
    AnimatedContent(
        targetState = compact,
        transitionSpec = {
            fadeIn(motion.defaultEffectsSpec()) togetherWith
                fadeOut(motion.defaultEffectsSpec())
        },
        label = "loginHeader",
    ) { isCompact ->
        if (isCompact) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            ) {
                AppIcon(48.dp)
                Text(
                    stringResource(R.string.app_wordmark),
                    style = typography.headlineMedium,
                    color = ink,
                    maxLines = 1,
                    modifier = Modifier.semantics { heading() },
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.m)) {
                AppIcon(72.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
                ) {
                    val style = typography.displayMediumEmphasized
                    BasicText(
                        stringResource(R.string.app_wordmark),
                        style = style.copy(color = ink),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = typography.headlineLarge.fontSize,
                            maxFontSize = style.fontSize,
                        ),
                        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                    )
                    ChannelBadge()
                }
                Text(
                    stringResource(R.string.login_tagline),
                    style = typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = tagInk,
                    modifier = Modifier.onGloballyPositioned {
                        onTextBottom(it.boundsInRoot().bottom)
                    },
                )
            }
        }
    }
}

/** The adaptive launcher icon's layers (vectors) in an M3E Cookie9 container. */
@Composable
private fun AppIcon(size: Dp) {
    Box(Modifier.size(size).clip(saltboardShape(SaltboardShape.Cookie9))) {
        Image(
            painterResource(R.drawable.ic_launcher_background),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
