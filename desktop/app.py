# --> Imports <--
import ast
import base64
import ctypes
import datetime
import email.utils
import hashlib
import http.server
import importlib.util
import json
import logging
import math
import os
import pathlib
import platform
import re
import shutil
import ssl
import struct
import subprocess
import sys
import tempfile
import types
import threading
import time
import traceback
import urllib.parse
import urllib.request
import uuid
import zipfile
import zlib

import webview

# --> Config <--
AppName = "Starfetch"
AppVersion = "1.12.9"
YtDlpZipUrl = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp"
YtDlpReleaseApi = "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest"
DenoUrl = "https://github.com/denoland/deno/releases/latest/download/deno-{}.zip"
DenoTargets = {
	("Windows", "AMD64"): "x86_64-pc-windows-msvc",
	("Windows", "ARM64"): "x86_64-pc-windows-msvc",
	("Linux", "x86_64"): "x86_64-unknown-linux-gnu",
	("Linux", "aarch64"): "aarch64-unknown-linux-gnu",
	("Darwin", "x86_64"): "x86_64-apple-darwin",
	("Darwin", "arm64"): "aarch64-apple-darwin",
}
HistoryLimit = 300
LogLimit = 600

if os.name == "nt":
	DataDir = os.path.join(os.environ.get("APPDATA") or os.path.expanduser("~"), AppName)
else:
	DataDir = os.path.join(os.path.expanduser("~"), ".config", AppName)

SettingsPath = os.path.join(DataDir, "settings.json")
YtDlpZipPath = os.path.join(DataDir, "yt-dlp.zip")
ArchivePath = os.path.join(DataDir, "downloaded.txt")
XCookiePath = os.path.join(DataDir, "x-signin.txt")
XArchivePath = os.path.join(DataDir, "x-downloaded.sqlite3")
GalleryZipPath = os.path.join(DataDir, "gallery-dl.zip")
GalleryPypiUrl = "https://pypi.org/pypi/gallery-dl/json"
SourceDir = os.path.dirname(os.path.abspath(__file__))
BundleDir = getattr(sys, "_MEIPASS", SourceDir)
# --> Note: what was started (launcher.py when run from source), remembered so restarts go back through it
LaunchScript = os.path.abspath(sys.argv[0]) if sys.argv and sys.argv[0] else ""
LauncherNote = os.path.join(DataDir, "launcher-path.txt")
if os.path.basename(LaunchScript).lower() == "launcher.py":
	try:
		os.makedirs(DataDir, exist_ok=True)
		with open(LauncherNote, "w", encoding="utf-8") as Note:
			Note.write(LaunchScript)
	except OSError:
		pass
else:
	try:
		with open(LauncherNote, encoding="utf-8") as Note:
			Remembered = Note.read().strip()

		if os.path.isfile(Remembered):
			LaunchScript = Remembered
	except OSError:
		pass
UiPath = os.path.join(SourceDir, "ui", "index.html")
if not os.path.isfile(UiPath):
	UiPath = os.path.join(BundleDir, "ui", "index.html")

AppDir = os.path.join(DataDir, "app")
UpdateStatePath = os.path.join(AppDir, "state.json")
BootMarkerPath = os.path.join(AppDir, "booting")
LiveRoot = os.path.join(AppDir, "live")
GifKeepDir = os.path.join(DataDir, "made")
ThumbSide = 360
ThumbCache = {}

# --> Note: true when an older Starfetch loads this file to switch to it without restarting
LoadedApp = sys.modules.get("app")
HotLoaded = __name__ == "app" and LoadedApp is not None and getattr(LoadedApp, "__dict__", None) is not globals()
PackagePattern = re.compile(r"^starfetch.*\.zip$", re.I)
# --> Note: new versions are published on GitHub; this small file says which is newest and where to get it
UpdateFeed = "https://raw.githubusercontent.com/edwinthemimic/Starfetch/updates/latest.json"
OnlineUpdates = True
OnlineCheckEvery = 6 * 3600
# --> Note: Starfetch moved from acecriticemail-ai to edwinthemimic on GitHub; links at either address are trusted
UpdateHost = ("https://raw.githubusercontent.com/edwinthemimic/Starfetch/", "https://raw.githubusercontent.com/acecriticemail-ai/Starfetch/")
# --> Note: Starfetch's public signing key; only packages signed with the matching private key (kept offline) are installed
PackageKey = (int("D53C9088CFEC0C9A4C4E7237117150C618524299A33035720566D448C890EF5B1861850226D441A09900CCC268D26EABF4A8506115F39D89CC019A3020C8DC355FEADA2617089A96192622A50B25D06CDC9757115B3C8EFC3BC521A76BAC56FB57280145358ECC2741CF700F22490887AC494C9DE43671842FE9BA920102FD90BC2BC9230A3F184B85C046DA13826D1D688471A3170D24E02B7C7C77893233D1015C48CE9B3D2687613211169B01B119E2A4E9EE7FB96EEC825320F6DE8781E3E1CCB7BF9E357E74A761C3DD7460C3D6162506436650ECBF22BFCAE7713CBD7DFC04DC0A5F155BDB8FBEF981629B447707E506B2C4CE477DA7F0687F75EB7D26FC46FB7AA5EB1EB43AB1CA0CE55530FB8C0A1963BE0CB020E9707AA7FE13E392B4084E425F175492798CF9AD83D8FFB121A1C3AC6F8AC87245BEA4AC51B0E9773727F015134B68D69E91D8B0A186290B9906070BECC12D6CFA31D97BCEA1B8BE880E287BCA065FC83C3D3E405E01B449A5F6EA2D276E7F67660BDDDC8D68D565", 16), 65537)
YtDlpSumsUrl = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/SHA2-256SUMS"
DenoSumsUrl = "https://github.com/denoland/deno/releases/latest/download/deno-{}.zip.sha256sum"
PackageFiles = ("app.py", "CHANGELOG.md", "README.md")
PackageFolders = ("ui/", "assets/")

DefaultSettings = {
	"Folder": os.path.join(os.path.expanduser("~"), "Downloads"),
	"Mode": "Video",
	"Quality": "Best",
	"Container": "mp4",
	"AudioFormat": "mp3",
	"Scope": "Video",
	"ChannelTabs": ["videos", "shorts"],
	"ChannelLimit": "All",
	"ChannelSince": "Any",
	"SkipExisting": True,
	"BrowserFallback": True,
	"XMedia": "All",
	"XScope": "Post",
	"XInclude": ["media"],
	"XLimit": "All",
	"XSince": "Any",
	"XSkip": True,
	"XAccountFolder": True,
	"TtMedia": "All",
	"TtScope": "Post",
	"TtInclude": ["posts"],
	"TtLimit": "All",
	"TtSince": "Any",
	"TtSkip": True,
	"TtAccountFolder": True,
	"TtAudio": False,
	"TtSubtitles": False,
	"IgMedia": "All",
	"IgScope": "Post",
	"IgInclude": ["posts", "reels"],
	"IgLimit": "All",
	"IgSince": "Any",
	"IgSkip": True,
	"IgAccountFolder": True,
	"ChannelFolder": True,
	"Subtitles": False,
	"Thumbnail": True,
	"Template": "Title",
	"PlaylistFolder": True,
	"Cookies": "None",
	"Theme": "Nova",
	"Gif": {},
	"Motion": True,
	"ExportFolder": "",
	"Music": False,
	"AutoUpdate": True,
	"Version": 3,
}

Templates = {
	"Title": "%(title)s.%(ext)s",
	"TitleId": "%(title)s [%(id)s].%(ext)s",
	"UploaderTitle": "%(uploader)s - %(title)s.%(ext)s",
	"DateTitle": "%(upload_date>%Y-%m-%d)s - %(title)s.%(ext)s",
}

SinceDays = {"Week": 7, "Month": 31, "Quarter": 92, "Year": 366}
ChannelTabs = ("videos", "shorts", "streams")
ChannelPattern = re.compile(r"^(https?://(?:www\.|m\.)?youtube\.com/(?:@[^/?#]+|channel/[^/?#]+|c/[^/?#]+|user/[^/?#]+))(?:/[a-z]+)?/?(?:[?#].*)?$", re.I)
HandlePattern = re.compile(r"^@[\w.\-]{2,}$")
MissingTabPattern = re.compile(r"does not have an? \w+ tab", re.I)
XPattern = re.compile(r"^https?://(?:www\.|mobile\.)?(?:twitter|x)\.com/", re.I)
XLoginUrl = "https://x.com/i/flow/login"
SignInPattern = re.compile(r"login page|login required|LoginRequired|AuthRequired|authentication required|account is private|is a private account|Authori[sz]ation|twid' cookie|protected tweet|NSFW tweet|requires authentication|login required|log ?in to|sign ?in to|--cookies|registered users|not authorized|private (?:video|account|post)|confirm your age|age.restricted", re.I)
CookieTroublePattern = re.compile(r"cookie|decrypt|keyring|could not (?:find|copy)", re.I)
XStatusPattern = re.compile(r"^https?://(?:www\.|mobile\.)?(?:twitter|x)\.com/([^/?#]+)/status/(\d+)", re.I)
XProfilePattern = re.compile(r"^https?://(?:www\.|mobile\.)?(?:twitter|x)\.com/([A-Za-z0-9_]{1,15})(?:/(?:media|with_replies|tweets))?/?(?:[?#].*)?$", re.I)
XReserved = {"home", "explore", "i", "search", "notifications", "messages", "settings", "hashtag", "compose", "login"}
XIncludeNames = ("media", "with-replies", "retweets", "avatar")
PhotoExtensions = {".jpg", ".jpeg", ".png", ".webp", ".gif", ".avif"}
BrowserNames = {"firefox": "Firefox", "chrome": "Chrome", "edge": "Edge", "brave": "Brave", "opera": "Opera", "vivaldi": "Vivaldi"}
TabNames = {"videos": "Videos", "shorts": "Shorts", "streams": "Live streams"}

StepNames = {
	"Merger": "Merging video and audio",
	"FFmpegMerger": "Merging video and audio",
	"ExtractAudio": "Converting audio",
	"FFmpegExtractAudio": "Converting audio",
	"VideoConvertor": "Converting video",
	"VideoRemuxer": "Repackaging video",
	"EmbedSubtitle": "Adding subtitles",
	"FFmpegEmbedSubtitle": "Adding subtitles",
	"EmbedThumbnail": "Adding cover art",
	"ThumbnailsConvertor": "Preparing cover art",
	"FFmpegThumbnailsConvertor": "Preparing cover art",
	"FFmpegFixupM3u8": "Fixing up file",
	"FixupM3u8": "Fixing up file",
	"MoveFiles": "Finishing",
	"MoveFilesAfterDownload": "Finishing",
}

# --> Functions <--
def FixStreams():
	# --> Note: a windowed .exe has no console, and yt-dlp still expects somewhere to write
	if sys.stdout is None:
		sys.stdout = open(os.devnull, "w", encoding="utf-8")

	if sys.stderr is None:
		sys.stderr = open(os.devnull, "w", encoding="utf-8")


def ForgetYtDlp():
	for Name in [Name for Name in sys.modules if Name == "yt_dlp" or Name.startswith("yt_dlp.")]:
		del sys.modules[Name]


def ImportYtDlp():
	# --> Note: an updated copy downloaded from GitHub wins over the bundled one
	if os.path.isfile(YtDlpZipPath):
		sys.path.insert(0, YtDlpZipPath)
		try:
			import yt_dlp
			return yt_dlp
		except Exception:
			sys.path.remove(YtDlpZipPath)
			ForgetYtDlp()

	try:
		import yt_dlp
		return yt_dlp
	except Exception:
		return None


def ImportGalleryDl():
	if os.path.isfile(GalleryZipPath):
		sys.path.insert(0, GalleryZipPath)
		try:
			import gallery_dl
			import gallery_dl.job
			return gallery_dl
		except Exception:
			sys.path.remove(GalleryZipPath)
			for Name in [Name for Name in sys.modules if Name == "gallery_dl" or Name.startswith("gallery_dl.")]:
				del sys.modules[Name]

	try:
		import gallery_dl
		import gallery_dl.job
		return gallery_dl
	except Exception:
		return None


def XProfileOf(Url):
	Match = XProfilePattern.match(Url or "")
	if not Match or Match.group(1).lower() in XReserved:
		return None

	return Match.group(1)


def XLabel(Url):
	Match = XStatusPattern.match(Url)
	if Match:
		return f"Post by @{Match.group(1)}"

	Profile = XProfileOf(Url)
	if Profile:
		return f"@{Profile}"

	if "/i/bookmarks" in Url:
		return "Your bookmarks"

	return re.sub(r"^https?://(?:www\.)?", "", Url)[:80]


def EnsureCertificates(Log=None):
	# --> Note: some .exe builds leave out certifi's certificate file; gallery-dl then fails with a bare "No such file or directory"
	try:
		import certifi
		if os.path.isfile(certifi.where()):
			return certifi.where()
	except Exception:
		certifi = None

	if not hasattr(ssl, "enum_certificates"):
		return None

	Pem = os.path.join(DataDir, "ca-bundle.pem")
	Stale = not os.path.isfile(Pem) or time.time() - os.path.getmtime(Pem) > 7 * 86400
	if Stale:
		Blocks = []
		Seen = set()
		ServerAuth = "1.3.6.1.5.5.7.3.1"

		for Store in ("ROOT", "CA"):
			try:
				Entries = ssl.enum_certificates(Store)
			except Exception:
				continue

			for Cert, Encoding, Trust in Entries:
				if Encoding != "x509_asn" or Cert in Seen:
					continue

				if Trust is True or ServerAuth in Trust:
					Seen.add(Cert)
					Blocks.append(ssl.DER_cert_to_PEM_cert(Cert))

		if not Blocks:
			return None

		os.makedirs(DataDir, exist_ok=True)
		with open(Pem, "w", encoding="ascii") as File:
			File.write("".join(Blocks))

	os.environ["REQUESTS_CA_BUNDLE"] = Pem
	try:
		import requests.certs
		import requests.utils
		import requests.adapters
		requests.certs.where = lambda: Pem
		requests.utils.DEFAULT_CA_BUNDLE_PATH = Pem
		requests.adapters.DEFAULT_CA_BUNDLE_PATH = Pem
	except Exception:
		pass

	if certifi:
		certifi.where = lambda: Pem

	if Log:
		Log("The app's certificate file was missing, so Starfetch is using Windows' trusted certificates instead.")

	return Pem


def FindFfmpeg():
	Found = shutil.which("ffmpeg")
	if Found:
		return Found

	Local = os.path.join(DataDir, "ffmpeg.exe" if os.name == "nt" else "ffmpeg")
	if os.path.isfile(Local):
		return Local

	try:
		import imageio_ffmpeg
		return imageio_ffmpeg.get_ffmpeg_exe()
	except Exception:
		return None


def FindJsRuntime():
	# --> Note: yt-dlp needs one of these to solve YouTube's player challenges
	Local = os.path.join(DataDir, "deno.exe" if os.name == "nt" else "deno")
	if os.path.isfile(Local):
		return "deno", Local

	for Name in ("deno", "node", "bun"):
		Found = shutil.which(Name)
		if Found:
			return Name, Found

	return None, None


def DownloadFile(Url, Target, OnProgress=None):
	Request = urllib.request.Request(Url, headers={"User-Agent": AppName})
	Handle, Temp = tempfile.mkstemp(dir=os.path.dirname(Target), suffix=".part")
	try:
		with os.fdopen(Handle, "wb") as File, urllib.request.urlopen(Request, timeout=120) as Response:
			Total = int(Response.headers.get("Content-Length") or 0)
			Done = 0
			if OnProgress:
				OnProgress(Done, Total)

			while True:
				Chunk = Response.read(1024 * 64)
				if not Chunk:
					break

				File.write(Chunk)
				Done += len(Chunk)
				if OnProgress:
					OnProgress(Done, Total)
	except Exception:
		os.remove(Temp)
		raise

	return Temp


def GetFfmpegVersion(Path):
	if not Path:
		return None

	try:
		Flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0
		Output = subprocess.run([Path, "-version"], capture_output=True, text=True, timeout=10, creationflags=Flags).stdout
		Match = re.search(r"ffmpeg version (\S+)", Output)
		return Match.group(1) if Match else "found"
	except Exception:
		return "found"


def LoadSettings():
	Settings = dict(DefaultSettings)
	History = []
	try:
		with open(SettingsPath, "r", encoding="utf-8") as File:
			Saved = json.load(File)

		Stored = Saved.get("Settings", {})
		if "Scope" not in Stored and Stored.get("Playlist"):
			Stored["Scope"] = "Playlist"

		# --> Note: Galaxy was the old default, so move people who never picked a theme onto Nova once
		if Stored.get("Version", 1) < 2:
			if Stored.get("Theme", "Galaxy") == "Galaxy":
				Stored["Theme"] = "Nova"

			Stored["Version"] = 2

		# --> Note: Shorts became part of the default channel tabs in version 3
		if Stored.get("Version", 1) < 3:
			if Stored.get("ChannelTabs", ["videos"]) == ["videos"]:
				Stored["ChannelTabs"] = ["videos", "shorts"]

			Stored["Version"] = 3

		Settings.update({Key: Value for Key, Value in Stored.items() if Key in DefaultSettings})
		History = Saved.get("History", [])
	except Exception:
		pass

	return Settings, History


def SaveSettingsFile(Settings, History):
	os.makedirs(DataDir, exist_ok=True)
	Temp = SettingsPath + ".tmp"
	with open(Temp, "w", encoding="utf-8") as File:
		json.dump({"Settings": Settings, "History": History[:HistoryLimit]}, File, indent=1)

	os.replace(Temp, SettingsPath)


def ReadClipboard():
	if os.name != "nt":
		return ""

	User32 = ctypes.windll.user32
	Kernel32 = ctypes.windll.kernel32
	User32.GetClipboardData.restype = ctypes.c_void_p
	Kernel32.GlobalLock.argtypes = [ctypes.c_void_p]
	Kernel32.GlobalLock.restype = ctypes.c_void_p
	Kernel32.GlobalUnlock.argtypes = [ctypes.c_void_p]
	if not User32.OpenClipboard(None):
		return ""

	try:
		Handle = User32.GetClipboardData(13)
		if not Handle:
			return ""

		Pointer = Kernel32.GlobalLock(Handle)
		if not Pointer:
			return ""

		try:
			return ctypes.wstring_at(Pointer)
		finally:
			Kernel32.GlobalUnlock(Handle)
	finally:
		User32.CloseClipboard()


def OpenPath(Path):
	if os.name == "nt":
		os.startfile(Path)
	elif sys.platform == "darwin":
		subprocess.Popen(["open", Path])
	else:
		subprocess.Popen(["xdg-open", Path])


def RevealPath(Path):
	if os.name == "nt":
		subprocess.Popen(["explorer", "/select,", os.path.normpath(Path)])
	elif sys.platform == "darwin":
		subprocess.Popen(["open", "-R", Path])
	else:
		subprocess.Popen(["xdg-open", os.path.dirname(Path)])


def CleanError(Message):
	Text = re.sub(r"^(?:ERROR|Error):\s*", "", str(Message))
	Text = re.sub(r"^(?:AuthRequired|AuthorizationError|AuthenticationError|AbortExtraction|NotFoundError|HttpError):\s*", "", Text)
	# --> Note: yt-dlp adds "please report this issue…" and the raw cause; neither helps here
	Text = re.split(r";\s*please report this issue|\s*\(caused by ", Text, maxsplit=1, flags=re.I)[0]
	if re.search(r"Unable to connect to proxy|Failed to resolve|getaddrinfo|Name or service not known|No address associated|Temporary failure in name resolution|Network is unreachable|timed out", Text, re.I):
		return "Couldn't reach that site. Check the link and your internet connection"

	return re.sub(r"^\[[^\]]+\]\s*[^\s:]+:\s*", "", Text).strip().rstrip(".")


def NormalizeLink(Url, Kind="Video"):
	Url = re.sub(r"((?:twitter|x|instagram)\.com/)@", r"\1", Url.strip(), flags=re.I)
	# --> Note: both download engines expect www.tiktok.com; share links are often copied as tiktok.com/t/...
	Url = re.sub(r"^(?:https?://)?(?:m\.)?tiktok\.com/", "https://www.tiktok.com/", Url, flags=re.I)
	if HandlePattern.match(Url):
		if Kind == "TikTok":
			return f"https://www.tiktok.com/{Url}"

		if Kind == "Instagram":
			return f"https://www.instagram.com/{Url[1:]}/"

		if Kind == "X":
			return f"https://x.com/{Url[1:]}"

		return f"https://www.youtube.com/{Url}"

	if not re.match(r"^https?://", Url, re.I):
		return "https://" + Url

	return Url


def TabOf(Url):
	Tab = Url.rstrip("/").rsplit("/", 1)[-1].lower()
	return Tab if Tab in ChannelTabs else None


def JoinTabs(Links):
	Names = [TabNames.get(TabOf(Link), "uploads") for Link in Links]
	return Names[0] if len(Names) == 1 else ", ".join(Names[:-1]) + " or " + Names[-1]


def ExpandChannel(Url, Tabs):
	Match = ChannelPattern.match(Url)
	if not Match:
		return [Url]

	# --> Note: a link that already points at a tab (…/@name/shorts) means just that tab
	Explicit = re.search(r"/(videos|shorts|streams)/?(?:[?#]|$)", Url, re.I)
	if Explicit:
		return [f"{Match.group(1)}/{Explicit.group(1).lower()}"]

	Chosen = [Tab for Tab in ChannelTabs if Tab in Tabs] or ["videos"]
	return [f"{Match.group(1)}/{Tab}" for Tab in Chosen]


def IsX(Url):
	return bool(XPattern.match(Url or ""))


def NeedsSignIn(Message):
	return bool(Message and SignInPattern.search(Message))


def InstalledBrowsers():
	Home = os.path.expanduser("~")
	Local = os.environ.get("LOCALAPPDATA") or os.path.join(Home, "AppData", "Local")
	Roaming = os.environ.get("APPDATA") or os.path.join(Home, "AppData", "Roaming")
	if os.name == "nt":
		Places = {
			"firefox": os.path.join(Roaming, "Mozilla", "Firefox", "Profiles"),
			"chrome": os.path.join(Local, "Google", "Chrome", "User Data"),
			"edge": os.path.join(Local, "Microsoft", "Edge", "User Data"),
			"brave": os.path.join(Local, "BraveSoftware", "Brave-Browser", "User Data"),
			"opera": os.path.join(Roaming, "Opera Software", "Opera Stable"),
			"vivaldi": os.path.join(Local, "Vivaldi", "User Data"),
		}
	elif sys.platform == "darwin":
		Support = os.path.join(Home, "Library", "Application Support")
		Places = {
			"firefox": os.path.join(Support, "Firefox"),
			"chrome": os.path.join(Support, "Google", "Chrome"),
			"edge": os.path.join(Support, "Microsoft Edge"),
			"brave": os.path.join(Support, "BraveSoftware"),
		}
	else:
		Places = {
			"firefox": os.path.join(Home, ".mozilla", "firefox"),
			"chrome": os.path.join(Home, ".config", "google-chrome"),
			"edge": os.path.join(Home, ".config", "microsoft-edge"),
			"brave": os.path.join(Home, ".config", "BraveSoftware"),
		}

	# --> Note: Firefox first, it's the one whose sign-in other apps can still read on Windows
	return [Name for Name, Path in Places.items() if os.path.isdir(Path)]


def CookieRows(Cookies, DefaultDomain=".x.com"):
	Rows = []
	for Cookie in Cookies:
		for Morsel in Cookie.values():
			Expires = 0
			try:
				Expires = int(email.utils.parsedate_to_datetime(Morsel["expires"]).timestamp()) if Morsel["expires"] else 0
			except Exception:
				pass

			Rows.append({
				"Name": Morsel.key,
				"Value": Morsel.value,
				"Domain": Morsel["domain"] or DefaultDomain,
				"Path": Morsel["path"] or "/",
				"Secure": bool(Morsel["secure"]),
				"Expires": Expires if Expires > 0 else int(time.time()) + 365 * 86400,
			})

	return Rows


def SaveCookieFile(Rows, Path):
	os.makedirs(os.path.dirname(Path), exist_ok=True)
	Lines = ["# Netscape HTTP Cookie File", f"# Saved by {AppName} when you signed in", ""]
	for Row in Rows:
		Domain = Row["Domain"]
		Sub = "TRUE" if Domain.startswith(".") else "FALSE"
		Lines.append("\t".join([Domain, Sub, Row["Path"], "TRUE" if Row["Secure"] else "FALSE", str(Row["Expires"]), Row["Name"], Row["Value"]]))

	Temp = Path + ".tmp"
	with open(Temp, "w", encoding="utf-8", newline="\n") as File:
		File.write("\n".join(Lines) + "\n")

	if os.name != "nt":
		os.chmod(Temp, 0o600)

	os.replace(Temp, Path)


def ReadUpdateState():
	try:
		with open(UpdateStatePath, "r", encoding="utf-8") as File:
			return json.load(File)
	except Exception:
		return {}


def WriteUpdateState(State):
	os.makedirs(AppDir, exist_ok=True)
	Temp = UpdateStatePath + ".tmp"
	with open(Temp, "w", encoding="utf-8") as File:
		json.dump(State, File, indent=1)

	os.replace(Temp, UpdateStatePath)


def FreshUrl(Window, Fallback):
	# --> Note: Windows' browser ignores loading the page it already shows, so a new query on the address makes it really load
	Base = (getattr(Window, "real_url", None) or "").split("?")[0]
	if Base.startswith("http"):
		return f"{Base}?v={time.time_ns()}"

	return Fallback


def CopyUi(SourceIndex, Target):
	# --> Note: copies a version's screens into the folder the window shows, swapping it in one step
	Temp = Target + ".new"
	shutil.rmtree(Temp, ignore_errors=True)
	shutil.copytree(os.path.dirname(SourceIndex), Temp)
	shutil.rmtree(Target, ignore_errors=True)
	os.replace(Temp, Target)


def PrepareLiveUi(SourceIndex):
	# --> Note: the window always shows this one folder, so a live update only has to swap the files in it
	Mine = str(os.getpid())
	os.makedirs(LiveRoot, exist_ok=True)

	for Name in os.listdir(LiveRoot):
		if Name not in (Mine, Mine + ".new"):
			shutil.rmtree(os.path.join(LiveRoot, Name), ignore_errors=True)

	Target = os.path.join(LiveRoot, Mine)
	CopyUi(SourceIndex, Target)
	return os.path.join(Target, "index.html")


def BadVersions(State):
	Bad = State.get("Bad") or []
	return [Bad] if isinstance(Bad, str) else list(Bad)


def RollBackState(State):
	Bad = sorted(set(BadVersions(State) + [State.get("Version")]) - {None})
	Previous = State.get("Previous")
	if Previous and os.path.isfile(os.path.join(Previous, "app.py")):
		WriteUpdateState({"Active": Previous, "Version": State.get("PreviousVersion"), "Previous": None, "Bad": Bad})
	else:
		WriteUpdateState({"Active": None, "Version": None, "Previous": None, "Bad": Bad})


def DownloadsDir():
	Home = os.path.expanduser("~")
	if os.name == "nt":
		try:
			import winreg
			Key = winreg.OpenKey(winreg.HKEY_CURRENT_USER, r"Software\Microsoft\Windows\CurrentVersion\Explorer\Shell Folders")
			return winreg.QueryValueEx(Key, "{374DE290-123F-4565-9164-39C4925E467B}")[0]
		except Exception:
			pass

	return os.path.join(Home, "Downloads")


def ChangelogSection(Text, Version):
	# --> Note: returns the bullet lines under "## <Version>", or under the first heading if that version isn't listed
	Sections = re.split(r"^##\s+", Text or "", flags=re.M)[1:]
	Chosen = next((Part for Part in Sections if Part.split(None, 1)[0].strip() == Version), Sections[0] if Sections else "")
	return [re.sub(r"^[-*]\s+", "", Line).strip() for Line in Chosen.splitlines()[1:] if re.match(r"^\s*[-*]\s+", Line)][:12]


def ModulesUsed(Source):
	# --> Note: only top-level imports are required; ones inside functions are optional or platform-only
	Names = set()
	for Node in ast.parse(Source).body:
		if isinstance(Node, ast.Import):
			Names.update(Alias.name.split(".")[0] for Alias in Node.names)
		elif isinstance(Node, ast.ImportFrom) and Node.module and not Node.level:
			Names.add(Node.module.split(".")[0])

	return Names


# --> Checking downloads <--
def FileSha256(Path):
	Digest = hashlib.sha256()
	with open(Path, "rb") as File:
		for Chunk in iter(lambda: File.read(1 << 20), b""):
			Digest.update(Chunk)

	return Digest.hexdigest()


def PublishedSha256(SumsUrl, Name=None):
	# --> Note: reads a checksum file published next to a download (yt-dlp's SHA2-256SUMS, Deno's .sha256sum)
	Request = urllib.request.Request(SumsUrl, headers={"User-Agent": AppName})
	with urllib.request.urlopen(Request, timeout=30) as Response:
		Text = Response.read().decode("utf-8", "replace")

	for Line in Text.splitlines():
		Match = re.search(r"\b([0-9a-fA-F]{64})\b", Line)
		Parts = Line.replace("*", " ").split()
		if Match and (Name is None or (Parts and Parts[-1] == Name)):
			return Match.group(1).lower()

	raise ValueError("its published checksum couldn't be found")


def RequireSha256(Path, Wanted):
	if not Wanted or FileSha256(Path) != Wanted.lower():
		os.remove(Path)
		raise ValueError("the download didn't match its published checksum, so it was thrown away")


def PackageSignatureOk(Manifest, Signature):
	# --> Note: RSA (PKCS #1 v1.5, SHA-256) checked by hand, since Python has no built-in signature checking
	Modulus, Exponent = PackageKey
	Size = (Modulus.bit_length() + 7) // 8
	try:
		Raw = base64.b64decode(Signature, validate=True)
	except Exception:
		return False

	if len(Raw) != Size:
		return False

	Block = pow(int.from_bytes(Raw, "big"), Exponent, Modulus).to_bytes(Size, "big")
	Digest = hashlib.sha256(Manifest).digest()
	Info = bytes.fromhex("3031300d060960864801650304020105000420") + Digest
	Expected = b"\x00\x01" + b"\xff" * (Size - len(Info) - 3) + b"\x00" + Info
	# --> Note: compared in a way that takes the same time either way (the update can't rely on modules the built .exe may lack)
	return len(Block) == len(Expected) and sum(A ^ B for A, B in zip(Block, Expected)) == 0


def PackageManifest(Version, Files):
	return json.dumps({"Version": Version, "Files": Files}, sort_keys=True, separators=(",", ":")).encode("utf-8")


def InspectPackage(Path):
	Result = {"Ok": False, "Path": Path, "Name": os.path.basename(Path), "Version": None, "Notes": [], "Error": None, "Missing": []}
	try:
		Result["Modified"] = datetime.datetime.fromtimestamp(os.path.getmtime(Path)).strftime("%b %d, %I:%M %p").replace(" 0", " ")
		with zipfile.ZipFile(Path) as Archive:
			Names = Archive.namelist()
			Entry = next((Name for Name in Names if Name.endswith("app.py") and Name.count("/") <= 1), None)
			if not Entry:
				Result["Error"] = "This zip isn't a Starfetch package (there's no app.py inside)."
				return Result

			Root = Entry[:-len("app.py")]
			if Root + "ui/index.html" not in Names:
				Result["Error"] = "This package is missing its screens (ui/index.html)."
				return Result

			Source = Archive.read(Entry).decode("utf-8")
			Changelog = Archive.read(Root + "CHANGELOG.md").decode("utf-8") if Root + "CHANGELOG.md" in Names else ""
			# --> Note: every file that would be installed must be listed in the signed manifest with the right checksum
			Signed = json.loads(Archive.read(Root + "SIGNATURE").decode("utf-8")) if Root + "SIGNATURE" in Names else None
			Files = {}
			for Member in Archive.infolist():
				Relative = Member.filename[len(Root):] if Member.filename.startswith(Root) else None
				if not Relative or Member.is_dir() or (Relative not in PackageFiles and not Relative.startswith(PackageFolders)):
					continue

				Files[Relative] = hashlib.sha256(Archive.read(Member)).hexdigest()

		Match = re.search(r'^AppVersion\s*=\s*"([^"]+)"', Source, re.M)
		if not Match:
			Result["Error"] = "This package doesn't say which version it is."
			return Result

		Valid = bool(Signed) and Signed.get("Files") == Files and Signed.get("Version") == Match.group(1) and PackageSignatureOk(PackageManifest(Match.group(1), Files), Signed.get("Signature", ""))
		if not Valid:
			Result["Error"] = "This package isn't signed by Starfetch (or was changed after signing), so it won't be installed. Only get Starfetch from its GitHub page."
			return Result

		compile(Source, "app.py", "exec")
		Result["Version"] = Match.group(1)
		Result["Root"] = Root
		Result["Notes"] = ChangelogSection(Changelog, Result["Version"])

		# --> Note: an update can only use parts already inside this .exe; anything new needs Build.bat
		Result["Missing"] = sorted(Name for Name in ModulesUsed(Source) if Name not in sys.builtin_module_names and importlib.util.find_spec(Name) is None)
		if Result["Missing"]:
			Result["Error"] = f"This update needs parts your copy of Starfetch doesn't have yet ({', '.join(Result['Missing'])}). Run Build.bat once with this package instead."
			return Result

		Result["Ok"] = True
	except zipfile.BadZipFile:
		Result["Error"] = "That file isn't a valid zip, it may not have finished downloading."
	except SyntaxError as Error:
		Result["Error"] = f"This package's code is damaged (line {Error.lineno}), so it wasn't installed."
	except Exception as Error:
		Result["Error"] = f"Couldn't read this package: {Error}"

	return Result


def InstallPackageFiles(Path, Info, OnProgress=None):
	# --> Note: unpacks a checked package into its own folder and makes it the version that starts next; used by Starfetch and Starfetch Music
	Target = os.path.join(AppDir, f"{Info['Version']}-{datetime.datetime.now():%Y%m%d%H%M%S}")
	Root = Info["Root"]
	try:
		with zipfile.ZipFile(Path) as Archive:
			Wanted = []
			for Member in Archive.infolist():
				Relative = Member.filename[len(Root):] if Member.filename.startswith(Root) else None
				if not Relative or Member.is_dir() or ".." in Relative.split("/"):
					continue

				if Relative not in PackageFiles and not Relative.startswith(PackageFolders):
					continue

				Wanted.append((Member, Relative))

			Total = sum(Member.file_size for Member, _ in Wanted)
			Done = 0
			for Member, Relative in Wanted:
				Destination = os.path.join(Target, *Relative.split("/"))
				os.makedirs(os.path.dirname(Destination), exist_ok=True)
				with Archive.open(Member) as Source, open(Destination, "wb") as File:
					while True:
						Chunk = Source.read(1024 * 64)
						if not Chunk:
							break

						File.write(Chunk)
						Done += len(Chunk)
						if OnProgress:
							OnProgress(Done, Total)

		State = ReadUpdateState()
		Current = State.get("Active") if os.path.abspath(SourceDir).startswith(os.path.abspath(AppDir)) else None
		WriteUpdateState({
			"Active": Target,
			"Version": Info["Version"],
			"InstalledOn": datetime.datetime.now().strftime("%b %d, %Y"),
			"Previous": Current,
			"PreviousVersion": AppVersion,
			"Bad": [Version for Version in BadVersions(State) if Version != Info["Version"]],
		})
		CleanOldUpdates({Target, Current, State.get("Active")})
	except Exception:
		shutil.rmtree(Target, ignore_errors=True)
		raise

	return Target


def CleanOldUpdates(Keep):
	Keep = {os.path.abspath(Path) for Path in Keep if Path}
	for Name in os.listdir(AppDir):
		Path = os.path.abspath(os.path.join(AppDir, Name))
		if os.path.isdir(Path) and Path not in Keep and Path != os.path.abspath(SourceDir) and Path != os.path.abspath(LiveRoot):
			shutil.rmtree(Path, ignore_errors=True)


def OnlineDir():
	return os.path.join(DataDir, "online")


def FindPackages(Folders):
	Found = []
	for Folder in dict.fromkeys(Folder for Folder in Folders if Folder and os.path.isdir(Folder)):
		try:
			Found += [os.path.join(Folder, Name) for Name in os.listdir(Folder) if PackagePattern.match(Name)]
		except OSError:
			pass

	Found.sort(key=os.path.getmtime, reverse=True)
	return Found[:12]


def CountArchive():
	try:
		with open(ArchivePath, "r", encoding="utf-8") as File:
			return sum(1 for Line in File if Line.strip())
	except OSError:
		return 0


def ParseVersion(Text):
	return tuple(int(Part) for Part in re.findall(r"\d+", Text or "")[:4])


MusicFields = (
	"%(album,playlist_title|)s:%(album)s",
	"%(artist,creator,uploader|)s:%(artist)s",
	"%(track,title|)s:%(title)s",
	"%(track_number,playlist_index|)s:%(track_number)s",
)


def GifCropBox(Crop, Width, Height):
	# --> Note: the quick crop arrives as fractions of the frame (X, Y, W, H from 0 to 1) and becomes whole pixels here
	if not isinstance(Crop, dict):
		return None

	try:
		X, Y, W, H = (min(1.0, max(0.0, float(Crop.get(Key, Default)))) for Key, Default in (("X", 0), ("Y", 0), ("W", 1), ("H", 1)))
	except (TypeError, ValueError):
		return None

	if X <= 0.001 and Y <= 0.001 and W >= 0.999 and H >= 0.999:
		return None

	Cw = max(2, min(Width, round(W * Width)))
	Ch = max(2, min(Height, round(H * Height)))
	Cx = max(0, min(Width - Cw, round(X * Width)))
	Cy = max(0, min(Height - Ch, round(Y * Height)))
	return Cw, Ch, Cx, Cy


