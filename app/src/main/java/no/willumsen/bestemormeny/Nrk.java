package no.willumsen.bestemormeny;

import android.content.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.*;
import java.util.*;
import org.json.*;

/** Program, sendeplan og framdrift. Framdriften lagres bare på nettbrettet. */
final class Nrk {
    static final class Program {
        String type = "program", id = "", serie = "", navn = "", tittel = "", under = "", bilde = "", om = ""; int sesong; long sek, sett, start, slutt; boolean ferdig, neste;
        JSONObject json() throws JSONException { return new JSONObject().put("type", type).put("id", id).put("serie", serie).put("navn", navn).put("tittel", tittel).put("under", under).put("bilde", bilde).put("sek", sek).put("sett", sett).put("ferdig", ferdig).put("neste", neste); }
        static Program av(JSONObject o) { Program p = new Program(); p.type = o.optString("type"); p.id = o.optString("id"); p.serie = o.optString("serie"); p.navn = o.optString("navn"); p.neste = o.optBoolean("neste"); p.tittel = o.optString("tittel"); p.under = o.optString("under"); p.bilde = o.optString("bilde"); p.sek = o.optLong("sek"); p.sett = o.optLong("sett"); p.ferdig = o.optBoolean("ferdig"); return p; }
    }
    static final class Serie { String tittel = ""; boolean nyestForst; List<Program> episoder = new ArrayList<>(); int forsteSiste; Info info = new Info();
        /** Sesongene som har noe å se, den nyeste først. */
        List<Integer> sesonger() { TreeSet<Integer> r = new TreeSet<>(Comparator.reverseOrder()); for (Program p : episoder) if (p.sesong > 0) r.add(p.sesong); return new ArrayList<>(r); } }
    /** Det NRK forteller om en serie eller en film. */
    static final class Info { String tittel = "", om = "", sjanger = "", bakgrunn = "", til = ""; boolean tilgjengelig = true; List<String> fakta = new ArrayList<>(); List<String[]> medvirkende = new ArrayList<>(); }
    static final String[][] TEMAER = {{"natur", "Natur"}, {"dokumentar", "Dokumentar"}, {"drama-serier", "Serier"}, {"film", "Film"}, {"reise", "Reise"}, {"nrk-arkivet", "Gamle skatter"},
        {"show-og-underholdning", "Underholdning"}, {"humor", "Humor"}, {"musikk", "Musikk"}, {"mat", "Mat"}, {"dyr", "Dyr"}, {"hjem-interior-og-design", "Hus og hjem"}, {"nyheter", "Nyheter"}, {"sport", "Sport"},
        {"konkurranser-og-reality-tv", "Konkurranser"}, {"kunst-og-scene", "Kunst og scene"}, {"kropp-og-helse", "Kropp og helse"}, {"samisk", "Samisk"}};
    static final String[][] RADIOTEMAER = {{"dokumentar", "Dokumentar"}, {"hoerespill", "Hørespill"}, {"musikk", "Musikk"}, {"kultur", "Kultur og samfunn"}, {"humor", "Humor og prat"}, {"sport", "Sport"}};
    private static final Map<String, String> RADIONAVN = Map.of("p1pluss", "P1+", "klassisk", "Klassisk", "folkemusikk", "Folkemusikk", "jazz", "Jazz", "alltid_nyheter", "Nyheter", "p3musikk", "P3 Musikk", "sport", "Sport", "sapmi", "Sápmi");
    private static final String API = "https://psapi.nrk.no";

