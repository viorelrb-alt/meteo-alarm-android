package ro.meteoalarm.android.core;

import java.util.Locale;

/**
 * v2.320 (Viorel 24.12): follows the phone along a NavRoute: how far it has gone, whether it is off
 * the way or walking back, the next turn, and which sound the screen-off guidance gives. One short
 * beep every 30 s on the way; two quick ones when off the way or going back; three when a turn is
 * within 50 m; a long tone on arrival.
 */
public final class NavGuide {
	public static final int NONE = 0, ON_WAY = 1, WRONG = 2, TURN = 3, ARRIVED = 4;
	/** More than this far (m) from the line is off the way. */
	public static final double OFF_M = 40;

	public NavRoute.Route route;
	public double along, off, remaining, toNext;
	public NavRoute.Step next;
	public boolean offRoute, reversed, arrived;
	private int segment, wrongRuns, backRuns, warned = -1;
	private long lastBeep;

	public NavGuide(NavRoute.Route r) {
		route = r;
		remaining = r.meters;
		lastBeep = 0;
		pickNext();
	}

	private void pickNext() {
		next = null;
		for (NavRoute.Step s : route.steps) if (s.turn != NavRoute.Step.START && s.meters > along + 5) {
			next = s;
			break;
		}
		toNext = next == null ? 0 : next.meters - along;
	}

	/** A new fix: LA, LO, the direction it moves in (-1: unknown), the speed (m/s), the time (ms). Returns the sound to make. */
	public int update(double la, double lo, float moveBearing, float speed, long now) {
		NavRoute.Fix f = NavRoute.locate(route, la, lo, Math.max(0, segment - 5));
		if (f.off > OFF_M) {
			NavRoute.Fix g = NavRoute.locate(route, la, lo, 0);
			if (g.off < f.off) f = g;
		}
		segment = f.segment;
		off = f.off;
		along = f.along;
		remaining = Math.max(0, route.meters - along);
		wrongRuns = off > OFF_M ? wrongRuns + 1 : 0;
		offRoute = wrongRuns >= 2;
		boolean back = moveBearing >= 0 && speed > 0.7f && Math.abs(NavRoute.diff(moveBearing, f.bearing)) > 120;
		backRuns = back && !offRoute ? backRuns + 1 : 0;
		reversed = backRuns >= 2;
		pickNext();
		if (remaining < 30 && !arrived) {
			arrived = true;
			return ARRIVED;
		}
		if (arrived) return NONE;
		if (offRoute || reversed) {
			if (now - lastBeep >= 8000) {
				lastBeep = now;
				return WRONG;
			}
			return NONE;
		}
		if (next != null && toNext < 50 && next.at != warned && next.turn != NavRoute.Step.ARRIVE) {
			warned = next.at;
			lastBeep = now;
			return TURN;
		}
		if (now - lastBeep >= 30000) {
			lastBeep = now;
			return ON_WAY;
		}
		return NONE;
	}

	// --- Words ------------------------------------------------------------------------------------------

	public static String distance(double m, boolean imperial) {
		if (imperial) {
			double ft = m * 3.28084;
			if (ft < 1000) return Math.max(10, Math.round(ft / 10) * 10) + " ft";
			return String.format(Locale.US, "%.1f mi", m / 1609.344).replace('.', Tr.dot());
		}
		if (m < 1000) return (m < 100 ? Math.max(10, Math.round(m / 10) * 10) : Math.round(m / 50) * 50) + " m";
		return String.format(Locale.US, "%.1f km", m / 1000).replace('.', Tr.dot());
	}

	/** "On foot" time for METERS, for example "~1 h 35 min". */
	public static String walk(double m) {
		long min = Math.max(1, Math.round(m / 1000 / 4.5 * 60));
		return "~" + (min >= 60 ? (min / 60) + " h " + (min % 60 > 0 ? (min % 60) + " min" : "") : min + " min").trim();
	}

	public static String turnWord(int t) {
		switch (t) {
		case NavRoute.Step.SLIGHT_RIGHT: return Tr.t("bear right", "ușor la dreapta");
		case NavRoute.Step.RIGHT: return Tr.t("turn right", "la dreapta");
		case NavRoute.Step.SHARP_RIGHT: return Tr.t("sharp right", "strâns la dreapta");
		case NavRoute.Step.SLIGHT_LEFT: return Tr.t("bear left", "ușor la stânga");
		case NavRoute.Step.LEFT: return Tr.t("turn left", "la stânga");
		case NavRoute.Step.SHARP_LEFT: return Tr.t("sharp left", "strâns la stânga");
		case NavRoute.Step.UTURN: return Tr.t("turn around", "întoarce-te");
		default: return Tr.t("go straight", "înainte");
		}
	}

	/** "In 300 m, turn right" (the first line of the card). */
	public String line(boolean imperial) {
		if (arrived) return Tr.t("You have arrived", "Ai ajuns");
		if (next == null) return Tr.t("Go on", "Mergi înainte");
		if (next.turn == NavRoute.Step.ARRIVE) return Tr.t("In %s you arrive", "În %s ajungi").replace("%s", distance(toNext, imperial));
		return Tr.t("In %s, %t", "În %s, %t").replace("%s", distance(toNext, imperial)).replace("%t", turnWord(next.turn));
	}

	/** "on DJ 304" (the second line), "" when the way has no name. */
	public String onWay() {
		if (next == null || next.name.length() == 0) return "";
		return Tr.t("on ", "pe ") + next.name;
	}
}
