package ro.meteoalarm.android;

import android.content.Context;

/** v2.340: the relief (heights) of the saved areas; none is on the phone yet, so nothing is drawn. */
final class Relief {
	private Relief() {
	}

	static boolean has(Context ctx) {
		return false;
	}

	/** The height (m) at the place, NaN when the area is not saved. */
	static double height(Context ctx, double la, double lo) {
		return Double.NaN;
	}
}
