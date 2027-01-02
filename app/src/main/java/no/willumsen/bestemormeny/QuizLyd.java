package no.willumsen.bestemormeny;

import android.content.Context;
import android.media.*;
import android.media.audiofx.LoudnessEnhancer;
import android.os.*;
import java.io.IOException;
import java.util.*;

/** Låter og lyder i quizen, på et fast volum så hun slipper å skru. Volumet hun hadde, settes tilbake når hun går ut. Radioen tar pause imens. */
final class QuizLyd {
    private static final float VOLUM = .45f; private static final int LOFT_MB = 700, TONE_UT = 12, TONE_MS = 60; private final Context c; private final AudioManager m; private final Handler hoved = new Handler(Looper.getMainLooper()); private final AudioAttributes slag = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private final AudioFocusRequest fokus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(slag).setOnAudioFocusChangeListener(f -> { if (f < 0) stopp(); }).build(); private MediaPlayer p; private LoudnessEnhancer loft; private int forVolum = -1, satt; private Runnable ferdig;
    private static final String[] EFFEKTER = {"tikk", "ute", "rett", "feil", "finale", "virvel", "ok", "rolig", "premie", "bonus", "opp1", "opp2", "opp3", "opp4", "opp5", "opp6", "opp7", "opp8"}; private final SoundPool pool; private final Map<String, Integer> effekter = new HashMap<>();
    /** Effektene er ekte instrumentopptak, satt sammen av verktoy/quiz/lyder.py. */
    QuizLyd(Context c) { this.c = c; m = c.getSystemService(AudioManager.class); pool = new SoundPool.Builder().setMaxStreams(6).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build(); for (String e : EFFEKTER) try (android.content.res.AssetFileDescriptor f = c.getAssets().openFd("lyd/" + e + ".ogg")) { effekter.put(e, pool.load(f, 1)); } catch (IOException x) { android.util.Log.w("Meny", "Quiz: mangler lyden " + e); } }
    void effekt(String navn) { effekt(navn, 1); }
    void effekt(String navn, float styrke) { Integer id = effekter.get(navn); if (id != null && !KnappService.samtale && !RingerService.ringer && !Fjernsyn.viser()) sist.add(pool.play(id, styrke, styrke, 1, 0, 1)); }
    private final List<Integer> sist = new ArrayList<>();
    /** Kutter effektene som spiller nå. */
    void stille() { for (int i : sist) pool.stop(i); sist.clear(); }
    void slipp() { pool.release(); }

    /** Et fast nivå mens quizen er framme. */
    void volum() { if (forVolum >= 0 || KnappService.samtale) return; try { forVolum = m.getStreamVolume(AudioManager.STREAM_MUSIC); satt = Math.round(m.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * VOLUM); m.setStreamVolume(AudioManager.STREAM_MUSIC, satt, 0); } catch (SecurityException e) { forVolum = -1; } }
    void spill(String adr, int maksMs, boolean svak, Runnable startet, Runnable ferdig, Runnable feil) { spill(adr, maksMs, svak, null, startet, ferdig, feil); }
    /** Klippet er flaten et filmklipp vises på, ellers null. */
    void spill(String adr, int maksMs, boolean svak, QuizKlipp klipp, Runnable startet, Runnable ferdig, Runnable feil) {
        stopp(); if (KnappService.samtale || RingerService.ringer || m.requestAudioFocus(fokus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { feil.run(); return; } this.ferdig = ferdig; MediaPlayer x = p = new MediaPlayer(); x.setAudioAttributes(slag); if (klipp != null) { x.setSurface(klipp.flate()); x.setOnVideoSizeChangedListener((y, b, h) -> klipp.tilpass(b, h)); }
        x.setOnPreparedListener(y -> { if (p != y) return; if (svak) try { loft = new LoudnessEnhancer(y.getAudioSessionId()); loft.setTargetGain(LOFT_MB); loft.setEnabled(true); } catch (RuntimeException e) { loft = null; } y.start(); startet.run(); hoved.postDelayed(this::tonUt, maksMs); });
        x.setOnCompletionListener(y -> { if (p == y) stopp(); }); x.setOnErrorListener((y, a, b) -> { if (p == y) { this.ferdig = null; stopp(); feil.run(); } return true; });
        try { if (adr.startsWith(QuizMedia.ASSET)) try (android.content.res.AssetFileDescriptor f = c.getAssets().openFd(adr.substring(QuizMedia.ASSET.length()))) { x.setDataSource(f); } else if (adr.startsWith("/")) x.setDataSource(adr); else x.setDataSource(c, android.net.Uri.parse(adr), java.util.Map.of("User-Agent", QuizBank.AGENT)); x.prepareAsync(); } catch (IOException | RuntimeException e) { this.ferdig = null; stopp(); feil.run(); }
    }
    private void tonUt() { MediaPlayer x = p; for (int i = 1; i <= TONE_UT; i++) { float v = 1 - i / (float) TONE_UT; hoved.postDelayed(() -> { if (p != x || x == null) return; if (v <= 0) stopp(); else x.setVolume(v, v); }, (long) i * TONE_MS); } }
    void stopp() { hoved.removeCallbacksAndMessages(null); MediaPlayer x = p; p = null; if (loft != null) { loft.release(); loft = null; } if (x != null) { x.release(); m.abandonAudioFocusRequest(fokus); } Runnable f = ferdig; ferdig = null; if (f != null) f.run(); }
    /** Har hun skrudd selv, får det stå. */
    void ut() { ferdig = null; stopp(); stille(); if (forVolum >= 0) try { if (m.getStreamVolume(AudioManager.STREAM_MUSIC) == satt) m.setStreamVolume(AudioManager.STREAM_MUSIC, forVolum, 0); } catch (SecurityException e) { android.util.Log.w("Meny", "Quiz: volumet ble ikke satt tilbake"); } forVolum = -1; }
    void dunk(boolean rett) { Vibrator v = c.getSystemService(VibratorManager.class).getDefaultVibrator(); if (v.hasVibrator()) v.vibrate(rett ? VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE) : VibrationEffect.createWaveform(new long[]{0, 40, 80, 40}, -1)); }
}
