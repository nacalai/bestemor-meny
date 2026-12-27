package no.willumsen.bestemormeny;

import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.PixelFormat;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.*;
import java.util.concurrent.*;

/** Den flytende knappen. Skjules under samtaler. Holder også oppsettet ferskt og statussiden i gang. */
public class KnappService extends Service {
    static final String NYTT_OPPSETT = "no.willumsen.bestemormeny.NYTT", HENT = "hent", OPPSTART = "oppstart", RINGER = "ringer";
    private static final long HENT_HVERT = 10 * 60_000L;

    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newSingleThreadExecutor();
    private final Set<String> kameraIBruk = new HashSet<>();
    private WindowManager vindu; private AudioManager lyd; private CameraManager kamera; private UsageStatsManager bruk;
    private FrameLayout knapp; private TextView pille; private boolean overAnnen; private long sistBerort; private Oppsett o; private String vistTekst = "", forrest = "", skjerm = ""; private long sistHentet, sistSpurt;
    private Status status; private View foler; private boolean prover;
    /** Når noen sist tok på skjermen (klokkeslett). Bare tidspunktet, aldri hvor eller i hvilken app. */
    static volatile long sistTatt; static volatile boolean samtale;

    /** Hvilken av våre egne skjermer som er fremme. Settes av skjermene selv, uten forsinkelse. */
    static volatile Object egenSkjerm;
    static void fremme(Context c, Object skjerm) { egenSkjerm = skjerm; start(c, HENT); }
    static void borte(Object skjerm) { if (egenSkjerm == skjerm) egenSkjerm = null; }

    static void start(Context c, String hva) {
        try { c.startForegroundService(new Intent(c, KnappService.class).setAction(hva)); }
        catch (RuntimeException e) { android.util.Log.w("Meny", "Fikk ikke startet knappen", e); }
    }

    private final CameraManager.AvailabilityCallback kameraLytter = new CameraManager.AvailabilityCallback() {
        @Override public void onCameraUnavailable(String id) { kameraIBruk.add(id); vurder(); }
        @Override public void onCameraAvailable(String id) { kameraIBruk.remove(id); vurder(); }
    };
    private final Runnable demp = () -> { if (knapp != null) knapp.animate().alpha(.6f).setDuration(600); };
    private final Runnable puls = new Runnable() {
        @Override public void run() {
            folg(); samtale = iSamtale(); vurder();
            if (SystemClock.elapsedRealtime() - sistHentet > HENT_HVERT) hent();
            hoved.postDelayed(this, getSystemService(PowerManager.class).isInteractive() ? 1000 : 15000);
        }
    };

