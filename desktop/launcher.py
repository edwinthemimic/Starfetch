# --> Imports <--
import importlib.util
import json
import os
import re
import sys

# --> Config <--
AppName = "Starfetch"

if os.name == "nt":
	DataDir = os.path.join(os.environ.get("APPDATA") or os.path.expanduser("~"), AppName)
else:
	DataDir = os.path.join(os.path.expanduser("~"), ".config", AppName)

AppDir = os.path.join(DataDir, "app")
StatePath = os.path.join(AppDir, "state.json")
MarkerPath = os.path.join(AppDir, "booting")


# --> Functions <--
def ReadState():
	try:
		with open(StatePath, "r", encoding="utf-8") as File:
			return json.load(File)
	except Exception:
		return {}


def WriteState(State):
	os.makedirs(AppDir, exist_ok=True)
	with open(StatePath, "w", encoding="utf-8") as File:
		json.dump(State, File, indent=1)


def VersionOf(Text):
	return tuple(int(Part) for Part in re.findall(r"\d+", Text or "")[:4])


def LoadUpdate(Folder):
	Spec = importlib.util.spec_from_file_location("app", os.path.join(Folder, "app.py"))
	Module = importlib.util.module_from_spec(Spec)
	sys.modules["app"] = Module
	Spec.loader.exec_module(Module)
	return Module


def GiveUp(State, Reason):
	# --> Note: fall back to the version before the broken one, or the built-in one, and remember the broken one
	Bad = State.get("Bad") or []
	Bad = sorted(set(([Bad] if isinstance(Bad, str) else list(Bad)) + [State.get("Version")]) - {None})
	Previous = State.get("Previous")
	if Previous and os.path.isfile(os.path.join(Previous, "app.py")):
		WriteState({"Active": Previous, "Version": State.get("PreviousVersion"), "Previous": None, "Bad": Bad})
	else:
		WriteState({"Active": None, "Version": None, "Previous": None, "Bad": Bad})

	os.environ["STARFETCH_NOTICE"] = Reason


def Choose():
	import app as Bundled
	os.environ["STARFETCH_BUNDLED"] = Bundled.AppVersion
	State = ReadState()

	if State.get("Active") and os.path.exists(MarkerPath):
		os.remove(MarkerPath)
		GiveUp(State, f"Starfetch {State.get('Version')} didn't start properly, so it went back to the previous version.")
		State = ReadState()

	Active = State.get("Active")
	Usable = Active and os.path.isfile(os.path.join(Active, "app.py"))
	if not Usable or VersionOf(State.get("Version")) <= VersionOf(Bundled.AppVersion):
		return Bundled

	os.makedirs(AppDir, exist_ok=True)
	with open(MarkerPath, "w") as File:
		File.write(State.get("Version") or "")

	try:
		return LoadUpdate(Active)
	except Exception as Error:
		os.remove(MarkerPath)
		sys.modules["app"] = Bundled
		GiveUp(State, f"Starfetch {State.get('Version')} couldn't load ({Error}), so it went back to the previous version.")
		return Bundled


# --> Main <--
if __name__ == "__main__":
	Choose().Main()
