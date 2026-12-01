package com.starfetch.app;

// --> Imports <--
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public final class PageClient extends WebViewClient {
	// --> State <--
	private final MainActivity Owner;

	public PageClient(MainActivity Owner) {
		this.Owner = Owner;
	}

	// --> Functions <--
	@Override
	public boolean shouldOverrideUrlLoading(WebView View, WebResourceRequest Request) {
		Uri Target = Request.getUrl();
		if ("127.0.0.1".equals(Target.getHost())) return false;

		// --> Note: outside links (help pages, sites) open in the phone's browser
		try {
			Owner.startActivity(new Intent(Intent.ACTION_VIEW, Target));
		} catch (ActivityNotFoundException Error) {
			// --> Note: nothing can open it, so stay put
		}

		return true;
	}

	@Override
	public void onPageFinished(WebView View, String Url) {
		Owner.PageReady(Url);
	}
}
