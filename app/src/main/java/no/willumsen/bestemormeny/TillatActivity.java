package no.willumsen.bestemormeny;

import android.app.*;
import android.content.Intent;
import android.media.projection.*;
import android.os.Bundle;

/** Usynlig. Slår på skjermen og spør Android om å få vise den fram. Er tilgangen gitt på forhånd, vises ingen dialog. */
public class TillatActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setShowWhenLocked(true); setTurnScreenOn(true); if (b != null) return;
        KeyguardManager k = getSystemService(KeyguardManager.class);
        if (!k.isKeyguardLocked()) { spor(); return; }
        k.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override public void onDismissSucceeded() { spor(); }
            @Override public void onDismissCancelled() { ferdig(null); }
            @Override public void onDismissError() { ferdig(null); }
        });
    }
    private void spor() { startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()), 1); }
    @Override protected void onActivityResult(int nr, int svar, Intent data) { ferdig(svar == RESULT_OK ? data : null); }
    private void ferdig(Intent data) { SkjermService.tillatt(this, data); finish(); overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0); }
}
