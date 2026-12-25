package ro.meteoalarm.android.core;

/**
 * v2.340 (Viorel 25.12): the way back along a trail, to a point the user chose. The points between here and there
 * are reached one after the other (60 m, or the fix's accuracy): each one is told ("on the right way"). When the
 * phone gets farther from the next point than it has been, the state is first VERIFY (the GPS is read again, so one
 * wild fix does not make an alarm) and only after 3 good fixes in a row DEVIATED. When it comes closer again it is
 * back to OK. A road way to the next point, when there is one, can say the user is on it (ON_ROAD): then no alarm.
 */
public final class TrailReturn {
	public static final int OK = 0, VERIFY = 1, DEVIATED = 2, ARRIVED = 3;
	public static final int NONE = 0, PASSED = 1, SUSPECT = 2, DEVIATION = 3, BACK = 4, DONE = 5;
	public static final double REACH_M = 60, FAR_M = 150, BACK_M = 100, ACC_GOOD = 60;
	public static final int CONFIRM = 3;

	public final Trail trail;
	public final int target;
	/** The point being walked to, the last one reached (-1: none yet). */
	public int next, passed = -1;
	/** The point the way back started from (for the row of points shown). */
	public int from;
	public int state = OK;
	public double distNext = Double.NaN, best = Double.NaN;
	/** How many good fixes in a row were away from the next point. */
	public int away;
	private int closer;

	public TrailReturn(Trail t, int target) {
		trail = t;
		this.target = target;
		next = Math.max(target, t.size() - 1);
		from = next;
	}

	/** Starts from the point nearest to the place (a user in the middle of the trail starts there). */
	public void start(double la, double lo) {
		int bestI = trail.size() - 1;
		double bd = 1e18;
		for (int i = trail.size() - 1; i >= target; i--) {
			Trail.Pt p = trail.pts.get(i);
			double d = NavRoute.dist(la, lo, p.la, p.lo);
			if (d < bd - 1) {
				bd = d;
				bestI = i;
			}
		}
		next = bestI;
		from = bestI;
		best = Double.NaN;
		away = 0;
		state = OK;
	}

	/**
	 * A fix. ON_ROAD: the road way to the next point says the phone is on it (it overrides the away count).
	 * Returns what to tell: NONE, PASSED (point `passed`), SUSPECT, DEVIATION, BACK or DONE.
	 */
	public int update(double la, double lo, float acc, boolean onRoad) {
		if (state == ARRIVED) return NONE;
		Trail.Pt n = trail.pts.get(next);
		double d = NavRoute.dist(la, lo, n.la, n.lo);
		boolean good = Float.isNaN(acc) || acc <= ACC_GOOD;
		double reach = Math.max(REACH_M, Float.isNaN(acc) ? 0 : acc + 30);
		if (d <= reach && good) {
			passed = next;
			if (next <= target) {
				state = ARRIVED;
				return DONE;
			}
			next--;
			best = Double.NaN;
			away = 0;
			closer = 0;
			boolean was = state == DEVIATED;
			state = OK;
			distNext = NavRoute.dist(la, lo, trail.pts.get(next).la, trail.pts.get(next).lo);
			return was ? BACK : PASSED;
		}
		distNext = d;
		if (!good) return NONE;
		if (Double.isNaN(best) || d < best) best = d;
		int ev = NONE;
		if (state == DEVIATED) {
			closer = d < best + BACK_M ? closer + 1 : 0;
			if (closer >= 2 || onRoad) {
				state = OK;
				away = 0;
				closer = 0;
				best = d;
				return BACK;
			}
			return NONE;
		}
		if (d > best + FAR_M && !onRoad) away++;
		else away = 0;
		if (away >= CONFIRM) {
			state = DEVIATED;
			closer = 0;
			return DEVIATION;
		}
		if (away >= 1) {
			if (state != VERIFY) ev = SUSPECT;
			state = VERIFY;
		} else state = OK;
		return ev;
	}

	public double remaining(double la, double lo) {
		double m = distNext;
		if (Double.isNaN(m)) m = NavRoute.dist(la, lo, trail.pts.get(next).la, trail.pts.get(next).lo);
		for (int i = next; i > target; i--) m += NavRoute.dist(trail.pts.get(i).la, trail.pts.get(i).lo, trail.pts.get(i - 1).la, trail.pts.get(i - 1).lo);
		return m;
	}
}
