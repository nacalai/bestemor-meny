package no.willumsen.bestemormeny;

import android.app.Activity;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Været ett sted, på én skjerm. Data og farevarsler fra Meteorologisk institutt (CC BY 4.0). */
public class VaerActivity extends Skjerm {
    private static final Locale NB = new Locale("nb", "NO");
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newSingleThreadExecutor();
    private Oppsett o; private Oppsett.Sted her; private int nr; private boolean henter; private String[] borte;
    /** Null: fikk ikke sjekket. Tom: ingen farevarsler. */
    private List<String[]> varsler; private boolean varslerSjekket;

    private static final class Tid { ZonedDateTime naar; double temp, vind, regn; int timer; String symbol = ""; }
    private static final class Dag { LocalDate dato; double maks = -99, min = 99, regn; String symbol = ""; int avstand = 99; }

    @Override protected void onCreate(Bundle b) { super.onCreate(b); o = Oppsett.les(this); nr = Math.max(0, Math.min(o.steder.size() - 1, getIntent().getIntExtra("sted", 0))); her = o.steder.get(nr); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); hent(); tegn(); if (nr == 0 && o.steder.size() > 1) bak.execute(() -> { String[] v = naa(this, 1); hoved.post(() -> { borte = v; if (!isDestroyed()) tegn(); }); }); }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }

    private static File fil(android.content.Context c, int nr) { return new File(c.getCacheDir(), nr == 0 ? "vaer.json" : "vaer" + nr + ".json"); }
    private File fil() { return fil(this, nr); }
    private String sted() { return String.format(Locale.ROOT, "?lat=%.4f&lon=%.4f", her.lat, her.lon); }
    /** Kort om været nå, til «I dag»: tegn, grader og beskrivelse. Null hvis vi ikke har ferskt varsel. Kalles utenfor hovedtråden. */
    static String[] naa(android.content.Context c) { return naa(c, 0); }
    static String[] naa(android.content.Context c, int nr) {
        List<Oppsett.Sted> alle = Oppsett.les(c).steder; if (nr >= alle.size()) return null; File f = fil(c, nr); Oppsett.Sted o = alle.get(nr);
        if (System.currentTimeMillis() - f.lastModified() > 30 * 60_000L) try {
            String t = last("https://api.met.no/weatherapi/locationforecast/2.0/compact" + String.format(Locale.ROOT, "?lat=%.4f&lon=%.4f", o.lat, o.lon));
            if (!tider(t).isEmpty()) Files.write(f.toPath(), t.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { android.util.Log.w("Meny", "Været svarte ikke: " + e.getMessage()); }
        if (System.currentTimeMillis() - f.lastModified() > 12 * 3600_000L) return null;
        try {
            Tid n = null; ZonedDateTime na = ZonedDateTime.now(ZoneId.of("Europe/Oslo"));
            for (Tid t : tider(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8))) if (n == null || !t.naar.isAfter(na.plusMinutes(5))) n = t;
            return n == null ? null : new String[]{ikon(n.symbol), grader(n.temp), beskriv(n.symbol) + ", " + vind(n.vind).toLowerCase(NB)};
        } catch (IOException | JSONException e) { return null; }
    }
    private static String last(String adr) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(adr).openConnection();
        h.setConnectTimeout(12_000); h.setReadTimeout(15_000);
        h.setRequestProperty("User-Agent", "BestemorsMeny/1.0 https://github.com/nacalai/bestemor-meny");
        try {
            int kode = h.getResponseCode();
            if (kode != 200 && kode != 203) throw new IOException("MET svarte " + kode);
            try (InputStream i = h.getInputStream()) { return new String(Oppsett.les(i, 2_000_000), StandardCharsets.UTF_8); }
        } finally { h.disconnect(); }
    }
    private void hent() {
        boolean ferskt = System.currentTimeMillis() - fil().lastModified() < 30 * 60_000L;
        if (henter || (ferskt && varslerSjekket)) return;
        henter = true;
        bak.execute(() -> {
            if (!ferskt) try {
                String t = last("https://api.met.no/weatherapi/locationforecast/2.0/compact" + sted());
                if (tider(t).isEmpty()) throw new JSONException("tomt varsel");
                Files.write(fil().toPath(), t.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) { android.util.Log.w("Meny", "Været svarte ikke: " + e.getMessage()); }
            List<String[]> v = null;
            try {
                JSONArray a = new JSONObject(last("https://api.met.no/weatherapi/metalerts/2.0/current.json" + sted())).getJSONArray("features");
                v = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) {
                    JSONObject p = a.getJSONObject(i).getJSONObject("properties");
                    v.add(new String[]{p.optString("riskMatrixColor", "Yellow"), p.optString("eventAwarenessName", "Farevarsel")});
                }
            } catch (Exception e) { v = null; }
            final List<String[]> ferdig = v;
            hoved.post(() -> { if (isDestroyed()) return; henter = false; varsler = ferdig; varslerSjekket = true; tegn(); });
        });
    }

    private static List<Tid> tider(String json) throws JSONException {
        JSONArray a = new JSONObject(json).getJSONObject("properties").getJSONArray("timeseries");
        List<Tid> r = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i), d = x.getJSONObject("data"), n = d.getJSONObject("instant").getJSONObject("details");
            Tid t = new Tid();
            t.naar = ZonedDateTime.parse(x.getString("time")).withZoneSameInstant(ZoneId.of("Europe/Oslo"));
            t.temp = n.getDouble("air_temperature"); t.vind = n.optDouble("wind_speed", 0);
            JSONObject f = d.has("next_1_hours") ? d.getJSONObject("next_1_hours") : d.optJSONObject("next_6_hours");
            t.timer = d.has("next_1_hours") ? 1 : 6;
            if (f != null) { t.symbol = f.getJSONObject("summary").getString("symbol_code"); JSONObject fd = f.optJSONObject("details"); if (fd != null) t.regn = fd.optDouble("precipitation_amount", 0); }
            r.add(t);
        }
        return r;
    }

    private void tegn() {
        LinearLayout rot = kol(); int l = d(32); rot.setPadding(l, l, l, d(16));
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView navn = tekst(her.tittel, 46); navn.setPadding(d(14), 0, 0, 0);
        topp.addView(navn, new LinearLayout.LayoutParams(0, -2, 1));
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til);
        rot.addView(topp);

        List<Tid> alle = new ArrayList<>();
        try { alle = tider(new String(Files.readAllBytes(fil().toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException ignorert) { }
        ZonedDateTime na = ZonedDateTime.now(ZoneId.of("Europe/Oslo"));
        int i = -1;
        for (int k = 0; k < alle.size() && !alle.get(k).naar.isAfter(na.plusMinutes(5)); k++) i = k;
        boolean gammelt = System.currentTimeMillis() - fil().lastModified() > 12 * 3600_000L;
        if (i < 0 || gammelt) {
            TextView t = tekst(henter ? "Henter været …" : "Fikk ikke hentet været akkurat nå. Prøv igjen litt senere.", 34); t.setGravity(Gravity.CENTER);
            rot.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); setContentView(rot); MenyActivity.rent(this); return;
        }
        if (varsler != null && !varsler.isEmpty()) { LinearLayout rad = new LinearLayout(this); LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2); rp.setMargins(d(14), d(14), d(14), 0); rot.addView(rad, rp);
            for (String[] v : varsler.subList(0, Math.min(2, varsler.size()))) {
                boolean rod = v[0].equalsIgnoreCase("Red"), oransje = v[0].equalsIgnoreCase("Orange"); TextView t = tekst((rod ? "Rødt" : oransje ? "Oransje" : "Gult") + " farevarsel: " + v[1], 29); t.setMaxLines(2);
                t.setTextColor(rod ? Color.WHITE : MenyActivity.PLOMME); t.setPadding(d(24), d(10), d(24), d(11)); t.setBackground(MenyActivity.flate(this, rod ? 0xFFC62828 : oransje ? 0xFFFF9D45 : 0xFFFFDC5E, 16)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.rightMargin = d(14); rad.addView(t, p);
            } }

        Tid n = alle.get(i);
        // Været nå: stort, og uten boks rundt. Det er dette hun kommer for.
        LinearLayout stor = new LinearLayout(this); stor.setGravity(Gravity.CENTER_VERTICAL); stor.setPadding(d(14), 0, d(14), 0); boolean to = nr == 0 && borte != null;
        TextView bilde = tekst(ikon(n.symbol), 112); bilde.setIncludeFontPadding(false); stor.addView(bilde); TextView grad = tekst(grader(n.temp), 124); grad.setIncludeFontPadding(false); grad.setPadding(d(30), 0, d(34), 0); stor.addView(grad);
        double seks = 0; int timer = 0; for (int k = i; k < alle.size() && timer < 6; k++) { seks += alle.get(k).regn; timer += alle.get(k).timer; }
        LinearLayout ord = kol(); ord.addView(tekst(beskriv(n.symbol), 44)); ord.addView(dus(vind(n.vind), 29)); boolean vaat = n.regn >= .1; if (seks >= .1 && !vaat) ord.addView(dus("Det kommer litt nedbør", 29)); else if (seks < .1 && vaat) ord.addView(dus("Det gir seg snart", 29)); stor.addView(ord, new LinearLayout.LayoutParams(0, -2, 1));
        if (to) { // hvordan har de det der borte? Trykk gir hele varselet
            Oppsett.Sted s = o.steder.get(1); View strek = new View(this); strek.setBackgroundColor(0xFFE6D3C6); stor.addView(strek, new LinearLayout.LayoutParams(d(2), d(110)));
            LinearLayout b = kol(); b.setPadding(d(34), d(12), d(10), d(12)); b.addView(dus(s.navn + (s.hos.isEmpty() ? "" : ", " + s.hos), 26)); LinearLayout linje = new LinearLayout(this); linje.setGravity(Gravity.CENTER_VERTICAL); linje.setPadding(0, d(6), 0, 0); TextView e = tekst(borte[0], 46), g = tekst(borte[1], 48); e.setIncludeFontPadding(false); g.setIncludeFontPadding(false); g.setPadding(d(16), 0, d(18), 0); linje.addView(e); linje.addView(g);
            ImageView pil = new ImageView(this); pil.setImageResource(R.drawable.fram); pil.setImageTintList(android.content.res.ColorStateList.valueOf(MenyActivity.KORALL)); pil.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); linje.addView(pil); b.addView(linje); b.setContentDescription("Været i " + s.navn + ": " + borte[1] + ", " + borte[2]); b.setOnClickListener(x -> startActivity(new android.content.Intent(this, VaerActivity.class).putExtra("sted", 1))); stor.addView(b);
        }
        rot.addView(stor, new LinearLayout.LayoutParams(-1, 0, 10));

        // Resten samlet på én flate, uten bokser inni.
        LinearLayout flate = kort(); flate.setOrientation(LinearLayout.VERTICAL); flate.setPadding(d(20), d(16), d(20), d(14)); LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, 0, 20); fp.setMargins(d(12), 0, d(12), d(4)); rot.addView(flate, fp);
        LinearLayout r2 = new LinearLayout(this);
        for (int t = 3; t <= 12; t += 3) {
            ZonedDateTime maal = na.plusHours(t).withMinute(0).withSecond(0).withNano(0);
            Tid best = n; for (Tid x : alle) if (Math.abs(Duration.between(x.naar, maal).toMinutes()) < Math.abs(Duration.between(best.naar, maal).toMinutes())) best = x;
            int kl = best.naar.getHour(); boolean idag = best.naar.toLocalDate().equals(na.toLocalDate()); r2.addView(punkt((idag ? "Klokka " : kl < 6 ? "I natt, kl. " : "I morgen, kl. ") + kl, ikon(best.symbol), grader(best.temp), best.vind >= 10.8 ? vind(best.vind) : ""), new LinearLayout.LayoutParams(0, -1, 1));
        }
        flate.addView(r2, new LinearLayout.LayoutParams(-1, 0, 1)); View skille = new View(this); skille.setBackgroundColor(0xFFF0E1D5); LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, d(2)); sp.setMargins(d(14), d(10), d(14), d(12)); flate.addView(skille, sp);

        TreeMap<LocalDate, Dag> dager = new TreeMap<>();
        for (Tid x : alle) {
            LocalDate dato = x.naar.toLocalDate(); if (!dato.isAfter(na.toLocalDate())) continue;
            Dag g = dager.computeIfAbsent(dato, q -> { Dag y = new Dag(); y.dato = q; return y; });
            g.maks = Math.max(g.maks, x.temp); g.min = Math.min(g.min, x.temp); g.regn += x.regn;
            int av = Math.abs(x.naar.getHour() - 13); if (av < g.avstand && !x.symbol.isEmpty()) { g.avstand = av; g.symbol = x.symbol; }
        }
        LinearLayout r3 = new LinearLayout(this); int antall = 0;
        for (Dag g : dager.values()) {
            if (antall++ == 4) break; String fra = grader(g.min), tilG = grader(g.maks);
            r3.addView(punkt(g.dato.equals(na.toLocalDate().plusDays(1)) ? "I morgen" : stor(g.dato.format(DateTimeFormatter.ofPattern("EEEE", NB))), ikon(g.symbol), fra.equals(tilG) ? tilG : fra + " til " + tilG, g.regn >= 10 ? "Mye nedbør" : ""), new LinearLayout.LayoutParams(0, -1, 1));
        }
        flate.addView(r3, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView kilde = dus("Fra Meteorologisk institutt, klokka " + Instant.ofEpochMilli(fil().lastModified()).atZone(ZoneId.of("Europe/Oslo")).format(DateTimeFormatter.ofPattern("HH:mm"))
            + (varslerSjekket && varsler == null ? ". Fikk ikke sjekket farevarsler." : ""), 18);
        kilde.setPadding(d(14), d(4), 0, 0); rot.addView(kilde);
        setContentView(rot); MenyActivity.rent(this);
    }

    /** Ett tidspunkt eller én dag: når, tegn og grader. Merknaden kommer bare når det er noe å merke seg. */
    private View punkt(String naar, String tegn, String grader, String merk) {
        LinearLayout v = kol(); v.setGravity(Gravity.CENTER); TextView a = dus(naar, 25), c = tekst(merk, 21); a.setGravity(Gravity.CENTER); LinearLayout m = new LinearLayout(this); m.setGravity(Gravity.CENTER); TextView b = tekst(tegn, 46), g = tekst(grader, 36); b.setIncludeFontPadding(false); g.setIncludeFontPadding(false); g.setPadding(d(14), 0, 0, 0); m.addView(b); m.addView(g);
        v.addView(a, new LinearLayout.LayoutParams(-1, -2)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = d(6); v.addView(m, p); c.setTextColor(0xFFB23A28); c.setGravity(Gravity.CENTER); v.addView(c, new LinearLayout.LayoutParams(-1, d(30))); return v;
    }
    private LinearLayout kort() {
        LinearLayout v = new LinearLayout(this); v.setGravity(Gravity.CENTER_VERTICAL); v.setBackground(MenyActivity.kort(this)); v.setElevation(d(5));
        v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060); return v;
    }
    private LinearLayout kol() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setClipChildren(false); return v; }
    private TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(MenyActivity.PLOMME); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private TextView dus(String s, int st) { TextView t = tekst(s, st); t.setTextColor(0xFF6E5560); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
    private static String stor(String s) { return s.substring(0, 1).toUpperCase(NB) + s.substring(1); }
    private static String grader(double t) { long r = Math.round(t); return (r < 0 ? "−" + -r : String.valueOf(r)) + "°"; }

    static String vind(double v) {
        double[] g = {.3, 1.6, 3.4, 5.5, 8, 10.8, 13.9, 17.2, 20.8, 24.5, 28.5, 32.7};
        String[] n = {"Stille", "Flau vind", "Svak vind", "Lett bris", "Laber bris", "Frisk bris", "Liten kuling", "Stiv kuling", "Sterk kuling", "Liten storm", "Full storm", "Sterk storm", "Orkan"};
        int i = 0; while (i < g.length && v >= g[i]) i++;
        return n[i];
    }
    static String ikon(String s) {
        if (s.contains("thunder")) return "⛈️";
        if (s.contains("sleet") || s.contains("snow")) return "🌨️";
        if (s.contains("rain")) return s.contains("showers") && s.endsWith("day") ? "🌦️" : "🌧️";
        if (s.startsWith("fog")) return "🌫️";
        if (s.startsWith("cloudy") || s.isEmpty()) return "☁️";
        boolean dag = s.endsWith("day");
        if (s.startsWith("clearsky")) return dag ? "☀️" : "🌙";
        if (s.startsWith("fair")) return dag ? "🌤️" : "🌙";
        return dag ? "⛅" : "☁️";
    }
    static String beskriv(String s) {
        if (s.startsWith("clearsky")) return "Klart";
        if (s.startsWith("fair")) return "Lettskyet";
        if (s.startsWith("partlycloudy")) return "Delvis skyet";
        if (s.startsWith("cloudy")) return "Skyet";
        if (s.startsWith("fog")) return "Tåke";
        String hva = s.contains("sleet") ? "sludd" : s.contains("snow") ? "snø" : s.contains("rain") ? "regn" : "";
        if (hva.isEmpty()) return "Vær";
        String r = s.contains("showers") ? hva + "byger" : hva;
        r = s.startsWith("light") ? (s.contains("showers") ? "lette " : "lett ") + r : s.startsWith("heavy") ? (s.contains("showers") ? "kraftige " : "kraftig ") + r : r;
        return stor(r) + (s.contains("thunder") ? " og torden" : "");
    }
}
