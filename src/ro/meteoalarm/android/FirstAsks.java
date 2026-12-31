package ro.meteoalarm.android;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.240 (Viorel 2026-11-30, inventar §6): the "Before you start" window: every permission the app
 * uses on one page (Location, Notifications, Run in the background), each with its own Allow, plus
 * Allow all and Not now. The idea comes from KoLib's first-run screen; the code is written here from
 * scratch (KoLib is GPL-3.0). It replaces the chain Location, then Notifications. The states are read
 * from Android each time the window is drawn (after an answer and when the app comes back).
 */
final class FirstAsks {
	static final int LOC = 0, NOTIFY = 1, BATTERY = 2, BGLOC = 3, ROWS = 4;

	interface Host {
		/** The row's permission is still missing. */
		boolean missing(int row);

		/** Android no longer asks (two refusals): the row's button opens the phone's settings. */
		boolean blocked(int row);

		/** Asks for the row's permission (the question of Android or the settings). */
		void allow(int row);

		/** The window closed (ALL: everything is allowed). */
		void closed(boolean all);
	}

	private final Activity a;
	private final Host h;
	private Dialog d;
	private boolean dark;
	/** "Allow all" is going through the rows; the rows already tried once (so no loop). */
	private boolean all;
	private final boolean[] tried = new boolean[ROWS];
	private long askedAt;

	FirstAsks(Activity a, Host h) {
		this.a = a;
		this.h = h;
	}

	/** The rows that apply on this phone. */
	static boolean applies(int row) {
		if (row == BGLOC) return Build.VERSION.SDK_INT >= 29; // v2.300: "Allow all the time" exists from Android 10
		return row != BATTERY || Build.VERSION.SDK_INT >= 23;
	}

	/**
	 * Something is missing (the window is worth showing at the start). v2.300: location all the
	 * time does not open the window by itself (only the widgets that follow the position need it).
	 */
	boolean anyMissing() {
		for (int k = 0; k < 3; k++) if (applies(k) && h.missing(k)) return true;
		return false;
	}

	/** Some row of the window is missing (location all the time too). */
	private boolean anyRowMissing() {
		for (int k = 0; k < ROWS; k++) if (applies(k) && h.missing(k)) return true;
		return false;
	}

	boolean isOpen() {
		return d != null && d.isShowing();
	}

	void show(boolean dark) {
		this.dark = dark;
		all = false;
		java.util.Arrays.fill(tried, false);
		Log.i(a, "ACORD", "ecranul „Înainte să începi” afișat");
		build();
	}

	/** v2.345: the phone turned: the window drawn again for the new screen. */
	void turned() {
		if (isOpen()) build();
	}

	/** After an answer or a return to the app: the rows again; with Allow all, the next one. */
	void refresh() {
		if (!isOpen()) return;
		if (all && System.currentTimeMillis() - askedAt < 1200) {
			build(); // the answer and the return to the app come together: one step at a time
			return;
		}
		if (all) {
			for (int k = 0; k < ROWS; k++)
				if (applies(k) && h.missing(k) && !tried[k]) {
					tried[k] = true;
					askedAt = System.currentTimeMillis();
					Log.i(a, "ACORD", "Permite tot: " + name(k));
					h.allow(k);
					build();
					return;
				}
			all = false;
			if (!anyRowMissing()) {
				Log.i(a, "ACORD", "Permite tot: totul e permis");
				close(true);
				return;
			}
		}
		build();
	}

	private void close(boolean ok) {
		if (d != null) d.dismiss();
		d = null;
		h.closed(ok);
	}

	private static String name(int k) {
		return k == LOC ? "localizare" : k == NOTIFY ? "notificări" : k == BGLOC ? "localizare tot timpul" : "rulare în fundal";
	}

