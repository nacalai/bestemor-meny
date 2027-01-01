package no.willumsen.bestemormeny;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import org.json.*;

/** Fjernstyrt oppsett. En ødelagt eller manglende fil gjør aldri menyen tom: siste gyldige brukes. */
final class Oppsett {
    static final class Flis { String tekst, ikon, type, pakke, adresse; int farge; }

    static final class Kilde { String navn, adresse, gruppe, logo; boolean abonnement; }
    final Map<String, String> logoer = new HashMap<>(); /* kanalnavn og adresse */ List<String> kanaler = new ArrayList<>(Arrays.asList("nrk1_nordland", "nrk2", "nrk3")); List<String> radiokanaler = new ArrayList<>(Arrays.asList("p1_nordland", "p1pluss", "klassisk", "folkemusikk", "jazz", "alltid_nyheter")); final List<Nrk.Program> musikk = new ArrayList<>(); final List<ApentActivity.Sted> apent = new ArrayList<>(); final List<String[]> taxi = new ArrayList<>(); final List<Video> video = new ArrayList<>(); final Map<String, String> klipp = new LinkedHashMap<>();
    static final class Video { String navn, ikon; final List<String> kilder = new ArrayList<>(); }
    /** Første sted er hjemme. De andre vises ved siden av. */
    static final class Sted { String tittel, navn, hos; double lat, lon; Sted(String t, String n, String h, double la, double lo) { tittel = t; navn = n; hos = h; lat = la; lon = lo; } }
    final List<Sted> steder = new ArrayList<>(Collections.singletonList(new Sted("Været på Sortland", "Sortland", "", 68.6934, 15.413)));
    final List<Kilde> kilder = new ArrayList<>();
    boolean knappVis; String knappTekst, hjemTekst, plassering, storrelse; int dempEtterSek, bilderEtterSek;
    String nyhet = "", nyhetFra = ""; boolean nyhetKlar; boolean egetHjem; int hjemSek = 60, soppelDager = 2; final List<String> hjemFliser = new ArrayList<>();
    String tittel; int kolonner, tilbakeEtterMin; String oppdatering;
    final List<Flis> fliser = new ArrayList<>();

