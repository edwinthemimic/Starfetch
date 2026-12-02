# --> Imports <--
import hmac
import json
import mimetypes
import os
import sys
import threading
import time
import types
import urllib.parse
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

# --> Config <--
Root = os.path.dirname(os.path.abspath(__file__))
NativeDir = os.environ.get("STARFETCH_NATIVE", "")
SharedDownloads = os.environ.get("STARFETCH_DOWNLOADS", "/storage/emulated/0/Download")
Port = int(os.environ.get("STARFETCH_PORT", "8765"))
Token = os.environ.get("STARFETCH_TOKEN", "")
BinDir = os.path.join(os.path.expanduser("~"), "bin")
PickWait = 15 * 60
SiteHosts = {"X": ["x.com", "twitter.com"], "TikTok": ["tiktok.com"], "Instagram": ["instagram.com"]}

# --> State <--
Events = []
EventLock = threading.Condition()
Answers = {}
Scanned = set()
JustSaved = []


# --> Events for the Android side <--
def PushEvent(Kind, **Fields):
	# --> Note: the page polls these and hands them to Java (file pickers, opening files, media scans, restarts)
	with EventLock:
		Seq = (Events[-1]["Seq"] + 1) if Events else 1
		Events.append(dict(Fields, Type=Kind, Seq=Seq))
		del Events[:-200]
		EventLock.notify_all()


def EventsAfter(After, Wait):
	with EventLock:
		Found = [Event for Event in Events if Event["Seq"] > After]
		if not Found:
			EventLock.wait(Wait)
			Found = [Event for Event in Events if Event["Seq"] > After]

		return Found


# --> Stand-in for pywebview <--
def MakeWebviewStub():
	Module = types.ModuleType("webview")
	Module.FileDialog = types.SimpleNamespace(OPEN=10, FOLDER=20, SAVE=30)
	Module.OPEN_DIALOG, Module.FOLDER_DIALOG, Module.SAVE_DIALOG = 10, 20, 30
	Module.windows = []
	Module.create_window = lambda *Args, **Options: None
	Module.start = lambda *Args, **Options: None
	sys.modules["webview"] = Module


def Extensions(FileTypes):
	# --> Note: "Videos (*.mp4;*.mov)" -> [".mp4", ".mov"]; "All files (*.*)" adds nothing
	Found = []
	for Label in FileTypes or ():
		Inside = Label[Label.find("(") + 1:Label.rfind(")")]
		Found += [Part.strip()[1:].lower() for Part in Inside.split(";") if Part.strip().startswith("*.") and Part.strip() != "*.*"]

	return sorted(set(Found))


class PhoneWindow:
	# --> Note: what Starfetch calls on its window; dialogs become the phone's file picker
	def create_file_dialog(self, Kind, directory=None, allow_multiple=False, file_types=(), save_filename=None, **Rest):
		if Kind == 30:
			Folder = directory if directory and os.access(directory, os.W_OK) else SharedDownloads
			return os.path.join(Folder, save_filename or "Starfetch file")

		if Kind == 20:
			PushEvent("toast", Text="On a phone, files are saved to Download/Starfetch.")
			return None

		Id = uuid.uuid4().hex[:10]
		Done = threading.Event()
		Answers[Id] = {"Done": Done, "Paths": None}
		PushEvent("pick", Id=Id, Multiple=bool(allow_multiple), Extensions=Extensions(file_types))
		Done.wait(PickWait)
		Paths = Answers.pop(Id, {}).get("Paths")
		return list(Paths) if Paths else None

	def load_url(self, Url):
		return None

	def destroy(self):
		return None


# --> Android paths and tools <--
def LinkBinaries():
	# --> Note: Android only runs programs shipped as lib*.so; these links give them the names yt-dlp looks for
	os.makedirs(BinDir, exist_ok=True)
	for Name, Library in (("ffmpeg", "libffmpeg.so"), ("ffprobe", "libffprobe.so"), ("qjs", "libqjs.so")):
		Link = os.path.join(BinDir, Name)
		Target = os.path.join(NativeDir, Library)
		if os.path.islink(Link) or os.path.exists(Link):
			os.remove(Link)

		if os.path.isfile(Target):
			os.symlink(Target, Link)


def AndroidFonts():
	Wanted = [("Roboto", "Roboto-Regular.ttf"), ("Roboto Bold", "Roboto-Bold.ttf"), ("Roboto Black", "Roboto-Black.ttf"), ("Noto Serif", "NotoSerif-Regular.ttf"), ("Noto Serif Bold", "NotoSerif-Bold.ttf"), ("Cutive Mono", "CutiveMono.ttf"), ("Dancing Script", "DancingScript-Regular.ttf"), ("Coming Soon", "ComingSoon.ttf")]
	Found = [{"Name": Name, "Path": os.path.join("/system/fonts", File)} for Name, File in Wanted if os.path.isfile(os.path.join("/system/fonts", File))]
	if not Found and os.path.isdir("/system/fonts"):
		Found = [{"Name": os.path.splitext(File)[0], "Path": os.path.join("/system/fonts", File)} for File in sorted(os.listdir("/system/fonts")) if File.endswith(".ttf")][:12]

	return Found


