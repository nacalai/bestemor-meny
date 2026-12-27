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
    private static final int PER_SIDE = 6;
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newFixedThreadPool(4);
    private String visning, tittel; private int side = -1; private boolean henter = true, erSerie, hjem, lyd, musikk, video;
    private List<Nrk.Program> liste = new ArrayList<>(); private final List<Nrk.Program> kanaler = new ArrayList<>(); private String nesteId = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        visning = getIntent().getStringExtra("visning"); if (visning == null) visning = "hjem";
        tittel = getIntent().getStringExtra("tittel"); if (tittel == null) tittel = "TV";
        lyd = visning.equals("radio") || visning.startsWith("podkast:") || visning.startsWith("radiotema"); musikk = visning.equals("musikk"); video = visning.startsWith("videotema:");
        erSerie = visning.startsWith("serie:") || visning.startsWith("podkast:"); hjem = visning.equals("hjem") || visning.equals("radio");
        if (b != null) side = b.getInt("side", -1);
        hent();
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("side", side); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); if (erSerie) finnNeste(); tegn(); }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }

    private void hent() {
        if (musikk) {
            liste = new ArrayList<>(Oppsett.les(this).musikk); Nrk.Program alt = new Nrk.Program(); alt.type = "spotify"; alt.tittel = "Søk selv"; alt.under = "Åpne Spotify"; liste.add(alt); henter = false; side = Math.max(0, side);
            for (Nrk.Program p : liste) if (!p.id.isEmpty()) bak.execute(() -> { try {
                org.json.JSONObject o = new org.json.JSONObject(new String(Nyheter.last("https://open.spotify.com/oembed?url=https%3A%2F%2Fopen.spotify.com%2F" + p.id.replace("/", "%2F"), 100_000), java.nio.charset.StandardCharsets.UTF_8));
                p.bilde = o.optString("thumbnail_url"); if (p.tittel.isEmpty()) p.tittel = o.optString("title"); hoved.post(this::tegn);
            } catch (Exception e) { android.util.Log.w("Meny", "Spotify-bilde: " + e.getMessage()); } });
            return;
        }
        if (visning.equals("temaer") || visning.equals("radiotemaer")) {
            for (String[] t : lyd ? Nrk.RADIOTEMAER : Nrk.TEMAER) { Nrk.Program p = new Nrk.Program(); p.type = lyd ? "radiotema" : "tema"; p.id = t[0]; p.tittel = t[1]; liste.add(p); }
            henter = false; side = Math.max(0, side);
            for (Nrk.Program p : liste) bak.execute(() -> { try { List<Nrk.Program> l = lyd ? Nrk.podkaster(this, p.id) : Nrk.side(this, p.id); if (!l.isEmpty()) { p.bilde = l.get(0).bilde; hoved.post(this::tegn); } } catch (Exception ignorert) { } });
            return;
        }
        if (hjem) bak.execute(() -> { List<Nrk.Program> k = new ArrayList<>(); for (String id : lyd ? Oppsett.les(this).radiokanaler : Oppsett.les(this).kanaler) k.add(lyd ? Nrk.radio(this, id) : Nrk.kanal(this, id)); hoved.post(() -> { kanaler.clear(); kanaler.addAll(k); tegn(); }); });
        bak.execute(() -> {
            List<Nrk.Program> r = new ArrayList<>(); String navn = tittel; int start = 0;
            try {
                if (video) { List<Oppsett.Video> v = Oppsett.les(this).video; int i = Integer.parseInt(visning.substring(10)); if (i < v.size()) r = YtActivity.hent(v.get(i).kilder); }
                else if (erSerie) { Nrk.Serie s = lyd ? Nrk.podkast(this, visning.substring(8)) : Nrk.serie(this, visning.substring(6)); r = s.episoder; if (!s.tittel.isEmpty()) navn = s.tittel; start = s.forsteSiste; }
                else if (lyd && hjem) { Set<String> har = new HashSet<>(); for (String[] t : Nrk.RADIOTEMAER) if (!t[0].equals("sport")) for (Nrk.Program x : Nrk.podkaster(this, t[0])) if (har.add(x.id)) r.add(x); }
                else if (lyd) r = Nrk.podkaster(this, visning.substring(10));
                else r = Nrk.side(this, hjem ? "frontpage" : visning.substring(5));
            } catch (Exception e) { android.util.Log.w("Meny", "NRK svarte ikke: " + e.getMessage()); }
            final List<Nrk.Program> ferdig = r; final String n = navn; final int st = start;
            hoved.post(() -> { if (isDestroyed()) return; henter = false; liste = ferdig; tittel = n; int m = erSerie ? finnNeste() : -1; if (side < 0) side = (m >= 0 ? m : st) / PER_SIDE; tegn(); });
        });
    }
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

    private void tegn() {
        LinearLayout rot = kol(); int l = d(32); rot.setPadding(l, l, l, d(18));
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView navn = tekst(tittel, 44); navn.setPadding(d(14), 0, d(16), 0); navn.setMaxLines(1); navn.setEllipsize(TextUtils.TruncateAt.END);
        topp.addView(navn, new LinearLayout.LayoutParams(0, -2, 1));
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til);
        rot.addView(topp);

        int s = Math.max(0, side), sider;
        List<Nrk.Program> visListe = liste;
        if (hjem) {
            List<Nrk.Program> f = Nrk.fortsett(this, lyd);
            if (lyd && !f.isEmpty()) { visListe = new ArrayList<>(f); visListe.addAll(liste); }
            sider = 1 + (visListe.size() + PER_SIDE - 1) / PER_SIDE; s = Math.min(s, sider - 1);
            if (s == 0) {
                rot.addView(skille("Direkte nå")); rot.addView(rad(kanaler, 0, 3), new LinearLayout.LayoutParams(-1, 0, 1));
                if (lyd) rot.addView(rad(kanaler, 3, 3), new LinearLayout.LayoutParams(-1, 0, 1));
                else { boolean har = !f.isEmpty(); rot.addView(skille(har ? "Fortsett å se" : "Anbefalt"));
                List<Nrk.Program> under = new ArrayList<>(har ? f : liste); if (har && under.size() < 3) under.addAll(liste.subList(0, Math.min(3 - under.size(), liste.size())));
                rot.addView(rad(under, 0, 3), new LinearLayout.LayoutParams(-1, 0, 1)); }
            } else rutenett(rot, visListe, (s - 1) * PER_SIDE);
        } else {
            sider = Math.max(1, (liste.size() + PER_SIDE - 1) / PER_SIDE); s = Math.min(s, sider - 1);
            if (liste.isEmpty()) { TextView t = tekst(henter ? (video ? "Henter videoer …" : "Henter program …") : "Fikk ikke kontakt akkurat nå. Prøv igjen litt senere.", 34); t.setGravity(Gravity.CENTER); rot.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); }
            else rutenett(rot, visListe, s * PER_SIDE);
        }
        final int naa = s;
        FrameLayout bunn = new FrameLayout(this); bunn.setPadding(d(12), d(8), d(12), 0);
        TextView forrige = MenyActivity.pille(this, "Forrige", 30, R.drawable.tilbake), neste = MenyActivity.pille(this, "Neste", 30, 0);
        neste.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.fram, 0); neste.setPadding(d(34), 0, d(28), 0);
        forrige.setOnClickListener(v -> { side = naa - 1; tegn(); }); neste.setOnClickListener(v -> { side = naa + 1; tegn(); });
        if (s > 0) bunn.addView(forrige, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL));
        if (s < sider - 1) bunn.addView(neste, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        if (hjem) {
            TextView t = MenyActivity.pille(this, "Velg tema", 30, R.drawable.rutenett); t.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 36));
            t.setOnClickListener(v -> startActivity(new Intent(this, TvActivity.class).putExtra("visning", lyd ? "radiotemaer" : "temaer").putExtra("tittel", "Velg tema")));
            bunn.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        } else if (sider > 1) bunn.addView(tekst("Side " + (s + 1) + " av " + sider, 26), new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        bunn.setMinimumHeight(d(80)); rot.addView(bunn);
        setContentView(rot); MenyActivity.rent(this);
    }
    private void rutenett(LinearLayout rot, List<Nrk.Program> p, int fra) { for (int r = 0; r < 2; r++) rot.addView(rad(p, fra + r * 3, 3), new LinearLayout.LayoutParams(-1, 0, 1)); }
    private LinearLayout rad(List<Nrk.Program> p, int fra, int antall) {
        LinearLayout r = new LinearLayout(this); r.setClipChildren(false);
        for (int i = fra; i < fra + antall; i++) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1); lp.setMargins(d(12), d(9), d(12), d(9)); r.addView(i < p.size() ? kort(p.get(i)) : new Space(this), lp); }
        return r;
    }

    private View kort(Nrk.Program p) {
        Nrk.Program sett = p.type.equals("program") || p.type.equals("episode") ? Nrk.sett(this, p.id) : null;
        LinearLayout v = kol(); v.setBackground(MenyActivity.kort(this)); v.setElevation(d(5)); v.setClipToOutline(true); v.setClipChildren(true);
        v.setOutlineSpotShadowColor(0x66B08060); v.setOutlineAmbientShadowColor(0x44B08060);
        FrameLayout ramme = new FrameLayout(this); ramme.setBackgroundColor(0xFFF3E3D6);
        ImageView i = new ImageView(this); i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); ramme.addView(i, new FrameLayout.LayoutParams(-1, -1));
        if (!p.bilde.isEmpty()) bak.execute(() -> { Bitmap b = Nyheter.bilde(p.bilde); if (b != null) hoved.post(() -> i.setImageBitmap(b)); });
        boolean kanal = p.type.equals("kanal") || p.type.equals("radio"), spilles = RadioService.naa != null && RadioService.naa.id.equals(p.id);
        String merke = kanal ? p.tittel + (spilles ? " spiller" : "") : spilles ? "Spiller nå" : sett != null && sett.ferdig ? (lyd ? "✓ Hørt" : "✓ Sett") : erSerie && p.id.equals(nesteId) ? (sett != null && sett.sett > 0 ? "Fortsett her" : "Neste") : "";
        if (!merke.isEmpty()) {
            TextView m = tekst(merke, kanal ? 30 : 24); m.setTextColor(Color.WHITE); m.setPadding(d(18), d(6), d(20), d(6));
            m.setBackground(MenyActivity.flate(this, merke.startsWith("✓") ? 0xFF2F6B45 : kanal && !spilles ? MenyActivity.PLOMME : MenyActivity.KORALL, 26));
            FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START); mp.setMargins(d(16), d(14), 0, 0); ramme.addView(m, mp);
        }
        v.addView(ramme, new LinearLayout.LayoutParams(-1, 0, 1));
        if (sett != null && !sett.ferdig && sett.sett > 0 && sett.sek > 0) {
            LinearLayout strek = new LinearLayout(this); strek.setBackgroundColor(0xFFE6D3C6); View f = new View(this); f.setBackgroundColor(MenyActivity.KORALL);
            strek.addView(f, new LinearLayout.LayoutParams(0, -1, sett.sett)); strek.addView(new Space(this), new LinearLayout.LayoutParams(0, -1, Math.max(0, sett.sek - sett.sett))); v.addView(strek, new LinearLayout.LayoutParams(-1, d(10)));
        }
        LinearLayout h = kol(); h.setPadding(d(20), d(8), d(20), d(10));
        String[] linjer = p.under.split("\n");
        TextView t = tekst(kanal ? (linjer[0].isEmpty() ? (lyd ? "Hør " : "Se ") + p.tittel : linjer[0]) : p.tittel, 25); t.setMaxLines(kanal || hjem ? 1 : 2); t.setEllipsize(TextUtils.TruncateAt.END); h.addView(t);
        String u = kanal ? (linjer.length > 1 ? "Etterpå: " + linjer[1] : "") : sett != null && !sett.ferdig && sett.sett > 0 ? Nrk.minutter(sett.sek - sett.sett) + " igjen" : p.under;
        if (!u.isEmpty()) { TextView k = tekst(u, 19); k.setTextColor(0xFF6E5560); k.setMaxLines(1); k.setEllipsize(TextUtils.TruncateAt.END); h.addView(k); }
        v.addView(h);
        v.setContentDescription((kanal ? p.tittel + ". " : "") + t.getText() + (u.isEmpty() ? "" : ". " + u));
        v.setOnClickListener(x -> apne(p));
        return v;
    }
    private void apne(Nrk.Program p) {
        if (p.type.equals("radio") || p.type.equals("episode")) { if (RadioService.naa == null || !RadioService.naa.id.equals(p.id)) RadioService.spill(this, p); startActivity(new Intent(this, LydActivity.class)); }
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
    private TextView skille(String s) { TextView t = tekst(s, 28); t.setPadding(d(16), d(6), 0, 0); return t; }
    private LinearLayout kol() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setClipChildren(false); return v; }
    private TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(MenyActivity.PLOMME); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
