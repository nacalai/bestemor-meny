package no.willumsen.bestemormeny;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.*;
import android.webkit.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.json.*;

/**
 * Gjør artikler klare uten å åpne avisens side: henter bare HTML-en, uten skript, reklame og bilder, og plukker ut teksten.
 * Sakene hun ser på skjermen gjøres klare på forhånd. Alt skjer på hovedtråden, bortsett fra selve hentingen.
 */
final class Leser {
    private static final long FERSK = 10 * 60_000L, HOLDBAR = 3 * 86_400_000L;
    private static Leser en;
    static Leser hos(Context c) { if (en == null) en = new Leser(c.getApplicationContext()); return en; }
    static void slipp() { if (en != null) { en.nett.destroy(); en.bak.shutdownNow(); en = null; } }

    private final Context c; private final WebView nett; private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newFixedThreadPool(3); private boolean klar; private final List<Runnable> naarKlar = new ArrayList<>();
    private final Map<String, List<Consumer<JSONObject>>> venter = new HashMap<>(); private final Map<String, Long> forsokt = new HashMap<>();

    @SuppressLint("SetJavaScriptEnabled") private Leser(Context c) {
        this.c = c; nett = new WebView(c); WebSettings s = nett.getSettings(); s.setJavaScriptEnabled(true); s.setBlockNetworkLoads(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        nett.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView w, String u) { if (klar) return; try (InputStream i = c.getAssets().open("Readability.js"); InputStream k = c.getAssets().open("les.js")) { w.evaluateJavascript(new String(Oppsett.les(i, 500_000), StandardCharsets.UTF_8) + "\n" + new String(Oppsett.les(k, 100_000), StandardCharsets.UTF_8) + "\n;1", x -> { klar = true; for (Runnable r : naarKlar) r.run(); naarKlar.clear(); }); } catch (IOException e) { android.util.Log.w("Meny", "Leseren startet ikke", e); } }
            @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail d) { if (en == Leser.this) { en = null; bak.shutdownNow(); w.destroy(); for (String a : new ArrayList<>(venter.keySet())) svar(a, null); } return true; }
        });
        nett.loadDataWithBaseURL("https://leser.invalid/", "<!doctype html><title>x</title>", "text/html", "utf-8", null);
    }
    private File fil(String adr) { File m = new File(c.getCacheDir(), "saker2"); m.mkdirs(); return new File(m, Integer.toHexString(adr.hashCode()) + "-" + adr.length() + ".json"); }
    private JSONObject lagret(String adr, long alder) { File f = fil(adr); if (!f.exists() || System.currentTimeMillis() - f.lastModified() > alder) return null; try { return new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException e) { return null; } }

    /** Gjør en sak klar i det stille. */
    void forbered(String adr) { Long f = forsokt.get(adr); if (f != null && SystemClock.elapsedRealtime() - f < FERSK || venter.containsKey(adr) || lagret(adr, FERSK) != null) return; hent(adr, null); }
    /** Svarer på hovedtråden. Null betyr at saken må vises på den gamle måten. Er den alt gjort klar, kommer svaret med en gang. */
    void les(String adr, Consumer<JSONObject> ferdig) { JSONObject o = lagret(adr, FERSK); if (o != null) ferdig.accept(o); else hent(adr, ferdig); }

    private void hent(String adr, Consumer<JSONObject> ferdig) {
        List<Consumer<JSONObject>> l = venter.get(adr); if (l != null) { if (ferdig != null) l.add(ferdig); return; }
        l = new ArrayList<>(); if (ferdig != null) l.add(ferdig); venter.put(adr, l); forsokt.put(adr, SystemClock.elapsedRealtime());
        bak.execute(() -> {
            String h = null; try { h = side(adr); } catch (IOException | RuntimeException e) { android.util.Log.w("Meny", "Saken svarte ikke: " + e.getMessage()); }
            final String html = h; hoved.post(() -> { if (html == null) svar(adr, lagret(adr, HOLDBAR)); else if (klar) plukk(adr, html); else naarKlar.add(() -> plukk(adr, html)); });
        });
    }
    private void plukk(String adr, String html) {
        nett.evaluateJavascript("lesHtml(" + JSONObject.quote(html).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029") + "," + JSONObject.quote(adr) + ")", v -> {
            JSONObject o = null; try { o = new JSONObject((String) new JSONTokener(v).nextValue()); if (!o.optBoolean("ok") && !o.optBoolean("laast")) o = null; } catch (JSONException | ClassCastException e) { android.util.Log.w("Meny", "Saken lot seg ikke lese"); }
            if (o != null) { final String t = o.toString(); final File f = fil(adr); try { bak.execute(() -> { try { Files.write(f.toPath(), t.getBytes(StandardCharsets.UTF_8)); } catch (IOException ignorert) { } }); } catch (RejectedExecutionException ignorert) { } }
            svar(adr, o);
        });
    }
    private void svar(String adr, JSONObject o) { List<Consumer<JSONObject>> l = venter.remove(adr); if (l != null) for (Consumer<JSONObject> x : l) x.accept(o); }

    private static String side(String adr) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(adr).openConnection(); h.setConnectTimeout(6000); h.setReadTimeout(8000);
        h.setRequestProperty("User-Agent", "BestemorsMeny/1.0 (privat RSS-leser)"); h.setRequestProperty("Accept", "text/html");
        try {
            if (h.getResponseCode() != 200) throw new IOException("Svar " + h.getResponseCode()); String type = String.valueOf(h.getContentType()); if (!type.contains("html")) throw new IOException("Ikke en nettside");
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("charset=\"?([A-Za-z0-9_-]+)").matcher(type); java.nio.charset.Charset k = StandardCharsets.UTF_8; if (m.find()) try { k = java.nio.charset.Charset.forName(m.group(1)); } catch (IllegalArgumentException ignorert) { }
            try (InputStream i = h.getInputStream()) { return new String(Oppsett.les(i, 3_000_000), k); }
        } finally { h.disconnect(); }
    }
    /** Rydder bort saker eldre enn tre døgn. */
    static void rydd(Context c) { File[] f = new File(c.getCacheDir(), "saker2").listFiles(); if (f != null) for (File x : f) if (System.currentTimeMillis() - x.lastModified() > HOLDBAR) x.delete(); }
}
