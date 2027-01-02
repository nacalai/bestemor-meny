package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.*;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.function.Consumer;

/**
 * Video i en artikkel. En knapp sier hva som skjer, og et trykk mens den går, setter den på pause. Korte klipp uten lyd går av seg selv, som en GIF.
 * Stopper når siden forlates, når skjermen slukker og når en annen video starter.
 */
final class Artikkelvideo extends FrameLayout implements TextureView.SurfaceTextureListener {
    private enum Tilstand { KLAR, HENTER, GAAR, PAUSE, FERDIG, FEIL }
    private static final int TREG_MS = 15_000; private static Artikkelvideo naa;
    private final String adr; private final boolean lokke; private final Consumer<Float> form; private final TextureView flate; private final TextView knapp; private MediaPlayer spiller; private Surface lerret; private Tilstand tilstand = Tilstand.KLAR; private AudioFocusRequest lyd; private final Runnable treg = () -> feil();

    Artikkelvideo(Context c, String adr, boolean lokke, Consumer<Float> form) {
        super(c); this.adr = adr; this.lokke = lokke; this.form = form; flate = new TextureView(c); flate.setSurfaceTextureListener(this); flate.setAlpha(0); addView(flate, new LayoutParams(-1, -1));
        knapp = MenyActivity.pille(c, "", 34, R.drawable.spill); knapp.setElevation(MenyActivity.dp(c, 6)); knapp.setClickable(false); knapp.setMaxLines(1); addView(knapp, new LayoutParams(-2, MenyActivity.dp(c, 88), Gravity.CENTER)); setOnClickListener(v -> { if (tilstand != Tilstand.GAAR) requestRectangleOnScreen(new android.graphics.Rect(0, -MenyActivity.dp(c, 20), getWidth(), getHeight() + MenyActivity.dp(c, 20))); trykk(); }); sett(Tilstand.KLAR);
    }
    /** Stående videoer er smale, så knappen må være mindre der. */
    @Override protected void onSizeChanged(int b, int h, int b0, int h0) { super.onSizeChanged(b, h, b0, h0); boolean smal = b < MenyActivity.dp(getContext(), 420); int p = MenyActivity.dp(getContext(), smal ? 16 : 30); knapp.setTextSize(smal ? 25 : 34); knapp.setPadding(p, 0, p, 0); knapp.setCompoundDrawablePadding(MenyActivity.dp(getContext(), smal ? 8 : 14)); post(knapp::requestLayout); }
    private void sett(Tilstand t) {
        tilstand = t; boolean skjult = t == Tilstand.GAAR || lokke && t != Tilstand.FEIL && t != Tilstand.PAUSE; knapp.setVisibility(skjult ? GONE : VISIBLE); setKeepScreenOn(t == Tilstand.GAAR && !lokke);
        knapp.setText(switch (t) { case KLAR -> "Se videoen"; case HENTER -> "Henter videoen"; case PAUSE -> "Fortsett"; case FERDIG -> "Se en gang til"; case FEIL -> "Prøv igjen"; case GAAR -> ""; }); setContentDescription(t == Tilstand.GAAR ? "Video. Trykk for pause" : knapp.getText());
    }
    private void trykk() { switch (tilstand) { case KLAR, FEIL -> start(); case GAAR -> pause(); case PAUSE, FERDIG -> fortsett(); case HENTER -> { } } }
    private static final String VGTV = "https://svp.vg.no/svp/api/v1/vgtv/assets/"; private static final int SVAR_MAKS = 500_000;
    /** Vanlige videoer hos VG har bare et nummer. Adressen hentes først når hun vil se. Strømmen (hls) deres er av en type MediaPlayer ikke kan, derfor filen. */
    private void start() {
        if (!adr.startsWith("vgtv:")) { spill(adr); return; } slipp(); sett(Tilstand.HENTER); new Thread(() -> {
            String u = null; try { org.json.JSONObject s = new org.json.JSONObject(new String(Nyheter.last(VGTV + adr.substring(5) + "?appName=vgno-website", SVAR_MAKS), java.nio.charset.StandardCharsets.UTF_8)).getJSONObject("streamUrls"); u = s.getString("mp4"); } catch (IOException | org.json.JSONException e) { android.util.Log.w("Meny", "Fant ikke videoen: " + e.getMessage()); }
            String v = u; post(() -> { if (!isAttachedToWindow() || tilstand != Tilstand.HENTER) return; if (v == null || !v.startsWith("https://")) feil(); else spill(v); });
        }, "artikkelvideo").start();
    }
    private void spill(String adr) {
        slipp(); if (lerret == null) return; if (naa != null && naa != this && !lokke) naa.pause(); sett(Tilstand.HENTER); MediaPlayer m = spiller = new MediaPlayer();
        try {
            m.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()); m.setSurface(lerret); m.setDataSource(adr); m.setLooping(lokke); if (lokke) m.setVolume(0, 0);
            m.setOnVideoSizeChangedListener((x, b, h) -> { if (b > 0 && h > 0) form.accept(b / (float) h); }); m.setOnPreparedListener(x -> { removeCallbacks(treg); if (x == spiller) fortsett(); }); m.setOnInfoListener((x, hva, e) -> { if (hva == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) flate.setAlpha(1); return false; });
            m.setOnCompletionListener(x -> { if (x == spiller && !lokke) { slippLyd(); sett(Tilstand.FERDIG); } }); m.setOnErrorListener((x, a, b) -> { android.util.Log.w("Meny", "Videoen i artikkelen stoppet: " + a + " " + b); if (x == spiller) feil(); return true; }); m.prepareAsync(); postDelayed(treg, TREG_MS);
        } catch (IOException | IllegalStateException e) { android.util.Log.w("Meny", "Videoen i artikkelen startet ikke", e); feil(); }
    }
    private void fortsett() {
        if (spiller == null) { start(); return; } if (!lokke) { if (naa != null && naa != this) naa.pause(); naa = this; lyd = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setOnAudioFocusChangeListener(f -> { if (f < 0) pause(); }).build(); if (getContext().getSystemService(AudioManager.class).requestAudioFocus(lyd) == AudioManager.AUDIOFOCUS_REQUEST_FAILED) { lyd = null; sett(Tilstand.PAUSE); return; } }
        spiller.start(); sett(Tilstand.GAAR);
    }
    private void pause() { if (tilstand != Tilstand.GAAR || spiller == null) return; spiller.pause(); slippLyd(); sett(Tilstand.PAUSE); }
    private void feil() { slipp(); sett(Tilstand.FEIL); }
    private void slippLyd() { if (lyd != null) { getContext().getSystemService(AudioManager.class).abandonAudioFocusRequest(lyd); lyd = null; } }
    private void slipp() { removeCallbacks(treg); slippLyd(); if (naa == this) naa = null; flate.setAlpha(0); if (spiller != null) { spiller.release(); spiller = null; } }

    @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); if (v != VISIBLE) pause(); else if (lokke && tilstand == Tilstand.PAUSE) fortsett(); }
    @Override protected void onDetachedFromWindow() { slipp(); sett(Tilstand.KLAR); super.onDetachedFromWindow(); }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int b, int h) { lerret = new Surface(s); if (lokke) start(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int b, int h) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { slipp(); if (lerret != null) { lerret.release(); lerret = null; } sett(Tilstand.KLAR); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }
}
