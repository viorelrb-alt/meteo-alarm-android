package ro.meteoalarm.android.core;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.SAXParserFactory;

import org.xml.sax.Attributes;
import org.xml.sax.helpers.DefaultHandler;

/**
 * v2.310 (Viorel 24.12): a drawn map kept on the phone for use without internet: the streets of a
 * town, or a region's outline, main roads and waters. Made from OpenStreetMap's data (Overpass, XML
 * read as it comes), simplified and written small. No pictures of the map services are kept (their
 * rules do not allow it).
 */
public final class OffMap {
	/** What a line or a surface is, in the order they are drawn. */
	public static final byte LAND = 0, WATER = 1, RIVER = 2, COAST = 3, SMALL = 4, MIDDLE = 5, MAIN = 6, BIG = 7, RAIL = 8;
	/** World units: the whole world is 2^30 wide (about 4 cm each). */
	public static final double ONE = 1 << 30;
	public static final byte TOWN = 0, REGION = 1;
	private static final int MAGIC = 0x4D414F31;

	public static final class Shape {
		public final byte kind;
		public final String name;
		public final int[] x, y;
		public final int x0, y0, x1, y1;

		public Shape(byte kind, String name, int[] x, int[] y) {
			this.kind = kind;
			this.name = name == null ? "" : name;
			this.x = x;
			this.y = y;
			int a = Integer.MAX_VALUE, b = Integer.MAX_VALUE, c = Integer.MIN_VALUE, d = Integer.MIN_VALUE;
			for (int i = 0; i < x.length; i++) {
				a = Math.min(a, x[i]);
				c = Math.max(c, x[i]);
				b = Math.min(b, y[i]);
				d = Math.max(d, y[i]);
			}
			x0 = a;
			y0 = b;
			x1 = c;
			y1 = d;
		}
	}

	public final byte type;
	/** The town or the region. */
	public final String name;
	/** The box the map covers: south, west, north, east. */
	public final double s, w, n, e;
	public final List<Shape> shapes = new ArrayList<Shape>();

	public OffMap(byte type, String name, double s, double w, double n, double e) {
		this.type = type;
		this.name = name;
		this.s = s;
		this.w = w;
		this.n = n;
		this.e = e;
	}

	public static int ux(double lon) {
		return (int) ((lon + 180) / 360 * ONE);
	}

	public static int uy(double lat) {
		double f = Math.toRadians(Math.max(-85, Math.min(85, lat)));
		return (int) ((1 - Math.log(Math.tan(f) + 1 / Math.cos(f)) / Math.PI) / 2 * ONE);
	}

	/** LA, LO is on the map: in a town's box; inside a region's outline (its box when it has none). */
	public boolean covers(double la, double lo) {
		if (la < s || la > n || lo < w || lo > e) return false;
		if (type == TOWN) return true;
		int px = ux(lo), py = uy(la);
		boolean any = false, in = false;
		for (Shape q : shapes) {
			if (q.kind != LAND) continue;
			any = true;
			if (px < q.x0 || px > q.x1 || py < q.y0 || py > q.y1) continue;
			int c = q.x.length;
			for (int i = 0, j = c - 1; i < c; j = i++)
				if ((q.y[i] > py) != (q.y[j] > py) && px < (double) (q.x[j] - q.x[i]) * (py - q.y[i]) / (q.y[j] - q.y[i]) + q.x[i]) in = !in;
		}
		return !any || in;
	}

	// --- Making it --------------------------------------------------------------------------------

