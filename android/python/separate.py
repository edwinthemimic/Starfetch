# --> Imports <--
import array
import ctypes
import os
import sys
import tarfile


# --> Config <--
Rate = 44100
# --> Note: chunk, overlap and edge guard in seconds, per model: MDX-Net needs chunks within one 5.9 s window to stay near 1.2 GB of memory,
# --> Note: Spleeter is light but rough at chunk edges, so it gets long chunks and guarded overlaps
Shapes = {"uvr": (5.4, 0.5, 0.0), "spleeter": (30.0, 2.0, 0.4)}
GuardSeconds = 0.0


# --> C structures (sherpa-onnx c-api.h) <--
class SpleeterConfig(ctypes.Structure):
	_fields_ = [("vocals", ctypes.c_char_p), ("accompaniment", ctypes.c_char_p)]


class UvrConfig(ctypes.Structure):
	_fields_ = [("model", ctypes.c_char_p)]


class ModelConfig(ctypes.Structure):
	_fields_ = [("spleeter", SpleeterConfig), ("uvr", UvrConfig), ("num_threads", ctypes.c_int32), ("debug", ctypes.c_int32), ("provider", ctypes.c_char_p)]


class Config(ctypes.Structure):
	_fields_ = [("model", ModelConfig)]


class Stem(ctypes.Structure):
	_fields_ = [("samples", ctypes.POINTER(ctypes.POINTER(ctypes.c_float))), ("num_channels", ctypes.c_int32), ("n", ctypes.c_int32)]


class Output(ctypes.Structure):
	_fields_ = [("stems", ctypes.POINTER(Stem)), ("num_stems", ctypes.c_int32), ("sample_rate", ctypes.c_int32)]


# --> Functions <--
def Load(Folder):
	# --> Note: onnxruntime is loaded first so the separation library finds it already in memory
	ctypes.CDLL(os.path.join(Folder, "libonnxruntime.so"), mode=ctypes.RTLD_GLOBAL)
	Lib = ctypes.CDLL(os.path.join(Folder, "libsherpa-onnx-c-api.so"))
	Lib.SherpaOnnxCreateOfflineSourceSeparation.restype = ctypes.c_void_p
	Lib.SherpaOnnxCreateOfflineSourceSeparation.argtypes = [ctypes.POINTER(Config)]
	Lib.SherpaOnnxDestroyOfflineSourceSeparation.argtypes = [ctypes.c_void_p]
	Lib.SherpaOnnxOfflineSourceSeparationProcess.restype = ctypes.POINTER(Output)
	Lib.SherpaOnnxOfflineSourceSeparationProcess.argtypes = [ctypes.c_void_p, ctypes.POINTER(ctypes.POINTER(ctypes.c_float)), ctypes.c_int32, ctypes.c_int32, ctypes.c_int32]
	Lib.SherpaOnnxDestroySourceSeparationOutput.argtypes = [ctypes.POINTER(Output)]
	return Lib


def ReadPart(Path, Start, Count):
	with open(Path, "rb") as Source:
		Source.seek(Start * 4)
		Data = array.array("f")
		Data.frombytes(Source.read(Count * 4))
	return Data


