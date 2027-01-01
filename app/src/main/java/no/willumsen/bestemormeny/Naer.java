package no.willumsen.bestemormeny;

import android.content.*;
import android.os.*;
import android.util.Log;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Fly, helikopter og Hurtigruta så nær at hun kunne hørt eller sett dem ute. Ser etter bare når nettbrettet står på familiebildene om dagen,
 * og viser dem i {@link NaerActivity}. Fly: adsb.lol, med adsb.fi i reserve, og adsbdb for rute og eier. Skip: ruta fra Entur og posisjonen fra {@link Ais}.
 */
final class Naer {
    private Naer() { }
    private static final int FRA_KL = 9, TIL_KL = 21, HVERT_MS = 45_000, SKIP_HVERT_MS = 60_000, MAKS_FLY_PER_DAG = 3, FOT_PER_KM = 3281; private static final double NAER_KM = 6, BORTE_KM = 9, HELI_MAKS_M = 1500, FLY_MAKS_M = 2500, KNOP = 1.852; private static final long SAMME_IGJEN = 3 * 3600_000L, MIN = 60_000L;
    /** Hurtigrutens skip, fra «Hvor er skipene» på hurtigruten.com, og Havilas. Uten navn: vi vet ikke hvilket, og sier det ikke. */
    private static final Map<Integer, String> SKIP = new HashMap<>();
    static { SKIP.put(258478000, "Vesterålen"); SKIP.put(258465000, "Trollfjord"); SKIP.put(259322000, "Polarlys"); SKIP.put(259330000, "Nordkapp"); SKIP.put(258500000, "Richard With"); SKIP.put(257200000, "Kong Harald"); SKIP.put(259371000, "Nordnorge"); SKIP.put(259210000, "Finnmarken"); SKIP.put(258094000, "Havila Polaris"); SKIP.put(257088000, "Havila Pollux"); SKIP.put(257752000, "Havila Castor"); SKIP.put(257753000, "Havila Capella"); SKIP.put(259139000, ""); SKIP.put(258595000, ""); }

    static final class Ting {
        boolean skip, heli; String id = "", kallesignal = "", tittel = "", linje = "", navn = "", bilde = ""; int mmsi; double lat, lon, km, hoyde, fart; double kurs = -1; long avgang; final List<double[]> spor = new ArrayList<>();
        synchronized List<double[]> veien() { return new ArrayList<>(spor); }
        synchronized void flytt(double la, double lo, double fra, double til) { lat = la; lon = lo; km = Ais.km(fra, til, la, lo); if (spor.isEmpty() || Ais.km(spor.get(spor.size() - 1)[0], spor.get(spor.size() - 1)[1], la, lo) > .15) spor.add(new double[]{la, lo}); if (spor.size() > 120) spor.remove(0); }
        boolean borte() { return km > BORTE_KM; }
    }
    static volatile Ting naa;
    private static final ExecutorService bak = Executors.newSingleThreadExecutor(); private static final Handler hoved = new Handler(Looper.getMainLooper()); private static boolean opptatt; private static long sist, sistSkip;
    private static SharedPreferences lager(Context c) { return c.getSharedPreferences("naer", Context.MODE_PRIVATE); }

    /** Kalles hvert sekund fra hovedtråden. Ro: hun ser på bildene, og ingenting annet skjer. */
    static void puls(Context c, boolean ro) {
        long t = SystemClock.elapsedRealtime(); int kl = LocalTime.now(Kalender.NORGE).getHour(); if (!ro || opptatt || kl < FRA_KL || kl >= TIL_KL || sist != 0 && t - sist < HVERT_MS) return; sist = t; opptatt = true; boolean ogSkip = sistSkip == 0 || t - sistSkip >= SKIP_HVERT_MS; if (ogSkip) sistSkip = t; Oppsett.Sted s = Oppsett.les(c).steder.get(0); Context a = c.getApplicationContext();
        bak.execute(() -> { Ting x = null; if (ogSkip) try { x = skip(a, s); } catch (IOException | JSONException | RuntimeException e) { Log.i("Meny", "Skip i nærheten: " + e.getMessage()); } if (x == null) try { x = fly(a, s); } catch (IOException | JSONException | RuntimeException e) { Log.i("Meny", "I nærheten: " + e.getMessage()); } Ting y = x; hoved.post(() -> { opptatt = false; if (y != null) KnappService.visNaer(y); }); });
    }
    /** Husker hva hun har fått, så det samme ikke kommer igjen med en gang. */
    static void merk(Context c, Ting t) { String dag = LocalDate.now(Kalender.NORGE).toString(); SharedPreferences p = lager(c); SharedPreferences.Editor e = p.edit(); for (Map.Entry<String, ?> x : p.getAll().entrySet()) if (x.getValue() instanceof Long && System.currentTimeMillis() - (Long) x.getValue() > SAMME_IGJEN) e.remove(x.getKey()); e.putLong("sett:" + t.id, System.currentTimeMillis()); if (!t.skip) e.putString("dag", dag).putInt("antall", (dag.equals(p.getString("dag", "")) ? p.getInt("antall", 0) : 0) + 1); e.apply(); }
    private static boolean sett(Context c, String id) { return System.currentTimeMillis() - lager(c).getLong("sett:" + id, 0) < SAMME_IGJEN; }
    private static JSONObject hent(String adr) throws IOException, JSONException { return new JSONObject(new String(Nyheter.last(adr, 400_000), StandardCharsets.UTF_8)); }