	/** Adds a surface or line of LA, LO points, without the points that change it by less than TOL metres. */
	public void add(byte kind, String nm, double[] la, double[] lo, int c, double tol) {
		if (c < 2) return;
		int[] x = new int[c], y = new int[c];
		for (int i = 0; i < c; i++) {
			x[i] = ux(lo[i]);
			y[i] = uy(la[i]);
		}
		double unit = 40075016.686 * Math.cos(Math.toRadians(la[0])) / ONE;
		boolean area = kind == LAND || kind == WATER;
		boolean[] keep = new boolean[c];
		keep[0] = keep[c - 1] = true;
		if (area && c > 3) {
			// A closed ring is cut at its farthest point, so that its two halves can be thinned.
			int far = 0;
			double fd = -1;
			for (int i = 1; i < c - 1; i++) {
				double d = Math.hypot(x[i] - x[0], y[i] - y[0]);
				if (d > fd) {
					fd = d;
					far = i;
				}
			}
			keep[far] = true;
			thin(x, y, 0, far, tol / unit, keep);
			thin(x, y, far, c - 1, tol / unit, keep);
		} else thin(x, y, 0, c - 1, tol / unit, keep);
		int m = 0;
		for (boolean k : keep) if (k) m++;
		if (area && m < 4) return;
		int[] nx = new int[m], ny = new int[m];
		for (int i = 0, j = 0; i < c; i++) if (keep[i]) {
			nx[j] = x[i];
			ny[j++] = y[i];
		}
		shapes.add(new Shape(kind, nm, nx, ny));
	}

