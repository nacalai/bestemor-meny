package no.willumsen.bestemormeny;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Hvilken dag det er, været, og det som skjer de neste dagene. */
public class IDagActivity extends Side {
    private final ExecutorService bak = Executors.newSingleThreadExecutor();
    private String[] vaer; private JSONObject tomming = new JSONObject(); private LocalDate tegnet; private List<String> sjakk = new ArrayList<>(); private int sjakkNr;
    private final Runnable minutt = new Runnable() { @Override public void run() { if (!LocalDate.now(Kalender.NORGE).equals(tegnet)) tegn(); hoved.postDelayed(this, 60_000); } };

    @Override protected void onCreate(Bundle b) { super.onCreate(b); }
    @Override protected void onResume() {
        super.onResume(); hoved.postDelayed(minutt, 60_000);
        bak.execute(() -> { String[] v = VaerActivity.naa(this); hoved.post(() -> { vaer = v; tegn(); }); JSONObject t = Lokalt.tomming(this); hoved.post(() -> { tomming = t; tegn(); }); List<String> s = Sjakk.nytt(this); if (!s.isEmpty()) hoved.post(() -> { sjakk = s; tegn(); }); });
    }
    @Override protected void onPause() { hoved.removeCallbacks(minutt); super.onPause(); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }

    private static final class Ting { LocalDate dato; String tid = "", tekst, ikon; }
    private List<Ting> kommer(LocalDate idag) {
        List<Ting> r = new ArrayList<>(); JSONArray a = Lokalt.les(this).optJSONArray("avtaler"); LocalTime na = LocalTime.now(Kalender.NORGE);
        for (int i = 0; a != null && i < a.length(); i++) try {
            JSONObject x = a.getJSONObject(i); Ting t = new Ting(); t.dato = LocalDate.parse(x.getString("dato")); t.tid = x.optString("tid"); t.tekst = x.getString("tekst"); boolean aar = x.optBoolean("hvertAar");
            if (aar) { int fodt = t.dato.getYear(); t.dato = t.dato.withYear(idag.getYear()); if (t.dato.isBefore(idag)) t.dato = LocalDate.parse(x.getString("dato")).withYear(idag.getYear() + 1); int alder = t.dato.getYear() - fodt; if (alder > 0 && alder < 120 && fodt > 1900) t.tekst += " fyller " + alder + " år"; else t.tekst += " har bursdag"; }
            t.ikon = aar ? "🎂" : "📌"; if (t.dato.isBefore(idag) || t.dato.isAfter(idag.plusDays(aar ? 14 : 30))) continue;
            if (t.dato.equals(idag) && !t.tid.isEmpty() && LocalTime.parse(t.tid).plusHours(1).isBefore(na)) continue; // ferdig for i dag
            r.add(t);
        } catch (JSONException | DateTimeException ignorert) { }
        String neste = null; for (Iterator<String> k = tomming.keys(); k.hasNext(); ) { String s = k.next(); if (s.compareTo(idag.toString()) >= 0 && (neste == null || s.compareTo(neste) < 0)) neste = s; }
        if (neste != null) { Ting t = new Ting(); t.dato = LocalDate.parse(neste); t.ikon = "🗑️"; JSONArray h = tomming.optJSONArray(neste); List<String> l = new ArrayList<>(); for (int i = 0; i < h.length(); i++) l.add(h.optString(i).toLowerCase(Locale.ROOT)); t.tekst = "Søppel: " + (l.size() > 1 ? String.join(", ", l.subList(0, l.size() - 1)) + " og " + l.get(l.size() - 1) : String.join("", l)); if (!t.dato.isAfter(idag.plusDays(14))) r.add(t); }
        for (int i = 1; i <= 14; i++) { LocalDate d = idag.plusDays(i); String h = Kalender.merke(d); if (!h.isEmpty()) { Ting t = new Ting(); t.dato = d; t.tekst = h; t.ikon = Kalender.helligdag(d).isEmpty() ? "🗓️" : "🇳🇴"; r.add(t); } }
        r.sort(Comparator.comparing((Ting t) -> t.dato).thenComparing(t -> t.tid)); return r;
    }

