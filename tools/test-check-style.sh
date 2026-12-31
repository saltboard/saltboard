#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Tests for tools/check-style.sh: its ktlint and detekt versions are the build's, and in a throwaway git repository
# with the build's settings it reports what CI's "Android lint" job reports, only in changed files. The real tools
# run, so the pinned downloads and checksums are tested too. Run: tools/test-check-style.sh
set -eu

root="$(cd "$(dirname "$0")/.." && pwd)"
failures=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

not_ok() {
  failures=$((failures + 1))
  echo "not ok - $1"
}

# same_version <tool>: the version in the script is the one in the version catalog.
same_version() {
  build=$(sed -n "s/^$1 = \"\(.*\)\"$/\1/p" "$root/android/gradle/libs.versions.toml")
  script=$(sed -n "s/^$1_version=//p" "$root/tools/check-style.sh")
  if [ -n "$build" ] && [ "$build" = "$script" ]; then
    echo "ok - $1 $script is the build's version"
  else
    not_ok "$1: the build uses '$build', tools/check-style.sh '$script'; update its version and SHA-256"
  fi
}

# check <name> <expected exit code> <expected text, or empty> [<argument>...]: runs the script in the repository.
check() {
  name=$1 expected=$2 text=$3
  shift 3
  code=0
  tools/check-style.sh "$@" > "$work/out" 2>&1 || code=$?
  if [ "$code" -eq "$expected" ] && grep -qF -- "$text" "$work/out"; then
    echo "ok - $name"
  else
    not_ok "$name (exit code $code, expected $expected with '$text')"
    cat "$work/out"
  fi
}

# kotlin <file> <code>: a Kotlin file with the licence header.
# REUSE-IgnoreStart
kotlin() {
  {
    echo "// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors"
    printf '// SPDX-License-Identifier: Apache-2.0\n\npackage io.github.saltboard\n\n%s\n' "$2"
  } > "$src/$1"
}
# REUSE-IgnoreEnd

same_version ktlint
same_version detekt

mkdir -p "$work/repo/tools" "$work/repo/android/config"
cd "$work/repo"
cp "$root/tools/check-style.sh" tools/
cp "$root/android/.editorconfig" android/
cp -r "$root/android/config/detekt" android/config/
src=android/app/src/main/kotlin/io/github/saltboard
mkdir -p "$src"
words="$(printf 'long %.0s' $(seq 25))"
long="fun long(a: Int) = a // ${words% }"
kotlin Old.kt 'fun old( ) = 1'
git init -q
git config user.name test
git config user.email test@example.com
git config commit.gpgsign false
git add -A
git commit -qm "chore: base"
base=$(git rev-parse HEAD)

check "nothing changed: findings in other files are not reported" 0 "no findings in 0 files" "$base"
check "--all reports every file" 1 "Old.kt (formatted)" --all
check "an unknown base is an error" 2 "No common commit" no-such-branch

kotlin New.kt 'fun new(a: Int) = a'
check "a clean new file passes, uncommitted" 0 "no findings in 1 files" "$base"

kotlin New.kt 'fun new( a: Int) = a'
git add -A
git commit -qm "feat: new"
check "a file ktlint would format fails" 1 "+fun new(a: Int) = a" "$base"

kotlin New.kt 'import java.io.File

fun new(a: Int) = a'
check "an unused import fails" 1 "New.kt:6:1: The import" "$base"

kotlin New.kt 'import java.io.*

fun new(name: String) = File(name)'
check "a finding ktlint cannot fix fails" 1 "New.kt:6:1: Wildcard import" "$base"

kotlin New.kt "$long"
check "a line over 100 columns fails" 1 "Exceeded max line length (100)" "$base"

kotlin New.kt "// ${words% }
fun new(a: Int) = a"
check "a comment line over 100 columns fails" 1 "New.kt:6:1: Line detected, which is longer" "$base"

kotlin New.kt 'fun new(a: Int) = when {
    a > 1 -> throw Exception("a")
    else -> a
}'
check "a detekt finding fails" 1 "TooGenericExceptionThrown" "$base"

echo 'package io.github.saltboard' > "$src/New.kt"
check "a missing licence header fails" 1 "New.kt: the SPDX licence header is missing" "$base"

rm "$src/New.kt"
echo "# changed" >> android/config/detekt/detekt.yml
check "changed settings check every file" 1 "Old.kt (formatted)" "$base"
git checkout -q android/config/detekt/detekt.yml

# A name that ktlint would read as an option never reaches it: this one would load a file as code.
touch "android/--ruleset=evil.gradle.kts" android/evil.gradle.kts
check "a file name that reads as an option is refused" 2 "Not checked" "$base"
rm "android/--ruleset=evil.gradle.kts" android/evil.gradle.kts
mkdir "$src/a b"
kotlin "a b/New.kt" 'fun new(a: Int) = a'
check "a file name with a space is refused" 2 "Not checked" "$base"
rm -r "$src/a b"

# In a linked worktree git runs hooks with GIT_DIR set.
git worktree add -q "$work/linked" HEAD
cp tools/check-style.sh "$work/linked/tools/"
(
  cd "$work/linked"
  GIT_DIR=$(git rev-parse --absolute-git-dir)
  export GIT_DIR
  check "in a hook of a linked worktree only changed files are checked" 0 "no findings in 0 files" HEAD
  exit "$failures"
) || failures=$?

kotlin New.kt 'fun new(a: Int) = a'
mkdir -p "$work/cache/saltboard-style"
echo broken > "$work/cache/saltboard-style/$(sed -n 's/^ktlint_version=/ktlint-/p' tools/check-style.sh)"
export XDG_CACHE_HOME="$work/cache"
check "a tool with another SHA-256 never runs" 2 "SHA-256 is" "$base"

if [ "$failures" -ne 0 ]; then
  echo "$failures failed"
  exit 1
fi
echo "All tests passed."
