# 0008. Material 3 Expressive; translucent bars are opt-in

**Status:** Superseded by [0017](0017-translucent-bars-and-smooth-corners-on-by-default.md)

**Date:** 2026-12-10

## Context

The Android app should feel native and current. Material 3 Expressive (M3E) adds shape morphing, an expressive motion
scheme, emphasized type and new components on top of M3. A translucent, blurred navigation bar floating above the
content is an experiment; it costs legibility work and has platform limits.

## Decision

- The Android UI follows **Material 3 Expressive** everywhere: M3E components, shapes, `MaterialTheme.motionScheme`
  and emphasized typography, not plain M3 or custom look-alikes (`android/docs/design.md`).
- Experimental M3E APIs are opted into only in `core/ui/components/SaltboardExpressive.kt`, so an API change touches
  one file; verified API names are listed in `android/docs/design.md` §12.
- **Translucent bars** are an opt-in experimental look (Settings → Appearance), off by default. M3E stays the default
  and must look complete without it (`android/docs/translucent-bars.md`).

## Consequences

- Some APIs need opt-ins and can change between material3 releases; CI is the compile check.
- Translucent bars have their own contrast tests and fallback; it can be removed without touching the default look.
