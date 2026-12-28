package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ro.meteoalarm.android.core.Tr;

/**
 * v3.012 (Viorel 27.12): the "Terrain" layer of the parcel maps, over the satellite or the map:
 * the lower ground green and the higher orange, the lower places hatched, an arrow downhill and a
 * warning where water may stand. The relief is downloaded by itself for every parcel with corners;
 * without internet it waits and tries again.
 */
final class TerrainLayer {
	/** One parcel's terrain, ready to draw. */
	static final class Item {
		long id;
		String name;
		double[] poly;
		ParcelData3.Terrain t;
		Bitmap tint;
		/** v3.013: the smoothed heights, the lines of equal height (grid units) and their spacing (m). */
		float[] smooth;
		float[] lines;
		float[] soft;
		float range, step;
		/** v3.013: the parcel's outline drawn by the layer (the window's picture has no pin). */
		boolean outline;
		/** The lower places: {lat, lon, hectares}, the largest first. */
		final List<double[]> zones = new ArrayList<double[]>();
	}

	/** A warning drawn on the map (to be tapped). */
	static final class Hit {
		final Item item;
		final RectF box;

		Hit(Item item, RectF box) {
			this.item = item;
			this.box = box;
		}
	}

	private TerrainLayer() {
	}

	static boolean on(Context ctx) {
		return Fetcher.prefs(ctx).getBoolean("mapTerrain", false);
	}

	static void set(Context ctx, boolean on) {
		Fetcher.prefs(ctx).edit().putBoolean("mapTerrain", on).apply();
	}

	static int key(double[] corners) {
		return Arrays.hashCode(corners);
	}

	/** The items of the parcels that have their terrain saved. */
	static List<Item> items(Context ctx, List<Parcels.Parcel> parcels) {
		List<Item> out = new ArrayList<Item>();
		for (Parcels.Parcel p : parcels) {
			Item it = item(ctx, p.id, p.name, p.corners);
			if (it != null) out.add(it);
		}
		return out;
	}

	static Item item(Context ctx, long id, String name, double[] corners) {
		if (corners == null || corners.length < 6) return null;
		ParcelData3.Terrain t = ParcelData3.Terrain.load(ctx, id);
		if (t == null) return null;
		Item it = new Item();
		it.id = id;
		it.name = name;
		it.poly = corners;
		it.t = t;
		float mn = 1e9f, mx = -1e9f;
		for (int i = 0; i < t.z.length; i++)
			if (t.inside[i]) {
				mn = Math.min(mn, t.z[i]);
				mx = Math.max(mx, t.z[i]);
			}
		if (mx < mn) mn = mx = 0;
		float span = Math.max(1f, mx - mn);
		int[] px = new int[t.w * t.h];
		for (int i = 0; i < px.length; i++) px[i] = 0x96000000 | ramp(Math.max(0, Math.min(1, (t.z[i] - mn) / span)));
		it.tint = Bitmap.createBitmap(px, t.w, t.h, Bitmap.Config.ARGB_8888);
		it.range = mx - mn;
		it.step = step(it.range);
		it.smooth = smooth(t.z, t.w, t.h);
		it.lines = lines(it.smooth, t.w, t.h, it.step);
		float[] mask = new float[t.w * t.h];
		for (int i = 0; i < mask.length; i++) mask[i] = t.low[i] ? 1 : 0;
		it.soft = smooth(mask, t.w, t.h);
		zones(it);
		return it;
	}

	/** v3.013: green low, yellow in the middle, orange high (E from 0 to 1), as RGB. */
	static int ramp(float e) {
		int[] a = e < 0.5f ? new int[] { 46, 139, 87 } : new int[] { 236, 214, 80 };
		int[] b = e < 0.5f ? new int[] { 236, 214, 80 } : new int[] { 222, 110, 40 };
		float f = e < 0.5f ? e * 2 : (e - 0.5f) * 2;
		return Math.round(a[0] + (b[0] - a[0]) * f) << 16 | Math.round(a[1] + (b[1] - a[1]) * f) << 8 | Math.round(a[2] + (b[2] - a[2]) * f);
	}

