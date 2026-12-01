package com.starfetch.app.music;

// --> Imports <--
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;

import java.io.InputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Art {
	// --> State <--
	// --> Note: counted in pictures, not bytes (overriding sizeOf makes a bridge method this dexer can't handle)
	private static final LruCache<String, Bitmap> Cache = new LruCache<>(140);
	private static final Set<String> Missing = Collections.synchronizedSet(new HashSet<>());
	private static final ExecutorService Workers = Executors.newFixedThreadPool(3);
	private static final Handler Main = new Handler(Looper.getMainLooper());

	// --> Loading into views <--
	public static void Into(ImageView View, Song Item, int Size, int Placeholder) {
		String Key = Key(Item, Size);
		View.setTag(Key);
		Bitmap Ready = Cache.get(Key);
		if (Ready != null) {
			Show(View, Ready);
			return;
		}

		ShowPlaceholder(View, Placeholder);
		if (Missing.contains(Key)) return;

		Context App = View.getContext().getApplicationContext();
		Workers.execute(() -> {
			Bitmap Found = Load(App, Item, Size);
			Main.post(() -> {
				if (!Key.equals(View.getTag())) return;
				if (Found != null) Show(View, Found);
			});
		});
	}

	private static void Show(ImageView View, Bitmap Picture) {
		View.setPadding(0, 0, 0, 0);
		View.setImageBitmap(Picture);
		View.setScaleType(ImageView.ScaleType.CENTER_CROP);
		View.setImageTintList(null);
	}

	static void ShowPlaceholder(ImageView View, int Placeholder) {
		// --> Note: the icon fills about a third of the tile, whatever size the tile is
		View.setImageResource(Placeholder);
		View.setScaleType(ImageView.ScaleType.FIT_CENTER);
		View.setImageTintList(android.content.res.ColorStateList.valueOf(0x55FFFFFF));
		Runnable Pad = () -> {
			int Inset = View.getWidth() / 3;
			if (View.getDrawable() != null && View.getScaleType() == ImageView.ScaleType.FIT_CENTER) View.setPadding(Inset, Inset, Inset, Inset);
		};
		if (View.getWidth() > 0) Pad.run();
		else View.post(Pad);
	}

	// --> Loading pictures <--
	public static Bitmap Load(Context App, Song Item, int Size) {
		// --> Note: tries Android's album thumbnail first, then the picture inside the MP3 itself
		String Key = Key(Item, Size);
		Bitmap Ready = Cache.get(Key);
		if (Ready != null) return Ready;
		if (Missing.contains(Key)) return null;

		Bitmap Found = null;
		ContentResolver Resolver = App.getContentResolver();
		String Cover = Edits.CoverOf(Item.Path);
		if (Cover != null) {
			// --> Note: a cover you picked yourself wins over the one in the file
			try (InputStream In = new java.io.FileInputStream(Cover)) {
				Found = Decode(ReadAll(In), Size);
			} catch (Exception Error) {
				Found = null;
			}
		} else {
			// --> Note: each song's own cover comes first, so songs from a playlist keep their video thumbnails instead of sharing one
			Found = Embedded(App, Item.Link, Size);
		}

		if (Found != null || Cover != null) {
			// --> Note: found already
		} else if (Build.VERSION.SDK_INT >= 29) {
			try {
				Found = Resolver.loadThumbnail(ContentUris.withAppendedId(android.provider.MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, Item.AlbumId), new Size(Size, Size), null);
			} catch (Exception Error) {
				Found = null;
			}
		} else {
			try (InputStream In = Resolver.openInputStream(ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), Item.AlbumId))) {
				Found = Decode(In == null ? null : ReadAll(In), Size);
			} catch (Exception Error) {
				Found = null;
			}
		}

		if (Found == null) {
			Missing.add(Key);
			return null;
		}

		Cache.put(Key, Found);
		return Found;
	}

	private static Bitmap Embedded(Context App, Uri Link, int Size) {
		MediaMetadataRetriever Reader = new MediaMetadataRetriever();
		try {
			Reader.setDataSource(App, Link);
			return Decode(Reader.getEmbeddedPicture(), Size);
		} catch (Exception Error) {
			return null;
		} finally {
			try {
				Reader.release();
			} catch (Exception Error) {
				// --> Note: already closed
			}
		}
	}

	private static Bitmap Decode(byte[] Data, int Size) {
		if (Data == null || Data.length == 0) return null;

		BitmapFactory.Options Bounds = new BitmapFactory.Options();
		Bounds.inJustDecodeBounds = true;
		BitmapFactory.decodeByteArray(Data, 0, Data.length, Bounds);
		BitmapFactory.Options Options = new BitmapFactory.Options();
		Options.inSampleSize = 1;
		while (Bounds.outWidth / (Options.inSampleSize * 2) >= Size && Bounds.outHeight / (Options.inSampleSize * 2) >= Size) Options.inSampleSize *= 2;
		return BitmapFactory.decodeByteArray(Data, 0, Data.length, Options);
	}

	private static byte[] ReadAll(InputStream In) throws java.io.IOException {
		java.io.ByteArrayOutputStream Out = new java.io.ByteArrayOutputStream();
		byte[] Buffer = new byte[1 << 14];
		int Count;
		while ((Count = In.read(Buffer)) > 0) Out.write(Buffer, 0, Count);
		return Out.toByteArray();
	}

	private static String Key(Song Item, int Size) {
		String Cover = Edits.CoverOf(Item.Path);
		return (Cover != null ? "c" + Cover : "s" + Item.Id) + ":" + Size;
	}

	// --> Colors from covers <--
	public interface ColorDone {
		void Done(int Color);
	}

	private static final java.util.Map<String, Integer> Colors = new java.util.concurrent.ConcurrentHashMap<>();

	public static void Tint(Context Where, Song Item, ColorDone Then) {
		// --> Note: the cover's strongest color, darkened so white text stays readable on it
		String ColorKey = Key(Item, 0);
		Integer Known = Colors.get(ColorKey);
		if (Known != null) {
			Then.Done(Known);
			return;
		}

		Context App = Where.getApplicationContext();
		Workers.execute(() -> {
			Bitmap Picture = Load(App, Item, 160);
			int Found = Picture == null ? 0xFF2A2D38 : Dominant(Picture);
			Colors.put(ColorKey, Found);
			Main.post(() -> Then.Done(Found));
		});
	}

	static int Dominant(Bitmap Picture) {
		Bitmap Small = Bitmap.createScaledBitmap(Picture, 32, 32, true);
		float[] Weight = new float[12];
		float[][] Sum = new float[12][3];
		float[] Hsv = new float[3];
		float Gray = 0;
		for (int X = 0; X < 32; X++) {
			for (int Y = 0; Y < 32; Y++) {
				int Pixel = Small.getPixel(X, Y);
				android.graphics.Color.colorToHSV(Pixel, Hsv);
				if (Hsv[2] < 0.12f) continue;

				float Strength = Hsv[1] * Hsv[2];
				if (Hsv[1] < 0.18f) {
					Gray += 0.08f;
					continue;
				}

				int Bin = Math.min(11, (int) (Hsv[0] / 30f));
				Weight[Bin] += Strength;
				Sum[Bin][0] += android.graphics.Color.red(Pixel) * Strength;
				Sum[Bin][1] += android.graphics.Color.green(Pixel) * Strength;
				Sum[Bin][2] += android.graphics.Color.blue(Pixel) * Strength;
			}
		}

		int Best = 0;
		for (int Bin = 1; Bin < 12; Bin++) {
			if (Weight[Bin] > Weight[Best]) Best = Bin;
		}

		if (Weight[Best] < 1.5f || Weight[Best] < Gray * 0.6f) return 0xFF2E313B;

		int Color = android.graphics.Color.rgb(Math.round(Sum[Best][0] / Weight[Best]), Math.round(Sum[Best][1] / Weight[Best]), Math.round(Sum[Best][2] / Weight[Best]));
		android.graphics.Color.colorToHSV(Color, Hsv);
		Hsv[1] = Math.min(Hsv[1], 0.72f);
		Hsv[2] = Math.max(0.32f, Math.min(Hsv[2], 0.5f));
		return android.graphics.Color.HSVToColor(Hsv);
	}

	public static void SaveCover(Bitmap Picture, java.io.File Target) throws java.io.IOException {
		// --> Note: picked covers are stored at most 1000 pixels wide, as JPEG, in the app's own folder
		Bitmap Scaled = Picture;
		int Longest = Math.max(Picture.getWidth(), Picture.getHeight());
		if (Longest > 1000) Scaled = Bitmap.createScaledBitmap(Picture, Picture.getWidth() * 1000 / Longest, Picture.getHeight() * 1000 / Longest, true);
		Target.getParentFile().mkdirs();
		try (java.io.FileOutputStream Out = new java.io.FileOutputStream(Target)) {
			Scaled.compress(Bitmap.CompressFormat.JPEG, 90, Out);
		}
	}

	public static Bitmap DecodeStream(InputStream In, int Size) throws java.io.IOException {
		return Decode(ReadAll(In), Size);
	}

	public static void Forget() {
		Missing.clear();
	}
}
