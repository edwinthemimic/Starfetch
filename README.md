# Starfetch

Starfetch is a downloader with a clean interface for [yt-dlp](https://github.com/yt-dlp/yt-dlp) and [gallery-dl](https://github.com/mikf/gallery-dl): paste links from YouTube, X, TikTok, Instagram and 1,800+ other sites, and it works out where each one is from and saves it the right way. It also has a GIF maker, a GIF editor and a video editor. On Android it comes with **Starfetch Music**, a music player for the songs on your phone (albums, playlists, lyrics, crossfade).

| Folder | What it is |
| --- | --- |
| `desktop/` | The Windows app (Python + pywebview). See `desktop/README.md`. |
| `android/` | The Android app (plain Java, no Gradle). It runs the same `app.py` with a phone build of Python. |

## Getting it

Ready-made builds live on the [`updates` branch](../../tree/updates):

- **Windows:** build once with `desktop/Build.bat` (see `desktop/README.md`). After that, Starfetch keeps itself up to date from this repository.
- **Android:** download [`Starfetch.apk`](../../raw/updates/Starfetch.apk) and install it (allow installing from your browser or file manager when asked). After that, it updates itself from this repository.

## How updates work

The `updates` branch always holds the newest builds and `latest.json`, which says which versions they are:

```json
{
	"Desktop": { "Version": "1.9.0", "Url": "…/Starfetch.zip", "Sha256": "…", "Notes": "…" },
	"Android": { "VersionCode": 17, "VersionName": "1.11.0", "Url": "…/Starfetch.apk", "Sha256": "…", "Notes": "…" }
}
```

- **Desktop** checks this file a little after it opens and every few hours. A newer `Starfetch.zip` is downloaded, its checksum checked, and installed with the same checks as a package dropped into Downloads; it switches in with *Switch now* or on the next start. If a version fails to start, Starfetch goes back to the one before.
- **Android** checks when the app opens (at most every few hours), downloads a newer APK, checks its checksum and installs it through Android's package installer. Android only accepts it if it's signed with the same key as the installed app, so nobody else can push an update.

## Building the Android app

```bash
cd android
bash fetch_deps.sh            # phone builds of Python/ffmpeg (youtubedl-android) and the Python wheels
bash setup_sdk.sh ~/android-sdk
ANDROID_SDK_LITE=~/android-sdk APP_NAME=Starfetch ./build.sh
```

`build.sh` signs with `release.keystore`, which is not in this repository. A build signed with a different key can't update an installed copy.

## Credits

Downloads by yt-dlp (Unlicense) and gallery-dl (GPL-2.0). The Android app uses the Python, ffmpeg and QuickJS builds from [youtubedl-android](https://github.com/yausername/youtubedl-android) (GPL-3.0). Lyrics from [LRCLIB](https://lrclib.net). Starfetch Music uses the [Inter](https://rsms.me/inter/) font (SIL Open Font License, `android/fonts/OFL.txt`).
