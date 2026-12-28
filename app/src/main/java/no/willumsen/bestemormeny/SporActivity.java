package no.willumsen.bestemormeny;

import android.content.Intent;
import android.graphics.*;
import android.os.Bundle;
import android.speech.tts.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/**
 * Slå opp: hun skriver, og emnene kommer mens hun skriver. Hun trykker på det riktige og får ett kort svar med bilde, som også kan leses høyt.
 * Ingen lenker og ingen gjetting. Finnes ikke svaret, sies det rett ut.
 */
public class SporActivity extends Side {
    /** Noe å begynne med. Navnet på siden, tegnet og teksten hun ser. */
    private static final String[][] IDEER = {{"Nordlys", "🌌", "Nordlys"}, {"Hurtigruten", "🚢", "Hurtigruten"}, {"Spermhval", "🐋", "Spermhval"}, {"Alf Prøysen", "🎵", "Alf Prøysen"}, {"Potet", "🥔", "Poteten"}, {"Låvesvale", "🐦", "Låvesvala"}, {"Sortland", "🔵", "Sortland"}, {"Havørn", "🦅", "Havørna"}, {"Midnattssol", "🌞", "Midnattssola"}, {"Tørrfisk", "🐟", "Tørrfisk"}, {"Einar Gerhardsen", "👓", "Einar Gerhardsen"}, {"Bunad", "👗", "Bunad"}, {"Multe", "🟠", "Molta"}, {"Nordkapp", "🌍", "Nordkapp"}, {"Svalbard", "🐻‍❄️", "Svalbard"}, {"Lofoten", "⛰️", "Lofoten"}, {"Kaffe", "☕", "Kaffe"}, {"Månen", "🌕", "Månen"}, {"Trekkspill", "🪗", "Trekkspill"}, {"Knut Hamsun", "📖", "Knut Hamsun"}, {"Galdhøpiggen", "🏔️", "Galdhøpiggen"}, {"Lefse", "🫓", "Lefse"}, {"Rødstrupe", "🐦", "Rødstrupen"}, {"Oter", "🦦", "Oteren"}, {"Lundefugl", "🐧", "Lundefuglen"}, {"Vesterålen", "🏝️", "Vesterålen"}, {"Blåbær", "🫐", "Blåbær"}, {"Strikking", "🧶", "Strikking"}, {"Roald Amundsen", "🧭", "Roald Amundsen"}, {"Reinsdyr", "🦌", "Reinen"}, {"Andøya", "🚀", "Andøya"}, {"Selma Lagerlöf", "🪿", "Selma Lagerlöf"}};
    private static final int FORSLAG = 4;
    private final ExecutorService bak = Executors.newFixedThreadPool(4); private EditText felt; private GridLayout rute; private TextView hint; private int runde; private String skrevet = "", hva = ""; private Oppslag.Side side; private String henter = ""; private boolean feil; private List<String[]> hele; private int kapittel; private TextToSpeech stemme; private boolean kanLese, leser; private TextView lesKnapp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); if (b != null) skrevet = b.getString("skrevet", ""); bak.execute(() -> { try { Emner.les(getAssets().open("emner.tsv")); hoved.post(() -> { if (!isDestroyed() && side == null && !skrevet.isEmpty()) finn(); }); } catch (IOException | RuntimeException e) { android.util.Log.w("Meny", "Emner: " + e); } });
        stemme = new TextToSpeech(this, s -> { if (s != TextToSpeech.SUCCESS || isDestroyed()) return; Locale nb = new Locale("nb", "NO"); if (stemme.isLanguageAvailable(nb) < TextToSpeech.LANG_AVAILABLE) return; stemme.setLanguage(nb); stemme.setSpeechRate(.88f); stemme.setOnUtteranceProgressListener(new UtteranceProgressListener() { @Override public void onStart(String i) { } @Override public void onDone(String i) { if (i.equals("slutt")) hoved.post(() -> lest(false)); } @Override public void onError(String i) { hoved.post(() -> lest(false)); } }); hoved.post(() -> { kanLese = true; if (lesKnapp != null) lesKnapp.setVisibility(View.VISIBLE); }); });
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("skrevet", skrevet); }
    @Override protected void onPause() { ti(); super.onPause(); }
    @Override protected void onDestroy() { bak.shutdownNow(); if (stemme != null) stemme.shutdown(); super.onDestroy(); }
    @Override public void onBackPressed() { if (hele != null) { ti(); hele = null; tegn(); } else if (side != null || !henter.isEmpty() || feil) { ti(); runde++; side = null; henter = ""; feil = false; tegn(); } else if (!skrevet.isEmpty()) { skrevet = ""; tegn(); } else super.onBackPressed(); }

    @Override void tegn() { if (side != null && hele != null) artikkel(); else if (side != null) svar(); else if (!henter.isEmpty() || feil) vent(); else sok(); }

    // --- skrive og velge
    private void sok() {
        LinearLayout rot = kol(), topp = new LinearLayout(this), boks = kort(); rot.setPadding(d(32), d(14), d(32), d(16)); topp.setClipChildren(false); topp.setGravity(Gravity.CENTER_VERTICAL); boks.setOrientation(LinearLayout.HORIZONTAL); boks.setGravity(Gravity.CENTER_VERTICAL); boks.setPadding(d(26), 0, d(14), 0); ImageView i = new ImageView(this); i.setImageResource(R.drawable.sok); i.setImageTintList(android.content.res.ColorStateList.valueOf(MenyActivity.KORALL)); boks.addView(i, new LinearLayout.LayoutParams(d(40), d(40)));
        felt = new EditText(this); felt.setHint("Hva vil du vite om?"); felt.setTextSize(36); felt.setTypeface(MenyActivity.skrift(this)); felt.setTextColor(MenyActivity.PLOMME); felt.setHintTextColor(0xFF9A7F89); felt.setBackground(null); felt.setSingleLine(true); felt.setPadding(d(20), 0, d(10), 0); felt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); felt.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN); felt.setText(skrevet); felt.setSelection(skrevet.length()); boks.addView(felt, new LinearLayout.LayoutParams(0, -1, 1));
        TextView bort = tekst("Visk ut", 28); bort.setGravity(Gravity.CENTER); bort.setPadding(d(24), 0, d(24), 0); bort.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 20)); bort.setVisibility(skrevet.isEmpty() ? View.GONE : View.VISIBLE); bort.setOnClickListener(v -> felt.setText("")); boks.addView(bort, new LinearLayout.LayoutParams(-2, d(66)));
        topp.addView(boks, new LinearLayout.LayoutParams(0, d(80), 1)); TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> onBackPressed()); LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, d(80)); tp.leftMargin = d(18); topp.addView(til, tp); rot.addView(topp); hint = dus("", 27); hint.setPadding(d(14), d(14), 0, d(2)); rot.addView(hint); rute = new GridLayout(this); rute.setClipChildren(false); rot.addView(rute, new LinearLayout.LayoutParams(-1, 0, 1)); rot.addView(new Tastatur(this, felt, "Slå opp", staende() ? 92 : 112, false, this::ferdigSkrevet), new LinearLayout.LayoutParams(-1, -2)); vis(rot); felt.requestFocus();
        felt.addTextChangedListener(new TextWatcher() { @Override public void beforeTextChanged(CharSequence s, int a, int c, int e) { } @Override public void onTextChanged(CharSequence s, int a, int c, int e) { } @Override public void afterTextChanged(Editable e) { skrevet = e.toString(); bort.setVisibility(skrevet.isEmpty() ? View.GONE : View.VISIBLE); hoved.removeCallbacks(finner); hoved.postDelayed(finner, 120); } });
        felt.setOnEditorActionListener((v, a, e) -> { ferdigSkrevet(); return true; }); finn();
    }
    private final Runnable finner = this::finn;
    private void finn() {
        if (felt == null || side != null) return; int r = ++runde; String q = skrevet; if (Emner.tolk(q).om.length() < 2) { ideer(); return; }
        bak.execute(() -> { List<Emner.Treff> t = Emner.finn(q, FORSLAG); hoved.post(() -> { if (r != runde || isDestroyed()) return; if (!t.isEmpty()) visTreff(t); if (t.size() < 2 || t.get(0).trinn < 60) hoved.postDelayed(() -> { if (r == runde) paaNett(r, q, t); }, 700); }); });
    }
    /** Lite på nettbrettet om dette: spør Wikipedia, men først når hun har sluttet å skrive. */
    private void paaNett(int r, String q, List<Emner.Treff> har) {
        bak.execute(() -> { List<Emner.Emne> l; try { l = Oppslag.sok(Emner.tolk(q).om); } catch (IOException | org.json.JSONException e) { l = null; } final List<Emner.Emne> n = l; hoved.post(() -> { if (r != runde || isDestroyed() || side != null) return; List<Emner.Treff> alle = new ArrayList<>(har); if (n != null) for (Emner.Emne e : n) { boolean ny = true; for (Emner.Treff x : alle) if (x.e.tittel.equals(e.tittel)) ny = false; if (ny && alle.size() < FORSLAG) { Emner.Treff x = new Emner.Treff(); x.e = e; x.vis = e.tittel; alle.add(x); } } if (alle.isEmpty()) { rute.removeAllViews(); hint.setVisibility(View.VISIBLE); hint.setText(n == null ? "Fikk ikke kontakt med leksikonet akkurat nå." : "Fant ingenting om dette. Prøv med ett ord, for eksempel navnet."); } else visEmner(alle); }); });
    }
    private void ferdigSkrevet() { List<Emner.Treff> t = Emner.finn(skrevet, 2); if (!t.isEmpty() && t.get(0).trinn >= 96 && (t.size() < 2 || t.get(0).poeng > t.get(1).poeng + 6)) { hva = Emner.tolk(skrevet).hva; apne(t.get(0).e.tittel, t.get(0).vis); } else if (t.isEmpty()) finn(); else { hva = Emner.tolk(skrevet).hva; hint.setVisibility(View.VISIBLE); hint.setText("Trykk på det du mener"); } }
    private void ideer() {
        hint.setText("Skriv ett ord, eller velg noe her"); hint.setVisibility(View.VISIBLE); rute.removeAllViews(); int kol = staende() ? 2 : 4; rute.setColumnCount(kol); List<String[]> l = new ArrayList<>(Arrays.asList(IDEER)); int dag = (int) (java.time.LocalDate.now(Kalender.NORGE).toEpochDay() % 8) * 4;
        for (int k = 0; k < 4; k++) { String[] x = l.get((dag + k) % l.size()); LinearLayout v = kort(); v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(d(18), 0, d(10), 0); TextView e = tekst(x[1], 40); v.addView(e); TextView t = tekst(x[2], 28); t.setPadding(d(14), 0, 0, 0); t.setMaxLines(2); v.addView(t); v.setOnClickListener(y -> { hva = ""; apne(x[0], x[2]); }); rute.addView(v, celle(k, kol, 118)); }
    }
    private void visTreff(List<Emner.Treff> t) { visEmner(t); }
    private void visEmner(List<Emner.Treff> l) {
        hint.setVisibility(View.GONE); rute.removeAllViews(); int kol = staende() ? 2 : 4, r = runde; rute.setColumnCount(kol);
        for (int k = 0; k < l.size(); k++) {
            Emner.Treff tr = l.get(k); Emner.Emne e = tr.e; LinearLayout v = kort(); v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(d(12), 0, d(10), 0); ImageView b = new ImageView(this); b.setScaleType(ImageView.ScaleType.CENTER_CROP); b.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 16)); b.setClipToOutline(true); v.addView(b, new LinearLayout.LayoutParams(d(92), d(132)));
            LinearLayout h = kol(); h.setPadding(d(14), 0, 0, 0); String navn = e.om.isEmpty() ? tr.vis : tr.vis.replaceAll("\\s*\\(.*\\)", ""); TextView t = tekst(navn, 28), u = dus(Kalender.stor(e.om), 20); int plass = (getResources().getDisplayMetrics().widthPixels - d(64)) / kol - d(16 + 12 + 92 + 14 + 14); for (int st = 28; st > 18; st--) { t.setTextSize(st); float w = 0; for (String o : navn.split(" ")) w = Math.max(w, t.getPaint().measureText(o)); if (w <= plass) break; } for (TextView x : new TextView[]{t, u}) { x.setMaxLines(2); x.setEllipsize(TextUtils.TruncateAt.END); x.setIncludeFontPadding(false); } u.setPadding(0, d(6), 0, 0); h.addView(t); if (!e.om.isEmpty()) h.addView(u); v.addView(h, new LinearLayout.LayoutParams(0, -2, 1)); v.setOnClickListener(x -> { hva = Emner.tolk(skrevet).hva; apne(e.tittel, tr.vis); }); rute.addView(v, celle(k, kol, 160));
            if (!e.bilde.isEmpty()) { String a = Oppslag.filsti(e.bilde, 330); Bitmap m = Nyheter.radIMinnet(a); if (m != null) b.setImageBitmap(m); else hoved.postDelayed(() -> { if (r != runde || bak.isShutdown()) return; bak.execute(() -> { Bitmap y = Nyheter.radBilde(a); hoved.post(() -> { if (y != null) b.setImageBitmap(y); }); }); }, 350); }
        }
    }
    private GridLayout.LayoutParams celle(int k, int kol, int hoyde) { GridLayout.LayoutParams p = new GridLayout.LayoutParams(GridLayout.spec(k / kol), GridLayout.spec(k % kol, 1f)); p.width = 0; p.height = d(hoyde); p.setMargins(d(8), d(8), d(8), d(8)); return p; }

    // --- svaret
    private void apne(String tittel, String navn) {
        int r = ++runde; henter = navn; feil = false; String h = hva; vent();
        bak.execute(() -> { Oppslag.Side s = null; try { s = Oppslag.hent(tittel, h); } catch (IOException | org.json.JSONException | RuntimeException e) { android.util.Log.w("Meny", "Oppslag: " + e.getMessage()); } final Oppslag.Side f = s; hoved.post(() -> { if (r != runde || isDestroyed()) return; henter = ""; hele = null; side = f; if (f != null && !navn.isEmpty()) f.navn = navn; feil = f == null; tegn(); }); });
    }
    private void vent() { LinearLayout rot = ramme(henter.isEmpty() ? "Slå opp" : henter, null); TextView t = tekst(feil ? "Fikk ikke kontakt med leksikonet akkurat nå. Prøv igjen litt senere." : "Slår opp …", 36); t.setGravity(Gravity.CENTER); rot.addView(t, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot); }
    private void svar() {
        Oppslag.Side s = side; LinearLayout rot = ramme(s.navn.isEmpty() ? s.tittel.replaceAll("\\s*\\(.*\\)", "") : s.navn, null), midt = new LinearLayout(this); boolean st = staende(); midt.setOrientation(st ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); midt.setClipChildren(false);
        if (!s.bilde.isEmpty()) { ImageView b = new ImageView(this); b.setScaleType(ImageView.ScaleType.CENTER_CROP); b.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 32)); b.setClipToOutline(true); midt.addView(b, st ? lp(-1, 0, 4, 10) : lp(0, -1, 5, 10)); bak.execute(() -> { Bitmap x = Nyheter.bilde(s.bilde, 700); hoved.post(() -> { if (x == null) return; if (x.getHeight() > x.getWidth() * 1.15f) b.setScaleType(ImageView.ScaleType.FIT_CENTER); b.setImageBitmap(x); }); }); }
        LinearLayout k = kort(); k.setPadding(d(34), d(24), d(34), d(20)); k.setClipChildren(true); ScrollView r = new ScrollView(this); r.setVerticalFadingEdgeEnabled(true); r.setFadingEdgeLength(d(30)); r.setVerticalScrollBarEnabled(false); LinearLayout t = kol(); r.addView(t); if (!s.svar.isEmpty()) { TextView x = tekst(s.svar, 40); x.setTextColor(ROD); x.setPadding(0, 0, 0, d(14)); t.addView(x); } TextView x = tekst(s.tekst, s.svar.isEmpty() ? 32 : 29); x.setLineSpacing(0, 1.1f); t.addView(x); k.addView(r, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout u = new LinearLayout(this); u.setGravity(Gravity.CENTER_VERTICAL); u.setPadding(0, d(14), 0, 0); lesKnapp = lys("Les høyt", 30, v -> { if (leser) ti(); else les(); }); lesKnapp.setVisibility(kanLese ? View.VISIBLE : View.GONE); TextView mye = mork("Les mer", 30, v -> hent(s, (TextView) v)); LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-2, -2); mp.rightMargin = d(16); u.addView(mye, mp); u.addView(lesKnapp); TextView kilde = dus("Fra Wikipedia", 22); kilde.setPadding(d(20), 0, 0, 0); u.addView(kilde); k.addView(u); midt.addView(k, st ? lp(-1, 0, 6, 10) : lp(0, -1, 7, 10)); rot.addView(midt, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout ned = new LinearLayout(this); ned.setClipChildren(false); for (int i = 0; i < Math.min(st ? 1 : 2, s.fakta.size()); i++) { LinearLayout f = kort(); f.setGravity(Gravity.CENTER_VERTICAL); f.setPadding(d(24), 0, d(16), 0); TextView a = dus(s.fakta.get(i)[0], 22), b = tekst(s.fakta.get(i)[1], 28); b.setMaxLines(2); b.setAutoSizeTextTypeUniformWithConfiguration(19, 28, 1, android.util.TypedValue.COMPLEX_UNIT_SP); f.addView(a); f.addView(b, new LinearLayout.LayoutParams(-1, d(44))); ned.addView(f, lp(0, -1, 1, 8)); }
        TextView se = mork("Se noe om dette", 30, v -> startActivity(new Intent(this, SokActivity.class).putExtra("sok", (s.navn.isEmpty() ? s.tittel : s.navn).replaceAll("\\s*\\(.*\\)", "")))); se.setGravity(Gravity.CENTER); ned.addView(se, lp(0, -1, 1, 8)); TextView mer = lys("Slå opp mer", 30, v -> { skrevet = ""; hva = ""; ti(); side = null; hele = null; tegn(); }); mer.setGravity(Gravity.CENTER); ned.addView(mer, lp(0, -1, 1, 8)); rot.addView(ned, new LinearLayout.LayoutParams(-1, d(122))); vis(rot);
    }
    // --- hele artikkelen, ett kapittel om gangen
    private void hent(Oppslag.Side s, TextView k) {
        ti(); k.setText("Henter …"); k.setEnabled(false); int r = runde; bak.execute(() -> { List<String[]> l = null; try { l = Oppslag.alt(s.tittel); } catch (IOException | org.json.JSONException | RuntimeException e) { android.util.Log.w("Meny", "Artikkel: " + e.getMessage()); } final List<String[]> f = l; hoved.post(() -> { if (r != runde || isDestroyed() || side != s) return; if (f == null) { k.setText("Fikk ikke kontakt"); return; } hele = f; kapittel = 0; tegn(); }); });
    }
    private void artikkel() {
        String[] k = hele.get(kapittel); LinearLayout rot = ramme(side.navn.isEmpty() ? side.tittel.replaceAll("\\s*\\(.*\\)", "") : side.navn, null), midt = new LinearLayout(this); boolean st = staende(); midt.setClipChildren(false);
        if (!st && hele.size() > 1) { ScrollView v = new ScrollView(this); v.setVerticalScrollBarEnabled(false); v.setVerticalFadingEdgeEnabled(true); v.setFadingEdgeLength(d(40)); LinearLayout l = kol(); v.addView(l); View valgt = null; for (int i = 0; i < hele.size(); i++) { int n = i; boolean paa = i == kapittel; TextView t = tekst(hele.get(i)[0], 25); t.setPadding(d(20), d(16), d(14), d(16)); t.setMaxLines(2); t.setEllipsize(TextUtils.TruncateAt.END); t.setBackground(MenyActivity.flate(this, paa ? MenyActivity.PLOMME : 0xFFFFE3D6, 18)); if (paa) { t.setTextColor(Color.WHITE); valgt = t; } t.setOnClickListener(x -> blaTil(n)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = d(10); l.addView(t, p); } midt.addView(v, lp(0, -1, 3, 10)); View z = valgt; if (z != null) v.post(() -> v.scrollTo(0, Math.max(0, z.getTop() - d(90)))); }
        LinearLayout a = kort(); a.setClipChildren(true); a.setPadding(d(36), d(20), d(36), d(18)); ScrollView r = new ScrollView(this); r.setVerticalFadingEdgeEnabled(true); r.setFadingEdgeLength(d(40)); r.setScrollbarFadingEnabled(false); LinearLayout t = kol(); r.addView(t); TextView h = tekst(kapittel == 0 ? "Kort om" : k[0], 38); h.setTextColor(ROD); t.addView(h);
        for (String x : k[1].split("\n+")) { String y = x.trim(); if (y.isEmpty()) continue; boolean u = y.startsWith("#"); TextView v = tekst(u ? y.substring(1) : y, u ? 32 : 29); if (!u) v.setTypeface(MenyActivity.skrift(this), Typeface.NORMAL); v.setLineSpacing(0, 1.18f); v.setPadding(0, d(u ? 22 : 12), 0, 0); t.addView(v); } a.addView(r, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout u = new LinearLayout(this); u.setGravity(Gravity.CENTER_VERTICAL); u.setPadding(0, d(14), 0, 0); if (kapittel + 1 < hele.size()) { TextView n = mork("Neste: " + hele.get(kapittel + 1)[0], 28, v -> blaTil(kapittel + 1)); n.setMaxLines(1); n.setEllipsize(TextUtils.TruncateAt.END); n.setMaxWidth(d(480)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.rightMargin = d(16); u.addView(n, p); } lesKnapp = lys("Les høyt", 28, v -> { if (leser) ti(); else les(); }); lesKnapp.setVisibility(kanLese ? View.VISIBLE : View.GONE); u.addView(lesKnapp); a.addView(u); midt.addView(a, lp(0, -1, 8, 10)); rot.addView(midt, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    private void blaTil(int n) { ti(); kapittel = n; tegn(); }

    private void les() {
        if (KnappService.naaSamtale() || side == null) return; RadioService.stopp(this); lest(true); String s = hele != null ? hele.get(kapittel)[1].replace("#", "") : side.svar.isEmpty() ? side.tekst : side.svar + " " + side.tekst; List<String> biter = new ArrayList<>(); for (String x : s.split("\n+")) for (int i = 0; i < x.length(); i += 3500) if (!x.trim().isEmpty()) biter.add(x.substring(i, Math.min(x.length(), i + 3500)));
        for (int i = 0; i < biter.size(); i++) stemme.speak(biter.get(i), i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, i == biter.size() - 1 ? "slutt" : "del" + i);
    }
    private void ti() { if (stemme != null && leser) stemme.stop(); lest(false); }
    private void lest(boolean paa) { leser = paa; if (lesKnapp != null) lesKnapp.setText(paa ? "Stopp" : "Les høyt"); }
}
