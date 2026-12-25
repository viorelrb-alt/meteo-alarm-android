package ro.meteoalarm.android.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.PriorityQueue;

/**
 * v2.320 (Viorel 24.12): NAVIGARE. A walking route over the roads and paths kept on the phone, found
 * without internet: the roads and paths are joined where they share a point (OpenStreetMap's ways),
 * the way is found by A*, and the turns are worked out from the bends of the line. Plain Java, so
 * that it can be tried on a computer.
 */
public final class NavRoute {
	/** The kinds of way, from the roughest to the busiest (they weigh differently on the way). */
	public static final byte PATH = 0, TRACK = 1, SERVICE = 2, STREET = 3, TERTIARY = 4, SECONDARY = 5, PRIMARY = 6;
	private static final double[] WEIGHT = { 1.15, 1.05, 1.0, 1.0, 1.05, 1.2, 1.5 };

	/** One way of the map: its kind, its name (or number) and its points. */
	public static final class Way {
		public final byte cls;
		public final String name;
		public final double[] lat, lon;

		public Way(byte cls, String name, double[] lat, double[] lon) {
			this.cls = cls;
			this.name = name == null ? "" : name;
			this.lat = lat;
			this.lon = lon;
		}
	}

	/** A turn on the way: at point AT, METERS from the start, TURN (see the constants), onto the way NAME. */
	public static final class Step {
		public static final int START = 0, SLIGHT_RIGHT = 1, RIGHT = 2, SHARP_RIGHT = 3, SLIGHT_LEFT = -1, LEFT = -2, SHARP_LEFT = -3, UTURN = 4, ARRIVE = 9;
		public final int at, turn;
		public final double meters;
		public final String name;

		Step(int at, double meters, int turn, String name) {
			this.at = at;
			this.meters = meters;
			this.turn = turn;
			this.name = name;
		}
	}

	/**
	 * v2.340: a straight line from FROM to TO as a route (no roads known there): start and arrival, no turns. The
	 * guidance shows the distance and the direction and warns when the phone goes the other way.
	 */
	public static Route straight(double la, double lo, double tla, double tlo) {
		Route r = new Route();
		r.lat = new double[] { la, tla };
		r.lon = new double[] { lo, tlo };
		r.meters = dist(la, lo, tla, tlo);
		r.cum = new double[] { 0, r.meters };
		r.steps.add(new Step(0, 0, Step.START, ""));
		r.steps.add(new Step(1, r.meters, Step.ARRIVE, ""));
		return r;
	}

	/** A found way: the line, how far each point is from the start, the turns. */
	public static final class Route {
		public double[] lat, lon, cum;
		public double meters;
		public final List<Step> steps = new ArrayList<Step>();
		/** The way starts this far (m) from the place asked for: the first leg is off any path. */
		public double lead;
	}

	private final HashMap<Long, Integer> index = new HashMap<Long, Integer>();
	private double[] nla = new double[1024], nlo = new double[1024];
	private int nodes;
	private final List<Way> ways;
	// The arcs (both ways of every piece), then sorted by their start node.
	private int[] first, to, wayOf;
	private float[] len;

	public NavRoute(List<Way> ways) {
		this.ways = ways;
		int arcs = 0;
		for (Way w : ways) arcs += 2 * Math.max(0, w.lat.length - 1);
		int[] af = new int[arcs], at = new int[arcs], aw = new int[arcs];
		float[] al = new float[arcs];
		int k = 0;
		for (int wi = 0; wi < ways.size(); wi++) {
			Way w = ways.get(wi);
			int prev = -1;
			for (int i = 0; i < w.lat.length; i++) {
				int n = node(w.lat[i], w.lon[i]);
				if (prev >= 0 && prev != n) {
					float d = (float) dist(nla[prev], nlo[prev], nla[n], nlo[n]);
					af[k] = prev; at[k] = n; aw[k] = wi; al[k++] = d;
					af[k] = n; at[k] = prev; aw[k] = wi; al[k++] = d;
				}
				prev = n;
			}
		}
		first = new int[nodes + 1];
		for (int i = 0; i < k; i++) first[af[i] + 1]++;
		for (int i = 0; i < nodes; i++) first[i + 1] += first[i];
		to = new int[k];
		wayOf = new int[k];
		len = new float[k];
		int[] fill = Arrays.copyOf(first, nodes);
		for (int i = 0; i < k; i++) {
			int p = fill[af[i]]++;
			to[p] = at[i];
			wayOf[p] = aw[i];
			len[p] = al[i];
		}
	}

