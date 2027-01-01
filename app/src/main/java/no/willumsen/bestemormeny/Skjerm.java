package no.willumsen.bestemormeny;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.os.*;
import java.util.*;

/** Felles for alle skjermene bestemor ser. */
abstract class Skjerm extends Activity {
    /** Sider der ingenting går tapt om hun forlater dem. Spill, film, video og taxi er med vilje ikke med. */
    private static final Set<Class<?>> ROLIGE = new HashSet<>(Arrays.asList(TvActivity.class, NyheterActivity.class, RundeActivity.class, SkjerActivity.class, SendeplanActivity.class, NettActivity.class, VaerActivity.class, SoppelActivity.class, HoroskopActivity.class,
        ApentActivity.class, KalenderActivity.class, StedActivity.class, SokActivity.class, SpillActivity.class, VideoActivity.class, KlippActivity.class, SporActivity.class, DagenActivity.class, FjernActivity.class, NyttActivity.class, KinoActivity.class, EpisoderActivity.class, OversiktActivity.class, LydActivity.class));
    private static final long RO = 4 * 60_000L; // før skjermen slukker etter fem minutter
    private final Handler ro = new Handler(Looper.getMainLooper());
    private final Runnable tilBildene = () -> {
        if (KnappService.samtale || getSystemService(AudioManager.class).isMusicActive() && !RadioService.lyder()) { vent(); return; } // noe spilles eller noen ringer
        MenyActivity.bilder(this);
    };
    private void vent() { ro.removeCallbacks(tilBildene); if (ROLIGE.contains(getClass())) ro.postDelayed(tilBildene, RO); }
    /** Sidene som selv går tilbake til bildene. */
    private boolean gaarTilbake() { return ROLIGE.contains(getClass()) || this instanceof MenyActivity; }
    // Skjermen skal ikke rekke å slukke før bildene kommer. Bildene holder den på selv.
    @Override protected void onResume() { super.onResume(); if (gaarTilbake()) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); vent(); Verktoy.fest(this); }
    // Slås skjermen av med knappen, står bildene framme når den slås på igjen.
    @Override protected void onPause() { ro.removeCallbacks(tilBildene); super.onPause(); if (gaarTilbake() && !KnappService.samtale && !getSystemService(PowerManager.class).isInteractive()) MenyActivity.bilder(this); }
    @Override public void onUserInteraction() { super.onUserInteraction(); vent(); }

    @Override protected void attachBaseContext(Context c) {
        super.attachBaseContext(c);
        Configuration k = Dev.skala(c);
        if (k != null) applyOverrideConfiguration(k);
    }
}
