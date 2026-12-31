package me.aap.fermata.auto;

import android.content.Context;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.annotation.Nullable;

import java.util.ArrayDeque;
import java.util.Objects;

import me.aap.utils.log.Log;

/**
 * While the mirror runs, opens a video in full screen as soon as it plays, by pressing the player's
 * own full screen button. It does so once for each video, so a person who leaves the full screen is
 * left alone until the next one.
 */
final class AutoFullscreen {
	private static final long TICK_MS = 700;
	private static final int MAX_TRIES = 6;
	private static final int MAX_NODES = 2500;
	private static final String YOUTUBE = "com.google.android.youtube";
	private final Context ctx;
	private final Handler handler = new Handler(Looper.getMainLooper());
	private final Runnable tick = this::tick;
	private String video;
	private boolean done;
	private int tries;

	AutoFullscreen(Context ctx) {
		this.ctx = ctx;
	}

	void start() {
		stop();
		handler.postDelayed(tick, TICK_MS);
	}

	void stop() {
		handler.removeCallbacks(tick);
		video = null;
	}

	private void tick() {
		try {
			check();
		} catch (Exception err) {
			Log.d(err, "Full screen check failed");
		}
		handler.postDelayed(tick, TICK_MS);
	}

	private void check() {
		var root = AccessibilityEventDispatcherService.activeRoot();
		if ((root == null) || (root.getPackageName() == null)) return;
		var pkg = root.getPackageName().toString();
		if (pkg.equals(ctx.getPackageName())) {
			video = null;
			return;
		}
		var playing = MediaSessions.playing(ctx, pkg);
		if (playing == null) return;
		if (!Objects.equals(playing, video)) {
			video = playing;
			done = false;
			tries = 0;
		}
		if (done) return;
		if (tries++ >= MAX_TRIES) {
			done = true;
			return;
		}

		var screen = new Rect();
		root.getBoundsInScreen(screen);
		var enter = find(root);
		if (enter == EXIT) {
			done = true;
		} else if (enter != null) {
			Log.i("Opening the video in full screen: ", pkg);
			enter.performAction(AccessibilityNodeInfo.ACTION_CLICK);
			// Looked at again on the next tick: the button that leaves it means it worked
		} else if (YOUTUBE.equals(pkg)) {
			showYoutubeControls(root, screen);
		}
	}

	/** YouTube hides its buttons a moment after a video starts; a touch on the picture shows them. */
	private void showYoutubeControls(AccessibilityNodeInfo root, Rect screen) {
		var players = root.findAccessibilityNodeInfosByViewId(YOUTUBE + ":id/watch_player");
		if (players.isEmpty()) return;
		var r = new Rect();
		players.get(0).getBoundsInScreen(r);
		if (r.isEmpty()) return;
		if ((r.width() >= screen.width() * 0.95f) && (r.height() >= screen.height() * 0.9f)) {
			done = true;
			return;
		}
		// Every other time: a second touch would hide them again before they are read
		if (tries % 2 == 0) AccessibilityEventDispatcherService.dispatchTap(r.exactCenterX(), r.exactCenterY());
	}

	private static final AccessibilityNodeInfo EXIT = new AccessibilityNodeInfo();

	/** The button that opens the full screen, {@link #EXIT} when it is already open, or null. */
	@Nullable
	private static AccessibilityNodeInfo find(AccessibilityNodeInfo root) {
		var queue = new ArrayDeque<AccessibilityNodeInfo>();
		queue.add(root);
		AccessibilityNodeInfo enter = null;
		for (int i = 0; (i < MAX_NODES) && !queue.isEmpty(); i++) {
			var n = queue.poll();
			var b = FullscreenRule.of(n.getContentDescription());
			if (b == FullscreenRule.Button.NONE) b = FullscreenRule.of(n.getText());
			if (n.isVisibleToUser() && n.isClickable()) {
				if (b == FullscreenRule.Button.EXIT) return EXIT;
				if ((b == FullscreenRule.Button.ENTER) && (enter == null)) enter = n;
			}
			for (int c = 0; c < n.getChildCount(); c++) {
				var child = n.getChild(c);
				if (child != null) queue.add(child);
			}
		}
		return enter;
	}
}
