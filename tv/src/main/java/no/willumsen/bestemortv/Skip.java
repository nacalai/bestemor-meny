package no.willumsen.bestemortv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.json.*;

/** Hurtigruten og Havila på Sortland, etter ruta hos Entur. Forsinkelser kommer med når rederiet melder dem dit. */
final class Skip {
    static final int NAER = 20; // minutter skipet er i sikte før og etter
    final long inn, ut; final boolean nordover, havila;
    Skip(long inn, long ut, boolean nordover, boolean havila) { this.inn = inn; this.ut = ut; this.nordover = nordover; this.havila = havila; }
    static volatile List<Skip> liste = new ArrayList<>(); static volatile long hentet;
    static void hent() {
        if (System.currentTimeMillis() - hentet < 10 * 60_000L) return;
        try {
            HttpURLConnection h = (HttpURLConnection) new URL("https://api.entur.io/journey-planner/v3/graphql").openConnection(); h.setConnectTimeout(12_000); h.setReadTimeout(20_000); h.setRequestMethod("POST"); h.setDoOutput(true); h.setRequestProperty("Content-Type", "application/json"); h.setRequestProperty("ET-Client-Name", "willumsen-bestemortv");
            String q = "{ stopPlace(id: \"NSR:StopPlace:58051\") { estimatedCalls(numberOfDepartures: 6, timeRange: 172800, arrivalDeparture: both) { expectedArrivalTime expectedDepartureTime cancellation destinationDisplay { frontText } serviceJourney { line { publicCode } } } } }"; try (OutputStream u = h.getOutputStream()) { u.write(new JSONObject().put("query", q).toString().getBytes(StandardCharsets.UTF_8)); }
            if (h.getResponseCode() != 200) throw new IOException("Svar " + h.getResponseCode()); ByteArrayOutputStream b = new ByteArrayOutputStream(); try (InputStream i = h.getInputStream()) { byte[] d = new byte[8192]; int n; while ((n = i.read(d)) > 0 && b.size() < 300_000) b.write(d, 0, n); }
            JSONArray a = new JSONObject(b.toString("UTF-8")).getJSONObject("data").getJSONObject("stopPlace").getJSONArray("estimatedCalls"); List<Skip> r = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) { JSONObject x = a.getJSONObject(i); if (x.optBoolean("cancellation")) continue; r.add(new Skip(OffsetDateTime.parse(x.getString("expectedArrivalTime")).toInstant().toEpochMilli(), OffsetDateTime.parse(x.getString("expectedDepartureTime")).toInstant().toEpochMilli(), x.getJSONObject("destinationDisplay").optString("frontText").contains("Kirkenes"), x.getJSONObject("serviceJourney").getJSONObject("line").optString("publicCode").startsWith("HAV"))); }
            liste = r; hentet = System.currentTimeMillis();
        } catch (IOException | JSONException | RuntimeException e) { android.util.Log.w("BTV", "Hurtigruta: " + e.getMessage()); }
    }
    /** Skipet som er i nærheten, eller det neste innen to timer. */
    static Skip naa(long t) { for (Skip s : liste) if (t > s.inn - 120 * 60_000L && t < s.ut + NAER * 60_000L) return s; return null; }
    String navn() { return havila ? "Havila" : "Hurtigruta"; }
    private static String kl(long t) { ZonedDateTime z = Instant.ofEpochMilli(t).atZone(ZoneId.of("Europe/Oslo")); return z.getHour() + String.format(Locale.ROOT, ".%02d", z.getMinute()); }
    String tekst(long t) { return t < inn ? navn() + " kommer " + kl(inn) : t < ut ? navn() + " er ved kai til " + kl(ut) : navn() + " er på vei " + (nordover ? "nordover" : "sørover"); }
    /** Fra kanten av bildet, inn til kaia ved husene, og ut igjen på den andre sida. */
    float x(long t) { float kai = .60f, fra = nordover ? -.12f : 1.12f, til = nordover ? 1.12f : -.12f, n = NAER * 60_000f; if (t < inn) { float f = Math.min(1, (inn - t) / n); return kai + (fra - kai) * f * f; } if (t < ut) return kai; float f = Math.min(1, (t - ut) / n); return kai + (til - kai) * f * f; }
}
