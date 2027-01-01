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
 * Fullskjerm for både NRK og video, så knappene er de samme uansett hva hun ser på. Video vises i YouTubes egen spiller, uten menyen, forslagene og kommentarene.
 * NRKs egen innebygde spiller (static.nrk.no/ludo) i fullskjerm, med store knapper som kommer når hun tar på skjermen.
 * Program som ikke kan bygges inn, åpnes i NRK-appen.
 */
public class SpillerActivity extends Skjerm {
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private final ExecutorService bak = Executors.newSingleThreadExecutor();
    private Nrk.Program p; private boolean kanal, startet, pause, slutt, fram; private long pos, lengde, lagret, apnet;
    private WebView nett; private FrameLayout rot; private LinearLayout topp, bunn; private Volum volum; private TextView tid, naa, venter; private ImageView spill; private LinearLayout midt; private Spoler spoler; private Forhand stor; private TextView angre; private long hoppet;

    private static final String BASE = "https://no.willumsen.bestemormeny"; private boolean yt; private java.util.List<Nrk.Program> liste = new java.util.ArrayList<>(); private int nr, sperrede; private long sekSett, sistRort; private TextView navn; private ImageView hjerte;
    boolean video() { return yt; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { p = Nrk.Program.av(new JSONObject(getIntent().getStringExtra("program"))); } catch (JSONException | NullPointerException e) { finish(); return; }
        if (Fjernsyn.viser() && !getIntent().getBooleanExtra("her", false)) { Nrk.Program for0 = Nrk.sett(this, p.id); Fjernsyn.spill(this, p, for0 == null || for0.ferdig ? 0 : for0.sett); FjernActivity.vis(this); finish(); return; } // hun ser på TV-en, da kommer det nye også der
        RadioService.stopp(this);
        kanal = p.type.equals("kanal"); yt = p.type.equals("yt"); sistRort = SystemClock.elapsedRealtime(); if (yt) { String l = getIntent().getStringExtra("liste"); if (l != null) liste = Videoer.av(l); if (liste.isEmpty()) liste.add(p); nr = Math.min(liste.size() - 1, b != null ? b.getInt("nr") : getIntent().getIntExtra("nr", 0)); p = liste.get(nr); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        rot = new FrameLayout(this); rot.setBackgroundColor(Color.BLACK);
        if (Dev.pa(this)) WebView.setWebContentsDebuggingEnabled(true); // nås bare med adb
        nett = new WebView(this); nett.setBackgroundColor(Color.BLACK);
        WebSettings s = nett.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false); s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        nett.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return yt ? r.isForMainFrame() : !"static.nrk.no".equals(r.getUrl().getHost()); }
            @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest q) {
                Uri u = q.getUrl(); if (!yt && "GET".equals(q.getMethod()) && Kvalitet.gjelder(u.getPath())) return lavere(u);
                return kanal && "GET".equals(q.getMethod()) && "psapi.nrk.no".equals(u.getHost()) && String.valueOf(u.getPath()).startsWith("/playback/metadata/") ? kanalinfo(u) : null;
            }
            @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail d) { finish(); return true; }
        });
        android.graphics.Rect m = getWindowManager().getCurrentWindowMetrics().getBounds();
        int bredde = Math.max(m.width(), m.height()), hoyde = Math.min(m.width(), m.height());
        rot.addView(nett, new FrameLayout.LayoutParams(-1, Math.min(hoyde, bredde * 9 / 16), Gravity.CENTER));
        // Fanger alle trykk, så de små knappene i nettspilleren aldri er i veien.
        View fanger = new View(this); fanger.setOnClickListener(v -> { if (fram && !pause) skjul(); else { visKnapper(); if (!kanal) stor.klargjor(); } }); rot.addView(fanger, new FrameLayout.LayoutParams(-1, -1));
        venter = tekst("Starter …", 36); rot.addView(venter, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(d(36), d(16), d(28), d(46)); topp.setBackground(skygge(true));
        navn = tekst(p.tittel, p.tittel.length() > 30 ? 25 : 34); navn.setMaxLines(2); navn.setEllipsize(android.text.TextUtils.TruncateAt.END); topp.addView(navn, new LinearLayout.LayoutParams(0, -2, 1));
        if (yt) {
            FrameLayout h = new FrameLayout(this); h.setBackground(MenyActivity.flate(this, 0xFF5C3A4A, 20)); hjerte = new ImageView(this); hjerte.setImageResource(R.drawable.hjerte); hjerte.setClickable(false); h.addView(hjerte, new FrameLayout.LayoutParams(d(42), d(42), Gravity.CENTER)); h.setContentDescription("Jeg liker denne"); h.setOnClickListener(v -> { Videoer.lik(this, p); tegnHjerte(); visKnapper(); }); LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(d(92), d(80)); hp.leftMargin = d(20); topp.addView(h, hp); tegnHjerte();
            if (liste.size() > 1) { TextView n = MenyActivity.pille(this, "Neste", 34, R.drawable.fram); n.setBackground(MenyActivity.flate(this, 0xFF5C3A4A, 20)); n.setOnClickListener(v -> neste(false)); LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2); np.leftMargin = d(16); np.rightMargin = d(16); topp.addView(n, np); }
        }
        tvKnapp = KinoActivity.knapp(this, "Se på TV-en", R.drawable.skjerm, Color.WHITE); ((TextView) tvKnapp.getChildAt(1)).setTextColor(MenyActivity.PLOMME); ((TextView) tvKnapp.getChildAt(1)).setTextSize(32); tvKnapp.setMinimumHeight(d(76)); tvKnapp.setVisibility(View.GONE); tvKnapp.setOnClickListener(v -> tilTv()); LinearLayout.LayoutParams tv = new LinearLayout.LayoutParams(-2, d(76)); tv.leftMargin = d(16); tv.rightMargin = d(16); topp.addView(tvKnapp, tv);
        TextView til = MenyActivity.pille(this, "Tilbake", 34, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til);
        rot.addView(topp, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        bunn = new LinearLayout(this); bunn.setOrientation(LinearLayout.VERTICAL); bunn.setPadding(d(36), d(50), d(36), d(10)); bunn.setBackground(skygge(false)); if (kanal) bunn.setVisibility(View.GONE);
        if (!kanal) {
            spoler = new Spoler(this, new Spoler.Lytter() {
                @Override public void drar(long t, float x) { visKnapper(); hoved.removeCallbacks(skjuler); stor.vis(t, tidspunkt(t)); stor.setVisibility(View.VISIBLE); midt.setVisibility(View.GONE); float w = stor.bredde(); stor.setTranslationX(Math.max(d(16), Math.min(rot.getWidth() - w - d(16), bunn.getPaddingLeft() + x - w / 2))); stor.setTranslationY(-bunn.getHeight() + d(50)); angre.setVisibility(View.GONE); }
                @Override public void slapp(long fra, long til) { stor.setVisibility(View.GONE); visKnapper(); if (fra == til) return; hoppTil(til); if (Math.abs(til - fra) > 45) tilbyAngre(fra); }
            }); bunn.addView(spoler, new LinearLayout.LayoutParams(-1, d(74)));
        }
        // Under streken: hvor hun er, og hvor mye som er igjen. I midten kommer «Angre» når hun har spolt.
        FrameLayout rad = new FrameLayout(this); if (!kanal) bunn.addView(rad, new LinearLayout.LayoutParams(-1, d(66)));
        naa = tekst("", 27); naa.setPadding(d(16), 0, 0, 0); tid = tekst("", 27); tid.setPadding(0, 0, d(16), 0); rad.addView(naa, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL)); rad.addView(tid, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        angre = MenyActivity.pille(this, "Angre", 30, R.drawable.tilbake); angre.setVisibility(View.GONE); angre.setMinHeight(d(64)); angre.setBackground(MenyActivity.flate(this, 0xFF6E5560, 20)); rad.addView(angre, new FrameLayout.LayoutParams(-2, d(64), Gravity.CENTER));
        // Midt i bildet, der hun er vant til å finne det.
        midt = new LinearLayout(this); midt.setGravity(Gravity.CENTER); midt.setVisibility(View.GONE);
        spill = new ImageView(this); spill.setScaleType(ImageView.ScaleType.CENTER); spill.setBackground(MenyActivity.flate(this, 0xF2FF6B57, 80)); spill.setOnClickListener(v -> settPause(!pause)); visSymbol();
        if (!kanal) midt.addView(hopp(-30), new LinearLayout.LayoutParams(d(108), d(108))); LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(d(148), d(148)); sp.setMargins(d(54), 0, d(54), 0); midt.addView(spill, sp); if (!kanal) midt.addView(hopp(30), new LinearLayout.LayoutParams(d(108), d(108)));
        rot.addView(midt, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        rot.addView(bunn, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        // Bildet og tida følger fingeren, rett over håndtaket.
        stor = new Forhand(this); stor.setVisibility(View.GONE); stor.setElevation(d(8)); rot.addView(stor, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START)); if (!kanal && !yt) stor.finn(p.id);
        volum = new Volum(this, true); FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL); vp.rightMargin = d(28); rot.addView(volum, vp); hold(volum);
        setContentView(rot); MenyActivity.rent(this);
        Nrk.Program for_ = kanal ? null : Nrk.sett(this, p.id); if (for_ != null && !for_.ferdig) pos = for_.sett;
        visKnapper();
        if (yt) { lastVideo(); return; }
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
    /** Lista over kvaliteter uten de høyeste. Full kvalitet igjen: POST /lokalt {"kvalitet":"720"}. */
    private WebResourceResponse lavere(Uri u) {
        try {
            String k = Kvalitet.kutt(new String(Nyheter.last(u.toString(), 200_000), java.nio.charset.StandardCharsets.UTF_8), Lokalt.les(this).optInt("kvalitet", Kvalitet.TAK)); if (k == null) return null;
            java.util.Map<String, String> hode = new java.util.HashMap<>();
            hode.put("Access-Control-Allow-Origin", "https://static.nrk.no"); hode.put("Access-Control-Allow-Credentials", "true"); hode.put("Cache-Control", "no-store");
            return new WebResourceResponse("application/vnd.apple.mpegurl", "utf-8", 200, "OK", hode, new java.io.ByteArrayInputStream(k.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.io.IOException | RuntimeException e) { return null; }
    }
    /** NRK har full norsk teksting på det meste, men på direktesendinger velger spilleren bare «ved annet språk». Her er tekstingen alltid på, og stor nok. */
    private static final String TEKSTING = "var v=document.querySelector('video');if(!v)return;var k=[].filter.call(v.textTracks,function(t){return t.kind=='subtitles'||t.kind=='captions'}),h=k.filter(function(t){return !/kun ved/i.test(t.label)})[0];if(h)k.forEach(function(t){var m=t===h?'showing':'disabled';if(t.mode!=m)t.mode=m});if(!document.getElementById('btekst')){var s=document.createElement('style');s.id='btekst';s.textContent='.ludo-captions{font-size:3.1vw!important;font-weight:600}video::cue{font-size:3.1vw;font-weight:600;background:rgba(0,0,0,.72);color:#fff}';document.head.appendChild(s)}";
    private void last() {
        apnet = SystemClock.elapsedRealtime();
        nett.loadUrl("https://static.nrk.no/ludo/latest/video-embed.html#id=" + Uri.encode(p.id) + "&autoplay=true&aspect=16%3A9" + (pos > 0 ? "&offset=" + Math.max(0, pos - 5) : ""));
        hoved.postDelayed(puls, 1000);
    }
    // --- video
    private void tegnHjerte() { hjerte.setImageTintList(android.content.res.ColorStateList.valueOf(Videoer.liker(this, p.id) ? MenyActivity.KORALL : Color.WHITE)); }
    @Override public void onUserInteraction() { super.onUserInteraction(); sistRort = SystemClock.elapsedRealtime(); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("nr", nr); }
    private void lastVideo() {
        apnet = SystemClock.elapsedRealtime(); if (!p.id.matches("[A-Za-z0-9_-]{11}")) { finish(); return; }
        nett.loadDataWithBaseURL(BASE, "<!doctype html><html lang=no><meta name=viewport content='width=device-width'><style>html,body,#s{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style><div id=s></div><script>var st=-1,feil=0,y,klar=0,vent=['" + p.id + "'," + Math.max(0, pos - 4) + "];function ny(id,s){st=-1;feil=0;if(klar)y.loadVideoById({videoId:id,startSeconds:s});else vent=[id,s]}function uten(){try{y.unloadModule('captions');y.setOption('captions','track',{})}catch(x){}}var player={play:function(){y.playVideo()},pause:function(){y.pauseVideo()},seekTo:function(t){y.seekTo(t,true)},currentTime:function(){return y.getCurrentTime()}};function onYouTubeIframeAPIReady(){y=new YT.Player('s',{width:'100%',height:'100%',playerVars:{autoplay:1,playsinline:1,rel:0,controls:0,fs:0,disablekb:1,iv_load_policy:3,hl:'no',origin:'" + BASE + "'},events:{onReady:function(){klar=1;ny(vent[0],vent[1])},onStateChange:function(e){st=e.data;if(st==1)uten()},onApiChange:uten,onError:function(e){feil=e.data}}})}</script><script src='https://www.youtube.com/iframe_api'></script></html>", "text/html", "utf-8", null);
        hoved.postDelayed(puls, 1000);
    }
    /** Neste i raden hun valgte fra. Av seg selv når en video er slutt, men ikke hele natta hvis hun har sovnet. */
    private void neste(boolean avSegSelv) {
        if (pos > 30 && startet && !avSegSelv) Nrk.lagre(this, p, pos, lengde, iSlutten(pos, lengde)); Videoer.videre(this, p, sekSett);
        if (liste.size() < 2 || avSegSelv && (nr + 1 >= liste.size() || SystemClock.elapsedRealtime() - sistRort > 45 * 60_000L)) { finish(); return; }
        nr = (nr + 1) % liste.size(); p = liste.get(nr); Nrk.Program s = Nrk.sett(this, p.id); pos = s == null || s.ferdig ? 0 : s.sett; lengde = lagret = sekSett = 0; startet = slutt = pause = false; apnet = SystemClock.elapsedRealtime(); navn.setText(p.tittel); tegnHjerte(); visSymbol(); midt.setVisibility(View.GONE); angre.setVisibility(View.GONE); venter.setText("Starter …"); venter.setVisibility(View.VISIBLE); naa.setText(""); tid.setText("");
        js("ny('" + p.id + "'," + Math.max(0, pos - 4) + ")"); visKnapper(); hoved.removeCallbacks(puls); hoved.postDelayed(puls, 1000);
    }
    /** Mørk skygge bak knappene, så de synes på alle bilder uten at bildet må krympe. */
    private android.graphics.drawable.Drawable skygge(boolean oppe) { return new android.graphics.drawable.GradientDrawable(oppe ? android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM : android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xE6120A0E, 0xA6120A0E, 0x00120A0E}); }

    private final Runnable puls = new Runnable() { @Override public void run() {
        if (isDestroyed()) return;
        final Nrk.Program denne = p; nett.evaluateJavascript(yt ? "JSON.stringify({t:y&&y.getCurrentTime?y.getCurrentTime()||0:0,d:y&&y.getDuration?y.getDuration()||0:0,g:st==1,e:st==0,f:feil})" : "(function(){var v=document.querySelector('video'),p=window.player;return JSON.stringify({t:v?v.currentTime:0,d:v&&isFinite(v.duration)?v.duration:0,g:!!v&&!v.paused&&v.readyState>2,e:!!v&&v.ended,h:!!v})})()", svar -> {
            if (isDestroyed() || denne != p) return;
            try {
                JSONObject o = new JSONObject((String) new JSONTokener(svar).nextValue());
                int kode = o.optInt("f"); if (yt && kode != 0) { android.util.Log.w("Meny", "Video vises ikke: " + kode); if (kode >= 100) Videoer.sperret(SpillerActivity.this, p.id); if (++sperrede < 5 && nr + 1 < liste.size()) { sekSett = 5; neste(true); } else feil("Denne videoen kan ikke vises."); return; }
                boolean gar = o.getBoolean("g"); if (gar) { sekSett++; sperrede = 0; if (!yt) js(TEKSTING); } long t = (long) o.getDouble("t"), dd = (long) o.getDouble("d");
                if (gar && !startet) { startet = true; venter.setVisibility(View.GONE); if (fram) midt.setVisibility(View.VISIBLE); hoved.postDelayed(skjuler, 5000); }
                slutter = !gar ? 0 : kanal ? p.slutt : dd > 0 ? System.currentTimeMillis() + (dd - t) * 1000 : 0;
                if (startet && !kanal && dd > 0) {
                    pos = t; lengde = dd; oppdater();
                    boolean ferdig = o.getBoolean("e") || iSlutten(t, dd);
                    if (t > 30 && (Math.abs(t - lagret) >= 10 || ferdig)) { lagret = t; Nrk.lagre(SpillerActivity.this, p, t, dd, ferdig); }
                    if (o.getBoolean("e") && !slutt) { slutt = true; if (yt) neste(true); else ferdigSett(); return; }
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
    private LinearLayout tvKnapp;
    /** TV-en tar over der hun er. Knappen vises bare når TV-en faktisk svarer. */
    private void tilTv() { if (!Fjernsyn.finnes()) { tvKnapp.setVisibility(View.GONE); return; } js("var p=window.player;p&&p.pause()"); if (startet && !kanal && pos > 30) Nrk.lagre(this, p, pos, lengde, false); Fjernsyn.spill(this, p, kanal ? 0 : pos); FjernActivity.vis(this); finish(); }
    private void settPause(boolean paa) { pause = paa; js("var p=window.player;p&&p." + (paa ? "pause" : "play") + "()"); visSymbol(); visKnapper(); }
    private final Runnable skjuler = () -> { if (!pause && startet) skjul(); };
    private void visKnapper() { boolean ny = !fram; fram = true; tvKnapp.setVisibility(Fjernsyn.finnes() ? View.VISIBLE : View.GONE); topp.setVisibility(View.VISIBLE); bunn.setVisibility(kanal ? View.GONE : View.VISIBLE); volum.setVisibility(View.VISIBLE); if (startet && (spoler == null || !spoler.drar())) midt.setVisibility(View.VISIBLE); if (ny) { for (View v : new View[]{topp, bunn, volum, midt}) { v.setAlpha(0f); v.animate().alpha(1).setDuration(200); } } hoved.removeCallbacks(skjuler); hoved.postDelayed(skjuler, 6000); }
    private void skjul() { fram = false; tvKnapp.setVisibility(View.GONE); topp.setVisibility(View.GONE); bunn.setVisibility(View.GONE); volum.setVisibility(View.GONE); midt.setVisibility(View.GONE); }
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
        LinearLayout v = panel(s); TextView k = MenyActivity.pille(this, "Prøv i NRK-appen", 32, 0); k.setPadding(d(40), 0, d(40), 0); k.setOnClickListener(x -> iAppen()); if (yt) k.setVisibility(View.GONE); rad(v, k);
    }
    private LinearLayout panel(String s) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER); v.setBackgroundColor(0xFF1E1018); v.setClickable(true);
        TextView t = tekst(s, 42); t.setGravity(Gravity.CENTER); t.setPadding(d(40), 0, d(40), d(24)); v.addView(t);
        rot.addView(v, new FrameLayout.LayoutParams(-1, -1)); return v;
    }
    private void rad(LinearLayout v, TextView k) {
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); r.setPadding(0, d(36), 0, 0);
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setBackground(MenyActivity.flate(this, 0xFF6E5560, 20)); til.setOnClickListener(x -> finish());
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
    @Override protected void onDestroy() { if (yt && p != null) Videoer.videre(this, p, sekSett); hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); if (stor != null) stor.slipp(); if (nett != null) nett.destroy(); super.onDestroy(); }
}
