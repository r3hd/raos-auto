package me.aap.fermata.auto;

import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationManagerCompat;

import java.util.Collections;
import java.util.List;

import me.aap.fermata.media.service.MediaSessionListener;
import me.aap.utils.log.Log;

/** What other apps are playing. Android tells only an app with notification access. */
final class MediaSessions {
	private MediaSessions() {
	}

	@NonNull
	static List<MediaController> active(Context ctx) {
		if (!allowed(ctx)) return Collections.emptyList();
		var m = ctx.getSystemService(MediaSessionManager.class);
		if (m == null) return Collections.emptyList();
		try {
			return m.getActiveSessions(new ComponentName(ctx, MediaSessionListener.class));
		} catch (SecurityException ex) {
			Log.d(ex, "No access to media sessions");
			return Collections.emptyList();
		}
	}

	/**
	 * A name for what this app is playing now, a new one for each video, or null when it plays
	 * nothing. Without notification access it only knows that something plays.
	 */
	@Nullable
	static String playing(Context ctx, String pkg) {
		if (!allowed(ctx)) {
			var am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
			return ((am != null) && am.isMusicActive()) ? pkg : null;
		}
		for (var c : active(ctx)) {
			if (!pkg.equals(c.getPackageName())) continue;
			var st = c.getPlaybackState();
			if ((st == null) || (st.getState() != PlaybackState.STATE_PLAYING)) continue;
			var md = c.getMetadata();
			return pkg + '|' + ((md == null) ? "" : md.getString(MediaMetadata.METADATA_KEY_TITLE));
		}
		return null;
	}

	private static boolean allowed(Context ctx) {
		return NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.getPackageName());
	}
}
