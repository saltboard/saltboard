// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The floating tab bar's minimise/expand motion ([FloatingTabBarDefaults.resizeSpec], #233) in the
 * app's motion scheme: a critically damped spring at the tempo of the scheme's default spatial
 * spring, which never passes its target, from rest or reversed mid-flight, while the scheme's
 * spatial spring (kept for the lens's tab changes) does; "Remove animations" snaps.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class FloatingTabBarResizeMotionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun appMotionScheme(): MotionScheme {
        lateinit var scheme: MotionScheme
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                scheme = MaterialTheme.motionScheme
            }
        }
        compose.waitForIdle()
        return scheme
    }

    @Test
    fun theResizeSpringIsCriticallyDampedAtTheSchemesSpatialTempo() {
        val scheme = appMotionScheme()
        val resize = FloatingTabBarDefaults.resizeSpec<Float>(scheme, reduceMotion = false)
        val spatial = scheme.defaultSpatialSpec<Float>()
        assertTrue("resize is a spring: $resize", resize is SpringSpec<Float>)
        assertTrue("the scheme's spatial spec is a spring: $spatial", spatial is SpringSpec<Float>)
        resize as SpringSpec<Float>
        spatial as SpringSpec<Float>
        assertEquals(1f, resize.dampingRatio, 0f)
        assertEquals(spatial.stiffness, resize.stiffness, 0f)
    }

    @Test
    fun minimisingAndExpandingNeverOvershoot() {
        val resize = FloatingTabBarDefaults.resizeSpec<Float>(appMotionScheme(), false)
        // Expand (52 → 64 dp height, 60 → 78 dp tab), minimise, and a reversal mid-flight: the
        // bar was growing at 300 dp/s when it is told to shrink again.
        assertTrue(maxOvershoot(resize, from = 52f, to = 64f) <= 0f)
        assertTrue(maxOvershoot(resize, from = 78f, to = 60f) <= 0f)
        assertTrue(maxOvershoot(resize, from = 58f, to = 52f, velocity = 300f) <= 0f)
        assertTrue(maxOvershoot(resize, from = 0f, to = 78f) <= 0f)
    }

    @Test
    fun theSchemesSpatialSpringWouldOvershoot() {
        // Why the bar has its own spec: the expressive spatial spring bounces past its target,
        // as the lens's tab changes should and the bar's size should not.
        val spatial = appMotionScheme().defaultSpatialSpec<Float>()
        assertTrue(maxOvershoot(spatial, from = 52f, to = 64f) > 0.01f)
    }

    @Test
    fun removeAnimationsSnaps() {
        val resize = FloatingTabBarDefaults.resizeSpec<Float>(appMotionScheme(), true)
        assertTrue("snaps: $resize", resize is SnapSpec<Float>)
    }

    /**
     * How far (dp) the animation from [from] to [to], starting at [velocity] (dp/s, away from
     * [to] when positive and [to] is below [from]), ever gets past [to]; 0 or less when it never
     * does. Sampled every millisecond.
     */
    private fun maxOvershoot(
        spec: FiniteAnimationSpec<Float>,
        from: Float,
        to: Float,
        velocity: Float = 0f,
    ): Float {
        val animation = TargetBasedAnimation(spec, Float.VectorConverter, from, to, velocity)
        val direction = if (to >= from) 1f else -1f
        var worst = Float.NEGATIVE_INFINITY
        var nanos = 0L
        while (nanos <= animation.durationNanos) {
            val value = animation.getValueFromNanos(nanos)
            worst = maxOf(worst, (value - to) * direction)
            nanos += NANOS_PER_MS
        }
        return worst
    }

    private companion object {
        const val NANOS_PER_MS = 1_000_000L
    }
}
