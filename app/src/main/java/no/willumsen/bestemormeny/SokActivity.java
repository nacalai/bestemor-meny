package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.speech.RecognizerIntent;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Ett søk for alt hun kan se og høre: NRK, video og podkaster. Forslagene kommer mens hun skriver, og tåler skrivefeil. Hun kan si det i stedet. Mikrofonen brukes bare når hun trykker på «Snakk». */
public class SokActivity extends Skjerm {
    private static final int NATT = KinoActivity.NATT, KANT = 36; private final Handler hoved = new Handler(Looper.getMainLooper()); private final ExecutorService bak = Executors.newFixedThreadPool(5);
    private EditText felt; private LinearLayout under; private Tastatur taster; private String sokt = ""; private int runde; private boolean video, lyd;
    @Override protected void onCreate(Bundle b) { super.onCreate(b); video = "video".equals(getIntent().getStringExtra("forst")); lyd = "lyd".equals(getIntent().getStringExtra("forst")); bak.execute(() -> Katalog.les(this)); bak.execute(() -> Videoer.klargjor(this)); if (b != null) sokt = b.getString("sokt", ""); else if (getIntent().getStringExtra("sok") != null) sokt = getIntent().getStringExtra("sok"); bygg(); if (!sokt.isEmpty()) { taster.setVisibility(View.GONE); felt.setText(sokt); sok(sokt); } }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("sokt", sokt); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); String s = felt.getText().toString(); boolean skriver = taster.getVisibility() == View.VISIBLE; bygg(); taster.setVisibility(skriver ? View.VISIBLE : View.GONE); felt.setText(s); if (skriver) foreslar.run(); else if (!sokt.isEmpty()) sok(sokt); }

    private void bygg() {
        LinearLayout rot = new LinearLayout(this); rot.setOrientation(LinearLayout.VERTICAL); rot.setBackgroundColor(NATT); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(d(KANT), d(22), d(KANT), d(14));
        LinearLayout boks = new LinearLayout(this); boks.setGravity(Gravity.CENTER_VERTICAL); boks.setPadding(d(24), 0, d(10), 0); boks.setBackground(flate(Color.WHITE)); ImageView i = new ImageView(this); i.setImageResource(R.drawable.sok); i.setImageTintList(android.content.res.ColorStateList.valueOf(MenyActivity.PLOMME)); boks.addView(i, new LinearLayout.LayoutParams(d(36), d(36)));
        felt = new EditText(this); felt.setHint(lyd ? "Hva vil du høre?" : "Hva vil du se?"); felt.setTextSize(34); felt.setTypeface(MenyActivity.skrift(this)); felt.setTextColor(MenyActivity.PLOMME); felt.setHintTextColor(0xFF8D7480); felt.setBackground(null); felt.setSingleLine(true); felt.setPadding(d(18), 0, d(10), 0); felt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES); felt.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN); felt.setOnEditorActionListener((v, a, e) -> { sok(felt.getText().toString()); return true; }); boks.addView(felt, new LinearLayout.LayoutParams(0, -1, 1)); topp.addView(boks, new LinearLayout.LayoutParams(0, d(80), 1));
        if (new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(getPackageManager()) != null) { LinearLayout m = knapp("Snakk", R.drawable.mikrofon, MenyActivity.KORALL); m.setOnClickListener(v -> snakk()); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(80)); p.leftMargin = d(16); topp.addView(m, p); }
        LinearLayout til = knapp("Tilbake", R.drawable.tilbake, 0xFF5C3A4A); til.setOnClickListener(v -> finish()); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(80)); p.leftMargin = d(16); topp.addView(til, p); rot.addView(topp);
        ScrollView r = new ScrollView(this); r.setVerticalScrollBarEnabled(false); r.setOverScrollMode(View.OVER_SCROLL_NEVER); under = new LinearLayout(this); under.setOrientation(LinearLayout.VERTICAL); under.setPadding(0, d(14), 0, d(40)); r.addView(under); rot.addView(r, new LinearLayout.LayoutParams(-1, 0, 1)); taster = new Tastatur(this, felt, "Søk", 100, true, () -> sok(felt.getText().toString())); taster.setPadding(d(KANT - 4), 0, d(KANT - 4), d(10)); rot.addView(taster); felt.setOnClickListener(v -> skriving()); felt.addTextChangedListener(new TextWatcher() { @Override public void beforeTextChanged(CharSequence s, int a, int c, int e) { } @Override public void onTextChanged(CharSequence s, int a, int c, int e) { } @Override public void afterTextChanged(Editable e) { if (taster.getVisibility() != View.VISIBLE) return; hoved.removeCallbacks(foreslar); hoved.postDelayed(foreslar, 130); } }); setContentView(rot); getWindow().setNavigationBarColor(NATT); MenyActivity.rent(this); if (sokt.isEmpty()) forslag();
    }
    /** Før hun har søkt: det hun har søkt på før, og noen å begynne med. */
    private void forslag() {
        List<String> l = new ArrayList<>(huskede()); int egne = l.size(); for (String s : new String[]{"Hurtigruten", "Norge rundt", "Trekkspill", "Poirot", "Gamle filmer", "Ut i naturen", "Oddgeir Bruaset", "Kongefamilien", "Vesterålen", "Dansebandmusikk"}) if (l.size() < 12 && !l.contains(s)) l.add(s);
        TextView t = tekst(egne > 0 ? "Søkt på før, og noen forslag" : "Skriv, trykk på Snakk, eller velg her", 30); t.setPadding(d(KANT + 2), d(6), d(KANT), d(16)); under.addView(t); int bredde = getResources().getDisplayMetrics().widthPixels - 2 * d(KANT), brukt = 0; LinearLayout rad = null;
        for (String s : l) { LinearLayout b = knapp(s, 0, 0xFF3F2533); b.setOnClickListener(v -> { taster.setVisibility(View.GONE); felt.setText(s); sok(s); }); b.measure(0, 0); int w = b.getMeasuredWidth() + d(16); if (rad == null || brukt + w > bredde) { rad = new LinearLayout(this); rad.setPadding(d(KANT), 0, d(KANT), d(16)); under.addView(rad); brukt = 0; } brukt += w; LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, d(80)); p.rightMargin = d(16); rad.addView(b, p); }
    }
    private void snakk() {
        if (KnappService.naaSamtale()) return; try { startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "nb-NO").putExtra(RecognizerIntent.EXTRA_PROMPT, "Si hva du vil se").putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1), 1); } catch (ActivityNotFoundException e) { felt.requestFocus(); }
    }
    @Override protected void onActivityResult(int n, int svar, Intent d) { super.onActivityResult(n, svar, d); List<String> l = d == null || svar != RESULT_OK ? null : d.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS); if (l != null && !l.isEmpty()) { String s = Kalender.stor(l.get(0)); taster.setVisibility(View.GONE); felt.setText(s); sok(s); } }

    // --- mens hun skriver
    private void skriving() { if (taster.getVisibility() == View.VISIBLE) return; runde++; taster.setVisibility(View.VISIBLE); felt.requestFocus(); felt.setSelection(felt.length()); foreslar.run(); }
    private final Runnable foreslar = this::foresla; private Rad raden;
    private void foresla() {
        int r = ++runde; String q = felt.getText().toString().trim(); if (Emner.norm(q).length() < 2) { under.removeAllViews(); raden = null; forslag(); return; }
        bak.execute(() -> { List<Emner.Treff> n = Katalog.finn(this, q, 10); List<Nrk.Program> v = Videoer.finn(this, q, 8); int best = n.isEmpty() ? 0 : n.get(0).trinn; List<Rad.Kort> l = bland(q, n, v); hoved.post(() -> { if (r != runde || isDestroyed()) return; visForslag(l, best >= 60 ? "" : "Leter …"); if (best < 60 && !lyd) hoved.postDelayed(() -> { if (r == runde) direkte(r, q, l); }, 500); }); });
    }
    /** Nye programmer kan mangle i lista på nettbrettet. Da spørres NRK. */
    private void direkte(int r, String q, List<Rad.Kort> har) { bak.execute(() -> { List<Rad.Kort> l = new ArrayList<>(har); try { for (Nrk.Program p : Nrk.sok(this, q)) { boolean ny = true; for (Rad.Kort k : har) if (k.tittel.equals(p.tittel)) ny = false; if (ny) l.add(kort(q, p)); } } catch (Exception e) { android.util.Log.w("Meny", "NRK-søk: " + e.getClass().getSimpleName()); } hoved.post(() -> { if (r == runde && !isDestroyed()) visForslag(l, l.isEmpty() ? "Fant ingenting ennå. Prøv et annet ord." : ""); }); }); }
    private void visForslag(List<Rad.Kort> l, String ellers) { if (raden == null || raden.getParent() != under) { under.removeAllViews(); raden = new Rad(this, bak, "", 278, 156, KANT); under.addView(raden); TextView t = tekst("", 30); t.setPadding(d(KANT + 2), d(20), 0, 0); under.addView(t); } raden.sett(l); TextView t = (TextView) under.getChildAt(1); t.setText(l.isEmpty() ? ellers : ""); }
    /** Det hun kom for først, men et tydelig treff går foran uansett hvor det er. */
    private List<Rad.Kort> bland(String q, List<Emner.Treff> n, List<Nrk.Program> v) {
        List<Rad.Kort> tv = new ArrayList<>(), hore = new ArrayList<>(), vid = new ArrayList<>(), ut = new ArrayList<>(); for (Emner.Treff t : n) (t.e.type.equals("podkast") ? hore : tv).add(kort(q, Katalog.program(t.e))); for (int i = 0; i < v.size(); i++) { int x = i; Nrk.Program p = v.get(i); Rad.Kort k = new Rad.Kort(p.tittel, p.bilde, () -> { husk(q); Videoer.spill(this, v, x); }); k.under = "Video"; vid.add(k); }
        for (List<Rad.Kort> l : lyd ? Arrays.asList(hore, tv, vid) : video ? Arrays.asList(vid, tv, hore) : Arrays.asList(tv, vid, hore)) for (Rad.Kort k : l) if (tydelig(q, k)) ut.add(k); List<Rad.Kort> resten = new ArrayList<>(); for (List<Rad.Kort> l : lyd ? Arrays.asList(hore, tv, vid) : video ? Arrays.asList(vid, tv, hore) : Arrays.asList(tv, vid, hore)) for (Rad.Kort k : l) if (!tydelig(q, k)) resten.add(k); ut.addAll(resten); return ut;
    }
    /** Det hun skrev, står i tittelen. */
    private static boolean tydelig(String q, Rad.Kort k) { return (" " + Emner.norm(k.tittel)).contains(" " + Emner.norm(q)); }
    private Rad.Kort kort(String q, Nrk.Program p) { Rad.Kort k = new Rad.Kort(p.tittel, p.bilde, () -> { husk(q.length() < 4 ? p.tittel : q); apne(p); }); k.under = Katalog.slag(p.type); return k; }
    private void apne(Nrk.Program p) { if (p.type.equals("podkast")) startActivity(new Intent(this, TvActivity.class).putExtra("visning", "podkast:" + p.id).putExtra("tittel", p.tittel)); else KinoActivity.apne(this, p); }

    // --- hele søket
    private void sok(String s) {
        String q = s.trim(); if (q.length() < 2) return; hoved.removeCallbacks(foreslar); sokt = q; husk(q); int r = ++runde; raden = null; taster.setVisibility(View.GONE); under.removeAllViews(); TextView t = tekst("Leter etter «" + q + "» …", 32); t.setPadding(d(KANT + 2), d(20), 0, 0); under.addView(t); Rad nrk = new Rad(this, bak, "På NRK", 278, 166, KANT), vid = new Rad(this, bak, "Videoer", 278, 166, KANT), hore = new Rad(this, bak, "Å høre på", 278, 166, KANT); for (Rad x : lyd ? new Rad[]{hore, nrk, vid} : video ? new Rad[]{vid, nrk, hore} : new Rad[]{nrk, vid, hore}) { x.setVisibility(View.GONE); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = d(26); under.addView(x, p); } int[] svar = {0, 0};
        bak.execute(() -> { Katalog.les(this); List<Rad.Kort> l = new ArrayList<>(), h = new ArrayList<>(); Set<String> har = new HashSet<>(); for (Emner.Treff x : Katalog.finn(this, q, 40)) if (har.add(x.e.id)) (x.e.type.equals("podkast") ? h : l).add(kort(q, Katalog.program(x.e))); try { for (Nrk.Program p : Nrk.sok(this, q)) if (har.add(p.id)) l.add(kort(q, p)); } catch (Exception e) { android.util.Log.w("Meny", "NRK-søk: " + e.getClass().getSimpleName()); } hoved.post(() -> { ferdig(r, nrk, l, t, svar); ferdig(r, hore, h, t, svar); }); });
        bak.execute(() -> { List<Nrk.Program> v = Videoer.sok(this, q); List<Rad.Kort> l = new ArrayList<>(); for (int i = 0; i < v.size(); i++) { int n = i; Rad.Kort k = new Rad.Kort(v.get(i).tittel, v.get(i).bilde, () -> Videoer.spill(this, v, n)); k.under = v.get(i).under; l.add(k); } hoved.post(() -> ferdig(r, vid, l, t, svar)); });
    }
    private void ferdig(int r, Rad rad, List<Rad.Kort> l, TextView t, int[] svar) { if (r != runde || isDestroyed()) return; svar[0]++; svar[1] += l.size(); rad.sett(l); if (svar[1] > 0) t.setVisibility(View.GONE); else if (svar[0] == 3) t.setText("Fant ingenting om «" + sokt + "». Prøv med et annet ord."); }

    private SharedPreferences lager() { return getSharedPreferences("sok", MODE_PRIVATE); }
    private List<String> huskede() { List<String> l = new ArrayList<>(); try { JSONArray a = new JSONArray(lager().getString("sist", "[]")); for (int i = 0; i < a.length(); i++) l.add(a.getString(i)); } catch (JSONException ignorert) { } return l; }
    private void husk(String q) { List<String> l = huskede(); l.removeIf(x -> x.equalsIgnoreCase(q)); l.add(0, Kalender.stor(q)); lager().edit().putString("sist", new JSONArray(l.subList(0, Math.min(6, l.size()))).toString()).apply(); }
    private Drawable flate(int farge) { GradientDrawable g = new GradientDrawable(); g.setCornerRadius(d(Rad.RUND)); g.setColor(farge); return g; }
    private LinearLayout knapp(String s, int symbol, int farge) { LinearLayout k = new LinearLayout(this); k.setGravity(Gravity.CENTER); k.setPadding(d(26), 0, d(30), 0); k.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44FFFFFF), flate(farge), null)); if (symbol != 0) { ImageView i = new ImageView(this); i.setImageResource(symbol); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(36), d(36)); p.rightMargin = d(12); k.addView(i, p); } TextView t = tekst(s, 32); t.setMaxLines(1); t.setIncludeFontPadding(false); k.addView(t); return k; }
    private TextView tekst(String x, int st) { TextView t = new TextView(this); t.setText(x); t.setTextSize(st); t.setTextColor(Color.WHITE); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
