package ro.meteoalarm.android;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import ro.meteoalarm.android.core.Gfx;

/** Gfx on an Android Canvas that is already scaled to canvas units. */
final class AndroidGfx implements Gfx {
	private final AssetManager assets;
	private final Typeface reg, bold;
	private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG),
			stroke = new Paint(Paint.ANTI_ALIAS_FLAG), bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
	private final Map<String, Bitmap> bitmaps = new HashMap<String, Bitmap>();
	private final RectF rf = new RectF();
	private final Rect src = new Rect();
	Canvas c;

	AndroidGfx(AssetManager assets) {
		this.assets = assets;
		reg = Typeface.createFromAsset(assets, "fonts/LiberationSans-Regular.ttf");
		bold = Typeface.createFromAsset(assets, "fonts/LiberationSans-Bold.ttf");
		fill.setStyle(Paint.Style.FILL);
		stroke.setStyle(Paint.Style.STROKE);
		stroke.setStrokeCap(Paint.Cap.BUTT);
	}

	public void rect(float x, float y, float w, float h, int color) {
		fill.setColor(color);
		c.drawRect(x, y, x + w, y + h, fill);
	}

	public void roundRect(float x, float y, float w, float h, float r, int color) {
		fill.setColor(color);
		rf.set(x, y, x + w, y + h);
		c.drawRoundRect(rf, r, r, fill);
	}

	private Paint font(boolean b, float px) {
		text.setTypeface(b ? bold : reg);
		text.setTextSize(px / 1.1172f);
		return text;
	}

	public void text(boolean b, float px, float top, float left, String s, int color) {
		Paint p = font(b, px);
		p.setColor(color);
		c.drawText(s, left, top + px * 0.81f, p);
	}

	public float width(boolean b, float px, String s) {
		return font(b, px).measureText(s);
	}

	public void icon(String asset, float x, float y, float w, float h, int color) {
		Bitmap b = load(asset);
		if (b == null) return;
		src.set(0, 0, b.getWidth(), b.getHeight());
		rf.set(x, y, x + w, y + h);
		bmp.setColor(color);
		c.drawBitmap(b, src, rf, bmp);
	}

	public void sprite(String asset, int sx, int sy, int sw, int sh, float x, float y, float w, float h, int color, float alpha, float rot, float px, float py) {
		Bitmap b = load(asset);
		if (b == null || alpha <= 0) return;
		src.set(sx, sy, sx + sw, sy + sh);
		rf.set(x, y, x + w, y + h);
		bmp.setColor(color);
		bmp.setAlpha(Math.round((color >>> 24) * Math.min(1, alpha)));
		if (rot != 0) {
			c.save();
			c.rotate(rot, px, py);
		}
		c.drawBitmap(b, src, rf, bmp);
		if (rot != 0) c.restore();
	}

	/** v5.10: a colour picture (the Lucioase icons), kept as it is (no mask). */
	private final java.util.HashMap<String, Bitmap> images = new java.util.HashMap<String, Bitmap>();
	private final Paint img = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

	/** v2.170: pictures the app makes while it runs ("live:…", the weather map), not cached here. */
	static final Map<String, Bitmap> live = new HashMap<String, Bitmap>();

	public void image(String asset, int sx, int sy, int sw, int sh, float x, float y, float w, float h, float alpha) {
		Bitmap b = asset.startsWith("live:") ? live.get(asset) : images.get(asset);
		if (b == null && asset.startsWith("live:")) return;
		if (b == null) {
			try {
				InputStream in = assets.open(asset);
				b = BitmapFactory.decodeStream(in);
				in.close();
			} catch (Exception e) {
				return;
			}
			if (b == null) return;
			images.put(asset, b);
		}
		src.set(sx, sy, sx + sw, sy + sh);
		rf.set(x, y, x + w, y + h);
		img.setAlpha(Math.round(255 * Math.max(0, Math.min(1, alpha))));
		c.drawBitmap(b, src, rf, img);
	}

	private Bitmap load(String asset) {
		Bitmap b = bitmaps.get(asset);
		if (b == null) {
			try {
				InputStream in = assets.open(asset);
				b = mask(BitmapFactory.decodeStream(in));
				in.close();
			} catch (Exception e) {
				return null;
			}
			bitmaps.put(asset, b);
		}
		return b;
	}

	/** Alpha mask of a black-on-white image: dark pixels opaque, white transparent. */
	private static Bitmap mask(Bitmap src) {
		int w = src.getWidth(), h = src.getHeight();
		int[] px = new int[w * h];
		src.getPixels(px, 0, w, 0, 0, w, h);
		for (int k = 0; k < px.length; k++) {
			int p = px[k];
			int lum = (((p >> 16) & 255) * 299 + ((p >> 8) & 255) * 587 + (p & 255) * 114) / 1000;
			int a = (255 - lum) * (p >>> 24) / 255;
			px[k] = a << 24;
		}
		Bitmap m = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		m.setPixels(px, 0, w, 0, 0, w, h);
		return m.extractAlpha();
	}

	public void arc(float cx, float cy, float r, float start, float sweep, float width, int color) {
		stroke.setColor(color);
		stroke.setStrokeWidth(width);
		rf.set(cx - r, cy - r, cx + r, cy + r);
		c.drawArc(rf, start, sweep, false, stroke);
	}

	public void poly(float[] xy, int color) {
		Path p = new Path();
		p.moveTo(xy[0], xy[1]);
		for (int k = 2; k < xy.length; k += 2) p.lineTo(xy[k], xy[k + 1]);
		p.close();
		fill.setColor(color);
		c.drawPath(p, fill);
	}

	/** v5.30: the blurred copy of the page (WeatherView) and where it lies, in canvas units. */
	Bitmap frostBmp;
	final RectF frostDst = new RectF();
	private final Paint frostPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

	public void frost(float[] xy, int tint, int edge) {
		Path p = new Path();
		p.moveTo(xy[0], xy[1]);
		for (int k = 2; k < xy.length; k += 2) p.lineTo(xy[k], xy[k + 1]);
		p.close();
		if (frostBmp != null && !frostBmp.isRecycled()) {
			c.save();
			c.clipPath(p);
			c.drawBitmap(frostBmp, null, frostDst, frostPaint);
			c.restore();
		}
		fill.setColor(tint);
		c.drawPath(p, fill);
		stroke.setColor(edge);
		stroke.setStrokeWidth(1.5f);
		c.drawPath(p, stroke);
	}

	public void clip(float x, float y, float w, float h) {
		c.save();
		c.clipRect(x, y, x + w, y + h);
	}

	public void unclip() {
		c.restore();
	}


	public void layerBegin(float x, float y, float w, float h) {
		c.saveLayer(x, y, x + w, y + h, null);
	}

	public void layerFade(float x, float y, float w, float h, boolean horizontal, float len, boolean start, boolean end) {
		Paint mask = new Paint();
		mask.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT));
		float l = Math.max(1, len);
		if (start) {
			float x2 = horizontal ? x + l : x, y2 = horizontal ? y : y + l;
			mask.setShader(new android.graphics.LinearGradient(x, y, x2, y2, 0xFF000000, 0x00000000, android.graphics.Shader.TileMode.CLAMP));
			if (horizontal) c.drawRect(x - 2, y - 2, x + l, y + h + 2, mask);
			else c.drawRect(x - 2, y - 2, x + w + 2, y + l, mask);
		}
		if (end) {
			float x1 = horizontal ? x + w : x, y1 = horizontal ? y : y + h, x2 = horizontal ? x + w - l : x, y2 = horizontal ? y : y + h - l;
			mask.setShader(new android.graphics.LinearGradient(x1, y1, x2, y2, 0xFF000000, 0x00000000, android.graphics.Shader.TileMode.CLAMP));
			if (horizontal) c.drawRect(x + w - l, y - 2, x + w + 2, y + h + 2, mask);
			else c.drawRect(x - 2, y + h - l, x + w + 2, y + h + 2, mask);
		}
		c.restore();
	}
}
