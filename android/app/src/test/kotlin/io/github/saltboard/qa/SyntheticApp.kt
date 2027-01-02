// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import android.content.Context
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.runBlocking

/**
 * The whole app with synthetic data for a test that draws it as the QA job does: signed in, on a
 * phone set to [phone], at the time of [clock], or of the [state] on that day; the data stays that
 * of the moment the app is made, also when a test moves the [clock] on. A test draws
 * `SaltboardRoot` over [container] and reads from [account] what the screens show. A [seed] other
 * than 0 is another made-up person ([SyntheticProfile]); [inTown] puts the wakesurf session off the
 * invented town ([QaPlace]); only the Login screen is not [signedIn].
 */
class SyntheticApp(
    context: Context,
    dataSet: QaDataSet = QaDataSet.TypicalDay,
    state: QaState = QaState.Loaded,
    phone: Locale = Locale.US,
    seed: Long = 0,
    clock: AppClock = QaClock.Test,
    inTown: Boolean = false,
    signedIn: Boolean = true,
) {
    val account = SyntheticAccount(dataSet, QaClock.ofData(clock, state), seed, inTown = inTown)

    val repository = SyntheticGarminRepository(account, state)

    val container = QaContainer(
        context,
        repository,
        phone,
        signedIn = signedIn,
        dir = Files.createTempDirectory("qa-prefs").toFile(),
        clock = QaClock.inState(clock, state),
    )

    init {
        AppLocale.load(container.appLanguage)
        FormatSymbols.load(context.resources)
    }

    /** Stores [settings] (`key=value` by commas) and where the app opens ([start]). */
    fun applySettings(start: QaStart = QaStart(), settings: String = "") =
        runBlocking { container.applySettings(QaAppSettings.parse(settings), start) }
}
