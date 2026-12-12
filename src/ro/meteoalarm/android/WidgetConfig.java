package ro.meteoalarm.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Countries;

/**
 * One widget's settings, after the phone's weather widget (Viorel 2026-11-02): a preview, the town
 * (the app's or another) with "Change", the background on / off and how see-through, its colours
 * (by the weather, the phone's, dark), the text colour, and Cancel / Save. Opened by holding the
 * widget › Settings (Android 12+) or from ⚙︎ › Widgets; not when the widget is put on the screen.
 */
public final class WidgetConfig extends Activity {
	private int id = AppWidgetManager.INVALID_APPWIDGET_ID, kind = 2;
	private SharedPreferences prefs;
	private Widget.Set set;
	private boolean en, dark;
	private float dp;
	private ImageView preview;
	private TextView townText, colorsValue, fontValue, alphaText;
	private SeekBar alpha;
	private Switch bgSwitch;
	private Cities cities;
	private int ink, dim, accent, card, page;

	@Override
	protected void onCreate(Bundle b) {
		// The phone's light or dark look.
		boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
		setTheme(night ? android.R.style.Theme_DeviceDefault_NoActionBar : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
		super.onCreate(b);
		Fonts.init(this);
		prefs = Widget.prefs(this);
		en = Lang.en(this);
		dp = getResources().getDisplayMetrics().density;
		dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
		// v5.04 (Viorel): the app's new look: its theme colours, glass cards with a thin edge.
		ro.meteoalarm.android.core.Theme.pal = Fetcher.prefs(this).getInt("palette", 0);
		page = ro.meteoalarm.android.core.Theme.page(dark);
		card = ro.meteoalarm.android.core.Theme.pal == 0 ? mix(page, ro.meteoalarm.android.core.Theme.ink(dark), dark ? 0.07f : 0.05f) : ro.meteoalarm.android.core.Theme.veil(dark, dark ? 0.07f : 0.05f) | 0xFF000000; // v2.230: theme hue
		edge = Glass.edge(dark);
		ink = ro.meteoalarm.android.core.Theme.ink(dark);
		dim = ro.meteoalarm.android.core.Theme.dim(dark);
		accent = ro.meteoalarm.android.core.Theme.accent(dark);
		Bundle ex = getIntent().getExtras();
		if (ex != null) id = ex.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
		if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
			// The widget stays on the screen whatever happens here.
			setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
			// Put on the screen (Viorel: no settings window then). Android 13+ does not open this
			// screen then (configuration_optional); older ones do, so it closes at once the first
			// time it sees the widget, and the settings come later from the widget or the app.
			if (!prefs.getBoolean("w" + id + "_seen", false)) {
				prefs.edit().putBoolean("w" + id + "_seen", true).apply();
				if (Build.VERSION.SDK_INT < 33) {
					Log.i(this, "WIDGET", "#" + id + " pus pe ecran (Android " + Build.VERSION.RELEASE + "): setările nu se deschid");
					Widget.show(this);
					finish();
					return;
				}
			}
			open(id);
			return;
		}
		// From the app: the widget to set, when there are several.
		final Map<Integer, String> all = Widget.all(this);
		if (all.isEmpty()) {
			Dlg.show(new AlertDialog.Builder(this, theme())
					.setTitle(Tr.t("Meteo Alarm widgets", "Widget-uri Meteo Alarm"))
					.setMessage(Tr.t("There is no Meteo Alarm widget on the home screen. Hold a free spot on the home screen › Widgets › Meteo Alarm.", "Nu ai niciun widget Meteo Alarm pe ecranul de pornire. Ține apăsat pe un loc liber › Widgeturi › Meteo Alarm."))
					.setPositiveButton("OK", null)
					.setOnDismissListener(new DialogInterface.OnDismissListener() {
						public void onDismiss(DialogInterface d) {
							finish();
						}
					}));
			return;
		}
		if (all.size() == 1) {
			open(all.keySet().iterator().next());
			return;
		}
		// Several: the choice is on top of the settings window (Viorel 2026-11-04, v2.20).
		choices = new ArrayList<Integer>(all.keySet());
		open(choices.get(0));
	}

	/** From the app with several widgets: all of them, chosen on top of the window. */
	private List<Integer> choices;

