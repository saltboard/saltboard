#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Year check of the project's own SPDX copyright lines (CONTRIBUTING.md "Licence headers"): the year is the
# year the file was created and never changes, as a single year, never a range. Fails when
#  1. an own copyright line (a header, or an annotation in REUSE.toml) has anything but a single four-digit
#     year, or a year before 2026 (the year the project started) or after the current year (UTC);
#  2. (with a base) a file added since <base> has a year before <first year for new files>, which defaults
#     to the current year. CI passes the year the pull request was opened, so a pull request that crosses
#     1 January keeps the year its files were written in. A moved or copied file is not a new file (git's
#     rename and copy detection) and keeps the year of the file it comes from.
# The placeholders `$YEAR` (Spotless, also as `\$YEAR` in a Kotlin string) and `<year>` (docs) are skipped;
# any other year field, an empty one included, must be a year. Existing years are never rewritten: an old file
# keeps its year.
# Usage: tools/check-spdx-years.sh [<base commit> [<first year for new files>]]
# SPDX_YEAR_TODAY overrides the current year (tests).
set -eu
cd "$(dirname "$0")/.."

owner='Bartłomiej Krukowski and the Saltboard contributors'
project_start=2026
today=${SPDX_YEAR_TODAY:-$(date -u +%Y)}
base=${1:-}
new_from=${2:-$today}
fail=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# Own copyright lines, as "file:line:text": SPDX copyright tags, and in REUSE.toml also the quoted lines of
# an annotation that lists several copyright holders as an array.
git ls-files -z | xargs -0 grep -nIHF -- "$owner" 2>/dev/null \
  | grep -E 'SPDX-FileCopyrightText *[:=]|^REUSE\.toml:[0-9]+: *"' > "$work/hits" || true

# Files added since the base. Renames and copies are detected (a copy also from an unchanged file), so a
# moved or copied file is not new. A copy needs 75 % similarity (git compares bytes), so a new file that
# shares only its licence header with an existing one counts as new unless it is little more than the header.
: > "$work/new"
if [ -n "$base" ]; then
  git -c core.quotePath=false diff --name-only -M -C75% --find-copies-harder --diff-filter=A "$base" HEAD \
    > "$work/new"
fi

while IFS= read -r hit; do
  file=${hit%%:*}
  rest=${hit#*:}
  line=${rest%%:*}
  year=$(printf '%s\n' "${rest#*:}" \
    | sed -E 's/.*SPDX-FileCopyrightText *[:=] *"?//; s/^ *"//; s/ *Bartłomiej Krukowski and the Saltboard contributors.*//')
  # shellcheck disable=SC2016 # literal placeholders, not expansions
  case "$year" in
    '$YEAR' | '\$YEAR' | '<year>') continue ;;
  esac
  if ! printf '%s\n' "$year" | grep -qxE '[0-9]{4}'; then
    echo "::error file=$file,line=$line::'$year' is not a single year: use the year the file was created, no ranges (CONTRIBUTING.md \"Licence headers\")."
    fail=1
  elif [ "$year" -lt "$project_start" ] || [ "$year" -gt "$today" ]; then
    echo "::error file=$file,line=$line::Year $year is outside $project_start..$today (CONTRIBUTING.md \"Licence headers\")."
    fail=1
  elif [ "$year" -lt "$new_from" ] && grep -qxF -- "$file" "$work/new"; then
    echo "::error file=$file,line=$line::New file with year $year: a new file gets the current year, $today (CONTRIBUTING.md \"Licence headers\")."
    fail=1
  fi
done < "$work/hits"

if [ "$fail" -ne 0 ]; then
  exit 1
fi
echo "SPDX years: $(wc -l < "$work/hits" | tr -d ' ') own copyright lines checked"
