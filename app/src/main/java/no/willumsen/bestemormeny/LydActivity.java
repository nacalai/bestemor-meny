package no.willumsen.bestemormeny;

import android.content.*;
import android.graphics.*;
import android.media.AudioManager;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

/** Det som spilles nå, med få og store knapper. */
public class LydActivity extends Skjerm {
    private final Handler hoved = new Handler(Looper.getMainLooper()); private final ExecutorService bak = Executors.newSingleThreadExecutor();
    private Nrk.Program p; private Bitmap bilde; private TextView status; private View fylt, rest;
    private final BroadcastReceiver nytt = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { if (RadioService.naa == null && RadioService.feil.isEmpty()) finish(); else tegn(); } };
    private final Runnable puls = new Runnable() { @Override public void run() { oppdater(); hoved.postDelayed(this, 1000); } };

    @Override protected void onCreate(Bundle b) { super.onCreate(b); setVolumeControlStream(AudioManager.STREAM_MUSIC); registerReceiver(nytt, new IntentFilter(RadioService.ENDRET), RECEIVER_NOT_EXPORTED); }
    @Override protected void onResume() {
        super.onResume(); KnappService.fremme(this, this);
        if (RadioService.naa == null && RadioService.feil.isEmpty()) { finish(); return; }
        if (RadioService.naa != null && (p == null || !p.id.equals(RadioService.naa.id))) { p = RadioService.naa; bilde = null; String u = p.bilde; if (!u.isEmpty()) bak.execute(() -> { Bitmap x = Nyheter.bilde(u); hoved.post(() -> { bilde = x; if (!isDestroyed()) tegn(); }); }); }
        tegn(); hoved.post(puls);
    }
    @Override protected void onPause() { hoved.removeCallbacks(puls); KnappService.borte(this); super.onPause(); }
    @Override protected void onDestroy() { unregisterReceiver(nytt); bak.shutdownNow(); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); tegn(); }

    private void tegn() {
        LinearLayout rot = new LinearLayout(this); rot.setOrientation(LinearLayout.VERTICAL); int l = d(32); rot.setPadding(l, l, l, l);
        LinearLayout topp = new LinearLayout(this); topp.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = tekst("Radio", 44); n.setPadding(d(14), 0, 0, 0); topp.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = MenyActivity.pille(this, "Hjem", 32, R.drawable.hjem); b.setOnClickListener(v -> MenyActivity.hjem(this)); LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2); bp.rightMargin = d(20); topp.addView(b, bp);
        TextView t = MenyActivity.pille(this, "Tilbake", 32, R.drawable.tilbake); t.setOnClickListener(v -> finish()); topp.addView(t); rot.addView(topp);
        LinearLayout midt = new LinearLayout(this); midt.setOrientation(LinearLayout.VERTICAL); midt.setGravity(Gravity.CENTER);
        boolean episode = p != null && p.type.equals("episode"), av = RadioService.naa == null;
        if (p != null) {
            FrameLayout ramme = new FrameLayout(this); ramme.setBackground(MenyActivity.kort(this)); ramme.setClipToOutline(true); ramme.setElevation(d(5));
            ImageView i = new ImageView(this); i.setScaleType(ImageView.ScaleType.CENTER_CROP); if (bilde != null) i.setImageBitmap(bilde); ramme.addView(i, new FrameLayout.LayoutParams(-1, -1));
            midt.addView(ramme, new LinearLayout.LayoutParams(d(episode ? 380 : 440), d(episode ? 214 : 248)));
            TextView navn = tekst(episode ? p.tittel : p.tittel + (p.under.isEmpty() ? "" : ": " + p.under.split("\n")[0]), 34); navn.setGravity(Gravity.CENTER); navn.setMaxLines(2); navn.setEllipsize(TextUtils.TruncateAt.END); navn.setPadding(d(40), d(18), d(40), 0); midt.addView(navn);
        }
        if (!av && !episode) { ImageView w = new ImageView(this); w.setImageDrawable(new Bolge(d(56), MenyActivity.KORALL)); w.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2); wp.topMargin = d(14); midt.addView(w, wp); }
        status = tekst("", 26); status.setTextColor(0xFF6E5560); status.setGravity(Gravity.CENTER); status.setPadding(0, d(6), 0, d(10)); midt.addView(status);
        if (episode && !av) {
            LinearLayout s = new LinearLayout(this); s.setBackgroundColor(0xFFE6D3C6); fylt = new View(this); fylt.setBackgroundColor(MenyActivity.KORALL); rest = new View(this);
            s.addView(fylt, new LinearLayout.LayoutParams(0, -1, 0)); s.addView(rest, new LinearLayout.LayoutParams(0, -1, 1)); midt.addView(s, new LinearLayout.LayoutParams(d(700), d(12)));
        } else fylt = null;
        FrameLayout felt = new FrameLayout(this); felt.setClipChildren(false); felt.addView(midt, new FrameLayout.LayoutParams(-1, -1)); if (!av) { FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL); vp.rightMargin = d(12); felt.addView(new Volum(this, false), vp); }
        rot.setClipChildren(false); rot.addView(felt, new LinearLayout.LayoutParams(-1, 0, 1));
        if (!av) {
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER);
            if (episode) { r.addView(mork("Litt tilbake", v -> RadioService.hopp(-30))); }
            TextView st = MenyActivity.pille(this, episode ? (RadioService.pause ? "Hør videre" : "Pause") : "Stopp radio", 38, 0); st.setMinHeight(d(96)); st.setPadding(d(60), 0, d(60), 0);
            st.setOnClickListener(v -> { if (episode) RadioService.bytt(); else { RadioService.stopp(this); finish(); } });
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2); sp.setMargins(d(28), 0, d(28), 0); r.addView(st, sp);
            if (episode) r.addView(mork("Litt fram", v -> RadioService.hopp(30)));
            if (Fjernsyn.finnes() && p != null) { LinearLayout k = KinoActivity.knapp(this, "Hør på TV-en", R.drawable.skjerm, Color.WHITE); ((TextView) k.getChildAt(1)).setTextColor(MenyActivity.PLOMME); k.setOnClickListener(v -> { Nrk.Program q = RadioService.naa; if (q == null) return; long fra = q.type.equals("episode") ? RadioService.pos : 0; RadioService.stopp(this); Fjernsyn.spill(this, q, fra); FjernActivity.vis(this); finish(); }); LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(-2, d(96)); kp.leftMargin = d(episode ? 20 : 0); r.addView(k, kp); }
            rot.addView(r);
        }
        setContentView(rot); MenyActivity.rent(this); oppdater();
    }
    private void oppdater() {
        if (status == null) return; boolean e = p != null && p.type.equals("episode");
        status.setText(!RadioService.feil.isEmpty() ? RadioService.feil : RadioService.starter ? "Starter …" : e ? Nrk.minutter(Math.max(0, RadioService.lengde - RadioService.pos)) + " igjen" : "Spiller nå. Radioen fortsetter selv om du går hjem.");
        if (fylt != null) { ((LinearLayout.LayoutParams) fylt.getLayoutParams()).weight = RadioService.pos; ((LinearLayout.LayoutParams) rest.getLayoutParams()).weight = Math.max(1, RadioService.lengde - RadioService.pos); fylt.requestLayout(); }
    }
    private TextView mork(String s, View.OnClickListener v) { TextView t = MenyActivity.pille(this, s, 30, 0); t.setPadding(d(34), 0, d(34), 0); t.setBackground(MenyActivity.flate(this, MenyActivity.PLOMME, 20)); t.setOnClickListener(v); return t; }
    private TextView tekst(String s, int st) { TextView t = new TextView(this); t.setText(s); t.setTextSize(st); t.setTextColor(MenyActivity.PLOMME); t.setTypeface(MenyActivity.skrift(this)); return t; }
    private int d(int v) { return MenyActivity.dp(this, v); }
}
