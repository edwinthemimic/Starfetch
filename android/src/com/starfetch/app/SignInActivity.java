package com.starfetch.app;

// --> Imports <--
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

public class SignInActivity extends Activity {
	// --> Config <--
	public static final String KindKey = "Kind";
	public static final String NameKey = "Name";
	public static final String UrlKey = "Url";
	public static final String HostsKey = "Hosts";
	public static final String NeedsKey = "Needs";
	public static final String CookiesKey = "Cookies";
	private static final int CheckEvery = 1500;
	private static final int Background = Color.rgb(15, 17, 23);

	// --> State <--
	private final Handler Timer = new Handler(Looper.getMainLooper());
	private WebView Web;
	private String Kind;
	private JSONArray Hosts;
	private JSONArray Needs;
	private boolean Done;

	// --> Lifecycle <--
	@Override
	protected void onCreate(Bundle Saved) {
		super.onCreate(Saved);
		getWindow().setStatusBarColor(Background);
		Intent Start = getIntent();
		Kind = Start.getStringExtra(KindKey);
		try {
			Hosts = new JSONArray(Start.getStringExtra(HostsKey));
			Needs = new JSONArray(Start.getStringExtra(NeedsKey));
		} catch (Exception Error) {
			finish();
			return;
		}

		LinearLayout Root = new LinearLayout(this);
		Root.setOrientation(LinearLayout.VERTICAL);
		Root.setBackgroundColor(Background);

		LinearLayout Bar = new LinearLayout(this);
		Bar.setGravity(Gravity.CENTER_VERTICAL);
		Bar.setPadding(32, 16, 16, 16);
		TextView Title = new TextView(this);
		Title.setText("Sign in to " + Start.getStringExtra(NameKey));
		Title.setTextColor(Color.WHITE);
		Title.setTextSize(17);
		Button Close = new Button(this);
		Close.setText("Cancel");
		Close.setOnClickListener(Target -> finish());
		Bar.addView(Title, new LinearLayout.LayoutParams(0, -2, 1));
		Bar.addView(Close);

		TextView Hint = new TextView(this);
		Hint.setText("Log in with your username or email. \"Continue with Google/Apple\" buttons usually don't work here. This closes by itself once you're in.");
		Hint.setTextColor(Color.rgb(160, 168, 184));
		Hint.setTextSize(12);
		Hint.setPadding(32, 0, 32, 16);

		Web = new WebView(this);
		WebSettings Options = Web.getSettings();
		Options.setJavaScriptEnabled(true);
		Options.setDomStorageEnabled(true);
		// --> Note: some sites refuse logins from in-app browsers, so this one presents itself as plain Chrome
		Options.setUserAgentString(Options.getUserAgentString().replace("; wv", "").replaceAll("Version/[0-9.]+ ", ""));
		CookieManager Cookies = CookieManager.getInstance();
		Cookies.setAcceptCookie(true);
		Cookies.setAcceptThirdPartyCookies(Web, true);
		Web.setWebViewClient(new WebViewClient());
		Web.loadUrl(Start.getStringExtra(UrlKey));

		Root.addView(Bar);
		Root.addView(Hint);
		Root.addView(Web, new LinearLayout.LayoutParams(-1, 0, 1));
		setContentView(Root);
		Timer.postDelayed(this::Check, CheckEvery);
	}

	@Override
	public void onBackPressed() {
		if (Web != null && Web.canGoBack()) {
			Web.goBack();
			return;
		}

		super.onBackPressed();
	}

	@Override
	protected void onDestroy() {
		Timer.removeCallbacksAndMessages(null);
		if (Web != null) Web.destroy();
		super.onDestroy();
	}

	// --> Watching for the sign-in <--
	private void Check() {
		if (Done) return;

		try {
			JSONObject Found = new JSONObject();
			Set<String> Names = new HashSet<>();
			CookieManager Cookies = CookieManager.getInstance();
			for (int Index = 0; Index < Hosts.length(); Index++) {
				String Host = Hosts.getString(Index);
				String Header = Cookies.getCookie("https://" + Host + "/");
				if (Header == null || Header.isEmpty()) continue;

				Found.put(Host, Header);
				for (String Part : Header.split(";")) {
					String[] Pair = Part.trim().split("=", 2);
					if (Pair.length == 2 && !Pair[1].isEmpty()) Names.add(Pair[0]);
				}
			}

			boolean Ready = Needs.length() > 0;
			for (int Index = 0; Index < Needs.length(); Index++) {
				if (!Names.contains(Needs.getString(Index))) Ready = false;
			}

			if (Ready) {
				Done = true;
				Cookies.flush();
				Intent Result = new Intent();
				Result.putExtra(KindKey, Kind);
				Result.putExtra(CookiesKey, Found.toString());
				setResult(RESULT_OK, Result);
				finish();
				return;
			}
		} catch (Exception Error) {
			// --> Note: try again on the next tick
		}

		Timer.postDelayed(this::Check, CheckEvery);
	}

	// --> Signing out <--
	public static void Forget(JSONArray Hosts) {
		// --> Note: Android can't delete one site's cookies directly, so each one is overwritten as already expired
		CookieManager Cookies = CookieManager.getInstance();
		try {
			for (int Index = 0; Index < Hosts.length(); Index++) {
				String Host = Hosts.getString(Index);
				String Url = "https://" + Host + "/";
				String Header = Cookies.getCookie(Url);
				if (Header == null) continue;

				for (String Part : Header.split(";")) {
					String Name = Part.trim().split("=", 2)[0];
					if (Name.isEmpty()) continue;

					String Gone = Name + "=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/";
					Cookies.setCookie(Url, Gone);
					Cookies.setCookie(Url, Gone + "; Domain=." + Host);
					Cookies.setCookie("https://www." + Host + "/", Gone);
				}
			}

			Cookies.flush();
		} catch (Exception Error) {
			// --> Note: the saved sign-in file is still removed, which is what Starfetch actually uses
		}
	}
}
