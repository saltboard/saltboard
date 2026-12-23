#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Kotlin style (ktlint, licence header) and detekt without Gradle, in seconds: the check before a push
# (CONTRIBUTING.md "Checks and how to run them locally"). It reports only findings in files changed since <base>,
# uncommitted and new files included, and exits with 1 when there are any, so it works as a git hook. CI's
# "Android lint" job (spotlessCheck and detekt) stays the judge; the versions, settings and baseline are the build's.
#
# Usage: tools/check-style.sh [<base> | --all]
#   <base>  compare with the merge base of this commit or branch (default: origin/main)
#   --all   check every file
# A change of the settings, the baseline or the tool versions checks every file too.
#
# Needs git, curl and Java 11 or newer. ktlint and detekt are downloaded once from their GitHub releases into
# ${XDG_CACHE_HOME:-~/.cache}/saltboard-style and run only when their SHA-256 matches the one below.
set -eu
cd "$(dirname "$0")/.."
# Git sets these for a hook of a linked worktree; the paths below are relative to this folder instead.
unset GIT_DIR GIT_WORK_TREE GIT_INDEX_FILE

# The versions of android/gradle/libs.versions.toml (tools/test-check-style.sh compares them).
ktlint_version=1.8.0
ktlint_sha256=a3fd620207d5c40da6ca789b95e7f823c54e854b7fade7f613e91096a3706d75
detekt_version=1.23.8
detekt_sha256=2ce2ff952e150baf28a29cda70a363b0340b3e81a55f43e51ec5edffc3d066c1

# The first three lines of a file, joined by "|" (spdxHeader in android/build.gradle.kts).
owner='Bartłomiej Krukowski and the Saltboard contributors'
# REUSE-IgnoreStart
header="^// SPDX-FileCopyrightText: [0-9]{4} $owner\\|// SPDX-License-Identifier: Apache-2\\.0\\|\\|\$"
# REUSE-IgnoreEnd

cache=${XDG_CACHE_HOME:-$HOME/.cache}/saltboard-style
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
fail=0

sha256() {
  if command -v sha256sum > /dev/null; then sha256sum "$1"; else shasum -a 256 "$1"; fi | cut -d ' ' -f 1
}

# tool <file name> <sha256> <url>: downloads the tool when it is not in the cache and checks its SHA-256.
tool() {
  if [ ! -f "$cache/$1" ]; then
    echo "Downloading $3" >&2
    mkdir -p "$cache"
    curl -fsSL --retry 3 -o "$work/download" "$3"
    mv "$work/download" "$cache/$1"
  fi
  actual=$(sha256 "$cache/$1")
  if [ "$actual" != "$2" ]; then
    rm -f "$cache/$1"
    echo "$1: SHA-256 is $actual, expected $2; the file is deleted." >&2
    exit 2
  fi
}

# The files to check, relative to android/.
base=${1:-origin/main}
if [ "$base" != --all ]; then
  if ! from=$(git merge-base "$base" HEAD 2> /dev/null); then
    echo "No common commit with '$base': fetch it first, or name another base." >&2
    exit 2
  fi
  {
    git -c core.quotePath=false diff --name-only --relative=android --diff-filter=d "$from"
    git -C android -c core.quotePath=false ls-files --others --exclude-standard
  } | sort -u > "$work/changed"
  if grep -qxE '\.editorconfig|build\.gradle\.kts|config/detekt/.*|gradle/libs\.versions\.toml' "$work/changed"; then
    base=--all
  fi
fi
if [ "$base" = --all ]; then
  git -C android -c core.quotePath=false ls-files --cached --others --exclude-standard > "$work/listed"
  while IFS= read -r file; do
    if [ -f "android/$file" ]; then printf '%s\n' "$file"; fi
  done < "$work/listed" > "$work/changed"
fi

