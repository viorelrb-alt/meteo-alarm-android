package ro.meteoalarm.android.preview;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Calendar;

import javax.imageio.ImageIO;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Gfx;
import ro.meteoalarm.android.core.Screen;
import ro.meteoalarm.android.core.Texts;
import ro.meteoalarm.android.core.Warnings;
import ro.meteoalarm.android.core.Quakes;
import ro.meteoalarm.android.core.Weather;

/** Desktop preview: draws the phone screen with Java2D to a PNG (java Preview ASSETS OUT.png [W H] [en] [F] [warn] [tab] [bar]). */
public final class Preview {
	public static final class J2d implements Gfx {
		Graphics2D g;
		final File assets;
		final Font reg, bold;

		public J2d(Graphics2D g, File assets) throws Exception {
			this.g = g;
			this.assets = assets;
			reg = Font.createFont(Font.TRUETYPE_FONT, new File(assets, "fonts/LiberationSans-Regular.ttf"));
			bold = Font.createFont(Font.TRUETYPE_FONT, new File(assets, "fonts/LiberationSans-Bold.ttf"));
		}

		public void rect(float x, float y, float w, float h, int c) {
			g.setColor(new Color(c, true));
			g.fill(new java.awt.geom.Rectangle2D.Float(x, y, w, h));
		}

		public void roundRect(float x, float y, float w, float h, float r, int c) {
			g.setColor(new Color(c, true));
			g.fill(new RoundRectangle2D.Float(x, y, w, h, 2 * r, 2 * r));
		}

		Font font(boolean b, float px) {
			return (b ? bold : reg).deriveFont(px / 1.1172f);
		}

		public void text(boolean b, float px, float top, float left, String s, int c) {
			g.setColor(new Color(c, true));
			g.setFont(font(b, px));
			g.drawString(s, left, top + px * 0.81f);
		}

		public float width(boolean b, float px, String s) {
			return (float) font(b, px).getStringBounds(s, g.getFontRenderContext()).getWidth();
		}

		public void icon(String a, float x, float y, float w, float h, int c) {
			try {
				BufferedImage im = ImageIO.read(new File(assets, a));
				BufferedImage m = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_INT_ARGB);
				for (int j = 0; j < im.getHeight(); j++)
					for (int i = 0; i < im.getWidth(); i++) {
						int p = im.getRGB(i, j);
						int lum = (((p >> 16) & 255) * 299 + ((p >> 8) & 255) * 587 + (p & 255) * 114) / 1000;
						m.setRGB(i, j, ((255 - lum) * (p >>> 24) / 255) << 24 | (c & 0xFFFFFF));
					}
				g.drawImage(m, Math.round(x), Math.round(y), Math.round(w), Math.round(h), null);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}

		private final java.util.Map<String, BufferedImage> masks = new java.util.HashMap<>();

