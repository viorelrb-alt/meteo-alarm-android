package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * v2.331 (Viorel 25.12): the buildings of a locality (Overture, ODbL), one small file per locality on GitHub
 * (harti/cladiri/index.txt lists them with their box). The app takes the file whose box holds the place, once,
 * and keeps it; where there is none the map goes on without buildings, and the index is asked again once a day.
 */
final class Bld {
	static final String BASE = Prepared.BASE + "cladiri/";
	private static final int MAGIC = 0x4D414231;
	private static final long DAY = 24L * 3600 * 1000;
	private static final Map<String, Bld> loaded = new HashMap<String, Bld>();
	private static List<String[]> index;
	private static long indexAt;
	private static final Map<String, Long> tries = new HashMap<String, Long>();
	private static boolean busy;
	private static final double UNIT = 40075016.686 / (1 << 25);

	final String file;
	final double s, w, n, e;
	final int count;
	final int[] start, pts, box;
	private Path cache;
	private double cLa = 1e9, cLo, cMpp;
	private float cW, cH;

	private Bld(String file, double s, double w, double n, double e, int count, int[] start, int[] pts, int[] box) {
		this.file = file;
		this.s = s;
		this.w = w;
		this.n = n;
		this.e = e;
		this.count = count;
		this.start = start;
		this.pts = pts;
		this.box = box;
	}

	private static File dir(Context ctx) {
		File d = new File(ctx.getFilesDir(), "bld");
		d.mkdirs();
		return d;
	}

	private static long num(InputStream in) throws IOException {
		long v = 0;
		for (int sh = 0;; sh += 7) {
			int b = in.read();
			if (b < 0) throw new IOException("short");
			v |= (long) (b & 0x7F) << sh;
			if (b < 128) return v;
		}
	}

	private static long zz(InputStream in) throws IOException {
		long v = num(in);
		return (v >>> 1) ^ -(v & 1);
	}

