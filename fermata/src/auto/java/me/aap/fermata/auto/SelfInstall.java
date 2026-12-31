package me.aap.fermata.auto;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.function.Consumer;

import me.aap.fermata.BuildConfig;
import me.aap.fermata.R;
import me.aap.utils.log.Log;

/**
 * Installs this same app again from the copy already on the phone, the way the original's own
 * updater installs its updates (ActivityBase.installApk): with Google Play named as the installer.
 * Android Auto shows the car screens of an app only when it is recorded so. The person starts it
 * and Android asks them to confirm; the page that offers it says what it records.
 */
final class SelfInstall {
	private static final String PLAY = "com.android.vending";
	private static boolean running;

	private SelfInstall() {
	}

	/** Whether Android Auto will take this app's car screens. */
	static boolean isDone(Context ctx) {
		try {
			var pm = ctx.getPackageManager();
			var by = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ?
					pm.getInstallSourceInfo(ctx.getPackageName()).getInstallingPackageName() :
					pm.getInstallerPackageName(ctx.getPackageName());
			return PLAY.equals(by);
		} catch (Exception err) {
			Log.d(err);
			return false;
		}
	}

	/** Asks for the right to install first when it is missing; true if the install was started. */
	static boolean start(Activity a) {
		if (!a.getPackageManager().canRequestPackageInstalls()) {
			a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
					Uri.parse("package:" + a.getPackageName())));
			return false;
		}
		if (running) return true;
		running = true;
		Toast.makeText(a, R.string.raos_preparing, Toast.LENGTH_LONG).show();
		var main = new Handler(Looper.getMainLooper());
		new Thread(() -> {
			try {
				var apk = copy(a);
				main.post(() -> open(a, apk));
			} catch (Exception err) {
				Log.e(err, "Failed to copy the app");
				main.post(() -> failed(a));
			}
		}, "SelfInstall").start();
		return true;
	}

	private static final String RELEASE =
			"https://api.github.com/repos/r3hd/raos-auto/releases/latest";
	private static final String APK =
			"https://github.com/r3hd/raos-auto/releases/latest/download/RaOS-Auto.apk";

	/** Tells the newest version's name if it is newer than this one, on the main thread. */
	static void checkUpdate(Consumer<String> newer) {
		var main = new Handler(Looper.getMainLooper());
		new Thread(() -> {
			try {
				var c = (HttpURLConnection) new URL(RELEASE).openConnection();
				c.setConnectTimeout(10_000);
				c.setReadTimeout(10_000);
				var b = new ByteArrayOutputStream();
				try (var in = c.getInputStream()) {
					pipe(in, b, null, 0);
				} finally {
					c.disconnect();
				}
				var name = new JSONObject(b.toString("UTF-8")).getString("name");
				var v = name.substring(name.lastIndexOf(' ') + 1);
				if (isNewer(v, BuildConfig.VERSION_NAME)) main.post(() -> newer.accept(v));
			} catch (Exception err) {
				Log.d(err, "Cannot check for updates");
			}
		}, "UpdateCheck").start();
	}

	/** Downloads the newest version and opens the installer; false if the right to install is missing. */
	static boolean update(Activity a, Consumer<Integer> percent) {
		if (!a.getPackageManager().canRequestPackageInstalls()) {
			a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
					Uri.parse("package:" + a.getPackageName())));
			return false;
		}
		if (running) return true;
		running = true;
		var main = new Handler(Looper.getMainLooper());
		new Thread(() -> {
			try {
				var to = target(a);
				var c = (HttpURLConnection) new URL(APK).openConnection();
				c.setConnectTimeout(15_000);
				c.setReadTimeout(30_000);
				long size = c.getContentLengthLong();
				try (var in = c.getInputStream(); var out = new FileOutputStream(to)) {
					pipe(in, out, p -> main.post(() -> percent.accept(p)), size);
				} finally {
					c.disconnect();
				}
				if ((size > 0) && (to.length() != size)) throw new Exception("Incomplete download");
				main.post(() -> open(a, to));
			} catch (Exception err) {
				Log.e(err, "Failed to download the update");
				main.post(() -> {
					failed(a);
					percent.accept(-1);
				});
			}
		}, "Update").start();
		return true;
	}

	private static void pipe(InputStream in, OutputStream out, Consumer<Integer> percent, long size)
			throws Exception {
		var buf = new byte[1 << 16];
		long done = 0;
		int last = -1;
		for (int n; (n = in.read(buf)) != -1; ) {
			out.write(buf, 0, n);
			done += n;
			int p = (size > 0) ? (int) (done * 100 / size) : 0;
			if ((percent != null) && (p != last)) percent.accept(last = p);
		}
	}

	/** 2.10.0 is newer than 2.9.1; anything that is not a version is not newer. */
	static boolean isNewer(String a, String b) {
		var x = a.split("\\.");
		var y = b.split("\\.");
		try {
			for (int i = 0; i < Math.max(x.length, y.length); i++) {
				int m = (i < x.length) ? Integer.parseInt(x[i]) : 0;
				int n = (i < y.length) ? Integer.parseInt(y[i]) : 0;
				if (m != n) return m > n;
			}
		} catch (NumberFormatException err) {
			return false;
		}
		return false;
	}

	/** The copy is as large as the app: gone the next time the page opens. */
	static void cleanUp(Context ctx) {
		if (running) return;
		var f = file(ctx);
		if (f.exists() && !f.delete()) Log.d("Not deleted: ", f);
	}

	private static File file(Context ctx) {
		var cache = ctx.getExternalCacheDir();
		return new File(new File((cache != null) ? cache : ctx.getCacheDir(), "updates"), "RaOS-Auto.apk");
	}

	private static File target(Context ctx) throws Exception {
		var to = file(ctx);
		var dir = to.getParentFile();
		if ((dir != null) && !dir.isDirectory() && !dir.mkdirs()) throw new Exception("No folder " + dir);
		return to;
	}

	private static File copy(Context ctx) throws Exception {
		var to = target(ctx);
		try (var in = new FileInputStream(ctx.getPackageCodePath()).getChannel();
				 var out = new FileOutputStream(to).getChannel()) {
			long size = in.size();
			for (long at = 0; at < size; ) at += in.transferTo(at, size - at, out);
		}
		return to;
	}

	@SuppressWarnings("deprecation")
	private static void open(Activity a, File apk) {
		running = false;
		try {
			var i = new Intent(Intent.ACTION_INSTALL_PACKAGE);
			i.setData(FileProvider.getUriForFile(a, a.getPackageName() + ".FileProvider", apk));
			i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
			i.putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true);
			i.putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, PLAY);
			a.startActivity(i);
		} catch (Exception err) {
			Log.e(err, "Failed to open the installer");
			failed(a);
		}
	}

	private static void failed(Context ctx) {
		running = false;
		Toast.makeText(ctx.getApplicationContext(), R.string.raos_install_failed, Toast.LENGTH_LONG).show();
	}
}
