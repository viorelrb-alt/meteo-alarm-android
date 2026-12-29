package ro.meteoalarm.android.core;

import java.util.HashMap;
import java.util.Map;

/**
 * v3.028.02 (Viorel 29.12, from the Log in Italy): MeteoAlarm names Italy's warnings by region, while a saved
 * town may carry its province ("Fiorenza, Sondrio": Lombardia was yellow and nothing was found) or the region
 * written otherwise ("Emilia-Romagna", the feed has "Emilia e Romagna"). The feed's own name is worked out here
 * from what the town carries; nothing saved changes.
 */
public final class ItZones {
	private ItZones() {}

	/** Folded, letters only: region or province to the feed's region. */
	private static final Map<String, String> REGIONS = new HashMap<String, String>(), PROVINCES = new HashMap<String, String>();

	private static void region(String feed, String others, String provinces) {
		REGIONS.put(key(feed), feed);
		for (String s : others.split(";")) if (s.length() > 0) REGIONS.put(key(s), feed);
		for (String s : provinces.split(";")) PROVINCES.put(key(s), feed);
	}

	static {
		region("Abruzzo", "Abruzzi;Abruzzes;Abruzzen", "L'Aquila;Aquila;Chieti;Pescara;Teramo");
		region("Basilicata", "Lucania", "Potenza;Matera");
		region("Calabria", "", "Catanzaro;Cosenza;Crotone;Reggio Calabria;Reggio di Calabria;Vibo Valentia");
		region("Campania", "", "Avellino;Benevento;Caserta;Napoli;Naples;Neapole;Salerno");
		region("Emilia e Romagna", "Emilia-Romagna", "Bologna;Ferrara;Forlì-Cesena;Forlì;Cesena;Modena;Parma;Piacenza;Ravenna;Reggio Emilia;Reggio nell'Emilia;Rimini");
		region("Friuli Venezia Giulia", "Friuli;Friuli-Veneția Giulia", "Gorizia;Pordenone;Trieste;Udine");
		region("Lazio", "Latium", "Frosinone;Latina;Rieti;Roma;Rome;Viterbo");
		region("Liguria", "Ligurie;Ligurien", "Genova;Genoa;La Spezia;Imperia;Savona");
		region("Lombardia", "Lombardy;Lombardie;Lombardei", "Bergamo;Brescia;Como;Cremona;Lecco;Lodi;Mantova;Mantua;Milano;Milan;Monza e della Brianza;Monza e Brianza;Monza;Pavia;Sondrio;Varese");
		region("Marche", "Marches;Marken", "Ancona;Ascoli Piceno;Fermo;Macerata;Pesaro e Urbino;Pesaro");
		region("Molise", "", "Campobasso;Isernia");
		region("Piemonte", "Piedmont;Piemont", "Alessandria;Asti;Biella;Cuneo;Novara;Torino;Turin;Verbano-Cusio-Ossola;Vercelli");
		region("Puglia", "Apulia;Pouilles;Apulien", "Bari;Barletta-Andria-Trani;Brindisi;Foggia;Lecce;Taranto");
		region("Sardegna", "Sardinia;Sardinien;Sardaigne", "Cagliari;Nuoro;Oristano;Sassari;Sud Sardegna;Carbonia-Iglesias;Medio Campidano;Ogliastra;Olbia-Tempio;Gallura Nord-Est Sardegna;Sulcis Iglesiente");
		region("Sicilia", "Sicily;Sizilien;Sicile", "Agrigento;Caltanissetta;Catania;Enna;Messina;Palermo;Ragusa;Siracusa;Syracuse;Trapani");
		region("Toscana", "Tuscany;Toskana;Toscane", "Arezzo;Firenze;Florence;Florența;Grosseto;Livorno;Lucca;Massa-Carrara;Massa e Carrara;Pisa;Pistoia;Prato;Siena");
		region("Trentino Alto Adige", "Trentino-Alto Adige/Südtirol;Trentino-South Tyrol;Trentino-Tirolul de Sud;Südtirol;South Tyrol;Trentino", "Trento;Bolzano;Bozen;Bolzano - Bozen;Alto Adige");
		region("Umbria", "Ombrie;Umbrien", "Perugia;Terni");
		region("Valle d'Aosta", "Valle d'Aosta/Vallée d'Aoste;Vallée d'Aoste;Aosta Valley;Valea Aostei;Aostatal", "Aosta;Aoste");
		region("Veneto", "Venetia;Vénétie;Venetien", "Belluno;Padova;Padua;Rovigo;Treviso;Venezia;Venice;Veneția;Verona;Vicenza");
	}

	private static String key(String s) {
		return Warnings.fold(s).replaceAll("[^a-z]", "");
	}

	/** What a map service writes before a province's name. */
	private static final String BEFORE = "^(citta metropolitana di|provincia autonoma di|libero consorzio comunale di|provincia di|provincia|province of|metropolitan city of|orasul metropolitan) +";

	private static String find(Map<String, String> m, String name) {
		if (name == null) return null;
		String n = Warnings.fold(name.trim());
		String r = m.get(key(n));
		if (r == null) r = m.get(key(n.replaceFirst(BEFORE, "").replaceFirst(" +(capitale|province)$", "")));
		return r;
	}

	/**
	 * The feed's region of an Italian town; null when neither its region nor its province is known. A region
	 * the town carries wins over a province; the town's own name is not looked at.
	 */
	public static String region(String county, String match) {
		String[] parts = (county + "/" + match).split("/");
		for (String p : parts) {
			String r = find(REGIONS, p);
			if (r != null) return r;
		}
		for (String p : parts) {
			String r = find(PROVINCES, p);
			if (r != null) return r;
		}
		return null;
	}
}
