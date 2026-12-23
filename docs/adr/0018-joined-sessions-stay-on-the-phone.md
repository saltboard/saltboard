# 0018. Joined sessions: the first data a person creates in the app

**Status:** Accepted

**Date:** 2026-12-23

## Context

Everything Saltboard stores is either a copy of what Garmin has (it can be deleted and loaded again) or a setting.
Friends who take turns behind a boat record one outing as two or three activities, and want one share image of it.
Which activities belong together is something only the user knows, and Garmin Connect has no place for it that the
app could read; writing to Garmin is ruled out (AGENTS.md: a read-only companion). So the app has to remember it.

## Decision

- **Joining changes nothing in Garmin Connect.** An outing is a group of activities inside Saltboard; every
  activity stays as recorded, and counts of activities do not change.
- **Stored are activity ids only**, `{"version":1,"joined":[[id, id]]}` in `files/outings.json`: no name, time,
  place or number. Those come from Garmin's data when an outing is shown.
- **Outside the response cache.** "Clear saved data" and the cache janitor delete what can be loaded again; the
  joins cannot, so both leave them alone, and the app says so after clearing.
- **Sign-out deletes them** like everything else, through a `LocalDataWiper` and the `SessionFence`, and the
  sign-out dialog names them. There is no backup and no export (`allowBackup="false"`).
- **Only Garmin's 404 for an activity takes it out of its outing.** Being offline, a 429, a server error or a list
  without the activity never does, because nobody could restore the join. An outing with one activity left is none.
- **One interface**, `data.repository.OutingRepository`, with one edit at a time that returns the state before it,
  which is all "Undo" needs.

## Consequences

- Signing out and in again, or a new phone, loses the joins. That is the price of keeping no copy anywhere.
- A damaged file, or one of a newer version after a downgrade, reads as no joins.
- Later data a person creates (notes, for example) follows the same rules: its own small file outside the cache,
  a wiper, a line in `PRIVACY.md`, kept by "Clear saved data" and named in the sign-out dialog.
