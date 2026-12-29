# Security policy

## Reporting a vulnerability

**Please do not open a public issue for security problems.** Report them privately through GitHub:

1. Go to the [Security tab](https://github.com/saltboard/saltboard/security) of this repository.
2. Click **Report a vulnerability** (GitHub private vulnerability reporting).
3. Describe the problem, the affected version (Settings → About shows version and commit), steps to
   reproduce and the impact you expect.

Never include a real Personal API key, access token or someone's health data in a report; use a revoked key
or synthetic data.

What happens next:

- We acknowledge the report within **7 days** and keep you updated in the advisory.
- We aim to release a fix within **30 days** for High and Critical issues, sooner when users are at risk.
- We publish a GitHub Security Advisory with the fix and credit you, unless you prefer to stay anonymous.

## Supported versions

Only the **latest stable release** and the latest nightly and canary builds get security fixes. There are no backports.

## Scope

In scope: the Android app in this repository (storage of the key and token, network security, exported
components, data leaks through logs, backups, share images, intents), the build and release workflows, and the
signing setup.

Out of scope: Garmin's services and the Personal API itself (report those to Garmin), the user's own device
being rooted or compromised, and denial of service against Garmin through a user's own key.

## How we keep the app secure

- Key and token encrypted with an Android Keystore key (AES-256-GCM, StrongBox when available); see
  [PRIVACY.md](PRIVACY.md).
- Every pull request goes through the `security-audit` skill (`.claude/skills/security-audit/SKILL.md`) and a CI
  check that fails on new network hosts, tracking SDKs, and dependencies or permissions outside the allowlist.
- GitHub secret scanning with push protection, Dependabot and CodeQL are enabled. CodeQL scans the workflows and the Python
  scripts, not yet the Kotlin code of the app ([#453](https://github.com/saltboard/saltboard/issues/453)).
- Release APKs are signed with a private key that is never committed ([android/docs/release-signing.md](android/docs/release-signing.md));
  release notes publish the certificate fingerprint. Dev builds of pull requests ("Saltboard Dev", a separate app
  id) use a separate dev key: only a repository admin can start one, the job that builds the PR code has no
  secrets, and the job that signs the APK never runs PR code.
