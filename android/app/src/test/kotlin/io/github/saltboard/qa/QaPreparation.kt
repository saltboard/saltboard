// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.data.auth.AccountNumber

/** The developer options' screens: the options on, the log filled ([SyntheticNetworkLog]). */
private val DEVELOPER_SCREENS = setOf(
    QaScreen.Kind.DeveloperOptions,
    QaScreen.Kind.NetworkLog,
    QaScreen.Kind.NetworkLogEntry,
)

/** The screens that show or ask for a key: the joined sessions know their account there. */
private val KEY_SCREENS = setOf(QaScreen.Kind.Login, QaScreen.Kind.SettingsReplaceKey)

/**
 * What the phone has when the screen of [kind] opens: the developer options' log, for Me the
 * activity index that Activities has read, in the states that have cached data, and the newest
 * [joined] sessions of the [account] as one (`share_parts`; 1 joins nothing). The question of
 * "Replace key" knows their account; on Login the key was changed since then, so they are set
 * aside.
 */
internal suspend fun QaContainer.prepare(
    kind: QaScreen.Kind,
    account: SyntheticAccount,
    joined: Int = 1,
) {
    if (kind in DEVELOPER_SCREENS) SyntheticNetworkLog.prepare(developerOptions, kind)
    if (kind == QaScreen.Kind.Me) repository.cachedOnly { activityIndex.sync() }
    if (joined == 1) return
    val ids = account.activities.take(joined).map { it.id }.reversed()
    outings.edit { it.join(ids) }
    if (kind in KEY_SCREENS) outings.accountReport()(AccountNumber(1))
    if (kind == QaScreen.Kind.Login) outings.setAside()
}
