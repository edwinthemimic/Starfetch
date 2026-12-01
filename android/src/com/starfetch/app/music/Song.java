package com.starfetch.app.music;

// --> Imports <--
import android.net.Uri;

import java.util.Locale;

public final class Song {
	// --> State <--
	public final long Id;
	public final Uri Link;
	public final String Path;
	public final String Title;
	public final String Artist;
	public final String Album;
	public final long AlbumId;
	public final long Duration;
	public final int Track;
	public final long Added;
	public final String Search;

	public Song(long Id, Uri Link, String Path, String Title, String Artist, String Album, long AlbumId, long Duration, int Track, long Added) {
		this.Id = Id;
		this.Link = Link;
		this.Path = Path == null ? "" : Path;
		this.Title = Clean(Title, "Unknown song");
		this.Artist = Clean(Artist, "Unknown artist");
		this.Album = Clean(Album, "Unknown album");
		this.AlbumId = AlbumId;
		this.Duration = Duration;
		this.Track = Track % 1000;
		this.Added = Added;
		this.Search = (this.Title + " " + this.Artist + " " + this.Album).toLowerCase(Locale.ROOT);
	}

	// --> Helpers <--
	private static String Clean(String Text, String Fallback) {
		if (Text == null || Text.trim().isEmpty() || Text.equals("<unknown>")) return Fallback;
		return Text.trim();
	}

	public static String Time(long Millis) {
		long Seconds = Math.max(0, Millis / 1000);
		long Hours = Seconds / 3600;
		if (Hours > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", Hours, (Seconds / 60) % 60, Seconds % 60);
		return String.format(Locale.ROOT, "%d:%02d", Seconds / 60, Seconds % 60);
	}
}
