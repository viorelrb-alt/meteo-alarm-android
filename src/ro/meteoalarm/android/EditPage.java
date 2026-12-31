package ro.meteoalarm.android;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.001 (Viorel, mockups 6–8): the pencil of a parcel: its name, its outline (moved on the
 * map), the sowing date, the area (from the corners), the crop picked from a list ordered by the
 * sowing date's season ("Another crop…" with its type), a warning for a crop out of season, and
 * the thresholds the statistics use.
 */
final class EditPage {
	interface Host {
		void close();

		void save(Parcels.Parcel p);

		void map(Parcels.Parcel p);

		/** v2.280: the split of parcel P (the crops ST as edited; they come back to this page). */
		void split(Parcels.Parcel p, ro.meteoalarm.android.core.Crops.State st);
	}

	private final Activity a;
	private final Host host;
	private final StatsPage fmt;
	private final boolean dark;
	private final float dp, fs;
	/** v2.010: the texts' factor for the page's width (412 dp = 1; smaller phones a little less). */
	private float wk = 1;
	private final int ink, dim, accent, G, Y;
	private FrameLayout root;
	/** The parcel as edited (saved only with Save). */
	Parcels.Parcel p;
	private EditText name;
	/** v2.020: the texts that follow the typed coordinates, and the satellite view. */
	private FitText areaV, outlineT;
	private MapView mini;

	EditPage(Activity a, Host host, StatsPage fmt, boolean dark) {
		this.a = a;
		this.host = host;
		this.fmt = fmt;
		this.dark = dark;
		dp = a.getResources().getDisplayMetrics().density;
		fs = TextSize.get(a);
		ink = Theme.ink(dark);
		dim = Theme.dim(dark);
		accent = Theme.accent(dark);
		G = dark ? 0xFF22C55E : 0xFF16A34A;
		Y = dark ? 0xFFF59E0B : 0xFFD97706;
	}

	private void widthK() {
		android.content.res.Configuration c = a.getResources().getConfiguration();
		float w = Math.min(c.screenWidthDp, TextSize.tablet(a) ? 720 : 600);
		wk = Math.max(0.82f, Math.min(1f, w / 412f));
	}

	private int px(float v) {
		return Math.round(v * dp);
	}

	/** v2.010: a text that never breaks a word (its size goes down instead), sized for the page's width. */
	private FitText tv(String s, float sp, boolean bold, int color) {
		FitText t = new FitText(a, 1000, 0.7f);
		t.setText(s);
		t.setTextSize(sp * fs * wk);
		t.setTypeface(Fonts.of(t.getContext(), bold));
		t.setTextColor(color);
		t.setIncludeFontPadding(false);
		return t;
	}

	private TextView caps(String s, int color) {
		FitText t = tv(s.toUpperCase(Locale.getDefault()), 12.5f, true, color);
		t.setLetterSpacing(0.06f);
		t.one(0.6f);
		return t;
	}

	private LinearLayout col() {
		LinearLayout l = new LinearLayout(a);
		l.setBaselineAligned(false);
		l.setOrientation(LinearLayout.VERTICAL);
		return l;
	}

	private LinearLayout row() {
		LinearLayout l = new LinearLayout(a);
		l.setBaselineAligned(false);
		l.setGravity(Gravity.CENTER_VERTICAL);
		return l;
	}

	private LinearLayout card() {
		LinearLayout c = col();
		c.setBackground(Glass.cardBg(dark, px(16), dp));
		c.setPadding(px(14), px(12), px(14), px(12));
		return c;
	}

	private LinearLayout.LayoutParams wide(int top) {
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp.topMargin = px(top);
		return lp;
	}

	private TextView pill(String s, boolean main, View.OnClickListener l) {
		FitText t = tv(s, 15, true, main ? Theme.onPastel(dark) : ink);
		t.setGravity(Gravity.CENTER);
		t.setPadding(px(16), px(10), px(16), px(10));
		t.setBackground(main ? Glass.pill(Theme.pastel(dark), 0, px(22), dp) : Glass.pill(Glass.disc(dark), Glass.edge(dark), px(22), dp));
		t.setOnClickListener(l);
		return t;
	}

