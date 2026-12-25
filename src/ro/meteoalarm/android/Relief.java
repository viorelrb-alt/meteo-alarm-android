package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * v2.340 (Viorel 25.12): the relief (heights) of the saved areas, for the emergency map: hills, ravines and mountains
 * instead of a white sheet with roads. The heights come once, with internet, from the AWS Terrain Tiles (zoom 10,
 * about 110 m a pixel; the tile PNGs keep the height in the colour: m = R*256 + G + B/256 - 32768) and are kept
 * on the phone, so the map works without internet. The zone is 25 km round the place, 40 km in the mountains (where
 * the heights of the 25 km zone differ by more than MOUNTAIN_M). Not drawn on a PC test (needs the tiles on disk).
 * Data: Mapzen Terrain Tiles (Copernicus DEM GLO-30, SRTM, ASTER and others, public on AWS), see the About text.
 */
final class Relief {
	static final int Z = 10;
	static final int MOUNTAIN_M = 600;
	static final double PLAIN_KM = 25, MOUNTAIN_KM = 40;
	private static final String URL_FMT = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/%d/%d/%d.png";

	/** Download state, read by the window. */
	static volatile boolean working;
	static volatile int done, total;
	static volatile long bytes;
	/** "": none; else the last result for the window to tell (kept until the next download). */
	static volatile String result = "";
	static volatile boolean failed;

