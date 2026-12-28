// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R

/*
 * Short labels in whole words for TalkBack (docs/ux-i18n.md section 4): "Avg HR" is drawn and
 * "Average heart rate" is read. Each language has its own pairs in `R.array.spoken_labels`, next to
 * the spoken units; a label without a pair is already written in whole words.
 */

/** This label as TalkBack reads it: in whole words where it is a short one, else unchanged. */
@Composable
fun String.inWords(): String = pairs()[this] ?: this

/** The string [label] with [args], as TalkBack reads it: "average 28.1 kilometers per hour". */
@Composable
fun spokenLabel(@StringRes label: Int, vararg args: Any): String {
    val words = stringResource(label).inWords()
    return if (args.isEmpty()) words else words.format(Format.locale(), *args)
}

/** For a text that TalkBack reads by itself: it reads [words] where they differ from [text]. */
@Composable
fun Modifier.readInWords(text: String, words: String = text.inWords()): Modifier =
    if (words == text) this else semantics { contentDescription = words }

@Composable
private fun pairs(): Map<String, String> =
    SpokenLabels.of(LocalResources.current, LocalConfiguration.current.locales)

/** The pairs of the language on screen, read once per language: every card asks for them. */
private object SpokenLabels {
    private class Loaded(val locales: LocaleList, val words: Map<String, String>)

    @Volatile
    private var loaded: Loaded? = null

    fun of(resources: Resources, locales: LocaleList): Map<String, String> {
        loaded?.takeIf { it.locales == locales }?.let { return it.words }
        val words = resources.getStringArray(R.array.spoken_labels).asList().chunked(2)
            .associate { (short, whole) -> short to whole }
        loaded = Loaded(locales, words)
        return words
    }
}
