# `app-versions.json`

The force-update file ([ADR 0011](adr/0011-force-update-and-update-check.md)) at the repository root, read by the app
from `https://raw.githubusercontent.com/saltboard/saltboard/main/app-versions.json` at most once a day.

```json
{
  "android": {
    "minimum": "0.1.0",
    "recommended": "0.1.0",
    "message": null,
    "channels": {
      "github": "https://github.com/saltboard/saltboard/releases/latest"
    }
  }
}
```

| Field | Type | Meaning |
|---|---|---|
| `android` | object, required | The Android app's entry; another platform (`ios`) gets its own key. |
| `minimum` | SemVer string, required | Installed versions below it show the blocking "Update required" screen. Only a **released** version: its own nightlies and canaries compare below it. |
| `recommended` | SemVer string, optional | Below it: a dismissible banner on Today. Defaults to `minimum`; a value below `minimum` counts as `minimum`. |
| `message` | string or `null`, optional | Short **English** note (at most 500 characters are shown) on the blocking screen and the banner, e.g. what the update fixes. |
| `channels` | object, optional | Update page per distribution channel: `github`, later `play`, `fdroid`. https only, on `github.com`, `play.google.com` or `f-droid.org`; other URLs are dropped. A build whose channel is missing is never blocked. |

Rules: unknown fields are ignored and fields are never renamed or removed, so old apps keep reading the file. Any file
the app cannot read (bad JSON, a wrong type, a version that is not SemVer) is ignored: the app keeps the last good one
and is never blocked by a broken file. `AppVersionsParserTest` parses this file in CI.

The repository starts with `minimum` and `recommended` at `0.0.0`: before the first release every build is a
`0.1.0-beta.0.nightly.<YYYYMMDD>` or `0.1.0-beta.0.canary.N` pre-release, which sorts below `0.1.0-beta.1` and would
be blocked by it. Raise them only to a version that has been released (a beta such as `0.1.0-beta.2` is fine). Dev
builds (`0.1.0-beta.1.dev.prN.k`, "Saltboard Dev") never read this file
and are never blocked ([ADR 0012](adr/0012-build-channels.md); terms: [glossary](glossary.md)).

How to raise `minimum` (emergency procedure): `docs/public-repo-setup.md`, section "Force an update".
