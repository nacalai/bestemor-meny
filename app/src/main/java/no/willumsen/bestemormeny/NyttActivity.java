package no.willumsen.bestemormeny;

import android.animation.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Når noe stort er nytt, tar det hele skjermen neste gang hun kommer til hjemskjermen. Hun får se én ting om gangen, og prøver den selv på en øvingsskjerm.
 * Ingenting her ringer, spiller av eller endrer noe. Hos bestemor vises det først når familien har godkjent teksten («klar» i oppsettet).
 */
public class NyttActivity extends Side {
    static final String ID = "forsiden-1"; private static final int ANTALL = 3;
    private static final String[] TITTEL = {"Fortsett der du slapp", "Ring familien", "Se flere programmer"};
    private static final String[] TEKST = {"Det store bildet viser det du så på sist.\n\nTrykk på det, så får du se.", "Ansiktene ligger bak den oransje knappen.\n\nTrykk på den. Vi bare øver, så ingen blir ringt.", "Når du ser en hvit pil, finnes det mer å velge i.\n\nTrykk på pilen."};
    private static final String[] BRA = {"Akkurat sånn!", "Akkurat sånn!", "Så enkelt er det!"};
    private static final String[] ETTER = {"Da fortsetter programmet der du slapp.\n\nHar du sett det ferdig, får du det neste.", "Nå kommer ansiktene fram.\n\nSå trykker du på den du vil snakke med.", "Du kan også dra bildene med fingeren."};

    private static SharedPreferences lager(Context c) { return c.getSharedPreferences("nytt", MODE_PRIVATE); }
    /** Er det noe hun ikke har sett? Høyst tre ganger, og ikke mer den dagen hun sier «Ikke nå». */
    static boolean skal(Context c) { SharedPreferences l = lager(c); return apen(c) && !ID.equals(l.getString("sett", "")) && l.getInt("ganger_" + ID, 0) < 3 && System.currentTimeMillis() > l.getLong("vent", 0) && !KnappService.naaSamtale(); }
    /** Familien har godkjent teksten. Testnettbrettet venter ikke på det. */
    static boolean apen(Context c) { Oppsett o = Oppsett.les(c); return o.nyhetKlar && ID.equals(o.nyhet) || Dev.pa(c); }
    static void paaNytt(Context c) { Tips.glem(c); }

