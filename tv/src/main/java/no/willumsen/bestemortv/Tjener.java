package no.willumsen.bestemortv;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.net.nsd.*;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Tar imot nettbrettet på hjemmenettet. Én linje JSON er én beskjed, begge veier.
 * Hun kan starte, pause, skru på lyden og slå av. Ingenting annet på TV-en kan styres herfra, og bare enheter på samme nett slipper til.
 */
public class Tjener extends Service {
    static final int PORT = 8791;
    /** Det TvActivity fyller inn og får beskjed om. */
    interface Skjerm { void beskjed(JSONObject o); }
    static volatile Skjerm skjerm; static volatile String modus = "av"; static volatile JSONObject program; static volatile long pos, lengde; static volatile boolean spiller, framme;
    private static volatile JSONObject vent; private static Tjener denne;
    private final Set<Klient> klienter = ConcurrentHashMap.newKeySet(); private final Handler hoved = new Handler(Looper.getMainLooper()); private volatile ServerSocket sokkel; private NsdManager nsd; private NsdManager.RegistrationListener reg; private volatile boolean gar = true;

    static void start(Context c) { try { c.startForegroundService(new Intent(c, Tjener.class)); } catch (RuntimeException e) { Log.w("BTV", "Tjener: " + e.getMessage()); } }
    static boolean gaar() { return spiller; }
    static JSONObject hentVent() { JSONObject v = vent; vent = null; return v; }
    static SharedPreferences lager(Context c) { return c.getSharedPreferences("tv", MODE_PRIVATE); }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }
    @Override public void onCreate() {
        super.onCreate(); denne = this; getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("t", "Nettbrettet", NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "t").setSmallIcon(R.drawable.spillstor).setContentTitle("Klar for nettbrettet").build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        new Thread(this::lytt, "tjener").start(); hoved.post(puls); hoved.postDelayed(tilgang, TILGANG_MS);
        nsd = getSystemService(NsdManager.class); NsdServiceInfo n = new NsdServiceInfo(); n.setServiceName("bestemor-tv"); n.setServiceType("_bestemortv._tcp"); n.setPort(PORT);
        reg = new NsdManager.RegistrationListener() { @Override public void onRegistrationFailed(NsdServiceInfo i, int k) { Log.w("BTV", "NSD " + k); } @Override public void onUnregistrationFailed(NsdServiceInfo i, int k) { } @Override public void onServiceRegistered(NsdServiceInfo i) { } @Override public void onServiceUnregistered(NsdServiceInfo i) { } };
        try { nsd.registerService(n, NsdManager.PROTOCOL_DNS_SD, reg); } catch (RuntimeException e) { Log.w("BTV", "NSD: " + e.getMessage()); }
    }
    @Override public void onDestroy() { gar = false; denne = null; hoved.removeCallbacksAndMessages(null); try { nsd.unregisterService(reg); } catch (RuntimeException ignorert) { } try { sokkel.close(); } catch (IOException | RuntimeException ignorert) { } for (Klient k : klienter) k.lukk(); super.onDestroy(); }

    /** Trådløs feilsøking er av etter hver omstart. Uten den kommer ingen til for å hjelpe utenfra. Bare noen få forsøk, for på et ukjent nett spør Android på skjermen. */
    private static final long TILGANG_MS = 45_000; private static final int FORSOK = 3; private int forsok;
    private final Runnable tilgang = new Runnable() { @Override public void run() {
        if (checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return; android.content.ContentResolver r = getContentResolver(); if (android.provider.Settings.Global.getInt(r, "adb_wifi_enabled", 0) == 1) return;
        try { android.provider.Settings.Global.putInt(r, "adb_wifi_enabled", 1); } catch (RuntimeException e) { Log.w("BTV", "Feilsøking: " + e.getMessage()); } if (++forsok < FORSOK) hoved.postDelayed(this, TILGANG_MS * 2);
    } };
    private void lytt() {
        while (gar) try (ServerSocket s = new ServerSocket()) {
            s.setReuseAddress(true); s.bind(new InetSocketAddress(PORT)); sokkel = s;
            while (gar) { Socket k = s.accept(); if (!hjemme(k.getInetAddress()) || klienter.size() >= 6) { k.close(); continue; } k.setSoTimeout(40_000); k.setTcpNoDelay(true); Klient x = new Klient(k); klienter.add(x); x.start(); }
        } catch (IOException e) { if (gar) { Log.w("BTV", "Lytter: " + e.getMessage()); SystemClock.sleep(3000); } }
    }
    /** Hjemmenettet og Tailscale, aldri internett. */
    private static boolean hjemme(InetAddress a) { byte[] b = a.getAddress(); if (b.length == 16) { boolean v4 = true; for (int i = 0; i < 10; i++) v4 &= b[i] == 0; if (!v4) return a.isLinkLocalAddress() || (b[0] & 0xFE) == 0xFC; b = Arrays.copyOfRange(b, 12, 16); } return a.isLoopbackAddress() || a.isSiteLocalAddress() || (b[0] & 255) == 100 && (b[1] & 0xC0) == 64; }

    private final class Klient extends Thread {
        private final Socket s; private final ExecutorService ut = Executors.newSingleThreadExecutor(); private OutputStream u;
        Klient(Socket s) throws IOException { super("klient"); this.s = s; u = s.getOutputStream(); }
        void send(String l) { try { ut.execute(() -> { try { u.write((l + "\n").getBytes(StandardCharsets.UTF_8)); u.flush(); } catch (IOException e) { lukk(); } }); } catch (RejectedExecutionException ignorert) { } }
        void lukk() { klienter.remove(this); ut.shutdownNow(); try { s.close(); } catch (IOException ignorert) { } }
        @Override public void run() {
            try (InputStream i = new BufferedInputStream(s.getInputStream())) {
                send(tilstand(true)); ByteArrayOutputStream l = new ByteArrayOutputStream(); int b;
                while ((b = i.read()) >= 0) { if (b != '\n') { l.write(b); if (l.size() > 200_000) break; continue; } try { JSONObject o = new JSONObject(l.toString("UTF-8")); hoved.post(() -> ta(o)); } catch (JSONException e) { break; } l.reset(); }
            } catch (IOException ignorert) { } lukk();
        }
    }

    // --- beskjeder fra nettbrettet
    private void ta(JSONObject o) {
        String k = o.optString("k"); if (k.equals("ping")) { send(false); return; }
        if (k.equals("kvittert")) { JSONObject s = usendt(this); JSONObject x = s.optJSONObject(o.optString("id")); if (x != null && x.optLong("tid") == o.optLong("tid")) { s.remove(o.optString("id")); lager(this).edit().putString("sett", s.toString()).apply(); } return; }
        if (k.equals("hjem")) lager(this).edit().putString("hjem", o.toString()).apply();
        if (k.equals("lyd")) { AudioManager a = getSystemService(AudioManager.class); int v = Integer.signum(o.optInt("v")); if (tvLyd(this)) for (int i = 0; i < 3; i++) hoved.postDelayed(() -> a.adjustStreamVolume(AudioManager.STREAM_MUSIC, v, 0), 140L * i); else { int m = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC), n = Math.max(1, Math.min(m, a.getStreamVolume(AudioManager.STREAM_MUSIC) + v * Math.max(1, Math.round(m / 15f)))); a.setStreamVolume(AudioManager.STREAM_MUSIC, n, 0); } }
        if (k.equals("spill")) { JSONObject p = o.optJSONObject("p"); if (p == null || !gyldig(p)) return; if (!framme) { vent = o; vekk(); startActivity(new Intent(this, TvActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)); send(false); return; } }
        Skjerm s = skjerm;
        if (k.equals("av")) { if (s != null) s.beskjed(o); if (!Hjelper.sov()) Log.w("BTV", "Kan ikke slå av skjermen"); send(false); return; }
        if (s != null && framme) s.beskjed(o);
        send(false);
    }
    /** Er pinnen satt opp til å styre lyden i selve TV-en (HDMI-CEC), sendes trykkene dit. Da vet vi ikke hvor høyt den står, og TV-en viser det selv. */
    static boolean tvLyd(Context c) { try { return android.provider.Settings.System.getInt(c.getContentResolver(), "AudioService_DeviceVolumeBehavior_hdmi", 0) == 1; } catch (RuntimeException e) { return false; } }
    static boolean gyldig(JSONObject p) { return p.optString("id").matches("[A-Za-z0-9_-]{3,40}") && p.optString("type").matches("program|kanal|yt|radio|episode"); }
    @SuppressWarnings("deprecation") private void vekk() { PowerManager.WakeLock w = getSystemService(PowerManager.class).newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "bestemortv:start"); w.acquire(15_000); }

    // --- beskjeder til nettbrettet
    static JSONObject usendt(Context c) { try { return new JSONObject(lager(c).getString("sett", "{}")); } catch (JSONException e) { return new JSONObject(); } }
    /** Framdriften ligger her til nettbrettet har kvittert, så ingenting går tapt om det er av. */
    static void husk(Context c, JSONObject p, long pos, long lengde, boolean ferdig) { if (p == null || p.optString("type").matches("kanal|radio")) return; try { JSONObject s = usendt(c); s.put(p.getString("id"), new JSONObject().put("p", p).put("pos", pos).put("len", lengde).put("ferdig", ferdig).put("tid", System.currentTimeMillis())); lager(c).edit().putString("sett", s.toString()).apply(); } catch (JSONException ignorert) { } meld(); }
    static void meld() { Tjener t = denne; if (t != null) t.hoved.post(() -> t.send(false)); }
    private String tilstand(boolean alt) {
        try {
            AudioManager a = getSystemService(AudioManager.class); JSONObject o = new JSONObject().put("s", getSystemService(PowerManager.class).isInteractive() ? modus : "av").put("v", BuildConfig.VERSION_CODE).put("mb", Databruk.les(this)[0]).put("mbDag", Databruk.les(this)[1]).put("pos", pos).put("len", lengde).put("gar", spiller).put("lyd", tvLyd(this) ? -1 : Math.round(100f * a.getStreamVolume(AudioManager.STREAM_MUSIC) / a.getStreamMaxVolume(AudioManager.STREAM_MUSIC))).put("kanSlaas", Hjelper.klar());
            JSONObject p = program; if (p != null) o.put("p", p); JSONObject s = usendt(this); if (s.length() > 0) { JSONArray l = new JSONArray(); for (Iterator<String> i = s.keys(); i.hasNext(); ) l.put(s.get(i.next())); o.put("sett", l); } return o.toString();
        } catch (JSONException e) { return "{}"; }
    }
    private void send(boolean alt) { if (klienter.isEmpty()) return; String t = tilstand(alt); for (Klient k : klienter) k.send(t); }
    private int teller; private final Runnable puls = new Runnable() { @Override public void run() { if (spiller || ++teller % 10 == 0) send(false); hoved.postDelayed(this, 1000); } };
}