	/** The metres between two lines of equal height, for a parcel with RANGE metres of difference. */
	static float step(float range) {
		return range < 2 ? 0.5f : range < 10 ? 1 : range < 25 ? 2 : range < 60 ? 5 : 10;
	}

	private static float[] smooth(float[] z, int w, int h) {
		float[] out = z.clone();
		for (int pass = 0; pass < 2; pass++) {
			float[] in = out.clone();
			for (int y = 0; y < h; y++)
				for (int x = 0; x < w; x++) {
					float sum = 0;
					for (int j = -1; j <= 1; j++)
						for (int i = -1; i <= 1; i++) sum += in[Math.max(0, Math.min(h - 1, y + j)) * w + Math.max(0, Math.min(w - 1, x + i))];
					out[y * w + x] = sum / 9;
				}
		}
		return out;
	}

	/** The lines of equal height as segments x1, y1, x2, y2 in cell units (marching squares). */
	private static float[] lines(float[] z, int w, int h, float step) {
		List<float[]> out = new ArrayList<float[]>();
		for (int y = 0; y < h - 1; y++)
			for (int x = 0; x < w - 1; x++) {
				float[] v = { z[y * w + x], z[y * w + x + 1], z[(y + 1) * w + x + 1], z[(y + 1) * w + x] };
				float lo = Math.min(Math.min(v[0], v[1]), Math.min(v[2], v[3])), hi = Math.max(Math.max(v[0], v[1]), Math.max(v[2], v[3]));
				float[][] c = { { x + 0.5f, y + 0.5f }, { x + 1.5f, y + 0.5f }, { x + 1.5f, y + 1.5f }, { x + 0.5f, y + 1.5f } };
				for (double l = Math.floor(lo / step + 1) * step; l <= hi; l += step) {
					float[] pt = new float[8];
					int n = 0;
					for (int k = 0; k < 4; k++) {
						int j = (k + 1) % 4;
						if ((v[k] < l) != (v[j] < l)) {
							float f = (float) ((l - v[k]) / (v[j] - v[k]));
							pt[n++] = c[k][0] + (c[j][0] - c[k][0]) * f;
							pt[n++] = c[k][1] + (c[j][1] - c[k][1]) * f;
						}
					}
					for (int k = 0; k + 3 < n; k += 4) out.add(new float[] { pt[k], pt[k + 1], pt[k + 2], pt[k + 3] });
				}
			}
		float[] all = new float[out.size() * 4];
		for (int i = 0; i < out.size(); i++) System.arraycopy(out.get(i), 0, all, i * 4, 4);
		return all;
	}

	private static void zones(Item it) {
		ParcelData3.Terrain t = it.t;
		boolean[] seen = new boolean[t.w * t.h];
		for (int i = 0; i < seen.length; i++) {
			if (!t.low[i] || seen[i]) continue;
			List<Integer> q = new ArrayList<Integer>();
			q.add(i);
			seen[i] = true;
			double sx = 0, sy = 0;
			for (int qi = 0; qi < q.size(); qi++) {
				int u = q.get(qi), ux = u % t.w, uy = u / t.w;
				sx += ux + 0.5;
				sy += uy + 0.5;
				int[][] nb = { { ux + 1, uy }, { ux - 1, uy }, { ux, uy + 1 }, { ux, uy - 1 } };
				for (int[] b : nb) {
					if (b[0] < 0 || b[1] < 0 || b[0] >= t.w || b[1] >= t.h) continue;
					int v = b[1] * t.w + b[0];
					if (t.low[v] && !seen[v]) {
						seen[v] = true;
						q.add(v);
					}
				}
			}
			int n = q.size();
			it.zones.add(new double[] { t.lat0 - sy / n * t.dLat, t.lon0 + sx / n * t.dLon, n * t.cellM * t.cellM / 10000 });
		}
		java.util.Collections.sort(it.zones, new java.util.Comparator<double[]>() {
			public int compare(double[] a, double[] b) {
				return Double.compare(b[2], a[2]);
			}
		});
	}

