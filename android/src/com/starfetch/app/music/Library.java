package com.starfetch.app.music;

// --> Imports <--
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Library {
	// --> Config <--
	private static final long Shortest = 10000;

	// --> Types <--
	public static final class AlbumGroup {
		public final long Id;
		public final String Name;
		public final String Artist;
		public final List<Song> Songs = new ArrayList<>();
		public final String Search;

		AlbumGroup(long Id, String Name, String Artist) {
			this.Id = Id;
			this.Name = Name;
			this.Artist = Artist;
			this.Search = (Name + " " + Artist).toLowerCase(Locale.ROOT);
		}
	}

	public static final class ArtistGroup {
		public final String Name;
		public final List<Song> Songs = new ArrayList<>();
		public int AlbumCount;
		public final String Search;

		ArtistGroup(String Name) {
			this.Name = Name;
			this.Search = Name.toLowerCase(Locale.ROOT);
		}
	}

	// --> State <--
	public final List<Song> Songs = new ArrayList<>();
	public final List<AlbumGroup> Albums = new ArrayList<>();
	public final List<ArtistGroup> Artists = new ArrayList<>();
	public final Map<String, Song> ByPath = new HashMap<>();

	// --> Loading <--
	public static Library Load(Context App) {
		return Load(App, false);
	}

	public static Library Load(Context App, boolean WithRemoved) {
		// --> Note: reads every song Android knows about, skipping ringtones, alarms and very short clips
		Edits.Load(App);
		Playlists Hidden = Playlists.Get(App);
		Library Result = new Library();
		Uri Source = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
		String[] Columns = {
			MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
			MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.DATA,
			MediaStore.Audio.Media.DATE_ADDED,
		};
		// --> Note: a song Android hasn't finished reading yet has no length; it's kept (rather than hidden as "too short") and Sweep asks Android to read it
		String Filter = "(" + MediaStore.Audio.Media.IS_ALARM + "=0 OR " + MediaStore.Audio.Media.IS_ALARM + " IS NULL) AND ("
				+ MediaStore.Audio.Media.IS_NOTIFICATION + "=0 OR " + MediaStore.Audio.Media.IS_NOTIFICATION + " IS NULL) AND ("
				+ MediaStore.Audio.Media.IS_RINGTONE + "=0 OR " + MediaStore.Audio.Media.IS_RINGTONE + " IS NULL) AND ("
				+ MediaStore.Audio.Media.DURATION + ">=" + Shortest + " OR " + MediaStore.Audio.Media.DURATION + " IS NULL OR " + MediaStore.Audio.Media.DURATION + "=0)";

		try (Cursor Rows = App.getContentResolver().query(Source, Columns, Filter, null, null)) {
			while (Rows != null && Rows.moveToNext()) {
				long Id = Rows.getLong(0);
				String Path = Rows.getString(7);
				String Title = Rows.getString(1);
				String Artist = Rows.getString(2);
				String Album = Rows.getString(3);
				long AlbumId = Rows.getLong(4);
				Edits.Change Fix = Path == null ? null : Edits.Get(Path);
				if (Fix != null) {
					// --> Note: your own fixes win over what's in the file
					if (!Fix.Title.isEmpty()) Title = Fix.Title;
					if (!Fix.Artist.isEmpty()) Artist = Fix.Artist;
					if (!Fix.Album.isEmpty()) {
						Album = Fix.Album;
						AlbumId = Edits.AlbumKey(Fix.Album);
					}
				}

				// --> Note: sync also needs removed songs, so it can match them up with the PC
				if (Path != null && !WithRemoved && Hidden.IsHidden(Path)) continue;

				long Length = Rows.getLong(5);
				Uri Link = ContentUris.withAppendedId(Source, Id);
				if (Length <= 0 && Transcode.IsAiff(Path)) {
					// --> Note: Android often can't read an AIFF's length, so it's worked out from the file itself
					try (java.io.InputStream In = App.getContentResolver().openInputStream(Link)) {
						Length = In == null ? 0 : Transcode.AiffLength(new java.io.BufferedInputStream(In));
					} catch (Exception Error) {
						Length = 0;
					}
				}

				if ((Title == null || Title.trim().isEmpty() || Title.equals("<unknown>")) && Path != null) Title = new java.io.File(Path).getName().replaceAll("\\.[^.]+$", "");
				Song Item = new Song(Id, Link, Path, Title, Artist, Album, AlbumId, Length, Rows.getInt(6), Rows.getLong(8));
				Result.Songs.add(Item);
				Result.ByPath.put(Item.Path, Item);
			}
		} catch (Exception Error) {
			// --> Note: no permission yet, or the media database is busy; the screen says so
		}

		Collections.sort(Result.Songs, (A, B) -> A.Title.compareToIgnoreCase(B.Title));
		Map<Long, AlbumGroup> Groups = new LinkedHashMap<>();
		for (Song Item : Result.Songs) {
			AlbumGroup Group = Groups.get(Item.AlbumId);
			if (Group == null) {
				Group = new AlbumGroup(Item.AlbumId, Item.Album, Item.Artist);
				Groups.put(Item.AlbumId, Group);
			}

			Group.Songs.add(Item);
		}

		for (AlbumGroup Group : Groups.values()) {
			Collections.sort(Group.Songs, Library::ByTrack);
			Result.Albums.add(Group);
		}

		Collections.sort(Result.Albums, (A, B) -> A.Name.compareToIgnoreCase(B.Name));
		Map<String, ArtistGroup> People = new LinkedHashMap<>();
		for (AlbumGroup Group : Result.Albums) {
			for (Song Item : Group.Songs) {
				String Key = Item.Artist.toLowerCase(Locale.ROOT);
				ArtistGroup Person = People.get(Key);
				if (Person == null) {
					Person = new ArtistGroup(Item.Artist);
					People.put(Key, Person);
				}

				if (Person.Songs.isEmpty() || Person.Songs.get(Person.Songs.size() - 1).AlbumId != Item.AlbumId) Person.AlbumCount++;
				Person.Songs.add(Item);
			}
		}

		Result.Artists.addAll(People.values());
		Collections.sort(Result.Artists, (A, B) -> A.Name.compareToIgnoreCase(B.Name));
		return Result;
	}

	public static int ByTrack(Song A, Song B) {
		if (A.Track != B.Track) return Integer.compare(A.Track == 0 ? 9999 : A.Track, B.Track == 0 ? 9999 : B.Track);
		return A.Title.compareToIgnoreCase(B.Title);
	}

	// --> Finding songs Android missed <--
	private static final String[] AudioTypes = { ".mp3", ".m4a", ".aac", ".opus", ".ogg", ".oga", ".flac", ".wav", ".aif", ".aiff", ".aifc" };

	public static List<String> Unread(Library Known) {
		// --> Note: walks Starfetch's download folders for songs Android hasn't listed (or listed without reading them), to be scanned
		List<String> Found = new ArrayList<>();
		java.io.File Root = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "Starfetch");
		Walk(Root, 0, Known, Found);
		return Found;
	}

	private static void Walk(java.io.File Folder, int Depth, Library Known, List<String> Found) {
		java.io.File[] Children = Folder.listFiles();
		if (Children == null || Depth > 5 || Found.size() > 2000) return;

		for (java.io.File Child : Children) {
			if (Child.isDirectory()) {
				Walk(Child, Depth + 1, Known, Found);
				continue;
			}

			String Name = Child.getName().toLowerCase(Locale.ROOT);
			boolean Audio = false;
			for (String Type : AudioTypes) Audio |= Name.endsWith(Type);
			if (!Audio || Child.length() < 32 * 1024) continue;

			if (Playlists.Shared != null && Playlists.Shared.IsHidden(Child.getAbsolutePath())) continue;

			Song Item = Known.ByPath.get(Child.getAbsolutePath());
			if (Item == null || Item.Duration <= 0) Found.add(Child.getAbsolutePath());
		}
	}

	public static long Length(List<Song> Items) {
		long Total = 0;
		for (Song Item : Items) Total += Item.Duration;
		return Total;
	}

	public static String LengthText(List<Song> Items) {
		long Minutes = Math.round(Length(Items) / 60000.0);
		if (Minutes < 60) return Minutes + " min";
		return (Minutes / 60) + " hr " + (Minutes % 60) + " min";
	}

	public static long Newest(List<Song> Items) {
		long Best = 0;
		for (Song Item : Items) Best = Math.max(Best, Item.Added);
		return Best;
	}

	public ArtistGroup ArtistOf(Song Item) {
		for (ArtistGroup Person : Artists) {
			if (Person.Name.equalsIgnoreCase(Item.Artist)) return Person;
		}

		return null;
	}

	public AlbumGroup AlbumById(long Id) {
		for (AlbumGroup Group : Albums) {
			if (Group.Id == Id) return Group;
		}

		return null;
	}

	public AlbumGroup AlbumOf(Song Item) {
		for (AlbumGroup Group : Albums) {
			if (Group.Id == Item.AlbumId) return Group;
		}

		return null;
	}

	public List<Song> Resolve(List<String> Paths) {
		List<Song> Found = new ArrayList<>();
		for (String Path : Paths) {
			Song Item = ByPath.get(Path);
			if (Item != null) Found.add(Item);
		}

		return Found;
	}
}
