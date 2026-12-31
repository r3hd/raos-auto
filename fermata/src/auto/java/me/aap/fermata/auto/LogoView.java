package me.aap.fermata.auto;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

import me.aap.fermata.R;

/**
 * The approved logo, unchanged while it rests. Every few seconds its blue triangle turns once about
 * its upright and gives a soft light. Still where the person has turned animations off.
 */
final class LogoView extends View {
	private static final long REST = 7000;
	private static final long TURN = 2400;
	private static Parts parts;
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
	private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF at = new RectF();
	private final Runnable turn = this::turn;
	private ValueAnimator animator;
	private float progress;

	LogoView(Context ctx) {
		super(ctx);
		if (parts == null) parts = Parts.cut(ctx);
	}

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		postDelayed(turn, REST / 2);
	}

	@Override
	protected void onDetachedFromWindow() {
		removeCallbacks(turn);
		if (animator != null) animator.cancel();
		animator = null;
		progress = 0;
		super.onDetachedFromWindow();
	}

	private void turn() {
		postDelayed(turn, REST + TURN);
		if ((parts.triangle == null) || !isShown() || !ValueAnimator.areAnimatorsEnabled()) return;
		animator = ValueAnimator.ofFloat(0f, 1f).setDuration(TURN);
		animator.setInterpolator(new AccelerateDecelerateInterpolator());
		animator.addUpdateListener(a -> {
			progress = (float) a.getAnimatedValue();
			invalidate();
		});
		animator.start();
	}

	@Override
	protected void onDraw(@NonNull Canvas c) {
		var logo = parts.logo;
		float s = Math.min((float) getWidth() / logo.getWidth(), (float) getHeight() / logo.getHeight());
		float left = (getWidth() - logo.getWidth() * s) / 2;
		float top = (getHeight() - logo.getHeight() * s) / 2;
		c.save();
		c.translate(left, top);
		c.scale(s, s);

		if ((parts.triangle == null) || (progress <= 0f) || (progress >= 1f)) {
			c.drawBitmap(logo, 0, 0, paint);
			c.restore();
			return;
		}

		var box = parts.box;
		float cx = box.exactCenterX();
		// The light stands where the triangle's weight is, below its middle
		float cy = box.top + box.height() * 0.62f;
		float glow = (float) Math.sin(progress * Math.PI);
		// Not past the picture's own top, where it would be cut off in a line
		float r = Math.min(box.height() * 1.7f, cy);
		light.setShader(new RadialGradient(cx, cy, r,
				new int[]{Color.argb((int) (150 * glow), 70, 120, 255),
						Color.argb((int) (50 * glow), 50, 95, 255), 0x00325FFF},
				new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
		c.drawCircle(cx, cy, r, light);
		c.drawBitmap(parts.rest, 0, 0, paint);

		// Turning about its upright, seen from the front, is getting narrower and wider again
		float w = Math.max(0.03f, Math.abs((float) Math.cos(progress * 2 * Math.PI)));
		at.set(cx - box.width() * w / 2, box.top, cx + box.width() * w / 2, box.bottom);
		c.drawBitmap(parts.triangle, null, at, paint);
		c.restore();
	}

	/** The logo's own picture, its triangle, and the rest without it. */
	private static final class Parts {
		final Bitmap logo;
		Bitmap rest;
		Bitmap triangle;
		final Rect box = new Rect();

		private Parts(Bitmap logo) {
			this.logo = logo;
		}

		static Parts cut(Context ctx) {
			var logo = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.raos_logo);
			var p = new Parts(logo);
			int w = logo.getWidth(), h = logo.getHeight();
			var px = new int[w * h];
			logo.getPixels(px, 0, w, 0, 0, w, h);
			// The largest plain blue shape: the letters have small blue reflections of their own
			var seen = new boolean[px.length];
			var in = new boolean[px.length];
			int most = 0;
			for (int i = 0; i < px.length; i++) {
				if (seen[i] || !isBlue(px[i])) continue;
				var shape = shape(px, w, h, i, seen);
				if (shape.size() <= most) continue;
				most = shape.size();
				in = new boolean[px.length];
				p.box.set(w, h, 0, 0);
				for (int n : shape) {
					in[n] = true;
					int x = n % w, y = n / w;
					p.box.set(Math.min(p.box.left, x), Math.min(p.box.top, y),
							Math.max(p.box.right, x + 1), Math.max(p.box.bottom, y + 1));
				}
			}
			if (most == 0) return p;
			// A logo in one piece: nothing can turn in it
			if (p.box.width() > w / 3) return p;

			var blue = new int[px.length];
			p.box.inset(-2, -2);
			if (!p.box.intersect(0, 0, w, h)) return p;
			for (int i = 0; i < px.length; i++) {
				// With the soft edge of the triangle, a little outside the plain blue
				if (!in[i] && !isEdge(p.box, i % w, i / w)) continue;
				blue[i] = px[i];
				px[i] = 0;
			}
			p.rest = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
			var b = Bitmap.createBitmap(blue, w, h, Bitmap.Config.ARGB_8888);
			p.triangle = Bitmap.createBitmap(b, p.box.left, p.box.top, p.box.width(), p.box.height());
			return p;
		}

		private static List<Integer> shape(int[] px, int w, int h, int first, boolean[] seen) {
			var shape = new ArrayList<Integer>();
			seen[first] = true;
			shape.add(first);
			for (int k = 0; k < shape.size(); k++) {
				int x = shape.get(k) % w, y = shape.get(k) / w;
				for (int ny = Math.max(0, y - 1); ny <= Math.min(h - 1, y + 1); ny++) {
					for (int nx = Math.max(0, x - 1); nx <= Math.min(w - 1, x + 1); nx++) {
						int n = ny * w + nx;
						if (seen[n] || !isBlue(px[n])) continue;
						seen[n] = true;
						shape.add(n);
					}
				}
			}
			return shape;
		}

		private static boolean isEdge(Rect box, int x, int y) {
			if (!box.contains(x, y)) return false;
			float half = box.width() / 2f * (y + 1 - box.top) / box.height();
			return Math.abs(x + 0.5f - box.exactCenterX()) <= half;
		}

		private static boolean isBlue(int c) {
			return (Color.alpha(c) > 200) && (Color.blue(c) > 180) && (Color.red(c) < 70);
		}
	}
}
