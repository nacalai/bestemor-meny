package no.willumsen.bestemormeny;

import android.content.Context;
import android.media.*;
import android.os.*;

/** Små, myke toner i spillene. Tier når noe står på TV-en, når radioen går og når noen ringer. Påminnelsen er sterkere og høres også da, men aldri i en samtale. */
final class Spillyd {
    private Spillyd() { }
    private static final int RATE = 22050, TONE_MS = 150, KLOKKE_MS = 420; private static final double STYRKE = .22, STERK = .5, KLOKKE = .7;
    static final int[] RIKTIG = {523, 659, 784}, FEIL = {330, 262}, FERDIG = {523, 659, 784, 1047};
    private static final int[] PAAMINNELSE = {659, 784, 1047, 0, 0, 0, 659, 784, 1047}; // to klanger med en pause, 0 er stille
    private static final int[] DORKLOKKE = {659, 523, 0, 0, 659, 523};
    static void spill(int[] toner) { if (!Fjernsyn.viser() && !RadioService.spiller()) lag(toner, STYRKE, TONE_MS, AudioAttributes.USAGE_GAME); }
    static void paaminnelse() { lag(PAAMINNELSE, STERK, TONE_MS, AudioAttributes.USAGE_GAME); }
    /** Ding-dong, to ganger. Går på alarmlyden, så den høres selv om TV og radio står lavt. Skrur opp mens den ringer, og setter tilbake etterpå. */
    static void dorklokke(Context c) {
        AudioManager m = c.getApplicationContext().getSystemService(AudioManager.class); int s = AudioManager.STREAM_ALARM, for_ = m.getStreamVolume(s), hoy = m.getStreamMaxVolume(s);
        try { if (for_ < hoy) { m.setStreamVolume(s, hoy, 0); new Handler(Looper.getMainLooper()).postDelayed(() -> { if (m.getStreamVolume(s) == hoy) m.setStreamVolume(s, for_, 0); }, (DORKLOKKE.length + 3L) * KLOKKE_MS); } } catch (SecurityException e) { android.util.Log.w("Meny", "Dørklokka: fikk ikke skrudd opp"); }
        lag(DORKLOKKE, KLOKKE, KLOKKE_MS, AudioAttributes.USAGE_ALARM);
    }
    private static void lag(int[] toner, double styrke, int toneMs, int bruk) {
        if (KnappService.samtale || RingerService.ringer) return; int n = RATE * toneMs / 1000, hale = n * 2; short[] d = new short[n * toner.length + hale];
        for (int i = 0; i < toner.length; i++) for (int k = 0; k < n + hale && i * n + k < d.length; k++) { double demp = Math.exp(-4.5 * k / (n + hale)) * Math.min(1, k / 90.0); int p = i * n + k; d[p] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, d[p] + Short.MAX_VALUE * styrke * demp * Math.sin(2 * Math.PI * toner[i] * k / RATE))); }
        try {
            AudioTrack t = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(bruk).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(d.length * 2).build();
            t.write(d, 0, d.length); t.setNotificationMarkerPosition(d.length - 1); t.setPlaybackPositionUpdateListener(new AudioTrack.OnPlaybackPositionUpdateListener() { @Override public void onMarkerReached(AudioTrack x) { x.release(); } @Override public void onPeriodicNotification(AudioTrack x) { } }); t.play();
        } catch (RuntimeException e) { android.util.Log.w("Meny", "Spillyd: " + e.getMessage()); } // lyden er bare pynt
    }
}