	private void build() {
		final float dp = a.getResources().getDisplayMetrics().density, ts = TextSize.get(a);
		Typeface reg = Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Regular.ttf"), bold = Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Bold.ttf");
		int ink = Theme.ink(dark), dim = Theme.dim(dark);
		if (d == null) {
			d = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
			d.setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
				public void onCancel(android.content.DialogInterface x) {
					Log.i(a, "ACORD", "„Înainte să începi”: închis cu Înapoi");
					d = null;
					h.closed(false);
				}
			});
		}
		FrameLayout root = new FrameLayout(a);
		root.setBackgroundColor(Glass.scrim(dark));
		LinearLayout col = new LinearLayout(a);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setClickable(true);
		// v2.345 (Viorel): in landscape two columns: the words and the two buttons left, the permissions right.
		final boolean land = a.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		col.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
		LinearLayout left = col;
		if (land) {
			left = new LinearLayout(a);
			left.setOrientation(LinearLayout.VERTICAL);
			col.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
		}
		int pad = Math.round(22 * dp);
		col.setPadding(pad, Math.round(20 * dp), pad, Math.round(18 * dp));
		android.graphics.drawable.GradientDrawable pb = Glass.panelBg(dark, 24 * dp, dp);
		pb.setColor(Glass.alpha(Theme.page(dark), land ? 1f : dark ? 0.94f : 0.96f));
		col.setBackground(pb);
		FitText t = new FitText(a, 1, 0.5f).title();
		t.setTypeface(bold);
		t.setTextColor(ink);
		t.setIncludeFontPadding(false);
		TextSize.size(t, 22, ts);
		t.setText(Tr.t("Before you start", "Înainte să începi"));
		if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
		left.addView(t);
		TextView m = new TextView(a);
		m.setTypeface(reg);
		m.setTextColor(dim);
		TextSize.size(m, 15, ts);
		m.setLineSpacing(0, 1.12f);
		m.setText(Tr.t("Meteo Alarm works best with these. Each one can be changed later in the phone's settings.", "Meteo Alarm merge cel mai bine cu acestea. Fiecare se poate schimba mai târziu din setările telefonului."));
		m.setPadding(0, Math.round(8 * dp), 0, Math.round(6 * dp));
		left.addView(m);
		LinearLayout card = new LinearLayout(a);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setBackground(Glass.cardBg(dark, 16 * dp, dp));
		card.setPadding(Math.round(14 * dp), Math.round(4 * dp), Math.round(10 * dp), Math.round(4 * dp));
		String[][] rows = { { "locate", Tr.t("Location", "Localizare"), Tr.t("The forecast and the warnings for the exact place where you are.", "Prognoza și avertizările pentru locul exact în care ești.") },
				{ "bell", Tr.t("Notifications", "Notificări"), Tr.t("Rain, warnings and earthquakes, even with the app closed.", "Ploaie, avertizări și cutremure, chiar cu aplicația închisă.") },
				{ "background", Tr.t("Run in the background", "Rulare în fundal"), Tr.t("So the rain alerts come on time, not late.", "Ca alertele de ploaie să vină la timp, nu cu întârziere.") },
				{ "locate", Tr.t("Allow all the time", "Permite tot timpul"), Tr.t("Location also with the app closed, so the widgets follow your position.", "Locația și cu aplicația închisă, ca widgeturile să urmeze poziția ta.") } };
		boolean first = true;
		for (int k = 0; k < ROWS; k++) {
			if (!applies(k)) continue;
			final int row = k;
			boolean miss = h.missing(k), blk = miss && h.blocked(k);
			if (!first) {
				View ln = new View(a);
				ln.setBackgroundColor(Glass.edge(dark));
				card.addView(ln, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(dp))));
			}
			first = false;
			LinearLayout l = new LinearLayout(a);
			l.setGravity(Gravity.CENTER_VERTICAL);
			l.setPadding(0, Math.round(10 * dp), 0, Math.round(10 * dp));
			View ic = new View(a);
			ic.setBackground(new LineIcon(rows[k][0], ink));
			ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
			LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Math.round(26 * dp), Math.round(26 * dp));
			il.rightMargin = Math.round(12 * dp);
			l.addView(ic, il);
			LinearLayout tx = new LinearLayout(a);
			tx.setOrientation(LinearLayout.VERTICAL);
			TextView rt = new TextView(a);
			rt.setTypeface(bold);
			rt.setTextColor(ink);
			TextSize.size(rt, 16, ts);
			rt.setText(rows[k][1]);
			tx.addView(rt);
			TextView rd = new TextView(a);
			rd.setTypeface(reg);
			rd.setTextColor(dim);
			TextSize.size(rd, 13, ts);
			rd.setText(rows[k][2] + (blk ? "\n" + Tr.t("Android no longer asks: allow it in the settings.", "Android nu mai întreabă: permite din setări.") : ""));
			tx.addView(rd);
			l.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
			FitText b = new FitText(a, 1, 0.5f);
			b.setTypeface(bold);
			b.setIncludeFontPadding(false);
			TextSize.size(b, 15, ts);
			b.setGravity(Gravity.CENTER);
			b.setPadding(Math.round(12 * dp), 0, Math.round(12 * dp), 0);
			b.setMinWidth(Math.round(48 * dp));
			if (!miss) {
				// The state is said in words too, not only by the colour.
				b.setText("✓ " + Tr.t("Allowed", "Permis"));
				b.setTextColor(dim);
				b.setContentDescription(rows[k][1] + ", " + Tr.t("allowed", "permis"));
			} else {
				b.setText(blk ? Tr.t("Settings", "Setări") : Tr.t("Allow", "Permite"));
				b.setTextColor(Theme.onPastel(dark));
				b.setBackground(Glass.pill(Theme.pastel(dark), 0, 22 * dp, dp));
				b.setContentDescription(rows[k][1] + ", " + Tr.t("not allowed", "nepermis") + ", " + b.getText());
				b.setOnClickListener(new View.OnClickListener() {
					public void onClick(View v) {
						Log.i(a, "ACORD", "„Înainte să începi”: Permite " + name(row));
						all = false;
						h.allow(row);
					}
				});
			}
			LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(48 * dp));
			bl.leftMargin = Math.round(8 * dp);
			l.addView(b, bl);
			card.addView(l);
		}
		LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		cl.topMargin = Math.round(8 * dp);
		if (land) {
			cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f);
			cl.leftMargin = Math.round(18 * dp);
		}
		col.addView(card, cl);
		final boolean missing = anyRowMissing();
		boolean triedAny = false;
		for (boolean x : tried) triedAny |= x;
		LinearLayout bs = new LinearLayout(a);
		bs.setPadding(0, Math.round(18 * dp), 0, 0);
		String[] labels = { triedAny || !missing ? Tr.t("Continue", "Continuă") : Tr.t("Not now", "Nu acum"), missing ? Tr.t("Allow all", "Permite tot") : null };
		for (int i = 0; i < 2; i++) {
			if (labels[i] == null) continue;
			final int k = i;
			FitText b = new FitText(a, 1, 0.5f);
			b.setTypeface(bold);
			b.setTextColor(k == 1 ? Theme.onPastel(dark) : ink);
			b.setIncludeFontPadding(false);
			TextSize.size(b, 17, ts);
			b.setText(labels[i]);
			b.setGravity(Gravity.CENTER);
			b.setPadding(Math.round(8 * dp), 0, Math.round(8 * dp), 0);
			b.setBackground(Glass.pill(k == 1 ? Theme.pastel(dark) : Glass.disc(dark), k == 1 ? 0 : Glass.edge(dark), 24 * dp, dp));
			b.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					if (k == 1) {
						Log.i(a, "ACORD", "„Înainte să începi”: Permite tot");
						all = true;
						refresh();
					} else {
						Log.i(a, "ACORD", "„Înainte să începi”: " + (missing ? "Nu acum / Continuă, lipsește ceva" : "Continuă, totul permis"));
						close(!missing);
					}
				}
			});
			// In landscape the buttons are as wide as their words (Viorel 25.12).
			LinearLayout.LayoutParams bl = land ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(48 * dp))
					: new LinearLayout.LayoutParams(0, Math.round(48 * dp), 1);
			if (land) b.setPadding(Math.round(18 * dp), 0, Math.round(18 * dp), 0);
			if (bs.getChildCount() > 0) bl.leftMargin = Math.round(12 * dp);
			bs.addView(b, bl);
		}
		if (land) {
			// Large text: the two buttons one under the other when they do not fit side by side.
			android.graphics.Paint p = new android.graphics.Paint();
			p.setTypeface(bold);
			p.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 17 * ts, a.getResources().getDisplayMetrics()));
			float need = 0;
			for (String x : labels) if (x != null) need += p.measureText(x) + 40 * dp;
			float have = (Math.min(a.getResources().getDisplayMetrics().widthPixels - 32 * dp, 860 * dp) - 2 * pad - 18 * dp) * 0.4f;
			if (need + 12 * dp > have) {
				bs.setOrientation(LinearLayout.VERTICAL);
				for (int i = 1; i < bs.getChildCount(); i++) {
					LinearLayout.LayoutParams x = (LinearLayout.LayoutParams) bs.getChildAt(i).getLayoutParams();
					x.leftMargin = 0;
					x.topMargin = Math.round(10 * dp);
				}
			}
		}
		left.addView(bs);
		ScrollView sv = new ScrollView(a);
		sv.addView(col);
		android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
		FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(Math.min(dm.widthPixels - Math.round(32 * dp), Math.round((land ? 860 : 460) * dp)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
		root.addView(sv, fl);
		Edge.pad(root);
		d.setContentView(root);
		Window w = d.getWindow();
		w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
		w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
		TopBand.fullScreen(w, dark);
		if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
		w.getDecorView().setPadding(0, 0, 0, 0);
		w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
		if (!d.isShowing()) d.show();
	}
}
