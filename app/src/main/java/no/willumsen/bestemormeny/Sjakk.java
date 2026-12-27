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
        File f = new File(c.getCacheDir(), "sjakk.json");
        if (System.currentTimeMillis() - f.lastModified() > 3600_000L) try {
            JSONArray p = new JSONArray(); for (String s : last("https://lichess.org/api/games/user/" + id + "?max=100&rated=true&since=" + (System.currentTimeMillis() - 7 * 86_400_000L), "application/x-ndjson").split("\n")) if (!s.trim().isEmpty()) {
                JSONObject g = new JSONObject(s), h = g.getJSONObject("players").getJSONObject("white"); boolean hvit = h.has("user") && h.getJSONObject("user").optString("id").equals(id); String v = g.optString("winner"); if (g.optString("status").matches("created|started|aborted|noStart")) continue;
                p.put(new JSONObject().put("t", g.getLong("lastMoveAt")).put("r", v.isEmpty() ? 0 : v.equals("white") == hvit ? 1 : -1).put("trekk", (g.optString("moves").split(" ").length + 1) / 2).put("diff", g.getJSONObject("players").getJSONObject(hvit ? "white" : "black").optInt("ratingDiff")));
            }
            JSONObject u = new JSONObject(last("https://lichess.org/api/user/" + id, "application/json")), k = u.getJSONObject("count");
            Files.write(f.toPath(), new JSONObject().put("id", id).put("p", p).put("alle", k.optInt("all")).put("vant", k.optInt("win")).put("tapte", k.optInt("loss")).put("tid", u.optJSONObject("playTime") == null ? 0 : u.getJSONObject("playTime").optLong("total")).toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) { android.util.Log.w("Meny", "Sjakk: " + e.getMessage()); }
        try { JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); return o.optString("id").equals(id) ? lag(n, o, System.currentTimeMillis()) : new ArrayList<>(); } catch (IOException | JSONException e) { return new ArrayList<>(); }
    }

    static List<String> lag(String n, JSONObject o, long na) throws JSONException {
        List<String> r = new ArrayList<>(), mer = new ArrayList<>(); JSONArray p = o.getJSONArray("p"); int v = 0, t = 0, u = 0, diff = 0, rekke = 0, kortest = 999, lengst = 0; boolean brutt = false; long tapDag = 0, lang = 0, siste = 0;
        for (int i = 0; i < p.length(); i++) { // nyeste først
            JSONObject g = p.getJSONObject(i); int s = g.getInt("r"), trekk = g.getInt("trekk"); long nar = g.getLong("t"); siste = Math.max(siste, nar); diff += g.optInt("diff");
            if (na - nar < 86_400_000L) { if (s > 0) v++; else if (s < 0) t++; else u++; }
            if (!brutt && s != 0 && (rekke == 0 || Integer.signum(rekke) == s)) rekke += s; else brutt = true;
            if (s < 0 && trekk > 1 && trekk < kortest) { kortest = trekk; tapDag = nar; } if (trekk > lengst) { lengst = trekk; lang = nar; }
        }
        int alle = v + t + u;
        if (alle == 1) r.add(n + " spilte ett parti det siste døgnet. " + (v == 1 ? "Han vant!" : t == 1 ? "Han tapte." : "Det ble uavgjort."));
        else if (alle > 1) r.add(n + (v == alle ? " vant alle de " + tall(alle) + " partiene sine det siste døgnet!" : t == alle ? " tapte alle de " + tall(alle) + " partiene sine det siste døgnet." : " spilte " + tall(alle) + " partier det siste døgnet. " + (t == 0 ? "Ingen tap." : "Han tapte " + tall(t) + (v > 0 ? " og vant " + tall(v) : "") + ".")));
        else if (siste > 0) r.add(n + " har ikke spilt siden " + dag(siste) + ". Han hviler nok hodet.");
        if (rekke >= 3) r.add(tall(rekke, true) + " seire på rad for " + n + "!"); else if (rekke <= -3) r.add(n + " har tapt " + tall(-rekke) + " partier på rad. Han trenger kanskje en telefon.");
        if (kortest <= 25) mer.add("Raskeste tapet denne uka tok bare " + tall(kortest) + " trekk. Det var " + dag(tapDag) + "."); if (lengst >= 60) mer.add("Det lengste partiet hans denne uka var på " + lengst + " trekk, " + dag(lang) + ".");
        if (Math.abs(diff) >= 5) mer.add(n + " har " + (diff > 0 ? "gått opp " : "gått ned ") + tall(Math.abs(diff)) + " poeng på sjakklista denne uka.");
        int a = o.getInt("alle"), w = o.getInt("vant"), x = o.getInt("tapte"); if (a > 200) { mer.add(n + " har spilt " + stort(a) + " partier på nettet. Han har tapt " + stort(x) + " av dem."); if (w != x) mer.add("Etter " + stort(a) + " partier har " + n + " " + stort(Math.abs(w - x)) + (w > x ? " flere seire enn tap." : " flere tap enn seire.")); }
        long dogn = o.optLong("tid") / 86_400; if (dogn >= 3) mer.add("Til sammen har " + n + " sittet " + dogn + " hele døgn med sjakk på nettet.");
        if (!mer.isEmpty()) Collections.rotate(mer, -(int) (LocalDate.now(Kalender.NORGE).toEpochDay() % mer.size())); r.addAll(mer); return r;
    }
    private static final String[] TALL = {"null", "ett", "to", "tre", "fire", "fem", "seks", "sju", "åtte", "ni", "ti", "elleve", "tolv"};
    private static String tall(int n) { return n < TALL.length ? TALL[n] : String.valueOf(n); }
    private static String tall(int n, boolean stor) { return Kalender.stor(tall(n)); }
    private static String stort(int n) { return n < 1000 ? String.valueOf(n) : n / 1000 + "\u00a0" + String.format(Locale.ROOT, "%03d", n % 1000); }
    private static String dag(long t) { LocalDate d = Instant.ofEpochMilli(t).atZone(Kalender.NORGE).toLocalDate(), i = LocalDate.now(Kalender.NORGE); return d.equals(i) ? "i dag" : d.equals(i.minusDays(1)) ? "i går" : "på " + Kalender.dag(d).toLowerCase(Locale.ROOT); }
    private static String last(String u, String type) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection(); h.setConnectTimeout(8000); h.setReadTimeout(15_000); h.setRequestProperty("Accept", type); h.setRequestProperty("User-Agent", "bestemor-meny (familieprosjekt)");
        try { if (h.getResponseCode() != 200) throw new IOException("svar " + h.getResponseCode()); try (InputStream i = h.getInputStream()) { return new String(Oppsett.les(i, 2_000_000), StandardCharsets.UTF_8); } } finally { h.disconnect(); }
    }
}
