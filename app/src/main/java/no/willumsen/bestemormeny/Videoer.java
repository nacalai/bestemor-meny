package no.willumsen.bestemormeny;

import android.content.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Videoene fra kanaler og spillelister familien har valgt, og korte klipp i en egen strøm som lærer hva hun liker. Alt huskes bare på nettbrettet.
 * Søk går mot YouTubes offisielle grensesnitt med familiens egen nøkkel. Uten nøkkel søkes det blant videoene som alt er hentet.
 */
final class Videoer {
    private Videoer() { }
    private static final java.util.regex.Pattern RART = java.util.regex.Pattern.compile("(?i)\\b(MSFS|simulator|competition|giveaway|paid content|sponsored|ambush|kill(ed|s)?|attack|dead|died|dying|hunt(s|ing)?|donat(e|ion)|merch|support us|help us|tickets?|recall|now available|konkurranse|podkast(en)?)\\b"); // passer ikke å få servert uten å ha bedt om det
    private static final long DOGN = 86_400_000L;
    private static SharedPreferences smak(Context c) { return c.getSharedPreferences("videosmak", Context.MODE_PRIVATE); }

    // --- hente
    private static List<Nrk.Program> kilde(Context c, String k, boolean klipp) {
        if (!k.matches("(UC|PL)[A-Za-z0-9_-]{10,40}")) return new ArrayList<>(); File f = new File(c.getCacheDir(), "yt2-" + (klipp ? "k" : "") + k + ".json");
        if (System.currentTimeMillis() - f.lastModified() > 6 * 3600_000L) try {
            // YouTube har en egen liste med bare korte, stående klipp for hver kanal, og en med bare vanlige videoer. Forsvinner de, brukes hele kanalen, sortert på adressen.
            byte[] d; String rot = "https://www.youtube.com/feeds/videos.xml?"; if (k.startsWith("PL")) d = Nyheter.last(rot + "playlist_id=" + k, 2_000_000); else try { d = Nyheter.last(rot + "playlist_id=" + (klipp ? "UUSH" : "UULF") + k.substring(2), 2_000_000); } catch (IOException e) { d = Nyheter.last(rot + "channel_id=" + k, 2_000_000); }
            List<Nrk.Program> l = new ArrayList<>(); org.xmlpull.v1.XmlPullParser x = android.util.Xml.newPullParser(); x.setFeature(org.xmlpull.v1.XmlPullParser.FEATURE_PROCESS_NAMESPACES, false); x.setInput(new ByteArrayInputStream(d), "UTF-8"); Nrk.Program p = null; boolean kort = false;
            for (int e = x.next(); e != org.xmlpull.v1.XmlPullParser.END_DOCUMENT; e = x.next()) {
                String n = x.getName(); if (e == org.xmlpull.v1.XmlPullParser.START_TAG) { if (n.equals("entry")) { p = ny("", "", ""); kort = false; } else if (p != null) switch (n) { case "yt:videoId": p.id = x.nextText().trim(); p.bilde = bilde(p.id); break; case "title": p.tittel = pen(x.nextText()); break; case "name": p.under = x.nextText().trim(); break; case "link": kort = String.valueOf(x.getAttributeValue(null, "href")).contains("/shorts/"); break; default: } }
                else if (e == org.xmlpull.v1.XmlPullParser.END_TAG && n.equals("entry") && p != null) { if (kort == klipp && p.id.matches("[A-Za-z0-9_-]{11}") && !p.tittel.equals("Unreleased") && !p.tittel.equals("Private video") && !p.tittel.equals("Deleted video")) { if (p.tittel.length() < 3) p.tittel = p.under; if (klipp) p.navn = "klipp"; if (!RART.matcher(p.tittel).find()) l.add(p); } p = null; }
            }
            if (!l.isEmpty()) Files.write(f.toPath(), json(l).toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { android.util.Log.w("Meny", "Videokilde svarte ikke: " + e.getMessage()); }
        return les(f);
    }
    private static Nrk.Program ny(String id, String tittel, String kanal) { Nrk.Program p = new Nrk.Program(); p.type = "yt"; p.id = id; p.tittel = tittel; p.under = kanal; p.bilde = id.isEmpty() ? "" : bilde(id); return p; }
    /** Uten emneknagger, smilefjes og kanalnavnet hengt på til slutt. */
    private static String pen(String s) { return s.replaceAll("#\\S+", "").replaceAll("[\\p{So}\\p{Sk}\\p{Cn}\\p{Cs}\\uFE0F\\u200D]", "").replaceAll("\\s*\\|\\s*[^|]{0,24}\\s*$", "").replaceAll("\\s+", " ").trim(); }
    private static String bilde(String id) { return "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg"; }
    static JSONArray json(List<Nrk.Program> l) { JSONArray a = new JSONArray(); for (Nrk.Program p : l) try { a.put(p.json()); } catch (JSONException ignorert) { } return a; }
    static List<Nrk.Program> av(String s) { List<Nrk.Program> l = new ArrayList<>(); try { JSONArray a = new JSONArray(s); for (int i = 0; i < a.length(); i++) l.add(Nrk.Program.av(a.getJSONObject(i))); } catch (JSONException | NullPointerException ignorert) { } return l; }
    private static List<Nrk.Program> les(File f) { try { return av(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); } catch (IOException e) { return new ArrayList<>(); } }
    /** Alle videoene i et tema, én fra hver kilde om gangen. */
    private static List<Nrk.Program> tema(Context c, Oppsett.Video t) {
        List<List<Nrk.Program>> alle = new ArrayList<>(); for (String k : t.kilder) alle.add(kilde(c, k, false)); List<Nrk.Program> r = new ArrayList<>(); Set<String> har = new HashSet<>(); for (int i = 0; i < 50; i++) for (List<Nrk.Program> l : alle) if (i < l.size() && har.add(l.get(i).id)) r.add(l.get(i)); return r;
    }

    // --- det hun får se
    static List<Nrk.Program> rad(Context c, Oppsett.Video t) { return nyeForst(c, tema(c, t)); }
    static List<Nrk.Program> likt(Context c) { List<Nrk.Program> l = av(smak(c).getString("likt", "[]")); Collections.reverse(l); return l; }
    /** Åpner videoen, og resten av raden kommer etter. */
    static void spill(Context c, List<Nrk.Program> l, int nr) {
        Nrk.Program p = l.get(nr); boolean k = p.navn.equals("klipp"); List<Nrk.Program> r = new ArrayList<>(); int n = 0; for (int i = Math.max(0, nr - 20); i < Math.min(l.size(), nr + 60); i++) if (l.get(i).navn.equals("klipp") == k) { if (i == nr) n = r.size(); r.add(l.get(i)); }
        try { c.startActivity(new Intent(c, k ? KlippActivity.class : SpillerActivity.class).putExtra("program", p.json().toString()).putExtra("liste", json(r).toString()).putExtra("nr", n)); } catch (JSONException ignorert) { }
    }
    /** De korte klippene, blandet mellom kanalene. Kanaler hun blir på, kommer oftere. Kalles utenfor hovedtråden. */
    static List<Nrk.Program> klipp(Context c) {
        Map<String, String> kilder = Oppsett.les(c).klipp; SharedPreferences s = smak(c); ExecutorService e = Executors.newFixedThreadPool(5); List<Future<List<Nrk.Program>>> f = new ArrayList<>(); for (Map.Entry<String, String> x : kilder.entrySet()) f.add(e.submit(() -> { List<Nrk.Program> l = nyeForst(c, kilde(c, x.getKey(), true)); if (!x.getValue().isEmpty()) for (Nrk.Program p : l) p.under = x.getValue(); return l; }));
        List<Deque<Nrk.Program>> k = new ArrayList<>(); for (Future<List<Nrk.Program>> x : f) try { k.add(new ArrayDeque<>(x.get(25, TimeUnit.SECONDS))); } catch (Exception g) { k.add(new ArrayDeque<>()); } e.shutdownNow();
        List<Nrk.Program> r = new ArrayList<>(); Set<String> har = new HashSet<>(); Random t = new Random(); int sist = -1;
        while (r.size() < 80) { double sum = 0; double[] v = new double[k.size()]; for (int i = 0; i < v.length; i++) { v[i] = k.get(i).isEmpty() ? 0 : Math.exp(s.getFloat("klipp:" + k.get(i).peek().under, 0)) * (i == sist ? .1 : 1); sum += v[i]; } if (sum <= 0) break; double x = t.nextDouble() * sum; int i = 0; while (i < v.length - 1 && (x -= v[i]) > 0) i++; if (k.get(i).isEmpty()) continue; Nrk.Program p = k.get(i).poll(); sist = i; if (har.add(p.id)) r.add(p); }
        return r;
    }
    /** Eieren tillater ikke avspilling her. Den foreslås ikke igjen. */
    static void sperret(Context c, String id) { Set<String> x = new HashSet<>(smak(c).getStringSet("sperret", new HashSet<>())); if (x.size() < 500 && x.add(id)) smak(c).edit().putStringSet("sperret", x).apply(); }
    /** Det hun ikke har sett de siste to ukene først, litt blandet, så strømmen er ny hver gang. */
    private static List<Nrk.Program> nyeForst(Context c, List<Nrk.Program> l) { SharedPreferences s = smak(c); long na = System.currentTimeMillis(); List<Nrk.Program> ny = new ArrayList<>(), gammel = new ArrayList<>(); Set<String> nei = s.getStringSet("sperret", new HashSet<>()); for (Nrk.Program p : l) if (!nei.contains(p.id)) (na - s.getLong("sett:" + p.id, 0) > 14 * DOGN ? ny : gammel).add(p); for (int i = 0; i < ny.size(); i += 6) Collections.shuffle(ny.subList(i, Math.min(ny.size(), i + 6))); ny.addAll(gammel); return ny; }

    /** Hun gikk videre: ble hun på klippet, liker hun kanalen, og blar hun fort forbi, gjør hun ikke det. */
    static void videre(Context c, Nrk.Program p, long sekunder) {
        SharedPreferences s = smak(c); SharedPreferences.Editor e = s.edit(); if (sekunder >= 3) e.putLong("sett:" + p.id, System.currentTimeMillis());
        if (p.navn.equals("klipp")) { String n = "klipp:" + p.under; float f = sekunder >= 20 ? .2f : sekunder >= 10 ? .08f : sekunder < 4 ? -.12f : 0; e.putFloat(n, Math.max(-1.5f, Math.min(1.5f, s.getFloat(n, 0) * .98f + f))); }
        long na = System.currentTimeMillis(); for (Map.Entry<String, ?> x : s.getAll().entrySet()) if (x.getKey().startsWith("tema:") || x.getKey().startsWith("sett:") && x.getValue() instanceof Long && na - (Long) x.getValue() > 60 * DOGN) e.remove(x.getKey()); e.apply();
    }
    static boolean liker(Context c, String id) { for (Nrk.Program p : av(smak(c).getString("likt", "[]"))) if (p.id.equals(id)) return true; return false; }
    static boolean lik(Context c, Nrk.Program p) { List<Nrk.Program> l = av(smak(c).getString("likt", "[]")); boolean fjernet = l.removeIf(x -> x.id.equals(p.id)); if (!fjernet) l.add(p); if (l.size() > 200) l.remove(0); smak(c).edit().putString("likt", json(l).toString()).apply(); if (!fjernet) for (int i = 0; i < 3; i++) videre(c, p, 90); return !fjernet; }

    // --- søk
    static boolean kanSokeAlt(Context c) { return !Lokalt.les(c).optString("ytNokkel").isEmpty(); }
    static List<Nrk.Program> sok(Context c, String q) {
        String n = Lokalt.les(c).optString("ytNokkel"); if (!n.isEmpty()) { File f = new File(c.getCacheDir(), "ytsok-" + Integer.toHexString(q.toLowerCase(Locale.ROOT).hashCode()) + ".json"); if (System.currentTimeMillis() - f.lastModified() < DOGN) return les(f);
            try {
                JSONArray a = new JSONObject(new String(Nyheter.last("https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=25&videoEmbeddable=true&safeSearch=strict&regionCode=NO&relevanceLanguage=no&q=" + java.net.URLEncoder.encode(q, "UTF-8") + "&key=" + n, 1_000_000), StandardCharsets.UTF_8)).getJSONArray("items"); List<Nrk.Program> l = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) { JSONObject s = a.getJSONObject(i).getJSONObject("snippet"); String id = a.getJSONObject(i).getJSONObject("id").optString("videoId"); if (!id.matches("[A-Za-z0-9_-]{11}") || s.optString("liveBroadcastContent").equals("upcoming")) continue; Nrk.Program p = ny(id, android.text.Html.fromHtml(s.optString("title"), 0).toString(), android.text.Html.fromHtml(s.optString("channelTitle"), 0).toString()); p.navn = "sok"; l.add(p); }
                Files.write(f.toPath(), json(l).toString().getBytes(StandardCharsets.UTF_8)); return l;
            } catch (IOException | JSONException e) { android.util.Log.w("Meny", "Videosøk svarte ikke: " + e.getClass().getSimpleName()); } // aldri adressen: nøkkelen står i den
        }
return finn(c, q, 24); }
    private static volatile Map<String, Nrk.Program> kjente = Collections.emptyMap(); private static volatile List<Emner.Emne> emner = Collections.emptyList();
    /** Alle videoene familien har valgt, klare for søk mens hun skriver. Kalles utenfor hovedtråden. */
    static void klargjor(Context c) { Map<String, Nrk.Program> m = new LinkedHashMap<>(); List<Emner.Emne> l = new ArrayList<>(); for (Oppsett.Video v : Oppsett.les(c).video) for (Nrk.Program p : tema(c, v)) if (m.putIfAbsent(p.id, p) == null) { Emner.Emne e = new Emner.Emne(); e.tittel = p.tittel; e.om = p.under; e.type = "yt"; e.id = p.id; e.n = Emner.norm(p.tittel); e.o = Emner.norm(v.navn + " " + p.under); e.les = 3.6f; l.add(e); } kjente = m; emner = l; }
    static List<Nrk.Program> finn(Context c, String q, int antall) { if (emner.isEmpty()) klargjor(c); List<Nrk.Program> r = new ArrayList<>(); for (Emner.Treff t : Emner.finn(emner, Emner.norm(q), antall, Collections.emptySet())) r.add(kjente.get(t.e.id)); return r;
    }
}
