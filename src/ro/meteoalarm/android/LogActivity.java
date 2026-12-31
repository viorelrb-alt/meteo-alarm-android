package ro.meteoalarm.android;

import ro.meteoalarm.android.core.Tr;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.OutputStream;

/**
 * The diary (Log) on the phone: read it here, share it (WhatsApp, Drive, e-mail… through the phone's
 * share menu) or save it as a file on the phone.
 */
public final class LogActivity extends Activity {
	private static final int SAVE = 7;
	private boolean en;

	@Override
	protected void onDestroy() {
		if (guide != null) guide.release();
		MainActivity.subs = Math.max(0, MainActivity.subs - 1);
		super.onDestroy();
	}

	@Override
	protected void onCreate(Bundle b) {
		MainActivity.subs++;
		// The phone's light or dark look.
		boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
		setTheme(night ? android.R.style.Theme_DeviceDefault_NoActionBar : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
		super.onCreate(b);
		Fonts.init(this);
		en = Lang.en(this);
		boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
		// v2.220 (Viorel): the app's theme colours.
		ro.meteoalarm.android.core.Theme.pal = Fetcher.prefs(this).getInt("palette", 0);
		int bg = ro.meteoalarm.android.core.Theme.page(dark), ink = ro.meteoalarm.android.core.Theme.ink(dark);
		float dp = getResources().getDisplayMetrics().density;
		Log.i(this, "JURNAL", "deschis");

		LinearLayout col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setBackgroundColor(bg);
		col.setPadding((int) (12 * dp), (int) (12 * dp), (int) (12 * dp), (int) (8 * dp));

		TextView title = new TextView(this);
		title.setText(Tr.t("Diary (log)", "Jurnal"));
		title.setTextSize(22);
		title.setTypeface(Fonts.bold(title.getContext()));
		title.setTextColor(ink);
		LinearLayout th = new LinearLayout(this);
		th.setGravity(Gravity.CENTER_VERTICAL);
		th.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		th.addView(SheetHelp.tourButton(this, dark, Tr.t("Diary (log)", "Jurnal"), SheetHelp.log(), WinTours.log()));
		col.addView(th);
		TextView sub = new TextView(this);
		sub.setTypeface(Fonts.reg(this));
		sub.setText(Tr.t("Last 30 days; errors longer, trips 60 days.", "30 de zile; erorile mai mult, călătoriile 60."));
		TextSize.fixed(sub, 13);
		sub.setTextColor(ro.meteoalarm.android.core.Theme.dim(dark));
		sub.setPadding(0, (int) (2 * dp), 0, (int) (8 * dp));
		col.addView(Tour.mark(sub, "lg_size"));

		String text = Log.export(this);
		// The newest at the end; long diaries are shown from their last 400 KB (the file has it all).
		// v2.290: the days kept are about 1-2 MB: the window shows the last part and says so; Share and Save give all of it.
		if (text.length() > 400000) text = "… " + Tr.t("The window shows the latest part; Share and Save give the whole log.", "Fereastra arată ultima parte; Trimite și Salvează dau tot jurnalul.") + "\n" + text.substring(text.length() - 400000);
		final TextView body = new TextView(this);
		body.setText(text);
		body.setTextSize(11);
		body.setTypeface(Typeface.MONOSPACE);
		body.setTextColor(ink);
		body.setTextIsSelectable(true);
		final ScrollView sv = new ScrollView(this);
		sv.addView(body);
		col.addView(Tour.mark(sv, "lg_see"), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
		sv.post(new Runnable() {
			public void run() {
				sv.fullScroll(View.FOCUS_DOWN);
			}
		});

		LinearLayout row = new LinearLayout(this);
		row.setGravity(Gravity.CENTER);
		row.setPadding(0, (int) (8 * dp), 0, 0);
		row.addView(button(Tr.t("Share", "Trimite"), true, dark, new View.OnClickListener() {
			public void onClick(View v) {
				share();
			}
		}), lp(dp));
		row.addView(button(Tr.t("Save", "Salvează"), false, dark, new View.OnClickListener() {
			public void onClick(View v) {
				save();
			}
		}), lp(dp));
		row.addView(button(Tr.t("Close", "Închide"), false, dark, new View.OnClickListener() {
			public void onClick(View v) {
				finish();
			}
		}), lp(dp));
		// large text on a narrow screen: the three smaller together, none cut
		float wide = getResources().getDisplayMetrics().widthPixels - col.getPaddingLeft() - col.getPaddingRight() - 24 * dp;
		for (float f = 0.95f; f >= 0.5f; f -= 0.05f) {
			row.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
			if (row.getMeasuredWidth() <= wide) break;
			for (int i = 0; i < row.getChildCount(); i++) {
				TextView w = (TextView) row.getChildAt(i);
				w.setTextSize(16 * f);
				w.setPadding(Math.round(20 * f * dp), 0, Math.round(20 * f * dp), 0);
			}
		}
		col.addView(Tour.mark(row, "lg_share"));
		// v2.289: the same top zone as on every page; before Android 11 the plain page (Edge.pad).
		View zone = TopBand.zone(this, col, dark, Region.clk12(this, ro.meteoalarm.android.core.Cities.City.fromKey(Fetcher.prefs(this).getString("city", ""))));
		// v3.032.04: the robot's button stands beside the (?) here too (a guest robot, as on the other weather pages)
		android.widget.FrameLayout page = new android.widget.FrameLayout(this);
		page.addView(zone, new android.widget.FrameLayout.LayoutParams(-1, -1));
		guide = Companion.guest(this, page, dark);
		setContentView(page);
		if (zone == col) Edge.pad(col);
	}

	private Companion guide;

	private static LinearLayout.LayoutParams lp(float dp) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(48 * dp));
		l.leftMargin = l.rightMargin = Math.round(5 * dp);
		return l;
	}