def Patch(App):
	App.DownloadsDir = lambda: SharedDownloads
	App.DefaultSettings["Folder"] = SharedDownloads
	App.FindFfmpeg = lambda: os.path.join(BinDir, "ffmpeg") if os.path.exists(os.path.join(BinDir, "ffmpeg")) else None
	App.FindJsRuntime = lambda: ("quickjs", os.path.join(BinDir, "qjs")) if os.path.exists(os.path.join(BinDir, "qjs")) else (None, None)
	App.FindFonts = AndroidFonts
	App.ReadClipboard = lambda: ""
	App.OpenPath = lambda Path: PushEvent("open", Path=Path)
	App.RevealPath = lambda Path: PushEvent("open", Path=os.path.dirname(Path))

	def RestartApp(Self):
		with Self._Lock:
			if Self._Current:
				Self._Notify("Error", "Something is still downloading. Restart when it's done.")
				return False

		PushEvent("restart")
		return True

	def Persist(Self, Original=App.Api._Persist):
		# --> Note: new files in History get added to the phone's gallery and Files app
		Result = Original(Self)
		for Entry in list(Self._History)[:20]:
			Path = Entry.get("Path")
			if Path and Path not in Scanned and os.path.isfile(Path):
				Scanned.add(Path)
				JustSaved.append(Path)
				PushEvent("scan", Path=Path)

		return Result

	def PhoneBusy(Self):
		# --> Note: read every few seconds by the phone's download notification
		Ended = ("Done", "Failed", "Cancelled", "Skipped")
		with Self._Lock:
			Active = [Item for Item in Self._Items if Item.get("Status") not in Ended and Item.get("Kind") != "Gif"]
			Current = next((Item for Item in Active if Item.get("Status") != "Queued"), Active[0] if Active else None)
			Saved = list(JustSaved)
			JustSaved.clear()

		Title = Current and (Current.get("Current") or Current.get("Title") or Current.get("Url"))
		return {"Active": len(Active), "Title": Title, "Percent": Current and Current.get("Percent"), "Saved": Saved}

	App.Api.PhoneBusy = PhoneBusy

	def FindSite(Kind):
		Kind = next((Key for Key in App.GallerySites if Key.lower() == str(Kind).lower()), "X")
		return Kind, App.GallerySites[Kind]

	def SignIn(Self, Kind="X"):
		# --> Note: the phone opens its own sign-in screen and sends the cookies back through PhoneSignedIn
		Kind, Site = FindSite(Kind)
		PushEvent("signin", Site=Kind, Name=Site["Name"], Url=Site["Login"], Hosts=SiteHosts[Kind], Needs=sorted(Site["Needs"]))
		return True

	def PhoneSignedIn(Self, Kind, Cookies):
		Kind, Site = FindSite(Kind)
		Rows = []
		for Host, Header in (Cookies or {}).items():
			for Part in str(Header or "").split(";"):
				Name, Sep, Value = Part.strip().partition("=")
				if Sep and Name:
					Rows.append({"Name": Name, "Value": Value, "Domain": "." + Host, "Path": "/", "Secure": True, "Expires": int(time.time()) + 365 * 86400})

		Names = {Row["Name"] for Row in Rows if Row["Value"]}
		if not Site["Needs"] <= Names:
			Self._Notify("Error", f"Didn't finish signing in to {Site['Name']}. Try again and finish logging in before closing.")
			return False

		App.SaveCookieFile(Rows, Site["Cookie"])
		Self._Log(f"Signed in to {Site['Name']}, sign-in saved on this phone.")
		Self._Notify("Ok", f"Signed in to {Site['Name']}. Retrying anything that needed it.")
		with Self._Lock:
			Waiting = [Item["Id"] for Item in Self._Items if Item.get("SignIn") == Kind.lower() and Item["Status"] == "Failed"]

		for Id in Waiting:
			Self.Retry(Id)

		return True

	def SignOut(Self, Kind="X", Original=App.Api.SignOut):
		# --> Note: also forget the site's cookies on the phone, so the next sign-in starts fresh
		Kind, Site = FindSite(Kind)
		PushEvent("signout", Site=Kind, Hosts=SiteHosts[Kind])
		return Original(Self, Kind)

	# --> Note: the phone updates the whole app (APK) from Java, so the desktop's own GitHub updater stays off here
	App.OnlineUpdates = False
	App.Api.RestartApp = RestartApp
	App.Api._Persist = Persist
	App.Api.SignIn = SignIn
	App.Api.PhoneSignedIn = PhoneSignedIn
	App.Api.SignOut = SignOut


