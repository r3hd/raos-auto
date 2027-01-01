package me.aap.fermata.auto;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.app.NotificationManagerCompat;

import java.util.ArrayList;
import java.util.List;

import me.aap.fermata.BuildConfig;
import me.aap.fermata.R;
import me.aap.fermata.media.service.MediaSessionListener;

/**
 * The phone's home screen of RaOS Auto, in RaOS Official (dark): the mark, one line on how to start,
 * and the permissions the mirror needs, each with a button that opens the right settings page.
 */
public class RaosHomeActivity extends Activity {
	private static final int BACKGROUND = 0xFF01020A;
	private static final int SURFACE = 0xB30E0E18;
	private static final int SURFACE_RAISED = 0xB3161622;
	private static final int BORDER = 0x29C4B5FD;
	private static final int TEXT_PRIMARY = 0xFFFAFAFA;
	private static final int TEXT_SECONDARY = 0xFFD4D4D8;
	private static final int TEXT_TERTIARY = 0xFFA1A1AA;
	private static final int ACCENT = 0xFF7C3AED;
	private static final int ACCENT_TEXT = 0xFFC4B5FD;
	private static final int SUCCESS = 0xFF34D399;

	private static final int WARNING = 0xFFFBBF24;

	private TextView summary;
	private TextView turnOn;
	/** The permission whose page was opened by "turn on what is missing". */
	private Row asked;
	/** Sent to allow installing first: the install goes on when they come back. */
	private boolean installing;
	private final List<Row> rows = new ArrayList<>();

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		SelfInstall.cleanUp(this);
		if ((savedInstanceState == null) && HostedMirror.open(this, getIntent())) {
			finish();
			return;
		}
		var w = getWindow();
		w.setStatusBarColor(BACKGROUND);
		w.setNavigationBarColor(BACKGROUND);

		var scroll = new ScrollView(this);
		scroll.setFillViewport(true);

		var col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
		int pad = dp(24);
		col.setPadding(pad, dp(40), pad, pad);
		scroll.addView(col);

		var logo = new LogoView(this);
		var llp = new LinearLayout.LayoutParams(dp(240), dp(132));
		llp.gravity = Gravity.CENTER_HORIZONTAL;
		logo.setLayoutParams(llp);
		logo.setContentDescription("RaOS Solutions Factory");
		col.addView(logo);

		var title = text("RaOS Auto", 26, TEXT_PRIMARY, true);
		title.setGravity(Gravity.CENTER);
		title.setPadding(0, dp(16), 0, dp(6));
		col.addView(title);

		var sub = text(getString(R.string.raos_home_how),
				15, TEXT_TERTIARY, false);
		sub.setGravity(Gravity.CENTER);
		sub.setPadding(0, 0, 0, dp(28));
		col.addView(sub);

		// Shown only when a newer version is there; installed the way the car asks for at once
		var update = button("", true);
		update.setBackground(round(ACCENT, dp(14), 0));
		update.setVisibility(View.GONE);
		var ulp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
		ulp.bottomMargin = dp(12);
		col.addView(update, ulp);
		SelfInstall.checkUpdate(v -> {
			update.setText(getString(R.string.raos_update, v));
			update.setVisibility(View.VISIBLE);
			update.setOnClickListener(b -> SelfInstall.update(this, p -> update.setText(
					(p < 0) || (p >= 100) ? getString(R.string.raos_update, v) :
							getString(R.string.raos_updating, p))));
		});

		var apps = button(getString(R.string.raos_choose_apps), true);
		apps.setBackground(round(ACCENT, dp(14), 0));
		apps.setOnClickListener(v -> startActivity(new Intent(this, RaosAppsActivity.class)));
		var plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
		plp.bottomMargin = dp(28);
		col.addView(apps, plp);

