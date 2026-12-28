package ro.meteoalarm.android;

import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.Crops;

/** v3.021: the geometry of the split window (polygons as lat, lon pairs, worked in local metres). */
final class SplitShape {
	private SplitShape() {
	}

	/** Metres per degree at the reference point, and the point. */
	static final class Plane {
		final double la0, lo0, kx;

		Plane(double[] around) {
			double[] c = Crops.centre(around);
			la0 = c[0];
			lo0 = c[1];
			kx = 111320 * Math.cos(Math.toRadians(la0));
		}

		double x(double lo) {
			return (lo - lo0) * kx;
		}

		double y(double la) {
			return (la - la0) * 111320;
		}

		double[] latLon(double x, double y) {
			return new double[] { la0 + y / 111320, lo0 + x / kx };
		}

		/** The polygon as {x, y} points. */
		List<double[]> flat(double[] p) {
			List<double[]> out = new ArrayList<double[]>();
			for (int i = 0; i + 1 < p.length; i += 2) out.add(new double[] { x(p[i + 1]), y(p[i]) });
			return out;
		}
	}

	/**
	 * The unit vector the slices go along: the long side of the parcel's tightest rectangle
	 * (LENGTHWISE: the length is divided) or the short one; pointing east, or else south.
	 */
	static double[] axis(Plane pl, double[] parcel, boolean lengthwise) {
		List<double[]> p = pl.flat(parcel);
		double best = Double.MAX_VALUE, ux = 1, uy = 0, lu = 0, lv = 0;
		for (int i = 0; i < p.size(); i++) {
			double[] a = p.get(i), b = p.get((i + 1) % p.size());
			double dx = b[0] - a[0], dy = b[1] - a[1], l = Math.hypot(dx, dy);
			if (l < 0.01) continue;
			dx /= l;
			dy /= l;
			double u0 = Double.MAX_VALUE, u1 = -u0, v0 = u0, v1 = -u0;
			for (double[] q : p) {
				double u = q[0] * dx + q[1] * dy, v = -q[0] * dy + q[1] * dx;
				u0 = Math.min(u0, u);
				u1 = Math.max(u1, u);
				v0 = Math.min(v0, v);
				v1 = Math.max(v1, v);
			}
			double area = (u1 - u0) * (v1 - v0);
			if (area < best - 1e-6) {
				best = area;
				ux = dx;
				uy = dy;
				lu = u1 - u0;
				lv = v1 - v0;
			}
		}
		if ((lu >= lv) != lengthwise) {
			double t = ux;
			ux = -uy;
			uy = t;
		}
		if (Math.abs(ux) >= Math.abs(uy) ? ux < 0 : uy > 0) {
			ux = -ux;
			uy = -uy;
		}
		return new double[] { ux, uy };
	}

	/** REGION between the fractions F0 and F1 of its area, counted along AXIS; null when empty. */
	static double[] slice(Plane pl, double[] region, double[] axis, double f0, double f1) {
		List<double[]> p = pl.flat(region);
		double total = area(p);
		if (total <= 0 || f1 - f0 <= 1e-6) return null;
		double t0 = at(p, axis, total * f0), t1 = at(p, axis, total * f1);
		List<double[]> out = p;
		if (f0 > 1e-6) out = clip(out, -axis[0], -axis[1], -t0);
		if (f1 < 1 - 1e-6) out = clip(out, axis[0], axis[1], t1);
		if (out.size() < 3) return null;
		double[] q = new double[out.size() * 2];
		for (int i = 0; i < out.size(); i++) {
			double[] ll = pl.latLon(out.get(i)[0], out.get(i)[1]);
			q[2 * i] = ll[0];
			q[2 * i + 1] = ll[1];
		}
		return q;
	}

	/** The position along AXIS that leaves area A behind it. */
	private static double at(List<double[]> p, double[] axis, double a) {
		double lo = Double.MAX_VALUE, hi = -lo;
		for (double[] q : p) {
			double t = q[0] * axis[0] + q[1] * axis[1];
			lo = Math.min(lo, t);
			hi = Math.max(hi, t);
		}
		for (int i = 0; i < 60; i++) {
			double mid = (lo + hi) / 2;
			if (area(clip(p, axis[0], axis[1], mid)) < a) lo = mid;
			else hi = mid;
		}
		return (lo + hi) / 2;
	}

