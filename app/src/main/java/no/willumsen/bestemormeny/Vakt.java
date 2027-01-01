package no.willumsen.bestemormeny;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/**
 * Livstegn til Home Assistant hjemme hos familien, som varsler når noe er alvorlig galt eller når livstegnet uteblir.
 * Sender bare temperatur, batteri og om hjelpen ved anrop er på. Aldri hva hun gjør. Adressen er hemmelig og ligger bare på nettbrettet («varsel» i /lokalt).
 */
final class Vakt {
    private Vakt() { }
    static final String LIVSTEGN = "livstegn"; private static final long HVERT_MS = 15 * 60_000L, SOVER_MS = 60 * 60_000L, FORSOK_MS = 60_000L; private static final int VENT_MS = 15_000; private static final double VARMT = 45;
    private static volatile long sist, neste; private static volatile String sistTilstand = ""; private static volatile boolean sender;

    /** Fra pulsen: hvert kvarter, og med en gang noe viktig endrer seg. Alarmen tar over når nettbrettet sover. */
    static void puls(Context c) {
        long na = SystemClock.elapsedRealtime(); if (sender || na < neste) return; String t = (Lading.grader >= VARMT) + " " + (Lading.prosent <= 10 && !Lading.lader) + " " + hjelp(c); if (sist > 0 && na - sist < HVERT_MS && t.equals(sistTilstand)) return; send(c, t);
    }
    /** Fra alarmen. Vekker nettbrettet et øyeblikk én gang i timen. */
    static void alarm(Context c) { if (!sender) send(c, sistTilstand); }
    private static boolean hjelp(Context c) { return RingerService.koblet && android.provider.Settings.canDrawOverlays(c); }

    private static void send(Context x, String tilstand) {
        Context c = x.getApplicationContext(); String adr = Lokalt.les(c).optString("varsel"); neste = SystemClock.elapsedRealtime() + FORSOK_MS; if (adr.isEmpty()) return;
        c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + SOVER_MS, PendingIntent.getForegroundService(c, 12, new Intent(c, KnappService.class).setAction(LIVSTEGN), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        String s; try { s = new JSONObject().put("grader", Lading.grader).put("batteri", Lading.prosent).put("lader", Lading.lader).put("hjelp", hjelp(c)).put("versjon", BuildConfig.VERSION_CODE).toString(); } catch (JSONException e) { throw new IllegalStateException(e); }
        sender = true; PowerManager.WakeLock w = c.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Meny:livstegn"); w.acquire(2L * VENT_MS + 5000);
        new Thread(() -> { try { post(adr, s); sist = SystemClock.elapsedRealtime(); sistTilstand = tilstand; } catch (IOException | RuntimeException e) { android.util.Log.w("Meny", "Livstegn: " + e.getClass().getSimpleName()); /* adressen er hemmelig, så den skrives ikke */ } finally { sender = false; if (w.isHeld()) w.release(); } }, "livstegn").start();
    }
    private static void post(String adr, String s) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(adr).openConnection(); h.setConnectTimeout(VENT_MS); h.setReadTimeout(VENT_MS); h.setRequestMethod("POST"); h.setDoOutput(true); h.setRequestProperty("Content-Type", "application/json"); try { try (OutputStream o = h.getOutputStream()) { o.write(s.getBytes(StandardCharsets.UTF_8)); } int k = h.getResponseCode(); if (k != 200) throw new IOException("svar " + k); } finally { h.disconnect(); }
    }
}
