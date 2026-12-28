package ro.meteoalarm.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.026 (Viorel 28.12): the card on top of the Parcels list that invites the farmer to the map. It is as large as a
 * parcel's card; a drawing of a parcel with relief (coloured heights, contour lines, a hatched spot where water stays),
 * a grey translucent band with the title at the top, and a white line at the bottom to fold it (tap, or drag up).
 * Folded, it is a thin line of blended relief colours with a grey line under it that says what it is.
 * The drawing is made in code (no picture file), so it shows without internet.
 */
final class ParcelMapCard {
	static final String KEY = "plist_map_min";

	private ParcelMapCard() {
	}

	static boolean folded(FarmActivity a) {
		return Fetcher.prefs(a).getBoolean(KEY, false);
	}

	static void fold(FarmActivity a, boolean f) {
		Fetcher.prefs(a).edit().putBoolean(KEY, f).apply();
	}

	static String title(boolean empty) {
		return empty ? Tr.t("Open the map and choose your first parcel", "Deschide harta și alege prima ta parcelă")
				: Tr.t("View the parcels on the map", "Vezi parcelele pe hartă");
	}

	/** The drawing: a parcel turned so that it lies along the card, zoomed to fill it. */
	private static final class Terrain extends View {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

		Terrain(android.content.Context c) {
			super(c);
		}

		private void blob(Canvas c, float cx, float cy, float rx, float ry, int col) {
			c.save();
			c.translate(cx, cy);
			c.scale(1f, ry / rx);
			p.setStyle(Paint.Style.FILL);
			p.setShader(new RadialGradient(0, 0, rx * 1.35f, new int[] { col, col, col & 0x00FFFFFF }, new float[] { 0f, 0.35f, 1f }, Shader.TileMode.CLAMP));
			c.drawCircle(0, 0, rx * 1.35f, p);
			p.setShader(null);
			c.restore();
		}

		private void ring(Canvas c, float cx, float cy, float rx, float ry, float rot) {
			c.save();
			c.rotate(rot, cx, cy);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(1.3f);
			p.setColor(0xFFFFFFFF);
			c.drawOval(new RectF(cx - rx, cy - ry, cx + rx, cy + ry), p);
			c.restore();
		}

		@Override
		protected void onDraw(Canvas c) {
			float w = getWidth(), h = getHeight();
			// the drawing is made on a plane 420 x 127 (centre 200, 93.5) and covers the card
			float s = Math.max(w / 420f, h / 127f);
			c.save();
			c.translate(w / 2f - 200f * s, h / 2f - 93.5f * s);
			c.scale(s, s);
			c.rotate(16, 200, 95);
			p.setStyle(Paint.Style.FILL);
			p.setColor(0xFF46663A);
			c.drawRect(-300, -300, 700, 600, p);
			p.setColor(0xFF5F8530);
			c.drawRect(-300, 125, 700, 525, p);
			p.setColor(0xFF2E4426);
			c.drawRect(295, -300, 700, 100, p);
			p.setColor(0xFF4D6E3A);
			c.drawRect(-300, -300, 110, 75, p);
			p.setColor(0x80B9A98A);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(3);
			c.drawLine(-100, 80, 500, -20, p);
			Path poly = new Path();
			poly.moveTo(60, 150);
			poly.lineTo(130, 60);
			poly.lineTo(300, 22);
			poly.lineTo(340, 84);
			poly.lineTo(190, 168);
			poly.lineTo(100, 176);
			poly.close();
			c.save();
			c.clipPath(poly);
			p.setStyle(Paint.Style.FILL);
			p.setColor(0xFFC9C13A);
			c.drawRect(0, 0, 400, 200, p);
			blob(c, 115, 140, 60, 38, 0xFFE0782A);
			blob(c, 170, 128, 45, 30, 0xFFE8A935);
			blob(c, 215, 100, 45, 28, 0xFFC4C53A);
			blob(c, 275, 62, 55, 32, 0xFF58A840);
			blob(c, 150, 70, 34, 20, 0xFF7FB43F);
			ring(c, 118, 142, 30, 20, -15);
			ring(c, 125, 140, 52, 34, -15);
			ring(c, 275, 62, 22, 13, -20);
			ring(c, 270, 62, 42, 25, -20);
			Path pond = new Path();
			pond.addOval(new RectF(122, 57, 162, 79), Path.Direction.CW);
			p.setStyle(Paint.Style.FILL);
			p.setColor(0xFF2F63C8);
			c.drawPath(pond, p);
			c.save();
			c.clipPath(pond);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(2);
			p.setColor(0xFF9FC0FF);
			for (int x = 100; x < 190; x += 6) c.drawLine(x, 90, x + 30, 50, p);
			c.restore();
			c.restore();
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(2.5f);
			p.setColor(0xFFF1C232);
			c.drawPath(poly, p);
			c.restore();
		}
	}

