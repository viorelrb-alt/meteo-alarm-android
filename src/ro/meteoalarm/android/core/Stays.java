package ro.meteoalarm.android.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * v2.310 (Viorel 24.12): how long the phone stayed in each town, added up. A town with LONG hours
 * or more stays in the list of towns after the phone leaves it. Between two looks that found the
 * same town the phone is taken to have been there (at most GAP at a time).
 * Stored as text: "now TAB key TAB last-seen", then "key TAB minutes TAB last-day" lines.
 */
public final class Stays {
	public static final long LONG = 24 * 60, GAP = 12 * 60;
	private static final int FORGET = 90;

	private String now = "";
	private long seen;
	private final Map<String, long[]> mins = new LinkedHashMap<String, long[]>();

	public Stays(String text) {
		if (text == null) return;
		for (String line : text.split("\n")) {
			String[] p = line.split("\t", -1);
			if (p.length != 3) continue;
			try {
				if (p[0].equals("now")) {
					now = p[1];
					seen = Long.parseLong(p[2]);
				} else mins.put(p[0], new long[] { Long.parseLong(p[1]), Long.parseLong(p[2]) });
			} catch (NumberFormatException e) {
				// a broken line
			}
		}
	}

	/** The phone was found in C at time T (ms); true when this made C a town of a long stay. */
	public boolean seen(Cities.City c, long t) {
		String k = Visits.key(c);
		long[] m = mins.get(k);
		if (m == null) mins.put(k, m = new long[2]);
		long was = m[0];
		if (k.equals(now) && t > seen) m[0] += Math.min(GAP, (t - seen) / 60000);
		m[1] = t / 86400000L;
		// Less than a minute since the last look: its time is not lost.
		if (!k.equals(now) || t < seen || t - seen >= 60000) {
			now = k;
			seen = t;
		}
		List<String> old = new ArrayList<String>();
		for (Map.Entry<String, long[]> e : mins.entrySet()) if (m[1] - e.getValue()[1] > FORGET) old.add(e.getKey());
		for (String o : old) mins.remove(o);
		return was < LONG && m[0] >= LONG;
	}

	public boolean isLong(Cities.City c) {
		long[] m = mins.get(Visits.key(c));
		return m != null && m[0] >= LONG;
	}

	/** The user deleted C: its time starts again from zero. */
	public void forget(Cities.City c) {
		mins.remove(Visits.key(c));
	}

	@Override
	public String toString() {
		StringBuilder b = new StringBuilder("now\t").append(now).append('\t').append(seen);
		for (Map.Entry<String, long[]> e : mins.entrySet()) b.append('\n').append(e.getKey()).append('\t').append(e.getValue()[0]).append('\t').append(e.getValue()[1]);
		return b.toString();
	}
}
