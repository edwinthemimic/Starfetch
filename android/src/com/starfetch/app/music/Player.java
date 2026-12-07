package com.starfetch.app.music;

// --> Imports <--
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class Player {
	// --> Config <--
	public static final int RepeatOff = 0;
	public static final int RepeatAll = 1;
	public static final int RepeatOne = 2;
	private static final int ArtSize = 512;

	// --> Types <--
	public interface Listener {
		void Changed();
	}

	static final class NoisyReceiver extends BroadcastReceiver {
		@Override
		public void onReceive(Context Where, Intent What) {
			// --> Note: headphones unplugged or Bluetooth dropped, so pause instead of blasting the speaker
			if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(What.getAction()) && Instance != null) Instance.Pause();
		}
	}

	static final class SessionCallback extends MediaSession.Callback {
		// --> Note: a static class holding the player, since inner classes give this dexer trouble
		private final Player Owner;

		SessionCallback(Player Owner) {
			this.Owner = Owner;
		}

		@Override
		public void onPlay() {
			Owner.Play();
		}

		@Override
		public void onPause() {
			Owner.Pause();
		}

		@Override
		public void onSkipToNext() {
			Owner.Next();
		}

		@Override
		public void onSkipToPrevious() {
			Owner.Previous();
		}

		@Override
		public void onSeekTo(long Position) {
			Owner.SeekTo((int) Position);
		}

		@Override
		public void onStop() {
			Owner.Pause();
		}
	}

	// --> State <--
	private static Player Instance;
	private final Context App;
	private final Handler Main = new Handler(Looper.getMainLooper());
	private final List<Listener> Listeners = new CopyOnWriteArrayList<>();
	private final AudioManager Audio;
	private final AudioFocusRequest Focus;
	private final NoisyReceiver Noisy = new NoisyReceiver();
	private final SharedPreferences Saved;
	public final MediaSession Session;
	private MediaPlayer Engine;
	private List<Song> Queue = new ArrayList<>();
	private List<Song> Original = new ArrayList<>();
	private int Index = -1;
	private boolean Prepared;
	private boolean Playing;
	private boolean WantPlay;
	private boolean ResumeOnFocus;
	private boolean NoisyRegistered;
	private boolean Restored;
	private int PendingSeek;
	private int Failures;
	public int Heading = 1;
	public String SourceKind = "";
	public String SourceName = "";
	public String SourceKey = "";
	public boolean Shuffle;
	public int Repeat = RepeatOff;
	public Bitmap CurrentArt;

	private Player(Context Where) {
		App = Where.getApplicationContext();
		Audio = (AudioManager) App.getSystemService(Context.AUDIO_SERVICE);
		Saved = App.getSharedPreferences("player", Context.MODE_PRIVATE);
		AudioAttributes Kind = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
		Focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(Kind).setOnAudioFocusChangeListener(this::FocusChanged, Main).build();
		Session = new MediaSession(App, "StarfetchMusic");
		Session.setCallback(new SessionCallback(this), Main);
		Shuffle = Saved.getBoolean("Shuffle", false);
		CrossfadeMs = Saved.getInt("Crossfade", 5000);
		Gapless = Saved.getBoolean("Gapless", true);
		SoftPause = Saved.getBoolean("SoftPause", true);
		RestartFirst = Saved.getBoolean("RestartFirst", false);
		SourceKind = Saved.getString("SourceKind", "");
		SourceName = Saved.getString("SourceName", "");
		SourceKey = Saved.getString("SourceKey", "");
		Repeat = Saved.getInt("Repeat", RepeatOff);
	}

	public static synchronized Player Get(Context Where) {
		if (Instance == null) Instance = new Player(Where);
		return Instance;
	}

	// --> Listeners <--
	public void Listen(Listener Who) {
		Listeners.add(Who);
	}

	public void Unlisten(Listener Who) {
		Listeners.remove(Who);
	}

	private void Notify() {
		for (Listener Who : Listeners) Who.Changed();
		PlayerService.Update(App);
	}

	// --> Reading state <--
	public Song Current() {
		return Index >= 0 && Index < Queue.size() ? Queue.get(Index) : null;
	}

	public boolean IsPlaying() {
		return Playing;
	}

	public List<Song> Queue() {
		return Collections.unmodifiableList(Queue);
	}

	public int Index() {
		return Index;
	}

	public int Position() {
		if (Engine != null && Prepared) {
			try {
				return Engine.getCurrentPosition();
			} catch (Exception Error) {
				return PendingSeek;
			}
		}

		return PendingSeek;
	}

	public int Duration() {
		Song Item = Current();
		if (Engine != null && Prepared) {
			try {
				return Engine.getDuration();
			} catch (Exception Error) {
				return Item == null ? 0 : (int) Item.Duration;
			}
		}

		return Item == null ? 0 : (int) Item.Duration;
	}

	// --> Starting playback <--
	public void PlayFrom(List<Song> Songs, int Start, boolean Shuffled, String Kind, String Name, String Key) {
		// --> Note: remembers where the music came from, for "Playing from" and the Home screen's Jump back in
		SourceKind = Kind;
		SourceName = Name;
		SourceKey = Key;
		Saved.edit().putString("SourceKind", Kind).putString("SourceName", Name).putString("SourceKey", Key).apply();
		if (!Kind.equals("Songs")) Remember(Kind, Name, Key);
		PlayList(Songs, Start, Shuffled);
	}

	public List<String[]> Recent() {
		List<String[]> Result = new ArrayList<>();
		try {
			JSONArray Items = new JSONArray(Saved.getString("Recent", "[]"));
			for (int Index = 0; Index < Items.length(); Index++) {
				JSONArray Item = Items.getJSONArray(Index);
				Result.add(new String[] { Item.getString(0), Item.getString(1), Item.getString(2) });
			}
		} catch (Exception Error) {
			// --> Note: nothing remembered yet
		}

		return Result;
	}

	private void Remember(String Kind, String Name, String Key) {
		List<String[]> Items = Recent();
		JSONArray Next = new JSONArray();
		Next.put(new JSONArray().put(Kind).put(Name).put(Key));
		for (String[] Item : Items) {
			if (Next.length() >= 12) break;
			if (!(Item[0].equals(Kind) && Item[2].equals(Key))) Next.put(new JSONArray().put(Item[0]).put(Item[1]).put(Item[2]));
		}

		Saved.edit().putString("Recent", Next.toString()).apply();
	}

	public void PlayList(List<Song> Songs, int Start, boolean Shuffled) {
		if (Songs.isEmpty()) return;

		Original = new ArrayList<>(Songs);
		Queue = new ArrayList<>(Songs);
		Index = Math.max(0, Math.min(Start, Queue.size() - 1));
		Heading = 1;
		if (Shuffled) {
			// --> Note: the Shuffle button starts on a random song; tapping a song with shuffle on starts on that song
			Shuffle = true;
			Saved.edit().putBoolean("Shuffle", true).apply();
			ShuffleKeepingCurrent(true);
		} else if (Shuffle) {
			ShuffleKeepingCurrent(false);
		}

		Load(true, 0);
	}

	public void PlayNext(List<Song> Songs) {
		if (Current() == null) {
			PlayList(Songs, 0, false);
			return;
		}

		Queue.addAll(Index + 1, Songs);
		Original.addAll(Songs);
		SaveQueue();
		Notify();
	}

	public void AddToQueue(List<Song> Songs) {
		if (Current() == null) {
			PlayList(Songs, 0, false);
			return;
		}

		Queue.addAll(Songs);
		Original.addAll(Songs);
		SaveQueue();
		Notify();
	}

	public void PlayAlone(Song Item, String Kind, String Name) {
		// --> Note: plays one song on its own (a fresh remix) without adding it to Jump back in
		SourceKind = Kind;
		SourceName = Name;
		SourceKey = "";
		Saved.edit().putString("SourceKind", Kind).putString("SourceName", Name).putString("SourceKey", "").apply();
		List<Song> One = new ArrayList<>();
		One.add(Item);
		PlayList(One, 0, false);
	}

	public void Jump(int Target) {
		if (Target < 0 || Target >= Queue.size()) return;

		Heading = Target >= Index ? 1 : -1;
		Index = Target;
		Load(true, 0);
	}

	// --> Transition settings <--
	public int CrossfadeMs;
	public boolean Gapless;
	public boolean SoftPause;
	public boolean RestartFirst;

	public void SetRestartFirst(boolean On) {
		RestartFirst = On;
		Saved.edit().putBoolean("RestartFirst", On).apply();
	}

	public void SetCrossfade(int Seconds) {
		CrossfadeMs = Math.max(0, Math.min(12, Seconds)) * 1000;
		Saved.edit().putInt("Crossfade", CrossfadeMs).apply();
		DropComing();
		Notify();
	}

	public void SetGapless(boolean On) {
		Gapless = On;
		Saved.edit().putBoolean("Gapless", On).apply();
		DropComing();
		Notify();
	}

	public void SetSoftPause(boolean On) {
		SoftPause = On;
		Saved.edit().putBoolean("SoftPause", On).apply();
		Notify();
	}

	// --> Controls <--
	public void Toggle() {
		if (Playing) Pause();
		else Play();
	}

	public void Play() {
		if (Current() == null) return;
		if (Audio.requestAudioFocus(Focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;

		WantPlay = true;
		if (Engine == null || !Prepared) {
			Load(true, PendingSeek);
			return;
		}

		// --> Note: with soft pause on, the sound rises over a quarter second instead of snapping in
		boolean Running = IsEngineRunning();
		PauseLevel = SoftPause ? (Running ? PauseLevel : 0f) : 1f;
		RampTarget = 1f;
		Ramping = SoftPause;
		ApplyVolumes();
		if (!Running) Engine.start();
		Playing = true;
		Noisy(true);
		KeepMixing();
		Publish();
	}

	public void Pause() {
		WantPlay = false;
		ReleaseLeaving();
		if (Engine != null && Prepared && Playing) {
			if (SoftPause) {
				// --> Note: fades out over a fifth of a second, then actually pauses
				RampTarget = 0f;
				Ramping = true;
				KeepMixing();
			} else {
				Engine.pause();
			}

			PendingSeek = Position();
		}

		Playing = false;
		Noisy(false);
		SavePosition();
		Publish();
	}

	public void Next() {
		if (Queue.isEmpty()) return;

		Heading = 1;
		Failures = 0;
		if (Index + 1 < Queue.size()) {
			Index++;
		} else if (Repeat == RepeatAll) {
			Index = 0;
		} else {
			// --> Note: Next on the last song goes back to the first one, paused, instead of doing nothing
			Index = 0;
			Load(false, 0);
			return;
		}

		Load(WantPlay || Playing, 0);
	}

	public void Previous() {
		if (Queue.isEmpty()) return;

		// --> Note: Previous goes to the song before; only with "Previous restarts the song first" on does it rewind a song that's past 3 seconds
		if (RestartFirst && Position() > 3000 || Index == 0 && Repeat != RepeatAll) {
			SeekTo(0);
			return;
		}

		Heading = -1;
		Failures = 0;
		Index = Index > 0 ? Index - 1 : Queue.size() - 1;
		Load(WantPlay || Playing, 0);
	}

	public void SeekTo(int Millis) {
		ReleaseLeaving();
		PendingSeek = Math.max(0, Millis);
		if (Engine != null && Prepared) Engine.seekTo(PendingSeek);
		Publish();
	}

	public void SetShuffle(boolean On) {
		if (On == Shuffle) return;

		Shuffle = On;
		Song Playing = Current();
		if (On) {
			// --> Note: songs already played stay behind the current one, so Previous still goes back to what you heard
			Song Now = Current();
			List<Song> Heard = Index > 0 ? new ArrayList<>(Queue.subList(0, Index)) : new ArrayList<>();
			List<Song> Rest = new ArrayList<>(Queue.subList(Math.max(0, Index), Queue.size()));
			if (Now != null) Rest.remove(Now);
			Collections.shuffle(Rest);
			Queue = new ArrayList<>(Heard);
			if (Now != null) Queue.add(Now);
			Queue.addAll(Rest);
			Index = Now == null ? 0 : Heard.size();
		} else if (Playing != null) {
			Queue = new ArrayList<>(Original);
			Index = Math.max(0, Queue.indexOf(Playing));
		}

		Saved.edit().putBoolean("Shuffle", Shuffle).apply();
		SaveQueue();
		Notify();
	}

	public void CycleRepeat() {
		Repeat = (Repeat + 1) % 3;
		Saved.edit().putInt("Repeat", Repeat).apply();
		Notify();
	}

	private void ShuffleKeepingCurrent(boolean RandomStart) {
		Song Keep = RandomStart ? null : Current();
		List<Song> Rest = new ArrayList<>(Queue);
		if (Keep != null) Rest.remove(Keep);
		Collections.shuffle(Rest);
		if (Keep != null) Rest.add(0, Keep);
		Queue = Rest;
		Index = 0;
	}

	private int NextIndex() {
		if (Queue.isEmpty() || Repeat == RepeatOne) return -1;
		if (Index + 1 < Queue.size()) return Index + 1;
		return Repeat == RepeatAll ? 0 : -1;
	}

	// --> The media players <--
	private MediaPlayer Make() {
		MediaPlayer Fresh = new MediaPlayer();
		Fresh.setWakeMode(App, PowerManager.PARTIAL_WAKE_LOCK);
		Fresh.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
		Fresh.setOnCompletionListener(this::Finished);
		Fresh.setOnErrorListener((Broken, What, Extra) -> Failed(Broken));
		return Fresh;
	}

	private void Load(boolean Start, int Seek) {
		Song Item = Current();
		if (Item == null) return;

		DropComing();
		ReleaseLeaving();
		Release();
		WantPlay = Start;
		PendingSeek = Seek;
		Prepared = false;
		Playing = false;
		EngineLevel = 1f;
		PauseLevel = 1f;
		Ramping = false;
		java.io.File Converted = null;
		if (Transcode.Needs(Item)) {
			Converted = Transcode.Cached(App, Item);
			if (Converted == null) {
				// --> Note: an AIFF song is converted first (a second or two), then this runs again and plays it
				Transcode.Prepare(App, Item, Ready -> {
					if (!Same(Current(), Item)) return;
					if (Ready != null) Load(WantPlay, PendingSeek);
					else SkipBroken();
				});
				LoadArt(Item);
				SaveQueue();
				Publish();
				return;
			}
		}

		Engine = Make();
		Engine.setOnPreparedListener(this::Ready);
		try {
			if (Converted != null) Engine.setDataSource(Converted.getAbsolutePath());
			else Engine.setDataSource(App, Item.Link);
			Engine.prepareAsync();
		} catch (Exception Error) {
			Failed(Engine);
		}

		LoadArt(Item);
		SaveQueue();
		Publish();
	}

	private void SkipBroken() {
		// --> Note: a song that can't be played (or converted) is skipped, like a missing file
		Failures++;
		Playing = false;
		int Target = Index + Heading;
		if (Failures < Math.min(5, Queue.size()) && Target >= 0 && Target < Queue.size()) {
			Index = Target;
			Load(WantPlay, 0);
		} else {
			Failures = 0;
			Publish();
		}
	}

	private static boolean Same(Song A, Song B) {
		// --> Note: songs are compared by file, since a library refresh swaps in fresh copies of the same songs
		return A != null && B != null && A.Path.equals(B.Path);
	}

	private void Ready(MediaPlayer Which) {
		if (Which != Engine) return;

		Prepared = true;
		Failures = 0;
		if (PendingSeek > 0) Engine.seekTo(PendingSeek);
		ApplyVolumes();
		if (WantPlay && Audio.requestAudioFocus(Focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
			Engine.start();
			Playing = true;
			Noisy(true);
			KeepMixing();
		}

		Publish();
	}

	private void Finished(MediaPlayer Which) {
		if (Which == Leaving) {
			ReleaseLeaving();
			return;
		}

		if (Which != Engine) return;

		if (ComingArmed && Coming != null) {
			// --> Note: gapless: Android has already started the next song with no gap, so just catch up with it
			int Next = NextIndex();
			Quiet(Engine);
			Engine = Coming;
			Coming = null;
			ComingSong = null;
			ComingReady = false;
			ComingArmed = false;
			Prepared = true;
			Playing = true;
			EngineLevel = 1f;
			ApplyVolumes();
			Index = Next >= 0 ? Next : Index;
			Heading = 1;
			PendingSeek = 0;
			LoadArt(Current());
			SaveQueue();
			Publish();
			KeepMixing();
			return;
		}

		if (Repeat == RepeatOne) {
			Engine.seekTo(0);
			Engine.start();
			return;
		}

		if (Index + 1 < Queue.size() || Repeat == RepeatAll) {
			WantPlay = true;
			Next();
			return;
		}

		// --> Note: end of the queue: stop on the last song, ready to play it again
		Playing = false;
		WantPlay = false;
		PendingSeek = 0;
		Noisy(false);
		Load(false, 0);
	}

	private boolean Failed(MediaPlayer Which) {
		if (Which == Leaving) {
			ReleaseLeaving();
			return true;
		}

		if (Which == Coming) {
			DropComing();
			return true;
		}

		// --> Note: a missing or broken file is skipped in the direction you were going (so Previous doesn't bounce you forward), but not forever if every song fails
		SkipBroken();
		return true;
	}

	private void Release() {
		Quiet(Engine);
		Engine = null;
		Prepared = false;
	}

	private static void Quiet(MediaPlayer Which) {
		if (Which == null) return;

		try {
			Which.release();
		} catch (Exception Error) {
			// --> Note: already gone
		}
	}

	private boolean IsEngineRunning() {
		try {
			return Engine != null && Prepared && Engine.isPlaying();
		} catch (Exception Error) {
			return false;
		}
	}

	// --> Transitions: crossfade, gapless and soft pause <--
	private MediaPlayer Coming;
	private Song ComingSong;
	private boolean ComingReady;
	private boolean ComingArmed;
	private MediaPlayer Leaving;
	private long FadeStart;
	private int FadeLength;
	private float Duck = 1f;
	private float EngineLevel = 1f;
	private float LeavingLevel;
	private float PauseLevel = 1f;
	private float RampTarget = 1f;
	private boolean Ramping;
	private boolean Mixing;
	private final Runnable Mixer = this::Mix;

	private void KeepMixing() {
		if (Mixing) return;

		Mixing = true;
		Main.post(Mixer);
	}

	private void Mix() {
		// --> Note: runs 25 times a second while music plays: blends songs, ramps soft pause, and gets the next song ready
		Mixing = false;
		if (Engine == null) return;

		if (Leaving != null) {
			float Progress = Math.min(1f, (System.currentTimeMillis() - FadeStart) / (float) Math.max(1, FadeLength));
			EngineLevel = (float) Math.sin(Progress * Math.PI / 2);
			LeavingLevel = (float) Math.cos(Progress * Math.PI / 2);
			if (Progress >= 1f) ReleaseLeaving();
		}

		if (Ramping) {
			float Step = RampTarget > PauseLevel ? 40f / 250f : 40f / 180f;
			PauseLevel = RampTarget > PauseLevel ? Math.min(RampTarget, PauseLevel + Step) : Math.max(RampTarget, PauseLevel - Step);
			if (PauseLevel == RampTarget) {
				Ramping = false;
				if (RampTarget == 0f && Prepared && !Playing) {
					try {
						Engine.pause();
					} catch (Exception Error) {
						// --> Note: already stopped
					}

					PauseLevel = 1f;
				}
			}
		}

		ApplyVolumes();
		if (Playing && Prepared && Leaving == null) LookAhead();
		if (Playing || Leaving != null || Ramping) {
			Mixing = true;
			Main.postDelayed(Mixer, 40);
		}
	}

	private void LookAhead() {
		int Next = NextIndex();
		Song NextSong = Next >= 0 ? Queue.get(Next) : null;
		if (ComingSong != null && !Same(ComingSong, NextSong)) DropComing();
		if (NextSong == null || CrossfadeMs <= 0 && !Gapless) return;

		int Length = Duration();
		int Left = Length - Position();
		java.io.File ComingFile = null;
		if (Coming == null && Left < CrossfadeMs + 8000 && Transcode.Needs(NextSong)) {
			// --> Note: an AIFF coming up next is converted ahead of time; until it's ready, there's nothing to blend into yet
			ComingFile = Transcode.Cached(App, NextSong);
			if (ComingFile == null) {
				Transcode.Prepare(App, NextSong, Ready -> {
				});
				return;
			}
		}

		if (Coming == null && Left < CrossfadeMs + 8000) {
			// --> Note: the next song is opened a few seconds early, so the switch is instant
			ComingSong = NextSong;
			ComingReady = false;
			Coming = Make();
			Coming.setOnPreparedListener(Which -> {
				if (Which == Coming) ComingReady = true;
			});
			try {
				if (ComingFile != null) Coming.setDataSource(ComingFile.getAbsolutePath());
				else Coming.setDataSource(App, NextSong.Link);
				Coming.prepareAsync();
			} catch (Exception Error) {
				DropComing();
				return;
			}
		}

		if (!ComingReady) return;

		boolean LongEnough = Length > CrossfadeMs * 2 + 1000 && NextSong.Duration > CrossfadeMs * 2 + 1000;
		if (CrossfadeMs > 0 && LongEnough && Left <= CrossfadeMs) {
			StartCrossfade(Next, Left);
		} else if (Gapless && !ComingArmed && (CrossfadeMs <= 0 || !LongEnough)) {
			try {
				Engine.setNextMediaPlayer(Coming);
				ComingArmed = true;
			} catch (Exception Error) {
				DropComing();
			}
		}
	}

	private void StartCrossfade(int Next, int Left) {
		// --> Note: the next song starts quietly while this one fades out, both following a smooth curve so the loudness stays even
		if (ComingArmed) {
			try {
				Engine.setNextMediaPlayer(null);
			} catch (Exception Error) {
				// --> Note: nothing was set
			}
		}

		Leaving = Engine;
		LeavingLevel = 1f;
		Engine = Coming;
		Coming = null;
		ComingSong = null;
		ComingReady = false;
		ComingArmed = false;
		Prepared = true;
		EngineLevel = 0f;
		ApplyVolumes();
		Engine.start();
		Index = Next;
		Heading = 1;
		FadeStart = System.currentTimeMillis();
		FadeLength = Math.max(1000, Math.min(CrossfadeMs, Left));
		PendingSeek = 0;
		Failures = 0;
		LoadArt(Current());
		SaveQueue();
		Publish();
	}

	private void ReleaseLeaving() {
		if (Leaving == null) return;

		Quiet(Leaving);
		Leaving = null;
		EngineLevel = 1f;
		ApplyVolumes();
	}

	private void DropComing() {
		if (Coming == null) return;

		if (ComingArmed && Engine != null) {
			try {
				Engine.setNextMediaPlayer(null);
			} catch (Exception Error) {
				// --> Note: nothing was set
			}
		}

		Quiet(Coming);
		Coming = null;
		ComingSong = null;
		ComingReady = false;
		ComingArmed = false;
	}

	private void ApplyVolumes() {
		try {
			if (Engine != null) {
				float Level = EngineLevel * PauseLevel * Duck;
				Engine.setVolume(Level, Level);
			}

			if (Leaving != null) Leaving.setVolume(LeavingLevel * Duck, LeavingLevel * Duck);
		} catch (Exception Error) {
			// --> Note: a player that's being released
		}
	}

	// --> Audio focus and headphones <--
	private void FocusChanged(int Change) {
		if (Change == AudioManager.AUDIOFOCUS_LOSS) {
			ResumeOnFocus = false;
			Pause();
		} else if (Change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
			ResumeOnFocus = Playing;
			Pause();
		} else if (Change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
			Duck = 0.2f;
			ApplyVolumes();
		} else if (Change == AudioManager.AUDIOFOCUS_GAIN) {
			Duck = 1f;
			ApplyVolumes();
			if (ResumeOnFocus) Play();
			ResumeOnFocus = false;
		}
	}

	private void Noisy(boolean On) {
		if (On == NoisyRegistered) return;

		try {
			if (On) App.registerReceiver(Noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
			else App.unregisterReceiver(Noisy);
			NoisyRegistered = On;
		} catch (Exception Error) {
			NoisyRegistered = false;
		}
	}

	// --> Lock screen and notification info <--
	private void LoadArt(Song Item) {
		CurrentArt = null;
		new Thread(() -> {
			Bitmap Found = Art.Load(App, Item, ArtSize);
			Main.post(() -> {
				if (!Same(Current(), Item)) return;

				CurrentArt = Found;
				Publish();
			});
		}, "art").start();
	}

	private void Publish() {
		Song Item = Current();
		if (Item != null) {
			MediaMetadata.Builder Info = new MediaMetadata.Builder()
					.putString(MediaMetadata.METADATA_KEY_TITLE, Item.Title)
					.putString(MediaMetadata.METADATA_KEY_ARTIST, Item.Artist)
					.putString(MediaMetadata.METADATA_KEY_ALBUM, Item.Album)
					.putLong(MediaMetadata.METADATA_KEY_DURATION, Duration());
			if (CurrentArt != null) Info.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, CurrentArt);
			Session.setMetadata(Info.build());
		}

		long Actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
				| PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP;
		Session.setPlaybackState(new PlaybackState.Builder()
				.setActions(Actions)
				.setState(Playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, Position(), Playing ? 1f : 0f)
				.build());
		Session.setActive(Item != null);
		Notify();
	}

	// --> Remembering the queue <--
	private void SaveQueue() {
		JSONArray Paths = new JSONArray();
		for (Song Item : Queue) Paths.put(Item.Path);
		JSONArray Before = new JSONArray();
		for (Song Item : Original) Before.put(Item.Path);
		Song Now = Current();
		Saved.edit().putString("Queue", Paths.toString()).putString("Original", Before.toString()).putInt("Index", Index).putString("CurrentPath", Now == null ? "" : Now.Path).apply();
	}

	private void SavePosition() {
		Saved.edit().putInt("Position", Position()).apply();
	}

	public void Refresh(Library Songs) {
		// --> Note: after song info is edited, the queue picks up the new names without stopping the music
		for (int Index = 0; Index < Queue.size(); Index++) {
			Song Fresh = Songs.ByPath.get(Queue.get(Index).Path);
			if (Fresh != null) Queue.set(Index, Fresh);
		}

		for (int Index = 0; Index < Original.size(); Index++) {
			Song Fresh = Songs.ByPath.get(Original.get(Index).Path);
			if (Fresh != null) Original.set(Index, Fresh);
		}

		if (Current() != null) Publish();
	}

	public void Restore(Library Songs) {
		// --> Note: brings back the last queue (paused) the first time the library loads
		if (Restored || Current() != null) return;

		Restored = true;
		try {
			Queue = Songs.Resolve(Strings(new JSONArray(Saved.getString("Queue", "[]"))));
			Original = Songs.Resolve(Strings(new JSONArray(Saved.getString("Original", "[]"))));
			if (Original.isEmpty()) Original = new ArrayList<>(Queue);
			Index = Math.min(Saved.getInt("Index", 0), Queue.size() - 1);
			// --> Note: if songs before it were deleted, the saved spot is found again by its file
			String Was = Saved.getString("CurrentPath", "");
			for (int Step = 0; Step < Queue.size() && !Was.isEmpty(); Step++) {
				if (Queue.get(Step).Path.equals(Was)) {
					Index = Step;
					break;
				}
			}

			PendingSeek = Saved.getInt("Position", 0);
			if (Current() != null) {
				LoadArt(Current());
				Publish();
			}
		} catch (Exception Error) {
			Queue = new ArrayList<>();
			Index = -1;
		}
	}

	private static List<String> Strings(JSONArray Items) {
		List<String> Result = new ArrayList<>();
		for (int Step = 0; Step < Items.length(); Step++) Result.add(Items.optString(Step));
		return Result;
	}

	public void Clear() {
		// --> Note: swiping the mini player away: stops, forgets the queue and takes down the notification
		WantPlay = false;
		Playing = false;
		Ramping = false;
		DropComing();
		ReleaseLeaving();
		Release();
		Noisy(false);
		Audio.abandonAudioFocusRequest(Focus);
		Queue = new ArrayList<>();
		Original = new ArrayList<>();
		Index = -1;
		PendingSeek = 0;
		CurrentArt = null;
		SaveQueue();
		Saved.edit().putInt("Position", 0).apply();
		Session.setActive(false);
		Notify();
	}

	public void Remove(java.util.Collection<String> Paths) {
		if (Queue.isEmpty()) return;

		Song Was = Current();
		boolean WasPlaying = Playing;
		List<Song> Kept = new ArrayList<>();
		for (Song Item : Queue) if (!Paths.contains(Item.Path)) Kept.add(Item);
		List<Song> KeptOriginal = new ArrayList<>();
		for (Song Item : Original) if (!Paths.contains(Item.Path)) KeptOriginal.add(Item);
		if (Kept.isEmpty()) {
			Clear();
			return;
		}

		boolean CurrentGone = Was != null && Paths.contains(Was.Path);
		int NewIndex = CurrentGone ? Math.min(Index, Kept.size() - 1) : Kept.indexOf(Was);
		for (int Step = 0; CurrentGone && Step < Index && Step < Queue.size(); Step++) {
			if (Paths.contains(Queue.get(Step).Path)) NewIndex = Math.max(0, NewIndex - 1);
		}

		Queue = Kept;
		Original = KeptOriginal;
		Index = Math.max(0, NewIndex);
		if (CurrentGone) Load(WasPlaying, 0);
		else {
			DropComing();
			SaveQueue();
			Notify();
		}
	}

	public void Stop() {
		Pause();
		DropComing();
		ReleaseLeaving();
		Release();
		Session.setActive(false);
		Notify();
	}
}
