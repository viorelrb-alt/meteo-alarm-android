package ro.meteoalarm.android.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Farmer plan phase 11: all of a parcel's data as tables for Excel, one CSV each, in one .zip: the log
 * of facts, the treatments, the irrigation, the daily weather, the harvests and the seasons. Each CSV is
 * UTF-8 with a BOM, ';' between fields, the language's decimal sign, dates as yyyy-MM-dd. Plain Java.
 */
public final class FullExport {
	private FullExport() {
	}

	/** One table: the file's name in the zip and its lines, the head first. */
	public static final class Table {
		public final String name;
		public final List<String[]> rows = new ArrayList<String[]>();

		Table(String name, String... head) {
			this.name = name;
			rows.add(head);
		}
	}

	/** True when there is nothing but the history's start: no facts and no weather days. */
	public static boolean empty(List<Crops.Ev> evs, Agro.Days days) {
		if (days != null && !days.date.isEmpty()) return false;
		for (Crops.Ev e : evs) if (!e.kind.equals(Crops.CREATED)) return false;
		return true;
	}

	/** The name of the zip: the parcel's (without the signs a file name cannot hold) and the day. */
	public static String fileName(String parcel, String today) {
		String p = parcel.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "-").replaceAll("\\s+", "-").replaceAll("-{2,}", "-").replaceAll("^[-.]+|-+$", "");
		return (p.length() == 0 ? "parcela" : p) + (Tr.ro() ? "-date-" : "-data-") + today + ".zip";
	}

	/**
	 * The tables of parcel PARCEL: its facts EVS (the oldest first), the weather days WEATHER (the file of
	 * days) and the season's days KEPT (for the seasons' rain and degree-days, as on screen; may be null).
	 */
	public static List<Table> tables(String parcel, List<Crops.Ev> evs, Agro.Days weather, Agro.Days kept) {
		List<Table> out = new ArrayList<Table>();
		out.add(log(parcel, evs));

		Table t = new Table(Tr.ro() ? "tratamente.csv" : "treatments.csv", date(), time(), sub(), label("product"), label("subst"), label("type"),
				label("dose"), label("unit"), label("phi"), label("wx"), label("wT"), label("wW"), label("wH"), label("wD"), label("wR"));
		// v3.030: moisture and losses have their columns only when a harvest has them
		boolean more = false;
		for (Crops.Ev e : evs) more |= e.kind.equals(Crops.HARVEST) && (e.get("moist").length() > 0 || e.get("loss").length() > 0);
		Table w = new Table(Tr.ro() ? "irigari.csv" : "irrigation.csv", date(), sub(), label("mm"), label("m3"), label("note"));
		List<String> hh = new ArrayList<String>(java.util.Arrays.asList(date(), sub(), label("crop"), label("variety"), label("sow"), label("tha"),
				label("t"), label("ha"), label("note")));
		if (more) {
			hh.add(label("moist"));
			hh.add(label("loss"));
		}
		Table h = new Table(Tr.ro() ? "recolte.csv" : "harvests.csv", hh.toArray(new String[0]));
		Table x = new Table(Tr.ro() ? "culturi-pierdute.csv" : "lost-crops.csv", date(), sub(), label("crop"), label("variety"), label("sow"), label("cause"),
				label("pct"), Tr.t("Area affected, ha", "Suprafață afectată, ha"), label("note"));
		for (Crops.Ev e : evs) {
			if (e.kind.equals(Crops.TREAT))
				t.rows.add(new String[] { e.date, e.time, where(parcel, e.where), val(e, "product"), val(e, "subst"), val(e, "type"), val(e, "dose"),
						val(e, "unit"), val(e, "phi"), val(e, "wx"), val(e, "wT"), val(e, "wW"), val(e, "wH"), val(e, "wD"), val(e, "wR") });
			else if (e.kind.equals(Crops.IRRIG))
				w.rows.add(new String[] { e.date, where(parcel, e.where), val(e, "mm"), val(e, "m3"), val(e, "note") });
			else if (e.kind.equals(Crops.LOST))
				x.rows.add(new String[] { e.date, where(parcel, e.where), val(e, "crop"), val(e, "variety"), val(e, "sow"), val(e, "cause"), val(e, "pct"),
						val(e, "ha"), val(e, "note") });
			else if (e.kind.equals(Crops.HARVEST))
			{
				List<String> hr = new ArrayList<String>(java.util.Arrays.asList(e.date, where(parcel, e.where), val(e, "crop"), val(e, "variety"), val(e, "sow"),
						val(e, "tha"), val(e, "t"), val(e, "ha"), val(e, "note")));
				if (more) {
					hr.add(val(e, "moist"));
					hr.add(val(e, "loss"));
				}
				h.rows.add(hr.toArray(new String[0]));
			}
		}
		out.add(t);
		out.add(w);

		Table d = new Table(Tr.ro() ? "zile-meteo.csv" : "weather-days.csv", date(), Tr.t("High, °C", "Maxima, °C"), Tr.t("Low, °C", "Minima, °C"),
				Tr.t("Rain, mm", "Ploaie, mm"));
		if (weather != null) for (int k = 0; k < weather.date.size(); k++) {
			double[] v = weather.v.get(k);
			d.rows.add(new String[] { weather.date.get(k), number(v[0]), number(v[1]), number(v[2]) });
		}
		out.add(d);
		out.add(h);
		out.add(x);

		Table s = new Table(Tr.ro() ? "sezoane.csv" : "seasons.csv", label("crop"), label("variety"), sub(), label("sow"), Tr.t("Harvest date", "Data recoltării"),
				Tr.t("Days", "Zile"), Tr.t("Days with weather", "Zile cu vreme"), label("tha"), label("t"), label("ha"), Tr.t("Rain, mm", "Ploaie, mm"),
				Tr.t("Degree-days", "Grade-zile"), Tr.t("Irrigation, mm", "Irigare, mm"), Tr.t("Treatments", "Tratamente"), Tr.t("Products", "Produse"), label("note"),
				Tr.t("Date of the loss", "Data pierderii"), label("pct"), label("cause"));
		for (Crops.Season y : Crops.seasons(evs, kept)) {
			Agro.Crop c = y.agro();
			boolean sown = y.sow.length() == 10;
			StringBuilder pr = new StringBuilder();
			for (String p : y.products) pr.append(pr.length() > 0 ? ", " : "").append(p);
			StringBuilder when = new StringBuilder(), much = new StringBuilder(), why = new StringBuilder();
			for (Crops.Ev e : y.losses) {
				String sep = when.length() > 0 ? ", " : "";
				when.append(sep).append(e.date);
				much.append(sep).append(val(e, "pct"));
				why.append(sep).append(val(e, "cause"));
			}
			s.rows.add(new String[] { c != null ? c.name() : y.crop, y.variety, where(parcel, y.where), y.sow, y.lost ? "" : y.harvest, sown ? String.valueOf(y.days) : "",
					sown ? String.valueOf(y.known) : "", number(y.tha), number(y.t), number(y.ha), number(y.rain), Double.isNaN(y.gdd) ? "" : String.valueOf(Math.round(y.gdd)),
					sown ? number(y.irrig) : "", sown ? String.valueOf(y.treats) : "", pr.toString(), y.note, when.toString(), much.toString(), why.toString() });
		}
		out.add(s);
		Table n = counts(parcel, evs);
		if (n != null) out.add(n);
		return out;
	}

	/** v3.040: the field counts, a line for each sample; null when there is none. */
	private static Table counts(String parcel, List<Crops.Ev> evs) {
		Table t = null;
		for (Crops.Ev e : evs) {
			if (!e.kind.equals(Crops.COUNT)) continue;
			Count c = Count.of(e);
			int no = 0;
			for (Count.Sample m : c.list) {
				if (t == null) t = new Table(Tr.ro() ? "numaratori.csv" : "field-counts.csv", date(), sub(), label("crop"), Tr.t("Sample", "Proba"), label("row"),
						Tr.t("Row counted, m", "Rând numărat, m"), Tr.t("What was counted", "Ce s-a numărat"), Tr.t("Counted on the row", "Numărate pe rând"), Tr.t("Per m²", "Pe m²"),
						Tr.t("Grains in one", "Boabe în fiecare"), label("mass"), Tr.t("Moisture of the grains weighed, %", "Umiditatea boabelor cântărite, %"), label("loss"), label("tha"));
				boolean pod = c.unit.equals(Count.POD);
				t.rows.add(new String[] { e.date, where(parcel, e.where), val(e, "crop"), String.valueOf(++no), number(c.row), number(m.len),
						Count.unitName(c.unit), number(pod ? m.n * m.a : m.n), number(c.perM2(m)), number(c.grains(m)), number(c.mass()), number(c.moist), number(c.loss), number(c.tha(m)) });
			}
		}
		return t;
	}

	/** The facts' fields in their order in the log table; the others after, as met. */
	private static final String[] KEYS = { "product", "subst", "type", "dose", "unit", "phi", "mm", "m3", "crop", "variety", "sow", "name", "phase", "tha", "t", "ha",
			"cause", "pct", "rain", "est", "min", "max", "soil", "seen", "text", "note", "wx", "wT", "wW", "wH", "wD", "wR", "n", "lines",
			"dens", "dunit", "row", "fert", "fertkg", "moist", "loss", "what", "amount", "when", "plants", "cnt", "mass" };

	/** Every fact of the log, a line each; a column for each field that some fact has. */
	private static Table log(String parcel, List<Crops.Ev> evs) {
		Set<String> met = new LinkedHashSet<String>();
		for (Crops.Ev e : evs)
			if (!Count.blank(e)) for (String k : e.f.keySet()) if (val(e, k).length() > 0) met.add(k);
		List<String> keys = new ArrayList<String>();
		for (String k : KEYS) if (met.remove(k)) keys.add(k);
		keys.addAll(met);
		String[] head = new String[4 + keys.size()];
		head[0] = date();
		head[1] = time();
		head[2] = Tr.t("Record", "Înregistrare");
		head[3] = sub();
		for (int i = 0; i < keys.size(); i++) head[4 + i] = label(keys.get(i));
		Table t = new Table(Tr.ro() ? "jurnal.csv" : "log.csv", head);
		for (Crops.Ev e : evs) {
			if (Count.blank(e)) continue;
			String[] r = new String[head.length];
			r[0] = e.date;
			r[1] = e.time;
			r[2] = kind(e.kind);
			r[3] = where(parcel, e.where);
			for (int i = 0; i < keys.size(); i++) r[4 + i] = val(e, keys.get(i));
			t.rows.add(r);
		}
		return t;
	}

	/** Field K of fact E as the farmer reads it ("" when it has none, or it is only the app's own). */
	static String val(Crops.Ev e, String k) {
		String v = e.get(k);
		if (v.length() == 0 || k.equals("migrated") || k.equals("smp") || k.equals("own")) return "";
		if (k.equals("unit") && e.kind.equals(Crops.COUNT)) return Count.unitName(v);
		if (k.equals("type")) {
			// a treatment's kind; on the other facts it is the app's number of the crop's type
			if (!e.kind.equals(Crops.TREAT)) return "";
			if (v.equals("fungicide")) return Tr.t("Fungicide", "Fungicid");
			if (v.equals("insecticide")) return Tr.t("Insecticide", "Insecticid");
			if (v.equals("herbicide")) return Tr.t("Herbicide", "Erbicid");
			return v.equals("foliar") ? Tr.t("Foliar", "Foliar") : v;
		}
		if (k.equals("crop")) {
			Agro.Crop c = Agro.crop(v);
			return c != null ? c.name() : v;
		}
		if (k.equals("seen")) {
			StringBuilder b = new StringBuilder();
			for (String s : v.split(",")) {
				String n = s.equals("frost") ? Tr.t("hoarfrost", "brumă") : s.equals("hail") ? Tr.t("hail", "grindină")
						: s.equals("ice") ? Tr.t("glaze ice", "polei") : s.equals("pool") ? Tr.t("pooling", "băltire") : s;
				b.append(b.length() > 0 ? ", " : "").append(n);
			}
			return b.toString();
		}
		if (k.equals("cause")) return Crops.causeName(v);
		if (k.equals("what")) return Crops.seenName(v);
		if (k.equals("amount")) return Crops.amountName(v);
		if (k.equals("when")) return Crops.countName(v);
		if (k.equals("dunit")) return Crops.densityUnitName(v);
		// "phase" is its number; the name is in "name"
		if (k.equals("phase")) return e.get("name").length() > 0 ? "" : v;
		for (String n : new String[] { "dose", "phi", "mm", "m3", "pct", "tha", "t", "ha", "rain", "est", "min", "max", "soil", "wT", "wW", "wH", "wD", "wR", "dens", "row", "fertkg", "moist",
				"loss", "plants", "cnt", "mass" })
			if (k.equals(n)) return number(e.num(k));
		return v;
	}

	/** A number with the language's decimal sign; "" for none. */
	static String number(double v) {
		return Double.isNaN(v) ? "" : Crops.num(v).replace('.', Tr.dot());
	}

	private static String where(String parcel, String w) {
		return w.length() == 0 ? "" : Crops.code(parcel, w.charAt(0), true);
	}

	private static String date() {
		return Tr.t("Date", "Data");
	}

	private static String time() {
		return Tr.t("Time", "Ora");
	}

	private static String sub() {
		return Tr.t("Subparcel", "Subparcelă");
	}

	private static String kind(String k) {
		if (k.equals(Crops.IRRIG)) return Tr.t("Irrigation", "Irigare");
		if (k.equals(Crops.MEAS)) return Tr.t("Measured", "Măsurat");
		if (k.equals(Crops.TREAT)) return Tr.t("Treatment", "Tratament");
		if (k.equals(Crops.NOTE)) return Tr.t("Note", "Notă");
		if (k.equals(Crops.OBS)) return Tr.t("Observation", "Observație");
		if (k.equals(Crops.COUNT)) return Tr.t("Field count", "Numărătoare");
		if (k.equals(Crops.PHASE)) return Tr.t("Phase seen", "Fază observată");
		if (k.equals(Crops.SOW)) return Tr.t("Sown", "Semănat");
		if (k.equals(Crops.CROP)) return Tr.t("Crop chosen", "Cultură aleasă");
		if (k.equals(Crops.HARVEST)) return Tr.t("Harvested", "Recoltat");
		if (k.equals(Crops.LOST)) return Tr.t("Crop lost", "Cultură pierdută");
		if (k.equals(Crops.SPLIT)) return Tr.t("Parcel split", "Parcelă împărțită");
		if (k.equals(Crops.MERGE)) return Tr.t("Parcel joined back", "Parcelă unită la loc");
		if (k.equals(Crops.CREATED)) return Tr.t("History started", "Istoric început");
		return k;
	}

	/** The head of field K's column. */
	private static String label(String k) {
		if (k.equals("product")) return Tr.t("Product", "Produs");
		if (k.equals("subst")) return Tr.t("Active substance", "Substanță activă");
		if (k.equals("type")) return Tr.t("Type", "Tip");
		if (k.equals("dose")) return Tr.t("Dose", "Doză");
		if (k.equals("unit")) return Tr.t("Unit", "Unitate");
		if (k.equals("phi")) return Tr.t("Pre-harvest interval, days", "Timp de pauză, zile");
		if (k.equals("mm")) return Tr.t("Water, mm", "Apă, mm");
		if (k.equals("m3")) return Tr.t("Water, m³", "Apă, m³");
		if (k.equals("crop")) return Tr.t("Crop", "Cultură");
		if (k.equals("variety")) return Tr.t("Variety", "Soi");
		if (k.equals("sow")) return Tr.t("Sown on", "Semănat la");
		if (k.equals("name")) return Tr.t("Name", "Nume");
		if (k.equals("phase")) return Tr.t("Phase", "Faza");
		if (k.equals("tha")) return Tr.t("Yield, t/ha", "Producție, t/ha");
		if (k.equals("t")) return Tr.t("Total, t", "Total, t");
		if (k.equals("ha")) return Tr.t("Area, ha", "Suprafață, ha");
		if (k.equals("rain")) return Tr.t("Rain measured, mm", "Ploaie măsurată, mm");
		if (k.equals("est")) return Tr.t("Rain estimated, mm", "Ploaie estimată, mm");
		if (k.equals("min")) return Tr.t("Low measured, °C", "Minima măsurată, °C");
		if (k.equals("max")) return Tr.t("High measured, °C", "Maxima măsurată, °C");
		if (k.equals("soil")) return Tr.t("Soil moisture, %", "Umiditate sol, %");
		if (k.equals("seen")) return Tr.t("You saw", "Ai văzut");
		if (k.equals("cause")) return Tr.t("Cause of the loss", "Motivul pierderii");
		if (k.equals("pct")) return Tr.t("Lost, %", "Pierdut, %");
		if (k.equals("text")) return Tr.t("Note text", "Textul notei");
		if (k.equals("note")) return Tr.t("Note", "Notă");
		if (k.equals("dens")) return Tr.t("Density", "Densitate");
		if (k.equals("dunit")) return Tr.t("Density unit", "Unitatea densității");
		if (k.equals("row")) return Tr.t("Between rows, cm", "Între rânduri, cm");
		if (k.equals("fert")) return Tr.t("Fertiliser", "Îngrășământ");
		if (k.equals("fertkg")) return Tr.t("Fertiliser, kg/ha", "Îngrășământ, kg/ha");
		if (k.equals("moist")) return Tr.t("Moisture, %", "Umiditate, %");
		if (k.equals("loss")) return Tr.t("Losses, kg/ha", "Pierderi, kg/ha");
		if (k.equals("what")) return Tr.t("Observed", "Observat");
		if (k.equals("amount")) return Tr.t("How much", "Cât de mult");
		if (k.equals("when")) return Tr.t("Counted", "Numărat");
		if (k.equals("cnt")) return Tr.t("Samples", "Probe");
		if (k.equals("mass")) return Tr.t("Mass of 1000 grains, g", "Masa a 1000 de boabe, g");
		if (k.equals("plants")) return Tr.t("Plants per m²", "Plante pe m²");
		if (k.equals("wx")) return Tr.t("Spray weather", "Vremea la stropit");
		if (k.equals("wT")) return Tr.t("Temperature, °C", "Temperatura, °C");
		if (k.equals("wW")) return Tr.t("Wind, km/h", "Vânt, km/h");
		if (k.equals("wH")) return Tr.t("Humidity, %", "Umiditate aer, %");
		if (k.equals("wD")) return "ΔT, °C";
		if (k.equals("wR")) return Tr.t("Rain in next 12 h, mm", "Ploaie în următoarele 12 h, mm");
		if (k.equals("n")) return Tr.t("Subparcels", "Subparcele");
		if (k.equals("lines")) return Tr.t("Split lines", "Linii de împărțire");
		return k;
	}

	/** T as the bytes of a CSV file: BOM, ';', quotes where needed. */
	public static byte[] csv(Table t) {
		StringBuilder b = new StringBuilder("\uFEFF");
		for (String[] r : t.rows) {
			for (int k = 0; k < r.length; k++) {
				String v = r[k] == null ? "" : r[k];
				if (k > 0) b.append(';');
				if (v.indexOf(';') >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0) v = "\"" + v.replace("\"", "\"\"") + "\"";
				b.append(v);
			}
			b.append("\r\n");
		}
		try {
			return b.toString().getBytes("UTF-8");
		} catch (java.io.UnsupportedEncodingException e) {
			throw new AssertionError(e);
		}
	}

	/** The tables as one .zip. */
	public static byte[] zip(List<Table> tables) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ZipOutputStream z = new ZipOutputStream(out);
		for (Table t : tables) {
			z.putNextEntry(new ZipEntry(t.name));
			z.write(csv(t));
			z.closeEntry();
		}
		z.close();
		return out.toByteArray();
	}
}
