package ro.meteoalarm.android;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/** Viorel 30.12: the "save" pickers (log, statistics, PDF) open where the last file of that kind was saved, not always in Downloads. */
final class SavePlace {
	private SavePlace() {
	}

	/** Adds the remembered place of KIND to the save intent (Android 8+); the usual picker when none. */
	static Intent at(Context ctx, String kind, Intent i) {
		try {
			String s = Fetcher.prefs(ctx).getString("saveAt_" + kind, null);
			if (s != null && android.os.Build.VERSION.SDK_INT >= 26) i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(s));
		} catch (Exception e) {
			// the usual place
		}
		return i;
	}

	/** Keeps where the file of KIND was saved. */
	static void keep(Context ctx, String kind, Uri where) {
		if (where == null) return;
		try {
			Fetcher.prefs(ctx).edit().putString("saveAt_" + kind, where.toString()).apply();
		} catch (Exception e) {
			// nothing kept
		}
	}
}
