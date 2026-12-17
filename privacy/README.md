# Privacy lists

Saltboard talks to as few services as possible and ships no tracking of any kind (`PRIVACY.md`,
`docs/adr/0007-no-tracking.md`). The files in this folder are the reviewed lists that CI checks every pull
request against. They are kept at the top of the repository on purpose: anyone can see in one place which hosts
the app connects to and which libraries it ships.

## The lists

| File | What it lists | Rule |
|---|---|---|
| [hosts.txt](hosts.txt) | Hosts the app itself connects to (its own network requests). | Each host is described in `PRIVACY.md` ("Network connections"): why the app calls it and what the host learns about the user. |
| [links.txt](links.txt) | Hosts that appear in the app only as links opened in the browser or another app, licence URLs and XML namespaces. | The app never fetches them itself: the URL is opened with `openInBrowser` or an intent, never with an HTTP client. |
| [dependencies.txt](dependencies.txt) | Maven groups allowed on the release runtime classpath (what ships in the APK). A trailing `.*` also allows sub-groups. | Build-time and test-only dependencies are not listed. Every shipped library is in `NOTICE` and the in-app licence list. |
| [denylist.txt](denylist.txt) | Maven group prefixes of tracking, analytics, advertising and crash-reporting SDKs (and package prefixes where they differ). The one list of them: CI and the `security-audit` skill both use it. | Never allowed, not even as a transitive dependency. Entries are only ever added. |

Lines starting with `#` are comments; one entry per line.

## How the CI check works

`tools/check-allowlist.sh` runs in the CI workflow (`.github/workflows/ci.yml`) on every pull request and on
`main`, in two steps:

1. **Network hosts and tracking SDKs**: every `http(s)://` host and every host-like string literal in
   `android/app/src/main` must be in `hosts.txt` or `links.txt`, and no build file may name a group from
   `denylist.txt`.
2. **Runtime dependencies**: after Gradle resolves the release runtime classpath, every Maven group on it must be
   in `dependencies.txt` and none may match `denylist.txt`.

A failure names the host or group and stops the merge. Run the first part locally from the repository root with
`tools/check-allowlist.sh`; the second part needs the module list that CI writes (`tools/check-allowlist.sh
modules.txt`).

## Requesting an addition

Open a pull request that adds the entry and, in its description, answers:

- **Why** the app needs it, and why an existing host or library is not enough.
- **Host** (`hosts.txt`): what is sent and what the host can learn (IP address, time, User-Agent, account data),
  whether a user can turn it off, and the matching new paragraph in `PRIVACY.md` and on the website privacy page.
- **Link** (`links.txt`): where the link appears and that it is only opened in the browser or another app.
- **Library** (`dependencies.txt`): name, licence, whether it opens network connections, whether it collects or
  stores anything, its transitive dependencies; the `NOTICE` entry and the in-app licence list in the same PR.

Add only what the change needs (one group or host per reason). If you are not sure, open an issue with the
`type: question` label first.

## What reviewers check

The `pr-review` skill runs the `security-audit` skill on every pull request; a change to this folder gets its
anti-tracking section (2.9) in full and an approval from the owner (`.github/CODEOWNERS`). Reviewers check that:

- the entry is really needed and as narrow as possible (an exact host, an exact group instead of a wildcard);
- a new host is HTTPS, uses the system certificates, is in `PRIVACY.md` and the website privacy page, and sends
  no identifier beyond what the feature needs;
- a link host is never fetched by the app;
- a new library is not a tracking, analytics, ads or crash-reporting SDK (directly or transitively), adds no
  permission, does not phone home, and is in `NOTICE` and the in-app licence list;
- nothing is removed from `denylist.txt`.

## Keeping PRIVACY.md current

`PRIVACY.md` is the full, current privacy policy, and its `Last updated: YYYY-MM-DD.` line says when its content
last changed. A pull request that changes the content of `PRIVACY.md` sets that date to the day it is merged
(ISO 8601, UTC), so the date always matches the file's Git history. The "PRIVACY.md date" step of the CI
"Repository checks" job fails a pull request that changes `PRIVACY.md` but not that line. A change to what data
the app handles is also named in the release summary (`release` skill).
