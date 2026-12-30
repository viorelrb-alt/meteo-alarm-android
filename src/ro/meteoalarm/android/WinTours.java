package ro.meteoalarm.android;

import java.util.ArrayList;
import java.util.List;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.030.06 (Viorel 30.12): the (?) of a window walks through its zones (one step = one zone = one idea). The zones are marked
 * with Tour.mark in the window's code; a step whose zone is not on the screen now is left out (UiKit.Sheet.tour). The words are
 * written to stand alone, with no "above/below": the card moves.
 */
final class WinTours {
	private WinTours() {
	}

	private static void add(List<Tour.Step> l, String title, String text, String mark) {
		l.add(new Tour.Step(title, "", text, mark, 0));
	}

	private static void save(List<Tour.Step> l, String en, String ro) {
		add(l, Tr.t("Save", "Salvează"), Tr.t(en, ro), "save");
	}

	static List<Tour.Step> irrigation() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("The same as last time", "La fel ca data trecută"), Tr.t("Repeats your last irrigation with one tap and saves it.", "Repetă ultima ta irigare dintr-o atingere și o salvează."), "same");
		add(l, Tr.t("Date", "Data"), Tr.t("The day you watered. It is today unless you change it.", "Ziua în care ai udat. Implicit e azi, dacă n-o schimbi."), "date");
		add(l, Tr.t("Amount", "Cantitatea"), Tr.t("How much you gave, in mm or m³. 1 mm on a hectare is 10 m³ of water. For m³ the app needs the parcel's area.",
				"Cât ai dat, în mm sau în m³. 1 mm pe un hectar înseamnă 10 m³ de apă. Pentru m³ aplicația are nevoie de suprafața parcelei."), "amount");
		add(l, Tr.t("Note (optional)", "Nota (poți sări)"), Tr.t("How you watered, for example “drip, 6 hours”.", "Cum ai udat, de pildă „picurare, 6 ore”."), "note");
		save(l, "The irrigation goes into the history and into the water balance.", "Irigarea intră în istoric și în bilanțul apei.");
		return l;
	}

	static List<Tour.Step> measurement() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date", "Data"), Tr.t("The day you measured.", "Ziua în care ai măsurat."), "date");
		add(l, Tr.t("Rain", "Ploaia"), Tr.t("What your own rain gauge showed, in mm.", "Ce a arătat pluviometrul tău, în mm."), "m_rain");
		add(l, Tr.t("Soil moisture", "Umiditatea solului"), Tr.t("The percent read with your own device.", "Procentul citit cu aparatul tău."), "m_soil");
		add(l, Tr.t("Temperatures", "Temperaturile"), Tr.t("The low and the high of the day, in °C.", "Minima și maxima zilei, în °C."), "m_temp");
		add(l, Tr.t("You saw", "Ai văzut"), Tr.t("Tap what you noticed: frost, hail, glaze ice or standing water.", "Atinge ce ai observat: brumă, grindină, polei sau băltire."), "m_seen");
		add(l, Tr.t("The estimate for today", "Estimarea pentru azi"), Tr.t("The rain and the low the app estimated for that day, to compare with what you measured.",
				"Ploaia și minima estimate de aplicație pentru ziua aceea, ca să le compari cu ce ai măsurat."), "m_est");
		save(l, "At least one value is needed. Yours replace the estimate of that day in the statistics.", "Trebuie cel puțin o valoare. Ale tale înlocuiesc estimarea zilei în statistici.");
		return l;
	}

	static List<Tour.Step> treatment() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date and time", "Data și ora"), Tr.t("When you sprayed. It is now unless you change it.", "Când ai stropit. Implicit e acum."), "date");
		add(l, Tr.t("Product", "Produsul"), Tr.t("The name on the bottle or the bag. Products used before show under “Used:” and you pick them with a tap.",
				"Numele de pe sticlă sau pungă. Produsele folosite înainte apar sub „Folosite:” și le alegi dintr-o atingere."), "tr_product");
		add(l, Tr.t("Active substance", "Substanța activă"), Tr.t("It is on the label. It helps keep the record of treatments.", "O găsești pe etichetă. Ajută la evidența tratamentelor."), "tr_active");
		add(l, Tr.t("Type", "Tipul"), Tr.t("Fungicide, insecticide, herbicide or foliar.", "Fungicid, insecticid, erbicid sau foliar."), "tr_type");
		add(l, Tr.t("Dose", "Doza"), Tr.t("Write the amount and pick the unit: l/ha or kg/ha.", "Scrie cantitatea și alege unitatea: l/ha sau kg/ha."), "tr_dose");
		add(l, Tr.t("Pre-harvest interval", "Timpul de pauză"), Tr.t("The days that must pass between spraying and harvest, from 0 to 365. The app remembers it and warns you.",
				"Zilele care trebuie să treacă între stropit și recoltare, de la 0 la 365. Aplicația îl ține minte și te avertizează."), "tr_phi");
		add(l, Tr.t("The weather", "Cum a fost vremea"), Tr.t("Says whether it was a good time to spray: the wind and whether it rained within 12 hours.", "Spune dacă a fost vreme bună de stropit: vântul și dacă a plouat în 12 ore."), "tr_verdict");
		save(l, "The treatment goes into the history and into the record of treatments.", "Tratamentul intră în istoric și în registrul de tratamente.");
		return l;
	}

	static List<Tour.Step> note() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date", "Data"), Tr.t("The day of the note.", "Ziua notei."), "date");
		add(l, Tr.t("What you write", "Ce scrii"), Tr.t("Anything you saw or did that fits no other form.", "Orice ai văzut sau ai făcut și nu intră în alt formular."), "note");
		save(l, "Without text there is nothing to save.", "Fără text nu se salvează.");
		return l;
	}

	static List<Tour.Step> phase() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Estimated phase", "Faza estimată"), Tr.t("The app estimates the phase from the days since sowing. Here you see what it thinks.", "Aplicația estimează faza după zilele trecute de la semănat. Aici vezi ce crede ea."), "ph_est");
		add(l, Tr.t("Another phase?", "Altă fază?"), Tr.t("If you see something else in the field, pick the phase you saw.", "Dacă în câmp vezi altceva, alegi faza văzută de tine."), "ph_seen");
		add(l, Tr.t("Date seen", "Data observării"), Tr.t("The day you saw it.", "Ziua în care ai văzut-o."), "date");
		save(l, "The phase you saw shows with a blue dot; the next estimates start from it.", "Faza văzută apare cu un punct albastru; estimările următoare pornesc de la ea.");
		return l;
	}

	static List<Tour.Step> harvest() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Harvest date", "Data recoltării"), Tr.t("The day you harvested.", "Ziua recoltării."), "date");
		add(l, Tr.t("Yield (optional)", "Producția (poți sări)"), Tr.t("In t/ha or the total, as you write it. It goes into the comparison of seasons.", "În t/ha sau totalul, cum scrii tu. Intră în compararea sezoanelor."), "hv_yield");
		add(l, Tr.t("Moisture and losses", "Umiditatea și pierderile"), Tr.t("The grain moisture in % and the losses in kg/ha. Both optional.", "Umiditatea boabelor în % și pierderile în kg/ha. Le poți sări."), "hv_moist");
		add(l, Tr.t("Note (optional)", "Nota (poți sări)"), Tr.t("For example “crop lodged at the edge”.", "De pildă „lan culcat pe margine”."), "note");
		save(l, "The crop goes into the parcel's history and the field rests until the next crop.", "Cultura intră în istoricul parcelei, iar terenul se odihnește până la următoarea.");
		return l;
	}

	static List<Tour.Step> lost() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date of the loss", "Data pierderii"), Tr.t("The day you lost the crop.", "Ziua în care ai pierdut cultura."), "date");
		add(l, Tr.t("The reason", "Motivul"), Tr.t("Pick it from the list. It is required.", "Alegi din listă. Este obligatoriu."), "lost_why");
		add(l, Tr.t("How much was lost", "Cât s-a pierdut"), Tr.t("“All” or “Part”. For a part you write the percent (1–100) and the area.", "„Tot” sau „O parte”. La o parte scrii procentul (1–100) și suprafața."), "lost_how");
		add(l, Tr.t("Note (optional)", "Nota (poți sări)"), Tr.t("A few words about what happened.", "Câteva cuvinte despre ce s-a întâmplat."), "note");
		save(l, "The loss goes into the parcel's history.", "Pierderea intră în istoricul parcelei.");
		return l;
	}

	static List<Tour.Step> editRecord() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		add(l, Tr.t("Date", "Data"), Tr.t("Change the day of the record.", "Schimbi ziua înregistrării."), "date");
		save(l, "The record keeps its values and takes the new date.", "Înregistrarea își păstrează valorile și primește data nouă.");
		return l;
	}
}
