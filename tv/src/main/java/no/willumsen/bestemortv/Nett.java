package no.willumsen.bestemortv;

import android.content.Context;
import android.graphics.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.*;
import java.util.*;
import org.json.*;

/** Det lille TV-en henter selv: bilder, og hva som går på kanalene nå. */
final class Nett {
    private Nett() { }
    static byte[] last(String adr, int maks) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(adr).openConnection(); h.setConnectTimeout(12_000); h.setReadTimeout(20_000);
        try { if (h.getResponseCode() != 200) throw new IOException("Svar " + h.getResponseCode()); try (InputStream i = h.getInputStream()) { ByteArrayOutputStream u = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = i.read(b)) > 0) { u.write(b, 0, n); if (u.size() > maks) throw new IOException("For stort"); } return u.toByteArray(); } } finally { h.disconnect(); }
    }
    static boolean lov(String adr) { return adr.startsWith("https://") && String.valueOf(URI.create(adr.replace(" ", "%20")).getHost()).matches("(.+\\.)?(nrk\\.no|ytimg\\.com)|tvguide\\.vg\\.no"); }
    /** NRK lager bildet i den bredden vi ber om, når adressen slutter på et tall. */
    static Bitmap bilde(Context c, String adr) {
        try {
            if (!lov(adr)) return null; String stor = adr.contains("gfx.nrk.no") ? adr.replaceFirst("/\\d{2,4}$", "/1920") : adr; File f = new File(c.getCacheDir(), "b" + Integer.toHexString(adr.hashCode()) + ".jpg");
            if (!f.exists()) { byte[] d; try { d = last(stor, 6_000_000); } catch (IOException e) { d = last(adr, 6_000_000); } rydd(c); Files.write(f.toPath(), d); } else f.setLastModified(System.currentTimeMillis());
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); o.inSampleSize = 1; while (o.outWidth / (o.inSampleSize * 2) >= 1280) o.inSampleSize *= 2; o.inJustDecodeBounds = false; o.inPreferredConfig = Bitmap.Config.RGB_565; Bitmap b = BitmapFactory.decodeFile(f.getPath(), o); if (b == null) f.delete(); return b;
        } catch (IOException | RuntimeException e) { return null; }
    }
    private static void rydd(Context c) { File[] a = c.getCacheDir().listFiles((d, n) -> n.startsWith("b") && n.endsWith(".jpg")); if (a == null || a.length < 60) return; Arrays.sort(a, Comparator.comparingLong(File::lastModified)); for (int i = 0; i < a.length - 40; i++) a[i].delete(); }

    private static OffsetDateTime tid(String s) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("/Date\\((\\d+)").matcher(s); return m.find() ? Instant.ofEpochMilli(Long.parseLong(m.group(1))).atZone(ZoneId.of("Europe/Oslo")).toOffsetDateTime() : OffsetDateTime.parse(s); }
    /** Oppdaterer kortet for en kanal: hva som går nå, bildet, og hvor langt det er kommet. */
    static void kanal(JSONObject kort, String id) {
        try {
            JSONArray a = new JSONArray(new String(last("https://psapi.nrk.no/epg/" + id, 8_000_000), StandardCharsets.UTF_8)).getJSONObject(0).getJSONArray("entries"); OffsetDateTime na = OffsetDateTime.now();
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i); OffsetDateTime s = tid(x.getString("plannedStart")), e = s.plus(Duration.parse(x.getString("duration"))); if (!e.isAfter(na)) continue; boolean snart = s.isAfter(na); // sendepause: vis det første som kommer
                ZonedDateTime k = (snart ? s : e).atZoneSameInstant(ZoneId.of("Europe/Oslo")); kort.put("navn", x.getString("title")).put("under", (snart ? "Begynner klokka " : "Til klokka ") + k.getHour() + (k.getMinute() == 0 ? "" : String.format(Locale.ROOT, ".%02d", k.getMinute()))).put("del", snart ? 0 : Duration.between(s, na).getSeconds() / (double) Math.max(1, Duration.between(s, e).getSeconds())).put("slutt", (snart ? s : e).toInstant().toEpochMilli());
                JSONObject b = x.optJSONObject("image"); JSONArray w = b == null ? null : b.optJSONArray("webImages"); String best = ""; int bb = 0; for (int j = 0; w != null && j < w.length(); j++) { int p = w.getJSONObject(j).optInt("pixelWidth"); if (p > bb && p <= 1920) { bb = p; best = w.getJSONObject(j).optString("imageUrl"); } } if (!best.isEmpty()) kort.put("bilde", best); return;
            }
        } catch (IOException | JSONException | RuntimeException e) { android.util.Log.w("BTV", "Sendeplan: " + e.getMessage()); }
    }
}
