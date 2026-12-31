package me.aap.fermata.auto;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;

import android.content.Context;
import android.content.Intent;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

/** RaOS Auto's home on the car's screen, edge to edge at the screen's own size. */
final class CarFace extends FrameLayout {
	/** A site that runs in the car, or an app of the phone's; neither closes what is open. */
	interface Opener {
		void open(@Nullable CarSite site, @Nullable Intent app);
	}

	private final LauncherActivity.HomeView home;
	private boolean opened;

	CarFace(Context ctx, Opener opener) {
		super(ctx);
		setLayoutDirection(LAYOUT_DIRECTION_LOCALE);
		addView(new SpaceView(ctx), new LayoutParams(MATCH_PARENT, MATCH_PARENT));
		home = new LauncherActivity.HomeView(ctx, opener);
		addView(home, new LayoutParams(MATCH_PARENT, MATCH_PARENT));
		setClickable(true);
	}

	void show() {
		home.reload();
		// Once each time the car is connected, not on every return to the home
		if (!opened) {
			addView(new OpeningView(getContext(), home), new LayoutParams(MATCH_PARENT, MATCH_PARENT));
		}
		opened = true;
	}

	/** The car's back button on the home: leaves the choosing of apps. */
	void back() {
		home.back();
	}
}
