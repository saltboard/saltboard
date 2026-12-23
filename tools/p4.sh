#!/bin/bash
# A changed dependency version in Gradle's index (POM and jars intact), with dependency verification on.
set -eu
d=$1; gradle=${2:-gradle}; cd "$d"; rm -rf work; mkdir -p work/repo work/p/gradle; cd work
python3 - <<'P'
import zipfile,pathlib
def mod(n,v,dep=""):
    b=pathlib.Path(f"repo/t/{n}/{v}"); b.mkdir(parents=True)
    zipfile.ZipFile(b/f"{n}-{v}.jar","w").writestr("v.txt",n+v)
    (b/f"{n}-{v}.pom").write_text(f"<project><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>{n}</artifactId><version>{v}</version><dependencies>{dep}</dependencies></project>")
mod("lib","1.0"); mod("lib","2.0")
mod("a","1.0","<dependency><groupId>t</groupId><artifactId>lib</artifactId><version>1.0</version></dependency>")
P
(cd repo && exec python3 -m http.server 18099 --bind 127.0.0.1 >/dev/null 2>&1) & s=$!; trap 'kill $s' EXIT; sleep 1
cat > p/settings.gradle <<'P'
rootProject.name='p'
P
cat > p/build.gradle <<'P'
plugins { id 'java-library' }
repositories { maven { url = 'http://127.0.0.1:18099/'; allowInsecureProtocol = true } }
configurations { both }
dependencies { implementation 't:a:1.0'; both 't:lib:2.0' }
tasks.register('show') { def f = configurations.runtimeClasspath; doLast { println 'RESOLVED ' + f.files*.name } }
P
cd p; export GRADLE_USER_HOME=$PWD/../home
sed -i 's/^tasks.reg/tasks.register("all") { def a=configurations.runtimeClasspath; def b=configurations.both; doLast { a.files; b.files } }\n&/' build.gradle
"$gradle" --no-daemon -q --write-verification-metadata sha256 all; "$gradle" --no-daemon -q show
grep -c sha256 gradle/verification-metadata.xml
cp -r ../home ../home0
for n in 0 1 2 3; do
  rm -rf ../new; mkdir -p ../new/caches; cp -r ../home0/caches/modules-2 ../new/caches/
  f=$(ls ../new/caches/modules-2/metadata-*/descriptors/t/a/1.0/*/descriptor.bin)
  python3 -c '
import sys,re
p,n=sys.argv[1],int(sys.argv[2]); b=open(p,"rb").read(); m=[x.start() for x in re.finditer(rb"1\.0",b)]
if n<len(m): open(p,"wb").write(b[:m[n]]+b"2.0"+b[m[n]+3:])
print("occurrence",n+1,"of",len(m),b[max(0,m[n]-8):m[n]+3])' "$f" $n
  GRADLE_USER_HOME=$PWD/../new "$gradle" --no-daemon -q --offline show 2>&1 | grep -E "RESOLVED|No cached|verification" | sort -u || true
done
for x in jar pom; do
  rm -rf ../new; mkdir -p ../new/caches; cp -r ../home0/caches/modules-2 ../new/caches/
  echo x >> $(ls ../new/caches/modules-2/files-2.1/t/a/1.0/*/a-1.0.$x)
  if GRADLE_USER_HOME=$PWD/../new "$gradle" --no-daemon -q --offline show >/dev/null 2>&1; then echo "changed $x: used"; else echo "changed $x: refused"; fi
done
"$gradle" --version | grep ^Gradle