def BuildOptions(YtDlp, Choice, FfmpegPath, JsRuntime, Logger, Hooks):
	Scope = Choice["Scope"]
	Options = {
		"logger": Logger,
		"noprogress": True,
		"windowsfilenames": True,
		"noplaylist": Scope == "Video",
		"ignoreerrors": "only_download" if Scope != "Video" else False,
		"progress_hooks": [Hooks["Progress"]],
		"postprocessor_hooks": [Hooks["Step"]],
		"post_hooks": [Hooks["Saved"]],
		"postprocessors": [],
		"retries": 5,
		"fragment_retries": 5,
		"concurrent_fragment_downloads": 4,
	}

	Template = Templates.get(Choice["Template"], Templates["Title"])
	if Scope == "Video":
		# --> Note: a bare playlist or channel link would otherwise grab everything in it
		Options["playlist_items"] = "1"
	elif Scope == "Playlist" and Choice["PlaylistFolder"]:
		Template = os.path.join("%(playlist_title|)s", Template)
	elif Scope == "Channel":
		if Choice["ChannelFolder"]:
			Template = os.path.join("%(channel,uploader,playlist_uploader|Channel)s", Template)

		if Choice["ChannelLimit"] != "All":
			Options["playlist_items"] = f"1:{int(Choice['ChannelLimit'])}"

		Days = SinceDays.get(Choice["ChannelSince"])
		if Days:
			Cutoff = (datetime.date.today() - datetime.timedelta(days=Days)).strftime("%Y%m%d")
			Options["match_filter"] = YtDlp.utils.match_filter_func(None, [f"upload_date >=? {Cutoff}"])

		if Choice["SkipExisting"]:
			Options["download_archive"] = ArchivePath

	if Choice.get("Subfolder"):
		Template = os.path.join(Choice["Subfolder"], Template)

	Options["outtmpl"] = os.path.join(Choice["Folder"], Template)
	if FfmpegPath:
		Options["ffmpeg_location"] = FfmpegPath

	if JsRuntime[0]:
		Options["js_runtimes"] = {JsRuntime[0]: {"path": JsRuntime[1]}}

	if Choice["Cookies"] and Choice["Cookies"] != "None":
		Options["cookiesfrombrowser"] = (Choice["Cookies"].lower(),)

	if Choice["Mode"] == "Audio":
		Options["format"] = "ba/b"
		if FfmpegPath:
			Options["postprocessors"].append({"key": "FFmpegExtractAudio", "preferredcodec": Choice["AudioFormat"], "preferredquality": "0"})
	else:
		Quality = Choice["Quality"]
		Limit = "" if Quality == "Best" else f"[height<={Quality.rstrip('p')}]"
		Container = Choice["Container"]
		if FfmpegPath:
			Options["format"] = f"bv*{Limit}+ba/b{Limit}/bv*+ba/b"
			Options["merge_output_format"] = Container
			if Container == "mp4":
				Options["format_sort"] = ["res", "vcodec:h264", "acodec:m4a"]
			elif Container == "webm":
				Options["format_sort"] = ["res", "vcodec:vp9", "acodec:opus"]
		else:
			Options["format"] = f"b{Limit}/b"

	if Choice["Subtitles"]:
		Options["writesubtitles"] = True
		Options["subtitleslangs"] = ["en.*", "en"]
		if FfmpegPath and Choice["Mode"] == "Video":
			Options["postprocessors"].append({"key": "FFmpegEmbedSubtitle", "already_have_subtitle": False})

	if Choice.get("Music") and FfmpegPath:
		# --> Note: songs get album, artist and track number tags, so music players group them into albums
		Parser = YtDlp.postprocessor.metadataparser
		Actions = [Parser.MetadataFromFieldPP.to_action(Field) for Field in MusicFields]
		Actions.append((Parser.MetadataParserPP.Actions.REPLACE, "artist", r"\s*-\s*Topic$", ""))
		Actions.append((Parser.MetadataParserPP.Actions.REPLACE, "album", r"^Album\s*[-–:]\s*", ""))
		Options["postprocessors"].append({"key": "MetadataParser", "actions": Actions, "when": "pre_process"})
		Options["postprocessors"].append({"key": "FFmpegMetadata", "add_metadata": True})
		# --> Note: no playlist-wide cover or info file next to the songs, so music apps can't mistake the playlist's picture for an album cover
		Options["allow_playlist_files"] = False

	ThumbnailFits = (Choice["Mode"] == "Video" and Choice["Container"] in ("mp4", "mkv")) or (Choice["Mode"] == "Audio" and Choice["AudioFormat"] in ("mp3", "m4a"))
	if Choice["Thumbnail"] and FfmpegPath and ThumbnailFits:
		Options["writethumbnail"] = True
		Options["postprocessors"].append({"key": "FFmpegThumbnailsConvertor", "format": "jpg", "when": "before_dl"})
		Options["postprocessors"].append({"key": "EmbedThumbnail", "already_have_thumbnail": False})

	return Options


def ParseCookieText(Text, MainName):
	# --> Note: accepts a cookies.txt file, a Cookie-Editor/EditThisCookie JSON export, "a=b; c=d", or just the token itself
	# --> Note: rows with no domain (the last two kinds) get Domain None, so they only count for the site being pasted into
	Text = (Text or "").strip().strip('"').strip("'")
	Later = int(time.time()) + 365 * 86400
	Rows = []

	def Add(Name, Value, Domain=None, Path="/", Secure=True, Expires=0):
		Name, Value = str(Name).strip(), str(Value).strip()
		if Name and Value:
			Rows.append({"Name": Name, "Value": Value, "Domain": Domain or None, "Path": Path or "/", "Secure": bool(Secure), "Expires": int(Expires) if Expires and int(Expires) > time.time() else Later})

	if Text.startswith("[") or Text.startswith("{"):
		try:
			Data = json.loads(Text)
			for Item in Data if isinstance(Data, list) else Data.get("cookies", [Data]):
				Add(Item.get("name", ""), Item.get("value", ""), Item.get("domain"), Item.get("path", "/"), Item.get("secure", True), Item.get("expirationDate") or Item.get("expires") or 0)

			return Rows
		except (ValueError, AttributeError, TypeError):
			Rows = []

	Lines = [Line for Line in Text.splitlines() if Line.strip()]
	if any(Line.count("\t") >= 6 for Line in Lines):
		for Line in Lines:
			Parts = Line.strip().split("\t")
			if len(Parts) < 7 or (Line.startswith("#") and not Line.startswith("#HttpOnly_")):
				continue

			Domain = Parts[0].replace("#HttpOnly_", "")
			Add(Parts[5], Parts[6], Domain, Parts[2], Parts[3].upper() == "TRUE", Parts[4] if Parts[4].isdigit() else 0)

		return Rows

	if "=" in Text:
		for Part in re.split(r"[;\n]", Text):
			Name, Sep, Value = Part.strip().partition("=")
			if Sep:
				Add(re.sub(r"^(?:Cookie|cookie):\s*", "", Name), Value)

		return Rows

	# --> Note: real tokens are long (X's is 40 characters), so a stray word isn't taken as one
	if len(Text) >= 20 and re.fullmatch(r"[\w%:.\-]+", Text):
		Add(MainName, Text)

	return Rows


# --> Sites that save photos and videos through gallery-dl <--
GallerySites = {
	"X": {
		"Name": "X", "Section": "twitter", "Prefix": "X", "Cookie": XCookiePath, "Archive": XArchivePath,
		"Login": XLoginUrl, "Needs": {"auth_token", "ct0"}, "Folder": "{user[name]}", "Why": "whole profiles, protected accounts and sensitive posts",
		"File": "{author[name]}{date:? //%Y-%m-%d} {tweet_id}_{num}.{extension}",
		"Include": {"media": ["media"], "with-replies": ["with-replies"], "retweets": ["timeline"], "avatar": ["avatar", "background"]},
	},
	"TikTok": {
		"Name": "TikTok", "Section": "tiktok", "Prefix": "Tt", "Cookie": os.path.join(DataDir, "tiktok-signin.txt"), "Archive": os.path.join(DataDir, "tiktok-downloaded.sqlite3"),
		"Login": "https://www.tiktok.com/login", "Needs": {"sessionid"}, "Folder": "{user}", "Why": "private accounts, liked videos and age-restricted posts",
		"File": "{user}{date:? //%Y-%m-%d} {id}_{num}.{extension}",
		"Include": {"posts": ["posts"], "reposts": ["reposts"], "stories": ["stories"], "likes": ["likes"], "avatar": ["avatar"]},
	},
	"Instagram": {
		"Name": "Instagram", "Section": "instagram", "Prefix": "Ig", "Cookie": os.path.join(DataDir, "instagram-signin.txt"), "Archive": os.path.join(DataDir, "instagram-downloaded.sqlite3"),
		"Login": "https://www.instagram.com/accounts/login/", "Needs": {"sessionid"}, "Folder": "{username}", "Why": "Instagram shows almost nothing to signed-out visitors, including profiles, stories and most posts",
		"File": "{username}{date:? //%Y-%m-%d} {shortcode}_{num}.{extension}",
		"Include": {"posts": ["posts"], "reels": ["reels"], "stories": ["stories"], "highlights": ["highlights"], "tagged": ["tagged"], "avatar": ["avatar"]},
	},
}
SignInHosts = {"X": ("x.com", "twitter.com"), "TikTok": ("tiktok.com",), "Instagram": ("instagram.com",)}
SignInMain = {"X": "auth_token", "TikTok": "sessionid", "Instagram": "sessionid"}
SitePatterns = {
	"X": re.compile(r"^https?://(?:www\.|mobile\.)?(?:twitter|x)\.com/", re.I),
	"TikTok": re.compile(r"^https?://(?:(?:www|m|vm|vt)\.)?tiktok\.com/", re.I),
	"Instagram": re.compile(r"^https?://(?:www\.)?instagram\.com/", re.I),
}


def SiteOf(Url):
	return next((Kind for Kind, Pattern in SitePatterns.items() if Pattern.match(Url or "")), None)


def SiteLabel(Url, Kind):
	if Kind == "X":
		return XLabel(Url)

	if Kind == "TikTok":
		Match = re.search(r"tiktok\.com/@([\w.\-]+)/(?:video|photo)/", Url, re.I)
		if Match:
			return f"Post by @{Match.group(1)}"

		Match = re.search(r"tiktok\.com/@([\w.\-]+)", Url, re.I)
		if Match:
			return f"@{Match.group(1)}"

	if Kind == "Instagram":
		Match = re.search(r"instagram\.com/(?:[\w.]+/)?(p|reel|reels|tv)/([\w-]+)", Url, re.I)
		if Match:
			return "Instagram Reel" if Match.group(1).lower().startswith("reel") else "Instagram post"

		Match = re.search(r"instagram\.com/stories/([\w.]+)", Url, re.I)
		if Match:
			return f"@{Match.group(1)}'s stories"

		Match = re.search(r"instagram\.com/([\w.]+)/?", Url, re.I)
		if Match:
			return f"@{Match.group(1)}"

	return re.sub(r"^https?://(?:www\.)?", "", Url)[:80]


# --> GIF maker <--
GifWorkDir = os.path.join(DataDir, "gif-work")
GifMaxSide = 1920
VideoWorkDir = os.path.join(DataDir, "video-work")
VideoProxySide = 854
# --> Note: these set how the result should be, so doing one again right after replaces the last one instead of piling on
EditReplaceTools = {"Resize", "Speed", "Effects", "Optimize"}
VideoReplaceTools = {"Resize", "Speed", "Effects", "Fade", "Audio", "AudioShift"}
AudioExtensions = {".mp3", ".m4a", ".aac", ".wav", ".flac", ".ogg", ".opus", ".wma", ".aiff", ".aif"}
VideoQualities = {"High": (18, "medium"), "Balanced": (23, "veryfast"), "Small": (28, "veryfast")}
GifImageExtensions = {".gif", ".jpg", ".jpeg", ".jfif", ".png", ".apng", ".webp", ".bmp", ".avif", ".tif", ".tiff", ".jxl", ".heic", ".heif"}
GifVideoExtensions = {".mp4", ".m4v", ".mov", ".webm", ".mkv", ".avi", ".wmv", ".flv", ".mpg", ".mpeg", ".3gp", ".ts", ".mts", ".m2ts", ".ogv"}
GifVideoSeconds = 60
GifDither = {"Floyd": "floyd_steinberg", "Bayer": "bayer:bayer_scale=3", "None": "none"}
GifCrop = {"Center": ("(iw-ow)/2", "(ih-oh)/2"), "TopLeft": ("0", "0"), "TopRight": ("iw-ow", "0"), "BottomLeft": ("0", "ih-oh"), "BottomRight": ("iw-ow", "ih-oh")}
GifPad = {"Center": ("(ow-iw)/2", "(oh-ih)/2"), "TopLeft": ("0", "0"), "TopRight": ("ow-iw", "0"), "BottomLeft": ("0", "oh-ih"), "BottomRight": ("ow-iw", "oh-ih")}
ShowInfoPattern = re.compile(r"\bn:\s*(\d+)\b.*?\bpts_time:\s*([-\d.]+).*?\bs:(\d+)x(\d+)")


def NaturalKey(Text):
	return [int(Part) if Part.isdigit() else Part.lower() for Part in re.split(r"(\d+)", Text)]


def RunFfmpeg(Ffmpeg, Args, Timeout=600):
	Flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0
	Result = subprocess.run([Ffmpeg, "-hide_banner", "-nostdin", *Args], capture_output=True, text=True, errors="replace", timeout=Timeout, creationflags=Flags)
	if Result.returncode:
		Lines = [Line for Line in Result.stderr.strip().splitlines() if Line.strip()]
		raise RuntimeError(Lines[-1] if Lines else f"ffmpeg stopped with code {Result.returncode}")

	return Result


def RunFfmpegProgress(Ffmpeg, Args, Duration, OnPercent=None):
	# --> Note: like RunFfmpeg, but reads ffmpeg's progress lines so long renders can show a percentage
	Flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0
	with tempfile.TemporaryFile() as Errors:
		Process = subprocess.Popen([Ffmpeg, "-hide_banner", "-nostdin", "-progress", "pipe:1", "-nostats", *Args], stdout=subprocess.PIPE, stderr=Errors, text=True, errors="replace", creationflags=Flags)
		for Line in Process.stdout:
			if OnPercent and Line.startswith("out_time_us=") and Duration:
				Value = Line.split("=", 1)[1].strip()
				if Value.isdigit():
					OnPercent(min(99.0, int(Value) / 1e6 / Duration * 100))

		Process.wait()
		Errors.seek(0)
		Text = Errors.read().decode("utf-8", "replace")
		if Process.returncode:
			Lines = [Line for Line in Text.strip().splitlines() if Line.strip()]
			raise RuntimeError(Lines[-1] if Lines else f"ffmpeg stopped with code {Process.returncode}")

		return types.SimpleNamespace(stderr=Text, returncode=0)


def ProbeVideo(Ffmpeg, Path):
	Flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0
	Text = subprocess.run([Ffmpeg, "-hide_banner", "-nostdin", "-i", Path], capture_output=True, text=True, errors="replace", creationflags=Flags).stderr
	Line = re.search(r"Stream #\S+.*?Video: .*", Text)
	if not Line:
		raise RuntimeError("that file has no video in it")

	Size = re.search(r"[ ,](\d{2,5})x(\d{2,5})[ ,\[]", Line.group(0) + " ")
	if not Size:
		raise RuntimeError("couldn't read the video's size")

	Width, Height = int(Size.group(1)), int(Size.group(2))
	Rotation = re.search(r"rotation of (-?[\d.]+) degrees", Text) or re.search(r"rotate\s*:\s*(-?\d+)", Text)
	# --> Note: phone videos are often stored sideways with a rotation tag; ffmpeg turns them upright, so swap the size to match
	if Rotation and round(abs(float(Rotation.group(1)))) % 180 == 90:
		Width, Height = Height, Width

	Duration = re.search(r"Duration: (\d+):(\d+):([\d.]+)", Text)
	Seconds = int(Duration.group(1)) * 3600 + int(Duration.group(2)) * 60 + float(Duration.group(3)) if Duration else 0
	Fps = re.search(r"([\d.]+) fps", Line.group(0)) or re.search(r"([\d.]+) tbr", Line.group(0))
	return {"Width": Width, "Height": Height, "Duration": Seconds, "Fps": float(Fps.group(1)) if Fps else 30.0, "Audio": re.search(r"Stream #\S+.*?Audio:", Text) is not None}


def Atempo(Factor):
	# --> Note: one atempo step only goes from 0.5x to 2x, so bigger changes are chained
	Parts = []
	while Factor > 2:
		Parts.append(2.0)
		Factor /= 2

	while Factor < 0.5:
		Parts.append(0.5)
		Factor /= 0.5

	Parts.append(Factor)
	return ",".join(f"atempo={Part:.5f}" for Part in Parts)


def Even(Value):
	return max(2, int(round(float(Value) / 2)) * 2)


def EffectParts(O):
	Parts = []
	Brightness = float(O.get("Brightness") or 0) / 100
	Contrast = 1 + float(O.get("Contrast") or 0) / 100
	Saturation = 1 + float(O.get("Saturation") or 0) / 100
	if Brightness or Contrast != 1 or Saturation != 1:
		Parts.append(f"eq=brightness={Brightness:.3f}:contrast={max(0, Contrast):.3f}:saturation={max(0, Saturation):.3f}")

	if float(O.get("Hue") or 0):
		Parts.append(f"hue=h={float(O['Hue']):.1f}")

	if O.get("Grayscale"):
		Parts.append("hue=s=0")

	if O.get("Sepia"):
		Parts.append("colorchannelmixer=.393:.769:.189:0:.349:.686:.168:0:.272:.534:.131")

	if O.get("Invert"):
		Parts.append("negate")

	if float(O.get("Blur") or 0) > 0:
		Parts.append(f"gblur=sigma={float(O['Blur']):.2f}")

	if float(O.get("Sharpen") or 0) > 0:
		Parts.append(f"unsharp=5:5:{min(5.0, float(O['Sharpen'])):.2f}")

	return Parts


def TextFilter(O, TextFile, DefaultFont):
	Size = max(6, int(O.get("Size") or 48))
	Places = {"Top": ("(w-text_w)/2", "h*0.05"), "Center": ("(w-text_w)/2", "(h-text_h)/2"), "Bottom": ("(w-text_w)/2", "h-text_h-h*0.05")}
	X, Y = Places.get(O.get("Place"), (str(int(float(O.get("X") or 0))), str(int(float(O.get("Y") or 0)))))
	Font = O.get("Font") or DefaultFont
	Border = max(0, int(O.get("Outline") or 0))
	Draw = f"drawtext=textfile='{FilterPath(TextFile)}':fontsize={Size}:fontcolor={O.get('Color') or '#ffffff'}:x={X}:y={Y}:line_spacing={Size // 6}"
	if Font:
		Draw += f":fontfile='{FilterPath(Font)}'"

	if Border:
		Draw += f":borderw={Border}:bordercolor={O.get('OutlineColor') or '#000000'}"

	return Draw


# --> Media server: lets the page's video player stream and seek local files <--
class MediaHandler(http.server.BaseHTTPRequestHandler):
	Files = {}

	def log_message(self, *Args):
		pass

	def do_GET(self):
		# --> Note: refuses requests that arrive under another host name (a web page trying a DNS rebinding trick)
		Host = (self.headers.get("Host") or "").split(":")[0]
		if Host not in ("127.0.0.1", "localhost"):
			self.send_error(403)
			return

		Token = urllib.parse.unquote(self.path.split("?")[0]).strip("/").split("/")[0]
		Path = MediaHandler.Files.get(Token)
		if not Path or not os.path.isfile(Path):
			self.send_error(404)
			return

		Size = os.path.getsize(Path)
		Start, End = 0, Size - 1
		Asked = re.match(r"bytes=(\d*)-(\d*)", self.headers.get("Range") or "")
		if Asked and (Asked.group(1) or Asked.group(2)):
			if Asked.group(1):
				Start = int(Asked.group(1))
				End = min(int(Asked.group(2)), Size - 1) if Asked.group(2) else Size - 1
			else:
				Start = max(0, Size - int(Asked.group(2)))

			if Start > End or Start >= Size:
				self.send_error(416)
				return

			self.send_response(206)
			self.send_header("Content-Range", f"bytes {Start}-{End}/{Size}")
		else:
			self.send_response(200)

		Kind = {".mp4": "video/mp4", ".webm": "video/webm", ".mov": "video/quicktime", ".gif": "image/gif", ".mp3": "audio/mpeg"}.get(os.path.splitext(Path)[1].lower(), "application/octet-stream")
		self.send_header("Content-Type", Kind)
		self.send_header("Accept-Ranges", "bytes")
		self.send_header("Content-Length", str(End - Start + 1))
		self.send_header("Cache-Control", "no-store")
		self.end_headers()
		try:
			with open(Path, "rb") as File:
				File.seek(Start)
				Left = End - Start + 1
				while Left > 0:
					Chunk = File.read(min(Left, 1024 * 256))
					if not Chunk:
						break

					self.wfile.write(Chunk)
					Left -= len(Chunk)
		except (ConnectionError, OSError):
			pass


MediaServer = {"Port": None}


def MediaUrl(Path):
	if not MediaServer["Port"]:
		Server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), MediaHandler)
		Server.daemon_threads = True
		threading.Thread(target=Server.serve_forever, daemon=True).start()
		MediaServer["Port"] = Server.server_address[1]

	# --> Note: a random link per file, so nothing else on the computer (or a web page) can guess a file's address
	Token = next((Key for Key, Known in MediaHandler.Files.items() if Known == Path), None) or base64.urlsafe_b64encode(os.urandom(18)).decode("ascii")
	MediaHandler.Files[Token] = Path
	return f"http://127.0.0.1:{MediaServer['Port']}/{Token}/{urllib.parse.quote(os.path.basename(Path))}"


# --> Animated WebP: ffmpeg can't read these, so each frame is pulled out as a still WebP (which it can read) and rebuilt <--
def WebpChunks(Data, Start, End):
	Position = Start
	while Position + 8 <= End:
		Kind = bytes(Data[Position:Position + 4])
		Size = int.from_bytes(Data[Position + 4:Position + 8], "little")
		yield Kind, Data[Position + 8:Position + 8 + Size]
		Position += 8 + Size + (Size & 1)


def WebpChunk(Kind, Body):
	return Kind + len(Body).to_bytes(4, "little") + Body + (b"\x00" if len(Body) & 1 else b"")


def IsAnimatedWebp(Path):
	try:
		with open(Path, "rb") as File:
			Head = File.read(30)
	except OSError:
		return False

	return Head[:4] == b"RIFF" and Head[8:12] == b"WEBP" and Head[12:16] == b"VP8X" and bool(Head[20] & 0x02)


def UnpackWebp(Ffmpeg, Source, Folder, OnPercent=None):
	# --> Note: returns full-canvas PNG frames and each frame's delay in 1/100 s, with WebP's placement, blending and disposal applied
	Data = open(Source, "rb").read()
	Width = Height = 0
	Frames = []
	for Kind, Body in WebpChunks(Data, 12, len(Data)):
		if Kind == b"VP8X":
			Width = int.from_bytes(Body[4:7], "little") + 1
			Height = int.from_bytes(Body[7:10], "little") + 1
		elif Kind == b"ANMF":
			Frame = {
				"X": int.from_bytes(Body[0:3], "little") * 2,
				"Y": int.from_bytes(Body[3:6], "little") * 2,
				"W": int.from_bytes(Body[6:9], "little") + 1,
				"H": int.from_bytes(Body[9:12], "little") + 1,
				"Ms": int.from_bytes(Body[12:15], "little"),
				"NoBlend": bool(Body[15] & 0x02),
				"Dispose": bool(Body[15] & 0x01),
				"Parts": list(WebpChunks(Body, 16, len(Body))),
			}
			Frames.append(Frame)

	if not Frames or not Width:
		raise RuntimeError("couldn't read the frames of that WebP")

	os.makedirs(Folder, exist_ok=True)
	Canvas = os.path.join(Folder, "canvas.png")
	RunFfmpeg(Ffmpeg, ["-f", "lavfi", "-i", f"color=black@0:s={Width}x{Height},format=rgba", "-frames:v", "1", "-y", Canvas])
	Out = []
	Clear = None
	for Index, Frame in enumerate(Frames):
		# --> Note: a still WebP of just this frame: lossy pictures carry their transparency in a separate ALPH chunk
		Parts = dict(Frame["Parts"])
		if b"VP8L" in Parts:
			Still = WebpChunk(b"VP8L", Parts[b"VP8L"])
		elif b"ALPH" in Parts:
			Header = bytes([0x10, 0, 0, 0]) + (Frame["W"] - 1).to_bytes(3, "little") + (Frame["H"] - 1).to_bytes(3, "little")
			Still = WebpChunk(b"VP8X", Header) + WebpChunk(b"ALPH", Parts[b"ALPH"]) + WebpChunk(b"VP8 ", Parts.get(b"VP8 ", b""))
		else:
			Still = WebpChunk(b"VP8 ", Parts.get(b"VP8 ", b""))

		Piece = os.path.join(Folder, f"piece{Index:05d}.webp")
		with open(Piece, "wb") as File:
			File.write(b"RIFF" + (len(Still) + 4).to_bytes(4, "little") + b"WEBP" + Still)

		Boxes = [Box for Box in (Clear, (Frame["X"], Frame["Y"], Frame["W"], Frame["H"]) if Frame["NoBlend"] else None) if Box]
		Wipe = "".join(f",drawbox=x={X}:y={Y}:w={W}:h={H}:color=black@0:t=fill:replace=1" for X, Y, W, H in Boxes)
		Result = os.path.join(Folder, f"frame{Index:05d}.png")
		RunFfmpeg(Ffmpeg, ["-i", Canvas, "-i", Piece, "-filter_complex", f"[0:v]format=rgba{Wipe}[c];[1:v]format=rgba[f];[c][f]overlay={Frame['X']}:{Frame['Y']}:format=auto,format=rgba", "-frames:v", "1", "-y", Result])
		Canvas = Result
		Clear = (Frame["X"], Frame["Y"], Frame["W"], Frame["H"]) if Frame["Dispose"] else None
		Out.append((Result, max(2, round((Frame["Ms"] or 100) / 10))))
		if OnPercent:
			OnPercent((Index + 1) / len(Frames) * 100)

	return Out, Width, Height


def ImportImage(Ffmpeg, Source, Folder, Video=None, OnPercent=None):
	# --> Note: one ffmpeg run splits animations (or samples a video) into frames, caps the size and makes thumbnails
	Batch = uuid.uuid4().hex[:8]
	Target = os.path.join(Folder, Batch)
	os.makedirs(Target, exist_ok=True)
	Before = []
	if Video:
		Side = Video["Width"] or GifMaxSide
		Head = f"fps={Video['Fps']},scale=w='min(iw,{Side})':h=-2:flags=lanczos,"
		Before = (["-ss", f"{Video['Start']:.2f}"] if Video.get("Start") else []) + ["-t", str(GifVideoSeconds), "-an"]
	else:
		Head = f"scale=w='min(iw,{GifMaxSide})':h='min(ih,{GifMaxSide})':force_original_aspect_ratio=decrease,"

	Kind, Codec, Side = ThumbOutput(Ffmpeg)
	Unpacked = None
	Input = ["-i", Source]
	if not Video and IsAnimatedWebp(Source):
		Unpacked, _, _ = UnpackWebp(Ffmpeg, Source, os.path.join(Target, "webp"), OnPercent)
		Input = ["-framerate", "100", "-start_number", "0", "-i", os.path.join(Target, "webp", "frame%05d.png")]

	Graph = f"[0:v]{Head}format=rgba,showinfo,split[f][t];[t]{ThumbScale(Side)}[th]"
	Seconds = None
	if Video and OnPercent:
		try:
			Seconds = max(0.5, min(GifVideoSeconds, ProbeVideo(Ffmpeg, Source)["Duration"] - (Video.get("Start") or 0)))
		except Exception:
			Seconds = None

	Run = (lambda Args: RunFfmpegProgress(Ffmpeg, Args, Seconds, OnPercent)) if Seconds else (lambda Args: RunFfmpeg(Ffmpeg, Args))
	Result = Run([*Before, *Input, "-filter_complex", Graph, "-map", "[f]", "-fps_mode", "passthrough", os.path.join(Target, "f%05d.png"), "-map", "[th]", "-fps_mode", "passthrough", *Codec, os.path.join(Target, f"t%05d.{Kind}")])
	Infos = [(int(Match.group(1)), float(Match.group(2)), int(Match.group(3)), int(Match.group(4))) for Match in ShowInfoPattern.finditer(Result.stderr)]
	Duration = re.search(r"Duration: (\d+):(\d+):([\d.]+)", Result.stderr)
	Total = int(Duration.group(1)) * 3600 + int(Duration.group(2)) * 60 + float(Duration.group(3)) if Duration else None
	Name = os.path.basename(Source)
	Frames = []
	if Video:
		Native = re.search(r"Video:.*?([\d.]+) fps", Result.stderr)
		Video["Native"] = float(Native.group(1)) if Native else None

	for Index, (Number, Time, Width, Height) in enumerate(Infos):
		Path = os.path.join(Target, f"f{Number + 1:05d}.png")
		if not os.path.isfile(Path):
			continue

		Delay = None
		if Unpacked:
			Delay = Unpacked[Index][1] if Index < len(Unpacked) else 10
		elif Video:
			# --> Note: times are in 1/100 s, so spread the rounding (30 fps = 3, 4, 3 ...) to keep the real speed
			Delay = max(2, round((Index + 1) * 100 / Video["Fps"]) - round(Index * 100 / Video["Fps"]))
		elif len(Infos) > 1:
			Next = Infos[Index + 1][1] if Index + 1 < len(Infos) else Total
			Delay = max(2, round((Next - Time) * 100)) if Next and Next > Time else None

		Frames.append({
			"Id": f"{Batch}-{Number}",
			"Name": Name if len(Infos) == 1 else f"{Name} #{Number + 1}",
			"Path": Path,
			"Thumb": os.path.join(Target, f"t{Number + 1:05d}.{Kind}"),
			"Width": Width,
			"Height": Height,
			"Delay": Delay,
		})

	if not Frames:
		raise RuntimeError("no frames came out of it")

	if Unpacked:
		shutil.rmtree(os.path.join(Target, "webp"), ignore_errors=True)
		Total = sum(Delay for _, Delay in Unpacked) / 100

	return Frames, Total


def PatchGif(Path, Delays, Disposal=None):
	# --> Note: walks the GIF blocks and writes each frame's exact delay (and disposal); ffmpeg rounds delays and can't set disposal
	Data = bytearray(open(Path, "rb").read())
	Position = 13
	Frame = 0
	if Data[10] & 0x80:
		Position += 3 * (2 << (Data[10] & 0x07))

	def SkipBlocks(At):
		while Data[At]:
			At += Data[At] + 1

		return At + 1

	while Position < len(Data):
		Kind = Data[Position]
		if Kind == 0x21 and Data[Position + 1] == 0xF9:
			if Frame < len(Delays):
				Data[Position + 4] = Delays[Frame] & 0xFF
				Data[Position + 5] = (Delays[Frame] >> 8) & 0xFF

			if Disposal is not None:
				Data[Position + 3] = (Data[Position + 3] & ~0x1C) | (Disposal << 2)

			Frame += 1
			Position = SkipBlocks(Position + 2)
		elif Kind == 0x21:
			Position = SkipBlocks(Position + 2)
		elif Kind == 0x2C:
			Packed = Data[Position + 9]
			Position += 10
			if Packed & 0x80:
				Position += 3 * (2 << (Packed & 0x07))

			Position = SkipBlocks(Position + 1)
		else:
			break

	if Frame != len(Delays):
		raise RuntimeError(f"expected {len(Delays)} frames in the GIF but found {Frame}")

	with open(Path, "wb") as File:
		File.write(Data)


def ImageSize(Ffmpeg, Path):
	Result = subprocess.run([Ffmpeg, "-hide_banner", "-i", Path], capture_output=True, text=True, errors="replace", creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0)
	Match = re.search(r"Video:.*?(\d{2,5})x(\d{2,5})", Result.stderr)
	return (int(Match.group(1)), int(Match.group(2))) if Match else (None, None)


def EncodeGif(Ffmpeg, Pattern, Delays, Output, Colors=256, Dither="Floyd", Plays=0, FrameColors=False, NoStack=False, OnPercent=None):
	# --> Note: one GIF frame per numbered PNG, then each frame's exact delay is written into the file
	Colors = max(2, min(256, int(Colors or 256)))
	Graph = f"[0:v]split[a][b];[a]palettegen=max_colors={Colors}:reserve_transparent=1:stats_mode={'single' if FrameColors else 'full'}[p];[b][p]paletteuse=dither={GifDither.get(Dither, 'floyd_steinberg')}:alpha_threshold=128{':new=1' if FrameColors else ''}"
	Plays = int(Plays or 0)
	Loop = 0 if Plays <= 0 else (-1 if Plays == 1 else Plays - 1)
	Args = ["-framerate", "100", "-i", Pattern, "-filter_complex", Graph, "-fps_mode", "passthrough", "-loop", str(Loop)]
	if NoStack:
		Args += ["-gifflags", "-offsetting-transdiff"]

	# --> Note: frames are read at 100 per second, so the encode's length is the frame count / 100
	if OnPercent:
		RunFfmpegProgress(Ffmpeg, Args + ["-y", Output], len(Delays) / 100, OnPercent)
	else:
		RunFfmpeg(Ffmpeg, Args + ["-y", Output])

	PatchGif(Output, list(Delays), 2 if NoStack else None)


def PatchApng(Path, Delays):
	# --> Note: each APNG frame's timing lives in its fcTL chunk (delay as a fraction), guarded by a CRC
	Data = bytearray(open(Path, "rb").read())
	Position = 8
	Frame = 0
	Spots = []

	while Position + 8 <= len(Data):
		Length = int.from_bytes(Data[Position:Position + 4], "big")
		Kind = bytes(Data[Position + 4:Position + 8])
		if Kind == b"fcTL":
			Spots.append(Position)

		Position += 12 + Length

	if len(Spots) != len(Delays):
		return False

	for Spot, Delay in zip(Spots, Delays):
		Body = Spot + 8
		Data[Body + 20:Body + 22] = int(Delay).to_bytes(2, "big")
		Data[Body + 22:Body + 24] = (100).to_bytes(2, "big")
		Data[Body + 26:Body + 30] = zlib.crc32(bytes(Data[Spot + 4:Body + 26])).to_bytes(4, "big")
		Frame += 1

	with open(Path, "wb") as File:
		File.write(Data)

	return True


def PatchWebp(Path, Delays):
	# --> Note: each animated WebP frame (ANMF chunk) stores its duration in milliseconds as 3 bytes
	Data = bytearray(open(Path, "rb").read())
	Position = 12
	Spots = []

	while Position + 8 <= len(Data):
		Kind = bytes(Data[Position:Position + 4])
		Size = int.from_bytes(Data[Position + 4:Position + 8], "little")
		if Kind == b"ANMF":
			Spots.append(Position + 8 + 12)

		Position += 8 + Size + (Size & 1)

	if len(Spots) != len(Delays):
		return False

	for Spot, Delay in zip(Spots, Delays):
		Data[Spot:Spot + 3] = (int(Delay) * 10).to_bytes(3, "little")

	with open(Path, "wb") as File:
		File.write(Data)

	return True


def SafeStem(Text, Fallback="Starfetch GIF"):
	Stem = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "_", Text or "").strip(" .")
	return Stem or Fallback


def UniquePath(Folder, Stem, Extension):
	Path = os.path.join(Folder, f"{Stem}{Extension}")
	Copy = 2
	while os.path.exists(Path):
		Path = os.path.join(Folder, f"{Stem} ({Copy}){Extension}")
		Copy += 1

	return Path


def FilterPath(Path):
	# --> Note: ffmpeg filter arguments need forward slashes and an escaped drive colon (C\:/Windows/...)
	return Path.replace("\\", "/").replace(":", "\\:").replace("'", "\\'")


def KeepAlpha(Chain):
	# --> Note: color filters work on video formats that drop transparency, so pull the alpha out and put it back
	return f"[0:v]format=rgba,split[c][a];[a]alphaextract[al];[c]{Chain},format=rgba[e];[e][al]alphamerge,format=rgba[out]"


def FfmpegFeatures(Ffmpeg):
	Features = {"Text": False, "WebP": False, "MP4": False, "APNG": False}
	if not Ffmpeg:
		return Features

	try:
		Flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0
		Filters = subprocess.run([Ffmpeg, "-hide_banner", "-filters"], capture_output=True, text=True, errors="replace", creationflags=Flags).stdout
		Encoders = subprocess.run([Ffmpeg, "-hide_banner", "-encoders"], capture_output=True, text=True, errors="replace", creationflags=Flags).stdout
		Features["Text"] = re.search(r"\sdrawtext\s", Filters) is not None
		Features["WebP"] = "libwebp_anim" in Encoders
		Features["MP4"] = "libx264" in Encoders
		Features["APNG"] = re.search(r"\sapng\s", Encoders) is not None
	except Exception:
		pass

	return Features


