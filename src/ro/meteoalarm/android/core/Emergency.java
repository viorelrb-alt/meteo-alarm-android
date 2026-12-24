package ro.meteoalarm.android.core;

/**
 * v2.320 (Viorel 24.12): the emergency number of the country you are in (continental Europe and the
 * US), for the Call button of NAVIGARE. Source: the national lists summarised in Wikipedia's
 * "List of emergency telephone numbers" and EENA's pages on 112 (checked 24.12.2026); the countries
 * where 112 is not the number of every service say so in OTHERS. Where no general number is sure
 * (Bosnia, Belarus, Kosovo) the police number is the first.
 */
public final class Emergency {
	private Emergency() {
	}

	/** The number to dial in country CC (lower-case code; "us" for every state) and the others worth knowing: { number, others }. */
	public static String[] of(String cc) {
		if (cc == null) cc = "";
		cc = cc.toLowerCase();
		if (cc.startsWith("us")) return new String[] { "911", "" };
		if (cc.equals("gb")) return new String[] { "999", "112" };
		if (cc.equals("ie")) return new String[] { "112", "999" };
		if (cc.equals("ba")) return new String[] { "122", "124 (" + Tr.t("ambulance", "ambulanță") + ") · 123 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("by")) return new String[] { "102", "103 (" + Tr.t("ambulance", "ambulanță") + ") · 101 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("xk")) return new String[] { "192", "194 (" + Tr.t("ambulance", "ambulanță") + ") · 193 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("ch")) return new String[] { "112", "117 (" + Tr.t("police", "poliție") + ") · 144 (" + Tr.t("ambulance", "ambulanță") + ") · 118 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("no")) return new String[] { "112", "113 (" + Tr.t("ambulance", "ambulanță") + ") · 110 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("al")) return new String[] { "112", "129 · 127 · 128" };
		if (cc.equals("ru")) return new String[] { "112", "102 · 103 · 101" };
		// The EU, the countries that have taken 112, and the small states around.
		return new String[] { "112", "" };
	}
}
