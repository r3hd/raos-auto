package me.aap.fermata.auto;

import static me.aap.utils.async.Completed.completed;
import static me.aap.utils.async.Completed.failed;

import android.app.Dialog;
import android.app.Presentation;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextWatcher;
import android.view.ContextThemeWrapper;
import android.view.Display;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebView;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentController;
import androidx.fragment.app.FragmentHostCallback;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.textfield.TextInputEditText;

import java.util.function.Consumer;

import me.aap.fermata.R;
import me.aap.fermata.media.service.FermataMediaServiceConnection;
import me.aap.fermata.ui.activity.FermataActivity;
import me.aap.fermata.ui.activity.MainActivityDelegate;
import me.aap.utils.async.FutureSupplier;
import me.aap.utils.function.Supplier;
import me.aap.utils.ui.fragment.ActivityFragment;

/**
 * Fermata's player in a window on the car's own display, as in the original's FullscreenUi: its
 * pages run in the car, not on the phone's screen, so the phone may be locked.
 */
final class CarPlayer extends ContextThemeWrapper implements FermataActivity {
	/** The car's keyboard: given what is written already, it answers with what was typed. */
	interface Keyboard {
		void open(String initial, Consumer<String> done, Runnable closed);

		void close();
	}

	private final Handler handler = new Handler(Looper.getMainLooper());
	private final Dialog window;
	private final Keyboard keyboard;
	private final Runnable home;
	private final FragmentController fragments;
	private FermataMediaServiceConnection connection;
	private Delegate delegate;
	private CarSite site;
	private boolean typing;
	private boolean closed;

	CarPlayer(Context ctx, Display display, Keyboard keyboard, Runnable home) {
		super(createWindowContext(ctx, display), R.style.AppTheme_Raos);
		this.keyboard = keyboard;
		this.home = home;
		window = createWindow(ctx, display);
		fragments = FragmentController.createController(
				new FragmentHostCallback<CarPlayer>(this, handler, 0) {
					@Override
					public CarPlayer onGetHost() {
						return CarPlayer.this;
					}

					@NonNull
					@Override
					public LayoutInflater onGetLayoutInflater() {
						return LayoutInflater.from(CarPlayer.this).cloneInContext(CarPlayer.this);
					}

					@Override
					public View onFindViewById(int id) {
						return findViewById(id);
					}
				});
	}

	private static Context createWindowContext(Context ctx, Display display) {
		return new Presentation(MainActivityDelegate.attachBaseContext(ctx), display).getContext();
	}

	private static Dialog createWindow(Context ctx, Display display) {
		var p = new Presentation(ctx, display, R.style.AppTheme_Raos);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return p;
		// An older Presentation closes itself when the car changes the size of its screen
		var d = new Dialog(p.getContext(), R.style.AppTheme_Raos);
		if ((d.getWindow() != null) && (p.getWindow() != null)) {
			d.getWindow().setAttributes(p.getWindow().getAttributes());
		}
		d.setCanceledOnTouchOutside(false);
		return d;
	}

	void open(CarSite first, Consumer<Throwable> failure) {
		site = first;
		window.show();
		fragments.attachHost(null);
		fragments.dispatchCreate();
		FermataMediaServiceConnection.connect(this).main().onCompletion((c, err) -> {
			if (closed) {
				if (c != null) c.disconnect();
				return;
			}
			if (err != null) {
				failure.accept(err);
				return;
			}
			connection = c;
			try {
				delegate = new Delegate(c);
				var state = new Bundle();
				state.putInt("navId", R.id.folders_fragment);
				state.putInt("fragmentId", site.fragment());
				delegate.onActivityCreate(state);
				fragments.dispatchActivityCreated();
				fragments.dispatchStart();
				fragments.dispatchResume();
				delegate.onActivityResume();
				delegate.applySite();
			} catch (RuntimeException ex) {
				failure.accept(ex);
			}
		});
	}

	/** Goes to another site, or back to the one that is open, as it was left. */
	void show(CarSite s) {
		boolean same = (s == site);
		site = s;
		if ((delegate == null) || same) return;
		// One sound at a time: what was playing on the site that is left stops
		delegate.silence();
		// The browser is one page for all sites, the others keep their own
		delegate.go(s);
		delegate.applySite();
	}

	/** False when there is nowhere to go back to, but the car's home. */
	boolean back() {
		if (delegate == null) return false;
		var f = delegate.getActiveFragment();
		if ((site != CarSite.PLAYER) && (f != null) && !delegate.isMenuShown() && f.isRootPage()) {
			return false;
		}
		delegate.onBackPressed();
		return true;
	}

	void close() {
		if (closed) return;
		closed = true;
		// What the person signed in to is kept for the next drive
		CookieManager.getInstance().flush();
		if (typing) keyboard.close();
		if (delegate != null) delegate.pause();
		if ((connection != null) && connection.isConnected()) {
			connection.getMediaSessionCallback().onCarScreenLeft();
		}
		if (window.isShowing()) {
			fragments.dispatchDestroy();
			window.dismiss();
		}
		if (delegate != null) delegate.onActivityDestroy();
		if (connection != null) connection.disconnect();
	}

