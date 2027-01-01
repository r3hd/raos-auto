package me.aap.fermata.addon.web.yt;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import me.aap.fermata.addon.web.FermataChromeClient;
import me.aap.fermata.addon.web.FermataWebView;
import me.aap.fermata.media.service.MediaSessionCallback;
import me.aap.fermata.ui.activity.MainActivityDelegate;
import me.aap.fermata.ui.view.VideoView;
import me.aap.utils.app.App;
import me.aap.utils.async.FutureSupplier;

import static android.support.v4.media.session.PlaybackStateCompat.STATE_PAUSED;
import static android.support.v4.media.session.PlaybackStateCompat.STATE_PLAYING;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;

/**
 * @author Andrey Pavlenko
 */
public class YoutubeChromeClient extends FermataChromeClient {
	private static final int RESTORE_INTERVAL = 500;
	private static final int RESTORE_ATTEMPTS = 40;
	private final Runnable restore = this::restoreFullScreen;
	// Full screen was asked for, and nobody has left it since: only the page may have dropped it
	private boolean wanted;
	private int attempts;

	public YoutubeChromeClient(FermataWebView web, VideoView videoView) {
		super(web, videoView);
	}

	@Override
	public VideoView getFullScreenView() {
		return (VideoView) super.getFullScreenView();
	}

	protected void addCustomView(View view) {
		VideoView vv = getFullScreenView();
		((ViewGroup) vv.getChildAt(0)).addView(view, new ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT));
		vv.setVisibility(VISIBLE);
	}

	protected void removeCustomView(View view) {
		VideoView vv = getFullScreenView();
		((ViewGroup) vv.getChildAt(0)).removeView(view);
		vv.setVisibility(GONE);
	}

	protected void setFullScreen(MainActivityDelegate a, boolean fullScreen) {
		a.setVideoMode(fullScreen, getFullScreenView());
	}

	@Override
	public void onShowCustomView(View view, CustomViewCallback callback) {
		getWebView().setVisibility(GONE);
		super.onShowCustomView(view, callback);
	}

	@Override
	public FutureSupplier<Void> enterFullScreen() {
		wanted = true;
		scheduleRestore();
		return super.enterFullScreen();
	}

	@Override
	public FutureSupplier<Void> exitFullScreen() {
		wanted = false;
		return super.exitFullScreen();
	}

	@Override
	public void onHideCustomView() {
		super.onHideCustomView();
		scheduleRestore();
	}

	/**
	 * YouTube drops full screen when it replaces a video with the next one, at times after the next
	 * one has started and asked for it, or before it can have it. The video goes back to full screen
	 * as soon as it can, unless it was left on purpose.
	 */
	private void scheduleRestore() {
		var h = App.get().getHandler();
		h.removeCallbacks(restore);
		// YouTube's own controls have a button to leave full screen with
		if (!wanted || ((YoutubeWebView) getWebView()).getAddon().youtubePlayerControls()) return;
		attempts = 0;
		h.postDelayed(restore, RESTORE_INTERVAL);
	}

	private void restoreFullScreen() {
		if (!wanted || isFullScreen() || !getWebView().isAttachedToWindow()) return;
		if (getWebView().isShown() && canEnterFullScreen() &&
				YoutubeUrls.isVideoUrl(getWebView().getUrl()) &&
				MainActivityDelegate.get(getWebView().getContext()).getMediaSessionCallback().isPlaying()) {
			super.enterFullScreen();
		}
		if (++attempts < RESTORE_ATTEMPTS) App.get().getHandler().postDelayed(restore, RESTORE_INTERVAL);
	}

	@Override
	public boolean canEnterFullScreen() {
		MainActivityDelegate a = MainActivityDelegate.get(getWebView().getContext());
		MediaSessionCallback cb = a.getMediaSessionCallback();
		if (!((cb.getEngine() instanceof YoutubeMediaEngine))) return false;
		int st = cb.getPlaybackState().getState();
		return (st == STATE_PLAYING) || (st == STATE_PAUSED);
	}

	protected boolean onTouchEvent(View v, MotionEvent event) {
		if (!isFullScreen()) return false;
		YoutubeWebView w = (YoutubeWebView) getWebView();
		// Leave the touches to YouTube's controls, only show the floating button
		if (w.getAddon().youtubePlayerControls() && !w.videoFullScreen) return super.onTouchEvent(v, event);
		return getFullScreenView().onTouchEvent(event);
	}
}
