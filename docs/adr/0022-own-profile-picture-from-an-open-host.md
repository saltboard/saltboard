# 0022. The own profile picture, the one request without a fixed host

**Status:** Accepted

**Date:** 2026-12-24

## Context

Garmin knows the picture a person chose for the own profile, and every activity list the app reads names its web
address. Showing it makes Me and the settings recognisable at once. The address leads to a server that is not on the
app's fixed list of hosts (`privacy/hosts.txt`, [ADR 0007](0007-no-tracking.md)): today Amazon S3 (`s3.amazonaws.com`).
Garmin documents neither the host nor what an account without a picture gets, and can move the pictures any day.

## Decision

- **A setting, off by default:** "Show my Garmin profile picture". While it is off nothing is asked for and nothing is
  kept. Its hint names the server and what it learns: the IP address and the address of the picture.
- **The address decides, whatever its host.** A list of allowed hosts would break without notice when Garmin moves the
  pictures, and an entry for Amazon would allow every file of every Amazon customer, so it would promise more than it
  holds. This is the **only exception** to the fixed list. It holds for this picture, while the setting is on, and for an
  address from the account's own activity list, which came from the pinned Garmin host. No request is made to Garmin
  for it, and an activity's own answer, which names the picture of whoever recorded it, is not used. That the list is the
  account's own is what the search is for; Garmin gives no document that says so, hence a list whose rows name different
  owners is ignored.
- **A client of its own** (`data/picture/PictureHttp`): no key, token, cookies, cache or log, and OkHttp's ordinary
  User-Agent instead of the app's. HTTPS on port 443 only, no user info, no bare IP address. A name that resolves to an
  address inside the phone or a local network is refused in the client's own DNS lookup, so the checked address is the
  one connected to. At most three redirects, each checked in the same way; 2 MB and 20 seconds for everything. Behind a
  proxy nothing is loaded, because the app could not see where the proxy connects to.
- **A file from the internet is not trusted:** PNG, JPEG or WebP by its first bytes, sides of at most 4096 px, read
  before any pixel, and read to its end. Kept is a small picture drawn anew, so no metadata, and only a hash of the
  address. Garmin's saved activity answers hold the address with the setting on or off, as they always hold a whole answer.
- **No picture is a normal case:** a missing field, null, an empty text and anything that is no such address show the
  glyph without an error.
- **Loaded once**, again when the address in the newest list changes. After any request the next one comes at the
  earliest an hour later, and after a week for an address whose server said no; only when the app reads activities
  anyway, so there is no timer.
- **Deleted** by the setting, "Clear saved data", "Reset to defaults" and sign-out, also while it is loading. Sign-out
  turns the setting off: the next account decides for itself. So does "Reset to defaults", as off is the default.
- **Shown in the app only**, never in a shared image, a notification, a log or a backup. The developer options' network
  log lists the requests to Garmin, so this one is not in it, and the address is masked in the answers it keeps.

## Consequences

- With the setting on, a server the project does not know in advance sees the IP address, the time and which picture is
  loaded, so whose it is. `PRIVACY.md`, the setting and Settings → Data and privacy say so.
- The rule stays checkable: `privacy/hosts.txt` names the exception in a comment and gets no entry, so the source may
  still not name another host, and `OpenHostRulesTest` fails when another part of the app builds an HTTP client or uses
  this one.
- A picture that Garmin replaces under the same address is not noticed until the setting is turned off and on.
- Another feature that needs an open host is a new decision, not a second use of this one.