    private static String hent(Context c, String sti, long alder) throws IOException {
        File f = new File(c.getCacheDir(), "nrk-" + sti.replaceAll("[^A-Za-z0-9]", "_") + ".json");
        if (System.currentTimeMillis() - f.lastModified() > alder) try {
            byte[] d = Nyheter.last(API + sti, 8_000_000);
            Files.write(f.toPath(), d); return new String(d, StandardCharsets.UTF_8);
        } catch (IOException e) { if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 3 * 86_400_000L) throw e; }
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }
    private static String bilde(JSONArray a, String url, String bredde) {
        String r = ""; int b = 0;
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i); if (o == null) continue; int w = o.optInt(bredde);
            if (r.isEmpty() || (b < 500 ? w > b : w >= 500 && w < b)) { r = o.optString(url); b = w; }
        }
        return r;
    }
    private static long sek(String iso) { try { return Duration.parse(iso).getSeconds(); } catch (RuntimeException e) { return 0; } }
    static String minutter(long s) { long m = Math.max(1, Math.round(s / 60.0)); return m < 60 ? m + " min" : m / 60 + " t" + (m % 60 == 0 ? "" : " " + m % 60 + " min"); }

    /** Det NRK selv løfter fram på forsiden akkurat nå. Navnene er NRKs egne og skifter gjennom året. */
    static List<Program> aktuelt(Context c) throws IOException, JSONException {
        JSONArray s = new JSONObject(hent(c, "/tv/pages/frontpage", 30 * 60_000L)).getJSONArray("sections"); List<Program> r = new ArrayList<>();
        for (int i = 0; i < s.length() && r.size() < 4; i++) {
            JSONObject inn = s.getJSONObject(i).optJSONObject("included"); String t = inn == null ? "" : inn.optString("title").trim(); if (t.isEmpty() || t.toLowerCase(Locale.ROOT).contains("logg deg")) continue;
            List<Program> l = side(c, "frontpage#" + inn.optString("title")); if (l.size() < 6) continue;
            Program p = new Program(); p.type = "tema"; p.id = "frontpage#" + inn.optString("title"); p.tittel = t.equals("Anbefalt") ? "Anbefalt nå" : t; p.bilde = l.get(0).bilde; r.add(p);
        }
        return r;
    }
    static List<Program> side(Context c, String id) throws IOException, JSONException {
        int skille = id.indexOf('#'); String bare = skille < 0 ? null : id.substring(skille + 1); if (skille >= 0) id = id.substring(0, skille); // "frontpage#Gledelig jul": bare den delen av siden
        JSONArray s = new JSONObject(hent(c, "/tv/pages/" + id, 30 * 60_000L)).getJSONArray("sections");
        List<Program> r = new ArrayList<>(); Set<String> sett = new HashSet<>();
        for (int i = 0; i < s.length(); i++) {
            JSONObject inn = s.getJSONObject(i).optJSONObject("included"); JSONArray p = inn == null || bare != null && !bare.equals(inn.optString("title")) ? null : inn.optJSONArray("plugs");
            if (p != null) plugger(p, r, sett);
        }
        return r;
    }
    /** Hyllene NRK selv deler et tema inn i, for eksempel «Krim» og «Norske serier». Enkeltkort uten hylle samles under «Utvalgt». */
    static LinkedHashMap<String, List<Program>> hyller(Context c, String id) throws IOException, JSONException {
        JSONArray s = new JSONObject(hent(c, "/tv/pages/" + id, 30 * 60_000L)).getJSONArray("sections"); LinkedHashMap<String, List<Program>> r = new LinkedHashMap<>(); List<Program> utvalgt = new ArrayList<>(); Set<String> ut = new HashSet<>();
        for (int i = 0; i < s.length(); i++) {
            JSONObject inn = s.getJSONObject(i).optJSONObject("included"); JSONArray p = inn == null ? null : inn.optJSONArray("plugs"); if (p == null) continue; String t = tom(inn, "title"); List<Program> l = new ArrayList<>(); plugger(p, t.isEmpty() ? utvalgt : l, t.isEmpty() ? ut : new HashSet<>());
            if (t.isEmpty() || t.toLowerCase(Locale.ROOT).contains("logg deg") || l.size() < 3) continue; if (!r.containsKey(t)) r.put(t, l);
        }
        if (utvalgt.size() >= 4) { LinkedHashMap<String, List<Program>> x = new LinkedHashMap<>(); x.put("Utvalgt", utvalgt); x.putAll(r); return x; } return r;
    }
    private static void plugger(JSONArray p, List<Program> r, Set<String> sett) throws JSONException {
            for (int k = 0; k < p.length(); k++) {
                JSONObject x = p.getJSONObject(k), v = x.optJSONObject("displayContractContent"); String t = x.optString("targetType");
                JSONObject m = x.optJSONObject(t); if (m == null || v == null) continue;
                Program q = new Program();
                if (t.equals("series")) { q.type = "serie"; q.id = q.serie = m.optString("seriesId"); q.under = "Serie"; }
                else if (t.equals("episode") && !sett.add("serie:" + m.optString("seriesId"))) continue;
                else if (t.equals("episode") || t.equals("standaloneProgram")) { q.id = m.optString("programId"); q.serie = m.optString("seriesId"); q.sek = sek(m.optString("duration")); q.under = q.sek > 0 ? minutter(q.sek) : ""; }
                else continue;
                q.tittel = v.optString("contentTitle");
                JSONObject b = v.optJSONObject("displayContractImage"); if (b == null) b = v.optJSONObject("fallbackImage");
                if (b != null) q.bilde = bilde(b.optJSONArray("webImages"), "uri", "width");
                if (!q.id.isEmpty() && !q.tittel.isEmpty() && sett.add(q.id)) r.add(q);
            }
    }

    /** Podkaster fra en side i NRK Radio. Enkeltepisoder blir til podkasten de hører til. */
    static List<Program> podkaster(Context c, String side) throws IOException, JSONException {
        JSONArray s = new JSONObject(hent(c, "/radio/pages/" + side, 60 * 60_000L)).getJSONArray("sections");
        List<Program> r = new ArrayList<>(); Set<String> sett = new HashSet<>();
        for (int i = 0; i < s.length(); i++) {
            JSONObject inn = s.getJSONObject(i).optJSONObject("included"); JSONArray p = inn == null ? null : inn.optJSONArray("plugs");
            for (int k = 0; p != null && k < p.length(); k++) {
                JSONObject x = p.getJSONObject(k), l = x.optJSONObject("_links"); String t = x.optString("type"), sti = l == null ? "" : l.optString("podcast"); JSONObject m = x.optJSONObject(t);
                if (m == null || !sti.startsWith("/podcasts/")) continue;
                Program q = new Program(); q.type = "podkast"; q.id = q.serie = sti.substring(10); q.under = "Podkast"; q.bilde = m.optString("imageUrl");
                JSONObject n = t.equals("podcast") ? m.optJSONObject("titles") : m.optJSONObject("podcast") == null ? null : m.getJSONObject("podcast").optJSONObject("titles"); if (n == null) continue;
                q.tittel = n.optString("subtitle").isEmpty() || !t.equals("podcast") || n.optString("subtitle").length() > 45 ? n.optString("title") : n.optString("subtitle");
                if (q.id.matches("[A-Za-z0-9_-]+") && !q.tittel.isEmpty() && sett.add(q.id)) r.add(q);
            }
        }
        return r;
    }
    /** Podkast, eller en gammel radioserie når navnet begynner med «s~». De siste høres fra begynnelsen. */
    static Serie podkast(Context c, String id) throws IOException, JSONException {
        boolean gammel = id.startsWith("s~"); JSONArray a = new JSONObject(hent(c, "/radio/catalog/" + (gammel ? "series/" + id.substring(2) : "podcast/" + id) + "/episodes?page=1&pageSize=50", 30 * 60_000L)).getJSONObject("_embedded").getJSONArray("episodes");
        Serie r = new Serie(); r.nyestForst = !gammel;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i), n = x.optJSONObject("titles"), t = x.optJSONObject("availability"); if (n == null || t != null && !t.optString("status", "available").equals("available")) continue;
            Program p = new Program(); p.type = "episode"; p.id = x.optString("episodeId"); p.serie = id; p.tittel = n.optString("title"); p.sek = x.optLong("durationInSeconds"); if (p.sek == 0) p.sek = sek(x.optString("duration"));
            p.under = p.sek > 0 ? minutter(p.sek) : ""; p.bilde = bilde(x.optJSONArray("image"), "url", "width"); if (!p.id.isEmpty()) r.episoder.add(p);
        }
        return r;
    }
    static Program radio(Context c, String id) {
        Program p = kanal(c, id); p.type = "radio"; p.tittel = RADIONAVN.getOrDefault(id, id.startsWith("p1_") ? "P1" : id.toUpperCase(Locale.ROOT));
        if (p.bilde.isEmpty()) try { p.bilde = bilde(new JSONObject(hent(c, "/playback/metadata/channel/" + id, 86_400_000L)).getJSONObject("preplay").getJSONObject("poster").getJSONArray("images"), "url", "pixelWidth"); } catch (IOException | JSONException ignorert) { }
        return p;
    }
    static String lydadresse(Program p) throws IOException, JSONException {
        JSONObject o = new JSONObject(new String(Nyheter.last(API + "/playback/manifest/" + (p.type.equals("radio") ? "channel/" : p.serie.startsWith("s~") ? "program/" : "podcast/") + p.id, 500_000), StandardCharsets.UTF_8));
        String u = o.getJSONObject("playable").getJSONArray("assets").getJSONObject(0).getString("url"); if (!u.startsWith("https://")) throw new IOException("Uventet lydadresse"); return u;
    }

    private static String tom(JSONObject o, String k) { return o.isNull(k) ? "" : o.optString(k).trim(); }
    /** Minste bilde som er skarpt nok til å fylle skjermen. */
    private static String stort(JSONArray a) { String r = ""; int b = 0; for (int i = 0; a != null && i < a.length(); i++) { JSONObject o = a.optJSONObject(i); int w = o == null ? 0 : o.optInt("width"); if (w > 0 && (b < 900 ? w > b : w >= 900 && w < b)) { r = o.optString("url"); b = w; } } return r; }
    static Info film(Context c, String id) throws IOException, JSONException {
        JSONObject o = new JSONObject(hent(c, "/tv/catalog/programs/" + id, 60 * 60_000L)), p = o.getJSONObject("programInformation"), m = o.optJSONObject("moreInformation"), t = p.optJSONObject("titles"), a = p.optJSONObject("availability"); Info r = new Info();
        if (t != null) { r.tittel = t.optString("title"); r.om = tom(t, "subtitle"); } if (a != null) r.tilgjengelig = a.optString("status").equals("available"); r.bakgrunn = stort(o.optJSONArray("backdropImage")); if (r.bakgrunn.isEmpty()) r.bakgrunn = stort(p.optJSONArray("image"));
        if (m != null) {
            JSONObject k = m.optJSONObject("category"), l = m.optJSONObject("duration"), g = m.optJSONObject("legalAge"), u = m.optJSONObject("usageRights"); if (k != null) r.sjanger = k.optString("displayValue"); if (m.optInt("productionYear") > 1900) r.fakta.add(String.valueOf(m.optInt("productionYear"))); if (l != null && l.optLong("seconds") > 0) r.fakta.add(minutter(l.optLong("seconds")));
            g = g == null ? null : g.optJSONObject("body"); g = g == null ? null : g.optJSONObject("rating"); if (g != null && g.optString("displayValue").matches("\\d+ år")) r.fakta.add("Fra " + g.optString("displayValue")); u = u == null ? null : u.optJSONObject("to");
            // Fristen nevnes bare når den er nær.
            if (u != null) try { OffsetDateTime til = OffsetDateTime.parse(u.optString("date")); if (til.isBefore(OffsetDateTime.now().plusDays(45))) r.til = til.minusMinutes(1).atZoneSameInstant(ZoneId.of("Europe/Oslo")).format(java.time.format.DateTimeFormatter.ofPattern("d. MMMM", new Locale("nb", "NO"))); } catch (java.time.DateTimeException ignorert) { }
        }
        JSONArray b = o.optJSONArray("contributors"); for (int i = 0; b != null && i < b.length(); i++) { JSONObject x = b.optJSONObject(i); JSONArray n = x == null ? null : x.optJSONArray("name"); if (n == null) continue; List<String> l = new ArrayList<>(); for (int j = 0; j < n.length(); j++) l.add(n.optString(j)); if (!l.isEmpty()) r.medvirkende.add(new String[]{x.optString("role"), String.join(", ", l)}); }
        return r;
    }
    /** Nyhetssendingene hun kjenner, den siste av hver. */
    static final List<String> SENDINGER = Arrays.asList("dagsrevyen", "distriktsnyheter-nordnytt", "kveldsnytt", "dagsrevyen-21", "debatten");
    static List<Program> nyheter(Context c) { List<Program> r = new ArrayList<>(); for (String id : SENDINGER) try { Serie s = serie(c, id); if (s.episoder.isEmpty()) continue; Program p = s.episoder.get(0); p.navn = s.tittel.replace("Distriktsnyheter ", ""); r.add(p); } catch (IOException | JSONException e) { android.util.Log.w("Meny", id + ": " + e.getMessage()); } return r; }
    static List<Program> sok(Context c, String q) throws IOException, JSONException {
        JSONArray a = new JSONObject(hent(c, "/search?pageSize=24&q=" + java.net.URLEncoder.encode(q, "UTF-8"), 60 * 60_000L)).getJSONArray("hits"); List<Program> r = new ArrayList<>(); Set<String> har = new HashSet<>();
        for (int i = 0; i < a.length(); i++) { JSONObject x = a.getJSONObject(i), h = x.optJSONObject("hit"); String t = x.optString("type"); if (h == null || !h.optBoolean("hasRights", true) || !h.optString("sourceMedium", "tv").equals("tv")) continue; Program p = new Program(); p.id = h.optString("id"); p.tittel = h.optString("title"); if (t.equals("serie")) { p.type = "serie"; p.serie = p.id; } JSONObject b = h.optJSONObject("image"); if (b != null) p.bilde = bilde(b.optJSONArray("webImages"), "imageUrl", "pixelWidth"); if (!p.id.isEmpty() && !p.tittel.isEmpty() && har.add(p.id)) r.add(p); }
        return r;
    }
    /** NRKs egne forslag til hva som ligner. */
    static List<Program> lignende(Context c, String id) throws IOException, JSONException {
        JSONArray a = new JSONObject(hent(c, "/tv/recommendations/" + id, 6 * 3600_000L)).getJSONObject("_embedded").getJSONArray("recommendations"); List<Program> r = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i); String type = x.optString("type"); JSONObject m = x.optJSONObject(type); if (m == null || !type.equals("series") && !type.equals("program")) continue;
            Program p = new Program(); p.id = m.optString("id"); if (type.equals("series")) { p.type = "serie"; p.serie = p.id; } JSONObject t = m.optJSONObject("titles"), b = m.optJSONObject("image"); if (t != null) p.tittel = t.optString("title"); if (b != null) p.bilde = bilde(b.optJSONArray("webImages"), "uri", "width");
            if (!p.id.isEmpty() && !p.tittel.isEmpty() && !p.tittel.startsWith("TRAILER")) r.add(p);
        }
        return r;
    }
    /** Episoden hun skal se nå: den hun er midt i, eller den etter siste ferdige. -1 hvis hun ikke har begynt. */
    static int nesteAv(Context c, Serie s) {
        long sist = 0; int r = -1; SharedPreferences l = lager(c, false);
        for (int i = 0; i < s.episoder.size(); i++) try { String x = l.getString(s.episoder.get(i).id, null); if (x == null) continue; JSONObject o = new JSONObject(x); if (o.optLong("tid") > sist) { sist = o.optLong("tid"); r = o.optBoolean("ferdig") ? s.nyestForst ? Math.max(0, i - 1) : Math.min(i + 1, s.episoder.size() - 1) : i; } } catch (JSONException ignorert) { }
        return r;
    }

    static Serie serie(Context c, String id) throws IOException, JSONException {
        JSONObject o = new JSONObject(hent(c, "/tv/catalog/series/" + id, 30 * 60_000L)), e = o.getJSONObject("_embedded");
        String type = o.optString("seriesType"); Serie r = new Serie(); r.nyestForst = !type.equals("sequential");
        JSONObject hoved = o.optJSONObject(type), titler = hoved == null ? null : hoved.optJSONObject("titles"); if (titler != null) { r.tittel = titler.optString("title"); r.info.om = tom(titler, "subtitle"); }
        r.info.tittel = r.tittel; if (hoved != null) { JSONObject k = hoved.optJSONObject("category"); if (k != null) r.info.sjanger = k.optString("name"); r.info.bakgrunn = stort(hoved.optJSONArray("backdropImage")); if (r.info.bakgrunn.isEmpty()) r.info.bakgrunn = stort(hoved.optJSONArray("image")); }
        JSONArray sesonger = e.optJSONArray("seasons");
        if (r.nyestForst && e.has("instalments")) leggTil(r, id, e.getJSONObject("instalments").getJSONObject("_embedded").getJSONArray("instalments"), "", 0);
        else for (int i = 0; sesonger != null && i < sesonger.length(); i++) {
            JSONObject x = sesonger.getJSONObject(i).optJSONObject("_embedded"); JSONArray ep = x == null ? null : x.optJSONArray("episodes"); if (ep == null) continue;
            r.forsteSiste = r.episoder.size(); String rent = stort(sesonger.getJSONObject(i).optJSONArray("backdropImage")); if (!rent.isEmpty()) r.info.bakgrunn = rent; // uten serienavnet skrevet i bildet
            leggTil(r, id, ep, sesonger.length() > 1 ? "Sesong " + sesonger.getJSONObject(i).optInt("sequenceNumber", i + 1) + ", " : "", sesonger.length() > 1 ? sesonger.getJSONObject(i).optInt("sequenceNumber", i + 1) : 0);
        }
        // Lange dokumentarserier begynner på nyeste sesong, dramaserier fra start.
        if (sesonger == null || sesonger.length() <= 6 || r.nyestForst) r.forsteSiste = 0;
        return r;
    }
    private static void leggTil(Serie r, String serie, JSONArray ep, String sesong, int nr) {
        for (int i = 0; i < ep.length(); i++) {
            JSONObject x = ep.optJSONObject(i); if (x == null) continue;
            JSONObject t = x.optJSONObject("availability"); if (t == null || !t.optString("status").equals("available")) continue;
            Program p = new Program(); p.id = x.optString("prfId"); p.serie = serie; p.sek = x.optLong("durationInSeconds"); if (p.sek == 0) p.sek = sek(x.optString("duration"));
            JSONObject n = x.optJSONObject("titles"); if (n != null) { p.tittel = n.optString("title"); p.om = tom(n, "subtitle"); } p.sesong = nr;
            p.under = sesong + (p.sek > 0 ? minutter(p.sek) : ""); p.bilde = bilde(x.optJSONArray("image"), "url", "width");
            if (!p.id.isEmpty()) r.episoder.add(p);
        }
    }

    /** NRK bruker både ISO og den gamle formen /Date(1798261200000+0100)/. */
    private static OffsetDateTime tid(String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/Date\\((\\d+)").matcher(s);
        return m.find() ? Instant.ofEpochMilli(Long.parseLong(m.group(1))).atZone(ZoneId.of("Europe/Oslo")).toOffsetDateTime() : OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.of("Europe/Oslo")).toOffsetDateTime();
    }
    /** Kanalen med hva som går nå og etterpå. Virker også uten sendeplan. */
    static Program kanal(Context c, String id) {
        Program p = new Program(); p.type = "kanal"; p.id = id; p.tittel = id.startsWith("nrk1") ? "NRK1" : id.equals("nrk2") ? "NRK2" : id.equals("nrk3") ? "NRK3" : id.toUpperCase(Locale.ROOT);
        try {
            JSONArray a = new JSONArray(hent(c, "/epg/" + id, 10 * 60_000L)).getJSONObject(0).getJSONArray("entries"); OffsetDateTime na = OffsetDateTime.now(); String naa = "", neste = "";
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i); OffsetDateTime s = tid(x.getString("plannedStart"));
                if (!s.isAfter(na) && s.plus(Duration.parse(x.getString("duration"))).isAfter(na)) { naa = x.getString("title"); p.start = s.toInstant().toEpochMilli(); p.slutt = s.plus(Duration.parse(x.getString("duration"))).toInstant().toEpochMilli(); JSONObject b = x.optJSONObject("image"); if (b != null) p.bilde = bilde(b.optJSONArray("webImages"), "imageUrl", "pixelWidth"); }
                else if (s.isAfter(na)) {
                    String kl = String.format(Locale.ROOT, "%02d.%02d", s.getHour(), s.getMinute()); if (naa.isEmpty()) { naa = "Klokka " + kl + ": " + x.getString("title"); JSONObject b = x.optJSONObject("image"); if (b != null) p.bilde = bilde(b.optJSONArray("webImages"), "imageUrl", "pixelWidth"); } // pause mellom to programmer
                    else neste = kl + " " + x.getString("title"); break; }
            }
            p.under = naa + (neste.isEmpty() ? "" : "\n" + neste);
        } catch (IOException | JSONException | java.time.DateTimeException e) { android.util.Log.w("Meny", "Sendeplan mangler: " + e.getMessage()); }
        return p;
    }

    /** Sekundet rulleteksten begynner, oppgitt av NRK. 0 hvis det ikke er kjent. */
    static long rulletekst(Context c, String id) {
        try { return new JSONObject(hent(c, "/playback/metadata/program/" + id, 7 * 86_400_000L)).getJSONObject("skipDialogInfo").optLong("startCreditsInSeconds"); } catch (IOException | JSONException e) { return 0; }
    }
    /** Adressen til oversikten over småbilder, tomt hvis programmet ikke har det. */
    static String smaabilder(String id) throws IOException, JSONException { JSONObject o = new JSONObject(new String(Nyheter.last(API + "/playback/manifest/program/" + id, 500_000), StandardCharsets.UTF_8)).optJSONObject("playable"); o = o == null ? null : o.optJSONObject("thumbnail2D"); String u = o == null ? "" : o.optString("url"); return u.startsWith("https://") ? u : ""; }
    /** 0 = kan spilles her, 1 = bare i NRK-appen, 2 = ikke tilgjengelig. */
    static int spillbar(String id, boolean kanal) {
        try {
            JSONObject o = new JSONObject(new String(Nyheter.last(API + "/playback/manifest/" + (kanal ? "channel/" : "program/") + id, 500_000), StandardCharsets.UTF_8));
            if (!o.optString("playability").equals("playable")) return 2;
            return o.getJSONObject("availability").optBoolean("externalEmbeddingAllowed", false) ? 0 : 1;
        } catch (IOException | JSONException e) { return 0; } // prøv likevel, spilleren gir beskjed
    }
    static Program neste(Context c, Program p) {
        if (p.serie.isEmpty()) return null;
        try { Serie s = serie(c, p.serie); if (s.nyestForst) return null; for (int i = 0; i + 1 < s.episoder.size(); i++) if (s.episoder.get(i).id.equals(p.id)) { Program n = s.episoder.get(i + 1); n.under = s.tittel; return n; } }
        catch (IOException | JSONException ignorert) { }
        return null;
    }

    // --- framdrift
    static SharedPreferences lager(Context c, boolean lyd) { return c.getSharedPreferences(lyd ? "radio" : "tv", Context.MODE_PRIVATE); }
    /** Lengre videoer hun ikke er ferdig med, den siste først. */
    static List<Program> halvsette(Context c) { List<JSONObject> l = new ArrayList<>(); for (Object v : videoer(c).getAll().values()) try { JSONObject o = new JSONObject((String) v); if (!o.optBoolean("ferdig") && o.optLong("sek") > 300 && o.optLong("sett") > 60) l.add(o); } catch (JSONException | ClassCastException ignorert) { } l.sort((a, b) -> Long.compare(b.optLong("tid"), a.optLong("tid"))); List<Program> r = new ArrayList<>(); for (JSONObject o : l.subList(0, Math.min(10, l.size()))) r.add(Program.av(o)); return r; }
    static SharedPreferences videoer(Context c) { return c.getSharedPreferences("video", Context.MODE_PRIVATE); }
    static Program sett(Context c, String id) { try { String s = lager(c, false).getString(id, null); if (s == null) s = lager(c, true).getString(id, null); if (s == null) s = videoer(c).getString(id, null); return s == null ? null : Program.av(new JSONObject(s)); } catch (JSONException e) { return null; } }
    static void lagre(Context c, Program p, long posisjon, long lengde, boolean ferdig) {
        try { p.sett = posisjon; if (lengde > 0) p.sek = lengde; p.ferdig = ferdig; p.neste = false; (p.type.equals("yt") ? videoer(c) : lager(c, p.type.equals("episode"))).edit().putString(p.id, p.json().put("tid", System.currentTimeMillis()).toString()).apply(); } catch (JSONException ignorert) { }
    }
    /** Det TV-en har vist. Skrives bare hvis det er nyere enn det nettbrettet selv vet. */
    static synchronized void fraTv(Context c, Program p, long posisjon, long lengde, boolean ferdig, long tid) {
        SharedPreferences l = p.type.equals("yt") ? videoer(c) : lager(c, p.type.equals("episode")); try { String g = l.getString(p.id, null); JSONObject f = g == null ? null : new JSONObject(g); if (f != null && f.optLong("tid") > tid) return; if (f != null && p.navn.isEmpty()) p.navn = f.optString("navn"); p.sett = posisjon; if (lengde > 0) p.sek = lengde; p.ferdig = ferdig; p.neste = false; l.edit().putString(p.id, p.json().put("tid", Math.min(tid, System.currentTimeMillis())).toString()).commit(); } catch (JSONException e) { android.util.Log.w("Meny", "Fra TV-en: " + e.getMessage()); }
    }
    /** Kopi av det hun har sett og hørt, tatt rett etter en oppdatering og før noe nytt er skrevet. De tre siste beholdes. */
    static void sikre(Context c) {
        try {
            File m = new File(c.getFilesDir(), "historikk"), til = new File(m, System.currentTimeMillis() + ""), fra = new File(c.getDataDir(), "shared_prefs"); til.mkdirs();
            for (String n : new String[]{"tv", "radio", "video", "videosmak"}) { File f = new File(fra, n + ".xml"); if (f.exists()) Files.copy(f.toPath(), new File(til, f.getName()).toPath()); }
            File[] g = m.listFiles(); if (g != null && g.length > 3) { Arrays.sort(g, Comparator.comparing(File::getName)); for (int i = 0; i < g.length - 3; i++) { File[] x = g[i].listFiles(); if (x != null) for (File y : x) y.delete(); g[i].delete(); } }
        } catch (IOException | RuntimeException e) { android.util.Log.w("Meny", "Sikkerhetskopi: " + e.getMessage()); }
    }
    private static void legg(Context c, Program p, long tid) throws JSONException { lager(c, false).edit().putString(p.id, p.json().put("tid", tid).toString()).apply(); }
    /**
     * Er hun ferdig med en episode, står neste episode klar under "Fortsett å se". Gjelder serier som går i rekkefølge, også over i neste sesong.
     * Finnes det ingen neste ennå, sjekkes det igjen etter tolv timer. Fra bakgrunnstråd. Sant hvis noe ble lagt til.
     */
    static synchronized boolean finnNeste(Context c) {
        List<JSONObject> alle = new ArrayList<>(); Set<String> serier = new HashSet<>(); boolean nytt = false; long na = System.currentTimeMillis();
        for (Object v : lager(c, false).getAll().values()) try { alle.add(new JSONObject((String) v)); } catch (JSONException | ClassCastException ignorert) { }
        alle.sort((a, b) -> Long.compare(b.optLong("tid"), a.optLong("tid")));
        for (JSONObject o : alle) {
            Program p = Program.av(o); if (p.serie.isEmpty() || !serier.add(p.serie) || !naerFerdig(p) || na - o.optLong("tid") > 60 * 86_400_000L || na - o.optLong("sjekket") < 12 * 3600_000L) continue;
            try {
                Serie s = serie(c, p.serie); Program n = null; int i = 0; while (i < s.episoder.size() && !s.episoder.get(i).id.equals(p.id)) i++;
                if (!s.nyestForst) for (i++; i < s.episoder.size() && n == null; i++) { Program x = sett(c, s.episoder.get(i).id); if (x == null || !x.ferdig) n = s.episoder.get(i); }
                if (n == null) { lager(c, false).edit().putString(p.id, o.put("sjekket", na).toString()).apply(); continue; }
                n.navn = s.tittel; Program halv = sett(c, n.id); if (halv != null && halv.sett > 0 && !halv.ferdig) { n = halv; n.navn = s.tittel; n.neste = false; } else n.neste = true; legg(c, n, o.optLong("tid") + 1); nytt = true; // det hun alt har sett av den, beholdes
            } catch (IOException | JSONException | RuntimeException e) { android.util.Log.w("Meny", "Fant ikke neste episode: " + e.getMessage()); }
        }
        return nytt;
    }
    /** Legger en serie inn under "Fortsett å se" fra en NRK-lenke, for eksempel tv.nrk.no/serie/blue-lights/sesong/1/episode/2. De tidligere episodene regnes som sett. */
    static String leggInn(Context c, String lenke) throws IOException, JSONException {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("tv\\.nrk\\.no/serie/([a-z0-9-]{1,80})(?:/sesong/(\\d{1,3})/episode/(\\d{1,4}))?").matcher(lenke); if (!m.find()) return null;
        Serie s = serie(c, m.group(1)); int nr = m.group(2) == null ? 1 : Integer.parseInt(m.group(3)), sesong = m.group(2) == null ? 1 : Integer.parseInt(m.group(2)), teller = 0; long na = System.currentTimeMillis();
        for (int i = 0; i < s.episoder.size(); i++) {
            Program p = s.episoder.get(i); boolean rett = !p.under.startsWith("Sesong ") ? sesong == 1 : p.under.startsWith("Sesong " + sesong + ","); if (m.group(2) != null && (!rett || (p.tittel.matches("\\d+\\. .*") ? Integer.parseInt(p.tittel.substring(0, p.tittel.indexOf('.'))) : ++teller) != nr)) continue;
            for (int k = 0; k < i; k++) { Program f = s.episoder.get(k); if (sett(c, f.id) != null) continue; f.navn = s.tittel; f.sett = f.sek; f.ferdig = true; legg(c, f, na - 1000L * (i - k)); }
            Program halv = sett(c, p.id); if (halv != null && halv.sett > 0 && !halv.ferdig) p = halv; else p.neste = true; p.navn = s.tittel; p.ferdig = false; legg(c, p, na); return s.tittel + ": " + p.tittel;
        }
        return null;
    }
    /** Ferdig, eller bare rulleteksten igjen. */
    static boolean naerFerdig(Program p) { return p.ferdig || !p.neste && p.sek > 600 && p.sek - p.sett <= 120; }
    /** Det store kortet på hjemskjermen, og teksten over det. */
    static final class Videre { Program p; String over; Videre(Program p, String over) { this.p = p; this.over = over; } }
    /**
     * Går ut fra det hun så på sist. Er hun midt i det, fortsetter hun der. Er det ferdig, kommer neste episode, eller et annet program fra samme serie når den ikke har fast rekkefølge.
     * Først når det ikke er mer der, går vi videre til det hun så på før. Under tre minutter regnes som et feiltrykk. Endrer ingenting i historikken. Fra bakgrunnstråd.
     */
    static Videre videre(Context c) {
        List<JSONObject> alle = new ArrayList<>(); Set<String> brukt = new HashSet<>(); long na = System.currentTimeMillis();
        for (Object v : lager(c, false).getAll().values()) try { alle.add(new JSONObject((String) v)); } catch (JSONException | ClassCastException ignorert) { }
        String[] pr = Dev.prove(c, "sett").split(","); if (pr.length == 4) try { Program t = new Program(); t.serie = pr[0]; t.id = pr[1]; t.tittel = pr[1]; t.sett = Long.parseLong(pr[2]); t.sek = Long.parseLong(pr[3]); alle.add(t.json().put("tid", na)); } catch (JSONException | NumberFormatException ignorert) { } // bare på testnettbrettet
        alle.sort((a, b) -> Long.compare(b.optLong("tid"), a.optLong("tid"))); Program titt = null;
        for (JSONObject o : alle) {
            Program p = Program.av(o); String n = p.serie.isEmpty() ? p.id : p.serie; long alder = na - o.optLong("tid"); boolean nytt = SENDINGER.contains(p.serie); if (alder > 60 * 86_400_000L || brukt.contains(n)) continue;
            if (p.neste) return new Videre(p, "Se neste episode");
            if (!naerFerdig(p)) { if (nytt && alder > 86_400_000L) { brukt.add(n); continue; } if (p.sett >= 180) return new Videre(p, "Fortsett å se"); if (titt == null) titt = p; continue; }
            brukt.add(n); if (p.serie.isEmpty()) continue;
            try {
                Serie s = serie(c, p.serie); int i = 0; while (i < s.episoder.size() && !s.episoder.get(i).id.equals(p.id)) i++; Program f = null;
                if (!s.nyestForst) { for (i++; i < s.episoder.size() && f == null; i++) { Program x = sett(c, s.episoder.get(i).id); if (x == null || !x.ferdig) f = x != null && x.sett >= 180 ? x : s.episoder.get(i); } }
                else for (int k = 0; k < (nytt ? Math.min(i, s.episoder.size()) : s.episoder.size()) && f == null; k++) { Program e = s.episoder.get(k), x = sett(c, e.id); if (x == null && !e.id.equals(p.id) && (e.sek == 0 || e.sek > 300)) f = e; }
                if (f == null) continue; f.navn = s.tittel; boolean halv = f.sett >= 180; f.neste = !halv; return new Videre(f, halv ? "Fortsett å se" : s.nyestForst ? "Mer fra " + s.tittel : "Se neste episode");
            } catch (IOException | JSONException | RuntimeException e) { android.util.Log.w("Meny", "Fant ikke mer fra " + p.serie + ": " + e.getMessage()); }
        }
        return titt == null ? null : new Videre(titt, "Fortsett å se");
    }
    /** Finner navnet på serien for det hun holder på med, og husker det. Fra bakgrunnstråd. */
    static boolean finnNavn(Context c, Program p, boolean lyd) {
        if (p.serie.isEmpty() || !p.navn.isEmpty()) return false;
        try { p.navn = (lyd ? podkast(c, p.serie) : serie(c, p.serie)).tittel; String s = lager(c, lyd).getString(p.id, null); if (p.navn.isEmpty() || s == null) return false; lager(c, lyd).edit().putString(p.id, new JSONObject(s).put("navn", p.navn).toString()).apply(); return true; }
        catch (IOException | JSONException | RuntimeException e) { return false; }
    }
    /** Det hun har sett på, det siste først. */
    static List<Program> sist(Context c) { List<JSONObject> l = new ArrayList<>(); for (Object v : lager(c, false).getAll().values()) try { l.add(new JSONObject((String) v)); } catch (JSONException | ClassCastException ignorert) { } l.sort((a, b) -> Long.compare(b.optLong("tid"), a.optLong("tid"))); List<Program> r = new ArrayList<>(); for (JSONObject o : l) r.add(Program.av(o)); return r; }
    /** Ett kort per serie, det hun så på sist først. */
    static List<Program> fortsett(Context c, boolean lyd) {
        List<JSONObject> alle = new ArrayList<>();
        for (Object v : lager(c, lyd).getAll().values()) try { alle.add(new JSONObject((String) v)); } catch (JSONException | ClassCastException ignorert) { }
        alle.sort((a, b) -> Long.compare(b.optLong("tid"), a.optLong("tid")));
        List<Program> r = new ArrayList<>(); Set<String> serier = new HashSet<>();
        for (JSONObject o : alle) {
            Program p = Program.av(o); if (!serier.add(p.serie.isEmpty() ? p.id : p.serie)) continue;
            if (!p.ferdig && System.currentTimeMillis() - o.optLong("tid") < (SENDINGER.contains(p.serie) ? 1 : 60) * 86_400_000L) r.add(p); // gårsdagens nyheter er gamle
        }
        return r;
    }
}
