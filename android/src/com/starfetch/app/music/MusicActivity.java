package com.starfetch.app.music;

// --> Imports <--
import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.starfetch.app.R;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MusicActivity extends Activity implements Player.Listener, Downloads.Listener {
	// --> Config <--
	private static int Bg = Look.Bg;
	private static int Muted = Look.Muted;
	private static int Accent = Look.Accent;
	private static boolean ReopenSettings;
	private static final int PermissionCode = 51;
	private static final Pattern LinkPattern = Pattern.compile("https?://\\S+");
	private static final String[] TabNames = { "Home", "Search", "Your library", "Add" };
	private static final int[] TabIcons = { R.drawable.ic_home, R.drawable.ic_search, R.drawable.ic_library, R.drawable.ic_download };
	private static final String[] Shelves = { "Playlists", "Albums", "Artists", "Songs" };

	// --> State <--
	private final Handler Main = new Handler(Looper.getMainLooper());
	private Library Songs = new Library();
	private Playlists Lists;
	private Player Music;
	private FrameLayout Content;
	private LinearLayout NavBar;
	private FrameLayout MiniCard;
	private View MiniHolder;
	private DragLayout NowView;
	private FrameLayout LyricsFull;
	private final List<View> Stack = new ArrayList<>();
	private final List<BaseAdapter> LiveAdapters = new ArrayList<>();
	// --> Note: songs picked for a group action (long-press a song to start), by file path, in the order they were picked
	final java.util.LinkedHashMap<String, Song> Picked = new java.util.LinkedHashMap<>();
	private LinearLayout PickBar;
	private TextView PickCount;
	private int Tab;
	private int Shelf;
	private boolean Newest = true;
	private String Query = "";
	private boolean Loading;
	private String PendingLink;
	private MediaWatcher Watcher;
	private final Runnable Ticker = this::Tick;
	private final Runnable PollTask = this::PollSync;
	private final Runnable Reload = this::LoadLibrary;
	private int PageColor = Bg;
	private int Motion;
	private long LastLoad;
	private static final int DeleteCode = 53;
	private List<Song> PendingDelete = new ArrayList<>();
	private long AnimatedSong = -1;
	private boolean Resumed;
	private android.animation.ValueAnimator ColorShift;
	private final Runnable Frame = this::OnFrame;

	// --> Lyrics views <--
	private ScrollView NowScroll;
	private View LyricsHolder;
	private Song RemixBeat;
	private Song RemixVocal;
	private LinearLayout RemixBeatCard;
	private LinearLayout RemixVocalCard;
	private TextView RemixStatus;
	private ProgressBar RemixBar;
	private LinearLayout RemixResult;
	private TextView RemixMake;
	private LinearLayout RemixQuality;
	private Remix.Made RemixPlayed;
	private final Remix.Watcher RemixWatcher = this::RefreshRemix;
	private final Sync.Watcher SyncWatcher = this::RefreshSync;
	private LinearLayout SyncArea;
	private int SyncSeen;
	private LinearLayout LyricsCard;
	private FrameLayout LyricsWindow;
	private LinearLayout LyricsCardLines;
	private TextView LyricsSource;
	private ImageView LyricsButton;
	private ScrollView LyricsFullScroll;
	private LinearLayout LyricsFullLines;
	private TextView LyricsFullTitle;
	private TextView LyricsFullArtist;
	private ImageView LyricsFullToggle;
	private LyricText.Lyrics CurrentLyrics;
	private int LyricsLine = -2;
	private long LyricsSong = -1;
	private long LyricsTouched;

	// --> Player views <--
	private ImageView MiniArt;
	private TextView MiniTitle;
	private TextView MiniArtist;
	private ImageView MiniToggle;
	private ImageView MiniLike;
	private ProgressBar MiniProgress;
	private ImageView NowArt;
	private TextView NowFromKind;
	private TextView NowFromName;
	private TextView NowTitle;
	private TextView NowArtist;
	private ImageView NowLike;
	private SeekBar NowSeek;
	private TextView NowAt;
	private TextView NowLength;
	private ImageView NowToggle;
	private ImageView NowShuffle;
	private ImageView NowRepeat;
	private boolean Seeking;
	private long ShownSong = -1;
	private int NowColor = 0xFF2E313B;

	// --> Add page views <--
	private EditText LinkBox;
	private CheckBox MakeList;
	private TextView EngineLine;
	private JobAdapter Jobs;

	// --> Lifecycle <--
	@Override
	protected void onCreate(Bundle Saved) {
		super.onCreate(Saved);
		// --> Note: the chosen theme sets every color before anything is drawn
		Look.UseTheme(this);
		Bg = Look.Bg;
		Muted = Look.Muted;
		Accent = Look.Accent;
		getWindow().setStatusBarColor(Bg);
		getWindow().setNavigationBarColor(Bg);
		Music = Player.Get(this);
		Lists = Playlists.Get(this);

		FrameLayout Root = new FrameLayout(this);
		Root.setBackgroundColor(Bg);
		LinearLayout Column = new LinearLayout(this);
		Column.setOrientation(LinearLayout.VERTICAL);
		Content = new FrameLayout(this);
		Column.addView(Content, new LinearLayout.LayoutParams(-1, 0, 1));
		Column.addView(BuildPickBar());
		Column.addView(BuildMini());
		Column.addView(BuildNav());
		Root.addView(Column, new FrameLayout.LayoutParams(-1, -1));
		NowView = BuildNow();
		NowView.setVisibility(View.GONE);
		Root.addView(NowView, new FrameLayout.LayoutParams(-1, -1));
		LyricsFull = BuildLyricsFull();
		LyricsFull.setVisibility(View.GONE);
		Root.addView(LyricsFull, new FrameLayout.LayoutParams(-1, -1));
		setContentView(Root);

		Watcher = new MediaWatcher(this);
		getContentResolver().registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, Watcher);
		TakeShare(getIntent());
		ShowTab(PendingLink != null ? 3 : 0);
		if (HasPermission()) LoadLibrary();
		else AskPermission();
		if (ReopenSettings) {
			// --> Note: after picking a theme the screen is rebuilt in the new colors; Settings opens again where you were
			ReopenSettings = false;
			Motion = 0;
			Stack.add(BuildSettings());
			ShowContent();
		}
	}

	@Override
	protected void onNewIntent(Intent Incoming) {
		super.onNewIntent(Incoming);
		TakeShare(Incoming);
		if (PendingLink != null) {
			ShowNow(false);
			ShowTab(3);
		}
	}

	@Override
	protected void onResume() {
		super.onResume();
		Music.Listen(this);
		Downloads.Listen(this);
		Remix.Watch(RemixWatcher);
		Sync.Watch(SyncWatcher);
		Resumed = true;
		com.starfetch.app.Updater.Check(this, false);
		// --> Note: songs added to the phone while the app was closed show up when you come back
		if (HasPermission() && System.currentTimeMillis() - LastLoad > 4000) LoadLibrary();
		// --> Note: paired with a PC: sync by itself on Wi-Fi, at most every ten minutes
		if (HasPermission()) Sync.MaybeAuto(this);
		SyncSeen = Sync.Revision;
		Main.removeCallbacks(PollTask);
		Main.postDelayed(PollTask, 30000);
		ShownSong = -1;
		RefreshPlayer();
		Main.post(Ticker);
		StartFrames();
	}

	@Override
	protected void onPause() {
		Music.Unlisten(this);
		Downloads.Unlisten(this);
		Remix.Unwatch(RemixWatcher);
		Sync.Unwatch(SyncWatcher);
		Main.removeCallbacks(Ticker);
		Main.removeCallbacks(PollTask);
		Resumed = false;
		Content.removeCallbacks(Frame);
		super.onPause();
	}

	@Override
	protected void onDestroy() {
		if (Watcher != null) getContentResolver().unregisterContentObserver(Watcher);
		super.onDestroy();
	}

	@Override
	public void onBackPressed() {
		if (!Picked.isEmpty() && NowView.getVisibility() != View.VISIBLE) {
			ClearPicks();
			return;
		}

		if (LyricsFull.getVisibility() == View.VISIBLE) {
			ShowLyricsFull(false);
			return;
		}

		if (NowView.getVisibility() == View.VISIBLE) {
			ShowNow(false);
			return;
		}

		if (!Stack.isEmpty()) {
			Stack.remove(Stack.size() - 1);
			Motion = -1;
			ShowContent();
			return;
		}

		if (Tab != 0) {
			Motion = 2;
			ShowTab(0);
			return;
		}

		moveTaskToBack(true);
	}

	// --> Permission <--
	private String ReadPermission() {
		return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE;
	}

	private boolean HasPermission() {
		return checkSelfPermission(ReadPermission()) == PackageManager.PERMISSION_GRANTED;
	}

	private void AskPermission() {
		List<String> Wanted = new ArrayList<>();
		Wanted.add(ReadPermission());
		if (Build.VERSION.SDK_INT <= 29) Wanted.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
		if (Build.VERSION.SDK_INT >= 33) Wanted.add(Manifest.permission.POST_NOTIFICATIONS);
		requestPermissions(Wanted.toArray(new String[0]), PermissionCode);
	}

	@Override
	public void onRequestPermissionsResult(int Code, String[] Names, int[] Results) {
		super.onRequestPermissionsResult(Code, Names, Results);
		if (Code == PermissionCode) LoadLibrary();
	}

	// --> Library <--
	private void LoadLibrary() {
		if (Loading) return;

		Loading = true;
		LastLoad = System.currentTimeMillis();
		new Thread(() -> {
			Library Found = Library.Load(getApplicationContext());
			Main.post(() -> {
				Loading = false;
				Songs = Found;
				Music.Restore(Found);
				Music.Refresh(Found);
				Sweep(Found);
				if (RebuildAfterLoad) {
					// --> Note: after an edit, pages are rebuilt so new names and covers show right away
					RebuildAfterLoad = false;
					Stack.clear();
					ShowContent();
				}

				if (Stack.isEmpty() && Tab != 3 && !(Tab == 1 && !Query.isEmpty())) ShowContent();
				else RefreshLists();
				ShownSong = -1;
				RefreshPlayer();
			});
		}, "library").start();
	}

	private boolean Sweeping;
	private final Set<String> SweptOnce = new java.util.HashSet<>();

	private void Sweep(Library Known) {
		// --> Note: asks Android to read any downloaded songs it hasn't listed yet; the library reloads by itself when it has
		if (Sweeping || !HasPermission()) return;

		Sweeping = true;
		Context App = getApplicationContext();
		new Thread(() -> {
			List<String> Missing = Library.Unread(Known);
			List<String> Fresh = new ArrayList<>();
			synchronized (SweptOnce) {
				for (String Path : Missing) {
					if (SweptOnce.add(Path)) Fresh.add(Path);
				}
			}

			if (!Fresh.isEmpty()) android.media.MediaScannerConnection.scanFile(App, Fresh.toArray(new String[0]), null, null);
			Main.post(() -> Sweeping = false);
		}, "sweep").start();
	}

	static final class MediaWatcher extends ContentObserver {
		private final MusicActivity Owner;

		MediaWatcher(MusicActivity Owner) {
			super(new Handler(Looper.getMainLooper()));
			this.Owner = Owner;
		}

		@Override
		public void onChange(boolean Self) {
			// --> Note: waits a moment, since a download adds several files in a row
			Owner.Main.removeCallbacks(Owner.Reload);
			Owner.Main.postDelayed(Owner.Reload, 1500);
		}
	}

	// --> Tabs and pages <--
	private View BuildNav() {
		NavBar = new LinearLayout(this);
		NavBar.setBackgroundColor(Look.Mix(Look.Bg, Look.Surface, 0.35f));
		NavBar.setPadding(0, Dp(8), 0, Dp(8));
		for (int Index = 0; Index < TabNames.length; Index++) {
			int Which = Index;
			LinearLayout Item = new LinearLayout(this);
			Item.setOrientation(LinearLayout.VERTICAL);
			Item.setGravity(Gravity.CENTER);
			// --> Note: icon and label are each pinned to the middle of their quarter of the bar, so long labels can't push the icon aside
			ImageView Picture = new ImageView(this);
			Picture.setImageResource(TabIcons[Index]);
			Picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
			LinearLayout.LayoutParams IconPlace = new LinearLayout.LayoutParams(Dp(24), Dp(24));
			IconPlace.gravity = Gravity.CENTER_HORIZONTAL;
			Item.addView(Picture, IconPlace);
			TextView Label = Look.Line(this, TabNames[Index], 10.5f, Muted, 600);
			Label.setGravity(Gravity.CENTER);
			Label.setPadding(0, Dp(5), 0, 0);
			LinearLayout.LayoutParams LabelPlace = new LinearLayout.LayoutParams(-1, -2);
			LabelPlace.gravity = Gravity.CENTER_HORIZONTAL;
			Item.addView(Label, LabelPlace);
			Item.setOnClickListener(Target -> {
				if (Which == Tab && Stack.isEmpty()) return;

				Stack.clear();
				Motion = 2;
				Picture.animate().scaleX(0.82f).scaleY(0.82f).setDuration(90).withEndAction(() -> Picture.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(Look.Spring).start()).start();
				ShowTab(Which);
			});
			NavBar.addView(Item, new LinearLayout.LayoutParams(0, -2, 1));
		}

		return NavBar;
	}

	private void ShowTab(int Which) {
		Tab = Which;
		for (int Index = 0; Index < NavBar.getChildCount(); Index++) {
			LinearLayout Item = (LinearLayout) NavBar.getChildAt(Index);
			int Shade = Index == Which ? Color.WHITE : Muted;
			((ImageView) Item.getChildAt(0)).setImageTintList(ColorStateList.valueOf(Shade));
			((TextView) Item.getChildAt(1)).setTextColor(Shade);
		}

		ShowContent();
	}

	private void ShowContent() {
		// --> Note: Motion says how the new page arrives: 1 slides in (opening), -1 slides back, 2 crossfades (tabs), 0 swaps at once
		int Way = Motion;
		Motion = 0;
		LiveAdapters.clear();
		Picked.clear();
		if (PickBar != null) PickBar.setVisibility(View.GONE);
		View Old = Content.getChildCount() > 0 ? Content.getChildAt(Content.getChildCount() - 1) : null;
		if (Way == 0) {
			Content.removeAllViews();
			Old = null;
		} else {
			for (int Index = Content.getChildCount() - 1; Index >= 0; Index--) {
				if (Content.getChildAt(Index) != Old) Content.removeViewAt(Index);
			}
		}

		HideKeyboard();
		View Page;
		if (!Stack.isEmpty()) {
			Page = Stack.get(Stack.size() - 1);
			if (Page.getTag() instanceof BaseAdapter) LiveAdapters.add((BaseAdapter) Page.getTag());
		} else if (Tab == 0) {
			Page = BuildHome();
		} else if (Tab == 1) {
			Page = BuildSearch();
		} else if (Tab == 2) {
			Page = BuildLibrary();
		} else {
			Page = BuildAdd();
		}

		if (Page.getParent() != null) ((ViewGroup) Page.getParent()).removeView(Page);
		Page.animate().cancel();
		Page.setAlpha(1f);
		Page.setTranslationX(0f);
		Content.addView(Page, new FrameLayout.LayoutParams(-1, -1));
		if (Old != null && Old != Page) {
			View Leaving = Old;
			float Width = Math.max(1, Content.getWidth());
			if (Way == 2) {
				Page.setAlpha(0f);
				Page.animate().alpha(1f).setDuration(220).setInterpolator(Look.Ease).start();
			} else {
				Page.setTranslationX(Way * Width * 0.22f);
				Page.setAlpha(0f);
				Page.animate().translationX(0f).alpha(1f).setDuration(360).setInterpolator(Look.Ease).start();
			}

			Leaving.animate().cancel();
			Leaving.animate().alpha(0f).translationX(Way == 2 ? 0f : -Way * Width * 0.1f).setDuration(Way == 2 ? 160 : 280).setInterpolator(Look.Ease).withEndAction(() -> {
				if (Leaving.getParent() == Content && Content.getChildAt(Content.getChildCount() - 1) != Leaving) Content.removeView(Leaving);
				Leaving.setAlpha(1f);
				Leaving.setTranslationX(0f);
			}).start();
		}

		Object Color = Page.getTag(R.id.page_color);
		SetPageColor(Color instanceof Integer ? (Integer) Color : Bg);
		RefreshLists();
	}

	private void SetPageColor(int Color) {
		PageColor = Color;
		if (NowView.getVisibility() != View.VISIBLE) getWindow().setStatusBarColor(Color);
	}

	private void RefreshLists() {
		for (BaseAdapter Adapter : LiveAdapters) Adapter.notifyDataSetChanged();
	}

	// --> Home <--
	private View BuildHome() {
		ScrollView Scroller = new ScrollView(this);
		Scroller.setVerticalScrollBarEnabled(false);
		LinearLayout Page = new LinearLayout(this);
		Page.setOrientation(LinearLayout.VERTICAL);
		Page.setPadding(0, Dp(14), 0, Dp(24));
		Page.setLayoutAnimation(Look.Arrive(this));
		Scroller.addView(Page);

		LinearLayout Top = new LinearLayout(this);
		Top.setGravity(Gravity.CENTER_VERTICAL);
		Top.setPadding(Dp(16), Dp(4), Dp(8), Dp(14));
		Top.addView(Look.Text(this, Greeting(), 26, Color.WHITE, 800), new LinearLayout.LayoutParams(0, -2, 1));
		ImageView Add = Look.Icon(this, R.drawable.ic_add, 24, Color.WHITE);
		Add.setOnClickListener(Target -> {
			Motion = 2;
			ShowTab(3);
		});
		Top.addView(Add);
		ImageView Gear = Look.Icon(this, R.drawable.ic_settings, 24, Color.WHITE);
		Gear.setOnClickListener(Target -> OpenPage(BuildSettings()));
		Top.addView(Gear);
		Page.addView(Top);

		if (Songs.Songs.isEmpty()) {
			Page.addView(Empty());
			return Scroller;
		}

		// --> Note: one tap plays your whole library in random order
		LinearLayout ShuffleRow = new LinearLayout(this);
		ShuffleRow.setPadding(Dp(16), 0, Dp(16), Dp(14));
		TextView ShuffleAll = Look.Button(this, "Shuffle all " + Count(Songs.Songs.size()), R.drawable.ic_shuffle, true);
		ShuffleAll.setOnClickListener(Target -> ShuffleEverything());
		ShuffleRow.addView(ShuffleAll, new LinearLayout.LayoutParams(0, -2, 1));
		if (!Lists.Liked.isEmpty()) {
			ShuffleRow.addView(Look.Gap(this, 10, 1));
			TextView ShuffleLiked = Look.Button(this, "Liked", R.drawable.ic_heart, false);
			ShuffleLiked.setOnClickListener(Target -> Play(LikedSource(), 0, true));
			ShuffleRow.addView(ShuffleLiked);
		}

		Page.addView(ShuffleRow);
		LinearLayout RemixRow = new LinearLayout(this);
		RemixRow.setPadding(Dp(16), 0, Dp(16), Dp(14));
		TextView RemixButton = Look.Button(this, "Remix two songs", R.drawable.ic_remix, false);
		RemixButton.setOnClickListener(Target -> OpenPage(BuildRemix()));
		RemixRow.addView(RemixButton, new LinearLayout.LayoutParams(-1, -2));
		Page.addView(RemixRow);

		// --> Quick picks: two columns of the things you're most likely to want
		List<Source> Quick = new ArrayList<>();
		if (!Lists.Liked.isEmpty()) Quick.add(LikedSource());
		for (String[] Item : Music.Recent()) AddUnique(Quick, Resolve(Item[0], Item[1], Item[2]));
		for (Playlists.Playlist Entry : Lists.All) AddUnique(Quick, PlaylistSource(Entry));
		for (Library.AlbumGroup Group : RecentAlbums(6)) AddUnique(Quick, AlbumSource(Group));
		LinearLayout Grid = new LinearLayout(this);
		Grid.setOrientation(LinearLayout.VERTICAL);
		Grid.setPadding(Dp(16), 0, Dp(16), 0);
		for (int Index = 0; Index < Math.min(6, Quick.size()); Index += 2) {
			LinearLayout Row = new LinearLayout(this);
			Row.addView(QuickTile(Quick.get(Index)), new LinearLayout.LayoutParams(0, Dp(56), 1));
			Row.addView(Look.Gap(this, 8, 0));
			if (Index + 1 < Quick.size()) Row.addView(QuickTile(Quick.get(Index + 1)), new LinearLayout.LayoutParams(0, Dp(56), 1));
			else Row.addView(new View(this), new LinearLayout.LayoutParams(0, Dp(56), 1));
			LinearLayout.LayoutParams Place = new LinearLayout.LayoutParams(-1, -2);
			Place.bottomMargin = Dp(8);
			Grid.addView(Row, Place);
		}

		Page.addView(Grid);

		List<Source> Added = new ArrayList<>();
		for (Library.AlbumGroup Group : RecentAlbums(12)) Added.add(AlbumSource(Group));
		Shelf(Page, "Recently added", Added, false);

		List<Source> Back = new ArrayList<>();
		for (String[] Item : Music.Recent()) AddUnique(Back, Resolve(Item[0], Item[1], Item[2]));
		Shelf(Page, "Jump back in", Back, false);

		List<Source> Mine = new ArrayList<>();
		for (Playlists.Playlist Entry : Lists.All) Mine.add(PlaylistSource(Entry));
		Shelf(Page, "Your playlists", Mine, false);

		List<Library.ArtistGroup> People = new ArrayList<>(Songs.Artists);
		Collections.sort(People, (A, B) -> Integer.compare(B.Songs.size(), A.Songs.size()));
		List<Source> Top10 = new ArrayList<>();
		for (int Index = 0; Index < Math.min(10, People.size()); Index++) Top10.add(ArtistSource(People.get(Index)));
		Shelf(Page, "Your artists", Top10, true);
		return Scroller;
	}

	private String Greeting() {
		int Hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
		if (Hour < 5) return "Good night";
		if (Hour < 12) return "Good morning";
		if (Hour < 18) return "Good afternoon";
		return "Good evening";
	}

	private List<Library.AlbumGroup> RecentAlbums(int Count) {
		List<Library.AlbumGroup> Sorted = new ArrayList<>(Songs.Albums);
		Collections.sort(Sorted, (A, B) -> Long.compare(Library.Newest(B.Songs), Library.Newest(A.Songs)));
		return Sorted.subList(0, Math.min(Count, Sorted.size()));
	}

	private View QuickTile(Source Item) {
		LinearLayout Tile = new LinearLayout(this);
		Tile.setGravity(Gravity.CENTER_VERTICAL);
		Tile.setBackground(Look.Round(Look.Surface, Dp(6)));
		Tile.setClipToOutline(true);
		ImageView Cover = Cover(Item, 0);
		Tile.addView(Cover, new LinearLayout.LayoutParams(Dp(56), Dp(56)));
		TextView Name = Look.Text(this, Item.Name, 13, Color.WHITE, 700);
		Name.setMaxLines(2);
		Name.setEllipsize(TextUtils.TruncateAt.END);
		Name.setPadding(Dp(10), 0, Dp(8), 0);
		Tile.addView(Name, new LinearLayout.LayoutParams(0, -2, 1));
		Look.Press(Tile);
		Look.Bounce(Tile);
		Tile.setOnClickListener(Target -> Open(Item));
		return Tile;
	}

	private void Shelf(LinearLayout Page, String Title, List<Source> Items, boolean Round) {
		if (Items.isEmpty()) return;

		TextView Heading = Look.Text(this, Title, 20, Color.WHITE, 750);
		Heading.setPadding(Dp(16), Dp(22), Dp(16), Dp(12));
		Page.addView(Heading);
		HorizontalScrollView Scroller = new HorizontalScrollView(this);
		Scroller.setHorizontalScrollBarEnabled(false);
		Scroller.setClipToPadding(false);
		Scroller.setPadding(Dp(16), 0, Dp(16), 0);
		LinearLayout Row = new LinearLayout(this);
		for (Source Item : Items) {
			LinearLayout Card = new LinearLayout(this);
			Card.setOrientation(LinearLayout.VERTICAL);
			Card.setGravity(Round ? Gravity.CENTER_HORIZONTAL : Gravity.START);
			ImageView Cover = Cover(Item, Round ? 72 : 8);
			Cover.setElevation(Dp(4));
			Card.addView(Cover, new LinearLayout.LayoutParams(Dp(144), Dp(144)));
			TextView Name = Look.Line(this, Item.Name, 13.5f, Color.WHITE, 650);
			Name.setPadding(0, Dp(9), 0, 0);
			Card.addView(Name, new LinearLayout.LayoutParams(Round ? -2 : -1, -2));
			TextView Sub = Look.Line(this, Item.Sub, 12.5f, Muted, 500);
			Sub.setPadding(0, Dp(3), 0, 0);
			Card.addView(Sub, new LinearLayout.LayoutParams(Round ? -2 : -1, -2));
			Look.Bounce(Card);
			Card.setOnClickListener(Target -> Open(Item));
			Card.setOnLongClickListener(Target -> {
				SourceMenu(Item);
				return true;
			});
			LinearLayout.LayoutParams Place = new LinearLayout.LayoutParams(Dp(144), -2);
			Place.rightMargin = Dp(14);
			Row.addView(Card, Place);
		}

		Scroller.addView(Row);
		Page.addView(Scroller);
	}

	private View Empty() {
		LinearLayout Box = new LinearLayout(this);
		Box.setOrientation(LinearLayout.VERTICAL);
		Box.setGravity(Gravity.CENTER_HORIZONTAL);
		Box.setPadding(Dp(32), Dp(64), Dp(32), Dp(24));
		ImageView Picture = new ImageView(this);
		Picture.setImageResource(R.drawable.ic_note);
		Picture.setImageTintList(ColorStateList.valueOf(Color.WHITE));
		Picture.setPadding(Dp(26), Dp(26), Dp(26), Dp(26));
		Picture.setBackground(Look.Gradient(Look.Brand, Dp(48), GradientDrawable.Orientation.TL_BR));
		Box.addView(Picture, new LinearLayout.LayoutParams(Dp(96), Dp(96)));
		boolean Allowed = HasPermission();
		TextView Heading = Look.Text(this, Allowed ? "Your music lives here" : "Let Starfetch Music see your songs", 22, Color.WHITE, 800);
		Heading.setGravity(Gravity.CENTER);
		Heading.setPadding(0, Dp(24), 0, Dp(10));
		Box.addView(Heading);
		TextView Line = Look.Text(this, Allowed ? "Save an album or playlist from a link, or copy MP3s onto your phone. They show up here automatically." : "It needs permission to find the music on your phone.", 15, Muted, 450);
		Line.setGravity(Gravity.CENTER);
		Line.setLineSpacing(Dp(3), 1);
		Line.setPadding(0, 0, 0, Dp(24));
		Box.addView(Line);
		TextView Action = Look.Button(this, Allowed ? "Add music" : "Allow access", Allowed ? R.drawable.ic_download : 0, true);
		Action.setOnClickListener(Target -> {
			if (HasPermission()) ShowTab(3);
			else AskPermission();
		});
		Box.addView(Action);
		return Box;
	}

	// --> Sources: albums, playlists, artists and liked songs <--
	static final class Source {
		String Kind;
		String Name;
		String Sub;
		String Key;
		List<Song> Items;
		Playlists.Playlist Entry;
	}

	private Source AlbumSource(Library.AlbumGroup Group) {
		Source Item = new Source();
		Item.Kind = "Album";
		Item.Name = Group.Name;
		Item.Sub = Group.Artist;
		Item.Key = String.valueOf(Group.Id);
		Item.Items = Group.Songs;
		return Item;
	}

	private Source PlaylistSource(Playlists.Playlist Entry) {
		Source Item = new Source();
		Item.Kind = "Playlist";
		Item.Name = Entry.Name;
		Item.Items = Songs.Resolve(Entry.Paths);
		Item.Sub = "Playlist - " + Count(Item.Items.size());
		Item.Key = Entry.Id;
		Item.Entry = Entry;
		return Item;
	}

	private Source ArtistSource(Library.ArtistGroup Person) {
		Source Item = new Source();
		Item.Kind = "Artist";
		Item.Name = Person.Name;
		Item.Sub = "Artist";
		Item.Key = Person.Name;
		Item.Items = Person.Songs;
		return Item;
	}

	private Source LikedSource() {
		Source Item = new Source();
		Item.Kind = "Liked";
		Item.Name = "Liked songs";
		Item.Items = Songs.Resolve(Lists.Liked);
		Item.Sub = "Playlist - " + Count(Item.Items.size());
		Item.Key = "Liked";
		return Item;
	}

	private Source Resolve(String Kind, String Name, String Key) {
		if (Kind.equals("Liked")) return Lists.Liked.isEmpty() ? null : LikedSource();
		if (Kind.equals("Playlist")) {
			Playlists.Playlist Entry = Lists.Find(Key);
			return Entry == null ? null : PlaylistSource(Entry);
		}

		if (Kind.equals("Album")) {
			try {
				Library.AlbumGroup Group = Songs.AlbumById(Long.parseLong(Key));
				return Group == null ? null : AlbumSource(Group);
			} catch (NumberFormatException Error) {
				return null;
			}
		}

		if (Kind.equals("Artist")) {
			for (Library.ArtistGroup Person : Songs.Artists) {
				if (Person.Name.equals(Key)) return ArtistSource(Person);
			}
		}

		return null;
	}

	private void AddUnique(List<Source> Into, Source Item) {
		if (Item == null) return;

		for (Source Other : Into) {
			if (Other.Kind.equals(Item.Kind) && Other.Key.equals(Item.Key)) return;
		}

		Into.add(Item);
	}

	private ImageView Cover(Source Item, int Radius) {
		ImageView Picture = Look.Art(this, Radius);
		if (Item.Kind.equals("Liked")) {
			Picture.setImageResource(R.drawable.ic_heart);
			Picture.setImageTintList(ColorStateList.valueOf(Color.WHITE));
			Picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
			Picture.setBackground(Look.Gradient(Look.LikedColors, Dp(Radius), GradientDrawable.Orientation.TL_BR));
			Picture.post(() -> {
				int Inset = Picture.getWidth() / 3;
				Picture.setPadding(Inset, Inset, Inset, Inset);
			});
			return Picture;
		}

		int Placeholder = Item.Kind.equals("Artist") ? R.drawable.ic_person : Item.Kind.equals("Playlist") ? R.drawable.ic_playlist : R.drawable.ic_album;
		if (Item.Items.isEmpty()) Look.Placeholder(Picture, Placeholder);
		else Art.Into(Picture, Item.Items.get(0), 400, Placeholder);
		return Picture;
	}

	private void Open(Source Item) {
		Stack.add(BuildDetail(Item));
		Motion = 1;
		ShowContent();
	}

	private void Reopen(Source Item) {
		// --> Note: rebuilds the page on top (after a rename or a change to a playlist) without stacking a copy
		if (!Stack.isEmpty()) Stack.remove(Stack.size() - 1);
		Source Fresh = Item.Kind.equals("Playlist") ? (Item.Entry == null ? null : PlaylistSource(Item.Entry)) : Item.Kind.equals("Liked") ? LikedSource() : Item;
		if (Fresh != null) Stack.add(BuildDetail(Fresh));
		ShowContent();
	}

	private void Play(Source Item, int Start, boolean Shuffled) {
		if (Item.Items.isEmpty()) return;

		Music.PlayFrom(Item.Items, Start, Shuffled, Item.Kind, Item.Name, Item.Key);
	}

	// --> Album, playlist, artist and liked songs pages <--
	private View BuildDetail(Source Item) {
		ListView Rows = MakeList();
		LinearLayout Head = new LinearLayout(this);
		Head.setOrientation(LinearLayout.VERTICAL);
		Head.setPadding(0, 0, 0, Dp(8));
		Head.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { Look.Mix(Look.Surface, Accent, 0.22f), Bg }));

		LinearLayout Bar = new LinearLayout(this);
		Bar.setGravity(Gravity.CENTER_VERTICAL);
		Bar.setPadding(Dp(4), Dp(4), Dp(4), 0);
		ImageView Back = Look.Icon(this, R.drawable.ic_arrow_back, 24, Color.WHITE);
		Back.setOnClickListener(Target -> onBackPressed());
		Bar.addView(Back);
		Head.addView(Bar);

		boolean Round = Item.Kind.equals("Artist");
		ImageView Cover = Cover(Item, Round ? 118 : 6);
		Cover.setElevation(Dp(18));
		LinearLayout.LayoutParams CoverPlace = new LinearLayout.LayoutParams(Dp(236), Dp(236));
		CoverPlace.gravity = Gravity.CENTER_HORIZONTAL;
		CoverPlace.topMargin = Dp(8);
		CoverPlace.bottomMargin = Dp(22);
		Head.addView(Cover, CoverPlace);

		TextView Title = Look.Text(this, Item.Name, 26, Color.WHITE, 800);
		Title.setMaxLines(2);
		Title.setEllipsize(TextUtils.TruncateAt.END);
		Title.setPadding(Dp(16), 0, Dp(16), 0);
		Head.addView(Title);
		String Owner = Item.Kind.equals("Album") ? Item.Sub : Item.Kind.equals("Artist") ? "" : "Your playlist";
		if (!Owner.isEmpty()) {
			TextView By = Look.Line(this, Owner, 14, Color.WHITE, 700);
			By.setPadding(Dp(16), Dp(10), Dp(16), 0);
			Head.addView(By);
		}

		String Kind = Item.Kind.equals("Liked") ? "Playlist" : Item.Kind;
		TextView Meta = Look.Line(this, Kind + " - " + Count(Item.Items.size()) + (Item.Items.isEmpty() ? "" : " - " + Library.LengthText(Item.Items)), 13, Muted, 500);
		Meta.setPadding(Dp(16), Dp(6), Dp(16), 0);
		Head.addView(Meta);

		LinearLayout Actions = new LinearLayout(this);
		Actions.setGravity(Gravity.CENTER_VERTICAL);
		Actions.setPadding(Dp(6), Dp(6), Dp(16), Dp(6));
		ImageView AddTo = Look.Icon(this, R.drawable.ic_add_circle, 26, Muted);
		AddTo.setOnClickListener(Target -> PickPlaylist(Item.Items));
		ImageView More = Look.Icon(this, R.drawable.ic_more, 24, Muted);
		More.setOnClickListener(Target -> SourceMenu(Item));
		Actions.addView(AddTo);
		Actions.addView(More);
		Actions.addView(Look.Gap(this, -1, 1));
		ImageView Shuffle = Look.Icon(this, R.drawable.ic_shuffle, 26, Muted);
		Shuffle.setOnClickListener(Target -> Play(Item, 0, true));
		Actions.addView(Shuffle);
		View PlayAll = Look.PlayCircle(this, 56, false);
		PlayAll.setOnClickListener(Target -> {
			if (IsPlayingFrom(Item)) Music.Toggle();
			else Play(Item, 0, false);
		});
		LinearLayout.LayoutParams PlayPlace = new LinearLayout.LayoutParams(Dp(56), Dp(56));
		PlayPlace.leftMargin = Dp(8);
		Actions.addView(PlayAll, PlayPlace);
		Head.addView(Actions);

		if (Item.Items.isEmpty()) {
			TextView Line = Look.Text(this, Item.Kind.equals("Liked") ? "Songs you like show up here. Tap the heart on any song." : "Nothing here yet. Use ⋮ → Add to playlist on any song.", 14, Muted, 450);
			Line.setGravity(Gravity.CENTER);
			Line.setPadding(Dp(32), Dp(32), Dp(32), 0);
			Head.addView(Line);
		}

		Rows.addHeaderView(Head, null, false);
		List<Entry> Tracks = new ArrayList<>();
		boolean Numbered = Item.Kind.equals("Album");
		for (int Index = 0; Index < Item.Items.size(); Index++) {
			Song Track = Item.Items.get(Index);
			int Position = Index;
			Entry Row = SongEntry(Track, () -> Play(Item, Position, false), Item);
			if (Numbered) Row.Number = Track.Track > 0 ? Track.Track : Index + 1;
			if (Numbered) Row.Sub = Track.Artist + (Track.Duration > 0 ? " - " + Song.Time(Track.Duration) : "");
			Tracks.add(Row);
		}

		RowAdapter Adapter = new RowAdapter(this, Tracks);
		Rows.setAdapter(Adapter);
		Rows.setTag(Adapter);
		Rows.setTag(R.id.page_color, Bg);
		if (!Item.Items.isEmpty()) {
			Art.Tint(this, Item.Items.get(0), Color -> {
				int Deep = Look.Darken(Color, 0.15f);
				Head.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { Deep, Look.Mix(Deep, Bg, 0.55f), Bg }));
				Rows.setTag(R.id.page_color, Deep);
				if (Content.getChildCount() > 0 && Content.getChildAt(0) == Rows) SetPageColor(Deep);
			});
		}

		return Rows;
	}

	private boolean IsPlayingFrom(Source Item) {
		return Music.Current() != null && Item.Kind.equals(Music.SourceKind) && Item.Key.equals(Music.SourceKey);
	}

	private void SourceMenu(Source Item) {
		Sheet Menu = new Sheet(this).Header(Item.Items.isEmpty() ? null : Item.Items.get(0), R.drawable.ic_playlist, Item.Name, Item.Kind.equals("Liked") ? "Playlist" : Item.Kind);
		if (!Item.Items.isEmpty()) {
			Menu.Add(R.drawable.ic_play, "Play", () -> Play(Item, 0, false));
			Menu.Add(R.drawable.ic_shuffle, "Shuffle play", () -> Play(Item, 0, true));
			Menu.Add(R.drawable.ic_queue, "Play next", () -> {
				Music.PlayNext(Item.Items);
				Toast.makeText(this, "Playing next", Toast.LENGTH_SHORT).show();
			});
			Menu.Add(R.drawable.ic_queue, "Add to queue", () -> {
				Music.AddToQueue(Item.Items);
				Toast.makeText(this, "Added to queue", Toast.LENGTH_SHORT).show();
			});
			Menu.Add(R.drawable.ic_playlist_add, "Add to playlist", () -> PickPlaylist(Item.Items));
		}

		if (Item.Kind.equals("Album") && !Item.Items.isEmpty()) Menu.Add(R.drawable.ic_edit, "Edit album info and cover", () -> EditSongs(Item.Items, true));
		if ((Item.Kind.equals("Album") || Item.Kind.equals("Artist")) && !Item.Items.isEmpty()) {
			Menu.Add(R.drawable.ic_hide, "Remove " + Count(Item.Items.size()) + " from library", () -> HideSongs(Item.Items));
			Menu.Add(R.drawable.ic_delete, "Delete " + Count(Item.Items.size()) + " from phone", () -> DeleteSongs(Item.Items));
		}

		if (Item.Kind.equals("Artist") && !Item.Items.isEmpty()) Menu.Add(R.drawable.ic_person, Item.Name.equals("Unknown artist") ? "Set the artist for these songs" : "Change the artist for these songs", () -> EditSongs(Item.Items, true));
		if (Item.Kind.equals("Playlist") && Item.Entry != null) {
			Menu.Add(R.drawable.ic_edit, "Rename", () -> AskName("Rename playlist", Item.Entry.Name, Name -> {
				Lists.Rename(Item.Entry, Name);
				if (!Stack.isEmpty()) Reopen(Item);
				else ShowContent();
			}));
			Menu.Add(R.drawable.ic_close, "Delete playlist", () -> new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
					.setTitle("Delete " + Item.Entry.Name + "?")
					.setMessage("The songs stay on your phone. Only the playlist goes.")
					.setPositiveButton("Delete", (Dialog, Which) -> {
						Lists.Delete(Item.Entry);
						if (!Stack.isEmpty()) onBackPressed();
						else ShowContent();
					})
					.setNegativeButton("Cancel", null)
					.show());
		}

		Menu.Show();
	}

	// --> Search <--
	private View BuildSearch() {
		LinearLayout Page = new LinearLayout(this);
		Page.setOrientation(LinearLayout.VERTICAL);
		TextView Title = Look.Text(this, "Search", 26, Color.WHITE, 800);
		Title.setPadding(Dp(16), Dp(18), Dp(16), Dp(14));
		Page.addView(Title);
		EditText Box = SearchBox("What do you want to listen to?");
		LinearLayout.LayoutParams Place = new LinearLayout.LayoutParams(-1, Dp(48));
		Place.leftMargin = Dp(16);
		Place.rightMargin = Dp(16);
		Place.bottomMargin = Dp(8);
		Page.addView(Box, Place);
		ListView Rows = MakeList();
		RowAdapter Adapter = new RowAdapter(this, SearchEntries());
		Rows.setAdapter(Adapter);
		Rows.setTag(Adapter);
		LiveAdapters.add(Adapter);
		Page.addView(Rows, new LinearLayout.LayoutParams(-1, 0, 1));
		Box.addTextChangedListener(new SearchWatcher(this, Adapter));
		return Page;
	}

	private EditText SearchBox(String Hint) {
		EditText Box = new EditText(this);
		Box.setHint(Hint);
		Box.setText(Query);
		Box.setSelection(Query.length());
		Box.setSingleLine(true);
		Box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
		Box.setTextColor(Bg);
		Box.setHintTextColor(Look.Faint);
		Box.setTextSize(15);
		Box.setTypeface(Look.Font(this, 600));
		Box.setBackground(Look.Round(Color.WHITE, Dp(8)));
		Box.setPadding(Dp(14), 0, Dp(14), 0);
		android.graphics.drawable.Drawable Lens = getDrawable(R.drawable.ic_search);
		if (Lens != null) {
			Lens = Lens.mutate();
			Lens.setTint(Bg);
			Lens.setBounds(0, 0, Dp(22), Dp(22));
			Box.setCompoundDrawables(Lens, null, null, null);
			Box.setCompoundDrawablePadding(Dp(10));
		}

		Box.setOnEditorActionListener((View, Action, Key) -> {
			HideKeyboard();
			return true;
		});
		return Box;
	}

	private List<Entry> SearchEntries() {
		List<Entry> Result = new ArrayList<>();
		String Needle = Query.toLowerCase(Locale.ROOT).trim();
		if (Needle.isEmpty()) {
			if (Songs.Artists.isEmpty()) return Result;

			Result.add(Entry.Header("Browse your artists"));
			for (Library.ArtistGroup Person : Songs.Artists) Result.add(SourceEntry(ArtistSource(Person)));
			return Result;
		}

		List<Entry> Found = new ArrayList<>();
		for (Song Item : Songs.Songs) {
			if (Found.size() >= 20) break;
			if (Item.Search.contains(Needle)) Found.add(SongEntry(Item, null, null));
		}

		if (!Found.isEmpty()) {
			Result.add(Entry.Header("Songs"));
			for (Entry Row : Found) {
				Song Item = Row.Item;
				List<Song> Matches = new ArrayList<>();
				for (Entry Other : Found) Matches.add(Other.Item);
				int Position = Matches.indexOf(Item);
				Row.Open = () -> Music.PlayFrom(Matches, Position, false, "Search", "\"" + Query.trim() + "\"", Query.trim());
				Result.add(Row);
			}
		}

		Section(Result, "Artists", Needle, Songs.Artists.size(), Index -> {
			Library.ArtistGroup Person = Songs.Artists.get(Index);
			return Person.Search.contains(Needle) ? ArtistSource(Person) : null;
		});
		Section(Result, "Albums", Needle, Songs.Albums.size(), Index -> {
			Library.AlbumGroup Group = Songs.Albums.get(Index);
			return Group.Search.contains(Needle) ? AlbumSource(Group) : null;
		});
		Section(Result, "Playlists", Needle, Lists.All.size(), Index -> {
			Playlists.Playlist Entry = Lists.All.get(Index);
			return Entry.Name.toLowerCase(Locale.ROOT).contains(Needle) ? PlaylistSource(Entry) : null;
		});
		if (Result.isEmpty()) Result.add(Entry.Header("Nothing found for \"" + Query.trim() + "\""));
		return Result;
	}

	interface Pick {
		Source At(int Index);
	}

	private void Section(List<Entry> Into, String Title, String Needle, int Size, Pick Picker) {
		List<Entry> Found = new ArrayList<>();
		for (int Index = 0; Index < Size && Found.size() < 10; Index++) {
			Source Item = Picker.At(Index);
			if (Item != null) Found.add(SourceEntry(Item));
		}

		if (Found.isEmpty()) return;

		Into.add(Entry.Header(Title));
		Into.addAll(Found);
	}

	static final class SearchWatcher implements TextWatcher {
		private final MusicActivity Owner;
		private final RowAdapter Adapter;

		SearchWatcher(MusicActivity Owner, RowAdapter Adapter) {
			this.Owner = Owner;
			this.Adapter = Adapter;
		}

		@Override
		public void beforeTextChanged(CharSequence Text, int Start, int Count, int After) {
		}

		@Override
		public void onTextChanged(CharSequence Text, int Start, int Before, int Count) {
		}

		@Override
		public void afterTextChanged(Editable Text) {
			// --> Note: updates the results in place, so the search box and keyboard stay put
			Owner.Query = Text.toString();
			Adapter.Replace(Owner.SearchEntries());
		}
	}

	// --> Your library <--
	private View BuildLibrary() {
		LinearLayout Page = new LinearLayout(this);
		Page.setOrientation(LinearLayout.VERTICAL);
		LinearLayout Top = new LinearLayout(this);
		Top.setGravity(Gravity.CENTER_VERTICAL);
		Top.setPadding(Dp(16), Dp(14), Dp(8), Dp(10));
		Top.addView(Look.Text(this, "Your library", 26, Color.WHITE, 800), new LinearLayout.LayoutParams(0, -2, 1));
		ImageView New = Look.Icon(this, R.drawable.ic_add, 26, Color.WHITE);
		New.setOnClickListener(Target -> AskName("New playlist", "", Name -> {
			Playlists.Playlist Made = Lists.Create(Name, null);
			Open(PlaylistSource(Made));
		}));
		Top.addView(New);
		Page.addView(Top);

		HorizontalScrollView ChipScroller = new HorizontalScrollView(this);
		ChipScroller.setHorizontalScrollBarEnabled(false);
		LinearLayout Chips = new LinearLayout(this);
		Chips.setPadding(Dp(16), 0, Dp(16), Dp(6));
		for (int Index = 0; Index < Shelves.length; Index++) {
			int Which = Index;
			TextView Chip = Look.Pill(this, Shelves[Index], Index == Shelf);
			Chip.setOnClickListener(Target -> {
				Shelf = Which;
				ShowContent();
			});
			LinearLayout.LayoutParams Place = new LinearLayout.LayoutParams(-2, -2);
			Place.rightMargin = Dp(8);
			Chips.addView(Chip, Place);
		}

		ChipScroller.addView(Chips);
		Page.addView(ChipScroller);

		if (Shelf == 1 || Shelf == 3) {
			TextView Order = Look.Text(this, Newest ? "Recently added" : "Alphabetical", 13, Color.WHITE, 600);
			android.graphics.drawable.Drawable Arrows = getDrawable(R.drawable.ic_sort);
			if (Arrows != null) {
				Arrows = Arrows.mutate();
				Arrows.setTint(Color.WHITE);
				Arrows.setBounds(0, 0, Dp(16), Dp(16));
				Order.setCompoundDrawables(Arrows, null, null, null);
				Order.setCompoundDrawablePadding(Dp(6));
			}

			Order.setPadding(Dp(16), Dp(10), Dp(16), Dp(4));
			Order.setOnClickListener(Target -> {
				Newest = !Newest;
				ShowContent();
			});
			Page.addView(Order, new LinearLayout.LayoutParams(-2, -2));
		}

		if (Songs.Songs.isEmpty() && Shelf != 0) {
			Page.addView(Empty());
			return Page;
		}

		List<Entry> Items = new ArrayList<>();
		if (Shelf == 0) {
			Items.add(SourceEntry(LikedSource()));
			for (Playlists.Playlist Entry : Lists.All) Items.add(SourceEntry(PlaylistSource(Entry)));
		} else if (Shelf == 1) {
			List<Library.AlbumGroup> Albums = Newest ? RecentAlbums(Integer.MAX_VALUE) : Songs.Albums;
			for (Library.AlbumGroup Group : Albums) Items.add(SourceEntry(AlbumSource(Group)));
		} else if (Shelf == 2) {
			for (Library.ArtistGroup Person : Songs.Artists) Items.add(SourceEntry(ArtistSource(Person)));
		} else {
			List<Song> Sorted = new ArrayList<>(Songs.Songs);
			if (Newest) Collections.sort(Sorted, (A, B) -> Long.compare(B.Added, A.Added));
			Source All = new Source();
			All.Kind = "Songs";
			All.Name = "All songs";
			All.Key = "Songs";
			All.Items = Sorted;
			for (int Index = 0; Index < Sorted.size(); Index++) {
				int Position = Index;
				Items.add(SongEntry(Sorted.get(Index), () -> Play(All, Position, false), null));
			}
		}

		ListView Rows = MakeList();
		if (Shelf == 3 && !Songs.Songs.isEmpty()) {
			LinearLayout Buttons = new LinearLayout(this);
			Buttons.setPadding(Dp(16), Dp(6), Dp(16), Dp(10));
			TextView ShuffleAll = Look.Button(this, "Shuffle", R.drawable.ic_shuffle, true);
			ShuffleAll.setOnClickListener(Target -> ShuffleEverything());
			TextView PlayAll = Look.Button(this, "Play", R.drawable.ic_play, false);
			PlayAll.setOnClickListener(Target -> {
				List<Song> Sorted = new ArrayList<>(Songs.Songs);
				if (Newest) Collections.sort(Sorted, (A, B) -> Long.compare(B.Added, A.Added));
				Music.PlayFrom(Sorted, 0, false, "Songs", "All songs", "Songs");
			});
			Buttons.addView(ShuffleAll, new LinearLayout.LayoutParams(0, -2, 1));
			Buttons.addView(Look.Gap(this, 10, 1));
			Buttons.addView(PlayAll, new LinearLayout.LayoutParams(0, -2, 1));
			Rows.addHeaderView(Buttons, null, false);
		}

		RowAdapter Adapter = new RowAdapter(this, Items);
		Rows.setAdapter(Adapter);
		Rows.setTag(Adapter);
		LiveAdapters.add(Adapter);
		Page.addView(Rows, new LinearLayout.LayoutParams(-1, 0, 1));
		return Page;
	}

	private void ShuffleEverything() {
		if (Songs.Songs.isEmpty()) return;

		Music.PlayFrom(Songs.Songs, 0, true, "Songs", "All songs", "Songs");
		Toast.makeText(this, "Shuffling " + Count(Songs.Songs.size()), Toast.LENGTH_SHORT).show();
	}

	// --> Rows used by every list <--
	static final class Entry {
		boolean Header;
		String Title;
		String Sub;
		Song Item;
		Source From;
		Source Opens;
		int Number;
		Runnable Open;

		static Entry Header(String Title) {
			Entry Row = new Entry();
			Row.Header = true;
			Row.Title = Title;
			return Row;
		}
	}

	private Entry SongEntry(Song Item, Runnable Open, Source From) {
		Entry Row = new Entry();
		Row.Title = Item.Title;
		// --> Note: the song's length sits right after the artist's name
		Row.Sub = Item.Artist + (Item.Duration > 0 ? " - " + Song.Time(Item.Duration) : "") + " - " + Item.Album;
		Row.Item = Item;
		Row.From = From;
		Row.Open = Open;
		return Row;
	}

	private Entry SourceEntry(Source Item) {
		Entry Row = new Entry();
		Row.Title = Item.Name;
		Row.Sub = Item.Kind.equals("Album") ? "Album - " + Item.Sub : Item.Sub;
		Row.Opens = Item;
		Row.Open = () -> Open(Item);
		return Row;
	}

	static final class RowAdapter extends BaseAdapter {
		private final MusicActivity Owner;
		private List<Entry> Items;

		RowAdapter(MusicActivity Owner, List<Entry> Items) {
			this.Owner = Owner;
			this.Items = Items;
		}

		void Replace(List<Entry> Fresh) {
			Items = Fresh;
			notifyDataSetChanged();
		}

		List<Entry> Rows() {
			return Items;
		}

		@Override
		public int getCount() {
			return Items.size();
		}

		@Override
		public Object getItem(int Position) {
			return Items.get(Position);
		}

		@Override
		public long getItemId(int Position) {
			return Position;
		}

		@Override
		public int getViewTypeCount() {
			return 2;
		}

		@Override
		public int getItemViewType(int Position) {
			return Items.get(Position).Header ? 0 : 1;
		}

		@Override
		public boolean isEnabled(int Position) {
			return false;
		}

		@Override
		public View getView(int Position, View Recycled, ViewGroup Parent) {
			Entry Row = Items.get(Position);
			if (Row.Header) {
				TextView Heading = Recycled instanceof TextView ? (TextView) Recycled : Look.Text(Owner, "", 18, Color.WHITE, 750);
				Heading.setText(Row.Title);
				Heading.setPadding(Owner.Dp(16), Owner.Dp(Position == 0 ? 10 : 22), Owner.Dp(16), Owner.Dp(8));
				return Heading;
			}

			RowView View = Recycled instanceof RowView ? (RowView) Recycled : new RowView(Owner);
			View.Fill(Row);
			return View;
		}
	}

	static final class RowView extends LinearLayout {
		final MusicActivity Owner;
		final TextView Number;
		final Look.Bars Playing;
		final ImageView Cover;
		final TextView Title;
		final TextView Sub;
		final ImageView Liked;
		final ImageView More;
		final ImageView Check;

		RowView(MusicActivity Owner) {
			super(Owner);
			this.Owner = Owner;
			setGravity(Gravity.CENTER_VERTICAL);
			setPadding(Owner.Dp(16), Owner.Dp(7), Owner.Dp(4), Owner.Dp(7));
			setLayoutParams(new AbsListView.LayoutParams(-1, -2));
			Look.Press(this);
			Number = Look.Text(Owner, "", 14, Muted, 500);
			Number.setGravity(Gravity.CENTER);
			Number.setFontFeatureSettings("tnum");
			addView(Number, new LinearLayout.LayoutParams(Owner.Dp(22), -2));
			Playing = new Look.Bars(Owner);
			LinearLayout.LayoutParams BarsPlace = new LinearLayout.LayoutParams(Owner.Dp(14), Owner.Dp(14));
			BarsPlace.leftMargin = Owner.Dp(4);
			BarsPlace.rightMargin = Owner.Dp(4);
			addView(Playing, BarsPlace);
			Cover = Look.Art(Owner, 4);
			addView(Cover, new LinearLayout.LayoutParams(Owner.Dp(52), Owner.Dp(52)));
			LinearLayout Words = new LinearLayout(Owner);
			Words.setOrientation(VERTICAL);
			Words.setPadding(Owner.Dp(13), 0, Owner.Dp(4), 0);
			Title = Look.Line(Owner, "", 15, Color.WHITE, 550);
			Sub = Look.Line(Owner, "", 13, Muted, 450);
			Sub.setPadding(0, Owner.Dp(4), 0, 0);
			Words.addView(Title);
			Words.addView(Sub);
			addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
			Liked = new ImageView(Owner);
			Liked.setImageResource(R.drawable.ic_heart);
			Liked.setImageTintList(ColorStateList.valueOf(Accent));
			addView(Liked, new LinearLayout.LayoutParams(Owner.Dp(16), Owner.Dp(16)));
			More = Look.Icon(Owner, R.drawable.ic_more, 20, Muted);
			addView(More);
			Check = new ImageView(Owner);
			Check.setPadding(Owner.Dp(3), Owner.Dp(3), Owner.Dp(3), Owner.Dp(3));
			LinearLayout.LayoutParams CheckPlace = new LinearLayout.LayoutParams(Owner.Dp(24), Owner.Dp(24));
			CheckPlace.leftMargin = Owner.Dp(10);
			CheckPlace.rightMargin = Owner.Dp(12);
			addView(Check, CheckPlace);
		}

		void Fill(Entry Row) {
			boolean IsSong = Row.Item != null;
			Song Current = Owner.Music.Current();
			boolean Now = IsSong && Current != null && Current.Id == Row.Item.Id;
			boolean Numbered = Row.Number > 0;
			Title.setText(Row.Title);
			Title.setTextColor(Now ? Accent : Color.WHITE);
			Sub.setText(Row.Sub);
			Number.setVisibility(Numbered && !Now ? VISIBLE : GONE);
			Number.setText(String.valueOf(Row.Number));
			Playing.setVisibility(Numbered && Now ? VISIBLE : GONE);
			Playing.SetMoving(Now && Owner.Music.IsPlaying());
			Cover.setVisibility(Numbered ? GONE : VISIBLE);
			setPadding(Owner.Dp(Numbered ? 10 : 16), Owner.Dp(Numbered ? 10 : 7), Owner.Dp(4), Owner.Dp(Numbered ? 10 : 7));
			if (!Numbered) {
				boolean Round = Row.Opens != null && Row.Opens.Kind.equals("Artist");
				Cover.setBackground(Look.Round(Look.Raised, Round ? Owner.Dp(26) : Owner.Dp(4)));
				if (Row.Opens != null && Row.Opens.Kind.equals("Liked")) {
					Cover.setTag(null);
					Cover.setImageResource(R.drawable.ic_heart);
					Cover.setImageTintList(ColorStateList.valueOf(Color.WHITE));
					Cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
					Cover.setPadding(Owner.Dp(15), Owner.Dp(15), Owner.Dp(15), Owner.Dp(15));
					Cover.setBackground(Look.Gradient(Look.LikedColors, Owner.Dp(4), GradientDrawable.Orientation.TL_BR));
				} else {
					Song Picture = IsSong ? Row.Item : Row.Opens.Items.isEmpty() ? null : Row.Opens.Items.get(0);
					int Placeholder = Row.Opens == null ? R.drawable.ic_note : Row.Opens.Kind.equals("Artist") ? R.drawable.ic_person : Row.Opens.Kind.equals("Playlist") ? R.drawable.ic_playlist : R.drawable.ic_album;
					if (Picture == null) Look.Placeholder(Cover, Placeholder);
					else Art.Into(Cover, Picture, 160, Placeholder);
				}
			}

			Liked.setVisibility(IsSong && Owner.Lists.IsLiked(Row.Item.Path) ? VISIBLE : GONE);
			// --> Note: while picking, songs show a tick circle instead of the menu button, and picked ones are tinted
			boolean Picking = IsSong && !Owner.Picked.isEmpty();
			boolean Chosen = Picking && Owner.Picked.containsKey(Row.Item.Path);
			Check.setVisibility(Picking ? VISIBLE : GONE);
			if (Picking) {
				GradientDrawable Ring = new GradientDrawable();
				Ring.setShape(GradientDrawable.OVAL);
				if (Chosen) Ring.setColor(Accent);
				else Ring.setStroke(Owner.Dp(2), Muted);
				Check.setBackground(Ring);
				Check.setImageResource(Chosen ? R.drawable.ic_check : 0);
				Check.setImageTintList(ColorStateList.valueOf(Look.Bg));
			}

			setBackground(Chosen ? Look.Round((Accent & 0x00FFFFFF) | 0x26000000, Owner.Dp(8)) : null);
			More.setVisibility(Picking ? GONE : VISIBLE);
			More.setOnClickListener(Target -> {
				if (IsSong) Owner.SongMenu(Row.Item, Row.From);
				else Owner.SourceMenu(Row.Opens);
			});
			setOnClickListener(Target -> {
				if (IsSong && !Owner.Picked.isEmpty()) Owner.TogglePick(Row.Item);
				else if (Row.Open != null) Row.Open.run();
			});
			setOnLongClickListener(Target -> {
				// --> Note: long-press a song to start picking several; albums, artists and playlists still open their menu
				if (IsSong) Owner.TogglePick(Row.Item);
				else Owner.SourceMenu(Row.Opens);
				return true;
			});
		}
	}

	// --> Song menu <--
	public void SongMenu(Song Item, Source From) {
		boolean Liked = Lists.IsLiked(Item.Path);
		Sheet Menu = new Sheet(this).Header(Item, R.drawable.ic_note, Item.Title, Item.Artist + " - " + Item.Album);
		Menu.Add(Liked ? R.drawable.ic_heart : R.drawable.ic_heart_outline, Liked ? "Remove from Liked songs" : "Add to Liked songs", () -> ToggleLike(Item));
		Menu.Add(R.drawable.ic_playlist_add, "Add to playlist", () -> PickPlaylist(Collections.singletonList(Item)));
		if (Sync.Paired(this) && Item.Id >= 0) {
			Menu.Add(R.drawable.ic_download, "Send to " + Sync.PcName(this), () -> {
				Sync.SendToPc(this, Item);
				Toast.makeText(this, "Sending " + Item.Title + " to " + Sync.PcName(this) + "…", Toast.LENGTH_SHORT).show();
			});
		}

		Menu.Add(R.drawable.ic_queue, "Play next", () -> {
			Music.PlayNext(Collections.singletonList(Item));
			Toast.makeText(this, "Playing next", Toast.LENGTH_SHORT).show();
		});
		Menu.Add(R.drawable.ic_queue, "Add to queue", () -> {
			Music.AddToQueue(Collections.singletonList(Item));
			Toast.makeText(this, "Added to queue", Toast.LENGTH_SHORT).show();
		});
		Menu.Add(R.drawable.ic_edit, "Edit song info and cover", () -> EditSongs(Collections.singletonList(Item), false));
		Menu.Add(R.drawable.ic_hide, "Remove from library", () -> HideSongs(Collections.singletonList(Item)));
		Menu.Add(R.drawable.ic_delete, "Delete from phone", () -> DeleteSongs(Collections.singletonList(Item)));
		Library.AlbumGroup Group = Songs.AlbumOf(Item);
		if (Group != null && !(From != null && From.Kind.equals("Album"))) Menu.Add(R.drawable.ic_album, "Go to album", () -> {
			ShowNow(false);
			Open(AlbumSource(Group));
		});
		Library.ArtistGroup Person = Songs.ArtistOf(Item);
		if (Person != null && !(From != null && From.Kind.equals("Artist"))) Menu.Add(R.drawable.ic_person, "Go to artist", () -> {
			ShowNow(false);
			Open(ArtistSource(Person));
		});
		if (From != null && From.Kind.equals("Playlist") && From.Entry != null) {
			Menu.Add(R.drawable.ic_up, "Move up", () -> {
				Lists.Move(From.Entry, Item.Path, -1);
				Reopen(From);
			});
			Menu.Add(R.drawable.ic_down, "Move down", () -> {
				Lists.Move(From.Entry, Item.Path, 1);
				Reopen(From);
			});
			Menu.Add(R.drawable.ic_close, "Remove from this playlist", () -> {
				Lists.Remove(From.Entry, Item.Path);
				Reopen(From);
			});
		}

		Menu.Show();
	}

	private void ToggleLike(Song Item) {
		boolean Now = Lists.ToggleLike(Item.Path);
		Toast.makeText(this, Now ? "Added to Liked songs" : "Removed from Liked songs", Toast.LENGTH_SHORT).show();
		ShownSong = -1;
		RefreshPlayer();
		RefreshLists();
	}

	private void PickPlaylist(List<Song> Picked) {
		if (Picked.isEmpty()) return;

		List<String> Paths = new ArrayList<>();
		for (Song Item : Picked) Paths.add(Item.Path);
		Sheet Menu = new Sheet(this).Header(null, 0, "Add to playlist", Picked.size() == 1 ? Picked.get(0).Title : Count(Picked.size()));
		Menu.Add(R.drawable.ic_add, "New playlist", () -> AskName("New playlist", "", Name -> {
			Lists.Create(Name, Paths);
			Toast.makeText(this, "Made " + Name, Toast.LENGTH_SHORT).show();
			RefreshAfterPlaylistChange();
		}));
		for (Playlists.Playlist Entry : Lists.All) {
			Menu.Add(R.drawable.ic_playlist, Entry.Name, () -> {
				Lists.Add(Entry, Paths);
				Toast.makeText(this, "Added to " + Entry.Name, Toast.LENGTH_SHORT).show();
				RefreshAfterPlaylistChange();
			});
		}

		Menu.Show();
	}

	private void RefreshAfterPlaylistChange() {
		if (Stack.isEmpty() && (Tab == 0 || Tab == 2)) ShowContent();
	}

	// --> Editing song info and covers <--
	private ImageView EditPreview;
	private String EditCover;
	private boolean RebuildAfterLoad;
	private static final int CoverCode = 52;

	private void EditSongs(List<Song> Items, boolean Group) {
		// --> Note: fixes are kept by the app (the files aren't changed), and they show everywhere: albums, artists, lyrics lookups
		if (Items.isEmpty()) return;

		Song First = Items.get(0);
		AlertDialog.Builder Builder = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
		Context Themed = Builder.getContext();
		ScrollView Scroller = new ScrollView(Themed);
		LinearLayout Form = new LinearLayout(Themed);
		Form.setOrientation(LinearLayout.VERTICAL);
		Form.setPadding(Dp(22), Dp(12), Dp(22), Dp(4));
		Scroller.addView(Form);

		EditCover = null;
		LinearLayout CoverRow = new LinearLayout(Themed);
		CoverRow.setGravity(Gravity.CENTER_VERTICAL);
		EditPreview = Look.Art(Themed, 8);
		Art.Into(EditPreview, First, 300, R.drawable.ic_album);
		CoverRow.addView(EditPreview, new LinearLayout.LayoutParams(Dp(104), Dp(104)));
		LinearLayout CoverButtons = new LinearLayout(Themed);
		CoverButtons.setOrientation(LinearLayout.VERTICAL);
		CoverButtons.setPadding(Dp(14), 0, 0, 0);
		TextView FromFiles = EditLink(Themed, "Choose an image…");
		FromFiles.setOnClickListener(Target -> {
			Intent Chooser = new Intent(Intent.ACTION_OPEN_DOCUMENT);
			Chooser.addCategory(Intent.CATEGORY_OPENABLE);
			Chooser.setType("image/*");
			try {
				startActivityForResult(Chooser, CoverCode);
			} catch (Exception Error) {
				Toast.makeText(this, "No app can pick images here", Toast.LENGTH_SHORT).show();
			}
		});
		TextView FromLibrary = EditLink(Themed, "Use a cover from your library…");
		FromLibrary.setOnClickListener(Target -> PickLibraryCover());
		TextView NoCover = EditLink(Themed, "Use the song's own cover");
		NoCover.setOnClickListener(Target -> {
			EditCover = "";
			Look.Placeholder(EditPreview, R.drawable.ic_album);
			Toast.makeText(this, "The song's own cover comes back when you save", Toast.LENGTH_SHORT).show();
		});
		CoverButtons.addView(FromFiles);
		CoverButtons.addView(FromLibrary);
		CoverButtons.addView(NoCover);
		CoverRow.addView(CoverButtons, new LinearLayout.LayoutParams(0, -2, 1));
		Form.addView(CoverRow);

		List<String> ArtistNames = new ArrayList<>();
		for (Library.ArtistGroup Person : Songs.Artists) if (!Person.Name.equals("Unknown artist")) ArtistNames.add(Person.Name);
		List<String> AlbumNames = new ArrayList<>();
		for (Library.AlbumGroup Album : Songs.Albums) if (!AlbumNames.contains(Album.Name) && !Album.Name.equals("Unknown album")) AlbumNames.add(Album.Name);

		EditText TitleBox = null;
		if (!Group) {
			TitleBox = EditField(Themed, Form, "Song name", First.Title, null);
		}

		String SameArtist = First.Artist;
		String SameAlbum = First.Album;
		for (Song Item : Items) {
			if (!Item.Artist.equals(SameArtist)) SameArtist = "";
			if (!Item.Album.equals(SameAlbum)) SameAlbum = "";
		}

		if (SameArtist.equals("Unknown artist")) SameArtist = "";
		if (SameAlbum.equals("Unknown album")) SameAlbum = "";
		String Keep = Group ? "Leave empty to keep each song's own" : "Leave empty to use what the file says";
		EditText ArtistBox = EditField(Themed, Form, "Artist", SameArtist, ArtistNames);
		ArtistBox.setHint(Keep);
		EditText AlbumBox = EditField(Themed, Form, "Album", SameAlbum, AlbumNames);
		AlbumBox.setHint(Keep);
		EditText FinalTitle = TitleBox;
		boolean Any = false;
		for (Song Item : Items) Any |= Edits.Has(Item.Path);

		Builder.setTitle(Group ? "Edit " + Count(Items.size()) : "Edit song info")
				.setView(Scroller)
				.setPositiveButton("Save", (Shown, Which) -> {
					String Artist = ArtistBox.getText().toString().trim();
					String Album = AlbumBox.getText().toString().trim();
					for (Song Item : Items) {
						String Title = FinalTitle == null ? null : FinalTitle.getText().toString().trim();
						Edits.Set(Item.Path, Title, Group && Artist.isEmpty() ? null : Artist, Group && Album.isEmpty() ? null : Album, EditCover);
						Lyrics.Forget(Item.Id);
					}

					Edits.Commit();
					AfterEdit("Saved");
				})
				.setNegativeButton("Cancel", null);
		if (Any) Builder.setNeutralButton("Undo my changes", (Shown, Which) -> {
			for (Song Item : Items) {
				Edits.Reset(Item.Path);
				Lyrics.Forget(Item.Id);
			}

			AfterEdit("Back to the file's info");
		});
		Builder.show();
	}

	private void AfterEdit(String Message) {
		Toast.makeText(this, Message, Toast.LENGTH_SHORT).show();
		Art.Forget();
		RebuildAfterLoad = true;
		ShownSong = -1;
		LyricsSong = -1;
		LoadLibrary();
	}

	private TextView EditLink(Context Themed, String Label) {
		TextView Link = new TextView(Themed);
		Link.setText(Label);
		Link.setTextSize(14);
		Link.setTypeface(Look.Font(this, 650));
		Link.setTextColor(Accent);
		Link.setPadding(0, Dp(8), 0, Dp(8));
		Look.Press(Link);
		return Link;
	}

	private EditText EditField(Context Themed, LinearLayout Form, String Label, String Value, List<String> Suggestions) {
		TextView Name = new TextView(Themed);
		Name.setText(Label);
		Name.setTextSize(12.5f);
		Name.setTypeface(Look.Font(this, 650));
		Name.setPadding(Dp(4), Dp(16), 0, 0);
		Form.addView(Name);
		android.widget.AutoCompleteTextView Box = new android.widget.AutoCompleteTextView(Themed);
		Box.setText(Value);
		Box.setSingleLine(true);
		Box.setTypeface(Look.Font(this, 500));
		Box.setThreshold(1);
		Box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
		if (Suggestions != null) Box.setAdapter(new android.widget.ArrayAdapter<>(Themed, android.R.layout.simple_dropdown_item_1line, Suggestions));
		Form.addView(Box, new LinearLayout.LayoutParams(-1, -2));
		return Box;
	}

	private void PickLibraryCover() {
		// --> Note: borrows any album's cover; it's copied, so it stays even if that album is deleted later
		Sheet Menu = new Sheet(this).Header(null, 0, "Pick a cover", "From the albums in your library");
		for (Library.AlbumGroup Group : Songs.Albums) {
			Song Picture = Group.Songs.get(0);
			LinearLayout Row = new LinearLayout(this);
			Row.setGravity(Gravity.CENTER_VERTICAL);
			Row.setPadding(Dp(20), Dp(8), Dp(20), Dp(8));
			ImageView Cover = Look.Art(this, 4);
			Art.Into(Cover, Picture, 160, R.drawable.ic_album);
			Row.addView(Cover, new LinearLayout.LayoutParams(Dp(48), Dp(48)));
			LinearLayout Words = new LinearLayout(this);
			Words.setOrientation(LinearLayout.VERTICAL);
			Words.setPadding(Dp(12), 0, 0, 0);
			Words.addView(Look.Line(this, Group.Name, 15, Color.WHITE, 550));
			TextView Under = Look.Line(this, Group.Artist, 13, Muted, 450);
			Under.setPadding(0, Dp(3), 0, 0);
			Words.addView(Under);
			Row.addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
			Look.Press(Row);
			Row.setOnClickListener(Tap -> {
				Menu.Close();
				Context App = getApplicationContext();
				new Thread(() -> {
					android.graphics.Bitmap Found = Art.Load(App, Picture, 1000);
					String Saved = Found == null ? null : StoreCover(Found);
					Main.post(() -> UseCover(Saved, Found));
				}, "cover").start();
			});
			Menu.AddView(Row);
		}

		Menu.Show();
	}

	private String StoreCover(android.graphics.Bitmap Picture) {
		try {
			java.io.File Target = new java.io.File(new java.io.File(getFilesDir(), "covers"), java.util.UUID.randomUUID().toString() + ".jpg");
			Art.SaveCover(Picture, Target);
			return Target.getAbsolutePath();
		} catch (Exception Error) {
			return null;
		}
	}

	private void UseCover(String Saved, android.graphics.Bitmap Picture) {
		if (Saved == null || Picture == null) {
			Toast.makeText(this, "Couldn't use that picture", Toast.LENGTH_SHORT).show();
			return;
		}

		EditCover = Saved;
		if (EditPreview != null) {
			EditPreview.setTag(null);
			EditPreview.setPadding(0, 0, 0, 0);
			EditPreview.setImageTintList(null);
			EditPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
			EditPreview.setImageBitmap(Picture);
		}
	}

	@Override
	protected void onActivityResult(int Code, int Result, Intent Data) {
		super.onActivityResult(Code, Result, Data);
		if (Code == DeleteCode) {
			// --> Note: Android asked you to confirm deleting songs it doesn't let apps delete on their own
			List<Song> Gone = PendingDelete;
			PendingDelete = new ArrayList<>();
			if (Result == RESULT_OK) AfterRemove(Gone, "Deleted " + Count(Gone.size()));
			return;
		}

		if (Code != CoverCode || Result != RESULT_OK || Data == null || Data.getData() == null) return;

		android.net.Uri Picked = Data.getData();
		new Thread(() -> {
			android.graphics.Bitmap Found = null;
			try (java.io.InputStream In = getContentResolver().openInputStream(Picked)) {
				Found = In == null ? null : Art.DecodeStream(In, 1000);
			} catch (Exception Error) {
				Found = null;
			}

			android.graphics.Bitmap Picture = Found;
			String Saved = Picture == null ? null : StoreCover(Picture);
			Main.post(() -> UseCover(Saved, Picture));
		}, "cover").start();
	}

	interface NameDone {
		void Done(String Name);
	}

	private void AskName(String Heading, String Start, NameDone Then) {
		EditText Box = new EditText(this);
		Box.setText(Start);
		Box.setSelectAllOnFocus(true);
		Box.setSingleLine(true);
		Box.setTypeface(Look.Font(this, 500));
		FrameLayout Wrap = new FrameLayout(this);
		Wrap.setPadding(Dp(22), Dp(8), Dp(22), 0);
		Wrap.addView(Box);
		AlertDialog Dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
				.setTitle(Heading)
				.setView(Wrap)
				.setPositiveButton("Save", (Shown, Which) -> {
					String Name = Box.getText().toString().trim();
					if (!Name.isEmpty()) Then.Done(Name);
				})
				.setNegativeButton("Cancel", null)
				.create();
		Dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
		Dialog.show();
		Box.requestFocus();
	}

	// --> Add page <--
	private View BuildAdd() {
		ListView Rows = MakeList();
		LinearLayout Form = new LinearLayout(this);
		Form.setOrientation(LinearLayout.VERTICAL);
		Form.setPadding(Dp(16), Dp(14), Dp(16), 0);
		Form.addView(Look.Text(this, "Add music", 26, Color.WHITE, 800));
		TextView About = Look.Text(this, "Paste a link to a song, album or playlist.", 14, Muted, 450);
		About.setLineSpacing(Dp(3), 1);
		About.setPadding(0, Dp(10), 0, Dp(16));
		Form.addView(About);

		LinearLayout Card = new LinearLayout(this);
		Card.setOrientation(LinearLayout.VERTICAL);
		Card.setBackground(Look.Round(Look.Surface, Dp(14)));
		Card.setPadding(Dp(14), Dp(14), Dp(14), Dp(14));
		LinkBox = new EditText(this);
		LinkBox.setHint("Paste links here (one per line)");
		LinkBox.setHintTextColor(Look.Faint);
		LinkBox.setTextColor(Color.WHITE);
		LinkBox.setTextSize(15);
		LinkBox.setTypeface(Look.Font(this, 500));
		LinkBox.setMinLines(3);
		LinkBox.setGravity(Gravity.TOP);
		LinkBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_VARIATION_URI);
		LinkBox.setBackground(Look.Round(Look.Raised, Dp(10)));
		LinkBox.setPadding(Dp(14), Dp(12), Dp(14), Dp(12));
		if (PendingLink != null) {
			LinkBox.setText(PendingLink);
			PendingLink = null;
		}

		Card.addView(LinkBox, new LinearLayout.LayoutParams(-1, -2));
		MakeList = new CheckBox(this);
		MakeList.setText("Also make a playlist from it");
		MakeList.setTextColor(Color.WHITE);
		MakeList.setTypeface(Look.Font(this, 500));
		MakeList.setButtonTintList(ColorStateList.valueOf(Accent));
		MakeList.setChecked(true);
		MakeList.setPadding(Dp(6), Dp(10), 0, Dp(10));
		Card.addView(MakeList);
		LinearLayout Buttons = new LinearLayout(this);
		TextView Paste = Look.Button(this, "Paste", R.drawable.ic_paste, false);
		Paste.setOnClickListener(Target -> PasteLink());
		TextView Save = Look.Button(this, "Download", R.drawable.ic_download, true);
		Save.setOnClickListener(Target -> StartDownload());
		Buttons.addView(Paste, new LinearLayout.LayoutParams(0, -2, 1));
		Buttons.addView(Look.Gap(this, 10, 1));
		Buttons.addView(Save, new LinearLayout.LayoutParams(0, -2, 1));
		Card.addView(Buttons);
		Form.addView(Card);

		TextView Where = Look.Text(this, "YouTube, SoundCloud, Bandcamp and more. Not Spotify or Apple Music. Saved to Download/Starfetch/Music.", 12.5f, Look.Faint, 450);
		Where.setLineSpacing(Dp(2), 1);
		Where.setPadding(Dp(4), Dp(12), Dp(4), Dp(4));
		Form.addView(Where);
		EngineLine = Look.Text(this, "", 13, Accent, 600);
		EngineLine.setPadding(Dp(4), Dp(8), 0, Dp(4));
		Form.addView(EngineLine);

		LinearLayout Heading = new LinearLayout(this);
		Heading.setGravity(Gravity.CENTER_VERTICAL);
		Heading.setPadding(0, Dp(16), 0, Dp(8));
		Heading.addView(Look.Text(this, "Downloads", 18, Color.WHITE, 750), new LinearLayout.LayoutParams(0, -2, 1));
		TextView ClearDone = Look.Pill(this, "Clear finished", false);
		ClearDone.setOnClickListener(Target -> Downloads.Clear());
		Heading.addView(ClearDone);
		Form.addView(Heading);

		Rows.addHeaderView(Form, null, false);
		Jobs = new JobAdapter(this);
		Rows.setAdapter(Jobs);
		LiveAdapters.add(Jobs);
		Changed();
		return Rows;
	}

	private void PasteLink() {
		ClipboardManager Board = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
		ClipData Clip = Board == null ? null : Board.getPrimaryClip();
		if (Clip == null || Clip.getItemCount() == 0) {
			Toast.makeText(this, "Nothing copied yet", Toast.LENGTH_SHORT).show();
			return;
		}

		CharSequence Text = Clip.getItemAt(0).coerceToText(this);
		String Now = LinkBox.getText().toString().trim();
		LinkBox.setText(Now.isEmpty() ? Text : Now + "\n" + Text);
	}

	private void StartDownload() {
		Set<String> Links = new LinkedHashSet<>();
		Matcher Found = LinkPattern.matcher(LinkBox.getText());
		while (Found.find()) Links.add(Found.group());
		if (Links.isEmpty()) {
			Toast.makeText(this, "Paste a link first", Toast.LENGTH_SHORT).show();
			return;
		}

		if (Build.VERSION.SDK_INT <= 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
			AskPermission();
			return;
		}

		LinkBox.setText("");
		HideKeyboard();
		Downloads.Start(this, new ArrayList<>(Links), MakeList.isChecked());
	}

	private void TakeShare(Intent Incoming) {
		if (Incoming == null || !Intent.ACTION_SEND.equals(Incoming.getAction())) return;

		String Text = Incoming.getStringExtra(Intent.EXTRA_TEXT);
		Matcher Found = Text == null ? null : LinkPattern.matcher(Text);
		if (Found != null && Found.find()) {
			PendingLink = Found.group();
			Stack.clear();
		}
	}

	@Override
	public void Finished(Downloads.Job Done, List<String> Paths) {
		// --> Note: the playlist itself was already made by Downloads, so this only tells you and refreshes
		if (!Paths.isEmpty()) Toast.makeText(this, "Saved " + Count(Paths.size()) + (Done.MakePlaylist ? " and made a playlist" : ""), Toast.LENGTH_LONG).show();
		Art.Forget();
		Main.removeCallbacks(Reload);
		Main.postDelayed(Reload, 800);
	}

	static final class JobAdapter extends BaseAdapter {
		private final MusicActivity Owner;

		JobAdapter(MusicActivity Owner) {
			this.Owner = Owner;
		}

		@Override
		public int getCount() {
			return Downloads.Jobs.size();
		}

		@Override
		public Object getItem(int Position) {
			return Downloads.Jobs.get(Position);
		}

		@Override
		public long getItemId(int Position) {
			return Position;
		}

		@Override
		public boolean isEnabled(int Position) {
			return false;
		}

		@Override
		public View getView(int Position, View Recycled, ViewGroup Parent) {
			LinearLayout Card;
			if (Recycled instanceof LinearLayout) {
				Card = (LinearLayout) Recycled;
			} else {
				Card = new LinearLayout(Owner);
				Card.setOrientation(LinearLayout.VERTICAL);
				Card.setPadding(Owner.Dp(16), Owner.Dp(4), Owner.Dp(16), Owner.Dp(4));
				Card.setLayoutParams(new AbsListView.LayoutParams(-1, -2));
				LinearLayout Inner = new LinearLayout(Owner);
				Inner.setOrientation(LinearLayout.VERTICAL);
				Inner.setBackground(Look.Round(Look.Surface, Owner.Dp(12)));
				Inner.setPadding(Owner.Dp(14), Owner.Dp(12), Owner.Dp(14), Owner.Dp(12));
				Inner.addView(Look.Line(Owner, "", 15, Color.WHITE, 650));
				TextView State = Look.Text(Owner, "", 13, Muted, 500);
				State.setPadding(0, Owner.Dp(5), 0, Owner.Dp(2));
				Inner.addView(State);
				ProgressBar Bar = new ProgressBar(Owner, null, android.R.attr.progressBarStyleHorizontal);
				Bar.setMax(1000);
				Bar.setProgressTintList(ColorStateList.valueOf(Accent));
				Bar.setIndeterminateTintList(ColorStateList.valueOf(Accent));
				Bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x22FFFFFF));
				Inner.addView(Bar, new LinearLayout.LayoutParams(-1, Owner.Dp(6)));
				Card.addView(Inner);
			}

			LinearLayout Inner = (LinearLayout) Card.getChildAt(0);
			Downloads.Job Item = Downloads.Jobs.get(Position);
			TextView Name = (TextView) Inner.getChildAt(0);
			TextView State = (TextView) Inner.getChildAt(1);
			ProgressBar Bar = (ProgressBar) Inner.getChildAt(2);
			Name.setText(Item.Title);
			String Line = Item.Status;
			if (Item.Step != null && !Item.Step.equals("null") && Item.Active()) Line = Item.Step;
			if (Item.Status.equals("Done")) Line = "Saved " + Owner.Count(Item.Files.size());
			if (Item.Error != null && !Item.Error.equals("null") && !Item.Error.isEmpty() && Item.Status.equals("Failed")) Line = "Failed: " + Item.Error;
			State.setText(Line);
			State.setTextColor(Item.Status.equals("Failed") ? Look.Danger : Item.Status.equals("Done") ? Look.Good : Muted);
			Bar.setVisibility(Item.Active() ? View.VISIBLE : View.GONE);
			Bar.setIndeterminate(Item.Percent < 0);
			if (Item.Percent >= 0) Bar.setProgress((int) (Item.Percent * 10));
			return Card;
		}
	}

	// --> Mini player <--
	// --> Picking several songs <--
	private View BuildPickBar() {
		PickBar = new LinearLayout(this);
		PickBar.setGravity(Gravity.CENTER_VERTICAL);
		PickBar.setPadding(Dp(6), Dp(6), Dp(10), Dp(6));
		PickBar.setBackgroundColor(Look.Raised);
		ImageView Close = Look.Icon(this, R.drawable.ic_close, 22, Color.WHITE);
		Close.setPadding(Dp(10), Dp(10), Dp(10), Dp(10));
		Look.Press(Close);
		Close.setContentDescription("Stop picking");
		Close.setOnClickListener(Target -> ClearPicks());
		PickBar.addView(Close);
		PickCount = Look.Text(this, "", 16, Color.WHITE, 700);
		PickCount.setPadding(Dp(6), 0, 0, 0);
		PickBar.addView(PickCount, new LinearLayout.LayoutParams(0, -2, 1));
		TextView All = Look.Button(this, "All", 0, false);
		All.setOnClickListener(Target -> PickAll());
		PickBar.addView(All);
		PickBar.addView(Look.Gap(this, 8, 1));
		TextView Actions = Look.Button(this, "Actions", R.drawable.ic_more, true);
		Actions.setOnClickListener(Target -> PickMenu());
		PickBar.addView(Actions);
		PickBar.setVisibility(View.GONE);
		return PickBar;
	}

	void TogglePick(Song Item) {
		if (Picked.remove(Item.Path) == null) Picked.put(Item.Path, Item);
		ShowPicks();
	}

	private void ClearPicks() {
		Picked.clear();
		ShowPicks();
	}

	private void PickAll() {
		// --> Note: every song on the page you're looking at
		for (BaseAdapter Adapter : LiveAdapters) {
			if (!(Adapter instanceof RowAdapter)) continue;

			for (Entry Row : ((RowAdapter) Adapter).Rows()) {
				if (Row.Item != null) Picked.put(Row.Item.Path, Row.Item);
			}
		}

		ShowPicks();
	}

	private void ShowPicks() {
		PickBar.setVisibility(Picked.isEmpty() ? View.GONE : View.VISIBLE);
		PickCount.setText(Count(Picked.size()) + " picked");
		RefreshLists();
	}

	private void PickMenu() {
		List<Song> Items = new ArrayList<>(Picked.values());
		if (Items.isEmpty()) return;

		Sheet Menu = new Sheet(this).Header(Items.get(0), R.drawable.ic_note, Count(Items.size()), "Picked songs");
		Menu.Add(R.drawable.ic_play, "Play", () -> {
			Music.PlayList(Items, 0, false);
			ClearPicks();
		});
		Menu.Add(R.drawable.ic_shuffle, "Shuffle play", () -> {
			Music.PlayList(Items, 0, true);
			ClearPicks();
		});
		Menu.Add(R.drawable.ic_queue, "Play next", () -> {
			Music.PlayNext(Items);
			Toast.makeText(this, "Playing next", Toast.LENGTH_SHORT).show();
			ClearPicks();
		});
		Menu.Add(R.drawable.ic_queue, "Add to queue", () -> {
			Music.AddToQueue(Items);
			Toast.makeText(this, "Added to queue", Toast.LENGTH_SHORT).show();
			ClearPicks();
		});
		Menu.Add(R.drawable.ic_playlist_add, "Add to playlist", () -> PickPlaylist(Items));
		boolean AllLiked = true;
		for (Song Item : Items) AllLiked &= Lists.IsLiked(Item.Path);
		boolean Unlike = AllLiked;
		Menu.Add(Unlike ? R.drawable.ic_heart_outline : R.drawable.ic_heart, Unlike ? "Remove from Liked songs" : "Add to Liked songs", () -> {
			for (Song Item : Items) {
				if (Lists.IsLiked(Item.Path) == Unlike) Lists.ToggleLike(Item.Path);
			}

			Toast.makeText(this, Unlike ? "Removed from Liked songs" : "Added to Liked songs", Toast.LENGTH_SHORT).show();
			ClearPicks();
		});
		if (Sync.Paired(this)) {
			Menu.Add(R.drawable.ic_download, "Send to " + Sync.PcName(this), () -> {
				for (Song Item : Items) {
					if (Item.Id >= 0) Sync.SendToPc(this, Item);
				}

				Toast.makeText(this, "Sending " + Count(Items.size()) + " to " + Sync.PcName(this) + "…", Toast.LENGTH_SHORT).show();
				ClearPicks();
			});
		}

		Menu.Add(R.drawable.ic_edit, "Edit info and cover", () -> EditSongs(Items, true));
		Menu.Add(R.drawable.ic_hide, "Remove from library", () -> HideSongs(Items));
		Menu.Add(R.drawable.ic_delete, "Delete from phone", () -> DeleteSongs(Items));
		Menu.Show();
	}

	private View BuildMini() {
		FrameLayout Holder = new FrameLayout(this);
		Holder.setPadding(Dp(8), Dp(4), Dp(8), Dp(4));
		MiniCard = new FrameLayout(this);
		MiniCard.setBackground(Look.Round(NowColor, Dp(10)));
		MiniCard.setClipToOutline(true);
		MiniCard.setElevation(Dp(6));
		LinearLayout Row = new LinearLayout(this);
		Row.setGravity(Gravity.CENTER_VERTICAL);
		Row.setPadding(Dp(8), Dp(8), Dp(2), Dp(8));
		MiniArt = Look.Art(this, 5);
		Row.addView(MiniArt, new LinearLayout.LayoutParams(Dp(42), Dp(42)));
		LinearLayout Words = new LinearLayout(this);
		Words.setOrientation(LinearLayout.VERTICAL);
		Words.setPadding(Dp(11), 0, Dp(4), 0);
		MiniTitle = Look.Line(this, "", 14, Color.WHITE, 650);
		MiniArtist = Look.Line(this, "", 12.5f, 0xDDFFFFFF, 500);
		MiniArtist.setPadding(0, Dp(3), 0, 0);
		Words.addView(MiniTitle);
		Words.addView(MiniArtist);
		Row.addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
		MiniLike = Look.Icon(this, R.drawable.ic_heart_outline, 24, Color.WHITE);
		MiniLike.setOnClickListener(Target -> {
			if (Music.Current() != null) ToggleLike(Music.Current());
		});
		Row.addView(MiniLike);
		MiniToggle = Look.Icon(this, R.drawable.ic_play, 28, Color.WHITE);
		MiniToggle.setOnClickListener(Target -> Music.Toggle());
		Row.addView(MiniToggle);
		MiniCard.addView(Row, new FrameLayout.LayoutParams(-1, -2));
		MiniProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
		MiniProgress.setMax(10000);
		MiniProgress.setProgressTintList(ColorStateList.valueOf(Color.WHITE));
		MiniProgress.setProgressBackgroundTintList(ColorStateList.valueOf(0x40FFFFFF));
		FrameLayout.LayoutParams BarPlace = new FrameLayout.LayoutParams(-1, Dp(2), Gravity.BOTTOM);
		BarPlace.leftMargin = Dp(8);
		BarPlace.rightMargin = Dp(8);
		MiniCard.addView(MiniProgress, BarPlace);
		Look.Press(MiniCard);
		MiniCard.setOnTouchListener(new MiniSwipe(this));
		MiniCard.setOnClickListener(Target -> ShowNow(true));
		Holder.addView(MiniCard, new FrameLayout.LayoutParams(-1, -2));
		Holder.setVisibility(View.GONE);
		MiniHolder = Holder;
		return Holder;
	}

	// --> Now playing <--
	private DragLayout BuildNow() {
		DragLayout Screen = new DragLayout(this);
		Screen.setBackgroundColor(Bg);
		Screen.setClickable(true);
		LinearLayout Column = new LinearLayout(this);
		Column.setOrientation(LinearLayout.VERTICAL);
		Column.setPadding(Dp(24), Dp(6), Dp(24), Dp(28));

		LinearLayout Bar = new LinearLayout(this);
		Bar.setGravity(Gravity.CENTER_VERTICAL);
		ImageView Down = Look.Icon(this, R.drawable.ic_down, 28, Color.WHITE);
		Down.setOnClickListener(Target -> ShowNow(false));
		Bar.addView(Down);
		LinearLayout From = new LinearLayout(this);
		From.setOrientation(LinearLayout.VERTICAL);
		From.setGravity(Gravity.CENTER);
		NowFromKind = Look.Line(this, "", 10.5f, 0xDDFFFFFF, 650);
		NowFromKind.setLetterSpacing(0.1f);
		NowFromName = Look.Line(this, "", 13, Color.WHITE, 700);
		NowFromName.setPadding(0, Dp(3), 0, 0);
		From.addView(NowFromKind);
		From.addView(NowFromName);
		From.setOnClickListener(Target -> OpenNowSource());
		Bar.addView(From, new LinearLayout.LayoutParams(0, -2, 1));
		ImageView More = Look.Icon(this, R.drawable.ic_more, 24, Color.WHITE);
		More.setOnClickListener(Target -> {
			if (Music.Current() != null) SongMenu(Music.Current(), null);
		});
		Bar.addView(More);
		LinearLayout.LayoutParams BarPlace = new LinearLayout.LayoutParams(-1, -2);
		BarPlace.leftMargin = -Dp(12);
		BarPlace.rightMargin = -Dp(12);
		Column.addView(Bar, BarPlace);

		FrameLayout ArtBox = new FrameLayout(this);
		NowArt = new SquareImage(this);
		NowArt.setBackground(Look.Round(Look.Raised, Dp(10)));
		NowArt.setClipToOutline(true);
		NowArt.setElevation(Dp(24));
		NowArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
		ArtBox.addView(NowArt, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
		LinearLayout.LayoutParams ArtPlace = new LinearLayout.LayoutParams(-1, 0, 1);
		ArtPlace.topMargin = Dp(28);
		ArtPlace.bottomMargin = Dp(28);
		Column.addView(ArtBox, ArtPlace);

		LinearLayout Info = new LinearLayout(this);
		Info.setGravity(Gravity.CENTER_VERTICAL);
		LinearLayout Words = new LinearLayout(this);
		Words.setOrientation(LinearLayout.VERTICAL);
		NowTitle = Look.Text(this, "", 22, Color.WHITE, 750);
		NowTitle.setSingleLine(true);
		NowTitle.setEllipsize(TextUtils.TruncateAt.MARQUEE);
		NowTitle.setMarqueeRepeatLimit(-1);
		NowTitle.setSelected(true);
		NowArtist = Look.Line(this, "", 15, 0xCCFFFFFF, 500);
		NowArtist.setPadding(0, Dp(6), 0, 0);
		NowArtist.setOnClickListener(Target -> {
			Song Item = Music.Current();
			Library.ArtistGroup Person = Item == null ? null : Songs.ArtistOf(Item);
			if (Person == null) return;

			ShowNow(false);
			Open(ArtistSource(Person));
		});
		Words.addView(NowTitle);
		Words.addView(NowArtist);
		Info.addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
		NowLike = Look.Icon(this, R.drawable.ic_heart_outline, 28, Color.WHITE);
		NowLike.setOnClickListener(Target -> {
			if (Music.Current() == null) return;

			ToggleLike(Music.Current());
			NowLike.animate().scaleX(1.25f).scaleY(1.25f).setDuration(110).withEndAction(() -> NowLike.animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();
		});
		Info.addView(NowLike);
		Column.addView(Info, new LinearLayout.LayoutParams(-1, -2));

		NowSeek = new SeekBar(this);
		NowSeek.setMax(10000);
		NowSeek.setProgressTintList(ColorStateList.valueOf(Color.WHITE));
		NowSeek.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
		NowSeek.setProgressBackgroundTintList(ColorStateList.valueOf(0x40FFFFFF));
		NowSeek.setPadding(Dp(2), Dp(18), Dp(2), Dp(6));
		NowSeek.setOnSeekBarChangeListener(new SeekWatcher(this));
		LinearLayout.LayoutParams SeekPlace = new LinearLayout.LayoutParams(-1, -2);
		SeekPlace.leftMargin = -Dp(2);
		SeekPlace.rightMargin = -Dp(2);
		Column.addView(NowSeek, SeekPlace);
		LinearLayout Times = new LinearLayout(this);
		NowAt = Look.Text(this, "0:00", 11.5f, 0xBBFFFFFF, 500);
		NowAt.setFontFeatureSettings("tnum");
		NowLength = Look.Text(this, "0:00", 11.5f, 0xBBFFFFFF, 500);
		NowLength.setFontFeatureSettings("tnum");
		NowLength.setGravity(Gravity.END);
		Times.addView(NowAt, new LinearLayout.LayoutParams(0, -2, 1));
		Times.addView(NowLength, new LinearLayout.LayoutParams(0, -2, 1));
		Column.addView(Times, new LinearLayout.LayoutParams(-1, -2));

		LinearLayout Controls = new LinearLayout(this);
		Controls.setGravity(Gravity.CENTER_VERTICAL);
		Controls.setPadding(0, Dp(14), 0, Dp(4));
		NowShuffle = Look.Icon(this, R.drawable.ic_shuffle, 24, Color.WHITE);
		NowShuffle.setOnClickListener(Target -> Music.SetShuffle(!Music.Shuffle));
		ImageView Back = Look.Icon(this, R.drawable.ic_prev, 38, Color.WHITE);
		Back.setOnClickListener(Target -> Music.Previous());
		NowToggle = new ImageView(this);
		NowToggle.setImageResource(R.drawable.ic_play);
		NowToggle.setImageTintList(ColorStateList.valueOf(Color.BLACK));
		NowToggle.setScaleType(ImageView.ScaleType.FIT_CENTER);
		NowToggle.setPadding(Dp(18), Dp(18), Dp(18), Dp(18));
		NowToggle.setBackground(Look.Round(Color.WHITE, Dp(34)));
		NowToggle.setElevation(Dp(4));
		Look.Press(NowToggle);
		NowToggle.setClipToOutline(true);
		NowToggle.setOnClickListener(Target -> Music.Toggle());
		Look.Bounce(NowToggle);
		ImageView Forward = Look.Icon(this, R.drawable.ic_next, 38, Color.WHITE);
		Forward.setOnClickListener(Target -> Music.Next());
		NowRepeat = Look.Icon(this, R.drawable.ic_repeat, 24, Color.WHITE);
		NowRepeat.setOnClickListener(Target -> Music.CycleRepeat());
		Controls.addView(NowShuffle);
		Controls.addView(Look.Gap(this, -1, 1));
		Controls.addView(Back);
		Controls.addView(Look.Gap(this, -1, 1));
		Controls.addView(NowToggle, new LinearLayout.LayoutParams(Dp(68), Dp(68)));
		Controls.addView(Look.Gap(this, -1, 1));
		Controls.addView(Forward);
		Controls.addView(Look.Gap(this, -1, 1));
		Controls.addView(NowRepeat);
		LinearLayout.LayoutParams ControlsPlace = new LinearLayout.LayoutParams(-1, -2);
		ControlsPlace.leftMargin = -Dp(8);
		ControlsPlace.rightMargin = -Dp(8);
		Column.addView(Controls, ControlsPlace);

		LinearLayout Bottom = new LinearLayout(this);
		Bottom.setGravity(Gravity.CENTER_VERTICAL);
		Bottom.setPadding(0, Dp(10), 0, 0);
		LyricsButton = Look.Icon(this, R.drawable.ic_lyrics, 22, 0xDDFFFFFF);
		LyricsButton.setVisibility(View.GONE);
		LyricsButton.setOnClickListener(Target -> ShowLyricsFull(true));
		Bottom.addView(LyricsButton);
		Bottom.addView(Look.Gap(this, -1, 1));
		ImageView Queue = Look.Icon(this, R.drawable.ic_queue, 22, 0xDDFFFFFF);
		Queue.setOnClickListener(Target -> ShowQueue());
		Bottom.addView(Queue);
		LinearLayout.LayoutParams BottomPlace = new LinearLayout.LayoutParams(-1, -2);
		BottomPlace.rightMargin = -Dp(8);
		Column.addView(Bottom, BottomPlace);
		// --> Note: the player is exactly one screen tall; scrolling down reveals the lyrics, like Spotify
		NowScroll = new ScrollView(this);
		NowScroll.setVerticalScrollBarEnabled(false);
		NowScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
		LinearLayout Pages = new LinearLayout(this);
		Pages.setOrientation(LinearLayout.VERTICAL);
		Pages.addView(Column, new LinearLayout.LayoutParams(-1, getResources().getDisplayMetrics().heightPixels));
		Pages.addView(BuildLyricsCard());
		NowScroll.addView(Pages);
		Screen.addView(NowScroll, new FrameLayout.LayoutParams(-1, -1));
		Screen.Scroller = NowScroll;
		Screen.addOnLayoutChangeListener((View, Left, Top, Right, Bottom2, OldLeft, OldTop, OldRight, OldBottom) -> {
			int Height = Bottom2 - Top;
			if (Height > 0 && Column.getLayoutParams().height != Height) {
				Column.getLayoutParams().height = Height;
				Column.post(Column::requestLayout);
			}
		});
		return Screen;
	}

	private void OpenNowSource() {
		Source Item = Resolve(Music.SourceKind, Music.SourceName, Music.SourceKey);
		if (Item == null) return;

		ShowNow(false);
		Stack.clear();
		Open(Item);
	}

	void ShowNow(boolean On) {
		if (On && Music.Current() == null) return;

		if (On) {
			// --> Note: rises from where the mini player sits, with the cover growing into place
			NowView.animate().cancel();
			NowView.setVisibility(View.VISIBLE);
			float Rise = getWindow().getDecorView().getHeight() > 0 ? getWindow().getDecorView().getHeight() * 0.7f : Dp(500);
			NowView.setTranslationY(Rise);
			NowView.setAlpha(0.4f);
			NowView.animate().translationY(0).alpha(1f).setDuration(420).setInterpolator(Look.Ease).start();
			NowArt.setScaleX(0.84f);
			NowArt.setScaleY(0.84f);
			NowArt.animate().scaleX(Music.IsPlaying() ? 1f : 0.88f).scaleY(Music.IsPlaying() ? 1f : 0.88f).setStartDelay(60).setDuration(520).setInterpolator(Look.Ease).start();
			NowScroll.scrollTo(0, 0);
			getWindow().setStatusBarColor(NowColor);
			ShownSong = -1;
			RefreshPlayer();
			return;
		}

		if (NowView.getVisibility() != View.VISIBLE) return;

		float Left = Math.max(0f, NowView.getHeight() - NowView.getTranslationY());
		long Time = (long) Math.max(160, Math.min(300, 300 * Left / Math.max(1f, NowView.getHeight())));
		NowView.animate().translationY(NowView.getHeight()).alpha(0.5f).setDuration(Time).setInterpolator(Look.Ease).withEndAction(() -> {
			NowView.setVisibility(View.GONE);
			NowView.setTranslationY(0);
			NowView.setAlpha(1f);
		}).start();
		getWindow().setStatusBarColor(PageColor);
	}

	private void ShowQueue() {
		List<Song> Queue = Music.Queue();
		if (Queue.isEmpty()) return;

		int Start = Math.max(0, Music.Index());
		Sheet Menu = new Sheet(this).Header(null, 0, "Up next", Music.SourceName.isEmpty() ? Count(Queue.size()) : "Playing from " + Music.SourceName);
		for (int Index = Start; Index < Math.min(Queue.size(), Start + 80); Index++) {
			int Target = Index;
			Song Item = Queue.get(Index);
			LinearLayout Row = new LinearLayout(this);
			Row.setGravity(Gravity.CENTER_VERTICAL);
			Row.setPadding(Dp(20), Dp(8), Dp(20), Dp(8));
			ImageView Cover = Look.Art(this, 4);
			Art.Into(Cover, Item, 160, R.drawable.ic_note);
			Row.addView(Cover, new LinearLayout.LayoutParams(Dp(44), Dp(44)));
			LinearLayout Words = new LinearLayout(this);
			Words.setOrientation(LinearLayout.VERTICAL);
			Words.setPadding(Dp(12), 0, 0, 0);
			Words.addView(Look.Line(this, Item.Title, 15, Index == Music.Index() ? Accent : Color.WHITE, 550));
			TextView Under = Look.Line(this, Item.Artist, 13, Muted, 450);
			Under.setPadding(0, Dp(3), 0, 0);
			Words.addView(Under);
			Row.addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
			Look.Press(Row);
			Row.setOnClickListener(Tap -> {
				Menu.Close();
				Music.Jump(Target);
			});
			Menu.AddView(Row);
		}

		Menu.Show();
	}

	static final class SeekWatcher implements SeekBar.OnSeekBarChangeListener {
		private final MusicActivity Owner;

		SeekWatcher(MusicActivity Owner) {
			this.Owner = Owner;
		}

		@Override
		public void onProgressChanged(SeekBar Bar, int Value, boolean FromUser) {
			if (FromUser) Owner.NowAt.setText(Song.Time((long) Owner.Music.Duration() * Value / 10000));
		}

		@Override
		public void onStartTrackingTouch(SeekBar Bar) {
			Owner.Seeking = true;
		}

		@Override
		public void onStopTrackingTouch(SeekBar Bar) {
			Owner.Seeking = false;
			Owner.Music.SeekTo((int) ((long) Owner.Music.Duration() * Bar.getProgress() / 10000));
		}
	}

	static final class DragLayout extends FrameLayout {
		// --> Note: lets you pull the now-playing screen down to close it, like a card
		private final MusicActivity Owner;
		private final int Slop;
		private float StartX;
		private float StartY;
		private boolean Dragging;
		private android.view.VelocityTracker Speed;
		ScrollView Scroller;

		DragLayout(MusicActivity Owner) {
			super(Owner);
			this.Owner = Owner;
			Slop = ViewConfiguration.get(Owner).getScaledTouchSlop() * 2;
		}

		@Override
		public boolean onInterceptTouchEvent(MotionEvent Event) {
			if (Event.getActionMasked() == MotionEvent.ACTION_DOWN) {
				StartX = Event.getRawX();
				StartY = Event.getRawY();
				Dragging = false;
				if (Speed != null) Speed.recycle();
				Speed = android.view.VelocityTracker.obtain();
			}

			if (Speed != null) Speed.addMovement(Event);
			if (Event.getActionMasked() == MotionEvent.ACTION_DOWN) return false;

			if (Event.getActionMasked() == MotionEvent.ACTION_MOVE) {
				float Down = Event.getRawY() - StartY;
				float Side = Math.abs(Event.getRawX() - StartX);
				boolean AtTop = Scroller == null || Scroller.getScrollY() == 0;
				if (AtTop && Down > Slop && Down > Side * 1.6f && !Owner.Seeking) {
					Dragging = true;
					return true;
				}
			}

			return false;
		}

		@Override
		public boolean onTouchEvent(MotionEvent Event) {
			if (!Dragging) return super.onTouchEvent(Event);

			if (Speed != null) Speed.addMovement(Event);
			float Down = Math.max(0, Event.getRawY() - StartY);
			if (Event.getActionMasked() == MotionEvent.ACTION_MOVE) {
				// --> Note: follows your finger, with the cover easing back a touch the further you pull
				setTranslationY(Down);
				float Pull = Math.min(1f, Down / Math.max(1f, getHeight()));
				Owner.NowArt.setScaleX((Owner.Music.IsPlaying() ? 1f : 0.88f) - Pull * 0.12f);
				Owner.NowArt.setScaleY((Owner.Music.IsPlaying() ? 1f : 0.88f) - Pull * 0.12f);
				return true;
			}

			if (Event.getActionMasked() == MotionEvent.ACTION_UP || Event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
				Dragging = false;
				float Fling = 0;
				if (Speed != null) {
					Speed.computeCurrentVelocity(1000);
					Fling = Speed.getYVelocity();
					Speed.recycle();
					Speed = null;
				}

				if (Down > getHeight() * 0.2f || Fling > 1400) {
					Owner.ShowNow(false);
				} else {
					animate().translationY(0).setDuration(380).setInterpolator(Look.Spring).start();
					float Rest = Owner.Music.IsPlaying() ? 1f : 0.88f;
					Owner.NowArt.animate().scaleX(Rest).scaleY(Rest).setDuration(380).setInterpolator(Look.Spring).start();
				}
			}

			return true;
		}
	}

	// --> Lyrics <--
	private View BuildLyricsCard() {
		LyricsCard = new LinearLayout(this);
		LyricsCard.setOrientation(LinearLayout.VERTICAL);
		LyricsCard.setBackground(Look.Round(0xFF2A2D38, Dp(14)));
		LyricsCard.setPadding(Dp(18), Dp(16), Dp(18), Dp(16));
		LyricsCard.setClipToOutline(true);
		LyricsCard.setVisibility(View.GONE);
		LinearLayout Top = new LinearLayout(this);
		Top.setGravity(Gravity.CENTER_VERTICAL);
		Top.addView(Look.Text(this, "Lyrics", 17, Color.WHITE, 800), new LinearLayout.LayoutParams(0, -2, 1));
		ImageView Grow = new ImageView(this);
		Grow.setImageResource(R.drawable.ic_expand);
		Grow.setImageTintList(ColorStateList.valueOf(Color.WHITE));
		Top.addView(Grow, new LinearLayout.LayoutParams(Dp(22), Dp(22)));
		LyricsCard.addView(Top);
		LyricsWindow = new FrameLayout(this);
		LyricsWindow.setClipChildren(true);
		LyricsCardLines = new LinearLayout(this);
		LyricsCardLines.setOrientation(LinearLayout.VERTICAL);
		LyricsWindow.addView(LyricsCardLines, new FrameLayout.LayoutParams(-1, -2));
		LinearLayout.LayoutParams WindowPlace = new LinearLayout.LayoutParams(-1, Dp(250));
		WindowPlace.topMargin = Dp(14);
		LyricsCard.addView(LyricsWindow, WindowPlace);
		LyricsSource = Look.Line(this, "", 11.5f, 0x99FFFFFF, 500);
		LyricsSource.setPadding(0, Dp(12), 0, 0);
		LyricsCard.addView(LyricsSource);
		LyricsCard.setOnClickListener(Target -> ShowLyricsFull(true));
		Look.Press(LyricsCard);
		LinearLayout Holder = new LinearLayout(this);
		Holder.setPadding(Dp(16), 0, Dp(16), Dp(40));
		Holder.addView(LyricsCard, new LinearLayout.LayoutParams(-1, -2));
		// --> Note: hidden along with the card, so a song without lyrics leaves nothing to scroll down to
		Holder.setVisibility(View.GONE);
		LyricsHolder = Holder;
		return Holder;
	}

	private FrameLayout BuildLyricsFull() {
		FrameLayout Screen = new FrameLayout(this);
		Screen.setBackgroundColor(NowColor);
		Screen.setClickable(true);
		LinearLayout Column = new LinearLayout(this);
		Column.setOrientation(LinearLayout.VERTICAL);
		LinearLayout Bar = new LinearLayout(this);
		Bar.setGravity(Gravity.CENTER_VERTICAL);
		Bar.setPadding(Dp(8), Dp(6), Dp(8), Dp(6));
		ImageView Down = Look.Icon(this, R.drawable.ic_down, 28, Color.WHITE);
		Down.setOnClickListener(Target -> ShowLyricsFull(false));
		Bar.addView(Down);
		LinearLayout Words = new LinearLayout(this);
		Words.setOrientation(LinearLayout.VERTICAL);
		Words.setGravity(Gravity.CENTER);
		LyricsFullTitle = Look.Line(this, "", 14, Color.WHITE, 700);
		LyricsFullArtist = Look.Line(this, "", 12.5f, 0xCCFFFFFF, 500);
		LyricsFullArtist.setPadding(0, Dp(3), 0, 0);
		Words.addView(LyricsFullTitle);
		Words.addView(LyricsFullArtist);
		Bar.addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
		Bar.addView(Look.Gap(this, 44, 1));
		Column.addView(Bar);

		LyricsFullScroll = new ScrollView(this);
		LyricsFullScroll.setVerticalScrollBarEnabled(false);
		LyricsFullScroll.setVerticalFadingEdgeEnabled(true);
		LyricsFullScroll.setFadingEdgeLength(Dp(48));
		LyricsFullScroll.setOnTouchListener((View, Event) -> {
			// --> Note: while you scroll the lyrics yourself, they stop following the song for a few seconds
			LyricsTouched = System.currentTimeMillis();
			return false;
		});
		LyricsFullLines = new LinearLayout(this);
		LyricsFullLines.setOrientation(LinearLayout.VERTICAL);
		LyricsFullLines.setPadding(Dp(24), Dp(24), Dp(24), Dp(240));
		LyricsFullScroll.addView(LyricsFullLines);
		Column.addView(LyricsFullScroll, new LinearLayout.LayoutParams(-1, 0, 1));

		LinearLayout Bottom = new LinearLayout(this);
		Bottom.setGravity(Gravity.CENTER);
		Bottom.setPadding(0, Dp(10), 0, Dp(22));
		LyricsFullToggle = new ImageView(this);
		LyricsFullToggle.setImageResource(R.drawable.ic_play);
		LyricsFullToggle.setImageTintList(ColorStateList.valueOf(Color.BLACK));
		LyricsFullToggle.setPadding(Dp(15), Dp(15), Dp(15), Dp(15));
		LyricsFullToggle.setBackground(Look.Round(Color.WHITE, Dp(30)));
		LyricsFullToggle.setClipToOutline(true);
		Look.Press(LyricsFullToggle);
		LyricsFullToggle.setOnClickListener(Target -> Music.Toggle());
		Look.Bounce(LyricsFullToggle);
		Bottom.addView(LyricsFullToggle, new LinearLayout.LayoutParams(Dp(60), Dp(60)));
		Column.addView(Bottom);
		Screen.addView(Column, new FrameLayout.LayoutParams(-1, -1));
		return Screen;
	}

	private void FullLyricsNote(String Message) {
		LyricsFullLines.removeAllViews();
		TextView Note = Look.Text(this, Message, 22, 0xCCFFFFFF, 750);
		Note.setPadding(0, Dp(40), 0, 0);
		LyricsFullLines.addView(Note);
		LyricsFullScroll.scrollTo(0, 0);
	}

	private void ShowLyricsFull(boolean On) {
		if (On && LyricsFull.getVisibility() == View.VISIBLE) return;
		if (On && (CurrentLyrics == null || CurrentLyrics.Empty())) return;

		if (On) {
			LyricsFull.setVisibility(View.VISIBLE);
			LyricsFull.setAlpha(0f);
			LyricsFull.setTranslationY(Dp(60));
			LyricsFull.animate().alpha(1f).translationY(0).setDuration(220).start();
			getWindow().setStatusBarColor(NowColor);
			LyricsTouched = 0;
			LyricsLine = -2;
			FollowLyrics();
			return;
		}

		LyricsFull.animate().alpha(0f).translationY(Dp(60)).setDuration(180).withEndAction(() -> {
			LyricsFull.setVisibility(View.GONE);
			LyricsFull.setTranslationY(0);
		}).start();
		getWindow().setStatusBarColor(NowView.getVisibility() == View.VISIBLE ? NowColor : PageColor);
	}

	private void LoadLyrics(Song Item) {
		LyricsSong = Item.Id;
		ApplyLyrics(null);
		if (LyricsFull.getVisibility() == View.VISIBLE) FullLyricsNote("Looking for lyrics…");
		Lyrics.Find(this, Item, (Which, Words) -> {
			Song Now = Music.Current();
			if (Now != null && Now.Id == Which.Id) ApplyLyrics(Words);
		});
	}

	private void ApplyLyrics(LyricText.Lyrics Words) {
		CurrentLyrics = Words;
		LyricsLine = -2;
		LyricsCardLines.removeAllViews();
		LyricsFullLines.removeAllViews();
		LyricsCardLines.setTranslationY(0);
		boolean Has = Words != null && !Words.Empty();
		LyricsCard.setVisibility(Has ? View.VISIBLE : View.GONE);
		LyricsHolder.setVisibility(Has ? View.VISIBLE : View.GONE);
		if (!Has) NowScroll.scrollTo(0, 0);
		LyricsButton.setVisibility(Has ? View.VISIBLE : View.GONE);
		Song Item = Music.Current();
		LyricsFullTitle.setText(Item == null ? "" : Item.Title);
		LyricsFullArtist.setText(Item == null ? "" : Item.Artist);
		if (!Has) {
			// --> Note: the full-screen lyrics stay open when the next song has none, like Spotify, instead of vanishing
			if (Words != null && LyricsFull.getVisibility() == View.VISIBLE) FullLyricsNote("No lyrics found for this song.");
			return;
		}

		LyricsSource.setText(Words.Synced ? "Lyrics from " + Words.Source + " - tap to open" : "Lyrics from " + Words.Source + " - not timed to the song");
		for (int Index = 0; Index < Words.Lines.size(); Index++) {
			LyricText.Line Line = Words.Lines.get(Index);
			String Text = Line.Text.isEmpty() ? (Words.Synced ? "♪" : " ") : Line.Text;
			TextView Small = Look.Text(this, Text, 20, Color.WHITE, 750);
			Small.setLineSpacing(Dp(2), 1);
			Small.setPadding(0, 0, 0, Dp(12));
			LyricsCardLines.addView(Small);
			TextView Big = Look.Text(this, Text, 26, Color.WHITE, 800);
			Big.setLineSpacing(Dp(3), 1);
			Big.setPadding(0, Dp(7), 0, Dp(7));
			if (Words.Synced) {
				long Time = Line.Time;
				Look.Press(Big);
				Big.setOnClickListener(Target -> {
					// --> Note: tapping a line jumps the song to it
					Music.SeekTo((int) Time);
					if (!Music.IsPlaying()) Music.Play();
					LyricsTouched = 0;
				});
			}

			LyricsFullLines.addView(Big);
		}

		ColorLyrics(true);
	}

	private void ColorLyrics(boolean Force) {
		if (CurrentLyrics == null || CurrentLyrics.Empty()) return;

		int Now = CurrentLyrics.Synced ? CurrentLyrics.At(Music.Position() + 200) : -1;
		if (!Force && Now == LyricsLine) return;

		LyricsLine = Now;
		int Upcoming = Look.Mix(NowColor, 0xFF000000, 0.55f);
		for (int Index = 0; Index < CurrentLyrics.Lines.size(); Index++) {
			// --> Note: like Spotify: the current line is white, sung lines stay light, lines to come are dark
			int Shade = !CurrentLyrics.Synced ? Color.WHITE : Index == Now ? Color.WHITE : Index < Now ? 0xB3FFFFFF : Upcoming;
			boolean Glide = !Force && (Index == Now || Index == Now - 1);
			if (Index < LyricsCardLines.getChildCount()) Shade((TextView) LyricsCardLines.getChildAt(Index), Shade, Glide);
			if (Index < LyricsFullLines.getChildCount()) Shade((TextView) LyricsFullLines.getChildAt(Index), Shade, Glide);
		}
	}

	private void Shade(TextView Line, int To, boolean Glide) {
		int From = Line.getCurrentTextColor();
		if (!Glide || From == To) {
			Line.setTextColor(To);
			return;
		}

		android.animation.ValueAnimator Fade = android.animation.ValueAnimator.ofArgb(From, To);
		Fade.setDuration(320);
		Fade.addUpdateListener(Step -> Line.setTextColor((Integer) Step.getAnimatedValue()));
		Fade.start();
	}

	private void FollowLyrics() {
		if (CurrentLyrics == null || !CurrentLyrics.Synced || CurrentLyrics.Empty()) return;

		int Before = LyricsLine;
		ColorLyrics(false);
		if (LyricsLine == Before || LyricsLine < 0) return;

		if (LyricsLine < LyricsCardLines.getChildCount()) {
			View Line = LyricsCardLines.getChildAt(LyricsLine);
			float Target = -Math.max(0, Line.getTop() - LyricsWindow.getHeight() * 0.3f);
			LyricsCardLines.animate().translationY(Target).setDuration(520).setInterpolator(Look.Ease).start();
		}

		if (LyricsFull.getVisibility() == View.VISIBLE && System.currentTimeMillis() - LyricsTouched > 3500 && LyricsLine < LyricsFullLines.getChildCount()) {
			View Line = LyricsFullLines.getChildAt(LyricsLine);
			LyricsFullScroll.smoothScrollTo(0, Math.max(0, Line.getTop() - (int) (LyricsFullScroll.getHeight() * 0.32f)));
		}
	}

	// --> Pages opened on top of a tab: settings and remix <--
	void OpenPage(View Page) {
		Stack.add(Page);
		Motion = 1;
		ShowContent();
	}

	private LinearLayout PageStart(ScrollView Scroller, String Title) {
		Scroller.setVerticalScrollBarEnabled(false);
		LinearLayout Page = new LinearLayout(this);
		Page.setOrientation(LinearLayout.VERTICAL);
		Page.setPadding(0, 0, 0, Dp(28));
		Scroller.addView(Page);
		LinearLayout Bar = new LinearLayout(this);
		Bar.setGravity(Gravity.CENTER_VERTICAL);
		Bar.setPadding(Dp(4), Dp(4), Dp(16), Dp(4));
		ImageView Back = Look.Icon(this, R.drawable.ic_arrow_back, 24, Color.WHITE);
		Back.setOnClickListener(Target -> onBackPressed());
		Bar.addView(Back);
		TextView Name = Look.Text(this, Title, 22, Color.WHITE, 800);
		Name.setPadding(Dp(6), 0, 0, 0);
		Bar.addView(Name);
		Page.addView(Bar);
		return Page;
	}

	private TextView Heading(String Title) {
		TextView Label = Look.Text(this, Title.toUpperCase(Locale.ROOT), 12, Accent, 750);
		Label.setLetterSpacing(0.08f);
		Label.setPadding(Dp(20), Dp(22), Dp(20), Dp(4));
		return Label;
	}

	private LinearLayout Group() {
		LinearLayout Box = new LinearLayout(this);
		Box.setOrientation(LinearLayout.VERTICAL);
		Box.setPadding(Dp(20), 0, Dp(20), 0);
		return Box;
	}

	// --> Settings <--
	private View BuildSettings() {
		ScrollView Scroller = new ScrollView(this);
		LinearLayout Page = PageStart(Scroller, "Settings");

		Page.addView(Heading("Playback"));
		LinearLayout Box = Group();
		LinearLayout Top = new LinearLayout(this);
		Top.setGravity(Gravity.CENTER_VERTICAL);
		Top.setPadding(0, Dp(12), 0, 0);
		Top.addView(Titled("Crossfade", "Each song fades into the next. Off plays them back to back.", 16), new LinearLayout.LayoutParams(0, -2, 1));
		TextView Value = Look.Text(this, "", 14, Accent, 700);
		Top.addView(Value);
		Box.addView(Top);
		SeekBar Fade = new SeekBar(this);
		Fade.setMax(12);
		Fade.setProgress(Music.CrossfadeMs / 1000);
		Fade.setProgressTintList(ColorStateList.valueOf(Accent));
		Fade.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
		Fade.setProgressBackgroundTintList(ColorStateList.valueOf(0x40FFFFFF));
		Value.setText(Music.CrossfadeMs == 0 ? "Off" : Music.CrossfadeMs / 1000 + " s");
		Fade.setOnSeekBarChangeListener(new FadeWatcher(this, Value));
		Box.addView(Fade, new LinearLayout.LayoutParams(-1, -2));
		Box.addView(Toggle("Gapless playback", "No silence between songs.", Music.Gapless, On -> Music.SetGapless(On)));
		Box.addView(Toggle("Soft pause", "Fades out and in when you pause and play.", Music.SoftPause, On -> Music.SetSoftPause(On)));
		Box.addView(Toggle("Previous restarts the song first", "On: Previous rewinds a song past 3 seconds; press again to go back.", Music.RestartFirst, On -> Music.SetRestartFirst(On)));
		Page.addView(Box);

		Page.addView(Heading("Theme"));
		android.widget.HorizontalScrollView Swatches = new android.widget.HorizontalScrollView(this);
		Swatches.setHorizontalScrollBarEnabled(false);
		LinearLayout Row = new LinearLayout(this);
		Row.setPadding(Dp(14), Dp(10), Dp(14), Dp(4));
		for (String Name : Look.ThemeNames) Row.addView(Swatch(Name));
		Swatches.addView(Row);
		Page.addView(Swatches);

		Page.addView(Heading("Library"));
		LinearLayout Shelf = Group();
		LinearLayout HiddenRow = new LinearLayout(this);
		HiddenRow.setGravity(Gravity.CENTER_VERTICAL);
		HiddenRow.setPadding(0, Dp(12), 0, Dp(4));
		LinearLayout HiddenWords = new LinearLayout(this);
		HiddenWords.setOrientation(LinearLayout.VERTICAL);
		HiddenWords.addView(Titled("Removed songs", "Removed songs stay out of the library. The files aren't deleted.", 16));
		TextView HiddenAbout = Look.Text(this, Lists.Hidden.isEmpty() ? "None." : Count(Lists.Hidden.size()) + " removed. Tap to bring back.", 13, Muted, 450);
		HiddenAbout.setPadding(0, Dp(4), Dp(12), 0);
		HiddenWords.addView(HiddenAbout);
		HiddenRow.addView(HiddenWords, new LinearLayout.LayoutParams(0, -2, 1));
		if (!Lists.Hidden.isEmpty()) {
			Look.Press(HiddenRow);
			HiddenRow.setOnClickListener(Target -> ShowHidden());
		}

		Shelf.addView(HiddenRow);
		Page.addView(Shelf);

		Page.addView(Heading("Sync with your PC"));
		SyncArea = Group();
		Page.addView(SyncArea);
		FillSync();

		Page.addView(Heading("About"));
		LinearLayout Facts = Group();
		Facts.addView(Fact("Your version", com.starfetch.app.Updater.CurrentName(this) + "  -  build " + com.starfetch.app.Updater.CurrentCode(this)));
		LinearLayout LatestRow = Fact("Newest on GitHub", "Checking…");
		TextView Latest = (TextView) ((LinearLayout) LatestRow.getChildAt(0)).getChildAt(1);
		Facts.addView(LatestRow);
		TextView Verdict = Look.Text(this, "", 14, Muted, 600);
		Verdict.setPadding(0, Dp(14), 0, Dp(12));
		Facts.addView(Verdict);
		LinearLayout Buttons = new LinearLayout(this);
		TextView Again = Look.Button(this, "Check again", 0, false);
		TextView Update = Look.Button(this, "Update now", R.drawable.ic_download, true);
		Update.setVisibility(View.GONE);
		Buttons.addView(Again);
		Buttons.addView(Look.Gap(this, 10, 1));
		Buttons.addView(Update);
		Facts.addView(Buttons);
		Page.addView(Facts);
		Again.setOnClickListener(Target -> CheckLatest(Latest, Verdict, Update));
		Update.setOnClickListener(Target -> {
			Verdict.setText("Downloading the update…");
			com.starfetch.app.Updater.Check(this, true);
		});
		CheckLatest(Latest, Verdict, Update);
		return Scroller;
	}

	// --> Remix <--
	private View BuildRemix() {
		if (RemixBeat == null || RemixVocal == null) {
			Song[] Pair = Remix.RandomPair(Songs.Songs, RemixBeat, RemixVocal);
			if (Pair != null) {
				RemixBeat = Pair[0];
				RemixVocal = Pair[1];
			}
		}

		ScrollView Scroller = new ScrollView(this);
		LinearLayout Page = PageStart(Scroller, "Remix");
		TextView Intro = Look.Text(this, "One song's instrumental with another's vocals, matched to its BPM.", 13.5f, Muted, 450);
		Intro.setPadding(Dp(20), Dp(2), Dp(20), Dp(14));
		LinearLayout IntroRow = new LinearLayout(this);
		IntroRow.setGravity(Gravity.CENTER_VERTICAL);
		IntroRow.setPadding(Dp(20), Dp(2), Dp(20), Dp(14));
		Intro.setPadding(0, 0, 0, 0);
		IntroRow.addView(Intro, new LinearLayout.LayoutParams(0, -2, 1));
		IntroRow.addView(InfoDot("Remix", "An AI model splits vocals from music on your phone. The vocals are re-timed to the instrumental's BPM (same pitch) and lined up on its beat. Split songs are kept, so remixing them again is quick.\n\nUses Spleeter (Deezer) and UVR's MDX-Net, run with sherpa-onnx."));
		Page.addView(IntroRow);
		if (Remix.CanSeparate(this)) {
			RemixQuality = new LinearLayout(this);
			RemixQuality.setOrientation(LinearLayout.VERTICAL);
			RemixQuality.setPadding(Dp(20), 0, Dp(20), Dp(14));
			Page.addView(RemixQuality);
			FillQuality();
		}
		if (RemixBeat == null || RemixVocal == null) {
			TextView Nothing = Look.Text(this, "Add at least two songs to your library to make a remix.", 15, Color.WHITE, 600);
			Nothing.setPadding(Dp(20), Dp(10), Dp(20), 0);
			Page.addView(Nothing);
			return Scroller;
		}

		RemixBeatCard = PickCard("Instrumental from", true);
		Page.addView(RemixBeatCard);
		ImageView Swap = Look.Icon(this, R.drawable.ic_swap, 24, Color.WHITE);
		Swap.setOnClickListener(Target -> {
			Song Keep = RemixBeat;
			RemixBeat = RemixVocal;
			RemixVocal = Keep;
			FillPick(RemixBeatCard, RemixBeat);
			FillPick(RemixVocalCard, RemixVocal);
		});
		LinearLayout.LayoutParams SwapPlace = new LinearLayout.LayoutParams(-2, -2);
		SwapPlace.gravity = Gravity.CENTER_HORIZONTAL;
		Page.addView(Swap, SwapPlace);
		RemixVocalCard = PickCard("Vocals from", false);
		Page.addView(RemixVocalCard);

		LinearLayout Buttons = new LinearLayout(this);
		Buttons.setPadding(Dp(16), Dp(18), Dp(16), 0);
		TextView Random = Look.Button(this, "Randomize", R.drawable.ic_shuffle, false);
		Random.setOnClickListener(Target -> {
			Song[] Pair = Remix.RandomPair(Songs.Songs, null, null);
			if (Pair == null) return;

			RemixBeat = Pair[0];
			RemixVocal = Pair[1];
			FillPick(RemixBeatCard, RemixBeat);
			FillPick(RemixVocalCard, RemixVocal);
		});
		Buttons.addView(Random, new LinearLayout.LayoutParams(0, -2, 1));
		Buttons.addView(Look.Gap(this, 10, 1));
		RemixMake = Look.Button(this, "Make remix", R.drawable.ic_remix, true);
		RemixMake.setOnClickListener(Target -> {
			if (Remix.Busy) {
				Remix.Cancel();
				return;
			}

			Remix.Start(this, RemixBeat, RemixVocal);
		});
		Buttons.addView(RemixMake, new LinearLayout.LayoutParams(0, -2, 1));
		Page.addView(Buttons);

		RemixStatus = Look.Text(this, "", 13.5f, Muted, 500);
		RemixStatus.setPadding(Dp(20), Dp(14), Dp(20), Dp(6));
		Page.addView(RemixStatus);
		RemixBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
		RemixBar.setMax(1000);
		RemixBar.setProgressTintList(ColorStateList.valueOf(Accent));
		RemixBar.setIndeterminateTintList(ColorStateList.valueOf(Accent));
		RemixBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x22FFFFFF));
		LinearLayout.LayoutParams BarPlace = new LinearLayout.LayoutParams(-1, Dp(6));
		BarPlace.leftMargin = Dp(20);
		BarPlace.rightMargin = Dp(20);
		Page.addView(RemixBar, BarPlace);
		RemixResult = new LinearLayout(this);
		RemixResult.setOrientation(LinearLayout.VERTICAL);
		Page.addView(RemixResult);
		FillPick(RemixBeatCard, RemixBeat);
		FillPick(RemixVocalCard, RemixVocal);
		RefreshRemix();
		return Scroller;
	}

	private void FillQuality() {
		// --> Note: Fast (Spleeter) or Best (MDX-Net); Best needs more memory, so it's only offered on phones with enough
		if (RemixQuality == null) return;

		RemixQuality.removeAllViews();
		String Now = Remix.Quality(this);
		boolean Roomy = Remix.PhoneMemoryMb(this) >= 5500;
		if (!Roomy && Remix.Best.equals(Now)) {
			Remix.SetQuality(this, Remix.Fast);
			Now = Remix.Fast;
		}

		LinearLayout Row = new LinearLayout(this);
		Row.setGravity(Gravity.CENTER_VERTICAL);
		Row.addView(Look.Text(this, "Separation", 14, Color.WHITE, 650), new LinearLayout.LayoutParams(0, -2, 1));
		TextView FastPill = Look.Pill(this, "Fast", Remix.Fast.equals(Now));
		FastPill.setOnClickListener(Target -> {
			Remix.SetQuality(this, Remix.Fast);
			FillQuality();
		});
		Row.addView(FastPill);
		Row.addView(Look.Gap(this, 8, 1));
		TextView BestPill = Look.Pill(this, "Best", Remix.Best.equals(Now));
		BestPill.setAlpha(Roomy ? 1f : 0.4f);
		BestPill.setOnClickListener(Target -> {
			if (Remix.PhoneMemoryMb(this) < 5500) {
				Toast.makeText(this, "Best needs a phone with at least 6 GB of memory.", Toast.LENGTH_SHORT).show();
				return;
			}

			Remix.SetQuality(this, Remix.Best);
			FillQuality();
		});
		Row.addView(BestPill);
		RemixQuality.addView(Row);
		String About = Remix.Fast.equals(Now)
				? "Under a minute per song. Faint music may stay behind the voice."
				: "Cleanest result. A few minutes per song, about 1.2 GB of memory.";
		TextView Under = Look.Text(this, About, 12.5f, Muted, 450);
		Under.setPadding(0, Dp(6), 0, 0);
		RemixQuality.addView(Under);
	}

	private LinearLayout PickCard(String Label, boolean IsBeat) {
		LinearLayout Card = new LinearLayout(this);
		Card.setGravity(Gravity.CENTER_VERTICAL);
		Card.setBackground(Look.Round(Look.Surface, Dp(12)));
		Card.setPadding(Dp(12), Dp(12), Dp(4), Dp(12));
		ImageView Cover = Look.Art(this, 6);
		Card.addView(Cover, new LinearLayout.LayoutParams(Dp(56), Dp(56)));
		LinearLayout Words = new LinearLayout(this);
		Words.setOrientation(LinearLayout.VERTICAL);
		Words.setPadding(Dp(12), 0, Dp(4), 0);
		TextView Kind = Look.Line(this, Label.toUpperCase(Locale.ROOT), 11, Accent, 750);
		Kind.setLetterSpacing(0.08f);
		Words.addView(Kind);
		TextView Name = Look.Line(this, "", 15.5f, Color.WHITE, 650);
		Name.setPadding(0, Dp(4), 0, 0);
		Words.addView(Name);
		TextView Sub = Look.Line(this, "", 13, Muted, 500);
		Sub.setPadding(0, Dp(3), 0, 0);
		Words.addView(Sub);
		Card.addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
		ImageView Dice = Look.Icon(this, R.drawable.ic_shuffle, 22, Muted);
		Dice.setOnClickListener(Target -> {
			// --> Note: a new random pick for just this side
			Song[] Pair = Remix.RandomPair(Songs.Songs, IsBeat ? null : RemixBeat, IsBeat ? RemixVocal : null);
			if (Pair == null) return;

			if (IsBeat) RemixBeat = Pair[0];
			else RemixVocal = Pair[1];
			FillPick(Card, IsBeat ? RemixBeat : RemixVocal);
		});
		Card.addView(Dice);
		Look.Press(Card);
		Card.setOnClickListener(Target -> PickSong(IsBeat));
		LinearLayout.LayoutParams Place = new LinearLayout.LayoutParams(-1, -2);
		Place.leftMargin = Dp(16);
		Place.rightMargin = Dp(16);
		Card.setLayoutParams(Place);
		return Card;
	}

	private void FillPick(LinearLayout Card, Song Item) {
		if (Card == null || Item == null) return;

		ImageView Cover = (ImageView) Card.getChildAt(0);
		LinearLayout Words = (LinearLayout) Card.getChildAt(1);
		Art.Into(Cover, Item, 160, R.drawable.ic_note);
		((TextView) Words.getChildAt(1)).setText(Item.Title);
		double Bpm = Remix.KnownBpm(this, Item);
		String Extra = (Item.Duration > 0 ? " - " + Song.Time(Item.Duration) : "") + (Bpm > 0 ? " - " + Math.round(Bpm) + " BPM" : "");
		((TextView) Words.getChildAt(2)).setText(Item.Artist + Extra);
	}

	private void PickSong(boolean IsBeat) {
		Sheet Menu = new Sheet(this).Header(null, 0, IsBeat ? "Instrumental from" : "Vocals from", "Pick a song");
		EditText Search = new EditText(this);
		Search.setHint("Search your songs");
		Search.setHintTextColor(Look.Faint);
		Search.setTextColor(Color.WHITE);
		Search.setTextSize(15);
		Search.setSingleLine(true);
		Search.setBackground(Look.Round(Look.Raised, Dp(10)));
		Search.setPadding(Dp(14), Dp(10), Dp(14), Dp(10));
		LinearLayout.LayoutParams SearchPlace = new LinearLayout.LayoutParams(-1, -2);
		SearchPlace.leftMargin = Dp(16);
		SearchPlace.rightMargin = Dp(16);
		SearchPlace.bottomMargin = Dp(8);
		Search.setLayoutParams(SearchPlace);
		Menu.AddView(Search);
		LinearLayout Results = new LinearLayout(this);
		Results.setOrientation(LinearLayout.VERTICAL);
		Menu.AddView(Results);
		Runnable Fill = () -> {
			Results.removeAllViews();
			String Wanted = Search.getText().toString().trim().toLowerCase(Locale.ROOT);
			int Shown = 0;
			for (Song Item : Songs.Songs) {
				if (Shown >= 60) break;
				if (!Wanted.isEmpty() && !Item.Search.contains(Wanted)) continue;

				Shown++;
				LinearLayout Row = new LinearLayout(this);
				Row.setGravity(Gravity.CENTER_VERTICAL);
				Row.setPadding(Dp(20), Dp(8), Dp(20), Dp(8));
				ImageView Cover = Look.Art(this, 4);
				Art.Into(Cover, Item, 160, R.drawable.ic_note);
				Row.addView(Cover, new LinearLayout.LayoutParams(Dp(44), Dp(44)));
				LinearLayout Words = new LinearLayout(this);
				Words.setOrientation(LinearLayout.VERTICAL);
				Words.setPadding(Dp(12), 0, 0, 0);
				Words.addView(Look.Line(this, Item.Title, 15, Color.WHITE, 550));
				TextView Under = Look.Line(this, Item.Artist + (Item.Duration > 0 ? " - " + Song.Time(Item.Duration) : ""), 13, Muted, 450);
				Under.setPadding(0, Dp(3), 0, 0);
				Words.addView(Under);
				Row.addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
				Look.Press(Row);
				Row.setOnClickListener(Tap -> {
					Menu.Close();
					if (IsBeat) RemixBeat = Item;
					else RemixVocal = Item;
					FillPick(IsBeat ? RemixBeatCard : RemixVocalCard, Item);
				});
				Results.addView(Row);
			}

			if (Shown == 0) {
				TextView None = Look.Text(this, "No songs match.", 14, Muted, 500);
				None.setPadding(Dp(20), Dp(12), Dp(20), Dp(12));
				Results.addView(None);
			}
		};
		Search.addTextChangedListener(new Typing(Fill));
		Fill.run();
		Menu.Show();
	}

	static final class Typing implements android.text.TextWatcher {
		private final Runnable Then;

		Typing(Runnable Then) {
			this.Then = Then;
		}

		@Override
		public void beforeTextChanged(CharSequence Text, int Start, int Count, int After) {
		}

		@Override
		public void onTextChanged(CharSequence Text, int Start, int Before, int Count) {
		}

		@Override
		public void afterTextChanged(android.text.Editable Text) {
			Then.run();
		}
	}

	private void RefreshRemix() {
		// --> Note: a finished remix starts playing by itself, once
		Remix.Made Done = Remix.Last;
		if (!Remix.Busy && Done != null && Done != RemixPlayed && Remix.Problem.isEmpty()) {
			RemixPlayed = Done;
			Music.PlayAlone(Done.Playable, "Remix", "Remix");
		}

		if (RemixStatus == null) return;

		RemixMake.setText(Remix.Busy ? "Cancel" : "Make remix");
		if (Remix.Busy) {
			RemixStatus.setText(Remix.Step + (Remix.Progress >= 0 ? "  -  " + Math.round(Remix.Progress * 100) + "%" : ""));
			RemixStatus.setTextColor(Muted);
			RemixBar.setVisibility(View.VISIBLE);
			RemixBar.setIndeterminate(Remix.Progress < 0);
			if (Remix.Progress >= 0) RemixBar.setProgress(Math.round(Remix.Progress * 1000));
		} else {
			RemixBar.setVisibility(View.GONE);
			RemixStatus.setText(Remix.Problem);
			RemixStatus.setTextColor(Look.Danger);
			RemixStatus.setVisibility(Remix.Problem.isEmpty() ? View.GONE : View.VISIBLE);
		}

		if (Remix.Busy) RemixStatus.setVisibility(View.VISIBLE);
		RemixResult.removeAllViews();
		if (Done == null) return;

		LinearLayout Card = new LinearLayout(this);
		Card.setOrientation(LinearLayout.VERTICAL);
		Card.setBackground(Look.Round(Look.Surface, Dp(12)));
		Card.setPadding(Dp(16), Dp(14), Dp(16), Dp(16));
		TextView Kind = Look.Line(this, "LAST REMIX", 11, Accent, 750);
		Kind.setLetterSpacing(0.08f);
		Card.addView(Kind);
		TextView Name = Look.Text(this, Done.Playable.Title, 16, Color.WHITE, 700);
		Name.setPadding(0, Dp(6), 0, 0);
		Card.addView(Name);
		TextView By = Look.Line(this, Done.Playable.Artist, 13, Muted, 500);
		By.setPadding(0, Dp(3), 0, 0);
		Card.addView(By);
		TextView Speed = Look.Text(this, TempoLine(Done) + (Done.Method.isEmpty() ? "" : " " + Done.Method), 13, Color.WHITE, 500);
		Speed.setPadding(0, Dp(10), 0, Dp(12));
		Card.addView(Speed);
		LinearLayout Buttons = new LinearLayout(this);
		TextView Play = Look.Button(this, "Play", R.drawable.ic_play, true);
		Play.setOnClickListener(Target -> {
			if (Done.Output.isFile()) Music.PlayAlone(Done.Playable, "Remix", "Remix");
		});
		Buttons.addView(Play, new LinearLayout.LayoutParams(0, -2, 1));
		Buttons.addView(Look.Gap(this, 10, 1));
		TextView Keep = Look.Button(this, Done.Saved ? "Saved" : "Save to library", Done.Saved ? 0 : R.drawable.ic_download, false);
		Keep.setAlpha(Done.Saved ? 0.6f : 1f);
		Keep.setOnClickListener(Target -> {
			if (Done.Saved) return;

			Keep.setText("Saving…");
			Remix.Save(this, Done, () -> {
				if (Done.Saved) Toast.makeText(this, "Saved to Download/Starfetch/Remixes", Toast.LENGTH_SHORT).show();
				LoadLibrary();
				RefreshRemix();
			});
		});
		Buttons.addView(Keep, new LinearLayout.LayoutParams(0, -2, 1));
		Card.addView(Buttons);
		LinearLayout.LayoutParams Place = new LinearLayout.LayoutParams(-1, -2);
		Place.leftMargin = Dp(16);
		Place.rightMargin = Dp(16);
		Place.topMargin = Dp(18);
		RemixResult.addView(Card, Place);
	}

	private static String TempoLine(Remix.Made Done) {
		long Beat = Math.round(Done.BeatBpm);
		long Vocal = Math.round(Done.VocalBpm);
		double Change = Done.Ratio - 1;
		String How;
		if (Math.abs(Change) < 0.004) How = "already at the same tempo";
		else How = (Change > 0 ? "sped up " : "slowed down ") + Math.max(1, Math.round(Math.abs(Change) * 100)) + "% from " + Vocal + " BPM";
		boolean Half = Math.abs(Done.VocalBpm * Done.Ratio - Done.BeatBpm) > 2;
		return "Instrumental at " + Beat + " BPM. Vocals " + How + (Half ? " (matched in half or double time)" : "") + ".";
	}

	// --> Sync with the PC <--
	private void PollSync() {
		// --> Note: songs sent from the PC arrive within 30 seconds while this screen is open
		if (!Resumed) return;

		if (HasPermission()) Sync.Poll(this);
		Main.postDelayed(PollTask, 30000);
	}

	private void RefreshSync() {
		// --> Note: when sync changed songs or lists, the library is read again so it all shows up
		if (Sync.Revision != SyncSeen && !Sync.Busy) {
			SyncSeen = Sync.Revision;
			LoadLibrary();
		}

		FillSync();
	}

	private void FillSync() {
		if (SyncArea == null) return;

		SyncArea.removeAllViews();
		if (!Sync.Paired(this)) {
			TextView About = Look.Text(this, "Keep your music the same here and on your PC, over Wi-Fi.", 13, Muted, 450);
			About.setPadding(0, Dp(10), 0, Dp(12));
			SyncArea.addView(About);
			if (!Sync.Problem.isEmpty()) {
				TextView Trouble = Look.Text(this, Sync.Problem, 13, Look.Danger, 550);
				Trouble.setPadding(0, 0, 0, Dp(10));
				SyncArea.addView(Trouble);
			}

			TextView Pair = Look.Button(this, "Pair with PC", 0, true);
			Pair.setOnClickListener(Target -> PairSheet());
			LinearLayout Row = new LinearLayout(this);
			Row.addView(Pair);
			SyncArea.addView(Row);
			return;
		}

		SyncArea.addView(Fact("Paired with", Sync.PcName(this)));
		TextView State = Look.Text(this, "", 13.5f, Muted, 550);
		State.setPadding(0, Dp(12), 0, Dp(6));
		long Last = Sync.LastSync(this);
		if (Sync.Busy) {
			State.setText(Sync.Step + (Sync.Progress >= 0 ? "  -  " + Math.round(Sync.Progress * 100) + "%" : ""));
			State.setTextColor(Accent);
		} else if (!Sync.Problem.isEmpty()) {
			State.setText(Sync.Problem);
			State.setTextColor(Look.Danger);
		} else {
			State.setText(Last == 0 ? "Not synced yet." : "Last synced " + android.text.format.DateUtils.getRelativeTimeSpanString(Last, System.currentTimeMillis(), 60000) + ".");
		}

		SyncArea.addView(State);
		if (Sync.Busy) {
			ProgressBar Bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
			Bar.setMax(1000);
			Bar.setIndeterminate(Sync.Progress < 0);
			if (Sync.Progress >= 0) Bar.setProgress(Math.round(Sync.Progress * 1000));
			Bar.setProgressTintList(ColorStateList.valueOf(Accent));
			Bar.setIndeterminateTintList(ColorStateList.valueOf(Accent));
			Bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x22FFFFFF));
			SyncArea.addView(Bar, new LinearLayout.LayoutParams(-1, Dp(6)));
		}

		LinearLayout Buttons = new LinearLayout(this);
		Buttons.setPadding(0, Dp(10), 0, 0);
		TextView Now = Look.Button(this, Sync.Busy ? "Syncing…" : "Sync now", R.drawable.ic_shuffle, true);
		Now.setAlpha(Sync.Busy ? 0.5f : 1f);
		Now.setOnClickListener(Target -> Sync.Start(this));
		Buttons.addView(Now);
		Buttons.addView(Look.Gap(this, 10, 1));
		TextView Forget = Look.Button(this, "Unpair", 0, false);
		Forget.setOnClickListener(Target -> {
			if (Sync.Busy) return;

			Sync.Unpair(this);
			FillSync();
		});
		Buttons.addView(Forget);
		SyncArea.addView(Buttons);
		SyncArea.addView(Toggle("Copy every song", "Off: only songs you send go across (Send to PC in a song's menu). Likes, playlists and edits sync either way.\n\nSyncs when the app opens on Wi-Fi, with Starfetch Music open on the PC. PC songs go to Download/Starfetch/Music.", Sync.AllSongs(this), On -> Sync.SetAllSongs(this, On)));
	}

	private void PairSheet() {
		// --> Note: finds Starfetch PCs on the Wi-Fi, or takes the address shown in the PC's settings, then asks for the PC's code
		Sheet Menu = new Sheet(this).Header(null, 0, "Pair with your PC", "On your PC: Starfetch Music → Settings → Pair a phone");
		LinearLayout Body = new LinearLayout(this);
		Body.setOrientation(LinearLayout.VERTICAL);
		Body.setPadding(Dp(20), Dp(4), Dp(20), Dp(12));
		Menu.AddView(Body);
		TextView Status = Look.Text(this, "Looking for PCs on your Wi-Fi…", 14, Muted, 500);
		Body.addView(Status);
		LinearLayout Found = new LinearLayout(this);
		Found.setOrientation(LinearLayout.VERTICAL);
		Body.addView(Found);
		TextView Typed = Look.Text(this, "Can't find it? Type the PC's address", 14, Accent, 600);
		Typed.setPadding(0, Dp(14), 0, Dp(4));
		Typed.setOnClickListener(Target -> AskCode(Body, null, 0, "your PC"));
		Body.addView(Typed);
		Menu.Show();
		Sync.Find(Pcs -> {
			if (Found.getParent() == null) return;

			Found.removeAllViews();
			Status.setText(Pcs.isEmpty() ? "No PC found. Open Starfetch Music on the PC, on the same Wi-Fi." : "Tap your PC:");
			for (SyncClient.Pc Pc : Pcs) {
				LinearLayout Row = new LinearLayout(this);
				Row.setGravity(Gravity.CENTER_VERTICAL);
				Row.setPadding(0, Dp(12), 0, Dp(12));
				LinearLayout Words = new LinearLayout(this);
				Words.setOrientation(LinearLayout.VERTICAL);
				Words.addView(Look.Text(this, Pc.Name, 16, Color.WHITE, 650));
				Words.addView(Look.Text(this, Pc.Host, 12.5f, Muted, 450));
				Row.addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
				Look.Press(Row);
				Row.setOnClickListener(Target -> AskCode(Body, Pc.Host, Pc.Port, Pc.Name));
				Found.addView(Row);
			}
		});
	}

	private void AskCode(LinearLayout Body, String Host, int Port, String Name) {
		Body.removeAllViews();
		Body.addView(Look.Text(this, Host == null ? "Type the PC's address and the code, both shown in Starfetch Music's settings on the PC." : "Type the code shown on " + Name + ".", 14, Color.WHITE, 550));
		EditText Address = null;
		if (Host == null) {
			Address = Field("PC address, like 192.168.1.20", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
			Body.addView(Address);
		}

		EditText Code = Field("6-digit code", android.text.InputType.TYPE_CLASS_NUMBER);
		Body.addView(Code);
		TextView Trouble = Look.Text(this, "", 13, Look.Danger, 550);
		Trouble.setPadding(0, Dp(8), 0, 0);
		Body.addView(Trouble);
		TextView Go = Look.Button(this, "Pair", 0, true);
		LinearLayout Row = new LinearLayout(this);
		Row.setPadding(0, Dp(12), 0, 0);
		Row.addView(Go);
		Body.addView(Row);
		EditText Where = Address;
		Go.setOnClickListener(Target -> {
			String To = Where == null ? Host : Where.getText().toString().trim();
			String Digits = Code.getText().toString().replaceAll("\\D", "");
			if (To == null || To.isEmpty() || Digits.length() != 6) {
				Trouble.setText(To == null || To.isEmpty() ? "Type the PC's address." : "The code has 6 digits.");
				return;
			}

			Go.setText("Pairing…");
			Trouble.setText("");
			Sync.Pair(this, To, Port > 0 ? Port : SyncClient.Port, Digits, Problem -> {
				if (Problem != null) {
					Go.setText("Pair");
					Trouble.setText(Problem);
					return;
				}

				Body.removeAllViews();
				Body.addView(Look.Text(this, "Paired with " + Sync.PcName(this) + ". Syncing now, you can close this.", 15, Look.Good, 600));
				FillSync();
			});
		});
		Code.requestFocus();
	}

	private EditText Field(String Hint, int Kind) {
		EditText Box = new EditText(this);
		Box.setHint(Hint);
		Box.setHintTextColor(Look.Faint);
		Box.setTextColor(Color.WHITE);
		Box.setTextSize(16);
		Box.setSingleLine(true);
		Box.setInputType(Kind);
		Box.setBackground(Look.Round(Look.Raised, Dp(10)));
		Box.setPadding(Dp(14), Dp(10), Dp(14), Dp(10));
		LinearLayout.LayoutParams Place = new LinearLayout.LayoutParams(-1, -2);
		Place.topMargin = Dp(12);
		Box.setLayoutParams(Place);
		return Box;
	}

	private View Swatch(String Name) {
		// --> Note: a circle in the theme's surface color ringed with its accent; picking one redraws the app in it
		int[] Colors = Look.ThemeOf(Name);
		boolean On = Name.equals(Look.Theme);
		LinearLayout Box = new LinearLayout(this);
		Box.setOrientation(LinearLayout.VERTICAL);
		Box.setGravity(Gravity.CENTER_HORIZONTAL);
		Box.setPadding(Dp(6), 0, Dp(6), 0);
		View Dot = new View(this);
		GradientDrawable Fill = new GradientDrawable();
		Fill.setShape(GradientDrawable.OVAL);
		Fill.setColor(Colors[1]);
		Fill.setStroke(Dp(On ? 5 : 4), On ? Color.WHITE : Colors[6]);
		Dot.setBackground(Fill);
		Box.addView(Dot, new LinearLayout.LayoutParams(Dp(48), Dp(48)));
		TextView Label = Look.Text(this, Name, 12.5f, On ? Color.WHITE : Muted, On ? 700 : 500);
		Label.setPadding(0, Dp(6), 0, 0);
		Box.addView(Label);
		Look.Press(Box);
		Box.setOnClickListener(Target -> {
			if (Name.equals(Look.Theme)) return;

			Look.SetTheme(this, Name);
			ReopenSettings = true;
			recreate();
		});
		return Box;
	}

	private LinearLayout Fact(String Label, String Value) {
		LinearLayout Row = new LinearLayout(this);
		Row.setPadding(0, Dp(12), 0, 0);
		LinearLayout Words = new LinearLayout(this);
		Words.setOrientation(LinearLayout.VERTICAL);
		Words.addView(Look.Text(this, Label, 13, Muted, 500));
		TextView Shown = Look.Text(this, Value, 16, Color.WHITE, 650);
		Shown.setPadding(0, Dp(3), 0, 0);
		Words.addView(Shown);
		Row.addView(Words, new LinearLayout.LayoutParams(-1, -2));
		return Row;
	}

	private void CheckLatest(TextView Latest, TextView Verdict, View Update) {
		Latest.setText("Checking…");
		Verdict.setText("");
		Update.setVisibility(View.GONE);
		int Mine = com.starfetch.app.Updater.CurrentCode(this);
		com.starfetch.app.Updater.Latest((Code, Name, Problem) -> {
			if (Problem != null) {
				Latest.setText("Couldn't reach GitHub");
				Verdict.setText("Check your connection and try again. (" + Problem + ")");
				Verdict.setTextColor(Look.Danger);
				return;
			}

			Latest.setText(Name + "  -  build " + Code);
			if (Code > Mine) {
				Verdict.setText("A newer version is out.");
				Verdict.setTextColor(Accent);
				Update.setVisibility(View.VISIBLE);
			} else {
				Verdict.setText(Code == Mine ? "You're up to date." : "You're ahead of GitHub.");
				Verdict.setTextColor(Look.Good);
			}
		});
	}

	interface Flip {
		void Set(boolean On);
	}

	// --> Note: a title with a small "i" next to it; tapping the "i" shows the explanation
	private LinearLayout Titled(String Title, String About, float Size) {
		LinearLayout Line = new LinearLayout(this);
		Line.setGravity(Gravity.CENTER_VERTICAL);
		Line.addView(Look.Text(this, Title, Size, Color.WHITE, 650));
		if (About != null && !About.isEmpty()) Line.addView(InfoDot(Title, About));
		return Line;
	}

	private TextView InfoDot(String Title, String About) {
		TextView Dot = Look.Text(this, "i", 11, Muted, 700);
		Dot.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD_ITALIC));
		Dot.setGravity(Gravity.CENTER);
		GradientDrawable Ring = new GradientDrawable();
		Ring.setShape(GradientDrawable.OVAL);
		Ring.setStroke(Dp(1), Look.Line);
		Dot.setBackground(Ring);
		LinearLayout.LayoutParams Spot = new LinearLayout.LayoutParams(Dp(20), Dp(20));
		Spot.leftMargin = Dp(8);
		Dot.setLayoutParams(Spot);
		Dot.setContentDescription("About " + Title);
		Dot.setOnClickListener(Target -> new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
				.setTitle(Title)
				.setMessage(About)
				.setPositiveButton("OK", null)
				.show());
		return Dot;
	}

	private View Toggle(String Title, String About, boolean On, Flip Then) {
		LinearLayout Row = new LinearLayout(this);
		Row.setGravity(Gravity.CENTER_VERTICAL);
		Row.setPadding(0, Dp(14), 0, Dp(4));
		LinearLayout Words = new LinearLayout(this);
		Words.setOrientation(LinearLayout.VERTICAL);
		Words.addView(Titled(Title, About, 16));
		Row.addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
		android.widget.Switch Switch = new android.widget.Switch(this);
		Switch.setChecked(On);
		Switch.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
		Switch.setTrackTintList(new ColorStateList(new int[][] { { android.R.attr.state_checked }, {} }, new int[] { Accent, Look.Line }));
		Switch.setOnCheckedChangeListener((Button, Checked) -> Then.Set(Checked));
		Row.addView(Switch);
		return Row;
	}

	static final class FadeWatcher implements SeekBar.OnSeekBarChangeListener {
		private final MusicActivity Owner;
		private final TextView Value;

		FadeWatcher(MusicActivity Owner, TextView Value) {
			this.Owner = Owner;
			this.Value = Value;
		}

		@Override
		public void onProgressChanged(SeekBar Bar, int Seconds, boolean FromUser) {
			Value.setText(Seconds == 0 ? "Off" : Seconds + " s");
		}

		@Override
		public void onStartTrackingTouch(SeekBar Bar) {
		}

		@Override
		public void onStopTrackingTouch(SeekBar Bar) {
			Owner.Music.SetCrossfade(Bar.getProgress());
		}
	}

	// --> Removing and deleting songs <--
	private void HideSongs(List<Song> Items) {
		List<String> Paths = new ArrayList<>();
		for (Song Item : Items) Paths.add(Item.Path);
		Lists.Hide(Paths);
		AfterRemove(Items, Items.size() == 1 ? "Removed from your library" : "Removed " + Count(Items.size()) + " from your library");
	}

	private void DeleteSongs(List<Song> Items) {
		new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
				.setTitle(Items.size() == 1 ? "Delete \"" + Items.get(0).Title + "\"?" : "Delete " + Count(Items.size()) + "?")
				.setMessage("The file" + (Items.size() == 1 ? " is" : "s are") + " deleted from your phone for good, not just from Starfetch Music. To only take songs out of the library, use Remove from library.")
				.setPositiveButton("Delete", (Shown, Which) -> DeleteNow(Items))
				.setNegativeButton("Cancel", null)
				.show();
	}

	private void DeleteNow(List<Song> Items) {
		Context App = getApplicationContext();
		new Thread(() -> {
			List<Song> Done = new ArrayList<>();
			List<Song> Asking = new ArrayList<>();
			for (Song Item : Items) {
				try {
					// --> Note: songs Starfetch saved itself delete straight away; others need Android to ask you first
					if (App.getContentResolver().delete(Item.Link, null, null) > 0 || !new java.io.File(Item.Path).exists()) Done.add(Item);
					else Asking.add(Item);
				} catch (SecurityException Error) {
					Asking.add(Item);
				}
			}

			Main.post(() -> {
				if (!Done.isEmpty()) AfterRemove(Done, "Deleted " + Count(Done.size()));
				if (Asking.isEmpty()) return;

				if (Build.VERSION.SDK_INT >= 30) {
					List<android.net.Uri> Links = new ArrayList<>();
					for (Song Item : Asking) Links.add(Item.Link);
					try {
						PendingDelete = Asking;
						startIntentSenderForResult(MediaStore.createDeleteRequest(getContentResolver(), Links).getIntentSender(), DeleteCode, null, 0, 0, 0);
					} catch (Exception Error) {
						Toast.makeText(this, "Android didn't allow deleting " + Count(Asking.size()), Toast.LENGTH_LONG).show();
					}
				} else {
					Toast.makeText(this, "Android didn't allow deleting " + Count(Asking.size()) + ". Use Remove from library instead.", Toast.LENGTH_LONG).show();
				}
			});
		}, "delete").start();
	}

	private void AfterRemove(List<Song> Items, String Message) {
		ClearPicks();
		Set<String> Paths = new java.util.HashSet<>();
		for (Song Item : Items) Paths.add(Item.Path);
		Music.Remove(Paths);
		Toast.makeText(this, Message, Toast.LENGTH_SHORT).show();
		RebuildAfterLoad = !Stack.isEmpty();
		LoadLibrary();
	}

	private void ShowHidden() {
		List<String> Paths = new ArrayList<>(Lists.Hidden);
		Sheet Menu = new Sheet(this).Header(null, 0, "Removed songs", "Tap a song to put it back in your library");
		Menu.Add(R.drawable.ic_add, "Bring them all back", () -> {
			Lists.Unhide(Paths);
			Toast.makeText(this, "Back in your library", Toast.LENGTH_SHORT).show();
			LoadLibrary();
		});
		for (String Path : Paths) {
			String Name = new java.io.File(Path).getName().replaceAll("\\.[^.]+$", "");
			Menu.Add(R.drawable.ic_note, Name, () -> {
				Lists.Unhide(Collections.singletonList(Path));
				Toast.makeText(this, "Back in your library", Toast.LENGTH_SHORT).show();
				LoadLibrary();
			});
		}

		Menu.Show();
	}

	static final class MiniSwipe implements View.OnTouchListener {
		// --> Note: slide the mini player left or right to stop the music and put it away; a short tap still opens the player
		private final MusicActivity Owner;
		private final int Slop;
		private float StartX;
		private float StartY;
		private boolean Sliding;
		private android.view.VelocityTracker Speed;

		MiniSwipe(MusicActivity Owner) {
			this.Owner = Owner;
			Slop = ViewConfiguration.get(Owner).getScaledTouchSlop();
		}

		@Override
		public boolean onTouch(View Card, MotionEvent Event) {
			int Action = Event.getActionMasked();
			if (Action == MotionEvent.ACTION_DOWN) {
				StartX = Event.getRawX();
				StartY = Event.getRawY();
				Sliding = false;
				if (Speed != null) Speed.recycle();
				Speed = android.view.VelocityTracker.obtain();
				Card.animate().cancel();
				Card.animate().scaleX(0.97f).scaleY(0.97f).setDuration(110).setInterpolator(Look.Ease).start();
			}

			if (Speed != null) Speed.addMovement(Event);
			float Across = Event.getRawX() - StartX;
			if (Action == MotionEvent.ACTION_MOVE && !Sliding && Math.abs(Across) > Slop * 1.5f && Math.abs(Across) > Math.abs(Event.getRawY() - StartY) * 1.4f) {
				Sliding = true;
				Card.setPressed(false);
				MotionEvent Cancel = MotionEvent.obtain(Event);
				Cancel.setAction(MotionEvent.ACTION_CANCEL);
				Card.onTouchEvent(Cancel);
				Cancel.recycle();
				if (Card.getParent() != null) Card.getParent().requestDisallowInterceptTouchEvent(true);
			}

			if (Sliding && Action == MotionEvent.ACTION_MOVE) {
				Card.setTranslationX(Across);
				Card.setAlpha(Math.max(0.2f, 1f - Math.abs(Across) / Math.max(1f, Card.getWidth())));
				return true;
			}

			if (Action == MotionEvent.ACTION_UP || Action == MotionEvent.ACTION_CANCEL) {
				Card.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(Look.Spring).start();
				float Fling = 0;
				if (Speed != null) {
					Speed.computeCurrentVelocity(1000);
					Fling = Speed.getXVelocity();
					Speed.recycle();
					Speed = null;
				}

				if (!Sliding) return false;

				Sliding = false;
				boolean Away = Math.abs(Across) > Card.getWidth() * 0.35f || (Math.abs(Fling) > 1200 && Math.signum(Fling) == Math.signum(Across));
				if (Away) {
					float Side = Math.signum(Across == 0 ? Fling : Across);
					Card.animate().translationX(Side * Card.getWidth() * 1.1f).alpha(0f).setDuration(200).setInterpolator(Look.Ease).withEndAction(() -> {
						Owner.Music.Clear();
						Card.setTranslationX(0f);
						Card.setAlpha(1f);
					}).start();
				} else {
					Card.animate().translationX(0f).alpha(1f).setDuration(320).setInterpolator(Look.Spring).start();
				}

				return true;
			}

			return Sliding;
		}
	}

	// --> Keeping the player views up to date <--
	@Override
	public void Changed() {
		// --> Note: both the player and the downloads call this, so it refreshes both
		RefreshPlayer();
		if (Jobs != null) Jobs.notifyDataSetChanged();
		if (EngineLine != null) {
			EngineLine.setText(Downloads.EngineStatus);
			EngineLine.setVisibility(Downloads.EngineStatus.isEmpty() ? View.GONE : View.VISIBLE);
		}
	}

	private void RefreshPlayer() {
		Song Item = Music.Current();
		MiniHolder.setVisibility(Item == null ? View.GONE : View.VISIBLE);
		if (Item == null) {
			if (NowView.getVisibility() == View.VISIBLE) ShowNow(false);
			return;
		}

		boolean Playing = Music.IsPlaying();
		boolean Changed = Morph(MiniToggle, Playing);
		Morph(NowToggle, Playing);
		Morph(LyricsFullToggle, Playing);
		if (Changed) NowArt.animate().scaleX(Playing ? 1f : 0.88f).scaleY(Playing ? 1f : 0.88f).setDuration(Playing ? 520 : 380).setInterpolator(Playing ? Look.Spring : Look.Ease).start();
		if (Playing) StartFrames();
		NowShuffle.setImageTintList(ColorStateList.valueOf(Music.Shuffle ? Accent : 0xBBFFFFFF));
		NowRepeat.setImageResource(Music.Repeat == Player.RepeatOne ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
		NowRepeat.setImageTintList(ColorStateList.valueOf(Music.Repeat != Player.RepeatOff ? Accent : 0xBBFFFFFF));
		boolean Liked = Lists.IsLiked(Item.Path);
		int Heart = Liked ? R.drawable.ic_heart : R.drawable.ic_heart_outline;
		MiniLike.setImageResource(Heart);
		MiniLike.setImageTintList(ColorStateList.valueOf(Liked ? Accent : Color.WHITE));
		NowLike.setImageResource(Heart);
		NowLike.setImageTintList(ColorStateList.valueOf(Liked ? Accent : Color.WHITE));
		String Kind = Music.SourceKind.isEmpty() || Music.SourceKind.equals("Songs") ? "PLAYING FROM YOUR LIBRARY" : "PLAYING FROM " + (Music.SourceKind.equals("Liked") ? "PLAYLIST" : Music.SourceKind.toUpperCase(Locale.ROOT));
		NowFromKind.setText(Kind);
		NowFromName.setText(Music.SourceName.isEmpty() || Music.SourceKind.equals("Songs") ? "All songs" : Music.SourceName);
		if (ShownSong != Item.Id) {
			ShownSong = Item.Id;
			if (AnimatedSong != -1 && AnimatedSong != Item.Id) SongArrives();
			AnimatedSong = Item.Id;
			MiniTitle.setText(Item.Title);
			MiniArtist.setText(Item.Artist);
			NowTitle.setText(Item.Title);
			NowArtist.setText(Item.Artist);
			Art.Into(MiniArt, Item, 160, R.drawable.ic_note);
			Art.Into(NowArt, Item, 900, R.drawable.ic_note);
			Art.Tint(this, Item, this::ApplyNowColor);
			RefreshLists();
		} else {
			RefreshLists();
		}

		// --> Note: lyrics reload only when the song really changes; screen refreshes (waking the phone, a library update, liking a song) leave them alone
		if (Item.Id != LyricsSong) LoadLyrics(Item);
		Tick();
	}

	private void ApplyNowColor(int Color) {
		// --> Note: the player takes its colors from the cover, and glides from the old song's color to the new one
		int From = NowColor;
		NowColor = Color;
		if (ColorShift != null) ColorShift.cancel();
		ColorShift = android.animation.ValueAnimator.ofArgb(From, Color);
		ColorShift.setDuration(From == Color ? 0 : 700);
		ColorShift.setInterpolator(Look.Ease);
		ColorShift.addUpdateListener(Step -> PaintNowColor((Integer) Step.getAnimatedValue()));
		ColorShift.start();
		ColorLyrics(true);
	}

	private void PaintNowColor(int Color) {
		NowView.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { Color, Look.Mix(Color, Bg, 0.5f), Bg }));
		MiniCard.setBackground(Look.Round(Look.Darken(Color, 0.3f), Dp(10)));
		LyricsCard.setBackground(Look.Round(Look.Mix(Color, 0xFF000000, 0.15f), Dp(14)));
		LyricsFull.setBackgroundColor(Color);
		if (LyricsFull.getVisibility() == View.VISIBLE || NowView.getVisibility() == View.VISIBLE) getWindow().setStatusBarColor(Color);
	}

	private boolean Morph(ImageView Button, boolean Playing) {
		// --> Note: the play triangle folds into the two pause bars (and back) instead of swapping
		if (Button == null) return false;

		Object Was = Button.getTag(R.id.toggle_state);
		if (Was instanceof Boolean && (Boolean) Was == Playing) return false;

		Button.setTag(R.id.toggle_state, Playing);
		if (!(Was instanceof Boolean) || !Button.isShown()) {
			Button.setImageResource(Playing ? R.drawable.ic_pause : R.drawable.ic_play);
			return Was instanceof Boolean;
		}

		android.graphics.drawable.Drawable Shape = getDrawable(Playing ? R.drawable.av_play_to_pause : R.drawable.av_pause_to_play);
		if (Shape == null) return true;

		Shape = Shape.mutate();
		Button.setImageDrawable(Shape);
		if (Shape instanceof android.graphics.drawable.Animatable) ((android.graphics.drawable.Animatable) Shape).start();
		return true;
	}

	private void SongArrives() {
		// --> Note: when the song changes, the cover and names slide and fade in rather than jumping
		// --> Note: slides in from the right going forward and from the left going back
		int Side = Music.Heading < 0 ? -1 : 1;
		NowArt.setAlpha(0.25f);
		NowArt.setTranslationX(Side * Dp(28));
		NowArt.animate().alpha(1f).translationX(0f).setDuration(460).setInterpolator(Look.Ease).start();
		for (View Words : new View[] { MiniTitle, MiniArtist, NowTitle, NowArtist }) {
			Words.setAlpha(0f);
			Words.setTranslationY(Dp(10));
			Words.animate().alpha(1f).translationY(0f).setDuration(380).setStartDelay(Words == MiniArtist || Words == NowArtist ? 60 : 0).setInterpolator(Look.Ease).start();
		}

		MiniArt.setAlpha(0f);
		MiniArt.animate().alpha(1f).setDuration(320).start();
	}

	// --> Smooth progress <--
	private void StartFrames() {
		Content.removeCallbacks(Frame);
		if (Resumed) Content.postOnAnimation(Frame);
	}

	private void OnFrame() {
		// --> Note: the progress bars move every screen frame while music plays, not in quarter-second jumps
		UpdateProgress();
		if (Resumed && Music.IsPlaying()) Content.postOnAnimation(Frame);
	}

	private void UpdateProgress() {
		if (Music.Current() == null) return;

		int Length = Math.max(1, Music.Duration());
		int At = Music.Position();
		MiniProgress.setProgress((int) (10000L * At / Length));
		if (!Seeking) NowSeek.setProgress((int) (10000L * At / Length));
	}

	private void Tick() {
		Main.removeCallbacks(Ticker);
		if (Music.Current() != null) {
			int Length = Math.max(1, Music.Duration());
			int At = Music.Position();
			if (!Music.IsPlaying()) UpdateProgress();
			if (!Seeking) NowAt.setText(Song.Time(At));

			NowLength.setText(Song.Time(Length));
		}

		FollowLyrics();
		Main.postDelayed(Ticker, 250);
	}

	// --> Small helpers <--
	static final class SquareImage extends ImageView {
		SquareImage(Context Owner) {
			super(Owner);
		}

		@Override
		protected void onMeasure(int Width, int Height) {
			// --> Note: as big a square as fits the space it was given
			int Size = MeasureSpec.getSize(Width);
			if (MeasureSpec.getMode(Height) != MeasureSpec.UNSPECIFIED) Size = Math.min(Size, MeasureSpec.getSize(Height));
			setMeasuredDimension(Size, Size);
		}
	}

	int Dp(float Value) {
		return Look.Dp(this, Value);
	}

	String Count(int Value) {
		return Value + (Value == 1 ? " song" : " songs");
	}

	private ListView MakeList() {
		ListView Rows = new ListView(this);
		Rows.setDivider(null);
		Rows.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
		Rows.setClipToPadding(false);
		Rows.setPadding(0, 0, 0, Dp(16));
		Rows.setVerticalScrollBarEnabled(false);
		Rows.setFastScrollEnabled(true);
		Rows.setLayoutAnimation(Look.Arrive(this));
		return Rows;
	}

	private void HideKeyboard() {
		View Focus = getCurrentFocus();
		InputMethodManager Keys = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
		if (Focus != null && Keys != null) Keys.hideSoftInputFromWindow(Focus.getWindowToken(), 0);
	}
}
