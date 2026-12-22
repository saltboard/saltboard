#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Tests for the SDK denylist and permission parts of tools/check-allowlist.sh, each in a throwaway copy of the
# repository's privacy/ lists with synthetic build files, module lists and merged manifests. Run: tools/test-check-allowlist.sh
set -eu

root="$(cd "$(dirname "$0")/.." && pwd)"
failures=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# new_tree <name> <libs.versions.toml line>: a minimal repository with the real script and privacy lists.
new_tree() {
  dir="$work/$1"
  mkdir -p "$dir/tools" "$dir/android/gradle" "$dir/android/app/src/main"
  cp "$root/tools/check-allowlist.sh" "$dir/tools/"
  cp -R "$root/privacy" "$dir/"
  printf '[libraries]\n%s\n' "$2" > "$dir/android/gradle/libs.versions.toml"
}

# expect <ok|denied> <name> [modules.txt lines...]: "ok" when the script passes for the tree "$name", "denied"
# when it reports a denylisted SDK (a failure for any other reason, such as the dependency allowlist, is neither).
expect() {
  want=$1
  name=$2
  shift 2
  mods="$work/$name.modules.txt"
  : > "$mods"
  for m in "$@"; do echo "$m" >> "$mods"; done
  if sh "$work/$name/tools/check-allowlist.sh" "$mods" > "$work/$name.log" 2>&1; then
    got=ok
  elif grep -qE "Tracking/ads/crash SDK|Denylisted SDK" "$work/$name.log"; then
    got=denied
  else
    got=other-failure
  fi
  if [ "$got" = "$want" ]; then
    echo "ok   $name: $got"
  else
    echo "FAIL $name: expected $want, got $got"
    cat "$work/$name.log"
    failures=$((failures + 1))
  fi
}

new_tree clean 'maplibre-android = { module = "org.maplibre.gl:android-sdk", version.ref = "maplibre" }'
expect ok clean "org.maplibre.gl:android-sdk:13.8.0"

new_tree mapbox-telemetry-build 'telemetry = { module = "com.mapbox.mapboxsdk:mapbox-android-telemetry", version = "1.0.0" }'
expect denied mapbox-telemetry-build

new_tree mapbox-common-build 'common = { module = "com.mapbox.common:common", version = "1.0.0" }'
expect denied mapbox-common-build

new_tree mapbox-telemetry-runtime ''
expect denied mapbox-telemetry-runtime "com.mapbox.mapboxsdk:mapbox-android-telemetry:1.0.0"

new_tree mapbox-common-runtime ''
expect denied mapbox-common-runtime "com.mapbox.common:common:1.0.0"

new_tree pangle-build 'pangle = { module = "com.pangle.global:ads-sdk", version = "1.0.0" }'
expect denied pangle-build

new_tree heap-runtime ''
expect denied heap-runtime "io.heap.core:heap-android-core:1.0.0"

new_tree embrace-runtime ''
expect denied embrace-runtime "io.embrace:embrace-android-sdk:1.0.0"

# Permissions of the merged manifest, against a list of its own so that the cases do not follow privacy/permissions.txt.
new_tree permissions ''
cat > "$work/permissions/privacy/permissions.txt" <<'TXT'
# A reason.
android.permission.INTERNET
${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
TXT
: > "$work/no-modules.txt"

# manifest <name> <app id> <element...>: a merged manifest; the elements go inside <manifest>.
manifest() {
  file="$work/$1.xml"
  { printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="%s">\n' "$2"
    shift 2
    printf '%s\n' "$@" '<application />' '</manifest>'; } > "$file"
}

# expect_manifests <regex of the error, or ok> <name>...: the script's result for the merged manifests <name>...
expect_manifests() {
  want=$1
  shift
  label=$*
  for name in "$@"; do
    set -- "$@" "$work/$name.xml"
    shift
  done
  if sh "$work/permissions/tools/check-allowlist.sh" "$work/no-modules.txt" "$@" > "$work/manifest.log" 2>&1; then
    got=ok
  else
    got=$(grep '^::error::' "$work/manifest.log" || echo "failure without an error line")
  fi
  # One error line at most, so that a case never passes because of another error.
  if [ "$(printf '%s\n' "$got" | wc -l)" = 1 ] && printf '%s' "$got" | grep -qE "^(::error::)?$want"; then
    echo "ok   manifest $label: $got"
  else
    echo "FAIL manifest $label: expected $want, got $got"
    cat "$work/manifest.log"
    failures=$((failures + 1))
  fi
}

internet='<uses-permission android:name="android.permission.INTERNET" />'
receiver() { echo "<uses-permission android:name=\"$1.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION\" />"; }

manifest release app.example "$internet" "$(receiver app.example)" \
  '<uses-feature android:name="android.hardware.wifi" android:required="false" />'
manifest dev app.example.dev "$internet" "$(receiver app.example.dev)"
expect_manifests ok release dev

manifest library app.example "$internet" "$(receiver app.example)" \
  '<uses-permission' '    android:name="android.permission.ACCESS_FINE_LOCATION" />'
expect_manifests 'Permission not in .*ACCESS_FINE_LOCATION' release library

manifest sdk23 app.example "$internet" "$(receiver app.example)" \
  '<uses-permission-sdk-23 android:name="android.permission.CAMERA" />'
expect_manifests 'Permission not in .*CAMERA' sdk23

manifest stale app.example "$(receiver app.example)"
expect_manifests 'privacy/permissions.txt lists .*INTERNET' stale

manifest empty app.example
expect_manifests 'Cannot read' empty
expect_manifests 'Cannot read' missing

if [ "$failures" -ne 0 ]; then
  echo "$failures test(s) failed" >&2
  exit 1
fi
echo "all check-allowlist tests passed"
