# 0013. Auth failures are routed once, by the data layer

**Status:** Accepted; the wipe amended by [0026](0026-joined-sessions-wait-for-their-account.md): a rejected key keeps the
joined sessions, set aside

**Date:** 2026-12-10

## Context

A rejected, revoked or expired Personal API key must send the user to Login with an explanation and wipe what
sign-out wipes. If each ViewModel handled this itself, every screen would need its own call, and a screen that
forgot it would leave the user on error cards with a dead key.

## Decision

- `GarminApiExecutor`, which every Garmin call (screens, prefetch, `FreshDataWorker`) goes through, reports each
  error with `GarminException.requiresLogin` to `SessionManager.reportAuthFailure()` and then throws it
  unchanged. The classification does not change: `InvalidApiKey` (token exchange 401/403), `Unauthorized` (401
  after one re-exchange) and `NoApiKey`; a data call's 403 stays an ordinary `Http` error.
- `SessionManager` signs out once (deduplicated while a sign-out runs; ignored when no key is stored), sets
  `signOutReason = KeyRejected`, and runs the same wipe as a user sign-out.
- Navigation reacts to `SessionManager.authState` only (`SaltboardApp`): `SignedOut` opens Login and clears
  the back stack. ViewModels and workers never sign out or navigate on an error.

## Consequences

- A new screen gets the Login redirect for free; ViewModels do not take a `SessionManager` for errors.
- Background work signs out too: `FreshDataWorker` waits for the wipe (`awaitAuthSignOut()`) and the next app
  start opens Login. The reason lives in memory, so after a process restart Login shows no explanation.
- Changing what counts as a lost login is one change in `GarminException.requiresLogin`, covered by the
  executor and `SessionManager` tests.