def FindFonts():
	Names = [
		("Impact", "impact.ttf"), ("Arial", "arial.ttf"), ("Arial Bold", "arialbd.ttf"), ("Segoe UI", "segoeui.ttf"), ("Segoe UI Bold", "segoeuib.ttf"),
		("Comic Sans", "comic.ttf"), ("Verdana", "verdana.ttf"), ("Tahoma", "tahoma.ttf"), ("Georgia", "georgia.ttf"), ("Times New Roman", "times.ttf"),
		("Consolas", "consola.ttf"), ("Trebuchet", "trebuc.ttf"),
	]
	Folders = [os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts"), os.path.join(os.environ.get("LOCALAPPDATA", ""), "Microsoft", "Windows", "Fonts"), "/usr/share/fonts/truetype/dejavu", "/Library/Fonts", "/System/Library/Fonts/Supplemental"]
	Found = []

	for Label, File in Names:
		for Folder in Folders:
			Path = os.path.join(Folder, File)
			if os.path.isfile(Path):
				Found.append({"Name": Label, "Path": Path})
				break

	if not Found:
		for Folder in Folders:
			if not os.path.isdir(Folder):
				continue

			for File in sorted(os.listdir(Folder)):
				if File.lower().endswith((".ttf", ".otf")) and len(Found) < 12:
					Found.append({"Name": os.path.splitext(File)[0], "Path": os.path.join(Folder, File)})

	return Found


def ThumbOutput(Ffmpeg):
	# --> Note: WebP thumbnails are sharper and smaller than PNG ones; PNG is the fallback when this ffmpeg has no WebP
	if Ffmpeg not in ThumbCache:
		try:
			Flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0
			Encoders = subprocess.run([Ffmpeg, "-hide_banner", "-encoders"], capture_output=True, text=True, errors="replace", creationflags=Flags).stdout
			Found = re.search(r"\slibwebp\s", Encoders) is not None
		except Exception:
			Found = False

		ThumbCache[Ffmpeg] = ("webp", ["-c:v", "libwebp", "-quality", "82"], ThumbSide) if Found else ("png", [], 240)

	return ThumbCache[Ffmpeg]


def ThumbScale(Side):
	return f"scale=w='min(iw,{Side})':h='min(ih,{Side})':force_original_aspect_ratio=decrease:flags=bilinear"


def ThumbUrl(Path):
	return DataUrl(Path, "image/webp" if Path.endswith(".webp") else "image/png")


def DataUrl(Path, Mime):
	with open(Path, "rb") as File:
		return f"data:{Mime};base64," + base64.b64encode(File.read()).decode("ascii")


# --> Classes <--
class QueueLogger:
	# --> Note: method names are the interface yt-dlp calls
	def __init__(self, Owner):
		self.Owner = Owner

	def debug(self, Message):
		if Message.startswith("[debug] "):
			return

		if "has already been recorded in the archive" in Message:
			self.Owner._CountSkip()

		self.Owner._Log(Message)

	def info(self, Message):
		self.Owner._Log(Message)

	def warning(self, Message):
		self.Owner._Log("Warning: " + Message)

	def error(self, Message):
		self.Owner._Log(Message)
		if MissingTabPattern.search(Message):
			self.Owner._MissingTab = True
			return

		self.Owner._SetError(Message)


class StopRequested(BaseException):
	# --> Note: a BaseException so gallery-dl lets it through instead of logging it as a failed file
	pass


class GalleryOutput:
	# --> Note: method names are the interface gallery-dl's downloaders call
	def __init__(self, Owner, Item):
		self.Owner = Owner
		self.Item = Item

	def start(self, path):
		self.Owner._CheckStop()
		with self.Owner._Lock:
			self.Item.update({"Status": "Downloading", "Step": None, "Percent": None, "Speed": None, "Eta": None, "Size": None, "Current": os.path.basename(path)})

	def skip(self, path):
		self.Owner._CheckStop()
		with self.Owner._Lock:
			self.Item["Skipped"] += 1

	def success(self, path):
		self.Owner._SavedX(self.Item, path)

	def progress(self, bytes_total, bytes_downloaded, bytes_per_second):
		self.Owner._CheckStop()
		with self.Owner._Lock:
			self.Item["Percent"] = min(100.0, bytes_downloaded / bytes_total * 100) if bytes_total else None
			self.Item["Size"] = bytes_total or None
			self.Item["Speed"] = bytes_per_second or None
			self.Item["Eta"] = (bytes_total - bytes_downloaded) / bytes_per_second if bytes_total and bytes_per_second else None


class UrlCatcher(logging.Handler):
	def __init__(self, Found):
		logging.Handler.__init__(self, logging.DEBUG)
		self.Found = Found

	def emit(self, record):
		self.Found.append(record.getMessage())


class GalleryLogHandler(logging.Handler):
	def __init__(self, Owner):
		logging.Handler.__init__(self, logging.DEBUG)
		self.Owner = Owner

	def emit(self, record):
		if record.name.startswith("pywebview"):
			return

		# --> Note: gallery-dl logs the full traceback at debug level; keep those, drop other debug chatter
		if record.levelno < logging.INFO:
			if record.exc_info and record.exc_info[1] is not None:
				Error = record.exc_info[1]
				Frames = traceback.extract_tb(record.exc_info[2])[-4:]
				Where = " <- ".join(f"{os.path.basename(Frame.filename)}:{Frame.lineno} {Frame.name}" for Frame in reversed(Frames))
				Extra = f" file={Error.filename!r}" if getattr(Error, "filename", None) else ""
				self.Owner._Log(f"Details: {type(Error).__name__}{Extra} at {Where}")

			return

		try:
			Message = record.getMessage()
		except Exception:
			return

		if record.levelno >= logging.ERROR:
			self.Owner._Log(f"Error: {Message}")
			self.Owner._SetError(Message)
		elif record.levelno >= logging.WARNING:
			self.Owner._Log(f"Warning: {Message}")
		else:
			self.Owner._Log(Message)


class Api:
	# --> Note: pywebview hands every public attribute to the page, so internals start with _
	def __init__(self, YtDlp, GalleryDl=None):
		self._YtDlp = YtDlp
		self._Gallery = GalleryDl
		self._Window = None
		self._Lock = threading.RLock()
		self._Settings, self._History = LoadSettings()
		self._Items = []
		self._Logs = []
		self._LogCounter = 0
		self._Current = None
		self._Worker = None
		self._CancelEvent = threading.Event()
		self._Notices = []
		self._Updating = False
		self._LatestYtDlp = None
		self._FfmpegPath = FindFfmpeg()
		self._FfmpegVersion = GetFfmpegVersion(self._FfmpegPath)
		self._JsRuntime = FindJsRuntime()
		self._InstallingDeno = False
		self._Progress = {}
		self._MissingTab = False
		self._SignInWindow = None
		self._LivePath = None
		self._OpenPage = None
		self._Started = False
		self._Online = {"State": "Idle", "Latest": None, "Notes": "", "Error": None, "Checked": None}
		self._OnlineBusy = False
		self._OnlineLoop = False
		self._GifFrames = {}
		self._GifClips = {}
		self._GifJob = {"Busy": False}
		self._EstimateId = None
		self._GifKept = {}
		self._GifImporting = {"Busy": False}
		self._Video = {"Source": None, "Name": "", "Info": None, "Ops": [], "Index": 0, "Proxies": {}}
		self._VideoJob = {"Busy": False}
		self._Encoders = None
		self._EstimateLock = threading.Lock()
		self._Edit = {"Docs": [], "Index": -1, "Name": "", "Loop": 0, "Colors": 256, "Dither": "Floyd", "NoStack": False}
		self._EditJob = {"Busy": False}
		self._FfmpegFeatures = FfmpegFeatures(self._FfmpegPath)
		self._Fonts = FindFonts()
		shutil.rmtree(GifWorkDir, ignore_errors=True)
		shutil.rmtree(VideoWorkDir, ignore_errors=True)
		self._CaFile = EnsureCertificates(self._Log)
		self._Certificates = ("From Windows" if self._CaFile.endswith("ca-bundle.pem") else "Built in") if self._CaFile else None
		self._StartupCheck()
		threading.Thread(target=self._CheckLatest, daemon=True).start()
		if HotLoaded:
			threading.Thread(target=self._RescueSwitch, daemon=True).start()

	# --> Internal <--
	def _Log(self, Message):
		with self._Lock:
			self._LogCounter += 1
			Stamp = datetime.datetime.now().strftime("%H:%M:%S")
			self._Logs.append({"Id": self._LogCounter, "Time": Stamp, "Text": str(Message)})
			del self._Logs[:-LogLimit]

	def _StartupCheck(self):
		Running = "installed update" if os.path.abspath(SourceDir).startswith(os.path.abspath(AppDir)) else "built in"
		self._Log(f"{AppName} {AppVersion} ({Running}), gallery-dl {self._Gallery.version.__version__ if self._Gallery else 'missing'}, yt-dlp {self._YtDlpVersion() or 'missing'}")
		self._Log(f"Certificates: {self._CaFile or 'none found'}")
		for Name in ("REQUESTS_CA_BUNDLE", "CURL_CA_BUNDLE", "SSL_CERT_FILE"):
			Value = os.environ.get(Name)
			if Value and not os.path.exists(Value) and not Value.endswith("ca-bundle.pem"):
				# --> Note: a setting left behind by other software that points at a file that's gone breaks secure connections
				del os.environ[Name]
				self._Log(f"Ignoring {Name}, it points at a file that doesn't exist: {Value}")

	def _SetError(self, Message):
		with self._Lock:
			if self._Current:
				self._Current["Error"] = CleanError(Message)

	def _CountSkip(self):
		with self._Lock:
			if self._Current:
				self._Current["Skipped"] += 1

	def _Notify(self, Kind, Text):
		with self._Lock:
			self._Notices.append({"Kind": Kind, "Text": Text})

	def _Persist(self):
		with self._Lock:
			try:
				SaveSettingsFile(self._Settings, self._History)
			except Exception as Error:
				self._Log(f"Could not save settings: {Error}")

	def _YtDlpVersion(self):
		if not self._YtDlp:
			return None

		return self._YtDlp.version.__version__

	def _CheckLatest(self):
		try:
			Request = urllib.request.Request(YtDlpReleaseApi, headers={"User-Agent": AppName, "Accept": "application/vnd.github+json"})
			with urllib.request.urlopen(Request, timeout=15) as Response:
				self._LatestYtDlp = json.load(Response).get("tag_name")
		except Exception:
			self._LatestYtDlp = None

	def _MakeHooks(self, Item):
		def OnProgress(Data):
			if self._CancelEvent.is_set():
				raise self._YtDlp.utils.DownloadCancelled("Cancelled")

			Info = Data.get("info_dict") or {}
			with self._Lock:
				Item["Title"] = Info.get("title") or Item["Title"]
				Item["Thumbnail"] = Info.get("thumbnail") or Item["Thumbnail"]
				Item["Uploader"] = Info.get("uploader") or Info.get("channel") or Item["Uploader"]
				Item["Channel"] = Info.get("playlist_uploader") or Info.get("channel") or Item["Channel"]
				Index = Info.get("playlist_index")
				Count = Info.get("n_entries") or Info.get("playlist_count")
				if Index and Count:
					Item["Part"] = f"{Index} of {Count}"

				if Data["status"] == "downloading":
					Total = Data.get("total_bytes") or Data.get("total_bytes_estimate") or 0
					Done = Data.get("downloaded_bytes") or 0
					Item["Status"] = "Downloading"
					Item["Percent"] = min(100.0, Done / Total * 100) if Total else None
					Item["Speed"] = Data.get("speed")
					Item["Eta"] = Data.get("eta")
					Item["Size"] = Total or None
				elif Data["status"] == "finished":
					Item["Percent"] = 100.0
					Item["Speed"] = None
					Item["Eta"] = None
					Item["Status"] = "Processing"

		def OnStep(Data):
			if Data.get("status") != "started":
				return

			Name = Data.get("postprocessor") or ""
			with self._Lock:
				Item["Status"] = "Processing"
				Item["Step"] = StepNames.get(Name, "Finishing")

		def OnSaved(Path):
			with self._Lock:
				Item["Files"].append(Path)
				Item["Path"] = Path
				if Item.get("Gif"):
					return

				self._History.insert(0, {
					"Id": uuid.uuid4().hex[:10],
					"Title": os.path.splitext(os.path.basename(Path))[0],
					"Path": Path,
					"Url": Item["Url"],
					"Mode": Item["Choice"]["Mode"],
					"Thumbnail": Item["Thumbnail"],
					"Date": datetime.datetime.now().isoformat(timespec="seconds"),
				})
				del self._History[HistoryLimit:]

			self._Persist()

		return {"Progress": OnProgress, "Step": OnStep, "Saved": OnSaved}

	def _RunLinks(self, Ydl, Item, Links, Missing):
		Cancelled = self._YtDlp.utils.DownloadCancelled
		Code = 0

		for Link in Links:
			if self._CancelEvent.is_set():
				raise Cancelled()

			with self._Lock:
				Item["Tab"] = TabOf(Link)
				self._MissingTab = False

			# --> Note: yt-dlp keeps one error code for the whole session, reset it so each tab stands alone
			if hasattr(Ydl, "_download_retcode"):
				Ydl._download_retcode = 0

			Result = 0
			try:
				Result = Ydl.download([Link])
			except Cancelled:
				# --> Note: the date cutoff stops a tab the same way a cancel does
				if self._CancelEvent.is_set():
					raise

				self._Log("Reached uploads older than the date you picked, moving on.")
			except self._YtDlp.utils.DownloadError as Error:
				if not MissingTabPattern.search(str(Error)):
					raise

				self._MissingTab = True

			if self._MissingTab:
				Missing.append(Link)
				with self._Lock:
					Item["Error"] = None

				self._Log(f"No {JoinTabs([Link])} tab on this channel, skipping it.")
				continue

			Code = Result or Code

		return Code

	def _RunItem(self, Item):
		self._Log(f"Starting {Item['Url']}")
		Choice = Item["Choice"]
		# --> Note: the site's own saved sign-in comes first; a YouTube-page X link still uses the X sign-in
		SiteKind = Item["Kind"] if Item["Kind"] in GallerySites else SiteOf(Item["Url"])
		Site = GallerySites.get(SiteKind)
		First = {"cookiefile": Site["Cookie"]} if Site and os.path.isfile(Site["Cookie"]) else {}
		Status = self._Attempt(Item, First)
		Original = Item["Error"]
		if Status == "Failed" and NeedsSignIn(Original) and Choice["BrowserFallback"]:
			Status = self._TryBrowsers(Item, Choice)

		with self._Lock:
			Reason = CleanError(Original or "")
			Signed = bool(Site) and os.path.isfile(Site["Cookie"])
			Name = Site["Name"] if Site else ""

			# --> Note: signing in can't fix these, so say what's really going on instead of offering it
			if Status == "Failed" and Signed and SiteKind == "X" and re.search(r"are protected", Original or "", re.I):
				Item["SignIn"] = None
				Item["Error"] = f"{Reason}. Your X account has to follow them (and be approved) to see their posts."
			elif Status == "Failed" and Signed and SiteKind == "X" and re.search(r"blocked your account", Original or "", re.I):
				Item["SignIn"] = None
				Item["Error"] = f"{Reason}, so X won't show you their posts."
			elif Status == "Failed" and Signed and re.search(r"\bprivate\b", Original or "", re.I):
				Item["SignIn"] = None
				Item["Error"] = f"This account is private, so your {Name} account has to follow them (and be approved) to see it. {Name} said: {Reason}."
			elif Status == "Failed" and NeedsSignIn(Original) and (NeedsSignIn(Item["Error"]) or CookieTroublePattern.search(Item["Error"] or "")):
				Item["SignIn"] = SiteKind.lower() if Site else "browser"
				if Site and Signed:
					Item["Error"] = f"{Name} didn't accept your saved sign-in, it may have expired or been signed out. Sign in again and it'll retry. {Name} said: {Reason}."
				elif Site and Item["Kind"] in GallerySites:
					Item["Error"] = f"{Name} needs you to be signed in for this ({Site.get('Why', 'private accounts and whole profiles')}). Sign in to {Name} and it'll retry. {Name} said: {Reason}."
				elif Site:
					Item["Error"] = f"This post needs a {Name} sign-in (a private account or a sensitive post). Sign in to {Name} and it'll retry."
				else:
					Item["Error"] = f"{CleanError(Original)}. Pick a browser you're signed in with under Settings, Sign-in."

			Item["Status"] = Status
			Item["Step"] = None
			Item["Speed"] = None
			Item["Eta"] = None
			Item["Tab"] = None
			if Status == "Done":
				Item["Percent"] = 100.0

		self._Log(f"{Status}: {Item['Title'] or Item['Url']}")

	def _TryBrowsers(self, Item, Choice):
		Status = "Failed"
		Used = (Choice["Cookies"] or "").lower()

		for Browser in InstalledBrowsers():
			if Browser == Used:
				continue

			if self._CancelEvent.is_set():
				return "Cancelled"

			Name = BrowserNames.get(Browser, Browser.title())
			self._Log(f"Sign-in needed, trying your {Name} sign-in…")
			with self._Lock:
				Item.update({"Status": "Fetching info", "Step": f"Trying your {Name} sign-in", "Error": None, "Percent": None})

			Status = self._Attempt(Item, {"cookiesfrombrowser": (Browser,)})
			if Status == "Done":
				Item["Note"] = f"Used your {Name} sign-in."
				return Status

			# --> Note: keep going while it's still a sign-in problem or that browser's cookies couldn't be read
			if Status != "Failed" or not (NeedsSignIn(Item["Error"]) or CookieTroublePattern.search(Item["Error"] or "")):
				return Status

		return Status

	def _Attempt(self, Item, CookieOptions):
		if Item["Kind"] in GallerySites:
			return self._AttemptGallery(Item, CookieOptions)

		return self._AttemptVideo(Item, CookieOptions)

	def _CheckStop(self):
		if self._CancelEvent.is_set():
			raise StopRequested()

	def _SavedX(self, Item, Path):
		Photo = os.path.splitext(Path)[1].lower() in PhotoExtensions
		with self._Lock:
			Item["Files"].append(Path)
			Item["Path"] = Path
			Item["Percent"] = 100.0
			if Photo:
				Item["Thumbnail"] = pathlib.Path(Path).as_uri()

			if Item.get("Gif"):
				return

			self._History.insert(0, {
				"Id": uuid.uuid4().hex[:10],
				"Title": os.path.splitext(os.path.basename(Path))[0],
				"Path": Path,
				"Url": Item["Url"],
				"Mode": "Photo" if Photo else "Video",
				"Thumbnail": pathlib.Path(Path).as_uri() if Photo else None,
				"Date": datetime.datetime.now().isoformat(timespec="seconds"),
			})
			del self._History[HistoryLimit:]

		self._Persist()

	def _AttemptGallery(self, Item, CookieOptions):
		Gallery = self._Gallery
		if not Gallery:
			Item["Error"] = "gallery-dl is missing. Open Diagnostics and press Update."
			return "Failed"

		Site = GallerySites[Item["Kind"]]
		Choice = Item["Choice"]
		Prefix = Site["Prefix"]
		Media = Choice[f"{Prefix}Media"]
		Scope = Choice[f"{Prefix}Scope"]
		Config = Gallery.config
		Section = ("extractor", Site["Section"])
		Config.clear()
		Config.set(("extractor",), "base-directory", Choice["Folder"])
		Config.set(("extractor",), "skip", True)
		Config.set(("downloader",), "progress", 0.0)
		Config.set(("output",), "mode", "null")
		if self._CaFile:
			Config.set(("extractor",), "verify", self._CaFile)
			try:
				import requests.certs
				requests.certs.where = lambda: self._CaFile
			except Exception:
				pass

		if "cookiefile" in CookieOptions:
			Config.set(Section, "cookies", CookieOptions["cookiefile"])
		elif "cookiesfrombrowser" in CookieOptions:
			Config.set(Section, "cookies", list(CookieOptions["cookiesfrombrowser"]))
		elif Choice["Cookies"] and Choice["Cookies"] != "None":
			Config.set(Section, "cookies", [Choice["Cookies"].lower()])

		Config.set(Section, "directory", [Site["Folder"]] if Choice[f"{Prefix}AccountFolder"] else [])
		Config.set(Section, "filename", Site["File"])

		# --> Note: filters run per file; locals().get keeps profile pictures (no type or date) from erroring
		Filters = []
		Days = SinceDays.get(Choice[f"{Prefix}Since"]) if Scope == "Profile" else None
		if Days:
			Cutoff = datetime.date.today() - datetime.timedelta(days=Days)
			Filters.append(f"(locals().get('date') is None or date >= datetime({Cutoff.year}, {Cutoff.month}, {Cutoff.day}) or abort())")

		Photo = "locals().get('extension', '').lower() in ('jpg', 'jpeg', 'png', 'webp', 'heic', 'avif')"
		if Item["Kind"] == "X":
			Config.set(Section, "videos", Media != "Photos")
			Config.set(Section, "text-tweets", False)
			Config.set(Section, "pinned", False)
			if Media == "Photos":
				Filters.append("locals().get('type', 'photo') == 'photo'")
			elif Media == "Videos":
				Filters.append("locals().get('type') in ('video', 'animated_gif')")
		elif Item["Kind"] == "TikTok":
			Config.set(Section, "videos", Media != "Photos")
			Config.set(Section, "photos", Media != "Videos")
			Config.set(Section, "audio", bool(Choice["TtAudio"]) and Media != "Videos")
			Config.set(Section, "subtitles", bool(Choice["TtSubtitles"]))
			if Media == "Photos":
				Filters.append("locals().get('type') in ('image', 'audio', None)")
			elif Media == "Videos":
				Filters.append("locals().get('type') != 'image'")
		else:
			Config.set(Section, "videos", Media != "Photos")
			Config.set(Section, "previews", False)
			if Media == "Photos":
				Filters.append(Photo)
			elif Media == "Videos":
				Filters.append(f"not ({Photo})")

		if Filters:
			Config.set(Section, "image-filter", " and ".join(Filters))

		if Scope == "Thread" and Item["Kind"] == "X":
			Config.set(Section, "conversations", True)

		if Scope == "Profile":
			Include = [Name for Name in Choice[f"{Prefix}Include"] if Name in Site["Include"]] or [Site["Include"][0]]
			Parts = []

			for Name in Include:
				Parts += Site["Include"][Name]

			if Item["Kind"] == "X" and "with-replies" in Include:
				Config.set(Section, "replies", True)

			if Item["Kind"] == "X" and "retweets" in Include:
				Config.set(Section, "retweets", True)

			Config.set(Section, "include", Parts)
			if Choice[f"{Prefix}Limit"] != "All":
				Config.set(Section, "image-range", f"1-{int(Choice[f'{Prefix}Limit'])}")

			if Choice[f"{Prefix}Skip"]:
				Config.set(Section, "archive", Site["Archive"])

		Output = GalleryOutput(self, Item)
		Handler = GalleryLogHandler(self)
		Unsupported = []
		Catcher = logging.getLogger("starfetch.unsupported")
		Catcher.propagate = False
		Catcher.handlers = [UrlCatcher(Unsupported)]
		OldCatcher = getattr(Gallery.job.Job, "ulog", None)
		Gallery.job.Job.ulog = Catcher
		RootLogger = logging.getLogger()
		OldLevel = RootLogger.level
		OldSelect = Gallery.output.select
		Gallery.output.select = lambda: Output
		RootLogger.addHandler(Handler)
		RootLogger.setLevel(logging.DEBUG)
		Status = "Done"
		Code = 0
		try:
			os.makedirs(Choice["Folder"], exist_ok=True)
			Code = Gallery.job.DownloadJob(Item["Url"]).run()
		except StopRequested:
			Status = "Cancelled"
		except Gallery.exception.NoExtractorError:
			Status = "Failed"
			Item["Error"] = "That doesn't look like an X link. Paste a link to a post, a profile, a list or your bookmarks."
		except Exception as Error:
			Status = "Failed"
			Item["Error"] = str(Error)
			self._Log(f"Error: {Error}")
		finally:
			Gallery.output.select = OldSelect
			Gallery.job.Job.ulog = OldCatcher
			RootLogger.removeHandler(Handler)
			RootLogger.setLevel(OldLevel)

		# --> Note: gallery-dl quietly drops addresses it can't read (like where a share link led), so say so in the log
		if Unsupported:
			self._Log(f"gallery-dl couldn't read where {Site['Name']} sent it: {', '.join(Unsupported)}")

		Nothing = not Item["Files"] and not Item["Skipped"]
		if Status == "Done" and Nothing:
			self._Log(f"gallery-dl got nothing from {Item['Url']}")

		if Nothing and Status in ("Done", "Failed") and Item["Kind"] == "TikTok" and Scope == "Post" and not NeedsSignIn(Item["Error"]):
			return self._TikTokFallback(Item, CookieOptions, Unsupported)

		if Status != "Done":
			return Status

		if Code and not Item["Files"] and not Item["Skipped"]:
			Item["Error"] = Item["Error"] or "X didn't give anything back for this link."
			return "Failed"

		if Code:
			Item["Error"] = "Some files could not be downloaded. The log has details."
		elif not Item["Files"] and not Item["Skipped"]:
			Item["Note"] = "Nothing to save here with the options you picked (text-only posts have no media)."

		Item["Error"] = None if not Code else Item["Error"]
		return "Done"

	def _TikTokFallback(self, Item, CookieOptions, Unsupported):
		Choice = Item["Choice"]
		if Choice["TtMedia"] == "Photos" or not self._YtDlp:
			Item["Error"] = "TikTok didn't give anything back for this link. Check that it opens in a browser. Posts from accounts that aren't public need you logged in on the TikTok sign-in row in Settings."
			return "Failed"

		# --> Note: yt-dlp reads TikTok videos and share links its own way, so it often works when gallery-dl comes back empty
		Targets = [Url for Url in Unsupported if re.search(r"tiktok\.com/.*/video/\d+", Url)] + [Item["Url"]]
		Original = (Item["Choice"], Item["Url"])
		Item["Choice"] = {**Choice, "Scope": "Video", "Mode": "Video", "Quality": "Best", "Container": "mp4", "Subtitles": bool(Choice["TtSubtitles"]), "Thumbnail": False, "Subfolder": "%(uploader,creator,channel|TikTok)s" if Choice["TtAccountFolder"] else ""}
		Status = "Failed"
		self._Log("Trying yt-dlp for this TikTok link instead…")
		try:
			for Url in dict.fromkeys(Targets):
				with self._Lock:
					Item.update({"Url": Url, "Error": None, "Status": "Fetching info", "Step": "Trying yt-dlp"})

				Status = self._AttemptVideo(Item, CookieOptions)
				if Status == "Done" and Item["Files"]:
					break
		finally:
			Item["Choice"], Item["Url"] = Original

		if Status == "Done" and Item["Files"]:
			Item["Error"] = None
			Item["Note"] = "Saved with yt-dlp, gallery-dl couldn't read this link."
			return "Done"

		if Status == "Cancelled":
			return Status

		Item["Error"] = f"Neither download engine got anything from this link. Check that it opens in a browser. Posts from accounts that aren't public need you logged in on the TikTok sign-in row in Settings.{' yt-dlp said: ' + CleanError(Item['Error']) + '.' if Item['Error'] else ''}"
		return "Failed"

	def _AttemptVideo(self, Item, CookieOptions):
		Choice = Item["Choice"]
		Options = BuildOptions(self._YtDlp, Choice, self._FfmpegPath, self._JsRuntime, QueueLogger(self), self._MakeHooks(Item))
		Options.update(CookieOptions)
		if Item.get("Gif") and self._FfmpegPath:
			# --> Note: for long videos only the minute from the start time is downloaded; short ones come whole and are cut afterwards
			Start = Item["Gif"]["Start"]

			def GifRange(Info, Ydl):
				if Item["Gif"].get("Whole") or (Info.get("duration") or 0) <= Start + GifVideoSeconds + 120:
					# --> Note: [{}] means "the whole video" to yt-dlp; an empty list would download nothing
					return [{}]

				Item["Gif"]["Ranged"] = True
				return [{"start_time": Start, "end_time": Start + GifVideoSeconds + 1}]

			Options["download_ranges"] = GifRange
			Options["noplaylist"] = True
		IsChannel = Choice["Scope"] == "Channel"
		Links = ExpandChannel(Item["Url"], Choice["ChannelTabs"]) if IsChannel else [Item["Url"]]
		Cancelled = self._YtDlp.utils.DownloadCancelled
		Status = "Done"
		Missing = []
		try:
			os.makedirs(Choice["Folder"], exist_ok=True)
			with self._YtDlp.YoutubeDL(Options) as Ydl:
				Code = self._RunLinks(Ydl, Item, Links, Missing)
				Tried = list(Links)

				# --> Note: e.g. a Shorts-only channel has no Videos tab, so fall back to the tabs it does have
				Spare = [Link for Link in ExpandChannel(Item["Url"], ChannelTabs) if Link not in Links] if IsChannel else []
				if IsChannel and len(Missing) == len(Links) and Spare:
					self._Log(f"This channel has no {JoinTabs(Missing)} tab, trying {JoinTabs(Spare)} instead.")
					Code = self._RunLinks(Ydl, Item, Spare, Missing) or Code
					Tried += Spare
					Found = [Link for Link in Spare if Link not in Missing]
					if Found:
						Item["Note"] = f"This channel has no {JoinTabs(Links)}, so I got its {JoinTabs(Found)} instead."
				elif Missing:
					Item["Note"] = f"This channel has no {JoinTabs(Missing)} tab, skipped it."

				if Missing and len(Missing) == len(Tried):
					raise RuntimeError("This channel has no Videos, Shorts or Live streams to download.")

			Skipped = Item["Skipped"] and not Item["Files"]
			if Code and not Item["Files"] and not Skipped:
				Status = "Failed"
			elif Code:
				Item["Error"] = "Some videos could not be downloaded. The log has details."
		except Cancelled:
			Status = "Cancelled"
		except self._YtDlp.utils.DownloadError as Error:
			Status = "Cancelled" if self._CancelEvent.is_set() else "Failed"
			Item["Error"] = Item["Error"] or CleanError(Error)
		except Exception as Error:
			Status = "Failed"
			Item["Error"] = str(Error)
			self._Log(f"Error: {Error}")

		return Status

	def _WorkLoop(self):
		while True:
			with self._Lock:
				Item = next((Entry for Entry in self._Items if Entry["Status"] == "Queued"), None)
				if not Item:
					self._Current = None
					self._Worker = None
					self._CancelEvent.clear()
					return

				Item["Status"] = "Fetching info"
				self._Current = Item

			self._RunItem(Item)
			if Item.get("Gif"):
				self._GifLinkDone(Item)

	# --> Exposed to the page <--
	def Init(self):
		# --> Note: the window loaded, so this version starts fine and the launcher can stop watching it
		self._Started = True
		if os.path.exists(BootMarkerPath):
			try:
				os.remove(BootMarkerPath)
			except OSError:
				pass

		# --> Note: Starfetch Music gets its own Start menu and desktop shortcut the first time this version runs
		threading.Thread(target=MakeMusicShortcuts, daemon=True).start()
		if OnlineUpdates and not self._OnlineLoop:
			self._OnlineLoop = True
			threading.Thread(target=self._OnlineWatch, daemon=True).start()

		with self._Lock:
			Page, self._OpenPage = self._OpenPage, None
			return {
				"Settings": self._Settings,
				"History": self._History,
				"Info": self.GetInfo(),
				"OpenPage": Page,
			}

	def GetInfo(self):
		Version = self._YtDlpVersion()
		Latest = (self._LatestYtDlp or "").lstrip("v")
		return {
			"AppName": AppName,
			"AppVersion": AppVersion,
			"YtDlp": Version,
			"YtDlpSource": "Updated copy" if Version and self._YtDlp.__file__.startswith(YtDlpZipPath) else "Built in",
			"GalleryDl": self._Gallery.version.__version__ if self._Gallery else None,
			"GalleryDlSource": "Updated copy" if self._Gallery and self._Gallery.__file__.startswith(GalleryZipPath) else "Built in",
			"Latest": Latest or None,
			"UpdateAvailable": bool(Version and Latest and ParseVersion(Latest) > ParseVersion(Version)),
			"Updating": self._Updating,
			"Ffmpeg": self._FfmpegVersion,
			"FfmpegPath": self._FfmpegPath,
			"Js": self._JsRuntime[0],
			"JsPath": self._JsRuntime[1],
			"InstallingDeno": self._InstallingDeno,
			"XSignedIn": os.path.isfile(XCookiePath),
			"SignedIn": {Kind: (datetime.datetime.fromtimestamp(os.path.getmtime(Site["Cookie"])).strftime("%b %d, %Y") if os.path.isfile(Site["Cookie"]) else None) for Kind, Site in GallerySites.items()},
			"XSignedInOn": datetime.datetime.fromtimestamp(os.path.getmtime(XCookiePath)).strftime("%b %d, %Y") if os.path.isfile(XCookiePath) else None,
			"Browsers": [BrowserNames.get(Name, Name) for Name in InstalledBrowsers()],
			"Certificates": self._Certificates,
			"Python": platform.python_version(),
			"System": f"{platform.system()} {platform.release()}",
			"DataDir": DataDir,
		}

	def SaveSettings(self, Settings):
		with self._Lock:
			self._Settings.update({Key: Value for Key, Value in Settings.items() if Key in DefaultSettings})

		self._Persist()
		return True

	def Paste(self):
		try:
			return ReadClipboard()
		except Exception:
			return ""

	def _ExportDir(self):
		# --> Note: everything Starfetch makes goes in one folder: the chosen one, or "Starfetch" inside the download folder
		Folder = self._Settings.get("ExportFolder") or os.path.join(self._Settings["Folder"], "Starfetch")
		os.makedirs(Folder, exist_ok=True)
		return Folder

	def GetExportFolder(self):
		return {"Path": self._Settings.get("ExportFolder") or os.path.join(self._Settings["Folder"], "Starfetch"), "Custom": bool(self._Settings.get("ExportFolder"))}

	def ChooseExportFolder(self):
		Kind = webview.FileDialog.FOLDER if hasattr(webview, "FileDialog") else webview.FOLDER_DIALOG
		Result = self._Window.create_file_dialog(Kind, directory=self.GetExportFolder()["Path"] if os.path.isdir(self.GetExportFolder()["Path"]) else self._Settings["Folder"])
		if not Result:
			return None

		with self._Lock:
			self._Settings["ExportFolder"] = Result[0] if isinstance(Result, (list, tuple)) else Result

		self._Persist()
		return self.GetExportFolder()

	def ResetExportFolder(self):
		with self._Lock:
			self._Settings["ExportFolder"] = ""

		self._Persist()
		return self.GetExportFolder()

	def OpenExportFolder(self):
		return self.Open(self._ExportDir())

	def ChooseFolder(self):
		Kind = webview.FileDialog.FOLDER if hasattr(webview, "FileDialog") else webview.FOLDER_DIALOG
		Result = self._Window.create_file_dialog(Kind, directory=self._Settings["Folder"])
		if not Result:
			return None

		return Result[0] if isinstance(Result, (list, tuple)) else Result

	def Add(self, Urls, Choice, Kind="Video", Save=True):
		if Kind in GallerySites and not self._Gallery:
			return {"Ok": False, "Error": "gallery-dl is missing. Open Diagnostics and press Update."}

		if Kind not in GallerySites and not self._YtDlp:
			return {"Ok": False, "Error": "yt-dlp is missing. Open Diagnostics and press Update yt-dlp."}

		Clean = []
		for Url in Urls:
			Url = NormalizeLink(Url, Kind) if Url.strip() else ""
			if Url and Url not in Clean:
				Clean.append(Url)

		if not Clean:
			return {"Ok": False, "Error": "Paste at least one link first."}

		Snapshot = {Key: Choice.get(Key, self._Settings.get(Key, DefaultSettings[Key])) for Key in DefaultSettings}
		Ids = []
		with self._Lock:
			for Url in Clean:
				Ids.append(uuid.uuid4().hex[:10])
				self._Items.append({
					"Id": Ids[-1],
					"Kind": Kind,
					"Url": Url,
					"Title": SiteLabel(Url, Kind) if Kind in GallerySites else None,
					"Current": None,
					"Uploader": None,
					"Thumbnail": None,
					"Status": "Queued",
					"Step": None,
					"Percent": None,
					"Speed": None,
					"Eta": None,
					"Size": None,
					"Part": None,
					"Error": None,
					"Path": None,
					"Files": [],
					"Channel": None,
					"Tab": None,
					"Skipped": 0,
					"Note": None,
					"SignIn": None,
					"Choice": Snapshot,
				})

			if not self._Worker:
				self._CancelEvent.clear()
				self._Worker = threading.Thread(target=self._WorkLoop, daemon=True)
				self._Worker.start()

		if Save:
			self.SaveSettings(Choice)

		return {"Ok": True, "Added": len(Clean), "Ids": Ids}

	def AddMusic(self, Urls, Folder):
		# --> Note: used by Starfetch Music; saves songs and albums as tagged MP3s without touching your download settings
		Choice = {"Folder": Folder, "Mode": "Audio", "AudioFormat": "mp3", "Scope": "Playlist", "PlaylistFolder": True, "Thumbnail": True, "Subtitles": False, "SkipExisting": False, "Template": "Title", "Subfolder": "", "Music": True}
		return self.Add([Url for Url in Urls if str(Url).strip()], Choice, "Video", Save=False)

	def MusicStatus(self, Ids):
		Keys = ("Id", "Url", "Title", "Current", "Uploader", "Status", "Step", "Percent", "Error", "Files", "Note")
		with self._Lock:
			return [{Key: Item.get(Key) for Key in Keys} for Item in self._Items if Item["Id"] in set(Ids or [])]

	def Poll(self, LastLog=0):
		with self._Lock:
			Notices = self._Notices
			self._Notices = []
			return {
				"GifLinks": [{Key: Item.get(Key) for Key in ("Id", "Url", "Kind", "Title", "Status", "Step", "Percent", "Error", "SignIn", "Note")} | {"Ready": "Result" in Item["Gif"]} for Item in self._Items if Item.get("Gif")],
				"Items": [{Key: Value for Key, Value in Item.items() if Key != "Choice"} | {"Mode": Item["Choice"]["Mode"], "Scope": Item["Choice"][GallerySites[Item["Kind"]]["Prefix"] + "Scope"] if Item["Kind"] in GallerySites else Item["Choice"]["Scope"], "Media": Item["Choice"][GallerySites[Item["Kind"]]["Prefix"] + "Media"] if Item["Kind"] in GallerySites else None} for Item in self._Items if not Item.get("Gif")],
				"Logs": [Line for Line in self._Logs if Line["Id"] > LastLog],
				"Busy": self._Worker is not None,
				"Notices": Notices,
				"HistoryCount": len(self._History),
				"Progress": {Task: dict(Value) for Task, Value in self._Progress.items()},
			}

	def GetHistory(self):
		with self._Lock:
			return [Entry | {"Exists": os.path.exists(Entry["Path"])} for Entry in self._History]

	def CancelAll(self, Kind=None):
		with self._Lock:
			for Item in self._Items:
				if Item["Status"] == "Queued" and Kind in (None, Item["Kind"]) and not Item.get("Gif"):
					Item["Status"] = "Cancelled"

			if self._Current and Kind in (None, self._Current["Kind"]) and not self._Current.get("Gif"):
				self._CancelEvent.set()

		return True

	def Cancel(self, Id):
		with self._Lock:
			Item = next((Entry for Entry in self._Items if Entry["Id"] == Id), None)
			if not Item:
				return False

			if Item["Status"] == "Queued":
				Item["Status"] = "Cancelled"
			elif Item is self._Current:
				self._CancelEvent.set()

		return True

	def Retry(self, Id):
		with self._Lock:
			Item = next((Entry for Entry in self._Items if Entry["Id"] == Id), None)
			if not Item or Item["Status"] not in ("Failed", "Cancelled"):
				return False

			Item.update({"Status": "Queued", "Error": None, "Percent": None, "Step": None, "Files": [], "Part": None, "Skipped": 0, "Note": None, "SignIn": None})
			if not self._Worker:
				self._CancelEvent.clear()
				self._Worker = threading.Thread(target=self._WorkLoop, daemon=True)
				self._Worker.start()

		return True

	def Remove(self, Id):
		with self._Lock:
			self._Items = [Item for Item in self._Items if Item["Id"] != Id or Item is self._Current]

		return True

	def ClearFinished(self, Kind=None):
		with self._Lock:
			self._Items = [Item for Item in self._Items if Item["Status"] not in ("Done", "Failed", "Cancelled") or Kind not in (None, Item["Kind"]) or Item.get("Gif")]

		return True

	def RemoveHistory(self, Id):
		with self._Lock:
			self._History = [Entry for Entry in self._History if Entry["Id"] != Id]

		self._Persist()
		return True

	def SignIn(self, Kind="X"):
		Kind = next((Key for Key in GallerySites if Key.lower() == str(Kind).lower()), "X")
		Site = GallerySites[Kind]
		if self._SignInWindow:
			return True

		Window = webview.create_window(f"Sign in to {Site['Name']} - {AppName}", Site["Login"], width=540, height=780, background_color="#000000")
		self._SignInWindow = Window
		Window.events.closed += lambda: self._SignInClosed(Window)
		threading.Thread(target=self._WatchSignIn, args=(Window, Kind), daemon=True).start()
		self._Log(f"Opened the {Site['Name']} sign-in window.")
		return True

	def SignInX(self):
		return self.SignIn("X")

	def _SignInClosed(self, Window):
		if self._SignInWindow is Window:
			self._SignInWindow = None

	def _WatchSignIn(self, Window, Kind):
		Site = GallerySites[Kind]
		Deadline = time.time() + 30 * 60

		while self._SignInWindow is Window and time.time() < Deadline:
			time.sleep(1.5)
			try:
				Rows = CookieRows(Window.get_cookies() or [], "." + Site["Section"].replace("twitter", "x") + ".com")
			except Exception:
				continue

			Names = {Row["Name"] for Row in Rows if Row["Value"]}
			if not Site["Needs"] <= Names:
				continue

			SaveCookieFile(Rows, Site["Cookie"])
			self._SignInWindow = None
			try:
				Window.destroy()
			except Exception:
				pass

			self._SignedIn(Kind)
			return

	def _SignedIn(self, Kind, Quiet=False):
		Site = GallerySites[Kind]
		self._Log(f"Signed in to {Site['Name']}, sign-in saved on this device.")
		if not Quiet:
			self._Notify("Ok", f"Signed in to {Site['Name']}. Retrying anything that needed it.")

		with self._Lock:
			Waiting = [Item["Id"] for Item in self._Items if Item.get("SignIn") == Kind.lower() and Item["Status"] == "Failed"]

		for Id in Waiting:
			self.Retry(Id)

	def PasteSignIn(self, Kind, Text):
		# --> Note: also picks up the other sites if the pasted text has their cookies too (like "Copy all" from the desktop)
		Kind = next((Key for Key in GallerySites if Key.lower() == str(Kind).lower()), "X")
		Saved = []
		for Other, Site in GallerySites.items():
			Hosts = SignInHosts[Other]
			Rows = []
			for Row in ParseCookieText(Text, SignInMain[Kind]):
				if Row["Domain"] is None and Other == Kind:
					Rows.append(dict(Row, Domain="." + Hosts[0]))
				elif Row["Domain"] and any(Row["Domain"].lstrip(".") == Host or Row["Domain"].endswith("." + Host) for Host in Hosts):
					Rows.append(Row)

			Names = {Row["Name"] for Row in Rows}
			if Other == "X" and "auth_token" in Names and "ct0" not in Names:
				# --> Note: X only checks that ct0 matches a header, so a fresh one works when just the token is pasted
				Rows.append({"Name": "ct0", "Value": uuid.uuid4().hex, "Domain": "." + Hosts[0], "Path": "/", "Secure": True, "Expires": int(time.time()) + 365 * 86400})
				Names.add("ct0")

			if Rows and Site["Needs"] <= Names:
				SaveCookieFile(Rows, Site["Cookie"])
				Saved.append(Other)

		if not Saved:
			Site = GallerySites[Kind]
			Need = " and ".join(sorted(Site["Needs"]))
			return {"Ok": False, "Error": f"That doesn't look like a {Site['Name']} sign-in. Paste the {Need} value, a cookies.txt file, or what Copy for phone gave you."}

		for Other in Saved:
			self._SignedIn(Other, Quiet=True)

		Names = ", ".join(GallerySites[Other]["Name"] for Other in Saved)
		self._Notify("Ok", f"Signed in to {Names}.")
		return {"Ok": True, "Sites": Saved}

	def CopySignIn(self, Kind=None):
		# --> Note: gives the saved sign-in as cookies.txt text, to paste into Starfetch on a phone
		Kinds = [Key for Key in GallerySites if Kind in (None, "", "All") or Key.lower() == str(Kind).lower()]
		Parts = []
		for Other in Kinds:
			Path = GallerySites[Other]["Cookie"]
			if os.path.isfile(Path):
				with open(Path, encoding="utf-8") as File:
					Parts.append("\n".join(Line for Line in File.read().splitlines() if Line.strip() and not Line.startswith("# ")))

		return "\n".join(Parts)

	def SignOut(self, Kind="X"):
		Kind = next((Key for Key in GallerySites if Key.lower() == str(Kind).lower()), "X")
		Site = GallerySites[Kind]
		try:
			if os.path.exists(Site["Cookie"]):
				os.remove(Site["Cookie"])

			self._Notify("Ok", f"Signed out of {Site['Name']} in Starfetch.")
			return True
		except OSError as Error:
			self._Notify("Error", f"Couldn't sign out: {Error}")
			return False

	def SignOutX(self):
		return self.SignOut("X")

	def UpdateInfo(self):
		State = ReadUpdateState()
		Running = "Installed update" if os.path.abspath(SourceDir).startswith(os.path.abspath(AppDir)) else "Built in"
		Previous = State.get("PreviousVersion") if State.get("Previous") and os.path.isdir(State["Previous"]) else None
		return {
			"Version": AppVersion,
			"Running": Running,
			"Bundled": os.environ.get("STARFETCH_BUNDLED") or (AppVersion if Running == "Built in" else None),
			"InstalledOn": State.get("InstalledOn") if Running != "Built in" else None,
			"Previous": Previous,
			"Pending": State.get("Version") if State.get("Version") and State.get("Version") != AppVersion and State.get("Active") else None,
			"Downloads": DownloadsDir(),
		}

	def CheckPackages(self):
		Candidates = []
		Bad = BadVersions(ReadUpdateState())
		for Path in FindPackages([DownloadsDir(), self._Settings["Folder"], OnlineDir()]):
			Info = InspectPackage(Path)
			# --> Note: a version that already failed to start isn't offered again; a newer package is
			if Info["Version"] and Info["Version"] not in Bad and ParseVersion(Info["Version"]) > ParseVersion(AppVersion):
				Candidates.append(Info)

		# --> Note: prefer the newest package that can actually be installed
		Candidates.sort(key=lambda Info: (Info["Ok"], ParseVersion(Info["Version"])), reverse=True)
		return Candidates[0] if Candidates else None

	# --> Online updates from GitHub <--
	def OnlineStatus(self):
		with self._Lock:
			return dict(self._Online, Supported=OnlineUpdates, Auto=bool(self._Settings.get("AutoUpdate", True)))

	def CheckOnline(self, Manual=True):
		if not OnlineUpdates:
			return self.OnlineStatus()

		with self._Lock:
			if self._OnlineBusy:
				return dict(self._Online)

			self._OnlineBusy = True

		threading.Thread(target=self._CheckOnline, args=(bool(Manual),), daemon=True).start()
		return self.OnlineStatus()

	def _SetOnline(self, **Changes):
		with self._Lock:
			self._Online.update(Changes)

	def _CheckOnline(self, Manual):
		# --> Note: reads the feed, downloads a newer package, checks it, and installs it so it starts next time (or now, with Switch now)
		try:
			self._SetOnline(State="Checking", Error=None)
			Request = urllib.request.Request(f"{UpdateFeed}?t={int(time.time())}", headers={"User-Agent": f"{AppName}/{AppVersion}", "Cache-Control": "no-cache"})
			with urllib.request.urlopen(Request, timeout=20) as Response:
				Feed = json.loads(Response.read().decode("utf-8"))

			Desktop = Feed.get("Desktop") or {}
			Version = str(Desktop.get("Version") or "")
			Checked = datetime.datetime.now().strftime("%b %d, %I:%M %p").replace(" 0", " ")
			self._SetOnline(Latest=Version, Notes=Desktop.get("Notes") or "", Checked=Checked)
			State = ReadUpdateState()
			if not Version or ParseVersion(Version) <= ParseVersion(AppVersion) or Version in BadVersions(State):
				self._SetOnline(State="Latest")
				if Manual:
					self._Notify("Ok", f"You're on the newest Starfetch ({AppVersion}).")
				return

			if State.get("Version") == Version and State.get("Active") and os.path.isfile(os.path.join(State["Active"], "app.py")):
				self._SetOnline(State="Ready")
				return

			os.makedirs(OnlineDir(), exist_ok=True)
			if not str(Desktop.get("Url") or "").startswith(UpdateHost):
				raise ValueError("the update link doesn't point at Starfetch's GitHub")

			Target = os.path.join(OnlineDir(), f"Starfetch-{Version}.zip")
			if not os.path.isfile(Target):
				self._SetOnline(State="Downloading")
				self._StartProgress("Package", f"Downloading Starfetch {Version}", 1, 2)
				try:
					Temp = DownloadFile(Desktop["Url"], Target, self._Downloader("Package"))
				finally:
					self._EndProgress("Package")

				Wanted = str(Desktop.get("Sha256") or "").lower()
				if Wanted:
					Digest = hashlib.sha256()
					with open(Temp, "rb") as File:
						for Chunk in iter(lambda: File.read(1 << 20), b""):
							Digest.update(Chunk)

					if Digest.hexdigest() != Wanted:
						os.remove(Temp)
						raise ValueError("the download was damaged (its checksum didn't match)")

				os.replace(Temp, Target)

			if not (self._Settings.get("AutoUpdate", True) or Manual):
				self._SetOnline(State="Found")
				return

			Info = self.InstallPackage(Target)
			if not Info.get("Ok"):
				Busy = "still downloading" in str(Info.get("Error"))
				self._SetOnline(State="Waiting" if Busy else "Error", Error=None if Busy else Info.get("Error"))
				return

			self._SetOnline(State="Ready")
			self._Notify("Ok", f"Starfetch {Version} is ready. Open Updates and press Switch now, or it starts by itself next time.")
			for Name in os.listdir(OnlineDir()):
				if Name != os.path.basename(Target):
					try:
						os.remove(os.path.join(OnlineDir(), Name))
					except OSError:
						pass
		except Exception as Error:
			self._SetOnline(State="Error", Error=CleanError(str(Error)))
			self._Log(f"Couldn't check for updates online: {Error}")
			if Manual:
				self._Notify("Error", f"Couldn't check for updates: {CleanError(str(Error))}")
		finally:
			with self._Lock:
				self._OnlineBusy = False

	def _OnlineWatch(self):
		# --> Note: checks a little after start, then every few hours, for as long as this version is the one running
		time.sleep(8)
		while getattr(self._Window, "_js_api", self) is self:
			if self._Settings.get("AutoUpdate", True):
				self.CheckOnline(Manual=False)

			Waited = 0
			Every = 300 if self._Online.get("State") == "Waiting" else OnlineCheckEvery
			while Waited < Every and getattr(self._Window, "_js_api", self) is self:
				time.sleep(30)
				Waited += 30

	def ChoosePackage(self):
		Kind = webview.FileDialog.OPEN if hasattr(webview, "FileDialog") else webview.OPEN_DIALOG
		Result = self._Window.create_file_dialog(Kind, directory=DownloadsDir(), file_types=("Starfetch package (*.zip)", "All files (*.*)"))
		if not Result:
			return None

		return InspectPackage(Result[0] if isinstance(Result, (list, tuple)) else Result)

	def InstallPackage(self, Path):
		Info = InspectPackage(Path)
		if not Info["Ok"]:
			return Info

		if ParseVersion(Info["Version"]) <= ParseVersion(AppVersion):
			Info.update({"Ok": False, "Error": f"That package is version {Info['Version']}, and you already have {AppVersion}."})
			return Info

		with self._Lock:
			if self._Current:
				Info.update({"Ok": False, "Error": "Something is still downloading. Let it finish or cancel it, then install the update."})
				return Info

		self._StartProgress("Package", f"Installing Starfetch {Info['Version']}", 1, 2)
		try:
			InstallPackageFiles(Path, Info, self._Downloader("Package"))
			self._Log(f"Installed Starfetch {Info['Version']} from {Info['Name']}.")
		except Exception as Error:
			Info.update({"Ok": False, "Error": f"Couldn't install it: {Error}"})
		finally:
			self._EndProgress("Package")

		return Info

	def ApplyUpdate(self):
		with self._Lock:
			if self._Current:
				return {"Ok": False, "Error": "Something is still downloading. Let it finish or cancel it, then switch."}

		State = ReadUpdateState()
		Folder = State.get("Active")
		Version = State.get("Version")
		if not Folder or not os.path.isfile(os.path.join(Folder, "app.py")):
			return {"Ok": False, "Error": "There's no installed update to switch to."}

		# --> Note: without the live folder or pywebview's API slot, fall back to a quick restart
		if not self._Window or not self._LivePath or not hasattr(self._Window, "_js_api"):
			return {"Ok": False, "Restart": True}

		OldModule = sys.modules.get(self.__class__.__module__)
		try:
			Spec = importlib.util.spec_from_file_location("app", os.path.join(Folder, "app.py"))
			Module = importlib.util.module_from_spec(Spec)
			Spec.loader.exec_module(Module)
			New = Module.Api(self._YtDlp, self._Gallery)
		except Exception as Error:
			RollBackState(State)
			self._Log(f"Starfetch {Version} couldn't start: {Error}")
			return {"Ok": False, "Error": f"Starfetch {Version} couldn't start ({Error}), so you're still on {AppVersion}. It won't be offered again until you install a newer package."}

		# --> Note: carry over the finished queue and the log, renumbering the new log lines after the old ones
		with self._Lock:
			New._Items = [Item for Item in self._Items if Item["Status"] in ("Done", "Failed", "Cancelled")]
			for Line in New._Logs:
				Line["Id"] += self._LogCounter

			New._Logs = (self._Logs + New._Logs)[-LogLimit:]
			New._LogCounter += self._LogCounter

		New._Window = self._Window
		New._LivePath = self._LivePath
		New._OpenPage = "Updates"
		New._Notify("Ok", f"Updated to Starfetch {Version}. No restart needed.")
		try:
			os.makedirs(AppDir, exist_ok=True)
			with open(BootMarkerPath, "w") as File:
				File.write(Version or "")

			CopyUi(Module.UiPath, os.path.dirname(self._LivePath))
		except Exception as Error:
			if os.path.exists(BootMarkerPath):
				os.remove(BootMarkerPath)

			RollBackState(State)
			return {"Ok": False, "Error": f"Couldn't switch to the new screens ({Error}), so you're still on {AppVersion}."}

		New._Log(f"Switched from Starfetch {AppVersion} to {Version} without restarting.")
		self._Window._js_api = New
		sys.modules["app"] = Module
		self._Window.load_url(FreshUrl(self._Window, self._LivePath))
		threading.Timer(25, self._CheckSwitch, args=(New, State, OldModule)).start()
		return {"Ok": True, "Version": Version}

	def _RescueSwitch(self):
		# --> Note: versions before 1.4.6 switch by loading the same address again, which Windows ignores, so this version loads itself
		for _ in range(100):
			if getattr(self, "_Window", None) is not None:
				break

			time.sleep(0.1)

		for Wait in (1.5, 4):
			time.sleep(Wait)
			if self._Started or not self._Window or getattr(self._Window, "_js_api", None) is not self:
				return

			try:
				self._Window.load_url(FreshUrl(self._Window, self._LivePath))
			except Exception:
				return

	def _CheckSwitch(self, New, State, OldModule):
		# --> Note: the new screens clear the marker when they load; if they never did, go back to this version
		if not os.path.exists(BootMarkerPath):
			return

		try:
			os.remove(BootMarkerPath)
			RollBackState(State)
			CopyUi(UiPath, os.path.dirname(self._LivePath))
		except Exception:
			pass

		with self._Lock:
			self._Items, self._Logs, self._LogCounter = New._Items, New._Logs, New._LogCounter

		if OldModule:
			sys.modules["app"] = OldModule

		self._Window._js_api = self
		self._Notify("Error", f"Starfetch {State.get('Version')} didn't load properly, so it went back to {AppVersion}.")
		self._Log(f"Starfetch {State.get('Version')} didn't load its screens in time, went back to {AppVersion}.")
		self._Window.load_url(FreshUrl(self._Window, self._LivePath))

	def _CleanOldUpdates(self, Keep):
		CleanOldUpdates(Keep)

	def RollBack(self):
		State = ReadUpdateState()
		Previous = State.get("Previous")
		if Previous and os.path.isdir(Previous):
			WriteUpdateState({"Active": Previous, "Version": State.get("PreviousVersion"), "InstalledOn": State.get("InstalledOn"), "Previous": None})
		else:
			WriteUpdateState({"Active": None, "Version": None, "Previous": None})

		self._Log("Going back to the previous version.")
		return self.RestartApp()

	def RestartApp(self):
		with self._Lock:
			if self._Current:
				self._Notify("Error", "Something is still downloading. Restart when it's done.")
				return False

		Flags = (subprocess.DETACHED_PROCESS | subprocess.CREATE_NEW_PROCESS_GROUP) if os.name == "nt" else 0
		Command = [sys.executable, *sys.argv[1:]] if getattr(sys, "frozen", False) else [sys.executable, *sys.argv]
		subprocess.Popen(Command, close_fds=True, creationflags=Flags, cwd=os.getcwd(), env=FreshEnv())
		threading.Timer(0.4, lambda: [Window.destroy() for Window in list(webview.windows)]).start()
		return True

	def _GifImportStep(self, Step, Percent):
		with self._Lock:
			self._GifImporting = {"Busy": Step is not None, "Step": Step, "Percent": round(Percent, 1)}

	def GifImportStatus(self):
		with self._Lock:
			return dict(self._GifImporting)

	def _GifImport(self, Paths, Names=None, Options=None, Report=None):
		if not self._FfmpegPath:
			return {"Frames": [], "Errors": ["ffmpeg is missing, so GIFs can't be made. See Diagnostics."]}

		Report = Report or self._GifImportStep
		try:
			return self._GifImportRun(Paths, Names, Options, Report)
		finally:
			Report(None, 100)

	def _GifImportRun(self, Paths, Names, Options, Report):
		Options = Options or {}
		try:
			Fps = max(1, min(50, int(Options.get("VideoFps") or 10)))
			Width = int(Options.get("VideoWidth", 480) if Options.get("VideoWidth", "") != "" else 480)
		except ValueError:
			Fps, Width = 10, 480

		Notes = []
		Names = Names or {}
		Sources = []
		Errors = []
		Folder = os.path.join(GifWorkDir, "frames")

		for Path in Paths:
			Label = Names.get(Path, os.path.basename(Path))
			if Path.lower().endswith(".zip"):
				try:
					Unpack = os.path.join(GifWorkDir, "zip", uuid.uuid4().hex[:8])
					with zipfile.ZipFile(Path) as Archive:
						for Member in Archive.infolist():
							Base = os.path.basename(Member.filename)
							if Member.is_dir() or not Base or Base.startswith(".") or os.path.splitext(Base)[1].lower() not in GifImageExtensions | GifVideoExtensions:
								continue

							Destination = os.path.join(Unpack, f"{len(Sources):05d}-{Base}")
							os.makedirs(Unpack, exist_ok=True)
							with Archive.open(Member) as Input, open(Destination, "wb") as Output:
								shutil.copyfileobj(Input, Output)

							Sources.append((Destination, f"{Label} / {Base}", Member.filename))
				except zipfile.BadZipFile:
					Errors.append(f"{Label}: not a valid zip file.")

				continue

			Sources.append((Path, Label, Label))

		# --> Note: like ezgif, files are ordered by name; drag them around afterwards to change it
		Sources.sort(key=lambda Entry: NaturalKey(Entry[2]))
		Frames = []

		Clips = {}

		for Index, (Path, Label, _) in enumerate(Sources):
			IsVideo = os.path.splitext(Path)[1].lower() in GifVideoExtensions
			# --> Note: each file gets an equal share of the bar; a video fills its share as ffmpeg reads it
			Share = 100 / max(1, len(Sources))
			Step = f"Reading {os.path.basename(Label)}" + (f" ({Index + 1} of {len(Sources)})" if len(Sources) > 1 else "")
			Report(Step, Index * Share)
			try:
				if IsVideo:
					Clip = self._GifReadClip(Path, Label, Fps, Width, Start=float(Options.get("VideoStart") or 0), OnPercent=lambda Percent, Base=Index * Share, Step=Step: Report(Step, Base + Percent * Share / 100))
					Clips[Clip["Id"]] = {Key: Clip[Key] for Key in ("Id", "Name", "Fps", "Native")}
					Frames.extend(Clip["Frames"])
					Notes.append(Clip["Note"])
					continue

				Found, _ = ImportImage(self._FfmpegPath, Path, Folder)
				Frames.extend(self._GifRegister(Found, Path, Label))
			except Exception as Error:
				Errors.append(f"{Label}: this file couldn't be read as {'a video' if IsVideo else 'an image'} ({Error}).")

		if Errors:
			for Line in Errors:
				self._Log(f"GIF maker: {Line}")

		return {"Frames": Frames, "Errors": Errors, "Notes": Notes, "Clips": Clips}

	def _GifRegister(self, Found, Path, Label, ClipId=None):
		Frames = []
		for Frame in Found:
			Frame["Name"] = Frame["Name"].replace(os.path.basename(Path), Label, 1) if Label else Frame["Name"]
			Frame["Source"] = os.path.splitext(os.path.basename(Label.split(" / ")[-1] if " / " in Label else Label))[0]
			self._GifFrames[Frame["Id"]] = Frame
			Frames.append({Key: Frame[Key] for Key in ("Id", "Name", "Width", "Height", "Delay")} | {"Thumb": ThumbUrl(Frame["Thumb"]), "Clip": ClipId})

		return Frames

	def _GifReadClip(self, Path, Label, Fps, Width, ClipId=None, Start=0, OnPercent=None):
		# --> Note: a video stays linked to its file, so its frame rate can change later and the length stays the same
		ClipId = ClipId or uuid.uuid4().hex[:8]
		Old = self._GifClips.get(ClipId)
		Native = Old and Old.get("Native")
		Start = Old.get("Start", 0) if Old else Start
		Asked = Fps
		if Native:
			Fps = max(1, min(Fps, math.ceil(Native - 0.01)))

		Video = {"Fps": Fps, "Width": Width if Width > 0 else 0, "Start": Start}
		Found, Total = ImportImage(self._FfmpegPath, Path, os.path.join(GifWorkDir, "frames"), Video, OnPercent)
		Native = Video.get("Native") or Native
		if Native and Fps > math.ceil(Native - 0.01):
			Fps = max(1, math.ceil(Native - 0.01))
			Video = {"Fps": Fps, "Width": Width if Width > 0 else 0, "Start": Start}
			Found, Total = ImportImage(self._FfmpegPath, Path, os.path.join(GifWorkDir, "frames"), Video, OnPercent)

		self._GifClips[ClipId] = {"Id": ClipId, "Path": Path, "Label": Label, "Width": Width, "Fps": Fps, "Native": Native, "Name": os.path.basename(Label), "Start": Start}
		Size = f"up to {Width}px wide" if Width > 0 else "full size"
		Clock = f"{int(Start // 60)}:{Start % 60:04.1f}".replace(".0", "") if Start else ""
		if Start and Total and Total > Start + GifVideoSeconds + 0.5:
			Long = f", {GifVideoSeconds} seconds from {Clock}"
		elif Start:
			Long = f", from {Clock}"
		else:
			Long = f", the first {GifVideoSeconds} seconds of it" if Total and Total > GifVideoSeconds + 0.5 else ""

		Capped = f" (the video itself is only {Native:g} fps)" if Asked > Fps else ""
		Note = f"{os.path.basename(Label)}: took {len(Found)} frames at {Fps} per second{Capped}, {Size}{Long}."
		return {"Id": ClipId, "Name": os.path.basename(Label), "Fps": Fps, "Native": Native, "Frames": self._GifRegister(Found, Path, Label, ClipId), "Note": Note}

	def GifClipFps(self, ClipId, Fps):
		Clip = self._GifClips.get(ClipId)
		if not Clip or not os.path.isfile(Clip["Path"]):
			return {"Ok": False, "Error": "That video isn't available any more, so its frame rate can't change. Add it again."}

		try:
			Step = f"Reading {Clip['Name']} at {max(1, min(50, int(Fps)))} fps"
			self._GifImportStep(Step, 0)
			Result = self._GifReadClip(Clip["Path"], Clip["Label"], max(1, min(50, int(Fps))), Clip["Width"], ClipId, OnPercent=lambda Percent: self._GifImportStep(Step, Percent))
		except Exception as Error:
			return {"Ok": False, "Error": f"Couldn't read the video again: {Error}"}
		finally:
			self._GifImportStep(None, 100)

		return {"Ok": True, "Clip": {Key: Result[Key] for Key in ("Id", "Name", "Fps", "Native")}, "Frames": Result["Frames"], "Note": Result["Note"]}

	def GifAddLink(self, Url, Options=None, Start=0):
		# --> Note: links go through the normal downloader (sign-in, fallbacks and all) into a private folder, then into the maker
		Url = (Url or "").strip()
		if not re.match(r"^https?://", Url, re.I):
			Url = "https://" + Url if re.match(r"^[\w.-]+\.[a-z0-9]{2,}(?::\d+)?/", Url, re.I) else ""

		if not Url:
			return {"Ok": False, "Error": "Paste a link that starts with http:// or https://."}

		Kind = SiteOf(Url) or "Video"
		if Kind in GallerySites and not self._Gallery:
			return {"Ok": False, "Error": "gallery-dl is missing. Open Diagnostics and press Update."}

		if Kind not in GallerySites and not self._YtDlp:
			return {"Ok": False, "Error": "yt-dlp is missing. Open Diagnostics and press Update yt-dlp."}

		try:
			Start = max(0.0, float(Start or 0))
		except (TypeError, ValueError):
			Start = 0.0

		Id = uuid.uuid4().hex[:10]
		Choice = dict(self._Settings, Folder=os.path.join(GifWorkDir, "links", Id), Mode="Video", Quality="720", Container="mp4", Scope="Video", SkipExisting=False, Subtitles=False, Thumbnail=False, Template="Title", PlaylistFolder=False, ChannelFolder=False)
		for Prefix in ("X", "Tt", "Ig"):
			Choice.update({f"{Prefix}Scope": "Post", f"{Prefix}Media": "All", f"{Prefix}Skip": False, f"{Prefix}AccountFolder": False, f"{Prefix}Limit": "All", f"{Prefix}Since": "Any"})

		Choice.update(TtAudio=False, TtSubtitles=False)
		with self._Lock:
			self._Items.append({
				"Id": Id, "Kind": Kind, "Url": NormalizeLink(Url, Kind), "Title": SiteLabel(Url, Kind) if Kind in GallerySites else None,
				"Current": None, "Uploader": None, "Thumbnail": None, "Status": "Queued", "Step": None, "Percent": None, "Speed": None, "Eta": None,
				"Size": None, "Part": None, "Error": None, "Path": None, "Files": [], "Channel": None, "Tab": None, "Skipped": 0, "Note": None, "SignIn": None,
				"Choice": Choice, "Gif": {"Options": dict(Options or {}), "Start": Start},
			})
			if not self._Worker:
				self._CancelEvent.clear()
				self._Worker = threading.Thread(target=self._WorkLoop, daemon=True)
				self._Worker.start()

		self._Log(f"GIF maker: fetching {Url}")
		return {"Ok": True, "Id": Id}

	def _GifLinkRetryWhole(self, Item):
		# --> Note: a part-download that came back empty or unreadable is tried once more as the whole video
		if not Item["Gif"].get("Ranged") or Item["Gif"].get("Whole"):
			return False

		self._Log("GIF maker: the part download didn't work, getting the whole video instead")
		with self._Lock:
			Item["Gif"].update({"Whole": True, "Ranged": False})
			Item.update({"Status": "Queued", "Error": None, "Percent": None, "Step": None, "Files": [], "Part": None, "Skipped": 0, "Note": None})

		return True

	def _GifLinkDone(self, Item):
		Wanted = GifImageExtensions | GifVideoExtensions
		Files = [Path for Path in dict.fromkeys(Item["Files"]) if os.path.isfile(Path) and os.path.getsize(Path) > 1024 and os.path.splitext(Path)[1].lower() in Wanted]
		if Item["Status"] != "Cancelled" and not Files and self._GifLinkRetryWhole(Item):
			return

		if Item["Status"] != "Done" or not Files:
			with self._Lock:
				if Item["Status"] == "Done":
					Item.update({"Status": "Failed", "Error": Item.get("Note") or "Nothing came back from that link that the GIF maker can use."})

			return

		with self._Lock:
			Item.update({"Status": "Processing", "Step": "Reading frames", "Percent": None})

		# --> Note: a ranged download already starts at the chosen time; other files are read from it
		Options = dict(Item["Gif"]["Options"], VideoStart=0 if Item["Gif"].get("Ranged") else Item["Gif"]["Start"])
		def Report(Step, Percent):
			with self._Lock:
				Item.update({"Step": "Reading frames", "Percent": Percent if Step else None})

		Result = self._GifImport(Files, Options=Options, Report=Report)
		if not Result["Frames"] and self._GifLinkRetryWhole(Item):
			return

		with self._Lock:
			if Result["Frames"]:
				Item.update({"Status": "Done", "Step": None})
				Item["Gif"]["Result"] = Result
			else:
				Item.update({"Status": "Failed", "Error": "; ".join(Result.get("Errors") or []) or "Couldn't read any frames from it."})

	def GifLinkTake(self, Id):
		with self._Lock:
			Item = next((Entry for Entry in self._Items if Entry["Id"] == Id and Entry.get("Gif")), None)
			if not Item or "Result" not in Item["Gif"]:
				return None

			self._Items.remove(Item)
			return Item["Gif"]["Result"]

	def GifChooseFiles(self, Options=None):
		Kind = webview.FileDialog.OPEN if hasattr(webview, "FileDialog") else webview.OPEN_DIALOG
		Patterns = ";".join(f"*{Extension}" for Extension in sorted(GifImageExtensions | GifVideoExtensions)) + ";*.zip"
		Result = self._Window.create_file_dialog(Kind, directory=self._Settings["Folder"], allow_multiple=True, file_types=(f"Images videos and zips ({Patterns})", "All files (*.*)"))
		if not Result:
			return None

		return self._GifImport(list(Result) if isinstance(Result, (list, tuple)) else [Result], Options=Options)

	def GifAddData(self, Files, Options=None):
		# --> Note: dropped or pasted files arrive as base64 from the page
		Folder = os.path.join(GifWorkDir, "dropped", uuid.uuid4().hex[:8])
		os.makedirs(Folder, exist_ok=True)
		Paths = []
		Names = {}

		for Index, File in enumerate(Files):
			Name = re.sub(r"[^\w.\- ]", "_", File.get("Name") or f"pasted-{Index + 1}.png")[:120]
			Path = os.path.join(Folder, f"{Index:04d}-{Name}")
			with open(Path, "wb") as Output:
				Output.write(base64.b64decode(File["Data"].split(",", 1)[-1]))

			Paths.append(Path)
			Names[Path] = File.get("Name") or Name

		return self._GifImport(Paths, Names, Options)

	def GifStart(self, Options, Frames):
		with self._Lock:
			if self._GifJob.get("Busy"):
				return False

			self._GifJob = {"Busy": True, "Step": "Getting frames ready", "Percent": 0, "Result": None, "Error": None}

		threading.Thread(target=self._GifMake, args=(Options, Frames), daemon=True).start()
		return True

	def GifStatus(self):
		with self._Lock:
			return dict(self._GifJob)

	def _GifStep(self, Step, Percent):
		with self._Lock:
			self._GifJob.update({"Step": Step, "Percent": Percent})

	def _GifMake(self, Options, Frames):
		try:
			Result = self._GifBuild(Options, Frames)
			with self._Lock:
				self._GifJob.update({"Busy": False, "Result": Result, "Percent": 100})
		except Exception as Error:
			self._Log(f"GIF maker: {Error}")
			with self._Lock:
				self._GifJob.update({"Busy": False, "Error": str(Error)})

	def _GifBuild(self, Options, Frames):
		Ffmpeg = self._FfmpegPath
		if not Ffmpeg:
			raise RuntimeError("ffmpeg is missing, so GIFs can't be made.")

		Active = [Frame for Frame in Frames if not Frame.get("Skip") and Frame.get("Id") in self._GifFrames]
		if not Active:
			raise RuntimeError("There are no frames to use. Add some images, or un-skip a few frames.")

		Run = os.path.join(GifWorkDir, "make", datetime.datetime.now().strftime("%H%M%S-") + uuid.uuid4().hex[:4])
		Temp, Sequence = self._GifRender(Options, Active, Run, self._GifStep)
		Folder = self._ExportDir()
		# --> Note: named after the file the first frame came from, like clip.mp4 -> clip.gif
		Stem = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "_", self._GifFrames[Active[0]["Id"]].get("Source") or "").strip(" .")
		Stem = Stem or "Starfetch GIF " + datetime.datetime.now().strftime("%Y-%m-%d %H.%M.%S")
		Final = os.path.join(Folder, f"{Stem}.gif")
		Copy = 2
		while os.path.exists(Final):
			Final = os.path.join(Folder, f"{Stem} ({Copy}).gif")
			Copy += 1

		shutil.move(Temp, Final)
		shutil.rmtree(Run, ignore_errors=True)
		return self._GifSaved(Final, Sequence)

	def _GifRender(self, Options, Active, Run, Report=None):
		# --> Note: frames to a finished GIF in the Run folder; used for making it and for estimating its size
		Ffmpeg = self._FfmpegPath
		Report = Report or (lambda Step, Percent: None)
		os.makedirs(Run, exist_ok=True)
		Sizes = [(self._GifFrames[Frame["Id"]]["Width"], self._GifFrames[Frame["Id"]]["Height"]) for Frame in Active]
		Mixed = len(set(Sizes)) > 1
		Crop = Options.get("Resize", "Smallest") == "Smallest"
		Gravity = Options.get("Gravity", "Center") if Options.get("Gravity") in GifCrop else "Center"
		if not Mixed:
			Width, Height = Sizes[0]
		elif Crop:
			Width, Height = min(Size[0] for Size in Sizes), min(Size[1] for Size in Sizes)
		else:
			Width, Height = max(Size[0] for Size in Sizes), max(Size[1] for Size in Sizes)

		Output = None
		try:
			Output = int(Options.get("Width") or 0) or None
		except ValueError:
			pass

		if Output:
			Output = max(16, min(GifMaxSide, Output))

		Box = GifCropBox(Options.get("Crop"), Width, Height)
		Final = Box[0] if Box else Width
		Scale = str(Options.get("Scale") or "100")
		if Scale != "Custom":
			# --> Note: the size is a percentage of the frames (after cropping); Custom uses the width in pixels instead
			try:
				Percent = max(1.0, min(400.0, float(Scale)))
			except ValueError:
				Percent = 100.0

			Output = None if Percent == 100 else max(16, min(GifMaxSide, round(Final * Percent / 100 / 2) * 2))

		# --> Frames: put every frame onto the same canvas
		Normal = {}
		Unique = list(dict.fromkeys(Frame["Id"] for Frame in Active))

		for Index, Id in enumerate(Unique):
			Frame = self._GifFrames[Id]
			if (Frame["Width"], Frame["Height"]) == (Width, Height):
				Chain = "format=rgba"
			elif Crop:
				X, Y = GifCrop[Gravity]
				Chain = f"scale={Width}:{Height}:force_original_aspect_ratio=increase:flags=lanczos,crop={Width}:{Height}:{X}:{Y},format=rgba"
			else:
				X, Y = GifPad[Gravity]
				Chain = f"format=rgba,pad={Width}:{Height}:{X}:{Y}:color=0x00000000"

			if Box:
				Chain += f",crop={Box[0]}:{Box[1]}:{Box[2]}:{Box[3]}"

			if Output and Output != Final:
				Chain += f",scale={Output}:-1:flags=lanczos"

			Normal[Id] = os.path.join(Run, f"n{Index:05d}.png")
			RunFfmpeg(Ffmpeg, ["-i", Frame["Path"], "-vf", Chain, "-frames:v", "1", "-y", Normal[Id]])
			Report(f"Getting frames ready ({Index + 1} of {len(Unique)})", 5 + 55 * (Index + 1) / len(Unique))

		Default = max(2, int(Options.get("Delay") or 20))
		Sequence = [(Normal[Frame["Id"]], max(2, int(Frame.get("Delay") or Default))) for Frame in Active]

		# --> Crossfade: blended frames between each pair
		if Options.get("Crossfade") and len(Sequence) > 1:
			Count = max(2, min(20, int(Options.get("FadeFrames") or 10)))
			FadeDelay = max(2, int(Options.get("FadeDelay") or 6))
			Faded = []
			Pairs = len(Sequence) if not Options.get("NoFadeLast") else len(Sequence) - 1

			for Index, (Path, Delay) in enumerate(Sequence):
				Faded.append((Path, Delay))
				if Index >= Pairs:
					continue

				Next = Sequence[(Index + 1) % len(Sequence)][0]

				for Step in range(1, Count + 1):
					Blend = os.path.join(Run, f"x{Index:05d}-{Step:02d}.png")
					Opacity = Step / (Count + 1)
					RunFfmpeg(Ffmpeg, ["-i", Next, "-i", Path, "-filter_complex", f"[0:v]format=rgba[a];[1:v]format=rgba[b];[a][b]blend=all_mode=normal:all_opacity={Opacity:.4f},format=rgba", "-frames:v", "1", "-y", Blend])
					Faded.append((Blend, FadeDelay))

				Report(f"Blending crossfades ({Index + 1} of {Pairs})", 60 + 20 * (Index + 1) / Pairs)

			Sequence = Faded

		# --> Encode
		Report(f"Making the GIF ({len(Sequence)} frames)", 85)
		# --> Note: numbered copies at a fixed rate keep one GIF frame per entry; exact delays are written afterwards
		Numbered = os.path.join(Run, "seq")
		os.makedirs(Numbered, exist_ok=True)
		for Index, (Path, _) in enumerate(Sequence):
			shutil.copyfile(Path, os.path.join(Numbered, f"{Index:05d}.png"))

		Temp = os.path.join(Run, "out.gif")
		Step = f"Making the GIF ({len(Sequence)} frames)"
		EncodeGif(Ffmpeg, os.path.join(Numbered, "%05d.png"), [Delay for _, Delay in Sequence], Temp, Options.get("Colors"), Options.get("Dither"), Options.get("Loop"), bool(Options.get("FrameColors")), bool(Options.get("NoStack")), lambda Percent: Report(Step, 85 + Percent * 0.14))
		return Temp, Sequence

	def GifEstimate(self, Options, Frames, Id):
		# --> Note: builds short runs of real frames with the same settings and scales up; newer requests make older ones stop early
		with self._Lock:
			self._EstimateId = Id

		with self._EstimateLock:
			if self._EstimateId != Id:
				return {"Id": Id, "Stale": True}

			Active = [Frame for Frame in Frames if not Frame.get("Skip") and Frame.get("Id") in self._GifFrames]
			if not Active or not self._FfmpegPath:
				return {"Id": Id, "Size": 0}

			Count = len(Active)
			Plain = dict(Options, Crossfade=False)
			Run = os.path.join(GifWorkDir, "estimate", uuid.uuid4().hex[:6])
			try:
				if Count <= 16:
					Temp, _ = self._GifRender(Plain, Active, Run)
					Size = os.path.getsize(Temp)
				else:
					# --> Note: the first frame of a GIF is stored whole, the rest mostly as changes, so measure both
					Starts = sorted({min(Count - 6, max(0, int(Count * Share) - 3)) for Share in (0.15, 0.5, 0.85)})
					Firsts, Changes = [], []
					for Start in Starts:
						if self._EstimateId != Id:
							return {"Id": Id, "Stale": True}

						Part = Active[Start:Start + 6]
						Single, _ = self._GifRender(Plain, Part[:1], os.path.join(Run, f"a{Start}"))
						Whole, _ = self._GifRender(Plain, Part, os.path.join(Run, f"b{Start}"))
						Firsts.append(os.path.getsize(Single))
						Changes.append(max(0, os.path.getsize(Whole) - os.path.getsize(Single)) / (len(Part) - 1))

					Size = sum(Firsts) / len(Firsts) + sum(Changes) / len(Changes) * (Count - 1)

				if Options.get("Crossfade") and Count > 1:
					# --> Note: blended frames change every pixel, so count them like full frames at most
					Fades = max(2, min(20, int(Options.get("FadeFrames") or 10))) * (Count - (1 if Options.get("NoFadeLast") else 0))
					Size += Fades * (Size / Count) * 1.6
			except Exception as Error:
				return {"Id": Id, "Error": str(Error)}
			finally:
				shutil.rmtree(Run, ignore_errors=True)

			return {"Id": Id, "Size": int(Size), "Exact": Count <= 16 and not Options.get("Crossfade")}

	def _GifSaved(self, Final, Sequence):
		Ffmpeg = self._FfmpegPath
		Size = os.path.getsize(Final)
		self._GifKeep(Final)
		Width, Height = ImageSize(Ffmpeg, Final)
		with self._Lock:
			self._History.insert(0, {
				"Id": uuid.uuid4().hex[:10],
				"Title": os.path.splitext(os.path.basename(Final))[0],
				"Path": Final,
				"Url": "Made with the GIF maker",
				"Mode": "GIF",
				"Thumbnail": pathlib.Path(Final).as_uri(),
				"Date": datetime.datetime.now().isoformat(timespec="seconds"),
			})

		self._Persist()
		self._Log(f"GIF maker: saved {os.path.basename(Final)} ({len(Sequence)} frames, {Size // 1024} KB)")
		return {
			"Path": Final,
			"Name": os.path.basename(Final),
			"Size": Size,
			"Width": Width,
			"Height": Height,
			"Frames": len(Sequence),
			"Duration": sum(Delay for _, Delay in Sequence) / 100,
			"Preview": DataUrl(Final, "image/gif") if Size < 40 * 1024 * 1024 else pathlib.Path(Final).as_uri(),
		}

	def _GifKeep(self, Final):
		# --> Note: a private copy of each made GIF, so "Save a copy" and "Edit" still work if the saved file gets deleted or moved
		try:
			os.makedirs(GifKeepDir, exist_ok=True)
			Kept = os.path.join(GifKeepDir, f"{uuid.uuid4().hex[:10]}.gif")
			shutil.copyfile(Final, Kept)
			self._GifKept[os.path.normcase(os.path.abspath(Final))] = Kept
			Old = sorted((os.path.join(GifKeepDir, Name) for Name in os.listdir(GifKeepDir)), key=os.path.getmtime)
			for Extra in Old[:-8]:
				os.remove(Extra)
		except OSError:
			pass

	def _GifSource(self, Path):
		if Path and os.path.isfile(Path):
			return Path

		Kept = self._GifKept.get(os.path.normcase(os.path.abspath(Path or "")))
		return Kept if Kept and os.path.isfile(Kept) else None

	def GifSaveAs(self, Path):
		Source = self._GifSource(Path)
		if not Source:
			return {"Ok": False, "Error": "That GIF isn't around any more, so there's nothing to copy. Press Make a GIF! to make it again."}

		Folder = os.path.dirname(Path) if os.path.isdir(os.path.dirname(Path)) else self._ExportDir()
		Kind = webview.FileDialog.SAVE if hasattr(webview, "FileDialog") else webview.SAVE_DIALOG
		Result = self._Window.create_file_dialog(Kind, directory=Folder, save_filename=os.path.basename(Path), file_types=("GIF image (*.gif)",))
		if not Result:
			return None

		Target = Result[0] if isinstance(Result, (list, tuple)) else Result
		if not Target.lower().endswith(".gif"):
			Target += ".gif"

		try:
			if os.path.abspath(Source) != os.path.abspath(Target):
				shutil.copyfile(Source, Target)
		except OSError as Error:
			return {"Ok": False, "Error": f"Couldn't save it there: {Error.strerror or Error}"}

		self._GifKept[os.path.normcase(os.path.abspath(Target))] = self._GifKept.get(os.path.normcase(os.path.abspath(Path)), Source)
		self._Log(f"GIF maker: saved a copy to {Target}")
		return {"Ok": True, "Path": Target, "Name": os.path.basename(Target)}

	def GifOpen(self, Path):
		# --> Note: if the saved GIF was deleted, open the kept copy instead and say so
		Source = self._GifSource(Path)
		if not Source:
			self._Notify("Error", "That GIF isn't around any more. Press Make a GIF! to make it again.")
			return False

		if Source != Path:
			self._Notify("Info", "The saved GIF was deleted or moved, so this opens Starfetch's own copy. Use Save a copy as… to save it again.")

		return self.Open(Source)

	def GifReveal(self, Path):
		if not os.path.isfile(Path):
			self._Notify("Info", "That GIF was deleted or moved from the folder. Use Save a copy as… to save it again.")

		return self.Reveal(Path)

	def GifClear(self):
		with self._Lock:
			self._GifFrames = {}
			self._GifClips = {}

		shutil.rmtree(GifWorkDir, ignore_errors=True)
		return True

	# --> GIF editor: every tool turns the current version into a new one, so undo is just stepping back
	def _EditDir(self):
		Folder = os.path.join(GifWorkDir, "edit", uuid.uuid4().hex[:10])
		os.makedirs(Folder, exist_ok=True)
		return Folder

	def _EditDoc(self):
		Edit = self._Edit
		return Edit["Docs"][Edit["Index"]] if Edit["Docs"] else None

	def _EditFinish(self, Folder, Delays, Base=None):
		# --> Note: frames are Folder/00000.png, 00001.png...; this measures them and makes the preview GIF
		Count = len([Name for Name in os.listdir(Folder) if re.fullmatch(r"\d{5}\.png", Name)])
		if not Count:
			raise RuntimeError("nothing came out of that")

		if Count != len(Delays):
			raise RuntimeError(f"expected {len(Delays)} frames but got {Count}")

		Width, Height = ImageSize(self._FfmpegPath, os.path.join(Folder, "00000.png"))
		Doc = {"Dir": Folder, "Count": Count, "Delays": [max(2, int(Delay)) for Delay in Delays], "Width": Width, "Height": Height}
		Doc["Gif"] = os.path.join(Folder, "preview.gif")
		EncodeGif(self._FfmpegPath, os.path.join(Folder, "%05d.png"), Doc["Delays"], Doc["Gif"], self._Edit["Colors"], self._Edit["Dither"], self._Edit["Loop"], False, self._Edit["NoStack"], lambda Percent: self._EditStep(60 + Percent * 0.4))
		Doc["Size"] = os.path.getsize(Doc["Gif"])
		return Doc

	def _EditPush(self, Doc):
		Edit = self._Edit
		for Old in Edit["Docs"][Edit["Index"] + 1:]:
			shutil.rmtree(Old["Dir"], ignore_errors=True)

		Edit["Docs"] = Edit["Docs"][:Edit["Index"] + 1] + [Doc]
		while len(Edit["Docs"]) > 25:
			shutil.rmtree(Edit["Docs"].pop(0)["Dir"], ignore_errors=True)

		Edit["Index"] = len(Edit["Docs"]) - 1

	def _EditCopyFrames(self, Doc, Order, Folder):
		for Index, Source in enumerate(Order):
			Target = os.path.join(Folder, f"{Index:05d}.png")
			Path = os.path.join(Doc["Dir"], f"{Source:05d}.png")
			try:
				os.link(Path, Target)
			except OSError:
				shutil.copyfile(Path, Target)

	def _BaseFor(self, Doc, Tool):
		# --> Note: right after the same kind of change, work from the version before it, so values are always of the original
		Base = Doc.get("From") if Doc.get("Step") == Tool and Tool in EditReplaceTools else None
		return Base if Base is not None and any(Entry is Base for Entry in self._Edit["Docs"]) else Doc

	def EditState(self):
		Doc = self._EditDoc()
		Edit = self._Edit
		State = {"Features": self._FfmpegFeatures, "Fonts": self._Fonts, "Loaded": bool(Doc)}
		if not Doc:
			return State

		return State | {
			"Name": Edit["Name"],
			"Width": Doc["Width"],
			"Height": Doc["Height"],
			"ResizeFrom": {"Width": self._BaseFor(Doc, "Resize")["Width"], "Height": self._BaseFor(Doc, "Resize")["Height"]},
			"BaseDuration": sum(self._BaseFor(Doc, "Speed")["Delays"]) / 100,
			"Last": {"Tool": Doc.get("Step"), "Options": Doc.get("Options") or {}},
			"Frames": Doc["Count"],
			"Delays": Doc["Delays"],
			"Duration": sum(Doc["Delays"]) / 100,
			"Size": Doc["Size"],
			"Loop": Edit["Loop"],
			"Colors": Edit["Colors"],
			"Dither": Edit["Dither"],
			"NoStack": Edit["NoStack"],
			"Preview": DataUrl(Doc["Gif"], "image/gif") if Doc["Size"] < 40 * 1024 * 1024 else pathlib.Path(Doc["Gif"]).as_uri(),
			"CanUndo": Edit["Index"] > 0,
			"CanRedo": Edit["Index"] < len(Edit["Docs"]) - 1,
			"Steps": [Old.get("Step", "Opened") for Old in Edit["Docs"][:Edit["Index"] + 1]],
		}

	def EditOpen(self, Path=None, Options=None):
		if not Path:
			Kind = webview.FileDialog.OPEN if hasattr(webview, "FileDialog") else webview.OPEN_DIALOG
			Patterns = ";".join(f"*{Extension}" for Extension in sorted(GifImageExtensions | GifVideoExtensions))
			Result = self._Window.create_file_dialog(Kind, directory=self._Settings["Folder"], file_types=(f"GIFs images and videos ({Patterns})", "All files (*.*)"))
			if not Result:
				return None

			Path = Result[0] if isinstance(Result, (list, tuple)) else Result

		Path = self._GifSource(Path) or Path
		return self._EditStart("Open", {"Path": Path, "Name": os.path.basename(Path), **(Options or {})})

	def EditOpenData(self, File, Options=None):
		Folder = os.path.join(GifWorkDir, "dropped", uuid.uuid4().hex[:8])
		os.makedirs(Folder, exist_ok=True)
		Name = re.sub(r"[^\w.\- ]", "_", File.get("Name") or "dropped.gif")[:120]
		Path = os.path.join(Folder, Name)
		with open(Path, "wb") as Output:
			Output.write(base64.b64decode(File["Data"].split(",", 1)[-1]))

		return self._EditStart("Open", {"Path": Path, "Name": File.get("Name") or Name, **(Options or {})})

	def EditApply(self, Tool, Options):
		return self._EditStart(Tool, Options or {})

	def _EditStep(self, Percent):
		with self._Lock:
			if self._EditJob.get("Busy"):
				self._EditJob["Percent"] = round(max(self._EditJob.get("Percent") or 0, Percent), 1)

	def _EditStart(self, Tool, Options):
		with self._Lock:
			if self._EditJob.get("Busy"):
				return False

			self._EditJob = {"Busy": True, "Tool": Tool, "Error": None, "Percent": 0}

		threading.Thread(target=self._EditWork, args=(Tool, Options), daemon=True).start()
		return True

	def EditStatus(self):
		with self._Lock:
			Job = dict(self._EditJob)

		if not Job.get("Busy") and Job.get("Done"):
			Job["State"] = self.EditState()
			with self._Lock:
				self._EditJob["Done"] = False

		return Job

	def _EditWork(self, Tool, Options):
		try:
			if not self._FfmpegPath:
				raise RuntimeError("ffmpeg is missing, so GIFs can't be edited. See Diagnostics.")

			Base = self._BaseFor(self._EditDoc(), Tool) if Tool in EditReplaceTools and self._EditDoc() else None
			Doc = self._EditTool(Tool, Options, Base)
			Doc.update({"Step": Tool, "Options": Options, "From": Base})
			if Tool == "Open":
				for Old in self._Edit["Docs"]:
					shutil.rmtree(Old["Dir"], ignore_errors=True)

				self._Edit.update({"Docs": [], "Index": -1})

			self._EditPush(Doc)
			with self._Lock:
				self._EditJob.update({"Busy": False, "Done": True})
		except Exception as Error:
			self._Log(f"GIF editor ({Tool}): {Error}")
			with self._Lock:
				self._EditJob.update({"Busy": False, "Error": f"{Tool} didn't work: {Error}"})

	def EditUndo(self):
		if self._Edit["Index"] > 0:
			self._Edit["Index"] -= 1

		return self.EditState()

	def EditRedo(self):
		if self._Edit["Index"] < len(self._Edit["Docs"]) - 1:
			self._Edit["Index"] += 1

		return self.EditState()

	def EditClose(self):
		for Old in self._Edit["Docs"]:
			shutil.rmtree(Old["Dir"], ignore_errors=True)

		self._Edit.update({"Docs": [], "Index": -1})
		return self.EditState()

	def _EditTool(self, Tool, O, Base=None):
		Ffmpeg = self._FfmpegPath
		Doc = Base or self._EditDoc()
		Folder = self._EditDir()
		Frames = lambda: os.path.join(Folder, "%05d.png")
		Range = lambda: (max(1, int(O.get("From") or 1)), min(Doc["Count"], int(O.get("To") or Doc["Count"])))
		Enable = lambda: ":enable='between(n,{},{})'".format(Range()[0] - 1, Range()[1] - 1)

		def Filter(Graph, Extra=None):
			RunFfmpegProgress(Ffmpeg, ["-framerate", "100", "-i", os.path.join(Doc["Dir"], "%05d.png"), *(Extra or []), "-filter_complex", Graph, "-map", "[out]", "-fps_mode", "passthrough", "-start_number", "0", "-y", Frames()], Doc["Count"] / 100, lambda Percent: self._EditStep(Percent * 0.6))
			return self._EditFinish(Folder, Doc["Delays"])

		if Tool == "Open":
			Path = O["Path"]
			IsVideo = os.path.splitext(Path)[1].lower() in GifVideoExtensions
			Video = {"Fps": max(1, min(50, int(O.get("VideoFps") or 10))), "Width": int(O.get("VideoWidth", 480) if O.get("VideoWidth", "") != "" else 480)} if IsVideo else None
			Found, _ = ImportImage(Ffmpeg, Path, os.path.join(GifWorkDir, "frames"), Video, lambda Percent: self._EditStep(Percent * 0.6))
			for Index, Frame in enumerate(Found):
				shutil.move(Frame["Path"], os.path.join(Folder, f"{Index:05d}.png"))

			Loop = 0
			if Path.lower().endswith(".gif"):
				Head = open(Path, "rb").read(4096)
				At = Head.find(b"NETSCAPE2.0")
				# --> Note: the loop count sits two bytes into the block after "NETSCAPE2.0"; it counts repeats, so plays = repeats + 1
				Repeats = Head[At + 13] | Head[At + 14] << 8 if At >= 0 else None
				Loop = 1 if Repeats is None else (0 if Repeats == 0 else Repeats + 1)

			self._Edit.update({"Name": os.path.splitext(os.path.basename(O.get("Name") or Path))[0], "Loop": Loop, "Colors": 256, "Dither": "Floyd", "NoStack": False})
			return self._EditFinish(Folder, [Frame["Delay"] or 10 for Frame in Found])

		if not Doc:
			raise RuntimeError("open a GIF first")

		if Tool == "Resize":
			Width = int(O.get("Width") or 0)
			Height = int(O.get("Height") or 0)
			if Width <= 0 and Height <= 0:
				raise RuntimeError("enter a width or a height")

			Method = {"Lanczos": "lanczos", "Bicubic": "bicubic", "Nearest": "neighbor"}.get(O.get("Method"), "lanczos")
			return Filter(f"[0:v]format=rgba,scale={Width if Width > 0 else -1}:{Height if Height > 0 else -1}:flags={Method},format=rgba[out]")

		if Tool == "Crop":
			X, Y, W, H = (max(0, int(O.get(Key) or 0)) for Key in ("X", "Y", "W", "H"))
			W = min(W, Doc["Width"] - X)
			H = min(H, Doc["Height"] - Y)
			if W < 2 or H < 2:
				raise RuntimeError("the crop area is too small")

			return Filter(f"[0:v]format=rgba,crop={W}:{H}:{X}:{Y}[out]")

		if Tool == "Rotate":
			Turn = O.get("Turn")
			Chains = {"Right": "transpose=1", "Left": "transpose=2", "Half": "transpose=1,transpose=1", "FlipH": "hflip", "FlipV": "vflip"}
			if Turn in Chains:
				return Filter(f"[0:v]format=rgba,{Chains[Turn]},format=rgba[out]")

			Angle = float(O.get("Angle") or 0)
			return Filter(f"[0:v]format=rgba,rotate={Angle}*PI/180:ow=rotw({Angle}*PI/180):oh=roth({Angle}*PI/180):c=none,format=rgba[out]")

		if Tool == "Reverse":
			Order = list(range(Doc["Count"] - 1, -1, -1))
			Delays = Doc["Delays"][::-1]
			if O.get("Mode") == "Boomerang":
				Back = list(range(Doc["Count"] - 2, 0, -1))
				Order = list(range(Doc["Count"])) + Back
				Delays = Doc["Delays"] + [Doc["Delays"][Index] for Index in Back]

			self._EditCopyFrames(Doc, Order, Folder)
			return self._EditFinish(Folder, Delays)

		if Tool == "Speed":
			self._EditCopyFrames(Doc, range(Doc["Count"]), Folder)
			if O.get("Mode") == "Set":
				Delays = [int(O.get("Delay") or 10)] * Doc["Count"]
			else:
				Percent = max(1.0, float(O.get("Percent") or 100))
				Delays = [max(2, round(Delay * 100 / Percent)) for Delay in Doc["Delays"]]

			return self._EditFinish(Folder, Delays)

		if Tool == "Optimize":
			Order, Delays = [], []
			Every = int(O.get("DropEvery") or 0)
			Previous = None

			for Index in range(Doc["Count"]):
				Path = os.path.join(Doc["Dir"], f"{Index:05d}.png")
				Same = False
				if O.get("Dedupe") and Previous:
					Same = open(Path, "rb").read() == open(Previous, "rb").read()

				Dropped = Every >= 2 and Index % Every == Every - 1
				if (Same or Dropped) and Delays:
					Delays[-1] += Doc["Delays"][Index]
				else:
					Order.append(Index)
					Delays.append(Doc["Delays"][Index])

				Previous = Path

			self._Edit.update({"Colors": max(2, min(256, int(O.get("Colors") or 256))), "Dither": O.get("Dither") or "Floyd", "NoStack": bool(O.get("NoStack")), "Loop": int(O.get("Loop") or 0)})
			self._EditCopyFrames(Doc, Order, Folder)
			return self._EditFinish(Folder, Delays)

		if Tool == "Effects":
			Parts = EffectParts(O)
			if not Parts:
				raise RuntimeError("pick at least one effect")

			return Filter(KeepAlpha(",".join(["format=rgba"] + Parts)))

		if Tool == "Text":
			if not self._FfmpegFeatures.get("Text"):
				raise RuntimeError("this copy of ffmpeg can't draw text")

			Text = (O.get("Text") or "").strip("\n")
			if not Text.strip():
				raise RuntimeError("type some text first")

			TextFile = os.path.join(Folder, "text.txt")
			with open(TextFile, "w", encoding="utf-8") as File:
				File.write(Text)

			Draw = TextFilter(O, TextFile, self._Fonts[0]["Path"] if self._Fonts else "")
			return Filter(f"[0:v]format=rgba,{Draw}{Enable()},format=rgba[out]")

		if Tool == "Censor":
			X, Y, W, H = (max(0, int(O.get(Key) or 0)) for Key in ("X", "Y", "W", "H"))
			W = max(2, min(W, Doc["Width"] - X))
			H = max(2, min(H, Doc["Height"] - Y))
			Strength = max(1, int(O.get("Strength") or 10))
			Mode = O.get("Mode") or "Blur"
			if Mode == "Box":
				return Filter(f"[0:v]format=rgba,drawbox=x={X}:y={Y}:w={W}:h={H}:color={O.get('Color') or 'black'}@1:t=fill{Enable()}[out]")

			if Mode == "Pixelate":
				Cell = max(2, Strength)
				Inner = f"scale=max(1\\,iw/{Cell}):max(1\\,ih/{Cell}):flags=neighbor,scale={W}:{H}:flags=neighbor"
			else:
				Inner = f"gblur=sigma={Strength}"

			return Filter(f"[0:v]format=rgba,split[a][b];[b]crop={W}:{H}:{X}:{Y},{Inner},format=rgba[c];[a][c]overlay={X}:{Y}{Enable()}:format=auto,format=rgba[out]")

		if Tool == "Overlay":
			Path = O.get("Path")
			if not Path or not os.path.isfile(Path):
				raise RuntimeError("choose an image to put on top first")

			X, Y = int(O.get("X") or 0), int(O.get("Y") or 0)
			W = max(2, int(O.get("W") or 100))
			Opacity = max(0.0, min(1.0, float(O.get("Opacity") or 100) / 100))
			return Filter(f"[1:v]format=rgba,scale={W}:-1:flags=lanczos,colorchannelmixer=aa={Opacity:.3f}[o];[0:v]format=rgba[m];[m][o]overlay={X}:{Y}{Enable()}:shortest=1:format=auto,format=rgba[out]", ["-loop", "1", "-i", Path])

		if Tool == "Cut":
			Start, End = Range()
			Keep = O.get("Mode") == "Keep"
			Order = [Index for Index in range(Doc["Count"]) if (Start - 1 <= Index <= End - 1) == Keep]
			if not Order:
				raise RuntimeError("that would remove every frame")

			self._EditCopyFrames(Doc, Order, Folder)
			return self._EditFinish(Folder, [Doc["Delays"][Index] for Index in Order])

		raise RuntimeError(f"unknown tool {Tool}")

	# --> Video editor <--
	def _VideoEncoders(self):
		if self._Encoders is None:
			try:
				Flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0
				Text = subprocess.run([self._FfmpegPath, "-hide_banner", "-encoders"], capture_output=True, text=True, errors="replace", creationflags=Flags).stdout
				self._Encoders = set(re.findall(r"^\s*[VAS][\w.]{5}\s+(\S+)", Text, re.M))
			except Exception:
				self._Encoders = set()

		return self._Encoders

	def _VideoCompile(self, Ops):
		# --> Note: turns the list of edits into one ffmpeg filter graph, tracking the size, length and sound after each step
		Info = self._Video["Info"]
		Geometry = {"Width": Info["Width"], "Height": Info["Height"], "Duration": Info["Duration"], "Audio": Info["Audio"]}
		Lines, Extra, Counter, Inputs = [], [], [0], [0]
		Labels = {"V": "[0:v]", "A": "[0:a]" if Info["Audio"] else None}

		def New(Kind):
			Counter[0] += 1
			return f"[{Kind}{Counter[0]}]"

		def VideoStep(Chain):
			Out = New("v")
			Lines.append(f"{Labels['V']}{Chain}{Out}")
			Labels["V"] = Out

		def AudioStep(Chain):
			if Labels["A"]:
				Out = New("a")
				Lines.append(f"{Labels['A']}{Chain}{Out}")
				Labels["A"] = Out

		def Window(O):
			From = float(O.get("From") or 0)
			To = float(O.get("To") or 0)
			if From <= 0 and (To <= 0 or To >= Geometry["Duration"]):
				return ""

			return f":enable='between(t,{From:.3f},{To if To > 0 else Geometry['Duration'] + 1:.3f})'"

		def TrimTo(Start, End):
			VideoStep(f"trim=start={Start:.3f}:end={End:.3f},setpts=PTS-STARTPTS")
			AudioStep(f"atrim=start={Start:.3f}:end={End:.3f},asetpts=PTS-STARTPTS")
			Geometry["Duration"] = End - Start

		VideoStep("setsar=1")
		Before = []
		for Index, Op in enumerate(Ops):
			Tool, O = Op["Tool"], Op["Options"]
			Before.append(dict(Geometry))
			# --> Note: a setting-type change right after the same kind replaces it, so values are always of the original
			if self._VideoReplaced(Ops, Index):
				continue

			W0, H0 = Geometry["Width"], Geometry["Height"]
			if Tool == "Resize":
				Width, Height = int(float(O.get("Width") or 0)), int(float(O.get("Height") or 0))
				if Width <= 0 and Height <= 0:
					raise RuntimeError("enter a width or a height")

				Width = Width if Width > 0 else Height * W0 / H0
				Height = Height if Height > 0 else Width * H0 / W0
				Width, Height = Even(Width), Even(Height)
				Method = {"Lanczos": "lanczos", "Bicubic": "bicubic", "Nearest": "neighbor"}.get(O.get("Method"), "lanczos")
				VideoStep(f"scale={Width}:{Height}:flags={Method},setsar=1")
				Geometry.update(Width=Width, Height=Height)
			elif Tool == "Crop":
				X, Y = max(0, int(float(O.get("X") or 0))), max(0, int(float(O.get("Y") or 0)))
				W, H = Even(min(float(O.get("W") or W0), W0 - X)), Even(min(float(O.get("H") or H0), H0 - Y))
				W, H = min(W, W0 - X - (W0 - X) % 2), min(H, H0 - Y - (H0 - Y) % 2)
				if W < 2 or H < 2:
					raise RuntimeError("the crop area is too small")

				VideoStep(f"crop={W}:{H}:{X}:{Y}")
				Geometry.update(Width=W, Height=H)
			elif Tool == "Rotate":
				Turn = O.get("Turn")
				if Turn in ("Right", "Left"):
					VideoStep("transpose=1" if Turn == "Right" else "transpose=2")
					Geometry.update(Width=H0, Height=W0)
				elif Turn in ("Half", "FlipH", "FlipV"):
					VideoStep({"Half": "hflip,vflip", "FlipH": "hflip", "FlipV": "vflip"}[Turn])
				else:
					Angle = math.radians(float(O.get("Angle") or 0))
					W, H = Even(abs(W0 * math.cos(Angle)) + abs(H0 * math.sin(Angle))), Even(abs(W0 * math.sin(Angle)) + abs(H0 * math.cos(Angle)))
					VideoStep(f"rotate={Angle:.5f}:ow={W}:oh={H}:c=black")
					Geometry.update(Width=W, Height=H)
			elif Tool == "Reverse":
				# --> Note: reversing holds every frame in memory, so very long or big videos are refused
				Bytes = Geometry["Duration"] * min(60, Info["Fps"]) * W0 * H0 * 1.5
				if Bytes > 2.5e9:
					Most = 2.5e9 / (min(60, Info["Fps"]) * W0 * H0 * 1.5)
					raise RuntimeError(f"that's too long to reverse at this size (about {Most:.0f} s is the most). Trim it or make it smaller first")

				if O.get("Mode") == "Boomerang":
					A, B = New("v"), New("v")
					Lines.append(f"{Labels['V']}split{A}{B}")
					Back = New("v")
					Lines.append(f"{B}reverse{Back}")
					if Labels["A"]:
						C, D, Rear = New("a"), New("a"), New("a")
						Lines.append(f"{Labels['A']}asplit{C}{D}")
						Lines.append(f"{D}areverse{Rear}")
						Video, Audio = New("v"), New("a")
						Lines.append(f"{A}{C}{Back}{Rear}concat=n=2:v=1:a=1{Video}{Audio}")
						Labels.update(V=Video, A=Audio)
					else:
						Video = New("v")
						Lines.append(f"{A}{Back}concat=n=2:v=1:a=0{Video}")
						Labels["V"] = Video

					Geometry["Duration"] *= 2
				else:
					VideoStep("reverse")
					AudioStep("areverse")
			elif Tool == "Speed":
				Factor = max(0.1, min(10.0, float(O.get("Percent") or 100) / 100))
				VideoStep(f"setpts=PTS/{Factor:.5f}")
				AudioStep(Atempo(Factor))
				Geometry["Duration"] /= Factor
			elif Tool == "Effects":
				Parts = EffectParts(O)
				if not Parts:
					raise RuntimeError("pick at least one effect")

				VideoStep(",".join(Parts))
			elif Tool == "Text":
				if not self._FfmpegFeatures.get("Text"):
					raise RuntimeError("this copy of ffmpeg can't draw text")

				Text = (O.get("Text") or "").strip("\n")
				if not Text.strip():
					raise RuntimeError("type some text first")

				os.makedirs(os.path.join(VideoWorkDir, "text"), exist_ok=True)
				TextFile = os.path.join(VideoWorkDir, "text", hashlib.md5(Text.encode("utf-8")).hexdigest()[:12] + ".txt")
				with open(TextFile, "w", encoding="utf-8") as File:
					File.write(Text)

				VideoStep(TextFilter(O, TextFile, self._Fonts[0]["Path"] if self._Fonts else "") + Window(O))
			elif Tool == "Censor":
				X, Y = max(0, int(float(O.get("X") or 0))), max(0, int(float(O.get("Y") or 0)))
				W, H = max(2, min(int(float(O.get("W") or 2)), W0 - X)), max(2, min(int(float(O.get("H") or 2)), H0 - Y))
				Strength = max(1, int(float(O.get("Strength") or 10)))
				if O.get("Mode") == "Box":
					VideoStep(f"drawbox=x={X}:y={Y}:w={W}:h={H}:color={O.get('Color') or 'black'}@1:t=fill{Window(O)}")
				else:
					Inner = f"scale=max(2\\,iw/{Strength}):max(2\\,ih/{Strength}):flags=neighbor,scale={W}:{H}:flags=neighbor" if O.get("Mode") == "Pixelate" else f"gblur=sigma={Strength}"
					A, B, Patch, Out = New("v"), New("v"), New("v"), New("v")
					Lines.append(f"{Labels['V']}split{A}{B}")
					Lines.append(f"{B}crop={W}:{H}:{X}:{Y},{Inner}{Patch}")
					Lines.append(f"{A}{Patch}overlay={X}:{Y}{Window(O)}{Out}")
					Labels["V"] = Out
			elif Tool == "Overlay":
				Path = O.get("Path")
				if not Path or not os.path.isfile(Path):
					raise RuntimeError("choose an image to put on top first")

				Extra += ["-loop", "1", "-i", Path]
				Inputs[0] += 1
				Input = Inputs[0]
				X, Y = int(float(O.get("X") or 0)), int(float(O.get("Y") or 0))
				W = max(2, int(float(O.get("W") or 100)))
				Opacity = max(0.0, min(1.0, float(O.get("Opacity") or 100) / 100))
				Picture, Out = New("o"), New("v")
				Lines.append(f"[{Input}:v]format=rgba,scale={W}:-1:flags=lanczos,colorchannelmixer=aa={Opacity:.3f}{Picture}")
				Lines.append(f"{Labels['V']}{Picture}overlay={X}:{Y}:shortest=1{Window(O)}{Out}")
				Labels["V"] = Out
			elif Tool in ("Trim", "Cut"):
				Start = max(0.0, float(O.get("From") or 0))
				End = min(Geometry["Duration"], float(O.get("To") or Geometry["Duration"]))
				if End - Start < 0.05:
					raise RuntimeError("pick a longer part")

				if Tool == "Trim" or O.get("Mode") == "Keep":
					TrimTo(Start, End)
				elif Start <= 0.01 and End >= Geometry["Duration"] - 0.01:
					raise RuntimeError("that would remove the whole video")
				elif Start <= 0.01:
					TrimTo(End, Geometry["Duration"])
				elif End >= Geometry["Duration"] - 0.01:
					TrimTo(0, Start)
				else:
					# --> Note: removing a middle part keeps what is before and after it, joined together
					P, Q, P1, Q1 = New("v"), New("v"), New("v"), New("v")
					Lines += [f"{Labels['V']}split{P}{Q}", f"{P}trim=end={Start:.3f},setpts=PTS-STARTPTS{P1}", f"{Q}trim=start={End:.3f},setpts=PTS-STARTPTS{Q1}"]
					Video = New("v")
					if Labels["A"]:
						R, T, R1, T1, Audio = New("a"), New("a"), New("a"), New("a"), New("a")
						Lines += [f"{Labels['A']}asplit{R}{T}", f"{R}atrim=end={Start:.3f},asetpts=PTS-STARTPTS{R1}", f"{T}atrim=start={End:.3f},asetpts=PTS-STARTPTS{T1}", f"{P1}{R1}{Q1}{T1}concat=n=2:v=1:a=1{Video}{Audio}"]
						Labels.update(V=Video, A=Audio)
					else:
						Lines.append(f"{P1}{Q1}concat=n=2:v=1:a=0{Video}")
						Labels["V"] = Video

					Geometry["Duration"] -= End - Start
			elif Tool == "Audio":
				if O.get("Mute"):
					# --> Note: ffmpeg won't run with a sound chain left hanging, so it is sent nowhere
					if Labels["A"]:
						Lines.append(f"{Labels['A']}anullsink")

					Labels["A"] = None
					Geometry["Audio"] = False
				else:
					if not Labels["A"]:
						raise RuntimeError("this video has no sound")

					Volume = max(0.0, float(O.get("Volume") or 100) / 100)
					Parts = [f"volume={Volume:.3f}"] if abs(Volume - 1) > 0.001 else []
					FadeIn, FadeOut = max(0.0, float(O.get("FadeIn") or 0)), max(0.0, float(O.get("FadeOut") or 0))
					if FadeIn:
						Parts.append(f"afade=t=in:st=0:d={FadeIn:.2f}")

					if FadeOut:
						Parts.append(f"afade=t=out:st={max(0.0, Geometry['Duration'] - FadeOut):.2f}:d={FadeOut:.2f}")

					if not Parts:
						raise RuntimeError("change the volume or add a fade first")

					AudioStep(",".join(Parts))
			elif Tool == "AudioPart":
				# --> Note: the picture keeps running; only the sound in (or outside) the picked part changes
				if not Labels["A"]:
					raise RuntimeError("this video has no sound")

				Start = max(0.0, float(O.get("From") or 0))
				End = min(Geometry["Duration"], float(O.get("To") or Geometry["Duration"]))
				if End - Start < 0.02:
					raise RuntimeError("select a longer part of the sound")

				Inside = f"between(t,{Start:.3f},{End:.3f})"
				Mode = O.get("Mode")
				if Mode == "Silence":
					AudioStep(f"volume=0:enable='{Inside}'")
				elif Mode == "Keep":
					AudioStep(f"volume=0:enable='not({Inside})'")
				elif Mode == "Volume":
					AudioStep(f"volume={max(0.0, float(O.get('Volume') or 100) / 100):.3f}:enable='{Inside}'")
				else:
					raise RuntimeError("unknown sound change")
			elif Tool == "AudioShift":
				if not Labels["A"]:
					raise RuntimeError("this video has no sound")

				Shift = float(O.get("Ms") or 0) / 1000
				if abs(Shift) < 0.001:
					raise RuntimeError("enter how much to move the sound")

				# --> Note: later = silence in front; earlier = the start is dropped; either way the length stays the same
				Move = f"adelay={int(Shift * 1000)}:all=1" if Shift > 0 else f"atrim=start={-Shift:.3f},asetpts=PTS-STARTPTS"
				AudioStep(f"{Move},apad,atrim=end={Geometry['Duration']:.3f}")
			elif Tool == "Music":
				Path = O.get("Path")
				if not Path or not os.path.isfile(Path):
					raise RuntimeError("choose a sound file first")

				Extra += (["-stream_loop", "-1"] if O.get("Loop") else []) + ["-i", Path]
				Inputs[0] += 1
				Start = max(0.0, float(O.get("Start") or 0))
				Offset = max(0.0, float(O.get("Offset") or 0))
				Volume = max(0.0, float(O.get("Volume") or 100) / 100)
				Music = New("m")
				Chain = f"[{Inputs[0]}:a]aresample=48000,aformat=channel_layouts=stereo,atrim=start={Offset:.3f},asetpts=PTS-STARTPTS,volume={Volume:.3f}"
				if Start:
					Chain += f",adelay={int(Start * 1000)}:all=1"

				Lines.append(f"{Chain},apad,atrim=end={Geometry['Duration']:.3f}{Music}")
				if Labels["A"] and O.get("Mode") != "Replace":
					Base, Mixed = New("a"), New("a")
					Lines.append(f"{Labels['A']}aresample=48000,aformat=channel_layouts=stereo{Base}")
					Lines.append(f"{Base}{Music}amix=inputs=2:duration=first:normalize=0{Mixed}")
					Labels["A"] = Mixed
				else:
					if Labels["A"]:
						Lines.append(f"{Labels['A']}anullsink")

					Labels["A"] = Music

				Geometry["Audio"] = True
			elif Tool == "Fade":
				FadeIn, FadeOut = max(0.0, float(O.get("FadeIn") or 0)), max(0.0, float(O.get("FadeOut") or 0))
				if not FadeIn and not FadeOut:
					raise RuntimeError("set a fade in or a fade out")

				Parts = ([f"fade=t=in:st=0:d={FadeIn:.2f}"] if FadeIn else []) + ([f"fade=t=out:st={max(0.0, Geometry['Duration'] - FadeOut):.2f}:d={FadeOut:.2f}"] if FadeOut else [])
				VideoStep(",".join(Parts))
				AudioStep(",".join(([f"afade=t=in:st=0:d={FadeIn:.2f}"] if FadeIn else []) + ([f"afade=t=out:st={max(0.0, Geometry['Duration'] - FadeOut):.2f}:d={FadeOut:.2f}"] if FadeOut else [])))
			else:
				raise RuntimeError(f"unknown tool {Tool}")

		return {"Lines": Lines, "Extra": Extra, "Video": Labels["V"], "Audio": Labels["A"], "Geometry": Geometry, "Before": Before}

	def _VideoSame(self, First, Second):
		if First["Tool"] != Second["Tool"] or First["Tool"] not in VideoReplaceTools:
			return False

		# --> Note: removing the sound is its own kind of step, not a volume setting
		return not (First["Tool"] == "Audio" and (First["Options"].get("Mute") or Second["Options"].get("Mute")))

	def _VideoReplaced(self, Ops, Index):
		return Index + 1 < len(Ops) and self._VideoSame(Ops[Index], Ops[Index + 1])

	def _VideoRun(self, Ops, Target, Tail, Codec, Duration=None, Audio=True, Limit=None):
		# --> Note: one ffmpeg run from the original file through every edit; Tail adds the last filters (preview size, GIF colors…)
		Plan = self._VideoCompile(Ops)
		Lines = list(Plan["Lines"])
		Out = "[vout]"
		Lines.append(f"{Plan['Video']}{Tail or 'null'}{Out}")
		Maps = ["-map", Out]
		if Audio and Plan["Audio"]:
			Lines.append(f"{Plan['Audio']}anull[aout]")
			Maps += ["-map", "[aout]"]
		elif Plan["Audio"]:
			Lines.append(f"{Plan['Audio']}anullsink")

		# --> Note: the graph goes straight on the command line; newer ffmpeg (7.1+) no longer takes it from a file the old way
		Args = ["-i", self._Video["Source"], *Plan["Extra"], "-filter_complex", ";".join(Lines), *Maps, *(["-t", f"{Limit:.3f}"] if Limit else []), *Codec, "-y", Target]
		RunFfmpegProgress(self._FfmpegPath, Args, Duration or Plan["Geometry"]["Duration"], lambda Percent: self._VideoProgress(Percent))
		return Plan

	def _VideoProgress(self, Percent, Step=None):
		with self._Lock:
			self._VideoJob["Percent"] = round(Percent, 1)
			if Step:
				self._VideoJob["Step"] = Step

	def _VideoKey(self, Ops):
		return hashlib.md5((self._Video["Source"] + json.dumps(Ops, sort_keys=True)).encode("utf-8")).hexdigest()[:14]

	def _VideoProxy(self, Ops):
		# --> Note: a small, fast copy of the result for the player; the real save always starts from the original again
		Key = self._VideoKey(Ops)
		Path = self._Video["Proxies"].get(Key)
		if Path and os.path.isfile(Path):
			return Path

		if "libx264" not in self._VideoEncoders():
			raise RuntimeError("this copy of ffmpeg can't make MP4 video, so the video editor can't show previews")

		Path = os.path.join(VideoWorkDir, "proxy", f"{Key}.mp4")
		os.makedirs(os.path.dirname(Path), exist_ok=True)
		Tail = f"scale=w='min(iw,{VideoProxySide})':h='min(ih,{VideoProxySide})':force_original_aspect_ratio=decrease:flags=bilinear,scale=trunc(iw/2)*2:trunc(ih/2)*2,format=yuv420p"
		self._VideoRun(Ops, Path, Tail, ["-c:v", "libx264", "-preset", "ultrafast", "-crf", "28", "-g", "30", "-c:a", "aac", "-b:a", "96k", "-movflags", "+faststart"])
		self._Video["Proxies"][Key] = Path
		return Path

	def VideoState(self):
		Video = self._Video
		State = {"Features": self._FfmpegFeatures, "Fonts": self._Fonts, "Loaded": bool(Video["Source"]), "Mode": "Video"}
		if not Video["Source"]:
			return State

		Ops = Video["Ops"][:Video["Index"]]
		Plan = self._VideoCompile(Ops)
		Geometry = Plan["Geometry"]
		# --> Note: when the last step can be replaced, show the state from before that run of steps
		From = Geometry
		if Ops and Ops[-1]["Tool"] in VideoReplaceTools:
			Back = len(Ops) - 1
			while Back > 0 and self._VideoSame(Ops[Back - 1], Ops[Back]):
				Back -= 1

			From = Plan["Before"][Back]

		Proxy = Video["Proxies"].get(self._VideoKey(Ops))
		return State | {
			"Name": Video["Name"],
			"Width": Geometry["Width"],
			"Height": Geometry["Height"],
			"ResizeFrom": {"Width": From["Width"], "Height": From["Height"]} if Ops and Ops[-1]["Tool"] == "Resize" else {"Width": Geometry["Width"], "Height": Geometry["Height"]},
			"BaseDuration": round(From["Duration"], 3) if Ops and Ops[-1]["Tool"] == "Speed" else round(Geometry["Duration"], 3),
			"Last": {"Tool": Ops[-1]["Tool"], "Options": Ops[-1]["Options"]} if Ops else {"Tool": "Open", "Options": {}},
			"Duration": round(Geometry["Duration"], 3),
			"Audio": Geometry["Audio"],
			"Fps": Video["Info"]["Fps"],
			"Frames": max(1, round(Geometry["Duration"] * Video["Info"]["Fps"])),
			"Size": os.path.getsize(Video["Source"]) if os.path.isfile(Video["Source"]) else 0,
			"Preview": MediaUrl(Proxy) if Proxy else None,
			"PreviewKey": self._VideoKey(Ops),
			"CanUndo": Video["Index"] > 0,
			"CanRedo": Video["Index"] < len(Video["Ops"]),
			"Steps": ["Open"] + [Op["Tool"] for Op in Ops],
			"Encoders": {"WebM": "libvpx-vp9" in self._VideoEncoders(), "MP3": "libmp3lame" in self._VideoEncoders()},
		}

	def VideoOpen(self, Path=None, Options=None):
		if not Path:
			Kind = webview.FileDialog.OPEN if hasattr(webview, "FileDialog") else webview.OPEN_DIALOG
			Patterns = ";".join(f"*{Extension}" for Extension in sorted(GifVideoExtensions | {".gif"}))
			Result = self._Window.create_file_dialog(Kind, directory=self._Settings["Folder"], file_types=(f"Videos ({Patterns})", "All files (*.*)"))
			if not Result:
				return None

			Path = Result[0] if isinstance(Result, (list, tuple)) else Result

		return self._VideoStart("Open", {"Path": Path, "Name": os.path.basename(Path)})

	def VideoOpenData(self, File, Options=None):
		Folder = os.path.join(VideoWorkDir, "dropped", uuid.uuid4().hex[:8])
		os.makedirs(Folder, exist_ok=True)
		Name = re.sub(r"[^\w.\- ]", "_", File.get("Name") or "dropped.mp4")[:120]
		Path = os.path.join(Folder, Name)
		with open(Path, "wb") as Output:
			Output.write(base64.b64decode(File["Data"].split(",", 1)[-1]))

		return self._VideoStart("Open", {"Path": Path, "Name": File.get("Name") or Name})

	def VideoApply(self, Tool, Options):
		return self._VideoStart(Tool, Options or {})

	def VideoExport(self, Format="MP4", Options=None):
		return self._VideoStart("Export", dict(Options or {}, Format=Format))

	def VideoToMaker(self, Options=None):
		return self._VideoStart("ToMaker", Options or {})

	def VideoWaveform(self):
		# --> Note: a picture of the current sound for the Sound tool, made from the preview so it matches what plays
		Video = self._Video
		if not Video["Source"]:
			return None

		Ops = Video["Ops"][:Video["Index"]]
		if not self._VideoCompile(Ops)["Geometry"]["Audio"]:
			return None

		Proxy = self._VideoProxy(Ops)
		Picture = os.path.splitext(Proxy)[0] + "-wave.png"
		if not os.path.isfile(Picture):
			RunFfmpeg(self._FfmpegPath, ["-i", Proxy, "-filter_complex", "aformat=channel_layouts=mono,compand=gain=4,showwavespic=s=1400x160:colors=#8fd0ff:scale=sqrt", "-frames:v", "1", "-y", Picture])

		return DataUrl(Picture, "image/png")

	def VideoChooseAudio(self):
		Kind = webview.FileDialog.OPEN if hasattr(webview, "FileDialog") else webview.OPEN_DIALOG
		Patterns = ";".join(f"*{Extension}" for Extension in sorted(AudioExtensions | GifVideoExtensions))
		Result = self._Window.create_file_dialog(Kind, directory=self._Settings["Folder"], file_types=(f"Sound and video files ({Patterns})", "All files (*.*)"))
		if not Result:
			return None

		Path = Result[0] if isinstance(Result, (list, tuple)) else Result
		Flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0
		Text = subprocess.run([self._FfmpegPath, "-hide_banner", "-nostdin", "-i", Path], capture_output=True, text=True, errors="replace", creationflags=Flags).stderr
		if not re.search(r"Stream #\S+.*?Audio:", Text):
			return {"Error": f"{os.path.basename(Path)} has no sound in it."}

		Duration = re.search(r"Duration: (\d+):(\d+):([\d.]+)", Text)
		Seconds = int(Duration.group(1)) * 3600 + int(Duration.group(2)) * 60 + float(Duration.group(3)) if Duration else 0
		return {"Path": Path, "Name": os.path.basename(Path), "Duration": Seconds}

	def VideoChooseOverlay(self):
		return self.EditChooseOverlay()

	def VideoOverlayData(self, File):
		return self.EditOverlayData(File)

	def _VideoStart(self, Tool, Options):
		with self._Lock:
			if self._VideoJob.get("Busy"):
				return False

			self._VideoJob = {"Busy": True, "Tool": Tool, "Error": None, "Percent": 0, "Step": None}

		threading.Thread(target=self._VideoWork, args=(Tool, Options), daemon=True).start()
		return True

	def VideoStatus(self):
		with self._Lock:
			Job = dict(self._VideoJob)

		if not Job.get("Busy") and Job.get("Done"):
			Job["State"] = self.VideoState()
			with self._Lock:
				self._VideoJob["Done"] = False

		return Job

	def _VideoWork(self, Tool, O):
		try:
			if not self._FfmpegPath:
				raise RuntimeError("ffmpeg is missing, so videos can't be edited. See Diagnostics.")

			Video = self._Video
			Result = None
			if Tool == "Open":
				Path = O["Path"]
				if IsAnimatedWebp(Path):
					Path = self._WebpToVideo(Path)

				Info = ProbeVideo(self._FfmpegPath, Path)
				if Info["Duration"] <= 0:
					raise RuntimeError("that's a still picture, not a video" if os.path.splitext(Path)[1].lower() in GifImageExtensions - {".gif"} else "couldn't tell how long that video is")

				Old = dict(Video)
				Video.update({"Source": Path, "Name": os.path.splitext(os.path.basename(O.get("Name") or Path))[0], "Info": Info, "Ops": [], "Index": 0, "Proxies": {}})
				try:
					self._VideoProxy([])
				except Exception:
					Video.clear()
					Video.update(Old)
					raise

				self._Log(f"Video editor: opened {os.path.basename(Path)} ({Info['Width']}×{Info['Height']}, {Info['Duration']:.1f} s)")
			elif Tool == "Export":
				Result = self._VideoExport(O)
			elif Tool == "ToMaker":
				Result = self._VideoToMaker(O)
			else:
				if not Video["Source"]:
					raise RuntimeError("open a video first")

				if Tool in ("Overlay", "Music") and O.get("Path") and os.path.isfile(O["Path"]):
					# --> Note: keep a private copy of the picture or sound, so the edit still works if the original moves
					Kept = os.path.join(VideoWorkDir, "overlay", hashlib.md5(O["Path"].encode("utf-8")).hexdigest()[:10] + os.path.splitext(O["Path"])[1])
					os.makedirs(os.path.dirname(Kept), exist_ok=True)
					if not os.path.isfile(Kept):
						shutil.copyfile(O["Path"], Kept)

					O = dict(O, Path=Kept)

				Ops = Video["Ops"][:Video["Index"]] + [{"Tool": Tool, "Options": O}]
				self._VideoProxy(Ops)
				Video["Ops"] = Ops
				Video["Index"] = len(Ops)

			with self._Lock:
				self._VideoJob.update({"Busy": False, "Done": True, "Result": Result, "Percent": 100})
		except Exception as Error:
			self._Log(f"Video editor ({Tool}): {Error}")
			with self._Lock:
				self._VideoJob.update({"Busy": False, "Done": False, "Error": f"Couldn't do that: {CleanError(Error)}"})

	def _WebpToVideo(self, Path):
		# --> Note: ffmpeg can't play animated WebP, so its frames are rebuilt and saved as a high quality working video
		Folder = os.path.join(VideoWorkDir, "webp", uuid.uuid4().hex[:8])
		Frames, _, _ = UnpackWebp(self._FfmpegPath, Path, Folder, lambda Percent: self._VideoProgress(Percent * 0.7, "Unpacking the WebP"))
		List = os.path.join(Folder, "frames.txt")
		with open(List, "w", encoding="utf-8") as File:
			for Frame, Delay in Frames:
				File.write(f"file '{Frame.replace(chr(92), '/')}'\nduration {Delay / 100:.2f}\n")

			File.write(f"file '{Frames[-1][0].replace(chr(92), '/')}'\n")

		Target = os.path.join(Folder, SafeStem(os.path.splitext(os.path.basename(Path))[0], "animation") + ".mp4")
		# --> Note: see-through parts become black, since MP4 video has no transparency
		RunFfmpeg(self._FfmpegPath, ["-f", "concat", "-safe", "0", "-i", List, "-filter_complex", "color=black,format=rgba[b];[0:v]format=rgba[f];[b][f]scale2ref[b2][f2];[b2][f2]overlay=shortest=1,scale=trunc(iw/2)*2:trunc(ih/2)*2,format=yuv420p", "-fps_mode", "vfr", "-c:v", "libx264", "-preset", "veryfast", "-crf", "14", "-movflags", "+faststart", "-y", Target])
		return Target

	def _VideoExport(self, O):
		Video = self._Video
		Ops = Video["Ops"][:Video["Index"]]
		Format = O.get("Format") or "MP4"
		Encoders = self._VideoEncoders()
		Fps = int(O.get("Fps") or 0)
		Rate = f"fps={Fps}," if Fps else ""
		Crf, Preset = VideoQualities.get(O.get("Quality"), VideoQualities["Balanced"])
		Geometry = self._VideoCompile(Ops)["Geometry"]
		Target = float(O.get("TargetMB") or 0)
		Folder = self._ExportDir()
		Stem = SafeStem(Video["Name"], "Starfetch video") + " edited"
		if Format in ("MP4", "MOV"):
			if "libx264" not in Encoders:
				raise RuntimeError("this copy of ffmpeg can't make MP4 video")

			if Target > 0:
				# --> Note: a size goal sets the bitrate: the space left after the sound, spread over the length
				Bitrate = max(100, int((Target * 8192 * 0.96) / max(0.5, Geometry["Duration"]) - (160 if Geometry["Audio"] else 0)))
				Quality = ["-b:v", f"{Bitrate}k", "-maxrate", f"{int(Bitrate * 1.5)}k", "-bufsize", f"{Bitrate * 2}k", "-preset", "veryfast"]
			else:
				Quality = ["-crf", str(Crf), "-preset", Preset]

			Codec = ["-c:v", "libx264", *Quality, "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "160k", "-movflags", "+faststart"]
			Output = UniquePath(Folder, Stem, ".mp4" if Format == "MP4" else ".mov")
			self._VideoRun(Ops, Output, f"{Rate}format=yuv420p", Codec)
		elif Format == "WebM":
			if "libvpx-vp9" not in Encoders:
				raise RuntimeError("this copy of ffmpeg can't make WebM video")

			Codec = ["-c:v", "libvpx-vp9", "-crf", str(Crf + 10), "-b:v", "0", "-deadline", "good", "-cpu-used", "5", "-row-mt", "1", "-c:a", "libopus" if "libopus" in Encoders else "libvorbis", "-b:a", "128k"]
			Output = UniquePath(Folder, Stem, ".webm")
			self._VideoRun(Ops, Output, f"{Rate}format=yuv420p", Codec)
		elif Format == "GIF":
			Width = int(O.get("GifWidth") or 480)
			GifFps = int(O.get("GifFps") or 15)
			Output = UniquePath(Folder, Stem, ".gif")
			Tail = f"fps={GifFps},scale=w='min(iw,{Width})':h=-2:flags=lanczos,split[g1][g2];[g1]palettegen=stats_mode=diff[gp];[g2][gp]paletteuse=dither=bayer:bayer_scale=4"
			self._VideoRun(Ops, Output, Tail, ["-loop", "0"], Audio=False)
		elif Format == "MP3":
			if not Geometry["Audio"]:
				raise RuntimeError("there's no sound to save")

			if "libmp3lame" not in Encoders:
				raise RuntimeError("this copy of ffmpeg can't make MP3 files")

			Output = UniquePath(Folder, Stem, ".mp3")
			Plan = self._VideoCompile(Ops)
			Graph = ";".join(Plan["Lines"] + [f"{Plan['Video']}nullsink", f"{Plan['Audio']}anull[aout]"])
			RunFfmpegProgress(self._FfmpegPath, ["-i", Video["Source"], *Plan["Extra"], "-filter_complex", Graph, "-map", "[aout]", "-c:a", "libmp3lame", "-q:a", "2", "-y", Output], Geometry["Duration"], lambda Percent: self._VideoProgress(Percent))
		else:
			raise RuntimeError(f"unknown format {Format}")

		Size = os.path.getsize(Output)
		with self._Lock:
			self._History.insert(0, {"Id": uuid.uuid4().hex[:10], "Title": os.path.splitext(os.path.basename(Output))[0], "Path": Output, "Url": "Made with the video editor", "Mode": "Audio" if Format == "MP3" else "Video", "Thumbnail": None, "Date": datetime.datetime.now().isoformat(timespec="seconds")})
			del self._History[HistoryLimit:]

		self._Persist()
		self._Log(f"Video editor: saved {os.path.basename(Output)} ({Size // 1024} KB)")
		return {"Kind": "Export", "Path": Output, "Name": os.path.basename(Output), "Size": Size}

	def _VideoToMaker(self, O):
		# --> Note: renders the edit (up to the GIF maker's 60 seconds) and loads it into the GIF maker as a video
		Video = self._Video
		Ops = Video["Ops"][:Video["Index"]]
		Temp = os.path.join(GifWorkDir, "from-video", f"{SafeStem(Video['Name'], 'video')}.mp4")
		os.makedirs(os.path.dirname(Temp), exist_ok=True)
		Duration = min(self._VideoCompile(Ops)["Geometry"]["Duration"], GifVideoSeconds)
		self._VideoRun(Ops, Temp, "format=yuv420p", ["-c:v", "libx264", "-preset", "veryfast", "-crf", "18", "-an"], Duration=Duration, Audio=False, Limit=GifVideoSeconds)
		Result = self._GifImport([Temp], Options=O)
		if not Result["Frames"]:
			raise RuntimeError("; ".join(Result.get("Errors") or []) or "no frames came out")

		return {"Kind": "ToMaker", "Gif": Result}

	def VideoUndo(self):
		if self._Video["Index"] > 0:
			self._Video["Index"] -= 1
			self._VideoProxy(self._Video["Ops"][:self._Video["Index"]])

		return self.VideoState()

	def VideoRedo(self):
		if self._Video["Index"] < len(self._Video["Ops"]):
			self._Video["Index"] += 1
			self._VideoProxy(self._Video["Ops"][:self._Video["Index"]])

		return self.VideoState()

	def EditFrame(self, Index):
		# --> Note: one frame of the current version, for the timeline trim to show where a handle sits
		Doc = self._EditDoc()
		if not Doc:
			return None

		Index = max(0, min(Doc["Count"] - 1, int(Index or 0)))
		return {"Index": Index, "Image": DataUrl(os.path.join(Doc["Dir"], f"{Index:05d}.png"), "image/png")}

	def EditFrames(self, Indexes):
		# --> Note: several frames at once, so the trim can play just the picked part
		Doc = self._EditDoc()
		if not Doc:
			return {}

		Wanted = sorted({max(0, min(Doc["Count"] - 1, int(Index))) for Index in (Indexes or [])})[:600]
		return {Index: DataUrl(os.path.join(Doc["Dir"], f"{Index:05d}.png"), "image/png") for Index in Wanted}

	def EditChooseOverlay(self):
		Kind = webview.FileDialog.OPEN if hasattr(webview, "FileDialog") else webview.OPEN_DIALOG
		Result = self._Window.create_file_dialog(Kind, directory=self._Settings["Folder"], file_types=("Images (*.png;*.jpg;*.jpeg;*.webp;*.gif;*.bmp)", "All files (*.*)"))
		if not Result:
			return None

		Path = Result[0] if isinstance(Result, (list, tuple)) else Result
		return self._OverlayInfo(Path)

	def EditOverlayData(self, File):
		Folder = os.path.join(GifWorkDir, "overlay", uuid.uuid4().hex[:8])
		os.makedirs(Folder, exist_ok=True)
		Path = os.path.join(Folder, re.sub(r"[^\w.\- ]", "_", File.get("Name") or "overlay.png")[:120])
		with open(Path, "wb") as Output:
			Output.write(base64.b64decode(File["Data"].split(",", 1)[-1]))

		return self._OverlayInfo(Path)

	def _OverlayInfo(self, Path):
		Thumb = os.path.join(GifWorkDir, f"overlay-{uuid.uuid4().hex[:6]}.png")
		os.makedirs(GifWorkDir, exist_ok=True)
		RunFfmpeg(self._FfmpegPath, ["-i", Path, "-vf", "format=rgba,scale='min(iw,600)':-1", "-frames:v", "1", "-y", Thumb])
		Width, Height = ImageSize(self._FfmpegPath, Path)
		return {"Path": Path, "Name": os.path.basename(Path), "Width": Width, "Height": Height, "Preview": DataUrl(Thumb, "image/png")}

	def EditExport(self, Format="GIF", Options=None):
		Options = Options or {}
		Doc = self._EditDoc()
		if not Doc:
			return {"Ok": False, "Error": "Open a GIF first."}

		Folder = self._ExportDir()
		Extension = {"GIF": ".gif", "WebP": ".webp", "APNG": ".png", "MP4": ".mp4"}.get(Format, ".gif")
		Target = UniquePath(Folder, SafeStem(self._Edit["Name"]) + (" edited" if Format == "GIF" else ""), Extension)
		Plays = int(self._Edit["Loop"] or 0)
		try:
			if Format == "GIF":
				shutil.copyfile(Doc["Gif"], Target)
			elif Format == "WebP":
				# --> Note: built from the full-color frames, then each frame's exact duration is written in
				Quality = max(1, min(100, int(Options.get("Quality") or 80)))
				RunFfmpeg(self._FfmpegPath, ["-framerate", "100", "-i", os.path.join(Doc["Dir"], "%05d.png"), "-fps_mode", "passthrough", "-c:v", "libwebp_anim", "-lossless", "1" if Options.get("Lossless") else "0", "-q:v", str(Quality), "-loop", str(0 if Plays <= 0 else Plays), "-y", Target])
				if not PatchWebp(Target, Doc["Delays"]):
					self._Log("GIF editor: WebP frame count changed, kept ffmpeg's timing")
			elif Format == "APNG":
				RunFfmpeg(self._FfmpegPath, ["-framerate", "100", "-i", os.path.join(Doc["Dir"], "%05d.png"), "-fps_mode", "passthrough", "-f", "apng", "-plays", str(0 if Plays <= 0 else Plays), "-y", Target])
				if not PatchApng(Target, Doc["Delays"]):
					self._Log("GIF editor: APNG frame count changed, kept ffmpeg's timing")
			elif Format == "MP4":
				# --> Note: video needs a steady frame rate, so each frame is repeated once per 1/100 s it should show
				Steady = self._EditDir()
				Index = 0
				for Frame, Delay in enumerate(Doc["Delays"]):
					for _ in range(Delay):
						Path = os.path.join(Doc["Dir"], f"{Frame:05d}.png")
						try:
							os.link(Path, os.path.join(Steady, f"{Index:06d}.png"))
						except OSError:
							shutil.copyfile(Path, os.path.join(Steady, f"{Index:06d}.png"))

						Index += 1

				Background = Options.get("Background") or "white"
				try:
					RunFfmpeg(self._FfmpegPath, ["-framerate", "100", "-i", os.path.join(Steady, "%06d.png"), "-filter_complex", f"color=c={Background}:s={Doc['Width']}x{Doc['Height']}:r=100[bg];[bg][0:v]overlay=shortest=1:format=auto,scale=trunc(iw/2)*2:trunc(ih/2)*2,format=yuv420p[out]", "-map", "[out]", "-r", "50", "-c:v", "libx264", "-crf", "20", "-movflags", "+faststart", "-y", Target])
				finally:
					shutil.rmtree(Steady, ignore_errors=True)
		except Exception as Error:
			return {"Ok": False, "Error": f"Couldn't save as {Format}: {Error}"}

		Photo = Format in ("GIF", "WebP", "APNG")
		with self._Lock:
			self._History.insert(0, {"Id": uuid.uuid4().hex[:10], "Title": os.path.splitext(os.path.basename(Target))[0], "Path": Target, "Url": "Made with the GIF editor", "Mode": "GIF" if Photo else "Video", "Thumbnail": pathlib.Path(Target).as_uri() if Photo else None, "Date": datetime.datetime.now().isoformat(timespec="seconds")})

		self._Persist()
		self._Log(f"GIF editor: saved {os.path.basename(Target)}")
		return {"Ok": True, "Path": Target, "Name": os.path.basename(Target), "Size": os.path.getsize(Target)}

	def EditSplit(self):
		Doc = self._EditDoc()
		if not Doc:
			return {"Ok": False, "Error": "Open a GIF first."}

		Target = UniquePath(self._ExportDir(), SafeStem(self._Edit["Name"]) + " frames", "")
		os.makedirs(Target)
		Digits = max(3, len(str(Doc["Count"])))
		for Index in range(Doc["Count"]):
			shutil.copyfile(os.path.join(Doc["Dir"], f"{Index:05d}.png"), os.path.join(Target, f"{SafeStem(self._Edit['Name'])} {Index + 1:0{Digits}d}.png"))

		self._Log(f"GIF editor: saved {Doc['Count']} frames to {Target}")
		return {"Ok": True, "Path": Target, "Count": Doc["Count"]}

	def EditToMaker(self):
		# --> Note: hands the current frames to the GIF maker, where they can be reordered, retimed or skipped one by one
		Doc = self._EditDoc()
		if not Doc:
			return {"Frames": [], "Errors": ["Open a GIF first."]}

		Folder = os.path.join(GifWorkDir, "frames", "edit-" + uuid.uuid4().hex[:8])
		os.makedirs(Folder, exist_ok=True)
		Frames = []
		Kind, Codec, Side = ThumbOutput(self._FfmpegPath)
		RunFfmpeg(self._FfmpegPath, ["-framerate", "100", "-i", os.path.join(Doc["Dir"], "%05d.png"), "-vf", f"{ThumbScale(Side)},format=rgba", "-fps_mode", "passthrough", "-start_number", "0", *Codec, "-y", os.path.join(Folder, f"t%05d.{Kind}")])

		for Index in range(Doc["Count"]):
			Path = os.path.join(Folder, f"f{Index:05d}.png")
			shutil.copyfile(os.path.join(Doc["Dir"], f"{Index:05d}.png"), Path)
			Frame = {"Id": f"edit-{uuid.uuid4().hex[:6]}-{Index}", "Name": f"{self._Edit['Name']} #{Index + 1}", "Path": Path, "Thumb": os.path.join(Folder, f"t{Index:05d}.{Kind}"), "Width": Doc["Width"], "Height": Doc["Height"], "Delay": Doc["Delays"][Index], "Source": self._Edit["Name"]}
			self._GifFrames[Frame["Id"]] = Frame
			Frames.append({Key: Frame[Key] for Key in ("Id", "Name", "Width", "Height", "Delay")} | {"Thumb": ThumbUrl(Frame["Thumb"])})

		return {"Frames": Frames, "Errors": [], "Notes": [f"Sent {len(Frames)} frames to the GIF maker."]}

	def ArchiveCount(self):
		return CountArchive()

	def ClearArchive(self):
		try:
			if os.path.exists(ArchivePath):
				os.remove(ArchivePath)

			return True
		except OSError as Error:
			self._Notify("Error", f"Couldn't clear the list: {Error}")
			return False

	def ClearHistory(self):
		with self._Lock:
			self._History = []

		self._Persist()
		return True

	def Open(self, Path):
		try:
			OpenPath(Path)
			return True
		except Exception as Error:
			self._Notify("Error", f"Could not open it: {Error}")
			return False

	def Reveal(self, Path):
		try:
			if os.path.exists(Path):
				RevealPath(Path)
			else:
				OpenPath(os.path.dirname(Path) or self._Settings["Folder"])

			return True
		except Exception as Error:
			self._Notify("Error", f"Could not open the folder: {Error}")
			return False

	def SetFullscreen(self, On):
		# --> Note: the window goes full screen with the preview, and back when it closes
		Window = getattr(self, "_Window", None)
		if not Window or not hasattr(Window, "toggle_fullscreen") or bool(On) == getattr(self, "_Fullscreen", False):
			return False

		Window.toggle_fullscreen()
		self._Fullscreen = bool(On)
		return True

	def OpenMusic(self):
		OpenMusicApp()
		return True

	def OpenFolder(self, Path=None):
		Folder = Path or self._Settings["Folder"]
		os.makedirs(Folder, exist_ok=True)
		return self.Open(Folder)

	def _StartProgress(self, Task, Title, Step=1, Steps=1):
		with self._Lock:
			self._Progress[Task] = {"Title": Title, "Step": Step, "Steps": Steps, "Done": 0, "Total": 0, "Speed": 0, "Started": time.time()}

	def _MoveProgress(self, Task, Done, Total):
		with self._Lock:
			Entry = self._Progress.get(Task)
			if not Entry:
				return

			Took = time.time() - Entry["Started"]
			Entry.update({"Done": Done, "Total": Total, "Speed": Done / Took if Took > 0.3 else 0})

	def _EndProgress(self, Task):
		with self._Lock:
			self._Progress.pop(Task, None)

	def _Downloader(self, Task):
		return lambda Done, Total: self._MoveProgress(Task, Done, Total)

	def UpdateYtDlp(self):
		with self._Lock:
			if self._Updating:
				return False

			self._Updating = True

		threading.Thread(target=self._DoUpdate, daemon=True).start()
		return True

	def InstallDeno(self):
		with self._Lock:
			if self._InstallingDeno:
				return False

			self._InstallingDeno = True

		threading.Thread(target=self._DoInstallDeno, daemon=True).start()
		return True

	def _DoInstallDeno(self):
		Target = DenoTargets.get((platform.system(), platform.machine()))
		Temp = None
		try:
			if not Target:
				raise RuntimeError(f"no Deno build for {platform.system()} {platform.machine()}")

			self._Log("Downloading Deno from GitHub (about 45 MB)…")
			os.makedirs(DataDir, exist_ok=True)
			Name = "deno.exe" if os.name == "nt" else "deno"
			self._StartProgress("Deno", "Downloading Deno")
			Temp = DownloadFile(DenoUrl.format(Target), os.path.join(DataDir, Name), self._Downloader("Deno"))
			RequireSha256(Temp, PublishedSha256(DenoSumsUrl.format(Target)))
			self._StartProgress("Deno", "Unpacking Deno")
			with zipfile.ZipFile(Temp) as Archive:
				Archive.extract(Name, DataDir)

			Path = os.path.join(DataDir, Name)
			if os.name != "nt":
				os.chmod(Path, 0o755)

			self._JsRuntime = ("deno", Path)
			self._Log(f"Deno installed at {Path}")
			self._Notify("Ok", "Deno is installed. YouTube downloads are good to go.")
		except Exception as Error:
			self._Log(f"Deno install failed: {Error}")
			self._Notify("Error", f"Couldn't install Deno: {Error}")
		finally:
			if Temp and os.path.exists(Temp):
				os.remove(Temp)

			self._EndProgress("Deno")
			self._InstallingDeno = False

	def _DoUpdate(self):
		self._Log("Downloading the latest yt-dlp from GitHub…")
		Temp = None
		try:
			os.makedirs(DataDir, exist_ok=True)
			self._StartProgress("Engines", "Downloading yt-dlp", 1, 2)
			Temp = DownloadFile(YtDlpZipUrl, YtDlpZipPath, self._Downloader("Engines"))
			RequireSha256(Temp, PublishedSha256(YtDlpSumsUrl, "yt-dlp"))
			with zipfile.ZipFile(Temp) as Archive:
				Source = Archive.read("yt_dlp/version.py").decode("utf-8")

			Match = re.search(r"__version__\s*=\s*['\"]([^'\"]+)", Source)
			NewVersion = Match.group(1) if Match else "latest"
			os.replace(Temp, YtDlpZipPath)
			Temp = None
			self._Log(f"Saved yt-dlp {NewVersion}")
			if not self._YtDlp:
				self._YtDlp = ImportYtDlp()
				self._Notify("Ok", f"yt-dlp {NewVersion} is ready.")
			elif ParseVersion(NewVersion) > ParseVersion(self._YtDlpVersion()):
				self._Notify("Ok", f"yt-dlp {NewVersion} downloaded. Restart {AppName} to start using it.")
			else:
				self._Notify("Ok", f"You already have the latest yt-dlp ({NewVersion}).")

			self._LatestYtDlp = NewVersion
		except Exception as Error:
			self._Log(f"Update failed: {Error}")
			self._Notify("Error", f"Update failed: {Error}")
		finally:
			if Temp and os.path.exists(Temp):
				os.remove(Temp)

		try:
			self._UpdateGalleryDl()
		finally:
			self._EndProgress("Engines")
			self._Updating = False

	def _UpdateGalleryDl(self):
		# --> Note: gallery-dl ships as a pure-Python wheel on PyPI, and a wheel is a zip Python can import from
		self._Log("Checking PyPI for the latest gallery-dl…")
		self._StartProgress("Engines", "Checking gallery-dl", 2, 2)
		Temp = None
		try:
			Request = urllib.request.Request(GalleryPypiUrl, headers={"User-Agent": AppName})
			with urllib.request.urlopen(Request, timeout=30) as Response:
				Data = json.load(Response)

			NewVersion = Data["info"]["version"]
			Current = self._Gallery.version.__version__ if self._Gallery else "0"
			if ParseVersion(NewVersion) <= ParseVersion(Current):
				self._Log(f"gallery-dl {Current} is up to date.")
				return

			WheelEntry = next(Entry for Entry in Data["urls"] if Entry["packagetype"] == "bdist_wheel")
			Wheel = WheelEntry["url"]
			self._StartProgress("Engines", f"Downloading gallery-dl {NewVersion}", 2, 2)
			Temp = DownloadFile(Wheel, GalleryZipPath, self._Downloader("Engines"))
			RequireSha256(Temp, (WheelEntry.get("digests") or {}).get("sha256"))
			with zipfile.ZipFile(Temp) as Archive:
				Archive.getinfo("gallery_dl/__init__.py")

			os.replace(Temp, GalleryZipPath)
			Temp = None
			self._Log(f"Saved gallery-dl {NewVersion}")
			if not self._Gallery:
				self._Gallery = ImportGalleryDl()
				self._Notify("Ok", f"gallery-dl {NewVersion} is ready.")
			else:
				self._Notify("Ok", f"gallery-dl {NewVersion} downloaded. Restart {AppName} to start using it.")
		except Exception as Error:
			self._Log(f"gallery-dl update failed: {Error}")
			self._Notify("Error", f"gallery-dl update failed: {Error}")
		finally:
			if Temp and os.path.exists(Temp):
				os.remove(Temp)


# --> Starfetch Music: the PC player <--
# --> Note: a second window of this same program (started with --music). It plays your music folders, and keeps songs, likes,
# --> Note: playlists, edits and removed songs in step with Starfetch Music on your phone over your own Wi-Fi (nothing goes online)
MusicDir = os.path.join(DataDir, "music")
MusicTypes = (".mp3", ".m4a", ".aac", ".flac", ".wav", ".ogg", ".oga", ".opus", ".wma", ".aif", ".aiff", ".aifc", ".ape", ".wv", ".mka", ".alac")
# --> Note: codecs the window can play itself; anything else is turned into FLAC (nothing lost) the first time it's played
MusicPlayable = {"mp3", "aac", "flac", "vorbis", "opus", "pcm_s16le", "pcm_u8", "pcm_f32le"}
MusicUiPort = 47393
SyncPort = 47392
SyncFindPort = 47391
SyncHello = b"STARFETCH-MUSIC?"
FingerprintHead = 256 * 1024
FingerprintTail = 64 * 1024
MusicShortest = 15


def MusicPath(*Parts):
	return os.path.join(MusicDir, *Parts)


def ReadJson(Path, Fallback):
	try:
		with open(Path, "r", encoding="utf-8") as File:
			return json.load(File)
	except Exception:
		return Fallback


def WriteJson(Path, Value):
	os.makedirs(os.path.dirname(Path), exist_ok=True)
	Temp = Path + ".tmp"
	with open(Temp, "w", encoding="utf-8") as File:
		json.dump(Value, File, indent=1, ensure_ascii=False)

	os.replace(Temp, Path)


def SongId(Path):
	return hashlib.sha1(os.path.normcase(os.path.abspath(Path)).encode("utf-8")).hexdigest()[:16]


def Fingerprint(Path):
	# --> Note: the same song file gives the same fingerprint on the phone and the PC (size, first 256 KB and last 64 KB), which is how sync matches songs
	Size = os.path.getsize(Path)
	Digest = hashlib.sha256(f"{Size}:".encode("ascii"))
	with open(Path, "rb") as File:
		Digest.update(File.read(FingerprintHead))
		if Size > FingerprintHead:
			File.seek(max(FingerprintHead, Size - FingerprintTail))
			Digest.update(File.read(FingerprintTail))

	return Digest.hexdigest()[:32]


def FileSha(Path):
	Digest = hashlib.sha256()
	with open(Path, "rb") as File:
		for Chunk in iter(lambda: File.read(1 << 20), b""):
			Digest.update(Chunk)

	return Digest.hexdigest()


def NoWindow():
	return subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0


def ProbeSong(Ffmpeg, Path):
	# --> Note: ffmpeg describes the file (tags, length, codec, cover) when asked to open it with nothing to write
	Result = subprocess.run([Ffmpeg, "-hide_banner", "-i", Path], capture_output=True, text=True, errors="replace", timeout=60, creationflags=NoWindow())
	Info = {"Title": "", "Artist": "", "Album": "", "AlbumArtist": "", "Track": 0, "Duration": 0, "Codec": "", "Cover": False}
	Tags = {}
	StreamTags = {}
	Where = None
	for Line in Result.stderr.splitlines():
		Plain = Line.strip()
		if Line.startswith("Input #"):
			Where = "Wait"
		elif Plain.startswith("Duration:"):
			Found = re.match(r"Duration:\s*(\d+):(\d+):(\d+(?:\.\d+)?)", Plain)
			if Found:
				Info["Duration"] = int((int(Found.group(1)) * 3600 + int(Found.group(2)) * 60 + float(Found.group(3))) * 1000)

			Where = None
		elif Plain.startswith("Stream #"):
			Where = None
			Audio = re.search(r"Audio:\s*([A-Za-z0-9_]+)", Plain)
			if Audio and not Info["Codec"]:
				Info["Codec"] = Audio.group(1).lower()
				Where = "Stream"
			elif "Video:" in Plain and "(attached pic)" in Plain:
				Info["Cover"] = True
		elif Plain == "Metadata:":
			Where = "Input" if Where == "Wait" else "StreamMeta" if Where == "Stream" else None
		elif Where in ("Input", "StreamMeta") and ":" in Plain:
			Key, Value = Plain.split(":", 1)
			Target = Tags if Where == "Input" else StreamTags
			Target.setdefault(Key.strip().lower(), Value.strip())

	# --> Note: Ogg and Opus keep their tags on the audio stream rather than the file
	for Source in (Tags, StreamTags):
		Info["Title"] = Info["Title"] or Source.get("title", "")
		Info["Artist"] = Info["Artist"] or Source.get("artist", "") or Source.get("album_artist", "") or Source.get("author", "")
		Info["Album"] = Info["Album"] or Source.get("album", "")
		Info["AlbumArtist"] = Info["AlbumArtist"] or Source.get("album_artist", "")
		if not Info["Track"]:
			Number = re.match(r"\d+", Source.get("track", "") or "")
			Info["Track"] = int(Number.group(0)) if Number else 0

	return Info


class MusicLibrary:
	# --> Note: everything the PC player knows: the songs it found, and your likes, playlists, edits and removed songs (kept by file path, like the phone)
	def __init__(self):
		os.makedirs(MusicDir, exist_ok=True)
		self.Lock = threading.RLock()
		self.Revision = 1
		self.Ffmpeg = FindFfmpeg()
		self.Cache = ReadJson(MusicPath("library.json"), {})
		self.Liked = ReadJson(MusicPath("liked.json"), [])
		self.Hidden = ReadJson(MusicPath("hidden.json"), [])
		self.Lists = ReadJson(MusicPath("playlists.json"), [])
		self.Edits = ReadJson(MusicPath("edits.json"), {})
		self.Setup = ReadJson(MusicPath("settings.json"), {})
		self.Player = ReadJson(MusicPath("player.json"), {})
		self.Sync = ReadJson(MusicPath("sync.json"), {})
		self.Sync.setdefault("PcId", uuid.uuid4().hex)
		self.Sync.setdefault("PcName", platform.node() or "My PC")
		self.Sync.setdefault("Devices", {})
		self.Scanning = False
		self.ScanNote = ""
		self.Paths = {}
		self.Converting = {}
		if "Folders" not in self.Setup:
			self.Setup["Folders"] = self.DefaultFolders()

		self.SaveSetup()
		self.SaveSync()

	# --> Folders <--
	def SyncFolder(self):
		# --> Note: songs that come from the phone are saved here
		return os.path.join(os.path.expanduser("~"), "Music", "Starfetch")

	def DefaultFolders(self):
		Found = [os.path.join(os.path.expanduser("~"), "Music")]
		try:
			Downloads = LoadSettings()[0].get("Folder")
			if Downloads and os.path.isdir(Downloads):
				Found.append(Downloads)
		except Exception:
			pass

		return Found

	def Folders(self):
		Chosen = [Folder for Folder in self.Setup.get("Folders", []) if Folder]
		Sync = self.SyncFolder()
		if not any(os.path.normcase(os.path.abspath(Sync)).startswith(os.path.normcase(os.path.abspath(Folder))) for Folder in Chosen):
			Chosen.append(Sync)

		return Chosen

	# --> Saving <--
	def Changed(self):
		self.Revision += 1

	def SaveLists(self):
		WriteJson(MusicPath("liked.json"), self.Liked)
		WriteJson(MusicPath("hidden.json"), self.Hidden)
		WriteJson(MusicPath("playlists.json"), self.Lists)
		WriteJson(MusicPath("edits.json"), self.Edits)
		self.Changed()

	def SaveSetup(self):
		WriteJson(MusicPath("settings.json"), self.Setup)

	def SaveSync(self):
		WriteJson(MusicPath("sync.json"), self.Sync)

	def SaveCache(self):
		WriteJson(MusicPath("library.json"), self.Cache)

	# --> Scanning <--
	def Scan(self):
		# --> Note: walks the music folders, reads new or changed files with ffmpeg (four at a time) and forgets files that are gone
		with self.Lock:
			if self.Scanning:
				return

			self.Scanning = True

		try:
			Found = {}
			for Folder in self.Folders():
				if not os.path.isdir(Folder):
					continue

				for Root, Dirs, Files in os.walk(Folder):
					Dirs[:] = [Name for Name in Dirs if not Name.startswith(".")]
					for Name in Files:
						if Name.lower().endswith(MusicTypes) and not Name.startswith("."):
							Path = os.path.join(Root, Name)
							try:
								Stat = os.stat(Path)
							except OSError:
								continue

							Found[os.path.abspath(Path)] = (Stat.st_size, int(Stat.st_mtime))

			Fresh = [Path for Path, (Size, Mtime) in Found.items() if not (Path in self.Cache and self.Cache[Path].get("Size") == Size and self.Cache[Path].get("Mtime") == Mtime)]
			Done = 0

			def Read(Path):
				try:
					return Path, ProbeSong(self.Ffmpeg, Path)
				except Exception:
					return Path, None

			if Fresh and self.Ffmpeg:
				import concurrent.futures
				with concurrent.futures.ThreadPoolExecutor(max_workers=4) as Pool:
					for Path, Info in Pool.map(Read, Fresh):
						Done += 1
						self.ScanNote = f"Reading songs: {Done} of {len(Fresh)}"
						if Info is None:
							continue

						Info["Size"], Info["Mtime"] = Found[Path]
						with self.Lock:
							self.Cache[Path] = Info

						if Done % 50 == 0:
							with self.Lock:
								self.Changed()

			with self.Lock:
				for Path in list(self.Cache):
					if Path not in Found:
						del self.Cache[Path]

				self.SaveCache()
				self.Changed()
		finally:
			self.Scanning = False
			self.ScanNote = ""

	def ScanLater(self):
		threading.Thread(target=self.Scan, daemon=True).start()

	def Trash(self, Ids):
		# --> Note: the files go to the Recycle Bin (so they can be restored from there) and leave the library straight away
		Done, Failed = 0, []
		for Id in Ids:
			Path = self.PathOf(Id)
			if not Path:
				continue

			try:
				RecycleFile(Path)
				Done += 1
				with self.Lock:
					self.Cache.pop(Path, None)
			except Exception as Error:
				Failed.append(f"{os.path.basename(Path)} ({CleanError(str(Error))})")

		with self.Lock:
			self.SaveCache()
			self.Changed()

		return Done, Failed

	# --> Songs <--
	def Entry(self, Path, Info):
		Fix = self.Edits.get(Path) or {}
		Name = os.path.splitext(os.path.basename(Path))[0]
		Album = Fix.get("Album") or Info.get("Album") or "Unknown album"
		Artist = Fix.get("Artist") or Info.get("Artist") or "Unknown artist"
		return {
			"Id": SongId(Path),
			"Title": Fix.get("Title") or Info.get("Title") or Name,
			"Artist": Artist,
			"Album": Album,
			"AlbumArtist": Info.get("AlbumArtist") or Artist,
			"Track": Info.get("Track") or 0,
			"Duration": Info.get("Duration") or 0,
			"Added": Info.get("Mtime") or 0,
			"Art": bool(Fix.get("Cover") or Info.get("Cover")),
			# --> Note: changes when the cover does, so the window shows the new picture instead of one it remembered
			"ArtTag": (Fix.get("Cover") or "")[:10],
			"Edited": bool(Fix),
		}

	def Songs(self, Hidden=False):
		with self.Lock:
			HiddenSet = set(self.Hidden)
			self.Paths = {}
			Out = []
			for Path, Info in self.Cache.items():
				if Info.get("Duration", 0) and Info["Duration"] < MusicShortest * 1000:
					continue

				self.Paths[SongId(Path)] = Path
				if (Path in HiddenSet) != Hidden:
					continue

				Out.append(self.Entry(Path, Info))

			return Out

	def PathOf(self, Id):
		with self.Lock:
			if Id not in self.Paths:
				self.Songs()

			return self.Paths.get(Id)

	def Snapshot(self):
		Songs = self.Songs()
		with self.Lock:
			Ids = {Path: SongId(Path) for Path in self.Cache}
			return {
				"Revision": self.Revision,
				"Songs": Songs,
				"Liked": [Ids[Path] for Path in self.Liked if Path in Ids],
				"Playlists": [{"Id": Item["Id"], "Name": Item["Name"], "Songs": [Ids[Path] for Path in Item["Paths"] if Path in Ids]} for Item in self.Lists],
				"HiddenCount": sum(1 for Path in self.Hidden if Path in self.Cache),
				"Scanning": self.Scanning,
				"ScanNote": self.ScanNote,
			}

	# --> Changes from the window <--
	def SetLiked(self, Id, On):
		Path = self.PathOf(Id)
		with self.Lock:
			if not Path:
				return

			if On and Path not in self.Liked:
				self.Liked.append(Path)
			elif not On and Path in self.Liked:
				self.Liked.remove(Path)

			self.SaveLists()

	def SetHidden(self, Ids, On):
		with self.Lock:
			for Id in Ids:
				Path = self.PathOf(Id)
				if not Path:
					continue

				if On and Path not in self.Hidden:
					self.Hidden.append(Path)
				elif not On and Path in self.Hidden:
					self.Hidden.remove(Path)

			self.SaveLists()

	def CreateList(self, Name, Ids):
		with self.Lock:
			Item = {"Id": str(uuid.uuid4()), "Name": (Name or "Playlist").strip()[:120], "Paths": [Path for Path in (self.PathOf(Id) for Id in Ids) if Path]}
			self.Lists.append(Item)
			self.SaveLists()
			return Item["Id"]

	def FindList(self, ListId):
		return next((Item for Item in self.Lists if Item["Id"] == ListId), None)

	def ChangeList(self, ListId, Name=None, Add=None, Remove=None, Order=None, Delete=False):
		with self.Lock:
			Item = self.FindList(ListId)
			if not Item:
				return

			if Delete:
				self.Lists.remove(Item)
			if Name is not None and Name.strip():
				Item["Name"] = Name.strip()[:120]
			for Id in Add or []:
				Path = self.PathOf(Id)
				if Path and Path not in Item["Paths"]:
					Item["Paths"].append(Path)
			for Id in Remove or []:
				Path = self.PathOf(Id)
				if Path in Item["Paths"]:
					Item["Paths"].remove(Path)
			if Order is not None:
				Paths = [self.PathOf(Id) for Id in Order]
				Item["Paths"] = [Path for Path in Paths if Path] + [Path for Path in Item["Paths"] if Path not in Paths]

			self.SaveLists()

	def Edit(self, Id, Title=None, Artist=None, Album=None, CoverBytes=None, Reset=False):
		Path = self.PathOf(Id)
		with self.Lock:
			if not Path:
				return

			if Reset:
				self.Edits.pop(Path, None)
				self.SaveLists()
				return

			Fix = dict(self.Edits.get(Path) or {})
			for Key, Value in (("Title", Title), ("Artist", Artist), ("Album", Album)):
				if Value is not None:
					Fix[Key] = Value.strip()

			if CoverBytes:
				Fix["Cover"] = self.StoreCover(CoverBytes)

			Fix = {Key: Value for Key, Value in Fix.items() if Value}
			if Fix:
				self.Edits[Path] = Fix
			else:
				self.Edits.pop(Path, None)

			self.SaveLists()

	def StoreCover(self, Data):
		# --> Note: covers are kept by their own fingerprint, so the phone and PC can tell which ones they already have
		Sha = hashlib.sha256(Data).hexdigest()
		Target = MusicPath("covers", Sha + ".img")
		if not os.path.isfile(Target):
			os.makedirs(os.path.dirname(Target), exist_ok=True)
			with open(Target, "wb") as File:
				File.write(Data)

		return Sha

	def CoverFile(self, Sha):
		Target = MusicPath("covers", Sha + ".img")
		return Target if re.fullmatch(r"[0-9a-f]{64}", Sha or "") and os.path.isfile(Target) else None

	# --> Playing <--
	def PlayableFile(self, Id):
		# --> Note: a song in a format the window can't play (AIFF, WMA, ALAC...) is turned into FLAC once and kept for next time
		Path = self.PathOf(Id)
		if not Path or not os.path.isfile(Path):
			return None

		Info = self.Cache.get(Path) or {}
		if Info.get("Codec") in MusicPlayable:
			return Path

		Target = MusicPath("converted", Id + ".flac")
		if os.path.isfile(Target) and os.path.getmtime(Target) >= os.path.getmtime(Path):
			return Target

		with self.Lock:
			Gate = self.Converting.setdefault(Id, threading.Lock())

		with Gate:
			if os.path.isfile(Target) and os.path.getmtime(Target) >= os.path.getmtime(Path):
				return Target

			os.makedirs(os.path.dirname(Target), exist_ok=True)
			Part = Target + ".part.flac"
			Result = subprocess.run([self.Ffmpeg, "-nostdin", "-v", "error", "-y", "-i", Path, "-map", "0:a:0", "-c:a", "flac", "-compression_level", "0", Part], capture_output=True, creationflags=NoWindow())
			if Result.returncode != 0 or not os.path.isfile(Part):
				return None

			os.replace(Part, Target)
			self.TrimConverted()
			return Target

	def TrimConverted(self):
		Folder = MusicPath("converted")
		Files = sorted((os.path.join(Folder, Name) for Name in os.listdir(Folder) if Name.endswith(".flac") and ".part." not in Name), key=os.path.getmtime, reverse=True)
		for Old in Files[20:]:
			try:
				os.remove(Old)
			except OSError:
				pass

	def ArtFile(self, Id):
		Path = self.PathOf(Id)
		if not Path:
			return None

		Fix = self.Edits.get(Path) or {}
		if Fix.get("Cover") and self.CoverFile(Fix["Cover"]):
			return self.CoverFile(Fix["Cover"])

		Info = self.Cache.get(Path) or {}
		if not Info.get("Cover"):
			return None

		Target = MusicPath("art", Id + ".jpg")
		if os.path.isfile(Target) and os.path.getmtime(Target) >= os.path.getmtime(Path):
			return Target

		os.makedirs(os.path.dirname(Target), exist_ok=True)
		Part = Target + ".part.jpg"
		subprocess.run([self.Ffmpeg, "-nostdin", "-v", "error", "-y", "-i", Path, "-an", "-map", "0:v:0", "-frames:v", "1", "-vf", "scale='min(600,iw)':-2", Part], capture_output=True, creationflags=NoWindow())
		if not os.path.isfile(Part):
			return None

		os.replace(Part, Target)
		return Target

	# --> Fingerprints <--
	def Fp(self, Path):
		Info = self.Cache.get(Path)
		if Info is None:
			return None

		if not Info.get("Fp"):
			try:
				Info["Fp"] = Fingerprint(Path)
			except OSError:
				return None

		return Info["Fp"]

	def FpMap(self):
		# --> Note: fingerprint to file path, for every song the PC has (removed ones included)
		Out = {}
		with self.Lock:
			Paths = list(self.Cache)

		for Path in Paths:
			Fp = self.Fp(Path)
			if Fp:
				Out.setdefault(Fp, Path)

		with self.Lock:
			self.SaveCache()

		return Out


# --> Sync: merging what changed on each side <--
def BookHash(Book):
	return hashlib.sha256(json.dumps(Book, sort_keys=True, separators=(",", ":")).encode("utf-8")).hexdigest() if Book else ""


def MergeList(Local, Remote, Base):
	# --> Note: an ordered list (liked songs, a playlist): whatever either side added stays, whatever either side took out goes
	if Base is None:
		return Local + [Item for Item in Remote if Item not in Local]
	if Local == Base:
		return list(Remote)
	if Remote == Base:
		return list(Local)

	Gone = set(Base) - set(Remote)
	Result = [Item for Item in Local if Item not in Gone]
	return Result + [Item for Item in Remote if Item not in Result and Item not in Base]


def MergeValue(Local, Remote, Base, First=False):
	# --> Note: on the very first sync there's no shared history, so a value wins over an empty one
	if Local == Remote:
		return Local
	if First:
		return Local or Remote
	if Local == Base:
		return Remote

	return Local


def MergeBooks(Local, Remote, Base):
	# --> Note: a three-way merge against the last state both sides agreed on, so a change on either side wins over no change.
	# --> Note: When both changed the same thing, the phone's version (Remote here) wins for names and fields
	Base = Base or None
	Out = {"Liked": MergeList(Local.get("Liked", []), Remote.get("Liked", []), Base.get("Liked") if Base else None)}
	Out["Hidden"] = MergeList(Local.get("Hidden", []), Remote.get("Hidden", []), Base.get("Hidden") if Base else None)
	Lists = []
	Mine = {Item["Id"]: Item for Item in Local.get("Playlists", [])}
	Theirs = {Item["Id"]: Item for Item in Remote.get("Playlists", [])}
	Before = {Item["Id"]: Item for Item in (Base or {}).get("Playlists", [])}
	Order = [Item["Id"] for Item in Remote.get("Playlists", [])] + [Item["Id"] for Item in Local.get("Playlists", [])]
	for ListId in dict.fromkeys(Order):
		A, B, Was = Mine.get(ListId), Theirs.get(ListId), Before.get(ListId)
		if A and B:
			Lists.append({"Id": ListId, "Name": MergeValue(B["Name"], A["Name"], Was["Name"] if Was else None, First=not Was), "Songs": MergeList(B["Songs"], A["Songs"], Was["Songs"] if Was else None)})
		elif A or B:
			Kept = A or B
			# --> Note: deleted on one side: it stays deleted unless the other side changed it since
			if Was and Kept == Was:
				continue

			Lists.append(dict(Kept))

	Out["Playlists"] = Lists
	Edits = {}
	Mine, Theirs, Before = Local.get("Edits", {}), Remote.get("Edits", {}), (Base or {}).get("Edits", {})
	for Fp in dict.fromkeys(list(Theirs) + list(Mine)):
		A, B, Was = Mine.get(Fp) or {}, Theirs.get(Fp) or {}, Before.get(Fp) or {}
		Fix = {}
		for Key in ("Title", "Artist", "Album", "Cover"):
			Value = MergeValue(B.get(Key, ""), A.get(Key, ""), Was.get(Key, ""), First=not Base)
			if Value:
				Fix[Key] = Value

		if Fix:
			Edits[Fp] = Fix

	Out["Edits"] = Edits
	# --> Note: "copy every song" is shared too; a change on either side wins, like everything else
	Mine, Theirs = Local.get("AllSongs", True), Remote.get("AllSongs", True)
	Out["AllSongs"] = bool(MergeValue(Theirs, Mine, Base.get("AllSongs", True), First=False) if Base else Theirs)
	return Out


def Carry(Fresh, Base, Present):
	# --> Note: songs a device doesn't have (or can't see) still belong in its lists; they're carried over from the last agreed state
	if not Base:
		return Fresh

	Out = {}
	for Key in ("Liked", "Hidden"):
		Out[Key] = list(Fresh.get(Key, [])) + [Fp for Fp in Base.get(Key, []) if Fp not in Present and Fp not in Fresh.get(Key, [])]

	Before = {Item["Id"]: Item for Item in Base.get("Playlists", [])}
	Out["Playlists"] = []
	for Item in Fresh.get("Playlists", []):
		Songs = list(Item["Songs"])
		for Index, Fp in enumerate((Before.get(Item["Id"]) or {}).get("Songs", [])):
			if Fp not in Present and Fp not in Songs:
				Songs.insert(min(Index, len(Songs)), Fp)

		Out["Playlists"].append({"Id": Item["Id"], "Name": Item["Name"], "Songs": Songs})

	Out["Edits"] = dict(Fresh.get("Edits", {}))
	for Fp, Fix in Base.get("Edits", {}).items():
		if Fp not in Present and Fp not in Out["Edits"]:
			Out["Edits"][Fp] = Fix

	Out["AllSongs"] = Fresh.get("AllSongs", True)
	return Out


class MusicSync:
	# --> Note: the PC's side of sync: answers "is a Starfetch PC here?" on the Wi-Fi, pairs phones with a code, and merges with them
	def __init__(self, Library):
		self.Library = Library
		self.Code = None
		self.CodeUntil = 0
		self.CodeTries = 0
		self.Busy = {}
		self.Note = ""
		self.Running = False
		self.Problem = ""

	def Start(self):
		try:
			Server = http.server.ThreadingHTTPServer(("0.0.0.0", SyncPort), SyncHandler)
			Server.daemon_threads = True
			Server.Sync = self
			threading.Thread(target=Server.serve_forever, daemon=True).start()
			threading.Thread(target=self.Answer, daemon=True).start()
			self.Running = True
		except OSError as Error:
			self.Problem = f"Sync couldn't start (port {SyncPort} is busy: {Error})"

	def Answer(self):
		# --> Note: the phone shouts a hello across the Wi-Fi; the PC answers with its name, so pairing needs no IP addresses
		import socket
		Listener = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
		Listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
		try:
			Listener.bind(("0.0.0.0", SyncFindPort))
		except OSError:
			return

		while True:
			try:
				Data, Sender = Listener.recvfrom(256)
				if Data.strip() == SyncHello and PrivateAddress(Sender[0]):
					Reply = json.dumps({"Name": self.Library.Sync["PcName"], "Id": self.Library.Sync["PcId"], "Port": SyncPort}).encode("utf-8")
					Listener.sendto(Reply, Sender)
			except Exception:
				time.sleep(1)

	def NewCode(self):
		import random
		self.Code = f"{random.SystemRandom().randint(0, 999999):06d}"
		self.CodeUntil = time.time() + 300
		self.CodeTries = 0
		return self.Code

	def Pair(self, Code, Name, DeviceId):
		# --> Note: the code works once, for five minutes, and five wrong guesses throw it away
		if not self.Code or time.time() > self.CodeUntil:
			return None

		self.CodeTries += 1
		if self.CodeTries > 5:
			self.Code = None
			return None

		if str(Code).strip() != self.Code:
			return None

		self.Code = None
		Token = base64.urlsafe_b64encode(os.urandom(32)).decode("ascii").rstrip("=")
		with self.Library.Lock:
			self.Library.Sync["Devices"][DeviceId] = {"Name": (Name or "Phone")[:80], "Token": hashlib.sha256(Token.encode("ascii")).hexdigest(), "LastSync": 0, "Base": None, "Known": []}
			self.Library.SaveSync()
			self.Library.Changed()

		return Token

	def Device(self, Token):
		if not Token:
			return None, None

		Wanted = hashlib.sha256(Token.encode("ascii", "ignore")).hexdigest()
		for DeviceId, Device in self.Library.Sync["Devices"].items():
			if Device.get("Token") == Wanted:
				return DeviceId, Device

		return None, None

	# --> The PC's side of the merge <--
	def LocalBook(self, Base, FpOf):
		Lib = self.Library
		with Lib.Lock:
			Present = set(FpOf.values())
			Fresh = {
				"Liked": [FpOf[Path] for Path in reversed(Lib.Liked) if Path in FpOf],
				"Hidden": [FpOf[Path] for Path in Lib.Hidden if Path in FpOf],
				"Playlists": [{"Id": Item["Id"], "Name": Item["Name"], "Songs": [FpOf[Path] for Path in Item["Paths"] if Path in FpOf]} for Item in Lib.Lists],
				"Edits": {FpOf[Path]: Fix for Path, Fix in Lib.Edits.items() if Path in FpOf},
				"AllSongs": bool(Lib.Setup.get("SyncAllSongs", True)),
			}

		return Carry(Fresh, Base, Present)

	def ApplyBook(self, Book, PathOf):
		Lib = self.Library
		with Lib.Lock:
			# --> Note: the shared list is newest first, like the phone; the PC keeps it oldest first
			Lib.Liked = [PathOf[Fp] for Fp in reversed(Book["Liked"]) if Fp in PathOf]
			Lib.Hidden = [PathOf[Fp] for Fp in Book["Hidden"] if Fp in PathOf]
			Lib.Lists = [{"Id": Item["Id"], "Name": Item["Name"], "Paths": [PathOf[Fp] for Fp in Item["Songs"] if Fp in PathOf]} for Item in Book["Playlists"]]
			Lib.Edits = {PathOf[Fp]: Fix for Fp, Fix in Book["Edits"].items() if Fp in PathOf}
			Lib.Setup["SyncAllSongs"] = bool(Book.get("AllSongs", True))
			Lib.SaveSetup()
			Lib.SaveLists()

	def Merge(self, DeviceId, Device, Theirs, TheirBase):
		Lib = self.Library
		PathOf = Lib.FpMap()
		FpOf = {Path: Fp for Fp, Path in PathOf.items()}
		Base = Device.get("Base") if Device.get("Base") and BookHash(Device.get("Base")) == TheirBase else None
		Mine = self.LocalBook(Base, FpOf)
		# --> Note: songs that were on the PC at the last sync but are gone now were deleted here, so they're removed on the phone too
		Gone = [Fp for Fp in Device.get("Known", []) if Fp not in PathOf]
		Mine["Hidden"] = Mine["Hidden"] + [Fp for Fp in Gone if Fp not in Mine["Hidden"]]
		Merged = MergeBooks(Mine, Theirs, Base)
		self.ApplyBook(Merged, PathOf)
		with Lib.Lock:
			Device["Base"] = Merged
			Lib.SaveSync()

		return Merged

	def SongList(self, Device, Theirs, TheirOutbox):
		# --> Note: works out which songs the phone should send and which the PC should offer, skipping removed ones both ways.
		# --> Note: With "copy every song" off, only songs someone chose to send go across
		Lib = self.Library
		Book = Device.get("Base") or {}
		Every = bool(Book.get("AllSongs", True))
		PathOf = Lib.FpMap()
		Skip = set(Book.get("Hidden", []))
		TheirFps = {Item["Fp"] for Item in Theirs}
		Wanted = set(TheirOutbox or [])
		with Lib.Lock:
			Outbox = [Fp for Fp in Device.get("Outbox", []) if Fp not in TheirFps and Fp in PathOf]
			Device["Outbox"] = Outbox
			Lib.SaveSync()

		Chosen = set(Outbox)
		Send = [Item["Fp"] for Item in Theirs if Item["Fp"] not in PathOf and (Item["Fp"] in Wanted or (Every and Item["Fp"] not in Skip))]
		Offer = []
		Songs = {Song["Id"]: Song for Song in Lib.Songs()}
		for Fp, Path in PathOf.items():
			if Fp in TheirFps or not os.path.isfile(Path):
				continue
			if Fp not in Chosen and (not Every or Fp in Skip):
				continue

			Song = Songs.get(SongId(Path))
			if not Song:
				continue

			Offer.append({"Fp": Fp, "Size": os.path.getsize(Path), "Name": os.path.basename(Path), "Title": Song["Title"], "Artist": Song["Artist"]})

		with Lib.Lock:
			Device["Offered"] = [Item["Fp"] for Item in Offer if Item["Fp"] in Chosen]

		return Send, Offer

	def SendTo(self, DeviceId, Ids):
		# --> Note: "Send to phone": the songs wait in that phone's outbox until it next syncs (it checks every 30 seconds while open)
		Lib = self.Library
		Count = 0
		with Lib.Lock:
			Device = Lib.Sync["Devices"].get(DeviceId)
			if not Device:
				return 0

			Outbox = Device.setdefault("Outbox", [])
			for Id in Ids:
				Path = Lib.PathOf(Id)
				Fp = Lib.Fp(Path) if Path else None
				if Fp and Fp not in Outbox:
					Outbox.append(Fp)
					Count += 1

			Lib.SaveCache()
			Lib.SaveSync()
			Lib.Changed()

		return Count

	def Receive(self, Fp, Name, Size, Stream):
		# --> Note: a song from the phone is written next to the others in Music\Starfetch, checked, then added to the library
		Folder = self.Library.SyncFolder()
		os.makedirs(Folder, exist_ok=True)
		Safe = re.sub(r'[\\/:*?"<>|\x00-\x1f]', "_", os.path.basename(Name or "")).strip(" .") or f"{Fp}.mp3"
		if not Safe.lower().endswith(MusicTypes):
			Safe += ".mp3"

		Target = os.path.join(Folder, Safe)
		Stem, Ext = os.path.splitext(Target)
		Number = 2
		while os.path.exists(Target):
			if os.path.getsize(Target) == Size and Fingerprint(Target) == Fp:
				return Target

			Target = f"{Stem} ({Number}){Ext}"
			Number += 1

		Part = Target + ".part"
		Left = Size
		with open(Part, "wb") as File:
			while Left > 0:
				Chunk = Stream.read(min(Left, 1 << 20))
				if not Chunk:
					break

				File.write(Chunk)
				Left -= len(Chunk)

		if Left or Fingerprint(Part) != Fp:
			os.remove(Part)
			raise ValueError("the song arrived damaged")

		os.replace(Part, Target)
		Info = ProbeSong(self.Library.Ffmpeg, Target)
		Stat = os.stat(Target)
		Info["Size"], Info["Mtime"], Info["Fp"] = Stat.st_size, int(Stat.st_mtime), Fp
		with self.Library.Lock:
			self.Library.Cache[os.path.abspath(Target)] = Info
			self.Library.SaveCache()
			self.Library.Changed()

		return Target

	def Finish(self, Device):
		# --> Note: songs that arrived during this sync couldn't be placed in likes and playlists yet, so the agreed lists are applied once more
		Lib = self.Library
		PathOf = Lib.FpMap()
		if Device.get("Base"):
			self.ApplyBook(Device["Base"], PathOf)

		with Lib.Lock:
			Delivered = set(Device.pop("Offered", []))
			Device["Outbox"] = [Fp for Fp in Device.get("Outbox", []) if Fp not in Delivered]
			Device["LastSync"] = int(time.time())
			Device["Known"] = sorted(PathOf)
			Lib.SaveSync()
			Lib.Changed()


def LocalAddresses():
	# --> Note: this PC's address on the home network, shown in Settings in case the phone can't find the PC by itself
	import socket
	Found = []
	try:
		Probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
		Probe.connect(("192.168.0.1", 9))
		Found.append(Probe.getsockname()[0])
		Probe.close()
	except OSError:
		pass

	try:
		for Item in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
			if Item[4][0] not in Found and PrivateAddress(Item[4][0]) and not Item[4][0].startswith("127."):
				Found.append(Item[4][0])
	except OSError:
		pass

	return [Address for Address in Found if PrivateAddress(Address) and not Address.startswith("127.")]


def PrivateAddress(Address):
	# --> Note: only devices on your own network (home Wi-Fi ranges) may talk to sync
	Address = Address.replace("::ffff:", "")
	Parts = Address.split(".")
	if len(Parts) == 4 and all(Part.isdigit() for Part in Parts):
		A, B = int(Parts[0]), int(Parts[1])
		return A == 10 or A == 127 or (A == 172 and 16 <= B <= 31) or (A == 192 and B == 168) or (A == 169 and B == 254) or (A == 100 and 64 <= B <= 127)

	return Address.lower().startswith(("fe80:", "fd", "fc")) or Address == "::1"


class SyncHandler(http.server.BaseHTTPRequestHandler):
	protocol_version = "HTTP/1.1"

	def log_message(self, *Args):
		pass

	def Reply(self, Code, Value=None, Raw=None, Kind="application/json"):
		Body = Raw if Raw is not None else json.dumps(Value if Value is not None else {}).encode("utf-8")
		self.send_response(Code)
		self.send_header("Content-Type", Kind)
		self.send_header("Content-Length", str(len(Body)))
		self.end_headers()
		self.wfile.write(Body)

	def ReadBody(self):
		Size = int(self.headers.get("Content-Length") or 0)
		if Size > 64 * 1024 * 1024:
			raise ValueError("too big")

		return json.loads(self.rfile.read(Size).decode("utf-8") or "{}") if Size else {}

	def Allowed(self):
		if not PrivateAddress(self.client_address[0]):
			self.Reply(403, {"Error": "Only devices on your own network can sync"})
			return None, None

		DeviceId, Device = self.server.Sync.Device(self.headers.get("X-Token"))
		if not Device:
			self.Reply(401, {"Error": "This phone isn't paired with this PC any more. Pair it again."})
			return None, None

		return DeviceId, Device

	def do_GET(self):
		Sync = self.server.Sync
		Path = urllib.parse.urlparse(self.path).path
		DeviceId, Device = self.Allowed()
		if not Device:
			return

		if Path == "/sync/hello":
			self.Reply(200, {"Name": Sync.Library.Sync["PcName"], "Id": Sync.Library.Sync["PcId"], "Version": AppVersion, "Pending": len(Device.get("Outbox", []))})
		elif Path.startswith("/sync/song/"):
			Fp = Path.rsplit("/", 1)[1]
			File = Sync.Library.FpMap().get(Fp)
			if not File or not os.path.isfile(File):
				self.Reply(404, {"Error": "That song isn't on the PC any more"})
				return

			Size = os.path.getsize(File)
			self.send_response(200)
			self.send_header("Content-Type", "application/octet-stream")
			self.send_header("Content-Length", str(Size))
			self.end_headers()
			with open(File, "rb") as Source:
				shutil.copyfileobj(Source, self.wfile, 1 << 20)
		elif Path.startswith("/sync/cover/"):
			Target = Sync.Library.CoverFile(Path.rsplit("/", 1)[1])
			if not Target:
				self.Reply(404, {})
				return

			with open(Target, "rb") as Source:
				self.Reply(200, Raw=Source.read(), Kind="application/octet-stream")
		else:
			self.Reply(404, {})

	def do_PUT(self):
		Sync = self.server.Sync
		Url = urllib.parse.urlparse(self.path)
		DeviceId, Device = self.Allowed()
		if not Device:
			return

		Size = int(self.headers.get("Content-Length") or 0)
		try:
			if Url.path.startswith("/sync/song/"):
				Fp = Url.path.rsplit("/", 1)[1]
				Name = urllib.parse.parse_qs(Url.query).get("name", [""])[0]
				Sync.Note = f"Receiving {Name}"
				Sync.Receive(Fp, Name, Size, self.rfile)
				self.Reply(200, {"Ok": True})
			elif Url.path.startswith("/sync/cover/"):
				Sha = Url.path.rsplit("/", 1)[1]
				Data = self.rfile.read(Size)
				if hashlib.sha256(Data).hexdigest() != Sha:
					self.Reply(400, {"Error": "The cover arrived damaged"})
					return

				Sync.Library.StoreCover(Data)
				self.Reply(200, {"Ok": True})
			else:
				self.Reply(404, {})
		except Exception as Error:
			self.close_connection = True
			self.Reply(500, {"Error": str(Error)})

	def do_POST(self):
		Sync = self.server.Sync
		Path = urllib.parse.urlparse(self.path).path
		try:
			if Path == "/sync/pair":
				if not PrivateAddress(self.client_address[0]):
					self.Reply(403, {"Error": "Only devices on your own network can pair"})
					return

				Asked = self.ReadBody()
				Token = Sync.Pair(Asked.get("Code"), Asked.get("Name"), str(Asked.get("DeviceId") or uuid.uuid4().hex)[:64])
				if not Token:
					self.Reply(403, {"Error": "That code didn't work. Check the code shown on the PC (it lasts five minutes) and try again."})
					return

				self.Reply(200, {"Token": Token, "Name": Sync.Library.Sync["PcName"], "Id": Sync.Library.Sync["PcId"]})
				return

			DeviceId, Device = self.Allowed()
			if not Device:
				return

			Asked = self.ReadBody()
			if Path == "/sync/book":
				Sync.Note = f"Syncing with {Device['Name']}"
				Merged = Sync.Merge(DeviceId, Device, Asked.get("Book") or {}, Asked.get("Base") or "")
				# --> Note: the phone keeps this fingerprint of the agreed state and sends it back next time, so both sides know they start from the same one
				self.Reply(200, {"Book": Merged, "Hash": BookHash(Merged)})
			elif Path == "/sync/songs":
				Send, Offer = Sync.SongList(Device, Asked.get("Songs") or [], Asked.get("Outbox") or [])
				Have = {Sha for Sha in Asked.get("Covers") or [] if Sync.Library.CoverFile(Sha)}
				self.Reply(200, {"Send": Send, "Offer": Offer, "Covers": sorted(Have)})
			elif Path == "/sync/done":
				Sync.Finish(Device)
				Sync.Note = ""
				self.Reply(200, {"Ok": True})
			elif Path == "/sync/unpair":
				with Sync.Library.Lock:
					Sync.Library.Sync["Devices"].pop(DeviceId, None)
					Sync.Library.SaveSync()
					Sync.Library.Changed()

				self.Reply(200, {"Ok": True})
			else:
				self.Reply(404, {})
		except Exception as Error:
			self.Reply(500, {"Error": str(Error)})


# --> Discord: show what's playing <--
class DiscordPresence:
	# --> Note: talks to the Discord app on this PC (its local pipe, nothing goes online from here) so your profile shows
	# --> Note: "Listening to <your Discord app's name>" with the song and artist. Discord needs an application ID for that, set in Settings
	def __init__(self, Library):
		self.Library = Library
		self.Link = None
		self.LinkedId = ""
		self.Want = None
		self.Sent = "unset"
		self.Status = ""
		self.Refused = ""
		self.Plain = False
		# --> Note: a fresh list in 1.12.3; the earlier one could hold covers matched by title alone
		self.Covers = ReadJson(MusicPath("discord-covers-2.json"), {})
		self.Looking = set()
		self.Uploads = ReadJson(MusicPath("discord-uploads.json"), {})
		# --> Note: what happened to the playing song's cover, shown under the Discord status in Settings
		self.CoverNote = ""
		self.UploadErrors = {}
		self.Wake = threading.Event()
		threading.Thread(target=self.Loop, daemon=True).start()

	def Settings(self):
		Saved = self.Library.Setup.get("Discord") or {}
		return bool(Saved.get("On", True)), re.sub(r"\D", "", str(Saved.get("AppId", "")))

	def Show(self, Song, Playing, At, Length):
		# --> Note: called by the window whenever a song starts, pauses, resumes or jumps; paused clears the status, like Spotify
		self.Last = (Song, Playing, At, Length, time.time())
		if not Song or not Playing:
			self.Want = None
		else:
			Title = (Song["Title"] or "Unknown song")[:128]
			Artist = (Song["Artist"] or "Unknown artist")[:128]
			Now = int(time.time() * 1000)
			Start = Now - int(max(0, At) * 1000)
			Activity = {
				"type": 2,
				"details": Title if len(Title) >= 2 else Title + "\u200b",
				"state": Artist if len(Artist) >= 2 else Artist + "\u200b",
				"timestamps": {"start": Start},
				# --> Note: the text on the cover (shown on hover and under the song on the profile card) is just the song name
				"assets": {"large_text": Title if len(Title) >= 2 else Title + "\u200b"},
				# --> Note: your status line reads the song name rather than the Discord app's name
				"status_display_type": 2,
			}
			if Length and Length > 0:
				Activity["timestamps"]["end"] = Start + int(Length)

			if self.CoversOn():
				Activity["_Find"] = (Title, Artist, Song.get("Album") or "")
			if self.OwnCoversOn() and Song.get("Art"):
				Activity["_Own"] = Song["Id"]
			elif self.OwnCoversOn():
				self.CoverNote = "This song has no cover of its own, so Apple's cover (or the icon) is used."

			self.Want = Activity

		self.Wake.set()

	def CoversOn(self):
		return bool((self.Library.Setup.get("Discord") or {}).get("Covers", True))

	def OwnCoversOn(self):
		return bool((self.Library.Setup.get("Discord") or {}).get("OwnCovers", False))

	def OwnCoverLater(self, Id):
		# --> Note: opt-in: the song's own cover (the one you see in Starfetch Music) is put on Litterbox, a free temporary image host,
		# --> Note: because Discord only shows pictures from the web. Only the picture goes up; links expire after 3 days and are made again
		Picture = self.Library.ArtFile(Id)
		if not Picture:
			self.CoverNote = "Couldn't read this song's cover."
			return ""

		try:
			Sha = FileSha(Picture)
		except OSError as Error:
			self.CoverNote = f"Couldn't read this song's cover ({CleanError(str(Error))})."
			return ""

		Kept = self.Uploads.get(Sha) or {}
		if Kept.get("Url") and Kept.get("Until", 0) > time.time():
			self.CoverNote = "Showing your own cover."
			return Kept["Url"]

		# --> Note: after a failed upload, wait a minute before trying that picture again
		Failed = self.UploadErrors.get(Sha)
		if Failed and Failed[0] > time.time():
			self.CoverNote = f"Uploading the cover failed: {Failed[1]}"
			return ""

		self.CoverNote = "Uploading your cover…"
		if Sha not in self.Looking:
			self.Looking.add(Sha)

			def Upload():
				try:
					Url, Keep = UploadPicture(SmallJpeg(Picture, self.Library.Ffmpeg))
					self.Uploads[Sha] = {"Url": Url, "Until": time.time() + Keep}
					WriteJson(MusicPath("discord-uploads.json"), self.Uploads)
					self.UploadErrors.pop(Sha, None)
				except Exception as Error:
					self.UploadErrors[Sha] = (time.time() + 60, CleanError(str(Error)) or "unknown error")
				finally:
					self.Looking.discard(Sha)
					self.Wake.set()

			threading.Thread(target=Upload, daemon=True).start()

		return ""

	# --> Covers <--
	def CoverLater(self, Title, Artist, Album):
		# --> Note: the status goes out at once; the cover is looked up alongside and added when it's found
		Key = f"{Artist}\u0000{Title}".lower()
		if Key in self.Covers:
			return self.Covers[Key]

		if Key not in self.Looking:
			self.Looking.add(Key)

			def Find():
				self.Cover(Title, Artist, Album)
				self.Looking.discard(Key)
				self.Wake.set()

			threading.Thread(target=Find, daemon=True).start()

		return ""

	def Cover(self, Title, Artist, Album):
		# --> Note: Discord can only show a picture from the web, and your files live on your PC, so the song is looked up by title and
		# --> Note: artist in Apple's public music search and its album art is used. Only the title and artist are sent; nothing is uploaded
		Key = f"{Artist}\u0000{Title}".lower()
		if Key in self.Covers:
			return self.Covers[Key]

		# --> Note: a song with no artist in its tags can't be told apart from others with the same title, so it isn't looked up
		if not Artist or Artist.strip().lower() in ("unknown artist", "unknown", "various artists", "various"):
			self.Covers[Key] = ""
			return ""

		Found = ""
		try:
			Query = urllib.parse.urlencode({"term": f"{Artist} {Title}", "entity": "song", "limit": 10})
			Request = urllib.request.Request(f"https://itunes.apple.com/search?{Query}", headers={"User-Agent": f"{AppName}/{AppVersion}"})
			with urllib.request.urlopen(Request, timeout=8) as Response:
				Found = PickCover(json.loads(Response.read().decode("utf-8")).get("results") or [], Title, Artist, Album)
		except Exception:
			return ""

		self.Covers[Key] = Found
		if len(self.Covers) % 10 == 0:
			WriteJson(MusicPath("discord-covers-2.json"), self.Covers)

		return Found

	def Refresh(self):
		# --> Note: builds the playing song's status again, so switching covers on or off shows on Discord straight away
		self.Refused = ""
		self.Sent = "unset"
		Last = getattr(self, "Last", None)
		if Last:
			Song, Playing, At, Length, When = Last
			self.Show(Song, Playing, At + (time.time() - When if Playing else 0), Length)
			return

		self.Wake.set()

	# --> The pipe <--
	def Open(self, AppId):
		for Number in range(10):
			try:
				if os.name == "nt":
					Pipe = open(rf"\\?\pipe\discord-ipc-{Number}", "r+b", buffering=0)
					Read, Write, Close = Pipe.read, Pipe.write, Pipe.close
				else:
					import socket
					Base = os.environ.get("XDG_RUNTIME_DIR") or os.environ.get("TMPDIR") or "/tmp"
					Pipe = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
					Pipe.connect(os.path.join(Base, f"discord-ipc-{Number}"))
					Read, Write, Close = Pipe.recv, Pipe.sendall, Pipe.close
			except OSError:
				continue

			self.Link = (Read, Write, Close)
			try:
				self.Send(0, {"v": 1, "client_id": AppId})
				Op, Reply = self.Receive()
			except Exception:
				self.Drop()
				continue

			if Op == 2 or Reply.get("evt") == "ERROR":
				self.Drop()
				Reason = (Reply.get("message") or (Reply.get("data") or {}).get("message") or "").strip()
				self.Status = f"Discord didn't accept that application ID ({Reason or 'invalid ID'}). Check it in the Discord Developer Portal."
				self.Refused = AppId
				return False

			self.LinkedId = AppId
			self.Status = "Connected to Discord"
			return True

		self.Status = "Discord isn't open on this PC"
		return False

	def Send(self, Op, Value):
		Data = json.dumps(Value).encode("utf-8")
		self.Link[1](struct.pack("<II", Op, len(Data)) + Data)

	def Receive(self):
		Head = self.ReadExactly(8)
		Op, Size = struct.unpack("<II", Head)
		return Op, json.loads(self.ReadExactly(Size).decode("utf-8") or "{}")

	def ReadExactly(self, Count):
		Data = b""
		while len(Data) < Count:
			Chunk = self.Link[0](Count - len(Data))
			if not Chunk:
				raise OSError("Discord closed the connection")

			Data += Chunk

		return Data

	def Drop(self):
		if self.Link:
			try:
				self.Link[2]()
			except Exception:
				pass

		self.Link = None
		self.LinkedId = ""

	def Loop(self):
		# --> Note: one worker does all the talking; it retries every 15 seconds while Discord is closed
		while True:
			self.Wake.wait(15)
			self.Wake.clear()
			On, AppId = self.Settings()
			if not On or not AppId:
				self.Drop()
				self.Status = "" if not On else "Add your Discord application ID to turn this on"
				self.Sent = "unset"
				continue

			try:
				if self.Link and self.LinkedId != AppId:
					self.Drop()

				if not self.Link:
					# --> Note: an ID Discord refused isn't tried again until it's changed in Settings
					if AppId == self.Refused:
						continue

					self.Sent = "unset"
					if not self.Open(AppId):
						continue

				Want = self.Want
				Activity = None
				if Want:
					Activity = {Key: Value for Key, Value in Want.items() if Key != "_Find"}
					Activity["assets"] = dict(Want["assets"])
					Activity.pop("_Own", None)
					# --> Note: your own cover first (when that's switched on), then the album art from Apple's catalog
					Picture = self.OwnCoverLater(Want["_Own"]) if Want.get("_Own") else ""
					if not Picture and Want.get("_Find"):
						Picture = self.CoverLater(*Want["_Find"])

					if Picture:
						Activity["assets"]["large_image"] = Picture

					if self.Plain:
						Activity.pop("status_display_type", None)

				if Activity == self.Sent:
					continue

				self.Send(1, {"cmd": "SET_ACTIVITY", "args": {"pid": os.getpid(), "activity": Activity}, "nonce": uuid.uuid4().hex})
				Op, Reply = self.Receive()
				if Reply.get("evt") == "ERROR" and Activity and not self.Plain:
					# --> Note: an older Discord that doesn't know the newer status setting gets the status without it
					self.Plain = True
					self.Sent = "unset"
					self.Wake.set()
				elif Reply.get("evt") == "ERROR":
					self.Status = "Discord refused the status: " + str((Reply.get("data") or {}).get("message", ""))
				else:
					self.Status = "Connected to Discord"
					self.Sent = Activity
			except Exception:
				self.Drop()
				self.Status = "Discord isn't open on this PC"


LitterboxApi = "https://litterbox.catbox.moe/resources/internals/api.php"
# --> Note: the backup when Litterbox is down; Uguu deletes files after 3 hours
UguuApi = "https://uguu.se/upload.php?output=text"


class FileOp(ctypes.Structure):
	# --> Note: Windows' SHFILEOPSTRUCTW, spelled with plain ctypes types
	_fields_ = [("Window", ctypes.c_void_p), ("Func", ctypes.c_uint), ("From", ctypes.c_wchar_p), ("To", ctypes.c_wchar_p), ("Flags", ctypes.c_ushort), ("Aborted", ctypes.c_int), ("Mappings", ctypes.c_void_p), ("Title", ctypes.c_wchar_p)]


def RecycleFile(Path):
	# --> Note: on Windows the file goes to the Recycle Bin; elsewhere (testing) into Starfetch's own trash folder
	if not os.path.isfile(Path):
		return

	if os.name == "nt":
		Op = FileOp(None, 3, os.path.abspath(Path) + "\0", None, 0x40 | 0x10 | 0x4 | 0x400, 0, None, None)
		Code = ctypes.windll.shell32.SHFileOperationW(ctypes.byref(Op))
		if Code or Op.Aborted or os.path.exists(Path):
			raise OSError(f"Windows couldn't move it to the Recycle Bin (code {Code})")

		return

	Bin = MusicPath("trash")
	os.makedirs(Bin, exist_ok=True)
	shutil.move(Path, os.path.join(Bin, f"{int(time.time())}-{os.path.basename(Path)}"))


def SmallJpeg(Path, Ffmpeg):
	# --> Note: a 512-pixel JPEG copy for uploading, so big or PNG/WebP covers you picked go up small and in the format they're named as
	Target = MusicPath("discord-upload.jpg")
	try:
		if os.path.exists(Target):
			os.remove(Target)

		subprocess.run([Ffmpeg, "-nostdin", "-v", "error", "-y", "-i", Path, "-frames:v", "1", "-vf", "scale='min(512,iw)':-2", "-q:v", "3", Target], capture_output=True, timeout=30, creationflags=NoWindow())
	except Exception:
		pass

	return Target if os.path.isfile(Target) and os.path.getsize(Target) > 0 else Path


def PostPicture(Api, Fields, FileField, Data, Host):
	# --> Note: a plain multipart upload; the answer is the picture's link
	Boundary = uuid.uuid4().hex
	Parts = []
	for Name, Value in Fields:
		Parts.append(f"--{Boundary}\r\nContent-Disposition: form-data; name=\"{Name}\"\r\n\r\n{Value}\r\n".encode("utf-8"))

	Parts.append(f"--{Boundary}\r\nContent-Disposition: form-data; name=\"{FileField}\"; filename=\"cover.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".encode("utf-8") + Data + b"\r\n")
	Parts.append(f"--{Boundary}--\r\n".encode("utf-8"))
	Request = urllib.request.Request(Api, data=b"".join(Parts), method="POST", headers={"Content-Type": f"multipart/form-data; boundary={Boundary}", "User-Agent": f"{AppName}/{AppVersion}"})
	try:
		with urllib.request.urlopen(Request, timeout=30) as Response:
			Answer = Response.read().decode("utf-8", "replace").strip()
	except urllib.error.HTTPError as Error:
		raise ValueError(f"{Host} is having problems (error {Error.code})")
	except Exception as Error:
		raise ValueError(f"couldn't reach {Host} ({CleanError(str(Error))})")

	Answer = Answer.splitlines()[0].strip() if Answer else ""
	if not Answer.startswith("https://"):
		raise ValueError(f"{Host} answered: {Answer[:120] or 'nothing'}")

	return Answer


def UploadPicture(Path):
	# --> Note: Litterbox first (links last 72 hours, reused for 60), tried twice, then Uguu (3 hours, reused for 2.5); returns the link and how long to reuse it
	with open(Path, "rb") as File:
		Data = File.read()

	Problems = []
	for Attempt in range(2):
		try:
			return PostPicture(LitterboxApi, (("reqtype", "fileupload"), ("time", "72h")), "fileToUpload", Data, "Litterbox"), 60 * 3600
		except ValueError as Error:
			if Attempt:
				Problems.append(str(Error))
			else:
				time.sleep(2)

	try:
		return PostPicture(UguuApi, (), "files[]", Data, "Uguu"), int(2.5 * 3600)
	except ValueError as Error:
		Problems.append(str(Error))

	raise ValueError("; ".join(Problems))


def PickCover(Results, Title, Artist, Album):
	# --> Note: picks the search result that's really this song (artist and title match), preferring the same album, at 600 by 600
	def Plain(Text):
		return re.sub(r"[^a-z0-9]+", "", re.sub(r"\(.*?\)|\[.*?\]|feat\..*$", "", (Text or "").lower()))

	Best, Score = "", 0
	if not Plain(Artist) or not Plain(Title):
		return ""

	for Item in Results:
		# --> Note: both the artist and the title have to match, or a different song with the same name could lend its cover
		Theirs = Plain(Item.get("artistName"))
		if not Theirs or not (Plain(Artist) in Theirs or Theirs in Plain(Artist)):
			continue

		Points = 2
		if Plain(Item.get("trackName")) == Plain(Title):
			Points += 2
		elif Plain(Title) in Plain(Item.get("trackName")):
			Points += 1
		else:
			continue
		if Album and Plain(Item.get("collectionName")) == Plain(Album):
			Points += 1
		# --> Note: a live, remixed, karaoke or instrumental version loses to the original unless your song's title says it's one
		Version = re.search(r"\b(live|remix|karaoke|instrumental|acoustic|sped up|slowed)\b", (Item.get("trackName") or "") + " " + (Item.get("collectionName") or ""), re.I)
		if Version and Version.group(1).lower() not in (Title or "").lower():
			Points -= 1
		if Points >= 3 and Points > Score and Item.get("artworkUrl100"):
			Best, Score = Item["artworkUrl100"].replace("100x100bb", "600x600bb"), Points

	return Best


# --> The music window's own local server <--
class MusicHandler(http.server.BaseHTTPRequestHandler):
	protocol_version = "HTTP/1.1"
	Library = None
	Sync = None
	Discord = None
	Server = None
	Updater = None
	Token = ""
	Window = None
	Folder = ""

	def log_message(self, *Args):
		pass

	def Reply(self, Code, Value=None, Raw=None, Kind="application/json"):
		Body = Raw if Raw is not None else json.dumps(Value if Value is not None else {}).encode("utf-8")
		self.send_response(Code)
		self.send_header("Content-Type", Kind)
		self.send_header("Content-Length", str(len(Body)))
		self.send_header("Cache-Control", "no-store")
		self.end_headers()
		self.wfile.write(Body)

	def Trusted(self):
		# --> Note: only this PC's own music window, which knows the secret token, may use this server
		Host = (self.headers.get("Host") or "").split(":")[0]
		Query = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
		Given = self.headers.get("X-Token") or Query.get("t", [""])[0]
		return Host in ("127.0.0.1", "localhost") and Given == MusicHandler.Token

	def SendFile(self, Path, Kind):
		Size = os.path.getsize(Path)
		Start, End = 0, Size - 1
		Asked = re.match(r"bytes=(\d*)-(\d*)", self.headers.get("Range") or "")
		if Asked and (Asked.group(1) or Asked.group(2)):
			if Asked.group(1):
				Start = int(Asked.group(1))
				End = min(int(Asked.group(2)), Size - 1) if Asked.group(2) else Size - 1
			else:
				Start = max(0, Size - int(Asked.group(2)))

			if Start > End or Start >= Size:
				self.send_response(416)
				self.send_header("Content-Range", f"bytes */{Size}")
				self.send_header("Content-Length", "0")
				self.end_headers()
				return

			self.send_response(206)
			self.send_header("Content-Range", f"bytes {Start}-{End}/{Size}")
		else:
			self.send_response(200)

		self.send_header("Content-Type", Kind)
		self.send_header("Accept-Ranges", "bytes")
		self.send_header("Content-Length", str(End - Start + 1))
		self.send_header("Cache-Control", "no-store")
		self.end_headers()
		try:
			with open(Path, "rb") as File:
				File.seek(Start)
				Left = End - Start + 1
				while Left > 0:
					Chunk = File.read(min(Left, 1 << 18))
					if not Chunk:
						break

					self.wfile.write(Chunk)
					Left -= len(Chunk)
		except (ConnectionError, OSError):
			self.close_connection = True

	def do_GET(self):
		Url = urllib.parse.urlparse(self.path)
		Path = Url.path
		if Path in ("/", "/index.html") or Path.startswith("/ui/"):
			# --> Note: the page itself; it gets the token in its address and keeps it
			Name = "music.html" if Path in ("/", "/index.html") else Path[4:]
			Target = os.path.normpath(os.path.join(MusicHandler.Folder, Name))
			if not Target.startswith(os.path.normpath(MusicHandler.Folder)) or not os.path.isfile(Target):
				self.Reply(404, {})
				return

			Kind = {".html": "text/html; charset=utf-8", ".js": "text/javascript", ".css": "text/css", ".png": "image/png", ".svg": "image/svg+xml"}.get(os.path.splitext(Target)[1], "application/octet-stream")
			with open(Target, "rb") as File:
				self.Reply(200, Raw=File.read(), Kind=Kind)
			return

		if not self.Trusted():
			self.Reply(403, {})
			return

		Lib = MusicHandler.Library
		Query = urllib.parse.parse_qs(Url.query)
		if Path == "/api/library":
			if os.path.exists(BootMarkerPath):
				try:
					os.remove(BootMarkerPath)
				except OSError:
					pass

			self.Reply(200, Lib.Snapshot())
		elif Path == "/api/revision":
			self.Reply(200, {"Revision": Lib.Revision, "Scanning": Lib.Scanning, "ScanNote": Lib.ScanNote})
		elif Path == "/api/hidden":
			self.Reply(200, {"Songs": Lib.Songs(Hidden=True)})
		elif Path == "/api/discordstatus":
			Discord = MusicHandler.Discord
			Result.update({"Status": Discord.Status, "CoverNote": Discord.CoverNote if Discord.OwnCoversOn() else ""})
		elif Path == "/api/settings":
			Sync = MusicHandler.Sync
			Devices = [{"Id": Key, "Name": Value["Name"], "LastSync": Value.get("LastSync", 0), "Pending": len(Value.get("Outbox", []))} for Key, Value in Lib.Sync["Devices"].items()]
			self.Reply(200, {
				"Folders": Lib.Setup.get("Folders", []), "SyncFolder": Lib.SyncFolder(), "Version": AppVersion, "PcName": Lib.Sync["PcName"],
				"Devices": Devices, "Code": Sync.Code if Sync.Code and time.time() < Sync.CodeUntil else None, "CodeLeft": max(0, int(Sync.CodeUntil - time.time())),
				"SyncRunning": Sync.Running, "SyncProblem": Sync.Problem, "SyncNote": Sync.Note, "Ffmpeg": bool(Lib.Ffmpeg), "Addresses": LocalAddresses(), "Window": bool(MusicHandler.Window), "AllSongs": bool(Lib.Setup.get("SyncAllSongs", True)), "Theme": Lib.Setup.get("Theme", "Midnight"),
				"Discord": {"On": MusicHandler.Discord.Settings()[0], "AppId": MusicHandler.Discord.Settings()[1], "Covers": MusicHandler.Discord.CoversOn(), "OwnCovers": MusicHandler.Discord.OwnCoversOn(), "Status": MusicHandler.Discord.Status, "CoverNote": MusicHandler.Discord.CoverNote if MusicHandler.Discord.OwnCoversOn() else ""},
			})
		elif Path == "/api/player":
			self.Reply(200, Lib.Player)
		elif Path == "/api/update":
			self.Reply(200, dict(MusicHandler.Updater.Status))
		elif Path == "/api/latest":
			try:
				Request = urllib.request.Request(f"{UpdateFeed}?t={int(time.time())}", headers={"User-Agent": f"{AppName}/{AppVersion}"})
				with urllib.request.urlopen(Request, timeout=15) as Response:
					Latest = str((json.loads(Response.read().decode("utf-8")).get("Desktop") or {}).get("Version") or "")

				self.Reply(200, {"Version": AppVersion, "Latest": Latest, "Newer": bool(Latest) and ParseVersion(Latest) > ParseVersion(AppVersion)})
			except Exception as Error:
				self.Reply(200, {"Version": AppVersion, "Error": CleanError(str(Error))})
		elif Path.startswith("/audio/"):
			Target = Lib.PlayableFile(Path.rsplit("/", 1)[1])
			if not Target:
				self.Reply(404, {})
				return

			Kind = {".mp3": "audio/mpeg", ".m4a": "audio/mp4", ".aac": "audio/aac", ".flac": "audio/flac", ".wav": "audio/wav", ".ogg": "audio/ogg", ".oga": "audio/ogg", ".opus": "audio/ogg", ".webm": "audio/webm"}.get(os.path.splitext(Target)[1].lower(), "application/octet-stream")
			self.SendFile(Target, Kind)
		elif Path.startswith("/art/"):
			Target = Lib.ArtFile(Path.rsplit("/", 1)[1])
			if not Target:
				self.Reply(404, {})
				return

			self.SendFile(Target, "image/jpeg")
		else:
			self.Reply(404, {})

	def do_POST(self):
		Path = urllib.parse.urlparse(self.path).path
		if Path == "/api/focus" and (self.headers.get("Host") or "").split(":")[0] in ("127.0.0.1", "localhost") and self.headers.get("X-Starfetch-Focus"):
			# --> Note: a second copy of Starfetch Music asks this one to come to the front, then closes
			Window = MusicHandler.Window
			if Window:
				try:
					Window.restore()
					Window.show()
				except Exception:
					pass

			self.Reply(200, {"Ok": True})
			return

		if not self.Trusted():
			self.Reply(403, {})
			return

		Lib = MusicHandler.Library
		Size = int(self.headers.get("Content-Length") or 0)
		Raw = self.rfile.read(Size) if Size else b""
		if Path == "/api/cover":
			Id = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query).get("id", [""])[0]
			Lib.Edit(Id, CoverBytes=Raw)
			self.Reply(200, {"Ok": True})
			return

		Asked = json.loads(Raw.decode("utf-8") or "{}") if Raw else {}
		Result = {"Ok": True}
		if Path == "/api/like":
			Lib.SetLiked(Asked.get("Id"), bool(Asked.get("On")))
		elif Path == "/api/hide":
			Lib.SetHidden(Asked.get("Ids") or [], bool(Asked.get("On", True)))
		elif Path == "/api/playlist/create":
			Result["Id"] = Lib.CreateList(Asked.get("Name"), Asked.get("Songs") or [])
		elif Path == "/api/playlist/change":
			Lib.ChangeList(Asked.get("Id"), Name=Asked.get("Name"), Add=Asked.get("Add"), Remove=Asked.get("Remove"), Order=Asked.get("Order"), Delete=bool(Asked.get("Delete")))
		elif Path == "/api/edit":
			# --> Note: one song (Id) or several at once (Ids); fields left out stay as they are
			for Id in Asked.get("Ids") or [Asked.get("Id")]:
				Lib.Edit(Id, Title=Asked.get("Title"), Artist=Asked.get("Artist"), Album=Asked.get("Album"), Reset=bool(Asked.get("Reset")))
		elif Path == "/api/trash":
			Result["Done"], Result["Failed"] = Lib.Trash(Asked.get("Ids") or [])
		elif Path == "/api/rescan":
			Lib.ScanLater()
		elif Path == "/api/folders":
			Lib.Setup["Folders"] = [Folder for Folder in Asked.get("Folders") or [] if isinstance(Folder, str) and Folder.strip()]
			Lib.SaveSetup()
			Lib.ScanLater()
		elif Path == "/api/pickfolder":
			Window = MusicHandler.Window
			Kind = webview.FileDialog.FOLDER if hasattr(webview, "FileDialog") else webview.FOLDER_DIALOG
			Picked = Window.create_file_dialog(Kind) if Window else None
			Result["Folder"] = (Picked[0] if isinstance(Picked, (list, tuple)) else Picked) if Picked else None
		elif Path == "/api/pickimage":
			# --> Note: Windows' own Open dialog, through Starfetch (a file box inside the page doesn't open in this window)
			Window = MusicHandler.Window
			Kind = webview.FileDialog.OPEN if hasattr(webview, "FileDialog") else webview.OPEN_DIALOG
			Picked = Window.create_file_dialog(Kind, file_types=("Pictures (*.jpg;*.jpeg;*.png;*.webp;*.bmp;*.gif)", "All files (*.*)")) if Window else None
			Chosen = (Picked[0] if isinstance(Picked, (list, tuple)) else Picked) if Picked else None
			Result["Path"] = None
			if Chosen and os.path.isfile(Chosen):
				if os.path.getsize(Chosen) > 25 * 1024 * 1024:
					Result["Error"] = "That picture is too big (over 25 MB)."
				else:
					with open(Chosen, "rb") as File:
						Data = File.read()

					Kind = {b"\x89PNG": "image/png", b"GIF8": "image/gif", b"RIFF": "image/webp", b"BM": "image/bmp"}
					Mime = next((Value for Key, Value in Kind.items() if Data.startswith(Key)), "image/jpeg")
					Result["Path"] = Chosen
					Result["Preview"] = f"data:{Mime};base64," + base64.b64encode(Data).decode("ascii")
		elif Path == "/api/coverfile":
			# --> Note: uses the chosen picture as the cover of one song or a whole album
			Chosen = str(Asked.get("Path") or "")
			if not os.path.isfile(Chosen) or os.path.getsize(Chosen) > 25 * 1024 * 1024:
				self.Reply(400, {"Error": "That picture couldn't be read"})
				return

			with open(Chosen, "rb") as File:
				Data = File.read()

			for Id in Asked.get("Ids") or []:
				Lib.Edit(Id, CoverBytes=Data)
		elif Path == "/api/reveal":
			Target = Lib.PathOf(Asked.get("Id"))
			if Target:
				RevealPath(Target)
		elif Path == "/api/player":
			Lib.Player = Asked
			WriteJson(MusicPath("player.json"), Asked)
		elif Path == "/api/update":
			MusicHandler.Updater.Check()
			Result.update(MusicHandler.Updater.Status)
		elif Path == "/api/restart":
			MusicHandler.Updater.Restart()
		elif Path == "/api/send":
			Result["Count"] = MusicHandler.Sync.SendTo(Asked.get("Device"), Asked.get("Ids") or [])
		elif Path == "/api/allsongs":
			Lib.Setup["SyncAllSongs"] = bool(Asked.get("On"))
			Lib.SaveSetup()
		elif Path == "/api/theme":
			Lib.Setup["Theme"] = str(Asked.get("Theme") or "Midnight")[:40]
			Lib.SaveSetup()
		elif Path == "/api/presence":
			Song = next((Item for Item in Lib.Songs() if Item["Id"] == Asked.get("Id")), None) if Asked.get("Id") else None
			MusicHandler.Discord.Show(Song, bool(Asked.get("Playing")), float(Asked.get("At") or 0), float(Asked.get("Length") or 0))
		elif Path == "/api/discord":
			Lib.Setup["Discord"] = {"On": bool(Asked.get("On")), "AppId": re.sub(r"\D", "", str(Asked.get("AppId") or ""))[:24], "Covers": bool(Asked.get("Covers", True)), "OwnCovers": bool(Asked.get("OwnCovers", False))}
			Lib.SaveSetup()
			MusicHandler.Discord.Refresh()
		elif Path == "/api/pair":
			Result["Code"] = MusicHandler.Sync.NewCode()
		elif Path == "/api/unpair":
			with Lib.Lock:
				Lib.Sync["Devices"].pop(Asked.get("Id"), None)
				Lib.SaveSync()
		elif Path == "/api/rename-pc":
			with Lib.Lock:
				Lib.Sync["PcName"] = (Asked.get("Name") or "").strip()[:60] or Lib.Sync["PcName"]
				Lib.SaveSync()
		elif Path == "/api/open-starfetch":
			subprocess.Popen(StartCommand(False), creationflags=NoWindow(), env=FreshEnv())
		else:
			self.Reply(404, {})
			return

		self.Reply(200, Result)


