package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Siden for én serie eller én film: stort bilde, kort om handlingen, én tydelig knapp og lignende programmer. */
public class KinoActivity extends Skjerm {
    static final int NATT = 0xFF24121C, ROSA = 0xFFFFB4A6, GLASS = 0x33FFFFFF;
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newFixedThreadPool(4);
    private Nrk.Program p; private boolean serie, feilet; private Nrk.Info info; private Nrk.Serie s; private List<Nrk.Program> lignende = new ArrayList<>();
    private FrameLayout rot, om; private LinearLayout tekster, nede; private ImageView bakgrunn; private String vist = "";

    static void apne(Context c, Nrk.Program p) { try { c.startActivity(new Intent(c, KinoActivity.class).putExtra("program", p.json().toString())); } catch (org.json.JSONException ignorert) { } }
    static void spill(Context c, Nrk.Program p) { try { c.startActivity(new Intent(c, SpillerActivity.class).putExtra("program", p.json().toString())); } catch (org.json.JSONException ignorert) { } }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { p = Nrk.Program.av(new org.json.JSONObject(getIntent().getStringExtra("program"))); } catch (org.json.JSONException | NullPointerException e) { finish(); return; }
        serie = !p.serie.isEmpty(); bygg(); hent();
    }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); if (p != null) tegn(); } // framdriften kan være endret
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); vist = ""; bygg(); tegn(); }
    @android.annotation.SuppressLint("GestureBackNavigation") @Override public void onBackPressed() { if (om != null) lukkOm(); else super.onBackPressed(); }

    private void hent() {
        bak.execute(() -> {
            Nrk.Info i = null; Nrk.Serie x = null;
            try { if (serie) { x = Nrk.serie(this, p.serie); i = x.info; } else i = Nrk.film(this, p.id); } catch (Exception e) { android.util.Log.w("Meny", "NRK svarte ikke: " + e.getMessage()); }
            final Nrk.Info inf = i; final Nrk.Serie ser = x; hoved.post(() -> { if (isDestroyed()) return; info = inf; s = ser; feilet = inf == null; tegn(); });
        });
        bak.execute(() -> { try { List<Nrk.Program> l = Nrk.lignende(this, serie ? p.serie : p.id); hoved.post(() -> { if (isDestroyed()) return; lignende = l; tegnNede(); }); } catch (Exception e) { android.util.Log.w("Meny", "Lignende: " + e.getMessage()); } });
    }

    private void bygg() {
        rot = new FrameLayout(this); om = null; rot.setBackgroundColor(NATT); bakgrunn = bakteppe(this, rot);
        visBilde(p.bilde);
        tekster = new LinearLayout(this); tekster.setOrientation(LinearLayout.VERTICAL); FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(d(760), -1); tp.setMargins(d(46), d(38), 0, d(262)); rot.addView(tekster, tp);
        nede = new LinearLayout(this); nede.setOrientation(LinearLayout.VERTICAL); FrameLayout.LayoutParams np = new FrameLayout.LayoutParams(-1, d(228), Gravity.BOTTOM); np.setMargins(d(46), 0, d(46), d(18)); rot.addView(nede, np);
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> finish()); FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END); q.setMargins(0, d(26), d(32), 0); rot.addView(til, q);
        setContentView(rot); getWindow().setNavigationBarColor(NATT); MenyActivity.rent(this); tegnNede();
    }
    /** Bildet til høyre går gradvis over i mørket til venstre og nederst, så teksten alltid er lett å lese. */
    static ImageView bakteppe(Context c, FrameLayout rot) {
        ImageView i = new ImageView(c); i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -1); p.setMargins(MenyActivity.dp(c, 300), 0, 0, MenyActivity.dp(c, 130)); rot.addView(i, p);
        View v = new View(c); GradientDrawable a = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, null), b = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, null);
        a.setColors(new int[]{NATT, NATT, 0xD924121C, 0x0024121C}, new float[]{0, .25f, .46f, .76f}); b.setColors(new int[]{NATT, NATT, 0x0024121C}, new float[]{0, .23f, .52f}); v.setBackground(new LayerDrawable(new Drawable[]{a, b})); rot.addView(v, new FrameLayout.LayoutParams(-1, -1)); return i;
    }
    private void visBilde(String u) {
        if (u.isEmpty() || u.equals(vist)) return; vist = u;
        bak.execute(() -> { Bitmap b = Nyheter.bilde(u, 900); hoved.post(() -> { if (isDestroyed() || b == null || !vist.equals(u)) return; boolean forst = bakgrunn.getDrawable() == null; Drawable ny = new BitmapDrawable(getResources(), b);
            if (forst) { bakgrunn.setImageDrawable(ny); bakgrunn.setAlpha(0f); bakgrunn.animate().alpha(1).setDuration(350); } else bakgrunn.setImageDrawable(ny); }); });
    }

    private void tegn() {
        if (tekster == null) return; tekster.removeAllViews(); if (info != null && !info.bakgrunn.isEmpty()) visBilde(info.bakgrunn);
        String navn = info != null && !info.tittel.isEmpty() ? info.tittel : p.navn.isEmpty() ? p.tittel : p.navn;
        Nrk.Program n = null; int sp = -1; if (s != null && !s.episoder.isEmpty()) { sp = Nrk.nesteAv(this, s); n = s.episoder.get(Math.max(0, sp < 0 ? s.forsteSiste : sp)); }
        TextView t = tekst(navn, 62); t.setIncludeFontPadding(false); t.setMaxLines(2); t.setEllipsize(TextUtils.TruncateAt.END); t.setLineSpacing(0, .95f); boolean lang = navn.length() > 20; if (lang) t.setTextSize(navn.length() > 44 ? 42 : 50); LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2); tp.rightMargin = d(20); tekster.addView(t, tp);
        List<String> m = new ArrayList<>(); if (info != null) { if (!info.sjanger.isEmpty()) m.add(info.sjanger);
            if (serie && n != null) { if (n.sesong > 0 && s.sesonger().size() > 0) m.add("Sesong " + n.sesong); int a = 0; for (Nrk.Program x : s.episoder) if (x.sesong == n.sesong) a++; m.add(a == 1 ? "1 episode" : a + " episoder"); }
            else m.addAll(info.fakta); }
        TextView k = tekst(String.join("  ·  ", m), 27); k.setTextColor(0xFFF3D9CC); k.setPadding(0, d(10), 0, 0); k.setMaxLines(1); k.setEllipsize(TextUtils.TruncateAt.END); tekster.addView(k);
        // Knappene står alltid på samme sted. Beskrivelsen tar plassen som er igjen, og krymper heller enn å bli kuttet.
        TextView o = tekst(info == null ? (feilet ? "Fikk ikke kontakt med NRK akkurat nå. Prøv igjen litt senere." : "") : info.om, 30); o.setGravity(Gravity.CENTER_VERTICAL); o.setMaxLines(6); o.setEllipsize(TextUtils.TruncateAt.END); o.setAutoSizeTextTypeUniformWithConfiguration(20, 30, 1, android.util.TypedValue.COMPLEX_UNIT_SP); LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(d(690), 0, 1); op.topMargin = d(6); tekster.addView(o, op);
        if (info == null) return;

        Nrk.Program mal = serie ? n : p, sett = mal == null ? null : Nrk.sett(this, mal.id); boolean startet = sett != null && !sett.ferdig && sett.sett > 30 && sett.sek > 0, ferdig = sett != null && sett.ferdig; String igjen = startet ? Nrk.minutter(Math.max(0, sett.sek - sett.sett)) + " igjen" : "";
        String linje = serie ? (n == null ? "" : n.tittel + (startet ? "  ·  " + igjen : "")) : startet ? igjen : info.til.isEmpty() ? "" : "Kan ses til " + info.til;
        TextView l = tekst(linje, 27); l.setTextColor(ROSA); l.setMaxLines(1); l.setEllipsize(TextUtils.TruncateAt.END); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d(690), -2); tekster.addView(l, lp);
        if (startet) { LinearLayout f = framdrift(this, sett.sett, sett.sek, GLASS); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(d(420), d(12)); q.topMargin = d(8); tekster.addView(f, q); }
        LinearLayout r = new LinearLayout(this); LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, d(92)); rp.topMargin = d(16); tekster.addView(r, rp);
        if (mal == null || !serie && !info.tilgjengelig) { TextView x = tekst("Kan ikke ses akkurat nå", 30); x.setGravity(Gravity.CENTER_VERTICAL); r.addView(x, new LinearLayout.LayoutParams(-2, -1)); return; }
        String sier = startet ? "Fortsett der du slapp" : ferdig ? (serie ? "Se episoden igjen" : "Se filmen igjen") : !serie ? (p.sek > 0 && p.sek < 3600 ? "Se programmet" : "Se nå") : sp > 0 ? "Se neste episode" : s.nyestForst ? "Se nyeste episode" : s.forsteSiste == 0 ? "Se første episode" : "Se nå";
        if (mal.navn.isEmpty() && serie) mal.navn = navn; if (mal.bilde.isEmpty()) mal.bilde = p.bilde;
        LinearLayout a = knapp(this, sier, R.drawable.spill, MenyActivity.KORALL); a.setOnClickListener(v -> spill(this, mal)); r.addView(a, new LinearLayout.LayoutParams(-2, -1));
        LinearLayout b = null; if (serie && s.episoder.size() > 1) { b = knapp(this, "Episoder", R.drawable.rutenett, GLASS); b.setOnClickListener(v -> startActivity(new Intent(this, EpisoderActivity.class).putExtra("serie", p.serie).putExtra("tittel", navn))); }
        else if (!serie && !info.medvirkende.isEmpty()) { b = knapp(this, "Mer om", R.drawable.merke, GLASS); b.setOnClickListener(v -> visOm(navn)); }
        if (b != null) { LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-2, -1); q.leftMargin = d(18); r.addView(b, q); }
    }
    private void tegnNede() {
        nede.removeAllViews(); if (lignende.isEmpty()) return; TextView t = tekst("Mer som dette", 30); t.setIncludeFontPadding(false); nede.addView(t, new LinearLayout.LayoutParams(-1, d(44)));
        LinearLayout r = new LinearLayout(this);
        for (int i = 0; i < 4; i++) {
            LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, -1, 1); q.rightMargin = i < 3 ? d(22) : 0; if (i >= lignende.size()) { r.addView(new Space(this), q); continue; }
            Nrk.Program x = lignende.get(i); LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); ImageView b = new ImageView(this); b.setScaleType(ImageView.ScaleType.CENTER_CROP); b.setBackground(MenyActivity.flate(this, GLASS, 24)); b.setClipToOutline(true); b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); last(b, x.bilde); v.addView(b, new LinearLayout.LayoutParams(-1, 0, 1));
            TextView n = tekst(x.tittel, 26); n.setMaxLines(1); n.setEllipsize(TextUtils.TruncateAt.END); n.setIncludeFontPadding(false); n.setGravity(Gravity.CENTER_VERTICAL); n.setPadding(d(4), 0, 0, 0); v.addView(n, new LinearLayout.LayoutParams(-1, d(46))); v.setContentDescription(x.tittel); v.setOnClickListener(z -> apne(this, x)); r.addView(v, q);
        }
        nede.addView(r, new LinearLayout.LayoutParams(-1, 0, 1));
        if (nede.getAlpha() == 1 && nede.getTag() == null) { nede.setTag(1); nede.setAlpha(0f); nede.animate().alpha(1).setDuration(250); }
    }
    private void last(ImageView i, String u) { Bitmap alt = Nyheter.stortIMinnet(u); if (alt != null) i.setImageBitmap(alt); else if (!u.isEmpty()) bak.execute(() -> { Bitmap b = Nyheter.bilde(u); if (b != null) hoved.post(() -> i.setImageBitmap(b)); }); }

    /** Hvem som har laget filmen og hvem som er med. */
    private void visOm(String navn) {
        om = new FrameLayout(this); om.setBackgroundColor(0xF724121C); om.setClickable(true); LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setPadding(d(46), d(38), d(46), d(30));
        TextView t = tekst(navn, 46); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); t.setPadding(0, 0, d(260), d(10)); v.addView(t);
        for (String[] m : info.medvirkende) { if (v.getChildCount() > 8) break; TextView r = tekst(m[0], 25), n = tekst(m[1], 30); r.setTextColor(ROSA); r.setPadding(0, d(14), 0, 0); n.setMaxLines(4); n.setEllipsize(TextUtils.TruncateAt.END); v.addView(r); v.addView(n); }
        om.addView(v, new FrameLayout.LayoutParams(-1, -1)); TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(x -> lukkOm()); FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END); q.setMargins(0, d(26), d(32), 0); om.addView(til, q);
        rot.addView(om, new FrameLayout.LayoutParams(-1, -1)); om.setAlpha(0f); om.animate().alpha(1).setDuration(180);
    }
    private void lukkOm() { rot.removeView(om); om = null; }

    static LinearLayout framdrift(Context c, long sett, long sek, int bunn) { LinearLayout s = new LinearLayout(c); s.setBackground(MenyActivity.flate(c, bunn, 6)); s.setClipToOutline(true); View f = new View(c); f.setBackgroundColor(MenyActivity.KORALL); s.addView(f, new LinearLayout.LayoutParams(0, -1, Math.max(sett, sek / 40f))); s.addView(new Space(c), new LinearLayout.LayoutParams(0, -1, Math.max(0, sek - sett))); return s; }
    static LinearLayout knapp(Context c, String s, int symbol, int farge) {
        LinearLayout k = new LinearLayout(c); k.setGravity(Gravity.CENTER); k.setPadding(MenyActivity.dp(c, 32), 0, MenyActivity.dp(c, 38), 0); k.setBackground(MenyActivity.flate(c, farge, 46)); k.setMinimumHeight(MenyActivity.dp(c, 92));
        if (symbol != 0) { ImageView i = new ImageView(c); i.setImageResource(symbol); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); k.addView(i, new LinearLayout.LayoutParams(MenyActivity.dp(c, 36), MenyActivity.dp(c, 36))); }
        TextView t = new TextView(c); t.setText(s); t.setTextSize(35); t.setTextColor(Color.WHITE); t.setTypeface(MenyActivity.skrift(c)); t.setMaxLines(1); t.setPadding(symbol == 0 ? 0 : MenyActivity.dp(c, 16), 0, 0, 0); k.addView(t); return k;
    }
    private TextView tekst(String x, int st) { TextView t = new TextView(this); t.setText(x); t.setTextSize(st); t.setTextColor(Color.WHITE); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
