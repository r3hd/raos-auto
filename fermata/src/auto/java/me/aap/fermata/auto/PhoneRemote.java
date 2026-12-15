package me.aap.fermata.auto;

import static android.view.KeyEvent.ACTION_DOWN;
import static android.view.KeyEvent.ACTION_UP;
import static android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
import static android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
import static android.view.KeyEvent.KEYCODE_MEDIA_REWIND;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
import static android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
import static android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED;
import static android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.app.NotificationManagerCompat;

import java.util.List;

import me.aap.fermata.R;
import me.aap.fermata.media.service.MediaSessionListener;
import me.aap.utils.log.Log;

/**
 * Floating video controls in the middle of the phone screen, shown while the mirror runs:
 * back 10 s, play / pause, forward 10 s. They hide after a few seconds of no use and leave a
 * small dot at the bottom of the screen; tap the dot to bring them back.
 * <p>
 * Seeking uses the playing app's media session (YouTube, etc.), which needs notification
 * access for Fermata. Without it, the buttons send media keys instead.
 */
final class PhoneRemote {
	private static final long SEEK_MS = 10_000;
	private static final long HIDE_AFTER_MS = 5_000;
	private final Context ctx;
	private final WindowManager wm;
	private final Handler handler = new Handler(Looper.getMainLooper());
	private final Runnable hide = this::collapse;
	private LinearLayout panel;
	private View dot;
	private WindowManager.LayoutParams panelLp;
	private WindowManager.LayoutParams dotLp;

	PhoneRemote(Context ctx) {
		this.ctx = ctx;
		wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
	}

	void show() {
		if (panel != null) return;
		try {
			panel = createPanel();
			panelLp = params(Gravity.CENTER, 0);
			wm.addView(panel, panelLp);

			dot = createDot();
			dotLp = params(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, px(24));
			wm.addView(dot, dotLp);
			dot.setVisibility(View.GONE);
			scheduleHide();
		} catch (Exception err) {
			Log.e(err, "Failed to show phone remote");
			remove();
		}
	}

	void remove() {
		handler.removeCallbacks(hide);
		if (panel != null) {
			try {
				wm.removeView(panel);
			} catch (Exception ignore) {
			}
			panel = null;
		}
		if (dot != null) {
			try {
				wm.removeView(dot);
			} catch (Exception ignore) {
			}
			dot = null;
		}
	}

