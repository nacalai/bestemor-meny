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

/**
 * Været: i dag stort med én setning, tre deler av dagen og tre dager framover. Hun trykker på en dag for å se den time for time.
 * Data og farevarsler fra Meteorologisk institutt (CC BY 4.0).
 */
public class VaerActivity extends Skjerm {
    private static final Locale NB = new Locale("nb", "NO");
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newSingleThreadExecutor();
    private Oppsett o; private Oppsett.Sted her; private int nr; private boolean henter; private String[] borte; private LocalDate valgt;
    /** Null: fikk ikke sjekket. Tom: ingen farevarsler. */
    private List<String[]> varsler; private boolean varslerSjekket;

    private static final class Tid { ZonedDateTime naar; double temp, vind, regn; int timer; String symbol = ""; }

    @Override protected void onCreate(Bundle b) { super.onCreate(b); o = Oppsett.les(this); nr = Math.max(0, Math.min(o.steder.size() - 1, getIntent().getIntExtra("sted", 0))); her = o.steder.get(nr); String v = b != null ? b.getString("dato") : getIntent().getStringExtra("dato"); if (v != null) try { valgt = LocalDate.parse(v); } catch (DateTimeException ignorert) { } }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); if (valgt != null) b.putString("dato", valgt.toString()); }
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
        List<Oppsett.Sted> alle = Oppsett.les(c).steder; return nr >= alle.size() ? null : naa(fil(c, nr), alle.get(nr).lat, alle.get(nr).lon);
    }
    /** Været der en i familien er. Flytter de seg, hentes det på nytt. */
    static String[] ved(android.content.Context c, String id, double lat, double lon) { String p = "vaer-" + id + "-"; File f = new File(c.getCacheDir(), p + String.format(Locale.ROOT, "%.1f_%.1f", lat, lon) + ".json"); File[] g = c.getCacheDir().listFiles((d, n) -> n.startsWith(p) && !n.equals(f.getName())); if (g != null) for (File x : g) x.delete(); return naa(f, lat, lon); }
    private static String[] naa(File f, double lat, double lon) {
        if (System.currentTimeMillis() - f.lastModified() > 30 * 60_000L) try {
            String t = last("https://api.met.no/weatherapi/locationforecast/2.0/compact" + String.format(Locale.ROOT, "?lat=%.4f&lon=%.4f", lat, lon));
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

    /** Null er forsiden. Ellers dagen hun har trykket på, time for time. */
    private void tegn() {
        ZonedDateTime na = ZonedDateTime.now(Kalender.NORGE); List<Tid> alle = new ArrayList<>(); try { alle = tider(new String(Files.readAllBytes(fil().toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException ignorert) { }
        int i = -1; for (int k = 0; k < alle.size() && !alle.get(k).naar.isAfter(na.plusMinutes(5)); k++) i = k; boolean vaer = i >= 0 && System.currentTimeMillis() - fil().lastModified() <= 12 * 3600_000L; if (vaer) alle = new ArrayList<>(alle.subList(i, alle.size()));
        boolean st = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT, hjemme = nr == 0; LocalDate idag = na.toLocalDate(); if (valgt != null && valgt.isBefore(idag)) valgt = null;
        LinearLayout rot = kol(); int l = d(26); rot.setPadding(l, d(26), l, d(12)); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(d(18), 0, d(10), d(6));
        String o1 = valgt == null ? her.tittel : (valgt.equals(idag) ? "I dag, " + Kalender.dag(valgt) : valgt.equals(idag.plusDays(1)) ? "I morgen, " + Kalender.dag(valgt) : stor(Kalender.dag(valgt))) + " " + Kalender.dato(valgt);
        TextView navn = tekst(o1, 44); navn.setMaxLines(1); navn.setAutoSizeTextTypeUniformWithConfiguration(28, 44, 1, android.util.TypedValue.COMPLEX_UNIT_SP); navn.setGravity(Gravity.CENTER_VERTICAL); topp.addView(navn, new LinearLayout.LayoutParams(0, d(84), 1));
        if (hjemme && valgt == null && borte != null) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(80)); p.rightMargin = d(20); topp.addView(oslo(), p); }
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> onBackPressed()); topp.addView(til, new LinearLayout.LayoutParams(-2, d(80))); rot.addView(topp);
        if (!vaer) { TextView t = dus(henter ? "Henter været …" : "Fikk ikke hentet været akkurat nå.", 34); t.setGravity(Gravity.CENTER); rot.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); }
        else if (valgt != null) rot.addView(timer(alle, na), mp(-1, 0, 1)); else forside(rot, alle, na, st);
        TextView kilde = dus(vaer ? "Fra Meteorologisk institutt, klokka " + Instant.ofEpochMilli(fil().lastModified()).atZone(Kalender.NORGE).format(DateTimeFormatter.ofPattern("HH.mm")) + (varslerSjekket && varsler == null ? ". Fikk ikke sjekket farevarsler." : "") : " ", 17); kilde.setPadding(d(18), d(2), 0, 0); rot.addView(kilde);
        setContentView(rot); MenyActivity.rent(this);
    }
    private LinearLayout.LayoutParams mp(int b, int h, float v) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(b, h, v); p.setMargins(d(10), d(10), d(10), d(10)); return p; }
    private void velg(LocalDate d) { valgt = d; hoved.post(this::tegn); }
    @Override public void onBackPressed() { if (valgt != null) velg(null); else super.onBackPressed(); }

    private void forside(LinearLayout rot, List<Tid> alle, ZonedDateTime na, boolean st) {
        Tid n = alle.get(0); LocalDate idag = na.toLocalDate(); LinearLayout k = kort(), v = kol(), h = new LinearLayout(this); k.setOrientation(st ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); k.setPadding(d(44), d(20), d(30), d(20)); v.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout dagen = new LinearLayout(this); dagen.setGravity(Gravity.CENTER_VERTICAL); TextView merke = tekst("I dag", 30), dato = tekst(stor(Kalender.dag(idag)) + " " + Kalender.dato(idag), 32); merke.setTextColor(Color.WHITE); merke.setBackground(MenyActivity.flate(this, MenyActivity.KORALL, 16)); merke.setClickable(false); merke.setPadding(d(20), d(4), d(20), d(6)); dato.setMaxLines(1); dato.setPadding(d(16), 0, 0, 0); dagen.addView(merke); dagen.addView(dato); v.addView(dagen);
        LinearLayout stor = new LinearLayout(this); stor.setGravity(Gravity.CENTER_VERTICAL); TextView i = tekst(ikon(n.symbol), 118), g = tekst(grader(n.temp), 124); i.setIncludeFontPadding(false); g.setIncludeFontPadding(false); g.setPadding(d(28), 0, 0, 0); stor.addView(i); stor.addView(g); v.addView(stor);
        TextView s = tekst(setning(alle, na), 36); s.setPadding(d(4), d(10), d(10), 0); s.setLineSpacing(0, .98f); v.addView(s);
        Set<String> sett = new HashSet<>(); if (varsler != null) for (String[] x : varsler) if (sett.add(x[1]) && sett.size() <= 2) { boolean rod = x[0].equalsIgnoreCase("Red"), oransje = x[0].equalsIgnoreCase("Orange"); TextView m = tekst("⚠️  Farevarsel: " + x[1].toLowerCase(NB), 27); m.setTextColor(rod ? Color.WHITE : MenyActivity.PLOMME); m.setMaxLines(2); m.setPadding(d(20), d(12), d(24), d(13)); m.setBackground(MenyActivity.flate(this, rod ? 0xFFC62828 : oransje ? 0xFFFF9D45 : 0xFFFFDC5E, 18)); m.setClickable(false); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.topMargin = d(sett.size() == 1 ? 16 : 8); v.addView(m, p); }
        k.addView(v, st ? new LinearLayout.LayoutParams(-1, 0, 6) : new LinearLayout.LayoutParams(0, -1, 47)); View strek = new View(this); strek.setBackgroundColor(0xFFF1DFD2); LinearLayout.LayoutParams sp = st ? new LinearLayout.LayoutParams(-1, d(3)) : new LinearLayout.LayoutParams(d(3), -1); sp.setMargins(st ? 0 : d(10), st ? d(10) : d(14), st ? 0 : d(10), st ? d(10) : d(14)); k.addView(strek, sp);
        h.setGravity(Gravity.CENTER); Object[][] deler = {{"Formiddag", 0, 10}, {"Ettermiddag", 0, 15}, {"Kveld", 0, 20}, {"I natt", 1, 2}, {"I morgen tidlig", 1, 8}, {"I morgen", 1, 13}}; int antall = 0; ZonedDateTime start = idag.atStartOfDay(Kalender.NORGE);
        for (Object[] x : deler) { ZonedDateTime m = start.plusDays((int) x[1]).withHour((int) x[2]); if (antall == 3 || Duration.between(na, m).toMinutes() < 20 || na.getHour() < 5 && x[0].equals("I natt")) continue; Tid t = naer(alle, m, 200); if (t == null || t.symbol.isEmpty()) continue; h.addView(punkt((String) x[0], t, 28, 72, 46), new LinearLayout.LayoutParams(0, -2, 1)); antall++; }
        k.addView(h, st ? new LinearLayout.LayoutParams(-1, 0, 4) : new LinearLayout.LayoutParams(0, -1, 53)); k.setOnClickListener(x -> velg(idag)); k.setContentDescription("I dag: " + s.getText() + ", " + grader(n.temp) + ". Trykk for å se time for time"); rot.addView(k, mp(-1, 0, 1));

        LinearLayout ned = new LinearLayout(this); ned.setClipChildren(false); ned.setOrientation(st ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        for (int q = 1; q <= 3; q++) { LocalDate d = idag.plusDays(q); double maks = -99; for (Tid t : alle) if (t.naar.toLocalDate().equals(d)) maks = Math.max(maks, t.temp); Tid t = naer(alle, d.atTime(13, 0).atZone(Kalender.NORGE), 240); if (t == null || maks < -90) continue;
            LinearLayout x = kort(), nar = kol(); x.setGravity(Gravity.CENTER); TextView a = tekst(q == 1 ? "I morgen" : stor(Kalender.dag(d)), 32), u = dus((q == 1 ? Kalender.dag(d) + " " : "") + Kalender.dato(d), 23), b = tekst(ikon(t.symbol), 46), c = tekst(grader(maks), 37); b.setPadding(d(18), 0, d(16), 0); b.setIncludeFontPadding(false); for (TextView z : new TextView[]{a, u}) { z.setIncludeFontPadding(false); z.setMaxLines(1); nar.addView(z); } x.addView(nar); x.addView(b); x.addView(c); x.setContentDescription(a.getText() + " " + u.getText() + ": " + beskriv(t.symbol).toLowerCase(NB) + ", " + c.getText()); x.setOnClickListener(y -> velg(d)); ned.addView(x, st ? mp(-1, d(100), 0) : mp(0, -1, 1)); }
        rot.addView(ned, new LinearLayout.LayoutParams(-1, st ? -2 : d(150)));
    }
    /** Hvordan det er i Oslo: lite, men lett å lese. */
    private View oslo() {
        Oppsett.Sted x = o.steder.get(1); LinearLayout v = kort(); v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER); v.setPadding(d(24), 0, d(24), 0); v.setBackground(MenyActivity.flate(this, Color.WHITE, 20));
        TextView a = dus(x.navn, 30), b = tekst(borte[0] + " " + borte[1], 38); b.setPadding(d(16), 0, 0, 0); for (TextView t : new TextView[]{a, b}) { t.setIncludeFontPadding(false); t.setMaxLines(1); v.addView(t); }
        v.setContentDescription("Været i " + x.navn + ": " + borte[1]); v.setOnClickListener(q -> startActivity(new android.content.Intent(this, VaerActivity.class).putExtra("sted", 1))); return v;
    }

    private static String nedbor(String s) { return s.contains("thunder") ? "torden" : s.contains("sleet") ? "sludd" : s.contains("snow") ? "snø" : s.contains("rain") ? "regn" : ""; }
    /** Én setning om resten av dagen: hva som kommer, når det begynner eller slutter, og om det blåser. */
    private static String setning(List<Tid> alle, ZonedDateTime na) {
        List<Tid> l = new ArrayList<>(); boolean seint = na.getHour() >= 21; ZonedDateTime slutt = seint ? na.toLocalDate().plusDays(1).atTime(8, 0).atZone(Kalender.NORGE) : na.toLocalDate().atTime(23, 30).atZone(Kalender.NORGE); for (Tid t : alle) if (!t.naar.isAfter(slutt)) l.add(t); if (l.isEmpty()) l.add(alle.get(0));
        String tid = seint ? "i natt" : na.getHour() >= 17 ? "i kveld" : na.getHour() < 10 ? "hele dagen" : "resten av dagen"; int vate = 0, forst = -1, torr = -1; double vind = 0; Map<String, Integer> hva = new LinkedHashMap<>();
        for (int i = 0; i < l.size(); i++) { Tid t = l.get(i); vind = Math.max(vind, t.vind); String x = nedbor(t.symbol); if (!x.isEmpty()) { vate++; if (forst < 0) forst = i; hva.merge(x, 1, Integer::sum); torr = -1; } else if (vate > 0 && torr < 0) torr = i; }
        String v = "", mest = ""; int m = 0; for (Map.Entry<String, Integer> e : hva.entrySet()) if (e.getValue() > m) { m = e.getValue(); mest = e.getKey(); } boolean ogsaa = hva.containsKey("snø") && hva.containsKey("regn"); if (ogsaa) mest = "regn og snø";
        if (vate == 0) { String b = beskriv(l.get(l.size() / 2).symbol); v = b + (b.equals("Klart") || b.equals("Lettskyet") ? " " + tid : ", men tørt " + tid); }
        else if (forst > 0 && l.get(forst).timer == 1) v = "Tørt nå, men " + mest + " fra klokka " + l.get(forst).naar.getHour();
        else if (vate >= l.size() * .75) v = stor(mest) + " " + tid;
        else if (torr > 0 && l.size() - torr >= 2 && l.get(torr).timer == 1 && !seint) v = stor(mest) + " fram til klokka " + l.get(torr).naar.getHour();
        else v = "Litt " + mest + " av og til " + tid;
        return v + (vind >= 17.2 ? ", og veldig mye vind" : vind >= 10.8 ? ", og mye vind" : "");
    }

    private View timer(List<Tid> alle, ZonedDateTime na) {
        LinearLayout k = kort(); k.setClickable(false); k.setBackground(MenyActivity.flate(this, Color.WHITE, 40)); k.setClickable(false); k.setGravity(Gravity.CENTER); k.setPadding(d(16), d(10), d(16), d(10)); boolean idag = valgt.equals(na.toLocalDate()), hoyt = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT; int plass = hoyt ? 4 : 6; List<View> r = new ArrayList<>(); ZonedDateTime start = valgt.atStartOfDay(Kalender.NORGE);
        if (idag) { r.add(punkt("Nå", alle.get(0), 28, 76, 50)); for (int t = na.getHour() / 3 * 3 + 3; r.size() < plass; t += 3) { ZonedDateTime m = start.plusHours(t); if (Duration.between(na, m).toMinutes() < 40) continue; Tid x = naer(alle, m, 60); if (x == null || t > 33) break; r.add(punkt("Klokka " + m.getHour(), x, 28, 76, 50)); } }
        else for (int t : hoyt ? new int[]{8, 12, 16, 20} : new int[]{6, 9, 12, 15, 18, 21}) { Tid x = naer(alle, start.withHour(t), 30); if (x == null || x.timer != 1) { r.clear(); break; } r.add(punkt("Klokka " + t, x, 28, 76, 50)); }
        if (r.isEmpty()) { String[] navn = {"Natt", "Formiddag", "Ettermiddag", "Kveld"}; int[] kl = {2, 8, 14, 20}; for (int q = 0; q < 4; q++) { Tid x = naer(alle, start.withHour(kl[q]), 150); if (x != null && !x.symbol.isEmpty()) r.add(punkt(navn[q], x, 30, 84, 54)); } }
        for (View v : r) k.addView(v, new LinearLayout.LayoutParams(0, -2, 1)); if (r.isEmpty()) k.addView(dus("Varselet rekker ikke så langt ennå.", 30)); return k;
    }
    private static Tid naer(List<Tid> alle, ZonedDateTime m, long minutter) { Tid best = null; long b = minutter + 1; for (Tid x : alle) { long a = Math.abs(Duration.between(x.naar, m).toMinutes()); if (a < b) { b = a; best = x; } } return best; }
    /** Ett tidspunkt: når, tegn og grader. Merknaden kommer bare når det er noe å merke seg. */
    private View punkt(String naar, Tid x, int st, int sy, int gr) {
        LinearLayout v = kol(); v.setGravity(Gravity.CENTER); boolean mye = x.regn >= (x.timer == 1 ? 2 : 10); String merk = x.vind >= 17.2 ? "Sterk vind" : x.vind >= 10.8 ? "Mye vind" : mye ? x.symbol.contains("snow") ? "Mye snø" : "Mye regn" : "";
        TextView a = dus(naar, st), b = tekst(ikon(x.symbol), sy), g = tekst(grader(x.temp), gr), c = tekst(merk, 24); for (TextView t : new TextView[]{a, b, g, c}) { t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false); t.setMaxLines(1); } a.setAutoSizeTextTypeUniformWithConfiguration(18, st, 1, android.util.TypedValue.COMPLEX_UNIT_SP); b.setPadding(0, d(14), 0, d(12)); c.setTextColor(0xFFA63A2E); v.addView(a, new LinearLayout.LayoutParams(-1, d(st + 12))); v.addView(b); v.addView(g); v.addView(c, new LinearLayout.LayoutParams(-1, d(42))); return v;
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
