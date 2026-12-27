package ro.meteoalarm.android;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import ro.meteoalarm.android.core.Tr;

/**
 * v3.010 (Fermier 3.0, faza 1.b and 1.c; Viorel 26.12): "Datele parcelei" (the soil and what the
 * farmer knows about the parcel) and "Terenul" (slope, the way the land falls and the lower places,
 * from the relief tiles, zoom 12, about 27 m a point here). What comes from a map or a calculation
 * is marked "estimat" (estimated); what the farmer writes is theirs and wins; the rest is "de completat".
 * The soil map (Zenodo, classes) is not in this version: the soil is written by the farmer.
 */
final class ParcelData3 {
	private final Activity a;
	private final UiKit k;
	private final Handler ui = new Handler(Looper.getMainLooper());
	private UiKit.Sheet sheet;

	ParcelData3(Activity a, UiKit k) {
		this.a = a;
		this.k = k;
	}

	boolean closeSheet() {
		if (sheet != null && sheet.open()) {
			sheet.close();
			sheet = null;
			return true;
		}
		return false;
	}

	// --- What the farmer wrote ---------------------------------------------------------------

	static JSONObject read(android.content.Context ctx, long id) {
		try {
			return new JSONObject(Fetcher.prefs(ctx).getString("pd3_" + id, "{}"));
		} catch (Exception e) {
			return new JSONObject();
		}
	}

	static void forget(android.content.Context ctx, long id) {
		ctx.deleteFile(Terrain.file(id));
	}

	private static String[] soils() {
		return new String[] { Tr.t("Chernozem", "Cernoziom"), Tr.t("Alluvial", "Aluviosol"), Tr.t("Luvisol", "Luvosol"), Tr.t("Sandy soil", "Sol nisipos"), Tr.t("Vertisol", "Vertisol"), Tr.t("Other", "Altul") };
	}

	private static String[] textures() {
		return new String[] { Tr.t("Sandy", "Nisipos"), Tr.t("Sandy loam", "Lut nisipos"), Tr.t("Loam", "Lut"), Tr.t("Clay loam", "Lut argilos"), Tr.t("Clay", "Argilos") };
	}

	private static String[] waters() {
		return new String[] { Tr.t("Never", "Niciodată"), Tr.t("Sometimes", "Uneori"), Tr.t("Often", "Des") };
	}

	private static String[] yesNo() {
		return new String[] { Tr.t("No", "Nu"), Tr.t("Yes", "Da") };
	}

	private static boolean[] one(int n, int on) {
		boolean[] b = new boolean[n];
		if (on >= 0 && on < n) b[on] = true;
		return b;
	}

	private static String s(Terrain t) {
		return t == null ? "" : t.summary();
	}

	// --- 1.b "Datele parcelei" -----------------------------------------------------------------

