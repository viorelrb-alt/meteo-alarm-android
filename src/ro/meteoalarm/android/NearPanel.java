package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.OffMap;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.Warnings;

/**
 * v2.310 (Viorel 24.12): on the map drawn without internet, the compass's help to the nearest
 * locality: the small dial with the three houses and the arrow, and the card with the name, the
 * distance and the direction (in a straight line, not a route).
 */
final class NearPanel {
	private final Activity c;
	private final MapView map;
	private final Cities cities;
	private final boolean dark, imperial;
	private final float dp, ts;
	/** The card (at the bottom) and the dial (at the top left). */
	final LinearLayout card;
	final Dial dial;
	private final Heading heading;
	private Location me;
	private double la0 = Double.NaN, lo0 = Double.NaN;
	private int lists = -1, picked;
	private List<CompassPanel.Town> near = new ArrayList<CompassPanel.Town>();
	/** The houses are on the map too. */
	private boolean tied;
	private Arrow arrow;
	private String shown = "";

	NearPanel(Activity c, MapView map, Cities cities, boolean dark, float ts) {
		this.c = c;
		this.map = map;
		this.cities = cities;
		this.dark = dark;
		this.ts = ts;
		dp = c.getResources().getDisplayMetrics().density;
		imperial = Region.imperial(c, null);
		card = new LinearLayout(c);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setPadding(px(16), px(12), px(16), px(12));
		card.setBackground(box(Glass.alpha(Theme.page(dark), 0.97f), 22, Glass.edge(dark), 1));
		card.setVisibility(View.GONE);
		card.setClickable(true);
		dial = new Dial(c);
		dial.setVisibility(View.GONE);
		heading = new Heading(c, new Runnable() {
			public void run() {
				dial.invalidate();
				if (arrow != null) arrow.invalidate();
			}
		});
	}

	private int px(float v) {
		return Math.round(v * dp);
	}

	private GradientDrawable box(int fill, float r, int stroke, float w) {
		GradientDrawable d = new GradientDrawable();
		d.setColor(fill);
		d.setCornerRadius(r * dp);
		d.setStroke(Math.max(1, px(w)), stroke);
		return d;
	}

	void stop() {
		heading.listen(false);
	}

	/** The phone's position: the three nearest localities, looked up again after 50 m or when a list came. */
	void at(Location l) {
		me = l;
		if (l == null) return;
		double la = l.getLatitude(), lo = l.getLongitude();
		if (lists == Places.version && !Double.isNaN(la0) && CompassPanel.km(la0, lo0, la, lo) < 0.05) return;
		la0 = la;
		lo0 = lo;
		lists = Places.version;
		List<Cities.City> all = new ArrayList<Cities.City>(Places.nearest(c, la, lo, 6));
		all.addAll(cities.nearest(la, lo, 6));
		List<CompassPanel.Town> t = new ArrayList<CompassPanel.Town>();
		for (Cities.City x : all) if (x.lat != 0 || x.lon != 0) t.add(new CompassPanel.Town(x, la, lo));
		java.util.Collections.sort(t, new java.util.Comparator<CompassPanel.Town>() {
			public int compare(CompassPanel.Town a, CompassPanel.Town b) {
				return Double.compare(a.km, b.km);
			}
		});
		near = new ArrayList<CompassPanel.Town>();
		for (CompassPanel.Town x : t) {
			boolean dup = false;
			for (CompassPanel.Town y : near) dup |= Warnings.fold(y.name).equals(Warnings.fold(x.name)) && CompassPanel.km(x.lat, x.lon, y.lat, y.lon) < 5;
			if (!dup && near.size() < 3) near.add(x);
		}
		picked = 0;
		if (tied) map.setNear(near);
	}

	private String dist(double km) {
		if (imperial) return String.format(java.util.Locale.US, "%.1f mi", km / 1.609344).replace('.', Tr.dot());
		return (km < 10 ? String.format(java.util.Locale.US, "%.1f", km) : Long.toString(Math.round(km))).replace('.', Tr.dot()) + " km";
	}

