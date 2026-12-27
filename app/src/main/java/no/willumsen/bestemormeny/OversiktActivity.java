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

/** Serier, filmer og andre temaer: ett forslag øverst, og NRKs egne hyller under. «Se alle» viser én hylle i sin helhet. */
public class OversiktActivity extends Skjerm {
    private static final int NATT = KinoActivity.NATT, GLASS = KinoActivity.GLASS, I_RAD = 4;
    private static final class Forslag { Nrk.Program p; String fordi; Nrk.Info info; Nrk.Program spill; }
    private final Handler hoved = new Handler(Looper.getMainLooper()); private final ExecutorService bak = Executors.newFixedThreadPool(5);
    private String[] temaer, navn; private int valgt, side, nr, runde; private String hylle; private boolean feilet;
    private LinkedHashMap<String, List<Nrk.Program>> hyller = new LinkedHashMap<>(); private List<Forslag> forslag = new ArrayList<>();
    private FrameLayout rot, teppe; private LinearLayout flate; private ImageView bakgrunn; private String vistBilde = "";

    /** Ett eller to temaer. To gir hver sin knapp øverst. */
    static void apne(Context c, String temaer, String navn, int valgt) { c.startActivity(new Intent(c, OversiktActivity.class).putExtra("temaer", temaer).putExtra("navn", navn).putExtra("valgt", valgt)); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); String t = getIntent().getStringExtra("temaer"), n = getIntent().getStringExtra("navn"); if (t == null || n == null) { finish(); return; }
        temaer = t.split("\\|"); navn = n.split("\\|"); valgt = getIntent().getIntExtra("valgt", 0); hylle = getIntent().getStringExtra("hylle"); if (b != null) { valgt = b.getInt("valgt"); side = b.getInt("side"); nr = b.getInt("nr"); }
        bygg(); hent();
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("valgt", valgt); b.putInt("side", side); b.putInt("nr", nr); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); vistBilde = ""; bygg(); tegn(); }

    private void hent() {
        int r = ++runde; String tema = temaer[valgt]; feilet = false;
        bak.execute(() -> {
            LinkedHashMap<String, List<Nrk.Program>> h = null; try { h = Nrk.hyller(this, tema); if (h.isEmpty()) { List<Nrk.Program> l = Nrk.side(this, tema); if (!l.isEmpty()) h.put(navn[valgt], l); } } catch (Exception e) { android.util.Log.w("Meny", "NRK svarte ikke: " + e.getMessage()); }
            final LinkedHashMap<String, List<Nrk.Program>> ferdig = h; hoved.post(() -> { if (isDestroyed() || r != runde) return; feilet = ferdig == null || ferdig.isEmpty(); hyller = ferdig == null ? new LinkedHashMap<>() : ferdig; tegn(); });
            if (h == null || h.isEmpty() || hylle != null) return; List<Forslag> f = finnForslag(h); hoved.post(() -> { if (isDestroyed() || r != runde) return; forslag = f; if (side == 0) tegn(); });
        });
        hoved.postDelayed(() -> { if (r == runde && hyller.isEmpty()) tegn(); }, 400);
    }
    private static String nokkel(Nrk.Program p) { return p.serie.isEmpty() ? p.id : "serie:" + p.serie; }
    /**
     * Forslagene bygger på det hun nylig har sett her på nettbrettet, og NRKs egen liste over hva som ligner. Bare programmer som finnes i dette temaet er med,
     * og aldri noe hun alt har begynt på. Har hun ikke sett noe, brukes det NRK selv løfter fram.
     */
    private List<Forslag> finnForslag(Map<String, List<Nrk.Program>> h) {
        Map<String, Nrk.Program> her = new LinkedHashMap<>(); for (List<Nrk.Program> l : h.values()) for (Nrk.Program p : l) her.putIfAbsent(nokkel(p), p);
        List<Nrk.Program> sett = Nrk.sist(this); Set<String> brukt = new HashSet<>(); for (Nrk.Program p : sett) brukt.add(nokkel(p)); List<List<Forslag>> grupper = new ArrayList<>(); Set<String> kilder = new HashSet<>();
        for (Nrk.Program p : sett) {
            if (grupper.size() >= 3) break; if (!kilder.add(nokkel(p))) continue; List<Forslag> g = new ArrayList<>();
            try { if (!p.serie.isEmpty() && p.navn.isEmpty()) p.navn = Nrk.serie(this, p.serie).tittel; for (Nrk.Program x : Nrk.lignende(this, p.serie.isEmpty() ? p.id : p.serie)) if (her.containsKey(nokkel(x)) && brukt.add(nokkel(x))) { Forslag f = new Forslag(); f.p = x; f.fordi = "Fordi du så " + (p.serie.isEmpty() ? p.tittel : p.navn); g.add(f); if (g.size() == 4) break; } } catch (Exception ignorert) { }
            if (!g.isEmpty()) grupper.add(g);
        }
        List<Forslag> r = new ArrayList<>(); for (int i = 0; i < 4; i++) for (List<Forslag> g : grupper) if (i < g.size()) r.add(g.get(i));
        for (Map.Entry<String, List<Nrk.Program>> e : h.entrySet()) { if (r.size() >= 10) break; int n = 0; for (Nrk.Program p : e.getValue()) if (n < 2 && r.size() < 10 && brukt.add(nokkel(p))) { Forslag f = new Forslag(); f.p = p; f.fordi = e.getKey().toLowerCase(Locale.ROOT).startsWith("mest sett") ? "Mange ser på denne" : "Anbefalt av NRK"; r.add(f); n++; } }
        return r;
    }

    private void bygg() {
        rot = new FrameLayout(this); rot.setBackgroundColor(NATT); teppe = new FrameLayout(this); rot.addView(teppe, new FrameLayout.LayoutParams(-1, -1));
        bakgrunn = new ImageView(this); bakgrunn.setScaleType(ImageView.ScaleType.CENTER_CROP); bakgrunn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -1); p.setMargins(d(400), 0, 0, d(310)); teppe.addView(bakgrunn, p);
        View v = new View(this); GradientDrawable a = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, null), b = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, null), c = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, null);
        a.setColors(new int[]{NATT, NATT, 0xC024121C, 0x0024121C}, new float[]{0, .33f, .52f, .80f}); b.setColors(new int[]{NATT, NATT, 0x0024121C}, new float[]{0, .40f, .60f}); c.setColors(new int[]{0xB024121C, 0x0024121C}, new float[]{0, .22f}); v.setBackground(new LayerDrawable(new Drawable[]{a, b, c})); teppe.addView(v, new FrameLayout.LayoutParams(-1, -1)); teppe.setAlpha(0f);
        LinearLayout ytre = kol(); ytre.setPadding(d(36), d(24), d(36), d(20)); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); hode(topp); ytre.addView(topp, new LinearLayout.LayoutParams(-1, d(86)));
        flate = kol(); ytre.addView(flate, new LinearLayout.LayoutParams(-1, 0, 1)); rot.addView(ytre, new FrameLayout.LayoutParams(-1, -1)); setContentView(rot); MenyActivity.rent(this);
    }
    private void hode(LinearLayout topp) {
        if (hylle != null || temaer.length < 2) { TextView t = tekst(hylle != null ? hylle : navn[0], 46); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); topp.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); }
        else {
            for (int i = 0; i < temaer.length; i++) { int n = i; boolean paa = i == valgt; int symbol = temaer[i].equals("film") ? R.drawable.film : temaer[i].equals("drama-serier") ? R.drawable.serie : 0;
                LinearLayout k = new LinearLayout(this); k.setGravity(Gravity.CENTER); k.setPadding(d(30), 0, d(36), 0); GradientDrawable g = new GradientDrawable(); g.setCornerRadius(d(43)); g.setColor(paa ? Color.WHITE : 0xFF5C3A4A); if (!paa) g.setStroke(d(3), 0xFFE9CFC4); k.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44FFFFFF), g, null)); k.setElevation(d(6));
                if (symbol != 0) { ImageView s = new ImageView(this); s.setImageResource(symbol); s.setImageTintList(android.content.res.ColorStateList.valueOf(paa ? MenyActivity.PLOMME : Color.WHITE)); s.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(d(42), d(42)); q.rightMargin = d(16); k.addView(s, q); }
                TextView t = tekst(navn[i], 36); t.setTextColor(paa ? MenyActivity.PLOMME : Color.WHITE); t.setIncludeFontPadding(false); k.addView(t); k.setSelected(paa); k.setContentDescription(navn[i] + (paa ? ", valgt" : ""));
                k.setOnClickListener(v -> { if (n == valgt) { if (side != 0) { side = 0; tegn(); } return; } valgt = n; side = nr = 0; hyller = new LinkedHashMap<>(); forslag = new ArrayList<>(); hoved.post(() -> { vistBilde = ""; bygg(); hent(); }); });
                LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-2, -1); q.rightMargin = d(20); topp.addView(k, q); }
            topp.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1));
        }
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til);
    }

    private void tegn() {
        flate.removeAllViews(); boolean topp = hylle == null && side == 0; teppe.animate().alpha(topp && !forslag.isEmpty() ? 1 : 0).setDuration(200);
        if (hyller.isEmpty()) { TextView t = tekst(feilet ? "Fikk ikke kontakt med NRK akkurat nå. Prøv igjen litt senere." : "Henter program …", 34); t.setGravity(Gravity.CENTER); flate.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); return; }
        List<String> n = new ArrayList<>(hyller.keySet());
        if (hylle != null) { alle(hyller.containsKey(hylle) ? hyller.get(hylle) : hyller.get(n.get(0))); return; }
        int sider = 1 + n.size() / 2; side = Math.max(0, Math.min(side, sider - 1)); int fra = side == 0 ? 0 : 2 * side - 1;
        if (topp) flate.addView(forslaget(), new LinearLayout.LayoutParams(-1, 0, 1.28f));
        if (!topp) flate.addView(new Space(this), new LinearLayout.LayoutParams(1, d(16)));
        for (int i = fra; i < fra + (topp ? 1 : 2); i++) flate.addView(i < n.size() ? hylle(n.get(i), hyller.get(n.get(i))) : new Space(this), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, d(72)); rp.topMargin = d(8);
        if (side > 0) r.addView(pil("Opp", R.drawable.opp, () -> { side--; bytt(-1); }), new LinearLayout.LayoutParams(-2, -1)); if (side < sider - 1) { LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-2, -1); q.leftMargin = side > 0 ? d(20) : 0; r.addView(pil(side == 0 ? "Vis flere hyller" : "Flere", R.drawable.ned, () -> { side++; bytt(1); }), q); }
        flate.addView(r, rp);
    }
    private void bytt(int vei) { hoved.post(() -> { tegn(); flate.setAlpha(0f); flate.setTranslationY(vei * d(50)); flate.animate().alpha(1).translationY(0).setDuration(220); }); }
    private View pil(String s, int symbol, Runnable r) { TextView t = MenyActivity.pille(this, s, 30, 0); t.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, symbol, 0); t.setPadding(d(36), 0, d(30), 0); t.setBackground(MenyActivity.flate(this, 0xFF5C3A4A, 36)); t.setOnClickListener(v -> r.run()); return t; }

    private View forslaget() {
        LinearLayout v = kol(); if (forslag.isEmpty()) return v; nr = Math.floorMod(nr, forslag.size()); Forslag f = forslag.get(nr); String bilde = f.info != null && !f.info.bakgrunn.isEmpty() ? f.info.bakgrunn : f.p.bilde; visBilde(bilde);
        TextView o = tekst(f.fordi, 27), t = tekst(f.p.tittel, 54), om = tekst(f.info == null ? "" : f.info.om, 27); o.setTextColor(KinoActivity.ROSA); o.setPadding(0, d(14), 0, 0); o.setMaxLines(1); o.setEllipsize(TextUtils.TruncateAt.END); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER_VERTICAL); t.setAutoSizeTextTypeUniformWithConfiguration(34, 54, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        om.setMaxLines(4); om.setEllipsize(TextUtils.TruncateAt.END); om.setAutoSizeTextTypeUniformWithConfiguration(19, 27, 1, android.util.TypedValue.COMPLEX_UNIT_SP); v.addView(o); v.addView(t, new LinearLayout.LayoutParams(d(760), d(68))); LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(d(660), 0, 1); op.topMargin = d(4); v.addView(om, op);
        LinearLayout r = new LinearLayout(this); LinearLayout ja = KinoActivity.knapp(this, "Se nå", R.drawable.spill, MenyActivity.KORALL), ny = KinoActivity.knapp(this, "Et annet forslag", 0, 0xFF5C3A4A); ja.setMinimumHeight(0); ny.setMinimumHeight(0);
        ja.setOnClickListener(x -> { if (f.spill != null) KinoActivity.spill(this, f.spill); else KinoActivity.apne(this, f.p); }); ny.setOnClickListener(x -> { nr++; hoved.post(this::tegn); });
        r.addView(ja, new LinearLayout.LayoutParams(-2, -1)); if (forslag.size() > 1) { LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-2, -1); q.leftMargin = d(18); r.addView(ny, q); } LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, d(82)); rp.topMargin = d(8); rp.bottomMargin = d(18); v.addView(r, rp);
        v.setOnClickListener(x -> KinoActivity.apne(this, f.p)); v.setContentDescription(f.fordi + ". " + f.p.tittel); finnInfo(f); if (forslag.size() > 1) finnInfo(forslag.get((nr + 1) % forslag.size())); return v;
    }
    /** Beskrivelsen og det rene bildet. Neste forslag gjøres klart på forhånd. */
    private void finnInfo(Forslag f) {
        if (f.info != null) return; int r = runde;
        bak.execute(() -> { if (f.info != null) return; try {
            Nrk.Info i; Nrk.Program s = null; if (f.p.serie.isEmpty()) { i = Nrk.film(this, f.p.id); if (i.tilgjengelig) s = f.p; } else { Nrk.Serie x = Nrk.serie(this, f.p.serie); i = x.info; if (!x.episoder.isEmpty()) { int n = Nrk.nesteAv(this, x); s = x.episoder.get(Math.max(0, n < 0 ? x.forsteSiste : n)); s.navn = x.tittel; } }
            if (!i.bakgrunn.isEmpty()) Nyheter.bilde(i.bakgrunn, 900); final Nrk.Info inf = i; final Nrk.Program sp = s; hoved.post(() -> { if (isDestroyed()) return; f.info = inf; f.spill = sp; if (!inf.tittel.isEmpty()) f.p.tittel = inf.tittel; if (r == runde && side == 0 && hylle == null && !forslag.isEmpty() && forslag.get(Math.floorMod(nr, forslag.size())) == f) tegn(); });
        } catch (Exception e) { android.util.Log.w("Meny", "Forslag: " + e.getMessage()); } });
    }
    private void visBilde(String u) {
        if (u.isEmpty() || u.equals(vistBilde)) return; vistBilde = u;
        bak.execute(() -> { Bitmap b = Nyheter.bilde(u, 900); hoved.post(() -> { if (isDestroyed() || b == null || !vistBilde.equals(u)) return; Drawable for_ = bakgrunn.getDrawable(), ny = new BitmapDrawable(getResources(), b); if (for_ instanceof TransitionDrawable) for_ = ((TransitionDrawable) for_).getDrawable(1); if (for_ == null) { bakgrunn.setImageDrawable(ny); bakgrunn.setAlpha(0f); bakgrunn.animate().alpha(1).setDuration(300); } else { TransitionDrawable t = new TransitionDrawable(new Drawable[]{for_, ny}); t.setCrossFadeEnabled(true); bakgrunn.setImageDrawable(t); t.startTransition(300); } }); });
    }

    private View hylle(String s, List<Nrk.Program> l) {
        LinearLayout v = kol(); TextView t = tekst(s, 34); t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER_VERTICAL); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); t.setPadding(d(4), 0, 0, 0); v.addView(t, new LinearLayout.LayoutParams(-1, d(50)));
        LinearLayout r = new LinearLayout(this); boolean flere = l.size() > I_RAD; for (int i = 0; i < I_RAD; i++) { LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, -1, 1); q.rightMargin = i < I_RAD - 1 || flere ? d(20) : 0; r.addView(i < l.size() ? kort(l.get(i)) : new Space(this), q); }
        if (flere) { LinearLayout a = kol(), y = kol(); a.setGravity(Gravity.CENTER); a.setBackground(MenyActivity.flate(this, 0xFF5C3A4A, 24)); TextView x = tekst("Se alle\n" + l.size(), 27); x.setGravity(Gravity.CENTER); a.addView(x); ImageView i = new ImageView(this); i.setImageResource(R.drawable.fram); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); a.addView(i, new LinearLayout.LayoutParams(-2, -2)); a.setContentDescription("Se alle " + l.size() + " i " + s);
            a.setOnClickListener(z -> startActivity(new Intent(this, OversiktActivity.class).putExtra("temaer", temaer[valgt]).putExtra("navn", navn[valgt]).putExtra("hylle", s))); y.addView(a, new LinearLayout.LayoutParams(-1, 0, 1)); y.addView(new Space(this), new LinearLayout.LayoutParams(1, d(46))); r.addView(y, new LinearLayout.LayoutParams(d(132), -1)); }
        v.addView(r, new LinearLayout.LayoutParams(-1, 0, 1)); return v;
    }
    private View kort(Nrk.Program p) {
        LinearLayout v = kol(); ImageView b = new ImageView(this); b.setScaleType(ImageView.ScaleType.CENTER_CROP); b.setBackground(MenyActivity.flate(this, GLASS, 24)); b.setClipToOutline(true); b.setClickable(false); b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Bitmap alt = Nyheter.stortIMinnet(p.bilde); if (alt != null) b.setImageBitmap(alt); else if (!p.bilde.isEmpty()) bak.execute(() -> { Bitmap x = Nyheter.bilde(p.bilde); if (x != null) hoved.post(() -> { b.setImageBitmap(x); b.setImageAlpha(0); android.animation.ObjectAnimator.ofInt(b, "imageAlpha", 0, 255).setDuration(180).start(); }); });
        v.addView(b, new LinearLayout.LayoutParams(-1, 0, 1)); TextView t = tekst(p.tittel, 26); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER_VERTICAL); t.setPadding(d(4), 0, 0, 0); v.addView(t, new LinearLayout.LayoutParams(-1, d(46))); v.setContentDescription(p.tittel); v.setOnClickListener(x -> KinoActivity.apne(this, p)); return v;
    }
    /** Hele hylla, tolv om gangen. */
    private void alle(List<Nrk.Program> l) {
        int per = 12, sider = Math.max(1, (l.size() + per - 1) / per); side = Math.max(0, Math.min(side, sider - 1)); int rader = l.size() <= 8 ? 2 : 3;
        for (int r = 0; r < rader; r++) { LinearLayout x = new LinearLayout(this); for (int i = 0; i < I_RAD; i++) { int n = side * per + r * I_RAD + i; LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, -1, 1); q.rightMargin = i < I_RAD - 1 ? d(20) : 0; x.addView(n < l.size() ? kort(l.get(n)) : new Space(this), q); } LinearLayout.LayoutParams xp = new LinearLayout.LayoutParams(-1, 0, 1); xp.topMargin = d(8); flate.addView(x, xp); }
        if (sider < 2) return; FrameLayout b = new FrameLayout(this); if (side > 0) b.addView(blaknapp("Forrige", R.drawable.tilbake, true, -1), new FrameLayout.LayoutParams(-2, d(72), Gravity.START)); if (side < sider - 1) b.addView(blaknapp("Neste", R.drawable.fram, false, 1), new FrameLayout.LayoutParams(-2, d(72), Gravity.END)); b.addView(tekst("Side " + (side + 1) + " av " + sider, 26), new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); flate.addView(b, new LinearLayout.LayoutParams(-1, d(72)));
    }
    private View blaknapp(String s, int symbol, boolean foran, int vei) { TextView t = MenyActivity.pille(this, s, 30, 0); t.setCompoundDrawablesRelativeWithIntrinsicBounds(foran ? symbol : 0, 0, foran ? 0 : symbol, 0); t.setPadding(d(30), 0, d(30), 0); t.setBackground(MenyActivity.flate(this, 0xFF5C3A4A, 36)); t.setOnClickListener(v -> { side += vei; hoved.post(this::tegn); }); return t; }

    private LinearLayout kol() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v; }
    private TextView tekst(String x, int st) { TextView t = new TextView(this); t.setText(x); t.setTextSize(st); t.setTextColor(Color.WHITE); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
