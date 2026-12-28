package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

/**
 * v2.170 (Viorel): the weather map at the end of the main screen's page. v2.190: the detailed
 * OpenStreetMap at street level round the screen's exact place (GPS or saved), with one weather layer (clouds, temperatures or
 * rain) and its legend, drawn off the screen into a picture that the page shows ("live:wxmap"). It
 * does not move with the finger, so the page scrolls as before.
 */
final class WxMap {
	static final String PIC = "live:wxmap";
	private final Context ctx;
	private final Runnable onPic;
	private final Handler ui = new Handler(Looper.getMainLooper());
	private MapView m;
	private int w, h, r;
	private double lat = Double.NaN, lon = Double.NaN;
	private int darkSet = -1;
	private boolean queued, drawing;

	WxMap(Context ctx, Runnable onPic) {
		this.ctx = ctx;
		this.onPic = onPic;
	}

	/** The map W x H pixels with corners R, round LA, LO, in the dark theme or not, the layer K (0 none). */
	void set(int w, int h, int r, double la, double lo, boolean dark, boolean imperial, int k) {
		set(w, h, r, la, lo, null, dark, imperial, k);
	}

	private double[] poly;
	/** v2.270: the compact legend's box as parts of the map's width (Screen.wxLeg), null = the usual legend. */
	float[] leg;
	/** v2.280 (Viorel 01.12): a split parcel's lines and its subparcels' colours (null: not split). */
	java.util.List<double[]> cuts;
	java.util.List<double[]> parts;
	int[] cols;
	private String splitSig = "";
	/** v2.280 (Viorel 01.12): the map's look (MapView.setStyle: 0 map, 1 satellite). */
	int style;

	/** v2.200 (Viorel): POLY = a parcel's corners: the map shows the parcel with its outline. */
	void set(int w, int h, int r, double la, double lo, double[] poly, boolean dark, boolean imperial, int k) {
		set(w, h, r, la, lo, poly, dark, imperial, k, null, false);
	}

	/** v2.240 (Viorel 2026-11-30): the phone's real position ME (null = unknown), and whether the map is centred on it. */
	private double meLa = Double.NaN, meLo = Double.NaN;
	private float meAcc;
	private boolean onMe;