	/** Draws the panel again: SHOW = nothing else is open over the map. */
	void update(boolean show) {
		boolean on = show && map.isDrawn() && me != null && !near.isEmpty();
		CompassPanel.Town first = near.isEmpty() ? null : near.get(0);
		// In a town: its kept streets are under the phone, or it is less than 1 km away.
		String in = null;
		OffMap u = on ? map.under() : null;
		if (u != null && u.type == OffMap.TOWN && u.covers(me.getLatitude(), me.getLongitude())) in = u.name;
		else if (on && first.km < 1) in = first.name;
		boolean far = map.zoom() < 9.5, full = on && in == null && !far;
		dial.setVisibility(full ? View.VISIBLE : View.GONE);
		heading.listen(full);
		if (full != tied) {
			tied = full;
			map.setNear(full ? near : null);
		}
		card.setVisibility(on ? View.VISIBLE : View.GONE);
		if (!on) {
			shown = "";
			return;
		}
		String gps = "GPS " + CompassPanel.coord(me.getLatitude(), true) + ", " + CompassPanel.coord(me.getLongitude(), false) + (me.hasAccuracy() ? " · ±" + Math.round(me.getAccuracy()) + " m" : "");
		String is = in + far + picked + gps + near.size() + first.name + dist(first.km);
		if (is.equals(shown)) return;
		shown = is;
		card.removeAllViews();
		arrow = null;
		if (!full) {
			card.addView(text(in != null ? Tr.t("You are in ", "Ești în ") + in : Tr.t("You are near ", "Ești lângă ") + first.name, 18, true, false));
			String b = Tr.t("The blue dot comes from the GPS", "Punctul albastru vine de la GPS");
			if (in == null) {
				b = dist(first.km);
				for (int i = 1; i < near.size(); i++) b += " · " + near.get(i).name + " " + dist(near.get(i).km);
			}
			card.addView(text(b, 14.5f, false, true));
			return;
		}
		final CompassPanel.Town t = near.get(Math.min(picked, near.size() - 1));
		String way = CompassPanel.dir8(t.bearing) + " " + Math.round(t.bearing) + "°";
		LinearLayout top = new LinearLayout(c);
		top.setGravity(Gravity.CENTER_VERTICAL);
		arrow = new Arrow(c);
		top.addView(arrow, new LinearLayout.LayoutParams(px(52), px(52)));
		LinearLayout tx = new LinearLayout(c);
		tx.setOrientation(LinearLayout.VERTICAL);
		tx.setPadding(px(12), 0, 0, 0);
		tx.addView(text(picked == 0 ? Tr.t("The nearest locality", "Cea mai apropiată localitate") : Tr.t("Towns", "Localități"), 14, false, true));
		TextView nm = text(t.name, 21, true, false);
		nm.setMaxLines(2);
		tx.addView(nm);
		tx.addView(text(dist(t.km) + " · " + way, 16, true, false));
		top.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
		top.setContentDescription(t.name + ", " + dist(t.km) + ", " + way);
		card.addView(top);
		LinearLayout row = new LinearLayout(c);
		for (int i = 0; i < near.size(); i++) {
			final int k = i;
			LinearLayout ch = new LinearLayout(c);
			ch.setGravity(Gravity.CENTER_VERTICAL);
			ch.setPadding(px(7), px(5), px(5), px(5));
			ch.setMinimumHeight(px(48));
			ch.setBackground(box(i == picked ? Glass.alpha(Theme.accent(dark), 0.12f) : 0, 14, i == picked ? Theme.accent(dark) : Glass.edge(dark), i == picked ? 2 : 1));
			ch.addView(new House(c, CompassPanel.TOWN_COL[i]), new LinearLayout.LayoutParams(px(20), px(20)));
			LinearLayout w = new LinearLayout(c);
			w.setOrientation(LinearLayout.VERTICAL);
			w.setPadding(px(5), 0, 0, 0);
			TextView a = text(near.get(i).name, 13, true, false);
			a.setSingleLine(true);
			a.setEllipsize(TextUtils.TruncateAt.END);
			w.addView(a);
			w.addView(text(dist(near.get(i).km), 12.5f, false, true));
			ch.addView(w, new LinearLayout.LayoutParams(0, -2, 1));
			ch.setContentDescription(near.get(i).name + ", " + dist(near.get(i).km) + ", " + CompassPanel.dir8(near.get(i).bearing));
			ch.setSelected(i == picked);
			ch.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					picked = k;
					update(true);
					dial.invalidate();
				}
			});
			LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1);
			if (i > 0) l.leftMargin = px(6);
			row.addView(ch, l);
		}
		LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
		rl.setMargins(0, px(10), 0, px(8));
		card.addView(row, rl);
		card.addView(text(gps + "\n" + Tr.t("Straight line, not a route.", "Linie dreaptă, nu traseu."), 13, false, true));
	}

	private TextView text(String s, float sp, boolean bold, boolean dim) {
		TextView t = new TextView(c);
		t.setText(s);
		t.setTextColor(dim ? Theme.dim(dark) : Theme.ink(dark));
		t.setTypeface(Fonts.of(c, bold));
		TextSize.size(t, sp, ts);
		return t;
	}

	/** An arrow toward A degrees (0 = up) of length S at X, Y. */
	private static void arrow(Canvas cv, Paint p, float x, float y, float s, double a, int color) {
		cv.save();
		cv.rotate((float) a, x, y);
		Path h = new Path();
		h.moveTo(x, y - s / 2);
		h.lineTo(x + s * 0.36f, y);
		h.lineTo(x + s * 0.14f, y);
		h.lineTo(x + s * 0.14f, y + s / 2);
		h.lineTo(x - s * 0.14f, y + s / 2);
		h.lineTo(x - s * 0.14f, y);
		h.lineTo(x - s * 0.36f, y);
		h.close();
		p.setStyle(Paint.Style.FILL);
		p.setColor(color);
		cv.drawPath(h, p);
		cv.restore();
	}

	private float head() {
		return Float.isNaN(heading.deg) ? 0 : heading.deg;
	}

	/** The card's arrow in its disc. */
	private final class Arrow extends View {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

		Arrow(Context c) {
			super(c);
		}

		@Override
		protected void onDraw(Canvas cv) {
			float r = Math.min(getWidth(), getHeight()) / 2f;
			p.setStyle(Paint.Style.FILL);
			p.setColor(Glass.alpha(Theme.accent(dark), 0.10f));
			cv.drawCircle(r, r, r, p);
			if (picked < near.size()) arrow(cv, p, r, r, r * 1.25f, near.get(picked).bearing - head(), CompassPanel.TOWN_COL[picked]);
		}
	}

	private static final class House extends View {
		private final int col;
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

		House(Context c, int col) {
			super(c);
			this.col = col;
		}

		@Override
		protected void onDraw(Canvas cv) {
			CompassPanel.houseMark(cv, p, getWidth() / 2f, getHeight() / 2f, getWidth() / 2f, col, 0xFFFFFFFF);
		}
	}

	/** The small compass dial: the letters turn with the phone, the houses on the rim, the arrow to the picked one. */
	final class Dial extends View {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

		Dial(Context c) {
			super(c);
			setContentDescription(Tr.t("Big compass", "Busola mare"));
		}

		@Override
		protected void onDraw(Canvas cv) {
			float cx = getWidth() / 2f, cy = getHeight() / 2f, r = cx - px(13);
			p.setStyle(Paint.Style.FILL);
			p.setColor(Glass.alpha(Theme.page(dark), 0.92f));
			cv.drawCircle(cx, cy, r, p);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(1.5f * dp);
			p.setColor(Theme.dim(dark));
			cv.drawCircle(cx, cy, r, p);
			for (int i = 0; i < 12; i++) {
				double a = Math.toRadians(i * 30 - head());
				float sx = (float) Math.sin(a), cs = (float) -Math.cos(a);
				cv.drawLine(cx + sx * r, cy + cs * r, cx + sx * (r - 5 * dp), cy + cs * (r - 5 * dp), p);
			}
			p.setStyle(Paint.Style.FILL);
			p.setTextAlign(Paint.Align.CENTER);
			p.setTypeface(Fonts.bold(c));
			p.setTextSize(13 * dp);
			String[] d = Tr.dirs8();
			for (int i = 0; i < 4; i++) {
				double a = Math.toRadians(i * 90 - head());
				p.setColor(i == 0 ? Theme.accent(dark) : Theme.ink(dark));
				cv.drawText(d[i * 2], cx + (float) Math.sin(a) * r * 0.66f, cy - (float) Math.cos(a) * r * 0.66f + 4.6f * dp, p);
			}
			// The mark at the top: the way the phone points.
			Path t = new Path();
			t.moveTo(cx, cy - r + 2 * dp);
			t.lineTo(cx - 6 * dp, cy - r - 8 * dp);
			t.lineTo(cx + 6 * dp, cy - r - 8 * dp);
			t.close();
			p.setColor(Theme.ink(dark));
			cv.drawPath(t, p);
			int n = near.size();
			if (n == 0) return;
			double[] a = new double[n];
			for (int i = 0; i < n; i++) a[i] = near.get(i).bearing;
			CompassPanel.spread(a, Math.toDegrees(2 * 9.5f * dp * 1.15f / r));
			for (int i = n - 1; i >= 0; i--) {
				double b = Math.toRadians(a[i] - head());
				float x = cx + (float) Math.sin(b) * r, y = cy - (float) Math.cos(b) * r;
				p.setColor(Theme.page(dark));
				cv.drawCircle(x, y, 11 * dp, p);
				CompassPanel.houseMark(cv, p, x, y, 9.5f * dp, CompassPanel.TOWN_COL[i], 0xFFFFFFFF);
			}
			if (picked < n) arrow(cv, p, cx, cy, r * 0.72f, near.get(picked).bearing - head(), CompassPanel.TOWN_COL[picked]);
		}
	}
}
