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
 * Nyhetene: en kort vignett med hilsen, så én sak om gangen med bilde og hele teksten, til hun er oppdatert. Hun velger bare «Neste sak».
 * «Flere nyheter» har alle sakene, hver for seg.
 */
public class RundeActivity extends Side {
    private static final int HILSEN = 0, SAK = 1, SLUTT = 2, LISTE = 3, ENKEL = 4;
    private static final class Sted { final int slag; int nr, rull; Nyheter.Sak sak; Sted(int s) { slag = s; } }
    /** Én plass i runden. Lar saken seg ikke lese, prøves en annen om det samme, og så en reserve. */
    private static final class Plass { Runde.Emne emne; Nyheter.Sak sak; JSONObject tekst; Bitmap bilde; String kort; boolean ki, laast; int prove; boolean borte; }

    private final ExecutorService bak = Executors.newFixedThreadPool(4); private final ArrayDeque<Sted> vei = new ArrayDeque<>(); private Sted her = new Sted(HILSEN);
    private List<Nyheter.Sak> flere; private final List<Plass> runde = new ArrayList<>(); private final ArrayDeque<Runde.Emne> reserver = new ArrayDeque<>();
    private boolean henter = true, forste; private long siden, laget, apnet; private ScrollView rull; private final Map<String, JSONObject> lest = new HashMap<>(); private final Map<String, Bitmap> bilder = new HashMap<>();

