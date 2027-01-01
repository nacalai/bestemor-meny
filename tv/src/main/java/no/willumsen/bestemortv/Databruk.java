package no.willumsen.bestemortv;

import android.app.usage.*;
import android.content.Context;
import android.net.ConnectivityManager;
import android.os.*;
import java.time.*;

/** Hvor mye data pinnen har brukt denne måneden og i dag, i megabyte. Vises på statussiden til familien. Trenger tilgang til bruksdata, gitt over adb. */
final class Databruk {
    private Databruk() { }
    private static final long HVERT_MS = 10 * 60_000L; private static final ZoneId NORGE = ZoneId.of("Europe/Oslo"); private static long lest; private static long[] sist = {-1, -1};
    /** Måned og dag, eller -1 når det ikke kan leses. */
    static synchronized long[] les(Context c) { if (lest > 0 && SystemClock.elapsedRealtime() - lest < HVERT_MS) return sist; lest = SystemClock.elapsedRealtime(); LocalDate d = LocalDate.now(NORGE); return sist = new long[]{siden(c, d.withDayOfMonth(1)), siden(c, d)}; }
    @SuppressWarnings("deprecation") // typene er de eneste denne tjenesten tar imot
    private static long siden(Context c, LocalDate fra) { try { NetworkStats.Bucket b = c.getSystemService(NetworkStatsManager.class).querySummaryForDevice(ConnectivityManager.TYPE_WIFI, null, fra.atStartOfDay(NORGE).toInstant().toEpochMilli(), System.currentTimeMillis()); return b == null ? -1 : (b.getRxBytes() + b.getTxBytes()) / 1_000_000; } catch (RemoteException | RuntimeException e) { return -1; } }
}
