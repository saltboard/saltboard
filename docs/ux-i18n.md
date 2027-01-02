# Languages and formatting

Platform-neutral spec. Saltboard follows the phone's language, or the language chosen for the app (§1.1), and
falls back to **English** for anything a translation leaves out. Shipped: Polish, Arabic (RTL), Russian, German,
Spanish, French, Chinese Simplified (zh-Hans), Chinese Traditional (zh-Hant, Taiwan usage), Japanese,
Portuguese (Brazil, pt-BR, and Portugal, pt-PT), Indonesian (`in`), Italian, Dutch, Korean, Sinhala and Tamil.
Every rule below is written so the next language only needs strings and the §7 checklist.

## 1. Decisions

| Question | Decision |
|---|---|
| Which language | **Automatic** (the default): the first entry of the phone's language list that the app ships; else English. Or the language chosen in Settings → Language → App language or in the system's per-app language screen (§1.1). Android does this for strings; [§3.1](#31-one-formatting-locale) makes numbers and dates follow the same choice. |
| Regional variants | One translation per language unless a region needs its own words; then the language folder holds the default variant and the regional folder **only the strings that differ** (§1.2). Portuguese ships so: `values-pt` is Brazilian Portuguese (`pt-BR` in the lists of §5), `values-b+pt+PT` the European Portuguese overrides (`pt-PT`). |
| Legacy language codes | Indonesian ships under Android's legacy code `in` (`values-in`, and `in` in the lists of §5), the code Android's resource folders, its own sample `locale_config.xml` and the AndroidX libraries use. `Locale` reports one code for `id` and `in` (`in` on Android, `id` on the JVM), so a phone set to either matches. |
| Missing strings | Fall back to English per string. A missing translation is never an error; a wrong placeholder is (§6). |
| Per-app language | Yes, in the app and in the system (Android 13+): `locales_config.xml` lists the shipped languages, so Settings → Apps → Saltboard → Language works, and the in-app picker (§1.1) sets the same platform per-app language, so both always show the same choice ([ADR 0014](adr/0014-in-app-language-picker.md)). Android 12 follows the phone's language only. |
| Digits | **The locale's own digits** (Arabic-Indic `١٢٣` in `ar-EG`, Latin in `ar-AE` or when the user picks Latin digits in the phone's regional settings, `-u-nu-latn`). Never mixed on one screen: every number, time and date goes through one formatter that writes the locale's digits (§3.4). |
| Chart time axes in RTL | **Mirror**: time runs right → left, older at the right, like the text. The day/week/month pagers mirror the same way (Compose does it for `HorizontalPager`, which `SaltboardHorizontalPager` wraps), so swiping towards "earlier" and reading a chart towards "earlier" go the same direction. |
| Numbers, units, clock times in RTL | Stay **LTR** inside the RTL line: `5:32 /km`, `7h 05m`, `13:05`, `2026`. Unit symbols are translated where the language writes them differently (`كم`, `км`, `公里`). |
| Thai and Hindi | **Not shipped and not used as stress languages now.** Their failure classes are covered by the shipped list: line breaking without spaces (Chinese, Japanese), tall marks and complex shaping (Arabic, Sinhala, Tamil), long words (German). Revisit only with a market reason (an issue labelled `idea`). |
| Text from Garmin | Codes are translated by the app from its own strings with English for unknown codes; free text (activity names, places, device models) is shown as Garmin sends it. The Personal API ignores `Accept-Language` (§8). |
| Translations | **All text is made by AI**: the English strings are written with AI, and every translation is made by AI from them; both ship as they are, and mistakes are corrected when someone reports or fixes them. Every translated string file says so in its header comment (§5), and so does the app in every language: Settings → **Language** has the AI note and the report row, worded for the strings on screen: "Written with AI" and **Report a text mistake** in English, "Translated with AI" and **Report a translation mistake** in a translation, each with the hint "AI can make mistakes, so some words may be wrong." in its language. The report row opens the `translation_mistake.yml` issue form with only the shipped tag of the strings on screen (`AppLocale.stringsTag`: `pl`, `zh-Hant`, never the full locale; `en` for English, an unshipped language or a pseudo-locale) and the app version filled in. How to report or correct a mistake: `CONTRIBUTING.md` "Correcting a translation". |

### 1.1 Choosing the language in the app

Settings → **Language** always shows. Its first row, **App language** (globe icon, trailing arrow), has the current
choice as supporting text: "Automatic (English)", "Automatic (Deutsch)", or the chosen language's own name
("Polski"). The AI note and the report row (§1) follow it in every language.

- **Picker**: a full-screen pushed screen titled "App language". First **Automatic (X)**, X being the language
  Automatic gives from the phone's own language list (`[da-DK]` → English, `[de-AT, en]` → Deutsch, `[zh-TW]` →
  繁體中文), with the hint "Uses your phone's language, or English if Saltboard isn't available in it". Then every
  shipped language in a fixed order, Latin, Cyrillic, Arabic, Sinhala, Tamil, CJK: Bahasa Indonesia, Deutsch, English, Español,
  Français, Italiano, Nederlands, Polski, Português (Brasil), Português (Portugal), Русский, العربية, සිංහල, தமிழ், 日本語, 한국어, 简体中文, 繁體中文.
- **Names**: each language in its own language, from `translatable="false"` resources (not
  `Locale.getDisplayName`, which differs between Android versions). Each name is a bidi isolate (FSI … PDI), so
  "العربية" in an English list and "English" in an Arabic list align with the other rows, and carries its own locale
  (`SpanStyle(localeList)`), so TalkBack pronounces it in its language and Han characters take the right glyph
  forms. Non-Latin names use the system font, like their type scales (§2.2, §2.3).
- **Selection**: one radio list (`selectableGroup`, each row a radio button, the current one selected); rows wrap
  (no `maxLines`) and keep 48 dp targets at 200 % font. A tap applies the language at once: the platform recreates
  the screen in the new language (strings, formats, fonts, layout direction), the picker stays open with the new
  choice checked, and Back returns to Settings. The choice lasts across restarts; the system keeps it.