class MusicUpdater:
	# --> Note: Starfetch Music updates itself the same way Starfetch does: it reads the update feed on GitHub, downloads the newer
	# --> Note: package, checks its fingerprint and signature, installs it, and the new version starts when the app restarts
	def __init__(self):
		self.Lock = threading.Lock()
		self.Status = {"State": "Idle", "Version": AppVersion}

	def Set(self, **Changes):
		with self.Lock:
			self.Status.update(Changes)

	def Check(self):
		with self.Lock:
			if self.Status["State"] in ("Checking", "Downloading", "Installing"):
				return

			self.Status.update(State="Checking", Error=None, Percent=0)

		threading.Thread(target=self.Run, daemon=True).start()

	def Run(self):
		try:
			Request = urllib.request.Request(f"{UpdateFeed}?t={int(time.time())}", headers={"User-Agent": f"{AppName}/{AppVersion}", "Cache-Control": "no-cache"})
			with urllib.request.urlopen(Request, timeout=20) as Response:
				Desktop = json.loads(Response.read().decode("utf-8")).get("Desktop") or {}

			Version = str(Desktop.get("Version") or "")
			State = ReadUpdateState()
			if not Version or ParseVersion(Version) <= ParseVersion(AppVersion) or Version in BadVersions(State):
				self.Set(State="Latest", Latest=Version or AppVersion)
				return

			if State.get("Version") == Version and State.get("Active") and os.path.isfile(os.path.join(State["Active"], "app.py")):
				# --> Note: already installed (by Starfetch or an earlier check); it only needs a restart
				self.Set(State="Ready", Latest=Version)
				return

			if not str(Desktop.get("Url") or "").startswith(UpdateHost):
				raise ValueError("the update link doesn't point at Starfetch's GitHub")

			os.makedirs(OnlineDir(), exist_ok=True)
			Target = os.path.join(OnlineDir(), f"Starfetch-{Version}.zip")
			self.Set(State="Downloading", Latest=Version, Percent=0)
			if not os.path.isfile(Target):
				Temp = DownloadFile(Desktop["Url"], Target, lambda Done, Total: self.Set(Percent=int(Done * 100 / Total) if Total else 0))
				Wanted = str(Desktop.get("Sha256") or "").lower()
				if Wanted and FileSha(Temp) != Wanted:
					os.remove(Temp)
					raise ValueError("the download was damaged (its checksum didn't match)")

				os.replace(Temp, Target)

			self.Set(State="Installing")
			Info = InspectPackage(Target)
			if not Info.get("Ok"):
				os.remove(Target)
				raise ValueError(Info.get("Error") or "the package didn't pass its checks")

			if ReadUpdateState().get("Version") != Version:
				InstallPackageFiles(Target, Info)

			self.Set(State="Ready", Latest=Version)
		except Exception as Error:
			self.Set(State="Error", Error=CleanError(str(Error)))

	def Restart(self):
		# --> Note: starts a fresh Starfetch Music (which loads the new version) and closes this one
		Program, Args = MusicCommand()
		Command = StartCommand(True)
		Window = MusicHandler.Window

		def Go():
			time.sleep(0.4)
			if MusicHandler.Server:
				MusicHandler.Server.shutdown()
				MusicHandler.Server.server_close()

			subprocess.Popen(Command, creationflags=NoWindow(), env=FreshEnv())
			try:
				if Window:
					Window.destroy()
			finally:
				os._exit(0)

		threading.Thread(target=Go, daemon=True).start()


