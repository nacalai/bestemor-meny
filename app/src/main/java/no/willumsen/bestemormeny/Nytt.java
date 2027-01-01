package no.willumsen.bestemormeny;

import android.content.*;
import java.time.*;
import java.util.*;
import org.json.JSONObject;

/** De små linjene på hjemskjermen: avtaler, bursdager, merkedager og tømming i dag eller i morgen. Ellers er det ingen linje. */
final class Nytt {
    String ikon, tittel, under = ""; Runnable klikk; boolean haster;
    private Nytt(String ikon, String tittel, String under, Runnable klikk) { this.ikon = ikon; this.tittel = tittel; this.under = under; this.klikk = klikk; }

    static List<Nytt> finn(Context c, LocalDate idag, JSONObject tomming, int tomDager) {
        List<Nytt> r = new ArrayList<>(); JSONObject lokalt = Lokalt.les(c); LocalTime na = LocalTime.now(Kalender.NORGE);
        for (int om = 0; om <= 1; om++) { LocalDate d = idag.plusDays(om); String naar = om == 0 ? "i dag" : "i morgen";
            for (Dager.Ting t : Dager.paa(lokalt, tomming, d)) {
                if (t.slag == Dager.SOPPEL) { if (om <= tomDager) r.add(new Nytt(t.ikon, "Tømming " + naar, Kalender.stor(t.tekst.replaceFirst("^Tømming: ", "")).split(",| og ")[0], () -> c.startActivity(new Intent(c, SoppelActivity.class)))); continue; }
                if (om == 0 && !t.tid.isEmpty()) try { if (LocalTime.parse(t.tid.replace('.', ':')).plusHours(1).isBefore(na)) continue; } catch (DateTimeException ignorert) { }
                if (om == 1 && t.slag == Dager.MERKE) continue;
                boolean merke = t.slag == Dager.MERKE, bursdag = t.slag == Dager.BURSDAG; Nytt x = new Nytt(t.ikon, t.tekst + (merke || !t.tid.isEmpty() && om == 0 ? merke ? "" : " i dag" : ""), t.tid.isEmpty() ? merke ? "" : naar : om == 0 ? "klokka " + t.tid.replaceFirst("^0", "").replaceFirst("[.]00$", "") : naar, () -> c.startActivity(new Intent(c, KalenderActivity.class).putExtra("dato", d.toString()))); x.haster = om == 0 && !merke; if (bursdag && om == 0) r.add(0, x); else r.add(x);
            } }
        for (Skjer.Ting t : SkjerActivity.lagret(c)) { LocalDate d = t.naar.toLocalDate(); if (d.isAfter(idag.plusDays(1))) break; if (!Skjer.forHenne(t) || d.equals(idag) && t.naar.toLocalTime().isBefore(na)) continue; r.add(new Nytt("🎭", t.tittel.replaceFirst(":.*", "") + (d.equals(idag) ? " i dag" : " i morgen"), SkjerActivity.klokka(t.naar), () -> c.startActivity(new Intent(c, SkjerActivity.class)))); break; }
        return r;
    }
}
