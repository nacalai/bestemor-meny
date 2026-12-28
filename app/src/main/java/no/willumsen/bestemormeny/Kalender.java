package no.willumsen.bestemormeny;

import java.time.*;
import java.util.*;

/** Norske helligdager og datoer i klartekst. */
final class Kalender {
    private Kalender() { }
    static final ZoneId NORGE = ZoneId.of("Europe/Oslo");
    private static final String[] DAG = {"mandag", "tirsdag", "onsdag", "torsdag", "fredag", "lørdag", "søndag"}, MND = {"januar", "februar", "mars", "april", "mai", "juni", "juli", "august", "september", "oktober", "november", "desember"};
    /** Når neste dag begynner. */
    static long midnatt() { return LocalDate.now(NORGE).plusDays(1).atStartOfDay(NORGE).toInstant().toEpochMilli(); }
    static String dag(LocalDate d) { return DAG[d.getDayOfWeek().getValue() - 1]; }
    static String dato(LocalDate d) { return d.getDayOfMonth() + ". " + MND[d.getMonthValue() - 1]; }
    static String maaned(int m) { return MND[m - 1]; }
    static String stor(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1); }
    /** «I dag», «I morgen», «Mandag» eller «Mandag 4. januar». */
    static String naar(LocalDate d, LocalDate idag) {
        long n = java.time.temporal.ChronoUnit.DAYS.between(idag, d);
        return n == 0 ? "I dag" : n == 1 ? "I morgen" : n > 1 && n < 7 ? "På " + dag(d) : stor(dag(d)) + " " + dato(d);
    }
    static LocalDate paaske(int y) {
        int a = y % 19, b = y / 100, c = y % 100, d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3, h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = (a + 11 * h + 22 * l) / 451;
        return LocalDate.of(y, (h + l - 7 * m + 114) / 31, (h + l - 7 * m + 114) % 31 + 1);
    }
    private static final Map<Integer, Map<LocalDate, String>> LAGER = new java.util.concurrent.ConcurrentHashMap<>();
    /** Røde dager. */
    static String helligdag(LocalDate d) {
        return LAGER.computeIfAbsent(d.getYear(), y -> {
            Map<LocalDate, String> r = new HashMap<>(); LocalDate p = paaske(y);
            r.put(LocalDate.of(y, 1, 1), "Første nyttårsdag"); r.put(LocalDate.of(y, 5, 1), "Arbeidernes dag"); r.put(LocalDate.of(y, 5, 17), "Grunnlovsdagen"); r.put(LocalDate.of(y, 12, 25), "Første juledag"); r.put(LocalDate.of(y, 12, 26), "Andre juledag");
            r.put(p.minusDays(3), "Skjærtorsdag"); r.put(p.minusDays(2), "Langfredag"); r.put(p, "Første påskedag"); r.put(p.plusDays(1), "Andre påskedag"); r.put(p.plusDays(39), "Kristi himmelfartsdag"); r.put(p.plusDays(49), "Første pinsedag"); r.put(p.plusDays(50), "Andre pinsedag");
            return r;
        }).getOrDefault(d, "");
    }
    /** Dager da mange stenger tidlig. */
    static String aften(LocalDate d) {
        LocalDate p = paaske(d.getYear());
        return d.getMonthValue() == 12 && d.getDayOfMonth() == 24 ? "Julaften" : d.getMonthValue() == 12 && d.getDayOfMonth() == 31 ? "Nyttårsaften" : d.equals(p.minusDays(1)) ? "Påskeaften" : d.equals(p.plusDays(48)) ? "Pinseaften" : "";
    }
    static String merke(LocalDate d) {
        String h = helligdag(d); if (h.isEmpty()) h = aften(d); if (!h.isEmpty()) return h;
        LocalDate jul = LocalDate.of(d.getYear(), 12, 24), a4 = jul.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)); // fjerde søndag i advent
        for (int i = 0; i < 4; i++) if (d.equals(a4.minusWeeks(i))) return new String[]{"Fjerde", "Tredje", "Andre", "Første"}[i] + " søndag i advent";
        if (d.getMonthValue() == 2 && d.getDayOfWeek() == DayOfWeek.SUNDAY && d.getDayOfMonth() > 7 && d.getDayOfMonth() <= 14) return "Morsdag";
        if (d.getMonthValue() == 11 && d.getDayOfWeek() == DayOfWeek.SUNDAY && d.getDayOfMonth() > 7 && d.getDayOfMonth() <= 14) return "Farsdag";
        if (d.getMonthValue() == 6 && d.getDayOfMonth() == 23) return "Sankthansaften";
        if (d.getMonthValue() == 2 && d.getDayOfMonth() == 6) return "Samenes nasjonaldag";
        return "";
    }
}
