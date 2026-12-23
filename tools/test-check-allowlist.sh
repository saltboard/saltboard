#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Tests for the SDK denylist and merged manifest parts of tools/check-allowlist.sh, each in a throwaway copy of the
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

# Merged manifests, against lists of their own so that the cases do not follow privacy/.
new_tree manifests ''
cat > "$work/manifests/privacy/permissions.txt" <<'TXT'
# A reason.
android.permission.INTERNET
${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
TXT
: > "$work/manifests/privacy/components.txt"
: > "$work/no-modules.txt"

# manifest <name> <app id> <element...>: a merged manifest; the elements go inside <manifest>, next to $application.
application='<application />'
manifest() {
  file="$work/$1.xml"
  { printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="%s">\n' "$2"
    shift 2
    printf '%s\n' "$@" "$application" '</manifest>'; } > "$file"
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
  if sh "$work/manifests/tools/check-allowlist.sh" "$work/no-modules.txt" "$@" > "$work/manifest.log" 2>&1; then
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

# Components, providers, queries and declared permissions: "listed" and "debuggable" have exactly the listed ones.
cat > "$work/manifests/privacy/components.txt" <<'TXT'
# A reason.
exported activity app.example.Main
exported service lib.Job permission=android.permission.BIND_JOB_SERVICE
provider lib.Startup
initializer lib.Initializer
exported provider lib.Documents readPermission=${applicationId}.READ
query package name=other.app
query intent action.name=VIEW data.scheme=https
permission ${applicationId}.READ protectionLevel=signature
debug exported activity lib.Preview
TXT

main='<activity android:name="app.example.Main" android:exported="true" />
  <activity android:name="lib.Internal" android:exported="false"><intent-filter /></activity>
  <receiver android:name="lib.Internal$Receiver" />'
job='<service android:name="lib.Job" android:exported="true" android:permission="android.permission.BIND_JOB_SERVICE" />'
startup='<provider android:name="lib.Startup" android:exported="false">
    <meta-data android:name="lib.Initializer" android:value="androidx.startup" />
    <meta-data android:name="lib.paths" android:resource="@0x7f0b0000" /></provider>'
documents='<provider android:name="lib.Documents" android:exported="true" android:readPermission="app.example.READ" />'
queries='<queries><package android:name="other.app" />
  <intent><action android:name="VIEW" /><data android:scheme="https" /></intent></queries>'
declared='<permission android:name="app.example.READ" android:protectionLevel="signature" />'

# components <name> <debuggable> <component...> [-- <element of <manifest>...>]: a merged manifest with these components
# and, without "--", the listed queries and declared permission.
components() {
  name=$1
  application="<application android:debuggable=\"$2\">"
  shift 2
  while [ "$#" -gt 0 ] && [ "$1" != -- ]; do
    application="$application
  $1"
    shift
  done
  application="$application
</application>"
  if [ "$#" -gt 0 ]; then shift; else set -- "$queries" "$declared"; fi
  manifest "$name" app.example "$internet" "$(receiver app.example)" "$@"
}

preview='<activity android:name="lib.Preview" android:exported="true" />'
components listed false "$main" "$job" "$startup" "$documents"
components debuggable true "$main" "$job" "$startup" "$documents" "$preview"
expect_manifests ok listed debuggable

# What a library can add.
components debug-only false "$main" "$job" "$startup" "$documents" "$preview"
expect_manifests 'Manifest entry not in .*: exported activity lib.Preview ' listed debug-only
components alias false "$main" "$job" "$startup" "$documents" '<activity-alias android:name="lib.Alias" android:exported="true" />'
expect_manifests 'Manifest entry not in .*: exported activity-alias lib.Alias ' alias
components implicit false "$main" "$job" "$startup" "$documents" '<receiver android:name="lib.Boot"><intent-filter /></receiver>'
expect_manifests 'Manifest entry not in .*: exported receiver lib.Boot ' implicit
components resource false "$main" "$job" "$startup" "$documents" '<service android:name="lib.S" android:exported="@bool/on" />'
expect_manifests 'Manifest entry not in .*: exported service lib.S ' resource
components provider false "$main" "$job" "$startup" "$documents" '<provider android:name="lib.Init" android:exported="false" />'
expect_manifests 'Manifest entry not in .*: provider lib.Init ' provider
components initializer false "$main" "$job" "$documents" "$(printf '%s' "$startup" |
  sed 's#</provider>#<meta-data android:name="lib.Second" android:value="androidx.startup" />&#')"
expect_manifests 'Manifest entry not in .*: initializer lib.Second ' initializer
components initializer-resource false "$main" "$job" "$documents" "$(printf '%s' "$startup" |
  sed 's#</provider>#<meta-data android:name="lib.Second" android:value="@string/startup" />&#')"
expect_manifests 'Manifest entry not in .*: initializer lib.Second ' initializer-resource
components query false "$main" "$job" "$startup" "$documents" -- "$queries" "$declared" \
  '<queries><provider android:authorities="other.files" /></queries>'
expect_manifests 'Manifest entry not in .*: query provider authorities=other.files ' query
components group false "$main" "$job" "$startup" "$documents" -- "$queries" "$declared" '<permission-group android:name="lib.G" />'
expect_manifests 'Manifest entry not in .*: permission-group lib.G ' group

# A weaker guard or protection level makes another entry.
components unguarded false "$main" "$job" "$startup" "$documents" '<service android:name="lib.Job" android:exported="true" />'
expect_manifests 'Manifest entry not in .*: exported service lib.Job \(' unguarded
components level false "$main" "$job" "$startup" "$documents" -- "$queries" "$declared" \
  '<permission android:name="app.example.READ" android:protectionLevel="normal" />'
expect_manifests 'Manifest entry not in .*: permission \$\{applicationId\}.READ protectionLevel=normal ' level

# A listed entry that is gone.
components gone false "$main" "$job" "$startup" "$documents" -- "$declared" '<queries><package android:name="other.app" /></queries>'
expect_manifests 'privacy/components.txt lists .*: query intent action.name=VIEW data.scheme=https ' gone
components debug-gone true "$main" "$job" "$startup" "$documents"
expect_manifests 'privacy/components.txt lists .*: exported activity lib.Preview ' debug-gone

# Unexpected manifests.
components unnamed false '<service android:exported="true" />'
expect_manifests 'Cannot read .*<service> without a name' unnamed
components blank false '<service android:name="lib.Job permission=x" android:exported="true" />'
expect_manifests 'Cannot read .*<service> has the name' blank
application=
manifest no-application app.example "$internet"
expect_manifests 'Cannot read .*<application>' no-application
application='<application>'
manifest broken app.example "$internet"
expect_manifests 'Cannot read .*mismatched tag' broken

if [ "$failures" -ne 0 ]; then
  echo "$failures test(s) failed" >&2
  exit 1
fi
echo "all check-allowlist tests passed"
