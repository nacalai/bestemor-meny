package no.willumsen.bestemormeny;

import android.app.Activity;
import android.app.SearchManager;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

/** Store temaer og et enkelt søk med tale eller skrift. Selve filmene vises i YouTube-appen. */
public class VideoActivity extends Side {
    private static final String YT = "com.google.android.youtube"; private boolean skriv; private EditText felt;
    @Override protected void onCreate(Bundle b) { super.onCreate(b); }
    @Override public void onBackPressed() { if (skriv) { skriv = false; tegn(); } else super.onBackPressed(); }
    @Override void tegn() {
        if (skriv) { skriving(); return; } LinearLayout rot = ramme("Se videoer", null), s = new LinearLayout(this); s.setGravity(Gravity.CENTER); s.setPadding(0, d(6), 0, d(4));
        TextView si = lys("Si hva du vil se", 34, v -> tale()); si.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.mikrofon, 0, 0, 0); si.setCompoundDrawablePadding(d(12)); s.addView(si, lp(-2, -2, 0, 12)); s.addView(mork("Skriv det", 34, v -> { skriv = true; tegn(); }), lp(-2, -2, 0, 12)); rot.addView(s);
        List<String[]> t = Oppsett.les(this).video; int kol = staende() ? 2 : 4, rader = staende() ? 4 : 2;
        for (int r = 0; r < rader; r++) { LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false); for (int k = 0; k < kol; k++) { int i = r * kol + k; if (i >= t.size()) { rad.addView(new Space(this), lp(0, -1, 1, 12)); continue; } String[] x = t.get(i); LinearLayout v = kort(); v.setGravity(Gravity.CENTER); TextView e = tekst(x[1], 60); e.setGravity(Gravity.CENTER); e.setIncludeFontPadding(false); v.addView(e); TextView n = tekst(x[0], 28); n.setGravity(Gravity.CENTER); n.setPadding(d(8), d(8), d(8), 0); v.addView(n); v.setOnClickListener(y -> sok(x[2])); rad.addView(v, lp(0, -1, 1, 12)); } rot.addView(rad, new LinearLayout.LayoutParams(-1, 0, 1)); }
        vis(rot);
    }
    private void skriving() {
        LinearLayout rot = ramme("Hva vil du se?", null), r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(d(12), d(20), d(12), 0);
        felt = new EditText(this); felt.setTextSize(36); felt.setTextColor(MenyActivity.PLOMME); felt.setTypeface(MenyActivity.skrift(this)); felt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES); felt.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI); felt.setBackground(MenyActivity.kort(this)); felt.setPadding(d(28), d(16), d(28), d(16)); felt.setHint("For eksempel: trekkspill");
        felt.setOnEditorActionListener((v, a, e) -> { sok(felt.getText().toString()); return true; }); r.addView(felt, new LinearLayout.LayoutParams(0, -2, 1)); TextView k = lys("Søk", 36, v -> sok(felt.getText().toString())); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.leftMargin = d(20); r.addView(k, p); rot.addView(r); vis(rot);
        felt.requestFocus(); hoved.postDelayed(() -> { if (felt != null) getSystemService(InputMethodManager.class).showSoftInput(felt, 0); }, 300);
    }
    private void tale() {
        RadioService.stopp(this);
        try { startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "nb-NO").putExtra(RecognizerIntent.EXTRA_PROMPT, "Hva vil du se?"), 1); }
        catch (ActivityNotFoundException e) { skriv = true; tegn(); }
    }
    @Override protected void onActivityResult(int k, int svar, Intent i) { super.onActivityResult(k, svar, i); if (k != 1 || svar != Activity.RESULT_OK || i == null) return; ArrayList<String> r = i.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS); if (r != null && !r.isEmpty()) sok(r.get(0)); }
    private void sok(String s) {
        s = s.trim(); if (s.isEmpty()) return; skriv = false; RadioService.stopp(this);
        try {
            if (s.equals("shorts")) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/shorts")).setPackage(YT));
            else startActivity(new Intent(Intent.ACTION_SEARCH).setPackage(YT).putExtra(SearchManager.QUERY, s).putExtra("query", s).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } catch (ActivityNotFoundException e) { Toast.makeText(this, "YouTube er ikke installert", Toast.LENGTH_LONG).show(); }
    }
}
