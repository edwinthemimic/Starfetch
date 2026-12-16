# Starfetch

A clean desktop app for [yt-dlp](https://github.com/yt-dlp/yt-dlp). Paste links, pick Video or Audio, press Download.

## Get the app (Windows)

1. Install **Python 3.12 or 3.13** from python.org (tick "Add python.exe to PATH").
2. Double-click **Build.bat**. After a few minutes it opens `dist\` with **Starfetch.exe** in it.
3. That .exe is the whole app: move it anywhere, pin it, make a shortcut. Python isn't needed to run it.

## Updating

Build once with Build.bat. After that, Starfetch updates itself from GitHub (github.com/acecriticemail-ai/Starfetch): a little after it opens, and every few hours, it downloads and installs any newer version, which switches in with **Switch now** on the Updates page or on the next start. Turn off "Install automatically" there to only be told about new versions.

You can still update by hand: when you get a newer `Starfetch.zip`, just download it: the **Updates** page finds it in your Downloads, shows what's new, and installs it with one click, switching over without closing the app (frames in the GIF maker are cleared when it switches). No rebuilding. If an update ever fails to start, Starfetch goes back to the previous version by itself, and Updates has a "Go back" button too. The rare update that needs new built-in parts says so, and then you run Build.bat once.

Just want to try it first? Double-click **Run.bat** instead (it sets itself up on first run).

## What's inside

- **TikTok**: videos and photo slideshows from posts or whole profiles (posts, reposts, stories, liked videos, profile picture), optional slideshow sounds and captions.
- **Instagram**: posts, carousels and Reels, or whole profiles (posts, Reels, stories, highlights, tagged, profile picture). Sign in first; Instagram shows little to signed-out visitors.
- **YouTube** (and 1,800+ other video sites): one link per line, Video (quality + MP4/MKV/WebM) or Audio only (MP3/M4A/Opus/FLAC/WAV), subtitles, cover art, and a live queue with speed, time left, cancel and retry.
- **X (Twitter)** has its own page: Photos & videos / Photos only / Videos & GIFs, from Just this post / Whole conversation / Whole profile (their posts, replies, reposts, profile and header picture, how many, how recent, skip what you already have). Lists and your bookmarks work too. Private posts try your browsers' sign-in, then offer **Sign in to X** in a small window. Powered by gallery-dl.
- **Just this video / Whole playlist / Whole channel**: for channels, paste the channel link (or just `@handle`), pick Videos, Shorts and/or Live streams, how many (latest 5 to everything) and how recent. "Skip videos I already downloaded" remembers what you've got, so running a channel again only fetches new uploads.
- **GIF maker** (under Create): choose, paste or drag in images or videos (animated GIFs, ZIPs and videos are split into frames; videos at 10 frames per second, up to 480px wide, by default), set each frame's delay, drag to reorder, duplicate or skip frames, then crossfade, loop count, width, colors and dithering. Saves to your download folder.
- **GIF editor** (under Create): resize, crop, rotate, reverse, speed, optimize, effects, text, censor, add an image, cut, split and edit frames, with undo/redo. Saves as GIF, WebP, APNG or MP4.
- **Video editor** (under Create): trim, cut, crop, resize, rotate, speed, effects, text, censor, add an image, fades and sound, with undo/redo. Your original is never changed; saving renders from it at full quality as MP4, WebM, MOV, GIF or MP3. Downloads have an Edit video button.
- **History**: everything you've downloaded, searchable, with play and show-in-folder.
- **Settings**: download folder, file naming, playlist folders, sign-in cookies from your browser, Nova (default), Galaxy or Midnight theme, with an animated sky you can switch off.
- **Diagnostics**: versions, a one-click **Update yt-dlp** (sites change often; updating fixes most failures), one-click **Install Deno** if YouTube needs it, and a full log.

ffmpeg comes built in. Settings, history, and any yt-dlp update or Deno download live in `%APPDATA%\Starfetch`.

## Starfetch Music

A music player for your PC that opens in its own window, with its own **Starfetch Music** shortcut in the Start menu and on the desktop (made the first time Starfetch 1.10 runs; the **Starfetch Music** button in Starfetch's sidebar opens it too).

- Plays the songs in your Music folder and Starfetch's download folder; add more folders in Settings.
- Songs, albums, artists, liked songs, playlists, search, a queue, shuffle and repeat, editing song details and covers, and the keyboard's media keys.
- **Sync with your phone:** pair Starfetch Music on Android once with a 6-digit code (Settings → Pair a phone), and songs, liked songs, playlists, edited details and removed songs stay the same on both. It runs over your own Wi-Fi only, whenever both are open. Songs from the phone are saved in `Music\Starfetch`.
- **Send one song:** right-click → Send to your phone. Turn off **Copy every song** in Settings to only copy the songs you send.
- **Themes:** Midnight, Nova, Ocean, Forest, Sunset, Rose and Black, the same as on the phone.
- **Discord:** shows "Listening to Local Files" with the song and artist on your Discord profile while a song plays (Settings → Discord, with a free Discord application ID).
- If Windows asks whether Starfetch may use the network, allow it on **Private networks** so the phone can find the PC.

## Files

| File | What it is |
| --- | --- |
| `launcher.py` | Starts the newest installed version, rolls back if it fails |
| `app.py` | The app: window, download queue, yt-dlp settings |
| `CHANGELOG.md` | What's new, shown on the Updates page |
| `ui/index.html` | The whole interface (HTML, CSS, JS in one file) |
| `Build.bat` | Builds `dist\Starfetch.exe` |
| `Run.bat` | Runs it without building |

Run `app.py --debug` to get browser dev tools inside the window.

Only download things you have the right to save.
