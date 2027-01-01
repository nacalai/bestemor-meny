package no.willumsen.bestemormeny;

import android.media.*;

/** Små, myke toner i spillene. Tier når noe står på TV-en, når radioen går og når noen ringer. Påminnelsen er sterkere og høres også da, men aldri i en samtale. */
final class Spillyd {
    private Spillyd() { }
    private static final int RATE = 22050, TONE_MS = 150; private static final double STYRKE = .22, STERK = .5;
    static final int[] RIKTIG = {523, 659, 784}, FEIL = {330, 262}, FERDIG = {523, 659, 784, 1047};
    private static final int[] PAAMINNELSE = {659, 784, 1047, 0, 0, 0, 659, 784, 1047}; // to klanger med en pause, 0 er stille
    static void spill(int[] toner) { if (!Fjernsyn.viser() && !RadioService.spiller()) lag(toner, STYRKE); }
    static void paaminnelse() { lag(PAAMINNELSE, STERK); }
    private static void lag(int[] toner, double styrke) {
        if (KnappService.samtale || RingerService.ringer) return; int n = RATE * TONE_MS / 1000, hale = n * 2; short[] d = new short[n * toner.length + hale];
        for (int i = 0; i < toner.length; i++) for (int k = 0; k < n + hale && i * n + k < d.length; k++) { double demp = Math.exp(-4.5 * k / (n + hale)) * Math.min(1, k / 90.0); int p = i * n + k; d[p] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, d[p] + Short.MAX_VALUE * styrke * demp * Math.sin(2 * Math.PI * toner[i] * k / RATE))); }
        try {
            AudioTrack t = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(d.length * 2).build();
            t.write(d, 0, d.length); t.setNotificationMarkerPosition(d.length - 1); t.setPlaybackPositionUpdateListener(new AudioTrack.OnPlaybackPositionUpdateListener() { @Override public void onMarkerReached(AudioTrack x) { x.release(); } @Override public void onPeriodicNotification(AudioTrack x) { } }); t.play();
        } catch (RuntimeException e) { android.util.Log.w("Meny", "Spillyd: " + e.getMessage()); } // lyden er bare pynt
    }
}
