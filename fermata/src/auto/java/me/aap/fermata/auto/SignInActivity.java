package me.aap.fermata.auto;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Bundle;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

/**
 * Signing in to a site on the phone, where there is a keyboard. The site's own page, in the browser
 * the car uses too: signed in here is signed in in the car, and stays so. RaOS Auto neither reads
 * nor keeps what is typed.
 */
public class SignInActivity extends Activity {
	static final String EXTRA_SITE = "site";
	private WebView web;

	@SuppressLint("SetJavaScriptEnabled")
	@Override
	protected void onCreate(Bundle state) {
		super.onCreate(state);
		CarSite site;
		try {
			site = CarSite.valueOf(String.valueOf(getIntent().getStringExtra(EXTRA_SITE)));
		} catch (IllegalArgumentException err) {
			finish();
			return;
		}
		if (site.url == null) {
			finish();
			return;
		}
		setTitle(site.label);
		var root = new FrameLayout(this);
		root.setBackgroundColor(0xFF01020A);
		web = new WebView(this);
		var s = web.getSettings();
		s.setJavaScriptEnabled(true);
		s.setDomStorageEnabled(true);
		// The name the car's page has as well, without the mark of a page inside an app
		s.setUserAgentString(s.getUserAgentString().replace("; wv)", ")")
				.replaceFirst(" Version/\\d+\\.\\d+ ", " "));
		CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
		web.setWebViewClient(new WebViewClient() {
			@Override
			public void onPageFinished(WebView v, String url) {
				CookieManager.getInstance().flush();
			}
		});
		var bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
		web.setWebChromeClient(new WebChromeClient() {
			@Override
			public void onProgressChanged(WebView v, int p) {
				bar.setProgress(p);
				bar.setVisibility((p < 100) ? ProgressBar.VISIBLE : ProgressBar.GONE);
			}
		});
		root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
		root.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				Math.round(4 * getResources().getDisplayMetrics().density)));
		root.setOnApplyWindowInsetsListener((v, i) -> {
			if (android.os.Build.VERSION.SDK_INT >= 30) {
				var b = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
				v.setPadding(b.left, b.top, b.right, b.bottom);
			} else {
				v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(),
						i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
			}
			return i;
		});
		setContentView(root);
		web.loadUrl(switch (site) {
			case NETFLIX -> "https://www.netflix.com/login";
			default -> site.url;
		});
	}

	@Override
	public void onBackPressed() {
		if ((web != null) && web.canGoBack()) web.goBack();
		else super.onBackPressed();
	}

	@Override
	protected void onPause() {
		super.onPause();
		CookieManager.getInstance().flush();
	}

	@Override
	protected void onDestroy() {
		if (web != null) web.destroy();
		super.onDestroy();
	}
}
