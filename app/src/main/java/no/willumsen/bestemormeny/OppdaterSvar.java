package no.willumsen.bestemormeny;

import android.content.*;
import android.content.pm.PackageInstaller;

/** Spretter aldri opp en dialog foran bestemor. Må noe godkjennes, vises det i status og oppsett. */
public class OppdaterSvar extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (s == PackageInstaller.STATUS_SUCCESS) OppdaterJobb.logg(c, "Oppdatert");
        else if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) OppdaterJobb.logg(c, "Android krever godkjenning. Installer nyeste versjon via adb");
        else OppdaterJobb.logg(c, "Installasjon feilet: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
    }
}
