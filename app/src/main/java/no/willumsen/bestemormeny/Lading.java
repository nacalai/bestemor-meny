package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/**
 * "Sett meg til lading". GrandmaCall har sitt eget varsel, men bare når den er framme. Ser hun på TV, spiller eller leser, sier vi fra her.
 * Varselet stopper ingenting, går bort av seg selv og med ett trykk, og vises ikke under samtaler.
 */
final class Lading {
    static final int LAVT = 20;
    /** Batteriet skal ikke bli varmere enn 45 grader. Sies fra i loggen én gang, og på nytt først når det har kjølt seg ned. */
    private static final double VARMT = 45, KJOLIG = 40; private boolean varmt;
    static volatile double grader; static volatile int prosent = 100; static volatile boolean lader = true;
    static boolean lavt() { return !lader && prosent <= LAVT; }

    private final KnappService c; private final Handler hoved = new Handler(Looper.getMainLooper()); private final WindowManager vindu;
    private View kort; private int sistVist = 101; private long naar; private boolean varslet, kjent; private int forrige = 100;
    private final BroadcastReceiver nytt = new BroadcastReceiver() { @Override public void onReceive(Context x, Intent i) { les(i); } };
    private final Runnable bort = this::skjul;

    Lading(KnappService c) { this.c = c; vindu = c.getSystemService(WindowManager.class); les(c.registerReceiver(nytt, new IntentFilter(Intent.ACTION_BATTERY_CHANGED))); }
    void stopp() { c.unregisterReceiver(nytt); hoved.removeCallbacksAndMessages(null); skjul(); }

    private void les(Intent i) {
        if (i == null) return; boolean ladet = lader, varLavt = lavt();
        prosent = 100 * i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)); lader = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        if (kjent && lader != ladet) Logg.skriv(c, "strom", (lader ? "Begynte å lade" : "Koblet fra laderen") + " på " + prosent + " %"); if (kjent && !lader && prosent < forrige && (prosent == 20 || prosent == 10 || prosent == 5)) Logg.skriv(c, "strom", "Lite strøm: " + prosent + " %"); forrige = prosent; kjent = true;
        if (lader && !ladet && varslet) { varslet = false; vis("Takk! Nå lader jeg.", "Batteriet er på " + prosent + " %.", 0xFF2F6B45, 5000); }
        grader = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0; if (!varmt && grader >= VARMT) { varmt = true; Logg.skriv(c, "feil", "Nettbrettet er for varmt: " + Math.round(grader) + " °C" + (lader ? ", mens det lader" : "")); } else if (varmt && grader <= KJOLIG) { varmt = false; Logg.skriv(c, "strom", "Nettbrettet er kjølig igjen: " + Math.round(grader) + " °C"); }
        if (!lavt()) sistVist = 101; if (varLavt != lavt()) c.sendBroadcast(new Intent(KnappService.NYTT_OPPSETT).setPackage(c.getPackageName())); // hjemskjermen tegnes på nytt
        sjekk();
    }
    /** Kalles hvert sekund. Sier fra ved 20, 15 og 10 prosent, så for hver prosent, og ellers hvert tiende minutt. */
    void sjekk() {
        // Viker for samtaler, for GrandmaCall (som har sitt eget varsel) og for hjemskjermen (der det står nederst).
        if (kort != null && (KnappService.samtale || KnappService.hosGrandmaCall && KnappService.egenSkjerm == null || KnappService.egenSkjerm instanceof HjemActivity)) skjul();
        if (!lavt() || KnappService.samtale) return;
        if (kort != null || KnappService.hosGrandmaCall && KnappService.egenSkjerm == null || KnappService.egenSkjerm instanceof HjemActivity || !c.getSystemService(PowerManager.class).isInteractive()) return;
        boolean ny = prosent <= sistVist - 5 || prosent <= 10 && prosent < sistVist || sistVist > 100; if (!ny && SystemClock.elapsedRealtime() - naar < 10 * 60_000L) return;
        sistVist = prosent; varslet = true; vis("Sett meg til lading, er du snill", "Batteriet er på " + prosent + " %." + (prosent <= 10 ? " Snart slår jeg meg av." : ""), 0xFFD9363E, prosent <= 10 ? 25_000 : 14_000);
    }
    private void vis(String s, String under, int farge, long ms) {
        skjul(); if (!Settings.canDrawOverlays(c)) return; naar = SystemClock.elapsedRealtime();
        LinearLayout v = lag(c, s, under, farge); v.setElevation(MenyActivity.dp(c, 10)); v.setOnClickListener(x -> skjul());
        FrameLayout r = new FrameLayout(c); int l = MenyActivity.dp(c, 16); r.setPadding(l, l, l, l); r.setClipToPadding(false); r.addView(v, new FrameLayout.LayoutParams(-1, -2));
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(Math.min(MenyActivity.dp(c, 760), vindu.getMaximumWindowMetrics().getBounds().width()), -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT); p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL; p.y = MenyActivity.dp(c, 96);
        try { vindu.addView(r, p); kort = r; hoved.postDelayed(bort, ms); } catch (RuntimeException e) { android.util.Log.w("Meny", "Fikk ikke vist ladevarsel", e); }
    }
    private void skjul() { hoved.removeCallbacks(bort); if (kort != null) { try { vindu.removeView(kort); } catch (RuntimeException ignorert) { } kort = null; } }

    /** Samme utseende i varselet og på hjemskjermen. */
    static LinearLayout lag(Context c, String s, String under, int farge) {
        LinearLayout v = new LinearLayout(c); v.setGravity(Gravity.CENTER_VERTICAL); v.setBackground(MenyActivity.kort(c)); v.setPadding(MenyActivity.dp(c, 20), MenyActivity.dp(c, 14), MenyActivity.dp(c, 36), MenyActivity.dp(c, 14));
        ImageView i = new ImageView(c); i.setImageResource(R.drawable.batteri); i.setScaleType(ImageView.ScaleType.CENTER); i.setBackground(MenyActivity.flate(c, farge, 40)); i.setClickable(false); v.addView(i, new LinearLayout.LayoutParams(MenyActivity.dp(c, 78), MenyActivity.dp(c, 78)));
        LinearLayout h = new LinearLayout(c); h.setOrientation(LinearLayout.VERTICAL); h.setPadding(MenyActivity.dp(c, 20), 0, 0, 0);
        for (int n = 0; n < 2; n++) { TextView t = new TextView(c); t.setText(n == 0 ? s : under); t.setTextSize(n == 0 ? 32 : 23); t.setTextColor(n == 0 ? MenyActivity.PLOMME : 0xFF6E5560); t.setTypeface(MenyActivity.skrift(c)); h.addView(t); }
        v.addView(h); return v;
    }
}
