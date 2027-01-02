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
    static final class Sak { String tittel, lenke, kilde, bilde = "", gruppe = "", logo = "", ingress = ""; int plass; volatile boolean sjekketBilde; long tid; boolean abonnement; }
    private static final int MAKS = 160; private static final long KILDE_MS = 7000, FERSK_MS = 10 * 60_000L; private static final int VARME_BILDER = 6;

    static byte[] last(String adr, int maks) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(adr).openConnection();
        h.setConnectTimeout(12_000); h.setReadTimeout(15_000);
        h.setRequestProperty("User-Agent", adr.contains("wiki") ? "BestemorMeny/1.0 (https://github.com/nacalai/bestemor-meny)" : "BestemorsMeny/1.0 (privat RSS-leser)");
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
                if (s.tittel != null && s.lenke != null && s.lenke.startsWith("https://www.") && !s.lenke.contains("/pluss/") && !s.lenke.contains("/video/") && s.tid > 0) { s.plass = r.size(); r.add(s); }
                s = null;
            }
            if (e != XmlPullParser.START_TAG) continue;
            String n = p.getName();
            if (n.equals("item")) { s = new Sak(); s.kilde = kilde; bredde = 0; continue; }
            if (s == null) continue;
            switch (n) {
                case "title": s.tittel = ren(p.nextText()); break;
                case "link": s.lenke = p.nextText().trim().replaceFirst("^http:", "https:").replaceFirst("[?&]utm_medium=rss$", ""); break;
                case "description": s.ingress = LUFT.matcher(ren(p.nextText())).replaceAll(" ").trim(); if (s.ingress.length() > 300) s.ingress = s.ingress.substring(0, 300); break;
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
    private static final java.util.regex.Pattern KODE = java.util.regex.Pattern.compile("<[^>]*>"), LUFT = java.util.regex.Pattern.compile("\\s+");
    /** Html.fromHtml er treg, og brukes bare når teksten har tegnkoder. Ellers tok det opptil to sekunder å lese listene. */
    private static String ren(String s) { if (s.indexOf('<') >= 0) s = KODE.matcher(s).replaceAll(" "); return (s.indexOf('&') >= 0 ? Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString() : s).trim(); }
    private static long dato(String s) {
        try { return java.time.ZonedDateTime.parse(s, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli(); } catch (java.time.DateTimeException ignorert) { } // det vanlige, og mye raskere enn de under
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
                s.tittel = o.getString("t"); s.lenke = o.getString("l"); s.kilde = o.getString("k"); s.bilde = ekte(o.getString("b")); s.tid = o.getLong("d"); s.abonnement = o.optBoolean("a"); s.logo = o.optString("g"); s.gruppe = o.optString("r"); s.ingress = o.optString("i"); s.plass = o.optInt("p", 50);
                if (!s.abonnement && c.getSharedPreferences("laste", Context.MODE_PRIVATE).getBoolean(s.lenke, false) || Runde.sport(s)) continue;
                r.add(s);
            }
        } catch (IOException | JSONException ignorert) { }
        return r;
    }

    static void tid(String hva, long fra) { if (android.util.Log.isLoggable("MenyTid", android.util.Log.DEBUG)) android.util.Log.d("MenyTid", "  " + hva + " tok " + (android.os.SystemClock.elapsedRealtime() - fra) + " ms, etter start"); }
    /** Saken på hjemskjermen: den største akkurat nå som hun ikke har lest. Mangler den bilde, letes det på selve siden. */
    static Sak forHjem(Context c) { for (Sak s : Runde.storste(c, fraLager(c))) if (!s.bilde.isEmpty() || !finnBilde(s).isEmpty()) return s; return null; }
    private static java.util.concurrent.FutureTask<List<Sak>> pagar;
    /** Én henting om gangen. Er en alt i gang fra hjemskjermen, får nyhetssiden svaret fra den. */
    static java.util.concurrent.Future<List<Sak>> felles(Context x) {
        Context c = x.getApplicationContext(); synchronized (Nyheter.class) { if (pagar == null || pagar.isDone()) { pagar = new java.util.concurrent.FutureTask<>(() -> hent(c, Oppsett.les(c).kilder, d -> { })); new Thread(pagar, "nyheter").start(); } return pagar; }
    }
    /** Gjør nyhetene klare mens hun er på hjemskjermen: lista og bildene til de første sakene. Ikke når lista alt er fersk. */
    static void varm(Context x, Runnable ferdig) {
        Context c = x.getApplicationContext(); if (System.currentTimeMillis() - lagret(c) < FERSK_MS) return; java.util.concurrent.Future<List<Sak>> f = felles(c);
        new Thread(() -> { try { f.get(); ferdig.run(); List<Sak> forst = new ArrayList<>(Runde.viktigst(c, f.get())); for (Sak s : Runde.rekke(f.get())) if (forst.size() < VARME_BILDER && !forst.contains(s)) forst.add(s); for (Sak s : forst) { String u = finnBilde(s); if (!u.isEmpty()) kortBilde(u); } } catch (InterruptedException | java.util.concurrent.ExecutionException e) { android.util.Log.i("Meny", "Nyhetene ble ikke klare på forhånd"); } }, "nyhetsbilder").start();
    }

    /** Henter alle kildene. En avis som er nede, stopper ikke de andre. */
    static List<Sak> hent(Context c, List<Oppsett.Kilde> kilder, java.util.function.Consumer<List<Sak>> underveis) {
        Map<String, Sak> alle = new LinkedHashMap<>();
        // Alle avisene samtidig. En som er treg, får ikke holde igjen de andre: sakene hennes kommer med neste gang.
        java.util.concurrent.ExecutorService e = java.util.concurrent.Executors.newFixedThreadPool(Math.max(1, kilder.size())); List<java.util.concurrent.Future<List<Sak>>> svar = new ArrayList<>(); long frist = android.os.SystemClock.elapsedRealtime() + KILDE_MS;
        long fra = android.os.SystemClock.elapsedRealtime(); for (Oppsett.Kilde k : kilder) svar.add(e.submit(() -> { byte[] b = last(k.adresse, 3_000_000); tid(k.navn + " hentet, " + b.length / 1024 + " kB,", fra); List<Sak> l = tolk(new ByteArrayInputStream(b), k.navn); tid(k.navn + " lest", fra); return l; }));
        for (int i = 0; i < kilder.size(); i++) {
            Oppsett.Kilde k = kilder.get(i);
            try { for (Sak s : svar.get(i).get(Math.max(1, frist - android.os.SystemClock.elapsedRealtime()), java.util.concurrent.TimeUnit.MILLISECONDS)) { s.gruppe = k.gruppe; s.logo = k.logo; s.abonnement = k.abonnement; alle.putIfAbsent(s.lenke, s); } }
            catch (InterruptedException x) { Thread.currentThread().interrupt(); break; }
            catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException x) { android.util.Log.w("Meny", "Nyhetskilden " + k.navn + " svarte ikke: " + x); }
        }
        e.shutdownNow();
        List<Sak> gamle = fraLager(c);
        if (alle.isEmpty()) return gamle;
        // Eldre saker beholdes i tre døgn, så det alltid er mer å bla i.
        Set<String> navn = new HashSet<>(); for (Oppsett.Kilde k : kilder) navn.add(k.navn);
        for (Sak s : gamle) if (navn.contains(s.kilde) && System.currentTimeMillis() - s.tid < 3 * 86_400_000L) alle.putIfAbsent(s.lenke, s);
        List<Sak> sortert = new ArrayList<>(alle.values()); sortert.removeIf(Runde::sport);
        sortert.sort((x, y) -> Long.compare(y.tid, x.tid));
        if (sortert.size() > 300) sortert = new ArrayList<>(sortert.subList(0, 300));
        if (gamle.isEmpty()) { // første gang: vis det som er klart, mens resten sjekkes
            List<Sak> klare = new ArrayList<>(); for (Sak s : sortert) if (!maaSjekkes(s)) klare.add(s);
            underveis.accept(flett(klare));
        }
        long fra2 = android.os.SystemClock.elapsedRealtime(); List<Sak> r = flett(utenLaste(c, sortert)); tid("sjekk av låste saker", fra2);
        if (r.isEmpty()) return gamle;
        try {
            JSONArray a = new JSONArray();
            for (Sak s : r) a.put(new JSONObject().put("t", s.tittel).put("l", s.lenke).put("k", s.kilde).put("b", s.bilde).put("d", s.tid).put("a", s.abonnement).put("g", s.logo).put("r", s.gruppe).put("i", s.ingress).put("p", s.plass));
            Files.write(fil(c).toPath(), a.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException | JSONException ignorert) { }
        return r;
    }

    private static final java.util.regex.Pattern FRI = java.util.regex.Pattern.compile("isAccessibleForFree\\\\?\"?\\s*[:=]\\s*\\\\?\"?(true|false)", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Bare disse avisene merker låste saker på sidene sine. De andre fanges opp når saken åpnes. */
    private static boolean maaSjekkes(Sak s) {
        if (s.abonnement) return false;
        for (String v : new String[]{"vol.no", "blv.no", "ht.no", "an.no", "aftenposten.no", "nettavisen.no"}) if (s.lenke.startsWith("https://www." + v + "/")) return true;
        return false;
    }
    /** Annenhver lokal og nasjonal, så riksnyhetene ikke fortrenger Vesterålen. */
    private static List<Sak> flett(List<Sak> saker) {
        List<Sak> lokale = new ArrayList<>(), andre = new ArrayList<>(), r = new ArrayList<>(); Set<String> titler = new HashSet<>();
        for (Sak s : saker) if (titler.add(s.tittel.toLowerCase(Locale.ROOT))) (s.gruppe.equals("lokalt") ? lokale : andre).add(s);
        for (int i = 0; r.size() < MAKS && (i < lokale.size() || i < andre.size()); i++) { if (i < lokale.size()) r.add(lokale.get(i)); if (i < andre.size()) r.add(andre.get(i)); }
        return r;
    }
    static boolean lest(Context c, String lenke) { return c.getSharedPreferences("lest", Context.MODE_PRIVATE).contains(lenke); }
    static void merkLest(Context c, String lenke) {
        android.content.SharedPreferences p = c.getSharedPreferences("lest", Context.MODE_PRIVATE);
        if (p.getAll().size() > 3000) p.edit().clear().apply();
        p.edit().putBoolean(lenke, true).apply();
    }

    /** Fjerner saker avisen selv har merket som bare for abonnenter. Svaret huskes, så hver sak sjekkes én gang. */
    private static List<Sak> utenLaste(Context c, List<Sak> saker) {
        android.content.SharedPreferences p = c.getSharedPreferences("laste", Context.MODE_PRIVATE);
        if (p.getAll().size() > 4000) p.edit().clear().apply();
        java.util.concurrent.ExecutorService e = java.util.concurrent.Executors.newFixedThreadPool(6);
        List<java.util.concurrent.Future<Boolean>> svar = new ArrayList<>();
        for (Sak s : saker) svar.add(e.submit(() -> {
            if (!maaSjekkes(s)) return p.getBoolean(s.lenke, false);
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
    /** Avislogoer og plakater med bare tittelen er ikke bilder til saken. */
    static String ekte(String u) { return u.startsWith("https://") && !u.matches("(?i).*(logo|favicon|/gfx/|/api/og/|\\.svg).*") ? u : ""; }
    /** Saker uten bilde i RSS får bildet fra selve artikkelen, men først når kortet vises. */
    static String finnBilde(Sak s) {
        String k = kjentBilde(s); if (k != null) return k;
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(s.lenke).openConnection();
            h.setConnectTimeout(8_000); h.setReadTimeout(8_000); h.setRequestProperty("User-Agent", "BestemorsMeny/1.0 (privat RSS-leser)");
            try (Reader i = new InputStreamReader(h.getInputStream(), StandardCharsets.UTF_8)) {
                StringBuilder t = new StringBuilder(); char[] b = new char[8192];
                for (int n; (n = i.read(b)) > 0 && t.length() < 200_000; ) {
                    t.append(b, 0, n); java.util.regex.Matcher m = OG.matcher(t);
                    if (m.find()) { s.bilde = ekte(m.group(1).replace("&amp;", "&")); break; }
                }
            } finally { h.disconnect(); }
            s.sjekketBilde = true; if (funnet != null) funnet.edit().putString(s.lenke, s.bilde).apply();
        } catch (IOException ignorert) { }
        return s.bilde;
    }
    private static android.content.SharedPreferences funnet; private static File kortmappe;
    /** Husker hvilke saker som har bilde, og tar vare på småbildene, så sidene ikke må hente alt på nytt. */
    static void klargjor(Context c) {
        if (funnet != null) return; c = c.getApplicationContext(); funnet = c.getSharedPreferences("sakbilder", Context.MODE_PRIVATE);
        if (funnet.getAll().size() > 2000) funnet.edit().clear().apply(); kortmappe = new File(c.getCacheDir(), "kort"); kortmappe.mkdirs();
    }
    /** Bildeadressen hvis den er kjent, tomt hvis saken ikke har bilde, null hvis det ikke er sjekket. */
    static String kjentBilde(Sak s) { if (!s.bilde.isEmpty() || s.sjekketBilde) return s.bilde; String k = funnet == null ? null : funnet.getString(s.lenke, null); if (k != null) { s.bilde = k; s.sjekketBilde = true; } return k; }
    /** Småbildet hvis det alt ligger i minnet. */
    static Bitmap iMinnet(String adr) { return bilder.get("k:" + adr); }
    /** Bilde i passe størrelse til et kort. Lagres på nettbrettet. */
    static Bitmap kortBilde(String adr) {
        Bitmap b = iMinnet(adr); if (b != null) return b;
        File f = kortmappe == null ? null : new File(kortmappe, Integer.toHexString(adr.hashCode()) + "-" + adr.length() + ".webp");
        if (f != null && f.exists()) b = BitmapFactory.decodeFile(f.getPath());
        if (b == null) {
            b = bilde(adr); if (b == null) return null; bilder.remove(adr);
            if (b.getWidth() > 600) b = Bitmap.createScaledBitmap(b, 600, Math.max(1, Math.round(b.getHeight() * 600f / b.getWidth())), true);
            if (f != null) try (OutputStream u = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 85, u); } catch (IOException ignorert) { f.delete(); }
        }
        bilder.put("k:" + adr, b); return b;
    }
    static Bitmap radIMinnet(String adr) { return bilder.get("r:" + adr); }
    /** Lite, lett bilde til radene i TV-delen, der mange vises samtidig. Lagres på nettbrettet. */
    static Bitmap radBilde(String adr) {
        Bitmap b = radIMinnet(adr); if (b != null) return b; File f = kortmappe == null ? null : new File(kortmappe, "r" + Integer.toHexString(adr.hashCode()) + "-" + adr.length() + ".webp"); BitmapFactory.Options o = new BitmapFactory.Options(); o.inPreferredConfig = Bitmap.Config.RGB_565;
        if (f != null && f.exists()) b = BitmapFactory.decodeFile(f.getPath(), o);
        if (b == null) { Bitmap s = bilde(adr); if (s == null) return null; bilder.remove(adr); b = s.getWidth() > 440 ? Bitmap.createScaledBitmap(s, 440, Math.max(1, Math.round(s.getHeight() * 440f / s.getWidth())), true) : s; if (b.hasAlpha()) { Bitmap h = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888); Canvas k = new Canvas(h); k.drawColor(Color.WHITE); k.drawBitmap(b, 0, 0, null); b = h; } /* gjennomsiktige logoer ble svarte */ if (f != null) try (OutputStream u = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 85, u); } catch (IOException ignorert) { f.delete(); } Bitmap l = b.copy(Bitmap.Config.RGB_565, false); if (l != null) b = l; }
        bilder.put("r:" + adr, b); return b;
    }
    static void ryddKort(Context c) { File[] l = new File(c.getCacheDir(), "kort").listFiles(); if (l != null) for (File x : l) if (System.currentTimeMillis() - x.lastModified() > 4 * 86_400_000L) x.delete(); }
    static boolean erLukket(Context c, String lenke) { return c.getSharedPreferences("laste", Context.MODE_PRIVATE).getBoolean(lenke, false); }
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

    private static final LruCache<String, Bitmap> bilder = new LruCache<String, Bitmap>(48_000_000) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    static Bitmap stortIMinnet(String adr) { return bilder.get(adr); }
    static Bitmap bilde(String adr) { return bilde(adr, 480); }
    static Bitmap bilde(String adr, int minst) {
        String nokkel = minst == 480 ? adr : minst + ":" + adr; Bitmap b = bilder.get(nokkel);
        if (b != null) return b;
        try {
            byte[] d = last(adr, 6_000_000);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(d, 0, d.length, o);
            o.inJustDecodeBounds = false; o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= minst) o.inSampleSize *= 2;
            b = BitmapFactory.decodeByteArray(d, 0, d.length, o);
            if (b != null) bilder.put(nokkel, b);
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
