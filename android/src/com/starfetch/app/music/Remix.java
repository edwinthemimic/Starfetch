package com.starfetch.app.music;

// --> Imports <--
import android.content.Context;
import android.content.SharedPreferences;
import android.app.ActivityManager;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import com.starfetch.app.Engine;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

public final class Remix {
	// --> Note: plays the instrumental of one song under the vocals of another. Both songs' BPM and beats are found, the vocals are
	// --> Note: sped up or slowed down (keeping their pitch) to the instrumental's tempo, then lined up on its beat and mixed with ffmpeg

	// --> Config <--
	private static final int KeepFiles = 5;
	private static final int KeepStems = 12;
	private static final String Models = "https://github.com/k2-fsa/sherpa-onnx/releases/download/source-separation-models/";

	// --> Note: two AI separators (run by sherpa-onnx). Fast is Deezer's Spleeter; Best is UVR's MDX-Net, cleaner but much slower and heavier
	public static final String Fast = "fast";
	public static final String Best = "best";

	// --> Types <--
	public interface Watcher {
		void Changed();
	}

	public static final class Made {
		public Song Beat;
		public Song Vocal;
		public Song Playable;
		public File Output;
		public double BeatBpm;
		public double VocalBpm;
		public double Ratio;
		public boolean Saved;
		public String Method = "";
	}

	static final class Model {
		String Id;
		String Label;
		String File;
		String Sha;
		long Size;
		String Spec;
	}

	// --> State <--
	private static final Handler Main = new Handler(Looper.getMainLooper());
	private static final List<Watcher> Watchers = new CopyOnWriteArrayList<>();
	public static volatile boolean Busy;
	public static volatile String Step = "";
	public static volatile float Progress = -1;
	public static volatile String Problem = "";
	public static Made Last;
	private static volatile Process Running;
	private static volatile boolean Cancelled;

	// --> Watching <--
	public static void Watch(Watcher Who) {
		Watchers.add(Who);
	}

	public static void Unwatch(Watcher Who) {
		Watchers.remove(Who);
	}

	private static void Changed() {
		Main.post(() -> {
			for (Watcher Who : Watchers) Who.Changed();
		});
	}

	// --> Remembered tempos <--
	private static String Key(Song Item) {
		File Source = new File(Item.Path);
		return Item.Path + "|" + Source.length() + "|" + Source.lastModified();
	}

	public static double KnownBpm(Context Where, Song Item) {
		if (Item == null) return 0;

		return Where.getSharedPreferences("remix", Context.MODE_PRIVATE).getFloat(Key(Item), 0f);
	}

	private static void RememberBpm(Context Where, Song Item, double Bpm) {
		SharedPreferences Saved = Where.getSharedPreferences("remix", Context.MODE_PRIVATE);
		Saved.edit().putFloat(Key(Item), (float) Bpm).apply();
	}

	// --> Separator choice <--
	public static boolean CanSeparate(Context Where) {
		// --> Note: the AI separator is built for 64-bit ARM phones, which is nearly every phone from the last several years
		boolean Arm = false;
		for (String Abi : Build.SUPPORTED_ABIS) Arm |= "arm64-v8a".equals(Abi);
		return Arm && new File(Where.getApplicationInfo().nativeLibraryDir, "libsherpa-onnx-c-api.so").isFile();
	}

	public static long PhoneMemoryMb(Context Where) {
		ActivityManager Manager = (ActivityManager) Where.getSystemService(Context.ACTIVITY_SERVICE);
		ActivityManager.MemoryInfo Info = new ActivityManager.MemoryInfo();
		Manager.getMemoryInfo(Info);
		return Info.totalMem / (1024 * 1024);
	}

	public static String Quality(Context Where) {
		return Where.getSharedPreferences("remix", Context.MODE_PRIVATE).getString("Quality", Fast);
	}

	public static void SetQuality(Context Where, String Value) {
		Where.getSharedPreferences("remix", Context.MODE_PRIVATE).edit().putString("Quality", Value).apply();
	}

	static Model ModelFor(String Quality) {
		Model Item = new Model();
		if (Best.equals(Quality)) {
			Item.Id = "mdx9482";
			Item.Label = "MDX-Net";
			Item.File = "UVR_MDXNET_9482.onnx";
			Item.Sha = "9d78f8566fa8198065214ab628be1de966a500c57786695aa4b13e2b27a7727d";
			Item.Size = 29704738;
		} else {
			Item.Id = "spleeter";
			Item.Label = "Spleeter";
			Item.File = "sherpa-onnx-spleeter-2stems-fp16.tar.bz2";
			Item.Sha = "d54561979bd2e08a51e7dbd99ac36bb47564e089eefd403636dbca93e811bba2";
			Item.Size = 35271738;
		}

		return Item;
	}

