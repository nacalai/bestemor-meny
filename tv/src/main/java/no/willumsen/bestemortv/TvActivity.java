package no.willumsen.bestemortv;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.animation.*;
import android.webkit.*;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Bestemors TV: en levende startside med tre valg, spilleren, og hvileskjermen. Alt kan styres fra nettbrettet.
 * Med fjernkontrollen holder det med piltaster, OK og Tilbake.
 */
public class TvActivity extends Activity implements Tjener.Skjerm {
    private static final int KORALL = 0xFFFF6B57, GULL = 0xFFFFC27A, NATT = 0xFF24121C; private static final ZoneId NORGE = ZoneId.of("Europe/Oslo"); private static final Locale NO = Locale.forLanguageTag("nb-NO");
    private final Handler hoved = new Handler(Looper.getMainLooper()); private final ExecutorService bak = Executors.newFixedThreadPool(3); private final Map<String, Bitmap> bilder = new HashMap<>();
    private float s; private Typeface skrift; private FrameLayout rot, hjem, spillelag, ringelag, tittellag, hvilelag, topp; private ImageView[] vegg = new ImageView[2]; private int foran; private String veggNaa = ""; private View skygge; private Vaerlag vaerlag; private Landskap land; private LinearLayout rad; private TextView klokke, dato, vaer, sted, hei; private long skipProv;
    private WebView nett; private final List<Kort> kort = new ArrayList<>(); private int valgt; private JSONObject data = new JSONObject();
    private JSONObject p; private boolean kanal, yt, lydslag, pause, startet, samtale; private long pos, lengde, lagret, apnet, rull, sistRort, pausetFra; private String modus = "hjem";

