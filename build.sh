#!/bin/bash
# Builds granny-smith-tv.apk with Google's own command-line tools. No Gradle, no libraries.
# Needs: a JDK 17, and ANDROID_HOME pointing at an Android SDK with platforms;android-34 and build-tools;34.0.0
set -euo pipefail; cd "$(dirname "$0")"
S="${ANDROID_HOME:?set ANDROID_HOME to your Android SDK}"; T="$S/build-tools/34.0.0"; J="$S/platforms/android-34/android.jar"
[ -z "${JAVA_HOME:-}" ] || export PATH="$JAVA_HOME/bin:$PATH"
rm -rf out; mkdir -p out/c out/d out/r
# Your own signing key, made on the first build. Keep it: an update must be signed with the same one. Never commit it.
if [ ! -f key.p12 ]; then
  [ -f key.pass ] || (umask 077; LC_ALL=C tr -dc 'A-Za-z0-9' < /dev/urandom | head -c 32 > key.pass || true)
  keytool -genkeypair -keystore key.p12 -storetype PKCS12 -storepass:file key.pass -alias home -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=granny smith tv"
fi
"$T/aapt2" compile --dir res -o out/res.zip
"$T/aapt2" link -I "$J" --manifest AndroidManifest.xml --java out/r -o out/a.apk out/res.zip
javac -nowarn -Xlint:-options --release 17 -cp "$J" -d out/c src/grannysmith/tv/*.java out/r/grannysmith/tv/R.java
jar cf out/c.jar -C out/c .
"$T/d8" --release --min-api 31 --lib "$J" --output out/d out/c.jar
(cd out/d && zip -q ../a.apk classes.dex); "$T/zipalign" -f 4 out/a.apk out/b.apk
"$T/apksigner" sign --v4-signing-enabled false --ks key.p12 --ks-pass file:key.pass --out granny-smith-tv.apk out/b.apk
echo "built granny-smith-tv.apk"
