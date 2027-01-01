package no.willumsen.bestemormeny;

import java.time.*;
import java.util.*;
import java.util.regex.*;

/** Det som skjer på Sortland, fra programmet til Kulturfabrikken. Ingen Android her, så den kan prøves på en PC. */
final class Skjer {
    private Skjer() { }
    static final String ROT = "https://www.kulturfabrikkensortland.no", HVOR = "Kulturfabrikken";
    static final class Ting { LocalDateTime naar; String tittel, om = "", bilde = ""; }
    private static final Pattern DEL = Pattern.compile("class=\"item-date\"><b>\\s*\\p{L}+\\s+(\\d{1,2})\\.\\s*(\\p{L}+)\\.?\\s+kl\\.?\\s*(\\d{1,2})[.:](\\d{2})\\s*</b>.{0,300}?class=\"item-title\">(.*?)</h4>(?:.{0,40}?class=\"item-desc\">(.*?)</div>)?", Pattern.DOTALL);
    private static final Pattern BILDE = Pattern.compile("<img src=\"(/media/[^\"]+)\"");
    private static final List<String> MND = Arrays.asList("januar", "februar", "mars", "april", "mai", "juni", "juli", "august", "september", "oktober", "november", "desember");
    /** Det hun mest sannsynlig har glede av. Bare dette nevnes på hjemskjermen. */
    private static final Pattern FOR_HENNE = Pattern.compile("(?i)seniorkino|konsert|revy|teater|lunsj|foredrag|sangkveld|allsang|dans");
    static boolean forHenne(Ting t) { return FOR_HENNE.matcher(t.tittel).find(); }

    static List<Ting> tolk(String html, LocalDate idag) {
        List<Ting> r = new ArrayList<>(); Set<String> sett = new HashSet<>(); Matcher m = DEL.matcher(html);
        while (m.find()) try {
            int mnd = MND.indexOf(m.group(2).toLowerCase(Locale.ROOT)) + 1; if (mnd == 0) continue; int aar = idag.getYear(); LocalDate d = LocalDate.of(aar, mnd, 1).withDayOfMonth(Integer.parseInt(m.group(1))); if (d.isBefore(idag.minusMonths(3))) d = d.plusYears(1); // sida oppgir ikke år
            Ting t = new Ting(); t.naar = d.atTime(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4))); t.tittel = ren(m.group(5)); t.om = m.group(6) == null ? "" : ren(m.group(6)); if (t.tittel.isEmpty() || d.isBefore(idag) || !sett.add(t.naar + t.tittel)) continue;
            Matcher b = BILDE.matcher(html.substring(Math.max(0, m.start() - 1500), m.start())); while (b.find()) t.bilde = ROT + b.group(1).replace("&amp;", "&"); r.add(t);
        } catch (DateTimeException | NumberFormatException ignorert) { } // én rar dato skal ikke stoppe resten
        r.sort(Comparator.comparing(t -> t.naar)); return r;
    }
    private static String ren(String s) {
        s = s.replaceAll("<[^>]+>", " "); Matcher m = Pattern.compile("&#(\\d{2,5});").matcher(s); StringBuffer b = new StringBuffer(); while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1))))); m.appendTail(b);
        s = b.toString().replace("&quot;", "«").replace("&amp;", "&").replace("&nbsp;", " ").replaceAll("\\s+", " ").trim(); Matcher o = Pattern.compile("^(\\p{Lu}{5,})(?=[ :])").matcher(s); return o.find() ? o.group(1).charAt(0) + o.group(1).substring(1).toLowerCase(Locale.ROOT) + s.substring(o.end()) : s; // «SENIORKINO:» leses lettere med små bokstaver
    }
}
