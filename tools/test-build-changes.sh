#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Tests for tools/build-changes.sh in throwaway git repositories. Run: tools/test-build-changes.sh
set -eu

# Links only where a test passes --repo, also in GitHub Actions (which sets GITHUB_REPOSITORY).
unset GITHUB_REPOSITORY

root="$(cd "$(dirname "$0")/.." && pwd)"
script="$root/tools/build-changes.sh"
config="$root/release-please-config.json"
failures=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# new_repo <name>: an empty repository with one commit.
new_repo() {
  dir="$work/$1"
  mkdir -p "$dir"
  cd "$dir"
  git init -q
  git config user.name test
  git config user.email test@example.com
  git config commit.gpgsign false
  git commit -q --allow-empty -m "chore: initial public release"
}

commit() {
  git commit -q --allow-empty -m "$1"
}

# expect <name> <expected output> [script arguments]: the script's output for the current repository.
expect() {
  name=$1
  want=$2
  shift 2
  got=$(sh "$script" --config "$config" "$@" 2>&1 || echo "error")
  if [ "$got" = "$want" ]; then
    echo "ok   $name"
  else
    echo "FAIL $name"
    echo "--- expected"
    printf '%s\n' "$want"
    echo "--- got"
    printf '%s\n' "$got"
    failures=$((failures + 1))
  fi
}

# fails <name> [script arguments]: the script must exit with an error.
fails() {
  name=$1
  shift
  if sh "$script" --config "$config" "$@" > /dev/null 2>&1; then
    echo "FAIL $name: expected an error"
    failures=$((failures + 1))
  else
    echo "ok   $name: error"
  fi
}

new_repo grouped
git tag nightly/0.1.0-beta.1.nightly.20261207
commit "docs: fix a typo (#3)"
commit "fix(auth): keep the key after a restart (#4)"
commit "feat(share): add a poster style (#5)"
commit "ci: pin an action (#6)"
commit "perf(sync): read the cache once (#7)"
commit "feat: add a card (#8)"
commit "chore(deps): bump a library (#9)"
commit "docs: explain the channels (#10)"
commit "Update README.md"
expect "grouped by type, newest first, other types folded" "### Changes since nightly 0.1.0-beta.1.nightly.20261207

#### Features

- add a card ([#8](https://github.com/o/r/pull/8))
- **share:** add a poster style ([#5](https://github.com/o/r/pull/5))

#### Bug fixes

- **auth:** keep the key after a restart ([#4](https://github.com/o/r/pull/4))

#### Performance

- **sync:** read the cache once ([#7](https://github.com/o/r/pull/7))

Other changes: Documentation: [#10](https://github.com/o/r/pull/10), [#3](https://github.com/o/r/pull/3); \
CI: [#6](https://github.com/o/r/pull/6); Chores: [#9](https://github.com/o/r/pull/9); \
Other: [$(git rev-parse --short HEAD)](https://github.com/o/r/commit/$(git rev-parse HEAD))." \
  --repo o/r --since "nightly 0.1.0-beta.1.nightly.20261207" nightly/0.1.0-beta.1.nightly.20261207 HEAD

new_repo breaking
base=$(git rev-parse HEAD)
commit "feat(sync)!: change the cache format (#11)"
git commit -q --allow-empty -m "refactor: move the settings (#12)" -m "BREAKING CHANGE: the settings reset"
commit "revert: feat: add a card (#13)"
expect "breaking changes first, any type; no repository: plain references" "### Changes since $(git rev-parse --short "$base")

#### Breaking changes

- move the settings (#12)
- **sync:** change the cache format (#11)

#### Reverts

- feat: add a card (#13)" "$base" HEAD

new_repo no-pr
base=$(git rev-parse HEAD)
commit "fix: a direct commit"
sha=$(git rev-parse HEAD)
expect "a commit without a pull request links the commit" "### Changes since the previous canary

#### Bug fixes

- a direct commit ([${sha%"${sha#???????}"}](https://github.com/o/r/commit/$sha))" \
  --repo o/r --since "the previous canary" "$base" HEAD

new_repo only-other
base=$(git rev-parse HEAD)
commit "ci: a (#1)"
expect "only hidden types: one line" "### Changes since base

Other changes: CI: #1." --since base "$base" HEAD

new_repo unchanged
expect "previous build is this commit" "### Changes since nightly x

No changes." --since "nightly x" HEAD HEAD

new_repo no-previous
i=1
while [ "$i" -le 25 ]; do
  commit "fix: change $i (#$i)"
  i=$((i + 1))
done
want="### Latest changes

No previous build of this channel to compare with: the last 20 commits.

#### Bug fixes
"
i=25
while [ "$i" -ge 6 ]; do
  want="$want
- change $i (#$i)"
  i=$((i - 1))
done
expect "no previous build: the last 20 commits" "$want" "" HEAD
expect "unknown previous build: the last 20 commits" "$want" "0000000000000000000000000000000000000000" HEAD

new_repo not-ancestor
git checkout -q -b side
commit "feat: on a side branch (#2)"
side=$(git rev-parse HEAD)
git checkout -q -
commit "fix: on main (#3)"
expect "previous build not an ancestor: the last 20 commits" "### Latest changes

No previous build of this channel to compare with: the last 20 commits.

#### Bug fixes

- on main (#3)

Other changes: Chores: $(git rev-parse --short HEAD~1)." "$side" HEAD

new_repo merges
base=$(git rev-parse HEAD)
git checkout -q -b topic
commit "feat: on a topic branch (#4)"
git checkout -q -
git merge -q --no-ff -m "Merge pull request #4 from o/topic" topic
expect "merge commits are left out" "### Changes since $(git rev-parse --short "$base")

#### Features

- on a topic branch (#4)" "$base" HEAD

new_repo bad-input
fails "unknown head" "" no-such-ref
fails "missing arguments" HEAD
fails "unknown option" --nope "" HEAD

if [ "$failures" -ne 0 ]; then
  echo "$failures test(s) failed" >&2
  exit 1
fi
echo "all build-changes tests passed"
