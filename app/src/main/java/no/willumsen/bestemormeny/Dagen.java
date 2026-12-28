package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import org.json.*;

/** På denne dagen. Hendelsene er valgt ut på forhånd og ligger på nettbrettet, bare bildet og artikkelen hentes fra norsk Wikipedia. Den første har alltid bilde. */
final class Dagen {
    private Dagen() { }
    static final class Hendelse { int aar; String tekst, artikkel, bilde; float form; }
    static final class Fodt { int aar; String navn, hva; }
    static final class Dag { String navnedag = ""; final List<Hendelse> hendt = new ArrayList<>(); final List<Fodt> fodt = new ArrayList<>(); }

    private static volatile JSONObject dager;
    static Dag dag(Context c, LocalDate d) {
        Dag r = new Dag();
        try {
            if (dager == null) try (InputStream i = c.getAssets().open("dager.json")) { dager = new JSONObject(new String(Oppsett.les(i, 4_000_000), StandardCharsets.UTF_8)); }
            JSONObject o = dager.optJSONObject(String.format(Locale.ROOT, "%02d-%02d", d.getMonthValue(), d.getDayOfMonth())); if (o == null) return r;
            r.navnedag = o.optString("n"); JSONArray h = o.getJSONArray("h"), f = o.getJSONArray("f");
            for (int i = 0; i < h.length(); i++) { JSONArray a = h.getJSONArray(i); Hendelse x = new Hendelse(); x.aar = a.getInt(0); x.tekst = a.getString(1); x.artikkel = a.getString(2); x.bilde = a.getString(3); x.form = (float) a.getDouble(4); r.hendt.add(x); }
            for (int i = 0; i < f.length(); i++) { JSONArray a = f.getJSONArray(i); Fodt x = new Fodt(); x.aar = a.getInt(0); x.navn = a.getString(1); x.hva = a.getString(2); r.fodt.add(x); }
        } catch (IOException | JSONException e) { android.util.Log.w("Meny", "Dagen: " + e); }
        return r;
    }
    /** Bildet lagres på nettbrettet, så det er der hele dagen selv om nettet faller ut. Kalles utenfor hovedtråden. */
    static Bitmap bilde(Context c, Hendelse h) {
        if (h.bilde.isEmpty()) return null; File m = new File(c.getCacheDir(), "dagen"), f = new File(m, Integer.toHexString(h.bilde.hashCode()) + ".webp"); Bitmap b = f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null; if (b != null) return b;
        b = Nyheter.bilde(Oppslag.filsti(h.bilde, 960), 700); if (b == null) return null;
        m.mkdirs(); File[] gamle = m.listFiles(); if (gamle != null) for (File g : gamle) if (System.currentTimeMillis() - g.lastModified() > 3 * 86_400_000L) g.delete();
        File ny = new File(m, f.getName() + ".ny"); try (OutputStream u = new FileOutputStream(ny)) { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 85, u); } catch (IOException e) { ny.delete(); return b; } if (!ny.renameTo(f)) ny.delete(); return b;
    }
}
