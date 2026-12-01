package com.starfetch.app.music;

// --> Imports <--
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;

import com.starfetch.app.R;

public class PlayerService extends Service {
	// --> Config <--
	private static final String Channel = "playback";
	private static final int NotificationId = 7;
	private static final String Previous = "com.starfetch.music.PREVIOUS";
	private static final String Toggle = "com.starfetch.music.TOGGLE";
	private static final String Next = "com.starfetch.music.NEXT";
	private static final String Close = "com.starfetch.music.CLOSE";

	// --> State <--
	private static boolean Running;

	// --> Starting and updating <--
	public static void Update(Context Where) {
		Player Music = Player.Get(Where);
		if (Music.Current() == null && !Running) return;
		if (!Running && !Music.IsPlaying()) return;

		Intent Start = new Intent(Where, PlayerService.class);
		try {
			if (Running) Where.startService(Start);
			else Where.startForegroundService(Start);
		} catch (Exception Error) {
			// --> Note: Android sometimes refuses to start it from the background; the next tap in the app starts it
		}
	}

	@Override
	public void onCreate() {
		super.onCreate();
		Running = true;
		NotificationManager Manager = getSystemService(NotificationManager.class);
		NotificationChannel Playback = new NotificationChannel(Channel, "Now playing", NotificationManager.IMPORTANCE_LOW);
		Playback.setShowBadge(false);
		Manager.createNotificationChannel(Playback);
	}

	@Override
	public int onStartCommand(Intent What, int Flags, int Id) {
		Player Music = Player.Get(this);
		String Action = What == null ? null : What.getAction();
		if (Previous.equals(Action)) Music.Previous();
		if (Toggle.equals(Action)) Music.Toggle();
		if (Next.equals(Action)) Music.Next();
		if (Close.equals(Action) || Music.Current() == null) {
			// --> Note: marked stopped first, so pausing doesn't start this service again
			Running = false;
			Music.Pause();
			Shutdown();
			return START_NOT_STICKY;
		}

		Notification Card = MakeCard(Music);
		if (Build.VERSION.SDK_INT >= 29) startForeground(NotificationId, Card, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
		else startForeground(NotificationId, Card);
		return START_NOT_STICKY;
	}

	@Override
	public void onTaskRemoved(Intent Root) {
		// --> Note: swiping the app away keeps music playing, but a paused player just goes away
		if (!Player.Get(this).IsPlaying()) {
			Running = false;
			Shutdown();
		}

		super.onTaskRemoved(Root);
	}

	@Override
	public void onDestroy() {
		Running = false;
		super.onDestroy();
	}

	@Override
	public IBinder onBind(Intent What) {
		return null;
	}

	private void Shutdown() {
		Running = false;
		stopForeground(STOP_FOREGROUND_REMOVE);
		stopSelf();
	}

	// --> The notification <--
	private Notification MakeCard(Player Music) {
		Song Item = Music.Current();
		Intent Open = new Intent(this, MusicActivity.class);
		Open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
		Notification.Builder Card = new Notification.Builder(this, Channel)
				.setSmallIcon(R.drawable.ic_note)
				.setContentTitle(Item.Title)
				.setContentText(Item.Artist + " · " + Item.Album)
				.setLargeIcon(Music.CurrentArt)
				.setContentIntent(PendingIntent.getActivity(this, 0, Open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
				.setDeleteIntent(Action(Close, 4))
				.setVisibility(Notification.VISIBILITY_PUBLIC)
				.setOnlyAlertOnce(true)
				.setShowWhen(false)
				.setOngoing(Music.IsPlaying())
				.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_prev), "Previous", Action(Previous, 1)).build())
				.addAction(new Notification.Action.Builder(Icon.createWithResource(this, Music.IsPlaying() ? R.drawable.ic_pause : R.drawable.ic_play), Music.IsPlaying() ? "Pause" : "Play", Action(Toggle, 2)).build())
				.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_next), "Next", Action(Next, 3)).build())
				.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_close), "Close", Action(Close, 4)).build())
				.setStyle(new Notification.MediaStyle().setMediaSession(Music.Session.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
		return Card.build();
	}

	private PendingIntent Action(String Name, int Code) {
		Intent Command = new Intent(this, PlayerService.class);
		Command.setAction(Name);
		return PendingIntent.getService(this, Code, Command, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
	}
}
