package ro.meteoalarm.android;

import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * v3.021: the text of every visible TextView, checked at the size it was drawn (-Dfit=true in HelpShotTest):
 * cut with "...", one row too long, a word broken in two, a size smaller than the one asked (FitText shrank it),
 * a button or title on more than one row. Prints "FIT" lines, once for each view of each screen.
 */
final class FitAudit {
	static final Set<String> seen = new LinkedHashSet<String>();
	static int found;

	private FitAudit() {
	}

	/** The texts of the main screen (drawn on a canvas) that were drawn smaller than asked. */
	static void canvas(String screen) {
		java.util.List<String> l = ro.meteoalarm.android.core.Screen.fitLog;
		if (l == null) return;
		for (String e : new java.util.ArrayList<String>(l)) {
			String key = screen + "|canvas|" + e;
			if (seen.add(key)) {
				found++;
				int t = e.indexOf('\t');
				System.out.println("FITC " + screen + " [CANVAS-SHRUNK " + e.substring(0, t) + "] \"" + e.substring(t + 1).replace("\n", "/") + "\"");
			}
		}
		l.clear();
	}

	static void run(String screen, View v, int idx[]) {
		if (v.getVisibility() != View.VISIBLE) return;
		if (v instanceof TextView) one(screen, (TextView) v, idx[0]++);
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) run(screen, ((ViewGroup) v).getChildAt(i), idx);
	}

	private static void one(String screen, TextView t, int k) {
		CharSequence cs = t.getText();
		if (cs == null || cs.length() == 0 || t.getWidth() <= 0) return;
		String s = cs.toString();
		Layout l = t.getLayout();
		if (l == null) return;
		StringBuilder why = new StringBuilder();
		int n = l.getLineCount();
		boolean ell = false;
		for (int i = 0; i < n; i++) if (l.getEllipsisCount(i) > 0) ell = true;
		if (ell) why.append("CUT(...) ");
		int avail = t.getWidth() - t.getCompoundPaddingLeft() - t.getCompoundPaddingRight();
		if (n == 1 && !ell && t.getPaint().measureText(s) > avail + 1) why.append("OVER ");
		for (String w : s.split("\\s+")) if (w.length() > 1 && t.getPaint().measureText(w) > avail + 1 && n > 1) {
			why.append("WORD-BROKEN(" + w + ") ");
			break;
		}
		if (t instanceof FitText) {
			FitText f = (FitText) t;
			if (t.getTextSize() < f.base() - 0.6f) why.append("SHRUNK " + Math.round(100 * t.getTextSize() / f.base()) + "% ");
		}
		if (n > 1 && t.hasOnClickListeners() && s.length() < 40) why.append("BUTTON-" + n + "-ROWS ");
		else if (n > 1 && s.length() < 24 && !s.contains("\n")) why.append("LABEL-" + n + "-ROWS ");
		if (why.length() == 0) return;
		String key = screen + "|" + s + "|" + why;
		if (seen.add(key)) {
			found++;
			System.out.println("FIT " + screen + " #" + k + " [" + why.toString().trim() + "] \"" + s.replace("\n", "/") + "\" w=" + avail);
		}
	}
}
