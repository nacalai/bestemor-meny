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
    private int side; private boolean henter;
    private List<Nyheter.Sak> saker = new ArrayList<>();
    private Oppsett o;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        o = Oppsett.les(this);
        if (b != null) side = b.getInt("side");
        hent();
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("side", side); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); if (!saker.isEmpty()) { List<Nyheter.Sak> l = Nyheter.fraLager(this); if (!l.isEmpty()) saker = l; tegn(); } }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { bak.shutdownNow(); if (isFinishing()) { Leser.slipp(); new Thread(() -> Leser.rydd(getApplicationContext())).start(); } super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }

    private void hent() {
        saker = Nyheter.fraLager(this);
        boolean nyttOppsett = Nyheter.lagret(this) < new java.io.File(getFilesDir(), "oppsett.json").lastModified();
        if (nyttOppsett || System.currentTimeMillis() - Nyheter.lagret(this) > 10 * 60_000L) {
            henter = true;
            bak.execute(() -> {
                List<Nyheter.Sak> ny = Nyheter.hent(this, o.kilder, del -> hoved.post(() -> { if (!isDestroyed() && saker.isEmpty() && !del.isEmpty()) { saker = del; tegn(); } }));
                hoved.post(() -> { if (isDestroyed()) return; henter = false; if (side == 0 || saker.isEmpty()) saker = ny; tegn(); });
            });
        } else henter = false;
        tegn();
    }

    private void tegn() {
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

        int sider = Math.max(1, (saker.size() + PER_SIDE - 1) / PER_SIDE);
        side = Math.max(0, Math.min(side, sider - 1));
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
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, 0, 1); np.topMargin = d(10);
        rot.addView(nett, np);

        LinearLayout bunn = new LinearLayout(this);
        bunn.setGravity(Gravity.CENTER_VERTICAL); bunn.setPadding(d(12), d(8), d(12), 0);
        TextView forrige = MenyActivity.pille(this, "Forrige", 30, R.drawable.tilbake), neste = MenyActivity.pille(this, "Neste", 30, 0);
        neste.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.fram, 0);
        neste.setPadding(d(34), 0, d(28), 0);
        forrige.setOnClickListener(v -> { side--; tegn(); });
        neste.setOnClickListener(v -> { side++; tegn(); });
        forrige.setVisibility(side > 0 ? View.VISIBLE : View.INVISIBLE);
        neste.setVisibility(side < sider - 1 ? View.VISIBLE : View.INVISIBLE);
        bunn.addView(forrige);
        TextView hvor = tekst(saker.isEmpty() ? "" : "Side " + (side + 1) + " av " + sider, 26); hvor.setGravity(Gravity.CENTER);
        bunn.addView(hvor, new LinearLayout.LayoutParams(0, -2, 1));
        bunn.addView(neste);
        rot.addView(bunn);
        setContentView(rot);
        MenyActivity.rent(this);
        // Sakene hun ser nå, og de på neste side, gjøres klare så de åpner med en gang.
        for (int i = side * PER_SIDE; i < Math.min(saker.size(), (side + 2) * PER_SIDE); i++) if (!saker.get(i).abonnement) Leser.hos(this).forbered(saker.get(i).lenke);
    }

    private View kort(Nyheter.Sak s) {
        LinearLayout v = new LinearLayout(this);
        v.setBackground(MenyActivity.kort(this)); v.setElevation(d(5));
        v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060);
        v.setClipToOutline(true);
        if (!s.bilde.isEmpty() || !s.sjekketBilde) {
            ImageView i = new ImageView(this);
            i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setBackgroundColor(0xFFF3E3D6);
            i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (Nyheter.lest(this, s.lenke)) MenyActivity.ferdig(i);
            v.addView(i, new LinearLayout.LayoutParams(0, -1, 2));
            bak.execute(() -> { String u = Nyheter.finnBilde(s); Bitmap b = u.isEmpty() ? null : Nyheter.bilde(u); hoved.post(() -> { if (b != null) i.setImageBitmap(b); else i.setVisibility(View.GONE); }); });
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
            bak.execute(() -> { Bitmap b = Nyheter.bilde(s.logo); if (b != null) hoved.post(() -> l.setImageBitmap(b)); });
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
        v.setOnClickListener(x -> startActivity(new Intent(this, NettActivity.class).putExtra("adresse", s.lenke).putExtra("tekst", s.kilde).putExtra("les", true).putExtra("abonnement", s.abonnement).putExtra("bilde", s.bilde).putExtra("tid", s.tid)));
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
