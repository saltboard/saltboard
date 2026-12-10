// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

/** What the app tells the user about updates (ADR 0011). */
sealed interface UpdateNotice {
    /** The page that offers the update, opened in the browser. */
    val url: String

    /**
     * The installed version is below `minimum`: the app is blocked by the "Update required" screen.
     *
     * @property notesUrl the release notes of [minimum] ("Why?").
     */
    data class Required(
        val installed: String,
        val minimum: String,
        override val url: String,
        val message: String?,
        val notesUrl: String,
    ) : UpdateNotice

    /** The installed version is below `recommended`: a dismissible banner on Today. */
    data class Recommended(val version: String, override val url: String, val message: String?) :
        UpdateNotice

    /** The optional update check found a newer release (a dismissible card on Today). */
    data class Available(val version: String, override val url: String) : UpdateNotice
}

/**
 * What the update UI shows. [loaded] is false until the stored state has been read once, so the
 * app does not flash its screens before an "Update required" screen.
 */
data class UpdateState(
    val loaded: Boolean = false,
    val required: UpdateNotice.Required? = null,
    /** The one card on Today: [UpdateNotice.Recommended] first, else [UpdateNotice.Available]. */
    val banner: UpdateNotice? = null,
)

/** Pure rules of the force update and the optional update check (ADR 0011). */
object UpdatePolicy {
    /** At most one successful check of each kind per 24 hours. */
    const val CHECK_INTERVAL_MILLIS = 24L * 60 * 60 * 1000

    /** After a failed check, the next app start tries again, but at most once an hour. */
    const val RETRY_INTERVAL_MILLIS = 60L * 60 * 1000

    /**
     * True when a check should run now: the last success is 24 h old (or there was none) and the
     * last attempt is an hour old (or there was none). A clock set back before a stored time
     * counts as due, so a wrong clock cannot stop the check forever.
     */
    fun isDue(lastSuccessMillis: Long?, lastAttemptMillis: Long?, nowMillis: Long): Boolean =
        elapsed(lastSuccessMillis, nowMillis, CHECK_INTERVAL_MILLIS) &&
            elapsed(lastAttemptMillis, nowMillis, RETRY_INTERVAL_MILLIS)

    private fun elapsed(since: Long?, now: Long, interval: Long): Boolean =
        since == null || now < since || now - since >= interval

    /** Release notes page of [version] (its `vX.Y.Z` tag). */
    fun notesUrl(version: SemVer): String = "${GitHubReleases.RELEASES_PAGE}/tag/v$version"

    /**
     * The force-update notice for [installed] under [policy] on distribution [channel]: Required
     * below `minimum`, Recommended below `recommended` (unless [dismissedRecommended] is that
     * version), else null. Null as well without a policy, for an unparsable installed version, or
     * when the file names no URL for [channel] (the policy then does not apply to this build).
     */
    fun forceUpdate(
        installed: SemVer?,
        policy: VersionPolicy?,
        channel: String,
        dismissedRecommended: String?,
    ): UpdateNotice? {
        val url = policy?.channels?.get(channel)
        return when {
            installed == null || policy == null || url == null -> null

            installed < policy.minimum -> UpdateNotice.Required(
                installed = installed.toString(),
                minimum = policy.minimum.toString(),
                url = url,
                message = policy.message,
                notesUrl = notesUrl(policy.minimum),
            )

            installed < policy.recommended &&
                dismissedRecommended != policy.recommended.toString() ->
                UpdateNotice.Recommended(policy.recommended.toString(), url, policy.message)

            else -> null
        }
    }

    /**
     * The optional check's notice from the stored result: only when [mode] is on, the result was
     * found for this same mode, it is newer than [installed] ([GitHubReleases.isNewer]) and it was
     * not dismissed.
     */
    fun available(record: UpdateRecord, mode: UpdateCheckMode, installed: SemVer?): UpdateNotice? {
        if (mode == UpdateCheckMode.Off || record.releasesMode != mode.key) return null
        val version = SemVer.parse(record.availableVersion) ?: return null
        val url = record.availableUrl ?: return null
        return UpdateNotice.Available(version.toString(), url).takeIf {
            installed != null &&
                GitHubReleases.isNewer(version, installed) &&
                record.dismissedAvailable != it.version
        }
    }

    /**
     * The whole [UpdateState] from the stored [record]. [updateCheckAllowed] is false on builds
     * whose store updates the app itself (Play, F-Droid): the optional check is then off.
     */
    fun state(
        record: UpdateRecord,
        mode: UpdateCheckMode,
        installedVersion: String,
        channel: String,
        updateCheckAllowed: Boolean,
    ): UpdateState {
        val installed = SemVer.parse(installedVersion)
        val policy = record.versionsJson?.let { AppVersionsParser.parse(it) }
        val force = forceUpdate(installed, policy, channel, record.dismissedRecommended)
        val available = if (updateCheckAllowed) available(record, mode, installed) else null
        return UpdateState(
            loaded = true,
            required = force as? UpdateNotice.Required,
            banner = (force as? UpdateNotice.Recommended) ?: available,
        )
    }
}