	private static File ModelFolder(Context App) {
		return new File(App.getFilesDir(), "models");
	}

	private static String EnsureModel(Context App, Model Item) throws Exception {
		// --> Note: the model is downloaded from sherpa-onnx's GitHub once, checked against its known fingerprint, and kept
		File Folder = ModelFolder(App);
		Folder.mkdirs();
		File Spleeter = new File(Folder, "sherpa-onnx-spleeter-2stems-fp16");
		File Ready = Item.Id.equals("spleeter") ? new File(Spleeter, "vocals.fp16.onnx") : new File(Folder, Item.File);
		File Other = new File(Spleeter, "accompaniment.fp16.onnx");
		boolean Have = Ready.isFile() && (!Item.Id.equals("spleeter") || Other.isFile());
		if (!Have) {
			File Part = new File(Folder, Item.File + ".part");
			Step = "Downloading the " + Item.Label + " vocal separator (" + Item.Size / 1048576 + " MB, only once)";
			Progress = 0;
			Changed();
			Download(Models + Item.File, Part, Item.Size);
			if (!Item.Sha.equals(Sha256(Part))) {
				Part.delete();
				throw new IOException("The separator download was damaged. Try again.");
			}

			if (Item.Id.equals("spleeter")) {
				Step = "Unpacking the vocal separator";
				Progress = -1;
				Changed();
				RunScript(App, Arrays.asList(Engine.ScriptFile(App, "separate.py").getAbsolutePath(), "unpack", Part.getAbsolutePath(), Folder.getAbsolutePath()), null);
				Part.delete();
			} else if (!Part.renameTo(Ready)) {
				throw new IOException("Couldn't save the separator");
			}
		}

		if (!Ready.isFile()) throw new IOException("The vocal separator is missing");

		return Item.Id.equals("spleeter") ? Ready.getAbsolutePath() + "|" + Other.getAbsolutePath() : Ready.getAbsolutePath();
	}

	private static void Download(String Address, File Target, long Expected) throws Exception {
		HttpURLConnection Link = (HttpURLConnection) new URL(Address).openConnection();
		Link.setConnectTimeout(20000);
		Link.setReadTimeout(30000);
		Link.setInstanceFollowRedirects(true);
		if (Link.getResponseCode() / 100 != 2) throw new IOException("GitHub answered " + Link.getResponseCode());

		long Total = Link.getContentLengthLong() > 0 ? Link.getContentLengthLong() : Expected;
		try (InputStream In = Link.getInputStream(); OutputStream Out = new FileOutputStream(Target)) {
			byte[] Buffer = new byte[1 << 16];
			long Done = 0;
			long Shown = 0;
			int Count;
			while ((Count = In.read(Buffer)) > 0) {
				if (Cancelled) throw new IOException("Cancelled");

				Out.write(Buffer, 0, Count);
				Done += Count;
				if (Done - Shown > 512 * 1024) {
					Shown = Done;
					Progress = Math.min(1f, Done / (float) Total);
					Changed();
				}
			}
		} finally {
			Link.disconnect();
		}
	}

	private static String Sha256(File Source) throws Exception {
		MessageDigest Digest = MessageDigest.getInstance("SHA-256");
		try (InputStream In = new FileInputStream(Source)) {
			byte[] Buffer = new byte[1 << 16];
			int Count;
			while ((Count = In.read(Buffer)) > 0) Digest.update(Buffer, 0, Count);
		}

		StringBuilder Text = new StringBuilder();
		for (byte Part : Digest.digest()) Text.append(String.format(Locale.ROOT, "%02x", Part));
		return Text.toString();
	}

	// --> Separating a song into vocals and instrumental <--
	interface Line {
		void Got(String Text);
	}

	static final class Killed extends IOException {
		Killed(String Message) {
			super(Message);
		}
	}

