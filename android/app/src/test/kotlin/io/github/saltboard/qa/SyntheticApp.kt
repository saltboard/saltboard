// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import android.content.Context
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.runBlocking

/**
 * The whole app with synthetic data for a test that draws it as the QA job does: signed in, on a
 * phone set to [phone], at the fixed time of [QaClock.Test], or of the [state] on that day. A test
 * draws `SaltboardRoot` over [container] and reads from [account] what the screens show. A [seed]
 * other than 0 is another made-up person ([SyntheticProfile]).
 */
class SyntheticApp(
    context: Context,
    dataSet: QaDataSet = QaDataSet.TypicalDay,
    state: QaState = QaState.Loaded,
    phone: Locale = Locale.US,
    seed: Long = 0,
) {
    val account = SyntheticAccount(dataSet, QaClock.ofData(QaClock.Test, state), seed)

    val container = QaContainer(
        context,
        SyntheticGarminRepository(account, state),
        phone,
        signedIn = true,
        dir = Files.createTempDirectory("qa-prefs").toFile(),
        clock = QaClock.inState(QaClock.Test, state),
    )

    init {
        AppLocale.load(container.appLanguage)
        FormatSymbols.load(context.resources)
    }

    /** Stores [settings] (`key=value` by commas) and where the app opens ([start]). */
    fun applySettings(start: QaStart = QaStart(), settings: String = "") =
        runBlocking { container.applySettings(QaAppSettings.parse(settings), start) }
}