    @Override void tegn() {
        LocalDate idag = tegnet = LocalDate.now(Kalender.NORGE); int time = LocalTime.now(Kalender.NORGE).getHour();
        LinearLayout rot = ramme(time < 5 ? "Det er natt" : time < 10 ? "God morgen!" : time < 18 ? "God dag!" : "God kveld!", null);
        LinearLayout to = new LinearLayout(this); to.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); to.setClipChildren(false);
        LinearLayout v = kort(); v.setGravity(Gravity.CENTER); v.setPadding(d(24), d(12), d(24), d(12));
        v.addView(midt(tekst(Kalender.stor(Kalender.dag(idag)), 68))); v.addView(midt(tekst(Kalender.dato(idag), 46)));
        String m = Kalender.merke(idag); if (!m.isEmpty()) { TextView t = midt(tekst(m, 32)); t.setTextColor(ROD); v.addView(t); }
        if (vaer != null) { TextView t = midt(tekst(vaer[0] + " " + vaer[1], 56)); t.setPadding(0, d(20), 0, 0); v.addView(t); v.addView(midt(dus(vaer[2], 26))); }
        v.setOnClickListener(x -> startActivity(new android.content.Intent(this, VaerActivity.class)));
        to.addView(v, staende() ? lp(-1, 0, 4, 12) : lp(0, -1, 4, 12));

        LinearLayout h = kol(); List<Ting> alle = kommer(idag); int plass = sjakk.isEmpty() ? 5 : 4;
        for (Ting t : alle.subList(0, Math.min(plass, alle.size()))) {
            LinearLayout k = kort(); k.setOrientation(LinearLayout.HORIZONTAL); k.setGravity(Gravity.CENTER_VERTICAL); k.setPadding(d(24), d(6), d(24), d(6));
            TextView i = tekst(t.ikon, 40); i.setGravity(Gravity.CENTER); k.addView(i, new LinearLayout.LayoutParams(d(66), -2));
            LinearLayout o = kol(); o.setPadding(d(14), 0, 0, 0); boolean naa = t.dato.equals(idag);
            TextView n = tekst(Kalender.naar(t.dato, idag) + (t.tid.isEmpty() ? "" : " klokka " + t.tid.replace(':', '.')), 22); n.setTextColor(naa ? ROD : DUS); o.addView(n);
            TextView s = tekst(t.tekst, t.tekst.length() > 34 ? 25 : 30); s.setMaxLines(t.tekst.length() > 34 ? 1 : 2); s.setEllipsize(android.text.TextUtils.TruncateAt.END); o.addView(s); k.addView(o, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1); p.setMargins(d(12), d(8), d(12), d(8)); h.addView(k, p);
        }
        for (int i = alle.size(); i < plass && !alle.isEmpty(); i++) h.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1));
        if (alle.isEmpty()) { TextView t = midt(dus("Ingen avtaler de neste dagene.", 32)); h.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); }
        if (!sjakk.isEmpty()) {
            LinearLayout k = kort(); k.setOrientation(LinearLayout.HORIZONTAL); k.setGravity(Gravity.CENTER_VERTICAL); k.setPadding(d(24), d(4), d(24), d(4)); TextView i = tekst("♟", 46); i.setGravity(Gravity.CENTER); k.addView(i, new LinearLayout.LayoutParams(d(66), -2));
            TextView s = tekst(sjakk.get(sjakkNr % sjakk.size()), 27); s.setPadding(d(14), 0, 0, 0); s.setGravity(Gravity.CENTER_VERTICAL); s.setMaxLines(3); s.setAutoSizeTextTypeUniformWithConfiguration(18, 27, 1, android.util.TypedValue.COMPLEX_UNIT_SP); k.addView(s, new LinearLayout.LayoutParams(0, -1, 1));
            if (sjakk.size() > 1) { TextView til = mork("En til", 24, x -> { sjakkNr++; tegn(); }); til.setPadding(d(22), d(10), d(22), d(10)); LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-2, -2); mp.leftMargin = d(12); k.addView(til, mp); }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1); p.setMargins(d(12), d(8), d(12), d(8)); h.addView(k, p);
        }
        to.addView(h, staende() ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 6));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, 0, 1); tp.topMargin = d(10); rot.addView(to, tp); vis(rot);
    }
    private TextView midt(TextView t) { t.setGravity(Gravity.CENTER); return t; }
}
