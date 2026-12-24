package ro.meteoalarm.android.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * v2.290 (Viorel 12.12): the new MeteoAlarm API (feeds.meteoalarm.org/api/v1/warnings/feeds-COUNTRY, JSON:
 * {"warnings":[{"uuid", "alert":{"info":[{"event","severity","onset","expires","parameter":[{"valueName":"awareness_level",
 * "value":"2; yellow; Moderate"}],"area":[{"areaDesc","geocode":[...]}]}]}}]}) is only TESTED: the screen
 * keeps the legacy feed; this reads the new answer for a town, so the Log can compare the two. Never throws.
 */
public final class WarnProbe {
	private WarnProbe() {}

	/** The new API's URL for country slug SLUG ("romania"). */
	public static String url(String slug) {
		return "https://feeds.meteoalarm.org/api/v1/warnings/feeds-" + slug;
	}

	/** What a feed holds for a town: how many alerts, and the levels of the groups (level+type) for the town. */
	public static final class Result {
		public int alerts = -1;
		public final List<Integer> levels = new ArrayList<Integer>();
		public String error = "";

		/** "3 în feed, 2 grupuri pentru oraș [1,2]". */
		public String text() {
			if (error.length() > 0) return "format neașteptat: " + error;
			return alerts + " alerte în feed, " + levels.size() + " grupuri pentru oraș " + levels;
		}

		/** True when both found the same levels for the town. */
		public boolean same(Result o) {
			return o != null && error.length() == 0 && o.error.length() == 0 && levels.equals(o.levels);
		}
	}

	/** The same count from the legacy ATOM feed, for the comparison. */
	public static Result legacy(String xml, String[] names, long now) {
		Result r = new Result();
		try {
			r.alerts = xml.split("<entry").length - 1;
			for (Warnings.Warn w : Warnings.parse(xml, names, now)) r.levels.add(w.level);
			Collections.sort(r.levels);
		} catch (Exception e) {
			r.error = String.valueOf(e);
		}
		return r;
	}

	/** The new API's JSON for the town's NAMES (county, region…). */
	@SuppressWarnings("unchecked")
	public static Result parse(String json, String[] names, long now) {
		Result r = new Result();
		try {
			Object root = Json.parse(json);
			if (!(root instanceof Map)) {
				r.error = "nu e obiect JSON";
				return r;
			}
			List<Object> ws = Json.arr((Map<String, Object>) root, "warnings");
			if (ws.isEmpty() && !((Map<String, Object>) root).containsKey("warnings")) {
				r.error = "lipsește „warnings”";
				return r;
			}
			r.alerts = ws.size();
			List<String> keys = new ArrayList<String>();
			for (String n : names) if (n != null && n.trim().length() >= 3) keys.add(Warnings.fold(n.trim()));
			List<String> seen = new ArrayList<String>();
			for (Object o : ws) {
				Map<String, Object> alert = Json.obj(o, "alert");
				for (Object io : Json.arr(alert, "info")) {
					Map<String, Object> info = (Map<String, Object>) io;
					boolean hit = false;
					for (Object ao : Json.arr(info, "area")) {
						String ad = Warnings.fold(String.valueOf(((Map<String, Object>) ao).get("areaDesc")));
						for (String k : keys) if (ad.contains(k)) hit = true;
					}
					if (!hit) continue;
					int lv = level(info);
					if (lv == 0) continue;
					long on = Warnings.epoch(String.valueOf(info.get("onset")));
					if (on == 0) on = Warnings.epoch(String.valueOf(info.get("effective")));
					long ex = Warnings.epoch(String.valueOf(info.get("expires")));
					if (ex <= now || on - now > 86400000L) continue;
					// One group per level and type, as the legacy parser does (the two languages of an alert count once).
					String key = lv + ":" + type(info);
					if (seen.contains(key)) continue;
					seen.add(key);
					r.levels.add(lv);
				}
			}
			Collections.sort(r.levels);
		} catch (Exception e) {
			r.error = String.valueOf(e);
		}
		return r;
	}

	/** v2.327: the zones (areaDesc) that the new feed names, each once, at most MAX, for the Log when no zone fits the town. */
	@SuppressWarnings("unchecked")
	public static List<String> areas(String json, int max) {
		List<String> out = new ArrayList<String>();
		try {
			Object root = Json.parse(json);
			if (!(root instanceof Map)) return out;
			for (Object o : Json.arr((Map<String, Object>) root, "warnings")) {
				for (Object io : Json.arr(Json.obj(o, "alert"), "info")) {
					for (Object ao : Json.arr((Map<String, Object>) io, "area")) {
						String d = String.valueOf(((Map<String, Object>) ao).get("areaDesc")).trim();
						if (d.length() > 0 && !out.contains(d) && out.size() < max) out.add(d);
					}
				}
			}
		} catch (Exception e) {
			// nothing to list
		}
		return out;
	}

	/** The kind of warning, the same in every language: "awareness_type" ("1; Wind" gives 1), else the event's words. */
	@SuppressWarnings("unchecked")
	private static String type(Map<String, Object> info) {
		for (Object po : Json.arr(info, "parameter")) {
			Map<String, Object> p = (Map<String, Object>) po;
			if ("awareness_type".equals(p.get("valueName"))) return String.valueOf(p.get("value")).split(";")[0].trim();
		}
		return String.valueOf(info.get("event")).toLowerCase().replaceAll("^(yellow|orange|red) ", "").replaceAll(" warning.*$", "");
	}

	/** 1 yellow, 2 orange, 3 red, 0 other: from "awareness_level", else from "severity". */
	@SuppressWarnings("unchecked")
	private static int level(Map<String, Object> info) {
		for (Object po : Json.arr(info, "parameter")) {
			Map<String, Object> p = (Map<String, Object>) po;
			if ("awareness_level".equals(p.get("valueName"))) {
				String v = String.valueOf(p.get("value")).trim().toLowerCase();
				if (v.contains("yellow") || v.startsWith("2")) return 1;
				if (v.contains("orange") || v.startsWith("3")) return 2;
				if (v.contains("red") || v.startsWith("4")) return 3;
				return 0;
			}
		}
		String sv = String.valueOf(info.get("severity")).toLowerCase();
		return sv.equals("moderate") ? 1 : sv.equals("severe") ? 2 : sv.equals("extreme") ? 3 : 0;
	}
}
