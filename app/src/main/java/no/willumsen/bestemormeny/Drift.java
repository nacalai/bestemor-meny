package no.willumsen.bestemormeny;

import android.app.usage.*;
import android.content.*;
import android.net.*;
import android.os.*;
import java.time.*;
import org.json.*;

/** Tall til statussiden: batterikurven det siste døgnet, hvor godt nettet er, og hvor mye data nettbrettet har brukt denne måneden. */
final class Drift {
    private Drift() { }
    private static final long HVERT_MS = 15 * 60_000L, DOGN_MS = 86_400_000L, DATA_MS = 10 * 60_000L; private static final int GODT = -65, SVAKT = -78; private static long sist, dataLest; private static long[] data = {-1, -1};
    private static SharedPreferences lager(Context c) { return c.getSharedPreferences("drift", Context.MODE_PRIVATE); }

    /** Fra pulsen. Ett punkt hvert kvarter, og når laderen kobles til eller fra. Et punkt er tid, prosent og om den lader. */
    private static Boolean ladet; static void puls(Context c) {
        boolean lader = Lading.lader; if (sist > 0 && SystemClock.elapsedRealtime() - sist < HVERT_MS && ladet != null && ladet == lader) return; sist = SystemClock.elapsedRealtime(); ladet = lader;
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); if (b == null) return; int p = 100 * b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)); long na = System.currentTimeMillis();
        try { JSONArray g = kurve(c), ny = new JSONArray(); for (int i = 0; i < g.length(); i++) if (na - g.getJSONArray(i).getLong(0) < DOGN_MS) ny.put(g.getJSONArray(i)); ny.put(new JSONArray().put(na).put(p).put(lader ? 1 : 0)); lager(c).edit().putString("kurve", ny.toString()).apply(); } catch (JSONException e) { lager(c).edit().remove("kurve").apply(); }
    }
    static JSONArray kurve(Context c) { try { return new JSONArray(lager(c).getString("kurve", "[]")); } catch (JSONException e) { return new JSONArray(); } }
    static String nett(Context c) {
        ConnectivityManager m = c.getSystemService(ConnectivityManager.class); String beste = ""; for (Network n : m.getAllNetworks()) { NetworkCapabilities k = m.getNetworkCapabilities(n); if (k == null || k.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue; if (k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) { int s = k.getSignalStrength(); return s == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED ? "wifi" : s >= GODT ? "wifi, godt" : s >= SVAKT ? "wifi, greit" : "wifi, svakt"; } beste = k.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "mobilnett" : "annet nett"; } return beste;
    }
    /** Megabyte denne måneden og i dag, eller -1 når det ikke kan leses. */
    static synchronized long[] data(Context c) { if (dataLest > 0 && SystemClock.elapsedRealtime() - dataLest < DATA_MS) return data; dataLest = SystemClock.elapsedRealtime(); LocalDate d = LocalDate.now(Kalender.NORGE); return data = new long[]{siden(c, d.withDayOfMonth(1)), siden(c, d)}; }
    @SuppressWarnings("deprecation") // typene er de eneste denne tjenesten tar imot
    private static long siden(Context c, LocalDate dag) {
        long fra = dag.atStartOfDay(Kalender.NORGE).toInstant().toEpochMilli(), sum = 0; boolean fant = false;
        for (int type : new int[]{ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE}) try { NetworkStats.Bucket b = c.getSystemService(NetworkStatsManager.class).querySummaryForDevice(type, null, fra, System.currentTimeMillis()); if (b != null) { sum += b.getRxBytes() + b.getTxBytes(); fant = true; } } catch (RemoteException | RuntimeException e) { android.util.Log.i("Meny", "Databruk: " + e.getMessage()); }
        return fant ? sum / 1_000_000 : -1;
    }
}