	void data(final Parcels.Parcel p, FrameLayout root) {
		closeSheet();
		final JSONObject d = read(a, p.id);
		sheet = k.new Sheet(root, "layers", Tr.t("Parcel data", "Datele parcelei"));
		sheet.compact = true;
		final FrameLayout rt = root;
		LinearLayout c = k.col();
		c.addView(k.text(p.name, 15, k.dim, true));
		// where the data come from
		LinearLayout src = k.cardBox();
		Terrain t = Terrain.load(a, p.id);
		src.addView(k.text(t != null ? Tr.t("Terrain downloaded %s", "Teren descărcat %s").replace("%s", t.when()) : Tr.t("Terrain not downloaded yet", "Terenul nu e descărcat încă"), 15, k.ink, true));
		src.addView(k.text(t != null ? s(t) + " · " + Tr.t("works without internet", "merge fără internet") : Tr.t("Slope and lower places, from the relief of the area", "Panta și locurile mai joase, din relieful zonei"), 13, k.dim, false), k.lp(-1, -2, 2));
		TextView tb = k.button(t != null ? Tr.t("Terrain ›", "Terenul ›") : Tr.t("Download the terrain", "Descarcă terenul"), t != null);
		tb.setMinHeight(k.px(44));
		tb.setPadding(k.px(20), 0, k.px(20), 0);
		tb.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				terrain(p, rt);
			}
		});
		LinearLayout.LayoutParams bl = k.lp(-2, -2, 10);
		src.addView(tb, bl);
		c.addView(src, k.lp(-1, -2, 4));
		// soil
		LinearLayout soil = k.col();
		soil.addView(k.caps(Tr.t("Soil", "Sol")));
		final int[] soilT = { d.optInt("soil", -1) }, tex = { d.optInt("tex", -1) }, wet = { d.optInt("wet", -1) }, irr = { d.optInt("irr", -1) };
		soil.addView(k.text(Tr.t("Soil type", "Tip de sol"), 13, k.dim, false));
		soil.addView(k.chipsWrap(soils(), one(6, soilT[0]), false, new UiKit.Pick() {
			public void pick(int j) {
				soilT[0] = j;
			}
		}), k.lp(-1, -2, 4));
		soil.addView(k.text(Tr.t("Texture", "Textură"), 13, k.dim, false), k.lp(-1, -2, 8));
		soil.addView(k.chipsWrap(textures(), one(5, tex[0]), false, new UiKit.Pick() {
			public void pick(int j) {
				tex[0] = j;
			}
		}), k.lp(-1, -2, 4));
		final EditText depth = k.field(soil, Tr.t("Soil depth, cm", "Adâncimea solului, cm"), d.optString("depth", ""), Tr.t("e.g. 90", "ex. 90"), true);
		soil.addView(k.text(Tr.t("The soil map is not in this version: you write the type, the texture and the depth. What you write is marked “from you”; the rest stays “to fill in”.", "Harta de sol nu e în această versiune: tipul, textura și adâncimea le scrii tu. Ce scrii apare ca „de la tine”; restul rămâne „de completat”."), 13, k.dim, false), k.lp(-1, -2, 6));
		c.addView(soil);
		// water
		LinearLayout water = k.col();
		water.addView(k.caps(Tr.t("Water", "Apa")));
		water.addView(k.text(Tr.t("Does water stand on the parcel?", "Băltește apa pe parcelă?"), 13, k.dim, false));
		water.addView(k.chipsWrap(waters(), one(3, wet[0]), false, new UiKit.Pick() {
			public void pick(int j) {
				wet[0] = j;
			}
		}), k.lp(-1, -2, 4));
		water.addView(k.text(Tr.t("Irrigated?", "Irigat?"), 13, k.dim, false), k.lp(-1, -2, 10));
		water.addView(k.chipsWrap(yesNo(), one(2, irr[0]), false, new UiKit.Pick() {
			public void pick(int j) {
				irr[0] = j;
			}
		}), k.lp(-1, -2, 4));
		c.addView(water);
		// analysis
		LinearLayout an = k.col();
		an.addView(k.caps(Tr.t("Soil analysis (optional)", "Analiza de sol (opțional)")));
		final EditText ph = k.field(an, "pH", d.optString("ph", ""), Tr.t("e.g. 6,8", "ex. 6,8"), true);
		final EditText hum = k.field(an, Tr.t("Humus, %", "Humus, %"), d.optString("hum", ""), Tr.t("e.g. 3,2", "ex. 3,2"), true);
		final EditText ph2 = k.field(an, Tr.t("Phosphorus (P), mg/kg", "Fosfor (P), mg/kg"), d.optString("p", ""), "", true);
		final EditText kk = k.field(an, Tr.t("Potassium (K), mg/kg", "Potasiu (K), mg/kg"), d.optString("k", ""), "", true);
		an.addView(k.text(Tr.t("Write only what your analysis says. Nothing is required.", "Scrii doar ce spune analiza ta. Nimic nu e obligatoriu."), 13, k.dim, false), k.lp(-1, -2, 6));
		c.addView(an);
		// yield
		LinearLayout yl = k.col();
		yl.addView(k.caps(Tr.t("Yield in a good year", "Producția într-un an bun")));
		final EditText yd = k.field(yl, Tr.t("t/ha, for the crop on the parcel", "t/ha, pentru cultura de pe parcelă"), d.optString("yield", ""), Tr.t("e.g. 6,0", "ex. 6,0"), true);
		c.addView(yl);
		// past crops
		LinearLayout past = k.col();
		past.addView(k.caps(Tr.t("Crops of the past years", "Culturi din anii trecuți")));
		final JSONArray pa = d.optJSONArray("past") != null ? d.optJSONArray("past") : new JSONArray();
		final LinearLayout list = k.col();
		past.addView(list);
		final EditText yr = k.field(null, Tr.t("Year", "Anul"), "", Tr.t("e.g. 2025", "ex. 2025"), true), cr = k.field(null, Tr.t("Crop", "Cultura"), "", Tr.t("e.g. Sunflower", "ex. Floarea-soarelui"), false), py = k.field(null, Tr.t("Yield, t/ha (optional)", "Producție, t/ha (opțional)"), "", Tr.t("e.g. 2,8", "ex. 2,8"), true);
		cr.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		final Runnable draw = new Runnable() {
			public void run() {
				list.removeAllViews();
				for (int j = 0; j < pa.length(); j++) {
					final int at = j;
					JSONArray r = pa.optJSONArray(j);
					if (r == null) continue;
					LinearLayout row = k.cardBox();
					LinearLayout rr = k.row();
					rr.addView(k.text(r.optString(0) + " · " + r.optString(1) + (r.optString(2).length() > 0 ? " · " + r.optString(2) + " t/ha" : ""), 15, k.ink, true), k.weight(0));
					TextView del = k.text(Tr.t("Delete", "Șterge"), 14, k.dim, true);
					del.setPadding(k.px(12), k.px(10), k.px(4), k.px(10));
					del.setOnClickListener(new View.OnClickListener() {
						public void onClick(View v) {
							pa.remove(at);
							((Runnable) list.getTag()).run();
						}
					});
					rr.addView(del);
					row.addView(rr);
					list.addView(row, k.lp(-1, -2, 6));
				}
			}
		};
		list.setTag(draw);
		draw.run();
		past.addView(yearBox(yr), k.lp(-1, -2, 8));
		past.addView(boxOf(cr), k.lp(-1, -2, 6));
		past.addView(boxOf(py), k.lp(-1, -2, 6));
		TextView add = k.button(Tr.t("+ Add a year", "+ Adaugă un an"), false);
		add.setMinHeight(k.px(44));
		add.setPadding(k.px(20), 0, k.px(20), 0);
		add.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				String y = yr.getText().toString().trim(), cn = cr.getText().toString().trim();
				if (y.length() != 4 || cn.length() == 0) {
					android.widget.Toast.makeText(a, Tr.t("Write the year and the crop", "Scrie anul și cultura"), android.widget.Toast.LENGTH_SHORT).show();
					return;
				}
				JSONArray r = new JSONArray();
				r.put(y).put(cn).put(py.getText().toString().trim());
				pa.put(r);
				yr.setText("");
				cr.setText("");
				py.setText("");
				draw.run();
			}
		});
		past.addView(add, k.lp(-2, -2, 8));
		c.addView(past);
		final Runnable save = new Runnable() {
			public void run() {
				try {
					JSONObject o = new JSONObject();
					put(o, "soil", soilT[0]);
					put(o, "tex", tex[0]);
					put(o, "wet", wet[0]);
					put(o, "irr", irr[0]);
					o.put("depth", depth.getText().toString().trim());
					o.put("ph", ph.getText().toString().trim());
					o.put("hum", hum.getText().toString().trim());
					o.put("p", ph2.getText().toString().trim());
					o.put("k", kk.getText().toString().trim());
					o.put("yield", yd.getText().toString().trim());
					o.put("past", pa);
					Fetcher.prefs(a).edit().putString("pd3_" + p.id, o.toString()).apply();
					Log3.i(a, "DATE", p.name + ": salvat · sol " + name(soils(), soilT[0]) + " · textură " + name(textures(), tex[0]) + " · băltire " + name(waters(), wet[0])
							+ " · irigat " + name(yesNo(), irr[0]) + " · adâncime " + dash(depth) + " · pH " + dash(ph) + " · producție " + dash(yd) + " · ani trecuți " + pa.length());
				} catch (Exception e) {
					Log.e(a, "F3", "datele parcelei", e);
				}
				closeSheet();
			}
		};
		// v3.011 (Viorel 26.12): Cancel and Save stay at the bottom of the window, seen without scrolling; as wide as their text
		LinearLayout foot = k.row();
		foot.setGravity(android.view.Gravity.RIGHT);
		TextView cn = k.button(Tr.t("Cancel", "Renunță"), false);
		cn.setPadding(k.px(20), 0, k.px(20), 0);
		cn.setMinHeight(k.px(44));
		cn.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				closeSheet();
			}
		});
		TextView sv = k.button(Tr.t("Save", "Salvează"), true);
		sv.setPadding(k.px(20), 0, k.px(20), 0);
		sv.setMinHeight(k.px(44));
		sv.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				save.run();
			}
		});
		foot.addView(cn);
		foot.addView(sv, k.lp(-2, -2, 0));
		((LinearLayout.LayoutParams) sv.getLayoutParams()).leftMargin = k.px(10);
		sheet.footer = foot;
		sheet.show(c);
		Log3.i(a, "DATE", p.name + ": fereastra „Datele parcelei” deschisă");
	}

	/** v3.012: "water stands here" / "no water" said on the map, kept in the parcel's data. */
	static void water(android.content.Context ctx, long id, int often) {
		try {
			JSONObject o = new JSONObject(Fetcher.prefs(ctx).getString("pd3_" + id, "{}"));
			o.put("wet", often);
			Fetcher.prefs(ctx).edit().putString("pd3_" + id, o.toString()).apply();
			Log3.i(ctx, "DATE", "băltire spusă pe hartă: " + often);
		} catch (Exception e) {
			Log.e(ctx, "F3", "băltire", e);
		}
	}

	private static void put(JSONObject o, String key, int v) throws Exception {
		if (v >= 0) o.put(key, v);
	}

	private static String name(String[] n, int i) {
		return i >= 0 && i < n.length ? n[i] : "–";
	}

	private static String dash(EditText e) {
		String s = e.getText().toString().trim();
		return s.length() == 0 ? "–" : s;
	}

	private View boxOf(EditText e) {
		return (View) e.getTag();
	}

	private View yearBox(EditText e) {
		e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
		e.setFilters(new android.text.InputFilter[] { new android.text.InputFilter.LengthFilter(4) });
		return boxOf(e);
	}

	// --- 1.c "Terenul" -------------------------------------------------------------------------

	void terrain(final Parcels.Parcel p, final FrameLayout root) {
		closeSheet();
		final Terrain t = Terrain.load(a, p.id);
		if (t == null) {
			if (p.corners == null || p.corners.length < 6) {
				android.widget.Toast.makeText(a, Tr.t("Put the parcel's corners on the map first", "Pune întâi colțurile parcelei pe hartă"), android.widget.Toast.LENGTH_LONG).show();
				return;
			}
			ask(p, root);
			return;
		}
		sheet = k.new Sheet(root, "mountain", Tr.t("Terrain", "Terenul"));
		sheet.compact = true;
		LinearLayout c = k.col();
		c.addView(k.text(p.name, 15, k.dim, true));
		LinearLayout mapBox = k.col();
		TerrainView tv = new TerrainView(a, k, t, p);
		mapBox.addView(tv, new LinearLayout.LayoutParams(-1, k.px(210)));
		mapBox.addView(k.text(Tr.t("Relief of about %s m a point. The arrow points downhill; the hatched places are lower than their surroundings.", "Relief de circa %s m pe punct. Săgeata arată în jos pe pantă; hașura arată locurile mai joase decât împrejurimile.").replace("%s", "" + Math.round(t.cellM)), 13, k.dim, false), k.lp(-1, -2, 6));
		c.addView(mapBox, k.lp(-1, -2, 4));
		LinearLayout st = k.col();
		st.addView(k.caps(Tr.t("What the relief says", "Ce arată relieful")));
		st.addView(fact(Tr.t("Slope", "Pantă"), t.slopeText(), true));
		st.addView(fact(Tr.t("Falls towards", "Coboară spre"), t.aspectText(), true), k.lp(-1, -2, 8));
		st.addView(fact(Tr.t("Lower places", "Locuri mai joase"), t.lowText(), true), k.lp(-1, -2, 8));
		st.addView(k.text(Tr.t("A relief point is about 27 m; small hollows in a flat field do not show in this data. Whether water stands there is for you to say, in “Parcel data”.",
				"Un punct de relief are circa 27 m, iar denivelările mici dintr-un câmp plat nu se văd în aceste date. Dacă apa băltește acolo, spui tu, în „Datele parcelei”."), 13, k.dim, false), k.lp(-1, -2, 8));
		st.addView(k.text(Tr.t("Downloaded last: %s. It also downloads by itself when the corners change.", "Descărcat ultima oară: %s. Se descarcă și singur când muți colțurile.").replace("%s", t.when()), 13, k.dim, false), k.lp(-1, -2, 8));
		TextView upd = k.button(Tr.t("Download the terrain", "Descarcă terenul"), false);
		upd.setMinHeight(k.px(44));
		upd.setPadding(k.px(20), 0, k.px(20), 0);
		upd.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				ask(p, root);
			}
		});
		st.addView(upd, k.lp(-2, -2, 10));
		c.addView(st);
		sheet.show(c);
		Log3.i(a, "TEREN", p.name + ": fereastra „Terenul” deschisă · " + t.summary());
	}

	private View fact(String label, String value, boolean est) {
		LinearLayout b = k.cardBox();
		b.addView(k.text(label, 12.5f, k.dim, false));
		LinearLayout r = k.row();
		r.addView(k.text(value, 17, k.ink, true), k.weight(0));
		r.addView(chip(est ? Tr.t("estimated", "estimat") : Tr.t("from you", "de la tine")));
		b.addView(r);
		return b;
	}

	private View chip(String t) {
		int col = k.dark ? k.warnO : 0xFF9A4B00;
		TextView v = k.text(t, 12, col, true);
		v.setPadding(k.px(10), k.px(2), k.px(10), k.px(2));
		v.setBackground(k.round(0, k.px(12), col));
		return v;
	}

	/** "Descarci datele pentru …?" like the map of a town; then the download. */
	private void ask(final Parcels.Parcel p, final FrameLayout root) {
		Ask.show(a, k.dark, Tr.t("Download the terrain for %s?", "Descarci terenul pentru %s?").replace("%s", p.name),
				Tr.t("You see the slope and the lower places, also without internet. Saved in the phone:\n• The relief of the parcel and 500 m around it (about 27 m a point)\n• The phone needs internet only for this download",
						"Vezi panta și locurile mai joase și fără internet. Se salvează în telefon:\n• Relieful parcelei și al zonei de 500 m din jur (circa 27 m pe punct)\n• Telefonul are nevoie de internet doar pentru această descărcare"),
				null, Tr.t("Download", "Descarcă"), Tr.t("Not now", "Nu acum"), false, -1, true, new Ask.Pick() {
					public void pick(int b) {
						if (b == 1) download(p, root);
					}
				});
	}

	private void download(final Parcels.Parcel p, final FrameLayout root) {
		closeSheet();
		sheet = k.new Sheet(root, "mountain", Tr.t("Terrain", "Terenul"));
		sheet.compact = true;
		LinearLayout c = k.col();
		c.addView(k.text(p.name, 15, k.dim, true));
		final TextView msg = k.text(Tr.t("Downloading the relief…", "Se descarcă relieful…"), 16, k.ink, true);
		c.addView(msg, k.lp(-1, -2, 8));
		final TextView sub = k.text(Tr.t("You can go on working; the download runs in the background.", "Poți continua să lucrezi; descărcarea merge în fundal."), 13, k.dim, false);
		c.addView(sub, k.lp(-1, -2, 6));
		sheet.show(c);
		final android.content.Context app = a.getApplicationContext();
		Log3.i(a, "TEREN", p.name + ": descărcare pornită");
		new Thread(new Runnable() {
			public void run() {
				final String err;
				String e = null;
				try {
					Terrain t = Terrain.compute(app, p, new Terrain.Progress() {
						public void step(final int done, final int total) {
							ui.post(new Runnable() {
								public void run() {
									msg.setText(Tr.t("Downloading the relief… %s", "Se descarcă relieful… %s").replace("%s", done + "/" + total));
								}
							});
						}
					});
					Log3.i(app, "TEREN", p.name + ": " + t.summary() + " · " + t.tiles + " plăci, " + (t.bytes / 1024) + " KB · ~" + Math.round(t.cellM) + " m/punct");
				} catch (Exception x) {
					e = x.getMessage() != null ? x.getMessage() : x.getClass().getSimpleName();
					Log3.i(app, "TEREN", p.name + ": descărcarea nu a mers (" + e + ")");
				}
				err = e;
				ui.post(new Runnable() {
					public void run() {
						if (err == null) terrain(p, root);
						else {
							msg.setText(Tr.t("The relief could not be downloaded.", "Relieful nu s-a putut descărca."));
							sub.setText(Tr.t("Check the internet connection and try again.", "Verifică internetul și încearcă din nou."));
						}
					}
				});
			}
		}).start();
	}

	// --- The relief of a parcel -----------------------------------------------------------------

	/** The terrain of a parcel: a grid of heights (m) and what is made of it. Kept in the parcel's file. */
	static final class Terrain {
		static final int Z = 12;
		static final String URL = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/%d/%d/%d.png";
		double lat0, lon0, dLat, dLon, cellM;
		int w, h, tiles;
		long bytes, at;
		float[] z;
		boolean[] inside, low;
		/** v3.012: the corners it was worked out for (TerrainLayer.key; 0: saved before v3.012). */
		int key;
		double slopeLo = Double.NaN, slopeMean = Double.NaN, slopeHi = Double.NaN, aspect = Double.NaN, lowHa;
		int lowZones;

		interface Progress {
			void step(int done, int total);
		}

		static String file(long id) {
			return "terrain3-" + id + ".txt";
		}

		String when() {
			return new java.text.SimpleDateFormat("dd.MM", Locale.US).format(new java.util.Date(at));
		}

		String slopeText() {
			if (Double.isNaN(slopeMean)) return "–";
			int lo = (int) Math.round(slopeLo), hi = (int) Math.round(slopeHi);
			return (lo >= hi ? lo + " %" : lo + "–" + hi + " %") + " · " + Tr.t("mean %s", "medie %s").replace("%s", String.format(Locale.US, "%.1f", slopeMean).replace('.', ',') + " %");
		}

		String aspectText() {
			if (Double.isNaN(aspect) || slopeMean < 0.4) return Tr.t("flat, no clear side", "teren plat, fără o direcție clară");
			String[] n = { Tr.t("north", "nord"), Tr.t("north-east", "nord-est"), Tr.t("east", "est"), Tr.t("south-east", "sud-est"), Tr.t("south", "sud"), Tr.t("south-west", "sud-vest"), Tr.t("west", "vest"), Tr.t("north-west", "nord-vest") };
			return n[(int) Math.round(aspect / 45) % 8];
		}

		String lowText() {
			if (lowZones == 0) return Tr.t("none seen in this relief", "niciunul văzut în acest relief");
			String ha = String.format(Locale.US, "%.1f", lowHa).replace('.', ',');
			return (lowZones == 1 ? Tr.t("%n place · about %s ha", "%n loc · circa %s ha") : Tr.t("%n places · about %s ha", "%n locuri · circa %s ha")).replace("%n", "" + lowZones).replace("%s", ha);
		}

		String summary() {
			return Tr.t("slope %1 · towards %2 · lower places: %3", "pantă %1 · spre %2 · locuri joase: %3").replace("%1", slopeText().split(" · ")[0]).replace("%2", aspectText()).replace("%3", "" + lowZones);
		}

		// ---- saving
		String text() {
			StringBuilder b = new StringBuilder();
			b.append("v1 ").append(lat0).append(' ').append(lon0).append(' ').append(dLat).append(' ').append(dLon).append(' ').append(cellM).append(' ').append(w).append(' ').append(h).append(' ').append(tiles).append(' ').append(bytes).append(' ').append(at).append(' ').append(key).append('\n');
			b.append(slopeLo).append(' ').append(slopeMean).append(' ').append(slopeHi).append(' ').append(aspect).append(' ').append(lowHa).append(' ').append(lowZones).append('\n');
			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) b.append(Math.round(z[y * w + x] * 10)).append(low[y * w + x] ? "l" : "").append(inside[y * w + x] ? "i" : "").append(' ');
				b.append('\n');
			}
			return b.toString();
		}

		static Terrain load(android.content.Context ctx, long id) {
			String s = Fetcher.read(ctx, file(id));
			if (s == null || !s.startsWith("v1 ")) return null;
			try {
				String[] ln = s.split("\n");
				String[] h1 = ln[0].split(" ");
				Terrain t = new Terrain();
				t.lat0 = Double.parseDouble(h1[1]);
				t.lon0 = Double.parseDouble(h1[2]);
				t.dLat = Double.parseDouble(h1[3]);
				t.dLon = Double.parseDouble(h1[4]);
				t.cellM = Double.parseDouble(h1[5]);
				t.w = Integer.parseInt(h1[6]);
				t.h = Integer.parseInt(h1[7]);
				t.tiles = Integer.parseInt(h1[8]);
				t.bytes = Long.parseLong(h1[9]);
				t.at = Long.parseLong(h1[10]);
				if (h1.length > 11) t.key = Integer.parseInt(h1[11]);
				String[] h2 = ln[1].split(" ");
				t.slopeLo = Double.parseDouble(h2[0]);
				t.slopeMean = Double.parseDouble(h2[1]);
				t.slopeHi = Double.parseDouble(h2[2]);
				t.aspect = Double.parseDouble(h2[3]);
				t.lowHa = Double.parseDouble(h2[4]);
				t.lowZones = Integer.parseInt(h2[5]);
				t.z = new float[t.w * t.h];
				t.low = new boolean[t.w * t.h];
				t.inside = new boolean[t.w * t.h];
				for (int y = 0; y < t.h; y++) {
					String[] r = ln[2 + y].split(" ");
					for (int x = 0; x < t.w; x++) {
						String c = r[x];
						int i = y * t.w + x;
						t.inside[i] = c.endsWith("i");
						if (t.inside[i]) c = c.substring(0, c.length() - 1);
						t.low[i] = c.endsWith("l");
						if (t.low[i]) c = c.substring(0, c.length() - 1);
						t.z[i] = Integer.parseInt(c) / 10f;
					}
				}
				return t;
			} catch (Exception e) {
				return null;
			}
		}

		// ---- the relief tiles
		private static final Map<Long, float[]> cache = new HashMap<Long, float[]>();

		private static double tx(double lo) {
			return (lo + 180) / 360 * (1 << Z);
		}

		private static double ty(double la) {
			double r = Math.toRadians(la);
			return (1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * (1 << Z);
		}

		private static File tileFile(android.content.Context ctx, int x, int y) {
			File d = new File(ctx.getFilesDir(), "relief3");
			d.mkdirs();
			return new File(d, Z + "_" + x + "_" + y + ".png");
		}

		private static float[] tile(android.content.Context ctx, int x, int y) {
			long key = ((long) x << 32) | y;
			synchronized (cache) {
				float[] c = cache.get(key);
				if (c != null) return c.length == 0 ? null : c;
			}
			float[] out = null;
			File f = tileFile(ctx, x, y);
			if (f.exists()) {
				Bitmap b = BitmapFactory.decodeFile(f.getPath());
				if (b != null && b.getWidth() == 256 && b.getHeight() == 256) {
					int[] px = new int[256 * 256];
					b.getPixels(px, 0, 256, 0, 0, 256, 256);
					out = new float[256 * 256];
					for (int i = 0; i < px.length; i++) {
						int c = px[i];
						out[i] = (float) (((c >> 16) & 255) * 256 + ((c >> 8) & 255) + (c & 255) / 256.0 - 32768);
					}
				}
				if (b != null) b.recycle();
			}
			synchronized (cache) {
				cache.put(key, out == null ? new float[0] : out);
			}
			return out;
		}

		/** The height (m) at the place, bilinear between the pixels; NaN when its tile is not there. */
		private static double height(android.content.Context ctx, double la, double lo) {
			double gx = tx(lo) * 256 - 0.5, gy = ty(la) * 256 - 0.5;
			int x0 = (int) Math.floor(gx), y0 = (int) Math.floor(gy);
			double fx = gx - x0, fy = gy - y0, s = 0, wsum = 0;
			for (int j = 0; j < 2; j++)
				for (int i = 0; i < 2; i++) {
					int px = x0 + i, py = y0 + j;
					float[] t = tile(ctx, Math.floorDiv(px, 256), Math.floorDiv(py, 256));
					if (t == null) return Double.NaN;
					double wgt = (i == 0 ? 1 - fx : fx) * (j == 0 ? 1 - fy : fy);
					s += wgt * t[Math.floorMod(py, 256) * 256 + Math.floorMod(px, 256)];
					wsum += wgt;
				}
			return s / wsum;
		}

		/** Downloads the tiles of the parcel's zone and works out the terrain (off the main thread). */
		static Terrain compute(android.content.Context ctx, Parcels.Parcel p, Progress pr) throws Exception {
			double[] c = p.corners;
			if (c == null || c.length < 6) throw new Exception("fără colțuri");
			int n = c.length / 2;
			double la0 = 999, la1 = -999, lo0 = 999, lo1 = -999;
			for (int i = 0; i < n; i++) {
				la0 = Math.min(la0, c[2 * i]);
				la1 = Math.max(la1, c[2 * i]);
				lo0 = Math.min(lo0, c[2 * i + 1]);
				lo1 = Math.max(lo1, c[2 * i + 1]);
			}
			double mLat = 111320, mLon = 111320 * Math.cos(Math.toRadians((la0 + la1) / 2));
			double margin = 500;
			la0 -= margin / mLat;
			la1 += margin / mLat;
			lo0 -= margin / mLon;
			lo1 += margin / mLon;
			// the tiles
			int xa = (int) Math.floor(tx(lo0)), xb = (int) Math.floor(tx(lo1)), ya = (int) Math.floor(ty(la1)), yb = (int) Math.floor(ty(la0));
			int total = (xb - xa + 1) * (yb - ya + 1), done = 0;
			if (total > 12) throw new Exception("zonă prea mare");
			Terrain t = new Terrain();
			for (int y = ya; y <= yb; y++)
				for (int x = xa; x <= xb; x++) {
					File f = tileFile(ctx, x, y);
					if (!(f.exists() && f.length() > 100)) {
						boolean ok = false;
						Exception last = null;
						for (int tr = 0; tr < 3 && !ok; tr++) {
							try {
								HttpURLConnection h = (HttpURLConnection) new URL(String.format(Locale.US, URL, Z, x, y)).openConnection();
								h.setConnectTimeout(8000);
								h.setReadTimeout(15000);
								if (h.getResponseCode() != 200) {
									last = new Exception("HTTP " + h.getResponseCode());
									h.disconnect();
									continue;
								}
								InputStream in = h.getInputStream();
								File tmp = new File(f.getPath() + ".part");
								FileOutputStream o = new FileOutputStream(tmp);
								byte[] buf = new byte[16384];
								int r;
								long len = 0;
								while ((r = in.read(buf)) > 0) {
									o.write(buf, 0, r);
									len += r;
								}
								o.close();
								in.close();
								h.disconnect();
								if (len > 100 && tmp.renameTo(f)) {
									ok = true;
									t.bytes += len;
								}
							} catch (Exception e) {
								last = e;
							}
						}
						if (!ok) throw last != null ? last : new Exception("placa " + x + "/" + y);
						synchronized (cache) {
							cache.remove(((long) x << 32) | y);
						}
					} else t.bytes += f.length();
					t.tiles++;
					done++;
					if (pr != null) pr.step(done, total);
				}
			// the grid (about 27 m, at most 150 on a side)
			double mpp = 156543.03392 * Math.cos(Math.toRadians((la0 + la1) / 2)) / (1 << Z);
			double cell = Math.max(mpp, Math.max((la1 - la0) * mLat, (lo1 - lo0) * mLon) / 150);
			t.cellM = cell;
			t.dLat = cell / mLat;
			t.dLon = cell / mLon;
			t.lat0 = la1;
			t.lon0 = lo0;
			t.w = (int) Math.ceil((lo1 - lo0) / t.dLon);
			t.h = (int) Math.ceil((la1 - la0) / t.dLat);
			t.z = new float[t.w * t.h];
			t.inside = new boolean[t.w * t.h];
			t.low = new boolean[t.w * t.h];
			for (int y = 0; y < t.h; y++)
				for (int x = 0; x < t.w; x++) {
					double la = t.lat0 - (y + 0.5) * t.dLat, lo = t.lon0 + (x + 0.5) * t.dLon;
					double hh = height(ctx, la, lo);
					if (Double.isNaN(hh)) throw new Exception("relief lipsă");
					t.z[y * t.w + x] = (float) hh;
					t.inside[y * t.w + x] = inPoly(c, la, lo);
				}
			t.analyse();
			t.at = System.currentTimeMillis();
			t.key = TerrainLayer.key(c);
			Fetcher.write(ctx, file(p.id), t.text());
			return t;
		}

		private static boolean inPoly(double[] c, double la, double lo) {
			boolean in = false;
			int n = c.length / 2;
			for (int i = 0, j = n - 1; i < n; j = i++) {
				double yi = c[2 * i], xi = c[2 * i + 1], yj = c[2 * j], xj = c[2 * j + 1];
				if ((yi > la) != (yj > la) && lo < (xj - xi) * (la - yi) / (yj - yi) + xi) in = !in;
			}
			return in;
		}

		/** Slope (central differences, %), where the land falls, the places lower than their surroundings. */
		void analyse() {
			List<Double> sl = new ArrayList<Double>();
			double vx = 0, vy = 0;
			int cnt = 0;
			for (int y = 1; y < h - 1; y++)
				for (int x = 1; x < w - 1; x++) {
					if (!inside[y * w + x]) continue;
					double dzdx = (z[y * w + x + 1] - z[y * w + x - 1]) / (2 * cellM), dzdy = (z[(y - 1) * w + x] - z[(y + 1) * w + x]) / (2 * cellM); // y up = north
					double s = Math.sqrt(dzdx * dzdx + dzdy * dzdy) * 100;
					sl.add(s);
					vx += -dzdx;
					vy += -dzdy;
					cnt++;
				}
			if (cnt > 0) {
				java.util.Collections.sort(sl);
				double sum = 0;
				for (double d : sl) sum += d;
				slopeMean = sum / cnt;
				slopeLo = sl.get((int) (cnt * 0.1));
				slopeHi = sl.get(Math.min(cnt - 1, (int) (cnt * 0.9)));
				aspect = (Math.toDegrees(Math.atan2(vx, vy)) + 360) % 360; // 0 = north
			}
			// lower places: 0.5 m or more under the mean of the surroundings (radius 5 cells)
			int R = 5;
			for (int y = 0; y < h; y++)
				for (int x = 0; x < w; x++) {
					if (!inside[y * w + x]) continue;
					double s = 0;
					int m = 0;
					for (int yy = Math.max(0, y - R); yy <= Math.min(h - 1, y + R); yy++)
						for (int xx = Math.max(0, x - R); xx <= Math.min(w - 1, x + R); xx++) {
							s += z[yy * w + xx];
							m++;
						}
					low[y * w + x] = z[y * w + x] < s / m - 0.5;
				}
			boolean[] seen = new boolean[w * h];
			lowZones = 0;
			int cells = 0;
			for (int i = 0; i < w * h; i++) {
				if (!low[i] || seen[i]) continue;
				int size = 0;
				List<Integer> q = new ArrayList<Integer>();
				q.add(i);
				seen[i] = true;
				for (int qi = 0; qi < q.size(); qi++) {
					int u = q.get(qi);
					size++;
					int ux = u % w, uy = u / w;
					int[][] nb = { { ux + 1, uy }, { ux - 1, uy }, { ux, uy + 1 }, { ux, uy - 1 } };
					for (int[] b : nb) {
						if (b[0] < 0 || b[1] < 0 || b[0] >= w || b[1] >= h) continue;
						int v = b[1] * w + b[0];
						if (low[v] && !seen[v]) {
							seen[v] = true;
							q.add(v);
						}
					}
				}
				if (size >= 4) {
					lowZones++;
					cells += size;
				} else for (int u : q) low[u] = false;
			}
			lowHa = cells * cellM * cellM / 10000;
		}
	}

	// --- The picture of the relief --------------------------------------------------------------

	/** The relief as shaded squares, the parcel's outline, the arrow downhill, the lower places hatched. */
	static final class TerrainView extends View {
		private final UiKit k;
		private final Terrain t;
		private final Parcels.Parcel p;
		private final Bitmap bmp;
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

		TerrainView(android.content.Context c, UiKit k, Terrain t, Parcels.Parcel p) {
			super(c);
			this.k = k;
			this.t = t;
			this.p = p;
			bmp = Bitmap.createBitmap(t.w, t.h, Bitmap.Config.ARGB_8888);
			float mn = 1e9f, mx = -1e9f;
			for (float v : t.z) {
				mn = Math.min(mn, v);
				mx = Math.max(mx, v);
			}
			float span = Math.max(2f, mx - mn);
			int[] px = new int[t.w * t.h];
			for (int y = 0; y < t.h; y++)
				for (int x = 0; x < t.w; x++) {
					float e = (t.z[y * t.w + x] - mn) / span;
					// light from the north-west: the shade from the slope
					float dx = t.z[y * t.w + Math.min(t.w - 1, x + 1)] - t.z[y * t.w + Math.max(0, x - 1)], dy = t.z[Math.min(t.h - 1, y + 1) * t.w + x] - t.z[Math.max(0, y - 1) * t.w + x];
					float sh = Math.max(-0.2f, Math.min(0.2f, (dx + dy) * -0.35f / (float) t.cellM * 8));
					int r = (int) (190 + 40 * e), g = (int) (214 - 50 * e), b = (int) (150 - 40 * e);
					r = clamp(r + (int) (sh * 160));
					g = clamp(g + (int) (sh * 160));
					b = clamp(b + (int) (sh * 160));
					px[y * t.w + x] = Color.rgb(r, g, b);
				}
			bmp.setPixels(px, 0, t.w, 0, 0, t.w, t.h);
			setContentDescription(Tr.t("Relief of the parcel: slope %s", "Relieful parcelei: panta %s").replace("%s", t.slopeText()));
		}

		private static int clamp(int v) {
			return Math.max(0, Math.min(255, v));
		}

		@Override
		protected void onDraw(Canvas c) {
			float W = getWidth(), H = getHeight();
			float sc = Math.min(W / t.w, H / t.h);
			float ox = (W - t.w * sc) / 2, oy = (H - t.h * sc) / 2;
			paint.setFilterBitmap(false);
			c.drawBitmap(bmp, null, new android.graphics.RectF(ox, oy, ox + t.w * sc, oy + t.h * sc), paint);
			// the lower places
			paint.setStyle(Paint.Style.FILL);
			paint.setColor(0x552B6CB0);
			for (int y = 0; y < t.h; y++)
				for (int x = 0; x < t.w; x++) if (t.low[y * t.w + x]) c.drawRect(ox + x * sc, oy + y * sc, ox + (x + 1) * sc, oy + (y + 1) * sc, paint);
			paint.setStyle(Paint.Style.STROKE);
			paint.setStrokeWidth(Math.max(1, sc * 0.18f));
			paint.setColor(0xFF2B6CB0);
			for (int y = 0; y < t.h; y++)
				for (int x = 0; x < t.w; x++) if (t.low[y * t.w + x]) {
					float l = ox + x * sc, tp = oy + y * sc;
					c.drawLine(l, tp + sc, l + sc, tp, paint);
				}
			// the outline
			if (p.corners != null) {
				Path path = new Path();
				int n = p.corners.length / 2;
				for (int i = 0; i < n; i++) {
					float x = ox + (float) ((p.corners[2 * i + 1] - t.lon0) / t.dLon) * sc, y = oy + (float) ((t.lat0 - p.corners[2 * i]) / t.dLat) * sc;
					if (i == 0) path.moveTo(x, y);
					else path.lineTo(x, y);
				}
				path.close();
				paint.setStrokeWidth(5f * k.dp);
				paint.setColor(0xCCFFFFFF);
				c.drawPath(path, paint);
				paint.setStrokeWidth(2.4f * k.dp);
				paint.setColor(0xFF09090B);
				paint.setPathEffect(new android.graphics.DashPathEffect(new float[] { 7 * k.dp, 4 * k.dp }, 0));
				c.drawPath(path, paint);
				paint.setPathEffect(null);
				// the arrow: from the middle of the parcel, downhill
				if (!Double.isNaN(t.aspect) && t.slopeMean >= 0.4) {
					double cx = 0, cy = 0;
					for (int i = 0; i < n; i++) {
						cx += ox + (p.corners[2 * i + 1] - t.lon0) / t.dLon * sc;
						cy += oy + (t.lat0 - p.corners[2 * i]) / t.dLat * sc;
					}
					cx /= n;
					cy /= n;
					double a = Math.toRadians(t.aspect), len = 18 * k.dp, dx = Math.sin(a), dy = -Math.cos(a);
					float x1 = (float) (cx - dx * len / 2), y1 = (float) (cy - dy * len / 2), x2 = (float) (cx + dx * len / 2), y2 = (float) (cy + dy * len / 2);
					paint.setStrokeWidth(3 * k.dp);
					paint.setStrokeCap(Paint.Cap.ROUND);
					c.drawLine(x1, y1, x2, y2, paint);
					paint.setStyle(Paint.Style.FILL);
					Path ah = new Path();
					double bx = -dy, by = dx;
					ah.moveTo(x2 + (float) (dx * 7 * k.dp), y2 + (float) (dy * 7 * k.dp));
					ah.lineTo(x2 + (float) (bx * 5 * k.dp), y2 + (float) (by * 5 * k.dp));
					ah.lineTo(x2 - (float) (bx * 5 * k.dp), y2 - (float) (by * 5 * k.dp));
					ah.close();
					c.drawPath(ah, paint);
				}
			}
		}
	}
}