	/** The map's projection, as MapView gives it. */
	interface Proj {
		float[] pixelOf(double lat, double lon);
	}

	static void draw(Canvas c, Item it, Proj m, float dp, Paint paint) {
		ParcelData3.Terrain t = it.t;
		Path poly = new Path();
		RectF box = new RectF(1e9f, 1e9f, -1e9f, -1e9f);
		for (int k = 0; k < it.poly.length / 2; k++) {
			float[] q = m.pixelOf(it.poly[2 * k], it.poly[2 * k + 1]);
			if (k == 0) poly.moveTo(q[0], q[1]);
			else poly.lineTo(q[0], q[1]);
			box.left = Math.min(box.left, q[0]);
			box.right = Math.max(box.right, q[0]);
			box.top = Math.min(box.top, q[1]);
			box.bottom = Math.max(box.bottom, q[1]);
		}
		poly.close();
		if (box.right < 0 || box.bottom < 0 || box.left > c.getWidth() || box.top > c.getHeight()) return;
		c.save();
		c.clipPath(poly);
		float[] a = m.pixelOf(t.lat0, t.lon0), b = m.pixelOf(t.lat0 - t.h * t.dLat, t.lon0 + t.w * t.dLon);
		paint.setStyle(Paint.Style.FILL);
		paint.setColor(0xFFFFFFFF);
		paint.setFilterBitmap(true);
		c.drawBitmap(it.tint, null, new RectF(a[0], a[1], b[0], b[1]), paint);
		float cw = (b[0] - a[0]) / t.w, ch = (b[1] - a[1]) / t.h;
		float[] seg = new float[it.lines.length];
		for (int i = 0; i < seg.length; i += 2) {
			seg[i] = a[0] + it.lines[i] * cw;
			seg[i + 1] = a[1] + it.lines[i + 1] * ch;
		}
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeCap(Paint.Cap.ROUND);
		paint.setStrokeWidth(1.4f * dp);
		paint.setColor(0xD9FFFFFF);
		c.drawLines(seg, paint);
		paint.setStrokeCap(Paint.Cap.BUTT);
		paint.setStyle(Paint.Style.FILL);
		// the lower places: blue and hatched
		Path low = lowPath(it, a, cw, ch);
		RectF lb = new RectF();
		if (!low.isEmpty()) {
			low.setFillType(Path.FillType.WINDING);
			c.save();
			c.clipPath(low);
			low.computeBounds(lb, true);
			paint.setColor(0x8C1E6EDC);
			c.drawRect(lb, paint);
			paint.setStyle(Paint.Style.STROKE);
			paint.setStrokeWidth(2.6f * dp);
			paint.setColor(0xF21450BE);
			float h = lb.height(), step = 9 * dp;
			float from = Math.max(lb.left - h, -h), to = Math.min(lb.right, c.getWidth());
			for (float x = from; x < to; x += step) c.drawLine(x, lb.bottom, x + h, lb.top, paint);
			paint.setStyle(Paint.Style.FILL);
			c.restore();
		}
		c.restore();
		if (it.outline) {
			paint.setStyle(Paint.Style.STROKE);
			paint.setStrokeWidth(3 * dp);
			paint.setColor(0xFFFCD652);
			c.drawPath(poly, paint);
			paint.setStyle(Paint.Style.FILL);
		}
		if (Math.max(box.width(), box.height()) >= 90 * dp && !Double.isNaN(t.aspect) && t.slopeMean >= 0.4) arrows(c, it, m, box, a, cw, ch, dp, paint);
	}

