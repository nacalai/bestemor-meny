package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.json.JSONObject;

/**
 * Nyhetene, på én side hun blar nedover. Den åpner med en gang, uten noe hun må gjennom først. Øverst ligger de tre største og viktigste
 * med tittelen på bildet, så resten med det nyeste først. En sak leses i full bredde, og bildet ruller bort med teksten.
 */
public class RundeActivity extends Side {
    private static final int LISTE = 1, ENKEL = 2;
    private static final class Sted { final int slag; int rull; Nyheter.Sak sak; Sted(int s) { slag = s; } }

    /** Hvor mye av det som kuttes i høyden, som tas øverst. Lite, så hodene blir med. */
    private static final float HODEROM = .2f; private final ExecutorService bak = Executors.newFixedThreadPool(4), raske = Executors.newFixedThreadPool(4); private final ArrayDeque<Sted> vei = new ArrayDeque<>(); private Sted her = new Sted(LISTE);
    private List<Nyheter.Sak> flere, viktige = Collections.emptyList(); private boolean henter = true; private long apnet; private ScrollView rull; private final Map<String, JSONObject> lest = new HashMap<>(); private final Map<String, Bitmap> bilder = new HashMap<>();

    /** For testing: ingenting er lest. */
    static void paaNytt(Context c) { c.getSharedPreferences("lest", MODE_PRIVATE).edit().clear().apply(); }
    private final long start = SystemClock.elapsedRealtime(); private void tid(String hva) { if (android.util.Log.isLoggable("MenyTid", android.util.Log.DEBUG)) android.util.Log.d("MenyTid", hva + " etter " + (SystemClock.elapsedRealtime() - start) + " ms"); }
    @Override protected void onCreate(Bundle b) {
        Nyheter.Sak en = rett; rett = null; if (en != null) { her = new Sted(ENKEL); her.sak = en; apnet = SystemClock.elapsedRealtime(); Bitmap alt = Nyheter.iMinnet(en.bilde); if (alt != null) bilder.put(en.lenke, alt); }
        super.onCreate(b); levende++; Nyheter.klargjor(this); if (en != null) return; /* tegnes i onResume */ boolean ferskt = System.currentTimeMillis() - Nyheter.lagret(this) < 10 * 60_000L; bak.execute(() -> {
            List<Nyheter.Sak> gamle = Nyheter.fraLager(this); if (ferskt && !gamle.isEmpty()) { lag(gamle); return; }
            if (!gamle.isEmpty()) hoved.postDelayed(() -> { if (henter) bak.execute(() -> lag(gamle)); }, 9000); // tregt nett: hun får det vi har
            try { lag(Nyheter.felles(this).get()); } catch (InterruptedException | ExecutionException e) { lag(gamle); }
        });
        Leser.hos(this); // leseren bruker litt tid på å starte, så den varmes opp mens avisene hentes
    }
    @Override protected void onDestroy() { bak.shutdownNow(); raske.shutdownNow(); if (--levende == 0 && isFinishing()) { Leser.slipp(); new Thread(() -> { Leser.rydd(getApplicationContext()); Kortversjon.rydd(getApplicationContext()); Nyheter.ryddKort(getApplicationContext()); }).start(); } super.onDestroy(); }

