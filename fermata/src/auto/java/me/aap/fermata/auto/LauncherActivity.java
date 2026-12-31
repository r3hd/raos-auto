package me.aap.fermata.auto;

import static android.content.Intent.FLAG_ACTIVITY_NEW_TASK;
import static android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
import static android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static android.view.WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD;
import static android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
import static android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED;
import static android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON;
import static me.aap.fermata.ui.activity.MainActivityDelegate.INTENT_ACTION_FINISH;
import static me.aap.utils.ui.UiUtils.toIntPx;
import static me.aap.utils.ui.UiUtils.toPx;
import static me.aap.utils.ui.activity.ActivityDelegate.FULLSCREEN_FLAGS;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.appcompat.widget.LinearLayoutCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textview.MaterialTextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import me.aap.fermata.FermataApplication;
import me.aap.fermata.R;
import me.aap.fermata.ui.activity.MainActivityDelegate;
import me.aap.utils.collection.CollectionUtils;
import me.aap.utils.ui.view.MovableRecyclerViewAdapter;

public class LauncherActivity extends AppCompatActivity {
	public static final String INTENT_EXTRA_MODE = "fermata.mirror.mode";
	private static LauncherActivity activeInstance;
	private static Runnable onChange;
	private HomeView home;

	/** Told when the home comes to the phone's front or leaves it. */
	static void setOnChange(@Nullable Runnable r) {
		onChange = r;
	}

	/** Stops telling this one, unless another screen has taken its place already. */
	static void clearOnChange(@Nullable Runnable r) {
		if (onChange == r) onChange = null;
	}

	private static void setActive(@Nullable LauncherActivity a) {
		activeInstance = a;
		if (onChange != null) onChange.run();
	}

	static LauncherActivity getActiveInstance() {
		return activeInstance;
	}

	@Override
	public void onConfigurationChanged(@NonNull Configuration newConfig) {
		super.onConfigurationChanged(newConfig);
	}

