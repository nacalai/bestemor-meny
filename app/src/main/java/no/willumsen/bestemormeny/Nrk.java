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
        String type = "program", id = "", serie = "", navn = "", tittel = "", under = "", bilde = ""; long sek, sett, start, slutt; boolean ferdig, neste;
        JSONObject json() throws JSONException { return new JSONObject().put("type", type).put("id", id).put("serie", serie).put("navn", navn).put("tittel", tittel).put("under", under).put("bilde", bilde).put("sek", sek).put("sett", sett).put("ferdig", ferdig).put("neste", neste); }
        static Program av(JSONObject o) { Program p = new Program(); p.type = o.optString("type"); p.id = o.optString("id"); p.serie = o.optString("serie"); p.navn = o.optString("navn"); p.neste = o.optBoolean("neste"); p.tittel = o.optString("tittel"); p.under = o.optString("under"); p.bilde = o.optString("bilde"); p.sek = o.optLong("sek"); p.sett = o.optLong("sett"); p.ferdig = o.optBoolean("ferdig"); return p; }
    }
    static final class Serie { String tittel = ""; boolean nyestForst; List<Program> episoder = new ArrayList<>(); int forsteSiste; }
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
            for (int k = 0; p != null && k < p.length(); k++) {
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
        return r;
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
    static Serie podkast(Context c, String id) throws IOException, JSONException {
        JSONArray a = new JSONObject(hent(c, "/radio/catalog/podcast/" + id + "/episodes?page=1&pageSize=50", 30 * 60_000L)).getJSONObject("_embedded").getJSONArray("episodes");
        Serie r = new Serie(); r.nyestForst = true;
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
        JSONObject o = new JSONObject(new String(Nyheter.last(API + "/playback/manifest/" + (p.type.equals("radio") ? "channel/" : "podcast/") + p.id, 500_000), StandardCharsets.UTF_8));
        String u = o.getJSONObject("playable").getJSONArray("assets").getJSONObject(0).getString("url"); if (!u.startsWith("https://")) throw new IOException("Uventet lydadresse"); return u;
    }

    static Serie serie(Context c, String id) throws IOException, JSONException {
        JSONObject o = new JSONObject(hent(c, "/tv/catalog/series/" + id, 30 * 60_000L)), e = o.getJSONObject("_embedded");
        String type = o.optString("seriesType"); Serie r = new Serie(); r.nyestForst = !type.equals("sequential");
        JSONObject hoved = o.optJSONObject(type), titler = hoved == null ? null : hoved.optJSONObject("titles"); if (titler != null) r.tittel = titler.optString("title");
        JSONArray sesonger = e.optJSONArray("seasons");
        if (r.nyestForst && e.has("instalments")) leggTil(r, id, e.getJSONObject("instalments").getJSONObject("_embedded").getJSONArray("instalments"), "");
        else for (int i = 0; sesonger != null && i < sesonger.length(); i++) {
            JSONObject x = sesonger.getJSONObject(i).optJSONObject("_embedded"); JSONArray ep = x == null ? null : x.optJSONArray("episodes"); if (ep == null) continue;
            r.forsteSiste = r.episoder.size();
            leggTil(r, id, ep, sesonger.length() > 1 ? "Sesong " + sesonger.getJSONObject(i).optInt("sequenceNumber", i + 1) + ", " : "");
        }
        // Lange dokumentarserier begynner på nyeste sesong, dramaserier fra start.
        if (sesonger == null || sesonger.length() <= 6 || r.nyestForst) r.forsteSiste = 0;
        return r;
    }
    private static void leggTil(Serie r, String serie, JSONArray ep, String sesong) {
        for (int i = 0; i < ep.length(); i++) {
            JSONObject x = ep.optJSONObject(i); if (x == null) continue;
            JSONObject t = x.optJSONObject("availability"); if (t == null || !t.optString("status").equals("available")) continue;
            Program p = new Program(); p.id = x.optString("prfId"); p.serie = serie; p.sek = x.optLong("durationInSeconds"); if (p.sek == 0) p.sek = sek(x.optString("duration"));
            JSONObject n = x.optJSONObject("titles"); if (n != null) p.tittel = n.optString("title");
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
    static SharedPreferences videoer(Context c) { return c.getSharedPreferences("video", Context.MODE_PRIVATE); }
    static Program sett(Context c, String id) { try { String s = lager(c, false).getString(id, null); if (s == null) s = lager(c, true).getString(id, null); if (s == null) s = videoer(c).getString(id, null); return s == null ? null : Program.av(new JSONObject(s)); } catch (JSONException e) { return null; } }
    static void lagre(Context c, Program p, long posisjon, long lengde, boolean ferdig) {
        try { p.sett = posisjon; if (lengde > 0) p.sek = lengde; p.ferdig = ferdig; p.neste = false; (p.type.equals("yt") ? videoer(c) : lager(c, p.type.equals("episode"))).edit().putString(p.id, p.json().put("tid", System.currentTimeMillis()).toString()).apply(); } catch (JSONException ignorert) { }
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
            Program p = Program.av(o); if (p.serie.isEmpty() || !serier.add(p.serie) || !p.ferdig || na - o.optLong("tid") > 60 * 86_400_000L || na - o.optLong("sjekket") < 12 * 3600_000L) continue;
            try {
                Serie s = serie(c, p.serie); Program n = null; int i = 0; while (i < s.episoder.size() && !s.episoder.get(i).id.equals(p.id)) i++;
                if (!s.nyestForst) for (i++; i < s.episoder.size() && n == null; i++) { Program x = sett(c, s.episoder.get(i).id); if (x == null || !x.ferdig) n = s.episoder.get(i); }
                if (n == null) { lager(c, false).edit().putString(p.id, o.put("sjekket", na).toString()).apply(); continue; }
                n.navn = s.tittel; n.neste = true; legg(c, n, o.optLong("tid") + 1); nytt = true;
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
            for (int k = 0; k < i; k++) { Program f = s.episoder.get(k); f.navn = s.tittel; f.sett = f.sek; f.ferdig = true; legg(c, f, na - 1000L * (i - k)); }
            p.navn = s.tittel; p.neste = true; legg(c, p, na); return s.tittel + ": " + p.tittel;
        }
        return null;
    }
    /** Finner navnet på serien for det hun holder på med, og husker det. Fra bakgrunnstråd. */
    static boolean finnNavn(Context c, Program p, boolean lyd) {
        if (p.serie.isEmpty() || !p.navn.isEmpty()) return false;
        try { p.navn = (lyd ? podkast(c, p.serie) : serie(c, p.serie)).tittel; String s = lager(c, lyd).getString(p.id, null); if (p.navn.isEmpty() || s == null) return false; lager(c, lyd).edit().putString(p.id, new JSONObject(s).put("navn", p.navn).toString()).apply(); return true; }
        catch (IOException | JSONException | RuntimeException e) { return false; }
    }
    /** Ett kort per serie, det hun så på sist først. */
    static List<Program> fortsett(Context c, boolean lyd) {
        List<JSONObject> alle = new ArrayList<>();
        for (Object v : lager(c, lyd).getAll().values()) try { alle.add(new JSONObject((String) v)); } catch (JSONException | ClassCastException ignorert) { }
        alle.sort((a, b) -> Long.compare(b.optLong("tid"), a.optLong("tid")));
        List<Program> r = new ArrayList<>(); Set<String> serier = new HashSet<>();
        for (JSONObject o : alle) {
            Program p = Program.av(o); if (!serier.add(p.serie.isEmpty() ? p.id : p.serie)) continue;
            if (!p.ferdig && System.currentTimeMillis() - o.optLong("tid") < 60 * 86_400_000L) r.add(p);
        }
        return r;
    }
}
