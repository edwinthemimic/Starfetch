package com.starfetch.app;

// --> Imports <--
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import org.json.JSONArray;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class Bridge {
	// --> State <--
	private final MainActivity Owner;
	private String PickId;

	public Bridge(MainActivity Owner) {
		this.Owner = Owner;
	}

	// --> Picking files <--
	@JavascriptInterface
	public void pick(String Id, boolean Multiple, String ExtensionsJson) {
		Owner.runOnUiThread(() -> {
			if (PickId != null) Answer(PickId, null);
			PickId = Id;
			Intent Chooser = new Intent(Intent.ACTION_OPEN_DOCUMENT);
			Chooser.addCategory(Intent.CATEGORY_OPENABLE);
			Chooser.setType("*/*");
			String[] Types = MimeTypes(ExtensionsJson);
			if (Types.length > 0) Chooser.putExtra(Intent.EXTRA_MIME_TYPES, Types);
			Chooser.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, Multiple);
			Owner.StartPick(Chooser);
		});
	}

	public void PickDone(List<Uri> Picked) {
		String Id = PickId;
		PickId = null;
		if (Id == null) return;

		if (Picked == null || Picked.isEmpty()) {
			Answer(Id, null);
			return;
		}

		// --> Note: picked files are copied next to the engine, since it can't read content:// links itself
		Thread Worker = new Thread(() -> {
			JSONArray Paths = new JSONArray();
			File Folder = new File(Owner.getCacheDir(), "picked/" + System.currentTimeMillis());
			Folder.mkdirs();
			for (Uri Source : Picked) {
				try {
					File Copy = Unique(Folder, DisplayName(Source));
					CopyUri(Source, Copy);
					Paths.put(Copy.getAbsolutePath());
				} catch (Exception Error) {
					Owner.runOnUiThread(() -> Toast.makeText(Owner, "Couldn't read a picked file", Toast.LENGTH_SHORT).show());
				}
			}

			Answer(Id, Paths.length() > 0 ? Paths.toString() : null);
		}, "pick-copy");
		Worker.start();
	}

	private void Answer(String Id, String PathsJson) {
		Owner.RunScript("window.StarfetchPicked && StarfetchPicked(" + org.json.JSONObject.quote(Id) + "," + org.json.JSONObject.quote(PathsJson == null ? "null" : PathsJson) + ")");
	}

	// --> Opening and scanning <--
	@JavascriptInterface
	public void open(String Path) {
		File Target = new File(Path);
		if (Target.isDirectory()) {
			// --> Note: Android has no "open this folder" screen everyone shares, so the Downloads app stands in
			Launch(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
			return;
		}

		MediaScannerConnection.scanFile(Owner, new String[] { Path }, null, (Scanned, Link) -> {
			if (Link == null) {
				Owner.runOnUiThread(() -> Toast.makeText(Owner, "Saved to " + Path, Toast.LENGTH_LONG).show());
				return;
			}

			Intent Viewer = new Intent(Intent.ACTION_VIEW);
			Viewer.setDataAndType(Link, MimeOf(Path));
			Viewer.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
			Launch(Viewer);
		});
	}

	@JavascriptInterface
	public void scan(String Path) {
		// --> Note: lets the gallery and file apps see new downloads right away
		MediaScannerConnection.scanFile(Owner, new String[] { Path }, null, null);
	}

	// --> Signing in <--
	@JavascriptInterface
	public void signIn(String Kind, String Name, String Url, String HostsJson, String NeedsJson) {
		Owner.runOnUiThread(() -> Owner.StartSignIn(Kind, Name, Url, HostsJson, NeedsJson));
	}

	@JavascriptInterface
	public void signOut(String HostsJson) {
		Owner.runOnUiThread(() -> {
			try {
				SignInActivity.Forget(new JSONArray(HostsJson));
			} catch (Exception Error) {
				// --> Note: nothing to forget
			}
		});
	}

	// --> Downloads that keep going in the background <--
	@JavascriptInterface
	public void keepDownloading() {
		Owner.runOnUiThread(() -> DownloadService.Keep(Owner));
	}

	// --> Updates <--
	@JavascriptInterface
	public void checkUpdate() {
		Owner.runOnUiThread(() -> Updater.Check(Owner, true));
	}

	// --> Small helpers the page asks for <--
	@JavascriptInterface
	public void restart() {
		Owner.runOnUiThread(Owner::Restart);
	}

	@JavascriptInterface
	public String readClipboard() {
		ClipboardManager Board = (ClipboardManager) Owner.getSystemService(Context.CLIPBOARD_SERVICE);
		if (Board == null || !Board.hasPrimaryClip()) return "";

		ClipData Clip = Board.getPrimaryClip();
		if (Clip == null || Clip.getItemCount() == 0) return "";

		CharSequence Text = Clip.getItemAt(0).coerceToText(Owner);
		return Text == null ? "" : Text.toString();
	}

	@JavascriptInterface
	public boolean setFullscreen(boolean On) {
		Owner.runOnUiThread(() -> Owner.SetFullscreen(On));
		return On;
	}

	// --> Helpers <--
	private void Launch(Intent Target) {
		Owner.runOnUiThread(() -> {
			try {
				Owner.startActivity(Target);
			} catch (Exception Error) {
				Toast.makeText(Owner, "No app on this phone can open that", Toast.LENGTH_SHORT).show();
			}
		});
	}

	private String[] MimeTypes(String ExtensionsJson) {
		Set<String> Types = new LinkedHashSet<>();
		try {
			JSONArray Extensions = new JSONArray(ExtensionsJson == null ? "[]" : ExtensionsJson);
			for (int Index = 0; Index < Extensions.length(); Index++) {
				String Extension = Extensions.getString(Index).toLowerCase(Locale.ROOT).replace(".", "").replace("*", "");
				if (Extension.isEmpty()) continue;

				String Type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(Extension);
				if (Type == null && Extension.equals("webp")) Type = "image/webp";
				if (Type == null && Extension.equals("mkv")) Type = "video/x-matroska";
				if (Type == null && Extension.equals("opus")) Type = "audio/ogg";
				if (Type == null) return new String[0];

				Types.add(Type);
			}
		} catch (Exception Error) {
			return new String[0];
		}

		return Types.toArray(new String[0]);
	}

	private static String MimeOf(String Path) {
		int Dot = Path.lastIndexOf('.');
		String Type = Dot < 0 ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(Path.substring(Dot + 1).toLowerCase(Locale.ROOT));
		return Type == null ? "*/*" : Type;
	}

	private String DisplayName(Uri Source) {
		String Name = null;
		try (Cursor Row = Owner.getContentResolver().query(Source, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
			if (Row != null && Row.moveToFirst()) Name = Row.getString(0);
		} catch (Exception Error) {
			Name = null;
		}

		if (Name == null || Name.trim().isEmpty()) Name = "file";
		return Name.replaceAll("[\\\\/:*?\"<>|]", "_");
	}

	private static File Unique(File Folder, String Name) {
		File Target = new File(Folder, Name);
		int Dot = Name.lastIndexOf('.');
		String Stem = Dot > 0 ? Name.substring(0, Dot) : Name;
		String Extension = Dot > 0 ? Name.substring(Dot) : "";
		for (int Count = 2; Target.exists(); Count++) Target = new File(Folder, Stem + " (" + Count + ")" + Extension);
		return Target;
	}

	private void CopyUri(Uri Source, File Target) throws Exception {
		ContentResolver Resolver = Owner.getContentResolver();
		byte[] Buffer = new byte[1 << 16];
		try (InputStream In = Resolver.openInputStream(Source); OutputStream Out = new FileOutputStream(Target)) {
			if (In == null) throw new IllegalStateException("No data");

			int Count;
			while ((Count = In.read(Buffer)) > 0) Out.write(Buffer, 0, Count);
		}
	}
}
