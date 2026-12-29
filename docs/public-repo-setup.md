# Public repository setup (maintainer guide)

Copy-paste steps to create and configure `saltboard/saltboard` (maintainers).
Run them on your computer with `gh` signed in as an owner of the `saltboard` organization (`gh auth status`),
`git`, `python3` (with PyYAML: `pip install pyyaml`) and a JDK (`keytool`). Every command is idempotent or
says what to check.

```sh
export ORG=saltboard REPO=saltboard/saltboard
```

## 1. Create the repository

```sh
gh repo create "$REPO" --public \
  --description "Your own Garmin data, beautifully, on Android. Open source, private by design, unofficial." \
  --homepage "https://saltboard.github.io"
gh repo edit "$REPO" --add-topic android,garmin,jetpack-compose,material3,kotlin,privacy,health,open-source
```

## 2. Repository settings

Squash merge only, the PR title as the commit message, branches deleted after merge, no wiki/projects.
In the web UI: *Settings → General → Pull Requests*: only "Allow squash merging", default commit message
**"Pull request title"** (title only, empty body). Every commit on `main` is then exactly one Conventional Commit,
`type(scope): description (#123)`: GitHub appends the PR number, which links the commit to its PR (release-please
links it in the changelog too). CI checks that the PR title is a valid Conventional Commit; breaking changes use `!`.

```sh
gh api -X PATCH "repos/$REPO" \
  -F allow_squash_merge=true -F allow_merge_commit=false -F allow_rebase_merge=false \
  -f squash_merge_commit_title=PR_TITLE -f squash_merge_commit_message=BLANK \
  -F delete_branch_on_merge=true -F allow_auto_merge=false -F allow_update_branch=true \
  -F has_wiki=false -F has_projects=false -F has_issues=true -F has_discussions=false \
  -F web_commit_signoff_required=false
```

Actions: read-only `GITHUB_TOKEN` by default (workflows ask for more per job), Actions may open PRs,
and **workflows from fork PRs need approval for all outside contributors**:

```sh
gh api -X PUT "repos/$REPO/actions/permissions/workflow" \
  -f default_workflow_permissions=read -F can_approve_pull_request_reviews=true
gh api -X PUT "repos/$REPO/actions/permissions/fork-pr-contributor-approval" \
  -f approval_policy=all_external_contributors
```

The second value lets workflows open pull requests (the release PR without a token of its own, README screenshots).
GitHub has one switch for that and for approving; the ruleset below wants a code owner's review, which no workflow gives.

(UI check: Settings → Actions → General → "Fork pull request workflows from outside collaborators" →
"Require approval for all outside collaborators", called "…all external contributors" in newer UIs. Dev builds do
not depend on it, since only admins can start one, but it keeps fork PRs from spending minutes unasked.)

## 3. Security features

```sh
# Private vulnerability reporting (SECURITY.md points here).
gh api -X PUT "repos/$REPO/private-vulnerability-reporting"
# Secret scanning + push protection, Dependabot security updates.
gh api -X PATCH "repos/$REPO" --input - <<'EOF'
{"security_and_analysis": {
  "secret_scanning": {"status": "enabled"},
  "secret_scanning_push_protection": {"status": "enabled"},
  "dependabot_security_updates": {"status": "enabled"}}}
EOF
gh api -X PUT "repos/$REPO/vulnerability-alerts"
# CodeQL default setup: the workflows and the Python scripts.
gh api -X PATCH "repos/$REPO/code-scanning/default-setup" --input - <<'EOF'
{"state": "configured", "languages": ["actions", "python"], "query_suite": "default"}
EOF
```