	private int node(double la, double lo) {
		long key = ((Math.round(la * 1e6) + 90000000L) << 32) | (Math.round(lo * 1e6) + 180000000L);
		Integer n = index.get(key);
		if (n != null) return n;
		if (nodes == nla.length) {
			nla = Arrays.copyOf(nla, nodes * 2);
			nlo = Arrays.copyOf(nlo, nodes * 2);
		}
		nla[nodes] = la;
		nlo[nodes] = lo;
		index.put(key, nodes);
		return nodes++;
	}

	public int nodeCount() {
		return nodes;
	}

	// --- Geometry ----------------------------------------------------------------------------------

	public static double dist(double a1, double o1, double a2, double o2) {
		double dy = (a2 - a1) * 110540, dx = (o2 - o1) * 111320 * Math.cos(Math.toRadians((a1 + a2) / 2));
		return Math.sqrt(dx * dx + dy * dy);
	}

	public static double bearing(double a1, double o1, double a2, double o2) {
		double dy = (a2 - a1) * 110540, dx = (o2 - o1) * 111320 * Math.cos(Math.toRadians((a1 + a2) / 2));
		return (Math.toDegrees(Math.atan2(dx, dy)) + 360) % 360;
	}

	/** The difference B - A of two bearings, -180..180. */
	public static double diff(double a, double b) {
		return ((b - a + 540) % 360) - 180;
	}

	/** The N nodes nearest to LA, LO within MAX metres, nearest first. */
	private int[] nearest(double la, double lo, int n, double max) {
		int[] best = new int[n];
		double[] bd = new double[n];
		Arrays.fill(best, -1);
		Arrays.fill(bd, Double.MAX_VALUE);
		for (int i = 0; i < nodes; i++) {
			if (first[i + 1] == first[i]) continue;
			if (Math.abs(nla[i] - la) > max / 110000 || Math.abs(nlo[i] - lo) > max / 70000) continue;
			double d = dist(la, lo, nla[i], nlo[i]);
			if (d > max) continue;
			for (int j = 0; j < n; j++) if (d < bd[j]) {
				for (int m = n - 1; m > j; m--) {
					bd[m] = bd[m - 1];
					best[m] = best[m - 1];
				}
				bd[j] = d;
				best[j] = i;
				break;
			}
		}
		int c = 0;
		while (c < n && best[c] >= 0) c++;
		return Arrays.copyOf(best, c);
	}

	/** Whether the map has a road or path within METERS of the place. */
	public boolean near(double la, double lo, double meters) {
		return nearest(la, lo, 1, meters).length > 0;
	}

	// --- The way -----------------------------------------------------------------------------------

