package me.aap.fermata.auto;

import static android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY;
import static android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION;
import static android.os.SystemClock.uptimeMillis;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;

import android.app.Dialog;
import android.app.Presentation;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.car.app.SurfaceContainer;

import me.aap.fermata.R;
import me.aap.utils.log.Log;

/**
 * RaOS Auto on a car surface: a display of its own, as large as the car's screen, which has the
 * car's surface all the time. On it, from the bottom: the phone's screen, only for an app that is
 * not one of RaOS Auto's own; the player, which runs in the car; and RaOS Auto's home.
 */
final class FaceDisplay implements SurfaceHolder.Callback {
	private enum Shown {HOME, PLAYER, PHONE}

	private final Handler handler = new Handler(Looper.getMainLooper());
	private final Runnable endScroll = () -> endScroll(MotionEvent.ACTION_UP);
	private final Context ctx;
	private final MirrorDisplay md;
	private final CarPlayer.Keyboard keyboard;
	private final VirtualDisplay display;
	private final Presentation phone;
	private final Presentation home;
	private final CarFace face;
	private final Runnable onPhoneHome = this::phoneChanged;
	private CarPlayer player;
	private Shown shown = Shown.HOME;
	private SurfaceContainer mirror;
	private int width, height, dpi;
	private boolean wantsPhone;
	private boolean wasRunning;
	/** The phone's app that was touched, until the phone's screen is here to open it. */
	private Intent pending;
	private View target;
	private long downTime;
	private float x, y;

