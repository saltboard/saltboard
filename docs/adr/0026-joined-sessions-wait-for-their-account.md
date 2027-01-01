# 0026. Joined sessions wait for their account after a change of the key

**Status:** Accepted

**Date:** 2027-01-01

## Context

Joined sessions exist only on the phone ([0018](0018-joined-sessions-stay-on-the-phone.md)). Every key expires after at
most a year, and a key that Garmin rejects signs out by itself ([0013](0013-auth-failures-routed-once.md)); "Replace key"
signs out too. Most people then sign in to the same account again, and what they joined cannot be loaded from anywhere.
Keeping it means that something of a person stays on the phone without a key, so the next account must never get it.

## Decision

- **A rejected key and "Replace key" set the joined sessions aside; "Log out" deletes them.** Everything else goes in both
  cases. Setting aside is part of the guarded step that ends the session (`SessionFence.end`), before the key goes. If it
  fails, they are deleted.
- **No screen shows them until the account is confirmed.** Garmin's activity list names the owner of every activity. A list
  counts only when all rows have the same owner, and it is settled before anybody gets the list: the same account brings
  them back, another one deletes them at once, a list without one owner changes nothing. No request is made for this.
- **Stored is a code of the account, not its number**: HMAC-SHA256 with a key of its own that never leaves the Android
  Keystore. A plain or salted hash could be reversed by trying all numbers. The code exists only while there are joined
  sessions and is never logged. An installation without a code learns it from the saved lists before the session ends.
  Without an account or without the key of the code, the sessions are deleted when the key changes.
- **30 days**, by the app's clock, from the first time they were set aside; checked when the app is opened and before they
  come back. A date more than a day in the future, after the clock was set back, counts as over.
- **One file as before** (`files/outings.json`, `version` 1, optional fields `account` and `aside`). An older version of the
  app ignores the fields, so it shows nothing that is set aside, and its sign-out deletes the file.
- **Login says that they are there** and can remove them, whatever led there and also after a restart.
- **An error belongs to the session its request began in**, so a late one never ends the next session.

Rejected: the plain account number, the contents of the token, encrypting the ids as well (the app's private storage
guards them as before), a worker for the time limit, and keeping anything else.

## Consequences

- For up to 30 days, and longer if the app is not opened, ids of activities and the code stay on the phone without a key.
  `PRIVACY.md` names them and every way to remove them.
- Who wants nothing left uses "Log out" or the button on Login, or uninstalls the app.
- Sessions joined while others still wait are merged when the account is the same; the newer choice wins. If the key changes
  again before the account is confirmed, they go and the earlier ones keep waiting.
