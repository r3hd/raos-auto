package me.aap.fermata.auto;

import static androidx.core.graphics.drawable.IconCompat.createWithResource;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.car.app.AppManager;
import androidx.car.app.CarAppService;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.ScreenManager;
import androidx.car.app.Session;
import androidx.car.app.SessionInfo;
import androidx.car.app.SurfaceCallback;
import androidx.car.app.SurfaceContainer;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.SearchTemplate;
import androidx.car.app.model.Template;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.car.app.validation.HostValidator;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import java.util.function.Consumer;

import me.aap.fermata.FermataApplication;
import me.aap.fermata.R;
import me.aap.utils.log.Log;

public class MirrorServiceFS extends CarAppService {
	private MirrorDisplay md;

	@Override
	public void onCreate() {
		super.onCreate();
		md = MirrorDisplay.get();
	}

	@Override
	public void onDestroy() {
		md.release();
		md = null;
		super.onDestroy();
	}

	@NonNull
	@Override
	public Session onCreateSession(@NonNull SessionInfo sessionInfo) {
		return new Session() {
			@NonNull
			@Override
			public Screen onCreateScreen(@NonNull Intent intent) {
				return new MirrorScreen(getCarContext());
			}

			@Override
			public void onNewIntent(@NonNull Intent intent) {
				super.onNewIntent(intent);
			}
		};
	}

	@NonNull
	@Override
	public HostValidator createHostValidator() {
		// Android Auto itself, and nothing else on the phone
		return new HostValidator.Builder(this).addAllowedHosts(
				androidx.car.app.R.array.hosts_allowlist_sample)
				// Android Auto's newer signer, as the original project verified it
				.addAllowedHost("com.google.android.projection.gearhead",
						"1ca8dcc0bed3cbd872d2cb791200c0292ca9975768a82d676b8b424fb65b5295").build();
	}

	private final class MirrorScreen extends Screen implements SurfaceCallback, CarPlayer.Keyboard {
		private final Handler handler = new Handler(Looper.getMainLooper());
		private FaceDisplay face;
		private Screen typing;

		MirrorScreen(@NonNull CarContext ctx) {
			super(ctx);
			ctx.getCarService(AppManager.class).setSurfaceCallback(this);
			Log.i("MirrorScreen created. API level: ", ctx.getCarAppApiLevel());
			getLifecycle().addObserver(new DefaultLifecycleObserver() {
				@Override
				public void onDestroy(@NonNull LifecycleOwner owner) {
					closeFace();
				}
			});
		}

		@Override
		public void onSurfaceAvailable(@NonNull SurfaceContainer sc) {
			if ((sc.getSurface() == null) || (sc.getWidth() <= 0) || (sc.getHeight() <= 0)) return;
			try {
				if (face != null) face.setSurface(sc);
				else face = new FaceDisplay(FermataApplication.get(), md, sc, this);
			} catch (Exception err) {
				Log.e(err, "Failed to draw RaOS Auto on the car's screen");
			}
		}

		/** The surface goes for a moment when the car changes its layout: what plays goes on. */
		@Override
		public void onSurfaceDestroyed(@NonNull SurfaceContainer sc) {
			if (face != null) face.setSurface(null);
		}

		private void closeFace() {
			if (face != null) face.close();
			face = null;
		}

		@Override
		public void onClick(float x, float y) {
			if (face != null) face.tap(x, y);
		}

		@Override
		public void onScroll(float distanceX, float distanceY) {
			if (face != null) face.scroll(distanceX, distanceY);
		}

		@Override
		public void onScale(float focusX, float focusY, float scaleFactor) {
			if ((face != null) && face.isPhone()) md.scale(focusX, focusY, scaleFactor > 1f);
		}

		@Override
		public void open(String initial, Consumer<String> done, Runnable closed) {
			var ctx = getCarContext();
			typing = new Screen(ctx) {
				@NonNull
				@Override
				public Template onGetTemplate() {
					return new SearchTemplate.Builder(new SearchTemplate.SearchCallback() {
						@Override
						public void onSearchSubmitted(@NonNull String text) {
							setResult(text);
							finish();
						}
					}).setHeaderAction(Action.BACK).setInitialSearchText(initial)
							.setShowKeyboardByDefault(true).build();
				}
			};
			ctx.getCarService(ScreenManager.class).pushForResult(typing, r -> {
				typing = null;
				handler.post(() -> {
					closed.run();
					if (r instanceof String text) done.accept(text);
				});
			});
		}

		@Override
		public void close() {
			if (typing != null) typing.finish();
		}

		@NonNull
		@Override
		public Template onGetTemplate() {
			var homeButton = new Action.Builder().setIcon(
							new CarIcon.Builder(createWithResource(getCarContext(), R.drawable.home)).build())
					.setOnClickListener(() -> {
						if (face != null) face.home();
					}).build();
			var backButton = new Action.Builder().setIcon(
							new CarIcon.Builder(createWithResource(getCarContext(), R.drawable.back)).build())
					.setOnClickListener(() -> {
						if (face != null) face.back();
					}).build();
			return new NavigationTemplate.Builder().setActionStrip(
							new ActionStrip.Builder().addAction(homeButton).addAction(backButton).build())
					.setMapActionStrip(new ActionStrip.Builder().addAction(Action.PAN).build()).build();
		}
	}
}