    private final ExecutorService bak = Executors.newFixedThreadPool(3); private int steg = -1; /* -1 er hilsenen */ private boolean gjort; private FrameLayout felt; private Animator puls; private TextView haand; private Bitmap bilde; private Nrk.Program sist; private final List<Rad.Kort> kort = new ArrayList<>(); private Rad rad;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in, android.R.anim.fade_out); if (b != null) { steg = b.getInt("steg"); gjort = b.getBoolean("gjort"); } else { SharedPreferences l = lager(this); l.edit().putInt("ganger_" + ID, l.getInt("ganger_" + ID, 0) + 1).apply(); }
        sist = HjemActivity.detStore(); bak.execute(() -> {
            Bitmap x = sist == null ? null : Nyheter.bilde(sist.bilde, 700); List<Nrk.Program> l = new ArrayList<>(Nrk.fortsett(this, false)); try { for (Nrk.Program p : Nrk.side(this, "frontpage")) if (l.size() < 9) l.add(p); } catch (java.io.IOException | org.json.JSONException | RuntimeException e) { android.util.Log.w("Meny", "Nytt: " + e.getMessage()); }
            if (x == null) for (Nrk.Program p : l) if (!p.bilde.isEmpty() && (x = Nyheter.bilde(p.bilde, 700)) != null) break; Bitmap f = x;
            hoved.post(() -> { bilde = f; for (Nrk.Program p : l) if (!p.bilde.isEmpty()) kort.add(new Rad.Kort(p.navn.isEmpty() ? p.tittel : p.navn, p.bilde, this::rist)); if (kort.size() < 5) for (String t : new String[]{"Norge rundt", "Poirot", "Ut i naturen", "Der ingen skulle tru", "Dagsrevyen"}) kort.add(new Rad.Kort(t, "", this::rist)); /* uten nett øver hun på tomme kort */ if (!isDestroyed() && !gjort) tegn(); });
        });
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("steg", steg); b.putBoolean("gjort", gjort); }
    @Override protected void onDestroy() { if (puls != null) puls.cancel(); bak.shutdownNow(); super.onDestroy(); }
    @Override public void onBackPressed() { if (steg >= 0) { steg--; gjort = false; tegn(); } else ikkeNaa(); }
    private void ikkeNaa() { lager(this).edit().putLong("vent", Kalender.midnatt()).apply(); finish(); }
    private void videre() { if (steg < ANTALL - 1) { steg++; gjort = false; tegn(); return; } lager(this).edit().putString("sett", ID).apply(); Logg.skriv(this, "nytt", "Har sett nyheten " + ID); finish(); }

    @Override void tegn() {
        if (puls != null) puls.cancel(); if (steg < 0) { hilsen(); return; } Oppsett o = Oppsett.les(this); LinearLayout rot = kol(); int l = d(32); rot.setPadding(l, d(26), l, d(26)); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = tekst(o.nyhetFra.isEmpty() ? "Nytt til deg" : "Nytt fra " + o.nyhetFra, 44); n.setPadding(d(14), 0, d(16), 0); topp.addView(n, new LinearLayout.LayoutParams(0, -2, 1)); TextView nei = mork("Ikke nå", 30, v -> ikkeNaa()); topp.addView(nei, new LinearLayout.LayoutParams(-2, d(76))); rot.addView(topp);
        LinearLayout midt = new LinearLayout(this); midt.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); midt.setClipChildren(false); felt = new FrameLayout(this); felt.setBackground(MenyActivity.flate(this, steg == 2 ? KinoActivity.NATT : 0xFFFFDCCB, 40)); felt.setClipToOutline(true); felt.setOnClickListener(v -> rist());
        if (steg == 2) piler(); else brett(); midt.addView(felt, staende() ? lp(-1, 0, 6, 8) : lp(0, -1, 29, 8));
        LinearLayout k = kort(); k.setPadding(d(36), d(28), d(36), d(30)); LinearLayout prikker = new LinearLayout(this); for (int i = 0; i < ANTALL; i++) { View p = new View(this); p.setBackground(MenyActivity.flate(this, i == steg ? MenyActivity.KORALL : 0xFFF1D9CC, 8)); p.setClickable(false); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(d(i == steg ? 40 : 16), d(16)); q.rightMargin = d(10); prikker.addView(p, q); } prikker.setContentDescription("Steg " + (steg + 1) + " av " + ANTALL); k.addView(prikker);
        TextView t = tekst(gjort ? BRA[steg] : TITTEL[steg], 40), m = tekst(gjort ? ETTER[steg] : TEKST[steg], 31); t.setTextColor(gjort ? GRONN : ROD); t.setPadding(0, d(20), 0, 0); t.setLineSpacing(0, .95f); m.setPadding(0, d(18), 0, 0); m.setLineSpacing(0, 1.08f); k.addView(t); k.addView(m); k.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1));
        String s = steg == ANTALL - 1 ? "Ferdig" : "Neste"; TextView b = gjort ? lys(s, 38, v -> videre()) : mork("Hopp over", 30, v -> videre()); b.setGravity(Gravity.CENTER); k.addView(b, new LinearLayout.LayoutParams(-1, d(gjort ? 100 : 80))); midt.addView(k, staende() ? lp(-1, 0, 5, 8) : lp(0, -1, 21, 8)); LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, 0, 1); mp.topMargin = d(12); rot.addView(midt, mp); vis(rot);
    }
    /** Aller først: en hilsen som sier hva dette er, før det er noe å øve på. */
    private void hilsen() {
        haand = null; String fra = Oppsett.les(this).nyhetFra; LinearLayout rot = kol(); rot.setPadding(d(32), d(32), d(32), d(32)); LinearLayout k = kort(); k.setGravity(Gravity.CENTER_HORIZONTAL); k.setPadding(d(48), d(20), d(48), d(36)); k.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1));
        TextView v = tekst("👋🏼", 104), h = tekst("Hei, bestemor!", 76), t = tekst("Jeg har lagt til noe nytt på nettbrettet ditt.", 40), u = tekst("Det er tre ting. Vi øver på dem sammen, én om gangen.", 32); h.setTextColor(ROD); v.setIncludeFontPadding(false); v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); t.setPadding(0, d(14), 0, 0); u.setPadding(0, d(12), 0, 0);
        for (TextView x : new TextView[]{v, h, t, u}) { x.setGravity(Gravity.CENTER); k.addView(x); }
        if (!fra.isEmpty()) { TextView n = tekst("Hilsen " + fra, 32); n.setGravity(Gravity.CENTER); n.setPadding(0, d(22), 0, 0); n.setTextColor(GRONN); k.addView(n); }
        k.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1)); LinearLayout ned = new LinearLayout(this); ned.setGravity(Gravity.CENTER); TextView nei = mork("Ikke nå", 32, x -> ikkeNaa()), ja = lys("Vis meg", 44, x -> { steg = 0; gjort = false; tegn(); }); nei.setGravity(Gravity.CENTER); ja.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(d(250), d(116)), b = new LinearLayout.LayoutParams(d(470), d(116)); b.leftMargin = d(24); ned.addView(nei, a); ned.addView(ja, b); k.addView(ned, new LinearLayout.LayoutParams(-1, -2)); rot.addView(k, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
        ObjectAnimator vink = ObjectAnimator.ofFloat(v, "rotation", 0, 16, -8, 16, -4, 0); vink.setDuration(1500); vink.setStartDelay(500); vink.setRepeatCount(1); puls = vink; vink.start();
    }
    /** Hun fant det. Rosen kommer med en gang, og knappen videre blir stor og oransje. */
    private void greide() { if (gjort) return; gjort = true; if (steg == 2) Tips.laert(this, "pil"); hoved.postDelayed(() -> { if (!isDestroyed()) tegn(); }, steg == 2 ? 750 : 120); }
    /** Trykket var ved siden av: hånda vinker, i stedet for at ingenting skjer. */
    private void rist() { if (haand == null || gjort) return; haand.animate().scaleX(1.5f).scaleY(1.5f).setDuration(140).withEndAction(() -> haand.animate().scaleX(1).scaleY(1).setDuration(220)); }

    // --- øvingsskjermen: et lite nettbrett med hjemskjermen på
    private void brett() {
        FrameLayout ramme = new FrameLayout(this); GradientDrawable g = new GradientDrawable(); g.setColor(0xFF2B1720); g.setCornerRadius(d(34)); ramme.setBackground(g); ramme.setPadding(d(16), d(16), d(16), d(16)); ramme.setElevation(d(10)); FrameLayout s = new FrameLayout(this); s.setBackground(MenyActivity.flate(this, 0xFFFFF3E8, 20)); s.setClipToOutline(true); s.setOnClickListener(v -> rist()); ramme.addView(s, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(d(630), d(410), Gravity.CENTER); felt.addView(ramme, p); if (gjort) { if (steg == 0) spiller(s); else ansikter(s); return; }
        LinearLayout h = kol(); h.setPadding(d(12), d(8), d(12), d(12)); TextView dag = tekst(Kalender.stor(Kalender.dag(java.time.LocalDate.now(Kalender.NORGE))), 21); dag.setPadding(d(10), 0, 0, d(4)); dag.setAlpha(.5f); h.addView(dag);
        LinearLayout r = new LinearLayout(this); r.setClipChildren(false); FrameLayout stort = new FrameLayout(this); stort.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 22)); stort.setClipToOutline(true); Utsnitt i = new Utsnitt(this); i.liggende = .55f; if (bilde != null) i.setImageBitmap(bilde); FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(-1, -1); ip.bottomMargin = d(62); stort.addView(i, ip);
        TextView navn = tekst(sist == null ? "Det du så på sist" : sist.navn.isEmpty() ? sist.tittel : sist.navn, 21); navn.setTextColor(Color.WHITE); navn.setMaxLines(1); navn.setEllipsize(android.text.TextUtils.TruncateAt.END); navn.setGravity(Gravity.CENTER_VERTICAL); navn.setPadding(d(16), 0, d(66), 0); stort.addView(navn, new FrameLayout.LayoutParams(-1, d(62), Gravity.BOTTOM)); ImageView sp = new ImageView(this); sp.setImageResource(R.drawable.spill); sp.setPadding(d(12), d(12), d(12), d(12)); sp.setBackground(MenyActivity.flate(this, MenyActivity.KORALL, 30)); sp.setClickable(false); FrameLayout.LayoutParams sq = new FrameLayout.LayoutParams(d(48), d(48), Gravity.BOTTOM | Gravity.END); sq.setMargins(0, 0, d(10), d(7)); stort.addView(sp, sq); r.addView(stort, lp(0, -1, 59, 5));
        LinearLayout dagen = kort(); dagen.setBackground(MenyActivity.flate(this, Color.WHITE, 22)); dagen.setClickable(false); r.addView(dagen, lp(0, -1, 41, 5)); h.addView(r, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout ned = new LinearLayout(this); ned.setClipChildren(false); LinearLayout ring = kol(); ring.setGravity(Gravity.CENTER); ring.setBackground(MenyActivity.flate(this, MenyActivity.KORALL, 22)); ImageView tl = new ImageView(this); tl.setImageResource(R.drawable.telefon); ring.addView(tl, new LinearLayout.LayoutParams(d(32), d(32))); TextView rt = tekst("Ring familien", 19); rt.setTextColor(Color.WHITE); rt.setMaxLines(1); rt.setGravity(Gravity.CENTER); rt.setPadding(0, d(4), 0, 0); rt.setIncludeFontPadding(false); ring.addView(rt); ned.addView(ring, lp(0, -1, 2.35f, 5)); List<View> andre = new ArrayList<>(); andre.add(dagen);
        for (String e : new String[]{"📺", "📻", "📰", "🌦️", "•••"}) { TextView k = tekst(e, 28); k.setGravity(Gravity.CENTER); k.setIncludeFontPadding(false); k.setBackground(MenyActivity.flate(this, e.equals("•••") ? MenyActivity.PLOMME : Color.WHITE, 22)); k.setClickable(false); if (e.equals("•••")) k.setTextColor(Color.WHITE); ned.addView(k, lp(0, -1, 1, 5)); andre.add(k); }
        h.addView(ned, new LinearLayout.LayoutParams(-1, d(96))); s.addView(h, new FrameLayout.LayoutParams(-1, -1)); View maal = steg == 0 ? stort : ring; andre.add(steg == 0 ? ring : stort); for (View v : andre) { v.setAlpha(.3f); v.setClickable(false); } maal.setOnClickListener(v -> { v.animate().scaleX(.95f).scaleY(.95f).setDuration(90); greide(); }); pek(maal, d(22));
    }
    private void spiller(FrameLayout s) {
        s.setBackground(MenyActivity.flate(this, Color.BLACK, 20)); Utsnitt i = new Utsnitt(this); if (bilde != null) i.setImageBitmap(bilde); s.addView(i, new FrameLayout.LayoutParams(-1, -1)); i.setScaleX(1.02f); i.setScaleY(1.02f); i.animate().scaleX(1.12f).scaleY(1.12f).setDuration(9000);
        FrameLayout strek = new FrameLayout(this); strek.setBackgroundColor(0x88FFFFFF); View f = new View(this); f.setBackgroundColor(MenyActivity.KORALL); strek.addView(f, new FrameLayout.LayoutParams(-1, -1)); f.setPivotX(0); f.setScaleX(.38f); f.animate().scaleX(.52f).setDuration(9000).setInterpolator(new android.view.animation.LinearInterpolator()); s.addView(strek, new FrameLayout.LayoutParams(-1, d(14), Gravity.BOTTOM)); merke(s, "▶  Spiller videre");
    }
    private void ansikter(FrameLayout s) {
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); int[] f = {0xFFFFC9B5, 0xFFCFE3D6, 0xFFD9D3EE}; String[] e = {"👩🏼", "👨🏼", "🧒🏼"}; for (int i = 0; i < 3; i++) { TextView t = tekst(e[i], 74); t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false); GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(f[i]); t.setBackground(g); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(156), d(156)); p.setMargins(d(12), 0, d(12), 0); r.addView(t, p); t.setScaleX(.6f); t.setScaleY(.6f); t.setAlpha(0); t.animate().alpha(1).scaleX(1).scaleY(1).setStartDelay(120L * i).setDuration(260); }
        s.addView(r, new FrameLayout.LayoutParams(-1, -1)); merke(s, "Bare øving");
    }
    private void merke(FrameLayout s, String x) { TextView t = tekst(x, 22); t.setTextColor(Color.WHITE); t.setPadding(d(16), d(6), d(16), d(7)); t.setBackground(MenyActivity.flate(this, 0xCC3A1F2B, 14)); t.setClickable(false); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2); p.setMargins(d(14), d(14), 0, 0); s.addView(t, p); }

    // --- en ekte rad med ekte piler
    private void piler() {
        int x = rad == null ? 0 : rad.plass(); rad = new Rad(this, bak, "Kanskje noe for deg", 286, 161, 30); rad.sett(kort); rad.naarBrukt(this::greide); felt.addView(rad, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL)); if (gjort) { rad.naarBrukt(() -> { }); rad.tilPlass(x); haand = null; return; }
        if (!kort.isEmpty()) hoved.postDelayed(() -> { if (steg == 2 && !gjort && !isDestroyed() && rad.pilen() != null) pek(rad.pilen(), d(60)); }, 500);
    }
    /** En pulserende ring og en hånd som viser hvor hun skal trykke. Verken ringen eller hånda tar imot trykk. */
    private void pek(View v, int rund) {
        FrameLayout f = felt; f.post(() -> f.post(() -> { if (f != felt || isDestroyed() || v.getWidth() == 0) return; int[] a = new int[2], b = new int[2]; v.getLocationInWindow(a); f.getLocationInWindow(b); int m = d(6), x = a[0] - b[0] - m, y = a[1] - b[1] - m, w = v.getWidth() + 2 * m, h = v.getHeight() + 2 * m;
            View ring = new View(this); GradientDrawable g = new GradientDrawable(); g.setCornerRadius(rund + m); g.setStroke(d(7), steg == 1 ? MenyActivity.PLOMME : MenyActivity.KORALL); ring.setBackground(g); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h); p.leftMargin = x; p.topMargin = y; ring.setElevation(d(14)); ring.setOutlineProvider(null); f.addView(ring, p);
            haand = tekst("👆🏼", 84); haand.setIncludeFontPadding(false); haand.setRotation(-14); haand.setElevation(d(16)); haand.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(-2, -2); q.leftMargin = Math.min(x + w / 2 - d(30), f.getWidth() - d(124)); q.topMargin = Math.min(h > d(150) ? y + h / 6 : y + h / 2 + d(6), f.getHeight() - d(120)); f.addView(haand, q);
            ObjectAnimator r = ObjectAnimator.ofPropertyValuesHolder(ring, PropertyValuesHolder.ofFloat("scaleX", 1, 1 + d(14) / (float) w), PropertyValuesHolder.ofFloat("scaleY", 1, 1 + d(14) / (float) h), PropertyValuesHolder.ofFloat("alpha", 1, .45f)), n = ObjectAnimator.ofFloat(haand, "translationY", d(26), 0); for (ObjectAnimator o : new ObjectAnimator[]{r, n}) { o.setDuration(750); o.setRepeatCount(ValueAnimator.INFINITE); o.setRepeatMode(ValueAnimator.REVERSE); } AnimatorSet s = new AnimatorSet(); s.playTogether(r, n); puls = s; s.start(); }));
    }
}
