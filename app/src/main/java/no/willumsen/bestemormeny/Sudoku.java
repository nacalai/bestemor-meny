package no.willumsen.bestemormeny;

import java.util.*;

/** Sudoku med 6 × 6 ruter: tallene 1 til 6 én gang i hver rad, hver kolonne og hver boks (tre bred, to høy). Det finnes alltid bare én løsning. */
final class Sudoku {
    static final int N = 6; private static final int APNE = 20; // så mange tall står der fra start
    final int[] svar = new int[N * N], start = new int[N * N];

    static Sudoku ny(Random r) {
        Sudoku s = new Sudoku(); fyll(s.svar, r); System.arraycopy(s.svar, 0, s.start, 0, N * N); List<Integer> l = new ArrayList<>(); for (int i = 0; i < N * N; i++) l.add(i); Collections.shuffle(l, r); int igjen = N * N;
        for (int i : l) { if (igjen <= APNE) break; int v = s.start[i]; s.start[i] = 0; if (losninger(s.start.clone(), 2) == 1) igjen--; else s.start[i] = v; } return s;
    }
    private static boolean fyll(int[] b, Random r) {
        int i = ledig(b); if (i < 0) return true; List<Integer> t = new ArrayList<>(Arrays.asList(1, 2, 3, 4, 5, 6)); Collections.shuffle(t, r); for (int v : t) if (lov(b, i, v)) { b[i] = v; if (fyll(b, r)) return true; b[i] = 0; } return false;
    }
    static int losninger(int[] b, int maks) { int i = ledig(b); if (i < 0) return 1; int n = 0; for (int v = 1; v <= N && n < maks; v++) if (lov(b, i, v)) { b[i] = v; n += losninger(b, maks - n); b[i] = 0; } return n; }
    private static int ledig(int[] b) { for (int i = 0; i < b.length; i++) if (b[i] == 0) return i; return -1; }
    static boolean lov(int[] b, int i, int v) { int r = i / N, k = i % N; for (int q = 0; q < N * N; q++) if (q != i && b[q] == v && (q / N == r || q % N == k || q / N / 2 == r / 2 && q % N / 3 == k / 3)) return false; return true; }
}
