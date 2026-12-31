package no.willumsen.bestemormeny;

import android.app.*;
import android.content.*;
import android.os.*;
import android.service.notification.*;
import android.util.Log;

/**
 * Når GrandmaCall ringer mens hun ser på TV, spiller eller leser, viser Android bare et lite varsel øverst.
 * Her åpnes i stedet GrandmaCalls egen ringeskjerm i full størrelse. Vi svarer aldri og trykker aldri på noe.
 * Varsler fra alle andre apper hoppes over uten å bli lest, og navnet på den som ringer brukes ikke.
 */
public class RingerService extends NotificationListenerService {
    static final String GRANDMACALL = "com.theappsfactory.grandmacall";
    /** Sant fra det begynner å ringe til varselet er borte. */
    static volatile boolean ringer; static volatile boolean koblet; static volatile String siste = "";
    private String nokkel; private long tatt;
    private final Handler hoved = new Handler(Looper.getMainLooper());

    @Override public void onListenerConnected() { koblet = true; }
    @Override public void onListenerDisconnected() { koblet = false; slutt(); try { requestRebind(new ComponentName(this, RingerService.class)); } catch (RuntimeException e) { Log.w("Meny", "Ringevarsel", e); } }
    @Override public void onDestroy() { koblet = false; ringer = false; super.onDestroy(); }

    @Override public void onNotificationPosted(StatusBarNotification s) {
        boolean prove = Dev.pa(this) && s.getPackageName().equals("com.android.shell") && "ringeprove".equals(s.getTag());
        if (!s.getPackageName().equals(GRANDMACALL) && !prove) return;
        Notification n = s.getNotification(); PendingIntent apne = n.fullScreenIntent;
        if (prove) apne = PendingIntent.getActivity(this, 7, new Intent(this, BestemorSkjermActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        Log.i("Meny", "GrandmaCall-varsel: kanal=" + n.getChannelId() + " kategori=" + n.category + " fullskjerm=" + (n.fullScreenIntent != null) + " flagg=" + n.flags);
        if (apne == null) return; // tapte anrop, nye bilder og pågående samtale
        if (s.getKey().equals(nokkel) && SystemClock.elapsedRealtime() - tatt < 90_000) return; // samme anrop, bare oppdatert
        nokkel = s.getKey(); tatt = SystemClock.elapsedRealtime(); ringer = true; Fjernsyn.ringer(); KnappService.start(this, KnappService.RINGER);
        PendingIntent p = apne; hoved.postDelayed(() -> { if (ringer) ta(p); }, 300);
        long denne = tatt; hoved.postDelayed(() -> { if (tatt == denne) ringer = false; }, 90_000); // et varsel som blir hengende, skal ikke låse resten
    }
    @Override public void onNotificationRemoved(StatusBarNotification s) { if (s.getKey().equals(nokkel)) slutt(); }
    private void slutt() { ringer = false; nokkel = null; Fjernsyn.ringer(); }

    private void ta(PendingIntent p) {
        String hva;
        try { ActivityOptions o = ActivityOptions.makeBasic(); o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED); p.send(this, 0, null, null, null, null, o.toBundle()); hva = "åpnet ringeskjermen"; }
        catch (PendingIntent.CanceledException | RuntimeException e) {
            hva = "ringeskjermen svarte ikke, åpnet appen"; Intent i = getPackageManager().getLaunchIntentForPackage(GRANDMACALL); if (i != null) try { startActivity(i); } catch (RuntimeException x) { hva = "fikk ikke åpnet"; }
        }
        siste = new java.util.Date() + ": " + hva; Log.i("Meny", siste);
    }
}
