package no.willumsen.bestemormeny;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;

/** Felles for alle skjermene bestemor ser. */
abstract class Skjerm extends Activity {
    @Override protected void attachBaseContext(Context c) {
        super.attachBaseContext(c);
        Configuration k = Dev.skala(c);
        if (k != null) applyOverrideConfiguration(k);
    }
}
