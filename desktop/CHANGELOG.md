# Starfetch changes

## 1.12.9
- Pick several songs at once: Ctrl+click adds or drops a song, Shift+click picks everything in between, Ctrl+A picks the whole page, Esc clears. A bar shows how many are picked, with Play, Add to playlist, Edit details, Delete and more (right-click any picked song for the same menu).
- Edit several songs together: one artist, album and cover for all of them (boxes left blank keep each song's own).
- New: Delete from PC (for one song or many) moves the files to the Recycle Bin, so they can be restored from there.
- Discord: the text on the cover is now just the song name, instead of "Local files - Album".

## 1.19.0 (Android)
- Pick several songs at once: long-press a song, then tap others to add them (All picks the whole page). The bar's Actions button can play, queue, like, add to a playlist, send to your PC, edit info and cover, remove from the library or delete them. The back button stops picking.

## 1.12.8
- Discord, Use my own covers: when Litterbox is down (it answers "HTTP Error 500"), Starfetch tries once more and then uploads the cover to Uguu instead, another free temporary host (files deleted after 3 hours). Upload problems now name the host and what went wrong.

## 1.12.7
- Fixed: Restart now (in Starfetch Music and on Starfetch's Updates page), Open Starfetch and the Starfetch Music button could crash Starfetch.exe with "Failed to execute script 'launcher'" ("Failed to resolve Python.Runtime.Loader.Initialize"). The new copy borrowed the closing copy's temporary files, which were deleted as it closed. Each copy now unpacks its own.

## 1.12.6
- Updates now come from Starfetch's new home on GitHub (github.com/edwinthemimic/Starfetch); links at the old address keep working.
- Fixed: when Starfetch runs from Run.bat, Restart now (and the Starfetch / Starfetch Music shortcuts) kept reopening the old version even after an update installed. They now always start the newest installed version. The shortcuts are remade the first time this version opens.
- Settings explanations are shorter, with the details behind small "i" buttons.
- Discord: with Use my own covers on, Settings now shows live what happened to the playing song's cover (uploading, showing, or why the upload failed).
- Fixed: turning on Use my own covers (or Show the song's cover) only took effect from the next song. It now changes the playing song's status right away.
- Covers you picked yourself are uploaded as a small JPEG (512 pixels), not the original file, so big or PNG/WebP pictures go up reliably.

## 1.18.3 (Android)
- Updates now come from Starfetch's new home on GitHub (github.com/edwinthemimic/Starfetch); links at the old address keep working.
- Settings, Remix and Add music texts are shorter, with the details behind small "i" buttons.

## 1.12.4
- Discord settings now say exactly what goes online: the song title and artist when a cover is looked up, and the cover picture only if Use my own covers is on.

## 1.12.3
- Fixed: Choose a picture (Edit details) didn't open anything. It now opens Windows' own Open dialog.
- Albums: Choose a cover for this album (click the album's picture, or the … button on its page) sets one picture on every song of the album.
- Fixed: album pages didn't open from the Albums grid or a song's album link.
- Discord: covers from Apple's catalog now need both the artist and the title to match, and songs with no artist aren't looked up, so a different song with the same name can't lend its cover. New opt-in "Use my own covers" shows the exact cover you see in Starfetch Music (uploaded to Litterbox, a free image host; links expire after 3 days).
- Separators between details are now dashes ("Artist - 3:42 - Album") everywhere.

## 1.18.1 (Android)
- Separators between details are now dashes ("Artist - 3:42 - Album").

## 1.12.2
- Starfetch Music updates itself: Check for updates (Settings → About) now shows what it's doing right under the button, downloads and installs a newer version, and offers Restart now. It also checks by itself a little after opening when automatic updates are on in Starfetch, and shows "ready, restart" in the sidebar.
- Fixed: the answer to Check for updates appeared at the top of the Settings page, out of sight, so it looked like nothing happened.

## 1.12.1
- Discord: your status now reads the song's name instead of the Discord app's name, and your profile shows the song's cover. Discord can only show pictures from the web, so the song is looked up by title and artist in Apple's music catalog (nothing is uploaded); songs it can't find show the app's icon. Covers can be turned off in Settings → Discord.

## 1.12.0
- Send single songs: right-click a song (or a playlist) in Starfetch Music → Send to your phone. It arrives within 30 seconds while Starfetch Music is open on the phone.
- New sync switch, Copy every song: turn it off and only songs you send go across. Likes, playlists and edits still sync. The switch is shared with the phone.
- Themes for Starfetch Music: Midnight, Nova, Ocean, Forest, Sunset, Rose and Black (Settings → Theme).
- Starfetch now gets its own Start menu and desktop shortcut next to Starfetch Music's, and Starfetch Music has an Open Starfetch button in its sidebar.
- Fixed: opening Starfetch and Starfetch Music at nearly the same moment could make Starfetch think an update failed and go back a version.

## 1.18.0 (Android)
- Send to PC: in any song's menu (when paired), sends just that song to your PC straight away.
- Copy every song switch in Settings → Sync with your PC: off means only songs you send go across (shared with the PC). Songs sent from the PC arrive within 30 seconds while Starfetch Music is open.
- Themes: Midnight, Nova, Ocean, Forest, Sunset, Rose and Black, in Settings → Theme (the same set as on the PC).

## 1.11.0
- Starfetch Music shows what you're listening to on Discord: "Listening to Local Files" with the song name, artist and a progress bar, cleared while paused. Turn it on in Starfetch Music → Settings → Discord (it needs a free Discord application ID; the steps are on that page). It talks only to the Discord app on your PC.

## 1.10.0
- Starfetch Music for PC: a music player in its own window, with its own Start menu and desktop shortcut and icon (also opened from the new Starfetch Music button in the sidebar). Songs, albums, artists, liked songs, playlists, search, queue, shuffle and repeat, editing details and covers, removing songs, media keys, and it remembers where you were. Formats Windows can't play (AIFF, WMA, ALAC and others) are converted on first play.
- Sync with your phone: pair once with a code, then songs, liked songs, playlists, edited details and removed songs stay the same on your PC and Starfetch Music on Android, over your own Wi-Fi. Changes on either side are merged, songs go both ways, and a song deleted on one side is removed from the other's library (the file is kept).

## 1.17.0 (Android)
- Sync with your PC (Starfetch Music → Settings → Sync with your PC): finds Starfetch on your PC over Wi-Fi (or type its address), pairs with the code it shows, and keeps songs, liked songs, playlists, edited details and removed songs the same on both. Syncs by itself when you open the app on Wi-Fi (at most every 10 minutes), or tap Sync now. Songs from the PC are saved in Download/Starfetch/Music.

## 1.16.0 (Android)
- Remix now separates vocals and instrumentals with AI models running on your phone, instead of the karaoke trick (which kept centre-panned drums in the vocals and left some voice in the instrumental).
- Two choices on the Remix page: Fast (Deezer's Spleeter, well under a minute per song) and Best (UVR's MDX-Net, the cleanest result but a few minutes per song; offered on phones with 6 GB of memory or more, and falls back to Fast if the phone runs out of memory).
- The chosen model downloads once from GitHub (about 30 MB) and is checked against its known fingerprint. Separated songs are kept, so remixing a song again skips straight to the mix.
- Remixes can be cancelled while they're being made, and each one says how it was separated.
- Separation runs with sherpa-onnx (Apache-2.0) and onnxruntime (MIT), added to the app for 64-bit phones; other phones keep the old method.

## 1.15.0 (Android)
- Remix (Starfetch Music, Home → Remix two songs): plays the instrumental of one song under the vocals of another. Both songs' BPM and beats are found, the vocals are sped up or slowed down to the instrumental's tempo without changing their pitch, and lined up on its beat. Pick each song yourself, roll a random one for either side, swap them, or randomize both. A finished remix plays straight away and can be saved to Download/Starfetch/Remixes, where it joins your library.
- Settings page (the gear on Home): playback options, removed songs, and an About section showing your version next to the newest one on GitHub, with Check again and Update now.
- The now-playing screen no longer scrolls when a song has no lyrics.
- Previous and Next: a song that won't load is skipped in the direction you were going (Previous used to bounce you forward again); turning shuffle on keeps the songs you've already heard behind you, so Previous still goes back to them; Next on the last song returns to the first; a library refresh can no longer stall a song that's loading; the queue reopens on the right song after files were deleted; the cover slides in from the left when you go back.

## 1.14.0 (Android)
- Starfetch Music plays AIFF songs (.aif, .aiff, .aifc). Android can't play them itself, so each one is turned into FLAC (same quality, nothing lost) the moment it's played, which takes a second or two; the last few are kept so replaying is instant. Crossfade gets the next AIFF ready ahead of time.
- AIFF songs show their real length, and songs without a title use their file name.
- Song lists show each song's length right after the artist's name.

## 1.13.0 (Android)
- Downloads keep going when you close Starfetch or Starfetch Music, or swipe them away. A "Downloading" notification shows what's being saved and how far along it is, and goes away by itself when everything's done.
- Songs and videos that finish while the app is closed still show up in your gallery and music library, and "Also make a playlist" still makes the playlist.
- Android 13 and newer ask once to show notifications, so you can see download progress.

## 1.12.0 (Android)
- Starfetch Music: slide the mini player left or right to stop the music and put it away (the notification goes too). A tap still opens the player.
- Remove songs: ⋮ → Remove from library takes a song out of Starfetch Music but leaves the file; Delete from phone deletes the file for good (Android may ask you to confirm for songs other apps saved). Albums and artists have the same options for all their songs.
- Removed songs stay out even when Android lists them again, until you bring them back (Playback settings → Removed songs) or download them again.
- New songs on your phone show up by themselves: the library refreshes when Android adds music and whenever you come back to the app.

## 1.11.1 (Android) / 1.9.1
- Security: update packages are now signed. Starfetch only installs a package whose files match a list signed with Starfetch's own key, whether it comes from GitHub or your Downloads folder, so a look-alike or altered Starfetch.zip can't be installed.
- Security: the yt-dlp, gallery-dl and Deno downloads on the Diagnostics page are checked against the checksums their makers publish before they're used.
- Security: the local server that plays previews uses a random, unguessable link for each file and only answers this computer, so web pages and other programs can't read your files through it.
- Security (Android): plain unencrypted web traffic is only allowed to the app's own engine, the updater only downloads from Starfetch's GitHub, and the engine refuses requests sent under other host names.

## 1.11.0 (Android) / 1.9.0
- Starfetch now updates itself from GitHub (github.com/acecriticemail-ai/Starfetch).
- Desktop: a little after it opens, and every few hours, Starfetch checks for a new version, downloads it, checks it, and installs it. Press Switch now on the Updates page, or it starts by itself the next time you open Starfetch. Turn off "Install automatically" on the Updates page to only be told about it. Packages in your Downloads still work as before.
- Android: Starfetch and Starfetch Music check when they open (at most every few hours) and install the new APK. The first time, Android asks you to allow Starfetch to install apps and to confirm; on Android 12 and newer, later updates install by themselves. Updates wait while music is playing or downloading. Updates → Check now checks right away.

## 1.10.5 (Android)
- Starfetch Music: a Shuffle all button at the top of Home plays your whole library in random order (with a Liked button to shuffle just your liked songs), and Your library → Songs has Shuffle and Play buttons.

## 1.10.4 (Android) / 1.8.2
- Starfetch Music: every song shows its own cover (the one saved inside the MP3), so songs from a downloaded playlist keep their own video thumbnails instead of all showing the playlist's picture. Album tiles use their first song's cover.
- Music downloads no longer save the playlist's own cover image and info file next to the songs.

## 1.10.3 (Android)
- Starfetch Music: downloaded songs show up reliably. Each song of a playlist or album is added to your library as soon as it's saved (not only when the whole download finishes), songs Android hasn't finished reading are no longer hidden, and on every start the app looks through Download/Starfetch for songs Android missed (including audio saved from the main Starfetch app) and asks Android to add them.

## 1.10.2 (Android)
- Starfetch Music: full-screen lyrics no longer close by themselves. They used to reload (and close) whenever the screen refreshed, such as when the phone woke up or the library updated. When the next song has no lyrics, the page now stays open and says so.

## 1.10.1 (Android)
- Starfetch Music: Previous now always goes to the song before, instead of sometimes rewinding the current song first. The old behaviour is a switch in Playback settings ("Previous restarts the song first").

## 1.10.0 (Android)
- Starfetch Music: song transitions like Spotify. Crossfade blends each song into the next (5 seconds to start, adjustable from off to 12 seconds), gapless playback removes silence between songs, and soft pause fades the music out and back in. Find them under the sliders button on Home.
- Much smoother motion everywhere: pages slide in and back, tabs crossfade, the player rises from the mini player and follows your finger when you pull it down (a quick flick closes it), play turns into pause with a morph, covers and song names glide in when the song changes, the player's colors blend from one cover to the next, progress bars move every frame, lyrics lines fade between colors, list rows arrive one after another, and buttons and tiles spring when pressed.

## 1.9.1 (Android)
- Starfetch Music: fix song info. Use ⋮ → Edit song info and cover to change a song's name, artist or album, and pick its cover from an image on your phone or from any album already in your library. Suggestions pop up as you type artist and album names.
- Fix many at once: an album's ⋮ menu has Edit album info and cover, and the Unknown artist page has Set the artist for these songs.
- Changes are kept by the app (your files aren't touched), show up everywhere, and help lyrics find the right song. Undo my changes goes back to the file's own info.

## 1.9.0 (Android)
- Starfetch Music shows lyrics. Scroll down on the now-playing screen for a Lyrics card that follows the song line by line, or tap it (or the lyrics button) for full-screen lyrics on the cover's color. Tap any line to jump there.
- Lyrics come from the song itself first (lyrics saved inside the MP3 or a .lrc file next to it), then from LRCLIB, a free open lyrics service. Found lyrics are kept on the phone for offline use.

## 1.8.1
- GIF maker: the width box is now a Size menu in steps (25%, 33%, 50%, 75%, 100%, 150%, 200%), with the finished size in pixels shown next to it. It follows the crop. Custom width… still lets you type an exact width.

## 1.8.0
- One Download page instead of separate YouTube, X, TikTok and Instagram pages. Paste any mix of links; Starfetch works out which site each one is from, shows it above the box, and sends it to the right downloader with that site's options. One queue shows everything.
- "Options for" tabs under the link box switch between the settings for video sites, X, TikTok and Instagram, and jump to the site you pasted. Bare @names go with the tab that's showing.
- Android: Starfetch Music has a whole new look: a Home screen (quick picks, recently added, jump back in, your playlists and artists), Search, Your library (playlists, albums, artists, songs), Liked songs, artist pages, colors taken from each cover, bottom-sheet menus, a floating mini player and a now-playing screen you can pull down to close. It uses the Inter font.
- Android: links shared to Starfetch now land in the one Download box.

## 1.7.1
- GIF maker: quick crop. Press Crop under the preview, drag the box (or pick 1:1, 4:3, 16:9 or 9:16) and press Done. The preview shows just the cropped part, the size estimate follows it, and the GIF is cropped from the full-quality frames.
- GIF maker: quick trim. Pause the preview on a frame and press Start here or End here, instead of dragging the trim handles.

## 1.7.0
- New on Android: Starfetch Music, a music player that comes with the app (it gets its own icon). It plays the songs on your phone, has albums, playlists, a queue, shuffle and repeat, and keeps playing with lock screen and headphone controls.
- Starfetch Music saves songs, albums and playlists from a link as MP3s with cover art, album, artist and track numbers, and can make a playlist from each one.
- The engine has a matching AddMusic call, so music downloads never change your normal download settings.

## 1.6.7
- Sign-ins can now be pasted in: each site in Settings has a Paste button that takes a sign-in copied from Starfetch on another device, a cookies.txt file, a browser-extension cookie export, or just the token (auth_token for X, sessionid for TikTok and Instagram).
- A Copy for phone button next to each signed-in site copies that sign-in, ready to paste into Starfetch on Android. Pasting text that holds more than one site signs in to all of them at once.

## 1.6.6
- Fixed "Cannot read properties of null (reading 'value')" when pressing Add the sound on a video with no sound.
- The Add a sound hint now says plainly that you can pick a video (MP4, MOV, WebM…) and it takes just its sound.

## 1.6.5
- Everything Starfetch makes (GIFs, GIF editor and video editor saves, saved frames, "Save a copy as" by default) now goes into a dedicated Starfetch folder, inside your download folder unless you pick another one. Downloads still go to the download folder.
- Settings → Saving has a Starfetch folder row to change, open or reset it, and the sidebar has an Open Starfetch folder button.

## 1.6.4
- Editors: changes that set how something should be now replace the previous change of the same kind instead of piling up, so values are always of the original. Speed 150% then 25% gives 25%, not 37.5%. This covers speed, resize, effects and optimize (GIF editor), and speed, resize, effects, fade, sound volume and sound sync (video editor).
- Rotations, crops, reverses, text, censoring, images, cuts and sound-part edits still stack.
- Reopening one of those tools right after using it shows the values you picked, and Undo still steps back through each change.

## 1.6.3
- Fixed the video editor failing with "Error splitting the argument list: Option not found". Newer ffmpeg (7.1, which Starfetch uses) dropped an option the editor relied on.
- Animated WebP files now work in the video editor, GIF maker and GIF editor. ffmpeg can't read them, so Starfetch unpacks the frames itself (placement, blending and timing included). In the video editor, see-through parts become black.
- Opening a still picture in the video editor now says so plainly.

## 1.6.2
- Progress bars with a percentage for long jobs: adding videos or images to the GIF maker, changing its frame rate, making a GIF (including the final encode, which used to sit at 85%), links being read into frames, and every step in the GIF and video editors, including opening a file.
- Full screen button in the corner of the GIF maker preview and the GIF editor picture. It keeps playing (trims included); Esc or a click closes it. The video editor player has its own.

## 1.6.1
- Video editor: the Sound tool is now a small sound editor. It shows the sound as a waveform with a moving playhead; drag across it to pick a part, then silence that part, keep only that part, or change its volume. The picture stays as it is and everything stays in sync.
- Move the sound earlier or later (in milliseconds) to fix lips and voice not matching.
- Add a sound: music or the sound from another file, mixed in or replacing the original, starting wherever you like, optionally repeating. Works on silent videos too.

## 1.6.0
- New video editor (Create → Video editor). Resize, crop (drag on the picture), rotate and flip, reverse and boomerang, speed (the sound keeps its pitch), effects, add text, censor, add an image, cut, fade in/out, sound (volume, fades, remove), and a trim bar under the player.
- Edits never touch your original: each step makes a quick preview, and saving renders everything from the original in one pass at full quality. Undo and redo are instant, and resizing back up loses nothing.
- Save as MP4, WebM, MOV, GIF or MP3 (sound only), with a quality level, an optional target size in MB, and a frame rate. Or send the edited video to the GIF maker.
- Finished video downloads and video files in History have an "Edit video" button.
- Sideways phone videos open the right way up.
- GIF editor: after you let go of a trim handle, the picture loops just the part you kept, so you can see the result before pressing Trim.

## 1.5.2
- GIF editor: a timeline trim under the picture, like the GIF maker's. Drag the ends (or use the arrow keys for one frame at a time) and the picture shows the exact frame under the handle; press Trim to keep just that part. It is a normal step, so Undo brings the rest back.

## 1.5.1
- GIF editor: resizing again right after a resize now starts from the version before the first resize, so going back up (say 25% then 100%) gives the original quality instead of blowing up the small copy. Percent buttons work from that size too, and there is now a 100% button.

## 1.5.0
- GIF maker: new "From a link" section. Paste a YouTube, TikTok, Instagram, X, Reddit, Twitch, Vimeo… link (or just press Ctrl+V on the page), optionally pick a start time, and the video or photos go straight into the GIF maker. Nothing is saved to your downloads or History.
- Long videos only download the minute the GIF needs; if that part-download fails, it gets the whole video instead.
- Shorter, clearer download errors (no more "please report this issue" text, and a plain message when a site can't be reached).

## 1.4.10
- Fixed "Save a copy as…" failing with "No such file" after the GIF was deleted from Downloads. Starfetch keeps its own copy of the last few GIFs it made, so Save a copy, Open and Edit this GIF still work.
- After saving a copy, Open and Show in folder point to that copy.

## 1.4.9
- GIF maker preview: a trim slider to pick where the GIF starts and ends (the preview shows the frame under the handle while dragging). Trimmed frames are dimmed in the frame list.
- Estimated file size under the preview. It updates a moment after any change, measured by building a few real frames with your settings.
- The preview stays within half the window height, so the trim slider and size are always in reach.

## 1.4.8
- The frame list in the GIF maker is now closed by default. Press "Show frames" to open it; the frame rate and speed controls stay visible either way.

## 1.4.7
- The GIF maker preview now fits the frames: it takes their shape (wide or tall) and fills the box instead of showing a small picture.
- Frame thumbnails are twice as sharp (WebP) and smaller to load.

## 1.4.6
- Fixed updates getting stuck on "Working…" when switching: Windows ignored the reload, so the new version never appeared. It now really reloads, and this version also fixes itself when an older one switches to it.

## 1.4.5
- Speed in the GIF maker now has a slider (0.25× to 4×) and a number box too. 1× sits in the middle and the slider snaps to it.

## 1.4.4
- Frame rate now works like a video's: changing it reads the video again with more or fewer frames, and the GIF keeps the same length. It goes up to the video's own frame rate (50 at most, the GIF limit).
- New Speed control (0.25× to 4×) for playing it faster or slower, separate from the frame rate.
- Video frames keep their exact timing (30 fps no longer drifts to 33).

## 1.4.3
- Progress bars for updates: downloading yt-dlp and gallery-dl (with size, speed and step 1 of 2), installing a Starfetch package, and installing Deno.
- A finished update fills the bar and turns it green for a moment before it goes away.

## 1.4.2
- Fixed frames not showing in the GIF maker after adding a long video (the frames list stayed invisible).
- New frame rate control: a 1–60 fps slider, a number box and quick picks (1, 5, 10, 15, 24, 30, 50, 60). Odd rates like 30 fps stay exact by spreading the rounding.
- Easier frames: click to select, Shift-click for a range, Ctrl-click to add; then set how long they show, duplicate, skip, keep every other one or delete them. Ctrl+A, Delete and Esc work too.
- Dragging moves all selected frames together. Frame times are shown in milliseconds, and the list scrolls in its own box.
- Videos can be read at 1 to 50 frames per second.

## 1.4.1
- Fixed "Choose files" in the GIF maker and "Choose a file" in the GIF editor not opening anything.
- If something can't be done, an error now pops up instead of nothing happening.

## 1.4.0
- New GIF editor (under Create), like ezgif's tools: Resize, Crop (drag on the picture), Rotate and flip, Reverse and boomerang, Speed, Optimize, Effects, Add text, Censor (blur, pixelate or box), Add image, Cut, Split and Frames.
- Undo and redo every step (Ctrl+Z / Ctrl+Y), with a live preview and file size.
- Save as GIF, WebP, APNG or MP4, keeping each frame's timing.
- Open any GIF, WebP, APNG or video, or press "Edit this GIF" in the GIF maker or "Edit" in History.

## 1.3.3
- Updates now switch in place: Starfetch installs the new version and swaps to it without closing. If the new version doesn't start, it goes straight back.
- A version that failed to start is never offered again.

## 1.3.2
- Fixed TikTok share links (tiktok.com/t/...) finishing as "Done" without saving anything.
- If gallery-dl gets nothing from a TikTok video, Starfetch tries yt-dlp automatically.
- The log now shows when a link led somewhere the downloader couldn't read, instead of staying silent.

## 1.3.1
- GIF maker takes videos (MP4, MOV, WebM, MKV and more): 10 frames per second, up to 480px wide, first 60 seconds, all changeable.
- GIFs are named after the file they came from (clip.mp4 becomes clip.gif) instead of a date.

## 1.3.0
- New TikTok page: videos (without the watermark where TikTok allows it) and photo slideshows, single posts or whole profiles with posts, reposts, stories, liked videos and profile picture.
- New Instagram page: posts, carousels and Reels, or whole profiles with posts, Reels, stories, highlights, tagged posts and profile picture.
- Sign in to TikTok and Instagram from Settings or straight from a failed download.
- Links pasted on the wrong page move to the right one automatically.

## 1.2.0
- New GIF maker (under Create): turn images into an animated GIF, like ezgif's GIF maker.
- Add images by choosing, pasting or dragging them in; animated GIFs and ZIPs are split into frames.
- Per-frame delays, drag to reorder, duplicate or skip frames, and skip a range of frames at once.
- Crossfade, don't stack frames, loop count, width, colors and dithering, with a live preview.

## 1.1.3
- X downloads always use a certificate file that's known to exist.
- The log now shows the Starfetch version at startup, and the exact cause when an X download fails.
- Links like x.com/@name work (the @ is dropped).

## 1.1.2
- Fixed X downloads failing instantly with "No such file or directory" (the app was missing its security certificates).
- Diagnostics shows where secure connections get their certificates.

## 1.1.1
- X errors now show what X actually said, instead of always asking you to sign in.
- Protected accounts you don't follow, and accounts that blocked you, get a clear explanation.
- "Sign in to X" on a failed download says "Sign in again" when you're already signed in.

## 1.1.0
- New Updates page: install a newer Starfetch package straight from your Downloads, no rebuilding.
- Starfetch goes back to the previous version by itself if an update ever fails to start.
- Separate YouTube and X (Twitter) download pages, each with its own queue.
- X page saves photos and videos: single posts, whole conversations or whole profiles.
- X sign-in for protected accounts, with your browsers' sign-in tried first.

## 1.0.0
- First version: YouTube and 1,800+ sites, playlists and whole channels, Nova theme.
