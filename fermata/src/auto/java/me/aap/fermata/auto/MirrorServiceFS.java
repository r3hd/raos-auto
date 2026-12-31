package me.aap.fermata.auto;

import static android.os.SystemClock.uptimeMillis;
import static android.view.MotionEvent.ACTION_DOWN;
import static android.view.MotionEvent.ACTION_MOVE;
import static android.view.MotionEvent.ACTION_UP;
import static androidx.core.graphics.drawable.IconCompat.createWithResource;

import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.car.app.AppManager;
import androidx.car.app.CarAppService;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.Session;
import androidx.car.app.SessionInfo;
import androidx.car.app.SurfaceCallback;
import androidx.car.app.SurfaceContainer;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.Template;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.car.app.validation.HostValidator;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import me.aap.fermata.FermataApplication;
import me.aap.fermata.R;
import me.aap.utils.concurrent.HandlerExecutor;
import me.aap.utils.function.Cancellable;
import me.aap.utils.log.Log;

public class MirrorServiceFS extends CarAppService {
	private MirrorDisplay md;
	static SurfaceContainer sc;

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

	private final class MirrorScreen extends Screen implements SurfaceCallback {
		private final HandlerExecutor handler = FermataApplication.get().getHandler();
		private float scrollStartX;
		private float scrollStartY;
		private float scrollX;
		private float scrollY;
		private long scrollDownTime;
		private long scrollMoveTime;
		private Cancellable scrollUp;
		private FaceDisplay face;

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
			if (sc.getSurface() == null) return;
			scrollStartX = sc.getWidth() / 2f;
			scrollStartY = sc.getHeight() / 2f;
			closeFace();
			MirrorServiceFS.sc = null;
			try {
				face = new FaceDisplay(FermataApplication.get(), md, sc);
			} catch (Exception err) {
				Log.e(err, "Failed to draw RaOS Auto's own screen, mirroring the phone's");
				MirrorServiceFS.sc = sc;
				md.setSurface(sc);
			}
		}

		private void endScroll() {
			if (scrollUp == null) return;
			scrollUp.cancel();
			scrollUp = null;
			md().motionEvent(scrollDownTime, uptimeMillis(), ACTION_UP, scrollX, scrollY);
		}

		private void closeFace() {
			if (face != null) face.close();
			face = null;
		}

		private boolean faceShown() {
			return (face != null) && face.isFace();
		}

		@Override
		public void onSurfaceDestroyed(@NonNull SurfaceContainer sc) {
			closeFace();
			if (MirrorServiceFS.sc != null) md.releaseSurface(MirrorServiceFS.sc);
			MirrorServiceFS.sc = null;
		}

		@Override
		public void onClick(float x, float y) {
			if (face != null) {
				endScroll();
				face.tap(x, y);
				return;
			}
			if (scrollUp != null) {
				scrollUp.cancel();
				scrollUp = null;
			}
			md().tap(x, y);
		}

		@Override
		public void onScroll(float distanceX, float distanceY) {
			if (faceShown()) {
				face.scroll(distanceX, distanceY);
				return;
			}
			var md = md();
			var time = uptimeMillis();
			scrollMoveTime = time;
			if (scrollUp == null) {
				scrollX = scrollStartX;
				scrollY = scrollStartY;
				if (!md.motionEvent(time, time, ACTION_DOWN, scrollX, scrollY)) return;
				scrollDownTime = time;
				scheduleScrollUp(500);
			}
			scrollX -= distanceX;
			scrollY -= distanceY;
			md.motionEvent(scrollDownTime, time, ACTION_MOVE, scrollX, scrollY);
		}

		private void scheduleScrollUp(long delay) {
			scrollUp = handler.schedule(() -> {
				if (scrollUp == null) return;
				var time = uptimeMillis();
				var end = scrollMoveTime + delay;
				if (end > time) {
					scheduleScrollUp(end - time);
				} else {
					scrollUp = null;
					md().motionEvent(scrollDownTime, time, ACTION_UP, scrollX, scrollY);
				}
			}, delay);
		}

		@Override
		public void onScale(float focusX, float focusY, float scaleFactor) {
			if (faceShown()) return;
			scrollStartX = focusX;
			scrollStartY = focusY;
			md().scale(focusX, focusY, scaleFactor > 1f);
		}

		@NonNull
		@Override
		public Template onGetTemplate() {
			var homeButton = new Action.Builder().setIcon(
							new CarIcon.Builder(createWithResource(getCarContext(), R.drawable.home)).build())
					.setOnClickListener(MirrorActivity::onHomeButtonClick).build();
			var backButton = new Action.Builder().setIcon(
							new CarIcon.Builder(createWithResource(getCarContext(), R.drawable.back)).build())
					.setOnClickListener(() -> {
						if (!faceShown()) MirrorActivity.onBackButtonClick();
						else face.back();
					}).build();
			return new NavigationTemplate.Builder().setActionStrip(
							new ActionStrip.Builder().addAction(homeButton).addAction(backButton).build())
					.setMapActionStrip(new ActionStrip.Builder().addAction(Action.PAN).build()).build();
		}

		private MirrorDisplay md() {
			if (sc != null) md.setSurface(sc);
			return md;
		}
	}
}