def LoadStarfetch():
	# --> Note: the same launcher as on PC, so packages installed from the Updates page are used here too
	sys.path.insert(0, Root)
	MakeWebviewStub()
	import launcher
	return launcher.Choose()


# --> Server <--
def ServePage(App):
	with open(App.UiPath, "r", encoding="utf-8") as File:
		Page = File.read()

	# --> Note: the phone bridge script runs before Starfetch's own, so window.pywebview exists when it starts
	return Page.replace("<script>", '<script src="/phone.js"></script>\n<script>', 1)


def MakeHandler(App, Bridge):
	class Handler(BaseHTTPRequestHandler):
		protocol_version = "HTTP/1.1"

		def log_message(self, *Args):
			pass

		def Send(self, Code, Body, Kind="application/json"):
			Data = Body if isinstance(Body, bytes) else Body.encode("utf-8")
			self.send_response(Code)
			self.send_header("Content-Type", Kind)
			self.send_header("Content-Length", str(len(Data)))
			self.send_header("Cache-Control", "no-store")
			self.end_headers()
			self.wfile.write(Data)

		def Allowed(self):
			# --> Note: other apps on the phone can reach this port, so every call needs the secret token
			Query = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
			Given = self.headers.get("X-Token") or (Query.get("t") or [""])[0]
			Host = (self.headers.get("Host") or "").split(":")[0]
			# --> Note: also refuses other host names (DNS rebinding), and compares the token in constant time
			return bool(Token) and Host in ("127.0.0.1", "localhost") and hmac.compare_digest(Given.encode("utf-8"), Token.encode("utf-8"))

		def do_GET(self):
			Path = urllib.parse.urlparse(self.path).path
			if Path in ("/", "/index.html"):
				if not self.Allowed():
					return self.Send(403, "Forbidden", "text/plain")

				return self.Send(200, ServePage(App), "text/html; charset=utf-8")

			if Path == "/phone.js":
				with open(os.path.join(Root, "phone.js"), "rb") as File:
					return self.Send(200, File.read(), "text/javascript; charset=utf-8")

			if Path == "/events":
				if not self.Allowed():
					return self.Send(403, "{}")

				After = int((urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query).get("after") or ["0"])[0])
				return self.Send(200, json.dumps({"Events": EventsAfter(After, 20)}))

			Folder = os.path.normpath(os.path.dirname(App.UiPath))
			Local = os.path.normpath(os.path.join(Folder, Path.lstrip("/")))
			if Local.startswith(Folder + os.sep) and os.path.isfile(Local):
				with open(Local, "rb") as File:
					return self.Send(200, File.read(), mimetypes.guess_type(Local)[0] or "application/octet-stream")

			self.Send(404, "Not found", "text/plain")

		def do_POST(self):
			if not self.Allowed():
				return self.Send(403, "{}")

			Path = urllib.parse.urlparse(self.path).path
			Body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
			Data = json.loads(Body or b"null")
			if Path == "/answer":
				Waiting = Answers.get(Data.get("Id"))
				if Waiting:
					Waiting["Paths"] = Data.get("Paths") or None
					Waiting["Done"].set()

				return self.Send(200, "{}")

			Name = Path.rsplit("/", 1)[-1]
			Method = getattr(Bridge, Name, None)
			if not Path.startswith("/call/") or Name.startswith("_") or not callable(Method):
				return self.Send(404, json.dumps({"Error": f"No such call: {Name}"}))

			try:
				Result = Method(*(Data or []))
				self.Send(200, json.dumps({"Result": Result}, default=str))
			except Exception as Error:
				self.Send(500, json.dumps({"Error": f"{type(Error).__name__}: {Error}"}))

	return Handler


# --> Main <--
def Main():
	LinkBinaries()
	App = LoadStarfetch()
	Patch(App)
	Bridge = App.Api(App.ImportYtDlp(), App.ImportGalleryDl())
	Bridge._Window = PhoneWindow()
	Bridge._LivePath = None
	for Entry in Bridge._History:
		if Entry.get("Path"):
			Scanned.add(Entry["Path"])

	if os.environ.get("STARFETCH_NOTICE"):
		Bridge._Notify("Error", os.environ.pop("STARFETCH_NOTICE"))

	Server = ThreadingHTTPServer(("127.0.0.1", Port), MakeHandler(App, Bridge))
	Server.daemon_threads = True
	print(f"STARFETCH READY {Port} {App.AppVersion}", flush=True)
	Server.serve_forever()


if __name__ == "__main__":
	Main()
