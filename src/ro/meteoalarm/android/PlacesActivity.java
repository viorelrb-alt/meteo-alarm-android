package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Lands;
import ro.meteoalarm.android.core.OffMap;
import ro.meteoalarm.android.core.Texts;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.Warnings;
import ro.meteoalarm.android.core.Weather;
import ro.meteoalarm.android.core.WxIcon;

/**
 * v2.150 (Viorel 2026-11-24): the towns that have a main screen, opened from the location button.
 * The list is on the theme's page. The first town is the first screen (it follows the GPS while
 * automatic location is on, and the widgets and notices follow it); every other town gets a main
 * screen of its own, in the list's order, reached by swiping. Three buttons: the magnifier (a map
 * with the search at the bottom; a place found shows its weather with Details and Add), select (tick
 * one or more towns and delete them; the last town can never go) and reorder (press the move sign
 * at the right of a town and drag it up or down).
 */
public final class PlacesActivity extends Activity {
	private static final String UA = "MeteoAlarmAndroid/2.150 (+https://github.com/viorelrb-alt/meteo-alarm-android)";

	private boolean dark, autoLoc, changedFirst;
	private int page, ink, dim, accent, pri, priInk, cardC, edge, selC, warnY, warnO, warnR, info;
	private float dp, ts;
	private SharedPreferences prefs;
	private Cities cities;
	private final Handler ui = new Handler(Looper.getMainLooper());
	private FrameLayout root;
	/** The towns, the first town first. */
	private final List<Cities.City> list = new ArrayList<Cities.City>();
	private final Set<String> dropped = new HashSet<String>();
	/** "list", "select", "sort", "map". */
	private String mode = "list";
	private final Set<Integer> ticked = new HashSet<Integer>();
	private android.view.ViewGroup rows;
	/** v2.152 (Viorel): wide screens (tablet, phone in landscape): cards as wide as their text, in rows that wrap. */
	private boolean flow;
	private String highlight;
	private Texts texts;

	/** The screen's position, for the log (v2.348). */
	private int orient;

	@Override
	protected void onDestroy() {
		if (guestBot != null) guestBot.release();
		MainActivity.subs = Math.max(0, MainActivity.subs - 1);
		super.onDestroy();
	}

