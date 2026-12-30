package app.schermtijd;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Een categorie: apps die je in één keer uitzet of een time-out geeft. */
class Groep {
    static final long TOT_AAN = Long.MAX_VALUE;

    /** Blijft gelijk als de naam verandert. */
    String id = UUID.randomUUID().toString();
    String naam = "";
    Set<String> apps = new HashSet<>();
    /** Dicht tot dit moment; 0 = open, TOT_AAN = tot je hem zelf weer aanzet. */
    long uitTot;

    /** Strenge time-out: niet eerder te stoppen en geen extra tijd. */
    boolean streng;
    /** Gezamenlijke limiet in minuten: [ma t/m vr, za en zo]; -1 = geen. */
    int[] limiet = {-1, -1};

    boolean heeftLimiet() { return limiet[0] >= 0 || limiet[1] >= 0; }

    int limiet(LocalDate dag) { return limiet[dag.getDayOfWeek().getValue() > 5 ? 1 : 0]; }

    long gebruikt(Map<String, Long> gebruik) {
        long t = 0;
        for (String a : apps) t += gebruik.getOrDefault(a, 0L);
        return t;
    }

    boolean uit(long nu) { return uitTot > nu; }
}