- **Android 12**: no picker. The row shows "Automatic (X)" with the note that choosing a language needs Android 13,
  and does not open anything.
- **Sign-out** resets the choice to Automatic with the rest of the user's data, **Reset to defaults** with the other settings.
- An unshipped or stale choice (a language the app no longer ships) counts as Automatic.

### 1.2 Regional variants: a base and overrides

A language with two regional variants follows the Unicode CLDR and Android:

- **CLDR.** The language-only locale is the *default content* of the language's most common region and needs no
  data of its own: Portuguese (Brazil) `pt_BR` is the default content of `pt`, next to `en_US` for `en` and `de_DE`
  for `de`; CLDR's `pt_PT` holds only what Portugal does differently, and Angola, Mozambique, Cape Verde,
  Guinea-Bissau, São Tomé and Príncipe, Timor-Leste, Macau, Equatorial Guinea, Switzerland, France and Luxembourg
  inherit from `pt_PT` (CLDR, [Default Content](https://cldr.unicode.org/translation/translation-guide-general/default-content);
  [cldr-users, 2018](https://corp.unicode.org/pipermail/cldr-users/2018-February/000726.html)).
- **Android.** A string resolves from the regioned folder to its language-only parent: a `pt-PT` phone takes a
  string from `values-b+pt+PT` and otherwise from `values-pt`, and Android 7.0+ finds the closest parent for the
  other regions ([Language and locale resolution](https://developer.android.com/guide/topics/resources/multilingual-support)).
  Many apps read a bare `pt` as Brazilian and use European Portuguese only for an explicit `pt_PT`
  ([KDE bug 454991](https://bugs.kde.org/show_bug.cgi?id=454991)).

So Saltboard ships:

- `values-pt/`: the Brazilian translation, the default content of `pt`. A Brazilian phone, a bare `pt` phone and
  every Portuguese region outside the `pt_PT` family read it.
- `values-b+pt+PT/`: only the European Portuguese overrides, in files of the same names as the base: vocabulary
  (*ecrã*, *telemóvel*, *ficheiro*, *registar*, *Definições*, *Partilhar*, *Guardar*, *objetivo*, *stress*), the
  progressive (*a carregar*, not *carregando*), the possessive with its article (*a sua chave*), no *você*, and
  European spellings (*quilómetro*, *oxigénio*). Every string not listed falls back to `values-pt`, so a change
  of UI text updates the base and only the overrides that differ. Each override differs from the base and the
  base has every overridden key (`StringResourcesTest`): Android would show another region's string before
  English, so an override without a base string would reach Brazilian users.

`AppLocale.matches` picks the variant by region the same way (`pt-PT` and the CLDR children of `pt_PT` →
`pt-PT`, everything else → `pt-BR`), so the reported strings tag (§1) and the formatting locale (§3.1) agree with
the strings Android shows. The users never see the folders: the picker (§1.1) lists Português (Brasil) and
Português (Portugal) as equal choices. Numbers and dates come from CLDR through the formatter for each region
(`12.345` in Brazil, `12 345` in Portugal).

## 2. What breaks, per language family

### 2.1 Length (German, Russian, French, Polish)

- German runs **+30–40 %** longer than English, single words up to 25 characters (`Herzfrequenzvariabilität`,
  `Trainingsbelastung`); Polish and Russian +15–30 % with long inflected words (`Wakesurfingowych`).
- Breaks: chips and connected button groups (the 7D/30D/90D/1Y/All range selector, Type/Period filter chips,
  units and time-format toggles), stat tile labels (2 lines max), the tab bar labels, the names on the
  half-width tiles of Today, column headers of the laps table, the share image's metric labels.
- Rules: never a fixed width for text; labels wrap to two lines before they ellipsize; a button group that
  does not fit switches to a scrolling row, to buttons under each other or to a menu; a tile puts its
  name under the badge when it does not fit beside it; table headers abbreviate
  (`Okr.`, `Dyst.`) rather than truncate. Text never breaks inside a word, and a cut title shows that it is cut: a
  header with a title and a value moves the value under the title when both do not fit (the History card header),
  and a title of the main top bar gets smaller, then wraps. A word that does not fit breaks with hyphenation
  (`Hyphens.Auto` on long labels; Android hyphenates German, Polish, Russian).

### 2.2 Right-to-left (Arabic)

- **Mirror**: layouts (start/end paddings, never left/right), back and forward arrows and chevrons
  (`Icons.AutoMirrored.*`, already used), the trend arrow `TrendingUp`, pager direction, chart time axes and
  their gradient/area fills, the laps diverging bars' "faster" side, list row leading/trailing slots, the
  floating tab bar order, swipe-to-dismiss direction, the share image's text block alignment, the beach of the
  steps card (its footprints run the way the goal bar fills, `ux-art.md` §2.1).
- **Do not mirror**: digits and numbers, units and times (wrap mixed runs in `⁨…⁩` FSI/PDI isolates
  so `5:32 /km` stays together), the map and the GPS route, sport scenes and all other illustrations (a surfer
  riding right is not "forward"), the app icon and logo, the Garmin attribution line's order ("Data from Garmin
  fenix 8" is one translated sentence), clockwise progress rings (a clock, like Apple's rings in Arabic), the
  play/media icons, the check mark, up/down arrows. (The heart-rate zone bars are a list, so they do follow the
  reading direction: Z1 at the start.)
- Charts: Compose `Canvas` does not mirror by itself. Every chart in `core/ui/chart` maps x through
  `PlotSpan` (built from the layout direction): time runs from the start edge (right in RTL), the value axis
  sits at the end edge (left in RTL), goal and reference labels and the laps chart's "faster"/"slower" words
  sit at the start edge, taps and scrubbing map back through the same span, and tooltips anchor to the
  touched point. The stacked proportion bar and the share bar fill from the start edge. Text is drawn
  upright and numbers in axes stay LTR. Canvas art (rings, sport scenes, map) does not use `PlotSpan`.
- Bidi isolates: `Format` wraps every composite value — number + unit (`Measure.text`, `bpm`, `kcal`, chart
  tooltips), compact durations, signed minutes, time windows — in FSI … PDI (`core/ui/Bidi.kt`), only when
  the formatting locale is RTL, so English and Polish strings carry no invisible characters. Building blocks
  (`integer`, `decimal`, `minutesSeconds`, `timeOfDay`) stay bare, so a value is isolated once.
- **A formatted value in a visible sentence goes through `Bidi.inSentence`** (or `unbroken`, which uses it) where the
  sentence is built: string resources, texts joined with " · ", chart markers, the share image. It sets a value of Arabic
  letters ("٦س ٤٨د", "٦٫٤ كم", "١٣ ديسمبر") between right-to-left marks instead of an isolate, because Android draws the
  parts of an isolate in the wrong order on a line with a bare number before it ("آخر ٢٨ ليلة ٦س ٤٨د"); any other value
  stays an isolate. `Format` itself does not do it: its values also stand alone and are compared, and `Bidi.strip` does not
  take the marks off. Texts only for TalkBack take the value as it is.
- A value that must not break across lines goes through `unbroken`: no-break spaces, `Bidi.inSentence`, and, because a
  Chinese, Japanese or Korean line may end between any two characters ("1時 / 間11分"), a joiner without a width (U+FEFF) between all of
  its characters there. TalkBack gets the plain value.
- RTL strings: a translation whose first strong character is Latin or a placeholder (`Garmin …`, `%1$s …`)
  starts with `&#x200F;` (RIGHT-TO-LEFT MARK), so the paragraph still resolves right to left.
- Text: Arabic is set in the system font (Noto Naskh/Sans Arabic): `typographyFor(locale)` switches the whole
  type scale to `FontFamily.Default` for Arabic (and later CJK), because Roboto Flex has no Arabic glyphs and
  mixing it with fallback glyphs looks uneven. Line height grows (tall marks): no fixed-height text
  containers; test with `ar-XB` first (§6).

### 2.3 Chinese, Japanese and Korean (CJK)

- Fonts: Roboto Flex has no CJK glyphs; Android falls back per glyph to Noto Sans CJK. Mixed Latin/CJK lines
  look uneven, so the CJK locales set the whole type scale, numbers included, in the system font
  (`typographyFor` → `cjkTypography`; numbers keep tabular figures through `tnum`).
- Han unification: Simplified, Traditional and Japanese share code points but draw some of them differently
  (`骨`, `直`, `今`). Every role of the CJK type scale carries the formatting locale as its `localeList`, with the
  Chinese script written out (`zh-TW` → `zh-Hant-TW`, `cjkTextLocale`), so the font picks the right glyph forms
  even when the phone's first language is another one (Korean phone showing Japanese strings).
- Line breaking: no spaces between words in Chinese and Japanese. Every CJK role uses `LineBreak.Strictness.Strict` (no line starts
  with `。`, `、`, `）` or a small kana); headings and titles break `Balanced`, body text `HighQuality`, labels
  `Simple`; Japanese headings and labels add `WordBreak.Phrase` (Android 13+: a short label never splits inside
  a phrase). **Never** split strings on spaces in code (`split(' ')`, `substringBefore(' ')`) to shorten or
  wrap them.
- Shorter text (−10–30 %) but taller lines; ellipsis is `…` and works; avoid underlines and italics (CJK has no
  italics; synthetic slant looks broken).
- zh-Hans vs zh-Hant: separate `values-b+zh+Hans` / `values-b+zh+Hant` folders. Android picks the folder by the
  script it infers from the region (`zh-TW`, `zh-HK`, `zh-MO` → Hant; `zh`, `zh-CN`, `zh-SG` → Hans), and
  `AppLocale` matches shipped tags the same way (`AppLocale.scriptOf`), so strings and formats always agree.
  `localeFilters` lists `b+zh+Hans` and `b+zh+Hant`: aapt2 compares scripts, so `zh` alone (implied Hans) keeps
  only the Simplified folders and silently drops `values-b+zh+Hant` (Taiwan then sees English);
  `CjkResourcesTest` (Robolectric, on the filtered resources) checks the resolution per region. The libraries
  (Compose, Material, AndroidX) write Chinese only in `values-zh-rCN`, `-rTW` and `-rHK`, which a scripted filter
  does not keep, so `localeFilters` also lists `zh-rCN`, `zh-rTW` and `zh-rHK` (they hold only library strings,
  about 370 short strings per region).
- Korean has spaces between its words, but Android ends a line between any two syllables unless told otherwise. All its
  text, body text too, therefore has `WordBreak.Phrase`, which breaks Korean only at spaces from Android 15 on; older
  versions break inside words. `ChoiceLabelFit` counts a break inside a Korean word as one that does not fit, so
  `WholeWordsText` and the button groups keep Korean words whole like German ones, where the platform can.
- Behind a number stands a unit with a slash (`/天`, `/日`, `/일`); TalkBack reads a phrase instead
  (`trends_per_day_value`, `trends_per_week_value`, `me_months_spoken_*`: `每天 9,000`, `一日あたり 9,000`,
  `하루 9,000`).
- Digits: Chinese, Japanese and Korean use Latin digits (CLDR default numbering). Their strings still take every number
  as a placeholder (`%1$s 小時`, `%1$s 分`), as every language does (§3.4).
- Date formats are where fixed patterns fail most: `d MMM` gives `6 12月`; only CLDR skeletons (§3.3) and
  `DateIntervalFormat` for ranges give `12月6日` and `12月1日～7日`.
- The 12-hour clock has the day period before the hour, also where the region's own pattern has 24 hours
  (`Format.withHourCycle`): `下午1:05`, `오후 1:05`, and in Japanese `午後1:05` with noon as hour 0 (`午後0:05`).

### 2.4 Sinhala and Tamil

- **Tall letters**: vowel signs stand far above and below the letters ("ක්‍රි", "ණූ", "ழு"). In Noto Sans Sinhala they
  reach from 0.98 of the font size above the baseline to 0.27 below it, in Tamil from 0.85 to 0.32, more than the lines
  of M3's largest styles (1.12). Both languages use the system font, and no line is lower than 1.27 times its letters
  (`SaltboardTallTypography`; `TallScriptTextTest` measures the strings). Text on the share image has the font's own lines.
- **Wide letters**: a Tamil word takes up to half as much room again as its German one. The short labels therefore have
  short words: `பயிற்சி` and `ව්‍යායාම` for an activity, `HR` for the heart rate on tiles and in tables.
- **Joined letters**: Sinhala writes `ක්‍ර`, `ප්‍ර` and `ව්‍ය` with a zero-width joiner (U+200D) after the hal kirima;
  without it the font draws them apart (`StringResourcesTest`).
- **Unit first**: a Sinhala noun stands before its number, so hours, minutes, years and waves do too
  (`පැ 7 මිනි 05`, `රැලි 17`; `unitStandsFirst`), with a sign right at the number (`මිනි +20`). Symbols stay behind it
  (`6.4 km`). Tamil has the number first (`7மணி 05நி`).
- **Clock**: both write the day period before the hour (`ප.ව. 1.05`, `பி.ப 1:05`), also where the region's own pattern has
  24 hours (`Format.withHourCycle`). Tamil takes the narrow one: `பிற்பகல்` is wider than the time (`patternFormatter`). Sinhala parts hours and minutes with a full stop.
- **Digits**: Latin in both (CLDR default numbering). Tamil groups by lakh from 100,000 on: `1,23,456`.

### 2.5 Thai and Hindi (not shipped; for reference)

Thai has no spaces between words (dictionary line breaking) and stacked vowel/tone marks above and below the
line; Devanagari has conjunct shaping and a head line. Both need generous line height and the system font.
The rules of 2.2 and 2.3 already cover them.

### 2.6 Plurals

CLDR categories differ: English one/other; Polish and Russian one/few/many/other (`1 aktywność`,
`2 aktywności`, `5 aktywności`, `1,5 kilometra`); Arabic zero/one/two/few/many/other (`نشاط واحد`, `نشاطان`,
`٣ أنشطة`, `١١ نشاطًا`, `١٠٠ نشاط`; one and two are written as words without the number); Chinese and
Japanese other only, like Korean; Dutch, Sinhala and Tamil one/other (Sinhala "one" is 0 and 1); Spanish, French, Italian and Portuguese one/many/other (`many` only for millions:
`1 milhão de passos`); Indonesian other only (a noun does not change after a number: `1 aktivitas`,
`5 aktivitas`). §4 has the rules. Where a string carries two counts (`3 of 7 days`), Arabic uses a
neutral "noun: x of y" form (`الأيام: ٣ من ٧`) that is right for every category.

### 2.7 Numbers, dates and units per locale

Decimal comma (`6,4 km` in Polish, German, French, Italian, Dutch, Russian), grouping with a no-break space (`12 345`), the
24-hour clock and the day-month order (`6 gru`, `Dec 6` in US English), week start (Monday in Poland), Arabic-
Indic digits. All of it comes from the locale through `Format` (§3); nothing is hard-coded.

### 2.8 Text on share images

The share image is rendered on the phone in the app's language: title (the activity name as Garmin has it),
the date (§3.3 skeleton, upper-cased with the locale's rules: `Format.locale()`), metric labels and the
attribution "Data from Garmin <model>". Rules: labels get the same two-line budget as on screen; the image's
fixed pixel size means **auto-size down to 85 %, then ellipsize** (never clip); in RTL the text block aligns to
the right and the route map does not mirror. Every new language gets a render of the share image
(`share-image` in the QA screenshots job) before it ships (§7).

### 2.9 Font size 200 %

Android 14+ scales non-linearly up to 200 %. With +40 % German text at 200 % font, every fixed-height
container breaks first. Rules: heights wrap content; cards put side by side only what fits and the
rest below; tiles take a row each; nothing uses `maxLines = 1` without
`TextOverflow.Ellipsis` and a content description that carries the full text. Narrow phones (320 dp) and the
thresholds shared with large fonts: `android/docs/design.md` §4.1 (`core/ui/CompactLayout.kt`).

## 3. Formatting

### 3.1 One formatting locale

`core/ui/AppLocale` returns the locale numbers and dates are written in: the first shipped language in the
phone's list **with its region and Unicode extensions** (`pl-DE` keeps German region data, `-u-nu-latn`
stays), or **English with the first entry's region** when no shipped language matches (`de-DE` → `en-DE`:
English month names next to English words, but the German decimal comma). A language chosen for the app (§1.1)
takes the place of the matched entry: its language and script with the region and extensions of the phone's first
entry (`pl` on a `de-DE` phone → `pl-DE`, `zh-Hant` on `zh-CN` → `zh-Hant-CN`, `-u-nu-arab` stays), unless that
region reads as the other variant of a regional language (§1.2): `pt-PT` on an `en-US` phone stays `pt-PT`, since
`pt-US` has Brazilian formats, while `pt-BR` on `en-US` gives `pt-US`. The phone's
list is the **system** list (`LocaleManager.systemLocales`, `Resources.getSystem()` on Android 12), never the
process default, which a per-app language replaces and which then has no region. Without this rule a German phone
would show `So., 6. Dez.` inside an English screen. `Format.locale()` is the only accessor; code never calls
`Locale.getDefault()` for display.

### 3.2 Unit symbols and compact units

`unit_symbol_*` strings (km, mi, m, ft, yd, km/h, mph, /km, /mi, kg, lb, ml, fl oz, °C, °F), `unit_h`/`unit_m`
(compact durations `7h 05m`; Polish `7h 05min`, Dutch `7u 05min`, Korean `7시간 05분`, Sinhala `පැ 7 මිනි 05`, Tamil `7மணி 05நி`), `unit_bpm`, `unit_kcal`, `unit_min` and `format_thousands`
(`12k`; Polish `12 tys.`, Italian `12 mila`) are string resources. `Format` reads them through `FormatSymbols`, which
`MainActivity` loads on every start (an activity restarts on a language change); `MeasureUnit.symbol` reads
`UnitSymbols`. Screens never append a unit symbol literal.

**Hours and minutes** have one rule, in `Format`, for large numbers, lines, stages and what a screen reader says. A
sleep time, a stage or an average goes to the nearest minute (`Format.duration`, `spokenDuration`), so a night of
6:46:40 is `6h 47m` on every screen, and its stages add up to it (`NightMinutes`). The time of an activity drops its
seconds (`Format.activityDuration`, `spokenActivityDuration`), so that `1h 19m` agrees with its clock, `1:19:48`.

### 3.3 Dates: CLDR skeletons

Dates use `Format.date(value, DateSkeleton.X)`: ICU's `DateTimePatternGenerator` picks the locale's pattern for
the skeleton (`MMMd` → `6 Dec` en-GB, `Dec 6` en-US, `6 gru` pl, `12月6日` ja; `yMMMM` → standalone
`grudzień 2026`). Fixed patterns such as `"d MMM"` are not allowed outside `DateSkeleton`'s JVM fallback.
Weekday and month names come from `Format.weekday` / `Format.monthName`.
Ranges go through `Format.dateRange(start, end, skeleton)` on ICU's `DateIntervalFormat`, which writes the
fields both ends share once, in the locale's order and with its separator: `1–7 Dec` en-GB, `Dec 1 – 7` en-US,
`1–7 gru` pl, `12月1日～7日` ja, `12月1日至7日` zh, `12월 1일~7일` ko. A day has a leading zero only where a date alone has one:
CLDR's Italian ranges would give `01–24 dic` (`DateRangeDaysTest`). Used by the Week title and the Activities filter
(`PeriodTitles.week`), the Trends header and the metric range. The caller picks a skeleton with the year
(`yMMMd`) when the year must show. On the JVM `Format.fallbackRange` joins fixed patterns (`1 – 7 Dec`);
`CjkResourcesTest` checks the real ICU output on Robolectric.

### 3.4 Digits

Numbers are formatted by `NumberFormat`/`String.format` with `Format.locale()`, and java.time formatters get the
locale's `DecimalStyle` (java.time prints Latin digits otherwise, which would put `6 ديسمبر` next to `١٢٣`).
`Int.toString()`/string templates of numbers are not allowed in UI text; use `Format.integer`, `Format.digits`
or a placeholder in a string resource (Android's resource formatting also writes the locale's digits). A string
resource never writes a number itself, in any language: fixed numbers in prose (`0–100`, `7 or more hours`, the
`150` intensity minutes, `Last 30 days`) are placeholders filled through `Format` from the constant the app
computes with (`GuideNumbers` for the shared guide numbers), and a translation keeps the grammar that number
needs. Only names keep their digit (`VO2max`, `SpO2`).

## 4. Plurals

- Every count in text is a `<plurals>` resource with **every** category the language needs (checked by
  `StringResourcesTest`): English one/other, Polish one/few/many/other.
- The quantity is the number the noun agrees with. Write the plural around that number, and check which
  argument the code passes (`trends_coverage_days` agrees with the total, `%2$d`).
- Android plurals take whole numbers only. Values with decimals (spoken units `6.4 kilometers`) use a separate
  `_fraction` string, because many languages have a fraction form that no whole number reaches (Polish
  `6,4 kilometra`); `Format.pluralQuantity` decides (null = has decimals). Where decimals below 2 are singular
  (`unit_spoken_below_two_singular`: French `1,5 kilomètre`, Brazilian `1,5 quilômetro`, not European Portuguese),
  spoken units read them with the plural's "one" form.
- Never build a plural in code (`if (n == 1)`), never pass a fixed quantity. The one exception is
  `core/ui/UnitsText.kt`, which picks the form of zero and of decimals by the two `unit_spoken_…` flags.
- A spoken unit is written in the form that stands after a number alone (Polish `1 sekunda`). A sentence that would
  need another case puts it after a colon (`szybciej niż średnio, różnica: %1$s`) or in brackets.
- Parts are joined by a string resource, never by `", "` or a space in the code: lists and sentences for TalkBack
  through `core/ui/SpokenText.kt` (`spokenParts`, `spokenSentences`; Chinese `，`, Arabic `،`), the parts of a time by
  `unit_spoken_duration_join` (Arabic `ساعتان و5 دقائق`). A noun with its number is one string per noun
  (`act_lap_number`: Chinese `第 3 圈`, but `第 3 个间歇`). A difference is said as "more" or "less", never with a sign,
  which a screen reader may skip.
- **Short labels are read in whole words.** A label may be short on the screen ("Avg HR", "Tętno spocz.", "Ø Pace");
  TalkBack reads "Average heart rate", "Tętno spoczynkowe", "Durchschnittliche Pace". `R.array.spoken_labels`, next to
  the spoken units in `strings_units.xml`, holds the pairs: a reference to the label, then its spoken form, with the
  same placeholders. Every language has its own list, with its own short labels, and an empty one where it writes whole
  words; without one it would read the English list. `values-b+pt+PT` takes the list of `values-pt`. `spokenList`,
  `spokenParts`, `WholeWordsText` and `ConnectedChoiceRow` look every label up (`core/ui/SpokenLabels.kt`); a label with a
  value in it goes through `spokenLabel`, a plain `Text` takes `Modifier.readInWords`. A text for the screen is
  joined by `listText`, which changes nothing.
  - What a person wrote is read as written: an activity or a workout step called "Max" goes through `spokenNamed` or
    `listText`, never through the pairs.
  - A label with a value and a unit has a pair in every language as soon as it has one in any (`act_zones_source_default`,
    `metric_legend_usual_band`): nobody hears the symbol where others hear the words. Portugal has the Brazilian pairs, so
    their words fit both.
  - Names known by their letters stay as they are: HRV (HFV, VFC, ВСР), REM, SpO2, VO2max, SWOLF. The letters are the
    name of the value on every screen and in its explanation, and a screen reader says them as they are said.
  - A new abbreviation goes into `testing/Abbreviations.kt`; a label with one and without a pair fails
    `SpokenLabelsTest`.
- Zero: in Portuguese and French CLDR "one" covers 0, so a plural reads 0 in the singular ("0 minuto"). Code
  handles 0 where it is spoken: a time that rounds to 0 minutes reads "under a minute" or "no time"
  (`spokenNoMinutes`), and spoken units read 0 with their `_fraction` text where `unit_spoken_zero_plural` is
  true (Portuguese "0 metros", "0 minutos"; French keeps "0 mètre").
- Gendered agreement (Polish `to okrążenie` / `ten zjazd` / `ta fala`): strings that combine a noun from
  another string with an adjective use a colon form (`Statystyki tylko dla: %1$s`), and second-person text avoids gendered
  past tense (`Sen trwał krócej…`, not `Spałeś…`): the app does not know the user's gender.
- Dutch measures stay singular after any number (`6,4 kilometer`, `2 uur`, `25 jaar`), while `minuut`, `seconde` and
  counted things do not (`5 minuten`, `3 golven`), so several of its plurals have the same text twice.
- Korean particles depend on the last sound of the word before them (`3이`, `2가`; `7킬로미터를`, `5분을`), so none with
  two forms (은/는, 이/가, 을/를, 과/와, 으로/로, 이에요/예요) stands behind a placeholder: the string takes a particle with
  one form (에, 의, 보다, 부터, 까지), a noun in between (`%1$s 값이 없는 이유`), a colon or brackets (`StringResourcesTest`).
  A counter follows its number without a space: `28일`, `활동 5개`, `9,000걸음`; so does a unit that is a
  counter (`100분`, `38세`; `unitGap`).
- Sinhala has one form of a noun for every number, so "one" and "other" have the same text, with the number in both
  ("one" covers 0 too). The endings behind a number are ones that any number takes: `දින 7ක`, `100න්`.
- A Tamil case ending depends on the last sound of its word (`3-இல்`, `5-இல்`, but `மூன்றில்`, `ஐந்தில்` when read), so none
  stands behind a placeholder: the string takes a word that follows any value (`%1$s முதல் %2$s வரை`, `%1$s அன்று`,
  `%1$s மணிக்கு`), a colon or brackets. The exceptions are 100 and zone 1 (`StringResourcesTest`).
- Agreement with a time or a duration: Spanish and Portuguese say `a las 2:10` but `a la 1:10`, so no article stands
  before a placeholder for a time; the string uses a colon or brackets (`medición: %1$s`, `Máx. %1$s (%2$s)`;
  `StringResourcesTest`). In Italian the article depends on every number (`alle 2:10`, `all’1:10`; `il 7`, `l’8 dicembre`; `i 12`, `gli 11 mesi`),
  so none stands before a placeholder: `alle ore %1$s`, `Da %1$s a %2$s (%3$s)`, `tutti e %2$s i mesi`. Exceptions are
  a year and the 90 days of VO2max (`StringResourcesTest`). The words for "about" before a duration are ones that ask for no case or number.

## 5. Shipping a language (infrastructure)

- `res/values-<lang>/strings*.xml` — the same file names as `values/`. Each starts with a header comment that
  names the language and says "Translated with AI (rules: docs/ux-i18n.md).", followed by notes for whoever edits
  the file (terms, placeholders, plural forms). Every translated file says it, no English file does, and a fix
  keeps it (`StringResourcesTest` checks this).
- `res/xml/locales_config.xml` (`android:localeConfig`), `AppLocale.SHIPPED`, and
  `androidResources.localeFilters` in `app/build.gradle.kts` list the same languages (checked by
  `StringResourcesTest`). `localeFilters` names each translation by its folder's qualifier (`pt`, `b+pt+PT`,
  `b+zh+Hans`, `in`): aapt2 keeps a folder with a region only for a filter with that region, and a folder
  with a script only for a filter of that script (`zh` implies Hans), so `pt` alone would drop `values-b+pt+PT`
  and Portugal would read Brazilian (`PackagedLanguagesTest` checks every shipped language on the packaged
  resources). `b+pt+PT` also keeps the libraries' `values-pt-rPT` (Compose and Material in European Portuguese);
  AndroidX's `values-pt` is Brazilian, like ours. MapLibre ships Portuguese only as `values-pt-rPT`, so a Brazilian
  or bare `pt` phone would read its attribution label, map description and no-browser error in
  European Portuguese: the app's `values-pt/library_maplibre.xml` defines those keys in Brazilian Portuguese (an
  app resource replaces the library's of the same name), and `values-b+pt+PT/library_maplibre.xml` corrects the
  one whose European text is wrong. These files hold library keys, so they are not named `strings*` and are
  not in `values/` (`PackagedLanguagesTest` checks the three variants). `localeFilters` also drops other languages' library strings (Compose, Material), so an English
  screen never shows a German "Abbrechen".
- `translatable="false"` for names and fixed text (`app_name`, `app_wordmark`, `beta`, the map credit, the
  language names `language_name_*` of the picker, §1.1).

## 6. Testing

- **Pseudo-locales** in debug builds (`isPseudoLocalesEnabled`): `en-XA` (`[Ţĥîš îš ļöñĝéŕ one two]`, +30–50 %,
  accents) finds hard-coded text (anything not bracketed) and truncation; `ar-XB` mirrors every layout with
  English-like RTL text and finds left/right paddings and unmirrored icons. Enable: Developer options →
  Languages → add "English (XA)" or "Arabic (XB)". Check every screen at 100 % and 200 % font.
- **`StringResourcesTest`** (CI, JVM): translated keys exist in English and are translatable; placeholders match
  English (index and type); strings with two or more placeholders number them; plurals have every CLDR form;
  no duplicate or unused keys; the three shipped-language lists agree; a regional overlay (`values-b+pt+PT`) only
  overrides keys of its base, each with a different text, in the file of the same name; every translated string file's header
  says "Translated with AI"; French, Italian and Dutch text uses the typographic apostrophe ’, never `'`; French a narrow no-break
  space (U+202F, written as the character) before `; : ? !` and inside « » (`Pourquoi ?`, `« Plage »`), so the
  mark never wraps alone onto the next line; times (`12:30`) and URLs keep their colon; no text writes a digit
  outside its placeholders (§3.4). It does **not** require complete translations (fallback to English is
  intended).
- **`AboutTextNumbersTest`** (Robolectric): the "About this metric" texts and the guide numbers in Arabic (Egypt)
  have Arabic-Indic digits and no Latin ones, and in German Latin digits.
- **`ZeroSpokenCountsRenderTest`** (Robolectric): spoken counts of zero in English, Portuguese and French (§4):
  "under a minute" and "no time" for heart-rate zones, "0 metros" in Portuguese, "0 mètre" in French.
- **`CountPluralsTest`**, **`IntensityInsightPluralsRenderTest`** and **`DaysAtGoalPluralsRenderTest`**
  (Robolectric): counted days, years, points and minutes read in the form of their number in English and
  Polish ("1 intensity minute", "0 of 1 day at goal", "22 lata"), including plurals that agree with a later
  argument (§4), whose call sites pass that argument as the quantity. Android Lint's `PluralsCandidate`
  check flags a new English `<string>` that puts `%d` before a word.
- **`ValueSentencesTest`** (Robolectric): a sentence with a time or a date never ends in two full stops. The 12-hour
  marker has its own in some languages and regions ("3:42 p. m."), and so have short months ("5 déc.") and the Russian
  year ("2026 г."), so a text puts the value in brackets or before other words, or ends without a full stop.
- **`StringsTagTest`** (JVM) and **`LanguageGroupTest`** (Robolectric): which language Settings →
  Language reports (`en` for English, `en-DE`, unshipped languages and pseudo-locales), the App language row and
  the note and report rows in English and in a translation.
- **`AppLocaleChoiceTest`** (JVM): the formatting locale for a chosen language against the phone's list, stale
  choices, and the language Automatic names. **`AppLanguageTest`** (Robolectric, API 31 and 33+): the platform
  per-app language round trip, no picker on Android 12, and the region from the system list.
  **`LanguagePickerTest`** (Robolectric): names, order, radio semantics, locale-tagged names and the Arabic RTL
  layout. **`LanguageNamesTest`** (JVM): every shipped language has a name and a place in the picker order.
- **`CjkFormatTest`** (JVM): Chinese script matching, the range fallback, the CJK type scale (text locale,
  strict line breaks, phrase breaks in Japanese and Korean), locale digits in the swim pace unit.
- **`CjkResourcesTest`** (Robolectric, in the normal run): Chinese/Japanese/Korean string resolution per region after
  `localeFilters`, and ICU date ranges in en, pl, ja, ko and zh.
- **`PackagedLanguagesTest`** (Robolectric, in the normal run): every tag of `AppLocale.SHIPPED` shows its own
  folder's strings after `localeFilters`, and the libraries' strings (Compose, Material) in its language, Chinese
  in its own script; a `pt-PT` phone shows an override and falls back to the base for the rest, a `pt-BR` or bare
  `pt` phone shows the base, and pinned Brazilian strings stay as they are.
- **`TallScriptTextTest`** (Robolectric): every letter of the Sinhala and Tamil strings has a glyph in the system fonts,
  and the lines of every text style have room for their vowel signs (§2.4).
- **`I18nFormatTest`**: the formatting locale, Polish numbers/dates/compact units, Arabic-Indic and Latin digits,
  `pluralQuantity`, bidi isolates (Arabic only), RTL locales, the system font for Arabic. On the JVM ICU is a
  stub, so date skeletons use their fallback patterns there.
- **`NumberFormatRulesTest`** (CI, JVM): the UI code (`core/ui`, `feature`, `navigation`) formats numbers only
  through `Format`: no `String.format`, no number pattern `.format(...)` without `Format.locale()`, no
  `DecimalFormat` or `NumberFormat` without a locale, no `toString()` on rounded or counted numbers and no `abs(…)`
  in a string template (§3.4).
- **`SpokenTextLanguagesTest`** and **`MetricSpokenUnitsTest`** (Robolectric): what TalkBack reads joins its parts as
  Chinese and Arabic do, and a unit has the form of its number in Polish, Russian, Arabic, French and Portuguese.
- **`SpokenLabelsTest`** (JVM): every label with an abbreviation of its language has a spoken form in whole words with
  the same placeholders, in every language. **`SpokenLanguagesTest`** (Robolectric): screens in
  every language hand TalkBack no listed abbreviation, no sign and no unit as a symbol
  ([spoken-transcripts.md](../android/docs/spoken-transcripts.md)).
- **`ActivityRowLocaleTest`** (Robolectric): an Activities row's distances in German, Polish, French, English and
  Arabic (`1,7 km`, `1.500 m`; Arabic-Indic digits and unit symbols in Arabic), with the formatting locale and unit
  symbols loaded as `MainActivity` loads them.
- **`ArabicSentencesTest`** (Robolectric): the pages of the app and the share image in Arabic with both digit sets; every
  text and chart marker is drawn in its reading order. **`ArabicValuesInStringsTest`**: the same for each Arabic text that
  takes a value with letters, after a bare number, and that it needs `Bidi.inSentence` for it. A new text of this kind goes
  into its list.
- **`PlotSpanTest`**, **`ReferenceLabelsTest`**: chart x mapping, axis/label sides and tap mapping in LTR and RTL.
- **`RtlRulesTest`** (CI, JVM): directional Material icons only from `Icons.AutoMirrored`, no absolute
  left/right layout APIs, custom vector art not auto-mirrored, every chart file maps x through the layout
  direction, RTL strings that start with Latin or a placeholder carry the RLM, RTL unit symbols are distinct.
- **`RtlPreviewRenderTest`** (Robolectric, on request: the "RTL previews" workflow): renders every chart in
  `ar-XB` next to the same chart forced LTR, saves the sheet (`app/build/rtl-previews/`) and fails when a
  chart's time axis does not start at the start edge.
- The **QA screenshots** job, `share-image` included, for every new language (§7).

## 7. Checklist for a new language

1. Strings: every `values/strings*.xml` file translated into `values-<lang>/` (or `values-b+zh+Hans/`; a second
   regional variant of a shipped language only as overrides, §1.2), the
   "Translated with AI" header comment at the top (§5); plural forms per CLDR;
   placeholders unchanged; no gendered second person. The AI note and the report row (§1) say "Translated with AI"
   and "Report a translation mistake" in the language, not the English source's "Written with AI" and "Report a
   text mistake".
2. Register: `locales_config.xml`, `AppLocale.SHIPPED`, `localeFilters` (the folder's qualifier), and the plural
   forms in `StringResourcesTest.PLURAL_FORMS` if the language is new there; its own name (`language_name_*`) and
   its place in the picker order (`LanguageNames`, §1.1).
3. Unit symbols (§3.2) and compact durations in the language's convention; `format_thousands`; the spoken forms of its
   short labels (`spoken_labels`, §4) and its abbreviations in `testing/Abbreviations.kt`.
4. Font: Latin/Cyrillic/Greek keep Roboto Flex; Arabic, CJK, Sinhala and Tamil use `FontFamily.Default` for text (§2.2
   to §2.4), the last two with higher lines.
5. Dates: no fixed pattern left for the screens it uses; ranges via `DateIntervalFormat` (CJK).
6. RTL only: charts mirror their x axis, mixed numeric runs are isolated, `ar-XB` pass on every screen.
7. Run: unit tests, `en-XA` and the language itself at 100 % and 200 % font on Today, Trends (both lengths), metric
   detail, Activities (filters), activity detail (stats, laps, charts, zones), Share (all formats), Settings,
   Login; the share image (`share-image` in the QA screenshots job); a translated README (`docs/readme/`, CONTRIBUTING.md "README and its translations").
8. The pull request that adds the language lists it in its "Owner check" section; the owner checks the language
   on a phone.

## 8. Text from Garmin

Every value the UI shows from the Personal API, and how it is shown:

| Value | Kind | Shown as |
|---|---|---|
| `activityType.typeKey` (`wakesurfing`, `lap_swimming`, `wakeboarding_v2`) | code | `act_type_*` string (44 known types, version suffix ignored); an unknown code as English words (`ice_skating` → "Ice skating"); the activity list and Today rows use it when an activity has no name  |
| Activity group (from `typeKey`) | code | `trends_group_*` |
| `activityName` | free text | as is, in whatever language it comes |
| `locationName` | free text | as is (share image, activity header) |
| Device model (FIT product id → `GarminProducts`, build-time table; off = plain "Garmin") | proper name | as is ("fenix 8 Solar") inside the translated "Data from Garmin %1$s" |
| `metadataDTO.manufacturer` | code | only decides "Data via Garmin Connect" (never shown) |
| Sleep `sleepScores.overall.qualifierKey` (EXCELLENT/GOOD/FAIR/POOR) | code | `today_sleep_*` / `metric_sleep_*`; unknown → hidden |
| HRV `hrvSummary.status` (BALANCED/UNBALANCED/LOW/POOR) | code | `hrv_*`, one short word or phrase that fits a vitals tile (`ux-home.md` §5.6); unknown or NONE → "Building baseline", "Learning" on the tile |
| Sleep need `feedback`, `sleepHistoryAdjustment`, `hrvAdjustment`, `napAdjustment`, `trainingFeedback` (INCREASED/DECREASED/…) | code | `metric_sleep_need_*` notes; unknown → no note |
| `sleepAlignment.status` | code | `sleep_coach_timing_*`; unknown → hidden |
| Body Battery event `eventType` (SLEEP/RECOVERY/ACTIVITY/NAP) | code | `metric_event_*`; unknown → "Event" |
| Stress level | number | Saltboard's own band words (`trends_stress_*`), by the ranges of `health.md` §2 |
| HR zones `sport`/`trainingMethod` | code | not shown |
| FIT workout `stepName` | free text (the user's workout) | as is; empty → `act_step_*` role word |
| Not used on screen: `trainingEffectLabel`, `aerobicTrainingEffectMessage`, `sleepScoreFeedback`, `sleepScoreInsight`, `feedbackPhrase`, `bodyBatteryValueDescriptorKey`, `stressQualifier` | codes | If a screen ever shows one, it maps it to strings with an English fallback like the rows above; never the raw key |

**`Accept-Language`**: a probe of the Personal API fetched the activity list, an activity, daily summary, sleep (one night and a range), HRV, Body Battery,
stress, VO2max, fitness age, wellness activities and HR zones with `en-US`, `pl-PL`, `de-DE`, `ja-JP` and
`ar-AE`: no response carries `Content-Language` and **no string field changes** with the language. Every text
field is a code or free text, so the app sends no `Accept-Language` and translates the codes itself. Check again when
Garmin updates the Personal API.

## 9. Known limitations

- The Open-source licences screen keeps licence names and component descriptions in English (legal text, as
  the licences themselves).
