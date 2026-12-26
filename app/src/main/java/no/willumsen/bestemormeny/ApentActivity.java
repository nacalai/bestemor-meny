package no.willumsen.bestemormeny;

import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import org.json.*;

/** Åpningstider fra oppsettet, med avvik og helligdager. */
public class ApentActivity extends Side {
    private int side;
    static final class Sted {
        String navn, under, ikon, telefon, helligdag; String[] uke = new String[7]; Map<String, String> avvik = new HashMap<>();
        static Sted av(JSONObject o) throws JSONException {
            Sted s = new Sted(); s.navn = o.getString("navn"); s.under = o.optString("under"); s.ikon = o.optString("ikon", "🏠"); s.telefon = o.optString("telefon"); s.helligdag = o.optString("helligdag");
            JSONArray t = o.getJSONArray("tider"); if (t.length() != 7) throw new JSONException("Åpningstider trenger sju dager"); for (int i = 0; i < 7; i++) s.uke[i] = t.getString(i);
            JSONObject a = o.optJSONObject("avvik"); if (a != null) for (Iterator<String> k = a.keys(); k.hasNext(); ) { String d = k.next(); s.avvik.put(d, a.getString(d)); }
            for (String x : s.uke) tid(x); for (String x : s.avvik.values()) tid(x); return s;
        }
        /** Fra og til i minutter, null når det er stengt. «?» betyr at vi ikke vet. */
        static int[] tid(String s) {
            if (s.isEmpty() || s.equals("?")) return null; String[] p = s.split("-"); int[] r = new int[2];
            for (int i = 0; i < 2; i++) { String[] k = p[i].trim().split(":"); r[i] = Integer.parseInt(k[0]) * 60 + (k.length > 1 ? Integer.parseInt(k[1]) : 0); } return r;
        }
        String raa(LocalDate d) { String a = avvik.get(d.toString()); return a != null ? a : !Kalender.helligdag(d).isEmpty() && !uke[6].equals("0-24") ? helligdag : uke[d.getDayOfWeek().getValue() - 1]; }
        boolean usikker(LocalDate d) { return raa(d).equals("?") || !avvik.containsKey(d.toString()) && !Kalender.aften(d).isEmpty() && !uke[6].equals("0-24"); }
    }
    static String kl(int m) { return m / 60 + (m % 60 == 0 ? "" : String.format(Locale.ROOT, ".%02d", m % 60)); }

    /** {tilstand, forklaring}. Tilstand: åpent, stengt eller usikker. */
    static String[] naa(Sted s, LocalDateTime na) {
        LocalDate d = na.toLocalDate(); int m = na.getHour() * 60 + na.getMinute(); int[] t = Sted.tid(s.raa(d));
        if (t != null && t[0] == 0 && t[1] == 1440) return new String[]{"åpent", "Åpent hele døgnet"};
        if (s.usikker(d)) return new String[]{"usikker", (Kalender.helligdag(d).isEmpty() ? Kalender.aften(d) : "Helligdag") + ": ring først"};
        if (t != null && m >= t[0] && m < t[1]) return new String[]{"åpent", "Stenger klokka " + kl(t[1])};
        if (t != null && m < t[0]) return new String[]{"stengt", "Åpner i dag klokka " + kl(t[0])};
        for (int i = 1; i < 15; i++) { LocalDate x = d.plusDays(i); int[] n = Sted.tid(s.raa(x)); if (n != null) return new String[]{"stengt", "Åpner " + (i == 1 ? "i morgen" : i < 7 ? "på " + Kalender.dag(x) : Kalender.dato(x)) + " klokka " + kl(n[0])}; }
        return new String[]{"stengt", ""};
    }
    @Override void tegn() {
        LinearLayout rot = ramme("Åpningstider", null); List<Sted> a = Oppsett.les(this).apent; LocalDateTime na = LocalDateTime.now(Kalender.NORGE); int per = 6, sider = Math.max(1, (a.size() + per - 1) / per); side = Math.min(side, sider - 1);
        int kol = staende() ? 2 : 3;
        for (int r = 0; r < per / kol; r++) {
            LinearLayout rad = new LinearLayout(this); rad.setClipChildren(false);
            for (int k = 0; k < kol; k++) { int i = side * per + r * kol + k; rad.addView(i < a.size() ? kortFor(a.get(i), na) : new Space(this), lp(0, -1, 1, 12)); }
            rot.addView(rad, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        if (sider > 1) {
            LinearLayout b = new LinearLayout(this); b.setGravity(Gravity.CENTER); b.setPadding(0, d(6), 0, 0);
            b.addView(lys(side == 0 ? "Vis flere" : "Vis de første", 30, v -> { side = (side + 1) % sider; tegn(); })); rot.addView(b);
        }
        vis(rot);
    }
    private View kortFor(Sted s, LocalDateTime na) {
        String[] t = naa(s, na); LinearLayout v = kort(); v.setGravity(Gravity.CENTER); v.setPadding(d(16), d(10), d(16), d(10));
        TextView n = tekst(s.ikon + " " + s.navn, 30); n.setGravity(Gravity.CENTER); n.setMaxLines(2); v.addView(n);
        TextView m = tekst(t[0].equals("åpent") ? "Åpent nå" : t[0].equals("stengt") ? "Stengt nå" : "Usikkert i dag", 30); m.setTextColor(0xFFFFFFFF); m.setPadding(d(26), d(6), d(26), d(8)); m.setBackground(MenyActivity.flate(this, t[0].equals("åpent") ? GRONN : t[0].equals("stengt") ? 0xFF6E5560 : 0xFF9A5B00, 26));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(0, d(10), 0, d(8)); v.addView(m, p);
        TextView f = tekst(t[1], 24); f.setGravity(Gravity.CENTER); v.addView(f);
        String u = (s.under.isEmpty() ? "" : s.under) + (s.telefon.isEmpty() ? "" : (s.under.isEmpty() ? "" : "\n") + "Telefon " + s.telefon);
        if (!u.isEmpty()) { TextView x = dus(u, 21); x.setGravity(Gravity.CENTER); v.addView(x); }
        return v;
    }
}
