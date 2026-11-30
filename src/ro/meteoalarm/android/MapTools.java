package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.260 (Viorel 30.11, inventar §16.2): what the weather map has, for the other maps (Parcels,
 * the town search, the earthquake): the phone's blue dot (GPS, followed while the map is open),
 * the round ⌖ button that centres the map on it, the ≡ sheet of the view and the weather layers,
 * and, while a layer is on, the hours' bar with ▶ at the bottom of the map.
 */
final class MapTools {
	private final Context c;
	private final FrameLayout box;
	private final MapView m;
	private final boolean dark;
	private final float dp;
	private final String key, tag;
	private final Handler ui = new Handler(Looper.getMainLooper());
	private Location me;
	/** Runs after the view (Map / Satellite) changed, e.g. for the night colours. */
	Runnable onStyle;

	MapTools(Context c, FrameLayout box, MapView m, boolean dark, String key, String tag) {
		this.c = c;
		this.box = box;
		this.m = m;
		this.dark = dark;
		this.key = key;
		this.tag = tag;
		this.dp = c.getResources().getDisplayMetrics().density;
	}

	private int px(float v) {
		return Math.round(v * dp);
	}

	// --- The phone's position -------------------------------------------------------------------

	private final LocationListener ll = new LocationListener() {
		public void onLocationChanged(Location l) {
			feed(l);
		}

		public void onStatusChanged(String p, int s, Bundle b) {}

		public void onProviderEnabled(String p) {}

		public void onProviderDisabled(String p) {}
	};
	private boolean listening;

	/** Follows the position (GPS every 2 s, else the network) while the map is shown. */
	void start() {
		if (listening || !Locator.allowed(c)) return;
		LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
		if (lm == null) return;
		try {
			for (String p : new String[] { LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER }) {
				if (!lm.isProviderEnabled(p)) continue;
				Location l = lm.getLastKnownLocation(p);
				if (l != null && System.currentTimeMillis() - l.getTime() < 10 * 60000L) feed(l);
				lm.requestLocationUpdates(p, p.equals(LocationManager.GPS_PROVIDER) ? 2000 : 5000, 5, ll, Looper.getMainLooper());
			}
			listening = true;
		} catch (SecurityException e) {
			listening = false;
		}
	}

	void stop() {
		LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
		if (lm != null) try {
			lm.removeUpdates(ll);
		} catch (Exception e) {
			// nothing to stop
		}
		listening = false;
		ui.removeCallbacks(step);
	}

	private void feed(Location l) {
		if (l == null) return;
		// A newer fix, or a much more precise one, replaces the shown one.
		if (me != null && l.getTime() < me.getTime() && !(l.hasAccuracy() && me.hasAccuracy() && l.getAccuracy() < me.getAccuracy() / 2)) return;
		boolean first = me == null;
		me = l;
		m.setMe(l.getLatitude(), l.getLongitude(), l.hasAccuracy() ? l.getAccuracy() : 0, l.getTime());
		if (first) Log.i(c, tag, "hartă: punctul GPS (" + l.getProvider() + (l.hasAccuracy() ? ", precizie " + Math.round(l.getAccuracy()) + " m" : "") + ")");
		if (first && wantCentre) centreOnMe();
	}

	private boolean wantCentre;

	private void centreOnMe() {
		wantCentre = false;
		if (m.zoom() < 14) m.setZoom(14);
		m.center(me.getLatitude(), me.getLongitude());
	}

	/** A round glass button of SIZE dp with the line icon ICON (or the text TXT). */
	private View round(String icon, String txt, String what, View.OnClickListener tap) {
		View v;
		if (icon != null) {
			ImageView iv = new ImageView(c);
			iv.setImageDrawable(new LineIcon(icon, Theme.ink(dark)));
			iv.setPadding(px(12), px(12), px(12), px(12));
			v = iv;
		} else {
			TextView t = new TextView(c);
			t.setText(txt);
			t.setTextColor(Theme.ink(dark));
			t.setTextSize(22);
			t.setTypeface(Fonts.bold(c));
			t.setGravity(Gravity.CENTER);
			t.setIncludeFontPadding(false);
			v = t;
		}
		v.setBackground(Glass.pill(Glass.alpha(Theme.page(dark), 0.9f), Glass.edge(dark), px(24), dp));
		v.setElevation(px(4));
		v.setContentDescription(what);
		v.setOnClickListener(tap);
		return v;
	}