	/** A card with rounded corners and an edge, as the parcels' cards have. */
	private static final class Rounded extends FrameLayout {
		private final UiKit k;
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

		/** The band with the title: the card is never lower than the band and a strip of the drawing under it. */
		View band;

		Rounded(FarmActivity a, UiKit k) {
			super(a);
			this.k = k;
		}

		@Override
		protected void onMeasure(int wm, int hm) {
			super.onMeasure(wm, hm);
			if (band == null) return;
			int need = band.getMeasuredHeight() + k.px(64);
			if (getMeasuredHeight() < need) super.onMeasure(wm, MeasureSpec.makeMeasureSpec(need, MeasureSpec.EXACTLY));
		}

		@Override
		protected void dispatchDraw(Canvas c) {
			float r = k.px(16);
			RectF rf = new RectF(k.px(1), k.px(1), getWidth() - k.px(1), getHeight() - k.px(1));
			Path clip = new Path();
			clip.addRoundRect(rf, r, r, Path.Direction.CW);
			c.save();
			c.clipPath(clip);
			super.dispatchDraw(c);
			c.restore();
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(k.px(1));
			p.setColor(k.edge);
			c.drawRoundRect(rf, r, r, p);
		}
	}

	/** The line to fold or unfold the card: a white pill with a thin dark ring, light on any picture. */
	private static final class Pill extends View {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final UiKit k;
		private final boolean shadow;

		Pill(FarmActivity a, UiKit k, boolean shadow) {
			super(a);
			this.k = k;
			this.shadow = shadow;
		}

		@Override
		protected void onDraw(Canvas c) {
			float w = k.px(54), h = k.px(6), cx = getWidth() / 2f, cy = getHeight() / 2f;
			RectF rf = new RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(k.px(1.5f));
			p.setColor(shadow ? 0x8C000000 : 0x73000000);
			c.drawRoundRect(rf, h, h, p);
			p.setStyle(Paint.Style.FILL);
			p.setColor(0xFFF4F6FB);
			c.drawRoundRect(rf, h, h, p);
		}
	}

	/** Drag in the direction DIR (-1 up, +1 down) by more than a thumb's slop: DO runs; a tap is left to the click. */
	private static void drag(final View v, final int dir, final Runnable go) {
		v.setOnTouchListener(new View.OnTouchListener() {
			float y0;

			public boolean onTouch(View view, MotionEvent e) {
				switch (e.getActionMasked()) {
				case MotionEvent.ACTION_DOWN:
					y0 = e.getRawY();
					view.getParent().requestDisallowInterceptTouchEvent(true);
					return false;
				case MotionEvent.ACTION_UP:
					if ((e.getRawY() - y0) * dir > view.getResources().getDisplayMetrics().density * 24) {
						view.setPressed(false);
						go.run();
						return true;
					}
					return false;
				default:
					return false;
				}
			}
		});
	}

