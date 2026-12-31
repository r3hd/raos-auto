package me.aap.fermata.auto;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import me.aap.fermata.R;

/** On the phone: every app on it, each with a button that puts it on the car's home or takes it off. */
public class RaosAppsActivity extends Activity {
	private final List<App> apps = new ArrayList<>();
	private List<String> chosen;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		var w = getWindow();
		w.setStatusBarColor(0xFF01020A);
		w.setNavigationBarColor(0xFF01020A);
		chosen = new ArrayList<>(Arrays.asList(CarApps.get()));
		load();

		var root = new FrameLayout(this);
		root.addView(new SpaceView(this));
		var list = new ListView(this);
		list.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
		list.setDivider(null);
		list.setSelector(android.R.color.transparent);
		list.setFitsSystemWindows(true);
		list.setClipToPadding(false);
		var title = text(20, 0xFFFAFAFA, true);
		title.setText(R.string.raos_car_apps);
		title.setPadding(dp(24), dp(24), dp(24), dp(4));
		list.addHeaderView(title, null, false);
		var why = text(13, 0xFFD4D4D8, false);
		why.setText(R.string.raos_car_apps_why);
		why.setPadding(dp(24), 0, dp(24), dp(14));
		list.addHeaderView(why, null, false);
		list.setAdapter(new Adapter());
		root.addView(list);
		setContentView(root);
	}

	private void load() {
		var pm = getPackageManager();
		var i = new Intent(Intent.ACTION_MAIN);
		i.addCategory(Intent.CATEGORY_LAUNCHER);
		for (var info : pm.queryIntentActivities(i, PackageManager.MATCH_ALL)) {
			if (info.activityInfo.packageName.equals(getPackageName())) continue;
			apps.add(new App(info, info.loadLabel(pm).toString()));
		}
		var c = java.text.Collator.getInstance();
		apps.sort((a, b) -> {
			boolean x = isChosen(a), y = isChosen(b);
			return (x == y) ? c.compare(a.label, b.label) : x ? -1 : 1;
		});
	}

	private boolean isChosen(App a) {
		for (var s : chosen) if (a.is(s)) return true;
		return false;
	}

	private void toggle(App a) {
		if (isChosen(a)) {
			chosen.removeIf(a::is);
		} else {
			chosen.add(a.info.activityInfo.packageName + '#' + a.info.activityInfo.name);
		}
		CarApps.set(chosen.toArray(new String[0]));
	}

	private TextView text(int sp, int color, boolean bold) {
		var t = new TextView(this);
		t.setTextColor(color);
		t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
		t.setTypeface(getResources().getFont(bold ? R.font.readex_semibold : R.font.readex_regular));
		return t;
	}

	private int dp(int v) {
		return Math.round(v * getResources().getDisplayMetrics().density);
	}

	private static final class App {
		final ResolveInfo info;
		final String label;

		App(ResolveInfo info, String label) {
			this.info = info;
			this.label = label;
		}

		boolean is(String entry) {
			var a = info.activityInfo;
			return entry.equals(a.packageName) || entry.equals(a.packageName + '#' + a.name);
		}
	}

	private final class Adapter extends BaseAdapter {
		@Override
		public int getCount() {
			return apps.size();
		}

		@Override
		public Object getItem(int i) {
			return apps.get(i);
		}

		@Override
		public long getItemId(int i) {
			return i;
		}

		@Override
		public View getView(int i, View old, ViewGroup parent) {
			LinearLayout row;
			if (old != null) {
				row = (LinearLayout) old;
			} else {
				row = new LinearLayout(RaosAppsActivity.this);
				row.setGravity(Gravity.CENTER_VERTICAL);
				row.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
				row.setPadding(dp(24), dp(8), dp(24), dp(8));
				row.addView(new ImageView(RaosAppsActivity.this),
						new LinearLayout.LayoutParams(dp(44), dp(44)));
				var name = text(16, 0xFFFAFAFA, false);
				var lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
				lp.setMarginStart(dp(14));
				lp.setMarginEnd(dp(10));
				row.addView(name, lp);
				var b = text(14, 0xFFFFFFFF, true);
				b.setGravity(Gravity.CENTER);
				b.setPadding(dp(18), 0, dp(18), 0);
				row.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
			}
			var app = apps.get(i);
			boolean on = isChosen(app);
			((ImageView) row.getChildAt(0)).setImageDrawable(app.info.loadIcon(getPackageManager()));
			((TextView) row.getChildAt(1)).setText(app.label);
			var b = (TextView) row.getChildAt(2);
			b.setText(on ? R.string.raos_added : R.string.raos_add);
			b.setTextColor(on ? 0xFFC4B5FD : 0xFFFFFFFF);
			var g = new GradientDrawable();
			g.setCornerRadius(dp(14));
			g.setColor(on ? 0x337C3AED : 0xFF7C3AED);
			if (on) g.setStroke(Math.max(1, dp(1)), 0x29C4B5FD);
			b.setBackground(g);
			b.setContentDescription(app.label + ", " + b.getText());
			b.setOnClickListener(v -> {
				toggle(app);
				notifyDataSetChanged();
			});
			return row;
		}
	}
}
