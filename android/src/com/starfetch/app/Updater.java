package com.starfetch.app;

// --> Imports <--
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class Updater {
	// --> Config <--
	// --> Note: the same file the desktop app reads; its "Android" part names the newest APK
	private static final String Feed = "https://raw.githubusercontent.com/edwinthemimic/Starfetch/updates/latest.json";
	private static final long Every = 6L * 3600 * 1000;
	private static final String Home = "https://raw.githubusercontent.com/edwinthemimic/Starfetch/";
	// --> Note: the address before Starfetch moved on GitHub, which still forwards there
	private static final String OldHome = "https://raw.githubusercontent.com/acecriticemail-ai/Starfetch/";

	// --> State <--
	private static volatile boolean Busy;
	private static final Handler Main = new Handler(Looper.getMainLooper());

	// --> Checking <--
	public static void Check(Activity Owner, boolean Manual) {
		// --> Note: runs when Starfetch or Starfetch Music opens (at most every few hours), or right away from "Check now"
		SharedPreferences Saved = Owner.getSharedPreferences("updater", Context.MODE_PRIVATE);
		long Now = System.currentTimeMillis();
		File Ready = new File(Owner.getCacheDir(), "update.apk");
		boolean Waiting = Ready.isFile() && Saved.getInt("ReadyCode", 0) > CurrentCode(Owner);
		if (Busy || (!Manual && !Waiting && Now - Saved.getLong("Checked", 0) < Every)) return;

		Busy = true;
		Saved.edit().putLong("Checked", Now).apply();
		Context App = Owner.getApplicationContext();
		new Thread(() -> {
			try {
				JSONObject Android = new JSONObject(new String(Fetch(Feed + "?t=" + Now), StandardCharsets.UTF_8)).optJSONObject("Android");
				int Code = Android == null ? 0 : Android.optInt("VersionCode", 0);
				String Name = Android == null ? "" : Android.optString("VersionName", "");
				if (Code <= CurrentCode(App)) {
					Ready.delete();
					if (Manual) Say(App, "You're on the newest Starfetch (" + CurrentName(App) + ").");
					return;
				}

				// --> Note: only downloads from Starfetch's own repository; Android itself then refuses any APK not signed with Starfetch's key
				String Link = Android.optString("Url", "");
				if (!Link.startsWith(Home) && !Link.startsWith(OldHome)) throw new IllegalStateException("the update link doesn't point at Starfetch's GitHub");
				String Wanted = Android.optString("Sha256", "").toLowerCase();
				if (!(Ready.isFile() && Wanted.equals(Sha256(Ready)))) {
					if (Manual) Say(App, "Downloading Starfetch " + Name + "…");
					File Part = new File(App.getCacheDir(), "update.part");
					Download(Android.getString("Url"), Part);
					if (!Wanted.isEmpty() && !Wanted.equals(Sha256(Part))) {
						Part.delete();
						throw new IllegalStateException("the download was damaged");
					}

					Ready.delete();
					Part.renameTo(Ready);
				}

				Saved.edit().putInt("ReadyCode", Code).putString("ReadyName", Name).apply();
				Main.post(() -> Install(Owner, Ready, Name, Manual));
			} catch (Exception Error) {
				if (Manual) Say(App, "Couldn't check for updates: " + Error.getMessage());
			} finally {
				Busy = false;
			}
		}, "updater").start();
	}

	// --> Looking without installing <--
	public interface Answer {
		void Got(int Code, String Name, String Problem);
	}

	public static void Latest(Answer Then) {
		// --> Note: for the Settings page: reads the newest version on GitHub and hands it back on the main thread
		new Thread(() -> {
			try {
				JSONObject Android = new JSONObject(new String(Fetch(Feed + "?t=" + System.currentTimeMillis()), StandardCharsets.UTF_8)).optJSONObject("Android");
				int Code = Android == null ? 0 : Android.optInt("VersionCode", 0);
				String Name = Android == null ? "" : Android.optString("VersionName", "");
				Main.post(() -> Then.Got(Code, Name, null));
			} catch (Exception Error) {
				String Problem = Error.getMessage() == null ? "No connection" : Error.getMessage();
				Main.post(() -> Then.Got(0, "", Problem));
			}
		}, "latest").start();
	}

	// --> Installing <--
	private static void Install(Activity Owner, File Apk, String Name, boolean Manual) {
		if (Owner.isFinishing()) return;

		// --> Note: never cuts off music or a music download; it waits for the next time the app opens
		if (!Manual && (com.starfetch.app.music.Player.Get(Owner).IsPlaying() || com.starfetch.app.music.Downloads.Busy())) return;

		if (!Owner.getPackageManager().canRequestPackageInstalls()) {
			new AlertDialog.Builder(Owner, android.R.style.Theme_DeviceDefault_Dialog_Alert)
					.setTitle("Starfetch " + Name + " is ready")
					.setMessage("To update itself, Starfetch needs permission to install apps. Tap Allow, turn on \"Allow from this source\", then come back to Starfetch and it finishes the update.")
					.setPositiveButton("Allow", (Dialog, Which) -> {
						try {
							Owner.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + Owner.getPackageName())));
						} catch (Exception Error) {
							Say(Owner, "Open Settings → Apps → Starfetch → Install unknown apps, and turn it on.");
						}
					})
					.setNegativeButton("Later", null)
					.show();
			return;
		}

		Context App = Owner.getApplicationContext();
		new Thread(() -> {
			try {
				PackageInstaller Installer = App.getPackageManager().getPackageInstaller();
				PackageInstaller.SessionParams Params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
				Params.setAppPackageName(App.getPackageName());
				// --> Note: on Android 12+, once Starfetch has installed itself one time, later updates need no tap at all
				if (Build.VERSION.SDK_INT >= 31) Params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
				int Id = Installer.createSession(Params);
				try (PackageInstaller.Session Session = Installer.openSession(Id)) {
					try (InputStream In = new FileInputStream(Apk); OutputStream Out = Session.openWrite("base.apk", 0, Apk.length())) {
						byte[] Buffer = new byte[1 << 16];
						int Count;
						while ((Count = In.read(Buffer)) > 0) Out.write(Buffer, 0, Count);
						Session.fsync(Out);
					}

					Intent Answer = new Intent(App, UpdateReceiver.class);
					int Flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
					Session.commit(PendingIntent.getBroadcast(App, Id, Answer, Flags).getIntentSender());
				}
			} catch (Exception Error) {
				Say(App, "Couldn't install the update: " + Error.getMessage());
			}
		}, "installer").start();
	}

	// --> Helpers <--
	public static int CurrentCode(Context Where) {
		try {
			return Where.getPackageManager().getPackageInfo(Where.getPackageName(), 0).versionCode;
		} catch (Exception Error) {
			return 0;
		}
	}

	public static String CurrentName(Context Where) {
		try {
			return Where.getPackageManager().getPackageInfo(Where.getPackageName(), 0).versionName;
		} catch (Exception Error) {
			return "";
		}
	}

	static void Say(Context Where, String Text) {
		Main.post(() -> Toast.makeText(Where.getApplicationContext(), Text, Toast.LENGTH_LONG).show());
	}

	private static HttpURLConnection Open(String Address) throws Exception {
		HttpURLConnection Link = (HttpURLConnection) new URL(Address).openConnection();
		Link.setConnectTimeout(15000);
		Link.setReadTimeout(60000);
		Link.setRequestProperty("User-Agent", "Starfetch-Android");
		Link.setRequestProperty("Cache-Control", "no-cache");
		if (Link.getResponseCode() >= 400) throw new IllegalStateException("GitHub answered " + Link.getResponseCode());
		return Link;
	}

	private static byte[] Fetch(String Address) throws Exception {
		try (InputStream In = Open(Address).getInputStream()) {
			ByteArrayOutputStream Out = new ByteArrayOutputStream();
			byte[] Buffer = new byte[8192];
			int Count;
			while ((Count = In.read(Buffer)) > 0) Out.write(Buffer, 0, Count);
			return Out.toByteArray();
		}
	}

	private static void Download(String Address, File Target) throws Exception {
		try (InputStream In = Open(Address).getInputStream(); OutputStream Out = new FileOutputStream(Target)) {
			byte[] Buffer = new byte[1 << 16];
			int Count;
			while ((Count = In.read(Buffer)) > 0) Out.write(Buffer, 0, Count);
		}
	}

	private static String Sha256(File Source) {
		try (InputStream In = new FileInputStream(Source)) {
			MessageDigest Digest = MessageDigest.getInstance("SHA-256");
			byte[] Buffer = new byte[1 << 16];
			int Count;
			while ((Count = In.read(Buffer)) > 0) Digest.update(Buffer, 0, Count);
			StringBuilder Hex = new StringBuilder();
			for (byte Each : Digest.digest()) Hex.append(String.format("%02x", Each));
			return Hex.toString();
		} catch (Exception Error) {
			return "";
		}
	}
}
