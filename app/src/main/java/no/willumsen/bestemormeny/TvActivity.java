package no.willumsen.bestemormeny;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** TV: forside, temaer og serier i samme stil som nyhetene. Seks kort om gangen, ingen rulling. */
public class TvActivity extends Skjerm {
    private int perSide = 6;
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newFixedThreadPool(4);
    private String visning, tittel; private int side = -1; private boolean henter = true, erSerie, hjem, lyd, musikk, video, igang;
    private List<Nrk.Program> liste = new ArrayList<>(); private final List<Nrk.Program> kanaler = new ArrayList<>(); private String nesteId = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        visning = getIntent().getStringExtra("visning"); if (visning == null) visning = "hjem";
        tittel = getIntent().getStringExtra("tittel"); if (tittel == null) tittel = "TV";
        igang = visning.startsWith("fortsett"); if (igang) perSide = 4; if (visning.equals("temaer")) perSide = 12; lyd = visning.equals("radio") || visning.equals("fortsettlyd") || visning.startsWith("podkast:") || visning.startsWith("radiotema"); musikk = visning.equals("musikk"); video = visning.startsWith("videotema:");
        erSerie = visning.startsWith("serie:") || visning.startsWith("podkast:"); hjem = visning.equals("hjem") || visning.equals("radio");
        if (b != null) { side = b.getInt("side", -1); hylle = b.getInt("hylle"); hylleside = b.getInt("hylleside"); }
        hent();
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("side", side); b.putInt("hylle", hylle); b.putInt("hylleside", hylleside); }
    /** Hyllene i et tema, til venstre. Da slipper hun å bla gjennom hundrevis av programmer. */
    private LinkedHashMap<String, List<Nrk.Program>> hyller = new LinkedHashMap<>(); private int hylle, hylleside; private static final int HYLLER = 5;
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); if (SystemClock.elapsedRealtime() - hentet > 30 * 60_000L) { recreate(); return; } if (hjem) { hoved.removeCallbacks(frisk); hoved.postDelayed(frisk, 60_000L); } if (!lyd && !video && !musikk) bak.execute(() -> { if (Nrk.finnNeste(this)) hoved.post(() -> { if (isDestroyed()) return; if (igang) liste = Nrk.fortsett(this, false); if (erSerie) finnNeste(); tegn(); }); }); if (erSerie) finnNeste(); if (igang) { liste = Nrk.fortsett(this, lyd); if (liste.isEmpty()) { finish(); return; } } tegn(); }
    @Override protected void onPause() { hoved.removeCallbacks(frisk); KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }

    private void hent() {
        if (igang) { henter = false; side = Math.max(0, side); return; } // leses på nytt hver gang siden vises
        if (musikk) {
            liste = new ArrayList<>(Oppsett.les(this).musikk); Nrk.Program alt = new Nrk.Program(); alt.type = "spotify"; alt.tittel = "Søk selv"; alt.under = "Åpne Spotify"; liste.add(alt); henter = false; side = Math.max(0, side);
            for (Nrk.Program p : liste) if (!p.id.isEmpty()) bak.execute(() -> { try {
                org.json.JSONObject o = new org.json.JSONObject(new String(Nyheter.last("https://open.spotify.com/oembed?url=https%3A%2F%2Fopen.spotify.com%2F" + p.id.replace("/", "%2F"), 100_000), java.nio.charset.StandardCharsets.UTF_8));
                p.bilde = o.optString("thumbnail_url"); if (p.tittel.isEmpty()) p.tittel = o.optString("title"); hoved.post(this::tegn);
            } catch (Exception e) { android.util.Log.w("Meny", "Spotify-bilde: " + e.getMessage()); } });
            return;
        }
        if (visning.equals("temaer") || visning.equals("radiotemaer")) {
            List<Nrk.Program> egne = lyd ? new ArrayList<>() : Nrk.fortsett(this, false); if (!egne.isEmpty()) { Nrk.Program p = new Nrk.Program(); p.type = "fortsett"; p.id = "mine"; p.tittel = "Programmene dine"; p.bilde = egne.get(0).bilde; liste.add(p); }
            if (!lyd) bak.execute(() -> { try { List<Nrk.Program> a = Nrk.aktuelt(this); hoved.post(() -> { if (isDestroyed()) return; liste.addAll(egne.isEmpty() ? 0 : 1, a); tegn(); }); } catch (Exception e) { android.util.Log.w("Meny", "Aktuelt: " + e.getMessage()); } });
            for (String[] t : lyd ? Nrk.RADIOTEMAER : Nrk.TEMAER) { Nrk.Program p = new Nrk.Program(); p.type = lyd ? "radiotema" : "tema"; p.id = t[0]; p.tittel = t[1]; liste.add(p); }
            henter = false; side = Math.max(0, side);
            for (Nrk.Program p : new ArrayList<>(liste)) if (!p.type.equals("fortsett")) bak.execute(() -> { try { List<Nrk.Program> l = lyd ? Nrk.podkaster(this, p.id) : Nrk.side(this, p.id); if (!l.isEmpty()) { p.bilde = l.get(0).bilde; hoved.post(this::tegn); } } catch (Exception ignorert) { } });
            return;
        }
        if (hjem) hentKanaler();
        bak.execute(() -> {
            List<Nrk.Program> r = new ArrayList<>(); String navn = tittel; int start = 0;
            try {
                if (video) { List<Oppsett.Video> v = Oppsett.les(this).video; int i = Integer.parseInt(visning.substring(10)); if (i < v.size()) r = YtActivity.hent(v.get(i).kilder); }
                else if (erSerie) { Nrk.Serie s = lyd ? Nrk.podkast(this, visning.substring(8)) : Nrk.serie(this, visning.substring(6)); r = s.episoder; if (!s.tittel.isEmpty()) navn = s.tittel; start = s.forsteSiste; }
                else if (lyd && hjem) { Set<String> har = new HashSet<>(); for (String[] t : Nrk.RADIOTEMAER) if (!t[0].equals("sport")) for (Nrk.Program x : Nrk.podkaster(this, t[0])) if (har.add(x.id)) r.add(x); }
                else if (lyd) r = Nrk.podkaster(this, visning.substring(10));
                else if (!hjem && !visning.contains("#")) { hyller = Nrk.hyller(this, visning.substring(5)); r = hyller.isEmpty() ? Nrk.side(this, visning.substring(5)) : new ArrayList<>(hyller.values()).get(Math.min(hylle, hyller.size() - 1)); }
                else r = Nrk.side(this, hjem ? "frontpage" : visning.substring(5));
            } catch (Exception e) { android.util.Log.w("Meny", "NRK svarte ikke: " + e.getMessage()); }
            final List<Nrk.Program> ferdig = r; final String n = navn; final int st = start;
            hoved.post(() -> { if (isDestroyed()) return; henter = false; liste = ferdig; tittel = n; int m = erSerie ? finnNeste() : -1; if (side < 0) side = (m >= 0 ? m : st) / perSide; tegn(); });
        });
    }
    private void hentKanaler() { bak.execute(() -> { List<Nrk.Program> k = new ArrayList<>(); for (String id : lyd ? Oppsett.les(this).radiokanaler : Oppsett.les(this).kanaler) k.add(lyd ? Nrk.radio(this, id) : Nrk.kanal(this, id)); hoved.post(() -> { kanaler.clear(); kanaler.addAll(k); tegn(); }); });}
    /** Hvert minutt: strekene flyttes, og neste program hentes når ett er slutt. Er hele siden gammel når hun kommer tilbake, hentes alt på nytt. */
    private long hentet = SystemClock.elapsedRealtime();
    private final Runnable frisk = new Runnable() { @Override public void run() {
        long na = System.currentTimeMillis(); boolean nytt = lyd ? ++runder % 5 == 0 : false; for (Nrk.Program p : kanaler) if (!lyd && (p.slutt == 0 || p.slutt <= na)) nytt = true;
        if (nytt) hentKanaler(); else for (Runnable r : live) r.run(); hoved.postDelayed(this, 60_000L); } };
    private int runder;
    /** Episoden hun skal se nå: den hun er midt i, eller den etter siste ferdige. */
    private int finnNeste() {
        nesteId = ""; long sist = 0; int r = -1;
        SharedPreferences p = Nrk.lager(this, lyd);
        for (int i = 0; i < liste.size(); i++) try {
            String s = p.getString(liste.get(i).id, null); if (s == null) continue; org.json.JSONObject o = new org.json.JSONObject(s);
            if (o.optLong("tid") > sist) { sist = o.optLong("tid"); r = o.optBoolean("ferdig") ? Math.min(i + 1, liste.size() - 1) : i; }
        } catch (org.json.JSONException ignorert) { }
        if (r >= 0) nesteId = liste.get(r).id;
        return r;
    }

    // Siden tegnes ikke på nytt mens hun trykker, ellers blir trykket borte.
    private boolean nede, utsatt;
    @Override public boolean dispatchTouchEvent(MotionEvent e) { int a = e.getActionMasked(); nede = a != MotionEvent.ACTION_UP && a != MotionEvent.ACTION_CANCEL; boolean r = super.dispatchTouchEvent(e); if (!nede && utsatt) { utsatt = false; hoved.postDelayed(() -> { if (!isDestroyed()) tegn(); }, 200); } return r; }
    private void tegn() {
        if (nede) { utsatt = true; return; }
        LinearLayout rot = kol(); int l = d(32); rot.setPadding(l, d(26), l, d(14));
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL);
        live.clear(); TextView navn = tekst(hjem && !lyd ? "Se på TV" : hyller.size() > 1 && hylle < hyller.size() ? tittel + ": " + new ArrayList<>(hyller.keySet()).get(hylle) : tittel, 46); navn.setPadding(d(14), 0, d(16), 0); navn.setMaxLines(1); navn.setEllipsize(TextUtils.TruncateAt.END);
        topp.addView(navn, new LinearLayout.LayoutParams(0, -2, 1));
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> finish());
        topp.addView(til);
        rot.addView(topp);

        int s = Math.max(0, side), sider;
        List<Nrk.Program> visListe = liste;
        if (hjem) {
            List<Nrk.Program> f = Nrk.fortsett(this, lyd);
            if (lyd && !f.isEmpty()) { visListe = new ArrayList<>(f); visListe.addAll(liste); }
            sider = lyd ? 1 + (visListe.size() + perSide - 1) / perSide : 1; // resten av TV-programmene ligger under Alle programmer s = Math.min(s, sider - 1);
            if (s == 0) {
                if (lyd) { rot.addView(skille("Direkte nå")); rot.addView(rad(kanaler, 0, 3), new LinearLayout.LayoutParams(-1, 0, 1)); rot.addView(rad(kanaler, 3, 3), new LinearLayout.LayoutParams(-1, 0, 1)); }
                else rot.addView(forside(f), new LinearLayout.LayoutParams(-1, 0, 1));
            } else rutenett(rot, visListe, (s - 1) * perSide);
        } else {
            sider = Math.max(1, (liste.size() + perSide - 1) / perSide); s = Math.min(s, sider - 1);
            if (liste.isEmpty()) { TextView t = tekst(henter ? (video ? "Henter videoer …" : "Henter program …") : "Fikk ikke kontakt akkurat nå. Prøv igjen litt senere.", 34); t.setGravity(Gravity.CENTER); rot.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); }
            else if (hyller.size() > 1) { LinearLayout m = new LinearLayout(this), h = kol(); m.setClipChildren(false); m.addView(hyllevalg(), new LinearLayout.LayoutParams(d(272), -1)); rutenett(h, visListe, s * perSide); m.addView(h, new LinearLayout.LayoutParams(0, -1, 1)); rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1)); }
            else rutenett(rot, visListe, s * perSide);
        }
        final int naa = s;
        FrameLayout bunn = new FrameLayout(this); bunn.setPadding(d(12), d(4), d(12), 0);
        TextView forrige = MenyActivity.pille(this, "Forrige", 30, R.drawable.tilbake), neste = MenyActivity.pille(this, "Neste", 30, 0);
        neste.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.fram, 0); neste.setPadding(d(34), 0, d(28), 0);
        forrige.setOnClickListener(v -> { side = naa - 1; tegn(); }); neste.setOnClickListener(v -> { side = naa + 1; tegn(); });
        if (s > 0) bunn.addView(forrige, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL));
        if (s < sider - 1) bunn.addView(neste, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        if (hjem) {
            if (!lyd) {
                LinearLayout k = new LinearLayout(this); k.setClipChildren(false); int egne = Nrk.fortsett(this, false).size();
                if (egne > 1) { // ett alene står alt stort øverst
                    LinearLayout m = knapp("Programmene dine", R.drawable.merke, MenyActivity.PLOMME); TextView n = tekst(String.valueOf(egne), 32); n.setTextColor(MenyActivity.PLOMME); n.setGravity(Gravity.CENTER); n.setMinWidth(d(56)); n.setPadding(d(14), d(2), d(14), d(2)); n.setBackground(MenyActivity.flate(this, Color.WHITE, 26)); m.addView(n);
                    m.setContentDescription("Programmene dine, " + egne); m.setOnClickListener(v -> startActivity(new Intent(this, TvActivity.class).putExtra("visning", "fortsett").putExtra("tittel", "Programmene dine"))); k.addView(m, marg(1));
                }
                LinearLayout a = knapp("Alle programmer", R.drawable.rutenett, MenyActivity.PLOMME); a.setOnClickListener(v -> startActivity(new Intent(this, TvActivity.class).putExtra("visning", "temaer").putExtra("tittel", "Alle programmer"))); k.addView(a, marg(1));
                bunn.setPadding(0, 0, 0, d(4)); bunn.setClipChildren(false); bunn.addView(k, new FrameLayout.LayoutParams(-1, d(116)));
            } else {
            TextView t = MenyActivity.pille(this, "Alle podkaster", 30, R.drawable.rutenett); t.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 36));
            t.setOnClickListener(v -> startActivity(new Intent(this, TvActivity.class).putExtra("visning", "radiotemaer").putExtra("tittel", "Alle podkaster")));
            LinearLayout m = new LinearLayout(this); int antall = Nrk.fortsett(this, lyd).size();
            if (antall > (lyd ? 0 : 2) && s == 0) { TextView x = MenyActivity.pille(this, (lyd ? "Fortsett å høre (" : "Fortsett å se (") + antall + ")", 30, 0); x.setOnClickListener(v -> startActivity(new Intent(this, TvActivity.class).putExtra("visning", lyd ? "fortsettlyd" : "fortsett").putExtra("tittel", lyd ? "Fortsett å høre" : "Fortsett å se"))); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-2, -2); q.rightMargin = d(20); m.addView(x, q); }
            m.addView(t); bunn.addView(m, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            }
        } else if (sider > 1) bunn.addView(tekst("Side " + (s + 1) + " av " + sider, 26), new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        bunn.setMinimumHeight(d(76)); rot.addView(bunn);
        setContentView(rot); MenyActivity.rent(this);
    }
    private void rutenett(LinearLayout rot, List<Nrk.Program> p, int fra) {
        if (igang) { for (int i = 0; i < 2; i++) { LinearLayout r = new LinearLayout(this); r.setClipChildren(false); for (int k = fra + i * 2; k < fra + i * 2 + 2; k++) r.addView(k < p.size() ? stort(p.get(k)) : new Space(this), marg(1)); rot.addView(r, new LinearLayout.LayoutParams(-1, 0, 1)); } return; }
        if (perSide == 12) { for (int r = 0; r < 3; r++) rot.addView(rad(p, fra + r * 4, 4), new LinearLayout.LayoutParams(-1, 0, 1)); return; }
        for (int r = 0; r < 2; r++) rot.addView(rad(p, fra + r * 3, 3), new LinearLayout.LayoutParams(-1, 0, 1)); }
    private View hyllevalg() {
        LinearLayout v = kol(); List<String> n = new ArrayList<>(hyller.keySet()); boolean bla = n.size() > HYLLER + 1; int per = bla ? HYLLER : HYLLER + 1, sider = (n.size() + per - 1) / per; hylleside = Math.max(0, Math.min(hylleside, sider - 1));
        for (int k = 0; k < per; k++) { int nr = hylleside * per + k; LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, 0, 1); q.setMargins(d(10), d(8), d(10), d(8)); if (nr >= n.size()) { v.addView(new Space(this), q); continue; }
            boolean valgt = nr == hylle; TextView t = tekst(n.get(nr), 27); t.setGravity(Gravity.CENTER); t.setPadding(d(14), d(4), d(14), d(4)); t.setMaxLines(3); t.setEllipsize(TextUtils.TruncateAt.END); t.setLineSpacing(0, .92f); t.setAutoSizeTextTypeUniformWithConfiguration(19, 27, 1, android.util.TypedValue.COMPLEX_UNIT_SP); t.setBackground(valgt ? MenyActivity.flate(this, MenyActivity.PLOMME, 28) : MenyActivity.kort(this)); if (valgt) t.setTextColor(Color.WHITE); else t.setElevation(d(3)); t.setSelected(valgt);
            t.setOnClickListener(w -> { hylle = nr; side = 0; liste = hyller.get(n.get(nr)); hoved.post(this::tegn); }); v.addView(t, q); }
        if (bla) { LinearLayout r = new LinearLayout(this); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, 0, 1); q.setMargins(d(10), d(8), d(10), d(8));
            for (int ret : new int[]{-1, 1}) { if (ret < 0 ? hylleside == 0 : hylleside == sider - 1) continue; TextView t = tekst(ret < 0 ? "Forrige" : "Flere", 27); t.setGravity(Gravity.CENTER); t.setTextColor(0xFFB23A28); t.setBackground(MenyActivity.flate(this, 0xFFFFDDD3, 28)); t.setOnClickListener(w -> { hylleside += ret; hoved.post(this::tegn); }); LinearLayout.LayoutParams z = new LinearLayout.LayoutParams(0, -1, 1); if (r.getChildCount() > 0) z.leftMargin = d(8); r.addView(t, z); }
            v.addView(r, q); }
        return v;
    }
    private LinearLayout rad(List<Nrk.Program> p, int fra, int antall) {
        LinearLayout r = new LinearLayout(this); r.setClipChildren(false);
        for (int i = fra; i < fra + antall; i++) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1); lp.setMargins(d(10), d(8), d(10), d(8)); r.addView(i < p.size() ? kort(p.get(i)) : new Space(this), lp); }
        return r;
    }

    private LinearLayout.LayoutParams marg(float vekt) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, vekt); p.setMargins(d(10), d(8), d(10), d(8)); return p; }
    private LinearLayout ark() { LinearLayout v = kol(); v.setBackground(MenyActivity.kort(this)); v.setElevation(d(5)); v.setClipToOutline(true); v.setClipChildren(true); v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060); return v; }
    private ImageView bilde(String adr) {
        ImageView i = new ImageView(this); i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Bitmap alt = Nyheter.stortIMinnet(adr); if (alt != null) i.setImageBitmap(alt); else if (!adr.isEmpty()) bak.execute(() -> { Bitmap b = Nyheter.bilde(adr); if (b != null) hoved.post(() -> { i.setImageBitmap(b); i.setAlpha(0f); i.animate().alpha(1).setDuration(200); }); }); return i;
    }
    private LinearLayout strek(long sett, long sek) {
        LinearLayout s = new LinearLayout(this); s.setBackgroundColor(0xFFE6D3C6); View f = new View(this); f.setBackgroundColor(MenyActivity.KORALL);
        s.addView(f, new LinearLayout.LayoutParams(0, -1, Math.max(sett, sek / 40f))); s.addView(new Space(this), new LinearLayout.LayoutParams(0, -1, Math.max(0, sek - sett))); return s;
    }
    private final Set<String> spurt = new HashSet<>();
    private void finnNavn(Nrk.Program p) { if (!p.serie.isEmpty() && p.navn.isEmpty() && spurt.add(p.id)) bak.execute(() -> { if (Nrk.finnNavn(this, p, lyd)) hoved.post(() -> { if (!isDestroyed()) { if (igang) liste = Nrk.fortsett(this, lyd); tegn(); } }); }); }
    /** Det som endrer seg mens siden står framme: strekene for hvor langt sendingene er kommet. */
    private final List<Runnable> live = new ArrayList<>();
    private static String klokka(long t) { return java.time.Instant.ofEpochMilli(t).atZone(Kalender.NORGE).format(java.time.format.DateTimeFormatter.ofPattern("HH.mm")); }
    private static final int DUS_ = 0xFF6E5560, ROD = 0xFFC8202F;
    /** Forsiden: det hun holder på med stort til venstre, kanalene som liste til høyre. Har hun ikke begynt på noe, er første kanal stor. */
    private View forside(List<Nrk.Program> f) {
        LinearLayout r = new LinearLayout(this); r.setClipChildren(false); LinearLayout.LayoutParams rp = marg(.8f); rp.topMargin = d(18);
        List<Nrk.Program> k = new ArrayList<>(kanaler); Nrk.Program p = !f.isEmpty() ? f.get(0) : k.isEmpty() ? null : k.remove(0); r.addView(p == null ? new Space(this) : storst(p), rp);
        LinearLayout h = kol(); TextView t = tekst("Direkte nå", 34); t.setIncludeFontPadding(false); t.setPadding(d(18), 0, 0, d(4)); h.addView(t, new LinearLayout.LayoutParams(-1, d(48))); h.setPadding(0, d(10), 0, 0);
        for (Nrk.Program x : k) { LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, 0, 1); q.setMargins(d(10), d(8), d(10), d(8)); h.addView(kanal(x), q); }
        r.addView(h, new LinearLayout.LayoutParams(0, -1, 1)); return r;
    }
    private View storst(Nrk.Program p) {
        boolean direkte = p.type.equals("kanal"), startet = !direkte && p.sett > 0 && p.sek > 0; if (!direkte) finnNavn(p);
        LinearLayout v = ark();
        // Stripa øverst sier hva kortet er, knappen nederst hva som skjer når hun trykker.
        TextView stripe = tekst(direkte ? "Direkte nå" : "Fortsett å se", 34); stripe.setTextColor(Color.WHITE); stripe.setGravity(Gravity.CENTER_VERTICAL); stripe.setIncludeFontPadding(false); stripe.setPadding(d(28), 0, d(20), 0); stripe.setBackgroundColor(direkte ? ROD : MenyActivity.PLOMME); v.addView(stripe, new LinearLayout.LayoutParams(-1, d(66)));
        FrameLayout ramme = new FrameLayout(this); ramme.setBackgroundColor(0xFFF3E3D6); ramme.addView(bilde(p.bilde), new FrameLayout.LayoutParams(-1, -1)); v.addView(ramme, new LinearLayout.LayoutParams(-1, 0, 1));
        if (startet) v.addView(strek(p.sett, p.sek), new LinearLayout.LayoutParams(-1, d(20)));
        LinearLayout b = kol(), h = kol(); b.setPadding(d(26), d(14), d(26), d(20));
        boolean del = !direkte && !p.navn.isEmpty() && !p.tittel.startsWith(p.navn); String igjen = startet ? Nrk.minutter(Math.max(0, p.sek - p.sett)) + " igjen" : "";
        TextView o = tekst(direkte ? p.tittel : startet ? igjen : del ? p.tittel : "", 26); o.setMaxLines(1); o.setEllipsize(TextUtils.TruncateAt.END); o.setTextColor(direkte ? ROD : 0xFFB23A28); o.setIncludeFontPadding(false); TextView t = tekst(direkte ? sendes(p) : p.navn.isEmpty() ? p.tittel : p.navn, 34); t.setMaxLines(2); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); t.setLineSpacing(0, .95f); t.setGravity(Gravity.CENTER_VERTICAL); t.setAutoSizeTextTypeUniformWithConfiguration(25, 34, 1, android.util.TypedValue.COMPLEX_UNIT_SP); h.addView(t, new LinearLayout.LayoutParams(-1, d(76))); if (o.length() > 0) h.addView(o);
        b.addView(h, new LinearLayout.LayoutParams(-1, -2));
        // Den eneste oransje knappen i innholdet: oransje spiller av, mørk åpner en liste.
        LinearLayout s = knapp(direkte ? "Se " + p.tittel : startet ? "Fortsett der du slapp" : p.serie.isEmpty() ? "Se nå" : "Se neste episode", R.drawable.spill, MenyActivity.KORALL); s.setElevation(0); s.setClickable(false); s.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, d(80)); q.topMargin = d(12); b.addView(s, q); v.addView(b);
        v.setContentDescription((startet ? "Fortsett å se " : "Se ") + t.getText() + ". " + o.getText()); v.setOnClickListener(x -> { if (direkte) apne(p); else KinoActivity.spill(this, p); }); return v;
    }
    private static String sendes(Nrk.Program p) { return p.under.split("\n")[0].replaceFirst("^Klokka [0-9.]+: ", ""); }
    /** Kanal som sender nå: navn med blinkende prikk, programmet, når det slutter og hvor langt det er kommet. */
    private View kanal(Nrk.Program p) {
        boolean sender = p.slutt > 0; LinearLayout kort = ark(), v = kol(), topp = new LinearLayout(this); kort.setOrientation(LinearLayout.HORIZONTAL); v.setPadding(d(20), d(12), d(22), d(16));
        FrameLayout ramme = new FrameLayout(this); ramme.setBackgroundColor(0xFFF3E3D6); ramme.addView(bilde(p.bilde), new FrameLayout.LayoutParams(-1, -1)); kort.addView(ramme, new LinearLayout.LayoutParams(d(262), -1)); kort.addView(v, new LinearLayout.LayoutParams(0, -1, 1)); topp.setGravity(Gravity.CENTER_VERTICAL);
        if (sender) { View prikk = new View(this); prikk.setBackground(MenyActivity.flate(this, ROD, 12)); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(d(18), d(18)); q.rightMargin = d(12); topp.addView(prikk, q);
            android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(prikk, View.ALPHA, 1f, .2f); a.setDuration(900); a.setRepeatCount(android.animation.ValueAnimator.INFINITE); a.setRepeatMode(android.animation.ValueAnimator.REVERSE); a.start(); prikk.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() { @Override public void onViewAttachedToWindow(View w) { } @Override public void onViewDetachedFromWindow(View w) { a.cancel(); } }); }
        TextView n = tekst(p.tittel, 33); n.setTextColor(sender ? ROD : DUS_); n.setIncludeFontPadding(false); topp.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        String l = p.under.split("\n")[0]; TextView u = tekst(sender ? "til " + klokka(p.slutt) : l.matches("^Klokka [0-9.]+: .*") ? "klokka " + l.substring(7, l.indexOf(':')) : "", 25); u.setTextColor(DUS_); u.setIncludeFontPadding(false); topp.addView(u); v.addView(topp);
        TextView t = tekst(sendes(p).isEmpty() ? "Se " + p.tittel : sendes(p), 29); t.setMaxLines(2); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); t.setLineSpacing(0, .95f); t.setGravity(Gravity.CENTER_VERTICAL); t.setAutoSizeTextTypeUniformWithConfiguration(21, 28, 1, android.util.TypedValue.COMPLEX_UNIT_SP); v.addView(t, new LinearLayout.LayoutParams(-1, 0, 1));
        if (sender) {
            LinearLayout s = new LinearLayout(this); s.setBackground(MenyActivity.flate(this, 0xFFE6D3C6, 6)); s.setClipToOutline(true); View fylt = new View(this), rest = new View(this); fylt.setBackgroundColor(ROD); s.addView(fylt, new LinearLayout.LayoutParams(0, -1, 1)); s.addView(rest, new LinearLayout.LayoutParams(0, -1, 1)); LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, d(12)); sp.topMargin = d(8); v.addView(s, sp);
            Runnable r = () -> { float del = Math.max(.02f, Math.min(1, (System.currentTimeMillis() - p.start) / (float) Math.max(1, p.slutt - p.start))); ((LinearLayout.LayoutParams) fylt.getLayoutParams()).weight = del; ((LinearLayout.LayoutParams) rest.getLayoutParams()).weight = 1 - del; s.requestLayout(); }; r.run(); live.add(r);
        }
        kort.setContentDescription("Direkte på " + p.tittel + ": " + t.getText() + ". " + u.getText()); kort.setOnClickListener(x -> apne(p)); return kort;
    }
    private LinearLayout knapp(String s, int symbol, int farge) {
        LinearLayout k = ark(); k.setOrientation(LinearLayout.HORIZONTAL); k.setGravity(Gravity.CENTER); k.setBackground(MenyActivity.flate(this, farge, 32));
        ImageView i = new ImageView(this); i.setImageResource(symbol); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); k.addView(i, new LinearLayout.LayoutParams(d(40), d(40)));
        TextView t = tekst(s, 36); t.setTextColor(Color.WHITE); t.setPadding(d(16), 0, d(14), 0); t.setMaxLines(1); k.addView(t); return k;
    }
    /** Det hun holder på med: stort bilde, og under det avspillingssymbol, navn, tid igjen og tydelig framdrift. Ett trykk fortsetter. */
    private View stort(Nrk.Program p) {
        boolean startet = p.sett > 0 && p.sek > 0; if (startet) finnNavn(p);
        boolean serie = !p.navn.isEmpty() && !p.tittel.startsWith(p.navn);
        LinearLayout v = ark(); v.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 36)); v.addView(bilde(p.bilde), new LinearLayout.LayoutParams(-1, 0, 1)); // ingenting oppå bildet
        LinearLayout f = new LinearLayout(this); f.setGravity(Gravity.CENTER_VERTICAL); f.setPadding(d(18), d(14), d(26), d(14));
        ImageView s = new ImageView(this); s.setImageResource(R.drawable.spill); s.setScaleType(ImageView.ScaleType.CENTER); s.setBackground(MenyActivity.flate(this, MenyActivity.KORALL, 50)); s.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); f.addView(s, new LinearLayout.LayoutParams(d(92), d(92)));
        LinearLayout h = kol(); h.setPadding(d(20), 0, 0, 0);
        TextView t = tekst(serie ? p.navn : p.tittel, 31); t.setTextColor(Color.WHITE); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER_VERTICAL); t.setAutoSizeTextTypeUniformWithConfiguration(23, 31, 1, android.util.TypedValue.COMPLEX_UNIT_SP); h.addView(t, new LinearLayout.LayoutParams(-1, d(40)));
        LinearLayout r = new LinearLayout(this); TextView u = tekst(serie ? p.tittel : "Anbefalt for deg", 22), m = tekst(startet ? Nrk.minutter(Math.max(0, p.sek - p.sett)) + " igjen" : p.neste ? "Neste episode" : "", 24); u.setTextColor(0xFFF3E3D6); u.setMaxLines(1); u.setEllipsize(TextUtils.TruncateAt.END); m.setTextColor(Color.WHITE);
        if (serie || !startet) r.addView(u, new LinearLayout.LayoutParams(0, -2, 1)); r.addView(m); h.addView(r);
        if (startet) { LinearLayout l = strek(p.sett, p.sek); l.setBackground(MenyActivity.flate(this, 0x66FFFFFF, 9)); l.setClipToOutline(true); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, d(18)); q.topMargin = d(4); h.addView(l, q); }
        f.addView(h, new LinearLayout.LayoutParams(0, -2, 1)); v.addView(f);
        v.setContentDescription((startet ? "Fortsett å se: " : "") + (serie ? p.navn + ", " : "") + p.tittel + (startet ? ". " + m.getText() : "")); v.setOnClickListener(x -> { if (startet || p.neste) KinoActivity.spill(this, p); else apne(p); }); return v;
    }
    private TextView merke(String s, int st, int farge) { TextView m = tekst(s, st); m.setTextColor(Color.WHITE); m.setPadding(d(18), d(6), d(20), d(6)); m.setBackground(MenyActivity.flate(this, farge, 26)); return m; }

    private View kort(Nrk.Program p) {
        Nrk.Program sett = p.type.equals("program") || p.type.equals("episode") || p.type.equals("yt") ? Nrk.sett(this, p.id) : null; boolean helSerie = !erSerie && !lyd && !video && p.type.equals("program") && !p.serie.isEmpty(); if (helSerie) sett = null; // kortet åpner serien, ikke episoden
        boolean kanal = p.type.equals("kanal") || p.type.equals("radio"), spilles = RadioService.naa != null && RadioService.naa.id.equals(p.id), horer = p.type.equals("episode");
        boolean ferdig = sett != null && sett.ferdig, startet = sett != null && !ferdig && sett.sett > 0 && sett.sek > 0;
        if (startet) finnNavn(sett); LinearLayout v = ark(); FrameLayout ramme = new FrameLayout(this); ramme.setBackgroundColor(0xFFF3E3D6);
        ImageView i = bilde(p.bilde); if (ferdig) { MenyActivity.ferdig(i); v.setBackground(MenyActivity.flate(this, 0xFFF6EADF, 32)); v.setElevation(0); } ramme.addView(i, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams oppe = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START); oppe.setMargins(d(14), d(12), 0, 0);
        if (kanal) ramme.addView(merke(p.tittel + (spilles ? " spiller" : ""), 30, spilles ? MenyActivity.KORALL : MenyActivity.PLOMME), oppe);
        else if (spilles) ramme.addView(merke("Spiller nå", 26, MenyActivity.KORALL), oppe);
        else if (ferdig) { FrameLayout.LayoutParams midt = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER); ramme.addView(MenyActivity.ferdigMerke(this, horer ? "Hørt" : "Sett"), midt); }
        else if (startet) ramme.addView(merke("Fortsett", 26, MenyActivity.KORALL), oppe);
        else if (erSerie && p.id.equals(nesteId)) ramme.addView(merke("Neste", 26, MenyActivity.KORALL), oppe);
        // Tida står på bildet, så hele feltet under kan brukes til tittelen.
        String[] linjer = p.under.split("\n"); String tid = startet ? Nrk.minutter(Math.max(0, sett.sek - sett.sett)) + " igjen" : linjer[0].matches(".*\\d+ (min|t).*") && linjer[0].length() <= 26 ? linjer[0] : "";
        if (!kanal && !helSerie && !tid.isEmpty()) { FrameLayout.LayoutParams nede = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END); nede.setMargins(0, 0, d(12), d(10)); ramme.addView(merke(tid, 21, 0xE63C1F2D), nede); }
        v.addView(ramme, new LinearLayout.LayoutParams(-1, 0, 1));
        if (startet) v.addView(strek(sett.sett, sett.sek), new LinearLayout.LayoutParams(-1, d(14)));
        LinearLayout h = kol(); h.setPadding(d(18), d(6), d(18), d(8)); h.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = tekst(kanal ? (linjer[0].isEmpty() ? (lyd ? "Hør " : "Se ") + p.tittel : linjer[0]) : startet && !erSerie && !sett.navn.isEmpty() && !p.tittel.startsWith(sett.navn) ? sett.navn + ": " + p.tittel : p.tittel, kanal ? 27 : 26); t.setMaxLines(kanal || perSide == 12 ? 1 : 2); t.setEllipsize(TextUtils.TruncateAt.END); t.setLineSpacing(0, .92f); if (ferdig) t.setTextColor(0xFF7D6972); h.addView(t);
        String u = kanal && !lyd && Nrk.fortsett(this, false).isEmpty() ? (linjer.length > 1 ? "Etterpå: " + linjer[1] : "") : "";
        if (!u.isEmpty()) { TextView k = tekst(u, 20); k.setTextColor(0xFF6E5560); k.setMaxLines(1); k.setEllipsize(TextUtils.TruncateAt.END); h.addView(k); }
        v.addView(h, new LinearLayout.LayoutParams(-1, d(kanal && u.isEmpty() || perSide == 12 ? 58 : 82)));
        v.setContentDescription((kanal ? p.tittel + ". " : "") + t.getText() + (ferdig ? (horer ? ". Hørt" : ". Sett") : "") + (tid.isEmpty() ? "" : ". " + tid) + (u.isEmpty() ? "" : ". " + u));
        v.setOnClickListener(x -> apne(p));
        return v;
    }
    private void apne(Nrk.Program p) {
        if (p.type.equals("radio") || p.type.equals("episode")) { if (RadioService.naa == null || !RadioService.naa.id.equals(p.id)) RadioService.spill(this, p); startActivity(new Intent(this, LydActivity.class)); }
        else if (!lyd && !video && (p.type.equals("serie") || p.type.equals("program"))) KinoActivity.apne(this, p);
        else if (p.type.equals("spotify")) spotify(p);
        else if (p.type.equals("yt")) { org.json.JSONArray a = new org.json.JSONArray(); try { for (Nrk.Program x : liste) a.put(x.json()); } catch (org.json.JSONException ignorert) { } startActivity(new Intent(this, YtActivity.class).putExtra("liste", a.toString()).putExtra("nr", liste.indexOf(p))); }
        else if (!p.type.equals("program") && !p.type.equals("kanal")) startActivity(new Intent(this, TvActivity.class).putExtra("visning", p.type + ":" + p.id).putExtra("tittel", p.tittel));
        else try { startActivity(new Intent(this, SpillerActivity.class).putExtra("program", p.json().toString())); } catch (org.json.JSONException ignorert) { }
    }
    private void spotify(Nrk.Program p) {
        RadioService.stopp(this);
        try {
            if (p.id.isEmpty()) startActivity(Objects.requireNonNull(getPackageManager().getLaunchIntentForPackage("com.spotify.music")));
            else startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("spotify:" + p.id.replace('/', ':') + ":play")).setPackage("com.spotify.music").putExtra(Intent.EXTRA_REFERRER, android.net.Uri.parse("android-app://" + getPackageName())));
        } catch (RuntimeException e) { Toast.makeText(this, "Det gikk ikke å åpne musikken", Toast.LENGTH_LONG).show(); }
    }
    private TextView skille(String s) { TextView t = tekst(s, 36); t.setPadding(d(16), d(6), 0, d(2)); t.setIncludeFontPadding(false); return t; }
    private LinearLayout kol() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setClipChildren(false); return v; }
    private TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(MenyActivity.PLOMME); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
