// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.toRoute
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.github.saltboard.core.legal.OssLicense
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.components.LocalSaltboardSharedTransitionScope
import io.github.saltboard.core.ui.components.LocalSaltboardSharedTransitionsEnabled
import io.github.saltboard.core.ui.components.activityContainerKey
import io.github.saltboard.core.ui.components.saltboardSharedContainer
import io.github.saltboard.core.ui.motion.rememberAnimatorDurationScale
import io.github.saltboard.di.LocalAppContainer
import io.github.saltboard.feature.activities.ActivitiesScreen
import io.github.saltboard.feature.activities.ActivityFilter
import io.github.saltboard.feature.activitydetail.ActivityDetailScreen
import io.github.saltboard.feature.arrange.ArrangeTodayScreen
import io.github.saltboard.feature.joined.JoinedScreen
import io.github.saltboard.feature.login.LoginScreen
import io.github.saltboard.feature.me.AllMetricsScreen
import io.github.saltboard.feature.me.MeScreen
import io.github.saltboard.feature.metricdetail.MetricDetailScreen
import io.github.saltboard.feature.settings.LanguagePickerScreen
import io.github.saltboard.feature.settings.LicenseTextScreen
import io.github.saltboard.feature.settings.LicensesScreen
import io.github.saltboard.feature.settings.SettingsScreen
import io.github.saltboard.feature.settings.resetMessageSlot
import io.github.saltboard.feature.share.ShareScreen
import io.github.saltboard.feature.today.TodayScreen
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.feature.trends.TrendsScreen
import io.github.saltboard.feature.update.updateBannerSlot
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The NavHost inside a `SharedTransitionLayout` (container transforms), with the expressive
 * push / pop transitions and the M3 predictive-back card for pushed screens
 * ([PredictiveBackController]).
 *
 * @param reselects how often each tab was tapped while it was shown.
 * @param trendsLength the length Trends opens with; the screen writes the user's choice back.
 */
