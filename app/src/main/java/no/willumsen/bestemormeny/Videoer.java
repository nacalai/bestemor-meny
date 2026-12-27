package no.willumsen.bestemormeny;

import android.content.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Videoene fra kanaler og spillelister familien har valgt, blandet til en strøm som lærer hva hun liker. Alt huskes bare på nettbrettet.
 * Søk går mot YouTubes offisielle grensesnitt med familiens egen nøkkel. Uten nøkkel søkes det blant videoene som alt er hentet.
 */
final class Videoer {
    private Videoer() { }
    private static final java.util.regex.Pattern RART = java.util.regex.Pattern.compile("(?i)\\bhow to\\b|MSFS|simulator|competition|giveaway|ambush|kill|attack|#"); // passer ikke å få servert uten å ha bedt om det
    static final int FOR_DEG = -1, LIKT = -2; private static final long DOGN = 86_400_000L;
    private static SharedPreferences smak(Context c) { return c.getSharedPreferences("videosmak", Context.MODE_PRIVATE); }

    // --- hente
    private static List<Nrk.Program> kilde(Context c, String k) {
        if (!k.matches("(UC|PL)[A-Za-z0-9_-]{10,40}")) return new ArrayList<>(); File f = new File(c.getCacheDir(), "yt-" + k + ".json");
        if (System.currentTimeMillis() - f.lastModified() > 6 * 3600_000L) try {
            List<Nrk.Program> l = new ArrayList<>(); org.xmlpull.v1.XmlPullParser x = android.util.Xml.newPullParser(); x.setFeature(org.xmlpull.v1.XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
            x.setInput(new ByteArrayInputStream(Nyheter.last("https://www.youtube.com/feeds/videos.xml?" + (k.startsWith("UC") ? "channel_id=" : "playlist_id=") + k, 2_000_000)), "UTF-8"); Nrk.Program p = null; boolean kort = false;
            for (int e = x.next(); e != org.xmlpull.v1.XmlPullParser.END_DOCUMENT; e = x.next()) {
                String n = x.getName(); if (e == org.xmlpull.v1.XmlPullParser.START_TAG) { if (n.equals("entry")) { p = ny("", "", ""); kort = false; } else if (p != null) switch (n) { case "yt:videoId": p.id = x.nextText().trim(); p.bilde = bilde(p.id); break; case "title": p.tittel = x.nextText().trim(); break; case "name": p.under = x.nextText().trim(); break; case "link": kort = String.valueOf(x.getAttributeValue(null, "href")).contains("/shorts/"); break; default: } }
                else if (e == org.xmlpull.v1.XmlPullParser.END_TAG && n.equals("entry") && p != null) { if (!kort && p.id.matches("[A-Za-z0-9_-]{11}") && !p.tittel.isEmpty() && !p.tittel.equals("Private video") && !p.tittel.equals("Deleted video")) l.add(p); p = null; }
            }
            if (!l.isEmpty()) Files.write(f.toPath(), json(l).toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { android.util.Log.w("Meny", "Videokilde svarte ikke: " + e.getMessage()); }
        return les(f);
    }
    private static Nrk.Program ny(String id, String tittel, String kanal) { Nrk.Program p = new Nrk.Program(); p.type = "yt"; p.id = id; p.tittel = tittel; p.under = kanal; p.bilde = id.isEmpty() ? "" : bilde(id); return p; }
    private static String bilde(String id) { return "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg"; }
    static JSONArray json(List<Nrk.Program> l) { JSONArray a = new JSONArray(); for (Nrk.Program p : l) try { a.put(p.json()); } catch (JSONException ignorert) { } return a; }
    static List<Nrk.Program> av(String s) { List<Nrk.Program> l = new ArrayList<>(); try { JSONArray a = new JSONArray(s); for (int i = 0; i < a.length(); i++) l.add(Nrk.Program.av(a.getJSONObject(i))); } catch (JSONException | NullPointerException ignorert) { } return l; }
    private static List<Nrk.Program> les(File f) { try { return av(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); } catch (IOException e) { return new ArrayList<>(); } }
    /** Alle videoene i et tema, én fra hver kilde om gangen. */
    private static List<Nrk.Program> tema(Context c, Oppsett.Video t) {
        List<List<Nrk.Program>> alle = new ArrayList<>(); for (String k : t.kilder) alle.add(kilde(c, k)); List<Nrk.Program> r = new ArrayList<>(); Set<String> har = new HashSet<>(); for (int i = 0; i < 50; i++) for (List<Nrk.Program> l : alle) if (i < l.size() && har.add(l.get(i).id)) r.add(l.get(i)); return r;
    }

    // --- strømmen
    /** Kalles utenfor hovedtråden. Temanummeret legges i sesong, så vi vet hva hun likte. */
    static List<Nrk.Program> strom(Context c, int valgt) {
        List<Oppsett.Video> temaer = Oppsett.les(c).video; SharedPreferences s = smak(c); if (valgt == LIKT) { List<Nrk.Program> l = av(s.getString("likt", "[]")); Collections.reverse(l); return l; }
        if (valgt >= 0) return valgt < temaer.size() ? nyeForst(c, merk(tema(c, temaer.get(valgt)), valgt)) : new ArrayList<>();
        ExecutorService e = Executors.newFixedThreadPool(5); List<Future<List<Nrk.Program>>> f = new ArrayList<>(); for (int i = 0; i < temaer.size(); i++) { final int n = i; f.add(e.submit(() -> nyeForst(c, merk(tema(c, temaer.get(n)), n)))); }
        List<Deque<Nrk.Program>> k = new ArrayList<>(); for (Future<List<Nrk.Program>> x : f) try { k.add(new ArrayDeque<>(x.get(25, TimeUnit.SECONDS))); } catch (Exception g) { k.add(new ArrayDeque<>()); } e.shutdownNow();
        List<Nrk.Program> r = new ArrayList<>(); Set<String> har = new HashSet<>(); Random t = new Random(); int sist = -1;
        while (r.size() < 60) { double sum = 0; double[] v = new double[k.size()]; for (int i = 0; i < v.length; i++) { v[i] = k.get(i).isEmpty() ? 0 : Math.exp(temaer.get(i).vekt + Math.max(-2, Math.min(2, s.getFloat("tema:" + temaer.get(i).navn, 0)))) * (i == sist ? .15 : 1); sum += v[i]; } if (sum <= 0) break; double x = t.nextDouble() * sum; int i = 0; while (i < v.length - 1 && (x -= v[i]) > 0) i++; if (k.get(i).isEmpty()) continue; Nrk.Program p = k.get(i).poll(); sist = i; if (!RART.matcher(p.tittel).find() && har.add(p.id)) r.add(p); }
        return r;
    }
    /** Eieren tillater ikke avspilling her. Den foreslås ikke igjen. */
    static void sperret(Context c, String id) { Set<String> x = new HashSet<>(smak(c).getStringSet("sperret", new HashSet<>())); if (x.size() < 500 && x.add(id)) smak(c).edit().putStringSet("sperret", x).apply(); }
    private static List<Nrk.Program> merk(List<Nrk.Program> l, int tema) { for (Nrk.Program p : l) p.sesong = tema; return l; }
    /** Det hun ikke har sett de siste to ukene først, litt blandet, så strømmen er ny hver gang. */
    private static List<Nrk.Program> nyeForst(Context c, List<Nrk.Program> l) { SharedPreferences s = smak(c); long na = System.currentTimeMillis(); List<Nrk.Program> ny = new ArrayList<>(), gammel = new ArrayList<>(); Set<String> nei = s.getStringSet("sperret", new HashSet<>()); for (Nrk.Program p : l) if (!nei.contains(p.id)) (na - s.getLong("sett:" + p.id, 0) > 14 * DOGN ? ny : gammel).add(p); for (int i = 0; i < ny.size(); i += 6) Collections.shuffle(ny.subList(i, Math.min(ny.size(), i + 6))); ny.addAll(gammel); return ny; }

    /** Hun gikk videre: ble hun lenge, liker hun temaet, og blar hun fort forbi, gjør hun ikke det. */
    static void videre(Context c, Nrk.Program p, long sekunder) {
        SharedPreferences s = smak(c); SharedPreferences.Editor e = s.edit().putLong("sett:" + p.id, System.currentTimeMillis()); List<Oppsett.Video> t = Oppsett.les(c).video;
        if (p.sesong >= 0 && p.sesong < t.size() && !p.navn.equals("sok")) { String n = "tema:" + t.get(p.sesong).navn; float f = sekunder >= 90 ? .35f : sekunder >= 30 ? .12f : sekunder < 8 ? -.15f : 0; e.putFloat(n, Math.max(-2, Math.min(2, s.getFloat(n, 0) * .98f + f))); }
        long na = System.currentTimeMillis(); for (Map.Entry<String, ?> x : s.getAll().entrySet()) if (x.getKey().startsWith("sett:") && x.getValue() instanceof Long && na - (Long) x.getValue() > 60 * DOGN) e.remove(x.getKey()); e.apply();
    }
    static boolean liker(Context c, String id) { for (Nrk.Program p : av(smak(c).getString("likt", "[]"))) if (p.id.equals(id)) return true; return false; }
    static boolean harLikt(Context c) { return smak(c).getString("likt", "[]").length() > 4; }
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
        List<Nrk.Program> r = new ArrayList<>(); Set<String> har = new HashSet<>(); String[] ord = q.toLowerCase(Locale.ROOT).split("\\s+"); List<Oppsett.Video> t = Oppsett.les(c).video;
        for (int i = 0; i < t.size(); i++) { boolean helt = t.get(i).navn.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT)); for (Nrk.Program p : merk(tema(c, t.get(i)), i)) { String s = (p.tittel + " " + p.under).toLowerCase(Locale.ROOT); boolean alle = true; for (String o : ord) if (!s.contains(o)) alle = false; if ((alle || helt) && har.add(p.id)) r.add(p); } } return r;
    }
}