	private View section(String title, String right) {
		LinearLayout r = row();
		r.setPadding(0, px(18), 0, px(8));
		r.addView(caps(title, dim));
		View line = new View(a);
		line.setBackgroundColor(Glass.edge(dark));
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Math.max(1, px(1)), 1);
		lp.leftMargin = px(10);
		lp.rightMargin = right != null ? px(10) : 0;
		r.addView(line, lp);
		if (right != null) r.addView(tv(right, 12.5f, false, dim));
		return r;
	}

	/** The page of parcel P (a copy is edited) in ROOT. */
	void show(FrameLayout root, Parcels.Parcel src) {
		widthK();
		this.root = root;
		if (p != null && p.id == src.id) keepName();
		if (p == null || p.id != src.id) {
			closeSheet();
			p = Parcels.Parcel.of(src.line());
			if (p == null) p = src;
			st = CropStore.state(a, src);
			st0 = st.copy();
			cs = st.subs.get(0);
		} else keepAll();
		if (cs == null || !st.subs.contains(cs)) cs = st.subs.get(0);
		draw();
	}

	private void draw() {
		final int y0 = UiKit.firstY(root); // v3.030.05 (Viorel 30.12): the page does not jump to the top at every tap
		UiKit.clearPage(root);
		LinearLayout page = col();
		LinearLayout top = row();
		top.setPadding(px(14), px(10), px(14), px(10));
		top.setBackground(Glass.panelBg(dark, 0, dp));
		View x = new View(a);
		x.setBackground(Glass.closeIcon(dark, dp));
		x.setContentDescription(Tr.t("Close", "Închide"));
		x.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				host.close();
			}
		});
		top.addView(x, new LinearLayout.LayoutParams(px(40), px(40)));
		FitText t = tv(Tr.t("Edit parcel", "Editează parcela"), 21, true, ink);
		t.one(0.6f);
		LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		tl.leftMargin = px(12);
		top.addView(t, tl);
		top.addView(pill("✓ " + Tr.t("Save", "Salvează"), true, new View.OnClickListener() {
			public void onClick(View v) {
				String n = name.getText().toString().trim();
				if (n.length() > 0) p.name = n;
				saveCrops();
				host.save(p);
			}
		}));
		page.addView(top);

		// v3.032 (Viorel 31.12): the phone sideways: two columns, the parcel on the left, its crops on the right; one column on the
		// half screen left beside a tutorial or the robot's phone.
		int w = Tour.pageW(a);
		boolean cols = w >= px(a.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 560 : 700); // a tablet upright too
		LinearLayout body = col();
		LinearLayout crops = cols ? col() : body;
		// The name: v2.020 (Viorel) only the name, on 2 rows when long.
		LinearLayout nc = card();
		name = new EditText(a);
		name.setText(p.name);
		name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		name.setHorizontallyScrolling(false);
		name.setMaxLines(2);
		name.setTextColor(ink);
		name.setTextSize(18 * fs * wk);
		name.setTypeface(Fonts.bold(name.getContext()));
		name.setBackground(null);
		name.setPadding(px(2), px(2), px(2), px(2));
		name.setContentDescription(Tr.t("Name", "Nume"));
		nc.addView(name);
		body.addView(Tour.mark(nc, "name"));

		// v2.280 (Viorel 01.12, mockup 01 ecranul 2): the area from the corners and the one declared.
		body.addView(section(Tr.t("Parcel information", "Informații parcelă"), null));
		LinearLayout two = new LinearLayout(a);
		two.setBaselineAligned(false);
		LinearLayout ac = card();
		ac.addView(caps(Tr.t("Area from the corners", "Suprafață din colțuri"), dim));
		areaV = tv(fmt.hectares(p.hectares()), 17, true, ink);
		areaV.one(0.6f);
		ac.addView(areaV, wide(6));
		two.addView(ac, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
		LinearLayout dc = card();
		dc.setBackground(Glass.pill(Glass.card(dark), accent, px(14), dp));
		dc.addView(caps(Tr.t("Declared area", "Suprafață declarată"), dim));
		declared = new EditText(a);
		declared.setText(Double.isNaN(st.declared) ? "" : ro.meteoalarm.android.core.Crops.num(st.declared).replace('.', ','));
		declared.setHint(Tr.t("ha, optional", "ha, opțional"));
		declared.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
		declared.setTextColor(ink);
		declared.setHintTextColor(dim);
		declared.setTextSize(17 * fs * wk);
		declared.setTypeface(Fonts.bold(a));
		declared.setBackground(null);
		declared.setPadding(0, px(4), 0, 0);
		declared.setSingleLine(true);
		declared.setContentDescription(Tr.t("Declared area, hectares", "Suprafață declarată, hectare"));
		dc.addView(declared);
		LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
		dl.leftMargin = px(10);
		two.addView(dc, dl);
		body.addView(Tour.mark(two, "area"));
		body.addView(TextSize.fixed(tv(Tr.t("The statistics use the declared area when there is one.", "Statisticile folosesc suprafața declarată, dacă există."), 13, false, dim), 13), wide(6));

		// v2.280: the split (mockup 02): its drawing, the subparcels and their areas, Split / Change.
		body.addView(section(Tr.t("Split", "Împărțire"), null));
		LinearLayout sc = card();
		LinearLayout sr = row();
		sr.addView(splitDrawing(), new LinearLayout.LayoutParams(px(64), px(52)));
		LinearLayout stc = col();
		FitText sn = tv(st.split() ? st.subs.size() + Tr.t(" subparcels", " subparcele") : Tr.t("Not split", "Neîmpărțită"), 16, true, ink);
		sn.one(0.6f);
		stc.addView(sn);
		StringBuilder sizes = new StringBuilder();
		if (st.split()) for (int k = 0; k < st.subs.size(); k++) {
			double ha = subHa(k);
			sizes.append(k > 0 ? " · " : "").append(ro.meteoalarm.android.core.Crops.code(p.name, st.subs.get(k).code, true)).append(' ')
					.append(Double.isNaN(ha) ? "" : String.format(Locale.ROOT, "%.2f", ha).replace('.', ','));
		} else sizes.append(Tr.t("one crop on the whole parcel", "o cultură pe toată parcela"));
		FitText ss = tv(sizes.toString(), 13, false, dim);
		ss.rows(2);
		stc.addView(ss, wide(3));
		LinearLayout.LayoutParams scl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		scl.leftMargin = px(12);
		sr.addView(stc, scl);
		sr.addView(pill(st.split() ? Tr.t("Change", "Modifică") : Tr.t("Split", "Împarte"), false, new View.OnClickListener() {
			public void onClick(View v) {
				keepAll();
				if (p.corners == null || p.corners.length < 6) {
					android.widget.Toast.makeText(a, Tr.t("Put the parcel's corners on the map first.", "Pune întâi colțurile parcelei pe hartă."), android.widget.Toast.LENGTH_LONG).show();
					return;
				}
				host.split(p, st);
			}
		}));
		sc.addView(sr);
		if (st.split()) {
			TextView join = pill(Tr.t("Join back", "Unește la loc"), false, new View.OnClickListener() {
				public void onClick(View v) {
					keepAll();
					joinAsk();
				}
			});
			sc.addView(join, wide(10));
		}
		body.addView(Tour.mark(sc, "split"));

		// v2.280: the crop of each subparcel: the crop, the variety, the sowing date, the harvest estimated from the degree-days.
		varieties.clear();
		for (int k = 0; k < st.subs.size(); k++) cropSection(crops, k);
		crops.addView(TextSize.fixed(tv(Tr.t("Changing a crop or a sowing date is written in the parcel's history; the earlier facts stay there.",
				"Schimbarea culturii sau a datei semănatului se scrie în istoricul parcelei; faptele de dinainte rămân acolo."), 12.5f, false, dim), 12.5f), wide(8));

		// v2.020 (Viorel): the parcel's coordinates: the outline, each point's GPS, the satellite view.
		body.addView(section(Tr.t("Parcel coordinates", "Coordonatele parcelei"), null));
		LinearLayout oc = card();
		int n = p.corners == null ? 0 : p.corners.length / 2;
		outlineT = tv(outline(), 15, true, ink);
		oc.addView(outlineT);
		oc.addView(TextSize.fixed(tv(Tr.t("On the map the corners move with a finger; + Point, Circle and the long press work there too. The weather comes from the parcel's centre.",
				"Pe hartă colțurile se mută cu degetul; + Punct, Cerc și apăsarea lungă merg tot acolo. Vremea vine din centrul parcelei."), 13, false, dim), 13), wide(4));
		// v2.022 (Viorel): no "Change on the map" button: a tap on the satellite view does it.
		body.addView(Tour.mark(oc, "coords"));
		if (n > 0) body.addView(points(), wide(12));
		// sideways the map stands under the only crop, so both columns end about level; under the points when the parcel is split
		(cols && st.subs.size() == 1 ? crops : body).addView(miniMap(), wide(12));
		ScrollView sv = new ScrollView(a);
		FrameLayout f = new FrameLayout(a);
		LinearLayout all = body;
		if (cols) {
			// the right column starts with its title: level with the name card, not lower
			crops.getChildAt(0).setPadding(0, 0, 0, px(8));
			all = new LinearLayout(a);
			all.setBaselineAligned(false);
			all.addView(body, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
			LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			rl.leftMargin = px(14);
			all.addView(crops, rl);
		}
		// v3.032: the page runs to the screen's edge; the room of the (?) button is at the end of what scrolls, not under the page
		all.setPadding(px(14), px(12), px(14), px(24 + HelpButton.ROOM));
		int most = px(cols ? 1200 : TextSize.tablet(a) ? 720 : 600);
		f.addView(all, new FrameLayout.LayoutParams(Math.min(w, most), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
		sv.addView(f);
		page.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
		Tour.put(root, page);
		UiKit.turnAll(root);
		UiKit.restoreY(sv, y0);
	}

	/** "5 corners · perimeter 2.61 km", or no corners yet. */
	private String outline() {
		int n = p.corners == null ? 0 : p.corners.length / 2;
		return n == 0 ? Tr.t("No corners yet: only the pin.", "Încă fără colțuri: doar acul.")
				: n + Tr.t(" corners · perimeter ", " colțuri · perimetru ") + fmt.km(p.perimeter());
	}

	private void toMap() {
		keepName();
		saveCrops();
		host.map(p);
	}

	/** Each point's name: on 4 corners where it stands from the middle (NV…), else its number and its direction. */
	private String[] pointNames() {
		double[] c = p.corners;
		int n = c.length / 2;
		double mla = 0, mlo = 0;
		for (int k = 0; k < n; k++) {
			mla += c[2 * k] / n;
			mlo += c[2 * k + 1] / n;
		}
		String[] eight = Tr.dirs8(), out = new String[n];
		double cos = Math.cos(Math.toRadians(mla));
		for (int k = 0; k < n; k++) {
			if (n == 4) {
				int q = c[2 * k] >= mla ? (c[2 * k + 1] < mlo ? 7 : 1) : (c[2 * k + 1] >= mlo ? 3 : 5);
				out[k] = eight[q];
			} else {
				double ang = Math.toDegrees(Math.atan2((c[2 * k + 1] - mlo) * cos, c[2 * k] - mla));
				out[k] = (k + 1) + " · " + eight[(int) Math.floor(((ang + 360 + 22.5) % 360) / 45) % 8];
			}
		}
		return out;
	}

	/** v2.020 (Viorel): the GPS of each point, typed in; the area, the outline and the map follow. */
	private View points() {
		LinearLayout box = card();
		box.addView(TextSize.fixed(tv(Tr.t("Tap a value and type another; the map follows.", "Atinge o valoare și scrie alta; harta se actualizează."), 13, false, dim), 13));
		LinearLayout head = row();
		head.addView(new View(a), new LinearLayout.LayoutParams(px(58), 1));
		TextView la = caps(Tr.t("Latitude", "Latitudine"), dim);
		head.addView(la, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		TextView lo = caps(Tr.t("Longitude", "Longitudine"), dim);
		LinearLayout.LayoutParams lol = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		lol.leftMargin = px(8);
		head.addView(lo, lol);
		box.addView(head, wide(10));
		String[] names = pointNames();
		for (int k = 0; k < names.length; k++) {
			LinearLayout r = row();
			FitText nm = tv(names[k], 14, false, dim);
			nm.one(0.6f);
			r.addView(nm, new LinearLayout.LayoutParams(px(58), ViewGroup.LayoutParams.WRAP_CONTENT));
			r.addView(field(2 * k, -90, 90), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
			LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			fl.leftMargin = px(8);
			r.addView(field(2 * k + 1, -180, 180), fl);
			box.addView(r, wide(8));
		}
		LinearLayout foot = row();
		TextView add = pill(Tr.t("+ Point", "+ Punct"), false, new View.OnClickListener() {
			public void onClick(View v) {
				addPoint();
			}
		});
		foot.addView(add);
		FitText ord = TextSize.fixed(tv(Tr.t("in the order on the map", "în ordinea de pe hartă"), 12.5f, false, dim), 12.5f);
		ord.one(0.6f);
		ord.setGravity(Gravity.RIGHT);
		LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		ol.leftMargin = px(10);
		foot.addView(ord, ol);
		box.addView(foot, wide(12));
		return box;
	}

	/** The field of value I of the corners (MIN…MAX). */
	private EditText field(final int i, final double min, final double max) {
		final EditText e = new EditText(a);
		e.setText(String.format(Locale.US, "%.5f", p.corners[i]));
		e.setSingleLine(true);
		e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
		e.setTextColor(ink);
		e.setTextSize(16 * fs * wk);
		e.setTypeface(Fonts.bold(e.getContext()));
		e.setPadding(px(10), px(8), px(8), px(8));
		e.setBackground(Glass.pill(Glass.disc(dark), Glass.edge(dark), px(10), dp));
		e.addTextChangedListener(new android.text.TextWatcher() {
			public void beforeTextChanged(CharSequence s, int st, int c, int af) {
			}

			public void onTextChanged(CharSequence s, int st, int b, int c) {
			}

			public void afterTextChanged(android.text.Editable s) {
				double v;
				try {
					v = Double.parseDouble(s.toString().replace(',', '.'));
				} catch (Exception x) {
					v = Double.NaN;
				}
				boolean ok = !Double.isNaN(v) && v >= min && v <= max;
				e.setTextColor(ok ? ink : 0xFFEF4444);
				if (!ok || p.corners == null || i >= p.corners.length) return;
				p.corners[i] = v;
				if (areaV != null) areaV.setText(fmt.hectares(p.hectares()));
				if (outlineT != null) outlineT.setText(outline());
				if (mini != null) mini.setCorners(p.corners, null);
			}
		});
		return e;
	}

	/** One more point (at most 12), in the middle of the longest side. */
	private void addPoint() {
		keepName();
		double[] c = p.corners;
		if (c == null) return;
		int n = c.length / 2;
		if (n >= 12) return;
		double cos = Math.cos(Math.toRadians(c[0]));
		int best = 0;
		double bl = -1;
		for (int k = 0; k < n; k++) {
			int q = (k + 1) % n;
			double d = Math.hypot(c[2 * q] - c[2 * k], (c[2 * q + 1] - c[2 * k + 1]) * cos);
			if (d > bl) {
				bl = d;
				best = k;
			}
		}
		int q = (best + 1) % n;
		double[] r = new double[2 * (n + 1)];
		for (int k = 0, j = 0; k < n; k++) {
			r[2 * j] = c[2 * k];
			r[2 * j + 1] = c[2 * k + 1];
			j++;
			if (k == best) {
				r[2 * j] = (c[2 * k] + c[2 * q]) / 2;
				r[2 * j + 1] = (c[2 * k + 1] + c[2 * q + 1]) / 2;
				j++;
			}
		}
		p.corners = r;
		Log.i(a, "FERMIER", "editare: punct adăugat (" + (n + 1) + " puncte)");
		draw();
	}

	/** v2.020 (Viorel): the parcel on the satellite map, zoomed on it; a tap opens the map to change it. */
	private View miniMap() {
		mini = new MapView(a);
		mini.setDark(dark);
		mini.setStyle(1);
		if (p.corners != null) mini.setCorners(p.corners, null);
		else mini.setMark(p.lat, p.lon);
		mini.center(p.lat, p.lon);
		mini.setZoom(16);
		final MapView m = mini;
		FrameLayout f = new FrameLayout(a) {
			float x0, y0;

			@Override
			public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
				return true;
			}

			@Override
			public boolean onTouchEvent(android.view.MotionEvent e) {
				if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
					x0 = e.getX();
					y0 = e.getY();
				} else if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP && Math.abs(e.getX() - x0) < px(10) && Math.abs(e.getY() - y0) < px(10)) toMap();
				return true;
			}

			@Override
			protected void onLayout(boolean ch, int l, int t, int r, int b) {
				super.onLayout(ch, l, t, r, b);
				if (ch) m.post(new Runnable() {
					public void run() {
						// v2.022: the whole parcel under the "satellite" label.
						m.fitCorners(p.corners, p.lat, p.lon, px(20), px(56), px(20), px(20));
					}
				});
			}
		};
		f.setClipToOutline(true);
		f.setOutlineProvider(new android.view.ViewOutlineProvider() {
			public void getOutline(View v, android.graphics.Outline o) {
				o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), px(16));
			}
		});
		f.addView(m, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		TextView tag = tv(Tr.t("satellite · tap to change", "satelit · atinge pentru modificare"), 12, true, 0xFFFFFFFF);
		tag.setPadding(px(10), px(5), px(10), px(5));
		tag.setBackground(Glass.pill(0xB0101418, 0, px(12), dp));
		FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
		tl.setMargins(px(10), px(10), 0, 0);
		f.addView(tag, tl);
		f.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(TextSize.tablet(a) ? 300 : 230)));
		LinearLayout wrap = col();
		wrap.addView(f, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(TextSize.tablet(a) ? 300 : 230)));
		return wrap;
	}

	// --- v2.280 (Viorel 01.12): the subparcels' crops ------------------------------------------------

	/** The crops as edited (saved with Save), the subparcel the pickers change, the varieties typed. */
	ro.meteoalarm.android.core.Crops.State st, st0;
	private ro.meteoalarm.android.core.Crops.Sub cs;
	private EditText declared;
	private final List<EditText> varieties = new ArrayList<EditText>();

	/** Keeps what was typed (the name, the declared area, the varieties). */
	private void keepAll() {
		keepName();
		if (declared != null) {
			String t = declared.getText().toString().trim().replace(',', '.');
			try {
				st.declared = t.length() == 0 ? Double.NaN : Double.parseDouble(t);
			} catch (Exception e) {
				// the old value stays
			}
		}
		for (int k = 0; k < varieties.size() && k < st.subs.size(); k++) st.subs.get(k).variety = varieties.get(k).getText().toString().trim();
	}

	private double subHa(int k) {
		return CropStore.hectares(p, st, k);
	}

	/** The parcel drawn small with its split lines and the subparcels' colours. */
	private View splitDrawing() {
		final double[] c = p.corners;
		final List<double[]> pcs = c == null ? new ArrayList<double[]>() : ro.meteoalarm.android.core.Crops.pieces(c, st);
		final int[] cols = ro.meteoalarm.android.core.Crops.colors(st);
		View v = new View(a) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas cv) {
				if (c == null || c.length < 6) {
					pt.setColor(Glass.alpha(dim, 0.3f));
					cv.drawRoundRect(new android.graphics.RectF(0, 0, getWidth(), getHeight()), px(6), px(6), pt);
					return;
				}
				double la0 = 90, la1 = -90, lo0 = 180, lo1 = -180, cos = Math.cos(Math.toRadians(c[0]));
				for (int k = 0; k < c.length / 2; k++) {
					la0 = Math.min(la0, c[2 * k]);
					la1 = Math.max(la1, c[2 * k]);
					lo0 = Math.min(lo0, c[2 * k + 1]);
					lo1 = Math.max(lo1, c[2 * k + 1]);
				}
				float w = getWidth() - px(4), h = getHeight() - px(4);
				double sx = (lo1 - lo0) * cos, sy = la1 - la0, sc = Math.min(w / Math.max(1e-9, sx), h / Math.max(1e-9, sy));
				float ox = (float) (px(2) + (w - sx * sc) / 2), oy = (float) (px(2) + (h - sy * sc) / 2);
				List<double[]> draw = pcs.isEmpty() ? java.util.Collections.singletonList(c) : pcs;
				for (int i = 0; i < draw.size(); i++) {
					double[] q = draw.get(i);
					android.graphics.Path pa = new android.graphics.Path();
					for (int k = 0; k < q.length / 2; k++) {
						float x = (float) (ox + (q[2 * k + 1] - lo0) * cos * sc), y = (float) (oy + (la1 - q[2 * k]) * sc);
						if (k == 0) pa.moveTo(x, y);
						else pa.lineTo(x, y);
					}
					pa.close();
					pt.setStyle(Paint.Style.FILL);
					pt.setColor(i < cols.length ? cols[i] : 0xFFB0B0A8);
					cv.drawPath(pa, pt);
				}
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(px(1.6f));
				pt.setColor(0xFFFFFFFF);
				pt.setPathEffect(new android.graphics.DashPathEffect(new float[] { px(3), px(2.5f) }, 0));
				for (double[] k : st.cuts)
					cv.drawLine((float) (ox + (k[1] - lo0) * cos * sc), (float) (oy + (la1 - k[0]) * sc), (float) (ox + (k[3] - lo0) * cos * sc), (float) (oy + (la1 - k[2]) * sc), pt);
				pt.setPathEffect(null);
				pt.setStyle(Paint.Style.FILL);
			}
		};
		v.setContentDescription(st.split() ? st.subs.size() + Tr.t(" subparcels", " subparcele") : Tr.t("Not split", "Neîmpărțită"));
		return v;
	}

	/** The crop's section of subparcel K: crop, variety, sowing date, estimated harvest. */
	private void cropSection(LinearLayout body, final int k) {
		final ro.meteoalarm.android.core.Crops.Sub u = st.subs.get(k);
		String code = ro.meteoalarm.android.core.Crops.code(p.name, u.code, st.split());
		body.addView(section(st.split() ? Tr.t("Crop · ", "Cultura · ") + code : Tr.t("Crop", "Cultura"), null));
		Agro.Crop c = u.crop();
		LinearLayout cc = card();
		LinearLayout cr = row();
		if (st.split()) cr.addView(swatch(ro.meteoalarm.android.core.Crops.colors(st)[k]), new LinearLayout.LayoutParams(px(22), px(22)));
		else cr.addView(fmt.sprout(accent), new LinearLayout.LayoutParams(px(36), px(36)));
		LinearLayout ct = col();
		ct.addView(caps(Tr.t("Crop", "Cultura"), dim));
		FitText cn = tv(c == null ? Tr.t("choose…", "alege…") : c.name() + "  ·  " + c.typeLabel(), 16, true, c == null ? accent : ink);
		cn.rows(3); // v3.023.01: a crop name stays whole, so a narrow column gets a third row instead of "..."
		ct.addView(cn, wide(4));
		LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		cl.leftMargin = px(12);
		cr.addView(ct, cl);
		if (c != null && u.sow.length() == 10) {
			boolean ok = c.fits(month(u.sow));
			TextView b = tv(ok ? Tr.t("IN SEASON", "POTRIVITĂ ACUM") : Tr.t("OUT OF SEASON", "NU E SEZONUL"), 11.5f, true, ok ? G : Y);
			b.setPadding(px(8), px(3), px(8), px(3));
			b.setBackground(Glass.pill(Glass.alpha(ok ? G : Y, 0.16f), 0, px(10), dp));
			b.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
			// v3.032: a wide tag (large text) or a narrow page: under the name, which keeps its room
			if (b.getMeasuredWidth() > px(120) || Tour.robotSide()) {
				LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				bl.topMargin = px(4);
				ct.addView(b, bl);
			} else cr.addView(b);
		}
		cr.addView(tv("  ▾", 15, true, dim));
		cc.addView(cr);
		cc.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				keepAll();
				cs = u;
				picker();
			}
		});
		body.addView(k == 0 ? Tour.mark(cc, "crop") : cc);
		LinearLayout two = new LinearLayout(a);
		two.setBaselineAligned(false);
		LinearLayout vc = card();
		vc.addView(caps(Tr.t("Variety / hybrid", "Soi / hibrid"), dim));
		EditText ve = new EditText(a);
		ve.setText(u.variety);
		ve.setHint(Tr.t("optional", "opțional"));
		ve.setSingleLine(true);
		ve.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		ve.setTextColor(ink);
		ve.setHintTextColor(dim);
		ve.setTextSize(17 * fs * wk);
		ve.setTypeface(Fonts.bold(a));
		ve.setBackground(null);
		ve.setPadding(0, px(4), 0, 0);
		ve.setContentDescription(Tr.t("Variety / hybrid", "Soi / hibrid") + " " + code);
		varieties.add(ve);
		vc.addView(ve);
		two.addView(vc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
		LinearLayout dc = card();
		dc.addView(caps(Tr.t("Sowing date", "Data semănatului"), dim));
		FitText dt = tv(u.sow.length() == 10 ? fmt.longDate(u.sow) : Tr.t("choose…", "alege…"), 17, true, u.sow.length() == 10 ? ink : accent);
		dt.one(0.6f);
		dc.addView(dt, wide(6));
		dc.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				keepAll();
				cs = u;
				pickDate();
			}
		});
		LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
		dl.leftMargin = px(10);
		two.addView(Tour.mark(dc, "sowdate"), dl);
		body.addView(two, wide(10));
		if (c != null) body.addView(maturityCard(u, code), wide(10));
		if (c != null && u.sow.length() == 10) {
			String est = ro.meteoalarm.android.core.Crops.harvestEst(c, u.sow, ro.meteoalarm.android.core.Crops.today(), CropStore.days(a, p.id), p.lat, u.mat);
			boolean set = u.harvestSet.length() == 10;
			LinearLayout hc = card();
			LinearLayout hr = row();
			LinearLayout hcol = col();
			hcol.addView(caps(set ? Tr.t("Harvest (set by you)", "Recoltare (setată de tine)") : Tr.t("Estimated harvest (from degree-days)", "Recoltare estimată (din grade-zile)"), dim));
			String hv = set ? fmt.longDate(u.harvestSet) : est.length() == 10 ? "~" + fmt.longDate(est) : "–";
			FitText ht = tv(hv, 17, true, ink);
			ht.one(0.6f);
			hcol.addView(ht, wide(6));
			hr.addView(hcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
			if (set) hr.addView(pill(Tr.t("Auto", "Automat"), false, new View.OnClickListener() {
				public void onClick(View v) {
					keepAll();
					u.harvestSet = "";
					draw();
				}
			}));
			hr.addView(tv("  " + Tr.t("change", "schimbă"), 13, false, dim));
			hc.addView(hr);
			final String start = set ? u.harvestSet : est;
			hc.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					keepAll();
					pickHarvest(u, start);
				}
			});
			body.addView(hc, wide(10));
		}
		if (c != null && k == 0 || c != null && st.split()) {
			LinearLayout th = card();
			th.addView(caps(Tr.t("Thresholds for ", "Praguri pentru ") + c.name(), dim));
			// v3.030: oats show only what a source confirms (no degree days, no heat-critical stage)
			th.addView(tv((c.noGdd() ? "" : Tr.t("GDD base ", "GDD bază ") + Math.round(c.base) + " °C" + Tr.t(", ceiling ", ", plafon ") + Math.round(c.cap) + " °C · ")
					+ Tr.t("disease watched: ", "boală urmărită: ") + c.disease().toLowerCase(Locale.getDefault()) + " · "
					+ (c.noGdd() ? "" : Tr.t("critical heat at ", "arșiță critică la ") + c.heatStage() + " (> 32 °C) · ")
					+ Tr.t("sowing soil ", "sol pentru semănat ") + Math.round(c.soilMin) + " °C", 13, false, dim), wide(6));
			body.addView(th, wide(10));
		}
	}

	/** v2.359: the variety's maturity (early / mid / late); it shifts the stages and the estimated harvest. */
	private View maturityCard(final ro.meteoalarm.android.core.Crops.Sub u, String code) {
		LinearLayout mc = card();
		mc.addView(caps(Tr.t("Maturity", "Maturitate"), dim));
		UiKit.Wrap w = new UiKit.Wrap(a, px(8));
		String[] names = { Tr.t("Early", "Timpurie"), Tr.t("Mid-season", "Semitimpurie"), Tr.t("Late", "Tardivă") };
		for (int i = 0; i < names.length; i++) {
			final int m = i;
			TextView ch = chip((u.mat == i ? "✓ " : "") + names[i], null, u.mat == i);
			ch.setGravity(Gravity.CENTER);
			ch.setMinHeight(px(48));
			ch.setSelected(u.mat == i);
			ch.setContentDescription(Tr.t("Maturity", "Maturitate") + " " + code + ": " + names[i]);
			ch.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					keepAll();
					u.mat = m;
					Log.i(a, "FERMIER", "maturitatea: " + (m == 0 ? "timpurie" : m == 2 ? "tardivă" : "semitimpurie") + (st.split() ? " pe " + u.code : ""));
					draw();
				}
			});
			w.addView(ch);
		}
		mc.addView(w, wide(8));
		mc.addView(TextSize.fixed(tv(Tr.t("Early ripens sooner, late later (an estimate).", "Cea timpurie se coace mai devreme, cea tardivă mai târziu (estimare)."), 13, false, dim), 13), wide(6));
		return mc;
	}

	private View swatch(final int color) {
		return new View(a) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				pt.setColor(color);
				c.drawRoundRect(new android.graphics.RectF(0, 0, getWidth(), getHeight()), px(5), px(5), pt);
			}
		};
	}

	private void pickHarvest(final ro.meteoalarm.android.core.Crops.Sub u, String start) {
		Calendar now = ro.meteoalarm.android.core.Crops.now();
		int y = now.get(Calendar.YEAR), m = now.get(Calendar.MONTH), dd = now.get(Calendar.DAY_OF_MONTH);
		if (start != null && start.length() == 10) {
			y = Integer.parseInt(start.substring(0, 4));
			m = Integer.parseInt(start.substring(5, 7)) - 1;
			dd = Integer.parseInt(start.substring(8, 10));
		}
		DatePickerDialog d = new DatePickerDialog(a, new DatePickerDialog.OnDateSetListener() {
			public void onDateSet(DatePicker v, int yy, int mm, int day) {
				u.harvestSet = String.format(Locale.US, "%04d-%02d-%02d", yy, mm + 1, day);
				Log.i(a, "FERMIER", "recoltarea setată de mână: " + u.harvestSet);
				draw();
			}
		}, y, m, dd);
		Dlg.show(d);
	}

	/** "Join back?": the subparcels become one parcel again; the crop of the first one stays (the history keeps all). */
	private void joinAsk() {
		Ask.show(a, dark, Tr.t("Join the parcel back?", "Unești parcela la loc?"), Tr.t("The split lines go; the parcel keeps the crop of the first subparcel. The history keeps every subparcel's facts.",
				"Liniile de împărțire dispar; parcela păstrează cultura primei subparcele. Istoricul păstrează faptele fiecărei subparcele."), null, Tr.t("Join", "Unește"), Tr.t("Cancel", "Renunță"), false, -1,
				new Ask.Pick() {
					public void pick(int b) {
						if (b != 1) return;
						ro.meteoalarm.android.core.Crops.Sub first = st.subs.get(0);
						st.subs.clear();
						first.code = 'A';
						first.pct = Double.NaN;
						st.subs.add(first);
						st.cuts.clear();
						Log.i(a, "FERMIER", "parcela unită la loc (se salvează cu Salvează)");
						draw();
					}
				});
	}

	/** Writes the changes of the crops in the parcel's history and keeps the state. */
	void saveCrops() {
		keepAll();
		ro.meteoalarm.android.core.Crops.State old = st0;
		if (old.split() != st.split() || old.cuts.size() != st.cuts.size() || !old.text().split("\nsub")[0].equals(st.text().split("\nsub")[0]) && (st.split() || old.split())) {
			ro.meteoalarm.android.core.Crops.Ev e = CropStore.ev(st.split() ? ro.meteoalarm.android.core.Crops.SPLIT : ro.meteoalarm.android.core.Crops.MERGE, "");
			e.put("n", String.valueOf(st.subs.size())).put("lines", String.valueOf(st.cuts.size()));
			if (st.split()) for (int k = 0; k < st.subs.size(); k++) {
				double ha = subHa(k);
				e.put(String.valueOf(st.subs.get(k).code), Double.isNaN(ha) ? "" : ro.meteoalarm.android.core.Crops.num(Math.round(ha * 100) / 100.0));
			}
			CropStore.add(a, p.id, e);
		}
		for (ro.meteoalarm.android.core.Crops.Sub u : st.subs) {
			ro.meteoalarm.android.core.Crops.Sub was = old.sub(u.code);
			String where = st.split() ? String.valueOf(u.code) : "";
			boolean cropCh = was == null || !was.crop.equals(u.crop) || was.ctype != u.ctype, sowCh = was == null || !was.sow.equals(u.sow);
			if ((cropCh || sowCh) && u.crop.length() > 0) {
				ro.meteoalarm.android.core.Crops.Ev e = CropStore.ev(u.sow.length() == 10 ? ro.meteoalarm.android.core.Crops.SOW : ro.meteoalarm.android.core.Crops.CROP, where);
				if (u.sow.length() == 10) e.date = u.sow;
				e.put("crop", u.crop).put("type", String.valueOf(u.ctype)).put("variety", u.variety);
				CropStore.add(a, p.id, e);
				// a new crop: no phase seen and no harvest asked yet
				u.seen = -1;
				u.seenOn = "";
				u.askAfter = "";
			}
		}
		CropStore.save(a, p, st);
		st0 = st.copy();
	}

	private static int month(String iso) {
		return Integer.parseInt(iso.substring(5, 7));
	}

	private void keepName() {
		if (name == null) return;
		String n = name.getText().toString().trim();
		if (n.length() > 0) p.name = n;
	}

	private void pickDate() {
		keepName();
		Calendar now = ro.meteoalarm.android.core.Crops.now();
		int y = now.get(Calendar.YEAR), m = now.get(Calendar.MONTH), dd = now.get(Calendar.DAY_OF_MONTH);
		if (cs.sow.length() == 10) {
			y = Integer.parseInt(cs.sow.substring(0, 4));
			m = Integer.parseInt(cs.sow.substring(5, 7)) - 1;
			dd = Integer.parseInt(cs.sow.substring(8, 10));
		}
		DatePickerDialog d = new DatePickerDialog(a, new DatePickerDialog.OnDateSetListener() {
			public void onDateSet(DatePicker v, int yy, int mm, int day) {
				cs.sow = String.format(Locale.US, "%04d-%02d-%02d", yy, mm + 1, day);
				Log.i(a, "FERMIER", "data semănatului: " + cs.sow + (st.split() ? " (" + cs.code + ")" : ""));
				draw();
			}
		}, y, m, dd);
		d.getDatePicker().setMaxDate(ro.meteoalarm.android.core.Crops.now().getTimeInMillis() + 60 * 86400000L);
		d.getDatePicker().setMinDate(ro.meteoalarm.android.core.Crops.now().getTimeInMillis() - 400 * 86400000L);
		Dlg.show(d);
	}

	// --- The crop list (mockup 7) ------------------------------------------------------------------

	private FrameLayout sheet;

	/** The month the list is ordered by: the sowing date's, else this one. */
	private int sowMonth() {
		return cs.sow.length() == 10 ? month(cs.sow) : ro.meteoalarm.android.core.Crops.now().get(Calendar.MONTH) + 1;
	}

	private void picker() {
		keepName();
		closeSheet();
		int m = sowMonth();
		final FrameLayout scrim = new FrameLayout(a);
		scrim.setBackgroundColor(0x60000000);
		scrim.setClickable(true);
		LinearLayout sh = col();
		GradientDrawable bg = new GradientDrawable();
		bg.setColor(Theme.surface(dark));
		float rr = px(22);
		bg.setCornerRadii(new float[] { rr, rr, rr, rr, 0, 0, 0, 0 });
		sh.setBackground(bg);
		sh.setPadding(px(16), px(10), px(16), px(18));
		sh.setClickable(true);
		// v3.030.04 (Viorel 30.12): no grip line: the window has its ✕
		LinearLayout top = row();
		LinearLayout tt = col();
		tt.addView(tv(Tr.t("Choose the crop", "Alege cultura"), 20, true, ink));
		tt.addView(tv(cs.sow.length() == 10 ? Tr.t("ordered by the sowing date: ", "ordonată după data semănatului: ") + fmt.dayMonth(cs.sow)
				: Tr.t("ordered by this month", "ordonată după luna aceasta"), 13, false, dim), wide(3));
		top.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		View x = new View(a);
		x.setBackground(Glass.closeIcon(dark, dp));
		x.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				closeSheet();
			}
		});
		top.addView(x, new LinearLayout.LayoutParams(px(36), px(36)));
		sh.addView(top, wide(8));

		List<Agro.Crop> fit = new ArrayList<Agro.Crop>(), other = new ArrayList<Agro.Crop>();
		for (Agro.Crop c : Agro.CROPS) if (!c.noGdd() || Demo3.on(a)) (c.from != 0 && c.fits(m) ? fit : other).add(c);
		sh.addView(caps(Tr.t("Right for ", "Potrivite pentru ") + fmt.monthName(m), G), wide(14));
		LinearLayout list = col();
		list.setBackground(Glass.cardBg(dark, px(14), dp));
		if (fit.isEmpty()) {
			TextView none = tv(Tr.t("No field crop is sown in this month; orchards, vines and the others are below.",
					"În luna aceasta nu se seamănă culturi de câmp; livezile, via și celelalte sunt mai jos."), 13.5f, false, dim);
			none.setPadding(px(14), px(12), px(14), px(12));
			list.addView(none);
		}
		for (int k = 0; k < fit.size(); k++) {
			final Agro.Crop c = fit.get(k);
			LinearLayout r = row();
			r.setPadding(px(14), px(10), px(14), px(10));
			LinearLayout t = col();
			boolean on = c.key.equals(cs.crop);
			t.addView(tv(c.name(), 16, true, on ? accent : ink));
			t.addView(tv(c.typeLabel().toLowerCase(Locale.getDefault()) + " · " + fmt.season(c), 12.5f, false, dim), wide(2));
			r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
			if (on) r.addView(tv("✓", 18, true, accent));
			r.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					choose(c.key, c.type);
				}
			});
			if (k > 0) {
				View line = new View(a);
				line.setBackgroundColor(Glass.edge(dark));
				list.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1))));
			}
			list.addView(r);
		}
		sh.addView(list, wide(6));
		sh.addView(caps(Tr.t("Other crops · in another season", "Alte culturi · în alt sezon"), dim), wide(16));
		Flow chips = new Flow(a, px(8));
		for (final Agro.Crop c : other) {
			TextView ch = chip(c.name(), fmt.season(c), c.key.equals(cs.crop));
			ch.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					if (c.fits(sowMonth()) || cs.sow.length() != 10) choose(c.key, c.type);
					else warn(c);
				}
			});
			chips.addView(ch);
		}
		sh.addView(chips, wide(8));

		// Another crop.
		sh.addView(caps(Tr.t("Another crop…", "Altă cultură…"), dim), wide(16));
		LinearLayout own = col();
		own.setBackground(Glass.cardBg(dark, px(14), dp));
		own.setPadding(px(12), px(10), px(12), px(12));
		final EditText et = new EditText(a);
		et.setTypeface(Fonts.reg(a));
		et.setHint(Tr.t("write the name", "scrie numele"));
		et.setSingleLine(true);
		et.setTextColor(ink);
		et.setHintTextColor(dim);
		et.setTextSize(16 * fs);
		et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		if (cs.crop.length() > 0 && Agro.crop(cs.crop) == null) et.setText(cs.crop);
		GradientDrawable eb = new GradientDrawable();
		eb.setCornerRadius(px(12));
		eb.setStroke(Math.max(1, px(1.5f)), accent);
		et.setBackground(eb);
		et.setPadding(px(12), px(10), px(12), px(10));
		own.addView(et);
		own.addView(caps(Tr.t("Crop type · for the thresholds", "Tipul culturii · pentru praguri"), dim), wide(10));
		Flow types = new Flow(a, px(8));
		for (int k = 0; k <= Agro.FORAGE; k++) {
			final int type = k;
			boolean on = Agro.crop(cs.crop) == null && cs.crop.length() > 0 && cs.ctype == k;
			TextView ch = chip(Agro.typeName(k), null, on);
			ch.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					String n = et.getText().toString().trim();
					if (n.length() == 0) {
						et.requestFocus();
						et.setError(Tr.t("Write the crop's name", "Scrie numele culturii"));
						return;
					}
					choose(n, type);
				}
			});
			types.addView(ch);
		}
		own.addView(types, wide(6));
		sh.addView(own, wide(6));

		ScrollView sv = new ScrollView(a);
		sv.addView(sh);
		final ScrollView list0 = sv;
		scrim.addView(sv, listPlace());
		scrim.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				closeSheet();
			}
		});
		sheet = scrim;
		scrim.setTag(new UiKit.Turn() {
			public void turned() {
				list0.setLayoutParams(listPlace());
			}
		});
		root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
	}

	/** The crop list's place for the screen as it is now. */
	private FrameLayout.LayoutParams listPlace() {
		android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
		FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(Math.min(dm.widthPixels, px(600)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
		sl.topMargin = Math.round(dm.heightPixels * 0.08f);
		return sl;
	}

	private TextView chip(String name, String sub, boolean on) {
		TextView t = new TextView(a);
		t.setTypeface(Fonts.reg(a));
		String s = sub == null ? name : name + "  " + sub;
		android.text.SpannableString sp = new android.text.SpannableString(s);
		sp.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, name.length(), 0);
		if (sub != null) {
			sp.setSpan(new android.text.style.ForegroundColorSpan(dim), name.length(), s.length(), 0);
			sp.setSpan(new android.text.style.RelativeSizeSpan(0.82f), name.length(), s.length(), 0);
		}
		t.setText(sp);
		t.setTextSize(14.5f * fs);
		t.setTextColor(on ? accent : ink);
		t.setPadding(px(12), px(8), px(12), px(8));
		t.setBackground(Glass.pill(on ? Glass.alpha(accent, 0.18f) : Glass.disc(dark), on ? accent : Glass.edge(dark), px(18), dp));
		return t;
	}

	/** v2.363: after a lost crop: the crop list of subparcel CODE, then its sowing date. */
	void resow(char code) {
		ro.meteoalarm.android.core.Crops.Sub u = st.sub(code);
		if (u == null) return;
		cs = u;
		thenDate = true;
		picker();
	}

	private boolean thenDate;

	private void choose(String crop, int type) {
		if (!cs.crop.equals(crop)) cs.mat = 1;
		cs.crop = crop;
		cs.ctype = type;
		Log.i(a, "FERMIER", "cultura aleasă: " + crop + " (tip " + type + ")" + (st.split() ? " pe " + cs.code : ""));
		closeSheet();
		draw();
		if (thenDate) {
			thenDate = false;
			pickDate();
		}
	}

	boolean closeSheet() {
		if (sheet == null) return false;
		root.removeView(sheet);
		sheet = null;
		return true;
	}

	/** Mockup 8: crop C is not sown in the month of the sowing date. */
	private void warn(final Agro.Crop c) {
		closeSheet();
		final FrameLayout scrim = new FrameLayout(a);
		scrim.setBackgroundColor(0x70000000);
		scrim.setClickable(true);
		LinearLayout box = col();
		GradientDrawable bg = new GradientDrawable();
		bg.setColor(Theme.surface(dark));
		bg.setCornerRadius(px(20));
		bg.setStroke(Math.max(1, px(1)), Glass.edge(dark));
		box.setBackground(bg);
		box.setPadding(px(18), px(14), px(18), px(16));
		box.setClickable(true);
		LinearLayout top = row();
		TextView b = tv("⚠ " + Tr.t("NOT THE SEASON", "NU E SEZONUL"), 12, true, Y);
		b.setPadding(px(8), px(4), px(8), px(4));
		b.setBackground(Glass.pill(Glass.alpha(Y, 0.18f), 0, px(10), dp));
		top.addView(b);
		top.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));
		View x = new View(a);
		x.setBackground(Glass.closeIcon(dark, dp));
		top.addView(x, new LinearLayout.LayoutParams(px(36), px(36)));
		box.addView(top);
		box.addView(tv(c.name() + Tr.t(" sown on ", " semănat pe ") + fmt.dayMonth(cs.sow) + "?", 20, true, ink), wide(10));
		String months = c.from == c.to ? fmt.monthName(c.from) : fmt.monthName(c.from) + "–" + fmt.monthName(c.to);
		box.addView(tv(c.name() + Tr.t(" is usually sown in ", " se seamănă de obicei în ") + months + Tr.t(", when the soil has ", ", când solul are ") + Math.round(c.soilMin)
				+ "–" + Math.round(c.soilMin + 2) + " °C. " + Tr.t("With this date the degree days and the risks can come out wrong.",
						"Cu data aceasta, gradele-zile și riscurile pot ieși greșit."), 14.5f, false, dim), wide(8));
		StringBuilder now = new StringBuilder();
		for (Agro.Crop k : Agro.CROPS) if ((!k.noGdd() || Demo3.on(a)) && k.from != 0 && k.fits(month(cs.sow))) now.append(now.length() > 0 ? " · " : "").append(k.name());
		if (now.length() > 0) {
			LinearLayout nb = col();
			nb.setBackground(Glass.cardBg(dark, px(12), dp));
			nb.setPadding(px(12), px(9), px(12), px(10));
			nb.addView(caps(Tr.t("Right now", "Potrivite acum"), dim));
			nb.addView(tv(now.toString(), 14.5f, true, ink), wide(4));
			box.addView(nb, wide(12));
		}
		LinearLayout btns = new LinearLayout(a);
		btns.setBaselineAligned(false);
		btns.addView(pill(Tr.t("Choose another crop", "Alege altă cultură"), true, new View.OnClickListener() {
			public void onClick(View v) {
				root.removeView(scrim);
				sheet = null;
				picker();
			}
		}), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		kl.leftMargin = px(10);
		btns.addView(pill(Tr.t("Keep", "Păstrează"), false, new View.OnClickListener() {
			public void onClick(View v) {
				root.removeView(scrim);
				sheet = null;
				Log.i(a, "FERMIER", "cultură în afara sezonului păstrată: " + c.key);
				choose(c.key, c.type);
			}
		}), kl);
		box.addView(btns, wide(14));
		box.addView(TextSize.fixed(tv(Tr.t("\"Keep\" is useful for greenhouse crops or a wrong date you will correct later.",
				"„Păstrează” e util pentru culturi în seră sau o dată greșită pe care o corectezi apoi."), 12, false, dim), 12), wide(8));
		int w = a.getResources().getDisplayMetrics().widthPixels;
		FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(Math.min(w - px(32), px(520)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
		ScrollView sv = new ScrollView(a);
		sv.addView(box);
		final ScrollView warning = sv;
		scrim.addView(sv, bl);
		View.OnClickListener close = new View.OnClickListener() {
			public void onClick(View v) {
				root.removeView(scrim);
				sheet = null;
			}
		};
		x.setOnClickListener(close);
		scrim.setOnClickListener(close);
		sheet = scrim;
		scrim.setTag(new UiKit.Turn() {
			public void turned() {
				warning.setLayoutParams(new FrameLayout.LayoutParams(Math.min(a.getResources().getDisplayMetrics().widthPixels - px(32), px(520)),
						ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
			}
		});
		root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
	}

	/** Chips that flow onto the next line when the row is full. */
	static final class Flow extends ViewGroup {
		private final int gap;

		Flow(android.content.Context c, int gap) {
			super(c);
			this.gap = gap;
		}

		@Override
		protected void onMeasure(int ws, int hs) {
			int max = MeasureSpec.getSize(ws), x = 0, y = 0, line = 0;
			for (int k = 0; k < getChildCount(); k++) {
				View v = getChildAt(k);
				v.measure(MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
				if (x > 0 && x + v.getMeasuredWidth() > max) {
					x = 0;
					y += line + gap;
					line = 0;
				}
				x += v.getMeasuredWidth() + gap;
				line = Math.max(line, v.getMeasuredHeight());
			}
			setMeasuredDimension(max, y + line);
		}

		@Override
		protected void onLayout(boolean changed, int l, int t, int r, int b) {
			int max = r - l, x = 0, y = 0, line = 0;
			for (int k = 0; k < getChildCount(); k++) {
				View v = getChildAt(k);
				if (x > 0 && x + v.getMeasuredWidth() > max) {
					x = 0;
					y += line + gap;
					line = 0;
				}
				v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
				x += v.getMeasuredWidth() + gap;
				line = Math.max(line, v.getMeasuredHeight());
			}
		}
	}
}
