package no.willumsen.bestemormeny;

import java.time.*;
import java.util.*;
import org.json.*;

/** Det som skjer på en dag: merkedager, bursdager, avtaler og tømming. Merkedagene kommer av seg selv, resten ligger bare på nettbrettet. */
final class Dager {
    private Dager() { }
    static final int MERKE = 0, BURSDAG = 1, AVTALE = 2, SOPPEL = 3;
    static final class Ting { int slag; String tid = "", tekst, kort, ikon; Ting(int slag, String ikon, String tekst, String kort) { this.slag = slag; this.ikon = ikon; this.tekst = tekst; this.kort = kort; } }

    static List<Ting> paa(JSONObject lokalt, JSONObject tomming, LocalDate d) {
        List<Ting> r = new ArrayList<>(); String m = Kalender.merke(d); if (!m.isEmpty()) r.add(new Ting(MERKE, merkeikon(m), m, m.replace("Første nyttårsdag", "Nyttårsdag").replace("Kristi himmelfartsdag", "Kristi himmelfart")));
        JSONArray a = lokalt.optJSONArray("avtaler"); List<Ting> av = new ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) try {
            JSONObject x = a.getJSONObject(i); LocalDate dato = LocalDate.parse(x.getString("dato")); String t = x.getString("tekst");
            if (x.optBoolean("hvertAar")) { if (!dato.withYear(d.getYear()).equals(d)) continue; int alder = d.getYear() - dato.getYear(); boolean vet = dato.getYear() > 1900 && alder > 0 && alder < 120; r.add(new Ting(BURSDAG, "🎂", t + (vet ? " fyller " + alder + " år" : " har bursdag"), t + (vet ? " " + alder + " år" : ""))); }
            else if (dato.equals(d)) { Ting y = new Ting(AVTALE, avtaleikon(t), t, t); y.tid = x.optString("tid").replace(':', '.'); av.add(y); }
        } catch (JSONException | DateTimeException ignorert) { }
        av.sort(Comparator.comparing(t -> t.tid)); r.addAll(av);
        JSONArray s = tomming == null ? null : tomming.optJSONArray(d.toString()); if (s != null && s.length() > 0) { StringBuilder b = new StringBuilder(); for (int i = 0; i < s.length(); i++) b.append(i == 0 ? "" : i == s.length() - 1 ? " og " : ", ").append(s.optString(i).toLowerCase(Locale.ROOT)); r.add(new Ting(SOPPEL, "🗑️", "Tømming: " + b, "Tømming")); }
        return r;
    }
    private static String merkeikon(String m) { return m.contains("Nyttårsaften") ? "🎆" : m.contains("jul") || m.contains("Jul") ? "🎄" : m.contains("advent") ? "🕯️" : m.contains("påske") || m.contains("Påske") ? "🐣" : m.equals("Morsdag") || m.equals("Farsdag") ? "💐" : m.equals("Sankthansaften") ? "🔥" : "🇳🇴"; }
    private static String avtaleikon(String t) { String s = t.toLowerCase(Locale.ROOT); return s.contains("frisør") ? "✂️" : s.contains("tannlege") ? "🦷" : s.contains("lege") || s.contains("sykehus") || s.contains("sjukehus") ? "🩺" : s.contains("besøk") || s.contains("kommer") ? "🏡" : s.contains("middag") || s.contains("kafe") || s.contains("kaffe") ? "☕" : s.contains("fly") || s.contains("reise") ? "✈️" : "📌"; }
}
