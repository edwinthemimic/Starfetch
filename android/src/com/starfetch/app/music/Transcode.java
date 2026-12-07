package com.starfetch.app.music;

// --> Imports <--
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.starfetch.app.Engine;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Transcode {
	// --> Note: Android can't play AIFF itself, so those songs are turned into FLAC (same quality, nothing lost) with the bundled ffmpeg, then played

	// --> Config <--
	private static final String[] Types = { ".aif", ".aiff", ".aifc" };
	private static final int KeepFiles = 8;

	// --> Types <--
	public interface Done {
		void Ready(File Playable);
	}

	// --> State <--
	private static final ExecutorService Worker = Executors.newSingleThreadExecutor();
	private static final Handler Main = new Handler(Looper.getMainLooper());
	private static final Map<String, List<Done>> Waiting = new HashMap<>();

	// --> Checking <--
	public static boolean Needs(Song Item) {
		return IsAiff(Item.Path);
	}

	public static boolean IsAiff(String Path) {
		String Name = Path == null ? "" : Path.toLowerCase(Locale.ROOT);
		for (String Type : Types) {
			if (Name.endsWith(Type)) return true;
		}

		return false;
	}

	private static File Folder(Context Where) {
		return new File(Where.getCacheDir(), "aiff");
	}

	private static String Key(Song Item) {
		File Source = new File(Item.Path);
		return Integer.toHexString((Item.Path + "|" + Source.length() + "|" + Source.lastModified()).hashCode());
	}

	public static File Cached(Context Where, Song Item) {
		File Ready = new File(Folder(Where), Key(Item) + ".flac");
		return Ready.isFile() && Ready.length() > 0 ? Ready : null;
	}

	// --> Converting <--
	public static void Prepare(Context Where, Song Item, Done Then) {
		File Ready = Cached(Where, Item);
		if (Ready != null) {
			Then.Ready(Ready);
			return;
		}

		String Key = Key(Item);
		synchronized (Waiting) {
			List<Done> Others = Waiting.get(Key);
			if (Others != null) {
				Others.add(Then);
				return;
			}

			List<Done> First = new ArrayList<>();
			First.add(Then);
			Waiting.put(Key, First);
		}

		Context App = Where.getApplicationContext();
		Worker.execute(() -> {
			File Made = Convert(App, Item, Key);
			List<Done> Callers;
			synchronized (Waiting) {
				Callers = Waiting.remove(Key);
			}

			Main.post(() -> {
				for (Done Each : Callers) Each.Ready(Made);
			});
		});
	}

	private static File Convert(Context App, Song Item, String Key) {
		File Folder = Folder(App);
		Folder.mkdirs();
		File Target = new File(Folder, Key + ".flac");
		File Part = new File(Folder, Key + ".part.flac");
		File Copy = null;
		try {
			// --> Note: ffmpeg needs its libraries unpacked; this is quick when Starfetch has run before
			Engine.Prepare(App, Text -> {
			});
			File Input = Readable(App, Item, new File(Folder, Key + ".source"));
			if (!Input.getAbsolutePath().equals(Item.Path)) Copy = Input;
			ProcessBuilder Builder = Ffmpeg(App, Arrays.asList("-nostdin", "-v", "error", "-y", "-i", Input.getAbsolutePath(),
					"-map", "0:a:0", "-map_metadata", "0", "-c:a", "flac", "-compression_level", "0", Part.getAbsolutePath()));
			Builder.redirectErrorStream(true);
			Process Running = Builder.start();
			try (InputStream Talk = Running.getInputStream()) {
				byte[] Buffer = new byte[4096];
				while (Talk.read(Buffer) > 0) {
					// --> Note: drained so ffmpeg never stalls on a full pipe
				}
			}

			if (Running.waitFor() != 0 || Part.length() == 0) throw new IOException("ffmpeg couldn't read the AIFF file");

			Target.delete();
			if (!Part.renameTo(Target)) throw new IOException("Couldn't save the converted song");

			Trim(Folder);
			return Target;
		} catch (Exception Error) {
			Part.delete();
			return null;
		} finally {
			if (Copy != null) Copy.delete();
		}
	}

	// --> Shared with Remix <--
	static ProcessBuilder Ffmpeg(Context App, List<String> Args) {
		// --> Note: the bundled ffmpeg, with its libraries found where Engine unpacked them
		List<String> Command = new ArrayList<>();
		Command.add(App.getApplicationInfo().nativeLibraryDir + "/libffmpeg.so");
		Command.addAll(Args);
		ProcessBuilder Builder = new ProcessBuilder(Command);
		File Files = App.getFilesDir();
		Builder.environment().put("LD_LIBRARY_PATH", new File(Files, "python/usr/lib").getAbsolutePath() + ":" + new File(Files, "ffmpeg/usr/lib").getAbsolutePath());
		return Builder;
	}

	static File Readable(Context App, Song Item, File Spare) throws IOException {
		// --> Note: a song Android won't let us read by its path is copied through Android's media access into Spare first
		File Direct = new File(Item.Path);
		if (Direct.canRead()) return Direct;

		Spare.getParentFile().mkdirs();
		try (InputStream In = App.getContentResolver().openInputStream(Item.Link); OutputStream Out = new FileOutputStream(Spare)) {
			if (In == null) throw new IOException("Can't open " + Item.Title);

			byte[] Buffer = new byte[1 << 16];
			int Count;
			while ((Count = In.read(Buffer)) > 0) Out.write(Buffer, 0, Count);
		}

		return Spare;
	}

	private static void Trim(File Folder) {
		// --> Note: only the last few converted songs are kept, so the cache doesn't fill the phone
		File[] Made = Folder.listFiles((Dir, Name) -> Name.endsWith(".flac") && !Name.contains(".part."));
		if (Made == null || Made.length <= KeepFiles) return;

		Arrays.sort(Made, (A, B) -> Long.compare(B.lastModified(), A.lastModified()));
		for (int Index = KeepFiles; Index < Made.length; Index++) Made[Index].delete();
	}

	// --> Length of an AIFF song <--
	public static long AiffLength(InputStream In) throws IOException {
		// --> Note: reads the COMM chunk (sample frames and the sample rate, stored as an 80-bit number) to work out how long the song is
		byte[] Head = ReadExactly(In, 12);
		if (Head == null || !new String(Head, 0, 4, "ISO-8859-1").equals("FORM")) return 0;

		for (int Chunks = 0; Chunks < 64; Chunks++) {
			byte[] ChunkHead = ReadExactly(In, 8);
			if (ChunkHead == null) return 0;

			String Id = new String(ChunkHead, 0, 4, "ISO-8859-1");
			long Size = ((ChunkHead[4] & 0xFFL) << 24) | ((ChunkHead[5] & 0xFFL) << 16) | ((ChunkHead[6] & 0xFFL) << 8) | (ChunkHead[7] & 0xFFL);
			if (Id.equals("COMM")) {
				byte[] Body = ReadExactly(In, 18);
				if (Body == null) return 0;

				long Frames = ((Body[2] & 0xFFL) << 24) | ((Body[3] & 0xFFL) << 16) | ((Body[4] & 0xFFL) << 8) | (Body[5] & 0xFFL);
				int Exponent = ((Body[8] & 0x7F) << 8) | (Body[9] & 0xFF);
				long Mantissa = 0;
				for (int Index = 10; Index < 18; Index++) Mantissa = (Mantissa << 8) | (Body[Index] & 0xFFL);
				double Rate = (Mantissa >>> 1) * Math.pow(2, Exponent - 16383 - 62);
				return Rate > 0 ? Math.round(Frames * 1000.0 / Rate) : 0;
			}

			long Skip = Size + (Size & 1);
			while (Skip > 0) {
				long Moved = In.skip(Skip);
				if (Moved <= 0) return 0;
				Skip -= Moved;
			}
		}

		return 0;
	}

	private static byte[] ReadExactly(InputStream In, int Count) throws IOException {
		byte[] Data = new byte[Count];
		int Done = 0;
		while (Done < Count) {
			int Read = In.read(Data, Done, Count - Done);
			if (Read < 0) return null;
			Done += Read;
		}

		return Data;
	}
}
