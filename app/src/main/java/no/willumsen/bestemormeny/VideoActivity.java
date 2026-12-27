package no.willumsen.bestemormeny;

import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Video som en strøm: den første spiller med en gang, og hun blar oppover for neste. Temaene øverst, lyd, hjerte og neste til høyre.
 * YouTubes egen spiller viser bildet, men uten menyen, forslagene og kommentarene.
 */
public class VideoActivity extends Skjerm {
    private static final int NATT = KinoActivity.NATT, KANT = 36, KOLONNE = 128; private static final String BASE = "https://no.willumsen.bestemormeny"; private static final long HVILE = 45 * 60_000L;
    private final Handler hoved = new Handler(Looper.getMainLooper()); private final ExecutorService bak = Executors.newFixedThreadPool(3);
    private int valgt = Videoer.FOR_DEG, nr = -1, runde, feil, bredde, bildeH, venstre; private String tittel = ""; private boolean pause, vist, ferdig, klar; private String venter = ""; private long lastet, sistRort, sekSett, lagret;
    private List<Nrk.Program> liste = new ArrayList<>(); private FrameLayout rot, innhold; private Bla rull; private WebView nett; private TextView melding; private ImageView hjerte;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); RadioService.stopp(this); setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC); sistRort = SystemClock.elapsedRealtime();
        String l = getIntent().getStringExtra("liste"); if (l != null) { liste = Videoer.av(l); tittel = getIntent().getStringExtra("tittel"); valgt = -9; } bygg(); if (l != null) vis(Math.max(0, getIntent().getIntExtra("nr", 0))); else hent();
    }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); if (nett != null) nett.onResume(); if (nr >= 0 && !pause) js("p&&p.playVideo&&p.playVideo()"); hoved.removeCallbacks(puls); hoved.postDelayed(puls, 500); }
    @Override protected void onPause() { hoved.removeCallbacks(puls); if (nett != null) { js("p&&p.pauseVideo&&p.pauseVideo()"); nett.onPause(); } KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { gaVidere(); hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); if (nett != null) { ViewGroup f = (ViewGroup) nett.getParent(); if (f != null) f.removeView(nett); nett.destroy(); nett = null; } super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); int n = Math.max(0, nr); bygg(); if (!liste.isEmpty()) vis(n); }
    @Override public void onUserInteraction() { super.onUserInteraction(); sistRort = SystemClock.elapsedRealtime(); }

    private void bygg() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics(); boolean hoyt = m.heightPixels > m.widthPixels; int topp = d(104), h = m.heightPixels - topp, plass = m.widthPixels - 2 * d(KANT) - (hoyt ? 0 : d(KOLONNE + 20)); rot = new FrameLayout(this); rot.setBackgroundColor(NATT);
        bildeH = Math.min(plass * 9 / 16, h - d(92 + 72)); bredde = bildeH * 16 / 9; venstre = d(KANT) + (plass - bredde) / 2; rull = new Bla(this, this::spill); rull.hoyde = bildeH + d(92 + 14); innhold = new FrameLayout(this); rull.addView(innhold); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -1); p.topMargin = topp; rot.addView(rull, p);

        LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); l.setPadding(d(KANT), d(12), d(KANT), 0); l.setBackgroundColor(NATT); if (valgt == -9) { TextView t = tekst(tittel, 36); t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END); l.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); }
        else {
            LinearLayout s = brikke("Søk", R.drawable.sok, false); s.setOnClickListener(v -> startActivity(new Intent(this, SokActivity.class).putExtra("forst", "video"))); l.addView(s); HorizontalScrollView r = new HorizontalScrollView(this); r.setHorizontalScrollBarEnabled(false); r.setOverScrollMode(View.OVER_SCROLL_NEVER); r.setHorizontalFadingEdgeEnabled(true); r.setFadingEdgeLength(d(50)); LinearLayout t = new LinearLayout(this); r.addView(t); LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, -2, 1); rp.leftMargin = d(16); rp.rightMargin = d(16); l.addView(r, rp);
            List<Integer> valg = new ArrayList<>(); valg.add(Videoer.FOR_DEG); if (Videoer.harLikt(this) || valgt == Videoer.LIKT) valg.add(Videoer.LIKT); List<Oppsett.Video> tema = Oppsett.les(this).video; for (int i = 0; i < tema.size(); i++) valg.add(i);
            for (int i : valg) { LinearLayout b = brikke(i == Videoer.FOR_DEG ? "For deg" : i == Videoer.LIKT ? "Det jeg liker" : tema.get(i).navn, i == Videoer.LIKT ? R.drawable.hjerte : 0, i == valgt); b.setOnClickListener(v -> { if (i == valgt) { rull.til(0, true); return; } valgt = i; hoved.post(() -> { gaVidere(); nr = -1; liste = new ArrayList<>(); js("p&&p.stopVideo&&p.stopVideo()"); int x = r.getScrollX(); bygg(); hent(); HorizontalScrollView ny = (HorizontalScrollView) ((ViewGroup) rot.findViewWithTag("topp")).getChildAt(1); ny.post(() -> ny.scrollTo(x, 0)); }); }); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-2, d(76)); q.rightMargin = d(12); t.addView(b, q); }
        }
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(x -> finish()); l.addView(til); l.setTag("topp"); rot.addView(l, new FrameLayout.LayoutParams(-1, topp));

        if (!hoyt) { LinearLayout k = new LinearLayout(this); k.setOrientation(LinearLayout.VERTICAL); k.setGravity(Gravity.CENTER_HORIZONTAL); k.addView(new Volum(this, true)); FrameLayout f = rund(R.drawable.hjerte, "Jeg liker denne"); hjerte = (ImageView) f.getChildAt(0); f.setOnClickListener(v -> { if (nr < 0) return; boolean ja = Videoer.lik(this, liste.get(nr)); tegnHjerte(ja); f.animate().scaleX(1.18f).scaleY(1.18f).setDuration(110).withEndAction(() -> f.animate().scaleX(1).scaleY(1).setDuration(140)); }); k.addView(f, kp()); FrameLayout n = rund(R.drawable.ned, "Neste video"); n.setOnClickListener(v -> rull.til(rull.naa() + 1, true)); k.addView(n, kp()); FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(d(KOLONNE), -2, Gravity.END | Gravity.TOP); q.topMargin = topp + d(4); q.rightMargin = d(KANT - 12); rot.addView(k, q); }
        else hjerte = null;
        melding = tekst("Finner noe til deg …", 34); melding.setGravity(Gravity.CENTER); melding.setVisibility(liste.isEmpty() ? View.VISIBLE : View.GONE); rot.addView(melding, new FrameLayout.LayoutParams(-1, -1)); setContentView(rot); getWindow().setNavigationBarColor(NATT); MenyActivity.rent(this);
    }
    private LinearLayout.LayoutParams kp() { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(90), d(90)); p.topMargin = d(16); return p; }
    private FrameLayout rund(int symbol, String navn) { FrameLayout f = new FrameLayout(this); GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(0xFF5C3A4A); f.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44FFFFFF), g, null)); ImageView i = new ImageView(this); i.setImageResource(symbol); i.setImageTintList(android.content.res.ColorStateList.valueOf(Color.WHITE)); f.addView(i, new FrameLayout.LayoutParams(d(44), d(44), Gravity.CENTER)); f.setContentDescription(navn); return f; }
    private LinearLayout brikke(String s, int symbol, boolean paa) { LinearLayout k = new LinearLayout(this); k.setGravity(Gravity.CENTER); k.setPadding(d(24), 0, d(26), 0); k.setMinimumHeight(d(76)); GradientDrawable g = new GradientDrawable(); g.setCornerRadius(d(Rad.RUND)); g.setColor(paa ? Color.WHITE : 0xFF5C3A4A); k.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44FFFFFF), g, null)); int f = paa ? MenyActivity.PLOMME : Color.WHITE; if (symbol != 0) { ImageView i = new ImageView(this); i.setImageResource(symbol); i.setImageTintList(android.content.res.ColorStateList.valueOf(f)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(34), d(34)); p.rightMargin = d(12); k.addView(i, p); } TextView t = tekst(s, 31); t.setTextColor(f); t.setMaxLines(1); t.setIncludeFontPadding(false); k.addView(t); k.setSelected(paa); return k; }
    private void tegnHjerte(boolean ja) { if (hjerte != null) hjerte.setImageTintList(android.content.res.ColorStateList.valueOf(ja ? MenyActivity.KORALL : Color.WHITE)); }

    private void hent() { int r = ++runde; melding.setText("Finner noe til deg …"); melding.setVisibility(View.VISIBLE); bak.execute(() -> { List<Nrk.Program> l = Videoer.strom(this, valgt); hoved.post(() -> { if (r != runde || isDestroyed()) return; liste = l; if (l.isEmpty()) { melding.setText("Fikk ikke kontakt akkurat nå. Prøv igjen litt senere."); return; } vis(0); }); }); }
    private void vis(int start) {
        melding.setVisibility(View.GONE); innhold.removeAllViews(); nr = -1; rull.antall = liste.size(); innhold.setMinimumHeight(rull.hoyde * liste.size() + d(80)); for (int i = Math.max(0, start - 1); i <= Math.min(liste.size() - 1, start + 2); i++) kort(i); if (nett == null) lagSpiller(); else if (nett.getParent() != null) ((ViewGroup) nett.getParent()).removeView(nett); innhold.addView(nett, new FrameLayout.LayoutParams(bredde, bildeH)); nett.setAlpha(0); int s = Math.min(start, liste.size() - 1); rull.post(() -> rull.til(s, false));
    }
    private void kort(int i) {
        if (i < 0 || i >= liste.size() || innhold.findViewWithTag(i) != null) return; Nrk.Program p = liste.get(i); LinearLayout k = new LinearLayout(this); k.setTag(i); k.setOrientation(LinearLayout.VERTICAL); FrameLayout f = new FrameLayout(this); f.setBackground(MenyActivity.flate(this, 0xFF3A2430, RUND)); f.setClipToOutline(true); f.setClickable(false); ImageView b = new ImageView(this); b.setScaleType(ImageView.ScaleType.CENTER_CROP); f.addView(b, new FrameLayout.LayoutParams(-1, -1)); bak.execute(() -> { Bitmap x = Nyheter.bilde(p.bilde); if (x != null) hoved.post(() -> b.setImageBitmap(x)); }); k.addView(f, new LinearLayout.LayoutParams(bredde, bildeH));
        TextView t = tekst(p.tittel, 31), u = tekst(p.under, 23); u.setTextColor(0xFFF3D9CC); for (TextView x : new TextView[]{t, u}) { x.setMaxLines(1); x.setEllipsize(TextUtils.TruncateAt.END); x.setIncludeFontPadding(false); x.setPadding(d(6), d(10), d(6), 0); } k.addView(t); k.addView(u); k.setContentDescription(p.tittel); FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(bredde, rull.hoyde); q.leftMargin = venstre; q.topMargin = i * rull.hoyde; k.setOnClickListener(v -> { if (i != nr) rull.til(i, true); }); innhold.addView(k, 0, q);
    }
    private static final int RUND = 22;

    // --- spilleren
    private void lagSpiller() {
        if (Dev.pa(this)) WebView.setWebContentsDebuggingEnabled(true); nett = new WebView(this); WebSettings s = nett.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false); s.setAllowFileAccess(false); s.setAllowContentAccess(false); nett.setBackgroundColor(Color.BLACK); nett.setBackground(MenyActivity.flate(this, Color.BLACK, RUND)); nett.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), d(RUND)); } }); nett.setClipToOutline(true); nett.setVerticalScrollBarEnabled(false);
        klar = false; nett.setWebViewClient(new WebViewClient() { @Override public void onPageFinished(WebView w, String u) { if (klar) return; klar = true; if (!venter.isEmpty()) js(venter); } @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return r.isForMainFrame(); } @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail x) { finish(); return true; } }); nett.setWebChromeClient(new WebChromeClient());
        nett.loadDataWithBaseURL(BASE, "<!doctype html><html lang=no><meta name=viewport content='width=device-width'><style>html,body,#s{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style><div id=s></div><script>var t=-1,feil=0,p,klar=0,vent;function ny(id,s){t=-1;feil=0;if(klar)p.loadVideoById({videoId:id,startSeconds:s});else vent=[id,s]}function uten(){try{p.unloadModule('captions');p.setOption('captions','track',{})}catch(x){}}function onYouTubeIframeAPIReady(){p=new YT.Player('s',{width:'100%',height:'100%',playerVars:{autoplay:1,playsinline:1,rel:0,controls:0,fs:0,disablekb:1,iv_load_policy:3,hl:'no',origin:'" + BASE + "'},events:{onReady:function(){klar=1;if(vent)ny(vent[0],vent[1])},onStateChange:function(e){t=e.data;if(t==1)uten()},onApiChange:function(){uten()},onError:function(e){feil=e.data}}})}</script><script src='https://www.youtube.com/iframe_api'></script></html>", "text/html", "utf-8", null);
    }
    private void js(String s) { if (nett != null) nett.evaluateJavascript(s, null); }
    /** Bladingen har stoppet på denne. */
    private void spill(int n) {
        if (n >= liste.size() || nett == null || isDestroyed()) return; for (int i = innhold.getChildCount() - 1; i >= 0; i--) { Object t = innhold.getChildAt(i).getTag(); if (t instanceof Integer && Math.abs((Integer) t - n) > 4) innhold.removeViewAt(i); } for (int i = n - 1; i <= n + 2; i++) kort(i); if (n == nr) return;
        gaVidere(); nr = n; Nrk.Program p = liste.get(n), s = Nrk.sett(this, p.id); pause = vist = ferdig = false; lagret = sekSett = 0; lastet = SystemClock.elapsedRealtime(); FrameLayout.LayoutParams q = (FrameLayout.LayoutParams) nett.getLayoutParams(); q.leftMargin = venstre; q.topMargin = n * rull.hoyde; nett.setLayoutParams(q); nett.bringToFront(); nett.animate().cancel(); nett.setAlpha(0); tegnHjerte(Videoer.liker(this, p.id));
        if (!p.id.matches("[A-Za-z0-9_-]{11}")) { hoppOver(); return; } venter = "ny('" + p.id + "'," + (s == null || s.ferdig ? 0 : Math.max(0, s.sett - 4)) + ")"; if (klar) js(venter); hoved.removeCallbacks(puls); hoved.postDelayed(puls, 300);
    }
    private void gaVidere() { if (nr >= 0 && nr < liste.size()) Videoer.videre(this, liste.get(nr), sekSett); }
    private void hoppOver() { if (++feil > 4 || nr + 1 >= liste.size()) { melding.setText("Videoen kan ikke vises akkurat nå."); melding.setVisibility(View.VISIBLE); return; } rull.til(nr + 1, true); }
    private final Runnable puls = new Runnable() { @Override public void run() {
        if (nett == null || nr < 0) return; int n = nr; nett.evaluateJavascript("t+','+feil+','+Math.floor(p&&p.getCurrentTime?p.getCurrentTime():0)+','+Math.floor(p&&p.getDuration?p.getDuration():0)", v -> {
            if (nett == null || n != nr || isDestroyed()) return; String[] x = v.replace("\"", "").split(","); long gaatt = SystemClock.elapsedRealtime() - lastet; if (x.length != 4) { hoved.postDelayed(puls, 500); return; }
            if (!x[1].equals("0") || x[0].equals("-1") && gaatt > 25_000) { android.util.Log.w("Meny", "Video vises ikke: " + v); if (x[1].matches("100|101|150")) Videoer.sperret(VideoActivity.this, liste.get(n).id); hoppOver(); return; }
            if (!vist && (x[0].equals("1") || gaatt > 6000)) { vist = true; nett.animate().alpha(1).setDuration(200); } if (gaatt > 1500) pause = x[0].equals("2");
            if (x[0].equals("1")) { feil = 0; melding.setVisibility(View.GONE); sekSett++; try { long s = Long.parseLong(x[2]), l = Long.parseLong(x[3]); if (s > 15 && l > 0 && Math.abs(s - lagret) >= 5) { lagret = s; Nrk.lagre(VideoActivity.this, liste.get(n), s, l, l - s < 12); } } catch (NumberFormatException ignorert) { } }
            // Ferdig: neste kommer av seg selv, men ikke hele natta hvis hun har sovnet.
            if (x[0].equals("0") && !ferdig) { ferdig = true; Nrk.Program f = liste.get(n); Nrk.lagre(VideoActivity.this, f, f.sek, f.sek, true); if (SystemClock.elapsedRealtime() - sistRort < HVILE && n + 1 < liste.size()) { hoved.postDelayed(() -> { if (n == nr) rull.til(n + 1, true); }, 700); return; } }
            hoved.postDelayed(puls, 1000);
        });
    } };
    private TextView tekst(String x, int st) { TextView t = new TextView(this); t.setText(x); t.setTextSize(st); t.setTextColor(Color.WHITE); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
