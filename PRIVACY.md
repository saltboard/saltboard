# Privacy

Last updated: 2027-01-02.

Short version: **Saltboard collects nothing.** There is no Saltboard server, no account, no analytics, no
telemetry, no ads, no crash reporting and no tracking SDK of any kind. Your Garmin data goes from Garmin to
your phone and stays there.

This page describes the Android app as built from this repository. It is checked on every pull request (the
`pr-review` and `security-audit` skills, and the allowlist check of hosts, dependencies and permissions in CI).

## What is stored on your phone

| What | Where | How |
|---|---|---|
| Your Personal API key and the current access token | the app's private storage (`files/datastore/saltboard_secure.preferences_pb`) | **only as ciphertext**: AES-256-GCM with a non-exportable key in the **Android Keystore**. The key is created in **StrongBox** (a separate secure chip) when the phone has one and it works, otherwise in the phone's Trusted Execution Environment (TEE). The key material never leaves that hardware; the app only asks it to encrypt or decrypt. |
| Garmin data (daily summaries, sleep, activities, FIT files) | the app's private storage and cache | plain files readable only by Saltboard (Android app sandbox), so screens open fast and work offline. Size-limited and pruned automatically. |
| Which sessions you joined into one, and which you chose to keep separate | the app's private storage (`files/outings.json`) | only the ids of those activities, no name, time or place. Garmin does not have this, so "Clear saved data" and "Reset to defaults" keep it; "Log out" deletes it. The same file holds a code of your Garmin account, made from the account's number with a key that never leaves the Android Keystore; the number itself is not in it. After a key that Garmin rejects and after "Replace key" they wait for the same account ([below](#joined-sessions-after-a-change-of-the-key)) |
| Your Garmin profile picture, only if you turn it on | the app's private storage (`files/profile-picture`) | a small copy that the app draws itself, without anything else the file held, and a hash of its address, not the address. Turning the setting off, "Clear saved data", "Reset to defaults" and signing out delete it |
| Settings (units, theme, filters) and how far back you loaded your VO2max history (a date) | the app's private storage | no health data; signing out forgets the filters and that date, and turns the profile picture off; "Reset to defaults" resets all of them |
| The app's language, if you choose one | Android's per-app language setting, kept by Android outside Saltboard's storage (also in the system's Settings → Apps → Saltboard → Language), so the backup rules below do not cover it | no personal data; reset to Automatic by "Reset to defaults" and on sign-out |
| Map tiles | the app's private cache | cached by the map library; "Clear saved data", "Reset to defaults" and signing out delete them |
| Share images you create | the app's private cache | only when you tap Share; cleaned up automatically. "Save image" instead puts a picture in your phone's gallery ([Share images](#share-images)) |
| The network log of the developer options, only if you turn them on | the app's **memory only**: never written to storage, never in a backup | the requests to Garmin and their status; with "Extended logs" also the full request and Garmin's answer, which hold health data. Your key and token and the address of your profile picture are always hidden. Kept until you clear it, turn extended logs or the options off, use "Reset to defaults", sign out, or Android closes the app ([how-to](docs/developer-options.md)) |

- **Android backup and device-to-device transfer are off** for all of Saltboard's data
  (`allowBackup="false"` and data-extraction rules that exclude everything). Nothing goes to Google Drive or a
  new phone.
- The key and token are **never logged**, never written to plain files, never put in URLs or notifications.
  Release builds do not log network requests to the system log at all; debug builds log only redacted request
  paths (no ids, dates, keys or tokens). The hidden developer options keep their own network log in the app's
  memory only, and the log screens block screenshots and screen recording. If you copy the log, it goes on
  Android's clipboard, where your keyboard or a clipboard-sync feature may keep or sync it, and an extended log
  holds health data. The copy is marked as sensitive, so Android 13 and later show no preview of it, and Saltboard
  clears the clipboard if it still holds that copy when you sign out, use "Reset to defaults" or turn extended logs or
  the options off.
- The sign-in screen **blocks screenshots and screen recording**, asks the keyboard not to learn the key, and
  after signing in clears the clipboard if it still holds the key.
- **Clear saved data** (Settings) deletes the saved Garmin data, your profile picture and the map tile cache. Your settings
  and joined sessions stay, and you stay signed in.
- **Reset to defaults** (Settings) deletes the same and the share images in the app's cache, turns the profile picture,
  the update check and the developer options off, empties their network log, and sets every other setting and the app's
  language back. You stay signed in: your key and token and your joined sessions stay, and so do the last
  required-update file and the pictures you saved to the gallery.
- **Log out** (Settings) deletes the key, the token, all cached data, your joined sessions, your profile picture, the map tile cache, the share images in its cache, and
  the app's keys in the Android Keystore, so any leftover ciphertext can never be decrypted again, empties the network log
  of the developer options and sets the app's language back to Automatic.
- **Replace key** (Settings) and a key that Garmin rejects (expired or revoked) sign you out and delete the same, except
  for your joined sessions ([below](#joined-sessions-after-a-change-of-the-key)). Where this page says "signing out", it
  means all three.
- Uninstalling the app deletes everything above.
- **Pictures you saved with "Save image" stay**: neither signing out nor uninstalling the app removes them
  ([Share images](#share-images)).

### Joined sessions after a change of the key

Only your phone knows which sessions you joined, so a new key for the same account does not lose them.

- **What stays:** the ids of the activities you joined or chose to keep separate, the time they were set aside and the code
  of your account, whose own key stays in the Android Keystore. No name, place or health data, and no API key.
- **What happens to them:** the app shows them nowhere and sends them nowhere. After the next sign-in it compares the owner
  that Garmin's activity list names with the code, without a request of its own: for the same account the sessions are
  joined again, for another account they are deleted at once. If the app does not know your account when the key changes,
  it deletes them right away.
- **How long:** 30 days. Then they are deleted the next time you open the app.
- **Remove them yourself:** "Remove joined sessions" on the sign-in screen, which is there as long as they wait, "Log out"
  once you are signed in, or uninstalling the app.

## Network connections

The app makes HTTPS connections only (cleartext traffic is disabled; only system certificate authorities are
trusted). These are **all** the hosts it contacts, with one exception that is off until you turn it on:
[your profile picture](#your-profile-picture).

| Host | Why | What it sees |
|---|---|---|
| `personal.connectapi.garmin.com` | Garmin's official Personal API: exchange your key for a token, read your data | your key/token (it is Garmin's own service), your IP address, the time, and the app's User-Agent `Saltboard-Android/<version>` |
| `raw.githubusercontent.com` | the force-update file `app-versions.json` from the public repo: at most **once a day**, always on (see "Updates") | your IP address, the time and the User-Agent `Saltboard-Android/<version>` |
| `api.github.com` | only if you turn on the update check (Settings → Updates; **Off** by default): the list of Saltboard releases, at most once a day | your IP address, the time and the User-Agent `Saltboard-Android/<version>` |
| `tiles.openfreemap.org` | the map style, symbols, fonts and tiles for activity maps and shared map images ([OpenFreeMap](https://openfreemap.org)); the map sends requests to this host only and follows no redirects | your IP address, the time, the User-Agent `Saltboard-Android/<version>` and which map tiles are loaded. The tiles cover the area around the activity you open, so the tile server could infer roughly **where** that activity was; it does **not** receive your track, your key or any Garmin data |

While you are signed in, a background job refreshes today's and yesterday's numbers about once an hour (only
with a network and when the battery is not low), through the same Garmin host.

Links such as "Open in Garmin Connect", "Create a key", the issue tracker or the licences open in your
**browser** or the Garmin Connect app; the app itself does not contact those sites.

### Your profile picture

Settings → **Show my Garmin profile picture** is **off by default**, and while it is off nothing is loaded for it. When you
turn it on, the app shows the picture you chose in Garmin Connect in the top bar of Me, on the Me tab and in the settings.

- **Where it comes from.** Garmin's answer to the app's request for your activities names the web address of your picture.
  The app loads it from that address, **whatever server it is on**. Today it is a server of **Amazon** (Amazon S3,
  `s3.amazonaws.com`). Garmin can change that without telling us, so this is the one connection for which we cannot name
  the server in advance.
- **What that server sees:** your IP address, the time and the address of the picture, and so whose picture it is. It gets
  no key, no token, no cookies, no Garmin data and not the app's name: the request has the ordinary User-Agent of the
  networking library (`okhttp/<version>`).
- **How often:** once, and again when Garmin names another address, or after you deleted the picture (the switch, "Clear
  saved data", "Reset to defaults"). If it cannot be loaded, the app tries again at the
  earliest after an hour, or after a week when the server said no, and only when it reads your activities anyway.
- **What the app refuses:** connections without HTTPS, addresses inside your phone or your local network, also after a
  redirect, files over 2 MB and anything that is not an ordinary picture. If your phone uses a proxy, the picture is not
  loaded.
- **What stays on your phone:** a small copy, only in the app's private storage. It is never in a shared image, a
  notification, a log or a backup. Turning the setting off, "Clear saved data", "Reset to defaults" and signing out delete it;
  the last two also turn the setting off. Of the address the app remembers a hash. Garmin's saved answers about your activities hold the
  address itself, with the setting on or off, like everything else Garmin sends; "Clear saved data", "Reset to defaults" and
  signing out delete them.

### Updates

Saltboard has no server, so two small requests to **GitHub** (where the app is published) keep it safe and current.
Neither carries an identifier: no account, no device id, no Garmin data, no cookies. GitHub, like any web server, sees
your **IP address**, the **time** and the app's **User-Agent** (`Saltboard-Android/<version>`), and handles them under
[GitHub's privacy statement](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement).

- **Required-update check (always on).** When the app starts, at most once a day, it downloads the public file
  `app-versions.json` from `raw.githubusercontent.com` (the `saltboard/saltboard` repository). It names the oldest
  version that may still be used: if a version had a serious bug (for example in how the key is stored), the app asks
  you to update before it continues. It may also recommend a newer version with a banner you can close. If the
  request fails, the app simply carries on. This check cannot be turned off, because it is how a harmful version is
  stopped; it sends nothing but the request itself.
- **Update check (optional, Off by default).** Settings → Updates: **Off**, **Stable**, **Nightly** or **Canary**
  (the update channel; each also offers newer stable releases, see the [glossary](docs/glossary.md)). When on, the
  app asks `api.github.com` at most once a day for the Saltboard releases of that channel (one request; Canary
  makes two, for the canary and the latest stable release) and shows a card on Today when a newer one is out. It
  never downloads or installs anything itself: the card opens the release page in your browser. Leave it Off (or
  check the [releases page](https://github.com/saltboard/saltboard/releases) yourself) and the app never contacts
  `api.github.com`. Builds from an app store (if any) have no update check.
- **Dev builds** ("Saltboard Dev", test builds of a pull request) make **neither** request: no required-update
  check, no update check and no Updates setting.

## Share images

When you tap Share, Saltboard draws an image on your phone with what you chose to include (for example the route
map, distance, time and heart rate) and hands it to the app you pick, with a short text description (the sport, main
number, duration and date). From then on, what happens to the image is up to that app, under its own terms, and to the
people you send it to. The image can reveal where you were: through the route (with or without the map), which you can
leave out, and through the place name and the activity's name, which are off until you turn them on. Garmin's own names
often contain the place (such as "Lagoon Bay Running"). With "Show activity name" on, the name replaces the sport on the
image and in the text description.

The image shows the date and never the start time. With the style "Time of day" its sky shows whether the activity was by
day, around sunrise or sunset, or at night. Your phone works that out itself from the place and the time of the activity;
choose another style if the image should not tell.

The drawing behind the text shows what kind of place the activity started in: a tropical or a cooler coast, the countryside, mountains, a
desert, or a place where snow usually lies in that month. Your phone works that out itself too, from the start point, the height and the date. If
the image should not tell, choose another scene (where the sport has one), turn on Surf mode, or turn "Illustrations" off in the settings.

You can join several sessions of one day into one image. It shows their totals, the values of each part and how long the
breaks between them were compared with the parts, never the time of day of a part. "Hide start and end" cuts the route of every
part at both ends, so also around the breaks.

"Save image" puts the image into the folder `Pictures/Saltboard` of your phone's shared storage. From then on it is an
ordinary picture in your gallery: apps that you let see your photos can read it, and a photo backup, if you use one,
can copy it. Saltboard does not delete it when you sign out, and Android keeps such pictures when an app is uninstalled.
Delete it in your gallery when you no longer want it, and also in your photo backup if it was copied there.

## Who is responsible for your data

Saltboard's developers do not receive, see or store any of your data, so they do not act as a data controller
for it. You decide what the app loads and keep the data on your own phone. These services handle requests the app
makes on your behalf, each under its own privacy policy:

- **Garmin** (your Garmin Connect account, the Personal API):
  [Garmin privacy policy](https://www.garmin.com/privacy/connect/).
- **OpenFreeMap** (map tiles): [openfreemap.org](https://openfreemap.org).
- **The server Garmin names for your profile picture**, only if you turn the picture on; today Amazon, where Garmin keeps
  it: [AWS privacy notice](https://aws.amazon.com/privacy/).
- **GitHub** (where you download the app, the daily required-update check and, if you turn it on, the update check):
  [GitHub privacy statement](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement).

The app shows health information (heart rate, sleep, HRV, weight, body composition). Protect your phone with a
screen lock: anyone who can unlock it can open Saltboard.

## What Saltboard never does

- No analytics, telemetry, "anonymous usage statistics", ads, crash reporting, A/B testing or attribution SDKs.
- No Google Play services or Firebase. The app is built with open-source libraries, and a library can bring code that
  contacts something on its own. We switch off what the app does not need, for example a request for an emoji font that
  would usually go to Google Play services at every start. An automatic check compares what the libraries add to the
  app's manifest with a [reviewed list](privacy/components.txt). If you notice something we missed, that is a bug:
  please tell us.
- Your data is **never sold, shared or used to train AI models**. Saltboard has no AI features.
- It never writes to your Garmin account.

## Permissions

All the permissions the app has, including those its libraries add. Android grants them without asking, and none
gives access to personal data on your phone:

- `INTERNET`: the connections listed under "Network connections".
- `ACCESS_NETWORK_STATE`: to see whether the phone is online. Saltboard loads less in advance on a metered connection
  (such as mobile data), and nothing in advance when offline or in Data Saver. One exception: the Share screen
  loads its map for both image formats on any connection. The map loads missing parts when the connection returns.
- `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` and `FOREGROUND_SERVICE`: added by WorkManager, the Android library that runs
  the hourly background refresh. It declares them to schedule work again after a restart, to keep the phone awake and
  for long-running work. Saltboard uses no long-running (foreground) work.
- `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, with the app's own name in front: added by an Android library to keep
  other apps from sending messages to Saltboard's internal receivers.

No location, Wi-Fi, contacts, storage, camera, microphone or notification permissions. CI compares this set with the
built app ([privacy/permissions.txt](privacy/permissions.txt)), so a library cannot add one unnoticed.

## Your rights

All your data is on your phone and under your control: log out or uninstall to delete it, and delete pictures you
saved to the gallery there. Saltboard's developers never receive it, so there is nothing for them to export or
delete. Garmin's handling of your data is governed by Garmin's own privacy policy.

## Changes to this policy

This policy can change in later versions of Saltboard. This file always holds the current version, and its
"Last updated" date (UTC) says when its content last changed. Every earlier version and the exact changes are in
the [Git history of this file](https://github.com/saltboard/saltboard/commits/main/PRIVACY.md). Changes are made by
pull request, and a change to what data Saltboard handles is also named in the summary at the top of the
release notes of the version that includes it.

## Mistakes in this text

Saltboard is a hobby project, developed with the help of AI tools; the app itself has no AI features and sends none of
your data to AI services. We check this text against the app, but it can still contain mistakes. That does not change
any promise on this page: if the app breaks one, that is a bug.

You don't have to take our word for it: the source code is public on [GitHub](https://github.com/saltboard/saltboard).
If you find something here that does not match what the app does, please
[tell us](https://github.com/saltboard/saltboard/issues) (never include your key or health data), and we will look into
it and correct confirmed mistakes in the app or in this text. If it could put someone's key or data at risk, report it
privately as described in [SECURITY.md](SECURITY.md).

## Contact

Questions: open an [issue](https://github.com/saltboard/saltboard/issues) or email the maintainer at
[krukowski.bartlomiej+saltboard@gmail.com](mailto:krukowski.bartlomiej%2Bsaltboard@gmail.com?subject=Saltboard)
(never include your key or health data).
Security problems: see [SECURITY.md](SECURITY.md).