	private WindowManager.LayoutParams params(int gravity, int y) {
		var lp = new WindowManager.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, TYPE_APPLICATION_OVERLAY,
				FLAG_NOT_FOCUSABLE | FLAG_SHOW_WHEN_LOCKED | FLAG_LAYOUT_NO_LIMITS,
				PixelFormat.TRANSLUCENT);
		lp.gravity = gravity;
		lp.y = y;
		return lp;
	}

	private void expand() {
		if (panel == null) return;
		panel.setVisibility(View.VISIBLE);
		if (dot != null) dot.setVisibility(View.GONE);
		scheduleHide();
	}

	private void collapse() {
		if (panel == null) return;
		panel.setVisibility(View.GONE);
		if (dot != null) dot.setVisibility(View.VISIBLE);
	}

	private void scheduleHide() {
		handler.removeCallbacks(hide);
		handler.postDelayed(hide, HIDE_AFTER_MS);
	}

	@SuppressLint("SetTextI18n")
	private LinearLayout createPanel() {
		var l = new LinearLayout(ctx);
		l.setOrientation(LinearLayout.HORIZONTAL);
		l.setGravity(Gravity.CENTER);
		int pad = px(10);
		l.setPadding(pad, pad, pad, pad);
		l.setBackground(round(0x99000000, px(40)));

		var back = textButton("10 «");
		back.setOnClickListener(v -> {
			seek(-SEEK_MS);
			scheduleHide();
		});

		var play = new ImageView(ctx);
		play.setImageResource(R.drawable.play_pause);
		play.setColorFilter(Color.WHITE);
		int s = px(72);
		var plp = new LinearLayout.LayoutParams(s, s);
		plp.setMargins(px(16), 0, px(16), 0);
		play.setLayoutParams(plp);
		play.setPadding(px(14), px(14), px(14), px(14));
		play.setBackground(round(0x33FFFFFF, s / 2));
		play.setOnClickListener(v -> {
			playPause();
			scheduleHide();
		});

		var fwd = textButton("» 10");
		fwd.setOnClickListener(v -> {
			seek(SEEK_MS);
			scheduleHide();
		});

		l.addView(back);
		l.addView(play);
		l.addView(fwd);
		return l;
	}

	private TextView textButton(String text) {
		var t = new TextView(ctx);
		t.setText(text);
		t.setTextColor(Color.WHITE);
		t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
		t.setGravity(Gravity.CENTER);
		int s = px(64);
		t.setLayoutParams(new LinearLayout.LayoutParams(s, s));
		t.setBackground(round(0x33FFFFFF, s / 2));
		return t;
	}

	private View createDot() {
		var d = new View(ctx);
		int s = px(36);
		d.setLayoutParams(new LinearLayout.LayoutParams(s, s));
		d.setMinimumWidth(s);
		d.setMinimumHeight(s);
		d.setBackground(round(0x88FFFFFF, s / 2));
		d.setOnClickListener(v -> expand());
		return d;
	}

	private static GradientDrawable round(int color, int radius) {
		var g = new GradientDrawable();
		g.setColor(color);
		g.setCornerRadius(radius);
		return g;
	}

	private int px(int dp) {
		return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
	}

	private void playPause() {
		var c = controller();
		if (c != null) {
			var st = c.getPlaybackState();
			if ((st != null) && (st.getState() == PlaybackState.STATE_PLAYING)) {
				c.getTransportControls().pause();
			} else {
				c.getTransportControls().play();
			}
			return;
		}
		sendKey(KEYCODE_MEDIA_PLAY_PAUSE);
	}

	private void seek(long delta) {
		var c = controller();
		if (c != null) {
			var st = c.getPlaybackState();
			if ((st != null) && ((st.getActions() & PlaybackState.ACTION_SEEK_TO) != 0)) {
				long pos = st.getPosition();
				if (st.getState() == PlaybackState.STATE_PLAYING) {
					pos += (long) ((SystemClock.elapsedRealtime() - st.getLastPositionUpdateTime()) *
							st.getPlaybackSpeed());
				}
				var md = c.getMetadata();
				long dur = (md == null) ? -1 :
						md.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION);
				long target = Math.max(0, pos + delta);
				if (dur > 0) target = Math.min(target, dur - 1000);
				c.getTransportControls().seekTo(target);
				return;
			}
			if (delta > 0) c.getTransportControls().fastForward();
			else c.getTransportControls().rewind();
			return;
		}
		sendKey((delta > 0) ? KEYCODE_MEDIA_FAST_FORWARD : KEYCODE_MEDIA_REWIND);
	}

	private MediaController controller() {
		if (!NotificationManagerCompat.getEnabledListenerPackages(ctx)
				.contains(ctx.getPackageName())) return null;
		var m = ctx.getSystemService(MediaSessionManager.class);
		if (m == null) return null;
		try {
			List<MediaController> list =
					m.getActiveSessions(new ComponentName(ctx, MediaSessionListener.class));
			MediaController first = null;
			for (var c : list) {
				if (c.getPackageName().equals(ctx.getPackageName())) continue;
				if (first == null) first = c;
				var st = c.getPlaybackState();
				if ((st != null) && (st.getState() == PlaybackState.STATE_PLAYING)) return c;
			}
			return first;
		} catch (SecurityException ex) {
			Log.d(ex, "No access to media sessions");
			return null;
		}
	}

	private void sendKey(int code) {
		var am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
		if (am == null) return;
		am.dispatchMediaKeyEvent(new KeyEvent(ACTION_DOWN, code));
		am.dispatchMediaKeyEvent(new KeyEvent(ACTION_UP, code));
	}
}
