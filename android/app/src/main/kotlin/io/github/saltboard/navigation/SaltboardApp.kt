// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.rememberAccessibilityToolEnabled
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.translucent.LocalTranslucentBackdrop
import io.github.saltboard.core.ui.translucent.LocalTranslucentBottomBarClearance
import io.github.saltboard.core.ui.translucent.LocalTranslucentQuality
import io.github.saltboard.core.ui.translucent.TabBarMinimizer
import io.github.saltboard.core.ui.translucent.TranslucentBackdrop
import io.github.saltboard.core.ui.translucent.rememberTranslucentQuality
import io.github.saltboard.core.ui.windowWidthDp
import io.github.saltboard.data.auth.AuthState
import io.github.saltboard.di.AppContainer
import io.github.saltboard.feature.activities.ActivityFilterMemory
import io.github.saltboard.feature.activities.ActivityFilterPersistence
import kotlinx.coroutines.flow.first

/**
 * Root composable: M3E short navigation bar / wide rail (only on top-level tabs) + the NavHost, or the floating
 * floating tab bar when the experimental translucent bars look is on ([TranslucentBarsShell]).
 * Login is shown whenever no key is stored (SessionManager.authState).
 *
 * A cold start opens the tab shown last, at its current period, with the stored Activities filter
 * ([LaunchPolicy], docs/ux-period-navigation.md 6).
 *
 * [launchRoute], when signed in, is pushed once on top of that tab as if the user had opened
 * it there: the JVM screenshot renders (android/docs/qa-screenshots.md) open a detail screen
 * this way. Null in the app.
 */
