package no.willumsen.bestemormeny;

import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/** Én video om gangen i YouTubes innebygde avspiller, med våre egne store knapper under. Ingen anbefalinger, søk eller meny. */
public class YtActivity extends Side {
    private static final String BASE = "https://no.willumsen.bestemormeny";
    private final List<Nrk.Program> liste = new ArrayList<>(); private int nr, feil; private boolean slutt, pause; private WebView nett; private TextView knapp; private long apnet, trykt;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); RadioService.stopp(this); setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        try { JSONArray a = new JSONArray(getIntent().getStringExtra("liste")); for (int i = 0; i < a.length(); i++) liste.add(Nrk.Program.av(a.getJSONObject(i))); } catch (JSONException | NullPointerException e) { finish(); return; }
        nr = b != null ? b.getInt("nr") : getIntent().getIntExtra("nr", 0); if (nr >= liste.size()) finish();
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("nr", nr); }
    @Override protected void onPause() { hoved.removeCallbacks(puls); if (nett != null) { js("window.p&&p.pauseVideo&&p.pauseVideo()"); nett.onPause(); } super.onPause(); }
    @Override protected void onDestroy() { lukk(); super.onDestroy(); }
    private void lukk() { hoved.removeCallbacks(puls); if (nett != null) { ViewGroup f = (ViewGroup) nett.getParent(); if (f != null) f.removeView(nett); nett.destroy(); nett = null; } }
    private void js(String s) { if (nett != null) nett.evaluateJavascript(s, null); }

    @Override void tegn() {
        if (isFinishing()) return; if (slutt) { ferdig(); return; } Nrk.Program p = liste.get(nr); LinearLayout rot = ramme(p.tittel, null); ((TextView) ((ViewGroup) rot.getChildAt(0)).getChildAt(0)).setTextSize(30); ((TextView) ((ViewGroup) rot.getChildAt(0)).getChildAt(0)).setEllipsize(android.text.TextUtils.TruncateAt.END); rot.setPadding(d(32), d(20), d(32), d(14));
        boolean ny = nett == null; if (ny) { if (Dev.pa(this)) WebView.setWebContentsDebuggingEnabled(true); nett = new WebView(this); WebSettings s = nett.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false); s.setAllowFileAccess(false); s.setAllowContentAccess(false); nett.setBackgroundColor(Color.BLACK);
            nett.setWebViewClient(new WebViewClient() { @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return r.isForMainFrame(); } @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail x) { finish(); return true; } }); nett.setWebChromeClient(new WebChromeClient()); }
        else { ((ViewGroup) nett.getParent()).removeView(nett); }
        FrameLayout f = new FrameLayout(this); android.util.DisplayMetrics m = getResources().getDisplayMetrics(); int b = Math.min(m.widthPixels - d(64), (m.heightPixels - d(250)) * 16 / 9); f.addView(nett, new FrameLayout.LayoutParams(b, b * 9 / 16, Gravity.CENTER)); FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL); if (!staende()) f.addView(new Volum(this, false), vp); f.setClipChildren(false); rot.addView(f, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); knapp = lys(pause ? "Spill av" : "Pause", 34, v -> { trykt = SystemClock.elapsedRealtime(); pause = !pause; js(pause ? "p.pauseVideo()" : "p.playVideo()"); knapp.setText(pause ? "Spill av" : "Pause"); }); r.addView(knapp); if (nr + 1 < liste.size()) { LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-2, -2); q.leftMargin = d(24); r.addView(mork("Neste video", 34, v -> neste()), q); } rot.addView(r); vis(rot);
        if (ny) last(); else { nett.onResume(); if (!pause) js("window.p&&p.playVideo&&p.playVideo()"); } hoved.removeCallbacks(puls); hoved.postDelayed(puls, 1000);
    }
    private long lagret;
    /** Fortsetter der hun slapp. */
    private long start() { Nrk.Program s = Nrk.sett(this, liste.get(nr).id); lagret = 0; return s == null || s.ferdig ? 0 : Math.max(0, s.sett - 4); }
    private void last() {
        String id = liste.get(nr).id; apnet = SystemClock.elapsedRealtime(); if (!id.matches("[A-Za-z0-9_-]{11}")) { neste(); return; }
        nett.loadDataWithBaseURL(BASE, "<!doctype html><html lang=no><meta name=viewport content='width=device-width'><style>html,body,#s{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style><div id=s></div><script>var t=-1,feil=0,p;function onYouTubeIframeAPIReady(){p=new YT.Player('s',{width:'100%',height:'100%',videoId:'" + id + "',playerVars:{autoplay:1,start:" + start() + ",playsinline:1,rel:0,controls:0,fs:0,disablekb:1,iv_load_policy:3,hl:'no',origin:'" + BASE + "'},events:{onReady:function(e){e.target.playVideo()},onStateChange:function(e){t=e.data},onError:function(e){feil=e.data}}})}</script><script src='https://www.youtube.com/iframe_api'></script></html>", "text/html", "utf-8", null);
    }
    private final Runnable puls = new Runnable() { @Override public void run() {
        if (nett == null) return; nett.evaluateJavascript("t+','+feil+','+Math.floor(p&&p.getCurrentTime?p.getCurrentTime():0)+','+Math.floor(p&&p.getDuration?p.getDuration():0)", v -> {
            if (nett == null) return; String[] x = v.replace("\"", "").split(",");
            if (x.length == 4 && !x[1].equals("0") || x[0].equals("-1") && SystemClock.elapsedRealtime() - apnet > 30_000) { android.util.Log.w("Meny", "Video vises ikke: " + v); if (++feil < 4 && nr + 1 < liste.size()) neste(); else { Toast.makeText(YtActivity.this, "Videoen kan ikke vises akkurat nå", Toast.LENGTH_LONG).show(); finish(); } return; }
            if (SystemClock.elapsedRealtime() - trykt > 2000 && (x[0].equals("2") && !pause || x[0].equals("1") && pause)) { pause = !pause; knapp.setText(pause ? "Spill av" : "Pause"); } // hun trykket på selve bildet
            if (x[0].equals("1")) { feil = 0; try { long s = Long.parseLong(x[2]), l = Long.parseLong(x[3]); if (s > 15 && l > 0 && Math.abs(s - lagret) >= 5) { lagret = s; Nrk.lagre(YtActivity.this, liste.get(nr), s, l, l - s < 12); } } catch (NumberFormatException ignorert) { } } if (x[0].equals("0")) { Nrk.Program f = liste.get(nr); Nrk.lagre(YtActivity.this, f, f.sek, f.sek, true); slutt = true; lukk(); tegn(); return; } hoved.postDelayed(this, 700);
        });
    } };
    private void neste() { if (nr + 1 >= liste.size()) { finish(); return; } lukk(); nr++; slutt = pause = false; tegn(); }
    private void ferdig() {
        LinearLayout rot = ramme("Ferdig!", null), m = kol(); m.setGravity(Gravity.CENTER); boolean har = nr + 1 < liste.size(); TextView t = tekst(har ? "Vil du se denne også?" : "Det var den siste.", 44); t.setGravity(Gravity.CENTER); m.addView(t);
        if (har) { Nrk.Program n = liste.get(nr + 1); FrameLayout f = new FrameLayout(this); f.setBackground(MenyActivity.kort(this)); f.setClipToOutline(true); ImageView i = new ImageView(this); i.setScaleType(ImageView.ScaleType.CENTER_CROP); f.addView(i, new FrameLayout.LayoutParams(-1, -1)); new Thread(() -> { android.graphics.Bitmap b = Nyheter.bilde(n.bilde); hoved.post(() -> i.setImageBitmap(b)); }).start(); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(d(426), d(240)); q.gravity = Gravity.CENTER; q.setMargins(0, d(20), 0, d(10)); m.addView(f, q); TextView u = dus(n.tittel, 28); u.setGravity(Gravity.CENTER); u.setMaxLines(2); u.setPadding(d(40), 0, d(40), d(20)); m.addView(u); LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); r.addView(mork("Nei takk", 34, v -> finish()), lp(-2, -2, 0, 12)); r.addView(lys("Ja, se den", 38, v -> neste()), lp(-2, -2, 0, 12)); m.addView(r); }
        rot.addView(m, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    /** Videoene i en kanal (UC…) eller spilleliste (PL…). Korte, stående videoer hoppes over. */
    static List<Nrk.Program> hent(List<String> kilder) {
        List<List<Nrk.Program>> alle = new ArrayList<>();
        for (String k : kilder) try {
            if (!k.matches("(UC|PL)[A-Za-z0-9_-]{10,40}")) continue; List<Nrk.Program> l = new ArrayList<>(); org.xmlpull.v1.XmlPullParser x = android.util.Xml.newPullParser(); x.setFeature(org.xmlpull.v1.XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
            x.setInput(new java.io.ByteArrayInputStream(Nyheter.last("https://www.youtube.com/feeds/videos.xml?" + (k.startsWith("UC") ? "channel_id=" : "playlist_id=") + k, 2_000_000)), "UTF-8"); Nrk.Program p = null; boolean kort = false;
            for (int e = x.next(); e != org.xmlpull.v1.XmlPullParser.END_DOCUMENT; e = x.next()) {
                String n = x.getName(); if (e == org.xmlpull.v1.XmlPullParser.START_TAG) { if (n.equals("entry")) { p = new Nrk.Program(); p.type = "yt"; kort = false; } else if (p != null) switch (n) { case "yt:videoId": p.id = x.nextText().trim(); p.bilde = "https://i.ytimg.com/vi/" + p.id + "/hqdefault.jpg"; break; case "title": p.tittel = x.nextText().trim(); break; case "name": p.under = x.nextText().trim(); break; case "link": kort = String.valueOf(x.getAttributeValue(null, "href")).contains("/shorts/"); break; default: } }
                else if (e == org.xmlpull.v1.XmlPullParser.END_TAG && n.equals("entry") && p != null) { if (!kort && p.id.matches("[A-Za-z0-9_-]{11}") && !p.tittel.isEmpty() && !p.tittel.equals("Private video") && !p.tittel.equals("Deleted video")) l.add(p); p = null; }
            }
            alle.add(l);
        } catch (Exception e) { android.util.Log.w("Meny", "Videokilde svarte ikke: " + e.getMessage()); }
        List<Nrk.Program> r = new ArrayList<>(); Set<String> har = new HashSet<>(); for (int i = 0; i < 50; i++) for (List<Nrk.Program> l : alle) if (i < l.size() && har.add(l.get(i).id)) r.add(l.get(i)); return r;
    }
}
