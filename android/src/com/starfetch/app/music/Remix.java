package com.starfetch.app.music;

// --> Imports <--
import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaScannerConnection;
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
	}

	// --> State <--
	private static final Handler Main = new Handler(Looper.getMainLooper());
	private static final List<Watcher> Watchers = new CopyOnWriteArrayList<>();
	public static volatile boolean Busy;
	public static volatile String Step = "";
	public static volatile float Progress = -1;
	public static volatile String Problem = "";
	public static Made Last;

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

	// --> Making a remix <--
	public static void Start(Context Where, Song Beat, Song Vocal) {
		if (Busy || Beat == null || Vocal == null) return;

		Context App = Where.getApplicationContext();
		Busy = true;
		Problem = "";
		Step = "Getting ready";
		Progress = -1;
		Changed();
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
				Step = "Finding the beat of " + Beat.Title;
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
				Step = "Separating vocals and mixing";
				Progress = 0;
				Changed();
				String Title = Vocal.Title + " (" + Beat.Title + " Remix)";
				String Artist = Vocal.Artist.equals(Beat.Artist) ? Vocal.Artist : Vocal.Artist + " × " + Beat.Artist;
				File Output = new File(Folder, "remix-" + System.currentTimeMillis() + ".m4a");
				Mix(App, BeatFile, VocalFile, Tempo.Graph(Ratio, Hold, Length), Title, Artist, Output, Length);
				Made Result = new Made();
				Result.Beat = Beat;
				Result.Vocal = Vocal;
				Result.Output = Output;
				Result.BeatBpm = BeatInfo.Bpm;
				Result.VocalBpm = VocalInfo.Bpm;
				Result.Ratio = Ratio;
				Result.Playable = new Song(-System.currentTimeMillis(), Uri.fromFile(Output), Output.getAbsolutePath(), Title, Artist, "Starfetch Remixes", 0, Length, 0, System.currentTimeMillis() / 1000);
				Last = Result;
				Trim(Folder);
			} catch (Exception Error) {
				Problem = Error.getMessage() == null ? "Something went wrong" : Error.getMessage();
			} finally {
				BeatCopy.delete();
				VocalCopy.delete();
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
		Process Running = Builder.start();
		float[] Samples = new float[Tempo.Longest];
		int Count = 0;
		try (InputStream In = Running.getInputStream()) {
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

		Running.waitFor();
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
		Process Running = Builder.start();
		try (BufferedReader Lines = new BufferedReader(new InputStreamReader(Running.getInputStream()))) {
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

		if (Running.waitFor() != 0 || Part.length() == 0) {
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
