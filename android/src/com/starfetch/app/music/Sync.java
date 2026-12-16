package com.starfetch.app.music;

// --> Imports <--
import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaScannerConnection;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class Sync {
	// --> Note: keeps songs, liked songs, playlists, edited details and removed songs the same here and in Starfetch Music on your PC.
	// --> Note: Songs are matched by a fingerprint of the file, and each side keeps the last agreed state so it can tell what changed where

	// --> Config <--
	private static final long AutoEvery = 10 * 60 * 1000;

	// --> Types <--
	public interface Watcher {
		void Changed();
	}

	public interface Found {
		void Got(List<SyncClient.Pc> Pcs);
	}

	public interface Done {
		void Finished(String Problem);
	}

	static final class Item {
		Song Song;
		String Fp;
		long Size;
	}

	// --> State <--
	private static final Handler Main = new Handler(Looper.getMainLooper());
	private static final List<Watcher> Watchers = new CopyOnWriteArrayList<>();
	public static volatile boolean Busy;
	public static volatile String Step = "";
	public static volatile float Progress = -1;
	public static volatile String Problem = "";
	public static volatile int Revision;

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

	private static void Say(String Text, float Done) {
		Step = Text;
		Progress = Done;
		Changed();
	}

	// --> Saved pairing <--
	static SharedPreferences Store(Context Where) {
		return Where.getSharedPreferences("sync", Context.MODE_PRIVATE);
	}

	public static boolean Paired(Context Where) {
		return !Store(Where).getString("Token", "").isEmpty();
	}

	public static String PcName(Context Where) {
		return Store(Where).getString("PcName", "your PC");
	}

	public static boolean AllSongs(Context Where) {
		return Store(Where).getBoolean("AllSongs", true);
	}

	public static void SetAllSongs(Context Where, boolean On) {
		// --> Note: shared with the PC through the agreed lists, so it changes there too at the next sync
		Store(Where).edit().putBoolean("AllSongs", On).apply();
		Changed();
	}

	public static void SendToPc(Context Where, Song Item) {
		// --> Note: puts the song in this phone's outbox and syncs straight away; with "copy every song" off, only outbox songs go across
		SharedPreferences Saved = Store(Where);
		try {
			JSONArray Outbox = new JSONArray(Saved.getString("Outbox", "[]"));
			if (!SyncClient.Strings(Outbox).contains(Item.Path)) Outbox.put(Item.Path);
			Saved.edit().putString("Outbox", Outbox.toString()).apply();
		} catch (Exception Error) {
			Saved.edit().putString("Outbox", new JSONArray().put(Item.Path).toString()).apply();
		}

		Start(Where);
	}

	public static void Poll(Context Where) {
		// --> Note: while the music app is open, asks the PC every 30 seconds whether it sent songs; if it did, syncs to fetch them
		if (!Paired(Where) || Busy || !OnWifi(Where)) return;

		Context App = Where.getApplicationContext();
		SharedPreferences Saved = Store(App);
		String Host = Saved.getString("Host", "");
		int Port = Saved.getInt("Port", SyncClient.Port);
		String Token = Saved.getString("Token", "");
		new Thread(() -> {
			try {
				SyncClient.Answer Reply = SyncClient.Json(Host, Port, "/sync/hello", Token, null);
				if (Reply.Code == 200 && Reply.Json().optInt("Pending", 0) > 0) Main.post(() -> Start(App));
			} catch (Exception Quiet) {
				// --> Note: the PC isn't reachable right now; the next check tries again
			}
		}, "sync-poll").start();
	}

	public static long LastSync(Context Where) {
		return Store(Where).getLong("LastSync", 0);
	}

	static String DeviceId(Context Where) {
		SharedPreferences Saved = Store(Where);
		String Id = Saved.getString("DeviceId", "");
		if (Id.isEmpty()) {
			Id = UUID.randomUUID().toString().replace("-", "");
			Saved.edit().putString("DeviceId", Id).apply();
		}

		return Id;
	}

	// --> Pairing <--
	public static void Find(Found Then) {
		new Thread(() -> {
			List<SyncClient.Pc> Pcs = SyncClient.Find(1800);
			Main.post(() -> Then.Got(Pcs));
		}, "sync-find").start();
	}

	public static void Pair(Context Where, String Host, int Port, String Code, Done Then) {
		Context App = Where.getApplicationContext();
		new Thread(() -> {
			String Trouble = null;
			try {
				String Name = Build.MANUFACTURER == null ? Build.MODEL : (Build.MODEL.toLowerCase().startsWith(Build.MANUFACTURER.toLowerCase()) ? Build.MODEL : Build.MANUFACTURER + " " + Build.MODEL);
				SyncClient.Answer Reply = SyncClient.Json(Host, Port, "/sync/pair", null, new JSONObject().put("Code", Code.replace(" ", "")).put("Name", Name).put("DeviceId", DeviceId(App)));
				if (Reply.Code != 200) {
					Trouble = Reply.Problem();
				} else {
					JSONObject Info = Reply.Json();
					Store(App).edit().putString("Token", Info.getString("Token")).putString("PcName", Info.optString("Name", "PC")).putString("PcId", Info.optString("Id"))
							.putString("Host", Host).putInt("Port", Port).remove("Base").remove("BaseHash").remove("Known").putLong("LastSync", 0).apply();
				}
			} catch (Exception Error) {
				Trouble = "Couldn't reach the PC. Check that Starfetch Music is open on it and both are on the same Wi-Fi.";
			}

			String Result = Trouble;
			Main.post(() -> {
				Then.Finished(Result);
				if (Result == null) Start(App);
			});
		}, "sync-pair").start();
	}

	public static void Unpair(Context Where) {
		Context App = Where.getApplicationContext();
		SharedPreferences Saved = Store(App);
		String Host = Saved.getString("Host", "");
		int Port = Saved.getInt("Port", SyncClient.Port);
		String Token = Saved.getString("Token", "");
		Saved.edit().remove("Token").remove("Base").remove("BaseHash").remove("Known").remove("LastSync").apply();
		Problem = "";
		Changed();
		new Thread(() -> {
			try {
				SyncClient.Json(Host, Port, "/sync/unpair", Token, new JSONObject());
			} catch (Exception Error) {
				// --> Note: the PC forgets it next time it's asked anyway
			}
		}, "sync-unpair").start();
	}

	// --> Running <--
	public static void MaybeAuto(Context Where) {
		// --> Note: syncs by itself when the music app opens, at most every ten minutes, and only on Wi-Fi
		if (!Paired(Where) || Busy || System.currentTimeMillis() - LastSync(Where) < AutoEvery || !OnWifi(Where)) return;

		Start(Where);
	}

	static boolean OnWifi(Context Where) {
		ConnectivityManager Manager = (ConnectivityManager) Where.getSystemService(Context.CONNECTIVITY_SERVICE);
		if (Manager == null) return false;

		Network Now = Manager.getActiveNetwork();
		NetworkCapabilities Kind = Now == null ? null : Manager.getNetworkCapabilities(Now);
		return Kind != null && (Kind.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || Kind.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
	}

	public static void Start(Context Where) {
		if (Busy || !Paired(Where)) return;

		Context App = Where.getApplicationContext();
		Busy = true;
		Problem = "";
		Say("Looking for " + PcName(App), -1);
		new Thread(() -> {
			PowerManager Power = (PowerManager) App.getSystemService(Context.POWER_SERVICE);
			PowerManager.WakeLock Awake = Power == null ? null : Power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Starfetch:sync");
			if (Awake != null) Awake.acquire(60 * 60 * 1000L);
			try {
				Run(App);
			} catch (Exception Error) {
				Problem = Error.getMessage() == null ? "Sync stopped" : Error.getMessage();
			} finally {
				if (Awake != null && Awake.isHeld()) Awake.release();
				Busy = false;
				Step = "";
				Progress = -1;
				Changed();
			}
		}, "sync").start();
	}

	private static void Run(Context App) throws Exception {
		SharedPreferences Saved = Store(App);
		String Token = Saved.getString("Token", "");
		String Name = PcName(App);
		String Host = Locate(App, Token);
		int Port = Saved.getInt("Port", SyncClient.Port);

		// --> Note: every song on the phone, removed ones included, with its fingerprint
		Say("Reading your songs", -1);
		Map<String, Item> ByFp = Scan(App);
		Map<String, String> FpOf = new HashMap<>();
		for (Item Entry : ByFp.values()) FpOf.put(Entry.Song.Path, Entry.Fp);
		Set<String> Present = new HashSet<>(ByFp.keySet());

		JSONObject Base = Saved.getString("Base", "").isEmpty() ? null : new JSONObject(Saved.getString("Base", ""));
		JSONObject Book = SyncClient.Carry(Fresh(App, FpOf), Base, Present);
		// --> Note: songs that were here at the last sync but are gone now were deleted on this phone, so they're removed on the PC too
		JSONArray Hidden = Book.getJSONArray("Hidden");
		Set<String> AlreadyHidden = new HashSet<>(SyncClient.Strings(Hidden));
		for (String Fp : SyncClient.Strings(new JSONArray(Saved.getString("Known", "[]")))) {
			if (!Present.contains(Fp) && AlreadyHidden.add(Fp)) Hidden.put(Fp);
		}

		// --> Note: pictures you chose for songs go over first, so the PC can show them
		Say("Syncing with " + Name, -1);
		Set<String> Sent = Covers(Base);
		JSONObject Fixed = Book.getJSONObject("Edits");
		for (Iterator<String> Keys = Fixed.keys(); Keys.hasNext(); ) {
			String Sha = Fixed.getJSONObject(Keys.next()).optString("Cover", "");
			File Picture = CoverFile(App, Sha);
			if (Sha.isEmpty() || Sent.contains(Sha) || Picture == null) continue;

			try (InputStream In = new FileInputStream(Picture)) {
				SyncClient.Send(Host, Port, "PUT", "/sync/cover/" + Sha, Token, null, In, Picture.length(), null, null);
			}
		}

		SyncClient.Answer Reply = SyncClient.Json(Host, Port, "/sync/book", Token, new JSONObject().put("Book", Book).put("Base", Saved.getString("BaseHash", "")));
		Check(App, Reply);
		JSONObject Answer = Reply.Json();
		JSONObject Merged = Answer.getJSONObject("Book");
		Apply(App, Merged, ByFp, Host, Port, Token);
		Saved.edit().putString("Base", Merged.toString()).putString("BaseHash", Answer.optString("Hash")).apply();
		Revision++;
		Changed();

		// --> Songs both ways, skipping removed ones <--
		Set<String> Skip = new HashSet<>(SyncClient.Strings(Merged.optJSONArray("Hidden")));
		JSONArray Mine = new JSONArray();
		for (Item Entry : ByFp.values()) {
			if (Skip.contains(Entry.Fp)) continue;

			Mine.put(new JSONObject().put("Fp", Entry.Fp).put("Size", Entry.Size).put("Name", new File(Entry.Song.Path).getName()).put("Title", Entry.Song.Title).put("Artist", Entry.Song.Artist));
		}

		JSONArray Outbox = new JSONArray();
		for (String Path : SyncClient.Strings(new JSONArray(Saved.getString("Outbox", "[]")))) {
			String Fp = FpOf.get(Path);
			if (Fp != null) Outbox.put(Fp);
		}

		Reply = SyncClient.Json(Host, Port, "/sync/songs", Token, new JSONObject().put("Songs", Mine).put("Outbox", Outbox));
		Check(App, Reply);
		JSONObject Plan = Reply.Json();
		List<String> Send = SyncClient.Strings(Plan.optJSONArray("Send"));
		JSONArray Offer = Plan.optJSONArray("Offer");
		long Total = 0;
		for (String Fp : Send) Total += ByFp.get(Fp) == null ? 0 : ByFp.get(Fp).Size;
		for (int Index = 0; Offer != null && Index < Offer.length(); Index++) Total += Offer.getJSONObject(Index).optLong("Size");
		long[] Moved = { 0 };
		long Everything = Math.max(1, Total);
		int Number = 0;
		for (String Fp : Send) {
			Item Entry = ByFp.get(Fp);
			Number++;
			if (Entry == null) continue;

			Say("Sending songs to " + Name + " (" + Number + " of " + Send.size() + ")", Moved[0] / (float) Everything);
			long Before = Moved[0];
			try (InputStream In = App.getContentResolver().openInputStream(Entry.Song.Link)) {
				if (In == null) continue;

				String Path = "/sync/song/" + Fp + "?name=" + URLEncoder.encode(new File(Entry.Song.Path).getName(), "UTF-8");
				SyncClient.Answer Put = SyncClient.Send(Host, Port, "PUT", Path, Token, null, In, Entry.Size, null, Done -> {
					Moved[0] = Before + Done;
					Progress = Moved[0] / (float) Everything;
					Changed();
				});
				Check(App, Put);
			}

			Moved[0] = Before + Entry.Size;
		}

		// --> Note: everything in the outbox is now on the PC (it asked for the songs it lacked)
		Saved.edit().putString("Outbox", "[]").apply();
		List<String> Arrived = new ArrayList<>();
		File Folder = Downloads.Folder();
		Folder.mkdirs();
		for (int Index = 0; Offer != null && Index < Offer.length(); Index++) {
			JSONObject Offered = Offer.getJSONObject(Index);
			Say("Getting songs from " + Name + " (" + (Index + 1) + " of " + Offer.length() + ")", Moved[0] / (float) Everything);
			File Target = Unique(Folder, Offered.optString("Name", Offered.getString("Fp") + ".mp3"));
			File Part = new File(Target.getPath() + ".part");
			long Before = Moved[0];
			try (FileOutputStream Out = new FileOutputStream(Part)) {
				SyncClient.Answer Got = SyncClient.Send(Host, Port, "GET", "/sync/song/" + Offered.getString("Fp"), Token, null, null, 0, Out, Done -> {
					Moved[0] = Before + Done;
					Progress = Moved[0] / (float) Everything;
					Changed();
				});
				if (Got.Code == 404) {
					Part.delete();
					continue;
				}

				Check(App, Got);
			}

			String Fp;
			try (FileInputStream In = new FileInputStream(Part)) {
				Fp = SyncClient.Fingerprint(In.getChannel(), Part.length());
			}

			if (!Fp.equals(Offered.getString("Fp")) || !Part.renameTo(Target)) {
				Part.delete();
				throw new Exception("A song from the PC arrived damaged. Sync again to retry.");
			}

			Arrived.add(Target.getAbsolutePath());
			Moved[0] = Before + Offered.optLong("Size");
		}

		if (!Arrived.isEmpty()) {
			// --> Note: Android has to read new songs before they show up; then the shared lists are applied again so they include them
			Say("Adding new songs to your library", -1);
			CountDownLatch Scanned = new CountDownLatch(Arrived.size());
			MediaScannerConnection.scanFile(App, Arrived.toArray(new String[0]), null, (Path, Link) -> Scanned.countDown());
			Scanned.await(60, TimeUnit.SECONDS);
			ByFp = Scan(App);
			Apply(App, Merged, ByFp, Host, Port, Token);
		}

		Check(App, SyncClient.Json(Host, Port, "/sync/done", Token, new JSONObject()));
		Saved.edit().putString("Known", new JSONArray(new ArrayList<>(ByFp.keySet())).toString()).putLong("LastSync", System.currentTimeMillis()).apply();
		Revision++;
	}

	private static String Locate(Context App, String Token) throws Exception {
		// --> Note: tries the PC's last address first, then asks the Wi-Fi again (its address can change)
		SharedPreferences Saved = Store(App);
		String Host = Saved.getString("Host", "");
		int Port = Saved.getInt("Port", SyncClient.Port);
		try {
			SyncClient.Answer Reply = SyncClient.Json(Host, Port, "/sync/hello", Token, null);
			Check(App, Reply);
			return Host;
		} catch (Unpaired Gone) {
			throw Gone;
		} catch (Exception Moved) {
			String Wanted = Saved.getString("PcId", "");
			for (SyncClient.Pc Pc : SyncClient.Find(1800)) {
				if (!Pc.Id.equals(Wanted)) continue;

				Saved.edit().putString("Host", Pc.Host).putInt("Port", Pc.Port).apply();
				return Pc.Host;
			}
		}

		throw new Exception("Couldn't find " + PcName(App) + ". Open Starfetch Music on it and make sure both are on the same Wi-Fi.");
	}

	static final class Unpaired extends Exception {
		Unpaired(String Message) {
			super(Message);
		}
	}

	private static void Check(Context App, SyncClient.Answer Reply) throws Exception {
		if (Reply.Code == 401) {
			Store(App).edit().remove("Token").apply();
			throw new Unpaired(Reply.Problem());
		}

		if (Reply.Code != 200) throw new Exception(Reply.Problem());
	}

	// --> This phone's songs and fingerprints <--
	private static Map<String, Item> Scan(Context App) throws Exception {
		Library Everything = Library.Load(App, true);
		File CacheFile = new File(App.getFilesDir(), "fingerprints.json");
		JSONObject Cache = CacheFile.isFile() ? new JSONObject(ReadText(CacheFile)) : new JSONObject();
		JSONObject Fresh = new JSONObject();
		Map<String, Item> Out = new HashMap<>();
		int Index = 0;
		for (Song Entry : Everything.Songs) {
			Index++;
			if (Index % 25 == 0) Say("Reading your songs (" + Index + " of " + Everything.Songs.size() + ")", Index / (float) Everything.Songs.size());
			try {
				Item Found = Fingerprint(App, Entry, Cache, Fresh);
				if (Found != null && !Out.containsKey(Found.Fp)) Out.put(Found.Fp, Found);
			} catch (Exception Skip) {
				// --> Note: a song that can't be read is left out of sync
			}
		}

		WriteText(CacheFile, Fresh.toString());
		return Out;
	}

	private static Item Fingerprint(Context App, Song Entry, JSONObject Cache, JSONObject Fresh) throws Exception {
		File Plain = new File(Entry.Path);
		if (Plain.canRead()) {
			String Key = Entry.Path + "|" + Plain.length() + "|" + Plain.lastModified();
			String Fp = Cache.optString(Key, "");
			if (Fp.isEmpty()) {
				try (FileInputStream In = new FileInputStream(Plain)) {
					Fp = SyncClient.Fingerprint(In.getChannel(), Plain.length());
				}
			}

			Fresh.put(Key, Fp);
			return Made(Entry, Fp, Plain.length());
		}

		try (ParcelFileDescriptor Handle = App.getContentResolver().openFileDescriptor(Entry.Link, "r")) {
			if (Handle == null) return null;

			long Size = Handle.getStatSize();
			String Key = Entry.Path + "|" + Size;
			String Fp = Cache.optString(Key, "");
			if (Fp.isEmpty()) {
				try (FileInputStream In = new FileInputStream(Handle.getFileDescriptor())) {
					Fp = SyncClient.Fingerprint(In.getChannel(), Size);
				}
			}

			Fresh.put(Key, Fp);
			return Made(Entry, Fp, Size);
		}
	}

	private static Item Made(Song Entry, String Fp, long Size) {
		Item Out = new Item();
		Out.Song = Entry;
		Out.Fp = Fp;
		Out.Size = Size;
		return Out;
	}

	// --> The shared lists <--
	private static JSONObject Fresh(Context App, Map<String, String> FpOf) throws Exception {
		Playlists Lists = Playlists.Get(App);
		JSONObject Book = new JSONObject();
		Book.put("Liked", Fps(Lists.Liked, FpOf));
		Book.put("Hidden", Fps(Lists.Hidden, FpOf));
		JSONArray All = new JSONArray();
		for (Playlists.Playlist Entry : Lists.All) All.put(new JSONObject().put("Id", Entry.Id).put("Name", Entry.Name).put("Songs", Fps(Entry.Paths, FpOf)));
		Book.put("Playlists", All);
		JSONObject Fixes = new JSONObject();
		for (Map.Entry<String, Edits.Change> Fix : Edits.All().entrySet()) {
			String Fp = FpOf.get(Fix.getKey());
			if (Fp == null) continue;

			JSONObject Item = new JSONObject();
			Edits.Change Change = Fix.getValue();
			if (!Change.Title.isEmpty()) Item.put("Title", Change.Title);
			if (!Change.Artist.isEmpty()) Item.put("Artist", Change.Artist);
			if (!Change.Album.isEmpty()) Item.put("Album", Change.Album);
			String Sha = CoverSha(Change.Cover);
			if (!Sha.isEmpty()) Item.put("Cover", Sha);
			if (Item.length() > 0) Fixes.put(Fp, Item);
		}

		Book.put("Edits", Fixes);
		Book.put("AllSongs", AllSongs(App));
		return Book;
	}

	private static JSONArray Fps(List<String> Paths, Map<String, String> FpOf) {
		JSONArray Out = new JSONArray();
		Set<String> Seen = new HashSet<>();
		for (String Path : Paths) {
			String Fp = FpOf.get(Path);
			if (Fp != null && Seen.add(Fp)) Out.put(Fp);
		}

		return Out;
	}

	private static void Apply(Context App, JSONObject Book, Map<String, Item> ByFp, String Host, int Port, String Token) throws Exception {
		// --> Note: turns the agreed lists back into this phone's songs; songs the phone doesn't have stay in the saved state for later
		Map<String, String> PathOf = new HashMap<>();
		Set<String> Managed = new HashSet<>();
		for (Item Entry : ByFp.values()) {
			PathOf.put(Entry.Fp, Entry.Song.Path);
			Managed.add(Entry.Song.Path);
		}

		List<String> Liked = Paths(Book.optJSONArray("Liked"), PathOf);
		List<String> Hidden = Paths(Book.optJSONArray("Hidden"), PathOf);
		Playlists Lists = Playlists.Get(App);
		// --> Note: removed songs this phone can't fingerprint (a file that's gone) are kept as they were
		for (String Path : Lists.Hidden) {
			if (!Managed.contains(Path) && !Hidden.contains(Path)) Hidden.add(Path);
		}

		List<Playlists.Playlist> All = new ArrayList<>();
		JSONArray Given = Book.optJSONArray("Playlists");
		for (int Index = 0; Given != null && Index < Given.length(); Index++) {
			JSONObject Item = Given.getJSONObject(Index);
			Playlists.Playlist Entry = new Playlists.Playlist();
			Entry.Id = Item.getString("Id");
			Entry.Name = Item.optString("Name", "Playlist");
			Entry.Paths.addAll(Paths(Item.optJSONArray("Songs"), PathOf));
			All.add(Entry);
		}

		Lists.ReplaceAll(All, Liked, Hidden);
		Map<String, Edits.Change> Fixes = new HashMap<>();
		for (Map.Entry<String, Edits.Change> Old : Edits.All().entrySet()) {
			if (!Managed.contains(Old.getKey())) Fixes.put(Old.getKey(), Old.getValue());
		}

		JSONObject Agreed = Book.optJSONObject("Edits");
		for (Iterator<String> Keys = Agreed == null ? new ArrayList<String>().iterator() : Agreed.keys(); Keys.hasNext(); ) {
			String Fp = Keys.next();
			String Path = PathOf.get(Fp);
			if (Path == null) continue;

			JSONObject Item = Agreed.getJSONObject(Fp);
			Edits.Change Fix = new Edits.Change();
			Fix.Title = Item.optString("Title", "");
			Fix.Artist = Item.optString("Artist", "");
			Fix.Album = Item.optString("Album", "");
			String Sha = Item.optString("Cover", "");
			File Picture = Sha.isEmpty() ? null : FetchCover(App, Sha, Host, Port, Token);
			Fix.Cover = Picture == null ? "" : Picture.getAbsolutePath();
			Fixes.put(Path, Fix);
		}

		Edits.ReplaceAll(Fixes);
		Store(App).edit().putBoolean("AllSongs", Book.optBoolean("AllSongs", true)).apply();
	}

	private static List<String> Paths(JSONArray Fps, Map<String, String> PathOf) {
		List<String> Out = new ArrayList<>();
		for (String Fp : SyncClient.Strings(Fps)) {
			String Path = PathOf.get(Fp);
			if (Path != null && !Out.contains(Path)) Out.add(Path);
		}

		return Out;
	}

	// --> Covers <--
	private static Set<String> Covers(JSONObject Base) throws Exception {
		Set<String> Out = new HashSet<>();
		JSONObject Agreed = Base == null ? null : Base.optJSONObject("Edits");
		for (Iterator<String> Keys = Agreed == null ? new ArrayList<String>().iterator() : Agreed.keys(); Keys.hasNext(); ) {
			String Sha = Agreed.getJSONObject(Keys.next()).optString("Cover", "");
			if (!Sha.isEmpty()) Out.add(Sha);
		}

		return Out;
	}

	private static final Map<String, String> CoverShas = new HashMap<>();

	private static String CoverSha(String Path) {
		// --> Note: a picture is known by the fingerprint of its bytes, the same on the phone and the PC
		if (Path == null || Path.isEmpty()) return "";

		File Picture = new File(Path);
		if (!Picture.isFile()) return "";

		String Key = Path + "|" + Picture.length() + "|" + Picture.lastModified();
		synchronized (CoverShas) {
			if (CoverShas.containsKey(Key)) return CoverShas.get(Key);
		}

		try (InputStream In = new FileInputStream(Picture)) {
			String Sha = SyncClient.Sha256(In);
			synchronized (CoverShas) {
				CoverShas.put(Key, Sha);
			}

			return Sha;
		} catch (Exception Error) {
			return "";
		}
	}

	private static File CoverFile(Context App, String Sha) {
		if (Sha.isEmpty()) return null;

		File Named = new File(new File(App.getFilesDir(), "covers"), Sha + ".jpg");
		if (Named.isFile()) return Named;

		for (Edits.Change Fix : Edits.All().values()) {
			if (Sha.equals(CoverSha(Fix.Cover))) return new File(Fix.Cover);
		}

		return null;
	}

	private static File FetchCover(Context App, String Sha, String Host, int Port, String Token) {
		File Have = CoverFile(App, Sha);
		if (Have != null) return Have;

		File Folder = new File(App.getFilesDir(), "covers");
		Folder.mkdirs();
		File Target = new File(Folder, Sha + ".jpg");
		File Part = new File(Folder, Sha + ".part");
		try (FileOutputStream Out = new FileOutputStream(Part)) {
			SyncClient.Answer Got = SyncClient.Send(Host, Port, "GET", "/sync/cover/" + Sha, Token, null, null, 0, Out, null);
			if (Got.Code != 200) {
				Part.delete();
				return null;
			}
		} catch (Exception Error) {
			Part.delete();
			return null;
		}

		return Part.renameTo(Target) ? Target : null;
	}

	// --> Files <--
	private static File Unique(File Folder, String Name) {
		String Safe = Name.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", "_").trim();
		if (Safe.isEmpty()) Safe = "Song.mp3";
		File Target = new File(Folder, Safe);
		int Dot = Safe.lastIndexOf('.');
		String Stem = Dot > 0 ? Safe.substring(0, Dot) : Safe;
		String Ext = Dot > 0 ? Safe.substring(Dot) : "";
		for (int Number = 2; Target.exists(); Number++) Target = new File(Folder, Stem + " (" + Number + ")" + Ext);
		return Target;
	}

	private static String ReadText(File Source) throws Exception {
		try (InputStream In = new FileInputStream(Source)) {
			java.io.ByteArrayOutputStream Kept = new java.io.ByteArrayOutputStream();
			byte[] Buffer = new byte[1 << 16];
			int Count;
			while ((Count = In.read(Buffer)) > 0) Kept.write(Buffer, 0, Count);
			return new String(Kept.toByteArray(), StandardCharsets.UTF_8);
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
}
