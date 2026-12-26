package no.willumsen.bestemormeny;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.*;

/** Viser én nettside med stor tilbakeknapp. Ingen adresselinje, faner eller nedlasting. */
public class NettActivity extends Activity {
    private WebView nett;
    private View fullskjerm;
    private WebChromeClient.CustomViewCallback fullSvar;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout rot = new LinearLayout(this);
        rot.setOrientation(LinearLayout.VERTICAL);
        LinearLayout topp = new LinearLayout(this);
        int l = MenyActivity.dp(this, 14);
        topp.setPadding(l, l, l, l); topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView til = MenyActivity.tydelig(this, "Tilbake", 34);
        til.setOnClickListener(v -> onBackPressed());
        topp.addView(til);
        TextView t = new TextView(this);
        t.setText(getIntent().getStringExtra("tekst")); t.setTextSize(34); t.setTextColor(0xFF10222E); t.setPadding(l * 2, 0, 0, 0);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        topp.addView(t);
        rot.addView(topp);
        nett = new WebView(this);
        WebSettings s = nett.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setTextZoom(120);
        s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setMediaPlaybackRequiresUserGesture(false);
        nett.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return !"https".equals(r.getUrl().getScheme()); }
            @Override public void onReceivedError(WebView w, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) w.loadDataWithBaseURL(null, "<body style='font:28px sans-serif;padding:40px;color:#10222E'>Siden er ikke tilgjengelig akkurat nå. Prøv igjen litt senere.</body>", "text/html", "utf-8", null);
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
        rot.addView(nett, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(rot);
        MenyActivity.rent(this);
        String a = getIntent().getStringExtra("adresse");
        if (a == null || !a.startsWith("https://")) { finish(); return; }
        nett.loadUrl(a);
    }
    @Override public void onBackPressed() {
        if (fullskjerm != null) nett.getWebChromeClient().onHideCustomView();
        else if (nett.canGoBack()) nett.goBack();
        else finish();
    }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onStop() { super.onStop(); nett.onPause(); }
    @Override protected void onStart() { super.onStart(); if (nett != null) nett.onResume(); }
    @Override protected void onDestroy() { if (nett != null) nett.destroy(); super.onDestroy(); }
}