def MusicUiFolder():
	for Folder in (os.path.join(SourceDir, "ui"), os.path.join(BundleDir, "ui")):
		if os.path.isfile(os.path.join(Folder, "music.html")):
			return Folder

	return os.path.join(SourceDir, "ui")


def StartMusicServers(Headless=False):
	Library = MusicLibrary()
	Sync = MusicSync(Library)
	MusicHandler.Library = Library
	MusicHandler.Sync = Sync
	MusicHandler.Updater = MusicUpdater()
	MusicHandler.Discord = DiscordPresence(Library)
	MusicHandler.Token = base64.urlsafe_b64encode(os.urandom(24)).decode("ascii").rstrip("=")
	MusicHandler.Folder = MusicUiFolder()
	try:
		Server = http.server.ThreadingHTTPServer(("127.0.0.1", MusicUiPort), MusicHandler)
	except OSError:
		Server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), MusicHandler)

	Server.daemon_threads = True
	MusicHandler.Server = Server
	threading.Thread(target=Server.serve_forever, daemon=True).start()
	Sync.Start()
	Library.ScanLater()

	def CheckLater():
		time.sleep(20)
		try:
			if LoadSettings()[0].get("AutoUpdate", True) and OnlineUpdates:
				MusicHandler.Updater.Check()
		except Exception:
			pass

	if not Headless:
		threading.Thread(target=CheckLater, daemon=True).start()

	return Library, Sync, Server.server_address[1]