    static SharedPreferences lager(Context c) { return c.getSharedPreferences("lokalt", Context.MODE_PRIVATE); }
    static String eier(Context c) { return lager(c).getString("eier", ""); }
    static boolean gyldigEier(String s) { return s != null && s.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})"); }
    /** API-et er alltid ferskt. Råfilen kan være opptil fem minutter gammel og er reserve. */
    static String[] adresser(Context c) {
        String raa = BuildConfig.OPPSETTROT + eier(c) + "/bestemor-oppsett/main/oppsett.json";
        if (!BuildConfig.OPPSETTROT.startsWith("https://raw.")) return new String[]{raa};
        return new String[]{"https://api.github.com/repos/" + eier(c) + "/bestemor-oppsett/contents/oppsett.json?ref=main", raa};
    }
    private static File fil(Context c) { return new File(c.getFilesDir(), "oppsett.json"); }

    static Oppsett tolk(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        if (o.getInt("versjon") != 1) throw new JSONException("Ukjent versjon av oppsettet");
        Oppsett r = new Oppsett();
        JSONObject k = o.getJSONObject("knapp"), m = o.getJSONObject("meny");
        r.knappVis = k.optBoolean("vis", true);
        r.knappTekst = k.optString("tekst", "Underholdning");
        r.hjemTekst = k.optString("hjemTekst", "Hjem"); if (r.hjemTekst.equals("Til bildene")) r.hjemTekst = "Hjem"; // gammelt navn i oppsettet
        r.plassering = k.optString("plassering", "nede-hoyre");
        r.storrelse = k.optString("storrelse", "stor");
        r.dempEtterSek = Math.max(0, k.optInt("dempEtterSek", 0)); r.bilderEtterSek = Math.max(0, k.optInt("bilderEtterSek", 30));
        JSONObject ny = o.optJSONObject("nyhet"); if (ny != null) { r.nyhet = ny.optString("id"); r.nyhetFra = ny.optString("fra"); r.nyhetKlar = ny.optBoolean("klar", false); }
        JSONObject hj = o.optJSONObject("hjem"); if (hj != null) { r.egetHjem = hj.optBoolean("eget", false); r.hjemSek = Math.max(20, hj.optInt("bilderEtterSek", 60)); r.soppelDager = hj.optInt("tommingDager", 2); JSONArray hf = hj.optJSONArray("fliser"); for (int i = 0; hf != null && i < hf.length(); i++) r.hjemFliser.add(hf.optString(i)); }
        r.tittel = m.optString("tittel", "Hva har du lyst til?");
        r.kolonner = Math.max(1, Math.min(5, m.optInt("kolonner", 3)));
        r.tilbakeEtterMin = Math.max(0, m.optInt("tilbakeEtterMin", 3));
        r.oppdatering = o.optString("oppdatering", "natt");
        JSONObject vr = o.optJSONObject("vaer");
        if (vr != null) {
            r.steder.set(0, new Sted("Været på " + vr.getString("sted"), vr.getString("sted"), "", vr.getDouble("lat"), vr.getDouble("lon"))); JSONArray fl = vr.optJSONArray("flere");
            for (int i = 0; fl != null && i < fl.length(); i++) { JSONObject x = fl.getJSONObject(i); r.steder.add(new Sted("Været i " + x.getString("sted"), x.getString("sted"), x.optString("hos"), x.getDouble("lat"), x.getDouble("lon"))); }
        }
        JSONObject lo = o.optJSONObject("logoer"); if (lo != null) for (Iterator<String> i = lo.keys(); i.hasNext(); ) { String n = i.next(), a = lo.optString(n); if (a.startsWith("https://")) r.logoer.put(n, a); }
        JSONObject tv = o.optJSONObject("tv"); JSONArray kan = tv == null ? null : tv.optJSONArray("kanaler");
        if (kan != null && kan.length() > 0) { r.kanaler.clear(); for (int i = 0; i < kan.length(); i++) r.kanaler.add(kan.getString(i)); }
        JSONObject ra = o.optJSONObject("radio"); JSONArray rk = ra == null ? null : ra.optJSONArray("kanaler");
        if (rk != null && rk.length() > 0) { r.radiokanaler.clear(); for (int i = 0; i < rk.length(); i++) r.radiokanaler.add(rk.getString(i)); }
        JSONArray ap = o.optJSONArray("apent");
        for (int i = 0; ap != null && i < ap.length(); i++) try { r.apent.add(ApentActivity.Sted.av(ap.getJSONObject(i))); } catch (JSONException | RuntimeException ignorert) { } // én feil skal ikke stoppe resten
        JSONArray kv = o.optJSONArray("klipp"); for (int i = 0; kv != null && i < kv.length(); i++) r.klipp.put(kv.getJSONObject(i).getString("kilde"), kv.getJSONObject(i).optString("navn"));
        JSONArray vi = o.optJSONArray("video");
        for (int i = 0; vi != null && i < vi.length(); i++) { JSONObject x = vi.getJSONObject(i); JSONArray kl = x.optJSONArray("kilder"); if (kl == null) continue; Video v = new Video(); v.navn = x.getString("navn"); v.ikon = x.optString("ikon", "▶️"); for (int n = 0; n < kl.length(); n++) v.kilder.add(kl.getString(n)); r.video.add(v); }
        JSONArray tx = o.optJSONArray("taxi");
        for (int i = 0; tx != null && i < tx.length(); i++) { JSONObject x = tx.getJSONObject(i); r.taxi.add(new String[]{x.getString("navn"), x.optString("ikon", "🚕"), x.getString("adresse")}); }
        JSONArray mu = o.optJSONArray("musikk");
        for (int i = 0; mu != null && i < mu.length(); i++) {
            JSONObject x = mu.getJSONObject(i); java.util.regex.Matcher t = java.util.regex.Pattern.compile("open\\.spotify\\.com/(?:intl-[a-z]+/)?(playlist|album|artist)/([A-Za-z0-9]+)").matcher(x.optString("adresse"));
            if (!t.find()) continue; // en feil lenke skal ikke stoppe resten
            Nrk.Program p = new Nrk.Program(); p.type = "spotify"; p.id = t.group(1) + "/" + t.group(2); p.tittel = x.optString("navn"); r.musikk.add(p);
        }
        JSONArray n = o.optJSONArray("nyheter");
        for (int i = 0; n != null && i < n.length(); i++) {
            Kilde kl = new Kilde(); JSONObject j = n.getJSONObject(i);
            kl.navn = j.getString("navn"); kl.adresse = j.getString("adresse"); kl.gruppe = j.getString("gruppe"); kl.logo = j.optString("logo", ""); kl.abonnement = j.optBoolean("abonnement", false);
            if (!kl.adresse.startsWith("https://")) throw new JSONException("Nyhetskilden " + kl.navn + " mangler https-adresse");
            r.kilder.add(kl);
        }
        JSONArray a = o.getJSONArray("fliser");
        for (int i = 0; i < a.length(); i++) {
            JSONObject f = a.getJSONObject(i);
            if (!f.optBoolean("vis", true)) continue;
            Flis x = new Flis();
            x.tekst = f.getString("tekst");
            x.ikon = f.optString("ikon", "");
            x.type = f.getString("type");
            x.pakke = f.optString("pakke", "");
            x.adresse = f.optString("adresse", "");
            // Egne sider i stedet for appene. Pakkenavnet står igjen i oppsettet, så eldre versjoner fortsatt virker.
            if (x.type.equals("app") && x.pakke.equals("no.nrk.mobil.radio")) x.type = "radio";
            else if (x.type.equals("app") && x.pakke.equals("name.boyle.chris.sgtpuzzles")) x.type = "spill";
            else if (x.type.equals("app") && x.pakke.startsWith("no.willumsen.side.")) x.type = x.pakke.substring(18);
            else if (x.type.equals("app") && x.pakke.startsWith("no.willumsen.ny.")) x.type = x.pakke.substring(16);
            if (Arrays.asList("vaer", "tv", "radio", "spill", "idag", "apent", "taxi", "soppel", "horoskop", "video", "sted", "spor", "kalender", "skjer", "kryssord").contains(x.type)) { /* trenger ingen adresse */ }
            else if (x.pakke.startsWith("no.willumsen.")) continue; // en side vi ikke kjenner ennå
            else if (x.type.equals("nyheter")) { if (r.kilder.isEmpty()) continue; }
            else if (x.type.equals("nett") ? !x.adresse.startsWith("https://") : x.pakke.isEmpty())
                throw new JSONException("Flisen «" + x.tekst + "» mangler app eller https-adresse");
            try { x.farge = Color.parseColor(f.optString("farge", "#1F5E8C")); }
            catch (IllegalArgumentException e) { x.farge = 0xFF1F5E8C; }
            r.fliser.add(x);
        }
        return r;
    }

    static Oppsett les(Context c) {
        try { return tolk(new String(Files.readAllBytes(fil(c).toPath()), StandardCharsets.UTF_8)); }
        catch (Exception ignorert) { }
        try (InputStream i = c.getAssets().open("oppsett.json")) { return tolk(new String(les(i, 300_000), StandardCharsets.UTF_8)); }
        catch (Exception e) { throw new IllegalStateException("Innebygd oppsett er ødelagt", e); }
    }

    /** Henter fra GitHub. Returnerer true når noe er endret. Kalles utenfor hovedtråden. */
    static synchronized boolean hent(Context c) {
        SharedPreferences p = lager(c);
        if (eier(c).isEmpty()) return false;
        for (String adr : adresser(c)) {
            Boolean r = hentFra(c, p, adr);
            if (r != null) return r;
        }
        return false;
    }
    /** Null betyr at adressen ikke virket, og at neste skal prøves. */
    private static Boolean hentFra(Context c, SharedPreferences p, String adr) {
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(adr).openConnection();
            h.setConnectTimeout(15000); h.setReadTimeout(15000);
            if (adr.contains("api.github.com")) h.setRequestProperty("Accept", "application/vnd.github.raw+json");
            if (adr.equals(p.getString("etagFor", "")) && fil(c).exists()) h.setRequestProperty("If-None-Match", p.getString("etag", ""));
            int kode = h.getResponseCode();
            if (kode == 304) { p.edit().putLong("hentet", System.currentTimeMillis()).putString("hentFeil", "").apply(); return false; }
            if (kode != 200) throw new IOException("GitHub svarte " + kode);
            String tekst;
            try (InputStream i = h.getInputStream()) { tekst = new String(les(i, 300_000), StandardCharsets.UTF_8); }
            tolk(tekst); // kaster hvis ugyldig, og da beholdes den gamle
            File midl = new File(c.getFilesDir(), "oppsett.ny");
            Files.write(midl.toPath(), tekst.getBytes(StandardCharsets.UTF_8));
            Files.move(midl.toPath(), fil(c).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            String etag = h.getHeaderField("ETag");
            p.edit().putString("etag", etag == null ? "" : etag).putString("etagFor", adr)
                .putLong("hentet", System.currentTimeMillis()).putString("hentFeil", "").apply();
            return true;
        } catch (Exception e) {
            if (p.getString("hentFeil", "").isEmpty()) Logg.skriv(c, "feil", "Fikk ikke hentet oppsettet: " + e.getMessage());
            p.edit().putString("hentFeil", String.valueOf(e.getMessage())).apply();
            return null;
        }
    }

    static byte[] les(InputStream i, int maks) throws IOException {
        ByteArrayOutputStream u = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        for (int n; (n = i.read(b)) > 0; ) { u.write(b, 0, n); if (u.size() > maks) throw new IOException("Filen er for stor"); }
        return u.toByteArray();
    }

    static List<String> manglendeApper(Context c) {
        List<String> r = new ArrayList<>();
        for (Flis f : les(c).fliser)
            if (f.type.equals("app") && c.getPackageManager().getLaunchIntentForPackage(f.pakke) == null) r.add(f.tekst + " (" + f.pakke + ")");
        return r;
    }
}
