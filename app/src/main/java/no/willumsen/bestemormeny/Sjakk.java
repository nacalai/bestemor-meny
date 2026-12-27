package no.willumsen.bestemormeny;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.*;
import java.util.*;
import org.json.*;

/** Små nyheter om sjakken til en i familien, fra den åpne profilen på Lichess. Brukernavnet ligger bare på nettbrettet (Lokalt). */
final class Sjakk {
    private Sjakk() { }
    static String navn(Context c) { return Lokalt.les(c).optString("sjakkNavn"); }

    /** Det ferskeste først, så litt av hvert som bytter fra dag til dag. Tom liste når ingen er lagt inn. Kalles utenfor hovedtråden. */
    static List<String> nytt(Context c) {
        JSONObject l = Lokalt.les(c); String id = l.optString("sjakk").toLowerCase(Locale.ROOT), n = l.optString("sjakkNavn"); if (!id.matches("[a-z0-9_-]{2,30}") || n.isEmpty()) return new ArrayList<>();
        File f = new File(c.getCacheDir(), "sjakk2.json");
        if (System.currentTimeMillis() - f.lastModified() > 3600_000L) try {
            JSONArray p = new JSONArray(); for (String s : last("https://lichess.org/api/games/user/" + id + "?max=100&rated=true&since=" + (System.currentTimeMillis() - 7 * 86_400_000L), "application/x-ndjson").split("\n")) if (!s.trim().isEmpty()) {
                JSONObject g = new JSONObject(s), h = g.getJSONObject("players").getJSONObject("white"); boolean hvit = h.has("user") && h.getJSONObject("user").optString("id").equals(id); String v = g.optString("winner"); if (g.optString("status").matches("created|started|aborted|noStart")) continue;
                p.put(new JSONObject().put("t", g.getLong("lastMoveAt")).put("r", v.isEmpty() ? 0 : v.equals("white") == hvit ? 1 : -1).put("trekk", (g.optString("moves").split(" ").length + 1) / 2).put("diff", g.getJSONObject("players").getJSONObject(hvit ? "white" : "black").optInt("ratingDiff")).put("slutt", g.optString("status")).put("jeg", g.getJSONObject("players").getJSONObject(hvit ? "white" : "black").optInt("rating")).put("mot", g.getJSONObject("players").getJSONObject(hvit ? "black" : "white").optInt("rating")));
            }
            Files.write(f.toPath(), new JSONObject().put("id", id).put("p", p).toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) { android.util.Log.w("Meny", "Sjakk: " + e.getMessage()); }
        try { JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); return o.optString("id").equals(id) ? lag(n, o, System.currentTimeMillis()) : new ArrayList<>(); } catch (IOException | JSONException e) { return new ArrayList<>(); }
    }

    /** Bare tapene. Seirene kan han fortelle om selv når hun ringer. */
    static List<String> lag(String n, JSONObject o, long na) throws JSONException {
        List<String> r = new ArrayList<>(), mer = new ArrayList<>(); JSONArray p = o.getJSONArray("p"); int dogn = 0, uke = 0, diff = 0, rad = 0, kortest = 999, lengst = 0, tid = 0, gaOpp = 0, matt = 0, under = 0; boolean brutt = false; long kortDag = 0, langDag = 0, underDag = 0, siste = 0;
        for (int i = 0; i < p.length(); i++) { // nyeste først
            JSONObject g = p.getJSONObject(i); int trekk = g.getInt("trekk"); long nar = g.getLong("t"); String slutt = g.optString("slutt"); boolean tap = g.getInt("r") < 0; siste = Math.max(siste, nar); diff += g.optInt("diff"); if (!tap) { brutt = true; continue; }
            uke++; if (na - nar < 86_400_000L) dogn++; if (!brutt) rad++; if (trekk > 1 && trekk < kortest) { kortest = trekk; kortDag = nar; } if (trekk > lengst) { lengst = trekk; langDag = nar; }
            if (slutt.equals("outoftime")) tid++; else if (slutt.equals("resign")) gaOpp++; else if (slutt.equals("mate")) matt++; int f = g.optInt("jeg") - g.optInt("mot"); if (g.optInt("mot") > 0 && f > under) { under = f; underDag = nar; }
        }
        if (dogn > 0) r.add(n + " har tapt " + tall(dogn) + (dogn == 1 ? " sjakkparti" : " sjakkpartier") + " det siste døgnet.");
        if (rad >= 3) r.add(n + " har tapt " + tall(rad) + " sjakkpartier på rad. Kanskje han trenger en telefon?");
        if (uke > dogn && uke > 1) mer.add(n + " har tapt " + tall(uke) + " ganger i sjakk denne uka.");
        if (kortest <= 25) mer.add(n + " tapte i sjakk på bare " + tall(kortest) + " trekk " + dag(kortDag) + "."); if (lengst >= 50 && lengst != kortest) mer.add(n + " kjempet i hele " + lengst + " trekk " + dag(langDag) + ", og tapte likevel.");
        if (matt > 0) mer.add(n + " er blitt satt sjakkmatt " + ganger(matt) + " denne uka."); if (gaOpp > 1) mer.add(n + " har gitt opp i sjakk " + ganger(gaOpp) + " denne uka."); if (tid > 0) mer.add(n + " glemte klokka og tapte i sjakk " + ganger(tid) + " denne uka.");
        if (under >= 40) mer.add(n + " tapte i sjakk " + dag(underDag) + ", mot en som egentlig er dårligere enn ham."); if (diff <= -10) mer.add(n + " har rast " + tall(-diff) + " poeng ned på sjakklista denne uka.");
        if (siste > 0 && na - siste > 2 * 86_400_000L) mer.add(n + " har ikke turt å spille sjakk siden " + dag(siste) + ".");
        if (!mer.isEmpty()) Collections.rotate(mer, -(int) (LocalDate.now(Kalender.NORGE).toEpochDay() % mer.size())); r.addAll(mer); return r;
    }
    private static String ganger(int n) { return n == 1 ? "én gang" : tall(n) + " ganger"; }
    private static final String[] TALL = {"null", "ett", "to", "tre", "fire", "fem", "seks", "sju", "åtte", "ni", "ti", "elleve", "tolv"};
    private static String tall(int n) { return n < TALL.length ? TALL[n] : String.valueOf(n); }
    private static String dag(long t) { LocalDate d = Instant.ofEpochMilli(t).atZone(Kalender.NORGE).toLocalDate(), i = LocalDate.now(Kalender.NORGE); return d.equals(i) ? "i dag" : d.equals(i.minusDays(1)) ? "i går" : "på " + Kalender.dag(d).toLowerCase(Locale.ROOT); }
    private static String last(String u, String type) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection(); h.setConnectTimeout(8000); h.setReadTimeout(15_000); h.setRequestProperty("Accept", type); h.setRequestProperty("User-Agent", "bestemor-meny (familieprosjekt)");
        try { if (h.getResponseCode() != 200) throw new IOException("svar " + h.getResponseCode()); try (InputStream i = h.getInputStream()) { return new String(Oppsett.les(i, 2_000_000), StandardCharsets.UTF_8); } } finally { h.disconnect(); }
    }
}