    @Override protected void attachBaseContext(Context c) {
        android.content.res.Configuration k = Dev.skala(c);
        super.attachBaseContext(k == null ? c : c.createConfigurationContext(k));
    }
    @Override public void onCreate() {
        super.onCreate(); Dev.ikon(this);
        NotificationManager n = getSystemService(NotificationManager.class);
        n.createNotificationChannel(new NotificationChannel("knapp", "Menyknapp", NotificationManager.IMPORTANCE_MIN));
        Notification v = new Notification.Builder(this, "knapp").setSmallIcon(R.drawable.ikon).setContentTitle("Menyknappen er på").build();
        startForeground(1, v, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        vindu = getSystemService(WindowManager.class); lyd = getSystemService(AudioManager.class);
        kamera = getSystemService(CameraManager.class); bruk = getSystemService(UsageStatsManager.class);
        o = Oppsett.les(this);
        kamera.registerAvailabilityCallback(kameraLytter, hoved);
        status = new Status(this, this::hent); status.start();
        OppdaterJobb.planlegg(this);
        hoved.post(puls);
    }
    @Override public int onStartCommand(Intent i, int flagg, int id) {
        String hva = i == null ? null : i.getAction();
        if (HENT.equals(hva)) { if (SystemClock.elapsedRealtime() - sistHentet > 30_000) hent(); }
        if (OPPSTART.equals(hva)) { hent(); hoved.postDelayed(() -> bak.execute(() -> Status.sikreAdb(this)), 20_000); }
        if (RINGER.equals(hva)) { hoved.removeCallbacks(puls); hoved.post(puls); return START_STICKY; }
        vurder();
        return START_STICKY;
    }
    /** Ett usynlig punkt som får vite at skjermen ble tatt på, men ikke hvor. Tar aldri imot trykket selv. */
    private void folg() {
        if (foler != null || !Settings.canDrawOverlays(this)) return;
        View v = new View(this);
        v.setOnTouchListener((w, e) -> { if (e.getAction() == MotionEvent.ACTION_OUTSIDE) sistTatt = System.currentTimeMillis(); return false; });
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM | Gravity.LEFT;
        try { vindu.addView(v, p); foler = v; } catch (RuntimeException e) { android.util.Log.w("Meny", "Fikk ikke målt bruk", e); }
    }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() {
        hoved.removeCallbacksAndMessages(null); kamera.unregisterAvailabilityCallback(kameraLytter);
        status.stopp(); bak.shutdownNow(); skjul(); if (foler != null) try { vindu.removeView(foler); } catch (RuntimeException ignorert) { } super.onDestroy();
    }

    void hent() {
        sistHentet = SystemClock.elapsedRealtime();
        bak.execute(() -> {
            if (!Oppsett.hent(this)) return;
            hoved.post(() -> { o = Oppsett.les(this); skjul(); vurder(); sendBroadcast(new Intent(NYTT_OPPSETT).setPackage(getPackageName())); });
        });
    }

    /** Samtale, ringing eller kamera i bruk: da skal ingenting ligge i veien. */
    boolean iSamtale() {
        if (RingerService.ringer) return true;
        if (!kameraIBruk.isEmpty() && !KameraActivity.egetKamera || lyd.getMode() != AudioManager.MODE_NORMAL) return true;
        for (android.media.AudioPlaybackConfiguration a : lyd.getActivePlaybackConfigurations()) {
            int u = a.getAudioAttributes().getUsage();
            if (u == android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE || u == android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION) return true;
        }
        return false;
    }

    static boolean harBruk(Context c) {
        return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }
    static String hjemPakke(Context c) {
        ResolveInfo r = c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return r == null ? "" : r.activityInfo.packageName;
    }
    /** Skjermer som er i gang, nyeste sist. "Nylige apper" kan legge seg over en app uten at den settes på pause, og da meldes den ikke på nytt etterpå. */
    private final LinkedHashMap<String, String> iGang = new LinkedHashMap<>();
    private void finnForrest() {
        long na = System.currentTimeMillis();
        UsageEvents h = bruk.queryEvents(sistSpurt == 0 ? na - 6 * 3600_000L : sistSpurt - 3000, na);
        sistSpurt = na;
        UsageEvents.Event e = new UsageEvents.Event();
        while (h != null && h.hasNextEvent()) { h.getNextEvent(e); 
            String k = String.valueOf(e.getClassName());
            if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) { iGang.remove(k); iGang.put(k, e.getPackageName()); }
            else if (e.getEventType() == UsageEvents.Event.ACTIVITY_PAUSED) iGang.remove(k);
        }
        for (Map.Entry<String, String> x : iGang.entrySet()) { skjerm = x.getKey(); forrest = x.getValue(); } // tom liste: behold det vi visste
    }

    private void vurder() {
        if (!Settings.canDrawOverlays(this) || !o.knappVis || egenSkjerm != null || iSamtale()) { skjul(); return; }
        boolean kjenner = harBruk(this);
        if (kjenner) finnForrest();
        if (Dev.plassholder(this)) { // Knappen følger bare med fra plassholderen til man går til nettbrettets egen startskjerm.
            boolean plassholder = skjerm.endsWith("BestemorSkjermActivity");
            if (plassholder) prover = true; else if (!kjenner || forrest.equals(hjemPakke(this))) prover = false;
            if (!prover) { skjul(); return; }
            if (plassholder) { vis(RadioService.spiller() ? "Stopp radio" : o.knappTekst, true); return; }
        }
        // Egen skjerm er lukket, men Android har ikke meldt neste app ennå. Vent til neste runde.
        if (kjenner && forrest.equals(getPackageName())) { skjul(); return; }
        if (skjerm.toLowerCase(Locale.ROOT).contains("incoming")) { skjul(); return; }
        boolean hjemme = !kjenner || forrest.isEmpty() || forrest.equals(hjemPakke(this));
        vis(!hjemme ? o.hjemTekst : RadioService.spiller() ? "Stopp radio" : o.knappTekst, hjemme);
    }