@Composable
fun SaltboardApp(container: AppContainer, launchRoute: Any? = null) {
    val authState by container.session.authState.collectAsStateWithLifecycle()
    // The launch tab is saved with the activity, so a recreation (rotation, process death) builds
    // the same graph as the back stack it restores; only a cold start reads the stored tab.
    var startTabName by rememberSaveable { mutableStateOf<String?>(null) }
    // The Activities filter is seeded once per process, before the first screen can read it.
    var filterRestored by remember { mutableStateOf(ActivityFilterMemory.restored) }
    LaunchedEffect(Unit) {
        val prefs = container.preferences
        if (!ActivityFilterMemory.restored) {
            val stored = ActivityFilterPersistence.decode(prefs.activitiesFilter.first())
            ActivityFilterMemory.restore(stored)
        }
        filterRestored = true
        if (startTabName == null) startTabName = LaunchPolicy.startTab(prefs.lastTab.first()).name
    }
    if (authState == AuthState.Unknown || startTabName == null || !filterRestored) {
        // DataStore not read yet (a few ms); the window background shows.
        Box(Modifier.fillMaxSize())
        return
    }

    val navController = rememberNavController()
    val signedIn = authState == AuthState.SignedIn
    val startTab = LaunchPolicy.startTab(startTabName)
    val startDestination: Any = remember { if (signedIn) startTab.route else LoginRoute }
    // Root of the tab back stack: the tab the app opened on; Today after a sign-in (Login opens
    // Today).
    var rootTabName by rememberSaveable {
        mutableStateOf(if (signedIn) startTab.name else TopLevelDestination.Today.name)
    }
    val rootTab = LaunchPolicy.startTab(rootTabName)

    LaunchedEffect(authState) {
        if (authState == AuthState.SignedOut) {
            // The next account starts on Today with no filter (it names this user's sports).
            rootTabName = TopLevelDestination.Today.name
            showLoginAfterSignOut(container, navController)
        }
    }

    LaunchedEffect(Unit) {
        launchRoute?.takeIf { signedIn }?.let { navController.navigate(it) }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTopLevel = backStackEntry?.destination?.topLevel()
    // Remember the tab for the next cold start; pushed screens and Login keep the stored one.
    LaunchedEffect(currentTopLevel) {
        LaunchPolicy.tabToStore(currentTopLevel)?.let { container.preferences.setLastTab(it) }
    }
    // M3E navigation from the window size class: the short navigation bar on phones, the wide navigation rail on
    // wider windows; none on detail screens.
    val navigationType = navigationTypeFor(currentTopLevel, currentWindowAdaptiveInfo())

    // Tapping the selected tab again: each screen jumps to its current period, or scrolls to the top.
    val reselects = remember { mutableStateMapOf<TopLevelDestination, Int>() }

    val onTab: (TopLevelDestination) -> Unit = { destination ->
        if (destination == currentTopLevel) {
            reselects[destination] = (reselects[destination] ?: 0) + 1
        } else {
            navController.navigateToTopLevel(destination, rootTab)
        }
    }
    // One NavHost, moved (not recreated) when the look changes at runtime, so the back stack and screen state
    // survive switching translucent bars on or off in Settings.
    val navHost =
        remember(navController) {
            movableContentOf { SaltboardNavHost(navController, startDestination, reselects) }
        }

    if (LocalSaltboardLook.current.isTranslucentBars) {
        TranslucentBarsShell(
            currentTopLevel = currentTopLevel,
            currentEntryId = backStackEntry?.id,
            onTab = onTab,
        ) { navHost() }
        return
    }

    NavigationSuiteScaffold(
        navigationItems = { SaltboardNavigationItems(currentTopLevel, navigationType, onTab) },
        navigationSuiteType = navigationType,
    ) {
        navHost()
    }
}

/** Clears the signed-out account's navigation state and shows Login (once). */
private suspend fun showLoginAfterSignOut(
    container: AppContainer,
    navController: NavHostController,
) {
    ActivityFilterMemory.clear()
    container.preferences.clearNavigationState()
    if (navController.currentDestination?.hasRoute(LoginRoute::class) != true) {
        navController.navigate(LoginRoute) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }
}

/** The navigation bar or rail for [topLevel]'s window, or none on a pushed screen. */
private fun navigationTypeFor(
    topLevel: TopLevelDestination?,
    adaptiveInfo: WindowAdaptiveInfo,
): NavigationSuiteType = if (topLevel == null) {
    NavigationSuiteType.None
} else {
    NavigationSuiteScaffoldDefaults.navigationSuiteType(adaptiveInfo)
}

/**
 * The M3E navigation items, one per [TopLevelDestination]. On narrow phones and at large fonts
 * (android/docs/design.md §4.1, [CompactLayout.showNavLabel]) only the [current] tab keeps its
 * label; the others are icons named for TalkBack by their content description. A label never
 * shows cut ([NavBarLabel]).
 */
@Composable
internal fun SaltboardNavigationItems(
    current: TopLevelDestination?,
    navigationType: NavigationSuiteType,
    onTab: (TopLevelDestination) -> Unit,
) {
    val widthDp = windowWidthDp()
    val fontScale = currentFontScale()
    val tabCount = TopLevelDestination.entries.size
    TopLevelDestination.entries.forEach { destination ->
        val selected = destination == current
        val label = stringResource(destination.label)
        val showLabel = CompactLayout.showNavLabel(selected, widthDp, fontScale, tabCount)
        NavigationSuiteItem(
            selected = selected,
            onClick = { onTab(destination) },
            icon = {
                Icon(
                    if (selected) destination.selectedIcon else destination.icon,
                    contentDescription = if (showLabel) null else label,
                )
            },
            label = if (showLabel) {
                { NavBarLabel(label) }
            } else {
                null
            },
            navigationSuiteType = navigationType,
        )
    }
}

/**
 * A label of the M3E navigation bar, in the item's label style and colour, on one line. A label
 * too long for its tab (a long word at a large font, such as "Aujourd’hui" or "アクティビティ" at
 * 200 % on a 360 dp phone, #247) shrinks step by step until it fits, never below the style's size
 * at 100 % font, so it is not cut; an ellipsis is left only as the last resort.
 */
@Composable
private fun NavBarLabel(text: String) {
    val style = LocalTextStyle.current
    val color = style.color.takeOrElse { LocalContentColor.current }
    // The item's label style (M3 `labelMedium`): sizes in sp.
    val max = style.fontSize
    BasicText(
        text = text,
        style = style.copy(color = color),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(
            minFontSize = (max.value / currentFontScale().coerceAtLeast(1f)).sp,
            maxFontSize = max,
        ),
    )
}

/**
 * Translucent bars shell (docs/translucent-bars.md): content fills the window and the tab bar
 * floats over it as a translucent capsule; it minimises while reading on and expands when scrolling
 * back (never while TalkBack, Switch Access or another accessibility tool is on,
 * [rememberAccessibilityToolEnabled]). Detail screens hide it. Provides the backdrop that the
 * screens record into and the chrome samples; [currentEntryId] (the back stack's top entry) is the
 * destination the tab bar samples.
 */
@Composable
private fun TranslucentBarsShell(
    currentTopLevel: TopLevelDestination?,
    currentEntryId: String?,
    onTab: (TopLevelDestination) -> Unit,
    content: @Composable () -> Unit,
) {
    val backdrop = remember { TranslucentBackdrop() }
    // The tab bar samples only the destination on top of the back stack, from the first frame of a
    // navigation on (the outgoing screen stays composed until its exit animation ends).
    SideEffect { backdrop.current = currentEntryId }
    val quality = rememberTranslucentQuality()
    val accessibilityTool = rememberAccessibilityToolEnabled()
    val density = LocalDensity.current
    val minimizer = remember(density) { TabBarMinimizer(with(density) { 32.dp.toPx() }) }
    var minimized by remember { mutableStateOf(false) }
    val minimizeOnScroll = remember(minimizer) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                minimizer.onScroll(consumed.y)?.let { minimized = it }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(currentTopLevel) {
        minimizer.reset()
        minimized = false
    }
    val showBar = currentTopLevel != null
    val clearance = if (showBar) FloatingTabBarDefaults.Clearance else 0.dp
    val motion = MaterialTheme.motionScheme
    CompositionLocalProvider(
        LocalTranslucentBackdrop provides backdrop,
        LocalTranslucentQuality provides quality,
        LocalTranslucentBottomBarClearance provides clearance,
    ) {
        Box(Modifier.fillMaxSize().nestedScroll(minimizeOnScroll)) {
            content()
            AnimatedVisibility(
                visible = showBar,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter =
                    fadeIn(motion.defaultEffectsSpec()) +
                        slideInVertically(motion.defaultSpatialSpec()) { it / 2 },
                exit =
                    fadeOut(motion.defaultEffectsSpec()) +
                        slideOutVertically(motion.defaultSpatialSpec()) { it / 2 },
            ) {
                FloatingTabBar(
                    current = currentTopLevel,
                    minimized = minimized && !accessibilityTool,
                    onSelect = onTab,
                    onExpand = {
                        minimizer.reset()
                        minimized = false
                    },
                )
            }
        }
    }
}

internal fun NavDestination.topLevel(): TopLevelDestination? =
    TopLevelDestination.entries.firstOrNull { top ->
        hierarchy.any { it.hasRoute(top.route::class) }
    }

/** A tab root (Today, Week, Month, Activities) rather than a screen pushed on a tab's stack. */
internal fun NavDestination.isTopLevel(): Boolean =
    topLevel() != null || hasRoute(LoginRoute::class)

/**
 * Switch tabs keeping one back stack per tab; [root] (the tab the app opened on, [LaunchPolicy])
 * is the root of the tab stack, so Back from another tab returns to it.
 */
private fun NavHostController.navigateToTopLevel(
    destination: TopLevelDestination,
    root: TopLevelDestination,
) {
    navigate(destination.route) {
        popUpTo(root.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
