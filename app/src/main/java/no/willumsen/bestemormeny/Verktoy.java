package no.willumsen.bestemormeny;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.view.*;
import android.widget.*;

/** Bare på testnettbrettet: en liten 🛠 på alle sidene, som åpner snarveier for å prøve ting. Kan dras dit den ikke er i veien. Bestemor ser den aldri. */
final class Verktoy {
    private Verktoy() { }
    private static final String KNAPP = "verktoy", ARK = "verktoyark"; private static float px = -1, py = -1;

    static void fest(Activity a) {
        ViewGroup rot = (ViewGroup) a.getWindow().getDecorView(); View har = rot.findViewWithTag(KNAPP); if (!Dev.pa(a)) { if (har != null) rot.removeView(har); return; } if (har != null) { if (px >= 0) { har.setX(px); har.setY(py); } return; }
        TextView k = new TextView(a); k.setTag(KNAPP); k.setText("🛠"); k.setTextSize(24); k.setGravity(Gravity.CENTER); k.setIncludeFontPadding(false); k.setAlpha(.9f); k.setElevation(d(a, 30)); k.setBackground(MenyActivity.flate(a, 0xFFFFD27A, 28)); int s = d(a, 56); rot.addView(k, new FrameLayout.LayoutParams(s, s, Gravity.TOP | Gravity.START));
        k.post(() -> { if (px < 0) { px = d(a, 4); py = rot.getHeight() * .5f - s / 2f; } k.setX(Math.min(px, rot.getWidth() - s)); k.setY(Math.min(py, rot.getHeight() - s)); });
        k.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0, kx, ky; boolean dratt;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: x0 = e.getRawX(); y0 = e.getRawY(); kx = v.getX(); ky = v.getY(); dratt = false; return true;
                    case MotionEvent.ACTION_MOVE: float dx = e.getRawX() - x0, dy = e.getRawY() - y0; if (dratt || Math.hypot(dx, dy) > d(a, 12)) { dratt = true; px = Math.max(0, Math.min(rot.getWidth() - s, kx + dx)); py = Math.max(0, Math.min(rot.getHeight() - s, ky + dy)); v.setX(px); v.setY(py); } return true;
                    case MotionEvent.ACTION_UP: if (!dratt) { v.performClick(); apne(a, rot); } return true;
                }
                return false;
            }
        });
    }

    private static void apne(Activity a, ViewGroup rot) {
        if (rot.findViewWithTag(ARK) != null) return; FrameLayout ark = new FrameLayout(a); ark.setTag(ARK); ark.setElevation(d(a, 40)); ark.setBackgroundColor(0x99000000); ark.setOnClickListener(v -> rot.removeView(ark));
        LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(d(a, 28), d(a, 20), d(a, 28), d(a, 24)); l.setBackground(MenyActivity.flate(a, Color.WHITE, 32)); l.setClickable(true);
        TextView t = new TextView(a); t.setText("Testing · v" + BuildConfig.VERSION_CODE); t.setTextSize(24); t.setTextColor(MenyActivity.PLOMME); t.setTypeface(MenyActivity.skrift(a)); t.setPadding(d(a, 6), 0, 0, d(a, 6)); l.addView(t);
        rad(a, rot, ark, l, MenyActivity.KORALL, "Nyheter, alt ulest", prov(a, "nyheter"), "Kryssord fra start", (Runnable) () -> { KryssordActivity.paaNytt(a); bytt(a, KryssordActivity.class); }, "«Nytt fra Nicolai» fra start", (Runnable) () -> { NyttActivity.paaNytt(a); bytt(a, NyttActivity.class); });
        rad(a, rot, ark, l, MenyActivity.KORALL, "Quiz", prov(a, "quiz"), "Poengene i quizen", prov(a, "quizregler"), "Trykk på riktig bilde", prov(a, "quiztype-velg"), "Trykk på kroppen", prov(a, "quiztype-kropp"), "Bildegåter", prov(a, "quiztype-tegn"), "Fyll inn", prov(a, "quiztype-fyll"), "Hører ikke hjemme", prov(a, "quiztype-ulik"), "Filmklipp i quizen", prov(a, "quiztype-klipp"), "Kjenningsmelodi", prov(a, "quiztype-tema"), "Slutten på quizen", prov(a, "quizslutt"), "Premiene", prov(a, "quizpremier"), "Dørvarsel", side(a, AnkomstActivity.class));
        rad(a, rot, ark, l, MenyActivity.PLOMME, "Hjem", side(a, HjemActivity.class), "TV", side(a, OversiktActivity.class), "Nyheter", side(a, RundeActivity.class), "Været", side(a, VaerActivity.class));
        rad(a, rot, ark, l, MenyActivity.PLOMME, "Kalender", side(a, KalenderActivity.class), "Denne dagen", side(a, DagenActivity.class), "Videoer", side(a, VideoActivity.class), "Spill", side(a, SpillActivity.class));
        rad(a, rot, ark, l, 0xFF6E5560, "Bildene", (Runnable) () -> MenyActivity.bilder(a), "Alle innstillinger", side(a, OppsettActivity.class), "Lukk", (Runnable) () -> { });
        ark.addView(l, new FrameLayout.LayoutParams(Math.min(d(a, 980), rot.getWidth() - d(a, 32)), -2, Gravity.CENTER)); rot.addView(ark, new FrameLayout.LayoutParams(-1, -1));
    }
    /** adb shell am start -n no.willumsen.bestemormeny/.OppsettActivity --es side nyheter. Bare på testnettbrettet. */
    static boolean direkte(Activity a, String side) {
        Class<?> k; if (side == null) return false; if (side.startsWith("sak:")) { String l = side.substring(4); new Thread(() -> { Nyheter.Sak s = new Nyheter.Sak(); s.lenke = l; s.tittel = s.kilde = s.ingress = s.bilde = s.logo = s.gruppe = ""; for (Nyheter.Sak x : Nyheter.fraLager(a)) if (x.lenke.equals(l)) s = x; Nyheter.Sak v = s; a.runOnUiThread(() -> RundeActivity.aapne(a, v)); }).start(); return true; } switch (side) {
            case "nyheter": RundeActivity.paaNytt(a); k = RundeActivity.class; break; case "nyheter-videre": k = RundeActivity.class; break; case "nytt": NyttActivity.paaNytt(a); k = NyttActivity.class; break; case "kryssord": KryssordActivity.paaNytt(a); k = KryssordActivity.class; break;
            case "ankomst": k = AnkomstActivity.class; break; case "quizauto": case "quizregler": case "quiztype-nrk": case "quiztype-velg": case "quiztype-kropp": case "quiztype-tegn": case "quiztype-fyll": case "quiztype-ulik": case "quiztype-klipp": case "quiztype-tema": case "quizslutt": case "quizslutt-vanlig": case "quizpremier": case "quizfakta": case "quiztype-by": case "quiztype-bilde": case "quiztype-lat": case "quiztype-lyd": case "quiztype-tekst": QuizActivity.prove = side; k = QuizActivity.class; break; case "quiz": QuizActivity.prove = null; k = QuizActivity.class; break; case "hjem": NyttActivity.sett(a); k = HjemActivity.class; break; case "tv": k = OversiktActivity.class; break; case "vaer": k = VaerActivity.class; break; case "kalender": k = KalenderActivity.class; break; case "dagen": k = DagenActivity.class; break; case "video": k = VideoActivity.class; break; case "spill": k = SpillActivity.class; break; default: return false;
        }
        a.startActivity(new Intent(a, k)); return true;
    }
    private static Runnable prov(Activity a, String side) { return () -> { if (direkte(a, side) && !(a instanceof HjemActivity)) a.finish(); }; }
    private static Runnable side(Activity a, Class<?> k) { return () -> bytt(a, k); }
    /** Siden åpnes på nytt fra bunnen, også når den alt står framme. */
    private static void bytt(Activity a, Class<?> k) { if (k == HjemActivity.class && a instanceof HjemActivity) return; if (a instanceof NyttActivity && k != NyttActivity.class) NyttActivity.sett(a); a.startActivity(new Intent(a, k)); if (a.getClass() == k || !(a instanceof HjemActivity)) a.finish(); }
    private static void rad(Activity a, ViewGroup rot, View ark, LinearLayout l, int farge, Object... par) {
        LinearLayout r = new LinearLayout(a); r.setBaselineAligned(false); for (int i = 0; i < par.length; i += 2) { Runnable gjor = (Runnable) par[i + 1]; TextView t = MenyActivity.pille(a, (String) par[i], 24, 0); t.setGravity(Gravity.CENTER); t.setPadding(d(a, 8), 0, d(a, 8), 0); t.setBackground(MenyActivity.flate(a, farge, 18)); t.setOnClickListener(v -> { rot.removeView(ark); gjor.run(); }); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, d(a, 84), 1); p.setMargins(d(a, 6), d(a, 6), d(a, 6), d(a, 6)); r.addView(t, p); } l.addView(r);
    }
    private static int d(Context c, float v) { return MenyActivity.dp(c, v); }
}
