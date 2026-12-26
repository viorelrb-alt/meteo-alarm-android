package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Farm;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.358 (farmer plan, phase 7): two notices for the parcels with a crop, each off until turned on in ⚙︎: a high disease
 * risk (60 % or more in the next 24 hours; at most one a day for a parcel) and a pre-harvest interval ending today or
 * tomorrow (once for each end date). They do not depend on the parcel's bell. Nothing is sent between 22:00 and 06:00.
 */
final class FarmAlerts {
	static final String DISEASE = "farmDis", PHI = "farmPhi";
	static final int RISK_PCT = 60, FROM_HOUR = 6, TO_HOUR = 22;
	/** Weather older than this says nothing about the next 24 hours. */
	private static final long FRESH_MS = 6 * 3600000L;
	/** The last reason written in the log for a parcel, so that a check every 15 minutes does not fill it. */
	private static final Map<String, String> told = new java.util.HashMap<String, String>();

	private FarmAlerts() {
	}

	static boolean on(Context ctx, String which) {
		return Fetcher.prefs(ctx).getBoolean(which, false);
	}

	/** Something for the background to look at. */
	static boolean anyOn(Context ctx) {
		return Parcels.farmer(ctx) && (on(ctx, DISEASE) || on(ctx, PHI));
	}

	/** A switch was just turned on: the next check writes every reason in the log again. */
	static synchronized void retell() {
		told.clear();
	}

	/** Off the main thread. Both switches off (the default): nothing is read and nothing downloaded. */
	static void run(Context ctx) {
		run(ctx, Calendar.getInstance(), NetJob.online(ctx));
	}

	static synchronized void run(Context ctx, Calendar now, boolean online) {
		try {
			if (!anyOn(ctx)) return;
			Lang.apply(ctx);
			int h = now.get(Calendar.HOUR_OF_DAY);
			if (h < FROM_HOUR || h >= TO_HOUR) {
				log(ctx, "ore", "alerte parcele: între 22:00 și 06:00 nu se trimite nimic");
				return;
			}
			if (!Notifier.allowed(ctx)) {
				log(ctx, "ore", "alerte parcele: telefonul nu permite notificări aplicației");
				return;
			}
			told.remove("ore");
			String today = Farm.date(now, 0), tom = Farm.date(now, 1);
			for (Parcels.Parcel p : Parcels.real(ctx)) {
				try {
					Crops.State st = CropStore.state(ctx, p);
					boolean crop = false;
					for (Crops.Sub s : st.subs) crop |= s.crop() != null;
					if (!crop) {
						log(ctx, "c" + p.id, "parcela " + p.name + ": fără cultură, fără alerte");
						continue;
					}
					if (on(ctx, PHI)) phi(ctx, p, st, today, tom);
					if (on(ctx, DISEASE)) disease(ctx, p, st, now, today, online);
				} catch (Exception e) {
					Log.e(ctx, "NOTIF", "alerte pentru parcela " + p.name, e);
				}
			}
		} catch (Exception e) {
			Log.e(ctx, "NOTIF", "alerte parcele", e);
		}
	}

	/** The intervals ending today or tomorrow; the subparcels sharing an end date make one notice. */
	private static void phi(Context ctx, Parcels.Parcel p, Crops.State st, String today, String tom) {
		Map<String, List<Crops.Sub>> ends = new TreeMap<String, List<Crops.Sub>>();
		for (Crops.Sub s : st.subs) {
			String until = CropStore.phiUntil(ctx, p.id, st.split() ? String.valueOf(s.code) : "", today);
			if (!until.equals(today) && !until.equals(tom)) continue;
			List<Crops.Sub> l = ends.get(until);
			if (l == null) ends.put(until, l = new ArrayList<Crops.Sub>());
			l.add(s);
		}
		if (ends.isEmpty()) {
			log(ctx, "p" + p.id, "parcela " + p.name + ": niciun timp de pauză care se termină azi sau mâine");
			return;
		}
		SharedPreferences sp = Fetcher.prefs(ctx);
		for (Map.Entry<String, List<Crops.Sub>> e : ends.entrySet()) {
			String date = e.getKey(), key = "nFarmPhi-" + p.id + "-" + date;
			if (sp.getBoolean(key, false)) {
				log(ctx, "p" + p.id, "parcela " + p.name + ": timpul de pauză până la " + date + " a fost deja anunțat");
				continue;
			}
			StringBuilder where = new StringBuilder();
			if (st.split() && e.getValue().size() < st.subs.size())
				for (Crops.Sub s : e.getValue()) where.append(where.length() > 0 ? ", " : "").append(Crops.code(p.name, s.code, true));
			else where.append(p.name);
			String title = Parcels.title(where.toString(), Tr.t("Pre-harvest interval", "Timp de pauză"));
			String body = Tr.t("You can harvest after {1}", "Recoltarea e posibilă după {1}").replace("{1}", dayMonth(date));
			sp.edit().putBoolean(key, true).apply();
			Notifier.post(ctx, 0x200000 + (int) ((p.id * 31 + date.hashCode()) & 0xFFFF), title, body);
			Log.i(ctx, "NOTIF", title + " · " + body);
		}
	}