	FaceDisplay(Context ctx, MirrorDisplay md, SurfaceContainer car, CarPlayer.Keyboard keyboard) {
		this.ctx = ctx;
		this.md = md;
		this.keyboard = keyboard;
		width = car.getWidth();
		height = car.getHeight();
		dpi = car.getDpi();
		display = ctx.getSystemService(DisplayManager.class).createVirtualDisplay("RaOS Auto",
				width, height, dpi, car.getSurface(),
				VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY | VIRTUAL_DISPLAY_FLAG_PRESENTATION);
		if (display == null) throw new IllegalStateException("No display for the car");
		try {
			phone = new Presentation(ctx, display.getDisplay(), R.style.AppTheme_Raos);
			var root = new FrameLayout(phone.getContext());
			var app = new SurfaceView(phone.getContext());
			app.getHolder().addCallback(this);
			root.addView(app, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));
			phone.setContentView(root);
			show(phone);

			home = new Presentation(ctx, display.getDisplay(), R.style.AppTheme_Raos);
			face = new CarFace(home.getContext(), this::open);
			home.setContentView(face);
			show(home);
			face.show();
		} catch (RuntimeException err) {
			display.release();
			throw err;
		}
		LauncherActivity.setOnChange(onPhoneHome);
		md.setOnStop(onPhoneHome);
	}

	/** Never takes the focus from the app on the phone, whose video would stop drawing. */
	private static void show(Presentation p) {
		var w = p.getWindow();
		if (w != null) w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
		p.setCancelable(false);
		p.show();
	}

	/** The car gives another surface, or takes it: what is open stays open. */
	void setSurface(@Nullable SurfaceContainer car) {
		endScroll(MotionEvent.ACTION_CANCEL);
		if (car == null) {
			display.setSurface(null);
			return;
		}
		if ((car.getWidth() != width) || (car.getHeight() != height) || (car.getDpi() != dpi)) {
			width = car.getWidth();
			height = car.getHeight();
			dpi = car.getDpi();
			display.resize(width, height, dpi);
		}
		display.setSurface(car.getSurface());
	}

	@Override
	public void surfaceCreated(@NonNull SurfaceHolder h) {
	}

	@Override
	public void surfaceChanged(@NonNull SurfaceHolder h, int format, int w, int height) {
		mirror = new SurfaceContainer(h.getSurface(), w, height, dpi);
		if (wantsPhone) md.setSurface(mirror);
	}

	@Override
	public void surfaceDestroyed(@NonNull SurfaceHolder h) {
		if (mirror != null) md.releaseSurface(mirror);
		mirror = null;
	}

	/** What was touched on the home. */
	private void open(@Nullable CarSite site, @Nullable Intent app) {
		if (site != null) openSite(site);
		else if (app != null) openPhone(app);
		else goHome();
	}

	void openSite(CarSite site) {
		// The phone is not needed any more: its screen is let go, to be locked or used
		leavePhone();
		shown = Shown.PLAYER;
		if (player != null) {
			player.show(site);
			home.hide();
			return;
		}
		try {
			player = new CarPlayer(ctx, display.getDisplay(), keyboard, this::goHome);
			player.open(site, this::playerFailed);
			// Windows lie in the order they come: the home goes above the player again
			home.dismiss();
			home.show();
			home.hide();
		} catch (RuntimeException err) {
			playerFailed(err);
		}
	}

	private void playerFailed(Throwable err) {
		Log.e(err, "Failed to open the player on the car's screen");
		closePlayer();
		goHome();
	}

	private void closePlayer() {
		var p = player;
		player = null;
		if (p == null) return;
		try {
			p.close();
		} catch (RuntimeException err) {
			Log.e(err, "Failed to close the player");
		}
	}

	private void openPhone(Intent app) {
		// Two sounds at once otherwise
		closePlayer();
		pending = app;
		shown = Shown.PHONE;
		wantsPhone = true;
		home.hide();
		if (md.isRunning()) launchPending();
		else askPhone();
	}

	private void askPhone() {
		if (mirror == null) return;
		md.setSurface(mirror);
		md.retry();
	}

	private void leavePhone() {
		pending = null;
		wantsPhone = false;
		wasRunning = false;
		if (md.isRunning()) MirrorDisplay.close();
		else if (mirror != null) md.releaseSurface(mirror);
	}

	private void launchPending() {
		var i = pending;
		pending = null;
		if (i == null) return;
		try {
			i.putExtra(LauncherActivity.INTENT_EXTRA_MODE, HostedMirror.mode());
			ctx.startActivity(i);
			MirrorDisplay.disableAccelRotation();
		} catch (Exception err) {
			Log.e(err, "Failed to open ", i);
			goHome();
		}
	}

	/** The phone came to its own RaOS home, left it, or its screen is no longer shared. */
	private void phoneChanged() {
		if (shown != Shown.PHONE) return;
		if (md.isRunning()) {
			wasRunning = true;
			if (LauncherActivity.getActiveInstance() == null) return;
			if (pending != null) launchPending();
			else goHome();
		} else if (wasRunning) {
			wasRunning = false;
			goHome();
		}
	}

	void goHome() {
		endScroll(MotionEvent.ACTION_CANCEL);
		shown = Shown.HOME;
		face.show();
		home.show();
	}

	/** The car's home button. */
	void home() {
		if ((shown == Shown.PHONE) && md.isRunning()) MirrorActivity.onHomeButtonClick();
		goHome();
	}

	/** The car's back button. */
	void back() {
		switch (shown) {
			case HOME -> face.back();
			case PHONE -> {
				if (md.isRunning()) MirrorActivity.onBackButtonClick();
				else goHome();
			}
			case PLAYER -> {
				if ((player == null) || !player.back()) goHome();
			}
		}
	}

	/** Whether the phone's own app is on the car's screen, and is to get the touches. */
	boolean isPhone() {
		return shown == Shown.PHONE;
	}

	void close() {
		endScroll(MotionEvent.ACTION_CANCEL);
		LauncherActivity.clearOnChange(onPhoneHome);
		md.setOnStop(null);
		closePlayer();
		if (mirror != null) md.releaseSurface(mirror);
		mirror = null;
		home.dismiss();
		phone.dismiss();
		display.release();
	}

	void tap(float x, float y) {
		if (isPhone()) {
			if (md.isRunning()) md.tap(x, y);
			else askPhone();
			return;
		}
		endScroll(MotionEvent.ACTION_CANCEL);
		begin(x, y);
		endScroll(MotionEvent.ACTION_UP);
	}

	/** The car tells how far a finger moved, not where; it is taken as moving from the middle. */
	void scroll(float dx, float dy) {
		if (target == null) begin(width / 2f, height / 2f);
		if (target == null) return;
		x -= dx;
		y -= dy;
		touch(MotionEvent.ACTION_MOVE);
		handler.removeCallbacks(endScroll);
		handler.postDelayed(endScroll, 180);
	}

	private void begin(float x, float y) {
		this.x = x;
		this.y = y;
		downTime = uptimeMillis();
		target = targetAt(x, y);
		if (target != null) touch(MotionEvent.ACTION_DOWN);
	}

	private void endScroll(int action) {
		handler.removeCallbacks(endScroll);
		if (target == null) return;
		touch(action);
		target = null;
	}

	/** The topmost window there: a menu or a question of the player's is a window of its own. */
	@Nullable
	private View targetAt(float px, float py) {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
			var roots = WindowInspector.getGlobalWindowViews();
			var origin = new int[2];
			for (int i = roots.size() - 1; i >= 0; i--) {
				var root = roots.get(i);
				if (!root.isShown() || (root.getDisplay() == null) ||
						(root.getDisplay().getDisplayId() != display.getDisplay().getDisplayId())) continue;
				root.getLocationOnScreen(origin);
				if ((px >= origin[0]) && (py >= origin[1]) && (px < origin[0] + root.getWidth()) &&
						(py < origin[1] + root.getHeight())) return root;
			}
		}
		return decor((shown == Shown.PLAYER) && (player != null) ? player.getWindow() :
				((Dialog) home).getWindow());
	}

	@Nullable
	private static View decor(@Nullable android.view.Window w) {
		return (w == null) ? null : w.getDecorView();
	}

	private void touch(int action) {
		var origin = new int[2];
		target.getLocationOnScreen(origin);
		var e = MotionEvent.obtain(downTime, uptimeMillis(), action, x - origin[0], y - origin[1], 0);
		e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
		target.dispatchTouchEvent(e);
		e.recycle();
	}
}
