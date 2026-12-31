// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuite
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.translucent.LocalTranslucentBackdrop
import io.github.saltboard.core.ui.translucent.LocalTranslucentQuality
import io.github.saltboard.core.ui.translucent.TranslucentBackdrop
import io.github.saltboard.core.ui.translucent.rememberTranslucentQuality
import io.github.saltboard.core.ui.windowWidthDp
import io.github.saltboard.data.auth.AuthState
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.reset.AppReset
import io.github.saltboard.di.AppContainer
import io.github.saltboard.feature.activities.ActivityFilterMemory
import io.github.saltboard.feature.activities.ActivityFilterPersistence
import io.github.saltboard.feature.trends.TrendsPeriod
import kotlinx.coroutines.flow.first

/**
 * Root composable: the NavHost and, over it on the tabs, the M3E short navigation bar or wide rail
 * ([StandardShell]), or the floating tab bar when the experimental translucent bars look is on
 * ([TranslucentBarsShell]). Either way the tabs always stay in view, with their labels.
 * Login is shown whenever no key is stored (SessionManager.authState).
 *
 * A cold start opens the tab shown last, at its current period, with the stored length of Trends
 * and the stored Activities filter ([LaunchPolicy], docs/ux-period-navigation.md 6).
 *
 * [launchRoute], when signed in, is pushed once on top of that tab as if the user had opened
 * it there: the JVM screenshot renders (android/docs/qa-screenshots.md) open a detail screen
 * this way. Null in the app.
 */
@Composable
fun SaltboardApp(container: AppContainer, launchRoute: Any? = null) {
    val authState by container.session.authState.collectAsStateWithLifecycle()
    // The length Trends shows, and shows again after a tab switch or a recreation.
    val trendsLength = rememberSaveable { mutableStateOf(TrendsPeriod.Week) }
    val startTabName = rememberStartTabName(container.preferences, trendsLength)
    if (authState == AuthState.Unknown || startTabName == null) {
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
            showLoginAfterSignOut(container, navController, rootTab)
            trendsLength.value = TrendsPeriod.Week
        }
    }

    ResetEffect(container.reset, signedIn) { complete ->
        ActivityFilterMemory.clear()
        trendsLength.value = TrendsPeriod.Week
        if (complete) {
            navController.startOver(TodayRoute, rootTab)
            rootTabName = TopLevelDestination.Today.name
        }
    }

    LaunchedEffect(Unit) {
        launchRoute?.takeIf { signedIn }?.let { navController.navigate(it) }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTopLevel = backStackEntry?.destination?.topLevel()
    StoreTabEffect(container.preferences, currentTopLevel, trendsLength.value)
    // The tab the bar marks: on a pushed screen the one it was pushed on, for the bar that leaves
    // and returns; also after a rotation on that screen.
    var tabBelow by rememberSaveable { mutableStateOf(startTab.takeIf { signedIn }) }
    SideEffect { if (currentTopLevel != null) tabBelow = currentTopLevel }
    val barTab = currentTopLevel ?: tabBelow
    val barShown = backStackEntry?.let { currentTopLevel != null }

    // Tapping the selected tab again: each screen jumps to its current period, or scrolls to the
    // top.
    val reselects = remember { mutableStateMapOf<TopLevelDestination, Int>() }

    val onTab: (TopLevelDestination) -> Unit = { destination ->
        if (destination == currentTopLevel) {
            reselects[destination] = (reselects[destination] ?: 0) + 1
        } else {
            navController.navigateToTopLevel(destination, rootTab)
        }
    }
    // One NavHost, moved (not recreated) when the look changes at runtime, so the back stack and
    // screen state survive switching translucent bars on or off in Settings.
    val navHost =
        remember(navController) {
            movableContentOf {
                SaltboardNavHost(navController, startDestination, reselects, trendsLength)
            }
        }

    if (LocalSaltboardLook.current.isTranslucentBars) {
        TranslucentBarsShell(barShown, barTab, backStackEntry?.id, onTab) { navHost() }
    } else {
        StandardShell(barShown, barTab, onTab) { navHost() }
    }
}

/**
 * The name of the tab the app opens on; null until the stored state is read. The tab is saved with
 * the activity, so a recreation (rotation, process death) builds the same graph as the back stack
 * it restores; only a cold start reads the stored tab, and with it the stored length of Trends into
 * [trendsLength].
 */
@Composable
private fun rememberStartTabName(
    preferences: AppPreferences,
    trendsLength: MutableState<TrendsPeriod>,
): String? {
    var startTabName by rememberSaveable { mutableStateOf<String?>(null) }
    // The Activities filter is seeded once per process, before the first screen can read it.
    var filterRestored by remember { mutableStateOf(ActivityFilterMemory.restored) }
    LaunchedEffect(Unit) {
        if (!ActivityFilterMemory.restored) {
            val stored = ActivityFilterPersistence.decode(preferences.activitiesFilter.first())
            ActivityFilterMemory.restore(stored)
        }
        filterRestored = true
        if (startTabName == null) {
            val lastTab = preferences.lastTab.first()
            val length = preferences.trendsLength.first()
            trendsLength.value = LaunchPolicy.trendsLength(length, lastTab)
            startTabName = LaunchPolicy.startTab(lastTab).name
        }
    }
    return startTabName.takeIf { filterRestored }
}

