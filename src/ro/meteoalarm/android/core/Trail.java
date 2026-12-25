package ro.meteoalarm.android.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v2.340 (Viorel 25.12): the trail of the emergency navigation. From the moment the navigation to the nearest
 * town starts, a point is saved at most every 10 minutes and only if the phone has moved more than 100 m from the
 * last point (standing still saves nothing, so the GPS can sleep). Every point is written to the file at once, so
 * it survives the app being closed or the phone restarting. A gap (the navigation was stopped, so no points were
 * saved for a while) is kept on the point that follows it and drawn dotted.
 */
public final class Trail {
	public static final long EVERY_MS = 10 * 60000L;
	public static final double MOVE_M = 100, ACC_MAX = 100;

	public static final class Pt {
		public final double la, lo;
		public final long time;
		/** True when navigation was off between this point and the one before it. */
		public final boolean gap;

		public Pt(double la, double lo, long time, boolean gap) {
			this.la = la;
			this.lo = lo;
			this.time = time;
			this.gap = gap;
		}
	}

	public final List<Pt> pts = new ArrayList<Pt>();
	private final File file;
	private boolean gapNext;
	/** A new point is wanted at once on the next good fix (the first point, or the first one after a pause). */
	private boolean eager = true;

	/** The trail kept in FILE (null: only in memory, for tests); an existing file is read. */
	public Trail(File file) {
		this.file = file;
		if (file != null && file.exists()) read();
		eager = pts.isEmpty();
	}

	private void read() {
		try {
			java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(file), "UTF-8"));
			try {
				String l;
				while ((l = r.readLine()) != null) {
					String[] a = l.trim().split(" ");
					if (a.length < 3) continue;
					try {
						pts.add(new Pt(Double.parseDouble(a[0]), Double.parseDouble(a[1]), Long.parseLong(a[2]), a.length > 3 && a[3].equals("1")));
					} catch (NumberFormatException e) {
						// a damaged line (the phone was switched off while writing): skipped
					}
				}
			} finally {
				r.close();
			}
		} catch (IOException e) {
			// an unreadable file is an empty trail
		}
	}

	/** The navigation was stopped (or the app closed): the next point saved is marked as after a gap. */
	public void pause() {
		if (!pts.isEmpty()) {
			gapNext = true;
			eager = true;
		}
	}

	/** The navigation goes on ("Continuă"). */
	public void resume() {
		pause();
	}

	/**
	 * A GPS fix. Returns true when it became a point. Fixes worse than ACC_MAX metres are not used (a bad fix is
	 * not a place the user has been to).
	 */
	public boolean offer(double la, double lo, float acc, long now) {
		if (!Float.isNaN(acc) && acc > ACC_MAX) return false;
		if (!pts.isEmpty()) {
			Pt l = pts.get(pts.size() - 1);
			double d = NavRoute.dist(l.la, l.lo, la, lo);
			if (d <= MOVE_M) return false;
			if (!eager && now - l.time < EVERY_MS) return false;
			add(new Pt(la, lo, now, gapNext));
		} else add(new Pt(la, lo, now, false));
		gapNext = false;
		eager = false;
		return true;
	}

	private void add(Pt p) {
		pts.add(p);
		if (file == null) return;
		try {
			File d = file.getParentFile();
			if (d != null && !d.exists()) d.mkdirs();
			FileOutputStream o = new FileOutputStream(file, true);
			try {
				o.write(String.format(Locale.US, "%.6f %.6f %d %d\n", p.la, p.lo, p.time, p.gap ? 1 : 0).getBytes("UTF-8"));
				o.getFD().sync();
			} finally {
				o.close();
			}
		} catch (IOException e) {
			// the point stays in memory; the next one is tried again
		}
	}

	public int size() {
		return pts.size();
	}

	/** Metres along the trail, point to point (a straight line between points is the shortest it can have been). */
	public double meters() {
		double m = 0;
		for (int i = 1; i < pts.size(); i++) m += NavRoute.dist(pts.get(i - 1).la, pts.get(i - 1).lo, pts.get(i).la, pts.get(i).lo);
		return m;
	}

	public void delete() {
		pts.clear();
		if (file != null) file.delete();
		gapNext = false;
		eager = true;
	}
}
