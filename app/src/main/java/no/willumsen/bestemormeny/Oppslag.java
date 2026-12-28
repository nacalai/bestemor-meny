package no.willumsen.bestemormeny;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.json.*;

/** Henter ett oppslag fra norsk Wikipedia, og faste opplysninger som alder og folketall fra Wikidata. Alt hentes på nytt hver gang, så det er like ferskt som kilden. */
final class Oppslag {
    static final class Side { String tittel = "", navn = "", tekst = "", bilde = "", svar = ""; final List<String[]> fakta = new ArrayList<>(); }
    private static final String WIKI = "https://no.wikipedia.org/w/api.php?format=json&formatversion=2&action=query";
    static String filsti(String navn, int bredde) { return navn.isEmpty() ? "" : "https://no.wikipedia.org/wiki/Spesial:Filsti/" + kod(navn) + "?width=" + bredde + "&v=2"; }
    private static String kod(String s) { try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); } }
    private static JSONObject hent(String u) throws IOException, JSONException { return new JSONObject(new String(Nyheter.last(u, 4_000_000), StandardCharsets.UTF_8)); }

    static Side hent(String tittel, String hva) throws IOException, JSONException {
        JSONObject p = hent(WIKI + "&redirects=1&prop=extracts%7Cpageimages%7Cpageprops&exintro=1&explaintext=1&piprop=name&ppprop=wikibase_item&titles=" + kod(tittel)).getJSONObject("query").getJSONArray("pages").getJSONObject(0); Side s = new Side(); s.tittel = p.getString("title"); s.tekst = kort(p.optString("extract")); s.bilde = filsti(p.optString("pageimage"), 960); if (s.tekst.isEmpty()) throw new IOException("tom side");
        String q = p.optJSONObject("pageprops") == null ? "" : p.getJSONObject("pageprops").optString("wikibase_item"); if (q.matches("Q\\d+")) try { fakta(s, hent("https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=claims&ids=" + q).getJSONObject("entities").getJSONObject(q).getJSONObject("claims"), hva); } catch (IOException | JSONException e) { android.util.Log.w("Meny", "Fakta mangler: " + e.getMessage()); } return s;
    }
    /** Hele artikkelen, delt i kapitler. Kildelister og lenker er ikke noe å lese, og er tatt bort. */
    static List<String[]> alt(String tittel) throws IOException, JSONException {
        String x = hent(WIKI + "&redirects=1&prop=extracts&explaintext=1&exsectionformat=wiki&titles=" + kod(tittel)).getJSONObject("query").getJSONArray("pages").getJSONObject(0).optString("extract"); List<String[]> r = new ArrayList<>(); String navn = "Innledning"; StringBuilder b = new StringBuilder();
        for (String l : (x + "\n== Referanser ==").split("\n")) { String t = l.trim(); if (t.matches("==[^=].*[^=]==")) { String s = b.toString().replaceAll("\\(\\s*[,;]?\\s*\\)", "").replaceAll("\\n{3,}", "\n\n").trim(); if (s.replaceAll("(?m)^#.*$", "").trim().length() > 40 && !navn.matches("(?i)(referanser|eksterne lenker|litteratur|se også|fotnoter|noter|galleri|kilder|bibliografi|diskografi|filmografi|videre lesning|lenker|bildegalleri|utmerkelser).*")) r.add(new String[]{navn, s}); navn = t.replaceAll("^=+\\s*|\\s*=+$", ""); b.setLength(0); } else if (t.matches("={3,}.*={3,}")) b.append("\n#").append(t.replaceAll("^=+\\s*|\\s*=+$", "")).append("\n"); else if (!t.isEmpty()) b.append(t).append("\n\n"); }
        if (r.isEmpty()) throw new IOException("tom artikkel"); return r;
    }
    /** Når emnet ikke er på nettbrettet: Wikipedias eget søk. */
    static List<Emner.Emne> sok(String q) throws IOException, JSONException {
        JSONObject o = hent(WIKI + "&generator=search&gsrlimit=6&gsrenablerewrites=1&prop=description%7Cpageimages&piprop=name&gsrsearch=" + kod(q)).optJSONObject("query"); List<JSONObject> l = new ArrayList<>(); List<Emner.Emne> r = new ArrayList<>(); if (o == null) return r; JSONArray a = o.getJSONArray("pages"); for (int i = 0; i < a.length(); i++) l.add(a.getJSONObject(i)); l.sort(Comparator.comparingInt(x -> x.optInt("index")));
        for (JSONObject x : l) { Emner.Emne e = new Emner.Emne(); e.tittel = x.getString("title"); e.om = x.optString("description"); e.bilde = x.optString("pageimage"); if (!e.tittel.startsWith("Liste over") && !e.om.contains("pekerside")) r.add(e); } return r;
    }

    /** De første hele setningene, uten parentesene med uttale og andre språk. */
    static String kort(String s) {
        s = s.split("\n\n")[0].length() > 60 ? s : s.replace("\n\n", " "); for (int i = 0; i < 4; i++) s = s.replaceAll("\\s*\\([^()]*\\)", ""); s = s.replaceAll("\\[[^\\]]*\\]", "").replaceAll("\\s+([,.;])", "$1").replaceAll("[ \\t\\n]+", " ").trim();
        StringBuilder b = new StringBuilder(); for (String x : s.split("(?<=[a-zæøåA-ZÆØÅ0-9»%]{2}[.!?])\\s+(?=[A-ZÆØÅ«])")) { if (b.length() > 0 && b.length() + x.length() > 290) break; if (b.length() > 0) b.append(' '); b.append(x); } return b.toString();
    }

    // --- opplysninger
    private static JSONObject krav(JSONObject c, String p) {
        JSONArray a = c.optJSONArray(p); if (a == null) return null; JSONObject best = null; String nar = ""; for (int i = 0; i < a.length(); i++) { JSONObject k = a.optJSONObject(i); if (k == null || k.optString("rank").equals("deprecated") || !k.optJSONObject("mainsnak").has("datavalue")) continue; if (k.optString("rank").equals("preferred")) { if (best == null || !best.optString("rank").equals("preferred")) { best = k; nar = tid(k); } else if (tid(k).compareTo(nar) > 0) { best = k; nar = tid(k); } } else if (best == null || !best.optString("rank").equals("preferred") && tid(k).compareTo(nar) > 0) { best = k; nar = tid(k); } } return best;
    }
    private static String tid(JSONObject k) { try { return k.getJSONObject("qualifiers").getJSONArray("P585").getJSONObject(0).getJSONObject("datavalue").getJSONObject("value").getString("time"); } catch (JSONException | NullPointerException e) { return ""; } }
    private static JSONObject verdi(JSONObject c, String p) { JSONObject k = krav(c, p); return k == null ? null : k.optJSONObject("mainsnak").optJSONObject("datavalue").optJSONObject("value"); }
    /** Dato med dag, eller null når kilden bare vet året. */
    private static LocalDate dag(JSONObject v) { try { return v == null || v.optInt("precision") < 11 || !v.getString("time").startsWith("+") ? null : LocalDate.parse(v.getString("time").substring(1, 11)); } catch (JSONException | java.time.DateTimeException e) { return null; } }
    private static int aar(JSONObject v) { try { return v == null || v.optInt("precision") < 9 || !v.getString("time").startsWith("+") ? 0 : Integer.parseInt(v.getString("time").substring(1, 5)); } catch (JSONException | NumberFormatException e) { return 0; } }
    private static String naar(JSONObject v) { LocalDate d = dag(v); return d != null ? Kalender.dato(d) + " " + d.getYear() : String.valueOf(aar(v)); }
    private static String tall(double n) { return String.format(Locale.ROOT, "%,d", Math.round(n)).replace(',', '\u00A0'); }
    private static double mengde(JSONObject c, String p, String enhet) { JSONObject v = verdi(c, p); return v == null || !enhet.isEmpty() && !v.optString("unit").endsWith("/" + enhet) ? 0 : Double.parseDouble(v.optString("amount", "0").replace("+", "")); }

    private static void fakta(Side s, JSONObject c, String hva) throws IOException, JSONException {
        String t = s.tittel.replaceAll("\\s*\\(.*\\)", ""); JSONObject f = verdi(c, "P569"), d = verdi(c, "P570"); LocalDate fd = dag(f), dd = dag(d), i = LocalDate.now(Kalender.NORGE);
        if (aar(f) > 0) {
            s.fakta.add(new String[]{"Født", naar(f)}); if (hva.equals("fodt")) s.svar = t + " ble født " + (fd == null ? "i " : "") + naar(f) + ".";
            if (d != null && aar(d) > 0) { String g = fd != null && dd != null ? Period.between(fd, dd).getYears() + " år gammel" : ""; s.fakta.add(new String[]{"Døde", naar(d) + (g.isEmpty() ? "" : ", " + g)}); if (hva.equals("dod") || hva.equals("alder")) s.svar = t + " døde " + (dd == null ? "i " : "") + naar(d) + (g.isEmpty() ? "" : ", " + g) + "."; }
            else if (d == null && !c.has("P570") && fd != null && i.getYear() - fd.getYear() < 106) { int g = Period.between(fd, i).getYears(); s.fakta.add(0, new String[]{"Alder", g + " år"}); if (hva.equals("alder")) s.svar = t + " er " + g + " år."; }
        } else {
            double n = mengde(c, "P1082", ""), h = mengde(c, "P2044", "Q11573"), k = mengde(c, "P2046", "Q712226"); JSONObject st = verdi(c, "P571"); if (st == null) st = verdi(c, "P1619");
            if (n > 0) { s.fakta.add(new String[]{"Innbyggere", n >= 2e6 ? String.format(Locale.ROOT, "%.1f", n / 1e6).replace('.', ',').replace(",0", "") + " millioner" : tall(n)}); if (hva.equals("folk") || hva.equals("storrelse")) s.svar = "Det bor " + s.fakta.get(s.fakta.size() - 1)[1] + " mennesker i " + t + "."; }
            JSONObject by = verdi(c, "P36"); if (by != null && by.optString("id").matches("Q\\d+") && (n > 100_000 || hva.equals("hovedstad"))) { JSONObject l = hent("https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels&languages=nb%7Cen&ids=" + by.getString("id")).getJSONObject("entities").getJSONObject(by.getString("id")).getJSONObject("labels"); JSONObject nb = l.optJSONObject("nb"); if (nb == null) nb = l.optJSONObject("en"); if (nb != null) { s.fakta.add(new String[]{"Hovedstad", nb.getString("value")}); if (hva.equals("hovedstad")) s.svar = "Hovedstaden i " + t + " er " + nb.getString("value") + "."; } }
            if (h > 200 && n == 0) { s.fakta.add(new String[]{"Høyde", tall(h) + " meter over havet"}); if (hva.equals("hoyde") || hva.equals("storrelse")) s.svar = t + " er " + tall(h) + " meter over havet."; }
            double hb = mengde(c, "P2048", "Q11573"); if (hb > 25) { s.fakta.add(new String[]{"Høyde", tall(hb) + " meter"}); if (hva.equals("hoyde")) s.svar = t + " er " + tall(hb) + " meter høy."; }
            if (n == 0 && aar(st) > 1000) { s.fakta.add(new String[]{"Fra", naar(st)}); if (hva.equals("startet") || hva.equals("alder")) s.svar = t + " er fra " + naar(st) + "."; }
            if (k >= 1 && n > 0) s.fakta.add(new String[]{"Størrelse", tall(k) + " km²"});
        }
    }
}