	/** A widget's short name: its model (4x2 · days for the days one) and its town. */
	private String widgetName(int wid) {
		AppWidgetManager m = AppWidgetManager.getInstance(this);
		int[] f = Widget.frame(this, m, wid, new StringBuilder());
		int k = Widget.kind(this, m, wid, f[0], f[1]);
		Widget.Data d = Widget.data(this, Widget.Set.of(this, wid).town);
		String n = Widget.NAMES[k] + (k == 4 ? Tr.t(" · days", " · zile") : k == 6 ? Tr.t(" · list", " · listă") : "");
		return n + (d.c != null ? " · " + d.c.name : "");
	}

	/** The row of widgets to choose from, the current one filled; a tap opens that one's settings. */
	private View chooser() {
		android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
		hs.setHorizontalScrollBarEnabled(false);
		LinearLayout row = new LinearLayout(this);
		for (final int wid : choices) {
			boolean on = wid == id;
			TextView t = text(widgetName(wid), 15, on ? (dark ? page : 0xFFFFFFFF) : ink, true);
			t.setSingleLine(true);
			t.setPadding((int) (16 * dp), (int) (10 * dp), (int) (16 * dp), (int) (10 * dp));
			GradientDrawable g = round(on ? accent : card, 20);
			t.setBackground(g);
			t.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					if (wid != id) open(wid);
				}
			});
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			lp.rightMargin = (int) (10 * dp);
			row.addView(t, lp);
		}
		hs.addView(row);
		AutoScroll.attach(hs, row); // v5.04 (Viorel): several widgets: the row moves like the warnings
		return hs;
	}

	private int theme() {
		return dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
	}

	private TextView text(String s, float sp, int color, boolean bold) {
		TextView t = new TextView(this);
		t.setText(s);
		t.setTextSize(sp);
		t.setTextColor(color);
		t.setTypeface(Fonts.of(t.getContext(), bold));
		return t;
	}

	private GradientDrawable round(int color, float r) {
		GradientDrawable g = new GradientDrawable();
		g.setColor(color);
		g.setCornerRadius(r * dp);
		if (color == card) g.setStroke(Math.max(1, (int) dp), edge);
		return g;
	}

	private int edge;

	private static int mix(int a, int b, float f) {
		int r = Math.round(((a >> 16) & 255) * (1 - f) + ((b >> 16) & 255) * f), g = Math.round(((a >> 8) & 255) * (1 - f) + ((b >> 8) & 255) * f),
				bl = Math.round((a & 255) * (1 - f) + (b & 255) * f);
		return 0xFF000000 | r << 16 | g << 8 | bl;
	}

	private View divider() {
		View v = new View(this);
		v.setBackgroundColor(edge);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, (int) dp));
		lp.leftMargin = lp.rightMargin = (int) (18 * dp);
		v.setLayoutParams(lp);
		return v;
	}

	/** A row of the card: a title and, under it, its value in the accent colour. */
	private TextView[] choiceRow(LinearLayout parent, String title, View.OnClickListener l) {
		LinearLayout r = new LinearLayout(this);
		r.setOrientation(LinearLayout.VERTICAL);
		r.setPadding((int) (20 * dp), (int) (14 * dp), (int) (20 * dp), (int) (14 * dp));
		TextView t = text(title, 18, ink, false), v = text("", 15, accent, false);
		r.addView(t);
		r.addView(v);
		r.setOnClickListener(l);
		r.setBackgroundResource(android.R.drawable.list_selector_background);
		parent.addView(r);
		return new TextView[] { t, v };
	}

	private TextView colorsTitle;

	private static int lastOpenId = -1;
	private static long lastOpenAt;

	private void open(int widgetId) {
		id = widgetId;
		set = Widget.Set.of(this, id);
		prefs.edit().putBoolean("w" + id + "_seen", true).apply();
		int[] f = Widget.frame(this, AppWidgetManager.getInstance(this), id, new StringBuilder());
		kind = Widget.kind(this, AppWidgetManager.getInstance(this), id, f[0], f[1]);
		// Once per opening: the launcher may start this screen again, or the phone recreate it
		// (A52s log: three lines for one opening).
		long now = System.currentTimeMillis();
		if (id != lastOpenId || now - lastOpenAt > 5000) Log.i(this, "WIDGET", "#" + id + " setări deschise · " + set.describe());
		lastOpenId = id;
		lastOpenAt = now;
		loadCities();
		int pad = (int) (16 * dp);

		LinearLayout col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setPadding(pad, (int) (24 * dp), pad, pad);
		col.addView(text(Tr.t("Widget settings", "Setări widget"), 24, ink, true));
		if (choices != null && choices.size() > 1) {
			TextView q = text(Tr.t("Which widget?", "Care widget?"), 15, dim, false);
			q.setPadding(0, (int) (12 * dp), 0, (int) (8 * dp));
			col.addView(q);
			col.addView(chooser());
		}

		// The preview on a wallpaper-like background.
		FrameLayout wall = new FrameLayout(this);
		GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] { 0xFF4B5A6B, 0xFF22262C, 0xFF6B4A55 });
		g.setCornerRadius(22 * dp);
		wall.setBackground(g);
		wall.setPadding(pad * 2, pad * 2, pad * 2, pad * 2);
		preview = new ImageView(this);
		preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
		wall.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
		LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (230 * dp));
		wl.topMargin = (int) (14 * dp);
		col.addView(wall, wl);

		// The town and "Change".
		LinearLayout town = new LinearLayout(this);
		town.setGravity(Gravity.CENTER_VERTICAL);
		town.setBackground(round(card, 26));
		town.setPadding((int) (22 * dp), (int) (16 * dp), (int) (22 * dp), (int) (16 * dp));
		// v4.11 (Viorel): the compass's town mark, the name (one line), "Change" at the right.
		town.addView(new View(this) {
			final android.graphics.Paint hp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(android.graphics.Canvas c) {
				float r = Math.min(getWidth(), getHeight()) / 2f;
				CompassPanel.houseMark(c, hp, getWidth() / 2f, getHeight() / 2f, r, CompassPanel.TOWN_COL[0], 0xFFFFFFFF);
			}
		}, new LinearLayout.LayoutParams((int) (24 * dp), (int) (24 * dp)));
		townText = text("", 19, ink, false);
		townText.setSingleLine(true);
		townText.setEllipsize(android.text.TextUtils.TruncateAt.END);
		townText.setPadding((int) (12 * dp), 0, (int) (12 * dp), 0);
		town.addView(townText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		TextView change = text(Tr.t("Change", "Schimbă"), 19, accent, true);
		change.setSingleLine(true);
		town.addView(change, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		change.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				pickTown();
			}
		});
		LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		tl.topMargin = (int) (14 * dp);
		col.addView(town, tl);

		// v4.10 (Viorel): the list widget shows the next days or the next hours.
		if (kind == 6) {
			TextView h = text(Tr.t("Show the weather", "Afișare starea vremii"), 17, dim, true);
			h.setPadding((int) (8 * dp), (int) (22 * dp), 0, (int) (8 * dp));
			col.addView(h);
			android.widget.RadioGroup rg = new android.widget.RadioGroup(this);
			rg.setBackground(round(card, 26));
			rg.setPadding((int) (16 * dp), (int) (6 * dp), (int) (16 * dp), (int) (6 * dp));
			final String[] keys = { "days", "hours" };
			String[] names = { Tr.t("Daily forecast", "Prognoză zilnică"), Tr.t("Hourly forecast", "Prognoză orară") };
			for (int i = 0; i < 2; i++) {
				final int k = i;
				android.widget.RadioButton rb = new android.widget.RadioButton(this);
				rb.setText(names[i]);
				rb.setTextSize(18);
				rb.setTextColor(ink);
				rb.setPadding((int) (12 * dp), (int) (14 * dp), 0, (int) (14 * dp));
				rb.setId(1000 + i);
				// The tick in the accent colour (on the dark page it hardly showed, v4.11).
				if (Build.VERSION.SDK_INT >= 21) rb.setButtonTintList(new android.content.res.ColorStateList(new int[][] { { android.R.attr.state_checked }, {} }, new int[] { accent, dim }));
				rg.addView(rb);
				if (keys[i].equals(set.mode)) rb.setChecked(true);
				rb.setOnClickListener(new View.OnClickListener() {
					public void onClick(View v) {
						set.mode = keys[k];
						refresh();
					}
				});
				if (i == 0) rg.addView(divider());
			}
			col.addView(rg, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		}

		// The card: background, transparency, colours, text colour.
		LinearLayout c = new LinearLayout(this);
		c.setOrientation(LinearLayout.VERTICAL);
		c.setBackground(round(card, 26));
		LinearLayout bgRow = new LinearLayout(this);
		bgRow.setGravity(Gravity.CENTER_VERTICAL);
		bgRow.setPadding((int) (20 * dp), (int) (14 * dp), (int) (16 * dp), (int) (6 * dp));
		bgRow.addView(text(Tr.t("Background", "Fundal"), 18, ink, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		bgSwitch = new Switch(this);
		bgSwitch.setChecked(set.bg);
		if (Build.VERSION.SDK_INT >= 23) {
			android.content.res.ColorStateList on = new android.content.res.ColorStateList(new int[][] { { android.R.attr.state_checked }, {} }, new int[] { accent, dim });
			bgSwitch.setThumbTintList(on);
			bgSwitch.setTrackTintList(on);
		}
		bgRow.addView(bgSwitch);
		c.addView(bgRow);
		alphaText = text("", 14, dim, false);
		alphaText.setPadding((int) (20 * dp), 0, (int) (20 * dp), 0);
		c.addView(alphaText);
		alpha = new SeekBar(this);
		alpha.setMax(100);
		alpha.setProgress(100 - set.alpha);
		if (Build.VERSION.SDK_INT >= 21) {
			alpha.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
			alpha.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
		}
		alpha.setPadding((int) (24 * dp), (int) (10 * dp), (int) (24 * dp), (int) (12 * dp));
		c.addView(alpha);
		c.addView(divider());
		TextView[] cr = choiceRow(c, Tr.t("Colours", "Culori"), new View.OnClickListener() {
			public void onClick(View v) {
				if (set.bg) pickColors();
			}
		});
		colorsTitle = cr[0];
		colorsValue = cr[1];
		c.addView(divider());
		fontValue = choiceRow(c, Tr.t("Text colour", "Culoare font"), new View.OnClickListener() {
			public void onClick(View v) {
				pickFont();
			}
		})[1];
		// v2.240 (Viorel 2026-11-30, inventar §11): the decoration by the weather (snow, icicles, fog…).
		c.addView(divider());
		LinearLayout dcRow = new LinearLayout(this);
		dcRow.setGravity(Gravity.CENTER_VERTICAL);
		dcRow.setPadding((int) (20 * dp), (int) (10 * dp), (int) (16 * dp), (int) (12 * dp));
		dcRow.addView(text(Tr.t("Weather decoration", "Decor după vreme"), 18, ink, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		final Switch dcSwitch = new Switch(this);
		dcSwitch.setChecked(set.decor);
		dcSwitch.setContentDescription(Tr.t("Weather decoration", "Decor după vreme"));
		if (Build.VERSION.SDK_INT >= 23) {
			android.content.res.ColorStateList on = new android.content.res.ColorStateList(new int[][] { { android.R.attr.state_checked }, {} }, new int[] { accent, dim });
			dcSwitch.setThumbTintList(on);
			dcSwitch.setTrackTintList(on);
		}
		dcSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
			public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
				set.decor = on;
				refresh();
			}
		});
		dcRow.addView(dcSwitch);
		c.addView(dcRow);
		// v2.240 (Nimbus idea 12.7): what a tap on the widget does.
		c.addView(divider());
		tapValue = choiceRow(c, Tr.t("Tap on the widget", "Atingerea widget-ului"), new View.OnClickListener() {
			public void onClick(View v) {
				pickTap();
			}
		})[1];
		LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		cl.topMargin = (int) (14 * dp);
		col.addView(c, cl);

		bgSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
			public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
				set.bg = on;
				refresh();
			}
		});
		alpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
			public void onProgressChanged(SeekBar s, int p, boolean user) {
				set.alpha = 100 - p;
				refresh();
			}

			public void onStartTrackingTouch(SeekBar s) {
			}

			public void onStopTrackingTouch(SeekBar s) {
			}
		});

		// Cancel | Save, as a pill at the bottom.
		LinearLayout bar = new LinearLayout(this);
		bar.setGravity(Gravity.CENTER);
		bar.setBackground(round(card, 30));
		TextView cancel = text(Tr.t("Cancel", "Anulare"), 19, ink, true), save = text(Tr.t("Save", "Salvare"), 19, ink, true);
		for (TextView t : new TextView[] { cancel, save }) {
			t.setGravity(Gravity.CENTER);
			t.setPadding((int) (28 * dp), (int) (14 * dp), (int) (28 * dp), (int) (14 * dp));
		}
		bar.addView(cancel);
		View sep = new View(this);
		sep.setBackgroundColor(dim);
		bar.addView(sep, new LinearLayout.LayoutParams(Math.max(1, (int) dp), (int) (22 * dp)));
		bar.addView(save);
		cancel.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(WidgetConfig.this, "WIDGET", "#" + id + " setări: Anulare");
				finish();
			}
		});
		save.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				save();
			}
		});
		// v4.10 (Viorel): the pill floats at the bottom of the screen, like the phone's own widget
		// settings; the settings scroll under it (room left at the end so the last row clears it).
		if (Build.VERSION.SDK_INT >= 21) bar.setElevation(8 * dp);
		col.setPadding(pad, (int) (24 * dp), pad, (int) (110 * dp));
		ScrollView sv = new ScrollView(this);
		sv.setBackgroundColor(page);
		sv.addView(col);
		FrameLayout root = new FrameLayout(this);
		root.setBackgroundColor(page);
		root.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
		bl.bottomMargin = (int) (24 * dp);
		root.addView(bar, bl);
		getWindow().setStatusBarColor(page);
		getWindow().setNavigationBarColor(page);
		setContentView(root);
		Edge.pad(root); // v2.240: targetSdk 36, edge to edge
		refresh();
	}

	private void loadCities() {
		if (cities != null) return;
		try {
			cities = new Cities(Fetcher.readAll(getAssets().open("cities.txt")));
			cities.addWorld(Fetcher.readAll(getAssets().open("world.txt")));
		} catch (Exception e) {
			cities = new Cities("");
		}
		for (String k : prefs.getString("myCities", "").split("\n")) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null) cities.put(c);
		}
	}

	/** Shows the settings as they are now, in the preview too. */
	private void refresh() {
		Widget.Data d = Widget.data(this, set.town);
		Cities.City app = Widget.data(this, "").c;
		townText.setText(d.c != null ? d.c.name : "–");
		alphaText.setText((Tr.t("Transparency: ", "Transparență: ")) + (100 - set.alpha) + "%");
		alpha.setEnabled(set.bg);
		alphaText.setAlpha(set.bg ? 1f : 0.4f);
		colorsTitle.setAlpha(set.bg ? 1f : 0.4f);
		colorsValue.setAlpha(set.bg ? 1f : 0.4f);
		colorsValue.setText(colorsName(set.colors));
		fontValue.setText(fontName(set.font));
		if (tapValue != null) tapValue.setText(tapName(set.tap));
		try {
			int w = (int) Widget.RW[kind], h = (int) Widget.RH[kind];
			Bitmap bm = Widget.render(this, d, set, w, h, dp, kind);
			preview.setImageBitmap(bm);
		} catch (Throwable e) {
			Log.e(this, "WIDGET", "previzualizare", e);
		}
		if (app == null) app = d.c;
	}

	private String colorsName(String c) {
		if (c.equals("phone")) return Tr.t("Match the phone's settings", "Potrivire la setările telefonului");
		if (c.equals("dark")) return Tr.t("Dark", "Închis");
		if (c.equals("theme")) return Tr.t("Widget theme", "Temă widget");
		return Tr.t("By the weather", "După vreme");
	}

	private String fontName(String f) {
		if (f.equals("white")) return Tr.t("White", "Alb");
		if (f.equals("black")) return Tr.t("Black", "Negru");
		return Tr.t("Automatic", "Automat");
	}

	private void pickColors() {
		final String[] keys = { "weather", "phone", "theme", "dark" };
		String[] names = new String[keys.length];
		int cur = 0;
		for (int k = 0; k < keys.length; k++) {
			names[k] = colorsName(keys[k]);
			if (keys[k].equals(set.colors)) cur = k;
		}
		Dlg.show(new AlertDialog.Builder(this, theme()).setTitle(Tr.t("Colours", "Culori")).setSingleChoiceItems(names, cur, new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface d, int k) {
				set.colors = keys[k];
				refresh();
				d.dismiss();
				if (keys[k].equals("theme")) pickWidgetTheme();
			}
		}));
	}

	/**
	 * v2.291 (Viorel 12.12): the widgets' own theme: the 6 colour dots and Light / Dark (no Automatic).
	 * One choice for all the widgets set to "Widget theme"; the app's theme does not touch it.
	 */
	private void pickWidgetTheme() {
		final int nt = ro.meteoalarm.android.core.Theme.NAMES.length;
		final boolean[] dk = { Widget.widgetDark(this) };
		final int[] sel = { Widget.widgetPal(this) };
		final LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setPadding((int) (20 * dp), (int) (12 * dp), (int) (20 * dp), (int) (4 * dp));
		final TextView name = new TextView(this);
		name.setTextSize(15);
		name.setPadding(0, (int) (8 * dp), 0, (int) (8 * dp));
		final LinearLayout dots = new LinearLayout(this);
		dots.setOrientation(LinearLayout.HORIZONTAL);
		final View[] dv = new View[nt];
		final Runnable paint = new Runnable() {
			public void run() {
				name.setText(Tr.t(ro.meteoalarm.android.core.Theme.NAMES[sel[0]][0], ro.meteoalarm.android.core.Theme.NAMES[sel[0]][1]));
				for (int k = 0; k < nt; k++) {
					android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
					g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
					g.setColor(ro.meteoalarm.android.core.Theme.swatch(k, dk[0]));
					g.setStroke((int) ((k == sel[0] ? 3 : 1) * dp), k == sel[0] ? ink : dim);
					dv[k].setBackground(g);
				}
			}
		};
		for (int k = 0; k < nt; k++) {
			final int kk = k;
			View v = new View(this);
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (36 * dp), (int) (36 * dp));
			lp.setMargins((int) (4 * dp), 0, (int) (4 * dp), 0);
			v.setLayoutParams(lp);
			v.setContentDescription(Tr.t(ro.meteoalarm.android.core.Theme.NAMES[k][0], ro.meteoalarm.android.core.Theme.NAMES[k][1]));
			v.setOnClickListener(new View.OnClickListener() {
				public void onClick(View x) {
					sel[0] = kk;
					prefs.edit().putInt("widget_pal", kk).apply();
					paint.run();
					widgetThemeChanged();
				}
			});
			dv[k] = v;
			dots.addView(v);
		}
		final android.widget.RadioGroup rg = new android.widget.RadioGroup(this);
		rg.setOrientation(android.widget.RadioGroup.HORIZONTAL);
		String[] mn = { Tr.t("Light", "Luminos"), Tr.t("Dark", "Întunecat") };
		for (int k = 0; k < 2; k++) {
			android.widget.RadioButton rb = new android.widget.RadioButton(this);
			rb.setId(100 + k);
			rb.setText(mn[k]);
			rb.setTextColor(ink);
			rb.setPadding(0, 0, (int) (16 * dp), 0);
			rg.addView(rb);
		}
		rg.check(dk[0] ? 101 : 100);
		rg.setOnCheckedChangeListener(new android.widget.RadioGroup.OnCheckedChangeListener() {
			public void onCheckedChanged(android.widget.RadioGroup g, int id) {
				dk[0] = id == 101;
				prefs.edit().putString("widget_mode", dk[0] ? "dark" : "light").apply();
				paint.run();
				widgetThemeChanged();
			}
		});
		box.addView(dots);
		box.addView(name);
		box.addView(rg);
		paint.run();
		Dlg.show(new AlertDialog.Builder(this, theme()).setTitle(Tr.t("Widget theme", "Temă widget")).setView(box)
				.setPositiveButton("OK", null));
	}

	/** The widgets' theme changed: this preview and every other widget on the screen follow. */
	private void widgetThemeChanged() {
		refresh();
		Widget.show(this);
	}

	private TextView tapValue;

	static String tapName(String k) {
		return "refresh".equals(k) ? Tr.t("Updates the weather", "Actualizează vremea") : "compass".equals(k) ? Tr.t("Opens the compass", "Deschide busola") : Tr.t("Opens the app", "Deschide aplicația");
	}

	private void pickTap() {
		final String[] keys = { "app", "refresh", "compass" };
		String[] names = new String[3];
		int cur = 0;
		for (int k = 0; k < 3; k++) {
			names[k] = tapName(keys[k]);
			if (keys[k].equals(set.tap)) cur = k;
		}
		Dlg.show(new AlertDialog.Builder(this, theme()).setTitle(Tr.t("Tap on the widget", "Atingerea widget-ului")).setSingleChoiceItems(names, cur, new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface d, int k) {
				set.tap = keys[k];
				refresh();
				d.dismiss();
			}
		}));
	}

	private void pickFont() {
		final String[] keys = { "auto", "white", "black" };
		String[] names = new String[3];
		int cur = 0;
		for (int k = 0; k < 3; k++) {
			names[k] = fontName(keys[k]);
			if (keys[k].equals(set.font)) cur = k;
		}
		Dlg.show(new AlertDialog.Builder(this, theme()).setTitle(Tr.t("Text colour", "Culoare font")).setSingleChoiceItems(names, cur, new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface d, int k) {
				set.font = keys[k];
				refresh();
				d.dismiss();
			}
		}));
	}

	/** The app's town, the favourites, or a town from a county (another country). */
	private void pickTown() {
		final List<String> keys = new ArrayList<String>();
		List<String> names = new ArrayList<String>();
		Cities.City app = Widget.data(this, "").c;
		keys.add("");
		names.add((Tr.t("As in the app", "Ca în aplicație")) + (app != null ? " (" + app.name + ")" : ""));
		for (String k : prefs.getString("favs", "").split("\n")) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null && !keys.contains(c.key())) {
				keys.add(c.key());
				names.add(c.label());
			}
		}
		keys.add("*");
		names.add(Tr.t("Choose the county / country…", "Alege județul / țara…"));
		Dlg.show(new AlertDialog.Builder(this, theme()).setTitle(Tr.t("Town", "Localitate"))
				.setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
					public void onClick(DialogInterface d, int k) {
						if (keys.get(k).equals("*")) pickCounty();
						else {
							set.town = keys.get(k);
							refresh();
						}
					}
				}));
	}

	private void pickCounty() {
		final List<List<Cities.City>> lists = new ArrayList<List<Cities.City>>();
		List<String> names = new ArrayList<String>();
		for (Map.Entry<String, List<Cities.City>> e : cities.byCounty.entrySet()) {
			names.add(e.getKey());
			lists.add(e.getValue());
		}
		Countries cs = Fetcher.countries(this);
		for (Map.Entry<String, List<Cities.City>> e : cities.abroad.entrySet()) {
			names.add(cs.name(e.getKey(), en));
			lists.add(e.getValue());
		}
		Dlg.show(new AlertDialog.Builder(this, theme()).setTitle(Tr.t("County / country", "Județ / țară"))
				.setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
					public void onClick(DialogInterface d, int k) {
						pickIn(lists.get(k));
					}
				}));
	}

	private void pickIn(final List<Cities.City> towns) {
		String[] names = new String[towns.size()];
		for (int k = 0; k < names.length; k++) names[k] = towns.get(k).name;
		Dlg.show(new AlertDialog.Builder(this, theme()).setTitle(Tr.t("Town", "Localitate"))
				.setItems(names, new DialogInterface.OnClickListener() {
					public void onClick(DialogInterface d, int k) {
						set.town = towns.get(k).key();
						refresh();
					}
				}));
	}

	private void save() {
		set.save(this, id);
		Log.i(this, "WIDGET", "#" + id + " setări salvate · " + set.describe());
		Widget.show(this);
		// A town of its own: its forecast now (then with the refresh in the background).
		final Cities.City own = Cities.City.fromKey(set.town);
		if (own != null) {
			final android.content.Context app = getApplicationContext();
			new Thread(new Runnable() {
				public void run() {
					Refresher.fetchTown(app, own, true);
					Widget.show(app);
				}
			}).start();
		}
		finish();
	}
}
