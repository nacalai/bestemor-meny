package no.willumsen.bestemormeny;

import android.content.Intent;
import android.graphics.*;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.time.LocalDate;
import java.util.concurrent.*;

/** På denne dagen: ett bilde, en kort tekst, hele artikkelen for den som vil lese mer, og resten av det som hendte samme dato. */
public class DagenActivity extends Side {
    private final ExecutorService bak = Executors.newFixedThreadPool(2); private LocalDate dato; private Dagen.Dag dag; private int nr = 0; private boolean liste; private String kort, reserve = ""; private Bitmap bilde; private int hentet = -1;
    @Override protected void onCreate(Bundle b) { super.onCreate(b); dato = Dev.dag(this); if (b != null) { dato = LocalDate.parse(b.getString("dato")); nr = b.getInt("nr"); liste = b.getBoolean("liste"); } dag = Dagen.dag(this, dato); if (dag.hendt.isEmpty()) finish(); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("dato", dato.toString()); b.putInt("nr", nr); b.putBoolean("liste", liste); }
    @Override protected void onDestroy() { bak.shutdownNow(); super.onDestroy(); }
    /** Lista ligger mellom: fra en av de andre går hun tilbake til lista, og derfra til den første. */
    @Override public void onBackPressed() { if (liste) { liste = false; velg(0); } else if (nr > 0) { liste = true; tegn(); } else super.onBackPressed(); }
    private void velg(int n) { nr = n; liste = false; tegn(); }
    @Override void tegn() { if (dag.hendt.isEmpty()) return; if (liste) liste(); else artikkel(); }