	/** The part of P where nx*x + ny*y is at most T. */
	private static List<double[]> clip(List<double[]> p, double nx, double ny, double t) {
		List<double[]> out = new ArrayList<double[]>();
		for (int i = 0; i < p.size(); i++) {
			double[] a = p.get(i), b = p.get((i + 1) % p.size());
			double da = nx * a[0] + ny * a[1] - t, db = nx * b[0] + ny * b[1] - t;
			if (da <= 0) add(out, a);
			if (da < 0 && db > 0 || da > 0 && db < 0) {
				double s = da / (da - db);
				add(out, new double[] { a[0] + s * (b[0] - a[0]), a[1] + s * (b[1] - a[1]) });
			}
		}
		if (out.size() > 1 && near(out.get(0), out.get(out.size() - 1), 0.05)) out.remove(out.size() - 1);
		return out;
	}

	private static void add(List<double[]> l, double[] q) {
		if (l.isEmpty() || !near(l.get(l.size() - 1), q, 0.05)) l.add(q);
	}

	private static boolean near(double[] a, double[] b, double d) {
		return Math.hypot(a[0] - b[0], a[1] - b[1]) <= d;
	}

	private static double area(List<double[]> p) {
		double s = 0;
		for (int i = 0; i < p.size(); i++) {
			double[] a = p.get(i), b = p.get((i + 1) % p.size());
			s += a[0] * b[1] - b[0] * a[1];
		}
		return Math.abs(s) / 2;
	}

	static boolean inside(List<double[]> p, double x, double y) {
		boolean in = false;
		for (int i = 0, j = p.size() - 1; i < p.size(); j = i++) {
			double[] a = p.get(i), b = p.get(j);
			if ((a[1] > y) != (b[1] > y) && x < (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]) + a[0]) in = !in;
		}
		return in;
	}

	static double toEdge(List<double[]> p, double x, double y) {
		double best = Double.MAX_VALUE;
		for (int i = 0; i < p.size(); i++) best = Math.min(best, toSegment(p.get(i), p.get((i + 1) % p.size()), x, y));
		return best;
	}

	static double toSegment(double[] a, double[] b, double x, double y) {
		double dx = b[0] - a[0], dy = b[1] - a[1], l2 = dx * dx + dy * dy;
		double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - a[0]) * dx + (y - a[1]) * dy) / l2));
		return Math.hypot(x - a[0] - t * dx, y - a[1] - t * dy);
	}

	/** Whether the point lies more than a metre outside P. */
	static boolean outside(List<double[]> p, double[] q) {
		return !inside(p, q[0], q[1]) && toEdge(p, q[0], q[1]) > 1;
	}

	/** Whether the two polygons cover common ground (touching along a side does not count). */
	static boolean overlap(List<double[]> a, List<double[]> b) {
		return reaches(a, b) || reaches(b, a);
	}

	/** A corner, the middle of a side or the middle of A clearly inside B, or two sides crossing. */
	private static boolean reaches(List<double[]> a, List<double[]> b) {
		double mx = 0, my = 0;
		for (int i = 0; i < a.size(); i++) {
			double[] p = a.get(i), q = a.get((i + 1) % a.size());
			mx += p[0] / a.size();
			my += p[1] / a.size();
			if (deep(b, p[0], p[1]) || deep(b, (p[0] + q[0]) / 2, (p[1] + q[1]) / 2)) return true;
			for (int j = 0; j < b.size(); j++) if (cross(p, q, b.get(j), b.get((j + 1) % b.size()))) return true;
		}
		return inside(a, mx, my) && deep(b, mx, my);
	}

	private static boolean deep(List<double[]> p, double x, double y) {
		return inside(p, x, y) && toEdge(p, x, y) > 1;
	}

	private static boolean cross(double[] a, double[] b, double[] c, double[] d) {
		double d1x = b[0] - a[0], d1y = b[1] - a[1], d2x = d[0] - c[0], d2y = d[1] - c[1];
		double den = d1x * d2y - d1y * d2x;
		if (Math.abs(den) < 1e-9) return false;
		double s = ((c[0] - a[0]) * d2y - (c[1] - a[1]) * d2x) / den, t = ((c[0] - a[0]) * d1y - (c[1] - a[1]) * d1x) / den;
		double l1 = Math.hypot(d1x, d1y), l2 = Math.hypot(d2x, d2y);
		// well inside both sides (more than a metre from their ends)
		return s * l1 > 1 && (1 - s) * l1 > 1 && t * l2 > 1 && (1 - t) * l2 > 1;
	}
}
