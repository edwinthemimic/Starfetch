#!/usr/bin/env bash
# --> Config <--
set -uo pipefail
cd "$(dirname "$0")"
SdkDir="${ANDROID_SDK_LITE:-$HOME/android-sdk}"
Out="build/apicheck"

# --> Main <--
# --> Note: Compiles against Android's own java.* classes, so any JDK-only API fails here instead of crashing on the phone.
rm -rf "$Out"
mkdir -p "$Out"
javac -source 8 -target 8 -Xlint:-options -nowarn -bootclasspath "$SdkDir/stub:$SdkDir/android.jar" -d "$Out" \
	$(find src build/gen -name '*.java') 2>&1 | grep -v -e JAVA_TOOL_OPTIONS -e "^Note:"
Result=${PIPESTATUS[0]}
if [ "$Result" -eq 0 ]; then
	echo "API check passed"
else
	echo "API check FAILED"
fi

exit "$Result"
