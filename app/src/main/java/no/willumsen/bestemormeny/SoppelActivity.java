package no.willumsen.bestemormeny;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Når søppelet hentes, og hva som skal ut. Fra tømmekalenderen til Reno-Vest. */
public class SoppelActivity extends Side {
    private final ExecutorService bak = Executors.newSingleThreadExecutor(); private JSONObject t; 
    @Override protected void onCreate(Bundle b) { super.onCreate(b); bak.execute(() -> { JSONObject x = Lokalt.tomming(this); hoved.post(() -> { t = x; if (!isDestroyed()) tegn(); }); }); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }
    private static String ikon(String s) { return s.startsWith("Mat") ? "🍎" : s.startsWith("Papir") ? "📦" : s.startsWith("Plast") ? "🧴" : s.startsWith("Glass") ? "🫙" : "🗑️"; }
    @Override void tegn() {
        LinearLayout rot = ramme("Søppel", null); LocalDate i = LocalDate.now(Kalender.NORGE); List<String> d = new ArrayList<>();
        if (t != null) for (Iterator<String> k = t.keys(); k.hasNext(); ) { String s = k.next(); if (s.compareTo(i.toString()) >= 0) d.add(s); } Collections.sort(d);
        if (d.isEmpty()) { TextView x = tekst(t == null ? "Henter tømmedagene …" : Lokalt.les(this).optString("adresse").isEmpty() ? "Adressen er ikke lagt inn ennå." : "Fikk ikke hentet tømmedagene akkurat nå.", 38); x.setGravity(Gravity.CENTER); rot.addView(x, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); return; }
        LocalDate n = LocalDate.parse(d.get(0)); long om = java.time.temporal.ChronoUnit.DAYS.between(i, n);
        LinearLayout stor = kort(); stor.setGravity(Gravity.CENTER); stor.setPadding(d(20), d(10), d(20), d(10));
        TextView h = tekst(om == 0 ? "Tømming i dag" : om == 1 ? "Neste tømming i morgen" : "Neste tømming " + Kalender.dag(n) + " " + Kalender.dato(n) + ", om " + om + " dager", om <= 1 ? 64 : 46); h.setGravity(Gravity.CENTER); if (om <= 1) h.setTextColor(ROD); stor.addView(h);
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); r.setPadding(0, d(44), 0, 0); JSONArray a = t.optJSONArray(d.get(0));
        for (int k = 0; k < a.length(); k++) { LinearLayout v = kol(); v.setGravity(Gravity.CENTER); TextView e = tekst(ikon(a.optString(k)), 92); e.setGravity(Gravity.CENTER); v.addView(e); TextView x = tekst(a.optString(k).equals("Mat") ? "Matavfall" : a.optString(k).equals("Rest") ? "Restavfall" : a.optString(k), 34); x.setGravity(Gravity.CENTER); v.addView(x); r.addView(v, lp(d(230), -2, 0, 4)); }
        stor.addView(r); rot.addView(stor, lp(-1, 0, 1, 12));
        vis(rot);
    }
}
