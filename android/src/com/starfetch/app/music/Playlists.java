package com.starfetch.app.music;

// --> Imports <--
import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class Playlists {
	// --> Types <--
	public static final class Playlist {
		public String Id;
		public String Name;
		public final List<String> Paths = new ArrayList<>();
	}

	// --> State <--
	private final File Store;
	private final File LikedStore;
	public final List<Playlist> All = new ArrayList<>();
	public final List<String> Liked = new ArrayList<>();
	public final List<String> Hidden = new ArrayList<>();
	private File HiddenStore;
	static Playlists Shared;

	private Playlists(Context App) {
		Store = new File(App.getFilesDir(), "playlists.json");
		LikedStore = new File(App.getFilesDir(), "liked.json");
		HiddenStore = new File(App.getFilesDir(), "hidden.json");
		Load();
		try {
			JSONArray Paths = new JSONArray(ReadText(HiddenStore, "[]"));
			for (int Index = 0; Index < Paths.length(); Index++) Hidden.add(Paths.getString(Index));
		} catch (Exception Error) {
			// --> Note: nothing hidden
		}

		try {
			JSONArray Paths = new JSONArray(ReadText(LikedStore, "[]"));
			for (int Index = 0; Index < Paths.length(); Index++) Liked.add(Paths.getString(Index));
		} catch (Exception Error) {
			// --> Note: start with no liked songs
		}
	}

	public static synchronized Playlists Get(Context Where) {
		if (Shared == null) Shared = new Playlists(Where.getApplicationContext());
		return Shared;
	}

	// --> Liked songs <--
	public boolean IsLiked(String Path) {
		return Liked.contains(Path);
	}

	// --> Songs removed from the library <--
	// --> Note: a removed song stays out, even when Android lists it again, until you bring it back or download it again
	public synchronized boolean IsHidden(String Path) {
		return Hidden.contains(Path);
	}

	public synchronized void Hide(List<String> Paths) {
		for (String Path : Paths) {
			if (!Hidden.contains(Path)) Hidden.add(Path);
		}

		WriteText(HiddenStore, new JSONArray(Hidden).toString());
	}

	public synchronized void Unhide(List<String> Paths) {
		Hidden.removeAll(Paths);
		WriteText(HiddenStore, new JSONArray(Hidden).toString());
	}

	public boolean ToggleLike(String Path) {
		// --> Note: newest likes go first, like most music apps
		boolean Now = !Liked.remove(Path);
		if (Now) Liked.add(0, Path);
		WriteText(LikedStore, new JSONArray(Liked).toString());
		return Now;
	}

	private static String ReadText(File Source, String Fallback) {
		if (!Source.isFile()) return Fallback;

		try (FileInputStream In = new FileInputStream(Source)) {
			byte[] Data = new byte[(int) Source.length()];
			int Done = 0;
			while (Done < Data.length) {
				int Count = In.read(Data, Done, Data.length - Done);
				if (Count < 0) break;
				Done += Count;
			}

			return new String(Data, 0, Done, StandardCharsets.UTF_8);
		} catch (Exception Error) {
			return Fallback;
		}
	}

	private static void WriteText(File Target, String Text) {
		File Temp = new File(Target.getPath() + ".tmp");
		try (FileOutputStream Out = new FileOutputStream(Temp)) {
			Out.write(Text.getBytes(StandardCharsets.UTF_8));
		} catch (Exception Error) {
			return;
		}

		Temp.renameTo(Target);
	}

	// --> Saving and loading <--
	private void Load() {
		// --> Note: songs are kept by file path, so a playlist survives Android re-indexing its media
		All.clear();
		if (!Store.isFile()) return;

		try (FileInputStream In = new FileInputStream(Store)) {
			byte[] Data = new byte[(int) Store.length()];
			int Done = 0;
			while (Done < Data.length) {
				int Count = In.read(Data, Done, Data.length - Done);
				if (Count < 0) break;
				Done += Count;
			}

			JSONArray List = new JSONArray(new String(Data, 0, Done, StandardCharsets.UTF_8));
			for (int Index = 0; Index < List.length(); Index++) {
				JSONObject Item = List.getJSONObject(Index);
				Playlist Entry = new Playlist();
				Entry.Id = Item.optString("Id", UUID.randomUUID().toString());
				Entry.Name = Item.optString("Name", "Playlist");
				JSONArray Paths = Item.optJSONArray("Paths");
				for (int Step = 0; Paths != null && Step < Paths.length(); Step++) Entry.Paths.add(Paths.getString(Step));
				All.add(Entry);
			}
		} catch (Exception Error) {
			// --> Note: a damaged file starts the list empty rather than crashing
		}
	}

	public void Save() {
		try {
			JSONArray List = new JSONArray();
			for (Playlist Entry : All) {
				JSONObject Item = new JSONObject();
				Item.put("Id", Entry.Id);
				Item.put("Name", Entry.Name);
				Item.put("Paths", new JSONArray(Entry.Paths));
				List.put(Item);
			}

			File Temp = new File(Store.getPath() + ".tmp");
			try (FileOutputStream Out = new FileOutputStream(Temp)) {
				Out.write(List.toString(1).getBytes(StandardCharsets.UTF_8));
			}

			Temp.renameTo(Store);
		} catch (Exception Error) {
			// --> Note: nothing else to do; the next change tries again
		}
	}

	// --> Changes <--
	public Playlist Create(String Name, List<String> Paths) {
		Playlist Entry = new Playlist();
		Entry.Id = UUID.randomUUID().toString();
		Entry.Name = Name.trim().isEmpty() ? "New playlist" : Name.trim();
		if (Paths != null) Entry.Paths.addAll(Paths);
		All.add(0, Entry);
		Save();
		return Entry;
	}

	public void Add(Playlist Entry, List<String> Paths) {
		for (String Path : Paths) {
			if (!Entry.Paths.contains(Path)) Entry.Paths.add(Path);
		}

		Save();
	}

	public void Remove(Playlist Entry, String Path) {
		Entry.Paths.remove(Path);
		Save();
	}

	public void Move(Playlist Entry, String Path, int Step) {
		int From = Entry.Paths.indexOf(Path);
		int To = From + Step;
		if (From < 0 || To < 0 || To >= Entry.Paths.size()) return;

		Entry.Paths.remove(From);
		Entry.Paths.add(To, Path);
		Save();
	}

	public void Rename(Playlist Entry, String Name) {
		if (Name.trim().isEmpty()) return;

		Entry.Name = Name.trim();
		Save();
	}

	public void Delete(Playlist Entry) {
		All.remove(Entry);
		Save();
	}

	public synchronized void ReplaceAll(List<Playlist> Lists, List<String> NewLiked, List<String> NewHidden) {
		// --> Note: used by sync, which works out the whole agreed set of playlists, liked and removed songs at once
		All.clear();
		All.addAll(Lists);
		Liked.clear();
		Liked.addAll(NewLiked);
		Hidden.clear();
		Hidden.addAll(NewHidden);
		Save();
		WriteText(LikedStore, new JSONArray(Liked).toString());
		WriteText(HiddenStore, new JSONArray(Hidden).toString());
	}

	public Playlist Find(String Id) {
		for (Playlist Entry : All) {
			if (Entry.Id.equals(Id)) return Entry;
		}

		return null;
	}
}