	/** The way from FROM to TO; null when the roads on the phone do not join the two. */
	public Route find(double la, double lo, double tla, double tlo) {
		int[] a = nearest(la, lo, 6, 600), b = nearest(tla, tlo, 8, 1200);
		if (a.length == 0 || b.length == 0) return null;
		boolean[] goal = new boolean[nodes];
		double reach = 0;
		for (int g : b) {
			goal[g] = true;
			reach = Math.max(reach, dist(tla, tlo, nla[g], nlo[g]));
		}
		double[] cost = new double[nodes];
		Arrays.fill(cost, Double.MAX_VALUE);
		int[] prev = new int[nodes], prevArc = new int[nodes];
		Arrays.fill(prev, -1);
		boolean[] done = new boolean[nodes];
		PriorityQueue<double[]> q = new PriorityQueue<double[]>(256, new java.util.Comparator<double[]>() {
			public int compare(double[] x, double[] y) {
				return Double.compare(x[0], y[0]);
			}
		});
		for (int s : a) {
			double c = dist(la, lo, nla[s], nlo[s]) * 1.5;
			if (c < cost[s]) {
				cost[s] = c;
				prevArc[s] = -1;
				q.add(new double[] { c + h(s, tla, tlo, reach), s });
			}
		}
		int end = -1;
		while (!q.isEmpty()) {
			int u = (int) q.poll()[1];
			if (done[u]) continue;
			done[u] = true;
			if (goal[u]) {
				end = u;
				break;
			}
			for (int e = first[u]; e < first[u + 1]; e++) {
				int v = to[e];
				if (done[v]) continue;
				double c = cost[u] + len[e] * WEIGHT[ways.get(wayOf[e]).cls];
				if (c < cost[v]) {
					cost[v] = c;
					prev[v] = u;
					prevArc[v] = e;
					q.add(new double[] { c + h(v, tla, tlo, reach), v });
				}
			}
		}
		if (end < 0) return null;
		int n = 0;
		for (int v = end; v >= 0; v = prev[v]) n++;
		int[] path = new int[n], arcs = new int[n];
		int i = n;
		for (int v = end; v >= 0; v = prev[v]) {
			path[--i] = v;
			arcs[i] = prevArc[v];
		}
		return startOnStreet(build(path, arcs, la, lo), la, lo);
	}

