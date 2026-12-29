package ro.meteoalarm.android.core;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v3.022 (Viorel 28.12: "so you know whether there was none or the matching is wrong"): what a MeteoAlarm
 * feed says about a town, for the Log only. It matches as the screen does (the zone's folded name contains
 * one of the town's names) and, when that finds nothing, looks for zones with a similar name. Never throws.
 */
public final class WarnZones {
	private WarnZones() {}

	private static final int SIMILAR_MAX = 6, ZONES_MAX = 250;

	/** One warning for one zone, as the feed names it. */
	static final class Item {
		String zone = "", type = "";
		int level; // 0 not recognised
		long from, until;
	}

	/** A feed as read: the warnings in the country and their zones; error when it could not be read. */
	public static final class Feed {
		int warnings;
		final List<Item> items = new ArrayList<Item>();
		String error = "";

		/** "Toscana (galben), Sardegna (portocaliu)": each zone once, with its highest code, at most 250. */
		public String zones() {
			Map<String, Integer> m = new LinkedHashMap<String, Integer>();
			for (Item i : items) {
				if (i.zone.length() == 0) continue;
				Integer was = m.get(i.zone);
				if (was == null || i.level > was) m.put(i.zone, i.level);
			}
			List<String> names = new ArrayList<String>(m.keySet());
			java.util.Collections.sort(names);
			StringBuilder b = new StringBuilder();
			int n = 0;
			for (String z : names) {
				if (n++ == ZONES_MAX) {
					b.append(" … încă ").append(names.size() - ZONES_MAX);
					break;
				}
				if (b.length() > 0) b.append(", ");
				b.append(z).append(" (").append(code(m.get(z))).append(')');
			}
			return b.length() > 0 ? b.toString() : "(nicio zonă)";
		}
	}

	private static String code(int level) {
		return level == 1 ? "galben" : level == 2 ? "portocaliu" : level == 3 ? "roșu" : "fără cod";
	}

	/** The legacy ATOM feed (the one the screen uses). */
	public static Feed legacy(String xml) {
		Feed f = new Feed();
		try {
			if (xml.indexOf("<feed") < 0) {
				f.error = "nu e flux ATOM";
				return f;
			}
			String[] entries = xml.replace('\n', ' ').replace('\r', ' ').split("<entry");
			f.warnings = entries.length - 1;
			for (int k = 1; k < entries.length; k++) {
				String e = entries[k];
				Item i = new Item();
				i.zone = tag(e, "cap:areaDesc"); // as the file has it: the screen matches it like this
				String t = tag(e, "title").toLowerCase(Locale.US);
				i.level = t.startsWith("yellow") ? 1 : t.startsWith("orange") ? 2 : t.startsWith("red") ? 3 : 0;
				i.type = t.replaceFirst("^[a-z]+ ", "").replaceFirst(" warning.*$", "");
				i.from = time(tag(e, "cap:onset"));
				if (i.from == 0) i.from = time(tag(e, "cap:effective"));
				i.until = time(tag(e, "cap:expires"));
				f.items.add(i);
			}
		} catch (Exception e) {
			f.error = String.valueOf(e);
		}
		return f;
	}

	/** The new API's JSON. */
	@SuppressWarnings("unchecked")
	public static Feed api(String json) {
		Feed f = new Feed();
		try {
			Object root = Json.parse(json);
			if (!(root instanceof Map) || !((Map<String, Object>) root).containsKey("warnings")) {
				f.error = "lipsește „warnings”";
				return f;
			}
			List<Object> ws = Json.arr((Map<String, Object>) root, "warnings");
			f.warnings = ws.size();
			for (Object o : ws) {
				for (Object io : Json.arr(Json.obj(o, "alert"), "info")) {
					Map<String, Object> info = (Map<String, Object>) io;
					int level = WarnProbe.level(info);
					String type = String.valueOf(info.get("event"));
					for (Object po : Json.arr(info, "parameter")) {
						Map<String, Object> p = (Map<String, Object>) po;
						if ("awareness_type".equals(p.get("valueName"))) type = String.valueOf(p.get("value")).replaceFirst("^[0-9]+;\\s*", "");
					}
					long from = time(String.valueOf(info.get("onset")));
					if (from == 0) from = time(String.valueOf(info.get("effective")));
					long until = time(String.valueOf(info.get("expires")));
					for (Object ao : Json.arr(info, "area")) {
						Item i = new Item();
						Object d = ((Map<String, Object>) ao).get("areaDesc");
						i.zone = d == null ? "" : String.valueOf(d).trim();
						i.level = level;
						i.type = type;
						i.from = from;
						i.until = until;
						f.items.add(i);
					}
				}
			}
		} catch (Exception e) {
			f.error = String.valueOf(e);
		}
		return f;
	}

	/** True when the town's county or region is not known, so only its own name can be searched. */
	public static boolean unknownZone(Cities.City c) {
		if (!c.abroad()) return Cities.countyCode(c.county).length() == 0;
		if (c.country.equals("it") && ItZones.region(c.county, c.match) != null) return false;
		if (c.county.trim().length() == 0) return true;
		return Warnings.fold(c.county).equals(Warnings.fold(c.name)) && c.match.trim().length() == 0;
	}

	/** The town's search names, each once, without the too short ones (as the screen drops them). */
	public static List<String> names(Cities.City c) {
		Set<String> out = new LinkedHashSet<String>();
		for (String n : c.warnNames()) if (n != null && n.trim().length() >= 3) out.add(n.trim());
		return new ArrayList<String>(out);
	}

	/** The conclusion for a town: none, found (code and hours), possible mistake, or zone unknown. */
	public static String verdict(Feed f, Cities.City c, long now) {
		if (f.error.length() > 0) return "format neașteptat: " + f.error;
		String head = f.warnings + " avertizări în țară · ";
		List<String> keys = new ArrayList<String>();
		for (String n : names(c)) keys.add(Warnings.fold(n));
		List<Item> mine = new ArrayList<Item>();
		for (Item i : f.items) {
			String z = Warnings.fold(i.zone);
			for (String k : keys) {
				if (z.contains(k)) {
					mine.add(i);
					break;
				}
			}
		}
		if (!mine.isEmpty()) {
			// Merged by code and kind, as the screen does.
			Map<String, Item> active = new LinkedHashMap<String, Item>();
			Set<String> zones = new LinkedHashSet<String>(), noCode = new LinkedHashSet<String>();
			for (Item i : mine) {
				if (i.until <= now || i.from - now > 86400000L) continue;
				if (i.level == 0) {
					noCode.add(i.zone);
					continue;
				}
				zones.add(i.zone);
				String key = i.level + ":" + i.type.toLowerCase(Locale.US);
				Item s = active.get(key);
				if (s == null) {
					s = new Item();
					s.level = i.level;
					s.type = i.type;
					s.from = i.from;
					s.until = i.until;
					active.put(key, s);
				} else {
					s.from = Math.min(s.from, i.from);
					s.until = Math.max(s.until, i.until);
				}
			}
			if (!active.isEmpty()) {
				SimpleDateFormat d = new SimpleDateFormat("dd.MM HH:mm", Locale.US);
				StringBuilder b = new StringBuilder(head).append("AVERTIZARE GĂSITĂ pentru ").append(zones).append(':');
				for (Item i : active.values())
					b.append(" cod ").append(code(i.level)).append(' ').append(i.type).append(", ").append(d.format(new Date(i.from))).append(" - ").append(d.format(new Date(i.until))).append(';');
				return b.toString();
			}
			if (!noCode.isEmpty()) return head + "POSIBILĂ GREȘEALĂ: zona " + noCode + " se potrivește, dar codul de culoare nu e recunoscut";
			return head + "nicio avertizare activă în zona ta (" + mine.size() + " pentru zonă, expirate sau peste 24 h)";
		}
		List<String> near = similar(f, keys);
		if (!near.isEmpty()) return head + "POSIBILĂ GREȘEALĂ: nume asemănător, nepotrivit: " + near;
		if (unknownZone(c)) return head + "ZONA LOCALITĂȚII NU E CUNOSCUTĂ (caut doar numele ei)";
		return head + "nicio avertizare în zona ta";
	}

	/** Words that many zone names share: they alone make two names alike for nobody. */
	private static final Set<String> COMMON = new HashSet<String>(Arrays.asList(
			"judet", "judetul", "municipiul", "county", "province", "provincia", "region", "regione", "regiunea", "zona", "area", "district", "department",
			"coast", "coastal", "mountain", "mountains", "valley", "plain", "north", "south", "east", "west", "northern", "southern", "eastern", "western", "central",
			"nord", "centro", "centre", "norte", "oriental", "occidental", "upper", "lower", "alta", "alto", "bassa", "basso", "land", "kreis", "stadt",
			"castel", "monte", "montagne", "valle", "piana", "costa", "lago", "santa", "saint", "sankt"));

	private static List<String> similar(Feed f, List<String> keys) {
		Set<String> out = new LinkedHashSet<String>(), seen = new HashSet<String>();
		for (Item i : f.items) {
			if (out.size() >= SIMILAR_MAX) break;
			if (i.zone.length() == 0 || !seen.add(i.zone)) continue;
			String z = Warnings.fold(unescape(i.zone));
			for (String k : keys) {
				if (alike(z, k)) {
					out.add(i.zone);
					break;
				}
			}
		}
		return new ArrayList<String>(out);
	}

	/** Both folded. */
	static boolean alike(String zone, String key) {
		String z = zone.replaceAll("[^\\p{L}]", ""), k = key.replaceAll("[^\\p{L}]", "");
		// The same letters apart from spaces and signs, or one name inside the other.
		if (z.length() >= 4 && k.length() >= 4 && (z.contains(k) || k.contains(z))) return true;
		for (String a : zone.split("[^\\p{L}]+")) {
			if (a.length() < 4 || COMMON.contains(a)) continue;
			for (String b : key.split("[^\\p{L}]+")) {
				if (b.length() < 4 || COMMON.contains(b)) continue;
				if (a.equals(b)) return true;
				int n = Math.min(a.length(), b.length());
				if (n >= 5 && (a.startsWith(b) || b.startsWith(a))) return true;
				if (n >= 5 && distance(a, b) <= (n >= 7 ? 2 : 1)) return true;
			}
		}
		return false;
	}

	/** Letters changed, added or removed to get B from A. */
	private static int distance(String a, String b) {
		int[] row = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) row[j] = j;
		for (int i = 1; i <= a.length(); i++) {
			int diag = row[0];
			row[0] = i;
			for (int j = 1; j <= b.length(); j++) {
				int up = row[j];
				row[j] = Math.min(Math.min(row[j - 1] + 1, up + 1), diag + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
				diag = up;
			}
		}
		return row[b.length()];
	}

	private static String unescape(String s) {
		if (s.indexOf('&') < 0) return s;
		StringBuffer b = new StringBuffer();
		Matcher m = Pattern.compile("&#(x?)([0-9a-fA-F]+);").matcher(s);
		while (m.find()) {
			String r = m.group();
			try {
				r = new String(Character.toChars(Integer.parseInt(m.group(2), m.group(1).length() > 0 ? 16 : 10)));
			} catch (Exception e) {
				// kept as written
			}
			m.appendReplacement(b, Matcher.quoteReplacement(r));
		}
		m.appendTail(b);
		return b.toString().replace("&apos;", "'").replace("&quot;", "\"").replace("&amp;", "&");
	}

	private static String tag(String e, String n) {
		Matcher m = Pattern.compile("<" + n + "[^>]*>([^<]*)</" + n + ">", Pattern.CASE_INSENSITIVE).matcher(e);
		return m.find() ? m.group(1).trim() : "";
	}

	/** Epoch ms, 0 when missing or not a date. */
	private static long time(String s) {
		try {
			return Warnings.epoch(s.toUpperCase(Locale.US));
		} catch (Exception e) {
			return 0;
		}
	}
}
