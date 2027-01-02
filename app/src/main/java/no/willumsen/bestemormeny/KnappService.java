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
    private Status status, lett; private Lading lading; private View foler; private boolean prover;
    /** Når noen sist tok på skjermen (klokkeslett). Bare tidspunktet, aldri hvor eller i hvilken app. */
    private android.net.ConnectivityManager.NetworkCallback nettlogg;
    static volatile long sistTatt; static volatile boolean samtale, hosGrandmaCall;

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
            try { folg(); samtale = iSamtale(); vurder(); lading.sjekk(); Naer.puls(KnappService.this, iRo()); Drift.puls(KnappService.this); Beskjed.sjekk(KnappService.this); Vakt.puls(KnappService.this); Ankomst.puls(KnappService.this); } catch (RuntimeException e) { android.util.Log.e("Meny", "Knappen", e); } // pulsen må aldri stoppe
            if (SystemClock.elapsedRealtime() - sistHentet > HENT_HVERT) hent();
            hoved.postDelayed(this, getSystemService(PowerManager.class).isInteractive() ? 1000 : 15000);
        }
    };

    @Override protected void attachBaseContext(Context c) {
        android.content.res.Configuration k = Dev.skala(c);
        super.attachBaseContext(k == null ? c : c.createConfigurationContext(k));
    }
    @Override public void onCreate() {
        super.onCreate(); denne = this; Dev.ikon(this);
        deleteSharedPreferences("inngang"); // passordet til fjernstyring er borte fra v283
        NotificationManager n = getSystemService(NotificationManager.class);
        n.createNotificationChannel(new NotificationChannel("knapp", "Menyknapp", NotificationManager.IMPORTANCE_MIN));
        Notification v = new Notification.Builder(this, "knapp").setSmallIcon(R.drawable.ikon).setContentTitle("Menyknappen er på").build();
        startForeground(1, v, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        vindu = getSystemService(WindowManager.class); lyd = getSystemService(AudioManager.class);
        kamera = getSystemService(CameraManager.class); bruk = getSystemService(UsageStatsManager.class);
        o = Oppsett.les(this);
        kamera.registerAvailabilityCallback(kameraLytter, hoved);
        Logg.oppstart(this); nettlogg = Logg.nett(this); status = new Status(this, this::hent, Status.PORT); status.start(); lett = new Status(this, this::hent, 8080); lett.start(); // 8080 er lettere å huske
        OppdaterJobb.planlegg(this); lading = new Lading(this); Fjernsyn.start(this);
        registerReceiver(skjermPa, new IntentFilter(Intent.ACTION_SCREEN_ON));
        hoved.post(puls);
    }
    private final BroadcastReceiver skjermPa = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { hoved.removeCallbacks(puls); hoved.post(puls); } };
    @Override public int onStartCommand(Intent i, int flagg, int id) {
        String hva = i == null ? null : i.getAction();
        if (HENT.equals(hva)) { if (SystemClock.elapsedRealtime() - sistHentet > 30_000) hent(); }
        if (OPPSTART.equals(hva)) { hent(); hoved.postDelayed(() -> bak.execute(() -> Status.sikreAdb(this)), 20_000); }
        if (Beskjed.SJEKK.equals(hva)) try { Beskjed.sjekk(this); } catch (RuntimeException e) { android.util.Log.e("Meny", "Beskjed", e); }
        if (Vakt.LIVSTEGN.equals(hva)) Vakt.alarm(this);
        if (RINGER.equals(hva)) { hoved.removeCallbacks(puls); hoved.post(puls); return START_STICKY; }
        vurder();
        return START_STICKY;
    }
    /** Ett usynlig punkt som får vite at skjermen ble tatt på, men ikke hvor. Tar aldri imot trykket selv. */
    private void folg() {
        if (foler != null || !Settings.canDrawOverlays(this)) return;
        View v = new View(this);
        v.setOnTouchListener((w, e) -> { if (e.getAction() == MotionEvent.ACTION_OUTSIDE) { boolean fraBildene = hosGrandmaCall && egenSkjerm == null && iBildene(); sistTatt = System.currentTimeMillis(); if (hosGrandmaCall && egenSkjerm == null) sistHosBildene = sistTatt; hvil(); if (fraBildene) taOver(); } return false; });
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM | Gravity.LEFT;
        try { vindu.addView(v, p); foler = v; } catch (RuntimeException e) { android.util.Log.w("Meny", "Fikk ikke målt bruk", e); }
    }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() {
        denne = null; hoved.removeCallbacksAndMessages(null); kamera.unregisterAvailabilityCallback(kameraLytter); unregisterReceiver(skjermPa); if (nettlogg != null) getSystemService(android.net.ConnectivityManager.class).unregisterNetworkCallback(nettlogg);
        lading.stopp(); status.stopp(); lett.stopp(); bak.shutdownNow(); skjul(); if (foler != null) try { vindu.removeView(foler); } catch (RuntimeException ignorert) { } super.onDestroy();
    }

    void hent() {
        sistHentet = SystemClock.elapsedRealtime();
        bak.execute(() -> {
            if (!Oppsett.hent(this)) return;
            hoved.post(() -> { o = Oppsett.les(this); skjul(); vurder(); sendBroadcast(new Intent(NYTT_OPPSETT).setPackage(getPackageName())); });
        });
    }

    /**
     * GrandmaCall rydder ikke alltid etter seg: lydmodus og mikrofon kan stå på lenge etter at samtalen er slutt.
     * Derfor er kamera og stemme i høyttaleren de eneste sikre tegnene. Lydmodus alene gjelder bare mens samtalen kobles opp.
     */
    private long modusFra, tegnFra; private boolean modusBrukt; private static KnappService denne;
    /** Fersk måling, så radioen kommer raskt tilbake. Bare fra hovedtråden. */
    static boolean naaSamtale() { KnappService k = denne; return k == null ? samtale : (samtale = k.iSamtale()); }
    static volatile String knappStatus = "";
    private boolean kameraOpptatt() { return !kameraIBruk.isEmpty(); }
    private boolean stemme() {
        for (android.media.AudioPlaybackConfiguration a : lyd.getActivePlaybackConfigurations()) {
            int u = a.getAudioAttributes().getUsage();
            if (u == android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE || u == android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION) return true;
        }
        return false;
    }
    /** Styrer om radioen skal tie, og hva statussiden sier. */
    boolean iSamtale() {
        long na = SystemClock.elapsedRealtime();
        if (lyd.getMode() == AudioManager.MODE_NORMAL) { modusFra = 0; modusBrukt = false; } else if (modusFra == 0) modusFra = na;
        if (RingerService.ringer || kameraOpptatt() || stemme()) { modusBrukt = true; return true; }
        return modusFra != 0 && !modusBrukt && na - modusFra < 15_000; // har samtalen vært i gang, er den slutt når bilde og lyd er borte
    }
    /** Knappen skal heller vises en gang for mye enn å bli borte. Uten både bilde og lyd skjules den i høyst ett minutt. */
    private boolean skalVike() {
        long na = SystemClock.elapsedRealtime(); boolean tegn = RingerService.ringer || kameraOpptatt() || stemme(); // lydmodus alene er aldri grunn nok
        if (!tegn) { if (tegnFra != 0) hjemSiden = System.currentTimeMillis(); tegnFra = 0; return false; }
        if (tegnFra == 0) tegnFra = na;
        return kameraOpptatt() && (stemme() || lyd.getMode() != AudioManager.MODE_NORMAL) || na - tegnFra < 60_000;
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
        for (Map.Entry<String, String> x : iGang.entrySet()) { skjerm = x.getKey(); forrest = x.getValue(); } hosGrandmaCall = forrest.equals(RingerService.GRANDMACALL); // tom liste: behold det vi visste
    }

    static boolean erForrest(String pakke) { KnappService k = denne; if (k == null || !harBruk(k)) return false; k.finnForrest(); return k.forrest.equals(pakke); }
    private long egenFra, lagtTil;
    private void vurder() {
        if (!Settings.canDrawOverlays(this) || !o.knappVis || egenSkjerm != null || skalVike()) { knappStatus = egenSkjerm != null ? "egen skjerm" : !o.knappVis ? "av i oppsettet" : !Settings.canDrawOverlays(this) ? "mangler tillatelse" : "samtale"; skjul(); return; }
        boolean kjenner = harBruk(this);
        if (kjenner) finnForrest();
        if (Dev.plassholder(this)) { // Knappen følger bare med fra plassholderen til man går til nettbrettets egen startskjerm.
            boolean plassholder = skjerm.endsWith("BestemorSkjermActivity");
            if (plassholder) prover = true; else if (!kjenner || forrest.equals(hjemPakke(this))) prover = false;
            if (!prover) { skjul(); return; }
            if (plassholder) { vis(o.knappTekst, true); return; }
        }
        // Egen skjerm er lukket, men Android har ikke meldt neste app ennå. Vent til neste runde.
        // Kommer det aldri noen melding, står hun på hjemskjermen.
        boolean egen = kjenner && forrest.equals(getPackageName()); long t = SystemClock.elapsedRealtime();
        if (!egen) egenFra = 0; else if (egenFra == 0) egenFra = t;
        if (egen && t - egenFra < 4000) { knappStatus = "venter på neste app"; skjul(); return; }
        if (skjerm.toLowerCase(Locale.ROOT).contains("incoming")) { skjul(); return; }
        boolean hjemme = !kjenner || egen || forrest.isEmpty() || forrest.equals(hjemPakke(this));
        vis(hjemme && !o.egetHjem ? o.knappTekst : o.hjemTekst, hjemme);
    }

    /** Spiller radioen, ligger Stopp radio for seg selv nederst i midten, med levende lydbølge. Den blir stående over bildene. */
    private View radioKnapp;
    private void visRadio(boolean ja) {
        if (radioKnapp != null && ja && !radioKnapp.isAttachedToWindow() && SystemClock.elapsedRealtime() - radioLagtTil > 2000) visRadio(false);
        if (ja == (radioKnapp != null)) return;
        if (!ja) { try { vindu.removeView(radioKnapp); } catch (RuntimeException ignorert) { } radioKnapp = null; return; }
        TextView s = MenyActivity.stoppRadio(this, 34, () -> { sistTatt = System.currentTimeMillis(); visRadio(false); hoved.postDelayed(this::vurder, 200); });
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL; p.y = MenyActivity.dp(this, 28);
        try { vindu.addView(s, p); radioKnapp = s; radioLagtTil = SystemClock.elapsedRealtime(); } catch (RuntimeException e) { android.util.Log.w("Meny", "Fikk ikke vist Stopp radio", e); }
    }
    private long radioLagtTil;
    private void vis(String tekst, boolean hjemme) {
        boolean radio = hjemme && RadioService.spiller(); String merke = tekst + (radio ? " + Stopp radio" : ""); visRadio(radio);
        if (knapp != null && !knapp.isAttachedToWindow() && SystemClock.elapsedRealtime() - lagtTil > 2000) skjulKnapp(); // Android har fjernet den: legg den til på nytt
        if (knapp != null && tekst.equals(vistTekst)) { fullskjerm(); hvil(); knappStatus = "vises: " + merke + (hviler ? " (borte mens bildene vises, kommer når hun tar på skjermen)" : pille.getVisibility() == View.VISIBLE ? "" : " (skjult over film til hun tar på skjermen)"); return; }
        skjulKnapp();
        int str = o.storrelse.equals("liten") ? 26 : o.storrelse.equals("middels") ? 32 : 40;
        TextView k = MenyActivity.pille(this, tekst, str, hjemme && !o.egetHjem ? R.drawable.rutenett : R.drawable.hjem);
        k.setOnClickListener(v -> {
            sistTatt = System.currentTimeMillis();
            skjulKnapp();
            if (hjemme && !o.egetHjem) startActivity(new Intent(this, MenyActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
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
        FrameLayout ramme = new FrameLayout(this); ramme.setMinimumWidth(1); ramme.setMinimumHeight(1); 
        ramme.addView(k);
        ramme.setOnTouchListener((v, e) -> { if (e.getAction() == MotionEvent.ACTION_OUTSIDE) { sistBerort = SystemClock.elapsedRealtime(); fullskjerm(); } return false; });
        overAnnen = !hjemme; sistBerort = SystemClock.elapsedRealtime();
        try { vindu.addView(ramme, p); knapp = ramme; pille = k; vistTekst = tekst; lagtTil = SystemClock.elapsedRealtime(); knappStatus = "vises: " + merke; hvil(); }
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
    /**
     * Etter en halv minutts ro viser GrandmaCall familiebildene i full skjerm. Da toner knappen bort, og kommer tilbake på det samme
     * trykket som henter fram ansiktene. Klokka til GrandmaCall går også mens hun er i menyen, så bare trykk i GrandmaCall teller. Etter en samtale begynner tiden på nytt.
     * "Stopp radio" blir stående så lenge radioen spiller.
     */
    private boolean iBildene() { return o.bilderEtterSek > 0 && System.currentTimeMillis() - Math.max(sistHosBildene, hjemSiden) >= o.bilderEtterSek * 1000L; }
    /** Annen lyd enn vår egen radio. Ringetonen til GrandmaCall er vanlig medialyd. */
    private boolean annenLyd() { int n = 0; for (android.media.AudioPlaybackConfiguration a : lyd.getActivePlaybackConfigurations()) if (a.getAudioAttributes().getUsage() == android.media.AudioAttributes.USAGE_MEDIA) n++; return n > (RadioService.lyder() ? 1 : 0); }
    /**
     * Hun tok på familiebildene: vis hjemskjermen vår, eller fjernkontrollen mens noe står på TV-en. Ringer det, holder vi oss unna, så trykket går til GrandmaCall.
     * De første sekundene følger vi med, og viker straks hvis et anrop kom samtidig.
     */
    private static volatile long ringerSelv;
    private void taOver() {
        if (!o.egetHjem || SystemClock.elapsedRealtime() - ringerSelv < 20_000 || iSamtale() || annenLyd()) return;
        hoved.postDelayed(() -> {
            if (iSamtale() || annenLyd() || egenSkjerm != null) return; if (Fjernsyn.viser() && !RadioService.spiller()) FjernActivity.fraBildene(this); else MenyActivity.hjem(this); vikForAnrop();
        }, 120);
    }
    /** De første sekundene etter at vi la oss foran GrandmaCall: kommer det et anrop, går vi vekk igjen. */
    private void vikForAnrop() {
        for (int ms = 400; ms <= 6000; ms += 400) hoved.postDelayed(() -> { if (egenSkjerm instanceof NaerActivity && (iSamtale() || annenLyd())) ((NaerActivity) egenSkjerm).vik(); else if ((egenSkjerm instanceof HjemActivity || egenSkjerm instanceof FjernActivity) && (iSamtale() || annenLyd())) MenyActivity.bilder(this); }, ms);
    }
    /** Hun ser på familiebildene, og ingenting annet skjer: ingen samtale, ingen lyd og ingenting på TV-en. */
    private boolean iRo() { return o.egetHjem && hosGrandmaCall && egenSkjerm == null && iBildene() && !iSamtale() && !annenLyd() && !Fjernsyn.viser() && !ringteSelv() && !skjerm.toLowerCase(Locale.ROOT).contains("incoming") && getSystemService(PowerManager.class).isInteractive(); }
    /** Noe er i nærheten. Har hun begynt på noe annet imens, lar vi det være. */
    static void visNaer(Naer.Ting t) { KnappService k = denne; if (k == null || !k.iRo()) return; Naer.naa = t; Naer.merk(k, t); k.startActivity(new Intent(k, NaerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); k.vikForAnrop(); }
    /** Noen ringer eller snakker. Bare fra hovedtråden. */
    static boolean anrop() { KnappService k = denne; return RingerService.ringer || k != null && (k.iSamtale() || k.annenLyd()); }
    /** Samtalen er over, og noe står på TV-en: tilbake til fjernkontrollen, så hun kan velge «Fortsett». Bare fra hovedtråden. */
    static void etterSamtale() {
        KnappService k = denne; if (k == null || !k.o.egetHjem || !hosGrandmaCall || egenSkjerm != null || k.iSamtale() || k.annenLyd() || RadioService.spiller()) return; FjernActivity.fraBildene(k); k.vikForAnrop();
    }
    /** GrandmaCall er framme og lager lyd. Ringetonen er vanlig medialyd, både inn og ut, og når appen alt er framme, er det ikke sikkert det kommer noe varsel. Bare fra hovedtråden. */
    static boolean ringetone() { KnappService k = denne; return k != null && hosGrandmaCall && egenSkjerm == null && k.annenLyd(); }
    /** Hun valgte «Ring familien» for litt siden. */
    static boolean ringteSelv() { return ringerSelv > 0 && SystemClock.elapsedRealtime() - ringerSelv < 5 * 60_000L; }
    /** Viser ansiktene i GrandmaCall. Hun velger selv hvem hun vil ringe. */
    static void ringFamilien(Context c) {
        ringerSelv = SystemClock.elapsedRealtime(); MenyActivity.bilder(c); KnappService k = denne; if (k == null) return;
        k.hoved.postDelayed(() -> { if (egenSkjerm == null && !k.iSamtale() && !k.annenLyd()) TrykkService.hentAnsiktene(); }, 450);
    }
    private long hjemSiden = System.currentTimeMillis(), sistHosBildene; private boolean hviler;
    private void hvil() {
        if (knapp == null || overAnnen) return;
        long na = System.currentTimeMillis();
        boolean h = o.bilderEtterSek > 0 && hosGrandmaCall && na - Math.max(sistHosBildene, hjemSiden) >= o.bilderEtterSek * 1000L;
        if (h == hviler && pille.getVisibility() == (h ? View.GONE : View.VISIBLE)) return;
        if (h && hviler) return; // toner bort nå
        hviler = h; final View k = pille; k.animate().cancel();
        if (h && !knapp.isAttachedToWindow()) k.setVisibility(View.GONE); // bygd på nytt midt i bildevisningen: ikke blink
        else if (h) k.animate().alpha(0).setDuration(500).withEndAction(() -> { if (hviler) k.setVisibility(View.GONE); });
        else { k.setAlpha(1); k.setVisibility(View.VISIBLE); }
    }
    private void skjul() { visRadio(false); skjulKnapp(); }
    private void skjulKnapp() {
        hviler = false;
        hoved.removeCallbacks(demp);
        if (knapp != null) { try { vindu.removeView(knapp); } catch (RuntimeException ignorert) { } knapp = null; pille = null; vistTekst = ""; }
    }
}
