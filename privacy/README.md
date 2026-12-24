# Privacy lists

Saltboard talks to as few services as possible and ships no tracking of any kind (`PRIVACY.md`,
`docs/adr/0007-no-tracking.md`). The files in this folder are the reviewed lists that CI checks every pull
request against. They are kept at the top of the repository on purpose: anyone can see in one place which hosts
the app connects to, which libraries it ships, which permissions it has and what it opens to other apps.

## The lists

| File | What it lists | Rule |
|---|---|---|
| [hosts.txt](hosts.txt) | Hosts the app itself connects to (its own network requests). | Each host is described in `PRIVACY.md` ("Network connections"): why the app calls it and what the host learns about the user. |
| [links.txt](links.txt) | Hosts that appear in the app only as links opened in the browser or another app, licence URLs and XML namespaces. | The app never fetches them itself: the URL is opened with `openInBrowser` or an intent, never with an HTTP client. |
| [dependencies.txt](dependencies.txt) | Maven groups allowed on the release runtime classpath (what ships in the APK). A trailing `.*` also allows sub-groups. | Build-time and test-only dependencies are not listed. Every shipped library is in `NOTICE` and the in-app licence list. |
| [permissions.txt](permissions.txt) | Permissions in the merged manifest of the builds that ship: the app's own and those its libraries add, each with its reason. | Each one is in `PRIVACY.md` ("Permissions"). A library permission the app does not need is not listed but removed in the app's manifest with `tools:node="remove"`; the exception is one that a library declares for its own component (`WAKE_LOCK` and `FOREGROUND_SERVICE` for WorkManager's service), listed with that reason. |
| [components.txt](components.txt) | What else the merged manifest of the builds that ship contains: exported activities, services, receivers and providers with the permission that guards them, every other provider and the startup initializers (both run code when the app starts), `<queries>` and the permissions the app declares. Entries only debuggable builds have start with `debug`. | Each one has its reason. An entry of a library that the app does not need is not listed but removed in the app's manifest with `tools:node="remove"`. |
| [denylist.txt](denylist.txt) | Maven group prefixes of tracking, analytics, advertising and crash-reporting SDKs (and package prefixes where they differ). The one list of them: CI and the `security-audit` skill both use it. | Never allowed, not even as a transitive dependency. Entries are only ever added. |

Lines starting with `#` are comments; one entry per line.

### The one request without a listed host

The person's own Garmin profile picture is loaded from the address Garmin's API gives for it, whatever its host
(`docs/adr/0022-own-profile-picture-from-an-open-host.md`): today Amazon S3, `s3.amazonaws.com`. It is off by default and
described in `PRIVACY.md` ("Your profile picture"). It is **no entry** in `hosts.txt`, because an entry would allow that host
for the whole app; a comment there names it. What keeps it an exception:

- the address comes only from the account's own activity list, read from Garmin's listed host;
- only the package `data/picture` can load it, with an HTTP client of its own that has no key, token, cookies or log, takes
  HTTPS only and refuses addresses inside the phone or a local network, for every redirect too;
- `OpenHostRulesTest` fails when another file builds an HTTP client or uses this one, and the host check below still
  fails when the source names any host that is not listed.

A second feature that needs an open host needs its own decision (an ADR) and the owner's approval.

## How the CI check works

`tools/check-allowlist.sh` runs in the CI workflow (`.github/workflows/ci.yml`) on every pull request and on
`main`, in three steps:

1. **Network hosts and tracking SDKs**: every `http(s)://` host and every host-like string literal in
   `android/app/src/main` must be in `hosts.txt` or `links.txt`, and no build file may name a group from
   `denylist.txt`.
2. **Runtime dependencies**: after Gradle resolves the release runtime classpath, every Maven group on it must be
   in `dependencies.txt` and none may match `denylist.txt`.
3. **Merged manifests**: Gradle merges the manifests of the app and its libraries for every build that ships
   (release, and the dev builds in release and debug), and each must request exactly the permissions in
   `permissions.txt` and have exactly the entries of `components.txt`: a missing entry and an entry no longer used
   both fail. `<uses-feature>` is not compared: a feature gives the app no access to anything, and the permission
   that comes with it is caught here. The merged manifests are in the `reports` artifact of the CI run
   (`android/build/deps/manifests/`).

A failure names the host, group, permission or manifest entry and stops the merge. Run the first part locally from
the repository root with `tools/check-allowlist.sh`; the other parts need the module list and the merged manifests
that CI writes (`tools/check-allowlist.sh modules.txt AndroidManifest.xml …`).

## Requesting an addition

Open a pull request that adds the entry and, in its description, answers:

- **Why** the app needs it, and why an existing host or library is not enough.
- **Host** (`hosts.txt`): what is sent and what the host can learn (IP address, time, User-Agent, account data),
  whether a user can turn it off, and the matching new paragraph in `PRIVACY.md` and on the website privacy page.
- **Link** (`links.txt`): where the link appears and that it is only opened in the browser or another app.
- **Library** (`dependencies.txt`): name, licence, whether it opens network connections, whether it collects or
  stores anything, its transitive dependencies; the `NOTICE` entry and the in-app licence list in the same PR.
- **Permission** (`permissions.txt`): which feature needs it, what it gives access to, whether Android asks the user,
  and the matching line in `PRIVACY.md` ("Permissions"). For one that a library adds, first check that the app cannot
  do without it; if it can, remove it in the app's manifest instead, or give the reason why it stays although unused.
- **Component, provider, initializer or query** (`components.txt`): which library or feature adds it and why it cannot
  be removed; for an exported one, who can hold the guarding permission and what a caller can reach; for a provider or
  initializer, what it runs when the app starts; for a query, which feature needs to see the other app.

Add only what the change needs (one group or host per reason). If you are not sure, open an issue with the
`type: question` label first.

## What reviewers check

The `pr-review` skill runs the `security-audit` skill on every pull request; a change to this folder gets its
anti-tracking section (2.9) in full and an approval from the owner (`.github/CODEOWNERS`). Reviewers check that:

- the entry is really needed and as narrow as possible (an exact host, an exact group instead of a wildcard);
- the exception for the profile picture stays as narrow as described above;
- a new host is HTTPS, uses the system certificates, is in `PRIVACY.md` and the website privacy page, and sends
  no identifier beyond what the feature needs;
- a link host is never fetched by the app;
- a new library is not a tracking, analytics, ads or crash-reporting SDK (directly or transitively), adds no
  permission beyond `permissions.txt`, does not phone home, and is in `NOTICE` and the in-app licence list;
- a new permission is needed by a feature of the app, not only declared by a library (or `permissions.txt` gives the
  reason why an unused one stays), and is in `PRIVACY.md`;
- a new exported component is guarded by a permission only the system or the app itself can hold, or is safe to be
  called by any app; a new provider, initializer or query is needed;
- nothing is removed from `denylist.txt`.

## Keeping PRIVACY.md current

`PRIVACY.md` is the full, current privacy policy, and its `Last updated: YYYY-MM-DD.` line says when its content
last changed. A pull request that changes the content of `PRIVACY.md` sets that date to the day it is merged
(ISO 8601, UTC), so the date always matches the file's Git history. The "PRIVACY.md date" step of the CI
"Repository checks" job fails a pull request that changes `PRIVACY.md` but not that line, unless the line already
has the current day (a second change on one day). A change to what data
the app handles is also named in the release summary (`release` skill).