def MusicIconPath():
	# --> Note: copied to a fixed place, since shortcuts need an icon path that doesn't move when Starfetch updates
	Stable = os.path.join(DataDir, "music.ico")
	for Folder in (os.path.join(SourceDir, "assets"), os.path.join(BundleDir, "assets")):
		Source = os.path.join(Folder, "music.ico")
		if os.path.isfile(Source):
			try:
				if not os.path.isfile(Stable) or os.path.getsize(Stable) != os.path.getsize(Source):
					os.makedirs(DataDir, exist_ok=True)
					shutil.copyfile(Source, Stable)
			except OSError:
				return Source

			return Stable

	return Stable if os.path.isfile(Stable) else None


def FreshEnv():
	# --> Note: Starfetch.exe unpacks itself into a temporary _MEI folder. A copy started from inside it would reuse that folder,
	# --> Note: which is deleted when this copy closes, and then crash ("Failed to resolve Python.Runtime.Loader.Initialize").
	# --> Note: These settings make the new copy unpack its own files, like a normal start
	Unpacked = getattr(sys, "_MEIPASS", None)
	Env = {Key: Value for Key, Value in os.environ.items() if not Key.upper().startswith(("_PYI_", "_MEIPASS"))}
	# --> Note: settings that point into this copy's temporary folder (Tcl, certificates and the like) go too, since it's about to disappear
	if Unpacked:
		Env = {Key: Value for Key, Value in Env.items() if Key.upper() == "PATH" or Unpacked.lower() not in Value.lower()}
		Env["PATH"] = os.pathsep.join(Part for Part in Env.get("PATH", "").split(os.pathsep) if Unpacked.lower() not in Part.lower())

	Env["PYINSTALLER_RESET_ENVIRONMENT"] = "1"
	for Key in ("STARFETCH_NOTICE", "STARFETCH_BUNDLED"):
		Env.pop(Key, None)

	return Env