		var signTitle = text(getString(R.string.raos_sign_in), 14, TEXT_SECONDARY, true);
		signTitle.setPadding(dp(4), 0, dp(4), dp(4));
		col.addView(signTitle);
		var signWhy = text(getString(R.string.raos_sign_in_why), 13, TEXT_TERTIARY, false);
		signWhy.setPadding(dp(4), 0, dp(4), dp(10));
		col.addView(signWhy);
		var sites = new LinearLayout(this);
		for (var s : CarSite.values()) {
			if (s.url == null) continue;
			var b = button(s.label, false);
			b.setPadding(dp(4), 0, dp(4), 0);
			b.setOnClickListener(v -> startActivity(new Intent(this, SignInActivity.class)
					.putExtra(SignInActivity.EXTRA_SITE, s.name())));
			var blp = new LinearLayout.LayoutParams(0, dp(48), 1f);
			if (sites.getChildCount() > 0) blp.setMarginStart(dp(8));
			sites.addView(b, blp);
		}
		var slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT);
		slp.bottomMargin = dp(28);
		col.addView(sites, slp);

		var section = text(getString(R.string.raos_permissions), 14, TEXT_SECONDARY, true);
		section.setPadding(dp(4), 0, dp(4), dp(4));
		col.addView(section);

		summary = text("", 13, TEXT_TERTIARY, false);
		summary.setPadding(dp(4), 0, dp(4), dp(10));
		summary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
		col.addView(summary);

		turnOn = button(getString(R.string.raos_turn_on_missing), true);
		turnOn.setBackground(round(ACCENT, dp(14), 0));
		turnOn.setOnClickListener(v -> {
			asked = null;
			next();
		});
		var tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
		tlp.bottomMargin = dp(12);
		col.addView(turnOn, tlp);

		var card = new LinearLayout(this);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setBackground(round(SURFACE, dp(16), BORDER));
		card.setPadding(dp(4), dp(4), dp(4), dp(4));
		col.addView(card);

		// Its page is the installer, not a settings page: see act()
		addRow(card, getString(R.string.raos_perm_car), getString(R.string.raos_perm_car_why),
				() -> SelfInstall.isDone(this), null);
		addRow(card, getString(R.string.raos_perm_access), getString(R.string.raos_perm_access_why),
				this::accessibilityEnabled, () -> toOwnRow(Settings.ACTION_ACCESSIBILITY_SETTINGS,
						AccessibilityEventDispatcherService.class));
		addRow(card, getString(R.string.raos_perm_notif), getString(R.string.raos_perm_notif_why),
				() -> NotificationManagerCompat.getEnabledListenerPackages(this)
						.contains(getPackageName()), this::notificationAccess);
		addRow(card, getString(R.string.raos_perm_overlay), getString(R.string.raos_perm_overlay_why),
				() -> Settings.canDrawOverlays(this),
				() -> new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri()));
		addRow(card, getString(R.string.raos_perm_write), getString(R.string.raos_perm_write_why),
				() -> Settings.System.canWrite(this),
				() -> new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri()));
		addRow(card, getString(R.string.raos_perm_battery), getString(R.string.raos_perm_battery_why),
				() -> {
					var pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
					return (pm != null) && pm.isIgnoringBatteryOptimizations(getPackageName());
				},
				() -> new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri()));
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
			addRow(card, getString(R.string.raos_perm_post), getString(R.string.raos_perm_post_why),
					() -> NotificationManagerCompat.from(this).areNotificationsEnabled(),
					() -> new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(
							Settings.EXTRA_APP_PACKAGE, getPackageName()));
		}

		var hint = text(getString(R.string.raos_perm_hint),
				13, TEXT_TERTIARY, false);
		hint.setPadding(dp(4), dp(14), dp(4), 0);
		col.addView(hint);

		var aa = button(getString(R.string.raos_app_info), false);
		aa.setOnClickListener(v -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
				pkgUri())));
		var alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
		alp.topMargin = dp(18);
		aa.setLayoutParams(alp);
		col.addView(aa);

		var carTitle = text(getString(R.string.raos_car_setup), 14, TEXT_SECONDARY, true);
		carTitle.setPadding(dp(4), dp(28), dp(4), dp(6));
		col.addView(carTitle);
		var car = text(getString(R.string.raos_car_setup_how), 13, TEXT_TERTIARY, false);
		car.setPadding(dp(4), 0, dp(4), dp(12));
		col.addView(car);
		var carButton = button(getString(R.string.raos_car_setup_open), false);
		carButton.setOnClickListener(v -> openAndroidAuto());
		col.addView(carButton, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

		var spacer = new View(this);
		col.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

		var foot = text(getString(R.string.raos_licence, BuildConfig.VERSION_NAME), 11,
				TEXT_TERTIARY, false);
		foot.setGravity(Gravity.CENTER);
		foot.setPadding(0, dp(28), 0, 0);
		col.addView(foot);

		var root = new FrameLayout(this);
		root.addView(new SpaceView(this));
		root.addView(scroll);
		scroll.setFitsSystemWindows(true);
		if (savedInstanceState == null) root.addView(new OpeningView(this, scroll));
		setContentView(root);
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		HostedMirror.open(this, intent);
	}

	@Override
	protected void onResume() {
		super.onResume();
		if (summary == null) return;
		refresh();
		if (installing) {
			installing = false;
			if (getPackageManager().canRequestPackageInstalls()) SelfInstall.start(this);
			return;
		}
		// Back from a page where the permission was turned on: straight to the next one. One left
		// off stops here, so nobody is sent round in circles.
		if (asked != null) {
			boolean on = asked.ok;
			asked = null;
			if (on) next();
		}
	}

	private void refresh() {
		int missing = 0;
		for (var r : rows) {
			r.refresh();
			if (!r.ok) missing++;
		}
		summary.setText((missing == 0) ? getString(R.string.raos_all_ready) :
				getString(R.string.raos_missing, missing, rows.size()));
		summary.setTextColor((missing == 0) ? SUCCESS : WARNING);
		turnOn.setVisibility((missing == 0) ? View.GONE : View.VISIBLE);
	}

	/** Opens the page of the first permission that is off. */
	private void next() {
		for (var r : rows) {
			if (r.ok) continue;
			asked = r;
			act(r);
			return;
		}
	}

	private void act(Row r) {
		if (r.intent != null) {
			open(r.intent.get());
		} else {
			installing = !SelfInstall.start(this);
		}
	}

	/** A settings list, opened with RaOS Auto's own line shown and marked. */
	private Intent toOwnRow(String action, Class<?> service) {
		var key = new ComponentName(this, service).flattenToString();
		var args = new Bundle();
		args.putString(":settings:fragment_args_key", key);
		return new Intent(action).putExtra(":settings:fragment_args_key", key)
				.putExtra(":settings:show_fragment_args", args);
	}

	private Intent notificationAccess() {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
			return toOwnRow(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, MediaSessionListener.class);
		}
		return new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
				Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
				new ComponentName(this, MediaSessionListener.class).flattenToString());
	}

	/** Android Auto's settings, wherever this phone keeps them. */
	private void openAndroidAuto() {
		var auto = "com.google.android.projection.gearhead";
		for (var i : new Intent[]{
				new Intent().setClassName(auto, auto + ".companion.settings.DefaultSettingsActivity"),
				new Intent("com.android.settings.action.IA_SETTINGS").setPackage(auto),
				new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + auto))}) {
			try {
				startActivity(i);
				return;
			} catch (Exception ignore) {
			}
		}
		open(new Intent(Settings.ACTION_SETTINGS));
	}

	private void addRow(LinearLayout parent, String name, String why, Check check,
											IntentSupplier intent) {
		if (!rows.isEmpty()) {
			var line = new View(this);
			line.setBackgroundColor(0xFF27272A);
			var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
			lp.setMargins(dp(14), 0, dp(14), 0);
			parent.addView(line, lp);
		}

		var row = new LinearLayout(this);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(dp(14), dp(12), dp(14), dp(12));

		var texts = new LinearLayout(this);
		texts.setOrientation(LinearLayout.VERTICAL);
		texts.addView(text(name, 16, TEXT_PRIMARY, false));
		texts.addView(text(why, 12, TEXT_TERTIARY, false));
		row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

		var status = button(getString(R.string.raos_enable), true);
		row.addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
		parent.addView(row);

		var r = new Row(status, check, intent);
		status.setOnClickListener(v -> {
			if (r.ok) return;
			act(r);
		});
		rows.add(r);
		r.refresh();
	}

	private boolean accessibilityEnabled() {
		var s = Settings.Secure.getString(getContentResolver(),
				Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
		if (TextUtils.isEmpty(s)) return false;
		var me = new ComponentName(this, AccessibilityEventDispatcherService.class);
		var full = me.flattenToString();
		var shortName = me.flattenToShortString();
		for (var part : s.split(":")) {
			if (part.equalsIgnoreCase(full) || part.equalsIgnoreCase(shortName)) return true;
		}
		return false;
	}

	private Uri pkgUri() {
		return Uri.parse("package:" + getPackageName());
	}

	private void open(Intent i) {
		try {
			startActivity(i);
		} catch (Exception err) {
			try {
				startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri()));
			} catch (Exception ignore) {
			}
		}
	}

	private TextView text(String s, int sp, int color, boolean bold) {
		var t = new TextView(this);
		t.setText(s);
		t.setTextColor(color);
		t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
		t.setTypeface(getResources().getFont(bold ? R.font.readex_semibold : R.font.readex_regular));
		return t;
	}

	private TextView button(String s, boolean primary) {
		var t = text(s, 14, primary ? Color.WHITE : ACCENT_TEXT, true);
		t.setGravity(Gravity.CENTER);
		t.setPadding(dp(16), 0, dp(16), 0);
		t.setBackground(primary ? round(ACCENT, dp(18), 0) : round(SURFACE_RAISED, dp(14), BORDER));
		return t;
	}

	private GradientDrawable round(int color, int radius, int stroke) {
		var g = new GradientDrawable();
		g.setColor(color);
		g.setCornerRadius(radius);
		if (stroke != 0) g.setStroke(Math.max(1, dp(1) / 2), stroke);
		return g;
	}

	private int dp(int v) {
		return Math.round(v * getResources().getDisplayMetrics().density);
	}

	private interface Check {
		boolean ok();
	}

	private interface IntentSupplier {
		Intent get();
	}

	private final class Row {
		final TextView status;
		final Check check;
		final IntentSupplier intent;
		boolean ok;

		Row(TextView status, Check check, IntentSupplier intent) {
			this.status = status;
			this.check = check;
			this.intent = intent;
		}

		void refresh() {
			try {
				ok = check.ok();
			} catch (Exception err) {
				ok = false;
			}
			if (ok) {
				status.setText(R.string.raos_enabled);
				status.setTextColor(SUCCESS);
				status.setBackground(null);
				status.setClickable(false);
			} else {
				status.setText(R.string.raos_enable);
				status.setClickable(true);
				status.setTextColor(Color.WHITE);
				status.setBackground(round(ACCENT, dp(18), 0));
			}
		}
	}
}