	@Override
	protected void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);

		var intent = getIntent();
		if ((intent != null) && INTENT_ACTION_FINISH.equals(intent.getAction())) {
			finish();
			return;
		}

		MainActivityDelegate.setTheme(this, true);
		setRequestedOrientation();
		setContentView(home = new HomeView(this, null));
		getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF09090B));
		var w = getWindow();
		w.addFlags(
				FLAG_KEEP_SCREEN_ON | FLAG_TURN_SCREEN_ON | FLAG_DISMISS_KEYGUARD | FLAG_SHOW_WHEN_LOCKED);
		w.getDecorView().setSystemUiVisibility(FULLSCREEN_FLAGS);
		getOnBackPressedDispatcher().addCallback(new OnBackPressedCallback(true) {
			@Override
			public void handleOnBackPressed() {
				home.back();
			}
		});
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		if (INTENT_ACTION_FINISH.equals(intent.getAction())) finish();
	}

	@Override
	protected void onResume() {
		super.onResume();
		if (home != null) home.reload();
		setActive(this);
		setRequestedOrientation();
	}

	@Override
	protected void onPause() {
		super.onPause();
		if (activeInstance == this) setActive(null);
	}

	private void setRequestedOrientation() {
		var land = HostedMirror.isLandscape();
		setRequestedOrientation(
				land ? SCREEN_ORIENTATION_SENSOR_LANDSCAPE :
						SCREEN_ORIENTATION_SENSOR_PORTRAIT);
	}

	/**
	 * The car's home: the system's night sky, the approved logo in the middle and the apps on a
	 * glass dock below it. While apps are being chosen the logo steps aside and the list fills the
	 * screen.
	 */
	static final class HomeView extends FrameLayout {
		private final LogoView logo;
		private final AppListView list;

		/** With an opener it is on the car's own screen, whose sky is already under it. */
		HomeView(Context ctx, @Nullable CarFace.Opener opener) {
			super(ctx);
			list = new AppListView(ctx, opener);
			setLayoutDirection(LAYOUT_DIRECTION_LOCALE);

			if (opener == null) addView(new SpaceView(ctx), new LayoutParams(MATCH_PARENT, MATCH_PARENT));

			logo = new LogoView(ctx);
			logo.setContentDescription("RaOS Solutions Factory");
			addView(logo);

			var glass = new GradientDrawable();
			glass.setColor(0xB30E0E18);
			glass.setCornerRadius(toPx(ctx, 20));
			glass.setStroke(Math.max(1, toIntPx(ctx, 1)), 0x29C4B5FD);
			list.setBackground(glass);
			list.setClipToOutline(true);
			addView(list);
		}

		/** Leaves the choosing of apps, keeping what was chosen. */
		boolean back() {
			if (list.selectApps == null) return false;
			list.selectApps();
			return true;
		}

		/** Reads the list again: it may have been changed on the phone, or on the car. */
		void reload() {
			if (list.selectApps == null) list.reload();
		}

		@Override
		protected void onMeasure(int widthSpec, int heightSpec) {
			int w = MeasureSpec.getSize(widthSpec);
			int h = MeasureSpec.getSize(heightSpec);
			boolean choosing = list.selectApps != null;
			int gap = Math.min(w, h) / 18;
			logo.setVisibility(choosing ? GONE : VISIBLE);

			// The apps never take more than half the height, so the logo always has its place
			list.fit(w - 2 * gap, choosing ? h - 2 * gap : h / 2, choosing);
			var dock = (LayoutParams) list.getLayoutParams();
			dock.gravity = Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM;
			dock.bottomMargin = gap;

			var lp = (LayoutParams) logo.getLayoutParams();
			int free = h - dock.height - 2 * gap;
			lp.width = Math.min(w - 4 * gap, w > h ? w / 2 : w * 3 / 4);
			lp.height = Math.min(free - gap, lp.width * 562 / 1024);
			lp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
			lp.topMargin = Math.max(0, (h - dock.height - gap - lp.height) / 2);
			super.onMeasure(widthSpec, heightSpec);
		}
	}

	/** A site's tile where its app is not on the phone. */
	private static final class SiteIcon extends Drawable {
		private final android.graphics.Paint paint =
				new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
		private final CarSite site;

		SiteIcon(CarSite site, Typeface font) {
			this.site = site;
			paint.setTypeface(font);
			paint.setTextAlign(android.graphics.Paint.Align.CENTER);
		}

		@Override
		public void draw(@NonNull android.graphics.Canvas c) {
			var b = getBounds();
			float s = Math.min(b.width(), b.height());
			paint.setColor(site.color);
			c.drawRoundRect(b.left, b.top, b.right, b.bottom, s * 0.23f, s * 0.23f, paint);
			paint.setColor(0xFFFFFFFF);
			paint.setTextSize(s * 0.5f);
			c.drawText(Objects.requireNonNull(site.label).substring(0, 1), b.exactCenterX(),
					b.exactCenterY() - (paint.ascent() + paint.descent()) / 2, paint);
		}

		@Override
		public void setAlpha(int alpha) {
		}

		@Override
		public void setColorFilter(@Nullable android.graphics.ColorFilter f) {
		}

		@Override
		public int getOpacity() {
			return android.graphics.PixelFormat.TRANSLUCENT;
		}
	}

	private static final class AppListView extends RecyclerView {
		private final List<AppInfo> apps;
		private SelectAppInfo[] selectApps;
		private final Animation animation;
		private final Drawable addIcon;
		private Drawable exitIcon;
		private Drawable playerIcon;
		private Drawable backIcon;
		private Drawable checkedIcon;
		private Drawable uncheckedIcon;
		private int iconSize;
		private int marginH;
		private final int marginV;
		private final int textMargin;
		private final int textHeight;
		private final Typeface font;
		@Nullable
		private final CarFace.Opener opener;

		public AppListView(@NonNull Context ctx, @Nullable CarFace.Opener opener) {
			super(ctx);
			this.opener = opener;
			apps = loadAppList();
			animation = AnimationUtils.loadAnimation(ctx, me.aap.utils.R.anim.button_press);
			addIcon = loadIcon(R.drawable.raos_plus);
			marginV = toIntPx(ctx, 20) / 2;
			textMargin = toIntPx(ctx, 5);
			font = ResourcesCompat.getFont(ctx, R.font.readex_regular);
			var paint = new MaterialTextView(ctx);
			paint.setTypeface(font);
			textHeight = paint.getLineHeight() + toIntPx(ctx, 4);
			setLayoutManager(new GridLayoutManager(ctx, 1));
			setLayoutParams(new FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
			setOverScrollMode(OVER_SCROLL_NEVER);

			var adapter = new AppListAdapter();
			ItemTouchHelper h = new ItemTouchHelper(adapter.getItemTouchCallback());
			setAdapter(adapter);
			h.attachToRecyclerView(this);
		}

		private Drawable loadIcon(@DrawableRes int id) {
			var color = 0xFFC4B5FD;
			var icon = ResourcesCompat.getDrawable(getResources(), id, getContext().getTheme());
			assert icon != null;
			icon.setColorFilter(color, PorterDuff.Mode.SRC_IN);
			return icon;
		}

		private List<AppInfo> loadAppList() {
			var selectedApps = CarApps.get();
			var apps = new ArrayList<AppInfo>(selectedApps.length + 1);
			var pm = getContext().getPackageManager();
			var allApps = loadAllAppList(pm);
			var addApp = AppInfo.ADD.pkg + '#' + AppInfo.ADD.name;
			var exitApp = AppInfo.EXIT.pkg + '#' + AppInfo.EXIT.name;

			for (var app : selectedApps) {
				var site = (opener == null) ? null : CarSite.of(app);
				if (site == CarSite.PLAYER) continue;
				if (site != null) {
					// Runs in the car: the app need not be on the phone
					var name = (app.length() > site.pkg.length()) ? app.substring(site.pkg.length() + 1) : "";
					apps.add(new AppInfo(site.pkg, name, site.label, siteIcon(pm, site)));
					continue;
				}
				for (var info : allApps) {
					var pkg = info.activityInfo.packageName;
					if (app.equals(addApp)) {
						apps.add(AppInfo.ADD);
						addApp = null;
						break;
					}
					if (app.equals(exitApp)) {
						apps.add(AppInfo.EXIT);
						break;
					}
					if (app.startsWith(pkg) && (app.equals(pkg) ||
							(app.endsWith(info.activityInfo.name) && (app.charAt(pkg.length()) == '#') &&
									(app.length() == (pkg.length() + info.activityInfo.name.length() + 1))))) {
						apps.add(new AppInfo(info.activityInfo.packageName, info.activityInfo.name,
								info.loadLabel(pm).toString(), info.loadIcon(pm)));
						break;
					}
				}
			}

			if (addApp != null) apps.add(AppInfo.ADD);
			if (opener != null) {
				int add = apps.indexOf(AppInfo.ADD);
				apps.add(add, AppInfo.PLAYER);
			}
			return apps;
		}

		/** The app's own icon where the phone has it, and otherwise its first letter on its colour. */
		private Drawable siteIcon(PackageManager pm, CarSite site) {
			try {
				return pm.getApplicationIcon(site.pkg);
			} catch (PackageManager.NameNotFoundException ignore) {
				return new SiteIcon(site, font);
			}
		}

		@SuppressLint("NotifyDataSetChanged")
		private void reload() {
			apps.clear();
			apps.addAll(loadAppList());
			Objects.requireNonNull(getAdapter()).notifyDataSetChanged();
		}

		private List<ResolveInfo> loadAllAppList(PackageManager pm) {
			var intent = new Intent(Intent.ACTION_MAIN);
			intent.addCategory(Intent.CATEGORY_LAUNCHER);
			return pm.queryIntentActivities(intent, PackageManager.MATCH_ALL);
		}

		@SuppressLint("NotifyDataSetChanged")
		private void selectApps() {
			for (var app : selectApps) {
				if (app.selected) {
					if (apps.stream().noneMatch(a -> a.equals(app) ||
							(a.name.isEmpty() && a.pkg.equals(app.pkg)))) {
						var idx = apps.size();
						while ((idx > 0) && (apps.get(idx - 1).equals(AppInfo.ADD) ||
								apps.get(idx - 1).equals(AppInfo.PLAYER))) idx--;
						var ai = new AppInfo(app.pkg, app.name, app.label, app.icon());
						apps.add(idx, AppInfo.EXIT.equals(ai) ? AppInfo.EXIT : ai);
					}
				} else {
					apps.removeIf(a -> a.equals(app) || (a.name.isEmpty() && a.pkg.equals(app.pkg)));
				}
			}
			saveApps();
			selectApps = null;
			Objects.requireNonNull(getAdapter()).notifyDataSetChanged();
		}

		private void saveApps() {
			CarApps.set(CollectionUtils.mapToArray(
					CollectionUtils.filter(apps, i -> !AppInfo.PLAYER.equals(i)),
					i -> i.name.isEmpty() ? i.pkg : i.pkg + '#' + i.name, String[]::new));
		}

		/**
		 * Sizes the dock to its apps: one row while they fit, then more rows, then it scrolls.
		 */
		private void fit(int maxWidth, int maxHeight, boolean choosing) {
			var ctx = getContext();
			int count = Math.max(1, Objects.requireNonNull(getAdapter()).getItemCount());
			int pad = toIntPx(ctx, 8);
			int cell = Math.max(toIntPx(ctx, 84), Math.min(maxWidth / 6, toIntPx(ctx, 156)));
			int columns = Math.max(2, (maxWidth - 2 * pad) / cell);
			if (!choosing) columns = Math.min(columns, count);
			cell = Math.min(cell, (maxWidth - 2 * pad) / columns);
			marginH = cell / 7;
			int rowText = textMargin + textHeight + 2 * marginV;
			int icon = Math.min(cell - 2 * marginH, maxHeight - 2 * pad - rowText);
			int rows = (count + columns - 1) / columns;

			if (icon != iconSize) {
				iconSize = icon;
				post(() -> Objects.requireNonNull(getAdapter()).notifyDataSetChanged());
			}
			setPadding(pad, pad, pad, pad);
			setClipToPadding(false);
			((GridLayoutManager) Objects.requireNonNull(getLayoutManager())).setSpanCount(columns);
			var lp = getLayoutParams();
			lp.width = columns * cell + 2 * pad;
			lp.height = choosing ? maxHeight :
					Math.min(maxHeight, rows * (icon + rowText) + 2 * pad);
		}

		private static class AppInfo {
			private static final AppInfo ADD =
					new AppInfo(FermataApplication.get().getPackageName(), "add", null, null);
			private static final AppInfo BACK =
					new AppInfo(FermataApplication.get().getPackageName(), "back", null, null);
			private static final AppInfo PLAYER = new AppInfo(CarSite.PLAYER.pkg, "", null, null);
			private static final AppInfo EXIT =
					new AppInfo(FermataApplication.get().getPackageName(), "exit", null, null);
			final String pkg;
			final String name;
			final String label;
			protected Drawable icon;

			private AppInfo(String pkg, String name, String label, Drawable icon) {
				this.pkg = pkg;
				this.name = name;
				this.label = label;
				this.icon = icon;
			}

			/**
			 * @noinspection EqualsWhichDoesntCheckParameterClass
			 */
			@Override
			public boolean equals(Object o) {
				if (this == o) return true;
				AppInfo appInfo = (AppInfo) o;
				return Objects.equals(pkg, appInfo.pkg) && Objects.equals(name, appInfo.name);
			}

			@Override
			public int hashCode() {
				return Objects.hash(pkg, name);
			}

			public Drawable icon() {return icon;}
		}

		private static final class SelectAppInfo extends AppInfo implements Comparable<SelectAppInfo> {
			private final PackageManager pm;
			private final ResolveInfo info;
			boolean selected;

			private SelectAppInfo(PackageManager pm, ResolveInfo info) {
				this(pm, info, info.activityInfo.packageName, info.activityInfo.name,
						info.loadLabel(pm).toString(), null);
			}

			private SelectAppInfo(PackageManager pm, ResolveInfo info, String pkg, String name,
														String label, Drawable icon) {
				super(pkg, name, label, icon);
				this.pm = pm;
				this.info = info;
			}

			@Override
			public Drawable icon() {
				if (icon == null) icon = info.loadIcon(pm);
				return icon;
			}

			@Override
			public int compareTo(SelectAppInfo o) {
				return label.compareTo(o.label);
			}
		}

		private final class AppView extends LinearLayoutCompat implements OnClickListener {
			private final AppCompatImageView icon;
			private final MaterialTextView text;
			private AppInfo appInfo;

			public AppView(Context ctx) {
				super(ctx);
				setOnClickListener(this);
				setOrientation(VERTICAL);
				setLayoutParams(new GridLayoutManager.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
				addView(icon = new AppCompatImageView(ctx));
				addView(text = new MaterialTextView(ctx));

				var lp = new LinearLayoutCompat.LayoutParams(iconSize, iconSize);
				lp.gravity = Gravity.CENTER;
				icon.setLayoutParams(lp);
				icon.setScaleType(ImageView.ScaleType.FIT_CENTER);

				lp = new LinearLayoutCompat.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
				lp.gravity = Gravity.CENTER;
				text.setLayoutParams(lp);
				text.setMaxLines(1);
				text.setGravity(Gravity.CENTER);
				text.setEllipsize(TextUtils.TruncateAt.END);
				text.setCompoundDrawablePadding(toIntPx(getContext(), 5));
				text.setTextColor(0xFFFAFAFA);
				text.setTypeface(font);
			}

			void setAppInfo(AppInfo appInfo) {
				this.appInfo = appInfo;

				if (appInfo == AppInfo.ADD) {
					tile(addIcon);
					text.setText(R.string.raos_add);
				} else if (appInfo == AppInfo.PLAYER) {
					if (playerIcon == null) playerIcon = loadIcon(R.drawable.raos_player);
					tile(playerIcon);
					text.setText(R.string.raos_player);
				} else if (appInfo == AppInfo.BACK) {
					if (backIcon == null) backIcon = loadIcon(R.drawable.back_circle);
					tile(backIcon);
					text.setText(R.string.raos_back);
				} else {
					if (appInfo == AppInfo.EXIT) {
						if (exitIcon == null) exitIcon = loadIcon(R.drawable.shutdown);
						tile(exitIcon);
						text.setText(getContext().getString(R.string.exit));
					} else {
						plain(appInfo.icon());
						text.setText(appInfo.label);
					}
					if (appInfo instanceof SelectAppInfo sai) {
						Drawable icon;
						if (sai.selected) {
							if (checkedIcon == null) checkedIcon = loadIcon(me.aap.utils.R.drawable.check_box);
							icon = checkedIcon;
						} else {
							if (uncheckedIcon == null)
								uncheckedIcon = loadIcon(me.aap.utils.R.drawable.check_box_blank);
							icon = uncheckedIcon;
						}
						text.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null);
					} else {
						text.setCompoundDrawablesWithIntrinsicBounds(null, null, null, null);
					}
				}

				var lp = (LinearLayoutCompat.LayoutParams) icon.getLayoutParams();
				lp.height = lp.width = iconSize;

				lp.setMargins(0, marginV, 0, 0);
				lp = (LinearLayoutCompat.LayoutParams) text.getLayoutParams();
				lp.setMargins(textMargin, textMargin, textMargin, marginV);
			}

			/** One of RaOS's own actions: a soft violet tile with a line icon. */
			private void tile(Drawable d) {
				var bg = new GradientDrawable();
				bg.setColor(0x337C3AED);
				bg.setCornerRadius(iconSize * 0.23f);
				bg.setStroke(Math.max(1, toIntPx(getContext(), 1)), 0x29C4B5FD);
				icon.setBackground(bg);
				int p = iconSize / 4;
				icon.setPadding(p, p, p, p);
				icon.setImageDrawable(d);
				text.setCompoundDrawablesWithIntrinsicBounds(null, null, null, null);
			}

			/** An app, with its own icon exactly as the phone shows it. */
			private void plain(Drawable d) {
				icon.setBackground(null);
				icon.setPadding(0, 0, 0, 0);
				icon.setImageDrawable(d);
			}

			@SuppressLint("NotifyDataSetChanged")
			@Override
			public void onClick(View v) {
				if (appInfo instanceof SelectAppInfo sai) {
					sai.selected = !sai.selected;
					setAppInfo(sai);
					return;
				}

				icon.startAnimation(animation);

				if (appInfo.equals(AppInfo.EXIT)) {
					MirrorDisplay.close();
				} else if (appInfo.equals(AppInfo.ADD)) {
					var pm = getContext().getPackageManager();
					var allApps = loadAllAppList(pm);
					if (exitIcon == null) exitIcon = loadIcon(R.drawable.shutdown);
					selectApps = new SelectAppInfo[allApps.size() + 1];
					selectApps[0] = new SelectAppInfo(null, null, AppInfo.EXIT.pkg, AppInfo.EXIT.name,
							getContext().getString(R.string.exit), exitIcon);
					for (int i = 1; i < selectApps.length; i++) {
						selectApps[i] = new SelectAppInfo(pm, allApps.get(i - 1));
					}
					Arrays.sort(selectApps, 1, selectApps.length);
					for (var app : selectApps) {
						app.selected = AppListView.this.apps.stream().anyMatch(a -> a.equals(app) ||
								(a.name.isEmpty() && a.pkg.equals(app.pkg)));
					}
					Objects.requireNonNull(getAdapter()).notifyDataSetChanged();
				} else if (appInfo.equals(AppInfo.BACK)) {
					selectApps();
				} else if ((opener != null) && (CarSite.of(appInfo.pkg) != null)) {
					opener.open(CarSite.of(appInfo.pkg), null);
				} else {
					try {
						var intent = new Intent(Intent.ACTION_MAIN);
						intent.addCategory(Intent.CATEGORY_LAUNCHER);
						intent.setClassName(appInfo.pkg, appInfo.name);
						intent.setFlags(FLAG_ACTIVITY_NEW_TASK);
						if (opener != null) {
							opener.open(null, intent);
							return;
						}
						intent.putExtra(INTENT_EXTRA_MODE, HostedMirror.mode());
						FermataApplication.get().startActivity(intent);
						// The other mirror has set the rotation already
						if (!HostedMirror.isHosted()) MirrorDisplay.disableAccelRotation();
					} catch (Exception err) {
						Toast.makeText(getContext().getApplicationContext(), err.getLocalizedMessage(), Toast.LENGTH_LONG).show();
					}
				}
			}
		}

		private static final class AppViewHolder extends RecyclerView.ViewHolder {

			public AppViewHolder(@NonNull View itemView) {
				super(itemView);
			}
		}

		private final class AppListAdapter extends MovableRecyclerViewAdapter<AppViewHolder> {

			@NonNull
			@Override
			public AppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
				return new AppViewHolder(new AppView(getContext()));
			}

			@Override
			public void onBindViewHolder(@NonNull AppViewHolder holder, int pos) {
				var v = (AppView) holder.itemView;
				v.setAppInfo(
						(selectApps == null) ? apps.get(pos) : (pos == 0) ? AppInfo.BACK :
								selectApps[pos - 1]);
			}

			@Override
			public int getItemCount() {
				return (selectApps == null) ? apps.size() : selectApps.length + 1;
			}

			@Override
			protected void onItemDismiss(int position) {}

			@Override
			protected boolean onItemMove(int fromPosition, int toPosition) {
				if (selectApps != null) return false;
				move(apps, fromPosition, toPosition);
				saveApps();
				return true;
			}

			@Override
			protected boolean isLongPressDragEnabled() {
				return selectApps == null;
			}

			@Override
			protected boolean isItemViewSwipeEnabled() {
				return false;
			}
		}
	}
}
