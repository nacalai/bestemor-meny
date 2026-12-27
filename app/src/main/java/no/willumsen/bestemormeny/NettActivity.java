package no.willumsen.bestemormeny;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/**
 * Viser én nettside med stor tilbakeknapp, uten adresselinje, faner eller reklame.
 * Med «les» vises artikler som ren tekst og bilder. Saker bak betalingsmur gir en vennlig beskjed.
 */
public class NettActivity extends Skjerm {
    private static final String[] REKLAME = {"doubleclick.net", "googlesyndication.com", "googletagservices.com", "googletagmanager.com", "google-analytics.com",
        "googleadservices.com", "adnxs.com", "adform.net", "criteo.com", "criteo.net", "pubmatic.com", "rubiconproject.com", "taboola.com", "outbrain.com",
        "amazon-adsystem.com", "scorecardresearch.com", "chartbeat.com", "chartbeat.net", "cxense.com", "cxpublic.com", "kilkaya.com", "smartadserver.com",
        "hotjar.com", "facebook.net", "openx.net", "casalemedia.com", "adsrvr.org", "teads.tv", "strossle.com", "strossle.it", "readpeak.com", "seedtag.com",
        "privacy-mgmt.com", "didomi.io", "cookiebot.com", "consensu.org", "delta-projects.com", "adnami.io", "relevant-digital.com", "tns-cs.net", "imrworldwide.com"};
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private WebView nett; private TextView venter, videre; private LinearLayout bunn;
    private View fullskjerm; private WebChromeClient.CustomViewCallback fullSvar;
    private boolean les, ferdig, vises; private String adresse;

    static boolean erReklame(String vert) {
        if (vert == null) return false;
        for (String r : REKLAME) if (vert.equals(r) || vert.endsWith("." + r)) return true;
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        adresse = getIntent().getStringExtra("adresse"); les = getIntent().getBooleanExtra("les", false);
        int l = MenyActivity.dp(this, 14);
        LinearLayout rot = new LinearLayout(this);
        rot.setOrientation(LinearLayout.VERTICAL);
        LinearLayout topp = new LinearLayout(this);
        topp.setPadding(l * 2, l, l * 2, l); topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = tekst(getIntent().getStringExtra("tekst"), 34);
        topp.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake);
        til.setOnClickListener(v -> onBackPressed());
        topp.addView(til);
        rot.addView(topp);

