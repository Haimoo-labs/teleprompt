#!/bin/bash
# Linux x86_64, JDK 17, Android SDK 35. Run :app:assembleDebug and :core:jar first.
set -euo pipefail
export APP="$(cd "$(dirname "$0")"/.. && pwd)"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
fetch() {
    curl -fsSL "$1" -o "$2"
    echo "$3  $2" | sha256sum -c -
}
fetch https://files.pythonhosted.org/packages/fc/ca/83398cfcd557360a3d7b2d732aee1c5f6999f68618d1645f38d53e14c9ff/vosk-0.3.45-py3-none-manylinux_2_12_x86_64.manylinux2010_x86_64.whl vosk.whl 25e025093c4399d7278f543568ed8cc5460ac3a4bf48c23673ace1e25d26619f
fetch https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar json.jar 3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed
unzip -q vosk.whl vosk/libvosk.so
unzip -q "$APP/app/src/main/assets/english.zip"
g++ -shared -fPIC -O2 -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" "$APP/app/src/main/cpp/stream.cpp" -L./vosk -lvosk -Wl,-rpath,'$ORIGIN/vosk' -o libstream.so
stdlib=$(find "${GRADLE_RO_DEP_CACHE:-${GRADLE_USER_HOME:-$HOME/.gradle}/caches}"/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.0.21 -name '*.jar' -print -quit)
cp=".:$APP/core/build/libs/core.jar:$stdlib:json.jar:$APP/app/build/tmp/kotlin-classes/debug:$ANDROID_HOME/platforms/android-35/android.jar"
javac -d . -cp "$cp" "$APP/test/Bench.java" "$APP/test/MotionReplay.java"
python3 "$APP/test/fixtures.py"
java -cp "$cp" Bench normal stereo fast word line repeat pause jump long silence unrelated > results
python3 "$APP/test/check.py"
java -cp "$cp" MotionReplay
javac -d . -cp "$cp" "$APP/test/TakeReplay.java"
java -cp "$cp" TakeReplay 1.5.0
