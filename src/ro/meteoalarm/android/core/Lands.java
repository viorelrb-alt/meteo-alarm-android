package ro.meteoalarm.android.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * v2.310 (Viorel 24.12): the countries of Europe and the US states for the town search: the capital
 * (the map goes there), the language, the kind of division that stands for the Romanian county, and
 * the divisions themselves with the box each lies in (assets/lands.txt, assets/regions.txt).
 */
public final class Lands {
	public static final class Land {
		/** "it"; "us-TX" for a US state. */
		public final String area;
		public final double lat, lon;
		public final String en, ro, tz, lang, kind;

		Land(String[] p) {
			area = p[0];
			lat = Double.parseDouble(p[1]);
			lon = Double.parseDouble(p[2]);
			en = p[3];
			ro = p.length > 4 ? p[4] : p[3];
			tz = p.length > 5 ? p[5] : "";
			lang = p.length > 6 ? p[6] : "en";
			kind = p.length > 7 ? p[7] : "county";
		}

		public boolean us() {
			return area.startsWith("us-");
		}

		/** The two letters of the round button: "IT", "TX". */
		public String code() {
			return (us() ? area.substring(3) : area).toUpperCase();
		}

		/** The country as the towns carry it. */
		public String country() {
			return us() ? "us" : area;
		}
	}

	/** One division: its name and its box. */
	public static final class Div {
		public final String name;
		public final double s, w, n, e;

		Div(String[] p) {
			name = p[1];
			s = Double.parseDouble(p[2]);
			w = Double.parseDouble(p[3]);
			n = Double.parseDouble(p[4]);
			e = Double.parseDouble(p[5]);
		}

		public boolean holds(double la, double lo) {
			return la >= s && la <= n && lo >= w && lo <= e;
		}
	}

	private final Map<String, Land> all = new LinkedHashMap<String, Land>();
	private final Map<String, List<Div>> divs = new LinkedHashMap<String, List<Div>>();

	public Lands(String lands, String regions) {
		for (String line : lands.split("\n")) {
			if (line.length() == 0 || line.charAt(0) == '#') continue;
			String[] p = line.trim().split("\\|", -1);
			if (p.length < 4) continue;
			try {
				all.put(p[0], new Land(p));
			} catch (NumberFormatException e) {
				// a bad line
			}
		}
		for (String line : regions.split("\n")) {
			if (line.length() == 0 || line.charAt(0) == '#') continue;
			String[] p = line.trim().split("\\|", -1);
			if (p.length != 6) continue;
			try {
				List<Div> l = divs.get(p[0]);
				if (l == null) divs.put(p[0], l = new ArrayList<Div>());
				l.add(new Div(p));
			} catch (NumberFormatException e) {
				// a bad line
			}
		}
	}

	/** Country CC ("it") or state "us-TX"; null when not in the list. */
	public Land get(String area) {
		return all.get(area);
	}

	/** The countries (US = false) or the US states (US = true). */
	public List<Land> list(boolean us) {
		List<Land> l = new ArrayList<Land>();
		for (Land x : all.values()) if (x.us() == us) l.add(x);
		return l;
	}

	/** The divisions of AREA (empty when it has none). */
	public List<Div> divs(String area) {
		List<Div> l = divs.get(area);
		return l == null ? new ArrayList<Div>() : l;
	}

	/** The word for the country's division, in the app's language. */
	public static String kind(Land l) {
		String k = l == null ? "judet" : l.kind;
		if (k.equals("judet")) return Tr.t("County", "Județ");
		if (k.equals("county")) return Tr.t("County", "Comitat");
		if (k.equals("province")) return Tr.t("Province", "Provincie");
		if (k.equals("state")) return Tr.t("State", "Stat");
		if (k.equals("canton")) return Tr.t("Canton", "Canton");
		if (k.equals("district")) return Tr.t("District", "District");
		if (k.equals("voivodeship")) return Tr.t("Voivodeship", "Voievodat");
		if (k.equals("community")) return Tr.t("Community", "Comunitate");
		if (k.equals("municipality")) return Tr.t("Municipality", "Municipalitate");
		return Tr.t("Region", "Regiune");
	}
}
