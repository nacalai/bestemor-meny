package no.willumsen.bestemormeny;

import android.content.*;

public class StartMottaker extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        OppdaterJobb.planlegg(c);
        KnappService.start(c, KnappService.OPPSTART);
    }
}
