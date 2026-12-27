package no.willumsen.bestemormeny;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.*;
import java.util.concurrent.*;

/** Radio og podkast. Spiller videre når hun ser på bildene, tier under samtaler og tar opp igjen etterpå. */
public class RadioService extends Service implements AudioManager.OnAudioFocusChangeListener {
    static final String ENDRET = "no.willumsen.bestemormeny.RADIO";
    /** Det som spilles nå. Null når radioen er av. */
    static volatile Nrk.Program naa; static volatile boolean pause, starter; static volatile String feil = ""; static volatile long pos, lengde;
    private static volatile RadioService tjeneste;

    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newSingleThreadExecutor();
    private AudioManager lyd; private AudioFocusRequest fokus; private WifiManager.WifiLock wifi; private MediaPlayer spiller;
    private boolean klar, samtale; private int forsok, runde; private long lagret, stille, pauset, tidde;

    static void spill(Context c, Nrk.Program p) {
        Nrk.Program f = p.type.equals("episode") ? Nrk.sett(c, p.id) : null;
        naa = p; pause = false; starter = true; feil = ""; lengde = p.sek; pos = f != null && !f.ferdig ? Math.max(0, f.sett - 5) : 0;
        try { c.startForegroundService(new Intent(c, RadioService.class)); }
        catch (RuntimeException e) { naa = null; feil = "Radioen ville ikke starte."; }
    }
    static void stopp(Context c) { RadioService t = tjeneste; naa = null; if (t != null) t.slutt(); else c.stopService(new Intent(c, RadioService.class)); }
    /** Sant bare når det faktisk kommer lyd. */
    static boolean lyder() { RadioService t = tjeneste; try { return t != null && t.klar && t.spiller != null && t.spiller.isPlaying(); } catch (IllegalStateException e) { return false; } }
    static boolean spiller() { return naa != null && !pause; }
    static void bytt() { RadioService t = tjeneste; if (t != null) t.settPause(!pause); }
    static void hopp(int sek) { RadioService t = tjeneste; if (t != null && t.klar && lengde > 0) { pos = Math.max(0, Math.min(lengde - 2, pos + sek)); t.spiller.seekTo(pos * 1000, MediaPlayer.SEEK_CLOSEST_SYNC); t.meld(); } }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onCreate() {
        super.onCreate(); tjeneste = this; lyd = getSystemService(AudioManager.class);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("radio", "Radio", NotificationManager.IMPORTANCE_LOW));
        fokus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(egenskaper()).setOnAudioFocusChangeListener(this, hoved).build();
        wifi = getSystemService(WifiManager.class).createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "radio"); wifi.setReferenceCounted(false);
        hoved.post(puls);
    }
    private static AudioAttributes egenskaper() { return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(); }
    @Override public int onStartCommand(Intent i, int f, int id) {
        Nrk.Program p = naa;
        startForeground(2, new Notification.Builder(this, "radio").setSmallIcon(R.drawable.ikon).setContentTitle(p == null ? "Radio" : p.tittel).setOngoing(true).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        if (p == null) { slutt(); return START_NOT_STICKY; }
        samtale = false; forsok = 0; lagret = pos; lyd.requestAudioFocus(fokus); wifi.acquire(); last();
        return START_NOT_STICKY;
    }
    private void last() {
        final Nrk.Program p = naa; final int r = ++runde; if (p == null) return;
        starter = true; slipp(); meld();
        bak.execute(() -> {
            String u = null; try { u = Nrk.lydadresse(p); } catch (Exception e) { android.util.Log.w("Meny", "Radio: " + e.getMessage()); }
            final String adr = u; hoved.post(() -> { if (r == runde && naa != null) { if (adr == null) igjen(); else apne(adr, r); } });
        });
    }
    private void apne(String adr, int r) {
        try {
            MediaPlayer m = spiller = new MediaPlayer(); m.setAudioAttributes(egenskaper()); m.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            m.setOnPreparedListener(x -> { if (r != runde) return; klar = true; forsok = 0; if (!direkte()) { lengde = x.getDuration() / 1000; if (pos > 0) x.seekTo(pos * 1000, MediaPlayer.SEEK_CLOSEST_SYNC); } starter = false; feil = ""; if (!pause && !samtale) x.start(); meld(); });
            m.setOnErrorListener((x, a, b) -> { if (r == runde) igjen(); return true; });
            m.setOnCompletionListener(x -> { if (r != runde) return; if (direkte()) igjen(); else { Nrk.lagre(this, naa, lengde, lengde, true); naa = null; slutt(); } });
            m.setDataSource(this, Uri.parse(adr)); m.prepareAsync();
        } catch (java.io.IOException | RuntimeException e) { igjen(); }
    }
    /** Ustabilt nett: prøv igjen en stund før hun får beskjed. */
    private void igjen() {
        klar = false; starter = true; meld(); final int r = runde;
        if (++forsok > 8) { feil = "Fikk ikke kontakt med radioen. Prøv igjen litt senere."; naa = null; slutt(); return; }
        hoved.postDelayed(() -> { if (r == runde && naa != null) last(); }, Math.min(15_000, 1500L * forsok));
    }
    private static boolean direkte() { Nrk.Program p = naa; return p != null && p.type.equals("radio"); }

    private void settPause(boolean p) { pause = p; if (!p) lyd.requestAudioFocus(fokus); virk(); lagre(); meld(); }
    private void virk() {
        boolean spill = !pause && !samtale;
        if (direkte() && spill && klar && !spiller.isPlaying() && tidde > 0 && SystemClock.elapsedRealtime() - tidde < 60_000) { // kort stopp: spill videre med en gang
            tidde = 0; final int r = runde; final long fra = spiller.getCurrentPosition(); spiller.setVolume(1, 1); spiller.start();
            hoved.postDelayed(() -> { if (r == runde && naa != null && !pause && !samtale && klar && spiller.getCurrentPosition() - fra < 500) { forsok = 0; last(); } }, 3000); // kom den ikke i gang, kobles den til på nytt
            return;
        }
        if (direkte() && spill && (!klar || !spiller.isPlaying())) { tidde = 0; forsok = 0; last(); return; } // direkte: ta opp igjen der sendingen er nå
        if (!klar) return;
        if (spill) spiller.start(); else if (spiller.isPlaying()) { spiller.pause(); tidde = SystemClock.elapsedRealtime(); }
    }
    @Override public void onAudioFocusChange(int f) {
        if (naa == null) return;
        if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) { if (klar) spiller.setVolume(.25f, .25f); }
        else if (f == AudioManager.AUDIOFOCUS_GAIN) { if (klar) spiller.setVolume(1, 1); }
        else { // Noe annet vil ha lyden. Er det en samtale, venter vi. Er det TV eller musikk, slår vi av.
            if (klar && spiller.isPlaying()) { spiller.pause(); tidde = SystemClock.elapsedRealtime(); }
            if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { samtale = true; stille = SystemClock.elapsedRealtime(); }
            else hoved.postDelayed(() -> { if (naa == null) return; if (KnappService.samtale || samtale || KnappService.hosGrandmaCall) { samtale = true; stille = SystemClock.elapsedRealtime(); } else if (!pause) { naa = null; slutt(); } }, 2500);
        }
    }
    private final Runnable puls = new Runnable() { @Override public void run() {
        if (KnappService.naaSamtale()) { stille = SystemClock.elapsedRealtime(); if (!samtale && naa != null) { samtale = true; virk(); meld(); } }
        else if (samtale && KnappService.hosGrandmaCall && lyd.isMusicActive()) stille = SystemClock.elapsedRealtime(); // det ringer
        else if (samtale && SystemClock.elapsedRealtime() - stille > 1000) { samtale = false; if (!pause) lyd.requestAudioFocus(fokus); virk(); meld(); }
        if (klar && !direkte() && naa != null) { pos = spiller.getCurrentPosition() / 1000; if (Math.abs(pos - lagret) >= 10) lagre(); }
        // Glemt på pause: slå av etter ti minutter. Hun finner den igjen under radio.
        if (!pause) pauset = 0; else if (pauset == 0) pauset = SystemClock.elapsedRealtime(); else if (SystemClock.elapsedRealtime() - pauset > 600_000 && naa != null) { lagre(); naa = null; slutt(); return; }
        hoved.postDelayed(this, samtale ? 250 : 1000);
    } };
    private void lagre() { if (naa != null && !direkte() && pos > 20) { lagret = pos; Nrk.lagre(this, naa, pos, lengde, lengde > 0 && lengde - pos < 30); } }
    private void meld() { sendBroadcast(new Intent(ENDRET).setPackage(getPackageName())); }
    private void slipp() { klar = false; if (spiller != null) { try { spiller.reset(); spiller.release(); } catch (RuntimeException ignorert) { } spiller = null; } }
    private void slutt() { runde++; starter = false; slipp(); lyd.abandonAudioFocusRequest(fokus); if (wifi.isHeld()) wifi.release(); meld(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }
    @Override public void onDestroy() { runde++; hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); slipp(); if (wifi.isHeld()) wifi.release(); if (tjeneste == this) { tjeneste = null; naa = null; } super.onDestroy(); }
}
