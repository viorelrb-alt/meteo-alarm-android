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
		float span = Math.max(1f, mx - mn);
		int[] px = new int[t.w * t.h];
		for (int i = 0; i < px.length; i++) {
			float e = Math.max(0, Math.min(1, (t.z[i] - mn) / span));
			px[i] = Color.argb(125, Math.round(30 + 200 * e), Math.round(160 - 30 * e), Math.round(80 - 50 * e));
		}
		it.tint = Bitmap.createBitmap(px, t.w, t.h, Bitmap.Config.ARGB_8888);
		zones(it);
		return it;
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
		// the lower places: blue and hatched
		Path low = new Path();
		RectF lb = new RectF();
		float cw = (b[0] - a[0]) / t.w, ch = (b[1] - a[1]) / t.h;
		for (int y = 0; y < t.h; y++)
			for (int x = 0; x < t.w; x++)
				if (t.low[y * t.w + x]) low.addRoundRect(new RectF(a[0] + x * cw - cw * 0.1f, a[1] + y * ch - ch * 0.1f, a[0] + (x + 1.1f) * cw, a[1] + (y + 1.1f) * ch), cw * 0.45f, ch * 0.45f, Path.Direction.CW);
		if (!low.isEmpty()) {
			low.setFillType(Path.FillType.WINDING);
			c.save();
			c.clipPath(low);
			low.computeBounds(lb, true);
			paint.setColor(0x992B7FD9);
			c.drawRect(lb, paint);
			paint.setStyle(Paint.Style.STROKE);
			paint.setStrokeWidth(2 * dp);
			paint.setColor(0xCCE6F4FF);
			float h = lb.height(), step = 9 * dp;
			float from = Math.max(lb.left - h, -h), to = Math.min(lb.right, c.getWidth());
			for (float x = from; x < to; x += step) c.drawLine(x, lb.bottom, x + h, lb.top, paint);
			paint.setStyle(Paint.Style.FILL);
			c.restore();
		}
		c.restore();
		float size = Math.min(box.width(), box.height());
		if (size < 90 * dp) return;
		if (!Double.isNaN(t.aspect) && t.slopeMean >= 0.4) {
			double az = Math.toRadians(t.aspect);
			float dx = (float) Math.sin(az), dy = (float) -Math.cos(az);
			arrow(c, box.left + box.width() * 0.3f, box.top + box.height() * 0.68f, dx, dy, dp, paint);
			arrow(c, box.left + box.width() * 0.72f, box.top + box.height() * 0.45f, dx, dy, dp, paint);
		}
	}

	/** "Water may stand here", centred at Q; only on a parcel large enough on the screen. */
	static void warning(Canvas c, Item it, float[] q, float dp, Paint paint, List<Hit> hits) {
		if (q[0] < 0 || q[1] < 0 || q[0] > c.getWidth() || q[1] > c.getHeight()) return;
		String s = "⚠ " + Tr.t("Water may stand here", "Poate bălti apa");
		paint.setStyle(Paint.Style.FILL);
		paint.setTextSize(13.5f * dp);
		paint.setFakeBoldText(true);
		float w = paint.measureText(s);
		float x = Math.max(w / 2 + 14 * dp, Math.min(c.getWidth() - w / 2 - 14 * dp, q[0]));
		RectF r = new RectF(x - w / 2 - 12 * dp, q[1] - 17 * dp, x + w / 2 + 12 * dp, q[1] + 17 * dp);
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
		float len = 17 * dp;
		float x1 = cx - dx * len, y1 = cy - dy * len, x2 = cx + dx * len, y2 = cy + dy * len;
		Path p = new Path();
		p.moveTo(x1, y1);
		p.lineTo(x2, y2);
		p.moveTo(x2 - dx * 10 * dp - dy * 8 * dp, y2 - dy * 10 * dp + dx * 8 * dp);
		p.lineTo(x2, y2);
		p.lineTo(x2 - dx * 10 * dp + dy * 8 * dp, y2 - dy * 10 * dp - dx * 8 * dp);
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeCap(Paint.Cap.ROUND);
		paint.setStrokeJoin(Paint.Join.ROUND);
		paint.setStrokeWidth(7 * dp);
		paint.setColor(0xCC101010);
		c.drawPath(p, paint);
		paint.setStrokeWidth(3.5f * dp);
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

	/** Downloads (or works out again) the terrain of the parcels that miss it; CHANGED runs after each one. */
	static void sync(Context ctx, List<Parcels.Parcel> parcels, Runnable after) {
		if (!auto) return;
		final Context app = ctx.getApplicationContext();
		changed = after;
		for (Parcels.Parcel p : parcels) {
			if (p.corners == null || p.corners.length < 6) continue;
			ParcelData3.Terrain t = ParcelData3.Terrain.load(app, p.id);
			if (t != null && (t.key == 0 || t.key == key(p.corners))) continue;
			synchronized (waiting) {
				waiting.put(p.id, p);
			}
		}
		watch(app);
		work(app);
	}

	private static void work(final Context app) {
		synchronized (waiting) {
			if (running || waiting.isEmpty()) return;
			running = true;
		}
		new Thread(new Runnable() {
			public void run() {
				boolean failed = false;
				while (!failed) {
					Parcels.Parcel p;
					synchronized (waiting) {
						if (waiting.isEmpty()) break;
						p = waiting.values().iterator().next();
					}
					try {
						ParcelData3.Terrain t = ParcelData3.Terrain.compute(app, p, null);
						Log3.i(app, "TEREN", p.name + ": descărcat singur · " + t.summary());
						synchronized (waiting) {
							waiting.remove(p.id);
						}
						ui.post(new Runnable() {
							public void run() {
								if (changed != null) changed.run();
							}
						});
					} catch (Exception e) {
						Log.i(app, "TEREN", p.name + ": fără relief acum (" + e.getMessage() + "), se reia");
						failed = true;
					}
				}
				synchronized (waiting) {
					running = false;
				}
				if (failed) ui.postDelayed(new Runnable() {
					public void run() {
						work(app);
					}
				}, 60000);
				else work(app);
			}
		}).start();
	}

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
