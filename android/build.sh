#!/usr/bin/env bash
# --> Config <--
set -euo pipefail
cd "$(dirname "$0")"
SdkDir="${ANDROID_SDK_LITE:-$HOME/android-sdk}"
AppName="${APP_NAME:-Starfetch}"
MinSdk=26
KeyAlias="release"
KeyPass="${KEY_PASS:-android-local}"
AndroidJar="$SdkDir/android.jar"
Aapt2="$SdkDir/build-tools/aapt2"
Zipalign="$SdkDir/build-tools/zipalign"
Bundletool="$SdkDir/bundletool.jar"
Out="build"

# --> Main <--
rm -rf "$Out"
mkdir -p "$Out/res" "$Out/gen" "$Out/classes" "$Out/dex" "$Out/signer"

echo "== pack"
python3 tools/pack.py

echo "== aapt2"
"$Aapt2" compile --dir res -o "$Out/res/"
# --> Note: -0 zip keeps the bundled zips stored as-is, since they're already compressed
"$Aapt2" link -I "$AndroidJar" --manifest AndroidManifest.xml --java "$Out/gen" \
	-o "$Out/unsigned.apk" -A assets -0 zip --auto-add-overlay "$Out"/res/*.flat

echo "== javac"
javac --release 8 -encoding UTF-8 -nowarn -cp "$AndroidJar" -d "$Out/classes" \
	$(find src "$Out/gen" -name '*.java') 2>&1 | grep -v -e JAVA_TOOL_OPTIONS -e "^Note:" || true
if [ -z "$(find "$Out/classes" -name '*.class' | head -1)" ]; then
	echo "javac failed"
	exit 1
fi

echo "== d8"
java -cp "$Bundletool" com.android.tools.r8.D8 --release --min-api "$MinSdk" --lib "$AndroidJar" \
	--output "$Out/dex" $(find "$Out/classes" -name '*.class') 2>&1 | grep -v JAVA_TOOL_OPTIONS || true
if [ ! -s "$Out/dex/classes.dex" ]; then
	echo "d8 failed"
	exit 1
fi

echo "== package"
cp "$Out/unsigned.apk" "$Out/with-dex.apk"
(cd "$Out/dex" && zip -q -X ../with-dex.apk classes*.dex)
zip -q -X -r "$Out/with-dex.apk" lib
"$Zipalign" -f -p 4 "$Out/with-dex.apk" "$Out/aligned.apk"

echo "== sign"
if [ ! -f release.keystore ]; then
	keytool -genkeypair -keystore release.keystore -storepass "$KeyPass" -keypass "$KeyPass" \
		-alias "$KeyAlias" -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=$AppName" >/dev/null 2>&1
fi

javac -nowarn -d "$Out/signer" -cp "$Bundletool" tools/Sign.java 2>&1 | grep -v JAVA_TOOL_OPTIONS || true
java -cp "$Out/signer:$Bundletool" Sign release.keystore "$KeyAlias" "$KeyPass" "$Out/aligned.apk" "$Out/$AppName.apk" \
	2>&1 | grep -v JAVA_TOOL_OPTIONS
ls -la "$Out/$AppName.apk"