def Blend(Previous, Fresh):
	# --> Note: the overlap fades from one chunk into the next. The outer edges of each chunk can be rough (Spleeter even spikes there),
	# --> Note: so the first part of the overlap uses only the earlier chunk and the last part only the newer one, with the fade in between
	Size = len(Previous)
	Guard = min(int(GuardSeconds * Rate), Size // 3)
	Fade = max(1, Size - 2 * Guard)
	for Index in range(Size):
		Weight = min(1.0, max(0.0, (Index - Guard + 0.5) / Fade))
		Fresh[Index] = Previous[Index] * (1 - Weight) + Fresh[Index] * Weight
	return Fresh


def Unpack(Archive, Target):
	# --> Note: unpacks a downloaded model archive, refusing any path that would land outside the target folder
	with tarfile.open(Archive, "r:*") as Source:
		Source.extractall(Target, filter="data")
	print("done", flush=True)


def Edges(Data, Valid, First, Last):
	# --> Note: the very start and end of the song fade in and out over a few milliseconds, since the model's output can spike right at the edge
	Ramp = min(2048, Valid // 4)
	if First:
		for Index in range(Ramp):
			Data[Index] *= Index / Ramp
	if Last:
		for Index in range(Ramp):
			Data[Valid - 1 - Index] *= Index / Ramp
		for Index in range(Valid, len(Data)):
			Data[Index] = 0.0


def Main():
	if sys.argv[1] == "unpack":
		Unpack(sys.argv[2], sys.argv[3])
		return

	global GuardSeconds
	Folder, Model, Left, Right, Out, Threads = sys.argv[1:7]
	ChunkSeconds, BlendSeconds, GuardSeconds = Shapes["spleeter" if "|" in Model else "uvr"]
	Lib = Load(Folder)
	Settings = Config()
	if "|" in Model:
		# --> Note: Spleeter comes as two files, "vocals|accompaniment"
		Vocals, Backing = Model.split("|")
		Settings.model.spleeter.vocals = Vocals.encode()
		Settings.model.spleeter.accompaniment = Backing.encode()
	else:
		Settings.model.uvr.model = Model.encode()
	Settings.model.num_threads = int(Threads)
	Settings.model.debug = 0
	Settings.model.provider = b"cpu"
	Engine = Lib.SherpaOnnxCreateOfflineSourceSeparation(ctypes.byref(Settings))
	if not Engine:
		print("error The separation model couldn't be loaded", flush=True)
		sys.exit(2)

	Total = os.path.getsize(Left) // 4
	Chunk = int(ChunkSeconds * Rate)
	Overlap = int(BlendSeconds * Rate)
	Names = ["vocals", "inst"]
	Files = {(Name, Side): open(f"{Out}.{Name}.{Side}.f32", "wb") for Name in Names for Side in "LR"}
	Held = {}
	Start = 0
	try:
		while Start < Total:
			Count = min(Chunk + Overlap, Total - Start)
			Channels = [ReadPart(Left, Start, Count), ReadPart(Right, Start, Count)]
			Buffers = [(ctypes.c_float * Count).from_buffer(Channel) for Channel in Channels]
			Pointers = (ctypes.POINTER(ctypes.c_float) * 2)(*[ctypes.cast(Buffer, ctypes.POINTER(ctypes.c_float)) for Buffer in Buffers])
			if Start > 0:
				# --> Note: a fresh engine for every chunk; onnxruntime otherwise keeps its working memory and nearly doubles what the separation needs
				Lib.SherpaOnnxDestroyOfflineSourceSeparation(Engine)
				Engine = Lib.SherpaOnnxCreateOfflineSourceSeparation(ctypes.byref(Settings))
				if not Engine:
					print("error The separation model couldn't be loaded", flush=True)
					sys.exit(2)

			Result = Lib.SherpaOnnxOfflineSourceSeparationProcess(Engine, Pointers, 2, Count, Rate)
			if not Result:
				print("error The model couldn't separate this song", flush=True)
				sys.exit(3)

			Last = Start + Count >= Total
			for Number, Name in enumerate(Names[:Result.contents.num_stems]):
				Piece = Result.contents.stems[Number]
				for Channel, Side in enumerate("LR"):
					Data = array.array("f")
					Valid = min(Piece.n, Count)
					Data.frombytes(ctypes.string_at(Piece.samples[Channel], Valid * 4))
					# --> Note: Spleeter hands back a few samples less than it was given; padding keeps every chunk lined up
					if len(Data) < Count:
						Data.extend(array.array("f", bytes(4 * (Count - len(Data)))))
					Edges(Data, Valid, Start == 0, Last)
					if (Name, Side) in Held:
						Data[:len(Held[(Name, Side)])] = Blend(Held[(Name, Side)], Data[:len(Held[(Name, Side)])])
					Keep = 0 if Last else min(Overlap, len(Data))
					Files[(Name, Side)].write(Data[:len(Data) - Keep].tobytes())
					Held[(Name, Side)] = Data[len(Data) - Keep:] if Keep else array.array("f")
					if not Keep:
						Held.pop((Name, Side), None)

			Lib.SherpaOnnxDestroySourceSeparationOutput(Result)
			print(f"progress {min(1.0, (Start + Count) / Total):.4f}", flush=True)
			if Last:
				break

			Start += Chunk
	finally:
		for Handle in Files.values():
			Handle.close()

		Lib.SherpaOnnxDestroyOfflineSourceSeparation(Engine)

	print("done", flush=True)


if __name__ == "__main__":
	Main()
