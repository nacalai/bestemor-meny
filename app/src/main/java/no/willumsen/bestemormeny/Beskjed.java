package no.willumsen.bestemormeny;

import android.app.*;
import android.content.*;
import java.time.*;
import org.json.*;

/** Påminnelser om TV-programmer hun har bedt om. Kommer fem minutter før. Ringer noen akkurat da, venter den til samtalen er over. */
final class Beskjed {
    private Beskjed() { }
    static final String SJEKK = "beskjed"; static final long FOR_MS = 5 * 60_000L; private static final long SENEST_MS = 10 * 60_000L; private static final int MAKS = 30;
    private static SharedPreferences lager(Context c) { return c.getSharedPreferences("beskjeder", Context.MODE_PRIVATE); }
    private static JSONArray alle(Context c) { try { return new JSONArray(lager(c).getString("alle", "[]")); } catch (JSONException e) { return new JSONArray(); } }
    private static long ms(LocalDateTime t) { return t.atZone(Kalender.NORGE).toInstant().toEpochMilli(); }

    static boolean har(Context c, Sendeplan.Sending s) { JSONArray a = alle(c); for (int i = 0; i < a.length(); i++) if (s.id().equals(a.optJSONObject(i).optString("id"))) return true; return false; }
    static synchronized void sett(Context c, Sendeplan.Sending s, boolean paa) {
        JSONArray a = alle(c), ny = new JSONArray(); for (int i = 0; i < a.length(); i++) if (!s.id().equals(a.optJSONObject(i).optString("id"))) ny.put(a.optJSONObject(i));
        try { if (paa && ny.length() < MAKS) ny.put(new JSONObject().put("id", s.id()).put("tittel", s.tittel).put("kanal", s.navn()).put("fra", ms(s.fra))); } catch (JSONException e) { throw new IllegalStateException(e); } lagre(c, ny);
    }
    private static void lagre(Context c, JSONArray a) {
        lager(c).edit().putString("alle", a.toString()).apply(); long neste = Long.MAX_VALUE; for (int i = 0; i < a.length(); i++) neste = Math.min(neste, a.optJSONObject(i).optLong("fra") - FOR_MS);
        AlarmManager m = c.getSystemService(AlarmManager.class); PendingIntent p = PendingIntent.getForegroundService(c, 11, new Intent(c, KnappService.class).setAction(SJEKK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT); if (neste == Long.MAX_VALUE) { m.cancel(p); return; }
        if (m.canScheduleExactAlarms()) m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, neste, p); else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, neste, p);
    }
    /** Fra pulsen og fra alarmen. Alarmer går tapt ved omstart, men pulsen finner dem igjen. */
    static synchronized void sjekk(Context c) {
        if (lager(c).getString("alle", "[]").length() < 3 || KnappService.samtale || RingerService.ringer || KnappService.egenSkjerm instanceof BeskjedActivity) return; long na = System.currentTimeMillis(); JSONArray a = alle(c), igjen = new JSONArray(); JSONObject vis = null;
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); long fra = o.optLong("fra"); if (na < fra - FOR_MS || vis != null && na < fra + SENEST_MS) igjen.put(o); else if (na < fra + SENEST_MS) vis = o; }
        if (igjen.length() == a.length()) return; lagre(c, igjen); if (vis != null) c.startActivity(new Intent(c, BeskjedActivity.class).putExtra("tittel", vis.optString("tittel")).putExtra("kanal", vis.optString("kanal")).putExtra("fra", vis.optLong("fra")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
