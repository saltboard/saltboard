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

# new_file <file> <year field>: a header and enough own content that git does not see a copy of old.sh.
new_file() {
  header "$1" "$2"
  printf 'echo "a new script that shares only its licence header with old.sh"\nexit 0\n' >> "$1"
}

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

# expect <ok|fail> <name> <today> [script arguments]: the check's result in the current repository. A
# failure counts only with an error annotation, so a crash of the check does not pass a "fail" case.
expect() {
  want=$1
  name=$2
  today=$3
  shift 3
  if SPDX_YEAR_TODAY=$today sh tools/check-spdx-years.sh "$@" > "$work/$name.log" 2>&1; then
    got=ok
  elif grep -q '^::error file=' "$work/$name.log"; then
    got=fail
  else
    got=crash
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

# REUSE-IgnoreStart
new_repo missing-year
printf '# SPDX-FileCopyrightText: %s\n' "$owner" > missing.sh
commit
expect fail missing-year 2027

new_repo docs-placeholder
printf 'SPDX-FileCopyrightText: <year> %s\n' "$owner" > doc.md
# shellcheck disable=SC2016 # the literal \$YEAR of a Kotlin string
printf '"// SPDX-FileCopyrightText: \\$YEAR %s",\n' "$owner" > build.gradle.kts
commit
expect ok docs-placeholder 2027

new_repo third-party-range
printf '# SPDX-FileCopyrightText: 2015-2027 Example Authors\n' > vendor.sh
printf 'SPDX-FileCopyrightText = "2010-2020 Example Authors"\n' > REUSE.toml
commit
expect ok third-party-range 2027

new_repo range-in-reuse-toml-array
printf 'SPDX-FileCopyrightText = [\n  "2018 Example Authors",\n  "2026-2027 %s",\n]\n' "$owner" > REUSE.toml
commit
expect fail range-in-reuse-toml-array 2027
# REUSE-IgnoreEnd

new_repo new-file-current-year
base=$(git rev-parse HEAD)
new_file new.sh 2027
commit
expect ok new-file-current-year 2027 "$base"

new_repo new-file-old-year
base=$(git rev-parse HEAD)
new_file new.sh 2026
commit
expect fail new-file-old-year 2027 "$base"

new_repo new-file-pull-request-opened-last-year
base=$(git rev-parse HEAD)
new_file new.sh 2026
commit
expect ok new-file-pull-request-opened-last-year 2027 "$base" 2026

new_repo moved-file-keeps-its-year
base=$(git rev-parse HEAD)
mkdir moved
git mv old.sh moved/old.sh
git commit -qm "chore: move"
expect ok moved-file-keeps-its-year 2027 "$base"

new_repo copied-file-keeps-its-year
base=$(git rev-parse HEAD)
cp old.sh copy.sh
commit
expect ok copied-file-keeps-its-year 2027 "$base"

if [ "$failures" -ne 0 ]; then
  echo "$failures test(s) failed" >&2
  exit 1
fi
echo "all check-spdx-years tests passed"
