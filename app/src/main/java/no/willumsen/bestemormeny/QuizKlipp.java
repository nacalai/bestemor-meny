package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/**
 * Korte klipp fra NRK i quizen. NRK deler programmene i biter på rundt fem sekunder. Bare de bitene spørsmålet trenger, lastes ned på forhånd,
 * så klippet starter med en gang og bruker lite data. Filene slettes før neste runde.
 */
final class QuizKlipp extends FrameLayout implements TextureView.SurfaceTextureListener {
    static final int HOYDE_SE = 540, HOYDE_HOR = 360; private static final int MAKS_SVAR = 600_000, MAKS_BIT = 4_000_000, MAKS_BITER = 4; private static final Pattern HOYDE = Pattern.compile("RESOLUTION=\\d+x(\\d+)"); private static final float GAMMELT_TV = 4 / 3f;
    private static volatile File mappe;

    /** Gjør klar for en ny runde: klippene fra forrige er brukt opp. */
    static void nyRunde(Context c) { File m = new File(c.getCacheDir(), "quizklipp"); m.mkdirs(); File[] f = m.listFiles(); if (f != null) for (File x : f) if (!x.delete()) android.util.Log.w("Meny", "Quiz: fikk ikke slettet " + x.getName()); mappe = m; }

    /** Henter bitene og gir stien til fila. Arg er «program,første bit,antall». Kjøres utenfor hovedtråden. */
    static String hent(String arg, int maksHoyde) throws IOException, JSONException {
        String[] a = arg.split(","); int fra = Integer.parseInt(a[1]), antall = Math.min(MAKS_BITER, Integer.parseInt(a[2])); if (mappe == null || !a[0].matches("[A-Z]{4}\\d{8}")) throw new IOException("klipp"); File ferdig = new File(mappe, a[0] + "-" + fra + "-" + maksHoyde + ".ts"); if (ferdig.exists()) return ferdig.getPath();
        JSONObject m = new JSONObject(tekst("https://psapi.nrk.no/playback/manifest/program/" + a[0])); if (!m.optString("playability").equals("playable") || !m.getJSONObject("availability").optBoolean("externalEmbeddingAllowed", false)) throw new IOException("ikke tilgjengelig"); JSONObject s = m.getJSONObject("playable").getJSONArray("assets").getJSONObject(0); if (s.optBoolean("encrypted", false)) throw new IOException("ikke tilgjengelig");
        String hoved = s.getString("url"), valgt = variant(hoved, tekst(hoved), maksHoyde); List<String> biter = linjer(tekst(valgt)); if (fra + antall > biter.size()) throw new IOException("klippet er for kort");
        File halv = new File(mappe, ferdig.getName() + ".del"); try (OutputStream u = new FileOutputStream(halv)) { for (int i = fra; i < fra + antall; i++) u.write(Nyheter.last(trygg(valgt, biter.get(i)), MAKS_BIT)); } if (!halv.renameTo(ferdig)) throw new IOException("lagring"); return ferdig.getPath();
    }
    private static String tekst(String u) throws IOException { return new String(Nyheter.last(u, MAKS_SVAR), StandardCharsets.UTF_8); }
    private static String trygg(String fra, String til) throws IOException { String u = new URL(new URL(fra), til).toString(); if (!u.startsWith("https://")) throw new IOException("adresse"); return u; }
    private static List<String> linjer(String t) { List<String> r = new ArrayList<>(); for (String l : t.split("\\R")) if (!l.isEmpty() && l.charAt(0) != '#') r.add(l); return r; }
    /** Den skarpeste som ikke er større enn vi trenger, ellers den minste. */
    private static String variant(String hoved, String t, int maks) throws IOException {
        String[] l = t.split("\\R"); String best = null; int naa = 0; for (int i = 0; i + 1 < l.length; i++) { Matcher m = HOYDE.matcher(l[i]); if (!m.find()) continue; int h = Integer.parseInt(m.group(1)); if (best == null || (naa > maks ? h < naa : h > naa && h <= maks)) { best = l[i + 1]; naa = h; } } if (best == null) throw new IOException("ingen strøm"); return trygg(hoved, best);
    }

    // --- flaten klippet vises på
    private final TextureView bilde; private Surface flate; private Runnable klar;
    QuizKlipp(Context c) { super(c); setBackground(MenyActivity.flate(c, 0xFF241019, 36)); setClipToOutline(true); bilde = new TextureView(c); bilde.setSurfaceTextureListener(this); addView(bilde, new LayoutParams(-1, -1)); setContentDescription("Filmklipp"); }
    Surface flate() { return flate; }
    /** Kjøres når det er noe å vise klippet på. */
    void naarKlar(Runnable r) { if (flate != null) r.run(); else klar = r; }
    /** Det siste bildet slik det ble vist, til siden med svaret. Flaten gir det uten tilpasningen, så den legges på her. */
    Bitmap siste() { Bitmap b = flate == null ? null : bilde.getBitmap(); if (b == null) return null; Bitmap r = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888); new Canvas(r).drawBitmap(b, bilde.getTransform(null), new Paint(Paint.FILTER_BITMAP_FLAG)); return r; }
    /** Gamle klipp har svarte kanter på sidene. Bildet fyller høyden, og kantene faller utenfor. Er feltet bredere enn et gammelt TV-bilde, kuttes det litt oppe og nede i stedet. */
    void tilpass(int b, int h) { if (b <= 0 || h <= 0 || getWidth() == 0) return; float felt = getWidth() / (float) getHeight(), form = b / (float) h, s = Math.max(1, felt / GAMMELT_TV); Matrix m = new Matrix(); m.setScale(form / felt * s, s, getWidth() / 2f, getHeight() / 2f); bilde.setTransform(m); }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int b, int h) { flate = new Surface(s); Runnable r = klar; klar = null; if (r != null) r.run(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int b, int h) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { klar = null; if (flate != null) { flate.release(); flate = null; } return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }
}
