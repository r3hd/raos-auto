package me.aap.fermata.auto;

import static android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY;
import static android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION;
import static android.os.SystemClock.uptimeMillis;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;

import android.app.Presentation;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.car.app.SurfaceContainer;

import me.aap.fermata.R;

/**
 * RaOS Auto on a car surface: a display of its own, as large as the car's screen. It has the car's
 * surface all the time. The mirrored app is drawn into a view in it, and {@link CarFace} over that,
 * so the two never take turns with the surface.
 */
final class FaceDisplay implements SurfaceHolder.Callback {
	private final Handler handler = new Handler(Looper.getMainLooper());
	private final Runnable endScroll = () -> endScroll(MotionEvent.ACTION_UP);
	private final MirrorDisplay md;
	private final VirtualDisplay display;
	private final Presentation window;
	private final CarFace face;
	private final DrivingWatch watch;
	private final Runnable onHome = this::update;
	private final int dpi;
	private final float centerX, centerY;
	private SurfaceContainer mirror;
	private boolean scrolling;
	private long downTime;
	private float x, y;

	FaceDisplay(Context ctx, MirrorDisplay md, SurfaceContainer car) {
		this.md = md;
		dpi = car.getDpi();
		centerX = car.getWidth() / 2f;
		centerY = car.getHeight() / 2f;
		display = ctx.getSystemService(DisplayManager.class).createVirtualDisplay("RaOS Auto",
				car.getWidth(), car.getHeight(), dpi, car.getSurface(),
				VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY | VIRTUAL_DISPLAY_FLAG_PRESENTATION);
		if (display == null) throw new IllegalStateException("No display for the car");
		try {
			window = new Presentation(ctx, display.getDisplay(), R.style.AppTheme_Dark);
			var c = window.getContext();
			var root = new FrameLayout(c);
			var app = new SurfaceView(c);
			app.getHolder().addCallback(this);
			root.addView(app, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));
			face = new CarFace(c);
			root.addView(face, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));
			window.setContentView(root);
			// Never takes the focus from the app on the phone, whose video would stop drawing
			var w = window.getWindow();
			if (w != null) w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
			window.show();
		} catch (RuntimeException err) {
			display.release();
			throw err;
		}
		watch = new DrivingWatch(ctx, this::update);
		LauncherActivity.setOnChange(onHome);
		update();
	}

	@Override
	public void surfaceCreated(@NonNull SurfaceHolder h) {
	}

	@Override
	public void surfaceChanged(@NonNull SurfaceHolder h, int format, int w, int height) {
		mirror = new SurfaceContainer(h.getSurface(), w, height, dpi);
		md.setSurface(mirror);
	}

	@Override
	public void surfaceDestroyed(@NonNull SurfaceHolder h) {
		if (mirror != null) md.releaseSurface(mirror);
		mirror = null;
	}

	void update() {
		if (watch == null) return;
		face.show(state());
	}

	private CarFace.State state() {
		return md.isRunning() ? CarFace.now(watch) : CarFace.State.APP;
	}

	/** Whether RaOS Auto's own screen is seen, and not the mirrored app. */
	boolean isFace() {
		return face.getVisibility() == View.VISIBLE;
	}

	void close() {
		endScroll(MotionEvent.ACTION_CANCEL);
		LauncherActivity.clearOnChange(onHome);
		watch.close();
		window.dismiss();
		if (mirror != null) md.releaseSurface(mirror);
		mirror = null;
		display.release();
	}

	boolean back() {
		return face.back();
	}

	void tap(float x, float y) {
		if (!md.isRunning()) {
			md.retry();
			return;
		}
		if (!isFace()) {
			md.tap(x, y);
			return;
		}
		endScroll(MotionEvent.ACTION_CANCEL);
		this.x = x;
		this.y = y;
		downTime = uptimeMillis();
		touch(MotionEvent.ACTION_DOWN);
		touch(MotionEvent.ACTION_UP);
	}

	/** The car tells how far a finger moved, not where; it is taken as moving from the middle. */
	void scroll(float dx, float dy) {
		if (!scrolling) {
			scrolling = true;
			x = centerX;
			y = centerY;
			downTime = uptimeMillis();
			touch(MotionEvent.ACTION_DOWN);
		}
		x -= dx;
		y -= dy;
		touch(MotionEvent.ACTION_MOVE);
		handler.removeCallbacks(endScroll);
		handler.postDelayed(endScroll, 180);
	}

	private void endScroll(int action) {
		handler.removeCallbacks(endScroll);
		if (!scrolling) return;
		scrolling = false;
		touch(action);
	}

	private void touch(int action) {
		var w = window.getWindow();
		if (w == null) return;
		View root = w.getDecorView();
		var e = MotionEvent.obtain(downTime, uptimeMillis(), action, x, y, 0);
		e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
		root.dispatchTouchEvent(e);
		e.recycle();
	}
}