    // --- fly og helikopter
    private static JSONArray luft(Oppsett.Sted s, int mil) throws IOException, JSONException {
        try { return hent(String.format(Locale.ROOT, "https://api.adsb.lol/v2/point/%.3f/%.3f/%d", s.lat, s.lon, mil)).getJSONArray("ac"); } catch (IOException | JSONException e) { return hent(String.format(Locale.ROOT, "https://opendata.adsb.fi/api/v3/lat/%.3f/lon/%.3f/dist/%d", s.lat, s.lon, mil)).getJSONArray("ac"); }
    }
    private static boolean les(JSONObject o, Ting t, Oppsett.Sted s) {
        double la = o.optDouble("lat"), lo = o.optDouble("lon"), h = o.optDouble("alt_baro"); if (Double.isNaN(la) || Double.isNaN(lo) || Double.isNaN(h) || o.optDouble("seen_pos", 0) > 30) return false; // på bakken står det «ground»
        t.hoyde = Math.max(0, h / FOT_PER_KM * 1000); t.fart = o.optDouble("gs", 0) * KNOP; t.kurs = o.optDouble("track", -1); t.flytt(la, lo, s.lat, s.lon); return true;
    }
    private static Ting fly(Context c, Oppsett.Sted s) throws IOException, JSONException {
        SharedPreferences p = lager(c); if (LocalDate.now(Kalender.NORGE).toString().equals(p.getString("dag", "")) && p.getInt("antall", 0) >= MAKS_FLY_PER_DAG) return null; JSONArray a = luft(s, 5); Ting best = null;
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Ting t = new Ting(); t.id = o.optString("hex"); String type = o.optString("t"); t.heli = o.optString("category").equals("A7") || type.matches("(EC|AS|H1|H2|A1[0-9]{2}|S92|EH10|B4[01]|R[246]4|BK17|NH90).*"); if (t.id.isEmpty() || !les(o, t, s) || t.km > NAER_KM || t.hoyde > (t.heli ? HELI_MAKS_M : FLY_MAKS_M) || sett(c, t.id)) continue; t.kallesignal = o.optString("flight").trim(); t.navn = type; if (best == null || t.km < best.km) best = t; }
        if (best != null) omtal(best); return best;
    }
    private static String sted(JSONObject r, String hva) { JSONObject x = r.optJSONObject(hva); String s = x == null ? "" : x.optString("municipality"); return s.equals("Hadsel") ? "Stokmarknes" : s.equals("Alstahaug") ? "Sandnessjøen" : s; }
    /** Tittel, linje og bilde. Vet vi ikke hvem det er, sier vi bare at det er et fly. */
    private static void omtal(Ting t) {
        String eier = "", fra = "", til = "", type = t.navn; try { JSONObject x = hent("https://api.adsbdb.com/v0/aircraft/" + URLEncoder.encode(t.id, "UTF-8")).getJSONObject("response").getJSONObject("aircraft"); eier = x.optString("registered_owner"); } catch (IOException | JSONException ignorert) { }
        if (!t.heli && t.kallesignal.matches("[A-Z0-9]{3,8}")) try { JSONObject x = hent("https://api.adsbdb.com/v0/callsign/" + t.kallesignal).getJSONObject("response").getJSONObject("flightroute"); fra = sted(x, "origin"); til = sted(x, "destination"); } catch (IOException | JSONException ignorert) { }
        String selskap = t.kallesignal.startsWith("WIF") || eier.startsWith("Wider") ? "Widerøe" : t.kallesignal.matches("(NOZ|NAX|NSZ).*") ? "Norwegian" : t.kallesignal.startsWith("SAS") ? "SAS" : ""; t.navn = "";
        if (t.heli) { String e = eier.toLowerCase(Locale.ROOT); boolean lege = e.contains("luftambulanse") || e.contains("lufttransport") || e.contains("air ambulance"), redning = e.contains("air force") || e.contains("luftforsvar") || type.equals("EH10"); t.tittel = lege ? "Legehelikopteret flyr forbi" : redning ? "Redningshelikopteret flyr forbi" : "Et helikopter flyr forbi"; t.bilde = "helikopter"; }
        else { t.tittel = (selskap.isEmpty() ? "Et fly" : selskap) + (til.isEmpty() || til.equals(fra) ? selskap.isEmpty() ? " flyr forbi" : "-flyet er her" : " på vei til " + til); t.bilde = selskap.equals("Widerøe") && type.startsWith("DH8") ? "wideroe" : selskap.equals("Norwegian") ? "norwegian" : "fly"; }
        t.linje = fra.isEmpty() || fra.equals(til) ? t.kurs < 0 ? "" : "På vei " + retning(t.kurs) : "Lettet fra " + fra;
    }
    static String retning(double k) { return new String[]{"nordover", "nordøstover", "østover", "sørøstover", "sørover", "sørvestover", "vestover", "nordvestover"}[(int) Math.floorMod(Math.round(k / 45), 8L)]; }

    // --- Hurtigruta og Havila
    /** Ankomst, avgang, og 1 for Havila. */
    private static List<long[]> anlop = new ArrayList<>(); private static long anlopHentet;
    private static void hentAnlop() throws IOException, JSONException {
        if (anlopHentet != 0 && SystemClock.elapsedRealtime() - anlopHentet < 15 * MIN) return; HttpURLConnection h = (HttpURLConnection) new URL("https://api.entur.io/journey-planner/v3/graphql").openConnection();
        try { h.setConnectTimeout(12_000); h.setReadTimeout(20_000); h.setRequestMethod("POST"); h.setDoOutput(true); h.setRequestProperty("Content-Type", "application/json"); h.setRequestProperty("ET-Client-Name", "willumsen-bestemormeny");
            String q = "{ stopPlace(id: \"NSR:StopPlace:58051\") { estimatedCalls(numberOfDepartures: 6, timeRange: 86400, arrivalDeparture: both) { expectedArrivalTime expectedDepartureTime cancellation serviceJourney { line { publicCode } } } } }"; try (java.io.OutputStream u = h.getOutputStream()) { u.write(new JSONObject().put("query", q).toString().getBytes(StandardCharsets.UTF_8)); } if (h.getResponseCode() != 200) throw new IOException("Entur svarte " + h.getResponseCode());
            JSONArray a; try (java.io.InputStream i = h.getInputStream()) { a = new JSONObject(new String(Oppsett.les(i, 300_000), StandardCharsets.UTF_8)).getJSONObject("data").getJSONObject("stopPlace").getJSONArray("estimatedCalls"); } List<long[]> r = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) { JSONObject x = a.getJSONObject(i); if (x.optBoolean("cancellation")) continue; r.add(new long[]{OffsetDateTime.parse(x.getString("expectedArrivalTime")).toInstant().toEpochMilli(), OffsetDateTime.parse(x.getString("expectedDepartureTime")).toInstant().toEpochMilli(), x.getJSONObject("serviceJourney").getJSONObject("line").optString("publicCode").startsWith("HAV") ? 1 : 0}); } anlop = r; anlopHentet = SystemClock.elapsedRealtime();
        } finally { h.disconnect(); }
    }
    /** Ruta sier når det er verdt å lytte, men skipet vises først når det faktisk er på vei inn. */
    private static Ting skip(Context c, Oppsett.Sted s) throws IOException, JSONException {
        try { hentAnlop(); } catch (IOException | JSONException e) { if (anlop.isEmpty()) return null; } long na = System.currentTimeMillis();
        for (int i = 0; i < anlop.size(); i++) { long[] x = anlop.get(i); String id = "skip" + x[0] / (6 * 3600_000L); if (na < x[0] - 20 * MIN || na > x[0] + 40 * MIN || na >= x[1] || sett(c, id)) continue; Ais.Posisjon p = Ais.finn(SKIP.keySet(), 12_000, s.lat, s.lon, NAER_KM); if (p == null || p.knop < 3) return null;
            Ting t = new Ting(); t.skip = true; t.id = id; t.mmsi = p.mmsi; t.navn = SKIP.getOrDefault(p.mmsi, ""); boolean h = t.navn.isEmpty() ? x[2] == 1 : t.navn.startsWith("Havila"); t.tittel = h ? "Havila" : "Hurtigruten"; t.linje = t.navn.isEmpty() ? "" : "Skipet heter " + t.navn; t.bilde = t.navn.toLowerCase(Locale.ROOT).replace("å", "a").replaceAll("[^a-z]", ""); t.avgang = x[1]; ta(t, p, s); return t; }
        return null;
    }
    private static void ta(Ting t, Ais.Posisjon p, Oppsett.Sted s) { t.fart = p.knop * KNOP; t.kurs = p.kurs; t.flytt(p.lat, p.lon, s.lat, s.lon); }

    /** Fersk posisjon for det som vises. Falskt når det ikke lenger er å finne. Kalles utenfor hovedtråden. */
    static boolean oppdater(Context c, Ting t) {
        Oppsett.Sted s = Oppsett.les(c).steder.get(0); try {
            if (t.skip) { Ais.Posisjon p = Ais.finn(Collections.singleton(t.mmsi), 10_000, s.lat, s.lon, 60); if (p == null) return false; ta(t, p, s); return true; }
            JSONArray a = luft(s, 12); for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).optString("hex").equals(t.id)) return les(a.getJSONObject(i), t, s); } catch (IOException | JSONException | RuntimeException e) { Log.i("Meny", "I nærheten: " + e.getMessage()); } return false;
    }
}
