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
	private TextView alphaText;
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
		if (b != null) helpAt = b.getInt("help", -1);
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
		Widget.Data d = Widget.data(this, Widget.townKey(this, Widget.Set.of(this, wid)));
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

	private static int lastOpenId = -1;
	private static long lastOpenAt;

	/**
	 * v2.300 (Viorel 21.12): everything in this one window. The preview stays in sight (on top, at
	 * the left in landscape); each setting opens in place (the rest moves down), with ▲ to close it,
	 * and closes by itself 7 seconds after a choice.
	 */
	private String opened = "";
	/** The town's list: 0 the app's town and the favourites, 1 the counties / countries, 2 the towns of one. */
	private int townStep;
	private List<Cities.City> townsIn;
	private LinearLayout opts;
	private ScrollView optScroll;
	private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
	private static final long CLOSE_MS = 7000;
	private final Runnable autoClose = new Runnable() {
		public void run() {
			if (opened.length() == 0) return;
			Log.i(WidgetConfig.this, "WIDGET", "#" + id + " setări: " + opened + " restrâns singur după 7 s");
			opened = "";
			townStep = 0;
			rebuild();
		}
	};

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
		opened = "";
		townStep = 0;
		ui.removeCallbacks(autoClose);
		int pad = (int) (16 * dp);
		boolean land = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;

		LinearLayout head = new LinearLayout(this);
		head.setOrientation(LinearLayout.VERTICAL);
		head.setPadding(pad, (int) (20 * dp), pad, 0);
		TextView title = text(Tr.t("Widget settings", "Setări widget"), 24, ink, true);
		if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
		head.addView(title);
		if (choices != null && choices.size() > 1) {
			TextView q = text(Tr.t("Which widget?", "Care widget?"), 15, dim, false);
			q.setPadding(0, (int) (10 * dp), 0, (int) (8 * dp));
			head.addView(q);
			head.addView(chooser());
		}

		// The preview on a wallpaper-like background, always in sight.
		FrameLayout wall = new FrameLayout(this);
		GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] { 0xFF4B5A6B, 0xFF22262C, 0xFF6B4A55 });
		g.setCornerRadius(22 * dp);
		Tour.mark(wall, "preview");
		wall.setBackground(g);
		wall.setPadding(pad, pad, pad, pad);
		preview = new ImageView(this);
		preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
		preview.setContentDescription(Tr.t("Widget preview", "Previzualizare widget"));
		wall.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
		LinearLayout.LayoutParams wl = land ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1)
				: new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (190 * dp));
		wl.topMargin = (int) (12 * dp);
		wl.bottomMargin = (int) ((land ? 24 : 6) * dp);
		head.addView(wall, wl);

		opts = new LinearLayout(this);
		opts.setOrientation(LinearLayout.VERTICAL);
		opts.setPadding(pad, (int) ((land ? 20 : 4) * dp), pad, (int) (90 * dp));
		optScroll = new ScrollView(this);
		optScroll.setBackgroundColor(page);
		optScroll.addView(opts);
		buildOptions();

		LinearLayout body = new LinearLayout(this);
		body.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
		if (land) {
			body.addView(head, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.45f));
			LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.55f);
			ol.bottomMargin = (int) (HelpButton.ROOM * dp); // the list ends above the (?) button
			body.addView(optScroll, ol);
		} else {
			body.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
			ol.bottomMargin = (int) (HelpButton.ROOM * dp);
			body.addView(optScroll, ol);
		}

		// Cancel | Save, as a pill at the bottom.
		LinearLayout bar = new LinearLayout(this);
		bar.setGravity(Gravity.CENTER);
		bar.setBackground(round(card, 30));
		TextView cancel = text(Tr.t("Cancel", "Anulare"), 19, ink, true), save = text(Tr.t("Save", "Salvare"), 19, ink, true);
		for (TextView t : new TextView[] { cancel, save }) {
			t.setGravity(Gravity.CENTER);
			t.setMinHeight((int) (48 * dp));
			t.setPadding((int) (28 * dp), (int) (12 * dp), (int) (28 * dp), (int) (12 * dp));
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
		if (Build.VERSION.SDK_INT >= 21) bar.setElevation(8 * dp);
		FrameLayout root = new FrameLayout(this);
		root.setBackgroundColor(page);
		root.addView(body, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
				Gravity.BOTTOM | (land ? Gravity.RIGHT : Gravity.CENTER_HORIZONTAL));
		bl.bottomMargin = (int) (HelpButton.ROOM * dp); // v2.354: the (?) button stands under it
		if (land) bl.rightMargin = (int) (40 * dp);
		root.addView(Tour.mark(bar, "save"), bl);
		page0 = root;
		saveBar = bar;
		guestBot = Companion.guest(this, root, dark);
		helpBtn = HelpButton.add(this, root, dark, new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(WidgetConfig.this, "TUTORIAL", "butonul (?) pe setările widgetului");
				help(0);
			}
		});
		getWindow().setStatusBarColor(page);
		getWindow().setNavigationBarColor(page);
		setContentView(root);
		Edge.pad(root); // v2.240: targetSdk 36, edge to edge
		refresh();
		if (helpAt >= 0) help(helpAt);
	}

	// --- v2.354 (Viorel 26.12): the (?) button: the steps of the Weather tutorial on the real settings ----

	private Tour tour;
	private FrameLayout page0;
	private View saveBar;
	private HelpButton helpBtn;
	/** The step the help was at when the screen turned (the window is built again); -1: no help. */
	private int helpAt = -1;

	private void help(int at) {
		helpAt = -1;
		ui.removeCallbacks(autoClose);
		if (opened.length() > 0) {
			opened = "";
			townStep = 0;
			rebuild();
		}
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		for (Tour.Step s : DemoScenes.weather()) if (s.tab == DemoScenes.WIDGET) l.add(new Tour.Step(s.title, "", s.text, s.mark, 0));
		tour = new Tour(this, page0, dark, l, new Tour.Driver() {
			public void prepare(Tour.Step s, Runnable ready) {
				// the settings are ringed above the Cancel | Save bar floating over them
				int[] at = new int[2];
				saveBar.getLocationInWindow(at);
				tour.floor = s.mark.equals("save") || s.mark.equals("preview") ? 0 : at[1];
				ready.run();
			}

			public android.graphics.RectF rect(Tour.Step s, float bottom) {
				return null;
			}

			public void ended() {
				helpBtn.setVisibility(View.VISIBLE);
			}
		});
		tour.start(at);
		helpBtn.setVisibility(View.GONE);
	}

	@Override
	public void onBackPressed() {
		if (tour != null && tour.active()) tour.end();
		else super.onBackPressed();
	}

	@Override
	protected void onSaveInstanceState(Bundle out) {
		super.onSaveInstanceState(out);
		if (tour != null && tour.active()) out.putInt("help", tour.step());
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

	// --- The settings, each opening in place --------------------------------------------------

	/** The settings again (after a choice), at the same scroll, and the preview. */
	private void rebuild() {
		final int y = optScroll.getScrollY();
		buildOptions();
		optScroll.post(new Runnable() {
			public void run() {
				optScroll.scrollTo(0, y);
			}
		});
		refresh();
	}

	/** A choice was made in the setting opened: it closes by itself after 7 seconds. */
	private void picked() {
		ui.removeCallbacks(autoClose);
		ui.postDelayed(autoClose, CLOSE_MS);
		rebuild();
	}

	private interface Pick {
		void at(int k);
	}

	private void buildOptions() {
		opts.removeAllViews();
		// The town: follow the position or stay on the one chosen.
		LinearLayout tc = card();
		Widget.Data d = Widget.data(this, Widget.townKey(this, set));
		String tn = d.c != null ? d.c.name : "–";
		Tour.mark(tc, "town");
		header(tc, "town", Tr.t("Widget town", "Localitatea widgetului"),
				(set.follow ? Tr.t("Follows my position", "Urmează poziția mea") : Tr.t("Stays on the town chosen", "Rămâne pe localitatea aleasă")) + " · " + tn);
		if (opened.equals("town")) {
			segments(tc, new String[] { Tr.t("Follow my position", "Urmează poziția mea"), Tr.t("Stay on the town chosen", "Rămâne pe localitatea aleasă") }, set.follow ? 0 : 1,
					new Pick() {
						public void at(int k) {
							set.follow = k == 0;
							townStep = 0;
							Log.i(WidgetConfig.this, "WIDGET", "#" + id + " setări: localitate " + (set.follow ? "urmează poziția" : "rămâne pe cea aleasă"));
							picked();
						}
					});
			if (set.follow) followInfo(tc);
			else townList(tc);
		}
		addCard(tc);

		// v4.10 (Viorel): the list widget shows the next days or the next hours.
		if (kind == 6) {
			LinearLayout mc = card();
			final String[] keys = { "days", "hours" };
			String[] names = { Tr.t("Daily forecast", "Prognoză zilnică"), Tr.t("Hourly forecast", "Prognoză orară") };
			int cur = set.mode.equals("hours") ? 1 : 0;
			header(mc, "mode", Tr.t("Show the weather", "Afișare starea vremii"), names[cur]);
			if (opened.equals("mode")) segments(mc, names, cur, new Pick() {
				public void at(int k) {
					set.mode = keys[k];
					picked();
				}
			});
			addCard(mc);
		}

		// The background, its transparency, the colours, the text colour, the decoration and the tap.
		LinearLayout c = card();
		LinearLayout bgRow = new LinearLayout(this);
		bgRow.setGravity(Gravity.CENTER_VERTICAL);
		bgRow.setPadding((int) (20 * dp), (int) (10 * dp), (int) (16 * dp), (int) (4 * dp));
		bgRow.addView(text(Tr.t("Background", "Fundal"), 18, ink, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		bgSwitch = new Switch(this);
		bgSwitch.setChecked(set.bg);
		bgSwitch.setContentDescription(Tr.t("Background", "Fundal"));
		tint(bgSwitch);
		bgSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
			public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
				set.bg = on;
				if (!on && opened.equals("colors")) opened = "";
				rebuild();
			}
		});
		bgRow.addView(bgSwitch);
		c.addView(Tour.mark(bgRow, "background"));
		alphaText = text("", 14, dim, false);
		alphaText.setPadding((int) (20 * dp), 0, (int) (20 * dp), 0);
		c.addView(alphaText);
		alpha = new SeekBar(this);
		alpha.setMax(100);
		alpha.setProgress(100 - set.alpha);
		alpha.setContentDescription(Tr.t("Transparency", "Transparență"));
		if (Build.VERSION.SDK_INT >= 21) {
			alpha.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
			alpha.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
		}
		alpha.setPadding((int) (24 * dp), (int) (10 * dp), (int) (24 * dp), (int) (12 * dp));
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
		c.addView(alpha);
		c.addView(divider());
		final String[] ck = { "weather", "phone", "theme", "dark" };
		String[] cn = new String[ck.length];
		int cc = 0;
		for (int k = 0; k < ck.length; k++) {
			cn[k] = colorsName(ck[k]);
			if (ck[k].equals(set.colors)) cc = k;
		}
		View ch = header(c, "colors", Tr.t("Colours", "Culori"), set.bg ? cn[cc] : cn[cc] + " · " + Tr.t("with the background on", "cu fundalul pornit"));
		Tour.mark(ch, "colours");
		ch.setAlpha(set.bg ? 1f : 0.45f);
		if (opened.equals("colors") && set.bg) {
			options(c, cn, cc, new Pick() {
				public void at(int k) {
					set.colors = ck[k];
					picked();
				}
			});
			if (set.colors.equals("theme")) widgetTheme(c);
		}
		c.addView(divider());
		final String[] fk = { "auto", "white", "black" };
		String[] fn = new String[3];
		int fc = 0;
		for (int k = 0; k < 3; k++) {
			fn[k] = fontName(fk[k]);
			if (fk[k].equals(set.font)) fc = k;
		}
		Tour.mark(header(c, "font", Tr.t("Text colour", "Culoare font"), fn[fc]), "font");
		if (opened.equals("font")) options(c, fn, fc, new Pick() {
			public void at(int k) {
				set.font = fk[k];
				picked();
			}
		});
		// v2.240 (Viorel 2026-11-30, inventar §11): the decoration by the weather (snow, icicles, fog…).
		c.addView(divider());
		LinearLayout dcRow = new LinearLayout(this);
		dcRow.setGravity(Gravity.CENTER_VERTICAL);
		dcRow.setPadding((int) (20 * dp), (int) (10 * dp), (int) (16 * dp), (int) (10 * dp));
		dcRow.addView(text(Tr.t("Weather decoration", "Decor după vreme"), 18, ink, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		final Switch dcSwitch = new Switch(this);
		dcSwitch.setChecked(set.decor);
		dcSwitch.setContentDescription(Tr.t("Weather decoration", "Decor după vreme"));
		tint(dcSwitch);
		dcSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
			public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
				set.decor = on;
				refresh();
			}
		});
		dcRow.addView(dcSwitch);
		c.addView(Tour.mark(dcRow, "decor"));
		// v2.240 (Nimbus idea 12.7): what a tap on the widget does.
		c.addView(divider());
		final String[] tk = { "app", "refresh", "compass" };
		String[] tn2 = new String[3];
		int tc2 = 0;
		for (int k = 0; k < 3; k++) {
			tn2[k] = tapName(tk[k]);
			if (tk[k].equals(set.tap)) tc2 = k;
		}
		Tour.mark(header(c, "tap", Tr.t("Tap on the widget", "Atingerea widget-ului"), tn2[tc2]), "tap");
		if (opened.equals("tap")) options(c, tn2, tc2, new Pick() {
			public void at(int k) {
				set.tap = tk[k];
				picked();
			}
		});
		addCard(c);
	}

	private LinearLayout card() {
		LinearLayout c = new LinearLayout(this);
		c.setOrientation(LinearLayout.VERTICAL);
		c.setBackground(round(card, 26));
		c.setPadding(0, (int) (4 * dp), 0, (int) (4 * dp));
		return c;
	}

	private void addCard(LinearLayout c) {
		LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		cl.topMargin = (int) (10 * dp);
		opts.addView(c, cl);
	}

	private void tint(Switch s) {
		if (Build.VERSION.SDK_INT >= 23) {
			android.content.res.ColorStateList on = new android.content.res.ColorStateList(new int[][] { { android.R.attr.state_checked }, {} }, new int[] { accent, dim });
			s.setThumbTintList(on);
			s.setTrackTintList(on);
		}
	}

	/** A setting's row: its title, its value in the accent colour and ▼ / ▲; a tap opens or closes it in place. */
	private View header(LinearLayout parent, final String key, String title, String value) {
		final boolean on = opened.equals(key);
		LinearLayout r = new LinearLayout(this);
		r.setGravity(Gravity.CENTER_VERTICAL);
		r.setMinimumHeight((int) (56 * dp));
		r.setPadding((int) (20 * dp), (int) (10 * dp), (int) (16 * dp), (int) (10 * dp));
		LinearLayout tx = new LinearLayout(this);
		tx.setOrientation(LinearLayout.VERTICAL);
		tx.addView(text(title, 18, ink, false));
		TextView v = text(value, 15, accent, false);
		tx.addView(v);
		r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		TextView arrow = text(on ? "▲" : "▼", 16, on ? accent : dim, true);
		arrow.setPadding((int) (12 * dp), 0, (int) (4 * dp), 0);
		arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		r.addView(arrow);
		r.setBackgroundResource(android.R.drawable.list_selector_background);
		r.setContentDescription(title + ", " + value + ", " + (on ? Tr.t("open, tap to close", "deschis, atinge ca să restrângi") : Tr.t("tap to open", "atinge ca să deschizi")));
		r.setOnClickListener(new View.OnClickListener() {
			public void onClick(View x) {
				if (key.equals("colors") && !set.bg) return;
				ui.removeCallbacks(autoClose);
				opened = on ? "" : key;
				townStep = 0;
				rebuild();
			}
		});
		parent.addView(r);
		return r;
	}

	/** Two choices side by side: the chosen one filled, with a tick (not only the colour says it). */
	private void segments(LinearLayout parent, String[] names, int cur, final Pick p) {
		LinearLayout row = new LinearLayout(this);
		row.setPadding((int) (16 * dp), (int) (2 * dp), (int) (16 * dp), (int) (12 * dp));
		for (int i = 0; i < names.length; i++) {
			final int k = i;
			boolean on = i == cur;
			TextView t = text((on ? "✓ " : "") + names[i], 16, on ? onAcc() : ink, on);
			t.setGravity(Gravity.CENTER);
			t.setMinHeight((int) (48 * dp));
			t.setPadding((int) (10 * dp), (int) (8 * dp), (int) (10 * dp), (int) (8 * dp));
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(24 * dp);
			g.setColor(on ? accent : 0);
			g.setStroke(Math.max(1, (int) (1.5f * dp)), on ? accent : dim);
			t.setBackground(g);
			t.setContentDescription(names[i] + ", " + (on ? Tr.t("selected", "selectat") : Tr.t("not selected", "neselectat")));
			t.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					p.at(k);
				}
			});
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			if (i > 0) lp.leftMargin = (int) (10 * dp);
			row.addView(t, lp);
		}
		parent.addView(row);
	}

	/** The text on the accent colour, readable in both looks. */
	private int onAcc() {
		return ro.meteoalarm.android.core.Theme.contrast(0xFFFFFFFF, accent) >= ro.meteoalarm.android.core.Theme.contrast(0xFF000000, accent) ? 0xFFFFFFFF : 0xFF000000;
	}

	/** The choices one under the other: a ring, filled for the chosen one, and its name. */
	private void options(LinearLayout parent, String[] names, int cur, final Pick p) {
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setPadding((int) (12 * dp), 0, (int) (12 * dp), (int) (8 * dp));
		for (int i = 0; i < names.length; i++) {
			final int k = i;
			final boolean on = i == cur;
			LinearLayout r = new LinearLayout(this);
			r.setGravity(Gravity.CENTER_VERTICAL);
			r.setMinimumHeight((int) (48 * dp));
			r.setPadding((int) (10 * dp), (int) (6 * dp), (int) (10 * dp), (int) (6 * dp));
			View ring = new View(this) {
				final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

				@Override
				protected void onDraw(android.graphics.Canvas cv) {
					float r0 = Math.min(getWidth(), getHeight()) / 2f - dp;
					pt.setStyle(android.graphics.Paint.Style.STROKE);
					pt.setStrokeWidth(2 * dp);
					pt.setColor(on ? accent : dim);
					cv.drawCircle(getWidth() / 2f, getHeight() / 2f, r0, pt);
					if (on) {
						pt.setStyle(android.graphics.Paint.Style.FILL);
						cv.drawCircle(getWidth() / 2f, getHeight() / 2f, r0 * 0.55f, pt);
					}
				}
			};
			ring.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
			LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams((int) (22 * dp), (int) (22 * dp));
			rl.rightMargin = (int) (14 * dp);
			r.addView(ring, rl);
			r.addView(text(names[i], 17, ink, on), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
			if (on) {
				GradientDrawable g = new GradientDrawable();
				g.setCornerRadius(14 * dp);
				g.setColor(ro.meteoalarm.android.core.Theme.veil(dark, dark ? 0.10f : 0.07f));
				r.setBackground(g);
			} else r.setBackgroundResource(android.R.drawable.list_selector_background);
			r.setContentDescription(names[i] + ", " + (on ? Tr.t("selected", "selectat") : Tr.t("not selected", "neselectat")));
			r.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					p.at(k);
				}
			});
			box.addView(r);
		}
		parent.addView(box);
	}

	/** Following the position: where the town comes from, and "Allow all the time" when it is missing. */
	private void followInfo(LinearLayout parent) {
		boolean fg = Locator.allowed(this), bg = Locator.background(this);
		TextView t = text(!fg ? Tr.t("Location is not allowed: the widget stays on the app's town.", "Locația nu e permisă: widgetul rămâne pe localitatea aplicației.")
				: bg ? Tr.t("At each refresh, the town of the phone's last position, as the compass names it. The list of towns is not changed.",
						"La fiecare reîmprospătare, localitatea ultimei poziții a telefonului, ca la busolă. Lista de localități nu se schimbă.")
						: Tr.t("With the app closed, Android gives the position only with \"Allow all the time\".", "Cu aplicația închisă, Android dă poziția doar cu „Permite tot timpul”."),
				14, dim, false);
		t.setPadding((int) (20 * dp), 0, (int) (20 * dp), (int) (10 * dp));
		parent.addView(t);
		if (fg && bg) return;
		TextView b = text(fg ? Tr.t("Allow all the time", "Permite tot timpul") : Tr.t("Allow location", "Permite locația"), 16, onAcc(), true);
		b.setGravity(Gravity.CENTER);
		b.setMinHeight((int) (48 * dp));
		b.setPadding((int) (18 * dp), 0, (int) (18 * dp), 0);
		b.setBackground(round(accent, 24));
		b.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (!Locator.allowed(WidgetConfig.this)) {
					Log.i(WidgetConfig.this, "ACORD", "widget: localizare, cerere sistem");
					requestPermissions(new String[] { android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION }, 1);
				} else if (prefs.getBoolean("bgLocBlocked", false)) {
					Log.i(WidgetConfig.this, "ACORD", "widget: localizare tot timpul, deschid setările aplicației");
					try {
						startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", android.net.Uri.parse("package:" + getPackageName())));
					} catch (Exception e) {
						Log.e(WidgetConfig.this, "ACORD", "setările nu s-au deschis", e);
					}
				} else {
					Log.i(WidgetConfig.this, "ACORD", "widget: localizare tot timpul, cerere sistem");
					requestPermissions(new String[] { "android.permission.ACCESS_BACKGROUND_LOCATION" }, 3);
				}
			}
		});
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp.leftMargin = (int) (20 * dp);
		lp.bottomMargin = (int) (12 * dp);
		parent.addView(b, lp);
	}

	@Override
	public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
		if (code == 3) {
			boolean ok = Locator.background(this);
			prefs.edit().putBoolean("bgLocBlocked", !ok).apply();
			Log.i(this, "ACORD", "widget: localizare tot timpul " + (ok ? "permisă" : "nepermisă"));
		} else Log.i(this, "ACORD", "widget: localizare " + (Locator.allowed(this) ? "permisă" : "nepermisă"));
		if (opts != null) rebuild();
	}

	@Override
	protected void onResume() {
		super.onResume();
		if (opts != null && opened.equals("town")) rebuild(); // back from the phone's settings
	}

	private Companion guestBot;

	@Override
	protected void onDestroy() {
		if (guestBot != null) guestBot.release();
		ui.removeCallbacks(autoClose);
		super.onDestroy();
	}

	/** Staying on a town: the app's town, the favourites, or a town from a county (another country), in place. */
	private void townList(LinearLayout parent) {
		final List<String> keys = new ArrayList<String>();
		List<String> names = new ArrayList<String>();
		int cur = -1;
		if (townStep == 0) {
			Cities.City app = Widget.data(this, "").c;
			keys.add("");
			names.add(Tr.t("As in the app", "Ca în aplicație") + (app != null ? " (" + app.name + ")" : ""));
			for (String k : prefs.getString("favs", "").split("\n")) {
				Cities.City c = Cities.City.fromKey(k);
				if (c != null && !keys.contains(c.key())) {
					keys.add(c.key());
					names.add(c.label());
				}
			}
			cur = keys.indexOf(set.town);
			if (cur < 0 && set.town.length() > 0) {
				Cities.City own = Cities.City.fromKey(set.town);
				if (own != null) {
					keys.add(set.town);
					names.add(own.label());
					cur = keys.size() - 1;
				}
			}
			options(parent, names.toArray(new String[0]), cur, new Pick() {
				public void at(int k) {
					set.town = keys.get(k);
					picked();
				}
			});
			link(parent, Tr.t("Choose the county / country ›", "Alege județul / țara ›"), new Runnable() {
				public void run() {
					townStep = 1;
					rebuild();
				}
			});
			return;
		}
		link(parent, Tr.t("‹ Back", "‹ Înapoi"), new Runnable() {
			public void run() {
				townStep = townStep - 1;
				rebuild();
			}
		});
		if (townStep == 1) {
			final List<List<Cities.City>> lists = new ArrayList<List<Cities.City>>();
			for (Map.Entry<String, List<Cities.City>> e : cities.byCounty.entrySet()) {
				names.add(e.getKey());
				lists.add(e.getValue());
			}
			Countries cs = Fetcher.countries(this);
			for (Map.Entry<String, List<Cities.City>> e : cities.abroad.entrySet()) {
				names.add(cs.name(e.getKey(), en));
				lists.add(e.getValue());
			}
			options(parent, names.toArray(new String[0]), -1, new Pick() {
				public void at(int k) {
					townsIn = lists.get(k);
					townStep = 2;
					ui.removeCallbacks(autoClose);
					rebuild();
				}
			});
			return;
		}
		final List<Cities.City> towns = townsIn == null ? new ArrayList<Cities.City>() : townsIn;
		for (Cities.City c : towns) {
			names.add(c.name);
			if (c.key().equals(set.town)) cur = names.size() - 1;
		}
		options(parent, names.toArray(new String[0]), cur, new Pick() {
			public void at(int k) {
				set.town = towns.get(k).key();
				townStep = 0;
				picked();
			}
		});
	}

	/** A plain line that leads somewhere (a list), in the accent colour. */
	private void link(LinearLayout parent, String s, final Runnable r) {
		TextView t = text(s, 16, accent, true);
		t.setMinHeight((int) (48 * dp));
		t.setGravity(Gravity.CENTER_VERTICAL);
		t.setPadding((int) (22 * dp), 0, (int) (20 * dp), 0);
		t.setBackgroundResource(android.R.drawable.list_selector_background);
		t.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				r.run();
			}
		});
		parent.addView(t);
	}

	/**
	 * v2.291 (Viorel 12.12): the widgets' own theme: the 6 colour dots and Light / Dark (no Automatic),
	 * in place under the colours. One choice for all the widgets set to "Widget theme"; the app's
	 * theme does not touch it.
	 */
	private void widgetTheme(LinearLayout parent) {
		final int nt = ro.meteoalarm.android.core.Theme.NAMES.length;
		boolean dk = Widget.widgetDark(this);
		int sel = Widget.widgetPal(this);
		TextView h = text(Tr.t("Widget theme", "Temă widget") + " · " + Tr.t(ro.meteoalarm.android.core.Theme.NAMES[sel][0], ro.meteoalarm.android.core.Theme.NAMES[sel][1]), 15, dim, true);
		h.setPadding((int) (20 * dp), (int) (4 * dp), (int) (20 * dp), (int) (8 * dp));
		parent.addView(h);
		LinearLayout dots = new LinearLayout(this);
		dots.setPadding((int) (16 * dp), 0, (int) (16 * dp), (int) (8 * dp));
		for (int k = 0; k < nt; k++) {
			final int kk = k;
			View v = new View(this);
			GradientDrawable g = new GradientDrawable();
			g.setShape(GradientDrawable.OVAL);
			g.setColor(ro.meteoalarm.android.core.Theme.swatch(k, dk));
			g.setStroke((int) ((k == sel ? 3 : 1) * dp), k == sel ? ink : dim);
			v.setBackground(g);
			v.setContentDescription(Tr.t(ro.meteoalarm.android.core.Theme.NAMES[k][0], ro.meteoalarm.android.core.Theme.NAMES[k][1]) + ", "
					+ (k == sel ? Tr.t("selected", "selectat") : Tr.t("not selected", "neselectat")));
			v.setOnClickListener(new View.OnClickListener() {
				public void onClick(View x) {
					prefs.edit().putInt("widget_pal", kk).apply();
					Widget.show(WidgetConfig.this);
					picked();
				}
			});
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (40 * dp), (int) (40 * dp));
			lp.setMargins((int) (4 * dp), (int) (4 * dp), (int) (4 * dp), (int) (4 * dp));
			dots.addView(v, lp);
		}
		parent.addView(dots);
		segments(parent, new String[] { Tr.t("Light", "Luminos"), Tr.t("Dark", "Întunecat") }, dk ? 1 : 0, new Pick() {
			public void at(int k) {
				prefs.edit().putString("widget_mode", k == 1 ? "dark" : "light").apply();
				Widget.show(WidgetConfig.this);
				picked();
			}
		});
	}

	/** Shows the settings as they are now, in the preview too. */
	private void refresh() {
		Widget.Data d = Widget.data(this, Widget.townKey(this, set));
		alphaText.setText((Tr.t("Transparency: ", "Transparență: ")) + (100 - set.alpha) + "%");
		alpha.setEnabled(set.bg);
		alphaText.setAlpha(set.bg ? 1f : 0.4f);
		try {
			int w = (int) Widget.RW[kind], h = (int) Widget.RH[kind];
			Bitmap bm = Widget.render(this, d, set, w, h, dp, kind);
			preview.setImageBitmap(bm);
		} catch (Throwable e) {
			Log.e(this, "WIDGET", "previzualizare", e);
		}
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

	static String tapName(String k) {
		return "refresh".equals(k) ? Tr.t("Updates the weather", "Actualizează vremea") : "compass".equals(k) ? Tr.t("Opens the compass", "Deschide busola") : Tr.t("Opens the app", "Deschide aplicația");
	}

	private void save() {
		ui.removeCallbacks(autoClose);
		set.save(this, id);
		Log.i(this, "WIDGET", "#" + id + " setări salvate · " + set.describe());
		Widget.show(this);
		final android.content.Context app = getApplicationContext();
		// Following the position: the town now; a town of its own: its forecast now (then with the refresh in the background).
		final Cities.City own = set.follow ? null : Cities.City.fromKey(set.town);
		final boolean follow = set.follow;
		if (own != null || follow) {
			new Thread(new Runnable() {
				public void run() {
					try {
						if (follow) Follow.refresh(app, "setări widget");
						else Refresher.fetchTown(app, own, true);
					} catch (Exception e) {
						Log.e(app, "WIDGET", "după salvare", e);
					}
					Widget.show(app);
				}
			}).start();
		}
		finish();
	}
}
