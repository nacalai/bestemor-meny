package no.willumsen.bestemormeny;

import android.app.*;
import android.content.Context;
import android.net.*;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.json.*;

/**
 * Driftslogg for den som hjelper til: strøm, nett, oppdateringer, feil og fjernstyring. Ligger bare på nettbrettet, i sju døgn.
 * Hva hun ser på, leser eller hvem hun snakker med, skrives aldri ned.
 */
final class Logg {
    private Logg() { }
    private static final int MAKS = 400; private static final long HOLDBAR = 7 * 86_400_000L;
    private static File fil(Context c) { return new File(c.getFilesDir(), "driftslogg.txt"); }
    static void skriv(Context c, String slag, String hva) {
        new Thread(() -> { synchronized (Logg.class) { try {
            List<String> l = linjer(c); l.add(new JSONObject().put("t", System.currentTimeMillis()).put("s", slag).put("h", hva.length() > 200 ? hva.substring(0, 200) : hva).toString());
            if (l.size() > MAKS) l = l.subList(l.size() - MAKS, l.size()); Files.write(fil(c).toPath(), String.join("\n", l).getBytes(StandardCharsets.UTF_8));
        } catch (IOException | JSONException | RuntimeException e) { android.util.Log.w("Meny", "Loggen: " + e.getMessage()); } } }).start();
    }
    private static List<String> linjer(Context c) throws IOException { File f = fil(c); return f.exists() ? new ArrayList<>(Files.readAllLines(f.toPath())) : new ArrayList<>(); }
    static synchronized JSONArray les(Context c) {
        JSONArray r = new JSONArray(); try { List<String> l = linjer(c); for (int i = l.size() - 1; i >= 0; i--) try { JSONObject o = new JSONObject(l.get(i)); if (System.currentTimeMillis() - o.optLong("t") < HOLDBAR) r.put(o); } catch (JSONException ignorert) { } } catch (IOException ignorert) { } return r;
    }
    private static String hvorfor(Context c) { try { List<ApplicationExitInfo> l = c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(null, 0, 1); if (l.isEmpty()) return ""; switch (l.get(0).getReason()) { case ApplicationExitInfo.REASON_LOW_MEMORY: return ": nettbrettet manglet minne"; case ApplicationExitInfo.REASON_CRASH: case ApplicationExitInfo.REASON_CRASH_NATIVE: return ": den krasjet"; case ApplicationExitInfo.REASON_ANR: return ": den hang"; case ApplicationExitInfo.REASON_USER_REQUESTED: case ApplicationExitInfo.REASON_USER_STOPPED: return ": den ble stoppet"; default: return ""; } } catch (RuntimeException e) { return ""; } }
    /** Ved oppstart: hvilken versjon, og om appen krasjet sist. */
    static void oppstart(Context c) {
        android.content.SharedPreferences p = Oppsett.lager(c); int for_ = p.getInt("loggVersjon", 0); boolean ny = for_ != BuildConfig.VERSION_CODE; p.edit().putInt("loggVersjon", BuildConfig.VERSION_CODE).apply();
        skriv(c, "app", ny ? "Oppdatert til versjon " + BuildConfig.VERSION_CODE : SystemClock.elapsedRealtime() < 5 * 60_000L ? "Nettbrettet er slått på" : "Appen startet på nytt" + hvorfor(c));
        if (ny) return;
        try { List<ApplicationExitInfo> l = c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(null, 0, 1); if (!l.isEmpty() && l.get(0).getTimestamp() > p.getLong("loggKrasj", 0)) { int g = l.get(0).getReason(); if (g == ApplicationExitInfo.REASON_CRASH || g == ApplicationExitInfo.REASON_CRASH_NATIVE || g == ApplicationExitInfo.REASON_ANR) skriv(c, "feil", (g == ApplicationExitInfo.REASON_ANR ? "Appen hang: " : "Appen krasjet: ") + l.get(0).getDescription()); p.edit().putLong("loggKrasj", l.get(0).getTimestamp()).apply(); } } catch (RuntimeException ignorert) { }
    }
    /** Sier fra når nettet har vært borte i mer enn to minutter. */
    static ConnectivityManager.NetworkCallback nett(Context c) {
        Handler h = new Handler(Looper.getMainLooper()); long[] borte = {0}; boolean[] skrevet = {false}; Runnable r = () -> { skrevet[0] = true; skriv(c, "nett", "Mistet nettet"); };
        ConnectivityManager.NetworkCallback k = new ConnectivityManager.NetworkCallback() {
            @Override public void onLost(Network n) { h.post(() -> { if (borte[0] == 0) borte[0] = SystemClock.elapsedRealtime(); h.removeCallbacks(r); h.postDelayed(r, 120_000L); }); }
            @Override public void onAvailable(Network n) { h.post(() -> { h.removeCallbacks(r); if (skrevet[0]) { skrevet[0] = false; skriv(c, "nett", "Nettet er tilbake etter " + Math.max(2, (SystemClock.elapsedRealtime() - borte[0]) / 60_000) + " min"); } borte[0] = 0; }); }
        };
        try { c.getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(k); return k; } catch (RuntimeException e) { return null; }
    }
}
