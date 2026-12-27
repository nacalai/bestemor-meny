package no.willumsen.bestemormeny;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Snakk i noen sekunder og hør stemmen som mus, bjørn eller robot. Opptaket ligger bare i minnet og forsvinner når siden lukkes. */
public class StemmeActivity extends Side {
    private static final int HZ = 22050, MAKS = HZ * 8; private short[] lyd = new short[MAKS]; private volatile int n; private volatile boolean tar; private AudioTrack av; private Thread trad; private boolean spurt;

    @Override protected void onResume() { super.onResume(); if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED && !spurt) { spurt = true; requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); } hoved.post(vakt); }
    @Override public void onRequestPermissionsResult(int k, String[] p, int[] r) { super.onRequestPermissionsResult(k, p, r); if (r.length == 0 || r[0] != PackageManager.PERMISSION_GRANTED) finish(); }
    @Override protected void onPause() { hoved.removeCallbacks(vakt); tar = false; stille(); n = 0; lyd = new short[MAKS]; super.onPause(); }
    private final Runnable vakt = new Runnable() { @Override public void run() { if (getSystemService(AudioManager.class).getMode() != AudioManager.MODE_NORMAL) { finish(); return; } hoved.postDelayed(this, 300); } };

    @Override void tegn() {
        LinearLayout rot = ramme("Morsom stemme", null), m = kol(); m.setGravity(Gravity.CENTER);
        TextView t = tekst(tar ? "Snakk nå …" : n == 0 ? "Trykk og si noe" : "Hvem skal si det?", 48); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, d(24)); m.addView(t);
        if (n > 0 && !tar) { LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); Object[][] s = {{"🐭", "Mus", 1.7f, false}, {"🐻", "Bjørn", .68f, false}, {"🤖", "Robot", 1f, true}, {"🙂", "Deg", 1f, false}}; for (Object[] x : s) { LinearLayout v = kort(); v.setGravity(Gravity.CENTER); TextView e = tekst((String) x[0], 72); e.setGravity(Gravity.CENTER); v.addView(e); TextView a = tekst((String) x[1], 32); a.setGravity(Gravity.CENTER); v.addView(a); v.setOnClickListener(y -> spill((float) x[2], (boolean) x[3])); r.addView(v, lp(d(210), d(230), 0, 12)); } m.addView(r); }
        TextView k = tar ? mork("Ferdig", 38, v -> tar = false) : lys(n == 0 ? "Ta opp" : "Si noe nytt", 38, v -> opptak()); k.setMinHeight(d(96)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.gravity = Gravity.CENTER; p.topMargin = d(24); m.addView(k, p); rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    @SuppressLint("MissingPermission") private void opptak() {
        if (tar || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return; RadioService.stopp(this); stille(); tar = true; n = 0; tegn(); final short[] mal = lyd;
        trad = new Thread(() -> {
            AudioRecord r = null; int i = 0;
            try { r = new AudioRecord(MediaRecorder.AudioSource.MIC, HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(8192, AudioRecord.getMinBufferSize(HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT) * 2)); r.startRecording(); while (tar && i < MAKS) { int l = r.read(mal, i, Math.min(1024, MAKS - i)); if (l <= 0) break; i += l; } }
            catch (RuntimeException e) { android.util.Log.w("Meny", "Opptak: " + e.getMessage()); } finally { if (r != null) { try { r.stop(); } catch (IllegalStateException ignorert) { } r.release(); } }
            final int ferdig = i; hoved.post(() -> { if (mal != lyd) return; tar = false; n = ferdig; if (!isDestroyed()) tegn(); });
        }); trad.start();
    }
    private void spill(float fart, boolean robot) {
        stille(); short[] u = new short[n]; for (int i = 0; i < n; i++) { double s = lyd[i] * 1.6; if (robot) s = s * Math.sin(2 * Math.PI * 55 * i / HZ) * 1.3; u[i] = (short) Math.max(-32768, Math.min(32767, s)); }
        av = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate((int) (HZ * fart)).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(n * 2).build(); av.write(u, 0, n); av.play();
    }
    private void stille() { if (av != null) { try { av.pause(); av.release(); } catch (IllegalStateException ignorert) { } av = null; } }
}