    private void vis(String tekst, boolean hjemme) {
        if (knapp != null && tekst.equals(vistTekst)) { fullskjerm(); return; }
        skjul();
        int str = o.storrelse.equals("liten") ? 26 : o.storrelse.equals("middels") ? 32 : 40;
        TextView k = MenyActivity.pille(this, tekst, str, tekst.equals("Stopp radio") ? R.drawable.stopp : hjemme ? R.drawable.rutenett : R.drawable.hjem);
        if (tekst.equals("Stopp radio")) k.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 36));
        k.setOnClickListener(v -> {
            sistTatt = System.currentTimeMillis();
            skjul();
            if (tekst.equals("Stopp radio")) { RadioService.stopp(this); hoved.postDelayed(this::vurder, 300); return; }
            if (hjemme) startActivity(new Intent(this, MenyActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            else MenyActivity.hjem(this);
        });
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | (hjemme ? 0 : WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH), PixelFormat.TRANSLUCENT);
        p.gravity = (o.plassering.startsWith("oppe") ? Gravity.TOP : Gravity.BOTTOM)
            | (o.plassering.endsWith("venstre") ? Gravity.LEFT : o.plassering.endsWith("midten") ? Gravity.CENTER_HORIZONTAL : Gravity.RIGHT);
        p.x = p.y = MenyActivity.dp(this, 24);
        if (o.plassering.equals("oppe-klokka")) { // ledig felt mellom hilsenen og klokka i GrandmaCall
            p.gravity = Gravity.TOP | Gravity.RIGHT; p.x = MenyActivity.dp(this, 272); p.y = MenyActivity.dp(this, 27);
        }
        FrameLayout ramme = new FrameLayout(this); ramme.setMinimumWidth(1); ramme.setMinimumHeight(1); ramme.addView(k);
        ramme.setOnTouchListener((v, e) -> { if (e.getAction() == MotionEvent.ACTION_OUTSIDE) { sistBerort = SystemClock.elapsedRealtime(); fullskjerm(); } return false; });
        overAnnen = !hjemme; sistBerort = SystemClock.elapsedRealtime();
        try { vindu.addView(ramme, p); knapp = ramme; pille = k; vistTekst = tekst; }
        catch (RuntimeException e) { android.util.Log.w("Meny", "Fikk ikke vist knappen", e); return; }
        // Over film og TV blir knappen svakere etter litt, men den virker fortsatt.
        if (!hjemme && o.dempEtterSek > 0) hoved.postDelayed(demp, o.dempEtterSek * 1000L);
    }
    /** I fullskjerm, som film, er knappen borte til hun tar på skjermen. Da vises den i fem sekunder. */
    private void fullskjerm() {
        if (knapp == null || !overAnnen) return;
        WindowInsets i = knapp.getRootWindowInsets();
        int[] sted = new int[2]; knapp.getLocationOnScreen(sted);
        boolean full = o.plassering.startsWith("oppe") ? sted[1] <= ((WindowManager.LayoutParams) knapp.getLayoutParams()).y + 2 : i != null && !i.isVisible(WindowInsets.Type.statusBars());
        int vis = !full || SystemClock.elapsedRealtime() - sistBerort < 5000 ? View.VISIBLE : View.GONE;
        if (pille.getVisibility() != vis) pille.setVisibility(vis);
    }
    private void skjul() {
        hoved.removeCallbacks(demp);
        if (knapp != null) { try { vindu.removeView(knapp); } catch (RuntimeException ignorert) { } knapp = null; pille = null; vistTekst = ""; }
    }
}
