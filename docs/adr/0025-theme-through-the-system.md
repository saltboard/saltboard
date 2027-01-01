# 0025. Theme: one stored choice, handed to the system's night mode of the app

**Status:** Accepted

**Date:** 2027-01-01

## Context

The app follows the phone's light or dark theme. In bright sun the light theme reads better, in bed the dark one, whatever
the phone is set to (#370). Dark is not one flag in the app: the colours, the map style, the "Match theme" style of a
shared image, the system bars and the window of the start screen each read the configuration. A choice kept inside Compose
would miss those outside it. AppCompat's night mode needs `AppCompatActivity`, another theme and a dependency.

## Decision

- **Settings → Appearance → Theme: System | Light | Dark**, System by default.
- **The stored key is the one truth** (DataStore `theme` = `system` | `light` | `dark`; anything else means System). The
  selected button shows the key, never what the configuration looks like.
- **One place hands it to the system**: `SaltboardApplication` collects the key and passes it to
  `UiModeManager.setApplicationNightMode` through `core/ui/AppNightMode`, at every start and after every change. Settings
  and "Reset to defaults" only write the key. No permission is needed.
- **No second flag for dark**: everything keeps reading the configuration (`isSystemInDarkTheme()`, `values-night`).
- System is `MODE_NIGHT_AUTO`. The reference describes that mode by the time of day, but for the mode of one app Android's
  source (`UiModeManagerService`, Android 12 and later) maps it to "undefined", which is the phone's theme.

## Consequences

- The system keeps the mode with the app until the app's data is cleared, which also clears the key, so the two go together.
  A cold start, the start screen included, has the right theme before the key is read.
- Passing the same mode again, as every start does, changes no configuration in Android's source and creates no activity again.
- A new choice creates the activity again, like a new app language: screens keep their place through saved state.
- Battery Saver and a phone's own settings that force apps dark work outside the app, and phones differ: a check on a phone.
- Logging out keeps the choice, "Reset to defaults" returns it to System.
