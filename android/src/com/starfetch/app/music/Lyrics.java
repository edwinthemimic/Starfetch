package com.starfetch.app.music;

// --> Imports <--
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Lyrics {
	// --> Config <--
	private static final String Server = "https://lrclib.net/api/";
	private static final String Agent = "StarfetchMusic/1.8 (Android music player; https://lrclib.net)";
	private static final long RetryMissing = 3L * 24 * 3600 * 1000;

	// --> Types <--
	public interface Done {
		void Found(Song Item, LyricText.Lyrics Words);
	}

	// --> State <--
	private static final ExecutorService Worker = Executors.newSingleThreadExecutor();
	private static final Handler Main = new Handler(Looper.getMainLooper());
	private static final Map<Long, LyricText.Lyrics> Memory = new ConcurrentHashMap<>();

	public static void Forget(long Id) {
		Memory.remove(Id);
	}

	// --> Finding lyrics <--
	public static void Find(Context Where, Song Item, Done Then) {
		// --> Note: the song's own lyrics first (inside the MP3, or a .lrc next to it), then LRCLIB online; answers are kept on the phone
		LyricText.Lyrics Known = Memory.get(Item.Id);
		if (Known != null) {
			Then.Found(Item, Known);
			return;
		}

		Context App = Where.getApplicationContext();
		Worker.execute(() -> {
			LyricText.Lyrics Result = Look(App, Item);
			Memory.put(Item.Id, Result);
			Main.post(() -> Then.Found(Item, Result));
		});
	}

	private static LyricText.Lyrics Look(Context App, Song Item) {
		LyricText.Lyrics Result = FromFile(App, Item);
		if (!Result.Empty()) return Result;

		File Saved = new File(new File(App.getFilesDir(), "lyrics"), Integer.toHexString(LyricText.Key(Item.Title, Item.Artist, Item.Duration).hashCode()) + ".json");
		JSONObject Cached = ReadJson(Saved);
		if (Cached != null) {
			boolean Missing = Cached.optBoolean("Missing");
			if (!Missing || System.currentTimeMillis() - Cached.optLong("When") < RetryMissing) {
				Result = LyricText.Parse(Cached.optString("Synced", null), Cached.optString("Plain", null));
				Result.Source = "LRCLIB";
				return Result;
			}
		}

		try {
			JSONObject Found = Online(Item);
			JSONObject Store = new JSONObject();
			Store.put("When", System.currentTimeMillis());
			if (Found == null || Found.optBoolean("instrumental")) {
				Store.put("Missing", true);
			} else {
				// --> Note: LRCLIB sends null for a missing kind; org.json would turn that into the word "null"
				Store.put("Synced", Found.isNull("syncedLyrics") ? "" : Found.optString("syncedLyrics", ""));
				Store.put("Plain", Found.isNull("plainLyrics") ? "" : Found.optString("plainLyrics", ""));
				Result = LyricText.Parse(Found.isNull("syncedLyrics") ? null : Found.optString("syncedLyrics"), Found.isNull("plainLyrics") ? null : Found.optString("plainLyrics"));
				Result.Source = "LRCLIB";
			}

			WriteJson(Saved, Store);
		} catch (Exception Error) {
			// --> Note: offline or the site is down; nothing is saved, so it tries again next time
		}

		return Result;
	}

	private static LyricText.Lyrics FromFile(Context App, Song Item) {
		File Beside = new File(Item.Path.replaceAll("\\.[^./]+$", "") + ".lrc");
		try {
			if (Beside.isFile()) {
				String Text = new String(ReadAll(new FileInputStream(Beside)), StandardCharsets.UTF_8);
				LyricText.Lyrics Result = LyricText.Parse(Text, Text);
				Result.Source = "Lyrics file";
				if (!Result.Empty()) return Result;
			}
		} catch (Exception Error) {
			// --> Note: Android may not let the app read files it didn't make; fine, try the next place
		}

		try (InputStream In = App.getContentResolver().openInputStream(Item.Link)) {
			String Text = In == null ? null : LyricText.FromId3(In);
			LyricText.Lyrics Result = LyricText.Parse(null, Text);
			Result.Source = "Saved in the song";
			return Result;
		} catch (Exception Error) {
			return new LyricText.Lyrics();
		}
	}

	// --> LRCLIB <--
	private static JSONObject Online(Song Item) throws Exception {
		String Title = LyricText.CleanTitle(Item.Title);
		String Artist = LyricText.CleanArtist(Item.Artist);
		long Seconds = Math.round(Item.Duration / 1000.0);
		String Query = "track_name=" + Encode(Title) + "&artist_name=" + Encode(Artist) + "&duration=" + Seconds;
		if (!Item.Album.equals("Unknown album")) Query += "&album_name=" + Encode(Item.Album);
		JSONObject Exact = (JSONObject) Get("get?" + Query);
		if (Exact != null && (!Exact.isNull("syncedLyrics") || !Exact.isNull("plainLyrics"))) return Exact;

		// --> Note: no exact match, so search and take the closest length, preferring synced lyrics
		Object Answer = Get("search?track_name=" + Encode(Title) + (Artist.equals("Unknown artist") ? "" : "&artist_name=" + Encode(Artist)));
		if (!(Answer instanceof JSONArray)) return null;

		JSONArray Hits = (JSONArray) Answer;
		JSONObject Best = null;
		double BestScore = Double.MAX_VALUE;
		for (int Index = 0; Index < Hits.length(); Index++) {
			JSONObject Hit = Hits.getJSONObject(Index);
			double Gap = Math.abs(Hit.optDouble("duration", 0) - Seconds);
			if (Gap > 4) continue;

			double Score = Gap + (Hit.isNull("syncedLyrics") ? 3 : 0);
			if (Score < BestScore) {
				BestScore = Score;
				Best = Hit;
			}
		}

		return Best;
	}

	private static Object Get(String Path) throws Exception {
		HttpURLConnection Link = (HttpURLConnection) new URL(Server + Path).openConnection();
		Link.setConnectTimeout(8000);
		Link.setReadTimeout(12000);
		Link.setRequestProperty("User-Agent", Agent);
		Link.setRequestProperty("Accept", "application/json");
		int Code = Link.getResponseCode();
		if (Code == 404) return null;
		if (Code >= 400) throw new IllegalStateException("LRCLIB " + Code);

		String Body = new String(ReadAll(Link.getInputStream()), StandardCharsets.UTF_8).trim();
		return Body.startsWith("[") ? new JSONArray(Body) : new JSONObject(Body);
	}

	private static String Encode(String Text) throws Exception {
		return URLEncoder.encode(Text, "UTF-8");
	}

	// --> Files <--
	private static byte[] ReadAll(InputStream In) throws java.io.IOException {
		try (InputStream Source = In) {
			ByteArrayOutputStream Out = new ByteArrayOutputStream();
			byte[] Buffer = new byte[8192];
			int Count;
			while ((Count = Source.read(Buffer)) > 0) Out.write(Buffer, 0, Count);
			return Out.toByteArray();
		}
	}

	private static JSONObject ReadJson(File Source) {
		if (!Source.isFile()) return null;

		try {
			return new JSONObject(new String(ReadAll(new FileInputStream(Source)), StandardCharsets.UTF_8));
		} catch (Exception Error) {
			return null;
		}
	}

	private static void WriteJson(File Target, JSONObject Data) {
		Target.getParentFile().mkdirs();
		try (FileOutputStream Out = new FileOutputStream(Target)) {
			Out.write(Data.toString().getBytes(StandardCharsets.UTF_8));
		} catch (Exception Error) {
			// --> Note: only the cache is lost
		}
	}
}