	@Override
	protected void onCreate(Bundle b) {
		MainActivity.subs++;
		orient = getResources().getConfiguration().orientation;
		dark = getIntent().getBooleanExtra("dark", false);
		prefs = Fetcher.prefs(this);
		Theme.pal = prefs.getInt("palette", 0);
		WxIcon.set = Fetcher.iconTheme(prefs);
		setTheme(dark ? android.R.style.Theme_DeviceDefault_NoActionBar : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
		super.onCreate(b);
		Lang.apply(this);
		texts = new Texts(Tr.lang());
		dp = getResources().getDisplayMetrics().density;
		ts = TextSize.get(this);
		page = Theme.page(dark);
		ink = Theme.ink(dark);
		dim = Theme.dim(dark);
		accent = Theme.accent(dark);
		// The filled button: the theme's pastel with dark text (≥ 6:1).
		pri = Theme.pastel(dark); // v2.150 (Viorel): the menu buttons are pastel in the theme's hue
		priInk = Theme.onPastel(dark);
		cardC = dark ? mix(page, 0xFFFFFFFF, 0.05f) : Theme.card(false);
		edge = mix(page, ink, dark ? 0.16f : 0.14f);
		selC = mix(page, accent, dark ? 0.16f : 0.12f);
		int[] col = Theme.colors(dark);
		warnY = col[11];
		warnO = col[12];
		warnR = col[13];
		info = dark ? 0xFF8CC4F0 : 0xFF2F6690;
		autoLoc = prefs.getBoolean("autoLoc", true);
		cities = loadCities();
		Cities.City first = Cities.City.fromKey(prefs.getString("city", ""));
		if (first != null) list.add(first);
		for (String k : prefs.getString("screens", "").split("\n")) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null && !has(c)) list.add(c);
		}
		getWindow().getDecorView().setBackgroundColor(page);
		getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
		if (Build.VERSION.SDK_INT >= 21) {
			getWindow().setStatusBarColor(page);
			getWindow().setNavigationBarColor(page);
		}
		if (Build.VERSION.SDK_INT >= 23 && !dark) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
		root = new FrameLayout(this);
		root.setBackgroundColor(page);
		// v2.289: the same top zone as on every page (portrait phone, Android 11+); otherwise the window keeps the bars clear.
		View zone = TopBand.zone(this, root, dark, Region.clk12(this, first));
		if (zone == root) root.setFitsSystemWindows(true);
		setContentView(zone);
		Log.i(this, "LOC", "lista localităților: " + list.size());
		if (getIntent().getBooleanExtra("search", false)) showMap();
		else showList();
	}

	private Cities loadCities() {
		Cities c;
		try {
			c = new Cities(readAll(getAssets().open("cities.txt")));
		} catch (Exception e) {
			c = new Cities("");
		}
		try {
			c.addWorld(readAll(getAssets().open("world.txt")));
			c.addUS(readAll(getAssets().open("us.txt")));
		} catch (Exception e) {
			// the Romanian list alone
		}
		return c;
	}

	private boolean has(Cities.City c) {
		for (Cities.City o : list) if (o.same(c)) return true;
		return false;
	}

	// --- saving -------------------------------------------------------------------------------

	/** The list kept: the first town as "city", the others as "screens"; their files when taken out. */
	private void save() {
		if (list.isEmpty()) return;
		StringBuilder sb = new StringBuilder();
		for (int k = 1; k < list.size(); k++) sb.append(sb.length() > 0 ? "\n" : "").append(list.get(k).key());
		SharedPreferences.Editor e = prefs.edit().putString("screens", sb.toString());
		String was = prefs.getString("city", "");
		if (!list.get(0).key().equals(was)) {
			// v2.152 (Viorel): the saved weather follows the towns; nothing is downloaded again.
			Fetcher.swapFirst(this, Cities.City.fromKey(was), list.get(0));
			e.putString("city", list.get(0).key());
			// Another first town: the GPS no longer replaces it (as a town picked from the list).
			e.putBoolean("autoLoc", false);
			autoLoc = false;
			changedFirst = true;
			Log.i(this, "LOC", "prima localitate: " + list.get(0).label() + " (localizarea automată oprită)");
		}
		e.apply();
		for (String k : dropped) {
			Cities.City c = Cities.City.fromKey(k);
			if (c == null || has(c)) continue;
			Fetcher.dropPlace(this, Fetcher.placeId(c));
			// v2.310 (Viorel 24.12): only the user deletes a town; its maps and, with the last town of a country, that country's localities go too.
			Kept.forget(this, c);
			Places.deleted(this, c, list);
			OffMaps.erase(this, c);
			Bld.forget(this, c);
		}
		dropped.clear();
		Intent r = new Intent().putExtra("firstChanged", changedFirst);
		setResult(RESULT_OK, r);
	}

	private void finishShow(Cities.City c) {
		save();
		Intent r = new Intent().putExtra("firstChanged", changedFirst).putExtra("show", c == null ? "" : c.key());
		setResult(RESULT_OK, r);
		finish();
	}

	@Override
	protected void onPause() {
		hintOff(false);
		super.onPause();
		ui.removeCallbacks(loadTick);
		if (tools != null) tools.stop();
		if (near != null) near.stop();
	}

	@Override
	protected void onResume() {
		super.onResume();
		ui.removeCallbacks(loadTick);
		ui.post(loadTick);
		refreshPlaces();
		if (tools != null && "map".equals(mode)) {
			tools.start();
			offline();
		}
	}

	private boolean refreshing;

	/**
	 * v2.331 (Viorel 25.12): the towns of the list that have no weather yet, or an old one, get it as soon as the window
	 * is open (one after the other, with internet), not when their screen is opened.
	 */
	private void refreshPlaces() {
		if (refreshing || list.size() < 2 || !NetJob.online(this)) return;
		final List<Cities.City> todo = new ArrayList<Cities.City>();
		String cached = prefs.getString("cacheCity", "");
		for (int k = 1; k < list.size(); k++) {
			Cities.City c = list.get(k);
			if (c.key().equals(cached)) continue;
			long id = Fetcher.placeId(c);
			if (Fetcher.read(this, Fetcher.parcelFile(id, "forecast.json")) == null || System.currentTimeMillis() - prefs.getLong("pmf_" + id, 0) > 3600000L) todo.add(c);
		}
		if (todo.isEmpty()) return;
		refreshing = true;
		final Context app = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				try {
					for (final Cities.City c : todo) {
						Fetcher.Result r = Fetcher.downloadPlace(app, c);
						if (r.forecast != null) {
							Fetcher.savePlace(app, Fetcher.placeId(c), r);
							Log.i(app, "LOC", "vremea descărcată pentru " + c.label() + " (lista)");
						}
						ui.post(new Runnable() {
							public void run() {
								fresh();
							}
						});
					}
				} finally {
					refreshing = false;
				}
			}
		}, "places-weather").start();
	}

	private boolean stale;

	/** The weather of a town has come: the list is built again, but not under a running tutorial (it would end it). */
	private void fresh() {
		// v3.032.03: nor under a finger that moves a town: the card would fall back. The list is built again when it is let go.
		stale = dragRow != null;
		if (stale) return;
		if (found == null && mode != null && !"map".equals(mode) && !isFinishing() && !(tour != null && tour.active())) showList();
	}

	/** The card has been let go: what came meanwhile is shown, once the card has slid into its place. */
	private void dropped() {
		if (stale) ui.postDelayed(new Runnable() {
			public void run() {
				if (stale) fresh();
			}
		}, 200);
	}

	/** v2.313: the download lines of the Localities window, drawn again while the maps come. */
	private boolean loadShown;
	private final Runnable loadTick = new Runnable() {
		public void run() {
			boolean on = OffMaps.active(PlacesActivity.this) != null;
			if ((on || loadShown) && "list".equals(mode)) redraw(root);
			loadShown = on;
			ui.postDelayed(this, 1000);
		}
	};

	private void redraw(View v) {
		if (v instanceof Row) {
			v.requestLayout();
			v.invalidate();
		} else if (v instanceof android.view.ViewGroup) {
			android.view.ViewGroup g = (android.view.ViewGroup) v;
			for (int k = 0; k < g.getChildCount(); k++) redraw(g.getChildAt(k));
		}
	}

	private Row dragRow;

	/** v3.030.04: the list scrolls by itself near the top or the bottom edge while a card is dragged. */
	private int edgeScroll(float rawY) {
		if (listSv == null) return 0;
		int[] at = new int[2];
		listSv.getLocationOnScreen(at);
		int zone = px(72), step = px(14), d = 0;
		if (rawY < at[1] + zone) d = -step;
		else if (rawY > at[1] + listSv.getHeight() - zone) d = step;
		if (d == 0) return 0;
		int before = listSv.getScrollY();
		listSv.scrollBy(0, d);
		return listSv.getScrollY() - before;
	}

	@Override
	public void onBackPressed() {
		if (dragRow != null) {
			dragRow.cancelDrag();
			return;
		}
		if (tour != null && tour.active()) {
			tour.end();
			return;
		}
		if (ask != null) {
			// v2.310: Back over the question about the maps is "Not now".
			askDone(false);
			return;
		}
		if (mode.equals("select") || mode.equals("sort")) {
			ticked.clear();
			mode = "list";
			if (tools != null) tools.stop();
			showList();
			return;
		}
		if (mode.equals("map") && !list.isEmpty()) {
			hideKeys();
			mode = "list";
			if (tools != null) tools.stop();
			showList();
			return;
		}
		save();
		super.onBackPressed();
	}

	// --- the list -----------------------------------------------------------------------------

	/** v2.328 (Viorel 24.12): the page stays where it is when a town is ticked (the list is built again, not scrolled). */
	private ScrollView listSv;

	private void showList() {
		final int keepY = listSv != null && listSv.isAttachedToWindow() ? listSv.getScrollY() : -1;
		root.removeAllViews();
		LinearLayout col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		root.addView(col, new FrameLayout.LayoutParams(-1, -1));
		LinearLayout hdr = new LinearLayout(this);
		hdr.setGravity(Gravity.CENTER_VERTICAL);
		hdr.setPadding(px(6), px(4), px(6), px(4));
		col.addView(hdr, new LinearLayout.LayoutParams(-1, px(60)));
		boolean sel = mode.equals("select"), sort = mode.equals("sort");
		if (sel) {
			hdr.addView(iconBtn("x", Tr.t("Cancel", "Anulează"), new Runnable() {
				public void run() {
					onBackPressed();
				}
			}));
			hdr.addView(title(ticked.size() == 0 ? Tr.t("Select towns", "Selectează localități") : ticked.size() + " " + Tr.t("selected", "selectate")), new LinearLayout.LayoutParams(0, -2, 1));
			final boolean all = ticked.size() == list.size();
			TextView a = pillText((all ? "☑ " : "☐ ") + Tr.t("All", "Toate"), false);
			a.setContentDescription(Tr.t("Select all", "Selectează toate") + (all ? ", " + Tr.t("ticked", "bifat") : ""));
			a.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					if (all) ticked.clear();
					else for (int k = 0; k < list.size(); k++) ticked.add(k);
					showList();
				}
			});
			hdr.addView(a);
		} else if (sort) {
			hdr.addView(iconBtn("back", Tr.t("Back", "Înapoi"), new Runnable() {
				public void run() {
					onBackPressed();
				}
			}));
			hdr.addView(title(Tr.t("Reorder", "Reordonează")), new LinearLayout.LayoutParams(0, -2, 1));
			hdr.addView(iconBtn("check", Tr.t("Done", "Gata"), new Runnable() {
				public void run() {
					save();
					mode = "list";
					if (tools != null) tools.stop();
					showList();
				}
			}));
		} else {
			hdr.addView(iconBtn("back", Tr.t("Back", "Înapoi"), new Runnable() {
				public void run() {
					onBackPressed();
				}
			}));
			hdr.addView(title(Tr.t("Towns", "Localități")), new LinearLayout.LayoutParams(0, -2, 1));
			hdr.addView(Tour.mark(iconBtn("search", Tr.t("Search a town on the map", "Caută o localitate pe hartă"), new Runnable() {
				public void run() {
					showMap();
				}
			}), "search"));
			hdr.addView(iconBtn("trash", Tr.t("Select towns to delete", "Selectează localități pentru ștergere"), new Runnable() {
				public void run() {
					mode = "select";
					ticked.clear();
					showList();
				}
			}));
			// v2.270 (Viorel 30.11): the move sign (arrow and six dots) opens the editing (tick, move, label).
			View so = iconBtn("move", Tr.t("Edit the towns: move, label, delete", "Editează localitățile: mută, etichetă, șterge"), new Runnable() {
				public void run() {
					mode = "select";
					ticked.clear();
					showList();
				}
			});
			Tour.mark(so, "move");
			so.setEnabled(list.size() > 1);
			so.setAlpha(list.size() > 1 ? 1f : 0.38f);
			hdr.addView(so);
		}
		final ScrollView sv = new ScrollView(this);
		listSv = sv;
		col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
		LinearLayout inner = new LinearLayout(this);
		inner.setOrientation(LinearLayout.VERTICAL);
		inner.setPadding(px(16), px(4), px(16), px(16));
		sv.addView(inner);
		if (keepY > 0) sv.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
			public boolean onPreDraw() {
				sv.getViewTreeObserver().removeOnPreDrawListener(this);
				sv.scrollTo(0, keepY);
				return true;
			}
		});
		if (sort) inner.addView(hint("✋", Tr.t("Press the move sign at the right and drag up or down. The number is the screen the town will have.",
				"Apasă pe semnul de mutare din dreapta și trage în sus sau în jos. Numărul este ecranul pe care îl va avea localitatea.")), lp(-1, -2, 0, 12));
		android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
		flow = (dm.widthPixels - px(32)) / dm.density >= 560;
		if (flow && !sort && !sel) {
			// v3.026.01 (Viorel 29.12): sideways two equal columns, as on the Parcels page; every card the same size.
			CardGrid grid = new CardGrid(this, 2, px(12), px(1292));
			grid.even = true;
			rows = grid;
			FrameLayout centre = new FrameLayout(this);
			centre.addView(rows, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL));
			inner.addView(centre, lp(-1, -2, 0, 12));
			for (int k = 0; k < list.size(); k++) rows.addView(new Row(k));
		} else {
			LinearLayout l = new Stack(this);
			l.setOrientation(LinearLayout.VERTICAL);
			rows = l;
			inner.addView(rows, new LinearLayout.LayoutParams(-1, -2));
			for (int k = 0; k < list.size(); k++) rows.addView(new Row(k), lp(-1, -2, 0, 12));
		}
		Tour.mark(rows, "rows");
		// v2.153 (Viorel): the explanation at the bottom of the screen, small like the source line.
		// v2.354: while selecting on a low screen (a phone on its side) it goes after the list, so the towns keep their room.
		boolean sideways = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		if (sideways && !sel) inner.setPadding(px(HelpButton.SIZE + 4), px(4), px(HelpButton.SIZE + 4), px(16)); // clear of the (?) button
		// v3.027 (Viorel 29.12): upright the explanation is the last row of the list; sideways it stays fixed at the bottom edge, on one or two lines.
		LinearLayout under = sideways ? col : inner;
		sv.setFillViewport(true);
		if (!sideways && (mode.equals("list") || sel)) {
			inner.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1));
			inner.setPadding(inner.getPaddingLeft(), inner.getPaddingTop(), inner.getPaddingRight(), 0); // the note ends at the edge
		}
		if (mode.equals("list")) {
			under.addView(note(Tr.t("List order = screen order.", "Ordinea listei = ordinea ecranelor.")), new LinearLayout.LayoutParams(-1, -2));
		}
		if (sel) {
			// v2.270 (Viorel 30.11): Label and Delete in a frosted-glass bar in the app's theme, round icons as the main screen's bar.
			boolean allSel = ticked.size() >= list.size() && list.size() > 0;
			if (allSel) {
				View hn = hint("ⓘ", Tr.t("The last town cannot be deleted. Leave at least one unticked.", "Ultima localitate nu se poate șterge. Lasă cel puțin una nebifată."));
				LinearLayout.LayoutParams hl = lp(-1, -2, 0, 8);
				hl.leftMargin = px(16);
				hl.rightMargin = px(16);
				col.addView(hn, hl);
			}
			LinearLayout bar = new LinearLayout(this);
			bar.setGravity(Gravity.CENTER);
			bar.setPadding(px(8), px(6), px(8), px(5));
			bar.setBackground(round(Glass.alpha(cardC, 0.86f), px(32), edge));
			if (Build.VERSION.SDK_INT >= 21) bar.setElevation(px(6));
			boolean one = ticked.size() == 1;
			bar.addView(Tour.mark(footBtn("tag", Tr.t("Label", "Etichetă"), one, ink, new Runnable() {
				public void run() {
					if (ticked.size() == 1) askLabel(ticked.iterator().next());
				}
			}, one ? null : Tr.t("Tick one town to give it a label.", "Bifează o singură localitate ca să-i dai o etichetă.")), "label"), new LinearLayout.LayoutParams(-2, -2));
			boolean ok = ticked.size() > 0 && !allSel;
			bar.addView(Tour.mark(footBtn("trash", Tr.t("Delete", "Șterge"), ok, dark ? warnR : 0xFFB3261E, new Runnable() {
				public void run() {
					deleteTicked();
				}
			}, ok ? null : allSel ? Tr.t("The last town cannot be deleted.", "Ultima localitate nu se poate șterge.") : Tr.t("Tick the towns to delete.", "Bifează localitățile de șters.")), "delete"), new LinearLayout.LayoutParams(-2, -2));
			// v3.032.04 (Viorel 18.12): a clearer way out than the x at the top
			bar.addView(Tour.mark(footBtn("check", Tr.t("Done", "Gata"), true, ink, new Runnable() {
				public void run() {
					onBackPressed();
				}
			}, null), "done"), new LinearLayout.LayoutParams(-2, -2));
			LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
			bl.gravity = Gravity.CENTER_HORIZONTAL;
			bl.setMargins(0, px(8), 0, px(flow ? 18 : HelpButton.ROOM)); // the (?) button stands under it, on a wide screen beside it
			if (sideways) {
				bar.setOrientation(LinearLayout.VERTICAL);
				int at = col.indexOfChild(sv);
				col.removeView(sv);
				LinearLayout side = new LinearLayout(this);
				side.setGravity(Gravity.CENTER_VERTICAL);
				side.addView(sv, new LinearLayout.LayoutParams(0, -1, 1));
				LinearLayout.LayoutParams br = new LinearLayout.LayoutParams(-2, -2);
				br.rightMargin = px(16);
				br.leftMargin = px(8);
				// v3.032.04: centred in the room over the (?) (a margin of a half moves the centre so much), so that on a low screen the three buttons stay whole
				br.bottomMargin = px(HelpButton.SIZE) / 2;
				side.addView(bar, br);
				col.addView(side, at, new LinearLayout.LayoutParams(-1, 0, 1));
			} else col.addView(bar, bl);
		}
		helpButton();
		if (highlight != null) {
			final String h = highlight;
			highlight = null;
			ui.postDelayed(new Runnable() {
				public void run() {
					sv.fullScroll(View.FOCUS_DOWN);
				}
			}, 50);
			toast(h);
		}
	}

	private void deleteTicked() {
		if (ticked.isEmpty() || ticked.size() >= list.size()) return;
		List<Cities.City> keep = new ArrayList<Cities.City>();
		StringBuilder names = new StringBuilder();
		for (int k = 0; k < list.size(); k++) {
			if (ticked.contains(k)) {
				dropped.add(list.get(k).key());
				names.append(names.length() > 0 ? ", " : "").append(list.get(k).name);
			} else keep.add(list.get(k));
		}
		list.clear();
		list.addAll(keep);
		ticked.clear();
		Log.i(this, "LOC", "șterse din listă: " + names);
		save();
		mode = "list";
		if (tools != null) tools.stop();
		showList();
		toast(Tr.t("Deleted: ", "Șterse: ") + names);
	}

	/** v3.030.04: a column of cards where one can change place without leaving the window (the finger keeps it). */
	private static final class Stack extends LinearLayout {
		Stack(Context c) {
			super(c);
		}

		void reorder(int from, int to) {
			if (from == to) return;
			View v = getChildAt(from);
			ViewGroup.LayoutParams lp = v.getLayoutParams();
			detachViewFromParent(from);
			attachViewToParent(v, to, lp);
			requestLayout();
			invalidate();
		}
	}

	/** Moves the town at FROM to TO (the rows follow) and keeps the list. */
	private void move(int from, int to) {
		if (from == to || to < 0 || to >= list.size()) return;
		Cities.City c = list.remove(from);
		list.add(to, c);
		// v2.270: the ticks follow their towns
		boolean was = ticked.remove(from);
		Set<Integer> moved = new HashSet<Integer>();
		for (int k : ticked) moved.add(k > from && k <= to ? k - 1 : k < from && k >= to ? k + 1 : k);
		ticked.clear();
		ticked.addAll(moved);
		if (was) ticked.add(to);
		// v3.030.04 (Viorel 30.12): the card under the finger stays in the window, so the drag goes on over many places
		if (rows instanceof Stack) ((Stack) rows).reorder(from, to);
		else if (rows instanceof CardGrid) ((CardGrid) rows).reorder(from, to);
		else {
			View v = rows.getChildAt(from);
			rows.removeViewAt(from);
			rows.addView(v, to);
		}
		for (int k = 0; k < rows.getChildCount(); k++) ((Row) rows.getChildAt(k)).idx = k;
		rows.invalidate();
		for (int k = 0; k < rows.getChildCount(); k++) rows.getChildAt(k).invalidate();
	}

	/** What a row shows of a town: from what is saved on the phone. */
	private static final class Look {
		String icon = "", temp = "", minmax = "", desc = "", when = "", warn = "";
		int level;
	}

	private Look look(int idx) {
		Look o = new Look();
		Cities.City c = list.get(idx);
		try {
			String f, u;
			long at;
			List<Warnings.Warn> ws;
			if (c.key().equals(prefs.getString("cacheCity", ""))) {
				f = Fetcher.read(this, "forecast.json");
				u = Fetcher.read(this, "uv.json");
				at = prefs.getLong("fetched", 0);
				ws = Fetcher.warnings(this, c);
			} else {
				long id = Fetcher.placeId(c);
				f = Fetcher.read(this, Fetcher.parcelFile(id, "forecast.json"));
				u = Fetcher.read(this, Fetcher.parcelFile(id, "uv.json"));
				at = prefs.getLong("pmf_" + id, 0);
				ws = Fetcher.parcelWarnings(this, id, c);
			}
			if (f != null) {
				Weather w = Weather.parse(f);
				if (u != null) Weather.addExtra(w, u);
				String[] d = texts.describe(w.code, w.isDay);
				o.icon = d[0];
				o.desc = d.length > 1 ? d[1] : "";
				boolean imp = Region.imperial(this, c);
				o.temp = deg(w.temp, imp) + "°";
				if (!Double.isNaN(w.tmax) && !Double.isNaN(w.tmin)) o.minmax = deg(w.tmax, imp) + "° / " + deg(w.tmin, imp) + "°";
			}
			if (at > 0) o.when = Tr.t("updated ", "actualizat ") + new java.text.SimpleDateFormat(Region.clk12(this, c) ? "d MMM, h:mm a" : "d MMM, HH:mm", new java.util.Locale(Tr.lang().equals("us") ? "en" : Tr.lang())).format(new java.util.Date(at));
			if (ws != null && !ws.isEmpty()) {
				Warnings.Warn w = ws.get(0);
				for (Warnings.Warn x : ws) if (x.level > w.level) w = x;
				o.level = w.level;
				String code = w.level >= 3 ? Tr.t("RED CODE", "COD ROȘU") : w.level == 2 ? Tr.t("ORANGE CODE", "COD PORTOCALIU") : Tr.t("YELLOW CODE", "COD GALBEN");
				if (w.nws) code = w.type;
				// v2.240 (Viorel): the type in the app's language ("GER", not "LOW-TEMPERATURE").
				o.warn = (code + (w.nws || w.type == null || w.type.length() == 0 ? "" : " · " + texts.warnType(w.type))).toUpperCase();
			}
		} catch (Exception e) {
			// nothing saved yet: the name alone
		}
		return o;
	}

	private static long deg(double t, boolean imp) {
		return Math.round(imp ? t * 9 / 5 + 32 : t);
	}

	/** One town as a card: tap (list: its screen; select: tick), the move sign (reorder). */
	private final class Row extends View {
		int idx;
		final Look o;
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final AndroidGfx g = new AndroidGfx(getAssets());
		private float dragY, startTop;
		private boolean dragging, cancelled;
		private int from0 = -1;

		/** The finger is on the card, its last place; the card lifted by a long press in the list; the finger has gone far enough to move it. */
		private boolean down, held, moved;
		private float lastX, lastY, dragX, startX, rawTx;

		private void tick() {
			mode = "select";
			ticked.clear();
			ticked.add(idx);
			showList();
		}

		/** v3.032.04: a long press in the list: the card follows the finger, without the ticking. */
		private void lift() {
			held = true;
			moved = false;
			grab(lastX, lastY);
		}

		private void grab(float x, float y) {
			dragging = true;
			dragRow = this;
			from0 = idx;
			dragX = x;
			dragY = y;
			startTop = startX = 0;
			rawTy = rawTx = 0;
			getParent().requestDisallowInterceptTouchEvent(true);
			setElevation(px(8));
			// v3.030.05: no enlarging: the container cut the edge of the outline
			invalidate();
		}

		/** The way from this card to its neighbour's place (the neighbour may be of another height). */
		private float stepTo(int k) {
			return rows.getChildAt(k).getHeight() + px(12);
		}

		/** v3.030.04: Back with the finger down: the card returns, nothing is saved, the ticks stay. */
		void cancelDrag() {
			if (!dragging) return;
			dragging = held = false;
			dragRow = null;
			dropped();
			cancelled = true;
			if (from0 >= 0 && from0 < list.size() && from0 != idx) move(idx, from0);
			animate().translationX(0).translationY(0).scaleX(1f).scaleY(1f).setDuration(0).start();
			setElevation(0);
			invalidate();
		}

		Row(int k) {
			super(PlacesActivity.this);
			idx = k;
			o = look(k);
			setClickable(true);
			setFocusable(true);
			setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					if (mode.equals("select")) {
						if (!ticked.remove(idx)) ticked.add(idx);
						showList();
					} else if (mode.equals("list")) {
						Log.i(PlacesActivity.this, "LOC", "din listă: ecranul " + (idx + 1) + " (" + list.get(idx).label() + ")");
						finishShow(list.get(idx));
					}
				}
			});
			setOnLongClickListener(new View.OnLongClickListener() {
				public boolean onLongClick(View v) {
					if (!mode.equals("list")) return false;
					// v3.032.04 (Viorel 18.12): with the finger down the card is lifted: dragged, it moves at once; let go in place, it is ticked
					if (down && list.size() > 1) lift();
					else tick();
					return true;
				}
			});
			if (Build.VERSION.SDK_INT >= 21) setAccessibilityDelegate(new View.AccessibilityDelegate() {
				public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo n) {
					super.onInitializeAccessibilityNodeInfo(host, n);
					n.setContentDescription(speak());
					if (mode.equals("sort") || mode.equals("select")) {
						if (idx > 0) n.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.widget_root + 1, Tr.t("Move up", "Mută mai sus")));
						if (idx < list.size() - 1) n.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.widget_root + 2, Tr.t("Move down", "Mută mai jos")));
					}
					if (mode.equals("select")) {
						n.setCheckable(true);
						n.setChecked(ticked.contains(idx));
					}
				}

				public boolean performAccessibilityAction(View host, int action, Bundle args) {
					if (action == R.id.widget_root + 1 || action == R.id.widget_root + 2) {
						int to = idx + (action == R.id.widget_root + 1 ? -1 : 1);
						move(idx, to);
						save();
						announceForAccessibility(list.get(to).name + ", " + Tr.t("screen ", "ecranul ") + (to + 1));
						return true;
					}
					return super.performAccessibilityAction(host, action, args);
				}
			});
		}

		String speak() {
			Cities.City c = list.get(idx);
			String lab = labelOf(c);
			StringBuilder b = new StringBuilder(lab != null ? lab + ", " + c.name : c.name);
			if (idx == 0 && autoLoc) b.append(", ").append(Tr.t("your location", "locația ta"));
			if (o.temp.length() > 0) b.append(", ").append(o.temp.replace("°", " " + Tr.t("degrees", "grade")));
			if (o.desc.length() > 0) b.append(", ").append(o.desc);
			if (o.warn.length() > 0) b.append(", ").append(o.warn.toLowerCase());
			if (load() != null) b.append(", ").append(load());
			b.append(". ").append(Tr.t("Screen ", "Ecranul ")).append(idx + 1).append(Tr.t(" of ", " din ")).append(list.size());
			if (mode.equals("sort") || mode.equals("select")) b.append(". ").append(Tr.t("Move: drag up or down", "Mută: trage în sus sau în jos"));
			return b.toString();
		}

		private float sp(float s) {
			return s * ts * getResources().getDisplayMetrics().scaledDensity;
		}

		@Override
		protected void onMeasure(int wm, int hm) {
			int w = MeasureSpec.getSize(wm);
			// v2.240 (Viorel): taller cards, every line whole: name, place, update time, then the warning on its own line.
			float h = px(16) + sp(21) + sp(14) * 1.35f + (hasWhen() || mode.equals("sort") ? sp(13) * 1.45f : 0) + sp(6) + px(14);
			float tsz = sp(mode.equals("select") ? 28 : 34);
			if (o.temp.length() > 0 && mode.equals("list")) h = Math.max(h, tsz * 1.2f + sp(14) * 1.4f + px(30));
			h += warnH() + loadH();
			setMeasuredDimension(w, (int) Math.max(px(mode.equals("sort") ? 80 : 104), h));
		}

		private boolean hasWhen() {
			return o.when.length() > 0 && !mode.equals("sort");
		}

		/** v2.313: what the town's download says, under its card (null: nothing). */
		String load() {
			return mode.equals("list") && idx < list.size() ? OffMaps.status(PlacesActivity.this, list.get(idx)) : null;
		}

		private float loadH() {
			return load() != null ? sp(13) * 1.5f + px(8) : 0;
		}

		/** The height of the warning's line at the bottom (0 without a warning). */
		private float warnH() {
			return o.warn.length() > 0 ? sp(11.5f) * 2.2f + px(4) : 0;
		}

		private boolean onHandle(float x) {
			return x > getWidth() - px(64);
		}

		/** v2.320: where the "Try again" / "Download" of the download line is (empty: none). */
		private final RectF act = new RectF();

		@Override
		public boolean onTouchEvent(MotionEvent e) {
			if (mode.equals("list") && !act.isEmpty() && act.contains(e.getX(), e.getY()) && idx < list.size()) {
				if (e.getActionMasked() == MotionEvent.ACTION_UP) {
					Cities.City t = list.get(idx);
					Log.i(PlacesActivity.this, "HĂRȚI", "reîncercare cerută pentru " + t.name);
					OffMaps.start(PlacesActivity.this, t);
					invalidate();
				}
				return true;
			}
			if (cancelled) {
				int a = e.getActionMasked();
				if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) cancelled = false;
				return true;
			}
			lastX = e.getRawX();
			lastY = e.getRawY();
			int act0 = e.getActionMasked();
			if (act0 == MotionEvent.ACTION_DOWN) down = true;
			else if (act0 == MotionEvent.ACTION_UP || act0 == MotionEvent.ACTION_CANCEL) down = false;
			if (!mode.equals("sort") && !mode.equals("select") && !held) return super.onTouchEvent(e);
			switch (e.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				if (!onHandle(e.getX())) return super.onTouchEvent(e);
				grab(e.getRawX(), e.getRawY());
				return true;
			case MotionEvent.ACTION_MOVE:
				if (!dragging) return super.onTouchEvent(e);
				if (held && !moved) {
					if (Math.hypot(e.getRawX() - dragX, e.getRawY() - dragY) <= android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop()) return true;
					moved = true;
				}
				if (rows instanceof CardGrid && ((CardGrid) rows).cols > 1) {
					// v3.032.04: two columns: the card goes to the cell under it, as on the Parcels page
					int x0 = getLeft(), y0 = getTop();
					placeX(e.getRawX() - dragX + startX);
					placeY(e.getRawY() - dragY + startTop);
					int to = ((CardGrid) rows).cellAt(x0 + getWidth() / 2f + getTranslationX(), y0 + getHeight() / 2f + getTranslationY());
					if (to >= 0 && to != idx && to < list.size()) {
						move(idx, to);
						startX -= getLeft() - x0;
						startTop -= getTop() - y0;
					}
					startTop += edgeScroll(e.getRawY());
					placeX(e.getRawX() - dragX + startX);
					placeY(e.getRawY() - dragY + startTop);
					return true;
				}
				float dy = e.getRawY() - dragY + startTop;
				while (idx > 0 && dy < -stepTo(idx - 1) / 2) {
					float step = stepTo(idx - 1);
					move(idx, idx - 1);
					startTop += step;
					dy = e.getRawY() - dragY + startTop;
				}
				while (idx < list.size() - 1 && dy > stepTo(idx + 1) / 2) {
					float step = stepTo(idx + 1);
					move(idx, idx + 1);
					startTop -= step;
					dy = e.getRawY() - dragY + startTop;
				}
				startTop += edgeScroll(e.getRawY());
				placeY((e.getRawY() - dragY + startTop));
				return true;
			case MotionEvent.ACTION_UP:
			case MotionEvent.ACTION_CANCEL:
				if (!dragging) return super.onTouchEvent(e);
				dragging = false;
				dragRow = null;
				boolean off = e.getActionMasked() == MotionEvent.ACTION_CANCEL, still = held && !moved;
				if (held) {
					held = false;
					// the press of the list's touch ends too, without a tap
					MotionEvent end = MotionEvent.obtain(e);
					end.setAction(MotionEvent.ACTION_CANCEL);
					super.onTouchEvent(end);
					end.recycle();
				}
				if (still) {
					setElevation(0);
					invalidate();
					if (off) dropped();
					else tick();
					return true;
				}
				dropped();
				if (off && from0 >= 0 && from0 < list.size()) {
					move(idx, from0); // a called-off touch: the old place, nothing is saved
					animate().translationX(0).translationY(0).scaleX(1f).scaleY(1f).setDuration(0).start();
					setElevation(0);
					invalidate();
					return true;
				}
				animate().translationX(0).translationY(0).scaleX(1f).scaleY(1f).setDuration(Motion.off(PlacesActivity.this) ? 0 : 150).start();
				setElevation(0);
				save();
				Log.i(PlacesActivity.this, "LOC", "reordonare: " + list.get(idx).name + " pe ecranul " + (idx + 1));
				invalidate();
				return true;
			}
			return super.onTouchEvent(e);
		}

		/** v3.030.05: the lifted card stops at the top of the first card and the bottom of the last one. */
		private float rawTy;

		private void placeY(float ty) {
			rawTy = ty;
			setTranslationY(limitY(ty));
		}

		private void placeX(float tx) {
			rawTx = tx;
			setTranslationX(Math.max(-getLeft(), Math.min(rows.getWidth() - getRight(), tx)));
		}

		/** After a move the row is laid out at its new place: the stop is worked out again from there. */
		@Override
		protected void onLayout(boolean changed, int l, int t, int r, int b) {
			super.onLayout(changed, l, t, r, b);
			if (dragging) {
				setTranslationY(limitY(rawTy));
				if (rows instanceof CardGrid) placeX(rawTx);
			}
		}

		private float limitY(float ty) {
			if (rows == null) return ty;
			float lo = -getTop(), hi = rows.getHeight() - getBottom();
			return Math.max(lo, Math.min(hi, ty));
		}

		private int solidOver(int c) {
			return (c >>> 24) == 255 ? c : mix(page, c | 0xFF000000, (c >>> 24) / 255f);
		}

		@Override
		protected void onDraw(Canvas c) {
			float w = getWidth(), h = getHeight(), r = px(16);
			boolean sel = mode.equals("select") && ticked.contains(idx);
			boolean lifted = dragging;
			RectF rf = new RectF(px(1), px(1), w - px(1), h - px(1));
			p.setStyle(Paint.Style.FILL);
			p.setColor(solidOver(sel ? selC : cardC)); // v3.030.05: the lifted card keeps its colour (Viorel 30.12: no white sheet)
			c.drawRoundRect(rf, r, r, p);
			if (o.warn.length() > 0) {
				c.save();
				Path clip = new Path();
				clip.addRoundRect(rf, r, r, Path.Direction.CW);
				c.clipPath(clip);
				p.setColor(o.level >= 3 ? warnR : o.level == 2 ? warnO : warnY);
				c.drawRect(0, 0, px(5), h, p);
				c.restore();
			}
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(sel || lifted ? px(2) : px(1));
			p.setColor(sel || lifted ? accent : edge);
			c.drawRoundRect(rf, r, r, p);
			p.setStyle(Paint.Style.FILL);
			float x = px(18);
			if (mode.equals("select")) {
				float cr = px(14), cx = x + cr, cy = h / 2;
				if (sel) {
					p.setColor(pri);
					c.drawCircle(cx, cy, cr, p);
					icon(c, "check", cx, cy, px(18), priInk);
				} else {
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(px(2));
					p.setColor(dim);
					c.drawCircle(cx, cy, cr - px(1), p);
					p.setStyle(Paint.Style.FILL);
				}
				x += cr * 2 + px(12);
			} else if (mode.equals("sort")) {
				float cr = px(16), cx = x + cr, cy = h / 2;
				p.setColor(selC);
				c.drawCircle(cx, cy, cr, p);
				text(c, true, sp(16), String.valueOf(idx + 1), cx, cy + sp(16) * 0.36f, accent, Paint.Align.CENTER);
				x += cr * 2 + px(12);
			}
			// The right side.
			float right = w - px(16);
			// v3.026.01 (Viorel 29.12): in two columns the name has the whole first line; the weather stands under it,
			// beside the place and the update time (beside the name, large letters left only "…").
			boolean under = flow && mode.equals("list");
			float line2 = px(14) + sp(21) + sp(14) * 1.35f, line3 = line2 + sp(14) * 1.35f;
			float right2 = right, right3 = right;
			if (mode.equals("sort") || mode.equals("select")) {
				icon(c, "move", w - px(36), h / 2, px(28), lifted ? accent : dim);
				right = w - px(64);
			} else if (under && o.temp.length() > 0) {
				float tsz = sp(26), base = line2 + sp(6);
				text(c, true, tsz, o.temp, right, base, ink, Paint.Align.RIGHT);
				p.setTypeface(Fonts.bold(PlacesActivity.this));
				p.setTextSize(tsz);
				float left = right - p.measureText(o.temp), is = tsz * 1.15f;
				p.setTypeface(Fonts.reg(PlacesActivity.this));
				p.setTextSize(sp(14));
				// the sky's picture only where the place's name still fits beside it
				if (o.icon.length() > 0 && WxIcon.has(o.icon) && x + p.measureText(placeLine(list.get(idx))) <= left - is - px(14)) {
					g.c = c;
					WxIcon.draw(g, o.icon, left - is - px(4), base - tsz * 0.8f - is * 0.12f, is, 1, Theme.icon(dark));
					left -= is + px(4);
				}
				right2 = left - px(10);
				if (o.minmax.length() > 0) {
					text(c, false, sp(14), o.minmax, w - px(16), line3 + sp(6), dim, Paint.Align.RIGHT);
					p.setTextSize(sp(14));
					right3 = w - px(16) - p.measureText(o.minmax) - px(10);
				}
			} else if (o.temp.length() > 0) {
				float tsz = sp(mode.equals("select") ? 28 : 34);
				p.setTypeface(Fonts.bold(PlacesActivity.this));
				p.setTextSize(tsz);
				float tw = p.measureText(o.temp);
				float top = (h - warnH() - loadH()) / 2;
				float base = mode.equals("select") ? top + tsz * 0.36f : top + tsz * 0.1f;
				text(c, true, tsz, o.temp, right, base, ink, Paint.Align.RIGHT);
				float left = right - tw;
				if (!mode.equals("select")) {
					if (o.icon.length() > 0 && WxIcon.has(o.icon)) {
						float is = tsz * 1.15f;
						g.c = c;
						WxIcon.draw(g, o.icon, left - is - px(4), base - tsz * 0.8f - is * 0.12f, is, 1, Theme.icon(dark));
						left -= is + px(4);
					}
					if (o.minmax.length() > 0) text(c, false, sp(14), o.minmax, right, base + sp(14) * 1.35f, dim, Paint.Align.RIGHT);
				}
				right = left - px(10);
			}
			if (!under) right2 = right3 = right;
			// The name, the place, the warning or the update time.
			float y = px(14) + sp(21);
			float nx = x;
			String lab = labelOf(list.get(idx));
			if (lab != null) {
				icon(c, iconOf(list.get(idx), lab), nx + sp(9), y - sp(7.5f), sp(18), accent);
				nx += sp(22);
			} else if (idx == 0 && autoLoc) {
				icon(c, "pin", nx + sp(9), y - sp(7.5f), sp(18), accent);
				nx += sp(22);
			}
			String shown = lab != null ? lab : list.get(idx).name;
			// v2.152 (Viorel): a long name gets a smaller font so that it shows whole (down to 13 sp, then "…").
			float ns = sp(21);
			p.setTypeface(Fonts.bold(PlacesActivity.this));
			p.setTextSize(ns);
			float nw = p.measureText(shown);
			// v3.026.01 (Viorel 29.12): side by side the cards keep one size of letters; a long name ends in "…".
			if (!flow && nw > right - nx && nw > 0) ns = Math.max(sp(13), ns * (right - nx) / nw);
			text(c, true, ns, fitText(shown, right - nx, true, ns), nx, y, ink, Paint.Align.LEFT);
			y += sp(14) * 1.35f;
			text(c, false, sp(14), fitText(placeLine(list.get(idx)), right2 - x, false, sp(14)), x, y, dim, Paint.Align.LEFT);
			y += sp(14) * 1.35f;
			if (hasWhen()) {
				// the word "updated" goes first when the line is short of room: the day and the hour say it
				p.setTypeface(Fonts.reg(PlacesActivity.this));
				p.setTextSize(sp(13));
				String when = o.when;
				if (under && p.measureText(when) > right3 - x) when = when.substring(when.indexOf(' ') + 1);
				text(c, false, sp(13), fitText(when, right3 - x, false, sp(13)), x, y, dim, Paint.Align.LEFT);
			} else if (mode.equals("sort")) {
				text(c, false, sp(13), Tr.t("Screen ", "Ecranul ") + (idx + 1), x, y, dim, Paint.Align.LEFT);
			}
			if (o.warn.length() > 0) {
				// the whole width of the card, on the last line
				float fs = sp(11.5f), wy = h - px(14) - fs * 0.45f - loadH();
				float full = w - px(16) - x;
				p.setTypeface(Fonts.bold(PlacesActivity.this));
				p.setTextSize(fs);
				String t = fitText(o.warn, full - px(16), true, fs);
				float tw = p.measureText(t);
				int bg = o.level >= 3 ? warnR : o.level == 2 ? warnO : warnY;
				p.setColor(dark ? Glass.alpha(bg, 0.22f) : bg);
				c.drawRoundRect(new RectF(x, wy - fs * 1.05f, x + tw + px(16), wy + fs * 0.45f), px(9), px(9), p);
				text(c, true, fs, t, x + px(8), wy, dark ? mix(bg, 0xFFFFFFFF, 0.35f) : ink, Paint.Align.LEFT);
			}
			drawLoad(c, x, w, h);
		}

		private void drawLoad(Canvas c, float x, float w, float h) {
			String s = load();
			if (s == null) return;
			float base = h - px(16);
			Cities.City t = list.get(idx);
			String a = OffMaps.action(PlacesActivity.this, t);
			act.setEmpty();
			float room = w - x - px(16);
			if (a != null) {
				p.setTypeface(Fonts.bold(PlacesActivity.this));
				p.setTextSize(sp(13));
				float aw = p.measureText(a) + px(24);
				act.set(w - px(16) - aw, base - sp(13) - px(12), w, h);
				text(c, true, sp(13), a, w - px(16) - px(6), base, accent, Paint.Align.RIGHT);
				room -= aw + px(6);
			}
			text(c, true, sp(13), fitText(s, room, true, sp(13)), x, base, ink, Paint.Align.LEFT);
			OffMaps.Job j = OffMaps.job(t);
			if (j == null || j.done()) return;
			p.setColor(edge);
			c.drawRoundRect(new RectF(x, h - px(10), w - px(16), h - px(6)), px(2), px(2), p);
			p.setColor(accent);
			c.drawRoundRect(new RectF(x, h - px(10), x + (w - px(16) - x) * j.percent() / 100f, h - px(6)), px(2), px(2), p);
		}

		private void text(Canvas c, boolean bold, float size, String s, float x, float base, int color, Paint.Align a) {
			p.setTypeface(Fonts.of(PlacesActivity.this, bold));
			p.setTextSize(size);
			p.setColor(color);
			p.setTextAlign(a);
			c.drawText(s, x, base, p);
			p.setTextAlign(Paint.Align.LEFT);
		}

		private String fitText(String s, float max, boolean bold, float size) {
			p.setTypeface(Fonts.of(PlacesActivity.this, bold));
			p.setTextSize(size);
			if (max <= 0 || p.measureText(s) <= max) return s;
			int n = p.breakText(s, true, max - p.measureText("…"), null);
			return s.substring(0, Math.max(0, n)) + "…";
		}
	}

	// --- v2.270 (Viorel 30.11): a town's label (Acasă, Fermă or the user's own, up to 25 letters) ---------

	/** The label of town C, null when it has none. */
	private String labelOf(Cities.City c) {
		try {
			org.json.JSONObject o = new org.json.JSONObject(prefs.getString("townLabels", "{}"));
			String l = o.optString(c.key(), "");
			// v2.310: the first town follows the phone, so its point changes: the same town keeps its label.
			for (java.util.Iterator<String> it = o.keys(); l.length() == 0 && it.hasNext();) {
				String k = it.next();
				if (c.same(Cities.City.fromKey(k))) l = o.optString(k, "");
			}
			return l.length() > 0 ? l : null;
		} catch (Exception e) {
			return null;
		}
	}

	private void setLabel(Cities.City c, String l) {
		try {
			org.json.JSONObject o = new org.json.JSONObject(prefs.getString("townLabels", "{}"));
			List<String> same = new ArrayList<String>();
			for (java.util.Iterator<String> it = o.keys(); it.hasNext();) {
				String k = it.next();
				if (c.same(Cities.City.fromKey(k))) same.add(k);
			}
			for (String k : same) o.remove(k);
			if (l == null || l.trim().length() == 0) o.remove(c.key());
			else o.put(c.key(), l.trim());
			prefs.edit().putString("townLabels", o.toString()).apply();
		} catch (Exception e) {
			// keep the old labels
		}
	}

	// --- v3.027: the icon of a labelled town -------------------------------------------------------------
	static final String[] PICK = { "home", "parents", "work", "school", "cabin", "mountain", "sea", "garden", "heart", "flag" };
	static final String[][] SUGGEST = { { "acas", "home" }, { "părin", "parents" }, { "paren", "parents" }, { "mama", "parents" }, { "tata", "parents" }, { "serviciu", "work" }, { "birou", "work" }, { "job", "work" }, { "școal", "school" }, { "scoal", "school" }, { "vacan", "cabin" }, { "cabană", "cabin" }, { "cabana", "cabin" }, { "munte", "mountain" }, { "munți", "mountain" }, { "mare", "sea" }, { "litoral", "sea" }, { "grădin", "garden" }, { "gradin", "garden" }, { "inim", "heart" }, { "drag", "heart" }, { "favorit", "flag" } };

	private static String suggest(String l) {
		String s = l.trim().toLowerCase();
		for (String[] q : SUGGEST) if (s.contains(q[0])) return q[1];
		return null;
	}

	private String iconOf(Cities.City c, String lab) {
		try {
			org.json.JSONObject o = new org.json.JSONObject(prefs.getString("townIcons", "{}"));
			String i = o.optString(c.key(), "");
			if (i.length() > 0) return i;
		} catch (Exception e) {
			// the old icon
		}
		return labelIcon(lab);
	}

	private String picked;

	/** The icon of a label: a house for Home, a sprout for Farm, else a tag. */
	private static String labelIcon(String l) {
		String s = l.trim().toLowerCase();
		if (s.equals(Tr.t("Home", "Acasă").toLowerCase()) || s.equals("acasă") || s.equals("home")) return "home";
		if (s.equals(Tr.t("Farm", "Fermă").toLowerCase()) || s.equals("fermă") || s.equals("farm")) return "farm";
		return "tag";
	}

	/** The second line: with a label, the town's name and its place; else the place. */
	private String placeLine(Cities.City c) {
		return labelOf(c) != null ? c.name + " · " + place(c) : place(c);
	}

	/** A round icon with its name under it, for the editing bar (COL: the icon's colour). */
	private View footBtn(String icon, String name, final boolean on, int col, final Runnable r, final String why) {
		LinearLayout b = new LinearLayout(this);
		b.setOrientation(LinearLayout.VERTICAL);
		b.setGravity(Gravity.CENTER_HORIZONTAL);
		b.setPadding(px(12), px(2), px(12), px(2));
		IconView d = new IconView(icon, on ? col : dim);
		d.setBackground(round(page, px(22), edge));
		if (Build.VERSION.SDK_INT >= 21) d.setElevation(px(2));
		d.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(px(44), px(44));
		dl.bottomMargin = px(4);
		b.addView(d, dl);
		TextView t = text(name, 11.475f, on ? ink : dim, false);
		t.setGravity(Gravity.CENTER);
		t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		t.setSingleLine(true);
		b.addView(t, new LinearLayout.LayoutParams(-2, -2));
		b.setMinimumHeight(px(64));
		b.setClickable(true);
		b.setFocusable(true);
		b.setBackground(ripple());
		b.setContentDescription(name + (icon.equals("trash") && ticked.size() > 0 ? " (" + ticked.size() + ")" : "") + (on ? "" : ", " + Tr.t("unavailable", "indisponibil")));
		b.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (on) r.run();
				else if (why != null) toast(why);
			}
		});
		return b;
	}

	/** The label's window: a name of up to 25 letters, or Home / Farm; Remove takes it away. */
	private void askLabel(final int idx) {
		if (idx < 0 || idx >= list.size()) return;
		final Cities.City c = list.get(idx);
		final FrameLayout shade = new FrameLayout(this);
		shade.setBackgroundColor(0x66000000);
		shade.setClickable(true);
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setPadding(px(20), px(20), px(20), px(8));
		box.setBackground(round(page, px(24), edge));
		if (Build.VERSION.SDK_INT >= 21) box.setElevation(px(8));
		TextView h = text(Tr.t("Label for ", "Etichetă pentru ") + c.name, 18, ink, true);
		box.addView(h);
		final android.widget.EditText in = new android.widget.EditText(this);
		in.setSingleLine(true);
		in.setTextSize(18 * ts);
		in.setTextColor(ink);
		in.setHintTextColor(dim);
		in.setHint(Tr.t("Your label", "Eticheta ta"));
		in.setFilters(new android.text.InputFilter[] { new android.text.InputFilter.LengthFilter(25) });
		String old = labelOf(c);
		if (old != null) in.setText(old);
		in.setSelection(in.getText().length());
		LinearLayout row = new LinearLayout(this);
		row.setGravity(Gravity.BOTTOM);
		row.addView(in, new LinearLayout.LayoutParams(0, -2, 1));
		final TextView count = text(in.getText().length() + "/25", 13, dim, false);
		count.setPadding(px(8), 0, 0, px(12));
		row.addView(count);
		box.addView(row, lp(-1, -2, 12, 0));
		in.addTextChangedListener(new TextWatcher() {
			public void beforeTextChanged(CharSequence s, int a, int b2, int c2) {
			}

			public void onTextChanged(CharSequence s, int a, int b2, int c2) {
			}

			public void afterTextChanged(Editable e) {
				count.setText(e.length() + "/25");
			}
		});
		LinearLayout chips = new LinearLayout(this);
		final String[] sug = { Tr.t("Home", "Acasă"), Tr.t("Farm", "Fermă") };
		for (final String sg : sug) {
			LinearLayout ch = new LinearLayout(this);
			ch.setGravity(Gravity.CENTER_VERTICAL);
			ch.setPadding(px(12), 0, px(14), 0);
			ch.setBackground(round(cardC, px(22), edge));
			IconView ic = new IconView(labelIcon(sg), ink);
			ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
			ch.addView(ic, new LinearLayout.LayoutParams(px(20), px(20)));
			TextView tl = text(sg, 15, ink, false);
			tl.setPadding(px(6), 0, 0, 0);
			ch.addView(tl);
			ch.setClickable(true);
			ch.setContentDescription(sg);
			ch.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					in.setText(sg);
					in.setSelection(sg.length());
				}
			});
			LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, px(44));
			cl.rightMargin = px(8);
			chips.addView(ch, cl);
		}
		box.addView(chips, lp(-1, -2, 14, 6));
		// v3.027: the icon to choose
		box.addView(text(Tr.t("Icon", "Icon"), 14, dim, false), lp(-1, -2, 14, 2));
		final java.util.List<View> cells = new java.util.ArrayList<View>();
		picked = null;
		try {
			picked = new org.json.JSONObject(prefs.getString("townIcons", "{}")).optString(c.key(), null);
		} catch (Exception e) {
			picked = null;
		}
		if (picked == null && old != null) picked = suggest(old);
		final Runnable paint = new Runnable() {
			public void run() {
				for (int q = 0; q < cells.size(); q++) {
					boolean on = PICK[q].equals(picked);
					cells.get(q).setBackground(round(on ? Glass.alpha(accent, 0.18f) : cardC, px(24), on ? accent : edge));
					cells.get(q).setSelected(on);
				}
			}
		};
		final boolean sideways = getResources().getDisplayMetrics().widthPixels > getResources().getDisplayMetrics().heightPixels;
		final int perRow = sideways ? 10 : 5;
		for (int rr = 0; rr < 10 / perRow; rr++) {
			LinearLayout ir = new LinearLayout(this);
			for (int cc = 0; cc < perRow; cc++) {
				final int q = rr * perRow + cc;
				FrameLayout cell = new FrameLayout(this);
				IconView iv = new IconView(PICK[q], ink);
				iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
				cell.addView(iv, new FrameLayout.LayoutParams(-1, -1));
				cell.setClickable(true);
				cell.setContentDescription(PICK[q]);
				cell.setOnClickListener(new View.OnClickListener() {
					public void onClick(View v) {
						picked = PICK[q].equals(picked) ? null : PICK[q];
						paint.run();
					}
				});
				cells.add(cell);
				LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, px(48), 1);
				cl.leftMargin = cl.rightMargin = px(4);
				cl.topMargin = px(6);
				ir.addView(cell, cl);
			}
			box.addView(ir, lp(-1, -2, 0, 0));
		}
		paint.run();
		in.addTextChangedListener(new TextWatcher() {
			public void beforeTextChanged(CharSequence s, int a, int b2, int c2) {
			}

			public void onTextChanged(CharSequence s, int a, int b2, int c2) {
			}

			public void afterTextChanged(Editable e) {
				String sg2 = suggest(e.toString());
				if (sg2 != null) {
					picked = sg2;
					paint.run();
				}
			}
		});
		LinearLayout btns = new LinearLayout(this);
		final Runnable close = new Runnable() {
			public void run() {
				hideKeysOf(in);
				root.removeView(shade);
			}
		};
		TextView cancel = pillText(Tr.t("Cancel", "Anulare"), false), remove = pillText(Tr.t("Remove", "Elimină"), false), ok = pillText(Tr.t("Save", "Salvează"), false);
		cancel.setTextColor(dim);
		remove.setTextColor(dim);
		remove.setEnabled(old != null);
		remove.setAlpha(old != null ? 1f : 0.4f);
		cancel.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				close.run();
			}
		});
		remove.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				setLabel(c, null);
				Log.i(PlacesActivity.this, "LOC", "etichetă ștearsă: " + c.name);
				close.run();
				showList();
			}
		});
		ok.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				String l = in.getText().toString().trim();
				setLabel(c, l);
				try {
					org.json.JSONObject ic = new org.json.JSONObject(prefs.getString("townIcons", "{}"));
					if (picked != null && l.length() > 0) ic.put(c.key(), picked);
					else ic.remove(c.key());
					prefs.edit().putString("townIcons", ic.toString()).apply();
				} catch (Exception e) {
					// no icon
				}
				Log.i(PlacesActivity.this, "LOC", l.length() > 0 ? "etichetă: " + c.name + " = " + l : "etichetă ștearsă: " + c.name);
				close.run();
				showList();
			}
		});
		btns.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1));
		btns.addView(remove, new LinearLayout.LayoutParams(0, -2, 1));
		btns.addView(ok, new LinearLayout.LayoutParams(0, -2, 1));
		box.addView(btns, lp(-1, -2, 10, 0));
		shade.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				close.run();
			}
		});
		box.setClickable(true);
		android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
		boolean side = dm.widthPixels > dm.heightPixels;
		FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(side ? Math.min(dm.widthPixels - px(64), px(680)) : Math.min(dm.widthPixels, dm.heightPixels) - px(32), -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
		bl.topMargin = side ? px(8) : px(120);
		shade.addView(box, bl);
		root.addView(shade, new FrameLayout.LayoutParams(-1, -1));
		in.requestFocus();
		ui.postDelayed(new Runnable() {
			public void run() {
				InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
				if (im != null) im.showSoftInput(in, 0);
			}
		}, 150);
	}

	private void hideKeysOf(View v) {
		InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
		if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
	}

	/** "Călărași, România"; abroad the region and the country. */
	private String place(Cities.City c) {
		String country = new java.util.Locale("", c.country.toUpperCase()).getDisplayCountry(new java.util.Locale(Tr.lang().equals("us") ? "en" : Tr.lang()));
		if (c.us()) country = "USA";
		String co = c.county == null || c.county.equals(c.name) ? "" : c.county;
		return co.length() > 0 ? co + ", " + country : country;
	}

	// --- the map with the search at the bottom ---------------------------------------------------

	private MapView map;
	private View mapBottom;

	/** v2.152 (Viorel): the search box keeps its portrait width in landscape (centred at the bottom). */
	private FrameLayout.LayoutParams bottomLp() {
		android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
		int w = Math.min(dm.widthPixels, dm.heightPixels);
		boolean wide = dm.widthPixels > w + px(40);
		// v2.310: without internet the nearest locality's card stands at the left of it.
		boolean beside = wide && near != null && near.card.getVisibility() == View.VISIBLE;
		if (beside) return new FrameLayout.LayoutParams(Math.min(w, dm.widthPixels - px(330)), -2, Gravity.BOTTOM | Gravity.RIGHT);
		return new FrameLayout.LayoutParams(wide ? w : -1, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
	}

	@Override
	public void onConfigurationChanged(android.content.res.Configuration nc) {
		super.onConfigurationChanged(nc);
		orient = Log.turned(this, orient, nc.orientation, "localități: " + mode);
		// The screen turned: the list is laid out again, the map keeps its place and search.
		if ("map".equals(mode)) {
			if (mapBottom != null) mapBottom.setLayoutParams(bottomLp());
			placeNear();
		} else {
			int at = tour != null && tour.active() ? tour.step() : -1;
			if (at >= 0) tour.drop(); // the page is built again: the help goes on at the same step
			showList();
			if (at >= 0) help(at);
		}
	}

	// --- v2.354 (Viorel 26.12): the (?) button and the help of the page shown -----------------------------

	private Tour tour;
	private HelpButton helpBtn;

	/** The (?) at the bottom right of the page just built; hidden while the keyboard is open. */
	private Companion guestBot;

	private void helpButton() {
		if (guestBot == null) guestBot = Companion.guest(this, root, dark);
		else guestBot.reattach();
		helpBtn = HelpButton.add(this, root, dark, new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(PlacesActivity.this, "TUTORIAL", "butonul (?) pe localități: " + mode);
				help(0);
			}
		});
		final HelpButton b = helpBtn;
		b.setVisibility(keys() ? View.GONE : View.VISIBLE);
		b.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
			public void onGlobalLayout() {
				if (b.getParent() == null) {
					root.getViewTreeObserver().removeOnGlobalLayoutListener(this);
					return;
				}
				int v = keys() || tour != null && tour.active() ? View.GONE : View.VISIBLE;
				if (b.getVisibility() != v) b.setVisibility(v);
			}
		});
	}

	/** The keyboard is open. */
	private boolean keys() {
		if (Build.VERSION.SDK_INT >= 30) {
			android.view.WindowInsets in = root.getRootWindowInsets();
			return in != null && in.isVisible(android.view.WindowInsets.Type.ime());
		}
		android.graphics.Rect r = new android.graphics.Rect();
		root.getWindowVisibleDisplayFrame(r);
		return r.height() > 0 && r.height() < getResources().getDisplayMetrics().heightPixels * 0.75f;
	}

	private static Tour.Step step(String title, String text, String mark) {
		return new Tour.Step(title, "", text, mark, 0);
	}

	private List<Tour.Step> helpSteps() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		if (mode.equals("map")) {
			if (card.getVisibility() == View.VISIBLE) l.add(step(Tr.t("Add", "Adaugă"), Tr.t("The town chosen and its weather. Add puts it at the end of your list.", "Localitatea aleasă și vremea ei. Adaugă o pune la sfârșitul listei tale."), "card"));
			l.add(step(Tr.t("Search a town", "Caută o localitate"), Tr.t("Write the name; the button beside it narrows the search to one county or region. You can also tap a name on the map.",
					"Scrie numele; butonul de lângă el restrânge căutarea la un județ sau o regiune. Poți atinge și un nume de pe hartă."), "search"));
			l.add(step(Tr.t("Choose the country", "Alege țara"), Tr.t("On the search map, EU / US changes the continent; under it you choose the country (IT) or the state (TX). The map goes to the capital. Write the name in the app's language or in the local one; for 5 seconds you see how it is written there.",
					"Pe harta de căutare, EU / US schimbă continentul; sub el alegi țara (IT) sau statul (TX). Harta merge la capitală. Scrie numele în limba aplicației sau în cea locală; 5 secunde vezi cum se scrie acolo."), "land"));
			l.add(step(Tr.t("Map views", "Vederile hărții"), Tr.t("The Parcels, search and earthquake maps show your blue dot too; ⌖ centres the map on you, ≡ chooses Map or Satellite and a weather layer. With a layer on, the legend and ▶ work as on the weather map.",
					"Hărțile Parcele, căutare și cutremur arată și ele punctul tău albastru; ⌖ centrează harta pe tine, ≡ alege Hartă sau Satelit și un strat meteo. Cu un strat pornit, legenda și ▶ merg ca pe harta meteo."), "layers"));
		} else if (mode.equals("select")) {
			l.add(step(Tr.t("Select towns", "Selectează localități"), Tr.t("Tap a town to tick it; drag the mark at its right to move it.", "Atinge o localitate ca s-o bifezi; trage de semnul din dreapta ca s-o muți.") + " " + Tr.t("List order = screen order.", "Ordinea listei = ordinea ecranelor."), "rows"));
			l.add(step(Tr.t("Label", "Etichetă"), Tr.t("Tick one town to give it a label.", "Bifează o singură localitate ca să-i dai o etichetă."), "label"));
			l.add(step(Tr.t("Delete", "Șterge"), Tr.t("Tick the towns to delete.", "Bifează localitățile de șters.") + " " + Tr.t("The last town cannot be deleted.", "Ultima localitate nu se poate șterge."), "delete"));
		} else {
			l.add(step(Tr.t("Towns", "Localități"), Tr.t("A tap on a town shows its weather on the main screen.", "Atingerea unei localități îi arată vremea pe ecranul principal.") + " "
					+ Tr.t("List order = screen order.", "Ordinea listei = ordinea ecranelor."), "rows"));
			if (mode.equals("list")) {
				l.add(step(Tr.t("Search a town on the map", "Caută o localitate pe hartă"), Tr.t("The magnifier opens the map: there you find a town and add it to the list.", "Lupa deschide harta: acolo găsești o localitate și o adaugi în listă."), "search"));
				l.add(step(Tr.t("Edit the towns: move, label, delete", "Editează localitățile: mută, etichetă, șterge"), Tr.t("Tap a town to tick it; drag the mark at its right to move it.", "Atinge o localitate ca s-o bifezi; trage de semnul din dreapta ca s-o muți.") + " " + Tr.t("Hold a card and drag it to move it at once; hold it and lift your finger without dragging to select it. Done ends the selection.", "Ții apăsat pe o casetă și o tragi ca s-o muți direct; dacă ridici degetul fără să tragi, o selectezi. „Gata” încheie selecția.") + " " + Tr.t("List order = screen order.", "Ordinea listei = ordinea ecranelor."), "move"));
			}
		}
		return l;
	}

	/** Goes through the page shown, from step AT. */
	private void help(int at) {
		if (ask != null) return;
		hideKeys();
		if (mode.equals("map")) results.setVisibility(View.GONE);
		tour = new Tour(this, root, dark, helpSteps(), new Tour.Driver() {
			public void prepare(Tour.Step s, Runnable ready) {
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
	private EditText q;
	/** v2.260: the map's GPS dot, ⌖ and ≡. */
	private MapTools tools;
	private LinearLayout results, card;
	private Cities.City found;
	private Fetcher.Result foundData;
	private int searchSeq;

	private void showMap() {
		mode = "map";
		root.removeAllViews();
		map = new MapView(this);
		map.setNames(true);
		map.setDark(dark);
		map.setNight(dark);
		map.setKept(true); // v2.310: drawn from what is on the phone when there is no internet
		map.onDrawn = new Runnable() {
			public void run() {
				offline();
			}
		};
		map.setOnMoved(new MapView.Moved() {
			public void moved(double la, double lo) {
				if (map.isDrawn()) offline();
			}
		});
		Cities.City c = list.isEmpty() ? null : list.get(0);
		if (c != null) {
			map.center(c.lat, c.lon);
			map.setZoom(12); // v2.151 (Viorel): closer to the pin
		}
		map.setOnMapTap(new MapView.MapTap() {
			public void at(double la, double lo) {
				hideKeys();
				results.setVisibility(View.GONE);
				pickPoint(la, lo);
			}
		});
		// v2.162 (Viorel): a tap on a town's name picks that very town (no guessing from the point).
		map.setOnTownTap(new MapView.TownTap() {
			public void town(String cc, String name, String county, double la, double lo) {
				hideKeys();
				results.setVisibility(View.GONE);
				++searchSeq;
				Log.i(PlacesActivity.this, "LOC", "hartă: atins numele " + name);
				whole(new Cities.City(cc, county, name, Math.round(la * 10000) / 10000.0, Math.round(lo * 10000) / 10000.0, ""));
			}
		});
		root.addView(map, new FrameLayout.LayoutParams(-1, -1));
		View back = fab("back", Tr.t("Back", "Înapoi"), new Runnable() {
			public void run() {
				onBackPressed();
			}
		});
		FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(px(48), px(48), Gravity.TOP | Gravity.LEFT);
		bl.setMargins(px(16), px(12), 0, 0);
		root.addView(back, bl);
		// v2.260 (Viorel 30.11): as the weather map: the phone's blue dot, ⌖ (centre on me) and ≡ (the
		// view, Map or Satellite, and the weather layers), at the top right.
		if (tools != null) tools.stop();
		tools = new MapTools(this, root, map, dark, "placesMap", "LOC");
		tools.onStyle = new Runnable() {
			public void run() {
				mapStyle(map.style());
			}
		};
		FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(px(48), px(48), Gravity.TOP | Gravity.RIGHT);
		sl.setMargins(0, px(12), px(16), 0);
		map.attPad = px(84); // the (?) and the robot's button stand at the end of the map's source line
		root.addView(Tour.mark(tools.layersButton(px(12), px(16)), "layers"), sl);
		FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(px(48), px(48), Gravity.TOP | Gravity.RIGHT);
		ml.setMargins(0, px(12 + 56), px(16), 0);
		meFab = tools.meButton();
		root.addView(meFab, ml);
		// v2.310 (Viorel 24.12): under ⌖ the round EU / US button, then the country's (or the state's) two letters.
		landFabs();
		near = new NearPanel(this, map, cities, dark, ts);
		FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(px(116), px(116), Gravity.TOP | Gravity.LEFT);
		dl.setMargins(px(10), px(68), 0, 0);
		root.addView(near.dial, dl);
		offPill = text("", 15, ink, true);
		offPill.setGravity(Gravity.CENTER);
		offPill.setPadding(px(16), px(6), px(16), px(6));
		offPill.setBackground(round(Glass.alpha(page, 0.94f), px(22), edge));
		offPill.setVisibility(View.GONE);
		FrameLayout.LayoutParams ol = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
		ol.setMargins(px(72), px(12), px(72), 0);
		root.addView(offPill, ol);
		tools.onMe = new Runnable() {
			public void run() {
				near.at(tools.me());
				offline();
			}
		};
		// The search box at the bottom (reached with the thumb), the results and the place above it.
		LinearLayout bottom = new LinearLayout(this);
		bottom.setOrientation(LinearLayout.VERTICAL);
		bottom.setPadding(px(16), 0, px(16), px(HelpButton.ROOM)); // the (?) button stands under the search
		mapBottom = bottom;
		root.addView(bottom, bottomLp());
		// v2.310: for 5 seconds, how the name is written in the country's own language.
		nameNote = text("", 16, 0xFFFFFFFF, false);
		nameNote.setGravity(Gravity.CENTER);
		nameNote.setPadding(px(18), px(10), px(18), px(10));
		nameNote.setBackground(round(0xE6202A3A, px(22), 0));
		nameNote.setVisibility(View.GONE);
		if (Build.VERSION.SDK_INT >= 19) nameNote.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
		LinearLayout.LayoutParams nl = lp(-2, -2, 0, 10);
		nl.gravity = Gravity.CENTER_HORIZONTAL;
		bottom.addView(nameNote, nl);
		// v2.311: while the localities of the country chosen are coming.
		listPill = text("", 15, ink, true);
		listPill.setGravity(Gravity.CENTER);
		listPill.setPadding(px(18), px(10), px(18), px(10));
		listPill.setBackground(round(Glass.alpha(page, 0.97f), px(22), edge));
		listPill.setVisibility(View.GONE);
		if (Build.VERSION.SDK_INT >= 19) listPill.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
		LinearLayout.LayoutParams lpl = lp(-2, -2, 0, 10);
		lpl.gravity = Gravity.CENTER_HORIZONTAL;
		bottom.addView(listPill, lpl);
		results = new LinearLayout(this);
		results.setOrientation(LinearLayout.VERTICAL);
		results.setBackground(round(Glass.alpha(page, 0.97f), px(20), edge));
		results.setVisibility(View.GONE);
		// v2.200: the results scroll (a county's towns, the list of counties), at most about half the screen.
		ScrollView rs = new ScrollView(this) {
			@Override
			protected void onMeasure(int w, int h) {
				int max = Math.round(getResources().getDisplayMetrics().heightPixels * 0.45f);
				super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
			}
		};
		rs.setVerticalScrollBarEnabled(false);
		rs.addView(results);
		bottom.addView(rs, lp(-1, -2, 0, 10));
		card = new LinearLayout(this);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setBackground(round(Glass.alpha(page, 0.97f), px(22), edge));
		card.setPadding(px(18), px(16), px(18), px(12));
		card.setVisibility(View.GONE);
		bottom.addView(Tour.mark(card, "card"), lp(-1, -2, 0, 10));
		placeNear();
		tools.start(); // after the page is whole: a known position comes at once
		LinearLayout bar = new LinearLayout(this);
		bar.setGravity(Gravity.CENTER_VERTICAL);
		bar.setBackground(round(Glass.alpha(page, 0.94f), px(28), edge));
		bar.setPadding(px(14), 0, px(4), 0);
		bottom.addView(Tour.mark(bar, "search"), new LinearLayout.LayoutParams(-1, px(56)));
		helpButton();
		IconView si = new IconView("search", dim);
		bar.addView(si, new LinearLayout.LayoutParams(px(28), px(28)));
		q = new EditText(this);
		q.setHint(Tr.t("Search", "Căutare"));
		q.setHintTextColor(dim);
		q.setTextColor(ink);
		q.setTypeface(Fonts.reg(this));
		q.setBackground(null);
		q.setSingleLine(true);
		q.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
		q.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
		TextSize.size(q, 18, ts);
		q.setContentDescription(Tr.t("Search a town", "Caută o localitate"));
		bar.addView(q, new LinearLayout.LayoutParams(0, -1, 1));
		// v2.200 (Viorel): "Choose the county" moved here: the search within one county (or US state).
		countyChip = text("", 14, ink, true);
		countyChip.setGravity(Gravity.CENTER);
		countyChip.setSingleLine(true);
		countyChip.setPadding(px(12), 0, px(12), 0);
		countyChip.setBackground(round(Glass.alpha(page, 0.6f), px(18), edge));
		countyChip.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				hideKeys();
				card.setVisibility(View.GONE);
				if (listOpen == 2 && results.getVisibility() == View.VISIBLE) closeList();
				else if (land != null && !land.area.equals("ro")) showDivs();
				else showCounties();
			}
		});
		chipText();
		LinearLayout.LayoutParams cpl = new LinearLayout.LayoutParams(-2, px(38));
		cpl.rightMargin = px(4);
		bar.addView(countyChip, cpl);
		final View clear = iconBtn("x", Tr.t("Clear the search", "Șterge căutarea"), new Runnable() {
			public void run() {
				q.setText("");
				results.setVisibility(View.GONE);
			}
		});
		bar.addView(clear);
		q.setOnEditorActionListener(new TextView.OnEditorActionListener() {
			public boolean onEditorAction(TextView v, int id, KeyEvent e) {
				hideKeys();
				search(q.getText().toString(), true);
				return true;
			}
		});
		q.addTextChangedListener(new TextWatcher() {
			public void beforeTextChanged(CharSequence s, int a, int b2, int c2) {
			}

			public void onTextChanged(CharSequence s, int a, int b2, int c2) {
			}

			public void afterTextChanged(Editable e) {
				final String t = e.toString();
				final int seq = ++searchSeq;
				card.setVisibility(View.GONE);
				search(t, false);
				// Online after a short pause (OpenStreetMap asks for few requests).
				ui.postDelayed(new Runnable() {
					public void run() {
						if (seq == searchSeq) search(t, true);
					}
				}, 900);
			}
		});
		if (getIntent().getBooleanExtra("search", false) || list.isEmpty()) {
			q.requestFocus();
			ui.postDelayed(new Runnable() {
				public void run() {
					InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
					if (im != null) im.showSoftInput(q, 0);
				}
			}, 300);
		}
	}

	/** The towns matching TEXT: the app's own list at once, then OpenStreetMap (ONLINE). */
	private void search(final String text, boolean online) {
		final String t = text.trim();
		listOpen = 0;
		ring();
		if (chosen) {
			searchLand(t, online);
			return;
		}
		if (countyF != null) {
			// v2.200: only the towns of the county chosen (all of them while nothing is typed).
			List<Cities.City> in = (usHome() ? cities.usStates : cities.byCounty).get(countyF);
			List<Cities.City> got = new ArrayList<Cities.City>();
			String f0 = stem(Warnings.fold(t));
			if (in != null) for (Cities.City c : in) {
				if (c.lat == 0 && c.lon == 0) continue;
				if (f0.length() == 0 || Warnings.fold(c.name).startsWith(f0) || Warnings.fold(c.name).contains(" " + f0)) got.add(c);
			}
			showResults(got, null, 200);
			return;
		}
		if (t.length() < 2) {
			results.setVisibility(View.GONE);
			return;
		}
		final List<Cities.City> local = new ArrayList<Cities.City>();
		final String f = stem(Warnings.fold(t));
		List<List<Cities.City>> all = new ArrayList<List<Cities.City>>();
		all.addAll(cities.byCounty.values());
		all.addAll(cities.abroad.values());
		all.addAll(cities.usStates.values());
		List<Cities.City> mine = new ArrayList<Cities.City>();
		for (String k : prefs.getString("myCities", "").split("\n")) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null) mine.add(c);
		}
		all.add(mine);
		for (List<Cities.City> l : all)
			for (Cities.City c : l) {
				if (local.size() >= 6) break;
				if (c.lat == 0 && c.lon == 0) continue;
				if (Warnings.fold(c.name).startsWith(f) && !contains(local, c)) local.add(c);
			}
		showResults(local, null, 6);
		if (!online || t.length() < 3) return;
		final int seq = searchSeq;
		final String home = list.isEmpty() ? "ro" : list.get(0).country;
		new Thread(new Runnable() {
			public void run() {
				final List<Cities.City> got = new ArrayList<Cities.City>();
				final List<String> subs = new ArrayList<String>();
				try {
					String lang = Tr.lang().equals("us") ? "en" : Tr.lang();
					String base = "https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&namedetails=1&accept-language=" + lang + "&q=" + URLEncoder.encode(t, "UTF-8");
					// v2.151 (Viorel): in Europe, first the home country, then the rest of Europe, the US last.
					org.json.JSONArray a = new org.json.JSONArray();
					if (EUROPE.contains(home)) {
						org.json.JSONArray h = new org.json.JSONArray(get(base + "&limit=8&countrycodes=" + home));
						for (int k = 0; k < h.length(); k++) a.put(h.get(k));
						Thread.sleep(1000); // OpenStreetMap asks for at most one search a second
						if (seq != searchSeq) return;
					}
					org.json.JSONArray w = new org.json.JSONArray(get(base + "&limit=15"));
					for (int k = 0; k < w.length(); k++) a.put(w.get(k));
					for (int k = 0; k < a.length(); k++) {
						org.json.JSONObject o = a.getJSONObject(k);
						String cls = o.optString("addresstype", o.optString("type", ""));
						if (!isTown(cls)) continue;
						Cities.City c = fromOsm(o);
						// v2.152 (Viorel): other places only when their name starts like the one searched (v2.310: or their own name there).
						if (c != null && !Warnings.fold(c.name).startsWith(f) && !Warnings.fold(localName(o)).startsWith(f)) continue;
						if (c != null && !contains(got, c)) {
							got.add(c);
							subs.add(o.optString("display_name", ""));
						}
					}
					if (EUROPE.contains(home)) {
						// stable: home country, Europe, the US, the rest
						List<Integer> ord = new ArrayList<Integer>();
						for (int k = 0; k < got.size(); k++) ord.add(k);
						final List<Cities.City> g0 = new ArrayList<Cities.City>(got);
						java.util.Collections.sort(ord, new java.util.Comparator<Integer>() {
							public int compare(Integer x, Integer y) {
								int d = rank(g0.get(x).country, home) - rank(g0.get(y).country, home);
								return d != 0 ? d : x - y;
							}
						});
						List<String> s0 = new ArrayList<String>(subs);
						got.clear();
						subs.clear();
						for (int k : ord) {
							got.add(g0.get(k));
							subs.add(s0.get(k));
						}
					}
					Log.i(PlacesActivity.this, "LOC", "căutare „" + t + "”: " + got.size() + " locuri (OpenStreetMap)");
				} catch (Exception e) {
					Log.w(PlacesActivity.this, "LOC", "căutarea pe OpenStreetMap a eșuat: " + Fetcher.reason(e, false));
				}
				ui.post(new Runnable() {
					public void run() {
						if (seq != searchSeq || !"map".equals(mode)) return;
						List<Cities.City> l = new ArrayList<Cities.City>(local);
						for (Cities.City c : got) if (!contains(l, c)) l.add(c);
						showResults(l, null, 6);
					}
				});
			}
		}).start();
	}

	/**
	 * v2.152 (Viorel): how much of the searched name a place must start with: all of it under 6
	 * letters, else at least 6 letters and 60% of it ("bucuresti" -> "bucure").
	 */
	static String stem(String q) {
		if (q.length() < 6) return q;
		return q.substring(0, Math.max(6, (int) Math.ceil(q.length() * 0.6)));
	}

	/** The countries of Europe (ISO codes as OpenStreetMap gives them). */
	private static final java.util.Set<String> EUROPE = new java.util.HashSet<String>(java.util.Arrays.asList("ad", "al", "at", "ba", "be", "bg", "by", "ch",
			"cy", "cz", "de", "dk", "ee", "es", "fi", "fo", "fr", "gb", "gi", "gr", "hr", "hu", "ie", "im", "is", "it", "li", "lt", "lu", "lv", "mc", "md", "me",
			"mk", "mt", "nl", "no", "pl", "pt", "ro", "rs", "ru", "se", "si", "sk", "sm", "tr", "ua", "va", "xk"));

	/** 0 the home country, 1 Europe, 2 the US, 3 the rest. */
	private static int rank(String cc, String home) {
		return cc.equals(home) ? 0 : EUROPE.contains(cc) ? 1 : cc.equals("us") ? 2 : 3;
	}

	private static boolean contains(List<Cities.City> l, Cities.City c) {
		for (Cities.City o : l) if (o.same(c) || (Math.abs(o.lat - c.lat) < 0.01 && Math.abs(o.lon - c.lon) < 0.01)) return true;
		return false;
	}

	/** A place of OpenStreetMap as a town of the app: its country, its county (for the warnings). */
	private Cities.City fromOsm(org.json.JSONObject o) {
		org.json.JSONObject ad = o.optJSONObject("address");
		if (ad == null) return null;
		double la = Math.round(o.optDouble("lat", 0) * 10000) / 10000.0, lo = Math.round(o.optDouble("lon", 0) * 10000) / 10000.0;
		String cc = ad.optString("country_code", "ro").toLowerCase();
		String name = o.optString("name", "");
		if (name.length() == 0) name = ad.optString("village", ad.optString("town", ad.optString("city", "")));
		if (name.length() == 0) return null;
		String rawCounty = ad.optString("county", ad.optString("state", ""));
		String county;
		String match = "";
		if (cc.equals("ro")) {
			county = cities.county(rawCounty);
			if (county.length() == 0 || cities.byCounty.get(county) == null) {
				Cities.City n = cities.nearest(la, lo);
				county = n != null && n.country.equals("ro") ? n.county : county;
			}
			if (Warnings.fold(name).contains("bucuresti")) county = cities.county("București");
		} else if (cc.equals("us")) {
			String st = Cities.stateName(ad.optString("state", ""));
			county = st.length() > 0 ? st : ad.optString("state", "");
		} else {
			county = ad.optString("state", rawCounty);
			// v2.310: the town's own name last (Florența, Firenze), so the town is known again there.
			match = (ad.optString("state", "") + "/" + ad.optString("county", "") + "/" + localName(o)).replaceAll("/+", "/").replaceAll("^/|/$", "");
		}
		if (county.length() == 0) county = name;
		return new Cities.City(cc, county, name, la, lo, match);
	}

	/** v2.200: the county chosen for the search (null: everywhere), its button in the search bar. */
	private String countyF;
	private TextView countyChip;

	private boolean usHome() {
		return !list.isEmpty() && list.get(0).us();
	}

	// --- v2.310 (Viorel 24.12, before a trip to Italy): the search in one country of Europe or one US state ---

	private static Lands lands;
	/** The country or the state on the round button; CHOSEN: the user picked it, the search stays in it. */
	private Lands.Land land;
	private boolean chosen;
	private Lands.Div div;
	private View meFab;
	private TextView regionFab, landFab, offPill, nameNote, listPill;
	/** The list open over the search: 0 none, 1 the countries (or states), 2 the divisions. */
	private int listOpen;
	private NearPanel near;

	private Lands lands() {
		if (lands == null) try {
			lands = new Lands(readAll(getAssets().open("lands.txt")), readAll(getAssets().open("regions.txt")));
		} catch (Exception e) {
			lands = new Lands("", "");
		}
		return lands;
	}

	private Locale tongue() {
		return new Locale(Tr.lang().equals("us") ? "en" : Tr.lang());
	}

	/** "Italia", "Texas" in the app's language. */
	private String landName(Lands.Land l) {
		if (l.us()) return l.area.equals("us-DC") ? "Washington, D.C." : Cities.stateName(l.area.substring(3));
		return new Locale("", l.area.toUpperCase()).getDisplayCountry(tongue());
	}

	/** The capital in the app's language: the phone's own names of the time zones have it. */
	private String capital(Lands.Land l) {
		if (Tr.ro()) return l.ro;
		if (Tr.english() || l.tz.length() == 0 || Build.VERSION.SDK_INT < 24) return l.en;
		String n = android.icu.text.TimeZoneNames.getInstance(tongue()).getExemplarLocationName(l.tz);
		return n == null || n.length() == 0 ? l.en : n;
	}

	private TextView roundText(String what, final Runnable r) {
		TextView v = text("", 16, ink, true);
		v.setTextSize(16); // two letters in a round button of a fixed size
		v.setGravity(Gravity.CENTER);
		v.setIncludeFontPadding(false);
		v.setContentDescription(what);
		if (Build.VERSION.SDK_INT >= 21) v.setElevation(px(4));
		v.setOnClickListener(new View.OnClickListener() {
			public void onClick(View x) {
				r.run();
			}
		});
		return v;
	}

	private void landFabs() {
		chosen = false;
		countyF = null;
		div = null;
		Cities.City c = list.isEmpty() ? null : list.get(0);
		land = c == null ? lands().get("ro") : c.us() ? lands().get("us-" + Cities.stateCode(c.county)) : lands().get(c.country);
		if (land == null) land = lands().get(c != null && c.us() ? "us-DC" : "ro");
		regionFab = roundText("", new Runnable() {
			public void run() {
				hideKeys();
				if (land == null) return;
				Lands.Land to = lands().get(prefs.getString(land.us() ? "landEu" : "landUs", land.us() ? "ro" : "us-DC"));
				if (to != null) setLand(to);
			}
		});
		landFab = roundText("", new Runnable() {
			public void run() {
				hintOff(true);
				hideKeys();
				card.setVisibility(View.GONE);
				if (listOpen == 1 && results.getVisibility() == View.VISIBLE) closeList();
				else showLands();
			}
		});
		FrameLayout.LayoutParams a = new FrameLayout.LayoutParams(px(48), px(48), Gravity.TOP | Gravity.RIGHT);
		a.setMargins(0, px(12 + 2 * 56), px(16), 0);
		root.addView(regionFab, a);
		FrameLayout.LayoutParams b = new FrameLayout.LayoutParams(px(48), px(48), Gravity.TOP | Gravity.RIGHT);
		b.setMargins(0, px(12 + 3 * 56), px(16), 0);
		root.addView(Tour.mark(landFab, "land"), b);
		ring();
		landHint();
		// In landscape with the keyboard open only ≡ stays, so the results have room.
		final FrameLayout r = root;
		if (lowWatch != null) r.removeOnLayoutChangeListener(lowWatch);
		lowWatch = new View.OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int r2, int b2, int ol, int ot, int or, int ob) {
				if (!"map".equals(mode) || regionFab == null) return;
				final boolean up = b2 - t < getResources().getDisplayMetrics().heightPixels * 0.72f;
				if (up != keysUp) ui.post(new Runnable() {
					public void run() {
						compact(up);
					}
				});
				final int vis = b2 - t < px(300) ? View.GONE : View.VISIBLE;
				if (regionFab.getVisibility() == vis) return;
				ui.post(new Runnable() {
					public void run() {
						meFab.setVisibility(vis);
						regionFab.setVisibility(vis);
						landFab.setVisibility(vis);
						offline();
					}
				});
			}
		};
		r.addOnLayoutChangeListener(lowWatch);
	}

	private View.OnLayoutChangeListener lowWatch;

	// --- v2.320 (Viorel 24.12): the country button teaches itself ------------------------------------------

	private android.animation.ObjectAnimator hintPulse;
	private TextView hintBubble;
	private boolean hintRan;
	private final Runnable hintShow = new Runnable() {
		public void run() {
			if (hintBubble != null && landFab != null) hintBubble.setVisibility(View.VISIBLE);
		}
	}, hintHide = new Runnable() {
		public void run() {
			hintOff(false);
		}
	};

	/**
	 * The round country button pulses for 10 seconds, and after 5 seconds a bubble "Choose the country
	 * here" shows for 5 seconds, so that a new user sees that the country is changed there. Until the
	 * button is used once (or the phone asks for no animations: then only the bubble).
	 */
	private void landHint() {
		if (hintRan || prefs.getBoolean("landHintDone", false) || landFab == null) return;
		hintRan = true;
		hintBubble = text(Tr.t("Choose the country here", "Selectează țara de aici"), 15, 0xFFFFFFFF, true);
		hintBubble.setPadding(px(14), px(10), px(14), px(10));
		hintBubble.setBackground(round(accent, px(16), 0));
		hintBubble.setVisibility(View.GONE);
		FrameLayout.LayoutParams a = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
		a.setMargins(0, px(12 + 3 * 56 + 2), px(16 + 48 + 10), 0);
		root.addView(hintBubble, a);
		if (!Motion.off(this)) {
			hintPulse = android.animation.ObjectAnimator.ofPropertyValuesHolder(landFab, android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, 1.25f, 1f),
					android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, 1.25f, 1f));
			hintPulse.setDuration(1000);
			hintPulse.setRepeatCount(9);
			hintPulse.start();
		}
		ui.postDelayed(hintShow, 5000);
		ui.postDelayed(hintHide, 10000);
	}

	/** The hint goes (at its end, or when the button is used: DONE, then it does not come again). */
	private void hintOff(boolean done) {
		ui.removeCallbacks(hintShow);
		ui.removeCallbacks(hintHide);
		if (hintPulse != null) {
			hintPulse.cancel();
			hintPulse = null;
		}
		if (landFab != null) {
			landFab.setScaleX(1f);
			landFab.setScaleY(1f);
		}
		if (hintBubble != null) hintBubble.setVisibility(View.GONE);
		if (done) prefs.edit().putBoolean("landHintDone", true).apply();
	}

	/** The two round buttons as they are now; a ring in the theme's colour while the list of countries is open. */
	private void ring() {
		if (regionFab == null || land == null) return;
		boolean us = land.us(), open = listOpen == 1;
		regionFab.setText(us ? "US" : "EU");
		regionFab.setContentDescription(us ? new Locale("", "US").getDisplayCountry(tongue()) : Tr.t("Europe", "Europa"));
		landFab.setText(land.code());
		landFab.setContentDescription((us ? Tr.t("Choose the state", "Alegeți statul") : Tr.t("Choose the country", "Alegeți țara")) + ", " + landName(land));
		regionFab.setBackground(round(Glass.alpha(page, 0.9f), px(24), edge));
		GradientDrawable d = round(Glass.alpha(page, open ? 1f : 0.9f), px(24), edge);
		if (open) d.setStroke(px(3), accent);
		landFab.setBackground(d);
	}

	private void closeList() {
		listOpen = 0;
		results.setVisibility(View.GONE);
		ring();
		offline();
	}

	/** The country or state L: the map goes to its capital, the search stays in it. */
	private void setLand(Lands.Land l) {
		hintOff(true);
		land = l;
		chosen = true;
		div = null;
		countyF = null;
		prefs.edit().putString(l.us() ? "landUs" : "landEu", l.area).apply();
		job = null;
		card.setVisibility(View.GONE);
		nameNote.setVisibility(View.GONE);
		q.setText("");
		++searchSeq;
		closeList();
		chipText();
		map.setMark(l.lat, l.lon);
		map.setMarkName(capital(l));
		map.setZoom(12);
		map.center(l.lat, l.lon);
		Log.i(this, "LOC", "căutare în țara: " + l.area + ", harta la " + l.en);
		fetchList(l);
	}

	private void chipText() {
		boolean ro = land == null || land.area.equals("ro");
		boolean none = !ro && lands().divs(land.area).isEmpty();
		countyChip.setVisibility(none ? View.GONE : View.VISIBLE);
		String kind = Lands.kind(land), n = ro ? countyF : div == null ? null : div.name;
		countyChip.setMaxWidth(px(170));
		countyChip.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
		countyChip.setText((n == null ? kind : n) + " ▾");
		countyChip.setContentDescription(ro ? Tr.t("Choose the county", "Alegeți județul") : kind + (n == null ? "" : ", " + n));
	}

	/** One line of a list over the search; ON: the one chosen now. */
	private void line(String n, boolean on, final Runnable r) {
		if (results.getChildCount() > 0) {
			View l = new View(this);
			l.setBackgroundColor(edge);
			results.addView(l, new LinearLayout.LayoutParams(-1, Math.max(1, px(1))));
		}
		TextView it = text((on ? "✓  " : "") + n, 17, on ? Theme.accent(dark) : ink, true);
		it.setGravity(Gravity.CENTER_VERTICAL);
		it.setPadding(px(18), px(6), px(16), px(6));
		it.setMinHeight(px(50));
		it.setBackground(ripple());
		it.setSelected(on);
		it.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				r.run();
			}
		});
		results.addView(it, new LinearLayout.LayoutParams(-1, -2));
	}

	/** The list comes up scrolled to its line ON. */
	private void listShown(int which, final int on) {
		++searchSeq; // a search that waits does not close the list
		listOpen = which;
		ring();
		nameNote.setVisibility(View.GONE);
		results.setVisibility(View.VISIBLE);
		offline();
		results.post(new Runnable() {
			public void run() {
				View v = results.getChildAt(on * 2);
				if (v != null) ((ScrollView) results.getParent()).scrollTo(0, Math.max(0, v.getTop() - px(50)));
			}
		});
	}

	/** The countries of Europe, or the US states, in the app's language. */
	private void showLands() {
		results.removeAllViews();
		final List<Lands.Land> l = lands().list(land != null && land.us());
		final java.text.Collator co = java.text.Collator.getInstance(tongue());
		java.util.Collections.sort(l, new java.util.Comparator<Lands.Land>() {
			public int compare(Lands.Land a, Lands.Land b) {
				return co.compare(landName(a), landName(b));
			}
		});
		int on = 0;
		for (final Lands.Land x : l) {
			if (x == land) on = l.indexOf(x);
			line(landName(x), x == land, new Runnable() {
				public void run() {
					setLand(x);
				}
			});
		}
		listShown(1, on);
	}

	/** The country's divisions (regions, provinces, counties); one of them narrows the search. */
	private void showDivs() {
		results.removeAllViews();
		List<Lands.Div> l = lands().divs(land.area);
		line(Tr.t("All", "Toate"), div == null, new Runnable() {
			public void run() {
				pickDiv(null);
			}
		});
		int on = 0;
		for (final Lands.Div d : l) {
			if (d == div) on = l.indexOf(d) + 1;
			line(d.name, d == div, new Runnable() {
				public void run() {
					pickDiv(d);
				}
			});
		}
		listShown(2, on);
	}

	private void pickDiv(Lands.Div d) {
		div = d;
		chosen = true;
		closeList();
		chipText();
		Log.i(this, "LOC", "căutare în: " + (d == null ? "toată țara " + land.area : d.name));
		if (d != null) {
			// The whole division on the screen.
			double span = Math.max(d.e - d.w, (d.n - d.s) * 1.4);
			map.setMark(Double.NaN, Double.NaN);
			// v2.311: never farther than where the names are written.
			map.setZoom(Math.max(8.05, Math.min(12, Math.log(360 / Math.max(0.05, span)) / Math.log(2) + 1)));
			map.center((d.s + d.n) / 2, (d.w + d.e) / 2);
		}
		++searchSeq;
		if (d != null) fetchShape(land, d);
		if (d != null || q.getText().toString().trim().length() >= 2) search(q.getText().toString(), true);
	}

	private static boolean isTown(String cls) {
		return cls.equals("city") || cls.equals("town") || cls.equals("village") || cls.equals("hamlet") || cls.equals("municipality") || cls.equals("suburb")
				|| cls.equals("administrative") || cls.equals("locality") || cls.equals("neighbourhood") || cls.equals("quarter");
	}

	/** The place's name in the language of its country ("Firenze"). */
	private String localName(org.json.JSONObject o) {
		org.json.JSONObject nd = o.optJSONObject("namedetails"), ad = o.optJSONObject("address");
		if (nd == null) return "";
		Lands.Land l = ad == null ? null : lands().get(ad.optString("country_code", ""));
		String n = l == null || l.lang.length() == 0 ? "" : nd.optString("name:" + l.lang, "");
		return (n.length() > 0 ? n : nd.optString("name", "")).replace("/", "-").trim();
	}

	/** v2.310: the search in the country (and division) chosen: the lists on the phone at once, then OpenStreetMap. */
	private void searchLand(final String t, boolean online) {
		if (land.area.equals("ro") && countyF != null) {
			List<Cities.City> got = new ArrayList<Cities.City>(), in = cities.byCounty.get(countyF);
			String f0 = stem(Warnings.fold(t));
			if (in != null) for (Cities.City c : in)
				if ((c.lat != 0 || c.lon != 0) && (Warnings.fold(c.name).startsWith(f0) || Warnings.fold(c.name).contains(" " + f0))) got.add(c);
			showResults(got, null, 200);
			return;
		}
		final Lands.Land in = land;
		final Lands.Div part = div;
		if (t.length() < 2) {
			// v2.311: a region, province or state chosen lists its localities, the big ones first.
			if (part != null) showResults(inDivision(in, part), null, 150);
			else {
				results.setVisibility(View.GONE);
				offline();
			}
			return;
		}
		final String f = stem(Warnings.fold(t));
		final List<Cities.City> local = new ArrayList<Cities.City>(), far = new ArrayList<Cities.City>();
		for (Cities.City c : onPhone(in)) {
			if (!Warnings.fold(c.name).startsWith(f) && !Warnings.fold(c.match).startsWith(f)) continue;
			List<Cities.City> to = part == null || inPart(part, c.lat, c.lon) ? local : far;
			if (to.size() < 12 && !contains(to, c)) to.add(c);
		}
		showResults(local, null, 12);
		if (local.isEmpty() && t.length() >= 3 && !online && part == null) elsewhere(t, searchSeq, false);
		if (!online || t.length() < 3) return;
		final int seq = searchSeq;
		new Thread(new Runnable() {
			public void run() {
				final List<Cities.City> got = new ArrayList<Cities.City>(), other = new ArrayList<Cities.City>();
				String note = null;
				boolean answered = false;
				try {
					String lang = Tr.lang().equals("us") ? "en" : Tr.lang();
					String u = "https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&namedetails=1&limit=20&accept-language=" + lang + "&countrycodes=" + in.country()
							+ "&q=" + URLEncoder.encode(in.us() && !in.area.equals("us-DC") ? t + ", " + Cities.stateName(in.area.substring(3)) : t, "UTF-8");
					// First inside the division; nothing there: the whole country, shown as elsewhere.
					for (int go = part == null ? 1 : 0; go < 2 && got.isEmpty(); go++) {
						if (go == 1 && part != null) Thread.sleep(1100); // at most one search a second
						if (seq != searchSeq) return;
						org.json.JSONArray a = new org.json.JSONArray(get(go == 0 ? u + "&bounded=1&viewbox=" + part.w + "," + part.n + "," + part.e + "," + part.s : u));
						answered = true;
						for (int k = 0; k < a.length(); k++) {
							org.json.JSONObject o = a.getJSONObject(k);
							if (!isTown(o.optString("addresstype", o.optString("type", "")))) continue;
							Cities.City c = fromOsm(o);
							String own = localName(o);
							if (c == null || !Warnings.fold(c.name).startsWith(f) && !Warnings.fold(own).startsWith(f)) continue;
							List<Cities.City> to = part == null || inPart(part, c.lat, c.lon) ? got : other;
							if (contains(to, c)) continue;
							if (to.isEmpty() && got.isEmpty() && own.length() > 0 && !in.lang.equals(lang) && !own.equalsIgnoreCase(c.name)) note = own;
							to.add(c);
						}
					}
					Log.i(PlacesActivity.this, "LOC", "căutare „" + t + "” în " + in.area + (part == null ? "" : ", " + part.name) + ": " + got.size() + " locuri"
							+ (other.isEmpty() ? "" : ", " + other.size() + " în altă parte") + " (OpenStreetMap)");
				} catch (Exception e) {
					Log.w(PlacesActivity.this, "LOC", "căutarea pe OpenStreetMap a eșuat: " + Fetcher.reason(e, false));
				}
				final String say = note;
				final boolean heard = answered;
				ui.post(new Runnable() {
					public void run() {
						if (seq != searchSeq || !"map".equals(mode)) return;
						// OpenStreetMap's come first: they have the region and the app's language.
						List<Cities.City> l = join(got, local);
						if (!l.isEmpty()) {
							showResults(l, say, 12);
							return;
						}
						List<Cities.City> away = join(other, far);
						if (!away.isEmpty() && part != null) {
							showResults(away, say, 12);
							head(Tr.t("Not in %s. Found elsewhere:", "Nu e în %s. E în altă parte:").replace("%s", part.name));
							return;
						}
						List<Cities.City> like = likes(in, t);
						if (like.isEmpty() && part == null) elsewhere(t, seq, true);
						showResults(like, null, 3);
						if (!like.isEmpty()) head(Tr.t("Did you mean:", "Poate cauți:"));
						head(heard ? Tr.t("No locality with this name", "Nicio localitate cu acest nume") : Tr.t("The online search did not answer", "Căutarea online nu a răspuns"));
					}
				});
			}
		}).start();
	}

	// --- v2.320 (Viorel 24.12): a name that is not in the country chosen ---------------------------------

	private String hopped = "";

	/**
	 * Nothing with this name in the country chosen: a country or region typed ("Italia", "Toscana"), or
	 * a locality of another country ("Firenze", online also "Florența"). One country holds it: the
	 * search goes there by itself and says so; several (Roma): all are listed with their country.
	 */
	private void elsewhere(final String t, final int seq, final boolean online) {
		final String f = stem(Warnings.fold(t));
		if (f.length() < 3 || (f + "|" + land.area).equals(hopped)) return;
		// A country or a state named: the search goes there.
		List<Lands.Land> all = new ArrayList<Lands.Land>(lands().list(false));
		all.addAll(lands().list(true));
		for (Lands.Land l : all) {
			if (l == land) continue;
			if (Warnings.fold(landName(l)).startsWith(f)) {
				hop(l, null, "", t);
				return;
			}
		}
		for (Lands.Land l : all) for (Lands.Div d : lands().divs(l.area)) {
			if (Warnings.fold(d.name).startsWith(f) && d.name.length() <= t.length() + 6) {
				if (l == land) pickDiv(d);
				else hop(l, d, "", t);
				return;
			}
		}
		final Lands.Land from = land;
		new Thread(new Runnable() {
			public void run() {
				final List<Cities.City> got = new ArrayList<Cities.City>();
				for (java.util.Map.Entry<String, ro.meteoalarm.android.core.Villages> e : Places.lists(PlacesActivity.this).entrySet()) scan(e.getValue(), from, f, got);
				scan(Places.villages(PlacesActivity.this), from, f, got);
				if (got.isEmpty() && online) {
					try {
						String lang = Tr.lang().equals("us") ? "en" : Tr.lang();
						org.json.JSONArray a = new org.json.JSONArray(get("https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&namedetails=1&limit=15&accept-language=" + lang
								+ "&q=" + URLEncoder.encode(t, "UTF-8")));
						for (int k = 0; k < a.length(); k++) {
							org.json.JSONObject o = a.getJSONObject(k);
							if (!isTown(o.optString("addresstype", o.optString("type", "")))) continue;
							Cities.City c = fromOsm(o);
							if (c == null || c.country.equals(from.country()) && !from.us() || !zoneOk(c)) continue;
							if (!contains(got, c)) got.add(c);
						}
					} catch (Exception e) {
						Log.w(PlacesActivity.this, "LOC", "căutarea în alte țări a eșuat: " + Fetcher.reason(e, false));
					}
				}
				final List<Cities.City> found = got;
				ui.post(new Runnable() {
					public void run() {
						if (seq != searchSeq || !"map".equals(mode) || found.isEmpty()) return;
						java.util.Set<String> countries = new java.util.LinkedHashSet<String>();
						for (Cities.City c : found) countries.add(c.us() ? "us-" + Cities.stateCode(c.county) : c.country);
						Log.i(PlacesActivity.this, "LOC", "„" + t + "” nu e în " + from.area + ": " + found.size() + " locuri în " + countries);
						if (countries.size() == 1) {
							Lands.Land to = lands().get(countries.iterator().next());
							if (to != null) {
								hop(to, null, found.get(0).name, t);
								return;
							}
						}
						showResults(found, null, 12);
						head(Tr.t("Not in %s. The name exists in several countries:", "Nu e în %s. Numele există în mai multe țări:").replace("%s", landName(from)));
					}
				});
			}
		}, "search-elsewhere").start();
	}

	/** The localities of V that start with F, outside the country FROM: at most 12 in OUT. */
	private void scan(ro.meteoalarm.android.core.Villages v, Lands.Land from, String f, List<Cities.City> out) {
		if (v == null || out.size() >= 12) return;
		for (int r = 0; r < 4; r++) for (int i = 0; i < v.size && out.size() < 12; i++) {
			if (v.rank(i) != r) continue;
			String c = v.county(i);
			if (from.us() ? false : v.country.equals(from.country())) return;
			if (!Warnings.fold(v.name(i)).startsWith(f)) continue;
			Cities.City x = new Cities.City(v.country, c, v.name(i), Math.round(v.lat(i) * 10000) / 10000.0, Math.round(v.lon(i) * 10000) / 10000.0, v.alt(i));
			if (!contains(out, x)) out.add(x);
		}
	}

	/** The search goes to TO (its division D) by itself, with TYPED kept (when a name was found: NAME, the local one), and says so. */
	private void hop(Lands.Land to, Lands.Div d, String name, String typed) {
		hopped = stem(Warnings.fold(typed)) + "|" + to.area;
		boolean place = name.length() > 0;
		setLand(to);
		if (d != null) pickDiv(d);
		if (place) q.setText(typed);
		sayHop(to, d, place ? name : "");
		Log.i(this, "LOC", "căutarea a trecut singură la " + to.area + (d != null ? ", " + d.name : "") + " pentru „" + typed + "”");
	}

	private void sayHop(Lands.Land to, Lands.Div d, String own) {
		String s = Tr.t("Country changed to %s", "Țara a fost schimbată în %s").replace("%s", landName(to) + (d != null ? ", " + d.name : ""));
		if (own.length() > 0) s += "\n" + Tr.t("The local name: ", "Numele local: ") + own;
		nameNote.setText(s);
		nameNote.setVisibility(View.VISIBLE);
		ui.removeCallbacks(noteOff);
		ui.postDelayed(noteOff, 5000);
	}

	/** FIRST, then those of MORE that are not the same place. */
	private List<Cities.City> join(List<Cities.City> first, List<Cities.City> more) {
		List<Cities.City> l = new ArrayList<Cities.City>(first);
		for (Cities.City c : more) {
			boolean dup = contains(l, c);
			for (Cities.City o : first)
				dup |= CompassPanel.km(o.lat, o.lon, c.lat, c.lon) < 6 && (Warnings.fold(o.name).equals(Warnings.fold(c.name))
						|| Warnings.fold(o.match).endsWith("/" + Warnings.fold(c.name)) || c.match.length() > 0 && Warnings.fold(o.match).endsWith("/" + Warnings.fold(c.match)));
			if (!dup) l.add(c);
		}
		return l;
	}

	/** A grey row above the results (the last added is on top). */
	private void head(String s) {
		TextView v = text(s, 14.5f, dim, true);
		v.setPadding(px(18), px(12), px(16), px(8));
		results.addView(v, 0, new LinearLayout.LayoutParams(-1, -2));
		results.setVisibility(View.VISIBLE);
	}

	/**
	 * The localities of the country (or US state) L on the phone, the big ones first; each one's
	 * match is its name in its own country, when that is another one.
	 */
	private List<Cities.City> onPhone(Lands.Land l) {
		// Kept while the same lists are there: a whole country has many thousand localities.
		if (l == phoneLand && phoneVersion == Places.version) return phone;
		Places.lists(this);
		phoneLand = l;
		phoneVersion = Places.version;
		return phone = read(l);
	}

	private Lands.Land phoneLand;
	private int phoneVersion;
	private List<Cities.City> phone;

	private List<Cities.City> read(Lands.Land l) {
		List<Cities.City> out = new ArrayList<Cities.City>();
		List<List<Cities.City>> own = new ArrayList<List<Cities.City>>();
		if (l.us()) own.addAll(cities.usStates.values());
		else if (l.area.equals("ro")) own.addAll(cities.byCounty.values());
		else own.addAll(cities.abroad.values());
		String st = l.us() ? Cities.stateName(l.area.substring(3)) : "";
		ro.meteoalarm.android.core.Villages v = l.area.equals("ro") ? Places.villages(this) : Places.lists(this).get(l.area);
		for (List<Cities.City> x : own) for (Cities.City c : x)
			if ((c.lat != 0 || c.lon != 0) && c.country.equals(l.country()) && (!l.us() || c.county.equals(st))) out.add(c);
		if (v != null) for (int r = 0; r < 4; r++) for (int i = 0; i < v.size; i++)
			if (v.rank(i) == r) out.add(new Cities.City(l.country(), v.county(i), v.name(i), Math.round(v.lat(i) * 10000) / 10000.0, Math.round(v.lon(i) * 10000) / 10000.0, v.alt(i)));
		ro.meteoalarm.android.core.Villages more = l.area.equals("ro") ? Places.lists(this).get("ro") : null;
		if (more != null) for (int i = 0; i < more.size; i++) out.add(new Cities.City("ro", more.county(i), more.name(i), Math.round(more.lat(i) * 10000) / 10000.0, Math.round(more.lon(i) * 10000) / 10000.0, ""));
		return out;
	}

	private List<Cities.City> inDivision(Lands.Land l, Lands.Div d) {
		List<Cities.City> out = new ArrayList<Cities.City>();
		java.util.Set<String> seen = new java.util.HashSet<String>();
		for (Cities.City c : onPhone(l))
			if (inPart(d, c.lat, c.lon) && seen.add(Warnings.fold(c.name))) {
				out.add(c);
				if (out.size() >= 150) break;
			}
		return out;
	}

	/** The names on the phone close to what was typed (a letter or two apart), the closest first. */
	private List<Cities.City> likes(Lands.Land l, String typed) {
		String f = Warnings.fold(typed);
		int most = f.length() >= 6 ? 2 : f.length() >= 4 ? 1 : 0;
		List<List<Cities.City>> by = new ArrayList<List<Cities.City>>();
		for (int i = 0; i <= most; i++) by.add(new ArrayList<Cities.City>());
		if (most > 0) for (Cities.City c : onPhone(l)) {
			if (Math.abs(c.name.length() - f.length()) > most && c.match.length() == 0) continue;
			int d = apart(f, Warnings.fold(c.name), most);
			if (c.match.length() > 0 && c.match.indexOf('/') < 0) d = Math.min(d, apart(f, Warnings.fold(c.match), most));
			if (d <= most && !contains(by.get(d), c)) by.get(d).add(c);
		}
		List<Cities.City> out = new ArrayList<Cities.City>();
		for (List<Cities.City> x : by) for (Cities.City c : x) if (out.size() < 3 && !contains(out, c)) out.add(c);
		return out;
	}

	/** How many letters to add, take out or change to get from A to B; more than MOST counts as MOST + 1. */
	static int apart(String a, String b, int most) {
		if (Math.abs(a.length() - b.length()) > most) return most + 1;
		int[] was = new int[b.length() + 1], now = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) was[j] = j;
		for (int i = 1; i <= a.length(); i++) {
			now[0] = i;
			int low = i;
			for (int j = 1; j <= b.length(); j++) {
				now[j] = Math.min(Math.min(was[j] + 1, now[j - 1] + 1), was[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
				low = Math.min(low, now[j]);
			}
			if (low > most) return most + 1;
			int[] x = was;
			was = now;
			now = x;
		}
		return Math.min(was[b.length()], most + 1);
	}

	// --- v2.311: the list of the country chosen, and the division's boundary -------------------------

	private ro.meteoalarm.android.core.Area shape;
	private Lands.Div shapeOf;

	/** Inside the division D: by its boundary when it came, else by its box. */
	private boolean inPart(Lands.Div d, double lat, double lon) {
		if (!d.holds(lat, lon)) return false;
		ro.meteoalarm.android.core.Area a = shapeOf == d ? shape : null;
		return a == null || a.holds(lat, lon, 0);
	}

	private void fetchShape(final Lands.Land l, final Lands.Div d) {
		if (shapeOf == d || !NetJob.online(this)) return;
		new Thread(new Runnable() {
			public void run() {
				try {
					org.json.JSONArray a = new org.json.JSONArray(get("https://nominatim.openstreetmap.org/search?format=jsonv2&polygon_geojson=1&polygon_threshold=0.005&limit=1&featureType=state&countrycodes="
							+ l.country() + "&q=" + URLEncoder.encode(d.name, "UTF-8")));
					if (a.length() == 0) return;
					@SuppressWarnings("unchecked")
					java.util.Map<String, Object> g = (java.util.Map<String, Object>) ro.meteoalarm.android.core.Json.parse(a.getJSONObject(0).getJSONObject("geojson").toString());
					final ro.meteoalarm.android.core.Area got = ro.meteoalarm.android.core.Area.fromGeoJson(g);
					// Another place of the same name is not taken: the box's middle part must be in it.
					final org.json.JSONObject o = a.getJSONObject(0);
					if (got == null || !d.holds(o.optDouble("lat", 0), o.optDouble("lon", 0))) return;
					ui.post(new Runnable() {
						public void run() {
							if (div != d || !"map".equals(mode)) return;
							shape = got;
							shapeOf = d;
							if (listOpen == 0 && q.getText().toString().trim().length() < 2 && results.getVisibility() == View.VISIBLE) search("", false);
						}
					});
				} catch (Exception e) {
					Log.w(PlacesActivity.this, "LOC", "limita " + d.name + " nu a venit: " + Fetcher.reason(e, false));
				}
			}
		}).start();
	}

	/** The pill that says the list of the country is coming (or did not). */
	private void listNote(String s, int ms) {
		ui.removeCallbacks(listOff);
		if (listPill == null) return;
		listPill.setText(s);
		listPill.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
		if (ms > 0) ui.postDelayed(listOff, ms);
	}

	private final Runnable listOff = new Runnable() {
		public void run() {
			listPill.setVisibility(View.GONE);
		}
	};

	private Runnable listLater;

	/** v2.311: the country or state chosen: its localities come to the phone, when they are not there. */
	private void fetchList(final Lands.Land l) {
		listNote("", 0);
		if (listLater != null) ui.removeCallbacks(listLater);
		final String a = l.area.equals("ro") ? "ro" : Places.area(l.country(), l.us() ? Cities.stateName(l.area.substring(3)) : "");
		if (a == null || Places.has(this, a)) return;
		final String name = landName(l);
		final boolean online = NetJob.online(this);
		final android.content.Context app = getApplicationContext();
		// v2.312: the towns and villages come from the app at once.
		new Thread(new Runnable() {
			public void run() {
				try {
					Places.base(app, a);
				} catch (Exception e) {
					Log.w(app, "LOCALITĂȚI", "lista " + a + " din aplicație: " + e);
				}
				ui.post(new Runnable() {
					public void run() {
						listCame(l);
					}
				});
			}
		}).start();
		if (!online) {
			listNote(Tr.t("No internet: only the towns and villages of %s are on the phone.", "Fără internet: din %s sunt în telefon doar orașele și satele.").replace("%s", name), 5000);
			return;
		}
		listNote(Tr.t("Downloading the smaller localities of %s…", "Se descarcă localitățile mici din %s…").replace("%s", name), 0);
		// A country only passed by while looking through the list is not downloaded.
		listLater = new Runnable() {
			public void run() {
				new Thread(new Runnable() {
					public void run() {
						boolean ok = false;
						try {
							Places.browse(app, a);
							ok = true;
						} catch (Exception e) {
							Log.w(app, "LOCALITĂȚI", "lista " + a + " nu a venit: " + Fetcher.reason(e, false));
						}
						final boolean done = ok;
						ui.post(new Runnable() {
							public void run() {
								if (land != l || !"map".equals(mode)) return;
								if (!done) {
									listNote(Tr.t("The smaller localities did not come. Towns and villages are in the app.", "Localitățile mici nu au venit. Orașele și satele sunt în aplicație."), 5000);
									return;
								}
								listNote("", 0);
								listCame(l);
							}
						});
					}
				}).start();
			}
		};
		ui.postDelayed(listLater, 1200);
	}

	/** More of L's localities are on the phone: the map and an open search take them. */
	private void listCame(Lands.Land l) {
		if (land != l || !"map".equals(mode)) return;
		map.invalidate();
		if (listOpen == 0 && card.getVisibility() != View.VISIBLE && (div != null || q.getText().toString().trim().length() >= 2)) search(q.getText().toString(), true);
	}

	/** For 5 seconds: "În italiană: Firenze". */
	private void sayName(String own) {
		String lang = land == null || land.lang.length() == 0 ? "" : new Locale(land.lang).getDisplayLanguage(tongue());
		String a;
		if (lang.length() == 0) a = Tr.t("The local name: ", "Numele local: ");
		else if (Tr.ro()) a = "În " + lang + ": ";
		else if (Tr.english()) a = "In " + lang + ": ";
		else a = lang.substring(0, 1).toUpperCase(tongue()) + lang.substring(1) + ": ";
		android.text.SpannableString t = new android.text.SpannableString(a + own);
		t.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), a.length(), t.length(), 0);
		nameNote.setText(t);
		nameNote.setVisibility(View.VISIBLE);
		ui.removeCallbacks(noteOff);
		ui.postDelayed(noteOff, 5000);
	}

	private final Runnable noteOff = new Runnable() {
		public void run() {
			nameNote.setVisibility(View.GONE);
		}
	};

	/** The town C of a list on the phone, which has no region abroad: asked for online, else from the regions' boxes. */
	private void whole(final Cities.City c) {
		if (c.county.length() > 0) {
			showPlace(c);
			return;
		}
		map.setMark(c.lat, c.lon);
		final int seq = ++searchSeq;
		new Thread(new Runnable() {
			public void run() {
				Cities.City r = null;
				try {
					r = fromOsm(new org.json.JSONObject(get("https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=10&addressdetails=1&namedetails=1&accept-language="
							+ (Tr.lang().equals("us") ? "en" : Tr.lang()) + "&lat=" + c.lat + "&lon=" + c.lon)));
				} catch (Exception e) {
					// without internet: the region whose box is the smallest round the town
				}
				String county = r != null && r.country.equals(c.country) ? r.county : "";
				double best = Double.MAX_VALUE;
				if (county.length() == 0) for (Lands.Div d : lands().divs(c.country)) {
					double a = (d.n - d.s) * (d.e - d.w);
					if (d.holds(c.lat, c.lon) && a < best) {
						best = a;
						county = d.name;
					}
				}
				final Cities.City got = new Cities.City(c.country, county.length() > 0 ? county : c.name, c.name, c.lat, c.lon, county + "/" + (c.match.length() > 0 && c.match.indexOf('/') < 0 ? c.match : c.name));
				ui.post(new Runnable() {
					public void run() {
						if (seq == searchSeq && "map".equals(mode)) showPlace(got);
					}
				});
			}
		}).start();
	}

	// --- v2.310: the maps for the road -----------------------------------------------------------------

	private View ask;
	private Cities.City askFor;
	private OffMaps.Job job;
	private LinearLayout steps;
	private TextView addBtn;

	/** The button of a town already in the list; abroad without its maps, it offers them. */
	private void listed(Cities.City c) {
		// After a failed try the "Try again" of the card stands for it.
		boolean offer = OffMaps.offered(this, c) && !OffMaps.has(this, c) && OffMaps.job(c) == null;
		// v2.313 (Viorel 24.12): a town already in the list needs no buttons; only missing maps are offered.
		addBtn.setText(Tr.t("Download", "Descarcă"));
		addBtn.setEnabled(offer);
		addBtn.setAlpha(1f);
		((View) addBtn.getParent()).setVisibility(offer && !keysUp ? View.VISIBLE : View.GONE);
		addBtn.requestLayout(); // the new text is fitted again
	}

	private String countryOf(Cities.City c) {
		return c.us() ? c.county : new Locale("", c.country.toUpperCase()).getDisplayCountry(tongue());
	}

	/** "harta regiunii Toscana"; where the region is too large (or in the US) its county is kept. */
	private String regionText(Cities.City c) {
		boolean whole = !c.us() && !c.county.equals(c.name);
		for (Lands.Div d : lands().divs(c.country)) if (d.name.equals(c.county) && (d.n - d.s) * 111 * (d.e - d.w) * 111 * Math.cos(Math.toRadians(c.lat)) > 130000) whole = false;
		return whole ? Tr.t("Map of the region %s", "Harta regiunii %s").replace("%s", c.county) : Tr.t("Map of the area around it", "Harta zonei din jur");
	}

	private String[] parts(Cities.City c) {
		return new String[] { Tr.t("Localities of %s, down to the communes", "Localitățile din %s, până la comună").replace("%s", countryOf(c)), Tr.t("Streets of %s", "Străzile din %s").replace("%s", c.name), regionText(c) };
	}

	/** The question before anything is downloaded. */
	private void askMaps(final Cities.City c) {
		askFor = c;
		FrameLayout shade = new FrameLayout(this);
		shade.setBackgroundColor(0x99000000);
		shade.setClickable(true);
		if (Build.VERSION.SDK_INT >= 21) shade.setElevation(px(12));
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setPadding(px(20), px(20), px(20), px(18));
		box.setBackground(round(page, px(24), edge));
		box.setClickable(true);
		TextView h = text(Tr.t("Download the map for %s?", "Descarci harta pentru %s?").replace("%s", c.name), 20, ink, true);
		if (Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
		box.addView(h);
		box.addView(text(Tr.t("You see where you are without internet too. It keeps on the phone:", "Vezi unde ești și fără internet. Se salvează în telefon:"), 16, ink, false), lp(-1, -2, 10, 6));
		String[] p = parts(c);
		for (String x : new String[] { p[1], p[2], p[0] }) box.addView(text("• " + x, 15.5f, dim, false), lp(-1, -2, 2, 2));
		LinearLayout two = new LinearLayout(this);
		TextView no = bigButton(Tr.t("Not now", "Nu acum"), false), yes = bigButton(Tr.t("Download", "Descarcă"), true);
		no.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				askDone(false);
			}
		});
		yes.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				askDone(true);
			}
		});
		LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1);
		l1.rightMargin = px(10);
		two.addView(no, l1);
		two.addView(yes, new LinearLayout.LayoutParams(0, -2, 1));
		box.addView(two, lp(-1, -2, 16, 0));
		// Large text on a small screen: the window scrolls.
		ScrollView sv = new ScrollView(this);
		sv.addView(box);
		android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
		FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(Math.min(px(420), Math.min(dm.widthPixels, dm.heightPixels) - px(32)), -2, Gravity.CENTER);
		bl.setMargins(0, px(12), 0, px(12));
		shade.addView(sv, bl);
		ask = shade;
		root.addView(shade, new FrameLayout.LayoutParams(-1, -1));
		Log.i(this, "HĂRȚI", "întreb: harta pentru " + c.label());
	}

	private void askDone(boolean yes) {
		root.removeView(ask);
		ask = null;
		Log.i(this, "HĂRȚI", askFor.name + (yes ? ": acceptat" : ": nu acum"));
		if (!yes) {
			if (highlightAfter()) added(askFor);
			return;
		}
		if (!NetJob.online(this)) toast(Tr.t("No internet: it downloads by itself when the internet is back.", "Fără internet: se descarcă singură când revine internetul."));
		// Android 13: the notification with the percentage needs a yes.
		if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
			requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, 41);
		job = OffMaps.start(this, askFor);
		listed(askFor);
		steps();
	}

	/** The town was added just now (not opened again from the map for its maps). */
	private boolean highlightAfter() {
		return !list.isEmpty() && list.get(list.size() - 1).same(askFor);
	}

	/** The lines of the download on the card, drawn again while it runs. */
	private void steps() {
		ui.removeCallbacks(again);
		if (job == null || !"map".equals(mode) || found == null || !found.same(job.c)) return;
		job = OffMaps.job(job.c) != null ? OffMaps.job(job.c) : job;
		String[] p = parts(job.c);
		steps.removeAllViews();
		steps.setPadding(0, px(8), 0, 0);
		steps.setVisibility(keysUp ? View.GONE : View.VISIBLE);
		step(Tr.t("The 5-day forecast", "Prognoza pe 5 zile"), foundData != null && foundData.forecast != null ? OffMaps.OK : foundData == null ? OffMaps.RUN : OffMaps.FAIL, -1);
		for (int i = 0; i < 3; i++) step(p[i], job.st[i], i);
		mini();
		if (job.done()) {
			boolean ok = job.ok();
			steps.addView(text(ok ? Tr.t("All kept. The map works without internet too.", "Totul e salvat. Harta merge și fără internet.")
					: Tr.t("What did not come is taken up by itself when the internet is back.", "Ce nu a venit se reia singur când revine internetul."), 14.5f, dim, false), lp(-1, -2, 6, 0));
			if (!ok) {
				final Cities.City c = job.c;
				TextView retry = bigButton(Tr.t("Try again", "Reîncearcă"), false);
				retry.setOnClickListener(new View.OnClickListener() {
					public void onClick(View v) {
						job = OffMaps.start(PlacesActivity.this, c);
						steps();
					}
				});
				steps.addView(retry, new LinearLayout.LayoutParams(-1, px(48)));
			}
			listed(job.c);
			return;
		}
		ui.postDelayed(again, 800);
	}

	private final Runnable again = new Runnable() {
		public void run() {
			steps();
		}
	};

	private void step(String what, int st, int part) {
		LinearLayout l = new LinearLayout(this);
		l.setGravity(Gravity.CENTER_VERTICAL);
		l.setMinimumHeight(px(32));
		View i;
		if (st == OffMaps.RUN) {
			android.widget.ProgressBar b = new android.widget.ProgressBar(this);
			if (Build.VERSION.SDK_INT >= 21) b.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(accent));
			i = b;
		} else i = new IconView(st == OffMaps.OK ? "check" : st == OffMaps.FAIL || st == OffMaps.DRY ? "x" : "search", st == OffMaps.OK ? accent : dim);
		if (st == OffMaps.WAIT) i.setVisibility(View.INVISIBLE);
		l.addView(i, new LinearLayout.LayoutParams(px(20), px(20)));
		TextView a = fit(what, 15, ink, false, 3);
		a.setPadding(px(10), 0, px(8), 0);
		l.addView(a, new LinearLayout.LayoutParams(0, -2, 1));
		String s = st == OffMaps.OK ? Tr.t("kept", "salvat") : st == OffMaps.DRY ? Tr.t("kept without the waters", "salvat fără ape")
				: st == OffMaps.FAIL ? Tr.t("did not come", "nu a venit") : st == OffMaps.RUN ? running(part) : Tr.t("waiting", "așteaptă");
		TextView state = text(s, 13.5f, dim, false);
		state.setMaxWidth(px(150));
		state.setGravity(Gravity.RIGHT);
		l.addView(state);
		l.setContentDescription(what + ", " + s);
		steps.addView(l, lp(-1, -2, 2, 2));
		if (st == OffMaps.FAIL && part >= 0 && job.why[part] != null) {
			TextView w = text(job.why[part], 13f, dim, false);
			w.setPadding(px(30), 0, 0, 0);
			steps.addView(w, lp(-1, -2, 0, 2));
		}
	}

	/** v2.313: what the running part does: waiting for the server, or how much came and for how long. */
	private String running(int part) {
		if (part < 0 || job.since[part] == 0) return Tr.t("downloading…", "se descarcă…");
		long secs = (System.currentTimeMillis() - job.since[part]) / 1000;
		if (part == OffMaps.PLACES) return Tr.t("downloading…", "se descarcă…") + " " + secs + " s";
		if (job.bytes[part] == 0) return Tr.t("waiting for the server", "aștept serverul") + " " + secs + " s";
		String mb = job.bytes[part] < 104858 ? Math.max(1, job.bytes[part] / 1024) + " KB" : String.format(Locale.US, "%.1f MB", job.bytes[part] / 1048576.0).replace('.', Tr.dot());
		return mb + " · " + secs + " s";
	}

	/** v2.313: the keyboard is open (portrait or landscape). */
	private boolean keysUp;
	/** The one line of the card while the keyboard is open. */
	private TextView mini;

	private void mini() {
		if (mini == null) return;
		String s = found == null ? null : OffMaps.status(this, found);
		mini.setText(s == null ? "" : s);
		mini.setVisibility(keysUp && s != null ? View.VISIBLE : View.GONE);
	}

	/** v2.313 (Viorel 24.12): with the keyboard open the card holds only the name and the download. */
	private void compact(boolean up) {
		keysUp = up;
		if (!"map".equals(mode) || card == null || found == null || card.getChildCount() == 0) return;
		for (int k = 1; k < card.getChildCount(); k++) card.getChildAt(k).setVisibility(View.GONE);
		if (!up) {
			if (has(found)) listed(found);
			else if (addBtn != null) ((View) addBtn.getParent()).setVisibility(View.VISIBLE);
			if (job != null) steps();
		}
		mini();
	}

	// --- v2.310: the map without internet -------------------------------------------------------------

	/** The nearest locality's card: above the search in portrait, at the bottom left in landscape. */
	private void placeNear() {
		if (near == null || mapBottom == null) return;
		android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
		boolean wide = dm.widthPixels > dm.heightPixels + px(40);
		if (near.card.getParent() != null) ((android.view.ViewGroup) near.card.getParent()).removeView(near.card);
		if (wide) {
			FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(px(310), -2, Gravity.BOTTOM | Gravity.LEFT);
			l.setMargins(px(16), 0, 0, px(20));
			root.addView(near.card, l);
		} else {
			LinearLayout b = (LinearLayout) mapBottom;
			b.addView(near.card, Math.min(b.getChildCount(), 3), lp(-1, -2, 0, 10));
		}
	}

	/** The pill at the top, the dial and the nearest locality's card, as the map is now. */
	private void offline() {
		if (near == null || map == null || offPill == null || !"map".equals(mode)) return;
		boolean on = map.isDrawn(), low = regionFab.getVisibility() != View.VISIBLE;
		if (on) {
			OffMap u = map.under();
			String b = u == null ? Tr.t("Only the localities", "Doar localitățile") : u.type == OffMap.TOWN ? Tr.t("Streets of %s", "Străzile din %s").replace("%s", u.name) : Tr.t("Drawn map: ", "Harta desenată: ") + u.name;
			String a = Tr.t("No internet", "Fără internet");
			if (!(a + "\n" + b).equals(offPill.getText().toString())) {
				android.text.SpannableString t = new android.text.SpannableString(a + "\n" + b);
				t.setSpan(new android.text.style.RelativeSizeSpan(0.88f), a.length(), t.length(), 0);
				t.setSpan(new android.text.style.ForegroundColorSpan(dim), a.length(), t.length(), 0);
				offPill.setText(t);
			}
		}
		offPill.setVisibility(on && !low ? View.VISIBLE : View.GONE);
		int was = near.card.getVisibility();
		near.update(!low && results.getVisibility() != View.VISIBLE && card.getVisibility() != View.VISIBLE);
		if (was != near.card.getVisibility()) mapBottom.setLayoutParams(bottomLp());
	}

	/** The counties (or states) as a list over the search; a tap searches only in that one. */
	private void showCounties() {
		results.removeAllViews();
		listOpen = 2;
		ring();
		List<String> names = new ArrayList<String>();
		names.add(null);
		names.addAll((usHome() ? cities.usStates : cities.byCounty).keySet());
		for (int k = 0; k < names.size(); k++) {
			final String n = names.get(k);
			TextView it = text(n == null ? (usHome() ? Tr.t("All states", "Toate statele") : Tr.t("All counties", "Toate județele")) : n, 17, n != null && n.equals(countyF) || n == null && countyF == null ? Theme.accent(dark) : ink, true);
			it.setGravity(Gravity.CENTER_VERTICAL);
			it.setPadding(px(18), 0, px(16), 0);
			it.setMinHeight(px(50));
			it.setBackground(ripple());
			it.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					countyF = n;
					listOpen = 0;
					chipText();
					Log.i(PlacesActivity.this, "LOC", "căutare în: " + (n == null ? "toate" : n));
					search(q.getText().toString(), false);
					if (n == null && q.getText().toString().trim().length() < 2) results.setVisibility(View.GONE);
				}
			});
			if (k > 0) {
				View line = new View(this);
				line.setBackgroundColor(edge);
				results.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, px(1) / 1)));
			}
			results.addView(it, new LinearLayout.LayoutParams(-1, -2));
		}
		results.setVisibility(View.VISIBLE);
	}

	/** v2.327 (Viorel 24.12): on EU only the places of continental Europe, on US only those of the USA. */
	private boolean zoneOk(Cities.City c) {
		boolean us = land != null ? land.us() : usHome();
		if (us) return c.us();
		return !c.us() && lands().get(c.country) != null;
	}

	private void showResults(List<Cities.City> all, String note, int max) {
		final List<Cities.City> l = new ArrayList<Cities.City>();
		for (Cities.City c : all) if (zoneOk(c)) l.add(c);
		if (note != null) sayName(note);
		offline();
		results.removeAllViews();
		if (l.isEmpty()) {
			results.setVisibility(View.GONE);
			return;
		}
		for (int k = 0; k < Math.min(max, l.size()); k++) {
			final Cities.City c = l.get(k);
			LinearLayout it = new LinearLayout(this);
			it.setGravity(Gravity.CENTER_VERTICAL);
			it.setPadding(px(16), px(8), px(16), px(8));
			it.setMinimumHeight(px(56));
			it.addView(new IconView("pin", dim), new LinearLayout.LayoutParams(px(22), px(22)));
			LinearLayout tx = new LinearLayout(this);
			tx.setOrientation(LinearLayout.VERTICAL);
			tx.setPadding(px(12), 0, 0, 0);
			TextView a = text(c.name, 17, ink, true);
			TextView b2 = text(place(c), 13.5f, dim, false);
			tx.addView(a);
			tx.addView(b2);
			it.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
			it.setContentDescription(c.name + ", " + place(c));
			it.setBackground(ripple());
			it.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					hideKeys();
					results.setVisibility(View.GONE);
					whole(c);
				}
			});
			if (k > 0) {
				View line = new View(this);
				line.setBackgroundColor(edge);
				results.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, px(1) / 1)));
			}
			results.addView(it, new LinearLayout.LayoutParams(-1, -2));
		}
		results.setVisibility(View.VISIBLE);
	}

	/** A tap on the map: the place there (OpenStreetMap's name for it). */
	private void pickPoint(final double la, final double lo) {
		map.setMark(la, lo);
		final int seq = ++searchSeq;
		new Thread(new Runnable() {
			public void run() {
				Cities.City c = null;
				try {
					String lang = Tr.lang().equals("us") ? "en" : Tr.lang();
					String u = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=14&addressdetails=1&namedetails=1&accept-language=" + lang + "&lat=" + la + "&lon=" + lo;
					org.json.JSONObject o = new org.json.JSONObject(get(u));
					c = fromOsm(o);
					if (c != null) c = new Cities.City(c.country, c.county, c.name, Math.round(la * 10000) / 10000.0, Math.round(lo * 10000) / 10000.0, c.match);
				} catch (Exception e) {
					Log.w(PlacesActivity.this, "LOC", "locul de pe hartă nu are nume: " + Fetcher.reason(e, false));
				}
				final Cities.City got = c;
				ui.post(new Runnable() {
					public void run() {
						if (seq != searchSeq || !"map".equals(mode)) return;
						if (got == null) {
							toast(Tr.t("No town here, or no internet", "Nicio localitate aici sau fără internet"));
							return;
						}
						showPlace(got);
					}
				});
			}
		}).start();
	}

	/** The place's card over the map: name, region, its weather now, Details and Add. */
	private void showPlace(final Cities.City c) {
		job = null;
		nameNote.setVisibility(View.GONE);
		found = c;
		foundData = null;
		map.setMark(c.lat, c.lon);
		if (c.abroad()) map.setMarkName(c.name);
		map.center(c.lat, c.lon);
		if (map.zoom() < 13) map.setZoom(13); // v2.151 (Viorel): closer to the pin
		card.removeAllViews();
		LinearLayout top = new LinearLayout(this);
		top.setGravity(Gravity.CENTER_VERTICAL);
		LinearLayout tx = new LinearLayout(this);
		tx.setOrientation(LinearLayout.VERTICAL);
		tx.addView(text(c.name, 23, ink, true));
		tx.addView(text(place(c), 14.5f, dim, false));
		top.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
		final TextView now = text("…", 34, ink, true);
		now.setGravity(Gravity.RIGHT);
		top.addView(now);
		top.setMinimumHeight(px(48));
		card.addView(top);
		mini = text("", 15, ink, false);
		mini.setPadding(0, px(6), 0, 0);
		mini.setVisibility(View.GONE);
		card.addView(mini);
		final TextView more = text("", 14, dim, false);
		more.setVisibility(View.GONE);
		more.setPadding(0, px(8), 0, 0);
		card.addView(more);
		steps = new LinearLayout(this);
		steps.setOrientation(LinearLayout.VERTICAL);
		steps.setVisibility(View.GONE);
		card.addView(steps);
		LinearLayout two = new LinearLayout(this);
		two.setPadding(0, px(14), 0, 0);
		final TextView add = bigButton("+ " + Tr.t("Add", "Adaugă"), true);
		final boolean already = has(c);
		addBtn = add;
		two.addView(add, new LinearLayout.LayoutParams(0, px(48), 1));
		card.addView(two);
		if (already) listed(c);
		card.setVisibility(View.VISIBLE);
		job = OffMaps.job(c);
		if (job != null && !job.done()) steps();
		else job = null;
		if (keysUp) compact(true);
		offline();
		// v2.313: a tap on the name shows the forecast of the next days.
		top.setClickable(true);
		top.setFocusable(true);
		top.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (!keysUp) more.setVisibility(more.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
			}
		});
		add.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				addFound();
			}
		});
		final Cities.City want = c;
		new Thread(new Runnable() {
			public void run() {
				final Fetcher.Result r = Fetcher.downloadPlace(PlacesActivity.this, want);
				ui.post(new Runnable() {
					public void run() {
						// v2.331: the town was added before the weather came: it is saved now, not lost
						if (r.forecast != null && has(want)) {
							Fetcher.savePlace(PlacesActivity.this, Fetcher.placeId(want), r);
							Log.i(PlacesActivity.this, "LOC", "vremea a venit după adăugare: " + want.label());
							if (found == null || found == want) refreshPlaces();
						}
						if (found != want) return;
						foundData = r;
						if (r.forecast == null) {
							now.setText("");
							more.setText(Tr.t("The weather did not come: ", "Vremea nu a venit: ") + Fetcher.reason(r.error, Tr.lang().equals("en")));
							return;
						}
						try {
							Weather w = Weather.parse(r.forecast);
							boolean imp = Region.imperial(PlacesActivity.this, want);
							String[] d = texts.describe(w.code, w.isDay);
							now.setText(deg(w.temp, imp) + "°");
							now.setContentDescription(deg(w.temp, imp) + " " + Tr.t("degrees", "grade") + ", " + (d.length > 1 ? d[1] : ""));
							StringBuilder m = new StringBuilder(d.length > 1 ? d[1] : "");
							if (!Double.isNaN(w.tmax)) m.append(" · ").append(Tr.t("max ", "max ")).append(deg(w.tmax, imp)).append("° / ").append(Tr.t("min ", "min ")).append(deg(w.tmin, imp)).append("°");
							if (!Double.isNaN(w.feels)) m.append("\n").append(Tr.t("Feels like ", "Resimțit ")).append(deg(w.feels, imp)).append("°");
							if (!Double.isNaN(w.wind)) m.append(" · ").append(Tr.t("wind ", "vânt ")).append(imp ? Math.round(w.wind / 1.609) + " mph" : Math.round(w.wind) + " km/h");
							if (w.humidity >= 0) m.append(" · ").append(Tr.t("humidity ", "umiditate ")).append(w.humidity).append("%");
							for (int k = 1; k < Math.min(4, w.dayHi.size()); k++) {
								m.append(k == 1 ? "\n" : "   ").append(texts.describe(w.dayCodes.get(k), true).length > 1 ? "" : "");
								m.append(dayName(w.dayDates.get(k), k)).append(" ").append(deg(w.dayHi.get(k), imp)).append("°/").append(deg(w.dayLo.get(k), imp)).append("°");
							}
							more.setText(m.toString());
						} catch (Exception e) {
							now.setText("");
						}
					}
				});
			}
		}).start();
	}

	private String dayName(String iso, int k) {
		if (k == 1) return Tr.t("Tomorrow", "Mâine");
		try {
			java.util.Date d = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(iso);
			return new java.text.SimpleDateFormat("EEE", new java.util.Locale(Tr.lang().equals("us") ? "en" : Tr.lang())).format(d);
		} catch (Exception e) {
			return iso;
		}
	}

	/** Add: the town goes at the end of the list, with a main screen of its own (its weather kept already). */
	private void addFound() {
		if (found == null) return;
		Cities.City c = found;
		hideKeys();
		followCity(c);
		if (has(c)) {
			askMaps(c);
			return;
		}
		list.add(c);
		if (foundData != null) Fetcher.savePlace(this, Fetcher.placeId(c), foundData);
		save();
		Kept.add(this, c);
		refreshPlaces();
		Log.i(this, "LOC", "adăugată în listă: " + c.label() + " (ecranul " + list.size() + ")");
		// v2.310 (Viorel 24.12): a town of another country: its maps for the road, if the user agrees.
		if (OffMaps.offered(this, c) && !OffMaps.has(this, c)) {
			listed(c);
			askMaps(c);
			return;
		}
		added(c);
	}

	/** v2.327 (Viorel 24.12): a town of another country was chosen (Milan with RO selected): the circle goes to its country. */
	private void followCity(Cities.City c) {
		Lands.Land l = c.us() ? lands().get("us-" + Cities.stateCode(c.county)) : lands().get(c.country);
		if (l == null || land == null || l.area.equals(land.area)) return;
		land = l;
		chosen = true;
		div = null;
		countyF = null;
		prefs.edit().putString(l.us() ? "landUs" : "landEu", l.area).apply();
		chipText();
		ring();
		fetchList(l);
		Log.i(this, "LOC", "cercul țării a trecut la " + l.area + " (localitatea aleasă: " + c.name + ")");
	}

	private void added(Cities.City c) {
		mode = "list";
		if (tools != null) tools.stop();
		highlight = Tr.t("Added ", "Am adăugat ") + c.name + Tr.t(". Its screen is number ", ". Ecranul ei este al ") + list.size() + Tr.t(": swipe to it.", "-lea: glisează până la el.");
		showList();
	}

	// --- small parts ----------------------------------------------------------------------------

	private int px(float d) {
		return Math.round(d * dp);
	}

	private LinearLayout.LayoutParams lp(int w, int h, int top, int bottom) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, h);
		l.setMargins(0, px(top), 0, px(bottom));
		return l;
	}

	private static int mix(int a, int b, float t) {
		int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
		return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
	}

	private GradientDrawable round(int fill, float r, int stroke) {
		GradientDrawable d = new GradientDrawable();
		d.setColor(fill);
		d.setCornerRadius(r);
		if (stroke != 0) d.setStroke(Math.max(1, px(1)), stroke);
		return d;
	}

	private android.graphics.drawable.Drawable ripple() {
		if (Build.VERSION.SDK_INT >= 21) return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Glass.alpha(accent, 0.25f)), null, new android.graphics.drawable.ColorDrawable(0xFFFFFFFF));
		return null;
	}

	/** v3.023.01 (Viorel 28.12): the title shrinks to fit its row (down to FitText.FLOOR) instead of being cut with "...". */
	private TextView title(String t) {
		FitText v = new FitText(this, 1, 0.5f);
		v.setText(t);
		v.setTextColor(ink);
		v.setTypeface(Fonts.of(this, true));
		TextSize.size(v, 22, ts);
		v.setPadding(px(8), 0, px(8), 0);
		if (Build.VERSION.SDK_INT >= 28) v.setAccessibilityHeading(true);
		return v;
	}

	private TextView text(String t, float sp, int color, boolean bold) {
		TextView v = new TextView(this);
		v.setText(t);
		v.setTextColor(color);
		v.setTypeface(Fonts.of(this, bold));
		TextSize.size(v, sp, ts);
		return v;
	}

	/** As text(), on at most ROWS rows: smaller when a word does not fit. */
	private TextView fit(String t, float sp, int color, boolean bold, int rows) {
		FitText v = new FitText(this, rows, 0.6f);
		v.setText(t);
		v.setTextColor(color);
		v.setTypeface(Fonts.of(this, bold));
		TextSize.size(v, sp, ts);
		return v;
	}

	/** The small explanation at the bottom of the screen. */
	private TextView note(String t) {
		TextView v = small(t, 12);
		TextSize.fixed(v, 12);
		// v3.027: sideways the note is fixed at the bottom edge: at most two lines, the text shrinks to fit
		if (getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
			v.setMaxLines(2);
			v.setEllipsize(android.text.TextUtils.TruncateAt.END);
		}
		// v3.032.01 (Viorel 31.12): upright it takes the whole width at the very bottom, the (?) button and the robot's float over it; sideways they stand at its right
		boolean side = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		v.setPadding(px(side ? 20 : 4), px(6), px(side ? HelpButton.SIZE + 4 + 37 : 4), px(side ? 14 : 4));
		return v;
	}

	private TextView small(String t, float sp) {
		TextView v = text(t, sp, dim, false);
		v.setLineSpacing(0, 1.15f);
		v.setPadding(px(4), 0, px(4), 0);
		return v;
	}

	private View hint(String mark, String t) {
		LinearLayout h = new LinearLayout(this);
		h.setPadding(px(14), px(12), px(14), px(12));
		h.setBackground(round(selC, px(14), 0));
		TextView m = text(mark, 16, accent, true);
		m.setPadding(0, 0, px(10), 0);
		m.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		h.addView(m);
		TextView v = text(t, 14.5f, ink, false);
		v.setLineSpacing(0, 1.12f);
		h.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
		return h;
	}

	/** v2.151: the map (0) or the satellite view (1); the satellite is never darkened. */
	private void mapStyle(int s) {
		map.setStyle(s);
		map.setNight(dark && s == 0);
	}

	private void segPaint(TextView[] opt, int sel) {
		for (int k = 0; k < opt.length; k++) {
			opt[k].setTextColor(k == sel ? priInk : ink);
			opt[k].setBackground(k == sel ? round(pri, px(21), 0) : null);
			opt[k].setSelected(k == sel);
		}
	}

	private TextView pillText(String t, boolean filled) {
		TextView v = fit(t, 15, filled ? priInk : ink, true, 1);
		v.setGravity(Gravity.CENTER);
		v.setMinHeight(px(48));
		v.setPadding(px(14), 0, px(14), 0);
		return v;
	}

	private TextView bigButton(String t, boolean filled) {
		TextView v = fit(t, 17, filled ? priInk : ink, true, 1); // v2.310: a long word gets smaller, it is not cut
		v.setPadding(px(10), 0, px(10), 0);
		v.setGravity(Gravity.CENTER);
		v.setBackground(filled ? round(pri, px(26), 0) : round(0x00000000, px(26), edge));
		v.setMinHeight(px(48));
		return v;
	}

	private View iconBtn(String name, String desc, final Runnable r) {
		IconView v = new IconView(name, ink);
		v.setContentDescription(desc);
		v.setClickable(true);
		v.setFocusable(true);
		v.setBackground(ripple());
		v.setOnClickListener(new View.OnClickListener() {
			public void onClick(View x) {
				r.run();
			}
		});
		v.setLayoutParams(new LinearLayout.LayoutParams(px(48), px(48)));
		return v;
	}

	private View fab(String name, String desc, Runnable r) {
		View v = iconBtn(name, desc, r);
		GradientDrawable d = round(Glass.alpha(page, 0.9f), px(24), edge);
		v.setBackground(d);
		if (Build.VERSION.SDK_INT >= 21) v.setElevation(px(4));
		return v;
	}

	/** A line icon drawn in the middle of its box. */
	private final class IconView extends View {
		private final String name;
		private final int color;

		IconView(String name, int color) {
			super(PlacesActivity.this);
			this.name = name;
			this.color = color;
		}

		@Override
		protected void onDraw(Canvas c) {
			icon(c, name, getWidth() / 2f, getHeight() / 2f, Math.min(getWidth(), getHeight()) * (getWidth() > px(40) ? 0.5f : 1f), isEnabled() ? color : dim);
			if (name.equals("trash") && getWidth() > px(40) && ticked.size() > 0) {
				Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
				p.setColor(dark ? 0xFFF2B8B5 : 0xFFB3261E);
				float r = px(9), x = getWidth() - r, y = r;
				c.drawCircle(x, y, r, p);
				p.setColor(dark ? 0xFF1A1A1A : 0xFFFFFFFF);
				p.setTypeface(Fonts.bold(PlacesActivity.this));
				p.setTextSize(px(ticked.size() > 9 ? 10 : 12));
				p.setTextAlign(Paint.Align.CENTER);
				c.drawText("" + ticked.size(), x, y + px(4.2f), p);
			}
		}
	}

	/** Icon NAME (24 × 24 lines, as the mockups) centred at CX, CY, SIZE wide. */
	private void icon(Canvas c, String name, float cx, float cy, float size, int color) {
		Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		p.setColor(color);
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(1.9f);
		p.setStrokeCap(Paint.Cap.ROUND);
		p.setStrokeJoin(Paint.Join.ROUND);
		c.save();
		float s = size / 24f;
		c.translate(cx - 12 * s, cy - 12 * s);
		c.scale(s, s);
		Path h = new Path();
		switch (name) {
		case "back":
			h.moveTo(14.5f, 6); h.lineTo(8.5f, 12); h.lineTo(14.5f, 18);
			break;
		case "x":
			h.moveTo(7, 7); h.lineTo(17, 17); h.moveTo(17, 7); h.lineTo(7, 17);
			break;
		case "check":
			h.moveTo(5, 12.5f); h.lineTo(9.5f, 17); h.lineTo(19, 7.5f);
			break;
		case "search":
			h.addCircle(10.5f, 10.5f, 6, Path.Direction.CW);
			h.moveTo(15, 15); h.lineTo(20, 20);
			break;
		case "select":
			h.addRoundRect(new RectF(3.5f, 4.5f, 8.5f, 9.5f), 1.2f, 1.2f, Path.Direction.CW);
			h.moveTo(4.6f, 7.1f); h.lineTo(5.8f, 8.3f); h.lineTo(7.8f, 6.1f);
			h.moveTo(11.5f, 7); h.lineTo(20.5f, 7);
			h.addRoundRect(new RectF(3.5f, 14.5f, 8.5f, 19.5f), 1.2f, 1.2f, Path.Direction.CW);
			h.moveTo(11.5f, 17); h.lineTo(20.5f, 17);
			break;
		case "trash": // v2.210 (Viorel): a bin, so it is clear the towns are deleted from here
			h.moveTo(4, 6.5f); h.lineTo(20, 6.5f);
			h.moveTo(9.5f, 6.5f); h.lineTo(10, 4); h.lineTo(14, 4); h.lineTo(14.5f, 6.5f);
			h.moveTo(6, 6.5f); h.lineTo(7, 20); h.lineTo(17, 20); h.lineTo(18, 6.5f);
			h.moveTo(10, 10); h.lineTo(10.3f, 16.5f); h.moveTo(14, 10); h.lineTo(13.7f, 16.5f);
			break;
		case "sort":
			h.moveTo(7.5f, 9.5f); h.lineTo(12, 5); h.lineTo(16.5f, 9.5f);
			h.moveTo(7.5f, 14.5f); h.lineTo(12, 19); h.lineTo(16.5f, 14.5f);
			break;
		case "move": // v2.270 (Viorel): an up-down arrow beside six dots
			h.moveTo(6, 4); h.lineTo(6, 20);
			h.moveTo(3, 7); h.lineTo(6, 4); h.lineTo(9, 7);
			h.moveTo(3, 17); h.lineTo(6, 20); h.lineTo(9, 17);
			for (int dy = 0; dy < 3; dy++) for (int dx = 0; dx < 2; dx++) h.addCircle(14 + dx * 6, 6 + dy * 6, 0.9f, Path.Direction.CW);
			break;
		case "home":
			h.moveTo(4, 11); h.lineTo(12, 4); h.lineTo(20, 11);
			h.moveTo(6, 9.5f); h.lineTo(6, 20); h.lineTo(18, 20); h.lineTo(18, 9.5f);
			h.moveTo(10, 20); h.lineTo(10, 15); h.lineTo(14, 15); h.lineTo(14, 20);
			break;
		case "farm":
			h.moveTo(12, 21); h.lineTo(12, 12);
			h.moveTo(12, 12); h.cubicTo(12, 8, 15, 6, 19, 6); h.cubicTo(19, 10, 16, 12, 12, 12);
			h.moveTo(12, 15); h.cubicTo(12, 12, 9.5f, 10, 6, 10); h.cubicTo(6, 13, 8.5f, 15, 12, 15);
			break;
		case "tag":
			h.moveTo(3.5f, 12.5f); h.lineTo(3.5f, 4.5f); h.lineTo(11.5f, 4.5f); h.lineTo(20.5f, 13.5f); h.lineTo(12.5f, 21.5f); h.close();
			h.addCircle(8, 9, 1.5f, Path.Direction.CW);
			break;
		case "pin":
			h.moveTo(12, 21); h.cubicTo(12, 21, 6, 15.4f, 6, 10); h.cubicTo(6, 6.7f, 8.7f, 4, 12, 4); h.cubicTo(15.3f, 4, 18, 6.7f, 18, 10); h.cubicTo(18, 15.4f, 12, 21, 12, 21);
			h.addCircle(12, 10, 2.2f, Path.Direction.CW);
			break;
		default:
			if (java.util.Arrays.asList(PICK).contains(name) || name.equals("flag")) {
				c.restore();
				c.save();
				c.translate(cx - 12 * s, cy - 12 * s);
				c.scale(s, s);
				LineIcon.draw(c, p, name, color);
				c.restore();
				return;
			}
			break;
		}
		c.drawPath(h, p);
		c.restore();
	}

	private void toast(String t) {
		Toast.makeText(this, t, Toast.LENGTH_LONG).show();
	}

	private void hideKeys() {
		InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
		if (im != null && q != null) im.hideSoftInputFromWindow(q.getWindowToken(), 0);
	}

	private static String readAll(InputStream in) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[16384];
		int n;
		while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
		in.close();
		return new String(out.toByteArray(), "UTF-8");
	}

	private static String get(String url) throws Exception {
		HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
		c.setConnectTimeout(12000);
		c.setReadTimeout(15000);
		c.setRequestProperty("User-Agent", UA);
		InputStream in = c.getInputStream();
		String s = readAll(in);
		c.disconnect();
		return s;
	}
}
