#!/bin/bash
set -eu
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$PWD/.local/jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"
sdk="${ANDROID_HOME:-$PWD/.local}"
bt="$sdk/build-tools/35.0.0"
api="$sdk/platforms/android-35/android.jar"
if [ "$sdk" = "$PWD/.local" ]; then bt="$sdk/android-15"; api="$sdk/android-35/android.jar"; fi
mkdir -p .local build
dependency(){
  if [ ! -f ".local/$1.jar" ]; then curl -fsSL "https://repo.maven.apache.org/maven2/$2" -o ".local/$1.jar"; fi
  echo "$3  .local/$1.jar" | shasum -a 256 -c -
}
dependency rhino org/mozilla/rhino/1.8.0/rhino-1.8.0.jar e7ff37ec00b4c19ea16f42b5b3a601616d559dbb76e65bc9d094bd6bda2a925d
dependency json org/json/json/20240303/json-20240303.jar 3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed
d=$(mktemp -d "$PWD/build/run.XXXXXXXX")
src=app/src/main/java/dev/handy
cp=.local/rhino.jar:.local/json.jar
javac --release 11 -cp "$cp" -d "$d/test" "$src/Agent.java" "$src/Engine.java" "$src/Gateway.java" "$src/Chat.java" "$src/Workspace.java" "$src/Versions.java" "$src/Spaces.java" "$src/Search.java" "$src/ExternalFiles.java" tests/*.java
java -ea -cp "$d/test:$cp:app/src/main" dev.handy.Check
[ "${1:-}" != test ] || exit 0
javac --release 11 -cp "$api:.local/rhino.jar" -d "$d/classes" "$src"/*.java
jar cf "$d/app.jar" -C "$d/classes" .
"$bt/d8" --min-api 28 --lib "$api" --output "$d" "$d/app.jar" .local/rhino.jar
"$bt/aapt2" compile --dir app/src/main/res -o "$d/res.zip"
"$bt/aapt2" link -A app/src/main/assets -I "$api" --manifest app/src/main/AndroidManifest.xml -o "$d/raw.apk" "$d/res.zip"
(cd "$d"; zip -q raw.apk classes.dex)
"$bt/zipalign" 4 "$d/raw.apk" "$d/aligned.apk"
key=.local/demo.keystore
if [ ! -f "$key" ]; then
 keytool -genkeypair -keystore "$key" -alias demo -storepass android -keypass android -keyalg RSA -validity 3650 -dname CN=HandyDemo
fi
"$bt/apksigner" sign --ks "$key" --ks-pass pass:android --out "$d/Handy.apk" "$d/aligned.apk"
"$bt/apksigner" verify --verbose "$d/Handy.apk"
cp "$d/Handy.apk" build/Handy.apk
ls -lh build/Handy.apk
