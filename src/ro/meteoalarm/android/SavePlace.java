package ro.meteoalarm.android;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/**
 * Viorel 30.12: the Log always starts in Downloads (never where a copy of the parcels went); the statistics and the PDF
 * open where the last file of that kind was saved (the usual place when none is kept yet).
 */
final class SavePlace {
	private SavePlace() {
	}

	/** Adds the remembered place of KIND to the save intent (Android 8+); the usual picker when none. */
	static Intent at(Context ctx, String kind, Intent i) {
		try {
			if (kind.equals("log")) {
				if (android.os.Build.VERSION.SDK_INT >= 26) i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
						android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download"));
				return i;
			}
			String s = Fetcher.prefs(ctx).getString("saveAt_" + kind, null);
			if (s != null && android.os.Build.VERSION.SDK_INT >= 26) i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(s));
		} catch (Exception e) {
			// the usual place
		}
		return i;
	}

	/** Keeps where the file of KIND was saved. */
	static void keep(Context ctx, String kind, Uri where) {
		if (where == null || kind.equals("log")) return;
		try {
			Fetcher.prefs(ctx).edit().putString("saveAt_" + kind, where.toString()).apply();
		} catch (Exception e) {
			// nothing kept
		}
	}
}