	private static void disease(Context ctx, Parcels.Parcel p, Crops.State st, Calendar now, String today, boolean online) {
		SharedPreferences sp = Fetcher.prefs(ctx);
		String key = "nFarmDis-" + p.id;
		if (today.equals(sp.getString(key, ""))) {
			log(ctx, "d" + p.id, "parcela " + p.name + ": riscul de boală a fost deja anunțat azi");
			return;
		}
		// only a crop in the field: sown (or a perennial one, without a sowing date)
		List<Crops.Sub> field = new ArrayList<Crops.Sub>();
		for (Crops.Sub s : st.subs) {
			Agro.Crop c = s.crop();
			if (c != null && (s.sow.length() == 10 ? s.sow.compareTo(today) <= 0 : c.from == 0)) field.add(s);
		}
		if (field.isEmpty()) {
			log(ctx, "d" + p.id, "parcela " + p.name + ": cultura nu e semănată, fără alertă de boală");
			return;
		}
		Farm.Data d = Parcels.data(ctx, p.id);
		if (online && (d == null || System.currentTimeMillis() - Parcels.fetched(ctx, p.id) >= Parcels.ALERT_MS)) {
			try {
				d = Parcels.fetch(ctx, p);
			} catch (Exception e) {
				Log.w(ctx, "FERMIER", "parcela " + p.name + ": Open-Meteo nu a răspuns (" + Fetcher.reason(e, false) + ")");
			}
		}
		int cur = d == null || System.currentTimeMillis() - Parcels.fetched(ctx, p.id) >= FRESH_MS ? -1 : d.nowIndex(now);
		if (cur < 0) {
			log(ctx, "d" + p.id, "parcela " + p.name + ": fără date meteo proaspete, fără alertă de boală");
			return;
		}
		int[] run = Agro.fungalRun(d, cur, 24);
		int best = -1;
		Crops.Sub worst = null;
		for (Crops.Sub s : field) {
			int pct = Agro.diseasePct(s.crop(), d, cur, 24, run);
			if (pct > best) {
				best = pct;
				worst = s;
			}
		}
		if (best < RISK_PCT) {
			log(ctx, "d" + p.id, "parcela " + p.name + ": risc de boală " + best + "%, sub " + RISK_PCT + "%");
			return;
		}
		Agro.Crop c = worst.crop();
		String where = st.split() ? Crops.code(p.name, worst.code, true) : p.name;
		// the vine's rule adds up the rain of 48 hours (Agro.diseasePct), the others look at 24
		String body = (c.key.equals("vine") ? Tr.t("High risk: {1}% in the next 48 hours", "Risc ridicat: {1}% în următoarele 48 h")
				: Tr.t("High risk: {1}% in the next 24 hours", "Risc ridicat: {1}% în următoarele 24 h")).replace("{1}", String.valueOf(best));
		String title = Parcels.title(where, c.disease());
		sp.edit().putString(key, today).apply();
		Notifier.post(ctx, 0x100000 + (int) (p.id & 0xFFFF), title, body);
		Log.i(ctx, "NOTIF", title + " · " + body);
	}

	private static String dayMonth(String iso) {
		return new java.text.SimpleDateFormat("d MMM", new Locale(Tr.lang().equals("us") ? "en" : Tr.lang())).format(new java.util.Date(Agro.millis(iso)));
	}

	private static void log(Context ctx, String key, String line) {
		if (line.equals(told.get(key))) return;
		told.put(key, line);
		Log.i(ctx, "NOTIF", line);
	}

	/** The parcel is deleted for good: its "already told" marks go. */
	static void forget(Context ctx, long id) {
		SharedPreferences sp = Fetcher.prefs(ctx);
		SharedPreferences.Editor e = sp.edit().remove("nFarmDis-" + id);
		for (String k : sp.getAll().keySet()) if (k.startsWith("nFarmPhi-" + id + "-")) e.remove(k);
		e.apply();
	}
}
