#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Privacy allowlist check (CI, every PR; the lists and how to request an entry: privacy/README.md). Fails when
#  1. the app source mentions a host that is in neither privacy/hosts.txt (hosts the app connects
#     to, described in PRIVACY.md) nor links.txt (browser links, licence URLs). The own profile picture is loaded from
#     the address Garmin gives, so the source names no host for it and none is allowed here (ADR 0022;
#     OpenHostRulesTest keeps every other part of the app away from it);
#  2. a build file or the resolved release runtime classpath contains a denylisted tracking/ads/crash SDK;
#  3. (with a module list) a runtime dependency group is not in dependencies.txt;
#  4. (with merged manifests) a merged manifest does not request exactly the permissions of permissions.txt, or does
#     not have exactly the components, providers, queries and declared permissions of components.txt.
# Usage: tools/check-allowlist.sh [modules.txt [AndroidManifest.xml ...]]   (modules.txt: "group:artifact:version"
# per line, as written by the CI step "Runtime dependencies and allowlist"; the manifests: the merged ones of the
# CI step "Merged manifests (allowlist)", never the app's source manifest).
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

# 4. Merged manifests (optional, from CI): permissions.txt and components.txt describe them exactly. <uses-feature> is
# not compared: a feature gives the app no access to anything, and the permission that comes with it is caught here.
[ "$#" -gt 0 ] && shift
if [ "$#" -gt 0 ]; then
  python3 -I - "$@" <<'PY' || fail=1
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"
COMPONENTS = ("activity", "activity-alias", "service", "receiver", "provider")
GUARDS = ("permission", "readPermission", "writePermission")


def attribute(element, key):
    """The android: attribute, or None. White space never belongs in one and would blur the entry it is part of."""
    value = element.get(ANDROID + key)
    if value is not None and (not value or value.split() != [value]):
        raise ValueError(f"<{element.tag}> has the {key} {value!r}")
    return value


def name(element):
    value = attribute(element, "name")
    if value is None:
        raise ValueError(f"<{element.tag}> without a name")
    return value


def is_exported(component):
    """Only a clear "false" counts as not exported; without the attribute, an intent filter exports a component."""
    value = attribute(component, "exported")
    return component.find("intent-filter") is not None if value is None else value != "false"


def query(element):
    """One child of <queries>: a package, a provider authority or an intent with all its parts."""
    parts = [element.tag]
    for part in [element, *element]:
        parts += [
            (f"{part.tag}." if part is not element else "") + f"{key.removeprefix(ANDROID)}={value}"
            for key, value in sorted(part.items())
            if key.startswith(ANDROID) and attribute(part, key.removeprefix(ANDROID))
        ]
    if len(parts) == 1:
        raise ValueError(f"<queries> has an empty <{element.tag}>")
    return "query " + " ".join(parts)


def read_manifest(path):
    """Whether the build is debuggable, its permissions and its components, as written in the lists."""
    root = ET.parse(path).getroot()
    app_id = root.get("package")
    applications = root.findall("application")
    if not app_id or len(applications) != 1:
        raise ValueError("no package or not exactly one <application>")
    application = applications[0]

    def own(value):
        return "${applicationId}" + value[len(app_id):] if value.startswith(app_id + ".") else value

    # uses-permission and its variant uses-permission-sdk-23.
    permissions = {own(name(e)) for e in root if e.tag.startswith("uses-permission")}
    if not permissions:
        raise ValueError("no permission")

    components = set()
    for e in application:
        if e.tag not in COMPONENTS:
            continue
        entry = f"{e.tag} {name(e)}"
        if is_exported(e):
            guards = {key: attribute(e, key) for key in GUARDS}
            # A component without a permission of its own has the one of <application>; an alias does not.
            if e.tag != "activity-alias":
                guards["permission"] = guards["permission"] or attribute(application, "permission")
            entry = f"exported {entry}" + "".join(f" {key}={own(value)}" for key, value in guards.items() if value)
        elif e.tag != "provider":
            continue
        components.add(entry)
        if e.tag == "provider":
            # App Startup runs a class whose value resolves to "androidx.startup", which a string resource can also do,
            # so every meta-data with a value counts (a FileProvider's has a resource instead).
            components.update(f"initializer {name(m)}" for m in e.iter("meta-data") if m.get(ANDROID + "value") is not None)
    components.update(query(e) for queries in root.findall("queries") for e in queries)
    for e in root:
        if e.tag in ("permission", "permission-tree", "permission-group"):
            level = attribute(e, "protectionLevel")
            components.add(f"{e.tag} {own(name(e))}" + (f" protectionLevel={level}" if level else ""))
    return attribute(application, "debuggable") == "true", permissions, components


def read_list(file, debuggable):
    """The entries of a list for one build: those that start with "debug " are only in debuggable builds."""
    with open(f"privacy/{file}", encoding="utf-8") as lines:
        entries = {line.strip() for line in lines if line.strip() and not line.startswith("#")}
    debug = {entry for entry in entries if entry.startswith("debug ")}
    return entries - debug | ({entry.removeprefix("debug ") for entry in debug} if debuggable else set())


LISTS = (
    ("permissions.txt", "Permission", "Delete the entry there and in PRIVACY.md."),
    ("components.txt", "Manifest entry", "Delete or correct the entry there."),
)
ok = True
for path in sys.argv[1:]:
    # An unreadable manifest, or one without an app id or any permission, is an error, never an empty list.
    try:
        debuggable, *found = read_manifest(path)
    except (OSError, ET.ParseError, ValueError) as error:
        print(f"::error::Cannot read the merged manifest {path}: {error}")
        ok = False
        continue
    for (file, what, stale), entries in zip(LISTS, found):
        listed = read_list(file, debuggable)
        print(f"{what} list of {path}{' (debuggable)' if debuggable else ''}:")
        for entry in sorted(entries):
            print(f"  {entry}")
        for entry in sorted(entries - listed):
            print(
                f"::error::{what} not in privacy/{file}: {entry} ({path}). Remove it in the app's manifest with "
                'tools:node="remove", or list it after a privacy review (privacy/README.md).'
            )
        for entry in sorted(listed - entries):
            print(f"::error::privacy/{file} lists an entry the merged manifest does not have: {entry} ({path}). {stale}")
        ok = ok and entries == listed
sys.exit(not ok)
PY
fi

[ "$fail" = 0 ] && echo "check-allowlist: OK"
exit "$fail"
