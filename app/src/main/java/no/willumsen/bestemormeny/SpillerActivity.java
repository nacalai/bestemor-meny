package no.willumsen.bestemormeny;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.util.Locale;
import java.util.concurrent.*;
import org.json.*;

/**
 * NRKs egen innebygde spiller (static.nrk.no/ludo) i fullskjerm, med store knapper som kommer når hun tar på skjermen.
 * Program som ikke kan bygges inn, åpnes i NRK-appen.
 */
public class SpillerActivity extends Skjerm {
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newSingleThreadExecutor();
    private Nrk.Program p; private boolean kanal, startet, pause, slutt, fram; private long pos, lengde, lagret, apnet;
    private WebView nett; private FrameLayout rot; private LinearLayout topp, bunn; private Volum volum; private TextView tid, naa, venter; private ImageView spill; private LinearLayout midt; private Spoler spoler; private TextView stor, angre; private long hoppet;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { p = Nrk.Program.av(new JSONObject(getIntent().getStringExtra("program"))); } catch (JSONException | NullPointerException e) { finish(); return; }
        RadioService.stopp(this);
        kanal = p.type.equals("kanal");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        rot = new FrameLayout(this); rot.setBackgroundColor(Color.BLACK);
        if (Dev.pa(this)) WebView.setWebContentsDebuggingEnabled(true); // nås bare med adb
        nett = new WebView(this); nett.setBackgroundColor(Color.BLACK);
        WebSettings s = nett.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false); s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        nett.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return !"static.nrk.no".equals(r.getUrl().getHost()); }
            @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest q) {
                Uri u = q.getUrl();
                return kanal && "GET".equals(q.getMethod()) && "psapi.nrk.no".equals(u.getHost()) && String.valueOf(u.getPath()).startsWith("/playback/metadata/") ? kanalinfo(u) : null;
            }
            @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail d) { finish(); return true; }
        });
        android.graphics.Rect m = getWindowManager().getCurrentWindowMetrics().getBounds();
        int bredde = Math.max(m.width(), m.height()), hoyde = Math.min(m.width(), m.height());
        rot.addView(nett, new FrameLayout.LayoutParams(-1, Math.min(hoyde, bredde * 9 / 16), Gravity.CENTER));
        // Fanger alle trykk, så de små knappene i nettspilleren aldri er i veien.
        View fanger = new View(this); fanger.setOnClickListener(v -> { if (fram && !pause) skjul(); else visKnapper(); }); rot.addView(fanger, new FrameLayout.LayoutParams(-1, -1));
        venter = tekst("Starter …", 36); rot.addView(venter, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(d(36), d(16), d(28), d(12));
        TextView navn = tekst(kanal ? p.tittel : p.tittel, 34); navn.setMaxLines(1); navn.setEllipsize(android.text.TextUtils.TruncateAt.END); topp.addView(navn, new LinearLayout.LayoutParams(0, -2, 1));
        TextView til = MenyActivity.pille(this, "Tilbake", 34, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til);
        rot.addView(topp, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        bunn = new LinearLayout(this); bunn.setOrientation(LinearLayout.VERTICAL); bunn.setPadding(d(36), d(4), d(36), d(10));
        if (!kanal) {
            spoler = new Spoler(this, new Spoler.Lytter() {
                @Override public void drar(long t, float x) { visKnapper(); hoved.removeCallbacks(skjuler); stor.setText(tidspunkt(t)); stor.setVisibility(View.VISIBLE); stor.measure(0, 0); float w = stor.getMeasuredWidth(); stor.setTranslationX(Math.max(d(16), Math.min(rot.getWidth() - w - d(16), bunn.getPaddingLeft() + x - w / 2))); stor.setTranslationY(-bunn.getHeight() + d(8)); angre.setVisibility(View.GONE); }
                @Override public void slapp(long fra, long til) { stor.setVisibility(View.GONE); visKnapper(); if (fra == til) return; hoppTil(til); if (Math.abs(til - fra) > 45) tilbyAngre(fra); }
            }); bunn.addView(spoler, new LinearLayout.LayoutParams(-1, d(74)));
        }
        // Under streken: hvor hun er, og hvor mye som er igjen. I midten kommer «Tilbake dit du var» når hun har spolt.
        FrameLayout rad = new FrameLayout(this); if (!kanal) bunn.addView(rad, new LinearLayout.LayoutParams(-1, d(66)));
        naa = tekst("", 27); naa.setPadding(d(16), 0, 0, 0); tid = tekst("", 27); tid.setPadding(0, 0, d(16), 0); rad.addView(naa, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL)); rad.addView(tid, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        angre = MenyActivity.pille(this, "Tilbake dit du var", 29, R.drawable.tilbake); angre.setVisibility(View.GONE); angre.setMinHeight(d(64)); angre.setBackground(MenyActivity.flate(this, 0xFF6E5560, 34)); rad.addView(angre, new FrameLayout.LayoutParams(-2, d(64), Gravity.CENTER));
        // Midt i bildet, der hun er vant til å finne det.
        midt = new LinearLayout(this); midt.setGravity(Gravity.CENTER); midt.setVisibility(View.GONE);
        spill = new ImageView(this); spill.setScaleType(ImageView.ScaleType.CENTER); spill.setBackground(MenyActivity.flate(this, 0xF2FF6B57, 80)); spill.setOnClickListener(v -> settPause(!pause)); visSymbol();
        if (!kanal) midt.addView(hopp(-30), new LinearLayout.LayoutParams(d(108), d(108))); LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(d(148), d(148)); sp.setMargins(d(54), 0, d(54), 0); midt.addView(spill, sp); if (!kanal) midt.addView(hopp(30), new LinearLayout.LayoutParams(d(108), d(108)));
        rot.addView(midt, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        rot.addView(bunn, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        // Tida følger fingeren, rett over håndtaket.
        stor = tekst("", 44); stor.setTextColor(MenyActivity.PLOMME); stor.setIncludeFontPadding(false); stor.setPadding(d(26), d(10), d(26), d(12)); stor.setBackground(MenyActivity.flate(this, Color.WHITE, 30)); stor.setClickable(false); stor.setVisibility(View.GONE); rot.addView(stor, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START));
        volum = new Volum(this, true); FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL); vp.rightMargin = d(28); rot.addView(volum, vp); hold(volum);
        setContentView(rot); MenyActivity.rent(this);
        Nrk.Program for_ = kanal ? null : Nrk.sett(this, p.id); if (for_ != null && !for_.ferdig) pos = for_.sett;
        visKnapper();
        if (!kanal) new Thread(() -> rulletekst = Nrk.rulletekst(this, p.id)).start();
        bak.execute(() -> { int k = Nrk.spillbar(p.id, kanal); hoved.post(() -> { if (isDestroyed()) return; if (k == 1) iAppen(); else if (k == 2) feil("Dette programmet er ikke tilgjengelig akkurat nå."); else last(); }); });
    }
    /** Knappene blir stående mens hun skrur på lyden. */
    private void hold(ViewGroup v) { v.setOnTouchListener((w, e) -> { visKnapper(); return false; }); for (int i = 0; i < v.getChildCount(); i++) v.getChildAt(i).setOnTouchListener((w, e) -> { visKnapper(); return false; }); }
    private View hopp(int sek) {
        FrameLayout f = new FrameLayout(this); f.setBackground(MenyActivity.flate(this, 0xCC24121C, 60)); ImageView i = new ImageView(this); i.setImageResource(R.drawable.hopp); i.setScaleType(ImageView.ScaleType.CENTER); if (sek > 0) i.setScaleX(-1); i.setClickable(false); f.addView(i, new FrameLayout.LayoutParams(-1, -1));
        TextView t = tekst("30", 21); t.setIncludeFontPadding(false); t.setPadding(0, d(6), 0, 0); f.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); f.setContentDescription(sek < 0 ? "30 sekunder tilbake" : "30 sekunder fram");
        f.setOnClickListener(v -> { js("var p=window.player;p&&p.seekTo(Math.max(0,p.currentTime()+(" + sek + ")))"); visKnapper(); }); return f;
    }
    private void visSymbol() { spill.setImageResource(pause ? R.drawable.spillstor : R.drawable.pause); spill.setContentDescription(pause ? "Spill av" : "Pause"); }
    /**
     * NRKs spiller stopper på direktesendinger fordi den ikke godtar sendeplan-lenken NRK selv oppgir (desember 2026).
     * Uten lenken lager den adressen selv, og da virker det. Svarer vi null, hentes alt som vanlig.
     */
    private static WebResourceResponse kanalinfo(Uri u) {
        try {
            java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(u.toString()).openConnection();
            h.setConnectTimeout(8000); h.setReadTimeout(8000); h.setRequestProperty("Accept", "application/json");
            if (h.getResponseCode() != 200) return null;
            JSONObject o; try (java.io.InputStream i = h.getInputStream()) { o = new JSONObject(new String(Oppsett.les(i, 500_000), java.nio.charset.StandardCharsets.UTF_8)); }
            JSONObject l = o.optJSONObject("_links"); if (l != null) l.remove("epgBuffer");
            java.util.Map<String, String> hode = new java.util.HashMap<>();
            hode.put("Access-Control-Allow-Origin", "https://static.nrk.no"); hode.put("Access-Control-Allow-Credentials", "true"); hode.put("Cache-Control", "no-store");
            return new WebResourceResponse("application/json", "utf-8", 200, "OK", hode, new java.io.ByteArrayInputStream(o.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.io.IOException | JSONException e) { return null; }
    }
    private void last() {
        apnet = SystemClock.elapsedRealtime();
        nett.loadUrl("https://static.nrk.no/ludo/latest/video-embed.html#id=" + Uri.encode(p.id) + "&autoplay=true&aspect=16%3A9" + (pos > 0 ? "&offset=" + Math.max(0, pos - 5) : ""));
        hoved.postDelayed(puls, 1000);
    }
    private final Runnable puls = new Runnable() { @Override public void run() {
        if (isDestroyed()) return;
        nett.evaluateJavascript("(function(){var v=document.querySelector('video'),p=window.player;return JSON.stringify({t:v?v.currentTime:0,d:v&&isFinite(v.duration)?v.duration:0,g:!!v&&!v.paused&&v.readyState>2,e:!!v&&v.ended,h:!!v})})()", svar -> {
            if (isDestroyed()) return;
            try {
                JSONObject o = new JSONObject((String) new JSONTokener(svar).nextValue());
                boolean gar = o.getBoolean("g"); long t = (long) o.getDouble("t"), dd = (long) o.getDouble("d");
                if (gar && !startet) { startet = true; venter.setVisibility(View.GONE); if (fram) midt.setVisibility(View.VISIBLE); hoved.postDelayed(skjuler, 5000); }
                slutter = !gar ? 0 : kanal ? p.slutt : dd > 0 ? System.currentTimeMillis() + (dd - t) * 1000 : 0;
                if (startet && !kanal && dd > 0) {
                    pos = t; lengde = dd; oppdater();
                    boolean ferdig = o.getBoolean("e") || iSlutten(t, dd);
                    if (t > 30 && (Math.abs(t - lagret) >= 10 || ferdig)) { lagret = t; Nrk.lagre(SpillerActivity.this, p, t, dd, ferdig); }
                    if (o.getBoolean("e") && !slutt) { slutt = true; ferdigSett(); return; }
                }
            } catch (JSONException | ClassCastException ignorert) { }
            // Autostart slår ikke alltid til i nettvisningen. Da ber vi spilleren om det selv.
            long ventet = SystemClock.elapsedRealtime() - apnet;
            if (!startet && !pause && ventet > 3000 && ventet % 4000 < 1100) js("var p=window.player;p&&p.play&&p.play()");
            if (!startet && SystemClock.elapsedRealtime() - apnet > 25_000) { feil("Det går ikke å spille av akkurat nå."); return; }
            hoved.postDelayed(puls, 1000);
        });
    } };
    /** Sett først når rulleteksten har begynt. Går hun ut før det, om det så bare er ett minutt igjen, fortsetter hun der hun slapp. */
    private volatile long rulletekst;
    /** Når programmet hun ser på er ferdig. Brukes bare til å vise andre når det passer å ringe. */
    static volatile long slutter;
    private boolean iSlutten(long t, long dd) { long r = rulletekst > dd * .8 && rulletekst < dd ? rulletekst : dd - 10; return dd > 0 && t >= r; }
    private void oppdater() {
        if (SystemClock.elapsedRealtime() - hoppet > 2500) { spoler.sett(pos, lengde); naa.setText(tidspunkt(pos)); }
        tid.setText(Nrk.minutter(Math.max(0, lengde - pos)) + " igjen");
    }
    private static String tidspunkt(long s) { return s >= 3600 ? String.format(Locale.ROOT, "%d.%02d.%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.ROOT, "%d.%02d", s / 60, s % 60); }
    private void hoppTil(long t) { hoppet = SystemClock.elapsedRealtime(); spoler.sett(t, lengde); naa.setText(tidspunkt(t)); tid.setText(Nrk.minutter(Math.max(0, lengde - t)) + " igjen"); js("var p=window.player;p&&p.seekTo(" + t + ")"); }
    /** Kom hun borti streken, er ett trykk nok til å komme tilbake. */
    private void tilbyAngre(long fra) { angre.setVisibility(View.VISIBLE); angre.setOnClickListener(v -> { angre.setVisibility(View.GONE); hoppTil(fra); visKnapper(); }); hoved.removeCallbacks(angreBort); hoved.postDelayed(angreBort, 9000); }
    private final Runnable angreBort = () -> angre.setVisibility(View.GONE);
    private void settPause(boolean paa) { pause = paa; js("var p=window.player;p&&p." + (paa ? "pause" : "play") + "()"); visSymbol(); visKnapper(); }
    private final Runnable skjuler = () -> { if (!pause && startet) skjul(); };
    private void visKnapper() { boolean ny = !fram; fram = true; topp.setVisibility(View.VISIBLE); bunn.setVisibility(View.VISIBLE); volum.setVisibility(View.VISIBLE); if (startet) midt.setVisibility(View.VISIBLE); if (ny) { for (View v : new View[]{topp, bunn, volum, midt}) { v.setAlpha(0f); v.animate().alpha(1).setDuration(200); } } rot.post(() -> plasser(true)); hoved.removeCallbacks(skjuler); hoved.postDelayed(skjuler, 6000); }
    private void skjul() { fram = false; topp.setVisibility(View.GONE); bunn.setVisibility(View.GONE); volum.setVisibility(View.GONE); midt.setVisibility(View.GONE); plasser(false); }
    /** Når knappene er framme, krymper bildet så de ligger rundt det. Da dekkes verken bildet eller teksten til det som blir sagt. */
    private void plasser(boolean lite) {
        int h = rot.getHeight(), v = nett.getHeight(); if (h == 0 || v == 0) return; float skala = 1, y = 0;
        if (lite && fram) { int a = topp.getHeight(), b = h - bunn.getHeight(); if (a == 0 || b == h) return; skala = Math.min(.76f, (b - a) / (float) v); y = (a + b) / 2f - h / 2f; }
        nett.animate().scaleX(skala).scaleY(skala).translationY(y).setDuration(220); volum.setTranslationY(y); midt.setTranslationY(y); venter.setTranslationY(y);
    }

    /** Ingen automatisk start av neste: hun velger selv. */
    private void ferdigSett() {
        Nrk.lagre(this, p, lengde, lengde, true); skjul();
        bak.execute(() -> { Nrk.Program n = Nrk.neste(this, p); hoved.post(() -> { if (isDestroyed()) return; if (n == null) { finish(); return; }
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); hoved.postDelayed(() -> MenyActivity.bilder(this), 4 * 60_000L); // sovner hun, kommer bildene
            FrameLayout f = new FrameLayout(this); f.setBackgroundColor(KinoActivity.NATT); f.setClickable(true); ImageView i = KinoActivity.bakteppe(this, f); bak.execute(() -> { android.graphics.Bitmap b = Nyheter.bilde(n.bilde); hoved.post(() -> { if (b != null) i.setImageBitmap(b); }); });
            LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(d(60), 0, 0, 0); TextView o = tekst("Episoden er ferdig", 32), t = tekst("Vil du se neste?", 60), e = tekst(n.tittel, 34), m = tekst(n.sek > 0 ? Nrk.minutter(n.sek) : "", 27); o.setTextColor(KinoActivity.ROSA); m.setTextColor(0xFFF3D9CC); e.setMaxLines(2); v.addView(o); v.addView(t); v.addView(e); v.addView(m);
            LinearLayout ja = KinoActivity.knapp(this, "Se neste episode", R.drawable.spill, MenyActivity.KORALL), nei = KinoActivity.knapp(this, "Ferdig for nå", R.drawable.tilbake, KinoActivity.GLASS); LinearLayout.LayoutParams jp = new LinearLayout.LayoutParams(d(480), d(104)), np = new LinearLayout.LayoutParams(d(480), d(92)); jp.topMargin = d(34); np.topMargin = d(20); v.addView(ja, jp); v.addView(nei, np);
            if (n.navn.isEmpty()) n.navn = p.navn; ja.setOnClickListener(x -> { KinoActivity.spill(this, n); finish(); }); nei.setOnClickListener(x -> finish());
            f.addView(v, new FrameLayout.LayoutParams(d(760), -1)); rot.addView(f, new FrameLayout.LayoutParams(-1, -1)); f.setAlpha(0f); f.animate().alpha(1).setDuration(400); }); });
    }
    private void feil(String s) {
        startet = false; hoved.removeCallbacks(puls); hoved.removeCallbacks(skjuler); venter.setVisibility(View.GONE); skjul();
        LinearLayout v = panel(s); TextView k = MenyActivity.pille(this, "Prøv i NRK-appen", 32, 0); k.setPadding(d(40), 0, d(40), 0); k.setOnClickListener(x -> iAppen()); rad(v, k);
    }
    private LinearLayout panel(String s) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER); v.setBackgroundColor(0xFF1E1018); v.setClickable(true);
        TextView t = tekst(s, 42); t.setGravity(Gravity.CENTER); t.setPadding(d(40), 0, d(40), d(24)); v.addView(t);
        rot.addView(v, new FrameLayout.LayoutParams(-1, -1)); return v;
    }
    private void rad(LinearLayout v, TextView k) {
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); r.setPadding(0, d(36), 0, 0);
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setBackground(MenyActivity.flate(this, 0xFF6E5560, 36)); til.setOnClickListener(x -> finish());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.rightMargin = d(32); r.addView(til, lp); r.addView(k); v.addView(r);
    }
    private void iAppen() {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://tv.nrk.no/" + (kanal ? "direkte/" : "program/") + p.id.replaceFirst("^nrk1_.*", "nrk1"))).setPackage("no.nrk.tv")); }
        catch (android.content.ActivityNotFoundException e) { Toast.makeText(this, "NRK-appen mangler", Toast.LENGTH_LONG).show(); }
        finish();
    }
    private void js(String s) { nett.evaluateJavascript("(function(){" + s + "})()", null); }
    private TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(Color.WHITE); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }

    // Ringer noen, legges denne i bakgrunnen. Da stopper programmet, og fortsetter når hun er tilbake.
    @Override protected void onPause() { slutter = 0; if (nett != null) { js("var p=window.player;p&&p.pause()"); if (startet && !kanal && pos > 30 && !slutt) Nrk.lagre(this, p, pos, lengde, iSlutten(pos, lengde)); } KnappService.borte(this); super.onPause(); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); if (startet && !pause && !slutt) js("var p=window.player;p&&p.play()"); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); if (nett != null) nett.destroy(); super.onDestroy(); }
}
