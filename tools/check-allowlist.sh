#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Privacy allowlist check (CI, every PR; the lists and how to request an entry: privacy/README.md). Fails when
#  1. the app source mentions a host that is in neither privacy/hosts.txt (hosts the app connects
#     to, described in PRIVACY.md) nor links.txt (browser links, licence URLs);
#  2. a build file or the resolved release runtime classpath contains a denylisted tracking/ads/crash SDK;
#  3. (with a module list) a runtime dependency group is not in dependencies.txt;
#  4. (with merged manifests) the permissions a merged manifest requests are not exactly those of permissions.txt.
# Usage: tools/check-allowlist.sh [modules.txt [AndroidManifest.xml ...]]   (modules.txt: "group:artifact:version"
# per line, as written by the CI step "Runtime dependencies and allowlist"; the manifests: the merged ones of the
# CI step "Merged manifest permissions (allowlist)", never the app's source manifest).
set -eu
cd "$(dirname "$0")/.."
list() { grep -vE '^\s*(#|$)' "privacy/$1"; }
fail=0
src="android/app/src/main android/app/src/generated"

# 1. Hosts.
# shellcheck disable=SC2086 # $src is a list of folders
found=$( { grep -rshoIE 'https?://[A-Za-z0-9.-]+' $src | sed -E 's#https?://##'
           grep -rshoIE '"[a-z0-9-]+(\.[a-z0-9-]+)*\.(com|org|net|io|app|dev|eu|de|co|me|cloud)"' --include='*.kt' $src \
             | tr -d '"'; } | tr 'A-Z' 'a-z' | sort -u)
allowed=$( { list hosts.txt; list links.txt; } | sort -u)
new_hosts=$(printf '%s\n' "$found" | while read -r h; do
  [ -z "$h" ] && continue
  printf '%s\n' "$allowed" | grep -qxF "$h" || echo "$h"
done)
if [ -n "$new_hosts" ]; then
  echo "::error::Hosts not in privacy/hosts.txt or links.txt (privacy review needed):"
  echo "$new_hosts"
  fail=1
fi

# 2. Denylisted SDKs in build files.
for g in $(list denylist.txt); do
  hits=$(grep -rnF "$g" android/gradle/libs.versions.toml android/*.gradle.kts android/app/*.gradle.kts android/build-logic 2>/dev/null || true)
  if [ -n "$hits" ]; then
    echo "::error::Tracking/ads/crash SDK '$g' in the build files:"
    echo "$hits"
    fail=1
  fi
done

# 3. Runtime classpath (optional module list from CI).
if [ "${1:-}" != "" ]; then
  groups=$(cut -d: -f1 "$1" | sort -u)
  for grp in $groups; do
    for g in $(list denylist.txt); do
      case "$grp" in "$g"|"$g".*) echo "::error::Denylisted SDK on the runtime classpath: $grp"; fail=1 ;; esac
    done
    ok=0
    for a in $(list dependencies.txt); do
      case "$a" in
        *'.*') base=${a%.*}; case "$grp" in "$base"|"$base".*) ok=1 ;; esac ;;
        *) [ "$grp" = "$a" ] && ok=1 ;;
      esac
    done
    if [ "$ok" = 0 ]; then
      echo "::error::Runtime dependency group not in privacy/dependencies.txt: $grp"
      grep "^$grp:" "$1" || true
      fail=1
    fi
  done
fi

# 4. Permissions of the merged manifests (optional, from CI). <uses-feature> is not compared: a feature gives the
# app no access to anything, and the permission that comes with it is caught here.
[ "$#" -gt 0 ] && shift
for manifest in "$@"; do
  # An unreadable manifest, or one without an app id or any permission, is an error, never an empty list.
  if ! requested=$(python3 -I - "$manifest" <<'PY'
import sys
import xml.etree.ElementTree as ET

root = ET.parse(sys.argv[1]).getroot()
app_id = root.get("package")
name = "{http://schemas.android.com/apk/res/android}name"
# uses-permission and its variant uses-permission-sdk-23.
found = {e.get(name) for e in root if e.tag.startswith("uses-permission")}
if not app_id or not found or None in found:
    sys.exit("no package, no permission or a permission without a name")
for permission in sorted(found):
    prefix = app_id + "."
    print("${applicationId}." + permission[len(prefix):] if permission.startswith(prefix) else permission)
PY
  ); then
    echo "::error::Cannot read the permissions of the merged manifest $manifest"
    fail=1
    continue
  fi
  echo "Permissions in $manifest:"
  printf '%s\n' "$requested" | sed 's/^/  /'
  for p in $requested; do
    list permissions.txt | grep -qxF "$p" && continue
    echo "::error::Permission not in privacy/permissions.txt: $p ($manifest). Remove it in the app's manifest with tools:node=\"remove\", or list it after a privacy review (privacy/README.md)."
    fail=1
  done
  for p in $(list permissions.txt); do
    printf '%s\n' "$requested" | grep -qxF "$p" && continue
    echo "::error::privacy/permissions.txt lists a permission the merged manifest does not request: $p ($manifest). Delete the entry there and in PRIVACY.md."
    fail=1
  done
done

[ "$fail" = 0 ] && echo "check-allowlist: OK"
exit "$fail"
