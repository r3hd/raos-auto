package me.aap.fermata.auto;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static me.aap.utils.ui.UiUtils.toIntPx;

import android.content.Context;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;

import me.aap.fermata.R;

/**
 * What RaOS Auto itself draws on the car's screen, edge to edge at the screen's own size: its home
 * while the phone is on it, and a quiet notice instead of a video while the car is being driven.
 * Otherwise the mirrored app is seen.
 */
final class CarFace extends FrameLayout {
	enum State {HOME, PARKED_ONLY, APP}

	private final LauncherActivity.HomeView home;
	private final LinearLayout notice;
	private State state = State.APP;
	private boolean opened;

	CarFace(Context ctx) {
		super(ctx);
		setLayoutDirection(LAYOUT_DIRECTION_LOCALE);
		addView(new SpaceView(ctx), new LayoutParams(MATCH_PARENT, MATCH_PARENT));
		home = new LauncherActivity.HomeView(ctx, false);
		addView(home, new LayoutParams(MATCH_PARENT, MATCH_PARENT));

		notice = new LinearLayout(ctx);
		notice.setOrientation(LinearLayout.VERTICAL);
		notice.setGravity(Gravity.CENTER);
		var logo = new ImageView(ctx);
		logo.setImageResource(R.drawable.raos_logo);
		logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
		logo.setContentDescription("RaOS Solutions Factory");
		notice.addView(logo, new LinearLayout.LayoutParams(toIntPx(ctx, 260), toIntPx(ctx, 143)));
		var text = new TextView(ctx);
		text.setText(R.string.raos_parked_only);
		text.setTextColor(0xFFFAFAFA);
		text.setTextSize(20);
		text.setTypeface(ResourcesCompat.getFont(ctx, R.font.readex_regular));
		text.setPadding(0, toIntPx(ctx, 20), 0, 0);
		notice.addView(text, new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
		addView(notice, new LayoutParams(MATCH_PARENT, MATCH_PARENT));
		show(State.APP);
	}

	/** What the car should show now. */
	static State now(DrivingWatch watch) {
		if (LauncherActivity.getActiveInstance() != null) return State.HOME;
		return watch.isDriving() ? State.PARKED_ONLY : State.APP;
	}

	void show(State s) {
		if ((s == State.HOME) && (state != State.HOME)) {
			home.reload();
			// Once each time the car is connected, not on every return to the home
			if (!opened) addView(new OpeningView(getContext(), home), new LayoutParams(MATCH_PARENT, MATCH_PARENT));
			opened = true;
		}
		state = s;
		setVisibility(s == State.APP ? GONE : VISIBLE);
		home.setVisibility(s == State.HOME ? VISIBLE : GONE);
		notice.setVisibility(s == State.PARKED_ONLY ? VISIBLE : GONE);
		// What is touched here is never passed on to the phone under it
		setClickable(s != State.APP);
	}

	/** The car's back button on the home: leaves the choosing of apps. */
	boolean back() {
		return (state == State.HOME) && home.back();
	}
}
