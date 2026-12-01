#!/usr/bin/env bash
# --> Config <--
set -euo pipefail
SdkDir="${1:-$HOME/android-sdk}"
AndroidJarUrl="https://raw.githubusercontent.com/Sable/android-platforms/master/android-34/android.jar"
ToolsUrl="https://github.com/lzhiyong/android-sdk-tools/releases/download/35.0.2/android-sdk-tools-static-x86_64.zip"
BundletoolUrl="https://github.com/google/bundletool/releases/download/1.18.1/bundletool-all-1.18.1.jar"
AndroidJarSha="6cea1df3efb77103ac3e2beb9bf4718964b0e0869ab16d39d29d5cbae1c147ad"
ToolsSha="30110518265f0f6e8fb18bcce9ef29a7f1caf507e8d6a37ae92d26b11e44bf07"
BundletoolSha="675786493983787ffa11550bdb7c0715679a44e1643f3ff980a529e9c822595c"

# --> Functions <--
Fetch() {
	local Url="$1"
	local Target="$2"
	local Sha="$3"
	if [ ! -s "$Target" ]; then
		curl -sSLf --retry 3 -o "$Target" "$Url"
	fi

	echo "$Sha  $Target" | sha256sum -c --quiet || { echo "Checksum mismatch: $Target"; exit 1; }
}

# --> Main <--
if [ "$(uname -m)" != "x86_64" ]; then
	echo "These prebuilt aapt2/zipalign binaries are x86_64 only."
	exit 1
fi

mkdir -p "$SdkDir"
Fetch "$AndroidJarUrl" "$SdkDir/android.jar" "$AndroidJarSha"
Fetch "$ToolsUrl" "$SdkDir/tools.zip" "$ToolsSha"
Fetch "$BundletoolUrl" "$SdkDir/bundletool.jar" "$BundletoolSha"
unzip -oq "$SdkDir/tools.zip" "build-tools/*" -d "$SdkDir"
chmod +x "$SdkDir"/build-tools/*

# --> Note: Stub so a strict compile against android.jar (which lacks it) accepts lambdas.
mkdir -p "$SdkDir/stub-src/java/lang/invoke" "$SdkDir/stub"
cat > "$SdkDir/stub-src/java/lang/invoke/LambdaMetafactory.java" <<'JAVA'
package java.lang.invoke;
public final class LambdaMetafactory {
	public static CallSite metafactory(MethodHandles.Lookup L, String N, MethodType T, MethodType A, MethodHandle B, MethodType C) { return null; }
}
JAVA
javac -source 8 -target 8 -Xlint:-options -bootclasspath "$SdkDir/android.jar" -d "$SdkDir/stub" \
	"$SdkDir/stub-src/java/lang/invoke/LambdaMetafactory.java" 2>&1 | grep -v JAVA_TOOL_OPTIONS || true

"$SdkDir/build-tools/aapt2" version
java -cp "$SdkDir/bundletool.jar" com.android.tools.r8.D8 --version 2>&1 | grep -v JAVA_TOOL_OPTIONS | head -1
echo "SDK ready in $SdkDir"