def StartCommand(Music):
	# --> Note: always starts through the launcher, which picks the newest installed version. Starting a version's own app.py
	# --> Note: directly (as 1.12.4 and earlier did when run from source) kept reopening that one version forever
	Extra = ["--music"] if Music else []
	if getattr(sys, "frozen", False):
		return [sys.executable] + Extra

	Quiet = os.path.join(os.path.dirname(sys.executable), "pythonw.exe")
	Python = Quiet if os.path.isfile(Quiet) else sys.executable
	Launcher = LaunchScript if os.path.basename(LaunchScript).lower() == "launcher.py" and os.path.isfile(LaunchScript) else os.path.join(BundleDir, "launcher.py")
	if not os.path.isfile(Launcher):
		Launcher = os.path.join(SourceDir, "app.py")

	return [Python, Launcher] + Extra


def MusicCommand():
	Command = StartCommand(True)
	return Command[0], " ".join(f'"{Part}"' for Part in Command[1:])


def OpenMusicApp():
	subprocess.Popen(StartCommand(True), creationflags=NoWindow(), env=FreshEnv())


def MakeMusicShortcuts(Force=False):
	# --> Note: puts "Starfetch Music" in the Start menu and on the desktop once, with its own icon, so it opens like its own app
	if os.name != "nt":
		return False

	Marker = os.path.join(DataDir, "music-shortcuts.txt")
	try:
		with open(Marker) as File:
			Made = File.read().strip()
	except OSError:
		Made = ""

	# --> Note: made again once by 1.12, which adds the Starfetch shortcut next to Starfetch Music's
	# --> Note: made again by 1.12.5, whose shortcuts go through the launcher so they always open the newest version
	if Made and ParseVersion(Made) >= ParseVersion("1.12.5") and not Force:
		return True

	Program, Args = MusicCommand()
	Script = (
		"$Shell = New-Object -ComObject WScript.Shell; "
		"foreach ($Place in @([Environment]::GetFolderPath('Programs'), [Environment]::GetFolderPath('Desktop'))) { "
		"$Link = $Shell.CreateShortcut((Join-Path $Place 'Starfetch Music.lnk')); "
		"$Link.TargetPath = $env:SF_TARGET; $Link.Arguments = $env:SF_ARGS; $Link.WorkingDirectory = $env:SF_DIR; "
		"if ($env:SF_ICON) { $Link.IconLocation = $env:SF_ICON }; $Link.Description = 'Starfetch Music'; $Link.Save(); "
		"if ($env:SF_MAIN) { $Main = $Shell.CreateShortcut((Join-Path $Place 'Starfetch.lnk')); "
		"$Main.TargetPath = $env:SF_MAIN; $Main.Arguments = $env:SF_MAINARGS; $Main.WorkingDirectory = $env:SF_DIR; $Main.Description = 'Starfetch'; $Main.Save() } }"
	)
	# --> Note: Starfetch gets the same pair of shortcuts, so both apps are in the Start menu and on the desktop side by side
	MainCommand = StartCommand(False)
	Main, MainArgs = MainCommand[0], " ".join(f'"{Part}"' for Part in MainCommand[1:])
	Env = dict(os.environ, SF_TARGET=Program, SF_ARGS=Args, SF_DIR=os.path.dirname(Program), SF_ICON=MusicIconPath() or "", SF_MAIN=Main, SF_MAINARGS=MainArgs)
	try:
		Result = subprocess.run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-Command", Script], env=Env, capture_output=True, timeout=60, creationflags=NoWindow())
		if Result.returncode == 0:
			with open(Marker, "w") as File:
				File.write(AppVersion)

			return True
	except Exception:
		pass

	return False


