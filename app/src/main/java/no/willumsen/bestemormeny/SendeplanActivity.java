package no.willumsen.bestemormeny;

import android.content.Context;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONException;

/** «Hva går på TV?»: kanalene hun har på TV-en, ved siden av hverandre som i avisa. I dag og tre dager fram, med beskjed når noe begynner. */
public class SendeplanActivity extends Side {
    private static final long FERSKT = 12 * 3600_000L, FRISK_MS = 60_000L; private static final int MAKS = 4_000_000;
    private final ExecutorService bak = Executors.newFixedThreadPool(2); private final Map<LocalDate, List<List<Sendeplan.Sending>>> dager = new HashMap<>(); private final Set<LocalDate> henter = new HashSet<>();
    private LocalDate valgt; private boolean hele; private Sendeplan.Sending aapen; private ScrollView rull; private int plass;
    private final Runnable frisk = new Runnable() { @Override public void run() { if (aapen == null && valgt != null && valgt.equals(Sendeplan.idag(naa()))) tegn(); hoved.postDelayed(this, FRISK_MS); } };
    private static LocalDateTime naa() { return LocalDateTime.now(Kalender.NORGE); }
    private static File fil(Context c, LocalDate d) { File m = new File(c.getFilesDir(), "sendeplan"); m.mkdirs(); return new File(m, d + ".json"); }

    @Override protected void onResume() { LocalDate i = Sendeplan.idag(naa()); if (valgt == null || valgt.isBefore(i)) { valgt = i; aapen = null; plass = 0; } super.onResume(); hoved.removeCallbacks(frisk); hoved.postDelayed(frisk, FRISK_MS); hent(valgt); }
    @Override protected void onPause() { hoved.removeCallbacks(frisk); super.onPause(); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }
    @Override public void onBackPressed() { if (aapen != null) { aapen = null; tegn(); } else super.onBackPressed(); }