	/**
	 * v2.330: the way starts where the phone is on its street (the nearest point of a road within 60 m), not at the
	 * first crossing, so the phone is on the line and is not taken as off the way.
	 */
	private Route startOnStreet(Route r, double la, double lo) {
		double cl = Math.cos(Math.toRadians(la)), best = 60;
		double bla = Double.NaN, blo = Double.NaN;
		for (int i = 0; i < ways.size(); i++) {
			Way w = ways.get(i);
			for (int j = 0; j + 1 < w.lat.length; j++) {
				double ax = (w.lon[j] - lo) * 111320 * cl, ay = (w.lat[j] - la) * 110540, bx = (w.lon[j + 1] - lo) * 111320 * cl, by = (w.lat[j + 1] - la) * 110540;
				if (Math.min(ax, bx) > best || Math.max(ax, bx) < -best || Math.min(ay, by) > best || Math.max(ay, by) < -best) continue;
				double dx = bx - ax, dy = by - ay, l2 = dx * dx + dy * dy, t = l2 == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / l2));
				double d = Math.hypot(ax + t * dx, ay + t * dy);
				if (d < best) {
					best = d;
					bla = w.lat[j] + t * (w.lat[j + 1] - w.lat[j]);
					blo = w.lon[j] + t * (w.lon[j + 1] - w.lon[j]);
				}
			}
		}
		if (Double.isNaN(bla)) return r;
		double lead = dist(bla, blo, r.lat[0], r.lon[0]);
		if (lead < 3) {
			r.lead = dist(la, lo, bla, blo);
			return r;
		}
		int n = r.lat.length;
		double[] nla = new double[n + 1], nlo = new double[n + 1], ncum = new double[n + 1];
		nla[0] = bla;
		nlo[0] = blo;
		for (int i = 0; i < n; i++) {
			nla[i + 1] = r.lat[i];
			nlo[i + 1] = r.lon[i];
			ncum[i + 1] = r.cum[i] + lead;
		}
		List<Step> old = new ArrayList<Step>(r.steps);
		r.steps.clear();
		for (Step s : old) r.steps.add(new Step(s.turn == Step.START ? 0 : s.at + 1, s.turn == Step.START ? 0 : s.meters + lead, s.turn, s.name));
		r.lat = nla;
		r.lon = nlo;
		r.cum = ncum;
		r.meters += lead;
		r.lead = dist(la, lo, bla, blo);
		return r;
	}

	private double h(int v, double tla, double tlo, double reach) {
		return Math.max(0, dist(nla[v], nlo[v], tla, tlo) - reach);
	}

	private Route build(int[] path, int[] arcs, double la, double lo) {
		Route r = new Route();
		int n = path.length;
		r.lat = new double[n];
		r.lon = new double[n];
		r.cum = new double[n];
		for (int i = 0; i < n; i++) {
			r.lat[i] = nla[path[i]];
			r.lon[i] = nlo[path[i]];
			if (i > 0) r.cum[i] = r.cum[i - 1] + dist(r.lat[i - 1], r.lon[i - 1], r.lat[i], r.lon[i]);
		}
		r.meters = r.cum[n - 1];
		r.lead = dist(la, lo, r.lat[0], r.lon[0]);
		r.steps.add(new Step(0, 0, Step.START, nameAt(arcs, 1, n)));
		double lastAt = 0;
		for (int i = 1; i < n - 1; i++) {
			int j = i - 1;
			while (j > 0 && r.cum[i] - r.cum[j] < 15) j--;
			int k = i + 1;
			while (k < n - 1 && r.cum[k] - r.cum[i] < 15) k++;
			double d = diff(bearing(r.lat[j], r.lon[j], r.lat[i], r.lon[i]), bearing(r.lat[i], r.lon[i], r.lat[k], r.lon[k]));
			int deg = first[path[i] + 1] - first[path[i]];
			String was = wayName(arcs[i]), now = wayName(arcs[i + 1]);
			boolean other = !was.equals(now);
			double ad = Math.abs(d);
			if (r.cum[i] - lastAt < 25) continue;
			boolean turn = (deg > 2 && ad > 28) || ad > 70 || (other && ad > 20 && deg > 2);
			if (!turn) continue;
			int t = ad > 150 ? Step.UTURN : ad > 110 ? (d > 0 ? Step.SHARP_RIGHT : Step.SHARP_LEFT) : ad > 55 ? (d > 0 ? Step.RIGHT : Step.LEFT) : (d > 0 ? Step.SLIGHT_RIGHT : Step.SLIGHT_LEFT);
			r.steps.add(new Step(i, r.cum[i], t, now));
			lastAt = r.cum[i];
		}
		r.steps.add(new Step(n - 1, r.meters, Step.ARRIVE, ""));
		return r;
	}

	private String wayName(int arc) {
		return arc < 0 ? "" : ways.get(wayOf[arc]).name;
	}

	private String nameAt(int[] arcs, int i, int n) {
		for (int k = i; k < Math.min(n, i + 6); k++) {
			String s = wayName(arcs[k]);
			if (s.length() > 0) return s;
		}
		return "";
	}

	// --- Following a route ----------------------------------------------------------------------------

	/** Where a place is on a route: how far along it (m), how far off it (m), and the route's direction there. */
	public static final class Fix {
		public double along, off, bearing;
		public int segment;
	}

	/** The place LA, LO on route R, looking from segment FROM on (the nearest piece of the line). */
	public static Fix locate(Route r, double la, double lo, int from) {
		Fix f = new Fix();
		f.off = Double.MAX_VALUE;
		double cl = Math.cos(Math.toRadians(la));
		for (int i = Math.max(0, from); i < r.lat.length - 1; i++) {
			double ax = 0, ay = 0, bx = (r.lon[i + 1] - r.lon[i]) * 111320 * cl, by = (r.lat[i + 1] - r.lat[i]) * 110540;
			double px = (lo - r.lon[i]) * 111320 * cl, py = (la - r.lat[i]) * 110540;
			double l2 = bx * bx + by * by, t = l2 == 0 ? 0 : Math.max(0, Math.min(1, (px * bx + py * by) / l2));
			double d = Math.hypot(px - t * bx, py - t * by);
			if (d < f.off) {
				f.off = d;
				f.segment = i;
				f.along = r.cum[i] + t * Math.sqrt(l2);
				f.bearing = (Math.toDegrees(Math.atan2(bx, by)) + 360) % 360;
			}
		}
		return f;
	}
}
