package me.aap.fermata.auto;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.Nullable;
import androidx.car.app.connection.CarConnection;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import me.aap.fermata.FermataApplication;
import me.aap.utils.log.Log;

/**
 * RaOS Auto inside another mirror. Fermata Mirror tells each app it opens that it is on the car's
 * screen, and which way that screen lies; RaOS Auto then shows its car home and not its phone page.
 * The other app does the mirroring and the touch; RaOS Auto opens the apps and the full screen.
 */
final class HostedMirror {
	private static final int LANDSCAPE = 1;
	private static int mode;
	private static AutoFullscreen fullscreen;
	private static LiveData<Integer> connection;
	private static final Observer<Integer> onConnection = HostedMirror::connectionChanged;

	private HostedMirror() {
	}

	/** Opens the car home if this start came from a mirror. */
	static boolean open(Context ctx, @Nullable Intent i) {
		int m = (i == null) ? 0 : i.getIntExtra(LauncherActivity.INTENT_EXTRA_MODE, 0);
		if (m == 0) return false;
		mode = m;
		watch();
		ctx.startActivity(new Intent(ctx, LauncherActivity.class).setFlags(
				Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
		return true;
	}

	static boolean isHosted() {
		return (mode != 0) && !FermataApplication.get().isMirroringMode();
	}

	static boolean isLandscape() {
		return isHosted() ? (mode == LANDSCAPE) : FermataApplication.get().isMirroringLandscape();
	}

	static int mode() {
		return isHosted() ? mode : FermataApplication.get().getMirroringMode();
	}

	/** Videos open in full screen while the phone is in the car, and only then. */
	private static void watch() {
		if (connection != null) return;
		try {
			connection = new CarConnection(FermataApplication.get()).getType();
			connection.observeForever(onConnection);
		} catch (Exception err) {
			Log.e(err, "Cannot tell whether the phone is in the car");
			connection = null;
		}
	}

	private static void connectionChanged(Integer type) {
		boolean inCar = (type != null) && (type != CarConnection.CONNECTION_TYPE_NOT_CONNECTED);
		if (inCar && (fullscreen == null)) {
			fullscreen = new AutoFullscreen(FermataApplication.get());
			fullscreen.start();
		} else if (!inCar && (fullscreen != null)) {
			fullscreen.stop();
			fullscreen = null;
			mode = 0;
		}
	}
}