	/** v3.013: the lower places with a round edge (the half-way line of the smoothed low cells). */
	private static Path lowPath(Item it, float[] a, float cw, float ch) {
		ParcelData3.Terrain t = it.t;
		Path out = new Path();
		float[] v = it.soft;
		for (int y = 0; y < t.h - 1; y++)
			for (int x = 0; x < t.w - 1; x++) {
				int i = y * t.w + x;
				float[] f = { v[i], v[i + 1], v[i + t.w + 1], v[i + t.w] };
				if (f[0] < 0.4f && f[1] < 0.4f && f[2] < 0.4f && f[3] < 0.4f) continue;
				float[][] c = { { x + 0.5f, y + 0.5f }, { x + 1.5f, y + 0.5f }, { x + 1.5f, y + 1.5f }, { x + 0.5f, y + 1.5f } };
				boolean first = true;
				for (int k = 0; k < 4; k++) {
					int j = (k + 1) % 4;
					if (f[k] >= 0.4f) {
						if (first) out.moveTo(a[0] + c[k][0] * cw, a[1] + c[k][1] * ch);
						else out.lineTo(a[0] + c[k][0] * cw, a[1] + c[k][1] * ch);
						first = false;
					}
					if ((f[k] >= 0.4f) != (f[j] >= 0.4f)) {
						float u = (0.4f - f[k]) / (f[j] - f[k]);
						float px = a[0] + (c[k][0] + (c[j][0] - c[k][0]) * u) * cw, py = a[1] + (c[k][1] + (c[j][1] - c[k][1]) * u) * ch;
						if (first) out.moveTo(px, py);
						else out.lineTo(px, py);
						first = false;
					}
				}
				if (!first) out.close();
			}
		return out;
	}

	/** v3.013: arrows downhill where the ground falls, spread over the parcel (not on the low places). */
	private static void arrows(Canvas c, Item it, Proj m, RectF box, float[] a, float cw, float ch, float dp, Paint paint) {
		ParcelData3.Terrain t = it.t;
		int n = it.poly.length / 2;
		float[][] q = new float[n][];
		for (int k = 0; k < n; k++) q[k] = m.pixelOf(it.poly[2 * k], it.poly[2 * k + 1]);
		float gap = Math.max(72 * dp, Math.max(box.width(), box.height()) / 4), half = 13 * dp;
		int drawn = 0;
		for (float y = box.top + gap * 0.4f; y < box.bottom; y += gap * 0.6f)
			for (float x = box.left + gap * 0.4f; x < box.right; x += gap) {
				int gx = (int) ((x - a[0]) / cw), gy = (int) ((y - a[1]) / ch);
				if (gx < 1 || gy < 1 || gx >= t.w - 1 || gy >= t.h - 1 || t.low[gy * t.w + gx]) continue;
				float dx = it.smooth[gy * t.w + gx - 1] - it.smooth[gy * t.w + gx + 1], dy = it.smooth[(gy - 1) * t.w + gx] - it.smooth[(gy + 1) * t.w + gx];
				float len = (float) Math.hypot(dx, dy);
				if (len < 0.004f * 2 * t.cellM) continue;
				dx /= len;
				dy /= len;
				if (!inside(q, x - dx * half, y - dy * half) || !inside(q, x + dx * half, y + dy * half)) continue;
				arrow(c, x, y, dx, dy, dp, paint);
				drawn++;
			}
		if (drawn == 0) {
			double az = Math.toRadians(t.aspect);
			arrow(c, box.centerX(), box.centerY(), (float) Math.sin(az), (float) -Math.cos(az), dp, paint);
		}
	}

	private static boolean inside(float[][] q, float x, float y) {
		boolean in = false;
		for (int i = 0, j = q.length - 1; i < q.length; j = i++)
			if ((q[i][1] > y) != (q[j][1] > y) && x < (q[j][0] - q[i][0]) * (y - q[i][1]) / (q[j][1] - q[i][1]) + q[i][0]) in = !in;
		return in;
	}

