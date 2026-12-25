// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalTextApi::class)

package io.github.saltboard.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.components.mapRoles
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * App font: Roboto Flex (variable, SIL Open Font License 1.1), bundled in `res/font/roboto_flex.ttf`
 * so it works offline (design.md 2.2). Source: github.com/google/fonts `ofl/robotoflex`
 * (`RobotoFlex[opsz,slnt,wdth,wght].ttf`); the license text ships in `assets/licenses/roboto_flex_OFL.txt`.
 *
 * One variable file serves every weight: each [Font] entry sets the `wght` axis explicitly.
 */
private fun robotoFlex(weight: Int): Font = Font(
    resId = R.font.roboto_flex,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val SaltboardFontFamily: FontFamily = FontFamily(
    robotoFlex(300),
    robotoFlex(400),
    robotoFlex(500),
    robotoFlex(600),
    robotoFlex(700),
)

/**
 * Material 3 type scale (design.md 2.2) with the app font. The `Typography(fontFamily = …)`
 * constructor (material3 1.5.0) applies Roboto Flex to all 30 roles: the 15 baseline roles and the
 * 15 `*Emphasized` roles that M3 Expressive components (button groups, flexible app bars) use.
 */
val SaltboardTypography: Typography = Typography(fontFamily = SaltboardFontFamily)

/**
 * The same type scale in the system font, for languages Roboto Flex has no glyphs for (Arabic,
 * Chinese, Japanese, Korean, Sinhala, Tamil): a whole line in one family (Noto Naskh/Sans Arabic, Noto
 * Sans CJK, …) instead of the letters falling back next to Roboto Flex digits and Latin names
 * (ux-i18n.md 2.2, 2.3, 2.4).
 */
val SaltboardSystemTypography: Typography = Typography(fontFamily = FontFamily.Default)

/**
 * [SaltboardSystemTypography] for Sinhala and Tamil, whose vowel signs stand far above and below the
 * letters ("ක්‍රි", "ணூ"): no line is lower than [TALL_LINE] of its letters, so the signs of two
 * lines never touch, in the largest sizes either (ux-i18n.md 2.4).
 */
val SaltboardTallTypography: Typography = SaltboardSystemTypography.mapRoles(
    heading = TextStyle::withTallLine,
    body = TextStyle::withTallLine,
    label = TextStyle::withTallLine,
)

/**
 * The lowest line of a tall script, in parts of the font size. The signs of Noto Sans Sinhala reach
 * from 0.98 above to 0.27 below the baseline, those of Tamil from 0.85 to 0.32; M3's largest styles
 * have lines of 1.12. `titleLarge` (1.27) and all smaller styles keep M3's own lines.
 */
private const val TALL_LINE = 1.27f

private fun TextStyle.withTallLine(): TextStyle =
    copy(lineHeight = maxOf(lineHeight.value, fontSize.value * TALL_LINE).sp)

/** Languages whose text is set in the system font (ISO 639). */
private val SYSTEM_FONT_LANGUAGES =
    setOf("ar", "fa", "he", "iw", "ur", "zh", "ja", "ko", "si", "ta")

/** Languages with vowel signs far above and below the letters ([SaltboardTallTypography]). */
private val TALL_LANGUAGES = setOf("si", "ta")

/** Chinese, Japanese and Korean: text whose lines may end between any two characters ([cjkTypography]). */
private val CJK_LANGUAGES = setOf("zh", "ja", "ko")

/** Languages whose line breaker can keep phrases together (Android 13+: Japanese; 15+: Korean). */
private val PHRASE_LANGUAGES = setOf("ja", "ko")

/** Whether text in [locale] uses [SaltboardSystemTypography] rather than Roboto Flex. */
fun usesSystemFont(locale: Locale): Boolean = locale.language in SYSTEM_FONT_LANGUAGES

/** The type scale for text in [locale]: Roboto Flex, the system font, a tall or [cjkTypography]. */
fun typographyFor(locale: Locale): Typography = when {
    locale.language in CJK_LANGUAGES -> CJK_TYPOGRAPHY.getOrPut(locale.toLanguageTag()) {
        cjkTypography(locale)
    }

    locale.language in TALL_LANGUAGES -> SaltboardTallTypography

    usesSystemFont(locale) -> SaltboardSystemTypography

    else -> SaltboardTypography
}

private val CJK_TYPOGRAPHY = ConcurrentHashMap<String, Typography>()

/**
 * The system-font type scale for Chinese, Japanese or Korean text (ux-i18n.md 2.3):
 * - every role carries the [locale] with its script ([cjkTextLocale]), so the shared Han
 *   characters are drawn with the right glyphs (Simplified, Traditional or Japanese forms of the
 *   same code point; Han unification) even when the phone's own first language is another one;
 * - strict line breaking (no line starts with `。`, `、`, `）` or a small kana), balanced lines for
 *   headings and titles, and in Japanese phrase-based breaks for headings and labels, so a short
 *   label never splits inside a word;
 * - Korean has spaces, so phrase-based breaks, which end a line only there, hold for all of its text
 *   (Android 15+; an older version may end a line between two syllables).
 */
internal fun cjkTypography(locale: Locale): Typography {
    val textLocale = LocaleList(cjkTextLocale(locale).toLanguageTag())
    val phrase = locale.language in PHRASE_LANGUAGES
    val wordBreak = if (phrase) LineBreak.WordBreak.Phrase else LineBreak.WordBreak.Default
    val bodyBreak = if (locale.language == "ko") wordBreak else LineBreak.WordBreak.Default
    fun TextStyle.cjk(strategy: LineBreak.Strategy, words: LineBreak.WordBreak) = copy(
        localeList = textLocale,
        lineBreak = LineBreak(strategy, LineBreak.Strictness.Strict, words),
    )
    return SaltboardSystemTypography.mapRoles(
        heading = { it.cjk(LineBreak.Strategy.Balanced, wordBreak) },
        body = { it.cjk(LineBreak.Strategy.HighQuality, bodyBreak) },
        label = { it.cjk(LineBreak.Strategy.Simple, wordBreak) },
    )
}

/**
 * [locale] with its script written out for Chinese (`zh-TW` → `zh-Hant-TW`, `zh-SG` →
 * `zh-Hans-SG`: [AppLocale.scriptOf]), so the font picks the glyph forms of the script the
 * strings are in; other languages unchanged.
 */
internal fun cjkTextLocale(locale: Locale): Locale {
    if (locale.language != "zh" || locale.script.isNotEmpty()) return locale
    return runCatching {
        Locale.Builder().setLocale(locale).setScript(AppLocale.scriptOf(locale)).build()
    }.getOrDefault(locale)
}

/**
 * Baseline role → its emphasized counterpart, matched by the font size, as the line height differs
 * by script (used by [metricNumber]).
 */
private val emphasizedRoles: List<Pair<TextStyle, TextStyle>> by lazy {
    with(SaltboardTypography) {
        listOf(
            displayLarge to displayLargeEmphasized,
            displayMedium to displayMediumEmphasized,
            displaySmall to displaySmallEmphasized,
            headlineLarge to headlineLargeEmphasized,
            headlineMedium to headlineMediumEmphasized,
            headlineSmall to headlineSmallEmphasized,
            titleLarge to titleLargeEmphasized,
            titleMedium to titleMediumEmphasized,
            titleSmall to titleSmallEmphasized,
            labelLarge to labelLargeEmphasized,
            labelMedium to labelMediumEmphasized,
            labelSmall to labelSmallEmphasized,
        )
    }
}

/** Every number uses tabular figures so values do not jitter (design.md 2.2). */
fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Hero/metric number style: the **emphasized** role of the same size (M3 Expressive), tabular
 * figures and weight 600 (design.md 2.2). Use with displayMedium (Today hero), displaySmall (card hero),
 * headlineMedium (totals) or headlineSmall (tiles); callers keep writing `typography.displaySmall.metricNumber()`.
 * A style that matches no role (e.g. already customised) keeps its own metrics and only gets `tnum` + 600.
 */
fun TextStyle.metricNumber(): TextStyle {
    val emphasized = emphasizedRoles.firstOrNull { (base, _) -> base.fontSize == fontSize }?.second
    val withRole = if (emphasized != null) copy(letterSpacing = emphasized.letterSpacing) else this
    return withRole.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold)
}
