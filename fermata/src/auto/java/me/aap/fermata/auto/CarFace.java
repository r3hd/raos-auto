package me.aap.fermata.auto;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;

import android.content.Context;
import android.widget.FrameLayout;

/**
 * What RaOS Auto itself draws on the car's screen, edge to edge at the screen's own size: its home,
 * while the phone is on it. Otherwise the mirrored app is seen.
 */
final class CarFace extends FrameLayout {
	private final LauncherActivity.HomeView home;
	private boolean opened;

	CarFace(Context ctx) {
		super(ctx);
		setLayoutDirection(LAYOUT_DIRECTION_LOCALE);
		addView(new SpaceView(ctx), new LayoutParams(MATCH_PARENT, MATCH_PARENT));
		home = new LauncherActivity.HomeView(ctx, false);
		addView(home, new LayoutParams(MATCH_PARENT, MATCH_PARENT));
		// What is touched here is never passed on to the phone under it
		setClickable(true);
		setVisibility(GONE);
	}

	void show(boolean on) {
		if (on == isOn()) return;
		if (on) {
			home.reload();
			// Once each time the car is connected, not on every return to the home
			if (!opened) addView(new OpeningView(getContext(), home), new LayoutParams(MATCH_PARENT, MATCH_PARENT));
			opened = true;
		}
		setVisibility(on ? VISIBLE : GONE);
	}

	boolean isOn() {
		return getVisibility() == VISIBLE;
	}

	/** The car's back button on the home: leaves the choosing of apps. */
	boolean back() {
		return isOn() && home.back();
	}
}
