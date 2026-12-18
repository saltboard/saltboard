// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.github.saltboard.core.legal.OssLicense
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.LocalAppContainer
import io.github.saltboard.core.ui.art.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.components.LocalSaltboardSharedTransitionScope
import io.github.saltboard.core.ui.components.LocalSaltboardSharedTransitionsEnabled
import io.github.saltboard.core.ui.components.activityContainerKey
import io.github.saltboard.core.ui.components.saltboardSharedContainer
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.translucent.LocalTranslucentBackdrop
import io.github.saltboard.core.ui.translucent.LocalTranslucentBottomBarClearance
import io.github.saltboard.core.ui.translucent.LocalTranslucentQuality
import io.github.saltboard.core.ui.translucent.TabBarMinimizer
import io.github.saltboard.core.ui.translucent.TranslucentBackdrop
import io.github.saltboard.core.ui.translucent.rememberTouchExplorationEnabled
import io.github.saltboard.core.ui.translucent.rememberTranslucentQuality
import io.github.saltboard.core.ui.windowWidthDp
import io.github.saltboard.data.auth.AuthState
import io.github.saltboard.di.AppContainer
import io.github.saltboard.feature.activities.ActivitiesScreen
import io.github.saltboard.feature.activities.ActivityFilter
import io.github.saltboard.feature.activities.ActivityFilterMemory
import io.github.saltboard.feature.activities.ActivityFilterPersistence
import io.github.saltboard.feature.activitydetail.ActivityDetailScreen
import io.github.saltboard.feature.login.LoginScreen
import io.github.saltboard.feature.metricdetail.MetricDetailScreen
import io.github.saltboard.feature.settings.LanguagePickerScreen
import io.github.saltboard.feature.settings.LicenseTextScreen
import io.github.saltboard.feature.settings.LicensesScreen
import io.github.saltboard.feature.settings.SettingsScreen
import io.github.saltboard.feature.share.ShareScreen
import io.github.saltboard.feature.today.TodayScreen
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.feature.trends.TrendsScreen
import io.github.saltboard.feature.update.updateBannerSlot
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
 * label; the others are icons named for TalkBack by their content description.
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
                { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            } else {
                null
            },
            navigationSuiteType = navigationType,
        )
    }
}

/**
 * Translucent bars shell (docs/translucent-bars.md): content fills the window and the tab bar
 * floats over it as a translucent capsule; it minimises while reading on and expands when scrolling
 * back (never while TalkBack is on). Detail screens hide it. Provides the backdrop that the screens
 * record into and the chrome samples; [currentEntryId] (the back stack's top entry) is the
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
    val touchExploration = rememberTouchExplorationEnabled()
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
                    minimized = minimized && !touchExploration,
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

private fun NavDestination.topLevel(): TopLevelDestination? =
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

/**
 * The NavHost inside a `SharedTransitionLayout` (container transforms), with the expressive
 * push / pop transitions and the M3 predictive-back card for pushed screens ([PredictiveBackController]).
 */