CodeQL does not scan the Kotlin code of the app yet: the default setup cannot build it, because it takes an older Gradle than
the project needs. That takes an advanced setup, a workflow of its own (#453).

## 4. Labels

Delete GitHub's default labels and create the project's from `.github/labels.yml` (run inside a checkout of
the new repo, after step 8, or of this folder):

```sh
for l in bug documentation duplicate enhancement "good first issue" "help wanted" invalid question wontfix; do
  gh label delete "$l" --repo "$REPO" --yes 2>/dev/null || true
done
python3 - <<'PY' | sh
import shlex, yaml
for l in yaml.safe_load(open(".github/labels.yml")):
    print("gh label create {} --repo saltboard/saltboard --color {} --description {} --force".format(
        shlex.quote(l["name"]), l["color"], shlex.quote(l["description"])))
PY
gh label list --repo "$REPO" --limit 100
```

## 5. Secrets and variables

1. **Release signing**: follow [android/docs/release-signing.md](../android/docs/release-signing.md) §2 (creates
   the `release` environment, the four `SIGNING_*` secrets and the `SIGNING_CERT_SHA256` variable). Do the
   backup step before anything else.
2. **Dev signing**: follow the [Dev key](../android/docs/release-signing.md#dev-key) section: generate the dev
   key, create the environment **`dev`** (deployment branches: `main` only, no required reviewers) and paste its
   three secrets `DEV_KEYSTORE_BASE64`, `DEV_KEYSTORE_PASSWORD`, `DEV_KEY_ALIAS` in the browser. No backup.
3. **release-please token** (recommended): the checks of a pull request opened with the default
   `GITHUB_TOKEN` wait until a person approves them, after every update of the release PR. Create a fine-grained personal
   access token (or a GitHub App) limited to `saltboard/saltboard` with *Contents: read and write* and
   *Pull requests: read and write*, then:

   ```sh
   gh secret set RELEASE_PLEASE_TOKEN --repo "$REPO"     # paste the token
   ```

   Without it, `release.yml` falls back to `GITHUB_TOKEN`; then click **Approve workflows to run** on the release PR.
   The workflow README screenshots always works this way ([docs/screenshots/README.md](screenshots/README.md)).
4. No other secrets: the public workflows never set `ORG_GRADLE_PROJECT_fitProductNames` (FIT SDK product names
   stay out of public builds until Garmin agrees in writing).

## 6. Ruleset for `main`

No direct pushes, no force pushes or deletion, pull requests with resolved conversations, required checks.
The owner can bypass only through a pull request (needed to merge their own PRs, which GitHub cannot
approve):

```sh
gh api -X POST "repos/$REPO/rulesets" --input - <<'EOF'
{
  "name": "main",
  "target": "branch",
  "enforcement": "active",
  "conditions": {"ref_name": {"include": ["~DEFAULT_BRANCH"], "exclude": []}},
  "bypass_actors": [{"actor_type": "OrganizationAdmin", "actor_id": 1, "bypass_mode": "pull_request"}],
  "rules": [
    {"type": "deletion"},
    {"type": "non_fast_forward"},
    {"type": "required_linear_history"},
    {"type": "pull_request", "parameters": {
      "required_approving_review_count": 1,
      "dismiss_stale_reviews_on_push": true,
      "require_code_owner_review": true,
      "require_last_push_approval": false,
      "required_review_thread_resolution": true,
      "allowed_merge_methods": ["squash"]}},
    {"type": "required_status_checks", "parameters": {
      "strict_required_status_checks_policy": true,
      "do_not_enforce_on_create": false,
      "required_status_checks": [
        {"context": "Android"},
        {"context": "Repository checks"},
        {"context": "PR title and commits"}]}}
  ]
}
EOF
```

Check in Settings → Rules → Rulesets that the check names match the first CI run (they are the job names in
`ci.yml` and `commits.yml`). "Android" is a gate job that passes only when the parallel jobs "Android lint",
"Android build" and every part of "Android tests" succeeded and every test class ran in exactly one part, so those jobs
are not listed as required checks. Tag protection for releases (only release-please and the owner create `v*` tags):

```sh
gh api -X POST "repos/$REPO/rulesets" --input - <<'EOF'
{"name": "release tags", "target": "tag", "enforcement": "active",
 "conditions": {"ref_name": {"include": ["refs/tags/v*"], "exclude": []}},
 "bypass_actors": [{"actor_type": "OrganizationAdmin", "actor_id": 1, "bypass_mode": "always"},
                   {"actor_type": "Integration", "actor_id": 15368, "bypass_mode": "always"}],
 "rules": [{"type": "deletion"}, {"type": "non_fast_forward"}, {"type": "update"}]}
EOF
```

(`15368` is the GitHub Actions app. Review the bypass list if you use a GitHub App for release-please.)

## 7. Website repository

```sh
gh repo create saltboard/saltboard.github.io --public --description "Saltboard website" \
  --homepage "https://saltboard.github.io"
gh api -X POST repos/saltboard/saltboard.github.io/pages -f build_type=workflow
```

Publish the site with its own guide (`docs/setup.md` in the website repository).

## 8. Force an update (emergency procedure)

`app-versions.json` at the repository root decides which app versions must update (ADR 0011, schema
`docs/app-versions.md`). Apps read it from `main` at most once a day, so a change reaches everyone within about a day
of the merge (sooner for people who open the app after their last check is 24 h old).

1. Make sure the fixed version is **released** (a `vX.Y.Z` release marked Latest, APK verified with the `release`
   skill). Never set `minimum` above the newest released version: everyone would be locked out with nothing to
   install. A nightly or canary of X compares below X, so their users are asked to update too. Dev builds never
   read the file.
2. Open a pull request that changes only `app-versions.json`:

   ```sh
   git switch -c fix/force-update-X.Y.Z
   # edit app-versions.json: "minimum": "X.Y.Z" (and "recommended" at least that), optional English "message"
   git commit -am "fix(update): require X.Y.Z (<one-line reason>)"
   gh pr create --fill
   ```

   For a softer nudge raise only `recommended`: people get a dismissible banner instead of the blocking screen.
3. Review (CI parses the file in `AppVersionsParserTest`), squash merge, then check the raw file:
   `curl -s https://raw.githubusercontent.com/saltboard/saltboard/main/app-versions.json` (the CDN can take a
   few minutes).
4. To undo a mistake, lower `minimum` the same way; apps that already stored the wrong file unblock at their next
   successful check (the blocking screen stays until then).
