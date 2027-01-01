package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

/** Nettbrettet som fjernkontroll: pause, lyd, «Se her i stedet» og «Slå av TV-en». Ingenting annet. */
public class FjernActivity extends Skjerm {
    private static final int ROD = 0xFFA63A2E, DUS = 0xFF6E5560;
    private final Handler hoved = new Handler(Looper.getMainLooper()); private final ExecutorService bak = Executors.newSingleThreadExecutor(); private Bitmap bilde; private String bildeFor = ""; private TextView lydTekst, over, navn, under, pauseTekst; private ImageView pauseIkon, plakat; private TextView herKnapp; private View fylt, rest, lydFylt, lydRest, prikk; private LinearLayout pause; private boolean borte; private long apnet;
    static void vis(Context c) { c.startActivity(new Intent(c, FjernActivity.class)); }
    /** Hun tok på bildene mens noe står på TV-en. Ligger siden der fra før, hentes den fram igjen. */
    static void fraBildene(Context c) { c.startActivity(new Intent(c, FjernActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)); }
    private int d(float v) { return MenyActivity.dp(this, v); }
    private TextView tekst(String s, int st, int farge) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(farge); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private TextView knapp(String s, int st, int farge, Runnable r) { TextView t = tekst(s, st, Color.WHITE); t.setGravity(Gravity.CENTER); t.setBackground(MenyActivity.flate(this, farge, 28)); t.setOnClickListener(v -> { v.animate().scaleX(.95f).scaleY(.95f).setDuration(70).withEndAction(() -> v.animate().scaleX(1).scaleY(1).setDuration(140)).start(); r.run(); }); return t; }
    private LinearLayout.LayoutParams lp(int b, int h, float v, int venstre, int topp) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(b, h, v); p.leftMargin = d(venstre); p.topMargin = d(topp); return p; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); RadioService.stopp(this); apnet = SystemClock.elapsedRealtime(); boolean st = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        LinearLayout rot = new LinearLayout(this); rot.setOrientation(LinearLayout.VERTICAL); rot.setPadding(d(36), d(26), d(36), d(30));
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); prikk = new View(this); prikk.setBackground(MenyActivity.flate(this, MenyActivity.KORALL, 20)); topp.addView(prikk, new LinearLayout.LayoutParams(d(22), d(22))); over = tekst("", 32, ROD); topp.addView(over, lp(0, -2, 1, 16, 0)); TextView h = MenyActivity.pille(this, "Hjem", 32, R.drawable.hjem); h.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 20)); h.setOnClickListener(v -> MenyActivity.hjem(this)); topp.addView(h); rot.addView(topp);
        LinearLayout midt = new LinearLayout(this); midt.setOrientation(st ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); plakat = new Utsnitt(this); plakat.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 32)); plakat.setClipToOutline(true); midt.addView(plakat, st ? new LinearLayout.LayoutParams(-1, 0, 1) : new LinearLayout.LayoutParams(0, -1, 42));
        LinearLayout hoyre = new LinearLayout(this); hoyre.setOrientation(LinearLayout.VERTICAL); navn = tekst("", 48, MenyActivity.PLOMME); navn.setMaxLines(4); navn.setEllipsize(TextUtils.TruncateAt.END); navn.setLineSpacing(0, .95f); navn.setAutoSizeTextTypeUniformWithConfiguration(22, 48, 2, android.util.TypedValue.COMPLEX_UNIT_SP); navn.setGravity(Gravity.BOTTOM); under = tekst("", 28, DUS); hoyre.addView(navn, new LinearLayout.LayoutParams(-1, 0, 1)); hoyre.addView(under);
        LinearLayout strek = new LinearLayout(this); strek.setBackground(MenyActivity.flate(this, 0xFFEADBD0, 8)); strek.setClipToOutline(true); fylt = new View(this); fylt.setBackgroundColor(MenyActivity.KORALL); rest = new Space(this); strek.addView(fylt, new LinearLayout.LayoutParams(0, -1, 0)); strek.addView(rest, new LinearLayout.LayoutParams(0, -1, 1)); hoyre.addView(strek, lp(-1, d(12), 0, 0, 12));
        pause = new LinearLayout(this); pause.setGravity(Gravity.CENTER); pause.setBackground(MenyActivity.flate(this, MenyActivity.KORALL, 32)); pauseIkon = new ImageView(this); pause.addView(pauseIkon, new LinearLayout.LayoutParams(d(64), d(64))); pauseTekst = tekst("", 48, Color.WHITE); pauseTekst.setPadding(d(20), 0, 0, 0); pause.addView(pauseTekst); pause.setOnClickListener(v -> { Fjernsyn.si(Fjernsyn.gar ? "pause" : "fortsett"); v.animate().scaleX(.97f).scaleY(.97f).setDuration(70).withEndAction(() -> v.animate().scaleX(1).scaleY(1).setDuration(150)).start(); }); hoyre.addView(pause, lp(-1, d(136), 0, 0, 24)); midt.addView(hoyre, st ? lp(-1, d(380), 0, 0, 16) : lp(0, -1, 58, 36, 0)); LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, 0, 1); mp.topMargin = d(22); rot.addView(midt, mp);
        LinearLayout lyd = new LinearLayout(this); lyd.setGravity(Gravity.CENTER_VERTICAL); lyd.setPadding(d(14), 0, d(14), 0); lyd.setBackground(MenyActivity.flate(this, Color.WHITE, 32)); lyd.addView(knapp("–", 60, MenyActivity.PLOMME, () -> Fjernsyn.lyd(-1)), new LinearLayout.LayoutParams(d(180), d(96))); TextView lt = lydTekst = tekst("Lyd på TV-en", 34, MenyActivity.PLOMME); lt.setMaxLines(1); lyd.addView(lt, lp(-2, -2, 0, 34, 0)); LinearLayout ls = new LinearLayout(this); ls.setBackground(MenyActivity.flate(this, 0xFFEADBD0, 12)); ls.setClipToOutline(true); lydFylt = new View(this); lydFylt.setBackgroundColor(MenyActivity.KORALL); lydRest = new Space(this); ls.addView(lydFylt, new LinearLayout.LayoutParams(0, -1, 1)); ls.addView(lydRest, new LinearLayout.LayoutParams(0, -1, 1)); LinearLayout.LayoutParams lsp = lp(0, d(20), 1, 26, 0); lsp.rightMargin = d(34); lyd.addView(ls, lsp); lyd.addView(knapp("+", 56, MenyActivity.PLOMME, () -> Fjernsyn.lyd(1)), new LinearLayout.LayoutParams(d(180), d(96))); if (Lokalt.les(this).optString("tvLyd").equals("av")) lyd.setVisibility(View.GONE); /* TV-en tar ikke imot lyd fra pinnen */ rot.addView(lyd, lp(-1, d(124), 0, 0, 22));
        LinearLayout ned = new LinearLayout(this); ned.addView(herKnapp = knapp("", 38, MenyActivity.PLOMME, this::her), new LinearLayout.LayoutParams(0, d(124), 1)); ned.addView(knapp("Slå av TV-en", 38, MenyActivity.PLOMME, () -> { borte = true; Fjernsyn.slaaAv(); MenyActivity.hjem(this); finish(); }), lp(0, d(124), 1, 22, 0)); rot.addView(ned, lp(-1, -2, 0, 0, 22));
        setContentView(rot); MenyActivity.rent(this); android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(prikk, View.ALPHA, 1, .25f); a.setDuration(900); a.setRepeatMode(android.animation.ValueAnimator.REVERSE); a.setRepeatCount(-1); a.start(); tegn();
        rot.setAlpha(0); rot.setTranslationY(d(40)); rot.animate().alpha(1).translationY(0).setDuration(320).start();
    }
    /** Programmet flytter tilbake til nettbrettet, på samme sted. */
    private void her() {
        Nrk.Program p = Fjernsyn.program; long s = Fjernsyn.pos, l = Fjernsyn.lengde; borte = true; if (p == null) { finish(); return; } if (!Fjernsyn.direkte(p) && s > 30) Nrk.lagre(this, p, s, l, false); Fjernsyn.stopp(); if (Fjernsyn.lyd(p)) { RadioService.spill(this, p); startActivity(new Intent(this, LydActivity.class)); finish(); return; }
        try { startActivity(new Intent(this, SpillerActivity.class).putExtra("program", p.json().toString()).putExtra("her", true)); } catch (org.json.JSONException ignorert) { } finish();
    }
    private void vekt(View a, float va, View b, float vb) { ((LinearLayout.LayoutParams) a.getLayoutParams()).weight = va; ((LinearLayout.LayoutParams) b.getLayoutParams()).weight = vb; a.getParent().requestLayout(); }
    private final Runnable tegner = this::tegn; private final Runnable puls = new Runnable() { @Override public void run() { tegn(); hoved.postDelayed(this, 1000); } };
    private void tegn() {
        if (isDestroyed() || borte) return; Nrk.Program p = Fjernsyn.program; boolean starter = Fjernsyn.venter() || Fjernsyn.modus.equals("starter");
        if (!Fjernsyn.viser()) { if (p != null && SystemClock.elapsedRealtime() - apnet > 58_000 || p == null && SystemClock.elapsedRealtime() - apnet > 1500) { borte = true; if (p != null) Toast.makeText(this, "TV-en svarer ikke", Toast.LENGTH_LONG).show(); MenyActivity.hjem(this); finish(); } return; }
        if (p == null) return; boolean kanal = Fjernsyn.direkte(p); String her = Fjernsyn.lyd(p) ? "Hør her i stedet" : "Se her i stedet"; if (!her.contentEquals(herKnapp.getText())) herKnapp.setText(her); over.setText(starter ? SystemClock.elapsedRealtime() - apnet > 20_000 ? "Venter på TV-en …" : "Slår på TV-en …" : Fjernsyn.gar ? "Spiller på TV-en" : "På pause"); navn.setText(p.navn.isEmpty() ? p.tittel : p.navn); long igjen = Fjernsyn.lengde - Fjernsyn.pos;
        under.setText(kanal ? p.under.split("\n")[0] : Fjernsyn.lengde > 0 ? Nrk.minutter(igjen).replace("min", igjen < 90 ? "minutt" : "minutter").replace(" t", igjen < 7200 ? " time" : " timer") + " igjen" : ""); ((View) fylt.getParent()).setVisibility(kanal ? View.INVISIBLE : View.VISIBLE); if (Fjernsyn.lengde > 0) vekt(fylt, Fjernsyn.pos, rest, Math.max(0, igjen));
        boolean gar = Fjernsyn.gar || starter; pauseTekst.setText(gar ? "Pause" : "Fortsett"); pauseIkon.setImageResource(gar ? R.drawable.pause : R.drawable.spillstor); pause.setAlpha(starter ? .45f : 1); pause.setEnabled(!starter); boolean ukjent = Fjernsyn.lyd < 0; ((View) lydFylt.getParent()).setVisibility(ukjent ? View.GONE : View.VISIBLE); lydTekst.setGravity(ukjent ? Gravity.CENTER : Gravity.START); ((LinearLayout.LayoutParams) lydTekst.getLayoutParams()).weight = ukjent ? 1 : 0; ((LinearLayout.LayoutParams) lydTekst.getLayoutParams()).rightMargin = ukjent ? d(34) : 0; if (!ukjent) vekt(lydFylt, Fjernsyn.lyd, lydRest, 100 - Fjernsyn.lyd);
        if (!p.bilde.equals(bildeFor)) { bildeFor = p.bilde; String u = p.bilde; if (!u.isEmpty()) bak.execute(() -> { Bitmap b = Nyheter.bilde(u, 700); hoved.post(() -> { if (b != null && u.equals(bildeFor) && !isDestroyed()) { plakat.setImageBitmap(b); plakat.setAlpha(0f); plakat.animate().alpha(1).setDuration(350).start(); } }); }); }
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); apnet = SystemClock.elapsedRealtime(); borte = false; tegn(); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); Fjernsyn.lytt(tegner, true); hoved.post(puls); }
    @Override protected void onPause() { hoved.removeCallbacks(puls); Fjernsyn.lytt(tegner, false); KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); super.onDestroy(); }
}