	/** v3.032.04 (Viorel): a button only as wide as its word, like in the other windows; MAIN is the filled one. */
	private View button(String t, boolean main, boolean dark, View.OnClickListener l) {
		float dp = getResources().getDisplayMetrics().density;
		FitText b = new FitText(this, 1, 0.5f);
		b.setTypeface(Fonts.bold(this));
		b.setTextColor(main ? ro.meteoalarm.android.core.Theme.onPastel(dark) : ro.meteoalarm.android.core.Theme.ink(dark));
		b.setIncludeFontPadding(false);
		b.setTextSize(16);
		b.setText(t);
		b.setGravity(Gravity.CENTER);
		b.setPadding(Math.round(20 * dp), 0, Math.round(20 * dp), 0);
		b.setBackground(Glass.pill(main ? ro.meteoalarm.android.core.Theme.pastel(dark) : Glass.disc(dark), main ? 0 : Glass.edge(dark), 24 * dp, dp));
		b.setOnClickListener(l);
		return b;
	}

	/** The phone's share menu: WhatsApp, Google Drive, e-mail… */
	private void share() {
		File f = Log.exportFile(this);
		Log.i(this, "JURNAL", "trimis " + f.getName() + " " + f.length() / 1024 + " KB");
		Uri u = ApkProvider.logUri(f.getName());
		Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
				.putExtra(Intent.EXTRA_STREAM, u)
				.putExtra(Intent.EXTRA_SUBJECT, "Meteo Alarm — " + (Tr.t("log ", "jurnal ")) + Log.device())
				.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
		send.setClipData(android.content.ClipData.newRawUri(f.getName(), u));
		try {
			startActivity(Intent.createChooser(send, Tr.t("Send the log", "Trimite jurnalul")));
		} catch (Exception e) {
			Log.e(this, "JURNAL", "trimitere", e);
		}
	}

	/** Saves the diary as a file where the user picks (Downloads, Documents…). */
	private void save() {
		Intent i = SavePlace.at(this, "log", new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
				.putExtra(Intent.EXTRA_TITLE, Log.exportName()));
		try {
			startActivityForResult(i, SAVE);
		} catch (Exception e) {
			Log.e(this, "JURNAL", "salvare", e);
		}
	}

	@Override
	protected void onActivityResult(int req, int res, Intent data) {
		if (req != SAVE || res != RESULT_OK || data == null || data.getData() == null) return;
		try {
			OutputStream out = getContentResolver().openOutputStream(data.getData());
			Log.markSeen(this);
			out.write(Log.export(this).getBytes("UTF-8"));
			out.close();
			SavePlace.keep(this, "log", data.getData());
			Log.i(this, "JURNAL", "salvat pe telefon");
			Toast.makeText(this, Tr.t("Log saved", "Jurnal salvat"), Toast.LENGTH_SHORT).show();
		} catch (Exception e) {
			Log.e(this, "JURNAL", "salvare", e);
			Toast.makeText(this, Tr.t("Could not save", "Nu s-a putut salva"), Toast.LENGTH_SHORT).show();
		}
	}
}
