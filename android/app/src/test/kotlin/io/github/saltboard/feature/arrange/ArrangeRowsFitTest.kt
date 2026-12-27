// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.arrange

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.feature.today.TodayFitTest
import io.github.saltboard.testing.shippedLanguages
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The names and notes of the rows of "Arrange Today" are whole in every language, on narrow phones
 * and at 200 % font.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ArrangeRowsFitTest(language: String) : TodayFitTest(language) {
    @Test
    fun everyRowIsWhole() {
        val rows = TodayCard.entries.associate { card ->
            card.id to @Composable { Row(card, note = null) }
        }
        val noted = mapOf<String, @Composable () -> Unit>(
            "steps" to { FixedRow(stringResource(R.string.today_steps_title)) { StepsBadge() } },
            "activity" to
                { FixedRow(stringResource(R.string.arrange_activity)) { ActivityBadge() } },
            "no data" to { Row(TodayCard.Spo2, stringResource(R.string.arrange_no_data)) },
            "estimate" to
                { Row(TodayCard.NewVo2Max, stringResource(R.string.arrange_estimate_day)) },
        )
        assertWhole(rows + noted)
    }

    @Composable
    private fun Row(card: TodayCard, note: String?) = ArrangeRow(
        card = card,
        place = RowPlace(position = 2, count = 9),
        shown = true,
        note = note,
        lifted = false,
        onShow = {},
        onStep = {},
    )

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
