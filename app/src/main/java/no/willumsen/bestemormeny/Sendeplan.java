package no.willumsen.bestemormeny;

import java.time.*;
import java.util.*;
import org.json.*;

/** Programmene på kanalene hun har på TV-en, fra TV 2 sin åpne programoversikt. Ingen Android her, så den kan prøves på en PC. */
final class Sendeplan {
    private Sendeplan() { }
    static final String ROT = "https://tv2no-epg-api.public.tv2.no/epg/days/"; static final int DAGER = 4, NY_DAG = 5, NATT = 2; static final LocalTime KVELD = LocalTime.of(18, 0);
    static final String[] KANALER = {"NRK1", "NRK2", "NRK3", "TV2DIR", "TVN"}, NAVN = {"NRK1", "NRK2", "NRK3", "TV 2", "TVNorge"};
    static final class Sending { int kanal; String tittel, om = ""; LocalDateTime fra, til; String navn() { return NAVN[kanal]; } String id() { return KANALER[kanal] + " " + fra; } boolean naa(LocalDateTime t) { return !fra.isAfter(t) && til.isAfter(t); } }

    /** TV-døgnet varer til fem om morgenen. Klokka ett om natta er det fortsatt «i dag» på TV. */
    static LocalDate idag(LocalDateTime t) { return t.getHour() < NY_DAG ? t.toLocalDate().minusDays(1) : t.toLocalDate(); }
    static String adresse(LocalDate d) { return String.format(Locale.ROOT, "%s%04d/%02d/%02d", ROT, d.getYear(), d.getMonthValue(), d.getDayOfMonth()); }

    /** Bare det vi viser. Originalen er på flere hundre kB, mest bildeadresser. */
    static String kort(String json) throws JSONException {
        JSONArray inn = new JSONArray(json), ut = new JSONArray(); for (int i = 0; i < inn.length(); i++) { JSONObject k = inn.getJSONObject(i); if (!Arrays.asList(KANALER).contains(k.optString("channelId"))) continue; JSONArray p = k.optJSONArray("programs"), q = new JSONArray(); for (int n = 0; p != null && n < p.length(); n++) { JSONObject x = p.getJSONObject(n); q.put(new JSONObject().put("title", x.optString("title")).put("synopsis", x.optString("synopsis")).put("startTime", x.optString("startTime")).put("endTime", x.optString("endTime"))); } ut.put(new JSONObject().put("channelId", k.optString("channelId")).put("programs", q)); } return ut.toString();
    }
    /** Én liste per kanal, i samme rekkefølge som KANALER. Et program med rar tid hoppes over. */
    static List<List<Sending>> tolk(String json) throws JSONException {
        List<List<Sending>> r = new ArrayList<>(); for (int i = 0; i < KANALER.length; i++) r.add(new ArrayList<>()); JSONArray a = new JSONArray(json);
        for (int i = 0; i < a.length(); i++) { JSONObject k = a.getJSONObject(i); int nr = Arrays.asList(KANALER).indexOf(k.optString("channelId")); JSONArray p = k.optJSONArray("programs"); if (nr < 0 || p == null) continue; List<Sending> l = r.get(nr);
            for (int n = 0; n < p.length(); n++) try { JSONObject x = p.getJSONObject(n); Sending s = new Sending(); s.kanal = nr; s.tittel = x.optString("title").trim(); s.om = x.isNull("synopsis") ? "" : x.optString("synopsis").trim(); s.fra = LocalDateTime.parse(x.getString("startTime")); s.til = LocalDateTime.parse(x.getString("endTime")); if (!s.tittel.isEmpty() && s.til.isAfter(s.fra)) l.add(s); } catch (DateTimeException | JSONException ignorert) { }
            l.sort(Comparator.comparing(s -> s.fra)); for (int n = 1; n < l.size(); n++) { Sending f = l.get(n - 1), s = l.get(n); if (f.tittel.equals("Nyhetene") && (s.tittel.equals("Været") || s.tittel.equals("Sporten")) && Duration.between(f.til, s.fra).abs().toMinutes() <= 5) { f.til = s.til; l.remove(n--); } } } // nyheter, vær og sport er én bolk for den som ser på
        return r;
    }
    /** Det som vises for en dag. I dag: fra det som går nå. Ellers fra kvelden, eller hele dagen når hun ber om det. */
    static List<Sending> utvalg(List<Sending> alle, LocalDate dag, LocalDateTime naa, boolean hele) { LocalDateTime fra = dag.equals(idag(naa)) ? naa : hele ? dag.atTime(NY_DAG, 0) : dag.atTime(KVELD), slutt = dag.plusDays(1).atTime(NATT, 0); if (dag.equals(idag(naa)) && naa.isAfter(slutt)) slutt = dag.plusDays(1).atTime(NY_DAG, 0); List<Sending> r = new ArrayList<>(); for (Sending s : alle) if (s.til.isAfter(fra) && s.fra.isBefore(slutt)) r.add(s); return r; }
}
