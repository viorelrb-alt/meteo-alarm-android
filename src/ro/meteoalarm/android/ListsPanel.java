package ro.meteoalarm.android;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.333 (Viorel 25.12, macheta liste-localitati/macheta): Settings > Town lists. The countries whose lists are on the
 * phone (places, the date of the list, size, a bin to delete), "Check now" (the lists on GitHub are read at once, with a
 * report), "Add a country" (a sheet with ticks and the total size), and the switch for the download on arrival.
 * The countries are laid out in as many columns as the width allows; the buttons are as wide as their text.
 */
final class ListsPanel {
	private final Context ctx;
	private final boolean dark;
	private final Typeface reg, bold;
	private final float dp;
	private final ro.meteoalarm.android.core.Screen screen;
	private final Handler h = new Handler(Looper.getMainLooper());
	private Dialog d;
	private LinearLayout col, body;
	private float ts;
	private boolean pending;
	/** The window's width in px and whether it is wide enough for two columns (phone in landscape, tablet). */
	private int inner;
	private boolean wide;

	ListsPanel(Context ctx, boolean dark, Typeface reg, Typeface bold, ro.meteoalarm.android.core.Screen screen) {
		this.ctx = ctx;
		this.dark = dark;
		this.reg = reg;
		this.bold = bold;
		this.screen = screen;
		this.dp = ctx.getResources().getDisplayMetrics().density;
		this.ts = TextSize.get(ctx);
	}

	private int px(float v) {
		return Math.round(v * dp);
	}

	private int ink() {
		return Theme.ink(dark);
	}

	private int dim() {
		return Theme.dim(dark);
	}

	private final Places.Listener listener = new Places.Listener() {
		public void changed() {
			if (pending) return;
			pending = true;
			h.postDelayed(new Runnable() {
				public void run() {
					pending = false;
					if (mainD != null && mainD.isShowing() && picker == null) draw();
				}
			}, 120);
		}
	};

	void show() {
		Log.i(ctx, "LISTE", "fereastra Liste de localități deschisă");
		frame(Tr.t("Town lists", "Liste de localități"), Tr.t("Checked and saved on the phone", "Verificate și salvate în telefon"), null);
		mainD = d;
		mainBody = body;
		mainCol = col;
		// v3.032.04 (Viorel 31.12): the window is as tall as what it holds, up to the whole screen
		FrameLayout.LayoutParams small = (FrameLayout.LayoutParams) col.getLayoutParams();
		small.height = ViewGroup.LayoutParams.WRAP_CONTENT;
		small.gravity = Gravity.CENTER;
		col.setLayoutParams(small);
		d.show();
		draw();
		// the lists of the countries may be added: the index must be on the phone
		new Thread(new Runnable() {
			public void run() {
				Places.loadIndex(ctx);
			}
		}).start();
	}

	// --- the window ---------------------------------------------------------------------------------------------------

