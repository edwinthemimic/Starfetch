package com.starfetch.app;

// --> Imports <--
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.IBinder;

import com.starfetch.app.music.Downloads;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class DownloadService extends Service {
	// --> Note: keeps Starfetch running while anything is downloading, so closing or swiping the app away doesn't stop a playlist halfway

	// --> Config <--
	private static final String Channel = "downloads";
	private static final int NotificationId = 9;
	private static final int Every = 2000;

	// --> State <--
	public static volatile boolean Running;
	private volatile boolean Stopping;
	private volatile boolean Watching;
	private int IdleChecks;

	// --> Starting <--
	public static void Keep(Context Where) {
		// --> Note: called when a download is added, while the app is on screen, which is when Android allows starting this
		if (Running) return;

		try {
			Where.startForegroundService(new Intent(Where, DownloadService.class));
		} catch (Exception Error) {
			// --> Note: Android refused (app already in the background); downloads still run while the app is open
		}
	}

	@Override
	public void onCreate() {
		super.onCreate();
		Running = true;
		NotificationManager Manager = getSystemService(NotificationManager.class);
		NotificationChannel Progress = new NotificationChannel(Channel, "Downloads", NotificationManager.IMPORTANCE_LOW);
		Progress.setShowBadge(false);
		Manager.createNotificationChannel(Progress);
	}

	@Override
	public int onStartCommand(Intent What, int Flags, int Id) {
		Notification Card = Card("Starting downloads…", null, -1);
		if (Build.VERSION.SDK_INT >= 29) startForeground(NotificationId, Card, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
		else startForeground(NotificationId, Card);
		if (!Watching) {
			Watching = true;
			Stopping = false;
			new Thread(this::Watch, "download-watch").start();
		}

		return START_NOT_STICKY;
	}

	public void onTimeout(int Id, int Type) {
		// --> Note: Android 15 limits this kind of service to a few hours a day; when it says stop, stop cleanly
		Finish();
	}

	@Override
	public void onDestroy() {
		Running = false;
		Stopping = true;
		super.onDestroy();
	}

	@Override
	public IBinder onBind(Intent What) {
		return null;
	}

	// --> Watching the downloads <--
	private void Watch() {
		IdleChecks = 1;
		while (!Stopping) {
			int Active = 0;
			String Title = null;
			double Percent = -1;
			try {
				if (Engine.Alive()) {
					JSONObject State = (JSONObject) Call("PhoneBusy");
					Active += State.optInt("Active");
					Title = State.isNull("Title") ? null : State.optString("Title");
					Percent = State.isNull("Percent") ? -1 : State.optDouble("Percent", -1);
					JSONArray Saved = State.optJSONArray("Saved");
					if (Saved != null && Saved.length() > 0) {
						// --> Note: finished files go into the gallery and music lists right away, even with the app closed
						String[] Paths = new String[Saved.length()];
						for (int Index = 0; Index < Paths.length; Index++) Paths[Index] = Saved.getString(Index);
						MediaScannerConnection.scanFile(this, Paths, null, null);
					}
				}
			} catch (Exception Error) {
				// --> Note: the engine is busy or restarting; check again next time
			}

			if (Downloads.Busy()) {
				for (Downloads.Job Item : Downloads.Jobs) {
					if (!Item.Active()) continue;

					Active++;
					if (Title == null) {
						Title = Item.Title;
						Percent = Item.Percent;
					}
				}
			}

			if (Active == 0) {
				// --> Note: waits a few rounds before stopping, since a playlist briefly looks idle between songs
				IdleChecks++;
				if (IdleChecks > 4) {
					Watching = false;
					Finish();
					return;
				}
			} else {
				IdleChecks = 1;
				String Head = Active == 1 ? "Downloading 1 item" : "Downloading " + Active + " items";
				getSystemService(NotificationManager.class).notify(NotificationId, Card(Head, Title, Percent));
			}

			try {
				Thread.sleep(Every);
			} catch (InterruptedException Error) {
				break;
			}
		}

		Watching = false;
	}

	private void Finish() {
		Stopping = true;
		Running = false;
		stopForeground(STOP_FOREGROUND_REMOVE);
		stopSelf();
	}

	private Notification Card(String Title, String Text, double Percent) {
		Intent Open = new Intent(this, MainActivity.class);
		Open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
		Notification.Builder Card = new Notification.Builder(this, Channel)
				.setSmallIcon(R.drawable.ic_download)
				.setContentTitle(Title)
				.setContentIntent(PendingIntent.getActivity(this, 1, Open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
				.setOnlyAlertOnce(true)
				.setOngoing(true)
				.setShowWhen(false);
		if (Text != null && !Text.isEmpty() && !Text.equals("null")) Card.setContentText(Text);
		if (Percent >= 0) Card.setProgress(100, (int) Math.round(Percent), false);
		else Card.setProgress(0, 0, true);
		return Card.build();
	}

	// --> Talking to the engine <--
	private static Object Call(String Name) throws Exception {
		HttpURLConnection Link = (HttpURLConnection) new URL("http://127.0.0.1:" + Engine.Port + "/call/" + Name).openConnection();
		Link.setRequestMethod("POST");
		Link.setDoOutput(true);
		Link.setConnectTimeout(3000);
		Link.setReadTimeout(10000);
		Link.setRequestProperty("Content-Type", "application/json");
		Link.setRequestProperty("X-Token", Engine.Token);
		try (OutputStream Out = Link.getOutputStream()) {
			Out.write("[]".getBytes(StandardCharsets.UTF_8));
		}

		try (InputStream In = Link.getInputStream()) {
			ByteArrayOutputStream Body = new ByteArrayOutputStream();
			byte[] Buffer = new byte[8192];
			int Count;
			while ((Count = In.read(Buffer)) > 0) Body.write(Buffer, 0, Count);
			return new JSONObject(Body.toString("UTF-8")).get("Result");
		}
	}
}
