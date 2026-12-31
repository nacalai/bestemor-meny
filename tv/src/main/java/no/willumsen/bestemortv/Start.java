package no.willumsen.bestemortv;

import android.content.*;

public class Start extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction(); if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        Tjener.start(c); Oppdater.planlegg(c);
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(a) && c.getSystemService(android.os.PowerManager.class).isInteractive()) try { c.startActivity(new Intent(c, TvActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException ignorert) { }
    }
}
