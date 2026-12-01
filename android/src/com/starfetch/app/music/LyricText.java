package com.starfetch.app.music;

// --> Imports <--
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LyricText {
	// --> Note: plain Java only (no Android), so the parsing can be tested on a computer

	// --> Config <--
	private static final Pattern Stamp = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]");
	private static final Pattern Offset = Pattern.compile("^\\[offset:\\s*([+-]?\\d+)\\]", Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
	private static final Pattern Junk = Pattern.compile("\\s*[\\(\\[](?:official|lyric|lyrics|audio|video|visualizer|music video|hd|hq|4k|remaster(?:ed)?(?: \\d{4})?|\\d{4} remaster(?:ed)?)[^\\)\\]]*[\\)\\]]", Pattern.CASE_INSENSITIVE);
	private static final Pattern Featuring = Pattern.compile("\\s*[\\(\\[]?\\s*(?:feat\\.?|ft\\.?|featuring)\\s+[^\\)\\]]*[\\)\\]]?", Pattern.CASE_INSENSITIVE);

	// --> Types <--
	public static final class Line {
		public final long Time;
		public final String Text;

		Line(long Time, String Text) {
			this.Time = Time;
			this.Text = Text;
		}
	}

	public static final class Lyrics {
		public final List<Line> Lines = new ArrayList<>();
		public boolean Synced;
		public String Source = "";

		public boolean Empty() {
			return Lines.isEmpty();
		}

		public int At(long Millis) {
			// --> Note: the line that's being sung now, or -1 before the first one
			if (!Synced) return -1;

			int Low = 0;
			int High = Lines.size() - 1;
			int Found = -1;
			while (Low <= High) {
				int Middle = (Low + High) >>> 1;
				if (Lines.get(Middle).Time <= Millis) {
					Found = Middle;
					Low = Middle + 1;
				} else {
					High = Middle - 1;
				}
			}

			return Found;
		}
	}

	// --> Reading lyrics text <--
	public static Lyrics Parse(String Synced, String Plain) {
		Lyrics Result = new Lyrics();
		if (Synced != null && !Synced.trim().isEmpty()) {
			ParseLrc(Synced, Result);
			if (!Result.Empty()) return Result;
		}

		if (Plain != null && !Plain.trim().isEmpty()) {
			// --> Note: plain text that's really LRC (common in MP3 tags) still scrolls along
			if (Stamp.matcher(Plain).find()) {
				ParseLrc(Plain, Result);
				if (!Result.Empty()) return Result;
			}

			for (String Text : Plain.replace("\r", "").split("\n")) Result.Lines.add(new Line(-1, Text.trim()));
			while (!Result.Lines.isEmpty() && Result.Lines.get(Result.Lines.size() - 1).Text.isEmpty()) Result.Lines.remove(Result.Lines.size() - 1);
		}

		return Result;
	}

	private static void ParseLrc(String Text, Lyrics Into) {
		long Shift = 0;
		Matcher ShiftTag = Offset.matcher(Text);
		if (ShiftTag.find()) Shift = Long.parseLong(ShiftTag.group(1));

		List<Line> Found = new ArrayList<>();
		for (String Raw : Text.replace("\r", "").split("\n")) {
			Matcher Tag = Stamp.matcher(Raw);
			List<Long> Times = new ArrayList<>();
			int End = 0;
			while (Tag.find() && Tag.start() == End) {
				long Minutes = Long.parseLong(Tag.group(1));
				long Seconds = Long.parseLong(Tag.group(2));
				String Fraction = Tag.group(3) == null ? "0" : Tag.group(3);
				long Millis = Fraction.length() == 1 ? Long.parseLong(Fraction) * 100 : Fraction.length() == 2 ? Long.parseLong(Fraction) * 10 : Long.parseLong(Fraction);
				Times.add(Math.max(0, Minutes * 60000 + Seconds * 1000 + Millis - Shift));
				End = Tag.end();
			}

			if (Times.isEmpty()) continue;

			// --> Note: drops word-by-word timing marks like <00:12.34> if a file has them
			String Words = Raw.substring(End).replaceAll("<\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?>", "").trim();
			for (long Time : Times) Found.add(new Line(Time, Words));
		}

		Collections.sort(Found, (A, B) -> Long.compare(A.Time, B.Time));
		while (!Found.isEmpty() && Found.get(Found.size() - 1).Text.isEmpty()) Found.remove(Found.size() - 1);
		if (Found.isEmpty()) return;

		Into.Lines.clear();
		Into.Lines.addAll(Found);
		Into.Synced = true;
	}

	// --> Names for looking songs up <--
	public static String CleanTitle(String Title) {
		String Clean = Junk.matcher(Title).replaceAll("");
		Clean = Featuring.matcher(Clean).replaceAll("");
		return Clean.replaceAll("\\s+", " ").trim();
	}

	public static String CleanArtist(String Artist) {
		String Clean = Artist.replaceAll("(?i)\\s*-\\s*topic$", "").replaceAll("(?i)vevo$", "");
		// --> Note: "A, B & C" looks up as the first artist, which is how lyric sites file them
		String[] Parts = Clean.split("\\s*(?:,|&| x | feat\\.? | ft\\.? )\\s*");
		return Parts.length > 0 && !Parts[0].trim().isEmpty() ? Parts[0].trim() : Clean.trim();
	}

	public static String Key(String Title, String Artist, long Duration) {
		return (CleanTitle(Title) + "|" + CleanArtist(Artist) + "|" + Duration / 1000).toLowerCase(Locale.ROOT);
	}

	// --> Lyrics saved inside an MP3 (ID3 USLT frame) <--
	public static String FromId3(InputStream In) throws IOException {
		byte[] Head = ReadExactly(In, 10);
		if (Head == null || Head[0] != 'I' || Head[1] != 'D' || Head[2] != '3') return null;

		int Version = Head[3];
		int Size = Syncsafe(Head, 6);
		if (Size <= 0 || Size > 32 * 1024 * 1024) return null;

		byte[] Tag = ReadExactly(In, Size);
		if (Tag == null) return null;
		if ((Head[5] & 0x80) != 0 && Version < 4) Tag = Unsync(Tag);

		int At = 0;
		String Fallback = null;
		if ((Head[5] & 0x40) != 0) At += Version >= 4 ? Syncsafe(Tag, 0) : Plain32(Tag, 0) + 4;
		while (At + 10 <= Tag.length) {
			String Id = new String(Tag, At, 4, StandardCharsets.ISO_8859_1);
			if (Id.charAt(0) == 0) break;

			int FrameSize = Version >= 4 ? Syncsafe(Tag, At + 4) : Plain32(Tag, At + 4);
			int Body = At + 10;
			if (FrameSize <= 0 || Body + FrameSize > Tag.length) break;

			if (Id.equals("USLT") && FrameSize > 4) {
				int Encoding = Tag[Body];
				int Start = Body + 4;
				int End = Body + FrameSize;
				int Skip = SkipString(Tag, Start, End, Encoding);
				return Decode(Tag, Skip, End, Encoding);
			}

			if (Id.equals("TXXX") && FrameSize > 2 && Fallback == null) {
				// --> Note: some taggers (ffmpeg, foobar) put lyrics in a custom text field named LYRICS or USLT instead
				int Encoding = Tag[Body];
				int End = Body + FrameSize;
				int Skip = SkipString(Tag, Body + 1, End, Encoding);
				String Name = Decode(Tag, Body + 1, Skip, Encoding).toUpperCase(Locale.ROOT);
				if (Name.equals("LYRICS") || Name.equals("UNSYNCEDLYRICS") || Name.equals("USLT") || Name.equals("SYNCEDLYRICS")) Fallback = Decode(Tag, Skip, End, Encoding);
			}

			At = Body + FrameSize;
		}

		return Fallback;
	}

	private static int SkipString(byte[] Data, int Start, int End, int Encoding) {
		// --> Note: steps over the short description that comes before the lyrics
		boolean Wide = Encoding == 1 || Encoding == 2;
		for (int Index = Start; Index < End; Index += Wide ? 2 : 1) {
			if (!Wide && Data[Index] == 0) return Index + 1;
			if (Wide && Index + 1 < End && Data[Index] == 0 && Data[Index + 1] == 0) return Index + 2;
		}

		return End;
	}

	private static String Decode(byte[] Data, int Start, int End, int Encoding) {
		if (Start >= End) return "";

		Charset Kind = Encoding == 0 ? StandardCharsets.ISO_8859_1 : Encoding == 1 ? StandardCharsets.UTF_16 : Encoding == 2 ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_8;
		return new String(Data, Start, End - Start, Kind).replace("\u0000", "").trim();
	}

	private static byte[] Unsync(byte[] Data) {
		ByteArrayOutputStream Out = new ByteArrayOutputStream(Data.length);
		for (int Index = 0; Index < Data.length; Index++) {
			Out.write(Data[Index]);
			if ((Data[Index] & 0xFF) == 0xFF && Index + 1 < Data.length && Data[Index + 1] == 0) Index++;
		}

		return Out.toByteArray();
	}

	private static int Syncsafe(byte[] Data, int At) {
		return ((Data[At] & 0x7F) << 21) | ((Data[At + 1] & 0x7F) << 14) | ((Data[At + 2] & 0x7F) << 7) | (Data[At + 3] & 0x7F);
	}

	private static int Plain32(byte[] Data, int At) {
		return ((Data[At] & 0xFF) << 24) | ((Data[At + 1] & 0xFF) << 16) | ((Data[At + 2] & 0xFF) << 8) | (Data[At + 3] & 0xFF);
	}

	private static byte[] ReadExactly(InputStream In, int Count) throws IOException {
		byte[] Data = new byte[Count];
		int Done = 0;
		while (Done < Count) {
			int Read = In.read(Data, Done, Count - Done);
			if (Read < 0) return null;
			Done += Read;
		}

		return Data;
	}
}