    // --- oppbygging
    private int d(float v) { return Math.round(v * s); }
    private TextView tekst(String t, float st, int farge) { TextView v = new TextView(this); v.setText(t); v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, st * s); v.setTextColor(farge); v.setTypeface(skrift); v.setIncludeFontPadding(false); return v; }
    private FrameLayout.LayoutParams plass(int b, int h, int g, float v, float o, float r, float n) { FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(b, h, g); l.setMargins(d(v), d(o), d(r), d(n)); return l; }
    private static GradientDrawable flate(int farge, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(farge); g.setCornerRadius(r); return g; }
    private FrameLayout lag() { FrameLayout f = new FrameLayout(this); f.setClipChildren(false); f.setClipToPadding(false); rot.addView(f, new FrameLayout.LayoutParams(-1, -1)); return f; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); Tjener.start(this); Oppdater.planlegg(this); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        android.graphics.Rect m = getWindowManager().getCurrentWindowMetrics().getBounds(); s = Math.max(m.width(), m.height()) / 1920f; skrift = Typeface.create(getResources().getFont(R.font.nunito), 800, false);
        rot = new FrameLayout(this); rot.setBackgroundColor(NATT); rot.setClipChildren(false); land = new Landskap(this); rot.addView(land, new FrameLayout.LayoutParams(-1, -1));
        for (int i = 0; i < 2; i++) { vegg[i] = new ImageView(this); vegg[i].setScaleType(ImageView.ScaleType.CENTER_CROP); vegg[i].setAlpha(0f); rot.addView(vegg[i], new FrameLayout.LayoutParams(-1, -1)); }
        skygge = new View(this) { private final Paint a = new Paint(), c = new Paint();
            @Override protected void onSizeChanged(int w, int h, int x, int y) { a.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x331A0D14, 0x001A0D14, 0x001A0D14, 0x881A0D14}, new float[]{0, .30f, .52f, 1}, Shader.TileMode.CLAMP)); c.setShader(new LinearGradient(0, 0, w * .46f, 0, 0x661A0D14, 0x001A0D14, Shader.TileMode.CLAMP)); }
            @Override protected void onDraw(Canvas k) { k.drawPaint(a); k.drawPaint(c); } }; rot.addView(skygge, new FrameLayout.LayoutParams(-1, -1));
        vaerlag = new Vaerlag(this); rot.addView(vaerlag, new FrameLayout.LayoutParams(-1, -1));
        hjem = lag(); topp = lag(); byggTopp(); hei = tekst("", 60, 0xFFFFE3C4); hei.setShadowLayer(d(14), 0, d(3), 0x99000000); hjem.addView(hei, plass(-2, -2, Gravity.TOP | Gravity.START, 92, 54, 92, 0)); rad = new LinearLayout(this); rad.setClipChildren(false); rad.setClipToPadding(false); hjem.addView(rad, plass(-1, d(462), Gravity.BOTTOM, 66, 0, 66, 56));
        tittellag = lag(); tittellag.setVisibility(View.GONE); spillelag = lag(); spillelag.setVisibility(View.GONE); ringelag = lag(); ringelag.setVisibility(View.GONE); byggSpillelag(); setContentView(rot); fullskjerm();
        les(); tegnKort(false); Tjener.skjerm = this; hoved.post(minutt); hoved.post(puls); hoved.post(skipspuls); rort();
        JSONObject v = Tjener.hentVent(); if (v != null) beskjed(v); else inn();
    }
    private void fullskjerm() { getWindow().setDecorFitsSystemWindows(false); WindowInsetsController c = rot.getWindowInsetsController(); if (c != null) { c.hide(WindowInsets.Type.systemBars()); c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); } }
    private void byggTopp() {
        klokke = tekst("", 180, Color.WHITE); klokke.setLetterSpacing(-.015f); dato = tekst("", 52, Color.WHITE); vaer = tekst("", 112, Color.WHITE); sted = tekst("", 48, Color.WHITE); vaer.setGravity(Gravity.END); sted.setGravity(Gravity.END); for (TextView t : new TextView[]{klokke, dato, vaer, sted}) t.setShadowLayer(d(14), 0, d(3), 0x99000000);
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.addView(klokke); v.addView(dato); topp.addView(v, plass(-2, -2, Gravity.TOP | Gravity.START, 90, 116, 0, 0)); LinearLayout h = new LinearLayout(this); h.setOrientation(LinearLayout.VERTICAL); h.setGravity(Gravity.END); h.addView(vaer); h.addView(sted); topp.addView(h, plass(-2, -2, Gravity.TOP | Gravity.END, 0, 54, 92, 0));
    }

    // --- det nettbrettet har fortalt
    private void les() { try { data = new JSONObject(Tjener.lager(this).getString("hjem", "{}")); } catch (JSONException e) { data = new JSONObject(); } if (data.optJSONArray("kort") == null || data.optJSONArray("kort").length() == 0) try { JSONArray a = new JSONArray(); for (String k : new String[]{"nrk1", "nrk2"}) a.put(new JSONObject().put("over", "Direkte på " + k.toUpperCase(NO)).put("navn", k.toUpperCase(NO)).put("p", new JSONObject().put("type", "kanal").put("id", k).put("tittel", k.toUpperCase(NO)))); data.put("kort", a); } catch (JSONException ignorert) { } }
    private void tegnKort(boolean mykt) {
        String for_ = valgt < kort.size() ? id(kort.get(valgt).o) : ""; rad.removeAllViews(); kort.clear(); JSONArray a = data.optJSONArray("kort"); valgt = 0;
        for (int i = 0; a != null && i < a.length() && i < 3; i++) { JSONObject o = a.optJSONObject(i), q = o == null ? null : o.optJSONObject("p"); if (q == null || !Tjener.gyldig(q)) continue; Kort k = new Kort(this, o, s, skrift); if (mykt && valgtSelv && id(o).equals(for_)) valgt = kort.size(); kort.add(k); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -1, 1); l.setMargins(d(26), 0, d(26), 0); rad.addView(k, l); bilde(o.optString("bilde"), b -> k.bilde.setImageBitmap(b)); bilde(o.optString("logo"), k::logo); }
        for (int i = 0; i < kort.size(); i++) { Kort k = kort.get(i); k.valgt(i == valgt, true); if (mykt) { k.setAlpha(0); k.animate().alpha(1).setStartDelay(0).setDuration(350).start(); } } JSONArray v = data.optJSONArray("vaer"); if (v != null && v.length() > 1) { String e = v.optString(0); vaer.setText(e + " " + v.optString(1)); sted.setText(data.optString("sted")); land.vaer(e); vaerlag.sett(e.contains("🌨") || e.contains("❄") ? 1 : e.contains("🌧") || e.contains("🌦") || e.contains("☔") || e.contains("⛈") ? 2 : 0); }
    }
    private static String id(JSONObject o) { JSONObject q = o.optJSONObject("p"); return q == null ? "" : q.optString("id"); }
    private void bilde(String adr, java.util.function.Consumer<Bitmap> f) { if (adr.isEmpty()) return; Bitmap b = bilder.get(adr); if (b != null) { f.accept(b); return; } bak.execute(() -> { Bitmap x = Nett.bilde(this, adr); if (x != null) hoved.post(() -> { if (isDestroyed()) return; if (bilder.size() > 7) bilder.clear(); bilder.put(adr, x); f.accept(x); }); }); }
    /** Bakgrunnen glir sakte og tones over i neste. */
    private void vegg(String adr) {
        if (adr.isEmpty() && veggNaa.isEmpty()) for (Kort k : kort) if (adr.isEmpty()) adr = k.o.optString("bilde"); if (adr.isEmpty() || adr.equals(veggNaa)) return; final String ny_ = adr; veggNaa = adr;
        bilde(adr, b -> { if (!ny_.equals(veggNaa)) return; ImageView ny = vegg[1 - foran], gml = vegg[foran]; foran = 1 - foran; ny.animate().cancel(); ny.setImageBitmap(b); ny.setScaleX(1.02f); ny.setScaleY(1.02f); ny.setTranslationX(0); ny.setAlpha(0f); ny.animate().alpha(1).setDuration(900).setInterpolator(new DecelerateInterpolator()).start(); gml.animate().alpha(0).setDuration(1000).start(); glid(ny); });
    }
    private android.animation.ValueAnimator glid;
    private void glid(ImageView v) { if (glid != null) glid.cancel(); float r = Math.random() < .5 ? -1 : 1; glid = android.animation.ValueAnimator.ofFloat(0, 1); glid.setDuration(26_000); glid.setRepeatMode(android.animation.ValueAnimator.REVERSE); glid.setRepeatCount(-1); glid.setInterpolator(new AccelerateDecelerateInterpolator()); glid.addUpdateListener(a -> { float f = (float) a.getAnimatedValue(), z = 1.03f + .11f * f; v.setScaleX(z); v.setScaleY(z); v.setTranslationX(r * f * d(38)); }); glid.start(); }

    // --- startsiden
    private String hilsen() { int t = LocalTime.now(NORGE).getHour(); String n = data.optString("navn"); return (t < 5 ? "Hei" : t < 10 ? "God morgen" : t < 18 ? "God dag" : t < 23 ? "God kveld" : "Hei") + (n.isEmpty() ? "" : ", " + n) + "!"; }
    private void sett(String m) { modus = m; Tjener.modus = m; Tjener.meld(); }
    /** Alt kommer på plass i tur og orden: hilsenen, så kortene nedenfra. */
    private void inn() {
        valgtSelv = false; sett("hjem"); for (View v : new View[]{hjem, topp, skygge}) { v.animate().cancel(); v.setVisibility(View.VISIBLE); v.setAlpha(1); } topp.setTranslationY(0); topp.setScaleX(1); topp.setScaleY(1); klokka(); vaerlag.vis(true);
        hei.setAlpha(0); hei.setTranslationX(d(-60)); hei.animate().alpha(1).translationX(0).setStartDelay(150).setDuration(650).setInterpolator(new DecelerateInterpolator(2)).start();
        for (int i = 0; i < kort.size(); i++) { Kort k = kort.get(i); k.animate().cancel(); k.setAlpha(0); k.setTranslationY(d(170)); int n = i; k.animate().alpha(1).translationY(0).setStartDelay(260 + 110L * i).setDuration(620).setInterpolator(new DecelerateInterpolator(2.2f)).withEndAction(() -> { k.animate().setStartDelay(0); k.valgt(n == valgt, false); }).start(); }
        ut(); rort(); friskOpp();
    }
    private boolean valgtSelv; private void velg(int n) { valgtSelv = true; n = Math.max(0, Math.min(kort.size() - 1, n)); if (n == valgt || kort.isEmpty()) return; kort.get(valgt).valgt(false, false); valgt = n; kort.get(n).valgt(true, false); }
    /** Tilbake til landskapet. */
    private void ut() { land.vis(true); veggNaa = ""; if (glid != null) glid.cancel(); for (ImageView v : vegg) v.animate().alpha(0).setDuration(900).start(); }
    private void friskOpp() { JSONArray a = data.optJSONArray("kort"); if (a == null) return; bak.execute(() -> { boolean ny = false; for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i), q = o == null ? null : o.optJSONObject("p"); if (q != null && q.optString("type").equals("kanal") && (o.optLong("slutt") < System.currentTimeMillis() || o.optString("bilde").isEmpty())) { Nett.kanal(o, q.optString("id")); ny = true; } } if (ny) hoved.post(() -> { if (!isDestroyed()) { if (modus.equals("hjem") && SystemClock.elapsedRealtime() - sistRort > 1500 || !modus.equals("hjem")) tegnKort(true); else hoved.postDelayed(() -> tegnKort(true), 1600); } }); }); }
    private void klokka() { ZonedDateTime n = ZonedDateTime.now(NORGE); klokke.setText(n.format(java.time.format.DateTimeFormatter.ofPattern("HH.mm"))); String x = n.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d. MMMM", NO)); dato.setText(x.substring(0, 1).toUpperCase(NO) + x.substring(1)); if (!modus.equals("ferdig")) hei.setText(hilsen()); }
    private final Runnable minutt = new Runnable() { @Override public void run() { if (hei.getTag() == null) klokka(); land.klokka(); if (LocalTime.now(NORGE).getMinute() % 5 == 0 && !modus.equals("spiller")) friskOpp(); hoved.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000); } };

    /** Hurtigruta seiler inn når den faktisk kommer. */
    private final Runnable skipspuls = new Runnable() { @Override public void run() {
        if (isDestroyed()) return; hoved.postDelayed(this, 1000); if (!modus.equals("hjem") && !modus.equals("hviler") && !(p != null && lydslag)) return; long t = System.currentTimeMillis() + skipProv; if (t - Skip.hentet > 25 * 60_000L && System.currentTimeMillis() - sistSpurt > 5 * 60_000L) { sistSpurt = System.currentTimeMillis(); bak.execute(Skip::hent); }
        Skip x = Skip.naa(t); boolean synlig = x != null && t > x.inn - Skip.NAER * 60_000L; land.skip(synlig ? x.havila ? 2 : 1 : 0, synlig ? x.x(t) : -1, x == null || x.nordover);
    } };
    private long sistSpurt;

    // --- hvile: bildene får hele skjermen, klokka blir stående. Etter tre kvarter slår TV-en seg av.
    private int hvileNr; private long hvilFra;
    private void rort() { sistRort = SystemClock.elapsedRealtime(); }
    private void hvil() { sett("hviler"); hvilFra = SystemClock.elapsedRealtime(); hjem.animate().alpha(0).translationY(d(60)).setDuration(900).withEndAction(() -> { hjem.setVisibility(View.GONE); hjem.setTranslationY(0); }).start(); skygge.animate().alpha(.55f).setDuration(1500).start(); topp.animate().translationY(d(12)).setDuration(1500).start(); hvileNr = 0; hoved.removeCallbacks(hvilebilde); hoved.postDelayed(hvilebilde, 12_000); }
    private final Runnable hvilebilde = new Runnable() { @Override public void run() { if (!modus.equals("hviler")) return; if (SystemClock.elapsedRealtime() - hvilFra > 45 * 60_000L && Hjelper.sov()) return; List<String> l = new ArrayList<>(); for (Kort k : kort) l.add(k.o.optString("bilde")); JSONArray b = data.optJSONArray("bilder"); for (int i = 0; b != null && i < b.length() && i < 12; i++) l.add(b.optString(i)); l.removeIf(x -> x.isEmpty()); if (++hvileNr % 3 == 0 && !l.isEmpty()) vegg(l.get(hvileNr / 3 % l.size())); else if (hvileNr % 3 == 1) ut(); hoved.postDelayed(this, 16_000); } };

    // --- spilleren
    private TextView sTittel, sUnder, sTid, sStor, lydtall; private View sFylt; private LinearLayout sBunn, lyd, strek; private ImageView sIkon; private View lydFylt; private boolean synlig;
    private void byggSpillelag() {
        sBunn = new LinearLayout(this); sBunn.setOrientation(LinearLayout.VERTICAL); sBunn.setGravity(Gravity.BOTTOM); sBunn.setPadding(d(96), d(150), d(96), d(70)); sBunn.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xFA120A0E, 0xD9120A0E, 0x00120A0E})); sTittel = tekst("", 66, Color.WHITE); sTittel.setMaxLines(3); sTittel.setEllipsize(TextUtils.TruncateAt.END); sUnder = tekst("", 36, GULL); sTid = tekst("", 36, Color.WHITE); sBunn.addView(sUnder); LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2); tp.topMargin = d(6); sBunn.addView(sTittel, tp);
        strek = new LinearLayout(this); strek.setBackground(flate(0x55FFFFFF, d(9))); strek.setClipToOutline(true); sFylt = new View(this); sFylt.setBackgroundColor(KORALL); strek.addView(sFylt, new LinearLayout.LayoutParams(0, -1, 0)); strek.addView(new Space(this), new LinearLayout.LayoutParams(0, -1, 1)); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, d(16)); lp.topMargin = d(26); lp.bottomMargin = d(18); sBunn.addView(strek, lp); sBunn.addView(sTid); spillelag.addView(sBunn, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        sIkon = new ImageView(this); sIkon.setScaleType(ImageView.ScaleType.FIT_CENTER); sIkon.setPadding(d(54), d(54), d(54), d(54)); sIkon.setBackground(flate(0xF2FF6B57, d(200))); spillelag.addView(sIkon, new FrameLayout.LayoutParams(d(220), d(220), Gravity.CENTER)); sBunn.setAlpha(0); sIkon.setAlpha(0f);
        lyd = new LinearLayout(this); lyd.setGravity(Gravity.CENTER_VERTICAL); lyd.setPadding(d(40), 0, d(40), 0); lyd.setBackground(flate(0xE624121C, d(60))); TextView o = tekst("Lyd", 40, Color.WHITE); lyd.addView(o); LinearLayout st = new LinearLayout(this); st.setBackground(flate(0x55FFFFFF, d(12))); st.setClipToOutline(true); lydFylt = new View(this); lydFylt.setBackgroundColor(KORALL); st.addView(lydFylt, new LinearLayout.LayoutParams(0, -1, 1)); st.addView(new Space(this), new LinearLayout.LayoutParams(0, -1, 1)); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(d(420), d(22)); l.leftMargin = d(30); lyd.addView(st, l); lyd.setAlpha(0); rot.addView(lyd, plass(-2, d(110), Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 70, 0, 0));
    }
    private static final String BASE = "https://no.willumsen.bestemortv";
    private void lagNett() {
        if (nett != null) return; nett = new WebView(this); nett.setBackgroundColor(Color.BLACK); nett.setFocusable(false); WebSettings w = nett.getSettings(); w.setJavaScriptEnabled(true); w.setDomStorageEnabled(true); w.setMediaPlaybackRequiresUserGesture(false); w.setAllowFileAccess(false); w.setAllowContentAccess(false);
        nett.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return yt ? r.isForMainFrame() : !"static.nrk.no".equals(r.getUrl().getHost()); }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest q) { Uri u = q.getUrl(); if (!yt && "GET".equals(q.getMethod()) && Kvalitet.gjelder(u.getPath())) return lavere(u); return kanal && "GET".equals(q.getMethod()) && "psapi.nrk.no".equals(u.getHost()) && String.valueOf(u.getPath()).startsWith("/playback/metadata/") ? kanalinfo(u) : null; }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail e) { nett = null; rot.removeView(v); v.destroy(); tilHjem(null); return true; }
        }); nett.setAlpha(0); rot.addView(nett, rot.indexOfChild(skygge), new FrameLayout.LayoutParams(-1, -1));
    }
    /** Full kvalitet igjen: «adb shell settings put global bestemor_kvalitet 720». */
    private WebResourceResponse lavere(Uri u) {
        try { String k = Kvalitet.kutt(new String(Nett.last(u.toString(), 200_000), StandardCharsets.UTF_8), android.provider.Settings.Global.getInt(getContentResolver(), "bestemor_kvalitet", Kvalitet.TAK)); if (k == null) return null; Map<String, String> h = new HashMap<>(); h.put("Access-Control-Allow-Origin", "https://static.nrk.no"); h.put("Access-Control-Allow-Credentials", "true"); h.put("Cache-Control", "no-store"); return new WebResourceResponse("application/vnd.apple.mpegurl", "utf-8", 200, "OK", h, new java.io.ByteArrayInputStream(k.getBytes(StandardCharsets.UTF_8))); } catch (java.io.IOException | RuntimeException e) { return null; }
    }
    /** NRKs spiller godtar ikke sin egen sendeplan-lenke på direktesendinger. Uten den virker det. Samme løsning som på nettbrettet. */
    private static WebResourceResponse kanalinfo(Uri u) {
        try { JSONObject o = new JSONObject(new String(Nett.last(u.toString(), 500_000), StandardCharsets.UTF_8)); JSONObject l = o.optJSONObject("_links"); if (l != null) l.remove("epgBuffer"); Map<String, String> h = new HashMap<>(); h.put("Access-Control-Allow-Origin", "https://static.nrk.no"); h.put("Access-Control-Allow-Credentials", "true"); h.put("Cache-Control", "no-store"); return new WebResourceResponse("application/json", "utf-8", 200, "OK", h, new java.io.ByteArrayInputStream(o.toString().getBytes(StandardCharsets.UTF_8))); } catch (java.io.IOException | JSONException e) { return null; }
    }
    /** Tittelen fyller skjermen mens programmet hentes, og så glir filmen fram. */
    private void spill(JSONObject q, long fra, long rulletekst) {
        if (q == null || !Tjener.gyldig(q)) return; lagre(false); p = q; kanal = q.optString("type").equals("kanal"); yt = q.optString("type").equals("yt"); boolean radio = q.optString("type").equals("radio"); lydslag = radio || q.optString("type").equals("episode"); kanal |= radio; slippLyd(); apnet = 0; if (nett != null) nett.loadUrl("about:blank"); forsok = 0; pos = kanal ? 0 : Math.max(0, fra); lengde = q.optLong("sek"); lagret = pos; rull = rulletekst; pause = startet = samtale = false; ringelag.setVisibility(View.GONE); Tjener.program = q; Tjener.pos = pos; Tjener.lengde = lengde; Tjener.spiller = false; sett("starter"); rort(); hoved.removeCallbacks(hvilebilde);
        if (lydslag) { tittellag.animate().cancel(); lydbilde(q); String adr = q.optString("url"); hoved.postDelayed(() -> { if (p == q) lastLyd(adr); }, 300); return; }
        String navn = q.optString("navn"), t = q.optString("tittel"), stor = navn.isEmpty() ? t : navn, liten = navn.isEmpty() || navn.equals(t) ? q.optString("under").split("\n")[0] : t; tittellag.removeAllViews(); tittellag.setVisibility(View.VISIBLE); tittellag.setAlpha(1); tittellag.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xE624121C, 0x9924121C, 0x0024121C}));
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); TextView o = tekst(kanal ? "Direkte" : pos > 60 ? "Fortsetter der du var" : "Nå begynner", 44, GULL), a = tekst(stor, 128, Color.WHITE), b = tekst(liten, 48, 0xFFF7E9DD); a.setMaxLines(4); a.setLineSpacing(0, .95f); if (stor.length() > 22) a.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 96 * s); b.setMaxLines(1); for (TextView x : new TextView[]{o, a, b}) x.setShadowLayer(d(16), 0, d(4), 0xAA000000); v.addView(o); v.addView(a); v.addView(b); LinearLayout prikker = new LinearLayout(this); for (int i = 0; i < 3; i++) { View k = new View(this); k.setBackground(flate(KORALL, d(20))); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(d(24), d(24)); l.rightMargin = d(20); prikker.addView(k, l); android.animation.ObjectAnimator w = android.animation.ObjectAnimator.ofFloat(k, View.ALPHA, .25f, 1, .25f); w.setDuration(1200); w.setStartDelay(200L * i); w.setRepeatCount(-1); w.start(); } LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2); pp.topMargin = d(50); v.addView(prikker, pp); tittellag.addView(v, plass(d(1300), -2, Gravity.BOTTOM | Gravity.START, 110, 0, 0, 130));
        v.setAlpha(0); v.setTranslationY(d(70)); v.animate().alpha(1).translationY(0).setStartDelay(220).setDuration(700).setInterpolator(new DecelerateInterpolator(2)).start();
        hjem.animate().alpha(0).setDuration(350).withEndAction(() -> hjem.setVisibility(View.GONE)).start(); topp.animate().alpha(0).setDuration(350).start(); skygge.setAlpha(1); vaerlag.vis(false); if (nett != null) nett.setAlpha(0); if (q.optString("bilde").isEmpty()) ut(); else vegg(q.optString("bilde")); skjul();
        hoved.postDelayed(this::last, 450);
    }
    /** NRK har full norsk teksting på det meste, men på direktesendinger velger spilleren bare «ved annet språk». Her er tekstingen alltid på, og stor nok. */
    /** Tekstingen løftes litt: gamle TV-er skjærer bort kanten av bildet, og da forsvant den nederste linja. */
    private static final String TEKSTING = "var v=document.querySelector('video');if(!v)return;var k=[].filter.call(v.textTracks,function(t){return t.kind=='subtitles'||t.kind=='captions'}),h=k.filter(function(t){return !/kun ved/i.test(t.label)})[0];if(h)k.forEach(function(t){var m=t===h?'showing':'disabled';if(t.mode!=m)t.mode=m});if(!document.getElementById('btekst')){var s=document.createElement('style');s.id='btekst';s.textContent='.ludo-captions{font-size:2.9vw!important;font-weight:600}.ludo-captions[style*=\"bottom\"]{bottom:9%!important}video::-webkit-media-text-track-container{transform:translateY(-7%)}video::cue{font-size:2.9vw;font-weight:600;background:rgba(0,0,0,.72);color:#fff}';document.head.appendChild(s)}";
    private void last() {
        if (p == null) return; lagNett(); nett.onResume(); apnet = SystemClock.elapsedRealtime(); String id = p.optString("id"); hz(kanal || !yt);
        if (yt) nett.loadDataWithBaseURL(BASE, "<!doctype html><html lang=no><meta name=viewport content='width=device-width'><style>html,body,#s{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style><div id=s></div><script>var st=-1,feil=0,y;function uten(){try{y.unloadModule('captions')}catch(x){}}var player={play:function(){y.playVideo()},pause:function(){y.pauseVideo()},seekTo:function(t){y.seekTo(t,true)},currentTime:function(){return y.getCurrentTime()}};function onYouTubeIframeAPIReady(){y=new YT.Player('s',{width:'100%',height:'100%',videoId:'" + id + "',playerVars:{autoplay:1,start:" + Math.max(0, pos - 4) + ",playsinline:1,rel:0,controls:0,fs:0,disablekb:1,iv_load_policy:3,hl:'no',origin:'" + BASE + "'},events:{onStateChange:function(e){st=e.data;if(st==1)uten()},onError:function(e){feil=e.data}}})}</script><script src='https://www.youtube.com/iframe_api'></script></html>", "text/html", "utf-8", null);
        else { /* Ny adresse hver gang. Var bare delen etter # ny, ble det gamle programmet stående. */ nett.loadUrl("https://static.nrk.no/ludo/latest/video-embed.html?n=" + apnet + "&id=" + Uri.encode(id) + "&autoplay=true&aspect=16%3A9" + (pos > 0 ? "&offset=" + Math.max(0, pos - 5) : "")); }
    }
    /** Norsk TV går i 50 Hz. Da flyter bildet jevnt på TV-er som kan det. */
    private void hz(boolean femti) { WindowManager.LayoutParams l = getWindow().getAttributes(); int id = 0; Display.Mode na = getDisplay().getMode(); if (femti) for (Display.Mode m : getDisplay().getSupportedModes()) if (Math.abs(m.getRefreshRate() - 50) < .1 && m.getPhysicalWidth() == na.getPhysicalWidth()) id = m.getModeId(); if (l.preferredDisplayModeId != id) { l.preferredDisplayModeId = id; getWindow().setAttributes(l); } }
    private void js(String k) { if (nett != null) nett.evaluateJavascript("(function(){" + k + "})()", null); }
    private final Runnable puls = new Runnable() { @Override public void run() {
        if (isDestroyed()) return; hoved.postDelayed(this, 1000); long na = SystemClock.elapsedRealtime();
        if (modus.equals("hjem") && na - sistRort > 5 * 60_000L) hvil(); if (p == null || !modus.equals("starter") && !modus.equals("spiller")) return; if (pause && !samtale && na - pausetFra > 20 * 60_000L) { tilHjem(null); return; } if (lydslag) { maalLyd(); return; } if (nett == null) return;
        JSONObject denne = p; nett.evaluateJavascript(yt ? "JSON.stringify({t:window.y&&y.getCurrentTime?y.getCurrentTime()||0:0,d:window.y&&y.getDuration?y.getDuration()||0:0,g:window.st==1,e:window.st==0,f:window.feil||0})" : "(function(){var v=document.querySelector('video');return JSON.stringify({t:v?v.currentTime:0,d:v&&isFinite(v.duration)?v.duration:0,g:!!v&&!v.paused&&v.readyState>2,e:!!v&&v.ended,i:location.search})})()", svar -> { if (!isDestroyed() && denne == p) maalt(svar); });
    } };
    private void maalt(String svar) {
        try {
            JSONObject o = new JSONObject((String) new JSONTokener(svar).nextValue()); boolean g = o.optBoolean("g"); long t = (long) o.optDouble("t"), dd = (long) o.optDouble("d"), ventet = SystemClock.elapsedRealtime() - apnet; if (apnet == 0 || !yt && !o.optString("i").contains("n=" + apnet + "&")) return; if (g && !yt) js(TEKSTING);
            if (g && !startet && (kanal || t > 0)) { startet = true; sett("spiller"); hoved.postDelayed(() -> { if (startet) land.vis(false); }, 1000); nett.animate().alpha(1).setDuration(900).start(); tittellag.animate().alpha(0).setStartDelay(250).setDuration(700).withEndAction(() -> { tittellag.setVisibility(View.GONE); tittellag.removeAllViews(); tittellag.animate().setStartDelay(0); }).start(); skygge.animate().alpha(0).setDuration(900).start(); if (glid != null) glid.cancel(); if (pause) js("var p=window.player;p&&p.pause()"); }
            if (startet && !kanal && dd > 0) { pos = t; lengde = dd; boolean ferdig = o.optBoolean("e") || t >= (rull > dd * .8 && rull < dd ? rull : dd - 10); Tjener.pos = pos; Tjener.lengde = lengde; if (synlig) tegnTid(); if (t > 30 && (Math.abs(t - lagret) >= 10 || ferdig && t != lagret)) { lagret = t; Tjener.husk(this, p, t, dd, ferdig); } if (o.optBoolean("e")) { Tjener.husk(this, p, dd, dd, true); p = null; tilHjem("Håper du likte det!"); return; } }
            boolean gar = g && !pause; if (gar != Tjener.spiller) { Tjener.spiller = gar; Tjener.meld(); }
            if (!startet && !pause && ventet > 4000 && ventet % 4000 < 1100) js("var p=window.player;p&&p.play&&p.play()"); if (!startet && ventet > 35_000 || yt && o.optInt("f") != 0) tilHjem("Det gikk ikke å vise det nå");
        } catch (JSONException | ClassCastException ignorert) { }
    }
    private void lagre(boolean ferdig) { if (p != null && startet && !kanal && pos > 30) Tjener.husk(this, p, pos, lengde, ferdig); }
    private void tilHjem(String melding) {
        lagre(false); slippLyd(); p = null; apnet = 0; pause = samtale = startet = false; Tjener.program = null; Tjener.spiller = false; if (nett != null) { nett.animate().cancel(); nett.setAlpha(0); nett.loadUrl("about:blank"); nett.onPause(); } hz(false); tittellag.setVisibility(View.GONE); ringelag.setVisibility(View.GONE); skjul(); les(); tegnKort(false); veggNaa = ""; inn(); if (melding != null) { hei.setText(melding); hei.setTag("melding"); hoved.postDelayed(() -> { hei.setTag(null); hei.animate().alpha(0).setDuration(300).withEndAction(() -> { klokka(); hei.animate().alpha(1).setDuration(400).start(); }).start(); }, 7000); }
    }
    // --- radio og podkast: landskapet blir stående, med navnet på det hun hører
    private android.media.MediaPlayer hoyttaler; private Bolger bolger; private TextView hTittel, hUnder, hTid; private int forsok;
    private void lydbilde(JSONObject q) {
        boolean radio = q.optString("type").equals("radio"); String t = q.optString("tittel"), u = radio ? q.optString("under").split("\n")[0] : q.optString("navn"); tittellag.setBackground(null); tittellag.removeAllViews(); tittellag.setAlpha(0); tittellag.setVisibility(View.VISIBLE); tittellag.animate().setStartDelay(200).alpha(1).setDuration(600).start();
        LinearLayout v = new LinearLayout(this); v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(d(48), d(44), d(56), d(44)); v.setBackground(flate(0xCC24121C, d(56))); ImageView i = new ImageView(this); i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setBackground(flate(0xFF3A1F2B, d(34))); i.setClipToOutline(true); if (!q.optString("bilde").isEmpty()) v.addView(i, new LinearLayout.LayoutParams(d(420), d(236))); else { TextView e = tekst(radio ? "📻" : "🎧", 150, Color.WHITE); e.setGravity(Gravity.CENTER); v.addView(e, new LinearLayout.LayoutParams(d(260), d(236))); } bilde(q.optString("bilde"), i::setImageBitmap);
        LinearLayout h = new LinearLayout(this); h.setOrientation(LinearLayout.VERTICAL); hTid = tekst(radio ? "📻  Radio" : "🎧  Podkast", 38, GULL); hTittel = tekst(t, t.length() > 24 ? 58 : 84, Color.WHITE); hTittel.setMaxLines(4); hTittel.setEllipsize(TextUtils.TruncateAt.END); hUnder = tekst(u, 42, 0xFFF7E9DD); hUnder.setMaxLines(1); hUnder.setEllipsize(TextUtils.TruncateAt.END); h.addView(hTid); h.addView(hTittel); if (!u.isEmpty()) h.addView(hUnder); LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, -2, 1); hp.leftMargin = d(48); v.addView(h, hp); bolger = new Bolger(this); LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(d(360), d(170)); bp.leftMargin = d(40); v.addView(bolger, bp); tittellag.addView(v, plass(-1, -2, Gravity.BOTTOM, 96, 0, 96, 110));
        hjem.animate().alpha(0).setDuration(350).withEndAction(() -> hjem.setVisibility(View.GONE)).start(); topp.animate().alpha(1).setDuration(350).start(); skygge.setVisibility(View.VISIBLE); skygge.setAlpha(1); vaerlag.vis(true); ut(); skjul(); if (nett != null) { nett.setAlpha(0); nett.loadUrl("about:blank"); }
    }
    private void slippLyd() { if (hoyttaler != null) { try { hoyttaler.reset(); hoyttaler.release(); } catch (RuntimeException ignorert) { } hoyttaler = null; } }
    private void lastLyd(String adr) {
        slippLyd(); JSONObject denne = p; apnet = SystemClock.elapsedRealtime(); if (!adr.startsWith("https://")) { tilHjem("Det gikk ikke å spille det nå"); return; }
        try { android.media.MediaPlayer m = hoyttaler = new android.media.MediaPlayer(); m.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build()); boolean radio = denne.optString("type").equals("radio");
            m.setOnPreparedListener(x -> { if (p != denne || x != hoyttaler) return; startet = true; forsok = 0; if (!radio) { lengde = x.getDuration() / 1000; Tjener.lengde = lengde; if (pos > 0) x.seekTo(pos * 1000, android.media.MediaPlayer.SEEK_CLOSEST_SYNC); } if (!pause) x.start(); sett("spiller"); });
            m.setOnErrorListener((x, a, b) -> { if (p == denne && x == hoyttaler) { startet = false; if (++forsok > 6) tilHjem("Det gikk ikke å spille det nå"); else hoved.postDelayed(() -> { if (p == denne) lastLyd(adr); }, 1500L * forsok); } return true; });
            m.setOnCompletionListener(x -> { if (p != denne || x != hoyttaler) return; if (radio) { hoved.postDelayed(() -> { if (p == denne) lastLyd(adr); }, 1500); return; } Tjener.husk(this, p, lengde, lengde, true); p = null; tilHjem("Håper du likte det!"); });
            m.setDataSource(adr); m.prepareAsync();
        } catch (java.io.IOException | RuntimeException e) { tilHjem("Det gikk ikke å spille det nå"); }
    }
    private void maalLyd() { if (hoyttaler == null || !startet) return; boolean g = false; try { g = hoyttaler.isPlaying(); if (!kanal) { pos = hoyttaler.getCurrentPosition() / 1000; Tjener.pos = pos; if (pos > 20 && Math.abs(pos - lagret) >= 10) { lagret = pos; Tjener.husk(this, p, pos, lengde, lengde > 0 && lengde - pos < 30); } long m = Math.max(1, Math.round((lengde - pos) / 60.0)); hTid.setText("🎧  Podkast   ·   " + (m == 1 ? "1 minutt" : m + " minutter") + " igjen"); } } catch (IllegalStateException ignorert) { } bolger.paa = g; if (g != Tjener.spiller) { Tjener.spiller = g; Tjener.meld(); } }

    private static String tid(long x) { return x >= 3600 ? String.format(Locale.ROOT, "%d.%02d.%02d", x / 3600, x / 60 % 60, x % 60) : String.format(Locale.ROOT, "%d.%02d", x / 60, x % 60); }
    private void tegnTid() { if (kanal || lengde <= 0) { strek.setVisibility(View.GONE); sTid.setText(""); return; } strek.setVisibility(View.VISIBLE); ((LinearLayout.LayoutParams) sFylt.getLayoutParams()).weight = pos; ((LinearLayout.LayoutParams) strek.getChildAt(1).getLayoutParams()).weight = Math.max(0, lengde - pos); strek.requestLayout(); long m = Math.max(1, Math.round((lengde - pos) / 60.0)); sTid.setText(tid(pos) + "   ·   " + (m >= 60 ? m / 60 + " t " + m % 60 + " min" : m == 1 ? "1 minutt" : m + " minutter") + " igjen"); }
    private final Runnable skjuler = this::skjul;
    private void vis(boolean ikon) {
        if (p == null) return; spillelag.setVisibility(View.VISIBLE); if (lydslag) { sikon(ikon); return; } String n = p.optString("navn"), t = p.optString("tittel"); sTittel.setText(n.isEmpty() ? t : n); sUnder.setText(pause ? "På pause" : n.isEmpty() || n.equals(t) ? kanal ? p.optString("under").split("\n")[0] : "" : t); synlig = true; tegnTid(); sBunn.animate().alpha(1).setDuration(220).start();
        sikon(ikon); hoved.removeCallbacks(skjuler); if (!pause) hoved.postDelayed(skjuler, 4500);
    }
    private void sikon(boolean ikon) {
        if (ikon) { sIkon.setImageResource(pause ? R.drawable.pause : R.drawable.spillstor); sIkon.animate().cancel(); sIkon.setAlpha(1f); sIkon.setScaleX(.7f); sIkon.setScaleY(.7f); sIkon.animate().scaleX(1).scaleY(1).setDuration(260).setInterpolator(new OvershootInterpolator(2)).withEndAction(() -> { if (!pause) sIkon.animate().alpha(0).scaleX(1.5f).scaleY(1.5f).setDuration(420).setInterpolator(new AccelerateInterpolator()).start(); }).start(); }
    }
    private void skjul() { synlig = false; sBunn.animate().alpha(0).setDuration(260).start(); sIkon.animate().alpha(0).setDuration(260).start(); }
    private long pausetTil;
    private void settPause(boolean paa) { if (p == null) return; pause = paa; pausetFra = SystemClock.elapsedRealtime(); if (lydslag) { if (hoyttaler != null && startet) try { if (paa) hoyttaler.pause(); else if (kanal && SystemClock.elapsedRealtime() - pausetTil > 60_000) lastLyd(p.optString("url")); else hoyttaler.start(); } catch (IllegalStateException ignorert) { } if (paa) pausetTil = SystemClock.elapsedRealtime(); } else js("var p=window.player;p&&p." + (paa ? "pause" : "play") + "()"); if (startet) vis(true); if (paa) lagre(false); Tjener.spiller = !paa && startet; Tjener.meld(); }
    private void hopp(int sek) { if (p == null || kanal || !startet) return; pos = Math.max(0, Math.min(lengde - 5, pos + sek)); Tjener.pos = pos; if (lydslag) { if (hoyttaler != null) hoyttaler.seekTo(pos * 1000, android.media.MediaPlayer.SEEK_CLOSEST_SYNC); return; } js("var p=window.player;p&&p.seekTo(" + pos + ")"); vis(false); }
    private final Runnable lydBort = () -> lyd.animate().alpha(0).setDuration(300).start();
    private void visLyd() { if (Tjener.tvLyd(this)) return; AudioManager a = getSystemService(AudioManager.class); int m = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC), n = a.getStreamVolume(AudioManager.STREAM_MUSIC); ((LinearLayout.LayoutParams) lydFylt.getLayoutParams()).weight = n; LinearLayout st = (LinearLayout) lydFylt.getParent(); ((LinearLayout.LayoutParams) st.getChildAt(1).getLayoutParams()).weight = m - n; st.requestLayout(); lyd.animate().alpha(1).setDuration(150).start(); hoved.removeCallbacks(lydBort); hoved.postDelayed(lydBort, 2200); }

    // --- noen ringer
    private void ring(boolean ringer) {
        ringelag.removeAllViews(); ringelag.setBackgroundColor(0xF224121C); ringelag.setVisibility(View.VISIBLE); ringelag.setAlpha(0); ringelag.animate().alpha(1).setDuration(350).start(); LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER_HORIZONTAL); FrameLayout f = new FrameLayout(this); f.setClipChildren(false); v.setClipChildren(false);
        if (ringer) for (int i = 0; i < 3; i++) { View r = new View(this); GradientDrawable g = flate(0, d(200)); g.setStroke(d(7), KORALL); r.setBackground(g); f.addView(r, new FrameLayout.LayoutParams(d(200), d(200), Gravity.CENTER)); android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofPropertyValuesHolder(r, android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1, 2.3f), android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1, 2.3f), android.animation.PropertyValuesHolder.ofFloat(View.ALPHA, .8f, 0)); a.setDuration(2100); a.setStartDelay(700L * i); a.setRepeatCount(-1); r.setAlpha(0); a.start(); }
        ImageView t = new ImageView(this); t.setImageResource(R.drawable.telefon); t.setPadding(d(46), d(46), d(46), d(46)); t.setBackground(flate(KORALL, d(200))); f.addView(t, new FrameLayout.LayoutParams(d(200), d(200), Gravity.CENTER)); v.addView(f, new LinearLayout.LayoutParams(d(480), d(400))); if (ringer) { android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(t, View.ROTATION, 0, -14, 14, -10, 10, 0, 0, 0, 0); a.setDuration(1500); a.setRepeatCount(-1); a.start(); }
        TextView n = tekst(ringer ? "Familien ringer" : "Dere snakker sammen", 116, Color.WHITE); n.setGravity(Gravity.CENTER); v.addView(n); TextView u = tekst(ringer ? "Svar på nettbrettet" : "TV-en venter til dere er ferdige", 58, GULL); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.topMargin = d(20); v.addView(u, l); ringelag.addView(v, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
    }

    // --- beskjeder fra nettbrettet
    @Override public void beskjed(JSONObject o) {
        rort(); switch (o.optString("k")) {
            case "spill": spill(o.optJSONObject("p"), o.optLong("pos"), o.optLong("rull")); break;
            case "pause": settPause(true); break; case "fortsett": if (samtale) { samtale = false; ringelag.setVisibility(View.GONE); } settPause(false); break;
            case "hopp": hopp(o.optInt("s")); break; case "lyd": visLyd(); break; case "stopp": tilHjem(null); break;
            case "av": if (p != null) tilHjem(null); break;
            case "hjem": les(); if (hei.getTag() == null) klokka(); if (modus.equals("hjem") || modus.equals("hviler")) { hoved.removeCallbacks(friskKort); hoved.postDelayed(friskKort, 900); } break;
            case "prov": land.prov((float) o.optDouble("sol"), (float) o.optDouble("sky"), (float) o.optDouble("az", 180)); skipProv = o.has("kl") ? o.optLong("kl") - System.currentTimeMillis() : 0; break;
            case "ringer": boolean paa = o.optBoolean("paa"); if (paa) { samtale = true; if (p != null) { settPause(true); skjul(); } ring(o.optString("hva").equals("ringer")); } else if (samtale) { samtale = false; ringelag.animate().alpha(0).setDuration(350).withEndAction(() -> ringelag.setVisibility(View.GONE)).start(); if (p != null) { pausetFra = SystemClock.elapsedRealtime(); vis(true); } } break;
            default: }
    }
    private final Runnable friskKort = () -> { if (p == null) tegnKort(true); };

    // --- fjernkontrollen
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode(); if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE) { if (e.getAction() == KeyEvent.ACTION_DOWN) hoved.postDelayed(this::visLyd, 60); return super.dispatchKeyEvent(e); }
        if (e.getAction() != KeyEvent.ACTION_DOWN) return k == KeyEvent.KEYCODE_BACK || super.dispatchKeyEvent(e); rort();
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_BUTTON_SELECT || k == KeyEvent.KEYCODE_NUMPAD_ENTER, spillK = k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_MEDIA_PLAY || k == KeyEvent.KEYCODE_MEDIA_PAUSE;
        if (samtale) return true; if (modus.equals("hviler")) { hjem.setAlpha(1); inn(); return true; }
        if (modus.equals("hjem")) { if (k == KeyEvent.KEYCODE_DPAD_LEFT) velg(valgt - 1); else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) velg(valgt + 1); else if ((ok || spillK) && e.getRepeatCount() == 0 && !kort.isEmpty()) { Kort x = kort.get(valgt); x.trykk(); JSONObject q = x.o.optJSONObject("p"); hoved.postDelayed(() -> spill(q, q.optLong("sett"), x.o.optLong("rull")), 190); } else if (k != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e); return true; }
        if (k == KeyEvent.KEYCODE_BACK) { tilHjem(null); return true; } if (!startet) return super.dispatchKeyEvent(e);
        if (ok || spillK) { if (e.getRepeatCount() == 0) settPause(!pause); } else if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_MEDIA_REWIND) hopp(-30); else if (k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) hopp(30); else if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) vis(false); else return super.dispatchKeyEvent(e); return true;
    }

    // --- livsløp
    private boolean borte, varPaa; private final Runnable oppgitt = () -> { if (!Tjener.framme) { snartTilbake = false; if (p != null) tilHjem(null); Tjener.modus = "av"; Tjener.meld(); } };
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); JSONObject v = Tjener.hentVent(); if (v != null) { borte = false; beskjed(v); } else if (i.hasCategory(Intent.CATEGORY_HOME) && p != null && !borte) tilHjem(null); }
    @Override protected void onStart() { super.onStart(); Tjener.framme = true; Tjener.skjerm = this; JSONObject v = Tjener.hentVent(); hoved.removeCallbacks(hentTilbake); hoved.removeCallbacks(oppgitt); boolean rask = snartTilbake; snartTilbake = false; if (v != null) { borte = false; beskjed(v); } else if (rask && borte) { borte = false; if (p != null) { if (lydslag || !startet) land.vis(true); if (varPaa) { if (lydslag) try { if (hoyttaler != null && startet) hoyttaler.start(); } catch (IllegalStateException ignorert) { } else js("var p=window.player;p&&p.play()"); } } else land.vis(true); } else if (borte) { borte = false; if (p == null) { les(); tegnKort(false); inn(); } else tilHjem(null); } fullskjerm(); }
    private boolean snartTilbake; private final ArrayDeque<Long> hentet = new ArrayDeque<>();
    /** Kom hun borti en knapp som åpnet noe annet, er hun tilbake med en gang, og filmen fortsetter. Gir seg hvis noe insisterer. */
    private final Runnable hentTilbake = () -> { if (Tjener.framme || isDestroyed() || !getSystemService(PowerManager.class).isInteractive()) return; long na = SystemClock.elapsedRealtime(); while (!hentet.isEmpty() && na - hentet.peek() > 60_000) hentet.poll(); if (hentet.size() >= 6) return; hentet.add(na); try { startActivity(new Intent(this, TvActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)); } catch (RuntimeException ignorert) { } };
    /** TV-en slås av, eller noe annet vises. Da stopper filmen, og stedet huskes. */
    @Override protected void onStop() { super.onStop(); Tjener.framme = false; borte = true; hoved.removeCallbacks(hvilebilde); if (getSystemService(PowerManager.class).isInteractive() && !Hjelper.fri()) { snartTilbake = true; varPaa = p != null && !pause; if (p != null) { lagre(false); if (lydslag) { try { if (hoyttaler != null && startet) hoyttaler.pause(); } catch (IllegalStateException ignorert) { } } else js("var p=window.player;p&&p.pause()"); } hoved.postDelayed(hentTilbake, 350); hoved.postDelayed(hentTilbake, 2500); hoved.postDelayed(oppgitt, 9000); land.vis(false); return; } if (p != null) { js("var p=window.player;p&&p.pause()"); lagre(false); Tjener.spiller = false; tilHjem(null); } if (glid != null) glid.cancel(); veggNaa = ""; vaerlag.vis(false); land.vis(false); Tjener.modus = "av"; Tjener.meld(); }
    @Override protected void onDestroy() { if (Tjener.skjerm == this) Tjener.skjerm = null; hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); slippLyd(); if (nett != null) nett.destroy(); super.onDestroy(); }
}