@Composable
internal fun SaltboardNavHost(
    navController: NavHostController,
    startDestination: Any,
    reselects: Map<TopLevelDestination, Int>,
    trendsLength: MutableState<TrendsPeriod>,
) {
    val taps = rememberTapNavigator(navController)
    val openMetric: (DetailMetric, LocalDate, DetailRange) -> Unit = { metric, date, range ->
        taps.open(MetricDetailRoute(metric.name, date.toString(), range.name))
    }
    // The card of Trends shows the active calories alone, and so does what it opens.
    val openTrend: (DetailMetric, LocalDate, DetailRange) -> Unit = { metric, date, range ->
        val view = CaloriesView.Active.name
        taps.open(MetricDetailRoute(metric.name, date.toString(), range.name, view))
    }
    val openActivities: (ActivityGroup?, DateRange?) -> Unit = { group, range ->
        taps.open(
            FilteredActivitiesRoute(
                group?.name,
                range?.start?.toString(),
                range?.endInclusive?.toString(),
            ),
        )
    }
    val openJoined: (Long) -> Unit = { id -> taps.open(JoinedRoute(id)) }
    val arrangeToday: () -> Unit = { taps.open(ArrangeTodayRoute) }
    val shareActivity: (Long) -> Unit = { id -> taps.open(ShareRoute(id)) }
    val openDayActivities: (LocalDate) -> Unit = { day ->
        taps.open(FilteredActivitiesRoute(null, "$day", "$day"))
    }
    // Motion from the expressive motion scheme: pushed screens slide in a quarter width and fade;
    // switching tabs only fades; an activity row grows into its detail screen (container
    // transform), so those two only cross-fade and leave the movement to the shared bounds.
    val motion = MaterialTheme.motionScheme
    val slide = motion.defaultSpatialSpec<IntOffset>()
    val fade = motion.defaultEffectsSpec<Float>()
    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabSwitch(): Boolean =
        initialState.destination.topLevel() != null && targetState.destination.topLevel() != null
    fun AnimatedContentTransitionScope<NavBackStackEntry>.containerTransform(): Boolean {
        val from = initialState.destination
        val to = targetState.destination
        // A part opened from the joined view slides in: there is no row it could grow from.
        if (from.isActivity() && to.isActivity()) return false
        return (to.isActivity() && !from.hasRoute(ShareRoute::class)) ||
            (from.isActivity() && !to.hasRoute(ShareRoute::class))
    }

    // Predictive back (design.md §2.4): the NavHost handles the gesture; the controller observes it
    // and the destination frames draw the M3 card. Off with "Remove animations" (the pop then just
    // happens).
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
                // The strip a parallax-shifted screen beneath the back card leaves free shows the
                // surface.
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
                // Pushed screens: the previous screen stays put beneath and the outgoing one is
                // kept as is; SaltboardDestinationFrame draws the card. Tabs cross-fade with the
                // gesture.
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
                        onOpenActivity = { id -> taps.open(ActivityDetailRoute(id)) },
                        onOpenJoined = openJoined,
                        onShareActivity = shareActivity,
                        onOpenDayActivities = openDayActivities,
                        onArrange = arrangeToday,
                        onOpenMetric = openMetric,
                        reselectSignal = reselects[TopLevelDestination.Today] ?: 0,
                        updateBanner = updateBannerSlot(LocalAppContainer.current.updates),
                        message = resetMessageSlot(LocalAppContainer.current.reset),
                    )
                }
                destination<TrendsRoute>(controller) {
                    TrendsScreen(
                        length = trendsLength.value,
                        onLength = { trendsLength.value = it },
                        onOpenDay = { date -> taps.open(DayRoute(date.toString())) },
                        onOpenMetric = openTrend,
                        onOpenActivities = openActivities,
                        reselectSignal = reselects[TopLevelDestination.Trends] ?: 0,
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
                        onOpenActivity = { id -> taps.open(ActivityDetailRoute(id)) },
                        onOpenJoined = openJoined,
                        onShareActivity = shareActivity,
                        onOpenDayActivities = openDayActivities,
                        onArrange = arrangeToday,
                        initialDate = date,
                        onBack = { navController.popBackStack() },
                        onOpenMetric = openMetric,
                    )
                }
                destination<ActivitiesRoute>(controller) {
                    ActivitiesScreen(
                        onOpenActivity = { id -> taps.open(ActivityDetailRoute(id)) },
                        onOpenJoined = openJoined,
                    )
                }
                destination<MeRoute>(controller) {
                    MeScreen(
                        onOpenSettings = { taps.open(SettingsRoute) },
                        onOpenAllMetrics = { taps.open(AllMetricsRoute) },
                        onOpenMetric = openMetric,
                        onOpenSport = { sport -> openActivities(sport, null) },
                        reselectSignal = reselects[TopLevelDestination.Me] ?: 0,
                    )
                }
                destination<AllMetricsRoute>(controller) {
                    AllMetricsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenMetric = { metric, date ->
                            openMetric(metric, date, metric.defaultRange)
                        },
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
                            // The joined view takes the place of the part it was joined from; a
                            // part opened from the joined view leads back to it, not to a second.
                            onOpenJoined = { id ->
                                val before = navController.previousBackStackEntry?.destination
                                if (before?.hasRoute(JoinedRoute::class) == true) {
                                    taps.openBelow()
                                } else {
                                    taps.open(JoinedRoute(id)) {
                                        popUpTo<ActivityDetailRoute> { inclusive = true }
                                    }
                                }
                            },
                            onShare = { taps.open(ShareRoute(route.activityId)) },
                        )
                    }
                }
                destination<JoinedRoute>(controller) { entry ->
                    val route = entry.toRoute<JoinedRoute>()
                    val container = activityContainerKey(route.activityId)
                    Box(Modifier.fillMaxSize().saltboardSharedContainer(container)) {
                        JoinedScreen(
                            activityId = route.activityId,
                            onBack = { navController.popBackStack() },
                            onOpenActivity = { id ->
                                taps.open(ActivityDetailRoute(id))
                            },
                            onOpenLast = { id ->
                                navController.navigate(ActivityDetailRoute(id)) {
                                    popUpTo<JoinedRoute> { inclusive = true }
                                }
                            },
                            onShare = { id -> taps.open(ShareRoute(id)) },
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
                        caloriesView = CaloriesView.fromName(route.caloriesView),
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
                        onOpenActivity = { id -> taps.open(ActivityDetailRoute(id)) },
                        onOpenJoined = openJoined,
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
                        onOpenLicenses = { taps.open(LicensesRoute) },
                        onOpenLanguage = { taps.open(LanguageRoute) },
                        onArrangeToday = arrangeToday,
                        onOpenDeveloperOptions = { taps.open(DeveloperOptionsRoute) },
                        appLanguage = LocalAppContainer.current.appLanguage,
                    )
                }
                destination<ArrangeTodayRoute>(controller) {
                    ArrangeTodayScreen(onBack = { navController.popBackStack() })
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
                            taps.open(LicenseTextRoute(license.name))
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
                developerOptionsDestinations(controller, navController, taps)
            }
        }
    }
}

/** An activity's own screen: its detail, or the view of joined sessions. */
private fun NavDestination.isActivity(): Boolean =
    hasRoute(ActivityDetailRoute::class) || hasRoute(JoinedRoute::class)