	@Override
	public FutureSupplier<MainActivityDelegate> getActivityDelegate() {
		return completed(delegate);
	}

	@Override
	public Window getWindow() {
		return window.getWindow();
	}

	@Override
	public View getCurrentFocus() {
		return getWindow().getCurrentFocus();
	}

	@NonNull
	@Override
	public FragmentManager getSupportFragmentManager() {
		return fragments.getSupportFragmentManager();
	}

	@Override
	public void setContentView(int layout) {
		ViewGroup content = getWindow().findViewById(android.R.id.content);
		window.setContentView(LayoutInflater.from(this).inflate(layout, content, false));
	}

	@Override
	public <T extends View> T findViewById(int id) {
		return window.findViewById(id);
	}

	@Override
	public void recreate() {
	}

	@Override
	public void finish() {
		home.run();
	}

	@Override
	public boolean isFinishing() {
		return closed;
	}

	@Override
	public EditText startInput(TextWatcher watcher) {
		if (typing || closed) return null;
		var field = new EditText(this);
		// The page gives it its text and listener right after this returns
		handler.post(() -> {
			if (typing || closed) return;
			field.addTextChangedListener(watcher);
			edit(field, () -> field.onEditorAction(EditorInfo.IME_ACTION_SEARCH));
		});
		return field;
	}

	@Override
	public EditText createEditText(Context ctx) {
		var field = new TextInputEditText(ctx);
		field.setShowSoftInputOnFocus(false);
		field.setFocusableInTouchMode(false);
		field.setOnClickListener(v -> edit(field, () -> {
			field.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
			field.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
		}));
		return field;
	}

	private void edit(EditText field, Runnable submit) {
		if (typing || closed) return;
		typing = true;
		keyboard.open(field.getText().toString(), text -> {
			if (closed) return;
			field.setText(text);
			submit.run();
		}, () -> typing = false);
	}

	@Override
	public boolean usesHostKeyboard() {
		return true;
	}

	@Override
	public boolean isInputActive() {
		return typing;
	}

	@Override
	public void stopInput() {
		if (typing) keyboard.close();
	}

	@Override
	public boolean isCarActivity() {
		return true;
	}

	@Override
	public void setRequestedOrientation(int orientation) {
	}

	@Override
	public Intent getIntent() {
		return new Intent(Intent.ACTION_MAIN);
	}

	@Override
	public FutureSupplier<Intent> startActivityForResult(Supplier<Intent> intent) {
		return failed(new UnsupportedOperationException());
	}

	@Override
	public FutureSupplier<int[]> checkPermissions(String... perms) {
		var r = new int[perms.length];
		for (int i = 0; i < perms.length; i++) r[i] = checkSelfPermission(perms[i]);
		return completed(r);
	}

	@Nullable
	private static WebView findWeb(@Nullable View v) {
		if (v instanceof WebView w) return w;
		if (!(v instanceof ViewGroup g)) return null;
		for (int i = 0; i < g.getChildCount(); i++) {
			var w = findWeb(g.getChildAt(i));
			if (w != null) return w;
		}
		return null;
	}

	private final class Delegate extends MainActivityDelegate {
		/** The site the browser's one page was last sent to. */
		private CarSite browser;

		Delegate(FermataMediaServiceConnection c) {
			super(CarPlayer.this, c.createBinder());
		}

		void pause() {
			onActivityPause();
		}

		boolean isMenuShown() {
			return getActiveMenu() != null;
		}

		void silence() {
			var cb = getMediaSessionCallback();
			if (cb.getEngine() != null) cb.onStop();
			var f = getActiveFragment();
			var web = (f == null) ? null : findWeb(f.getView());
			if (web != null) web.evaluateJavascript(
					"document.querySelectorAll('video,audio').forEach(function(m){m.pause();})", null);
		}

		void go(CarSite s) {
			showFragment(s.fragment());
		}

		@Override
		public ActivityFragment showFragment(int id, Object input) {
			if ((input == null) && (id == R.id.web_browser_fragment)) {
				if (site == CarSite.PLAYER) {
					// From the player's own menu: the free browser
					if (browser != null) input = "https://www.google.com";
					browser = null;
				} else if (browser != site) {
					browser = site;
					input = "site:" + site.url;
				}
			}
			return super.showFragment(id, input);
		}

		/** A site has the whole screen; the car's own back and home are enough for it. */
		void applySite() {
			setBarsHidden(false);
			hideButton();
		}

		private void hideButton() {
			handler.post(() -> {
				var fb = getFloatingButton();
				if (fb == null) return;
				boolean on = site == CarSite.PLAYER;
				fb.setScaleX(on ? 1f : 0f);
				fb.setScaleY(on ? 1f : 0f);
				fb.setClickable(on);
			});
		}

		@Override
		public void setBarsHidden(boolean hidden) {
			super.setBarsHidden(hidden || (site != CarSite.PLAYER));
		}

		@Override
		public boolean isFullScreen() {
			return true;
		}

		@Override
		public void recreate() {
		}

		@Override
		public void keepScreenOn(boolean on) {
			// The car's screen is on by itself, and the phone's may go off
		}

		@Override
		public void setBrightness(int brightness) {
		}
	}
}
