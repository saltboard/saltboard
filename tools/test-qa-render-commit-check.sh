#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Tests for the step "Check that the commit belongs to the source repository" of .github/workflows/qa-render.yml:
# the step's script runs against a throwaway bare repository served over file:// and a stand-in for `gh api`.
# Run: tools/test-qa-render-commit-check.sh
set -eu

root="$(cd "$(dirname "$0")/.." && pwd)"
failures=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# The step's `run: |` block, without its 10-space indentation.
awk '
  /^      - name: Check that the commit belongs to the source repository$/ { step = 1; next }
  step && /^        run: \|$/ { body = 1; next }
  body && /^          / { print substr($0, 11); next }
  body && /^$/ { print ""; next }
  body { exit }
' "$root/.github/workflows/qa-render.yml" > "$work/step.sh"
if ! grep -q 'git clone' "$work/step.sh"; then
  echo "FAIL the step was not found in qa-render.yml"
  exit 1
fi

# The source repository: main (A, B and 3000 more), a branch (C), a commit only a tag reaches (T), pull request heads (F open,
# G closed, H open but moved on in the API, N not answered by the API, O whose API answer names another base
# repository), a commit only a pull request's merge ref reaches (M), and a commit in the object store under no branch,
# tag or pull ref (U), as a fork's commit is.
server="$work/server/saltboard/saltboard.git"
git init -q --bare "$server"
git -C "$server" config uploadpack.allowFilter true
git init -q "$work/src"
cd "$work/src"
git config user.name test
git config user.email test@example.com
git config commit.gpgsign false
commit() {
  git commit -q --allow-empty -m "$1"
  git rev-parse HEAD
}
a=$(commit "chore: a")
b=$(commit "chore: b")
git checkout -q -b feature
c=$(commit "feat: c")
git checkout -q --detach "$a"
t=$(commit "chore: t")
git tag -a -m t v1 "$t"
f=$(commit "feat: f")
g=$(commit "feat: g")
h=$(commit "feat: h")
u=$(commit "feat: u")
n=$(commit "feat: n")
o=$(commit "feat: o")
m=$(commit "feat: m")
# A long history on main (newest first in `git rev-list`), so a check that stops reading early is caught.
{
  for i in $(seq 1 3000); do
    printf 'commit refs/heads/long\nmark :%s\ncommitter test <test@example.com> %s +0000\ndata 10\nchore: %s\n' \
      "$i" "$((1700000000 + i))" "$(printf '%03d' $((i % 1000)))"
    if [ "$i" -eq 1 ]; then printf 'from %s\n' "$b"; fi
    echo
  done
} | git fast-import --quiet
b=$(git rev-parse refs/heads/long)
git -c push.negotiate=false push -q "$server" "$b:refs/heads/main" "$c:refs/heads/feature" refs/tags/v1 \
  "$f:refs/pull/7/head" "$g:refs/pull/8/head" "$h:refs/pull/9/head" "$u:refs/forks/u" \
  "$n:refs/pull/10/head" "$o:refs/pull/11/head" "$m:refs/pull/12/merge"

# `gh api repos/<repository>/pulls/<n> --jq …`: the answer from pulls/<n>, or a failure.
mkdir -p "$work/bin" "$work/pulls"
cat > "$work/bin/gh" <<'GH'
#!/bin/sh
cat "$PULLS/${2##*/}" 2> /dev/null || { echo "gh: Not Found (HTTP 404)" >&2; exit 1; }
GH
chmod +x "$work/bin/gh"
echo "open $f saltboard/saltboard" > "$work/pulls/7"
echo "closed $g saltboard/saltboard" > "$work/pulls/8"
echo "open $a saltboard/saltboard" > "$work/pulls/9"
echo "open $o someone/saltboard" > "$work/pulls/11"
echo "open $m saltboard/saltboard" > "$work/pulls/12"

# expect <ok|refused> <name> <sha> [<dependency_store>]
expect() {
  rm -rf "$work/runner"
  mkdir -p "$work/runner"
  if out=$(cd "$work/runner" && env SHA="$3" DEPENDENCY_STORE="${4:-none}" SOURCE_REPOSITORY=saltboard/saltboard \
    GITHUB_SERVER_URL="file://$work/server" RUNNER_TEMP="$work/runner" GIT_NO_LAZY_FETCH=1 PULLS="$work/pulls" \
    PATH="$work/bin:$PATH" bash -e "$work/step.sh" 2>&1); then
    got=ok
  else
    got=refused
  fi
  if [ "$got" = "$1" ] && { [ "$got" = ok ] || printf '%s' "$out" | grep -Eq "^::error::$3 is (neither|not on main)"; }; then
    echo "ok   $2: $got"
  else
    echo "FAIL $2: expected $1, got $got"
    printf '%s\n' "$out" | sed 's/^/     /'
    failures=$((failures + 1))
  fi
}

expect ok "head of main" "$b"
expect ok "older commit on main" "$a"
expect ok "head of another branch" "$c"
expect ok "commit reached only through a tag" "$t"
expect ok "head of an open pull request" "$f"
expect refused "head of a closed pull request" "$g"
expect refused "old head of an open pull request" "$h"
expect refused "commit only in the object store (a fork's)" "$u"
expect refused "head of a pull request the API does not answer" "$n"
expect refused "head of a pull request into another repository" "$o"
expect refused "commit only a merge ref reaches" "$m"
expect refused "unknown commit" 0123456789abcdef0123456789abcdef01234567
expect ok "store: older commit on main" "$a" write
expect refused "store: head of another branch" "$c" write
expect refused "store: commit reached only through a tag" "$t" write
expect refused "store: head of an open pull request" "$f" write

if [ "$failures" -ne 0 ]; then
  echo "$failures test(s) failed."
  exit 1
fi
echo "All tests passed."
