package no.willumsen.bestemormeny;

import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

/**
 * Taxi hjemmefra i tre steg: hvor, bekreft, bestill. Fyller ut nettskjemaet til Nordland Taxi (07550.no).
 * Den siste knappen trykker hun på selv. På prøvenettbrettet er den sperret, så ingen ekte taxi blir sendt.
 */
public class TaxiActivity extends Side {
    private String[] til; private boolean skjema; private WebView nett; private TextView venter; private long apnet; private View nettside; private LinearLayout bunn;

    @Override void tegn() { if (skjema) { if (nettside != null) vis(nettside); } else if (til != null) bekreft(); else steder(); }
    @Override public void onBackPressed() { if (skjema) { lukk(); skjema = false; tegn(); } else if (til != null) { til = null; tegn(); } else super.onBackPressed(); }
    @Override protected void onDestroy() { lukk(); super.onDestroy(); }
    private void lukk() { hoved.removeCallbacksAndMessages(null); if (nett != null) { nett.destroy(); nett = null; } nettside = null; }

    private void steder() {
        LinearLayout rot = ramme("Hvor skal du?", null); List<String[]> a = Oppsett.les(this).taxi; JSONObject l = Lokalt.les(this);
        if (a.isEmpty() || l.optString("adresse").isEmpty() || l.optString("telefon").isEmpty()) { TextView t = tekst("Taxi er ikke satt opp ennå.\nRing 07550 for å bestille.", 40); t.setGravity(Gravity.CENTER); rot.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); return; }
        int kol = staende() ? 2 : 3, rader = 2;
        for (int r = 0; r < Math.max(rader, (Math.min(6, a.size()) + kol - 1) / kol); r++) {
            LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false);
            for (int k = 0; k < kol; k++) { int i = r * kol + k; if (i >= Math.min(6, a.size())) { rad.addView(new Space(this), lp(0, -1, 1, 12)); continue; }
                String[] s = a.get(i); LinearLayout v = kort(); v.setGravity(Gravity.CENTER); TextView e = tekst(s[1], 64); e.setIncludeFontPadding(false); e.setGravity(Gravity.CENTER); v.addView(e); TextView n = tekst(s[0], 32); n.setGravity(Gravity.CENTER); n.setPadding(d(12), d(10), d(12), 0); v.addView(n); v.setOnClickListener(x -> { til = s; tegn(); }); rad.addView(v, lp(0, -1, 1, 12)); }
            rot.addView(rad, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        TextView t = dus("Skal du et annet sted, eller tilbake hjem? Ring 07550.", 26); t.setGravity(Gravity.CENTER); t.setPadding(0, d(8), 0, d(4)); rot.addView(t); vis(rot);
    }
    private void bekreft() {
        LinearLayout rot = ramme("Taxi", null), m = kol(); m.setGravity(Gravity.CENTER); JSONObject l = Lokalt.les(this);
        TextView a = tekst("🚕", 90); a.setGravity(Gravity.CENTER); m.addView(a);
        TextView t = tekst("Fra " + l.optString("adresse").split(",")[0] + "\ntil " + til[0] + "\nså fort som mulig", 46); t.setGravity(Gravity.CENTER); m.addView(t);
        TextView u = dus("Du får beskjed på mobilen. Du betaler i bilen.", 28); u.setGravity(Gravity.CENTER); u.setPadding(0, d(14), 0, d(30)); m.addView(u);
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); r.addView(mork("Nei, avbryt", 36, v -> finish()), lp(-2, -2, 0, 18)); TextView j = lys("Ja, gå videre", 40, v -> apne()); j.setMinHeight(d(96)); r.addView(j, lp(-2, -2, 0, 18)); m.addView(r);
        rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }

    private void apne() {
        skjema = true; apnet = SystemClock.elapsedRealtime(); LinearLayout rot = ramme("Bestill taxi", null); FrameLayout f = new FrameLayout(this);
        if (Dev.pa(this)) { WebView.setWebContentsDebuggingEnabled(true); TextView p = tekst("Prøvenettbrett: bestillingen er sperret, ingen taxi blir sendt.", 24); p.setTextColor(ROD); p.setGravity(Gravity.CENTER); rot.addView(p); }
        nett = new WebView(this); WebSettings s = nett.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setTextZoom(100); nett.setBackgroundColor(Color.WHITE);
        final boolean prove = Dev.pa(this);
        nett.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest q) {
                String sti = String.valueOf(q.getUrl().getPath()).toLowerCase(Locale.ROOT);
                if (NettActivity.erReklame(q.getUrl().getHost()) || prove && !q.getMethod().equals("GET") && sti.contains("book") && !sti.contains("price")) return new WebResourceResponse("text/plain", "utf-8", 403, "Sperret", null, new ByteArrayInputStream(new byte[0]));
                return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return !"www.07550.no".equals(r.getUrl().getHost()); }
            @Override public void onReceivedError(WebView w, WebResourceRequest r, WebResourceError e) { if (r.isForMainFrame()) feil(); }
            @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail d) { finish(); return true; }
        });
        f.addView(nett, new FrameLayout.LayoutParams(-1, -1)); venter = tekst("Fyller ut bestillingen …", 40); venter.setGravity(Gravity.CENTER); venter.setBackgroundColor(getColor(R.color.bunn)); venter.setClickable(true); f.addView(venter, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1); p.topMargin = d(12); rot.addView(f, p);
        bunn = new LinearLayout(this); bunn.setGravity(Gravity.CENTER); bunn.setPadding(0, d(12), 0, 0); bunn.setVisibility(View.GONE); rot.addView(bunn); nettside = rot; vis(rot);
        nett.loadUrl("https://www.07550.no/bestill-taxi/#bestill"); hoved.postDelayed(puls, 1500);
    }
    private final Runnable puls = new Runnable() { @Override public void run() {
        if (nett == null) return; JSONObject l = Lokalt.les(TaxiActivity.this); String js;
        try (InputStream i = getAssets().open("taxi.js")) { js = new String(Oppsett.les(i, 50_000), java.nio.charset.StandardCharsets.UTF_8); } catch (IOException e) { feil(); return; }
        String navn = l.optString("navn"), fra = l.optString("adresse");
        nett.evaluateJavascript(js.replace("$DATA", new JSONArray(Arrays.asList(l.optString("telefon").replaceAll("[^0-9+]", "").replaceFirst("^(\\+47|0047)", ""), navn, fra, til[2], Dev.pa(TaxiActivity.this) ? "prove" : "")).toString()), svar -> {
            if (nett == null) return; if (svar != null && svar.startsWith("\"klar:")) { klar(svar.replaceAll("\\D", "")); return; }
            if (SystemClock.elapsedRealtime() - apnet > 45_000) { feil(); return; } hoved.postDelayed(puls, 700);
        });
    } };
    /** Skjemaet er fylt ut. Én stor knapp, og den virker bare én gang. */
    private void klar(String pris) {
        venter.setVisibility(View.GONE); bunn.removeAllViews(); boolean prove = Dev.pa(this);
        if (pris.length() >= 2 && pris.length() <= 5) { TextView t = tekst("Koster høyst " + pris + " kr", 34); t.setPadding(0, 0, d(40), 0); bunn.addView(t); }
        TextView k = lys("Bestill taxi nå", 40, null); k.setMinHeight(d(96)); bunn.addView(k); bunn.setVisibility(View.VISIBLE);
        k.setOnClickListener(v -> {
            k.setOnClickListener(null); bunn.removeAllViews();
            TextView t = tekst(prove ? "Prøve: her ville taxien blitt bestilt." : "", 30); t.setGravity(Gravity.CENTER); bunn.addView(t);
            if (!prove) { t.setText("Sender bestillingen …"); nett.evaluateJavascript("document.querySelector('#bnrSubmitBooking').click()", null); hoved.postDelayed(() -> folg(t, SystemClock.elapsedRealtime()), 1500); }
        });
    }
    /** Taxisentralen kan be om en kode på SMS før bilen er bestilt. Vi sier aldri at den er bestilt før de har bekreftet. */
    private void folg(TextView t, long fra) {
        if (nett == null) return;
        nett.evaluateJavascript("(function(){var s=function(e){return e.offsetParent!==null&&e.getBoundingClientRect().width>0};if([].some.call(document.querySelectorAll('input[maxlength=\"1\"]'),s))return 'kode';if([].some.call(document.querySelectorAll('[id^=bnrBookingConfirmation]'),function(e){return s(e)&&/[a-zæøå]{3}/i.test(e.innerText)}))return 'ok';return ''})()", svar -> {
            if (nett == null) return;
            if (svar.contains("ok")) { t.setText("✓ Taxien er bestilt"); t.setTextColor(GRONN); return; }
            if (svar.contains("kode")) t.setText("Du får en kode på mobilen. Skriv den inn her på skjermen.");
            else if (SystemClock.elapsedRealtime() - fra > 25_000) t.setText("Får du en kode på SMS, skriv den inn her. Ellers ring 07550.");
            if (SystemClock.elapsedRealtime() - fra < 300_000) hoved.postDelayed(() -> folg(t, fra), 1500);
        });
    }
    private void feil() {
        if (isDestroyed()) return; lukk(); LinearLayout rot = ramme("Taxi", null); TextView t = tekst("Det går ikke å bestille på nettet akkurat nå.\nRing 07550.", 44); t.setGravity(Gravity.CENTER); rot.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); nettside = rot; vis(rot);
    }
}
