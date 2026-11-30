package ro.meteoalarm.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import ro.meteoalarm.android.core.Weather;

/**
 * v2.240 (Viorel 2026-11-30, inventar §11): a still decoration on the widget's glass background, by
 * the weather now: snow on the edge, icicles in freezing rain, fog, frost, rain, storm, wind, heat
 * or sun. Drawn again only when the widget is (no animation: battery, RemoteViews, and the app's rule
 * of a single "wow" effect, the animated icons). Faint white shapes, so the text stays readable.
 */
final class Decor {
	static final int NONE = 0, SUN = 1, FROST = 2, WIND = 3, HEAT = 4, FOG = 5, RAIN = 6, SNOW = 7, ICE = 8, STORM = 9;

	private Decor() {}

	/** Which decoration the weather W calls for (the strongest one wins). */
	static int kind(Weather w) {
		int c = w.code;
		if (c >= 95) return STORM;
		boolean wet = c >= 51 && c <= 67 || c >= 80 && c <= 82;
		if (c == 56 || c == 57 || c == 66 || c == 67 || wet && w.temp <= 0) return ICE;
		if (c >= 71 && c <= 77 || c == 85 || c == 86) return SNOW;
		if (wet) return RAIN;
		if (c == 45 || c == 48) return FOG;
		if (w.temp >= 33) return HEAT;
		if (!Double.isNaN(w.wind) && w.wind >= 40) return WIND;
		if (w.temp <= 1 && c <= 3) return FROST;
		if (c <= 1 && w.isDay) return SUN;
		return NONE;
	}

	/** A repeatable "random" number 0..1 (the same picture at every redraw). */
	private static float rnd(int i) {
		int x = i * 374761393 + 668265263;
		x = (x ^ (x >>> 13)) * 1274126177;
		return ((x ^ (x >>> 16)) & 0xFFFF) / 65535f;
	}

	private static int white(float a, int bgA) {
		return Math.round(Math.max(0, Math.min(1, a)) * 255 * Math.max(0.55f, bgA / 255f)) << 24 | 0xFFFFFF;
	}