	private static void RunScript(Context App, List<String> Args, Line Each) throws Exception {
		ProcessBuilder Builder = Engine.Script(App, Args);
		Builder.redirectErrorStream(true);
		Process Started = Builder.start();
		Running = Started;
		String Problem = "";
		String Said = "";
		try (BufferedReader Lines = new BufferedReader(new InputStreamReader(Started.getInputStream()))) {
			String Text;
			while ((Text = Lines.readLine()) != null) {
				if (Text.startsWith("error ")) Problem = Text.substring(6);
				else if (Each != null) Each.Got(Text);
				if (!Text.trim().isEmpty() && !Text.startsWith("progress ")) Said = Text.trim();
			}
		}

		int Code = Started.waitFor();
		Running = null;
		if (Cancelled) throw new IOException("Cancelled");
		// --> Note: Android stops a process that uses too much memory; that shows up as a kill signal (exit code 128 and up) rather than an error
		if (Code >= 128) throw new Killed("The phone ran out of memory for the separator");
		if (Code != 0) throw new IOException(Problem.isEmpty() ? "The separator stopped: " + Said : Problem);
	}

	private static String StemKey(Song Item, Model Kind) {
		File Source = new File(Item.Path);
		return Integer.toHexString((Item.Path + "|" + Source.length() + "|" + Source.lastModified()).hashCode()) + "-" + Kind.Id;
	}

	private static File StemFolder(Context App) {
		return new File(App.getFilesDir(), "stems");
	}

	private static File[] Stems(Context App, Song Item, File Input, Model Kind, String Spec) throws Exception {
		// --> Note: returns the vocals and the instrumental as FLAC files; separated songs are kept, so remixing them again skips this step
		File Folder = StemFolder(App);
		Folder.mkdirs();
		String Key = StemKey(Item, Kind);
		File Vocals = new File(Folder, Key + ".vocals.flac");
		File Inst = new File(Folder, Key + ".inst.flac");
		if (Vocals.isFile() && Inst.isFile()) {
			Vocals.setLastModified(System.currentTimeMillis());
			Inst.setLastModified(System.currentTimeMillis());
			return new File[] { Vocals, Inst };
		}

		File Work = new File(App.getCacheDir(), "separate");
		DeleteAll(Work);
		Work.mkdirs();
		try {
			Step = "Separating the vocals of " + Item.Title;
			Progress = -1;
			Changed();
			File Left = new File(Work, "left.f32");
			File Right = new File(Work, "right.f32");
			Ffmpeg(App, Arrays.asList("-nostdin", "-v", "error", "-y", "-i", Input.getAbsolutePath(), "-filter_complex",
					"[0:a:0]aresample=44100,aformat=sample_fmts=flt:channel_layouts=stereo,channelsplit=channel_layout=stereo[l][r]",
					"-map", "[l]", "-f", "f32le", Left.getAbsolutePath(), "-map", "[r]", "-f", "f32le", Right.getAbsolutePath()));
			String Prefix = new File(Work, "out").getAbsolutePath();
			int Threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors()));
			Progress = 0;
			Changed();
			RunScript(App, Arrays.asList(Engine.ScriptFile(App, "separate.py").getAbsolutePath(), App.getApplicationInfo().nativeLibraryDir, Spec,
					Left.getAbsolutePath(), Right.getAbsolutePath(), Prefix, String.valueOf(Threads)), Text -> {
				if (!Text.startsWith("progress ")) return;

				try {
					Progress = Float.parseFloat(Text.substring(9).trim());
					Changed();
				} catch (NumberFormatException Skip) {
					// --> Note: not a number, ignored
				}
			});
			Left.delete();
			Right.delete();
			Step = "Saving the separated tracks of " + Item.Title;
			Progress = -1;
			Changed();
			for (String Name : new String[] { "vocals", "inst" }) {
				File Target = new File(Folder, Key + "." + Name + ".flac");
				File Part = new File(Folder, Key + "." + Name + ".part.flac");
				Ffmpeg(App, Arrays.asList("-nostdin", "-v", "error", "-y", "-f", "f32le", "-ar", "44100", "-ac", "1", "-i", Prefix + "." + Name + ".L.f32",
						"-f", "f32le", "-ar", "44100", "-ac", "1", "-i", Prefix + "." + Name + ".R.f32", "-filter_complex", "[0][1]amerge=inputs=2",
						"-c:a", "flac", Part.getAbsolutePath()));
				if (!Part.renameTo(Target)) throw new IOException("Couldn't save the separated tracks");
			}

