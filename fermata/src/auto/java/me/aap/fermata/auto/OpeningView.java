package me.aap.fermata.auto;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import me.aap.fermata.R;

/**
 * How RaOS opens, as in the RaOS app (its lib/widgets/opening.dart, whose numbers these are): the
 * logo over the sky with a light circling it and another passing over its letters; then it comes
 * forward, fades, and what was under it is there. With animations off it only shows and goes.
 */
final class OpeningView extends View {
	private static final long ROUND = 2400;
	private static final long LEAST = 1500;
	private static final long LEAVE = 420;
	private static final int TAIL = 46;

	private final View under;
	private final Bitmap logo;
	private final Paint logoPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
	private final Paint shine = new Paint();
	private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF rect = new RectF();
	private final float dp;
	private long shown;
	private long last;

	/** Covers what is under it, which comes in as the logo leaves. */
	OpeningView(Context ctx, View under) {
		super(ctx);
		this.under = under;
		dp = getResources().getDisplayMetrics().density;
		var o = new BitmapFactory.Options();
		o.inScaled = false;
		logo = BitmapFactory.decodeResource(getResources(), R.drawable.raos_mark, o);
		shine.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
		glow.setMaskFilter(new BlurMaskFilter(12 * dp, BlurMaskFilter.Blur.NORMAL));
		setContentDescription("RaOS");
		setClickable(true);
		under.setAlpha(0f);
	}

	@Override
	protected void onDraw(Canvas c) {
		// What has really been shown: a late frame counts as one, so the light never jumps
		long now = SystemClock.uptimeMillis();
		if (last != 0) shown += Math.min(34, now - last);
		last = now;
		boolean moves = ValueAnimator.areAnimatorsEnabled();
		float leave = Math.max(0f, Math.min(1f, (shown - LEAST) / (float) LEAVE));
		under.setAlpha(leave);
		if (leave >= 1f) {
			post(() -> {
				if (getParent() instanceof android.view.ViewGroup p) p.removeView(this);
			});
			return;
		}

		float w = Math.min(132 * dp, Math.min(getWidth(), getHeight()) * 0.42f);
		float h = w * logo.getHeight() / logo.getWidth();
		float t = (shown % ROUND) / (float) ROUND;
		int layer = c.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * (1 - leave)));
		c.translate(getWidth() / 2f, getHeight() / 2f);
		if (moves) {
			float s = (1 + 0.18f * leave * leave) * (1 + 0.02f * (float) Math.sin(t * 2 * Math.PI));
			c.scale(s, s);
			orbit(c, w, t, false);
		}
		rect.set(-w / 2, -h / 2, w / 2, h / 2);
		int letters = c.saveLayer(rect, null);
		c.drawBitmap(logo, null, rect, logoPaint);
		if (moves) {
			float k = Math.min(1f, t / 0.55f);
			float x = (-1.8f + 3.6f * k * k * (3 - 2 * k)) * w / 2;
			shine.setShader(new LinearGradient(x - 0.55f * w / 2, -0.4f * h / 2, x + 0.55f * w / 2,
					0.4f * h / 2, new int[]{0x00FFFFFF, 0xD9FFFFFF, 0x00FFFFFF}, null,
					Shader.TileMode.CLAMP));
			c.drawRect(rect, shine);
		}
		c.restoreToCount(letters);
		if (moves) orbit(c, w, t, true);
		c.restoreToCount(layer);
		postInvalidateOnAnimation();
	}

	/** The light on its tilted path: behind the logo on the far half, before it on the near one. */
	private void orbit(Canvas c, float w, float t, boolean front) {
		float a = w * 0.86f;
		float b = w * 0.3f;
		c.save();
		c.rotate((float) Math.toDegrees(-0.32));
		for (int i = TAIL; i >= 0; i--) {
			double angle = t * 2 * Math.PI - i * 0.03;
			float sin = (float) Math.sin(angle);
			if ((sin >= 0) != front) continue;
			float near = (sin + 1) / 2;
			float fade = 1 - i / (float) TAIL;
			float x = a * (float) Math.cos(angle);
			float y = b * sin;
			if (i == 0) {
				glow.setColor(0x59FFFFFF);
				c.drawCircle(x, y, (9 + 3 * near) * dp, glow);
			}
			light.setColor((Math.round(255 * 0.75f * fade * fade * (0.45f + 0.55f * near)) << 24) | 0xFFFFFF);
			c.drawCircle(x, y, (0.5f + 2.2f * fade) * (0.75f + 0.45f * near) * dp, light);
		}
		c.restore();
	}
}
