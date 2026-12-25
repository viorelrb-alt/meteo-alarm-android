package ro.meteoalarm.android.core;

/**
 * The emergency number of the country you are in (continental Europe and the US), for the Call button of
 * NAVIGARE. v2.328 (Viorel 24.12): the countries outside the EU checked on official pages (24.12.2026):
 * GB gov.uk; CH ch.ch; NO dsb.no; IS 112.is; LI landespolizei.li; MD evo.gov.md; ME gov.me; MK cuk.gov.mk;
 * SM gov.sm and iss.sm; MC gouv.mc; VA vaticanstate.va; AD visitandorra.com (the tourism board of the government);
 * AL e-albania.al (police 129, ambulance 127, fire 128; 112 is not on its pages); BA gov.uk and the EU delegation
 * (112 is not in service yet); RS srbija.gov.rs (192 / 193 / 194; 112 not yet working, N1 2024); BY the Belarus
 * regional government (101, 102, 103, 104 stay; 112 added); XK, TR, RU gov.uk travel advice (the countries' own
 * pages did not open); UA mvs.gov.ua has the 112 service, 101 / 102 / 103 from gov.uk. The EU countries: 112.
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
		if (cc.equals("mk")) return new String[] { "112", "192 (" + Tr.t("police", "poliție") + ")" + " · " + "194 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "193 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("me")) return new String[] { "112", "122 (" + Tr.t("police", "poliție") + ")" + " · " + "124 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "123 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("ba")) return new String[] { "122", "124 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "123 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("by")) return new String[] { "102", "112" + " · " + "103 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "101 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("xk")) return new String[] { "112", "192 (" + Tr.t("police", "poliție") + ")" + " · " + "194 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "193 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("ch")) return new String[] { "112", "117 (" + Tr.t("police", "poliție") + ")" + " · " + "144 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "118 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("li")) return new String[] { "112", "117 (" + Tr.t("police", "poliție") + ")" + " · " + "144 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "118 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("no")) return new String[] { "112", "113 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "110 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("al")) return new String[] { "129", "127 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "128 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("rs")) return new String[] { "192", "194 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "193 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("ua")) return new String[] { "112", "102 (" + Tr.t("police", "poliție") + ")" + " · " + "103 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "101 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("ru")) return new String[] { "112", "102 (" + Tr.t("police", "poliție") + ")" + " · " + "103 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "101 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("ad")) return new String[] { "112", "110 (" + Tr.t("police", "poliție") + ")" + " · " + "116 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "118 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("sm")) return new String[] { "112", "118 (" + Tr.t("ambulance", "ambulanță") + ")" + " · " + "113 (" + Tr.t("gendarmerie", "jandarmerie") + ")" + " · " + "115 (" + Tr.t("civil police and fire service", "poliție civilă și pompieri") + ")" };
		if (cc.equals("mc")) return new String[] { "112", "18 (" + Tr.t("fire", "pompieri") + ")" };
		if (cc.equals("va")) return new String[] { "+39 06 698112", "" };
		// The EU, the countries that have taken 112, and the small states around.
		return new String[] { "112", "" };
	}

	/**
	 * v2.330 (Viorel 24.12): the numbers of a country outside the EU that has several, for the box the Call button opens:
	 * { label, number, note } (the note is "" when there is none); police, ambulance, fire, then 112 last. Null: one number
	 * only, dialled at once (the EU always: 112). Where 112 is not confirmed (Serbia, Bosnia, Albania) it keeps its place at
	 * the end with a note. Numbers as in Viorel's list, the official ones kept where the two differ (San Marino).
	 */
	public static String[][] list(String cc) {
		if (cc == null) return null;
		cc = cc.toLowerCase();
		String po = Tr.t("Police", "Poliție"), am = Tr.t("Ambulance", "Ambulanță"), fi = Tr.t("Fire brigade", "Pompieri"), eu = Tr.t("Emergency 112", "Urgențe 112");
		String unsure = Tr.t("The operation of this number is currently uncertain.", "Funcționarea acestui număr este incertă momentan.");
		if (cc.equals("al")) return new String[][] { { po, "129", "" }, { am, "127", "" }, { fi, "128", "" }, { eu, "112", unsure } };
		if (cc.equals("ba")) return new String[][] { { po, "122", "" }, { am, "124", "" }, { fi, "123", "" }, { eu, "112", unsure } };
		if (cc.equals("rs")) return new String[][] { { po, "192", "" }, { am, "194", "" }, { fi, "193", "" }, { eu, "112", unsure } };
		if (cc.equals("xk")) return new String[][] { { po, "192", "" }, { am, "194", "" }, { fi, "193", "" }, { eu, "112", "" } };
		if (cc.equals("mk")) return new String[][] { { po, "192", "" }, { am, "194", "" }, { fi, "193", "" }, { eu, "112", "" } };
		if (cc.equals("me")) return new String[][] { { po, "122", "" }, { am, "124", "" }, { fi, "123", "" }, { eu, "112", "" } };
		if (cc.equals("by")) return new String[][] { { po, "102", "" }, { am, "103", "" }, { fi, "101", "" }, { eu, "112", "" } };
		if (cc.equals("ua") || cc.equals("ru")) return new String[][] { { po, "102", "" }, { am, "103", "" }, { fi, "101", "" }, { eu, "112", "" } };
		if (cc.equals("ch") || cc.equals("li")) return new String[][] { { po, "117", "" }, { am, "144", "" }, { fi, "118", "" }, { eu, "112", "" } };
		if (cc.equals("no")) return new String[][] { { po, "112", "" }, { am, "113", "" }, { fi, "110", "" } };
		if (cc.equals("ad")) return new String[][] { { po, "110", "" }, { am, "116", "" }, { fi, "118", "" }, { eu, "112", "" } };
		if (cc.equals("sm")) return new String[][] { { Tr.t("Gendarmerie", "Jandarmerie"), "113", "" }, { Tr.t("Civil police and fire service", "Poliție civilă și pompieri"), "115", "" }, { am, "118", "" }, { eu, "112", "" } };
		if (cc.equals("mc")) return new String[][] { { po, "17", "" }, { am + " / " + fi, "18", "" }, { eu, "112", "" } };
		return null;
	}
}
