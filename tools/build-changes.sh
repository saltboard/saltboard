#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Prints the "Changes since the previous build" section of the nightly and canary release notes, in Markdown:
# the Conventional Commit subjects between the previous build of the channel and this one, grouped like the
# changelog (docs/glossary.md, "Release notes").
#
#   tools/build-changes.sh [--repo OWNER/NAME] [--since LABEL] [--config FILE] <previous> <head>
#
# <previous> is the commit (or tag) of the previous build of the same channel; empty when there is none or
# when it is not an ancestor of <head> (then the section lists the last 20 commits). --since names the
# previous build in the heading. --repo (default: $GITHUB_REPOSITORY) turns "(#12)" and commit hashes into
# links. Sections come from "changelog-sections" in release-please-config.json (--config; default: the
# repository root's), so the notes match the changelog: breaking changes (`type!:` or a `BREAKING CHANGE:`
# footer) first, then every visible section (Features, Bug fixes, …) with one line per commit, then one
# "Other changes" line for the hidden sections, other types and subjects that are not Conventional
# Commits. Merge commits are left out. Run inside the git checkout. Test: tools/test-build-changes.sh.
set -eu

usage() {
  echo "usage: $0 [--repo OWNER/NAME] [--since LABEL] [--config FILE] <previous> <head>" >&2
  exit 2
}

repo=${GITHUB_REPOSITORY:-}
since=
config="$(dirname "$0")/../release-please-config.json"
while [ $# -gt 0 ]; do
  case $1 in
    --repo) [ $# -ge 2 ] || usage; repo=$2; shift 2 ;;
    --since) [ $# -ge 2 ] || usage; since=$2; shift 2 ;;
    --config) [ $# -ge 2 ] || usage; config=$2; shift 2 ;;
    --) shift; break ;;
    -*) usage ;;
    *) break ;;
  esac
done
[ $# -eq 2 ] || usage
previous=$1
head=$(git rev-parse -q --verify "$2^{commit}") || { echo "build-changes: unknown commit '$2'" >&2; exit 2; }

# At most this many commits when there is no usable previous build.
fallback=20

base=
if [ -n "$previous" ]; then
  base=$(git rev-parse -q --verify "$previous^{commit}" || true)
  if [ -n "$base" ] && ! git merge-base --is-ancestor "$base" "$head"; then
    base=
  fi
fi

if [ -n "$base" ]; then
  echo "### Changes since ${since:-$(git rev-parse --short "$base")}"
  range="$base..$head"
  limit=
else
  echo "### Latest changes"
  echo
  echo "No previous build of this channel to compare with: the last $fallback commits."
  range=$head
  limit="--max-count=$fallback"
fi
echo

if [ -n "$base" ] && [ "$base" = "$head" ]; then
  echo "No changes."
  exit 0
fi

# "type<TAB>section<TAB>hidden" for every changelog section, in the changelog's order.
sections=$(jq -r '.packages["."]["changelog-sections"][] | [.type, .section, (.hidden // false)] | @tsv' "$config")
# Commits with a BREAKING CHANGE footer.
breaking=$(git log --no-merges $limit -E --grep='^BREAKING[ -]CHANGE:' --format=%H "$range")
tab=$(printf '\t')

{
  printf '%s\n' "$sections" | sed "s/^/S$tab/"
  printf '%s\n' "$breaking" | sed '/^$/d' | sed "s/^/B$tab/"
  git log --no-merges $limit --format="C$tab%H$tab%s" "$range"
} | awk -F '\t' -v repo="$repo" '
  function link(sha, pr) {
    if (pr != "") return repo == "" ? "#" pr : "[#" pr "](https://github.com/" repo "/pull/" pr ")"
    return repo == "" ? substr(sha, 1, 7) : "[" substr(sha, 1, 7) "](https://github.com/" repo "/commit/" sha ")"
  }
  $1 == "S" { order[++n] = $2; name[$2] = $3; hidden[$2] = ($4 == "true"); next }
  $1 == "B" { footer[$2] = 1; next }
  $1 == "C" {
    sha = $2
    subject = $0
    sub(/^C\t[^\t]*\t/, "", subject)
    type = ""; scope = ""; bang = 0; desc = subject
    if (match(subject, /^[A-Za-z]+(\([^)]*\))?!?: /)) {
      head = substr(subject, 1, RLENGTH - 2)
      desc = substr(subject, RLENGTH + 1)
      if (head ~ /!$/) { bang = 1; head = substr(head, 1, length(head) - 1) }
      type = head
      if ((i = index(head, "(")) > 0) {
        type = substr(head, 1, i - 1)
        scope = substr(head, i + 1, length(head) - i - 1)
      }
      type = tolower(type)
    }
    pr = ""
    if (match(desc, / \(#[0-9]+\)$/)) {
      pr = substr(desc, RSTART + 3, RLENGTH - 4)
      desc = substr(desc, 1, RSTART - 1)
    }
    ref = link(sha, pr)
    line = "- " (scope != "" ? "**" scope ":** " : "") desc " (" ref ")"
    if (bang || (sha in footer)) {
      breaks = breaks line "\n"
    } else if (type in name && !hidden[type]) {
      entries[type] = entries[type] line "\n"
    } else {
      key = (type in name) ? type : "\001other"
      if (key in refs) refs[key] = refs[key] ", " ref
      else { refs[key] = ref; m++ }
    }
  }
  END {
    if (breaks != "") { printf "#### Breaking changes\n\n%s", breaks; blank = 1 }
    for (i = 1; i <= n; i++) {
      t = order[i]
      if (t in entries) { printf "%s#### %s\n\n%s", (blank ? "\n" : ""), name[t], entries[t]; blank = 1 }
    }
    if (m == 0) exit
    other = ""
    for (i = 1; i <= n; i++) {
      t = order[i]
      if (t in refs) other = other (other == "" ? "" : "; ") name[t] ": " refs[t]
    }
    if ("\001other" in refs) other = other (other == "" ? "" : "; ") "Other: " refs["\001other"]
    printf "%sOther changes: %s.\n", (blank ? "\n" : ""), other
  }
'
