#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Tests for the step "Check" of .github/workflows/commits.yml (PR title and commits): the step's script runs in
# clones of a throwaway bare repository that keeps pull request heads under refs/pull/<n>/head, as GitHub does.
# Run: tools/test-commits-check.sh
set -eu

root="$(cd "$(dirname "$0")/.." && pwd)"
failures=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# The step's `run: |` block, without its 10-space indentation.
awk '
  /^      - name: Check$/ { step = 1; next }
  step && /^        run: \|$/ { body = 1; next }
  body && /^          / { print substr($0, 11); next }
  body && /^$/ { print ""; next }
  body { exit }
' "$root/.github/workflows/commits.yml" > "$work/step.sh"
if ! grep -q 'git log' "$work/step.sh"; then
  echo "FAIL the step was not found in commits.yml"
  exit 1
fi

# The origin: main (A), pull request 1 (good commits and a merge, fixup and revert commit), pull request 2 (one
# commit that is not a Conventional Commit) and pull request 3 (a good commit), each only under refs/pull/<n>/head.
server="$work/origin.git"
git init -q --bare -b main "$server"
# GitHub serves any commit of the repository by SHA, also one only a pull request ref holds.
git -C "$server" config uploadpack.allowReachableSHA1InWant true
git init -q "$work/src"
cd "$work/src"
git config user.name test
git config user.email test@example.com
git config commit.gpgsign false
commit() {
  git commit -q --allow-empty -m "$1"
  git rev-parse HEAD
}
a=$(commit "chore: start")
git -c push.negotiate=false push -q "$server" "$a:refs/heads/main"
git checkout -q --detach "$a"
commit "feat(today): add weight card" > /dev/null
side=$(commit "fix: side")
git checkout -q --detach "$a"
commit "docs: notes" > /dev/null
git merge -q --no-ff -m "Merge branch 'side'" "$side"
commit "fixup! docs: notes" > /dev/null
good=$(commit 'Revert "docs: notes"')
git checkout -q --detach "$a"
bad=$(commit "Add a weight card")
git checkout -q --detach "$a"
third=$(commit "ci: third")
git -c push.negotiate=false push -q "$server" "$good:refs/pull/1/head" "$bad:refs/pull/2/head" "$third:refs/pull/3/head"

# The checkout of the check: main and, with a pull request number, that pull request's head (as the merge ref
# of an open pull request holds it).
clone() {
  rm -rf "$work/checkout"
  git clone -q --no-local "$server" "$work/checkout"
  if [ -n "$1" ]; then
    git -C "$work/checkout" fetch -q origin "refs/pull/$1/head"
  fi
}

# expect <ok|fail> <name> <title> <base> <head> [pull request in the checkout]
expect() {
  clone "${6:-}"
  if out=$(cd "$work/checkout" && env TITLE="$3" BASE="$4" HEAD="$5" bash -e "$work/step.sh" 2>&1); then
    got=ok
  else
    got=fail
  fi
  if [ "$got" = "$1" ]; then
    echo "ok   $2: $got"
  else
    echo "FAIL $2: expected $1, got $got"
    printf '%s\n' "$out" | sed 's/^/     /'
    failures=$((failures + 1))
  fi
}

expect ok "good title and commits, merge, fixup and revert" "feat(today): add weight card" "$a" "$good" 1
expect fail "commit that is not a Conventional Commit" "feat(today): add weight card" "$a" "$bad" 2
expect fail "title that is not a Conventional Commit" "Add a weight card" "$a" "$good" 1
expect ok "no commits" "chore: nothing" "$a" "$a"
expect ok "head missing from the checkout is fetched by SHA" "feat(today): add weight card" "$a" "$good"
expect fail "commit missing from the checkout and the origin" "feat(today): add weight card" "$a" \
  0123456789abcdef0123456789abcdef01234567
expect fail "missing commit fetched, then checked" "feat(today): add weight card" "$a" "$bad"
expect ok "another pull request's head" "ci: third" "$a" "$third"

# A failing `git log` fails the check: here the base is not a revision.
expect fail "git log fails" "feat(today): add weight card" "not-a-revision" "$good" 1

if [ "$failures" -ne 0 ]; then
  echo "$failures test(s) failed."
  exit 1
fi
echo "All tests passed."
