package com.starfetch.app;

// --> Imports <--
import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Environment;
import android.system.Os;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class Engine {
	// --> Config <--
	private static final String ReadyLine = "STARFETCH READY";
	private static final String[] Packs = { "python", "ffmpeg", "site", "starfetch" };

	// --> State <--
	public static int Port;
	public static String Token;
	private static Process Python;
	private static CountDownLatch Ready;
	private static volatile boolean Started;

	// --> Types <--
	public interface Progress {
		void Step(String Text);
	}

	// --> Unpacking <--
	public static synchronized void Prepare(Context App, Progress Report) throws Exception {
		// --> Note: the bundled zips are unpacked once per app install or update, then reused
		File Files = App.getFilesDir();
		PackageInfo Info = App.getPackageManager().getPackageInfo(App.getPackageName(), 0);
		String Stamp = Info.versionCode + ":" + Info.lastUpdateTime;
		File Marker = new File(Files, "unpacked.txt");
		if (Stamp.equals(ReadText(Marker)) && new File(Files, "starfetch/mobile.py").isFile()) return;

		String[] Labels = { "Unpacking Python (first start only)…", "Unpacking ffmpeg…", "Unpacking downloaders…", "Unpacking Starfetch…" };
		for (int Index = 0; Index < Packs.length; Index++) {
			Report.Step(Labels[Index]);
			Unpack(App, Packs[Index] + ".zip", new File(Files, Packs[Index]));
		}

		WriteText(Marker, Stamp);
	}

	private static void Unpack(Context App, String Asset, File Target) throws IOException {
		DeleteTree(Target);
		Target.mkdirs();
		String Root = Target.getCanonicalPath() + File.separator;
		List<String[]> Links = new ArrayList<>();
		byte[] Buffer = new byte[1 << 16];
		try (ZipInputStream Zip = new ZipInputStream(App.getAssets().open(Asset))) {
			ZipEntry Entry;
			while ((Entry = Zip.getNextEntry()) != null) {
				File Destination = new File(Target, Entry.getName());
				if (!Destination.getCanonicalPath().startsWith(Root)) throw new IOException("Bad entry " + Entry.getName());

				if (Entry.getName().equals(".links")) {
					// --> Note: symlinks are listed as "path<TAB>target", since Java's unzip can't see them
					BufferedReader Reader = new BufferedReader(new InputStreamReader(Zip, StandardCharsets.UTF_8));
					String Line;
					while ((Line = Reader.readLine()) != null) {
						String[] Parts = Line.split("\t", 2);
						if (Parts.length == 2) Links.add(Parts);
					}

					continue;
				}

				if (Entry.isDirectory()) {
					Destination.mkdirs();
					continue;
				}

				Destination.getParentFile().mkdirs();
				try (OutputStream Out = new FileOutputStream(Destination)) {
					int Count;
					while ((Count = Zip.read(Buffer)) > 0) Out.write(Buffer, 0, Count);
				}
			}
		}

		for (String[] Link : Links) {
			File Place = new File(Target, Link[0]);
			Place.getParentFile().mkdirs();
			Place.delete();
			try {
				Os.symlink(Link[1], Place.getAbsolutePath());
			} catch (Exception Error) {
				// --> Note: a link that can't be made is skipped; the real library file is still there
			}
		}
	}

	// --> Running Python <--
	public static ProcessBuilder Script(Context App, List<String> Args) {
		// --> Note: runs one of Starfetch's own Python scripts (like the vocal separator) with the same setup as the engine
		File Files = App.getFilesDir();
		String Native = App.getApplicationInfo().nativeLibraryDir;
		List<String> Command = new ArrayList<>();
		Command.add(Native + "/libpython.so");
		Command.addAll(Args);
		ProcessBuilder Builder = new ProcessBuilder(Command);
		Map<String, String> Env = Builder.environment();
		String PythonDir = new File(Files, "python").getAbsolutePath();
		Env.put("LD_LIBRARY_PATH", Native + ":" + PythonDir + "/usr/lib:" + new File(Files, "ffmpeg").getAbsolutePath() + "/usr/lib");
		Env.put("PYTHONHOME", PythonDir + "/usr");
		Env.put("PYTHONUNBUFFERED", "1");
		Env.put("PYTHONIOENCODING", "utf-8");
		Env.put("LANG", "C.UTF-8");
		Env.put("TMPDIR", App.getCacheDir().getAbsolutePath());
		Builder.directory(Files);
		return Builder;
	}

	public static File ScriptFile(Context App, String Name) {
		return new File(App.getFilesDir(), "starfetch/" + Name);
	}

	// --> Running Python <--
	public static synchronized void Start(Context App) throws IOException {
		if (Started && Python != null && Python.isAlive()) return;

		File Files = App.getFilesDir();
		String Native = App.getApplicationInfo().nativeLibraryDir;
		File Home = new File(Files, "home");
		Home.mkdirs();
		Port = FreePort();
		Token = UUID.randomUUID().toString().replace("-", "");
		Ready = new CountDownLatch(1);

		ProcessBuilder Builder = new ProcessBuilder(Native + "/libpython.so", new File(Files, "starfetch/mobile.py").getAbsolutePath());
		Map<String, String> Env = Builder.environment();
		String PythonDir = new File(Files, "python").getAbsolutePath();
		String FfmpegDir = new File(Files, "ffmpeg").getAbsolutePath();
		Env.put("LD_LIBRARY_PATH", PythonDir + "/usr/lib:" + FfmpegDir + "/usr/lib");
		Env.put("SSL_CERT_FILE", PythonDir + "/usr/etc/tls/cert.pem");
		Env.put("PYTHONHOME", PythonDir + "/usr");
		Env.put("PYTHONPATH", new File(Files, "site").getAbsolutePath());
		Env.put("PYTHONUNBUFFERED", "1");
		Env.put("PYTHONIOENCODING", "utf-8");
		Env.put("LANG", "C.UTF-8");
		Env.put("HOME", Home.getAbsolutePath());
		Env.put("TMPDIR", App.getCacheDir().getAbsolutePath());
		Env.put("PATH", System.getenv("PATH") + ":" + Home.getAbsolutePath() + "/bin:" + Native);
		Env.put("STARFETCH_NATIVE", Native);
		Env.put("STARFETCH_DOWNLOADS", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).getAbsolutePath());
		Env.put("STARFETCH_PORT", String.valueOf(Port));
		Env.put("STARFETCH_TOKEN", Token);
		Builder.directory(Home);
		Builder.redirectErrorStream(true);
		Python = Builder.start();
		Started = true;

		File Log = new File(Files, "engine.log");
		Process Running = Python;
		CountDownLatch Signal = Ready;
		Thread Reader = new Thread(() -> Pump(Running, Log, Signal), "engine-log");
		Reader.setDaemon(true);
		Reader.start();
	}

	private static void Pump(Process Running, File Log, CountDownLatch Signal) {
		// --> Note: everything Python prints goes to engine.log, which the error screen shows if starting fails
		try (BufferedReader Reader = new BufferedReader(new InputStreamReader(Running.getInputStream(), StandardCharsets.UTF_8));
				OutputStream Out = new FileOutputStream(Log, false)) {
			String Line;
			while ((Line = Reader.readLine()) != null) {
				if (Line.startsWith(ReadyLine)) Signal.countDown();
				Out.write((Line + "\n").getBytes(StandardCharsets.UTF_8));
				Out.flush();
			}
		} catch (IOException Error) {
			// --> Note: the stream ends when Python stops
		}

		Signal.countDown();
	}

	public static boolean WaitReady(int Seconds) throws InterruptedException {
		CountDownLatch Signal = Ready;
		return Signal != null && Signal.await(Seconds, TimeUnit.SECONDS) && Python != null && Python.isAlive();
	}

	public static boolean Alive() {
		return Python != null && Python.isAlive();
	}

	public static synchronized void Stop() {
		if (Python != null) Python.destroy();
		Python = null;
		Started = false;
	}

	public static String LogTail(Context App) {
		String Text = ReadText(new File(App.getFilesDir(), "engine.log"));
		if (Text == null) return "(no log)";
		return Text.length() > 3000 ? Text.substring(Text.length() - 3000) : Text;
	}

	// --> Helpers <--
	private static int FreePort() throws IOException {
		try (ServerSocket Socket = new ServerSocket(0)) {
			return Socket.getLocalPort();
		}
	}

	private static void DeleteTree(File Target) {
		File[] Children = Target.listFiles();
		if (Children != null && !IsLink(Target)) {
			for (File Child : Children) DeleteTree(Child);
		}

		Target.delete();
	}

	private static boolean IsLink(File Target) {
		try {
			return !Target.getCanonicalPath().equals(Target.getAbsolutePath());
		} catch (IOException Error) {
			return false;
		}
	}

	private static String ReadText(File Source) {
		if (!Source.isFile()) return null;

		try (InputStream In = new java.io.FileInputStream(Source)) {
			byte[] Data = new byte[(int) Source.length()];
			int Done = 0;
			while (Done < Data.length) {
				int Count = In.read(Data, Done, Data.length - Done);
				if (Count < 0) break;
				Done += Count;
			}

			return new String(Data, 0, Done, StandardCharsets.UTF_8);
		} catch (IOException Error) {
			return null;
		}
	}

	private static void WriteText(File Target, String Text) throws IOException {
		try (OutputStream Out = new FileOutputStream(Target)) {
			Out.write(Text.getBytes(StandardCharsets.UTF_8));
		}
	}
}
