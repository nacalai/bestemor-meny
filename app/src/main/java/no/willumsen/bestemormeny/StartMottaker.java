package no.willumsen.bestemormeny;

import android.content.*;

public class StartMottaker extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) Nrk.sikre(c);
        OppdaterJobb.planlegg(c);
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) && Dev.pa(c)) OppdaterJobb.na(c); // venter selv til nettet er der
        KnappService.start(c, KnappService.OPPSTART);
    }
}
