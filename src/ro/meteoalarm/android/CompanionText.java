package ro.meteoalarm.android;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.031 (Viorel 30.12): the words of the companion. Nothing here is advice about farming: each text says what the
 * app shows and where its numbers come from (the code of Agro, StatsPage, CropStore). The numbers in the stage text are
 * read from Agro at the moment it is shown.
 */
final class CompanionText {
	private CompanionText() {
	}

	// work kinds (the same numbers as the "Note" sheet of Fermier 3.0)
	static final int SPRAY = 0, SOW = 1, HARVEST = 2, IRRIG = 3, MEAS = 4, OBS = 5, NOTE = 6, TREAT = 7;

	static String workName(int k) {
		switch (k) {
		case SPRAY:
			return Tr.t("Sprayed", "Stropit");
		case SOW:
			return Tr.t("Sown", "Semănat");
		case HARVEST:
			return Tr.t("Harvested", "Recoltat");
		case IRRIG:
			return Tr.t("Irrigation", "Irigare");
		case MEAS:
			return Tr.t("Measurement", "Măsurătoare");
		case OBS:
			return Tr.t("Observation", "Observație");
		case TREAT:
			return Tr.t("Treatment", "Tratament");
		default:
			return Tr.t("Note", "Notă");
		}
	}

	/** What the window opened by the companion is for and what can be changed in it. */
	static String hint(int k, boolean f3) {
		switch (k) {
		case SPRAY:
			return Tr.t("If you wrote a product before, it is ticked with its dose: check them, then Save. If not, write it in the full form.",
					"Dacă ai mai scris un produs, e bifat cu doza lui: verifică-le, apoi Salvează. Dacă nu, scrie-l în formularul complet.");
		case SOW:
			return Tr.t("Choose the crop and the sowing date. The crop and the date are saved in the parcel's history. Then Save.",
					"Alegi cultura și data semănatului. Ele se scriu în istoricul parcelei. Apoi Salvează.");
		case HARVEST:
			return f3 ? Tr.t("Check the harvest date. Moisture and losses are optional. Then Save.", "Verifică data recoltei. Umiditatea și pierderile sunt opționale. Apoi Salvează.")
					: Tr.t("Check the harvest date, then Save.", "Verifică data recoltei, apoi Salvează.");
		case IRRIG:
			return Tr.t("Write the water given, in mm, and the date. It goes into the water balance. Then Save.",
					"Scrie apa dată, în mm, și data. Intră în bilanțul apei. Apoi Salvează.");
		case MEAS:
			return Tr.t("Write what you measured: rain, soil moisture, lowest and highest temperature. The rain and the temperatures replace the model's for that day. Then Save.",
					"Scrie ce ai măsurat: ploaie, umiditatea solului, temperatura minimă și maximă. Ploaia și temperaturile înlocuiesc, pentru ziua aceea, valorile modelului. Apoi Salvează.");
		case OBS:
			return Tr.t("Choose what you saw: weeds, disease, pests or plants per m². Then Save.",
					"Alege ce ai văzut: buruieni, boală, dăunători sau plante pe m². Apoi Salvează.");
		case TREAT:
			return Tr.t("Write the product. The active substance, the dose and the pre-harvest interval are optional. Then Save.",
					"Scrie produsul. Substanța activă, doza și timpul de pauză sunt opționale. Apoi Salvează.");
		default:
			return Tr.t("Write your note and Save. It stays in the parcel's history.", "Scrie nota ta și Salvează. Rămâne în istoricul parcelei.");
		}
	}

	/** "What does it mean?": the screen shown (SCREEN, and TAB of Statistics or Today). CROP: the first crop of the parcel, or null. */
	static String what(String screen, int tab, Agro.Crop crop, boolean sown) {
		if (screen.equals("plist"))
			return Tr.t("The list of your parcels, with the crop and its stage on each. Touch a parcel to open it. + adds a parcel on the map.",
					"Lista parcelelor tale, cu cultura și faza ei pe fiecare. Atingi o parcelă ca s-o deschizi. + adaugă o parcelă pe hartă.");
		if (screen.equals("stats")) {
			switch (tab) {
			case 0:
				return Tr.t("Operational: the spray window for the next hours and what to do today. The score comes from the wind, the drying of the droplets (Delta-T, Stull 2011) and the temperature. Green is good, yellow asks for care, red is a warning.",
						"Operațional: fereastra de stropit pentru orele următoare și ce e de făcut azi. Scorul vine din vânt, uscarea picăturilor (ΔT, Stull 2011) și temperatură. Verde e bine, galben cere atenție, roșu e avertizare.");
			case 1:
				return water();
			case 2:
				return stage(crop, sown);
			default:
				return Tr.t("Risks: frost, heat, wind and the risk of %1 in 48 hours, from the hours of wet leaf forecast. These are estimates from weather models: check in the field.",
						"Riscuri: îngheț, căldură, vânt și riscul de %1 în 48 de ore, din orele de frunză umedă prevăzute. Sunt estimări din modele meteo: verifică în câmp.")
						.replace("%1", crop != null ? crop.disease().toLowerCase() : Tr.t("fungal diseases", "boli fungice"));
			}
		}
		if (screen.equals("farm3")) {
			switch (tab) {
			case 0:
				return Tr.t("Today: what there is to do today, parcel by parcel. Each line says why, for example that ripening is estimated from a date.",
						"Azi: ce e de făcut azi, pe parcele. Fiecare rând spune de ce, de exemplu că coacerea e estimată de pe o dată.");
			case 1:
				return Tr.t("Journal: every record of every parcel, newest first. The chips at the top filter them by kind.",
						"Jurnal: toate înregistrările tuturor parcelelor, cele noi primele. Butoanele de sus le filtrează după fel.");
			case 2:
				return Tr.t("Production: the expected harvest day, worked out from the growing degree days since sowing, or the date you set in Edit parcel.",
						"Producție: ziua de recoltă așteptată, calculată din gradele-zile de la semănat, sau data pusă de tine în Editare parcelă.")
						+ " " + Tr.t("“Count in the field” estimates the yield from your samples: units per m² × grains × the mass of 1000 grains, less the losses. It needs at least 5 samples.",
								"„Numără în câmp” estimează producția din probele tale: bucăți pe m² × boabe × masa a 1000 de boabe, minus pierderile. Cere cel puțin 5 probe.");
			default:
				return Tr.t("History: the seasons of the parcel, the comparison between them, all the records and the exports.",
						"Istoric: sezoanele parcelei, compararea lor, toate înregistrările și exporturile.");
			}
		}
		if (screen.equals("pedit"))
			return Tr.t("Edit parcel: name, area, split, coordinates, crop, variety and sowing date. A change of crop or sowing date is written in the parcel's history; the earlier facts stay there.",
					"Editare parcelă: nume, suprafață, împărțire, coordonate, cultură, soi și data semănatului. Schimbarea culturii sau a datei se scrie în istoricul parcelei; faptele de dinainte rămân acolo.");
		return Tr.t("Here you note what you did on the parcels and read what the app works out for them.", "Aici notezi ce ai făcut pe parcele și citești ce calculează aplicația pentru ele.");
	}