	private static final Map<Long, short[]> cache = new LinkedHashMap<Long, short[]>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Long, short[]> e) {
			return size() > 12;
		}
	};
	private static final short NONE = Short.MIN_VALUE;
	private static volatile int version;
	private static volatile boolean any;
	private static volatile boolean anyKnown;

	private Relief() {
	}

	private static File dir(Context ctx) {
		File d = new File(ctx.getFilesDir(), "relief");
		d.mkdirs();
		return d;
	}

	private static File file(Context ctx, int x, int y) {
		return new File(dir(ctx), Z + "_" + x + "_" + y + ".png");
	}

	static double tx(double lo) {
		return (lo + 180) / 360 * (1 << Z);
	}

	static double ty(double la) {
		double r = Math.toRadians(la);
		return (1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * (1 << Z);
	}

	/** There is at least one tile on the phone. */
	static boolean has(Context ctx) {
		if (!anyKnown) {
			String[] l = dir(ctx).list();
			any = l != null && l.length > 0;
			anyKnown = true;
		}
		return any;
	}

	/** The tile files cover the place (the middle tile and the one under the place exist). */
	static boolean covers(Context ctx, double la, double lo) {
		return file(ctx, (int) Math.floor(tx(lo)), (int) Math.floor(ty(la))).exists();
	}

	/** Size of the saved relief in bytes. */
	static long size(Context ctx) {
		long n = 0;
		File[] l = dir(ctx).listFiles();
		if (l != null) for (File f : l) n += f.length();
		return n;
	}

	/** Size of the saved tiles of one zone (radius RKM round the point), in bytes. */
	static long zoneSize(Context ctx, double la, double lo, double rkm) {
		long n = 0;
		for (int[] t : tiles(la, lo, rkm)) n += file(ctx, t[0], t[1]).length();
		return n;
	}

	static void deleteAll(Context ctx) {
		File[] l = dir(ctx).listFiles();
		if (l != null) for (File f : l) f.delete();
		synchronized (cache) {
			cache.clear();
		}
		version++;
		anyKnown = false;
	}

	private static short[] tile(Context ctx, int x, int y) {
		long k = ((long) x << 32) | y;
		synchronized (cache) {
			short[] t = cache.get(k);
			if (t != null) return t == EMPTY ? null : t;
		}
		short[] out = null;
		File f = file(ctx, x, y);
		if (f.exists()) {
			Bitmap b = BitmapFactory.decodeFile(f.getPath());
			if (b != null && b.getWidth() == 256 && b.getHeight() == 256) {
				int[] px = new int[256 * 256];
				b.getPixels(px, 0, 256, 0, 0, 256, 256);
				out = new short[256 * 256];
				for (int i = 0; i < px.length; i++) {
					int c = px[i];
					double h = ((c >> 16) & 255) * 256 + ((c >> 8) & 255) + (c & 255) / 256.0 - 32768;
					out[i] = (short) Math.round(Math.max(-1000, Math.min(9000, h)));
				}
			}
			if (b != null) b.recycle();
		}
		synchronized (cache) {
			cache.put(k, out == null ? EMPTY : out);
		}
		return out;
	}

	private static final short[] EMPTY = new short[0];

	/** The height (m) at the place (bilinear between the pixels), NaN when the area is not saved. */
	static double height(Context ctx, double la, double lo) {
		double fx = tx(lo) * 256, fy = ty(la) * 256;
		int x0 = (int) Math.floor(fx - 0.5), y0 = (int) Math.floor(fy - 0.5);
		double ax = fx - 0.5 - x0, ay = fy - 0.5 - y0;
		double h00 = px(ctx, x0, y0), h10 = px(ctx, x0 + 1, y0), h01 = px(ctx, x0, y0 + 1), h11 = px(ctx, x0 + 1, y0 + 1);
		if (Double.isNaN(h00) || Double.isNaN(h10) || Double.isNaN(h01) || Double.isNaN(h11)) return Double.isNaN(h00) ? Double.NaN : h00;
		return (h00 * (1 - ax) + h10 * ax) * (1 - ay) + (h01 * (1 - ax) + h11 * ax) * ay;
	}

	private static int fdiv(int a) {
		return a >= 0 ? a / 256 : -((-a + 255) / 256);
	}

	private static int fmod(int a) {
		return a - fdiv(a) * 256;
	}

	private static double px(Context ctx, int gx, int gy) {
		short[] t = tile(ctx, fdiv(gx), fdiv(gy));
		if (t == null) return Double.NaN;
		return t[fmod(gy) * 256 + fmod(gx)];
	}

	// --- the download -----------------------------------------------------------------------------------------------

	/** The tiles of the box round the place, RKM km each way. */
	static List<int[]> tiles(double la, double lo, double rkm) {
		double dla = rkm / 110.54, dlo = rkm / (111.32 * Math.cos(Math.toRadians(la)));
		int x0 = (int) Math.floor(tx(lo - dlo)), x1 = (int) Math.floor(tx(lo + dlo));
		int y0 = (int) Math.floor(ty(la + dla)), y1 = (int) Math.floor(ty(la - dla));
		List<int[]> l = new ArrayList<int[]>();
		for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) l.add(new int[] { x, y });
		return l;
	}

	/**
	 * Saves the zone round the place in the background: 25 km, then (when the heights of those 25 km differ by more than
	 * 600 m, "mountain") 40 km. With no internet or when the tiles do not come, the zone is saved without relief and the
	 * result says so (RESULT, FAILED); the window offers to try again.
	 */
	static synchronized void saveZone(final Context app, final double la, final double lo, final Runnable changed) {
		if (working) return;
		working = true;
		failed = false;
		result = "";
		done = 0;
		total = 0;
		bytes = 0;
		new Thread(new Runnable() {
			public void run() {
				try {
					List<int[]> t = tiles(la, lo, PLAIN_KM);
					total = t.size();
					int bad = fetch(app, t, changed);
					double km = PLAIN_KM;
					if (bad == 0 && isMountain(app, la, lo)) {
						km = MOUNTAIN_KM;
						List<int[]> t2 = tiles(la, lo, MOUNTAIN_KM);
						total = t2.size();
						bad = fetch(app, t2, changed);
					}
					failed = bad > 0;
					result = bad > 0 ? "fail" : (km == MOUNTAIN_KM ? "mountain" : "plain");
					Fetcher.prefs(app).edit().putString("relief_zone", la + " " + lo + " " + km).apply();
					Log.i(app, "RELIEF", "zona salvată: " + (int) km + " km, " + (bytes / 1024) + " KB, " + bad + " plăci lipsă");
				} catch (Throwable e) {
					failed = true;
					result = "fail";
					Log.w(app, "RELIEF", "zona nu s-a salvat: " + e);
				} finally {
					working = false;
					anyKnown = false;
					version++;
					if (changed != null) changed.run();
				}
			}
		}).start();
	}

	/** Downloads the missing tiles; returns how many did not come. */
	private static int fetch(Context app, List<int[]> t, Runnable changed) {
		int bad = 0;
		done = 0;
		for (int[] q : t) {
			File f = file(app, q[0], q[1]);
			if (f.exists() && f.length() > 100) {
				done++;
				bytes += f.length();
				continue;
			}
			boolean ok = false;
			for (int tr = 0; tr < 3 && !ok; tr++) {
				try {
					HttpURLConnection c = (HttpURLConnection) new URL(String.format(java.util.Locale.US, URL_FMT, Z, q[0], q[1])).openConnection();
					c.setConnectTimeout(8000);
					c.setReadTimeout(12000);
					if (c.getResponseCode() != 200) {
						c.disconnect();
						continue;
					}
					InputStream in = c.getInputStream();
					File tmp = new File(f.getPath() + ".part");
					FileOutputStream o = new FileOutputStream(tmp);
					byte[] buf = new byte[16384];
					int n;
					long len = 0;
					while ((n = in.read(buf)) > 0) {
						o.write(buf, 0, n);
						len += n;
					}
					o.close();
					in.close();
					c.disconnect();
					if (len > 100 && tmp.renameTo(f)) {
						ok = true;
						bytes += len;
					}
				} catch (Exception e) {
					// try again
				}
			}
			if (!ok) bad++;
			done++;
			anyKnown = false;
			version++;
			if (changed != null) changed.run();
		}
		return bad;
	}

	/** The heights of the 25 km zone differ by more than MOUNTAIN_M (sampled every 2 km). */
	static boolean isMountain(Context ctx, double la, double lo) {
		double lo0 = 1e9, hi0 = -1e9;
		double dla = 2 / 110.54, dlo = 2 / (111.32 * Math.cos(Math.toRadians(la)));
		int n = (int) (PLAIN_KM / 2);
		for (int i = -n; i <= n; i++)
			for (int j = -n; j <= n; j++) {
				double h = height(ctx, la + i * dla, lo + j * dlo);
				if (Double.isNaN(h)) continue;
				lo0 = Math.min(lo0, h);
				hi0 = Math.max(hi0, h);
			}
		return hi0 - lo0 > MOUNTAIN_M;
	}

	// --- drawing ----------------------------------------------------------------------------------------------------

	/** Low to high: green, sand, ochre, light grey. */
	private static int ramp(double t) {
		int[] k = { 0x9CC79A, 0xCFD79F, 0xE3C98F, 0xC9A57C, 0xEDEAE6 };
		double f = t * (k.length - 1);
		int i = Math.min(k.length - 2, (int) f);
		double u = f - i;
		int a = k[i], b = k[i + 1], r = 0;
		for (int sh = 16; sh >= 0; sh -= 8) r |= (int) (((a >> sh) & 255) * (1 - u) + ((b >> sh) & 255) * u) << sh;
		return r;
	}

	private static Bitmap shade;
	private static String shadeKey = "";

	/**
	 * Draws the relief in the MAP rectangle (centre MLA, MLO, MPP metres a pixel): a shaded relief with a light tint by height,
	 * then the contour lines (every 20, 50 or 100 m by the zoom; every fifth one thicker). The shading is made at a quarter of the
	 * resolution and kept until the map moves.
	 */
	static void draw(Context ctx, Canvas c, Paint p, RectF map, double mLa, double mLo, double mpp, boolean dark, float dp) {
		if (!has(ctx)) return;
		final int Q = 6; // one shaded pixel = 6 screen pixels
		int W = Math.max(8, (int) (map.width() / Q)), H = Math.max(8, (int) (map.height() / Q));
		String key = version + "|" + W + "x" + H + "|" + Math.round(mLa * 20000) + "|" + Math.round(mLo * 20000) + "|" + Math.round(mpp * 20) + "|" + dark;
		if (shade == null || !key.equals(shadeKey)) {
			if (shade == null || shade.getWidth() != W || shade.getHeight() != H) shade = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
			double mCos = Math.cos(Math.toRadians(mLa));
			int[] pix = new int[W * H];
			double[] hs = new double[(W + 2) * (H + 2)];
			for (int y = -1; y <= H; y++)
				for (int x = -1; x <= W; x++) {
					double la = mLa - ((y * Q + Q / 2) - map.height() / 2) * mpp / 110540, lo = mLo + ((x * Q + Q / 2) - map.width() / 2) * mpp / (111320 * mCos);
					hs[(y + 1) * (W + 2) + x + 1] = height(ctx, la, lo);
				}
			double cell = Q * mpp;
			double hlo = 1e9, hhi = -1e9; // the tint follows the heights seen on the screen, so a plain and a high mountain both show their valleys and ridges
			for (double v : hs) if (!Double.isNaN(v)) { hlo = Math.min(hlo, v); hhi = Math.max(hhi, v); }
			double span = Math.max(60, hhi - hlo);
			// the slope is taken over at least one pixel of the data (about 120 m), so the shading is smooth even when the map is zoomed far in
			int gs = Math.max(1, (int) Math.ceil(120 / cell));
			for (int y = 0; y < H; y++)
				for (int x = 0; x < W; x++) {
					double h = hs[(y + 1) * (W + 2) + x + 1];
					if (Double.isNaN(h)) continue;
					double hw = at(hs, W, H, x - gs, y), he = at(hs, W, H, x + gs, y), hn = at(hs, W, H, x, y - gs), hsu = at(hs, W, H, x, y + gs);
					if (Double.isNaN(hw)) hw = h;
					if (Double.isNaN(he)) he = h;
					if (Double.isNaN(hn)) hn = h;
					if (Double.isNaN(hsu)) hsu = h;
					double dzdx = (he - hw) / (2 * gs * cell), dzdy = (hsu - hn) / (2 * gs * cell); // y grows to the south
					// light from the north-west, a little exaggerated so low hills show
					double ex = 2;
					double nx = -dzdx * ex, ny = -dzdy * ex, nz = 1, nl = Math.sqrt(nx * nx + ny * ny + 1);
					double lx = -0.5, ly = -0.6, lz = 0.62, ll = Math.sqrt(lx * lx + ly * ly + lz * lz);
					double lam = (nx * lx + ny * ly + nz * lz) / (nl * ll);
					double flat = lz / ll;
					double d = Math.max(-1, Math.min(1, (lam - flat) * 1.6));
					int a = (int) Math.min(dark ? 90 : 80, Math.abs(d) * (dark ? 110 : 100));
					int col = d < 0 ? 0x1B2433 : (dark ? 0x7C8DAA : 0xFFFFFF);
					int shadeC = (a << 24) | col;
					// the tint by height: green low, sand, grey high
					double tt = Math.max(0, Math.min(1, (h - hlo) / span));
					int tint = ramp(tt);
					if (dark) tint = ((tint & 0xFF0000) >> 17 << 16) | ((tint & 0xFF00) >> 9 << 8) | ((tint & 0xFF) >> 1);
					int ta = dark ? 120 : 175;
					pix[y * W + x] = over(shadeC, (ta << 24) | tint);
				}
			shade.setPixels(pix, 0, W, 0, 0, W, H);
			shadeKey = key;
		}
		c.drawBitmap(shade, null, map, null);
		contours(ctx, c, p, map, mLa, mLo, mpp, dark, dp);
	}

	private static double at(double[] hs, int W, int H, int x, int y) {
		x = Math.max(-1, Math.min(W, x));
		y = Math.max(-1, Math.min(H, y));
		return hs[(y + 1) * (W + 2) + x + 1];
	}

	/** Colour A over colour B (both ARGB). */
	private static int over(int a, int b) {
		int aa = a >>> 24, ba = b >>> 24;
		if (aa == 0) return b;
		int oa = aa + ba * (255 - aa) / 255;
		if (oa == 0) return 0;
		int r = (((a >> 16) & 255) * aa + ((b >> 16) & 255) * ba * (255 - aa) / 255) / oa;
		int g = (((a >> 8) & 255) * aa + ((b >> 8) & 255) * ba * (255 - aa) / 255) / oa;
		int bl = ((a & 255) * aa + (b & 255) * ba * (255 - aa) / 255) / oa;
		return (oa << 24) | (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, bl);
	}

	private static void contours(Context ctx, Canvas c, Paint p, RectF map, double mLa, double mLo, double mpp, boolean dark, float dp) {
		int step = mpp < 6 ? 20 : mpp < 25 ? 50 : 100;
		float cs = 14 * dp;
		int cw = (int) (map.width() / cs) + 2, ch = (int) (map.height() / cs) + 2;
		double mCos = Math.cos(Math.toRadians(mLa));
		double[] h = new double[(cw + 1) * (ch + 1)];
		double lo0 = 1e9, hi0 = -1e9;
		for (int y = 0; y <= ch; y++)
			for (int x = 0; x <= cw; x++) {
				double la = mLa - (y * cs - map.height() / 2) * mpp / 110540, lo = mLo + (x * cs - map.width() / 2) * mpp / (111320 * mCos);
				double v = height(ctx, la, lo);
				h[y * (cw + 1) + x] = v;
				if (!Double.isNaN(v)) {
					lo0 = Math.min(lo0, v);
					hi0 = Math.max(hi0, v);
				}
			}
		if (hi0 < lo0) return;
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeCap(Paint.Cap.ROUND);
		for (int pass = 0; pass < 2; pass++) {
			Path path = new Path();
			boolean any = false;
			for (int lev = (int) Math.floor(lo0 / step) * step; lev <= hi0; lev += step) {
				boolean bold = (lev / step) % 5 == 0;
				if (bold != (pass == 1)) continue;
				for (int y = 0; y < ch; y++)
					for (int x = 0; x < cw; x++) {
						double a = h[y * (cw + 1) + x], b = h[y * (cw + 1) + x + 1], d = h[(y + 1) * (cw + 1) + x + 1], e = h[(y + 1) * (cw + 1) + x];
						if (Double.isNaN(a) || Double.isNaN(b) || Double.isNaN(d) || Double.isNaN(e)) continue;
						float[] q = new float[8];
						int n = 0;
						// crossings on the four edges: top, right, bottom, left
						if ((a < lev) != (b < lev)) {
							q[n++] = (float) (map.left + (x + (lev - a) / (b - a)) * cs);
							q[n++] = map.top + y * cs;
						}
						if ((b < lev) != (d < lev)) {
							q[n++] = map.left + (x + 1) * cs;
							q[n++] = (float) (map.top + (y + (lev - b) / (d - b)) * cs);
						}
						if ((e < lev) != (d < lev)) {
							q[n++] = (float) (map.left + (x + (lev - e) / (d - e)) * cs);
							q[n++] = map.top + (y + 1) * cs;
						}
						if ((a < lev) != (e < lev)) {
							q[n++] = map.left + x * cs;
							q[n++] = (float) (map.top + (y + (lev - a) / (e - a)) * cs);
						}
						if (n == 4) {
							path.moveTo(q[0], q[1]);
							path.lineTo(q[2], q[3]);
							any = true;
						} else if (n == 8) {
							path.moveTo(q[0], q[1]);
							path.lineTo(q[2], q[3]);
							path.moveTo(q[4], q[5]);
							path.lineTo(q[6], q[7]);
							any = true;
						}
					}
			}
			if (!any) continue;
			p.setColor(dark ? (pass == 1 ? 0xB08A9BB5 : 0x608A9BB5) : (pass == 1 ? 0xB0907B55 : 0x60A8946B));
			p.setStrokeWidth((pass == 1 ? 1.6f : 0.9f) * dp);
			c.drawPath(path, p);
		}
	}
}
