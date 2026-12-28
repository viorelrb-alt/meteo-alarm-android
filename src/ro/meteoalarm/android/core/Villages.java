package ro.meteoalarm.android.core;

import java.util.ArrayList;
import java.util.List;

/**
 * v4.20 (Viorel): every locality of Romania, villages too (assets/villages.txt, "county|name|lat|lon"),
 * for the big compass and for the location when no map service answers. Not a town list to choose
 * from: a village joins the town list only when the phone passes through it (see Visits).
 */
public final class Villages {
	private final String[] county, name, alt;
	private final float[] lat, lon;
	/** v2.310: 0 a city, 1 a town, 2 a village (also when the list does not say), 3 smaller. */
	private final byte[] rank;
	/** v2.332: coordinates not sure (the 5th field is 9): kept for the search, never given as a place near, never a way to it. */
	private final boolean[] unsure;
	public final int size;
	/** v4.40: the country of the list ("ro", "us", "de"...) and the box its places lie in. */
	public final String country;
	private float minLa = 90, maxLa = -90, minLo = 180, maxLo = -180;

	public Villages(String text) {
		this(text, "ro");
	}

	public Villages(String text, String country) {
		this.country = country;
		List<String[]> rows = new ArrayList<String[]>();
		for (String line : text.split("\n")) {
			if (line.length() == 0 || line.charAt(0) == '#') continue;
			String[] p = line.trim().split("\\|");
			if (p.length >= 4 && p.length <= 6) rows.add(p);
		}
		int n = 0;
		county = new String[rows.size()];
		name = new String[rows.size()];
		alt = new String[rows.size()];
		lat = new float[rows.size()];
		lon = new float[rows.size()];
		rank = new byte[rows.size()];
		unsure = new boolean[rows.size()];
		for (String[] p : rows) {
			try {
				lat[n] = Float.parseFloat(p[2]);
				lon[n] = Float.parseFloat(p[3]);
				county[n] = p[0].intern();
				name[n] = p[1];
				rank[n] = p.length >= 5 ? Byte.parseByte(p[4]) : 2;
				if (rank[n] == 9) {
					unsure[n] = true;
					rank[n] = 3;
				}
				alt[n] = p.length == 6 ? p[5] : "";
				minLa = Math.min(minLa, lat[n]);
				maxLa = Math.max(maxLa, lat[n]);
				minLo = Math.min(minLo, lon[n]);
				maxLo = Math.max(maxLo, lon[n]);
				n++;
			} catch (NumberFormatException e) {
				// a bad line
			}
		}
		size = n;
	}

	/** v2.161: locality I's name and place (for the names drawn over the maps). */
	public String name(int i) {
		return name[i];
	}

	/** v2.311: the name in its own country when name() is the one in the app's language, else "". */
	public String alt(int i) {
		return alt[i];
	}

	public boolean unsure(int i) {
		return unsure[i];
	}

	public int rank(int i) {
		return rank[i];
	}

	public String county(int i) {
		return county[i];
	}

	public float lat(int i) {
		return lat[i];
	}

	public float lon(int i) {
		return lon[i];
	}

	/** The N localities nearest to LAT, LON, nearest first. */
	public List<Cities.City> nearest(double la, double lo, int n) {
		double k = Math.cos(Math.toRadians(la));
		int[] best = new int[n];
		double[] bd = new double[n];
		int have = 0;
		for (int i = 0; i < size; i++) {
			if (unsure[i]) continue;
			double dy = lat[i] - la, dx = (lon[i] - lo) * k, d = dx * dx + dy * dy;
			if (have == n && d >= bd[n - 1]) continue;
			int j = Math.min(have, n - 1);
			while (j > 0 && bd[j - 1] > d) {
				bd[j] = bd[j - 1];
				best[j] = best[j - 1];
				j--;
			}
			bd[j] = d;
			best[j] = i;
			if (have < n) have++;
		}
		List<Cities.City> out = new ArrayList<Cities.City>();
		for (int i = 0; i < have; i++) {
			int x = best[i];
			out.add(new Cities.City(country, county[x], name[x], Math.round(lat[x] * 10000) / 10000.0, Math.round(lon[x] * 10000) / 10000.0, ""));
		}
		return out;
	}

	/** Whether LAT, LON lies in the box of the list's places (with about 30 km around it). */
	public boolean covers(double la, double lo) {
		return size > 0 && la >= minLa - 0.3 && la <= maxLa + 0.3 && lo >= minLo - 0.4 && lo <= maxLo + 0.4;
	}

	/** The locality nearest to LAT, LON when it is at most KM away (null otherwise or outside the list's area). */
	public Cities.City at(double la, double lo, double km) {
		if (!covers(la, lo)) return null;
		List<Cities.City> l = nearest(la, lo, 1);
		if (l.isEmpty()) return null;
		Cities.City c = l.get(0);
		double dy = (c.lat - la) * 111.2, dx = (c.lon - lo) * 111.2 * Math.cos(Math.toRadians(la));
		return Math.sqrt(dx * dx + dy * dy) <= km ? c : null;
	}

	/** How near a village's centre the phone is to be in it, and how far that centre is from the town's. */
	private static final double PART_KM = 1.5, APART_KM = 2.5;

	/**
	 * v3.026.01 (Viorel 21.12: in Slobozia Nouă the app showed Slobozia): the village of TOWN at
	 * LA LO, when it lies apart from the town: the nearest locality is within PART_KM, its centre
	 * at least APART_KM from TOWN's (same county) and nearer to the phone; else null. The map
	 * service names the whole municipality there; districts near the centre keep the town's name.
	 */
	public Cities.City part(double la, double lo, String town) {
		Cities.City v = at(la, lo, PART_KM);
		if (v == null || town == null) return null;
		String t = Warnings.fold(town);
		if (Warnings.fold(v.name).equals(t)) return null;
		for (int i = 0; i < size; i++) {
			if (!county[i].equals(v.county) || !Warnings.fold(name[i]).equals(t)) continue;
			boolean apart = km(lat[i], lon[i], v.lat, v.lon) >= APART_KM;
			return apart && km(la, lo, v.lat, v.lon) < km(la, lo, lat[i], lon[i]) ? v : null;
		}
		return null;
	}

	private static double km(double la1, double lo1, double la2, double lo2) {
		double dy = (la2 - la1) * 111.2, dx = (lo2 - lo1) * 111.2 * Math.cos(Math.toRadians(la1));
		return Math.sqrt(dx * dx + dy * dy);
	}
}
