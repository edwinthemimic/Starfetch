# --> Imports <--
import os
import shutil
import stat
import sys
import zipfile

# --> Config <--
Here = os.path.dirname(os.path.abspath(__file__))
Project = os.path.dirname(Here)
def FirstFolder(*Choices):
	return next((Choice for Choice in Choices if os.path.isdir(Choice)), Choices[0])

# --> Note: works both in the GitHub layout (desktop/ and android/deps/) and the original side-by-side folders
Desktop = os.environ.get("STARFETCH_DESKTOP") or FirstFolder(os.path.join(os.path.dirname(Project), "desktop"), os.path.join(os.path.dirname(Project), "Starfetch"))
Binaries = os.environ.get("STARFETCH_BINARIES") or FirstFolder(os.path.join(Project, "deps", "youtubedl-android"), os.path.join(os.path.dirname(Project), "yausername", "youtubedl-android"))
Assets = os.path.join(Project, "assets")
Libs = os.path.join(Project, "lib", "arm64-v8a")
PythonLibs = os.path.join(Binaries, "library", "src", "main", "jniLibs", "arm64-v8a")
FfmpegLibs = os.path.join(Binaries, "ffmpeg", "src", "main", "jniLibs", "arm64-v8a")
StarfetchFiles = ["app.py", "launcher.py", "CHANGELOG.md", "README.md"]
SkipParts = ("__pycache__", ".dist-info/RECORD")

# --> Functions <--
def IsLink(Info):
	return stat.S_ISLNK(Info.external_attr >> 16)

def Repack(Source, Target):
	# --> Note: symlinks become a ".links" list, because Java's unzip can't make them
	Links = []
	with zipfile.ZipFile(Source) as In, zipfile.ZipFile(Target, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as Out:
		for Info in In.infolist():
			if IsLink(Info):
				Links.append(f"{Info.filename}\t{In.read(Info).decode()}")
				continue

			if Info.is_dir():
				continue

			Out.writestr(Info.filename, In.read(Info))

		Out.writestr(".links", "\n".join(Links) + "\n")

	print(f"{os.path.basename(Target)}: {os.path.getsize(Target) // 1024} KB, {len(Links)} links")

def PackWheels(Target):
	with zipfile.ZipFile(Target, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as Out:
		Seen = set()
		for Name in sorted(os.listdir(os.path.join(Project, "wheels"))):
			with zipfile.ZipFile(os.path.join(Project, "wheels", Name)) as In:
				for Info in In.infolist():
					if Info.is_dir() or Info.filename in Seen or any(Part in Info.filename for Part in SkipParts):
						continue

					Seen.add(Info.filename)
					Out.writestr(Info.filename, In.read(Info))

	print(f"site.zip: {os.path.getsize(Target) // 1024} KB")

def PackStarfetch(Target):
	with zipfile.ZipFile(Target, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as Out:
		for Name in StarfetchFiles:
			Out.write(os.path.join(Desktop, Name), Name)

		for Name in sorted(os.listdir(os.path.join(Desktop, "ui"))):
			Out.write(os.path.join(Desktop, "ui", Name), f"ui/{Name}")

		for Name in ("mobile.py", "phone.js", "separate.py"):
			Out.write(os.path.join(Project, "python", Name), Name)

	print(f"starfetch.zip: {os.path.getsize(Target) // 1024} KB")

# --> Main <--
def Main():
	shutil.rmtree(Assets, ignore_errors=True)
	shutil.rmtree(os.path.join(Project, "lib"), ignore_errors=True)
	os.makedirs(Assets)
	os.makedirs(Libs)

	Repack(os.path.join(PythonLibs, "libpython.zip.so"), os.path.join(Assets, "python.zip"))
	Repack(os.path.join(FfmpegLibs, "libffmpeg.zip.so"), os.path.join(Assets, "ffmpeg.zip"))
	PackWheels(os.path.join(Assets, "site.zip"))
	PackStarfetch(os.path.join(Assets, "starfetch.zip"))
	# --> Note: Inter (SIL Open Font License) for Starfetch Music
	os.makedirs(os.path.join(Assets, "fonts"))
	for Name in ("Inter.ttf", "OFL.txt"):
		shutil.copy(os.path.join(Project, "fonts", Name), os.path.join(Assets, "fonts", Name))

	for Folder, Name in ((PythonLibs, "libpython.so"), (PythonLibs, "libqjs.so"), (FfmpegLibs, "libffmpeg.so"), (FfmpegLibs, "libffprobe.so")):
		shutil.copy(os.path.join(Folder, Name), os.path.join(Libs, Name))

	# --> Note: sherpa-onnx (Apache-2.0) and onnxruntime (MIT) run the vocal separator; fetch_deps.sh downloads them
	for Name in ("libonnxruntime.so", "libsherpa-onnx-c-api.so"):
		shutil.copy(os.path.join(Project, "deps", "sherpa-onnx", Name), os.path.join(Libs, Name))

	print("Native libs:", ", ".join(sorted(os.listdir(Libs))))

if __name__ == "__main__":
	sys.exit(Main())