	private static Bld read(File f) throws IOException {
		DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(f)), 1 << 16));
		try {
			if (in.readInt() != MAGIC) throw new IOException("not MAB1");
			in.readUTF();
			double s = in.readDouble(), w = in.readDouble(), n = in.readDouble(), e = in.readDouble();
			int count = in.readInt();
			if (count < 0 || count > 2000000) throw new IOException("count");
			int[] start = new int[count + 1];
			int[] box = new int[4 * count];
			int[] pts = new int[1 << 16];
			int np = 0;
			long fx = 0, fy = 0;
			for (int i = 0; i < count; i++) {
				int k = (int) num(in);
				long x = fx += zz(in), y = fy += zz(in);
				start[i] = np;
				int minx = Integer.MAX_VALUE, miny = Integer.MAX_VALUE, maxx = Integer.MIN_VALUE, maxy = Integer.MIN_VALUE;
				if (np + 2 * k > pts.length) pts = java.util.Arrays.copyOf(pts, Math.max(pts.length * 2, np + 2 * k));
				for (int j = 0; j < k; j++) {
					if (j > 0) {
						x += zz(in);
						y += zz(in);
					}
					int xi = (int) x, yi = (int) y;
					pts[np++] = xi;
					pts[np++] = yi;
					if (xi < minx) minx = xi;
					if (xi > maxx) maxx = xi;
					if (yi < miny) miny = yi;
					if (yi > maxy) maxy = yi;
				}
				box[4 * i] = minx;
				box[4 * i + 1] = miny;
				box[4 * i + 2] = maxx;
				box[4 * i + 3] = maxy;
			}
			start[count] = np;
			return new Bld(f.getName(), s, w, n, e, count, start, java.util.Arrays.copyOf(pts, np), box);
		} finally {
			in.close();
		}
	}

	private static byte[] bytes(String u, int max) throws IOException {
		HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
		c.setConnectTimeout(15000);
		c.setReadTimeout(30000);
		try {
			if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
			InputStream in = c.getInputStream();
			ByteArrayOutputStream o = new ByteArrayOutputStream();
			byte[] b = new byte[8192];
			int k;
			while ((k = in.read(b)) > 0 && o.size() < max) o.write(b, 0, k);
			return o.toByteArray();
		} finally {
			c.disconnect();
		}
	}

	/** The index lines (file, bytes, sha256, s, w, n, e), from the copy on the phone or from the net. */
	private static synchronized List<String[]> lines(Context ctx, boolean fresh) {
		if (index == null || fresh) {
			List<String[]> l = new ArrayList<String[]>();
			File f = new File(dir(ctx), "index.txt");
			try {
				if (fresh) {
					byte[] b = bytes(BASE + "index.txt", 2 << 20);
					FileOutputStream o = new FileOutputStream(f);
					o.write(b);
					o.close();
					indexAt = System.currentTimeMillis();
				}
				if (f.exists()) {
					byte[] b = new byte[(int) f.length()];
					FileInputStream in = new FileInputStream(f);
					int off = 0;
					while (off < b.length) {
						int k = in.read(b, off, b.length - off);
						if (k < 0) break;
						off += k;
					}
					in.close();
					for (String x : new String(b, "UTF-8").split("\n")) {
						String[] p = x.trim().split("\\|");
						if (p.length >= 7) l.add(p);
					}
				}
				index = l;
			} catch (Exception e) {
				if (index == null) index = l;
			}
		}
		return index;
	}

	private static boolean inside(String[] p, double la, double lo) {
		try {
			return la >= Double.parseDouble(p[3]) && la <= Double.parseDouble(p[5]) && lo >= Double.parseDouble(p[4]) && lo <= Double.parseDouble(p[6]);
		} catch (NumberFormatException e) {
			return false;
		}
	}

	/** The buildings on the phone that cover LA, LO (none: the map has no buildings). */
	static synchronized List<Bld> get(Context ctx, double la, double lo) {
		List<Bld> r = new ArrayList<Bld>();
		for (String[] p : lines(ctx, false)) {
			if (!inside(p, la, lo)) continue;
			Bld b = loaded.get(p[0]);
			if (b == null) {
				File f = new File(dir(ctx), p[0]);
				if (!f.exists()) continue;
				try {
					b = read(f);
					loaded.put(p[0], b);
				} catch (Exception e) {
					Log.w(ctx, "CLĂDIRI", "fișierul " + p[0] + " nu s-a putut citi: " + e);
					f.delete();
					continue;
				}
			}
			r.add(b);
		}
		return r;
	}

	/**
	 * Takes the file of the place when it exists and is not on the phone (in the background, with internet);
	 * the index is asked again once a day, so files that appear later come by themselves. DONE runs when a file came.
	 */
	static void ensure(final Context ctx, final double la, final double lo, final Runnable done) {
		if (Double.isNaN(la) || !NetJob.online(ctx)) return;
		synchronized (Bld.class) {
			String key = Math.round(la * 20) + "," + Math.round(lo * 20);
			Long t0 = tries.get(key);
			if (busy || t0 != null && System.currentTimeMillis() - t0 < 30 * 60000L) return;
			busy = true;
			tries.put(key, System.currentTimeMillis());
		}
		final Context app = ctx.getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				try {
					List<String[]> l = lines(app, false);
					boolean stale = l.isEmpty() || System.currentTimeMillis() - indexAt > DAY;
					if (stale) l = lines(app, true);
					boolean got = false;
					for (String[] p : l) {
						if (!inside(p, la, lo)) continue;
						File f = new File(dir(app), p[0]);
						if (f.exists() && f.length() == Long.parseLong(p[1])) continue;
						try {
							byte[] b = bytes(BASE + p[0], 8 << 20);
							MessageDigest md = MessageDigest.getInstance("SHA-256");
							StringBuilder sb = new StringBuilder();
							for (byte x : md.digest(b)) sb.append(String.format("%02x", x));
							if (!sb.toString().equals(p[2])) throw new IOException("suma de control nu se potrivește");
							File t = new File(f.getPath() + ".part");
							FileOutputStream o = new FileOutputStream(t);
							o.write(b);
							o.close();
							t.renameTo(f);
							synchronized (Bld.class) {
								loaded.remove(p[0]);
							}
							got = true;
							Log.i(app, "CLĂDIRI", "descărcat " + p[0] + " (" + b.length / 1024 + " KB)");
						} catch (Exception e) {
							Log.w(app, "CLĂDIRI", "fișierul " + p[0] + " nu a venit: " + e);
						}
					}
					if (got && done != null) done.run();
				} finally {
					synchronized (Bld.class) {
						busy = false;
					}
				}
			}
		}, "bld").start();
	}

	/** The buildings of the place go with its map (v2.331). */
	static synchronized void forget(Context ctx, double la, double lo) {
		for (String[] p : lines(ctx, false)) {
			if (!inside(p, la, lo)) continue;
			loaded.remove(p[0]);
			new File(dir(ctx), p[0]).delete();
		}
	}

	/**
	 * Draws them on the map centred at MLA, MLO with MPP metres per pixel; COS = cos(MLA). No trigonometry per point:
	 * the units are Web Mercator and a unit is UNIT metres on the ground times cos(latitude).
	 */
	void draw(Canvas c, Paint p, RectF map, double mLa, double mLo, double mpp, int fill, int edge, float edgeW) {
		if (mLa < s - 0.01 || mLa > n + 0.01 || mLo < w - 0.01 || mLo > e + 0.01) {
			// the centre can be off the file: still draw what shows
		}
		double cx = map.centerX(), cy = map.centerY();
		double xc = (mLo + 180) / 360 * (1 << 25);
		double f = Math.toRadians(Math.max(-85, Math.min(85, mLa)));
		double yc = (1 - Math.log(Math.tan(f) + 1 / Math.cos(f)) / Math.PI) / 2 * (1 << 25);
		float k = (float) (UNIT * Math.cos(f) / mpp);
		boolean same = cache != null && Math.abs(cLa - mLa) < 1e-9 && Math.abs(cLo - mLo) < 1e-9 && cMpp == mpp && cW == map.width() && cH == map.height();
		if (!same) {
			Path path = new Path();
			float left = map.left - 8, right = map.right + 8, top = map.top - 8, bottom = map.bottom + 8;
			for (int i = 0; i < count; i++) {
				float x0 = (float) (cx + (box[4 * i] - xc) * k), x1 = (float) (cx + (box[4 * i + 2] - xc) * k);
				if (x1 < left || x0 > right) continue;
				float y0 = (float) (cy + (box[4 * i + 1] - yc) * k), y1 = (float) (cy + (box[4 * i + 3] - yc) * k);
				if (y1 < top || y0 > bottom) continue;
				if (x1 - x0 < 1.6f && y1 - y0 < 1.6f) continue;
				int a = start[i], b = start[i + 1];
				for (int j = a; j < b; j += 2) {
					float x = (float) (cx + (pts[j] - xc) * k), y = (float) (cy + (pts[j + 1] - yc) * k);
					if (j == a) path.moveTo(x, y);
					else path.lineTo(x, y);
				}
				path.close();
			}
			cache = path;
			cLa = mLa;
			cLo = mLo;
			cMpp = mpp;
			cW = map.width();
			cH = map.height();
		}
		p.setStyle(Paint.Style.FILL);
		p.setColor(fill);
		c.drawPath(cache, p);
		if (edgeW > 0) {
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(edgeW);
			p.setColor(edge);
			c.drawPath(cache, p);
		}
	}
}