		public void sprite(String a, int sx, int sy, int sw, int sh, float x, float y, float w, float h, int c, float al, float rot, float px, float py) {
			try {
				String key = a + (c & 0xFFFFFF);
				BufferedImage m = masks.get(key);
				if (m == null) {
					BufferedImage im = ImageIO.read(a.endsWith(".webp") ? png(a) : new File(assets, a));
					m = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_INT_ARGB);
					for (int j = 0; j < im.getHeight(); j++)
						for (int i = 0; i < im.getWidth(); i++) {
							int p = im.getRGB(i, j);
							int lum = (((p >> 16) & 255) * 299 + ((p >> 8) & 255) * 587 + (p & 255) * 114) / 1000;
							m.setRGB(i, j, ((255 - lum) * (p >>> 24) / 255) << 24 | (c & 0xFFFFFF));
						}
					masks.put(key, m);
				}
				java.awt.geom.AffineTransform old = g.getTransform();
				java.awt.Composite oc = g.getComposite();
				if (rot != 0) g.rotate(Math.toRadians(rot), px, py);
				g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, Math.max(0, Math.min(1, al))));
				g.translate(x, y);
				g.scale(w / sw, h / sh);
				g.drawImage(m, 0, 0, sw, sh, sx, sy, sx + sw, sy + sh, null);
				g.setTransform(old);
				g.setComposite(oc);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}

		private final java.util.Map<String, BufferedImage> images = new java.util.HashMap<>();

		/** v5.20: the PNG copy of a WebP asset (Java reads no WebP): lux = v5.10's, the rest v5.20's. */
		private File png(String a) {
			String dir = a.startsWith("lux/") ? System.getProperty("luxpng", "/mnt/project-files/iconuri-svg-1024/apk-png")
					: System.getProperty("icpng", "/mnt/project-files/iconuri-teme-v520/apk-png");
			return new File(dir, a.replace(".webp", ".png"));
		}

		/** v5.10: the Lucioase icons; Java reads no WebP, so the PNG copies (system property luxpng). */
		public void image(String a, int sx, int sy, int sw, int sh, float x, float y, float w, float h, float al) {
			try {
				BufferedImage im = images.get(a);
				if (im == null && a.startsWith("live:")) {
					// v2.240: a stand-in for the weather map's picture: streets and the phone's dot
					im = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_ARGB);
					java.awt.Graphics2D q = im.createGraphics();
					q.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
					q.setColor(new java.awt.Color(0xEEF0E6)); q.fillRect(0, 0, sw, sh);
					q.setColor(java.awt.Color.WHITE); q.setStroke(new java.awt.BasicStroke(14));
					for (int k = -2; k < 6; k++) { q.drawLine(0, k * 120 + 40, sw, k * 120 + 160); q.drawLine(k * 140, 0, k * 140 + 90, sh); }
					q.setColor(new java.awt.Color(0x283D7BF5, true)); q.fillOval(sw / 2 - 90, sh / 2 - 90, 180, 180);
					q.setColor(new java.awt.Color(0x553D7BF5, true)); q.fillOval(sw / 2 - 28, sh / 2 - 28, 56, 56);
					q.setColor(java.awt.Color.WHITE); q.fillOval(sw / 2 - 14, sh / 2 - 14, 28, 28);
					q.setColor(new java.awt.Color(0x2F6BEA)); q.fillOval(sw / 2 - 10, sh / 2 - 10, 20, 20);
					images.put(a, im);
				}
				if (im == null) {
					im = ImageIO.read(png(a));
					images.put(a, im);
				}
				java.awt.geom.AffineTransform old = g.getTransform();
				java.awt.Composite oc = g.getComposite();
				g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, Math.max(0, Math.min(1, al))));
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
				g.translate(x, y);
				g.scale(w / sw, h / sh);
				g.drawImage(im, 0, 0, sw, sh, sx, sy, sx + sw, sy + sh, null);
				g.setTransform(old);
				g.setComposite(oc);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}

		public void arc(float cx, float cy, float r, float st, float sw, float stroke, int c) {
			g.setColor(new Color(c, true));
			g.setStroke(new BasicStroke(stroke));
			// Java2D angles run counter-clockwise; Android's clockwise.
			g.draw(new Arc2D.Float(cx - r, cy - r, 2 * r, 2 * r, -st, -sw, Arc2D.OPEN));
		}

		private final java.util.ArrayDeque<Object> clips = new java.util.ArrayDeque<Object>();

		public void clip(float x, float y, float w, float h) {
			java.awt.Shape c = g.getClip();
			clips.push(c == null ? (Object) Boolean.FALSE : c);
			g.clip(new java.awt.geom.Rectangle2D.Float(x, y, w, h));
		}

		public void unclip() {
			Object c = clips.isEmpty() ? Boolean.FALSE : clips.pop();
			g.setClip(c instanceof java.awt.Shape ? (java.awt.Shape) c : null);
		}

		/** v5.30: the image drawn so far (for the frosted glass). */
		BufferedImage img;

		private final java.util.ArrayDeque<Object[]> layers = new java.util.ArrayDeque<Object[]>();

		public void layerBegin(float x, float y, float w, float h) {
			BufferedImage img = new BufferedImage(this.img.getWidth(), this.img.getHeight(), BufferedImage.TYPE_INT_ARGB);
			Graphics2D lg = img.createGraphics();
			lg.setRenderingHints(g.getRenderingHints());
			lg.setTransform(g.getTransform());
			lg.setClip(g.getClip());
			layers.push(new Object[] { g, img, lg });
			g = lg;
		}

		public void layerFade(float x, float y, float w, float h, boolean horizontal, float len, boolean start, boolean end) {
			Object[] l = layers.pop(); if (System.getenv("FADEDBG") != null) System.err.println("fade " + x + " " + w + " len " + len + " " + start + " " + end);
			Graphics2D parent = (Graphics2D) l[0], lg = (Graphics2D) l[2];
			BufferedImage img = (BufferedImage) l[1];
			lg.setComposite(java.awt.AlphaComposite.DstOut);
			float k = Math.max(1, len);
			Color on = new Color(0, 0, 0, 255), off = new Color(0, 0, 0, 0);
			if (start) {
				lg.setPaint(horizontal ? new java.awt.GradientPaint(x, y, on, x + k, y, off) : new java.awt.GradientPaint(x, y, on, x, y + k, off));
				if (horizontal) lg.fill(new java.awt.geom.Rectangle2D.Float(x - 2, y - 2, k + 2, h + 4));
				else lg.fill(new java.awt.geom.Rectangle2D.Float(x - 2, y - 2, w + 4, k + 2));
			}
			if (end) {
				lg.setPaint(horizontal ? new java.awt.GradientPaint(x + w, y, on, x + w - k, y, off) : new java.awt.GradientPaint(x, y + h, on, x, y + h - k, off));
				if (horizontal) lg.fill(new java.awt.geom.Rectangle2D.Float(x + w - k, y - 2, k + 2, h + 4));
				else lg.fill(new java.awt.geom.Rectangle2D.Float(x - 2, y + h - k, w + 4, k + 2));
			}
			lg.dispose();
			g = parent;
			java.awt.geom.AffineTransform t = parent.getTransform();
			parent.setTransform(new java.awt.geom.AffineTransform());
			parent.drawImage(img, 0, 0, null);
			parent.setTransform(t);
		}

		public void frost(float[] xy, int tint, int edge) {
			Path2D.Float p = new Path2D.Float();
			p.moveTo(xy[0], xy[1]);
			for (int k = 2; k < xy.length; k += 2) p.lineTo(xy[k], xy[k + 1]);
			p.closePath();
			if (img != null) {
				java.awt.geom.AffineTransform at = g.getTransform();
				java.awt.Shape dev = at.createTransformedShape(p);
				java.awt.Rectangle r = dev.getBounds().intersection(new java.awt.Rectangle(0, 0, img.getWidth(), img.getHeight()));
				if (r.width > 4 && r.height > 4) {
					int f = 6, w = Math.max(1, r.width / f), h = Math.max(1, r.height / f);
					BufferedImage sm = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
					Graphics2D sg = sm.createGraphics();
					sg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
					sg.drawImage(img.getSubimage(r.x, r.y, r.width, r.height), 0, 0, w, h, null);
					sg.dispose();
					for (int pass = 0; pass < 2; pass++) sm = blur(sm, 3);
					java.awt.Shape oc = g.getClip();
					g.setTransform(new java.awt.geom.AffineTransform());
					g.setClip(dev);
					g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
					g.drawImage(sm, r.x, r.y, r.width, r.height, null);
					g.setTransform(at);
					g.setClip(oc);
				}
			}
			g.setColor(new Color(tint, true));
			g.fill(p);
			g.setColor(new Color(edge, true));
			g.setStroke(new BasicStroke(1.5f));
			g.draw(p);
		}

		private static BufferedImage blur(BufferedImage b, int rad) {
			int w = b.getWidth(), h = b.getHeight();
			BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), o2 = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
			for (int pass = 0; pass < 2; pass++) {
				BufferedImage src = pass == 0 ? b : o, dst = pass == 0 ? o : o2;
				for (int y = 0; y < h; y++)
					for (int x = 0; x < w; x++) {
						int rr = 0, gg = 0, bb = 0, n = 0;
						for (int k = -rad; k <= rad; k++) {
							int xx = pass == 0 ? Math.max(0, Math.min(w - 1, x + k)) : x, yy = pass == 0 ? y : Math.max(0, Math.min(h - 1, y + k));
							int v = src.getRGB(xx, yy);
							rr += (v >> 16) & 255; gg += (v >> 8) & 255; bb += v & 255; n++;
						}
						dst.setRGB(x, y, (rr / n) << 16 | (gg / n) << 8 | (bb / n));
					}
			}
			return o2;
		}

		public void poly(float[] xy, int c) {
			Path2D.Float p = new Path2D.Float();
			p.moveTo(xy[0], xy[1]);
			for (int k = 2; k < xy.length; k += 2) p.lineTo(xy[k], xy[k + 1]);
			p.closePath();
			g.setColor(new Color(c, true));
			g.fill(p);
		}
	}

	/** The live data, or the fixture next to this file when the network is closed. */
	static String fetch(String url, String fixture) throws Exception {
		try {
			return Weather.get(url);
		} catch (Exception e) {
			System.out.println("offline (" + e.getMessage() + "), using fixture " + fixture);
			return fixture == null ? "" : new String(Files.readAllBytes(new File("preview/fixtures", fixture).toPath()), "UTF-8");
		}
	}

	public static void main(String[] a) throws Exception {
		File assets = new File(a[0]);
		int pw = a.length > 3 ? Integer.parseInt(a[2]) : 1080, ph = a.length > 3 ? Integer.parseInt(a[3]) : 2340;
		String opts = String.join(" ", a);
		if (opts.contains(" land")) { int t = pw; pw = ph; ph = t; }
		Cities cities = new Cities(new String(Files.readAllBytes(new File(assets, "cities.txt").toPath()), "UTF-8"));
		Screen s = new Screen();
		s.city = cities.find(opts.contains("brasov") ? "Brașov" : "Călărași");
		if (opts.contains("sector")) s.city = new Cities.City("București", "București, Sector 3", s.city.lat, s.city.lon);
		// United States (v2.30): " us" = Claremore, OK in American English with the NWS / USGS samples; " es" Spanish, " ro" Romanian.
		java.util.regex.Matcher lm = java.util.regex.Pattern.compile(" lang=(\\w+)").matcher(opts);
		if (lm.find()) { File lf = new File(assets, "lang/" + lm.group(1) + ".txt"); ro.meteoalarm.android.core.Tr.set(lm.group(1), new String(Files.readAllBytes(lf.toPath()), "UTF-8")); }
		boolean usa = opts.contains(" us");
		if (usa) {
			cities.addUS(new String(Files.readAllBytes(new File(assets, "us.txt").toPath()), "UTF-8"));
			s.city = cities.usStates.get("Oklahoma").get(0);
			String lg = opts.contains(" es") ? "es" : opts.contains(" ro") ? "ro" : "us";
			File lf = new File(assets, "lang/" + lg + ".txt");
			ro.meteoalarm.android.core.Tr.set(lg, lf.exists() ? new String(Files.readAllBytes(lf.toPath()), "UTF-8") : null);
			s.T = new Texts(lg);
		} else
		{ if (opts.contains(" en")) ro.meteoalarm.android.core.Tr.set("en", null); s.T = new Texts(opts.contains(" en")); }
		s.unitF = opts.contains(" F") || (usa && !opts.contains(" metric"));
		s.clk12 = opts.contains(" 12h") || (usa && !opts.contains(" metric"));
		s.dark = opts.contains(" dark");
		if (opts.contains(" names")) { s.labelsFrom = System.currentTimeMillis() - 1000; s.labelsUntil = System.currentTimeMillis() + 600000; }
		java.util.regex.Matcher tb = java.util.regex.Pattern.compile(" tabs=(\\d+)(?:,(\\d+))?").matcher(opts);
		if (tb.find()) { // v2.341: the towns' row with N towns, the row moved to SCROLL
			String[] all = { "Ștefan Vodă", "Grădiștea", "Bologna", "Cuza Vodă", "Castel Maggiore", "Oltenița", "Fundulea", "Lehliu" };
			s.tabNames = java.util.Arrays.copyOf(all, Math.min(all.length, Integer.parseInt(tb.group(1))));
			s.page = 1;
			if (tb.group(2) != null) s.tabs.scroll = Integer.parseInt(tb.group(2));
		}
		java.util.regex.Matcher tm = java.util.regex.Pattern.compile(" theme=([0-9A-Fa-f,]+)").matcher(opts);
		if (tm.find()) {
			String[] hx = tm.group(1).split(",");
			int[] t = new int[hx.length];
			for (int i = 0; i < hx.length; i++) t[i] = 0xFF000000 | Integer.parseInt(hx[i], 16);
			Screen.theme = t;
		}
		java.util.regex.Matcher nm = java.util.regex.Pattern.compile(" net=(\\d)").matcher(opts);
		if (nm.find()) s.net = Integer.parseInt(nm.group(1));
		for (String o : a) if (o.startsWith("lvl=")) s.netLevel = Integer.parseInt(o.substring(4));
		for (String o : a) if (o.startsWith("tag=")) s.netTag = o.substring(4);
		s.w = Weather.parse(fetch(Weather.forecastUrl(s.city.lat, s.city.lon, "Europe/Bucharest"), opts.contains(" dry") ? "forecast-dry.json" : "forecast.json"));
		Object[] pol = Weather.parsePollen(fetch(Weather.pollenUrl(s.city.lat, s.city.lon), "pollen.json"));
		s.pollenLvl = (Integer) pol[0];
		s.pollenPlant = (String) pol[1];
		long now = System.currentTimeMillis();
		s.warns = Warnings.parse(fetch(Warnings.FEED, null), s.city.county, now);
		if (usa) {
			java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX");
			String nws = new String(Files.readAllBytes(new File("preview/fixtures/nws.json").toPath()), "UTF-8")
					.replace("{S}", iso.format(new java.util.Date(now - 600000L))).replace("{E1}", iso.format(new java.util.Date(now + 1800000L)))
					.replace("{E2}", iso.format(new java.util.Date(now + 5 * 3600000L))).replace("{E3}", iso.format(new java.util.Date(now + 14 * 3600000L)));
			s.warns = ro.meteoalarm.android.core.Nws.parse(nws, now);
			String qs = new String(Files.readAllBytes(new File("preview/fixtures/usgs.json").toPath()), "UTF-8")
					.replace("{T1}", Long.toString(now - 3 * 3600000L)).replace("{T2}", Long.toString(now - 11 * 3600000L));
			s.quakes = Quakes.parseUsgs(qs, s.city.lat, s.city.lon, now, Quakes.WINDOW_MS, Quakes.US_MIN_MAG, false);
			for (int k = 0; k < s.alertCount(); k++) for (String[] r : s.alertInfo(k)) System.out.println(k + " " + r[0] + ": " + r[1]);
		} else
		if (opts.contains(" own")) {
			// v3.10: own information boxes (frost at night, fog in the morning, a windy hour).
			for (int k = 0; k < s.w.tileTemp.length; k++) {
				if (!s.w.tileDay[k]) s.w.tileTemp[k] = 1;
				if (k >= 8 && k <= 11) s.w.tileCode[k] = 45;
			}
			s.w.tileGust = new double[s.w.tileTemp.length];
			s.w.tileGust[14] = 72;
		}
		if (opts.contains(" warn")) {
			s.warns = new ArrayList<Warnings.Warn>();
			int n = opts.contains(" warn3") ? 4 : 2;
			for (int k = 0; k < n; k++) {
				Warnings.Warn w = new Warnings.Warn();
				w.level = k == 0 ? 3 : k == 3 ? 1 : k;
				w.type = k == 0 ? "wind" : k == 1 ? "rain" : k == 2 ? "high-temperature" : "thunderstorm";
				w.from = now - 3600000;
				w.until = now + (20 + k) * 3600000L;
				s.warns.add(w);
			}
		}
		if (opts.contains(" quake")) {
			String t1 = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.S'Z'") {{ setTimeZone(java.util.TimeZone.getTimeZone("UTC")); }}.format(new java.util.Date(now - 2 * 3600000L));
			String t2 = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.S'Z'") {{ setTimeZone(java.util.TimeZone.getTimeZone("UTC")); }}.format(new java.util.Date(now - 9 * 3600000L));
			String js = "{\"type\":\"FeatureCollection\",\"features\":[{\"type\":\"Feature\",\"properties\":{\"lat\":45.68,\"lon\":26.58,\"depth\":128.0,\"mag\":4.6,\"magtype\":\"ml\",\"time\":\"" + t1 + "\",\"flynn_region\":\"ROMANIA\",\"unid\":\"a\"}},"
					+ "{\"type\":\"Feature\",\"properties\":{\"lat\":45.6,\"lon\":26.5,\"depth\":95.0,\"mag\":3.1,\"magtype\":\"ml\",\"time\":\"" + t2 + "\",\"flynn_region\":\"ROMANIA\",\"unid\":\"b\"}},"
					+ "{\"type\":\"Feature\",\"properties\":{\"lat\":42.6,\"lon\":25.5,\"depth\":10.0,\"mag\":3.5,\"magtype\":\"ml\",\"time\":\"" + t2 + "\",\"flynn_region\":\"BULGARIA\",\"unid\":\"c\"}}]}";
			s.quakes = Quakes.parse(js, "Romania", s.city.lat, s.city.lon, now);
			for (String[] r : s.alertInfo(0)) System.out.println(r[0] + ": " + r[1]);
		}
		// v2.290: the notice of the warnings feed (" warnsnote"; "warnsnote1": the first line only).
		if (opts.contains(" warnsnote")) {
			s.note = "Serverele nu răspund, se va reîncerca în 3 minute" + (opts.contains(" warnsnote1") ? "" : "\nAvertizări valabile la 13:16");
			s.noteLow = true;
		}
		if (opts.contains(" farm")) {
			// Farmer mode (v2.50) with a made-up farmer's forecast from today 00:00, 3 days.
			s.farmer = true;
			s.farmMerged = !opts.contains(" nomerged");
			if (!opts.contains(" nofarm")) {
				Calendar d0 = Calendar.getInstance();
				d0.add(Calendar.DAY_OF_MONTH, -1);
				StringBuilder t = new StringBuilder(), v = new StringBuilder();
				String[] keys = { "temperature_2m", "relative_humidity_2m", "precipitation_probability", "precipitation", "rain", "showers", "snowfall", "cloud_cover",
						"wind_speed_10m", "wind_direction_10m", "wind_gusts_10m", "soil_temperature_0cm", "soil_moisture_3_to_9cm",
						"et0_fao_evapotranspiration", "cape" };
				StringBuilder[] cols = new StringBuilder[keys.length];
				for (int j = 0; j < keys.length; j++) cols[j] = new StringBuilder();
				for (int h = 0; h < 96; h++) {
					String day = ro.meteoalarm.android.core.Farm.date(d0, h / 24);
					t.append(h > 0 ? "," : "").append('"').append(day).append(String.format("T%02d:00\"", h % 24));
					double p = h % 24 >= 14 && h % 24 <= 19 ? 70 : h % 24 > 19 ? 35 : 10;
					double mm = p >= 70 ? 1.2 : p >= 30 ? 0.2 : 0;
					double[] val = { 8 + 6 * Math.sin((h % 24 - 9) / 24.0 * 2 * Math.PI), 70 + p / 4, p, mm, mm * 0.7, mm * 0.3, 0, 40 + p / 2,
							12 + (h % 24 > 15 ? 10 : 0), h % 24 < 17 ? 300 : 190, 25 + (h % 24 > 15 ? 18 : 0), 6 + 4 * Math.sin((h % 24 - 10) / 24.0 * 2 * Math.PI), 0.27,
							h % 24 >= 9 && h % 24 <= 16 ? 0.12 : 0.01, h % 24 >= 14 && h % 24 <= 18 ? 850 : 120 };
					for (int j = 0; j < keys.length; j++) cols[j].append(h > 0 ? "," : "").append(String.format(java.util.Locale.US, "%.2f", val[j]));
				}
				v.append("{\"hourly\":{\"time\":[").append(t).append("]");
				for (int j = 0; j < keys.length; j++) v.append(",\"").append(keys[j]).append("\":[").append(cols[j]).append("]");
				// v3.10: 30 days (the 28 back for the degree days, 16 ahead for the trend), with ET0.
				StringBuilder dt = new StringBuilder(), dx = new StringBuilder(), dn = new StringBuilder(), dr = new StringBuilder(), de = new StringBuilder();
				Calendar dd0 = Calendar.getInstance();
				for (int k = -20; k <= 15; k++) {
					String sep = k > -20 ? "," : "";
					dt.append(sep).append('"').append(ro.meteoalarm.android.core.Farm.date(dd0, k)).append('"');
					dx.append(sep).append(String.format(java.util.Locale.US, "%.1f", 14 + 4 * Math.sin(k / 5.0) + (k > 7 ? 3 : 0)));
					dn.append(sep).append(String.format(java.util.Locale.US, "%.1f", 4 + 3 * Math.sin(k / 5.0)));
					dr.append(sep).append(k % 4 == 0 ? "3.2" : "0");
					de.append(sep).append("1.1");
				}
				v.append("},\"daily\":{\"time\":[").append(dt).append("],\"temperature_2m_max\":[").append(dx).append("],\"temperature_2m_min\":[").append(dn)
						.append("],\"precipitation_sum\":[").append(dr).append("],\"et0_fao_evapotranspiration\":[").append(de).append("]}}");
				s.farm = ro.meteoalarm.android.core.Farm.parse(v.toString());
			}
			s.now = Calendar.getInstance();
			for (String[] r : s.hourInfo(2)) System.out.println("hour " + r[0] + ": " + r[1]);
			for (String[] r : s.rainInfo(3)) System.out.println("rain " + r[0] + ": " + r[1]);
			for (String[] r : s.rain24Info()) System.out.println("rain24 " + r[0] + ": " + r[1]);
			if (opts.contains(" parcel")) {
				// v2.350: the "Today" line of the parcel's page
				ro.meteoalarm.android.core.ParcelToday line = ro.meteoalarm.android.core.ParcelToday.of(s.farm, s.farm == null ? -1 : s.farm.nowIndex(s.now),
						ro.meteoalarm.android.core.Farm.date(s.now, 0), "Septorioză", 0, "", false);
				System.out.println(line.level + " " + line.text);
				// v2.60: a parcel as the main screen (3rd of 4), with a long name.
				s.parcel = "parcela 96/5 Valea Mare de lângă pădure";
				s.pages = 4;
				s.page = 2;
			}
		}
		for (String o : a) if (o.startsWith("pg=")) s.pageS.scroll = Float.parseFloat(o.substring(3));
		if (s.farmer) s.tabNames = new String[] { "Călărași", "Lot Nord", "Livada Ștefan", "Sola 3" };
		if (s.farmer && s.parcel != null) { s.parcel = opts.contains(" longname") ? s.parcel : "Lot Nord"; s.page = 1; }
		if (opts.contains(" alert1")) s.alerts.scroll = 5000;
		if (opts.contains(" page1")) s.hours.scroll = 700;
		if (opts.contains(" info1")) {
			s.info.scroll = 430;
			s.grid.scroll = 470;
		}
		if (opts.contains(" snow")) {
			s.w.temp = -12.4;
			s.w.code = 73;
			for (int k = 3; k < s.w.probs.length; k++) { s.w.probs[k] = 80; s.w.wet[k] = true; s.w.snowy[k] = k > 5; }
			s.w.rainAt = s.w.hours.get(3);
		}
		s.batt = 78;
		s.fetched = now;
		s.now = Calendar.getInstance();
		s.tablet = opts.contains(" tab");
		for (String o : a) if (o.startsWith("t=")) s.iconT = Float.parseFloat(o.substring(2));
		for (String o : a) if (o.startsWith("pal=")) ro.meteoalarm.android.core.Theme.pal = Integer.parseInt(o.substring(4));
		s.brightBar = opts.contains(" bar");
		s.sensorTheme = opts.contains(" sensor");
		s.nightClock = opts.contains(" night");
		if (opts.contains(" charging")) s.charging = true;
		if (opts.contains(" head")) s.heading = 60;
		if (opts.contains(" info")) {
			s.w.humidity = 87; s.w.pressure = 1021.7; s.w.pressTrend = -1.6; s.w.visibility = 8400; s.aqi = 27; s.w.precip = 0.4;
		}
		if (opts.contains(" scroll1")) s.info.scroll = 231;
		if (opts.contains(" scroll2")) s.info.scroll = 693;
		if (opts.contains(" scroll3")) { s.info.scroll = 5000; s.grid.scroll = 5000; s.days.scroll = 5000; };
		if (opts.contains(" wxmap")) {
			s.wxPicW = 600; s.wxPicH = 560; s.wxMeKnown = true; s.wxOnMe = !opts.contains(" wxtown"); s.wxRain = false; s.wxLayer = 2; s.wxHours = new String[] { "11:00", "12:00", "13:00", "14:00", "15:00", "16:00", "17:00", "18:00", "19:00", "20:00", "21:00", "22:00", "23:00" }; s.wxNow = 6;
			s.wxBoxOpen = opts.contains(" wxopen");
			s.wxWide = opts.contains(" wxwide");
			if (s.wxWide) { s.wxPlaying = true; s.wxFrame = 3; }
			for (String o : a) if (o.startsWith("wxs=")) s.pageS.scroll = Float.parseFloat(o.substring(4));
		}
		if (opts.contains(" cloudy")) { s.w.code = 3; s.w.isDay = true; }
		if (opts.contains(" days2")) s.days.scroll = 5000;
		if (opts.contains(" evening")) s.now.set(Calendar.HOUR_OF_DAY, 22);
		if (opts.contains(" note")) s.note = "Actualizez vremea…";
		if (opts.contains(" norway")) s.source = "MET Norway";
		ro.meteoalarm.android.core.WxIcon.set = opts.contains(" lux") ? 1 : 0;
		java.util.regex.Matcher icm = java.util.regex.Pattern.compile(" icons=(\\d)").matcher(opts);
		if (icm.find()) ro.meteoalarm.android.core.WxIcon.set = Integer.parseInt(icm.group(1));
		s.brightLevel = 0.45f;
		// Design audit (2026-11-23): font=K = the phone's font size × the app's Aa (the small text grows).
		for (String o : a) if (o.startsWith("font=")) s.textBoost = Float.parseFloat(o.substring(5));
		int bp = 0;
		for (String o : a) if (o.startsWith("band=")) bp = Integer.parseInt(o.substring(5));
		for (String o : a) if (o.equals("load")) { s.loadText = "Descărcare 45%"; s.loadTown = "Florența"; }
		float[] f = Screen.fit(pw, ph - bp, s.tablet);
		float lift = s.tablet || opts.contains(" nolift") ? 0 : bp > 0 && pw < ph ? 22 : 16;
		float scale = f[0], cw = f[1], ch = f[2] + lift, ox = f[3], oy = f[4] + bp - lift * scale;
		s.lift = lift;
		s.band = bp / scale;
		s.bandTop = -oy / scale;
		BufferedImage img = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setColor(new Color(Screen.theme != null ? Screen.theme[0] & 0xFFFFFF : ro.meteoalarm.android.core.Theme.page(s.dark) & 0xFFFFFF));
		g.fillRect(0, 0, pw, ph);
		g.translate(ox, oy);
		g.scale(scale, scale);
		J2d jg = new J2d(g, assets);
		jg.img = img;
		s.draw(jg, cw, ch);
		ImageIO.write(img, "png", new File(a[1]));
		// Design audit: " speak" lists what TalkBack reads, in order.
		if (opts.contains(" speak")) for (Object[] n : s.speakNodes()) System.out.println("TalkBack: " + n[1]);
		if (opts.contains(" boxes")) for (int k = 2; k <= 6; k++) for (String[] r : s.parcelInfo(k)) System.out.println("box" + k + " " + r[0] + ": " + r[1]);
		System.out.println("warnings for " + s.city.county + ": " + s.warns.size() + ", pollen " + s.pollenLvl + " " + s.pollenPlant + ", code " + s.w.code);
	}
}
