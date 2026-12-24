// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.repository.ProfilePicture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * A profile picture that is clearly made up: four plain fields in two colours no topic of the app
 * has, drawn here, so it shows nobody and is nobody's work.
 */
object SyntheticPicture {
    const val SIDE = 192

    /** The fields at the top start and the bottom end, and the two others. */
    const val FIRST = 0xFFE0119D.toInt()
    const val SECOND = 0xFFFFE94A.toInt()

    fun bitmap(side: Int = SIDE): Bitmap {
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val half = side / 2f
        val paint = Paint().apply { color = FIRST }
        Canvas(bitmap).apply {
            drawColor(SECOND)
            drawRect(0f, 0f, half, half, paint)
            drawRect(half, half, side.toFloat(), side.toFloat(), paint)
        }
        return bitmap
    }
}

/**
 * The [ProfilePicture] of the QA renders: [SyntheticPicture] while `show_profile_picture` is on and
 * the account has one ([exists]). It loads nothing.
 */
class QaProfilePicture(
    private val preferences: AppPreferences,
    scope: CoroutineScope,
    exists: Boolean,
) : ProfilePicture {
    private val kept = MutableStateFlow(exists)

    override val picture: StateFlow<Bitmap?> =
        combine(preferences.showProfilePicture, kept) { shown, kept ->
            if (shown && kept) SyntheticPicture.bitmap() else null
        }.stateIn(scope, SharingStarted.Eagerly, null)

    override suspend fun setShown(shown: Boolean) = preferences.setShowProfilePicture(shown)

    override suspend fun clear() {
        kept.value = false
    }
}
