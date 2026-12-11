# 0014. In-app language picker on the platform per-app language

**Status:** Accepted

**Date:** 2026-12-11

## Context

Saltboard follows the phone's language list (`AppLocale`: the first shipped language, else English). Android 13
(API 33) added per-app languages: `android:localeConfig` already lists the shipped languages, so Settings → Apps →
Saltboard → Language works, but that screen is hard to find and does not exist on Android 12 (minSdk 31, ADR 0009).
Switching the language inside the app helps everyday use and checking translations. A second copy of the choice
(in DataStore or through AppCompat, which needs `AppCompatActivity` and an AppCompat theme) would drift from the
system screen and add a dependency.

## Decision

- **Settings → Language → App language** opens a full-screen picker: "Automatic (X)" first (the default; X is what
  the phone's language list gives), then every shipped language written in its own language, in a fixed order
  (Latin, Cyrillic, Arabic, CJK). Nothing on the sign-in screen.
- **The system is the single source of truth.** On Android 13+ the choice is the platform per-app language
  (`LocaleManager.setApplicationLocales`; Automatic is the empty list), so the picker and the system screen always
  show the same choice. Saltboard stores no copy. `core/ui/AppLanguage` (`choice()`, `set(tag)`, `canChoose`,
  `systemLocales()`) is the only caller of `LocaleManager`; features use it, and tests use a fake.
- **Android 12 (API 31–32):** no picker. The row shows "Automatic (X)" with a note that choosing a language needs
  Android 13. No AppCompat, no second locale path.
- **Applying:** the platform recreates the activity; strings, `FormatSymbols`, `Format`, fonts and layout direction
  follow, and the picker stays open in the new language with the choice checked.
- **Formatting locale:** `AppLocale.resolve(system, choice)`: a shipped choice gives its language and script plus the
  phone's region and Unicode extensions (`pl` on a `de-DE` phone → `pl-DE`; `zh-Hant` on `zh-CN` → `zh-Hant-CN`); an
  unshipped or stale choice means Automatic. The region (formatting and the default units) always comes from the
  **system** locales (`LocaleManager.systemLocales` on 33+, `Resources.getSystem()` on 31–32), because a per-app
  language replaces the process default locale and its region with it.
- **Sign-out** resets the choice to Automatic, with the rest of the user's data (AGENTS.md).

## Consequences

- One direct platform call above API 31 (`LocaleManager`, behind a version check in `AppLanguage`); ADR 0009 points
  here.
- Adding a language adds it to the picker: `AppLocale.SHIPPED`, `locales_config.xml` and `localeFilters` stay the
  one list, and a test requires a native name and a place in the picker order for every shipped tag.
- Android 12 users keep following the phone's language; the picker appears when they update to Android 13.