	/** Draws decoration K in the box X, Y, W, H (pixels); D = density; BGA = the background's alpha (0–255). */
	static void draw(Canvas c, int k, float x, float y, float w, float h, float d, int bgA) {
		if (k == NONE || w <= 0 || h <= 0) return;
		Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		p.setStrokeCap(Paint.Cap.ROUND);
		p.setStrokeJoin(Paint.Join.ROUND);
		c.save();
		c.translate(x, y);
		switch (k) {
		case SNOW: {
			// a soft cap of snow along the top edge, and a few flakes
			Path cap = new Path();
			float base = h * 0.075f;
			cap.moveTo(0, 0);
			cap.lineTo(0, base);
			int n = Math.max(4, Math.round(w / (34 * d)));
			for (int i = 0; i < n; i++) {
				float x0 = w * i / n, x1 = w * (i + 1) / n, bump = base * (0.45f + 0.5f * rnd(i + 3));
				cap.quadTo((x0 + x1) / 2, base + bump, x1, base + (i % 2 == 0 ? 0 : bump * 0.2f));
			}
			cap.lineTo(w, 0);
			cap.close();
			p.setStyle(Paint.Style.FILL);
			p.setColor(white(0.55f, bgA));
			c.drawPath(cap, p);
			p.setColor(white(0.35f, bgA));
			for (int i = 0; i < 14; i++) c.drawCircle(w * rnd(i * 7 + 1), h * (0.3f + 0.68f * rnd(i * 7 + 2)), (1.3f + 1.6f * rnd(i * 7 + 3)) * d, p);
			break;
		}
		case ICE: {
			// icicles hanging from a thin band of ice
			p.setStyle(Paint.Style.FILL);
			p.setColor(white(0.5f, bgA));
			c.drawRect(0, 0, w, h * 0.03f + 2 * d, p);
			p.setColor(white(0.4f, bgA));
			float step = 22 * d;
			for (int i = 0; i * step < w; i++) {
				float cx = i * step + step * 0.5f + (rnd(i + 11) - 0.5f) * step * 0.4f, hw = (3 + 3 * rnd(i + 21)) * d, len = h * (0.07f + 0.16f * rnd(i + 31));
				Path t = new Path();
				t.moveTo(cx - hw, 0);
				t.lineTo(cx + hw, 0);
				t.lineTo(cx, h * 0.03f + len);
				t.close();
				c.drawPath(t, p);
			}
			break;
		}
		case FOG: {
			p.setStyle(Paint.Style.FILL);
			p.setMaskFilter(new android.graphics.BlurMaskFilter(10 * d, android.graphics.BlurMaskFilter.Blur.NORMAL));
			float[] ys = { 0.32f, 0.58f, 0.84f };
			for (int i = 0; i < 3; i++) {
				p.setColor(white(0.16f + 0.05f * i, bgA));
				float l = w * (i == 1 ? 0.2f : -0.05f), r = w * (i == 1 ? 1.1f : 0.85f), t = h * ys[i];
				c.drawRoundRect(new android.graphics.RectF(l, t - 7 * d, r, t + 7 * d), 7 * d, 7 * d, p);
			}
			p.setMaskFilter(null);
			break;
		}
		case FROST: {
			// small ice crystals in two corners
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(1.1f * d);
			p.setColor(white(0.4f, bgA));
			for (int i = 0; i < 12; i++) {
				boolean tl = i % 2 == 0;
				float rx = rnd(i * 5 + 1) * 0.22f, ry = rnd(i * 5 + 2) * 0.35f;
				float cx = tl ? w * rx : w * (1 - rx), cy = tl ? h * ry : h * (1 - ry), r = (3 + 6 * rnd(i * 5 + 3)) * d;
				for (int a = 0; a < 6; a++) {
					double t = Math.PI / 3 * a + rnd(i) * 0.5;
					float ex = cx + (float) Math.cos(t) * r, ey = cy + (float) Math.sin(t) * r;
					c.drawLine(cx, cy, ex, ey, p);
					float bx = cx + (float) Math.cos(t) * r * 0.6f, by = cy + (float) Math.sin(t) * r * 0.6f;
					c.drawLine(bx, by, bx + (float) Math.cos(t + 0.7) * r * 0.3f, by + (float) Math.sin(t + 0.7) * r * 0.3f, p);
				}
			}
			break;
		}
		case STORM:
		case RAIN: {
			// slanted streaks
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(1.4f * d);
			p.setColor(white(k == STORM ? 0.2f : 0.24f, bgA));
			float gx = 26 * d, gy = 30 * d, len = 12 * d;
			int i = 0;
			for (float yy = -gy / 2; yy < h; yy += gy)
				for (float xx = 0; xx < w + gx; xx += gx, i++) {
					float ox = xx + (rnd(i) - 0.5f) * gx * 0.6f + (yy / gy % 2) * gx / 2, oy = yy + rnd(i + 99) * gy * 0.5f;
					c.drawLine(ox, oy, ox - len * 0.3f, oy + len, p);
				}
			if (k == STORM) {
				// a lightning bolt in the corner
				float s = h * 0.42f, bx = w - s * 0.75f, by = h * 0.06f;
				Path b = new Path();
				b.moveTo(bx + s * 0.30f, by);
				b.lineTo(bx + s * 0.05f, by + s * 0.52f);
				b.lineTo(bx + s * 0.24f, by + s * 0.52f);
				b.lineTo(bx + s * 0.08f, by + s);
				b.lineTo(bx + s * 0.48f, by + s * 0.38f);
				b.lineTo(bx + s * 0.29f, by + s * 0.38f);
				b.lineTo(bx + s * 0.46f, by);
				b.close();
				p.setStyle(Paint.Style.FILL);
				p.setColor(Math.round(0.42f * Math.max(0.55f, bgA / 255f) * 255) << 24 | 0xFFF3B0);
				c.drawPath(b, p);
			}
			break;
		}
		case WIND: {
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(2 * d);
			p.setColor(white(0.28f, bgA));
			float[] ys = { 0.3f, 0.52f, 0.74f };
			for (int i = 0; i < 3; i++) {
				float yy = h * ys[i], l = w * (0.08f + 0.1f * i), r = w * (0.72f + 0.08f * (2 - i)), cr = 7 * d;
				Path g = new Path();
				g.moveTo(l, yy);
				g.cubicTo(l + (r - l) * 0.35f, yy - 6 * d, l + (r - l) * 0.65f, yy + 6 * d, r, yy);
				g.addArc(new android.graphics.RectF(r - cr, yy - 2 * cr, r + cr, yy), 90, -250);
				c.drawPath(g, p);
			}
			break;
		}
		case HEAT: {
			p.setStyle(Paint.Style.FILL);
			p.setShader(new RadialGradient(w * 0.5f, h * 1.1f, Math.max(w, h) * 0.75f, Math.round(0.32f * Math.max(0.55f, bgA / 255f) * 255) << 24 | 0xFF8A3D, 0x00FF8A3D, Shader.TileMode.CLAMP));
			c.drawRect(0, 0, w, h, p);
			p.setShader(null);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(1.6f * d);
			p.setColor(white(0.22f, bgA));
			for (int i = 0; i < 3; i++) {
				float yy = h * (0.62f + 0.12f * i), amp = 3 * d, wl = 18 * d;
				Path g = new Path();
				g.moveTo(w * 0.1f, yy);
				for (float xx = w * 0.1f; xx < w * 0.9f; xx += wl) g.quadTo(xx + wl / 4, yy - amp, xx + wl / 2, yy);
				// the second half of each wave
				Path g2 = new Path();
				g2.moveTo(w * 0.1f + wl / 2, yy);
				for (float xx = w * 0.1f + wl / 2; xx < w * 0.9f; xx += wl) g2.quadTo(xx + wl / 4, yy + amp, xx + wl / 2, yy);
				c.drawPath(g, p);
				c.drawPath(g2, p);
			}
			break;
		}
		case SUN: {
			float cx = w * 0.92f, cy = h * 0.08f, rr = Math.max(w, h) * 0.6f;
			p.setStyle(Paint.Style.FILL);
			p.setShader(new RadialGradient(cx, cy, rr, Math.round(0.34f * Math.max(0.55f, bgA / 255f) * 255) << 24 | 0xFFD45C, 0x00FFD45C, Shader.TileMode.CLAMP));
			c.drawRect(0, 0, w, h, p);
			p.setShader(null);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(2 * d);
			p.setColor(white(0.22f, bgA));
			for (int i = 0; i < 6; i++) {
				double t = Math.PI * (0.55 + 0.09 * i);
				float r0 = h * 0.28f, r1 = h * (0.5f + 0.08f * (i % 2));
				c.drawLine(cx + (float) Math.cos(t) * r0, cy + (float) Math.sin(t) * r0, cx + (float) Math.cos(t) * r1, cy + (float) Math.sin(t) * r1, p);
			}
			break;
		}
		}
		c.restore();
	}
}
