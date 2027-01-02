package no.willumsen.bestemormeny;

import android.content.*;
import java.util.*;

/** Det som står øverst når en runde er ferdig. Etter hvor bra det gikk, med glimt i øyet, og aldri det samme to ganger på rad. */
final class QuizOrd {
    private QuizOrd() { }
    private static final String[][] ORD = {
        {"Du har hatt bedre dager 😅", "Vi later som dette ikke skjedde 🙈", "Quizen vant denne gangen 🙃", "Var brillene på? 👓", "Kaffe først, så quiz ☕", "Hjernen tok visst fri i dag 😴", "Herfra går det bare oppover 📈", "Godt at ingen så det 🤫"},
        {"Litt rusten i dag? 🔧", "Spørsmålene var ikke snille 😤", "Vi skylder på spørsmålene 🤷", "Øvelse gjør mester 💪", "Flaksen kommer neste gang 🍀", "Det har vært verre før 😄", "En runde til, så sitter det ☕", "Nesten. Eller, ikke helt 😅"},
        {"Helt godkjent! 👍", "Midt på treet 🌳", "Ikke verst, ikke verst 🙂", "Nå tar det seg opp! 😊", "Varm i trøya nå 🔥", "Du er på rett vei 🧭", "Der var det liv! 😄", "Dette kan bli noe stort 🌱"},
        {"Nå brenner det! 🔥", "Skarp som en kniv! 🤩", "Hvem trenger leksikon? 📚", "Hutta meitu, så flink! 🤩", "Så du kan alt dette, du 😲", "Dette var imponerende! 👏", "Her sitter det kunnskap! 🧠", "Nesten ikke til å tro! 😮"},
        {"Full pott! Bare å bøye seg 👑", "Alt riktig! Hvordan går det an? 🤯", "Leksikonet ringte. Det vil ha hjelp 📞", "Du burde vært på TV! 📺", "Feilfritt! Du fortjener kake 🍰", "Verdensmester i alt mulig 🏆", "Ikke skryt for mye nå 😎", "Dette må du ringe noen om! ☎️"},
        {"Den gamle rekorden er historie! 🏆", "Du slo deg selv! 🥇", "Ny rekord! Nå smeller det 🎆", "Rekord! Si det til alle 📣", "Bedre enn noen gang! 🌟"}};
    /** Høyeste andel riktige i hver av de fire første gruppene. Alt riktig og rekord har sine egne. */
    private static final double[] GRENSER = {.2, .45, .7};
    static String velg(Context c, int riktige, int av, boolean rekord) {
        double del = riktige / (double) Math.max(1, av); int g = riktige == av && av > 0 ? 4 : rekord ? 5 : 3; if (g == 3) for (int i = GRENSER.length - 1; i >= 0; i--) if (del <= GRENSER[i]) g = i;
        SharedPreferences p = c.getSharedPreferences("quizord", Context.MODE_PRIVATE); int n = ORD[g].length, sist = p.getInt("g" + g, -1), ny = sist < 0 ? new Random().nextInt(n) : (sist + 1 + new Random().nextInt(n - 2)) % n; p.edit().putInt("g" + g, ny).apply(); return ORD[g][ny];
    }
}
