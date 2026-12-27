package no.willumsen.bestemormeny;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Fire saker om gangen, store knapper for å bla. Ingen rulling. */
public class NyheterActivity extends Skjerm {
    private static final int PER_SIDE = 4;
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newFixedThreadPool(4);
    private int side, runde; private boolean henter, framme, bytter, nede; private long sistRort;
    private List<Nyheter.Sak> saker = new ArrayList<>(), nye;
    private final Set<String> provd = ConcurrentHashMap.newKeySet();
    private Oppsett o; private FrameLayout midt; private View rutenett; private TextView forrige, neste, hvor;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Nyheter.klargjor(this); o = Oppsett.les(this);
        if (b != null) side = b.getInt("side");
        saker = Nyheter.fraLager(this); hent(); bygg(); gaaTil(side, false);
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("side", side); }
    // Lista er den samme når hun kommer tilbake fra en sak. Bare «Lest» og låste saker er endret.
    @Override protected void onResume() { super.onResume(); framme = true; KnappService.fremme(this, this); if (rutenett != null && !bytter) { saker.removeIf(s -> Nyheter.erLukket(this, s.lenke)); tegn(false); } provNye(); }
    @Override protected void onPause() { framme = false; KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); if (isFinishing()) { Leser.slipp(); new Thread(() -> { Leser.rydd(getApplicationContext()); Nyheter.ryddKort(getApplicationContext()); }).start(); } super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); bygg(); gaaTil(side, false); }
    @Override public boolean dispatchTouchEvent(MotionEvent e) { sistRort = SystemClock.uptimeMillis(); nede = e.getActionMasked() != MotionEvent.ACTION_UP && e.getActionMasked() != MotionEvent.ACTION_CANCEL; return super.dispatchTouchEvent(e); }

    private void hent() {
        boolean nyttOppsett = Nyheter.lagret(this) < new java.io.File(getFilesDir(), "oppsett.json").lastModified();
        if (!nyttOppsett && System.currentTimeMillis() - Nyheter.lagret(this) <= 10 * 60_000L) return;
        henter = true;
        new Thread(() -> {
            List<Nyheter.Sak> ny = Nyheter.hent(this, o.kilder, del -> hoved.post(() -> { if (!isDestroyed() && saker.isEmpty() && !del.isEmpty()) { saker = del; gaaTil(0, true); } }));
            hoved.post(() -> { if (isDestroyed()) return; henter = false; if (saker.isEmpty()) { saker = ny; gaaTil(0, true); } else { nye = ny; provNye(); } });
        }).start();
    }
    /** Ferske saker settes inn bare på første side, når bildene er klare og hun ikke er i ferd med å trykke. */
    private void provNye() {
        hoved.removeCallbacks(provIgjen); if (nye == null || side != 0 || !framme || bytter) return;
        List<Nyheter.Sak> l = nye; boolean like = l.size() >= PER_SIDE && saker.size() >= PER_SIDE;
        for (int i = 0; like && i < PER_SIDE; i++) like = l.get(i).lenke.equals(saker.get(i).lenke);
        if (like) { saker = l; nye = null; tegnBunn(); forbered(); return; }
        if (nede || SystemClock.uptimeMillis() - sistRort < 4000) { hoved.postDelayed(provIgjen, 1000); return; }
        klargjor(l, 0, () -> { if (nye != l || side != 0 || !framme || bytter) return; if (nede || SystemClock.uptimeMillis() - sistRort < 1500) { hoved.postDelayed(provIgjen, 1000); return; } saker = l; nye = null; tegnBunn(); tegn(true); });
    }
    private final Runnable provIgjen = this::provNye;

    private int sider() { return Math.max(1, (saker.size() + PER_SIDE - 1) / PER_SIDE); }
    /** Viser siden når bildene er klare, så alt kommer samtidig. Venter aldri mer enn litt under et sekund. */
    private void gaaTil(int n, boolean mykt) {
        if (n <= 0 && nye != null) { saker = nye; nye = null; }
        side = Math.max(0, Math.min(n, sider() - 1)); int r = ++runde; bytter = true; tegnBunn();
        Runnable vis = () -> { if (r != runde || !bytter || isDestroyed()) return; bytter = false; tegn(mykt); };
        klargjor(saker, side, vis);
        if (bytter && rutenett == null) hoved.postDelayed(() -> { if (r == runde && bytter && rutenett == null) { TextView t = tekst("Henter nyheter …", 34); t.setGravity(Gravity.CENTER); midt.addView(t, new FrameLayout.LayoutParams(-1, -1)); } }, 300);
        if (bytter) { hoved.postDelayed(vis, 800); if (rutenett != null) hoved.postDelayed(() -> { if (r == runde && bytter) rutenett.animate().alpha(.35f).setDuration(150); }, 150); }
    }
    private boolean klar(Nyheter.Sak s) { if (provd.contains(s.lenke)) return true; String u = Nyheter.kjentBilde(s); return u != null && (u.isEmpty() || Nyheter.iMinnet(u) != null) && (s.logo.isEmpty() || Nyheter.iMinnet(s.logo) != null); }
    private void klargjor(List<Nyheter.Sak> l, int n, Runnable ferdig) {
        List<Nyheter.Sak> mangler = new ArrayList<>(); for (int i = Math.max(0, n * PER_SIDE); i < Math.min(l.size(), (n + 1) * PER_SIDE); i++) if (!klar(l.get(i))) mangler.add(l.get(i));
        if (mangler.isEmpty()) { ferdig.run(); return; }
        int[] igjen = {mangler.size()};
        for (Nyheter.Sak s : mangler) bak.execute(() -> {
            try { if (!s.logo.isEmpty()) Nyheter.kortBilde(s.logo); String u = Nyheter.finnBilde(s); if (!u.isEmpty() && Nyheter.kortBilde(u) == null || Nyheter.kjentBilde(s) == null) provd.add(s.lenke); } catch (RuntimeException e) { provd.add(s.lenke); }
            hoved.post(() -> { if (--igjen[0] == 0) ferdig.run(); });
        });
    }
    /** Neste sider og sakene på dem gjøres klare i det stille. */
    private void forbered() {
        for (int i = side * PER_SIDE; i < Math.min(saker.size(), (side + 2) * PER_SIDE); i++) if (!saker.get(i).abonnement) Leser.hos(this).forbered(saker.get(i).lenke);
        klargjor(saker, side + 1, () -> { }); klargjor(saker, side + 2, () -> { }); if (side > 0) klargjor(saker, side - 1, () -> { });
    }

    /** Rammen står stille. Bare kortene i midten byttes. */
    private void bygg() {
        LinearLayout rot = new LinearLayout(this);
        rot.setOrientation(LinearLayout.VERTICAL); rot.setClipChildren(false);
        int luft = d(32); rot.setPadding(luft, luft, luft, d(20));
        LinearLayout topp = new LinearLayout(this);
        topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView navn = tekst("Nyheter", 46); navn.setPadding(d(14), 0, 0, 0);
        topp.addView(navn, new LinearLayout.LayoutParams(0, -2, 1));
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake);
        til.setOnClickListener(v -> finish());
        topp.addView(til);
        rot.addView(topp);
        midt = new FrameLayout(this); midt.setClipChildren(false); rutenett = null;
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, 0, 1); np.topMargin = d(10);
        rot.addView(midt, np);
        LinearLayout bunn = new LinearLayout(this);
        bunn.setGravity(Gravity.CENTER_VERTICAL); bunn.setPadding(d(12), d(8), d(12), 0);
        forrige = MenyActivity.pille(this, "Forrige", 30, R.drawable.tilbake); neste = MenyActivity.pille(this, "Neste", 30, 0);
        neste.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.fram, 0);
        neste.setPadding(d(34), 0, d(28), 0);
        forrige.setOnClickListener(v -> gaaTil(side - 1, true));
        neste.setOnClickListener(v -> gaaTil(side + 1, true));
        bunn.addView(forrige);
        hvor = tekst("", 26); hvor.setGravity(Gravity.CENTER);
        bunn.addView(hvor, new LinearLayout.LayoutParams(0, -2, 1));
        bunn.addView(neste);
        rot.addView(bunn);
        setContentView(rot);
        MenyActivity.rent(this);
    }
    private void tegnBunn() {
        forrige.setVisibility(side > 0 ? View.VISIBLE : View.INVISIBLE);
        neste.setVisibility(side < sider() - 1 ? View.VISIBLE : View.INVISIBLE);
        hvor.setText(saker.isEmpty() ? "" : "Side " + (side + 1) + " av " + sider());
    }
    private void tegn(boolean mykt) {
        side = Math.max(0, Math.min(side, sider() - 1)); tegnBunn();
        int kol = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT ? 1 : 2;
        LinearLayout nett = new LinearLayout(this);
        nett.setOrientation(LinearLayout.VERTICAL); nett.setClipChildren(false);
        if (saker.isEmpty()) {
            TextView t = tekst(henter ? "Henter nyheter …" : "Fikk ikke hentet nyheter akkurat nå. Prøv igjen litt senere.", 34);
            t.setGravity(Gravity.CENTER);
            nett.addView(t, new LinearLayout.LayoutParams(-1, 0, 1));
        } else for (int r = 0; r < PER_SIDE / kol; r++) {
            LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false);
            for (int k = 0; k < kol; k++) {
                int i = side * PER_SIDE + r * kol + k;
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
                p.setMargins(d(12), d(10), d(12), d(10));
                rad.addView(i < saker.size() ? kort(saker.get(i)) : new Space(this), p);
            }
            nett.addView(rad, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        View gammel = rutenett; rutenett = nett;
        for (int i = midt.getChildCount() - 1; i >= 0; i--) if (midt.getChildAt(i) != gammel) midt.removeViewAt(i);
        midt.addView(nett, new FrameLayout.LayoutParams(-1, -1));
        if (gammel != null) {
            gammel.animate().cancel();
            if (mykt) { nett.setAlpha(0); nett.animate().alpha(1).setDuration(180); gammel.animate().alpha(0).setStartDelay(0).setDuration(180).withEndAction(() -> midt.removeView(gammel)); } else midt.removeView(gammel);
        }
        if (!saker.isEmpty()) forbered();
    }

    private View kort(Nyheter.Sak s) {
        LinearLayout v = new LinearLayout(this);
        v.setBackground(MenyActivity.kort(this)); v.setElevation(d(5));
        v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060);
        v.setClipToOutline(true);
        String kjent = Nyheter.kjentBilde(s);
        if (kjent == null || !kjent.isEmpty()) {
            ImageView i = new ImageView(this);
            i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setBackgroundColor(0xFFF3E3D6);
            i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (Nyheter.lest(this, s.lenke)) MenyActivity.ferdig(i);
            v.addView(i, new LinearLayout.LayoutParams(0, -1, 2));
            Bitmap alt = kjent == null ? null : Nyheter.iMinnet(kjent);
            // Plassen til bildet står fast, så teksten aldri hopper. Kommer det ikke noe bilde, vises avisens merke der.
            if (alt != null) i.setImageBitmap(alt);
            else bak.execute(() -> { String u = Nyheter.finnBilde(s); Bitmap b = u.isEmpty() ? null : Nyheter.kortBilde(u), m = b != null || s.logo.isEmpty() ? null : Nyheter.kortBilde(s.logo); hoved.post(() -> { if (b == null && m == null) return; if (b == null) { i.setPadding(d(50), 0, d(50), 0); i.setScaleType(ImageView.ScaleType.FIT_CENTER); } i.setImageBitmap(b != null ? b : m); i.setImageAlpha(0); android.animation.ObjectAnimator.ofInt(i, "imageAlpha", 0, 255).setDuration(200).start(); }); });
        }
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(d(22), d(12), d(22), d(12));
        TextView t = tekst(s.tittel, 28); t.setMaxLines(5); t.setEllipsize(TextUtils.TruncateAt.END);
        t.setAutoSizeTextTypeUniformWithConfiguration(20, 30, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        h.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); t.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout bunn = new LinearLayout(this); bunn.setGravity(Gravity.CENTER_VERTICAL); bunn.setPadding(0, d(8), 0, 0);
        if (!s.logo.isEmpty()) {
            ImageView l = new ImageView(this); l.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(d(12)); g.setColor(0xFFF3E3D6); l.setBackground(g); l.setClipToOutline(true);
            l.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d(54), d(54)); lp.rightMargin = d(14); bunn.addView(l, lp);
            Bitmap alt = Nyheter.iMinnet(s.logo); if (alt != null) l.setImageBitmap(alt);
            else bak.execute(() -> { Bitmap b = Nyheter.kortBilde(s.logo); if (b != null) hoved.post(() -> l.setImageBitmap(b)); });
        }
        LinearLayout hvem = new LinearLayout(this); hvem.setOrientation(LinearLayout.VERTICAL);
        hvem.addView(tekst(s.kilde, 23));
        TextView k = tekst(Nyheter.naar(s.tid), 18); k.setTextColor(0xFF6E5560); hvem.addView(k);
        bunn.addView(hvem, new LinearLayout.LayoutParams(0, -2, 1));
        boolean lest = Nyheter.lest(this, s.lenke);
        if (lest) {
            t.setTextColor(0xFF7D6972); v.setElevation(0); v.setBackground(MenyActivity.flate(this, 0xFFF6EADF, 32));
        }
        h.addView(bunn);
        v.addView(h, new LinearLayout.LayoutParams(0, -1, 3));
        v.setContentDescription(s.tittel + ". " + s.kilde + (lest ? ". Lest" : ""));
        v.setOnClickListener(x -> { if (!bytter) startActivity(new Intent(this, NettActivity.class).putExtra("adresse", s.lenke).putExtra("tekst", s.kilde).putExtra("les", true).putExtra("abonnement", s.abonnement).putExtra("bilde", s.bilde).putExtra("tid", s.tid)); });
        if (!lest) return v;
        // Merket ligger oppå bildet, så det ikke stjeler plass fra teksten.
        FrameLayout ramme = new FrameLayout(this); ramme.setClipChildren(false);
        ramme.addView(v, new FrameLayout.LayoutParams(-1, -1));
        TextView m = MenyActivity.ferdigMerke(this, "Lest"); m.setElevation(d(8)); m.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START); mp.setMargins(d(20), d(20), 0, 0);
        ramme.addView(m, mp);
        return ramme;
    }
    private TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(MenyActivity.PLOMME); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
