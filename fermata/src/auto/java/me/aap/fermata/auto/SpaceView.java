package me.aap.fermata.auto;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import me.aap.fermata.R;

/**
 * RaOS's space, as in the RaOS app (its lib/widgets/space.dart, whose numbers these are): the night
 * picture of the Earth drifting slowly, two layers of stars passing over its sky, the nearer one
 * twinkling, and a shooting star now and then. It stands still when the phone's animations are off,
 * and draws nothing while it is not seen.
 */
final class SpaceView extends View {
	private static final int NIGHT = 0xFF01020A;
	/** From the top, from the left, period, delay, angle. */
	private static final float[][] METEORS =
			{{0.10f, 0.12f, 9f, 1.6f, 200f}, {0.05f, 0.52f, 14f, 6f, 205f}, {0.18f, 0.70f, 19f, 11f, 196f}};
	private static final long START = SystemClock.uptimeMillis();

	private final Paint earthPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
	private final Paint farPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
	private final Paint nearPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
	private final Paint fadePaint = new Paint();
	private final Paint filmPaint = new Paint();
	private final Paint meteorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Matrix matrix = new Matrix();
	private final RectF rect = new RectF();
	private final float tile;
	private Bitmap earth;
	private int earthId;
	private final BitmapShader far;
	private final BitmapShader near;
	private final int starSize;
	private final Runnable next = this::invalidate;

	SpaceView(Context ctx) {
		super(ctx);
		setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
		tile = 1024 * getResources().getDisplayMetrics().density;
		var f = load(R.drawable.raos_stars_far);
		var n = load(R.drawable.raos_stars_near);
		starSize = f.getWidth();
		far = new BitmapShader(f, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
		near = new BitmapShader(n, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
		farPaint.setShader(far);
		nearPaint.setShader(near);
		// CSS saturate(1.12) brightness(1.05)
		var m = new ColorMatrix();
		m.setSaturation(1.12f);
		var b = new ColorMatrix();
		b.setScale(1.05f, 1.05f, 1.05f, 1f);
		m.postConcat(b);
		earthPaint.setColorFilter(new ColorMatrixColorFilter(m));
		fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
	}

	private Bitmap load(int id) {
		var o = new BitmapFactory.Options();
		o.inScaled = false;
		return BitmapFactory.decodeResource(getResources(), id, o);
	}

	@Override
	protected void onSizeChanged(int w, int h, int oldW, int oldH) {
		super.onSizeChanged(w, h, oldW, oldH);
		if ((w == 0) || (h == 0)) return;
		int id = w > h * 0.8f ? R.drawable.raos_space : R.drawable.raos_space_tall;
		if (id != earthId) {
			earth = load(id);
			earthId = id;
		}
		fadePaint.setShader(new LinearGradient(0, 0, 0, h * 0.68f,
				new int[]{0xFF000000, 0xFF000000, 0}, new float[]{0f, 0.45f / 0.68f, 1f},
				Shader.TileMode.CLAMP));
		filmPaint.setShader(new LinearGradient(0, 0, 0, h, 0x1401020A, 0x4701020A,
				Shader.TileMode.CLAMP));
	}

	@Override
	protected void onDraw(Canvas c) {
		int w = getWidth();
		int h = getHeight();
		c.drawColor(NIGHT);
		if (earth == null) return;
		boolean still = !ValueAnimator.areAnimatorsEnabled();
		float t = still ? 0f : (SystemClock.uptimeMillis() - START) / 1000f;

		// The picture, there and back in seventy seconds
		float k = ease((t % 70f) / 35f);
		float scale = still ? 1f : 1.04f + 0.05f * k;
		float cover = Math.max((float) w / earth.getWidth(), (float) h / earth.getHeight());
		c.save();
		c.translate(w / 2f, h);
		c.scale(scale, scale);
		c.translate(-w * 0.012f * k, -h * 0.006f * k);
		float ew = earth.getWidth() * cover;
		rect.set(-ew / 2f, -earth.getHeight() * cover, ew / 2f, 0);
		c.drawBitmap(earth, null, rect, earthPaint);
		c.restore();

		// The stars, only in the sky: gone before the Earth's edge
		float sky = h * 0.68f;
		int layer = c.saveLayer(0, 0, w, sky, null);
		stars(c, far, farPaint, t / 150f, 0.8f, w, sky);
		stars(c, near, nearPaint, t / 75f, still ? 1f : 0.55f + 0.45f * ease((t / 4.5f) % 2f), w, sky);
		boolean shooting = !still && shoot(c, t, w, h);
		c.drawRect(0, 0, w, sky, fadePaint);
		c.restoreToCount(layer);
		c.drawRect(0, 0, w, h, filmPaint);

		// Thirty drawings a second are enough for the drift; a shooting star gets sixty
		removeCallbacks(next);
		if (!still && isShown()) postDelayed(next, shooting ? 16 : 33);
	}

	@Override
	public void onVisibilityAggregated(boolean visible) {
		super.onVisibilityAggregated(visible);
		removeCallbacks(next);
		if (visible) invalidate();
	}

	@Override
	protected void onDetachedFromWindow() {
		removeCallbacks(next);
		super.onDetachedFromWindow();
	}

	/** A value going 0 → 2, as 0 → 1 → 0, eased in and out. */
	private static float ease(float half) {
		float x = half <= 1f ? half : 2f - half;
		return x * x * (3f - 2f * x);
	}

	private void stars(Canvas c, BitmapShader s, Paint p, float turns, float opacity, float w,
										 float sky) {
		float by = -tile * (turns % 1f);
		matrix.setScale(tile / starSize, tile / starSize);
		matrix.postTranslate(by, by);
		s.setLocalMatrix(matrix);
		p.setAlpha(Math.round(opacity * 255));
		c.drawRect(0, 0, w, sky, p);
	}

	private boolean shoot(Canvas c, float t, int w, int h) {
		boolean any = false;
		float dp = getResources().getDisplayMetrics().density;
		for (var m : METEORS) {
			if (t < m[3]) continue;
			float p = ((t - m[3]) % m[2]) / m[2];
			if (p >= 0.07f) continue;
			any = true;
			float go = p / 0.07f;
			float opacity = p < 0.015f ? p / 0.015f : (0.07f - p) / 0.055f;
			c.save();
			c.translate(w * m[1] * 0.6f - 40 * dp, h * m[0]);
			c.rotate(m[4] - 180f);
			c.translate(420 * dp * go, 0);
			c.scale(0.3f + 0.7f * go, 1f);
			int head = (Math.round(0xF2 * opacity) << 24) | 0xDCE8FF;
			meteorPaint.setShader(new LinearGradient(-160 * dp, 0, 0, 0, 0x00BED7FF, head,
					Shader.TileMode.CLAMP));
			c.drawRoundRect(-160 * dp, -0.75f * dp, 0, 0.75f * dp, dp, dp, meteorPaint);
			c.restore();
		}
		return any;
	}
}