	/** The water reserve (Agro.SOIL_CAP_MM, RESERVE_DAYS, kc, soilStore). */
	static String water() {
		return Tr.t("Water and soil: the water reserve of the soil is an estimate. The app does not know your soil and takes %1 mm in the root zone. It starts half full %2 days back, adds the rain and the irrigation, and subtracts the water the crop uses (ET0 from the weather source, or the Hargreaves–Samani formula, times the crop coefficient). The rain you measure replaces the model's rain for that day.",
				"Apă și sol: rezerva de apă din sol e o estimare. Aplicația nu cunoaște solul tău și presupune %1 mm în zona rădăcinilor. Pornește de la jumătate plină, de acum %2 de zile, adaugă ploaia și irigarea și scade apa folosită de cultură (ET0 din sursa meteo, sau formula Hargreaves–Samani, înmulțită cu coeficientul culturii). Ploaia măsurată de tine înlocuiește ploaia din model pentru ziua aceea.")
				.replace("%1", String.valueOf((int) Agro.SOIL_CAP_MM)).replace("%2", String.valueOf(Agro.RESERVE_DAYS));
	}

	/** The stage of the crop (Agro.stageGdd and stageNames of its type). */
	static String stage(Agro.Crop crop, boolean sown) {
		if (crop == null || !sown)
			return Tr.t("Season: the stage of the crop is worked out from the growing degree days, the heat added up since the sowing date. Choose the crop and the sowing date in Edit parcel to see the stage.",
					"Sezon: faza culturii se calculează din gradele-zile, căldura adunată de la data semănatului. Alege cultura și data semănatului în Editare parcelă ca să vezi faza.");
		String[] n = Agro.stageNames(crop.type);
		double[] g = Agro.stageGdd(crop.type);
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < n.length && i < g.length; i++) b.append(i > 0 ? ", " : "").append(n[i].toLowerCase()).append(" ").append((int) g[i]);
		return Tr.t("Season: the stage of the crop is worked out from the growing degree days, the heat added up since the sowing date. For %1: %2 (degree days). The app shows the last stage passed. The thresholds are for the crop type, not the variety. They are estimates: check in the field.",
				"Sezon: faza culturii se calculează din gradele-zile, căldura adunată de la data semănatului. Pentru %1: %2 (grade-zile). Aplicația arată ultima fază trecută. Pragurile sunt pe tip de cultură, nu pe soi. Sunt estimări: verifică în câmp.")
				.replace("%1", Agro.typeName(crop.type).toLowerCase()).replace("%2", b.toString());
	}

	/** "Where does the number come from?" */
	static String source(String screen) {
		return Tr.t("The weather values come from Open-Meteo (models). The soil and the risks are estimates. The spray window is a score from the wind, the drying of the droplets and the temperature; the disease risk comes from the hours of wet leaf forecast. What you record (measurements, irrigation, treatments) is yours and goes into the parcel's history.",
				"Valorile meteo vin de la Open-Meteo (modele). Solul și riscurile sunt estimări. Fereastra de stropit e un scor din vânt, uscarea picăturilor și temperatură; riscul de boală vine din orele de frunză umedă prevăzute. Ce înregistrezi tu (măsurători, irigări, tratamente) e al tău și intră în istoricul parcelei.");
	}

	static String noTime() {
		return Tr.t("I do not have the time of this data.", "Nu am ora acestei date.");
	}

	static String updated(String hhmm) {
		return Tr.t("The data of this parcel were updated at %1.", "Datele acestei parcele au fost actualizate la %1.").replace("%1", hhmm);
	}
}