			TrimStems(Folder);
			return new File[] { Vocals, Inst };
		} finally {
			DeleteAll(Work);
		}
	}

	private static void Ffmpeg(Context App, List<String> Args) throws Exception {
		ProcessBuilder Builder = Transcode.Ffmpeg(App, Args);
		Builder.redirectErrorStream(true);
		Process Started = Builder.start();
		Running = Started;
		StringBuilder Said = new StringBuilder();
		try (BufferedReader Lines = new BufferedReader(new InputStreamReader(Started.getInputStream()))) {
			String Text;
			while ((Text = Lines.readLine()) != null) {
				if (Said.length() < 2000) Said.append(Text).append(' ');
			}
		}

		int Code = Started.waitFor();
		Running = null;
		if (Cancelled) throw new IOException("Cancelled");
		if (Code != 0) throw new IOException("ffmpeg failed: " + Said.toString().trim());
	}

	private static void TrimStems(File Folder) {
		// --> Note: separated tracks of the last few songs are kept; older ones are removed so they don't fill the phone
		File[] Made = Folder.listFiles((Dir, Name) -> Name.endsWith(".flac") && !Name.contains(".part."));
		if (Made == null || Made.length <= KeepStems) return;

		Arrays.sort(Made, (A, B) -> Long.compare(B.lastModified(), A.lastModified()));
		for (int Index = KeepStems; Index < Made.length; Index++) Made[Index].delete();
	}

	private static void DeleteAll(File Target) {
		File[] Children = Target.listFiles();
		if (Children != null) {
			for (File Child : Children) DeleteAll(Child);
		}

		Target.delete();
	}

	// --> Making a remix <--
	public static void Cancel() {
		if (!Busy) return;

		Cancelled = true;
		Process Now = Running;
		if (Now != null) Now.destroy();
	}

	public static void Start(Context Where, Song Beat, Song Vocal) {
		if (Busy || Beat == null || Vocal == null) return;

		Context App = Where.getApplicationContext();
		Busy = true;
		Cancelled = false;
		Problem = "";
		Step = "Getting ready";
		Progress = -1;
		Changed();
		String Chosen = Quality(App);
		new Thread(() -> {
			File Folder = new File(App.getCacheDir(), "remix");
			File BeatCopy = new File(Folder, "beat.source");
			File VocalCopy = new File(Folder, "vocal.source");
			try {
				Folder.mkdirs();
				Engine.Prepare(App, Text -> {
				});
				File BeatFile = Transcode.Readable(App, Beat, BeatCopy);
				File VocalFile = Transcode.Readable(App, Vocal, VocalCopy);

				// --> Note: the AI separator gives clean vocals and instrumentals; Best falls back to Fast if the phone runs out of memory,
				// --> Note: and the old centre trick is only used when the separator can't run on this phone at all
				File InstStem = null;
				File VocalStem = null;
				String Method = "";
				if (CanSeparate(App)) {
					String Quality = Chosen;
					while (InstStem == null) {
						Model Kind = ModelFor(Quality);
						try {
							String Spec = EnsureModel(App, Kind);
							InstStem = Stems(App, Beat, BeatFile, Kind, Spec)[1];
							VocalStem = Stems(App, Vocal, VocalFile, Kind, Spec)[0];
							Method = "Separated with " + Kind.Label + (Quality.equals(Chosen) ? "" : " (Best ran out of memory on this phone)") + ".";
						} catch (Killed Error) {
							if (!Quality.equals(Best)) throw new IOException("The phone ran out of memory while separating. Close other apps and try again.");

							InstStem = null;
							Quality = Fast;
						}
					}
				}

				Step = "Finding the beat of " + Beat.Title;
				Progress = -1;
				Changed();
				Tempo.Beats BeatInfo = Listen(App, BeatFile);
				if (BeatInfo.Bpm <= 0) throw new IOException("\"" + Beat.Title + "\" is too short to find its beat");

				RememberBpm(App, Beat, BeatInfo.Bpm);
				Step = "Finding the beat of " + Vocal.Title;
				Changed();
				Tempo.Beats VocalInfo = Listen(App, VocalFile);
				if (VocalInfo.Bpm <= 0) throw new IOException("\"" + Vocal.Title + "\" is too short to find its beat");

				RememberBpm(App, Vocal, VocalInfo.Bpm);
				double Ratio = Tempo.Stretch(BeatInfo.Bpm, VocalInfo.Bpm);
				double Hold = Tempo.Delay(BeatInfo, VocalInfo, Ratio);
				long Length = Beat.Duration > 0 ? Beat.Duration : BeatInfo.LengthMs;
				Step = "Mixing";
				Progress = 0;
				Changed();
				String Title = Vocal.Title + " (" + Beat.Title + " Remix)";
				String Artist = Vocal.Artist.equals(Beat.Artist) ? Vocal.Artist : Vocal.Artist + " × " + Beat.Artist;
				File Output = new File(Folder, "remix-" + System.currentTimeMillis() + ".m4a");
				if (InstStem != null) {
					Mix(App, InstStem, VocalStem, Tempo.StemGraph(Ratio, Hold, Length), Title, Artist, Output, Length);
				} else {
					Method = "This phone can't run the AI separator, so the vocals were taken from the middle of the mix.";
					Mix(App, BeatFile, VocalFile, Tempo.Graph(Ratio, Hold, Length), Title, Artist, Output, Length);
				}

				Made Result = new Made();
				Result.Beat = Beat;
				Result.Vocal = Vocal;
				Result.Output = Output;
				Result.BeatBpm = BeatInfo.Bpm;
				Result.VocalBpm = VocalInfo.Bpm;
				Result.Ratio = Ratio;
				Result.Method = Method;
				Result.Playable = new Song(-System.currentTimeMillis(), Uri.fromFile(Output), Output.getAbsolutePath(), Title, Artist, "Starfetch Remixes", 0, Length, 0, System.currentTimeMillis() / 1000);
				Last = Result;
				Trim(Folder);
			} catch (Exception Error) {
				Problem = Cancelled ? "" : Error.getMessage() == null ? "Something went wrong" : Error.getMessage();
			} finally {
				BeatCopy.delete();
				VocalCopy.delete();
				Running = null;
				Busy = false;
				Step = "";
				Progress = -1;
				Changed();
			}
		}, "remix").start();
	}

	private static Tempo.Beats Listen(Context App, File Input) throws Exception {
		// --> Note: the first six minutes are decoded to quiet mono at 11 kHz, which is plenty to hear the beat
		ProcessBuilder Builder = Transcode.Ffmpeg(App, Arrays.asList("-nostdin", "-v", "error", "-i", Input.getAbsolutePath(), "-map", "0:a:0",
				"-ac", "1", "-ar", String.valueOf(Tempo.Rate), "-t", "360", "-f", "s16le", "-"));
		Builder.redirectError(ProcessBuilder.Redirect.to(new File("/dev/null")));
		Process Reading = Builder.start();
		float[] Samples = new float[Tempo.Longest];
		int Count = 0;
		try (InputStream In = Reading.getInputStream()) {
			byte[] Buffer = new byte[1 << 16];
			int Carry = -1;
			int Read;
			while ((Read = In.read(Buffer)) > 0) {
				int Index = 0;
				if (Carry >= 0 && Count < Samples.length) {
					Samples[Count++] = (short) ((Buffer[0] << 8) | Carry) / 32768f;
					Index = 1;
					Carry = -1;
				}

				for (; Index + 1 < Read && Count < Samples.length; Index += 2) Samples[Count++] = (short) ((Buffer[Index + 1] << 8) | (Buffer[Index] & 0xFF)) / 32768f;
				if (Index < Read && Count < Samples.length) Carry = Buffer[Index] & 0xFF;
			}
		}

		Reading.waitFor();
		if (Count < Tempo.Rate * 8) throw new IOException("Couldn't read the song");

		return Tempo.Analyze(Samples, Count);
	}

	private static void Mix(Context App, File Beat, File Vocal, String Graph, String Title, String Artist, File Output, long Length) throws Exception {
		File Part = new File(Output.getParentFile(), Output.getName() + ".part.m4a");
		List<String> Args = new ArrayList<>(Arrays.asList("-nostdin", "-v", "error", "-y", "-progress", "pipe:1", "-nostats",
				"-i", Beat.getAbsolutePath(), "-i", Vocal.getAbsolutePath(), "-filter_complex", Graph, "-map", "[out]",
				"-map_metadata", "-1", "-metadata", "title=" + Title, "-metadata", "artist=" + Artist, "-metadata", "album=Starfetch Remixes",
				"-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart", Part.getAbsolutePath()));
		ProcessBuilder Builder = Transcode.Ffmpeg(App, Args);
		File Log = new File(Output.getParentFile(), "ffmpeg.log");
		Builder.redirectError(ProcessBuilder.Redirect.to(Log));
		Process Mixer = Builder.start();
		Running = Mixer;
		try (BufferedReader Lines = new BufferedReader(new InputStreamReader(Mixer.getInputStream()))) {
			String Line;
			while ((Line = Lines.readLine()) != null) {
				// --> Note: ffmpeg reports how far it has got, which drives the progress bar
				if (!Line.startsWith("out_time_us=") || Length <= 0) continue;

				try {
					long Done = Long.parseLong(Line.substring(12).trim()) / 1000;
					Progress = Math.max(0f, Math.min(1f, Done / (float) Length));
					Changed();
				} catch (NumberFormatException Skip) {
					// --> Note: "N/A" before the first audio comes out
				}
			}
		}

		int Code = Mixer.waitFor();
		Running = null;
		if (Cancelled) {
			Part.delete();
			throw new IOException("Cancelled");
		}

		if (Code != 0 || Part.length() == 0) {
			Part.delete();
			throw new IOException("ffmpeg couldn't mix the songs" + LastLine(Log));
		}

		Log.delete();
		if (!Part.renameTo(Output)) throw new IOException("Couldn't save the remix");
	}

	private static String LastLine(File Log) {
		try (BufferedReader Lines = new BufferedReader(new InputStreamReader(new FileInputStream(Log)))) {
			String Line;
			String Last = "";
			while ((Line = Lines.readLine()) != null) {
				if (!Line.trim().isEmpty()) Last = Line.trim();
			}

			return Last.isEmpty() ? "" : ": " + Last;
		} catch (IOException Error) {
			return "";
		}
	}

	private static void Trim(File Folder) {
		// --> Note: only the last few unsaved remixes are kept in the cache
		File[] Made = Folder.listFiles((Dir, Name) -> Name.startsWith("remix-") && Name.endsWith(".m4a") && !Name.contains(".part."));
		if (Made == null || Made.length <= KeepFiles) return;

		Arrays.sort(Made, (A, B) -> Long.compare(B.lastModified(), A.lastModified()));
		for (int Index = KeepFiles; Index < Made.length; Index++) Made[Index].delete();
	}

	// --> Saving <--
	public static File Folder() {
		return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Starfetch/Remixes");
	}

	public static void Save(Context Where, Made Item, Runnable Then) {
		// --> Note: copies the remix into Download/Starfetch/Remixes, where it joins your library like any other song
		Context App = Where.getApplicationContext();
		new Thread(() -> {
			try {
				File Folder = Folder();
				Folder.mkdirs();
				String Name = (Item.Playable.Title + " - " + Item.Playable.Artist).replaceAll("[\\\\/:*?\"<>|]", "_").trim();
				if (Name.length() > 120) Name = Name.substring(0, 120).trim();
				File Target = new File(Folder, Name + ".m4a");
				for (int Number = 2; Target.exists(); Number++) Target = new File(Folder, Name + " (" + Number + ").m4a");
				try (InputStream In = new FileInputStream(Item.Output); OutputStream Out = new FileOutputStream(Target)) {
					byte[] Buffer = new byte[1 << 16];
					int Count;
					while ((Count = In.read(Buffer)) > 0) Out.write(Buffer, 0, Count);
				}

				Item.Saved = true;
				MediaScannerConnection.scanFile(App, new String[] { Target.getAbsolutePath() }, null, (Path, Link) -> Main.post(Then));
			} catch (Exception Error) {
				Problem = "Couldn't save the remix: " + Error.getMessage();
				Main.post(Then);
			}

			Changed();
		}, "remix-save").start();
	}

	// --> Picking songs at random <--
	public static Song[] RandomPair(List<Song> Songs, Song KeepBeat, Song KeepVocal) {
		// --> Note: picks songs at least a minute long, from different artists when it can; a song you've kept stays put
		List<Song> Usable = new ArrayList<>();
		for (Song Item : Songs) {
			if (Item.Duration <= 0 || Item.Duration >= 60000) Usable.add(Item);
		}

		if (Usable.size() < 2) Usable = new ArrayList<>(Songs);
		if (Usable.size() < 2) return null;

		java.util.Random Dice = new java.util.Random();
		Song Beat = KeepBeat;
		Song Vocal = KeepVocal;
		for (int Try = 0; Try < 40; Try++) {
			Song NewBeat = KeepBeat != null ? KeepBeat : Usable.get(Dice.nextInt(Usable.size()));
			Song NewVocal = KeepVocal != null ? KeepVocal : Usable.get(Dice.nextInt(Usable.size()));
			if (NewBeat.Path.equals(NewVocal.Path)) continue;

			Beat = NewBeat;
			Vocal = NewVocal;
			if (!NewBeat.Artist.toLowerCase(Locale.ROOT).equals(NewVocal.Artist.toLowerCase(Locale.ROOT))) break;
		}

		if (Beat == null || Vocal == null || Beat.Path.equals(Vocal.Path)) return null;

		return new Song[] { Beat, Vocal };
	}
}
