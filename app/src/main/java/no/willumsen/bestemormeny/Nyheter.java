package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.text.Html;
import android.util.LruCache;
import android.util.Xml;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.*;
import java.util.*;
import org.json.*;
import org.xmlpull.v1.*;

/** Leser RSS fra avisene og slår dem sammen, nyeste først. Siste liste lagres, så siden aldri står tom. */
final class Nyheter {
    static final class Sak { String tittel, lenke, kilde, bilde = "", gruppe = "", logo = ""; long tid; boolean abonnement; }
    private static final int MAKS = 24;

    static byte[] last(String adr, int maks) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(adr).openConnection();
        h.setConnectTimeout(12_000); h.setReadTimeout(15_000);
        h.setRequestProperty("User-Agent", "BestemorsMeny/1.0 (privat RSS-leser)");
        try {
            if (h.getResponseCode() != 200) throw new IOException("Svar " + h.getResponseCode());
            try (InputStream i = h.getInputStream()) { return Oppsett.les(i, maks); }
        } finally { h.disconnect(); }
    }

    static List<Sak> tolk(InputStream inn, String kilde) throws XmlPullParserException, IOException {
        XmlPullParser p = Xml.newPullParser();
        // Uten navnerom, ellers heter media:content bare «content» og bildene blir borte.
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        p.setInput(inn, null);
        List<Sak> r = new ArrayList<>();
        Sak s = null; int bredde = 0;
        for (int e = p.getEventType(); e != XmlPullParser.END_DOCUMENT; e = p.next()) {
            if (e == XmlPullParser.END_TAG && p.getName().equals("item") && s != null) {
                if (s.tittel != null && s.lenke != null && s.lenke.startsWith("https://www.") && !s.lenke.contains("/pluss/") && !s.lenke.contains("/video/") && s.tid > 0) r.add(s);
                s = null;
            }
            if (e != XmlPullParser.START_TAG) continue;
            String n = p.getName();
            if (n.equals("item")) { s = new Sak(); s.kilde = kilde; bredde = 0; continue; }
            if (s == null) continue;
            switch (n) {
                case "title": s.tittel = Html.fromHtml(p.nextText(), Html.FROM_HTML_MODE_LEGACY).toString().trim(); break;
                case "link": s.lenke = p.nextText().trim().replaceFirst("^http:", "https:").replaceFirst("[?&]utm_medium=rss$", ""); break;
                case "pubDate": s.tid = dato(p.nextText().trim()); break;
                case "enclosure": case "media:content": case "media:thumbnail": {
                    String u = p.getAttributeValue(null, "url"), type = p.getAttributeValue(null, "type");
                    if (u == null || (type != null && !type.startsWith("image"))) break;
                    int b = 0; try { b = Integer.parseInt(p.getAttributeValue(null, "width")); } catch (NumberFormatException ignorert) { }
                    // Minste bilde som er stort nok, for å spare 4G-data.
                    boolean bedre = s.bilde.isEmpty() || (bredde < 480 ? b > bredde : b >= 480 && b < bredde);
                    if (bedre) { s.bilde = u.replaceFirst("^http:", "https:"); bredde = b; }
                }
            }
        }
        return r;
    }
    private static long dato(String s) {
        for (String f : new String[]{"EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, dd MMM yyyy HH:mm:ss Z", "yyyy-MM-dd'T'HH:mm:ssXXX"})
            try { return Objects.requireNonNull(new SimpleDateFormat(f, Locale.ENGLISH).parse(s)).getTime(); } catch (ParseException ignorert) { }
        return 0;
    }

    private static File fil(Context c) { return new File(c.getCacheDir(), "nyheter-samlet.json"); }
    static long lagret(Context c) { return fil(c).lastModified(); }

    static List<Sak> fraLager(Context c) {
        List<Sak> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(new String(Files.readAllBytes(fil(c).toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i); Sak s = new Sak();
                s.tittel = o.getString("t"); s.lenke = o.getString("l"); s.kilde = o.getString("k"); s.bilde = o.getString("b"); s.tid = o.getLong("d"); s.abonnement = o.optBoolean("a"); s.logo = o.optString("g");
                if (!s.abonnement && c.getSharedPreferences("laste", Context.MODE_PRIVATE).getBoolean(s.lenke, false)) continue;
                r.add(s);
            }
        } catch (IOException | JSONException ignorert) { }
        return r;
    }

    /** Henter alle kildene. En avis som er nede, stopper ikke de andre. */
    static List<Sak> hent(Context c, List<Oppsett.Kilde> kilder) {
        Map<String, Sak> alle = new LinkedHashMap<>();
        for (Oppsett.Kilde k : kilder) {
            try { for (Sak s : tolk(new ByteArrayInputStream(last(k.adresse, 3_000_000)), k.navn)) { s.gruppe = k.gruppe; s.logo = k.logo; s.abonnement = k.abonnement; alle.putIfAbsent(s.lenke, s); } }
            catch (Exception e) { android.util.Log.w("Meny", "Nyhetskilden " + k.navn + " svarte ikke: " + e.getMessage()); }
        }
        if (alle.isEmpty()) return fraLager(c);
        List<Sak> r = new ArrayList<>(alle.values());
        r.sort((x, y) -> Long.compare(y.tid, x.tid));
        // Halvparten lokalt og halvparten nasjonalt, så riksnyhetene ikke fortrenger Vesterålen.
        List<Sak> valgt = new ArrayList<>(); Set<String> titler = new HashSet<>();
        for (boolean lokalt : new boolean[]{true, false}) {
            List<Sak> del = new ArrayList<>();
            Map<String, Integer> per = new HashMap<>();
            for (Sak s : r) if (s.gruppe.equals("lokalt") == lokalt && per.merge(s.kilde, 1, Integer::sum) <= 14) del.add(s);
            del = utenLaste(c, del);
            Map<String, Integer> antall = new HashMap<>(); int tatt = 0;
            for (Sak s : del) {
                if (tatt == MAKS / 2) break;
                if (antall.merge(s.kilde, 1, Integer::sum) > 6 || !titler.add(s.tittel.toLowerCase(Locale.ROOT))) continue;
                valgt.add(s); tatt++;
            }
        }
        finnBilder(valgt);
        valgt.sort((x, y) -> Long.compare(y.tid, x.tid));
        r = valgt;
        if (r.isEmpty()) return fraLager(c);
        try {
            JSONArray a = new JSONArray();
            for (Sak s : r) a.put(new JSONObject().put("t", s.tittel).put("l", s.lenke).put("k", s.kilde).put("b", s.bilde).put("d", s.tid).put("a", s.abonnement).put("g", s.logo));
            Files.write(fil(c).toPath(), a.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException | JSONException ignorert) { }
        return r;
    }

    private static final java.util.regex.Pattern FRI = java.util.regex.Pattern.compile("isAccessibleForFree\\\\?\"?\\s*[:=]\\s*\\\\?\"?(true|false)", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Fjerner saker avisen selv har merket som bare for abonnenter. Svaret huskes, så hver sak sjekkes én gang. */
    private static List<Sak> utenLaste(Context c, List<Sak> saker) {
        android.content.SharedPreferences p = c.getSharedPreferences("laste", Context.MODE_PRIVATE);
        if (p.getAll().size() > 1500) p.edit().clear().apply();
        java.util.concurrent.ExecutorService e = java.util.concurrent.Executors.newFixedThreadPool(6);
        List<java.util.concurrent.Future<Boolean>> svar = new ArrayList<>();
        for (Sak s : saker) svar.add(e.submit(() -> {
            if (s.abonnement || s.lenke.startsWith("https://www.nrk.no/")) return false;
            if (p.contains(s.lenke)) return p.getBoolean(s.lenke, false);
            try { boolean l = erLast(s.lenke); p.edit().putBoolean(s.lenke, l).apply(); return l; }
            catch (IOException x) { return true; } // usikker: vis den heller senere
        }));
        List<Sak> r = new ArrayList<>();
        try { for (int i = 0; i < saker.size(); i++) if (!svar.get(i).get()) r.add(saker.get(i)); }
        catch (InterruptedException | java.util.concurrent.ExecutionException x) { android.util.Log.w("Meny", "Sjekk av saker ble avbrutt"); }
        finally { e.shutdownNow(); }
        return r;
    }
    static void merkLast(Context c, String lenke) { c.getSharedPreferences("laste", Context.MODE_PRIVATE).edit().putBoolean(lenke, true).apply(); }

    private static final java.util.regex.Pattern OG = java.util.regex.Pattern.compile(
        "<meta(?=[^>]*property=\"og:image\")[^>]*content=\"(https://[^\"]+)\"");
    /** Saker uten bilde i RSS får bildet fra selve artikkelen. */
    private static void finnBilder(List<Sak> saker) {
        java.util.concurrent.ExecutorService e = java.util.concurrent.Executors.newFixedThreadPool(6);
        for (Sak s : saker) if (s.bilde.isEmpty()) e.execute(() -> {
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(s.lenke).openConnection();
                h.setConnectTimeout(8_000); h.setReadTimeout(8_000); h.setRequestProperty("User-Agent", "BestemorsMeny/1.0 (privat RSS-leser)");
                try (Reader i = new InputStreamReader(h.getInputStream(), StandardCharsets.UTF_8)) {
                    StringBuilder t = new StringBuilder(); char[] b = new char[8192];
                    for (int n; (n = i.read(b)) > 0 && t.length() < 200_000; ) {
                        t.append(b, 0, n); java.util.regex.Matcher m = OG.matcher(t);
                        if (m.find()) { s.bilde = m.group(1).replace("&amp;", "&"); break; }
                    }
                } finally { h.disconnect(); }
            } catch (IOException ignorert) { }
        });
        e.shutdown();
        try { e.awaitTermination(15, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException x) { e.shutdownNow(); }
    }
    /** Leser bare til merket dukker opp, for å spare 4G-data. */
    private static boolean erLast(String adr) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(adr).openConnection();
        h.setConnectTimeout(8_000); h.setReadTimeout(10_000);
        h.setRequestProperty("User-Agent", "BestemorsMeny/1.0 (privat RSS-leser)");
        try (Reader i = new InputStreamReader(h.getInputStream(), StandardCharsets.UTF_8)) {
            StringBuilder t = new StringBuilder(); char[] b = new char[16384];
            for (int n; (n = i.read(b)) > 0 && t.length() < 1_000_000; ) {
                int fra = Math.max(0, t.length() - 60); t.append(b, 0, n);
                java.util.regex.Matcher m = FRI.matcher(t);
                if (m.find(fra)) return m.group(1).equalsIgnoreCase("false");
            }
            return false;
        } finally { h.disconnect(); }
    }

    private static final LruCache<String, Bitmap> bilder = new LruCache<String, Bitmap>(24_000_000) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    static Bitmap bilde(String adr) {
        Bitmap b = bilder.get(adr);
        if (b != null) return b;
        try {
            byte[] d = last(adr, 6_000_000);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(d, 0, d.length, o);
            o.inJustDecodeBounds = false; o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= 480) o.inSampleSize *= 2;
            b = BitmapFactory.decodeByteArray(d, 0, d.length, o);
            if (b != null) bilder.put(adr, b);
            return b;
        } catch (IOException e) { return null; }
    }

    static String naar(long tid) {
        long min = Math.max(0, (System.currentTimeMillis() - tid) / 60_000);
        if (min < 5) return "akkurat nå";
        if (min < 60) return "for " + min + " minutter siden";
        if (min < 24 * 60) return min < 120 ? "for en time siden" : "for " + min / 60 + " timer siden";
        return new SimpleDateFormat("EEEE d. MMMM", new Locale("nb", "NO")).format(new Date(tid));
    }
}
