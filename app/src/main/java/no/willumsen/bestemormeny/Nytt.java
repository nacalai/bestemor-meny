package no.willumsen.bestemormeny;

import android.content.*;
import java.time.*;
import java.util.*;
import org.json.JSONObject;

/** Det som bytter i feltet under «Ring familien». Det meste fyller seg selv: tømming, merkedager, sola og sjakken. Avtaler og bursdager kommer med når familien har lagt dem inn. */
final class Nytt {
    String ikon, tittel, under = ""; Runnable klikk; boolean haster, lang;
    private Nytt(String ikon, String tittel, String under, Runnable klikk) { this.ikon = ikon; this.tittel = tittel; this.under = under; this.klikk = klikk; }

    static List<Nytt> finn(Context c, LocalDate idag, JSONObject tomming, int tomDager, double bredde, List<String> sjakk, int sjakkNr, Runnable nesteSjakk) {
        List<Nytt> r = new ArrayList<>(); Runnable dager = () -> c.startActivity(new Intent(c, IDagActivity.class)); int n = 0;
        String m = Kalender.merke(idag); if (!m.isEmpty()) r.add(new Nytt(Kalender.helligdag(idag).isEmpty() ? "🗓️" : "🇳🇴", m, "I dag", dager));
        for (IDagActivity.Ting t : IDagActivity.kommer(c, idag, tomming == null ? new JSONObject() : tomming)) {
            long om = java.time.temporal.ChronoUnit.DAYS.between(idag, t.dato); boolean sop = t.ikon.startsWith("🗑"); if (om > (sop ? tomDager : t.ikon.equals("🎂") ? 10 : 7)) continue;
            if (sop) { Nytt x = new Nytt(t.ikon, om == 0 ? "Tømming i dag" : om == 1 ? "Tømming i morgen" : "Tømming om " + om + " dager", Kalender.stor(t.tekst.replaceFirst("^Søppel: ", "")), () -> c.startActivity(new Intent(c, SoppelActivity.class))); x.haster = om <= 1; r.add(om <= 1 ? 0 : r.size(), x); }
            else if (n++ < 3) { Nytt x = new Nytt(t.ikon, t.tekst, Kalender.naar(t.dato, idag) + (t.tid.isEmpty() ? "" : " klokka " + t.tid.replace(':', '.')), dager); x.haster = om == 0; r.add(x); }
        }
        Nytt s = sol(c, idag, bredde); if (s != null) r.add(s);
        if (!sjakk.isEmpty()) { Nytt x = new Nytt("♟", sjakk.get(sjakkNr % sjakk.size()), "", nesteSjakk); x.lang = true; r.add(x); }
        return r;
    }

    // --- sola
    /** Timer med sol, 0 i mørketida og 24 når den ikke går ned. */
    static double soltimer(LocalDate d, double bredde) {
        double g = 2 * Math.PI / 365.25 * (d.getDayOfYear() - .5), dekl = .006918 - .399912 * Math.cos(g) + .070257 * Math.sin(g) - .006758 * Math.cos(2 * g) + .000907 * Math.sin(2 * g) - .002697 * Math.cos(3 * g) + .00148 * Math.sin(3 * g), b = Math.toRadians(bredde);
        double x = (Math.sin(Math.toRadians(-.833)) - Math.sin(b) * Math.sin(dekl)) / (Math.cos(b) * Math.cos(dekl)); return x >= 1 ? 0 : x <= -1 ? 24 : Math.toDegrees(Math.acos(x)) * 2 / 15;
    }
    private static Nytt sol(Context c, LocalDate i, double bredde) {
        double t = soltimer(i, bredde); Runnable v = () -> c.startActivity(new Intent(c, VaerActivity.class));
        if (t == 0 || t == 24) { int n = 1; while (n < 200 && soltimer(i.plusDays(n), bredde) == t) n++; if (n >= 200) return null; String om = n == 1 ? "i morgen" : "om " + n + " dager"; return t == 0 ? new Nytt("🌅", "Sola er tilbake " + om, "Da er mørketida over", v) : new Nytt("☀️", "Midnattssol", "Sola går ikke ned før " + om, v); }
        for (int n = 1; n <= 21; n++) { double x = soltimer(i.plusDays(n), bredde); if (x == 24) return new Nytt("☀️", "Midnattssol " + (n == 1 ? "i morgen" : "om " + n + " dager"), "Snart går ikke sola ned", v); }
        int uke = (int) Math.round((soltimer(i.plusDays(7), bredde) - t) * 60); if (uke < 20) return null; // bare når det går mot lysere tider
        return new Nytt("🌤️", "Det blir lysere", "Om en uke er dagen " + uke + " minutter lengre", v);
    }
}