	/** The ⌖ button: the map goes to the phone (asks for the location the first time). */
	View meButton() {
		return round("locate", null, Tr.t("Centre on me", "Centrează pe mine"), new View.OnClickListener() {
			public void onClick(View v) {
				if (!Locator.allowed(c)) {
					if (c instanceof Activity && android.os.Build.VERSION.SDK_INT >= 23)
						((Activity) c).requestPermissions(new String[] { android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION }, 4711);
					else toast(Tr.t("Allow the location in ⚙︎ › Notifications › Permissions", "Permite localizarea în ⚙︎ › Notificări › Permisiuni"));
					return;
				}
				start();
				Log.i(c, tag, "hartă: centrează pe mine");
				if (me == null) {
					wantCentre = true;
					toast(Tr.t("Looking for your position…", "Se caută poziția ta…"));
				} else centreOnMe();
			}
		});
	}

	private void toast(String s) {
		Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
	}

	// --- ≡ the view and the weather layers ------------------------------------------------------

	private LinearLayout sheet;

	/** The ≡ button; its sheet opens under it (TOP, RIGHT: the button's place in BOX, pixels). */
	View layersButton(final int top, final int right) {
		SharedPreferences p = Fetcher.prefs(c);
		m.setStyle(p.getInt(key + "Style", 0));
		m.setLayer(p.getInt(key + "Layer", MapView.L_NONE));
		if (onStyle != null) onStyle.run();
		return round(null, "≡", Tr.t("Map layers", "Straturile hărții"), new View.OnClickListener() {
			public void onClick(View v) {
				if (sheet != null) {
					closeSheet();
					return;
				}
				openSheet(top + px(56), right);
			}
		});
	}

	private void closeSheet() {
		if (sheet != null) box.removeView(sheet);
		sheet = null;
	}

	private void openSheet(int top, int right) {
		m.wantGrid();
		sheet = new LinearLayout(c);
		sheet.setOrientation(LinearLayout.VERTICAL);
		sheet.setBackground(Glass.pill(Glass.alpha(Theme.page(dark), 0.94f), Glass.edge(dark), px(20), dp));
		sheet.setElevation(px(6));
		sheet.setPadding(px(14), px(10), px(14), px(12));
		sheet.addView(head(Tr.t("View", "Vedere")));
		LinearLayout views = row();
		views.addView(pill(Tr.t("Map", "Hartă"), m.style() == 0, new Runnable() {
			public void run() {
				style(0);
			}
		}));
		views.addView(pill(Tr.t("Satellite", "Satelit"), m.style() == 1, new Runnable() {
			public void run() {
				style(1);
			}
		}));
		sheet.addView(views);
		sheet.addView(head(Tr.t("Weather layer", "Strat meteo")));
		LinearLayout ls = new LinearLayout(c);
		ls.setOrientation(LinearLayout.VERTICAL);
		int[] ks = { MapView.L_NONE, MapView.L_CLOUD, MapView.L_TEMP, MapView.L_RAIN };
		String[] ns = { Tr.t("None", "Niciunul"), Tr.t("Clouds", "Nori"), Tr.t("Temperatures", "Temperaturi"), m.snow ? Tr.t("Snow", "Zăpadă") : Tr.t("Rain", "Ploi") };
		LinearLayout r = null;
		for (int i = 0; i < ks.length; i++) {
			if (i % 2 == 0) {
				r = row();
				ls.addView(r);
			}
			final int k = ks[i];
			r.addView(pill(ns[i], m.layer() == k, new Runnable() {
				public void run() {
					layer(k);
				}
			}));
		}
		sheet.addView(ls);
		FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(260), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
		lp.setMargins(0, top, right, 0);
		box.addView(sheet, lp);
		Log.i(c, tag, "hartă: foaia straturilor deschisă");
	}

	private TextView head(String s) {
		TextView t = new TextView(c);
		t.setText(s.toUpperCase());
		t.setTextColor(Theme.dim(dark));
		t.setTextSize(12.5f);
		t.setTypeface(Fonts.bold(c));
		t.setLetterSpacing(0.08f);
		t.setPadding(px(4), px(6), 0, px(4));
		return t;
	}

	private LinearLayout row() {
		LinearLayout r = new LinearLayout(c);
		r.setOrientation(LinearLayout.HORIZONTAL);
		return r;
	}

