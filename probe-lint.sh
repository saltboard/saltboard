lint() {
  rm -rf app/build build
  gradle --console=plain lintRelease > out.txt 2>&1; got=$?
  echo "RESULT $1: exit $got | $(grep -E 'Task :app:lint(Analyze|Report)Release' out.txt | tr '\n' ' ') | $(grep -E 'Lint found' out.txt | tr '\n' ' ')"
}
lint "first"
lint "same again"
cp app/lint-baseline.xml /tmp/b.xml
python3 - <<'P'
import re
p = "app/lint-baseline.xml"; s = open(p).read()
n = re.sub(r"\s*<issue\b.*?</issue>", "", s, flags=re.S)
print("baseline issues removed:", s.count("<issue\n") or s.count("<issue ")); open(p, "w").write(n)
P
lint "empty baseline"
cp /tmp/b.xml app/lint-baseline.xml
id=$(grep -oE 'id="[A-Za-z]+"' /tmp/b.xml | cut -d'"' -f2 | sort | uniq -c | sort -rn | awk 'NR==1{print $2}'); echo "issue: $id"
x="<lint><issue id=\"$id\" severity=\"ignore\"/></lint>"
echo "$x" > app/lint.xml; lint "app/lint.xml ignores $id"; rm app/lint.xml
echo "$x" > lint.xml; lint "android/lint.xml ignores $id"; rm lint.xml
sed -i 's/"OldTargetApi",/"OldTargetApi", "'"$id"'",/' app/build.gradle.kts; lint "build script disables $id"