	void set(int w, int h, int r, double la, double lo, double[] poly, boolean dark, boolean imperial, int k, android.location.Location me, boolean centreOnMe) {
		if (w <= 0 || h <= 0 || Double.isNaN(la)) return;
		if (m == null) {
			m = new MapView(ctx);
			// v2.190 (Viorel): the detailed OpenStreetMap (as for the parcels), no big names, the layer lighter.
			m.setNames(false);
			m.townNames = false;
			m.layerFade = 0.6f;
			m.onChange = new Runnable() {
				public void run() {
					if (!drawing) later();
				}
			};
			m.setOnGrid(new Runnable() {
				public void run() {
					later();
				}
			});
		}
		boolean again = false;
		if (w != this.w || h != this.h || r != this.r) {
			this.w = w;
			this.h = h;
			this.r = r;
			m.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
			m.layout(0, 0, w, h);
			again = true;
		}
		if (darkSet != (dark ? 1 : 0)) {
			darkSet = dark ? 1 : 0;
			m.setDark(dark);
			m.setNight(dark);
			again = true;
		}
		// v2.200: NaN (the first time) compares false, so the map stayed on its default place (Călărași).
		// v2.240: centred on the phone: the map's middle is the phone (no town pin there).
		boolean useMe = centreOnMe && me != null;
		if (useMe) {
			la = me.getLatitude();
			lo = me.getLongitude();
		}
		double nLa = me == null ? Double.NaN : me.getLatitude(), nLo = me == null ? Double.NaN : me.getLongitude();
		float nAcc = me == null || !me.hasAccuracy() ? 0 : me.getAccuracy();
		// the dot moves only for a step of more than ~15 m or a clearly other accuracy (fewer pictures, less battery)
		boolean meMoved = Double.isNaN(nLa) != Double.isNaN(meLa) || !Double.isNaN(nLa) && (Math.abs(nLa - meLa) > 1.5e-4 || Math.abs(nLo - meLo) > 2e-4 || Math.abs(nAcc - meAcc) > Math.max(10, meAcc / 3));
		if (meMoved || useMe != onMe) {
			meLa = nLa;
			meLo = nLo;
			meAcc = nAcc;
			m.setMe(nLa, nLo, nAcc, me == null ? 0 : me.getTime());
			m.centrePin = !useMe;
			if (useMe != onMe) lat = Double.NaN; // centre again
			onMe = useMe;
			again = true;
		}
		StringBuilder sig = new StringBuilder();
		if (cuts != null) for (double[] c : cuts) sig.append(java.util.Arrays.toString(c));
		if (parts != null) for (double[] c : parts) sig.append(java.util.Arrays.toString(c));
		if (cols != null) sig.append(java.util.Arrays.toString(cols));
		if (!sig.toString().equals(splitSig)) {
			splitSig = sig.toString();
			again = true;
		}
		if (Double.isNaN(lat) || (useMe ? Math.abs(la - lat) > 1.5e-4 || Math.abs(lo - lon) > 2e-4 : Math.abs(la - lat) > 1e-4 || Math.abs(lo - lon) > 1e-4) || !java.util.Arrays.equals(poly, this.poly) || again) {
			lat = la;
			lon = lo;
			this.poly = poly == null ? null : poly.clone();
			if (poly != null && poly.length >= 6) {
				// the parcel: its pin and outline, fitted under the layer buttons and above the legend
				MapView.Pin pin = new MapView.Pin(-1, la, lo, "");
				pin.poly = poly;
				pin.cuts = cuts;
				pin.parts = parts;
				pin.cols = cols;
				java.util.List<MapView.Pin> ps = new java.util.ArrayList<MapView.Pin>();
				ps.add(pin);
				m.setPins(ps, null);
				float dp = ctx.getResources().getDisplayMetrics().density;
				m.fitCorners(poly, la, lo, 24 * dp, 70 * dp, 24 * dp, 110 * dp);
			} else {
				m.setPins(null, null);
				m.setZoom(15); // v2.190: the streets round the exact place
				m.center(la, lo);
			}
			again = true;
		}
		m.setImperial(imperial);
		// v2.242: room for the hours' bar (112 + 16 + 8 of the screen's units, R = 24.5 of them) under the legend.
		float lift = k > 0 ? r / 24.5f * 136 - 22 * ctx.getResources().getDisplayMetrics().density : 0;
		// v2.270 (Viorel 30.11, macheta 04): the compact legend at the bottom left, beside the hours.
		if (leg != null && leg[1] > 0) {
			lift = 0;
			float nl = leg[0] * w, nw = leg[1] * w, nh = leg[2] * w, nb = leg[3] * w;
			if (Math.abs(m.legW - nw) > 0.5f || Math.abs(m.legH - nh) > 0.5f || Math.abs(m.legLeft - nl) > 0.5f || Math.abs(m.legBottom - nb) > 0.5f) {
				m.legLeft = nl;
				m.legW = nw;
				m.legH = nh;
				m.legBottom = nb;
				again = true;
			}
		}
		boolean thin = leg != null && leg.length > 4 && leg[4] > 0;
		if (m.legThin != thin) {
			m.legThin = thin;
			again = true;
		}
		if (m.style() != style) {
			m.setStyle(style);
			again = true;
		}
		if (Math.abs(m.legendLift - lift) > 0.5f) {
			m.legendLift = lift;
			again = true;
		}
		if (m.layer() != k) {
			m.setLayer(k);
			again = true;
		} else m.wantGrid();
		if (again) later();
	}

	/** v2.240: the precipitation layer's name: Snow when it snows. */
	void snow(boolean on) {
		if (m == null || m.snow == on) return;
		m.snow = on;
		later();
	}

	int layer() {
		return m == null ? 0 : m.layer();
	}

	boolean rainNear() {
		return m != null && m.rainNear();
	}

	boolean gridKnown() {
		return m != null && m.gridKnown();
	}

	/** v2.180 (Viorel): the hours of the animation (null while unknown), the current one's place, the hour shown (-1 now). */
	String[] hours() {
		return m == null ? null : m.hours();
	}

	int hourNow() {
		return m == null ? -1 : m.hourNow();
	}

	int frame() {
		return m == null ? -1 : m.frame();
	}

	/** Shows hour K (-1: now) and makes a new picture. */
	void frame(int k) {
		if (m == null || m.frame() == k) return;
		m.setFrame(k);
		later();
	}

	/** v2.280: the hours do not start from the current hour (or are unknown). */
	boolean hoursOld() {
		return m == null || m.hoursOld();
	}

	/** v2.280: new values now (Play pressed with old hours). */
	void refreshNow() {
		if (m != null) m.refreshNow();
	}

	/** Asks for new values when they are old (the screen came back). */
	void refresh() {
		if (m != null) m.wantGrid();
	}

	private void later() {
		if (queued) return;
		queued = true;
		ui.postDelayed(draw, 150);
	}

	private final Runnable draw = new Runnable() {
		public void run() {
			queued = false;
			if (m == null || w <= 0 || h <= 0) return;
			Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
			Canvas c = new Canvas(b);
			Path p = new Path();
			p.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW);
			c.clipPath(p);
			drawing = true;
			try {
				m.draw(c);
			} finally {
				drawing = false;
			}
			// The old picture is left to the collector (the screen may still hold it).
			AndroidGfx.live.put(PIC, b);
			onPic.run();
		}
	};
}
