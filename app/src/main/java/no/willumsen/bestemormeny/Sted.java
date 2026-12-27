package no.willumsen.bestemormeny;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Hvor de i familien som selv har valgt å dele, er nå. Meldes rett fra telefonen deres (OwnTracks) over Tailscale.
 * Bare siste sted lagres, avrundet til omtrent en kilometer, og bare på nettbrettet. Ingen historikk, ingen adresser, og ingenting i loggen.
 */
final class Sted {
    private Sted() { }
    private static final ExecutorService bak = Executors.newSingleThreadExecutor();
    static final class Person { String id, navn, sted; double lat, lon; int km, fart; boolean hjemme, gammelt; long t; String ikon, status, avstand; }
    private static File fil(Context c) { return new File(c.getFilesDir(), "sted.json"); }
    private static synchronized JSONObject lager(Context c) { try { return new JSONObject(new String(Files.readAllBytes(fil(c).toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException e) { return new JSONObject(); } }
    private static synchronized void sett(Context c, String id, JSONObject p) throws IOException, JSONException { JSONObject o = lager(c); o.put(id, p); File m = new File(c.getFilesDir(), "sted.ny"); Files.write(m.toPath(), o.toString().getBytes(StandardCharsets.UTF_8)); Files.move(m.toPath(), fil(c).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }

    /** Bare de familien har lagt inn på nettbrettet, kan melde seg. Falsk for ukjente. */
    static boolean mottatt(Context c, String id, String melding) throws JSONException {
        JSONObject folk = Lokalt.les(c).optJSONObject("folk"); if (folk == null || !folk.has(id)) return false;
        JSONObject x = new JSONObject(melding); if (!x.optString("_type").equals("location")) return true;
        double lat = Math.round(x.getDouble("lat") * 100) / 100.0, lon = Math.round(x.getDouble("lon") * 100) / 100.0; long t = x.optLong("tst") * 1000, na = System.currentTimeMillis(); if (Math.abs(lat) > 90 || Math.abs(lon) > 180 || x.optInt("acc") > 5000 || t <= 0 || t > na + 600_000L) return true;
        int fart = Math.max(0, x.optInt("vel")); JSONArray r = x.optJSONArray("inregions"); boolean hjemme = false; for (int i = 0; r != null && i < r.length(); i++) if (r.optString(i).toLowerCase(Locale.ROOT).startsWith("hjem")) hjemme = true; final boolean h = hjemme;
        bak.execute(() -> { try {
            JSONObject for_ = lager(c).optJSONObject(id); if (for_ != null && for_.optLong("t") > t) return; // en gammel melding som kom sent
            String sted = for_ != null && for_.optDouble("lat") == lat && for_.optDouble("lon") == lon && !for_.optString("sted").isEmpty() ? for_.optString("sted") : navn(c, lat, lon);
            sett(c, id, new JSONObject().put("lat", lat).put("lon", lon).put("t", t).put("fart", fart).put("hjemme", h).put("sted", sted));
        } catch (IOException | JSONException e) { android.util.Log.w("Meny", "Sted: " + e.getClass().getSimpleName()); } });
        return true;
    }
    /** By eller tettsted fra Kartverket, ellers kommunen. I utlandet spørres Android. Tom når ingen svarer. */
    private static String navn(Context c, double lat, double lon) {
        String p = String.format(Locale.ROOT, "?nord=%.2f&ost=%.2f&koordsys=4258", lat, lon);
        try {
            String k = new JSONObject(new String(Nyheter.last("https://api.kartverket.no/kommuneinfo/v1/punkt" + p, 50_000), StandardCharsets.UTF_8)).getString("kommunenavn").split(" - ")[0]; double b = 1e9; String naer = "";
            try { JSONArray a = new JSONObject(new String(Nyheter.last("https://api.kartverket.no/stedsnavn/v1/punkt" + p + "&radius=4000&treffPerSide=500", 3_000_000), StandardCharsets.UTF_8)).getJSONArray("navn"); for (int i = 0; i < a.length(); i++) { JSONObject x = a.getJSONObject(i); if (x.optString("navneobjekttype").matches("By|Tettsted") && x.optDouble("meterFraPunkt", 1e9) < b) { b = x.getDouble("meterFraPunkt"); naer = x.getJSONArray("stedsnavn").getJSONObject(0).getString("skrivemåte"); } } } catch (IOException | JSONException ignorert) { }
            return naer.isEmpty() ? k : naer;
        } catch (IOException | JSONException e) { android.util.Log.i("Meny", "Ikke i Norge, eller ikke kontakt med Kartverket"); }
        try { List<android.location.Address> l = new android.location.Geocoder(c, new Locale("nb", "NO")).getFromLocation(lat, lon, 1); if (l != null && !l.isEmpty()) { android.location.Address a = l.get(0); String by = a.getLocality() != null ? a.getLocality() : a.getAdminArea(), land = a.getCountryName(); return by == null ? land == null ? "" : land : land == null || "NO".equals(a.getCountryCode()) ? by : by + ", " + land; } } catch (IOException | IllegalArgumentException ignorert) { }
        return "";
    }

    static boolean noen(Context c) { return !alle(c).isEmpty(); }
    /** De som har meldt seg de siste tre døgnene. */
    static List<Person> alle(Context c) {
        List<Person> r = new ArrayList<>(); JSONObject folk = Lokalt.les(c).optJSONObject("folk"), o = lager(c); if (folk == null) return r; Oppsett.Sted her = Oppsett.les(c).steder.get(0); long na = System.currentTimeMillis();
        for (Iterator<String> i = folk.keys(); i.hasNext(); ) { String id = i.next(); JSONObject x = o.optJSONObject(id); if (x == null || x.optString("sted").isEmpty() || na - x.optLong("t") > 3 * 86_400_000L) continue; Person p = new Person(); p.id = id; p.navn = folk.optString(id); p.sted = x.optString("sted"); p.lat = x.optDouble("lat"); p.lon = x.optDouble("lon"); p.fart = x.optInt("fart"); p.hjemme = x.optBoolean("hjemme"); p.t = x.optLong("t");
            long alder = na - p.t; p.gammelt = alder > 3 * 3600_000L; p.km = (int) Math.round(km(her.lat, her.lon, p.lat, p.lon)); boolean farer = alder < 20 * 60_000L && p.fart >= 15; int avr = p.km >= 100 ? (p.km + 5) / 10 * 10 : p.km;
            p.ikon = p.gammelt ? "🕰️" : farer && p.fart > 250 ? "✈️" : farer ? "🚗" : p.hjemme ? "🏠" : "📍"; p.status = p.gammelt ? "Sist sett: " + p.sted : farer && p.fart > 250 ? "I lufta" : farer ? "På farten, " + p.sted : p.hjemme ? "Hjemme, " + p.sted : p.sted; p.avstand = p.km < 3 ? "Like i nærheten av deg" : (avr < 1000 ? "" + avr : avr / 1000 + "\u00a0" + String.format(Locale.ROOT, "%03d", avr % 1000)) + " km fra deg"; r.add(p); }
        return r;
    }
    static String naar(long t) { ZonedDateTime z = Instant.ofEpochMilli(t).atZone(Kalender.NORGE); LocalDate i = LocalDate.now(Kalender.NORGE), d = z.toLocalDate(); return (d.equals(i) ? "I dag" : d.equals(i.minusDays(1)) ? "I går" : Kalender.stor(Kalender.dag(d))) + " kl. " + z.format(java.time.format.DateTimeFormatter.ofPattern("HH.mm")); }
    private static double km(double a, double b, double c, double d) { double x = Math.toRadians(c - a) / 2, y = Math.toRadians(d - b) / 2, h = Math.sin(x) * Math.sin(x) + Math.cos(Math.toRadians(a)) * Math.cos(Math.toRadians(c)) * Math.sin(y) * Math.sin(y); return 12742 * Math.asin(Math.sqrt(h)); }
}