	/** "Water may stand here", centred at Q; only on a parcel large enough on the screen. */
	static void warning(Canvas c, Item it, float[] q, float dp, Paint paint, List<Hit> hits, RectF no) {
		if (q[0] < 0 || q[1] < 0 || q[0] > c.getWidth() || q[1] > c.getHeight()) return;
		String s = "⚠ " + Tr.t("Water may stand here", "Poate bălti apa");
		paint.setStyle(Paint.Style.FILL);
		paint.setTextSize(13.5f * dp);
		paint.setFakeBoldText(true);
		float w = paint.measureText(s);
		float x = Math.max(w / 2 + 14 * dp, Math.min(c.getWidth() - w / 2 - 14 * dp, q[0]));
		RectF r = new RectF(x - w / 2 - 12 * dp, q[1] - 17 * dp, x + w / 2 + 12 * dp, q[1] + 17 * dp);
		// Upright it slides to the left of the button, so the parcel's name above stays readable; lying, it goes up.
		if (no != null && RectF.intersects(r, no)) {
			if (c.getHeight() > c.getWidth() && no.left - 6 * dp - r.width() >= 4 * dp) r.offset(no.left - 6 * dp - r.right, 0);
			else r.offset(0, no.top - 6 * dp - r.bottom);
		}
		paint.setColor(0xFFFFF1D6);
		c.drawRoundRect(r, 17 * dp, 17 * dp, paint);
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeWidth(1.6f * dp);
		paint.setColor(0xFF8A4B00);
		c.drawRoundRect(r, 17 * dp, 17 * dp, paint);
		paint.setStyle(Paint.Style.FILL);
		c.drawText(s, r.left + 12 * dp, r.centerY() + 4.8f * dp, paint);
		paint.setFakeBoldText(false);
		hits.add(new Hit(it, r));
	}

	private static void arrow(Canvas c, float cx, float cy, float dx, float dy, float dp, Paint paint) {
		float len = 13 * dp;
		float x1 = cx - dx * len, y1 = cy - dy * len, x2 = cx + dx * len, y2 = cy + dy * len;
		Path p = new Path();
		p.moveTo(x1, y1);
		p.lineTo(x2, y2);
		p.moveTo(x2 - dx * 8 * dp - dy * 6 * dp, y2 - dy * 8 * dp + dx * 6 * dp);
		p.lineTo(x2, y2);
		p.lineTo(x2 - dx * 8 * dp + dy * 6 * dp, y2 - dy * 8 * dp - dx * 6 * dp);
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeCap(Paint.Cap.ROUND);
		paint.setStrokeJoin(Paint.Join.ROUND);
		paint.setStrokeWidth(6 * dp);
		paint.setColor(0xCC101010);
		c.drawPath(p, paint);
		paint.setStrokeWidth(3 * dp);
		paint.setColor(0xFFFFFFFF);
		c.drawPath(p, paint);
		paint.setStyle(Paint.Style.FILL);
	}

	// --- The download by itself ------------------------------------------------------------------

	private static final Handler ui = new Handler(Looper.getMainLooper());
	private static final Map<Long, Parcels.Parcel> waiting = new LinkedHashMap<Long, Parcels.Parcel>();
	private static boolean running, watching;
	private static Runnable changed;
	/** Off in the screen tests that need the relief to stay missing. */
	static boolean auto = true;

	/** Those waiting for one parcel's relief: run once, when it comes (WANTS) or at the first try that fails (FAILS). */
	private static final Map<Long, List<Runnable>> wants = new java.util.HashMap<Long, List<Runnable>>(), fails = new java.util.HashMap<Long, List<Runnable>>();
	/** The parcels that failed in this pass: the others go on, these are tried again later. */
	private static final java.util.Set<Long> failed = new java.util.HashSet<Long>();

	/** True when the parcel's relief is saved and was worked out for its corners of now. */
	static boolean ready(Context ctx, Parcels.Parcel p) {
		ParcelData3.Terrain t = ParcelData3.Terrain.load(ctx, p.id);
		return t != null && (t.key == 0 || t.key == key(p.corners));
	}

