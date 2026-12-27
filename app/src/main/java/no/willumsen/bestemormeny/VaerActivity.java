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
 * Vær og dager: dagene bortover med dato, vær og det som skjer, og været gjennom den valgte dagen under. I dag er valgt når siden åpnes.
 * For andre steder enn hjemme vises bare været. Data og farevarsler fra Meteorologisk institutt (CC BY 4.0).
 */
public class VaerActivity extends Skjerm {
    private static final Locale NB = new Locale("nb", "NO");
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newSingleThreadExecutor();
    private Oppsett o; private Oppsett.Sted her; private int nr; private boolean henter; private String[] borte; private LocalDate valgt; private JSONObject tomming = new JSONObject(); private int rullet; private boolean flyttet;
    /** Null: fikk ikke sjekket. Tom: ingen farevarsler. */
    private List<String[]> varsler; private boolean varslerSjekket;

    private static final class Tid { ZonedDateTime naar; double temp, vind, regn; int timer; String symbol = ""; }
    private static final class Dag { LocalDate dato; double maks = -99, min = 99; String symbol = ""; int avstand = 99, antall; }

    @Override protected void onCreate(Bundle b) { super.onCreate(b); o = Oppsett.les(this); nr = Math.max(0, Math.min(o.steder.size() - 1, getIntent().getIntExtra("sted", 0))); her = o.steder.get(nr); String v = b != null ? b.getString("dato") : getIntent().getStringExtra("dato"); if (v != null) try { valgt = LocalDate.parse(v); } catch (DateTimeException ignorert) { } }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); if (valgt != null) b.putString("dato", valgt.toString()); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); hent(); tegn(); if (nr == 0) bak.execute(() -> { JSONObject x = Lokalt.tomming(this); hoved.post(() -> { tomming = x; if (!isDestroyed() && x.length() > 0) tegn(); }); }); if (nr == 0 && o.steder.size() > 1) bak.execute(() -> { String[] v = naa(this, 1); hoved.post(() -> { borte = v; if (!isDestroyed()) tegn(); }); }); }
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

    private void tegn() {
        ZonedDateTime na = ZonedDateTime.now(Kalender.NORGE); LocalDate idag = na.toLocalDate(); boolean hjemme = nr == 0, hoyt = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        LinearLayout rot = kol(); int l = d(32); rot.setPadding(0, d(28), 0, d(10)); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(l, 0, l, 0);
        TextView navn = tekst(hjemme ? "Vær og dager" : her.tittel, 44); navn.setMaxLines(1); navn.setAutoSizeTextTypeUniformWithConfiguration(26, 44, 1, android.util.TypedValue.COMPLEX_UNIT_SP); navn.setGravity(Gravity.CENTER_VERTICAL); topp.addView(navn, new LinearLayout.LayoutParams(0, d(78), 1));
        if (hjemme && borte != null && !hoyt) { LinearLayout b = kort(); b.setPadding(d(22), 0, d(22), 0); TextView s = dus(o.steder.get(1).navn, 26), g = tekst(borte[0] + " " + borte[1], 34); s.setPadding(0, 0, d(12), 0); b.addView(s); b.addView(g); b.setContentDescription("Været i " + o.steder.get(1).navn + ": " + borte[1]); b.setOnClickListener(x -> startActivity(new android.content.Intent(this, VaerActivity.class).putExtra("sted", 1))); topp.addView(b, tp()); }
        if (hjemme) { LinearLayout k = kort(); k.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 20)); k.setPadding(d(24), 0, d(26), 0); TextView i = tekst("🗓️", 32), s = tekst("Kalender", 32); s.setTextColor(Color.WHITE); s.setPadding(d(14), 0, 0, 0); k.addView(i); k.addView(s); k.setOnClickListener(x -> startActivity(new android.content.Intent(this, KalenderActivity.class))); topp.addView(k, tp()); }
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til); rot.addView(topp);

        List<Tid> alle = new ArrayList<>(); try { alle = tider(new String(Files.readAllBytes(fil().toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException ignorert) { }
        int i = -1; for (int k = 0; k < alle.size() && !alle.get(k).naar.isAfter(na.plusMinutes(5)); k++) i = k;
        boolean vaer = i >= 0 && System.currentTimeMillis() - fil().lastModified() <= 12 * 3600_000L; // uten vær står dagene der likevel
        TreeMap<LocalDate, Dag> dager = new TreeMap<>(); Tid n = vaer ? alle.get(i) : null;
        if (vaer) for (Tid x : alle.subList(i, alle.size())) { LocalDate dato = x.naar.toLocalDate(); Dag g = dager.computeIfAbsent(dato, q -> { Dag y = new Dag(); y.dato = q; return y; }); g.antall++; g.maks = Math.max(g.maks, x.temp); g.min = Math.min(g.min, x.temp); int av = Math.abs(x.naar.getHour() - 13); if (av < g.avstand && !x.symbol.isEmpty()) { g.avstand = av; g.symbol = x.symbol; } }
        int antall = hjemme ? 10 : 7; if (valgt == null || valgt.isBefore(idag) || !valgt.isBefore(idag.plusDays(antall))) valgt = idag; JSONObject lokalt = hjemme ? Lokalt.les(this) : new JSONObject();

        // Dagene bortover. Fem får plass, og hun drar for flere.
        HorizontalScrollView rull = new HorizontalScrollView(this); rull.setHorizontalScrollBarEnabled(false); rull.setOverScrollMode(View.OVER_SCROLL_NEVER); rull.setClipToPadding(false); LinearLayout rekke = new LinearLayout(this); rekke.setPadding(l, d(16), l - d(16), 0); rekke.setClipChildren(false); rekke.setClipToPadding(false); rull.addView(rekke); int bredde = d(230);
        for (int k = 0; k < antall; k++) { LocalDate dato = idag.plusDays(k); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(bredde, -1); p.rightMargin = d(16); rekke.addView(dag(dato, dato.equals(idag), dager.get(dato), k == 0 ? n : null, hjemme ? Dager.paa(lokalt, tomming, dato) : new ArrayList<>(), hjemme), p); }
        rull.setOnScrollChangeListener((v, x, y, a, b) -> rullet = x); rot.addView(rull, new LinearLayout.LayoutParams(-1, d(hjemme ? 372 : 268))); int vi = (int) java.time.temporal.ChronoUnit.DAYS.between(idag, valgt);
        rull.post(() -> { if (!flyttet) { flyttet = true; if (vi > 4) rullet = (vi - 2) * (bredde + d(16)); } rull.scrollTo(rullet, 0); });

        // Den valgte dagen
        LinearLayout f = kol(); f.setBackground(MenyActivity.kort(this)); f.setElevation(d(5)); f.setOutlineSpotShadowColor(0x66B08060); f.setOutlineAmbientShadowColor(0x44B08060); f.setPadding(d(28), d(14), d(28), d(12)); LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, 0, 1); fp.setMargins(l, 0, l, 0); rot.addView(f, fp);
        boolean erIdag = valgt.equals(idag); Dag g = dager.get(valgt); String dagnavn = erIdag ? "I dag" : stor(Kalender.dag(valgt)) + " " + Kalender.dato(valgt); LinearLayout linje = new LinearLayout(this); linje.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = tekst(dagnavn + (!vaer || g == null ? "" : erIdag ? ": " + beskriv(n.symbol).toLowerCase(NB) + ", " + vind(n.vind).toLowerCase(NB) : ": " + beskriv(g.symbol).toLowerCase(NB)), 32); t.setMaxLines(1); t.setEllipsize(android.text.TextUtils.TruncateAt.END); linje.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); int merker = 0;
        if (erIdag && varsler != null) for (String[] v : varsler.subList(0, Math.min(2, varsler.size()))) { boolean rod = v[0].equalsIgnoreCase("Red"), oransje = v[0].equalsIgnoreCase("Orange"); linje.addView(merke((rod ? "Rødt" : oransje ? "Oransje" : "Gult") + " farevarsel: " + v[1], rod ? 0xFFC62828 : oransje ? 0xFFFF9D45 : 0xFFFFDC5E, rod ? Color.WHITE : MenyActivity.PLOMME)); merker++; }
        if (hjemme) for (Dager.Ting x : Dager.paa(lokalt, tomming, valgt)) if (merker++ < 2) linje.addView(merke(x.ikon + "  " + x.tekst + (x.tid.isEmpty() ? "" : " kl. " + x.tid), 0xFFFFE9DC, MenyActivity.PLOMME)); f.addView(linje, new LinearLayout.LayoutParams(-1, d(52)));
        List<View> tider = vaer && g != null ? gjennom(alle, n, na, erIdag, hoyt ? 5 : 8) : new ArrayList<>(); LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); for (View v : tider) r.addView(v, new LinearLayout.LayoutParams(0, -1, 1));
        if (tider.isEmpty()) { TextView s = dus(henter ? "Henter været …" : !vaer ? "Fikk ikke hentet været akkurat nå." : "Værvarselet rekker ikke så langt ennå.", 28); s.setGravity(Gravity.CENTER); r.addView(s); }
        f.addView(r, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView kilde = dus(vaer ? "Været er fra Meteorologisk institutt, klokka " + Instant.ofEpochMilli(fil().lastModified()).atZone(Kalender.NORGE).format(DateTimeFormatter.ofPattern("HH.mm")) + (varslerSjekket && varsler == null ? ". Fikk ikke sjekket farevarsler." : "") : " ", 16); kilde.setPadding(l + d(6), d(5), 0, 0); rot.addView(kilde);
        setContentView(rot); MenyActivity.rent(this);
    }
    private LinearLayout.LayoutParams tp() { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(76)); p.rightMargin = d(16); return p; }
    private TextView merke(String s, int farge, int skrift) { TextView t = tekst(s, 25); t.setTextColor(skrift); t.setMaxLines(1); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setMaxWidth(d(560)); t.setPadding(d(18), d(6), d(18), d(7)); t.setBackground(MenyActivity.flate(this, farge, 14)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.leftMargin = d(12); t.setLayoutParams(p); return t; }

    private View dag(LocalDate dato, boolean idag, Dag g, Tid naa, List<Dager.Ting> ting, boolean plass) {
        boolean paa = dato.equals(valgt); LinearLayout hel = kol(), v = kort(); v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER_HORIZONTAL); if (paa) v.setBackground(MenyActivity.flate(this, MenyActivity.KORALL, 30)); v.setPadding(d(10), d(12), d(10), d(10)); int f = paa ? Color.WHITE : MenyActivity.PLOMME;
        TextView n = tekst(idag ? "I dag" : stor(Kalender.dag(dato)), 30), o = tekst(dato.getDayOfMonth() + ".", 58); n.setTextColor(f); o.setTextColor(f); if (!paa && !Kalender.helligdag(dato).isEmpty() || !paa && dato.getDayOfWeek() == DayOfWeek.SUNDAY) o.setTextColor(0xFFA63A2E); n.setIncludeFontPadding(false); o.setIncludeFontPadding(false); n.setGravity(Gravity.CENTER); o.setGravity(Gravity.CENTER); v.addView(n); v.addView(o);
        LinearLayout w = new LinearLayout(this); w.setGravity(Gravity.CENTER); if (g != null) { TextView i = tekst(ikon(naa != null ? naa.symbol : g.symbol), 42), t = tekst(grader(naa != null ? naa.temp : g.maks), 36); i.setIncludeFontPadding(false); t.setTextColor(f); t.setPadding(d(10), 0, 0, 0); w.addView(i); w.addView(t); } v.addView(w, new LinearLayout.LayoutParams(-1, d(60)));
        if (plass) { v.addView(new Space(this), new LinearLayout.LayoutParams(1, 0, 1)); if (!ting.isEmpty()) { LinearLayout x = kol(); x.setGravity(Gravity.CENTER); x.setBackground(MenyActivity.flate(this, 0xFFFFE9DC, 22)); x.setClickable(false); x.setFocusable(false); StringBuilder ik = new StringBuilder(); for (Dager.Ting y : ting.subList(0, Math.min(3, ting.size()))) ik.append(ik.length() > 0 ? " " : "").append(y.ikon); Dager.Ting y = ting.get(0); TextView a = tekst(ik.toString(), 40), b = tekst(y.kort + (y.tid.isEmpty() ? "" : " " + y.tid), 26); a.setIncludeFontPadding(false); a.setGravity(Gravity.CENTER); b.setGravity(Gravity.CENTER); b.setMaxLines(2); b.setLineSpacing(0, .92f); b.setPadding(d(8), 0, d(8), 0); b.setAutoSizeTextTypeUniformWithConfiguration(19, 26, 1, android.util.TypedValue.COMPLEX_UNIT_SP); x.addView(a, new LinearLayout.LayoutParams(-1, -2)); x.addView(b, new LinearLayout.LayoutParams(-1, d(62))); v.addView(x, new LinearLayout.LayoutParams(-1, d(126))); } }
        StringBuilder les = new StringBuilder((idag ? "I dag, " : "") + Kalender.dag(dato) + " " + Kalender.dato(dato)); if (g != null) les.append(", ").append(beskriv(g.symbol).toLowerCase(NB)).append(", ").append(grader(g.maks)); for (Dager.Ting y : ting) les.append(". ").append(y.tekst); v.setContentDescription(les); v.setSelected(paa);
        v.setOnClickListener(x -> { valgt = dato; flyttet = true; hoved.post(this::tegn); }); hel.addView(v, new LinearLayout.LayoutParams(-1, 0, 1)); View pil = new View(this); if (paa) pil.setBackground(new Pil()); LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(d(46), d(24)); pp.gravity = Gravity.CENTER_HORIZONTAL; hel.addView(pil, pp); return hel;
    }
    private static final class Pil extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); Pil() { p.setColor(MenyActivity.KORALL); }
        @Override public void draw(android.graphics.Canvas c) { android.graphics.Rect b = getBounds(); android.graphics.Path v = new android.graphics.Path(); v.moveTo(b.left, b.top - 1); v.lineTo(b.right, b.top - 1); v.lineTo(b.centerX(), b.bottom - b.height() * .12f); v.close(); c.drawPath(v, p); }
        @Override public void setAlpha(int a) { } @Override public void setColorFilter(android.graphics.ColorFilter f) { } @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Været gjennom dagen. Time for time så langt varselet rekker, ellers natt, morgen, midt på dagen og kveld. */
    private List<View> gjennom(List<Tid> alle, Tid n, ZonedDateTime na, boolean erIdag, int plass) {
        List<View> r = new ArrayList<>(); ZonedDateTime start = valgt.atStartOfDay(Kalender.NORGE);
        if (erIdag) {
            r.add(punkt("Nå", n, true)); List<ZonedDateTime> l = new ArrayList<>(); for (int h = (na.getHour() / 2 + 1) * 2; h <= 22; h += 2) l.add(start.withHour(h)); for (int h : new int[]{2, 5, 8, 11, 14, 17, 20}) l.add(start.plusDays(1).withHour(h));
            for (ZonedDateTime m : l) { if (r.size() == plass) break; if (Duration.between(na, m).toMinutes() < 40) continue; Tid x = naer(alle, m, 60); if (x != null) r.add(punkt((m.getHour() < 6 ? "Natt kl. " : "kl. ") + m.getHour(), x, false)); } return r;
        }
        int[] timer = plass >= 8 ? new int[]{2, 8, 10, 12, 14, 16, 19, 22} : new int[]{8, 11, 14, 17, 21}; for (int h : timer) { Tid x = naer(alle, start.withHour(h), 30); if (x == null || x.timer != 1) { r.clear(); break; } r.add(punkt((h < 6 ? "Natt kl. " : "kl. ") + h, x, false)); }
        if (r.isEmpty()) { String[] navn = {"Natt", "Morgen", "Midt på dagen", "Kveld"}; int[] kl = {2, 8, 13, 19}; for (int k = 0; k < 4; k++) { Tid x = naer(alle, start.withHour(kl[k]), 150); if (x != null && !x.symbol.isEmpty()) r.add(punkt(navn[k], x, false)); } }
        return r;
    }
    private static Tid naer(List<Tid> alle, ZonedDateTime m, long minutter) { Tid best = null; long b = minutter + 1; for (Tid x : alle) { long a = Math.abs(Duration.between(x.naar, m).toMinutes()); if (a < b) { b = a; best = x; } } return best; }
    /** Ett tidspunkt: når, tegn og grader. Merknaden kommer bare når det er noe å merke seg. */
    private View punkt(String naar, Tid x, boolean naa) {
        LinearLayout v = kol(); v.setGravity(Gravity.CENTER); if (naa) { v.setBackground(MenyActivity.flate(this, 0xFFFFE9DC, 22)); v.setClickable(false); } boolean mye = x.regn >= (x.timer == 1 ? 2 : 10); String merk = x.vind >= 10.8 ? vind(x.vind) : mye ? x.symbol.contains("snow") ? "Mye snø" : "Mye regn" : "";
        TextView a = dus(naar, 24), b = tekst(ikon(x.symbol), 50), g = tekst(grader(x.temp), 38), c = tekst(merk, 20); for (TextView t : new TextView[]{a, b, g, c}) { t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false); t.setMaxLines(1); } b.setPadding(0, d(6), 0, d(4)); c.setTextColor(0xFFB23A28); v.addView(a); v.addView(b); v.addView(g); v.addView(c, new LinearLayout.LayoutParams(-1, d(26))); return v;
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