def SetWindowIcon(Title, Icon):
	# --> Note: gives the music window its own icon in the title bar and taskbar
	if os.name != "nt" or not Icon:
		return

	try:
		User = ctypes.windll.user32
		User.LoadImageW.restype = ctypes.c_void_p
		User.FindWindowW.restype = ctypes.c_void_p
		User.SendMessageW.argtypes = [ctypes.c_void_p, ctypes.c_uint, ctypes.c_void_p, ctypes.c_void_p]
		Handle = None
		for _ in range(40):
			Handle = User.FindWindowW(None, Title)
			if Handle:
				break

			time.sleep(0.1)

		if not Handle:
			return

		for Which, Side in ((1, 256), (0, 32)):
			Picture = User.LoadImageW(None, Icon, 1, Side, Side, 0x10)
			if Picture:
				User.SendMessageW(Handle, 0x80, Which, Picture)
	except Exception:
		pass


def MusicMain():
	FixStreams()
	# --> Note: the launcher's "did this update start?" marker is cleared right away here; Starfetch and Starfetch Music share it, and opening both
	# --> Note: within a moment of each other could otherwise look like a failed update and roll it back
	try:
		os.remove(BootMarkerPath)
	except OSError:
		pass

	# --> Note: if Starfetch Music is already open, that window comes to the front instead of a second copy opening
	try:
		Opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
		Request = urllib.request.Request(f"http://127.0.0.1:{MusicUiPort}/api/focus", data=b"{}", method="POST", headers={"X-Starfetch-Focus": "1"})
		with Opener.open(Request, timeout=1.5) as Response:
			if Response.status == 200:
				return
	except Exception:
		pass

	threading.Thread(target=MakeMusicShortcuts, daemon=True).start()
	if os.name == "nt":
		try:
			ctypes.windll.shell32.SetCurrentProcessExplicitAppUserModelID("Starfetch.Music")
		except Exception:
			pass

	Library, Sync, Port = StartMusicServers()
	Window = webview.create_window("Starfetch Music", url=f"http://127.0.0.1:{Port}/?t={MusicHandler.Token}", width=1280, height=820, min_size=(900, 600), background_color="#0b0b10")
	MusicHandler.Window = Window
	threading.Thread(target=SetWindowIcon, args=("Starfetch Music", MusicIconPath()), daemon=True).start()
	webview.start(debug="--debug" in sys.argv)


# --> Main <--
def Main():
	if "--music" in sys.argv:
		MusicMain()
		return

	FixStreams()
	Bridge = Api(ImportYtDlp(), ImportGalleryDl())
	if os.environ.get("STARFETCH_NOTICE"):
		Bridge._Notify("Error", os.environ.pop("STARFETCH_NOTICE"))

	try:
		LivePath = PrepareLiveUi(UiPath)
	except Exception:
		LivePath = None

	Window = webview.create_window(
		AppName,
		url=LivePath or UiPath,
		js_api=Bridge,
		width=1240,
		height=820,
		min_size=(940, 640),
		background_color="#0c0920",
	)
	Bridge._Window = Window
	Bridge._LivePath = LivePath
	webview.start(debug="--debug" in sys.argv)


if __name__ == "__main__":
	Main()
