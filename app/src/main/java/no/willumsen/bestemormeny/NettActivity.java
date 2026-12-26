package no.willumsen.bestemormeny;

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
public class NettActivity extends Activity {
    private static final String[] REKLAME = {"doubleclick.net", "googlesyndication.com", "googletagservices.com", "googletagmanager.com", "google-analytics.com",
        "googleadservices.com", "adnxs.com", "adform.net", "criteo.com", "criteo.net", "pubmatic.com", "rubiconproject.com", "taboola.com", "outbrain.com",
        "amazon-adsystem.com", "scorecardresearch.com", "chartbeat.com", "chartbeat.net", "cxense.com", "cxpublic.com", "kilkaya.com", "smartadserver.com",
        "hotjar.com", "facebook.net", "openx.net", "casalemedia.com", "adsrvr.org", "teads.tv", "strossle.com", "strossle.it", "readpeak.com", "seedtag.com",
        "privacy-mgmt.com", "didomi.io", "cookiebot.com", "consensu.org", "delta-projects.com", "adnami.io", "relevant-digital.com", "tns-cs.net", "imrworldwide.com"};
    private final Handler hoved = new Handler(Looper.getMainLooper());
    private WebView nett; private TextView venter, videre; private LinearLayout bunn;
    private View fullskjerm; private WebChromeClient.CustomViewCallback fullSvar;
    private boolean les, ferdig; private String adresse;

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
            @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest r) {
                return !r.isForMainFrame() && erReklame(r.getUrl().getHost()) ? new WebResourceResponse("text/plain", "utf-8", 204, "No Content", null, new ByteArrayInputStream(new byte[0])) : null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return !"https".equals(r.getUrl().getScheme()) || (r.isForMainFrame() && erReklame(r.getUrl().getHost())); }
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
        nett.loadUrl(adresse);
        if (les) hoved.postDelayed(this::rens, 12_000);
    }

    private void vis() { venter.setVisibility(View.GONE); bunn.setVisibility(View.VISIBLE); }

    private void rens() {
        if (ferdig || isDestroyed()) return;
        ferdig = true;
        String bibliotek;
        try (InputStream i = getAssets().open("Readability.js")) { bibliotek = new String(Oppsett.les(i, 500_000), StandardCharsets.UTF_8); }
        catch (IOException e) { vis(); return; }
        String kode = "(function(){try{" + bibliotek + "\n"
            + "var laast=/\"isAccessibleForFree\"\\s*:\\s*\"?false/i.test(document.documentElement.innerHTML);"
            // Logoer, ikoner og småbilder skal ikke blåses opp til full bredde.
            + "var doc=document.cloneNode(true),kopi=Array.from(doc.querySelectorAll('img'));"
            + "Array.from(document.querySelectorAll('img')).forEach(function(x,i){var k=kopi[i];if(!k)return;"
            + "var u=(x.currentSrc||x.getAttribute('src')||x.getAttribute('data-src')||'').toLowerCase(),b=x.naturalWidth||0,w=parseInt(x.getAttribute('width'))||0;"
            + "if((b>1&&b<300)||(w>0&&w<300)||/\\.svg|logo|icon|ikon|avatar|byline|profil|teasers|gfx\\//.test(u)||x.closest('header,nav,footer,aside'))k.remove();});"
            + "doc.querySelectorAll('a[href^=\"#\"]').forEach(function(x){x.remove()});"
            + "var a=new Readability(doc).parse();"
            + "if(laast)return JSON.stringify({ok:false,laast:true});if(!a||a.length<350)return JSON.stringify({ok:false});"
            + "var d=new DOMParser().parseFromString(a.content,'text/html');"
            + "d.querySelectorAll('script,style,iframe,form,button,input,svg,video,audio,object,embed,noscript').forEach(function(x){x.remove()});"
            + "d.querySelectorAll('a').forEach(function(x){x.replaceWith.apply(x,Array.from(x.childNodes))});"
            + "d.querySelectorAll('*').forEach(function(x){Array.from(x.attributes).forEach(function(t){if(['src','srcset','sizes','alt'].indexOf(t.name)<0)x.removeAttribute(t.name)})});"
            + "var m=document.querySelector('meta[property=\"og:image\"]');"
            + "return JSON.stringify({ok:true,tittel:a.title||'',forfatter:a.byline||'',html:d.body.innerHTML,bilde:(m&&!d.querySelector('img')&&!/logo|gfx\\/|\\/api\\/og\\//.test(m.content))?m.content:''});"
            + "}catch(e){return JSON.stringify({ok:false})}})()";
        nett.evaluateJavascript(kode, svar -> {
            if (isDestroyed()) return;
            try {
                JSONObject o = new JSONObject((String) new JSONTokener(svar).nextValue());
                // Uten abonnement vises aldri kjøpstilbud eller reklamesider. Saken fjernes også fra lista.
                if (!o.getBoolean("ok") && !getIntent().getBooleanExtra("abonnement", false)) {
                    Nyheter.merkLast(this, adresse);
                    venter.setPadding(60, 0, 60, 0);
                    venter.setText("Denne saken går det ikke an å lese her.\n\nTrykk på Tilbake for å lese noe annet.");
                    nett.loadUrl("about:blank"); return;
                }
                if (!o.getBoolean("ok")) { nett.getSettings().setTextZoom(120); vis(); return; }
                String bilde = o.getString("bilde");
                String side = "<!doctype html><meta charset=utf-8><meta http-equiv=Content-Security-Policy content=\"script-src 'none'\"><meta name=viewport content='width=device-width,initial-scale=1'>"
                    + "<style>body{margin:0 auto;padding:12px 36px 60px;max-width:900px;background:#FFF4EA;color:#3C1F2D;font:27px/1.6 sans-serif;overflow-wrap:anywhere}"
                    + "h1{font-size:44px;line-height:1.2;margin:8px 0 18px}h2,h3{font-size:32px;line-height:1.25;margin:36px 0 8px}img{display:block;margin:0 auto;max-width:100%;max-height:58vh;width:auto;height:auto;border-radius:24px}"
                    + "figure{margin:22px 0}figcaption,.f{font-size:20px;color:#6E5560}p{margin:0 0 24px}ul,ol{padding-left:30px}</style>"
                    + "<h1>" + trygg(o.getString("tittel")) + "</h1>"
                    + (o.getString("forfatter").isEmpty() ? "" : "<p class=f>" + trygg(o.getString("forfatter")) + "</p>")
                    + (bilde.startsWith("https://") ? "<img src=\"" + trygg(bilde) + "\">" : "")
                    + o.getString("html");
                nett.loadDataWithBaseURL(adresse, side, "text/html", "utf-8", null);
                hoved.postDelayed(() -> { nett.clearHistory(); vis(); }, 350);
            } catch (JSONException | ClassCastException e) { vis(); }
        });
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
