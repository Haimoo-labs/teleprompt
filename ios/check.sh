#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p output
args=(-project Kameraprompti.xcodeproj -scheme Kameraprompti -derivedDataPath DerivedData)
if [[ ${1:-all} != simulator ]]; then
  python3 -B -m unittest test_latency
  swift test --package-path Core | tee output/Swift.txt
  xcodegen generate
  xcodebuild "${args[@]}" -destination 'generic/platform=iOS' CODE_SIGNING_ALLOWED=NO build | tee output/device.log
fi
if [[ ${1:-all} == build ]]; then exit 0; fi
device=$(xcrun simctl list devices available -j | python3 -c '
import sys,json
phones=[d for key,ds in json.load(sys.stdin)["devices"].items() if "iOS" in key for d in ds if d["name"].startswith("iPhone")]
print(next((d for d in reversed(phones) if "SE" in d["name"]),phones[-1])["udid"])')
echo "Simulator $device"
xcrun simctl boot "$device" || xcrun simctl bootstatus "$device"
result=0
xcodebuild "${args[@]}" -destination "platform=iOS Simulator,id=$device" -parallel-testing-enabled NO -test-timeouts-enabled YES -default-test-execution-time-allowance 120 test | tee output/test.log || result=$?
data=$(xcrun simctl get_app_container "$device" fi.haimoo.kameraprompti data)
if [ -d "$data/Documents/Simulaattori" ]; then
  cp -R "$data/Documents/Simulaattori" output/
fi
if [ "$result" -ne 0 ]; then exit "$result"; fi
test "$(find output/Simulaattori -name '*.png' | wc -l)" -eq 15
