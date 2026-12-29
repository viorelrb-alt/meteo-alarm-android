import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Quakes;
import ro.meteoalarm.android.core.Warnings;

/** v3.028.02: the Italian warnings and INGV's 24 hours, with the towns and zone names of the Log of 29.12. */
public class WarnFixCheck {
	static int bad;

	static void check(String what, boolean ok) {
		System.out.println((ok ? "ok    " : "FAIL  ") + what);
		if (!ok) bad++;
	}

	static final long NOW = System.currentTimeMillis();

	static String at(long t) {
		SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US);
		f.setTimeZone(TimeZone.getTimeZone("UTC"));
		return f.format(new Date(t));
	}

	/** The legacy feed with a yellow wind warning for each zone. */
	static String feed(String... zones) {
		StringBuilder b = new StringBuilder("<feed>");
		for (String z : zones)
			b.append("<entry><cap:areaDesc>").append(z).append("</cap:areaDesc><cap:onset>").append(at(NOW)).append("</cap:onset><cap:expires>")
					.append(at(NOW + 86400000L)).append("</cap:expires><title>Yellow Wind Warning issued for Italy - ").append(z).append("</title></entry>");
		return b.append("</feed>").toString();
	}

	/** The zones of the feed, as the Log of 29.12 lists them. */
	static final String[] ZONES = { "Valle d'Aosta", "Lombardia", "Piemonte", "Veneto", "Trentino Alto Adige", "Molise", "Abruzzo", "Campania", "Puglia", "Sicilia",
			"Basilicata", "Calabria", "Sardegna", "Friuli Venezia Giulia", "Marche", "Emilia e Romagna", "Liguria", "Umbria", "Toscana", "Lazio" };

	static void town(String name, String county, String match, String zone) {
		Cities.City c = new Cities.City("it", county, name, 45, 10, match);
		check(name + " (" + county + ") gets the warning of " + zone, Warnings.parse(feed(zone), c.warnNames(), NOW).size() == 1);
		String[] others = new String[ZONES.length - 1];
		int n = 0;
		for (String z : ZONES) if (!z.equals(zone)) others[n++] = z;
		check(name + " gets nothing from the other 19 regions", Warnings.parse(feed(others), c.warnNames(), NOW).isEmpty());
	}

	public static void main(String[] args) {
		town("Fiorenza", "Sondrio", "Sondrio/Fiorenza", "Lombardia");
		town("Pontedera", "Pisa", "Pisa/Pontedera", "Toscana");
		town("Pisa", "Toscana", "Toscana/Pisa/Pisa", "Toscana");
		town("Florența", "Toscana", "Toscana/Firenze", "Toscana");
		town("Roma", "Lazio", "Lazio/Roma/Rome", "Lazio");
		town("Bologna", "Emilia-Romagna", "Emilia-Romagna/Bologna", "Emilia e Romagna");
		town("Udine", "Friuli-Venezia Giulia", "Friuli-Venezia Giulia/Udine", "Friuli Venezia Giulia");
		town("Trento", "Trentino-Alto Adige", "Trentino-Alto Adige/Trento", "Trentino Alto Adige");
		town("Aosta", "Valle d'Aosta", "Valle d'Aosta", "Valle d'Aosta");
		town("Monza", "Monza e della Brianza", "Monza e della Brianza/Monza", "Lombardia");
		town("Bagno", "Città Metropolitana di Firenze", "", "Toscana");

		// Elsewhere the names are searched as before.
		Cities.City bg = new Cities.City("bg", "Sofia", "Sofia", 42.69, 23.32, "Sofia");
		check("Bulgaria unchanged", Arrays.asList(bg.warnNames()).toString().equals("[Sofia, Sofia, Sofia]"));
		Cities.City odd = new Cities.City("it", "Qqq", "Xyz", 45, 10, "");
		check("unknown Italian province: searched as before", Arrays.asList(odd.warnNames()).toString().equals("[Qqq, Xyz]"));

		String ingv = Quakes.official("it").url;
		check("INGV is asked with a start time", ingv.contains("starttime={start}"));

		System.out.println(bad == 0 ? "OK" : bad + " FAILED");
		System.exit(bad == 0 ? 0 : 1);
	}
}