	/** The open card. EMPTY: no parcel yet (it stays open, has no line to fold). */
	static View open(final FarmActivity act, final UiKit k, final boolean empty, final Runnable go, final Runnable fold) {
		Rounded f = new Rounded(act, k);
		f.setMinimumHeight(k.px(112));
		f.addView(new Terrain(act), new FrameLayout.LayoutParams(-1, -1));
		TextView t = k.text(title(empty), 15, 0xFFFFFFFF, true);
		t.setBackgroundColor(0x8C282C34);
		t.setPadding(k.px(14), k.px(6), k.px(14), k.px(6));
		t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		f.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
		f.band = t;
		f.setContentDescription(title(empty));
		f.setClickable(true);
		f.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				go.run();
			}
		});
		if (!empty) {
			View h = new Pill(act, k, true);
			h.setContentDescription(Tr.t("Fold the map card", "Strânge cardul hărții"));
			h.setClickable(true);
			h.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					fold.run();
				}
			});
			drag(h, -1, fold);
			f.addView(h, new FrameLayout.LayoutParams(k.px(140), k.px(30), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
		}
		return f;
	}

	/** The folded card: a thin line of blended relief colours and a grey line under it. */
	static View line(final FarmActivity act, final UiKit k, final Runnable go, final Runnable unfold) {
		LinearLayout col = new LinearLayout(act);
		col.setOrientation(LinearLayout.VERTICAL);
		FrameLayout bar = new FrameLayout(act) {
			private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void dispatchDraw(Canvas c) {
				float w = getWidth(), h = getHeight(), r = h / 2f;
				RectF rf = new RectF(k.px(1), k.px(1), w - k.px(1), h - k.px(1));
				Path clip = new Path();
				clip.addRoundRect(rf, r, r, Path.Direction.CW);
				c.save();
				c.clipPath(clip);
				p.setStyle(Paint.Style.FILL);
				p.setColor(0xFFD9B84A);
				c.drawRect(0, 0, w, h, p);
				int[] col = { 0xFF4F9A3C, 0xFFB9C63A, 0xFFECC93A, 0xFFE0782A, 0xFF2F63C8 };
				float[] at = { 0.08f, 0.30f, 0.52f, 0.72f, 0.93f };
				for (int i = 0; i < col.length; i++) {
					c.save();
					c.translate(w * at[i], h / 2f);
					c.scale(w * 0.30f / h, 1.15f);
					p.setShader(new RadialGradient(0, 0, h, new int[] { col[i], col[i] & 0x00FFFFFF }, null, Shader.TileMode.CLAMP));
					c.drawCircle(0, 0, h, p);
					p.setShader(null);
					c.restore();
				}
				c.restore();
				p.setStyle(Paint.Style.STROKE);
				p.setStrokeWidth(k.px(1));
				p.setColor(k.edge);
				c.drawRoundRect(rf, r, r, p);
				super.dispatchDraw(c);
			}
		};
		View pill = new Pill(act, k, false);
		bar.addView(pill, new FrameLayout.LayoutParams(-1, -1));
		bar.setContentDescription(Tr.t("Unfold the map card", "Desface cardul hărții"));
		bar.setClickable(true);
		bar.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				unfold.run();
			}
		});
		drag(bar, 1, unfold);
		col.addView(bar, new LinearLayout.LayoutParams(-1, k.px(26)));
		TextView gl = k.text(title(false), 12, k.dim, false);
		gl.setGravity(Gravity.CENTER);
		gl.setMinHeight(k.px(30));
		gl.setBackground(k.round(k.card, k.px(10), k.edge));
		gl.setPadding(k.px(10), k.px(4), k.px(10), k.px(4));
		gl.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				go.run();
			}
		});
		LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, -2);
		gp.setMargins(k.px(12), k.px(2), k.px(12), 0);
		col.addView(gl, gp);
		return col;
	}
}
