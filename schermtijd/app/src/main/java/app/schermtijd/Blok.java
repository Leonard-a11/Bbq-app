package app.schermtijd;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.BitSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Een bloktijd: vaste uren waarin gekozen apps dicht zijn. */
class Blok {
    static final String[] DAG = {"ma", "di", "wo", "do", "vr", "za", "zo"};

    static final String[] DAGEN = {"Maandag", "Dinsdag", "Woensdag", "Donderdag", "Vrijdag", "Zaterdag", "Zondag"};

    /** Blijft gelijk als de tijden veranderen. */
    String id = UUID.randomUUID().toString();
    String naam = "";
    boolean aan = true;
    /** Bit 0 = maandag … bit 6 = zondag; de dag waarop het blok begint. */
    int dagen = 0b1111111;
    int van = 22 * 60, tot = 7 * 60;
    Set<String> apps = new HashSet<>();

    /** Begin en eind (ms) van het blok dat op deze dag begint, of null. Eind ≤ begin = tot de volgende dag. */
    long[] opDag(LocalDate d, ZoneId z) {
        if (!aan || (dagen & 1 << d.getDayOfWeek().getValue() - 1) == 0) return null;
        LocalDate eind = tot <= van ? d.plusDays(1) : d;
        return new long[]{
                d.atTime(LocalTime.of(van / 60, van % 60)).atZone(z).toInstant().toEpochMilli(),
                eind.atTime(LocalTime.of(tot / 60, tot % 60)).atZone(z).toInstant().toEpochMilli()};
    }

    /** Alle minuten van de week waarin dit blok dicht is. */
    BitSet minuten() {
        BitSet b = new BitSet(7 * 1440);
        if (!aan) return b;
        for (int d = 0; d < 7; d++) {
            if ((dagen & 1 << d) == 0) continue;
            int begin = d * 1440 + van, duur = tot <= van ? tot + 1440 - van : tot - van;
            for (int m = 0; m < duur; m++) b.set((begin + m) % (7 * 1440));
        }
        return b;
    }

    static String klok(int min) {
        return String.format(Locale.ROOT, "%02d:%02d", min / 60, min % 60);
    }

    String tijden() { return klok(van) + " – " + klok(tot); }

    String dagTekst() {
        if (dagen == 0b1111111) return "elke dag";
        if (dagen == 0b0011111) return "ma t/m vr";
        if (dagen == 0b1100000) return "za en zo";
        if (dagen == 0) return "geen dagen";
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 7; i++) if ((dagen & 1 << i) != 0) s.append(s.length() > 0 ? ", " : "").append(DAG[i]);
        return s.toString();
    }
}
