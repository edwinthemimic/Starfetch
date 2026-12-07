#!/usr/bin/env bash
# --> Config <--
set -euo pipefail
cd "$(dirname "$0")"
# --> Note: the phone builds of Python, ffmpeg and QuickJS come from youtubedl-android (GPL-3.0), pinned to the commit Starfetch was tested with
BinariesRepo="https://github.com/yausername/youtubedl-android"
BinariesCommit="d725d5c9a18c3a99a13ee0308bf78275dc310760"
# --> Note: the vocal separator for Remix: sherpa-onnx's prebuilt Android libraries, pinned by version and checksum
SherpaVersion="1.13.8"
SherpaSha="2ff63469a71cb6009aa2e3ed5f4a670f8abdcbe4bb9ffd23776afc792a6b4f44"
Wheels=(
	"yt-dlp==2026.10.26"
	"yt-dlp-ejs==0.8.0"
	"gallery-dl==1.32.20"
	"requests==2.34.2"
	"urllib3==2.8.0"
	"idna==3.20"
	"charset-normalizer==3.5.2"
	"certifi==2026.10.23"
)

# --> Main <--
mkdir -p deps wheels
if [ ! -d deps/youtubedl-android/.git ]; then
	git clone --filter=blob:none "$BinariesRepo" deps/youtubedl-android
fi

git -C deps/youtubedl-android checkout -q "$BinariesCommit"
if [ ! -f deps/sherpa-onnx/libsherpa-onnx-c-api.so ]; then
	mkdir -p deps/sherpa-onnx
	curl -sSLf --retry 3 -o deps/sherpa-onnx.tar.bz2 "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$SherpaVersion/sherpa-onnx-v$SherpaVersion-android.tar.bz2"
	echo "$SherpaSha  deps/sherpa-onnx.tar.bz2" | sha256sum -c --quiet
	tar xjf deps/sherpa-onnx.tar.bz2 -C deps/sherpa-onnx --strip-components=3 ./jniLibs/arm64-v8a/libonnxruntime.so ./jniLibs/arm64-v8a/libsherpa-onnx-c-api.so
	rm deps/sherpa-onnx.tar.bz2
fi

# --> Note: pure-Python wheels only, since the phone runs ARM, not this computer's CPU
python3 -m pip download --no-deps --only-binary=:all: --python-version 3.12 --implementation py --abi none --platform any --dest wheels "${Wheels[@]}"
echo "Dependencies ready. Next: bash setup_sdk.sh ~/android-sdk, then ./build.sh"