	/** The sheet of glass: TITLE with Aa and ✕, SUB under it, EXTRA views in the title row (wide sheets), then the body. */
	private void frame(String title, String sub, List<View> extra) {
		final Dialog dd = new Dialog(ctx, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
		d = dd;
		final Window w = dd.getWindow();
		w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
		final FrameLayout root = new FrameLayout(ctx);
		col = new Sheet(ctx, dd);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setPadding(px(18), px(12), px(18), px(14));
		android.graphics.drawable.GradientDrawable pb = Glass.panelBg(dark, 26 * dp, dp);
		pb.setColor(Theme.page(dark)); // v2.340: always opaque, the main screen no longer shows through
		col.setBackground(pb);
		final android.util.DisplayMetrics m = ctx.getResources().getDisplayMetrics();
		final View shade = new View(ctx);
		shade.setBackgroundColor(0);
		final FrameLayout.LayoutParams shl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
		shl.topMargin = TopBand.shadeTop(ctx, null);
		root.addView(shade, shl);
		if (inner == 0) { // the first sheet: the width of the screen; later the sheet itself measures it (the phone may be turned)
			int pw0 = Math.min(m.widthPixels - px(24), px(1100));
			inner = pw0 - px(36);
			wide = pw0 >= px(640);
		}
		final FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL);
		cl.leftMargin = px(12);
		cl.rightMargin = px(12);
		cl.topMargin = Math.max(shl.topMargin, px(12)) + px(8);
		cl.bottomMargin = px(14);
		root.addView(col, cl);
		root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
			public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets in) {
				int bh = TopBand.shadeTop(ctx, root);
				shl.topMargin = bh;
				cl.topMargin = Math.max(bh, px(12)) + px(8);
				shade.requestLayout();
				col.requestLayout();
				return in;
			}
		});
		LinearLayout head = new LinearLayout(ctx);
		head.setGravity(Gravity.CENTER_VERTICAL);
		LinearLayout tt = new LinearLayout(ctx);
		tt.setOrientation(LinearLayout.VERTICAL);
		FitText t = new FitText(ctx, 1, 0.5f).title();
		t.setTypeface(bold);
		t.setTextColor(ink());
		t.setIncludeFontPadding(false);
		t.setTextSize(24);
		t.setText(title.toUpperCase());
		tt.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		TextView st = text(13.5f, false, dim());
		st.setText(sub);
		st.setPadding(0, px(3), 0, 0);
		tt.addView(st);
		head.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		// v3.023.03: the (?) of the window
		if (ctx instanceof android.app.Activity) head.addView(SheetHelp.tourButton((android.app.Activity) ctx, dark, title, SheetHelp.lists(), WinTours.lists()));
		if (extra != null) for (View v : extra) {
			LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(v.getTag() instanceof Integer ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT, v.getTag() instanceof Integer ? (Integer) v.getTag() : 0);
			el.leftMargin = px(12);
			el.rightMargin = px(4);
			head.addView(v, el);
		}
		final SizeOverlay sizer = screen != null ? new SizeOverlay(ctx, screen) : null;
		if (sizer != null) {
			TextView aa = text(17, true, ink());
			aa.setText("Aa");
			aa.setGravity(Gravity.CENTER);
			aa.setContentDescription(Tr.t("Text size", "Mărimea textului"));
			aa.setBackground(Glass.pill(Glass.disc(dark), Glass.edge(dark), 24 * dp, dp));
			aa.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					sizer.show(new SizeOverlay.Listener() {
						public void sized(float s, boolean save) {
							ts = s;
							if (picker == dd) pick(); else draw();
						}
					});
				}
			});
			LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(px(56), px(48));
			al.leftMargin = px(8);
			al.rightMargin = px(8);
			head.addView(aa, al);
		}
		View x = new View(ctx);
		x.setBackground(Glass.closeIcon(dark, dp));
		x.setContentDescription(Tr.t("Close", "Închide"));
		x.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				dd.dismiss();
			}
		});
		head.addView(x, new LinearLayout.LayoutParams(px(48), px(48)));
		col.addView(head);
		col.addView(new View(ctx), new LinearLayout.LayoutParams(1, px(10)));
		body = new LinearLayout(ctx);
		body.setOrientation(LinearLayout.VERTICAL);
		col.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
		if (sizer != null) root.addView(sizer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		dd.setContentView(root);
		w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
		w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
		TopBand.fullScreen(w, dark);
		if (android.os.Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
		w.getDecorView().setPadding(0, 0, 0, 0);
		w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
	}

	// --- small parts --------------------------------------------------------------------------------------------------

	private TextView text(float sp, boolean b, int color) {
		TextView t = new TextView(ctx);
		t.setTypeface(b ? bold : reg);
		TextSize.size(t, sp, ts);
		t.setTextColor(color);
		t.setIncludeFontPadding(false);
		return t;
	}

	private LinearLayout card() {
		LinearLayout c = new LinearLayout(ctx);
		c.setOrientation(LinearLayout.VERTICAL);
		c.setBackground(Glass.cardBg(dark, 16 * dp, dp));
		c.setPadding(px(14), px(12), px(14), px(12));
		return c;
	}

	/** A button as wide as its text (min height 52 dp); FILLED = the main one of the window. */
	private TextView button(String label, boolean filled, final Runnable tap) {
		TextView b = text(17, true, filled ? Theme.onPastel(dark) : ink());
		b.setText(label);
		b.setGravity(Gravity.CENTER);
		b.setMinHeight(px(52));
		b.setPadding(px(22), px(8), px(22), px(8));
		b.setBackground(Glass.pill(filled ? Theme.pastel(dark) : Glass.disc(dark), filled ? 0 : Glass.edge(dark), 30 * dp, dp));
		b.setContentDescription(label);
		if (tap == null) b.setAlpha(0.5f);
		else b.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				tap.run();
			}
		});
		return b;
	}

	private LinearLayout.LayoutParams wrap(int top) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		l.topMargin = px(top);
		return l;
	}

	private LinearLayout.LayoutParams full(int top) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		l.topMargin = px(top);
		return l;
	}

	private String num(int n) {
		String lang = Tr.lang();
		return NumberFormat.getIntegerInstance(new Locale(lang.equals("us") ? "en" : lang)).format(n);
	}

	private String mb(long bytes) {
		if (bytes < 100000) return Math.max(1, Math.round(bytes / 1000.0)) + " KB";
		double v = bytes / 1e6;
		String s = v < 0.095 ? String.format(Locale.US, "%.2f", v) : String.format(Locale.US, "%.1f", v);
		return s.replace('.', Tr.dot()) + " MB";
	}

	/** A small box with a word in capitals under a row (where the list comes from). */
	private TextView tag(String s) {
		TextView t = text(12, true, dim());
		t.setText(s.toUpperCase());
		t.setPadding(px(8), px(2), px(8), px(2));
		t.setBackground(Glass.pill(0, Glass.edge(dark), 10 * dp, dp));
		return t;
	}

	/** The bin of a list: a round button with a bin drawn in it. */
	private View bin(final String name, final Runnable tap) {
		View v = new View(ctx) {
			@Override
			protected void onDraw(Canvas c) {
				Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
				p.setStyle(Paint.Style.STROKE);
				p.setStrokeCap(Paint.Cap.ROUND);
				p.setStrokeJoin(Paint.Join.ROUND);
				p.setColor(ink());
				p.setStrokeWidth(2f * dp);
				float s = Math.min(getWidth(), getHeight()) / 24f;
				c.translate(getWidth() / 2f - 12 * s, getHeight() / 2f - 12 * s);
				c.scale(s * 0.9f, s * 0.9f);
				c.translate(1.3f, 1.3f);
				Path q = new Path();
				q.moveTo(4, 7);
				q.lineTo(20, 7);
				q.moveTo(9, 7);
				q.lineTo(9, 4);
				q.lineTo(15, 4);
				q.lineTo(15, 7);
				q.moveTo(6.5f, 7);
				q.lineTo(7.5f, 20);
				q.lineTo(16.5f, 20);
				q.lineTo(17.5f, 7);
				q.moveTo(10.2f, 11);
				q.lineTo(10.2f, 16.5f);
				q.moveTo(13.8f, 11);
				q.lineTo(13.8f, 16.5f);
				p.setStrokeWidth(2f * dp / (s * 0.9f));
				c.drawPath(q, p);
			}
		};
		v.setBackground(Glass.pill(Glass.disc(dark), Glass.edge(dark), 24 * dp, dp));
		v.setContentDescription(Tr.t("Delete the list: ", "Șterge lista: ") + name);
		v.setOnClickListener(new View.OnClickListener() {
			public void onClick(View x) {
				tap.run();
			}
		});
		return v;
	}

	private View bar(int pct) {
		FrameLayout f = new FrameLayout(ctx);
		f.setBackground(Glass.pill(Glass.edge(dark), 0, 4 * dp, dp));
		View in = new View(ctx);
		in.setBackground(Glass.pill(Theme.pastel(dark), 0, 4 * dp, dp));
		f.addView(in, new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT));
		final int p = Math.max(0, Math.min(100, pct));
		f.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
				View c = ((FrameLayout) v).getChildAt(0);
				ViewGroup.LayoutParams lp = c.getLayoutParams();
				int w = (r - l) * p / 100;
				if (lp.width != w) {
					lp.width = w;
					c.setLayoutParams(lp);
				}
			}
		});
		return f;
	}

	/** ITEMS in rows of as many columns as MINDP allows in WIDTH px (one column when only one fits). */
	private LinearLayout grid(List<View> items, int width, float minDp) {
		int cols = Math.max(1, (int) (width / (px(minDp) * Math.max(1f, ts))));
		LinearLayout g = new LinearLayout(ctx);
		g.setOrientation(LinearLayout.VERTICAL);
		for (int i = 0; i < items.size(); i += cols) {
			LinearLayout r = new LinearLayout(ctx);
			for (int k = 0; k < cols; k++) {
				LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
				if (k > 0) l.leftMargin = px(20);
				if (i + k < items.size()) r.addView(items.get(i + k), l);
				else r.addView(new View(ctx), l);
			}
			g.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		return g;
	}

	private View line() {
		View v = new View(ctx);
		v.setBackgroundColor(Glass.edge(dark));
		v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(dp))));
		return v;
	}

	// --- the main window ----------------------------------------------------------------------------------------------

	private void draw() {
		if (body == null) return;
		// v3.030.05 (Viorel 30.12): the scroll stays where it was (a switch or a deletion built the window anew and it jumped up)
		final int[] ys = scrollYs(body);
		drawNew();
		restoreYs(body, ys);
	}

	private static void collectScrolls(View v, List<ScrollView> to) {
		if (v instanceof ScrollView) to.add((ScrollView) v);
		else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collectScrolls(((ViewGroup) v).getChildAt(i), to);
	}

	private static int[] scrollYs(ViewGroup host) {
		List<ScrollView> l = new ArrayList<ScrollView>();
		collectScrolls(host, l);
		int[] y = new int[l.size()];
		for (int i = 0; i < y.length; i++) y[i] = l.get(i).isAttachedToWindow() ? l.get(i).getScrollY() : 0;
		return y;
	}

	private static void restoreYs(ViewGroup host, int[] ys) {
		List<ScrollView> l = new ArrayList<ScrollView>();
		collectScrolls(host, l);
		for (int i = 0; i < l.size() && i < ys.length; i++) UiKit.restoreY(l.get(i), ys[i]);
	}

	private void drawNew() {
		body.removeAllViews();
		final LinearLayout summary = summary(), list = listCard(), auto = autoCard();
		if (wide) {
			LinearLayout row = new LinearLayout(ctx);
			int gap = px(12);
			int leftW = (inner - gap) * 42 / 100;
			LinearLayout left = new LinearLayout(ctx);
			left.setOrientation(LinearLayout.VERTICAL);
			left.addView(summary);
			left.addView(auto, full(12));
			ScrollView ls = new ScrollView(ctx);
			ls.addView(left);
			row.addView(ls, new LinearLayout.LayoutParams(leftW, ViewGroup.LayoutParams.MATCH_PARENT));
			ScrollView rs = new ScrollView(ctx);
			rs.addView(listBlock(list, inner - gap - leftW));
			LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
			rl.leftMargin = gap;
			row.addView(rs, rl);
			// v2.340 (Viorel 25.12): the title "On the phone" goes up over both columns, so the box of the countries starts at the top, level with the grey box
			View hd0 = list.getChildAt(0);
			list.removeViewAt(0);
			body.addView(hd0, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			body.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		} else {
			LinearLayout all = new LinearLayout(ctx);
			all.setOrientation(LinearLayout.VERTICAL);
			all.addView(summary);
			all.addView(listBlock(list, inner), full(12));
			all.addView(auto, full(12));
			ScrollView sv = new ScrollView(ctx);
			sv.addView(all);
			body.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		}
	}

	private View listBlock(LinearLayout list, int width) {
		return list;
	}

	/** The top card: the state of the check, and the buttons Check now / Add a country. */
	private LinearLayout summary() {
		LinearLayout c = card();
		Places.Report r = Places.report;
		long last = Fetcher.prefs(ctx).getLong("lstAt", 0);
		boolean busy = Places.checking;
		String head, sub = null;
		StringBuilder lines = null;
		boolean tick = false;
		String again = Tr.t("Check now", "Verifică acum");
		if (busy) {
			head = Tr.t("Checking the lists…", "Verific listele…");
			String ar = Places.stepArea;
			sub = Places.stepDone + " " + Tr.t("of", "din") + " " + Places.stepTotal + " " + Tr.t("checked", "verificate") + (ar != null ? " · " + Places.name(ctx, ar) : "");
		} else if (r != null && r.state.equals("net")) {
			head = Tr.t("No internet", "Fără internet");
			sub = Tr.t("The lists on the phone still work.", "Listele din telefon merg și acum.");
			again = Tr.t("Try again", "Încearcă din nou");
		} else if (r != null && r.state.equals("busy")) {
			head = Tr.t("A download is going on", "O descărcare e în curs");
			sub = Tr.t("Try again in a moment.", "Încearcă peste puțin.");
			again = Tr.t("Try again", "Încearcă din nou");
		} else if (r != null && r.state.equals("err")) {
			head = Tr.t("The check did not work", "Verificarea nu a mers");
			sub = r.err;
			again = Tr.t("Try again", "Încearcă din nou");
		} else if (r != null) {
			tick = true;
			head = Tr.t("Checked now, ", "Verificat acum, ") + time(r.at);
			lines = new StringBuilder();
			for (String[] x : r.rows) {
				if (x[1].equals("ok")) continue;
				if (lines.length() > 0) lines.append('\n');
				lines.append(Places.name(ctx, x[0])).append(": ");
				if (x[1].equals("err")) lines.append(Tr.t("could not be taken", "nu s-a putut lua"));
				else {
					lines.append(Tr.t("new list", "listă nouă"));
					String o = Places.shortDate(x[2]), n = Places.shortDate(x[3]);
					if (n.length() > 0) lines.append(" (").append(o.length() > 0 ? o + " → " : "").append(n).append(')');
				}
			}
			if (lines.length() == 0) lines.append(Tr.t("All the lists are up to date.", "Toate listele sunt la zi."));
			again = Tr.t("Check again", "Verifică din nou");
		} else if (last > 0) {
			tick = true;
			head = Tr.t("The lists are up to date", "Listele sunt la zi");
			sub = Tr.t("Last check: ", "Ultima verificare: ") + stamp(last) + " · " + Tr.t("source: the project's GitHub", "sursa: GitHub-ul proiectului");
		} else {
			head = Tr.t("The lists on the phone", "Listele din telefon");
			sub = Tr.t("source: the project's GitHub", "sursa: GitHub-ul proiectului");
		}
		TextView t = text(17.5f, true, ink());
		t.setText((tick ? "✓ " : "") + head);
		c.addView(t);
		if (sub != null) {
			TextView s = TextSize.fixed(text(12, false, dim()), 12); // v3.032.02: the source, always small
			s.setText(sub);
			s.setPadding(0, px(5), 0, 0);
			c.addView(s);
		}
		if (lines != null) {
			TextView s = text(15, false, ink());
			s.setText(lines.toString());
			s.setPadding(0, px(6), 0, 0);
			c.addView(s);
		}
		if (busy && Places.stepTotal > 0) c.addView(bar(Places.stepDone * 100 / Places.stepTotal), sized(8, 10));
		if (Places.addErr != null) {
			TextView s = text(14, false, dim());
			s.setText(Tr.t("Download failed: ", "Descărcarea nu a venit: ") + Places.addErr);
			s.setPadding(0, px(8), 0, 0);
			c.addView(s);
		}
		// the buttons, as wide as their text; one under the other when they do not fit side by side
		final boolean downloading = Places.dlArea != null;
		Runnable check = busy ? null : new Runnable() {
			public void run() {
				Places.report = null;
				Places.addErr = null;
				Places.check(ctx, listener);
			}
		};
		Runnable add = (busy || downloading) ? null : new Runnable() {
			public void run() {
				pick();
			}
		};
		TextView b1 = (TextView) Tour.mark(button(busy ? Tr.t("Checking…", "Se verifică…") : again, true, check), "ls_check");
		TextView b2 = (TextView) Tour.mark(button(Tr.t("Add a country", "Adaugă o țară"), false, add), "ls_add");
		int need = Math.round(b1.getPaint().measureText(b1.getText().toString()) + b2.getPaint().measureText(b2.getText().toString())) + px(22 * 4 + 10);
		LinearLayout bs = new LinearLayout(ctx);
		if (need > (wide ? (inner - px(12)) * 42 / 100 - px(28) : inner - px(28))) {
			bs.setOrientation(LinearLayout.VERTICAL);
			bs.addView(b1, wrap(0));
			bs.addView(b2, wrap(8));
		} else {
			bs.addView(b1, wrap(0));
			LinearLayout.LayoutParams l = wrap(0);
			l.leftMargin = px(10);
			bs.addView(b2, l);
		}
		LinearLayout.LayoutParams bl = full(12);
		c.addView(bs, bl);
		return c;
	}

	private LinearLayout.LayoutParams sized(int h, int top) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(h));
		l.topMargin = px(top);
		return l;
	}

	private String time(long t) {
		return new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date(t));
	}

	private String stamp(long t) {
		java.util.Calendar a = java.util.Calendar.getInstance(), b = java.util.Calendar.getInstance();
		b.setTimeInMillis(t);
		boolean today = a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) && a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR);
		return today ? Tr.t("today, ", "azi, ") + time(t) : new java.text.SimpleDateFormat("dd.MM, HH:mm", Locale.US).format(new java.util.Date(t));
	}

	/** The lists on the phone: header with the total, then the countries in columns. */
	private LinearLayout listCard() {
		List<Places.Entry> es = Places.entries(ctx);
		long total = 0;
		int n = es.size();
		for (Places.Entry e : es) total += e.bytes;
		final String dl = Places.dlArea;
		List<String> q;
		synchronized (Places.queued) {
			q = new ArrayList<String>(Places.queued);
		}
		LinearLayout out = new LinearLayout(ctx);
		out.setOrientation(LinearLayout.VERTICAL);
		TextView hd = text(13, true, dim());
		hd.setText((Tr.t("On the phone", "În telefon") + " · " + n + " " + (n == 1 ? Tr.t("country", "țară") : Tr.t("countries", "țări")) + (total > 0 ? " · " + mb(total) : "")).toUpperCase());
		hd.setPadding(px(4), px(2), 0, px(6));
		out.addView(Tour.mark(hd, "ls_countries"));
		LinearLayout c = card();
		c.setPadding(px(14), px(4), px(14), px(4));
		List<View> rows = new ArrayList<View>();
		Set<String> have = new HashSet<String>();
		for (Places.Entry e : es) {
			have.add(e.area);
			rows.add(row(e));
		}
		for (String a : q) if (!have.contains(a)) rows.add(pendingRow(a, a.equals(dl)));
		int w = wide ? (inner - px(12)) * 58 / 100 - px(28) : inner - px(28);
		c.addView(grid(rows, w, 300));
		out.addView(c);
		return out;
	}

	private View pendingRow(String a, boolean now) {
		LinearLayout r = new LinearLayout(ctx);
		r.setOrientation(LinearLayout.VERTICAL);
		r.setPadding(0, px(12), 0, px(12));
		TextView n = text(17, true, ink());
		n.setText(Places.name(ctx, a));
		r.addView(n);
		TextView s = text(14, false, dim());
		s.setText(now ? Tr.t("downloading · ", "se descarcă · ") + Places.dlPct + "%" : Tr.t("waiting", "așteaptă"));
		s.setPadding(0, px(2), 0, 0);
		r.addView(s);
		if (now) r.addView(bar(Places.dlPct), sized(8, 6));
		r.setMinimumHeight(px(64));
		return r;
	}

	private View row(final Places.Entry e) {
		LinearLayout r = new LinearLayout(ctx);
		r.setGravity(Gravity.CENTER_VERTICAL);
		r.setPadding(0, px(8), 0, px(8));
		r.setMinimumHeight(px(64));
		LinearLayout tx = new LinearLayout(ctx);
		tx.setOrientation(LinearLayout.VERTICAL);
		TextView n = text(17, true, ink());
		n.setText(e.name);
		tx.addView(n);
		TextView s = text(14, false, dim());
		s.setText(num(e.count) + " " + Tr.t("places", "localități") + (e.date.length() > 0 ? " · " + Tr.t("list from ", "lista din ") + e.date : ""));
		s.setPadding(0, px(2), 0, 0);
		tx.addView(s);
		String why = e.kind == 0 ? Tr.t("In the app", "În aplicație") : e.kind == 1 ? Tr.t("Added", "Adăugată")
				: Tr.t("On arrival", "La sosire");
		TextView tg = tag(why);
		tx.addView(tg, wrap(5));
		r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		if (e.bytes > 0) {
			TextView m = text(14, true, dim());
			m.setText(mb(e.bytes));
			m.setPadding(px(8), 0, px(6), 0);
			r.addView(m);
		}
		if (e.kind != 0) r.addView(bin(e.name, new Runnable() {
			public void run() {
				confirmDelete(e);
			}
		}), new LinearLayout.LayoutParams(px(48), px(48)));
		r.setContentDescription(e.name + ", " + s.getText() + ", " + why);
		return r;
	}

	private void confirmDelete(final Places.Entry e) {
		Ask.show(ctx, dark, Tr.t("Delete the list of ", "Ștergi lista pentru ") + e.name + "?",
				Tr.t("The towns you saved stay. The list does not come back by itself.", "Localitățile salvate de tine rămân. Lista nu se mai descarcă singură."), null,
				Tr.t("Delete", "Șterge"), Tr.t("Cancel", "Anulează"), true, -1, new Ask.Pick() {
					public void pick(int b) {
						if (b == 1) {
							Places.remove(ctx, e.area);
							draw();
						}
					}
				});
	}

	private LinearLayout autoCard() {
		LinearLayout c = card();
		Tour.mark(c, "ls_auto");
		c.setOrientation(LinearLayout.HORIZONTAL);
		c.setGravity(Gravity.CENTER_VERTICAL);
		LinearLayout tx = new LinearLayout(ctx);
		tx.setOrientation(LinearLayout.VERTICAL);
		TextView t = text(17, true, ink());
		t.setText(Tr.t("Download automatically when I arrive in another country", "Descarcă automat când ajung în altă țară"));
		tx.addView(t);
		TextView s = TextSize.fixed(text(14, false, dim()), 12);
		s.setText(Tr.t("Internet only; unused lists are deleted after 60 days.", "Doar cu internet; lista nefolosită se șterge după 60 de zile."));
		s.setPadding(0, px(4), 0, 0);
		tx.addView(s);
		c.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		final boolean on = Places.auto(ctx);
		View sw = new View(ctx) {
			@Override
			protected void onDraw(Canvas cv) {
				Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
				float w = getWidth(), hh = getHeight();
				p.setColor(on ? Theme.pastel(dark) : Theme.veil(dark, dark ? 0.2f : 0.16f));
				cv.drawRoundRect(new android.graphics.RectF(0, 0, w, hh), hh / 2, hh / 2, p);
				p.setColor(dark ? Theme.page(true) : 0xFFFFFFFF);
				cv.drawCircle(on ? w - hh / 2 : hh / 2, hh / 2, hh / 2 - 4 * dp, p);
			}
		};
		LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(px(56), px(32));
		sl.leftMargin = px(12);
		c.addView(sw, sl);
		c.setContentDescription(t.getText() + (on ? ", ✓" : ""));
		c.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Places.auto(ctx, !on);
				draw();
			}
		});
		return c;
	}

	// --- Add a country --------------------------------------------------------------------------------------------------

	private boolean opaque;
	/**
	 * The sheet: as wide as the screen allows (1100 dp at most). When its width changes (the phone is turned) the window is
	 * drawn again for the new width, the ticks of "Add a country" stay.
	 */
	private final class Sheet extends LinearLayout {
		private final Dialog owner;
		private int lastInner;

		Sheet(Context c, Dialog owner) {
			super(c);
			this.owner = owner;
			lastInner = inner;
		}

		@Override
		protected void onMeasure(int wSpec, int hSpec) {
			int pw = Math.min(MeasureSpec.getSize(wSpec), px(1100));
			super.onMeasure(MeasureSpec.makeMeasureSpec(pw, MeasureSpec.EXACTLY), hSpec);
			int in = pw - px(36);
			if (in != lastInner) {
				lastInner = in;
				inner = in;
				wide = pw >= px(640);
				h.post(new Runnable() {
					public void run() {
						if (!owner.isShowing()) return;
						if (owner == picker) pick();
						else if (owner == mainD && picker == null) ListsPanel.this.draw();
					}
				});
			}
		}
	}
	private Dialog picker, mainD;
	private LinearLayout mainBody, mainCol;
	private Runnable fillPicker;
	private LinearLayout pickList;
	private final Set<String> chosen = new HashSet<String>();
	private String query = "";

	/** The sheet "Add a country": search, the countries in columns with ticks, the button with the total. */
	private void pick() {
		if (picker == null) {
			chosen.clear();
			query = "";
			Log.i(ctx, "LISTE", "fereastra „Adaugă o țară” deschisă");
		} else picker.dismiss(); // text size changed or the index came: drawn again, the ticks stay
		buildPicker();
	}

	private void buildPicker() {
		final List<Places.Option> opts = Places.options(ctx);
		opaque = true;
		final EditText q = new EditText(ctx);
		q.setTypeface(reg);
		TextSize.size(q, 17, ts);
		q.setTextColor(ink());
		q.setHintTextColor(dim());
		q.setHint(Tr.t("Search the country", "Caută țara"));
		q.setSingleLine(true);
		q.setText(query);
		q.setMinHeight(px(52));
		q.setPadding(px(18), 0, px(18), 0);
		q.setBackground(Glass.pill(Glass.disc(dark), Glass.edge(dark), 30 * dp, dp));
		q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
		final TextView dl = button("", true, null);
		List<View> extra = null;
		if (wide) {
			extra = new ArrayList<View>();
			q.setTag(1);
			extra.add(q);
			extra.add(dl);
		}
		// v2.347: "Best on Wi-Fi" sits under the title, so the list reaches the bottom edge of the window
		frame(Tr.t("Add a country", "Adaugă o țară"), Tr.t("The list is downloaded now, so you have it without internet", "Lista se descarcă acum, ca s-o ai și fără internet") + ". " + Tr.t("Best on Wi-Fi.", "Recomandat pe Wi-Fi."), extra);
		col.setPadding(px(18), px(12), px(18), 0);
		opaque = false;
		picker = d;
		d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
			public void onDismiss(android.content.DialogInterface x) {
				if (picker == x) {
					picker = null;
					d = mainD;
					body = mainBody;
					col = mainCol;
					draw();
				}
			}
		});
		final LinearLayout host = new LinearLayout(ctx);
		host.setOrientation(LinearLayout.VERTICAL);
		if (!wide) host.addView(q, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		final ScrollView sv = new ScrollView(ctx);
		final LinearLayout cardHost = new LinearLayout(ctx);
		cardHost.setOrientation(LinearLayout.VERTICAL);
		sv.addView(cardHost);
		LinearLayout.LayoutParams svl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
		if (!wide) svl.topMargin = px(10);
		// v2.346 (Viorel 25.12): the list fades out at its top and bottom edge, up to the edge of the window, instead of being cut straight
		FrameLayout svBox = new FrameLayout(ctx);
		svBox.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		int pageC = Theme.page(dark);
		View fTop = new View(ctx), fBot = new View(ctx);
		fTop.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[] { pageC, pageC & 0x00FFFFFF }));
		fBot.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[] { pageC & 0x00FFFFFF, pageC }));
		svBox.addView(fTop, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(18), Gravity.TOP));
		svBox.addView(fBot, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(18), Gravity.BOTTOM));
		host.addView(svBox, svl);
		// the button floats over the end of the list, once a country is ticked; the list can scroll above it
		pickList = cardHost;
		cardHost.setPadding(0, 0, 0, px(14));
		if (!wide) {
			FrameLayout.LayoutParams over = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
			over.bottomMargin = px(14);
			svBox.addView(dl, over);
		}
		body.addView(host, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		final Runnable fill = new Runnable() {
			public void run() {
				cardHost.removeAllViews();
				String f = query.trim().toLowerCase();
				List<View> items = new ArrayList<View>();
				for (final Places.Option o : opts) {
					if (f.length() > 0 && !(o.name.toLowerCase() + (o.area.startsWith("us-") ? Places.USA_ALIASES : "")).contains(f)) continue;
					items.add(optionRow(o, dl, opts));
				}
				LinearLayout c = card();
				c.setPadding(px(14), px(4), px(14), px(4));
				if (items.isEmpty()) {
					TextView e = text(15, false, dim());
					e.setText(opts.isEmpty() ? Tr.t("The list of countries comes with internet.", "Lista țărilor vine cu internet.") : Tr.t("No country with this name.", "Nicio țară cu acest nume."));
					e.setPadding(0, px(14), 0, px(14));
					c.addView(e);
				} else c.addView(grid(items, inner - px(28), 250));
				cardHost.addView(c);
				updateButton(dl, opts);
			}
		};
		q.addTextChangedListener(new TextWatcher() {
			public void beforeTextChanged(CharSequence s, int a, int b, int c) {
			}

			public void onTextChanged(CharSequence s, int a, int b, int c) {
			}

			public void afterTextChanged(Editable s) {
				query = s.toString();
				fill.run();
			}
		});
		fillPicker = fill;
		fill.run();
		d.show();
		if (opts.isEmpty()) new Thread(new Runnable() {
			public void run() {
				Places.loadIndex(ctx);
				h.post(new Runnable() {
					public void run() {
						if (picker != null && picker.isShowing()) pick();
					}
				});
			}
		}).start();
	}

	private LinearLayout.LayoutParams centered() {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		l.gravity = Gravity.CENTER_HORIZONTAL; // (the 3rd constructor argument is the weight, not the gravity: it made the button as tall as the list)
		l.topMargin = px(10);
		return l;
	}

	private View optionRow(final Places.Option o, final TextView dl, final List<Places.Option> opts) {
		LinearLayout r = new LinearLayout(ctx);
		r.setGravity(Gravity.CENTER_VERTICAL);
		r.setMinimumHeight(px(56));
		r.setPadding(0, px(4), 0, px(4));
		final boolean on = chosen.contains(o.area);
		View box = new View(ctx) {
			@Override
			protected void onDraw(Canvas c) {
				Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
				float s = Math.min(getWidth(), getHeight());
				android.graphics.RectF rc = new android.graphics.RectF(2 * dp, 2 * dp, s - 2 * dp, s - 2 * dp);
				if (on) {
					p.setColor(Theme.pastel(dark));
					c.drawRoundRect(rc, 7 * dp, 7 * dp, p);
					p.setColor(Theme.onPastel(dark));
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(2.6f * dp);
					p.setStrokeCap(Paint.Cap.ROUND);
					p.setStrokeJoin(Paint.Join.ROUND);
					Path t = new Path();
					t.moveTo(s * .25f, s * .52f);
					t.lineTo(s * .43f, s * .70f);
					t.lineTo(s * .76f, s * .32f);
					c.drawPath(t, p);
				} else {
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(2f * dp);
					p.setColor(dim());
					c.drawRoundRect(rc, 7 * dp, 7 * dp, p);
				}
			}
		};
		if (!o.have) r.addView(box, new LinearLayout.LayoutParams(px(28), px(28)));
		else r.addView(new View(ctx), new LinearLayout.LayoutParams(px(28), px(28)));
		TextView n = text(17, true, ink());
		n.setText(o.name);
		LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		nl.leftMargin = px(12);
		r.addView(n, nl);
		TextView m = text(14, true, o.have ? Theme.accent(dark) : dim());
		m.setText(o.have ? "✓ " + Tr.t("on the phone", "în telefon") : mb(o.bytes));
		r.addView(m);
		r.setContentDescription(o.name + ", " + m.getText() + (o.have ? "" : on ? ", " + Tr.t("chosen", "bifată") : ""));
		if (!o.have) r.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (!chosen.remove(o.area)) chosen.add(o.area);
				fillPicker.run();
			}
		});
		return r;
	}

	private void updateButton(final TextView dl, final List<Places.Option> opts) {
		final List<String> ch = new ArrayList<String>();
		long bytes = 0;
		for (Places.Option o : opts) if (chosen.contains(o.area) && !o.have) {
			ch.add(o.area);
			bytes += o.bytes;
		}
		// portrait: the button is there only with a tick (it lies over the list); wide: it stays in the title row
		if (!wide) {
			dl.setVisibility(ch.isEmpty() ? View.GONE : View.VISIBLE);
			dl.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
			pickList.setPadding(0, 0, 0, ch.isEmpty() ? px(14) : px(14 + 8) + dl.getMeasuredHeight()); // v3.040.03: the last country stands just over the button
		}
		if (ch.isEmpty()) {
			dl.setText(Tr.t("Choose the countries", "Alege țările"));
			dl.setAlpha(0.5f);
			dl.setOnClickListener(null);
			dl.setClickable(false);
			return;
		}
		int n = ch.size();
		dl.setText(Tr.t("Download", "Descarcă") + " " + n + " " + (n == 1 ? Tr.t("country", "țară") : Tr.t("countries", "țări")) + " · " + mb(bytes));
		dl.setAlpha(1f);
		dl.setContentDescription(dl.getText());
		dl.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (!Places.add(ctx, ch, listener)) {
					Toast.makeText(ctx, Tr.t("A download is going on", "O descărcare e în curs"), Toast.LENGTH_SHORT).show();
					return;
				}
				chosen.clear();
				picker.dismiss();
			}
		});
	}
}
