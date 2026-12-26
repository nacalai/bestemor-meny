package no.willumsen.bestemormeny;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MenyActivity extends Activity {
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final Runnable hjem = () -> hjem(this);
    private final BroadcastReceiver nytt = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { tegn(); } };
    private int minutter; private long sistApnet;

    static void hjem(Context c) {
        c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    static int dp(Context c, float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics())); }

    @Override protected void onCreate(Bundle b) { super.onCreate(b); registerReceiver(nytt, new IntentFilter(KnappService.NYTT_OPPSETT), RECEIVER_NOT_EXPORTED); }
    @Override protected void onDestroy() { unregisterReceiver(nytt); super.onDestroy(); }
    @Override protected void onResume() { super.onResume(); tegn(); vent(); KnappService.fremme(this, this); }
    @Override protected void onPause() { hoved.removeCallbacks(hjem); KnappService.borte(this); super.onPause(); }
    @Override public void onUserInteraction() { vent(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }
    @Override public void onBackPressed() { hjem(this); }

    /** Bare menyen går tilbake av seg selv. Radio, TV og samtaler blir aldri avbrutt. */
    private void vent() {
        hoved.removeCallbacks(hjem);
        if (minutter > 0) hoved.postDelayed(hjem, minutter * 60_000L);
    }

    private void tegn() {
        Oppsett o = Oppsett.les(this);
        minutter = o.tilbakeEtterMin;
        List<Oppsett.Flis> vis = new ArrayList<>();
        for (Oppsett.Flis f : o.fliser)
            if (f.type.equals("nett") || getPackageManager().getLaunchIntentForPackage(f.pakke) != null) vis.add(f);

        int luft = dp(this, 20);
        LinearLayout rot = new LinearLayout(this);
        rot.setOrientation(LinearLayout.VERTICAL);
        rot.setPadding(luft, luft, luft, luft);

        LinearLayout topp = new LinearLayout(this);
        topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(o.tittel); t.setTextSize(44); t.setTextColor(0xFF10222E);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(this, 8), 0, luft, 0);
        // Fem sekunders trykk på overskriften åpner oppsettet. Vanskelig å gjøre ved et uhell.
        final Runnable apne = () -> startActivity(new Intent(this, OppsettActivity.class));
        t.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) hoved.postDelayed(apne, 5000);
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) hoved.removeCallbacks(apne);
            return true;
        });
        topp.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView tilbake = tydelig(this, o.hjemTekst, 34);
        tilbake.setOnClickListener(v -> hjem(this));
        topp.addView(tilbake);
        rot.addView(topp);

        boolean staende = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        int kol = Math.max(1, Math.min(staende ? Math.min(2, o.kolonner) : o.kolonner, Math.max(1, vis.size())));
        int rader = (vis.size() + kol - 1) / kol;
        LinearLayout rutenett = new LinearLayout(this);
        rutenett.setOrientation(LinearLayout.VERTICAL);
        for (int r = 0; r < rader; r++) {
            LinearLayout rad = new LinearLayout(this);
            for (int k = 0; k < kol; k++) {
                int i = r * kol + k;
                View v = i < vis.size() ? flis(vis.get(i), rader <= 2 && kol <= 3) : new Space(this);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
                p.setMargins(dp(this, 8), dp(this, 8), dp(this, 8), dp(this, 8));
                rad.addView(v, p);
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1);
            rad.setMinimumHeight(dp(this, 150));
            rutenett.addView(rad, p);
        }
        if (vis.isEmpty()) {
            TextView tom = new TextView(this);
            tom.setText("Her er det ikke lagt inn noe ennå."); tom.setTextSize(28); tom.setTextColor(0xFF10222E); tom.setGravity(Gravity.CENTER);
            rutenett.addView(tom, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        ScrollView rull = new ScrollView(this);
        rull.setFillViewport(true);
        rull.addView(rutenett, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1);
        rp.topMargin = dp(this, 12);
        rot.addView(rull, rp);
        setContentView(rot);
        rent(this);
    }
    /** Skjuler klokke, varsler og systemknapper, så det bare er våre knapper å trykke på. */
    static void rent(Activity a) {
        WindowInsetsController k = a.getWindow().getInsetsController();
        if (k == null) return;
        k.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        k.hide(WindowInsets.Type.systemBars());
    }
    /** Gul knapp med mørk tekst og hvit kant: synes både på lyse bilder, mørke bilder og film. */
    static TextView tydelig(Context c, String tekst, int storrelse) {
        TextView t = knapp(c, tekst, 0xFFFFD43B, storrelse);
        t.setTextColor(0xFF10222E);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFFFD43B); g.setCornerRadius(dp(c, 60)); g.setStroke(dp(c, 3), 0xFF10222E);
        GradientDrawable ytre = new GradientDrawable();
        ytre.setColor(Color.WHITE); ytre.setCornerRadius(dp(c, 60));
        LayerDrawable l = new LayerDrawable(new Drawable[]{ytre, g});
        int k = dp(c, 4); l.setLayerInset(1, k, k, k, k);
        t.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x5510222E), l, null));
        t.setPadding(dp(c, 34), dp(c, 20), dp(c, 34), dp(c, 20));
        return t;
    }

    private View flis(Oppsett.Flis f, boolean stort) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(this, 12), dp(this, 12), dp(this, 12), dp(this, 12));
        v.setBackground(flate(this, f.farge, 20));
        if (!f.ikon.isEmpty()) {
            TextView i = new TextView(this);
            i.setText(f.ikon); i.setTextSize(stort ? 88 : 60); i.setTextColor(Color.WHITE); i.setGravity(Gravity.CENTER);
            i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            v.addView(i);
        }
        TextView t = new TextView(this);
        t.setText(f.tekst); t.setTextSize(stort ? 40 : 32); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.addView(t);
        v.setContentDescription(f.tekst);
        v.setOnClickListener(x -> { if (SystemClock.elapsedRealtime() - sistApnet > 1500) { sistApnet = SystemClock.elapsedRealtime(); apne(f); } });
        return v;
    }

    private void apne(Oppsett.Flis f) {
        try {
            if (f.type.equals("nett"))
                startActivity(new Intent(this, NettActivity.class).putExtra("adresse", f.adresse).putExtra("tekst", f.tekst));
            else
                startActivity(Objects.requireNonNull(getPackageManager().getLaunchIntentForPackage(f.pakke)));
        } catch (RuntimeException e) { Toast.makeText(this, "Det gikk ikke å åpne " + f.tekst, Toast.LENGTH_LONG).show(); }
    }

    static Drawable flate(Context c, int farge, int runding) {
        GradientDrawable g = new GradientDrawable(); g.setColor(farge); g.setCornerRadius(dp(c, runding));
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x55FFFFFF), g, null);
    }
    static TextView knapp(Context c, String tekst, int farge, int storrelse) {
        TextView t = new TextView(c);
        t.setText(tekst); t.setTextSize(storrelse); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(c, 28), dp(c, 16), dp(c, 28), dp(c, 16));
        t.setBackground(flate(c, farge, 40));
        t.setClickable(true); t.setFocusable(true);
        return t;
    }
}