# The targets of the spotless block and the inputs of detekt in android/build.gradle.kts.
grep -E '^(app|build-logic)/src/.*\.kt$' "$work/changed" | grep -v '^app/src/generated/' > "$work/kotlin" || true
grep -E '^((app|build-logic)/)?[^/]*\.gradle\.kts$' "$work/changed" > "$work/scripts" || true
grep -E '^(app/src/(main|test)|build-logic/src/main)/kotlin/' "$work/kotlin" > "$work/detekt" || true
cat "$work/kotlin" "$work/scripts" > "$work/style"

# The names become arguments of ktlint and detekt: one that reads as an option ("--ruleset=x.gradle.kts" loads
# that file as code), a pattern or a list is refused.
if LC_ALL=C grep -E '^-|[^A-Za-z0-9_./+-]' "$work/style" > "$work/names"; then
  echo "Not checked, because of these file names (allowed: letters, digits and _ . / + -, no leading -):" >&2
  cat "$work/names" >&2
  exit 2
fi

if [ -s "$work/style" ]; then
  # Spotless compares each file with what `ktlint --format` makes of it, so the same is done on a copy.
  tool "ktlint-$ktlint_version" "$ktlint_sha256" \
    "https://github.com/pinterest/ktlint/releases/download/$ktlint_version/ktlint"
  chmod +x "$cache/ktlint-$ktlint_version"
  mkdir "$work/copy"
  cp android/.editorconfig "$work/copy/"
  while IFS= read -r file; do
    mkdir -p "$work/copy/$(dirname "$file")"
    cp "android/$file" "$work/copy/$file"
  done < "$work/style"
  code=0
  (cd "$work/copy" && xargs "$cache/ktlint-$ktlint_version" --format --relative --log-level=error) \
    < "$work/style" > "$work/ktlint" 2> "$work/ktlint-errors" || code=$?
  # What the formatter cannot fix itself, as "file:line:column: text (rule)".
  grep -E '^[^ ]+\.kts?:[0-9]+:[0-9]+: ' "$work/ktlint" | sort -u > "$work/unfixed" || true
  if [ "$code" -ne 0 ] && [ ! -s "$work/unfixed" ]; then
    echo "ktlint failed:" >&2
    cat "$work/ktlint" "$work/ktlint-errors" >&2
    exit 2
  fi
  # Long lines in Kotlin sources are accepted (suppressLintsFor in android/build.gradle.kts).
  grep -vE '^[^ ]+\.kt:.*\(standard:max-line-length\)$' "$work/unfixed" > "$work/reported" || true
  if [ -s "$work/reported" ]; then
    echo "ktlint (fix by hand):"
    sed 's|^|android/|' "$work/reported"
    fail=1
  fi
  while IFS= read -r file; do
    # Spotless drops the formatting of a file in which ktlint leaves any finding, an accepted long line included,
    # so CI does not compare that file.
    if ! cut -d : -f 1 "$work/unfixed" | grep -qxF -- "$file" \
      && ! diff -u --label "android/$file" --label "android/$file (formatted)" \
        "android/$file" "$work/copy/$file"; then
      fail=1
    fi
    if ! sed -n 1,3p "android/$file" | tr '\n' '|' | grep -qE "$header"; then
      echo "android/$file: the SPDX licence header is missing or differs (CONTRIBUTING.md \"Licence headers\")."
      fail=1
    fi
  done < "$work/style"
fi

if [ -s "$work/detekt" ]; then
  tool "detekt-$detekt_version.jar" "$detekt_sha256" \
    "https://github.com/detekt/detekt/releases/download/v$detekt_version/detekt-cli-$detekt_version-all.jar"
  # The arguments of the "detekt" task in android/build.gradle.kts, on the changed files.
  if ! java -jar "$cache/detekt-$detekt_version.jar" \
    --input "$(sed 's|^|android/|' "$work/detekt" | paste -s -d , -)" \
    --config android/config/detekt/detekt.yml --build-upon-default-config \
    --baseline android/config/detekt/baseline.xml > "$work/findings" 2>&1; then
    echo "detekt:"
    cat "$work/findings"
    fail=1
  fi
fi

if [ "$fail" -eq 0 ]; then
  echo "Style: no findings in $(sort -u "$work/style" | wc -l | tr -d ' ') files."
fi
exit "$fail"