	private View pill(String s, boolean on, final Runnable tap) {
		TextView t = new TextView(c);
		t.setText(s);
		t.setTextSize(15);
		t.setTypeface(on ? Fonts.bold(c) : Fonts.reg(c));
		t.setTextColor(on ? Theme.onPastel(dark) : Theme.ink(dark));
		t.setGravity(Gravity.CENTER);
		t.setMinHeight(px(48));
		t.setSingleLine(true);
		t.setEllipsize(android.text.TextUtils.TruncateAt.END);
		t.setBackground(Glass.pill(on ? Theme.pastel(dark) : 0, on ? Theme.swatch(Theme.pal, dark) : Glass.edge(dark), px(24), dp));
		t.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				tap.run();
			}
		});
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		lp.setMargins(px(3), px(3), px(3), px(3));
		t.setLayoutParams(lp);
		return t;
	}

	private void style(int s) {
		m.setStyle(s);
		Fetcher.prefs(c).edit().putInt(key + "Style", s).apply();
		if (onStyle != null) onStyle.run();
		Log.i(c, tag, "hartă: " + (s == 1 ? "satelit" : "hartă"));
		closeSheet();
	}

	private void layer(int k) {
		if (k == MapView.L_RAIN && m.layer() != MapView.L_RAIN && !m.rainNear()) {
			if (m.gridKnown()) toast(Tr.t("It is not raining on the map now nor in the next 2 hours. The Rain button turns on by itself when rain comes.", "Nu plouă în zona hărții acum și nici în următoarele 2 ore. Butonul Ploi se activează singur când vine ploaia."));
			else toast(Tr.t("Checking for rain on the map…", "Se verifică ploaia în zona hărții…"));
			m.wantGrid();
			return;
		}
		stopPlay(true);
		m.setLayer(k);
		Fetcher.prefs(c).edit().putInt(key + "Layer", k).apply();
		Log.i(c, tag, "hartă: strat " + (k == MapView.L_NONE ? "oprit" : k == MapView.L_CLOUD ? "nori" : k == MapView.L_TEMP ? "temperaturi" : "ploi"));
		closeSheet();
		bars();
	}

	// --- The hours' bar with ▶ ---------------------------------------------------------------------

	private Hours bar;
	private int barBottom, barSide, barRight;
	private boolean playing;

	/** v2.260: while a weather layer is on, the hours' bar floats at the bottom of the map (BOTTOM, SIDE: margins). */
	void hoursBar(int bottom, int side, int right) {
		barBottom = bottom;
		barSide = side;
		barRight = right;
		final Runnable prev = m.onGrid2;
		m.onGrid2 = new Runnable() {
			public void run() {
				if (prev != null) prev.run();
				bars();
			}
		};
		bars();
	}

	/** Shows or hides the bar after a change of the layer (also when the map's own box changed it). */
	void bars() {
		boolean layerOn = barBottom > 0 && m.layer() != MapView.L_NONE;
		boolean want = layerOn && m.hours() != null && m.hours().length > 1;
		// v2.270 (Viorel 30.11, machetele 01-04): one row at the bottom: the compact legend at the left, the hours
		// at the right, 54 dp high; in landscape as wide as in portrait.
		android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
		int scr = Math.min(dm.widthPixels, dm.heightPixels);
		int bw = box.getWidth() > 0 ? box.getWidth() : dm.widthPixels;
		int gap = px(8), total = Math.min(scr - 2 * barSide, bw - barSide - barRight), half = (total - gap) / 2;
		if (layerOn) {
			m.legLeft = barSide;
			m.legW = half;
			m.legH = px(54);
			m.legBottom = barBottom;
		} else m.legW = 0;
		m.legendLift = 0;
		if (!want) {
			if (bar != null) {
				stopPlay(true);
				box.removeView(bar);
				bar = null;
			}
			m.invalidate();
			return;
		}
		FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(half, px(54), Gravity.BOTTOM | Gravity.LEFT);
		lp.setMargins(barSide + half + gap, 0, 0, barBottom);
		if (bar == null) {
			bar = new Hours(c);
			box.addView(bar, lp);
		} else bar.setLayoutParams(lp);
		m.invalidate();
		bar.invalidate();
	}

	private final Runnable step = new Runnable() {
		public void run() {
			String[] hs = m.hours();
			if (!playing || hs == null || hs.length < 2 || m.layer() == MapView.L_NONE) {
				stopPlay(true);
				return;
			}
			int k = m.frame() + 1;
			if (k >= hs.length) k = 0;
			m.setFrame(k);
			if (bar != null) bar.invalidate();
			ui.postDelayed(this, k == hs.length - 1 ? 2000 : 1000);
		}
	};

	private void play() {
		if (playing) {
			stopPlay(true);
			Log.i(c, tag, "hartă: redarea orelor oprită");
			return;
		}
		playing = true;
		m.setFrame(0);
		ui.removeCallbacks(step);
		ui.postDelayed(step, 1000);
		if (bar != null) bar.invalidate();
		Log.i(c, tag, "hartă: redarea orelor");
	}

	private void stopPlay(boolean now) {
		ui.removeCallbacks(step);
		playing = false;
		if (now) m.setFrame(-1);
		if (bar != null) bar.invalidate();
	}

	/** The bar: ▶ / ❚❚ at the left, the hours with ticks, filled up to the hour shown, its time under the marker. */
	private final class Hours extends View {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final RectF r = new RectF();

		Hours(Context c) {
			super(c);
			setContentDescription(Tr.t("Play the hours", "Redă orele"));
		}

		private float x0() {
			return px(56);
		}

		private float x1() {
			return getWidth() - px(14);
		}

		@Override
		protected void onDraw(Canvas cv) {
			String[] hs = m.hours();
			if (hs == null || hs.length < 2) return;
			int w = getWidth(), h = getHeight();
			r.set(0, 0, w, h);
			Glass.drawPanel(cv, p, r, h / 2f, dark, dp);
			int ink = Theme.ink(dark), dim = Theme.dim(dark), acc = Theme.swatch(Theme.pal, dark);
			// ▶ / ❚❚ in a disc.
			float cx = px(28), cy = h / 2f, rr = px(19);
			p.setStyle(Paint.Style.FILL);
			p.setColor(acc);
			cv.drawCircle(cx, cy, rr, p);
			p.setColor(Theme.onAcc(dark));
			if (playing) {
				cv.drawRect(cx - px(7), cy - px(7), cx - px(2.5f), cy + px(7), p);
				cv.drawRect(cx + px(2.5f), cy - px(7), cx + px(7), cy + px(7), p);
			} else {
				android.graphics.Path t = new android.graphics.Path();
				t.moveTo(cx - px(5), cy - px(8));
				t.lineTo(cx + px(9), cy);
				t.lineTo(cx - px(5), cy + px(8));
				t.close();
				cv.drawPath(t, p);
			}
			int n = hs.length, now = m.hourNow(), f = m.frame() < 0 ? now : m.frame();
			float a = x0(), b = x1(), y = h * 0.36f;
			p.setStrokeCap(Paint.Cap.ROUND);
			p.setStrokeWidth(px(4));
			p.setColor(Glass.alpha(ink, 0.18f));
			cv.drawLine(a, y, b, y, p);
			float fx = a + (b - a) * Math.max(0, f) / (n - 1);
			p.setColor(acc);
			cv.drawLine(a, y, fx, y, p);
			p.setStrokeWidth(px(1.5f));
			for (int k = 0; k < n; k++) {
				float x = a + (b - a) * k / (n - 1);
				p.setColor(k == now ? ink : Glass.alpha(ink, 0.35f));
				cv.drawLine(x, y + px(5), x, y + px(k == now ? 10 : 8), p);
			}
			p.setStyle(Paint.Style.FILL);
			p.setColor(acc);
			cv.drawCircle(fx, y, px(7), p);
			p.setColor(Theme.page(dark));
			cv.drawCircle(fx, y, px(3), p);
			p.setTypeface(Fonts.bold(getContext()));
			p.setTextSize(px(11.5f));
			p.setTextAlign(Paint.Align.LEFT);
			p.setColor(dim);
			float ty = h - px(9);
			cv.drawText(hs[0], a - px(4), ty, p);
			p.setTextAlign(Paint.Align.RIGHT);
			cv.drawText(hs[n - 1], b + px(4), ty, p);
			p.setTextAlign(Paint.Align.CENTER);
			p.setColor(ink);
			String lab = f == now && m.frame() < 0 ? Tr.t("now", "acum") : hs[Math.max(0, f)];
			float lx = Math.max(a + px(44), Math.min(b - px(44), fx));
			cv.drawText(lab, lx, ty, p);
		}

		@Override
		public boolean onTouchEvent(MotionEvent e) {
			String[] hs = m.hours();
			if (hs == null || hs.length < 2) return false;
			if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
			if (e.getAction() != MotionEvent.ACTION_UP && e.getAction() != MotionEvent.ACTION_MOVE) return true;
			float x = e.getX();
			if (x < px(52)) {
				if (e.getAction() == MotionEvent.ACTION_UP) play();
				return true;
			}
			int n = hs.length;
			int k = Math.round((x - x0()) / (x1() - x0()) * (n - 1));
			k = Math.max(0, Math.min(n - 1, k));
			stopPlay(false);
			m.setFrame(k == m.hourNow() ? -1 : k);
			invalidate();
			return true;
		}
	}
}
