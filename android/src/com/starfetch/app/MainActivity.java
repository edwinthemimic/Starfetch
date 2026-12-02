package com.starfetch.app;

// --> Imports <--
import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

public class MainActivity extends Activity {
	// --> Config <--
	private static final int PickCode = 41;
	private static final int StorageCode = 42;
	private static final int SignInCode = 43;
	private static final int Background = Color.rgb(15, 17, 23);

	// --> State <--
	private WebView Web;
	private LinearLayout Splash;
	private TextView Status;
	private ProgressBar Spinner;
	private Bridge Phone;
	private String PendingShare;
	private boolean Loaded;
	private boolean Booting;

	// --> Lifecycle <--
	@Override
	protected void onCreate(Bundle Saved) {
		super.onCreate(Saved);
		Window Frame = getWindow();
		Frame.setStatusBarColor(Background);
		Frame.setNavigationBarColor(Background);

		FrameLayout Root = new FrameLayout(this);
		Root.setBackgroundColor(Background);
		Web = new WebView(this);
		Web.setBackgroundColor(Background);
		Web.setVisibility(View.INVISIBLE);
		WebSettings Options = Web.getSettings();
		Options.setJavaScriptEnabled(true);
		Options.setDomStorageEnabled(true);
		Options.setMediaPlaybackRequiresUserGesture(false);
		Options.setAllowFileAccess(false);
		Options.setTextZoom(100);
		Phone = new Bridge(this);
		Web.addJavascriptInterface(Phone, "Android");
		Web.setWebViewClient(new PageClient(this));
		Root.addView(Web, new FrameLayout.LayoutParams(-1, -1));

		Splash = new LinearLayout(this);
		Splash.setOrientation(LinearLayout.VERTICAL);
		Splash.setGravity(Gravity.CENTER);
		Splash.setPadding(48, 48, 48, 48);
		TextView Title = new TextView(this);
		Title.setText("Starfetch");
		Title.setTextColor(Color.WHITE);
		Title.setTextSize(28);
		Title.setGravity(Gravity.CENTER);
		Spinner = new ProgressBar(this);
		Status = new TextView(this);
		Status.setTextColor(Color.rgb(160, 168, 184));
		Status.setTextSize(14);
		Status.setGravity(Gravity.CENTER);
		Status.setPadding(0, 32, 0, 0);
		Splash.addView(Title);
		Splash.addView(Spinner);
		Splash.addView(Status);
		ScrollView Scroller = new ScrollView(this);
		Scroller.setFillViewport(true);
		Scroller.addView(Splash);
		Root.addView(Scroller, new FrameLayout.LayoutParams(-1, -1));
		setContentView(Root);

		TakeShare(getIntent());
		AskStorage();
		Boot();
	}

	@Override
	protected void onResume() {
		super.onResume();
		Updater.Check(this, false);
	}

	@Override
	protected void onNewIntent(Intent Incoming) {
		super.onNewIntent(Incoming);
		TakeShare(Incoming);
		DeliverShare();
	}

	@Override
	protected void onDestroy() {
		// --> Note: Starfetch Music shares the engine, so it keeps running while music is downloading
		if (isFinishing() && !DownloadService.Running && !com.starfetch.app.music.Downloads.Busy()) Engine.Stop();
		super.onDestroy();
	}

	@Override
	public void onBackPressed() {
		if (!Loaded) {
			super.onBackPressed();
			return;
		}

		Web.evaluateJavascript("window.StarfetchBack ? StarfetchBack() : false", Result -> {
			if (!"true".equals(Result)) moveTaskToBack(true);
		});
	}

	// --> Starting the engine <--
	public void Boot() {
		if (Booting) return;

		Booting = true;
		Loaded = false;
		Show("Starting…", false);
		Thread Worker = new Thread(() -> {
			try {
				Engine.Prepare(getApplicationContext(), Text -> runOnUiThread(() -> Show(Text, false)));
				runOnUiThread(() -> Show("Starting the engine…", false));
				Engine.Start(getApplicationContext());
				if (!Engine.WaitReady(120)) throw new IllegalStateException("The engine didn't start.");

				String Address = "http://127.0.0.1:" + Engine.Port + "/?t=" + Engine.Token;
				runOnUiThread(() -> Web.loadUrl(Address));
			} catch (Throwable Error) {
				String Message = "Starfetch couldn't start.\n\n" + Error.getMessage() + "\n\n" + Engine.LogTail(getApplicationContext());
				runOnUiThread(() -> Show(Message, true));
			}

			Booting = false;
		}, "engine-boot");
		Worker.start();
	}