	/** Douglas-Peucker without recursion. */
	private static void thin(int[] x, int[] y, int from, int to, double tol, boolean[] keep) {
		int[] st = new int[64];
		int sp = 0;
		st[sp++] = from;
		st[sp++] = to;
		while (sp > 0) {
			int b = st[--sp], a = st[--sp];
			if (b - a < 2) continue;
			double dx = x[b] - x[a], dy = y[b] - y[a], l2 = dx * dx + dy * dy, best = -1;
			int at = -1;
			for (int i = a + 1; i < b; i++) {
				double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((x[i] - x[a]) * dx + (y[i] - y[a]) * dy) / l2));
				double ex = x[i] - x[a] - t * dx, ey = y[i] - y[a] - t * dy, d = ex * ex + ey * ey;
				if (d > best) {
					best = d;
					at = i;
				}
			}
			if (best <= tol * tol) continue;
			keep[at] = true;
			if (sp + 4 > st.length) st = java.util.Arrays.copyOf(st, st.length * 2);
			st[sp++] = a;
			st[sp++] = at;
			st[sp++] = at;
			st[sp++] = b;
		}
	}

	/** What an OpenStreetMap object is on the map (-1: not drawn). */
	static byte kindOf(String highway, String railway, String waterway, String natural) {
		if (highway != null) {
			String h = highway.replace("_link", "");
			if (h.equals("motorway") || h.equals("trunk")) return BIG;
			if (h.equals("primary")) return MAIN;
			if (h.equals("secondary") || h.equals("tertiary")) return MIDDLE;
			return SMALL;
		}
		if (railway != null) return RAIL;
		if ("coastline".equals(natural)) return COAST;
		if ("water".equals(natural)) return WATER;
		if (waterway != null) return waterway.equals("riverbank") ? WATER : RIVER;
		return -1;
	}

	/**
	 * Reads the answer of Overpass ("out geom" in XML) from IN and adds what it holds; the points
	 * thinned by TOL metres. HOLD (or null): only the lines with a point inside it. Returns how many.
	 */
	public int read(InputStream in, final double tol, final Area hold) throws Exception {
		final int before = shapes.size();
		final String[] remark = { null };
		SAXParserFactory.newInstance().newSAXParser().parse(in, new DefaultHandler() {
			private double[] la = new double[256], lo = new double[256];
			private int c;
			private boolean way, rel, outer;
			private String hw, rw, ww, nat, nm;
			private final List<double[][]> parts = new ArrayList<double[][]>();
			private final StringBuilder text = new StringBuilder();
			private boolean inRemark;

			@Override
			public void startElement(String u, String l, String q, Attributes a) {
				if (q.equals("way") || q.equals("relation")) {
					way = q.equals("way");
					rel = !way;
					c = 0;
					parts.clear();
					hw = rw = ww = nat = nm = null;
				} else if (q.equals("member")) {
					c = 0;
					outer = "way".equals(a.getValue("type")) && !"inner".equals(a.getValue("role"));
				} else if (q.equals("nd") && (way || rel && outer)) {
					String x = a.getValue("lat"), y = a.getValue("lon");
					if (x == null || y == null) return;
					if (c == la.length) {
						la = java.util.Arrays.copyOf(la, c * 2);
						lo = java.util.Arrays.copyOf(lo, c * 2);
					}
					la[c] = Double.parseDouble(x);
					lo[c++] = Double.parseDouble(y);
				} else if (q.equals("tag")) {
					String k = a.getValue("k"), v = a.getValue("v");
					if ("highway".equals(k)) hw = v;
					else if ("railway".equals(k)) rw = v;
					else if ("waterway".equals(k)) ww = v;
					else if ("natural".equals(k)) nat = v;
					else if ("name".equals(k)) nm = v;
				} else if (q.equals("remark")) {
					inRemark = true;
					text.setLength(0);
				}
			}

			@Override
			public void characters(char[] ch, int st, int len) {
				if (inRemark) text.append(ch, st, len);
			}

			@Override
			public void endElement(String u, String l, String q) {
				if (q.equals("remark")) {
					inRemark = false;
					remark[0] = text.toString().trim();
				} else if (q.equals("member")) {
					if (outer && c > 1) parts.add(new double[][] { java.util.Arrays.copyOf(la, c), java.util.Arrays.copyOf(lo, c) });
				} else if (q.equals("way")) {
					way = false;
					put(kindOf(hw, rw, ww, nat), la, lo, c);
				} else if (q.equals("relation")) {
					rel = false;
					byte k = kindOf(hw, rw, ww, nat);
					if (k == WATER) for (double[][] r : rings(parts)) put(k, r[0], r[1], r[0].length);
				}
			}

			private void put(byte k, double[] a, double[] o, int n) {
				if (k < 0 || n < 2) return;
				boolean closed = Math.abs(a[0] - a[n - 1]) < 1e-7 && Math.abs(o[0] - o[n - 1]) < 1e-7;
				if (k == WATER && !closed) k = RIVER;
				if (hold != null && !hold.holds(a[n / 2], o[n / 2], 0) && !hold.holds(a[0], o[0], 0) && !hold.holds(a[n - 1], o[n - 1], 0)) return;
				if (k == WATER) {
					double[][] in = clip(a, o, n);
					if (in[0].length > 3) add(k, nm, in[0], in[1], in[0].length, tol);
				} else add(k, nm, a, o, n, tol);
			}
		});
		// Overpass says so when it stopped before the end (time or memory).
		if (remark[0] != null && remark[0].contains("error")) throw new IOException("Overpass: " + remark[0]);
		return shapes.size() - before;
	}

	/** The surface A, O cut to the map's box with a margin (a long river reaches far outside it). */
	private double[][] clip(double[] a, double[] o, int n) {
		double mg = 0.1 * Math.max(this.n - s, e - w);
		double[] lim = { s - mg, this.n + mg, w - mg, e + mg };
		double[] pa = java.util.Arrays.copyOf(a, n), po = java.util.Arrays.copyOf(o, n);
		for (int side = 0; side < 4; side++) {
			int c = pa.length, m = 0;
			double[] qa = new double[c * 2 + 2], qo = new double[c * 2 + 2];
			for (int i = 0; i < c; i++) {
				int j = (i + c - 1) % c;
				double vi = side < 2 ? pa[i] : po[i], vj = side < 2 ? pa[j] : po[j];
				boolean ii = side % 2 == 0 ? vi >= lim[side] : vi <= lim[side], ij = side % 2 == 0 ? vj >= lim[side] : vj <= lim[side];
				if (ii != ij) {
					double t = (lim[side] - vj) / (vi - vj);
					qa[m] = pa[j] + t * (pa[i] - pa[j]);
					qo[m++] = po[j] + t * (po[i] - po[j]);
				}
				if (ii) {
					qa[m] = pa[i];
					qo[m++] = po[i];
				}
			}
			pa = java.util.Arrays.copyOf(qa, m);
			po = java.util.Arrays.copyOf(qo, m);
			if (m == 0) break;
		}
		return new double[][] { pa, po };
	}

	/** The parts of a surface's edge joined end to end into closed rings (parts that do not close are left out). */
	static List<double[][]> rings(List<double[][]> parts) {
		List<double[][]> left = new ArrayList<double[][]>(parts), out = new ArrayList<double[][]>();
		while (!left.isEmpty()) {
			double[][] r = left.remove(left.size() - 1);
			boolean grown = true;
			while (grown && !shut(r)) {
				grown = false;
				int e = r[0].length - 1;
				for (int i = 0; i < left.size(); i++) {
					double[][] p = left.get(i);
					int z = p[0].length - 1;
					boolean head = near(r, e, p, 0), tail = near(r, e, p, z);
					if (!head && !tail) continue;
					double[] a = java.util.Arrays.copyOf(r[0], e + 1 + z), o = java.util.Arrays.copyOf(r[1], e + 1 + z);
					for (int k = 1; k <= z; k++) {
						a[e + k] = p[0][head ? k : z - k];
						o[e + k] = p[1][head ? k : z - k];
					}
					r = new double[][] { a, o };
					left.remove(i);
					grown = true;
					break;
				}
			}
			if (shut(r)) out.add(r);
		}
		return out;
	}

	private static boolean shut(double[][] r) {
		return r[0].length > 3 && near(r, 0, r, r[0].length - 1);
	}

	private static boolean near(double[][] a, int i, double[][] b, int j) {
		return Math.abs(a[0][i] - b[0][j]) < 1e-7 && Math.abs(a[1][i] - b[1][j]) < 1e-7;
	}

	// --- On the phone -----------------------------------------------------------------------------

	public void write(DataOutputStream o) throws IOException {
		o.writeInt(MAGIC);
		o.writeByte(type);
		o.writeUTF(name);
		o.writeDouble(s);
		o.writeDouble(w);
		o.writeDouble(n);
		o.writeDouble(e);
		o.writeInt(shapes.size());
		for (Shape q : shapes) {
			o.writeByte(q.kind);
			o.writeUTF(q.name.length() > 200 ? q.name.substring(0, 200) : q.name);
			num(o, q.x.length);
			int px = 0, py = 0;
			for (int i = 0; i < q.x.length; i++) {
				num(o, zig(q.x[i] - px));
				num(o, zig(q.y[i] - py));
				px = q.x[i];
				py = q.y[i];
			}
		}
	}

	/** Reads a kept map; only its name and box when HEAD. */
	public static OffMap load(DataInputStream i, boolean head) throws IOException {
		if (i.readInt() != MAGIC) throw new IOException("not a drawn map");
		byte type = i.readByte();
		String name = i.readUTF();
		OffMap m = new OffMap(type, name, i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble());
		if (head) return m;
		int c = i.readInt();
		for (int k = 0; k < c; k++) {
			byte kind = i.readByte();
			String nm = i.readUTF();
			int len = num(i);
			if (len < 0 || len > 5000000) throw new IOException("broken map");
			int[] x = new int[len], y = new int[len];
			int px = 0, py = 0;
			for (int j = 0; j < len; j++) {
				px += zag(num(i));
				py += zag(num(i));
				x[j] = px;
				y[j] = py;
			}
			m.shapes.add(new Shape(kind, nm, x, y));
		}
		return m;
	}

	private static int zig(int v) {
		return (v << 1) ^ (v >> 31);
	}

	private static int zag(int v) {
		return (v >>> 1) ^ -(v & 1);
	}

	private static void num(DataOutputStream o, int v) throws IOException {
		while ((v & ~0x7F) != 0) {
			o.writeByte((v & 0x7F) | 0x80);
			v >>>= 7;
		}
		o.writeByte(v);
	}

	private static int num(DataInputStream i) throws IOException {
		int v = 0;
		for (int sh = 0; sh < 35; sh += 7) {
			int b = i.readUnsignedByte();
			v |= (b & 0x7F) << sh;
			if ((b & 0x80) == 0) return v;
		}
		throw new IOException("broken map");
	}
}