    /** Først det som er lagret, så nytt hvis det er gammelt. Uten nett står det gamle. */
    private void hent(LocalDate d) {
        if (!henter.add(d)) return; bak.execute(() -> {
            File f = fil(this, d); List<List<Sendeplan.Sending>> l = les(f); if (l != null) ferdig(d, l, false);
            if (l == null || System.currentTimeMillis() - f.lastModified() > FERSKT) try { String k = Sendeplan.kort(new String(Nyheter.last(Sendeplan.adresse(d), MAKS), StandardCharsets.UTF_8)); List<List<Sendeplan.Sending>> ny = Sendeplan.tolk(k); boolean noe = false; for (List<?> x : ny) noe |= !x.isEmpty(); if (!noe) throw new IOException("ingen programmer"); File t = new File(f.getPath() + ".ny"); Files.write(t.toPath(), k.getBytes(StandardCharsets.UTF_8)); Files.move(t.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); rydd(f.getParentFile()); l = ny; }
            catch (IOException | JSONException | RuntimeException e) { android.util.Log.w("Meny", "Sendeplan: " + e.getMessage()); }
            ferdig(d, l, true);
        });
    }
    private static List<List<Sendeplan.Sending>> les(File f) { try { return f.isFile() ? Sendeplan.tolk(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)) : null; } catch (IOException | JSONException e) { return null; } }
    private static void rydd(File m) { File[] l = m.listFiles(); String grense = LocalDate.now(Kalender.NORGE).minusDays(1) + ".json"; if (l != null) for (File x : l) if (x.getName().compareTo(grense) < 0) x.delete(); }
    private void ferdig(LocalDate d, List<List<Sendeplan.Sending>> l, boolean slutt) { hoved.post(() -> { if (isDestroyed()) return; if (slutt) henter.remove(d); if (l != null) dager.put(d, l); if (d.equals(valgt) && aapen == null) tegn(); }); }

    private String navn(LocalDate d, LocalDate idag) { return d.equals(idag) ? "I dag" : d.equals(idag.plusDays(1)) ? "I morgen" : Kalender.stor(Kalender.dag(d)); }
    private View dagvalg(LocalDate idag) {
        LinearLayout l = new LinearLayout(this); for (int i = 0; i < Sendeplan.DAGER; i++) { LocalDate d = idag.plusDays(i); boolean paa = d.equals(valgt); TextView t = mork(navn(d, idag), 28, v -> { if (d.equals(valgt)) return; valgt = d; hele = false; plass = 0; tegn(); hent(d); }); t.setPadding(d(24), 0, d(24), 0); if (!paa) { t.setTextColor(MenyActivity.PLOMME); t.setBackground(MenyActivity.flate(this, 0xFFFFFFFF, 24)); } t.setSelected(paa); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); if (i > 0) p.leftMargin = d(12); l.addView(t, p); } return l;
    }
    /** Logoen til kanalen. TVNorge sin er bare en N, så der står navnet ved siden av. */
    private View logo(int k, int hoyde) { LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER); TextView t = tekst(Sendeplan.NAVN[k], 28); t.setGravity(Gravity.CENTER); l.addView(t, new LinearLayout.LayoutParams(-2, -2)); String a = Oppsett.les(this).logoer.get(Sendeplan.NAVN[k]); Logo.paa(t, a, d(k == 3 ? hoyde * .7f : hoyde), bak); if (k == 4 && a != null) { TextView n = tekst(Sendeplan.NAVN[k], 22); n.setPadding(d(8), 0, 0, 0); l.addView(n); } l.setContentDescription(Sendeplan.NAVN[k]); return l; }

    @Override void tegn() {
        if (aapen != null) { program(aapen); return; } if (rull != null && rull.isAttachedToWindow()) plass = rull.getScrollY(); LocalDateTime na = naa(); LocalDate idag = Sendeplan.idag(na); LinearLayout rot = ramme("På TV", staende() ? null : dagvalg(idag)); if (staende()) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.topMargin = d(14); rot.addView(dagvalg(idag), p); }
        List<List<Sendeplan.Sending>> l = dager.get(valgt); rull = null;
        if (l == null) { boolean h = henter.contains(valgt); LinearLayout m = kol(); m.setGravity(Gravity.CENTER); TextView t = dus(h ? "Henter programmene …" : "Fikk ikke hentet programmene akkurat nå.", 34); t.setGravity(Gravity.CENTER); m.addView(t); if (!h) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(100)); p.topMargin = d(28); m.addView(lys("Prøv igjen", 34, v -> { hent(valgt); tegn(); }), p); } rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); return; }
        LinearLayout topp = new LinearLayout(this), kolonner = new LinearLayout(this), inni = kol(); LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, d(78)); tp.topMargin = d(14); rot.addView(topp, tp);
        if (!valgt.equals(idag) && !hele) { TextView t = hvit("Vis også tidligere på dagen", 25, v -> { hele = true; plass = 0; rull = null; tegn(); }); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, d(68)); p.setMargins(d(5), 0, d(5), d(8)); inni.addView(t, p); }
        for (int k = 0; k < Sendeplan.KANALER.length; k++) {
            FrameLayout f = new FrameLayout(this); f.setBackground(MenyActivity.kort(this)); f.addView(logo(k, 48), new FrameLayout.LayoutParams(-1, -1)); LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(0, -1, 1); fp.setMargins(d(5), 0, d(5), 0); topp.addView(f, fp);
            LinearLayout s = kol(); List<Sendeplan.Sending> u = Sendeplan.utvalg(l.get(k), valgt, na, hele); for (Sendeplan.Sending x : u) s.addView(rute(x, na), lp(-1, -2, 0, 5)); if (u.isEmpty()) { TextView t = dus("Ingen programmer", 20); t.setGravity(Gravity.CENTER); t.setPadding(0, d(20), 0, 0); s.addView(t); } kolonner.addView(s, new LinearLayout.LayoutParams(0, -2, 1));
        }
        inni.addView(kolonner, new LinearLayout.LayoutParams(-1, -2)); inni.setPadding(0, d(6), 0, d(110)); rull = new ScrollView(this); rull.setVerticalScrollBarEnabled(false); rull.addView(inni); rot.addView(new Pil(rull, false, getColor(R.color.bunn), d(6), true), new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); ScrollView r = rull; int y = plass; if (y > 0) r.post(() -> r.scrollTo(0, y));
    }
    private static String kl(LocalDateTime t) { return String.format(Locale.ROOT, "%02d.%02d", t.getHour(), t.getMinute()); }
    /** Det som går nå er mørkt, med en strek som viser hvor langt det er kommet. Det skal synes med en gang. */
    private View rute(Sendeplan.Sending x, LocalDateTime na) {
        boolean naa = x.naa(na), bjelle = Beskjed.har(this, x); LinearLayout v = kol(); v.setBackground(MenyActivity.flate(this, naa ? MenyActivity.PLOMME : bjelle ? 0xFFFFE3B8 : 0xFFFFFFFF, 20)); v.setPadding(d(14), d(9), d(12), d(11)); TextView a = tekst(naa ? "NÅ  til " + kl(x.til) : kl(x.fra) + (bjelle ? " 🔔" : ""), 20), b = tekst(x.tittel, 23); a.setTextColor(ROD); a.setIncludeFontPadding(false); b.setLineSpacing(0, .95f); b.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL); v.addView(a); v.addView(b); if (naa) { a.setTextColor(0xFFFFB3A6); b.setTextColor(0xFFFFFFFF); android.text.SpannableString s = new android.text.SpannableString(a.getText()); s.setSpan(new android.text.style.ForegroundColorSpan(MenyActivity.KORALL), 0, 2, 0); s.setSpan(new android.text.style.RelativeSizeSpan(1.2f), 0, 2, 0); a.setText(s); v.addView(framdrift(x, na), framdriftPlass()); } v.setContentDescription(x.navn() + ", " + a.getText() + ": " + x.tittel); v.setOnClickListener(y -> { plass = rull == null ? 0 : rull.getScrollY(); aapen = x; tegn(); }); return v;
    }
    private LinearLayout.LayoutParams framdriftPlass() { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, d(9)); p.topMargin = d(9); return p; }
    private View framdrift(Sendeplan.Sending x, LocalDateTime na) {
        float del = Math.max(.04f, Math.min(1, Duration.between(x.fra, na).getSeconds() / (float) Math.max(1, Duration.between(x.fra, x.til).getSeconds()))); LinearLayout l = new LinearLayout(this); android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(), h = new android.graphics.drawable.GradientDrawable(); g.setColor(0x55FFFFFF); h.setColor(MenyActivity.KORALL); g.setCornerRadius(d(5)); h.setCornerRadius(d(5)); l.setBackground(g); View f = new View(this); f.setBackground(h); l.addView(f, new LinearLayout.LayoutParams(0, -1, del)); l.addView(new Space(this), new LinearLayout.LayoutParams(0, -1, 1 - del)); return l;
    }
    private void program(Sendeplan.Sending x) {
        LocalDateTime na = naa(); LinearLayout rot = ramme(x.tittel, null), k = kort(), h = new LinearLayout(this); ((TextView) ((ViewGroup) rot.getChildAt(0)).getChildAt(0)).setAutoSizeTextTypeUniformWithConfiguration(24, 44, 1, android.util.TypedValue.COMPLEX_UNIT_SP); h.setGravity(Gravity.CENTER_VERTICAL); h.addView(logo(x.kanal, 60)); LocalDate dag = x.fra.toLocalDate(); String naar = dag.equals(na.toLocalDate()) ? "I dag" : dag.equals(na.toLocalDate().plusDays(1)) ? "I morgen" : Kalender.stor(Kalender.dag(dag)); TextView t = tekst(naar + " " + kl(x.fra) + "–" + kl(x.til), 34); t.setTextColor(ROD); t.setPadding(d(24), 0, 0, 0); h.addView(t);
        TextView o = tekst(x.om.isEmpty() ? "Det står ikke noe mer om dette programmet." : x.om, 32); o.setLineSpacing(0, 1.12f); o.setPadding(0, d(22), 0, 0); k.setPadding(d(40), d(34), d(40), d(34)); k.addView(h); k.addView(o); ScrollView s = new ScrollView(this); s.setVerticalScrollBarEnabled(false); s.setClipToPadding(false); s.setPadding(d(4), d(20), d(4), d(20)); s.addView(k); rot.addView(new Pil(s, false, getColor(R.color.bunn), d(18), true), new LinearLayout.LayoutParams(-1, 0, 1));
        TextView b = null; if (x.naa(na)) { String id = nrk(x.kanal); if (id != null) b = lys("Se på det nå", 40, v -> { Nrk.Program p = new Nrk.Program(); p.type = "kanal"; p.id = id; p.tittel = x.navn(); p.under = x.tittel; KinoActivity.spill(this, p); }); }
        else if (x.fra.isAfter(na)) { boolean har = Beskjed.har(this, x); b = har ? mork("Ikke gi meg beskjed likevel", 36, v -> { Beskjed.sett(this, x, false); tegn(); }) : lys("🔔 Gi meg beskjed når det begynner", 38, v -> { Beskjed.sett(this, x, true); tegn(); }); if (har) { TextView m = tekst("🔔 Du får beskjed fem minutter før", 30); m.setGravity(Gravity.CENTER); m.setPadding(0, 0, 0, d(14)); rot.addView(m); } }
        if (x.naa(na)) { LinearLayout.LayoutParams p = framdriftPlass(); p.height = d(14); p.topMargin = d(26); View f = framdrift(x, na); ((android.graphics.drawable.GradientDrawable) f.getBackground()).setColor(0xFFF0DDD0); k.addView(f, 1, p); t.setText("Nå, til " + kl(x.til)); }
        if (b != null) { b.setGravity(Gravity.CENTER); rot.addView(b, new LinearLayout.LayoutParams(-1, d(116))); } else if (x.naa(na)) { TextView m = tekst("Går nå. Slå på " + x.navn() + " med fjernkontrollen til TV-en.", 32); m.setGravity(Gravity.CENTER); m.setPadding(0, d(20), 0, d(30)); rot.addView(m); } vis(rot);
    }
    /** NRK-kanalene kan hun se her på nettbrettet. Null for TV 2 og TVNorge. */
    private String nrk(int k) { if (k > 2) return null; for (String id : Oppsett.les(this).kanaler) if (id.startsWith("nrk" + (k + 1))) return id; return null; }
}
