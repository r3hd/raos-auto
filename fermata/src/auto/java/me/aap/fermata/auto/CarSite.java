package me.aap.fermata.auto;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import me.aap.fermata.R;

/**
 * What RaOS Auto opens inside the car itself, from the service's own website and with the person's
 * own account. Nothing here comes from the phone's screen, or needs the app on the phone.
 */
enum CarSite {
	YOUTUBE("com.google.android.youtube", "YouTube", "https://m.youtube.com",
			R.drawable.raos_site_youtube),
	NETFLIX("com.netflix.mediaclient", "Netflix", "https://www.netflix.com/browse",
			R.drawable.raos_site_netflix),
	SHAHID("net.mbc.shahid", "Shahid", "https://shahid.mbc.net/", R.drawable.raos_site_shahid),
	/** Fermata's own player: files, favourites, playlists and the browser. */
	PLAYER("raos.player", null, null, R.drawable.raos_player);

	final String pkg;
	@Nullable
	final String label;
	@Nullable
	final String url;
	/** The service's own icon, kept here so that it shows without the app on the phone. */
	@DrawableRes
	final int icon;

	CarSite(String pkg, @Nullable String label, @Nullable String url,
					@DrawableRes int icon) {
		this.pkg = pkg;
		this.label = label;
		this.url = url;
		this.icon = icon;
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
