#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Prints the version of the NEXT release, or with --build the version of a nightly, canary or dev build
# that sorts after the last release and before the next one (CONTRIBUTING.md, "Versioning";
# docs/adr/0010-beta-until-1-0.md, docs/glossary.md).
#
#   tools/next-version.sh [version-file]                    the next release: 0.1.0-beta.2, 1.1.0
#   tools/next-version.sh --build <suffix> [version-file]   a build: --build nightly.20261207 →
#                                                           0.1.0-beta.1.nightly.20261207, 1.1.0-nightly.20261207
#
# Run inside the git checkout (needs the v* tags). Release tags are vX.Y.Z and vX.Y.Z-beta.N; the latest
# is chosen by SemVer (v0.1.0-beta.2 < v0.1.0 < v0.10.0). The next release is, in this order:
# - `release-as` in release-please-config.json (next to the version file), unless that tag exists already
#   (the maintainer starts a beta line or cuts 1.0.0 with it);
# - no release tag yet: the version in version.txt;
# - after a beta vX.Y.Z-beta.N: X.Y.Z-beta.<N+1> (release-please's prerelease versioning: every
#   commit type only bumps the beta number);
# - after a stable vX.Y.Z: bumped by the Conventional Commits since it: a breaking change (`type!:` or a
#   `BREAKING CHANGE:` footer) → next major, but next minor while the major is 0; any `feat` → next minor;
#   anything else → next patch.
# A build after a next release X.Y.Z is X.Y.Z-<suffix>; before a next beta X.Y.Z-beta.N it extends the
# beta before it, X.Y.Z-beta.<N-1>.<suffix> (beta.0 before the first beta), because a SemVer pre-release
# of a pre-release can only sort above its base: 0.1.0-beta.1 < 0.1.0-beta.1.nightly.20261207 < 0.1.0-beta.2.
# Suffixes: nightly.<YYYYMMDD>[.N], canary.<run>, dev.pr<PR>.<k>. Test: tools/test-next-version.sh.
set -eu

suffix=
if [ "${1:-}" = "--build" ]; then
  [ $# -ge 2 ] || { echo "usage: $0 [--build <suffix>] [version-file]" >&2; exit 2; }
  suffix=$2
  shift 2
  if ! printf '%s\n' "$suffix" | grep -qE '^[0-9A-Za-z-]+(\.[0-9A-Za-z-]+)*$'; then
    echo "next-version: bad build suffix '$suffix'" >&2
    exit 2
  fi
fi

version_file=${1:-"$(dirname "$0")/../version.txt"}
config="$(dirname "$version_file")/release-please-config.json"

# The latest release tag by SemVer: "major minor patch stable(0/1) beta tag", sorted numerically.
tag=$(git tag --list 'v[0-9]*' \
  | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+(-beta\.[0-9]+)?$' \
  | awk '{
      v = substr($0, 2); n = split(v, p, /[.-]/)
      if (n == 3) print p[1], p[2], p[3], 1, 0, $0; else print p[1], p[2], p[3], 0, p[5], $0
    }' \
  | sort -k1,1n -k2,2n -k3,3n -k4,4n -k5,5n | tail -n 1 | awk '{print $6}' || true)

release_as=
if [ -f "$config" ]; then
  release_as=$(sed -n 's/.*"release-as"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' "$config" | head -n 1)
fi

if [ -n "$release_as" ] && ! git rev-parse -q --verify "refs/tags/v${release_as}" > /dev/null; then
  next=$release_as
elif [ -z "$tag" ]; then
  next=$(tr -d ' \n\r' < "$version_file")
else
  version=${tag#v}
  case $version in
    *-beta.*)
      next="${version%-beta.*}-beta.$((${version##*-beta.} + 1))"
      ;;
    *)
      major=${version%%.*}
      rest=${version#*.}
      minor=${rest%%.*}
      patch=${rest#*.}

      # Subjects and bodies of every commit after the tag.
      log=$(git log --format='%s%n%b' "$tag..HEAD")

      type_re='(feat|fix|docs|style|refactor|perf|test|build|ci|chore|revert)'
      if printf '%s\n' "$log" | grep -qE "^${type_re}(\([^)]*\))?!: |^BREAKING[ -]CHANGE: "; then
        bump=major
      elif printf '%s\n' "$log" | grep -qE '^feat(\([^)]*\))?: '; then
        bump=minor
      else
        bump=patch
      fi
      if [ "$bump" = major ] && [ "$major" -eq 0 ]; then
        bump=minor
      fi
      case $bump in
        major) next="$((major + 1)).0.0" ;;
        minor) next="${major}.$((minor + 1)).0" ;;
        patch) next="${major}.${minor}.$((patch + 1))" ;;
      esac
      ;;
  esac
fi

if ! printf '%s\n' "$next" | grep -qE '^[0-9]+\.[0-9]+\.[0-9]+(-beta\.[1-9][0-9]*)?$'; then
  echo "next-version: '$next' is neither X.Y.Z nor X.Y.Z-beta.N (N >= 1)" >&2
  exit 1
fi

if [ -z "$suffix" ]; then
  echo "$next"
else
  case $next in
    *-beta.*) echo "${next%-beta.*}-beta.$((${next##*-beta.} - 1)).${suffix}" ;;
    *) echo "${next}-${suffix}" ;;
  esac
fi