    /** Velger sakene. Kjøres utenfor hovedtråden. */
    private void lag(List<Nyheter.Sak> l) {
        long fra = SystemClock.elapsedRealtime(); List<Nyheter.Sak> f = Runde.rekke(l), v = Runde.viktigst(this, l); Nyheter.tid("valg av saker", fra); Map<String, Float> m = maal(v);
        hoved.post(() -> {
            if (isDestroyed() || !henter) return; tid("lista klar"); henter = false; flere = f; viktige = v; former.putAll(m);
            ny = true; if (her.slag == LISTE) tegn();
        });
    }
    private static final int MAAL_MS = 1500; private static final float SMALEST = 1.3f, BREDEST = 1.8f, VANLIG = 1.5f, ANSIKT_OPPE = .2f; private final Map<String, Float> former = new HashMap<>();
    /** Formen på bildene til toppnyhetene, før siden tegnes, så flisene ikke endrer bredde mens hun ser på. Kommer et bilde for sent, får saken vanlig bredde. */
    private Map<String, Float> maal(List<Nyheter.Sak> l) {
        Map<String, Float> r = new ConcurrentHashMap<>(); List<Callable<Void>> jobb = new ArrayList<>(); for (Nyheter.Sak s : l) jobb.add(() -> { String u = Nyheter.finnBilde(s); Bitmap b = u.isEmpty() ? null : Nyheter.kortBilde(u); if (b != null) { Utsnitt.ansiktBort(b); r.put(s.lenke, b.getWidth() / (float) b.getHeight()); } return null; });
        try { raske.invokeAll(jobb, MAAL_MS, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } catch (RejectedExecutionException e) { /* siden er lukket */ } return new HashMap<>(r);
    }
    /** Åpner én sak rett fra hjemskjermen. Tilbake går hjem igjen. */
    static void aapne(Context c, Nyheter.Sak s) { rett = s; c.startActivity(new Intent(c, RundeActivity.class)); }
    private static Nyheter.Sak rett;
    private static int levende; // en ny side kan være startet før den gamle er borte
    private interface Faar { void bilde(Bitmap b); }
    private void hentBilde(Nyheter.Sak s, JSONObject o, Faar f) {
        Bitmap k = bilder.get(s.lenke); if (k != null) { f.bilde(k); return; } String a = o.optString("bilde"); if (bak.isShutdown()) return;
        bak.execute(() -> { String u = a.startsWith("https://") ? a : Nyheter.finnBilde(s); Bitmap x = u.isEmpty() ? null : Nyheter.bilde(u, 800); if (x == null && !s.bilde.isEmpty()) x = Nyheter.bilde(s.bilde, 800); Bitmap y = x; hoved.post(() -> { if (isDestroyed()) return; if (y == null) return; bilder.put(s.lenke, y); tid("bilde"); f.bilde(y); }); });
    }
    // --- veien fram og tilbake
    private void gaa(Sted s) { forlat(); vei.push(her); her = s; apnet = SystemClock.elapsedRealtime(); tegn(); }
    @Override public void onBackPressed() { forlat(); while (!vei.isEmpty()) { her = vei.pop(); apnet = SystemClock.elapsedRealtime(); tegn(); return; } finish(); }
    /** Har hun vært nederst, og hatt den framme en stund, er saken lest. */
    private void forlat() {
        if (rull == null) return; her.rull = rull.getScrollY(); Nyheter.Sak s = her.slag == ENKEL ? her.sak : null; if (s == null || rull.getChildCount() == 0) return;
        if (SystemClock.elapsedRealtime() - apnet > 8000 && rull.getChildAt(0).getHeight() - rull.getHeight() - rull.getScrollY() < d(160)) Nyheter.merkLest(this, s.lenke);
    }
    /** Overskriften saken hører under i lista. */
    private String del(Nyheter.Sak s) {
        if (Runde.politikk(s)) return "Politikk"; java.time.LocalDate i = java.time.LocalDate.now(Kalender.NORGE), d = java.time.Instant.ofEpochMilli(s.tid).atZone(Kalender.NORGE).toLocalDate(); return !d.isBefore(i) ? "I dag" : d.equals(i.minusDays(1)) ? "I går" : Kalender.stor(Kalender.dag(d)) + " " + Kalender.dato(d);
    }
    private void apne(Nyheter.Sak s) { if (s.abonnement) { startActivity(new Intent(this, NettActivity.class).putExtra("adresse", s.lenke).putExtra("tekst", s.kilde).putExtra("les", true).putExtra("abonnement", true).putExtra("bilde", s.bilde).putExtra("tid", s.tid)); return; } Sted n = new Sted(ENKEL); n.sak = s; gaa(n); }

    @Override void tegn() {
        rull = null; if (her.slag == ENKEL) enkel(); else if (henter) venter(); else if (flere.isEmpty()) uten(); else visListe();
    }
    private LinearLayout stortKort() { LinearLayout rot = kol(), k = kort(); rot.setPadding(d(32), d(32), d(32), d(32)); k.setGravity(Gravity.CENTER_HORIZONTAL); k.setPadding(d(44), d(20), d(44), d(34)); k.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1)); rot.addView(k, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); return k; }
    private void midt(LinearLayout k, TextView t, int over) { t.setGravity(Gravity.CENTER); t.setPadding(0, d(over), 0, 0); k.addView(t); }

    private void uten() {
        LinearLayout k = stortKort(); midt(k, tekst("☕", 96), 0); midt(k, tekst("Fikk ikke hentet nyhetene", 54), 18); midt(k, tekst("Nettet er kanskje borte en liten stund.", 34), 8); k.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout ned = new LinearLayout(this); ned.setBaselineAligned(false); ned.setGravity(Gravity.CENTER); knapp(ned, mork("Tilbake", 34, v -> finish()), 270); knapp(ned, lys("Prøv igjen", 42, v -> { startActivity(new Intent(this, RundeActivity.class)); finish(); }), 420); k.addView(ned, new LinearLayout.LayoutParams(-1, -2));
    }

    // --- innlastingen: siden står der med en gang, og sakene kommer mykt inn på plassene sine
    private static final int PUST_MS = 900, INN_MS = 480, INN_MELLOM_MS = 90, BILDE_MS = 320; private boolean ny;
    /** Plassene til sakene, mens avisene hentes. */
    private void venter() {
        LinearLayout rot = ramme("Nyheter", null), r = new LinearLayout(this); for (int i = 0; i < 3; i++) { View v = new View(this); v.setBackground(MenyActivity.flate(this, KORTFLATE, KORTRUND)); iRammen(r, v, 1); android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(v, "alpha", 1, .45f); a.setDuration(PUST_MS); a.setStartDelay(i * 150L); a.setRepeatMode(android.animation.ValueAnimator.REVERSE); a.setRepeatCount(android.animation.ValueAnimator.INFINITE); a.start(); v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() { @Override public void onViewAttachedToWindow(View x) { } @Override public void onViewDetachedFromWindow(View x) { a.cancel(); } }); }
        LinearLayout ramme = toppramme(r), plass = kol(); plass.setPadding(0, d(6), 0, 0); plass.addView(ramme); rot.addView(plass, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    /** Ett kort om gangen, litt nedenfra. */
    private void inn(View v, int nr) { v.setAlpha(0); v.setTranslationY(d(34)); v.animate().alpha(1).translationY(0).setStartDelay(nr * (long) INN_MELLOM_MS).setDuration(INN_MS).setInterpolator(new android.view.animation.PathInterpolator(.2f, .7f, .1f, 1)).start(); }
    private void knapp(LinearLayout l, TextView t, int bredde) { t.setGravity(Gravity.CENTER); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(bredde), d(112)); p.setMargins(d(12), 0, d(12), 0); l.addView(t, p); }

    // --- én sak, i full bredde
    private void enkel() {
        Nyheter.Sak s = her.sak; JSONObject o = lest.get(s.lenke); if (o == null) Leser.hos(this).les(s.lenke, x -> { if (isDestroyed()) return; JSONObject y = x; if (y == null || !y.optBoolean("ok")) { if (y != null) Nyheter.merkLast(this, s.lenke); y = new JSONObject(); } lest.put(s.lenke, y); if (y.optBoolean("ok")) hentBilde(s, y, b -> { if (her.sak == s) tegn(); }); if (her.sak == s) tegn(); });
        o = lest.get(s.lenke); hel(s, o, bilder.get(s.lenke));
    }
    private void hel(Nyheter.Sak s, JSONObject o, Bitmap b) {
        boolean ok = o != null && o.optBoolean("ok"), harBilde = b != null || (o == null || ok) && (o != null && o.optString("bilde").startsWith("https://") || !s.bilde.isEmpty()); LinearLayout rot = kol(); rot.setPadding(d(32), d(28), d(32), 0); int side = staende() ? 12 : 118;
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); View hvem = avsender(s, 48, 28); hvem.setPadding(d(side), 0, d(20), 0); topp.addView(hvem, new LinearLayout.LayoutParams(0, -2, 1)); TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> onBackPressed()); topp.addView(til); rot.addView(topp);
        rull = new ScrollView(this); rull.setVerticalScrollBarEnabled(false); rull.setOverScrollMode(View.OVER_SCROLL_NEVER); LinearLayout t = kol(); t.setPadding(d(side), d(8), d(side), d(90)); rull.addView(t);
        if (harBilde) { Utsnitt u = new Utsnitt(this); u.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 28)); u.setClipToOutline(true); u.liggende = HODEROM; if (b != null) u.setImageBitmap(b); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, d(430)); p.bottomMargin = d(26); t.addView(u, p); String bt = ok ? o.optString("bildetekst") : "", fo = ok ? o.optString("fotograf") : ""; if (!bt.isEmpty() || !fo.isEmpty()) { p.bottomMargin = d(10); if (!bt.isEmpty()) { TextView x = dus(bt, 24); x.setPadding(d(6), 0, d(6), 0); t.addView(x); } if (!fo.isEmpty()) { TextView x = dus(fo, 17); x.setTextColor(0xFF9A8790); x.setPadding(d(6), d(4), d(6), 0); t.addView(x); } t.addView(new Space(this), new LinearLayout.LayoutParams(1, d(18))); } }
        TextView over = tekst(pent(ok ? o.optString("tittel") : s.tittel), 48); over.setLineSpacing(0, .98f); over.setAccessibilityHeading(true); t.addView(over);
        if (o == null) { TextView v = dus("Henter …", 30); v.setPadding(0, d(26), 0, 0); t.addView(v); } else if (!ok) { TextView v = tekst("Denne saken går det ikke an å lese her.\n\nTrykk på Tilbake for å lese noe annet.", 32); v.setPadding(0, d(26), 0, 0); t.addView(v); }
        else { String ing = o.optString("ingress"); if (!ing.isEmpty()) { TextView i = tekst(pent(ing), 33); i.setLineSpacing(0, 1.14f); i.setPadding(0, d(18), 0, 0); t.addView(i); } brodtekst(t, o.optString("html")); }
        if (ok) { LinearLayout mer = kol(); t.addView(mer); merOmDette(s, mer); }
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1); rp.topMargin = d(14); rot.addView(new Pil(rull, false, getColor(R.color.bunn), 0, false), rp); int til2 = her.rull; if (til2 > 0) { ScrollView r = rull; r.post(() -> r.scrollTo(0, til2)); } vis(rot);
    }
    /** Logoen til avisa og når saken kom. Navnet i tekst bare når logoen mangler. */
    private View avsender(Nyheter.Sak s, int merke, int skrift) {
        LinearLayout v = new LinearLayout(this); v.setGravity(Gravity.CENTER_VERTICAL); if (!s.logo.isEmpty()) { ImageView l = logo(s, 10); l.setAdjustViewBounds(true); l.setMinimumWidth(d(merke)); l.setMaxWidth(d(merke * 5 / 2)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(merke)); p.rightMargin = d(14); v.addView(l, p); }
        TextView t = tekst(s.logo.isEmpty() ? s.kilde + ", " + Nyheter.naar(s.tid) : Kalender.stor(Nyheter.naar(s.tid)), skrift); t.setTextColor(ROD); t.setIncludeFontPadding(false); v.addView(t); return v;
    }
    /** Avisas egen logo på hvit flate. Vises først når den er hentet, så det aldri står en tom rute. */
    private ImageView logo(Nyheter.Sak s, int runding) {
        ImageView i = new ImageView(this); i.setContentDescription(s.kilde); i.setScaleType(ImageView.ScaleType.FIT_CENTER); i.setBackground(MenyActivity.flate(this, 0xFFFFFFFF, runding)); i.setClipToOutline(true); Bitmap alt = Nyheter.iMinnet(s.logo); if (alt != null) { i.setImageBitmap(utenKant(alt)); return i; }
        i.setVisibility(View.INVISIBLE); if (!raske.isShutdown()) raske.execute(() -> { Bitmap b = Nyheter.kortBilde(s.logo); if (b != null) { Bitmap ren = utenKant(b); hoved.post(() -> { i.setImageBitmap(ren); i.setVisibility(View.VISIBLE); }); } }); return i;
    }
    private static final Map<Bitmap, Bitmap> SKAARET = Collections.synchronizedMap(new WeakHashMap<>());
    /** Noen logoer er en bred skrift midt i en stor hvit rute. Uten kanten blir de lesbare i liten størrelse. */
    private static Bitmap utenKant(Bitmap b) {
        Bitmap ferdig = SKAARET.get(b); if (ferdig != null) return ferdig; int w = b.getWidth(), h = b.getHeight(), v = w, o = h, r = -1, n = -1; int[] p = new int[w * h]; b.getPixels(p, 0, w, 0, 0, w, h);
        for (int i = 0; i < p.length; i++) if ((p[i] >>> 24) > 30 && ((p[i] >> 16 & 255) < 235 || (p[i] >> 8 & 255) < 235 || (p[i] & 255) < 235)) { v = Math.min(v, i % w); r = Math.max(r, i % w); o = Math.min(o, i / w); n = Math.max(n, i / w); }
        int luft = w / 30; v = Math.max(0, v - luft); r = Math.min(w - 1, r + luft); Bitmap ut = r < v || (r - v) < 2 * (n - o) ? b : Bitmap.createBitmap(b, v, o, r - v + 1, n - o + 1); SKAARET.put(b, ut.sameAs(b) ? b : ut); return ut;
    }
    private static String pent(String s) { return s.replace("– ", "–\u00a0").replaceAll("\\s+$", ""); }
    private static final Pattern DEL = Pattern.compile("<(p|h[1-6]|li|figcaption|cite|footer)\\b[^>]*>(.*?)</\\1>|(<img\\b[^>]*>)|<(/?)blockquote\\b[^>]*>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    /** Artikkelen er alt renset for reklame og skript. Her tegnes avsnitt, mellomtitler, lister, sitater og bilder rett på skjermen. */
    private static final int FLEST_BILDER = 14;
    private static String egenskap(String tag, String navn) { Matcher m = Pattern.compile("\\b" + navn + "=\"([^\"]*)\"").matcher(tag); return m.find() ? Html.fromHtml(m.group(1).replace("<", "&lt;"), Html.FROM_HTML_MODE_LEGACY).toString() : ""; }
    private void brodtekst(LinearLayout t, String html) {
        Matcher m = DEL.matcher(html); boolean sitat = false; int bredt = 0; Artikkelbilde sist = null;
        while (m.find()) {
            if (m.group(3) != null) { String u = egenskap(m.group(3), "src"); sist = null; if (bredt++ >= FLEST_BILDER || !u.startsWith("https://")) continue; sist = new Artikkelbilde(this, u, egenskap(m.group(3), "alt"), bak); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = d(30); p.bottomMargin = d(10); t.addView(sist, p); continue; }
            if (m.group(1) == null) { sitat = m.group(4).isEmpty(); continue; }
            String slag = m.group(1).toLowerCase(Locale.ROOT), x = Html.fromHtml(m.group(2).replaceAll("(?i)<img[^>]*>", ""), Html.FROM_HTML_MODE_COMPACT).toString().replace('\ufffc', ' ').trim(); if (x.isEmpty()) continue;
            if (slag.equals("figcaption") || slag.equals("cite")) { if (sist != null) sist.tekst(x, slag.equals("cite")); continue; } sist = null; boolean over = slag.startsWith("h"), lite = slag.equals("footer"); TextView v = lite ? dus(x, 22) : tekst(pent(slag.equals("li") ? "•  " + x : x), over ? 33 : sitat ? 31 : 28); if (!over && !lite && !sitat) v.setTypeface(Typeface.create(v.getTypeface(), 600, false)); if (sitat && !lite) v.setTextColor(ROD); v.setAccessibilityHeading(over); v.setLineSpacing(0, over ? 1 : 1.2f); v.setPadding(sitat ? d(26) : 0, d(over ? 34 : lite ? 8 : slag.equals("li") ? 12 : 22), 0, 0); t.addView(v);
        }
    }

    // --- alt det andre: én side hun blar nedover. Kortene har ulik høyde og legges som en steinmur (masonry), så siden ikke blir stiv
    private static final int KOLONNER = 3, BUNKE = 9, RELATERTE = 4, LUFT = 9, KORTPUTE = 22; private static final float BREDT = 16 / 9f, LOGOBREDT = 2.5f, HOYEST = .75f, LAVEST = 2.1f;
    private void visListe() {
        LinearLayout rot = ramme("Nyheter", null); ScrollView s = rull = new ScrollView(this); s.setVerticalScrollBarEnabled(false); s.setOverScrollMode(View.OVER_SCROLL_NEVER); s.setClipToPadding(false); LinearLayout l = kol(); l.setPadding(0, d(6), 0, d(110)); s.addView(l); List<Nyheter.Sak> e = new ArrayList<>(flere); e.removeAll(viktige); int[] n = {0}; String[] sist = {""}; Mur[] mur = {null}; float[] ferdig = {0}; int til = her.rull, kol = staende() ? KOLONNER - 1 : KOLONNER;
        boolean forste = ny; ny = false; if (!viktige.isEmpty()) { LinearLayout r = new LinearLayout(this); for (Nyheter.Sak x : viktige) { View v = viktigkort(x); iRammen(r, v, flisbredde(former.getOrDefault(x.lenke, VANLIG))); if (forste) inn(v, r.getChildCount() - 1); } LinearLayout ramme = toppramme(r); l.addView(ramme); ferdig[0] = d(VIKTIG_H); sist[0] = " "; }
        // en bunke om gangen: det er over hundre saker, og bildene hentes først når hun nærmer seg
        Runnable fyll = () -> { for (int k = 0; k < BUNKE && n[0] < e.size(); k++) { Nyheter.Sak x = e.get(n[0]++); String del = del(x); if (!del.equals(sist[0])) { if (mur[0] != null) ferdig[0] += mur[0].hoyde(); TextView o = tekst(del, 38); o.setAccessibilityHeading(true); o.setPadding(d(16), d(sist[0].isEmpty() ? 0 : sist[0].equals(" ") ? 26 : 30), 0, d(4)); l.addView(o); l.addView((mur[0] = new Mur(kol, bredde())).rad); sist[0] = del; } mur[0].legg(x); } };
        fyll.run(); while (n[0] < e.size() && ferdig[0] + (mur[0] == null ? 0 : mur[0].hoyde()) < til + d(1400)) fyll.run(); s.setOnScrollChangeListener((v, x, y, a, c) -> { if (n[0] < e.size() && l.getHeight() - s.getHeight() - y < d(1200)) fyll.run(); }); if (til > 0) s.post(() -> s.scrollTo(0, til));
        if (forste) for (int i = viktige.isEmpty() ? 0 : 1; i < l.getChildCount(); i++) inn(l.getChildAt(i), viktige.size() + 1);
        rot.addView(new Pil(s, false, getColor(R.color.bunn), 0, true), new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    private int bredde() { return getResources().getDisplayMetrics().widthPixels - d(64); }
    /** Hver sak legges i den korteste kolonnen, så de nyeste fortsatt ligger øverst. */
    private final class Mur {
        final LinearLayout rad = new LinearLayout(RundeActivity.this); private final LinearLayout[] kol; private final float[] h; private final int bredde;
        Mur(int antall, int plass) { rad.setBaselineAligned(false); rad.setClipChildren(false); kol = new LinearLayout[antall]; h = new float[antall]; bredde = plass / antall - 2 * d(LUFT); for (int i = 0; i < antall; i++) rad.addView(kol[i] = kol(), new LinearLayout.LayoutParams(0, -2, 1)); }
        float hoyde() { float m = 0; for (float x : h) m = Math.max(m, x); return m; }
        void legg(Nyheter.Sak s) {
            int k = 0; for (int i = 1; i < h.length; i++) if (h[i] < h[k] - d(4)) k = i; View v = sakskort(s); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(d(LUFT), d(LUFT), d(LUFT), d(LUFT)); kol[k].addView(v, p);
            v.measure(View.MeasureSpec.makeMeasureSpec(bredde, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); h[k] += v.getMeasuredHeight() + 2 * d(LUFT);
        }
    }
    /** Hvitt, hevet kort med bilde og tittel. Hele kortet kan trykkes på, og det er så høyt som tittelen trenger. */
    private View sakskort(Nyheter.Sak s) {
        boolean lest = Nyheter.lest(this, s.lenke); LinearLayout k = kort(); k.setClipToOutline(true); k.setContentDescription(s.tittel); Kortbilde felt = new Kortbilde(s, lest, 0); if (lest) { TextView m = MenyActivity.ferdigMerke(this, "Lest"); m.setElevation(d(6)); felt.addView(m, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); } k.addView(felt, new LinearLayout.LayoutParams(-1, -2)); String tittel = pent(s.tittel);
        TextView t = tekst(tittel, tittel.length() <= 60 ? 33 : 30); t.setLineSpacing(0, .88f); t.setIncludeFontPadding(false); t.setPadding(d(KORTPUTE), d(18), d(KORTPUTE - 4), 0); if (lest) t.setTextColor(0xFF7D6972); k.addView(t);
        LinearLayout ned = new LinearLayout(this); ned.setGravity(Gravity.CENTER_VERTICAL); ned.setPadding(d(KORTPUTE), d(16), d(14), d(20)); if (!s.logo.isEmpty()) { ImageView l = logo(s, 9); if (lest) l.setAlpha(.55f); l.setAdjustViewBounds(true); l.setMinimumWidth(d(38)); l.setMaxWidth(d(98)); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, d(38)); lp.rightMargin = d(12); ned.addView(l, lp); } String naar = Nyheter.naar(s.tid); ned.addView(dus(s.logo.isEmpty() ? s.kilde + ", " + naar : Kalender.stor(naar), 23), new LinearLayout.LayoutParams(0, -2, 1));
        k.addView(ned); k.setOnClickListener(v -> apne(s)); return k;
    }
    private static final int VIKTIG_H = 350, KORTRUND = 28, KORTFLATE = 0xFF54323F, SKYGGE = 64;
    /** Den mørke rammen med overskriften inni. Den samler de tre, så det er tydelig at resten er noe annet. */
    private LinearLayout toppramme(LinearLayout kort) {
        LinearLayout v = kol(); v.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 40)); v.setPadding(d(14), d(14), d(14), d(14)); TextView o = tekst("Toppnyheter", 36); o.setTextColor(Color.WHITE); o.setIncludeFontPadding(false); o.setAccessibilityHeading(true); o.setPadding(d(12), 0, 0, d(12)); v.addView(o);
        kort.setOrientation(staende() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); v.addView(kort); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(d(LUFT), 0, d(LUFT), 0); v.setLayoutParams(p); return v;
    }
    /** Stående bilder får vanlig bredde: da er det rom til å flytte ansiktene opp, over tittelen. */
    private static float flisbredde(float form) { return form < 1 ? VANLIG : Math.max(SMALEST, Math.min(BREDEST, form)); }
    /** Brede bilder får en bredere flis enn smale, så alle viser omtrent like mye av bildet. */
    private void iRammen(LinearLayout r, View v, float bredde) { LinearLayout.LayoutParams p = staende() ? new LinearLayout.LayoutParams(-1, d(VIKTIG_H)) : new LinearLayout.LayoutParams(0, d(VIKTIG_H), bredde); if (r.getChildCount() > 0) { if (staende()) p.topMargin = d(14); else p.leftMargin = d(14); } r.addView(v, p); }
    /** En toppnyhet: tittelen ligger på bildet, som «Siste nytt» på hjemskjermen. */
    private View viktigkort(Nyheter.Sak s) {
        boolean lest = Nyheter.lest(this, s.lenke); FrameLayout k = new FrameLayout(this); k.setBackground(MenyActivity.flate(this, KORTFLATE, KORTRUND)); k.setClipToOutline(true); String tittel = pent(s.tittel); k.setContentDescription(s.tittel);
        k.addView(new Kortbilde(s, lest, VIKTIG_H), new FrameLayout.LayoutParams(-1, -1)); LinearLayout t = kol(); t.setPadding(d(KORTPUTE), d(SKYGGE), d(KORTPUTE - 4), d(20)); android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM); g.setColors(new int[]{0x00250E18, 0xB8250E18, 0xF0250E18}, new float[]{0, .3f, 1}); t.setBackground(g); /* følger teksten, så første linje alltid har mørkt bak seg */ if (lest) { FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START); mp.setMargins(d(16), d(16), 0, 0); k.addView(MenyActivity.ferdigMerke(this, "Lest"), mp); }
        TextView o = tekst(tittel, tittel.length() <= 40 ? 36 : tittel.length() <= 62 ? 32 : tittel.length() <= 90 ? 28 : 25); o.setTextColor(lest ? 0xFFE3D3DA : Color.WHITE); o.setIncludeFontPadding(false); o.setLineSpacing(0, .88f); t.addView(o); LinearLayout ned = new LinearLayout(this); ned.setGravity(Gravity.CENTER_VERTICAL); ned.setPadding(0, d(14), 0, 0); if (!s.logo.isEmpty()) { ImageView l = logo(s, 9); l.setAdjustViewBounds(true); l.setMinimumWidth(d(38)); l.setMaxWidth(d(98)); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, d(38)); lp.rightMargin = d(12); ned.addView(l, lp); } TextView tid = tekst(s.logo.isEmpty() ? s.kilde + ", " + Nyheter.naar(s.tid) : Kalender.stor(Nyheter.naar(s.tid)), 23); tid.setTextColor(0xFFF6E8DE); ned.addView(tid); t.addView(ned);
        k.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); k.setOnClickListener(v -> apne(s)); return k;
    }
    /** Bildet får sin egen form, så det ikke kuttes. Saker uten bilde får en lavere flate med avisas logo. */
    private final class Kortbilde extends FrameLayout {
        private float form = BREDT; private final int fast;
        /** Fast er høyden når kortet har en bestemt høyde, ellers 0. */
        Kortbilde(Nyheter.Sak s, boolean lest, int fast) {
            super(RundeActivity.this); this.fast = fast; setBackgroundColor(fast > 0 ? KORTFLATE : 0xFFFFE3D6); String kjent = Nyheter.kjentBilde(s); Runnable uten = () -> { View merke = lest && getChildCount() > 1 ? getChildAt(getChildCount() - 1) : null; removeAllViews(); form = LOGOBREDT; if (!s.logo.isEmpty()) { ImageView l = logo(s, 24); if (lest) l.setAlpha(.55f); addView(l, new LayoutParams(d(104), d(104), Gravity.CENTER)); } else { TextView x = tekst(s.kilde, 36); x.setGravity(Gravity.CENTER); addView(x, new LayoutParams(-1, -1)); } if (merke != null) addView(merke); };
            if (kjent != null && kjent.isEmpty()) { uten.run(); return; } Utsnitt i = new Utsnitt(RundeActivity.this); i.liggende = HODEROM; i.folgAnsikt = true; if (fast > 0) i.ansiktsplass = ANSIKT_OPPE; if (lest) MenyActivity.ferdig(i); addView(i, new LayoutParams(-1, -1)); java.util.function.Consumer<Bitmap> sett = b -> { form = Math.max(HOYEST, Math.min(LAVEST, b.getWidth() / (float) b.getHeight())); i.setImageBitmap(b); requestLayout(); }; Bitmap alt = kjent == null ? null : Nyheter.iMinnet(kjent);
            if (alt != null) sett.accept(alt); else if (!bak.isShutdown()) bak.execute(() -> { String u = Nyheter.finnBilde(s); Bitmap b = u.isEmpty() ? null : Nyheter.kortBilde(u); hoved.post(() -> { if (b == null) { uten.run(); return; } sett.accept(b); dekke(i); }); });
        }
        /** Toner bildet inn ved å ta bort et dekke over det. Tones selve bildet, blir det ikke tegnet når det nettopp er satt. */
        private void dekke(View i) { View v = new View(getContext()); v.setBackground(getBackground().getConstantState().newDrawable()); addView(v, indexOfChild(i) + 1, new LayoutParams(-1, -1)); v.animate().alpha(0).setDuration(BILDE_MS).withEndAction(() -> removeView(v)).start(); }
        @Override protected void onMeasure(int b, int h) { super.onMeasure(b, MeasureSpec.makeMeasureSpec(fast > 0 ? d(fast) : Math.round(MeasureSpec.getSize(b) / form), MeasureSpec.EXACTLY)); }
    }

    // --- relaterte saker under en artikkel
    private final Map<String, List<Nyheter.Sak>> relatert = new HashMap<>(); private final Set<String> leter = new HashSet<>();
    private void merOmDette(Nyheter.Sak s, LinearLayout plass) {
        List<Nyheter.Sak> l = relatert.get(s.lenke); if (l != null) { visMer(l, plass); return; } plass.setTag(s.lenke); if (!leter.add(s.lenke) || bak.isShutdown()) return; List<Nyheter.Sak> alle = flere;
        bak.execute(() -> { List<Nyheter.Sak> r = Runde.omDetSamme(s, alle == null ? Nyheter.fraLager(this) : alle, RELATERTE); hoved.post(() -> { relatert.put(s.lenke, r); if (isDestroyed() || rull == null) return; View v = rull.findViewWithTag(s.lenke); if (v != null) visMer(r, (LinearLayout) v); }); });
    }
    private void visMer(List<Nyheter.Sak> l, LinearLayout plass) {
        if (l.isEmpty() || plass.getChildCount() > 0) return; TextView o = tekst("Relaterte saker", 40); o.setAccessibilityHeading(true); o.setPadding(d(10), d(54), 0, d(8)); plass.addView(o); Mur m = new Mur(staende() ? 1 : KOLONNER - 1, bredde() - 2 * d(staende() ? 12 : 118)); plass.addView(m.rad); for (Nyheter.Sak s : l) m.legg(s);
    }
}