        FrameLayout midt = new FrameLayout(this);
        nett = new WebView(this);
        WebSettings s = nett.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setTextZoom(les ? 100 : 120);
        s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setMediaPlaybackRequiresUserGesture(false);
        nett.setBackgroundColor(getColor(R.color.bunn));
        nett.setWebViewClient(new WebViewClient() {
            @SuppressLint("ResourceType") // skrifter kan åpnes som rådata
            @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest r) {
                if ("skrift.invalid".equals(r.getUrl().getHost())) return new WebResourceResponse("font/ttf", null, 200, "OK", Collections.singletonMap("Access-Control-Allow-Origin", "*"), getResources().openRawResource(R.font.nunito));
                return !r.isForMainFrame() && erReklame(r.getUrl().getHost()) ? new WebResourceResponse("text/plain", "utf-8", 204, "No Content", null, new ByteArrayInputStream(new byte[0])) : null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return !"https".equals(r.getUrl().getScheme()) || (r.isForMainFrame() && erReklame(r.getUrl().getHost())); }
            @Override public void onPageCommitVisible(WebView w, String u) { if (vises) vis(); }
            @Override public void onPageFinished(WebView w, String u) { if (les && !ferdig) hoved.postDelayed(() -> rens(), 400); }
            @Override public void onReceivedError(WebView w, WebResourceRequest r, WebResourceError e) {
                if (!r.isForMainFrame()) return;
                ferdig = true; vis();
                w.loadDataWithBaseURL(null, "<body style='font:28px sans-serif;padding:40px;color:#3C1F2D'>Siden er ikke tilgjengelig akkurat nå. Prøv igjen litt senere.</body>", "text/html", "utf-8", null);
            }
            @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail d) { finish(); return true; }
        });
        nett.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View v, CustomViewCallback c) {
                fullskjerm = v; fullSvar = c;
                ((ViewGroup) getWindow().getDecorView()).addView(v, new FrameLayout.LayoutParams(-1, -1));
            }
            @Override public void onHideCustomView() {
                if (fullskjerm == null) return;
                ((ViewGroup) getWindow().getDecorView()).removeView(fullskjerm);
                fullskjerm = null; fullSvar.onCustomViewHidden();
            }
        });
        midt.addView(nett, new FrameLayout.LayoutParams(-1, -1));
        venter = tekst("Henter saken …", 34); venter.setGravity(Gravity.CENTER); venter.setBackgroundColor(getColor(R.color.bunn));
        venter.setVisibility(les ? View.VISIBLE : View.GONE);
        midt.addView(venter, new FrameLayout.LayoutParams(-1, -1));
        rot.addView(midt, new LinearLayout.LayoutParams(-1, 0, 1));

        // Store knapper, så hun slipper å dra med fingeren.
        bunn = new LinearLayout(this);
        bunn.setPadding(l * 2, l, l * 2, l);
        TextView opp = MenyActivity.pille(this, "Opp", 30, R.drawable.opp);
        opp.setOnClickListener(v -> nett.pageUp(false));
        videre = MenyActivity.pille(this, "Les videre", 30, R.drawable.ned);
        videre.setOnClickListener(v -> nett.pageDown(false));
        bunn.addView(opp); bunn.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1)); bunn.addView(videre);
        bunn.setVisibility(les ? View.GONE : View.VISIBLE);
        rot.addView(bunn);
        setContentView(rot);
        MenyActivity.rent(this);
        if (adresse == null || !adresse.startsWith("https://")) { finish(); return; }
        // Med abonnement må avisens egen innlogging være med, og da åpnes siden i nettleseren.
        // Er saken klar, skal ikke «Henter saken» rekke å blinke.
        if (les) { venter.setAlpha(0); venter.animate().alpha(1).setStartDelay(400).setDuration(150); }
        if (les && !getIntent().getBooleanExtra("abonnement", false)) Leser.hos(this).les(adresse, o -> { if (isDestroyed()) return; if (o == null) apneSiden(); else { ferdig = true; visSak(o); } });
        else apneSiden();
    }
    private void apneSiden() {
        nett.loadUrl(adresse);
        if (les) hoved.postDelayed(this::rens, 12_000);
    }

    private final long start = SystemClock.elapsedRealtime(); private boolean malt;
    private void vis() { if (!malt) { malt = true; android.util.Log.i("Meny", "Saken framme etter " + (SystemClock.elapsedRealtime() - start) + " ms" + (vises ? "" : ", avisens side")); } venter.setVisibility(View.GONE); bunn.setVisibility(View.VISIBLE); }

    private void rens() {
        if (ferdig || isDestroyed()) return;
        ferdig = true;
        String kode;
        try (InputStream i = getAssets().open("Readability.js"); InputStream k = getAssets().open("les.js")) {
            kode = "(function(){try{" + new String(Oppsett.les(i, 500_000), StandardCharsets.UTF_8) + "\n" + new String(Oppsett.les(k, 100_000), StandardCharsets.UTF_8)
                + "\nreturn JSON.stringify(lesArtikkel(document));}catch(e){return JSON.stringify({ok:false})}})()";
        } catch (IOException e) { vis(); return; }
        nett.evaluateJavascript(kode, svar -> {
            if (isDestroyed()) return;
            try {
                visSak(new JSONObject((String) new JSONTokener(svar).nextValue()));
            } catch (JSONException | ClassCastException e) { vis(); }
        });
    }
    private void visSak(JSONObject o) {
        // Uten abonnement vises aldri kjøpstilbud eller reklamesider. Saken fjernes også fra lista.
        if (!o.optBoolean("ok") && !getIntent().getBooleanExtra("abonnement", false)) {
            Nyheter.merkLast(this, adresse); venter.setPadding(60, 0, 60, 0); venter.setText("Denne saken går det ikke an å lese her.\n\nTrykk på Tilbake for å lese noe annet."); nett.loadUrl("about:blank"); return;
        }
        if (!o.optBoolean("ok")) { nett.getSettings().setTextZoom(120); vis(); return; }
        String bilde = o.optString("bilde"), egne = String.valueOf(getIntent().getStringExtra("bilde")); if (bilde.isEmpty() && !egne.equals("null")) bilde = egne; long tid = getIntent().getLongExtra("tid", 0);
        String naar = tid > 0 ? Nyheter.naar(tid) : "", navn = o.optString("forfatter"), hvem = navn.isEmpty() ? naar : naar.isEmpty() ? navn : navn + ", " + naar;
        String side = "<!doctype html><html lang=no><meta charset=utf-8><meta http-equiv=Content-Security-Policy content=\"script-src 'none'\"><meta name=viewport content='width=device-width,initial-scale=1'>"
            + "<style>@font-face{font-family:N;src:url(https://skrift.invalid/n.ttf);font-display:swap}body{margin:0;padding:8px 40px 60px;background:#FFF4EA;color:#3C1F2D;font:27px/1.6 sans-serif;overflow-wrap:break-word}"
            + "h1{font:800 46px/1.18 N,sans-serif;margin:10px 0 14px}h2,h3,h4{font:800 32px/1.25 N,sans-serif;margin:38px 0 8px}.i{font-size:31px;line-height:1.45;font-weight:600;margin:0 0 20px}.f{font-size:21px;line-height:1.4;color:#6E5560;margin:0 0 22px}"
            + "img{display:block;margin:0 auto 26px;max-width:100%;max-height:60vh;width:auto;height:auto;border-radius:24px}figure{margin:28px 0}figure img{margin-bottom:0}figcaption,figcaption *{font-size:20px;line-height:1.4;color:#6E5560;margin:8px 0 0}"
            + "p{margin:0 0 24px}ul,ol{padding-left:32px}li{margin-bottom:10px}blockquote{flex:1 1 0;min-width:0;margin:0}.q{display:flex;gap:32px;align-items:center;margin:34px 0;padding:26px 30px;background:#fff;border-radius:28px;break-inside:avoid}.q figure{flex:0 0 42%;margin:0}.q img{margin:0;width:100%;max-height:56vh;object-fit:contain}.q figcaption{margin:8px 0 0;font-size:18px}.q p{font:800 30px/1.35 N,sans-serif;margin:0}.q footer{margin-top:14px;font-size:22px;color:#6E5560}.t{display:flex;gap:36px;align-items:flex-start;margin:6px 0 26px}.t>div{flex:1 1 0;min-width:0}.t>figure{flex:0 0 46%;margin:4px 0 0}.t img{margin:0;width:100%;max-height:64vh;object-fit:cover}.t .f{margin:0}.m h1{font-size:38px;margin:2px 0 10px}.m .i{font-size:26px;line-height:1.4;margin:0 0 14px}.m .f{font-size:19px}.m figcaption{font-size:18px}.b{max-width:980px}.b figcaption{margin-bottom:28px}@media(max-width:700px){.t{display:block}}</style>"
            + (bilde.startsWith("https://") ? "<div class='t m'>" : "<div class=t>") + "<div><h1>" + trygg(o.optString("tittel").replace("– ", "–\u2060\u00a0")) + "</h1>" + (o.optString("ingress").isEmpty() ? "" : "<p class=i>" + trygg(o.optString("ingress").replace("– ", "–\u2060\u00a0")) + "</p>") + (hvem.isEmpty() ? "" : "<p class=f>" + trygg(hvem) + "</p>")
            + "</div>" + (bilde.startsWith("https://") ? "<figure><img src=\"" + trygg(bilde) + "\">" + (o.optString("bildetekst").isEmpty() ? "" : "<figcaption>" + trygg(o.optString("bildetekst")) + "</figcaption>") + "</figure>" : "") + "</div><div class=b>" + o.optString("html") + "</div>";
        vises = true; nett.loadDataWithBaseURL(adresse, side, "text/html", "utf-8", null); int ord = o.optInt("ord", 200);
        hoved.postDelayed(() -> { nett.clearHistory(); vis(); folgMed(ord); }, 700); // reserve hvis nettvisningen ikke sier fra
    }
    /**
     * Saken regnes som lest først når hun har vært nederst, og har hatt den åpen så lenge at teksten kan være lest:
     * en tredel av tiden 200 ord i minuttet ville tatt, og minst åtte sekunder.
     */
    private void folgMed(int ord) {
        final long minst = Math.max(8_000L, ord * 60_000L / 200 / 3);
        hoved.postDelayed(new Runnable() {
            long framme = 0; boolean nederst = false;
            @Override public void run() {
                if (isDestroyed()) return;
                if (hasWindowFocus()) framme += 1000;
                if (nett.getContentHeight() > 0 && nett.getContentHeight() * getResources().getDisplayMetrics().density - nett.getScrollY() - nett.getHeight() < MenyActivity.dp(NettActivity.this, 140)) nederst = true;
                if (nederst && framme >= minst) { Nyheter.merkLest(NettActivity.this, adresse); return; }
                hoved.postDelayed(this, 1000);
            }
        }, 1000);
    }
    private static String trygg(String s) { return android.text.TextUtils.htmlEncode(s); }

    private TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(MenyActivity.PLOMME); t.setTypeface(MenyActivity.skrift(this)); return t; }
    @Override public void onBackPressed() {
        if (fullskjerm != null) nett.getWebChromeClient().onHideCustomView();
        else if (!les && nett.canGoBack()) nett.goBack();
        else finish();
    }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onStop() { super.onStop(); nett.onPause(); }
    @Override protected void onStart() { super.onStart(); nett.onResume(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); nett.destroy(); super.onDestroy(); }
}