/**
 * Stores the shown tab and the [length] of Trends for the next cold start; pushed screens and Login
 * ([tab] is null) keep the stored ones. The length goes first: a stored tab that names it
 * ([LaunchPolicy.startTab]) is overwritten only after it.
 */
@Composable
private fun StoreTabEffect(
    preferences: AppPreferences,
    tab: TopLevelDestination?,
    length: TrendsPeriod,
) {
    LaunchedEffect(tab, length) {
        if (tab == TopLevelDestination.Trends) preferences.setTrendsLength(length.name)
        LaunchPolicy.tabToStore(tab)?.let { preferences.setLastTab(it) }
    }
}

/**
 * Calls [onReset] once after a "Reset to defaults", which starts anew what the navigation holds; a
 * complete one leads to Today, where nothing leads back to Settings. The message about it comes
 * after that. A sign-out in the meantime has done all of it, and Login has nothing to say about it.
 */
@Composable
private fun ResetEffect(reset: AppReset, signedIn: Boolean, onReset: (complete: Boolean) -> Unit) {
    val outcome by reset.outcome.collectAsStateWithLifecycle()
    LaunchedEffect(outcome, signedIn) {
        val done = outcome?.takeUnless { it.applied && signedIn } ?: return@LaunchedEffect
        if (signedIn) {
            onReset(done.complete)
            reset.applied()
        } else {
            reset.messageShown(done)
        }
    }
}

/** Clears the signed-out account's navigation state and shows Login (once). */
private suspend fun showLoginAfterSignOut(
    container: AppContainer,
    navController: NavHostController,
    root: TopLevelDestination,
) {
    ActivityFilterMemory.clear()
    container.preferences.clearNavigationState()
    if (navController.currentDestination?.hasRoute(LoginRoute::class) != true) {
        navController.startOver(LoginRoute, root)
    }
}

/**
 * Opens [route] as the only screen, with nothing to go back to. The tabs that were left are
 * forgotten too: otherwise each would come back with the data its ViewModel still holds. [root]
 * is the tab the others are saved above ([navigateToTopLevel]), so it goes last.
 */
private fun NavHostController.startOver(route: Any, root: TopLevelDestination) {
    TopLevelDestination.entries.sortedBy { it == root }.forEach { clearBackStack(it.route) }
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

/**
 * The M3E navigation items, one per [TopLevelDestination]: each with its icon and its whole label
 * ([TabLabels]), which is also its name for TalkBack, Voice Access and Switch Access.
 */
@Composable
internal fun SaltboardNavigationItems(
    current: TopLevelDestination?,
    navigationType: NavigationSuiteType,
    onTab: (TopLevelDestination) -> Unit,
) {
    val tabs = TopLevelDestination.entries
    val tapTab = tabTap(current, onTab)
    val labelStyle =
        rememberTabLabelStyle(TabLabels.room(navigationType, windowWidthDp().dp, tabs.size))
    tabs.forEach { destination ->
        val selected = destination == current
        NavigationSuiteItem(
            selected = selected,
            onClick = { tapTab(destination) },
            icon = { TabIcon(destination, selected) },
            label = { TabLabel(stringResource(destination.label), labelStyle) },
            navigationSuiteType = navigationType,
        )
    }
}

/**
 * The M3E navigation: the short navigation bar on phones, the wide navigation rail on wider windows
 * (by the window size class).
 */
@Composable
private fun StandardShell(
    shown: Boolean?,
    tab: TopLevelDestination?,
    onTab: (TopLevelDestination) -> Unit,
    content: @Composable () -> Unit,
) {
    val type = NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfoV2())
    val asRail = type != NavigationSuiteType.ShortNavigationBarCompact &&
        type != NavigationSuiteType.ShortNavigationBarMedium
    TabBarShell(
        shown = shown,
        asRail = asRail,
        gap = 0.dp,
        bar = {
            if (tab != null) {
                NavigationSuite(type) { SaltboardNavigationItems(tab, type, onTab) }
            }
        },
        content = content,
    )
}

/**
 * Translucent bars (docs/translucent-bars.md): the tab bar floats over the screens as a translucent
 * capsule. Provides the backdrop that the screens record into and the chrome samples;
 * [currentEntryId] (the back stack's top entry) is the destination the tab bar samples.
 */
@Composable
private fun TranslucentBarsShell(
    shown: Boolean?,
    tab: TopLevelDestination?,
    currentEntryId: String?,
    onTab: (TopLevelDestination) -> Unit,
    content: @Composable () -> Unit,
) {
    val backdrop = remember { TranslucentBackdrop() }
    // The tab bar samples only the destination on top of the back stack, from the first frame of a
    // navigation on (the outgoing screen stays composed until its exit animation ends).
    SideEffect { backdrop.current = currentEntryId }
    CompositionLocalProvider(
        LocalTranslucentBackdrop provides backdrop,
        LocalTranslucentQuality provides rememberTranslucentQuality(),
    ) {
        val layout = rememberFloatingTabBarLayout()
        TabBarShell(
            shown = shown,
            asRail = false,
            gap = FloatingTabBarDefaults.TopGap,
            bar = { if (tab != null) FloatingTabBar(tab, layout, onSelect = onTab) },
            content = content,
        )
    }
}

internal fun NavDestination.topLevel(): TopLevelDestination? =
    TopLevelDestination.entries.firstOrNull { top ->
        hierarchy.any { it.hasRoute(top.route::class) }
    }

/** A tab root (Today, Trends, Activities, Me) rather than a screen pushed on a tab's stack. */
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
