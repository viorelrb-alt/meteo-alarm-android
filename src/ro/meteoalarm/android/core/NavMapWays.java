package ro.meteoalarm.android.core;

import java.util.List;

/**
 * v2.327 (Viorel 24.12): the roads of a map we prepared (OffMap, Overture) as the ways NavRoute walks on. The
 * lines end at the crossings, so two roads meet where an end of one has the same point as an end of the other.
 */
public final class NavMapWays {
	private NavMapWays() {
	}

	static double lon(int x) {
		return x / OffMap.ONE * 360 - 180;
	}

	static double lat(int y) {
		return Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * y / OffMap.ONE))));
	}

	/** The roads of M inside the box S, W, N, E (degrees) added to OUT; the railway and the water are left out. */
	public static int add(OffMap m, double s, double w, double n, double e, List<NavRoute.Way> out) {
		int x0 = OffMap.ux(w), x1 = OffMap.ux(e), y0 = OffMap.uy(n), y1 = OffMap.uy(s), c = 0;
		for (OffMap.Shape q : m.shapes) {
			byte cls;
			switch (q.kind) {
				case OffMap.SMALL: cls = NavRoute.STREET; break;
				case OffMap.MIDDLE: cls = NavRoute.TERTIARY; break;
				case OffMap.MAIN: cls = NavRoute.SECONDARY; break;
				case OffMap.BIG: cls = NavRoute.PRIMARY; break;
				default: continue;
			}
			if (q.x1 < x0 || q.x0 > x1 || q.y1 < y0 || q.y0 > y1) continue;
			double[] la = new double[q.x.length], lo = new double[q.x.length];
			for (int i = 0; i < la.length; i++) {
				la[i] = lat(q.y[i]);
				lo[i] = lon(q.x[i]);
			}
			out.add(new NavRoute.Way(cls, q.name, la, lo));
			c++;
		}
		return c;
	}
}
