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

public class MenyActivity extends Skjerm {
    final Handler hoved = new Handler(Looper.getMainLooper());
    private final Runnable hjem = () -> bilder(this);
    private final BroadcastReceiver nytt = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { tegn(); } };
    private int minutter; private long sistApnet;

    /** Hjem er vår egen hjemskjerm når den er slått på i oppsettet, ellers GrandmaCall. */
    static void hjem(Context c) {
        if (Oppsett.les(c).egetHjem) c.startActivity(new Intent(c, HjemActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)); else bilder(c);
    }
    /** GrandmaCall: familiebildene, eller ansiktene hvis det er kort tid siden hun trykket der. */
    static void bilder(Context c) {
        if (Dev.plassholder(c)) { c.startActivity(new Intent(c, BestemorSkjermActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)); return; }
        c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    static int dp(Context c, float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics())); }

    @Override protected void onCreate(Bundle b) { super.onCreate(b); IntentFilter hva = new IntentFilter(KnappService.NYTT_OPPSETT); hva.addAction(RadioService.ENDRET); registerReceiver(nytt, hva, RECEIVER_NOT_EXPORTED); }
    @Override protected void onDestroy() { unregisterReceiver(nytt); super.onDestroy(); }
    @Override protected void onResume() { super.onResume(); tegn(); vent(); KnappService.fremme(this, this); }
    @Override protected void onPause() { hoved.removeCallbacks(hjem); KnappService.borte(this); super.onPause(); }
    @Override public void onUserInteraction() { vent(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }
    @Override public void onBackPressed() { hjem(this); }

    /** Bare menyen går tilbake av seg selv. Radio, TV og samtaler blir aldri avbrutt. */
    long ventMs() { return minutter * 60_000L; }
    private void vent() {
        hoved.removeCallbacks(hjem); long ms = ventMs();
        if (ms > 0) hoved.postDelayed(hjem, ms);
    }

    void tegn() {
        Oppsett o = Oppsett.les(this);
        minutter = o.tilbakeEtterMin;
        List<Oppsett.Flis> vis = new ArrayList<>();
        for (Oppsett.Flis f : o.fliser) if (o.egetHjem && HjemActivity.paaHjem(o).contains(f)) continue; // står allerede på hjemskjermen
            else if (!f.type.equals("sted") || Sted.noen(this)) // vises bare når noen deler
            if (f.type.equals("taxi") && (Lokalt.les(this).optString("telefon").isEmpty() || Lokalt.les(this).optString("adresse").isEmpty())) continue; // vises først når den er satt opp
            else if (f.type.equals("soppel") && Lokalt.les(this).optString("adresse").isEmpty()) continue;
            else if (!f.type.equals("app") || getPackageManager().getLaunchIntentForPackage(f.pakke) != null) vis.add(f);

        int luft = dp(this, 32);
        LinearLayout rot = new LinearLayout(this);
        rot.setOrientation(LinearLayout.VERTICAL);
        rot.setPadding(luft, luft, luft, luft);

        LinearLayout topp = new LinearLayout(this);
        topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(o.tittel); t.setTextSize(46); t.setTextColor(PLOMME);
        t.setTypeface(skrift(this));
        t.setPadding(dp(this, 14), 0, luft, 0);
        // Fem sekunders trykk på overskriften åpner oppsettet. Vanskelig å gjøre ved et uhell.
        final Runnable apne = () -> startActivity(new Intent(this, OppsettActivity.class));
        t.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) hoved.postDelayed(apne, 5000);
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) hoved.removeCallbacks(apne);
            return true;
        });
        topp.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView tilbake = pille(this, o.hjemTekst, 32, R.drawable.hjem);
        tilbake.setOnClickListener(v -> hjem(this));
        if (RadioService.spiller()) { TextView s = stoppRadio(this, 32, () -> hoved.postDelayed(this::tegn, 200)); LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2); sp.rightMargin = dp(this, 20); topp.addView(s, sp); }
        topp.addView(tilbake);
        rot.addView(topp);

        boolean staende = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        int onsket = vis.size() > 9 || vis.size() == 8 || vis.size() == 7 ? o.kolonner + 1 : o.kolonner; // plass til fire i bredden når det er mange
        int kol = Math.max(1, Math.min(staende ? Math.min(vis.size() > 9 ? 3 : 2, onsket) : onsket, Math.max(1, vis.size())));
        int rader = (vis.size() + kol - 1) / kol;
        LinearLayout rutenett = new LinearLayout(this);
        rutenett.setOrientation(LinearLayout.VERTICAL);
        for (int r = 0; r < rader; r++) {
            LinearLayout rad = new LinearLayout(this);
            for (int k = 0; k < kol; k++) {
                int i = r * kol + k;
                View v = i < vis.size() ? flis(vis.get(i), rader <= 2) : new Space(this);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
                p.setMargins(dp(this, 12), dp(this, 12), dp(this, 12), dp(this, 12));
                rad.addView(v, p);
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1);
            rad.setMinimumHeight(dp(this, 150));
            rutenett.addView(rad, p);
        }
        if (vis.isEmpty()) {
            TextView tom = new TextView(this);
            tom.setText("Her er det ikke lagt inn noe ennå."); tom.setTextSize(28); tom.setTextColor(PLOMME); tom.setTypeface(skrift(this)); tom.setGravity(Gravity.CENTER);
            rutenett.addView(tom, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        ScrollView rull = new ScrollView(this);
        rull.setFillViewport(true); rull.setClipToPadding(false); rull.setClipChildren(false);
        rull.addView(rutenett, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1);
        rp.topMargin = dp(this, 12);
        rot.addView(rull, rp);
        TextView apent = new TextView(this); apent.setText("Familien kan se om nettbrettet er i bruk, og om du for eksempel ser på TV eller hører på radio. Ikke hva du ser på."); apent.setTextSize(19); apent.setTextColor(0xFF6E5560); apent.setGravity(Gravity.CENTER); apent.setPadding(0, dp(this, 12), 0, 0); rot.addView(apent);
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
    /** Ferdig sett eller lest: bildet blir grått og svakt, så det nye skiller seg tydelig ut. */
    static void ferdig(android.widget.ImageView i) { ColorMatrix m = new ColorMatrix(); m.setSaturation(0); i.setColorFilter(new ColorMatrixColorFilter(m)); i.setAlpha(.4f); }
    static TextView ferdigMerke(Context c, String s) {
        TextView t = pille(c, "✓ " + s, 28, 0); t.setMinHeight(0); t.setPadding(dp(c, 20), dp(c, 9), dp(c, 24), dp(c, 9)); t.setBackground(flate(c, 0xFF2F6B45, 28)); t.setClickable(false); t.setFocusable(false); return t;
    }
    static TextView stoppRadio(Context c, int storrelse, Runnable etter) {
        TextView s = pille(c, "Stopp radio", storrelse, 0); s.setBackground(flate(c, PLOMME, 20)); s.setPadding(dp(c, 30), 0, dp(c, 34), 0); s.setCompoundDrawablePadding(dp(c, 18));
        s.setCompoundDrawablesRelativeWithIntrinsicBounds(new Bolge(dp(c, 44), KORALL), null, null, null);
        s.setOnClickListener(v -> { RadioService.stopp(c); etter.run(); }); return s;
    }
    static final int PLOMME = 0xFF3C1F2D, KORALL = 0xFFFF6B57;
    static Typeface skrift(Context c) { return c.getResources().getFont(R.font.nunito); }
    /** Samme pille som GrandmaCall bruker, så alt ser ut som én skjerm. */
    static TextView pille(Context c, String tekst, int storrelse, int symbol) {
        TextView t = new TextView(c);
        t.setText(tekst); t.setTextSize(storrelse); t.setTextColor(Color.WHITE); t.setTypeface(skrift(c));
        t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false);
        t.setMinHeight(dp(c, 72)); t.setPadding(dp(c, 28), 0, dp(c, 34), 0);
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(symbol, 0, 0, 0); t.setCompoundDrawablePadding(dp(c, 14));
        t.setBackground(flate(c, KORALL, 20));
        t.setClickable(true); t.setFocusable(true);
        return t;
    }

    static Drawable kort(Context c) {
        GradientDrawable k = new GradientDrawable(); k.setColor(Color.WHITE); k.setCornerRadius(dp(c, 40));
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FF6B57), k, null);
    }
    View flis(Oppsett.Flis f, boolean stort) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(this, 12), dp(this, 10), dp(this, 12), dp(this, 10));
        v.setBackground(kort(this));
        v.setElevation(dp(this, 5)); v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060);
        if (!f.ikon.isEmpty()) {
            TextView i = new TextView(this);
            i.setText(f.ikon); i.setTextSize(stort ? 72 : 46); i.setTextColor(Color.WHITE); i.setGravity(Gravity.CENTER); i.setIncludeFontPadding(false);
            GradientDrawable sirkel = new GradientDrawable(); sirkel.setShape(GradientDrawable.OVAL); sirkel.setColor(f.farge);
            i.setBackground(sirkel);
            i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            int d = dp(this, stort ? 140 : 88);
            v.addView(i, new LinearLayout.LayoutParams(d, d));
        }
        TextView t = new TextView(this);
        t.setText(f.tekst); t.setTextSize(stort ? 40 : 30); t.setTextColor(PLOMME); t.setGravity(Gravity.CENTER); t.setTypeface(skrift(this));
        t.setPadding(0, dp(this, 12), 0, 0);
        v.addView(t);
        v.setContentDescription(f.tekst);
        v.setOnClickListener(x -> { if (SystemClock.elapsedRealtime() - sistApnet > 1500) { sistApnet = SystemClock.elapsedRealtime(); apne(f); } });
        return v;
    }

    void apne(Oppsett.Flis f) {
        try {
            if (f.type.equals("nett"))
                startActivity(new Intent(this, NettActivity.class).putExtra("adresse", f.adresse).putExtra("tekst", f.tekst));
            else if (f.type.equals("tv")) startActivity(new Intent(this, OversiktActivity.class));
            else if (f.type.equals("radio")) startActivity(RadioService.spiller() ? new Intent(this, LydActivity.class) : new Intent(this, TvActivity.class).putExtra("visning", "radio").putExtra("tittel", "Radio"));
            else if (f.pakke.equals("com.spotify.music") && !Oppsett.les(this).musikk.isEmpty()) startActivity(new Intent(this, TvActivity.class).putExtra("visning", "musikk").putExtra("tittel", f.tekst));
            else if (f.type.equals("vaer")) startActivity(new Intent(this, VaerActivity.class));
            else if (f.type.equals("idag")) startActivity(new Intent(this, VaerActivity.class));
            else if (f.type.equals("kalender")) startActivity(new Intent(this, KalenderActivity.class));
            else if (f.type.equals("sted")) startActivity(new Intent(this, StedActivity.class));
            else if (f.type.equals("apent")) startActivity(new Intent(this, ApentActivity.class));
            else if (f.type.equals("spill")) startActivity(new Intent(this, SpillActivity.class));
            else if (f.type.equals("soppel")) startActivity(new Intent(this, SoppelActivity.class));
            else if (f.type.equals("horoskop")) startActivity(new Intent(this, HoroskopActivity.class));
            else if (f.type.equals("video")) startActivity(new Intent(this, VideoActivity.class));
            else if (f.type.equals("spor")) startActivity(new Intent(this, SporActivity.class));
            else if (f.type.equals("taxi")) startActivity(new Intent(this, TaxiActivity.class));
            else if (f.type.equals("nyheter")) startActivity(new Intent(this, NyheterActivity.class));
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
