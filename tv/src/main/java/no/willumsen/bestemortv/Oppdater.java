package no.willumsen.bestemortv;

import android.app.PendingIntent;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageInstaller;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.json.JSONObject;

/** Henter siste stabile versjon om natta. Android krever samme signeringsnøkkel. */
public class Oppdater extends JobService {
    private static final String ROT = "https://github.com/nacalai/bestemor-meny/releases/";
    static void planlegg(Context c) { JobScheduler j = c.getSystemService(JobScheduler.class); if (j.getPendingJob(1) == null) j.schedule(new JobInfo.Builder(1, new ComponentName(c, Oppdater.class)).setPeriodic(3600_000L).setPersisted(true).setRequiredNetwork(new android.net.NetworkRequest.Builder().removeCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build()).build()); }
    @Override public boolean onStartJob(JobParameters p) { new Thread(() -> { try { sjekk(); } catch (Exception e) { android.util.Log.w("BTV", "Oppdatering: " + e.getMessage()); } jobFinished(p, false); }).start(); return true; }
    @Override public boolean onStopJob(JobParameters p) { return true; }
    private void sjekk() throws Exception {
        int t = java.time.LocalTime.now(java.time.ZoneId.of("Europe/Oslo")).getHour(); if (t < 3 || t > 5 || Tjener.gaar()) return;
        JSONObject v = new JSONObject(new String(Nett.last(ROT + "latest/download/versjon.json", 20_000), StandardCharsets.UTF_8)); int ny = v.getInt("versjonskode"); if (ny <= BuildConfig.VERSION_CODE || v.optString("tvSha256").isEmpty()) return;
        byte[] apk = Nett.last(ROT + "download/v" + ny + "/bestemor-tv.apk", 30_000_000); StringBuilder h = new StringBuilder(); for (byte b : MessageDigest.getInstance("SHA-256").digest(apk)) h.append(String.format("%02x", b)); if (!h.toString().equalsIgnoreCase(v.getString("tvSha256"))) throw new IOException("feil kontrollsum");
        PackageInstaller pi = getPackageManager().getPackageInstaller(); for (PackageInstaller.SessionInfo s : pi.getMySessions()) pi.abandonSession(s.getSessionId());
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL); sp.setAppPackageName(getPackageName()); sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED); int id = pi.createSession(sp);
        try (PackageInstaller.Session s = pi.openSession(id)) { try (OutputStream u = s.openWrite("app", 0, apk.length)) { u.write(apk); s.fsync(u); } s.commit(PendingIntent.getBroadcast(this, id, new Intent(this, Start.class).setAction("svar"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE).getIntentSender()); }
    }
}
