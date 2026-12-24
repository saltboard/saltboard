# 0009. minSdk 31 (Android 12)

**Status:** Accepted

**Date:** 2026-12-10

## Context

A minimum of Android 15 (`minSdk = 35`), the level the newest phones run, would exclude many phones that are still
in use. Android 12 (API 31) brought dynamic colour (Material You), `RenderEffect` blur and the system splash
screen, which the design relies on; below 31 the app would need a second look and more fallbacks.

## Decision

- `minSdk` is **31**. Every API newer than 31 gets a version check or a fallback; there is no slowdown on newer
  Android versions and no security trade-off: the key and token stay encrypted with the Android Keystore
  (AES-256-GCM, StrongBox when available, API 28+).
- The app code makes no direct platform call above API 31 except `LocaleManager` in `core/ui/AppLanguage`, behind
  a version check ([ADR 0014](0014-in-app-language-picker.md)); the other newer features are either AndroidX-gated
  or manifest attributes older versions ignore:
  - per-app language (`android:localeConfig` and `LocaleManager`, API 33): the in-app language picker of
    [ADR 0014](0014-in-app-language-picker.md); on Android 12 the app follows the phone's language list
    (`AppLocale` picks the first shipped language) and the picker is not offered.
  - predictive back (`android:enableOnBackInvokedCallback`, API 33; animations API 34): Navigation Compose plays a
    plain back transition on Android 12.
  - edge-to-edge (default from API 35): `enableEdgeToEdge()` in `MainActivity` gives the same layout on 31–34.
  - haptics (`HapticFeedbackType.SegmentTick` and friends, API 34 constants): Compose handles the level; older
    versions get a fallback or no tick, never a crash.
  - `android.icu` (`DateIntervalFormat`, `DateTimePatternGenerator`, `DateInterval`) and `java.time` are API 24/26.
  - Kotlin `List.reversed()` can resolve to Java 21's `SequencedCollection.reversed()` (API 35): use `asReversed()`.
- Android Lint's `NewApi` check guards new code; CI fails if `app/lint-baseline.xml` ever contains a `NewApi` issue,
  so a call above 31 is gated, never baselined.
- The unit tests render the navigation bars on API 31 with Robolectric (`ShortNavBarLabelsRenderTest`); at least one
  Android 12 device or emulator is checked before a stable release.
- Android 10–11 (API 29–30) may follow later; it would need a fixed colour scheme instead of dynamic colour, a dark
  theme fallback and a non-blurred translucent bars look.

## Consequences

- More people can install the app; the README says "Android 12 or later".
- New code must not assume API 32+ features without a check (`Build.VERSION.SDK_INT` or `@RequiresApi` with a
  fallback).
