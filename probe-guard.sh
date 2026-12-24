# Configures only, with made-up signing values: nothing is built or signed.
try() {
  want=$1 name=$2; shift 2
  env "$@" gradle -q --console=plain :app:help > out.txt 2>&1; got=$?
  echo "RESULT $name: exit $got (want $want) $(grep -m1 'A build with the release key' out.txt)"
  [ $((got != 0)) = "$want" ] || { tail -40 out.txt; bad=1; }
}
s=(SIGNING_STORE_FILE=/nonexistent SIGNING_STORE_PASSWORD=x SIGNING_KEY_ALIAS=x SIGNING_KEY_PASSWORD=x)
good=(GIT_SHA="$GITHUB_SHA" VERSION_CODE=321 VERSION_NAME=0.1.0-beta.9)
try 0 "plain build"
try 0 "signed, all values" "${s[@]}" "${good[@]}"
try 1 "signed, nothing" "${s[@]}"
try 1 "signed, no commit" "${s[@]}" "${good[@]}" GIT_SHA=
try 1 "signed, git failed" "${s[@]}" "${good[@]}" VERSION_CODE=
try 1 "signed, shallow" "${s[@]}" "${good[@]}" VERSION_CODE=1
try 1 "signed, no name" "${s[@]}" "${good[@]}" VERSION_NAME=
exit "${bad:-0}"
