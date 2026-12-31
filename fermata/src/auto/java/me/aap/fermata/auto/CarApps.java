package me.aap.fermata.auto;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import me.aap.fermata.ui.activity.MainActivityPrefs;
import me.aap.utils.function.BooleanSupplier;
import me.aap.utils.function.Supplier;
import me.aap.utils.pref.PreferenceStore.Pref;

/**
 * The apps on the car's home, chosen by the person on the car screen or in RaOS Auto on the phone.
 * Each entry is a package, or package#activity.
 */
final class CarApps {
	private static final String NETFLIX = "com.netflix.mediaclient";
	private static final String CHROME = "com.android.chrome";
	private static final Pref<Supplier<String[]>> APPS = Pref.sa("AA_LAUNCHER_APPS",
			() -> new String[]{"com.google.android.youtube", NETFLIX, "net.mbc.shahid"});
	private static final Pref<BooleanSupplier> CHOSEN = Pref.b("AA_LAUNCHER_APPS_2", false);

	private CarApps() {
	}

	static String[] get() {
		var prefs = MainActivityPrefs.get();
		var apps = prefs.getStringArrayPref(APPS);
		return prefs.getBooleanPref(CHOSEN) ? apps : upgrade(apps);
	}

	static void set(String[] apps) {
		var prefs = MainActivityPrefs.get();
		prefs.applyBooleanPref(CHOSEN, true);
		prefs.applyStringArrayPref(APPS, apps);
	}

	/**
	 * A list saved before Netflix was offered gets it, and loses Chrome, which used to come by
	 * itself. From the person's next choice on, the list is exactly what they made it.
	 */
	static String[] upgrade(String[] apps) {
		List<String> list = new ArrayList<>(Arrays.asList(apps));
		list.removeIf(a -> isApp(a, CHROME));
		if (list.stream().noneMatch(a -> isApp(a, NETFLIX))) {
			list.add(Math.min(1, list.size()), NETFLIX);
		}
		return list.toArray(new String[0]);
	}

	/** Whether a saved entry is this app: the package alone, or with one of its activities. */
	static boolean isApp(String entry, String pkg) {
		return entry.equals(pkg) || entry.startsWith(pkg + '#');
	}
}