    private void artikkel() {
        Dagen.Hendelse h = dag.hendt.get(nr); boolean st = staende(), bilde = !h.bilde.isEmpty() || !reserve.isEmpty(); if (hentet != nr) { hentet = nr; kort = null; reserve = ""; bilde = !h.bilde.isEmpty(); this.bilde = null; int n = nr;
            if (bilde) bak.execute(() -> { Bitmap x = Dagen.bilde(this, h); hoved.post(() -> { if (hentet == n && x != null && !isDestroyed()) { this.bilde = x; if (!liste) tegn(); } }); });
            if (!h.artikkel.isEmpty()) bak.execute(() -> { String t = "", bi = ""; Bitmap by = null; try { Oppslag.Side s = Oppslag.hent(h.artikkel, ""); t = s.tekst; if (h.bilde.isEmpty() && !s.bilde.isEmpty() && !s.bilde.toLowerCase(java.util.Locale.ROOT).contains(".svg")) { by = Nyheter.bilde(s.bilde, 700); if (by != null) bi = s.bilde; } } catch (java.io.IOException | org.json.JSONException | RuntimeException e) { android.util.Log.w("Meny", "Dagen: " + e.getMessage()); } String f = t, rb = bi; Bitmap bx = by; hoved.post(() -> { if (hentet == n && !isDestroyed()) { kort = f; if (bx != null) { reserve = rb; this.bilde = bx; } if (!liste) tegn(); } }); }); else kort = ""; }
        float form = this.bilde != null ? this.bilde.getWidth() / (float) this.bilde.getHeight() : h.form; LinearLayout rot = ramme("På denne dagen i " + h.aar, null), midt = new LinearLayout(this); midt.setOrientation(st ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); midt.setClipChildren(false);
        if (bilde) { Utsnitt v = new Utsnitt(this); v.setBackground(MenyActivity.flate(this, 0xFFFFE3D6, 32)); v.setClipToOutline(true); if (this.bilde != null) v.setImageBitmap(this.bilde); midt.addView(v, st ? lp(-1, 0, 5, 10) : lp(0, -1, form < .9f ? 4.2f : form < 1.2f ? 5 : 6, 10)); }
        LinearLayout k = kort(); k.setPadding(d(36), d(28), d(30), d(26)); ScrollView r = new ScrollView(this); r.setVerticalFadingEdgeEnabled(true); r.setFadingEdgeLength(d(30)); r.setVerticalScrollBarEnabled(false); LinearLayout t = kol(); r.addView(t);
        TextView o = tekst(h.tekst, 38); o.setTextColor(ROD); o.setLineSpacing(0, .98f); t.addView(o); TextView m = tekst(kort == null ? "Henter …" : kort, 29); m.setLineSpacing(0, 1.14f); m.setPadding(0, d(16), 0, 0); if (kort == null) m.setTextColor(DUS); t.addView(m); k.addView(new Pil(r, false, Color.WHITE, 0, false), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout u = new LinearLayout(this); u.setPadding(0, d(18), 0, 0); if (kort != null && !kort.isEmpty()) { TextView les = lys("Les hele", 30, v -> startActivity(new Intent(this, SporActivity.class).putExtra("emne", h.artikkel).putExtra("hele", true))); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, d(80)); lp.rightMargin = d(16); u.addView(les, lp); }
        TextView mer = mork("Mer fra " + Kalender.dato(dato), 30, v -> { liste = true; tegn(); }); u.addView(mer, new LinearLayout.LayoutParams(-2, d(80))); k.addView(u); midt.addView(k, st ? lp(-1, 0, 6, 10) : lp(0, -1, 8, 10)); rot.addView(midt, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
    private void liste() {
        boolean st = staende(); LinearLayout rot = ramme(Kalender.stor(Kalender.dato(dato)) + " gjennom årene", null), midt = new LinearLayout(this); midt.setOrientation(st ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); midt.setClipChildren(false); ScrollView r = new ScrollView(this); r.setVerticalScrollBarEnabled(false); r.setClipToPadding(false); r.setOverScrollMode(View.OVER_SCROLL_NEVER); LinearLayout l = kol(), n = kol(); r.addView(l);
        java.util.List<Dagen.Hendelse> etterAar = new java.util.ArrayList<>(dag.hendt); etterAar.sort(java.util.Comparator.comparingInt(q -> q.aar)); for (Dagen.Hendelse h : etterAar) { int x = dag.hendt.indexOf(h); LinearLayout k = kort(); k.setOrientation(LinearLayout.HORIZONTAL); k.setGravity(Gravity.CENTER_VERTICAL); k.setPadding(d(26), d(16), d(24), d(16)); k.setMinimumHeight(d(104)); TextView a = tekst(String.valueOf(h.aar), 34); a.setTextColor(ROD); k.addView(a, new LinearLayout.LayoutParams(d(112), -2)); TextView t = tekst(h.tekst, 26); t.setMaxLines(3); t.setEllipsize(TextUtils.TruncateAt.END); k.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); if (h.artikkel.isEmpty()) { k.setBackground(MenyActivity.flate(this, Color.WHITE, 40)); k.setClickable(false); } else k.setOnClickListener(v -> velg(x)); l.addView(k, lp(-1, -2, 0, 10)); }
        midt.addView(r, st ? new LinearLayout.LayoutParams(-1, 0, 5) : new LinearLayout.LayoutParams(0, -1, 7));
        if (!dag.fodt.isEmpty()) { LinearLayout k = kort(); k.setPadding(d(28), d(18), d(24), d(12)); k.addView(dus("Født denne dagen", 25)); for (Dagen.Fodt f : dag.fodt.subList(0, Math.min(3, dag.fodt.size()))) { LinearLayout v = kol(); v.setPadding(0, d(10), 0, d(10)); v.addView(tekst(f.navn, 29)); TextView u = dus(Kalender.stor(f.hva) + ", " + f.aar, 22); u.setMaxLines(2); v.addView(u); v.setOnClickListener(x -> startActivity(new Intent(this, SporActivity.class).putExtra("emne", f.navn))); k.addView(v); } n.addView(k, lp(-1, -2, 0, 10)); }
        if (!dag.navnedag.isEmpty()) { LinearLayout k = kort(); k.setPadding(d(28), d(18), d(24), d(20)); k.addView(dus("Navnedag", 25)); k.addView(tekst(dag.navnedag, 29)); n.addView(k, lp(-1, -2, 0, 10)); }
        midt.addView(n, st ? new LinearLayout.LayoutParams(-1, 0, 5) : new LinearLayout.LayoutParams(0, -1, 5)); rot.addView(midt, new LinearLayout.LayoutParams(-1, 0, 1)); vis(rot);
    }
}
