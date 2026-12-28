package no.willumsen.bestemormeny;

import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Forsiden for video, bygd som TV-siden: korte klipp øverst, så det hun holder på med og det hun liker, og en rad for hvert tema familien har valgt. */
public class VideoActivity extends Skjerm {
    private static final int NATT = KinoActivity.NATT, KANT = 36, BREDDE = 344, HOYDE = 194; private final Handler hoved = new Handler(Looper.getMainLooper()); private final ExecutorService bak = Executors.newFixedThreadPool(6);
    private LinearLayout innhold; private TextView melding; private Rad klipp, halve, likt; private int runde, venter; private boolean noe; private List<Nrk.Program> klippene = new ArrayList<>(); private final Map<String, List<Nrk.Program>> hentet = new HashMap<>();

    @Override protected void onCreate(Bundle b) { super.onCreate(b); bygg(); }
    @Override protected void onResume() { super.onResume(); KnappService.fremme(this, this); mine(); }
    @Override protected void onPause() { KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { hoved.removeCallbacksAndMessages(null); bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); bygg(); mine(); }

    private void bygg() {
        int r = ++runde; noe = false; LinearLayout rot = new LinearLayout(this); rot.setOrientation(LinearLayout.VERTICAL); rot.setBackgroundColor(NATT); LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL); topp.setPadding(d(KANT), d(22), d(KANT), d(14));
        TextView t = tekst("Videoer", 46); t.setPadding(d(4), 0, 0, 0); topp.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout s = new LinearLayout(this); s.setGravity(Gravity.CENTER); s.setPadding(d(28), 0, d(34), 0); GradientDrawable g = new GradientDrawable(); g.setCornerRadius(d(Rad.RUND)); g.setColor(0xFF5C3A4A); s.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44FFFFFF), g, null)); ImageView i = new ImageView(this); i.setImageResource(R.drawable.sok); LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(d(36), d(36)); ip.rightMargin = d(12); s.addView(i, ip); TextView st = tekst("Søk", 34); st.setIncludeFontPadding(false); s.addView(st); s.setOnClickListener(v -> startActivity(new Intent(this, SokActivity.class).putExtra("forst", "video"))); LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, d(80)); sp.rightMargin = d(16); topp.addView(s, sp);
        TextView til = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); til.setOnClickListener(v -> finish()); topp.addView(til); rot.addView(topp);
        ScrollView rull = new ScrollView(this); rull.setVerticalScrollBarEnabled(false); rull.setOverScrollMode(View.OVER_SCROLL_NEVER); innhold = new LinearLayout(this); innhold.setOrientation(LinearLayout.VERTICAL); innhold.setPadding(0, d(8), 0, d(110)); rull.addView(innhold); rot.addView(new Pil(rull, false, NATT, d(4), true), new LinearLayout.LayoutParams(-1, 0, 1));
        melding = tekst("Henter videoer …", 34); melding.setGravity(Gravity.CENTER); innhold.addView(melding, new LinearLayout.LayoutParams(-1, d(400))); setContentView(rot); getWindow().setNavigationBarColor(NATT); MenyActivity.rent(this);
        klipp = rad("Korte klipp", 212, 377); halve = rad("Fortsett å se", BREDDE, HOYDE); likt = rad("Det du liker", BREDDE, HOYDE); List<Oppsett.Video> tema = Oppsett.les(this).video; venter = tema.size() + 1;
        bak.execute(() -> { List<Nrk.Program> l = klippene.isEmpty() ? Videoer.klipp(this) : klippene; hoved.post(() -> { if (r != runde || isDestroyed()) return; klippene = l; kom(klipp, l); }); });
        for (Oppsett.Video v : tema) { Rad x = rad(v.navn, BREDDE, HOYDE); bak.execute(() -> { List<Nrk.Program> for_ = hentet.get(v.navn), l = for_ == null ? Videoer.rad(this, v) : for_; hoved.post(() -> { if (r != runde || isDestroyed()) return; hentet.put(v.navn, l); kom(x, l); }); }); }
    }
    private Rad rad(String s, int b, int h) { Rad r = new Rad(this, bak, s, b, h, KANT); r.setVisibility(View.GONE); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = d(28); innhold.addView(r, p); return r; }
    private void kom(Rad x, List<Nrk.Program> l) { venter--; x.sett(kort(l, false)); if (!l.isEmpty()) noe = true; melding.setVisibility(noe ? View.GONE : View.VISIBLE); if (!noe && venter == 0) melding.setText("Fikk ikke kontakt akkurat nå. Prøv igjen litt senere."); }
    private void mine() { halve.sett(kort(Nrk.halvsette(this), true)); likt.sett(kort(Videoer.likt(this), false)); }
    private List<Rad.Kort> kort(List<Nrk.Program> l, boolean halv) { List<Rad.Kort> r = new ArrayList<>(); for (int i = 0; i < l.size(); i++) { int n = i; Nrk.Program p = l.get(i); Rad.Kort k = new Rad.Kort(p.tittel, p.bilde, () -> Videoer.spill(this, l, n)); k.under = p.under; if (halv) { k.spill = true; k.del = p.sett / (float) Math.max(1, p.sek); k.under = Nrk.minutter(Math.max(0, p.sek - p.sett)) + " igjen"; } r.add(k); } return r; }
    private TextView tekst(String x, int st) { TextView t = new TextView(this); t.setText(x); t.setTextSize(st); t.setTextColor(Color.WHITE); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
