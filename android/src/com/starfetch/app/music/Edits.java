package com.starfetch.app.music;

// --> Imports <--
import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Edits {
	// --> Note: your own fixes to song info (title, artist, album), kept by the app and never written into the files

	// --> Types <--
	public static final class Change {
		public String Title = "";
		public String Artist = "";
		public String Album = "";
		public String Cover = "";

		boolean Empty() {
			return Title.isEmpty() && Artist.isEmpty() && Album.isEmpty() && Cover.isEmpty();
		}
	}

	// --> State <--
	private static final Map<String, Change> All = new ConcurrentHashMap<>();
	private static File Store;

	// --> Loading and saving <--
	public static synchronized void Load(Context Where) {
		if (Store != null) return;

		Store = new File(Where.getApplicationContext().getFilesDir(), "edits.json");
		if (!Store.isFile()) return;

		try (FileInputStream In = new FileInputStream(Store)) {
			byte[] Data = new byte[(int) Store.length()];
			int Done = 0;
			while (Done < Data.length) {
				int Count = In.read(Data, Done, Data.length - Done);
				if (Count < 0) break;
				Done += Count;
			}

			JSONObject Saved = new JSONObject(new String(Data, 0, Done, StandardCharsets.UTF_8));
			Iterator<String> Paths = Saved.keys();
			while (Paths.hasNext()) {
				String Path = Paths.next();
				JSONObject Item = Saved.getJSONObject(Path);
				Change Fix = new Change();
				Fix.Title = Item.optString("Title", "");
				Fix.Artist = Item.optString("Artist", "");
				Fix.Album = Item.optString("Album", "");
				Fix.Cover = Item.optString("Cover", "");
				All.put(Path, Fix);
			}
		} catch (Exception Error) {
			// --> Note: a damaged file just means no edits
		}
	}

	private static synchronized void Save() {
		if (Store == null) return;

		try {
			JSONObject Saved = new JSONObject();
			for (Map.Entry<String, Change> Entry : All.entrySet()) {
				JSONObject Item = new JSONObject();
				Item.put("Title", Entry.getValue().Title);
				Item.put("Artist", Entry.getValue().Artist);
				Item.put("Album", Entry.getValue().Album);
				Item.put("Cover", Entry.getValue().Cover);
				Saved.put(Entry.getKey(), Item);
			}

			File Temp = new File(Store.getPath() + ".tmp");
			try (FileOutputStream Out = new FileOutputStream(Temp)) {
				Out.write(Saved.toString(1).getBytes(StandardCharsets.UTF_8));
			}

			Temp.renameTo(Store);
		} catch (Exception Error) {
			// --> Note: tried again on the next change
		}
	}

	// --> Reading and changing <--
	public static Change Get(String Path) {
		return All.get(Path);
	}

	public static boolean Has(String Path) {
		return All.containsKey(Path);
	}

	public static void Set(String Path, String Title, String Artist, String Album, String Cover) {
		// --> Note: null keeps what was there before; an empty value goes back to what the file says
		Change Old = All.get(Path);
		Change Fix = new Change();
		Fix.Title = Title == null ? (Old == null ? "" : Old.Title) : Title.trim();
		Fix.Artist = Artist == null ? (Old == null ? "" : Old.Artist) : Artist.trim();
		Fix.Album = Album == null ? (Old == null ? "" : Old.Album) : Album.trim();
		Fix.Cover = Cover == null ? (Old == null ? "" : Old.Cover) : Cover;
		if (Fix.Empty()) All.remove(Path);
		else All.put(Path, Fix);
	}

	public static Map<String, Change> All() {
		return new java.util.HashMap<>(All);
	}

	public static void ReplaceAll(Map<String, Change> Fixes) {
		// --> Note: used by sync, which works out the whole agreed set of edits at once
		All.clear();
		All.putAll(Fixes);
		Save();
	}

	public static void Commit() {
		Save();
	}

	public static String CoverOf(String Path) {
		Change Fix = All.get(Path);
		return Fix == null || Fix.Cover.isEmpty() || !new File(Fix.Cover).isFile() ? null : Fix.Cover;
	}

	public static void Reset(String Path) {
		All.remove(Path);
		Save();
	}

	public static long AlbumKey(String Album) {
		// --> Note: songs moved into an album by hand are grouped by its name, with a made-up id that can't clash with Android's
		return -1L - (Album.toLowerCase(Locale.ROOT).trim().hashCode() & 0x7FFFFFFFL);
	}
}
