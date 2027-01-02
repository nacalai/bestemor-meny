package no.willumsen.bestemormeny;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;

/** Private opplysninger: adresse, telefon, avtaler og familiebilder. Ligger bare på nettbrettet, aldri på GitHub. */
final class Lokalt {
    private Lokalt() { }
    private static File fil(Context c) { return new File(c.getFilesDir(), "lokalt.json"); }
    static synchronized JSONObject les(Context c) {
        try { return new JSONObject(new String(Files.readAllBytes(fil(c).toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException e) { return new JSONObject(); }
    }
    /** Tar bare imot felter vi kjenner. */
    static synchronized void skriv(Context c, JSONObject inn) throws IOException, JSONException {
        JSONObject ut = les(c); String gammel = ut.optString("adresse");
        for (String k : new String[]{"navn", "telefon", "adresse"}) if (inn.has(k)) ut.put(k, kutt(inn.getString(k), 120));
        if (inn.has("fornavn")) ut.put("fornavn", kutt(inn.getString("fornavn"), 20)); if (inn.has("folk")) { JSONObject f = inn.getJSONObject("folk"), r = new JSONObject(); for (Iterator<String> i = f.keys(); i.hasNext() && r.length() < 6; ) { String k = i.next(), n = kutt(f.getString(k), 30); if (k.matches("[a-z]{2,20}") && !n.isEmpty()) r.put(k, n); } ut.put("folk", r); new File(c.getFilesDir(), "sted.json").delete(); /* begynner på nytt */ }
        if (inn.has("tv")) { String n = inn.getString("tv").trim(); if (n.isEmpty() || n.equals("auto") || n.matches("(10|192\\.168|172\\.(1[6-9]|2\\d|3[01])|100\\.\\d{1,3})(\\.\\d{1,3}){1,3}")) ut.put("tv", n); }
        if (inn.has("tvLyd")) ut.put("tvLyd", inn.getString("tvLyd").equals("av") ? "av" : ""); // «av» skjuler lydknappene når TV-en mangler HDMI-CEC
        if (inn.has("kvalitet")) { String n = inn.getString("kvalitet"); if (n.matches("|360|540|720")) ut.put("kvalitet", n); }
        if (inn.has("ytNokkel")) { String n = inn.getString("ytNokkel").trim(); if (n.isEmpty() || n.matches("[A-Za-z0-9_-]{30,60}")) ut.put("ytNokkel", n); }
        if (inn.has("kiNokkel")) { String n = inn.getString("kiNokkel").trim(); if (n.isEmpty() || n.matches("sk-ant-[A-Za-z0-9_-]{20,200}")) ut.put("kiNokkel", n); }
        if (inn.has("ankomst")) { JSONObject a = inn.getJSONObject("ankomst"); String n = kutt(a.optString("navn"), 20), ip = a.optString("ip").trim(); if (a.length() == 0) ut.remove("ankomst"); else if (!n.isEmpty() && ip.matches("(10|192\\.168|172\\.(1[6-9]|2\\d|3[01]))(\\.\\d{1,3}){2,3}") && ip.split("\\.").length == 4) ut.put("ankomst", new JSONObject().put("navn", n).put("ip", ip)); } // mobilen som gir dørvarsel, se Ankomst
        if (inn.has("quiz")) { JSONArray a = inn.getJSONArray("quiz"), r = new JSONArray(); for (int i = 0; i < Math.min(200, a.length()); i++) { String l = kutt(a.getString(i), 400); if (l.split("\\|", -1).length == 7) r.put(l); } ut.put("quiz", r); } // familiespørsmål, se QuizBank
        if (inn.has("varsel")) { String n = inn.getString("varsel").trim(); if (n.isEmpty() || n.matches("https://[a-z0-9.-]{4,80}/api/webhook/[A-Za-z0-9_-]{20,100}")) ut.put("varsel", n); } // hemmelig adresse for livstegn, se Vakt
        for (String k : new String[]{"sjakk", "sjakkNavn"}) if (inn.has(k)) { ut.put(k, kutt(inn.getString(k), 40)); new File(c.getCacheDir(), "sjakk2.json").delete(); }
        if (!gammel.equals(ut.optString("adresse"))) { ut.remove("tommeId"); new File(c.getCacheDir(), "tomming.json").delete(); }
        if (inn.has("avtaler")) {
            JSONArray a = inn.getJSONArray("avtaler"), r = new JSONArray();
            for (int i = 0; i < Math.min(300, a.length()); i++) {
                JSONObject x = a.getJSONObject(i); String dato = java.time.LocalDate.parse(x.getString("dato")).toString(), tid = x.optString("tid"), t = kutt(x.getString("tekst").trim(), 80);
                if (t.isEmpty()) continue; if (!tid.matches("([01]\\d|2[0-3]):[0-5]\\d")) tid = "";
                r.put(new JSONObject().put("dato", dato).put("tid", tid).put("tekst", t).put("hvertAar", x.optBoolean("hvertAar")));
            }
            ut.put("avtaler", r);
        }
        lagre(c, ut); if (inn.has("tv")) Fjernsyn.start(c);
    }
    private static void lagre(Context c, JSONObject o) throws IOException {
        File m = new File(c.getFilesDir(), "lokalt.ny"); Files.write(m.toPath(), o.toString().getBytes(StandardCharsets.UTF_8));
        Files.move(m.toPath(), fil(c).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    private static String kutt(String s, int n) { s = s.replaceAll("[\\p{Cntrl}]", " ").trim(); return s.length() > n ? s.substring(0, n) : s; }

    static File bildemappe(Context c) { File m = new File(c.getFilesDir(), "bilder"); m.mkdirs(); return m; }
    static List<File> bilder(Context c) {
        File[] f = bildemappe(c).listFiles((d, n) -> n.matches("\\d+\\.jpg")); List<File> r = f == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(f)); r.sort(Comparator.comparing(File::getName)); return r;
    }

    /** Neste tømmedager fra Reno-Vest: dato og hva som hentes. Lagres et halvt døgn. Kalles utenfor hovedtråden. */
    static JSONObject tomming(Context c) {
        String adr = les(c).optString("adresse"); if (adr.isEmpty()) return new JSONObject();
        File f = new File(c.getCacheDir(), "tomming.json");
        if (System.currentTimeMillis() - f.lastModified() > 12 * 3600_000L) try {
            JSONObject l = les(c); String id = l.optString("tommeId");
            if (id.isEmpty()) {
                JSONArray o = new JSONObject(new String(Nyheter.last("https://www.reno-vest.no/wp-content/themes/reno-vest/location-search.php?query=" + java.net.URLEncoder.encode(adr.split(",")[0], "UTF-8"), 200_000), StandardCharsets.UTF_8)).optJSONArray("Options");
                if (o == null || o.length() == 0) return new JSONObject();
                id = o.getJSONObject(0).getString("Id"); if (!id.matches("\\d{10,30}")) return new JSONObject(); l.put("tommeId", id); synchronized (Lokalt.class) { lagre(c, l); }
            }
            String h = new String(Nyheter.last("https://www.reno-vest.no/privat/tommekalender/?lookup=" + id, 2_000_000), StandardCharsets.UTF_8);
            JSONObject r = new JSONObject();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("calendar__label\">([^<]+)</span>\\s*<span class=\"calendar__date\">(\\d\\d)\\.(\\d\\d)\\.(\\d\\d)<").matcher(h);
            while (m.find()) legg(r, "20" + m.group(4) + "-" + m.group(3) + "-" + m.group(2), m.group(1));
            // Månedslista stopper ved årsskiftet, men «Neste tømmedag» står alltid øverst.
            java.util.regex.Matcher n = java.util.regex.Pattern.compile("Neste tømmedag</span>\\s*<span>\\S+\\s+(\\d+)\\.\\s*([a-zæøå]{3})[^<]*</span>(.*?)</ul>", java.util.regex.Pattern.DOTALL | java.util.regex.Pattern.CASE_INSENSITIVE).matcher(h);
            if (n.find()) {
                int mnd = Arrays.asList("jan", "feb", "mar", "apr", "mai", "jun", "jul", "aug", "sep", "okt", "nov", "des").indexOf(n.group(2).toLowerCase(Locale.ROOT)) + 1;
                if (mnd > 0) {
                    java.time.LocalDate i = java.time.LocalDate.now(), dato = i.withDayOfMonth(1).withMonth(mnd).withDayOfMonth(Integer.parseInt(n.group(1))); if (dato.isBefore(i)) dato = dato.plusYears(1);
                    java.util.regex.Matcher t = java.util.regex.Pattern.compile("sr-only\">([^<]+)<").matcher(n.group(3)); while (t.find()) legg(r, dato.toString(), t.group(1));
                }
            }
            if (r.length() == 0) throw new IOException("ingen datoer");
            Files.write(f.toPath(), r.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException | JSONException | java.time.DateTimeException e) { android.util.Log.w("Meny", "Tømmekalender: " + e.getClass().getSimpleName()); }
        try { return new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException e) { return new JSONObject(); }
    }
    private static void legg(JSONObject r, String dato, String hva) throws JSONException {
        hva = hva.trim().replace("Papp, papir, og drikkekartong", "Papir").replace("Glass og metallemballasje", "Glass/metall").replace("Plastemballasje", "Plast").replace("Matavfall", "Mat").replace("Restavfall", "Rest");
        JSONArray a = r.optJSONArray(dato); if (a == null) r.put(dato, a = new JSONArray());
        for (int i = 0; i < a.length(); i++) if (a.getString(i).equals(hva)) return; a.put(hva);
    }
}