	public void Restart() {
		Engine.Stop();
		Web.setVisibility(View.INVISIBLE);
		Web.loadUrl("about:blank");
		Boot();
	}

	private void Show(String Text, boolean Failed) {
		Status.setText(Text);
		Spinner.setVisibility(Failed ? View.GONE : View.VISIBLE);
		Status.setGravity(Failed ? Gravity.START : Gravity.CENTER);
		Status.setTextIsSelectable(Failed);
		((View) Splash.getParent()).setVisibility(View.VISIBLE);
	}

	public void PageReady(String Url) {
		if (Url == null || !Url.startsWith("http://127.0.0.1:")) return;

		Loaded = true;
		Web.setVisibility(View.VISIBLE);
		((View) Splash.getParent()).setVisibility(View.GONE);
		DeliverShare();
	}

	// --> Shared links <--
	private void TakeShare(Intent Incoming) {
		if (Incoming == null || !Intent.ACTION_SEND.equals(Incoming.getAction())) return;

		String Text = Incoming.getStringExtra(Intent.EXTRA_TEXT);
		if (Text != null && !Text.trim().isEmpty()) PendingShare = Text;
	}

	private void DeliverShare() {
		if (!Loaded || PendingShare == null) return;

		String Script = "window.StarfetchShared && StarfetchShared(" + JSONObject.quote(PendingShare) + ")";
		PendingShare = null;
		Web.evaluateJavascript(Script, null);
	}

	// --> Calls into the page <--
	public void RunScript(String Script) {
		runOnUiThread(() -> Web.evaluateJavascript(Script, null));
	}

	// --> Picking files <--
	public void StartPick(Intent Chooser) {
		try {
			startActivityForResult(Chooser, PickCode);
		} catch (ActivityNotFoundException Error) {
			Phone.PickDone(null);
		}
	}

	@Override
	protected void onActivityResult(int Code, int Result, Intent Data) {
		super.onActivityResult(Code, Result, Data);
		if (Code == SignInCode) {
			if (Result == RESULT_OK && Data != null) {
				String Kind = Data.getStringExtra(SignInActivity.KindKey);
				String Cookies = Data.getStringExtra(SignInActivity.CookiesKey);
				RunScript("window.StarfetchSignedIn && StarfetchSignedIn(" + JSONObject.quote(Kind) + "," + JSONObject.quote(Cookies) + ")");
			}

			return;
		}

		if (Code != PickCode) return;

		if (Result != RESULT_OK || Data == null) {
			Phone.PickDone(null);
			return;
		}

		java.util.List<Uri> Picked = new java.util.ArrayList<>();
		if (Data.getClipData() != null) {
			for (int Index = 0; Index < Data.getClipData().getItemCount(); Index++) Picked.add(Data.getClipData().getItemAt(Index).getUri());
		} else if (Data.getData() != null) {
			Picked.add(Data.getData());
		}

		Phone.PickDone(Picked);
	}

	// --> Signing in <--
	public void StartSignIn(String Kind, String Name, String Url, String HostsJson, String NeedsJson) {
		Intent Screen = new Intent(this, SignInActivity.class);
		Screen.putExtra(SignInActivity.KindKey, Kind);
		Screen.putExtra(SignInActivity.NameKey, Name);
		Screen.putExtra(SignInActivity.UrlKey, Url);
		Screen.putExtra(SignInActivity.HostsKey, HostsJson);
		Screen.putExtra(SignInActivity.NeedsKey, NeedsJson);
		startActivityForResult(Screen, SignInCode);
	}

	// --> Full screen <--
	public void SetFullscreen(boolean On) {
		if (Build.VERSION.SDK_INT >= 30) {
			WindowInsetsController Controller = getWindow().getInsetsController();
			if (Controller == null) return;

			if (On) {
				Controller.hide(WindowInsets.Type.systemBars());
				Controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
			} else {
				Controller.show(WindowInsets.Type.systemBars());
			}

			return;
		}

		int Flags = On ? (View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY) : 0;
		getWindow().getDecorView().setSystemUiVisibility(Flags);
	}

	// --> Storage permission <--
	private void AskStorage() {
		// --> Note: Android 13+ asks before showing the download progress notification
		if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
			requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, StorageCode);
			return;
		}

		// --> Note: only Android 9 and 10 need this; newer versions let apps save to Download without asking
		if (Build.VERSION.SDK_INT > 29) return;
		if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) return;

		requestPermissions(new String[] { Manifest.permission.WRITE_EXTERNAL_STORAGE }, StorageCode);
	}
}