@Composable
private fun SaltboardNavHost(
    navController: NavHostController,
    startDestination: Any,
    reselects: Map<TopLevelDestination, Int>,
) {
    val openMetric: (DetailMetric, LocalDate, DetailRange) -> Unit = { metric, date, range ->
        navController.navigate(MetricDetailRoute(metric.name, date.toString(), range.name))
    }
    val openActivities: (ActivityGroup, DateRange) -> Unit = { group, range ->
        navController.navigate(
            FilteredActivitiesRoute(
                group.name,
                range.start.toString(),
                range.endInclusive.toString(),
            ),
        )
    }
    // Motion from the expressive motion scheme: pushed screens slide in a quarter width and fade;
    // switching tabs only fades; an activity row grows into its detail screen (container transform), so
    // those two only cross-fade and leave the movement to the shared bounds.
    val motion = MaterialTheme.motionScheme
    val slide = motion.defaultSpatialSpec<IntOffset>()
    val fade = motion.defaultEffectsSpec<Float>()
    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabSwitch(): Boolean =
        initialState.destination.topLevel() != null && targetState.destination.topLevel() != null
    fun AnimatedContentTransitionScope<NavBackStackEntry>.containerTransform(): Boolean {
        val from = initialState.destination
        val to = targetState.destination
        return (to.hasRoute(ActivityDetailRoute::class) && !from.hasRoute(ShareRoute::class)) ||
            (from.hasRoute(ActivityDetailRoute::class) && !to.hasRoute(ShareRoute::class))
    }

    // Predictive back (design.md §2.4): the NavHost handles the gesture; the controller observes it and the
    // destination frames draw the M3 card. Off with "Remove animations" (the pop then just happens).
    val controller = remember { PredictiveBackController() }
    val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    val customBack = dispatcher != null && rememberAnimatorDurationScale() != 0f
    LaunchedEffect(dispatcher, customBack, controller) {
        if (dispatcher == null || !customBack) return@LaunchedEffect
        var settle: Job? = null
        try {
            dispatcher.transitionState.collect { state ->
                if (state is NavigationEventTransitionState.InProgress) {
                    if (state.direction == NavigationEventTransitionState.TRANSITIONING_BACK) {
                        if (settle?.isActive == true) {
                            settle?.cancel()
                            controller.reset()
                        }
                        controller.onGesture(state.latestEvent, navController)
                    }
                } else {
                    settle = launch { controller.onIdle(navController, motion) }
                }
            }
        } finally {
            withContext(NonCancellable) { controller.reset() }
        }
    }

    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSaltboardSharedTransitionScope provides this,
            LocalSaltboardSharedTransitionsEnabled provides !controller.active,
        ) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                // The strip a parallax-shifted screen beneath the back card leaves free shows the surface.
                modifier = Modifier.background(MaterialTheme.colorScheme.surface),
                enterTransition = {
                    when {
                        tabSwitch() || containerTransform() -> fadeIn(fade)
                        else -> slideInHorizontally(slide) { it / 4 } + fadeIn(fade)
                    }
                },
                exitTransition = {
                    when {
                        tabSwitch() || containerTransform() -> fadeOut(fade)
                        else -> slideOutHorizontally(slide) { -it / 4 } + fadeOut(fade)
                    }
                },
                popEnterTransition = {
                    when {
                        tabSwitch() || containerTransform() -> fadeIn(fade)
                        else -> slideInHorizontally(slide) { -it / 4 } + fadeIn(fade)
                    }
                },
                popExitTransition = {
                    when {
                        tabSwitch() || containerTransform() -> fadeOut(fade)
                        else -> slideOutHorizontally(slide) { it / 4 } + fadeOut(fade)
                    }
                },
                // Pushed screens: the previous screen stays put beneath and the outgoing one is kept as is;
                // SaltboardDestinationFrame draws the card. Tabs cross-fade with the gesture.
                predictivePopEnterTransition = { _ ->
                    when {
                        tabSwitch() -> fadeIn(fade)
                        customBack -> EnterTransition.None
                        else -> slideInHorizontally(slide) { -it / 4 } + fadeIn(fade)
                    }
                },
                predictivePopExitTransition = { _ ->
                    when {
                        tabSwitch() -> fadeOut(fade)
                        customBack -> ExitTransition.KeepUntilTransitionsFinished
                        else -> slideOutHorizontally(slide) { it / 4 } + fadeOut(fade)
                    }
                },
            ) {
                destination<LoginRoute>(controller) {
                    LoginScreen(
                        onSignedIn = {
                            navController.navigate(TodayRoute) {
                                popUpTo(navController.graph.id) { inclusive = true }
                            }
                        },
                    )
                }
                destination<TodayRoute>(controller) {
                    TodayScreen(
                        onOpenActivity = { id -> navController.navigate(ActivityDetailRoute(id)) },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                        onOpenMetric = openMetric,
                        reselectSignal = reselects[TopLevelDestination.Today] ?: 0,
                        updateBanner = updateBannerSlot(LocalAppContainer.current.updates),
                    )
                }
                destination<WeekRoute>(controller) {
                    TrendsScreen(
                        period = TrendsPeriod.Week,
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                        onOpenMetric = openMetric,
                        onOpenActivities = openActivities,
                        reselectSignal = reselects[TopLevelDestination.Week] ?: 0,
                    )
                }
                destination<MonthRoute>(controller) {
                    TrendsScreen(
                        period = TrendsPeriod.Month,
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                        onOpenDay = { date -> navController.navigate(DayRoute(date.toString())) },
                        onOpenMetric = openMetric,
                        onOpenActivities = openActivities,
                        reselectSignal = reselects[TopLevelDestination.Month] ?: 0,
                    )
                }
                destination<DayRoute>(controller) { entry ->
                    val route = entry.toRoute<DayRoute>()
                    val clock = LocalAppClock.current
                    val date =
                        remember(route.date) {
                            runCatching { LocalDate.parse(route.date) }.getOrNull()
                                ?: clock.today()
                        }
                    TodayScreen(
                        onOpenActivity = { id -> navController.navigate(ActivityDetailRoute(id)) },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                        initialDate = date,
                        onBack = { navController.popBackStack() },
                        onOpenMetric = openMetric,
                    )
                }
                destination<ActivitiesRoute>(controller) {
                    ActivitiesScreen(
                        onOpenActivity = { id -> navController.navigate(ActivityDetailRoute(id)) },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                    )
                }
                destination<ActivityDetailRoute>(controller) { entry ->
                    val route = entry.toRoute<ActivityDetailRoute>()
                    // The other end of the row's container transform: the whole screen.
                    val container = activityContainerKey(route.activityId)
                    Box(Modifier.fillMaxSize().saltboardSharedContainer(container)) {
                        ActivityDetailScreen(
                            activityId = route.activityId,
                            onBack = { navController.popBackStack() },
                            onShare = { navController.navigate(ShareRoute(route.activityId)) },
                        )
                    }
                }
                destination<ShareRoute>(controller) { entry ->
                    val route = entry.toRoute<ShareRoute>()
                    ShareScreen(
                        activityId = route.activityId,
                        onClose = { navController.popBackStack() },
                    )
                }
                destination<MetricDetailRoute>(controller) { entry ->
                    val route = entry.toRoute<MetricDetailRoute>()
                    MetricDetailScreen(
                        metric = DetailMetric.fromName(route.metric),
                        date =
                            runCatching { LocalDate.parse(route.date) }.getOrNull()
                                ?: LocalAppClock.current.today(),
                        range = DetailRange.fromName(route.range),
                        onBack = { navController.popBackStack() },
                    )
                }
                destination<FilteredActivitiesRoute>(controller) { entry ->
                    val route = entry.toRoute<FilteredActivitiesRoute>()
                    val start = route.start?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    val end = route.end?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    val range = if (start != null && end != null && !end.isBefore(start)) {
                        DateRange(start, end)
                    } else {
                        null
                    }
                    ActivitiesScreen(
                        onOpenActivity = { id -> navController.navigate(ActivityDetailRoute(id)) },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                        filter = ActivityFilter(
                            group = ActivityGroup.entries.firstOrNull { it.name == route.group },
                            range = range,
                        ),
                        onBack = { navController.popBackStack() },
                    )
                }
                destination<SettingsRoute>(controller) {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenLicenses = { navController.navigate(LicensesRoute) },
                        onOpenLanguage = { navController.navigate(LanguageRoute) },
                        appLanguage = LocalAppContainer.current.appLanguage,
                    )
                }
                destination<LanguageRoute>(controller) {
                    LanguagePickerScreen(
                        language = LocalAppContainer.current.appLanguage,
                        onBack = { navController.popBackStack() },
                    )
                }
                destination<LicensesRoute>(controller) {
                    LicensesScreen(
                        onBack = { navController.popBackStack() },
                        onOpenLicense = { license ->
                            navController.navigate(LicenseTextRoute(license.name))
                        },
                    )
                }
                destination<LicenseTextRoute>(controller) { entry ->
                    val route = entry.toRoute<LicenseTextRoute>()
                    val license = OssLicense.entries.firstOrNull { it.name == route.license }
                    if (license == null) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                    } else {
                        LicenseTextScreen(
                            license = license,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}

/** A `composable<T>` destination inside [SaltboardDestinationFrame] (predictive-back card, shared-element scope). */
private inline fun <reified T : Any> NavGraphBuilder.destination(
    controller: PredictiveBackController,
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable<T> { entry -> SaltboardDestinationFrame(entry, controller) { content(entry) } }
}
