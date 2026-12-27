package no.willumsen.bestemormeny;

import android.content.*;
import java.time.*;
import java.util.*;
import org.json.JSONObject;

/** Det som bytter i feltet under «Ring familien». Det meste fyller seg selv: tømming, merkedager og sjakken. Avtaler og bursdager kommer med når familien har lagt dem inn. */
final class Nytt {
    String ikon, tittel, under = ""; Runnable klikk; boolean haster, lang;
    private Nytt(String ikon, String tittel, String under, Runnable klikk) { this.ikon = ikon; this.tittel = tittel; this.under = under; this.klikk = klikk; }

    static List<Nytt> finn(Context c, LocalDate idag, JSONObject tomming, int tomDager, List<String> sjakk, int sjakkNr, Runnable nesteSjakk) {
        List<Nytt> r = new ArrayList<>(); JSONObject lokalt = Lokalt.les(c); LocalTime na = LocalTime.now(Kalender.NORGE); int n = 0;
        for (int om = 0; om <= 10; om++) { LocalDate d = idag.plusDays(om);
            for (Dager.Ting t : Dager.paa(lokalt, tomming, d)) {
                if (t.slag == Dager.SOPPEL) { if (om > tomDager) continue; Nytt x = new Nytt(t.ikon, om == 0 ? "Tømming i dag" : om == 1 ? "Tømming i morgen" : "Tømming om " + om + " dager", Kalender.stor(t.tekst.replaceFirst("^Tømming: ", "")), () -> c.startActivity(new Intent(c, SoppelActivity.class))); x.haster = om <= 1; r.add(om <= 1 ? 0 : r.size(), x); continue; }
                if (om > 7 && t.slag != Dager.BURSDAG || n >= 3 || om == 0 && !t.tid.isEmpty() && LocalTime.parse(t.tid.replace('.', ':')).plusHours(1).isBefore(na)) continue; n++;
                Nytt x = new Nytt(t.ikon, t.tekst, Kalender.naar(d, idag) + (t.tid.isEmpty() ? "" : " klokka " + t.tid), () -> c.startActivity(new Intent(c, VaerActivity.class).putExtra("dato", d.toString()))); x.haster = om == 0; r.add(x);
            } }
        for (Sted.Person p : Sted.alle(c)) if (!p.gammelt) r.add(new Nytt(p.ikon, p.ikon.equals("🏠") ? p.navn + " er hjemme" : p.ikon.equals("🚗") ? p.navn + " er på farten" : p.ikon.equals("✈️") ? p.navn + " er i lufta" : p.navn + ": " + p.sted, p.ikon.equals("📍") ? p.avstand : p.sted + ", " + p.avstand.toLowerCase(Locale.ROOT), () -> c.startActivity(new Intent(c, StedActivity.class))));
        if (!sjakk.isEmpty()) { Nytt x = new Nytt("♟", sjakk.get(Math.floorMod(sjakkNr, sjakk.size())), "", nesteSjakk); x.lang = true; r.add(x); }
        return r;
    }
}
