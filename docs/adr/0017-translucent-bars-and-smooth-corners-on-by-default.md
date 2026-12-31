# 0017. Material 3 Expressive; translucent bars and smooth corners are on by default

**Status:** Accepted; the part on translucent bars is superseded by [0019](0019-standard-bars-by-default.md),
whose default is superseded by [0023](0023-translucent-bars-by-default.md); the part on smooth corners is narrowed to
rounded rectangles by [0024](0024-round-ends-and-smooth-corners.md)

**Date:** 2026-12-18

## Context

The Android app should feel native and current. Material 3 Expressive (M3E) adds shape morphing, an expressive motion
scheme, emphasized type and new components on top of M3. [0008](0008-m3-expressive-translucent-bars-opt-in.md) made a
translucent, blurred navigation bar floating above the content an opt-in experiment. It now has its own contrast
tests, a frosted fallback and the smooth-corner style (#42) next to it, and the owner prefers both looks to the plain
M3E chrome (#236).

## Decision

- The Android UI follows **Material 3 Expressive** everywhere: M3E components, shapes, `MaterialTheme.motionScheme`
  and emphasized typography, not plain M3 or custom look-alikes (`android/docs/design.md`).
- Experimental M3E APIs are opted into only in `core/ui/components/SaltboardExpressive.kt` and, for the type scale,
  `core/ui/theme/TypeRoles.kt`, so an API change touches one file; verified API names are listed in `android/docs/design.md` §12.
- **Translucent bars** and **Smooth corners** stay experimental switches (Settings → Appearance), **on by default**:
  a fresh install, and anyone who has never changed a switch, gets both; a stored choice, off included, is kept.
  They change only the navigation layer and how corners are drawn; with both off the app is plain M3E and must look
  complete (`android/docs/translucent-bars.md`, `android/docs/design.md` §2.3).

## Consequences

- Some APIs need opt-ins and can change between material3 releases; CI is the compile check.
- Translucent bars keep their contrast tests and fallback, and either look can be removed without touching the M3E
  look underneath.
- The default renders (previews, QA screenshots without `app_settings`) show both looks; the plain M3E look needs
  `use_translucent_bars=off, use_smooth_corners=off`.