	/** Downloads (or works out again) the terrain of the parcels that miss it; CHANGED (may be null) runs after each one. */
	static void sync(Context ctx, List<Parcels.Parcel> parcels, Runnable after) {
		if (!auto) return;
		final Context app = ctx.getApplicationContext();
		if (after != null) changed = after;
		for (Parcels.Parcel p : parcels) {
			if (p.corners == null || p.corners.length < 6 || ready(app, p)) continue;
			synchronized (waiting) {
				waiting.put(p.id, p);
			}
		}
		watch(app);
		work(app);
	}

	/** v3.023.03 (Viorel 28.12): when the app starts, every parcel that misses its relief gets it; the check is off the screen's thread. */
	static void start(Context ctx) {
		final Context app = ctx.getApplicationContext();
		ui.postDelayed(new Runnable() {
			public void run() {
				new Thread(new Runnable() {
					public void run() {
						sync(app, Parcels.all(app), null);
					}
				}).start();
			}
		}, 3000);
	}

	/** This parcel's relief is wanted now: first in the queue. */
	static void need(Context ctx, Parcels.Parcel p, Runnable ok, Runnable fail) {
		final Context app = ctx.getApplicationContext();
		boolean corners = p.corners != null && p.corners.length >= 6;
		if (corners && ready(app, p)) {
			if (ok != null) ok.run();
			return;
		}
		if (!corners || !auto) {
			if (fail != null) ui.post(fail);
			return;
		}
		synchronized (waiting) {
			Map<Long, Parcels.Parcel> rest = new LinkedHashMap<Long, Parcels.Parcel>(waiting);
			rest.remove(p.id);
			waiting.clear();
			waiting.put(p.id, p);
			waiting.putAll(rest);
			failed.remove(p.id);
			if (ok != null) add(wants, p.id, ok);
			if (fail != null) add(fails, p.id, fail);
		}
		watch(app);
		work(app);
	}

	private static void add(Map<Long, List<Runnable>> m, long id, Runnable r) {
		List<Runnable> l = m.get(id);
		if (l == null) m.put(id, l = new ArrayList<Runnable>());
		l.add(r);
	}

	private static void work(final Context app) {
		synchronized (waiting) {
			if (running || waiting.isEmpty()) return;
			running = true;
			failed.clear();
		}
		new Thread(new Runnable() {
			public void run() {
				while (true) {
					Parcels.Parcel p = null;
					synchronized (waiting) {
						for (Parcels.Parcel q : waiting.values()) if (!failed.contains(q.id)) {
							p = q;
							break;
						}
						if (p == null) {
							running = false;
							break;
						}
					}
					final long id = p.id;
					List<Runnable> run = null;
					boolean done = false;
					try {
						ParcelData3.Terrain t = ParcelData3.Terrain.compute(app, p, null);
						Log3.i(app, "TEREN", p.name + ": descărcat singur · " + t.summary());
						done = true;
					} catch (Exception e) {
						Log.i(app, "TEREN", p.name + ": fără relief acum (" + e.getMessage() + "), se reia");
					}
					synchronized (waiting) {
						if (done) {
							waiting.remove(id);
							fails.remove(id);
							run = wants.remove(id);
						} else {
							failed.add(id);
							run = fails.remove(id);
						}
					}
					final List<Runnable> then = run;
					final boolean came = done;
					ui.post(new Runnable() {
						public void run() {
							if (came && changed != null) changed.run();
							if (then != null) for (Runnable r : then) r.run();
						}
					});
				}
				synchronized (waiting) {
					if (waiting.isEmpty()) return;
				}
				ui.removeCallbacks(again);
				retryFor = app;
				ui.postDelayed(again, 60000);
			}
		}).start();
	}

	private static Context retryFor;
	private static final Runnable again = new Runnable() {
		public void run() {
			work(retryFor);
		}
	};

	/** The internet came back: try at once. */
	private static void watch(final Context app) {
		if (watching || Build.VERSION.SDK_INT < 24) return;
		watching = true;
		try {
			ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
			cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
				@Override
				public void onAvailable(Network n) {
					work(app);
				}
			});
		} catch (Exception e) {
			// the retry every minute stays
		}
	}
}