    /** For testing: som om hun sist var innom for 20 timer siden. */
    static void paaNytt(Context c) { c.getSharedPreferences("runde", MODE_PRIVATE).edit().clear().putLong("siden", System.currentTimeMillis() - 20 * 3600_000L).apply(); c.getSharedPreferences("lest", MODE_PRIVATE).edit().clear().apply(); }
    private SharedPreferences lager() { return getSharedPreferences("runde", MODE_PRIVATE); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); levende++; Nyheter.klargjor(this); long na = System.currentTimeMillis(); forste = !lager().contains("siden"); siden = Math.max(na - 3 * 86_400_000L, lager().getLong("siden", na - 86_400_000L));
        boolean ferskt = na - Nyheter.lagret(this) < 10 * 60_000L; bak.execute(() -> {
            List<Nyheter.Sak> gamle = Nyheter.fraLager(this); if (ferskt && !gamle.isEmpty()) { lag(gamle); return; }
            if (!gamle.isEmpty()) hoved.postDelayed(() -> { if (henter) bak.execute(() -> lag(gamle)); }, 9000); // tregt nett: hun får det vi har
            List<Nyheter.Sak> nye = Nyheter.hent(this, Oppsett.les(this).kilder, x -> { }); lag(nye);
        });
    }
    @Override protected void onDestroy() { bak.shutdownNow(); if (--levende == 0 && isFinishing()) { Leser.slipp(); new Thread(() -> { Leser.rydd(getApplicationContext()); Kortversjon.rydd(getApplicationContext()); Nyheter.ryddKort(getApplicationContext()); }).start(); } super.onDestroy(); }

    /** Velger sakene. Kjøres utenfor hovedtråden. */
    private void lag(List<Nyheter.Sak> l) {
        Set<String> vist = new HashSet<>(lager().getStringSet("vist", Collections.emptySet())); for (Nyheter.Sak s : l) if (Nyheter.lest(this, s.lenke)) vist.add(s.lenke);
        List<Runde.Emne> v = Runde.velg(l, siden, vist); List<Nyheter.Sak> f = Runde.spredt(l);
        hoved.post(() -> {
            if (isDestroyed() || !henter) return; henter = false; laget = System.currentTimeMillis(); flere = f;
            for (int i = 0; i < v.size(); i++) if (i < Runde.ANTALL) { Plass p = new Plass(); p.emne = v.get(i); p.sak = p.emne.valgt; runde.add(p); } else reserver.add(v.get(i));
            for (Plass p : new ArrayList<>(runde)) prov(p); if (her.slag == HILSEN) tegn();
        });
    }
    private void prov(Plass p) {
        Nyheter.Sak s = p.sak; Leser.hos(this).les(s.lenke, o -> {
            if (isDestroyed() || p.sak != s) return;
            if (o != null && o.optBoolean("ok")) { p.tekst = o; p.kort = Kortversjon.egen(o, s.ingress); if (Kortversjon.paa(this) && !bak.isShutdown()) bak.execute(() -> { String k = Kortversjon.lag(this, s.lenke, o); hoved.post(() -> { if (k != null && !p.laast && p.sak == s) { p.kort = k; p.ki = true; } }); }); hentBilde(s, o, x -> { p.bilde = x; if (her.slag == HILSEN || her.slag == SAK && plass() == p) tegn(); }); if (her.slag == HILSEN || her.slag == SAK && plass() == p) tegn(); return; }
            if (o != null) Nyheter.merkLast(this, s.lenke); p.prove++; Nyheter.Sak ny = null; if (p.prove < 4) for (Nyheter.Sak x : p.emne.saker) if (x != s && !x.lenke.equals(s.lenke) && !provd.contains(x.lenke)) { ny = x; break; }
            provd.add(s.lenke); if (ny == null && !reserver.isEmpty()) { p.emne = reserver.poll(); p.prove = 0; ny = p.emne.valgt; }
            if (ny != null) { p.sak = ny; prov(p); } else { int i = igjen().indexOf(p); p.borte = true; if (her.slag == SAK && i >= 0 && i < her.nr) her.nr--; if (her.slag == HILSEN || her.slag == SAK) tegn(); }
        });
    }
    private static int levende; // en ny side kan være startet før den gamle er borte
    private final Set<String> provd = new HashSet<>();
    private interface Faar { void bilde(Bitmap b); }
    private void hentBilde(Nyheter.Sak s, JSONObject o, Faar f) {
        Bitmap k = bilder.get(s.lenke); if (k != null) { f.bilde(k); return; } String a = o.optString("bilde"); if (bak.isShutdown()) return;
        bak.execute(() -> { String u = a.startsWith("https://") ? a : Nyheter.finnBilde(s); Bitmap x = u.isEmpty() ? null : Nyheter.bilde(u, 800); if (x == null && !s.bilde.isEmpty()) x = Nyheter.bilde(s.bilde, 800); Bitmap y = x; hoved.post(() -> { if (y == null || isDestroyed()) return; bilder.put(s.lenke, y); f.bilde(y); }); });
    }
    private List<Plass> igjen() { List<Plass> r = new ArrayList<>(); for (Plass p : runde) if (!p.borte) r.add(p); return r; }
    private Plass plass() { List<Plass> l = igjen(); return her.nr < l.size() ? l.get(her.nr) : null; }

    // --- veien fram og tilbake
    private void gaa(Sted s) { forlat(); vei.push(her); her = s; apnet = SystemClock.elapsedRealtime(); tegn(); }
    @Override public void onBackPressed() { forlat(); while (!vei.isEmpty()) { her = vei.pop(); if (her.slag == HILSEN || her.slag == SLUTT && vei.isEmpty()) break; apnet = SystemClock.elapsedRealtime(); tegn(); return; } finish(); }
    /** Har hun vært nederst, og hatt den framme en stund, er saken lest. */
    private void forlat() {
        if (rull == null) return; her.rull = rull.getScrollY(); Nyheter.Sak s = her.slag == ENKEL ? her.sak : null; if (s == null || rull.getChildCount() == 0) return;
        if (SystemClock.elapsedRealtime() - apnet > 8000 && rull.getChildAt(0).getHeight() - rull.getHeight() - rull.getScrollY() < d(160)) Nyheter.merkLest(this, s.lenke);
    }
    private void neste() { int n = her.slag == SAK ? her.nr + 1 : 0; if (n < igjen().size()) { Sted s = new Sted(SAK); s.nr = n; gaa(s); } else { lager().edit().putLong("siden", laget).remove("vist").apply(); siden = laget; gaa(new Sted(SLUTT)); } }
    private void vist(Nyheter.Sak s) { Set<String> v = new HashSet<>(lager().getStringSet("vist", Collections.emptySet())); if (v.add(s.lenke)) lager().edit().putStringSet("vist", v).putLong("siden", siden).apply(); }
    private void apne(Nyheter.Sak s) { if (s.abonnement) { startActivity(new Intent(this, NettActivity.class).putExtra("adresse", s.lenke).putExtra("tekst", s.kilde).putExtra("les", true).putExtra("abonnement", true).putExtra("bilde", s.bilde).putExtra("tid", s.tid)); return; } Sted n = new Sted(ENKEL); n.sak = s; gaa(n); }

    @Override void tegn() {
        rull = null; if (her.slag == HILSEN) hilsen(); else if (her.slag == SLUTT) slutt(); else if (her.slag == LISTE) visListe(); else if (her.slag == SAK) {
            Plass p = plass(); if (p == null) { slutt(); return; } if (p.tekst != null) { vist(p.sak); p.laast = true; /* teksten byttes aldri mens hun leser */ } List<Plass> l = igjen(); boolean siste = her.nr == l.size() - 1; 
            sak(p.sak, p.tekst, p.bilde, (her.nr + 1) + " av " + l.size(), p.tekst == null ? null : p.kort, p.ki, p.tekst == null || p.tekst.optInt("ord", 999) < p.kort.split("\\s+").length + 15 ? null : () -> { lest.put(p.sak.lenke, p.tekst); Sted n = new Sted(ENKEL); n.sak = p.sak; gaa(n); }, siste ? "Ferdig" : "Neste sak", this::neste);
        } else enkel();
    }
    private LinearLayout stortKort() { LinearLayout rot = kol(), k = kort(); rot.setPadding(d(32), d(32), d(32), d(32)); k.setGravity(Gravity.CENTER_HORIZONTAL); k.setPadding(d(44), d(20), d(44), d(34)); k.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1)); rot.addView(k, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); return k; }
    private void midt(LinearLayout k, TextView t, int over) { t.setGravity(Gravity.CENTER); t.setPadding(0, d(over), 0, 0); k.addView(t); }

    private void hilsen() {
        String navn = Lokalt.les(this).optString("fornavn"), hei = navn.isEmpty() ? "Hei!" : "Hei, " + navn + "!"; boolean tomt = !henter && igjen().isEmpty(); if (!tomt) { vignett(hei); return; }
        vignett = null; LinearLayout k = stortKort(); midt(k, tekst("☕", 96), 0); TextView h = tekst(hei, 66); h.setTextColor(ROD); midt(k, h, 18); midt(k, tekst("Du har sett det nyeste.", 38), 8); k.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout ned = new LinearLayout(this); ned.setBaselineAligned(false); ned.setGravity(Gravity.CENTER); knapp(ned, mork("Tilbake", 34, v -> finish()), 270); if (flere != null && !flere.isEmpty()) knapp(ned, lys("Flere nyheter", 42, v -> gaa(new Sted(LISTE))), 480); k.addView(ned, new LinearLayout.LayoutParams(-1, -2));
    }
    private FrameLayout vignett; private final Utsnitt[] felter = new Utsnitt[3]; private final Set<Plass> iVignett = new HashSet<>(); private TextView under; private long vignettStart; private long vignettTid; private static final long HILSENTID = 3300;
    /** Åpningen: bildene fra dagens saker glir inn, hilsenen kommer, og så begynner den første saken av seg selv. Et trykk hopper rett dit. */
    private void vignett(String hei) {
        if (vignett == null || !vignett.isAttachedToWindow()) {
            boolean st = staende(), hele = System.currentTimeMillis() - lager().getLong("vignett", 0) > 2 * 3600_000L; if (hele) lager().edit().putLong("vignett", System.currentTimeMillis()).apply(); /* er hun innom igjen med en gang, holder det med hilsenen */ int f0 = hele ? Vignett.DEKKER - 350 : 0; vignettTid = HILSENTID + f0; vignettStart = SystemClock.elapsedRealtime(); iVignett.clear(); vignett = new FrameLayout(this); vignett.setBackgroundColor(KinoActivity.NATT); LinearLayout tre = new LinearLayout(this); tre.setOrientation(st ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); int[] farge = {MenyActivity.KORALL, 0xFFFFC27A, 0xFF8A4A5E}; android.view.animation.Interpolator mykt = new android.view.animation.DecelerateInterpolator(2.2f);
            for (int i = 0; i < 3; i++) { FrameLayout f = new FrameLayout(this); f.setBackgroundColor(farge[i]); f.setClipChildren(true); Utsnitt u = felter[i] = new Utsnitt(this); u.setAlpha(0f); f.addView(u, new FrameLayout.LayoutParams(-1, -1)); LinearLayout.LayoutParams p = st ? new LinearLayout.LayoutParams(-1, 0, 1) : new LinearLayout.LayoutParams(0, -1, 1); if (i > 0) { if (st) p.topMargin = d(10); else p.leftMargin = d(10); } tre.addView(f, p);
                float langt = d(1300) * (i == 1 ? -1 : 1); if (st) f.setTranslationX(langt); else f.setTranslationY(langt); f.animate().translationX(0).translationY(0).setStartDelay(f0 + 130L * i).setDuration(900).setInterpolator(mykt); u.setScaleX(1.18f); u.setScaleY(1.18f); u.animate().scaleX(1).scaleY(1).setStartDelay(f0).setDuration(5200).setInterpolator(mykt); }
            vignett.addView(tre, new FrameLayout.LayoutParams(-1, -1));
            LinearLayout k = kol(); k.setGravity(Gravity.CENTER); k.setPadding(d(64), d(34), d(64), d(40)); k.setBackground(MenyActivity.flate(this, 0xFFFFFBF6, 44)); k.setElevation(d(16)); TextView h = tekst(hei, 78); h.setTextColor(ROD); h.setGravity(Gravity.CENTER); k.addView(h); under = tekst(forste ? "Dette er det viktigste i dag" : "Dette er nytt siden sist du var innom", 36); under.setGravity(Gravity.CENTER); under.setPadding(0, d(8), 0, 0); k.addView(under);
            View strek = new View(this); strek.setBackground(MenyActivity.flate(this, MenyActivity.KORALL, 6)); LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, d(10)); sp.topMargin = d(24); k.addView(strek, sp); strek.setPivotX(0); strek.setScaleX(0); strek.animate().scaleX(1).setStartDelay(f0 + 1000).setDuration(HILSENTID - 1100).setInterpolator(new android.view.animation.LinearInterpolator());
            FrameLayout.LayoutParams kp = new FrameLayout.LayoutParams(d(st ? 720 : 900), -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); kp.bottomMargin = d(64); vignett.addView(k, kp); k.setAlpha(0); k.setScaleX(.7f); k.setScaleY(.7f); k.animate().alpha(1).scaleX(1).scaleY(1).setStartDelay(f0 + 620).setDuration(520).setInterpolator(new android.view.animation.OvershootInterpolator(1.3f));
            under.setAlpha(0); under.animate().alpha(1).setStartDelay(f0 + 1050).setDuration(400); vignett.setOnClickListener(v -> { vignettStart = 0; videre(); }); if (hele) { Vignett v = new Vignett(this, () -> { }); v.setElevation(d(24)); v.setOutlineProvider(null); vignett.addView(v, new FrameLayout.LayoutParams(-1, -1)); } vis(vignett); hoved.postDelayed(this::videre, vignettTid); hoved.postDelayed(() -> { if (her.slag == HILSEN && under != null && vignett != null) under.setText("Henter det nyeste …"); }, vignettTid + 900);
        }
        for (Plass p : igjen()) if (p.bilde != null && iVignett.size() < 3 && iVignett.add(p)) { Utsnitt u = felter[new int[]{1, 0, 2}[iVignett.size() - 1]]; u.setImageBitmap(p.bilde); u.animate().alpha(1).setStartDelay(0).setDuration(450); } videre();
    }
    /** Går til den første saken når vignetten er ferdig og saken er klar. */
    private void videre() { if (isDestroyed() || her.slag != HILSEN || vignett == null || SystemClock.elapsedRealtime() - vignettStart < vignettTid - 30) return; List<Plass> l = igjen(); if (l.isEmpty() || l.get(0).tekst == null) return; vignett = null; neste(); View rot = ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0); rot.setAlpha(0); rot.animate().alpha(1).setDuration(420); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { vignett = null; super.onConfigurationChanged(k); }
    private void knapp(LinearLayout l, TextView t, int bredde) { t.setGravity(Gravity.CENTER); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(bredde), d(112)); p.setMargins(d(12), 0, d(12), 0); l.addView(t, p); }
    private void slutt() {
        LinearLayout k = stortKort(); midt(k, tekst("☕", 110), 0); TextView h = tekst("Nå er du oppdatert!", 70); h.setTextColor(ROD); midt(k, h, 10); midt(k, tekst("Det var det viktigste. Vil du lese mer?", 36), 10); k.addView(new Space(this), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout ned = new LinearLayout(this); ned.setBaselineAligned(false); ned.setGravity(Gravity.CENTER); knapp(ned, mork("Flere nyheter", 36, v -> gaa(new Sted(LISTE))), 370); knapp(ned, lys("Ferdig", 42, v -> finish()), 370); k.addView(ned, new LinearLayout.LayoutParams(-1, -2));
    }

    // --- én sak: bilde til venstre, hele teksten til høyre
    private void enkel() {
        Nyheter.Sak s = her.sak; JSONObject o = lest.get(s.lenke); if (o == null) Leser.hos(this).les(s.lenke, x -> { if (isDestroyed()) return; JSONObject y = x; if (y == null || !y.optBoolean("ok")) { if (y != null) Nyheter.merkLast(this, s.lenke); y = new JSONObject(); } lest.put(s.lenke, y); if (y.optBoolean("ok")) hentBilde(s, y, b -> { if (her.sak == s) tegn(); }); if (her.sak == s) tegn(); });
        o = lest.get(s.lenke); sak(s, o, bilder.get(s.lenke), "", null, false, null, null, null);
    }
    private void sak(Nyheter.Sak s, JSONObject o, Bitmap b, String merke, String kort, boolean ki, Runnable hele, String videre, Runnable neste) {
        boolean st = staende(), ok = o != null && o.optBoolean("ok"), harBilde = b != null || o == null || o.optString("bilde").startsWith("https://") || !s.bilde.isEmpty(); int bunn = getColor(R.color.bunn);
        LinearLayout rot = new LinearLayout(this); rot.setOrientation(st ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        if (harBilde) { Utsnitt u = new Utsnitt(this); u.setBackgroundColor(0xFFFFE3D6); if (b != null) u.setImageBitmap(b); rot.addView(u, st ? new LinearLayout.LayoutParams(-1, 0, 4) : new LinearLayout.LayoutParams(0, -1, 46)); }
        LinearLayout h = kol(); h.setPadding(d(harBilde ? 44 : 110), d(32), d(harBilde ? 36 : 110), d(32)); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.addView(dus(merke, 28), new LinearLayout.LayoutParams(0, -2, 1)); TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> onBackPressed()); topp.addView(til); h.addView(topp);
        rull = new ScrollView(this); rull.setVerticalScrollBarEnabled(false); rull.setOverScrollMode(View.OVER_SCROLL_NEVER); LinearLayout t = kol(); t.setPadding(0, d(22), d(6), d(70)); rull.addView(t);
        TextView over = tekst(pent(ok ? o.optString("tittel") : s.tittel), 42); over.setLineSpacing(0, .96f); t.addView(over);
        TextView hvem = tekst(s.kilde + ", " + Nyheter.naar(s.tid), 22); hvem.setTextColor(ROD); hvem.setPadding(0, d(12), 0, 0); t.addView(hvem);
        if (o == null) { TextView v = dus("Henter …", 30); v.setPadding(0, d(26), 0, 0); t.addView(v); } else if (!ok) { TextView v = tekst("Denne saken går det ikke an å lese her.\n\nTrykk på Tilbake for å lese noe annet.", 32); v.setPadding(0, d(26), 0, 0); t.addView(v); }
        else if (kort != null) { TextView i = tekst(pent(kort), 32); i.setLineSpacing(0, 1.14f); i.setPadding(0, d(18), 0, 0); t.addView(i); if (ki) { TextView x = dus("Kort fortalt av KI", 20); x.setPadding(0, d(14), 0, 0); t.addView(x); } }
        else { String ing = o.optString("ingress"); if (!ing.isEmpty()) { TextView i = tekst(pent(ing), 30); i.setLineSpacing(0, 1.12f); i.setPadding(0, d(16), 0, 0); t.addView(i); } brodtekst(t, o.optString("html")); String bt = o.optString("bildetekst"); if (!bt.isEmpty() && harBilde) { TextView x = dus("Bildet øverst: " + bt, 21); x.setPadding(0, d(26), 0, 0); t.addView(x); } }
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1); rp.topMargin = d(6); h.addView(new Pil(rull, false, bunn, 0, false), rp); int til2 = her.rull; if (til2 > 0) { ScrollView r = rull; r.post(() -> r.scrollTo(0, til2)); }
        if (neste != null) { LinearLayout ned = new LinearLayout(this); ned.setBaselineAligned(false); ned.setPadding(0, d(16), 0, 0); if (hele != null) { TextView m = mork("Les hele saken", 28, v -> hele.run()); m.setPadding(d(12), 0, d(12), 0); m.setGravity(Gravity.CENTER); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, d(108), 1); p.rightMargin = d(18); ned.addView(m, p); } TextView n = lys(videre, 38, v -> neste.run()); n.setPadding(d(16), 0, d(16), 0); n.setGravity(Gravity.CENTER); ned.addView(n, new LinearLayout.LayoutParams(0, d(108), 1)); h.addView(ned); }
        rot.addView(h, st ? new LinearLayout.LayoutParams(-1, 0, 7) : new LinearLayout.LayoutParams(0, -1, 54)); vis(rot);
    }
    private static String pent(String s) { return s.replace("– ", "–\u00a0").replaceAll("\\s+$", ""); }
    private static final Pattern DEL = Pattern.compile("<(p|h[1-6]|li|figcaption|footer)\\b[^>]*>(.*?)</\\1>|<img\\b[^>]*?\\bsrc=\"(https://[^\"]+)\"[^>]*>|<(/?)blockquote\\b[^>]*>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    /** Artikkelen er alt renset for reklame og skript. Her tegnes avsnitt, mellomtitler, lister, sitater og bilder rett på skjermen. */
    private void brodtekst(LinearLayout t, String html) {
        Matcher m = DEL.matcher(html); boolean sitat = false; int bredt = 0;
        while (m.find()) {
            if (m.group(3) != null) { if (bredt++ > 5) continue; String u = m.group(3).replace("&amp;", "&"); Utsnitt i = new Utsnitt(this); i.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 24)); i.setClipToOutline(true); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, d(360)); p.topMargin = d(28); t.addView(i, p); if (!bak.isShutdown()) bak.execute(() -> { Bitmap b = Nyheter.bilde(u, 640); hoved.post(() -> { if (b == null) i.setVisibility(View.GONE); else i.setImageBitmap(b); }); }); continue; }
            if (m.group(1) == null) { sitat = m.group(4).isEmpty(); continue; }
            String slag = m.group(1).toLowerCase(Locale.ROOT), x = Html.fromHtml(m.group(2).replaceAll("(?i)<img[^>]*>", ""), Html.FROM_HTML_MODE_COMPACT).toString().replace('\ufffc', ' ').trim(); if (x.isEmpty()) continue;
            boolean over = slag.startsWith("h"), lite = slag.equals("figcaption") || slag.equals("footer"); TextView v = lite ? dus(x, 22) : tekst(pent(slag.equals("li") ? "•  " + x : x), over ? 33 : sitat ? 31 : 28); if (!over && !lite && !sitat) v.setTypeface(Typeface.create(v.getTypeface(), 600, false)); if (sitat && !lite) v.setTextColor(ROD); v.setLineSpacing(0, over ? 1 : 1.2f); v.setPadding(sitat ? d(26) : 0, d(over ? 34 : lite ? 8 : slag.equals("li") ? 12 : 22), 0, 0); t.addView(v);
        }
    }

    // --- alt det andre, som kort hun kan trykke på
    private void visListe() {
        LinearLayout rot = ramme("Flere nyheter", null); rull = new ScrollView(this); rull.setVerticalScrollBarEnabled(false); rull.setOverScrollMode(View.OVER_SCROLL_NEVER); rull.setClipToPadding(false); LinearLayout l = kol(); l.setPadding(0, d(6), 0, d(90)); rull.addView(l); List<Nyheter.Sak> e = flere; int kol = staende() ? 1 : 2; int[] n = {0}; int til = her.rull;
        Runnable fyll = () -> { for (int r = 0; r < 6 && n[0] < e.size(); r++) { LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false); for (int k = 0; k < kol; k++) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, d(232), 1); p.setMargins(d(10), d(10), d(10), d(10)); rad.addView(n[0] < e.size() ? sakskort(e.get(n[0]++)) : new Space(this), p); } l.addView(rad); } };
        fyll.run(); while (n[0] < e.size() && n[0] / kol * d(252) < til + d(1400)) fyll.run(); ScrollView s = rull; s.setOnScrollChangeListener((v, x, y, a, c) -> { if (n[0] < e.size() && l.getHeight() - s.getHeight() - y < d(900)) fyll.run(); }); if (til > 0) s.post(() -> s.scrollTo(0, til));
        rot.addView(new Pil(rull, false, getColor(R.color.bunn), 0, true), new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    private View sakskort(Nyheter.Sak s) {
        boolean lest = Nyheter.lest(this, s.lenke); LinearLayout k = kort(); k.setOrientation(LinearLayout.HORIZONTAL); k.setClipToOutline(true); k.setClipChildren(true); String kjent = Nyheter.kjentBilde(s);
        if (kjent == null || !kjent.isEmpty()) { Utsnitt i = new Utsnitt(this); i.setBackgroundColor(0xFFFFE3D6); if (lest) MenyActivity.ferdig(i); k.addView(i, new LinearLayout.LayoutParams(0, -1, 2)); Bitmap alt = kjent == null ? null : Nyheter.iMinnet(kjent); if (alt != null) i.setImageBitmap(alt); else if (!bak.isShutdown()) bak.execute(() -> { String u = Nyheter.finnBilde(s); Bitmap b = u.isEmpty() ? null : Nyheter.kortBilde(u); hoved.post(() -> { if (b == null) i.setVisibility(View.GONE); else i.setImageBitmap(b); }); }); }
        LinearLayout h = kol(); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(d(24), d(14), d(22), d(14)); TextView t = tekst(pent(s.tittel), 28); t.setMaxLines(4); t.setEllipsize(TextUtils.TruncateAt.END); t.setLineSpacing(0, .96f); h.addView(t); TextView u = dus(s.kilde + ", " + (lest ? "lest" : Nyheter.naar(s.tid)), 21); u.setPadding(0, d(10), 0, 0); h.addView(u); if (lest) { t.setTextColor(0xFF7D6972); k.setElevation(0); k.setBackground(MenyActivity.flate(this, 0xFFF6EADF, 32)); } k.addView(h, new LinearLayout.LayoutParams(0, -1, 3));
        k.setOnClickListener(v -> { apne(s); }); return k;
    }
}
