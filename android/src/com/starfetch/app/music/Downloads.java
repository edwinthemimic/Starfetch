package com.starfetch.app.music;

// --> Imports <--
import android.content.Context;
import android.media.MediaScannerConnection;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import com.starfetch.app.Engine;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class Downloads {
	// --> Types <--
	public interface Listener {
		void Changed();

		void Finished(Job Done, List<String> Paths);
	}

	public static final class Job {
		public String Id;
		public String Url;
		public String Title;
		public String Status = "Queued";
		public String Step;
		public double Percent = -1;
		public String Error;
		public boolean MakePlaylist;
		public boolean Handled;
		public final List<String> Files = new ArrayList<>();
		final java.util.Set<String> Scanned = new java.util.HashSet<>();

		public boolean Active() {
			// --> Note: the engine has several in-between steps ("Fetching info" and so on), so only the end states count as finished
			return !(Status.equals("Done") || Status.equals("Failed") || Status.equals("Cancelled") || Status.equals("Skipped"));
		}
	}

	// --> State <--
	public static final List<Job> Jobs = new CopyOnWriteArrayList<>();
	private static final List<Listener> Listeners = new CopyOnWriteArrayList<>();
	private static final Handler Main = new Handler(Looper.getMainLooper());
	public static volatile String EngineStatus = "";
	private static volatile boolean Polling;

	// --> Listeners <--
	public static void Listen(Listener Who) {
		Listeners.add(Who);
	}

	public static void Unlisten(Listener Who) {
		Listeners.remove(Who);
	}

	private static void Changed() {
		Main.post(() -> {
			for (Listener Who : Listeners) Who.Changed();
		});
	}

	public static boolean Busy() {
		for (Job Item : Jobs) {
			if (Item.Active()) return true;
		}

		return false;
	}

	public static File Folder() {
		// --> Note: inside Download, since Android only lets apps save non-audio helper files (covers, partial downloads) there
		return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Starfetch/Music");
	}

	// --> Adding links <--
	public static void Start(Context Where, List<String> Links, boolean MakePlaylist) {
		Context App = Where.getApplicationContext();
		com.starfetch.app.DownloadService.Keep(Where);
		List<Job> Waiting = new ArrayList<>();
		for (String Link : Links) {
			Job Item = new Job();
			Item.Url = Link;
			Item.Title = Link;
			Item.Status = "Starting";
			Item.MakePlaylist = MakePlaylist;
			Jobs.add(0, Item);
			Waiting.add(Item);
		}

		Changed();
		new Thread(() -> {
			try {
				EnsureEngine(App);
				JSONArray Urls = new JSONArray();
				for (Job Item : Waiting) Urls.put(Item.Url);
				Folder().mkdirs();
				JSONObject Result = (JSONObject) Call("AddMusic", new JSONArray().put(Urls).put(Folder().getAbsolutePath()));
				if (!Result.optBoolean("Ok")) throw new IllegalStateException(Result.optString("Error", "Couldn't add the link."));

				JSONArray Ids = Result.optJSONArray("Ids");
				for (int Index = 0; Index < Waiting.size(); Index++) {
					Waiting.get(Index).Id = Ids != null && Index < Ids.length() ? Ids.getString(Index) : null;
					Waiting.get(Index).Status = "Queued";
				}
			} catch (Exception Error) {
				for (Job Item : Waiting) {
					Item.Status = "Failed";
					Item.Error = Error.getMessage();
				}
			}

			Changed();
			Poll(App);
		}, "music-add").start();
	}

	private static void EnsureEngine(Context App) throws Exception {
		// --> Note: the downloader is the same engine Starfetch uses, started here if Starfetch isn't open
		if (Engine.Alive() && Engine.WaitReady(1)) return;

		EngineStatus = "Starting the downloader…";
		Changed();
		Engine.Prepare(App, Text -> {
			EngineStatus = Text;
			Changed();
		});
		Engine.Start(App);
		boolean Ready = Engine.WaitReady(120);
		EngineStatus = "";
		Changed();
		if (!Ready) throw new IllegalStateException("The downloader didn't start.");
	}

	// --> Following progress <--
	private static synchronized void Poll(Context App) {
		if (Polling) return;

		Polling = true;
		new Thread(() -> {
			while (Busy()) {
				try {
					JSONArray Ids = new JSONArray();
					for (Job Item : Jobs) {
						if (Item.Id != null && Item.Active()) Ids.put(Item.Id);
					}

					JSONArray States = (JSONArray) Call("MusicStatus", new JSONArray().put(Ids));
					for (int Index = 0; Index < States.length(); Index++) Apply(App, States.getJSONObject(Index));
					Changed();
					Thread.sleep(1000);
				} catch (Exception Error) {
					if (!Engine.Alive()) {
						for (Job Item : Jobs) {
							if (Item.Active()) {
								Item.Status = "Failed";
								Item.Error = "The downloader stopped. Try again.";
							}
						}
					}

					try {
						Thread.sleep(1500);
					} catch (InterruptedException Stop) {
						break;
					}
				}
			}

			Polling = false;
			Changed();
		}, "music-poll").start();
	}

	private static void Apply(Context App, JSONObject State) {
		String Id = State.optString("Id");
		for (Job Item : Jobs) {
			if (!Id.equals(Item.Id)) continue;

			String Title = State.optString("Title", "");
			if (!Title.isEmpty() && !Title.equals("null")) Item.Title = Title;
			Item.Status = State.optString("Status", Item.Status);
			Item.Step = State.isNull("Step") ? null : State.optString("Step");
			Item.Percent = State.isNull("Percent") ? -1 : State.optDouble("Percent", -1);
			Item.Error = State.isNull("Error") ? null : State.optString("Error");
			JSONArray Files = State.optJSONArray("Files");
			Item.Files.clear();
			for (int Index = 0; Files != null && Index < Files.length(); Index++) {
				String Path = Files.optString(Index);
				if (Path.toLowerCase().endsWith(".mp3") && !Item.Files.contains(Path)) Item.Files.add(Path);
			}

			// --> Note: each song is added to Android's music list the moment it's saved, so a long playlist fills in as it goes
			List<String> Fresh = new ArrayList<>();
			for (String Path : Item.Files) {
				if (Item.Scanned.add(Path)) Fresh.add(Path);
			}

			if (!Fresh.isEmpty() && Item.Active()) MediaScannerConnection.scanFile(App, Fresh.toArray(new String[0]), null, null);
			if (!Item.Active() && !Item.Handled) {
				Item.Handled = true;
				Scan(App, Item);
			}
		}
	}

	private static void Scan(Context App, Job Item) {
		// --> Note: new songs are added to Android's media list, then the library reloads and shows them
		List<String> Paths = new ArrayList<>(Item.Files);
		if (!Paths.isEmpty()) {
			// --> Note: done here (not on the screen) so it happens even when the app was closed during the download
			Playlists Lists = Playlists.Get(App);
			Lists.Unhide(Paths);
			if (Item.MakePlaylist) Lists.Create(Item.Title == null || Item.Title.startsWith("http") ? "Downloaded songs" : Item.Title, Paths);
		}

		if (Paths.isEmpty()) {
			Main.post(() -> {
				for (Listener Who : Listeners) Who.Finished(Item, Paths);
			});
			return;
		}

		int[] Left = { Paths.size() };
		MediaScannerConnection.scanFile(App, Paths.toArray(new String[0]), null, (Path, Link) -> {
			synchronized (Left) {
				Left[0]--;
				if (Left[0] > 0) return;
			}

			Main.post(() -> {
				for (Listener Who : Listeners) Who.Finished(Item, Paths);
			});
		});
	}

	public static void Clear() {
		for (Job Item : Jobs) {
			if (!Item.Active()) Jobs.remove(Item);
		}

		Changed();
	}

	// --> Talking to the engine <--
	private static Object Call(String Name, JSONArray Args) throws Exception {
		HttpURLConnection Link = (HttpURLConnection) new URL("http://127.0.0.1:" + Engine.Port + "/call/" + Name).openConnection();
		Link.setRequestMethod("POST");
		Link.setDoOutput(true);
		Link.setConnectTimeout(5000);
		Link.setReadTimeout(30000);
		Link.setRequestProperty("Content-Type", "application/json");
		Link.setRequestProperty("X-Token", Engine.Token);
		try (OutputStream Out = Link.getOutputStream()) {
			Out.write(Args.toString().getBytes(StandardCharsets.UTF_8));
		}

		int Code = Link.getResponseCode();
		InputStream In = Code >= 400 ? Link.getErrorStream() : Link.getInputStream();
		java.io.ByteArrayOutputStream Body = new java.io.ByteArrayOutputStream();
		byte[] Buffer = new byte[8192];
		int Count;
		while (In != null && (Count = In.read(Buffer)) > 0) Body.write(Buffer, 0, Count);
		JSONObject Answer = new JSONObject(Body.toString("UTF-8"));
		if (Code >= 400) throw new IllegalStateException(Answer.optString("Error", Name + " failed"));

		return Answer.get("Result");
	}
}
