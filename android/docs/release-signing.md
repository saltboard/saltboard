# Release signing

Every Saltboard release, nightly and canary APK is signed with **one private release key** that exists only in the
maintainer's offline backup and in the GitHub Actions secrets of `saltboard/saltboard`. Dev builds of pull requests
use a second, separate **dev key** ([Dev key](#dev-key)). No keystore, password or
certificate file is committed: anyone holding the key could sign an "update" that reads the app's stored key and
cache.

| Build | Key | applicationId |
|---|---|---|
| Stable release (`release.yml`), nightly (`nightly.yml`) and canary (`canary.yml`) | private release key (Actions secrets, environment `release`) | `io.github.saltboard` |
| Dev build of a PR (`/build` comment: built unsigned by `dev-build.yml`, signed by `dev-build-sign.yml`) | dev key (Actions secrets, environment `dev`) | `io.github.saltboard.dev` ("Saltboard Dev") |
| Local `gradle assembleDebug` | your machine's debug key | `io.github.saltboard` |
| Local `gradle assembleRelease -PprBuild=true` (dev build) or `assembleDebug -PprBuild=true` (debuggable dev build) | none: unsigned (CI signs it with the dev key) | `io.github.saltboard.dev` |
| Local `gradle assembleRelease` | none: the APK is unsigned unless you set the four variables below | `io.github.saltboard` |

Stable, nightly and canary use the **same key**, so a phone can switch between them without reinstalling (one
installs over another only if its version code is higher). The `release` environment must allow `main` (nightly,
canary) and the release tags; do not add required reviewers, or every canary waits for an approval.

## 1. How the build reads the key

`app/build.gradle.kts` reads four environment variables: `SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`,
`SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. All four set = the `release` signing config; none set = unsigned
release APK; a partial set fails the build.

The workflows decode the secret `SIGNING_KEYSTORE_BASE64` into `$RUNNER_TEMP` (deleted after the build), pass
the values only to the Gradle step that builds the release APK, then run `apksigner` and compare the
certificate with the repository variable `SIGNING_CERT_SHA256`. A different signer fails the run, so an APK
signed with any other key is never published.

Until that variable exists, the canary and nightly workflows are skipped instead of failing; the release
workflow still fails, because a release without a signed APK is an error.

The secrets live in the GitHub **environment `release`**, which only the `main` branch and release tags can use.
Pull request workflows (including those from forks) never see them.

## 2. Maintainer steps (one time, copy-paste)

Run on your own computer (JDK `keytool`, `openssl`, `gh` signed in as an owner of the `saltboard` organisation).
Never generate the key in CI and never put the files inside the repository folder.

```sh
# 0. A private working folder outside any git checkout.
mkdir -p ~/saltboard-signing && cd ~/saltboard-signing && umask 077

# 1. A long random password (PKCS12 uses the same password for the store and the key).
openssl rand -base64 32 | tr -d '\n' > store-password.txt

# 2. The release keystore (RSA 4096, valid ~27 years).
keytool -genkeypair -v \
  -keystore saltboard-release.p12 -storetype PKCS12 \
  -alias saltboard-release -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Saltboard release, O=Saltboard" \
  -storepass "$(cat store-password.txt)"

# 3. The certificate fingerprint (public, used as a pin).
keytool -list -v -keystore saltboard-release.p12 -alias saltboard-release \
  -storepass "$(cat store-password.txt)" | grep 'SHA256:' | sed 's/.*SHA256: //' > cert-sha256.txt
cat cert-sha256.txt

# 4. The GitHub environment that holds the secrets (main branch and v* tags only).
gh api -X PUT repos/saltboard/saltboard/environments/release \
  -F 'deployment_branch_policy[protected_branches]=false' \
  -F 'deployment_branch_policy[custom_branch_policies]=true'
gh api -X POST repos/saltboard/saltboard/environments/release/deployment-branch-policies \
  -f name=main -f type=branch
gh api -X POST repos/saltboard/saltboard/environments/release/deployment-branch-policies \
  -f 'name=v*' -f type=tag

# 5. Secrets (environment "release") and the certificate pin (repository variable).
base64 < saltboard-release.p12 | tr -d '\n' \
  | gh secret set SIGNING_KEYSTORE_BASE64 --repo saltboard/saltboard --env release
gh secret set SIGNING_STORE_PASSWORD --repo saltboard/saltboard --env release < store-password.txt
gh secret set SIGNING_KEY_PASSWORD --repo saltboard/saltboard --env release < store-password.txt
printf 'saltboard-release' | gh secret set SIGNING_KEY_ALIAS --repo saltboard/saltboard --env release
gh variable set SIGNING_CERT_SHA256 --repo saltboard/saltboard --body "$(cat cert-sha256.txt)"

# 6. Check.
gh secret list --repo saltboard/saltboard --env release
gh variable list --repo saltboard/saltboard
```

Then run Actions → **Nightly** → *Run workflow* (or merge any PR) and check the job summary line
"APK signer: certificate SHA-256 …" equals `cert-sha256.txt`.

### Backup (do this before anything else uses the key)

**If the keystore or its password is lost, no future build can update an installed Saltboard**: every user
would have to uninstall (losing their cached data) and install an app signed with a new key. If it leaks,
anyone can publish a malicious "update".

- Store `saltboard-release.p12` **and** `store-password.txt` in your password manager (as an attachment) and
  in one offline copy (encrypted USB stick or printed base64 + password in a safe place). Two independent
  copies, never in a cloud folder synced in plain form, never in a git repository.
- Keep `cert-sha256.txt` with them (it is public; it identifies the key).
- After the backup is verified (`keytool -list -keystore <backup copy>` works with the password), delete the
  working folder: `rm -rf ~/saltboard-signing`.

## 3. Rules

- Never commit a keystore, a `.b64` of it, a password or a `keystore.properties`.
- The secrets reach only the "Release signing key" and the release build step, never `GITHUB_ENV`, logs or
  artifacts. GitHub masks secret values in logs.
- **Signed builds start from scratch: no shared cache.** What is signed with the release key takes nothing
  from earlier runs: it is built from the reviewed commit and from dependencies whose checksums are verified
  ([CONTRIBUTING.md](../../CONTRIBUTING.md#dependency-verification)), and `setup-gradle` checks the Gradle distribution
  against its checksum. A workflow with a job that has an environment or a secret sets
  [`cache-mode: none`](https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching#controlling-cache-access-with-cache-mode)
  for all its jobs, which GitHub enforces whatever their steps do, and `setup-gradle` gets `cache-disabled: true`.
- **The cache of `main` holds only what builds of `main` wrote.** A job that checks out another commit has
  `cache-mode: read` (dev builds, renders of this repository) or `none` (renders for the QA media repository).
- CI keeps both cache rules ("Workflow caches", `tools/check-workflow-caches.py`).

## Dev key

Dev builds (`/build` on a PR, [ADR 0012](../../docs/adr/0012-build-channels.md)) are signed with a **stable dev key**,
so each dev build installs over the previous one. It is a different key from the release key and only signs
`io.github.saltboard.dev` ("Saltboard Dev"), which can never update the real app.

How the key stays away from PR code:

1. `dev-build-command.yml` accepts `/build` only from repository **admins** and pins the PR head commit.
2. `dev-build.yml` runs the PR's code with a read-only token, a cache it can only read and **no secrets**, builds
   `assembleRelease -PprBuild=true` (not debuggable; `assembleDebug -PprBuild=true` for `/build debug`) with no signing config, so
   the APK is unsigned, and uploads it as the one-day artifact `dev-unsigned-pr<N>-<k>-<sha>`. With
   `-PprBuild=true`, Gradle refuses to configure if any release signing variable is set.
3. `dev-build-sign.yml` (`workflow_run`, **no checkout**, runs only fixed commands from the default branch)
   checks that the run was started by `/build`, downloads that exact artifact, checks the APK (package
   `io.github.saltboard.dev`, versionName `…dev.pr<N>.<k>`, not yet signed, debuggable exactly when the run name
   asks for the debug variant), aligns it with `zipalign`, signs it
   with `apksigner` (v2 + v3; minSdk 31 needs no v1) in the environment **`dev`**, verifies the signature and
   uploads `Saltboard-Dev-<version>.apk` (90 days). A separate job without secrets updates the PR comment.

Secrets of the environment `dev` (PKCS12, so the key password is the store password):

| Secret | Value |
|---|---|
| `DEV_KEYSTORE_BASE64` | the keystore `saltboard-dev.p12`, base64 on one line |
| `DEV_KEYSTORE_PASSWORD` | its password (store and key) |
| `DEV_KEY_ALIAS` | `saltboard-dev` |

Deployment branches of `dev`: **Selected branches → `main`** only. `workflow_run` jobs always run on the default
branch, so this costs nothing, and a workflow pushed to any other branch cannot read the dev key. No required
reviewers: the admin-only `/build` is the approval, and a reviewer gate would stall every dev build.

Generate it on your own computer (copy-paste; `keytool` from a JDK, `openssl`), outside any git checkout:

```sh
mkdir -p ~/saltboard-dev-key && cd ~/saltboard-dev-key && umask 077
openssl rand -base64 32 | tr -d '\n' > dev-password.txt
keytool -genkeypair -v \
  -keystore saltboard-dev.p12 -storetype PKCS12 \
  -alias saltboard-dev -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Saltboard dev, O=Saltboard" \
  -storepass "$(cat dev-password.txt)"
base64 < saltboard-dev.p12 | tr -d '\n' > saltboard-dev.p12.b64
cat dev-password.txt; echo; cat saltboard-dev.p12.b64; echo
```

Then, in the browser: **Settings → Environments → New environment** `dev` → *Deployment branches and tags*:
*Selected branches and tags* → add `main` → **Add environment secret** three times with the values above (paste the
contents of `saltboard-dev.p12.b64`, of `dev-password.txt`, and `saltboard-dev`). With `gh` instead:
`gh secret set DEV_KEYSTORE_BASE64 --repo saltboard/saltboard --env dev < saltboard-dev.p12.b64` (and the same for
the other two). Finally `rm -rf ~/saltboard-dev-key`.

**No backup needed.** If the dev key is lost or leaks, generate a new one and replace the three secrets; testers
uninstall "Saltboard Dev" once (it holds only test data). The first dev build after setting it up shows the
certificate SHA-256 in its job summary.

**Local builds** never use the dev key: `gradle assembleDebug` signs with your machine's own debug key
(`~/.android/debug.keystore`), and `-PprBuild=true` builds (`assembleRelease` or `assembleDebug`) come out
unsigned.

## 4. Changing the signing key (rotation)

Android 9+ supports **key rotation** (APK Signature Scheme v3): a "proof-of-rotation" lineage, signed with the
old key, tells phones to accept updates signed with the new key. Saltboard needs Android 12+, so every user can
update **without reinstalling** — as long as you still have the old key.

1. Create the new keystore as in §2 (new alias, new password) and back it up.
2. Create the lineage with the old and new keys:
   `apksigner rotate --out saltboard.lineage --old-signer --ks old.p12 --new-signer --ks new.p12`
   and back it up next to both keystores (it contains no secrets, but it is needed for every future release).
3. Sign releases with the new key **plus** the lineage (`apksigner sign … --lineage saltboard.lineage`, or the
   Gradle signing config's lineage). Add the lineage as a repository secret and update `SIGNING_CERT_SHA256`
   to the new certificate; the CI signature check must accept the new fingerprint.
4. Keep the old key safe (offline): it proves the lineage. Announce the new fingerprint in the release notes.

Without the old key (lost) there is no lineage: every user must uninstall and install once (losing cached data;
their Garmin key must be entered again). If the old key **leaked**, rotate as above and say so in a security
advisory — the lineage lets honest updates through, but the leaked key could still sign a malicious build for
phones that never updated, so tell users to update.
