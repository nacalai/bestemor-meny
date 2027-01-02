package no.willumsen.bestemormeny;

import android.content.Context;
import android.graphics.*;
import java.io.*;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/**
 * Lydene og bildene fra Wikimedia Commons som følger med appen, så de aldri uteblir og ikke bruker data. Lages av verktoy/quiz/pakk.py,
 * og hvem som har laget dem, står i quiz-kilder.txt. Filnavnet er en kort kode av navnet på Commons.
 */
final class QuizMedia {
    private QuizMedia() { }
    static final String ASSET = "asset:"; private static final String MAPPE = "quizmedier"; private static final int TEGN = 12; private static volatile Set<String> finnes;
    private static Set<String> finnes(Context c) { Set<String> f = finnes; if (f != null) return f; try { String[] l = c.getAssets().list(MAPPE); f = new HashSet<>(Arrays.asList(l == null ? new String[0] : l)); } catch (IOException e) { f = Collections.emptySet(); } return finnes = f; }
    private static String kode(String navn) {
        try { String n = navn.startsWith("https://") ? URLDecoder.decode(navn.substring(navn.lastIndexOf('/') + 1).replace("+", "%2B"), "UTF-8") : navn; byte[] b = MessageDigest.getInstance("MD5").digest(n.replace('_', ' ').getBytes(StandardCharsets.UTF_8)); StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.substring(0, TEGN); }
        catch (NoSuchAlgorithmException | UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }
    static boolean harBilde(Context c, String navn) { return finnes(c).contains(kode(navn) + ".webp"); }
    /** Stien til lyden i appen, eller null når den må hentes fra nettet. */
    static String lyd(Context c, String navn) { String f = kode(navn) + ".ogg"; return finnes(c).contains(f) ? ASSET + MAPPE + "/" + f : null; }
    static Bitmap bilde(Context c, String navn) throws IOException { try (InputStream i = c.getAssets().open(MAPPE + "/" + kode(navn) + ".webp")) { return BitmapFactory.decodeStream(i); } }
}
