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

	/** One line of the index: the file, its size and checksum, and the box of its comune. */
	private static final class Ent {
		String file, sha;
		long bytes;
		double s, w, n, e;

		boolean inside(double la, double lo) {
			return la >= s && la <= n && lo >= w && lo <= e;
		}

		double d2(double la, double lo) {
			double dy = (s + n) / 2 - la, dx = ((w + e) / 2 - lo) * Math.cos(Math.toRadians(la));
			return dx * dx + dy * dy;
		}
	}

	/** v2.332: the index is read once into this, not four numbers per line at every frame. */
	private static final class Idx {
		final List<Ent> all = new ArrayList<Ent>();
		final Map<String, Ent> byFile = new HashMap<String, Ent>();
		String drive = "";
	}

	private static Idx idx;
	private static Map<String, String> driveIds;
	/** Names of the files of buildings that are on the phone (null: read the folder again). */
	private static List<String> local;

	private static String text(File f) throws IOException {
		byte[] b = new byte[(int) f.length()];
		FileInputStream in = new FileInputStream(f);
		try {
			int off = 0;
			while (off < b.length) {
				int k = in.read(b, off, b.length - off);
				if (k < 0) break;
				off += k;
			}
		} finally {
			in.close();
		}
		return new String(b, "UTF-8");
	}

	private static void put(File f, byte[] b) throws IOException {
		File t = new File(f.getPath() + ".part");
		FileOutputStream o = new FileOutputStream(t);
		try {
			o.write(b);
		} finally {
			o.close();
		}
		t.renameTo(f);
	}

	/** The index from the copy on the phone, or from GitHub when FRESH; parsed once. */
	private static synchronized Idx index(Context ctx, boolean fresh) {
		if (idx == null || fresh) {
			Idx x = new Idx();
			File f = new File(dir(ctx), "index.txt");
			try {
				if (fresh) {
					put(f, bytes(BASE + "index.txt", 4 << 20));
					indexAt = System.currentTimeMillis();
					driveIds = null;
				}
				if (f.exists()) for (String l : text(f).split("\n")) {
					l = l.trim();
					if (l.startsWith("#drive=")) {
						x.drive = l.substring(7).trim();
						continue;
					}
					String[] p = l.split("\\|");
					if (p.length < 7) continue;
					try {
						Ent e = new Ent();
						e.file = p[0];
						e.bytes = Long.parseLong(p[1]);
						e.sha = p[2];
						e.s = Double.parseDouble(p[3]);
						e.w = Double.parseDouble(p[4]);
						e.n = Double.parseDouble(p[5]);
						e.e = Double.parseDouble(p[6]);
						x.all.add(e);
						x.byFile.put(e.file, e);
					} catch (NumberFormatException ex) {
						// a bad line
					}
				}
				idx = x;
			} catch (Exception e) {
				if (idx == null) idx = x;
			}
		}
		return idx;
	}

	private static String slug(String name) {
		return ro.meteoalarm.android.core.Warnings.fold(name).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
	}

	/** The id of the lines of Drive: "key=id" (the key is a file name or alias/<region>.txt). */
	private static synchronized String driveId(Context ctx, String key) {
		Idx x = index(ctx, false);
		if (x.drive.length() == 0) return null;
		if (driveIds == null) {
			Map<String, String> m = new HashMap<String, String>();
			File f = new File(dir(ctx), "drive-index.txt");
			try {
				if (!f.exists()) put(f, bytes("https://drive.google.com/uc?export=download&id=" + x.drive, 4 << 20));
				for (String l : text(f).split("\n")) {
					int i = l.indexOf('=');
					if (i > 0) m.put(l.substring(0, i).trim(), l.substring(i + 1).trim());
				}
			} catch (Exception e) {
				// Drive does not answer: GitHub only
			}
			driveIds = m;
		}
		return driveIds.get(key);
	}

	/** A file of the buildings: GitHub first, then the copy in Google Drive. */
	private static byte[] fetch(Context ctx, String key, int max) throws IOException {
		try {
			return bytes(BASE + key, max);
		} catch (IOException e) {
			String id = driveId(ctx, key);
			if (id == null) throw e;
			Log.w(ctx, "CLĂDIRI", key + " nu a venit de pe GitHub, încerc Google Drive: " + e);
			return bytes("https://drive.google.com/uc?export=download&id=" + id, max);
		}
	}

	/** Alias lines of a region (key|lat|lon|file): villages and hamlets that belong to a comune with its own file. */
	private static String aliasFile(Context ctx, String id, double la, double lo, boolean net) {
		if (id == null) return null;
		try {
			File f = new File(dir(ctx), "alias-" + id + ".txt");
			if (!f.exists()) {
				if (!net) return null;
				put(f, fetch(ctx, "alias/" + id + ".txt", 4 << 20));
			}
			String best = null;
			double bd = 0.0001;
			for (String l : text(f).split("\n")) {
				String[] p = l.trim().split("\\|");
				if (p.length < 4) continue;
				try {
					double dy = Double.parseDouble(p[1]) - la, dx = Double.parseDouble(p[2]) - lo, d = dx * dx + dy * dy;
					if (d < bd) {
						bd = d;
						best = p[3];
					}
				} catch (NumberFormatException e) {
					// a bad line
				}
			}
			return best;
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * The one file for a place: its alias, else the file named after it (region id + name) when its comune holds the
	 * place, else the comune whose box holds it (nearest centre). Never several: the neighbours are not taken.
	 */
	private static Ent pick(Context ctx, Idx x, String id, String name, double la, double lo, boolean net) {
		String a = aliasFile(ctx, id, la, lo, net);
		if (a != null && x.byFile.containsKey(a)) return x.byFile.get(a);
		if (id != null && name != null) {
			Ent e = x.byFile.get(id + "-" + slug(name) + ".bld");
			if (e != null && e.inside(la, lo)) return e;
		}
		Ent best = null;
		double bd = 1e18;
		for (Ent e : x.all) {
			if (!e.inside(la, lo)) continue;
			double d = e.d2(la, lo);
			if (d < bd) {
				bd = d;
				best = e;
			}
		}
		return best;
	}

	private static synchronized List<String> localFiles(Context ctx) {
		if (local == null) {
			List<String> l = new ArrayList<String>();
			String[] fs = dir(ctx).list();
			if (fs != null) for (String n : fs) if (n.endsWith(".bld")) l.add(n);
			local = l;
		}
		return local;
	}

	/** The buildings on the phone that cover LA, LO (none: the map has no buildings). */
	static synchronized List<Bld> get(Context ctx, double la, double lo) {
		List<Bld> r = new ArrayList<Bld>();
		for (String name : localFiles(ctx)) {
			Bld b = loaded.get(name);
			if (b == null) {
				try {
					b = read(new File(dir(ctx), name));
					loaded.put(name, b);
				} catch (Exception e) {
					Log.w(ctx, "CLĂDIRI", "fișierul " + name + " nu s-a putut citi: " + e);
					new File(dir(ctx), name).delete();
					local = null;
					continue;
				}
			}
			if (la >= b.s - 0.01 && la <= b.n + 0.01 && lo >= b.w - 0.01 && lo <= b.e + 0.01) r.add(b);
		}
		return r;
	}

	/** For the place under the phone: only its coordinates are known. */
	static void ensure(Context ctx, double la, double lo, Runnable done) {
		ensure(ctx, null, null, la, lo, done);
	}

	/** For a town of the list: its region id and name give the file. */
	static void ensure(Context ctx, ro.meteoalarm.android.core.Cities.City c, Runnable done) {
		ensure(ctx, Prepared.id(ctx, c), c.name, c.lat, c.lon, done);
	}

	/**
	 * Takes the file of the place when it exists and is not on the phone (in the background, with internet);
	 * the index is asked again once a day, so files that appear later come by themselves. DONE runs when a file came.
	 */
	static void ensure(final Context ctx, final String id0, final String name, final double la, final double lo, final Runnable done) {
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
					Idx x = index(app, false);
					boolean stale = x.all.isEmpty() || System.currentTimeMillis() - indexAt > DAY && new File(dir(app), "index.txt").lastModified() < System.currentTimeMillis() - DAY;
					if (stale) x = index(app, true);
					String id = id0 != null ? id0 : regionOf(app, la, lo);
					Ent e = pick(app, x, id, name, la, lo, true);
					if (e == null) return;
					File f = new File(dir(app), e.file);
					if (f.exists() && f.length() == e.bytes) return;
					try {
						byte[] b = fetch(app, e.file, 16 << 20);
						MessageDigest md = MessageDigest.getInstance("SHA-256");
						StringBuilder sb = new StringBuilder();
						for (byte q : md.digest(b)) sb.append(String.format("%02x", q));
						if (!sb.toString().equals(e.sha)) throw new IOException("suma de control nu se potrivește");
						put(f, b);
						synchronized (Bld.class) {
							loaded.remove(e.file);
							local = null;
						}
						Log.i(app, "CLĂDIRI", "descărcat " + e.file + " (" + b.length / 1024 + " KB)");
						if (done != null) done.run();
					} catch (Exception ex) {
						Log.w(app, "CLĂDIRI", "fișierul " + e.file + " nu a venit: " + ex);
					}
				} finally {
					synchronized (Bld.class) {
						busy = false;
					}
				}
			}
		}, "bld").start();
	}

	/** The region id of a point (Italy) from its country; null when not known. */
	private static String regionOf(Context ctx, double la, double lo) {
		try {
			String cc = Nav.country(ctx, null, la, lo);
			if (cc == null || cc.length() != 2) return null;
			return Prepared.id(ctx, cc, la, lo);
		} catch (Exception e) {
			return null;
		}
	}

	/** The buildings of the place go with its map (v2.331). */
	static synchronized void forget(Context ctx, ro.meteoalarm.android.core.Cities.City c) {
		Ent e = pick(ctx, index(ctx, false), Prepared.id(ctx, c), c.name, c.lat, c.lon, false);
		if (e == null) return;
		loaded.remove(e.file);
		new File(dir(ctx), e.file).delete();
		local = null;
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
