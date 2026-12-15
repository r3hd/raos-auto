package me.aap.fermata.auto;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.app.NotificationManagerCompat;

import java.util.ArrayList;
import java.util.List;

import me.aap.fermata.R;

/**
 * The phone's home screen of RaOS Auto, in RaOS Official (dark): the mark, one line on how to start,
 * and the permissions the mirror needs, each with a button that opens the right settings page.
 */
public class RaosHomeActivity extends Activity {
	private static final int BACKGROUND = 0xFF09090B;
	private static final int SURFACE = 0xFF111114;
	private static final int SURFACE_RAISED = 0xFF18181C;
	private static final int BORDER = 0xFF3B2668;
	private static final int TEXT_PRIMARY = 0xFFFAFAFA;
	private static final int TEXT_SECONDARY = 0xFFD4D4D8;
	private static final int TEXT_TERTIARY = 0xFFA1A1AA;
	private static final int ACCENT = 0xFF7C3AED;
	private static final int ACCENT_TEXT = 0xFFC4B5FD;
	private static final int SUCCESS = 0xFF34D399;

	private final List<Row> rows = new ArrayList<>();

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		var w = getWindow();
		w.setStatusBarColor(BACKGROUND);
		w.setNavigationBarColor(BACKGROUND);

		var scroll = new ScrollView(this);
		scroll.setBackgroundColor(BACKGROUND);
		scroll.setFillViewport(true);

		var col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
		int pad = dp(24);
		col.setPadding(pad, dp(40), pad, pad);
		scroll.addView(col);

		var logo = new ImageView(this);
		logo.setImageResource(R.drawable.raos_icon);
		var llp = new LinearLayout.LayoutParams(dp(112), dp(112));
		llp.gravity = Gravity.CENTER_HORIZONTAL;
		logo.setLayoutParams(llp);
		logo.setClipToOutline(true);
		logo.setBackground(round(BACKGROUND, dp(26), 0));
		col.addView(logo);

		var title = text("RaOS Auto", 26, TEXT_PRIMARY, true);
		title.setGravity(Gravity.CENTER);
		title.setPadding(0, dp(16), 0, dp(6));
		col.addView(title);

		var sub = text("وصّل جوالك بالسيارة، وافتح RaOS Auto من شاشة السيارة، واختر التطبيق اللي تبيه.",
				15, TEXT_TERTIARY, false);
		sub.setGravity(Gravity.CENTER);
		sub.setPadding(0, 0, 0, dp(28));
		col.addView(sub);

		var section = text("الصلاحيات", 14, TEXT_SECONDARY, true);
		section.setPadding(dp(4), 0, dp(4), dp(10));
		col.addView(section);

		var card = new LinearLayout(this);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setBackground(round(SURFACE, dp(16), BORDER));
		card.setPadding(dp(4), dp(4), dp(4), dp(4));
		col.addView(card);

		addRow(card, "الظهور فوق التطبيقات", "عشان يبدأ الميرور ويطلّع أزرار التحكم",
				() -> Settings.canDrawOverlays(this),
				() -> new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri()));
		addRow(card, "تعديل إعدادات النظام", "عشان يتحكم بإضاءة الشاشة",
				() -> Settings.System.canWrite(this),
				() -> new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri()));
		addRow(card, "إمكانية الوصول", "عشان تلمس شاشة السيارة وتتحكم بالجوال",
				this::accessibilityEnabled,
				() -> new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
		addRow(card, "الوصول للإشعارات", "عشان أزرار التقديم والرجوع",
				() -> NotificationManagerCompat.getEnabledListenerPackages(this)
						.contains(getPackageName()),
				() -> new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
		addRow(card, "البطارية بدون قيود", "عشان ما يوقف وهو شغّال",
				() -> {
					var pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
					return (pm != null) && pm.isIgnoringBatteryOptimizations(getPackageName());
				},
				() -> new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));

		var hint = text("إذا ما قدرت تفعّل صلاحية: افتح معلومات التطبيق ← ⋮ ← Allow restricted settings.",
				13, TEXT_TERTIARY, false);
		hint.setPadding(dp(4), dp(14), dp(4), 0);
		col.addView(hint);

		var aa = button("إعدادات معلومات التطبيق", false);
		aa.setOnClickListener(v -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
				pkgUri())));
		var alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
		alp.topMargin = dp(18);
		aa.setLayoutParams(alp);
		col.addView(aa);

		var spacer = new View(this);
		col.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

		var foot = text("مبني على Fermata Auto · رخصة GPL-3.0 · github.com/r3hd/raos-auto", 11,
				0xFF71717A, false);
		foot.setGravity(Gravity.CENTER);
		foot.setPadding(0, dp(28), 0, 0);
		col.addView(foot);

		setContentView(scroll);
	}

	@Override
	protected void onResume() {
		super.onResume();
		for (var r : rows) r.refresh();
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

		var status = button("فعّل", true);
		row.addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)));
		parent.addView(row);

		var r = new Row(status, check, intent);
		status.setOnClickListener(v -> {
			if (!r.ok) open(intent.get());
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
		if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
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
				status.setText("✓ مفعّل");
				status.setTextColor(SUCCESS);
				status.setBackground(null);
			} else {
				status.setText("فعّل");
				status.setTextColor(Color.WHITE);
				status.setBackground(round(ACCENT, dp(18), 0));
			}
		}
	}
}
