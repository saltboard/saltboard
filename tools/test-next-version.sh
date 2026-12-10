#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Tests for tools/next-version.sh in throwaway git repositories. Run: tools/test-next-version.sh
set -eu

script="$(cd "$(dirname "$0")" && pwd)/next-version.sh"
failures=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# new_repo <name>: an empty repository with version.txt = 0.1.0 and one commit.
new_repo() {
  dir="$work/$1"
  mkdir -p "$dir"
  cd "$dir"
  git init -q
  git config user.name test
  git config user.email test@example.com
  git config commit.gpgsign false
  echo "0.1.0" > version.txt
  git add version.txt
  git commit -qm "chore: initial public release"
}

commit() {
  git commit -q --allow-empty -m "$1"
}

# expect <version> <name> [script options]: the script's answer for the repository in the current directory.
expect() {
  want=$1
  name=$2
  shift 2
  got=$(sh "$script" "$@" version.txt 2>&1 || echo "error")
  if [ "$got" = "$want" ]; then
    echo "ok   $name: $got"
  else
    echo "FAIL $name: expected $want, got $got"
    failures=$((failures + 1))
  fi
}

# fails <name> [script options]: the script must exit with an error.
fails() {
  name=$1
  shift
  if sh "$script" "$@" version.txt > /dev/null 2>&1; then
    echo "FAIL $name: expected an error"
    failures=$((failures + 1))
  else
    echo "ok   $name: error"
  fi
}

# release_as <version>: a release-please-config.json with release-as next to version.txt.
release_as() {
  printf '{\n  "release-type": "simple",\n  "release-as": "%s",\n  "packages": { ".": {} }\n}\n' "$1" \
    > release-please-config.json
}

new_repo no-tag
commit "feat: add a thing"
expect 0.1.0 "no release tag yet"

new_repo fix-only
git tag v0.1.0
commit "fix(auth): keep the key"
commit "docs: typo"
expect 0.1.1 "fix after 0.1.0"

new_repo feat
git tag v0.1.0
commit "fix: a"
commit "feat(share): add a style"
expect 0.2.0 "feat after 0.1.0"

new_repo breaking-0x
git tag v0.3.2
commit "feat(sync)!: change the cache format"
expect 0.4.0 "breaking change while 0.x"

new_repo breaking-footer-0x
git tag v0.3.2
git commit -q --allow-empty -m "refactor: x" -m "BREAKING CHANGE: settings reset"
expect 0.4.0 "BREAKING CHANGE footer while 0.x"

new_repo breaking-1x
git tag v1.2.3
commit "fix!: drop the old key format"
expect 2.0.0 "breaking change after 1.0"

new_repo feat-1x
git tag v1.2.3
commit "feat: add a card"
expect 1.3.0 "feat after 1.0"

new_repo latest-tag
git tag v0.1.0
commit "fix: a"
git tag v0.1.1
commit "fix: b"
git tag v0.10.0
commit "fix: c"
expect 0.10.1 "latest tag by version, not by name"

new_repo nightly-tags-ignored
git tag v0.1.0
commit "fix: a"
git tag nightly-latest
git tag nightly/0.1.1-nightly.20261207
git tag canary
git tag v0.2.0-rc.1
expect 0.1.1 "nightly, canary and pre-release tags are ignored"

new_repo at-tag
git tag v0.1.0
expect 0.1.1 "no commit since the tag"

new_repo build-after-stable
git tag v1.2.3
commit "feat: add a card"
expect 1.3.0-nightly.20261207 "nightly after a stable release" --build nightly.20261207
expect 1.3.0-dev.pr12.3 "dev build after a stable release" --build dev.pr12.3

# Betas (docs/adr/0010-beta-until-1-0.md): release-please's prerelease versioning.

new_repo first-beta-release-as
release_as 0.1.0-beta.1
expect 0.1.0-beta.1 "no tag, release-as the first beta"
expect 0.1.0-beta.0.canary.5 "canary before the first beta" --build canary.5

new_repo first-beta-version-file
echo "0.1.0-beta.1" > version.txt
expect 0.1.0-beta.1 "no tag, version.txt the first beta"
expect 0.1.0-beta.0.nightly.20261207 "nightly before the first beta" --build nightly.20261207

new_repo after-beta
git tag v0.1.0-beta.1
commit "feat(share): add a style"
expect 0.1.0-beta.2 "feat after a beta bumps the beta number"
expect 0.1.0-beta.1.nightly.20261207 "nightly after a beta" --build nightly.20261207
expect 0.1.0-beta.1.nightly.20261207.2 "second nightly of a day" --build nightly.20261207.2
expect 0.1.0-beta.1.canary.57 "canary after a beta" --build canary.57
expect 0.1.0-beta.1.dev.pr12.3 "dev build after a beta" --build dev.pr12.3

new_repo after-beta-breaking
git tag v0.1.0-beta.4
commit "feat(sync)!: change the cache format"
expect 0.1.0-beta.5 "breaking change after a beta"

new_repo latest-beta-by-number
git tag v0.1.0-beta.2
commit "fix: a"
git tag v0.1.0-beta.10
commit "fix: b"
git tag v0.1.0-beta.9
expect 0.1.0-beta.11 "latest beta by number, not by name"

new_repo stable-above-its-betas
git tag v1.0.0-beta.3
commit "fix: a"
git tag v1.0.0
commit "fix: b"
expect 1.0.1 "a release sorts above its betas"

new_repo stale-release-as
release_as 0.1.0-beta.1
git tag v0.1.0-beta.1
commit "fix: a"
expect 0.1.0-beta.2 "release-as of an existing tag is ignored"

new_repo new-beta-line
release_as 0.2.0-beta.1
git tag v0.1.0-beta.3
commit "feat: a"
expect 0.2.0-beta.1 "release-as starts a new beta line"
expect 0.2.0-beta.0.nightly.20261207 "nightly before a new beta line" --build nightly.20261207

new_repo cut-1-0
release_as 1.0.0
git tag v0.4.0-beta.7
commit "fix: a"
expect 1.0.0 "release-as 1.0.0 after the betas"
expect 1.0.0-canary.9 "canary before 1.0.0" --build canary.9

new_repo major-beta-cycle
release_as 2.0.0-beta.1
git tag v1.4.0
commit "feat!: new storage"
expect 2.0.0-beta.1 "a 2.0 beta cycle after 1.x"
git tag v2.0.0-beta.1
commit "fix: a"
expect 2.0.0-beta.2 "the next beta of the 2.0 cycle"

new_repo bad-input
fails "bad build suffix" --build "nightly..1"
if sh "$script" --build > /dev/null 2>&1; then
  echo "FAIL missing build suffix: expected an error"
  failures=$((failures + 1))
else
  echo "ok   missing build suffix: error"
fi
echo "0.1" > version.txt
fails "version.txt is not a version"
echo "0.1.0-rc.1" > version.txt
fails "version.txt is not a release or beta"

if [ "$failures" -ne 0 ]; then
  echo "$failures test(s) failed" >&2
  exit 1
fi
echo "all next-version tests passed"
