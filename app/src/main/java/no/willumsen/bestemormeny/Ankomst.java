package no.willumsen.bestemormeny;

import android.content.*;
import android.os.SystemClock;
import java.io.IOException;
import java.net.*;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/**
 * «Nicolai er her!» når mobilen hans kobler seg på wifien. Spør bare den ene adressen som er lagt inn («ankomst» i /lokalt), og bare med samtykke fra eieren.
 * Ingenting logges eller sendes videre. Android viser ikke apper hvem som er på nettet, så nettbrettet må spørre selv.
 */
final class Ankomst {
    private Ankomst() { }
    private static final long HVERT_MS = 12_000, VENT_PAA_SAMTALE_MS = 10 * 60_000L; private static final int SVAR_MS = 1500, NATT_FRA = 22, NATT_TIL = 8;
    private static final ExecutorService bak = Executors.newSingleThreadExecutor(); private static final Spor spor = new Spor(); private static String gjelder = "";
    private static volatile boolean spoer; private static volatile long neste, ventTil; private static volatile String venter;

    /** Skiller «kom nettopp» fra «mobilen sov litt». Borte betyr mange ubesvarte spørsmål på rad over minst to timer. */
    static final class Spor {
        static final long BORTE_MS = 2 * 3600_000L; static final int MINST = 20; long borteFra; int ubesvart;
        boolean kom(long na, boolean svarte) {
            if (!svarte) { if (borteFra == 0 || borteFra > na) borteFra = na; ubesvart++; return false; }
            boolean k = borteFra > 0 && na - borteFra >= BORTE_MS && ubesvart >= MINST; borteFra = 0; ubesvart = 0; return k;
        }
    }

    static void puls(Context c) {
        long na = SystemClock.elapsedRealtime(); String v = venter; if (v != null) { if (na > ventTil) venter = null; else if (!opptatt()) { venter = null; vis(c, v); } }
        if (spoer || na < neste) return; neste = na + HVERT_MS; JSONObject a = Lokalt.les(c).optJSONObject("ankomst"); if (a == null) return; String ip = a.optString("ip"), navn = a.optString("navn"); spoer = true; Context app = c.getApplicationContext();
        bak.execute(() -> { try { if (!sammeNett(ip)) return; if (sjekk(app, ip)) { venter = navn; ventTil = SystemClock.elapsedRealtime() + VENT_PAA_SAMTALE_MS; } } catch (IOException | RuntimeException e) { android.util.Log.w("Meny", "Ankomst: " + e.getClass().getSimpleName()); } finally { spoer = false; } });
    }
    /** Husker når mobilen forsvant, også om appen starter på nytt. */
    private static boolean sjekk(Context c, String ip) throws IOException {
        SharedPreferences l = c.getSharedPreferences("ankomst", Context.MODE_PRIVATE); if (!gjelder.equals(ip)) { gjelder = ip; spor.borteFra = ip.equals(l.getString("ip", "")) ? l.getLong("borteFra", 0) : 0; spor.ubesvart = 0; }
        InetAddress m = InetAddress.getByName(ip); long for_ = spor.borteFra; boolean k = spor.kom(System.currentTimeMillis(), m.isReachable(SVAR_MS) || m.isReachable(SVAR_MS)); if (spor.borteFra != for_) l.edit().putString("ip", ip).putLong("borteFra", spor.borteFra).apply(); return k;
    }
    /** Er nettbrettet selv borte fra wifien, sier det ingenting om mobilen. */
    private static boolean sammeNett(String ip) throws SocketException {
        String start = ip.substring(0, ip.lastIndexOf('.') + 1); for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isUp()) for (InetAddress a : Collections.list(n.getInetAddresses())) if (a instanceof Inet4Address && a.isSiteLocalAddress() && a.getHostAddress().startsWith(start)) return true; return false;
    }
    static boolean opptatt() { return KnappService.naaSamtale() || RingerService.ringer; }
    static boolean natt() { int t = LocalTime.now(Kalender.NORGE).getHour(); return t >= NATT_FRA || t < NATT_TIL; }
    private static void vis(Context c, String navn) { c.startActivity(new Intent(c, AnkomstActivity.class).putExtra("navn", navn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
}
