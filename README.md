# Saltboard — your Garmin data, beautifully, on Android

<!-- Goes away before the first release. It stands above the language line, so the translations do not have it. -->
> [!IMPORTANT]
> **Under construction.** No release has been published yet, so the links under [Download](#download) lead nowhere for
> now.

[![CI](https://github.com/saltboard/saltboard/actions/workflows/ci.yml/badge.svg)](https://github.com/saltboard/saltboard/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/saltboard/saltboard?sort=semver)](https://github.com/saltboard/saltboard/releases/latest)
[![Licence: Apache-2.0](https://img.shields.io/badge/licence-Apache--2.0-blue)](LICENSE)

[Bahasa Indonesia](docs/readme/README.id.md) · [Deutsch](docs/readme/README.de.md) · **English** · [Español](docs/readme/README.es.md) · [Français](docs/readme/README.fr.md) · [Italiano](docs/readme/README.it.md) · [Nederlands](docs/readme/README.nl.md) · [Polski](docs/readme/README.pl.md) · [Português (Brasil)](docs/readme/README.pt-BR.md) · [Português (Portugal)](docs/readme/README.pt-PT.md) · [Русский](docs/readme/README.ru.md) · [العربية](docs/readme/README.ar.md) · [සිංහල](docs/readme/README.si.md) · [தமிழ்](docs/readme/README.ta.md) · [日本語](docs/readme/README.ja.md) · [한국어](docs/readme/README.ko.md) · [简体中文](docs/readme/README.zh-Hans.md) · [繁體中文](docs/readme/README.zh-Hant.md)

Saltboard is a free, open-source Android app that shows **your own** Garmin Connect data in a calmer,
friendlier view. It is a hobby project, unofficial and not affiliated with Garmin.

> **Early development.** While the version starts with 0 (0.x), Saltboard can change a lot between releases:
> features, screens and settings can move, change or disappear. 1.0.0 comes when community feedback says it is
> ready. A version with a `-beta` suffix (for example `0.2.0-beta.1`) is a preview of the release with that number.

## Why Saltboard

- **Your data at a glance**: **Today** shows your day (steps, sleep, heart rate, HRV, Body Battery, stress), **Trends**
  a week or a month, **Activities** your sports with maps, charts and laps, and **Me** how you are doing over the
  months and years, such as VO2max and resting heart rate compared with your own usual values.
- **Private by design**: no account, no Saltboard server, no analytics, no ads. Your data stays on your phone.
- **Your own key**: Saltboard reads your data directly from Garmin's official
  [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) with a key only you have.
- **A companion to Garmin Connect**: it only reads and never writes to your Garmin account.
- **Eighteen languages**: Arabic, Chinese (Simplified and Traditional), Dutch, English, French, German, Indonesian,
  Italian, Japanese, Korean, Polish, Portuguese (Brazil and Portugal), Russian, Sinhala, Spanish and Tamil.

## Screenshots

The data is made up; it belongs to no real person.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>Today</b><br>
<a href="docs/screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/today-dark.webp"><img alt="Today: steps towards the goal, the activity of the day, Body Battery, intensity minutes, calories and sleep" src="docs/screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Trends</b><br>
<a href="docs/screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/trends-dark.webp"><img alt="Trends, a month: the average steps a day and a calendar that marks the days that met the goal" src="docs/screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Activities</b><br>
<a href="docs/screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/activities-dark.webp"><img alt="Activities: a list of a run, a ride, a swim and other sports, each sport in its own colour" src="docs/screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>An activity</b><br>
<a href="docs/screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/activity-dark.webp"><img alt="An activity: a wakesurf session with its waves, riding time, distance and the track on a map" src="docs/screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Me</b><br>
<a href="docs/screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/me-dark.webp"><img alt="Me: VO2max over the years, fitness age and resting heart rate" src="docs/screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Share image</b><br>
<a href="docs/screenshots/share-image.webp"><img alt="A share image: a run with its route, distance, duration and pace, over a drawing of a runner on a beach by day" src="docs/screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## Download

| Channel | What it is | Download | Release page |
|---|---|---|---|
| **Stable** | The latest release (a 0.x beta until 1.0.0). Start here. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [latest release](https://github.com/saltboard/saltboard/releases/latest) |
| **Nightly** | Built once a night when something changed. May be broken. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [latest nightly](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary** | Rebuilt after every change. Most likely to be broken. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **Requirements**: a 64-bit ARM phone with Android 12 or later. Saltboard is not on Google Play.
- **Switching channels**: all three are signed with the same key, so you can switch between them; Android only
  installs a higher version over a lower one. **Settings → Updates** can tell you about new builds of your channel
  (off by default).
- **Verifying a download**: the release notes list the APK's SHA-256 and the fingerprint of the signing certificate.

## Get started

1. **Install**: open the downloaded APK and allow installs from that source. Play Protect may warn about an
   unknown developer (_More details → Install anyway_).
2. **Create your Personal API key**: sign in to Garmin Connect on the web and open **Settings → Personal API
   Key** (<https://connect.garmin.com/app/settings/personalApiToken>); Saltboard's **Create a key** button opens
   the same page. Tap **Create Key**, read and accept Garmin's Personal API terms, and copy the key. It is
   shown only once.
3. **Sign in**: open Saltboard, paste the key and tap **Sign in**. The key is stored encrypted on your phone.

### Rules for your key

These come from Garmin's Personal API terms and FAQ:

- **Yours only**: every user needs their own key, for personal, non-commercial access to their own data.
  Saltboard never ships with a key.
- **Never share it**: not with friends, not in an issue, not in a screenshot.
- **It expires**: after the period you choose when creating it (30 days to one year). Create a new one and use
  **Settings → Replace key**. A shorter period limits the damage if your phone is ever compromised.
- **Access can be limited**: Garmin may limit or suspend access. Saltboard therefore saves data on the phone and never
  loads a finished day again.

## A companion to Garmin Connect, not a replacement

You still need the **Garmin Connect** app. It syncs your watch and is where you manage devices, settings,
goals, workouts, coaching and everything social. Saltboard only **reads** your data and shows it differently;
every activity has an **Open in Garmin Connect** button.

**Unofficial.** Saltboard is an independent project. It is not affiliated with, endorsed by or sponsored by
Garmin. Garmin, Garmin Connect, Body Battery and other Garmin marks are trademarks of Garmin Ltd. or its
subsidiaries; Saltboard uses these names only to say where your data comes from and shows no Garmin logo.

## Privacy

Your key and your data stay on your phone. There is no Saltboard server and no analytics, and your data is never shared,
sold or used to train AI models. The app talks only to Garmin (your data), OpenFreeMap (maps) and GitHub (at most once
a day: whether an update is required and, if you turn on the update check, whether a newer version is out). If you turn on
your Garmin profile picture, it is loaded from the server Garmin names for it. The details are in the
[privacy policy](PRIVACY.md).

## Built with AI

Saltboard is built with AI. All text is made by AI too: English is written with AI and the other languages are
translated from it by AI, without a review by native speakers. AI can make mistakes: in the code, in the numbers and in
the wording.

- **A wrong word**: report it in the app (**Settings → Language → Report a text mistake**) or with the
  [translation mistake](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml) form.
- **Anything else that looks wrong**: use the
  [bug report](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml) form. Never attach your key or
  your health data.

## Not medical advice

Saltboard shows trends from your Garmin device, not medical advice. It is for general wellness, is not a medical
device and does not diagnose, treat or prevent any condition. If you feel unwell, talk to a doctor.

<!-- The end of the part that every translation in docs/readme/ has too (tools/check-readmes.py). -->

## Is this allowed?

Our reading (not legal advice): Saltboard is a free, non-commercial viewer that each person runs for
themselves, with their own key, against their own data, and it follows the Garmin API Brand Guidelines for
attribution. You accept Garmin's Personal API terms when you create your key and are responsible for following
them; Garmin may change them or limit access at any time. Details:
[ADR 0002](docs/adr/0002-own-key-personal-api.md) and [ADR 0003](docs/adr/0003-fit-product-names-at-build-time.md).

## How the AI works here

AI coding agents write the code, tests, docs and translations, and AI agents also do the code reviews and the security,
privacy and licence audits, following the rules in [AGENTS.md](AGENTS.md). The owner reviews the work and decides. A
review or audit can miss things.

When data does not load, the network log in the [developer options](docs/developer-options.md) shows what Garmin answered:
paste a basic log into the bug report, never an extended one, which holds your health data. You can also correct a text
yourself ([CONTRIBUTING.md](CONTRIBUTING.md#correcting-a-translation)).

## Contributing

Issues and pull requests are welcome; read [CONTRIBUTING.md](CONTRIBUTING.md) first, including how to
[build from source](CONTRIBUTING.md#build-from-source). Never attach real health data, GPS tracks, activity ids
or keys: tests use synthetic fixtures (`fixtures/`).

## Documentation

- [Product](docs/product.md) · [Privacy](PRIVACY.md) · [Security reports](SECURITY.md) ·
  [Changes](CHANGELOG.md) · [Code of conduct](CODE_OF_CONDUCT.md)
- Troubleshooting on your phone: [developer options and the network log](docs/developer-options.md)
- Everything else (health rules, architecture, design, decisions, repository layout):
  [documentation index](docs/README.md)

## Author

Bartłomiej Krukowski — [github.com/bkrukowski](https://github.com/bkrukowski)

## Licence

Apache License 2.0, see [LICENSE](LICENSE). Third-party components and their licences are listed in
[NOTICE](NOTICE) and in the app (Settings → Data and privacy → Open-source licences). Maps: © OpenFreeMap
© OpenMapTiles © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors; the maps in the screenshots
are drawings without any map data.
