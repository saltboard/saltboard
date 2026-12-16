#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Tests for tools/check-spdx-years.sh in throwaway git repositories. Run: tools/test-check-spdx-years.sh
set -eu

script="$(cd "$(dirname "$0")" && pwd)/check-spdx-years.sh"
failures=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
owner='Bartłomiej Krukowski and the Saltboard contributors'

# header <file> <year field>: a two-line SPDX header in shell comment syntax.
# REUSE-IgnoreStart
header() {
  printf '# SPDX-FileCopyrightText: %s %s\n# SPDX-License-Identifier: Apache-2.0\n' "$2" "$owner" > "$1"
}
# REUSE-IgnoreEnd

# new_repo <name>: a repository with one committed file from 2026; its first commit is the base.
new_repo() {
  dir="$work/$1"
  mkdir -p "$dir/tools"
  cd "$dir"
  git init -q
  git config user.name test
  git config user.email test@example.com
  git config commit.gpgsign false
  cp "$script" tools/
  header old.sh 2026
  git add -A
  git commit -qm "chore: base"
}

commit() {
  git add -A
  git commit -qm "chore: change"
}

# expect <ok|fail> <name> <today> [script arguments]: the check's result in the current repository.
expect() {
  want=$1
  name=$2
  today=$3
  shift 3
  if SPDX_YEAR_TODAY=$today sh tools/check-spdx-years.sh "$@" > "$work/$name.log" 2>&1; then
    got=ok
  else
    got=fail
  fi
  if [ "$got" = "$want" ]; then
    echo "ok   $name: $got"
  else
    echo "FAIL $name: expected $want, got $got"
    cat "$work/$name.log"
    failures=$((failures + 1))
  fi
}

new_repo existing-file-keeps-its-year
expect ok existing-file-keeps-its-year 2027

new_repo range
header range.sh 2026-2027
commit
expect fail range 2027

new_repo range-in-reuse-toml
printf 'SPDX-FileCopyrightText = "2026-2027 %s"\n' "$owner" > REUSE.toml
commit
expect fail range-in-reuse-toml 2027

new_repo before-project-start
header old.sh 2025
commit
expect fail before-project-start 2027

new_repo future-year
header future.sh 2028
commit
expect fail future-year 2027

new_repo placeholder
# shellcheck disable=SC2016 # Spotless's literal $YEAR token
header gradle.sh '$YEAR'
commit
expect ok placeholder 2027

new_repo new-file-current-year
base=$(git rev-parse HEAD)
header new.sh 2027
commit
expect ok new-file-current-year 2027 "$base"

new_repo new-file-old-year
base=$(git rev-parse HEAD)
header new.sh 2026
commit
expect fail new-file-old-year 2027 "$base"

new_repo new-file-pull-request-opened-last-year
base=$(git rev-parse HEAD)
header new.sh 2026
commit
expect ok new-file-pull-request-opened-last-year 2027 "$base" 2026

new_repo moved-file-keeps-its-year
base=$(git rev-parse HEAD)
mkdir moved
git mv old.sh moved/old.sh
git commit -qm "chore: move"
expect ok moved-file-keeps-its-year 2027 "$base"

if [ "$failures" -ne 0 ]; then
  echo "$failures test(s) failed" >&2
  exit 1
fi
echo "all check-spdx-years tests passed"
