#!/bin/sh
set -eu
cd "$(dirname "$0")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
curl -fLsS https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip -o "$tmp/english.zip"
curl -fLsS https://repo.maven.apache.org/maven2/com/alphacephei/vosk-android/0.3.75/vosk-android-0.3.75.aar -o "$tmp/vosk.aar"
echo "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498  $tmp/english.zip" | sha256sum -c -
echo "ab2f8b91ac8051561aa325546b35fed9a68b36b8121bac5c6fb927525c4adfad  $tmp/vosk.aar" | sha256sum -c -
unzip -p "$tmp/vosk.aar" jni/arm64-v8a/libvosk.so > "$tmp/libvosk.so"
mkdir -p app/src/main/assets app/vendor/arm64-v8a
mv "$tmp/libvosk.so" app/vendor/arm64-v8a/
mv "$tmp/english.zip" app/src/main/assets/
