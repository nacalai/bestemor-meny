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
        if (varsler != null) for (String[] v : varsler.subList(0, Math.min(2, varsler.size()))) {
            boolean rod = v[0].equalsIgnoreCase("Red"), oransje = v[0].equalsIgnoreCase("Orange");
            TextView t = tekst("⚠️  " + (rod ? "Rødt" : oransje ? "Oransje" : "Gult") + " farevarsel: " + v[1], 30);
            t.setTextColor(rod ? Color.WHITE : MenyActivity.PLOMME); t.setPadding(d(28), d(12), d(28), d(12));
            t.setBackground(MenyActivity.flate(this, rod ? 0xFFC62828 : oransje ? 0xFFFF9D45 : 0xFFFFD43B, 28));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(d(12), d(12), d(12), 0); rot.addView(t, p);
        }

        Tid n = alle.get(i);
        LinearLayout stor = kort(); stor.setOrientation(LinearLayout.HORIZONTAL); boolean to = nr == 0 && borte != null; stor.setPadding(d(to ? 28 : 36), d(8), d(to ? 16 : 36), d(8));
        TextView bilde = tekst(ikon(n.symbol), to ? 78 : 100); bilde.setIncludeFontPadding(false); stor.addView(bilde);
        TextView grad = tekst(grader(n.temp), to ? 88 : 104); grad.setIncludeFontPadding(false); grad.setPadding(d(to ? 22 : 32), 0, d(to ? 26 : 40), 0); stor.addView(grad);
        LinearLayout ord = kol(); ord.setGravity(Gravity.CENTER_VERTICAL);
        ord.addView(tekst(to ? beskriv(n.symbol) : "Nå: " + beskriv(n.symbol).toLowerCase(NB), to ? 34 : 38));
        ord.addView(dus(vind(n.vind) + (to ? "" : ", " + Math.round(n.vind) + " meter i sekundet"), to ? 25 : 27));
        double seks = 0; int timer = 0;
        for (int k = i; k < alle.size() && timer < 6; k++) { seks += alle.get(k).regn; timer += alle.get(k).timer; }
        ord.addView(dus(seks < .1 ? "Opphold framover" : "Nedbør framover: " + mm(seks), to ? 25 : 27));
        stor.addView(ord, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout r1 = new LinearLayout(this); r1.setClipChildren(false); leggTil(r1, stor);
        if (to) { // hvordan har de det der borte? Trykk gir hele varselet
            ((LinearLayout.LayoutParams) stor.getLayoutParams()).weight = 1.45f; LinearLayout b = kort(); b.setBackground(MenyActivity.flate(this, 0xFFDDEBF7, 40)); b.setPadding(d(26), d(8), d(16), d(8)); Oppsett.Sted s = o.steder.get(1);
            TextView e = tekst(borte[0], 62); e.setIncludeFontPadding(false); b.addView(e); LinearLayout q = kol(); q.setGravity(Gravity.CENTER_VERTICAL); q.setPadding(d(22), 0, 0, 0); q.addView(tekst(s.navn + (s.hos.isEmpty() ? "" : ", " + s.hos), 28)); LinearLayout linje = new LinearLayout(this); linje.setGravity(Gravity.CENTER_VERTICAL); TextView g = tekst(borte[1], 50); g.setIncludeFontPadding(false); linje.addView(g); TextView u = dus(borte[2].split(",")[0], 25); u.setMaxLines(2); u.setPadding(d(16), 0, 0, 0); linje.addView(u, new LinearLayout.LayoutParams(0, -2, 1)); q.addView(linje);
            b.addView(q, new LinearLayout.LayoutParams(0, -1, 1)); b.setOnClickListener(x -> startActivity(new android.content.Intent(this, VaerActivity.class).putExtra("sted", 1))); leggTil(r1, b);
        }
        rot.addView(r1, new LinearLayout.LayoutParams(-1, 0, 11));

        rot.addView(skille(na.getHour() >= 21 ? "I natt" : na.getHour() >= 12 ? "I dag og i kveld" : "I dag"));
        LinearLayout r2 = new LinearLayout(this); r2.setClipChildren(false);
        for (int t = 3; t <= 12; t += 3) {
            ZonedDateTime maal = na.plusHours(t).withMinute(0).withSecond(0).withNano(0);
            Tid best = n; for (Tid x : alle) if (Math.abs(Duration.between(x.naar, maal).toMinutes()) < Math.abs(Duration.between(best.naar, maal).toMinutes())) best = x;
            leggTil(r2, liten((best.naar.toLocalDate().equals(na.toLocalDate()) || na.getHour() >= 21 ? "Klokka " : "I natt kl. ") + best.naar.getHour(), ikon(best.symbol), grader(best.temp), vind(best.vind), false));
        }
        rot.addView(r2, new LinearLayout.LayoutParams(-1, 0, 10));

        TreeMap<LocalDate, Dag> dager = new TreeMap<>();
        for (Tid x : alle) {
            LocalDate dato = x.naar.toLocalDate(); if (!dato.isAfter(na.toLocalDate())) continue;
            Dag g = dager.computeIfAbsent(dato, q -> { Dag y = new Dag(); y.dato = q; return y; });
            g.maks = Math.max(g.maks, x.temp); g.min = Math.min(g.min, x.temp); g.regn += x.regn;
            int av = Math.abs(x.naar.getHour() - 13); if (av < g.avstand && !x.symbol.isEmpty()) { g.avstand = av; g.symbol = x.symbol; }
        }
        rot.addView(skille("De neste dagene"));
        LinearLayout r3 = new LinearLayout(this); r3.setClipChildren(false); int antall = 0;
        for (Dag g : dager.values()) {
            if (antall++ == 4) break;
            String dag = g.dato.equals(na.toLocalDate().plusDays(1)) ? "I morgen" : stor(g.dato.format(DateTimeFormatter.ofPattern("EEEE", NB)));
            String fra = grader(g.min), tilG = grader(g.maks);
            leggTil(r3, liten(dag, ikon(g.symbol), fra.equals(tilG) ? tilG : fra + " til " + tilG, g.regn < .1 ? "Opphold" : "Nedbør: " + mm(g.regn), true));
        }
        rot.addView(r3, new LinearLayout.LayoutParams(-1, 0, 10));
        TextView kilde = dus("Fra Meteorologisk institutt, klokka " + Instant.ofEpochMilli(fil().lastModified()).atZone(ZoneId.of("Europe/Oslo")).format(DateTimeFormatter.ofPattern("HH:mm"))
            + (varslerSjekket && varsler == null ? ". Fikk ikke sjekket farevarsler." : ""), 18);
        kilde.setPadding(d(14), d(4), 0, 0); rot.addView(kilde);
        setContentView(rot); MenyActivity.rent(this);
    }

    private LinearLayout liten(String topp, String ikon, String midt, String bunn, boolean senere) {
        boolean hoy = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        LinearLayout v = kort(); v.setOrientation(hoy ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); v.setPadding(d(hoy ? 8 : 18), d(6), d(hoy ? 8 : 12), d(6));
        if (hoy) v.setGravity(Gravity.CENTER);
        if (senere) v.setBackground(MenyActivity.flate(this, 0xFFFFE1CF, 40)); // egen farge for dagene som kommer
        TextView i = tekst(ikon, hoy ? 60 : 48); i.setIncludeFontPadding(false); i.setPadding(0, 0, hoy ? 0 : d(14), 0); v.addView(i);
        LinearLayout h = kol(); h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(senere ? tekst(topp, 26) : dus(topp, 23)); TextView m = tekst(midt, 30); m.setMaxLines(1); m.setAutoSizeTextTypeUniformWithConfiguration(20, 32, 1, android.util.TypedValue.COMPLEX_UNIT_SP); h.addView(m, new LinearLayout.LayoutParams(-1, d(46))); h.addView(dus(bunn, 21));
        if (hoy) { for (int q = 0; q < h.getChildCount(); q++) ((TextView) h.getChildAt(q)).setGravity(Gravity.CENTER); v.addView(h, new LinearLayout.LayoutParams(-1, -2)); }
        else v.addView(h, new LinearLayout.LayoutParams(0, -1, 1));
        return v;
    }
    private TextView skille(String s) { TextView t = tekst(s, 28); t.setPadding(d(16), d(8), 0, 0); return t; }
    private LinearLayout kort() {
        LinearLayout v = new LinearLayout(this); v.setGravity(Gravity.CENTER_VERTICAL); v.setBackground(MenyActivity.kort(this)); v.setElevation(d(5));
        v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060); return v;
    }
    private void leggTil(LinearLayout r, View v) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1); p.setMargins(d(12), d(10), d(12), d(6)); r.addView(v, p); }
    private LinearLayout kol() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setClipChildren(false); return v; }
    private TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(MenyActivity.PLOMME); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private TextView dus(String s, int st) { TextView t = tekst(s, st); t.setTextColor(0xFF6E5560); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
    private static String stor(String s) { return s.substring(0, 1).toUpperCase(NB) + s.substring(1); }
    private static String grader(double t) { long r = Math.round(t); return (r < 0 ? "−" + -r : String.valueOf(r)) + "°"; }
    private static String mm(double r) { return r < 1 ? "litt" : Math.round(r) + " mm"; }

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
