package me.aap.fermata.auto;

import androidx.annotation.Nullable;

import me.aap.fermata.R;

/**
 * What RaOS Auto opens inside the car itself, from the service's own website and with the person's
 * own account. Nothing here comes from the phone's screen, or needs the app on the phone.
 */
enum CarSite {
	YOUTUBE("com.google.android.youtube", "YouTube", "https://m.youtube.com", 0xFFFF0033),
	NETFLIX("com.netflix.mediaclient", "Netflix", "https://www.netflix.com/browse", 0xFFE50914),
	SHAHID("net.mbc.shahid", "Shahid", "https://shahid.mbc.net/", 0xFF1BB8A6),
	/** Fermata's own player: files, favourites, playlists and the browser. */
	PLAYER("raos.player", null, null, 0xFF7C3AED);

	final String pkg;
	@Nullable
	final String label;
	@Nullable
	final String url;
	final int color;

	CarSite(String pkg, @Nullable String label, @Nullable String url, int color) {
		this.pkg = pkg;
		this.label = label;
		this.url = url;
		this.color = color;
	}

	int fragment() {
		return switch (this) {
			case YOUTUBE -> R.id.youtube_fragment;
			case NETFLIX, SHAHID -> R.id.web_browser_fragment;
			case PLAYER -> R.id.folders_fragment;
		};
	}

	/** The site a saved entry of the car's home opens, if it is one. */
	@Nullable
	static CarSite of(String entry) {
		for (var s : values()) if (CarApps.isApp(entry, s.pkg)) return s;
		return null;
	}
}
